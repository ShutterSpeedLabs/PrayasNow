package app.shutterspeedlabs.prayasnow.repository

import androidx.room.withTransaction
import app.shutterspeedlabs.prayasnow.data.AppDatabase
import app.shutterspeedlabs.prayasnow.data.User
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Owns the `users/{uid}` profile document and the local profile cache.
 *
 * Two rules this class exists to enforce:
 *  - The profile document holds identity fields only. Admin rights live in the
 *    `admins/{uid}` document, which clients have no write permission on, so a user
 *    cannot promote themselves by editing their own profile.
 *  - Profile writes use `SetOptions.merge` with an explicit field list, so writing a
 *    profile can never delete or overwrite fields it does not own.
 */
@Singleton
class AuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val database: AppDatabase,
    private val network: NetworkState
) {
    private val users get() = firestore.collection("users")
    private val admins get() = firestore.collection("admins")

    val currentUserId: String? get() = auth.currentUser?.uid

    /** True when the signed-in account can be re-authenticated with a password. */
    val isPasswordAccount: Boolean
        get() = auth.currentUser?.providerData?.any {
            it.providerId == EmailAuthProvider.PROVIDER_ID
        } == true

    suspend fun signIn(email: String, password: String): Result<User> = runAuth {
        auth.signInWithEmailAndPassword(email, password).await()
        signInAndSync()
    }

    suspend fun signUp(email: String, password: String, name: String): Result<User> = runAuth {
        auth.createUserWithEmailAndPassword(email, password).await()
        auth.currentUser?.updateProfile(
            com.google.firebase.auth.UserProfileChangeRequest.Builder()
                .setDisplayName(name)
                .build()
        )?.await()
        signInAndSync()
    }

    suspend fun signInWithGoogle(idToken: String): Result<User> = runAuth {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        signInAndSync()
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        withContext(Dispatchers.IO) { auth.sendPasswordResetEmail(email).await() }
        // Task<Void> is Java void; coerce to Unit so recoverCatching's R is not Void.
        Unit
    }.recoverCatching { throw it.toAuthFailure() }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        auth.signOut()
        database.userDao().deleteAllUsers()
    }

    /**
     * Deletes the account and everything it owns: sessions, attempts, bookmarks, whatever
     * the pre-remediation client wrote under the same profile, and finally the profile
     * document. Password accounts re-authenticate first so the data is not
     * removed if the credential is wrong. Play requires this path to exist in-app.
     */
    suspend fun deleteAccount(password: String?): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val user = auth.currentUser ?: throw AuthFailure("You are not signed in.")
            val uid = user.uid

            if (isPasswordAccount) {
                val email = user.email ?: throw AuthFailure("This account has no email address.")
                if (password.isNullOrBlank()) {
                    throw AuthFailure("Enter your password to delete your account.")
                }
                user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
            } else {
                val lastSignIn = user.metadata?.lastSignInTimestamp ?: 0L
                if (System.currentTimeMillis() - lastSignIn > REAUTH_WINDOW_MS) {
                    throw AuthFailure(
                        "Please sign out and sign in again, then delete your account."
                    )
                }
            }

            (OWNED_SUBCOLLECTIONS + LEGACY_SUBCOLLECTIONS).forEach {
                deleteCollection(it, uid)
            }
            remoteCall { users.document(uid).delete().await() }
            user.delete().await()

            database.withTransaction {
                database.userDataDao().clearSessions(uid)
                database.userDataDao().clearAttempts(uid)
                database.userDataDao().clearBookmarks(uid)
                database.outboxDao().clear(uid)
                database.userDao().deleteAllUsers()
            }
            auth.signOut()
            Unit
        }.recoverCatching { throw it.toAuthFailure() }
    }

    private suspend fun deleteCollection(name: String, uid: String) {
        val collection = users.document(uid).collection(name)
        repeat(MAX_DELETE_ROUNDS) {
            val documents = remoteCall { collection.get().await().documents }
            if (documents.isEmpty()) return
            documents.chunked(DELETE_BATCH_SIZE).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.delete(it.reference) }
                remoteCall { batch.commit().await() }
            }
        }
    }

    /**
     * Admin status comes from the existence of `admins/{uid}`, never from the profile.
     */
    suspend fun isAdmin(uid: String): Boolean = withContext(Dispatchers.IO) {
        val remote = network.remoteIfOnline { admins.document(uid).get().await() }
        // Offline: fall back to the cached profile's admin flag instead of demoting the
        // user for the duration of the outage. sync() rebuilds the profile with whatever
        // this returns and would otherwise insert isAdmin = false over a real admin.
        remote?.exists() ?: (database.userDao().getUserById(uid)?.isAdmin == true)
    }

    /**
     * Session restore that works without a network. Firestore still wins when it can be
     * reached; otherwise the cached profile is used so an offline cold start lands on
     * Home with the user's quiz history instead of on the login screen.
     */
    suspend fun refreshProfile(): User? = withContext(Dispatchers.IO) {
        val firebaseUser = auth.currentUser ?: return@withContext null
        runCatching { sync(firebaseUser) }.getOrElse {
            database.userDao().getUserById(firebaseUser.uid) ?: buildOfflineProfile(firebaseUser)
        }
    }

    suspend fun updateProfile(
        uid: String,
        displayName: String?,
        photoUrl: String?,
        alias: String? = null
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                // `uid` travels with every profile write. A merge on a document that was
                // never created (an account that only ever synced offline) is a *create*,
                // and the rules accept a create only if it carries the uid it is keyed by.
                val patch = buildMap<String, Any?> {
                    put("uid", uid)
                    displayName?.let { put("displayName", it) }
                    photoUrl?.let { put("photoUrl", it) }
                    alias?.trim()?.takeIf { it.isNotEmpty() }?.let { put("alias", it) }
                    put("updatedAt", System.currentTimeMillis())
                }
                remoteCall { users.document(uid).set(patch, SetOptions.merge()).await() }
                database.userDao().getUserById(uid)?.let { cached ->
                    database.userDao().updateUser(
                        cached.copy(
                            displayName = displayName ?: cached.displayName,
                            photoUrl = photoUrl ?: cached.photoUrl,
                            alias = alias?.trim()?.takeIf { it.isNotEmpty() } ?: cached.alias,
                            lastSyncTime = System.currentTimeMillis()
                        )
                    )
                }
                Unit
            }
        }

    private suspend fun signInAndSync(): User {
        val firebaseUser = auth.currentUser
            ?: throw AuthFailure("Sign-in did not complete. Please try again.")
        return sync(firebaseUser)
    }

    /** Enough identity to render Home when the profile document cannot be read. */
    private suspend fun buildOfflineProfile(firebaseUser: FirebaseUser): User {
        val now = System.currentTimeMillis()
        return User(
            uid = firebaseUser.uid,
            email = firebaseUser.email.orEmpty(),
            username = firebaseUser.email?.substringBefore('@').orEmpty(),
            displayName = firebaseUser.displayName,
            photoUrl = firebaseUser.photoUrl?.toString(),
            isAdmin = false,
            createdAt = now,
            lastSyncTime = now
        ).also { database.userDao().insertUser(it) }
    }

    /**
     * Reads the profile, creates it on first sign-in, and mirrors it into Room.
     *
     * `username` is a display handle, not a login key: `users` documents are readable only
     * by their owner, so looking an account up by handle would require exposing emails.
     */
    private suspend fun sync(firebaseUser: FirebaseUser): User =
        withContext(Dispatchers.IO) {
            val uid = firebaseUser.uid
            val snapshot = network.remoteIfOnline { users.document(uid).get().await() }
            val admin = isAdmin(uid)
            val now = System.currentTimeMillis()

            // When the profile document could not be read (offline), seed the field map
            // from the cached row instead of empty: the rebuilt profile below would
            // otherwise overwrite the user's alias, username, display name and photo
            // with defaults, and insertUser would replace the good cached row.
            val cachedUser = database.userDao().getUserById(uid)
            val stored = when {
                snapshot?.exists() == true -> snapshot.data.orEmpty()
                cachedUser != null -> buildMap<String, Any?> {
                    cachedUser.username.takeIf { it.isNotEmpty() }?.let { put("username", it) }
                    cachedUser.displayName?.let { put("displayName", it) }
                    cachedUser.photoUrl?.let { put("photoUrl", it) }
                    cachedUser.alias.takeIf { it.isNotEmpty() }?.let { put("alias", it) }
                }
                else -> emptyMap()
            }
            val resolvedUsername = stored["username"] as? String
                ?: firebaseUser.displayName
                ?: firebaseUser.email?.substringBefore('@').orEmpty()

            val resolvedAlias = (stored["alias"] as? String)?.trim().orEmpty()
                .ifEmpty { DEFAULT_ALIAS_PREFIX + uid.take(6) }

            val profile = User(
                uid = uid,
                email = firebaseUser.email ?: stored["email"] as? String ?: "",
                username = resolvedUsername,
                displayName = firebaseUser.displayName ?: stored["displayName"] as? String,
                photoUrl = firebaseUser.photoUrl?.toString() ?: stored["photoUrl"] as? String,
                isAdmin = admin,
                alias = resolvedAlias,
                createdAt = (stored["createdAt"] as? Number)?.toLong() ?: now,
                lastSyncTime = now
            )

            // Write only the fields this client is allowed to own. `isAdmin` is
            // deliberately absent; it is not part of the profile document at all.
            // Nulls are stripped because Firestore rejects map values that are null.
            network.remoteIfOnline {
                val patch = buildMap<String, Any> {
                    put("uid", profile.uid)
                    put("email", profile.email)
                    put("username", profile.username)
                    put("alias", profile.alias)
                    put("createdAt", profile.createdAt)
                    put("updatedAt", now)
                    profile.displayName?.let { put("displayName", it) }
                    profile.photoUrl?.let { put("photoUrl", it) }
                }
                users.document(uid).set(patch, SetOptions.merge()).await()
            }

            database.userDao().insertUser(profile)
            profile
        }

    private suspend fun runAuth(block: suspend () -> User): Result<User> = runCatching {
        withContext(Dispatchers.IO) { block() }
    }.recoverCatching { throw it.toAuthFailure() }

    private fun Throwable.toAuthFailure(): Throwable = when (this) {
        is AuthFailure -> this
        is FirebaseAuthInvalidUserException -> AuthFailure("We couldn't find that account.")
        is FirebaseAuthInvalidCredentialsException ->
            AuthFailure("That email or password is incorrect.")
        is FirebaseAuthUserCollisionException ->
            AuthFailure("An account already uses that email.")
        is FirebaseAuthWeakPasswordException ->
            AuthFailure("Choose a password with at least 6 characters.")
        is FirebaseAuthRecentLoginRequiredException ->
            AuthFailure("Please sign in again before deleting your account.")
        is FirebaseNetworkException -> AuthFailure(
            "No internet connection. Check your network and try again."
        )
        is FirebaseException -> AuthFailure("Something went wrong. Please try again.")
        else -> AuthFailure("Something went wrong. Please try again.")
    }

    private companion object {
        const val REAUTH_WINDOW_MS = 5 * 60 * 1000L
        const val DELETE_BATCH_SIZE = 400
        const val MAX_DELETE_ROUNDS = 10

        /**
         * Prefix for the handle a new account gets before it picks one. The leaderboard
         * server falls back to the same string, so a user never appears as two different
         * names depending on which code path ran first.
         */
        const val DEFAULT_ALIAS_PREFIX = "Prayas-"

        val OWNED_SUBCOLLECTIONS = listOf("sessions", "attempts", "bookmarks")

        // Written by the pre-remediation client; an account that has one may still hold
        // documents here, and Play's deletion promise covers them too.
        val LEGACY_SUBCOLLECTIONS = listOf("progress", "quiz_progress", "quiz_attempts")
    }
}

/** A failure whose message is safe to show to the user. */
class AuthFailure(message: String) : Exception(message)

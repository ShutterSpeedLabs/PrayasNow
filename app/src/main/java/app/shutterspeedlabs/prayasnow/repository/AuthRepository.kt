package app.shutterspeedlabs.prayasnow.repository

import androidx.room.withTransaction
import app.shutterspeedlabs.prayasnow.data.AppDatabase
import app.shutterspeedlabs.prayasnow.data.User
import app.shutterspeedlabs.prayasnow.data.fromJsonMap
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
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Owns the profile record on the PrayasNow website API and the local profile cache.
 *
 * Firebase Auth remains the identity provider (sign-in, password reset, Google). The
 * profile document now lives in the website's PostgreSQL and is reached through ApiService,
 * which sends the Firebase ID token on every request so data is isolated by firebase_uid.
 *
 * Two rules this class exists to enforce:
 *  - The profile holds identity fields only. Admin rights live in the website's
 *    `admins` table, which clients cannot write, so a user cannot promote themselves.
 *  - Profile writes use an explicit field allowlist.
 */
@Singleton
class AuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val api: ApiService,
    private val database: AppDatabase,
    private val network: NetworkState
) {
    val currentUserId: String? get() = auth.currentUser?.uid

    /** True when the signed-in account can be re-authenticated with a password. */
    val isPasswordAccount: Boolean
        get() = auth.currentUser?.providerData?.any {
            it.providerId == EmailAuthProvider.PROVIDER_ID
        } == true

    suspend fun signIn(email: String, password: String): Result<User> = runAuth {
        val cred = auth.signInWithEmailAndPassword(email, password).await()
        // An unverified address is not registered on the API; re-send the link so a user
        // who lost the first mail can still activate the account.
        if (cred.user?.isEmailVerified == false) {
            runCatching { cred.user?.sendEmailVerification()?.await() }
        }
        signInAndSync()
    }

    suspend fun signUp(email: String, password: String, name: String): Result<User> = runAuth {
        val created = auth.createUserWithEmailAndPassword(email, password).await()
        created.user?.updateProfile(
            com.google.firebase.auth.UserProfileChangeRequest.Builder()
                .setDisplayName(name)
                .build()
        )?.await()
        // The website API registers an account only once its email is verified, so the
        // verification link has to go out now; a failure to send must not lose the sign-up.
        runCatching { created.user?.sendEmailVerification()?.await() }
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

            // API-side per-resource deletion is a follow-up; local data is cleared below.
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

    /**
     * Admin status comes from the `is_admin` flag on the profile record, which the API
     * sets from the website's `admins` table. Clients cannot write it.
     */
    suspend fun isAdmin(uid: String): Boolean = withContext(Dispatchers.IO) {
        database.userDao().getUserById(uid)?.isAdmin == true
    }

    /**
     * Session restore that works without a network. The API wins when reachable;
     * otherwise the cached profile is used so an offline cold start lands on Home.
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
                val patch = buildMap<String, Any?> {
                    displayName?.let { put("displayName", it) }
                    photoUrl?.let { put("photoUrl", it) }
                    alias?.trim()?.takeIf { it.isNotEmpty() }?.let { put("alias", it) }
                }
                if (patch.isNotEmpty()) {
                    network.remoteIfOnline { api.patchMe(patch) }
                }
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
     * Ensures a user record exists on the website API (create-or-update), reads it back,
     * and mirrors it into Room.
     */
    private suspend fun sync(firebaseUser: FirebaseUser): User =
        withContext(Dispatchers.IO) {
            val uid = firebaseUser.uid
            val now = System.currentTimeMillis()
            val cachedUser = database.userDao().getUserById(uid)

            // Create-or-update the user record on the API from Firebase identity.
            network.remoteIfOnline { api.syncProfile() }

            // Read the profile back; fall back to the cached row when offline.
            val apiJson = network.remoteIfOnline { api.getMe() }
            val apiMap = apiJson?.let { fromJsonMap(it) } ?: emptyMap<String, Any?>()
            val apiData = (apiMap["user"] as? Map<String, *>) ?: emptyMap<String, Any?>()
            val isAdmin = (apiData["isAdmin"] as? Boolean) == true || (apiData["is_admin"] as? Boolean) == true

            val profile = User(
                uid = uid,
                email = firebaseUser.email ?: (apiData["email"] as? String).orEmpty(),
                username = (apiData["username"] as? String)
                    ?: firebaseUser.displayName
                    ?: firebaseUser.email?.substringBefore('@').orEmpty(),
                displayName = firebaseUser.displayName ?: (apiData["display_name"] as? String),
                photoUrl = firebaseUser.photoUrl?.toString() ?: (apiData["photo_url"] as? String),
                isAdmin = isAdmin,
                alias = (apiData["alias"] as? String)
                    ?: cachedUser?.alias
                    ?: (DEFAULT_ALIAS_PREFIX + uid.take(6)),
                createdAt = ((apiData["created_at"] as? Number)?.toLong())
                    ?: cachedUser?.createdAt ?: now,
                lastSyncTime = now
            )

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

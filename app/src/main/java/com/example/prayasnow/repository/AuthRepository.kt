package com.example.prayasnow.repository

import com.example.prayasnow.data.AppDatabase
import com.example.prayasnow.data.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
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
    private val database: AppDatabase
) {
    private val users get() = firestore.collection("users")
    private val admins get() = firestore.collection("admins")

    val currentUserId: String? get() = auth.currentUser?.uid

    suspend fun signIn(email: String, password: String): Result<User> = runAuth {
        auth.signInWithEmailAndPassword(email, password).await()
        signInAndSync()
    }

    suspend fun signInWithUsername(username: String, password: String): Result<User> {
        val email = resolveEmailForUsername(username)
            ?: return Result.failure(AuthFailure("We couldn't find that account."))
        return signIn(email, password)
    }

    suspend fun signUp(email: String, password: String, name: String, username: String): Result<User> = runAuth {
        if (usernameTaken(username)) {
            throw AuthFailure("That username is already taken.")
        }
        auth.createUserWithEmailAndPassword(email, password).await()
        auth.currentUser?.updateProfile(
            com.google.firebase.auth.UserProfileChangeRequest.Builder()
                .setDisplayName(name)
                .build()
        )?.await()
        signInAndSync(username)
    }

    suspend fun signInWithGoogle(idToken: String): Result<User> = runAuth {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        signInAndSync()
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
        withContext(Dispatchers.IO) { auth.sendPasswordResetEmail(email).await() }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        auth.signOut()
        database.userDao().deleteAllUsers()
    }

    /**
     * Admin status comes from the existence of `admins/{uid}`, never from the profile.
     */
    suspend fun isAdmin(uid: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { admins.document(uid).get().await().exists() }.getOrDefault(false)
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

    suspend fun updateProfile(uid: String, displayName: String?, photoUrl: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val patch = buildMap<String, Any?> {
                    displayName?.let { put("displayName", it) }
                    photoUrl?.let { put("photoUrl", it) }
                    put("updatedAt", System.currentTimeMillis())
                }
                users.document(uid).set(patch, SetOptions.merge()).await()
                database.userDao().getUserById(uid)?.let { cached ->
                    database.userDao().updateUser(
                        cached.copy(
                            displayName = displayName ?: cached.displayName,
                            photoUrl = photoUrl ?: cached.photoUrl,
                            lastSyncTime = System.currentTimeMillis()
                        )
                    )
                }
                Unit
            }
        }

    private suspend fun signInAndSync(username: String? = null): User {
        val firebaseUser = auth.currentUser
            ?: throw AuthFailure("Sign-in did not complete. Please try again.")
        return sync(firebaseUser, username)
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

    /** Reads the profile, creates it on first sign-in, and mirrors it into Room. */
    private suspend fun sync(firebaseUser: FirebaseUser, username: String? = null): User =
        withContext(Dispatchers.IO) {
            val uid = firebaseUser.uid
            val snapshot = users.document(uid).get().await()
            val admin = isAdmin(uid)
            val now = System.currentTimeMillis()

            val stored = if (snapshot.exists()) snapshot.data.orEmpty() else emptyMap()
            val resolvedUsername = username
                ?: stored["username"] as? String
                ?: firebaseUser.email?.substringBefore('@').orEmpty()

            val profile = User(
                uid = uid,
                email = firebaseUser.email ?: stored["email"] as? String ?: "",
                username = resolvedUsername,
                displayName = firebaseUser.displayName ?: stored["displayName"] as? String,
                photoUrl = firebaseUser.photoUrl?.toString() ?: stored["photoUrl"] as? String,
                isAdmin = admin,
                createdAt = (stored["createdAt"] as? Number)?.toLong() ?: now,
                lastSyncTime = now
            )

            // Write only the fields this client is allowed to own. `isAdmin` is
            // deliberately absent; it is not part of the profile document at all.
            users.document(uid).set(
                mapOf(
                    "uid" to profile.uid,
                    "email" to profile.email,
                    "username" to profile.username,
                    "displayName" to profile.displayName,
                    "photoUrl" to profile.photoUrl,
                    "createdAt" to profile.createdAt,
                    "updatedAt" to now
                ),
                SetOptions.merge()
            ).await()

            database.userDao().insertUser(profile)
            profile
        }

    private suspend fun resolveEmailForUsername(username: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            users.whereEqualTo("username", username).get().await()
                .documents.firstOrNull()?.getString("email")
        }.getOrNull()
    }

    private suspend fun usernameTaken(username: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            !users.whereEqualTo("username", username).get().await().isEmpty
        }.getOrDefault(false)
    }

    private suspend fun runAuth(block: suspend () -> User): Result<User> = runCatching {
        withContext(Dispatchers.IO) { block() }
    }.recoverCatching { throw it.toAuthFailure() }

    private fun Throwable.toAuthFailure(): Throwable = when (this) {
        is AuthFailure -> this
        is FirebaseAuthInvalidUserException -> AuthFailure("We couldn't find that account.")
        is FirebaseAuthInvalidCredentialsException -> AuthFailure("That email or password is incorrect.")
        is FirebaseAuthUserCollisionException -> AuthFailure("An account already uses that email.")
        else -> AuthFailure("Something went wrong. Please try again.")
    }
}

/** A failure whose message is safe to show to the user. */
class AuthFailure(message: String) : Exception(message)

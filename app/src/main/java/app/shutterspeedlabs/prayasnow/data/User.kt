package app.shutterspeedlabs.prayasnow.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local cache of the signed-in user's Firestore profile.
 *
 * `isAdmin` is a cached projection of whether an `admins/{uid}` document exists. It is
 * never read from the profile document, because a user can edit their own profile.
 */
@Entity(tableName = "users")
data class User(
    @PrimaryKey val uid: String,
    val email: String,
    val username: String = "",
    val displayName: String?,
    val photoUrl: String?,
    val isAdmin: Boolean = false,
    val alias: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastSyncTime: Long = System.currentTimeMillis()
)

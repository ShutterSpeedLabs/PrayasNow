package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shutterspeedlabs.prayasnow.data.User
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.sync.OutboxSync
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthState(
    val isLoading: Boolean = true,
    // True while an auth call is in flight (sign-in, reset, profile save). Kept
    // separate from isLoading so the AppNavigation restore gate never fires
    // mid-session; LoginScreen enables/disables on `isLoading || isBusy`.
    val isBusy: Boolean = false,
    val user: User? = null,
    val error: String? = null,
    val notice: String? = null,
    val isPasswordAccount: Boolean = false,
    val isDeleting: Boolean = false,
    val deleteError: String? = null,
    val accountDeleted: Boolean = false
) {
    val isLoggedIn: Boolean get() = user != null
    val isAdmin: Boolean get() = user?.isAdmin == true
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val outboxSync: OutboxSync
) : ViewModel() {

    private val _authState = MutableStateFlow(AuthState())
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    init {
        viewModelScope.launch {
            val profile = authRepository.refreshProfile()
            _authState.update {
                it.copy(
                    isLoading = false,
                    user = profile,
                    isPasswordAccount = authRepository.isPasswordAccount
                )
            }
            if (profile != null) outboxSync.schedule()
        }
    }

    fun signIn(email: String, password: String) = handle { authRepository.signIn(email, password) }

    fun signUp(email: String, password: String, name: String) =
        handle { authRepository.signUp(email, password, name) }

    fun signInWithGoogle(idToken: String) = handle { authRepository.signInWithGoogle(idToken) }

    fun resetPassword(email: String) {
        _authState.update { it.copy(isBusy = true, error = null, notice = null) }
        viewModelScope.launch {
            authRepository.sendPasswordReset(email)
                .onSuccess {
                    _authState.update { it.copy(isBusy = false, notice = NOTICE_RESET_SENT) }
                }
                .onFailure { e ->
                    _authState.update { it.copy(isBusy = false, error = e.message) }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            _authState.value = AuthState(isLoading = false)
        }
    }

    /** Deletes the account and its data; the app returns to the login screen when done. */
    fun deleteAccount(password: String?) {
        if (_authState.value.isDeleting) return
        _authState.update { it.copy(isDeleting = true, deleteError = null) }
        viewModelScope.launch {
            authRepository.deleteAccount(password)
                .onSuccess {
                    _authState.value = AuthState(
                        isLoading = false,
                        accountDeleted = true,
                        isPasswordAccount = true
                    )
                }
                .onFailure { e ->
                    _authState.update { it.copy(isDeleting = false, deleteError = e.message) }
                }
        }
    }

    fun clearDeleteError() = _authState.update { it.copy(deleteError = null) }

    fun updateUserProfile(
        displayName: String?,
        photoUrl: String? = null,
        alias: String? = null
    ) {
        val uid = _authState.value.user?.uid ?: return
        _authState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            authRepository.updateProfile(uid, displayName, photoUrl, alias)
                .onSuccess {
                    val profile = authRepository.refreshProfile()
                    _authState.update { it.copy(isBusy = false, user = profile) }
                }
                .onFailure { e ->
                    _authState.update { it.copy(isBusy = false, error = e.message) }
                }
        }
    }

    /** Google sign-in aborted at the launcher (canceled or no token); report it. */
    fun onGoogleSignInFailed() {
        _authState.update { it.copy(isBusy = false, error = GOOGLE_SIGN_IN_FAILED) }
    }

    fun clearMessages() = _authState.update { it.copy(error = null, notice = null) }

    private fun handle(call: suspend () -> Result<User>) {
        // accountDeleted cleared here too: it is a one-shot message for the login
        // screen and would otherwise keep showing after the next sign-in.
        _authState.update { it.copy(isBusy = true, error = null, notice = null, accountDeleted = false) }
        viewModelScope.launch {
            call()
                .onSuccess { user ->
                    _authState.update {
                        it.copy(
                            isBusy = false,
                            user = user,
                            isPasswordAccount = authRepository.isPasswordAccount
                        )
                    }
                    // Writes queued before this session belong to this user now.
                    outboxSync.schedule()
                }
                .onFailure { e ->
                    _authState.update { it.copy(isBusy = false, error = e.message) }
                }
        }
    }

    companion object {
        const val NOTICE_RESET_SENT = "Password reset email sent"
        const val GOOGLE_SIGN_IN_FAILED = "Google sign-in failed. Please try again."
    }
}

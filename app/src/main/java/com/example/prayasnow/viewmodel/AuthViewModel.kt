package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.User
import com.example.prayasnow.repository.AuthRepository
import com.example.prayasnow.sync.OutboxSync
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthState(
    val isLoading: Boolean = true,
    val user: User? = null,
    val error: String? = null,
    val notice: String? = null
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
        // FirebaseAuth already persists the session across process death; restoring the
        // profile is all that is needed here. The old stored-password auto-login is gone.
        viewModelScope.launch {
            val profile = authRepository.refreshProfile()
            _authState.update { it.copy(isLoading = false, user = profile) }
        }
    }

    fun signIn(email: String, password: String) = handle { authRepository.signIn(email, password) }

    fun signInWithUsernameOrEmail(usernameOrEmail: String, password: String) =
        if (usernameOrEmail.contains("@")) handle { authRepository.signIn(usernameOrEmail, password) }
        else handle { authRepository.signInWithUsername(usernameOrEmail, password) }

    fun signUp(email: String, password: String, name: String, username: String) =
        handle { authRepository.signUp(email, password, name, username) }

    fun signInWithGoogle(idToken: String) = handle { authRepository.signInWithGoogle(idToken) }

    fun resetPassword(email: String) {
        _authState.update { it.copy(isLoading = true, error = null, notice = null) }
        viewModelScope.launch {
            authRepository.sendPasswordReset(email)
                .onSuccess {
                    _authState.update { it.copy(isLoading = false, notice = NOTICE_RESET_SENT) }
                }
                .onFailure { e ->
                    _authState.update { it.copy(isLoading = false, error = e.message) }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            _authState.value = AuthState(isLoading = false)
        }
    }

    fun updateUserProfile(displayName: String?, photoUrl: String? = null) {
        val uid = _authState.value.user?.uid ?: return
        _authState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            authRepository.updateProfile(uid, displayName, photoUrl)
                .onSuccess {
                    val profile = authRepository.refreshProfile()
                    _authState.update { it.copy(isLoading = false, user = profile) }
                }
                .onFailure { e ->
                    _authState.update { it.copy(isLoading = false, error = e.message) }
                }
        }
    }

    fun clearMessages() = _authState.update { it.copy(error = null, notice = null) }

    private fun handle(call: suspend () -> Result<User>) {
        _authState.update { it.copy(isLoading = true, error = null, notice = null) }
        viewModelScope.launch {
            call()
                .onSuccess { user ->
                    _authState.update { it.copy(isLoading = false, user = user) }
                    // Writes queued before this session belong to this user now.
                    outboxSync.schedule()
                }
                .onFailure { e ->
                    _authState.update { it.copy(isLoading = false, error = e.message) }
                }
        }
    }

    companion object {
        const val NOTICE_RESET_SENT = "Password reset email sent"
    }
}

package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.User
import com.example.prayasnow.repository.AuthRepository
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

data class AuthState(
    val isLoading: Boolean = false,
    val firebaseUser: FirebaseUser? = null,
    val user: User? = null, // Custom User object with role
    val error: String? = null,
    val isLoggedIn: Boolean = false
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {
    
    private val _authState = MutableStateFlow(AuthState())
    val authState: StateFlow<AuthState> = _authState.asStateFlow()
    
    init {
        try {
            // Set up Firebase Auth state listener
            FirebaseAuth.getInstance().addAuthStateListener { firebaseAuth ->
                val currentUser = firebaseAuth.currentUser
                _authState.value = _authState.value.copy(
                    user = currentUser,
                    isLoggedIn = currentUser != null
                )
                println("Firebase Auth State Changed: user=${currentUser?.email}, isLoggedIn=${currentUser != null}")
            }
            
            // Try auto-login with stored credentials
            tryAutoLogin()
        } catch (e: Exception) {
            println("Error in AuthViewModel init: ${e.message}")
            // Continue without auto-login if there's an error
        }
    }
    
    private fun tryAutoLogin() {
        viewModelScope.launch {
            // Only try auto-login if not already logged in
            if (!authState.value.isLoggedIn) {
                val storedCredentials = authRepository.getStoredCredentials()
                if (storedCredentials != null) {
                    signInWithUsernameOrEmail(storedCredentials.emailOrUsername, storedCredentials.password)
                }
            }
        }
    }
    
    fun signInWithEmailAndPassword(email: String, password: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null)
            
            authRepository.signInWithEmailAndPassword(email, password)
                .onSuccess { user ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        user = user,
                        isLoggedIn = true
                    )
                }
                .onFailure { exception ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        error = exception.message
                    )
                }
        }
    }
    
    fun signInWithUsernameOrEmail(usernameOrEmail: String, password: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null)
            
            authRepository.signInWithUsernameOrEmail(usernameOrEmail, password)
                .onSuccess { user ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        user = user,
                        isLoggedIn = true
                    )
                }
                .onFailure { exception ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        error = exception.message
                    )
                }
        }
    }
    
    fun signUpWithEmailAndPassword(email: String, password: String, name: String, username: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null)
            
            authRepository.signUpWithEmailAndPassword(email, password, name, username)
                .onSuccess { user ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        user = user,
                        isLoggedIn = true
                    )
                }
                .onFailure { exception ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        error = exception.message
                    )
                }
        }
    }
    
    fun signInWithGoogle(idToken: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null)
            
            authRepository.signInWithGoogle(idToken)
                .onSuccess { user ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        user = user,
                        isLoggedIn = true
                    )
                }
                .onFailure { exception ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        error = exception.message
                    )
                }
        }
    }
    
    fun resetPassword(email: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null)
            
            authRepository.resetPassword(email)
                .onSuccess {
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        error = "Password reset email sent successfully"
                    )
                }
                .onFailure { exception ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        error = exception.message
                    )
                }
        }
    }
    
    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            _authState.value = AuthState()
        }
    }
    
    fun updateUserProfile(displayName: String?, photoUrl: String? = null) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null)
            
            try {
                val currentUser = _authState.value.user
                if (currentUser != null) {
                    val updatedUser = User(
                        uid = currentUser.uid,
                        email = currentUser.email ?: "",
                        displayName = displayName ?: currentUser.displayName,
                        photoUrl = photoUrl ?: currentUser.photoUrl?.toString(),
                        role = "USER", // Default role
                        isActive = true
                    )
                    
                    authRepository.updateUserProfile(updatedUser)
                    
                    // Update the auth state with new user data
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        user = currentUser.apply {
                            // Update the FirebaseUser properties
                            currentUser.updateProfile(
                                com.google.firebase.auth.UserProfileChangeRequest.Builder()
                                    .setDisplayName(displayName)
                                    .setPhotoUri(photoUrl?.let { android.net.Uri.parse(it) })
                                    .build()
                            ).await()
                        }
                    )
                }
            } catch (e: Exception) {
                _authState.value = _authState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to update profile"
                )
            }
        }
    }
    
    fun clearError() {
        _authState.value = _authState.value.copy(error = null)
    }
    
    suspend fun getStoredCredentials() = authRepository.getStoredCredentials()
    
    fun createAdminUser(email: String, password: String, name: String) {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null)
            
            authRepository.createAdminUser(email, password, name)
                .onSuccess { user ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        user = user,
                        isLoggedIn = true
                    )
                }
                .onFailure { exception ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        error = exception.message
                    )
                }
        }
    }
    
    fun createTestUser() {
        viewModelScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null)
            
            authRepository.createTestUser()
                .onSuccess { user ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        user = user,
                        isLoggedIn = true
                    )
                }
                .onFailure { exception ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        error = exception.message
                    )
                }
        }
    }
} 
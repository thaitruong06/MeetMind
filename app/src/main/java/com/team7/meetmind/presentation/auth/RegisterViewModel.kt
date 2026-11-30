package com.team7.meetmind.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.team7.meetmind.domain.usecase.auth.RegisterUseCase
import com.team7.meetmind.domain.usecase.auth.GoogleLoginUseCase
import com.team7.meetmind.presentation.common.toUserMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RegisterUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class RegisterViewModel(
    private val registerUseCase: RegisterUseCase,
    private val googleLoginUseCase: GoogleLoginUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    fun onRegisterClick(name: String, email: String, password: String, confirmPassword: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            registerUseCase(name, email, password, confirmPassword)
                // Firebase Ä‘Äƒng nháº­p luÃ´n sau khi Ä‘Äƒng kÃ½: navigation tá»± chuyá»ƒn vÃ o app.
                .onSuccess { _uiState.update { it.copy(isLoading = false) } }
                .onFailure { error ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = error.toUserMessage()) }
                }
        }
    }

    fun onErrorShown() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun onGoogleSignInStarted() { _uiState.update { it.copy(isLoading = true, errorMessage = null) } }
    fun onGoogleSignInCancelled() { _uiState.update { it.copy(isLoading = false) } }
    fun onGoogleSignInError(message: String) { _uiState.update { it.copy(isLoading = false, errorMessage = message) } }
    fun onGoogleIdToken(token: String) {
        viewModelScope.launch {
            googleLoginUseCase(token)
                .onSuccess { _uiState.update { it.copy(isLoading = false) } }
                .onFailure { error -> _uiState.update { it.copy(isLoading = false, errorMessage = error.toUserMessage()) } }
        }
    }
}

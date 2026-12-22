package com.team7.meetmind.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestore
import com.team7.meetmind.data.local.CloudSyncPreferences
import com.team7.meetmind.domain.model.SessionState
import com.team7.meetmind.domain.usecase.auth.LogoutUseCase
import com.team7.meetmind.domain.usecase.auth.ObserveSessionUseCase
import com.team7.meetmind.domain.repository.AuthRepository
import com.team7.meetmind.presentation.theme.ThemeMode
import com.team7.meetmind.presentation.theme.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class SettingsUiState(
    val userLabel: String = "Tài khoản",
    val cloudSyncEnabled: Boolean = true,
    val isLoggingOut: Boolean = false,
    val avatarBase64: String? = null,
    val isUpdatingAvatar: Boolean = false,
    val message: String? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM
)

class SettingsViewModel(
    observeSession: ObserveSessionUseCase,
    private val logoutUseCase: LogoutUseCase,
    private val authRepository: AuthRepository,
    private val themePreferences: ThemePreferences,
    private val cloudSyncPreferences: CloudSyncPreferences,
    private val firestore: FirebaseFirestore
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { themePreferences.mode.collect { mode -> _uiState.update { it.copy(themeMode = mode) } } }
        viewModelScope.launch {
            cloudSyncPreferences.cloudSyncEnabled.collect { enabled ->
                _uiState.update { it.copy(cloudSyncEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            observeSession().collect { session ->
                if (session is SessionState.Authenticated) {
                    _uiState.update { it.copy(userLabel = session.user.label, avatarBase64 = session.user.avatarBase64) }
                }
            }
        }
    }

    fun onThemeModeChange(mode: ThemeMode) {
        viewModelScope.launch { themePreferences.setMode(mode) }
    }

    fun onAvatarSelected(bytes: ByteArray) {
        if (_uiState.value.isUpdatingAvatar) return
        _uiState.update { it.copy(isUpdatingAvatar = true, message = null) }
        viewModelScope.launch {
            authRepository.updateAvatar(bytes).fold(
                onSuccess = { _uiState.update { it.copy(isUpdatingAvatar = false, message = "Đã cập nhật ảnh đại diện") } },
                onFailure = { error -> _uiState.update { it.copy(isUpdatingAvatar = false, message = error.message ?: "Không thể cập nhật ảnh") } }
            )
        }
    }

    fun onAvatarSelectionCancelled() { _uiState.update { it.copy(message = "Bạn chưa chọn ảnh đại diện") } }
    fun onAvatarReadFailed(message: String) { _uiState.update { it.copy(message = message) } }
    fun clearMessage() { _uiState.update { it.copy(message = null) } }

    fun onCloudSyncChange(enabled: Boolean) {
        val previous = _uiState.value.cloudSyncEnabled
        if (previous == enabled) return
        _uiState.update { it.copy(cloudSyncEnabled = enabled) }
        viewModelScope.launch {
            runCatching {
                if (enabled) {
                    firestore.enableNetwork().await()
                } else {
                    firestore.disableNetwork().await()
                }
                cloudSyncPreferences.setCloudSyncEnabled(enabled)
            }.onSuccess {
                val feedback = if (enabled) {
                    "Đã bật đồng bộ Cloud với Firestore"
                } else {
                    "Đã tắt đồng bộ Cloud · Dữ liệu lưu tạm trên máy"
                }
                _uiState.update { it.copy(message = feedback) }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        cloudSyncEnabled = previous,
                        message = error.message ?: "Không thể thay đổi trạng thái đồng bộ Cloud"
                    )
                }
            }
        }
    }

    fun onLogoutClick() {
        if (_uiState.value.isLoggingOut) return
        _uiState.update { it.copy(isLoggingOut = true) }
        viewModelScope.launch {
            // Đăng xuất xong, phiên đổi sang "chưa đăng nhập" và navigation tự đưa về màn hình đăng nhập.
            logoutUseCase()
            _uiState.update { it.copy(isLoggingOut = false) }
        }
    }
}

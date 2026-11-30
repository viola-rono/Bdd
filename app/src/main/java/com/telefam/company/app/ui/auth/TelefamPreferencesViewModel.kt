package com.telefam.company.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.telefam.company.app.data.repository.AppThemeMode
import com.telefam.company.app.data.repository.PrivacyOptionScope
import com.telefam.company.app.data.repository.TelefamAuthRepository
import com.telefam.company.app.data.repository.TelefamAuthResult
import com.telefam.company.app.data.repository.TelefamChatThemeId
import com.telefam.company.app.data.repository.TelefamChatThemePreference
import com.telefam.company.app.data.repository.TelefamPreferencesRepository
import com.telefam.company.app.data.repository.TelefamPrivacySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TelefamPreferencesUiState(
    val privacySettings: TelefamPrivacySettings = TelefamPrivacySettings(),
    val isRefreshingPrivacy: Boolean = false,
    val isSavingPrivacy: Boolean = false,
    val privacyQueuedOffline: Boolean = false,
    val privacyNotice: String? = null,
    val chatTheme: TelefamChatThemePreference = TelefamChatThemePreference(),
    val isRefreshingTheme: Boolean = false,
    val isSavingTheme: Boolean = false,
    val themeQueuedOffline: Boolean = false,
    val themeNotice: String? = null
)

class TelefamPreferencesViewModel(
    private val repository: TelefamPreferencesRepository,
    private val authRepository: TelefamAuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TelefamPreferencesUiState(
            privacySettings = repository.loadCachedPrivacySettings(),
            privacyQueuedOffline = repository.hasPendingPrivacySync(),
            chatTheme = repository.loadCachedChatTheme(),
            themeQueuedOffline = repository.hasPendingThemeSync()
        )
    )
    val uiState: StateFlow<TelefamPreferencesUiState> = _uiState.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshAll() {
        refreshPrivacySettings()
        refreshChatTheme()
    }

    fun refreshPrivacySettings() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingPrivacy = true, privacyNotice = null) }
            when (val res = repository.fetchPrivacySettings()) {
                is TelefamAuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            privacySettings = res.data,
                            isRefreshingPrivacy = false,
                            privacyQueuedOffline = repository.hasPendingPrivacySync(),
                            privacyNotice = null
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isRefreshingPrivacy = false,
                            privacyQueuedOffline = repository.hasPendingPrivacySync(),
                            privacyNotice = res.userMessage
                        )
                    }
                }
            }
        }
    }

    fun refreshChatTheme() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingTheme = true, themeNotice = null) }
            when (val res = repository.fetchChatTheme()) {
                is TelefamAuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            chatTheme = res.data,
                            isRefreshingTheme = false,
                            themeQueuedOffline = repository.hasPendingThemeSync(),
                            themeNotice = null
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isRefreshingTheme = false,
                            themeQueuedOffline = repository.hasPendingThemeSync(),
                            themeNotice = res.userMessage
                        )
                    }
                }
            }
        }
    }

    fun updateScreenshotScope(scope: PrivacyOptionScope) {
        updatePrivacy { it.copy(whoCanScreenshot = scope) }
    }

    fun updateOnlineIndicators(scope: PrivacyOptionScope) {
        updatePrivacy { it.copy(onlineIndicators = scope) }
    }

    fun updateTypingIndicators(scope: PrivacyOptionScope) {
        updatePrivacy { it.copy(typingIndicators = scope) }
    }

    fun updateReadReceipt(enabled: Boolean) {
        updatePrivacy { it.copy(readReceipt = enabled) }
    }

    fun updateForwardMessage(scope: PrivacyOptionScope) {
        updatePrivacy { it.copy(forwardMessage = scope) }
    }

    fun updateCopyMessage(scope: PrivacyOptionScope) {
        updatePrivacy { it.copy(copyMessage = scope) }
    }

    fun updateSaveMedia(scope: PrivacyOptionScope) {
        updatePrivacy { it.copy(saveMedia = scope) }
    }

    fun updateMessageRequest(enabled: Boolean) {
        updatePrivacy { it.copy(messageRequest = enabled) }
    }

    fun updateAllowCalls(scope: PrivacyOptionScope) {
        updatePrivacy { it.copy(allowCalls = scope) }
    }

    private fun updatePrivacy(transform: (TelefamPrivacySettings) -> TelefamPrivacySettings) {
        val next = transform(_uiState.value.privacySettings)
        _uiState.update {
            it.copy(
                privacySettings = next,
                isSavingPrivacy = true,
                privacyNotice = null
            )
        }
        viewModelScope.launch {
            val outcome = repository.savePrivacySettingsOfflineFirst(next)
            _uiState.update {
                it.copy(
                    privacySettings = outcome.data,
                    isSavingPrivacy = false,
                    privacyQueuedOffline = outcome.queuedOffline,
                    privacyNotice = outcome.errorMessage
                )
            }
        }
    }

    fun selectChatTheme(themeId: TelefamChatThemeId, currentColorMode: AppThemeMode) {
        val next = TelefamChatThemePreference(themeId = themeId, colorMode = currentColorMode)
        _uiState.update {
            it.copy(
                chatTheme = next,
                isSavingTheme = true,
                themeNotice = null
            )
        }
        viewModelScope.launch {
            val outcome = repository.saveChatThemeOfflineFirst(next)
            _uiState.update {
                it.copy(
                    chatTheme = outcome.data,
                    isSavingTheme = false,
                    themeQueuedOffline = outcome.queuedOffline,
                    themeNotice = outcome.errorMessage
                )
            }
        }
    }

    fun syncColorModeWithChatTheme(colorMode: AppThemeMode) {
        val current = _uiState.value.chatTheme
        if (current.colorMode == colorMode) return
        selectChatTheme(current.themeId, colorMode)
    }

    fun retryPrivacySync() {
        val current = _uiState.value.privacySettings
        _uiState.update { it.copy(isSavingPrivacy = true, privacyNotice = null) }
        viewModelScope.launch {
            val outcome = repository.savePrivacySettingsOfflineFirst(current)
            _uiState.update {
                it.copy(
                    privacySettings = outcome.data,
                    isSavingPrivacy = false,
                    privacyQueuedOffline = outcome.queuedOffline,
                    privacyNotice = outcome.errorMessage
                )
            }
        }
    }

    fun retryThemeSync() {
        val current = _uiState.value.chatTheme
        _uiState.update { it.copy(isSavingTheme = true, themeNotice = null) }
        viewModelScope.launch {
            val outcome = repository.saveChatThemeOfflineFirst(current)
            _uiState.update {
                it.copy(
                    chatTheme = outcome.data,
                    isSavingTheme = false,
                    themeQueuedOffline = outcome.queuedOffline,
                    themeNotice = outcome.errorMessage
                )
            }
        }
    }

    fun resolveCurrentUserDisplayName(authState: TelefamAuthUiState): String {
        val savedName = authState.savedProfile?.fullName?.trim().orEmpty()
        if (savedName.isNotEmpty()) return savedName
        val cachedName = authRepository.restoreProfile()?.fullName?.trim().orEmpty()
        if (cachedName.isNotEmpty()) return cachedName
        val savedUsername = authState.savedProfile?.username?.trim().orEmpty()
        if (savedUsername.isNotEmpty()) return savedUsername
        val email = authState.email.ifBlank { authState.activeSession?.email.orEmpty() }
        val derived = authRepository.deriveNameAndUsernameFromEmail(email).first.trim()
        return derived.ifEmpty { "Telefam Member" }
    }

    fun dismissPrivacyNotice() {
        _uiState.update { it.copy(privacyNotice = null) }
    }

    fun dismissThemeNotice() {
        _uiState.update { it.copy(themeNotice = null) }
    }

    class Factory(
        private val repository: TelefamPreferencesRepository,
        private val authRepository: TelefamAuthRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TelefamPreferencesViewModel(repository, authRepository) as T
        }
    }
}

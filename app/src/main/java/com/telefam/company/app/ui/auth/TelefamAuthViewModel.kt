package com.telefam.company.app.ui.auth

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.telefam.company.app.data.repository.ActiveSession
import com.telefam.company.app.data.repository.AppThemeMode
import com.telefam.company.app.data.repository.TelefamAuthRepository
import com.telefam.company.app.data.repository.TelefamAuthResult
import com.telefam.company.app.data.repository.TelefamProfile
import com.telefam.company.app.engine.TelefamNativeBridge
import com.telefam.company.app.security.CountryPhoneSpec
import com.telefam.company.app.security.SanitizedAvatar
import com.telefam.company.app.security.TelefamCountryDirectory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

enum class AuthStage {
    EMAIL,
    OTP,
    PROFILE_SETUP,
    HOME
}

enum class HomeTab {
    CHATS,
    CONTACTS,
    POST,
    FEEDS,
    PROFILE
}

data class ProfileSetupState(
    val fullName: String = "",
    val username: String = "",
    val selectedCountry: CountryPhoneSpec = TelefamCountryDirectory.countries.first(),
    val phoneNumber: String = "",
    val gender: String = "",
    val dateOfBirth: String = "",
    val birthYear: Int? = null,
    val birthMonth: Int? = null,
    val birthDay: Int? = null,
    val location: String = "",
    val bio: String = "",
    val avatarBitmap: Bitmap? = null,
    val pendingCropBitmap: Bitmap? = null,
    val sanitizedAvatar: SanitizedAvatar? = null
)

data class TelefamAuthUiState(
    val stage: AuthStage = AuthStage.EMAIL,
    val email: String = "",
    val otpDigits: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val cooldownRemainingSec: Long = 0L,
    val activeSession: ActiveSession? = null,
    val profileSetup: ProfileSetupState = ProfileSetupState(),
    val savedProfile: TelefamProfile? = null,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val activeHomeTab: HomeTab = HomeTab.CHATS,
    val comingSoonNotice: String? = null
) {
    val canResend: Boolean get() = cooldownRemainingSec <= 0L && !isLoading
    val formattedCooldown: String get() {
        val total = cooldownRemainingSec.coerceAtLeast(0L)
        val hours = total / 3600L
        val minutes = (total % 3600L) / 60L
        val seconds = total % 60L
        return if (hours > 0L) {
            "%02d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }
}

class TelefamAuthViewModel(
    private val repository: TelefamAuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TelefamAuthUiState(
            themeMode = repository.readThemeMode(),
            profileSetup = ProfileSetupState(selectedCountry = repository.suggestCountry())
        )
    )
    val uiState: StateFlow<TelefamAuthUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var noticeJob: Job? = null

    init {
        restoreOfflineStateFast()
    }

    private fun restoreOfflineStateFast() {
        val existingSession = repository.restoreSession() ?: return
        val cachedProfile = repository.restoreProfile()
        if (existingSession.profileCompleted || cachedProfile != null) {
            _uiState.update {
                it.copy(
                    stage = AuthStage.HOME,
                    email = existingSession.email,
                    activeSession = existingSession,
                    savedProfile = cachedProfile
                )
            }
        } else {
            val (autoName, autoUser) = repository.deriveNameAndUsernameFromEmail(existingSession.email)
            _uiState.update { state ->
                state.copy(
                    stage = AuthStage.PROFILE_SETUP,
                    email = existingSession.email,
                    activeSession = existingSession,
                    profileSetup = state.profileSetup.copy(
                        fullName = autoName,
                        username = autoUser
                    )
                )
            }
        }
    }

    fun onEmailChanged(newEmail: String) {
        _uiState.update { it.copy(email = newEmail, errorMessage = null) }
    }

    fun onOtpChanged(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(otpDigits = digits, errorMessage = null) }
    }

    fun sendOtp() {
        val email = _uiState.value.email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid email address.") }
            return
        }

        val currentCooldown = repository.inspectCooldown(email)
        if (!currentCooldown.allowed) {
            _uiState.update {
                it.copy(
                    stage = AuthStage.OTP,
                    cooldownRemainingSec = currentCooldown.remainingSeconds,
                    errorMessage = "Too many requests. Please wait before trying again."
                )
            }
            startCooldownTicker(currentCooldown.remainingSeconds)
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.sendOtp(email)) {
                is TelefamAuthResult.Success -> {
                    val seconds = res.data.remainingSeconds
                    _uiState.update {
                        it.copy(
                            stage = AuthStage.OTP,
                            email = email,
                            otpDigits = "",
                            isLoading = false,
                            errorMessage = null,
                            cooldownRemainingSec = seconds
                        )
                    }
                    startCooldownTicker(seconds)
                }
                is TelefamAuthResult.Failure -> {
                    val cooldown = repository.inspectCooldown(email)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = res.userMessage,
                            cooldownRemainingSec = cooldown.remainingSeconds
                        )
                    }
                    if (cooldown.remainingSeconds > 0L) {
                        startCooldownTicker(cooldown.remainingSeconds)
                    }
                }
            }
        }
    }

    fun resendOtp() {
        if (!_uiState.value.canResend) return
        sendOtp()
    }

    fun verifyOtp() {
        val state = _uiState.value
        if (state.otpDigits.length != 6) {
            _uiState.update { it.copy(errorMessage = "Please enter the 6-digit verification code.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.verifyOtp(state.email, state.otpDigits)) {
                is TelefamAuthResult.Success -> routeAfterVerification(res.data)
                is TelefamAuthResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.userMessage) }
                }
            }
        }
    }

    fun handleVerificationDeepLink(token: String?, email: String?) {
        val cleanToken = token?.trim().orEmpty()
        val cleanEmail = email?.trim().orEmpty()
        if (cleanToken.length != 64 || cleanEmail.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, email = cleanEmail) }
            when (val res = repository.verifyEmailLink(cleanToken, cleanEmail)) {
                is TelefamAuthResult.Success -> {
                    val outcome = res.data
                    if (outcome.session != null) {
                        routeAfterVerification(outcome.session)
                    } else {
                        timerJob?.cancel()
                        val existing = outcome.profileCompleted
                        val (autoName, autoUser) = repository.deriveNameAndUsernameFromEmail(cleanEmail)
                        _uiState.update { state ->
                            state.copy(
                                stage = if (existing) AuthStage.HOME else AuthStage.PROFILE_SETUP,
                                isLoading = false,
                                errorMessage = null,
                                profileSetup = if (existing) state.profileSetup else state.profileSetup.copy(
                                    fullName = state.profileSetup.fullName.ifBlank { autoName },
                                    username = state.profileSetup.username.ifBlank { autoUser }
                                )
                            )
                        }
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.userMessage) }
                }
            }
        }
    }

    fun continueWithGoogle(activityContext: Context) {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.signInWithGoogle(activityContext)) {
                is TelefamAuthResult.Success -> routeAfterVerification(res.data)
                is TelefamAuthResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.userMessage) }
                }
            }
        }
    }

    private fun routeAfterVerification(session: ActiveSession) {
        timerJob?.cancel()
        val cachedProfile = repository.restoreProfile()
        val isExistingComplete = session.profileCompleted || cachedProfile != null
        if (isExistingComplete) {
            _uiState.update {
                it.copy(
                    stage = AuthStage.HOME,
                    email = session.email,
                    isLoading = false,
                    errorMessage = null,
                    activeSession = session,
                    savedProfile = cachedProfile
                )
            }
        } else {
            val (autoName, autoUser) = repository.deriveNameAndUsernameFromEmail(session.email)
            _uiState.update { state ->
                state.copy(
                    stage = AuthStage.PROFILE_SETUP,
                    email = session.email,
                    isLoading = false,
                    errorMessage = null,
                    activeSession = session,
                    profileSetup = state.profileSetup.copy(
                        fullName = state.profileSetup.fullName.ifBlank { autoName },
                        username = state.profileSetup.username.ifBlank { autoUser },
                        selectedCountry = repository.suggestCountry()
                    )
                )
            }
        }
    }

    fun onFullNameChanged(value: String) {
        _uiState.update {
            it.copy(
                errorMessage = null,
                profileSetup = it.profileSetup.copy(fullName = value.take(80))
            )
        }
    }

    fun onUsernameChanged(value: String) {
        val sanitized = value.lowercase().filter { c -> c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '.' }.take(30)
        _uiState.update {
            it.copy(
                errorMessage = null,
                profileSetup = it.profileSetup.copy(username = sanitized)
            )
        }
    }

    fun onCountrySelected(country: CountryPhoneSpec) {
        _uiState.update {
            it.copy(
                errorMessage = null,
                profileSetup = it.profileSetup.copy(selectedCountry = country)
            )
        }
    }

    fun onPhoneChanged(value: String) {
        val digits = value.filter { it.isDigit() }.take(15)
        _uiState.update {
            it.copy(
                errorMessage = null,
                profileSetup = it.profileSetup.copy(phoneNumber = digits)
            )
        }
    }

    fun onGenderSelected(gender: String) {
        _uiState.update {
            it.copy(
                errorMessage = null,
                profileSetup = it.profileSetup.copy(gender = gender)
            )
        }
    }

    fun onDateOfBirthSelected(year: Int, month1Based: Int, day: Int) {
        val formatted = "%04d-%02d-%02d".format(year, month1Based, day)
        _uiState.update {
            it.copy(
                errorMessage = null,
                profileSetup = it.profileSetup.copy(
                    dateOfBirth = formatted,
                    birthYear = year,
                    birthMonth = month1Based,
                    birthDay = day
                )
            )
        }
    }

    fun onLocationChanged(value: String) {
        _uiState.update {
            it.copy(
                errorMessage = null,
                profileSetup = it.profileSetup.copy(location = value.take(100))
            )
        }
    }

    fun onBioChanged(value: String) {
        _uiState.update {
            it.copy(
                errorMessage = null,
                profileSetup = it.profileSetup.copy(bio = value.take(150))
            )
        }
    }

    fun onPhotoPicked(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            val bitmap = runCatching { repository.mediaSanitizer.loadPreviewBitmap(uri) }.getOrNull()
            if (bitmap == null) {
                _uiState.update {
                    it.copy(errorMessage = "An error has occurred while processing the photo.")
                }
            } else {
                _uiState.update {
                    it.copy(profileSetup = it.profileSetup.copy(pendingCropBitmap = bitmap))
                }
            }
        }
    }

    fun onCropConfirmed(scale: Float, offsetXFraction: Float, offsetYFraction: Float) {
        val source = _uiState.value.profileSetup.pendingCropBitmap ?: return
        viewModelScope.launch {
            val sanitized = runCatching {
                repository.mediaSanitizer.cropAndSanitize(source, scale, offsetXFraction, offsetYFraction)
            }.getOrNull()
            if (sanitized == null) {
                _uiState.update {
                    it.copy(
                        errorMessage = "An error has occurred while processing the photo.",
                        profileSetup = it.profileSetup.copy(pendingCropBitmap = null)
                    )
                }
            } else {
                val preview = repository.mediaSanitizer.loadCachedAvatarBitmap()
                _uiState.update {
                    it.copy(
                        profileSetup = it.profileSetup.copy(
                            pendingCropBitmap = null,
                            avatarBitmap = preview,
                            sanitizedAvatar = sanitized
                        )
                    )
                }
            }
        }
    }

    fun onCropCancelled() {
        _uiState.update {
            it.copy(profileSetup = it.profileSetup.copy(pendingCropBitmap = null))
        }
    }

    fun submitProfileSetup() {
        val ps = _uiState.value.profileSetup
        val fullName = ps.fullName.trim()
        val username = ps.username.trim()
        val location = ps.location.trim()
        val bio = ps.bio.trim()

        if (fullName.length < 2 || username.length < 3 || ps.gender.isBlank() ||
            ps.dateOfBirth.isBlank() || location.isBlank()
        ) {
            _uiState.update { it.copy(errorMessage = "Please complete all required fields.") }
            return
        }

        if (!TelefamCountryDirectory.isValidPhoneForCountry(ps.phoneNumber, ps.selectedCountry)) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid phone number for the selected country.") }
            return
        }

        val cal = Calendar.getInstance()
        val by = ps.birthYear ?: 0
        val bm = ps.birthMonth ?: 0
        val bd = ps.birthDay ?: 0
        val is13Plus = TelefamNativeBridge.validateAge13Plus(
            birthYear = by,
            birthMonth = bm,
            birthDay = bd,
            currentYear = cal.get(Calendar.YEAR),
            currentMonth = cal.get(Calendar.MONTH) + 1,
            currentDay = cal.get(Calendar.DAY_OF_MONTH)
        )
        if (!is13Plus) {
            _uiState.update { it.copy(errorMessage = "You must be at least 13 years old.") }
            return
        }

        val normalizedPhone = TelefamCountryDirectory.normalizeNationalDigits(ps.phoneNumber)
        val profile = TelefamProfile(
            fullName = fullName,
            username = username,
            countryCode = ps.selectedCountry.dialCode,
            phoneNumber = normalizedPhone,
            gender = ps.gender,
            dateOfBirth = ps.dateOfBirth,
            location = location,
            bio = bio,
            avatarFingerprint = ps.sanitizedAvatar?.fingerprint
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.submitProfileSetup(profile, ps.sanitizedAvatar)) {
                is TelefamAuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            stage = AuthStage.HOME,
                            isLoading = false,
                            errorMessage = null,
                            savedProfile = res.data
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.userMessage) }
                }
            }
        }
    }

    fun toggleTheme(currentlyDark: Boolean): AppThemeMode {
        val next = if (currentlyDark) AppThemeMode.LIGHT else AppThemeMode.DARK
        repository.saveThemeMode(next)
        _uiState.update { it.copy(themeMode = next) }
        return next
    }

    fun selectHomeTab(tab: HomeTab) {
        _uiState.update { it.copy(activeHomeTab = tab) }
    }

    fun showComingSoon() {
        noticeJob?.cancel()
        _uiState.update { it.copy(comingSoonNotice = "Coming soon") }
        noticeJob = viewModelScope.launch {
            delay(2000L)
            _uiState.update { it.copy(comingSoonNotice = null) }
        }
    }

    fun changeEmail() {
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                stage = AuthStage.EMAIL,
                otpDigits = "",
                errorMessage = null,
                isLoading = false
            )
        }
    }

    fun signOut() {
        timerJob?.cancel()
        viewModelScope.launch {
            repository.logoutAndClearSession()
        }
        _uiState.value = TelefamAuthUiState(
            themeMode = repository.readThemeMode(),
            profileSetup = ProfileSetupState(selectedCountry = repository.suggestCountry())
        )
    }

    private fun startCooldownTicker(initialSeconds: Long) {
        timerJob?.cancel()
        if (initialSeconds <= 0L) return
        timerJob = viewModelScope.launch {
            var remaining = initialSeconds
            while (remaining > 0L) {
                delay(1000L)
                remaining -= 1L
                _uiState.update { it.copy(cooldownRemainingSec = remaining) }
            }
        }
    }

    class Factory(private val repository: TelefamAuthRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TelefamAuthViewModel(repository) as T
        }
    }
}

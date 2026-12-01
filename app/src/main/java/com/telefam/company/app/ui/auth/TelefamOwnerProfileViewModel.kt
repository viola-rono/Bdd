package com.telefam.company.app.ui.auth

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.telefam.company.app.data.repository.ContactsTab
import com.telefam.company.app.data.repository.DiscoverUser
import com.telefam.company.app.data.repository.RelationshipState
import com.telefam.company.app.data.repository.TelefamAuthRepository
import com.telefam.company.app.data.repository.TelefamAuthResult
import com.telefam.company.app.data.repository.TelefamContactsRepository
import com.telefam.company.app.data.repository.TelefamProfile
import com.telefam.company.app.engine.TelefamNativeBridge
import com.telefam.company.app.security.CountryPhoneSpec
import com.telefam.company.app.security.MediaUploadKind
import com.telefam.company.app.security.SanitizedMediaUpload
import com.telefam.company.app.security.TelefamCountryDirectory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

enum class OwnerProfilePostTab {
    POSTS,
    REPOSTS,
    LOCKED,
    SAVED
}

enum class FollowListKind {
    FOLLOWERS,
    FOLLOWING
}

data class EditProfileDraft(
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
    val errorMessage: String? = null,
    val isSaving: Boolean = false
)

data class TelefamOwnerProfileUiState(
    val profile: TelefamProfile? = null,
    val fallbackEmail: String = "",
    val avatarBitmap: Bitmap? = null,
    val backgroundBitmaps: List<Bitmap> = emptyList(),
    val pendingCropBitmap: Bitmap? = null,
    val isRefreshing: Boolean = false,
    val isProcessingMedia: Boolean = false,
    val activePostTab: OwnerProfilePostTab = OwnerProfilePostTab.POSTS,
    val showEditDialog: Boolean = false,
    val editDraft: EditProfileDraft = EditProfileDraft(),
    val showBackgroundsSheet: Boolean = false,
    val activeFollowSheet: FollowListKind? = null,
    val followListUsers: List<DiscoverUser> = emptyList(),
    val isFollowListLoading: Boolean = false,
    val noticeMessage: String? = null
) {
    val displayName: String
        get() = profile?.fullName?.takeIf { it.isNotBlank() }
            ?: fallbackEmail.substringBefore('@').ifBlank { "Telefam User" }

    val displayUsername: String
        get() = profile?.username?.takeIf { it.isNotBlank() }
            ?: fallbackEmail.substringBefore('@').lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }

    val displayBio: String
        get() = profile?.bio.orEmpty()

    val followersCount: Int
        get() = profile?.followersCount ?: 0

    val followingCount: Int
        get() = profile?.followingCount ?: 0
}

class TelefamOwnerProfileViewModel(
    private val authRepository: TelefamAuthRepository,
    private val contactsRepository: TelefamContactsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TelefamOwnerProfileUiState())
    val uiState: StateFlow<TelefamOwnerProfileUiState> = _uiState.asStateFlow()

    private val backgroundUploadsCache = mutableListOf<SanitizedMediaUpload>()
    private var noticeJob: Job? = null

    fun onPaneVisible() {
        val session = authRepository.restoreSession()
        val cachedProfile = authRepository.restoreProfile()
        val cachedAvatar = authRepository.mediaSanitizer.loadCachedAvatarBitmap()
        val cachedBackgrounds = authRepository.mediaSanitizer.loadCachedBackgroundBitmaps()
        val derivedCounts = deriveCountsFromLocalContacts(cachedProfile)

        _uiState.update {
            it.copy(
                profile = derivedCounts,
                fallbackEmail = session?.email.orEmpty(),
                avatarBitmap = cachedAvatar,
                backgroundBitmaps = cachedBackgrounds
            )
        }
        refreshProfile(showSpinner = false)
    }

    fun refreshProfile(showSpinner: Boolean = true) {
        viewModelScope.launch {
            if (showSpinner) {
                _uiState.update { it.copy(isRefreshing = true) }
            }
            val synced = authRepository.refreshOwnerProfile()
            val refreshedCounts = deriveCountsFromLocalContacts(synced)
            val cachedAvatar = authRepository.mediaSanitizer.loadCachedAvatarBitmap()
            val cachedBackgrounds = authRepository.mediaSanitizer.loadCachedBackgroundBitmaps()

            _uiState.update {
                it.copy(
                    profile = refreshedCounts ?: it.profile,
                    avatarBitmap = cachedAvatar ?: it.avatarBitmap,
                    backgroundBitmaps = if (cachedBackgrounds.isNotEmpty()) cachedBackgrounds else it.backgroundBitmaps,
                    isRefreshing = false
                )
            }
        }
    }

    private fun deriveCountsFromLocalContacts(profile: TelefamProfile?): TelefamProfile? {
        if (profile == null) return null
        val cachedContacts = contactsRepository.loadCachedUsers()
        if (cachedContacts.isEmpty()) return profile
        val localFollowers = contactsRepository.filterLocally(cachedContacts, ContactsTab.FOLLOWERS, "").size
        val localFollowing = contactsRepository.filterLocally(cachedContacts, ContactsTab.FOLLOWING, "").size
        return profile.copy(
            followersCount = maxOf(profile.followersCount, localFollowers),
            followingCount = maxOf(profile.followingCount, localFollowing)
        )
    }

    fun selectPostTab(tab: OwnerProfilePostTab) {
        _uiState.update { it.copy(activePostTab = tab) }
    }

    fun showNotice(message: String) {
        noticeJob?.cancel()
        _uiState.update { it.copy(noticeMessage = message) }
        noticeJob = viewModelScope.launch {
            delay(2000L)
            _uiState.update { it.copy(noticeMessage = null) }
        }
    }

    fun onAvatarPicked(uri: Uri) {
        viewModelScope.launch {
            val preview = runCatching { authRepository.mediaSanitizer.loadPreviewBitmap(uri) }.getOrNull()
            if (preview == null) {
                showNotice("An error has occurred while processing the photo.")
            } else {
                _uiState.update { it.copy(pendingCropBitmap = preview) }
            }
        }
    }

    fun confirmAvatarCrop(scale: Float, offsetXFraction: Float, offsetYFraction: Float) {
        val source = _uiState.value.pendingCropBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingMedia = true) }
            val sanitized = runCatching {
                authRepository.mediaSanitizer.cropAndSanitize(source, scale, offsetXFraction, offsetYFraction)
            }.getOrNull()
            if (sanitized == null) {
                _uiState.update { it.copy(pendingCropBitmap = null, isProcessingMedia = false) }
                showNotice("An error has occurred while processing the photo.")
                return@launch
            }
            val currentProfile = _uiState.value.profile
            if (currentProfile == null) {
                _uiState.update { it.copy(pendingCropBitmap = null, isProcessingMedia = false) }
                showNotice("Unable to save your profile photo. Please try again.")
                return@launch
            }
            when (val result = authRepository.editOwnerProfile(currentProfile, sanitized)) {
                is TelefamAuthResult.Success -> {
                    val avatarBmp = authRepository.mediaSanitizer.loadCachedAvatarBitmap()
                    _uiState.update {
                        it.copy(
                            pendingCropBitmap = null,
                            avatarBitmap = avatarBmp,
                            profile = result.data,
                            isProcessingMedia = false
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update { it.copy(pendingCropBitmap = null, isProcessingMedia = false) }
                    showNotice(result.userMessage)
                }
            }
        }
    }

    fun cancelAvatarCrop() {
        _uiState.update { it.copy(pendingCropBitmap = null) }
    }

    fun openBackgroundsManager() {
        _uiState.update { it.copy(showBackgroundsSheet = true) }
    }

    fun closeBackgroundsManager() {
        _uiState.update { it.copy(showBackgroundsSheet = false) }
    }

    fun onBackgroundPhotosPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingMedia = true) }
            val sanitizedList = mutableListOf<SanitizedMediaUpload>()
            for (uri in uris.take(5)) {
                val item = runCatching {
                    authRepository.mediaSanitizer.sanitizeUri(uri, MediaUploadKind.BACKGROUND)
                }.getOrNull()
                if (item != null) sanitizedList.add(item)
            }
            if (sanitizedList.isEmpty()) {
                _uiState.update { it.copy(isProcessingMedia = false) }
                showNotice("An error has occurred while processing the photo.")
                return@launch
            }

            if (backgroundUploadsCache.isEmpty() && _uiState.value.backgroundBitmaps.isNotEmpty()) {
                val existingUploads = _uiState.value.backgroundBitmaps.mapNotNull { bmp ->
                    authRepository.mediaSanitizer.sanitizeBitmap(bmp, MediaUploadKind.BACKGROUND)
                }
                backgroundUploadsCache.addAll(existingUploads)
            }

            val mergedUploads = (backgroundUploadsCache + sanitizedList).take(5)
            backgroundUploadsCache.clear()
            backgroundUploadsCache.addAll(mergedUploads)

            when (val result = authRepository.saveBackgroundPhotos(backgroundUploadsCache.toList())) {
                is TelefamAuthResult.Success -> {
                    val bitmaps = authRepository.mediaSanitizer.loadCachedBackgroundBitmaps()
                    _uiState.update {
                        it.copy(
                            backgroundBitmaps = bitmaps,
                            isProcessingMedia = false,
                            showBackgroundsSheet = false
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update { it.copy(isProcessingMedia = false) }
                    showNotice(result.userMessage)
                }
            }
        }
    }

    fun removeBackgroundPhotoAt(index: Int) {
        viewModelScope.launch {
            val currentBitmaps = _uiState.value.backgroundBitmaps.toMutableList()
            if (index !in currentBitmaps.indices) return@launch
            currentBitmaps.removeAt(index)

            val uploads = currentBitmaps.mapNotNull { bmp ->
                authRepository.mediaSanitizer.sanitizeBitmap(bmp, MediaUploadKind.BACKGROUND)
            }
            backgroundUploadsCache.clear()
            backgroundUploadsCache.addAll(uploads)
            when (val result = authRepository.saveBackgroundPhotos(uploads)) {
                is TelefamAuthResult.Success -> {
                    val reloaded = authRepository.mediaSanitizer.loadCachedBackgroundBitmaps()
                    _uiState.update { it.copy(backgroundBitmaps = reloaded) }
                }
                is TelefamAuthResult.Failure -> showNotice(result.userMessage)
            }
        }
    }

    fun clearBackgroundPhotos() {
        viewModelScope.launch {
            backgroundUploadsCache.clear()
            when (val result = authRepository.saveBackgroundPhotos(emptyList())) {
                is TelefamAuthResult.Success -> {
                    backgroundUploadsCache.clear()
                    _uiState.update { it.copy(backgroundBitmaps = emptyList(), showBackgroundsSheet = false) }
                }
                is TelefamAuthResult.Failure -> showNotice(result.userMessage)
            }
        }
    }

    fun openEditProfile() {
        val p = _uiState.value.profile
        val country = TelefamCountryDirectory.countries.firstOrNull {
            it.dialCode == p?.countryCode
        } ?: authRepository.suggestCountry()
        val dobParts = p?.dateOfBirth?.split("-")
        val by = dobParts?.getOrNull(0)?.toIntOrNull()
        val bm = dobParts?.getOrNull(1)?.toIntOrNull()
        val bd = dobParts?.getOrNull(2)?.toIntOrNull()

        _uiState.update {
            it.copy(
                showEditDialog = true,
                editDraft = EditProfileDraft(
                    fullName = p?.fullName ?: it.displayName,
                    username = p?.username ?: it.displayUsername,
                    selectedCountry = country,
                    phoneNumber = p?.phoneNumber.orEmpty(),
                    gender = p?.gender.orEmpty(),
                    dateOfBirth = p?.dateOfBirth.orEmpty(),
                    birthYear = by,
                    birthMonth = bm,
                    birthDay = bd,
                    location = p?.location.orEmpty(),
                    bio = p?.bio.orEmpty()
                )
            )
        }
    }

    fun closeEditProfile() {
        _uiState.update { it.copy(showEditDialog = false) }
    }

    fun updateDraft(transform: (EditProfileDraft) -> EditProfileDraft) {
        _uiState.update { it.copy(editDraft = transform(it.editDraft.copy(errorMessage = null))) }
    }

    fun saveEditedProfile() {
        val draft = _uiState.value.editDraft
        val fullName = draft.fullName.trim()
        val username = draft.username.trim().lowercase()
        val location = draft.location.trim()
        val bio = draft.bio.trim()

        if (fullName.length < 2 || username.length < 3 || draft.gender.isBlank() ||
            draft.dateOfBirth.isBlank() || location.isBlank()
        ) {
            _uiState.update { it.copy(editDraft = draft.copy(errorMessage = "Please complete all required fields.")) }
            return
        }
        if (!TelefamCountryDirectory.isValidPhoneForCountry(draft.phoneNumber, draft.selectedCountry)) {
            _uiState.update { it.copy(editDraft = draft.copy(errorMessage = "Please enter a valid phone number for the selected country.")) }
            return
        }
        val cal = Calendar.getInstance()
        val is13Plus = TelefamNativeBridge.validateAge13Plus(
            birthYear = draft.birthYear ?: 0,
            birthMonth = draft.birthMonth ?: 0,
            birthDay = draft.birthDay ?: 0,
            currentYear = cal.get(Calendar.YEAR),
            currentMonth = cal.get(Calendar.MONTH) + 1,
            currentDay = cal.get(Calendar.DAY_OF_MONTH)
        )
        if (!is13Plus) {
            _uiState.update { it.copy(editDraft = draft.copy(errorMessage = "You must be at least 13 years old.")) }
            return
        }

        val current = _uiState.value.profile
        val updated = TelefamProfile(
            fullName = fullName,
            username = username,
            countryCode = draft.selectedCountry.dialCode,
            phoneNumber = TelefamCountryDirectory.normalizeNationalDigits(draft.phoneNumber),
            gender = draft.gender,
            dateOfBirth = draft.dateOfBirth,
            location = location,
            bio = bio,
            avatarFingerprint = current?.avatarFingerprint,
            followersCount = current?.followersCount ?: 0,
            followingCount = current?.followingCount ?: 0
        )

        viewModelScope.launch {
            _uiState.update { it.copy(editDraft = draft.copy(isSaving = true, errorMessage = null)) }
            when (val res = authRepository.editOwnerProfile(updated)) {
                is TelefamAuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            profile = res.data,
                            showEditDialog = false,
                            editDraft = it.editDraft.copy(isSaving = false)
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update {
                        it.copy(editDraft = draft.copy(isSaving = false, errorMessage = res.userMessage))
                    }
                }
            }
        }
    }

    fun openFollowList(kind: FollowListKind) {
        val tab = if (kind == FollowListKind.FOLLOWERS) ContactsTab.FOLLOWERS else ContactsTab.FOLLOWING
        val cached = contactsRepository.filterLocally(contactsRepository.loadCachedUsers(), tab, "")
        _uiState.update {
            it.copy(
                activeFollowSheet = kind,
                followListUsers = cached,
                isFollowListLoading = cached.isEmpty()
            )
        }
        viewModelScope.launch {
            val res = contactsRepository.fetchDiscoverUsers(tab, "")
            val updated = when (res) {
                is TelefamAuthResult.Success -> contactsRepository.filterLocally(res.data, tab, "")
                is TelefamAuthResult.Failure -> cached
            }
            _uiState.update {
                it.copy(followListUsers = updated, isFollowListLoading = false)
            }
        }
    }

    fun closeFollowList() {
        _uiState.update { it.copy(activeFollowSheet = null) }
    }

    fun toggleFollowInSheet(user: DiscoverUser) {
        val optimisticNext = when (user.relationshipState) {
            RelationshipState.NONE -> RelationshipState.FOLLOWING
            RelationshipState.FOLLOW_BACK -> RelationshipState.FRIENDS
            RelationshipState.FOLLOWING -> RelationshipState.NONE
            RelationshipState.FRIENDS -> RelationshipState.FOLLOW_BACK
        }
        _uiState.update { state ->
            state.copy(
                followListUsers = state.followListUsers.map {
                    if (it.userId == user.userId) it.copy(relationshipState = optimisticNext) else it
                }
            )
        }
        viewModelScope.launch {
            val outcome = contactsRepository.toggleFollowOfflineFirst(user)
            _uiState.update { state ->
                state.copy(
                    followListUsers = state.followListUsers.map {
                        if (it.userId == user.userId) it.copy(relationshipState = outcome.resolvedState) else it
                    }
                )
            }
            if (outcome.rateLimited) {
                showNotice("Too many requests. Please wait before trying again.")
            }
        }
    }

    class Factory(
        private val authRepository: TelefamAuthRepository,
        private val contactsRepository: TelefamContactsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TelefamOwnerProfileViewModel(authRepository, contactsRepository) as T
        }
    }
}

fun formatCompactCount(count: Int): String {
    return when {
        count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
        count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0).replace(".0K", "K")
        else -> count.toString()
    }
}

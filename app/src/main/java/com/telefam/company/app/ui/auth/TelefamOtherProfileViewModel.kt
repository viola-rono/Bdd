package com.telefam.company.app.ui.auth

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.telefam.company.app.data.repository.DiscoverUser
import com.telefam.company.app.data.repository.OtherUserProfile
import com.telefam.company.app.data.repository.RelationshipState
import com.telefam.company.app.data.repository.TelefamAuthResult
import com.telefam.company.app.data.repository.TelefamContactsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OtherProfilePostTab {
    POSTS,
    REPOSTS
}

enum class ReportReason(val wire: String) {
    SPAM("spam"),
    HARASSMENT("harassment"),
    IMPERSONATION("impersonation"),
    INAPPROPRIATE("inappropriate"),
    OTHER("other")
}

data class TelefamOtherProfileUiState(
    val profile: OtherUserProfile? = null,
    val avatarBitmap: Bitmap? = null,
    val backgroundBitmaps: List<Bitmap> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isOfflineCached: Boolean = false,
    val networkErrorMessage: String? = null,
    val activePostTab: OtherProfilePostTab = OtherProfilePostTab.POSTS,
    val showAvatarLightbox: Boolean = false,
    val activeFollowSheet: FollowListKind? = null,
    val followListUsers: List<DiscoverUser> = emptyList(),
    val isFollowListLoading: Boolean = false,
    val followListError: String? = null,
    val showNicknameDialog: Boolean = false,
    val nicknameDraft: String = "",
    val isSavingNickname: Boolean = false,
    val showReportSheet: Boolean = false,
    val reportStep: Int = 1,
    val selectedReportReason: ReportReason = ReportReason.SPAM,
    val reportDetails: String = "",
    val isSubmittingReport: Boolean = false,
    val reportError: String? = null,
    val showBlockDialog: Boolean = false,
    val isUpdatingBlock: Boolean = false,
    val noticeMessage: String? = null
)

class TelefamOtherProfileViewModel(
    private val contactsRepository: TelefamContactsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TelefamOtherProfileUiState())
    val uiState: StateFlow<TelefamOtherProfileUiState> = _uiState.asStateFlow()

    private val profileStack = ArrayDeque<OtherUserProfile>()
    private var fetchJob: Job? = null
    private var noticeJob: Job? = null

    fun openProfile(user: DiscoverUser) {
        val current = _uiState.value.profile
        if (current != null && current.userId != user.userId) {
            profileStack.addLast(current)
        }
        val cached = contactsRepository.loadCachedOtherProfile(user.userId)
        val initial = cached ?: OtherUserProfile.fromDiscoverUser(user)
        applyProfileToState(
            profile = initial,
            isLoading = true,
            isOfflineCached = cached != null,
            networkError = null
        )
        fetchLatest(user.userId, seed = user, isRefresh = false)
    }

    fun navigateBack(): Boolean {
        val current = _uiState.value.profile ?: return false
        fetchJob?.cancel()
        if (profileStack.isNotEmpty()) {
            val prev = profileStack.removeLast()
            val freshCached = contactsRepository.loadCachedOtherProfile(prev.userId) ?: prev
            applyProfileToState(
                profile = freshCached,
                isLoading = false,
                isOfflineCached = false,
                networkError = null
            )
            fetchLatest(freshCached.userId, seed = null, isRefresh = false)
            return true
        }
        if (current.userId.isNotEmpty()) {
            _uiState.value = TelefamOtherProfileUiState()
            return true
        }
        return false
    }

    fun closeAll() {
        fetchJob?.cancel()
        profileStack.clear()
        _uiState.value = TelefamOtherProfileUiState()
    }

    fun refresh() {
        val current = _uiState.value.profile ?: return
        fetchLatest(current.userId, seed = null, isRefresh = true)
    }

    private fun fetchLatest(userId: String, seed: DiscoverUser?, isRefresh: Boolean) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.profile == null,
                    isRefreshing = isRefresh,
                    networkErrorMessage = null
                )
            }
            when (val res = contactsRepository.fetchOtherUserProfile(userId, seed)) {
                is TelefamAuthResult.Success -> {
                    if (_uiState.value.profile?.userId == userId) {
                        applyProfileToState(
                            profile = res.data,
                            isLoading = false,
                            isOfflineCached = false,
                            networkError = null
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    val hasCached = contactsRepository.loadCachedOtherProfile(userId) != null
                    if (_uiState.value.profile?.userId == userId) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                isOfflineCached = hasCached,
                                networkErrorMessage = res.userMessage
                            )
                        }
                    }
                }
            }
        }
    }

    private fun applyProfileToState(
        profile: OtherUserProfile,
        isLoading: Boolean,
        isOfflineCached: Boolean,
        networkError: String?
    ) {
        val avatarBmp = profile.decodeAvatarBitmap()
        val bgBitmaps = profile.decodeBackgroundBitmaps()
        _uiState.update {
            it.copy(
                profile = profile,
                avatarBitmap = avatarBmp,
                backgroundBitmaps = bgBitmaps,
                isLoading = isLoading,
                isRefreshing = false,
                isOfflineCached = isOfflineCached,
                networkErrorMessage = networkError,
                activeFollowSheet = null,
                showAvatarLightbox = false
            )
        }
    }

    fun dismissNetworkError() {
        _uiState.update { it.copy(networkErrorMessage = null) }
    }

    fun selectPostTab(tab: OtherProfilePostTab) {
        _uiState.update { it.copy(activePostTab = tab) }
    }

    fun openAvatarLightbox() {
        _uiState.update { it.copy(showAvatarLightbox = true) }
    }

    fun closeAvatarLightbox() {
        _uiState.update { it.copy(showAvatarLightbox = false) }
    }

    fun toggleFollow() {
        val current = _uiState.value.profile ?: return
        if (current.isBlocked) return

        val wasFollowing = current.relationshipState == RelationshipState.FOLLOWING ||
            current.relationshipState == RelationshipState.FRIENDS
        val optimisticNext = when (current.relationshipState) {
            RelationshipState.NONE -> RelationshipState.FOLLOWING
            RelationshipState.FOLLOW_BACK -> RelationshipState.FRIENDS
            RelationshipState.FOLLOWING -> RelationshipState.NONE
            RelationshipState.FRIENDS -> RelationshipState.FOLLOW_BACK
        }
        val delta = if (wasFollowing) -1 else 1
        val optimisticProfile = current.copy(
            relationshipState = optimisticNext,
            followersCount = (current.followersCount + delta).coerceAtLeast(0)
        )
        _uiState.update { it.copy(profile = optimisticProfile) }

        viewModelScope.launch {
            val discoverTarget = DiscoverUser(
                userId = current.userId,
                displayName = current.fullName,
                username = current.username,
                country = current.country,
                relationshipState = current.relationshipState
            )
            val outcome = contactsRepository.toggleFollowOfflineFirst(discoverTarget)
            val confirmedDelta = when {
                outcome.rateLimited -> 0
                wasFollowing -> -1
                else -> 1
            }
            val resolved = current.copy(
                relationshipState = outcome.resolvedState,
                followersCount = (current.followersCount + confirmedDelta).coerceAtLeast(0)
            )
            contactsRepository.updateCachedOtherProfileRelationship(
                targetUserId = current.userId,
                newState = outcome.resolvedState,
                followerDelta = confirmedDelta
            )
            _uiState.update {
                if (it.profile?.userId == current.userId) it.copy(profile = resolved) else it
            }
            if (outcome.rateLimited) {
                showNotice("Too many requests. Please wait before trying again.")
            }
        }
    }

    fun openFollowList(kind: FollowListKind) {
        val current = _uiState.value.profile ?: return
        _uiState.update {
            it.copy(
                activeFollowSheet = kind,
                isFollowListLoading = true,
                followListUsers = emptyList(),
                followListError = null
            )
        }
        viewModelScope.launch {
            val wireKind = if (kind == FollowListKind.FOLLOWERS) "followers" else "following"
            when (val res = contactsRepository.fetchUserFollowList(current.userId, wireKind)) {
                is TelefamAuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            followListUsers = res.data,
                            isFollowListLoading = false,
                            followListError = null
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isFollowListLoading = false,
                            followListError = res.userMessage
                        )
                    }
                }
            }
        }
    }

    fun closeFollowList() {
        _uiState.update { it.copy(activeFollowSheet = null, followListError = null) }
    }

    fun toggleFollowInSheet(user: DiscoverUser) {
        val optimisticNext = when (user.relationshipState) {
            RelationshipState.NONE -> RelationshipState.FOLLOWING
            RelationshipState.FOLLOW_BACK -> RelationshipState.FRIENDS
            RelationshipState.FOLLOWING -> RelationshipState.NONE
            RelationshipState.FRIENDS -> RelationshipState.FOLLOW_BACK
        }
        _uiState.update { st ->
            st.copy(
                followListUsers = st.followListUsers.map {
                    if (it.userId == user.userId) it.copy(relationshipState = optimisticNext) else it
                }
            )
        }
        viewModelScope.launch {
            val outcome = contactsRepository.toggleFollowOfflineFirst(user)
            _uiState.update { st ->
                st.copy(
                    followListUsers = st.followListUsers.map {
                        if (it.userId == user.userId) it.copy(relationshipState = outcome.resolvedState) else it
                    }
                )
            }
            if (outcome.rateLimited) {
                showNotice("Too many requests. Please wait before trying again.")
            }
        }
    }

    fun openNicknameDialog() {
        val currentNick = _uiState.value.profile?.privateNickname.orEmpty()
        _uiState.update {
            it.copy(
                showNicknameDialog = true,
                nicknameDraft = currentNick
            )
        }
    }

    fun closeNicknameDialog() {
        _uiState.update { it.copy(showNicknameDialog = false) }
    }

    fun updateNicknameDraft(value: String) {
        if (value.length <= 40) {
            _uiState.update { it.copy(nicknameDraft = value) }
        }
    }

    fun saveNickname(savedMsg: String, clearedMsg: String) {
        val current = _uiState.value.profile ?: return
        val draft = _uiState.value.nicknameDraft.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingNickname = true) }
            when (val res = contactsRepository.savePrivateNickname(current.userId, draft)) {
                is TelefamAuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            profile = it.profile?.copy(privateNickname = res.data),
                            showNicknameDialog = false,
                            isSavingNickname = false
                        )
                    }
                    showNotice(if (res.data.isBlank()) clearedMsg else savedMsg)
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update { it.copy(isSavingNickname = false) }
                    showNotice(res.userMessage)
                }
            }
        }
    }

    fun openReportSheet() {
        _uiState.update {
            it.copy(
                showReportSheet = true,
                reportStep = 1,
                selectedReportReason = ReportReason.SPAM,
                reportDetails = "",
                isSubmittingReport = false,
                reportError = null
            )
        }
    }

    fun closeReportSheet() {
        _uiState.update { it.copy(showReportSheet = false, reportError = null) }
    }

    fun selectReportReason(reason: ReportReason) {
        _uiState.update { it.copy(selectedReportReason = reason) }
    }

    fun updateReportDetails(details: String) {
        if (details.length <= 300) {
            _uiState.update { it.copy(reportDetails = details) }
        }
    }

    fun nextReportStep() {
        _uiState.update { it.copy(reportStep = (it.reportStep + 1).coerceAtMost(2), reportError = null) }
    }

    fun previousReportStep() {
        _uiState.update { it.copy(reportStep = (it.reportStep - 1).coerceAtLeast(1), reportError = null) }
    }

    fun submitReport() {
        val current = _uiState.value.profile ?: return
        val reason = _uiState.value.selectedReportReason.wire
        val details = _uiState.value.reportDetails
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReport = true, reportError = null) }
            when (val res = contactsRepository.submitUserReport(current.userId, reason, details)) {
                is TelefamAuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingReport = false,
                            reportStep = 3,
                            reportError = null
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingReport = false,
                            reportError = res.userMessage
                        )
                    }
                }
            }
        }
    }

    fun openBlockDialog() {
        _uiState.update { it.copy(showBlockDialog = true) }
    }

    fun closeBlockDialog() {
        _uiState.update { it.copy(showBlockDialog = false) }
    }

    fun confirmToggleBlock() {
        val current = _uiState.value.profile ?: return
        val nextBlocked = !current.isBlocked
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingBlock = true) }
            when (val res = contactsRepository.setUserBlocked(current.userId, nextBlocked)) {
                is TelefamAuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            profile = it.profile?.copy(
                                isBlocked = res.data,
                                relationshipState = if (res.data) RelationshipState.NONE else it.profile.relationshipState
                            ),
                            showBlockDialog = false,
                            isUpdatingBlock = false
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update { it.copy(showBlockDialog = false, isUpdatingBlock = false) }
                    showNotice(res.userMessage)
                }
            }
        }
    }

    fun showNotice(message: String) {
        noticeJob?.cancel()
        _uiState.update { it.copy(noticeMessage = message) }
        noticeJob = viewModelScope.launch {
            delay(2200L)
            _uiState.update { it.copy(noticeMessage = null) }
        }
    }

    class Factory(private val contactsRepository: TelefamContactsRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TelefamOtherProfileViewModel(contactsRepository) as T
        }
    }
}

package com.telefam.company.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.telefam.company.app.data.remote.KlipdropMediaItem
import com.telefam.company.app.data.remote.KlipdropMediaType
import com.telefam.company.app.data.repository.ChatConversationSummary
import com.telefam.company.app.data.repository.ChatMessageItem
import com.telefam.company.app.data.repository.ChatMsgType
import com.telefam.company.app.data.repository.ContactsTab
import com.telefam.company.app.data.repository.PrivacyOptionScope
import com.telefam.company.app.data.repository.TelefamAuthRepository
import com.telefam.company.app.data.repository.TelefamAuthResult
import com.telefam.company.app.data.repository.TelefamChatRepository
import com.telefam.company.app.data.repository.TelefamContactsRepository
import com.telefam.company.app.data.repository.TelefamPreferencesRepository
import com.telefam.company.app.data.repository.TelefamPrivacySettings
import com.telefam.company.app.data.repository.TelefamStickerRepository
import com.telefam.company.app.ui.auth.ReportReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Base64
import java.util.UUID

data class TelefamChatUiState(
    val chatsSearchQuery: String = "",
    val activeConversation: ChatConversationSummary? = null,
    val pageSize: Int = 30,
    val hasMoreMessages: Boolean = true,
    val isLoadingOlder: Boolean = false,
    val draftText: String = "",
    val replyingToMessage: ChatMessageItem? = null,
    val greetingSticker: KlipdropMediaItem? = null,
    val isRecordingVoice: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val voicePreviewFile: File? = null,
    val voiceDurationMs: Int = 0,
    val voiceViewOnce: Boolean = false,
    val voiceAmplitudeBars: List<Float> = emptyList(),
    val isPreviewPlaying: Boolean = false,
    val previewPlaybackProgress: Float = 0f,
    val activePlayingMessageId: String? = null,
    val activePlaybackProgress: Float = 0f,
    val viewOnceModalMessage: ChatMessageItem? = null,
    val viewOnceProgress: Float = 0f,
    val isPlayingViewOnce: Boolean = false,
    val showStickerSheet: Boolean = false,
    val stickerTab: KlipdropMediaType = KlipdropMediaType.STICKERS,
    val stickerQuery: String = "",
    val stickerItems: List<KlipdropMediaItem> = emptyList(),
    val stickerLoading: Boolean = false,
    val stickerHasNext: Boolean = false,
    val stickerPage: Int = 1,
    val stickerError: String? = null,
    val previewingMediaItem: KlipdropMediaItem? = null,
    val privacySettings: TelefamPrivacySettings = TelefamPrivacySettings(),
    val showDisappearingDialog: Boolean = false,
    val showMuteDialog: Boolean = false,
    val sharedMediaKind: String? = null,
    val sharedMediaItems: List<ChatMessageItem> = emptyList(),
    val showBlockDialog: Boolean = false,
    val isUpdatingBlock: Boolean = false,
    val showReportSheet: Boolean = false,
    val reportStep: Int = 1,
    val selectedReportReason: ReportReason = ReportReason.SPAM,
    val reportDetails: String = "",
    val isSubmittingReport: Boolean = false,
    val reportError: String? = null,
    val noticeMessage: String? = null,
    val securityLockedOut: Boolean = false,
    val selectedContextMessage: ChatMessageItem? = null,
    val editingMessage: ChatMessageItem? = null,
    val preEditDraftBackup: String = "",
    val deleteDialogMessage: ChatMessageItem? = null,
    val forwardingMessage: ChatMessageItem? = null,
    val forwardTargets: List<ForwardTargetCandidate> = emptyList(),
    val forwardSearchQuery: String = ""
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TelefamChatViewModel(
    private val chatRepository: TelefamChatRepository,
    private val stickerRepository: TelefamStickerRepository,
    private val preferencesRepository: TelefamPreferencesRepository,
    private val authRepository: TelefamAuthRepository,
    private val contactsRepository: TelefamContactsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TelefamChatUiState(
            privacySettings = preferencesRepository.loadCachedPrivacySettings()
        )
    )
    val uiState: StateFlow<TelefamChatUiState> = _uiState.asStateFlow()

    private val searchQueryFlow = MutableStateFlow("")
    private val activeConvStreamSpec = MutableStateFlow<Pair<String, Int>?>(null)

    val conversations: StateFlow<List<ChatConversationSummary>> = searchQueryFlow
        .flatMapLatest { q -> chatRepository.observeConversations(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val messages: StateFlow<List<ChatMessageItem>> = activeConvStreamSpec
        .flatMapLatest { spec ->
            if (spec == null) flowOf(emptyList())
            else chatRepository.observeMessages(spec.first, spec.second)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val typingByConversation: StateFlow<Map<String, Boolean>> = chatRepository.typingByConversation

    private var recordTickerJob: Job? = null
    private var playbackTickerJob: Job? = null
    private var viewOnceTickerJob: Job? = null
    private var typingDebounceJob: Job? = null
    private var stickerSearchJob: Job? = null
    private var noticeJob: Job? = null
    private var viewOnceTempFile: File? = null
    private var regularVoiceTempFile: File? = null
    private var lastTypingSentAtMs: Long = 0L

    init {
        viewModelScope.launch {
            preferencesRepository.privacySettingsFlow.collect { latestPrivacy ->
                _uiState.update { it.copy(privacySettings = latestPrivacy) }
            }
        }
        viewModelScope.launch {
            chatRepository.securityLockoutEvents.collect {
                _uiState.update { it.copy(securityLockedOut = true) }
            }
        }
        viewModelScope.launch {
            combine(
                conversations,
                activeConvStreamSpec
            ) { list, spec ->
                val activeId = spec?.first ?: return@combine null
                list.firstOrNull { it.conversationId == activeId }
            }.collect { latestConv ->
                if (latestConv != null) {
                    _uiState.update { it.copy(activeConversation = latestConv) }
                }
            }
        }
        viewModelScope.launch {
            messages.collect { list ->
                val activeId = _uiState.value.activeConversation?.conversationId ?: return@collect
                val latestIncoming = list.lastOrNull { !it.isOutgoing }
                if (latestIncoming != null && _uiState.value.activeConversation?.unreadCount ?: 0 > 0) {
                    chatRepository.markConversationRead(activeId, latestIncoming.messageId)
                }
            }
        }
    }

    fun acknowledgeSecurityLockout() {
        _uiState.update { it.copy(securityLockedOut = false) }
        closeChat()
    }

    fun onChatsSearchChanged(query: String) {
        val clean = query.take(80)
        _uiState.update { it.copy(chatsSearchQuery = clean) }
        searchQueryFlow.value = clean
    }

    fun refreshChats() {
        viewModelScope.launch {
            chatRepository.startRealtimeIfAuthenticated()
            chatRepository.refreshConversations()
            _uiState.update { it.copy(privacySettings = preferencesRepository.loadCachedPrivacySettings()) }
        }
    }

    fun openConversation(conversation: ChatConversationSummary) {
        activateConversation(conversation)
    }

    fun openChatWithPeer(
        peerUserId: String,
        peerDisplayName: String,
        peerUsername: String,
        peerAvatarBase64: String = ""
    ) {
        if (peerUserId.isBlank()) return
        viewModelScope.launch {
            when (val res = chatRepository.openOrCreateConversation(
                peerUserId = peerUserId,
                peerDisplayName = peerDisplayName,
                peerUsername = peerUsername,
                peerAvatarBase64 = peerAvatarBase64
            )) {
                is TelefamAuthResult.Success -> activateConversation(res.data)
                is TelefamAuthResult.Failure -> showNotice(res.userMessage)
            }
        }
    }

    private fun activateConversation(conv: ChatConversationSummary) {
        chatRepository.activeConversationId = conv.conversationId
        activeConvStreamSpec.value = conv.conversationId to 30
        _uiState.update {
            it.copy(
                activeConversation = conv,
                pageSize = 30,
                hasMoreMessages = true,
                isLoadingOlder = false,
                draftText = conv.draftText,
                replyingToMessage = null,
                privacySettings = preferencesRepository.loadCachedPrivacySettings(),
                showStickerSheet = false,
                previewingMediaItem = null,
                selectedContextMessage = null,
                editingMessage = null,
                preEditDraftBackup = "",
                deleteDialogMessage = null,
                forwardingMessage = null,
                forwardTargets = emptyList(),
                forwardSearchQuery = ""
            )
        }
        viewModelScope.launch {
            val fresh = chatRepository.getCachedConversation(conv.conversationId) ?: conv
            val restoredReply = if (fresh.draftReplyToId.isNotBlank()) {
                chatRepository.getCachedMessage(fresh.draftReplyToId)
            } else {
                null
            }
            _uiState.update { st ->
                if (st.activeConversation?.conversationId == fresh.conversationId) {
                    st.copy(
                        activeConversation = fresh,
                        draftText = if (st.draftText.isEmpty() && fresh.draftText.isNotEmpty()) fresh.draftText else st.draftText,
                        replyingToMessage = st.replyingToMessage ?: restoredReply
                    )
                } else {
                    st
                }
            }
            launch { chatRepository.refreshPeerPrivacy(conv.peerUserId) }
            val hasMore = chatRepository.syncLatestMessagesPage(conv.conversationId, beforeSeq = null, limit = 30)
            _uiState.update { it.copy(hasMoreMessages = hasMore) }
            if (fresh.lastMessageId.isNotBlank() && !fresh.lastMessageOutgoing) {
                chatRepository.markConversationRead(fresh.conversationId, fresh.lastMessageId)
            }
            if (_uiState.value.greetingSticker == null) {
                val greeting = stickerRepository.loadGreetingSticker()
                _uiState.update { it.copy(greetingSticker = greeting) }
            }
        }
    }

    fun flushDraftNow() {
        val conv = _uiState.value.activeConversation ?: return
        val draft = if (_uiState.value.editingMessage != null) {
            _uiState.value.preEditDraftBackup
        } else {
            _uiState.value.draftText
        }
        val replyId = _uiState.value.replyingToMessage?.messageId.orEmpty()
        chatRepository.saveDraftAsync(conv.conversationId, draft, replyId)
    }

    fun closeChat() {
        val current = _uiState.value.activeConversation
        if (current != null) {
            val draftToSave = if (_uiState.value.editingMessage != null) {
                _uiState.value.preEditDraftBackup
            } else {
                _uiState.value.draftText
            }
            chatRepository.saveDraftAsync(
                conversationId = current.conversationId,
                draftText = draftToSave,
                replyToMessageId = _uiState.value.replyingToMessage?.messageId.orEmpty()
            )
            if (lastTypingSentAtMs > 0L) {
                chatRepository.sendTypingIndicator(current.conversationId, current.peerUserId, false)
                lastTypingSentAtMs = 0L
            }
        }
        stopAllAudioAndRecording()
        chatRepository.activeConversationId = null
        activeConvStreamSpec.value = null
        _uiState.update {
            it.copy(
                activeConversation = null,
                draftText = "",
                replyingToMessage = null,
                showStickerSheet = false,
                previewingMediaItem = null,
                sharedMediaKind = null,
                showDisappearingDialog = false,
                showMuteDialog = false,
                showBlockDialog = false,
                showReportSheet = false,
                viewOnceModalMessage = null,
                selectedContextMessage = null,
                editingMessage = null,
                preEditDraftBackup = "",
                deleteDialogMessage = null,
                forwardingMessage = null,
                forwardTargets = emptyList(),
                forwardSearchQuery = ""
            )
        }
    }

    fun loadMoreMessages() {
        val conv = _uiState.value.activeConversation ?: return
        if (_uiState.value.isLoadingOlder || !_uiState.value.hasMoreMessages) return
        val nextLimit = _uiState.value.pageSize + 30
        val oldestSeq = messages.value.firstOrNull { it.seqId > 0L }?.seqId
        _uiState.update { it.copy(isLoadingOlder = true, pageSize = nextLimit) }
        activeConvStreamSpec.value = conv.conversationId to nextLimit
        viewModelScope.launch {
            val hasMore = chatRepository.syncLatestMessagesPage(
                conversationId = conv.conversationId,
                beforeSeq = oldestSeq,
                limit = 30
            )
            _uiState.update { it.copy(isLoadingOlder = false, hasMoreMessages = hasMore) }
        }
    }

    fun onDraftChanged(newText: String) {
        val clipped = newText.take(4000)
        _uiState.update { it.copy(draftText = clipped) }
        if (_uiState.value.editingMessage != null) return
        val conv = _uiState.value.activeConversation ?: return
        chatRepository.saveDraftAsync(
            conversationId = conv.conversationId,
            draftText = clipped,
            replyToMessageId = _uiState.value.replyingToMessage?.messageId.orEmpty()
        )
        if (conv.isBlocked) return

        val now = System.currentTimeMillis()
        if (clipped.isNotBlank()) {
            if (now - lastTypingSentAtMs > 2200L) {
                lastTypingSentAtMs = now
                chatRepository.sendTypingIndicator(conv.conversationId, conv.peerUserId, true)
            }
            typingDebounceJob?.cancel()
            typingDebounceJob = viewModelScope.launch {
                delay(3200L)
                lastTypingSentAtMs = 0L
                chatRepository.sendTypingIndicator(conv.conversationId, conv.peerUserId, false)
            }
        } else {
            typingDebounceJob?.cancel()
            if (lastTypingSentAtMs > 0L) {
                lastTypingSentAtMs = 0L
                chatRepository.sendTypingIndicator(conv.conversationId, conv.peerUserId, false)
            }
        }
    }

    fun startReplyTo(message: ChatMessageItem) {
        _uiState.update { st ->
            if (st.editingMessage != null) {
                st.copy(
                    selectedContextMessage = null,
                    editingMessage = null,
                    draftText = st.preEditDraftBackup,
                    preEditDraftBackup = "",
                    replyingToMessage = message
                )
            } else {
                st.copy(
                    selectedContextMessage = null,
                    replyingToMessage = message
                )
            }
        }
        flushDraftNow()
    }

    fun clearReplyTarget() {
        _uiState.update { it.copy(replyingToMessage = null) }
        flushDraftNow()
    }

    fun sendText() {
        val conv = _uiState.value.activeConversation ?: return
        if (conv.isBlocked) return
        val clean = _uiState.value.draftText.trim()
        if (clean.isEmpty()) return
        val replyId = _uiState.value.replyingToMessage?.messageId

        typingDebounceJob?.cancel()
        if (lastTypingSentAtMs > 0L) {
            lastTypingSentAtMs = 0L
            chatRepository.sendTypingIndicator(conv.conversationId, conv.peerUserId, false)
        }
        _uiState.update { it.copy(draftText = "", replyingToMessage = null) }

        viewModelScope.launch {
            chatRepository.sendTextMessage(
                conversationId = conv.conversationId,
                peerUserId = conv.peerUserId,
                text = clean,
                replyToMessageId = replyId
            )
        }
    }

    fun sendGreetingSticker() {
        val conv = _uiState.value.activeConversation ?: return
        if (conv.isBlocked) return
        val greeting = _uiState.value.greetingSticker ?: return
        viewModelScope.launch {
            chatRepository.sendKlipdropMedia(conv.conversationId, greeting, replyToMessageId = null)
        }
    }

    // ---- Klipdrop Stickers / GIFs / Clips Sheet ----

    fun openStickerSheet() {
        _uiState.update { it.copy(showStickerSheet = true) }
        if (_uiState.value.stickerItems.isEmpty()) {
            loadStickerPage(page = 1, append = false)
        }
    }

    fun closeStickerSheet() {
        _uiState.update { it.copy(showStickerSheet = false, previewingMediaItem = null) }
    }

    fun selectStickerTab(tab: KlipdropMediaType) {
        if (_uiState.value.stickerTab == tab && _uiState.value.stickerItems.isNotEmpty()) return
        _uiState.update {
            it.copy(
                stickerTab = tab,
                stickerItems = emptyList(),
                stickerPage = 1,
                stickerHasNext = false,
                stickerError = null
            )
        }
        loadStickerPage(page = 1, append = false)
    }

    fun searchStickers(query: String) {
        val clean = query.take(64)
        _uiState.update { it.copy(stickerQuery = clean) }
        stickerSearchJob?.cancel()
        stickerSearchJob = viewModelScope.launch {
            delay(320L)
            loadStickerPage(page = 1, append = false)
        }
    }

    fun retryStickers() {
        loadStickerPage(page = 1, append = false)
    }

    fun loadMoreStickers() {
        val st = _uiState.value
        if (st.stickerLoading || !st.stickerHasNext) return
        loadStickerPage(page = st.stickerPage + 1, append = true)
    }

    private fun loadStickerPage(page: Int, append: Boolean) {
        val tab = _uiState.value.stickerTab
        val query = _uiState.value.stickerQuery
        viewModelScope.launch {
            _uiState.update { it.copy(stickerLoading = true, stickerError = null) }
            when (val res = stickerRepository.searchMedia(tab, query, page)) {
                is TelefamAuthResult.Success -> {
                    _uiState.update { st ->
                        if (st.stickerTab != tab || st.stickerQuery != query) return@update st
                        val merged = if (append) {
                            (st.stickerItems + res.data.items).distinctBy { it.id }
                        } else {
                            res.data.items
                        }
                        st.copy(
                            stickerItems = merged,
                            stickerHasNext = res.data.hasNext,
                            stickerPage = res.data.page,
                            stickerLoading = false,
                            stickerError = null
                        )
                    }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            stickerLoading = false,
                            stickerError = res.userMessage
                        )
                    }
                }
            }
        }
    }

    fun openMediaPreview(item: KlipdropMediaItem) {
        _uiState.update { it.copy(previewingMediaItem = item) }
    }

    fun dismissMediaPreview() {
        _uiState.update { it.copy(previewingMediaItem = null) }
    }

    fun confirmSendPreviewMedia() {
        val conv = _uiState.value.activeConversation ?: return
        val item = _uiState.value.previewingMediaItem ?: return
        val replyId = _uiState.value.replyingToMessage?.messageId
        _uiState.update {
            it.copy(
                previewingMediaItem = null,
                showStickerSheet = false,
                replyingToMessage = null
            )
        }
        viewModelScope.launch {
            chatRepository.sendKlipdropMedia(conv.conversationId, item, replyId)
        }
    }

    // ---- Voice Recording & Preview + View-Once ----

    fun startVoiceRecording(permissionDeniedText: String) {
        val conv = _uiState.value.activeConversation ?: return
        if (conv.isBlocked) return
        stopPlaybackOnly()
        val id = UUID.randomUUID().toString()
        val file = chatRepository.audioEngine.startRecording(id)
        if (file == null) {
            showNotice(permissionDeniedText)
            return
        }
        _uiState.update {
            it.copy(
                isRecordingVoice = true,
                isRecordingPaused = false,
                voicePreviewFile = file,
                voiceDurationMs = 0,
                voiceViewOnce = false,
                voiceAmplitudeBars = listOf(0.15f),
                isPreviewPlaying = false,
                previewPlaybackProgress = 0f
            )
        }
        recordTickerJob?.cancel()
        recordTickerJob = viewModelScope.launch {
            while (_uiState.value.isRecordingVoice && !_uiState.value.isRecordingPaused) {
                delay(120L)
                val amp = chatRepository.audioEngine.currentAmplitudeNormalized()
                _uiState.update { st ->
                    val nextBars = (st.voiceAmplitudeBars + amp).takeLast(32)
                    st.copy(
                        voiceDurationMs = st.voiceDurationMs + 120,
                        voiceAmplitudeBars = nextBars
                    )
                }
                if (_uiState.value.voiceDurationMs >= 180_000) {
                    pauseVoiceForPreview()
                    break
                }
            }
        }
    }

    fun pauseVoiceForPreview() {
        if (!_uiState.value.isRecordingVoice || _uiState.value.isRecordingPaused) return
        recordTickerJob?.cancel()
        val finalized = chatRepository.audioEngine.stopRecordingForSend()
        _uiState.update {
            it.copy(
                isRecordingPaused = true,
                voicePreviewFile = finalized ?: it.voicePreviewFile
            )
        }
    }

    fun toggleDraftVoicePreviewPlayback() {
        val file = _uiState.value.voicePreviewFile ?: return
        if (!_uiState.value.isRecordingPaused) {
            pauseVoiceForPreview()
        }
        val finalized = _uiState.value.voicePreviewFile ?: return
        if (_uiState.value.isPreviewPlaying) {
            stopPlaybackOnly()
            _uiState.update { it.copy(isPreviewPlaying = false) }
            return
        }
        _uiState.update { it.copy(isPreviewPlaying = true, previewPlaybackProgress = 0f) }
        chatRepository.audioEngine.playFile(
            file = finalized,
            onProgress = { p -> _uiState.update { it.copy(previewPlaybackProgress = p) } },
            onComplete = {
                playbackTickerJob?.cancel()
                _uiState.update { it.copy(isPreviewPlaying = false, previewPlaybackProgress = 0f) }
            },
            onError = {
                playbackTickerJob?.cancel()
                _uiState.update { it.copy(isPreviewPlaying = false, previewPlaybackProgress = 0f) }
            }
        )
        playbackTickerJob?.cancel()
        playbackTickerJob = viewModelScope.launch {
            while (_uiState.value.isPreviewPlaying) {
                delay(90L)
                val prog = chatRepository.audioEngine.currentPlaybackProgress()
                _uiState.update { it.copy(previewPlaybackProgress = prog) }
            }
        }
    }

    fun toggleVoiceViewOnce() {
        _uiState.update { it.copy(voiceViewOnce = !it.voiceViewOnce) }
    }

    fun discardVoiceDraft() {
        recordTickerJob?.cancel()
        stopPlaybackOnly()
        chatRepository.audioEngine.cancelRecording()
        _uiState.value.voicePreviewFile?.let { chatRepository.audioEngine.shredFile(it) }
        _uiState.update {
            it.copy(
                isRecordingVoice = false,
                isRecordingPaused = false,
                voicePreviewFile = null,
                voiceDurationMs = 0,
                voiceViewOnce = false,
                voiceAmplitudeBars = emptyList(),
                isPreviewPlaying = false,
                previewPlaybackProgress = 0f
            )
        }
    }

    fun sendRecordedVoice() {
        val conv = _uiState.value.activeConversation ?: return
        recordTickerJob?.cancel()
        stopPlaybackOnly()
        val file = if (_uiState.value.isRecordingPaused) {
            _uiState.value.voicePreviewFile
        } else {
            chatRepository.audioEngine.stopRecordingForSend() ?: _uiState.value.voicePreviewFile
        }
        val duration = _uiState.value.voiceDurationMs.coerceAtLeast(400)
        val viewOnce = _uiState.value.voiceViewOnce
        val replyId = _uiState.value.replyingToMessage?.messageId

        _uiState.update {
            it.copy(
                isRecordingVoice = false,
                isRecordingPaused = false,
                voicePreviewFile = null,
                voiceDurationMs = 0,
                voiceViewOnce = false,
                voiceAmplitudeBars = emptyList(),
                isPreviewPlaying = false,
                previewPlaybackProgress = 0f,
                replyingToMessage = null
            )
        }
        if (file == null || !file.exists() || file.length() == 0L) return
        viewModelScope.launch {
            chatRepository.sendVoiceMessage(
                conversationId = conv.conversationId,
                audioFile = file,
                durationMs = duration,
                viewOnce = viewOnce,
                replyToMessageId = replyId
            )
        }
    }

    // ---- Regular Voice & Receiver-Only View-Once Voice Playback ----

    fun playOrPauseVoiceMessage(msg: ChatMessageItem) {
        if (msg.msgType == ChatMsgType.VOICE_ONCE) return
        if (_uiState.value.activePlayingMessageId == msg.messageId) {
            stopPlaybackOnly()
            _uiState.update { it.copy(activePlayingMessageId = null, activePlaybackProgress = 0f) }
            return
        }
        stopPlaybackOnly()
        viewModelScope.launch {
            val file = resolvePlayableFile(msg)
            if (file == null) {
                showNotice("An error has occurred. Please try again.")
                return@launch
            }
            regularVoiceTempFile = if (msg.localFilePath.isBlank()) file else null
            _uiState.update { it.copy(activePlayingMessageId = msg.messageId, activePlaybackProgress = 0f) }
            chatRepository.audioEngine.playFile(
                file = file,
                onProgress = { p -> _uiState.update { it.copy(activePlaybackProgress = p) } },
                onComplete = {
                    playbackTickerJob?.cancel()
                    regularVoiceTempFile?.let { chatRepository.audioEngine.shredFile(it) }
                    regularVoiceTempFile = null
                    _uiState.update { it.copy(activePlayingMessageId = null, activePlaybackProgress = 0f) }
                },
                onError = {
                    playbackTickerJob?.cancel()
                    regularVoiceTempFile?.let { chatRepository.audioEngine.shredFile(it) }
                    regularVoiceTempFile = null
                    _uiState.update { it.copy(activePlayingMessageId = null, activePlaybackProgress = 0f) }
                }
            )
            playbackTickerJob?.cancel()
            playbackTickerJob = viewModelScope.launch {
                while (_uiState.value.activePlayingMessageId == msg.messageId) {
                    delay(90L)
                    val prog = chatRepository.audioEngine.currentPlaybackProgress()
                    _uiState.update { it.copy(activePlaybackProgress = prog) }
                }
            }
        }
    }

    fun openViewOncePlayer(msg: ChatMessageItem) {
        if (msg.msgType != ChatMsgType.VOICE_ONCE || msg.isOutgoing || msg.viewOnceConsumed) return
        stopPlaybackOnly()
        viewModelScope.launch {
            val file = resolvePlayableFile(msg)
            if (file == null) {
                chatRepository.consumeViewOnceVoice(msg.messageId)
                showNotice("An error has occurred. Please try again.")
                return@launch
            }
            viewOnceTempFile = file
            _uiState.update {
                it.copy(
                    viewOnceModalMessage = msg,
                    viewOnceProgress = 0f,
                    isPlayingViewOnce = true
                )
            }
            chatRepository.audioEngine.playFile(
                file = file,
                onProgress = { p -> _uiState.update { it.copy(viewOnceProgress = p) } },
                onComplete = {
                    viewModelScope.launch { closeViewOncePlayerAndShred() }
                },
                onError = {
                    viewModelScope.launch { closeViewOncePlayerAndShred() }
                }
            )
            viewOnceTickerJob?.cancel()
            viewOnceTickerJob = viewModelScope.launch {
                while (_uiState.value.isPlayingViewOnce) {
                    delay(80L)
                    val prog = chatRepository.audioEngine.currentPlaybackProgress()
                    _uiState.update { it.copy(viewOnceProgress = prog) }
                }
            }
        }
    }

    fun closeViewOncePlayerAndShred() {
        val msg = _uiState.value.viewOnceModalMessage
        viewOnceTickerJob?.cancel()
        chatRepository.audioEngine.stopPlayback()
        chatRepository.audioEngine.shredFile(viewOnceTempFile)
        viewOnceTempFile = null
        _uiState.update {
            it.copy(
                viewOnceModalMessage = null,
                viewOnceProgress = 0f,
                isPlayingViewOnce = false
            )
        }
        if (msg != null) {
            viewModelScope.launch {
                chatRepository.consumeViewOnceVoice(msg.messageId)
            }
        }
    }

    private suspend fun resolvePlayableFile(msg: ChatMessageItem): File? = withContext(Dispatchers.IO) {
        if (msg.localFilePath.isNotBlank()) {
            val f = File(msg.localFilePath)
            if (f.exists() && f.length() > 0L) return@withContext f
        }
        if (msg.voiceBase64.isNotBlank()) {
            val bytes = runCatching { Base64.getDecoder().decode(msg.voiceBase64) }.getOrNull()
                ?: return@withContext null
            return@withContext chatRepository.audioEngine.writeTempAudioBytes(msg.messageId, bytes)
        }
        null
    }

    private fun stopPlaybackOnly() {
        playbackTickerJob?.cancel()
        chatRepository.audioEngine.stopPlayback()
        regularVoiceTempFile?.let { chatRepository.audioEngine.shredFile(it) }
        regularVoiceTempFile = null
    }

    private fun stopAllAudioAndRecording() {
        recordTickerJob?.cancel()
        viewOnceTickerJob?.cancel()
        stopPlaybackOnly()
        chatRepository.audioEngine.cancelRecording()
        viewOnceTempFile?.let { chatRepository.audioEngine.shredFile(it) }
        viewOnceTempFile = null
        if (_uiState.value.viewOnceModalMessage != null) {
            val msgId = _uiState.value.viewOnceModalMessage!!.messageId
            viewModelScope.launch { chatRepository.consumeViewOnceVoice(msgId) }
        }
    }

    // ---- Message Context Overlay, Privacy Checks, Reactions, Edit, Pin, Delete, Forward ----

    fun canCopyMessage(message: ChatMessageItem): Boolean {
        val conv = _uiState.value.activeConversation ?: return false
        val privacy = _uiState.value.privacySettings
        return message.msgType == ChatMsgType.TEXT &&
            message.text.isNotBlank() &&
            privacy.copyMessage == PrivacyOptionScope.ANYONE &&
            (message.isOutgoing || conv.peerAllowCopy)
    }

    fun canForwardMessage(message: ChatMessageItem): Boolean {
        val conv = _uiState.value.activeConversation ?: return false
        val privacy = _uiState.value.privacySettings
        return message.msgType != ChatMsgType.VOICE_ONCE &&
            message.msgType != ChatMsgType.SYSTEM &&
            privacy.forwardMessage == PrivacyOptionScope.ANYONE &&
            (message.isOutgoing || conv.peerAllowForward)
    }

    fun canEditMessage(message: ChatMessageItem): Boolean =
        message.isOutgoing && message.msgType == ChatMsgType.TEXT

    fun canDeleteForEveryone(message: ChatMessageItem): Boolean = message.isOutgoing

    fun openMessageContextMenu(message: ChatMessageItem) {
        _uiState.update { it.copy(selectedContextMessage = message) }
    }

    fun dismissMessageContextMenu() {
        _uiState.update { it.copy(selectedContextMessage = null) }
    }

    fun reactToMessage(message: ChatMessageItem, reactionKey: String) {
        val conv = _uiState.value.activeConversation ?: return
        _uiState.update { it.copy(selectedContextMessage = null) }
        viewModelScope.launch {
            chatRepository.reactToMessage(conv.conversationId, message.messageId, reactionKey)
        }
    }

    fun startEditingMessage(message: ChatMessageItem) {
        if (!canEditMessage(message)) return
        _uiState.update { st ->
            val backup = if (st.editingMessage == null) st.draftText else st.preEditDraftBackup
            st.copy(
                selectedContextMessage = null,
                editingMessage = message,
                preEditDraftBackup = backup,
                replyingToMessage = null,
                draftText = message.text
            )
        }
    }

    fun cancelEditingMessage() {
        _uiState.update { st ->
            if (st.editingMessage == null) return@update st
            st.copy(
                editingMessage = null,
                draftText = st.preEditDraftBackup,
                preEditDraftBackup = ""
            )
        }
    }

    fun submitEditOrSend() {
        val editing = _uiState.value.editingMessage
        if (editing == null) {
            sendText()
            return
        }
        val conv = _uiState.value.activeConversation ?: return
        val newText = _uiState.value.draftText.trim()
        if (newText.isEmpty()) return
        val restoredDraft = _uiState.value.preEditDraftBackup
        _uiState.update {
            it.copy(
                editingMessage = null,
                draftText = restoredDraft,
                preEditDraftBackup = ""
            )
        }
        viewModelScope.launch {
            chatRepository.editTextMessage(conv.conversationId, editing.messageId, newText)
        }
    }

    fun togglePinMessage(message: ChatMessageItem) {
        val conv = _uiState.value.activeConversation ?: return
        val nextPinId = if (conv.pinnedMessageId == message.messageId) "" else message.messageId
        _uiState.update { it.copy(selectedContextMessage = null) }
        viewModelScope.launch {
            chatRepository.pinMessage(conv.conversationId, nextPinId)
        }
    }

    fun unpinBannerMessage() {
        val conv = _uiState.value.activeConversation ?: return
        if (conv.pinnedMessageId.isBlank()) return
        viewModelScope.launch {
            chatRepository.pinMessage(conv.conversationId, "")
        }
    }

    fun openDeleteDialog(message: ChatMessageItem) {
        _uiState.update {
            it.copy(
                selectedContextMessage = null,
                deleteDialogMessage = message
            )
        }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(deleteDialogMessage = null) }
    }

    fun confirmDeleteForMe() {
        val conv = _uiState.value.activeConversation ?: return
        val msg = _uiState.value.deleteDialogMessage ?: return
        _uiState.update { st ->
            val clearEdit = st.editingMessage?.messageId == msg.messageId
            st.copy(
                deleteDialogMessage = null,
                editingMessage = if (clearEdit) null else st.editingMessage,
                draftText = if (clearEdit) st.preEditDraftBackup else st.draftText,
                preEditDraftBackup = if (clearEdit) "" else st.preEditDraftBackup
            )
        }
        viewModelScope.launch {
            chatRepository.deleteMessage(conv.conversationId, msg.messageId, deleteForEveryone = false)
        }
    }

    fun confirmDeleteForEveryone() {
        val conv = _uiState.value.activeConversation ?: return
        val msg = _uiState.value.deleteDialogMessage ?: return
        val allowEveryone = canDeleteForEveryone(msg)
        _uiState.update { st ->
            val clearEdit = st.editingMessage?.messageId == msg.messageId
            st.copy(
                deleteDialogMessage = null,
                editingMessage = if (clearEdit) null else st.editingMessage,
                draftText = if (clearEdit) st.preEditDraftBackup else st.draftText,
                preEditDraftBackup = if (clearEdit) "" else st.preEditDraftBackup
            )
        }
        viewModelScope.launch {
            chatRepository.deleteMessage(conv.conversationId, msg.messageId, deleteForEveryone = allowEveryone)
        }
    }

    fun openForwardSheet(message: ChatMessageItem) {
        if (!canForwardMessage(message)) return
        val cached = buildForwardCandidates(query = "")
        _uiState.update {
            it.copy(
                selectedContextMessage = null,
                forwardingMessage = message,
                forwardSearchQuery = "",
                forwardTargets = cached
            )
        }
        viewModelScope.launch {
            contactsRepository.fetchDiscoverUsers(ContactsTab.ALL, "")
            val updated = buildForwardCandidates(query = _uiState.value.forwardSearchQuery)
            _uiState.update { it.copy(forwardTargets = updated) }
        }
    }

    fun updateForwardSearch(query: String) {
        val clean = query.take(64)
        _uiState.update {
            it.copy(
                forwardSearchQuery = clean,
                forwardTargets = buildForwardCandidates(clean)
            )
        }
    }

    fun dismissForwardSheet() {
        _uiState.update {
            it.copy(
                forwardingMessage = null,
                forwardTargets = emptyList(),
                forwardSearchQuery = ""
            )
        }
    }

    fun confirmForwardTo(
        target: ForwardTargetCandidate,
        forwardedNotice: String,
        restrictedNotice: String
    ) {
        val msg = _uiState.value.forwardingMessage ?: return
        if (!canForwardMessage(msg)) {
            dismissForwardSheet()
            showNotice(restrictedNotice)
            return
        }
        dismissForwardSheet()
        viewModelScope.launch {
            val ok = chatRepository.forwardMessageToPeer(
                peerUserId = target.userId,
                peerDisplayName = target.displayName,
                peerUsername = target.username,
                peerAvatarBase64 = target.avatarBase64,
                sourceMessage = msg
            )
            if (ok) {
                showNotice(forwardedNotice)
            }
        }
    }

    private fun buildForwardCandidates(query: String): List<ForwardTargetCandidate> {
        val q = query.trim().lowercase()
        val byId = LinkedHashMap<String, ForwardTargetCandidate>()
        conversations.value.forEach { conv ->
            if (!conv.isBlocked && conv.peerUserId.isNotBlank()) {
                byId[conv.peerUserId] = ForwardTargetCandidate(
                    userId = conv.peerUserId,
                    displayName = conv.peerDisplayName,
                    username = conv.peerUsername,
                    avatarBase64 = conv.peerAvatarBase64
                )
            }
        }
        contactsRepository.loadCachedUsers().forEach { user ->
            if (user.userId.isNotBlank() && !byId.containsKey(user.userId)) {
                byId[user.userId] = ForwardTargetCandidate(
                    userId = user.userId,
                    displayName = user.displayName,
                    username = user.username,
                    avatarBase64 = ""
                )
            }
        }
        val all = byId.values.toList()
        if (q.isBlank()) return all
        return all.filter {
            it.displayName.lowercase().contains(q) || it.username.lowercase().contains(q)
        }
    }

    // ---- Chat 3-Dots Menu Actions: Disappearing, Mute, Shared Media/Links/Docs, Block, Report ----

    fun canCopyMessages(): Boolean {
        val conv = _uiState.value.activeConversation
        val ownOk = _uiState.value.privacySettings.copyMessage == PrivacyOptionScope.ANYONE
        val peerOk = conv?.peerAllowCopy ?: true
        return ownOk && peerOk
    }

    fun openDisappearingDialog() {
        _uiState.update { it.copy(showDisappearingDialog = true) }
    }

    fun closeDisappearingDialog() {
        _uiState.update { it.copy(showDisappearingDialog = false) }
    }

    fun applyDisappearingTtl(ttlSeconds: Long) {
        val conv = _uiState.value.activeConversation ?: return
        _uiState.update { it.copy(showDisappearingDialog = false) }
        viewModelScope.launch {
            chatRepository.setDisappearingMessages(conv.conversationId, ttlSeconds)
        }
    }

    fun openMuteDialog() {
        _uiState.update { it.copy(showMuteDialog = true) }
    }

    fun closeMuteDialog() {
        _uiState.update { it.copy(showMuteDialog = false) }
    }

    fun applyMuteUntil(mutedUntilMs: Long) {
        val conv = _uiState.value.activeConversation ?: return
        _uiState.update { it.copy(showMuteDialog = false) }
        viewModelScope.launch {
            chatRepository.muteConversation(conv.conversationId, mutedUntilMs)
        }
    }

    fun unmuteConversation() {
        val conv = _uiState.value.activeConversation ?: return
        viewModelScope.launch {
            chatRepository.muteConversation(conv.conversationId, 0L)
        }
    }

    fun openSharedMediaSheet(kind: String) {
        val conv = _uiState.value.activeConversation ?: return
        _uiState.update { it.copy(sharedMediaKind = kind, sharedMediaItems = emptyList()) }
        viewModelScope.launch {
            val items = chatRepository.loadSharedItems(conv.conversationId, kind)
            _uiState.update { it.copy(sharedMediaItems = items) }
        }
    }

    fun closeSharedMediaSheet() {
        _uiState.update { it.copy(sharedMediaKind = null, sharedMediaItems = emptyList()) }
    }

    fun openBlockDialog() {
        _uiState.update { it.copy(showBlockDialog = true) }
    }

    fun closeBlockDialog() {
        _uiState.update { it.copy(showBlockDialog = false) }
    }

    fun confirmToggleBlock() {
        val conv = _uiState.value.activeConversation ?: return
        val targetBlock = !conv.isBlocked
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingBlock = true) }
            when (val res = chatRepository.toggleBlockPeer(conv.peerUserId, targetBlock)) {
                is TelefamAuthResult.Success -> {
                    _uiState.update {
                        it.copy(
                            activeConversation = it.activeConversation?.copy(isBlocked = res.data),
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
        val conv = _uiState.value.activeConversation ?: return
        val reason = _uiState.value.selectedReportReason.wire
        val details = _uiState.value.reportDetails
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReport = true, reportError = null) }
            when (val res = chatRepository.reportPeer(conv.peerUserId, reason, details)) {
                is TelefamAuthResult.Success -> {
                    _uiState.update { it.copy(isSubmittingReport = false, reportStep = 3, reportError = null) }
                }
                is TelefamAuthResult.Failure -> {
                    _uiState.update { it.copy(isSubmittingReport = false, reportError = res.userMessage) }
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

    override fun onCleared() {
        flushDraftNow()
        stopAllAudioAndRecording()
        super.onCleared()
    }

    class Factory(
        private val chatRepository: TelefamChatRepository,
        private val stickerRepository: TelefamStickerRepository,
        private val preferencesRepository: TelefamPreferencesRepository,
        private val authRepository: TelefamAuthRepository,
        private val contactsRepository: TelefamContactsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TelefamChatViewModel(
                chatRepository = chatRepository,
                stickerRepository = stickerRepository,
                preferencesRepository = preferencesRepository,
                authRepository = authRepository,
                contactsRepository = contactsRepository
            ) as T
        }
    }
}

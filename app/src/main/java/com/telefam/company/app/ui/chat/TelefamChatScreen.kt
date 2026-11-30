package com.telefam.company.app.ui.chat

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import com.telefam.company.app.R
import com.telefam.company.app.data.remote.KlipdropMediaItem
import com.telefam.company.app.data.repository.ChatConversationSummary
import com.telefam.company.app.data.repository.ChatMessageItem
import com.telefam.company.app.data.repository.PrivacyOptionScope
import com.telefam.company.app.data.repository.TelefamChatThemeId
import com.telefam.company.app.ui.auth.ChatThemePalette
import com.telefam.company.app.ui.auth.OtherUserBlockConfirmDialog
import com.telefam.company.app.ui.auth.OtherUserReportSheet
import com.telefam.company.app.ui.auth.TelefamChatThemeBackgroundCanvas
import com.telefam.company.app.ui.auth.TelefamChatThemeCatalog
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun TelefamChatScreen(
    chatViewModel: TelefamChatViewModel,
    themeId: TelefamChatThemeId,
    onBack: () -> Unit,
    onOpenPeerProfile: (ChatConversationSummary) -> Unit,
    onComingSoon: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val uiState by chatViewModel.uiState.collectAsStateWithLifecycle()
    val messages by chatViewModel.messages.collectAsStateWithLifecycle()
    val typingMap by chatViewModel.typingByConversation.collectAsStateWithLifecycle()

    val conversation = uiState.activeConversation ?: return
    val palette = remember(themeId, tc.isDark) { TelefamChatThemeCatalog.paletteFor(themeId, tc.isDark) }
    val imageLoader = rememberTelefamAnimatedImageLoader()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val copiedMsgText = stringResource(R.string.chat_copied_message)
    val copyRestrictedText = stringResource(R.string.chat_copy_restricted)
    val forwardedNoticeText = stringResource(R.string.chat_forwarded_notice)
    val forwardRestrictedText = stringResource(R.string.chat_forward_restricted)
    val permDeniedText = stringResource(R.string.chat_voice_permission_denied)

    BackHandler {
        when {
            uiState.selectedContextMessage != null -> chatViewModel.dismissMessageContextMenu()
            uiState.deleteDialogMessage != null -> chatViewModel.dismissDeleteDialog()
            uiState.forwardingMessage != null -> chatViewModel.dismissForwardSheet()
            uiState.editingMessage != null -> chatViewModel.cancelEditingMessage()
            uiState.viewOnceModalMessage != null -> chatViewModel.closeViewOncePlayerAndShred()
            uiState.showStickerSheet -> chatViewModel.closeStickerSheet()
            else -> onBack()
        }
    }

    // Enforce screenshot protection cleanly while chat is visible (honors both own & peer privacy settings)
    DisposableEffect(view, uiState.privacySettings.whoCanScreenshot, conversation.peerAllowScreenshot) {
        val window = view.context.findActivity()?.window
        val blockScreenshots = uiState.privacySettings.whoCanScreenshot == PrivacyOptionScope.NO_ONE ||
            !conversation.peerAllowScreenshot
        if (window != null) {
            if (blockScreenshots) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        onDispose {
            if (blockScreenshots && window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                chatViewModel.flushDraftNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val recordAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            chatViewModel.startVoiceRecording(permDeniedText)
        } else {
            chatViewModel.showNotice(permDeniedText)
        }
    }

    // Auto-scroll to bottom when new message arrives
    LaunchedEffect(messages.size, conversation.conversationId) {
        if (messages.isNotEmpty() && listState.firstVisibleItemIndex >= (messages.size - 4).coerceAtLeast(0)) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    // Lazy cursor pagination trigger near top
    val shouldLoadOlder by remember(uiState.hasMoreMessages, uiState.isLoadingOlder, messages.size) {
        derivedStateOf {
            messages.isNotEmpty() &&
                uiState.hasMoreMessages &&
                !uiState.isLoadingOlder &&
                listState.firstVisibleItemIndex <= 2
        }
    }
    LaunchedEffect(shouldLoadOlder) {
        if (shouldLoadOlder) {
            chatViewModel.loadMoreMessages()
        }
    }

    val density = LocalDensity.current
    var topOverlayHeightPx by remember { mutableIntStateOf(0) }
    var bottomOverlayHeightPx by remember { mutableIntStateOf(0) }
    val topInsetDp = with(density) { topOverlayHeightPx.toDp() }
    val bottomInsetDp = with(density) { bottomOverlayHeightPx.toDp() }

    Box(modifier = modifier.fillMaxSize()) {
        TelefamChatThemeBackgroundCanvas(
            themeId = themeId,
            isDark = tc.isDark,
            compactTileScale = 1.0f,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            if (messages.isEmpty()) {
                ChatEmptyGreetingCard(
                    greetingSticker = uiState.greetingSticker,
                    isDark = tc.isDark,
                    imageLoader = imageLoader,
                    onSendGreeting = chatViewModel::sendGreetingSticker,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(top = topInsetDp, bottom = bottomInsetDp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        top = topInsetDp + 6.dp,
                        bottom = bottomInsetDp + 8.dp
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (uiState.isLoadingOlder) {
                        item(key = "loading_older") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = TelefamColors.CrimsonRed,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    itemsIndexed(messages, key = { _, it -> it.messageId }) { index, msg ->
                        val prev = messages.getOrNull(index - 1)
                        if (prev == null || !isSameCalendarDay(prev.createdAtMs, msg.createdAtMs)) {
                            ChatDateSeparatorPill(
                                label = formatDateSeparator(msg.createdAtMs),
                                isDark = tc.isDark
                            )
                        }
                        TelefamMessageBubbleRow(
                            message = msg,
                            conversation = conversation,
                            palette = palette,
                            isDark = tc.isDark,
                            imageLoader = imageLoader,
                            isVoicePlaying = uiState.activePlayingMessageId == msg.messageId,
                            voiceProgress = uiState.activePlaybackProgress,
                            onSwipeReply = chatViewModel::startReplyTo,
                            onJumpToReply = { targetId ->
                                val idx = messages.indexOfFirst { it.messageId == targetId }
                                if (idx >= 0) {
                                    coroutineScope.launch { listState.animateScrollToItem(idx) }
                                }
                            },
                            onLongPress = chatViewModel::openMessageContextMenu,
                            onReactionClick = chatViewModel::reactToMessage,
                            onPlayPauseVoice = chatViewModel::playOrPauseVoiceMessage,
                            onOpenViewOnce = chatViewModel::openViewOncePlayer
                        )
                    }
                }
            }

            if (uiState.noticeMessage != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = tc.cardSurface,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottomInsetDp + 10.dp)
                ) {
                    Text(
                        text = uiState.noticeMessage!!,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tc.textPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { topOverlayHeightPx = it.height }
            ) {
                ChatFloatingTopBar(
                    conversation = conversation,
                    isPeerTyping = typingMap[conversation.conversationId] == true,
                    isDark = tc.isDark,
                    onBack = onBack,
                    onHeaderClick = { onOpenPeerProfile(conversation) },
                    onCallClick = onComingSoon,
                    onOpenShared = chatViewModel::openSharedMediaSheet,
                    onOpenDisappearing = chatViewModel::openDisappearingDialog,
                    onToggleMute = {
                        if (conversation.isMuted) chatViewModel.unmuteConversation()
                        else chatViewModel.openMuteDialog()
                    },
                    onOpenBlock = chatViewModel::openBlockDialog,
                    onOpenReport = chatViewModel::openReportSheet
                )

                if (conversation.disappearingTtlSec > 0L || conversation.isMuted || conversation.isBlocked) {
                    ChatStatusPillRow(conversation = conversation, isDark = tc.isDark)
                }

                if (conversation.pinnedMessageId.isNotBlank()) {
                    val pinnedMsg = messages.firstOrNull { it.messageId == conversation.pinnedMessageId }
                    ChatPinnedMessageBanner(
                        pinnedMessage = pinnedMsg,
                        isDark = tc.isDark,
                        accentColor = palette.selectionBorder,
                        onJumpToPinned = {
                            val idx = messages.indexOfFirst { it.messageId == conversation.pinnedMessageId }
                            if (idx >= 0) {
                                coroutineScope.launch { listState.animateScrollToItem(idx) }
                            }
                        },
                        onUnpin = chatViewModel::unpinBannerMessage
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { bottomOverlayHeightPx = it.height }
            ) {
                if (uiState.editingMessage != null) {
                    ChatEditComposerBar(
                        editingMessage = uiState.editingMessage!!,
                        palette = palette,
                        isDark = tc.isDark,
                        onCancel = chatViewModel::cancelEditingMessage
                    )
                } else if (uiState.replyingToMessage != null) {
                    ChatReplyComposerBar(
                        replyTarget = uiState.replyingToMessage!!,
                        peerName = conversation.peerDisplayName,
                        palette = palette,
                        isDark = tc.isDark,
                        onCancel = chatViewModel::clearReplyTarget
                    )
                }

                if (conversation.isBlocked) {
                    Surface(
                        color = tc.cardSurface.copy(alpha = 0.94f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        Text(
                            text = stringResource(R.string.chat_blocked_banner),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tc.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp)
                        )
                    }
                } else if (uiState.isRecordingVoice) {
                    ChatVoiceRecorderBar(
                        durationMs = uiState.voiceDurationMs,
                        isPaused = uiState.isRecordingPaused,
                        isPreviewPlaying = uiState.isPreviewPlaying,
                        previewProgress = uiState.previewPlaybackProgress,
                        amplitudes = uiState.voiceAmplitudeBars,
                        viewOnce = uiState.voiceViewOnce,
                        isDark = tc.isDark,
                        accentColor = palette.outgoingStart,
                        onDiscard = chatViewModel::discardVoiceDraft,
                        onPauseForPreview = chatViewModel::pauseVoiceForPreview,
                        onTogglePlayPreview = chatViewModel::toggleDraftVoicePreviewPlayback,
                        onToggleViewOnce = chatViewModel::toggleVoiceViewOnce,
                        onSend = chatViewModel::sendRecordedVoice
                    )
                } else {
                    ChatBottomComposeBar(
                        draftText = uiState.draftText,
                        isDark = tc.isDark,
                        accentColor = palette.outgoingStart,
                        isEditing = uiState.editingMessage != null,
                        onDraftChanged = chatViewModel::onDraftChanged,
                        onOpenStickers = chatViewModel::openStickerSheet,
                        onGiftClick = onComingSoon,
                        onAttachClick = onComingSoon,
                        onSendClick = chatViewModel::submitEditOrSend,
                        onMicClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                chatViewModel.startVoiceRecording(permDeniedText)
                            } else {
                                recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    )
                }
            }
        }

        if (uiState.selectedContextMessage != null) {
            val selectedMsg = uiState.selectedContextMessage!!
            val liveMsg = messages.firstOrNull { it.messageId == selectedMsg.messageId } ?: selectedMsg
            TelefamMessageContextOverlay(
                message = liveMsg,
                isDark = tc.isDark,
                isPinned = conversation.pinnedMessageId == liveMsg.messageId,
                canCopy = chatViewModel.canCopyMessage(liveMsg),
                canForward = chatViewModel.canForwardMessage(liveMsg),
                canEdit = chatViewModel.canEditMessage(liveMsg),
                onReact = { key -> chatViewModel.reactToMessage(liveMsg, key) },
                onReply = { chatViewModel.startReplyTo(liveMsg) },
                onCopy = {
                    if (chatViewModel.canCopyMessage(liveMsg)) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("message", liveMsg.text))
                        chatViewModel.dismissMessageContextMenu()
                        chatViewModel.showNotice(copiedMsgText)
                    } else {
                        chatViewModel.dismissMessageContextMenu()
                        chatViewModel.showNotice(copyRestrictedText)
                    }
                },
                onForward = { chatViewModel.openForwardSheet(liveMsg) },
                onPinToggle = { chatViewModel.togglePinMessage(liveMsg) },
                onEdit = { chatViewModel.startEditingMessage(liveMsg) },
                onDelete = { chatViewModel.openDeleteDialog(liveMsg) },
                onDismiss = chatViewModel::dismissMessageContextMenu
            )
        }
    }

    if (uiState.showStickerSheet) {
        TelefamStickerSheet(
            activeTab = uiState.stickerTab,
            searchQuery = uiState.stickerQuery,
            items = uiState.stickerItems,
            isLoading = uiState.stickerLoading,
            hasNext = uiState.stickerHasNext,
            errorMessage = uiState.stickerError,
            previewItem = uiState.previewingMediaItem,
            imageLoader = imageLoader,
            onSelectTab = chatViewModel::selectStickerTab,
            onSearchChanged = chatViewModel::searchStickers,
            onRetry = chatViewModel::retryStickers,
            onLoadMore = chatViewModel::loadMoreStickers,
            onItemClick = chatViewModel::openMediaPreview,
            onDismissPreview = chatViewModel::dismissMediaPreview,
            onConfirmSendPreview = chatViewModel::confirmSendPreviewMedia,
            onDismiss = chatViewModel::closeStickerSheet
        )
    }

    if (uiState.viewOnceModalMessage != null) {
        TelefamViewOnceAudioDialog(
            durationMs = uiState.viewOnceModalMessage!!.mediaDurationMs,
            progress = uiState.viewOnceProgress,
            onCloseAndShred = chatViewModel::closeViewOncePlayerAndShred
        )
    }

    if (uiState.showDisappearingDialog) {
        TelefamDisappearingDialog(
            currentTtlSec = conversation.disappearingTtlSec,
            onApply = chatViewModel::applyDisappearingTtl,
            onDismiss = chatViewModel::closeDisappearingDialog
        )
    }

    if (uiState.showMuteDialog) {
        TelefamMuteDialog(
            onSelectMuteUntil = chatViewModel::applyMuteUntil,
            onDismiss = chatViewModel::closeMuteDialog
        )
    }

    if (uiState.sharedMediaKind != null) {
        TelefamSharedMediaSheet(
            kind = uiState.sharedMediaKind!!,
            items = uiState.sharedMediaItems,
            imageLoader = imageLoader,
            onPlayVoice = { msg ->
                chatViewModel.closeSharedMediaSheet()
                chatViewModel.playOrPauseVoiceMessage(msg)
            },
            onDismiss = chatViewModel::closeSharedMediaSheet
        )
    }

    if (uiState.showBlockDialog) {
        OtherUserBlockConfirmDialog(
            isCurrentlyBlocked = conversation.isBlocked,
            isUpdating = uiState.isUpdatingBlock,
            onConfirm = chatViewModel::confirmToggleBlock,
            onDismiss = chatViewModel::closeBlockDialog
        )
    }

    if (uiState.showReportSheet) {
        OtherUserReportSheet(
            step = uiState.reportStep,
            selectedReason = uiState.selectedReportReason,
            details = uiState.reportDetails,
            isSubmitting = uiState.isSubmittingReport,
            errorMessage = uiState.reportError,
            onSelectReason = chatViewModel::selectReportReason,
            onDetailsChanged = chatViewModel::updateReportDetails,
            onNext = chatViewModel::nextReportStep,
            onBack = chatViewModel::previousReportStep,
            onSubmit = chatViewModel::submitReport,
            onDismiss = chatViewModel::closeReportSheet
        )
    }

    if (uiState.deleteDialogMessage != null) {
        val delMsg = uiState.deleteDialogMessage!!
        TelefamDeleteMessageDialog(
            canDeleteForEveryone = chatViewModel.canDeleteForEveryone(delMsg),
            onDeleteForMe = chatViewModel::confirmDeleteForMe,
            onDeleteForEveryone = chatViewModel::confirmDeleteForEveryone,
            onDismiss = chatViewModel::dismissDeleteDialog
        )
    }

    if (uiState.forwardingMessage != null) {
        TelefamForwardSheet(
            targets = uiState.forwardTargets,
            searchQuery = uiState.forwardSearchQuery,
            onSearchChanged = chatViewModel::updateForwardSearch,
            onSelectTarget = { target ->
                chatViewModel.confirmForwardTo(
                    target = target,
                    forwardedNotice = forwardedNoticeText,
                    restrictedNotice = forwardRestrictedText
                )
            },
            onDismiss = chatViewModel::dismissForwardSheet
        )
    }
}

@Composable
private fun ChatFloatingTopBar(
    conversation: ChatConversationSummary,
    isPeerTyping: Boolean,
    isDark: Boolean,
    onBack: () -> Unit,
    onHeaderClick: () -> Unit,
    onCallClick: () -> Unit,
    onOpenShared: (String) -> Unit,
    onOpenDisappearing: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenBlock: () -> Unit,
    onOpenReport: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val pillBg = if (isDark) Color(0xFF1A2430).copy(alpha = 0.84f) else Color.White.copy(alpha = 0.88f)
    val contentTint = if (isDark) TelefamColors.PureWhite else Color(0xFF15202B)
    val subTint = if (isDark) Color(0xFFA9B9CA) else Color(0xFF5A6877)
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = pillBg,
            modifier = Modifier
                .size(44.dp)
                .testTag("chat_back_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = contentTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Surface(
            onClick = onHeaderClick,
            shape = RoundedCornerShape(23.dp),
            color = pillBg,
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
                .testTag("chat_header_profile_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChatPeerAvatar(
                    displayName = conversation.peerDisplayName,
                    initials = conversation.initials,
                    avatarBase64 = conversation.peerAvatarBase64,
                    isOnline = conversation.peerOnline,
                    showOnlineDot = true,
                    size = 34.dp,
                    avatarBg = if (isDark) TelefamColors.ContactAvatarBgDark else TelefamColors.ContactAvatarBgLight,
                    avatarTextColor = if (isDark) TelefamColors.ContactAvatarTextDark else TelefamColors.ContactAvatarTextLight,
                    ringColor = pillBg
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = conversation.peerDisplayName.ifBlank { "@${conversation.peerUsername}" },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = contentTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isPeerTyping -> stringResource(R.string.chat_status_typing)
                            conversation.peerOnline -> stringResource(R.string.chat_status_online)
                            else -> stringResource(R.string.chat_status_last_seen)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = if (isPeerTyping) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isPeerTyping) TelefamColors.CrimsonRed else subTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = pillBg,
            modifier = Modifier.height(44.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onCallClick,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("chat_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = stringResource(R.string.cd_chat_call),
                        tint = contentTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("chat_more_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                            tint = contentTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = tc.cardSurface
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.PermMedia, null, tint = tc.textPrimary) },
                            text = { Text(stringResource(R.string.chat_menu_media), color = tc.textPrimary) },
                            onClick = { menuExpanded = false; onOpenShared("media") }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Link, null, tint = tc.textPrimary) },
                            text = { Text(stringResource(R.string.chat_menu_links), color = tc.textPrimary) },
                            onClick = { menuExpanded = false; onOpenShared("links") }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Description, null, tint = tc.textPrimary) },
                            text = { Text(stringResource(R.string.chat_menu_docs), color = tc.textPrimary) },
                            onClick = { menuExpanded = false; onOpenShared("docs") }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Timer, null, tint = TelefamColors.CrimsonRed) },
                            text = { Text(stringResource(R.string.chat_menu_disappearing), color = tc.textPrimary) },
                            onClick = { menuExpanded = false; onOpenDisappearing() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.NotificationsOff, null, tint = tc.textPrimary) },
                            text = {
                                Text(
                                    text = if (conversation.isMuted) stringResource(R.string.chat_menu_unmute)
                                    else stringResource(R.string.chat_menu_mute),
                                    color = tc.textPrimary
                                )
                            },
                            onClick = { menuExpanded = false; onToggleMute() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Flag, null, tint = TelefamColors.CrimsonRed) },
                            text = { Text(stringResource(R.string.chat_menu_report), color = tc.textPrimary) },
                            onClick = { menuExpanded = false; onOpenReport() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Block, null, tint = TelefamColors.CrimsonRed) },
                            text = {
                                Text(
                                    text = if (conversation.isBlocked) stringResource(R.string.chat_menu_unblock)
                                    else stringResource(R.string.chat_menu_block),
                                    color = TelefamColors.CrimsonRed
                                )
                            },
                            onClick = { menuExpanded = false; onOpenBlock() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatStatusPillRow(
    conversation: ChatConversationSummary,
    isDark: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (conversation.disappearingTtlSec > 0L) {
            val hours = (conversation.disappearingTtlSec / 3600L).coerceAtLeast(1L)
            val label = when (conversation.disappearingTtlSec) {
                86_400L -> stringResource(R.string.chat_disappearing_1d)
                604_800L -> stringResource(R.string.chat_disappearing_1w)
                2_592_000L -> stringResource(R.string.chat_disappearing_1m)
                else -> "${hours}h"
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isDark) Color(0xFF1E2A38).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.85f)
            ) {
                Text(
                    text = "${stringResource(R.string.chat_disappearing_badge_prefix)} $label",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = TelefamColors.CrimsonRed,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        if (conversation.isMuted) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isDark) Color(0xFF1E2A38).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.85f)
            ) {
                Text(
                    text = stringResource(R.string.chat_muted_label),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = if (isDark) Color(0xFFD0DCE8) else Color(0xFF475569),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatEmptyGreetingCard(
    greetingSticker: KlipdropMediaItem?,
    isDark: Boolean,
    imageLoader: ImageLoader,
    onSendGreeting: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardBg = if (isDark) Color(0xFF1C2733).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.82f)
    val titleColor = if (isDark) TelefamColors.PureWhite else Color(0xFF18222C)
    val subColor = if (isDark) Color(0xFFD0DCE8) else Color(0xFF4B5B6B)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        modifier = modifier
            .padding(horizontal = 32.dp)
            .widthIn(max = 290.dp)
            .testTag("chat_empty_greeting_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.chat_empty_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = titleColor,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.chat_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = subColor,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .background(Color.Transparent)
                    .clickable(
                        enabled = greetingSticker != null,
                        role = Role.Button,
                        onClick = onSendGreeting
                    )
                    .testTag("chat_greeting_sticker"),
                contentAlignment = Alignment.Center
            ) {
                if (greetingSticker != null) {
                    KlipdropAnimatedMediaView(
                        source = greetingSticker.animatableUrl,
                        fallbackPreviewUrl = greetingSticker.previewUrl,
                        ext = greetingSticker.ext,
                        isClipVideo = false,
                        contentDescription = greetingSticker.title.ifBlank { stringResource(R.string.chat_decrypted_sticker) },
                        imageLoader = imageLoader,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LucideStickerSmileyIcon(tint = TelefamColors.CrimsonRed, size = 56.dp)
                }
            }
        }
    }
}

@Composable
private fun ChatReplyComposerBar(
    replyTarget: ChatMessageItem,
    peerName: String,
    palette: ChatThemePalette,
    isDark: Boolean,
    onCancel: () -> Unit
) {
    val barBg = if (isDark) Color(0xFF1A2430).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.95f)
    val title = if (replyTarget.isOutgoing) stringResource(R.string.chat_reply_you) else peerName
    val snippet = replyTarget.text.ifBlank { replyTarget.msgType.wire.replace('_', ' ') }

    Surface(color = barBg, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(30.dp)
                    .clip(CircleShape)
                    .background(TelefamColors.CrimsonRed)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.selectionBorder,
                    maxLines = 1
                )
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDark) Color(0xFFD0DCE8) else Color(0xFF475569),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.chat_cancel),
                    tint = if (isDark) Color.White else Color(0xFF334155),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatPinnedMessageBanner(
    pinnedMessage: ChatMessageItem?,
    isDark: Boolean,
    accentColor: Color,
    onJumpToPinned: () -> Unit,
    onUnpin: () -> Unit
) {
    val barBg = if (isDark) Color(0xFF1A2430).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.90f)
    val subTint = if (isDark) Color(0xFFD0DCE8) else Color(0xFF475569)
    val snippet = pinnedMessage?.text?.ifBlank {
        pinnedMessage.msgType.wire.replace('_', ' ')
    } ?: stringResource(R.string.chat_pinned_message_label)

    Surface(
        onClick = onJumpToPinned,
        shape = RoundedCornerShape(14.dp),
        color = barBg,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .testTag("chat_pinned_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LucidePushPinIcon(tint = accentColor, size = 16.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.chat_pinned_message_label),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = accentColor,
                    maxLines = 1
                )
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = subTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onUnpin,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("chat_pinned_banner_unpin")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_chat_unpin),
                    tint = if (isDark) Color.White else Color(0xFF334155),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatEditComposerBar(
    editingMessage: ChatMessageItem,
    palette: ChatThemePalette,
    isDark: Boolean,
    onCancel: () -> Unit
) {
    val barBg = if (isDark) Color(0xFF1A2430).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.95f)
    Surface(color = barBg, modifier = Modifier.fillMaxWidth().testTag("chat_edit_composer_bar")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = null,
                tint = palette.selectionBorder,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.chat_edit_message_label),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.selectionBorder,
                    maxLines = 1
                )
                Text(
                    text = editingMessage.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDark) Color(0xFFD0DCE8) else Color(0xFF475569),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("chat_cancel_edit_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.chat_cancel),
                    tint = if (isDark) Color.White else Color(0xFF334155),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatBottomComposeBar(
    draftText: String,
    isDark: Boolean,
    accentColor: Color,
    isEditing: Boolean = false,
    onDraftChanged: (String) -> Unit,
    onOpenStickers: () -> Unit,
    onGiftClick: () -> Unit,
    onAttachClick: () -> Unit,
    onSendClick: () -> Unit,
    onMicClick: () -> Unit
) {
    val pillBg = if (isDark) Color(0xFF1B2634).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f)
    val textTint = if (isDark) TelefamColors.PureWhite else Color(0xFF15202B)
    val iconTint = if (isDark) Color(0xFFB3C2D1) else Color(0xFF5A6877)
    val hasText = draftText.isNotBlank() || isEditing

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(23.dp),
            color = pillBg,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 46.dp, max = 112.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenStickers,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("chat_stickers_button")
                ) {
                    LucideStickerSmileyIcon(tint = iconTint, size = 22.dp)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (draftText.isEmpty()) {
                        Text(
                            text = stringResource(R.string.chat_message_placeholder),
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = iconTint
                        )
                    }
                    BasicTextField(
                        value = draftText,
                        onValueChange = onDraftChanged,
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = textTint,
                            fontSize = 15.5.sp
                        ),
                        cursorBrush = SolidColor(TelefamColors.CrimsonRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_message_input")
                    )
                }

                // Hide Gift & Paperclip cleanly while user is typing text
                AnimatedVisibility(
                    visible = !hasText,
                    enter = fadeIn() + expandHorizontally(),
                    exit = fadeOut() + shrinkHorizontally()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onGiftClick,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("chat_gift_button")
                        ) {
                            LucideGiftBoxIcon(tint = iconTint, size = 20.dp)
                        }
                        IconButton(
                            onClick = onAttachClick,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("chat_attach_button")
                        ) {
                            LucidePaperclipIcon(tint = iconTint, size = 20.dp)
                        }
                    }
                }
            }
        }

        Surface(
            onClick = if (hasText) onSendClick else onMicClick,
            shape = CircleShape,
            color = accentColor,
            modifier = Modifier
                .size(46.dp)
                .testTag(if (hasText) "chat_send_button" else "chat_mic_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isEditing) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.cd_chat_save_edit),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                } else if (hasText) {
                    LucidePaperPlaneSendIcon(tint = Color.White, size = 20.dp)
                } else {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = stringResource(R.string.cd_chat_mic),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatVoiceRecorderBar(
    durationMs: Int,
    isPaused: Boolean,
    isPreviewPlaying: Boolean,
    previewProgress: Float,
    amplitudes: List<Float>,
    viewOnce: Boolean,
    isDark: Boolean,
    accentColor: Color,
    onDiscard: () -> Unit,
    onPauseForPreview: () -> Unit,
    onTogglePlayPreview: () -> Unit,
    onToggleViewOnce: () -> Unit,
    onSend: () -> Unit
) {
    val pillBg = if (isDark) Color(0xFF1B2634).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.95f)
    val textTint = if (isDark) TelefamColors.PureWhite else Color(0xFF15202B)
    val mutedTint = if (isDark) Color(0xFFB3C2D1) else Color(0xFF5A6877)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = pillBg,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDiscard,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("voice_discard_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_chat_discard_voice),
                        tint = TelefamColors.CrimsonRed,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Text(
                    text = formatAudioDuration(durationMs),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = textTint
                )
                Spacer(modifier = Modifier.width(8.dp))

                VoiceWaveformBars(
                    amplitudes = amplitudes,
                    progress = if (isPaused) previewProgress else 1f,
                    activeColor = TelefamColors.CrimsonRed,
                    inactiveColor = mutedTint.copy(alpha = 0.4f),
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = if (isPaused) onTogglePlayPreview else onPauseForPreview,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("voice_pause_preview_button")
                ) {
                    Icon(
                        imageVector = if (!isPaused || isPreviewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(
                            if (isPaused) R.string.cd_chat_play_preview else R.string.cd_chat_pause_record
                        ),
                        tint = textTint,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(if (viewOnce) TelefamColors.CrimsonRed else Color.Transparent)
                        .clickable(role = Role.Switch, onClick = onToggleViewOnce)
                        .padding(6.dp)
                        .testTag("voice_view_once_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    LucideViewOnceCircleIcon(
                        tint = if (viewOnce) Color.White else mutedTint,
                        active = viewOnce,
                        size = 20.dp
                    )
                }
            }
        }

        Surface(
            onClick = onSend,
            shape = CircleShape,
            color = accentColor,
            modifier = Modifier
                .size(48.dp)
                .testTag("voice_send_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                LucidePaperPlaneSendIcon(tint = Color.White, size = 20.dp)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun isSameCalendarDay(aMs: Long, bMs: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = aMs }
    val cb = Calendar.getInstance().apply { timeInMillis = bMs }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
        ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}

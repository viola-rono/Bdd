package com.telefam.company.app.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import com.telefam.company.app.R
import com.telefam.company.app.data.repository.ChatConversationSummary
import com.telefam.company.app.data.repository.ChatMessageItem
import com.telefam.company.app.data.repository.ChatMsgType
import com.telefam.company.app.data.repository.ReactionBadge
import com.telefam.company.app.ui.auth.ChatThemePalette
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors
import kotlin.math.roundToInt

@Composable
fun ChatDateSeparatorPill(
    label: String,
    isDark: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isDark) Color(0xFF1D2733).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.80f)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = if (isDark) Color(0xFFDDE6F0) else Color(0xFF283442),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TelefamMessageBubbleRow(
    message: ChatMessageItem,
    conversation: ChatConversationSummary,
    palette: ChatThemePalette,
    isDark: Boolean,
    imageLoader: ImageLoader,
    isVoicePlaying: Boolean,
    voiceProgress: Float,
    onSwipeReply: (ChatMessageItem) -> Unit,
    onJumpToReply: (String) -> Unit,
    onLongPress: (ChatMessageItem) -> Unit,
    onReactionClick: (ChatMessageItem, String) -> Unit,
    onPlayPauseVoice: (ChatMessageItem) -> Unit,
    onOpenViewOnce: (ChatMessageItem) -> Unit
) {
    val tc = LocalTelefamColors.current
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 48.dp.toPx() }
    var dragOffsetPx by remember(message.messageId) { mutableFloatStateOf(0f) }

    val isOutgoing = message.isOutgoing
    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 5.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 5.dp)
    }

    val isStickerMedia = message.msgType == ChatMsgType.STICKER ||
        message.msgType == ChatMsgType.GIF ||
        message.msgType == ChatMsgType.CLIP

    val timeColor = if (isOutgoing) palette.outgoingTimeText else palette.incomingTimeText
    val textColor = if (isOutgoing) palette.outgoingText else palette.incomingText

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    val next = (dragOffsetPx + delta).coerceIn(-swipeThresholdPx * 1.4f, swipeThresholdPx * 1.4f)
                    dragOffsetPx = next
                },
                onDragStopped = {
                    if (kotlin.math.abs(dragOffsetPx) >= swipeThresholdPx * 0.85f) {
                        onSwipeReply(message)
                    }
                    dragOffsetPx = 0f
                }
            )
            .testTag("chat_msg_${message.messageId}"),
        contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        if (kotlin.math.abs(dragOffsetPx) > 12f) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Reply,
                contentDescription = null,
                tint = palette.selectionBorder,
                modifier = Modifier
                    .align(if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 6.dp)
                    .size(20.dp)
            )
        }

        Column(
            horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
            modifier = Modifier
                .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
        ) {
            if (isStickerMedia) {
                Column(
                    horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
                    modifier = Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = { onLongPress(message) }
                    )
                ) {
                    if (message.isForwarded) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isDark) Color(0xFF1B2430).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.84f)
                        ) {
                            BubbleForwardedLabel(
                                tint = if (isDark) Color(0xFFD5E1EE) else Color(0xFF475569),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    if (message.replySnippet.isNotBlank()) {
                        QuoteBlockInBubble(
                            senderName = message.replySenderName,
                            snippet = message.replySnippet,
                            accentColor = palette.selectionBorder,
                            bgColor = if (isDark) Color(0xFF1D2733).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.88f),
                            textColor = tc.textPrimary,
                            onClick = { onJumpToReply(message.replyToMessageId) }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .background(Color.Transparent)
                    ) {
                        KlipdropAnimatedMediaView(
                            source = message.localFilePath.ifBlank { message.mediaUrl },
                            fallbackPreviewUrl = message.mediaPreviewUrl,
                            ext = message.mediaExt,
                            isClipVideo = message.msgType == ChatMsgType.CLIP,
                            contentDescription = message.msgType.wire,
                            imageLoader = imageLoader,
                            modifier = Modifier.size(144.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isDark) Color(0xFF1B2430).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.82f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (message.editedAtMs > 0L) {
                                Text(
                                    text = stringResource(R.string.chat_edited_label),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = if (isDark) Color(0xFFD5E1EE) else Color(0xFF475569)
                                )
                            }
                            Text(
                                text = formatMessageTime(message.createdAtMs),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                                color = if (isDark) Color(0xFFD5E1EE) else Color(0xFF475569)
                            )
                            if (isOutgoing) {
                                TelefamMessageStatusIcon(
                                    status = message.status,
                                    tint = if (isDark) Color(0xFFD5E1EE) else Color(0xFF475569),
                                    peerInitials = conversation.initials,
                                    peerAvatarBase64 = conversation.peerAvatarBase64,
                                    size = 13.dp
                                )
                            }
                        }
                    }
                }
            } else if (message.msgType == ChatMsgType.VOICE_ONCE) {
                ViewOnceVoiceCapsule(
                    message = message,
                    conversation = conversation,
                    palette = palette,
                    bubbleShape = bubbleShape,
                    textColor = textColor,
                    timeColor = timeColor,
                    onOpenViewOnce = { onOpenViewOnce(message) },
                    onLongPress = { onLongPress(message) }
                )
            } else {
                val bubbleModifier = if (isOutgoing) {
                    Modifier.background(
                        brush = Brush.horizontalGradient(listOf(palette.outgoingStart, palette.outgoingEnd)),
                        shape = bubbleShape
                    )
                } else {
                    Modifier.background(color = palette.incomingBg, shape = bubbleShape)
                }

                Box(
                    modifier = Modifier
                        .widthIn(min = 84.dp, max = 308.dp)
                        .clip(bubbleShape)
                        .then(bubbleModifier)
                        .combinedClickable(
                            onClick = {
                                if (message.msgType == ChatMsgType.VOICE) {
                                    onPlayPauseVoice(message)
                                }
                            },
                            onLongClick = { onLongPress(message) }
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    if (message.msgType == ChatMsgType.VOICE) {
                        Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                            if (message.isForwarded) {
                                BubbleForwardedLabel(tint = timeColor)
                                Spacer(modifier = Modifier.height(3.dp))
                            }
                            if (message.replySnippet.isNotBlank()) {
                                QuoteBlockInBubble(
                                    senderName = message.replySenderName.ifBlank { conversation.peerDisplayName },
                                    snippet = message.replySnippet,
                                    accentColor = if (isOutgoing) Color.White.copy(alpha = 0.85f) else palette.incomingNameAccent,
                                    bgColor = if (isOutgoing) Color.White.copy(alpha = 0.16f) else palette.incomingNameAccent.copy(alpha = 0.12f),
                                    textColor = textColor,
                                    onClick = { onJumpToReply(message.replyToMessageId) }
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isOutgoing) Color.White.copy(alpha = 0.22f)
                                            else palette.selectionBorder.copy(alpha = 0.16f)
                                        )
                                        .clickable(role = Role.Button) { onPlayPauseVoice(message) }
                                        .testTag("voice_play_${message.messageId}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isVoicePlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = stringResource(R.string.cd_chat_play_preview),
                                        tint = if (isOutgoing) Color.White else palette.selectionBorder,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    VoiceWaveformBars(
                                        amplitudes = emptyList(),
                                        progress = if (isVoicePlaying) voiceProgress else 0f,
                                        activeColor = if (isOutgoing) Color.White else palette.selectionBorder,
                                        inactiveColor = textColor.copy(alpha = 0.35f)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = formatAudioDuration(message.mediaDurationMs),
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                        color = timeColor
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            BubbleTimeAndStatusRow(
                                createdAtMs = message.createdAtMs,
                                edited = message.editedAtMs > 0L,
                                isOutgoing = isOutgoing,
                                status = message.status,
                                timeColor = timeColor,
                                peerInitials = conversation.initials,
                                peerAvatarBase64 = conversation.peerAvatarBase64,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    } else {
                        Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                            if (message.isForwarded) {
                                BubbleForwardedLabel(tint = timeColor)
                                Spacer(modifier = Modifier.height(3.dp))
                            }
                            if (message.replySnippet.isNotBlank()) {
                                QuoteBlockInBubble(
                                    senderName = message.replySenderName.ifBlank { conversation.peerDisplayName },
                                    snippet = message.replySnippet,
                                    accentColor = if (isOutgoing) Color.White.copy(alpha = 0.88f) else palette.incomingNameAccent,
                                    bgColor = if (isOutgoing) Color.White.copy(alpha = 0.16f) else palette.incomingNameAccent.copy(alpha = 0.13f),
                                    textColor = textColor,
                                    onClick = { onJumpToReply(message.replyToMessageId) }
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                            }
                            SlimCapsuleTextWithMeta(
                                text = message.text,
                                textColor = textColor,
                                meta = {
                                    BubbleTimeAndStatusRow(
                                        createdAtMs = message.createdAtMs,
                                        edited = message.editedAtMs > 0L,
                                        isOutgoing = isOutgoing,
                                        status = message.status,
                                        timeColor = timeColor,
                                        peerInitials = conversation.initials,
                                        peerAvatarBase64 = conversation.peerAvatarBase64
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (message.reactions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(3.dp))
                MessageReactionsRow(
                    reactions = message.reactions,
                    isDark = isDark,
                    accentColor = palette.selectionBorder,
                    onReactionClick = { key -> onReactionClick(message, key) }
                )
            }
        }
    }
}

@Composable
private fun BubbleForwardedLabel(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LucideForwardArrowIcon(tint = tint, size = 12.dp)
        Text(
            text = stringResource(R.string.chat_forwarded_label),
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = tint,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageReactionsRow(
    reactions: List<ReactionBadge>,
    isDark: Boolean,
    accentColor: Color,
    onReactionClick: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.testTag("message_reactions_row")
    ) {
        reactions.forEach { badge ->
            val selectedBg = if (isDark) Color(0xFF2B3F56) else Color(0xFFE3EFFD)
            val defaultBg = if (isDark) Color(0xFF1B2430).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.90f)
            val border = if (badge.reactedByMe) BorderStroke(1.dp, accentColor.copy(alpha = 0.75f)) else null
            Surface(
                onClick = { onReactionClick(badge.reactionKey) },
                shape = RoundedCornerShape(12.dp),
                color = if (badge.reactedByMe) selectedBg else defaultBg,
                border = border,
                modifier = Modifier.testTag("msg_reaction_${badge.reactionKey}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TelefamReactionArtwork(
                        reactionKey = badge.reactionKey,
                        size = 16.dp
                    )
                    if (badge.count > 1) {
                        Text(
                            text = badge.count.toString(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (isDark) Color(0xFFE2E8F0) else Color(0xFF1E293B)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ViewOnceVoiceCapsule(
    message: ChatMessageItem,
    conversation: ChatConversationSummary,
    palette: ChatThemePalette,
    bubbleShape: RoundedCornerShape,
    textColor: Color,
    timeColor: Color,
    onOpenViewOnce: () -> Unit,
    onLongPress: () -> Unit
) {
    val isOutgoing = message.isOutgoing
    val canReceiverOpen = !isOutgoing && !message.viewOnceConsumed
    val pillModifier = if (isOutgoing) {
        Modifier.background(
            brush = Brush.horizontalGradient(listOf(palette.outgoingStart, palette.outgoingEnd)),
            shape = if (canReceiverOpen) CircleShape else bubbleShape
        )
    } else {
        Modifier.background(
            color = palette.incomingBg,
            shape = if (canReceiverOpen) CircleShape else bubbleShape
        )
    }

    if (canReceiverOpen) {
        // Small circular button that only receiver can open and listen once
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = 2.dp,
            modifier = Modifier
                .clip(CircleShape)
                .then(pillModifier)
                .combinedClickable(
                    onClick = onOpenViewOnce,
                    onLongClick = onLongPress
                )
                .testTag("view_once_open_${message.messageId}")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(TelefamColors.CrimsonRed),
                    contentAlignment = Alignment.Center
                ) {
                    LucideViewOnceCircleIcon(tint = Color.White, active = true, size = 18.dp)
                }
                Column {
                    Text(
                        text = formatAudioDuration(message.mediaDurationMs),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = textColor
                    )
                    Text(
                        text = formatMessageTime(message.createdAtMs),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                        color = timeColor
                    )
                }
            }
        }
    } else {
        Box(
            modifier = Modifier
                .clip(bubbleShape)
                .then(pillModifier)
                .combinedClickable(onClick = {}, onLongClick = onLongPress)
                .padding(horizontal = 13.dp, vertical = 9.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                LucideViewOnceCircleIcon(
                    tint = textColor.copy(alpha = if (message.viewOnceConsumed) 0.55f else 0.95f),
                    active = !message.viewOnceConsumed,
                    size = 18.dp
                )
                Text(
                    text = if (message.viewOnceConsumed) {
                        stringResource(R.string.chat_voice_once_opened)
                    } else {
                        stringResource(R.string.chat_voice_once_sender_hint)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp
                    ),
                    color = textColor.copy(alpha = if (message.viewOnceConsumed) 0.72f else 1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = formatMessageTime(message.createdAtMs),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                    color = timeColor
                )
                if (isOutgoing) {
                    TelefamMessageStatusIcon(
                        status = message.status,
                        tint = timeColor,
                        peerInitials = conversation.initials,
                        peerAvatarBase64 = conversation.peerAvatarBase64,
                        size = 13.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun BubbleTimeAndStatusRow(
    createdAtMs: Long,
    edited: Boolean,
    isOutgoing: Boolean,
    status: com.telefam.company.app.data.repository.MessageDeliveryStatus,
    timeColor: Color,
    peerInitials: String,
    peerAvatarBase64: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (edited) {
            Text(
                text = stringResource(R.string.chat_edited_label),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                color = timeColor,
                maxLines = 1
            )
        }
        Text(
            text = formatMessageTime(createdAtMs),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = timeColor,
            maxLines = 1
        )
        if (isOutgoing) {
            TelefamMessageStatusIcon(
                status = status,
                tint = timeColor,
                peerInitials = peerInitials,
                peerAvatarBase64 = peerAvatarBase64,
                size = 13.5.dp
            )
        }
    }
}

@Composable
private fun SlimCapsuleTextWithMeta(
    text: String,
    textColor: Color,
    meta: @Composable () -> Unit
) {
    var textLayout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current
    val gapPx = with(density) { 8.dp.roundToPx() }
    val verticalGapPx = with(density) { 2.dp.roundToPx() }

    Layout(
        content = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    lineHeight = 20.sp
                ),
                color = textColor,
                onTextLayout = { textLayout = it }
            )
            meta()
        }
    ) { measurables, constraints ->
        val metaPlaceable = measurables[1].measure(Constraints(maxWidth = constraints.maxWidth))
        val textPlaceable = measurables[0].measure(
            constraints.copy(minWidth = 0)
        )
        val layoutRes = textLayout
        val lineCount = layoutRes?.lineCount ?: 1
        val lastLineRight = if (layoutRes != null && lineCount > 0) {
            layoutRes.getLineRight(lineCount - 1).roundToInt()
        } else {
            textPlaceable.width
        }

        val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val fitsOnLastLine = lastLineRight + gapPx + metaPlaceable.width <= maxW

        val width: Int
        val height: Int
        val metaX: Int
        val metaY: Int

        if (lineCount == 1 && fitsOnLastLine) {
            width = maxOf(textPlaceable.width, lastLineRight + gapPx + metaPlaceable.width)
            height = maxOf(textPlaceable.height, metaPlaceable.height)
            metaX = width - metaPlaceable.width
            metaY = height - metaPlaceable.height
        } else if (fitsOnLastLine && layoutRes != null && lineCount > 1) {
            width = maxOf(textPlaceable.width, lastLineRight + gapPx + metaPlaceable.width)
            height = textPlaceable.height
            metaX = width - metaPlaceable.width
            metaY = (height - metaPlaceable.height).coerceAtLeast(0)
        } else {
            width = maxOf(textPlaceable.width, metaPlaceable.width)
            height = textPlaceable.height + verticalGapPx + metaPlaceable.height
            metaX = width - metaPlaceable.width
            metaY = textPlaceable.height + verticalGapPx
        }

        layout(width.coerceIn(constraints.minWidth, maxW), height) {
            textPlaceable.placeRelative(0, 0)
            metaPlaceable.placeRelative(metaX, metaY)
        }
    }
}

@Composable
private fun QuoteBlockInBubble(
    senderName: String,
    snippet: String,
    accentColor: Color,
    bgColor: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(28.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = senderName,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = snippet,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = textColor.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

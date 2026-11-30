package com.telefam.company.app.ui.chat

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.ImageLoader
import com.telefam.company.app.R
import com.telefam.company.app.data.repository.ChatMessageItem
import com.telefam.company.app.data.repository.ChatMsgType
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors

@Composable
fun TelefamDisappearingDialog(
    currentTtlSec: Long,
    onApply: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val presets = listOf(
        0L to R.string.chat_disappearing_off,
        86_400L to R.string.chat_disappearing_1d,
        604_800L to R.string.chat_disappearing_1w,
        2_592_000L to R.string.chat_disappearing_1m
    )
    val isPreset = presets.any { it.first == currentTtlSec }
    var selectedTtl by remember(currentTtlSec) { mutableLongStateOf(if (isPreset) currentTtlSec else -1L) }
    var customHoursText by remember(currentTtlSec) {
        mutableStateOf(
            if (!isPreset && currentTtlSec > 0L) (currentTtlSec / 3600L).coerceIn(1L, 8760L).toString() else "12"
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = tc.cardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("disappearing_dialog")
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = null,
                        tint = TelefamColors.CrimsonRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.chat_disappearing_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = tc.textPrimary
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                presets.forEach { (ttl, labelRes) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.RadioButton) { selectedTtl = ttl }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedTtl == ttl,
                            onClick = { selectedTtl = ttl },
                            colors = RadioButtonDefaults.colors(selectedColor = TelefamColors.CrimsonRed)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = tc.textPrimary
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.RadioButton) { selectedTtl = -1L }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedTtl == -1L,
                        onClick = { selectedTtl = -1L },
                        colors = RadioButtonDefaults.colors(selectedColor = TelefamColors.CrimsonRed)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.chat_disappearing_custom),
                        style = MaterialTheme.typography.bodyLarge,
                        color = tc.textPrimary
                    )
                }

                if (selectedTtl == -1L) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.chat_disappearing_custom_hours_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.textSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                            .background(tc.inputSurface, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = customHoursText,
                            onValueChange = { raw ->
                                customHoursText = raw.filter { it.isDigit() }.take(4)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = tc.textPrimary),
                            cursorBrush = SolidColor(TelefamColors.CrimsonRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("disappearing_custom_hours_input")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.chat_cancel), color = tc.textSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val finalTtl = if (selectedTtl == -1L) {
                                val hrs = customHoursText.toLongOrNull()?.coerceIn(1L, 8760L) ?: 24L
                                hrs * 3600L
                            } else {
                                selectedTtl
                            }
                            onApply(finalTtl)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelefamColors.CrimsonRed,
                            contentColor = TelefamColors.PureWhite
                        ),
                        modifier = Modifier.testTag("disappearing_apply_button")
                    ) {
                        Text(stringResource(R.string.chat_disappearing_save))
                    }
                }
            }
        }
    }
}

@Composable
fun TelefamMuteDialog(
    onSelectMuteUntil: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val now = remember { System.currentTimeMillis() }
    val options = listOf(
        (now + 3_600_000L) to R.string.chat_mute_1h,
        (now + 28_800_000L) to R.string.chat_mute_8h,
        (now + 604_800_000L) to R.string.chat_mute_1w,
        Long.MAX_VALUE to R.string.chat_mute_always
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = tc.cardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .testTag("mute_dialog")
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsOff,
                        contentDescription = null,
                        tint = TelefamColors.CrimsonRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.chat_mute_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = tc.textPrimary
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                options.forEach { (untilMs, labelRes) ->
                    Surface(
                        onClick = { onSelectMuteUntil(untilMs) },
                        shape = RoundedCornerShape(12.dp),
                        color = tc.inputSurface,
                        border = BorderStroke(1.dp, tc.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = tc.textPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.chat_cancel), color = tc.textSecondary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelefamSharedMediaSheet(
    kind: String,
    items: List<ChatMessageItem>,
    imageLoader: ImageLoader,
    onPlayVoice: (ChatMessageItem) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val context = LocalContext.current
    val titleRes = when (kind.lowercase()) {
        "media" -> R.string.chat_menu_media
        "links" -> R.string.chat_menu_links
        else -> R.string.chat_menu_docs
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tc.cardSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .padding(horizontal = 16.dp)
                .testTag("shared_media_sheet")
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleLarge,
                color = tc.textPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = tc.divider)
            Spacer(modifier = Modifier.height(10.dp))

            if (items.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.chat_shared_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tc.textSecondary
                    )
                }
            } else if (kind.equals("media", ignoreCase = true)) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 18.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    items(items, key = { it.messageId }) { msg ->
                        Box(
                            modifier = Modifier
                                .height(92.dp)
                                .background(Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            KlipdropAnimatedMediaView(
                                source = msg.localFilePath.ifBlank { msg.mediaUrl },
                                fallbackPreviewUrl = msg.mediaPreviewUrl,
                                ext = msg.mediaExt,
                                isClipVideo = msg.msgType == ChatMsgType.CLIP,
                                contentDescription = msg.msgType.wire,
                                imageLoader = imageLoader,
                                modifier = Modifier.fillMaxWidth().height(92.dp)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 18.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    items(items, key = { it.messageId }) { msg ->
                        if (msg.msgType == ChatMsgType.VOICE) {
                            Surface(
                                onClick = { onPlayVoice(msg) },
                                shape = RoundedCornerShape(14.dp),
                                color = tc.inputSurface,
                                border = BorderStroke(1.dp, tc.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.GraphicEq,
                                        contentDescription = null,
                                        tint = TelefamColors.CrimsonRed
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "${stringResource(R.string.chat_decrypted_voice)} (${formatAudioDuration(msg.mediaDurationMs)})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tc.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatChatListTimestamp(msg.createdAtMs),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tc.textSecondary
                                    )
                                }
                            }
                        } else {
                            Surface(
                                onClick = {
                                    val link = extractFirstHttpsUrl(msg.text)
                                    if (link != null) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = tc.inputSurface,
                                border = BorderStroke(1.dp, tc.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Link,
                                        contentDescription = null,
                                        tint = TelefamColors.CrimsonRed
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tc.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TelefamViewOnceAudioDialog(
    durationMs: Int,
    progress: Float,
    onCloseAndShred: () -> Unit
) {
    val tc = LocalTelefamColors.current
    Dialog(
        onDismissRequest = onCloseAndShred,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = tc.cardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .testTag("view_once_player_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LucideViewOnceCircleIcon(
                            tint = TelefamColors.CrimsonRed,
                            active = true,
                            size = 24.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.chat_voice_once_player_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = tc.textPrimary
                        )
                    }
                    IconButton(
                        onClick = onCloseAndShred,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(tc.inputSurface)
                            .testTag("view_once_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close_viewer),
                            tint = tc.textPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                VoiceWaveformBars(
                    amplitudes = emptyList(),
                    progress = progress,
                    activeColor = TelefamColors.CrimsonRed,
                    inactiveColor = tc.border,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = TelefamColors.CrimsonRed,
                    trackColor = tc.border,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = formatAudioDuration(durationMs),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tc.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.chat_voice_once_player_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun extractFirstHttpsUrl(text: String): String? {
    val token = text.split(Regex("\\s+")).firstOrNull {
        it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
    } ?: return null
    return token.trimEnd('.', ',', ')', ']', ';')
}

data class ForwardTargetCandidate(
    val userId: String,
    val displayName: String,
    val username: String,
    val avatarBase64: String = ""
) {
    val initials: String
        get() {
            val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
                parts.isNotEmpty() -> parts[0].take(2).uppercase()
                else -> username.take(2).uppercase().ifEmpty { "TF" }
            }
        }
}

@Composable
fun TelefamDeleteMessageDialog(
    canDeleteForEveryone: Boolean,
    onDeleteForMe: () -> Unit,
    onDeleteForEveryone: () -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTelefamColors.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = tc.cardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .testTag("delete_message_dialog")
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.chat_delete_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tc.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.chat_delete_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.textSecondary
                )
                Spacer(modifier = Modifier.height(16.dp))

                if (canDeleteForEveryone) {
                    Button(
                        onClick = onDeleteForEveryone,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelefamColors.CrimsonRed,
                            contentColor = TelefamColors.PureWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_for_everyone_button")
                    ) {
                        Text(
                            text = stringResource(R.string.chat_delete_for_everyone),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Surface(
                    onClick = onDeleteForMe,
                    shape = RoundedCornerShape(12.dp),
                    color = tc.inputSurface,
                    border = BorderStroke(1.dp, tc.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_for_me_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.chat_delete_for_me),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TelefamColors.CrimsonRed
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("delete_cancel_button")
                    ) {
                        Text(stringResource(R.string.chat_cancel), color = tc.textSecondary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelefamForwardSheet(
    targets: List<ForwardTargetCandidate>,
    searchQuery: String,
    onSearchChanged: (String) -> Unit,
    onSelectTarget: (ForwardTargetCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTelefamColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tc.cardSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .padding(horizontal = 16.dp)
                .testTag("forward_sheet")
        ) {
            Text(
                text = stringResource(R.string.chat_forward_to_title),
                style = MaterialTheme.typography.titleLarge,
                color = tc.textPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .border(1.dp, tc.border, RoundedCornerShape(12.dp))
                    .background(tc.inputSurface, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.chat_forward_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tc.textSecondary
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchChanged,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = tc.textPrimary),
                    cursorBrush = SolidColor(TelefamColors.CrimsonRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forward_search_input")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = tc.divider)
            Spacer(modifier = Modifier.height(8.dp))

            if (targets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.chat_forward_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tc.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(targets, key = { it.userId }) { target ->
                        Surface(
                            onClick = { onSelectTarget(target) },
                            shape = RoundedCornerShape(14.dp),
                            color = tc.inputSurface,
                            border = BorderStroke(1.dp, tc.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("forward_target_${target.userId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ChatPeerAvatar(
                                    displayName = target.displayName,
                                    initials = target.initials,
                                    avatarBase64 = target.avatarBase64,
                                    isOnline = false,
                                    showOnlineDot = false,
                                    size = 40.dp,
                                    avatarBg = if (tc.isDark) TelefamColors.ContactAvatarBgDark else TelefamColors.ContactAvatarBgLight,
                                    avatarTextColor = if (tc.isDark) TelefamColors.ContactAvatarTextDark else TelefamColors.ContactAvatarTextLight,
                                    ringColor = tc.inputSurface
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = target.displayName.ifBlank { "@${target.username}" },
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = tc.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (target.username.isNotBlank()) {
                                        Text(
                                            text = "@${target.username}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tc.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                LucideForwardArrowIcon(
                                    tint = TelefamColors.CrimsonRed,
                                    size = 20.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


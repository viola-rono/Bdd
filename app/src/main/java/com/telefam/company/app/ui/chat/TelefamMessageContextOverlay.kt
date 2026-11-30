package com.telefam.company.app.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefam.company.app.R
import com.telefam.company.app.data.repository.ChatMessageItem

@Composable
fun TelefamMessageContextOverlay(
    message: ChatMessageItem,
    isDark: Boolean,
    isPinned: Boolean,
    canCopy: Boolean,
    canForward: Boolean,
    canEdit: Boolean,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onPinToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var expandedReactions by remember(message.messageId) { mutableStateOf(false) }

    val surfaceBg = if (isDark) Color(0xFF232E3C) else Color(0xFFFFFFFF)
    val chevronBg = if (isDark) Color(0xFF3D4A59) else Color(0xFFE8EDF2)
    val contentTint = if (isDark) Color(0xFFF3F6FA) else Color(0xFF15202B)
    val selectedReactionBg = if (isDark) Color(0xFF3A4D63) else Color(0xFFE0ECFA)
    val borderStroke = if (isDark) null else BorderStroke(0.5.dp, Color(0xFFE2E8F0))

    val activeReactions = remember(message.reactions) {
        message.reactions.filter { it.reactedByMe }.map { it.reactionKey }.toSet()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (isDark) 0.56f else 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .testTag("chat_context_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .widthIn(max = 376.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Floating Reaction Pill + Thought-Bubble Tail Dots
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = surfaceBg,
                    border = borderStroke,
                    shadowElevation = 14.dp,
                    modifier = Modifier.testTag("chat_reaction_pill")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            PRIMARY_REACTION_KEYS.forEach { key ->
                                val selected = activeReactions.contains(key)
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) selectedReactionBg else Color.Transparent)
                                        .clickable(role = Role.Button) { onReact(key) }
                                        .testTag("reaction_btn_$key"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TelefamReactionArtwork(reactionKey = key, size = 28.dp)
                                }
                            }
                            Spacer(modifier = Modifier.width(2.dp))
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(chevronBg)
                                    .clickable(role = Role.Button) {
                                        expandedReactions = !expandedReactions
                                    }
                                    .testTag("reaction_expand_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (expandedReactions) {
                                        Icons.Filled.KeyboardArrowUp
                                    } else {
                                        Icons.Filled.KeyboardArrowDown
                                    },
                                    contentDescription = stringResource(R.string.cd_chat_more_reactions),
                                    tint = contentTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = expandedReactions,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                EXTENDED_REACTION_KEYS.forEach { key ->
                                    val selected = activeReactions.contains(key)
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) selectedReactionBg else Color.Transparent)
                                            .clickable(role = Role.Button) { onReact(key) }
                                            .testTag("reaction_btn_$key"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        TelefamReactionArtwork(reactionKey = key, size = 26.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Thought-bubble tail dots matching reference
                Box(
                    modifier = Modifier
                        .padding(end = 30.dp, top = 2.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(surfaceBg)
                )
                Box(
                    modifier = Modifier
                        .padding(end = 36.dp, top = 3.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(surfaceBg)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Vertical Context Menu Card matching reference
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = surfaceBg,
                border = borderStroke,
                shadowElevation = 14.dp,
                modifier = Modifier
                    .width(228.dp)
                    .testTag("chat_context_menu_card")
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    ContextMenuActionRow(
                        label = stringResource(R.string.chat_reply),
                        tint = contentTint,
                        tag = "context_action_reply",
                        onClick = onReply,
                        icon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Reply,
                                contentDescription = null,
                                tint = contentTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    )

                    if (canCopy) {
                        ContextMenuActionRow(
                            label = stringResource(R.string.chat_copy),
                            tint = contentTint,
                            tag = "context_action_copy",
                            onClick = onCopy,
                            icon = {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    tint = contentTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        )
                    }

                    if (canForward) {
                        ContextMenuActionRow(
                            label = stringResource(R.string.chat_forward),
                            tint = contentTint,
                            tag = "context_action_forward",
                            onClick = onForward,
                            icon = {
                                LucideForwardArrowIcon(tint = contentTint, size = 20.dp)
                            }
                        )
                    }

                    ContextMenuActionRow(
                        label = if (isPinned) stringResource(R.string.chat_unpin) else stringResource(R.string.chat_pin),
                        tint = contentTint,
                        tag = "context_action_pin",
                        onClick = onPinToggle,
                        icon = {
                            LucidePushPinIcon(tint = contentTint, size = 20.dp)
                        }
                    )

                    if (canEdit) {
                        ContextMenuActionRow(
                            label = stringResource(R.string.chat_edit),
                            tint = contentTint,
                            tag = "context_action_edit",
                            onClick = onEdit,
                            icon = {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = contentTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        )
                    }

                    ContextMenuActionRow(
                        label = stringResource(R.string.chat_delete),
                        tint = contentTint,
                        tag = "context_action_delete",
                        onClick = onDelete,
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = contentTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextMenuActionRow(
    label: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(modifier = Modifier.width(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = tint
        )
    }
}

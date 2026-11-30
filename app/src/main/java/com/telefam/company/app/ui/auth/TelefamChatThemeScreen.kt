package com.telefam.company.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.telefam.company.app.R
import com.telefam.company.app.data.repository.AppThemeMode
import com.telefam.company.app.data.repository.TelefamChatThemeId
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors

@Composable
fun TelefamChatThemeScreen(
    authState: TelefamAuthUiState,
    preferencesViewModel: TelefamPreferencesViewModel,
    onToggleAppColorMode: (Boolean) -> AppThemeMode,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    val prefState by preferencesViewModel.uiState.collectAsStateWithLifecycle()
    val selectedThemeId = prefState.chatTheme.themeId
    val selectedPalette = TelefamChatThemeCatalog.paletteFor(selectedThemeId, tc.isDark)
    val userAccountName = preferencesViewModel.resolveCurrentUserDisplayName(authState)

    BackHandler { onBack() }

    val screenBg = if (tc.isDark) Color(0xFF141B23) else Color(0xFFF3F6FA)
    val headerTextColor = if (tc.isDark) Color(0xFF53A8F5) else TelefamColors.CrimsonRed

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
    ) {
        val isCompactWatch = maxWidth < 300.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Top bar matching Image 2 ("Select theme") with back & adaptive light/dark switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompactWatch) 6.dp else 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("chat_theme_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = headerTextColor,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Text(
                    text = stringResource(R.string.chat_theme_select_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = if (isCompactWatch) 16.sp else 18.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = headerTextColor,
                    modifier = Modifier.weight(1f)
                )

                // Dark / White theme switcher pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (tc.isDark) Color(0xFF212B36) else Color(0xFFE3EAF2))
                        .clickable(role = Role.Switch) {
                            val nextMode = onToggleAppColorMode(tc.isDark)
                            preferencesViewModel.syncColorModeWithChatTheme(nextMode)
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("chat_theme_mode_toggle"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (tc.isDark) Icons.Outlined.NightsStay else Icons.Outlined.LightMode,
                        contentDescription = stringResource(R.string.cd_theme_switch),
                        tint = headerTextColor,
                        modifier = Modifier.size(16.dp)
                    )
                    if (!isCompactWatch) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (tc.isDark) stringResource(R.string.home_theme_dark) else stringResource(R.string.home_theme_light),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tc.textPrimary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isCompactWatch) 8.dp else 14.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                ) {
                    AnimatedVisibility(
                        visible = prefState.themeNotice != null || prefState.themeQueuedOffline,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tc.errorSurface,
                            border = BorderStroke(1.dp, tc.errorText.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudOff,
                                    contentDescription = null,
                                    tint = tc.errorText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = prefState.themeNotice ?: stringResource(R.string.chat_theme_sync_queued),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tc.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = preferencesViewModel::retryThemeSync,
                                    modifier = Modifier.testTag("chat_theme_retry_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.other_profile_retry),
                                        color = TelefamColors.CrimsonRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // 3x3 Grid of 9 Custom Canvas Theme Cards matching Image 2
                    val rows = TelefamChatThemeId.entries.chunked(3)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rows.forEach { rowItems ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                rowItems.forEach { themeId ->
                                    ChatThemeGridCard(
                                        themeId = themeId,
                                        isDark = tc.isDark,
                                        selected = themeId == selectedThemeId,
                                        onClick = {
                                            preferencesViewModel.selectChatTheme(themeId, authState.themeMode)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Live Interactive Chat Preview Canvas matching Image 2 bottom pane
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, tc.border.copy(alpha = 0.6f)),
                        shadowElevation = if (tc.isDark) 0.dp else 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_theme_preview_card")
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            TelefamChatThemeBackgroundCanvas(
                                themeId = selectedThemeId,
                                isDark = tc.isDark,
                                compactTileScale = 0.92f,
                                modifier = Modifier.matchParentSize()
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Incoming Message Bubble (Account Name instead of Executive officer)
                                IncomingPreviewBubble(
                                    senderName = userAccountName,
                                    palette = selectedPalette
                                )

                                // Outgoing Message Bubble ("It's morning in Tokyo" + 12:29 PM + double check)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutgoingPreviewBubble(palette = selectedPalette)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ChatThemeGridCard(
    themeId: TelefamChatThemeId,
    isDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = TelefamChatThemeCatalog.paletteFor(themeId, isDark)
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.0f else 0.985f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "theme_card_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) palette.selectionBorder else palette.doodleStroke.copy(alpha = 0.45f),
        label = "theme_card_border"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .aspectRatio(0.72f)
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .testTag("chat_theme_card_${themeId.wire}")
    ) {
        TelefamChatThemeBackgroundCanvas(
            themeId = themeId,
            isDark = isDark,
            compactTileScale = 0.56f,
            modifier = Modifier.fillMaxSize()
        )

        // Mini chat bubbles inside card matching Image 2
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 9.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Outgoing right mini bubble with bottom-right tail
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    MiniChatBubbleWithTail(
                        brush = Brush.horizontalGradient(listOf(palette.outgoingStart, palette.outgoingEnd)),
                        tailRight = true
                    )
                }

                // Incoming left mini bubble with bottom-left tail
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    MiniChatBubbleWithTail(
                        brush = Brush.horizontalGradient(listOf(palette.incomingBg, palette.incomingBg)),
                        tailRight = false
                    )
                }
            }

            // Bottom center 3D Canvas Emblem (NO Unicode emoji)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                TelefamThemeEmblem3D(themeId = themeId, size = 30.dp)
            }
        }
    }
}

@Composable
private fun MiniChatBubbleWithTail(
    brush: Brush,
    tailRight: Boolean
) {
    Canvas(modifier = Modifier.size(width = 62.dp, height = 28.dp)) {
        val w = size.width
        val h = size.height
        val r = h * 0.44f
        val bodyLeft = if (tailRight) 0f else 4f
        val bodyRight = if (tailRight) w - 4f else w
        val path = Path().apply {
            moveTo(bodyLeft + r, 0f)
            lineTo(bodyRight - r, 0f)
            cubicTo(bodyRight, 0f, bodyRight, 0f, bodyRight, r)
            lineTo(bodyRight, h - r)
            if (tailRight) {
                cubicTo(bodyRight, h, bodyRight + 3f, h, w, h)
                lineTo(bodyRight - r, h)
            } else {
                cubicTo(bodyRight, h, bodyRight, h, bodyRight - r, h)
                lineTo(bodyLeft + r, h)
                lineTo(0f, h)
                cubicTo(bodyLeft - 2f, h, bodyLeft, h - r * 0.4f, bodyLeft, h - r)
            }
            lineTo(bodyLeft, r)
            cubicTo(bodyLeft, 0f, bodyLeft, 0f, bodyLeft + r, 0f)
            close()
        }
        drawPath(path = path, brush = brush)
    }
}

@Composable
private fun IncomingPreviewBubble(
    senderName: String,
    palette: ChatThemePalette
) {
    Surface(
        shape = RoundedCornerShape(
            topStart = 16.dp,
            topEnd = 16.dp,
            bottomEnd = 16.dp,
            bottomStart = 4.dp
        ),
        color = palette.incomingBg,
        shadowElevation = 1.dp,
        modifier = Modifier.widthIn(max = 310.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.incomingNameAccent.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(32.dp)
                            .background(palette.incomingNameAccent, RoundedCornerShape(2.dp))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = senderName,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            ),
                            color = palette.incomingNameAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("chat_theme_preview_sender")
                        )
                        Text(
                            text = stringResource(R.string.chat_theme_preview_greeting),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = palette.incomingText
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.chat_theme_preview_question),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                    color = palette.incomingText,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = stringResource(R.string.chat_theme_preview_time_in),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = palette.incomingTimeText
                )
            }
        }
    }
}

@Composable
private fun OutgoingPreviewBubble(palette: ChatThemePalette) {
    Box(
        modifier = Modifier
            .clip(
                RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 4.dp
                )
            )
            .background(Brush.horizontalGradient(listOf(palette.outgoingStart, palette.outgoingEnd)))
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.chat_theme_preview_reply),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                color = palette.outgoingText
            )
            Text(
                text = stringResource(R.string.chat_theme_preview_time_out),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = palette.outgoingTimeText
            )
            LucideDoubleCheckIcon(
                tint = palette.outgoingTimeText,
                size = 15.dp
            )
        }
    }
}

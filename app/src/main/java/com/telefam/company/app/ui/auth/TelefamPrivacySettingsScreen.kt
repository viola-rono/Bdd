package com.telefam.company.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.telefam.company.app.R
import com.telefam.company.app.data.repository.PrivacyOptionScope
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelefamPrivacySettingsScreen(
    preferencesViewModel: TelefamPreferencesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    val state by preferencesViewModel.uiState.collectAsStateWithLifecycle()
    val privacy = state.privacySettings

    BackHandler { onBack() }

    val pageBackground = if (tc.isDark) tc.sheetBackground else Color(0xFFF6F7F9)
    val bannerTint = if (tc.isDark) Color(0xFF251518) else Color(0xFFF9ECEC)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackground)
    ) {
        val isCompactWatch = maxWidth < 300.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Layered Crimson Wave Top Header matching Image 1
            Box(modifier = Modifier.fillMaxWidth()) {
                PrivacyWaveHeaderCanvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .matchParentSize()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(
                            horizontal = if (isCompactWatch) 10.dp else 16.dp,
                            vertical = if (isCompactWatch) 10.dp else 14.dp
                        )
                        .padding(bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF6B0000).copy(alpha = 0.65f))
                            .testTag("privacy_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = TelefamColors.PureWhite,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Text(
                        text = stringResource(R.string.privacy_settings_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = if (isCompactWatch) 16.sp else 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = TelefamColors.PureWhite
                    )

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF6B0000).copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        LucideHeaderLockIcon(tint = TelefamColors.PureWhite, size = 18.dp)
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = state.isRefreshingPrivacy,
                onRefresh = preferencesViewModel::refreshPrivacySettings,
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = if (isCompactWatch) 8.dp else 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Top Shield Control Banner
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = bannerTint,
                            border = BorderStroke(
                                1.dp,
                                if (tc.isDark) Color(0xFF3E2024) else Color(0xFFF2DCDC)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LucideShieldLock3DIcon(size = if (isCompactWatch) 34.dp else 44.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.privacy_banner_title),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        ),
                                        color = tc.textPrimary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.privacy_banner_subtitle),
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                                        color = tc.textSecondary
                                    )
                                }
                            }
                        }

                        // Offline/Sync Error Banner with Retry
                        AnimatedVisibility(
                            visible = state.privacyNotice != null || state.privacyQueuedOffline,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = tc.errorSurface,
                                border = BorderStroke(1.dp, tc.errorText.copy(alpha = 0.28f)),
                                modifier = Modifier.fillMaxWidth()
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
                                        text = state.privacyNotice ?: stringResource(R.string.privacy_sync_queued),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tc.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = preferencesViewModel::retryPrivacySync,
                                        modifier = Modifier.testTag("privacy_retry_button")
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

                        // Crimson Section Pill Header ("Privacy Options")
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = TelefamColors.CrimsonRed,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.privacy_options_section),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                ),
                                color = TelefamColors.PureWhite,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }

                        // 1. Who Can Screenshot
                        PrivacyDropdownRow(
                            title = stringResource(R.string.privacy_screenshot_title),
                            subtitle = stringResource(R.string.privacy_screenshot_subtitle),
                            selectedScope = privacy.whoCanScreenshot,
                            onSelectScope = preferencesViewModel::updateScreenshotScope,
                            testTag = "privacy_row_screenshot",
                            icon = { LucideCamera3DIcon(size = 24.dp) }
                        )

                        // 2. Online Indicators
                        PrivacyDropdownRow(
                            title = stringResource(R.string.privacy_online_title),
                            subtitle = stringResource(R.string.privacy_online_subtitle),
                            selectedScope = privacy.onlineIndicators,
                            onSelectScope = preferencesViewModel::updateOnlineIndicators,
                            testTag = "privacy_row_online",
                            icon = { LucideOnlineOrb3DIcon(size = 24.dp) }
                        )

                        // 3. Typing Indicators
                        PrivacyDropdownRow(
                            title = stringResource(R.string.privacy_typing_title),
                            subtitle = stringResource(R.string.privacy_typing_subtitle),
                            selectedScope = privacy.typingIndicators,
                            onSelectScope = preferencesViewModel::updateTypingIndicators,
                            testTag = "privacy_row_typing",
                            icon = { LucideTypingBubble3DIcon(size = 24.dp) }
                        )

                        // 4. Read Receipt
                        PrivacyToggleRow(
                            title = stringResource(R.string.privacy_read_receipt_title),
                            subtitle = stringResource(R.string.privacy_read_receipt_subtitle),
                            checked = privacy.readReceipt,
                            onCheckedChange = preferencesViewModel::updateReadReceipt,
                            testTag = "privacy_switch_read_receipt",
                            icon = { LucideDoubleCheckIcon(tint = Color(0xFF007BFF), size = 24.dp) }
                        )

                        // 5. Forward Message
                        PrivacyDropdownRow(
                            title = stringResource(R.string.privacy_forward_title),
                            subtitle = stringResource(R.string.privacy_forward_subtitle),
                            selectedScope = privacy.forwardMessage,
                            onSelectScope = preferencesViewModel::updateForwardMessage,
                            testTag = "privacy_row_forward",
                            icon = { LucideForwardArrow3DIcon(size = 24.dp) }
                        )

                        // 6. Copy
                        PrivacyDropdownRow(
                            title = stringResource(R.string.privacy_copy_title),
                            subtitle = stringResource(R.string.privacy_copy_subtitle),
                            selectedScope = privacy.copyMessage,
                            onSelectScope = preferencesViewModel::updateCopyMessage,
                            testTag = "privacy_row_copy",
                            icon = { LucideCopyDocsIcon(size = 24.dp) }
                        )

                        // 7. Save Media
                        PrivacyDropdownRow(
                            title = stringResource(R.string.privacy_save_media_title),
                            subtitle = stringResource(R.string.privacy_save_media_subtitle),
                            selectedScope = privacy.saveMedia,
                            onSelectScope = preferencesViewModel::updateSaveMedia,
                            testTag = "privacy_row_save_media",
                            icon = { LucideSaveDownloadIcon(size = 24.dp) }
                        )

                        // 8. Message Request
                        PrivacyToggleRow(
                            title = stringResource(R.string.privacy_message_request_title),
                            subtitle = stringResource(R.string.privacy_message_request_subtitle),
                            checked = privacy.messageRequest,
                            onCheckedChange = preferencesViewModel::updateMessageRequest,
                            testTag = "privacy_switch_message_request",
                            icon = { LucideEnvelope3DIcon(size = 24.dp) }
                        )

                        // 9. Call
                        PrivacyDropdownRow(
                            title = stringResource(R.string.privacy_call_title),
                            subtitle = stringResource(R.string.privacy_call_subtitle),
                            selectedScope = privacy.allowCalls,
                            onSelectScope = preferencesViewModel::updateAllowCalls,
                            testTag = "privacy_row_call",
                            icon = { LucidePhoneCall3DIcon(size = 24.dp) }
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyWaveHeaderCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Deep crimson base wave
        val mainWave = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.86f)
            cubicTo(w * 0.72f, h * 1.05f, w * 0.36f, h * 0.72f, 0f, h * 0.90f)
            close()
        }
        drawPath(
            path = mainWave,
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFC20000), Color(0xFFE30B0B), Color(0xFFC80005))
            )
        )

        // Subtle organic bright crimson highlight ribbon inside header
        val ribbon = Path().apply {
            moveTo(0f, h * 0.42f)
            cubicTo(w * 0.32f, h * 0.14f, w * 0.66f, h * 0.84f, w, h * 0.56f)
            lineTo(w, h * 0.86f)
            cubicTo(w * 0.72f, h * 1.05f, w * 0.36f, h * 0.72f, 0f, h * 0.90f)
            close()
        }
        drawPath(path = ribbon, color = Color(0xFFFF2424).copy(alpha = 0.22f))
    }
}

@Composable
private fun PrivacyDropdownRow(
    title: String,
    subtitle: String,
    selectedScope: PrivacyOptionScope,
    onSelectScope: (PrivacyOptionScope) -> Unit,
    testTag: String,
    icon: @Composable () -> Unit
) {
    val tc = LocalTelefamColors.current
    var expanded by remember { mutableStateOf(false) }

    val pillBg = if (tc.isDark) Color(0xFF33181C) else Color(0xFFFDEBEB)
    val pillText = if (tc.isDark) Color(0xFFFF7A7A) else Color(0xFFD50000)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tc.cardSurface,
        border = BorderStroke(1.dp, tc.border.copy(alpha = if (tc.isDark) 0.9f else 0.7f)),
        shadowElevation = if (tc.isDark) 0.dp else 1.5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(34.dp),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    ),
                    color = tc.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = tc.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(10.dp))

            Box {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = pillBg,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable(role = Role.DropdownList) { expanded = true }
                        .testTag(testTag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedScope.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            ),
                            color = pillText
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = pillText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.background(tc.cardSurface)
                ) {
                    PrivacyOptionScope.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option.label,
                                    color = tc.textPrimary,
                                    fontWeight = if (option == selectedScope) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            trailingIcon = if (option == selectedScope) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = TelefamColors.CrimsonRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                expanded = false
                                onSelectScope(option)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    icon: @Composable () -> Unit
) {
    val tc = LocalTelefamColors.current

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tc.cardSurface,
        border = BorderStroke(1.dp, tc.border.copy(alpha = if (tc.isDark) 0.9f else 0.7f)),
        shadowElevation = if (tc.isDark) 0.dp else 1.5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(34.dp),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    ),
                    color = tc.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = tc.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(10.dp))

            TelefamCrimsonSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                testTag = testTag
            )
        }
    }
}

@Composable
private fun TelefamCrimsonSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val tc = LocalTelefamColors.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            TelefamColors.CrimsonRed
        } else if (tc.isDark) {
            Color(0xFF3A3B42)
        } else {
            Color(0xFFD1D5DB)
        },
        label = "privacy_switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 3.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "privacy_switch_thumb"
    )

    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 48.dp)
            .clickable(
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(trackColor),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(TelefamColors.PureWhite)
            )
        }
    }
}

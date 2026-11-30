package com.telefam.company.app.ui.auth

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.telefam.company.app.R
import com.telefam.company.app.data.repository.OtherUserProfile
import com.telefam.company.app.data.repository.RelationshipState
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TelefamOtherProfileScreen(
    viewModel: TelefamOtherProfileViewModel,
    onMessageClick: (OtherUserProfile) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profile = state.profile ?: return

    BackHandler {
        viewModel.navigateBack()
    }

    // Auto-crossfade background photos every 5 seconds
    var activeBgIndex by remember(profile.userId) { mutableIntStateOf(0) }
    LaunchedEffect(profile.userId, state.backgroundBitmaps.size) {
        activeBgIndex = 0
        if (state.backgroundBitmaps.size <= 1) return@LaunchedEffect
        while (true) {
            delay(5000L)
            activeBgIndex = (activeBgIndex + 1) % state.backgroundBitmaps.size
        }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var bioExpanded by remember(profile.userId) { mutableStateOf(false) }
    var bioHasOverflow by remember(profile.userId) { mutableStateOf(false) }

    val comingSoonMsg = stringResource(R.string.coming_soon)
    val copiedUsernameMsg = stringResource(R.string.profile_copied_username)
    val copiedBioMsg = stringResource(R.string.profile_copied_bio)
    val copiedLinkMsg = stringResource(R.string.other_profile_link_copied)
    val nickSavedMsg = stringResource(R.string.other_profile_nickname_saved)
    val nickClearedMsg = stringResource(R.string.other_profile_nickname_cleared)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(tc.sheetBackground)
    ) {
        val isCompactWatch = maxWidth < 300.dp

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.navigationBars),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val bannerHeight = if (isCompactWatch) 144.dp else 210.dp
                        val avatarSize = if (isCompactWatch) 70.dp else 108.dp

                        // Hero Banner + Concave Bottom Cutout + Overlapping Avatar & Name
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(bannerHeight)
                            ) {
                                if (state.backgroundBitmaps.isNotEmpty()) {
                                    val safeIdx = activeBgIndex.coerceIn(0, state.backgroundBitmaps.lastIndex)
                                    AnimatedContent(
                                        targetState = safeIdx,
                                        transitionSpec = {
                                            fadeIn(animationSpec = tween(800)) togetherWith
                                                fadeOut(animationSpec = tween(800))
                                        },
                                        label = "other_profile_bg_crossfade",
                                        modifier = Modifier.fillMaxSize()
                                    ) { idx ->
                                        Image(
                                            bitmap = state.backgroundBitmaps[idx].asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        TelefamColors.CrimsonDeep,
                                                        TelefamColors.CrimsonRed.copy(alpha = 0.85f),
                                                        tc.sheetBackground.copy(alpha = 0.40f)
                                                    )
                                                )
                                            )
                                    )
                                }

                                // Top-Left Back Circular Button & Top-Right 3-Dots Circular Button
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.statusBars)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { viewModel.navigateBack() },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.45f))
                                            .testTag("other_profile_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = stringResource(R.string.cd_back),
                                            tint = TelefamColors.PureWhite,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }

                                    Box {
                                        IconButton(
                                            onClick = { menuExpanded = true },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.45f))
                                                .testTag("other_profile_more_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MoreVert,
                                                contentDescription = stringResource(R.string.cd_more_options),
                                                tint = TelefamColors.PureWhite
                                            )
                                        }

                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false },
                                            containerColor = tc.cardSurface
                                        ) {
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(Icons.Outlined.Link, contentDescription = null, tint = tc.textPrimary)
                                                },
                                                text = {
                                                    Text(stringResource(R.string.other_profile_copy_link), color = tc.textPrimary)
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    copyProfileText(context, "profile_link", "https://telefam.company/@${profile.username}")
                                                    viewModel.showNotice(copiedLinkMsg)
                                                },
                                                modifier = Modifier.testTag("other_profile_menu_copy_link")
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(Icons.Outlined.Edit, contentDescription = null, tint = tc.textPrimary)
                                                },
                                                text = {
                                                    Text(stringResource(R.string.other_profile_give_nickname), color = tc.textPrimary)
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.openNicknameDialog()
                                                },
                                                modifier = Modifier.testTag("other_profile_menu_nickname")
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(Icons.Outlined.Flag, contentDescription = null, tint = TelefamColors.CrimsonRed)
                                                },
                                                text = {
                                                    Text(stringResource(R.string.other_profile_report_user), color = tc.textPrimary)
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.openReportSheet()
                                                },
                                                modifier = Modifier.testTag("other_profile_menu_report")
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(Icons.Outlined.Block, contentDescription = null, tint = TelefamColors.CrimsonRed)
                                                },
                                                text = {
                                                    Text(
                                                        text = if (profile.isBlocked) {
                                                            stringResource(R.string.other_profile_unblock_user)
                                                        } else {
                                                            stringResource(R.string.other_profile_block_user)
                                                        },
                                                        color = TelefamColors.CrimsonRed
                                                    )
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.openBlockDialog()
                                                },
                                                modifier = Modifier.testTag("other_profile_menu_block")
                                            )
                                        }
                                    }
                                }

                                // Curved concave cutout along bottom of banner matching reference image
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .align(Alignment.BottomCenter)
                                ) {
                                    val w = size.width
                                    val h = size.height
                                    val path = Path().apply {
                                        moveTo(0f, h * 0.65f)
                                        quadraticTo(w * 0.45f, -h * 0.15f, w, h * 0.45f)
                                        lineTo(w, h)
                                        lineTo(0f, h)
                                        close()
                                    }
                                    drawPath(path = path, color = tc.sheetBackground)
                                }
                            }

                            // Overlapping Circular Avatar (Left) + Display Name & @username (Right)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = if (isCompactWatch) 10.dp else 18.dp,
                                        end = if (isCompactWatch) 10.dp else 16.dp,
                                        top = bannerHeight - (avatarSize * 0.56f)
                                    ),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(avatarSize)
                                        .shadow(8.dp, CircleShape)
                                        .clip(CircleShape)
                                        .background(tc.avatarCircleTint)
                                        .border(4.dp, tc.sheetBackground, CircleShape)
                                        .clickable(role = Role.Button) {
                                            viewModel.openAvatarLightbox()
                                        }
                                        .testTag("other_profile_avatar"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (state.avatarBitmap != null) {
                                        Image(
                                            bitmap = state.avatarBitmap!!.asImageBitmap(),
                                            contentDescription = stringResource(R.string.cd_user_avatar),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(
                                            text = profile.initials,
                                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                            color = TelefamColors.CrimsonRed
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(if (isCompactWatch) 10.dp else 14.dp))

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(bottom = 6.dp)
                                ) {
                                    Text(
                                        text = profile.visibleDisplayName,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontSize = if (isCompactWatch) 17.sp else 21.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = tc.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("other_profile_display_name")
                                    )
                                    if (profile.privateNickname.isNotBlank()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Outlined.Lock,
                                                contentDescription = null,
                                                tint = TelefamColors.CrimsonRed,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "${profile.fullName} \u2022 ${stringResource(R.string.other_profile_private_note)}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                                color = tc.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    val handle = "@${profile.username}"
                                    Text(
                                        text = handle,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = tc.textSecondary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(role = Role.Button) {
                                                copyProfileText(context, "username", handle)
                                                viewModel.showNotice(copiedUsernameMsg)
                                            }
                                            .padding(vertical = 2.dp)
                                            .testTag("other_profile_username_copy")
                                    )
                                }
                            }
                        }

                        // Centered Bio (clickable to copy + Read more toggle)
                        if (profile.bio.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = if (isCompactWatch) 12.dp else 20.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) {
                                        copyProfileText(context, "bio", profile.bio)
                                        viewModel.showNotice(copiedBioMsg)
                                    }
                                    .padding(vertical = 4.dp)
                                    .testTag("other_profile_bio_copy"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    OtherBioQuoteGlyph(
                                        tint = TelefamColors.CrimsonRed,
                                        modifier = Modifier
                                            .padding(top = 3.dp)
                                            .size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = profile.bio,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 14.sp,
                                            lineHeight = 20.sp
                                        ),
                                        color = tc.textPrimary,
                                        textAlign = TextAlign.Center,
                                        maxLines = if (bioExpanded) Int.MAX_VALUE else 2,
                                        overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { result ->
                                            if (!bioExpanded) {
                                                bioHasOverflow = result.hasVisualOverflow || profile.bio.length > 88
                                            }
                                        }
                                    )
                                }
                                if (bioHasOverflow || bioExpanded) {
                                    Text(
                                        text = if (bioExpanded) {
                                            stringResource(R.string.profile_show_less)
                                        } else {
                                            stringResource(R.string.profile_read_more)
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = TelefamColors.CrimsonRed,
                                        modifier = Modifier
                                            .clickable(role = Role.Button) { bioExpanded = !bioExpanded }
                                            .padding(top = 3.dp)
                                            .testTag("other_profile_bio_read_more")
                                    )
                                }
                            }
                        }

                        // Network / Offline Error Handling Strip
                        if (state.networkErrorMessage != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = tc.errorSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WifiOff,
                                        contentDescription = null,
                                        tint = tc.errorText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (state.isOfflineCached) {
                                            stringResource(R.string.other_profile_offline_cached)
                                        } else {
                                            stringResource(R.string.other_profile_network_error)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tc.errorText,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = viewModel::refresh,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("other_profile_retry_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = null,
                                            tint = TelefamColors.CrimsonRed,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.other_profile_retry),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = TelefamColors.CrimsonRed
                                        )
                                    }
                                }
                            }
                        }

                        if (profile.isBlocked) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = tc.errorSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Block,
                                        contentDescription = null,
                                        tint = tc.errorText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.other_profile_blocked_notice),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tc.errorText,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = viewModel::openBlockDialog) {
                                        Text(
                                            text = stringResource(R.string.other_profile_unblock_user),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = TelefamColors.CrimsonRed
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // 3-Column Stats Row: Followers | Following | Subscribers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (isCompactWatch) 10.dp else 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            OtherProfileStatColumn(
                                count = profile.followersCount,
                                label = stringResource(R.string.profile_followers_label),
                                onClick = { viewModel.openFollowList(FollowListKind.FOLLOWERS) },
                                testTag = "other_profile_followers_stat"
                            )
                            VerticalDivider(
                                modifier = Modifier.height(34.dp),
                                thickness = 1.dp,
                                color = tc.divider
                            )
                            OtherProfileStatColumn(
                                count = profile.followingCount,
                                label = stringResource(R.string.profile_following_label),
                                onClick = { viewModel.openFollowList(FollowListKind.FOLLOWING) },
                                testTag = "other_profile_following_stat"
                            )
                            VerticalDivider(
                                modifier = Modifier.height(34.dp),
                                thickness = 1.dp,
                                color = tc.divider
                            )
                            OtherProfileStatColumn(
                                count = profile.subscribersCount,
                                label = stringResource(R.string.other_profile_subscribers_label),
                                onClick = null,
                                testTag = "other_profile_subscribers_stat"
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // 3 Action Pill Buttons matching uploaded image: Follow | Message | Subscribe
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (isCompactWatch) 10.dp else 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OtherProfileFollowButton(
                                relationshipState = profile.relationshipState,
                                enabled = !profile.isBlocked,
                                onClick = viewModel::toggleFollow,
                                modifier = Modifier
                                    .then(if (!isCompactWatch) Modifier.weight(1f) else Modifier)
                                    .testTag("other_profile_follow_button")
                            )

                            Surface(
                                onClick = { onMessageClick(profile) },
                                shape = RoundedCornerShape(22.dp),
                                color = tc.cardSurface,
                                shadowElevation = 3.dp,
                                border = BorderStroke(1.dp, tc.border),
                                modifier = Modifier
                                    .height(42.dp)
                                    .then(if (!isCompactWatch) Modifier.weight(1f) else Modifier)
                                    .testTag("other_profile_message_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    MessageDotsBubbleIcon(
                                        bubbleColor = tc.textPrimary,
                                        dotColor = tc.cardSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.other_profile_message_button),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = tc.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }

                            Button(
                                onClick = { viewModel.showNotice(comingSoonMsg) },
                                shape = RoundedCornerShape(22.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TelefamColors.CrimsonRed,
                                    contentColor = TelefamColors.PureWhite
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .height(42.dp)
                                    .then(if (!isCompactWatch) Modifier.weight(1f) else Modifier)
                                    .testTag("other_profile_subscribe_button")
                            ) {
                                CrownVectorIcon(
                                    tint = TelefamColors.PureWhite,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.other_profile_subscribe_button),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Subtitle Tabs: Posts & Reposts with underline indicator matching image
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = if (isCompactWatch) 12.dp else 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            OtherProfileSubtitleTab(
                                icon = Icons.Filled.GridView,
                                label = stringResource(R.string.profile_tab_posts),
                                selected = state.activePostTab == OtherProfilePostTab.POSTS,
                                onClick = { viewModel.selectPostTab(OtherProfilePostTab.POSTS) },
                                testTag = "other_profile_tab_posts"
                            )
                            OtherProfileSubtitleTab(
                                icon = Icons.Filled.Repeat,
                                label = stringResource(R.string.profile_tab_reposts),
                                selected = state.activePostTab == OtherProfilePostTab.REPOSTS,
                                onClick = { viewModel.selectPostTab(OtherProfilePostTab.REPOSTS) },
                                testTag = "other_profile_tab_reposts"
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Clean Empty State for Future Posts (no demo images)
                        OtherProfilePostsEmptyState(tab = state.activePostTab)

                        Spacer(modifier = Modifier.height(28.dp))
                    }
                }
            }
        }

        if (state.noticeMessage != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = tc.cardSurface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 18.dp)
            ) {
                Text(
                    text = state.noticeMessage!!,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tc.textPrimary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (state.showAvatarLightbox) {
        OtherUserAvatarLightboxDialog(
            profile = profile,
            avatarBitmap = state.avatarBitmap,
            onDismiss = viewModel::closeAvatarLightbox
        )
    }

    if (state.showNicknameDialog) {
        OtherUserNicknameDialog(
            draft = state.nicknameDraft,
            isSaving = state.isSavingNickname,
            onDraftChanged = viewModel::updateNicknameDraft,
            onDismiss = viewModel::closeNicknameDialog,
            onClear = {
                viewModel.updateNicknameDraft("")
                viewModel.saveNickname(nickSavedMsg, nickClearedMsg)
            },
            onSave = { viewModel.saveNickname(nickSavedMsg, nickClearedMsg) }
        )
    }

    if (state.showReportSheet) {
        OtherUserReportSheet(
            step = state.reportStep,
            selectedReason = state.selectedReportReason,
            details = state.reportDetails,
            isSubmitting = state.isSubmittingReport,
            errorMessage = state.reportError,
            onSelectReason = viewModel::selectReportReason,
            onDetailsChanged = viewModel::updateReportDetails,
            onNext = viewModel::nextReportStep,
            onBack = viewModel::previousReportStep,
            onSubmit = viewModel::submitReport,
            onDismiss = viewModel::closeReportSheet
        )
    }

    if (state.showBlockDialog) {
        OtherUserBlockConfirmDialog(
            isCurrentlyBlocked = profile.isBlocked,
            isUpdating = state.isUpdatingBlock,
            onConfirm = viewModel::confirmToggleBlock,
            onDismiss = viewModel::closeBlockDialog
        )
    }

    if (state.activeFollowSheet != null) {
        val kind = state.activeFollowSheet!!
        OtherUserFollowSheet(
            kind = kind,
            users = state.followListUsers,
            isLoading = state.isFollowListLoading,
            errorMessage = state.followListError,
            onRetry = { viewModel.openFollowList(kind) },
            onUserClick = { clicked ->
                viewModel.closeFollowList()
                viewModel.openProfile(clicked)
            },
            onToggleFollow = viewModel::toggleFollowInSheet,
            onDismiss = viewModel::closeFollowList
        )
    }
}

@Composable
private fun OtherProfileStatColumn(
    count: Int,
    label: String,
    onClick: (() -> Unit)?,
    testTag: String
) {
    val tc = LocalTelefamColors.current
    val baseModifier = if (onClick != null) {
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = baseModifier
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Text(
            text = formatCompactCount(count),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            ),
            color = tc.textPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = tc.textSecondary
        )
    }
}

@Composable
private fun OtherProfileFollowButton(
    relationshipState: RelationshipState,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    when (relationshipState) {
        RelationshipState.NONE, RelationshipState.FOLLOW_BACK -> {
            val label = if (relationshipState == RelationshipState.FOLLOW_BACK) {
                stringResource(R.string.contacts_action_follow_back)
            } else {
                stringResource(R.string.contacts_action_follow)
            }
            Button(
                onClick = onClick,
                enabled = enabled,
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TelefamColors.CrimsonRed,
                    contentColor = TelefamColors.PureWhite
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = modifier.height(42.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1
                )
            }
        }

        RelationshipState.FRIENDS -> {
            OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, TelefamColors.CrimsonRed.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = tc.avatarCircleTint.copy(alpha = 0.35f),
                    contentColor = TelefamColors.FriendsPillText
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = modifier.height(42.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Group,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.contacts_action_friends),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1
                )
            }
        }

        RelationshipState.FOLLOWING -> {
            OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, tc.border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = tc.cardSurface,
                    contentColor = tc.textPrimary
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = modifier.height(42.dp)
            ) {
                Text(
                    text = stringResource(R.string.contacts_action_following),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun OtherProfileSubtitleTab(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val tc = LocalTelefamColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(22.dp),
            color = if (selected) TelefamColors.CrimsonRed else tc.cardSurface,
            shadowElevation = if (selected) 3.dp else 1.dp,
            border = if (selected) null else BorderStroke(1.dp, tc.border),
            modifier = Modifier
                .height(40.dp)
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) TelefamColors.PureWhite else tc.textPrimary,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (selected) TelefamColors.PureWhite else tc.textPrimary
                )
            }
        }
        if (selected) {
            Spacer(modifier = Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(TelefamColors.CrimsonRed)
            )
        }
    }
}

@Composable
private fun OtherProfilePostsEmptyState(tab: OtherProfilePostTab) {
    val tc = LocalTelefamColors.current
    val (icon, subtitleRes) = when (tab) {
        OtherProfilePostTab.POSTS -> Icons.Filled.GridView to R.string.other_profile_posts_empty_subtitle
        OtherProfilePostTab.REPOSTS -> Icons.Filled.Repeat to R.string.other_profile_reposts_empty_subtitle
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(tc.avatarCircleTint),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TelefamColors.CrimsonRed,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.profile_posts_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = tc.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(subtitleRes),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun MessageDotsBubbleIcon(
    bubbleColor: Color,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.50f, h * 0.14f)
            cubicTo(w * 0.80f, h * 0.14f, w * 0.94f, h * 0.30f, w * 0.94f, h * 0.50f)
            cubicTo(w * 0.94f, h * 0.70f, w * 0.76f, h * 0.82f, w * 0.50f, h * 0.82f)
            lineTo(w * 0.34f, h * 0.82f)
            lineTo(w * 0.16f, h * 0.92f)
            lineTo(w * 0.22f, h * 0.75f)
            cubicTo(w * 0.10f, h * 0.68f, w * 0.06f, h * 0.59f, w * 0.06f, h * 0.50f)
            cubicTo(w * 0.06f, h * 0.30f, w * 0.20f, h * 0.14f, w * 0.50f, h * 0.14f)
            close()
        }
        drawPath(path = path, color = bubbleColor, style = Fill)
        val r = w * 0.062f
        val cy = h * 0.48f
        drawCircle(color = dotColor, radius = r, center = Offset(w * 0.32f, cy))
        drawCircle(color = dotColor, radius = r, center = Offset(w * 0.50f, cy))
        drawCircle(color = dotColor, radius = r, center = Offset(w * 0.68f, cy))
    }
}

@Composable
private fun CrownVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val crown = Path().apply {
            moveTo(w * 0.10f, h * 0.74f)
            lineTo(w * 0.14f, h * 0.30f)
            lineTo(w * 0.34f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.22f)
            lineTo(w * 0.66f, h * 0.50f)
            lineTo(w * 0.86f, h * 0.30f)
            lineTo(w * 0.90f, h * 0.74f)
            close()
        }
        drawPath(path = crown, color = tint, style = Fill)
        drawLine(
            color = tint,
            start = Offset(w * 0.14f, h * 0.84f),
            end = Offset(w * 0.86f, h * 0.84f),
            strokeWidth = h * 0.10f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun OtherBioQuoteGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.16f
        val topY = size.height * 0.42f
        val x1 = size.width * 0.25f
        val x2 = size.width * 0.72f
        drawCircle(color = tint, radius = r, center = Offset(x1, topY))
        drawCircle(color = tint, radius = r, center = Offset(x2, topY))
        val tail1 = Path().apply {
            moveTo(x1 - r, topY)
            quadraticTo(x1 - r * 1.1f, topY - r * 2.2f, x1 + r * 0.7f, topY - r * 2.4f)
            lineTo(x1 + r * 0.4f, topY - r * 1.2f)
            close()
        }
        val tail2 = Path().apply {
            moveTo(x2 - r, topY)
            quadraticTo(x2 - r * 1.1f, topY - r * 2.2f, x2 + r * 0.7f, topY - r * 2.4f)
            lineTo(x2 + r * 0.4f, topY - r * 1.2f)
            close()
        }
        drawPath(tail1, color = tint)
        drawPath(tail2, color = tint)
    }
}

private fun copyProfileText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

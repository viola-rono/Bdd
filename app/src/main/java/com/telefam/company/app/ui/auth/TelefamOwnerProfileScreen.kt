package com.telefam.company.app.ui.auth

import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.telefam.company.app.R
import com.telefam.company.app.data.repository.DiscoverUser
import com.telefam.company.app.data.repository.RelationshipState
import com.telefam.company.app.security.TelefamCountryDirectory
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors
import kotlinx.coroutines.delay
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelefamOwnerProfilePane(
    profileViewModel: TelefamOwnerProfileViewModel,
    isCompactWatch: Boolean,
    onUserClick: (DiscoverUser) -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    val context = LocalContext.current
    val state by profileViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        profileViewModel.onPaneVisible()
    }

    // Auto-cycle up to 5 background photos every 5 seconds with smooth fade in / fade out
    var activeBgIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.backgroundBitmaps.size) {
        if (state.backgroundBitmaps.size <= 1) {
            activeBgIndex = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(5000L)
            activeBgIndex = (activeBgIndex + 1) % state.backgroundBitmaps.size
        }
    }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) profileViewModel.onAvatarPicked(uri)
    }

    val backgroundPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) profileViewModel.onBackgroundPhotosPicked(uris)
    }

    if (state.pendingCropBitmap != null) {
        TelefamPhotoCropDialog(
            bitmap = state.pendingCropBitmap!!,
            onConfirm = profileViewModel::confirmAvatarCrop,
            onDismiss = profileViewModel::cancelAvatarCrop
        )
    }

    val copiedUsernameMsg = stringResource(R.string.profile_copied_username)
    val copiedBioMsg = stringResource(R.string.profile_copied_bio)
    val comingSoonMsg = stringResource(R.string.coming_soon)

    var bioExpanded by remember { mutableStateOf(false) }
    var bioHasOverflow by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tc.sheetBackground)
    ) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { profileViewModel.refreshProfile(showSpinner = true) },
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Hero Banner + Top Crimson Wave + Concave Bottom Cutout + Avatar + Action Buttons
                        Box(modifier = Modifier.fillMaxWidth()) {
                            val bannerHeight = if (isCompactWatch) 150.dp else 218.dp
                            val avatarSize = if (isCompactWatch) 72.dp else 104.dp

                            // Background Banner with 5s crossfade animation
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
                                        label = "profile_bg_crossfade",
                                        modifier = Modifier.fillMaxSize()
                                    ) { idx ->
                                        val bmp = state.backgroundBitmaps[idx]
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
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
                                                        TelefamColors.CrimsonRed.copy(alpha = 0.88f),
                                                        tc.sheetBackground.copy(alpha = 0.45f)
                                                    )
                                                )
                                            )
                                    )
                                }

                                // Top Crimson Wave matching uploaded reference image
                                TelefamTopWave(
                                    modifier = Modifier.align(Alignment.TopCenter),
                                    height = if (isCompactWatch) 52.dp else 74.dp
                                )

                                // Top-Right 3-Dashes Menu (Coming soon)
                                IconButton(
                                    onClick = { profileViewModel.showNotice(comingSoonMsg) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .windowInsetsPadding(WindowInsets.statusBars)
                                        .padding(top = 4.dp, end = 8.dp)
                                        .testTag("profile_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Menu,
                                        contentDescription = stringResource(R.string.cd_profile_menu),
                                        tint = TelefamColors.PureWhite
                                    )
                                }

                                // Concave Curved White/Sheet Cutout at bottom of banner
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .align(Alignment.BottomCenter)
                                ) {
                                    val w = size.width
                                    val h = size.height
                                    val path = Path().apply {
                                        moveTo(0f, 0f)
                                        quadraticTo(w * 0.46f, h * 1.15f, w, h * 0.45f)
                                        lineTo(w, h)
                                        lineTo(0f, h)
                                        close()
                                    }
                                    drawPath(path = path, color = tc.sheetBackground)
                                }

                                // "Change Background" dark pill at bottom-right of banner
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 14.dp, bottom = 24.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.Black.copy(alpha = 0.58f))
                                        .clickable(role = Role.Button) {
                                            if (state.backgroundBitmaps.isEmpty()) {
                                                backgroundPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            } else {
                                                profileViewModel.openBackgroundsManager()
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                        .testTag("profile_change_background_button"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CameraAlt,
                                        contentDescription = stringResource(R.string.cd_change_background),
                                        tint = TelefamColors.PureWhite,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    if (!isCompactWatch) {
                                        Spacer(modifier = Modifier.width(7.dp))
                                        Text(
                                            text = stringResource(R.string.profile_change_background),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                lineHeight = 13.5.sp
                                            ),
                                            color = TelefamColors.PureWhite
                                        )
                                    }
                                }
                            }

                            // Overlapping Avatar (left) + Edit Profile & Settings pills (right)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = if (isCompactWatch) 10.dp else 16.dp,
                                        end = if (isCompactWatch) 10.dp else 14.dp,
                                        top = bannerHeight - (avatarSize * 0.56f)
                                    ),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(avatarSize)
                                        .testTag("profile_avatar_container")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .shadow(6.dp, CircleShape)
                                            .clip(CircleShape)
                                            .background(tc.avatarCircleTint)
                                            .border(3.5.dp, tc.sheetBackground, CircleShape)
                                            .clickable(role = Role.Button) {
                                                avatarPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (state.avatarBitmap != null) {
                                            Image(
                                                bitmap = state.avatarBitmap!!.asImageBitmap(),
                                                contentDescription = stringResource(R.string.cd_change_avatar),
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            val initials = state.displayName
                                                .trim()
                                                .split(Regex("\\s+"))
                                                .filter { it.isNotEmpty() }
                                                .let { parts ->
                                                    when {
                                                        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
                                                        parts.isNotEmpty() -> parts[0].take(2).uppercase()
                                                        else -> "TF"
                                                    }
                                                }
                                            Text(
                                                text = initials,
                                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                                color = TelefamColors.CrimsonRed
                                            )
                                        }
                                    }

                                    // Camera badge at bottom-right of circular avatar
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .offset(x = 2.dp, y = 2.dp)
                                            .size(if (isCompactWatch) 26.dp else 32.dp)
                                            .shadow(4.dp, CircleShape)
                                            .clip(CircleShape)
                                            .background(tc.cardSurface)
                                            .border(1.dp, tc.border, CircleShape)
                                            .clickable(role = Role.Button) {
                                                avatarPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                            .testTag("profile_avatar_camera_badge"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CameraAlt,
                                            contentDescription = stringResource(R.string.cd_change_avatar),
                                            tint = tc.textPrimary,
                                            modifier = Modifier.size(if (isCompactWatch) 14.dp else 16.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.weight(1f))

                                if (!isCompactWatch) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    ) {
                                        ProfileOutlinedActionPill(
                                            icon = Icons.Filled.Edit,
                                            label = stringResource(R.string.profile_edit_button),
                                            onClick = profileViewModel::openEditProfile,
                                            testTag = "profile_edit_button"
                                        )
                                        ProfileOutlinedActionPill(
                                            icon = Icons.Filled.Settings,
                                            label = stringResource(R.string.profile_settings_button),
                                            onClick = { profileViewModel.showNotice(comingSoonMsg) },
                                            testTag = "profile_settings_button"
                                        )
                                    }
                                }
                            }
                        }

                        if (isCompactWatch) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ProfileOutlinedActionPill(
                                    icon = Icons.Filled.Edit,
                                    label = stringResource(R.string.profile_edit_button),
                                    onClick = profileViewModel::openEditProfile,
                                    testTag = "profile_edit_button",
                                    modifier = Modifier.weight(1f)
                                )
                                ProfileOutlinedActionPill(
                                    icon = Icons.Filled.Settings,
                                    label = stringResource(R.string.profile_settings_button),
                                    onClick = { profileViewModel.showNotice(comingSoonMsg) },
                                    testTag = "profile_settings_button",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Name, @username (clickable to copy), Bio (clickable to copy + Read more)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (isCompactWatch) 12.dp else 18.dp)
                        ) {
                            // Full Name (no verification badge yet per user request)
                            Text(
                                text = state.displayName,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = if (isCompactWatch) 18.sp else 22.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = tc.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("profile_display_name")
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            val handle = "@${state.displayUsername}"
                            Text(
                                text = handle,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = tc.textSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(role = Role.Button) {
                                        copyToClipboard(context, "username", handle)
                                        profileViewModel.showNotice(copiedUsernameMsg)
                                    }
                                    .padding(vertical = 2.dp)
                                    .testTag("profile_username_copy")
                            )

                            if (state.displayBio.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button) {
                                            copyToClipboard(context, "bio", state.displayBio)
                                            profileViewModel.showNotice(copiedBioMsg)
                                        }
                                        .padding(vertical = 2.dp)
                                        .testTag("profile_bio_copy"),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    QuoteGlyph(
                                        tint = tc.textPrimary,
                                        modifier = Modifier
                                            .padding(top = 3.dp)
                                            .size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = state.displayBio,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = 14.5.sp,
                                                lineHeight = 20.sp
                                            ),
                                            color = tc.textPrimary,
                                            maxLines = if (bioExpanded) Int.MAX_VALUE else 2,
                                            overflow = TextOverflow.Ellipsis,
                                            onTextLayout = { result ->
                                                if (!bioExpanded) {
                                                    bioHasOverflow = result.hasVisualOverflow || state.displayBio.length > 88
                                                }
                                            }
                                        )
                                        if (bioHasOverflow || bioExpanded) {
                                            Text(
                                                text = if (bioExpanded) stringResource(R.string.profile_show_less) else stringResource(R.string.profile_read_more),
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = TelefamColors.CrimsonRed,
                                                modifier = Modifier
                                                    .clickable(role = Role.Button) { bioExpanded = !bioExpanded }
                                                    .padding(top = 3.dp)
                                                    .testTag("profile_bio_read_more")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Followers | Following + Share Profile Red Pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (isCompactWatch) 12.dp else 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (isCompactWatch) 12.dp else 18.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(role = Role.Button) {
                                            profileViewModel.openFollowList(FollowListKind.FOLLOWERS)
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .testTag("profile_followers_button")
                                ) {
                                    Text(
                                        text = formatCompactCount(state.followersCount),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = tc.textPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.profile_followers_label),
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                        color = tc.textSecondary
                                    )
                                }

                                VerticalDivider(
                                    modifier = Modifier.height(34.dp),
                                    thickness = 1.dp,
                                    color = tc.divider
                                )

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(role = Role.Button) {
                                            profileViewModel.openFollowList(FollowListKind.FOLLOWING)
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .testTag("profile_following_button")
                                ) {
                                    Text(
                                        text = formatCompactCount(state.followingCount),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = tc.textPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.profile_following_label),
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                        color = tc.textSecondary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            Button(
                                onClick = { shareProfile(context, state.displayName, state.displayUsername) },
                                shape = RoundedCornerShape(22.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TelefamColors.CrimsonRed,
                                    contentColor = TelefamColors.PureWhite
                                ),
                                contentPadding = PaddingValues(horizontal = if (isCompactWatch) 12.dp else 18.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .height(42.dp)
                                    .testTag("profile_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                if (!isCompactWatch) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.profile_share_button),
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Posts Subtitle Tabs: Posts, Reposts, Locked, Saved
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = if (isCompactWatch) 12.dp else 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OwnerProfileSubtitleTab(
                                icon = Icons.Filled.GridView,
                                label = stringResource(R.string.profile_tab_posts),
                                selected = state.activePostTab == OwnerProfilePostTab.POSTS,
                                onClick = { profileViewModel.selectPostTab(OwnerProfilePostTab.POSTS) },
                                testTag = "profile_tab_posts"
                            )
                            OwnerProfileSubtitleTab(
                                icon = Icons.Filled.Repeat,
                                label = stringResource(R.string.profile_tab_reposts),
                                selected = state.activePostTab == OwnerProfilePostTab.REPOSTS,
                                onClick = { profileViewModel.selectPostTab(OwnerProfilePostTab.REPOSTS) },
                                testTag = "profile_tab_reposts"
                            )
                            OwnerProfileSubtitleTab(
                                icon = Icons.Filled.Lock,
                                label = stringResource(R.string.profile_tab_locked),
                                selected = state.activePostTab == OwnerProfilePostTab.LOCKED,
                                onClick = { profileViewModel.selectPostTab(OwnerProfilePostTab.LOCKED) },
                                testTag = "profile_tab_locked"
                            )
                            OwnerProfileSubtitleTab(
                                icon = Icons.Filled.BookmarkBorder,
                                label = stringResource(R.string.profile_tab_saved),
                                selected = state.activePostTab == OwnerProfilePostTab.SAVED,
                                onClick = { profileViewModel.selectPostTab(OwnerProfilePostTab.SAVED) },
                                testTag = "profile_tab_saved"
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Future Posts Empty Area (strictly no fake/demo images)
                        FuturePostsEmptyContainer(tab = state.activePostTab)

                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }

        if (state.isProcessingMedia) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = TelefamColors.CrimsonRed)
            }
        }

        if (state.noticeMessage != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = tc.cardSurface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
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

    if (state.showEditDialog) {
        EditProfileModalDialog(
            draft = state.editDraft,
            onDismiss = profileViewModel::closeEditProfile,
            onUpdateDraft = profileViewModel::updateDraft,
            onSave = profileViewModel::saveEditedProfile
        )
    }

    if (state.showBackgroundsSheet) {
        ModalBottomSheet(
            onDismissRequest = profileViewModel::closeBackgroundsManager,
            containerColor = tc.cardSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.profile_backgrounds_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tc.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.profile_backgrounds_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(state.backgroundBitmaps) { index, bmp ->
                        Box(
                            modifier = Modifier
                                .size(width = 120.dp, height = 84.dp)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .clickable(role = Role.Button) {
                                        profileViewModel.removeBackgroundPhotoAt(index)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = null,
                                    tint = TelefamColors.PureWhite,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.backgroundBitmaps.isNotEmpty()) {
                        OutlinedButton(
                            onClick = profileViewModel::clearBackgroundPhotos,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, tc.border),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Text(stringResource(R.string.profile_backgrounds_clear), color = tc.textPrimary)
                        }
                    }
                    Button(
                        onClick = {
                            backgroundPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = state.backgroundBitmaps.size < 5,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelefamColors.CrimsonRed,
                            contentColor = TelefamColors.PureWhite
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text(stringResource(R.string.profile_backgrounds_pick))
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
            }
        }
    }

    if (state.activeFollowSheet != null) {
        val kind = state.activeFollowSheet!!
        ModalBottomSheet(
            onDismissRequest = profileViewModel::closeFollowList,
            containerColor = tc.cardSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (kind == FollowListKind.FOLLOWERS) {
                        stringResource(R.string.profile_followers_label)
                    } else {
                        stringResource(R.string.profile_following_label)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = tc.textPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = tc.divider)
                Spacer(modifier = Modifier.height(8.dp))

                if (state.isFollowListLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = TelefamColors.CrimsonRed)
                    }
                } else if (state.followListUsers.isEmpty()) {
                    Text(
                        text = if (kind == FollowListKind.FOLLOWERS) {
                            stringResource(R.string.profile_followers_empty)
                        } else {
                            stringResource(R.string.profile_following_empty)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tc.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(state.followListUsers, key = { it.userId }) { user ->
                            FollowSheetUserRow(
                                user = user,
                                onRowClick = {
                                    profileViewModel.closeFollowList()
                                    onUserClick(user)
                                },
                                onToggle = { profileViewModel.toggleFollowInSheet(user) }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ProfileOutlinedActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, tc.border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = tc.cardSurface,
            contentColor = tc.textPrimary
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        modifier = modifier
            .height(38.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tc.textPrimary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = tc.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun OwnerProfileSubtitleTab(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val tc = LocalTelefamColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (selected) TelefamColors.CrimsonRed else tc.cardSurface,
        border = if (selected) null else BorderStroke(1.dp, tc.border),
        modifier = Modifier
            .height(40.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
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
}

@Composable
private fun FuturePostsEmptyContainer(tab: OwnerProfilePostTab) {
    val tc = LocalTelefamColors.current
    val (icon, subtitleRes) = when (tab) {
        OwnerProfilePostTab.POSTS -> Icons.Filled.GridView to R.string.profile_posts_empty_subtitle
        OwnerProfilePostTab.REPOSTS -> Icons.Filled.Repeat to R.string.profile_reposts_empty_subtitle
        OwnerProfilePostTab.LOCKED -> Icons.Filled.Lock to R.string.profile_locked_empty_subtitle
        OwnerProfilePostTab.SAVED -> Icons.Filled.BookmarkBorder to R.string.profile_saved_empty_subtitle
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
private fun QuoteGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.16f
        val topY = size.height * 0.42f
        val x1 = size.width * 0.25f
        val x2 = size.width * 0.72f
        drawCircle(color = tint, radius = r, center = androidx.compose.ui.geometry.Offset(x1, topY))
        drawCircle(color = tint, radius = r, center = androidx.compose.ui.geometry.Offset(x2, topY))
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

@Composable
private fun FollowSheetUserRow(
    user: DiscoverUser,
    onRowClick: () -> Unit,
    onToggle: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val avatarBg = if (tc.isDark) TelefamColors.ContactAvatarBgDark else TelefamColors.ContactAvatarBgLight
    val avatarText = if (tc.isDark) TelefamColors.ContactAvatarTextDark else TelefamColors.ContactAvatarTextLight

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onRowClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(avatarBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = user.initials,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = avatarText
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.displayName,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = tc.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (user.country.isNotBlank()) "@${user.username} \u2022 ${user.country}" else "@${user.username}",
                style = MaterialTheme.typography.bodySmall,
                color = tc.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        when (user.relationshipState) {
            RelationshipState.FRIENDS -> {
                OutlinedButton(
                    onClick = onToggle,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TelefamColors.CrimsonRed.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Outlined.Group, contentDescription = null, modifier = Modifier.size(15.dp), tint = TelefamColors.FriendsPillText)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(stringResource(R.string.contacts_action_friends), style = MaterialTheme.typography.bodySmall, color = TelefamColors.FriendsPillText)
                }
            }
            RelationshipState.NONE, RelationshipState.FOLLOW_BACK -> {
                Button(
                    onClick = onToggle,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TelefamColors.CrimsonRed, contentColor = TelefamColors.PureWhite),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (user.relationshipState == RelationshipState.FOLLOW_BACK) {
                            stringResource(R.string.contacts_action_follow_back)
                        } else {
                            stringResource(R.string.contacts_action_follow)
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            RelationshipState.FOLLOWING -> {
                OutlinedButton(
                    onClick = onToggle,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, tc.border),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(stringResource(R.string.contacts_action_following), style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun EditProfileModalDialog(
    draft: EditProfileDraft,
    onDismiss: () -> Unit,
    onUpdateDraft: ((EditProfileDraft) -> EditProfileDraft) -> Unit,
    onSave: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val context = LocalContext.current
    var countryMenuOpen by remember { mutableStateOf(false) }
    var genderMenuOpen by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!draft.isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = tc.cardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.profile_edit_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = tc.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, enabled = !draft.isSaving) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.profile_crop_cancel), tint = tc.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                ProfileFieldLabel(icon = null, label = stringResource(R.string.profile_full_name_label))
                ProfileSingleLineField(
                    value = draft.fullName,
                    onValueChange = { v -> onUpdateDraft { it.copy(fullName = v.take(80)) } },
                    placeholder = stringResource(R.string.profile_full_name_placeholder),
                    enabled = !draft.isSaving,
                    testTag = "edit_full_name_input"
                )

                Spacer(modifier = Modifier.height(12.dp))

                ProfileFieldLabel(icon = null, label = stringResource(R.string.profile_username_label))
                ProfileSingleLineField(
                    value = draft.username,
                    onValueChange = { v ->
                        val clean = v.lowercase().filter { c -> c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '.' }.take(30)
                        onUpdateDraft { it.copy(username = clean) }
                    },
                    placeholder = stringResource(R.string.profile_username_placeholder),
                    enabled = !draft.isSaving,
                    testTag = "edit_username_input"
                )

                Spacer(modifier = Modifier.height(12.dp))

                ProfileFieldLabel(icon = Icons.Outlined.Phone, label = stringResource(R.string.profile_phone_label))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                        .background(tc.inputSurface, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Text(
                            text = draft.selectedCountry.dialCode,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tc.textPrimary,
                            modifier = Modifier
                                .clickable { countryMenuOpen = true }
                                .padding(horizontal = 6.dp, vertical = 8.dp)
                        )
                        DropdownMenu(
                            expanded = countryMenuOpen,
                            onDismissRequest = { countryMenuOpen = false }
                        ) {
                            TelefamCountryDirectory.countries.forEach { spec ->
                                DropdownMenuItem(
                                    text = { Text("${spec.name} (${spec.dialCode})") },
                                    onClick = {
                                        onUpdateDraft { it.copy(selectedCountry = spec) }
                                        countryMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                    VerticalDivider(modifier = Modifier.height(24.dp), color = tc.divider)
                    Spacer(modifier = Modifier.width(8.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        value = draft.phoneNumber,
                        onValueChange = { v -> onUpdateDraft { it.copy(phoneNumber = v.filter { c -> c.isDigit() }.take(15)) } },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = tc.textPrimary),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                ProfileFieldLabel(icon = null, label = stringResource(R.string.profile_gender_label))
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                            .background(tc.inputSurface, RoundedCornerShape(10.dp))
                            .clickable { genderMenuOpen = true }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = draft.gender.ifBlank { stringResource(R.string.profile_gender_placeholder) },
                            color = if (draft.gender.isBlank()) tc.textHint else tc.textPrimary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    DropdownMenu(
                        expanded = genderMenuOpen,
                        onDismissRequest = { genderMenuOpen = false }
                    ) {
                        listOf("Male", "Female", "Prefer not to say").forEach { g ->
                            DropdownMenuItem(
                                text = { Text(g) },
                                onClick = {
                                    onUpdateDraft { it.copy(gender = g) }
                                    genderMenuOpen = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                ProfileFieldLabel(icon = null, label = stringResource(R.string.profile_dob_label))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                        .background(tc.inputSurface, RoundedCornerShape(10.dp))
                        .clickable {
                            val cal = Calendar.getInstance()
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    onUpdateDraft {
                                        it.copy(
                                            dateOfBirth = "%04d-%02d-%02d".format(y, m + 1, d),
                                            birthYear = y,
                                            birthMonth = m + 1,
                                            birthDay = d
                                        )
                                    }
                                },
                                draft.birthYear ?: (cal.get(Calendar.YEAR) - 20),
                                (draft.birthMonth ?: 1) - 1,
                                draft.birthDay ?: 1
                            ).apply {
                                datePicker.maxDate = System.currentTimeMillis()
                            }.show()
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = draft.dateOfBirth.ifBlank { stringResource(R.string.profile_dob_placeholder) },
                        color = if (draft.dateOfBirth.isBlank()) tc.textHint else tc.textPrimary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                ProfileFieldLabel(icon = Icons.Outlined.LocationOn, label = stringResource(R.string.profile_location_label))
                ProfileSingleLineField(
                    value = draft.location,
                    onValueChange = { v -> onUpdateDraft { it.copy(location = v.take(100)) } },
                    placeholder = stringResource(R.string.profile_location_placeholder),
                    enabled = !draft.isSaving,
                    testTag = "edit_location_input"
                )

                Spacer(modifier = Modifier.height(12.dp))

                ProfileFieldLabel(icon = null, label = stringResource(R.string.profile_bio_label))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                        .background(tc.inputSurface, RoundedCornerShape(10.dp))
                        .padding(12.dp)
                ) {
                    if (draft.bio.isEmpty()) {
                        Text(
                            text = stringResource(R.string.profile_bio_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tc.textHint
                        )
                    }
                    androidx.compose.foundation.text.BasicTextField(
                        value = draft.bio,
                        onValueChange = { v -> onUpdateDraft { it.copy(bio = v.take(150)) } },
                        enabled = !draft.isSaving,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = tc.textPrimary),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("edit_bio_input")
                    )
                    Text(
                        text = "${draft.bio.length}/150",
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.textHint,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }

                if (!draft.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = draft.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.errorText
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss, enabled = !draft.isSaving) {
                        Text(stringResource(R.string.profile_crop_cancel), color = tc.textSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onSave,
                        enabled = !draft.isSaving,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelefamColors.CrimsonRed,
                            contentColor = TelefamColors.PureWhite
                        ),
                        modifier = Modifier.testTag("edit_profile_save_button")
                    ) {
                        if (draft.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = TelefamColors.PureWhite,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(stringResource(R.string.profile_save_changes))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileFieldLabel(icon: ImageVector?, label: String) {
    val tc = LocalTelefamColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 5.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = TelefamColors.CrimsonRed, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = tc.textPrimary
        )
    }
}

@Composable
private fun ProfileSingleLineField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    testTag: String
) {
    val tc = LocalTelefamColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .border(1.dp, tc.border, RoundedCornerShape(10.dp))
            .background(tc.inputSurface, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, style = MaterialTheme.typography.bodyMedium, color = tc.textHint)
        }
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = tc.textPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareProfile(context: Context, fullName: String, username: String) {
    val shareText = "$fullName (@$username)\nhttps://telefam.company/@$username"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    context.startActivity(Intent.createChooser(intent, null))
}

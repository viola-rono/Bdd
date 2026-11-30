package com.telefam.company.app.ui.auth

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.telefam.company.app.data.repository.ContactsTab
import com.telefam.company.app.data.repository.DiscoverUser
import com.telefam.company.app.data.repository.RelationshipState
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors

@Composable
fun TelefamContactsPane(
    contactsViewModel: TelefamContactsViewModel,
    isCompactWatch: Boolean,
    onToggleTheme: () -> Unit,
    onUserClick: (DiscoverUser) -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    val state by contactsViewModel.uiState.collectAsStateWithLifecycle()

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = contactsViewModel::onContactsPermissionResult
    )

    LaunchedEffect(Unit) {
        contactsViewModel.onPaneVisible()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tc.headerRed)
    ) {
        // Top Crimson Header matching Contacts reference screenshot
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(
                    start = if (isCompactWatch) 8.dp else 14.dp,
                    end = if (isCompactWatch) 8.dp else 14.dp,
                    top = if (isCompactWatch) 6.dp else 10.dp,
                    bottom = 12.dp
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(tc.searchPillSurface)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = TelefamColors.PureWhite.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (state.searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.contacts_search_placeholder),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = TelefamColors.PureWhite.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = contactsViewModel::onSearchQueryChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                color = TelefamColors.PureWhite
                            ),
                            cursorBrush = SolidColor(TelefamColors.PureWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contacts_search_input")
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(tc.searchPillSurface)
                        .clickable(role = Role.Switch, onClick = onToggleTheme)
                        .padding(horizontal = 12.dp)
                        .testTag("contacts_theme_toggle"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (tc.isDark) Icons.Outlined.NightsStay else Icons.Outlined.LightMode,
                        contentDescription = stringResource(R.string.cd_theme_switch),
                        tint = if (tc.isDark) TelefamColors.CrimsonRed else TelefamColors.PureWhite,
                        modifier = Modifier.size(16.dp)
                    )
                    if (!isCompactWatch) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (tc.isDark) stringResource(R.string.home_theme_dark) else stringResource(R.string.home_theme_light),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TelefamColors.PureWhite
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 4 Filter Tabs: All, Suggestions, Followers, Following
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ContactsFilterTabChip(
                    label = stringResource(R.string.contacts_tab_all),
                    selected = state.activeTab == ContactsTab.ALL,
                    onClick = { contactsViewModel.selectTab(ContactsTab.ALL) },
                    testTag = "contacts_tab_all"
                )
                ContactsFilterTabChip(
                    label = stringResource(R.string.contacts_tab_suggestions),
                    selected = state.activeTab == ContactsTab.SUGGESTIONS,
                    onClick = { contactsViewModel.selectTab(ContactsTab.SUGGESTIONS) },
                    testTag = "contacts_tab_suggestions"
                )
                ContactsFilterTabChip(
                    label = stringResource(R.string.contacts_tab_followers),
                    selected = state.activeTab == ContactsTab.FOLLOWERS,
                    onClick = { contactsViewModel.selectTab(ContactsTab.FOLLOWERS) },
                    testTag = "contacts_tab_followers"
                )
                ContactsFilterTabChip(
                    label = stringResource(R.string.contacts_tab_following),
                    selected = state.activeTab == ContactsTab.FOLLOWING,
                    onClick = { contactsViewModel.selectTab(ContactsTab.FOLLOWING) },
                    testTag = "contacts_tab_following"
                )
            }
        }

        // Main Content Sheet
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = tc.sheetBackground
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "section_header") {
                        val headerRes = when (state.activeTab) {
                            ContactsTab.ALL -> R.string.contacts_tab_all
                            ContactsTab.SUGGESTIONS -> R.string.contacts_tab_suggestions
                            ContactsTab.FOLLOWERS -> R.string.contacts_tab_followers
                            ContactsTab.FOLLOWING -> R.string.contacts_tab_following
                        }
                        Text(
                            text = stringResource(headerRes).uppercase(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = tc.textSecondary
                        )
                    }

                    if (state.showContactsNotice &&
                        (state.activeTab == ContactsTab.ALL || state.activeTab == ContactsTab.SUGGESTIONS)
                    ) {
                        item(key = "contacts_permission_notice") {
                            ContactsPermissionNoticeCard(
                                onAllow = {
                                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                },
                                onDismiss = contactsViewModel::dismissContactsNotice
                            )
                        }
                    }

                    if (state.isLoading && state.users.isEmpty()) {
                        items(count = 6, key = { "skeleton_$it" }) {
                            ContactsSkeletonRow()
                        }
                    } else if (state.users.isEmpty()) {
                        item(key = "contacts_empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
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
                                        imageVector = Icons.Outlined.Group,
                                        contentDescription = null,
                                        tint = TelefamColors.CrimsonRed,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = stringResource(R.string.contacts_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tc.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.contacts_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tc.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        items(
                            items = state.users,
                            key = { it.userId }
                        ) { user ->
                            ContactsUserRow(
                                user = user,
                                onRowClick = { onUserClick(user) },
                                onActionClick = { contactsViewModel.toggleFollow(user) }
                            )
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
        }
    }
}

@Composable
private fun ContactsFilterTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor = if (selected) TelefamColors.PureWhite else Color.Transparent
    val textColor = if (selected) TelefamColors.LightTextPrimary else TelefamColors.PureWhite

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
private fun ContactsPermissionNoticeCard(
    onAllow: () -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTelefamColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tc.cardSurface,
        border = BorderStroke(1.dp, tc.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(tc.avatarCircleTint),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Contacts,
                        contentDescription = null,
                        tint = TelefamColors.CrimsonRed,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.contacts_permission_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                        color = tc.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.contacts_permission_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("contacts_permission_dismiss")
                ) {
                    Text(
                        text = stringResource(R.string.contacts_permission_not_now),
                        color = tc.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onAllow,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TelefamColors.CrimsonRed,
                        contentColor = TelefamColors.PureWhite
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("contacts_permission_allow")
                ) {
                    Text(
                        text = stringResource(R.string.contacts_permission_allow),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactsUserRow(
    user: DiscoverUser,
    onRowClick: () -> Unit,
    onActionClick: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val avatarBg = if (tc.isDark) TelefamColors.ContactAvatarBgDark else TelefamColors.ContactAvatarBgLight
    val avatarText = if (tc.isDark) TelefamColors.ContactAvatarTextDark else TelefamColors.ContactAvatarTextLight

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onRowClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("contact_row_${user.userId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(avatarBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = user.initials,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = avatarText
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.displayName,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = tc.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val subtitle = if (user.country.isNotBlank()) {
                "@${user.username} \u2022 ${user.country}"
            } else {
                "@${user.username}"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = tc.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        RelationshipActionPill(
            state = user.relationshipState,
            onClick = onActionClick,
            testTag = "follow_action_${user.userId}"
        )
    }
}

@Composable
private fun RelationshipActionPill(
    state: RelationshipState,
    onClick: () -> Unit,
    testTag: String
) {
    val tc = LocalTelefamColors.current
    when (state) {
        RelationshipState.FRIENDS -> {
            OutlinedButton(
                onClick = onClick,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, TelefamColors.CrimsonRed.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = tc.avatarCircleTint.copy(alpha = 0.35f),
                    contentColor = TelefamColors.FriendsPillText
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Group,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.contacts_action_friends),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }

        RelationshipState.NONE, RelationshipState.FOLLOW_BACK -> {
            val label = if (state == RelationshipState.FOLLOW_BACK) {
                stringResource(R.string.contacts_action_follow_back)
            } else {
                stringResource(R.string.contacts_action_follow)
            }
            Button(
                onClick = onClick,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TelefamColors.CrimsonRed,
                    contentColor = TelefamColors.PureWhite
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }

        RelationshipState.FOLLOWING -> {
            OutlinedButton(
                onClick = onClick,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, tc.border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = tc.textSecondary
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag(testTag)
            ) {
                Text(
                    text = stringResource(R.string.contacts_action_following),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                )
            }
        }
    }
}

@Composable
private fun ContactsSkeletonRow() {
    val tc = LocalTelefamColors.current
    val pulse by rememberInfiniteTransition(label = "contacts_skeleton").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    val shimmerColor = if (tc.isDark) TelefamColors.SkeletonShimmerDark else TelefamColors.LightDivider

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(pulse)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(shimmerColor)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(shimmerColor)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.60f)
                    .height(11.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(shimmerColor)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .width(88.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(shimmerColor)
        )
    }
}

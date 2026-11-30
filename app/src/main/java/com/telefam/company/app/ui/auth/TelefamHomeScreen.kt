package com.telefam.company.app.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.telefam.company.app.R
import com.telefam.company.app.data.repository.ChatConversationSummary
import com.telefam.company.app.data.repository.DiscoverUser
import com.telefam.company.app.data.repository.OtherUserProfile
import com.telefam.company.app.data.repository.RelationshipState
import com.telefam.company.app.data.repository.TelefamChatThemeId
import com.telefam.company.app.ui.chat.ChatPeerAvatar
import com.telefam.company.app.ui.chat.TelefamChatScreen
import com.telefam.company.app.ui.chat.TelefamChatViewModel
import com.telefam.company.app.ui.chat.TelefamMessageStatusIcon
import com.telefam.company.app.ui.chat.formatChatListTimestamp
import com.telefam.company.app.ui.theme.LocalTelefamColors
import com.telefam.company.app.ui.theme.TelefamColors

private enum class HomeOverlay {
    NONE,
    PRIVACY_SETTINGS,
    CHAT_THEME
}

@Composable
fun TelefamHomeScreen(
    state: TelefamAuthUiState,
    viewModel: TelefamAuthViewModel,
    contactsViewModel: TelefamContactsViewModel,
    profileViewModel: TelefamOwnerProfileViewModel,
    otherProfileViewModel: TelefamOtherProfileViewModel,
    preferencesViewModel: TelefamPreferencesViewModel,
    chatViewModel: TelefamChatViewModel,
    modifier: Modifier = Modifier
) {
    val tc = LocalTelefamColors.current
    val otherProfileState by otherProfileViewModel.uiState.collectAsStateWithLifecycle()
    val prefState by preferencesViewModel.uiState.collectAsStateWithLifecycle()
    val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
    val conversations by chatViewModel.conversations.collectAsStateWithLifecycle()
    val typingByConversation by chatViewModel.typingByConversation.collectAsStateWithLifecycle()
    var activeOverlay by remember { mutableStateOf(HomeOverlay.NONE) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        chatViewModel.refreshChats()
    }

    LaunchedEffect(chatState.securityLockedOut) {
        if (chatState.securityLockedOut) {
            chatViewModel.acknowledgeSecurityLockout()
            viewModel.signOut()
        }
    }

    LaunchedEffect(otherProfileState.profile == null, chatState.activeConversation == null) {
        if (otherProfileState.profile == null && chatState.activeConversation == null) {
            if (state.activeHomeTab == HomeTab.CONTACTS) {
                contactsViewModel.onPaneVisible()
            } else if (state.activeHomeTab == HomeTab.PROFILE) {
                profileViewModel.onPaneVisible()
            } else if (state.activeHomeTab == HomeTab.CHATS) {
                chatViewModel.refreshChats()
            }
        }
    }

    if (otherProfileState.profile != null) {
        TelefamOtherProfileScreen(
            viewModel = otherProfileViewModel,
            onMessageClick = { peer ->
                otherProfileViewModel.closeAll()
                chatViewModel.openChatWithPeer(
                    peerUserId = peer.userId,
                    peerDisplayName = peer.visibleDisplayName,
                    peerUsername = peer.username,
                    peerAvatarBase64 = peer.avatarBase64
                )
            },
            modifier = modifier
        )
        return
    }

    if (chatState.activeConversation != null) {
        TelefamChatScreen(
            chatViewModel = chatViewModel,
            themeId = prefState.chatTheme.themeId,
            onBack = chatViewModel::closeChat,
            onOpenPeerProfile = { conv ->
                otherProfileViewModel.openProfile(
                    DiscoverUser(
                        userId = conv.peerUserId,
                        displayName = conv.peerDisplayName,
                        username = conv.peerUsername,
                        country = "",
                        relationshipState = RelationshipState.NONE
                    )
                )
            },
            onComingSoon = viewModel::showComingSoon,
            modifier = modifier
        )
        return
    }

    if (activeOverlay != HomeOverlay.NONE) {
        AnimatedContent(
            targetState = activeOverlay,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "home_overlay_transition",
            modifier = modifier
        ) { overlay ->
            when (overlay) {
                HomeOverlay.PRIVACY_SETTINGS -> TelefamPrivacySettingsScreen(
                    preferencesViewModel = preferencesViewModel,
                    onBack = { activeOverlay = HomeOverlay.NONE }
                )
                HomeOverlay.CHAT_THEME -> TelefamChatThemeScreen(
                    authState = state,
                    preferencesViewModel = preferencesViewModel,
                    onToggleAppColorMode = { currentlyDark -> viewModel.toggleTheme(currentlyDark) },
                    onBack = { activeOverlay = HomeOverlay.NONE }
                )
                HomeOverlay.NONE -> Unit
            }
        }
        return
    }

    if (state.activeHomeTab != HomeTab.CHATS) {
        BackHandler {
            viewModel.selectHomeTab(HomeTab.CHATS)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(tc.headerRed)
    ) {
        val isWideScreen = maxWidth >= 600.dp
        val isCompactWatch = maxWidth < 300.dp

        Column(modifier = Modifier.fillMaxSize()) {
            if (state.activeHomeTab != HomeTab.CONTACTS && state.activeHomeTab != HomeTab.PROFILE) {
                // Top Crimson Header matching Image 2
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(
                            horizontal = if (isCompactWatch) 8.dp else 14.dp,
                            vertical = if (isCompactWatch) 8.dp else 12.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Search pill
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(tc.searchPillSurface)
                            .then(
                                if (state.activeHomeTab != HomeTab.CHATS) {
                                    Modifier.clickable(role = Role.Button, onClick = viewModel::showComingSoon)
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 12.dp)
                            .testTag("home_search_bar"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = TelefamColors.PureWhite.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        if (state.activeHomeTab == HomeTab.CHATS) {
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (chatState.chatsSearchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.home_search_placeholder),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                        color = TelefamColors.PureWhite.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = chatState.chatsSearchQuery,
                                    onValueChange = chatViewModel::onChatsSearchChanged,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        color = TelefamColors.PureWhite
                                    ),
                                    cursorBrush = SolidColor(TelefamColors.PureWhite),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("home_chats_search_input")
                                )
                            }
                            if (chatState.chatsSearchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { chatViewModel.onChatsSearchChanged("") },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.cd_close_viewer),
                                        tint = TelefamColors.PureWhite.copy(alpha = 0.85f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.home_search_placeholder),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = TelefamColors.PureWhite.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Working Dark/Light Theme Toggle Pill matching Image 2
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(tc.searchPillSurface)
                            .clickable(
                                role = Role.Switch,
                                onClick = {
                                    val nextMode = viewModel.toggleTheme(tc.isDark)
                                    preferencesViewModel.syncColorModeWithChatTheme(nextMode)
                                }
                            )
                            .padding(horizontal = 10.dp)
                            .testTag("home_theme_toggle"),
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

                    if (!isCompactWatch) {
                        Spacer(modifier = Modifier.width(2.dp))
                        IconButton(
                            onClick = viewModel::showComingSoon,
                            modifier = Modifier.testTag("home_notifications_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = stringResource(R.string.cd_notifications),
                                tint = TelefamColors.PureWhite
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { moreMenuExpanded = true },
                            modifier = Modifier.testTag("home_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = TelefamColors.PureWhite
                            )
                        }
                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false },
                            modifier = Modifier.background(tc.cardSurface)
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.home_menu_privacy_settings),
                                        color = tc.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                },
                                leadingIcon = {
                                    LucideHeaderLockIcon(
                                        tint = TelefamColors.CrimsonRed,
                                        size = 20.dp
                                    )
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    activeOverlay = HomeOverlay.PRIVACY_SETTINGS
                                },
                                modifier = Modifier.testTag("menu_privacy_settings")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.home_menu_chat_theme),
                                        color = tc.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                },
                                leadingIcon = {
                                    LucidePaletteIcon(
                                        tint = TelefamColors.CrimsonRed,
                                        size = 20.dp
                                    )
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    activeOverlay = HomeOverlay.CHAT_THEME
                                },
                                modifier = Modifier.testTag("menu_chat_theme")
                            )
                        }
                    }
                }
            }

            // Content Sheet / Contacts / Owner Profile + Adaptive Navigation
            Row(modifier = Modifier.weight(1f)) {
                if (isWideScreen) {
                    TelefamAdaptiveNavRail(
                        activeTab = state.activeHomeTab,
                        onSelectTab = { tab ->
                            viewModel.selectHomeTab(tab)
                            if (tab != HomeTab.CHATS && tab != HomeTab.CONTACTS && tab != HomeTab.PROFILE) {
                                viewModel.showComingSoon()
                            }
                        }
                    )
                }

                when (state.activeHomeTab) {
                    HomeTab.CONTACTS -> {
                        TelefamContactsPane(
                            contactsViewModel = contactsViewModel,
                            isCompactWatch = isCompactWatch,
                            onToggleTheme = {
                                val nextMode = viewModel.toggleTheme(tc.isDark)
                                preferencesViewModel.syncColorModeWithChatTheme(nextMode)
                            },
                            onUserClick = otherProfileViewModel::openProfile,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    HomeTab.PROFILE -> {
                        TelefamOwnerProfilePane(
                            profileViewModel = profileViewModel,
                            isCompactWatch = isCompactWatch,
                            onUserClick = otherProfileViewModel::openProfile,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                            color = tc.sheetBackground
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (state.activeHomeTab == HomeTab.CHATS) {
                                    TelefamChatThemeBackgroundCanvas(
                                        themeId = prefState.chatTheme.themeId,
                                        isDark = tc.isDark,
                                        compactTileScale = 1.0f,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                HomeTabContent(
                                    activeTab = state.activeHomeTab,
                                    selectedThemeId = prefState.chatTheme.themeId,
                                    conversations = conversations,
                                    typingByConversation = typingByConversation,
                                    hasSearchFilter = chatState.chatsSearchQuery.isNotBlank(),
                                    onConversationClick = chatViewModel::openConversation,
                                    onStartChat = { viewModel.selectHomeTab(HomeTab.CONTACTS) }
                                )

                                if (state.comingSoonNotice != null) {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = tc.cardSurface,
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 18.dp)
                                    ) {
                                        Text(
                                            text = state.comingSoonNotice,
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
            }

            if (!isWideScreen) {
                TelefamBottomNavBar(
                    activeTab = state.activeHomeTab,
                    isCompactWatch = isCompactWatch,
                    onSelectTab = { tab ->
                        viewModel.selectHomeTab(tab)
                        if (tab != HomeTab.CHATS && tab != HomeTab.CONTACTS && tab != HomeTab.PROFILE) {
                            viewModel.showComingSoon()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    activeTab: HomeTab,
    selectedThemeId: TelefamChatThemeId,
    conversations: List<ChatConversationSummary>,
    typingByConversation: Map<String, Boolean>,
    hasSearchFilter: Boolean,
    onConversationClick: (ChatConversationSummary) -> Unit,
    onStartChat: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val chatPalette = TelefamChatThemeCatalog.paletteFor(selectedThemeId, tc.isDark)

    if (activeTab == HomeTab.CHATS && conversations.isNotEmpty()) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_chats_list")
        ) {
            items(conversations, key = { it.conversationId }) { conv ->
                HomeChatConversationRow(
                    conversation = conv,
                    isTyping = typingByConversation[conv.conversationId] == true,
                    onClick = { onConversationClick(conv) }
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (activeTab == HomeTab.CHATS) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(chatPalette.incomingBg.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Forum,
                    contentDescription = null,
                    tint = chatPalette.selectionBorder,
                    modifier = Modifier.size(34.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = if (hasSearchFilter) {
                    stringResource(R.string.chat_stickers_empty)
                } else {
                    stringResource(R.string.home_empty_title)
                },
                style = MaterialTheme.typography.titleLarge,
                color = tc.textPrimary,
                textAlign = TextAlign.Center
            )

            if (!hasSearchFilter) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.home_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = onStartChat,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TelefamColors.CrimsonDeep,
                        contentColor = TelefamColors.PureWhite
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("home_start_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddComment,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.home_start_chat),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        } else {
            val icon = when (activeTab) {
                HomeTab.CONTACTS -> Icons.Outlined.Group
                HomeTab.POST -> Icons.Filled.Add
                HomeTab.FEEDS -> Icons.Outlined.DynamicFeed
                HomeTab.PROFILE -> Icons.Outlined.AccountCircle
                HomeTab.CHATS -> Icons.Outlined.Forum
            }
            val labelRes = when (activeTab) {
                HomeTab.CONTACTS -> R.string.home_nav_contacts
                HomeTab.POST -> R.string.home_nav_post
                HomeTab.FEEDS -> R.string.home_nav_feeds
                HomeTab.PROFILE -> R.string.home_nav_profile
                HomeTab.CHATS -> R.string.home_nav_chats
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(tc.avatarCircleTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = TelefamColors.CrimsonRed,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.titleLarge,
                color = tc.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.coming_soon),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.textSecondary
            )
        }
    }
}

@Composable
private fun HomeChatConversationRow(
    conversation: ChatConversationSummary,
    isTyping: Boolean,
    onClick: () -> Unit
) {
    val tc = LocalTelefamColors.current
    val rowBg = if (tc.isDark) {
        tc.cardSurface.copy(alpha = 0.86f)
    } else {
        Color.White.copy(alpha = 0.90f)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = rowBg,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_chat_row_${conversation.conversationId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChatPeerAvatar(
                displayName = conversation.peerDisplayName,
                initials = conversation.initials,
                avatarBase64 = conversation.peerAvatarBase64,
                isOnline = conversation.peerOnline,
                showOnlineDot = true,
                size = 50.dp,
                avatarBg = if (tc.isDark) TelefamColors.ContactAvatarBgDark else TelefamColors.ContactAvatarBgLight,
                avatarTextColor = if (tc.isDark) TelefamColors.ContactAvatarTextDark else TelefamColors.ContactAvatarTextLight,
                ringColor = rowBg
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conversation.peerDisplayName.ifBlank { "@${conversation.peerUsername}" },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = tc.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (conversation.disappearingTtlSec > 0L) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = null,
                            tint = TelefamColors.CrimsonRed,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (conversation.isMuted) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = tc.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    val hasDraft = conversation.draftText.isNotBlank()
                    val rowTimestampMs = maxOf(conversation.lastMessageAtMs, conversation.draftUpdatedAtMs)
                    Spacer(modifier = Modifier.width(6.dp))
                    if (conversation.lastMessageOutgoing && !hasDraft && !isTyping) {
                        TelefamMessageStatusIcon(
                            status = conversation.lastMessageStatus,
                            tint = tc.textSecondary,
                            peerInitials = conversation.initials,
                            peerAvatarBase64 = conversation.peerAvatarBase64,
                            size = 14.dp
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    Text(
                        text = formatChatListTimestamp(rowTimestampMs),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = tc.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val draftPrefix = stringResource(R.string.home_chat_draft_prefix)
                    val subtitleText = when {
                        isTyping -> buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    color = TelefamColors.CrimsonRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            ) {
                                append(stringResource(R.string.chat_status_typing))
                            }
                        }
                        conversation.draftText.isNotBlank() -> buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    color = TelefamColors.CrimsonRed,
                                    fontWeight = FontWeight.Medium
                                )
                            ) {
                                append(draftPrefix)
                            }
                            withStyle(SpanStyle(color = tc.textSecondary)) {
                                append(conversation.draftText)
                            }
                        }
                        else -> buildAnnotatedString {
                            withStyle(SpanStyle(color = tc.textSecondary)) {
                                append(conversation.lastMessagePreview.ifBlank { stringResource(R.string.chat_empty_title) })
                            }
                        }
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (conversation.unreadCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (conversation.isMuted) tc.textSecondary else TelefamColors.CrimsonRed
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (conversation.unreadCount > 99) "99+" else conversation.unreadCount.toString(),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TelefamColors.PureWhite
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelefamBottomNavBar(
    activeTab: HomeTab,
    isCompactWatch: Boolean,
    onSelectTab: (HomeTab) -> Unit
) {
    val tc = LocalTelefamColors.current
    Surface(
        color = tc.bottomBarSurface,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            BottomNavTabItem(
                icon = if (activeTab == HomeTab.CHATS) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                label = stringResource(R.string.home_nav_chats),
                selected = activeTab == HomeTab.CHATS,
                compact = isCompactWatch,
                onClick = { onSelectTab(HomeTab.CHATS) },
                testTag = "nav_chats"
            )
            BottomNavTabItem(
                icon = if (activeTab == HomeTab.CONTACTS) Icons.Filled.Group else Icons.Outlined.Group,
                label = stringResource(R.string.home_nav_contacts),
                selected = activeTab == HomeTab.CONTACTS,
                compact = isCompactWatch,
                onClick = { onSelectTab(HomeTab.CONTACTS) },
                testTag = "nav_contacts"
            )

            // Center Elevated Red '+' Post Button matching Image 2
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Tab, onClick = { onSelectTab(HomeTab.POST) })
                    .testTag("nav_post")
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isCompactWatch) 38.dp else 44.dp)
                        .clip(CircleShape)
                        .background(TelefamColors.CrimsonRed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.home_nav_post),
                        tint = TelefamColors.PureWhite,
                        modifier = Modifier.size(24.dp)
                    )
                }
                if (!isCompactWatch) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.home_nav_post),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = if (activeTab == HomeTab.POST) TelefamColors.CrimsonRed else tc.textSecondary
                    )
                }
            }

            BottomNavTabItem(
                icon = Icons.Outlined.DynamicFeed,
                label = stringResource(R.string.home_nav_feeds),
                selected = activeTab == HomeTab.FEEDS,
                compact = isCompactWatch,
                onClick = { onSelectTab(HomeTab.FEEDS) },
                testTag = "nav_feeds"
            )
            BottomNavTabItem(
                icon = if (activeTab == HomeTab.PROFILE) Icons.Filled.AccountCircle else Icons.Outlined.AccountCircle,
                label = stringResource(R.string.home_nav_profile),
                selected = activeTab == HomeTab.PROFILE,
                compact = isCompactWatch,
                onClick = { onSelectTab(HomeTab.PROFILE) },
                testTag = "nav_profile"
            )
        }
    }
}

@Composable
private fun BottomNavTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val tc = LocalTelefamColors.current
    val tint = if (selected) TelefamColors.CrimsonRed else tc.textSecondary
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(if (compact) 20.dp else 22.dp)
        )
        if (!compact) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = tint,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TelefamAdaptiveNavRail(
    activeTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit
) {
    val tc = LocalTelefamColors.current
    NavigationRail(
        containerColor = tc.bottomBarSurface,
        modifier = Modifier
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        NavigationRailItem(
            selected = activeTab == HomeTab.CHATS,
            onClick = { onSelectTab(HomeTab.CHATS) },
            icon = {
                Icon(
                    imageVector = if (activeTab == HomeTab.CHATS) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                    contentDescription = stringResource(R.string.home_nav_chats)
                )
            },
            label = { Text(stringResource(R.string.home_nav_chats)) }
        )
        NavigationRailItem(
            selected = activeTab == HomeTab.CONTACTS,
            onClick = { onSelectTab(HomeTab.CONTACTS) },
            icon = {
                Icon(
                    imageVector = if (activeTab == HomeTab.CONTACTS) Icons.Filled.Group else Icons.Outlined.Group,
                    contentDescription = stringResource(R.string.home_nav_contacts)
                )
            },
            label = { Text(stringResource(R.string.home_nav_contacts)) }
        )
        NavigationRailItem(
            selected = activeTab == HomeTab.POST,
            onClick = { onSelectTab(HomeTab.POST) },
            icon = { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.home_nav_post)) },
            label = { Text(stringResource(R.string.home_nav_post)) }
        )
        NavigationRailItem(
            selected = activeTab == HomeTab.FEEDS,
            onClick = { onSelectTab(HomeTab.FEEDS) },
            icon = { Icon(Icons.Outlined.DynamicFeed, contentDescription = stringResource(R.string.home_nav_feeds)) },
            label = { Text(stringResource(R.string.home_nav_feeds)) }
        )
        NavigationRailItem(
            selected = activeTab == HomeTab.PROFILE,
            onClick = { onSelectTab(HomeTab.PROFILE) },
            icon = {
                Icon(
                    imageVector = if (activeTab == HomeTab.PROFILE) Icons.Filled.AccountCircle else Icons.Outlined.AccountCircle,
                    contentDescription = stringResource(R.string.home_nav_profile)
                )
            },
            label = { Text(stringResource(R.string.home_nav_profile)) }
        )
    }
}

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.NavTab
import com.example.data.model.UiState
import com.example.data.model.WallpaperId
import com.example.ui.components.AiAssistantSheet
import com.example.ui.components.AmbientBackdrop
import com.example.ui.components.GlassSurface
import com.example.ui.components.GlobalSearchDialog
import com.example.ui.components.ToastBannerOverlay
import com.example.ui.components.UserAvatar
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.ui.viewmodel.AiViewModel
import com.example.ui.viewmodel.ChatDetailViewModel
import com.example.ui.viewmodel.MainViewModel

@Composable
fun MainShell(
    mainViewModel: MainViewModel,
    chatDetailViewModel: ChatDetailViewModel,
    aiViewModel: AiViewModel,
    onSignOut: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val context = LocalContext.current

    val activeTab by mainViewModel.activeTab.collectAsStateWithLifecycle()
    val activeConversationId by mainViewModel.activeConversationId.collectAsStateWithLifecycle()
    val activeChannelId by mainViewModel.activeChannelId.collectAsStateWithLifecycle()
    val activeCallId by mainViewModel.activeCallId.collectAsStateWithLifecycle()
    val myKeys by mainViewModel.myKeys.collectAsStateWithLifecycle()
    val toasts by mainViewModel.toasts.collectAsStateWithLifecycle()

    val publicUsersState by mainViewModel.publicUsersState.collectAsStateWithLifecycle()
    val privateUserState by mainViewModel.privateUserState.collectAsStateWithLifecycle()
    val conversationsState by mainViewModel.conversationsState.collectAsStateWithLifecycle()
    val contactsState by mainViewModel.contactsState.collectAsStateWithLifecycle()
    val statusesState by mainViewModel.statusesState.collectAsStateWithLifecycle()
    val channelsState by mainViewModel.channelsState.collectAsStateWithLifecycle()
    val callsState by mainViewModel.callsState.collectAsStateWithLifecycle()
    val activeChannelPostsState by mainViewModel.activeChannelPostsState.collectAsStateWithLifecycle()
    val activeChannelSubscribed by mainViewModel.activeChannelSubscribed.collectAsStateWithLifecycle()

    val allUsers = (publicUsersState as? UiState.Success)?.data.orEmpty()
    val privateUser = (privateUserState as? UiState.Success)?.data
    val conversations = (conversationsState as? UiState.Success)?.data.orEmpty()
    val calls = (callsState as? UiState.Success)?.data.orEmpty()
    val currentUserId = mainViewModel.currentUserId

    val myPublicUser = remember(allUsers, currentUserId) {
        allUsers.firstOrNull { it.uid == currentUserId }
    }
    val usersById = remember(allUsers) { allUsers.associateBy { it.uid } }
    val activeConversation = remember(conversations, activeConversationId) {
        conversations.firstOrNull { it.id == activeConversationId }
    }
    val activeCall = remember(calls, activeCallId) {
        calls.firstOrNull { it.id == activeCallId && it.status in listOf("ringing", "connected") }
    }
    val incomingRingingCall = remember(calls, currentUserId) {
        calls.firstOrNull {
            it.status == "ringing" &&
                it.callerId != currentUserId &&
                currentUserId in it.participants
        }
    }

    val totalUnreadChats = remember(conversations, currentUserId) {
        conversations.sumOf { (it.unreadCounts[currentUserId] ?: 0L).toInt() }
    }

    val wallpaperId = WallpaperId.fromId(privateUser?.settings?.appearance?.wallpaper)
    val reducedMotion = privateUser?.settings?.appearance?.reducedMotion ?: false

    var showGlobalSearch by remember { mutableStateOf(false) }
    var globalSearchQuery by remember { mutableStateOf("") }
    var showAiSheet by remember { mutableStateOf(false) }

    // Auto-close active call overlay if remote party ends/rejects the call
    LaunchedEffect(activeCallId, calls) {
        if (activeCallId != null && calls.isNotEmpty() && activeCall == null) {
            mainViewModel.setActiveCall(null)
        }
    }

    // Back handler for secondary tabs on top-level shell
    if (activeTab != NavTab.CHATS && activeConversation == null) {
        BackHandler {
            mainViewModel.selectTab(NavTab.CHATS)
        }
    }

    AmbientBackdrop(wallpaperId = wallpaperId, reducedMotion = reducedMotion) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 840.dp
            val isCompactDetailOpen = !isExpanded && activeTab == NavTab.CHATS && activeConversation != null

            Scaffold(
                containerColor = Color.Transparent,
                contentColor = palette.textPrimary,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!isExpanded && !isCompactDetailOpen) {
                        MobileBottomNavBar(
                            activeTab = activeTab,
                            unreadCount = totalUnreadChats,
                            onSelectTab = { tab -> mainViewModel.selectTab(tab) },
                        )
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (isExpanded) {
                        DesktopNavigationRail(
                            activeTab = activeTab,
                            unreadCount = totalUnreadChats,
                            meName = privateUser?.displayName ?: "You",
                            mePhoto = privateUser?.photoURL,
                            onSelectTab = { tab -> mainViewModel.selectTab(tab) },
                            onOpenSearch = { showGlobalSearch = true },
                            onOpenAi = { showAiSheet = true },
                        )
                        VerticalDivider(color = palette.borderSubtle)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(if (!isCompactDetailOpen) Modifier.statusBarsPadding() else Modifier),
                    ) {
                        // Compact top utility bar for Search, AI, Profile, and Settings
                        if (!isExpanded && !isCompactDetailOpen) {
                            CompactUtilityTopBar(
                                meName = privateUser?.displayName ?: "Member",
                                mePhoto = privateUser?.photoURL,
                                activeTab = activeTab,
                                onOpenSearch = { showGlobalSearch = true },
                                onOpenAi = { showAiSheet = true },
                                onOpenProfile = { mainViewModel.selectTab(NavTab.PROFILE) },
                                onOpenSettings = { mainViewModel.selectTab(NavTab.SETTINGS) },
                            )
                        }

                        // Incoming Call Banner when not already inside full-screen CallOverlayView
                        if (incomingRingingCall != null && activeCallId != incomingRingingCall.id) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.accent.copy(alpha = 0.94f),
                                contentColor = palette.accentContrast,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(
                                        name = incomingRingingCall.callerName,
                                        photoUrl = incomingRingingCall.callerPhotoURL,
                                        size = 38.dp,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = incomingRingingCall.callerName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "Incoming ${incomingRingingCall.callType} call…",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    IconButton(onClick = { mainViewModel.endOrRejectCall(incomingRingingCall.id, false, 0L) }) {
                                        Icon(Icons.Rounded.CallEnd, contentDescription = "Decline call")
                                    }
                                    Button(
                                        onClick = { mainViewModel.answerCall(incomingRingingCall.id) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF16A34A),
                                            contentColor = Color.White,
                                        ),
                                    ) {
                                        Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Answer")
                                    }
                                }
                            }
                        }

                        // Primary Workspace Content
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (activeTab) {
                                NavTab.CHATS -> {
                                    if (isExpanded) {
                                        Row(modifier = Modifier.fillMaxSize()) {
                                            Box(modifier = Modifier.width(360.dp).fillMaxHeight()) {
                                                ChatsListScreen(
                                                    conversationsState = conversationsState,
                                                    allUsers = allUsers,
                                                    currentUserId = currentUserId,
                                                    activeConversationId = activeConversationId,
                                                    mutedIds = privateUser?.mutedIds.orEmpty(),
                                                    blockedUids = privateUser?.blockedUids.orEmpty(),
                                                    onSelectConversation = { mainViewModel.openConversation(it) },
                                                    onOpenDirectChat = { mainViewModel.openDirectChat(it) },
                                                    onCreateGroup = { n, d, m -> mainViewModel.createGroup(n, d, m) },
                                                    onJoinGroupByCode = { mainViewModel.joinGroupByCode(it) },
                                                    onOpenGlobalSearch = { showGlobalSearch = true },
                                                    onOpenAiAssistant = { showAiSheet = true },
                                                )
                                            }
                                            VerticalDivider(color = palette.borderSubtle)
                                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                                if (activeConversation != null) {
                                                    ChatDetailPane(
                                                        conv = activeConversation,
                                                        allConversations = conversations,
                                                        allUsers = allUsers,
                                                        usersById = usersById,
                                                        privateUser = privateUser,
                                                        myKeys = myKeys,
                                                        currentUserId = currentUserId,
                                                        showBackButton = false,
                                                        mainViewModel = mainViewModel,
                                                        chatDetailViewModel = chatDetailViewModel,
                                                        aiViewModel = aiViewModel,
                                                        onOpenAiSheet = { showAiSheet = true },
                                                    )
                                                } else {
                                                    EditorialEmptyChatPane()
                                                }
                                            }
                                        }
                                    } else {
                                        if (activeConversation != null) {
                                            ChatDetailPane(
                                                conv = activeConversation,
                                                allConversations = conversations,
                                                allUsers = allUsers,
                                                usersById = usersById,
                                                privateUser = privateUser,
                                                myKeys = myKeys,
                                                currentUserId = currentUserId,
                                                showBackButton = true,
                                                mainViewModel = mainViewModel,
                                                chatDetailViewModel = chatDetailViewModel,
                                                aiViewModel = aiViewModel,
                                                onOpenAiSheet = { showAiSheet = true },
                                            )
                                        } else {
                                            ChatsListScreen(
                                                conversationsState = conversationsState,
                                                allUsers = allUsers,
                                                currentUserId = currentUserId,
                                                activeConversationId = activeConversationId,
                                                mutedIds = privateUser?.mutedIds.orEmpty(),
                                                blockedUids = privateUser?.blockedUids.orEmpty(),
                                                onSelectConversation = { mainViewModel.openConversation(it) },
                                                onOpenDirectChat = { mainViewModel.openDirectChat(it) },
                                                onCreateGroup = { n, d, m -> mainViewModel.createGroup(n, d, m) },
                                                onJoinGroupByCode = { mainViewModel.joinGroupByCode(it) },
                                                onOpenGlobalSearch = { showGlobalSearch = true },
                                                onOpenAiAssistant = { showAiSheet = true },
                                            )
                                        }
                                    }
                                }

                                NavTab.CALLS -> CenteredAdaptivePane(isExpanded) {
                                    CallsScreen(
                                        callsState = callsState,
                                        allUsers = allUsers,
                                        currentUserId = currentUserId,
                                        onStartCall = { peer, callType -> mainViewModel.startCallWithUser(peer, callType) },
                                    )
                                }

                                NavTab.STATUS -> CenteredAdaptivePane(isExpanded) {
                                    StatusScreen(
                                        statusesState = statusesState,
                                        currentUserId = currentUserId,
                                        onCreateTextStatus = { txt, bg, aud -> mainViewModel.createTextStatus(txt, bg, aud) },
                                        onCreateMediaStatus = { uri, cap, aud, isVid ->
                                            mainViewModel.createMediaStatus(context, uri, cap, aud, isVid)
                                        },
                                        onMarkViewed = { mainViewModel.markStatusViewed(it) },
                                        onReactStatus = { story, emoji -> mainViewModel.reactToStatus(story, emoji) },
                                        onDeleteStatus = { mainViewModel.deleteStatus(it) },
                                    )
                                }

                                NavTab.CHANNELS -> CenteredAdaptivePane(isExpanded) {
                                    ChannelsScreen(
                                        channelsState = channelsState,
                                        activeChannelId = activeChannelId,
                                        postsState = activeChannelPostsState,
                                        isSubscribed = activeChannelSubscribed,
                                        currentUserId = currentUserId,
                                        onSelectChannel = { mainViewModel.openChannel(it) },
                                        onCreateChannel = { n, d, pub -> mainViewModel.createChannel(n, d, pub) },
                                        onJoinChannelByCode = { mainViewModel.joinChannelByCode(it) },
                                        onToggleSubscribe = { ch, sub -> mainViewModel.toggleChannelSubscribe(ch, sub) },
                                        onCreatePost = { chId, txt, uri -> mainViewModel.createChannelPost(context, chId, txt, uri) },
                                        onReactPost = { chId, post, emoji -> mainViewModel.toggleChannelPostReaction(chId, post, emoji) },
                                        onPinPost = { chId, post -> mainViewModel.toggleChannelPostPin(chId, post) },
                                        onDeletePost = { chId, postId -> mainViewModel.deleteChannelPost(chId, postId) },
                                        onShowToast = { mainViewModel.showToast(it) },
                                    )
                                }

                                NavTab.CONTACTS -> CenteredAdaptivePane(isExpanded) {
                                    ContactsScreen(
                                        contactsState = contactsState,
                                        publicUsersState = publicUsersState,
                                        blockedUids = privateUser?.blockedUids.orEmpty(),
                                        currentUserId = currentUserId,
                                        onAddContact = { mainViewModel.addContact(it) },
                                        onRemoveContact = { mainViewModel.removeContact(it) },
                                        onOpenChat = { mainViewModel.openDirectChat(it) },
                                        onStartCall = { peer, callType -> mainViewModel.startCallWithUser(peer, callType) },
                                        onToggleBlock = { mainViewModel.toggleBlockUser(it) },
                                        onSubmitReport = { t, id, r -> mainViewModel.submitReport(t, id, r) },
                                    )
                                }

                                NavTab.PROFILE -> CenteredAdaptivePane(isExpanded) {
                                    ProfileScreen(
                                        privateUserState = privateUserState,
                                        publicUser = myPublicUser,
                                        myKeys = myKeys,
                                        conversations = conversations,
                                        onUpdateProfile = { name, uname, bio, uri ->
                                            mainViewModel.updateProfile(context, name, uname, bio, uri)
                                        },
                                        onSetPresence = { mainViewModel.setPresence(it) },
                                        onOpenStarredConversation = { mainViewModel.openConversation(it) },
                                        onShowToast = { mainViewModel.showToast(it) },
                                    )
                                }

                                NavTab.SETTINGS -> CenteredAdaptivePane(isExpanded) {
                                    SettingsScreen(
                                        privateUser = privateUser,
                                        allUsers = allUsers,
                                        onUpdateAppearance = { mainViewModel.updateAppearance(it) },
                                        onUpdatePrivacy = { mainViewModel.updatePrivacy(it) },
                                        onUpdateNotifications = { mainViewModel.updateNotifications(it) },
                                        onBackupKey = { mainViewModel.backupEncryptionKey(it) },
                                        onRestoreKey = { mainViewModel.restoreEncryptionKey(context, it) },
                                        onUnblockUser = { mainViewModel.toggleBlockUser(it) },
                                        onShowToast = { mainViewModel.showToast(it) },
                                        onSignOut = onSignOut,
                                        onDeleteAccount = {
                                            mainViewModel.deleteAccountAndData(onDone = onSignOut)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Full-screen Active Call Overlay
            if (activeCall != null) {
                val signalsFlow = remember(activeCall.id) {
                    mainViewModel.observeCallSignals(activeCall.id)
                }
                CallOverlayView(
                    call = activeCall,
                    currentUserId = currentUserId,
                    allUsers = allUsers,
                    signalsFlow = signalsFlow,
                    onSendSignal = { toUid, type, sdp, sdpMid, sdpMLineIndex, candidate ->
                        mainViewModel.sendCallSignal(
                            callId = activeCall.id,
                            toUid = toUid,
                            type = type,
                            sdp = sdp,
                            sdpMid = sdpMid,
                            sdpMLineIndex = sdpMLineIndex,
                            candidate = candidate,
                        )
                    },
                    onDeleteSignal = { signalId ->
                        mainViewModel.deleteCallSignal(activeCall.id, signalId)
                    },
                    onAccept = { mainViewModel.answerCall(activeCall.id) },
                    onEnd = { wasConnected, duration ->
                        mainViewModel.endOrRejectCall(activeCall.id, wasConnected, duration)
                    },
                )
            }

            // Toast Notification Banner
            ToastBannerOverlay(
                toasts = toasts,
                onDismiss = { mainViewModel.dismissToast(it) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
            )
        }
    }

    if (showGlobalSearch) {
        GlobalSearchDialog(
            query = globalSearchQuery,
            onQueryChange = { globalSearchQuery = it },
            hits = remember(globalSearchQuery, conversations) { mainViewModel.searchGlobal(globalSearchQuery) },
            onSelectConversation = { convId -> mainViewModel.openConversation(convId) },
            onDismiss = { showGlobalSearch = false },
        )
    }

    if (showAiSheet) {
        AiAssistantSheet(
            aiViewModel = aiViewModel,
            hasActiveChat = activeConversation != null,
            onInsertIntoChat = { text ->
                val conv = activeConversation
                chatDetailViewModel.updateDraft(text, conv?.id)
                showAiSheet = false
                if (conv != null) mainViewModel.selectTab(NavTab.CHATS)
            },
            onSendGeneratedImageToChat = { bitmap ->
                val conv = activeConversation
                val meName = privateUser?.displayName ?: "Member"
                if (conv != null) {
                    chatDetailViewModel.sendGeneratedBitmap(bitmap, conv, meName, myKeys, usersById)
                    showAiSheet = false
                    mainViewModel.selectTab(NavTab.CHATS)
                }
            },
            onDismiss = { showAiSheet = false },
        )
    }
}

@Composable
private fun ChatDetailPane(
    conv: com.example.data.model.Conversation,
    allConversations: List<com.example.data.model.Conversation>,
    allUsers: List<com.example.data.model.PublicUser>,
    usersById: Map<String, com.example.data.model.PublicUser>,
    privateUser: com.example.data.model.PrivateUser?,
    myKeys: com.example.util.UserIdentityKeys?,
    currentUserId: String,
    showBackButton: Boolean,
    mainViewModel: MainViewModel,
    chatDetailViewModel: ChatDetailViewModel,
    aiViewModel: AiViewModel,
    onOpenAiSheet: () -> Unit,
) {
    ChatDetailScreen(
        conversation = conv,
        allConversations = allConversations,
        allUsers = allUsers,
        privateUser = privateUser,
        myKeys = myKeys,
        currentUserId = currentUserId,
        chatViewModel = chatDetailViewModel,
        showBackButton = showBackButton,
        onBack = { mainViewModel.openConversation(null) },
        onStartCall = { callType ->
            if (conv.group) {
                mainViewModel.startGroupCall(conv, callType)
            } else {
                val peerUid = conv.participants.firstOrNull { it != currentUserId }
                val peer = peerUid?.let { usersById[it] }
                if (peer != null) mainViewModel.startCallWithUser(peer, callType, conv.id)
            }
        },
        onToggleMute = { mainViewModel.toggleMuteConversation(conv.id) },
        onToggleBlockPeer = { uid -> mainViewModel.toggleBlockUser(uid) },
        onToggleStar = { msgId -> mainViewModel.toggleStarMessage(conv.id, msgId) },
        onForwardMessage = { msg, target -> mainViewModel.forwardMessageToConversation(msg, target) },
        onSubmitReport = { t, id, r -> mainViewModel.submitReport(t, id, r) },
        onOpenAiAssistant = onOpenAiSheet,
        onAnalyzeBitmapWithAi = { bmp ->
            aiViewModel.analyzePhotoAndOpen(bmp, "Analyze this chat image cleanly and highlight key details.")
            onOpenAiSheet()
        },
        onPolishDraft = { draft, instruction -> aiViewModel.polishDraftQuick(draft, instruction) },
        onOpenContactChat = { uid -> mainViewModel.openDirectChat(uid) },
        onShowToast = { msg -> mainViewModel.showToast(msg) },
    )
}

@Composable
private fun CompactUtilityTopBar(
    meName: String,
    mePhoto: String?,
    activeTab: NavTab,
    onOpenSearch: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    GlassSurface(
        shape = RoundedCornerShape(20.dp),
        elevated = false,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenProfile)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("top_profile_button"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(name = meName, photoUrl = mePhoto, size = 34.dp, status = "online")
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Simple Chat",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onOpenSearch, modifier = Modifier.testTag("top_search_button")) {
                Icon(Icons.Rounded.Search, contentDescription = "Global search", tint = palette.textSecondary)
            }
            IconButton(onClick = onOpenAi, modifier = Modifier.testTag("top_ai_button")) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = "Simple Chat Intelligence", tint = palette.accent)
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("top_settings_button")) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = if (activeTab == NavTab.SETTINGS) palette.accent else palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun MobileBottomNavBar(
    activeTab: NavTab,
    unreadCount: Int,
    onSelectTab: (NavTab) -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val items: List<Triple<NavTab, ImageVector, String>> = listOf(
        Triple(NavTab.CHATS, Icons.Rounded.ChatBubble, "Chats"),
        Triple(NavTab.CALLS, Icons.Rounded.Call, "Calls"),
        Triple(NavTab.STATUS, Icons.Rounded.AutoStories, "Status"),
        Triple(NavTab.CHANNELS, Icons.Rounded.Campaign, "Channels"),
        Triple(NavTab.CONTACTS, Icons.Rounded.Contacts, "Contacts"),
    )

    GlassSurface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        elevated = true,
        modifier = Modifier.fillMaxWidth(),
    ) {
        NavigationBar(
            containerColor = Color.Transparent,
            contentColor = palette.textPrimary,
            tonalElevation = 0.dp,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            items.forEach { (tab, icon, label) ->
                NavigationBarItem(
                    selected = activeTab == tab,
                    onClick = { onSelectTab(tab) },
                    icon = {
                        if (tab == NavTab.CHATS && unreadCount > 0) {
                            BadgedBox(badge = { Badge(containerColor = palette.accent, contentColor = palette.accentContrast) { Text(unreadCount.coerceAtMost(99).toString()) } }) {
                                Icon(icon, contentDescription = label)
                            }
                        } else {
                            Icon(icon, contentDescription = label)
                        }
                    },
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = palette.accent,
                        selectedTextColor = palette.accent,
                        indicatorColor = palette.accentSoft,
                        unselectedIconColor = palette.textSecondary,
                        unselectedTextColor = palette.textSecondary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun DesktopNavigationRail(
    activeTab: NavTab,
    unreadCount: Int,
    meName: String,
    mePhoto: String?,
    onSelectTab: (NavTab) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAi: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val railTabs: List<Triple<NavTab, ImageVector, String>> = listOf(
        Triple(NavTab.CHATS, Icons.Rounded.ChatBubble, "Chats"),
        Triple(NavTab.CALLS, Icons.Rounded.Call, "Calls"),
        Triple(NavTab.STATUS, Icons.Rounded.AutoStories, "Status"),
        Triple(NavTab.CHANNELS, Icons.Rounded.Campaign, "Channels"),
        Triple(NavTab.CONTACTS, Icons.Rounded.Contacts, "Contacts"),
        Triple(NavTab.PROFILE, Icons.Rounded.Person, "Profile"),
        Triple(NavTab.SETTINGS, Icons.Rounded.Settings, "Settings"),
    )

    NavigationRail(
        containerColor = palette.glassSurface,
        contentColor = palette.textPrimary,
        header = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
            ) {
                Box(modifier = Modifier.clickable { onSelectTab(NavTab.PROFILE) }) {
                    UserAvatar(meName, mePhoto, size = 38.dp, status = "online")
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search", tint = palette.textSecondary)
                }
                IconButton(onClick = onOpenAi) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "AI Assistant", tint = palette.accent)
                }
            }
        },
    ) {
        railTabs.forEach { (tab, icon, label) ->
            NavigationRailItem(
                selected = activeTab == tab,
                onClick = { onSelectTab(tab) },
                icon = {
                    if (tab == NavTab.CHATS && unreadCount > 0) {
                        BadgedBox(badge = { Badge(containerColor = palette.accent, contentColor = palette.accentContrast) { Text(unreadCount.coerceAtMost(99).toString()) } }) {
                            Icon(icon, contentDescription = label)
                        }
                    } else {
                        Icon(icon, contentDescription = label)
                    }
                },
                label = { Text(label, maxLines = 1) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = palette.accent,
                    selectedTextColor = palette.accent,
                    indicatorColor = palette.accentSoft,
                    unselectedIconColor = palette.textSecondary,
                    unselectedTextColor = palette.textSecondary,
                ),
            )
        }
    }
}

@Composable
private fun CenteredAdaptivePane(
    isExpanded: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isExpanded) Modifier.widthIn(max = 780.dp) else Modifier),
        ) {
            content()
        }
    }
}

@Composable
private fun EditorialEmptyChatPane() {
    val palette = LocalSimpleChatPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.accentSoft,
                border = BorderStroke(1.dp, palette.glassBorder),
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.padding(18.dp).size(32.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text("Select a Conversation", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Every direct chat and group room uses local ECDH P-256 + AES-256-GCM encryption.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }
    }
}

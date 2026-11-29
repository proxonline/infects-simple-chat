package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.PrivateUser
import com.example.data.model.PublicUser
import com.example.data.model.UiState
import com.example.ui.components.ForwardMessageDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.GroupInfoSheet
import com.example.ui.components.MediaLightboxDialog
import com.example.ui.components.MessageBubbleItem
import com.example.ui.components.MessageComposerBar
import com.example.ui.components.ReportDialog
import com.example.ui.components.UserAvatar
import com.example.ui.components.VideoLightboxDialog
import com.example.ui.components.glassTextFieldColors
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.ui.viewmodel.ChatDetailViewModel
import com.example.util.Formatters
import com.example.util.MediaHelper
import com.example.util.UserIdentityKeys
import com.example.util.resolveFirestore
import kotlinx.coroutines.launch

@Composable
fun ChatDetailScreen(
    conversation: Conversation,
    allConversations: List<Conversation>,
    allUsers: List<PublicUser>,
    privateUser: PrivateUser?,
    myKeys: UserIdentityKeys?,
    currentUserId: String,
    chatViewModel: ChatDetailViewModel,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onStartCall: (String) -> Unit,
    onToggleMute: () -> Unit,
    onToggleBlockPeer: (String) -> Unit,
    onToggleStar: (String) -> Unit,
    onForwardMessage: (ChatMessage, Conversation) -> Unit,
    onSubmitReport: (String, String, String) -> Unit,
    onOpenAiAssistant: () -> Unit,
    onAnalyzeBitmapWithAi: (android.graphics.Bitmap) -> Unit,
    onPolishDraft: suspend (String, String) -> Result<String>,
    onOpenContactChat: (String) -> Unit,
    onShowToast: (String) -> Unit,
) {
    if (showBackButton) {
        BackHandler { onBack() }
    }

    val palette = LocalSimpleChatPalette.current
    val context = LocalContext.current

    LaunchedEffect(conversation.id) {
        chatViewModel.bindConversation(conversation.id)
    }

    val rawState by chatViewModel.rawMessagesState.collectAsStateWithLifecycle()
    val draftText by chatViewModel.draftText.collectAsStateWithLifecycle()
    val replyTo by chatViewModel.replyToMessage.collectAsStateWithLifecycle()
    val editingMsg by chatViewModel.editingMessage.collectAsStateWithLifecycle()
    val selectedEffect by chatViewModel.selectedEffect.collectAsStateWithLifecycle()
    val isSpoiler by chatViewModel.isSpoiler.collectAsStateWithLifecycle()
    val sending by chatViewModel.sending.collectAsStateWithLifecycle()
    val errorBanner by chatViewModel.errorBanner.collectAsStateWithLifecycle()

    val usersById = remember(allUsers) { allUsers.associateBy { it.uid } }
    val peer = remember(conversation, usersById) {
        if (conversation.group) null
        else {
            val peerId = conversation.participants.firstOrNull { it != currentUserId } ?: currentUserId
            usersById[peerId]
        }
    }

    val title = if (conversation.group) {
        conversation.groupName.orEmpty().ifBlank { "Group Chat" }
    } else {
        peer?.displayName ?: "Direct Chat"
    }

    val now = System.currentTimeMillis()
    val typingNames = conversation.typingUsers
        .filter { (uid, ts) -> uid != currentUserId && now - ts < 6000L }
        .keys
        .mapNotNull { usersById[it]?.displayName }

    val subtitle = when {
        typingNames.isNotEmpty() -> "${typingNames.joinToString(", ")} typing…"
        conversation.group -> "${conversation.participants.size} members • E2EE"
        peer != null -> Formatters.formatLastSeen(peer.status, peer.lastSeen)
        else -> "End-to-End Encrypted"
    }

    val appearance = privateUser?.settings?.appearance
    val readReceiptsEnabled = privateUser?.settings?.privacy?.readReceipts ?: true
    val starredIds = remember(privateUser?.starredMessageRefs) {
        privateUser?.starredMessageRefs
            ?.filter { it.conversationId == conversation.id }
            ?.map { it.messageId }
            ?.toSet()
            ?: emptySet()
    }

    val decryptedMessages = remember(rawState, conversation, myKeys, usersById) {
        val raw = (rawState as? UiState.Success)?.data.orEmpty()
        chatViewModel.decryptMessages(raw, conversation, myKeys, usersById)
    }

    LaunchedEffect(decryptedMessages.size, conversation.id) {
        if (decryptedMessages.isNotEmpty()) {
            chatViewModel.markRead(conversation, decryptedMessages, readReceiptsEnabled)
        }
    }

    var showInChatSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showOverflow by remember { mutableStateOf(false) }
    var showGroupSheet by remember { mutableStateOf(false) }
    var forwardingMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var lightboxMedia by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var videoLightbox by remember { mutableStateOf<Triple<String, String?, String?>?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }
    var analyzeMediaUrl by remember { mutableStateOf<String?>(null) }
    val uiScope = rememberCoroutineScope()

    LaunchedEffect(analyzeMediaUrl) {
        val url = analyzeMediaUrl ?: return@LaunchedEffect
        analyzeMediaUrl = null
        val bmp = if (url.startsWith("data:image/")) {
            MediaHelper.decodeDataUrlBitmap(url)
        } else if (url.startsWith("fsmedia://")) {
            val db = resolveFirestore(context)
            val file = MediaHelper.resolveMediaToLocalFile(context, db, url)
            if (file != null) android.graphics.BitmapFactory.decodeFile(file.absolutePath) else null
        } else null
        if (bmp != null) onAnalyzeBitmapWithAi(bmp)
        else onShowToast("Unable to decode photo for AI analysis")
    }

    val filteredMessages = remember(decryptedMessages, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) decryptedMessages
        else decryptedMessages.filter {
            it.text.lowercase().contains(q) || it.senderName.lowercase().contains(q)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(filteredMessages.size) {
        if (filteredMessages.isNotEmpty() && searchQuery.isBlank()) {
            listState.animateScrollToItem(filteredMessages.lastIndex)
        }
    }

    val myRole = conversation.participantRoles[currentUserId] ?: "member"
    val canSendInGroup = !conversation.group || conversation.whoCanSend != "admins" || myRole in listOf("owner", "admin")

    Column(modifier = Modifier.fillMaxSize()) {
        // Frosted Glass Chat Header (applies statusBarsPadding cleanly when shown edge-to-edge on compact screens)
        GlassSurface(
            shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
            elevated = true,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (showBackButton) Modifier.statusBarsPadding() else Modifier),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showBackButton) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to chats",
                                tint = palette.textPrimary,
                            )
                        }
                    } else {
                        Spacer(Modifier.width(8.dp))
                    }
                    UserAvatar(
                        name = title,
                        photoUrl = if (conversation.group) conversation.groupPhotoURL else peer?.photoURL,
                        size = 40.dp,
                        status = if (conversation.group) null else peer?.status,
                        isGroup = conversation.group,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = conversation.group) { showGroupSheet = true },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(5.dp))
                            Icon(Icons.Rounded.Lock, contentDescription = "Encrypted", tint = palette.accent, modifier = Modifier.size(13.dp))
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (typingNames.isNotEmpty()) palette.accent else palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { onStartCall("audio") }, modifier = Modifier.testTag("chat_audio_call_button")) {
                        Icon(Icons.Rounded.Call, contentDescription = "Voice call", tint = palette.textPrimary)
                    }
                    IconButton(onClick = { onStartCall("video") }, modifier = Modifier.testTag("chat_video_call_button")) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "Video call", tint = palette.textPrimary)
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Chat options", tint = palette.textPrimary)
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accent) },
                                text = { Text("Ask Simple Chat AI") },
                                onClick = { showOverflow = false; onOpenAiAssistant() },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                text = { Text("Search in Chat") },
                                onClick = { showOverflow = false; showInChatSearch = !showInChatSearch },
                            )
                            if (conversation.group) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                    text = { Text("Group Info & Members") },
                                    onClick = { showOverflow = false; showGroupSheet = true },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (conversation.id in privateUser?.mutedIds.orEmpty()) "Unmute" else "Mute") },
                                onClick = { showOverflow = false; onToggleMute() },
                            )
                            if (!conversation.group && peer != null) {
                                val blocked = peer.uid in privateUser?.blockedUids.orEmpty()
                                DropdownMenuItem(
                                    text = { Text(if (blocked) "Unblock ${peer.displayName}" else "Block ${peer.displayName}") },
                                    onClick = { showOverflow = false; onToggleBlockPeer(peer.uid) },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Report", color = MaterialTheme.colorScheme.error) },
                                onClick = { showOverflow = false; showReportDialog = true },
                            )
                        }
                    }
                }

                if (showInChatSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search messages…") },
                        trailingIcon = {
                            IconButton(onClick = { searchQuery = ""; showInChatSearch = false }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close search")
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = glassTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                if (!conversation.pinnedMessageText.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.accentSoft)
                            .clickable {
                                val targetId = conversation.pinnedMessageId
                                val pinIdx = if (!targetId.isNullOrBlank()) {
                                    filteredMessages.indexOfFirst { it.id == targetId }
                                } else -1
                                if (pinIdx >= 0) {
                                    uiScope.launch { listState.animateScrollToItem(pinIdx) }
                                } else {
                                    onShowToast("Pinned message is outside current filter")
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PushPin, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Pinned: ${conversation.pinnedMessageText}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (!errorBanner.isNullOrBlank()) {
                    Text(
                        text = errorBanner.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // Messages Timeline
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (rawState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accent)
                }
                is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = (rawState as UiState.Error).message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                is UiState.Success -> {
                    if (filteredMessages.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            GlassCard(cornerRadius = 20.dp) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent)
                                    Spacer(Modifier.height(6.dp))
                                    Text("Messages are end-to-end encrypted.", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                    Text("Say hello to start the thread.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                        ) {
                            itemsIndexed(filteredMessages, key = { _, m -> m.id }) { idx, msg ->
                                val prevDate = if (idx > 0) Formatters.formatDateSeparator(filteredMessages[idx - 1].createdAt) else null
                                val curDate = Formatters.formatDateSeparator(msg.createdAt)
                                if (prevDate != curDate) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        GlassSurface(shape = RoundedCornerShape(999.dp)) {
                                            Text(
                                                text = curDate,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.textSecondary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }

                                MessageBubbleItem(
                                    message = msg,
                                    isMine = msg.senderId == currentUserId,
                                    isGroup = conversation.group,
                                    isStarred = msg.id in starredIds,
                                    bubbleStyle = appearance?.bubbleStyle ?: "rounded",
                                    compact = appearance?.density == "compact",
                                    reducedMotion = appearance?.reducedMotion ?: false,
                                    currentUserId = currentUserId,
                                    onReply = { chatViewModel.setReply(it) },
                                    onEdit = { chatViewModel.startEdit(it) },
                                    onForward = { forwardingMsg = it },
                                    onReact = { m, emoji -> chatViewModel.toggleReaction(conversation.id, m, emoji) },
                                    onVotePoll = { m, optId -> chatViewModel.voteInPoll(conversation.id, m, optId) },
                                    onPin = { m -> chatViewModel.togglePin(conversation.id, m) },
                                    onStar = { m -> onToggleStar(m.id) },
                                    onDeleteForMe = { m -> chatViewModel.deleteForMe(conversation.id, m.id) },
                                    onDeleteForEveryone = { m -> chatViewModel.deleteForEveryone(conversation.id, m.id) },
                                    onOpenImageLightbox = { url, cap -> lightboxMedia = url to cap },
                                    onOpenVideoLightbox = { url, cap, mime -> videoLightbox = Triple(url, cap, mime) },
                                    onAnalyzeImageWithAi = { url -> analyzeMediaUrl = url },
                                    onOpenContactChat = onOpenContactChat,
                                )
                            }
                            item { Spacer(Modifier.height(8.dp)) }
                        }
                    }
                }
            }
        }

        // Composer or Admin-Only Notice
        if (canSendInGroup) {
            val myName = privateUser?.displayName ?: "Member"
            val groupMembers = remember(conversation.participants, usersById) {
                conversation.participants.mapNotNull { usersById[it] }
            }
            MessageComposerBar(
                draftText = draftText,
                replyTo = replyTo,
                editingMsg = editingMsg,
                selectedEffect = selectedEffect,
                isSpoiler = isSpoiler,
                sending = sending,
                isGroup = conversation.group,
                groupMembers = groupMembers,
                allUsers = allUsers.filter { it.uid != currentUserId },
                onDraftChange = { chatViewModel.updateDraft(it, conversation.id) },
                onClearReplyOrEdit = {
                    chatViewModel.setReply(null)
                    chatViewModel.startEdit(null)
                },
                onToggleEffect = { chatViewModel.setEffect(it) },
                onToggleSpoiler = { chatViewModel.toggleSpoiler() },
                onSendText = {
                    chatViewModel.sendTextOrEdit(conversation, myName, myKeys, usersById)
                },
                onSendMediaUri = { uri, isImg ->
                    chatViewModel.sendPickedMedia(context, uri, isImg, conversation, myName, myKeys, usersById)
                },
                onSendVoiceNote = { file, secs ->
                    chatViewModel.sendVoiceNote(file, secs, conversation, myName, myKeys, usersById)
                },
                onSendSticker = { st ->
                    chatViewModel.sendSticker(st, conversation, myName, myKeys, usersById)
                },
                onSendGifPreset = { gif ->
                    chatViewModel.sendGifPreset(gif, conversation, myName, myKeys, usersById)
                },
                onSendPoll = { q, opts, multi ->
                    chatViewModel.sendPoll(q, opts, multi, conversation, myName, myKeys, usersById)
                },
                onSendLocation = { lat, lng, lbl ->
                    chatViewModel.sendLocation(lat, lng, lbl, conversation, myName, myKeys, usersById)
                },
                onSendContact = { contact ->
                    chatViewModel.sendSharedContact(contact, conversation, myName, myKeys, usersById)
                },
                onPolishDraft = onPolishDraft,
                onErrorToast = onShowToast,
            )
        } else {
            GlassSurface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                Text(
                    text = "Only group admins can send messages in this conversation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    if (showGroupSheet && conversation.group) {
        GroupInfoSheet(
            conv = conversation,
            currentUserId = currentUserId,
            allUsers = allUsers,
            onUpdateInfo = { n, d, uri -> chatViewModel.updateGroupInfo(context, conversation.id, n, d, uri) },
            onUpdatePermissions = { s, e, eph -> chatViewModel.updateGroupPermissions(conversation.id, s, e, eph) },
            onAddMember = { u -> chatViewModel.addMember(conversation, u, myKeys, usersById) },
            onRemoveMember = { uid -> chatViewModel.removeMember(conversation, uid) },
            onChangeRole = { uid, role -> chatViewModel.changeRole(conversation, uid, role) },
            onLeaveGroup = {
                showGroupSheet = false
                chatViewModel.leaveGroup(conversation, onBack)
            },
            onCopyToast = onShowToast,
            onDismiss = { showGroupSheet = false },
        )
    }

    if (forwardingMsg != null) {
        ForwardMessageDialog(
            conversations = allConversations.filter { it.id != conversation.id },
            currentUserId = currentUserId,
            usersById = usersById,
            onSelectConversation = { target -> onForwardMessage(forwardingMsg!!, target) },
            onDismiss = { forwardingMsg = null },
        )
    }

    if (lightboxMedia != null) {
        MediaLightboxDialog(
            mediaUrl = lightboxMedia!!.first,
            caption = lightboxMedia!!.second,
            onAnalyzeWithAi = {
                val url = lightboxMedia!!.first
                lightboxMedia = null
                analyzeMediaUrl = url
            },
            onDismiss = { lightboxMedia = null },
        )
    }

    if (videoLightbox != null) {
        VideoLightboxDialog(
            mediaUrl = videoLightbox!!.first,
            caption = videoLightbox!!.second,
            mimeType = videoLightbox!!.third,
            onDismiss = { videoLightbox = null },
        )
    }

    if (showReportDialog) {
        ReportDialog(
            targetName = title,
            onSubmit = { reason ->
                showReportDialog = false
                onSubmitReport(if (conversation.group) "group" else "user", peer?.uid ?: conversation.id, reason)
            },
            onDismiss = { showReportDialog = false },
        )
    }
}

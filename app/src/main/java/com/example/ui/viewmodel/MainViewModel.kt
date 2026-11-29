package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.AppearanceSettings
import com.example.data.model.CallSession
import com.example.data.model.CallSignal
import com.example.data.model.Channel
import com.example.data.model.ChannelPost
import com.example.data.model.ChatMessage
import com.example.data.model.ContactEntry
import com.example.data.model.Conversation
import com.example.data.model.GlobalSearchHit
import com.example.data.model.NavTab
import com.example.data.model.NotificationSettings
import com.example.data.model.PrivacySettings
import com.example.data.model.PrivateUser
import com.example.data.model.PublicUser
import com.example.data.model.StarredMessageRef
import com.example.data.model.StatusStory
import com.example.data.model.ToastMessage
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.data.repository.AuthRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.SocialRepository
import com.example.util.CryptoManager
import com.example.util.MediaHelper
import com.example.util.UserIdentityKeys
import com.example.util.extractFriendlyError
import com.example.util.resolveFirestore
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class MainViewModel(
    private val db: FirebaseFirestore,
    private val authRepo: AuthRepository,
    private val chatRepo: ChatRepository,
    private val socialRepo: SocialRepository,
    val currentUserId: String,
) : ViewModel() {

    private val _bootstrapReady = MutableStateFlow(false)
    val bootstrapReady: StateFlow<Boolean> = _bootstrapReady.asStateFlow()

    private val _bootstrapError = MutableStateFlow<String?>(null)
    val bootstrapError: StateFlow<String?> = _bootstrapError.asStateFlow()

    private val _myKeys = MutableStateFlow<UserIdentityKeys?>(null)
    val myKeys: StateFlow<UserIdentityKeys?> = _myKeys.asStateFlow()

    private val _activeTab = MutableStateFlow(NavTab.CHATS)
    val activeTab: StateFlow<NavTab> = _activeTab.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _activeChannelId = MutableStateFlow<String?>(null)
    val activeChannelId: StateFlow<String?> = _activeChannelId.asStateFlow()

    private val _activeCallId = MutableStateFlow<String?>(null)
    val activeCallId: StateFlow<String?> = _activeCallId.asStateFlow()

    private val _toasts = MutableStateFlow<List<ToastMessage>>(emptyList())
    val toasts: StateFlow<List<ToastMessage>> = _toasts.asStateFlow()

    val publicUsersState: StateFlow<UiState<List<PublicUser>>> = authRepo.observePublicUsers(currentUserId)
        .toUiState("Failed to load directory")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val privateUserState: StateFlow<UiState<PrivateUser?>> = authRepo.observePrivateUser(currentUserId)
        .toUiState("Failed to load account settings")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val subscribedPrivateChannelsFlow: Flow<List<Channel>> = privateUserState
        .map { (it as? UiState.Success)?.data?.subscribedChannelIds.orEmpty().distinct() }
        .flatMapLatest { ids ->
            kotlinx.coroutines.flow.flow {
                if (ids.isEmpty()) {
                    emit(emptyList())
                } else {
                    emit(ids.mapNotNull { socialRepo.fetchChannelById(it) })
                }
            }
        }

    val conversationsState: StateFlow<UiState<List<Conversation>>> = chatRepo.observeConversations(currentUserId)
        .toUiState("Failed to load conversations")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val contactsState: StateFlow<UiState<List<ContactEntry>>> = socialRepo.observeContacts(currentUserId)
        .toUiState("Failed to load contacts")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val statusesState: StateFlow<UiState<List<StatusStory>>> = socialRepo.observeStatuses(currentUserId)
        .toUiState("Failed to load statuses")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val channelsState: StateFlow<UiState<List<Channel>>> = combine(
        socialRepo.observePublicChannels(currentUserId),
        socialRepo.observeOwnedChannels(currentUserId),
        subscribedPrivateChannelsFlow,
    ) { pubList, ownedList, subPrivList ->
        (ownedList + subPrivList + pubList).distinctBy { it.id }
    }
        .toUiState("Failed to load channels")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val callsState: StateFlow<UiState<List<CallSession>>> = socialRepo.observeCalls(currentUserId)
        .toUiState("Failed to load calls")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeChannelPostsState: StateFlow<UiState<List<ChannelPost>>> = _activeChannelId
        .flatMapLatest { channelId ->
            if (channelId.isNullOrBlank()) flowOf(emptyList())
            else socialRepo.observeChannelPosts(channelId, currentUserId)
        }
        .toUiState("Failed to load channel posts")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeChannelSubscribed: StateFlow<Boolean> = _activeChannelId
        .flatMapLatest { channelId ->
            if (channelId.isNullOrBlank()) flowOf(false)
            else socialRepo.observeChannelSubscription(channelId, currentUserId)
        }
        .catch { emit(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    fun bootstrap(appContext: Context) {
        val firebaseUser = Firebase.auth.currentUser ?: return
        if (_bootstrapReady.value) return
        viewModelScope.launch {
            _bootstrapError.value = null
            val res = authRepo.bootstrapAuthenticatedUser(appContext, firebaseUser)
            res.onSuccess { keys ->
                _myKeys.value = keys
                _bootstrapReady.value = true
            }.onFailure { err ->
                _bootstrapError.value = extractFriendlyError(err, "Failed to initialize account.")
            }
        }
    }

    fun selectTab(tab: NavTab) {
        _activeTab.value = tab
    }

    fun openConversation(convId: String?) {
        _activeConversationId.value = convId
        if (convId != null) _activeTab.value = NavTab.CHATS
    }

    fun openChannel(channelId: String?) {
        _activeChannelId.value = channelId
    }

    fun setActiveCall(callId: String?) {
        _activeCallId.value = callId
    }

    fun showToast(title: String, subtitle: String? = null, isError: Boolean = false) {
        val item = ToastMessage(UUID.randomUUID().toString(), title, subtitle, isError)
        _toasts.value = (_toasts.value + item).takeLast(3)
    }

    fun dismissToast(id: String) {
        _toasts.value = _toasts.value.filterNot { it.id == id }
    }

    fun setPresence(status: String) {
        viewModelScope.launch {
            authRepo.updatePresence(status)
        }
    }

    fun openDirectChat(peerUid: String, onOpened: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            chatRepo.getOrCreateDirectConversation(peerUid)
                .onSuccess { convId ->
                    _activeConversationId.value = convId
                    _activeTab.value = NavTab.CHATS
                    onOpened?.invoke(convId)
                }
                .onFailure { showToast("Could not open chat", extractFriendlyError(it, "Try again"), true) }
        }
    }

    fun createGroup(name: String, desc: String, memberUids: List<String>) {
        val usersMap = (publicUsersState.value as? UiState.Success)?.data?.associateBy { it.uid }.orEmpty()
        viewModelScope.launch {
            chatRepo.createGroupConversation(name, desc, memberUids, _myKeys.value, usersMap)
                .onSuccess { convId ->
                    _activeConversationId.value = convId
                    _activeTab.value = NavTab.CHATS
                    showToast("Group created", name)
                }
                .onFailure { showToast("Group creation failed", extractFriendlyError(it, "Try again"), true) }
        }
    }

    fun joinGroupByCode(code: String) {
        val myName = (privateUserState.value as? UiState.Success)?.data?.displayName ?: "Member"
        viewModelScope.launch {
            chatRepo.joinGroupByInviteCode(code, myName)
                .onSuccess { convId ->
                    _activeConversationId.value = convId
                    _activeTab.value = NavTab.CHATS
                    showToast("Joined group")
                }
                .onFailure { showToast("Unable to join", extractFriendlyError(it, "Invalid code"), true) }
        }
    }

    fun updateProfile(
        appContext: Context,
        displayName: String,
        username: String,
        bio: String,
        pickedPhotoUri: Uri?,
    ) {
        val currentPriv = (privateUserState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val photoUrl = if (pickedPhotoUri != null) {
                MediaHelper.compressUriToDataUrl(appContext, pickedPhotoUri)
            } else {
                null
            }
            authRepo.updateProfile(displayName, username, bio, photoUrl, currentPriv.username)
                .onSuccess { showToast("Profile updated") }
                .onFailure { showToast("Update failed", extractFriendlyError(it, "Check inputs"), true) }
        }
    }

    fun updateSettings(settings: UserSettings) {
        viewModelScope.launch {
            authRepo.updateSettings(settings)
                .onFailure { showToast("Settings sync failed", extractFriendlyError(it, "Error"), true) }
        }
    }

    fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
        val current = (privateUserState.value as? UiState.Success)?.data?.settings ?: UserSettings()
        updateSettings(current.copy(appearance = transform(current.appearance)))
    }

    fun updatePrivacy(transform: (PrivacySettings) -> PrivacySettings) {
        val current = (privateUserState.value as? UiState.Success)?.data?.settings ?: UserSettings()
        updateSettings(current.copy(privacy = transform(current.privacy)))
    }

    fun updateNotifications(transform: (NotificationSettings) -> NotificationSettings) {
        val current = (privateUserState.value as? UiState.Success)?.data?.settings ?: UserSettings()
        updateSettings(current.copy(notifications = transform(current.notifications)))
    }

    fun backupEncryptionKey(passphrase: String) {
        val keys = _myKeys.value ?: return
        if (passphrase.length < 6) {
            showToast("Passphrase too short", "Use at least 6 characters", true)
            return
        }
        viewModelScope.launch {
            val backup = CryptoManager.createKeyBackup(keys, passphrase)
            authRepo.saveEncryptedKeyBackup(backup)
                .onSuccess { showToast("E2EE key backed up", "Encrypted with PBKDF2") }
                .onFailure { showToast("Backup failed", extractFriendlyError(it, "Error"), true) }
        }
    }

    fun restoreEncryptionKey(appContext: Context, passphrase: String) {
        val backup = (privateUserState.value as? UiState.Success)?.data?.encryptedKeyBackup
        if (backup == null || backup.wrappedKey.isBlank()) {
            showToast("No key backup found", "Create a backup first", true)
            return
        }
        viewModelScope.launch {
            val restored = CryptoManager.restoreKeyBackup(appContext, currentUserId, backup, passphrase)
            if (restored != null) {
                _myKeys.value = restored
                authRepo.updatePublicIdentityKey(restored)
                showToast("Encryption key restored", "Fingerprint ${restored.fingerprint.take(11)}…")
            } else {
                showToast("Invalid passphrase", "Could not decrypt key backup", true)
            }
        }
    }

    fun toggleStarMessage(convId: String, messageId: String) {
        val current = (privateUserState.value as? UiState.Success)?.data?.starredMessageRefs ?: emptyList()
        val ref = StarredMessageRef(convId, messageId)
        val next = if (ref in current) current - ref else current + ref
        viewModelScope.launch {
            authRepo.updateStarredMessages(next)
                .onSuccess { showToast(if (ref in next) "Message starred" else "Removed from starred") }
        }
    }

    fun toggleMuteConversation(convId: String) {
        val current = (privateUserState.value as? UiState.Success)?.data?.mutedIds ?: emptyList()
        val next = if (convId in current) current - convId else current + convId
        viewModelScope.launch {
            authRepo.updateBlockedAndMuted(mutedIds = next)
                .onSuccess { showToast(if (convId in next) "Muted" else "Unmuted") }
        }
    }

    fun toggleBlockUser(targetUid: String) {
        val current = (privateUserState.value as? UiState.Success)?.data?.blockedUids ?: emptyList()
        val next = if (targetUid in current) current - targetUid else current + targetUid
        viewModelScope.launch {
            authRepo.updateBlockedAndMuted(blockedUids = next)
                .onSuccess { showToast(if (targetUid in next) "User blocked" else "User unblocked") }
        }
    }

    fun addContact(contactUid: String, nickname: String? = null) {
        viewModelScope.launch {
            socialRepo.addContact(contactUid, nickname)
                .onSuccess { showToast("Contact added") }
                .onFailure { showToast("Could not add contact", extractFriendlyError(it, "Error"), true) }
        }
    }

    fun removeContact(contactUid: String) {
        viewModelScope.launch {
            socialRepo.removeContact(contactUid)
                .onSuccess { showToast("Contact removed") }
        }
    }

    fun submitReport(targetType: String, targetId: String, reason: String) {
        viewModelScope.launch {
            chatRepo.submitReport(targetType, targetId, reason)
                .onSuccess { showToast("Report submitted", "Thank you for keeping Simple Chat safe") }
                .onFailure { showToast("Report failed", extractFriendlyError(it, "Error"), true) }
        }
    }

    // --- Statuses ---
    fun createTextStatus(text: String, bgColor: String, audience: String) {
        val me = (privateUserState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            socialRepo.createStatus(
                authorName = me.displayName,
                authorPhotoUrl = me.photoURL,
                mediaType = "text",
                text = text,
                bgColor = bgColor,
                audience = audience,
            )
                .onSuccess { showToast("Status published") }
                .onFailure { showToast("Status failed", extractFriendlyError(it, "Error"), true) }
        }
    }

    fun createMediaStatus(appContext: Context, uri: Uri, caption: String, audience: String, isVideo: Boolean = false) {
        val me = (privateUserState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val mime = appContext.contentResolver.getType(uri).orEmpty()
            val videoDetected = isVideo || mime.startsWith("video/")
            val uploaded = MediaHelper.uploadUriToFirestoreMedia(appContext, db, uri, isImage = !videoDetected)
            uploaded.onSuccess { res ->
                socialRepo.createStatus(
                    authorName = me.displayName,
                    authorPhotoUrl = me.photoURL,
                    mediaType = if (videoDetected) "video" else "image",
                    mediaUrl = res.mediaUrl,
                    caption = caption.ifBlank { null },
                    audience = audience,
                ).onSuccess { showToast(if (videoDetected) "Video status published" else "Photo status published") }
            }.onFailure {
                showToast("Upload failed", extractFriendlyError(it, "Error"), true)
            }
        }
    }

    fun markStatusViewed(storyId: String) {
        viewModelScope.launch { socialRepo.markStatusViewed(storyId) }
    }

    fun reactToStatus(story: StatusStory, emoji: String) {
        viewModelScope.launch { socialRepo.reactToStatus(story, emoji) }
    }

    fun deleteStatus(storyId: String) {
        viewModelScope.launch {
            socialRepo.deleteStatus(storyId).onSuccess { showToast("Status deleted") }
        }
    }

    // --- Channels ---
    fun createChannel(name: String, desc: String, isPublic: Boolean) {
        viewModelScope.launch {
            socialRepo.createChannel(name, desc, isPublic)
                .onSuccess { chId ->
                    _activeChannelId.value = chId
                    showToast("Channel created", name)
                }
                .onFailure { showToast("Channel creation failed", extractFriendlyError(it, "Error"), true) }
        }
    }

    fun joinChannelByCode(code: String) {
        viewModelScope.launch {
            socialRepo.joinChannelByInviteCode(code)
                .onSuccess { chId ->
                    _activeChannelId.value = chId
                    showToast("Joined channel")
                }
                .onFailure { showToast("Unable to join channel", extractFriendlyError(it, "Invalid code"), true) }
        }
    }

    fun toggleChannelSubscribe(channel: Channel, subscribe: Boolean) {
        viewModelScope.launch {
            socialRepo.toggleChannelSubscription(channel, subscribe)
                .onSuccess { showToast(if (subscribe) "Subscribed to ${channel.name}" else "Unsubscribed") }
        }
    }

    fun createChannelPost(appContext: Context, channelId: String, text: String, attachmentUri: Uri? = null) {
        val me = (privateUserState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            var mediaUrl: String? = null
            var mediaType = "text"
            var fileName: String? = null
            if (attachmentUri != null) {
                val mime = appContext.contentResolver.getType(attachmentUri).orEmpty()
                val isImg = mime.startsWith("image/")
                val up = MediaHelper.uploadUriToFirestoreMedia(appContext, db, attachmentUri, isImage = isImg).getOrNull()
                if (up != null) {
                    mediaUrl = up.mediaUrl
                    mediaType = when {
                        up.mimeType.startsWith("image/") -> "image"
                        up.mimeType.startsWith("video/") -> "video"
                        else -> "document"
                    }
                    fileName = up.fileName
                } else {
                    showToast("Attachment upload failed", null, true)
                    return@launch
                }
            }
            socialRepo.createChannelPost(channelId, me.displayName, text, mediaType, mediaUrl, fileName)
                .onFailure { showToast("Post failed", extractFriendlyError(it, "Error"), true) }
        }
    }

    fun toggleChannelPostReaction(channelId: String, post: ChannelPost, emoji: String) {
        viewModelScope.launch { socialRepo.toggleChannelPostReaction(channelId, post, emoji) }
    }

    fun toggleChannelPostPin(channelId: String, post: ChannelPost) {
        viewModelScope.launch { socialRepo.toggleChannelPostPin(channelId, post) }
    }

    fun deleteChannelPost(channelId: String, postId: String) {
        viewModelScope.launch { socialRepo.deleteChannelPost(channelId, postId) }
    }

    // --- Calls ---
    fun startCallWithUser(peer: PublicUser, callType: String, conversationId: String? = null) {
        val me = (privateUserState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            socialRepo.startCall(
                callerName = me.displayName,
                callerPhotoUrl = me.photoURL,
                calleeId = peer.uid,
                calleeName = peer.displayName,
                calleePhotoUrl = peer.photoURL,
                participants = listOf(currentUserId, peer.uid),
                isGroup = false,
                callType = callType,
                conversationId = conversationId,
            ).onSuccess { callId ->
                _activeCallId.value = callId
            }.onFailure {
                showToast("Call failed", extractFriendlyError(it, "Error"), true)
            }
        }
    }

    fun startGroupCall(conv: Conversation, callType: String) {
        val me = (privateUserState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            socialRepo.startCall(
                callerName = me.displayName,
                callerPhotoUrl = me.photoURL,
                calleeId = null,
                calleeName = conv.groupName ?: "Group Call",
                calleePhotoUrl = conv.groupPhotoURL,
                participants = conv.participants,
                isGroup = true,
                callType = callType,
                conversationId = conv.id,
            ).onSuccess { callId ->
                _activeCallId.value = callId
            }.onFailure {
                showToast("Call failed", extractFriendlyError(it, "Error"), true)
            }
        }
    }

    fun answerCall(callId: String) {
        _activeCallId.value = callId
        viewModelScope.launch {
            socialRepo.updateCallStatus(callId, "connected")
        }
    }

    fun endOrRejectCall(callId: String, wasConnected: Boolean, durationSeconds: Long) {
        if (_activeCallId.value == callId) _activeCallId.value = null
        viewModelScope.launch {
            val status = if (wasConnected) "ended" else "rejected"
            socialRepo.updateCallStatus(callId, status, durationSeconds)
        }
    }

    fun observeCallSignals(callId: String): Flow<List<CallSignal>> =
        socialRepo.observeCallSignals(callId, currentUserId)

    suspend fun sendCallSignal(
        callId: String,
        toUid: String,
        type: String,
        sdp: String? = null,
        sdpMid: String? = null,
        sdpMLineIndex: Int? = null,
        candidate: String? = null,
    ) {
        socialRepo.sendCallSignal(callId, toUid, type, sdp, sdpMid, sdpMLineIndex, candidate)
    }

    suspend fun deleteCallSignal(callId: String, signalId: String) {
        socialRepo.deleteCallSignal(callId, signalId)
    }

    fun forwardMessageToConversation(msg: ChatMessage, targetConv: Conversation) {
        val me = (privateUserState.value as? UiState.Success)?.data ?: return
        val usersMap = (publicUsersState.value as? UiState.Success)?.data?.associateBy { it.uid }.orEmpty()
        viewModelScope.launch {
            chatRepo.sendChatMessage(
                conv = targetConv,
                senderName = me.displayName,
                myKeys = _myKeys.value,
                allUsersById = usersMap,
                text = msg.text,
                mediaType = msg.mediaType,
                mediaUrl = msg.mediaUrl,
                fileName = msg.fileName,
                fileSize = msg.fileSize,
                mimeType = msg.mimeType,
                audioDuration = msg.audioDuration,
                stickerId = msg.stickerId,
                stickerLabel = msg.stickerLabel,
                location = msg.location,
                sharedContact = msg.sharedContact,
                forwardedFrom = com.example.data.model.ForwardRef(msg.senderName),
            ).onSuccess {
                showToast("Forwarded to ${targetConv.groupName ?: "chat"}")
            }
        }
    }

    fun searchGlobal(query: String): List<GlobalSearchHit> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val convs = (conversationsState.value as? UiState.Success)?.data.orEmpty()
        val users = (publicUsersState.value as? UiState.Success)?.data?.associateBy { it.uid }.orEmpty()
        return convs.mapNotNull { conv ->
            val title = if (conv.group) {
                conv.groupName.orEmpty().ifBlank { "Group" }
            } else {
                val peerId = conv.participants.firstOrNull { it != currentUserId } ?: currentUserId
                users[peerId]?.displayName ?: "Direct Chat"
            }
            val last = conv.lastMessage.orEmpty()
            if (title.lowercase().contains(q) || last.lowercase().contains(q)) {
                GlobalSearchHit(conv.id, title, last, conv.lastMessageTime ?: conv.updatedAt)
            } else {
                null
            }
        }
    }

    fun deleteAccountAndData(onDone: () -> Unit) {
        val username = (privateUserState.value as? UiState.Success)?.data?.username.orEmpty()
        viewModelScope.launch {
            authRepo.deleteAccountDocuments(username)
            onDone()
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Stream error: ${root.message}", root)
                emit(UiState.Error(extractFriendlyError(root, fallbackError)))
            }

    companion object {
        private const val TAG = "MainVM"
        private const val STOP_TIMEOUT_MS = 5000L

        fun provideFactory(appContext: Context, currentUserId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val db = resolveFirestore(appContext)
                    MainViewModel(
                        db = db,
                        authRepo = AuthRepository(db),
                        chatRepo = ChatRepository(db),
                        socialRepo = SocialRepository(db),
                        currentUserId = currentUserId,
                    )
                }
            }
    }
}

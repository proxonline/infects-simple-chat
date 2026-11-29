package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.LocationData
import com.example.data.model.PollData
import com.example.data.model.PollOption
import com.example.data.model.PublicUser
import com.example.data.model.ReplyRef
import com.example.data.model.SharedContactData
import com.example.data.model.UiState
import com.example.data.repository.ChatRepository
import com.example.util.Formatters
import com.example.util.GifPreset
import com.example.util.LinkPreviewFetcher
import com.example.util.MediaHelper
import com.example.util.StickerItem
import com.example.util.UserIdentityKeys
import com.example.util.extractFriendlyError
import com.example.util.resolveFirestore
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class ChatDetailViewModel(
    private val db: FirebaseFirestore,
    private val chatRepo: ChatRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _selectedConvId = MutableStateFlow<String?>(null)

    private val _draftText = MutableStateFlow("")
    val draftText: StateFlow<String> = _draftText.asStateFlow()

    private val _replyToMessage = MutableStateFlow<ChatMessage?>(null)
    val replyToMessage: StateFlow<ChatMessage?> = _replyToMessage.asStateFlow()

    private val _editingMessage = MutableStateFlow<ChatMessage?>(null)
    val editingMessage: StateFlow<ChatMessage?> = _editingMessage.asStateFlow()

    private val _selectedEffect = MutableStateFlow<String?>(null)
    val selectedEffect: StateFlow<String?> = _selectedEffect.asStateFlow()

    private val _isSpoiler = MutableStateFlow(false)
    val isSpoiler: StateFlow<Boolean> = _isSpoiler.asStateFlow()

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val rawMessagesState: StateFlow<UiState<List<ChatMessage>>> = _selectedConvId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                chatRepo.observeMessages(convId, currentUserId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val fe = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fe == null && error is CancellationException) throw error
                        val root = fe ?: error
                        Log.w(TAG, "Message listener failed", root)
                        emit(UiState.Error(extractFriendlyError(root, "Failed to load messages")))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    fun bindConversation(convId: String?) {
        if (_selectedConvId.value != convId) {
            _selectedConvId.value = convId
            _replyToMessage.value = null
            _editingMessage.value = null
            _selectedEffect.value = null
            _isSpoiler.value = false
            _errorBanner.value = null
        }
    }

    fun updateDraft(text: String, convId: String?) {
        _draftText.value = text
        if (convId != null) {
            viewModelScope.launch {
                chatRepo.setTypingStatus(convId, text.isNotBlank())
            }
        }
    }

    fun setReply(msg: ChatMessage?) {
        _replyToMessage.value = msg
        _editingMessage.value = null
    }

    fun startEdit(msg: ChatMessage?) {
        _editingMessage.value = msg
        _replyToMessage.value = null
        if (msg != null) _draftText.value = msg.text
    }

    fun setEffect(effect: String?) {
        _selectedEffect.value = if (_selectedEffect.value == effect) null else effect
    }

    fun toggleSpoiler() {
        _isSpoiler.value = !_isSpoiler.value
    }

    fun decryptMessages(
        messages: List<ChatMessage>,
        conv: Conversation,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ): List<ChatMessage> {
        val now = System.currentTimeMillis()
        return messages
            .filter { msg ->
                currentUserId !in msg.deletedFor &&
                    (msg.expiresAt == null || msg.expiresAt.toDate().time > now)
            }
            .map { msg ->
                chatRepo.decryptMessageIfNeeded(msg, conv, currentUserId, myKeys, allUsersById)
            }
    }

    fun markRead(conv: Conversation, messages: List<ChatMessage>, sendReceipts: Boolean) {
        viewModelScope.launch {
            chatRepo.markConversationRead(conv, messages, sendReceipts)
        }
    }

    fun sendTextOrEdit(
        conv: Conversation,
        senderName: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ) {
        val content = _draftText.value.trim()
        if (content.isEmpty()) return
        val editing = _editingMessage.value
        if (editing != null) {
            viewModelScope.launch {
                _sending.value = true
                chatRepo.editChatMessage(conv, editing, content, myKeys, allUsersById)
                    .onSuccess {
                        _editingMessage.value = null
                        _draftText.value = ""
                    }
                    .onFailure { _errorBanner.value = extractFriendlyError(it, "Edit failed") }
                _sending.value = false
            }
            return
        }

        val reply = _replyToMessage.value?.let {
            ReplyRef(
                id = it.id,
                senderId = it.senderId,
                senderName = it.senderName,
                previewText = it.text.ifBlank { "[${it.mediaType}]" }.take(120),
            )
        }
        val eff = _selectedEffect.value
        val spoil = _isSpoiler.value

        _draftText.value = ""
        _replyToMessage.value = null
        _selectedEffect.value = null
        _isSpoiler.value = false

        viewModelScope.launch {
            _sending.value = true
            chatRepo.setTypingStatus(conv.id, false)
            val firstUrl = Formatters.extractFirstUrl(content)
            val linkPreview = if (firstUrl != null) LinkPreviewFetcher.fetchPreview(firstUrl) else null
            chatRepo.sendChatMessage(
                conv = conv,
                senderName = senderName,
                myKeys = myKeys,
                allUsersById = allUsersById,
                text = content,
                mediaType = if (linkPreview != null) "link" else "text",
                effect = eff,
                spoiler = spoil,
                linkPreview = linkPreview,
                replyTo = reply,
            ).onFailure { _errorBanner.value = extractFriendlyError(it, "Message failed") }
            _sending.value = false
        }
    }

    fun sendPickedMedia(
        context: Context,
        uri: Uri,
        isImage: Boolean,
        conv: Conversation,
        senderName: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
        caption: String = "",
    ) {
        viewModelScope.launch {
            _sending.value = true
            val res = MediaHelper.uploadUriToFirestoreMedia(context, db, uri, isImage)
            res.onSuccess { up ->
                val mediaType = when {
                    up.mimeType.startsWith("image/") -> "image"
                    up.mimeType.startsWith("video/") -> "video"
                    up.mimeType.startsWith("audio/") -> "audio"
                    else -> "document"
                }
                chatRepo.sendChatMessage(
                    conv = conv,
                    senderName = senderName,
                    myKeys = myKeys,
                    allUsersById = allUsersById,
                    text = caption,
                    mediaType = mediaType,
                    mediaUrl = up.mediaUrl,
                    fileName = up.fileName,
                    fileSize = up.fileSize,
                    mimeType = up.mimeType,
                    spoiler = _isSpoiler.value,
                    effect = _selectedEffect.value,
                ).onFailure { _errorBanner.value = extractFriendlyError(it, "Send failed") }
                _isSpoiler.value = false
                _selectedEffect.value = null
            }.onFailure {
                _errorBanner.value = extractFriendlyError(it, "Upload failed")
            }
            _sending.value = false
        }
    }

    fun sendGeneratedBitmap(
        bitmap: android.graphics.Bitmap,
        conv: Conversation,
        senderName: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ) {
        viewModelScope.launch {
            _sending.value = true
            val bytes = MediaHelper.compressBitmapToJpegBytes(bitmap, 1280, 86)
            MediaHelper.uploadBytesToFirestoreMedia(
                db = db,
                bytes = bytes,
                fileName = "studio_${System.currentTimeMillis()}.jpg",
                mimeType = "image/jpeg",
            ).onSuccess { up ->
                chatRepo.sendChatMessage(
                    conv = conv,
                    senderName = senderName,
                    myKeys = myKeys,
                    allUsersById = allUsersById,
                    text = "Created with Simple Chat Image Studio",
                    mediaType = "image",
                    mediaUrl = up.mediaUrl,
                    fileName = up.fileName,
                    fileSize = up.fileSize,
                    mimeType = up.mimeType,
                ).onFailure { _errorBanner.value = extractFriendlyError(it, "Send failed") }
            }.onFailure {
                _errorBanner.value = extractFriendlyError(it, "Image upload failed")
            }
            _sending.value = false
        }
    }

    fun sendVoiceNote(
        audioFile: File,
        durationSeconds: Long,
        conv: Conversation,
        senderName: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ) {
        viewModelScope.launch {
            _sending.value = true
            val bytes = audioFile.readBytes()
            MediaHelper.uploadBytesToFirestoreMedia(db, bytes, audioFile.name, "audio/mp4")
                .onSuccess { up ->
                    chatRepo.sendChatMessage(
                        conv = conv,
                        senderName = senderName,
                        myKeys = myKeys,
                        allUsersById = allUsersById,
                        text = "",
                        mediaType = "audio",
                        mediaUrl = up.mediaUrl,
                        fileName = up.fileName,
                        fileSize = up.fileSize,
                        mimeType = "audio/mp4",
                        audioDuration = durationSeconds.coerceIn(1L, 3600L),
                    )
                }.onFailure {
                    _errorBanner.value = extractFriendlyError(it, "Voice upload failed")
                }
            _sending.value = false
        }
    }

    fun sendSticker(
        sticker: StickerItem,
        conv: Conversation,
        senderName: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ) {
        viewModelScope.launch {
            chatRepo.sendChatMessage(
                conv = conv,
                senderName = senderName,
                myKeys = myKeys,
                allUsersById = allUsersById,
                text = sticker.subtitle,
                mediaType = "sticker",
                stickerId = sticker.id,
                stickerLabel = sticker.label,
            )
        }
    }

    fun sendGifPreset(
        preset: GifPreset,
        conv: Conversation,
        senderName: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ) {
        viewModelScope.launch {
            chatRepo.sendChatMessage(
                conv = conv,
                senderName = senderName,
                myKeys = myKeys,
                allUsersById = allUsersById,
                text = "${preset.emoji} ${preset.caption}",
                mediaType = "gif",
                stickerId = preset.id,
                stickerLabel = preset.title,
            )
        }
    }

    fun sendPoll(
        question: String,
        options: List<String>,
        allowMultiple: Boolean,
        conv: Conversation,
        senderName: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ) {
        val cleanOptions = options.map { it.trim() }.filter { it.isNotEmpty() }
        if (question.isBlank() || cleanOptions.size < 2) return
        val poll = PollData(
            question = question.trim(),
            options = cleanOptions.mapIndexed { idx, txt -> PollOption("opt_${idx}_${UUID.randomUUID().toString().take(4)}", txt) },
            allowMultiple = allowMultiple,
        )
        viewModelScope.launch {
            chatRepo.sendChatMessage(
                conv = conv,
                senderName = senderName,
                myKeys = myKeys,
                allUsersById = allUsersById,
                text = poll.question,
                mediaType = "poll",
                poll = poll,
            )
        }
    }

    fun sendLocation(
        lat: Double,
        lng: Double,
        label: String,
        conv: Conversation,
        senderName: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ) {
        viewModelScope.launch {
            chatRepo.sendChatMessage(
                conv = conv,
                senderName = senderName,
                myKeys = myKeys,
                allUsersById = allUsersById,
                text = label,
                mediaType = "location",
                location = LocationData(lat, lng, label),
            )
        }
    }

    fun sendSharedContact(
        contact: PublicUser,
        conv: Conversation,
        senderName: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ) {
        viewModelScope.launch {
            chatRepo.sendChatMessage(
                conv = conv,
                senderName = senderName,
                myKeys = myKeys,
                allUsersById = allUsersById,
                text = contact.displayName,
                mediaType = "contact",
                sharedContact = SharedContactData(contact.uid, contact.displayName, contact.username),
            )
        }
    }

    fun toggleReaction(convId: String, msg: ChatMessage, emoji: String) {
        viewModelScope.launch { chatRepo.toggleMessageReaction(convId, msg, emoji) }
    }

    fun voteInPoll(convId: String, msg: ChatMessage, optionId: String) {
        viewModelScope.launch { chatRepo.voteInPoll(convId, msg, optionId) }
    }

    fun togglePin(convId: String, msg: ChatMessage) {
        viewModelScope.launch { chatRepo.togglePinMessage(convId, msg, msg.text.ifBlank { "[${msg.mediaType}]" }) }
    }

    fun deleteForMe(convId: String, msgId: String) {
        viewModelScope.launch { chatRepo.deleteMessageForMe(convId, msgId) }
    }

    fun deleteForEveryone(convId: String, msgId: String) {
        viewModelScope.launch { chatRepo.deleteMessageForEveryone(convId, msgId) }
    }

    fun updateGroupInfo(context: Context, convId: String, name: String, desc: String, photoUri: Uri? = null) {
        viewModelScope.launch {
            val photoUrl = if (photoUri != null) {
                MediaHelper.compressUriToDataUrl(context, photoUri)
            } else {
                null
            }
            chatRepo.updateGroupInfo(convId, name, desc, photoUrl)
        }
    }

    fun updateGroupPermissions(convId: String, whoCanSend: String, whoCanEditInfo: String, ephemeralSec: Long) {
        viewModelScope.launch { chatRepo.updateGroupSettings(convId, whoCanSend, whoCanEditInfo, ephemeralSec) }
    }

    fun addMember(conv: Conversation, user: PublicUser, myKeys: UserIdentityKeys?, allUsersById: Map<String, PublicUser>) {
        viewModelScope.launch { chatRepo.addGroupMember(conv, user, myKeys, allUsersById) }
    }

    fun removeMember(conv: Conversation, targetUid: String) {
        viewModelScope.launch { chatRepo.removeGroupMember(conv, targetUid) }
    }

    fun changeRole(conv: Conversation, targetUid: String, role: String) {
        viewModelScope.launch { chatRepo.changeGroupMemberRole(conv, targetUid, role) }
    }

    fun leaveGroup(conv: Conversation, onLeft: () -> Unit) {
        viewModelScope.launch {
            chatRepo.leaveGroup(conv).onSuccess { onLeft() }
        }
    }

    companion object {
        private const val TAG = "ChatDetailVM"

        fun provideFactory(appContext: Context, currentUserId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val db = resolveFirestore(appContext)
                    ChatDetailViewModel(
                        db = db,
                        chatRepo = ChatRepository(db),
                        currentUserId = currentUserId,
                    )
                }
            }
    }
}

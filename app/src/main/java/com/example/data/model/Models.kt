package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.serialization.Serializable

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Serializable
enum class NavTab(val label: String) {
    CHATS("Chats"),
    CALLS("Calls"),
    STATUS("Status"),
    CHANNELS("Channels"),
    CONTACTS("Contacts"),
    PROFILE("Profile"),
    SETTINGS("Settings"),
}

enum class AiModelChoice(
    val modelId: String,
    val displayName: String,
    val subtitle: String,
) {
    FAST_DRAFT("gemini-3.5-flash-lite", "Fast Draft", "Gemini 3.5 Flash-Lite • Instant"),
    STANDARD("gemini-3.8-flash", "Standard", "Gemini 3.8 Flash • Versatile"),
    DEEP_THINK("gemini-4-argon", "Deep Think", "Gemini 4 Argon • Blaze reasoning"),
    IMAGE_STUDIO("gemini-nano-banana-2.1", "Image Studio", "Nano Banana 2.1 • Blaze imagery"),
}

enum class ThemeId(val id: String) {
    AMETHYST_NOIR("amethyst-noir"),
    VELVET_VIOLET("velvet-violet"),
    MIDNIGHT_SAPPHIRE("midnight-sapphire"),
    EMERALD_VELVET("emerald-velvet"),
    CRIMSON_NOIR("crimson-noir"),
    CYBER_NOIR("cyber-noir"),
    SOLSTICE_AMBER("solstice-amber"),
    OBSIDIAN_GOLD("obsidian-gold"),
    PLATINUM_GLASS("platinum-glass"),
    DARK("dark"),
    LIGHT("light"),
    ROSE_QUARTZ("rose-quartz"),
    ARCTIC_PEARL("arctic-pearl"),
    SYSTEM("system");

    companion object {
        fun fromId(raw: String?): ThemeId =
            entries.firstOrNull { it.id == raw } ?: AMETHYST_NOIR
    }
}

enum class WallpaperId(val id: String) {
    AMETHYST_NEBULA("amethyst-nebula"),
    AURORA_GLASS("aurora-glass"),
    MIDNIGHT_SILK("midnight-silk"),
    OBSIDIAN("obsidian"),
    CHAMPAGNE("champagne"),
    LINEN("linen"),
    SLATE("slate");

    companion object {
        fun fromId(raw: String?): WallpaperId =
            entries.firstOrNull { it.id == raw } ?: AMETHYST_NEBULA
    }
}

@Keep
@IgnoreExtraProperties
data class PrivacySettings(
    val lastSeen: String = "everyone",
    val onlineStatus: String = "everyone",
    val profilePhoto: String = "everyone",
    val statusVisibility: String = "everyone",
    val readReceipts: Boolean = true,
    val groupInvites: String = "everyone",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "lastSeen" to lastSeen,
        "onlineStatus" to onlineStatus,
        "profilePhoto" to profilePhoto,
        "statusVisibility" to statusVisibility,
        "readReceipts" to readReceipts,
        "groupInvites" to groupInvites,
    )
}

@Keep
@IgnoreExtraProperties
data class AppearanceSettings(
    val theme: String = "amethyst-noir",
    val fontSize: String = "medium",
    val density: String = "comfortable",
    val wallpaper: String = "amethyst-nebula",
    val bubbleStyle: String = "rounded",
    val reducedMotion: Boolean = false,
) {
    fun toMap(): Map<String, Any> = mapOf(
        "theme" to theme,
        "fontSize" to fontSize,
        "density" to density,
        "wallpaper" to wallpaper,
        "bubbleStyle" to bubbleStyle,
        "reducedMotion" to reducedMotion,
    )
}

@Keep
@IgnoreExtraProperties
data class NotificationSettings(
    val messages: Boolean = true,
    val groups: Boolean = true,
    val calls: Boolean = true,
    val channels: Boolean = true,
    val sound: Boolean = true,
    val dnd: Boolean = false,
) {
    fun toMap(): Map<String, Any> = mapOf(
        "messages" to messages,
        "groups" to groups,
        "calls" to calls,
        "channels" to channels,
        "sound" to sound,
        "dnd" to dnd,
    )
}

@Keep
@IgnoreExtraProperties
data class UserSettings(
    val privacy: PrivacySettings = PrivacySettings(),
    val appearance: AppearanceSettings = AppearanceSettings(),
    val notifications: NotificationSettings = NotificationSettings(),
) {
    fun toMap(): Map<String, Any> = mapOf(
        "privacy" to privacy.toMap(),
        "appearance" to appearance.toMap(),
        "notifications" to notifications.toMap(),
    )
}

@Keep
@IgnoreExtraProperties
data class EncryptedKeyBackup(
    val salt: String = "",
    val iv: String = "",
    val wrappedKey: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "salt" to salt,
        "iv" to iv,
        "wrappedKey" to wrappedKey,
    )
}

@Keep
@IgnoreExtraProperties
data class StarredMessageRef(
    val conversationId: String = "",
    val messageId: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "conversationId" to conversationId,
        "messageId" to messageId,
    )
}

@Keep
@IgnoreExtraProperties
data class PublicUser(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoURL: String = "",
    val bio: String = "",
    val status: String = "online",
    @ServerTimestamp val lastSeen: Timestamp? = null,
    val publicKeyJson: String? = null,
    val keyFingerprint: String? = null,
    val privacy: PrivacySettings = PrivacySettings(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PrivateUser(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoURL: String = "",
    val bio: String = "",
    val settings: UserSettings = UserSettings(),
    val blockedUids: List<String> = emptyList(),
    val mutedIds: List<String> = emptyList(),
    val starredMessageRefs: List<StarredMessageRef> = emptyList(),
    val subscribedChannelIds: List<String> = emptyList(),
    val encryptedKeyBackup: EncryptedKeyBackup? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ContactEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contactUserId: String = "",
    val nickname: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WrappedGroupKey(
    val encryptedKey: String = "",
    val iv: String = "",
    val senderPublicKeyJson: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "encryptedKey" to encryptedKey,
        "iv" to iv,
        "senderPublicKeyJson" to senderPublicKeyJson,
    )
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val group: Boolean = false,
    val participants: List<String> = emptyList(),
    val participantRoles: Map<String, String> = emptyMap(),
    val groupName: String? = null,
    val groupDescription: String? = null,
    val groupPhotoURL: String? = null,
    val inviteCode: String? = null,
    val whoCanSend: String = "all",
    val whoCanEditInfo: String = "admins",
    val groupKeys: Map<String, WrappedGroupKey> = emptyMap(),
    val pinnedMessageId: String? = null,
    val pinnedMessageText: String? = null,
    val ephemeralSeconds: Long = 0L,
    val lastMessage: String? = null,
    val lastMessageType: String? = null,
    val lastMessageSenderId: String? = null,
    val lastMessageTime: Timestamp? = null,
    val lastMessageEncrypted: Boolean = false,
    val unreadCounts: Map<String, Long> = emptyMap(),
    val typingUsers: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PollOption(
    val id: String = "",
    val text: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf("id" to id, "text" to text)
}

@Keep
@IgnoreExtraProperties
data class PollData(
    val question: String = "",
    val options: List<PollOption> = emptyList(),
    val allowMultiple: Boolean = false,
) {
    fun toMap(): Map<String, Any> = mapOf(
        "question" to question,
        "options" to options.map { it.toMap() },
        "allowMultiple" to allowMultiple,
    )
}

@Keep
@IgnoreExtraProperties
data class LinkPreviewData(
    val url: String = "",
    val title: String = "",
    val description: String = "",
    val image: String = "",
    val siteName: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "url" to url,
        "title" to title,
        "description" to description,
        "image" to image,
        "siteName" to siteName,
    )
}

@Keep
@IgnoreExtraProperties
data class LocationData(
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val label: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "lat" to lat,
        "lng" to lng,
        "label" to label,
    )
}

@Keep
@IgnoreExtraProperties
data class SharedContactData(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "displayName" to displayName,
        "username" to username,
    )
}

@Keep
@IgnoreExtraProperties
data class ReplyRef(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val previewText: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "senderId" to senderId,
        "senderName" to senderName,
        "previewText" to previewText,
    )
}

@Keep
@IgnoreExtraProperties
data class ForwardRef(
    val senderName: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf("senderName" to senderName)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val cipherText: String? = null,
    val iv: String? = null,
    val encrypted: Boolean = false,
    val senderPublicKeyJson: String? = null,
    val mediaType: String = "text",
    val mediaUrl: String? = null,
    val fileName: String? = null,
    val fileSize: Long? = null,
    val mimeType: String? = null,
    val audioDuration: Long? = null,
    val stickerId: String? = null,
    val stickerLabel: String? = null,
    val poll: PollData? = null,
    val pollVotes: Map<String, List<String>> = emptyMap(),
    val effect: String? = null,
    val spoiler: Boolean = false,
    val expiresAt: Timestamp? = null,
    val linkPreview: LinkPreviewData? = null,
    val location: LocationData? = null,
    val sharedContact: SharedContactData? = null,
    val replyTo: ReplyRef? = null,
    val forwardedFrom: ForwardRef? = null,
    val reactions: Map<String, List<String>> = emptyMap(),
    val edited: Boolean = false,
    val editedAt: Timestamp? = null,
    val deletedFor: List<String> = emptyList(),
    val deletedForEveryone: Boolean = false,
    val pinned: Boolean = false,
    val deliveredTo: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StatusStory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorPhotoURL: String = "",
    val mediaType: String = "text",
    val text: String? = null,
    val bgColor: String? = null,
    val mediaUrl: String? = null,
    val caption: String? = null,
    val audience: String = "everyone",
    val viewers: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Channel(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val photoURL: String = "",
    val ownerId: String = "",
    val adminUids: List<String> = emptyList(),
    val publicChannel: Boolean = true,
    val inviteCode: String? = null,
    val reactionsEnabled: Boolean = true,
    val subscriberCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChannelPost(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val text: String = "",
    val mediaType: String = "text",
    val mediaUrl: String? = null,
    val fileName: String? = null,
    val pinned: Boolean = false,
    val edited: Boolean = false,
    val reactions: Map<String, List<String>> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val conversationId: String? = null,
    val callerId: String = "",
    val callerName: String = "",
    val callerPhotoURL: String = "",
    val calleeId: String? = null,
    val calleeName: String? = null,
    val calleePhotoURL: String? = null,
    val participants: List<String> = emptyList(),
    val group: Boolean = false,
    val callType: String = "audio",
    val status: String = "ringing",
    val e2eeEnabled: Boolean = true,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CallSignal(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val type: String = "",
    val sdp: String? = null,
    val sdpMid: String? = null,
    val sdpMLineIndex: Int? = null,
    val candidate: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class ToastMessage(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val isError: Boolean = false,
)

data class GlobalSearchHit(
    val conversationId: String,
    val title: String,
    val preview: String,
    val timestamp: Timestamp?,
)

package com.example.data.repository

import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ForwardRef
import com.example.data.model.LinkPreviewData
import com.example.data.model.LocationData
import com.example.data.model.PollData
import com.example.data.model.PublicUser
import com.example.data.model.ReplyRef
import com.example.data.model.SharedContactData
import com.example.data.model.WrappedGroupKey
import com.example.util.CryptoManager
import com.example.util.OperationType
import com.example.util.UserIdentityKeys
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID
import javax.crypto.SecretKey

class ChatRepository(
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing chats.")

    fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
        if (uid.isBlank() || auth.currentUser == null) return@flow
        val path = "conversations"
        emitAll(
            db.collection(path)
                .whereArrayContains("participants", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(conversationId: String, uid: String): Flow<List<ChatMessage>> = flow {
        if (conversationId.isBlank() || uid.isBlank() || auth.currentUser == null) return@flow
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId)
                .collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun resolveConversationAesKey(
        conv: Conversation,
        myUid: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ): SecretKey? {
        if (myKeys == null) return null
        if (!conv.group) {
            val peerId = conv.participants.firstOrNull { it != myUid } ?: myUid
            val peerPub = allUsersById[peerId]?.publicKeyJson ?: return null
            return CryptoManager.derivePairwiseSharedKey(myKeys.privateKey, peerPub)
        }
        val wrapped = conv.groupKeys[myUid] ?: return null
        val shared = CryptoManager.derivePairwiseSharedKey(myKeys.privateKey, wrapped.senderPublicKeyJson)
            ?: return null
        return CryptoManager.unwrapGroupKey(wrapped.encryptedKey, wrapped.iv, shared)
    }

    fun decryptMessageIfNeeded(
        msg: ChatMessage,
        conv: Conversation,
        myUid: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ): ChatMessage {
        if (!msg.encrypted || msg.deletedForEveryone || msg.cipherText.isNullOrBlank() || msg.iv.isNullOrBlank()) {
            return msg
        }
        if (myKeys == null) return msg
        val aesKey = resolveConversationAesKey(conv, myUid, myKeys, allUsersById) ?: return msg
        val plain = CryptoManager.decryptText(msg.cipherText, msg.iv, aesKey)
        return if (plain != null) msg.copy(text = plain) else msg
    }

    suspend fun getOrCreateDirectConversation(peerUid: String): Result<String> {
        val myUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val sorted = listOf(myUid, peerUid).sorted()
        val convId = "dm_${sorted[0]}_${sorted[1]}"
        val docRef = db.collection("conversations").document(convId)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "group" to false,
                    "participants" to sorted,
                    "unreadCounts" to mapOf(myUid to 0L, peerUid to 0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun createGroupConversation(
        name: String,
        description: String,
        memberUids: List<String>,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ): Result<String> {
        val myUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.length > 100) {
            return Result.failure(IllegalArgumentException("Group name must be 1–100 characters."))
        }
        val participants = (listOf(myUid) + memberUids).distinct().take(100)
        val roles = participants.associateWith { uid -> if (uid == myUid) "owner" else "member" }
        val inviteCode = "SC${UUID.randomUUID().toString().replace("-", "").take(6).uppercase()}"
        val convId = "grp_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        val groupKeysMap = mutableMapOf<String, Map<String, Any>>()
        if (myKeys != null) {
            val groupAesKey = CryptoManager.generateGroupAesKey()
            for (uid in participants) {
                val targetPub = if (uid == myUid) myKeys.publicKeyJson else allUsersById[uid]?.publicKeyJson
                if (!targetPub.isNullOrBlank()) {
                    val shared = CryptoManager.derivePairwiseSharedKey(myKeys.privateKey, targetPub)
                    if (shared != null) {
                        val (enc, iv) = CryptoManager.wrapGroupKey(groupAesKey, shared)
                        groupKeysMap[uid] = WrappedGroupKey(
                            encryptedKey = enc,
                            iv = iv,
                            senderPublicKeyJson = myKeys.publicKeyJson,
                        ).toMap()
                    }
                }
            }
        }

        val docRef = db.collection("conversations").document(convId)
        return try {
            val payload = mutableMapOf<String, Any>(
                "group" to true,
                "participants" to participants,
                "participantRoles" to roles,
                "groupName" to cleanName,
                "groupDescription" to description.trim().take(500),
                "inviteCode" to inviteCode,
                "whoCanSend" to "all",
                "whoCanEditInfo" to "admins",
                "unreadCounts" to participants.associateWith { 0L },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (groupKeysMap.isNotEmpty()) {
                payload["groupKeys"] = groupKeysMap
            }
            docRef.set(payload).await()
            db.collection("groupInvites").document(inviteCode).set(
                mapOf(
                    "conversationId" to convId,
                    "createdBy" to myUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinGroupByInviteCode(rawCode: String, myName: String): Result<String> {
        val myUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val code = rawCode.trim().uppercase()
        if (!code.matches(Regex("^[a-zA-Z0-9_\\-]{3,64}$"))) {
            return Result.failure(IllegalArgumentException("Invalid invite code format."))
        }
        return try {
            val inviteSnap = db.collection("groupInvites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Invite code not found."))
            }
            val convId = inviteSnap.getString("conversationId")
                ?: return Result.failure(IllegalStateException("Invalid invite record."))
            val convRef = db.collection("conversations").document(convId)
            val convSnap = try {
                convRef.get().await()
            } catch (_: Exception) {
                null
            }
            if (convSnap != null && convSnap.exists()) {
                val conv = convSnap.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (conv != null && myUid !in conv.participants) {
                    val newParticipants = (conv.participants + myUid).distinct()
                    val newRoles = conv.participantRoles.toMutableMap().apply { put(myUid, "member") }
                    convRef.update(
                        mapOf(
                            "participants" to newParticipants,
                            "participantRoles" to newRoles,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            } else {
                // Non-members cannot read convRef beforehand; rule line 241 permits inviteCode join update
                convRef.update(
                    mapOf(
                        "participants" to FieldValue.arrayUnion(myUid),
                        "participantRoles.$myUid" to "member",
                        "inviteCode" to code,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            sendSystemMessage(convId, "$myName joined via invite code")
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "groupInvites/$code")
            Result.failure(e)
        }
    }

    suspend fun sendSystemMessage(conversationId: String, text: String): Result<Unit> {
        val myUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val convRef = db.collection("conversations").document(conversationId)
        return try {
            val convSnap = convRef.get().await()
            val participants = (convSnap.get("participants") as? List<*>)
                ?.filterIsInstance<String>()
                ?: listOf(myUid)
            val msgRef = convRef.collection("messages").document()
            msgRef.set(
                mapOf(
                    "conversationId" to conversationId,
                    "memberUids" to participants,
                    "senderId" to myUid,
                    "senderName" to "System",
                    "text" to text.take(1000),
                    "mediaType" to "system",
                    "encrypted" to false,
                    "deliveredTo" to participants,
                    "readBy" to listOf(myUid),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendChatMessage(
        conv: Conversation,
        senderName: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
        text: String,
        mediaType: String = "text",
        mediaUrl: String? = null,
        fileName: String? = null,
        fileSize: Long? = null,
        mimeType: String? = null,
        audioDuration: Long? = null,
        stickerId: String? = null,
        stickerLabel: String? = null,
        poll: PollData? = null,
        effect: String? = null,
        spoiler: Boolean = false,
        linkPreview: LinkPreviewData? = null,
        location: LocationData? = null,
        sharedContact: SharedContactData? = null,
        replyTo: ReplyRef? = null,
        forwardedFrom: ForwardRef? = null,
    ): Result<String> {
        val myUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanText = text.take(5000)
        val aesKey = resolveConversationAesKey(conv, myUid, myKeys, allUsersById)
        val shouldEncrypt = aesKey != null && cleanText.isNotEmpty() && mediaType in listOf("text", "link", "image", "document")

        var cipherText: String? = null
        var iv: String? = null
        var storedText = cleanText
        var encrypted = false

        if (shouldEncrypt && aesKey != null) {
            val pair = CryptoManager.encryptText(cleanText, aesKey)
            cipherText = pair.first
            iv = pair.second
            storedText = ""
            encrypted = true
        }

        val expiresAtTs = if (conv.ephemeralSeconds > 0L) {
            Timestamp(Date(System.currentTimeMillis() + conv.ephemeralSeconds * 1000L))
        } else {
            null
        }

        val msgRef = db.collection("conversations").document(conv.id).collection("messages").document()
        val msgPayload = mutableMapOf<String, Any?>(
            "conversationId" to conv.id,
            "memberUids" to conv.participants,
            "senderId" to myUid,
            "senderName" to senderName.ifBlank { "Member" }.take(100),
            "text" to storedText,
            "cipherText" to cipherText,
            "iv" to iv,
            "encrypted" to encrypted,
            "senderPublicKeyJson" to myKeys?.publicKeyJson,
            "mediaType" to mediaType,
            "mediaUrl" to mediaUrl?.take(2048),
            "fileName" to fileName?.take(240),
            "fileSize" to fileSize,
            "mimeType" to mimeType?.take(120),
            "audioDuration" to audioDuration,
            "stickerId" to stickerId?.take(64),
            "stickerLabel" to stickerLabel?.take(100),
            "poll" to poll?.toMap(),
            "pollVotes" to if (poll != null) emptyMap<String, List<String>>() else null,
            "effect" to effect,
            "spoiler" to spoiler,
            "expiresAt" to expiresAtTs,
            "linkPreview" to linkPreview?.toMap(),
            "location" to location?.toMap(),
            "sharedContact" to sharedContact?.toMap(),
            "replyTo" to replyTo?.toMap(),
            "forwardedFrom" to forwardedFrom?.toMap(),
            "deliveredTo" to listOf(myUid),
            "readBy" to listOf(myUid),
            "createdAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }

        return try {
            msgRef.set(msgPayload).await()

            val summaryText = when {
                encrypted -> "Encrypted message"
                mediaType == "image" -> "Photo"
                mediaType == "video" -> "Video"
                mediaType == "audio" -> "Voice message"
                mediaType == "document" -> fileName ?: "Document"
                mediaType == "sticker" -> stickerLabel ?: "Sticker"
                mediaType == "gif" -> "Animated GIF"
                mediaType == "poll" -> "Poll: ${poll?.question.orEmpty()}"
                mediaType == "location" -> "Shared location"
                mediaType == "contact" -> "Contact: ${sharedContact?.displayName.orEmpty()}"
                else -> cleanText.take(160)
            }.take(1000)

            val newUnread = conv.unreadCounts.toMutableMap()
            for (p in conv.participants) {
                if (p == myUid) {
                    newUnread[p] = 0L
                } else {
                    newUnread[p] = (newUnread[p] ?: 0L) + 1L
                }
            }

            db.collection("conversations").document(conv.id).update(
                mapOf(
                    "lastMessage" to summaryText,
                    "lastMessageType" to mediaType,
                    "lastMessageSenderId" to myUid,
                    "lastMessageTime" to FieldValue.serverTimestamp(),
                    "lastMessageEncrypted" to encrypted,
                    "unreadCounts" to newUnread,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun editChatMessage(
        conv: Conversation,
        message: ChatMessage,
        newText: String,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ): Result<Unit> {
        val cleanText = newText.trim().take(5000)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty."))
        val msgRef = db.collection("conversations").document(conv.id).collection("messages").document(message.id)
        return try {
            val aesKey = resolveConversationAesKey(conv, requireUserId(), myKeys, allUsersById)
            val updates = if (message.encrypted && aesKey != null) {
                val (c, iv) = CryptoManager.encryptText(cleanText, aesKey)
                mapOf(
                    "text" to "",
                    "cipherText" to c,
                    "iv" to iv,
                    "edited" to true,
                    "editedAt" to FieldValue.serverTimestamp(),
                )
            } else {
                mapOf(
                    "text" to cleanText,
                    "edited" to true,
                    "editedAt" to FieldValue.serverTimestamp(),
                )
            }
            msgRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForMe(convId: String, messageId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val msgRef = db.collection("conversations").document(convId).collection("messages").document(messageId)
        return try {
            msgRef.update("deletedFor", FieldValue.arrayUnion(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForEveryone(convId: String, messageId: String): Result<Unit> {
        val msgRef = db.collection("conversations").document(convId).collection("messages").document(messageId)
        return try {
            msgRef.update(
                mapOf(
                    "text" to "",
                    "cipherText" to "",
                    "deletedForEveryone" to true,
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleMessageReaction(
        convId: String,
        message: ChatMessage,
        emoji: String,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val msgRef = db.collection("conversations").document(convId).collection("messages").document(message.id)
        return try {
            val map = message.reactions.mapValues { it.value.toMutableList() }.toMutableMap()
            val list = map.getOrPut(emoji) { mutableListOf() }
            if (uid in list) list.remove(uid) else list.add(uid)
            if (list.isEmpty()) map.remove(emoji)
            msgRef.update("reactions", map).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun voteInPoll(
        convId: String,
        message: ChatMessage,
        optionId: String,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val allowMultiple = message.poll?.allowMultiple ?: false
        val msgRef = db.collection("conversations").document(convId).collection("messages").document(message.id)
        return try {
            val votes = message.pollVotes.mapValues { it.value.toMutableList() }.toMutableMap()
            if (!allowMultiple) {
                votes.forEach { (_, list) -> list.remove(uid) }
            }
            val target = votes.getOrPut(optionId) { mutableListOf() }
            if (uid in target && allowMultiple) target.remove(uid)
            else if (uid !in target) target.add(uid)
            msgRef.update("pollVotes", votes).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun togglePinMessage(
        convId: String,
        message: ChatMessage,
        decryptedPreview: String,
    ): Result<Unit> {
        val msgRef = db.collection("conversations").document(convId).collection("messages").document(message.id)
        val convRef = db.collection("conversations").document(convId)
        val nextPin = !message.pinned
        return try {
            msgRef.update("pinned", nextPin).await()
            convRef.update(
                mapOf(
                    "pinnedMessageId" to if (nextPin) message.id else "",
                    "pinnedMessageText" to if (nextPin) decryptedPreview.take(500) else "",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(
        conv: Conversation,
        messages: List<ChatMessage>,
        sendReceipts: Boolean,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val convRef = db.collection("conversations").document(conv.id)
        return try {
            if ((conv.unreadCounts[uid] ?: 0L) > 0L) {
                convRef.update(
                    mapOf(
                        "unreadCounts.$uid" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            if (sendReceipts) {
                val unreadMsgs = messages.filter { it.senderId != uid && uid !in it.readBy }.takeLast(25)
                for (m in unreadMsgs) {
                    db.collection("conversations").document(conv.id)
                        .collection("messages").document(m.id)
                        .update(
                            mapOf(
                                "readBy" to FieldValue.arrayUnion(uid),
                                "deliveredTo" to FieldValue.arrayUnion(uid),
                            )
                        ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun setTypingStatus(convId: String, isTyping: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val value = if (isTyping) System.currentTimeMillis() else 0L
            db.collection("conversations").document(convId).update(
                mapOf(
                    "typingUsers.$uid" to value,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (_: Exception) {
            // Non-critical typing indicator failure
        }
    }

    suspend fun updateGroupInfo(
        convId: String,
        groupName: String,
        groupDescription: String,
        groupPhotoUrl: String? = null,
    ): Result<Unit> {
        val cleanName = groupName.trim()
        if (cleanName.isEmpty() || cleanName.length > 100) {
            return Result.failure(IllegalArgumentException("Group name must be 1–100 characters."))
        }
        val convRef = db.collection("conversations").document(convId)
        return try {
            val updates = mutableMapOf<String, Any>(
                "groupName" to cleanName,
                "groupDescription" to groupDescription.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (groupPhotoUrl != null) {
                updates["groupPhotoURL"] = groupPhotoUrl.take(100_000)
            }
            convRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupSettings(
        convId: String,
        whoCanSend: String,
        whoCanEditInfo: String,
        ephemeralSeconds: Long,
    ): Result<Unit> {
        val convRef = db.collection("conversations").document(convId)
        return try {
            convRef.update(
                mapOf(
                    "whoCanSend" to whoCanSend,
                    "whoCanEditInfo" to whoCanEditInfo,
                    "ephemeralSeconds" to ephemeralSeconds.coerceIn(0L, 31536000L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun addGroupMember(
        conv: Conversation,
        targetUser: PublicUser,
        myKeys: UserIdentityKeys?,
        allUsersById: Map<String, PublicUser>,
    ): Result<Unit> {
        val myUid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val convRef = db.collection("conversations").document(conv.id)
        return try {
            val nextParticipants = (conv.participants + targetUser.uid).distinct().take(100)
            val nextRoles = conv.participantRoles.toMutableMap().apply { put(targetUser.uid, "member") }
            val nextKeys = conv.groupKeys.mapValues { it.value.toMap() }.toMutableMap()
            val groupAes = resolveConversationAesKey(conv, myUid, myKeys, allUsersById)
            val targetPub = targetUser.publicKeyJson
            if (groupAes != null && myKeys != null && !targetPub.isNullOrBlank()) {
                val shared = CryptoManager.derivePairwiseSharedKey(myKeys.privateKey, targetPub)
                if (shared != null) {
                    val (enc, iv) = CryptoManager.wrapGroupKey(groupAes, shared)
                    nextKeys[targetUser.uid] = WrappedGroupKey(enc, iv, myKeys.publicKeyJson).toMap()
                }
            }
            convRef.update(
                mapOf(
                    "participants" to nextParticipants,
                    "participantRoles" to nextRoles,
                    "groupKeys" to nextKeys,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            sendSystemMessage(conv.id, "Added ${targetUser.displayName} to the group")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun removeGroupMember(conv: Conversation, targetUid: String): Result<Unit> {
        val convRef = db.collection("conversations").document(conv.id)
        return try {
            val nextParticipants = conv.participants.filter { it != targetUid }
            val nextRoles = conv.participantRoles.toMutableMap().apply { remove(targetUid) }
            convRef.update(
                mapOf(
                    "participants" to nextParticipants,
                    "participantRoles" to nextRoles,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun changeGroupMemberRole(conv: Conversation, targetUid: String, newRole: String): Result<Unit> {
        val convRef = db.collection("conversations").document(conv.id)
        return try {
            val nextRoles = conv.participantRoles.toMutableMap().apply { put(targetUid, newRole) }
            convRef.update(
                mapOf(
                    "participantRoles" to nextRoles,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(conv: Conversation): Result<Unit> {
        val myUid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return removeGroupMember(conv, myUid)
    }

    suspend fun submitReport(targetType: String, targetId: String, reason: String): Result<Unit> {
        val myUid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanReason = reason.trim().take(1000)
        if (cleanReason.isEmpty()) return Result.failure(IllegalArgumentException("Please enter a reason."))
        val ref = db.collection("reports").document()
        return try {
            ref.set(
                mapOf(
                    "reporterId" to myUid,
                    "targetType" to targetType,
                    "targetId" to targetId.take(128),
                    "reason" to cleanReason,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }
}

package com.example.data.repository

import com.example.data.model.CallSession
import com.example.data.model.CallSignal
import com.example.data.model.Channel
import com.example.data.model.ChannelPost
import com.example.data.model.ContactEntry
import com.example.data.model.StatusStory
import com.example.util.OperationType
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

class SocialRepository(
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in.")

    // --- Contacts ---
    fun observeContacts(uid: String): Flow<List<ContactEntry>> = flow {
        if (uid.isBlank() || auth.currentUser == null) return@flow
        val path = "users/$uid/contacts"
        emitAll(
            db.collection("users").document(uid).collection("contacts")
                .snapshots()
                .map { snap -> snap.toObjects(ContactEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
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

    suspend fun addContact(contactUserId: String, nickname: String? = null): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("contacts").document(contactUserId)
        return try {
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "contactUserId" to contactUserId,
                "nickname" to nickname?.trim()?.take(80)?.ifEmpty { null },
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun removeContact(contactUserId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("contacts").document(contactUserId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- 24h Status Stories ---
    fun observeStatuses(uid: String): Flow<List<StatusStory>> = flow {
        if (uid.isBlank() || auth.currentUser == null) return@flow
        val path = "statuses"
        emitAll(
            db.collection(path).snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(StatusStory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { story ->
                            val exp = story.expiresAt?.toDate()?.time ?: (now + 1000L)
                            exp > now
                        }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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

    suspend fun createStatus(
        authorName: String,
        authorPhotoUrl: String,
        mediaType: String,
        text: String? = null,
        bgColor: String? = null,
        mediaUrl: String? = null,
        caption: String? = null,
        audience: String = "everyone",
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("statuses").document()
        val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 3600L * 1000L))
        return try {
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "authorName" to authorName.ifBlank { "Member" }.take(100),
                "authorPhotoURL" to authorPhotoUrl.take(100_000),
                "mediaType" to mediaType,
                "text" to text?.take(1000),
                "bgColor" to bgColor?.take(32),
                "mediaUrl" to mediaUrl?.take(2048),
                "caption" to caption?.take(500),
                "audience" to if (audience == "contacts") "contacts" else "everyone",
                "viewers" to emptyList<String>(),
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun markStatusViewed(storyId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val docRef = db.collection("statuses").document(storyId)
        return try {
            docRef.update("viewers", FieldValue.arrayUnion(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun reactToStatus(story: StatusStory, emoji: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("statuses").document(story.id)
        return try {
            val next = story.reactions.toMutableMap().apply { put(uid, emoji) }
            docRef.update("reactions", next).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(storyId: String): Result<Unit> {
        val docRef = db.collection("statuses").document(storyId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Broadcast Channels ---
    fun observePublicChannels(uid: String): Flow<List<Channel>> = flow {
        if (uid.isBlank() || auth.currentUser == null) return@flow
        val path = "channels"
        emitAll(
            db.collection(path)
                .whereEqualTo("publicChannel", true)
                .snapshots()
                .map { snap -> snap.toObjects(Channel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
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

    fun observeOwnedChannels(uid: String): Flow<List<Channel>> = flow {
        if (uid.isBlank() || auth.currentUser == null) return@flow
        val path = "channels"
        emitAll(
            db.collection(path)
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { snap -> snap.toObjects(Channel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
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

    fun observeChannelSubscription(channelId: String, uid: String): Flow<Boolean> = flow {
        if (channelId.isBlank() || uid.isBlank() || auth.currentUser == null) return@flow
        emitAll(
            db.collection("channels").document(channelId)
                .collection("subscribers").document(uid)
                .snapshots()
                .map { it.exists() }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    throw error
                }
        )
    }

    fun observeChannelPosts(channelId: String, uid: String): Flow<List<ChannelPost>> = flow {
        if (channelId.isBlank() || uid.isBlank() || auth.currentUser == null) return@flow
        val path = "channels/$channelId/posts"
        emitAll(
            db.collection("channels").document(channelId)
                .collection("posts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChannelPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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

    suspend fun createChannel(
        name: String,
        description: String,
        isPublic: Boolean,
        reactionsEnabled: Boolean = true,
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.length > 100) {
            return Result.failure(IllegalArgumentException("Channel name must be 1–100 characters."))
        }
        val channelId = "ch_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val docRef = db.collection("channels").document(channelId)
        val inviteCode = "CH${UUID.randomUUID().toString().replace("-", "").take(6).uppercase()}"
        return try {
            docRef.set(
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim().take(500),
                    "photoURL" to "",
                    "ownerId" to uid,
                    "adminUids" to listOf(uid),
                    "publicChannel" to isPublic,
                    "inviteCode" to inviteCode,
                    "reactionsEnabled" to reactionsEnabled,
                    "subscriberCount" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            docRef.collection("subscribers").document(uid).set(
                mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp())
            ).await()
            db.collection("channelInvites").document(inviteCode).set(
                mapOf(
                    "channelId" to channelId,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            db.collection("users").document(uid).update(
                mapOf(
                    "subscribedChannelIds" to FieldValue.arrayUnion(channelId),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(channelId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun fetchChannelById(channelId: String): Channel? {
        if (channelId.isBlank() || auth.currentUser == null) return null
        return try {
            val snap = db.collection("channels").document(channelId).get().await()
            if (snap.exists()) {
                snap.toObject(Channel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun joinChannelByInviteCode(rawCode: String): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val code = rawCode.trim().uppercase()
        if (code.length < 3 || !code.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid channel invite code."))
        }
        val lookupRef = db.collection("channelInvites").document(code)
        return try {
            val lookupSnap = lookupRef.get().await()
            if (!lookupSnap.exists()) {
                return Result.failure(IllegalArgumentException("Invalid or expired channel invite code."))
            }
            val channelId = lookupSnap.getString("channelId").orEmpty()
            if (channelId.isBlank()) {
                return Result.failure(IllegalStateException("Malformed channel invite."))
            }
            val chRef = db.collection("channels").document(channelId)
            val subRef = chRef.collection("subscribers").document(uid)
            val alreadySub = subRef.get().await().exists()
            if (!alreadySub) {
                subRef.set(mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
                val chSnap = chRef.get().await()
                val curCount = chSnap.getLong("subscriberCount") ?: 0L
                chRef.update(
                    mapOf(
                        "subscriberCount" to (curCount + 1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "subscribedChannelIds" to FieldValue.arrayUnion(channelId),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(channelId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "channelInvites/$code")
            Result.failure(e)
        }
    }

    suspend fun toggleChannelSubscription(channel: Channel, subscribe: Boolean): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val chRef = db.collection("channels").document(channel.id)
        val subRef = chRef.collection("subscribers").document(uid)
        val userRef = db.collection("users").document(uid)
        return try {
            if (subscribe) {
                subRef.set(mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
                chRef.update(
                    mapOf(
                        "subscriberCount" to (channel.subscriberCount + 1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                userRef.update(
                    mapOf(
                        "subscribedChannelIds" to FieldValue.arrayUnion(channel.id),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                subRef.delete().await()
                chRef.update(
                    mapOf(
                        "subscriberCount" to (channel.subscriberCount - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                userRef.update(
                    mapOf(
                        "subscribedChannelIds" to FieldValue.arrayRemove(channel.id),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, chRef.path)
            Result.failure(e)
        }
    }

    suspend fun createChannelPost(
        channelId: String,
        authorName: String,
        text: String,
        mediaType: String = "text",
        mediaUrl: String? = null,
        fileName: String? = null,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanText = text.trim().take(5000)
        if (cleanText.isEmpty() && mediaUrl.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Post cannot be empty."))
        }
        val postRef = db.collection("channels").document(channelId).collection("posts").document()
        return try {
            val payload = mutableMapOf<String, Any?>(
                "channelId" to channelId,
                "authorId" to uid,
                "authorName" to authorName.ifBlank { "Admin" }.take(100),
                "text" to cleanText,
                "mediaType" to mediaType,
                "mediaUrl" to mediaUrl?.take(2048),
                "fileName" to fileName?.take(240),
                "pinned" to false,
                "edited" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            postRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, postRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleChannelPostReaction(channelId: String, post: ChannelPost, emoji: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val postRef = db.collection("channels").document(channelId).collection("posts").document(post.id)
        return try {
            val map = post.reactions.mapValues { it.value.toMutableList() }.toMutableMap()
            val list = map.getOrPut(emoji) { mutableListOf() }
            if (uid in list) list.remove(uid) else list.add(uid)
            if (list.isEmpty()) map.remove(emoji)
            postRef.update(
                mapOf(
                    "reactions" to map,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, postRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleChannelPostPin(channelId: String, post: ChannelPost): Result<Unit> {
        val postRef = db.collection("channels").document(channelId).collection("posts").document(post.id)
        return try {
            postRef.update(
                mapOf(
                    "pinned" to !post.pinned,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, postRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteChannelPost(channelId: String, postId: String): Result<Unit> {
        val postRef = db.collection("channels").document(channelId).collection("posts").document(postId)
        return try {
            postRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, postRef.path)
            Result.failure(e)
        }
    }

    // --- Calls History & Signaling ---
    fun observeCalls(uid: String): Flow<List<CallSession>> = flow {
        if (uid.isBlank() || auth.currentUser == null) return@flow
        val path = "calls"
        emitAll(
            db.collection(path)
                .whereArrayContains("participants", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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

    suspend fun startCall(
        callerName: String,
        callerPhotoUrl: String,
        calleeId: String?,
        calleeName: String?,
        calleePhotoUrl: String?,
        participants: List<String>,
        isGroup: Boolean,
        callType: String,
        conversationId: String?,
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val docRef = db.collection("calls").document(callId)
        return try {
            val payload = mutableMapOf<String, Any?>(
                "conversationId" to conversationId,
                "callerId" to uid,
                "callerName" to callerName.ifBlank { "Member" }.take(100),
                "callerPhotoURL" to callerPhotoUrl.take(100_000),
                "calleeId" to calleeId,
                "calleeName" to calleeName?.take(100),
                "calleePhotoURL" to calleePhotoUrl?.take(100_000),
                "participants" to (listOf(uid) + participants).distinct().take(100),
                "group" to isGroup,
                "callType" to if (callType == "video") "video" else "audio",
                "status" to "ringing",
                "e2eeEnabled" to true,
                "durationSeconds" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(callId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(
        callId: String,
        status: String,
        durationSeconds: Long? = null,
    ): Result<Unit> {
        val docRef = db.collection("calls").document(callId)
        return try {
            val updates = mutableMapOf<String, Any>(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (durationSeconds != null) {
                updates["durationSeconds"] = durationSeconds.coerceAtLeast(0L)
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeCallSignals(callId: String, uid: String): Flow<List<CallSignal>> = flow {
        if (callId.isBlank() || uid.isBlank() || auth.currentUser == null) return@flow
        val path = "calls/$callId/signals"
        emitAll(
            db.collection("calls").document(callId).collection("signals")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSignal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun sendCallSignal(
        callId: String,
        toUid: String,
        type: String,
        sdp: String? = null,
        sdpMid: String? = null,
        sdpMLineIndex: Int? = null,
        candidate: String? = null,
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val sigRef = db.collection("calls").document(callId).collection("signals").document()
        return try {
            val payload = mutableMapOf<String, Any?>(
                "fromUid" to uid,
                "toUid" to toUid,
                "type" to type,
                "sdp" to sdp?.take(65536),
                "sdpMid" to sdpMid?.take(128),
                "sdpMLineIndex" to sdpMLineIndex,
                "candidate" to candidate?.take(4096),
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            sigRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, sigRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCallSignal(callId: String, signalId: String) {
        try {
            db.collection("calls").document(callId).collection("signals").document(signalId).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort signaling cleanup
        }
    }
}

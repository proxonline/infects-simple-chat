package com.example.data.repository

import android.content.Context
import com.example.data.model.EncryptedKeyBackup
import com.example.data.model.PrivacySettings
import com.example.data.model.PrivateUser
import com.example.data.model.PublicUser
import com.example.data.model.StarredMessageRef
import com.example.data.model.UserSettings
import com.example.util.CryptoManager
import com.example.util.OperationType
import com.example.util.UserIdentityKeys
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class AuthRepository(
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    suspend fun bootstrapAuthenticatedUser(
        context: Context,
        firebaseUser: FirebaseUser,
    ): Result<UserIdentityKeys> = try {
        val uid = firebaseUser.uid
        val keys = CryptoManager.getOrCreateUserKeys(context, uid)
        val pubRef = db.collection("publicUsers").document(uid)
        val privRef = db.collection("users").document(uid)
        val pubSnap = pubRef.get().await()
        val privSnap = privRef.get().await()

        val displayName = (firebaseUser.displayName?.trim().orEmpty())
            .ifBlank { firebaseUser.email?.substringBefore("@").orEmpty() }
            .ifBlank { "Member" }
            .take(100)
        val photoUrl = firebaseUser.photoUrl?.toString().orEmpty().take(100_000)

        if (!pubSnap.exists() || !privSnap.exists()) {
            val baseSlug = displayName.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9_\\-]"), "_")
                .trim('_')
                .ifBlank { "member" }
                .take(28)
            var claimedUsername = "${baseSlug}_${uid.take(6).lowercase(Locale.US)}"
            if (claimedUsername.length < 3) claimedUsername = "usr_${uid.take(8).lowercase(Locale.US)}"

            // Try to claim atomic username document if available
            val usernameRef = db.collection("usernames").document(claimedUsername)
            db.runTransaction { tx ->
                val existing = tx.get(usernameRef)
                if (!existing.exists()) {
                    tx.set(
                        usernameRef,
                        mapOf(
                            "uid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }.await()

            if (!pubSnap.exists()) {
                val publicPayload = mapOf(
                    "uid" to uid,
                    "displayName" to displayName,
                    "username" to claimedUsername,
                    "photoURL" to photoUrl,
                    "bio" to "Private luxury messaging on Simple Chat.",
                    "status" to "online",
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "publicKeyJson" to keys.publicKeyJson,
                    "keyFingerprint" to keys.fingerprint,
                    "privacy" to PrivacySettings().toMap(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                pubRef.set(publicPayload).await()
            }

            if (!privSnap.exists()) {
                val privatePayload = mapOf(
                    "uid" to uid,
                    "email" to (firebaseUser.email.orEmpty()).take(255),
                    "displayName" to displayName,
                    "username" to claimedUsername,
                    "photoURL" to photoUrl,
                    "bio" to "Private luxury messaging on Simple Chat.",
                    "settings" to UserSettings().toMap(),
                    "blockedUids" to emptyList<String>(),
                    "mutedIds" to emptyList<String>(),
                    "starredMessageRefs" to emptyList<Map<String, Any>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                privRef.set(privatePayload).await()
            }
        } else {
            val existingFp = pubSnap.getString("keyFingerprint")
            if (existingFp != keys.fingerprint) {
                pubRef.update(
                    mapOf(
                        "publicKeyJson" to keys.publicKeyJson,
                        "keyFingerprint" to keys.fingerprint,
                        "status" to "online",
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                pubRef.update(
                    mapOf(
                        "status" to "online",
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        }
        Result.success(keys)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "publicUsers/${firebaseUser.uid}")
        Result.failure(e)
    }

    fun observePublicUsers(currentUid: String): Flow<List<PublicUser>> = flow {
        if (currentUid.isBlank() || auth.currentUser == null) return@flow
        val path = "publicUsers"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(PublicUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePrivateUser(uid: String): Flow<PrivateUser?> = flow {
        if (uid.isBlank() || auth.currentUser == null) return@flow
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(PrivateUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun updatePresence(status: String): Result<Unit> = try {
        val uid = requireUserId()
        require(status in listOf("online", "away", "offline"))
        db.collection("publicUsers").document(uid).update(
            mapOf(
                "status" to status,
                "lastSeen" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "publicUsers/${auth.currentUser?.uid}")
        Result.failure(e)
    }

    suspend fun updateProfile(
        displayName: String,
        newUsername: String,
        bio: String,
        photoUrl: String?,
        oldUsername: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = displayName.trim()
        val cleanUser = newUsername.trim().lowercase(Locale.US)
        val cleanBio = bio.trim().take(500)
        if (cleanName.isEmpty() || cleanName.length > 100) {
            return Result.failure(IllegalArgumentException("Display name must be 1–100 characters."))
        }
        if (!cleanUser.matches(Regex("^[a-zA-Z0-9_\\-]{3,50}$"))) {
            return Result.failure(IllegalArgumentException("Username must be 3–50 letters, numbers, _ or -."))
        }

        return try {
            if (cleanUser != oldUsername) {
                val newRef = db.collection("usernames").document(cleanUser)
                db.runTransaction { tx ->
                    val existing = tx.get(newRef)
                    if (existing.exists() && existing.getString("uid") != uid) {
                        throw IllegalStateException("Username @$cleanUser is already taken.")
                    }
                    if (!existing.exists()) {
                        tx.set(newRef, mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp()))
                    }
                }.await()
                if (oldUsername.isNotBlank()) {
                    try {
                        val oldSnap = db.collection("usernames").document(oldUsername).get().await()
                        if (oldSnap.exists() && oldSnap.getString("uid") == uid) {
                            db.collection("usernames").document(oldUsername).delete().await()
                        }
                    } catch (_: Exception) {
                        // Best-effort cleanup of previous username doc
                    }
                }
            }

            val pubUpdates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "username" to cleanUser,
                "bio" to cleanBio,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val privUpdates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "username" to cleanUser,
                "bio" to cleanBio,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (photoUrl != null) {
                val boundedPhoto = photoUrl.take(100_000)
                pubUpdates["photoURL"] = boundedPhoto
                privUpdates["photoURL"] = boundedPhoto
            }

            db.collection("publicUsers").document(uid).update(pubUpdates).await()
            db.collection("users").document(uid).update(privUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateSettings(settings: UserSettings): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "settings" to settings.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            db.collection("publicUsers").document(uid).update(
                mapOf(
                    "privacy" to settings.privacy.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun saveEncryptedKeyBackup(backup: EncryptedKeyBackup): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "encryptedKeyBackup" to backup.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updatePublicIdentityKey(keys: UserIdentityKeys): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("publicUsers").document(uid).update(
                mapOf(
                    "publicKeyJson" to keys.publicKeyJson,
                    "keyFingerprint" to keys.fingerprint,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "publicUsers/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateStarredMessages(refs: List<StarredMessageRef>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "starredMessageRefs" to refs.take(500).map { it.toMap() },
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateBlockedAndMuted(
        blockedUids: List<String>? = null,
        mutedIds: List<String>? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (blockedUids != null) updates["blockedUids"] = blockedUids.take(500)
            if (mutedIds != null) updates["mutedIds"] = mutedIds.take(500)
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun deleteAccountDocuments(username: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            if (username.isNotBlank()) {
                try {
                    db.collection("usernames").document(username).delete().await()
                } catch (_: Exception) {}
            }
            db.collection("users").document(uid).delete().await()
            db.collection("publicUsers").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }
}

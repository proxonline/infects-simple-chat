package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class UploadedMediaResult(
    val mediaUrl: String,
    val fileName: String,
    val fileSize: Long,
    val mimeType: String,
)

object MediaHelper {
    private const val FS_MEDIA_PREFIX = "fsmedia://"
    private const val CHUNK_TEXT_LIMIT = 450_000

    suspend fun compressUriToDataUrl(
        context: Context,
        uri: Uri,
        maxDimension: Int = 360,
        quality: Int = 78,
    ): String? = withContext(Dispatchers.IO) {
        val bytes = compressUriToJpegBytes(context, uri, maxDimension, quality) ?: return@withContext null
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        if (b64.length > 90_000) {
            // Re-compress harder to stay safely under 100KB Firestore photoURL rule limit
            val smaller = compressUriToJpegBytes(context, uri, 220, 62) ?: bytes
            "data:image/jpeg;base64,${Base64.encodeToString(smaller, Base64.NO_WRAP)}"
        } else {
            "data:image/jpeg;base64,$b64"
        }
    }

    suspend fun loadBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext null
                decodeScaledBitmap(raw, maxDim)
            } catch (_: Exception) {
                null
            }
        }

    fun compressBitmapToJpegBytes(bitmap: Bitmap, maxDim: Int = 1080, quality: Int = 82): ByteArray {
        val ratio = max(bitmap.width, bitmap.height).toFloat() / maxDim.toFloat()
        val scaled = if (ratio > 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width / ratio).roundToInt().coerceAtLeast(1),
                (bitmap.height / ratio).roundToInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    private fun decodeScaledBitmap(raw: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
    }

    private fun compressUriToJpegBytes(
        context: Context,
        uri: Uri,
        maxDim: Int,
        quality: Int,
    ): ByteArray? {
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            decodeScaledBitmap(it.readBytes(), maxDim)
        } ?: return null
        return compressBitmapToJpegBytes(bmp, maxDim, quality)
    }

    fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = "attachment"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    suspend fun uploadBytesToFirestoreMedia(
        db: FirebaseFirestore,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
    ): Result<UploadedMediaResult> = withContext(Dispatchers.IO) {
        val uid = Firebase.auth.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("User not signed in"))
        val mediaId = "med_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val docPath = "mediaFiles/$mediaId"
        try {
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (b64.length <= CHUNK_TEXT_LIMIT) {
                db.collection("mediaFiles").document(mediaId).set(
                    mapOf(
                        "ownerUid" to uid,
                        "fileName" to fileName.take(240),
                        "mimeType" to mimeType.take(120),
                        "size" to bytes.size.toLong(),
                        "chunkCount" to 0L,
                        "inlineData" to b64,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val chunks = b64.chunked(CHUNK_TEXT_LIMIT)
                if (chunks.size > 124) {
                    return@withContext Result.failure(IllegalArgumentException("File exceeds maximum supported size."))
                }
                db.collection("mediaFiles").document(mediaId).set(
                    mapOf(
                        "ownerUid" to uid,
                        "fileName" to fileName.take(240),
                        "mimeType" to mimeType.take(120),
                        "size" to bytes.size.toLong(),
                        "chunkCount" to chunks.size.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                chunks.forEachIndexed { idx, chunkStr ->
                    val chunkId = "c_$idx"
                    db.collection("mediaFiles").document(mediaId)
                        .collection("chunks").document(chunkId)
                        .set(
                            mapOf(
                                "mediaId" to mediaId,
                                "ownerUid" to uid,
                                "index" to idx.toLong(),
                                "data" to chunkStr,
                                "createdAt" to FieldValue.serverTimestamp(),
                            )
                        ).await()
                }
            }
            Result.success(
                UploadedMediaResult(
                    mediaUrl = "$FS_MEDIA_PREFIX$mediaId",
                    fileName = fileName,
                    fileSize = bytes.size.toLong(),
                    mimeType = mimeType,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun uploadUriToFirestoreMedia(
        context: Context,
        db: FirebaseFirestore,
        uri: Uri,
        isImage: Boolean,
    ): Result<UploadedMediaResult> = withContext(Dispatchers.IO) {
        val (fileName, _) = queryDisplayNameAndSize(context, uri)
        val mime = context.contentResolver.getType(uri) ?: if (isImage) "image/jpeg" else "application/octet-stream"
        val bytes = if (isImage || mime.startsWith("image/")) {
            compressUriToJpegBytes(context, uri, 1280, 82)
        } else {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file."))
        uploadBytesToFirestoreMedia(
            db = db,
            bytes = bytes,
            fileName = fileName,
            mimeType = if (isImage) "image/jpeg" else mime,
        )
    }

    suspend fun resolveMediaToLocalFile(
        context: Context,
        db: FirebaseFirestore,
        mediaUrl: String,
    ): File? = withContext(Dispatchers.IO) {
        if (!mediaUrl.startsWith(FS_MEDIA_PREFIX)) return@withContext null
        val mediaId = mediaUrl.removePrefix(FS_MEDIA_PREFIX)
        val cacheDir = File(context.cacheDir, "fsmedia_cache").apply { mkdirs() }
        val existing = cacheDir.listFiles()?.firstOrNull { it.name.startsWith(mediaId) }
        if (existing != null && existing.length() > 0L) return@withContext existing

        try {
            val snap = db.collection("mediaFiles").document(mediaId).get().await()
            if (!snap.exists()) return@withContext null
            val mime = snap.getString("mimeType").orEmpty()
            val originalName = snap.getString("fileName").orEmpty()
            val nameExt = originalName.substringAfterLast('.', "").lowercase()
                .filter { it.isLetterOrDigit() }.take(8)
            val ext = when {
                nameExt.isNotEmpty() -> nameExt
                mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
                mime.contains("png") -> "png"
                mime.contains("gif") -> "gif"
                mime.contains("webp") -> "webp"
                mime.contains("mp4") -> "mp4"
                mime.contains("webm") -> "webm"
                mime.contains("quicktime") -> "mov"
                mime.contains("mp3") -> "mp3"
                mime.contains("m4a") || mime.contains("aac") || mime.contains("audio") -> "m4a"
                mime.contains("pdf") -> "pdf"
                mime.contains("text/plain") -> "txt"
                else -> "bin"
            }
            val inlineData = snap.getString("inlineData")
            val chunkCount = (snap.getLong("chunkCount") ?: 0L).toInt()
            val fullB64 = if (!inlineData.isNullOrEmpty()) {
                inlineData
            } else {
                val sb = StringBuilder()
                for (i in 0 until chunkCount) {
                    val cSnap = db.collection("mediaFiles").document(mediaId)
                        .collection("chunks").document("c_$i").get().await()
                    sb.append(cSnap.getString("data").orEmpty())
                }
                sb.toString()
            }
            if (fullB64.isEmpty()) return@withContext null
            val bytes = Base64.decode(fullB64, Base64.NO_WRAP)
            val target = File(cacheDir, "$mediaId.$ext")
            target.writeBytes(bytes)
            target
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "mediaFiles/$mediaId")
            null
        }
    }

    fun openFileWithSystemViewer(
        context: Context,
        file: File,
        mimeType: String?,
    ): Boolean {
        return try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val resolvedMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                ?: android.webkit.MimeTypeMap.getSingleton()
                    .getMimeTypeFromExtension(file.extension.lowercase())
                ?: "*/*"
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, resolvedMime)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(android.content.Intent.createChooser(intent, "Open with").apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        } catch (_: Exception) {
            false
        }
    }

    fun decodeDataUrlBitmap(dataUrl: String): Bitmap? {
        return try {
            if (!dataUrl.startsWith("data:image/")) return null
            val commaIdx = dataUrl.indexOf(',')
            if (commaIdx < 0) return null
            val bytes = Base64.decode(dataUrl.substring(commaIdx + 1), Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun createVoiceRecorder(context: Context, outputFile: File): MediaRecorder {
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return recorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(96_000)
            setAudioSamplingRate(44_100)
            setOutputFile(outputFile.absolutePath)
            prepare()
        }
    }
}

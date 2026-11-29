package com.example.ui.components

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.example.data.model.GlobalSearchHit
import com.example.data.model.ToastMessage
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.util.Formatters
import com.example.util.MediaHelper
import com.example.util.resolveFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun UserAvatar(
    name: String,
    photoUrl: String?,
    size: Dp = 44.dp,
    status: String? = null,
    isGroup: Boolean = false,
) {
    val palette = LocalSimpleChatPalette.current
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val decodedDataBmp = remember(photoUrl) {
        if (!photoUrl.isNullOrBlank() && photoUrl.startsWith("data:image/")) {
            MediaHelper.decodeDataUrlBitmap(photoUrl)
        } else {
            null
        }
    }

    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(palette.accentSoft)
                .border(1.dp, palette.glassBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when {
                decodedDataBmp != null -> Image(
                    bitmap = decodedDataBmp.asImageBitmap(),
                    contentDescription = "$name avatar",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                !photoUrl.isNullOrBlank() && photoUrl.startsWith("fsmedia://") -> {
                    ResolvedMediaImage(
                        mediaUrl = photoUrl,
                        contentDescription = "$name avatar",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                !photoUrl.isNullOrBlank() && (photoUrl.startsWith("http://") || photoUrl.startsWith("https://")) -> {
                    AsyncImage(
                        model = photoUrl,
                        contentDescription = "$name avatar",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                else -> Text(
                    text = if (isGroup) "#" else initial,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (status == "online" || status == "away") {
            val dotColor = if (status == "online") Color(0xFF22C55E) else Color(0xFFF59E0B)
            Box(
                modifier = Modifier
                    .size((size * 0.28f).coerceAtLeast(10.dp))
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(2.dp, palette.bgPrimary, CircleShape)
            )
        }
    }
}

@Composable
fun ResolvedMediaImage(
    mediaUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onBitmapLoaded: ((Bitmap) -> Unit)? = null,
) {
    val context = LocalContext.current
    val palette = LocalSimpleChatPalette.current
    var resolvedFile by remember(mediaUrl) { mutableStateOf<File?>(null) }
    var loading by remember(mediaUrl) { mutableStateOf(mediaUrl.startsWith("fsmedia://")) }
    val dataUrlBmp = remember(mediaUrl) {
        if (mediaUrl.startsWith("data:image/")) MediaHelper.decodeDataUrlBitmap(mediaUrl) else null
    }

    LaunchedEffect(mediaUrl) {
        if (mediaUrl.startsWith("fsmedia://")) {
            loading = true
            val db = resolveFirestore(context)
            resolvedFile = MediaHelper.resolveMediaToLocalFile(context, db, mediaUrl)
            loading = false
        }
    }

    when {
        dataUrlBmp != null -> {
            LaunchedEffect(dataUrlBmp) { onBitmapLoaded?.invoke(dataUrlBmp) }
            Image(
                bitmap = dataUrlBmp.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
            )
        }
        resolvedFile != null -> {
            AsyncImage(
                model = resolvedFile,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
            )
        }
        mediaUrl.startsWith("http://") || mediaUrl.startsWith("https://") -> {
            AsyncImage(
                model = mediaUrl,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
            )
        }
        loading -> {
            Box(
                modifier = modifier.background(palette.accentSoft.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = palette.accent,
                )
            }
        }
        else -> {
            Box(modifier = modifier.background(palette.bgElevated))
        }
    }
}

@Composable
fun ToastBannerOverlay(
    toasts: List<ToastMessage>,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSimpleChatPalette.current
    val active = toasts.lastOrNull()
    LaunchedEffect(active?.id) {
        if (active != null) {
            delay(3000L)
            onDismiss(active.id)
        }
    }

    AnimatedVisibility(
        visible = active != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        if (active != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (active.isError) MaterialTheme.colorScheme.error else palette.bgElevated,
                contentColor = if (active.isError) MaterialTheme.colorScheme.onError else palette.textPrimary,
                border = BorderStroke(1.dp, palette.glassBorder),
                shadowElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(active.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        if (!active.subtitle.isNullOrBlank()) {
                            Text(active.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        }
                    }
                    IconButton(onClick = { onDismiss(active.id) }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss notification")
                    }
                }
            }
        }
    }
}

@Composable
fun MediaLightboxDialog(
    mediaUrl: String,
    caption: String?,
    onAnalyzeWithAi: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onAnalyzeWithAi != null) {
                    Button(
                        onClick = onAnalyzeWithAi,
                        modifier = Modifier.testTag("lightbox_analyze_ai_button"),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ask AI")
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = Color.White)
                }
            }

            ResolvedMediaImage(
                mediaUrl = mediaUrl,
                contentDescription = caption ?: "Image preview",
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Fit,
            )

            if (!caption.isNullOrBlank()) {
                Text(
                    text = caption,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp),
                )
            }
        }
    }
}

@Composable
fun GlobalSearchDialog(
    query: String,
    onQueryChange: (String) -> Unit,
    hits: List<GlobalSearchHit>,
    onSelectConversation: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgElevated,
        title = { Text("Search Workspace", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search chats & recent messages…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("global_search_input"),
                )
                Spacer(Modifier.height(12.dp))
                if (hits.isEmpty()) {
                    Text(
                        text = if (query.isBlank()) "Type a keyword to filter conversations." else "No matching chats found.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(hits, key = { it.conversationId }) { hit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSelectConversation(hit.conversationId)
                                        onDismiss()
                                    }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hit.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        hit.preview.ifBlank { "Open conversation" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    Formatters.formatConversationTime(hit.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun ReportDialog(
    targetName: String,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgElevated,
        icon = { Icon(Icons.Rounded.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Report $targetName") },
        text = {
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Reason") },
                placeholder = { Text("Describe spam, abuse, or safety concern…") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(reason) },
                enabled = reason.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) {
                Text("Submit Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun E2eePill(modifier: Modifier = Modifier) {
    val palette = LocalSimpleChatPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = palette.accentSoft,
        border = BorderStroke(1.dp, palette.glassBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = "End-to-end encrypted",
                tint = palette.accent,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                "E2EE • P-256",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
            )
        }
    }
}

@Composable
fun ResolvedVideoPlayer(
    mediaUrl: String,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = true,
    onResolvedFile: ((File) -> Unit)? = null,
) {
    val context = LocalContext.current
    val palette = LocalSimpleChatPalette.current
    var resolvedFile by remember(mediaUrl) { mutableStateOf<File?>(null) }
    var loading by remember(mediaUrl) { mutableStateOf(mediaUrl.startsWith("fsmedia://")) }

    LaunchedEffect(mediaUrl) {
        if (mediaUrl.startsWith("fsmedia://")) {
            loading = true
            val db = resolveFirestore(context)
            val f = MediaHelper.resolveMediaToLocalFile(context, db, mediaUrl)
            resolvedFile = f
            if (f != null) onResolvedFile?.invoke(f)
            loading = false
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loading -> CircularProgressIndicator(color = palette.accent)
            resolvedFile != null || mediaUrl.startsWith("http://") || mediaUrl.startsWith("https://") -> {
                val targetPath = resolvedFile?.absolutePath ?: mediaUrl
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val mc = MediaController(ctx)
                            mc.setAnchorView(this)
                            setMediaController(mc)
                            if (resolvedFile != null) {
                                setVideoPath(targetPath)
                            } else {
                                setVideoURI(android.net.Uri.parse(targetPath))
                            }
                            setOnPreparedListener { mp: MediaPlayer ->
                                mp.isLooping = false
                                if (autoPlay) start()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> Text("Unable to load video", color = Color.White, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun VideoLightboxDialog(
    mediaUrl: String,
    caption: String?,
    mimeType: String? = "video/mp4",
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var localFile by remember { mutableStateOf<File?>(null) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (localFile != null) {
                    TextButton(onClick = {
                        val opened = MediaHelper.openFileWithSystemViewer(context, localFile!!, mimeType)
                        if (!opened) {
                            Toast.makeText(context, "No external video app available", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Externally", color = Color.White)
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close video", tint = Color.White)
                }
            }

            ResolvedVideoPlayer(
                mediaUrl = mediaUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp)),
                autoPlay = true,
                onResolvedFile = { localFile = it },
            )

            if (!caption.isNullOrBlank()) {
                Text(
                    text = caption,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp),
                )
            }
        }
    }
}

@Composable
fun DocumentAttachmentRow(
    mediaUrl: String,
    fileName: String,
    fileSize: Long?,
    mimeType: String?,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.16f))
            .clickable(enabled = !opening && mediaUrl.isNotBlank()) {
                scope.launch {
                    opening = true
                    val db = resolveFirestore(context)
                    val file = MediaHelper.resolveMediaToLocalFile(context, db, mediaUrl)
                    opening = false
                    if (file != null) {
                        val ok = MediaHelper.openFileWithSystemViewer(context, file, mimeType)
                        if (!ok) {
                            Toast.makeText(context, "No app installed to open this file type.", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "Unable to download document.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .padding(10.dp),
    ) {
        if (opening) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = textColor,
            )
        } else {
            Icon(Icons.Rounded.Description, contentDescription = "Open document", tint = textColor)
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = fileName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sizeLabel = if ((fileSize ?: 0L) > 0L) "${Formatters.formatFileSize(fileSize ?: 0L)} • " else ""
            Text(
                text = "${sizeLabel}Tap to open",
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.72f),
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = "Open attachment",
            tint = textColor.copy(alpha = 0.75f),
            modifier = Modifier.size(16.dp),
        )
    }
}

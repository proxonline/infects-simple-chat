package com.example.ui.components

import android.media.MediaPlayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChatMessage
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.util.Formatters
import com.example.util.MediaHelper
import com.example.util.StickerCatalog
import com.example.util.resolveFirestore
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageBubbleItem(
    message: ChatMessage,
    isMine: Boolean,
    isGroup: Boolean,
    isStarred: Boolean,
    bubbleStyle: String,
    compact: Boolean,
    reducedMotion: Boolean = false,
    currentUserId: String,
    onReply: (ChatMessage) -> Unit,
    onEdit: (ChatMessage) -> Unit,
    onForward: (ChatMessage) -> Unit,
    onReact: (ChatMessage, String) -> Unit,
    onVotePoll: (ChatMessage, String) -> Unit,
    onPin: (ChatMessage) -> Unit,
    onStar: (ChatMessage) -> Unit,
    onDeleteForMe: (ChatMessage) -> Unit,
    onDeleteForEveryone: (ChatMessage) -> Unit,
    onOpenImageLightbox: (String, String?) -> Unit,
    onOpenVideoLightbox: (String, String?, String?) -> Unit,
    onAnalyzeImageWithAi: (String) -> Unit,
    onOpenContactChat: (String) -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    if (message.mediaType == "system") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.glassSurface,
                border = BorderStroke(1.dp, palette.glassBorder),
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                )
            }
        }
        return
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var spoilerRevealed by remember(message.id) { mutableStateOf(!message.spoiler) }

    val cornerShape = if (bubbleStyle == "editorial") {
        RoundedCornerShape(
            topStart = 18.dp,
            topEnd = 18.dp,
            bottomStart = if (isMine) 18.dp else 4.dp,
            bottomEnd = if (isMine) 4.dp else 18.dp,
        )
    } else {
        RoundedCornerShape(20.dp)
    }

    val bubbleBg = if (isMine) palette.bubbleOut else palette.bubbleIn
    val bubbleText = if (isMine) palette.bubbleOutText else palette.bubbleInText

    val effectGlowColor = when (message.effect) {
        "celebrate" -> Color(0xFFF59E0B)
        "spotlight" -> Color(0xFF38BDF8)
        "echo" -> palette.accent
        "gentle" -> Color(0xFF34D399)
        else -> null
    }
    val effectAlpha = if (effectGlowColor != null && !reducedMotion) {
        val effTransition = rememberInfiniteTransition(label = "effect_${message.id}")
        val pulse by effTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
            label = "effectAlpha",
        )
        pulse
    } else 0.75f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 2.dp else 4.dp),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
    ) {
        if (isGroup && !isMine) {
            Text(
                text = message.senderName,
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                modifier = Modifier.padding(start = 10.dp, bottom = 2.dp),
            )
        }

        Box {
            Surface(
                shape = cornerShape,
                color = if (message.mediaType == "sticker") Color.Transparent else bubbleBg,
                contentColor = bubbleText,
                border = when {
                    effectGlowColor != null && message.mediaType != "sticker" ->
                        BorderStroke(1.5.dp, effectGlowColor.copy(alpha = effectAlpha))
                    message.mediaType == "sticker" -> null
                    !isMine -> BorderStroke(1.dp, palette.glassBorder)
                    else -> null
                },
                modifier = Modifier
                    .widthIn(min = 96.dp, max = 310.dp)
                    .combinedClickable(
                        onClick = {
                            if (message.spoiler && !spoilerRevealed) {
                                spoilerRevealed = true
                            } else if (message.mediaType == "image" && !message.mediaUrl.isNullOrBlank()) {
                                onOpenImageLightbox(message.mediaUrl, message.text.ifBlank { null })
                            } else if (message.mediaType == "video" && !message.mediaUrl.isNullOrBlank()) {
                                onOpenVideoLightbox(message.mediaUrl, message.text.ifBlank { null }, message.mimeType)
                            } else {
                                menuExpanded = true
                            }
                        },
                        onLongClick = { menuExpanded = true },
                    ),
            ) {
                Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                    if (message.forwardedFrom != null) {
                        Text(
                            text = "Forwarded from ${message.forwardedFrom.senderName}",
                            style = MaterialTheme.typography.labelSmall,
                            fontStyle = FontStyle.Italic,
                            color = bubbleText.copy(alpha = 0.72f),
                        )
                        Spacer(Modifier.height(3.dp))
                    }

                    if (message.replyTo != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    message.replyTo.senderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isMine) bubbleText else palette.accent,
                                )
                                Text(
                                    message.replyTo.previewText,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = bubbleText.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }

                    if (message.deletedForEveryone) {
                        Text(
                            text = "This message was deleted",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = bubbleText.copy(alpha = 0.65f),
                        )
                    } else if (!spoilerRevealed) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.25f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Spoiler hidden • Tap to reveal", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        when (message.mediaType) {
                            "sticker" -> StickerBubbleContent(message.stickerId, message.stickerLabel)
                            "gif" -> GifPresetBubbleContent(message.stickerId, message.text)
                            "image" -> {
                                if (!message.mediaUrl.isNullOrBlank()) {
                                    ResolvedMediaImage(
                                        mediaUrl = message.mediaUrl,
                                        contentDescription = "Shared photo",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 120.dp, max = 240.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                    )
                                }
                                if (message.text.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(message.text, style = MaterialTheme.typography.bodyMedium, color = bubbleText)
                                }
                            }
                            "audio" -> VoiceMessageContent(
                                mediaUrl = message.mediaUrl.orEmpty(),
                                durationSec = message.audioDuration ?: 0L,
                                tintColor = bubbleText,
                            )
                            "video" -> {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.24f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !message.mediaUrl.isNullOrBlank()) {
                                            onOpenVideoLightbox(
                                                message.mediaUrl.orEmpty(),
                                                message.text.ifBlank { null },
                                                message.mimeType,
                                            )
                                        },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(12.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.PlayCircleFilled,
                                            contentDescription = "Play video",
                                            tint = bubbleText,
                                            modifier = Modifier.size(36.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                message.fileName ?: "Video Clip",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val sizeTxt = if ((message.fileSize ?: 0L) > 0L) {
                                                "${Formatters.formatFileSize(message.fileSize ?: 0L)} • "
                                            } else ""
                                            Text(
                                                "${sizeTxt}Tap to play",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = bubbleText.copy(alpha = 0.78f),
                                            )
                                        }
                                    }
                                }
                                if (message.text.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(message.text, style = MaterialTheme.typography.bodyMedium, color = bubbleText)
                                }
                            }
                            "document" -> {
                                DocumentAttachmentRow(
                                    mediaUrl = message.mediaUrl.orEmpty(),
                                    fileName = message.fileName ?: "Document",
                                    fileSize = message.fileSize,
                                    mimeType = message.mimeType,
                                    textColor = bubbleText,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (message.text.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(message.text, style = MaterialTheme.typography.bodyMedium, color = bubbleText)
                                }
                            }
                            "poll" -> PollBubbleContent(
                                message = message,
                                currentUserId = currentUserId,
                                textColor = bubbleText,
                                accentColor = if (isMine) bubbleText else palette.accent,
                                onVote = { optionId -> onVotePoll(message, optionId) },
                            )
                            "location" -> {
                                val loc = message.location
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (loc != null) {
                                                runCatching {
                                                    uriHandler.openUri("https://maps.google.com/?q=${loc.lat},${loc.lng}")
                                                }
                                            }
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = bubbleText)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(loc?.label?.ifBlank { "Shared Location" } ?: "Location", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                            if (loc != null) {
                                                Text(
                                                    "${"%.4f".format(loc.lat)}, ${"%.4f".format(loc.lng)} • Tap to view",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = bubbleText.copy(alpha = 0.78f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            "contact" -> {
                                val sc = message.sharedContact
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { if (sc != null) onOpenContactChat(sc.uid) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.Person, contentDescription = null, tint = bubbleText)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(sc?.displayName ?: "Shared Contact", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                            Text("@${sc?.username.orEmpty()} • Tap to chat", style = MaterialTheme.typography.labelSmall, color = bubbleText.copy(alpha = 0.78f))
                                        }
                                    }
                                }
                            }
                            else -> {
                                Text(message.text, style = MaterialTheme.typography.bodyMedium, color = bubbleText)
                                if (message.linkPreview != null) {
                                    Spacer(Modifier.height(8.dp))
                                    val lp = message.linkPreview
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.Black.copy(alpha = 0.16f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                runCatching { uriHandler.openUri(lp.url) }
                                            },
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(lp.siteName.ifBlank { "Link" }, style = MaterialTheme.typography.labelSmall, color = bubbleText.copy(alpha = 0.78f))
                                            }
                                            Text(lp.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            if (lp.description.isNotBlank()) {
                                                Text(lp.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = bubbleText.copy(alpha = 0.78f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!message.effect.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "✦ ${message.effect.replaceFirstChar { it.uppercase() }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = bubbleText.copy(alpha = 0.75f),
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        if (message.pinned) {
                            Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", modifier = Modifier.size(12.dp), tint = bubbleText.copy(alpha = 0.78f))
                            Spacer(Modifier.width(4.dp))
                        }
                        if (isStarred) {
                            Icon(Icons.Rounded.Star, contentDescription = "Starred", modifier = Modifier.size(12.dp), tint = Color(0xFFFBBF24))
                            Spacer(Modifier.width(4.dp))
                        }
                        if (message.encrypted) {
                            Icon(Icons.Rounded.Lock, contentDescription = "Encrypted", modifier = Modifier.size(11.dp), tint = bubbleText.copy(alpha = 0.72f))
                            Spacer(Modifier.width(4.dp))
                        }
                        if (message.edited) {
                            Text("edited • ", style = MaterialTheme.typography.labelSmall, color = bubbleText.copy(alpha = 0.72f))
                        }
                        Text(
                            text = Formatters.formatTimeShort(message.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = bubbleText.copy(alpha = 0.78f),
                        )
                        if (isMine && !message.deletedForEveryone) {
                            Spacer(Modifier.width(4.dp))
                            val readByOthers = message.readBy.any { it != currentUserId }
                            Icon(
                                imageVector = if (readByOthers) Icons.Rounded.DoneAll else Icons.Rounded.Check,
                                contentDescription = if (readByOthers) "Read" else "Sent",
                                modifier = Modifier.size(14.dp),
                                tint = if (readByOthers) Color(0xFF38BDF8) else bubbleText.copy(alpha = 0.75f),
                            )
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("❤️", "👍", "😂", "🔥", "🥂", "🙏").forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 20.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    onReact(message, emoji)
                                    menuExpanded = false
                                }
                                .padding(4.dp),
                        )
                    }
                }
                DropdownMenuItem(text = { Text("Reply") }, onClick = { menuExpanded = false; onReply(message) })
                if (message.text.isNotBlank()) {
                    DropdownMenuItem(text = { Text("Copy Text") }, onClick = {
                        clipboard.setText(AnnotatedString(message.text))
                        menuExpanded = false
                    })
                }
                if (isMine && !message.deletedForEveryone && message.mediaType in listOf("text", "link")) {
                    DropdownMenuItem(text = { Text("Edit") }, onClick = { menuExpanded = false; onEdit(message) })
                }
                if (message.mediaType == "image" && !message.mediaUrl.isNullOrBlank()) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                        text = { Text("Ask AI About Photo") },
                        onClick = { menuExpanded = false; onAnalyzeImageWithAi(message.mediaUrl) },
                    )
                }
                DropdownMenuItem(text = { Text("Forward") }, onClick = { menuExpanded = false; onForward(message) })
                DropdownMenuItem(text = { Text(if (message.pinned) "Unpin" else "Pin") }, onClick = { menuExpanded = false; onPin(message) })
                DropdownMenuItem(text = { Text(if (isStarred) "Unstar" else "Star") }, onClick = { menuExpanded = false; onStar(message) })
                DropdownMenuItem(text = { Text("Delete for Me") }, onClick = { menuExpanded = false; onDeleteForMe(message) })
                if (isMine && !message.deletedForEveryone) {
                    DropdownMenuItem(
                        text = { Text("Delete for Everyone", color = MaterialTheme.colorScheme.error) },
                        onClick = { menuExpanded = false; onDeleteForEveryone(message) },
                    )
                }
            }
        }

        if (message.reactions.isNotEmpty()) {
            Spacer(Modifier.height(3.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                message.reactions.forEach { (emoji, uids) ->
                    if (uids.isNotEmpty()) {
                        val reactedByMe = currentUserId in uids
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (reactedByMe) palette.accentSoft else palette.glassSurface,
                            border = BorderStroke(1.dp, if (reactedByMe) palette.accent else palette.glassBorder),
                            modifier = Modifier.clickable { onReact(message, emoji) },
                        ) {
                            Text(
                                text = "$emoji ${uids.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StickerBubbleContent(stickerId: String?, fallbackLabel: String?) {
    val item = StickerCatalog.getStickerById(stickerId)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(item?.bgHex ?: 0xFF1D1912),
        border = BorderStroke(1.dp, Color(item?.accentHex ?: 0xFFC5A46D).copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(item?.emoji ?: "✨", fontSize = 44.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                text = item?.subtitle ?: fallbackLabel ?: "STICKER",
                style = MaterialTheme.typography.labelSmall,
                color = Color(item?.accentHex ?: 0xFFC5A46D),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun GifPresetBubbleContent(presetId: String?, fallbackText: String) {
    val preset = StickerCatalog.getGifPresetById(presetId)
    val inf = rememberInfiniteTransition(label = "gifPulse")
    val alphaAnim by inf.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "gifAlpha",
    )
    val bg1 = Color(preset?.bg1Hex ?: 0xFF1A1610)
    val bg2 = Color(preset?.bg2Hex ?: 0xFF3B2D18)
    val accent = Color(preset?.accentHex ?: 0xFFE4C284)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(listOf(bg1, bg2)))
            .border(1.5.dp, accent.copy(alpha = alphaAnim), RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(preset?.emoji ?: "🎉", fontSize = 36.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                text = preset?.caption ?: fallbackText,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Text("GIF", style = MaterialTheme.typography.labelSmall, color = accent)
        }
    }
}

@Composable
private fun VoiceMessageContent(
    mediaUrl: String,
    durationSec: Long,
    tintColor: Color,
) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(mediaUrl) {
        onDispose {
            player?.release()
            player = null
        }
    }

    LaunchedEffect(playing) {
        while (playing) {
            val mp = player
            if (mp != null && mp.duration > 0) {
                progress = mp.currentPosition.toFloat() / mp.duration.toFloat()
            }
            delay(200L)
        }
    }

    LaunchedEffect(playing) {
        if (playing && player == null && mediaUrl.isNotBlank()) {
            val db = resolveFirestore(context)
            val file = MediaHelper.resolveMediaToLocalFile(context, db, mediaUrl)
            if (file != null) {
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    prepare()
                    setOnCompletionListener {
                        playing = false
                        progress = 0f
                    }
                    start()
                }
                player = mp
            } else {
                playing = false
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.widthIn(min = 190.dp, max = 250.dp),
    ) {
        IconButton(
            onClick = {
                val mp = player
                if (mp != null) {
                    if (playing) {
                        mp.pause()
                        playing = false
                    } else {
                        mp.start()
                        playing = true
                    }
                } else {
                    playing = true
                }
            },
        ) {
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Pause voice note" else "Play voice note",
                tint = tintColor,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            LinearProgressIndicator(
                progress = { progress },
                color = tintColor,
                trackColor = tintColor.copy(alpha = 0.28f),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Voice note • ${Formatters.formatDuration(durationSec)}",
                style = MaterialTheme.typography.labelSmall,
                color = tintColor.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun PollBubbleContent(
    message: ChatMessage,
    currentUserId: String,
    textColor: Color,
    accentColor: Color,
    onVote: (String) -> Unit,
) {
    val poll = message.poll ?: return
    val totalVotes = message.pollVotes.values.sumOf { it.size }.coerceAtLeast(1)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(poll.question, style = MaterialTheme.typography.titleMedium, color = textColor)
        Text(
            if (poll.allowMultiple) "Multiple choices allowed" else "Single choice poll",
            style = MaterialTheme.typography.labelSmall,
            color = textColor.copy(alpha = 0.72f),
        )
        Spacer(Modifier.height(8.dp))
        poll.options.forEach { opt ->
            val voters = message.pollVotes[opt.id].orEmpty()
            val votedByMe = currentUserId in voters
            val ratio = voters.size.toFloat() / totalVotes.toFloat()
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (votedByMe) Color.Black.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.14f),
                border = if (votedByMe) BorderStroke(1.dp, accentColor) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clickable { onVote(opt.id) },
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(opt.text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text("${voters.size}", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { if (message.pollVotes.isEmpty()) 0f else ratio },
                        color = accentColor,
                        trackColor = textColor.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

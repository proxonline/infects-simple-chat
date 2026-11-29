package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.media.MediaRecorder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.ChatMessage
import com.example.data.model.PublicUser
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.util.Formatters
import com.example.util.GifPreset
import com.example.util.MediaHelper
import com.example.util.StickerCatalog
import com.example.util.StickerItem
import com.example.util.StickerPack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun MessageComposerBar(
    draftText: String,
    replyTo: ChatMessage?,
    editingMsg: ChatMessage?,
    selectedEffect: String?,
    isSpoiler: Boolean,
    sending: Boolean,
    isGroup: Boolean,
    groupMembers: List<PublicUser>,
    allUsers: List<PublicUser>,
    onDraftChange: (String) -> Unit,
    onClearReplyOrEdit: () -> Unit,
    onToggleEffect: (String) -> Unit,
    onToggleSpoiler: () -> Unit,
    onSendText: () -> Unit,
    onSendMediaUri: (Uri, Boolean) -> Unit,
    onSendVoiceNote: (File, Long) -> Unit,
    onSendSticker: (StickerItem) -> Unit,
    onSendGifPreset: (GifPreset) -> Unit,
    onSendPoll: (String, List<String>, Boolean) -> Unit,
    onSendLocation: (Double, Double, String) -> Unit,
    onSendContact: (PublicUser) -> Unit,
    onPolishDraft: suspend (String, String) -> Result<String>,
    onErrorToast: (String) -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showExtras by remember { mutableStateOf(false) }
    var showStickerStudio by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }
    var showEffectMenu by remember { mutableStateOf(false) }
    var showAiMenu by remember { mutableStateOf(false) }

    // Voice recording state
    var isRecording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableLongStateOf(0L) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordSeconds = 0L
            while (isRecording) {
                delay(1000L)
                recordSeconds++
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.release() }
        }
    }

    fun startRecordingInternal() {
        try {
            val out = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val mr = MediaHelper.createVoiceRecorder(context, out)
            mr.start()
            recorder = mr
            recordFile = out
            isRecording = true
        } catch (e: Exception) {
            onErrorToast("Microphone unavailable: ${e.localizedMessage ?: "Error"}")
        }
    }

    fun stopAndSendRecording() {
        val mr = recorder
        val file = recordFile
        val secs = recordSeconds.coerceAtLeast(1L)
        isRecording = false
        recorder = null
        recordFile = null
        runCatching {
            mr?.stop()
            mr?.release()
        }
        if (file != null && file.exists() && file.length() > 0L) {
            onSendVoiceNote(file, secs)
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecordingInternal()
        else onErrorToast("Microphone permission is needed to record voice notes.")
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            shareCurrentLocation(context, onSendLocation, onErrorToast)
        } else {
            onErrorToast("Location permission denied.")
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendMediaUri(uri, true)
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendMediaUri(uri, false)
    }

    val docPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onSendMediaUri(uri, false)
    }

    // Group @mention autocomplete
    val mentionQuery = remember(draftText, isGroup) {
        if (!isGroup) null
        else {
            val idx = draftText.lastIndexOf('@')
            if (idx >= 0 && (idx == 0 || draftText[idx - 1].isWhitespace())) {
                val tail = draftText.substring(idx + 1)
                if (!tail.contains(' ')) tail.lowercase() else null
            } else null
        }
    }
    val mentionMatches = remember(mentionQuery, groupMembers) {
        if (mentionQuery == null) emptyList()
        else groupMembers.filter {
            it.username.lowercase().contains(mentionQuery) ||
                it.displayName.lowercase().contains(mentionQuery)
        }.take(5)
    }

    GlassSurface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        elevated = true,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // @Mention autocomplete dropdown
            if (mentionMatches.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    mentionMatches.forEach { member ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                val idx = draftText.lastIndexOf('@')
                                val replaced = draftText.substring(0, idx) + "@${member.username} "
                                onDraftChange(replaced)
                            },
                            label = { Text("@${member.username}") },
                        )
                    }
                }
            }

            // Reply or Edit Banner
            if (replyTo != null || editingMsg != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.accentSoft)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (editingMsg != null) "Editing message" else "Replying to ${replyTo?.senderName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = (editingMsg?.text ?: replyTo?.text).orEmpty().ifBlank { "[attachment]" },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onClearReplyOrEdit) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel reply or edit", modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Active Effect / Spoiler Chips + AI Polish
            if (selectedEffect != null || isSpoiler || draftText.trim().length > 4) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selectedEffect != null) {
                        FilterChip(
                            selected = true,
                            onClick = { onToggleEffect(selectedEffect) },
                            label = { Text("Effect: $selectedEffect ✕") },
                        )
                    }
                    if (isSpoiler) {
                        FilterChip(
                            selected = true,
                            onClick = onToggleSpoiler,
                            label = { Text("Spoiler Blur ✕") },
                        )
                    }
                    if (draftText.trim().length > 4) {
                        Box {
                            OutlinedButton(
                                onClick = { showAiMenu = true },
                                modifier = Modifier.height(32.dp),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("AI Polish", style = MaterialTheme.typography.labelSmall)
                            }
                            DropdownMenu(expanded = showAiMenu, onDismissRequest = { showAiMenu = false }) {
                                listOf(
                                    "Make it warmer and friendlier" to "Warmer",
                                    "Make it crisp and professional" to "Professional",
                                    "Make it concise and shorter" to "Shorter",
                                ).forEach { (instruction, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            showAiMenu = false
                                            val cur = draftText
                                            scope.launch {
                                                onPolishDraft(cur, instruction)
                                                    .onSuccess { onDraftChange(it) }
                                                    .onFailure { onErrorToast("AI polish unavailable: ${it.localizedMessage}") }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Extras Drawer Row
            if (showExtras) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ComposerExtraAction(Icons.Rounded.Image, "Photo") {
                        showExtras = false
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    ComposerExtraAction(Icons.Rounded.Videocam, "Video") {
                        showExtras = false
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }
                    ComposerExtraAction(Icons.Rounded.AttachFile, "File") {
                        showExtras = false
                        docPicker.launch("*/*")
                    }
                    ComposerExtraAction(Icons.Rounded.EmojiEmotions, "Stickers & GIF") {
                        showExtras = false
                        showStickerStudio = true
                    }
                    ComposerExtraAction(Icons.Rounded.Poll, "Poll") {
                        showExtras = false
                        showPollDialog = true
                    }
                    ComposerExtraAction(Icons.Rounded.LocationOn, "Location") {
                        showExtras = false
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                            shareCurrentLocation(context, onSendLocation, onErrorToast)
                        } else {
                            locationPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                    }
                    ComposerExtraAction(Icons.Rounded.PersonAdd, "Contact") {
                        showExtras = false
                        showContactDialog = true
                    }
                    ComposerExtraAction(Icons.Rounded.VisibilityOff, if (isSpoiler) "Unblur" else "Spoiler") {
                        onToggleSpoiler()
                    }
                    Box {
                        ComposerExtraAction(Icons.Rounded.Celebration, "Effect") {
                            showEffectMenu = true
                        }
                        DropdownMenu(expanded = showEffectMenu, onDismissRequest = { showEffectMenu = false }) {
                            listOf("celebrate", "echo", "spotlight", "gentle").forEach { eff ->
                                DropdownMenuItem(
                                    text = { Text(eff.replaceFirstChar { it.uppercase() }) },
                                    onClick = {
                                        onToggleEffect(eff)
                                        showEffectMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Main Input Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { showExtras = !showExtras },
                    modifier = Modifier.testTag("composer_extras_button"),
                ) {
                    Icon(
                        if (showExtras) Icons.Rounded.Close else Icons.Rounded.Add,
                        contentDescription = "Attachments and tools",
                        tint = palette.accent,
                    )
                }

                if (isRecording) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Recording voice note • ${Formatters.formatDuration(recordSeconds)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { stopAndSendRecording() },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop and send voice note")
                    }
                } else {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = onDraftChange,
                        placeholder = { Text("Message…") },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        colors = glassTextFieldColors(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("message_input"),
                    )
                    Spacer(Modifier.width(8.dp))
                    if (draftText.isBlank() && editingMsg == null) {
                        IconButton(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    startRecordingInternal()
                                } else {
                                    audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.accentSoft)
                                .testTag("voice_record_button"),
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = "Record voice note", tint = palette.accent)
                        }
                    } else {
                        Button(
                            onClick = onSendText,
                            enabled = !sending && draftText.isNotBlank(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentContrast),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("send_message_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message")
                        }
                    }
                }
            }
        }
    }

    if (showStickerStudio) {
        StickerAndGifPickerDialog(
            onSelectSticker = {
                showStickerStudio = false
                onSendSticker(it)
            },
            onSelectGif = {
                showStickerStudio = false
                onSendGifPreset(it)
            },
            onDismiss = { showStickerStudio = false },
        )
    }

    if (showPollDialog) {
        CreatePollDialog(
            onCreate = { q, opts, multi ->
                showPollDialog = false
                onSendPoll(q, opts, multi)
            },
            onDismiss = { showPollDialog = false },
        )
    }

    if (showContactDialog) {
        AlertDialog(
            onDismissRequest = { showContactDialog = false },
            containerColor = palette.bgElevated,
            title = { Text("Share Contact") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(allUsers, key = { it.uid }) { u ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showContactDialog = false
                                    onSendContact(u)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            UserAvatar(u.displayName, u.photoURL, size = 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(u.displayName, style = MaterialTheme.typography.titleMedium)
                                Text("@${u.username}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showContactDialog = false }) { Text("Close") } },
        )
    }
}

@SuppressLint("MissingPermission")
private fun shareCurrentLocation(
    context: Context,
    onSendLocation: (Double, Double, String) -> Unit,
    onError: (String) -> Unit,
) {
    try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val loc = lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        if (loc != null) {
            onSendLocation(loc.latitude, loc.longitude, "Current Location")
        } else {
            onError("Device GPS fix unavailable yet. Try outdoors or enable location services.")
        }
    } catch (e: Exception) {
        onError("Could not read location: ${e.localizedMessage}")
    }
}

@Composable
private fun ComposerExtraAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = palette.accentSoft,
            modifier = Modifier.size(42.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = palette.accent, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
    }
}

@Composable
private fun StickerAndGifPickerDialog(
    onSelectSticker: (StickerItem) -> Unit,
    onSelectGif: (GifPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    var showGifs by remember { mutableStateOf(false) }
    var activePack by remember { mutableStateOf(StickerPack.ATELIER) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgElevated,
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showGifs, onClick = { showGifs = false }, label = { Text("Stickers") })
                FilterChip(selected = showGifs, onClick = { showGifs = true }, label = { Text("GIF Studio") })
            }
        },
        text = {
            Column {
                if (!showGifs) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StickerPack.entries.forEach { pack ->
                            FilterChip(
                                selected = activePack == pack,
                                onClick = { activePack = pack },
                                label = { Text(pack.label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val filtered = StickerCatalog.STICKERS.filter { it.pack == activePack }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.heightIn(max = 280.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it.id }) { st ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(st.bgHex),
                                border = BorderStroke(1.dp, Color(st.accentHex).copy(alpha = 0.5f)),
                                modifier = Modifier.clickable { onSelectSticker(st) },
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(st.emoji, fontSize = 26.sp)
                                    Text(st.subtitle, style = MaterialTheme.typography.labelSmall, color = Color(st.accentHex), maxLines = 1)
                                }
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.heightIn(max = 300.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(StickerCatalog.GIF_PRESETS, key = { it.id }) { gif ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(gif.bg2Hex),
                                border = BorderStroke(1.dp, Color(gif.accentHex).copy(alpha = 0.55f)),
                                modifier = Modifier.clickable { onSelectGif(gif) },
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(gif.emoji, fontSize = 26.sp)
                                    Text(gif.caption, style = MaterialTheme.typography.labelLarge, color = Color.White)
                                    Text(gif.title, style = MaterialTheme.typography.labelSmall, color = Color(gif.accentHex), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun CreatePollDialog(
    onCreate: (String, List<String>, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var allowMultiple by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgElevated,
        title = { Text("Create Poll") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Question") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                options.forEachIndexed { idx, txt ->
                    OutlinedTextField(
                        value = txt,
                        onValueChange = { options[idx] = it },
                        label = { Text("Option ${idx + 1}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (options.size < 5) {
                    TextButton(onClick = { options.add("") }) {
                        Text("+ Add option")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowMultiple, onCheckedChange = { allowMultiple = it })
                    Text("Allow multiple answers", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(question, options.toList(), allowMultiple) },
                enabled = question.isNotBlank() && options.count { it.isNotBlank() } >= 2,
            ) {
                Text("Post Poll")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

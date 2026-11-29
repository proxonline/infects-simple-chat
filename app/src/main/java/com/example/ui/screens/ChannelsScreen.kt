package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.example.R
import com.example.data.model.Channel
import com.example.data.model.ChannelPost
import com.example.data.model.UiState
import com.example.ui.components.DocumentAttachmentRow
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.MediaLightboxDialog
import com.example.ui.components.ResolvedMediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.components.VideoLightboxDialog
import com.example.ui.components.glassTextFieldColors
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChannelsScreen(
    channelsState: UiState<List<Channel>>,
    activeChannelId: String?,
    postsState: UiState<List<ChannelPost>>,
    isSubscribed: Boolean,
    currentUserId: String,
    onSelectChannel: (String?) -> Unit,
    onCreateChannel: (String, String, Boolean) -> Unit,
    onJoinChannelByCode: (String) -> Unit,
    onToggleSubscribe: (Channel, Boolean) -> Unit,
    onCreatePost: (String, String, Uri?) -> Unit,
    onReactPost: (String, ChannelPost, String) -> Unit,
    onPinPost: (String, ChannelPost) -> Unit,
    onDeletePost: (String, String) -> Unit,
    onShowToast: (String) -> Unit = {},
) {
    val palette = LocalSimpleChatPalette.current
    val clipboard = LocalClipboardManager.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var imageLightbox by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var videoLightbox by remember { mutableStateOf<Pair<String, String?>?>(null) }

    val allChannels = (channelsState as? UiState.Success)?.data.orEmpty()
    val activeChannel = allChannels.firstOrNull { it.id == activeChannelId }

    if (activeChannel != null) {
        BackHandler { onSelectChannel(null) }
        val isAdmin = activeChannel.ownerId == currentUserId || currentUserId in activeChannel.adminUids
        var postDraft by remember { mutableStateOf("") }
        var pickedUri by remember { mutableStateOf<Uri?>(null) }
        var showAttachMenu by remember { mutableStateOf(false) }

        val photoPicker = rememberLauncherForActivityResult(
            ActivityResultContracts.PickVisualMedia()
        ) { uri -> if (uri != null) pickedUri = uri }

        val videoPicker = rememberLauncherForActivityResult(
            ActivityResultContracts.PickVisualMedia()
        ) { uri -> if (uri != null) pickedUri = uri }

        val docPicker = rememberLauncherForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri -> if (uri != null) pickedUri = uri }

        Column(modifier = Modifier.fillMaxSize()) {
            GlassSurface(
                shape = RoundedCornerShape(18.dp),
                elevated = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { onSelectChannel(null) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to channels", tint = palette.textPrimary)
                    }
                    UserAvatar(activeChannel.name, activeChannel.photoURL, size = 40.dp, isGroup = true)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activeChannel.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${activeChannel.subscriberCount} subscribers • ${if (activeChannel.publicChannel) "Public" else "Private"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                        )
                    }
                    if (!activeChannel.inviteCode.isNullOrBlank()) {
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(activeChannel.inviteCode))
                            onShowToast("Channel code copied: ${activeChannel.inviteCode}")
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy invite code", tint = palette.accent)
                        }
                    }
                    if (!isAdmin) {
                        OutlinedButton(onClick = { onToggleSubscribe(activeChannel, !isSubscribed) }) {
                            Text(if (isSubscribed) "Subscribed" else "Subscribe", color = palette.textPrimary)
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (postsState) {
                    is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                    is UiState.Error -> Text(postsState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                    is UiState.Success -> {
                        if (postsState.data.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No broadcasts published yet.", color = palette.textSecondary)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(postsState.data, key = { it.id }) { post ->
                                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(post.authorName, style = MaterialTheme.typography.labelLarge, color = palette.accent)
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (post.pinned) {
                                                        Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = palette.accent, modifier = Modifier.size(15.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                    }
                                                    Text(Formatters.formatTimeShort(post.createdAt), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                                    if (isAdmin) {
                                                        IconButton(onClick = { onPinPost(activeChannel.id, post) }) {
                                                            Icon(Icons.Rounded.PushPin, contentDescription = "Pin post", modifier = Modifier.size(16.dp))
                                                        }
                                                        IconButton(onClick = { onDeletePost(activeChannel.id, post.id) }) {
                                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete post", modifier = Modifier.size(16.dp))
                                                        }
                                                    }
                                                }
                                            }
                                            if (!post.mediaUrl.isNullOrBlank()) {
                                                Spacer(Modifier.height(8.dp))
                                                when (post.mediaType) {
                                                    "video" -> {
                                                        Surface(
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = palette.accentSoft,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clickable { videoLightbox = post.mediaUrl to post.text.ifBlank { null } },
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                modifier = Modifier.padding(12.dp),
                                                            ) {
                                                                Icon(Icons.Rounded.PlayCircleFilled, contentDescription = "Play video", tint = palette.accent, modifier = Modifier.size(34.dp))
                                                                Spacer(Modifier.width(10.dp))
                                                                Column {
                                                                    Text(post.fileName ?: "Video Broadcast", style = MaterialTheme.typography.titleMedium)
                                                                    Text("Tap to play video", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                                                }
                                                            }
                                                        }
                                                    }
                                                    "document" -> {
                                                        DocumentAttachmentRow(
                                                            mediaUrl = post.mediaUrl,
                                                            fileName = post.fileName ?: "Document",
                                                            fileSize = null,
                                                            mimeType = null,
                                                            textColor = palette.textPrimary,
                                                            modifier = Modifier.fillMaxWidth(),
                                                        )
                                                    }
                                                    else -> {
                                                        ResolvedMediaImage(
                                                            mediaUrl = post.mediaUrl,
                                                            contentDescription = "Broadcast attachment",
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .heightIn(max = 220.dp)
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .clickable { imageLightbox = post.mediaUrl to post.text.ifBlank { null } },
                                                        )
                                                    }
                                                }
                                            }
                                            if (post.text.isNotBlank()) {
                                                Spacer(Modifier.height(6.dp))
                                                Text(post.text, style = MaterialTheme.typography.bodyLarge)
                                            }
                                            if (activeChannel.reactionsEnabled) {
                                                Spacer(Modifier.height(8.dp))
                                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    listOf("❤️", "🔥", "👏", "🥂").forEach { emoji ->
                                                        val count = post.reactions[emoji]?.size ?: 0
                                                        val mine = currentUserId in post.reactions[emoji].orEmpty()
                                                        Surface(
                                                            shape = RoundedCornerShape(999.dp),
                                                            color = if (mine) palette.accentSoft else palette.bgElevated,
                                                            border = BorderStroke(1.dp, if (mine) palette.accent else palette.glassBorder),
                                                            modifier = Modifier.clickable { onReactPost(activeChannel.id, post, emoji) },
                                                        ) {
                                                            Text(
                                                                text = if (count > 0) "$emoji $count" else emoji,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isAdmin) {
                GlassSurface(
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    elevated = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            IconButton(onClick = { showAttachMenu = true }) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = "Attach media or file", tint = palette.accent)
                            }
                            DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                    text = { Text("Photo") },
                                    onClick = {
                                        showAttachMenu = false
                                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Videocam, contentDescription = null) },
                                    text = { Text("Video") },
                                    onClick = {
                                        showAttachMenu = false
                                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                    },
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.AttachFile, contentDescription = null) },
                                    text = { Text("Document / File") },
                                    onClick = {
                                        showAttachMenu = false
                                        docPicker.launch("*/*")
                                    },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = postDraft,
                            onValueChange = { postDraft = it },
                            placeholder = { Text(if (pickedUri != null) "Add caption for attachment…" else "Broadcast to subscribers…") },
                            maxLines = 3,
                            shape = RoundedCornerShape(20.dp),
                            colors = glassTextFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val t = postDraft
                                val u = pickedUri
                                postDraft = ""
                                pickedUri = null
                                onCreatePost(activeChannel.id, t, u)
                            },
                            enabled = postDraft.isNotBlank() || pickedUri != null,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Broadcast")
                        }
                    }
                }
            }
        }
        if (imageLightbox != null) {
            MediaLightboxDialog(
                mediaUrl = imageLightbox!!.first,
                caption = imageLightbox!!.second,
                onDismiss = { imageLightbox = null },
            )
        }
        if (videoLightbox != null) {
            VideoLightboxDialog(
                mediaUrl = videoLightbox!!.first,
                caption = videoLightbox!!.second,
                onDismiss = { videoLightbox = null },
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Channels", style = MaterialTheme.typography.headlineLarge, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Editorial Broadcast Feeds", style = MaterialTheme.typography.labelSmall, color = palette.accent, maxLines = 1)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showJoinDialog = true },
                    border = BorderStroke(1.dp, palette.glassBorder),
                    modifier = Modifier.testTag("join_channel_button"),
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = "Join channel via invite code", tint = palette.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Join", color = palette.textPrimary)
                }
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentContrast),
                    modifier = Modifier.testTag("create_channel_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Create")
                }
            }
        }

        when (channelsState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
            is UiState.Error -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(channelsState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            }
            is UiState.Success -> {
                if (channelsState.data.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Icon(Icons.Rounded.Campaign, contentDescription = null, tint = palette.accent, modifier = Modifier.size(44.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.empty_channels), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(channelsState.data, key = { it.id }) { ch ->
                            GlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectChannel(ch.id) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(ch.name, ch.photoURL, size = 46.dp, isGroup = true)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ch.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (ch.description.isNotBlank()) {
                                            Text(ch.description, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(
                                            "${ch.subscriberCount} subscribers • ${if (ch.publicChannel) "Public" else "Private"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.accent,
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(80.dp)) }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var isPublic by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = palette.bgElevated,
            title = { Text("Create Broadcast Channel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Channel Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isPublic, onCheckedChange = { isPublic = it })
                        Text("Public Channel (discoverable in directory)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateDialog = false
                        onCreateChannel(name, desc, isPublic)
                    },
                    enabled = name.isNotBlank(),
                ) {
                    Text("Create")
                }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
        )
    }

    if (showJoinDialog) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            containerColor = palette.bgElevated,
            title = { Text("Join Channel via Code") },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Invite Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showJoinDialog = false
                        onJoinChannelByCode(code)
                    },
                    enabled = code.trim().length >= 3,
                ) {
                    Text("Join")
                }
            },
            dismissButton = { TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") } },
        )
    }
}

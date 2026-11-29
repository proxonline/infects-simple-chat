package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextOverflow
import com.example.R
import com.example.data.model.StatusStory
import com.example.data.model.UiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.ResolvedMediaImage
import com.example.ui.components.ResolvedVideoPlayer
import com.example.ui.components.UserAvatar
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.util.Formatters

private val STORY_SWATCHES = listOf(
    "#1B1134" to Color(0xFF1B1134),
    "#3B1D3D" to Color(0xFF3B1D3D),
    "#0F2922" to Color(0xFF0F2922),
    "#101C3B" to Color(0xFF101C3B),
    "#3B2D18" to Color(0xFF3B2D18),
    "#280D14" to Color(0xFF280D14),
)

@Composable
fun StatusScreen(
    statusesState: UiState<List<StatusStory>>,
    currentUserId: String,
    onCreateTextStatus: (String, String, String) -> Unit,
    onCreateMediaStatus: (Uri, String, String, Boolean) -> Unit,
    onMarkViewed: (String) -> Unit,
    onReactStatus: (StatusStory, String) -> Unit,
    onDeleteStatus: (String) -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    var showTextCreator by remember { mutableStateOf(false) }
    var activeStory by remember { mutableStateOf<StatusStory?>(null) }
    var pickedMediaUri by remember { mutableStateOf<Uri?>(null) }
    var pickedIsVideo by remember { mutableStateOf(false) }
    var mediaCaption by remember { mutableStateOf("") }
    var mediaAudience by remember { mutableStateOf("everyone") }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedIsVideo = false
            pickedMediaUri = uri
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedIsVideo = true
            pickedMediaUri = uri
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 12.dp),
        ) {
            Text(
                text = "Status",
                style = MaterialTheme.typography.headlineLarge,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "24-Hour Disappearing Stories",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    border = BorderStroke(1.dp, palette.glassBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = "Photo status", tint = palette.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Photo", color = palette.textPrimary, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    border = BorderStroke(1.dp, palette.glassBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "Video status", tint = palette.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Video", color = palette.textPrimary, maxLines = 1)
                }
                Button(
                    onClick = { showTextCreator = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentContrast),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("create_text_status_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Text status", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Text", maxLines = 1)
                }
            }
        }

        when (statusesState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
            is UiState.Error -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(statusesState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            }
            is UiState.Success -> {
                if (statusesState.data.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = palette.accent, modifier = Modifier.size(44.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.empty_status), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(statusesState.data, key = { it.id }) { story ->
                            val viewedByMe = currentUserId in story.viewers
                            GlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                highlighted = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { activeStory = story },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .border(
                                                width = 2.dp,
                                                color = if (viewedByMe) palette.borderSubtle else palette.accent,
                                                shape = CircleShape,
                                            )
                                            .padding(3.dp)
                                    ) {
                                        UserAvatar(story.authorName, story.authorPhotoURL, size = 44.dp)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = story.authorName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = when (story.mediaType) {
                                                "text" -> story.text.orEmpty()
                                                "video" -> story.caption ?: "Video story"
                                                else -> story.caption ?: "Photo story"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${Formatters.formatTimeShort(story.createdAt)} • ${story.viewers.size} views",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.accent,
                                        )
                                    }
                                    if (story.userId == currentUserId) {
                                        IconButton(onClick = { onDeleteStatus(story.id) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete status", tint = palette.textSecondary)
                                        }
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

    if (showTextCreator) {
        var text by remember { mutableStateOf("") }
        var swatchHex by remember { mutableStateOf(STORY_SWATCHES.first().first) }
        var audience by remember { mutableStateOf("everyone") }
        AlertDialog(
            onDismissRequest = { showTextCreator = false },
            containerColor = palette.bgElevated,
            title = { Text("Publish Text Status") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Share an update…") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        STORY_SWATCHES.forEach { (hex, col) ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .border(
                                        width = if (swatchHex == hex) 2.5.dp else 1.dp,
                                        color = if (swatchHex == hex) palette.accent else Color.White.copy(alpha = 0.35f),
                                        shape = CircleShape,
                                    )
                                    .clickable { swatchHex = hex },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = audience == "everyone", onClick = { audience = "everyone" }, label = { Text("Everyone") })
                        FilterChip(selected = audience == "contacts", onClick = { audience = "contacts" }, label = { Text("Contacts") })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTextCreator = false
                        onCreateTextStatus(text, swatchHex, audience)
                    },
                    enabled = text.isNotBlank(),
                ) {
                    Text("Publish")
                }
            },
            dismissButton = { TextButton(onClick = { showTextCreator = false }) { Text("Cancel") } },
        )
    }

    if (pickedMediaUri != null) {
        AlertDialog(
            onDismissRequest = { pickedMediaUri = null },
            containerColor = palette.bgElevated,
            title = { Text(if (pickedIsVideo) "Video Story" else "Photo Story") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mediaCaption,
                        onValueChange = { mediaCaption = it },
                        label = { Text("Caption (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = mediaAudience == "everyone", onClick = { mediaAudience = "everyone" }, label = { Text("Everyone") })
                        FilterChip(selected = mediaAudience == "contacts", onClick = { mediaAudience = "contacts" }, label = { Text("Contacts") })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val uri = pickedMediaUri!!
                    val isVid = pickedIsVideo
                    pickedMediaUri = null
                    onCreateMediaStatus(uri, mediaCaption, mediaAudience, isVid)
                    mediaCaption = ""
                }) {
                    Text("Publish")
                }
            },
            dismissButton = { TextButton(onClick = { pickedMediaUri = null }) { Text("Cancel") } },
        )
    }

    if (activeStory != null) {
        val story = activeStory!!
        LaunchedEffect(story.id) {
            if (story.userId != currentUserId && currentUserId !in story.viewers) {
                onMarkViewed(story.id)
            }
        }
        val bgCol = remember(story.bgColor) {
            runCatching {
                Color(android.graphics.Color.parseColor(story.bgColor ?: "#1B1134"))
            }.getOrElse { Color(0xFF1B1134) }
        }
        Dialog(
            onDismissRequest = { activeStory = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgCol)
                    .statusBarsPadding()
                    .padding(20.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(story.authorName, story.authorPhotoURL, size = 40.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(story.authorName, color = Color.White, style = MaterialTheme.typography.titleMedium)
                            Text(Formatters.formatTimeShort(story.createdAt), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    IconButton(onClick = { activeStory = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close story", tint = Color.White)
                    }
                }

                if (story.mediaType == "video" && !story.mediaUrl.isNullOrBlank()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ResolvedVideoPlayer(
                            mediaUrl = story.mediaUrl,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(420.dp)
                                .clip(RoundedCornerShape(18.dp)),
                            autoPlay = true,
                        )
                        if (!story.caption.isNullOrBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(story.caption, color = Color.White, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                        }
                    }
                } else if (story.mediaType == "image" && !story.mediaUrl.isNullOrBlank()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ResolvedMediaImage(
                            mediaUrl = story.mediaUrl,
                            contentDescription = story.caption ?: "Story image",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(420.dp)
                                .clip(RoundedCornerShape(18.dp)),
                            contentScale = ContentScale.Fit,
                        )
                        if (!story.caption.isNullOrBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(story.caption, color = Color.White, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                        }
                    }
                } else {
                    Text(
                        text = story.text.orEmpty(),
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("${story.viewers.size} views", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("❤️", "🔥", "🥂", "👏").forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 24.sp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onReactStatus(story, emoji) }
                                    .padding(4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

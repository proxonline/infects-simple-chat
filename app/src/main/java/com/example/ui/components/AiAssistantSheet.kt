package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AiModelChoice
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.ui.viewmodel.AiRunState
import com.example.ui.viewmodel.AiViewModel
import com.example.util.MediaHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantSheet(
    aiViewModel: AiViewModel,
    hasActiveChat: Boolean,
    onInsertIntoChat: (String) -> Unit,
    onSendGeneratedImageToChat: (Bitmap) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selectedModel by aiViewModel.selectedModel.collectAsStateWithLifecycle()
    val turns by aiViewModel.turns.collectAsStateWithLifecycle()
    val runState by aiViewModel.runState.collectAsStateWithLifecycle()
    val attachedBitmap by aiViewModel.attachedBitmap.collectAsStateWithLifecycle()
    val lastPrompt by aiViewModel.lastPrompt.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()

    val streamingText = (runState as? AiRunState.Streaming)?.partialText
    LaunchedEffect(turns.size, streamingText, runState) {
        val total = turns.size + if (runState !is AiRunState.Idle) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = MediaHelper.loadBitmapFromUri(context, uri, 768)
                aiViewModel.attachBitmap(bmp)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.bgElevated,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accent)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Simple Chat Intelligence",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = selectedModel.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = { aiViewModel.clearHistory() }) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear AI history", tint = palette.textSecondary)
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiModelChoice.entries.forEach { choice ->
                    FilterChip(
                        selected = selectedModel == choice,
                        onClick = { aiViewModel.selectModel(choice) },
                        label = { Text(choice.displayName) },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (turns.isEmpty() && runState is AiRunState.Idle) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Ask anything, analyze a photo, or switch to Image Studio to create art.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(
                                        "Draft a warm check-in message",
                                        "Summarize key takeaways cleanly",
                                        "Create an evening dinner invite",
                                    ).forEach { quick ->
                                        OutlinedButton(onClick = { aiViewModel.submitPrompt(quick) }) {
                                            Text(quick, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                items(turns, key = { it.id }) { turn ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (turn.isUser) Alignment.End else Alignment.Start,
                    ) {
                        if (turn.isUser) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.bubbleOut,
                                contentColor = palette.bubbleOutText,
                            ) {
                                Text(
                                    text = turn.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.bubbleOutText,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        } else {
                            GlassSurface(
                                shape = RoundedCornerShape(16.dp),
                                contentColor = palette.textPrimary,
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    if (!turn.modelLabel.isNullOrBlank()) {
                                        Text(turn.modelLabel, style = MaterialTheme.typography.labelSmall, color = palette.accent)
                                        Spacer(Modifier.height(4.dp))
                                    }
                                    Text(turn.text, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                                    if (turn.generatedBitmap != null) {
                                        Spacer(Modifier.height(8.dp))
                                        Image(
                                            bitmap = turn.generatedBitmap.asImageBitmap(),
                                            contentDescription = "AI generated image",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 220.dp)
                                                .clip(RoundedCornerShape(12.dp)),
                                            contentScale = ContentScale.Fit,
                                        )
                                    }
                                }
                            }
                        }
                        if (!turn.isUser && hasActiveChat) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (turn.generatedBitmap != null) {
                                    TextButton(onClick = {
                                        onSendGeneratedImageToChat(turn.generatedBitmap)
                                        onDismiss()
                                    }) {
                                        Text("Send Image to Chat")
                                    }
                                } else {
                                    TextButton(onClick = {
                                        onInsertIntoChat(turn.text)
                                        onDismiss()
                                    }) {
                                        Text("Insert into Chat")
                                    }
                                }
                            }
                        }
                    }
                }

                when (val s = runState) {
                    is AiRunState.Loading -> item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (selectedModel == AiModelChoice.IMAGE_STUDIO) "Synthesizing artwork (may take 30–60s)…"
                                else "Thinking…",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    is AiRunState.Streaming -> item {
                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            contentColor = palette.textPrimary,
                        ) {
                            Text(
                                text = s.partialText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    is AiRunState.Error -> item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = s.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                if (selectedModel != AiModelChoice.FAST_DRAFT && !lastPrompt.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    OutlinedButton(onClick = { aiViewModel.retryWithFastDraft() }) {
                                        Text("Retry with Fast Draft (Flash-Lite)")
                                    }
                                }
                            }
                        }
                    }
                    AiRunState.Idle -> Unit
                }
            }

            if (attachedBitmap != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentSoft)
                        .padding(8.dp),
                ) {
                    Image(
                        bitmap = attachedBitmap!!.asImageBitmap(),
                        contentDescription = "Attached image",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Image attached for analysis",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { aiViewModel.attachBitmap(null) }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove attached image", tint = palette.textPrimary)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.testTag("ai_attach_image_button"),
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = "Attach photo for AI", tint = palette.accent)
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = {
                        Text(
                            if (selectedModel == AiModelChoice.IMAGE_STUDIO) "Describe the image to generate…"
                            else "Ask Simple Chat Intelligence…"
                        )
                    },
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(22.dp),
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_prompt_input"),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val txt = input
                        input = ""
                        aiViewModel.submitPrompt(txt)
                    },
                    enabled = input.isNotBlank() && runState !is AiRunState.Loading && runState !is AiRunState.Streaming,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentContrast),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ai_send_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send prompt")
                }
            }
        }
    }
}

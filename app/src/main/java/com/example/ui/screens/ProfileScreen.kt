package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Conversation
import com.example.data.model.PrivateUser
import com.example.data.model.PublicUser
import com.example.data.model.UiState
import com.example.ui.components.E2eePill
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.UserAvatar
import com.example.ui.components.glassTextFieldColors
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.util.UserIdentityKeys

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    privateUserState: UiState<PrivateUser?>,
    publicUser: PublicUser?,
    myKeys: UserIdentityKeys?,
    conversations: List<Conversation>,
    onUpdateProfile: (String, String, String, Uri?) -> Unit,
    onSetPresence: (String) -> Unit,
    onOpenStarredConversation: (String) -> Unit,
    onShowToast: (String) -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val context = LocalContext.current
    val me = (privateUserState as? UiState.Success)?.data

    var displayName by remember(me?.displayName) { mutableStateOf(me?.displayName.orEmpty()) }
    var username by remember(me?.username) { mutableStateOf(me?.username.orEmpty()) }
    var bio by remember(me?.bio) { mutableStateOf(me?.bio.orEmpty()) }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(me?.uid, me?.displayName, me?.username, me?.bio) {
        if (me != null) {
            displayName = me.displayName
            username = me.username
            bio = me.bio
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
            onUpdateProfile(displayName, username, bio, uri)
        }
    }

    if (privateUserState is UiState.Loading || me == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = palette.accent)
        }
        return
    }

    val currentStatus = publicUser?.status ?: "online"
    val fingerprint = publicUser?.keyFingerprint ?: myKeys?.fingerprint.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Text("Profile", style = MaterialTheme.typography.headlineLarge)
            Text("Private Identity & Cryptographic Verification", style = MaterialTheme.typography.labelSmall, color = palette.accent)
        }

        // Identity Header Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), elevated = true) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        UserAvatar(
                            name = me.displayName,
                            photoUrl = pickedPhotoUri?.toString() ?: me.photoURL,
                            size = 86.dp,
                            status = currentStatus,
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = palette.accent,
                            contentColor = palette.accentContrast,
                            modifier = Modifier
                                .size(32.dp)
                                .clickable {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                                .testTag("change_avatar_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = "Change avatar", modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(me.displayName, style = MaterialTheme.typography.titleLarge)
                    Text("@${me.username}", style = MaterialTheme.typography.bodyMedium, color = palette.accent)
                    if (me.email.isNotBlank()) {
                        Text(me.email, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                    Spacer(Modifier.height(10.dp))
                    E2eePill()

                    Spacer(Modifier.height(14.dp))
                    Text("Presence Status", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("online" to "Online", "away" to "Away", "offline" to "Appear Offline").forEach { (key, label) ->
                            FilterChip(
                                selected = currentStatus == key,
                                onClick = { onSetPresence(key) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }

        // Editable Profile Details
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Edit Identity", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        colors = glassTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_display_name_input"),
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '-' } },
                        label = { Text("Username") },
                        leadingIcon = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null) },
                        supportingText = { Text("3–36 lowercase letters, numbers, _ or -") },
                        singleLine = true,
                        colors = glassTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_username_input"),
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(300) },
                        label = { Text("Bio") },
                        minLines = 2,
                        maxLines = 4,
                        colors = glassTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_bio_input"),
                    )
                    Button(
                        onClick = { onUpdateProfile(displayName, username, bio, pickedPhotoUri) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.accentContrast,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_profile_button"),
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Changes", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Key Fingerprint Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ECDH P-256 Identity Fingerprint", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = fingerprint.ifBlank { "Generating keypair…" },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = palette.textSecondary,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (fingerprint.isNotBlank()) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Key Fingerprint", fingerprint))
                                onShowToast("Fingerprint copied")
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy fingerprint", tint = palette.accent)
                    }
                }
            }
        }

        // Starred Messages
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Star, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Starred Messages (${me.starredMessageRefs.size})", style = MaterialTheme.typography.titleMedium)
            }
        }

        if (me.starredMessageRefs.isEmpty()) {
            item {
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Long-press any message in a chat to star it for quick access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(me.starredMessageRefs, key = { "${it.conversationId}_${it.messageId}" }) { ref ->
                val conv = conversations.firstOrNull { it.id == ref.conversationId }
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenStarredConversation(ref.conversationId) },
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = conv?.groupName ?: "Direct Conversation",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Message ID: ${ref.messageId.take(12)}…",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                        Text("Open", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(84.dp)) }
    }
}

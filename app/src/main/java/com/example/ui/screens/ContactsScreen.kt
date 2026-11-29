package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.model.ContactEntry
import com.example.data.model.PublicUser
import com.example.data.model.UiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.ReportDialog
import com.example.ui.components.UserAvatar
import com.example.ui.components.glassTextFieldColors
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.util.Formatters

@Composable
fun ContactsScreen(
    contactsState: UiState<List<ContactEntry>>,
    publicUsersState: UiState<List<PublicUser>>,
    blockedUids: List<String>,
    currentUserId: String,
    onAddContact: (String) -> Unit,
    onRemoveContact: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onStartCall: (PublicUser, String) -> Unit,
    onToggleBlock: (String) -> Unit,
    onSubmitReport: (String, String, String) -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    var search by remember { mutableStateOf("") }
    var showDirectory by remember { mutableStateOf(false) }
    var inspectedUser by remember { mutableStateOf<PublicUser?>(null) }
    var reportTarget by remember { mutableStateOf<PublicUser?>(null) }

    val allUsers = (publicUsersState as? UiState.Success)?.data.orEmpty().filter { it.uid != currentUserId }
    val savedContactIds = (contactsState as? UiState.Success)?.data?.map { it.contactUserId }?.toSet().orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 10.dp),
        ) {
            Text(
                text = "Contacts",
                style = MaterialTheme.typography.headlineLarge,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Verified Identity & Key Fingerprints",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showDirectory,
                    onClick = { showDirectory = false },
                    label = { Text("Saved (${savedContactIds.size})") },
                )
                FilterChip(
                    selected = showDirectory,
                    onClick = { showDirectory = true },
                    label = { Text("Directory") },
                )
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search name or @username…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = glassTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("contacts_search_input"),
        )

        Spacer(Modifier.height(10.dp))

        when {
            contactsState is UiState.Loading || publicUsersState is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.accent)
                }
            }
            contactsState is UiState.Error -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(contactsState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            }
            else -> {
                val baseList = if (showDirectory) {
                    allUsers
                } else {
                    allUsers.filter { it.uid in savedContactIds }
                }
                val q = search.trim().lowercase()
                val visible = baseList.filter {
                    q.isEmpty() || it.displayName.lowercase().contains(q) || it.username.lowercase().contains(q)
                }

                if (visible.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Text(
                                text = if (!showDirectory) "No saved contacts yet." else "No users match your search.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                            if (!showDirectory) {
                                Spacer(Modifier.height(10.dp))
                                Button(onClick = { showDirectory = true }) {
                                    Text("Browse Member Directory")
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visible, key = { it.uid }) { user ->
                            val isSaved = user.uid in savedContactIds
                            GlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { inspectedUser = user },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(user.displayName, user.photoURL, size = 44.dp, status = user.status)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "@${user.username} • ${Formatters.formatLastSeen(user.status, user.lastSeen)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(onClick = { onOpenChat(user.uid) }) {
                                        Icon(Icons.Rounded.Chat, contentDescription = "Message ${user.displayName}", tint = palette.accent)
                                    }
                                    if (isSaved) {
                                        IconButton(onClick = { onRemoveContact(user.uid) }) {
                                            Icon(Icons.Rounded.PersonRemove, contentDescription = "Remove contact", tint = palette.textSecondary)
                                        }
                                    } else {
                                        IconButton(onClick = { onAddContact(user.uid) }) {
                                            Icon(Icons.Rounded.PersonAdd, contentDescription = "Add contact", tint = palette.accent)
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

    if (inspectedUser != null) {
        val u = inspectedUser!!
        val isBlocked = u.uid in blockedUids
        val isSaved = u.uid in savedContactIds
        AlertDialog(
            onDismissRequest = { inspectedUser = null },
            containerColor = palette.bgElevated,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserAvatar(u.displayName, u.photoURL, size = 48.dp, status = u.status)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(u.displayName, style = MaterialTheme.typography.titleLarge)
                        Text("@${u.username}", style = MaterialTheme.typography.bodySmall, color = palette.accent)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (u.bio.isNotBlank()) {
                        Text(u.bio, style = MaterialTheme.typography.bodyMedium)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.accentSoft,
                        border = BorderStroke(1.dp, palette.glassBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Safety Key Fingerprint", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = u.keyFingerprint ?: "Key pending initial sign-in",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textPrimary,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { inspectedUser = null; onStartCall(u, "audio") }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Call")
                        }
                        OutlinedButton(onClick = { inspectedUser = null; onStartCall(u, "video") }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Video")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onToggleBlock(u.uid) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isBlocked) "Unblock" else "Block")
                        }
                        OutlinedButton(
                            onClick = { inspectedUser = null; reportTarget = u },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Report")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        inspectedUser = null
                        onOpenChat(u.uid)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentContrast),
                ) {
                    Text("Message")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (isSaved) onRemoveContact(u.uid) else onAddContact(u.uid)
                }) {
                    Text(if (isSaved) "Remove Contact" else "Save Contact")
                }
            },
        )
    }

    if (reportTarget != null) {
        ReportDialog(
            targetName = reportTarget!!.displayName,
            onSubmit = { reason ->
                val targetId = reportTarget!!.uid
                reportTarget = null
                onSubmitReport("user", targetId, reason)
            },
            onDismiss = { reportTarget = null },
        )
    }
}

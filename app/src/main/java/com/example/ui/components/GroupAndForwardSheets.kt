package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Conversation
import com.example.data.model.PublicUser
import com.example.ui.theme.LocalSimpleChatPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoSheet(
    conv: Conversation,
    currentUserId: String,
    allUsers: List<PublicUser>,
    onUpdateInfo: (String, String, Uri?) -> Unit,
    onUpdatePermissions: (String, String, Long) -> Unit,
    onAddMember: (PublicUser) -> Unit,
    onRemoveMember: (String) -> Unit,
    onChangeRole: (String, String) -> Unit,
    onLeaveGroup: () -> Unit,
    onCopyToast: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val myRole = conv.participantRoles[currentUserId] ?: "member"
    val isAdmin = myRole == "owner" || myRole == "admin"
    val canEditInfo = isAdmin || conv.whoCanEditInfo == "all"

    var name by remember(conv.id) { mutableStateOf(conv.groupName.orEmpty()) }
    var desc by remember(conv.id) { mutableStateOf(conv.groupDescription.orEmpty()) }
    var pickedPhotoUri by remember(conv.id) { mutableStateOf<Uri?>(null) }
    var whoCanSend by remember(conv.id) { mutableStateOf(conv.whoCanSend) }
    var whoCanEdit by remember(conv.id) { mutableStateOf(conv.whoCanEditInfo) }
    var ephemeralSec by remember(conv.id) { mutableLongStateOf(conv.ephemeralSeconds) }
    var showAddMember by remember { mutableStateOf(false) }

    val groupPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
            onUpdateInfo(name.ifBlank { conv.groupName.orEmpty() }, desc, uri)
            onCopyToast("Updating group photo…")
        }
    }

    val usersById = remember(allUsers) { allUsers.associateBy { it.uid } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.bgElevated,
        contentColor = palette.textPrimary,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Group Details", style = MaterialTheme.typography.headlineMedium)
                if (!conv.inviteCode.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.accentSoft,
                        border = BorderStroke(1.dp, palette.glassBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Invite Code: ${conv.inviteCode}", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(conv.inviteCode))
                                onCopyToast("Invite code copied")
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy invite code", tint = palette.accent)
                            }
                        }
                    }
                }
            }

            if (canEditInfo) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        UserAvatar(
                            name = name.ifBlank { "Group" },
                            photoUrl = conv.groupPhotoURL,
                            size = 54.dp,
                            isGroup = true,
                        )
                        OutlinedButton(
                            onClick = {
                                groupPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (pickedPhotoUri != null) "Photo Updated" else "Change Group Photo")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { onUpdateInfo(name, desc, pickedPhotoUri) },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Save Group Info")
                    }
                }
            }

            if (isAdmin) {
                item {
                    Text("Permissions & Disappearing Timer", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Who can send messages", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = whoCanSend == "all",
                            onClick = { whoCanSend = "all"; onUpdatePermissions("all", whoCanEdit, ephemeralSec) },
                            label = { Text("All Send") },
                        )
                        FilterChip(
                            selected = whoCanSend == "admins",
                            onClick = { whoCanSend = "admins"; onUpdatePermissions("admins", whoCanEdit, ephemeralSec) },
                            label = { Text("Admins Only") },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Who can edit group info", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = whoCanEdit == "admins",
                            onClick = { whoCanEdit = "admins"; onUpdatePermissions(whoCanSend, "admins", ephemeralSec) },
                            label = { Text("Admins Only") },
                        )
                        FilterChip(
                            selected = whoCanEdit == "all",
                            onClick = { whoCanEdit = "all"; onUpdatePermissions(whoCanSend, "all", ephemeralSec) },
                            label = { Text("All Members") },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Disappearing messages", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0L to "Off", 300L to "5m", 3600L to "1h", 86400L to "24h").forEach { (sec, label) ->
                            FilterChip(
                                selected = ephemeralSec == sec,
                                onClick = { ephemeralSec = sec; onUpdatePermissions(whoCanSend, whoCanEdit, sec) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Members (${conv.participants.size})", style = MaterialTheme.typography.titleMedium)
                    if (isAdmin) {
                        OutlinedButton(onClick = { showAddMember = true }) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add")
                        }
                    }
                }
            }

            items(conv.participants, key = { it }) { uid ->
                val user = usersById[uid]
                val role = conv.participantRoles[uid] ?: "member"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(user?.displayName ?: "Member", user?.photoURL, size = 38.dp, status = user?.status)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user?.displayName ?: uid.take(8), fontWeight = FontWeight.Medium)
                        Text(role.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall, color = palette.accent)
                    }
                    if (isAdmin && uid != currentUserId && role != "owner") {
                        TextButton(onClick = {
                            onChangeRole(uid, if (role == "admin") "member" else "admin")
                        }) {
                            Text(if (role == "admin") "Demote" else "Promote")
                        }
                        IconButton(onClick = { onRemoveMember(uid) }) {
                            Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Remove member", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onLeaveGroup,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.ExitToApp, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Leave Group")
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showAddMember) {
        val candidates = allUsers.filter { it.uid !in conv.participants }
        AlertDialog(
            onDismissRequest = { showAddMember = false },
            containerColor = palette.bgElevated,
            title = { Text("Add Member") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                    items(candidates, key = { it.uid }) { u ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddMember(u)
                                    showAddMember = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            UserAvatar(u.displayName, u.photoURL, size = 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(u.displayName)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAddMember = false }) { Text("Close") } },
        )
    }
}

@Composable
fun ForwardMessageDialog(
    conversations: List<Conversation>,
    currentUserId: String,
    usersById: Map<String, PublicUser>,
    onSelectConversation: (Conversation) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgElevated,
        title = { Text("Forward To…") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                items(conversations, key = { it.id }) { conv ->
                    val title = if (conv.group) {
                        conv.groupName.orEmpty().ifBlank { "Group" }
                    } else {
                        val peerId = conv.participants.firstOrNull { it != currentUserId } ?: currentUserId
                        usersById[peerId]?.displayName ?: "Direct Chat"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectConversation(conv)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UserAvatar(title, conv.groupPhotoURL, size = 36.dp, isGroup = conv.group)
                        Spacer(Modifier.width(10.dp))
                        Text(title, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

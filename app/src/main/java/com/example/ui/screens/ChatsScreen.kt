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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Conversation
import com.example.data.model.PublicUser
import com.example.data.model.UiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.UserAvatar
import com.example.ui.components.glassTextFieldColors
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.util.Formatters

@Composable
fun ChatsListScreen(
    conversationsState: UiState<List<Conversation>>,
    allUsers: List<PublicUser>,
    currentUserId: String,
    activeConversationId: String?,
    mutedIds: List<String>,
    blockedUids: List<String>,
    onSelectConversation: (String) -> Unit,
    onOpenDirectChat: (String) -> Unit,
    onCreateGroup: (String, String, List<String>) -> Unit,
    onJoinGroupByCode: (String) -> Unit,
    onOpenGlobalSearch: () -> Unit,
    onOpenAiAssistant: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    var search by remember { mutableStateOf("") }
    var showNewDm by remember { mutableStateOf(false) }
    var showNewGroup by remember { mutableStateOf(false) }
    var showJoinCode by remember { mutableStateOf(false) }

    val usersById = remember(allUsers) { allUsers.associateBy { it.uid } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
    ) {
        // Editorial Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Conversations",
                    style = MaterialTheme.typography.headlineLarge,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "End-to-End Encrypted",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                    maxLines = 1,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = { showNewDm = true }, modifier = Modifier.testTag("new_dm_button")) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "New direct chat", tint = palette.textPrimary)
                }
                IconButton(onClick = { showNewGroup = true }, modifier = Modifier.testTag("new_group_button")) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = "New group", tint = palette.textPrimary)
                }
                IconButton(onClick = { showJoinCode = true }, modifier = Modifier.testTag("join_group_code_button")) {
                    Icon(Icons.Rounded.Key, contentDescription = "Join group by invite code", tint = palette.textPrimary)
                }
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Filter conversations…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = glassTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chats_filter_input"),
        )

        Spacer(Modifier.height(10.dp))

        when (conversationsState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
            is UiState.Error -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = conversationsState.message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp),
                )
            }
            is UiState.Success -> {
                val q = search.trim().lowercase()
                val visible = conversationsState.data.filter { conv ->
                    if (!conv.group) {
                        val peerId = conv.participants.firstOrNull { it != currentUserId }
                        if (peerId != null && peerId in blockedUids) return@filter false
                    }
                    if (q.isEmpty()) true
                    else {
                        val title = if (conv.group) conv.groupName.orEmpty()
                        else {
                            val peerId = conv.participants.firstOrNull { it != currentUserId } ?: currentUserId
                            usersById[peerId]?.displayName.orEmpty()
                        }
                        title.lowercase().contains(q) || conv.lastMessage.orEmpty().lowercase().contains(q)
                    }
                }

                if (visible.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(44.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.empty_chats),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = { showNewDm = true }) {
                                Text("Start a Conversation")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(visible, key = { it.id }) { conv ->
                            val peer = if (conv.group) null else {
                                val peerId = conv.participants.firstOrNull { it != currentUserId } ?: currentUserId
                                usersById[peerId]
                            }
                            val title = if (conv.group) {
                                conv.groupName.orEmpty().ifBlank { "Untitled Group" }
                            } else {
                                peer?.displayName ?: "Direct Chat"
                            }
                            val photo = if (conv.group) conv.groupPhotoURL else peer?.photoURL
                            val unread = conv.unreadCounts[currentUserId] ?: 0L
                            val isMuted = conv.id in mutedIds
                            val isSelected = conv.id == activeConversationId
                            val now = System.currentTimeMillis()
                            val someoneTyping = conv.typingUsers.any { (uid, ts) ->
                                uid != currentUserId && now - ts < 6000L
                            }

                            GlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                highlighted = isSelected,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectConversation(conv.id) }
                                    .testTag("conversation_row_${conv.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(
                                        name = title,
                                        photoUrl = photo,
                                        size = 48.dp,
                                        status = if (conv.group) null else peer?.status,
                                        isGroup = conv.group,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = palette.textPrimary,
                                                    fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (isMuted) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Icon(
                                                        Icons.Rounded.NotificationsOff,
                                                        contentDescription = "Muted",
                                                        tint = palette.textSecondary,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                            }
                                            Text(
                                                text = Formatters.formatConversationTime(conv.lastMessageTime ?: conv.updatedAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (unread > 0) palette.accent else palette.textSecondary,
                                            )
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                if (conv.lastMessageEncrypted && !someoneTyping) {
                                                    Icon(
                                                        Icons.Rounded.Lock,
                                                        contentDescription = null,
                                                        tint = palette.textSecondary,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                }
                                                Text(
                                                    text = when {
                                                        someoneTyping -> "Typing…"
                                                        !conv.lastMessage.isNullOrBlank() -> conv.lastMessage
                                                        else -> "No messages yet"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (someoneTyping) palette.accent else palette.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (unread > 0) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = palette.accent,
                                                    contentColor = palette.accentContrast,
                                                ) {
                                                    Text(
                                                        text = unread.toString(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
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

    if (showNewDm) {
        val candidates = allUsers.filter { it.uid != currentUserId && it.uid !in blockedUids }
        var userSearch by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewDm = false },
            containerColor = palette.bgElevated,
            title = { Text("New Direct Chat") },
            text = {
                Column {
                    OutlinedTextField(
                        value = userSearch,
                        onValueChange = { userSearch = it },
                        placeholder = { Text("Search people…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    val filtered = candidates.filter {
                        userSearch.isBlank() ||
                            it.displayName.contains(userSearch, ignoreCase = true) ||
                            it.username.contains(userSearch, ignoreCase = true)
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                        items(filtered, key = { it.uid }) { u ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showNewDm = false
                                        onOpenDirectChat(u.uid)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                UserAvatar(u.displayName, u.photoURL, size = 38.dp, status = u.status)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(u.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text("@${u.username}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNewDm = false }) { Text("Close") } },
        )
    }

    if (showNewGroup) {
        var groupName by remember { mutableStateOf("") }
        var groupDesc by remember { mutableStateOf("") }
        val selected = remember { mutableStateListOf<String>() }
        val candidates = allUsers.filter { it.uid != currentUserId }
        AlertDialog(
            onDismissRequest = { showNewGroup = false },
            containerColor = palette.bgElevated,
            title = { Text("Create Encrypted Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = groupDesc,
                        onValueChange = { groupDesc = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Select Members (${selected.size})", style = MaterialTheme.typography.labelLarge)
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        items(candidates, key = { it.uid }) { u ->
                            val isChecked = u.uid in selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isChecked) selected.remove(u.uid) else selected.add(u.uid)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { if (isChecked) selected.remove(u.uid) else selected.add(u.uid) },
                                )
                                UserAvatar(u.displayName, u.photoURL, size = 32.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(u.displayName)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewGroup = false
                        onCreateGroup(groupName, groupDesc, selected.toList())
                    },
                    enabled = groupName.isNotBlank(),
                ) {
                    Text("Create")
                }
            },
            dismissButton = { TextButton(onClick = { showNewGroup = false }) { Text("Cancel") } },
        )
    }

    if (showJoinCode) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinCode = false },
            containerColor = palette.bgElevated,
            title = { Text("Join Group via Invite Code") },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Invite Code (e.g. SC1A2B3C)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showJoinCode = false
                        onJoinGroupByCode(code)
                    },
                    enabled = code.trim().length >= 3,
                ) {
                    Text("Join")
                }
            },
            dismissButton = { TextButton(onClick = { showJoinCode = false }) { Text("Cancel") } },
        )
    }
}

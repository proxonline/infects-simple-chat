package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AppearanceSettings
import com.example.data.model.NotificationSettings
import com.example.data.model.PrivacySettings
import com.example.data.model.PrivateUser
import com.example.data.model.PublicUser
import com.example.data.model.UserSettings
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.UserAvatar
import com.example.ui.components.glassTextFieldColors
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.ui.theme.ThemeCatalog
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    privateUser: PrivateUser?,
    allUsers: List<PublicUser>,
    onUpdateAppearance: ((AppearanceSettings) -> AppearanceSettings) -> Unit,
    onUpdatePrivacy: ((PrivacySettings) -> PrivacySettings) -> Unit,
    onUpdateNotifications: ((NotificationSettings) -> NotificationSettings) -> Unit,
    onBackupKey: (String) -> Unit,
    onRestoreKey: (String) -> Unit,
    onUnblockUser: (String) -> Unit,
    onShowToast: (String) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val context = LocalContext.current
    val settings = privateUser?.settings ?: UserSettings()
    val appearance = settings.appearance
    val privacy = settings.privacy
    val notifications = settings.notifications
    val blockedUids = privateUser?.blockedUids.orEmpty()
    val hasBackup = privateUser?.encryptedKeyBackup?.wrappedKey?.isNotBlank() == true

    var keyPassphrase by remember { mutableStateOf("") }
    var showBackupDialog by remember { mutableStateOf<Boolean?>(null) } // true=backup, false=restore
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Text("Settings", style = MaterialTheme.typography.headlineLarge)
            Text("Editorial Themes, Privacy & Key Vault", style = MaterialTheme.typography.labelSmall, color = palette.accent)
        }

        // Theme Catalog
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = palette.accent)
                        Spacer(Modifier.width(8.dp))
                        Text("Atelier Themes (${ThemeCatalog.SETTINGS_THEMES.size})", style = MaterialTheme.typography.titleMedium)
                    }

                    ThemeCatalog.SETTINGS_THEMES.forEach { theme ->
                        val selected = appearance.theme == theme.id.id
                        GlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            highlighted = selected,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onUpdateAppearance { it.copy(theme = theme.id.id) } }
                                .testTag("theme_${theme.id.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                                    theme.swatches.forEach { swatch ->
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(swatch)
                                                .border(1.dp, palette.borderSubtle, CircleShape)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(theme.name, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                    Text(theme.tagline, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1)
                                }
                                if (selected) {
                                    Text("Active", style = MaterialTheme.typography.labelSmall, color = palette.accent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Wallpaper & Typography
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = palette.accent)
                        Spacer(Modifier.width(8.dp))
                        Text("Wallpaper & Layout", style = MaterialTheme.typography.titleMedium)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemeCatalog.WALLPAPERS.forEach { wp ->
                            FilterChip(
                                selected = appearance.wallpaper == wp.id.id,
                                onClick = { onUpdateAppearance { it.copy(wallpaper = wp.id.id) } },
                                label = { Text(wp.name) },
                            )
                        }
                    }
                    HorizontalDivider(color = palette.borderSubtle)
                    Text("Font Size", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("small" to "Compact", "medium" to "Standard", "large" to "Editorial").forEach { (k, label) ->
                            FilterChip(
                                selected = appearance.fontSize == k,
                                onClick = { onUpdateAppearance { it.copy(fontSize = k) } },
                                label = { Text(label) },
                            )
                        }
                    }
                    Text("Message Density & Bubbles", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("comfortable", "compact").forEach { d ->
                            FilterChip(
                                selected = appearance.density == d,
                                onClick = { onUpdateAppearance { it.copy(density = d) } },
                                label = { Text(d.replaceFirstChar { it.uppercase() }) },
                            )
                        }
                        listOf("rounded", "editorial").forEach { b ->
                            FilterChip(
                                selected = appearance.bubbleStyle == b,
                                onClick = { onUpdateAppearance { it.copy(bubbleStyle = b) } },
                                label = { Text("${b.replaceFirstChar { it.uppercase() }} Bubbles") },
                            )
                        }
                    }
                    SettingsToggleRow(
                        title = "Reduced Motion",
                        subtitle = "Minimize floating orb animations",
                        checked = appearance.reducedMotion,
                        onCheckedChange = { v -> onUpdateAppearance { it.copy(reducedMotion = v) } },
                    )
                }
            }
        }

        // Privacy Settings
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = palette.accent)
                        Spacer(Modifier.width(8.dp))
                        Text("Privacy & Visibility", style = MaterialTheme.typography.titleMedium)
                    }
                    PrivacyScopeRow("Last Seen", privacy.lastSeen) { next ->
                        onUpdatePrivacy { it.copy(lastSeen = next) }
                    }
                    PrivacyScopeRow("Online Status", privacy.onlineStatus) { next ->
                        onUpdatePrivacy { it.copy(onlineStatus = next) }
                    }
                    PrivacyScopeRow("Profile Photo", privacy.profilePhoto) { next ->
                        onUpdatePrivacy { it.copy(profilePhoto = next) }
                    }
                    PrivacyScopeRow("Status Stories", privacy.statusVisibility) { next ->
                        onUpdatePrivacy { it.copy(statusVisibility = next) }
                    }
                    PrivacyScopeRow("Group Invites", privacy.groupInvites) { next ->
                        onUpdatePrivacy { it.copy(groupInvites = next) }
                    }
                    SettingsToggleRow(
                        title = "Read Receipts",
                        subtitle = "Share double-check seen status with contacts",
                        checked = privacy.readReceipts,
                        onCheckedChange = { v -> onUpdatePrivacy { it.copy(readReceipts = v) } },
                    )
                }
            }
        }

        // Notifications
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Notifications, contentDescription = null, tint = palette.accent)
                        Spacer(Modifier.width(8.dp))
                        Text("Notifications", style = MaterialTheme.typography.titleMedium)
                    }
                    SettingsToggleRow("Direct Messages", null, notifications.messages) { v ->
                        onUpdateNotifications { it.copy(messages = v) }
                    }
                    SettingsToggleRow("Group Activity", null, notifications.groups) { v ->
                        onUpdateNotifications { it.copy(groups = v) }
                    }
                    SettingsToggleRow("Incoming Calls", null, notifications.calls) { v ->
                        onUpdateNotifications { it.copy(calls = v) }
                    }
                    SettingsToggleRow("Channels", null, notifications.channels) { v ->
                        onUpdateNotifications { it.copy(channels = v) }
                    }
                    SettingsToggleRow("In-App Chime Sound", null, notifications.sound) { v ->
                        onUpdateNotifications { it.copy(sound = v) }
                    }
                    SettingsToggleRow("Do Not Disturb", "Silence alerts cleanly", notifications.dnd) { v ->
                        onUpdateNotifications { it.copy(dnd = v) }
                    }
                }
            }
        }

        // E2EE Key Vault Backup / Restore
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = palette.accent)
                        Spacer(Modifier.width(8.dp))
                        Text("E2EE Key Vault", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = if (hasBackup) "Encrypted PBKDF2 key backup is stored on your account." else "Back up your ECDH P-256 private key with a passphrase to recover messages on another device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { keyPassphrase = ""; showBackupDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentContrast),
                            modifier = Modifier.weight(1f).testTag("backup_key_button"),
                        ) {
                            Text(if (hasBackup) "Update Backup" else "Back Up Key")
                        }
                        OutlinedButton(
                            onClick = { keyPassphrase = ""; showBackupDialog = false },
                            enabled = hasBackup,
                            modifier = Modifier.weight(1f).testTag("restore_key_button"),
                        ) {
                            Text("Restore Key")
                        }
                    }
                }
            }
        }

        // Blocked Users
        if (blockedUids.isNotEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text("Blocked Users (${blockedUids.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        blockedUids.forEach { uid ->
                            val user = allUsers.firstOrNull { it.uid == uid }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                UserAvatar(user?.displayName ?: uid.take(6), user?.photoURL, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(user?.displayName ?: "User $uid", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { onUnblockUser(uid) }) { Text("Unblock") }
                            }
                        }
                    }
                }
            }
        }

        // Storage & Account Actions
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val dir = File(context.cacheDir, "fsmedia_cache")
                            if (dir.exists()) dir.deleteRecursively()
                            onShowToast("Local media cache cleared")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Clear Media Cache")
                    }
                    OutlinedButton(
                        onClick = { showSignOutConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                    Button(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_account_button"),
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Delete Account Data")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(84.dp)) }
    }

    if (showBackupDialog != null) {
        val isBackup = showBackupDialog == true
        AlertDialog(
            onDismissRequest = { showBackupDialog = null },
            containerColor = palette.bgElevated,
            title = { Text(if (isBackup) "Encrypt Key Backup" else "Restore Key Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isBackup) "Enter a strong passphrase (min 6 characters) to wrap your E2EE private key."
                        else "Enter your backup passphrase to decrypt and restore your identity key.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    OutlinedTextField(
                        value = keyPassphrase,
                        onValueChange = { keyPassphrase = it },
                        label = { Text("Passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        colors = glassTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isBackup) onBackupKey(keyPassphrase) else onRestoreKey(keyPassphrase)
                        showBackupDialog = null
                    },
                    enabled = keyPassphrase.length >= 6,
                ) {
                    Text(if (isBackup) "Back Up" else "Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupDialog = null }) { Text("Cancel") }
            },
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            containerColor = palette.bgElevated,
            title = { Text("Sign Out?") },
            text = { Text("You can sign back in with Google anytime. Your local E2EE keys remain protected on this device.") },
            confirmButton = {
                Button(onClick = { showSignOutConfirm = false; onSignOut() }) { Text("Sign Out") }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = palette.bgElevated,
            title = { Text("Delete Account Data?") },
            text = { Text("This removes your public directory profile, private settings, and claimed @username, then signs you out.") },
            confirmButton = {
                Button(
                    onClick = { showDeleteConfirm = false; onDeleteAccount() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PrivacyScopeRow(
    label: String,
    currentValue: String,
    onSelect: (String) -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val next = when (currentValue) {
        "everyone" -> "contacts"
        "contacts" -> "nobody"
        else -> "everyone"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onSelect(next) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = palette.accentSoft,
            border = BorderStroke(1.dp, palette.glassBorder),
        ) {
            Text(
                text = currentValue.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

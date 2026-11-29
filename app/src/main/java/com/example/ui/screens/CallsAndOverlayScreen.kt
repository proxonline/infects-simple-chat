package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CallSession
import com.example.data.model.CallSignal
import com.example.data.model.PublicUser
import com.example.data.model.UiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.UserAvatar
import com.example.ui.theme.LocalSimpleChatPalette
import com.example.util.Formatters
import com.example.util.WebRtcManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@Composable
fun CallsScreen(
    callsState: UiState<List<CallSession>>,
    allUsers: List<PublicUser>,
    currentUserId: String,
    onStartCall: (PublicUser, String) -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    var showNewCallDialog by remember { mutableStateOf(false) }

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
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Calls",
                    style = MaterialTheme.typography.headlineLarge,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Encrypted Signaling & WebRTC Media",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = { showNewCallDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.accentContrast),
                modifier = Modifier.testTag("new_call_button"),
            ) {
                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Call", maxLines = 1)
            }
        }

        when (callsState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
            is UiState.Error -> GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(callsState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
            }
            is UiState.Success -> {
                if (callsState.data.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Icon(Icons.Rounded.Call, contentDescription = null, tint = palette.accent, modifier = Modifier.size(44.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.empty_calls), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(callsState.data, key = { it.id }) { call ->
                            val isOutgoing = call.callerId == currentUserId
                            val peerName = if (call.group) {
                                call.calleeName ?: "Group Call"
                            } else if (isOutgoing) {
                                call.calleeName ?: "Member"
                            } else {
                                call.callerName
                            }
                            val peerPhoto = if (isOutgoing) call.calleePhotoURL else call.callerPhotoURL
                            val peerUid = if (isOutgoing) call.calleeId else call.callerId
                            val peerUser = allUsers.firstOrNull { it.uid == peerUid }

                            GlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(peerName, peerPhoto, size = 44.dp, isGroup = call.group)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = peerName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (isOutgoing) Icons.Rounded.CallMade else Icons.Rounded.CallReceived,
                                                contentDescription = null,
                                                tint = if (call.status in listOf("rejected", "missed", "failed")) MaterialTheme.colorScheme.error else palette.accent,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            val dur = if (call.durationSeconds > 0L) " • ${Formatters.formatDuration(call.durationSeconds)}" else ""
                                            Text(
                                                text = "${call.callType.replaceFirstChar { it.uppercase() }} • ${call.status}$dur",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (peerUser != null) {
                                        IconButton(onClick = { onStartCall(peerUser, "audio") }) {
                                            Icon(Icons.Rounded.Call, contentDescription = "Audio call $peerName", tint = palette.accent)
                                        }
                                        IconButton(onClick = { onStartCall(peerUser, "video") }) {
                                            Icon(Icons.Rounded.Videocam, contentDescription = "Video call $peerName", tint = palette.textPrimary)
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

    if (showNewCallDialog) {
        val peers = allUsers.filter { it.uid != currentUserId }
        AlertDialog(
            onDismissRequest = { showNewCallDialog = false },
            containerColor = palette.bgElevated,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textPrimary,
            title = { Text("Start Call") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(peers, key = { it.uid }) { user ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            UserAvatar(user.displayName, user.photoURL, size = 38.dp, status = user.status)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.displayName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1)
                            }
                            IconButton(onClick = { showNewCallDialog = false; onStartCall(user, "audio") }) {
                                Icon(Icons.Rounded.Call, contentDescription = "Voice call", tint = palette.accent)
                            }
                            IconButton(onClick = { showNewCallDialog = false; onStartCall(user, "video") }) {
                                Icon(Icons.Rounded.Videocam, contentDescription = "Video call", tint = palette.textPrimary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNewCallDialog = false }) { Text("Close") } },
        )
    }
}

@Composable
fun CallOverlayView(
    call: CallSession,
    currentUserId: String,
    allUsers: List<PublicUser>,
    signalsFlow: Flow<List<CallSignal>>,
    onSendSignal: suspend (toUid: String, type: String, sdp: String?, sdpMid: String?, sdpMLineIndex: Int?, candidate: String?) -> Unit,
    onDeleteSignal: suspend (signalId: String) -> Unit,
    onAccept: () -> Unit,
    onEnd: (Boolean, Long) -> Unit,
) {
    val palette = LocalSimpleChatPalette.current
    val context = LocalContext.current

    val usersById = remember(allUsers) { allUsers.associateBy { it.uid } }
    val isCaller = call.callerId == currentUserId
    val isConnected = call.status == "connected"
    val isIncomingRinging = !isCaller && call.status == "ringing"

    val peerName = if (call.group) {
        call.calleeName ?: "Group Call"
    } else if (isCaller) {
        call.calleeName ?: "Member"
    } else {
        call.callerName
    }
    val peerPhoto = if (isCaller) call.calleePhotoURL else call.callerPhotoURL

    var micMuted by remember(call.id) { mutableStateOf(false) }
    var speakerOn by remember(call.id) { mutableStateOf(call.callType == "video") }
    var camOff by remember(call.id) { mutableStateOf(call.callType != "video") }
    var elapsedSeconds by remember(call.id) { mutableLongStateOf(0L) }

    var hasAudioPerm by remember(call.id) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCamPerm by remember(call.id) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        results[Manifest.permission.RECORD_AUDIO]?.let { hasAudioPerm = it }
        results[Manifest.permission.CAMERA]?.let { hasCamPerm = it }
    }

    LaunchedEffect(call.id) {
        val needed = mutableListOf<String>()
        if (!hasAudioPerm) needed += Manifest.permission.RECORD_AUDIO
        if (call.callType == "video" && !hasCamPerm) needed += Manifest.permission.CAMERA
        if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())
    }

    val webRtc = remember(call.id) {
        WebRtcManager(
            context = context,
            myUid = currentUserId,
            initialVideoEnabled = call.callType == "video" && hasCamPerm,
            onSendSignal = onSendSignal,
        )
    }
    DisposableEffect(webRtc) {
        onDispose { webRtc.dispose() }
    }

    val localVideoTrack by webRtc.localVideoTrack.collectAsStateWithLifecycle()
    val remoteVideoTracks by webRtc.remoteVideoTracks.collectAsStateWithLifecycle()
    val connectionLabel by webRtc.connectionStateLabel.collectAsStateWithLifecycle()

    LaunchedEffect(hasAudioPerm) {
        if (hasAudioPerm) webRtc.ensureAudioInitialized()
    }
    LaunchedEffect(micMuted) {
        webRtc.setMicMuted(micMuted)
    }
    LaunchedEffect(speakerOn) {
        webRtc.setSpeakerphone(speakerOn)
    }
    LaunchedEffect(camOff, hasCamPerm) {
        webRtc.setCameraEnabled(hasCamPerm && !camOff)
    }

    LaunchedEffect(call.participants, isConnected) {
        webRtc.syncParticipants(call.participants, isCallConnected = isConnected)
    }

    val processedSignals = remember(call.id) { mutableSetOf<String>() }
    LaunchedEffect(call.id, signalsFlow) {
        signalsFlow.collect { signals ->
            for (sig in signals) {
                if (sig.toUid == currentUserId && processedSignals.add(sig.id)) {
                    webRtc.handleIncomingSignal(sig)
                    runCatching { onDeleteSignal(sig.id) }
                }
            }
        }
    }

    LaunchedEffect(isConnected) {
        if (isConnected) {
            while (true) {
                delay(1000L)
                elapsedSeconds++
            }
        }
    }

    val showLocalPip = localVideoTrack != null && !camOff && hasCamPerm

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A0614), Color(0xFF1A0E2E), Color(0xFF06040A))
                )
            ),
    ) {
        // Remote Video Stage (TextureView-based so Compose z-order & rounded clipping work cleanly)
        if (remoteVideoTracks.isNotEmpty()) {
            val remoteEntries = remoteVideoTracks.entries.toList()
            if (remoteEntries.size == 1) {
                val (_, track) = remoteEntries.first()
                Box(modifier = Modifier.fillMaxSize()) {
                    WebRtcVideoSurface(
                        track = track,
                        eglContext = webRtc.eglBase.eglBaseContext,
                        mirror = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Subtle scrims for top header & bottom call controls legibility
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f))
                                )
                            )
                    )
                }
            } else {
                // Multi-participant mesh video grid
                val rows = remoteEntries.chunked(2)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = 104.dp, bottom = 196.dp, start = 12.dp, end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows.forEach { rowEntries ->
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowEntries.forEach { (remoteUid, track) ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize(),
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        WebRtcVideoSurface(
                                            track = track,
                                            eglContext = webRtc.eglBase.eglBaseContext,
                                            mirror = false,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color.Black.copy(alpha = 0.55f),
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(8.dp),
                                        ) {
                                            Text(
                                                text = usersById[remoteUid]?.displayName ?: "Member",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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

        // Foreground Call Chrome (Non-overlapping Header, Audio Avatar Stage, Self-View PiP, Controls)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            if (remoteVideoTracks.isEmpty()) {
                // Audio / connecting layout: top E2EE badge sits cleanly above the Self-View PiP,
                // and avatar + name center cleanly below or beside without colliding with the PiP.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.accentSoft,
                        border = BorderStroke(1.dp, palette.glassBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isConnected) connectionLabel else "End-to-End Call Signaling",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(Modifier.height(if (showLocalPip) 172.dp else 44.dp))
                    UserAvatar(peerName, peerPhoto, size = 104.dp, isGroup = call.group)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = peerName,
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when {
                            isIncomingRinging -> "Incoming ${call.callType} call…"
                            isConnected -> Formatters.formatDuration(elapsedSeconds)
                            else -> "Ringing…"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    if (!hasAudioPerm) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Microphone permission required for call audio",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFCA5A5),
                        )
                    }
                }
            } else {
                // Active remote video layout: keep header pinned left with trailing clearance for top-right PiP
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(end = if (showLocalPip) 118.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = connectionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        text = peerName,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = Formatters.formatDuration(elapsedSeconds),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    if (!hasAudioPerm) {
                        Text(
                            text = "Microphone permission required",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFCA5A5),
                        )
                    }
                }
            }

            // Local Self-View PiP overlay when camera is active (always below top pill, never collides)
            val activeLocalTrack = localVideoTrack
            if (activeLocalTrack != null && !camOff && hasCamPerm) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = if (remoteVideoTracks.isEmpty()) 44.dp else 0.dp)
                        .width(104.dp)
                        .height(148.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF140D24))
                        .border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.40f)), RoundedCornerShape(16.dp)),
                ) {
                    WebRtcVideoSurface(
                        track = activeLocalTrack,
                        eglContext = webRtc.eglBase.eglBaseContext,
                        mirror = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (remoteVideoTracks.size == 1 && !isIncomingRinging) {
                    val remoteUid = remoteVideoTracks.keys.first()
                    val remoteLabel = usersById[remoteUid]?.displayName ?: peerName
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.48f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    ) {
                        Text(
                            text = remoteLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }

                if (isIncomingRinging) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Button(
                            onClick = { onEnd(false, 0L) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("decline_call_button"),
                        ) {
                            Icon(Icons.Rounded.CallEnd, contentDescription = "Decline call", tint = Color.White)
                        }
                        Button(
                            onClick = onAccept,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("answer_call_button"),
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = "Answer call", tint = Color.White)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        CallToggleButton(
                            icon = if (micMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = if (micMuted) "Unmute" else "Mute",
                            active = micMuted,
                            modifier = Modifier.testTag("call_mute_button"),
                            onClick = { micMuted = !micMuted },
                        )
                        CallToggleButton(
                            icon = if (speakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            label = if (speakerOn) "Speaker" else "Earpiece",
                            active = speakerOn,
                            modifier = Modifier.testTag("call_speaker_button"),
                            onClick = { speakerOn = !speakerOn },
                        )
                        CallToggleButton(
                            icon = if (camOff || !hasCamPerm) Icons.Rounded.VideocamOff else Icons.Rounded.Videocam,
                            label = if (camOff || !hasCamPerm) "Cam Off" else "Cam On",
                            active = !camOff && hasCamPerm,
                            modifier = Modifier.testTag("call_camera_button"),
                            onClick = {
                                if (camOff && !hasCamPerm) {
                                    camOff = false
                                    permLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                                } else {
                                    camOff = !camOff
                                }
                            },
                        )
                        if (!camOff && hasCamPerm) {
                            CallToggleButton(
                                icon = Icons.Rounded.Cameraswitch,
                                label = "Flip",
                                active = false,
                                modifier = Modifier.testTag("call_flip_camera_button"),
                                onClick = { webRtc.switchCamera() },
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = { onEnd(isConnected, elapsedSeconds) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("end_call_button"),
                    ) {
                        Icon(Icons.Rounded.CallEnd, contentDescription = "End call", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WebRtcVideoSurface(
    track: VideoTrack,
    eglContext: EglBase.Context,
    mirror: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val renderer = remember(eglContext) {
        WebRtcTextureView(context, eglContext)
    }
    LaunchedEffect(renderer, mirror) {
        renderer.setMirror(mirror)
    }
    DisposableEffect(renderer, track) {
        runCatching { track.addSink(renderer) }
        onDispose {
            runCatching { track.removeSink(renderer) }
        }
    }
    DisposableEffect(renderer) {
        onDispose {
            renderer.releaseView()
        }
    }
    AndroidView(
        factory = { renderer },
        modifier = modifier,
    )
}

private class WebRtcTextureView(
    context: Context,
    eglContext: EglBase.Context,
) : TextureView(context), TextureView.SurfaceTextureListener, VideoSink {

    private val eglRenderer = EglRenderer("WebRtcTextureView")
    private var initialized = false
    @Volatile
    private var hasSurface = false

    init {
        surfaceTextureListener = this
        isOpaque = false
        eglRenderer.init(eglContext, EglBase.CONFIG_PLAIN, GlRectDrawer())
        initialized = true
    }

    fun setMirror(mirror: Boolean) {
        if (initialized) eglRenderer.setMirror(mirror)
    }

    override fun onFrame(frame: VideoFrame) {
        if (initialized && hasSurface) {
            eglRenderer.onFrame(frame)
        }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        hasSurface = true
        eglRenderer.createEglSurface(surface)
        if (width > 0 && height > 0) {
            eglRenderer.setLayoutAspectRatio(width.toFloat() / height.toFloat())
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        if (width > 0 && height > 0) {
            eglRenderer.setLayoutAspectRatio(width.toFloat() / height.toFloat())
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        hasSurface = false
        val latch = CountDownLatch(1)
        eglRenderer.releaseEglSurface { latch.countDown() }
        runCatching { latch.await(500L, TimeUnit.MILLISECONDS) }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    fun releaseView() {
        if (initialized) {
            initialized = false
            hasSurface = false
            surfaceTextureListener = null
            runCatching { eglRenderer.clearImage() }
            runCatching { eglRenderer.release() }
        }
    }
}

@Composable
private fun CallToggleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = if (active) Color.White else Color.White.copy(alpha = 0.18f),
            contentColor = if (active) Color.Black else Color.White,
            border = if (active) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
            modifier = modifier
                .size(56.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
    }
}

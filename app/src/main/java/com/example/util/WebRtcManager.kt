package com.example.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.CallSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

class WebRtcManager(
    context: Context,
    private val myUid: String,
    initialVideoEnabled: Boolean,
    private val onSendSignal: suspend (
        toUid: String,
        type: String,
        sdp: String?,
        sdpMid: String?,
        sdpMLineIndex: Int?,
        candidate: String?,
    ) -> Unit,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val disposed = AtomicBoolean(false)
    private val isCallConnectedFlag = AtomicBoolean(false)

    val eglBase: EglBase = EglBase.create()
    private val audioModule: JavaAudioDeviceModule
    private val factory: PeerConnectionFactory

    private var audioSource: org.webrtc.AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var lastMicMuted: Boolean = false

    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var cameraCapturer: CameraVideoCapturer? = null

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTracks = MutableStateFlow<Map<String, VideoTrack>>(emptyMap())
    val remoteVideoTracks: StateFlow<Map<String, VideoTrack>> = _remoteVideoTracks.asStateFlow()

    private val _connectionStateLabel = MutableStateFlow("Preparing encrypted media…")
    val connectionStateLabel: StateFlow<String> = _connectionStateLabel.asStateFlow()

    private val peers = ConcurrentHashMap<String, PeerConnection>()
    private val pendingRemoteIce = ConcurrentHashMap<String, MutableList<IceCandidate>>()
    private val remoteDescSet = ConcurrentHashMap<String, Boolean>()
    private val offerInitiated = ConcurrentHashMap<String, Boolean>()
    private val makingOffer = ConcurrentHashMap<String, Boolean>()
    private val pendingNegotiation = ConcurrentHashMap<String, Boolean>()

    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
    )

    init {
        ensureFactoryInitialized(appContext)
        audioModule = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioModule)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()

        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
            configureAudioTrack()
        }
        setSpeakerphone(initialVideoEnabled)
        if (initialVideoEnabled && hasPermission(Manifest.permission.CAMERA)) {
            startLocalCameraCapture()
        }
    }

    private fun hasPermission(perm: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, perm) == PackageManager.PERMISSION_GRANTED

    private fun configureAudioTrack() {
        if (disposed.get() || localAudioTrack != null) return
        try {
            val src = factory.createAudioSource(MediaConstraints())
            audioSource = src
            localAudioTrack = factory.createAudioTrack("sc_audio_$myUid", src).apply {
                setEnabled(!lastMicMuted)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio track setup deferred: ${e.message}")
        }
    }

    fun ensureAudioInitialized() {
        if (disposed.get() || !hasPermission(Manifest.permission.RECORD_AUDIO)) return
        if (localAudioTrack == null) {
            configureAudioTrack()
        }
        val audioTrack = localAudioTrack ?: return
        audioTrack.setEnabled(!lastMicMuted)
        peers.forEach { (remoteUid, pc) ->
            val alreadyAttached = runCatching {
                pc.senders.any { it.track()?.kind() == "audio" }
            }.getOrDefault(false)
            if (!alreadyAttached) {
                runCatching { pc.addTrack(audioTrack, listOf(STREAM_ID)) }
                if (isCallConnectedFlag.get()) {
                    negotiatePeer(remoteUid, pc)
                }
            }
        }
    }

    fun startLocalCameraCapture() {
        if (disposed.get()) return
        if (!hasPermission(Manifest.permission.CAMERA)) return
        if (cameraCapturer != null) {
            _localVideoTrack.value?.setEnabled(true)
            return
        }
        try {
            val enumerator = Camera2Enumerator(appContext)
            val deviceNames = enumerator.deviceNames
            val chosenName = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                ?: deviceNames.firstOrNull()
                ?: return

            val supportedFormats = enumerator.getSupportedFormats(chosenName).orEmpty()
            val bestFormat = supportedFormats
                .filter { it.width <= 1280 && it.height <= 1280 }
                .minByOrNull { abs(it.width - 1280) + abs(it.height - 720) }
                ?: supportedFormats.minByOrNull { it.width * it.height }

            val captureWidth = bestFormat?.width ?: 640
            val captureHeight = bestFormat?.height ?: 480
            val captureFps = bestFormat?.framerate?.max?.let { maxRate ->
                val normalized = if (maxRate > 1000) maxRate / 1000 else maxRate
                normalized.coerceIn(15, 30)
            } ?: 30

            val capturer = enumerator.createCapturer(chosenName, null) ?: return
            val texHelper = SurfaceTextureHelper.create("WebRtcCaptureThread", eglBase.eglBaseContext)
            val vSource = factory.createVideoSource(capturer.isScreencast)
            capturer.initialize(texHelper, appContext, vSource.capturerObserver)
            capturer.startCapture(captureWidth, captureHeight, captureFps)

            val track = factory.createVideoTrack("sc_video_$myUid", vSource).apply {
                setEnabled(true)
            }
            cameraCapturer = capturer
            surfaceTextureHelper = texHelper
            videoSource = vSource
            _localVideoTrack.value = track

            peers.forEach { (remoteUid, pc) ->
                val hasVideoSender = runCatching {
                    pc.senders.any { it.track()?.kind() == "video" }
                }.getOrDefault(false)
                if (!hasVideoSender) {
                    runCatching { pc.addTrack(track, listOf(STREAM_ID)) }
                    if (isCallConnectedFlag.get()) {
                        negotiatePeer(remoteUid, pc)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Camera capture unavailable: ${e.message}")
        }
    }

    fun setMicMuted(muted: Boolean) {
        lastMicMuted = muted
        localAudioTrack?.setEnabled(!muted)
    }

    fun setCameraEnabled(enabled: Boolean) {
        if (enabled && cameraCapturer == null) {
            startLocalCameraCapture()
        } else {
            _localVideoTrack.value?.setEnabled(enabled)
        }
    }

    fun switchCamera() {
        cameraCapturer?.switchCamera(null)
    }

    fun setSpeakerphone(speakerOn: Boolean) {
        try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (speakerOn) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                val device = am.availableCommunicationDevices.firstOrNull { it.type == targetType }
                if (device != null) {
                    am.setCommunicationDevice(device)
                    return
                }
            }
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speakerOn
        } catch (e: Exception) {
            Log.w(TAG, "Audio routing error: ${e.message}")
        }
    }

    fun syncParticipants(participantUids: List<String>, isCallConnected: Boolean) {
        if (disposed.get() || !isCallConnected) return
        isCallConnectedFlag.set(true)
        ensureAudioInitialized()
        val remotePeers = participantUids.filter { it.isNotBlank() && it != myUid }
        remotePeers.forEach { remoteUid ->
            val pc = getOrCreatePeer(remoteUid)
            // Deterministic initial offerer avoids SDP glare in P2P & multi-party mesh
            if (myUid < remoteUid && offerInitiated.putIfAbsent(remoteUid, true) == null) {
                negotiatePeer(remoteUid, pc)
            }
        }
    }

    fun handleIncomingSignal(signal: CallSignal) {
        if (disposed.get()) return
        if (signal.toUid != myUid || signal.fromUid == myUid) return
        val remoteUid = signal.fromUid
        val pc = getOrCreatePeer(remoteUid)
        val polite = myUid > remoteUid

        when (signal.type) {
            "offer" -> {
                val sdp = signal.sdp ?: return
                val desc = SessionDescription(SessionDescription.Type.OFFER, sdp)
                val offerCollision = (makingOffer[remoteUid] == true) ||
                    (pc.signalingState() != PeerConnection.SignalingState.STABLE)
                if (offerCollision && !polite) {
                    return
                }
                if (offerCollision && polite) {
                    pc.setLocalDescription(SimpleSdpObserver(
                        onSuccess = {
                            applyRemoteOfferAndAnswer(remoteUid, pc, desc)
                        }
                    ), SessionDescription(SessionDescription.Type.ROLLBACK, ""))
                } else {
                    applyRemoteOfferAndAnswer(remoteUid, pc, desc)
                }
            }
            "answer" -> {
                val sdp = signal.sdp ?: return
                val desc = SessionDescription(SessionDescription.Type.ANSWER, sdp)
                pc.setRemoteDescription(SimpleSdpObserver(
                    onSuccess = {
                        remoteDescSet[remoteUid] = true
                        flushPendingIce(remoteUid, pc)
                        if (pendingNegotiation.remove(remoteUid) == true && isCallConnectedFlag.get()) {
                            negotiatePeer(remoteUid, pc)
                        }
                    }
                ), desc)
            }
            "ice" -> {
                val candidate = signal.candidate ?: return
                val ice = IceCandidate(signal.sdpMid ?: "", signal.sdpMLineIndex ?: 0, candidate)
                if (remoteDescSet[remoteUid] == true) {
                    pc.addIceCandidate(ice)
                } else {
                    pendingRemoteIce.getOrPut(remoteUid) { mutableListOf() }.add(ice)
                }
            }
        }
    }

    private fun applyRemoteOfferAndAnswer(
        remoteUid: String,
        pc: PeerConnection,
        desc: SessionDescription,
    ) {
        pc.setRemoteDescription(SimpleSdpObserver(
            onSuccess = {
                remoteDescSet[remoteUid] = true
                flushPendingIce(remoteUid, pc)
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                }
                pc.createAnswer(SimpleSdpObserver(
                    onCreateSuccess = { answer ->
                        pc.setLocalDescription(SimpleSdpObserver(
                            onSuccess = {
                                scope.launch {
                                    onSendSignal(remoteUid, "answer", answer.description, null, null, null)
                                }
                                if (pendingNegotiation.remove(remoteUid) == true && isCallConnectedFlag.get()) {
                                    negotiatePeer(remoteUid, pc)
                                }
                            }
                        ), answer)
                    }
                ), constraints)
            }
        ), desc)
    }

    private fun getOrCreatePeer(remoteUid: String): PeerConnection {
        peers[remoteUid]?.let { return it }
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val observer = object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null || disposed.get()) return
                scope.launch {
                    onSendSignal(
                        remoteUid,
                        "ice",
                        null,
                        candidate.sdpMid,
                        candidate.sdpMLineIndex,
                        candidate.sdp,
                    )
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    _remoteVideoTracks.value = _remoteVideoTracks.value + (remoteUid to track)
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    _remoteVideoTracks.value = _remoteVideoTracks.value + (remoteUid to track)
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTING ->
                        _connectionStateLabel.value = "Negotiating P2P WebRTC…"
                    PeerConnection.PeerConnectionState.CONNECTED ->
                        _connectionStateLabel.value = "Connected • P2P Encrypted Media"
                    PeerConnection.PeerConnectionState.DISCONNECTED,
                    PeerConnection.PeerConnectionState.FAILED ->
                        _connectionStateLabel.value = "Reconnecting media…"
                    else -> Unit
                }
            }

            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {
                if (newState == PeerConnection.SignalingState.STABLE &&
                    pendingNegotiation.remove(remoteUid) == true &&
                    isCallConnectedFlag.get()
                ) {
                    peers[remoteUid]?.let { negotiatePeer(remoteUid, it) }
                }
            }

            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) = Unit
            override fun onIceConnectionReceivingChange(p0: Boolean) = Unit
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) = Unit
            override fun onAddStream(p0: MediaStream?) = Unit
            override fun onRemoveStream(p0: MediaStream?) = Unit
            override fun onDataChannel(p0: DataChannel?) = Unit

            override fun onRenegotiationNeeded() {
                if (disposed.get() || !isCallConnectedFlag.get()) return
                peers[remoteUid]?.let { pc ->
                    if (offerInitiated[remoteUid] == true || remoteDescSet[remoteUid] == true) {
                        negotiatePeer(remoteUid, pc)
                    }
                }
            }
        }
        val pc = factory.createPeerConnection(config, observer)
            ?: throw IllegalStateException("Unable to create WebRTC PeerConnection")
        localAudioTrack?.let { pc.addTrack(it, listOf(STREAM_ID)) }
        _localVideoTrack.value?.let { pc.addTrack(it, listOf(STREAM_ID)) }
        peers[remoteUid] = pc
        return pc
    }

    private fun negotiatePeer(remoteUid: String, pc: PeerConnection) {
        if (disposed.get()) return
        if (makingOffer[remoteUid] == true || pc.signalingState() != PeerConnection.SignalingState.STABLE) {
            pendingNegotiation[remoteUid] = true
            return
        }
        makingOffer[remoteUid] = true
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        pc.createOffer(SimpleSdpObserver(
            onCreateSuccess = { offer ->
                pc.setLocalDescription(SimpleSdpObserver(
                    onSuccess = {
                        makingOffer[remoteUid] = false
                        offerInitiated[remoteUid] = true
                        scope.launch {
                            onSendSignal(remoteUid, "offer", offer.description, null, null, null)
                        }
                    },
                    onFailure = {
                        makingOffer[remoteUid] = false
                    }
                ), offer)
            },
            onFailure = {
                makingOffer[remoteUid] = false
            }
        ), constraints)
    }

    private fun flushPendingIce(remoteUid: String, pc: PeerConnection) {
        val list = pendingRemoteIce.remove(remoteUid) ?: return
        list.forEach { pc.addIceCandidate(it) }
    }

    fun dispose() {
        if (!disposed.compareAndSet(false, true)) return
        scope.cancel()
        runCatching {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am?.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                am?.isSpeakerphoneOn = false
            }
            am?.mode = AudioManager.MODE_NORMAL
        }
        peers.values.forEach { runCatching { it.dispose() } }
        peers.clear()
        runCatching { cameraCapturer?.stopCapture() }
        runCatching { cameraCapturer?.dispose() }
        cameraCapturer = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { _localVideoTrack.value?.dispose() }
        _localVideoTrack.value = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { audioModule.release() }
        runCatching { factory.dispose() }
        runCatching { eglBase.release() }
    }

    private class SimpleSdpObserver(
        private val onCreateSuccess: ((SessionDescription) -> Unit)? = null,
        private val onSuccess: (() -> Unit)? = null,
        private val onFailure: ((String?) -> Unit)? = null,
    ) : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {
            if (desc != null) onCreateSuccess?.invoke(desc)
        }
        override fun onSetSuccess() {
            onSuccess?.invoke()
        }
        override fun onCreateFailure(err: String?) {
            Log.w(TAG, "SDP create error: $err")
            onFailure?.invoke(err)
        }
        override fun onSetFailure(err: String?) {
            Log.w(TAG, "SDP set error: $err")
            onFailure?.invoke(err)
        }
    }

    companion object {
        private const val TAG = "WebRtcManager"
        private const val STREAM_ID = "simplechat_stream"
        private val initialized = AtomicBoolean(false)

        private fun ensureFactoryInitialized(context: Context) {
            if (initialized.compareAndSet(false, true)) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(context)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
            }
        }
    }
}

package com.example.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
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

enum class WebRtcConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    FAILED,
    CLOSED
}

class WebRtcCallManager(
    private val context: Context
) {
    companion object {
        private const val TAG = "HiduWebRTC"
        @Volatile
        private var factoryInitialized = false

        private val ICE_SERVERS = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer()
        )
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var eglBase: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null

    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var cameraCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var remoteDescriptionSet = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()

    private var savedAudioMode: Int = AudioManager.MODE_NORMAL
    private var savedSpeakerphoneOn: Boolean = false
    private var audioConfigured = false

    private var incomingRingtone: Ringtone? = null
    private var ringbackTone: ToneGenerator? = null

    private val _connectionState = MutableStateFlow(WebRtcConnectionState.IDLE)
    val connectionState: StateFlow<WebRtcConnectionState> = _connectionState.asStateFlow()

    private val _localVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrackFlow: StateFlow<VideoTrack?> = _localVideoTrackFlow.asStateFlow()

    private val _remoteVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrackFlow: StateFlow<VideoTrack?> = _remoteVideoTrackFlow.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    val eglBaseContext: EglBase.Context?
        get() = eglBase?.eglBaseContext

    fun startIncomingRingtone() {
        stopRinging()
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val ringtone = RingtoneManager.getRingtone(appContext, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.isLooping = true
            }
            ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone.play()
            incomingRingtone = ringtone
        }.onFailure { e ->
            Log.w(TAG, "Unable to play incoming ringtone: ${e.message}")
        }
    }

    fun startOutgoingRingback() {
        stopRinging()
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70)
            tone.startTone(ToneGenerator.TONE_SUP_RINGTONE)
            ringbackTone = tone
        }.onFailure { e ->
            Log.w(TAG, "Unable to start ringback tone: ${e.message}")
        }
    }

    fun stopRinging() {
        runCatching { incomingRingtone?.stop() }
        incomingRingtone = null
        runCatching {
            ringbackTone?.stopTone()
            ringbackTone?.release()
        }
        ringbackTone = null
    }

    fun initializeSession(
        isVideo: Boolean,
        onLocalIceCandidate: (IceCandidate) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        return try {
            release()
            ensureFactoryInitialized()

            val egl = EglBase.create()
            eglBase = egl

            val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)
            val factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
            peerConnectionFactory = factory

            configureAudioForCall(speakerOn = isVideo)

            val rtcConfig = PeerConnection.RTCConfiguration(ICE_SERVERS).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }

            val pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) {
                    onLocalIceCandidate(candidate)
                }

                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit

                override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit

                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                    Log.d(TAG, "ICE connection state: $state")
                    _connectionState.value = when (state) {
                        PeerConnection.IceConnectionState.NEW,
                        PeerConnection.IceConnectionState.CHECKING -> WebRtcConnectionState.CONNECTING
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> WebRtcConnectionState.CONNECTED
                        PeerConnection.IceConnectionState.DISCONNECTED -> WebRtcConnectionState.RECONNECTING
                        PeerConnection.IceConnectionState.FAILED -> WebRtcConnectionState.FAILED
                        PeerConnection.IceConnectionState.CLOSED -> WebRtcConnectionState.CLOSED
                    }
                }

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                    Log.d(TAG, "PeerConnection state: $newState")
                    when (newState) {
                        PeerConnection.PeerConnectionState.CONNECTED -> {
                            _connectionState.value = WebRtcConnectionState.CONNECTED
                        }
                        PeerConnection.PeerConnectionState.DISCONNECTED -> {
                            _connectionState.value = WebRtcConnectionState.RECONNECTING
                        }
                        PeerConnection.PeerConnectionState.FAILED -> {
                            _connectionState.value = WebRtcConnectionState.FAILED
                        }
                        PeerConnection.PeerConnectionState.CLOSED -> {
                            _connectionState.value = WebRtcConnectionState.CLOSED
                        }
                        else -> Unit
                    }
                }

                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
                override fun onAddStream(stream: MediaStream) {
                    stream.videoTracks?.firstOrNull()?.let { track ->
                        _remoteVideoTrackFlow.value = track
                    }
                }
                override fun onRemoveStream(stream: MediaStream) = Unit
                override fun onDataChannel(channel: DataChannel) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onAddTrack(receiver: RtpReceiver, streams: Array<out MediaStream>) {
                    val track = receiver.track()
                    if (track is VideoTrack) {
                        _remoteVideoTrackFlow.value = track
                    }
                }

                override fun onTrack(transceiver: RtpTransceiver) {
                    val track = transceiver.receiver.track()
                    if (track is VideoTrack) {
                        _remoteVideoTrackFlow.value = track
                    }
                }
            })

            if (pc == null) {
                onError("Failed to create WebRTC PeerConnection")
                release()
                return false
            }
            peerConnection = pc
            _connectionState.value = WebRtcConnectionState.CONNECTING

            // Local Audio Track
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val aSource = factory.createAudioSource(audioConstraints)
            val aTrack = factory.createAudioTrack("hidu_audio_track", aSource)
            aTrack.setEnabled(true)
            audioSource = aSource
            localAudioTrack = aTrack
            pc.addTrack(aTrack, listOf("hidu_media_stream"))

            // Local Video Track (Video Calls)
            if (isVideo) {
                startCameraCapture(factory, egl, pc)
            }
            true
        } catch (e: Throwable) {
            Log.e(TAG, "WebRTC initialization failed", e)
            onError(e.message ?: "Failed to initialize WebRTC call engine")
            release()
            false
        }
    }

    private fun startCameraCapture(
        factory: PeerConnectionFactory,
        egl: EglBase,
        pc: PeerConnection
    ) {
        val enumerator = Camera2Enumerator(appContext)
        val deviceNames = enumerator.deviceNames
        val selectedCamera = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: deviceNames.firstOrNull()
            ?: return
        _isFrontCamera.value = enumerator.isFrontFacing(selectedCamera)

        val capturer = enumerator.createCapturer(selectedCamera, null) ?: return
        val textureHelper = SurfaceTextureHelper.create("HiduCaptureThread", egl.eglBaseContext)
        val vSource = factory.createVideoSource(capturer.isScreencast)
        capturer.initialize(textureHelper, appContext, vSource.capturerObserver)
        runCatching { capturer.startCapture(1280, 720, 30) }
            .onFailure {
                runCatching { capturer.startCapture(640, 480, 24) }
            }

        val vTrack = factory.createVideoTrack("hidu_video_track", vSource)
        vTrack.setEnabled(true)

        cameraCapturer = capturer
        surfaceTextureHelper = textureHelper
        videoSource = vSource
        localVideoTrack = vTrack
        _localVideoTrackFlow.value = vTrack
        pc.addTrack(vTrack, listOf("hidu_media_stream"))
    }

    fun createOffer(
        isVideo: Boolean,
        onOfferCreated: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val pc = peerConnection ?: run {
            onError("PeerConnection not initialized")
            return
        }
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", isVideo.toString()))
        }
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription) {
                pc.setLocalDescription(object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) = Unit
                    override fun onSetSuccess() {
                        onOfferCreated(desc.description)
                    }
                    override fun onCreateFailure(err: String?) = onError(err ?: "Offer create failed")
                    override fun onSetFailure(err: String?) = onError(err ?: "Set local offer failed")
                }, desc)
            }
            override fun onSetSuccess() = Unit
            override fun onCreateFailure(err: String?) = onError(err ?: "Offer creation failed")
            override fun onSetFailure(err: String?) = onError(err ?: "Offer set failed")
        }, constraints)
    }

    fun setRemoteOfferAndCreateAnswer(
        offerSdp: String,
        isVideo: Boolean,
        onAnswerCreated: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val pc = peerConnection ?: run {
            onError("PeerConnection not initialized")
            return
        }
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) = Unit
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingRemoteCandidates()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", isVideo.toString()))
                }
                pc.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(answer: SessionDescription) {
                        pc.setLocalDescription(object : SdpObserver {
                            override fun onCreateSuccess(p0: SessionDescription?) = Unit
                            override fun onSetSuccess() {
                                onAnswerCreated(answer.description)
                            }
                            override fun onCreateFailure(err: String?) = onError(err ?: "Answer failed")
                            override fun onSetFailure(err: String?) = onError(err ?: "Set local answer failed")
                        }, answer)
                    }
                    override fun onSetSuccess() = Unit
                    override fun onCreateFailure(err: String?) = onError(err ?: "Answer creation failed")
                    override fun onSetFailure(err: String?) = onError(err ?: "Answer set failed")
                }, constraints)
            }
            override fun onCreateFailure(err: String?) = onError(err ?: "Remote offer failed")
            override fun onSetFailure(err: String?) = onError(err ?: "Set remote offer failed")
        }, remoteDesc)
    }

    fun setRemoteAnswer(answerSdp: String, onError: (String) -> Unit) {
        val pc = peerConnection ?: return
        if (remoteDescriptionSet) return
        val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) = Unit
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingRemoteCandidates()
            }
            override fun onCreateFailure(err: String?) = onError(err ?: "Answer failure")
            override fun onSetFailure(err: String?) = onError(err ?: "Set remote answer failed")
        }, remoteDesc)
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidateSdp: String) {
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidateSdp)
        val pc = peerConnection
        if (pc != null && remoteDescriptionSet) {
            pc.addIceCandidate(ice)
        } else {
            synchronized(pendingRemoteCandidates) {
                pendingRemoteCandidates.add(ice)
            }
        }
    }

    private fun flushPendingRemoteCandidates() {
        val pc = peerConnection ?: return
        val copy = synchronized(pendingRemoteCandidates) {
            val list = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
            list
        }
        copy.forEach { pc.addIceCandidate(it) }
    }

    fun setMicrophoneMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
        runCatching { audioManager.isMicrophoneMute = muted }
    }

    fun setCameraEnabled(enabled: Boolean) {
        localVideoTrack?.setEnabled(enabled)
    }

    fun switchCamera() {
        cameraCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                _isFrontCamera.value = isFront
            }
            override fun onCameraSwitchError(errorDescription: String?) {
                Log.w(TAG, "Camera switch error: $errorDescription")
            }
        })
    }

    fun setSpeakerphoneEnabled(enabled: Boolean) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (enabled) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val device = audioManager.availableCommunicationDevices.firstOrNull { it.type == targetType }
                if (device != null) {
                    audioManager.setCommunicationDevice(device)
                } else {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = enabled
            }
        }.onFailure { e ->
            Log.w(TAG, "Audio routing error: ${e.message}")
        }
    }

    private fun configureAudioForCall(speakerOn: Boolean) {
        runCatching {
            if (!audioConfigured) {
                savedAudioMode = audioManager.mode
                @Suppress("DEPRECATION")
                savedSpeakerphoneOn = audioManager.isSpeakerphoneOn
                audioConfigured = true
            }
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = false
            setSpeakerphoneEnabled(speakerOn)
        }
    }

    private fun restoreAudioState() {
        if (!audioConfigured) return
        runCatching {
            audioManager.isMicrophoneMute = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = savedSpeakerphoneOn
            }
            audioManager.mode = savedAudioMode
        }
        audioConfigured = false
    }

    fun release() {
        stopRinging()
        remoteDescriptionSet = false
        synchronized(pendingRemoteCandidates) {
            pendingRemoteCandidates.clear()
        }
        _localVideoTrackFlow.value = null
        _remoteVideoTrackFlow.value = null
        _connectionState.value = WebRtcConnectionState.IDLE

        runCatching { cameraCapturer?.stopCapture() }
        runCatching { cameraCapturer?.dispose() }
        cameraCapturer = null

        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null

        runCatching { peerConnectionFactory?.dispose() }
        peerConnectionFactory = null

        runCatching { eglBase?.release() }
        eglBase = null

        restoreAudioState()
    }

    private fun ensureFactoryInitialized() {
        if (!factoryInitialized) {
            synchronized(Companion) {
                if (!factoryInitialized) {
                    val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                    PeerConnectionFactory.initialize(initOptions)
                    factoryInitialized = true
                }
            }
        }
    }
}

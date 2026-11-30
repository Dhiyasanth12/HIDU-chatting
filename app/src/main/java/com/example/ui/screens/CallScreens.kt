package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.call.ActiveCallUiState
import com.example.call.CallScreenPhase
import com.example.data.model.CallSession
import com.example.data.model.PresenceHelper
import com.example.ui.components.ProfileAvatar
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.EmeraldCloseFriend
import com.example.ui.theme.HotMagenta
import com.example.ui.theme.MidnightBlack
import com.example.ui.theme.SolarGold
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun WebRtcCallOverlay(
    callState: ActiveCallUiState,
    onAcceptCall: () -> Unit,
    onRejectCall: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit
) {
    if (callState.phase == CallScreenPhase.IDLE) return

    val context = LocalContext.current
    val session = callState.session ?: return
    val isVideo = session.callType == "video"
    val peerName = if (callState.isOutgoing) session.calleeName else session.callerName
    val peerAvatar = if (callState.isOutgoing) session.calleeAvatar else session.callerAvatar

    val acceptPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true
        val camOk = !isVideo || results[Manifest.permission.CAMERA] == true
        if (micOk && camOk) {
            onAcceptCall()
        } else {
            onRejectCall()
        }
    }

    if (callState.phase == CallScreenPhase.INCOMING_RINGING) {
        IncomingCallFullScreen(
            callerName = peerName,
            callerAvatar = peerAvatar,
            isVideo = isVideo,
            onAccept = {
                val needed = buildList {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        add(Manifest.permission.RECORD_AUDIO)
                    }
                    if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                        add(Manifest.permission.CAMERA)
                    }
                }
                if (needed.isEmpty()) {
                    onAcceptCall()
                } else {
                    acceptPermissionLauncher.launch(needed.toTypedArray())
                }
            },
            onReject = onRejectCall
        )
        return
    }

    ActiveCallFullScreen(
        callState = callState,
        peerName = peerName,
        peerAvatar = peerAvatar,
        isVideo = isVideo,
        onEndCall = onEndCall,
        onToggleMute = onToggleMute,
        onToggleSpeaker = onToggleSpeaker,
        onToggleCamera = onToggleCamera,
        onSwitchCamera = onSwitchCamera
    )
}

@Composable
private fun IncomingCallFullScreen(
    callerName: String,
    callerAvatar: String,
    isVideo: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "incoming_pulse")
    val scale by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1D1038), MidnightBlack)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(28.dp)
            .testTag("incoming_call_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 48.dp)
            ) {
                Surface(
                    color = ElectricPurple.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = if (isVideo) "Incoming HIDU Video Call" else "Incoming HIDU Voice Call",
                        style = MaterialTheme.typography.labelLarge,
                        color = CyberCyan,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.height(28.dp))
                Box(modifier = Modifier.scale(scale)) {
                    ProfileAvatar(
                        avatarImage = callerAvatar,
                        avatarEmoji = if (isVideo) "📹" else "📞",
                        cardTheme = "electric_purple",
                        size = 120.dp,
                        hasStoryRing = true
                    )
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    text = callerName,
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "WebRTC encrypted real-time call",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 36.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onReject,
                        modifier = Modifier
                            .size(70.dp)
                            .clip(CircleShape)
                            .background(HotMagenta)
                            .testTag("reject_call_button")
                    ) {
                        Icon(
                            Icons.Default.CallEnd,
                            contentDescription = "Decline call",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Decline", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onAccept,
                        modifier = Modifier
                            .size(70.dp)
                            .clip(CircleShape)
                            .background(EmeraldCloseFriend)
                            .testTag("accept_call_button")
                    ) {
                        Icon(
                            if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                            contentDescription = "Accept call",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Accept", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ActiveCallFullScreen(
    callState: ActiveCallUiState,
    peerName: String,
    peerAvatar: String,
    isVideo: Boolean,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit
) {
    val formattedTimer = remember(callState.elapsedSeconds) {
        String.format("%02d:%02d", callState.elapsedSeconds / 60, callState.elapsedSeconds % 60)
    }
    val statusText = when (callState.phase) {
        CallScreenPhase.CONNECTED -> formattedTimer
        CallScreenPhase.RECONNECTING -> "Reconnecting..."
        CallScreenPhase.CONNECTING -> "Connecting..."
        CallScreenPhase.OUTGOING_RINGING -> callState.statusMessage.ifBlank { "Ringing..." }
        CallScreenPhase.ENDED -> callState.statusMessage.ifBlank { "Call ended" }
        else -> callState.statusMessage
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF20103D), MidnightBlack)))
            .testTag("active_call_screen")
    ) {
        // Full-screen remote video when connected on a video call
        if (isVideo && callState.remoteVideoTrack != null && callState.eglBaseContext != null) {
            WebRtcVideoRenderer(
                videoTrack = callState.remoteVideoTrack,
                eglBaseContext = callState.eglBaseContext,
                mirror = false,
                isOverlay = false,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle readability gradient scrim at top and bottom
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent,
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.7f)
                            )
                        )
                    )
            )
        } else {
            // Voice call or waiting for remote video stream
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 60.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ProfileAvatar(
                    avatarImage = peerAvatar,
                    avatarEmoji = if (isVideo) "📹" else "🎧",
                    cardTheme = "electric_purple",
                    size = 116.dp,
                    hasStoryRing = true,
                    isOnline = callState.phase == CallScreenPhase.CONNECTED
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.titleMedium,
                    color = when (callState.phase) {
                        CallScreenPhase.CONNECTED -> EmeraldCloseFriend
                        CallScreenPhase.RECONNECTING -> SolarGold
                        CallScreenPhase.ENDED -> HotMagenta
                        else -> CyberCyan
                    }
                )
            }
        }

        // Top HUD Pill (shown over video or voice)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.45f),
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(
                                when (callState.phase) {
                                    CallScreenPhase.CONNECTED -> EmeraldCloseFriend
                                    CallScreenPhase.RECONNECTING -> SolarGold
                                    else -> CyberCyan
                                }
                            )
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "$peerName • $statusText",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }

            if (isVideo && callState.isCameraOn) {
                IconButton(
                    onClick = onSwitchCamera,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .testTag("switch_camera_button")
                ) {
                    Icon(
                        Icons.Default.Cameraswitch,
                        contentDescription = "Switch front/back camera",
                        tint = Color.White
                    )
                }
            }
        }

        // Picture-in-Picture Local Video Preview
        if (isVideo && callState.isCameraOn && callState.localVideoTrack != null && callState.eglBaseContext != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 68.dp, end = 16.dp)
                    .size(width = 112.dp, height = 164.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(2.dp, CyberCyan.copy(alpha = 0.8f), RoundedCornerShape(18.dp))
                    .background(Color.Black)
            ) {
                WebRtcVideoRenderer(
                    videoTrack = callState.localVideoTrack,
                    eglBaseContext = callState.eglBaseContext,
                    mirror = callState.isFrontCamera,
                    isOverlay = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Bottom Call Controls Bar
        Surface(
            color = Color.Black.copy(alpha = 0.55f),
            shape = RoundedCornerShape(32.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 28.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(if (callState.isMuted) HotMagenta.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f))
                        .testTag("call_mute_button")
                ) {
                    Icon(
                        if (callState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (callState.isMuted) "Unmute microphone" else "Mute microphone",
                        tint = if (callState.isMuted) HotMagenta else Color.White
                    )
                }

                if (isVideo) {
                    IconButton(
                        onClick = onToggleCamera,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(if (!callState.isCameraOn) HotMagenta.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f))
                            .testTag("call_camera_button")
                    ) {
                        Icon(
                            if (callState.isCameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = if (callState.isCameraOn) "Turn camera off" else "Turn camera on",
                            tint = if (callState.isCameraOn) Color.White else HotMagenta
                        )
                    }
                }

                IconButton(
                    onClick = onToggleSpeaker,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(if (callState.isSpeakerOn) CyberCyan.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f))
                        .testTag("call_speaker_button")
                ) {
                    Icon(
                        if (callState.isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                        contentDescription = if (callState.isSpeakerOn) "Speaker on" else "Speaker off",
                        tint = if (callState.isSpeakerOn) CyberCyan else Color.White
                    )
                }

                IconButton(
                    onClick = onEndCall,
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(HotMagenta)
                        .testTag("call_end_button")
                ) {
                    Icon(
                        Icons.Default.CallEnd,
                        contentDescription = "End call",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WebRtcVideoRenderer(
    videoTrack: VideoTrack,
    eglBaseContext: EglBase.Context,
    mirror: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember(eglBaseContext, isOverlay) {
        SurfaceViewRenderer(context).apply {
            init(eglBaseContext, null)
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            setEnableHardwareScaler(true)
            setZOrderMediaOverlay(isOverlay)
            setMirror(mirror)
        }
    }

    DisposableEffect(videoTrack, renderer) {
        videoTrack.addSink(renderer)
        onDispose {
            runCatching { videoTrack.removeSink(renderer) }
            runCatching { renderer.release() }
        }
    }

    AndroidView(
        factory = { renderer },
        update = { view -> view.setMirror(mirror) },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallHistoryBottomSheet(
    currentUserId: String,
    callHistory: List<CallSession>,
    onCallBack: (CallSession, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.History, contentDescription = null, tint = CyberCyan)
                Spacer(Modifier.width(8.dp))
                Text("Call History", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            if (callHistory.isEmpty()) {
                Text(
                    "No voice or video calls yet. Tap the phone or camera icon in any chat to place a real-time WebRTC call.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(callHistory, key = { it.id }) { call ->
                        val isOutgoing = call.callerUid == currentUserId
                        val peerName = if (isOutgoing) call.calleeName else call.callerName
                        val peerAvatar = if (isOutgoing) call.calleeAvatar else call.callerAvatar
                        val isMissedOrRejected = call.status in listOf("missed", "rejected", "busy")
                        val timeStr = PresenceHelper.formatMessageTime(call.createdAt)
                        val durationText = if (call.durationSeconds > 0L) {
                            String.format("%02d:%02d", call.durationSeconds / 60, call.durationSeconds % 60)
                        } else {
                            call.status.replaceFirstChar { it.uppercase() }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProfileAvatar(
                                    avatarImage = peerAvatar,
                                    avatarEmoji = if (call.callType == "video") "📹" else "📞",
                                    cardTheme = "electric_purple",
                                    size = 44.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = when {
                                                isMissedOrRejected && !isOutgoing -> Icons.AutoMirrored.Filled.CallMissed
                                                isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                                                else -> Icons.AutoMirrored.Filled.CallReceived
                                            },
                                            contentDescription = call.status,
                                            tint = if (isMissedOrRejected) HotMagenta else EmeraldCloseFriend,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "${if (call.callType == "video") "Video" else "Voice"} • $durationText${if (timeStr.isNotBlank()) " • $timeStr" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isMissedOrRejected) HotMagenta else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onCallBack(call, false) }) {
                                    Icon(Icons.Default.Call, contentDescription = "Voice call back", tint = CyberCyan)
                                }
                                IconButton(onClick = { onCallBack(call, true) }) {
                                    Icon(Icons.Default.Videocam, contentDescription = "Video call back", tint = ElectricPurple)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

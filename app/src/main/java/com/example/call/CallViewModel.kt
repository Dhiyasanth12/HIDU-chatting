package com.example.call

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CallSession
import com.example.data.model.VibeProfile
import com.example.data.repository.VibeRepository
import com.example.notifications.HiduNotificationManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.EglBase
import org.webrtc.VideoTrack

enum class CallScreenPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ENDED
}

data class ActiveCallUiState(
    val phase: CallScreenPhase = CallScreenPhase.IDLE,
    val session: CallSession? = null,
    val isOutgoing: Boolean = false,
    val elapsedSeconds: Int = 0,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraOn: Boolean = false,
    val isFrontCamera: Boolean = true,
    val statusMessage: String = "",
    val localVideoTrack: VideoTrack? = null,
    val remoteVideoTrack: VideoTrack? = null,
    val eglBaseContext: EglBase.Context? = null
)

class CallViewModel(
    application: Application,
    private val repository: VibeRepository,
    val currentUserId: String
) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "HiduCallVM"
        private const val RING_TIMEOUT_MS = 45_000L
    }

    private val rtcManager = WebRtcCallManager(application)

    private val _uiState = MutableStateFlow(ActiveCallUiState())
    val uiState: StateFlow<ActiveCallUiState> = _uiState.asStateFlow()

    val callHistory: StateFlow<List<CallSession>> = repository.observeCallHistory(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private var activeCallWatcherJob: Job? = null
    private var remoteIceWatcherJob: Job? = null
    private var timerJob: Job? = null
    private var ringTimeoutJob: Job? = null
    private var answerAppliedForCallId: String? = null
    private val addedCandidateIds = mutableSetOf<String>()

    init {
        observeIncomingCalls()
        observeRtcState()
    }

    private fun observeRtcState() {
        viewModelScope.launch {
            rtcManager.connectionState.collect { rtcState ->
                val currentPhase = _uiState.value.phase
                if (currentPhase == CallScreenPhase.IDLE || currentPhase == CallScreenPhase.ENDED) return@collect
                when (rtcState) {
                    WebRtcConnectionState.CONNECTED -> {
                        rtcManager.stopRinging()
                        ringTimeoutJob?.cancel()
                        startDurationTimer()
                        _uiState.update {
                            it.copy(
                                phase = CallScreenPhase.CONNECTED,
                                statusMessage = "Connected"
                            )
                        }
                    }
                    WebRtcConnectionState.RECONNECTING -> {
                        _uiState.update {
                            it.copy(
                                phase = CallScreenPhase.RECONNECTING,
                                statusMessage = "Reconnecting..."
                            )
                        }
                    }
                    WebRtcConnectionState.FAILED -> {
                        _uiState.update { it.copy(statusMessage = "Connection lost") }
                        endActiveCall()
                    }
                    else -> Unit
                }
            }
        }
        viewModelScope.launch {
            rtcManager.localVideoTrackFlow.collect { track ->
                _uiState.update { it.copy(localVideoTrack = track) }
            }
        }
        viewModelScope.launch {
            rtcManager.remoteVideoTrackFlow.collect { track ->
                _uiState.update { it.copy(remoteVideoTrack = track) }
            }
        }
        viewModelScope.launch {
            rtcManager.isFrontCamera.collect { front ->
                _uiState.update { it.copy(isFrontCamera = front) }
            }
        }
    }

    private fun observeIncomingCalls() {
        viewModelScope.launch {
            repository.observeIncomingCalls(currentUserId)
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.w(TAG, "Incoming call listener error: ${e.message}")
                }
                .collect { ringingCalls ->
                    val latest = ringingCalls.firstOrNull()
                    val current = _uiState.value

                    if (latest == null) {
                        // Incoming call cancelled or timed out before accept
                        if (current.phase == CallScreenPhase.INCOMING_RINGING) {
                            val missedSession = current.session
                            rtcManager.stopRinging()
                            if (missedSession != null) {
                                HiduNotificationManager.cancelCallNotification(getApplication(), missedSession.id)
                            }
                            cleanupLocalCallState()
                        }
                        return@collect
                    }

                    // Ignore stale calls older than 90 seconds
                    val createdMs = latest.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                    if (System.currentTimeMillis() - createdMs > 90_000L) {
                        return@collect
                    }

                    if (current.phase == CallScreenPhase.IDLE) {
                        _uiState.value = ActiveCallUiState(
                            phase = CallScreenPhase.INCOMING_RINGING,
                            session = latest,
                            isOutgoing = false,
                            isSpeakerOn = latest.callType == "video",
                            isCameraOn = latest.callType == "video",
                            statusMessage = if (latest.callType == "video") "Incoming video call..." else "Incoming voice call..."
                        )
                        rtcManager.startIncomingRingtone()
                        HiduNotificationManager.showIncomingCallNotification(
                            context = getApplication(),
                            callId = latest.id,
                            callerName = latest.callerName,
                            isVideo = latest.callType == "video"
                        )
                        watchActiveCallDocument(latest.id)
                    } else if (current.session?.id != latest.id) {
                        // User is already on another call -> mark incoming call busy
                        repository.updateCallStatus(latest.id, "busy")
                    }
                }
        }
    }

    fun startOutgoingCall(
        callerProfile: VibeProfile,
        calleeProfile: VibeProfile,
        conversationId: String,
        isVideo: Boolean
    ) {
        if (_uiState.value.phase != CallScreenPhase.IDLE) return
        if (calleeProfile.ownerUid == currentUserId) {
            _uiState.update { it.copy(statusMessage = "Cannot call your own Google account") }
            return
        }

        viewModelScope.launch {
            answerAppliedForCallId = null
            addedCandidateIds.clear()

            val participantUids = listOf(currentUserId, calleeProfile.ownerUid).distinct()
            val pendingCandidates = mutableListOf<org.webrtc.IceCandidate>()
            var createdCallId: String? = null

            val initialized = rtcManager.initializeSession(
                isVideo = isVideo,
                onLocalIceCandidate = { candidate ->
                    val cid = createdCallId
                    if (cid != null) {
                        viewModelScope.launch {
                            repository.addIceCandidate(
                                callId = cid,
                                collectionName = "offerCandidates",
                                participantUids = participantUids,
                                sdpMid = candidate.sdpMid ?: "0",
                                sdpMLineIndex = candidate.sdpMLineIndex,
                                candidate = candidate.sdp
                            )
                        }
                    } else {
                        synchronized(pendingCandidates) { pendingCandidates.add(candidate) }
                    }
                },
                onError = { err ->
                    Log.e(TAG, "Outgoing WebRTC init error: $err")
                    finishWithStatusMessage(err)
                }
            )
            if (!initialized) return@launch

            _uiState.value = ActiveCallUiState(
                phase = CallScreenPhase.OUTGOING_RINGING,
                session = CallSession(
                    callerUid = currentUserId,
                    calleeUid = calleeProfile.ownerUid,
                    participantUids = participantUids,
                    callerProfileId = callerProfile.id,
                    calleeProfileId = calleeProfile.id,
                    callerName = callerProfile.displayName,
                    callerAvatar = callerProfile.avatarImage,
                    calleeName = calleeProfile.displayName,
                    calleeAvatar = calleeProfile.avatarImage,
                    conversationId = conversationId,
                    callType = if (isVideo) "video" else "voice",
                    status = "ringing"
                ),
                isOutgoing = true,
                isMuted = false,
                isSpeakerOn = isVideo,
                isCameraOn = isVideo,
                isFrontCamera = rtcManager.isFrontCamera.value,
                statusMessage = "Calling ${calleeProfile.displayName}...",
                localVideoTrack = rtcManager.localVideoTrackFlow.value,
                eglBaseContext = rtcManager.eglBaseContext
            )

            rtcManager.createOffer(
                isVideo = isVideo,
                onOfferCreated = { offerSdp ->
                    viewModelScope.launch {
                        val createRes = repository.createCallSession(
                            callerProfile = callerProfile,
                            calleeProfile = calleeProfile,
                            conversationId = conversationId,
                            callType = if (isVideo) "video" else "voice",
                            offerSdp = offerSdp
                        )
                        createRes.onSuccess { session ->
                            createdCallId = session.id
                            _uiState.update {
                                it.copy(
                                    session = session,
                                    statusMessage = "Ringing..."
                                )
                            }
                            rtcManager.startOutgoingRingback()

                            val buffered = synchronized(pendingCandidates) {
                                val list = pendingCandidates.toList()
                                pendingCandidates.clear()
                                list
                            }
                            buffered.forEach { cand ->
                                repository.addIceCandidate(
                                    callId = session.id,
                                    collectionName = "offerCandidates",
                                    participantUids = participantUids,
                                    sdpMid = cand.sdpMid ?: "0",
                                    sdpMLineIndex = cand.sdpMLineIndex,
                                    candidate = cand.sdp
                                )
                            }

                            watchActiveCallDocument(session.id)
                            watchRemoteIceCandidates(session.id, "answerCandidates")
                            startOutgoingRingTimeout(session)
                        }.onFailure { err ->
                            finishWithStatusMessage(err.message ?: "Failed to start call")
                        }
                    }
                },
                onError = { err ->
                    finishWithStatusMessage(err)
                }
            )
        }
    }

    fun acceptIncomingCall() {
        val current = _uiState.value
        val session = current.session ?: return
        if (current.phase != CallScreenPhase.INCOMING_RINGING) return

        viewModelScope.launch {
            rtcManager.stopRinging()
            HiduNotificationManager.cancelCallNotification(getApplication(), session.id)
            addedCandidateIds.clear()

            val isVideo = session.callType == "video"
            val initialized = rtcManager.initializeSession(
                isVideo = isVideo,
                onLocalIceCandidate = { candidate ->
                    viewModelScope.launch {
                        repository.addIceCandidate(
                            callId = session.id,
                            collectionName = "answerCandidates",
                            participantUids = session.participantUids,
                            sdpMid = candidate.sdpMid ?: "0",
                            sdpMLineIndex = candidate.sdpMLineIndex,
                            candidate = candidate.sdp
                        )
                    }
                },
                onError = { err ->
                    finishWithStatusMessage(err)
                }
            )
            if (!initialized) return@launch

            _uiState.update {
                it.copy(
                    phase = CallScreenPhase.CONNECTING,
                    isMuted = false,
                    isSpeakerOn = isVideo,
                    isCameraOn = isVideo,
                    isFrontCamera = rtcManager.isFrontCamera.value,
                    statusMessage = "Connecting...",
                    localVideoTrack = rtcManager.localVideoTrackFlow.value,
                    eglBaseContext = rtcManager.eglBaseContext
                )
            }

            watchRemoteIceCandidates(session.id, "offerCandidates")

            rtcManager.setRemoteOfferAndCreateAnswer(
                offerSdp = session.offerSdp,
                isVideo = isVideo,
                onAnswerCreated = { answerSdp ->
                    viewModelScope.launch {
                        repository.acceptCallWithAnswer(session.id, answerSdp)
                            .onFailure { err ->
                                finishWithStatusMessage(err.message ?: "Failed to accept call")
                            }
                    }
                },
                onError = { err ->
                    finishWithStatusMessage(err)
                }
            )
        }
    }

    fun rejectIncomingCall() {
        val session = _uiState.value.session ?: return
        viewModelScope.launch {
            rtcManager.stopRinging()
            HiduNotificationManager.cancelCallNotification(getApplication(), session.id)
            repository.updateCallStatus(session.id, "rejected", 0L)
            cleanupLocalCallState()
        }
    }

    fun endActiveCall() {
        val current = _uiState.value
        val session = current.session
        val duration = current.elapsedSeconds.toLong()
        val wasRingingOutgoing = current.phase == CallScreenPhase.OUTGOING_RINGING

        viewModelScope.launch {
            if (session != null && session.id.isNotBlank()) {
                val terminalStatus = if (wasRingingOutgoing) "missed" else "ended"
                repository.updateCallStatus(session.id, terminalStatus, duration)
                if (wasRingingOutgoing) {
                    repository.createMissedCallNotification(session)
                }
            }
            cleanupLocalCallState()
        }
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        rtcManager.setMicrophoneMuted(next)
        _uiState.update { it.copy(isMuted = next) }
    }

    fun toggleSpeaker() {
        val next = !_uiState.value.isSpeakerOn
        rtcManager.setSpeakerphoneEnabled(next)
        _uiState.update { it.copy(isSpeakerOn = next) }
    }

    fun toggleCamera() {
        val next = !_uiState.value.isCameraOn
        rtcManager.setCameraEnabled(next)
        _uiState.update { it.copy(isCameraOn = next) }
    }

    fun switchCamera() {
        rtcManager.switchCamera()
    }

    private fun watchActiveCallDocument(callId: String) {
        activeCallWatcherJob?.cancel()
        activeCallWatcherJob = viewModelScope.launch {
            repository.observeCallSession(currentUserId, callId)
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.w(TAG, "Watch call error: ${e.message}")
                }
                .collect { updated ->
                    if (updated == null) return@collect
                    _uiState.update { it.copy(session = updated) }

                    when (updated.status) {
                        "accepted" -> {
                            if (_uiState.value.isOutgoing &&
                                updated.answerSdp.isNotBlank() &&
                                answerAppliedForCallId != updated.id
                            ) {
                                answerAppliedForCallId = updated.id
                                rtcManager.stopRinging()
                                ringTimeoutJob?.cancel()
                                _uiState.update {
                                    it.copy(
                                        phase = CallScreenPhase.CONNECTING,
                                        statusMessage = "Connecting..."
                                    )
                                }
                                rtcManager.setRemoteAnswer(updated.answerSdp) { err ->
                                    finishWithStatusMessage(err)
                                }
                            }
                        }
                        "rejected" -> {
                            finishWithStatusMessage("Call declined")
                        }
                        "busy" -> {
                            finishWithStatusMessage("User is busy on another call")
                        }
                        "missed" -> {
                            if (!_uiState.value.isOutgoing) {
                                HiduNotificationManager.showMissedCallNotification(
                                    context = getApplication(),
                                    callId = updated.id,
                                    callerName = updated.callerName,
                                    isVideo = updated.callType == "video",
                                    conversationId = updated.conversationId
                                )
                            }
                            finishWithStatusMessage("Missed call")
                        }
                        "ended" -> {
                            finishWithStatusMessage("Call ended")
                        }
                    }
                }
        }
    }

    private fun watchRemoteIceCandidates(callId: String, collectionName: String) {
        remoteIceWatcherJob?.cancel()
        remoteIceWatcherJob = viewModelScope.launch {
            repository.observeIceCandidates(currentUserId, callId, collectionName)
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.w(TAG, "Watch ICE candidates error: ${e.message}")
                }
                .collect { candidates ->
                    candidates.forEach { cand ->
                        if (cand.id.isNotBlank() && addedCandidateIds.add(cand.id)) {
                            rtcManager.addRemoteIceCandidate(cand.sdpMid, cand.sdpMLineIndex, cand.candidate)
                        }
                    }
                }
        }
    }

    private fun startDurationTimer() {
        if (timerJob?.isActive == true) return
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _uiState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
    }

    private fun startOutgoingRingTimeout(session: CallSession) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = viewModelScope.launch {
            delay(RING_TIMEOUT_MS)
            if (_uiState.value.phase == CallScreenPhase.OUTGOING_RINGING &&
                _uiState.value.session?.id == session.id
            ) {
                repository.updateCallStatus(session.id, "missed", 0L)
                repository.createMissedCallNotification(session)
                finishWithStatusMessage("No answer")
            }
        }
    }

    private fun finishWithStatusMessage(message: String) {
        viewModelScope.launch {
            val activeSession = _uiState.value.session
            if (activeSession != null) {
                HiduNotificationManager.cancelCallNotification(getApplication(), activeSession.id)
            }
            activeCallWatcherJob?.cancel()
            remoteIceWatcherJob?.cancel()
            timerJob?.cancel()
            ringTimeoutJob?.cancel()
            rtcManager.release()
            _uiState.update {
                it.copy(
                    phase = CallScreenPhase.ENDED,
                    statusMessage = message,
                    localVideoTrack = null,
                    remoteVideoTrack = null
                )
            }
            delay(1600L)
            if (_uiState.value.phase == CallScreenPhase.ENDED) {
                _uiState.value = ActiveCallUiState()
            }
        }
    }

    private fun cleanupLocalCallState() {
        activeCallWatcherJob?.cancel()
        remoteIceWatcherJob?.cancel()
        timerJob?.cancel()
        ringTimeoutJob?.cancel()
        rtcManager.release()
        _uiState.value = ActiveCallUiState()
    }

    override fun onCleared() {
        super.onCleared()
        cleanupLocalCallState()
    }
}

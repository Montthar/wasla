package com.example.calls

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.firebase.UserProfile
import com.example.firebase.WaslaCall
import com.example.firebase.WaslaFirestoreRepository
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer

data class ActiveCallUiState(
  val callId: String,
  val peerUid: String,
  val peerName: String,
  val callType: String,
  val isCaller: Boolean,
  val status: String,
  val isMicMuted: Boolean = false,
  val isSpeakerOn: Boolean = false,
  val isCameraEnabled: Boolean = true,
  val durationSeconds: Long = 0L,
  val connectionLabel: String = "",
)

class WaslaCallViewModel(
  application: Application,
  private val repository: WaslaFirestoreRepository,
  private val currentUserId: String,
) : AndroidViewModel(application) {

  private companion object {
    const val TAG = "WaslaCallVM"
    const val INCOMING_CALL_FRESHNESS_MS = 120_000L
  }

  private val _activeCall = MutableStateFlow<ActiveCallUiState?>(null)
  val activeCall: StateFlow<ActiveCallUiState?> = _activeCall.asStateFlow()

  private val _callNotice = MutableStateFlow<String?>(null)
  val callNotice: StateFlow<String?> = _callNotice.asStateFlow()

  private val dismissedIncomingCallIds = mutableSetOf<String>()
  private val processedCandidateIds = mutableSetOf<String>()
  private var activeParticipants: List<String> = emptyList()
  private var webrtcClient: WebRtcCallClient? = null
  private var callObserverJob: Job? = null
  private var candidatesObserverJob: Job? = null
  private var durationTimerJob: Job? = null
  private var ringTimeoutJob: Job? = null

  val incomingCall: StateFlow<WaslaCall?> =
    repository
      .observeUserCalls(currentUserId)
      .map { calls ->
        val now = System.currentTimeMillis()
        val activeId = _activeCall.value?.callId
        calls.firstOrNull { call ->
          call.calleeUid == currentUserId &&
            call.status == "RINGING" &&
            call.id != activeId &&
            call.id !in dismissedIncomingCallIds &&
            (call.createdAt?.toDate()?.time?.let { now - it <= INCOMING_CALL_FRESHNESS_MS } ?: true)
        }
      }
      .catch { error ->
        Log.w(TAG, "Error observing incoming calls", error)
        emit(null)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null,
      )

  fun startOutgoingCall(
    callerProfile: UserProfile?,
    calleeUid: String,
    calleeName: String,
    callType: String,
  ) {
    if (_activeCall.value != null) {
      _callNotice.value = "أنت بالفعل في مكالمة جارية"
      return
    }
    if (callerProfile == null) {
      _callNotice.value = "يرجى الانتظار حتى يكتمل تحميل ملفك الشخصي"
      return
    }
    if (calleeUid.isBlank() || calleeUid == currentUserId) {
      _callNotice.value = "لا يمكن بدء مكالمة مع هذا الحساب"
      return
    }

    val normalizedType = if (callType == "VIDEO") "VIDEO" else "AUDIO"
    val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    val participants = listOf(currentUserId, calleeUid).sorted()
    activeParticipants = participants
    processedCandidateIds.clear()

    _activeCall.value =
      ActiveCallUiState(
        callId = callId,
        peerUid = calleeUid,
        peerName = calleeName.ifBlank { "مستخدم وصلة" },
        callType = normalizedType,
        isCaller = true,
        status = "RINGING",
        isSpeakerOn = normalizedType == "VIDEO",
        isCameraEnabled = normalizedType == "VIDEO",
        connectionLabel = "جاري تجهيز الاتصال…",
      )

    val client = createClient(callId = callId, participants = participants, isVideo = normalizedType == "VIDEO")
    webrtcClient = client

    client.createOffer(
      onSuccess = { offerSdp ->
        viewModelScope.launch {
          repository
            .createCall(
              callId = callId,
              callerProfile = callerProfile,
              calleeUid = calleeUid,
              calleeName = calleeName,
              callType = normalizedType,
              offerSdp = offerSdp,
            )
            .onSuccess {
              _activeCall.value = _activeCall.value?.copy(connectionLabel = "يرن الآن…")
              observeActiveCallSession(callId)
              startRingTimeout(callId)
            }
            .onFailure { e ->
              _callNotice.value = e.localizedMessage ?: "تعذّر بدء المكالمة"
              cleanupCallSession()
            }
        }
      },
      onFailure = { err ->
        viewModelScope.launch {
          _callNotice.value = err
          cleanupCallSession()
        }
      },
    )
  }

  fun acceptIncomingCall(call: WaslaCall) {
    if (_activeCall.value != null) return
    val isVideo = call.callType == "VIDEO"
    activeParticipants = call.participantIds
    processedCandidateIds.clear()

    _activeCall.value =
      ActiveCallUiState(
        callId = call.id,
        peerUid = call.callerUid,
        peerName = call.callerName.ifBlank { "مستخدم وصلة" },
        callType = call.callType,
        isCaller = false,
        status = "ACTIVE",
        isSpeakerOn = isVideo,
        isCameraEnabled = isVideo,
        connectionLabel = "جاري الاتصال…",
      )

    val client = createClient(callId = call.id, participants = call.participantIds, isVideo = isVideo)
    webrtcClient = client

    client.handleRemoteOfferAndCreateAnswer(
      offerSdp = call.offerSdp,
      onSuccess = { answerSdp ->
        viewModelScope.launch {
          repository
            .answerCall(call.id, answerSdp)
            .onSuccess {
              observeActiveCallSession(call.id)
              startCallTimerIfNeeded()
            }
            .onFailure { e ->
              _callNotice.value = e.localizedMessage ?: "تعذّر الرد على المكالمة"
              cleanupCallSession()
            }
        }
      },
      onFailure = { err ->
        viewModelScope.launch {
          _callNotice.value = err
          cleanupCallSession()
        }
      },
    )
  }

  fun declineIncomingCall(call: WaslaCall) {
    dismissedIncomingCallIds.add(call.id)
    viewModelScope.launch {
      repository.updateCallStatus(call.id, "DECLINED")
    }
  }

  fun hangUp() {
    val active = _activeCall.value ?: return
    val targetStatus = if (active.isCaller && active.status == "RINGING") "MISSED" else "ENDED"
    viewModelScope.launch {
      repository.updateCallStatus(active.callId, targetStatus)
      cleanupCallSession()
    }
  }

  fun toggleMicMute() {
    val current = _activeCall.value ?: return
    val next = !current.isMicMuted
    webrtcClient?.setMicMuted(next)
    _activeCall.value = current.copy(isMicMuted = next)
  }

  fun toggleSpeakerphone() {
    val current = _activeCall.value ?: return
    val next = !current.isSpeakerOn
    webrtcClient?.setSpeakerphone(next)
    _activeCall.value = current.copy(isSpeakerOn = next)
  }

  fun toggleCamera() {
    val current = _activeCall.value ?: return
    if (current.callType != "VIDEO") return
    val next = !current.isCameraEnabled
    webrtcClient?.setVideoEnabled(next)
    _activeCall.value = current.copy(isCameraEnabled = next)
  }

  fun switchCamera() {
    if (_activeCall.value?.callType != "VIDEO") return
    webrtcClient?.switchCamera()
  }

  fun attachVideoRenderers(localView: SurfaceViewRenderer?, remoteView: SurfaceViewRenderer?) {
    webrtcClient?.attachRenderers(localView, remoteView)
  }

  fun detachVideoRenderers() {
    webrtcClient?.detachRenderers()
  }

  fun clearNotice() {
    _callNotice.value = null
  }

  private fun createClient(
    callId: String,
    participants: List<String>,
    isVideo: Boolean,
  ): WebRtcCallClient {
    return WebRtcCallClient(
      context = getApplication(),
      isVideoCall = isVideo,
      listener =
        object : CallClientListener {
          override fun onLocalIceCandidate(candidate: IceCandidate) {
            viewModelScope.launch {
              repository.addIceCandidate(
                callId = callId,
                participantIds = participants,
                sdpMid = candidate.sdpMid ?: "0",
                sdpMLineIndex = candidate.sdpMLineIndex,
                sdp = candidate.sdp,
              )
            }
          }

          override fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState) {
            viewModelScope.launch {
              val label =
                when (state) {
                  PeerConnection.PeerConnectionState.CONNECTING -> "جاري ربط الصوت والصورة…"
                  PeerConnection.PeerConnectionState.CONNECTED -> "متصل"
                  PeerConnection.PeerConnectionState.DISCONNECTED -> "انقطع الاتصال مؤقتاً…"
                  PeerConnection.PeerConnectionState.FAILED -> "تعذّر الاتصال المباشر"
                  PeerConnection.PeerConnectionState.CLOSED -> "انتهت المكالمة"
                  else -> _activeCall.value?.connectionLabel.orEmpty()
                }
              _activeCall.value = _activeCall.value?.copy(connectionLabel = label)
              if (state == PeerConnection.PeerConnectionState.CONNECTED) {
                startCallTimerIfNeeded()
              }
            }
          }
        },
    )
  }

  private fun observeActiveCallSession(callId: String) {
    callObserverJob?.cancel()
    candidatesObserverJob?.cancel()

    callObserverJob =
      viewModelScope.launch {
        repository
          .observeCall(callId, currentUserId)
          .catch { e -> Log.w(TAG, "Error observing call $callId", e) }
          .collect { call ->
            if (call == null) return@collect
            val current = _activeCall.value ?: return@collect
            if (current.isCaller && call.answerSdp.isNotBlank() && call.status == "ACTIVE") {
              ringTimeoutJob?.cancel()
              webrtcClient?.handleRemoteAnswer(call.answerSdp)
              startCallTimerIfNeeded()
              _activeCall.value =
                _activeCall.value?.copy(
                  status = "ACTIVE",
                  connectionLabel =
                    if (current.connectionLabel == "متصل") "متصل" else "جاري ربط الصوت والصورة…",
                )
            }
            if (call.status in listOf("ENDED", "DECLINED", "MISSED")) {
              _callNotice.value =
                when (call.status) {
                  "DECLINED" -> "تم رفض المكالمة"
                  "MISSED" -> "لم يتم الرد على المكالمة"
                  else -> "انتهت المكالمة"
                }
              cleanupCallSession()
            }
          }
      }

    candidatesObserverJob =
      viewModelScope.launch {
        repository
          .observeIceCandidates(callId, currentUserId)
          .catch { e -> Log.w(TAG, "Error observing ICE candidates", e) }
          .collect { records ->
            for (rec in records) {
              if (rec.senderUid != currentUserId && rec.id !in processedCandidateIds) {
                processedCandidateIds.add(rec.id)
                webrtcClient?.addRemoteIceCandidate(
                  IceCandidate(rec.sdpMid, rec.sdpMLineIndex, rec.sdp)
                )
              }
            }
          }
      }
  }

  private fun startRingTimeout(callId: String) {
    ringTimeoutJob?.cancel()
    ringTimeoutJob =
      viewModelScope.launch {
        delay(45_000L)
        if (_activeCall.value?.callId == callId && _activeCall.value?.status == "RINGING") {
          repository.updateCallStatus(callId, "MISSED")
          _callNotice.value = "لم يتم الرد على المكالمة"
          cleanupCallSession()
        }
      }
  }

  private fun startCallTimerIfNeeded() {
    if (durationTimerJob?.isActive == true) return
    durationTimerJob =
      viewModelScope.launch {
        while (true) {
          delay(1000L)
          val curr = _activeCall.value ?: break
          _activeCall.value = curr.copy(durationSeconds = curr.durationSeconds + 1L)
        }
      }
  }

  private fun cleanupCallSession() {
    callObserverJob?.cancel()
    candidatesObserverJob?.cancel()
    durationTimerJob?.cancel()
    ringTimeoutJob?.cancel()
    callObserverJob = null
    candidatesObserverJob = null
    durationTimerJob = null
    ringTimeoutJob = null
    webrtcClient?.release()
    webrtcClient = null
    _activeCall.value = null
  }

  override fun onCleared() {
    super.onCleared()
    cleanupCallSession()
  }
}

package com.example.calls

import android.content.Context
import android.media.AudioManager
import android.util.Log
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
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

interface CallClientListener {
  fun onLocalIceCandidate(candidate: IceCandidate)

  fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState)
}

class WebRtcCallClient(
  private val context: Context,
  private val isVideoCall: Boolean,
  private val listener: CallClientListener,
) {
  companion object {
    private const val TAG = "WebRtcCallClient"
    @Volatile private var factoryInitialized = false
  }

  private val appContext = context.applicationContext
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

  val eglBase: EglBase = EglBase.create()
  private val factory: PeerConnectionFactory
  private var peerConnection: PeerConnection? = null
  private var audioSource: AudioSource? = null
  private var localAudioTrack: AudioTrack? = null
  private var videoCapturer: CameraVideoCapturer? = null
  private var surfaceTextureHelper: SurfaceTextureHelper? = null
  private var videoSource: VideoSource? = null
  private var localVideoTrack: VideoTrack? = null
  private var remoteVideoTrack: VideoTrack? = null

  private var localRenderer: SurfaceViewRenderer? = null
  private var remoteRenderer: SurfaceViewRenderer? = null
  private var localRendererInitialized = false
  private var remoteRendererInitialized = false
  private var remoteDescriptionSet = false
  private val pendingRemoteIceCandidates = mutableListOf<IceCandidate>()
  private var isDisposed = false

  init {
    ensureFactoryInitialized()
    val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
    val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
    factory =
      PeerConnectionFactory.builder()
        .setVideoEncoderFactory(encoderFactory)
        .setVideoDecoderFactory(decoderFactory)
        .createPeerConnectionFactory()

    setupAudioRouting(speakerOn = isVideoCall)
    createLocalTracks()
    createPeerConnection()
  }

  private fun ensureFactoryInitialized() {
    if (!factoryInitialized) {
      synchronized(WebRtcCallClient::class.java) {
        if (!factoryInitialized) {
          PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext)
              .setEnableInternalTracer(false)
              .createInitializationOptions()
          )
          factoryInitialized = true
        }
      }
    }
  }

  private fun setupAudioRouting(speakerOn: Boolean) {
    try {
      audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
      @Suppress("DEPRECATION")
      audioManager.isSpeakerphoneOn = speakerOn
    } catch (e: Exception) {
      Log.w(TAG, "AudioManager routing failed", e)
    }
  }

  private fun createLocalTracks() {
    val audioConstraints = MediaConstraints().apply {
      mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
      mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
      mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
    }
    audioSource = factory.createAudioSource(audioConstraints)
    localAudioTrack = factory.createAudioTrack("ARDAMSa0", audioSource).apply { setEnabled(true) }

    if (isVideoCall) {
      val enumerator = Camera2Enumerator(appContext)
      val deviceNames = enumerator.deviceNames
      val chosenName =
        deviceNames.firstOrNull { enumerator.isFrontFacing(it) } ?: deviceNames.firstOrNull()
      if (chosenName != null) {
        val capturer = enumerator.createCapturer(chosenName, null)
        if (capturer != null) {
          videoCapturer = capturer
          surfaceTextureHelper =
            SurfaceTextureHelper.create("WaslaCaptureThread", eglBase.eglBaseContext)
          videoSource = factory.createVideoSource(capturer.isScreencast)
          capturer.initialize(surfaceTextureHelper, appContext, videoSource?.capturerObserver)
          try {
            capturer.startCapture(640, 480, 24)
          } catch (e: Exception) {
            Log.w(TAG, "Failed to start camera capture", e)
          }
          localVideoTrack =
            factory.createVideoTrack("ARDAMSv0", videoSource).apply { setEnabled(true) }
        }
      }
    }
  }

  private fun createPeerConnection() {
    val iceServers =
      listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
      )
    val rtcConfig =
      PeerConnection.RTCConfiguration(iceServers).apply {
        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
      }

    peerConnection =
      factory.createPeerConnection(
        rtcConfig,
        object : PeerConnection.Observer {
          override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit

          override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) = Unit

          override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit

          override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit

          override fun onIceCandidate(candidate: IceCandidate?) {
            if (candidate != null && !isDisposed) {
              listener.onLocalIceCandidate(candidate)
            }
          }

          override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

          override fun onAddStream(stream: MediaStream?) {
            val track = stream?.videoTracks?.firstOrNull() ?: return
            remoteVideoTrack = track
            remoteRenderer?.let { renderer ->
              track.addSink(renderer)
            }
          }

          override fun onRemoveStream(stream: MediaStream?) = Unit

          override fun onDataChannel(dataChannel: DataChannel?) = Unit

          override fun onRenegotiationNeeded() = Unit

          override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track() as? VideoTrack ?: return
            remoteVideoTrack = track
            remoteRenderer?.let { renderer ->
              track.addSink(renderer)
            }
          }

          override fun onTrack(transceiver: RtpTransceiver?) {
            val track = transceiver?.receiver?.track() as? VideoTrack ?: return
            remoteVideoTrack = track
            remoteRenderer?.let { renderer ->
              track.addSink(renderer)
            }
          }

          override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
            if (newState != null && !isDisposed) {
              listener.onConnectionStateChanged(newState)
            }
          }
        },
      )

    localAudioTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }
    localVideoTrack?.let { peerConnection?.addTrack(it, listOf("ARDAMS")) }
  }

  fun attachRenderers(localView: SurfaceViewRenderer?, remoteView: SurfaceViewRenderer?) {
    if (isDisposed) return
    if (localView != null && localView !== localRenderer) {
      localRenderer?.let { old -> localVideoTrack?.removeSink(old) }
      localRenderer = localView
      if (!localRendererInitialized) {
        try {
          localView.init(eglBase.eglBaseContext, null)
          localView.setMirror(true)
          localView.setZOrderMediaOverlay(true)
          localRendererInitialized = true
        } catch (e: Exception) {
          Log.w(TAG, "Local renderer init error", e)
        }
      }
      localVideoTrack?.addSink(localView)
    }

    if (remoteView != null && remoteView !== remoteRenderer) {
      remoteRenderer?.let { old -> remoteVideoTrack?.removeSink(old) }
      remoteRenderer = remoteView
      if (!remoteRendererInitialized) {
        try {
          remoteView.init(eglBase.eglBaseContext, null)
          remoteView.setMirror(false)
          remoteRendererInitialized = true
        } catch (e: Exception) {
          Log.w(TAG, "Remote renderer init error", e)
        }
      }
      remoteVideoTrack?.addSink(remoteView)
    }
  }

  fun detachRenderers() {
    localRenderer?.let { r ->
      localVideoTrack?.removeSink(r)
      if (localRendererInitialized) {
        runCatching { r.release() }
        localRendererInitialized = false
      }
    }
    remoteRenderer?.let { r ->
      remoteVideoTrack?.removeSink(r)
      if (remoteRendererInitialized) {
        runCatching { r.release() }
        remoteRendererInitialized = false
      }
    }
    localRenderer = null
    remoteRenderer = null
  }

  fun createOffer(onSuccess: (String) -> Unit, onFailure: (String) -> Unit) {
    val pc = peerConnection ?: return onFailure("تعذّر تهيئة اتصال المكالمة")
    val constraints =
      MediaConstraints().apply {
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
        mandatory.add(
          MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false")
        )
      }
    pc.createOffer(
      object : SimpleSdpObserver() {
        override fun onCreateSuccess(sdp: SessionDescription?) {
          if (sdp == null) {
            onFailure("فشل إنشاء جلسة الاتصال")
            return
          }
          pc.setLocalDescription(
            object : SimpleSdpObserver() {
              override fun onSetSuccess() {
                onSuccess(sdp.description)
              }

              override fun onSetFailure(err: String?) {
                onFailure(err ?: "فشل حفظ وصف الاتصال")
              }
            },
            sdp,
          )
        }

        override fun onCreateFailure(err: String?) {
          onFailure(err ?: "فشل إنشاء عرض المكالمة")
        }
      },
      constraints,
    )
  }

  fun handleRemoteOfferAndCreateAnswer(
    offerSdp: String,
    onSuccess: (String) -> Unit,
    onFailure: (String) -> Unit,
  ) {
    val pc = peerConnection ?: return onFailure("تعذّر تهيئة اتصال المكالمة")
    val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
    pc.setRemoteDescription(
      object : SimpleSdpObserver() {
        override fun onSetSuccess() {
          remoteDescriptionSet = true
          flushPendingCandidates()
          val constraints =
            MediaConstraints().apply {
              mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
              mandatory.add(
                MediaConstraints.KeyValuePair(
                  "OfferToReceiveVideo",
                  if (isVideoCall) "true" else "false",
                )
              )
            }
          pc.createAnswer(
            object : SimpleSdpObserver() {
              override fun onCreateSuccess(answerSdp: SessionDescription?) {
                if (answerSdp == null) {
                  onFailure("فشل الرد على المكالمة")
                  return
                }
                pc.setLocalDescription(
                  object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                      onSuccess(answerSdp.description)
                    }

                    override fun onSetFailure(err: String?) {
                      onFailure(err ?: "فشل حفظ الرد المحلي")
                    }
                  },
                  answerSdp,
                )
              }

              override fun onCreateFailure(err: String?) {
                onFailure(err ?: "فشل إنشاء رد المكالمة")
              }
            },
            constraints,
          )
        }

        override fun onSetFailure(err: String?) {
          onFailure(err ?: "فشل معالجة دعوة المكالمة")
        }
      },
      remoteDesc,
    )
  }

  fun handleRemoteAnswer(answerSdp: String, onFailure: (String) -> Unit = {}) {
    val pc = peerConnection ?: return
    if (remoteDescriptionSet) return
    val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
    pc.setRemoteDescription(
      object : SimpleSdpObserver() {
        override fun onSetSuccess() {
          remoteDescriptionSet = true
          flushPendingCandidates()
        }

        override fun onSetFailure(err: String?) {
          onFailure(err ?: "فشل تطبيق رد الطرف الآخر")
        }
      },
      remoteDesc,
    )
  }

  fun addRemoteIceCandidate(candidate: IceCandidate) {
    if (isDisposed) return
    if (!remoteDescriptionSet) {
      synchronized(pendingRemoteIceCandidates) {
        pendingRemoteIceCandidates.add(candidate)
      }
    } else {
      peerConnection?.addIceCandidate(candidate)
    }
  }

  private fun flushPendingCandidates() {
    val copy =
      synchronized(pendingRemoteIceCandidates) {
        val list = pendingRemoteIceCandidates.toList()
        pendingRemoteIceCandidates.clear()
        list
      }
    copy.forEach { peerConnection?.addIceCandidate(it) }
  }

  fun setMicMuted(muted: Boolean) {
    localAudioTrack?.setEnabled(!muted)
  }

  fun setVideoEnabled(enabled: Boolean) {
    localVideoTrack?.setEnabled(enabled)
  }

  fun setSpeakerphone(enabled: Boolean) {
    try {
      @Suppress("DEPRECATION")
      audioManager.isSpeakerphoneOn = enabled
    } catch (_: Exception) {}
  }

  fun switchCamera() {
    videoCapturer?.switchCamera(null)
  }

  fun release() {
    if (isDisposed) return
    isDisposed = true
    detachRenderers()
    runCatching { videoCapturer?.stopCapture() }
    runCatching { videoCapturer?.dispose() }
    runCatching { surfaceTextureHelper?.dispose() }
    runCatching { localVideoTrack?.dispose() }
    runCatching { videoSource?.dispose() }
    runCatching { localAudioTrack?.dispose() }
    runCatching { audioSource?.dispose() }
    runCatching { peerConnection?.close() }
    runCatching { peerConnection?.dispose() }
    runCatching { factory.dispose() }
    runCatching { eglBase.release() }
    try {
      @Suppress("DEPRECATION")
      audioManager.isSpeakerphoneOn = false
      audioManager.mode = AudioManager.MODE_NORMAL
    } catch (_: Exception) {}
  }

  private open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(sdp: SessionDescription?) = Unit

    override fun onSetSuccess() = Unit

    override fun onCreateFailure(error: String?) = Unit

    override fun onSetFailure(error: String?) = Unit
  }
}

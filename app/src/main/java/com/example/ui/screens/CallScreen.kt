package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.calls.ActiveCallUiState
import com.example.firebase.WaslaCall
import com.example.media.formatDurationMs
import com.example.ui.components.PeerAvatar
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalError
import kotlin.math.abs
import org.webrtc.SurfaceViewRenderer

@Composable
fun IncomingCallBanner(
  call: WaslaCall,
  onAccept: () -> Unit,
  onDecline: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isVideo = call.callType == "VIDEO"
  Card(
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
    modifier =
      modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .border(1.5.dp, SignalEmerald.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
        .testTag("incoming_call_banner"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        PeerAvatar(
          name = call.callerName,
          colorIndex = abs(call.callerUid.hashCode()) % 6,
          isConnected = true,
          size = 50.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = call.callerName.ifBlank { "مستخدم وصلة" },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
              contentDescription = null,
              tint = SignalEmerald,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text =
                if (isVideo) stringResource(R.string.call_incoming_video)
                else stringResource(R.string.call_incoming_voice),
              style = MaterialTheme.typography.bodySmall,
              color = SignalEmerald,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onDecline,
          colors = ButtonDefaults.buttonColors(containerColor = SignalError, contentColor = Color.White),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("incoming_call_decline_btn"),
        ) {
          Icon(Icons.Default.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.call_decline))
        }

        Button(
          onClick = onAccept,
          colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald, contentColor = Color.White),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("incoming_call_accept_btn"),
        ) {
          Icon(
            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.call_accept))
        }
      }
    }
  }
}

@Composable
fun ActiveCallOverlay(
  callState: ActiveCallUiState,
  onAttachRenderers: (local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) -> Unit,
  onDetachRenderers: () -> Unit,
  onToggleMic: () -> Unit,
  onToggleSpeaker: () -> Unit,
  onToggleCamera: () -> Unit,
  onSwitchCamera: () -> Unit,
  onHangUp: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onHangUp)

  val isVideo = callState.callType == "VIDEO"
  val context = LocalContext.current

  val pulse = rememberInfiniteTransition(label = "call_pulse")
  val ringScale by
    pulse.animateFloat(
      initialValue = 1f,
      targetValue = 1.18f,
      animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
      label = "ring_scale",
    )

  val remoteRenderer = remember(callState.callId) {
    if (isVideo) SurfaceViewRenderer(context) else null
  }
  val localRenderer = remember(callState.callId) {
    if (isVideo) SurfaceViewRenderer(context) else null
  }

  DisposableEffect(callState.callId, isVideo) {
    if (isVideo) {
      onAttachRenderers(localRenderer, remoteRenderer)
    }
    onDispose {
      if (isVideo) {
        onDetachRenderers()
      }
    }
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(Color(0xFF07111F), Color(0xFF0F213B), Color(0xFF091426))
          )
        )
        .testTag("active_call_screen")
  ) {
    if (isVideo && remoteRenderer != null && localRenderer != null) {
      AndroidView(
        factory = { remoteRenderer },
        modifier = Modifier.fillMaxSize(),
      )

      // Local PiP Camera View
      if (callState.isCameraEnabled) {
        Surface(
          shape = RoundedCornerShape(18.dp),
          shadowElevation = 8.dp,
          modifier =
            Modifier.align(Alignment.TopEnd)
              .statusBarsPadding()
              .padding(top = 72.dp, end = 16.dp)
              .size(width = 112.dp, height = 160.dp)
              .border(1.5.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
              .clip(RoundedCornerShape(18.dp)),
        ) {
          AndroidView(
            factory = { localRenderer },
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    } else {
      // Voice Call Centerpiece
      Column(
        modifier = Modifier.align(Alignment.Center).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Box(
            modifier =
              Modifier.size(136.dp)
                .scale(ringScale)
                .clip(CircleShape)
                .background(SignalEmerald.copy(alpha = 0.18f))
          )
          PeerAvatar(
            name = callState.peerName,
            colorIndex = abs(callState.peerUid.hashCode()) % 6,
            isConnected = callState.durationSeconds > 0L,
            size = 104.dp,
          )
        }
        Text(
          text = callState.peerName,
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = Color.White,
        )
        Text(
          text =
            if (callState.durationSeconds > 0L) {
              "${callState.connectionLabel} • ${formatDurationMs(callState.durationSeconds * 1000L)}"
            } else {
              callState.connectionLabel
            },
          style = MaterialTheme.typography.bodyLarge,
          color = Color.White.copy(alpha = 0.85f),
        )
      }
    }

    // Top Header Info for Video Calls (and Call Type Badge)
    Surface(
      shape = RoundedCornerShape(99.dp),
      color = Color.Black.copy(alpha = 0.45f),
      modifier =
        Modifier.align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 14.dp),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
          contentDescription = null,
          tint = SignalEmerald,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text =
            if (isVideo) {
              if (callState.durationSeconds > 0L) {
                "${callState.peerName} • ${formatDurationMs(callState.durationSeconds * 1000L)}"
              } else {
                "${callState.peerName} • ${callState.connectionLabel}"
              }
            } else {
              stringResource(R.string.call_voice_action)
            },
          style = MaterialTheme.typography.labelLarge,
          color = Color.White,
        )
      }
    }

    // Bottom Call Control Dock
    Surface(
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
      color = Color.Black.copy(alpha = 0.62f),
      modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CallControlButton(
          icon = if (callState.isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
          contentDescription = stringResource(R.string.call_mute_cd),
          active = callState.isMicMuted,
          onClick = onToggleMic,
          testTag = "call_mute_btn",
        )

        CallControlButton(
          icon = if (callState.isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
          contentDescription = stringResource(R.string.call_speaker_cd),
          active = callState.isSpeakerOn,
          onClick = onToggleSpeaker,
          testTag = "call_speaker_btn",
        )

        if (isVideo) {
          CallControlButton(
            icon = if (callState.isCameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
            contentDescription = stringResource(R.string.call_camera_cd),
            active = !callState.isCameraEnabled,
            onClick = onToggleCamera,
            testTag = "call_camera_toggle_btn",
          )

          CallControlButton(
            icon = Icons.Default.Cameraswitch,
            contentDescription = stringResource(R.string.call_switch_camera_cd),
            active = false,
            onClick = onSwitchCamera,
            testTag = "call_switch_camera_btn",
          )
        }

        FilledIconButton(
          onClick = onHangUp,
          modifier = Modifier.size(60.dp).testTag("call_hangup_btn"),
          colors =
            IconButtonDefaults.filledIconButtonColors(
              containerColor = SignalError,
              contentColor = Color.White,
            ),
        ) {
          Icon(
            imageVector = Icons.Default.CallEnd,
            contentDescription = stringResource(R.string.call_hangup_cd),
            modifier = Modifier.size(28.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun CallControlButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  active: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  FilledIconButton(
    onClick = onClick,
    modifier = Modifier.size(52.dp).testTag(testTag),
    colors =
      IconButtonDefaults.filledIconButtonColors(
        containerColor =
          if (active) Color.White else Color.White.copy(alpha = 0.16f),
        contentColor = if (active) Color(0xFF0F172A) else Color.White,
      ),
  ) {
    Icon(imageVector = icon, contentDescription = contentDescription, modifier = Modifier.size(24.dp))
  }
}

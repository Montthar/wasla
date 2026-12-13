package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bluetooth.BluetoothEngineState
import com.example.bluetooth.ConnectionState
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PeerAvatar(
  name: String,
  colorIndex: Int,
  isConnected: Boolean = false,
  size: Dp = 48.dp,
  modifier: Modifier = Modifier,
) {
  val baseColor = AvatarPalette[colorIndex.coerceIn(0, AvatarPalette.lastIndex)]
  val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "B"

  Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
    Box(
      modifier =
        Modifier.size(size)
          .clip(RoundedCornerShape(16.dp))
          .background(
            Brush.linearGradient(
              colors = listOf(baseColor, baseColor.copy(alpha = 0.72f))
            )
          ),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = initial,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
        fontWeight = FontWeight.Bold,
      )
    }

    if (isConnected) {
      Box(
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .size(14.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(2.dp)
            .clip(CircleShape)
            .background(SignalEmerald)
      )
    }
  }
}

@Composable
fun BluetoothStatusBanner(
  engineState: BluetoothEngineState,
  onEnableBluetooth: () -> Unit,
  onOpenActiveChat: (address: String, name: String) -> Unit,
  onToggleListening: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val conn = engineState.connectionState
  val statusColor by
    animateColorAsState(
      targetValue =
        when {
          !engineState.isAdapterSupported -> MaterialTheme.colorScheme.error
          !engineState.isBluetoothEnabled -> SignalAmber
          conn is ConnectionState.Connected -> SignalEmerald
          engineState.isListening -> MaterialTheme.colorScheme.primary
          else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
      label = "statusColor",
    )

  Surface(
    modifier = modifier.fillMaxWidth().testTag("bluetooth_status_banner"),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 1.dp,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .border(
            width = 1.dp,
            color = statusColor.copy(alpha = 0.25f),
            shape = RoundedCornerShape(18.dp),
          )
          .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(40.dp)
            .clip(CircleShape)
            .background(statusColor.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector =
            when {
              !engineState.isAdapterSupported || !engineState.isBluetoothEnabled ->
                Icons.Default.BluetoothDisabled
              conn is ConnectionState.Connected -> Icons.Default.BluetoothConnected
              engineState.isListening -> Icons.Default.Sensors
              else -> Icons.Default.Bluetooth
            },
          contentDescription = null,
          tint = statusColor,
          modifier = Modifier.size(22.dp),
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        val headline =
          when {
            !engineState.isAdapterSupported -> stringResource(R.string.status_bt_unsupported)
            !engineState.isBluetoothEnabled -> stringResource(R.string.status_bt_off)
            conn is ConnectionState.Connected ->
              stringResource(R.string.status_connected_to, conn.name)
            conn is ConnectionState.Connecting -> stringResource(R.string.status_connecting)
            engineState.isListening -> stringResource(R.string.status_listening)
            else -> stringResource(R.string.status_not_listening)
          }
        Text(
          text = headline,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (engineState.localAdapterName.isNotBlank() && engineState.isBluetoothEnabled) {
          Text(
            text = engineState.localAdapterName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      when {
        !engineState.isAdapterSupported -> Unit
        !engineState.isBluetoothEnabled -> {
          Button(
            onClick = onEnableBluetooth,
            modifier = Modifier.testTag("enable_bluetooth_button"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
          ) {
            Text(text = stringResource(R.string.bt_enable_btn), style = MaterialTheme.typography.labelMedium)
          }
        }
        conn is ConnectionState.Connected -> {
          FilledTonalButton(
            onClick = { onOpenActiveChat(conn.address, conn.name) },
            modifier = Modifier.testTag("open_active_chat_button"),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = SignalEmerald.copy(alpha = 0.16f),
                contentColor = SignalEmerald,
              ),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Chat,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.active_connection_open), style = MaterialTheme.typography.labelMedium)
          }
        }
        engineState.permissions.canConnect -> {
          FilledTonalButton(
            onClick = onToggleListening,
            modifier = Modifier.testTag("toggle_listening_button"),
          ) {
            Text(
              text = if (engineState.isListening) "إيقاف" else "تشغيل",
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }
    }
  }
}

@Composable
fun PermissionRequestCard(
  onRequestPermissions: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth().testTag("permission_request_card"),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
      ),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Security,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = stringResource(R.string.permission_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = stringResource(R.string.permission_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
      )
      Spacer(modifier = Modifier.height(12.dp))
      Button(
        onClick = onRequestPermissions,
        modifier = Modifier.testTag("grant_permissions_button"),
      ) {
        Text(text = stringResource(R.string.permission_grant_btn))
      }
    }
  }
}

@Composable
fun RadarPulseGraphic(
  isScanning: Boolean,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  val infiniteTransition = rememberInfiniteTransition(label = "radarPulse")
  val pulse by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2200, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "pulseProgress",
    )

  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.size(152.dp)) {
      val center = Offset(size.width / 2f, size.height / 2f)
      val maxRadius = size.minDimension / 2f

      if (isScanning) {
        for (i in 0..2) {
          val wavePhase = (pulse + i / 3f) % 1f
          val radius = maxRadius * (0.28f + wavePhase * 0.72f)
          val alpha = (1f - wavePhase) * 0.45f
          drawCircle(
            color = secondary.copy(alpha = alpha),
            radius = radius,
            center = center,
            style = Stroke(width = 3.dp.toPx()),
          )
        }
      } else {
        drawCircle(
          color = primary.copy(alpha = 0.14f),
          radius = maxRadius * 0.92f,
          center = center,
          style = Stroke(width = 1.5.dp.toPx()),
        )
        drawCircle(
          color = primary.copy(alpha = 0.22f),
          radius = maxRadius * 0.64f,
          center = center,
          style = Stroke(width = 1.5.dp.toPx()),
        )
      }

      drawCircle(
        brush = Brush.radialGradient(colors = listOf(primary, secondary), center = center),
        radius = maxRadius * 0.28f,
        center = center,
      )
    }

    Icon(
      imageVector = Icons.Default.Bluetooth,
      contentDescription = null,
      tint = Color.White,
      modifier = Modifier.size(28.dp),
    )
  }
}

fun formatTimestamp(timestamp: Long): String {
  val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
  return sdf.format(Date(timestamp))
}

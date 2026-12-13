package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.media.MediaAttachmentHelper
import com.example.media.VoicePlaybackState
import com.example.media.VoiceRecordingState
import com.example.media.formatDurationMs

private val VOICE_WAVEFORM_HEIGHTS =
  listOf(10, 18, 12, 24, 16, 22, 10, 20, 26, 14, 18, 24, 12, 20, 15, 22, 12, 16)

@Composable
fun FileAttachmentCard(
  fileName: String,
  fileMimeType: String,
  fileSizeBytes: Long,
  isMe: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val cardBg =
    if (isMe) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)
    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
  val titleColor = if (isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
  val subColor =
    if (isMe) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
    else MaterialTheme.colorScheme.onSurfaceVariant
  val iconTint = if (isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = cardBg,
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("file_attachment_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color =
          if (isMe) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f)
          else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        modifier = Modifier.size(42.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = fileIconForMime(fileMimeType, fileName),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = fileName.ifBlank { "ملف مرفق" },
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = titleColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text =
            "${MediaAttachmentHelper.formatFileSize(fileSizeBytes)} • ${stringResource(R.string.file_open_hint)}",
          style = MaterialTheme.typography.labelSmall,
          color = subColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Icon(
        imageVector = Icons.Default.OpenInNew,
        contentDescription = stringResource(R.string.file_open_hint),
        tint = subColor,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

private fun fileIconForMime(mimeType: String, fileName: String): ImageVector {
  val lowerMime = mimeType.lowercase()
  val lowerName = fileName.lowercase()
  return when {
    lowerMime.contains("pdf") || lowerName.endsWith(".pdf") -> Icons.Default.PictureAsPdf
    lowerMime.startsWith("audio/") -> Icons.Default.AudioFile
    lowerMime.contains("zip") || lowerMime.contains("rar") || lowerName.endsWith(".zip") ->
      Icons.Default.FolderZip
    lowerMime.startsWith("text/") || lowerName.endsWith(".doc") || lowerName.endsWith(".docx") ->
      Icons.Default.Description
    else -> Icons.AutoMirrored.Filled.InsertDriveFile
  }
}

@Composable
fun VoiceNoteBubble(
  messageId: String,
  durationMs: Long,
  isMe: Boolean,
  playbackState: VoicePlaybackState,
  onTogglePlay: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isActive = playbackState.activeMessageId == messageId
  val isPlaying = isActive && playbackState.isPlaying
  val effectiveTotal = if (isActive && playbackState.durationMs > 0L) playbackState.durationMs else durationMs
  val progress =
    if (isActive && effectiveTotal > 0L) {
      (playbackState.positionMs.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 1f)
    } else 0f

  val btnBg =
    if (isMe) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f)
    else MaterialTheme.colorScheme.primary
  val btnFg = if (isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimary
  val activeBarColor =
    if (isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
  val inactiveBarColor =
    if (isMe) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f)
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
  val textColor =
    if (isMe) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
    else MaterialTheme.colorScheme.onSurfaceVariant

  Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      shape = CircleShape,
      color = btnBg,
      modifier =
        Modifier.size(48.dp)
          .clip(CircleShape)
          .clickable(onClick = onTogglePlay)
          .testTag("voice_play_btn_$messageId"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
          contentDescription =
            if (isPlaying) stringResource(R.string.voice_pause_cd)
            else stringResource(R.string.voice_play_cd),
          tint = btnFg,
          modifier = Modifier.size(24.dp),
        )
      }
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().height(26.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        VOICE_WAVEFORM_HEIGHTS.forEachIndexed { idx, barHeight ->
          val barThreshold = idx.toFloat() / VOICE_WAVEFORM_HEIGHTS.size.toFloat()
          val lit = isActive && progress >= barThreshold
          Box(
            modifier =
              Modifier.weight(1f)
                .height(barHeight.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (lit) activeBarColor else inactiveBarColor)
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text =
            if (isActive && playbackState.positionMs > 0L) {
              formatDurationMs(playbackState.positionMs)
            } else {
              formatDurationMs(effectiveTotal)
            },
          style = MaterialTheme.typography.labelSmall,
          color = textColor,
        )
        Text(
          text = stringResource(R.string.voice_note_label),
          style = MaterialTheme.typography.labelSmall,
          color = textColor.copy(alpha = 0.8f),
        )
      }
    }
  }
}

@Composable
fun VoiceRecorderBar(
  recordingState: VoiceRecordingState,
  onCancel: () -> Unit,
  onSend: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val pulseTransition = rememberInfiniteTransition(label = "voice_rec_pulse")
  val dotAlpha by
    pulseTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
      label = "dot_alpha",
    )

  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    IconButton(
      onClick = onCancel,
      modifier = Modifier.size(48.dp).testTag("voice_record_cancel"),
    ) {
      Icon(
        imageVector = Icons.Default.DeleteOutline,
        contentDescription = stringResource(R.string.voice_cancel_cd),
        tint = MaterialTheme.colorScheme.error,
      )
    }

    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
      modifier = Modifier.weight(1f).height(48.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(10.dp)
              .clip(CircleShape)
              .background(Color(0xFFEF4444).copy(alpha = dotAlpha))
        )
        Text(
          text = formatDurationMs(recordingState.elapsedMs),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val amp = recordingState.amplitudeLevel.coerceIn(0.15f, 1f)
          for (i in 0 until 12) {
            val scale = (((i % 4) + 1) / 4f) * amp
            Box(
              modifier =
                Modifier.weight(1f)
                  .height((8 + (scale * 16)).dp)
                  .clip(RoundedCornerShape(2.dp))
                  .background(MaterialTheme.colorScheme.error.copy(alpha = 0.75f))
            )
          }
        }
        Text(
          text = stringResource(R.string.voice_recording_label),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }

    FilledIconButton(
      onClick = onSend,
      modifier = Modifier.size(48.dp).testTag("voice_record_send"),
      colors =
        IconButtonDefaults.filledIconButtonColors(
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.Send,
        contentDescription = stringResource(R.string.voice_send_cd),
      )
    }
  }
}

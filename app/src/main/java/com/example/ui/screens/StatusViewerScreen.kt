package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bluetooth.ImageCompressor
import com.example.firebase.WaslaStatus
import com.example.ui.components.PeerAvatar
import com.example.ui.components.STATUS_GRADIENT_PALETTE
import com.example.ui.components.formatTimestamp
import kotlinx.coroutines.delay

@Composable
fun StatusViewerScreen(
  statuses: List<WaslaStatus>,
  currentUserId: String,
  onMarkViewed: (WaslaStatus) -> Unit,
  onDeleteStatus: (statusId: String) -> Unit,
  onReplyToStatus: (authorUid: String, authorName: String, authorWaslaId: String, avatarColorIndex: Long, replyText: String) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onClose)

  if (statuses.isEmpty()) {
    LaunchedEffect(Unit) { onClose() }
    return
  }

  var currentIndex by remember(statuses.firstOrNull()?.authorUid) { mutableIntStateOf(0) }
  val safeIndex = currentIndex.coerceIn(0, statuses.lastIndex)
  val currentStatus = statuses[safeIndex]
  val isMine = currentStatus.authorUid == currentUserId

  var isPaused by remember { mutableStateOf(false) }
  var replyText by remember { mutableStateOf("") }
  var progress by remember(safeIndex, currentStatus.id) { mutableFloatStateOf(0f) }

  LaunchedEffect(currentStatus.id) {
    if (!isMine) {
      onMarkViewed(currentStatus)
    }
  }

  LaunchedEffect(currentStatus.id, safeIndex, isPaused, replyText.isNotEmpty()) {
    val stepMs = 50L
    val totalMs = 5000L
    while (progress < 1f) {
      delay(stepMs)
      if (!isPaused && replyText.isEmpty()) {
        progress = (progress + stepMs.toFloat() / totalMs.toFloat()).coerceAtMost(1f)
      }
    }
    if (safeIndex < statuses.lastIndex) {
      currentIndex = safeIndex + 1
    } else {
      onClose()
    }
  }

  val grad =
    STATUS_GRADIENT_PALETTE[
      currentStatus.backgroundColorIndex.toInt().coerceIn(0, STATUS_GRADIENT_PALETTE.lastIndex)
    ]

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          if (currentStatus.statusType == "IMAGE") Brush.verticalGradient(listOf(Color.Black, Color(0xFF0F172A)))
          else Brush.linearGradient(listOf(grad.first, grad.second))
        )
        .imePadding()
  ) {
    // Center Content
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      if (currentStatus.statusType == "IMAGE" && currentStatus.imageBase64.isNotBlank()) {
        val bmp = remember(currentStatus.imageBase64) {
          ImageCompressor.decodeBase64ToBitmap(currentStatus.imageBase64)
        }
        if (bmp != null) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = currentStatus.authorName,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
          )
        }
        if (currentStatus.text.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.Black.copy(alpha = 0.55f),
            modifier =
              Modifier.align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 104.dp),
          ) {
            Text(
              text = currentStatus.text,
              style = MaterialTheme.typography.bodyLarge,
              color = Color.White,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
          }
        }
      } else {
        Text(
          text = currentStatus.text,
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = Color.White,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 28.dp),
        )
      }
    }

    // Tap navigation overlay (Left = Next, Right = Prev, Hold = Pause)
    Row(modifier = Modifier.fillMaxSize().padding(top = 90.dp, bottom = 90.dp)) {
      Box(
        modifier =
          Modifier.weight(1f)
            .fillMaxHeight()
            .pointerInput(safeIndex) {
              detectTapGestures(
                onPress = {
                  isPaused = true
                  tryAwaitRelease()
                  isPaused = false
                },
                onTap = {
                  if (safeIndex > 0) currentIndex = safeIndex - 1
                },
              )
            }
      )
      Box(
        modifier =
          Modifier.weight(1f)
            .fillMaxHeight()
            .pointerInput(safeIndex, statuses.size) {
              detectTapGestures(
                onPress = {
                  isPaused = true
                  tryAwaitRelease()
                  isPaused = false
                },
                onTap = {
                  if (safeIndex < statuses.lastIndex) {
                    currentIndex = safeIndex + 1
                  } else {
                    onClose()
                  }
                },
              )
            }
      )
    }

    // Top Segmented Progress + Author Bar
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 10.dp)
          .align(Alignment.TopCenter),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        statuses.forEachIndexed { idx, _ ->
          val segProgress =
            when {
              idx < safeIndex -> 1f
              idx == safeIndex -> progress
              else -> 0f
            }
          LinearProgressIndicator(
            progress = { segProgress },
            color = Color.White,
            trackColor = Color.White.copy(alpha = 0.3f),
            modifier = Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PeerAvatar(
          name = currentStatus.authorName,
          colorIndex = currentStatus.avatarColorIndex.toInt().coerceIn(0, 5),
          isConnected = false,
          size = 42.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text =
              if (isMine) stringResource(R.string.status_my_status) else currentStatus.authorName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
          )
          val tsMs = currentStatus.createdAt?.toDate()?.time ?: System.currentTimeMillis()
          Text(
            text = "${formatTimestamp(tsMs)} • ${stringResource(R.string.status_pause_hint)}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.78f),
          )
        }

        if (isMine) {
          IconButton(
            onClick = {
              onDeleteStatus(currentStatus.id)
              if (statuses.size <= 1) onClose()
            },
            modifier = Modifier.size(48.dp).testTag("status_viewer_delete_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.DeleteOutline,
              contentDescription = stringResource(R.string.status_delete),
              tint = Color.White,
            )
          }
        }

        IconButton(
          onClick = onClose,
          modifier = Modifier.size(48.dp).testTag("status_viewer_close_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = stringResource(R.string.cancel),
            tint = Color.White,
          )
        }
      }
    }

    // Bottom Bar (Views count for own status OR Reply bar for friend's status)
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
      if (isMine) {
        val viewsCount = currentStatus.viewedBy.count { it != currentUserId }
        Surface(
          shape = RoundedCornerShape(99.dp),
          color = Color.Black.copy(alpha = 0.55f),
          modifier = Modifier.align(Alignment.Center),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Visibility,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.status_views_count, viewsCount),
              style = MaterialTheme.typography.labelLarge,
              color = Color.White,
            )
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = replyText,
            onValueChange = { replyText = it },
            placeholder = {
              Text(stringResource(R.string.status_reply_hint), color = Color.White.copy(alpha = 0.72f))
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color.White,
                unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                focusedContainerColor = Color.Black.copy(alpha = 0.4f),
                unfocusedContainerColor = Color.Black.copy(alpha = 0.4f),
              ),
            modifier = Modifier.weight(1f).testTag("status_reply_input"),
          )
          FilledIconButton(
            onClick = {
              val clean = replyText.trim()
              if (clean.isNotEmpty()) {
                onReplyToStatus(
                  currentStatus.authorUid,
                  currentStatus.authorName,
                  currentStatus.authorWaslaId,
                  currentStatus.avatarColorIndex,
                  clean,
                )
                replyText = ""
                onClose()
              }
            },
            enabled = replyText.isNotBlank(),
            modifier = Modifier.size(48.dp).testTag("status_reply_send_btn"),
            colors =
              IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = stringResource(R.string.send_message),
            )
          }
        }
      }
    }
  }
}

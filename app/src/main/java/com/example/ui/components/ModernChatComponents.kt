package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.CloudSyncUiState
import com.example.ui.theme.SignalEmerald

val QUICK_REACTIONS = listOf("❤️", "👍", "😂", "😮", "😢", "🙏")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsSheet(
  messagePreview: String,
  isMine: Boolean,
  isDeletedForEveryone: Boolean,
  selectedEmoji: String?,
  canCopy: Boolean,
  onSelectReaction: (String) -> Unit,
  onReply: () -> Unit,
  onCopy: () -> Unit,
  onDeleteForMe: () -> Unit,
  onDeleteForEveryone: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (!isDeletedForEveryone) {
        // Quick emoji reaction picker
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            QUICK_REACTIONS.forEach { emoji ->
              val isSelected = selectedEmoji == emoji
              Box(
                modifier =
                  Modifier.size(44.dp)
                    .clip(CircleShape)
                    .background(
                      if (isSelected) MaterialTheme.colorScheme.primaryContainer
                      else Color.Transparent
                    )
                    .clickable {
                      onSelectReaction(emoji)
                      onDismiss()
                    }
                    .testTag("reaction_pick_$emoji"),
                contentAlignment = Alignment.Center,
              ) {
                Text(text = emoji, fontSize = 22.sp)
              }
            }
          }
        }
      }

      if (messagePreview.isNotBlank() && !isDeletedForEveryone) {
        Text(
          text = messagePreview,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 8.dp),
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

      if (!isDeletedForEveryone) {
        ListItem(
          headlineContent = { Text(stringResource(R.string.msg_action_reply)) },
          leadingContent = {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Reply,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
          },
          modifier =
            Modifier.clip(RoundedCornerShape(12.dp))
              .clickable {
                onReply()
                onDismiss()
              }
              .testTag("msg_action_reply"),
        )
      }

      if (canCopy && !isDeletedForEveryone) {
        ListItem(
          headlineContent = { Text(stringResource(R.string.msg_action_copy)) },
          leadingContent = {
            Icon(
              imageVector = Icons.Default.ContentCopy,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
            )
          },
          modifier =
            Modifier.clip(RoundedCornerShape(12.dp))
              .clickable {
                onCopy()
                onDismiss()
              }
              .testTag("msg_action_copy"),
        )
      }

      ListItem(
        headlineContent = { Text(stringResource(R.string.msg_delete_for_me)) },
        leadingContent = {
          Icon(
            imageVector = Icons.Default.DeleteOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
          )
        },
        modifier =
          Modifier.clip(RoundedCornerShape(12.dp))
            .clickable {
              onDeleteForMe()
              onDismiss()
            }
            .testTag("msg_action_delete_me"),
      )

      if (isMine && !isDeletedForEveryone) {
        ListItem(
          headlineContent = {
            Text(
              text = stringResource(R.string.msg_delete_for_everyone),
              color = MaterialTheme.colorScheme.error,
              fontWeight = FontWeight.Medium,
            )
          },
          leadingContent = {
            Icon(
              imageVector = Icons.Default.DeleteForever,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
            )
          },
          modifier =
            Modifier.clip(RoundedCornerShape(12.dp))
              .clickable {
                onDeleteForEveryone()
                onDismiss()
              }
              .testTag("msg_action_delete_everyone"),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@Composable
fun ReplyPreviewBanner(
  senderName: String,
  snippet: String,
  onClear: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
    shape = RoundedCornerShape(14.dp),
    modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.width(4.dp)
            .height(34.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.primary)
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.msg_replying_to, senderName),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = snippet,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(
        onClick = onClear,
        modifier = Modifier.size(32.dp).testTag("clear_reply_btn"),
      ) {
        Icon(
          imageVector = Icons.Default.Close,
          contentDescription = stringResource(R.string.cancel),
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
fun QuotedReplyInBubble(
  senderName: String,
  snippet: String,
  isMe: Boolean,
) {
  val bg =
    if (isMe) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)
    else MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
  val barColor =
    if (isMe) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
    else MaterialTheme.colorScheme.primary
  val titleColor =
    if (isMe) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
  val textColor =
    if (isMe) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
    else MaterialTheme.colorScheme.onSurfaceVariant

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = bg,
    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.width(3.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(barColor)
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = senderName,
          style = MaterialTheme.typography.labelSmall,
          color = titleColor,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = snippet,
          style = MaterialTheme.typography.bodySmall,
          color = textColor,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun DeletedMessageRowContent(contentColor: Color) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Icon(
      imageVector = Icons.Default.Block,
      contentDescription = null,
      tint = contentColor.copy(alpha = 0.65f),
      modifier = Modifier.size(16.dp),
    )
    Text(
      text = stringResource(R.string.msg_deleted_placeholder),
      style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
      color = contentColor.copy(alpha = 0.72f),
    )
  }
}

@Composable
fun ReactionBadgesRow(
  reactions: List<String>,
  isMe: Boolean,
  onReactionClick: (String) -> Unit,
) {
  if (reactions.isEmpty()) return
  val grouped = reactions.groupingBy { it }.eachCount()
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 3.dp, start = 6.dp, end = 6.dp),
    horizontalArrangement = if (isMe) Arrangement.Start else Arrangement.End,
  ) {
    Surface(
      shape = RoundedCornerShape(99.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 2.dp,
      modifier =
        Modifier.border(
          1.dp,
          MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
          RoundedCornerShape(99.dp),
        ),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        grouped.forEach { (emoji, count) ->
          Row(
            modifier =
              Modifier.clip(RoundedCornerShape(8.dp))
                .clickable { onReactionClick(emoji) }
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(text = emoji, fontSize = 14.sp)
            if (count > 1) {
              Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun CloudSyncStatusBanner(
  syncState: CloudSyncUiState,
  onSyncNow: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier =
      modifier
        .fillMaxWidth()
        .border(
          1.dp,
          MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
          RoundedCornerShape(16.dp),
        ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        when (syncState) {
          CloudSyncUiState.Idle,
          CloudSyncUiState.Syncing -> {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
              text = stringResource(R.string.sync_in_progress),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          is CloudSyncUiState.Synced -> {
            Icon(
              imageVector = Icons.Default.CloudDone,
              contentDescription = null,
              tint = SignalEmerald,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text =
                stringResource(
                  R.string.sync_completed,
                  syncState.chatCount,
                  syncState.messageCount,
                ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          is CloudSyncUiState.OfflineFallback -> {
            Icon(
              imageVector = Icons.Default.CloudOff,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.sync_offline_notice),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      TextButton(
        onClick = onSyncNow,
        enabled = syncState !is CloudSyncUiState.Syncing,
        modifier = Modifier.testTag("cloud_sync_now_btn"),
      ) {
        Icon(
          imageVector = Icons.Default.Sync,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = stringResource(R.string.sync_now),
          style = MaterialTheme.typography.labelMedium,
        )
      }
    }
  }
}

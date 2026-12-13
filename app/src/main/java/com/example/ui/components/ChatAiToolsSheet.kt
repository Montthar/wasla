package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.ChatAiToolResult
import com.example.ui.WaslaAiViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatAiToolsSheet(
  aiViewModel: WaslaAiViewModel,
  recentTranscript: String,
  currentDraft: String,
  onApplyDraft: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val toolResult by aiViewModel.chatToolResult.collectAsStateWithLifecycle()
  val clipboard = LocalClipboardManager.current

  DisposableEffect(Unit) {
    onDispose { aiViewModel.resetChatTool() }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Default.AutoAwesome,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = stringResource(R.string.ai_tools_title),
          style = MaterialTheme.typography.titleMedium,
        )
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = { aiViewModel.requestSmartReplies(recentTranscript) },
          modifier = Modifier.height(48.dp).testTag("ai_tool_smart_replies"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.ai_smart_replies))
        }

        FilledTonalButton(
          onClick = { aiViewModel.requestChatSummary(recentTranscript) },
          modifier = Modifier.height(48.dp).testTag("ai_tool_summarize"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.Default.Summarize, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.ai_summarize_chat))
        }

        OutlinedButton(
          onClick = { aiViewModel.requestDraftRewrite(currentDraft, translateToEnglish = false) },
          modifier = Modifier.height(48.dp).testTag("ai_tool_polish"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.ai_polish_draft))
        }

        OutlinedButton(
          onClick = { aiViewModel.requestDraftRewrite(currentDraft, translateToEnglish = true) },
          modifier = Modifier.height(48.dp).testTag("ai_tool_translate"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.ai_translate_draft))
        }
      }

      when (val result = toolResult) {
        ChatAiToolResult.Idle -> Unit
        ChatAiToolResult.Loading -> {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = stringResource(R.string.ai_thinking),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        is ChatAiToolResult.SmartReplies -> {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "اضغط على أي رد لإدراجه في الرسالة:",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            result.replies.forEachIndexed { idx, reply ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                      onApplyDraft(reply)
                      onDismiss()
                    }
                    .testTag("smart_reply_option_$idx"),
              ) {
                Text(
                  text = reply,
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
              }
            }
          }
        }
        is ChatAiToolResult.StreamingText -> {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = result.title,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
                IconButton(
                  onClick = { clipboard.setText(AnnotatedString(result.text)) },
                  modifier = Modifier.size(36.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "نسخ",
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
              Text(text = result.text, style = MaterialTheme.typography.bodyMedium)
              if (result.isComplete && result.text.isNotBlank()) {
                Button(
                  onClick = {
                    onApplyDraft(result.text)
                    onDismiss()
                  },
                  modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_apply_result_btn"),
                  shape = RoundedCornerShape(12.dp),
                ) {
                  Text(stringResource(R.string.ai_use_text))
                }
              }
            }
          }
        }
        is ChatAiToolResult.Error -> {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = result.message,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

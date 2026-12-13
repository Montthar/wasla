package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.AiChatBubble
import com.example.ui.CloudUiState
import com.example.ui.WaslaAiViewModel
import com.example.ui.WaslaCloudViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotChatScreen(
  botId: String,
  cloudViewModel: WaslaCloudViewModel,
  aiViewModel: WaslaAiViewModel,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedBotState by cloudViewModel.selectedBotState.collectAsStateWithLifecycle()
  val savedBotsState by cloudViewModel.savedBotsState.collectAsStateWithLifecycle()
  val botChatState by aiViewModel.botChatState.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()
  var promptInput by remember { mutableStateOf("") }

  LaunchedEffect(botId) { cloudViewModel.loadBotById(botId) }

  val loadedBot = (selectedBotState as? CloudUiState.Success)?.data
  LaunchedEffect(loadedBot?.id) {
    if (loadedBot != null) {
      aiViewModel.openBotSession(loadedBot)
    }
  }

  val activeBot = botChatState.bot ?: loadedBot
  val savedBotIds =
    (savedBotsState as? CloudUiState.Success)
      ?.data
      ?.map { it.botId.ifBlank { it.id } }
      ?.toSet()
      .orEmpty()
  val isSaved = activeBot != null && activeBot.id in savedBotIds

  val imagePicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri ->
        if (uri != null) {
          aiViewModel.attachBotImageFromUri(context, uri)
        }
      },
    )

  LaunchedEffect(botChatState.messages.size) {
    if (botChatState.messages.isNotEmpty()) {
      listState.animateScrollToItem(botChatState.messages.lastIndex)
    }
  }

  LaunchedEffect(botChatState.errorMessage) {
    val err = botChatState.errorMessage
    if (err != null) {
      snackbarHostState.showSnackbar(err)
      aiViewModel.clearBotError()
    }
  }

  val copiedBotIdMsg = stringResource(R.string.bot_id_copied)
  val savedHomeMsg = stringResource(R.string.friend_saved_to_home)

  Scaffold(
    modifier = modifier.fillMaxSize().imePadding(),
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("bot_chat_back_btn")) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.back_cd),
            )
          }
        },
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
              Modifier.clickable(enabled = activeBot != null) {
                activeBot?.let {
                  clipboard.setText(AnnotatedString(it.botWaslaId))
                  scope.launch { snackbarHostState.showSnackbar(copiedBotIdMsg) }
                }
              },
          ) {
            Box(
              modifier =
                Modifier.size(38.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.primaryContainer),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.SmartToy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
            Column(modifier = Modifier.weight(1f, fill = false)) {
              Text(
                text = activeBot?.botName ?: stringResource(R.string.ai_title),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (activeBot != null) {
                Text(
                  text = activeBot.botWaslaId,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        },
        actions = {
          if (activeBot != null) {
            IconButton(
              onClick = {
                clipboard.setText(AnnotatedString(activeBot.botWaslaId))
                scope.launch { snackbarHostState.showSnackbar(copiedBotIdMsg) }
              },
              modifier = Modifier.testTag("bot_chat_copy_id_btn"),
            ) {
              Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = stringResource(R.string.copy_wasla_id),
              )
            }
            IconButton(
              onClick = {
                if (isSaved) {
                  cloudViewModel.removeSavedBot(activeBot.id)
                } else {
                  cloudViewModel.saveBotToHome(activeBot) {
                    scope.launch { snackbarHostState.showSnackbar(savedHomeMsg) }
                  }
                }
              },
              modifier = Modifier.testTag("bot_chat_save_toggle"),
            ) {
              Icon(
                imageVector =
                  if (isSaved) Icons.Default.BookmarkAdded else Icons.Default.BookmarkAdd,
                contentDescription = stringResource(R.string.bot_save_home),
                tint =
                  if (isSaved) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = aiViewModel::clearBotChat,
              modifier = Modifier.testTag("bot_chat_clear_btn"),
            ) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = stringResource(R.string.ai_clear_chat),
              )
            }
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          ),
      )
    },
    bottomBar = {
      if (activeBot != null) {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 3.dp,
          shadowElevation = 4.dp,
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            if (activeBot.starterPrompts.isNotEmpty()) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                activeBot.starterPrompts.forEach { starter ->
                  AssistChip(
                    onClick = { aiViewModel.sendBotPrompt(starter) },
                    enabled = !botChatState.isGenerating,
                    label = { Text(starter, style = MaterialTheme.typography.bodySmall) },
                  )
                }
              }
            }

            AnimatedVisibility(visible = botChatState.pendingImage != null) {
              botChatState.pendingImage?.let { bmp ->
                Row(
                  modifier =
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Box {
                    Image(
                      bitmap = bmp.asImageBitmap(),
                      contentDescription = stringResource(R.string.ai_image_attached),
                      modifier =
                        Modifier.size(56.dp)
                          .clip(RoundedCornerShape(12.dp))
                          .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(12.dp),
                          ),
                      contentScale = ContentScale.Crop,
                    )
                    IconButton(
                      onClick = aiViewModel::clearBotPendingImage,
                      modifier =
                        Modifier.align(Alignment.TopEnd)
                          .size(22.dp)
                          .background(MaterialTheme.colorScheme.surface, CircleShape),
                    ) {
                      Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cancel),
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }
                  Text(
                    text = stringResource(R.string.ai_image_attached),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              IconButton(
                onClick = {
                  imagePicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                },
                enabled = !botChatState.isGenerating,
                modifier = Modifier.size(48.dp).testTag("bot_attach_image_btn"),
              ) {
                Icon(
                  imageVector = Icons.Default.Image,
                  contentDescription = stringResource(R.string.ai_attach_image),
                  tint = MaterialTheme.colorScheme.primary,
                )
              }

              OutlinedTextField(
                value = promptInput,
                onValueChange = { promptInput = it },
                placeholder = { Text(stringResource(R.string.bot_chat_placeholder)) },
                maxLines = 4,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f).testTag("bot_prompt_input"),
              )

              FilledIconButton(
                onClick = {
                  val text = promptInput.trim()
                  if (text.isNotEmpty() || botChatState.pendingImage != null) {
                    aiViewModel.sendBotPrompt(text)
                    promptInput = ""
                  }
                },
                enabled =
                  (promptInput.isNotBlank() || botChatState.pendingImage != null) &&
                    !botChatState.isGenerating,
                modifier = Modifier.size(48.dp).testTag("bot_send_button"),
              ) {
                if (botChatState.isGenerating) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                  )
                } else {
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
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      when {
        activeBot == null && selectedBotState is CloudUiState.Loading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        activeBot == null && selectedBotState is CloudUiState.Error -> {
          Text(
            text = (selectedBotState as CloudUiState.Error).message,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(24.dp),
          )
        }
        activeBot == null -> {
          Text(
            text = stringResource(R.string.bots_not_found),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(24.dp),
          )
        }
        else -> {
          LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            item {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(12.dp)) {
                  Text(
                    text = "${activeBot.category} • ${activeBot.botWaslaId}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = activeBot.shortBio,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            items(botChatState.messages, key = { it.id }) { bubble ->
              BotChatBubbleRow(
                bubble = bubble,
                onCopy = {
                  clipboard.setText(AnnotatedString(bubble.text))
                  scope.launch { snackbarHostState.showSnackbar("تم نسخ الرد") }
                },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BotChatBubbleRow(
  bubble: AiChatBubble,
  onCopy: () -> Unit,
) {
  val shape =
    if (bubble.isUser) {
      RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
      RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }
  val bg =
    if (bubble.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
  val fg =
    if (bubble.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (bubble.isUser) Arrangement.Start else Arrangement.End,
  ) {
    Surface(
      shape = shape,
      color = bg,
      tonalElevation = if (bubble.isUser) 0.dp else 1.dp,
      modifier =
        Modifier.widthIn(max = 310.dp)
          .then(
            if (!bubble.isUser) {
              Modifier.border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape,
              )
            } else Modifier
          ),
    ) {
      Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        bubble.attachedImage?.let { bmp ->
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = stringResource(R.string.ai_image_attached),
            modifier =
              Modifier.fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop,
          )
          Spacer(modifier = Modifier.height(6.dp))
        }

        if (bubble.text.isBlank() && bubble.isStreaming) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
              text = stringResource(R.string.ai_thinking),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          Text(text = bubble.text, style = MaterialTheme.typography.bodyLarge, color = fg)
          if (!bubble.isUser && !bubble.isStreaming) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                Icon(
                  imageVector = Icons.Default.ContentCopy,
                  contentDescription = "نسخ",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

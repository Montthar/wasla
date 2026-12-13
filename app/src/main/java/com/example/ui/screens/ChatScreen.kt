package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.bluetooth.ConnectionState
import com.example.bluetooth.ImageCompressor
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MessageSender
import com.example.data.local.MessageStatus
import com.example.media.MediaAttachmentHelper
import com.example.media.VoiceNoteManager
import com.example.media.VoicePlaybackState
import com.example.ui.BlueChatViewModel
import com.example.ui.WaslaAiViewModel
import com.example.ui.components.ChatAiToolsSheet
import com.example.ui.components.DeletedMessageRowContent
import com.example.ui.components.FileAttachmentCard
import com.example.ui.components.MessageActionsSheet
import com.example.ui.components.PeerAvatar
import com.example.ui.components.QuotedReplyInBubble
import com.example.ui.components.ReactionBadgesRow
import com.example.ui.components.ReplyPreviewBanner
import com.example.ui.components.VoiceNoteBubble
import com.example.ui.components.VoiceRecorderBar
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.SignalEmerald
import kotlinx.coroutines.launch

private fun btMessagePreviewSnippet(msg: ChatMessageEntity): String =
  msg.text.ifBlank {
    when {
      msg.messageType == "VOICE" -> "🎤 رسالة صوتية"
      msg.messageType == "FILE" -> "📎 ${msg.fileName?.ifBlank { null } ?: "ملف"}"
      msg.imageBase64 != null -> "📷 صورة"
      else -> ""
    }
  }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
  peerAddress: String,
  initialPeerName: String,
  viewModel: BlueChatViewModel,
  aiViewModel: WaslaAiViewModel,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val context = LocalContext.current
  val voiceManager = remember { VoiceNoteManager(context) }

  DisposableEffect(peerAddress) {
    viewModel.setViewingPeer(peerAddress)
    onDispose {
      viewModel.setViewingPeer(null)
      voiceManager.release()
    }
  }

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val peer by viewModel.observePeer(peerAddress).collectAsStateWithLifecycle(initialValue = null)
  val messages by
    viewModel.observeMessages(peerAddress).collectAsStateWithLifecycle(initialValue = emptyList())
  val recordingState by voiceManager.recordingState.collectAsStateWithLifecycle()
  val playbackState by voiceManager.playbackState.collectAsStateWithLifecycle()

  val resolvedName = peer?.displayName ?: initialPeerName
  val conn = uiState.engineState.connectionState
  val isConnected = conn is ConnectionState.Connected && conn.address == peerAddress
  val isConnecting = conn is ConnectionState.Connecting && conn.address == peerAddress

  var composerText by remember { mutableStateOf("") }
  var showRenameDialog by remember { mutableStateOf(false) }
  var showAiTools by remember { mutableStateOf(false) }
  var previewImageBase64 by remember { mutableStateOf<String?>(null) }
  var replyTarget by remember { mutableStateOf<ChatMessageEntity?>(null) }
  var actionTarget by remember { mutableStateOf<ChatMessageEntity?>(null) }

  val listState = rememberLazyListState()
  val snackbarHostState = remember { SnackbarHostState() }
  val clipboard = LocalClipboardManager.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val micPermNeededMsg = stringResource(R.string.voice_permission_needed)

  val photoPicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri: Uri? ->
        if (uri != null) {
          viewModel.sendImage(peerAddress, resolvedName, uri)
        }
      },
    )

  val openDocumentLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
      onResult = { uri: Uri? ->
        if (uri != null) {
          viewModel.sendFile(peerAddress, resolvedName, uri) { err ->
            scope.launch { snackbarHostState.showSnackbar(err) }
          }
        }
      },
    )

  val finishAndSendVoice = {
    scope.launch {
      voiceManager.stopAndEncode()?.let { payload ->
        viewModel.sendVoiceNote(peerAddress, resolvedName, payload)
      }
    }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
      onResult = { granted ->
        if (granted) {
          voiceManager.startRecording { finishAndSendVoice() }
        } else {
          scope.launch { snackbarHostState.showSnackbar(micPermNeededMsg) }
        }
      },
    )

  val startVoiceRecording = {
    if (
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    ) {
      voiceManager.startRecording { finishAndSendVoice() }
    } else {
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  LaunchedEffect(messages.size, uiState.engineState.peerTyping) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize().imePadding(),
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("chat_back_button"),
          ) {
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
              Modifier.clickable { showRenameDialog = true }.testTag("chat_header_peer"),
          ) {
            PeerAvatar(
              name = resolvedName,
              colorIndex = peer?.avatarColorIndex ?: 0,
              isConnected = isConnected,
              size = 40.dp,
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
              Text(
                text = resolvedName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  when {
                    isConnected && uiState.engineState.peerTyping ->
                      stringResource(R.string.status_typing)
                    isConnected -> stringResource(R.string.connected_badge)
                    isConnecting -> stringResource(R.string.status_connecting)
                    else -> stringResource(R.string.status_disconnected)
                  },
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (isConnected) SignalEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        },
        actions = {
          IconButton(
            onClick = { showAiTools = true },
            modifier = Modifier.testTag("bt_chat_ai_tools_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.AutoAwesome,
              contentDescription = stringResource(R.string.ai_tools_title),
              tint = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(
            onClick = { showRenameDialog = true },
            modifier = Modifier.testTag("chat_rename_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = stringResource(R.string.rename_peer),
            )
          }
          if (isConnected) {
            IconButton(
              onClick = { viewModel.disconnect() },
              modifier = Modifier.testTag("chat_disconnect_button"),
            ) {
              Icon(
                imageVector = Icons.Default.LinkOff,
                contentDescription = stringResource(R.string.disconnect_btn),
                tint = MaterialTheme.colorScheme.error,
              )
            }
          } else {
            IconButton(
              onClick = { viewModel.connectToDevice(peerAddress, resolvedName) },
              modifier = Modifier.testTag("chat_reconnect_icon"),
            ) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = stringResource(R.string.reconnect_btn),
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
    bottomBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
      ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
          AnimatedVisibility(visible = !isConnected && !isConnecting) {
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = stringResource(R.string.chat_disconnected_banner),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.weight(1f),
                )
                TextButton(
                  onClick = { viewModel.connectToDevice(peerAddress, resolvedName) },
                  modifier = Modifier.testTag("chat_reconnect_banner_btn"),
                ) {
                  Text(stringResource(R.string.reconnect_btn))
                }
              }
            }
          }

          AnimatedVisibility(visible = replyTarget != null) {
            replyTarget?.let { target ->
              ReplyPreviewBanner(
                senderName =
                  if (target.senderRole == MessageSender.ME.name) "أنا" else resolvedName,
                snippet = btMessagePreviewSnippet(target),
                onClear = { replyTarget = null },
              )
            }
          }

          if (recordingState.isRecording) {
            VoiceRecorderBar(
              recordingState = recordingState,
              onCancel = { voiceManager.cancelRecording() },
              onSend = { finishAndSendVoice() },
            )
          } else {
            Row(
              modifier =
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              IconButton(
                onClick = {
                  photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                },
                enabled = isConnected,
                modifier = Modifier.size(48.dp).testTag("attach_photo_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.PhotoLibrary,
                  contentDescription = stringResource(R.string.attach_photo),
                  tint =
                    if (isConnected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                )
              }

              IconButton(
                onClick = { openDocumentLauncher.launch(arrayOf("*/*")) },
                enabled = isConnected,
                modifier = Modifier.size(48.dp).testTag("attach_file_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.AttachFile,
                  contentDescription = stringResource(R.string.attach_file),
                  tint =
                    if (isConnected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                )
              }

              OutlinedTextField(
                value = composerText,
                onValueChange = {
                  composerText = it
                  viewModel.onComposerTextChanged(it)
                },
                placeholder = {
                  Text(
                    text = stringResource(R.string.message_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                  )
                },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                colors =
                  OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                  ),
                modifier = Modifier.weight(1f).testTag("message_input"),
              )

              if (composerText.isNotBlank()) {
                FilledIconButton(
                  onClick = {
                    val payload = composerText.trim()
                    if (payload.isNotEmpty()) {
                      viewModel.sendMessage(
                        peerAddress = peerAddress,
                        peerName = resolvedName,
                        text = payload,
                        replyTo = replyTarget,
                        resolvedPeerName = resolvedName,
                      )
                      composerText = ""
                      replyTarget = null
                    }
                  },
                  enabled = isConnected,
                  modifier = Modifier.size(48.dp).testTag("send_message_button"),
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
              } else {
                FilledIconButton(
                  onClick = { startVoiceRecording() },
                  enabled = isConnected,
                  modifier = Modifier.size(48.dp).testTag("bt_voice_record_button"),
                  colors =
                    IconButtonDefaults.filledIconButtonColors(
                      containerColor = MaterialTheme.colorScheme.primaryContainer,
                      contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                  Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = stringResource(R.string.voice_record_cd),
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
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (messages.any { it.senderRole != MessageSender.SYSTEM.name }) {
          item(key = "bt_hint_header") {
            Text(
              text = stringResource(R.string.msg_long_press_hint),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            )
          }
        }
        items(messages, key = { it.id }) { message ->
          when (message.senderRole) {
            MessageSender.SYSTEM.name -> SystemMessagePill(message.text)
            else ->
              ChatMessageBubble(
                message = message,
                playbackState = playbackState,
                onRetry = { viewModel.retryMessage(message.messageId) },
                onImageClick = { base64 -> previewImageBase64 = base64 },
                onOpenFile = {
                  val b64 = message.mediaBase64.orEmpty()
                  if (b64.isNotBlank()) {
                    scope.launch {
                      MediaAttachmentHelper.openBase64File(
                        context = context,
                        base64 = b64,
                        fileName = message.fileName ?: "attachment",
                        mimeType = message.fileMimeType ?: "*/*",
                      )
                    }
                  }
                },
                onTogglePlayVoice = {
                  val b64 = message.mediaBase64.orEmpty()
                  if (b64.isNotBlank()) {
                    voiceManager.togglePlayPause(
                      messageId = message.messageId,
                      base64 = b64,
                      fallbackDurationMs = message.audioDurationMs,
                    )
                  }
                },
                onLongPress = {
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  actionTarget = message
                },
                onReactionClick = { emoji -> viewModel.toggleReaction(message, emoji) },
              )
          }
        }

        if (isConnected && uiState.engineState.peerTyping) {
          item { TypingBubble() }
        }
      }
    }
  }

  actionTarget?.let { targetMsg ->
    val isMine = targetMsg.senderRole == MessageSender.ME.name
    val copiedLabel = stringResource(R.string.msg_action_copied)
    MessageActionsSheet(
      messagePreview = btMessagePreviewSnippet(targetMsg),
      isMine = isMine,
      isDeletedForEveryone = targetMsg.deletedForEveryone,
      selectedEmoji = targetMsg.reactionEmoji,
      canCopy = targetMsg.text.isNotBlank(),
      onSelectReaction = { emoji -> viewModel.toggleReaction(targetMsg, emoji) },
      onReply = { replyTarget = targetMsg },
      onCopy = {
        clipboard.setText(AnnotatedString(targetMsg.text))
        scope.launch { snackbarHostState.showSnackbar(copiedLabel) }
      },
      onDeleteForMe = { viewModel.deleteMessageForMe(targetMsg.messageId, peerAddress) },
      onDeleteForEveryone = {
        viewModel.deleteMessageForEveryone(targetMsg.messageId, peerAddress)
      },
      onDismiss = { actionTarget = null },
    )
  }

  if (showRenameDialog) {
    RenamePeerDialog(
      initialValue = peer?.customAlias ?: resolvedName,
      onDismiss = { showRenameDialog = false },
      onConfirm = { newAlias ->
        viewModel.renamePeer(peerAddress, newAlias)
        showRenameDialog = false
      },
    )
  }

  previewImageBase64?.let { base64 ->
    val bmp = remember(base64) { ImageCompressor.decodeBase64ToBitmap(base64) }
    Dialog(onDismissRequest = { previewImageBase64 = null }) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
      ) {
        Box(modifier = Modifier.padding(12.dp)) {
          if (bmp != null) {
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = stringResource(R.string.chat_photo_label),
              modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)),
              contentScale = ContentScale.Fit,
            )
          }
          IconButton(
            onClick = { previewImageBase64 = null },
            modifier =
              Modifier.align(Alignment.TopEnd)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = stringResource(R.string.cancel),
              tint = Color.White,
            )
          }
        }
      }
    }
  }

  if (showAiTools) {
    val transcript =
      messages
        .filter {
          it.senderRole != MessageSender.SYSTEM.name &&
            !it.deletedForEveryone &&
            it.text.isNotBlank()
        }
        .takeLast(12)
        .joinToString("\n") { msg ->
          val speaker = if (msg.senderRole == MessageSender.ME.name) "أنا" else resolvedName
          "$speaker: ${msg.text}"
        }
    ChatAiToolsSheet(
      aiViewModel = aiViewModel,
      recentTranscript = transcript,
      currentDraft = composerText,
      onApplyDraft = { draft ->
        composerText = draft
        viewModel.onComposerTextChanged(draft)
      },
      onDismiss = { showAiTools = false },
    )
  }
}

@Composable
private fun SystemMessagePill(text: String) {
  Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Surface(
      shape = RoundedCornerShape(99.dp),
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Default.BluetoothConnected,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(13.dp),
        )
        Text(
          text = text,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatMessageBubble(
  message: ChatMessageEntity,
  playbackState: VoicePlaybackState,
  onRetry: () -> Unit,
  onImageClick: (String) -> Unit,
  onOpenFile: () -> Unit,
  onTogglePlayVoice: () -> Unit,
  onLongPress: () -> Unit,
  onReactionClick: (String) -> Unit,
) {
  val isMe = message.senderRole == MessageSender.ME.name
  val bubbleShape =
    if (isMe) {
      RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
      RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }
  val containerColor =
    when {
      message.deletedForEveryone -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
      isMe -> MaterialTheme.colorScheme.primary
      else -> MaterialTheme.colorScheme.surface
    }
  val contentColor =
    when {
      message.deletedForEveryone -> MaterialTheme.colorScheme.onSurfaceVariant
      isMe -> MaterialTheme.colorScheme.onPrimary
      else -> MaterialTheme.colorScheme.onSurface
    }

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = if (isMe) Arrangement.Start else Arrangement.End,
    ) {
      Surface(
        shape = bubbleShape,
        color = containerColor,
        tonalElevation = if (isMe) 0.dp else 1.dp,
        modifier =
          Modifier.widthIn(max = 305.dp)
            .clip(bubbleShape)
            .then(
              if (!isMe || message.deletedForEveryone) {
                Modifier.border(
                  width = 1.dp,
                  color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                  shape = bubbleShape,
                )
              } else Modifier
            )
            .combinedClickable(
              onClick = {
                val b64 = message.imageBase64
                if (!message.deletedForEveryone && b64 != null) {
                  onImageClick(b64)
                }
              },
              onLongClick = onLongPress,
            )
            .testTag("bt_msg_${message.messageId}"),
      ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
          if (message.deletedForEveryone) {
            DeletedMessageRowContent(contentColor = contentColor)
          } else {
            val quoted = message.replyToText
            if (!quoted.isNullOrBlank()) {
              QuotedReplyInBubble(
                senderName = message.replyToSender?.ifBlank { "رسالة" } ?: "رسالة",
                snippet = quoted,
                isMe = isMe,
              )
            }

            if (message.messageType == "FILE" && !message.mediaBase64.isNullOrBlank()) {
              FileAttachmentCard(
                fileName = message.fileName.orEmpty(),
                fileMimeType = message.fileMimeType.orEmpty(),
                fileSizeBytes = message.fileSizeBytes,
                isMe = isMe,
                onClick = onOpenFile,
              )
              if (message.text.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
              }
            }

            if (message.messageType == "VOICE" && !message.mediaBase64.isNullOrBlank()) {
              VoiceNoteBubble(
                messageId = message.messageId,
                durationMs = message.audioDurationMs,
                isMe = isMe,
                playbackState = playbackState,
                onTogglePlay = onTogglePlayVoice,
              )
            }

            val base64 = message.imageBase64
            if (base64 != null) {
              val bitmap = remember(base64) { ImageCompressor.decodeBase64ToBitmap(base64) }
              if (bitmap != null) {
                Image(
                  bitmap = bitmap.asImageBitmap(),
                  contentDescription = stringResource(R.string.chat_photo_label),
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(170.dp)
                      .clip(RoundedCornerShape(12.dp)),
                  contentScale = ContentScale.Crop,
                )
                if (message.text.isNotBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                }
              }
            }

            if (message.text.isNotBlank()) {
              Text(
                text = message.text,
                style = MaterialTheme.typography.bodyLarge,
                color = contentColor,
              )
            }
          }

          Spacer(modifier = Modifier.height(4.dp))

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Text(
              text = formatTimestamp(message.timestamp),
              style = MaterialTheme.typography.labelSmall,
              color = contentColor.copy(alpha = 0.72f),
            )
            if (isMe && !message.deletedForEveryone) {
              when (message.status) {
                MessageStatus.SENDING.name ->
                  Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.72f),
                    modifier = Modifier.size(13.dp),
                  )
                MessageStatus.SENT.name ->
                  Icon(
                    imageVector = Icons.Default.Done,
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp),
                  )
                MessageStatus.DELIVERED.name ->
                  Icon(
                    imageVector = Icons.Default.DoneAll,
                    contentDescription = null,
                    tint = Color(0xFF67E8F9),
                    modifier = Modifier.size(14.dp),
                  )
                MessageStatus.FAILED.name ->
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onRetry),
                  ) {
                    Icon(
                      imageVector = Icons.Default.ErrorOutline,
                      contentDescription = stringResource(R.string.retry_send),
                      tint = Color(0xFFFCA5A5),
                      modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                      text = stringResource(R.string.retry_send),
                      style = MaterialTheme.typography.labelSmall,
                      color = Color(0xFFFCA5A5),
                    )
                  }
              }
            }
          }
        }
      }
    }

    val reaction = message.reactionEmoji
    if (!message.deletedForEveryone && !reaction.isNullOrBlank()) {
      ReactionBadgesRow(
        reactions = listOf(reaction),
        isMe = isMe,
        onReactionClick = onReactionClick,
      )
    }
  }
}

@Composable
private fun TypingBubble() {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      modifier =
        Modifier.border(
          1.dp,
          MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
          RoundedCornerShape(16.dp),
        ),
    ) {
      Text(
        text = stringResource(R.string.status_typing),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
      )
    }
  }
}

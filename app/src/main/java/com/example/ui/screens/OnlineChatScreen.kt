package com.example.ui.screens

import android.Manifest
import android.app.Application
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import com.example.bluetooth.ImageCompressor
import com.example.firebase.OnlineMessage
import com.example.media.MediaAttachmentHelper
import com.example.media.VoiceNoteManager
import com.example.media.VoicePlaybackState
import com.example.ui.CloudUiState
import com.example.ui.WaslaAiViewModel
import com.example.ui.WaslaCloudViewModel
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
import kotlin.math.abs
import kotlinx.coroutines.launch

private fun onlineMessagePreviewSnippet(msg: OnlineMessage): String =
  msg.text.ifBlank {
    when (msg.messageType) {
      "IMAGE" -> "📷 صورة"
      "FILE" -> "📎 ${msg.fileName.ifBlank { "ملف" }}"
      "VOICE" -> "🎤 رسالة صوتية"
      else -> ""
    }
  }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineChatScreen(
  chatId: String,
  initialPeerName: String,
  viewModel: WaslaCloudViewModel,
  aiViewModel: WaslaAiViewModel,
  onNavigateBack: () -> Unit,
  onOpenPeerProfile: (peerUid: String, peerName: String, waslaId: String) -> Unit,
  onStartCall: (peerUid: String, peerName: String, callType: String) -> Unit = { _, _, _ -> },
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val context = LocalContext.current
  val app = context.applicationContext as Application
  val voiceManager = remember { VoiceNoteManager(context) }

  DisposableEffect(Unit) {
    onDispose { voiceManager.release() }
  }

  val chatFlow = remember(chatId) { viewModel.observeChat(chatId) }
  val messagesFlow = remember(chatId) { viewModel.observeMessages(chatId) }
  val chatState by chatFlow.collectAsStateWithLifecycle()
  val messagesState by messagesFlow.collectAsStateWithLifecycle()
  val friendsState by viewModel.friendsState.collectAsStateWithLifecycle()
  val actionError by viewModel.actionError.collectAsStateWithLifecycle()
  val recordingState by voiceManager.recordingState.collectAsStateWithLifecycle()
  val playbackState by voiceManager.playbackState.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  val clipboard = LocalClipboardManager.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()

  var inputText by remember { mutableStateOf("") }
  var showAiTools by remember { mutableStateOf(false) }
  var previewImageBase64 by remember { mutableStateOf<String?>(null) }
  var replyTarget by remember { mutableStateOf<OnlineMessage?>(null) }
  var actionTarget by remember { mutableStateOf<Pair<OnlineMessage, Boolean>?>(null) }
  var pendingCallType by remember { mutableStateOf<String?>(null) }

  val chatRoom = (chatState as? CloudUiState.Success)?.data
  val peerUid = chatRoom?.peerIdFor(viewModel.currentUserId).orEmpty()
  val savedFriend =
    (friendsState as? CloudUiState.Success)?.data?.firstOrNull {
      it.chatId == chatId || (peerUid.isNotBlank() && it.friendUid == peerUid)
    }
  val resolvedPeerUid = peerUid.ifBlank { savedFriend?.friendUid.orEmpty() }
  val peerName =
    savedFriend?.effectiveDisplayName()?.ifBlank { null }
      ?: chatRoom?.peerNameFor(viewModel.currentUserId)
      ?: initialPeerName
  val peerWaslaId = savedFriend?.friendWaslaId.orEmpty()
  val participantIds = chatRoom?.participantIds ?: emptyList()

  val micPermNeededMsg = stringResource(R.string.voice_permission_needed)
  val callPermNeededMsg = stringResource(R.string.call_permissions_needed)

  val photoPicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
      onResult = { uri: Uri? ->
        if (uri != null && participantIds.size == 2) {
          viewModel.sendImageMessage(
            app = app,
            chatId = chatId,
            participantIds = participantIds,
            imageUri = uri,
            replyTo = replyTarget,
          )
          replyTarget = null
        }
      },
    )

  val openDocumentLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
      onResult = { uri: Uri? ->
        if (uri != null && participantIds.size == 2) {
          viewModel.sendFileMessage(
            app = app,
            chatId = chatId,
            participantIds = participantIds,
            fileUri = uri,
            replyTo = replyTarget,
          )
          replyTarget = null
        }
      },
    )

  val finishAndSendVoice = {
    scope.launch {
      val payload = voiceManager.stopAndEncode()
      if (payload != null && participantIds.size == 2) {
        viewModel.sendVoiceMessage(
          chatId = chatId,
          participantIds = participantIds,
          payload = payload,
          replyTo = replyTarget,
        )
        replyTarget = null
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

  val callPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions(),
      onResult = { grants ->
        val callType = pendingCallType
        pendingCallType = null
        if (callType != null) {
          val audioGranted = grants[Manifest.permission.RECORD_AUDIO] == true
          val cameraGranted =
            callType != "VIDEO" || grants[Manifest.permission.CAMERA] == true
          if (audioGranted && cameraGranted && resolvedPeerUid.isNotBlank()) {
            onStartCall(resolvedPeerUid, peerName, callType)
          } else {
            scope.launch { snackbarHostState.showSnackbar(callPermNeededMsg) }
          }
        }
      },
    )

  val initiateCallWithPermissions = { callType: String ->
    if (resolvedPeerUid.isNotBlank()) {
      val needed =
        if (callType == "VIDEO") {
          arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
          arrayOf(Manifest.permission.RECORD_AUDIO)
        }
      val allGranted =
        needed.all {
          ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
      if (allGranted) {
        onStartCall(resolvedPeerUid, peerName, callType)
      } else {
        pendingCallType = callType
        callPermissionLauncher.launch(needed)
      }
    }
  }

  LaunchedEffect(actionError) {
    val err = actionError
    if (err != null) {
      snackbarHostState.showSnackbar(err)
      viewModel.clearActionError()
    }
  }

  val messages = (messagesState as? CloudUiState.Success)?.data ?: emptyList()
  LaunchedEffect(messages.size) {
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
            modifier = Modifier.testTag("online_chat_back"),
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
              Modifier.clip(RoundedCornerShape(12.dp))
                .clickable(enabled = resolvedPeerUid.isNotBlank()) {
                  onOpenPeerProfile(resolvedPeerUid, peerName, peerWaslaId)
                }
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("online_chat_peer_header"),
          ) {
            PeerAvatar(
              name = peerName,
              colorIndex = abs(chatId.hashCode()) % 6,
              isConnected = true,
              size = 40.dp,
            )
            Column {
              Text(
                text = peerName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = stringResource(R.string.online_badge),
                style = MaterialTheme.typography.bodySmall,
                color = SignalEmerald,
              )
            }
          }
        },
        actions = {
          IconButton(
            onClick = { initiateCallWithPermissions("AUDIO") },
            enabled = resolvedPeerUid.isNotBlank(),
            modifier = Modifier.testTag("online_voice_call_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.Call,
              contentDescription = stringResource(R.string.call_voice_cd),
              tint =
                if (resolvedPeerUid.isNotBlank()) SignalEmerald
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            )
          }
          IconButton(
            onClick = { initiateCallWithPermissions("VIDEO") },
            enabled = resolvedPeerUid.isNotBlank(),
            modifier = Modifier.testTag("online_video_call_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.Videocam,
              contentDescription = stringResource(R.string.call_video_cd),
              tint =
                if (resolvedPeerUid.isNotBlank()) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            )
          }
          IconButton(
            onClick = { showAiTools = true },
            modifier = Modifier.testTag("online_chat_ai_tools_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.AutoAwesome,
              contentDescription = stringResource(R.string.ai_tools_title),
              tint = MaterialTheme.colorScheme.primary,
            )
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
          AnimatedVisibility(visible = replyTarget != null) {
            replyTarget?.let { target ->
              ReplyPreviewBanner(
                senderName =
                  if (target.senderId == viewModel.currentUserId) "أنا"
                  else target.senderName.ifBlank { peerName },
                snippet = onlineMessagePreviewSnippet(target),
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
            val ready = participantIds.size == 2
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
                enabled = ready,
                modifier = Modifier.size(48.dp).testTag("online_attach_photo_btn"),
              ) {
                Icon(
                  imageVector = Icons.Default.PhotoLibrary,
                  contentDescription = stringResource(R.string.attach_photo),
                  tint =
                    if (ready) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                )
              }

              IconButton(
                onClick = { openDocumentLauncher.launch(arrayOf("*/*")) },
                enabled = ready,
                modifier = Modifier.size(48.dp).testTag("online_attach_file_btn"),
              ) {
                Icon(
                  imageVector = Icons.Default.AttachFile,
                  contentDescription = stringResource(R.string.attach_file),
                  tint =
                    if (ready) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                )
              }

              OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text(stringResource(R.string.online_chat_placeholder)) },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f).testTag("online_message_input"),
              )

              if (inputText.isNotBlank()) {
                FilledIconButton(
                  onClick = {
                    val payload = inputText.trim()
                    if (payload.isNotEmpty() && ready) {
                      viewModel.sendMessage(
                        chatId = chatId,
                        participantIds = participantIds,
                        text = payload,
                        replyTo = replyTarget,
                      )
                      inputText = ""
                      replyTarget = null
                    }
                  },
                  enabled = ready,
                  modifier = Modifier.size(48.dp).testTag("online_send_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.send_message),
                  )
                }
              } else {
                FilledIconButton(
                  onClick = { startVoiceRecording() },
                  enabled = ready,
                  modifier = Modifier.size(48.dp).testTag("online_voice_record_btn"),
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
      contentAlignment = Alignment.Center,
    ) {
      when (val state = messagesState) {
        CloudUiState.Loading -> CircularProgressIndicator()
        is CloudUiState.Error -> {
          Text(
            text = state.message,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(24.dp),
          )
        }
        is CloudUiState.Success -> {
          if (state.data.isEmpty()) {
            Text(
              text = stringResource(R.string.no_messages_yet),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            LazyColumn(
              state = listState,
              modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              item(key = "hint_header") {
                Text(
                  text = stringResource(R.string.msg_long_press_hint),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                  textAlign = TextAlign.Center,
                  modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                )
              }
              itemsIndexed(state.data, key = { _, msg -> msg.id }) { index, msg ->
                val isLatest = index == state.data.lastIndex
                OnlineMessageBubble(
                  message = msg,
                  isMe = msg.senderId == viewModel.currentUserId,
                  playbackState = playbackState,
                  onImageClick = { base64 -> previewImageBase64 = base64 },
                  onOpenFile = {
                    if (msg.mediaBase64.isNotBlank()) {
                      scope.launch {
                        MediaAttachmentHelper.openBase64File(
                          context = context,
                          base64 = msg.mediaBase64,
                          fileName = msg.fileName.ifBlank { "attachment" },
                          mimeType = msg.fileMimeType.ifBlank { "*/*" },
                        )
                      }
                    }
                  },
                  onTogglePlayVoice = {
                    if (msg.mediaBase64.isNotBlank()) {
                      voiceManager.togglePlayPause(
                        messageId = msg.id,
                        base64 = msg.mediaBase64,
                        fallbackDurationMs = msg.audioDurationMs,
                      )
                    }
                  },
                  onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    actionTarget = msg to isLatest
                  },
                  onReactionClick = { emoji ->
                    viewModel.toggleReaction(chatId, msg, emoji)
                  },
                )
              }
            }
          }
        }
      }
    }
  }

  actionTarget?.let { (targetMsg, isLatest) ->
    val isMine = targetMsg.senderId == viewModel.currentUserId
    val copiedLabel = stringResource(R.string.msg_action_copied)
    MessageActionsSheet(
      messagePreview = onlineMessagePreviewSnippet(targetMsg),
      isMine = isMine,
      isDeletedForEveryone = targetMsg.deletedForEveryone,
      selectedEmoji = targetMsg.reactions[viewModel.currentUserId],
      canCopy = targetMsg.text.isNotBlank(),
      onSelectReaction = { emoji -> viewModel.toggleReaction(chatId, targetMsg, emoji) },
      onReply = { replyTarget = targetMsg },
      onCopy = {
        clipboard.setText(AnnotatedString(targetMsg.text))
        scope.launch { snackbarHostState.showSnackbar(copiedLabel) }
      },
      onDeleteForMe = { viewModel.deleteMessageForMe(chatId, targetMsg.id) },
      onDeleteForEveryone = {
        viewModel.deleteMessageForEveryone(chatId, targetMsg.id, isLatestMessage = isLatest)
      },
      onDismiss = { actionTarget = null },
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
        .filter { !it.deletedForEveryone && it.text.isNotBlank() }
        .takeLast(12)
        .joinToString("\n") { "${it.senderName}: ${it.text}" }
    ChatAiToolsSheet(
      aiViewModel = aiViewModel,
      recentTranscript = transcript,
      currentDraft = inputText,
      onApplyDraft = { inputText = it },
      onDismiss = { showAiTools = false },
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OnlineMessageBubble(
  message: OnlineMessage,
  isMe: Boolean,
  playbackState: VoicePlaybackState,
  onImageClick: (String) -> Unit,
  onOpenFile: () -> Unit,
  onTogglePlayVoice: () -> Unit,
  onLongPress: () -> Unit,
  onReactionClick: (String) -> Unit,
) {
  val shape =
    if (isMe) {
      RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
      RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }
  val bg =
    when {
      message.deletedForEveryone -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
      isMe -> MaterialTheme.colorScheme.primary
      else -> MaterialTheme.colorScheme.surface
    }
  val fg =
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
        shape = shape,
        color = bg,
        tonalElevation = if (isMe) 0.dp else 1.dp,
        modifier =
          Modifier.widthIn(max = 305.dp)
            .clip(shape)
            .then(
              if (!isMe || message.deletedForEveryone) {
                Modifier.border(
                  1.dp,
                  MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                  shape,
                )
              } else Modifier
            )
            .combinedClickable(
              onClick = {
                if (!message.deletedForEveryone && message.imageBase64.isNotBlank()) {
                  onImageClick(message.imageBase64)
                }
              },
              onLongClick = onLongPress,
            )
            .testTag("online_msg_${message.id}"),
      ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
          if (message.deletedForEveryone) {
            DeletedMessageRowContent(contentColor = fg)
          } else {
            if (message.replyToText.isNotBlank()) {
              QuotedReplyInBubble(
                senderName = message.replyToSender.ifBlank { "رسالة" },
                snippet = message.replyToText,
                isMe = isMe,
              )
            }

            if (message.messageType == "FILE" && message.mediaBase64.isNotBlank()) {
              FileAttachmentCard(
                fileName = message.fileName,
                fileMimeType = message.fileMimeType,
                fileSizeBytes = message.fileSizeBytes,
                isMe = isMe,
                onClick = onOpenFile,
              )
              if (message.text.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
              }
            }

            if (message.messageType == "VOICE" && message.mediaBase64.isNotBlank()) {
              VoiceNoteBubble(
                messageId = message.id,
                durationMs = message.audioDurationMs,
                isMe = isMe,
                playbackState = playbackState,
                onTogglePlay = onTogglePlayVoice,
              )
            }

            if (message.imageBase64.isNotBlank()) {
              val bmp = remember(message.imageBase64) {
                ImageCompressor.decodeBase64ToBitmap(message.imageBase64)
              }
              if (bmp != null) {
                Image(
                  bitmap = bmp.asImageBitmap(),
                  contentDescription = stringResource(R.string.chat_photo_label),
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(175.dp)
                      .clip(RoundedCornerShape(12.dp)),
                  contentScale = ContentScale.Crop,
                )
                if (message.text.isNotBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                }
              }
            }

            if (message.text.isNotBlank()) {
              Text(text = message.text, style = MaterialTheme.typography.bodyLarge, color = fg)
            }
          }
          Spacer(modifier = Modifier.height(4.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            val millis = message.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            Text(
              text = formatTimestamp(millis),
              style = MaterialTheme.typography.labelSmall,
              color = fg.copy(alpha = 0.72f),
            )
            if (isMe && !message.deletedForEveryone) {
              Icon(
                imageVector = Icons.Default.DoneAll,
                contentDescription = null,
                tint = Color(0xFF67E8F9),
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }
      }
    }

    if (!message.deletedForEveryone && message.reactions.isNotEmpty()) {
      ReactionBadgesRow(
        reactions = message.reactions.values.toList(),
        isMe = isMe,
        onReactionClick = onReactionClick,
      )
    }
  }
}

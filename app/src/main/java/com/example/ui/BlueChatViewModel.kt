package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.bluetooth.BluetoothChatEngine
import com.example.bluetooth.BluetoothEngineState
import com.example.bluetooth.ConnectionState
import com.example.bluetooth.ImageCompressor
import com.example.data.local.AppDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatRepository
import com.example.data.local.PeerDeviceEntity
import com.example.data.local.UserPreferencesRepository
import com.example.firebase.WaslaThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
  val engineState: BluetoothEngineState = BluetoothEngineState(),
  val conversations: List<PeerDeviceEntity> = emptyList(),
  val nickname: String = "",
  val autoListen: Boolean = true,
  val themeMode: WaslaThemeMode = WaslaThemeMode.LIGHT,
)

class BlueChatViewModel @JvmOverloads constructor(application: Application) :
  AndroidViewModel(application) {
  private val database = AppDatabase.getInstance(application)
  private val chatRepository = ChatRepository(database.chatDao())
  private val preferencesRepository = UserPreferencesRepository(application)
  private val bluetoothEngine =
    BluetoothChatEngine(application, chatRepository, preferencesRepository)

  val uiState: StateFlow<MainUiState> =
    combine(
        bluetoothEngine.state,
        chatRepository.conversations,
        preferencesRepository.nickname,
        preferencesRepository.autoListen,
        preferencesRepository.themeMode,
      ) { engine, conversations, nickname, autoListen, themeMode ->
        MainUiState(
          engineState = engine,
          conversations = conversations,
          nickname = nickname,
          autoListen = autoListen,
          themeMode = themeMode,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(),
      )

  private var typingDebounceJob: Job? = null

  fun observePeer(address: String): Flow<PeerDeviceEntity?> = chatRepository.observePeer(address)

  fun observeMessages(address: String): Flow<List<ChatMessageEntity>> =
    chatRepository.observeMessages(address)

  fun setViewingPeer(address: String?) {
    bluetoothEngine.activeViewingPeerAddress = address
    if (address != null) {
      viewModelScope.launch { chatRepository.markPeerRead(address) }
    }
  }

  fun refreshBluetoothState() {
    bluetoothEngine.refreshState()
  }

  fun startScan() {
    bluetoothEngine.startScan()
  }

  fun stopScan() {
    bluetoothEngine.stopScan()
  }

  fun setListening(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setAutoListen(enabled)
      if (enabled) {
        bluetoothEngine.startListening()
      } else {
        bluetoothEngine.stopListening()
      }
    }
  }

  fun connectToDevice(address: String, fallbackName: String? = null) {
    bluetoothEngine.connectToDevice(address, fallbackName)
  }

  fun disconnect() {
    bluetoothEngine.disconnect()
  }

  fun sendMessage(
    peerAddress: String,
    peerName: String,
    text: String,
    replyTo: ChatMessageEntity? = null,
    resolvedPeerName: String = peerName,
  ) {
    typingDebounceJob?.cancel()
    bluetoothEngine.sendTyping(false)
    val replySender =
      when {
        replyTo == null -> null
        replyTo.senderRole == com.example.data.local.MessageSender.ME.name -> "أنا"
        else -> resolvedPeerName
      }
    val replySnippet =
      when {
        replyTo == null -> null
        replyTo.text.isNotBlank() -> replyTo.text.take(120)
        replyTo.messageType == "VOICE" -> "🎤 رسالة صوتية"
        replyTo.messageType == "FILE" -> "📎 ${replyTo.fileName ?: "ملف"}"
        replyTo.imageBase64 != null -> "📷 صورة"
        else -> null
      }
    viewModelScope.launch {
      bluetoothEngine.sendMessage(
        peerAddress = peerAddress,
        peerName = peerName,
        text = text,
        replyToId = replyTo?.messageId,
        replyToSender = replySender,
        replyToText = replySnippet,
      )
    }
  }

  fun deleteMessageForMe(messageId: String, peerAddress: String) {
    viewModelScope.launch { chatRepository.deleteMessageForMe(messageId, peerAddress) }
  }

  fun deleteMessageForEveryone(messageId: String, peerAddress: String) {
    viewModelScope.launch { bluetoothEngine.deleteMessageForEveryone(messageId, peerAddress) }
  }

  fun toggleReaction(message: ChatMessageEntity, emoji: String) {
    if (message.deletedForEveryone) return
    val next = if (message.reactionEmoji == emoji) null else emoji
    viewModelScope.launch { bluetoothEngine.sendReaction(message.messageId, next) }
  }

  fun sendImage(peerAddress: String, peerName: String, imageUri: Uri, caption: String = "") {
    viewModelScope.launch {
      val base64 = ImageCompressor.uriToCompressedBase64(getApplication(), imageUri)
      if (base64 != null) {
        bluetoothEngine.sendMessage(
          peerAddress = peerAddress,
          peerName = peerName,
          text = caption,
          imageBase64 = base64,
          messageType = "IMAGE",
        )
      }
    }
  }

  fun sendFile(
    peerAddress: String,
    peerName: String,
    fileUri: Uri,
    onResultMessage: (String) -> Unit = {},
  ) {
    viewModelScope.launch {
      when (val res = com.example.media.MediaAttachmentHelper.readFileAttachment(getApplication(), fileUri)) {
        is com.example.media.FileReadResult.Success -> {
          val p = res.payload
          bluetoothEngine.sendMessage(
            peerAddress = peerAddress,
            peerName = peerName,
            text = "",
            messageType = "FILE",
            fileName = p.fileName,
            fileMimeType = p.mimeType,
            fileSizeBytes = p.sizeBytes,
            mediaBase64 = p.base64,
          )
        }
        is com.example.media.FileReadResult.TooLarge -> {
          onResultMessage("حجم الملف يتجاوز الحد المسموح للإرسال المباشر (420 KB)")
        }
        com.example.media.FileReadResult.Failed -> {
          onResultMessage("تعذّر قراءة الملف المختار")
        }
      }
    }
  }

  fun sendVoiceNote(
    peerAddress: String,
    peerName: String,
    payload: com.example.media.VoiceNotePayload,
  ) {
    viewModelScope.launch {
      bluetoothEngine.sendMessage(
        peerAddress = peerAddress,
        peerName = peerName,
        text = "",
        messageType = "VOICE",
        fileName = "voice_${System.currentTimeMillis()}.m4a",
        fileMimeType = "audio/mp4",
        fileSizeBytes = payload.sizeBytes,
        mediaBase64 = payload.base64,
        audioDurationMs = payload.durationMs,
      )
    }
  }

  fun retryMessage(messageId: String) {
    viewModelScope.launch { bluetoothEngine.retryMessage(messageId) }
  }

  fun onComposerTextChanged(text: String) {
    if (uiState.value.engineState.connectionState !is ConnectionState.Connected) return
    typingDebounceJob?.cancel()
    if (text.isNotEmpty()) {
      bluetoothEngine.sendTyping(true)
      typingDebounceJob =
        viewModelScope.launch {
          delay(2500)
          bluetoothEngine.sendTyping(false)
        }
    } else {
      bluetoothEngine.sendTyping(false)
    }
  }

  fun renamePeer(address: String, alias: String?) {
    viewModelScope.launch { chatRepository.renamePeer(address, alias) }
  }

  fun deletePeer(address: String) {
    viewModelScope.launch {
      val currentConn = uiState.value.engineState.connectionState
      if (currentConn is ConnectionState.Connected && currentConn.address == address) {
        bluetoothEngine.disconnect()
      }
      chatRepository.deletePeer(address)
    }
  }

  fun clearAllChats() {
    viewModelScope.launch {
      bluetoothEngine.disconnect()
      chatRepository.deleteAllChats()
    }
  }

  fun setNickname(name: String) {
    viewModelScope.launch { preferencesRepository.setNickname(name) }
  }

  fun clearError() {
    bluetoothEngine.clearError()
  }

  override fun onCleared() {
    super.onCleared()
    bluetoothEngine.release()
  }
}

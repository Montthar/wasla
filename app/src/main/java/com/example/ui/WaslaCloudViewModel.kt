package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bluetooth.ImageCompressor
import com.example.data.local.UserPreferencesRepository
import com.example.firebase.FriendRecord
import com.example.firebase.OnlineChat
import com.example.firebase.OnlineMessage
import com.example.firebase.SavedWaslaBot
import com.example.firebase.UserCard
import com.example.firebase.UserProfile
import com.example.firebase.WaslaBot
import com.example.firebase.WaslaDirectoryEntry
import com.example.firebase.WaslaFirestoreRepository
import com.example.firebase.WaslaStatus
import com.example.firebase.WaslaThemeMode
import com.example.media.FileReadResult
import com.example.media.MediaAttachmentHelper
import com.example.media.VoiceNotePayload
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
  data object Loading : CloudUiState<Nothing>

  data class Success<T>(val data: T) : CloudUiState<T>

  data class Error(val message: String) : CloudUiState<Nothing>
}

sealed interface FriendSearchState {
  data object Idle : FriendSearchState

  data object Searching : FriendSearchState

  data class Results(val entries: List<WaslaDirectoryEntry>) : FriendSearchState

  data object NotFound : FriendSearchState

  data class Error(val message: String) : FriendSearchState
}

sealed interface PeerProfileUiState {
  data object Loading : PeerProfileUiState

  data class Ready(val card: UserCard?) : PeerProfileUiState

  data class Error(val message: String) : PeerProfileUiState
}

sealed interface CloudSyncUiState {
  data object Idle : CloudSyncUiState

  data object Syncing : CloudSyncUiState

  data class Synced(val chatCount: Int, val messageCount: Int, val syncedAtMs: Long) :
    CloudSyncUiState

  data class OfflineFallback(val detail: String) : CloudSyncUiState
}

sealed interface BotSearchState {
  data object Idle : BotSearchState

  data object Searching : BotSearchState

  data class Results(val bots: List<WaslaBot>, val isBrowseAll: Boolean) : BotSearchState

  data object NotFound : BotSearchState

  data class Error(val message: String) : BotSearchState
}

sealed interface BotPublishState {
  data object Idle : BotPublishState

  data object Publishing : BotPublishState

  data class Published(val bot: WaslaBot) : BotPublishState

  data class Error(val message: String) : BotPublishState
}

class WaslaCloudViewModel(
  private val repository: WaslaFirestoreRepository,
  private val preferencesRepository: UserPreferencesRepository,
  val currentUserId: String,
  defaultDisplayName: String,
) : ViewModel() {

  private companion object {
    const val TAG = "WaslaCloudVM"
    const val STOP_TIMEOUT_MS = 5000L
  }

  private val _friendSearchState = MutableStateFlow<FriendSearchState>(FriendSearchState.Idle)
  val friendSearchState: StateFlow<FriendSearchState> = _friendSearchState.asStateFlow()

  private val _peerProfileState = MutableStateFlow<PeerProfileUiState>(PeerProfileUiState.Loading)
  val peerProfileState: StateFlow<PeerProfileUiState> = _peerProfileState.asStateFlow()

  private val _syncState = MutableStateFlow<CloudSyncUiState>(CloudSyncUiState.Idle)
  val syncState: StateFlow<CloudSyncUiState> = _syncState.asStateFlow()

  private val _actionError = MutableStateFlow<String?>(null)
  val actionError: StateFlow<String?> = _actionError.asStateFlow()

  private val _botSearchState = MutableStateFlow<BotSearchState>(BotSearchState.Idle)
  val botSearchState: StateFlow<BotSearchState> = _botSearchState.asStateFlow()

  private val _botPublishState = MutableStateFlow<BotPublishState>(BotPublishState.Idle)
  val botPublishState: StateFlow<BotPublishState> = _botPublishState.asStateFlow()

  private val _selectedBotState = MutableStateFlow<CloudUiState<WaslaBot?>>(CloudUiState.Loading)
  val selectedBotState: StateFlow<CloudUiState<WaslaBot?>> = _selectedBotState.asStateFlow()

  val savedBotsState: StateFlow<CloudUiState<List<SavedWaslaBot>>> =
    repository
      .observeSavedBots(currentUserId)
      .map<List<SavedWaslaBot>, CloudUiState<List<SavedWaslaBot>>> { CloudUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing saved bots", rootError)
        emit(CloudUiState.Error(rootError.localizedMessage ?: "تعذّر تحميل البوتات المحفوظة"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CloudUiState.Loading,
      )

  val userProfileState: StateFlow<CloudUiState<UserProfile?>> =
    repository
      .observeUserProfile(currentUserId)
      .map<UserProfile?, CloudUiState<UserProfile?>> { profile ->
        if (profile != null) {
          preferencesRepository.setThemeMode(WaslaThemeMode.fromRaw(profile.themeMode))
        }
        CloudUiState.Success(profile)
      }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing profile", rootError)
        emit(CloudUiState.Error(rootError.localizedMessage ?: "تعذّر تحميل الملف الشخصي"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CloudUiState.Loading,
      )

  val friendsState: StateFlow<CloudUiState<List<FriendRecord>>> =
    repository
      .observeFriends(currentUserId)
      .map<List<FriendRecord>, CloudUiState<List<FriendRecord>>> { CloudUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing friends", rootError)
        emit(CloudUiState.Error(rootError.localizedMessage ?: "تعذّر تحميل قائمة الأصدقاء"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CloudUiState.Loading,
      )

  val chatsState: StateFlow<CloudUiState<List<OnlineChat>>> =
    repository
      .observeChats(currentUserId)
      .map<List<OnlineChat>, CloudUiState<List<OnlineChat>>> { CloudUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing chats", rootError)
        emit(CloudUiState.Error(rootError.localizedMessage ?: "تعذّر تحميل المحادثات"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CloudUiState.Loading,
      )

  val statusesState: StateFlow<CloudUiState<List<WaslaStatus>>> =
    repository
      .observeStatuses(currentUserId)
      .map<List<WaslaStatus>, CloudUiState<List<WaslaStatus>>> { CloudUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing statuses", rootError)
        emit(CloudUiState.Error(rootError.localizedMessage ?: "تعذّر تحميل الحالات"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CloudUiState.Loading,
      )

  init {
    viewModelScope.launch {
      val result = repository.ensureUserProfile(defaultDisplayName)
      result.onFailure { e -> _actionError.value = e.localizedMessage }
      syncNow()
    }
  }

  fun syncNow() {
    if (_syncState.value is CloudSyncUiState.Syncing) return
    viewModelScope.launch {
      _syncState.value = CloudSyncUiState.Syncing
      repository
        .syncUserCloudData(currentUserId)
        .onSuccess { (chats, msgs) ->
          _syncState.value =
            CloudSyncUiState.Synced(
              chatCount = chats,
              messageCount = msgs,
              syncedAtMs = System.currentTimeMillis(),
            )
        }
        .onFailure {
          _syncState.value =
            CloudSyncUiState.OfflineFallback("الوضع المحلي نشط — ستُزامن الرسائل تلقائياً عند توفر الإنترنت")
        }
    }
  }

  fun observeChat(chatId: String): StateFlow<CloudUiState<OnlineChat?>> =
    repository
      .observeChat(chatId, currentUserId)
      .map<OnlineChat?, CloudUiState<OnlineChat?>> { CloudUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        emit(CloudUiState.Error(rootError.localizedMessage ?: "تعذّر فتح المحادثة"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CloudUiState.Loading,
      )

  fun observeMessages(chatId: String): StateFlow<CloudUiState<List<OnlineMessage>>> =
    repository
      .observeMessages(chatId, currentUserId)
      .map<List<OnlineMessage>, CloudUiState<List<OnlineMessage>>> { CloudUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        emit(CloudUiState.Error(rootError.localizedMessage ?: "تعذّر تحميل الرسائل"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CloudUiState.Loading,
      )

  fun searchNetwork(query: String) {
    viewModelScope.launch {
      _friendSearchState.value = FriendSearchState.Searching
      repository
        .searchNetworkUsers(query)
        .onSuccess { entries ->
          _friendSearchState.value =
            if (entries.isNotEmpty()) FriendSearchState.Results(entries) else FriendSearchState.NotFound
        }
        .onFailure { e ->
          _friendSearchState.value =
            FriendSearchState.Error(e.localizedMessage ?: "تعذّر البحث في الشبكة")
        }
    }
  }

  fun resetFriendSearch() {
    _friendSearchState.value = FriendSearchState.Idle
  }

  fun loadPeerProfile(friendUid: String) {
    viewModelScope.launch {
      _peerProfileState.value = PeerProfileUiState.Loading
      repository
        .fetchPeerLiveCard(friendUid)
        .onSuccess { card -> _peerProfileState.value = PeerProfileUiState.Ready(card) }
        .onFailure { e ->
          _peerProfileState.value =
            PeerProfileUiState.Error(e.localizedMessage ?: "تعذّر جلب بطاقة المستخدم")
        }
    }
  }

  fun addFriendAndOpenChat(
    entry: WaslaDirectoryEntry,
    customAlias: String = "",
    onReady: (chatId: String, name: String) -> Unit,
  ) {
    val profile = (userProfileState.value as? CloudUiState.Success)?.data
    if (profile == null) {
      _actionError.value = "يرجى الانتظار حتى يكتمل تحميل ملفك الشخصي"
      return
    }
    viewModelScope.launch {
      repository
        .addFriendAndOpenChat(profile, entry, customAlias)
        .onSuccess { (chatId, effectiveName) ->
          _friendSearchState.value = FriendSearchState.Idle
          onReady(chatId, effectiveName)
        }
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّرت إضافة الصديق" }
    }
  }

  fun saveFriendToHome(
    entry: WaslaDirectoryEntry,
    customAlias: String = "",
    onSaved: () -> Unit = {},
  ) {
    val profile = (userProfileState.value as? CloudUiState.Success)?.data
    if (profile == null) {
      _actionError.value = "يرجى الانتظار حتى يكتمل تحميل ملفك الشخصي"
      return
    }
    viewModelScope.launch {
      repository
        .addFriendAndOpenChat(profile, entry, customAlias)
        .onSuccess {
          _friendSearchState.value = FriendSearchState.Idle
          onSaved()
        }
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّر حفظ الصديق" }
    }
  }

  fun updateFriendAlias(friendUid: String, customAlias: String) {
    viewModelScope.launch {
      repository
        .updateFriendAlias(currentUserId, friendUid, customAlias)
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّر تحديث التسمية" }
    }
  }

  fun removeFriend(friendUid: String) {
    viewModelScope.launch {
      repository
        .removeFriend(currentUserId, friendUid)
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّرت إزالة الصديق" }
    }
  }

  private fun replySnippetFor(replyTo: OnlineMessage?): String {
    if (replyTo == null) return ""
    return replyTo.text.ifBlank {
      when (replyTo.messageType) {
        "IMAGE" -> "📷 صورة"
        "FILE" -> "📎 ${replyTo.fileName.ifBlank { "ملف" }}"
        "VOICE" -> "🎤 رسالة صوتية"
        else -> ""
      }
    }
  }

  fun sendMessage(
    chatId: String,
    participantIds: List<String>,
    text: String,
    replyTo: OnlineMessage? = null,
  ) {
    val profile = (userProfileState.value as? CloudUiState.Success)?.data
    val senderName = profile?.displayName ?: "مستخدم وصلة"
    viewModelScope.launch {
      repository
        .sendMessage(
          chatId = chatId,
          senderName = senderName,
          participantIds = participantIds,
          text = text,
          replyToId = replyTo?.id.orEmpty(),
          replyToSender = replyTo?.senderName.orEmpty(),
          replyToText = replySnippetFor(replyTo),
        )
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "فشل إرسال الرسالة" }
    }
  }

  fun sendImageMessage(
    app: Application,
    chatId: String,
    participantIds: List<String>,
    imageUri: Uri,
    caption: String = "",
    replyTo: OnlineMessage? = null,
  ) {
    val profile = (userProfileState.value as? CloudUiState.Success)?.data
    val senderName = profile?.displayName ?: "مستخدم وصلة"
    viewModelScope.launch {
      val base64 = ImageCompressor.uriToCompressedBase64(app, imageUri)
      if (base64 == null) {
        _actionError.value = "تعذّرت قراءة أو ضغط الصورة"
        return@launch
      }
      repository
        .sendImageMessage(
          chatId = chatId,
          senderName = senderName,
          participantIds = participantIds,
          imageBase64 = base64,
          caption = caption,
          replyToId = replyTo?.id.orEmpty(),
          replyToSender = replyTo?.senderName.orEmpty(),
          replyToText = replySnippetFor(replyTo),
        )
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "فشل إرسال الصورة" }
    }
  }

  fun sendFileMessage(
    app: Application,
    chatId: String,
    participantIds: List<String>,
    fileUri: Uri,
    replyTo: OnlineMessage? = null,
  ) {
    val profile = (userProfileState.value as? CloudUiState.Success)?.data
    val senderName = profile?.displayName ?: "مستخدم وصلة"
    viewModelScope.launch {
      when (val res = MediaAttachmentHelper.readFileAttachment(app, fileUri)) {
        is FileReadResult.Success -> {
          val p = res.payload
          repository
            .sendFileMessage(
              chatId = chatId,
              senderName = senderName,
              participantIds = participantIds,
              fileName = p.fileName,
              fileMimeType = p.mimeType,
              fileSizeBytes = p.sizeBytes,
              mediaBase64 = p.base64,
              replyToId = replyTo?.id.orEmpty(),
              replyToSender = replyTo?.senderName.orEmpty(),
              replyToText = replySnippetFor(replyTo),
            )
            .onFailure { e -> _actionError.value = e.localizedMessage ?: "فشل إرسال الملف" }
        }
        is FileReadResult.TooLarge -> {
          _actionError.value = "حجم الملف يتجاوز الحد المسموح (420 KB)"
        }
        FileReadResult.Failed -> {
          _actionError.value = "تعذّرت قراءة الملف المختار"
        }
      }
    }
  }

  fun sendVoiceMessage(
    chatId: String,
    participantIds: List<String>,
    payload: VoiceNotePayload,
    replyTo: OnlineMessage? = null,
  ) {
    val profile = (userProfileState.value as? CloudUiState.Success)?.data
    val senderName = profile?.displayName ?: "مستخدم وصلة"
    viewModelScope.launch {
      repository
        .sendVoiceMessage(
          chatId = chatId,
          senderName = senderName,
          participantIds = participantIds,
          mediaBase64 = payload.base64,
          fileSizeBytes = payload.sizeBytes,
          audioDurationMs = payload.durationMs,
          replyToId = replyTo?.id.orEmpty(),
          replyToSender = replyTo?.senderName.orEmpty(),
          replyToText = replySnippetFor(replyTo),
        )
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "فشل إرسال الرسالة الصوتية" }
    }
  }

  private fun currentStatusAudienceUids(): List<String> {
    val friendUids = (friendsState.value as? CloudUiState.Success)?.data?.map { it.friendUid }.orEmpty()
    val chatPeerUids =
      (chatsState.value as? CloudUiState.Success)
        ?.data
        ?.map { it.peerIdFor(currentUserId) }
        .orEmpty()
    return (friendUids + chatPeerUids + currentUserId).filter { it.isNotBlank() }.distinct().take(100)
  }

  fun publishTextStatus(text: String, backgroundColorIndex: Long, onDone: () -> Unit = {}) {
    val profile = (userProfileState.value as? CloudUiState.Success)?.data
    if (profile == null) {
      _actionError.value = "يرجى الانتظار حتى يكتمل تحميل ملفك الشخصي"
      return
    }
    viewModelScope.launch {
      repository
        .publishTextStatus(
          profile = profile,
          text = text,
          backgroundColorIndex = backgroundColorIndex,
          allowedUids = currentStatusAudienceUids(),
        )
        .onSuccess { onDone() }
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّر نشر الحالة" }
    }
  }

  fun publishImageStatus(
    app: Application,
    imageUri: Uri,
    caption: String = "",
    onDone: () -> Unit = {},
  ) {
    val profile = (userProfileState.value as? CloudUiState.Success)?.data
    if (profile == null) {
      _actionError.value = "يرجى الانتظار حتى يكتمل تحميل ملفك الشخصي"
      return
    }
    viewModelScope.launch {
      val base64 = ImageCompressor.uriToCompressedBase64(app, imageUri)
      if (base64 == null) {
        _actionError.value = "تعذّر تجهيز صورة الحالة"
        return@launch
      }
      repository
        .publishImageStatus(
          profile = profile,
          imageBase64 = base64,
          caption = caption,
          allowedUids = currentStatusAudienceUids(),
        )
        .onSuccess { onDone() }
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّر نشر حالة الصورة" }
    }
  }

  fun markStatusViewed(status: WaslaStatus) {
    if (status.id.isBlank() || currentUserId in status.viewedBy) return
    viewModelScope.launch { repository.markStatusViewed(status.id) }
  }

  fun deleteStatus(statusId: String) {
    viewModelScope.launch {
      repository
        .deleteStatus(statusId)
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّر حذف الحالة" }
    }
  }

  fun deleteMessageForMe(chatId: String, messageId: String) {
    viewModelScope.launch {
      repository
        .deleteMessageForMe(chatId, messageId)
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّر حذف الرسالة لديك" }
    }
  }

  fun deleteMessageForEveryone(chatId: String, messageId: String, isLatestMessage: Boolean) {
    viewModelScope.launch {
      repository
        .deleteMessageForEveryone(chatId, messageId, isLatestMessage)
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّر حذف الرسالة لدى الجميع" }
    }
  }

  fun toggleReaction(chatId: String, message: OnlineMessage, emoji: String) {
    if (message.deletedForEveryone) return
    val currentMine = message.reactions[currentUserId]
    viewModelScope.launch {
      repository
        .toggleReaction(chatId, message.id, emoji, currentMine)
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّر تحديث التفاعل" }
    }
  }

  fun updateDisplayName(newName: String) {
    val profile = (userProfileState.value as? CloudUiState.Success)?.data ?: return
    viewModelScope.launch {
      repository
        .updateDisplayName(currentUserId, profile.waslaId, newName)
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "فشل تحديث الاسم" }
    }
  }

  fun setThemeMode(mode: WaslaThemeMode) {
    viewModelScope.launch {
      preferencesRepository.setThemeMode(mode)
      repository.updateThemeMode(currentUserId, mode)
    }
  }

  fun clearActionError() {
    _actionError.value = null
  }

  // ==================== Wasla AI Bots ====================

  fun browseLatestBots() {
    viewModelScope.launch {
      _botSearchState.value = BotSearchState.Searching
      repository
        .browseLatestBots()
        .onSuccess { bots ->
          _botSearchState.value =
            if (bots.isNotEmpty()) BotSearchState.Results(bots, isBrowseAll = true)
            else BotSearchState.NotFound
        }
        .onFailure { e ->
          _botSearchState.value =
            BotSearchState.Error(e.localizedMessage ?: "تعذّر تحميل دليل بوتات وصلة")
        }
    }
  }

  fun searchBots(query: String) {
    val clean = query.trim()
    if (clean.length < 2) {
      browseLatestBots()
      return
    }
    viewModelScope.launch {
      _botSearchState.value = BotSearchState.Searching
      repository
        .searchWaslaBots(clean)
        .onSuccess { bots ->
          _botSearchState.value =
            if (bots.isNotEmpty()) BotSearchState.Results(bots, isBrowseAll = false)
            else BotSearchState.NotFound
        }
        .onFailure { e ->
          _botSearchState.value =
            BotSearchState.Error(e.localizedMessage ?: "تعذّر البحث في بوتات وصلة")
        }
    }
  }

  fun publishBot(
    botName: String,
    customHandle: String,
    category: String,
    shortBio: String,
    systemPrompt: String,
    welcomeMessage: String,
    starterPrompts: List<String>,
    avatarColorIndex: Long = (kotlin.math.abs(botName.hashCode()) % 6).toLong(),
    onPublished: (WaslaBot) -> Unit = {},
  ) {
    val profile = (userProfileState.value as? CloudUiState.Success)?.data
    if (profile == null) {
      _botPublishState.value = BotPublishState.Error("يرجى الانتظار حتى يكتمل تحميل ملفك الشخصي")
      return
    }
    viewModelScope.launch {
      _botPublishState.value = BotPublishState.Publishing
      repository
        .publishWaslaBot(
          creatorProfile = profile,
          botName = botName,
          customHandle = customHandle,
          category = category,
          shortBio = shortBio,
          systemPrompt = systemPrompt,
          welcomeMessage = welcomeMessage,
          starterPrompts = starterPrompts,
          avatarColorIndex = avatarColorIndex,
        )
        .onSuccess { createdBot ->
          _botPublishState.value = BotPublishState.Published(createdBot)
          onPublished(createdBot)
        }
        .onFailure { e ->
          _botPublishState.value =
            BotPublishState.Error(e.localizedMessage ?: "تعذّر نشر البوت في دليل وصلة")
        }
    }
  }

  fun resetBotPublishState() {
    _botPublishState.value = BotPublishState.Idle
  }

  fun saveBotToHome(bot: WaslaBot, onSaved: () -> Unit = {}) {
    viewModelScope.launch {
      repository
        .saveBotToHome(currentUserId, bot)
        .onSuccess { onSaved() }
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّر حفظ البوت" }
    }
  }

  fun removeSavedBot(botId: String) {
    viewModelScope.launch {
      repository
        .removeSavedBot(currentUserId, botId)
        .onFailure { e -> _actionError.value = e.localizedMessage ?: "تعذّرت إزالة البوت" }
    }
  }

  fun loadBotById(botId: String) {
    val cachedSaved =
      (savedBotsState.value as? CloudUiState.Success)
        ?.data
        ?.firstOrNull { it.botId == botId || it.id == botId }
        ?.toWaslaBot()
    if (cachedSaved != null) {
      _selectedBotState.value = CloudUiState.Success(cachedSaved)
    } else {
      _selectedBotState.value = CloudUiState.Loading
    }
    viewModelScope.launch {
      repository
        .getBotById(botId)
        .onSuccess { liveBot ->
          if (liveBot != null) {
            _selectedBotState.value = CloudUiState.Success(liveBot)
          } else if (cachedSaved == null) {
            _selectedBotState.value = CloudUiState.Success(null)
          }
        }
        .onFailure { e ->
          if (cachedSaved == null) {
            _selectedBotState.value =
              CloudUiState.Error(e.localizedMessage ?: "تعذّر تحميل بيانات البوت")
          }
        }
    }
  }
}

package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bluetooth.ImageCompressor
import com.example.firebase.GeneratedBotBlueprint
import com.example.firebase.WaslaAiPersona
import com.example.firebase.WaslaAiRepository
import com.example.firebase.WaslaBot
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AiChatBubble(
  val id: String = UUID.randomUUID().toString(),
  val isUser: Boolean,
  val text: String,
  val attachedImage: Bitmap? = null,
  val personaTitle: String? = null,
  val isStreaming: Boolean = false,
)

data class WaslaAiUiState(
  val selectedPersona: WaslaAiPersona = WaslaAiPersona.GENERAL,
  val pendingImage: Bitmap? = null,
  val messages: List<AiChatBubble> = emptyList(),
  val isGenerating: Boolean = false,
  val errorMessage: String? = null,
)

sealed interface ChatAiToolResult {
  data object Idle : ChatAiToolResult

  data object Loading : ChatAiToolResult

  data class SmartReplies(val replies: List<String>) : ChatAiToolResult

  data class StreamingText(val title: String, val text: String, val isComplete: Boolean) :
    ChatAiToolResult

  data class Error(val message: String) : ChatAiToolResult
}

sealed interface BotStudioUiState {
  data object Idle : BotStudioUiState

  data object Generating : BotStudioUiState

  data class Preview(val blueprint: GeneratedBotBlueprint) : BotStudioUiState

  data class Error(val message: String) : BotStudioUiState
}

data class BotChatUiState(
  val bot: WaslaBot? = null,
  val pendingImage: Bitmap? = null,
  val messages: List<AiChatBubble> = emptyList(),
  val isGenerating: Boolean = false,
  val errorMessage: String? = null,
)

class WaslaAiViewModel(
  private val aiRepository: WaslaAiRepository = WaslaAiRepository()
) : ViewModel() {

  private companion object {
    const val TAG = "WaslaAiVM"
  }

  private val _uiState = MutableStateFlow(WaslaAiUiState())
  val uiState: StateFlow<WaslaAiUiState> = _uiState.asStateFlow()

  private val _chatToolResult = MutableStateFlow<ChatAiToolResult>(ChatAiToolResult.Idle)
  val chatToolResult: StateFlow<ChatAiToolResult> = _chatToolResult.asStateFlow()

  private val _botStudioState = MutableStateFlow<BotStudioUiState>(BotStudioUiState.Idle)
  val botStudioState: StateFlow<BotStudioUiState> = _botStudioState.asStateFlow()

  private val _botChatState = MutableStateFlow(BotChatUiState())
  val botChatState: StateFlow<BotChatUiState> = _botChatState.asStateFlow()

  private val history = mutableListOf<Content>()
  private val botHistory = mutableListOf<Content>()
  private var activeToolJob: Job? = null
  private var activeBotChatJob: Job? = null

  fun selectPersona(persona: WaslaAiPersona) {
    _uiState.update { it.copy(selectedPersona = persona) }
  }

  fun attachImageFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      val bitmap = ImageCompressor.uriToScaledBitmap(context, uri, maxDim = 1024)
      if (bitmap != null) {
        _uiState.update { it.copy(pendingImage = bitmap, errorMessage = null) }
      } else {
        _uiState.update { it.copy(errorMessage = "تعذّر قراءة الصورة المحددة.") }
      }
    }
  }

  fun clearPendingImage() {
    _uiState.update { it.copy(pendingImage = null) }
  }

  fun sendPrompt(rawPrompt: String) {
    val attachedBitmap = _uiState.value.pendingImage
    val prompt =
      rawPrompt.trim().ifEmpty {
        if (attachedBitmap != null) "اشرح محتوى هذه الصورة بالتفصيل وبالعربية." else ""
      }
    if (prompt.isEmpty() || _uiState.value.isGenerating) return

    val persona = _uiState.value.selectedPersona
    val userBubble =
      AiChatBubble(
        isUser = true,
        text = prompt,
        attachedImage = attachedBitmap,
        personaTitle = if (persona != WaslaAiPersona.GENERAL) persona.title else null,
      )
    val assistantId = UUID.randomUUID().toString()
    val placeholderBubble =
      AiChatBubble(id = assistantId, isUser = false, text = "", isStreaming = true)

    _uiState.update {
      it.copy(
        pendingImage = null,
        messages = it.messages + userBubble + placeholderBubble,
        isGenerating = true,
        errorMessage = null,
      )
    }

    viewModelScope.launch {
      try {
        var finalReply = ""
        aiRepository
          .streamChatReply(
            history = history.toList(),
            userMessage = prompt,
            persona = persona,
            imageBitmap = attachedBitmap,
          )
          .collect { partial ->
            finalReply = partial
            _uiState.update { state ->
              state.copy(
                messages =
                  state.messages.map { bubble ->
                    if (bubble.id == assistantId) bubble.copy(text = partial, isStreaming = true)
                    else bubble
                  }
              )
            }
          }

        if (finalReply.isNotBlank()) {
          history.add(
            content("user") {
              if (attachedBitmap != null) image(attachedBitmap)
              text(prompt)
            }
          )
          history.add(content("model") { text(finalReply) })
        }

        _uiState.update { state ->
          state.copy(
            messages =
              state.messages.map { bubble ->
                if (bubble.id == assistantId) bubble.copy(isStreaming = false) else bubble
              },
            isGenerating = false,
          )
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "AI streaming timed out", e)
        removePendingAndSetError(assistantId, "انتهت مهلة الاتصال بالمساعد الذكي. يرجى المحاولة مجدداً.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Firebase AI generation failed", e)
        removePendingAndSetError(
          assistantId,
          e.localizedMessage ?: "تعذّر الاتصال بـ Firebase AI Logic.",
        )
      }
    }
  }

  private fun removePendingAndSetError(assistantId: String, message: String) {
    _uiState.update { state ->
      state.copy(
        messages = state.messages.filterNot { it.id == assistantId && it.text.isBlank() },
        isGenerating = false,
        errorMessage = message,
      )
    }
  }

  fun requestSmartReplies(recentTranscript: String) {
    if (recentTranscript.isBlank()) {
      _chatToolResult.value =
        ChatAiToolResult.Error("أرسل أو استقبل رسالة واحدة على الأقل لاقتراح ردود ذكية.")
      return
    }
    activeToolJob?.cancel()
    activeToolJob =
      viewModelScope.launch {
        _chatToolResult.value = ChatAiToolResult.Loading
        try {
          val replies = aiRepository.generateSmartReplies(recentTranscript)
          _chatToolResult.value = ChatAiToolResult.SmartReplies(replies)
        } catch (e: TimeoutCancellationException) {
          Log.e(TAG, "Smart replies timed out", e)
          _chatToolResult.value =
            ChatAiToolResult.Error("انتهت مهلة اقتراح الردود. حاول مرة أخرى.")
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Smart replies failed", e)
          _chatToolResult.value =
            ChatAiToolResult.Error(e.localizedMessage ?: "تعذّر توليد الردود الذكية.")
        }
      }
  }

  fun requestChatSummary(recentTranscript: String) {
    if (recentTranscript.isBlank()) {
      _chatToolResult.value = ChatAiToolResult.Error("لا توجد رسائل كافية لتلخيصها حالياً.")
      return
    }
    val prompt =
      """
      لخّص هذه المحادثة في 3 إلى 4 نقاط عربية واضحة ومختصرة تبرز أهم القرارات والأسئلة:
      
      $recentTranscript
      """
        .trimIndent()
    streamToolText(title = "ملخّص المحادثة", prompt = prompt)
  }

  fun requestDraftRewrite(draft: String, translateToEnglish: Boolean) {
    val clean = draft.trim()
    if (clean.isEmpty()) {
      _chatToolResult.value =
        ChatAiToolResult.Error("اكتب مسوّدة رسالة أولاً في حقل الإرسال ثم اختر هذه الأداة.")
      return
    }
    val prompt =
      if (translateToEnglish) {
        "ترجم الرسالة التالية إلى الإنجليزية بأسلوب طبيعي وواضح واكتب الترجمة الجاهزة فقط دون مقدمات:\n\n$clean"
      } else {
        "حسّن صياغة الرسالة التالية لتكون أكثر وضوحاً ولطفاً بالعربية واكتب الصياغة الجاهزة فقط دون مقدمات:\n\n$clean"
      }
    val title = if (translateToEnglish) "الترجمة الجاهزة" else "الصياغة المحسّنة"
    streamToolText(title = title, prompt = prompt)
  }

  private fun streamToolText(title: String, prompt: String) {
    activeToolJob?.cancel()
    activeToolJob =
      viewModelScope.launch {
        _chatToolResult.value = ChatAiToolResult.Loading
        try {
          var latest = ""
          aiRepository.streamOneShotAssist(prompt).collect { partial ->
            latest = partial
            _chatToolResult.value =
              ChatAiToolResult.StreamingText(title = title, text = partial, isComplete = false)
          }
          _chatToolResult.value =
            ChatAiToolResult.StreamingText(title = title, text = latest, isComplete = true)
        } catch (e: TimeoutCancellationException) {
          Log.e(TAG, "Chat AI tool timed out", e)
          _chatToolResult.value = ChatAiToolResult.Error("انتهت مهلة التنفيذ. حاول مرة أخرى.")
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Chat AI tool failed", e)
          _chatToolResult.value =
            ChatAiToolResult.Error(e.localizedMessage ?: "تعذّر تشغيل أداة الذكاء الاصطناعي.")
        }
      }
  }

  fun resetChatTool() {
    activeToolJob?.cancel()
    _chatToolResult.value = ChatAiToolResult.Idle
  }

  fun clearChat() {
    history.clear()
    _uiState.update { WaslaAiUiState(selectedPersona = it.selectedPersona) }
  }

  fun clearError() {
    _uiState.update { it.copy(errorMessage = null) }
  }

  // ==================== Bot Studio & Custom Bot Chat ====================

  fun generateBotBlueprintWithAi(ideaPrompt: String, preferredName: String = "") {
    val cleanIdea = ideaPrompt.trim()
    if (cleanIdea.isEmpty()) {
      _botStudioState.value = BotStudioUiState.Error("اكتب فكرة البوت أو دوره أولاً ليصمّمه وصلة AI.")
      return
    }
    viewModelScope.launch {
      _botStudioState.value = BotStudioUiState.Generating
      try {
        val blueprint = aiRepository.generateBotBlueprint(cleanIdea, preferredName)
        _botStudioState.value = BotStudioUiState.Preview(blueprint)
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Bot studio timed out", e)
        _botStudioState.value =
          BotStudioUiState.Error("انتهت مهلة تصميم البوت. حاول مجدداً.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Bot studio generation failed", e)
        _botStudioState.value =
          BotStudioUiState.Error(e.localizedMessage ?: "تعذّر توليد مواصفات البوت بواسطة وصلة AI.")
      }
    }
  }

  fun resetBotStudio() {
    _botStudioState.value = BotStudioUiState.Idle
  }

  fun openBotSession(bot: WaslaBot) {
    val current = _botChatState.value.bot
    if (current?.id == bot.id && _botChatState.value.messages.isNotEmpty()) {
      _botChatState.update { it.copy(bot = bot) }
      return
    }
    activeBotChatJob?.cancel()
    botHistory.clear()
    val welcome =
      bot.welcomeMessage.trim().ifBlank { "أهلاً بك! أنا ${bot.botName}، كيف أساعدك اليوم؟" }
    _botChatState.value =
      BotChatUiState(
        bot = bot,
        messages = listOf(AiChatBubble(isUser = false, text = welcome, isStreaming = false)),
      )
  }

  fun attachBotImageFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      val bitmap = ImageCompressor.uriToScaledBitmap(context, uri, maxDim = 1024)
      if (bitmap != null) {
        _botChatState.update { it.copy(pendingImage = bitmap, errorMessage = null) }
      } else {
        _botChatState.update { it.copy(errorMessage = "تعذّر قراءة الصورة المحددة.") }
      }
    }
  }

  fun clearBotPendingImage() {
    _botChatState.update { it.copy(pendingImage = null) }
  }

  fun sendBotPrompt(rawPrompt: String) {
    val state = _botChatState.value
    val activeBot = state.bot ?: return
    val attachedBitmap = state.pendingImage
    val prompt =
      rawPrompt.trim().ifEmpty {
        if (attachedBitmap != null) "حلّل هذه الصورة وأجبني حسب تخصصك." else ""
      }
    if (prompt.isEmpty() || state.isGenerating) return

    val userBubble = AiChatBubble(isUser = true, text = prompt, attachedImage = attachedBitmap)
    val assistantId = UUID.randomUUID().toString()
    val placeholder = AiChatBubble(id = assistantId, isUser = false, text = "", isStreaming = true)

    _botChatState.update {
      it.copy(
        pendingImage = null,
        messages = it.messages + userBubble + placeholder,
        isGenerating = true,
        errorMessage = null,
      )
    }

    activeBotChatJob?.cancel()
    activeBotChatJob =
      viewModelScope.launch {
        try {
          var finalReply = ""
          aiRepository
            .streamBotReply(
              bot = activeBot,
              history = botHistory.toList(),
              userMessage = prompt,
              imageBitmap = attachedBitmap,
            )
            .collect { partial ->
              finalReply = partial
              _botChatState.update { s ->
                s.copy(
                  messages =
                    s.messages.map { bubble ->
                      if (bubble.id == assistantId) bubble.copy(text = partial, isStreaming = true)
                      else bubble
                    }
                )
              }
            }

          if (finalReply.isNotBlank()) {
            botHistory.add(
              content("user") {
                if (attachedBitmap != null) image(attachedBitmap)
                text(prompt)
              }
            )
            botHistory.add(content("model") { text(finalReply) })
          }

          _botChatState.update { s ->
            s.copy(
              messages =
                s.messages.map { bubble ->
                  if (bubble.id == assistantId) bubble.copy(isStreaming = false) else bubble
                },
              isGenerating = false,
            )
          }
        } catch (e: TimeoutCancellationException) {
          Log.e(TAG, "Bot chat timed out", e)
          removeBotPendingAndSetError(assistantId, "انتهت مهلة الرد من البوت. حاول مجدداً.")
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Bot chat generation failed", e)
          removeBotPendingAndSetError(
            assistantId,
            e.localizedMessage ?: "تعذّر الحصول على رد من البوت.",
          )
        }
      }
  }

  private fun removeBotPendingAndSetError(assistantId: String, message: String) {
    _botChatState.update { s ->
      s.copy(
        messages = s.messages.filterNot { it.id == assistantId && it.text.isBlank() },
        isGenerating = false,
        errorMessage = message,
      )
    }
  }

  fun clearBotChat() {
    val currentBot = _botChatState.value.bot ?: return
    activeBotChatJob?.cancel()
    botHistory.clear()
    val welcome =
      currentBot.welcomeMessage.trim().ifBlank { "أهلاً بك! أنا ${currentBot.botName}، كيف أساعدك اليوم؟" }
    _botChatState.value =
      BotChatUiState(
        bot = currentBot,
        messages = listOf(AiChatBubble(isUser = false, text = welcome, isStreaming = false)),
      )
  }

  fun clearBotError() {
    _botChatState.update { it.copy(errorMessage = null) }
  }
}

package com.example.firebase

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val AI_TAG = "WaslaAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES =
  listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
  )

enum class WaslaAiPersona(
  val title: String,
  val directive: String,
  val quickPrompts: List<String>,
) {
  GENERAL(
    title = "مساعد عام",
    directive = "أجب بإفادة ووضوح وباللغة العربية بأسلوب عملي وودود.",
    quickPrompts =
      listOf(
        "اقترح 3 أفكار لبدء محادثة ودودة مع صديق جديد",
        "اشرح فوائد التواصل عبر البلوتوث عند انقطاع الإنترنت",
        "اكتب نصيحة تقنية سريعة لحماية الخصوصية",
      ),
  ),
  WRITER(
    title = "صياغة الرسائل",
    directive =
      "ساعد المستخدم في صياغة الرسائل والردود الاحترافية أو الودودة مع تقديم خيارات واضحة ومرتبة.",
    quickPrompts =
      listOf(
        "اكتب رسالة تهنئة دافئة بمناسبة نجاح صديق",
        "صُغ رسالة اعتذار مهذبة عن التأخير في الرد",
        "اكتب رسالة ترحيب لصديق جديد على تطبيق وصلة",
      ),
  ),
  TRANSLATOR(
    title = "مترجم فوري",
    directive =
      "قدّم ترجمة دقيقة وطبيعية بين العربية والإنجليزية (أو اللغة المطلوبة) مع توضيح المعنى عند الحاجة.",
    quickPrompts =
      listOf(
        "ترجم للإنجليزية: أهلاً بك في وصلة، يسعدني تواصلك!",
        "ترجم للعربية: Let's stay connected via Bluetooth if Wi-Fi drops.",
        "ترجم للإنجليزية بأسلوب رسمي: سأرسل لك الملفات فور جهوزيتها",
      ),
  ),
  SUMMARIZER(
    title = "تلخيص ذكي",
    directive = "لخّص النصوص والأفكار في نقاط مركزة وسهلة القراءة دون فقدان المعنى الأساسي.",
    quickPrompts =
      listOf(
        "لخّص كيف يعمل الاتصال الهجين بين السحابة والبلوتوث في 3 نقاط",
        "حوّل أفكاري العشوائية إلى خطة عمل من 4 خطوات",
        "أعطني خلاصة سريعة لأهم قواعد الأمان في الدردشة",
      ),
  ),
  TECH(
    title = "دعم تقني",
    directive = "ساعد في حل المشكلات التقنية وشرح المفاهيم البرمجية والأجهزة بخطوات عملية.",
    quickPrompts =
      listOf(
        "لماذا قد يفشل اقتران البلوتوث بين هاتفين وكيف أحلّه؟",
        "ما الفرق بين المراسلة عبر الإنترنت والمراسلة عبر RFCOMM؟",
        "اقترح خطوات سريعة لتحسين استهلاك البطارية أثناء البلوتوث",
      ),
  ),
}

class WaslaAiRepository {
  private val sharedSystemInstruction =
    content {
      text(
        """
        أنت «مساعد وصلة الذكي» المدمج داخل تطبيق «وصلة» للمراسلة العربية عبر الإنترنت (Firestore) والبلوتوث.
        التزم بالإجابة المباشرة، الدقيقة، والودودة باللغة العربية (إلا إذا طُلبت لغة أخرى)، وركّز على مساعدة المستخدم في المحادثات والصور والترجمة والتلخيص والأسئلة اليومية والتقنية.
        """
          .trimIndent()
      )
    }

  private val smartRepliesSchema =
    Schema.obj(
      properties =
        mapOf(
          "replies" to
            Schema.array(
              items = Schema.string(description = "Short natural reply text (under 15 words)"),
              description = "Exactly 3 short natural reply suggestions matching the chat language",
            )
        )
    )

  private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig =
        generationConfig {
          thinkingConfig = thinkingConfig { thinkingLevel = level }
        },
      systemInstruction = sharedSystemInstruction,
    )

  private fun createSmartRepliesModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = smartRepliesSchema
          maxOutputTokens = 4096
          thinkingConfig = thinkingConfig { thinkingLevel = level }
        },
      systemInstruction = sharedSystemInstruction,
    )

  private val primaryModel by lazy {
    createChatModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
  }

  private val fallbackModel by lazy {
    createChatModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
  }

  private val primarySmartRepliesModel by lazy {
    createSmartRepliesModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
  }

  private val fallbackSmartRepliesModel by lazy {
    createSmartRepliesModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(
    primary: GenerativeModel = primaryModel,
    fallback: GenerativeModel = fallbackModel,
    block: suspend (GenerativeModel) -> T,
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(AI_TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(AI_TAG, "Primary model hit transient error; falling back", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
  }

  fun streamChatReply(
    history: List<Content>,
    userMessage: String,
    persona: WaslaAiPersona = WaslaAiPersona.GENERAL,
    imageBitmap: Bitmap? = null,
  ): Flow<String> = flow {
    val promptWithMode =
      if (persona == WaslaAiPersona.GENERAL) {
        userMessage
      } else {
        "[الوضع النشط: ${persona.title} — ${persona.directive}]\n\n$userMessage"
      }

    val requestContent =
      content("user") {
        if (imageBitmap != null) {
          image(imageBitmap)
        }
        text(promptWithMode)
      }

    val fullReply = runWithFallback { model ->
      val chat = model.startChat(history = history)
      val accumulated = StringBuilder()
      chat.sendMessageStream(requestContent).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          accumulated.append(delta)
          emit(accumulated.toString())
        }
      }
      accumulated.toString()
    }
    if (fullReply.isBlank()) {
      throw IllegalStateException("لم يُرجع المساعد الذكي أي رد.")
    }
  }

  fun streamOneShotAssist(prompt: String): Flow<String> = flow {
    val fullReply = runWithFallback { model ->
      val accumulated = StringBuilder()
      model.generateContentStream(prompt).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          accumulated.append(delta)
          emit(accumulated.toString())
        }
      }
      accumulated.toString()
    }
    if (fullReply.isBlank()) {
      throw IllegalStateException("لم يُرجع المساعد الذكي نتيجة.")
    }
  }

  private val botBlueprintSchema =
    Schema.obj(
      properties =
        mapOf(
          "botName" to Schema.string(description = "Catchy Arabic name for the bot (2 to 30 characters)"),
          "suggestedHandle" to
            Schema.string(
              description = "Short alphanumeric or Arabic slug handle without spaces, 3 to 18 characters"
            ),
          "category" to Schema.string(description = "One-word or two-word Arabic category like برمجة، تعليم، طبخ، ترجمة"),
          "shortBio" to Schema.string(description = "Concise one-line Arabic description under 120 characters"),
          "systemPrompt" to
            Schema.string(
              description = "Detailed Arabic system prompt instructing how the bot behaves, answers, and helps users"
            ),
          "welcomeMessage" to
            Schema.string(description = "Friendly Arabic greeting message shown when opening the bot"),
          "starterPrompts" to
            Schema.array(
              items = Schema.string(description = "Short example prompt in Arabic"),
              description = "Exactly 3 helpful starter prompts for users chatting with this bot",
            ),
        )
    )

  private fun createBotBlueprintModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = botBlueprintSchema
          maxOutputTokens = 4096
          thinkingConfig = thinkingConfig { thinkingLevel = level }
        },
      systemInstruction = sharedSystemInstruction,
    )

  private val primaryBotBlueprintModel by lazy {
    createBotBlueprintModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
  }

  private val fallbackBotBlueprintModel by lazy {
    createBotBlueprintModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
  }

  suspend fun generateBotBlueprint(
    ideaPrompt: String,
    preferredName: String = "",
  ): GeneratedBotBlueprint {
    val cleanIdea = ideaPrompt.trim()
    require(cleanIdea.isNotEmpty()) { "يرجى كتابة فكرة البوت أو وظيفته أولاً." }

    val nameHint =
      if (preferredName.isNotBlank()) "\nالاسم المقترح من المستخدم: ${preferredName.trim()}" else ""
    val prompt =
      """
      أنت «وصلة AI» صانع البوتات الذكي داخل تطبيق «وصلة».
      أنشئ مواصفات بوت ذكاء اصطناعي احترافي بناءً على طلب المستخدم التالي:
      "$cleanIdea"$nameHint
      
      اجعل اللغة عربية واضحة وودودة، واجعل التعليمات دقيقة وعملية، مع اقتراح 3 أسئلة بداية مفيدة.
      """
        .trimIndent()

    val jsonString =
      runWithFallback(primary = primaryBotBlueprintModel, fallback = fallbackBotBlueprintModel) {
        model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }

    if (jsonString.isBlank()) {
      throw IllegalStateException("لم يُرجع وصلة AI مواصفات البوت.")
    }

    val json = JSONObject(jsonString)
    val promptsArray = json.optJSONArray("starterPrompts")
    val starterList = buildList {
      if (promptsArray != null) {
        for (i in 0 until minOf(promptsArray.length(), 4)) {
          val p = promptsArray.optString(i).trim()
          if (p.isNotEmpty()) add(p.take(120))
        }
      }
    }

    return GeneratedBotBlueprint(
      botName = preferredName.trim().ifBlank { json.optString("botName", "بوت وصلة").trim() }.take(50),
      suggestedHandle = json.optString("suggestedHandle", "").trim().take(24),
      category = json.optString("category", "مساعد ذكي").trim().take(30).ifBlank { "مساعد ذكي" },
      shortBio = json.optString("shortBio", cleanIdea).trim().take(200),
      systemPrompt = json.optString("systemPrompt", cleanIdea).trim().take(2000),
      welcomeMessage =
        json.optString("welcomeMessage", "أهلاً بك! كيف يمكنني مساعدتك اليوم؟").trim().take(500),
      starterPrompts = starterList.ifEmpty { listOf("مرحباً، كيف تساعدني؟") },
    )
  }

  fun streamBotReply(
    bot: WaslaBot,
    history: List<Content>,
    userMessage: String,
    imageBitmap: Bitmap? = null,
  ): Flow<String> = flow {
    val botInstruction =
      content {
        text(
          """
          أنت البوت «${bot.botName}» (معرّفك: ${bot.botWaslaId}) المصنوع بواسطة «وصلة AI» داخل تطبيق وصلة.
          التصنيف: ${bot.category}.
          تعليماتك الأساسية:
          ${bot.systemPrompt}
          التزم بشخصيتك بدقة وأجب بوضوح واحترام باللغة المناسبة لطلب المستخدم.
          """
            .trimIndent()
        )
      }

    val botPrimary =
      Firebase.ai.generativeModel(
        modelName = "gemini-4-hydrogen",
        generationConfig =
          generationConfig { thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW } },
        systemInstruction = botInstruction,
      )
    val botFallback =
      Firebase.ai.generativeModel(
        modelName = "gemini-3.5-flash-lite",
        generationConfig =
          generationConfig {
            thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
          },
        systemInstruction = botInstruction,
      )

    val requestContent =
      content("user") {
        if (imageBitmap != null) image(imageBitmap)
        text(userMessage)
      }

    val fullReply =
      runWithFallback(primary = botPrimary, fallback = botFallback) { model ->
        val chat = model.startChat(history = history)
        val accumulated = StringBuilder()
        chat.sendMessageStream(requestContent).collect { chunk ->
          val delta = chunk.text
          if (!delta.isNullOrEmpty()) {
            accumulated.append(delta)
            emit(accumulated.toString())
          }
        }
        accumulated.toString()
      }

    if (fullReply.isBlank()) {
      throw IllegalStateException("لم يُرجع البوت أي رد.")
    }
  }

  suspend fun generateSmartReplies(conversationContext: String): List<String> {
    val prompt =
      """
      بناءً على آخر رسائل المحادثة التالية، اقترح 3 ردود قصيرة وطبيعية ومناسبة للغة السياق:
      
      $conversationContext
      """
        .trimIndent()

    val jsonString =
      runWithFallback(primary = primarySmartRepliesModel, fallback = fallbackSmartRepliesModel) {
        model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          buffer.append(chunk.text.orEmpty())
        }
        buffer.toString()
      }

    if (jsonString.isBlank()) {
      throw IllegalStateException("لم يُرجع المساعد اقتراحات ردود.")
    }

    val json = JSONObject(jsonString)
    val repliesArray = json.getJSONArray("replies")
    return buildList {
      for (i in 0 until repliesArray.length()) {
        val text = repliesArray.optString(i).trim()
        if (text.isNotEmpty()) add(text)
      }
    }
  }
}

package com.example.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import java.security.SecureRandom
import java.util.UUID
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

object WaslaIdPolicy {
  const val ROTATION_INTERVAL_DAYS = 30L
  const val ROTATION_INTERVAL_MS = ROTATION_INTERVAL_DAYS * 24L * 60L * 60L * 1000L
  private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
  private val random = SecureRandom()

  fun generateRandomWaslaId(excluding: Set<String> = emptySet()): String {
    repeat(64) {
      val suffix = buildString {
        for (i in 0 until 6) {
          append(ALPHABET[random.nextInt(ALPHABET.length)])
        }
      }
      val candidate = "WSL-$suffix"
      if (candidate !in excluding) return candidate
    }
    error("Unable to generate non-repeating Wasla ID")
  }

  fun isRotationDue(lastUpdatedMs: Long?, nowMs: Long = System.currentTimeMillis()): Boolean {
    if (lastUpdatedMs == null || lastUpdatedMs <= 0L) return false
    return (nowMs - lastUpdatedMs) >= ROTATION_INTERVAL_MS
  }

  fun daysRemaining(lastUpdatedMs: Long?, nowMs: Long = System.currentTimeMillis()): Int {
    if (lastUpdatedMs == null || lastUpdatedMs <= 0L) return ROTATION_INTERVAL_DAYS.toInt()
    val remainingMs = (lastUpdatedMs + ROTATION_INTERVAL_MS) - nowMs
    if (remainingMs <= 0L) return 0
    val dayMs = 24.0 * 60.0 * 60.0 * 1000.0
    return ceil(remainingMs / dayMs).toInt().coerceIn(0, ROTATION_INTERVAL_DAYS.toInt())
  }

  fun buildSearchTokens(displayName: String, waslaId: String): List<String> {
    val tokens = linkedSetOf<String>()
    val cleanName = displayName.trim().lowercase()
    if (cleanName.isNotEmpty()) {
      tokens += cleanName.take(50)
      val words = cleanName.split(Regex("\\s+")).filter { it.isNotBlank() }
      for (word in words) {
        tokens += word.take(30)
        val maxPrefix = minOf(word.length, 12)
        val minPrefix = if (word.length == 1) 1 else 2
        for (len in minPrefix..maxPrefix) {
          tokens += word.substring(0, len)
        }
      }
    }
    val lowerId = waslaId.trim().lowercase()
    if (lowerId.isNotEmpty()) {
      tokens += lowerId
      val rawCode = lowerId.removePrefix("wsl-")
      if (rawCode.isNotEmpty()) {
        tokens += rawCode
        for (len in 2..rawCode.length) {
          tokens += rawCode.substring(0, len)
        }
      }
    }
    return tokens.take(40)
  }

  const val BOT_ID_SUFFIX = "بوت وصلة"

  fun formatBotWaslaId(rawHandle: String, fallbackSeed: String = ""): String {
    val withoutSuffix =
      rawHandle
        .trim()
        .removeSuffix(BOT_ID_SUFFIX)
        .removeSuffix("-")
        .removeSuffix("_")
        .trim()
        .replace(Regex("\\s+"), "-")
        .replace(Regex("-{2,}"), "-")
        .trim('-')

    val prefix =
      if (withoutSuffix.length >= 2) {
        withoutSuffix.take(48).trim('-')
      } else {
        val randomCode = buildString {
          for (i in 0 until 4) {
            append(ALPHABET[random.nextInt(ALPHABET.length)])
          }
        }
        val seedClean =
          fallbackSeed.trim().replace(Regex("\\s+"), "-").replace(Regex("[^\\p{L}\\p{N}-]"), "").take(16).trim('-')
        if (seedClean.length >= 2) "$seedClean-$randomCode" else "WSL-$randomCode"
      }

    val safePrefix = if (prefix.length >= 2) prefix else "WSL-AI"
    return "$safePrefix-$BOT_ID_SUFFIX".take(60)
  }

  fun buildBotSearchTokens(
    botName: String,
    botWaslaId: String,
    category: String,
    shortBio: String,
  ): List<String> {
    val tokens = linkedSetOf<String>()

    fun addWordAndPrefixes(rawWord: String, maxPrefixLen: Int = 10) {
      val clean = rawWord.trim().lowercase()
      if (clean.length < 2) return
      tokens += clean.take(40)
      val limit = minOf(clean.length, maxPrefixLen)
      for (len in 2..limit) {
        tokens += clean.substring(0, len)
      }
    }

    val lowerBotId = botWaslaId.trim().lowercase()
    if (lowerBotId.isNotEmpty()) {
      tokens += lowerBotId.take(60)
      val handlePart =
        lowerBotId.removeSuffix(BOT_ID_SUFFIX.lowercase()).trim('-', ' ')
      if (handlePart.isNotEmpty()) {
        addWordAndPrefixes(handlePart, maxPrefixLen = 14)
        handlePart.split("-", "_").forEach { addWordAndPrefixes(it, maxPrefixLen = 10) }
      }
    }
    tokens += BOT_ID_SUFFIX.lowercase()

    val cleanName = botName.trim().lowercase()
    if (cleanName.isNotEmpty()) {
      tokens += cleanName.take(50)
      cleanName.split(Regex("\\s+")).forEach { addWordAndPrefixes(it, maxPrefixLen = 12) }
    }

    val cleanCategory = category.trim().lowercase()
    if (cleanCategory.isNotEmpty()) {
      tokens += cleanCategory.take(30)
      cleanCategory.split(Regex("\\s+")).forEach { addWordAndPrefixes(it, maxPrefixLen = 10) }
    }

    shortBio
      .trim()
      .lowercase()
      .split(Regex("\\s+"))
      .filter { it.length >= 3 }
      .take(6)
      .forEach { tokens += it.take(30) }

    return tokens.take(40)
  }
}

class WaslaFirestoreRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(
    context: Context
  ) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

  fun deterministicChatId(uid1: String, uid2: String): String {
    val sorted = listOf(uid1, uid2).sorted()
    return "${sorted[0]}_${sorted[1]}"
  }

  private suspend fun allocateUnusedWaslaId(excluding: Set<String>): String {
    repeat(10) {
      val candidate = WaslaIdPolicy.generateRandomWaslaId(excluding)
      val existingDoc = db.collection("wasla_directory").document(candidate).get().await()
      if (!existingDoc.exists()) return candidate
    }
    return WaslaIdPolicy.generateRandomWaslaId(excluding)
  }

  suspend fun ensureUserProfile(defaultDisplayName: String): Result<UserProfile> {
    var docPath = "users/unknown"
    return try {
      val uid = requireUserId()
      docPath = "users/$uid"
      val userRef = db.collection("users").document(uid)
      val snap = userRef.get().await()
      if (snap.exists()) {
        val existingProfile =
          snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        if (existingProfile != null) {
          var activeProfile = existingProfile

          // Backfill rotation metadata for legacy profiles created before 30-day rotation
          val hasRotationMeta =
            snap.contains("waslaIdUpdatedAt") && snap.contains("previousWaslaIds")
          if (!hasRotationMeta) {
            val backfillUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (!snap.contains("waslaIdUpdatedAt")) {
              backfillUpdates["waslaIdUpdatedAt"] =
                existingProfile.createdAt ?: FieldValue.serverTimestamp()
            }
            if (!snap.contains("previousWaslaIds")) {
              backfillUpdates["previousWaslaIds"] = emptyList<String>()
            }
            userRef.update(backfillUpdates).await()
            activeProfile =
              activeProfile.copy(
                waslaIdUpdatedAt = activeProfile.waslaIdUpdatedAt ?: activeProfile.createdAt
              )
          }

          // Automatic 30-day non-repeating Wasla ID rotation
          val lastRotationMs =
            (activeProfile.waslaIdUpdatedAt ?: activeProfile.createdAt)?.toDate()?.time
          if (WaslaIdPolicy.isRotationDue(lastRotationMs)) {
            val rotated = rotateWaslaIdInternal(activeProfile)
            if (rotated != null) {
              activeProfile = rotated
            }
          }

          ensureDirectoryAndCardSynced(activeProfile)
          return Result.success(activeProfile)
        }
      }

      val cleanName = defaultDisplayName.trim().ifBlank { "مستخدم وصلة" }.take(50)
      val waslaId = allocateUnusedWaslaId(emptySet())
      val colorIdx = (kotlin.math.abs(uid.hashCode()) % 6).toLong()
      val tokens = WaslaIdPolicy.buildSearchTokens(cleanName, waslaId)

      val profilePayload =
        mapOf(
          "userId" to uid,
          "displayName" to cleanName,
          "waslaId" to waslaId,
          "waslaIdUpdatedAt" to FieldValue.serverTimestamp(),
          "previousWaslaIds" to emptyList<String>(),
          "themeMode" to WaslaThemeMode.LIGHT.name,
          "avatarColorIndex" to colorIdx,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      userRef.set(profilePayload).await()

      val dirPayload =
        mapOf(
          "uid" to uid,
          "waslaId" to waslaId,
          "displayName" to cleanName,
          "searchableName" to cleanName.lowercase(),
          "searchTokens" to tokens,
          "avatarColorIndex" to colorIdx,
          "waslaIdUpdatedAt" to FieldValue.serverTimestamp(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      db.collection("wasla_directory").document(waslaId).set(dirPayload).await()

      val cardPayload =
        mapOf(
          "uid" to uid,
          "waslaId" to waslaId,
          "displayName" to cleanName,
          "avatarColorIndex" to colorIdx,
          "waslaIdUpdatedAt" to FieldValue.serverTimestamp(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      db.collection("user_cards").document(uid).set(cardPayload).await()

      Result.success(
        UserProfile(
          id = uid,
          userId = uid,
          displayName = cleanName,
          waslaId = waslaId,
          previousWaslaIds = emptyList(),
          themeMode = WaslaThemeMode.LIGHT.name,
          avatarColorIndex = colorIdx,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  private suspend fun rotateWaslaIdInternal(profile: UserProfile): UserProfile? {
    val uid = profile.userId
    val oldId = profile.waslaId
    val excluded = (profile.previousWaslaIds + oldId).filter { it.isNotBlank() }.toSet()
    val newId = allocateUnusedWaslaId(excluded)
    val updatedPrevious = (profile.previousWaslaIds + oldId).filter { it.isNotBlank() }.distinct().takeLast(49)
    val tokens = WaslaIdPolicy.buildSearchTokens(profile.displayName, newId)

    val oldDirSnap =
      if (oldId.isNotBlank()) db.collection("wasla_directory").document(oldId).get().await() else null
    val cardSnap = db.collection("user_cards").document(uid).get().await()

    val batch = db.batch()
    batch.update(
      db.collection("users").document(uid),
      mapOf(
        "waslaId" to newId,
        "waslaIdUpdatedAt" to FieldValue.serverTimestamp(),
        "previousWaslaIds" to updatedPrevious,
        "updatedAt" to FieldValue.serverTimestamp(),
      ),
    )

    if (oldDirSnap != null && oldDirSnap.exists() && oldDirSnap.getString("uid") == uid) {
      batch.delete(db.collection("wasla_directory").document(oldId))
    }

    batch.set(
      db.collection("wasla_directory").document(newId),
      mapOf(
        "uid" to uid,
        "waslaId" to newId,
        "displayName" to profile.displayName.take(50),
        "searchableName" to profile.displayName.trim().lowercase().take(50),
        "searchTokens" to tokens,
        "avatarColorIndex" to profile.avatarColorIndex.coerceIn(0L, 5L),
        "waslaIdUpdatedAt" to FieldValue.serverTimestamp(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ),
    )

    if (cardSnap.exists()) {
      batch.update(
        db.collection("user_cards").document(uid),
        mapOf(
          "waslaId" to newId,
          "displayName" to profile.displayName.take(50),
          "avatarColorIndex" to profile.avatarColorIndex.coerceIn(0L, 5L),
          "waslaIdUpdatedAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
    } else {
      batch.set(
        db.collection("user_cards").document(uid),
        mapOf(
          "uid" to uid,
          "waslaId" to newId,
          "displayName" to profile.displayName.take(50),
          "avatarColorIndex" to profile.avatarColorIndex.coerceIn(0L, 5L),
          "waslaIdUpdatedAt" to FieldValue.serverTimestamp(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
    }

    batch.commit().await()
    return profile.copy(
      waslaId = newId,
      previousWaslaIds = updatedPrevious,
      waslaIdUpdatedAt = Timestamp.now(),
    )
  }

  private suspend fun ensureDirectoryAndCardSynced(profile: UserProfile) {
    val uid = profile.userId
    if (uid.isBlank() || profile.waslaId.isBlank()) return
    val cleanName = profile.displayName.trim().ifBlank { "مستخدم وصلة" }.take(50)
    val tokens = WaslaIdPolicy.buildSearchTokens(cleanName, profile.waslaId)

    val dirRef = db.collection("wasla_directory").document(profile.waslaId)
    val dirSnap = dirRef.get().await()
    if (!dirSnap.exists()) {
      dirRef
        .set(
          mapOf(
            "uid" to uid,
            "waslaId" to profile.waslaId,
            "displayName" to cleanName,
            "searchableName" to cleanName.lowercase(),
            "searchTokens" to tokens,
            "avatarColorIndex" to profile.avatarColorIndex.coerceIn(0L, 5L),
            "waslaIdUpdatedAt" to (profile.waslaIdUpdatedAt ?: FieldValue.serverTimestamp()),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
    } else if (
      dirSnap.getString("uid") == uid &&
        (!dirSnap.contains("searchTokens") || !dirSnap.contains("searchableName"))
    ) {
      dirRef
        .update(
          mapOf(
            "searchableName" to cleanName.lowercase(),
            "searchTokens" to tokens,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
    }

    val cardRef = db.collection("user_cards").document(uid)
    val cardSnap = cardRef.get().await()
    if (!cardSnap.exists()) {
      cardRef
        .set(
          mapOf(
            "uid" to uid,
            "waslaId" to profile.waslaId,
            "displayName" to cleanName,
            "avatarColorIndex" to profile.avatarColorIndex.coerceIn(0L, 5L),
            "waslaIdUpdatedAt" to (profile.waslaIdUpdatedAt ?: FieldValue.serverTimestamp()),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
    } else if (cardSnap.getString("waslaId") != profile.waslaId) {
      cardRef
        .update(
          mapOf(
            "waslaId" to profile.waslaId,
            "displayName" to cleanName,
            "avatarColorIndex" to profile.avatarColorIndex.coerceIn(0L, 5L),
            "waslaIdUpdatedAt" to (profile.waslaIdUpdatedAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
    }
  }

  fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
    require(uid.isNotBlank()) { "User ID must not be blank" }
    val path = "users/$uid"
    emitAll(
      db.collection("users")
        .document(uid)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(
              UserProfile::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          } else null
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  suspend fun updateDisplayName(uid: String, waslaId: String, newName: String): Result<Unit> {
    val clean = newName.trim().take(50)
    if (clean.isEmpty()) return Result.failure(IllegalArgumentException("الاسم مطلوب"))
    val path = "users/$uid"
    return try {
      val currentUid = requireUserId()
      check(currentUid == uid)
      db.collection("users")
        .document(uid)
        .update(mapOf("displayName" to clean, "updatedAt" to FieldValue.serverTimestamp()))
        .await()
      if (waslaId.isNotBlank()) {
        val tokens = WaslaIdPolicy.buildSearchTokens(clean, waslaId)
        db.collection("wasla_directory")
          .document(waslaId)
          .update(
            mapOf(
              "displayName" to clean,
              "searchableName" to clean.lowercase(),
              "searchTokens" to tokens,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      val cardRef = db.collection("user_cards").document(uid)
      if (cardRef.get().await().exists()) {
        cardRef
          .update(mapOf("displayName" to clean, "updatedAt" to FieldValue.serverTimestamp()))
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateThemeMode(uid: String, themeMode: WaslaThemeMode): Result<Unit> {
    val path = "users/$uid"
    return try {
      val currentUid = requireUserId()
      check(currentUid == uid)
      db.collection("users")
        .document(uid)
        .update(mapOf("themeMode" to themeMode.name, "updatedAt" to FieldValue.serverTimestamp()))
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  /**
   * Searches the Wasla network by exact Wasla ID (e.g. WSL-A1B2C3) OR by name/partial token.
   */
  suspend fun searchNetworkUsers(rawQuery: String): Result<List<WaslaDirectoryEntry>> {
    val trimmed = rawQuery.trim()
    if (trimmed.length < 2) {
      return Result.failure(IllegalArgumentException("أدخل حرفين على الأقل أو معرّف Wasla ID للبحث"))
    }
    val upper = trimmed.uppercase()
    val lower = trimmed.lowercase()
    val path = "wasla_directory"
    return try {
      val myUid = requireUserId()
      val resultsByUid = linkedMapOf<String, WaslaDirectoryEntry>()

      // 1. Direct document lookup if query looks like a full Wasla ID
      if (Regex("^WSL-[A-Z0-9]{4,10}$").matches(upper)) {
        val exactSnap = db.collection("wasla_directory").document(upper).get().await()
        if (exactSnap.exists()) {
          exactSnap
            .toObject(
              WaslaDirectoryEntry::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            ?.let { entry ->
              if (entry.uid.isNotBlank() && entry.uid != myUid) {
                resultsByUid[entry.uid] = entry
              }
            }
        }
      }

      // 2. Bounded network search via searchTokens (supports first/last names, prefixes, and IDs)
      val tokenSnap =
        db.collection("wasla_directory")
          .whereArrayContains("searchTokens", lower)
          .limit(20)
          .get()
          .await()
      for (doc in tokenSnap.documents) {
        val entry =
          doc.toObject(
            WaslaDirectoryEntry::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        if (entry != null && entry.uid.isNotBlank() && entry.uid != myUid) {
          resultsByUid.putIfAbsent(entry.uid, entry)
        }
      }

      // 3. If user typed the first word of a multi-word query, also check first token
      val firstWord = lower.split(Regex("\\s+")).firstOrNull().orEmpty()
      if (firstWord.length >= 2 && firstWord != lower && resultsByUid.isEmpty()) {
        val wordSnap =
          db.collection("wasla_directory")
            .whereArrayContains("searchTokens", firstWord)
            .limit(20)
            .get()
            .await()
        for (doc in wordSnap.documents) {
          val entry =
            doc.toObject(
              WaslaDirectoryEntry::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          if (entry != null && entry.uid.isNotBlank() && entry.uid != myUid) {
            resultsByUid.putIfAbsent(entry.uid, entry)
          }
        }
      }

      Result.success(resultsByUid.values.toList())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path)
      Result.failure(e)
    }
  }

  suspend fun fetchPeerLiveCard(friendUid: String): Result<UserCard?> {
    if (friendUid.isBlank()) return Result.success(null)
    val path = "user_cards/$friendUid"
    return try {
      val myUid = requireUserId()
      val snap = db.collection("user_cards").document(friendUid).get().await()
      val card =
        if (snap.exists()) {
          snap.toObject(UserCard::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else null

      // Refresh cached friendWaslaId/friendName in my friends list if peer rotated their ID
      if (card != null) {
        val friendRef =
          db.collection("users").document(myUid).collection("friends").document(friendUid)
        val friendSnap = friendRef.get().await()
        if (friendSnap.exists()) {
          val cachedId = friendSnap.getString("friendWaslaId").orEmpty()
          val cachedName = friendSnap.getString("friendName").orEmpty()
          if (cachedId != card.waslaId || cachedName != card.displayName) {
            friendRef
              .update(
                mapOf(
                  "friendWaslaId" to card.waslaId,
                  "friendName" to card.displayName.take(50).ifBlank { card.waslaId },
                  "avatarColorIndex" to card.avatarColorIndex.coerceIn(0L, 5L),
                  "updatedAt" to FieldValue.serverTimestamp(),
                )
              )
              .await()
          }
        }
      }

      Result.success(card)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path)
      Result.failure(e)
    }
  }

  suspend fun addFriendAndOpenChat(
    myProfile: UserProfile,
    friendEntry: WaslaDirectoryEntry,
    customAlias: String = "",
  ): Result<Pair<String, String>> {
    val myUid = myProfile.userId
    if (friendEntry.uid == myUid) {
      return Result.failure(IllegalArgumentException("لا يمكنك إضافة نفسك كصديق"))
    }
    val chatId = deterministicChatId(myUid, friendEntry.uid)
    val friendPath = "users/$myUid/friends/${friendEntry.uid}"
    return try {
      val currentUid = requireUserId()
      check(currentUid == myUid)

      val friendRef =
        db.collection("users").document(myUid).collection("friends").document(friendEntry.uid)
      val existingFriendSnap = friendRef.get().await()
      val cleanAlias = customAlias.trim().take(50)
      val networkName = friendEntry.displayName.trim().take(50).ifBlank { friendEntry.waslaId }

      if (existingFriendSnap.exists()) {
        val existingAlias = existingFriendSnap.getString("customAlias").orEmpty()
        val finalAlias = cleanAlias.ifEmpty { existingAlias }
        friendRef
          .update(
            mapOf(
              "friendWaslaId" to friendEntry.waslaId,
              "friendName" to networkName,
              "customAlias" to finalAlias,
              "avatarColorIndex" to friendEntry.avatarColorIndex.coerceIn(0L, 5L),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      } else {
        friendRef
          .set(
            mapOf(
              "friendUid" to friendEntry.uid,
              "friendWaslaId" to friendEntry.waslaId,
              "friendName" to networkName,
              "customAlias" to cleanAlias,
              "avatarColorIndex" to friendEntry.avatarColorIndex.coerceIn(0L, 5L),
              "chatId" to chatId,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }

      val chatRef = db.collection("chats").document(chatId)
      val chatSnap = chatRef.get().await()
      if (!chatSnap.exists()) {
        val sortedIds = listOf(myUid, friendEntry.uid).sorted()
        val isMyFirst = sortedIds[0] == myUid
        val userAName = if (isMyFirst) myProfile.displayName.take(50) else networkName
        val userBName = if (isMyFirst) networkName else myProfile.displayName.take(50)
        chatRef
          .set(
            mapOf(
              "participantIds" to sortedIds,
              "userAId" to sortedIds[0],
              "userBId" to sortedIds[1],
              "userAName" to userAName.ifBlank { sortedIds[0] },
              "userBName" to userBName.ifBlank { sortedIds[1] },
              "lastMessage" to "",
              "lastSenderId" to "",
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }

      val effectiveName = cleanAlias.ifBlank { networkName }
      Result.success(chatId to effectiveName)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, friendPath)
      Result.failure(e)
    }
  }

  suspend fun updateFriendAlias(
    myUid: String,
    friendUid: String,
    customAlias: String,
  ): Result<Unit> {
    val cleanAlias = customAlias.trim().take(50)
    val friendPath = "users/$myUid/friends/$friendUid"
    return try {
      val currentUid = requireUserId()
      check(currentUid == myUid)
      val friendRef =
        db.collection("users").document(myUid).collection("friends").document(friendUid)
      val snap = friendRef.get().await()
      if (snap.exists()) {
        friendRef
          .update(
            mapOf(
              "customAlias" to cleanAlias,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      } else {
        // Also allow naming someone from an existing chat even if they weren't in friends yet
        val liveCard = db.collection("user_cards").document(friendUid).get().await()
        val waslaId = liveCard.getString("waslaId") ?: "WSL-000000"
        val displayName = liveCard.getString("displayName") ?: cleanAlias.ifBlank { friendUid }
        val colorIdx = (liveCard.get("avatarColorIndex") as? Number)?.toLong()?.coerceIn(0L, 5L) ?: 0L
        friendRef
          .set(
            mapOf(
              "friendUid" to friendUid,
              "friendWaslaId" to waslaId,
              "friendName" to displayName.take(50),
              "customAlias" to cleanAlias,
              "avatarColorIndex" to colorIdx,
              "chatId" to deterministicChatId(myUid, friendUid),
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, friendPath)
      Result.failure(e)
    }
  }

  suspend fun removeFriend(myUid: String, friendUid: String): Result<Unit> {
    val friendPath = "users/$myUid/friends/$friendUid"
    return try {
      val currentUid = requireUserId()
      check(currentUid == myUid)
      db.collection("users").document(myUid).collection("friends").document(friendUid).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, friendPath)
      Result.failure(e)
    }
  }

  fun observeFriends(uid: String): Flow<List<FriendRecord>> = flow {
    require(uid.isNotBlank())
    val path = "users/$uid/friends"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("friends")
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              FriendRecord::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedBy { it.effectiveDisplayName() }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeChats(uid: String): Flow<List<OnlineChat>> = flow {
    require(uid.isNotBlank())
    val path = "chats"
    emitAll(
      db.collection("chats")
        .whereArrayContains("participantIds", uid)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              OnlineChat::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeChat(chatId: String, uid: String): Flow<OnlineChat?> = flow {
    require(chatId.isNotBlank() && uid.isNotBlank())
    val path = "chats/$chatId"
    emitAll(
      db.collection("chats")
        .document(chatId)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(
              OnlineChat::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          } else null
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  fun observeMessages(chatId: String, uid: String): Flow<List<OnlineMessage>> = flow {
    require(chatId.isNotBlank() && uid.isNotBlank())
    val path = "chats/$chatId/messages"
    emitAll(
      db.collection("chats")
        .document(chatId)
        .collection("messages")
        .whereArrayContains("participantIds", uid)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              OnlineMessage::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .filterNot { uid in it.hiddenFor }
            .sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun sendMessage(
    chatId: String,
    senderName: String,
    participantIds: List<String>,
    text: String,
    replyToId: String = "",
    replyToSender: String = "",
    replyToText: String = "",
  ): Result<Unit> {
    val cleanText = text.trim()
    if (cleanText.isEmpty() || cleanText.length > 2000) {
      return Result.failure(IllegalArgumentException("الرسالة يجب أن تكون بين 1 و 2000 حرف"))
    }
    return sendCloudMessageInternal(
      chatId = chatId,
      senderName = senderName,
      participantIds = participantIds,
      messageType = "TEXT",
      text = cleanText,
      previewText = cleanText.take(500),
      replyToId = replyToId,
      replyToSender = replyToSender,
      replyToText = replyToText,
    )
  }

  suspend fun sendImageMessage(
    chatId: String,
    senderName: String,
    participantIds: List<String>,
    imageBase64: String,
    caption: String = "",
    replyToId: String = "",
    replyToSender: String = "",
    replyToText: String = "",
  ): Result<Unit> {
    if (imageBase64.length < 10 || imageBase64.length > 260_000) {
      return Result.failure(IllegalArgumentException("حجم الصورة غير مدعوم للإرسال السحابي"))
    }
    val cleanCaption = caption.trim().take(500)
    val preview = if (cleanCaption.isNotBlank()) "📷 $cleanCaption" else "📷 صورة"
    return sendCloudMessageInternal(
      chatId = chatId,
      senderName = senderName,
      participantIds = participantIds,
      messageType = "IMAGE",
      text = cleanCaption,
      imageBase64 = imageBase64,
      previewText = preview.take(500),
      replyToId = replyToId,
      replyToSender = replyToSender,
      replyToText = replyToText,
    )
  }

  suspend fun sendFileMessage(
    chatId: String,
    senderName: String,
    participantIds: List<String>,
    fileName: String,
    fileMimeType: String,
    fileSizeBytes: Long,
    mediaBase64: String,
    replyToId: String = "",
    replyToSender: String = "",
    replyToText: String = "",
  ): Result<Unit> {
    val cleanName = fileName.trim().take(200).ifBlank { "ملف مرفق" }
    val cleanMime = fileMimeType.trim().take(120).ifBlank { "application/octet-stream" }
    if (mediaBase64.length < 4 || mediaBase64.length > 650_000 || fileSizeBytes <= 0L || fileSizeBytes > 460_000L) {
      return Result.failure(IllegalArgumentException("حجم الملف يتجاوز الحد المسموح (420 KB)"))
    }
    return sendCloudMessageInternal(
      chatId = chatId,
      senderName = senderName,
      participantIds = participantIds,
      messageType = "FILE",
      text = "",
      mediaBase64 = mediaBase64,
      fileName = cleanName,
      fileMimeType = cleanMime,
      fileSizeBytes = fileSizeBytes,
      previewText = "📎 $cleanName".take(500),
      replyToId = replyToId,
      replyToSender = replyToSender,
      replyToText = replyToText,
    )
  }

  suspend fun sendVoiceMessage(
    chatId: String,
    senderName: String,
    participantIds: List<String>,
    mediaBase64: String,
    fileSizeBytes: Long,
    audioDurationMs: Long,
    replyToId: String = "",
    replyToSender: String = "",
    replyToText: String = "",
  ): Result<Unit> {
    if (mediaBase64.length < 4 || mediaBase64.length > 650_000 || audioDurationMs <= 0L || audioDurationMs > 120_000L) {
      return Result.failure(IllegalArgumentException("مدة أو حجم التسجيل الصوتي غير صالح"))
    }
    return sendCloudMessageInternal(
      chatId = chatId,
      senderName = senderName,
      participantIds = participantIds,
      messageType = "VOICE",
      text = "",
      mediaBase64 = mediaBase64,
      fileName = "voice_note.m4a",
      fileMimeType = "audio/mp4",
      fileSizeBytes = fileSizeBytes.coerceIn(1L, 460_000L),
      audioDurationMs = audioDurationMs,
      previewText = "🎤 رسالة صوتية",
      replyToId = replyToId,
      replyToSender = replyToSender,
      replyToText = replyToText,
    )
  }

  private suspend fun sendCloudMessageInternal(
    chatId: String,
    senderName: String,
    participantIds: List<String>,
    messageType: String,
    text: String,
    imageBase64: String = "",
    mediaBase64: String = "",
    fileName: String = "",
    fileMimeType: String = "",
    fileSizeBytes: Long = 0L,
    audioDurationMs: Long = 0L,
    previewText: String,
    replyToId: String = "",
    replyToSender: String = "",
    replyToText: String = "",
  ): Result<Unit> {
    if (participantIds.size != 2) {
      return Result.failure(IllegalArgumentException("بيانات المحادثة غير مكتملة"))
    }
    val msgPath = "chats/$chatId/messages"
    return try {
      val uid = requireUserId()
      val msgRef = db.collection("chats").document(chatId).collection("messages").document()
      val msgPayload =
        mapOf(
          "senderId" to uid,
          "senderName" to senderName.trim().take(50).ifBlank { "مستخدم وصلة" },
          "text" to text,
          "messageType" to messageType,
          "imageBase64" to imageBase64,
          "mediaBase64" to mediaBase64,
          "fileName" to fileName,
          "fileMimeType" to fileMimeType,
          "fileSizeBytes" to fileSizeBytes,
          "audioDurationMs" to audioDurationMs,
          "participantIds" to participantIds,
          "replyToId" to replyToId.trim().take(128),
          "replyToSender" to replyToSender.trim().take(50),
          "replyToText" to replyToText.trim().take(500),
          "reactions" to emptyMap<String, String>(),
          "hiddenFor" to emptyList<String>(),
          "deletedForEveryone" to false,
          "createdAt" to FieldValue.serverTimestamp(),
        )
      msgRef.set(msgPayload).await()

      db.collection("chats")
        .document(chatId)
        .update(
          mapOf(
            "lastMessage" to previewText.take(500),
            "lastSenderId" to uid,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, msgPath)
      Result.failure(e)
    }
  }

  suspend fun deleteMessageForMe(chatId: String, messageId: String): Result<Unit> {
    val path = "chats/$chatId/messages/$messageId"
    return try {
      val uid = requireUserId()
      db.collection("chats")
        .document(chatId)
        .collection("messages")
        .document(messageId)
        .update("hiddenFor", FieldValue.arrayUnion(uid))
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteMessageForEveryone(
    chatId: String,
    messageId: String,
    isLatestMessage: Boolean,
  ): Result<Unit> {
    val path = "chats/$chatId/messages/$messageId"
    return try {
      requireUserId()
      db.collection("chats")
        .document(chatId)
        .collection("messages")
        .document(messageId)
        .update(
          mapOf(
            "deletedForEveryone" to true,
            "text" to "",
            "messageType" to "TEXT",
            "imageBase64" to "",
            "mediaBase64" to "",
            "fileName" to "",
            "fileMimeType" to "",
            "fileSizeBytes" to 0L,
            "audioDurationMs" to 0L,
            "replyToId" to "",
            "replyToSender" to "",
            "replyToText" to "",
            "reactions" to emptyMap<String, String>(),
          )
        )
        .await()

      if (isLatestMessage) {
        db.collection("chats")
          .document(chatId)
          .update(
            mapOf(
              "lastMessage" to "تم حذف هذه الرسالة",
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleReaction(
    chatId: String,
    messageId: String,
    emoji: String,
    currentMyReaction: String?,
  ): Result<Unit> {
    val cleanEmoji = emoji.trim().take(16)
    val path = "chats/$chatId/messages/$messageId"
    return try {
      val uid = requireUserId()
      val newValue: Any =
        if (currentMyReaction == cleanEmoji || cleanEmoji.isEmpty()) {
          FieldValue.delete()
        } else {
          cleanEmoji
        }
      db.collection("chats")
        .document(chatId)
        .collection("messages")
        .document(messageId)
        .update("reactions.$uid", newValue)
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun syncUserCloudData(uid: String): Result<Pair<Int, Int>> {
    val path = "chats"
    return try {
      val currentUid = requireUserId()
      check(currentUid == uid)

      db.collection("users").document(uid).get(Source.SERVER).await()
      db.collection("users").document(uid).collection("friends").get(Source.SERVER).await()
      val chatsSnap =
        db.collection("chats")
          .whereArrayContains("participantIds", uid)
          .get(Source.SERVER)
          .await()

      var syncedMessages = 0
      for (chatDoc in chatsSnap.documents) {
        val msgsSnap =
          db.collection("chats")
            .document(chatDoc.id)
            .collection("messages")
            .whereArrayContains("participantIds", uid)
            .get(Source.SERVER)
            .await()
        syncedMessages += msgsSnap.size()
      }
      Result.success(chatsSnap.size() to syncedMessages)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path)
      Result.failure(e)
    }
  }

  // ==================== Wasla AI Bots Directory & Saved Bots ====================

  suspend fun publishWaslaBot(
    creatorProfile: UserProfile,
    botName: String,
    customHandle: String,
    category: String,
    shortBio: String,
    systemPrompt: String,
    welcomeMessage: String,
    starterPrompts: List<String>,
    avatarColorIndex: Long = 0L,
  ): Result<WaslaBot> {
    val cleanName = botName.trim().take(50).ifBlank { "بوت وصلة الذكي" }
    val cleanCategory = category.trim().take(30).ifBlank { "مساعد ذكي" }
    val cleanBio = shortBio.trim().take(200).ifBlank { "بوت ذكاء اصطناعي مصنوع عبر وصلة AI" }
    val cleanPrompt = systemPrompt.trim().take(2000).ifBlank { cleanBio }
    val cleanWelcome =
      welcomeMessage.trim().take(500).ifBlank { "أهلاً بك! كيف يمكنني مساعدتك اليوم؟" }
    val cleanStarters =
      starterPrompts.mapNotNull { it.trim().take(120).takeIf(String::isNotEmpty) }.take(5)
    val finalBotWaslaId = WaslaIdPolicy.formatBotWaslaId(customHandle, fallbackSeed = cleanName)
    val tokens =
      WaslaIdPolicy.buildBotSearchTokens(cleanName, finalBotWaslaId, cleanCategory, cleanBio)
    val safeColor = avatarColorIndex.coerceIn(0L, 5L)
    val botDocId = "bot_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    val botPath = "wasla_bots/$botDocId"

    return try {
      val uid = requireUserId()
      check(uid == creatorProfile.userId)
      val creatorName = creatorProfile.displayName.trim().take(50).ifBlank { "مستخدم وصلة" }

      val botPayload =
        mapOf(
          "creatorUid" to uid,
          "creatorName" to creatorName,
          "botName" to cleanName,
          "botWaslaId" to finalBotWaslaId,
          "category" to cleanCategory,
          "shortBio" to cleanBio,
          "systemPrompt" to cleanPrompt,
          "welcomeMessage" to cleanWelcome,
          "starterPrompts" to cleanStarters,
          "searchTokens" to tokens,
          "avatarColorIndex" to safeColor,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      val savedPayload =
        mapOf(
          "botId" to botDocId,
          "botName" to cleanName,
          "botWaslaId" to finalBotWaslaId,
          "category" to cleanCategory,
          "shortBio" to cleanBio,
          "systemPrompt" to cleanPrompt,
          "welcomeMessage" to cleanWelcome,
          "starterPrompts" to cleanStarters,
          "avatarColorIndex" to safeColor,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      val batch = db.batch()
      batch.set(db.collection("wasla_bots").document(botDocId), botPayload)
      batch.set(
        db.collection("users").document(uid).collection("saved_bots").document(botDocId),
        savedPayload,
      )
      batch.commit().await()

      Result.success(
        WaslaBot(
          id = botDocId,
          creatorUid = uid,
          creatorName = creatorName,
          botName = cleanName,
          botWaslaId = finalBotWaslaId,
          category = cleanCategory,
          shortBio = cleanBio,
          systemPrompt = cleanPrompt,
          welcomeMessage = cleanWelcome,
          starterPrompts = cleanStarters,
          searchTokens = tokens,
          avatarColorIndex = safeColor,
          createdAt = Timestamp.now(),
          updatedAt = Timestamp.now(),
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, botPath)
      Result.failure(e)
    }
  }

  suspend fun browseLatestBots(): Result<List<WaslaBot>> {
    val path = "wasla_bots"
    return try {
      requireUserId()
      val snap =
        db.collection("wasla_bots")
          .orderBy("createdAt", Query.Direction.DESCENDING)
          .limit(20)
          .get()
          .await()
      val bots =
        snap.toObjects(WaslaBot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      Result.success(bots)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path)
      Result.failure(e)
    }
  }

  suspend fun searchWaslaBots(rawQuery: String): Result<List<WaslaBot>> {
    val trimmed = rawQuery.trim()
    if (trimmed.length < 2) {
      return browseLatestBots()
    }
    val lower = trimmed.lowercase()
    val path = "wasla_bots"
    return try {
      requireUserId()
      val foundById = linkedMapOf<String, WaslaBot>()

      // 1. Exact botWaslaId lookup if query contains suffix or looks like a full bot ID
      if (trimmed.endsWith(WaslaIdPolicy.BOT_ID_SUFFIX)) {
        val exactSnap =
          db.collection("wasla_bots")
            .whereEqualTo("botWaslaId", trimmed)
            .limit(20)
            .get()
            .await()
        for (doc in exactSnap.documents) {
          val bot =
            doc.toObject(WaslaBot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          if (bot != null) foundById[bot.id] = bot
        }
      }

      // 2. Token search on searchTokens (supports bot name, bot ID handle, category, or bio keywords)
      val tokenSnap =
        db.collection("wasla_bots")
          .whereArrayContains("searchTokens", lower)
          .limit(20)
          .get()
          .await()
      for (doc in tokenSnap.documents) {
        val bot =
          doc.toObject(WaslaBot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        if (bot != null) foundById.putIfAbsent(bot.id, bot)
      }

      // 3. Fallback to first word / handle prefix when multi-word query had no exact full-phrase match
      val firstToken =
        lower
          .removeSuffix(WaslaIdPolicy.BOT_ID_SUFFIX.lowercase())
          .trim('-', ' ')
          .split(Regex("[\\s-]+"))
          .firstOrNull { it.length >= 2 }
          .orEmpty()
      if (foundById.isEmpty() && firstToken.isNotEmpty() && firstToken != lower) {
        val firstSnap =
          db.collection("wasla_bots")
            .whereArrayContains("searchTokens", firstToken)
            .limit(20)
            .get()
            .await()
        for (doc in firstSnap.documents) {
          val bot =
            doc.toObject(WaslaBot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          if (bot != null) foundById.putIfAbsent(bot.id, bot)
        }
      }

      Result.success(foundById.values.toList())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path)
      Result.failure(e)
    }
  }

  suspend fun getBotById(botId: String): Result<WaslaBot?> {
    if (botId.isBlank()) return Result.success(null)
    val path = "wasla_bots/$botId"
    return try {
      requireUserId()
      val snap = db.collection("wasla_bots").document(botId).get().await()
      val bot =
        if (snap.exists()) {
          snap.toObject(WaslaBot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else null
      Result.success(bot)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path)
      Result.failure(e)
    }
  }

  fun observeSavedBots(uid: String): Flow<List<SavedWaslaBot>> = flow {
    require(uid.isNotBlank())
    val path = "users/$uid/saved_bots"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("saved_bots")
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              SavedWaslaBot::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun saveBotToHome(uid: String, bot: WaslaBot): Result<Unit> {
    val botId = bot.id
    if (botId.isBlank()) return Result.failure(IllegalArgumentException("معرّف البوت غير صالح"))
    val path = "users/$uid/saved_bots/$botId"
    return try {
      val currentUid = requireUserId()
      check(currentUid == uid)
      val savedRef = db.collection("users").document(uid).collection("saved_bots").document(botId)
      val existing = savedRef.get().await()
      val safeId =
        if (bot.botWaslaId.endsWith(WaslaIdPolicy.BOT_ID_SUFFIX) && bot.botWaslaId.length in 10..60) {
          bot.botWaslaId
        } else {
          WaslaIdPolicy.formatBotWaslaId(bot.botWaslaId, fallbackSeed = bot.botName)
        }
      if (existing.exists()) {
        savedRef
          .update(
            mapOf(
              "botName" to bot.botName.trim().take(50).ifBlank { "بوت وصلة" },
              "botWaslaId" to safeId,
              "category" to bot.category.trim().take(30).ifBlank { "مساعد ذكي" },
              "shortBio" to bot.shortBio.trim().take(200).ifBlank { "بوت وصلة الذكي" },
              "systemPrompt" to bot.systemPrompt.trim().take(2000).ifBlank { bot.shortBio },
              "welcomeMessage" to
                bot.welcomeMessage.trim().take(500).ifBlank { "أهلاً بك!" },
              "starterPrompts" to bot.starterPrompts.take(5),
              "avatarColorIndex" to bot.avatarColorIndex.coerceIn(0L, 5L),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      } else {
        savedRef
          .set(
            mapOf(
              "botId" to botId,
              "botName" to bot.botName.trim().take(50).ifBlank { "بوت وصلة" },
              "botWaslaId" to safeId,
              "category" to bot.category.trim().take(30).ifBlank { "مساعد ذكي" },
              "shortBio" to bot.shortBio.trim().take(200).ifBlank { "بوت وصلة الذكي" },
              "systemPrompt" to bot.systemPrompt.trim().take(2000).ifBlank { bot.shortBio },
              "welcomeMessage" to
                bot.welcomeMessage.trim().take(500).ifBlank { "أهلاً بك!" },
              "starterPrompts" to bot.starterPrompts.take(5),
              "avatarColorIndex" to bot.avatarColorIndex.coerceIn(0L, 5L),
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun removeSavedBot(uid: String, botId: String): Result<Unit> {
    val path = "users/$uid/saved_bots/$botId"
    return try {
      val currentUid = requireUserId()
      check(currentUid == uid)
      db.collection("users").document(uid).collection("saved_bots").document(botId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // ==================== WhatsApp-Style 24h Statuses ====================

  fun observeStatuses(uid: String): Flow<List<WaslaStatus>> = flow {
    require(uid.isNotBlank())
    val path = "statuses"
    val twentyFourHoursMs = 24L * 60L * 60L * 1000L
    emitAll(
      db.collection("statuses")
        .whereArrayContains("allowedUids", uid)
        .limit(60)
        .snapshots()
        .map { snapshot ->
          val cutoffMs = System.currentTimeMillis() - twentyFourHoursMs
          snapshot
            .toObjects(
              WaslaStatus::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .filter { status ->
              val createdMs = status.createdAt?.toDate()?.time
              createdMs == null || createdMs >= cutoffMs
            }
            .sortedBy { it.createdAt ?: Timestamp.now() }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun publishTextStatus(
    profile: UserProfile,
    text: String,
    backgroundColorIndex: Long,
    allowedUids: List<String>,
  ): Result<Unit> {
    val cleanText = text.trim().take(400)
    if (cleanText.isEmpty()) {
      return Result.failure(IllegalArgumentException("اكتب نصاً للحالة أولاً"))
    }
    return publishStatusInternal(
      profile = profile,
      statusType = "TEXT",
      text = cleanText,
      imageBase64 = "",
      backgroundColorIndex = backgroundColorIndex.coerceIn(0L, 5L),
      allowedUids = allowedUids,
    )
  }

  suspend fun publishImageStatus(
    profile: UserProfile,
    imageBase64: String,
    caption: String,
    allowedUids: List<String>,
  ): Result<Unit> {
    if (imageBase64.length < 10 || imageBase64.length > 260_000) {
      return Result.failure(IllegalArgumentException("تعذّر تجهيز صورة الحالة"))
    }
    return publishStatusInternal(
      profile = profile,
      statusType = "IMAGE",
      text = caption.trim().take(400),
      imageBase64 = imageBase64,
      backgroundColorIndex = 0L,
      allowedUids = allowedUids,
    )
  }

  private suspend fun publishStatusInternal(
    profile: UserProfile,
    statusType: String,
    text: String,
    imageBase64: String,
    backgroundColorIndex: Long,
    allowedUids: List<String>,
  ): Result<Unit> {
    val statusId = "status_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    val path = "statuses/$statusId"
    return try {
      val uid = requireUserId()
      check(uid == profile.userId)
      val audience = (listOf(uid) + allowedUids).distinct().take(100)
      val payload =
        mapOf(
          "authorUid" to uid,
          "authorName" to profile.displayName.trim().take(50).ifBlank { "مستخدم وصلة" },
          "authorWaslaId" to profile.waslaId.trim().take(32),
          "avatarColorIndex" to profile.avatarColorIndex.coerceIn(0L, 5L),
          "statusType" to statusType,
          "text" to text,
          "imageBase64" to imageBase64,
          "backgroundColorIndex" to backgroundColorIndex.coerceIn(0L, 5L),
          "allowedUids" to audience,
          "viewedBy" to emptyList<String>(),
          "createdAt" to FieldValue.serverTimestamp(),
        )
      db.collection("statuses").document(statusId).set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun markStatusViewed(statusId: String): Result<Unit> {
    val path = "statuses/$statusId"
    return try {
      val uid = requireUserId()
      db.collection("statuses").document(statusId).update("viewedBy", FieldValue.arrayUnion(uid)).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteStatus(statusId: String): Result<Unit> {
    val path = "statuses/$statusId"
    return try {
      requireUserId()
      db.collection("statuses").document(statusId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // ==================== Voice & Video Call Signaling ====================

  fun observeUserCalls(uid: String): Flow<List<WaslaCall>> = flow {
    require(uid.isNotBlank())
    val path = "calls"
    emitAll(
      db.collection("calls")
        .whereArrayContains("participantIds", uid)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              WaslaCall::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeCall(callId: String, uid: String): Flow<WaslaCall?> = flow {
    require(callId.isNotBlank() && uid.isNotBlank())
    val path = "calls/$callId"
    emitAll(
      db.collection("calls")
        .document(callId)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(
              WaslaCall::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          } else null
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  suspend fun createCall(
    callId: String,
    callerProfile: UserProfile,
    calleeUid: String,
    calleeName: String,
    callType: String,
    offerSdp: String,
  ): Result<Unit> {
    val path = "calls/$callId"
    return try {
      val uid = requireUserId()
      check(uid == callerProfile.userId)
      if (calleeUid.isBlank() || calleeUid == uid) {
        return Result.failure(IllegalArgumentException("بيانات الطرف الآخر غير صالحة للمكالمة"))
      }
      val participants = listOf(uid, calleeUid).sorted()
      val payload =
        mapOf(
          "callerUid" to uid,
          "callerName" to callerProfile.displayName.trim().take(50).ifBlank { "مستخدم وصلة" },
          "callerWaslaId" to callerProfile.waslaId.trim().take(32),
          "calleeUid" to calleeUid,
          "calleeName" to calleeName.trim().take(50).ifBlank { "مستخدم وصلة" },
          "participantIds" to participants,
          "callType" to if (callType == "VIDEO") "VIDEO" else "AUDIO",
          "status" to "RINGING",
          "offerSdp" to offerSdp.take(30_000),
          "answerSdp" to "",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      db.collection("calls").document(callId).set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun answerCall(callId: String, answerSdp: String): Result<Unit> {
    val path = "calls/$callId"
    return try {
      requireUserId()
      db.collection("calls")
        .document(callId)
        .update(
          mapOf(
            "answerSdp" to answerSdp.take(30_000),
            "status" to "ACTIVE",
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateCallStatus(callId: String, status: String): Result<Unit> {
    val path = "calls/$callId"
    return try {
      requireUserId()
      db.collection("calls")
        .document(callId)
        .update(
          mapOf(
            "status" to status,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun addIceCandidate(
    callId: String,
    participantIds: List<String>,
    sdpMid: String,
    sdpMLineIndex: Int,
    sdp: String,
  ): Result<Unit> {
    val candId = "cand_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    val path = "calls/$callId/candidates/$candId"
    return try {
      val uid = requireUserId()
      val payload =
        mapOf(
          "senderUid" to uid,
          "participantIds" to participantIds,
          "sdpMid" to sdpMid.take(64),
          "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 20),
          "sdp" to sdp.take(2048),
          "createdAt" to FieldValue.serverTimestamp(),
        )
      db.collection("calls")
        .document(callId)
        .collection("candidates")
        .document(candId)
        .set(payload)
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  fun observeIceCandidates(callId: String, uid: String): Flow<List<IceCandidateRecord>> = flow {
    require(callId.isNotBlank() && uid.isNotBlank())
    val path = "calls/$callId/candidates"
    emitAll(
      db.collection("calls")
        .document(callId)
        .collection("candidates")
        .whereArrayContains("participantIds", uid)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            IceCandidateRecord::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }
}

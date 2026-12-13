package com.example.data.local

import kotlinx.coroutines.flow.Flow

class ChatRepository(private val chatDao: ChatDao) {
  val conversations: Flow<List<PeerDeviceEntity>> = chatDao.observeAllPeers()

  fun observePeer(address: String): Flow<PeerDeviceEntity?> = chatDao.observePeer(address)

  fun observeMessages(peerAddress: String): Flow<List<ChatMessageEntity>> =
    chatDao.observeMessagesForPeer(peerAddress)

  suspend fun ensurePeer(address: String, hardwareName: String) {
    val existing = chatDao.getPeerByAddress(address)
    if (existing == null) {
      chatDao.upsertPeer(PeerDeviceEntity(address = address, hardwareName = hardwareName))
    } else if (hardwareName.isNotBlank() && hardwareName != existing.hardwareName) {
      chatDao.updateHardwareName(address, hardwareName)
    }
  }

  suspend fun saveOutgoingMessage(
    messageId: String,
    peerAddress: String,
    peerName: String,
    text: String,
    imageBase64: String? = null,
    status: MessageStatus = MessageStatus.SENDING,
    replyToId: String? = null,
    replyToSender: String? = null,
    replyToText: String? = null,
    messageType: String = if (imageBase64 != null) "IMAGE" else "TEXT",
    fileName: String? = null,
    fileMimeType: String? = null,
    fileSizeBytes: Long = 0L,
    mediaBase64: String? = null,
    audioDurationMs: Long = 0L,
  ) {
    ensurePeer(peerAddress, peerName)
    val now = System.currentTimeMillis()
    chatDao.insertMessage(
      ChatMessageEntity(
        messageId = messageId,
        peerAddress = peerAddress,
        senderRole = MessageSender.ME.name,
        text = text,
        imageBase64 = imageBase64,
        timestamp = now,
        status = status.name,
        replyToId = replyToId,
        replyToSender = replyToSender,
        replyToText = replyToText,
        messageType = messageType,
        fileName = fileName,
        fileMimeType = fileMimeType,
        fileSizeBytes = fileSizeBytes,
        mediaBase64 = mediaBase64,
        audioDurationMs = audioDurationMs,
      )
    )
    val preview = buildPreview(messageType, text, imageBase64, fileName)
    chatDao.updatePeerLastMessage(
      address = peerAddress,
      preview = preview,
      timestamp = now,
      unreadDelta = 0,
    )
  }

  suspend fun saveIncomingMessage(
    messageId: String,
    peerAddress: String,
    peerName: String,
    text: String,
    imageBase64: String? = null,
    timestamp: Long,
    isCurrentlyViewing: Boolean,
    replyToId: String? = null,
    replyToSender: String? = null,
    replyToText: String? = null,
    messageType: String = if (imageBase64 != null) "IMAGE" else "TEXT",
    fileName: String? = null,
    fileMimeType: String? = null,
    fileSizeBytes: Long = 0L,
    mediaBase64: String? = null,
    audioDurationMs: Long = 0L,
  ) {
    ensurePeer(peerAddress, peerName)
    val inserted =
      chatDao.insertMessage(
        ChatMessageEntity(
          messageId = messageId,
          peerAddress = peerAddress,
          senderRole = MessageSender.PEER.name,
          text = text,
          imageBase64 = imageBase64,
          timestamp = timestamp,
          status = MessageStatus.DELIVERED.name,
          replyToId = replyToId,
          replyToSender = replyToSender,
          replyToText = replyToText,
          messageType = messageType,
          fileName = fileName,
          fileMimeType = fileMimeType,
          fileSizeBytes = fileSizeBytes,
          mediaBase64 = mediaBase64,
          audioDurationMs = audioDurationMs,
        )
      )
    if (inserted != -1L) {
      val preview = buildPreview(messageType, text, imageBase64, fileName)
      chatDao.updatePeerLastMessage(
        address = peerAddress,
        preview = preview,
        timestamp = timestamp,
        unreadDelta = if (isCurrentlyViewing) 0 else 1,
      )
    }
  }

  suspend fun saveSystemEvent(peerAddress: String, peerName: String, text: String) {
    ensurePeer(peerAddress, peerName)
    val now = System.currentTimeMillis()
    chatDao.insertMessage(
      ChatMessageEntity(
        messageId = "sys_${now}_${kotlin.random.Random.nextInt(1000, 9999)}",
        peerAddress = peerAddress,
        senderRole = MessageSender.SYSTEM.name,
        text = text,
        timestamp = now,
        status = MessageStatus.DELIVERED.name,
      )
    )
  }

  suspend fun updateMessageStatus(messageId: String, status: MessageStatus) {
    chatDao.updateMessageStatus(messageId, status.name)
  }

  suspend fun getMessageById(messageId: String): ChatMessageEntity? =
    chatDao.getMessageById(messageId)

  suspend fun deleteMessageForMe(messageId: String, peerAddress: String) {
    chatDao.deleteMessageById(messageId)
    refreshPeerPreview(peerAddress)
  }

  suspend fun markMessageDeletedForEveryone(messageId: String, peerAddress: String? = null) {
    val resolvedAddress = peerAddress ?: chatDao.getMessageById(messageId)?.peerAddress
    chatDao.markDeletedForEveryone(messageId)
    if (resolvedAddress != null) {
      refreshPeerPreview(resolvedAddress)
    }
  }

  suspend fun updateMessageReaction(messageId: String, emoji: String?) {
    chatDao.updateMessageReaction(messageId, emoji?.takeIf { it.isNotBlank() })
  }

  private fun buildPreview(
    messageType: String,
    text: String,
    imageBase64: String?,
    fileName: String?,
  ): String =
    when {
      messageType == "VOICE" -> "🎤 رسالة صوتية"
      messageType == "FILE" -> "📎 ${fileName?.ifBlank { "ملف مرفق" } ?: "ملف مرفق"}"
      imageBase64 != null && text.isBlank() -> "📷 صورة"
      imageBase64 != null -> "📷 $text"
      else -> text
    }

  private suspend fun refreshPeerPreview(peerAddress: String) {
    val latest = chatDao.getLatestNonSystemMessage(peerAddress)
    val preview =
      when {
        latest == null -> ""
        latest.deletedForEveryone -> "تم حذف هذه الرسالة"
        else -> buildPreview(latest.messageType, latest.text, latest.imageBase64, latest.fileName)
      }
    val ts = latest?.timestamp ?: System.currentTimeMillis()
    chatDao.updatePeerLastMessage(
      address = peerAddress,
      preview = preview,
      timestamp = ts,
      unreadDelta = 0,
    )
  }

  suspend fun markPeerRead(address: String) {
    chatDao.clearUnreadCount(address)
  }

  suspend fun renamePeer(address: String, alias: String?) {
    chatDao.updatePeerAlias(address, alias?.trim()?.takeIf { it.isNotBlank() })
  }

  suspend fun deletePeer(address: String) {
    chatDao.deletePeer(address)
  }

  suspend fun deleteAllChats() {
    chatDao.deleteAllPeers()
  }
}

package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
  @Query("SELECT * FROM peer_devices ORDER BY lastMessageTimestamp DESC")
  fun observeAllPeers(): Flow<List<PeerDeviceEntity>>

  @Query("SELECT * FROM peer_devices WHERE address = :address LIMIT 1")
  fun observePeer(address: String): Flow<PeerDeviceEntity?>

  @Query("SELECT * FROM peer_devices WHERE address = :address LIMIT 1")
  suspend fun getPeerByAddress(address: String): PeerDeviceEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPeer(peer: PeerDeviceEntity)

  @Query("UPDATE peer_devices SET customAlias = :alias WHERE address = :address")
  suspend fun updatePeerAlias(address: String, alias: String?)

  @Query("UPDATE peer_devices SET hardwareName = :name WHERE address = :address")
  suspend fun updateHardwareName(address: String, name: String)

  @Query("UPDATE peer_devices SET unreadCount = 0 WHERE address = :address")
  suspend fun clearUnreadCount(address: String)

  @Query(
    """
        UPDATE peer_devices 
        SET lastMessagePreview = :preview, 
            lastMessageTimestamp = :timestamp,
            unreadCount = unreadCount + :unreadDelta
        WHERE address = :address
        """
  )
  suspend fun updatePeerLastMessage(
    address: String,
    preview: String,
    timestamp: Long,
    unreadDelta: Int,
  )

  @Query("DELETE FROM peer_devices WHERE address = :address")
  suspend fun deletePeer(address: String)

  @Query("DELETE FROM peer_devices")
  suspend fun deleteAllPeers()

  @Query("SELECT * FROM chat_messages WHERE peerAddress = :peerAddress ORDER BY timestamp ASC, id ASC")
  fun observeMessagesForPeer(peerAddress: String): Flow<List<ChatMessageEntity>>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMessage(message: ChatMessageEntity): Long

  @Query("UPDATE chat_messages SET status = :status WHERE messageId = :messageId")
  suspend fun updateMessageStatus(messageId: String, status: String)

  @Query("SELECT * FROM chat_messages WHERE messageId = :messageId LIMIT 1")
  suspend fun getMessageById(messageId: String): ChatMessageEntity?

  @Query("DELETE FROM chat_messages WHERE messageId = :messageId")
  suspend fun deleteMessageById(messageId: String)

  @Query(
    """
    UPDATE chat_messages
    SET deletedForEveryone = 1,
        text = '',
        imageBase64 = NULL,
        mediaBase64 = NULL,
        fileName = NULL,
        fileMimeType = NULL,
        fileSizeBytes = 0,
        audioDurationMs = 0,
        messageType = 'TEXT',
        replyToId = NULL,
        replyToSender = NULL,
        replyToText = NULL,
        reactionEmoji = NULL
    WHERE messageId = :messageId
    """
  )
  suspend fun markDeletedForEveryone(messageId: String)

  @Query("UPDATE chat_messages SET reactionEmoji = :emoji WHERE messageId = :messageId")
  suspend fun updateMessageReaction(messageId: String, emoji: String?)

  @Query(
    """
    SELECT * FROM chat_messages
    WHERE peerAddress = :peerAddress AND senderRole != 'SYSTEM'
    ORDER BY timestamp DESC, id DESC
    LIMIT 1
    """
  )
  suspend fun getLatestNonSystemMessage(peerAddress: String): ChatMessageEntity?
}

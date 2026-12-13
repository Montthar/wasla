package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MessageSender {
  ME,
  PEER,
  SYSTEM,
}

enum class MessageStatus {
  SENDING,
  SENT,
  DELIVERED,
  FAILED,
}

@Entity(
  tableName = "chat_messages",
  foreignKeys =
    [
      ForeignKey(
        entity = PeerDeviceEntity::class,
        parentColumns = ["address"],
        childColumns = ["peerAddress"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["peerAddress"]), Index(value = ["messageId"], unique = true)],
)
data class ChatMessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val messageId: String,
  val peerAddress: String,
  val senderRole: String,
  val text: String,
  val imageBase64: String? = null,
  val timestamp: Long = System.currentTimeMillis(),
  val status: String = MessageStatus.SENT.name,
  val replyToId: String? = null,
  val replyToSender: String? = null,
  val replyToText: String? = null,
  val reactionEmoji: String? = null,
  val deletedForEveryone: Boolean = false,
  val messageType: String = "TEXT",
  val fileName: String? = null,
  val fileMimeType: String? = null,
  val fileSizeBytes: Long = 0L,
  val mediaBase64: String? = null,
  val audioDurationMs: Long = 0L,
)

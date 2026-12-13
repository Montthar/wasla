package com.example.bluetooth

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import org.json.JSONObject

sealed interface WirePacket {
  data class Hello(val senderName: String) : WirePacket

  data class Message(
    val id: String,
    val text: String,
    val imageBase64: String? = null,
    val timestamp: Long,
    val replyToId: String? = null,
    val replyToSender: String? = null,
    val replyToText: String? = null,
    val messageType: String = if (imageBase64 != null) "IMAGE" else "TEXT",
    val fileName: String? = null,
    val fileMimeType: String? = null,
    val fileSizeBytes: Long = 0L,
    val mediaBase64: String? = null,
    val audioDurationMs: Long = 0L,
  ) : WirePacket

  data class Ack(val id: String) : WirePacket

  data class Typing(val isTyping: Boolean) : WirePacket

  data class DeleteMessage(val id: String) : WirePacket

  data class Reaction(val id: String, val emoji: String) : WirePacket
}

object WireCodec {
  private const val MAX_FRAME_BYTES = 1024 * 1024 // 1 MB safety cap

  fun encodeJson(packet: WirePacket): String {
    val json = JSONObject()
    when (packet) {
      is WirePacket.Hello -> {
        json.put("type", "HELLO")
        json.put("senderName", packet.senderName)
      }
      is WirePacket.Message -> {
        json.put("type", "MSG")
        json.put("id", packet.id)
        json.put("text", packet.text)
        json.put("messageType", packet.messageType)
        if (packet.imageBase64 != null) {
          json.put("imageBase64", packet.imageBase64)
        }
        if (packet.mediaBase64 != null) {
          json.put("mediaBase64", packet.mediaBase64)
        }
        if (packet.fileName != null) {
          json.put("fileName", packet.fileName)
        }
        if (packet.fileMimeType != null) {
          json.put("fileMimeType", packet.fileMimeType)
        }
        if (packet.fileSizeBytes > 0L) {
          json.put("fileSizeBytes", packet.fileSizeBytes)
        }
        if (packet.audioDurationMs > 0L) {
          json.put("audioDurationMs", packet.audioDurationMs)
        }
        if (packet.replyToId != null) {
          json.put("replyToId", packet.replyToId)
        }
        if (packet.replyToSender != null) {
          json.put("replyToSender", packet.replyToSender)
        }
        if (packet.replyToText != null) {
          json.put("replyToText", packet.replyToText)
        }
        json.put("timestamp", packet.timestamp)
      }
      is WirePacket.Ack -> {
        json.put("type", "ACK")
        json.put("id", packet.id)
      }
      is WirePacket.Typing -> {
        json.put("type", "TYPING")
        json.put("isTyping", packet.isTyping)
      }
      is WirePacket.DeleteMessage -> {
        json.put("type", "DEL")
        json.put("id", packet.id)
      }
      is WirePacket.Reaction -> {
        json.put("type", "REACT")
        json.put("id", packet.id)
        json.put("emoji", packet.emoji)
      }
    }
    return json.toString()
  }

  fun decodeJson(raw: String): WirePacket? {
    return try {
      val json = JSONObject(raw)
      when (json.optString("type")) {
        "HELLO" -> WirePacket.Hello(senderName = json.optString("senderName"))
        "MSG" -> {
          val id = json.optString("id")
          if (id.isBlank()) return null
          val image =
            if (json.has("imageBase64") && !json.isNull("imageBase64")) {
              json.optString("imageBase64").takeIf { it.isNotBlank() }
            } else null
          val media =
            if (json.has("mediaBase64") && !json.isNull("mediaBase64")) {
              json.optString("mediaBase64").takeIf { it.isNotBlank() }
            } else null
          val fileName =
            if (json.has("fileName") && !json.isNull("fileName")) {
              json.optString("fileName").takeIf { it.isNotBlank() }
            } else null
          val fileMime =
            if (json.has("fileMimeType") && !json.isNull("fileMimeType")) {
              json.optString("fileMimeType").takeIf { it.isNotBlank() }
            } else null
          val replyId =
            if (json.has("replyToId") && !json.isNull("replyToId")) {
              json.optString("replyToId").takeIf { it.isNotBlank() }
            } else null
          val replySender =
            if (json.has("replyToSender") && !json.isNull("replyToSender")) {
              json.optString("replyToSender").takeIf { it.isNotBlank() }
            } else null
          val replyText =
            if (json.has("replyToText") && !json.isNull("replyToText")) {
              json.optString("replyToText").takeIf { it.isNotBlank() }
            } else null
          val defaultType = if (image != null) "IMAGE" else "TEXT"
          WirePacket.Message(
            id = id,
            text = json.optString("text", ""),
            imageBase64 = image,
            timestamp = json.optLong("timestamp", System.currentTimeMillis()),
            replyToId = replyId,
            replyToSender = replySender,
            replyToText = replyText,
            messageType = json.optString("messageType", defaultType).ifBlank { defaultType },
            fileName = fileName,
            fileMimeType = fileMime,
            fileSizeBytes = json.optLong("fileSizeBytes", 0L),
            mediaBase64 = media,
            audioDurationMs = json.optLong("audioDurationMs", 0L),
          )
        }
        "ACK" -> {
          val id = json.optString("id")
          if (id.isBlank()) null else WirePacket.Ack(id = id)
        }
        "TYPING" -> WirePacket.Typing(isTyping = json.optBoolean("isTyping", false))
        "DEL" -> {
          val id = json.optString("id")
          if (id.isBlank()) null else WirePacket.DeleteMessage(id = id)
        }
        "REACT" -> {
          val id = json.optString("id")
          if (id.isBlank()) null else WirePacket.Reaction(id = id, emoji = json.optString("emoji", ""))
        }
        else -> null
      }
    } catch (_: Exception) {
      null
    }
  }

  @Throws(IOException::class)
  fun writePacket(outputStream: OutputStream, packet: WirePacket) {
    val payload = encodeJson(packet).toByteArray(Charsets.UTF_8)
    if (payload.size > MAX_FRAME_BYTES) {
      throw IOException("Packet size ${payload.size} exceeds max limit $MAX_FRAME_BYTES")
    }
    val dataOut = DataOutputStream(outputStream)
    dataOut.writeInt(payload.size)
    dataOut.write(payload)
    dataOut.flush()
  }

  @Throws(IOException::class)
  fun readPacket(inputStream: InputStream): WirePacket? {
    val dataIn = DataInputStream(inputStream)
    val length =
      try {
        dataIn.readInt()
      } catch (_: EOFException) {
        return null
      }
    if (length <= 0 || length > MAX_FRAME_BYTES) {
      throw IOException("Invalid frame length: $length")
    }
    val buffer = ByteArray(length)
    dataIn.readFully(buffer)
    return decodeJson(String(buffer, Charsets.UTF_8))
  }
}

package com.example.bluetooth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ImageCompressor {
  private const val MAX_DIM = 480
  private const val MAX_BASE64_CHARS = 180_000

  suspend fun uriToCompressedBase64(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
      try {
        val original =
          context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
          } ?: return@withContext null

        val scale =
          minOf(
            MAX_DIM.toFloat() / original.width.coerceAtLeast(1),
            MAX_DIM.toFloat() / original.height.coerceAtLeast(1),
            1f,
          )
        val targetW = (original.width * scale).toInt().coerceAtLeast(1)
        val targetH = (original.height * scale).toInt().coerceAtLeast(1)
        val scaled =
          if (scale < 1f) Bitmap.createScaledBitmap(original, targetW, targetH, true) else original

        var quality = 72
        var encoded: String
        do {
          val baos = ByteArrayOutputStream()
          scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
          encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
          quality -= 12
        } while (encoded.length > MAX_BASE64_CHARS && quality >= 24)

        if (scaled !== original) {
          scaled.recycle()
        }
        original.recycle()

        encoded.takeIf { it.length <= MAX_BASE64_CHARS }
      } catch (_: Exception) {
        null
      }
    }

  fun decodeBase64ToBitmap(base64: String): Bitmap? {
    return try {
      val bytes = Base64.decode(base64, Base64.DEFAULT)
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
      null
    }
  }

  suspend fun uriToScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? =
    withContext(Dispatchers.IO) {
      try {
        val original =
          context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
          } ?: return@withContext null

        val scale =
          minOf(
            maxDim.toFloat() / original.width.coerceAtLeast(1),
            maxDim.toFloat() / original.height.coerceAtLeast(1),
            1f,
          )
        if (scale >= 1f) {
          original
        } else {
          val targetW = (original.width * scale).toInt().coerceAtLeast(1)
          val targetH = (original.height * scale).toInt().coerceAtLeast(1)
          val scaled = Bitmap.createScaledBitmap(original, targetW, targetH, true)
          original.recycle()
          scaled
        }
      } catch (_: Exception) {
        null
      }
    }
}

package com.example.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class FileAttachmentPayload(
  val fileName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val base64: String,
)

sealed interface FileReadResult {
  data class Success(val payload: FileAttachmentPayload) : FileReadResult

  data class TooLarge(val sizeBytes: Long, val maxBytes: Long) : FileReadResult

  data object Failed : FileReadResult
}

object MediaAttachmentHelper {
  const val MAX_RAW_FILE_BYTES = 420_000L

  suspend fun readFileAttachment(context: Context, uri: Uri): FileReadResult =
    withContext(Dispatchers.IO) {
      try {
        val resolver = context.contentResolver
        var displayName = ""
        var reportedSize = -1L

        resolver.query(uri, null, null, null, null)?.use { cursor ->
          if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty()
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
          }
        }

        if (reportedSize > MAX_RAW_FILE_BYTES) {
          return@withContext FileReadResult.TooLarge(reportedSize, MAX_RAW_FILE_BYTES)
        }

        val mimeType =
          resolver.getType(uri)?.takeIf { it.isNotBlank() }
            ?: guessMimeTypeFromName(displayName)
            ?: "application/octet-stream"

        val finalName =
          displayName.trim().ifBlank {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
            "file_${System.currentTimeMillis()}.$ext"
          }.take(180)

        val bytes =
          resolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(8192)
            val baos = ByteArrayOutputStream()
            var total = 0L
            while (true) {
              val read = input.read(buffer)
              if (read <= 0) break
              total += read
              if (total > MAX_RAW_FILE_BYTES) {
                return@withContext FileReadResult.TooLarge(total, MAX_RAW_FILE_BYTES)
              }
              baos.write(buffer, 0, read)
            }
            baos.toByteArray()
          } ?: return@withContext FileReadResult.Failed

        if (bytes.isEmpty()) return@withContext FileReadResult.Failed

        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        FileReadResult.Success(
          FileAttachmentPayload(
            fileName = finalName,
            mimeType = mimeType,
            sizeBytes = bytes.size.toLong(),
            base64 = encoded,
          )
        )
      } catch (_: Exception) {
        FileReadResult.Failed
      }
    }

  suspend fun openBase64File(
    context: Context,
    base64: String,
    fileName: String,
    mimeType: String,
  ): Boolean =
    withContext(Dispatchers.IO) {
      try {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        if (bytes.isEmpty()) return@withContext false

        val dir = File(context.cacheDir, "shared_files").apply { mkdirs() }
        val safeName =
          fileName.replace(Regex("[/\\\\:*?\"<>|]"), "_").ifBlank { "attachment.bin" }
        val outFile = File(dir, "${System.currentTimeMillis()}_$safeName")
        outFile.writeBytes(bytes)

        val contentUri =
          FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val resolvedMime =
          mimeType.takeIf { it.isNotBlank() }
            ?: guessMimeTypeFromName(safeName)
            ?: "*/*"

        val viewIntent =
          Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        val chooser =
          Intent.createChooser(viewIntent, safeName).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        withContext(Dispatchers.Main) { context.startActivity(chooser) }
        true
      } catch (_: Exception) {
        false
      }
    }

  fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    return when {
      bytes < 1024L -> "$bytes B"
      bytes < 1024L * 1024L -> "${(bytes / 1024.0).let { "%.1f".format(it) }} KB"
      else -> "${(bytes / (1024.0 * 1024.0)).let { "%.2f".format(it) }} MB"
    }
  }

  private fun guessMimeTypeFromName(name: String): String? {
    val ext = name.substringAfterLast('.', "").lowercase()
    if (ext.isBlank()) return null
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
  }
}

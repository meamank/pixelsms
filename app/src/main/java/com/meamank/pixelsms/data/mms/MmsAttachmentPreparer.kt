package com.meamank.pixelsms.data.mms

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.meamank.pixelsms.data.messages.MAX_MESSAGE_ATTACHMENTS
import com.meamank.pixelsms.data.messages.OutgoingAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

/** A user-facing attachment problem that should be shown verbatim in the composer. */
class MmsAttachmentException(message: String) : Exception(message)

/**
 * Copies and, for photos, downsizes attachments until the whole MMS fits the
 * carrier's maximum message size. The composer only holds document URIs; the
 * bytes are read once here and then stored in the MMS provider.
 */
internal class MmsAttachmentPreparer(
    private val context: Context,
    private val maxTotalBytes: Int,
) {
    suspend fun prepare(attachments: List<OutgoingAttachment>): List<OutgoingMmsPart> =
        withContext(Dispatchers.IO) {
            if (attachments.size > MAX_MESSAGE_ATTACHMENTS) {
                throw MmsAttachmentException("Attach at most $MAX_MESSAGE_ATTACHMENTS items.")
            }
            if (attachments.isEmpty()) return@withContext emptyList()
            // Text and SMIL parts need a small slice of the carrier limit too.
            val budget = ((maxTotalBytes - TEXT_OVERHEAD_BYTES) / attachments.size)
                .coerceAtLeast(MIN_PART_BYTES)
            val parts = attachments.map { prepareOne(it, budget) }
            val total = parts.sumOf { it.bytes.size } + TEXT_OVERHEAD_BYTES
            if (total > maxTotalBytes) {
                throw MmsAttachmentException(
                    "These attachments are too large to send as one MMS. " +
                        "Remove one or choose a smaller file.",
                )
            }
            parts
        }

    private fun prepareOne(attachment: OutgoingAttachment, budget: Int): OutgoingMmsPart {
        val resolver = context.contentResolver
        val mime = attachment.mimeType.takeIf(String::isNotBlank)
            ?: resolver.getType(attachment.uri)
            ?: "application/octet-stream"
        val name = attachment.name?.takeIf(String::isNotBlank) ?: displayName(attachment.uri)
        val raw = readAtMost(attachment.uri, MAX_RAW_BYTES)
        if (raw.isEmpty()) throw MmsAttachmentException("“${name ?: "That file"}” is empty or unreadable.")
        if (!mime.startsWith("image/")) {
            if (raw.size > budget) throw MmsAttachmentException(tooLargeMessage(name))
            return OutgoingMmsPart(mime, name, raw)
        }
        val (bytes, outputMime) = compressImage(raw, budget, mime)
        if (bytes.size > budget) throw MmsAttachmentException(tooLargeMessage(name))
        return OutgoingMmsPart(outputMime, name, bytes)
    }

    /** Repeatedly lowers JPEG quality and then the pixel budget until it fits. */
    private fun compressImage(raw: ByteArray, budget: Int, originalMime: String): Pair<ByteArray, String> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            // Formats such as some HEIC files cannot be decoded here; the raw
            // bytes are used and the caller's size check decides whether they fit.
            return raw to originalMime
        }
        var target = MAX_IMAGE_EDGE
        while (target >= MIN_IMAGE_EDGE) {
            var sample = 1
            while (bounds.outWidth / sample > target || bounds.outHeight / sample > target) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(
                raw,
                0,
                raw.size,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )
            if (decoded != null) {
                val bitmap = applyExifOrientation(decoded, raw)
                try {
                    for (quality in intArrayOf(88, 76, 64, 52, 40)) {
                        val output = ByteArrayOutputStream()
                        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
                        if (output.size() <= budget) return output.toByteArray() to "image/jpeg"
                    }
                } finally {
                    bitmap.recycle()
                }
            }
            target = target * 3 / 4
        }
        // Last resort: send the original bytes and let the size check reject it.
        return raw to originalMime
    }

    /** Camera photos carry their rotation in EXIF, not in the pixels. */
    private fun applyExifOrientation(bitmap: Bitmap, raw: ByteArray): Bitmap {
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(raw)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrNull()
        if (rotated != null && rotated !== bitmap) bitmap.recycle()
        return rotated ?: bitmap
    }

    private fun displayName(uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0)?.takeIf(String::isNotBlank) else null
                }
        }.getOrNull()

    private fun readAtMost(uri: Uri, maximum: Int): ByteArray {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw MmsAttachmentException("The selected file could not be opened.")
        return input.use {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = it.read(buffer)
                if (count < 0) break
                if (count == 0) throw IOException("Attachment stream made no progress")
                output.write(buffer, 0, count)
                if (output.size() > maximum) throw MmsAttachmentException(tooLargeMessage(null))
            }
            output.toByteArray()
        }
    }

    private fun tooLargeMessage(name: String?): String =
        if (name == null) "That attachment is too large to send as one MMS."
        else "“$name” is too large to send as one MMS. Choose a smaller file."

    private companion object {
        const val TEXT_OVERHEAD_BYTES = 8 * 1024
        const val MIN_PART_BYTES = 24 * 1024
        const val MAX_RAW_BYTES = 32 * 1024 * 1024
        const val MAX_IMAGE_EDGE = 1600
        const val MIN_IMAGE_EDGE = 480
    }
}

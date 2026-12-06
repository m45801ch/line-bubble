package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class IncomingAttachment(
    val bitmap: Bitmap? = null,
    val uri: Uri? = null,
    val mimeType: String? = null,
    val kind: AttachmentKind = AttachmentKind.PHOTO,
    val width: Int = 0,
    val height: Int = 0,
)

data class PreparedAttachment(
    val bytes: ByteArray,
    val mimeType: String,
    val kind: AttachmentKind,
    val width: Int,
    val height: Int,
    val hash: String,
    val fallbackText: String,
)

class AttachmentStore(
    private val context: Context,
    private val dir: File,
) {
    init {
        dir.mkdirs()
    }

    suspend fun prepare(incoming: IncomingAttachment): PreparedAttachment? = withContext(Dispatchers.IO) {
        val bitmap = incoming.bitmap ?: incoming.uri?.let(::decodeUri) ?: return@withContext null
        val kind = resolveKind(incoming, bitmap)
        val maxSize = if (kind == AttachmentKind.STICKER) 512 else 1600
        val scaled = downscale(bitmap, maxSize)
        val format = if (kind == AttachmentKind.STICKER) {
            Bitmap.CompressFormat.PNG
        } else {
            Bitmap.CompressFormat.JPEG
        }
        var bytes = compress(scaled, format, 85)
        if (bytes != null && bytes.size > MAX_BYTES && format == Bitmap.CompressFormat.JPEG) {
            bytes = compress(scaled, format, 70)
        }
        if (bytes == null || bytes.size > MAX_BYTES) return@withContext null
        PreparedAttachment(
            bytes = bytes,
            mimeType = if (format == Bitmap.CompressFormat.PNG) "image/png" else "image/jpeg",
            kind = kind,
            width = scaled.width,
            height = scaled.height,
            hash = contentHash(scaled),
            fallbackText = if (kind == AttachmentKind.STICKER) "貼圖" else "照片",
        )
    }

    suspend fun write(prepared: PreparedAttachment): String? = withContext(Dispatchers.IO) {
        val extension = if (prepared.mimeType == "image/png") "png" else "jpg"
        val name = "${UUID.randomUUID()}.$extension"
        runCatching {
            dir.mkdirs()
            File(dir, name).writeBytes(prepared.bytes)
        }.getOrNull()?.let { name }
    }

    suspend fun delete(path: String) = withContext(Dispatchers.IO) {
        file(path)?.delete()
        Unit
    }

    suspend fun deleteAll(paths: Collection<String>) = withContext(Dispatchers.IO) {
        paths.forEach { file(it)?.delete() }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
    }

    suspend fun pruneOrphans(referencedPaths: Set<String>) = withContext(Dispatchers.IO) {
        dir.listFiles()
            ?.filter { it.isFile && it.name !in referencedPaths }
            ?.forEach { it.delete() }
    }

    fun file(path: String): File? {
        if (path.isBlank()) return null
        val base = dir.canonicalFile
        val resolved = File(dir, path).canonicalFile
        return resolved.takeIf { it.path.startsWith(base.path + File.separator) }
    }

    private fun resolveKind(incoming: IncomingAttachment, bitmap: Bitmap): AttachmentKind {
        if (incoming.kind == AttachmentKind.STICKER && bitmap.hasAlpha()) return AttachmentKind.STICKER
        return AttachmentKind.PHOTO
    }

    private fun decodeUri(uri: Uri): Bitmap? {
        if (uri.scheme !in setOf("content", "file", "android.resource")) return null
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_SOURCE_BYTES) return@use null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        }.getOrNull() ?: return null
        return decodeSampled(bytes)
    }

    private fun decodeSampled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > 1600 || bounds.outHeight / sampleSize > 1600) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }.getOrNull()
    }

    private fun downscale(source: Bitmap, maxSize: Int): Bitmap {
        if (source.width <= maxSize && source.height <= maxSize) return source
        val scale = minOf(maxSize.toFloat() / source.width, maxSize.toFloat() / source.height)
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    private fun compress(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val source = if (format == Bitmap.CompressFormat.JPEG && bitmap.hasAlpha()) {
            Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { flattened ->
                Canvas(flattened).apply {
                    drawColor(Color.WHITE)
                    drawBitmap(bitmap, null, Rect(0, 0, flattened.width, flattened.height), null)
                }
            }
        } else {
            bitmap
        }
        val success = runCatching { source.compress(format, quality, output) }.getOrDefault(false)
        return if (success) output.toByteArray() else null
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /**
     * Hash of the scaled pixel content, so two different pictures never share a hash
     * even when their encoded bytes differ only by container metadata.
     */
    private fun contentHash(bitmap: Bitmap): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val buffer = java.nio.ByteBuffer.allocate(pixels.size * 4)
        pixels.forEach { buffer.putInt(it) }
        return digest.digest(buffer.array()).joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_BYTES = 4 * 1024 * 1024
        private const val MAX_SOURCE_BYTES = 20 * 1024 * 1024
    }
}

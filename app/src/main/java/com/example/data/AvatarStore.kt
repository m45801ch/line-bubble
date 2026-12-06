package com.example.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class AvatarStore(
    private val cacheDir: File? = null,
) {
    private val cache = object : LruCache<String, Bitmap>(128) {}
    private val _version = MutableStateFlow(0L)
    val versionFlow: StateFlow<Long> = _version.asStateFlow()

    init {
        cacheDir?.mkdirs()
    }

    fun put(conversationKey: String, bitmap: Bitmap?) {
        if (bitmap == null || bitmap.isRecycled) return
        val normalized = downscaleIfNeeded(bitmap, maxSizePx = 160)
        cache.put(conversationKey, normalized)
        persistToDisk(conversationKey, normalized)
        _version.value = _version.value + 1L
    }

    fun get(conversationKey: String): Bitmap? {
        val cached = cache.get(conversationKey)
        if (cached != null && !cached.isRecycled) {
            return cached
        }
        val fromDisk = loadFromDisk(conversationKey)
        if (fromDisk != null && !fromDisk.isRecycled) {
            cache.put(conversationKey, fromDisk)
            return fromDisk
        }
        return null
    }

    fun snapshotForKeys(keys: Collection<String>): Map<String, Bitmap> {
        if (keys.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, Bitmap>(keys.size)
        for (key in keys) {
            val bmp = get(key)
            if (bmp != null) {
                result[key] = bmp
            }
        }
        return result
    }

    fun remove(conversationKey: String) {
        cache.remove(conversationKey)
        fileForKey(conversationKey)?.let { file ->
            if (file.exists()) {
                file.delete()
            }
        }
        _version.value = _version.value + 1L
    }

    /**
     * 移除指定對話下所有群組成員的頭像快取。
     *
     * 當來源 App 通知沒有提供成員個人頭像時，App 不再把「群組圖」當成員頭像儲存；
     * 這個方法用來清掉舊版本可能已寫入的群組圖，讓 UI 改以姓名首字母顯示。
     */
    fun removeMemberAvatars(conversationKey: String, memberNames: Collection<String>) {
        if (memberNames.isEmpty()) return
        var changed = false
        memberNames.forEach { memberName ->
            val key = buildMemberAvatarKey(conversationKey, memberName)
            if (cache.remove(key) != null) changed = true
            fileForKey(key)?.let { file ->
                if (file.exists() && file.delete()) changed = true
            }
        }
        if (changed) {
            _version.value = _version.value + 1L
        }
    }

    fun clear() {
        cache.evictAll()
        cacheDir?.listFiles()?.forEach { file ->
            if (file.isFile) {
                file.delete()
            }
        }
        _version.value = _version.value + 1L
    }

    private fun downscaleIfNeeded(source: Bitmap, maxSizePx: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return source
        if (width <= maxSizePx && height <= maxSizePx) return source
        val scale = minOf(maxSizePx.toFloat() / width, maxSizePx.toFloat() / height)
        val targetW = (width * scale).toInt().coerceAtLeast(1)
        val targetH = (height * scale).toInt().coerceAtLeast(1)
        return runCatching {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }.getOrDefault(source)
    }

    private fun persistToDisk(conversationKey: String, bitmap: Bitmap) {
        val file = fileForKey(conversationKey) ?: return
        runCatching {
            file.parentFile?.mkdirs()
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
        }
    }

    private fun loadFromDisk(conversationKey: String): Bitmap? {
        val file = fileForKey(conversationKey) ?: return null
        if (!file.exists()) return null
        return runCatching {
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
    }

    private fun fileForKey(conversationKey: String): File? {
        val dir = cacheDir ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(conversationKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$digest.png")
    }

    companion object {
        fun buildMemberAvatarKey(conversationKey: String, memberName: String): String {
            return "MEMBER|$conversationKey|${memberName.trim()}"
        }
    }
}

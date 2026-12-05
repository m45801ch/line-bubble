package com.example.data

import android.graphics.Bitmap
import android.util.LruCache

class AvatarStore {
    private val cache = object : LruCache<String, Bitmap>(32) {}

    fun put(conversationKey: String, bitmap: Bitmap?) {
        if (bitmap != null && !bitmap.isRecycled) {
            cache.put(conversationKey, bitmap)
        }
    }

    fun get(conversationKey: String): Bitmap? {
        val bmp = cache.get(conversationKey)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun remove(conversationKey: String) {
        cache.remove(conversationKey)
    }

    fun clear() {
        cache.evictAll()
    }
}

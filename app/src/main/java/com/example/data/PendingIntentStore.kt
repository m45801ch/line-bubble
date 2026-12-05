package com.example.data

import android.app.PendingIntent
import java.util.concurrent.ConcurrentHashMap

class PendingIntentStore {
    private val intents = ConcurrentHashMap<String, PendingIntent>()

    fun put(conversationKey: String, pendingIntent: PendingIntent?) {
        if (pendingIntent != null) {
            intents[conversationKey] = pendingIntent
        }
    }

    fun get(conversationKey: String): PendingIntent? = intents[conversationKey]

    fun remove(conversationKey: String) {
        intents.remove(conversationKey)
    }

    fun clear() {
        intents.clear()
    }
}

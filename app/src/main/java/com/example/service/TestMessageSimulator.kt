package com.example.service

import com.example.data.AppSource
import com.example.data.IncomingMessagePayload
import com.example.data.MessageRepository
import com.example.data.PreferencesRepository
import kotlinx.coroutines.flow.first

class TestMessageSimulator(
    private val messageRepository: MessageRepository,
    private val preferencesRepository: PreferencesRepository,
    private val previewNotificationManager: PreviewNotificationManager,
    private val floatingBubbleOverlayController: FloatingBubbleOverlayController,
) {
    suspend fun sendStationSampleBurst(triggerBubble: Boolean = true) {
        val now = System.currentTimeMillis()
        val sender = "林小安"
        val source = AppSource.LINE
        val key = MessageRepository.buildConversationKey(source, sender)

        val payloads = listOf(
            IncomingMessagePayload(
                source = source,
                senderName = sender,
                messageText = "我到車站了！",
                packageName = source.primaryPackageName,
                timestamp = now - 16_000L,
                isGroupChat = false,
            ),
            IncomingMessagePayload(
                source = source,
                senderName = sender,
                messageText = "在二號出口等你。",
                packageName = source.primaryPackageName,
                timestamp = now - 8_000L,
                isGroupChat = false,
            ),
            IncomingMessagePayload(
                source = source,
                senderName = sender,
                messageText = "我穿藍色外套。",
                packageName = source.primaryPackageName,
                timestamp = now,
                isGroupChat = false,
            ),
        )

        messageRepository.recordIncomingBatch(key, payloads)
        val enhancedEnabled = messageRepository.isEnhancedNotificationEnabled(key)
        if (!enhancedEnabled) return

        val prefs = preferencesRepository.preferencesFlow.first()
        if (prefs.showStackedNotificationEnabled || prefs.replaceOriginalNotification) {
            val useQuiet = when {
                prefs.keepOriginalNotification && prefs.replaceOriginalNotification -> true
                prefs.replaceOriginalNotification && !prefs.keepOriginalNotification -> !prefs.replaceWithSoundEnabled
                else -> prefs.quietPreviewEnabled
            }
            val alertSoundUri = if (!useQuiet) {
                previewNotificationManager.resolveAlertSoundUri(source, prefs)
            } else {
                null
            }
            previewNotificationManager.postOrUpdatePreview(
                conversationKey = key,
                quietPreview = useQuiet,
                alertSoundUri = alertSoundUri,
            )
        }
        if (triggerBubble && prefs.bubble.bubbleEnabled) {
            floatingBubbleOverlayController.showBubbleForConversationNow(key, prefs.bubble)
        }
    }

    suspend fun sendLineWorksSampleBurst(triggerBubble: Boolean = false) {
        val now = System.currentTimeMillis()
        val sender = "產品研發週會群組"
        val source = AppSource.LINE_WORKS
        val key = MessageRepository.buildConversationKey(source, sender)

        val payloads = listOf(
            IncomingMessagePayload(
                source = source,
                senderName = sender,
                subSender = "陳主管",
                messageText = "下午兩點的同步會議改到 302 室",
                packageName = source.primaryPackageName,
                timestamp = now - 18_000L,
                isGroupChat = true,
            ),
            IncomingMessagePayload(
                source = source,
                senderName = sender,
                subSender = "陳主管",
                messageText = "新版時程表已更新到雲端簡報",
                packageName = source.primaryPackageName,
                timestamp = now - 10_000L,
                isGroupChat = true,
            ),
            IncomingMessagePayload(
                source = source,
                senderName = sender,
                subSender = "Mia",
                messageText = "收到，我會提前五分鐘到！",
                packageName = source.primaryPackageName,
                timestamp = now - 4_000L,
                isGroupChat = true,
            ),
            IncomingMessagePayload(
                source = source,
                senderName = sender,
                subSender = "Kevin",
                messageText = "我順便帶測試機過去",
                packageName = source.primaryPackageName,
                timestamp = now,
                isGroupChat = true,
            ),
        )

        val prefs = preferencesRepository.preferencesFlow.first()
        if (!prefs.captureGroupsEnabled) return

        messageRepository.recordIncomingBatch(key, payloads)
        val enhancedEnabled = messageRepository.isEnhancedNotificationEnabled(key)
        if (!enhancedEnabled) return

        if (prefs.showStackedNotificationEnabled || prefs.replaceOriginalNotification) {
            val useQuiet = when {
                prefs.keepOriginalNotification && prefs.replaceOriginalNotification -> true
                prefs.replaceOriginalNotification && !prefs.keepOriginalNotification -> !prefs.replaceWithSoundEnabled
                else -> prefs.quietPreviewEnabled
            }
            val alertSoundUri = if (!useQuiet) {
                previewNotificationManager.resolveAlertSoundUri(source, prefs)
            } else {
                null
            }
            previewNotificationManager.postOrUpdatePreview(
                conversationKey = key,
                quietPreview = useQuiet,
                alertSoundUri = alertSoundUri,
            )
        }
        if (triggerBubble && prefs.bubble.bubbleEnabled) {
            floatingBubbleOverlayController.showBubbleForConversationNow(key, prefs.bubble)
        }
    }

    suspend fun sendMultiSenderBubbleTest() {
        sendLineWorksSampleBurst(triggerBubble = true)
        sendStationSampleBurst(triggerBubble = true)
    }
}

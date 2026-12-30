package com.example.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.data.AppSource
import com.example.data.AttachmentKind
import com.example.data.IncomingAttachment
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
                timestamp = now - 4_000L,
                isGroupChat = false,
            ),
            IncomingMessagePayload(
                source = source,
                senderName = sender,
                messageText = "路線圖在這裡 https://maps.example.com/station 參考看看",
                packageName = source.primaryPackageName,
                timestamp = now - 2_000L,
                isGroupChat = false,
            ),
            IncomingMessagePayload(
                source = source,
                senderName = sender,
                messageText = "照片",
                packageName = source.primaryPackageName,
                timestamp = now,
                isGroupChat = false,
                attachment = IncomingAttachment(
                    bitmap = buildSamplePhoto(),
                    mimeType = "image/jpeg",
                    kind = AttachmentKind.PHOTO,
                ),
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
            val alertConfig = runCatching {
                previewNotificationManager.resolvePreviewAlert(
                    source = source,
                    prefs = prefs,
                    baseQuiet = useQuiet,
                    chatControl = messageRepository.getChatControl(key),
                )
            }.getOrElse {
                PreviewNotificationManager.PreviewAlertConfig(
                    quiet = useQuiet,
                    soundUri = if (!useQuiet) {
                        previewNotificationManager.resolveAlertSoundUri(source, prefs)
                    } else {
                        null
                    },
                )
            }
            previewNotificationManager.postOrUpdatePreview(
                conversationKey = key,
                quietPreview = alertConfig.quiet,
                alertSoundUri = alertConfig.soundUri,
                openInApp = prefs.openPreviewNotificationInApp,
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
            val alertConfig = runCatching {
                previewNotificationManager.resolvePreviewAlert(
                    source = source,
                    prefs = prefs,
                    baseQuiet = useQuiet,
                    chatControl = messageRepository.getChatControl(key),
                )
            }.getOrElse {
                PreviewNotificationManager.PreviewAlertConfig(
                    quiet = useQuiet,
                    soundUri = if (!useQuiet) {
                        previewNotificationManager.resolveAlertSoundUri(source, prefs)
                    } else {
                        null
                    },
                )
            }
            previewNotificationManager.postOrUpdatePreview(
                conversationKey = key,
                quietPreview = alertConfig.quiet,
                alertSoundUri = alertConfig.soundUri,
                openInApp = prefs.openPreviewNotificationInApp,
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

    private fun buildSamplePhoto(): Bitmap {
        val bitmap = Bitmap.createBitmap(960, 640, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(230, 241, 255))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(66, 133, 244)
        }
        canvas.drawCircle(180f, 200f, 90f, paint)
        paint.color = Color.rgb(15, 157, 88)
        canvas.drawRect(320f, 100f, 820f, 300f, paint)
        paint.color = Color.rgb(50, 50, 50)
        paint.textSize = 56f
        canvas.drawText("測試照片", 360f, 500f, paint)
        return bitmap
    }
}

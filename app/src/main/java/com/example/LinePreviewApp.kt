package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.AttachmentStore
import com.example.data.AvatarStore
import com.example.data.MessageRepository
import com.example.data.PendingIntentStore
import com.example.data.PreferencesRepository
import com.example.data.ReplyActionStore
import com.example.service.FloatingBubbleOverlayController
import com.example.service.PreviewNotificationManager
import com.example.service.TestMessageSimulator

import java.io.File

class LinePreviewApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val pendingIntentStore: PendingIntentStore by lazy { PendingIntentStore() }
    val replyActionStore: ReplyActionStore by lazy { ReplyActionStore() }
    val avatarStore: AvatarStore by lazy { AvatarStore(File(filesDir, "avatars")) }
    val attachmentStore: AttachmentStore by lazy { AttachmentStore(this, File(filesDir, "attachments")) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(this) }
    val messageRepository: MessageRepository by lazy {
        MessageRepository(
            messageDao = database.messageDao(),
            chatControlDao = database.chatControlDao(),
            pendingIntentStore = pendingIntentStore,
            attachmentStore = attachmentStore,
        )
    }
    val previewNotificationManager: PreviewNotificationManager by lazy {
        PreviewNotificationManager(
            context = this,
            messageRepository = messageRepository,
            pendingIntentStore = pendingIntentStore,
            avatarStore = avatarStore,
        )
    }
    val floatingBubbleOverlayController: FloatingBubbleOverlayController by lazy {
        FloatingBubbleOverlayController(
            context = this,
            messageRepository = messageRepository,
            preferencesRepository = preferencesRepository,
            pendingIntentStore = pendingIntentStore,
            previewNotificationManager = previewNotificationManager,
            avatarStore = avatarStore,
        )
    }
    val testMessageSimulator: TestMessageSimulator by lazy {
        TestMessageSimulator(
            messageRepository = messageRepository,
            preferencesRepository = preferencesRepository,
            previewNotificationManager = previewNotificationManager,
            floatingBubbleOverlayController = floatingBubbleOverlayController,
        )
    }

    override fun onCreate() {
        super.onCreate()
        previewNotificationManager.ensureChannels()
    }
}

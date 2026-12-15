package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.AppSource
import com.example.data.AvatarStore
import com.example.data.IncomingMessagePayload
import com.example.data.MessageRepository
import com.example.data.PendingIntentStore
import com.example.data.PreferencesRepository
import com.example.service.PreviewNotificationManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PreviewNotificationTapTargetTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: MessageRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        shadowOf(context as Application)
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MessageRepository(
            messageDao = db.messageDao(),
            chatControlDao = db.chatControlDao(),
            pendingIntentStore = PendingIntentStore(),
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun openPreviewNotificationInAppDefaultsTrueAndPersists() = runTest {
        val prefsRepo = PreferencesRepository(context)

        assertTrue(
            "預設應為開啟",
            prefsRepo.preferencesFlow.first().openPreviewNotificationInApp,
        )

        prefsRepo.setOpenPreviewNotificationInApp(false)
        assertFalse(
            "關閉後應持久化為 false",
            prefsRepo.preferencesFlow.first().openPreviewNotificationInApp,
        )

        prefsRepo.setOpenPreviewNotificationInApp(true)
        assertTrue(
            "再開啟後應持久化為 true",
            prefsRepo.preferencesFlow.first().openPreviewNotificationInApp,
        )
    }

    @Test
    fun openInAppTruePointsPreviewNotificationAtAppDetail() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "王小明")
        val notification = postPreview(key = key, store = PendingIntentStore(), openInApp = true)

        val pendingIntent = notification.contentIntent
        assertNotNull("預覽通知必須有 contentIntent", pendingIntent)
        val saved = shadowOf(pendingIntent).savedIntent

        assertEquals(
            "應指向本 App 的 MainActivity",
            MainActivity::class.java.name,
            saved.component?.className,
        )
        assertEquals(
            "應帶入該對話的 conversationKey",
            key,
            saved.getStringExtra(MainActivity.EXTRA_CONVERSATION_KEY),
        )
    }

    @Test
    fun openInAppTrueIgnoresCapturedLineShortcut() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "王小明")
        val store = PendingIntentStore()
        store.put(
            key,
            PendingIntent.getActivity(
                context,
                4242,
                Intent(context, MainActivity::class.java)
                    .setAction("com.example.test.LINE_SHORTCUT"),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )

        val notification = postPreview(key = key, store = store, openInApp = true)

        val pendingIntent = notification.contentIntent
        assertNotNull("預覽通知必須有 contentIntent", pendingIntent)
        val saved = shadowOf(pendingIntent).savedIntent

        assertEquals(
            "開啟開關時應忽略 LINE 捷徑並指向本 App",
            MainActivity::class.java.name,
            saved.component?.className,
        )
        assertEquals(
            "開啟開關時不應帶有 LINE 捷徑的 action",
            null,
            saved.action,
        )
        assertEquals(
            key,
            saved.getStringExtra(MainActivity.EXTRA_CONVERSATION_KEY),
        )
    }

    @Test
    fun openInAppFalseUsesCapturedLineShortcut() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "王小明")
        val store = PendingIntentStore()
        store.put(
            key,
            PendingIntent.getActivity(
                context,
                4242,
                Intent(context, MainActivity::class.java)
                    .setAction("com.example.test.LINE_SHORTCUT"),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )

        val notification = postPreview(key = key, store = store, openInApp = false)

        val pendingIntent = notification.contentIntent
        assertNotNull("預覽通知必須有 contentIntent", pendingIntent)
        val saved = shadowOf(pendingIntent).savedIntent

        assertEquals(
            "關閉開關時應使用擷取到的 LINE 捷徑",
            "com.example.test.LINE_SHORTCUT",
            saved.action,
        )
    }

    @Test
    fun openInAppFalseFallsBackToAppDetailWithoutLineShortcut() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "王小明")
        val notification = postPreview(key = key, store = PendingIntentStore(), openInApp = false)

        val pendingIntent = notification.contentIntent
        assertNotNull("預覽通知必須有 contentIntent", pendingIntent)
        val saved = shadowOf(pendingIntent).savedIntent

        assertEquals(
            "沒有 LINE 捷徑時應退回本 App",
            MainActivity::class.java.name,
            saved.component?.className,
        )
        assertEquals(
            key,
            saved.getStringExtra(MainActivity.EXTRA_CONVERSATION_KEY),
        )
    }

    private suspend fun postPreview(
        key: String,
        store: PendingIntentStore,
        openInApp: Boolean,
    ): Notification {
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "王小明",
                    messageText = "測試訊息",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = System.currentTimeMillis(),
                ),
            ),
        )

        val manager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = store,
            avatarStore = AvatarStore(),
        )
        val posted = manager.postOrUpdatePreview(
            conversationKey = key,
            quietPreview = true,
            alertSoundUri = null,
            openInApp = openInApp,
        )
        assertTrue("預覽通知應成功張貼", posted)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(notificationManager).allNotifications.single()
    }
}

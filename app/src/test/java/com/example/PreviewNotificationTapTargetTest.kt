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
}

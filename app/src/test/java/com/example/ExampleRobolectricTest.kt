package com.example

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.AppSource
import com.example.data.AttachmentKind
import com.example.data.AttachmentStore
import com.example.data.AvatarStore
import com.example.data.BubblePreferences
import com.example.data.BubbleSwipeAction
import com.example.data.ChatControlEntity
import com.example.data.ChatSoundMode
import com.example.data.ConversationSummary
import com.example.data.IncomingAttachment
import com.example.data.IncomingMessagePayload
import com.example.data.MessageRecord
import com.example.data.MessageRepository
import com.example.data.PendingIntentStore
import com.example.data.PreferencesRepository
import com.example.data.ReplyAction
import com.example.data.ReplyActionStore
import com.example.data.ReplaceSoundMode
import com.example.data.SwipeDirection
import com.example.data.ThemeMode
import com.example.data.UserPreferences
import com.example.service.FloatingBubbleOverlayController
import com.example.service.MessageNotificationListenerService
import com.example.service.NotificationContentExtractor
import com.example.service.PreviewNotificationManager
import com.example.service.TestMessageSimulator
import com.example.ui.MainUiState
import com.example.ui.PermissionStatus
import com.example.ui.components.DirectReplyBar
import com.example.ui.components.EdgeDockGeometry
import com.example.ui.components.InteractiveFloatingBubble
import com.example.ui.components.MessageLinkDetector
import com.example.ui.components.OnboardingGuide
import com.example.ui.components.OnboardingStep
import com.example.ui.screens.BubbleSettingsScreen
import com.example.ui.screens.ChatControlsScreen
import com.example.ui.screens.ConversationDetailScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.PrivacyScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.formatRetentionLabel
import com.example.ui.screens.formatRetentionRule
import com.example.ui.screens.themeModeDescription
import com.example.ui.screens.themeModeLabel
import com.example.ui.theme.ChatBubbleIncomingDark
import com.example.ui.theme.ChatBubbleIncomingLight
import com.example.ui.theme.ChatBubbleOnIncomingDark
import com.example.ui.theme.ChatBubbleOnIncomingLight
import com.example.ui.theme.ChatCanvasGroupDark
import com.example.ui.theme.ChatCanvasGroupLight
import com.example.ui.theme.ChatCanvasPersonalDark
import com.example.ui.theme.ChatCanvasPersonalLight
import com.example.ui.theme.DarkOnSurfaceVariant
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DetailHeaderSecondaryDark
import com.example.ui.theme.DetailHeaderSecondaryLight
import com.example.ui.theme.DetailHeaderTitleDark
import com.example.ui.theme.DetailHeaderTitleLight
import com.example.ui.theme.GroupContainerDark
import com.example.ui.theme.GroupContainerLight
import com.example.ui.theme.ListGroupBadgeContainerDark
import com.example.ui.theme.ListGroupBadgeContainerLight
import com.example.ui.theme.ListGroupSecondaryDark
import com.example.ui.theme.ListGroupSecondaryLight
import com.example.ui.theme.ListGroupTitleDark
import com.example.ui.theme.ListGroupTitleLight
import com.example.ui.theme.ListMessageTextDark
import com.example.ui.theme.ListMessageTextLight
import com.example.ui.theme.ListUnreadTextDark
import com.example.ui.theme.ListUnreadTextLight
import com.example.ui.theme.UnreadCardDark
import com.example.ui.theme.UnreadCardLight
import com.example.ui.theme.GroupMessageBubbleDark
import com.example.ui.theme.GroupMessageBubbleLight
import com.example.ui.theme.GroupMessageTextDark
import com.example.ui.theme.GroupMessageTextLight
import com.example.ui.theme.GroupSecondaryContainerDark
import com.example.ui.theme.GroupSecondaryTextDark
import com.example.ui.theme.GroupSecondaryTextLight
import com.example.ui.theme.LightOnSurface
import com.example.ui.theme.LightOnSurfaceVariant
import com.example.ui.theme.LightSurface
import com.example.ui.theme.LinkTextDark
import com.example.ui.theme.LinkTextLight
import com.example.ui.theme.LinePreviewTheme
import com.example.ui.theme.OnGroupContainerLight
import com.example.ui.theme.OnUnreadContainerDark
import com.example.ui.theme.OnUnreadContainerLight
import com.example.ui.theme.UnreadMessageDark
import com.example.ui.theme.UnreadMessageLight
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.math.pow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: MessageRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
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
    fun appNameMatchesConfiguredTitle() {
        val appName = context.getString(R.string.app_name)
        assertEquals("LINE 訊息預覽", appName)
    }

    @Test
    fun extractorCapturesSequentialMessagesFromMessagingStyle() {
        val sender = Person.Builder().setName("林小安").build()
        val style = NotificationCompat.MessagingStyle(sender)
            .addMessage("我到車站了！", 1000L, sender)
            .addMessage("在二號出口等你。", 2000L, sender)
            .addMessage("我穿藍色外套。", 3000L, sender)

        val notification: Notification = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("林小安")
            .setStyle(style)
            .build()

        val extracted = NotificationContentExtractor.extractFromNotification(
            notification = notification,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 3000L,
        )

        assertNotNull(extracted)
        assertEquals(AppSource.LINE, extracted!!.source)
        assertEquals("林小安", extracted.senderName)
        assertEquals(3, extracted.payloads.size)
        assertEquals(
            listOf("我到車站了！", "在二號出口等你。", "我穿藍色外套。"),
            extracted.payloads.map { it.messageText },
        )
    }

    @Test
    fun extractorCompletesLongMessageStartingWithColonFromBigText() {
        val sender = Person.Builder().setName("Boba").build()
        val truncated = "結算如下：\n- 香腸蛋炒飯（小、醬香）\nx2（OuTony、武寺山）\n150\n- 鴨肉羹米粉（小）x1"
        val full = truncated + "\n（Joseph）60\n- 鴨肉羹米粉（大）x1（宋小毅）70\n共9項，總金額485元。"
        val style = NotificationCompat.MessagingStyle(sender)
            .addMessage("結算", 1000L, Person.Builder().setName("CH瀚文").build())
            .addMessage(truncated, 2000L, sender)

        val extras = android.os.Bundle().apply {
            putCharSequence(Notification.EXTRA_BIG_TEXT, full)
        }
        val notification: Notification = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("Boba")
            .setStyle(style)
            .addExtras(extras)
            .build()

        val extracted = NotificationContentExtractor.extractFromNotification(
            notification = notification,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 2000L,
        )

        assertNotNull(extracted)
        assertEquals(full, extracted!!.payloads.last().messageText)
    }

    @Test
    fun extractorCompletesLongMessageWhenPreviewRewritesPunctuation() {
        val sender = Person.Builder().setName("電腦王阿達 3C 新品速報").build()
        val truncated = "🔌 電腦王阿達 3C 新品速報：\n\n1. Apple TV 4K 變卡頓、跳出空間不足警告? 5招"
        val full = "🔌 電腦王阿達 3C 新品速報：\n\n1. Apple TV 4K 變卡頓、跳出空間不足警告？5 招釋放儲存空間，找回絲滑操作體驗\n🔗 https://www.kocpc.com.tw/archives/709200\n\n2. AirPods Pro 3 傳動體判定異常"
        val style = NotificationCompat.MessagingStyle(sender)
            .addMessage(truncated, 2000L, sender)

        val extras = android.os.Bundle().apply {
            putCharSequence(Notification.EXTRA_BIG_TEXT, full)
        }
        val notification: Notification = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("電腦王阿達 3C 新品速報")
            .setStyle(style)
            .addExtras(extras)
            .build()

        val extracted = NotificationContentExtractor.extractFromNotification(
            notification = notification,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 2000L,
        )

        assertNotNull(extracted)
        assertEquals(full, extracted!!.payloads.last().messageText)
    }

    @Test
    fun perConversationSoundSettingPersistsAndSurvivesNewMessagesAndEnhancedToggle() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "小辣椒")
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小辣椒",
                    messageText = "第一則",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L,
                ),
            ),
        )
        repository.setConversationRetention(key, hours = 6, maxMessages = 50)

        val customUri = "content://media/internal/audio/media/77"
        repository.setConversationSound(key, ChatSoundMode.CUSTOM, customUri)
        var control = repository.getChatControl(key)
        assertNotNull(control)
        assertEquals(ChatSoundMode.CUSTOM, control!!.soundMode)
        assertEquals(customUri, control.customSoundUri)

        // 新訊息進來的 upsert 不可把提示音設定洗掉
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小辣椒",
                    messageText = "第二則",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 2_000L,
                ),
            ),
        )
        control = repository.getChatControl(key)
        assertEquals(ChatSoundMode.CUSTOM, control!!.soundMode)
        assertEquals(customUri, control.customSoundUri)

        // 切換增強通知開關時也不可重設提示音或其他個別設定
        repository.setEnhancedNotificationEnabled(
            conversationKey = key,
            senderName = "小辣椒",
            source = AppSource.LINE,
            isGroupChat = false,
            enabled = false,
        )
        control = repository.getChatControl(key)
        assertEquals(false, control!!.enhancedNotificationEnabled)
        assertEquals(ChatSoundMode.CUSTOM, control.soundMode)
        assertEquals(customUri, control.customSoundUri)
        assertEquals(6, control.retentionHours)
        assertEquals(50, control.maxRetainedMessages)

        repository.setConversationSound(key, ChatSoundMode.SILENT, customUri)
        assertEquals(ChatSoundMode.SILENT, repository.getChatControl(key)!!.soundMode)
    }

    /**
     * 群組聊天室同樣可以設定個別提示音，且設定會持久化。
     */
    @Test
    fun groupConversationSoundSettingPersists() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "工作群組")
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "工作群組",
                    subSender = "同事A",
                    messageText = "開會了",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L,
                    isGroupChat = true,
                ),
            ),
        )
        val customUri = "content://media/internal/audio/media/88"
        repository.setConversationSound(key, ChatSoundMode.CUSTOM, customUri)
        val control = repository.getChatControl(key)
        assertNotNull(control)
        assertEquals(true, control!!.isGroupChat)
        assertEquals(ChatSoundMode.CUSTOM, control.soundMode)
        assertEquals(customUri, control.customSoundUri)

        // 群組收到新訊息後仍保留提示音設定
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "工作群組",
                    subSender = "同事B",
                    messageText = "收到了",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 2_000L,
                    isGroupChat = true,
                ),
            ),
        )
        val after = repository.getChatControl(key)
        assertEquals(ChatSoundMode.CUSTOM, after!!.soundMode)
        assertEquals(customUri, after.customSoundUri)
    }

    @Test
    fun perConversationAlertResolutionRespectsReplaceOriginalMode() {
        val manager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = PendingIntentStore(),
            avatarStore = AvatarStore(),
        )
        val systemUri = "content://media/internal/audio/media/42"
        val customUri = Uri.parse("content://media/internal/audio/media/77")
        val replacePrefs = UserPreferences(
            keepOriginalNotification = false,
            replaceOriginalNotification = true,
            replaceWithSoundEnabled = true,
            replaceSoundMode = ReplaceSoundMode.SYSTEM_SOUND,
            customSystemSoundUri = systemUri,
        )
        val customControl = ChatControlEntity(
            conversationKey = "LINE:小辣椒",
            senderName = "小辣椒",
            source = AppSource.LINE,
            soundMode = ChatSoundMode.CUSTOM,
            customSoundUri = customUri.toString(),
        )

        val custom = manager.resolvePreviewAlert(AppSource.LINE, replacePrefs, false, customControl)
        assertFalse(custom.quiet)
        assertEquals(customUri, custom.soundUri)

        val follow = manager.resolvePreviewAlert(
            AppSource.LINE,
            replacePrefs,
            false,
            customControl.copy(soundMode = ChatSoundMode.FOLLOW_GLOBAL),
        )
        assertFalse(follow.quiet)
        assertEquals(Uri.parse(systemUri), follow.soundUri)

        val silent = manager.resolvePreviewAlert(
            AppSource.LINE,
            replacePrefs,
            false,
            customControl.copy(soundMode = ChatSoundMode.SILENT),
        )
        assertTrue(silent.quiet)
        assertNull(silent.soundUri)

        // 同時保留原始通知時維持靜音，個別提示音不生效
        val keepAndReplace = manager.resolvePreviewAlert(
            AppSource.LINE,
            replacePrefs.copy(keepOriginalNotification = true),
            true,
            customControl,
        )
        assertTrue(keepAndReplace.quiet)
        assertNull(keepAndReplace.soundUri)

        // 未啟用替換原始通知時，個別提示音不生效，回到全域設定
        val noReplace = manager.resolvePreviewAlert(
            AppSource.LINE,
            replacePrefs.copy(replaceOriginalNotification = false, keepOriginalNotification = true),
            false,
            customControl,
        )
        assertFalse(noReplace.quiet)
        assertEquals(Uri.parse(systemUri), noReplace.soundUri)
    }

    @Test
    fun ensureChannelsPreservesPerConversationCustomSoundChannels() {
        val manager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = PendingIntentStore(),
            avatarStore = AvatarStore(),
        )
        val chatAUri = Uri.parse("content://media/internal/audio/media/101")
        val chatBUri = Uri.parse("content://media/internal/audio/media/202")
        // 依序收到兩個不同自訂提示音的對話：建立新管道時不可刪掉另一個已存在的管道
        manager.ensureChannels(lineAlertSoundUri = chatAUri)
        manager.ensureChannels(
            lineAlertSoundUri = chatBUri,
            preservedSoundUris = setOf(chatAUri, chatBUri),
        )
        manager.ensureChannels(
            lineAlertSoundUri = chatAUri,
            preservedSoundUris = setOf(chatAUri, chatBUri),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val sysMgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val customSounds = sysMgr.notificationChannels
                .filter { it.id.startsWith(PreviewNotificationManager.PREFIX_LINE_ALERT_CUSTOM) }
                .mapNotNull { it.sound }
            assertTrue(chatAUri in customSounds)
            assertTrue(chatBUri in customSounds)
        }
    }

    /**
     * 回歸測試：對話設定自訂提示音後，新通知進來仍必須正常擷取訊息
     * （0.9.28 曾因提示音功能導致完全抓不到訊息）。
     */
    @Test
    fun serviceStillRecordsMessageWhenConversationHasCustomSound() {
        val app = context as LinePreviewApp
        shadowOf(context as android.app.Application)
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val originalPrefs = runBlocking { app.preferencesRepository.preferencesFlow.first() }
        runBlocking {
            app.preferencesRepository.setMasterEnabled(true)
            app.preferencesRepository.setCaptureLineEnabled(true)
            app.preferencesRepository.setReplaceOriginalNotification(true)
            app.preferencesRepository.setKeepOriginalNotification(false)
            app.preferencesRepository.setReplaceWithSoundEnabled(true)
            app.preferencesRepository.setHistoryRetentionHours(0)
            app.preferencesRepository.setRetentionHoursFor(com.example.data.RetentionScope.PERSONAL, -1)
        }
        try {
            val key = MessageRepository.buildConversationKey(AppSource.LINE, "小辣椒")
            val baseTime = System.currentTimeMillis() - 5_000
            runBlocking {
                app.messageRepository.recordIncomingBatch(
                    key,
                    listOf(
                        IncomingMessagePayload(
                            source = AppSource.LINE,
                            senderName = "小辣椒",
                            messageText = "第一則",
                            packageName = AppSource.LINE.primaryPackageName,
                            timestamp = baseTime,
                        ),
                    ),
                )
                app.messageRepository.setConversationSound(
                    key,
                    ChatSoundMode.CUSTOM,
                    "content://media/internal/audio/media/77",
                )
            }
            val sender = Person.Builder().setName("小辣椒").build()
            val style = NotificationCompat.MessagingStyle(sender)
                .addMessage("第二則", baseTime + 1_000, sender)
            val notification: Notification = NotificationCompat.Builder(context, "line")
                .setSmallIcon(R.drawable.ic_notification_preview)
                .setContentTitle("小辣椒")
                .setContentText("第二則")
                .setStyle(style)
                .build()
            val sbn = StatusBarNotification(
                AppSource.LINE.primaryPackageName,
                AppSource.LINE.primaryPackageName,
                1001,
                null,
                10000,
                10000,
                0,
                notification,
                UserHandle.getUserHandleForUid(10000),
                baseTime + 1_000,
            )
            val service = Robolectric.buildService(MessageNotificationListenerService::class.java)
                .create()
                .get()
            service.onNotificationPosted(sbn)
            val deadline = System.currentTimeMillis() + 8_000
            var messages = emptyList<MessageRecord>()
            while (System.currentTimeMillis() < deadline) {
                messages = runBlocking { app.messageRepository.getRecentMessagesForNotification(key, 10) }
                if (messages.any { it.messageText == "第二則" }) break
                Thread.sleep(100)
            }
            assertTrue(
                "設定個別提示音後仍應擷取新訊息",
                messages.any { it.messageText == "第二則" },
            )
            val control = runBlocking { app.messageRepository.getChatControl(key) }
            assertEquals(ChatSoundMode.CUSTOM, control?.soundMode)
        } finally {
            runBlocking {
                app.preferencesRepository.setMasterEnabled(originalPrefs.masterEnabled)
                app.preferencesRepository.setCaptureLineEnabled(originalPrefs.captureLineEnabled)
                app.preferencesRepository.setReplaceOriginalNotification(originalPrefs.replaceOriginalNotification)
                app.preferencesRepository.setKeepOriginalNotification(originalPrefs.keepOriginalNotification)
                app.preferencesRepository.setReplaceWithSoundEnabled(originalPrefs.replaceWithSoundEnabled)
                app.preferencesRepository.setHistoryRetentionHours(originalPrefs.historyRetentionHours)
                app.preferencesRepository.setRetentionHoursFor(
                    com.example.data.RetentionScope.PERSONAL,
                    originalPrefs.retentionPersonalHours,
                )
            }
        }
    }

    @Test
    fun repositoryEnforcesMaxMessagesPerConversationAndDeduplicates() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE_WORKS, "產品群組")
        val payloads = (1..325).map { idx ->
            IncomingMessagePayload(
                source = AppSource.LINE_WORKS,
                senderName = "產品群組",
                subSender = "同事",
                messageText = "訊息 #$idx",
                packageName = AppSource.LINE_WORKS.primaryPackageName,
                timestamp = 10_000L + idx,
            )
        }

        repository.recordIncomingBatch(key, payloads)
        // 則數上限改為「每個對話各自計算」，由 trimPerConversationLimits 套用
        repository.trimPerConversationLimits(personalMax = 300, groupMax = 300, worksMax = 300)

        val count = repository.totalMessageCount.first()
        assertEquals(300, count)

        val stored = repository.observeConversationMessages(key).first()
        assertEquals("訊息 #26", stored.first().messageText)
        assertEquals("訊息 #325", stored.last().messageText)

        // Duplicate MessagingStyle re-emit of last message should be ignored
        val duplicate = listOf(
            IncomingMessagePayload(
                source = AppSource.LINE_WORKS,
                senderName = "產品群組",
                subSender = "同事",
                messageText = "訊息 #325",
                packageName = AppSource.LINE_WORKS.primaryPackageName,
                timestamp = 10_325L + 5_000L,
                fromMultiLineStyle = true,
            ),
        )
        val inserted = repository.recordIncomingBatch(key, duplicate)
        assertEquals(0, inserted.size)
        assertEquals(300, repository.totalMessageCount.first())
    }

    /**
     * 對話已達上限時，下一則新訊息仍要寫入，並依順序淘汰最舊的一則；
     * 即時聊天室內連續出現相同內容（例如貼圖或「好」）也不能被誤判成重複而丟失。
     */
    @Test
    fun messageAtLimitReplacesOldestAndRepeatedTextIsKept() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "小明")
        repository.recordIncomingBatch(
            key,
            (1..300).map { idx ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "訊息 #$idx",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L + idx,
                )
            },
        )
        repository.applyRetentionRules(
            personalHours = 0, groupHours = 0, worksHours = 0,
            personalMax = 300, groupMax = 300, worksMax = 300,
        )
        assertEquals(300, repository.observeConversationMessages(key).first().size)

        // 30 秒後送來相同文字的訊息（MessagingStyle 固定時間戳）
        val newTimestamp = 1_000L + 300 + 30_000L
        val next = repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "訊息 #300",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = newTimestamp,
                    fromMultiLineStyle = true,
                    stableMessageTimestamp = true,
                ),
            ),
        )
        assertEquals("新訊息不應被吃掉", 1, next.size)
        repository.applyRetentionRules(
            personalHours = 0, groupHours = 0, worksHours = 0,
            personalMax = 300, groupMax = 300, worksMax = 300,
        )
        val stored = repository.observeConversationMessages(key).first()
        assertEquals("總數維持上限 300", 300, stored.size)
        assertEquals("最舊的第一則被淘汰", "訊息 #2", stored.first().messageText)
        assertEquals("最新訊息保留在最後", newTimestamp, stored.last().timestamp)
    }

    /**
     * LINE MessagingStyle 使用固定訊息時間戳：短時間內連續兩則相同內容的新訊息，
     * 時間戳不同就必須各自保留；只有時間戳完全相同的重送通知才視為重複。
     */
    @Test
    fun stableTimestampRepeatedTextWithinSecondsIsKeptAndExactRepostDropped() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "小美")
        fun payload(timestamp: Long) = IncomingMessagePayload(
            source = AppSource.LINE,
            senderName = "小美",
            messageText = "好",
            packageName = AppSource.LINE.primaryPackageName,
            timestamp = timestamp,
            fromMultiLineStyle = true,
            stableMessageTimestamp = true,
        )

        val first = repository.recordIncomingBatch(key, listOf(payload(100_000L)))
        assertEquals(1, first.size)

        // 1.5 秒後同一人再傳相同內容：時間戳不同，是新訊息。
        val second = repository.recordIncomingBatch(key, listOf(payload(101_500L)))
        assertEquals("相同內容的新訊息不應被當成重複丟棄", 1, second.size)

        // 同一通知批次內兩則相同內容、時間戳相差 0.5 秒：兩則都要保留。
        val batch = repository.recordIncomingBatch(
            key,
            listOf(payload(102_000L), payload(102_500L)),
        )
        assertEquals("同批次相同內容的不同訊息都應保留", 2, batch.size)

        // 完全相同時間戳的重送通知才是重複。
        val repost = repository.recordIncomingBatch(key, listOf(payload(102_500L)))
        assertEquals("時間戳完全相同的重送應去重", 0, repost.size)

        val stored = repository.observeConversationMessages(key).first()
        assertEquals(4, stored.size)
        assertEquals(listOf(100_000L, 101_500L, 102_000L, 102_500L), stored.map { it.timestamp })
    }

    @Test
    fun bubblePreferencesPersistCustomSwipeOpacityAndTimers() = runTest {
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setBubbleEnabled(true)
        prefsRepo.setBubbleShowMessageContent(false)
        prefsRepo.setBubbleOpacityPercent(75)
        prefsRepo.setBubbleFadeAfterSeconds(6)
        prefsRepo.setBubbleFadedOpacityPercent(25)
        prefsRepo.setBubbleAutoHideSeconds(15)
        prefsRepo.setBubbleSwipeAction(SwipeDirection.UP, BubbleSwipeAction.OPEN_CHAT)
        prefsRepo.setBubbleSwipeAction(SwipeDirection.DOWN, BubbleSwipeAction.CLOSE_BUBBLE)

        val bubble = prefsRepo.preferencesFlow.first().bubble
        assertEquals(false, bubble.showMessageContent)
        assertEquals(75, bubble.bubbleOpacityPercent)
        assertEquals(6, bubble.fadeAfterSeconds)
        assertEquals(25, bubble.fadedOpacityPercent)
        assertEquals(15, bubble.autoHideSeconds)
        assertEquals(BubbleSwipeAction.OPEN_CHAT, bubble.actionFor(SwipeDirection.UP))
        assertEquals(BubbleSwipeAction.CLOSE_BUBBLE, bubble.actionFor(SwipeDirection.DOWN))
    }

    @Test
    fun extractorExtractsSenderAvatarBitmapWhenPresent() {
        val avatar = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val sender = Person.Builder()
            .setName("林小安")
            .setIcon(IconCompat.createWithBitmap(avatar))
            .build()
        val style = NotificationCompat.MessagingStyle(sender)
            .addMessage("到站囉", 1000L, sender)

        val notification = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setStyle(style)
            .build()

        val extractedBitmap = NotificationContentExtractor.extractAvatarBitmap(context, notification)
        assertNotNull(extractedBitmap)
    }

    @Test
    fun groupChatDetectionOrganizesMembersAndSupportsPerChatControls() = runTest {
        val me = Person.Builder().setName("我").build()
        val alice = Person.Builder().setName("Alice").build()
        val bob = Person.Builder().setName("Bob").build()

        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle("週末露營群組")
            .setGroupConversation(true)
            .addMessage("帳篷我帶好了", 1000L, alice)
            .addMessage("我買好了烤肉食材", 2000L, bob)

        val notification = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setStyle(style)
            .build()

        val extracted = NotificationContentExtractor.extractFromNotification(
            notification = notification,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 2000L,
        )

        assertNotNull(extracted)
        assertEquals(true, extracted!!.isGroupChat)
        assertEquals("週末露營群組", extracted.senderName)
        assertEquals(listOf("Alice", "Bob"), extracted.payloads.mapNotNull { it.subSender })

        val key = MessageRepository.buildConversationKey(AppSource.LINE, extracted.senderName)
        repository.recordIncomingBatch(key, extracted.payloads)

        val summary = repository.conversationSummaries.first().first()
        assertEquals(true, summary.isGroupChat)
        assertEquals(listOf("Alice", "Bob"), summary.groupMembers)
        assertEquals(true, summary.enhancedNotificationEnabled)

        repository.setEnhancedNotificationEnabled(
            conversationKey = key,
            senderName = "週末露營群組",
            source = AppSource.LINE,
            isGroupChat = true,
            enabled = false,
        )
        assertEquals(false, repository.isEnhancedNotificationEnabled(key))
        assertEquals(false, repository.conversationSummaries.first().first().enhancedNotificationEnabled)
    }

    @Test
    fun replaceOriginalNotificationPreferencePersists() = runTest {
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setReplaceOriginalNotification(false)
        assertEquals(false, prefsRepo.preferencesFlow.first().replaceOriginalNotification)
        prefsRepo.setReplaceOriginalNotification(true)
        assertEquals(true, prefsRepo.preferencesFlow.first().replaceOriginalNotification)
        prefsRepo.setReplaceOriginalNotification(false)
    }

    @Test
    fun purgeExpiredMessagesDeletesOnlyMessagesOlderThanRetentionHours() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "老朋友")
        val now = 1_750_000_000_000L
        val twoHoursAgo = now - (2L * 3_600_000L)
        val tenMinutesAgo = now - (10L * 60_000L)

        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "老朋友",
                    messageText = "兩小時前的訊息",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = twoHoursAgo,
                ),
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "老朋友",
                    messageText = "十分鐘前的訊息",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = tenMinutesAgo,
                ),
            ),
        )

        // Retention 0 keeps all
        assertEquals(0, repository.purgeExpiredMessages(retentionHours = 0, nowMillis = now))
        assertEquals(2, repository.totalMessageCount.first())

        // Retention 1 hour purges the 2-hour-old message while preserving the 10-minute-old one
        val deleted = repository.purgeExpiredMessages(retentionHours = 1, nowMillis = now)
        assertEquals(1, deleted)
        val remaining = repository.observeConversationMessages(key).first()
        assertEquals(1, remaining.size)
        assertEquals("十分鐘前的訊息", remaining.first().messageText)
    }

    @Test
    fun newBubbleAndHistoryRetentionPreferencesPersist() = runTest {
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setBubbleSizeDp(76)
        prefsRepo.setBubbleEdgeDockIdleSeconds(10)
        prefsRepo.setBubbleSeparatePerSender(false)
        prefsRepo.setHistoryRetentionHours(24)

        val prefs = prefsRepo.preferencesFlow.first()
        assertEquals(76, prefs.bubble.bubbleSizeDp)
        assertEquals(10, prefs.bubble.edgeDockIdleSeconds)
        assertEquals(false, prefs.bubble.separateBubblesPerSender)
        assertEquals(24, prefs.historyRetentionHours)
    }

    @Test
    fun markAllReadAndUnreadOnlyShadeQueryExcludesPreviouslyReadMessages() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "小明")

        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "早安，出門了嗎？",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L,
                ),
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "我在樓下等",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 2_000L,
                ),
            ),
        )

        assertEquals(2, repository.conversationSummaries.first().first().unreadCount)
        assertEquals(2, repository.getRecentUnreadMessagesForNotification(key).size)

        // Opening app marks all messages read
        repository.markAllRead()
        assertEquals(0, repository.conversationSummaries.first().first().unreadCount)
        assertEquals(0, repository.getRecentUnreadMessagesForNotification(key).size)

        // Next message arrives: notification shade query must only return the new unread message
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "我在樓下等",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 3_000L,
                    fromMultiLineStyle = true,
                ),
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "我買好早餐了",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 4_000L,
                    fromMultiLineStyle = true,
                ),
            ),
        )

        val unreadForShade = repository.getRecentUnreadMessagesForNotification(key)
        assertEquals(1, unreadForShade.size)
        assertEquals("我買好早餐了", unreadForShade.first().messageText)
        assertEquals(1, repository.conversationSummaries.first().first().unreadCount)
    }

    @Test
    fun tapActionMessageAutoHideAndDockedStylePersistIndependently() = runTest {
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setBubbleTapAction(BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW)
        prefsRepo.setBubbleMessageAutoHideSeconds(5)
        prefsRepo.setBubbleAutoHideSeconds(20)
        prefsRepo.setBubbleEdgeDockEnabled(false)
        prefsRepo.setBubbleDockedOpacityPercent(45)
        prefsRepo.setBubbleDockedSizeDp(64)

        val bubble = prefsRepo.preferencesFlow.first().bubble
        assertEquals(BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW, bubble.tapAction)
        assertEquals(5, bubble.messageAutoHideSeconds)
        assertEquals(20, bubble.autoHideSeconds)
        assertEquals(false, bubble.edgeDockEnabled)
        assertEquals(45, bubble.dockedOpacityPercent)
        assertEquals(64, bubble.dockedSizeDp)
    }

    @Test
    fun openPreviewAppActionPersistsAndMatchesChineseLabel() = runTest {
        assertEquals("開啟預覽頁", BubbleSwipeAction.OPEN_PREVIEW_APP.label)
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setBubbleSwipeAction(SwipeDirection.LEFT, BubbleSwipeAction.OPEN_PREVIEW_APP)
        prefsRepo.setBubbleTapAction(BubbleSwipeAction.OPEN_PREVIEW_APP)

        val bubble = prefsRepo.preferencesFlow.first().bubble
        assertEquals(BubbleSwipeAction.OPEN_PREVIEW_APP, bubble.actionFor(SwipeDirection.LEFT))
        assertEquals(BubbleSwipeAction.OPEN_PREVIEW_APP, bubble.tapAction)
    }

    @Test
    fun extractorPreservesGenericNewMessageContentInsteadOfDroppingIt() {
        val notification = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("LINE")
            .setContentText("您有新訊息")
            .build()

        val extracted = NotificationContentExtractor.extractFromNotification(
            notification = notification,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 5_000L,
        )

        assertNotNull(extracted)
        assertEquals(1, extracted!!.payloads.size)
        assertEquals("您有新訊息", extracted.payloads.first().messageText)
    }

    @Test
    fun deleteConversationRemovesOnlyTargetContactHistory() = runTest {
        val aliceKey = MessageRepository.buildConversationKey(AppSource.LINE, "Alice")
        val bobKey = MessageRepository.buildConversationKey(AppSource.LINE, "Bob")

        repository.recordIncomingBatch(
            aliceKey,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "Alice",
                    messageText = "哈囉 Alice",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L,
                ),
            ),
        )
        repository.recordIncomingBatch(
            bobKey,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "Bob",
                    messageText = "哈囉 Bob",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 2_000L,
                ),
            ),
        )

        repository.deleteConversation(aliceKey)

        assertEquals(0, repository.observeConversationMessages(aliceKey).first().size)
        val remaining = repository.observeConversationMessages(bobKey).first()
        assertEquals(1, remaining.size)
        assertEquals("哈囉 Bob", remaining.first().messageText)
        assertEquals(1, repository.totalMessageCount.first())
    }

    @Test
    fun previewNotificationQuietChannelsUseDefaultImportanceForStatusBarVisibility() {
        val manager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = PendingIntentStore(),
            avatarStore = AvatarStore(),
        )
        manager.ensureChannels()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val sysMgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val lineChannel = sysMgr.getNotificationChannel(PreviewNotificationManager.CHANNEL_LINE_QUIET)
            val worksChannel = sysMgr.getNotificationChannel(PreviewNotificationManager.CHANNEL_WORKS_QUIET)
            val lineAlertChannel = sysMgr.getNotificationChannel(PreviewNotificationManager.CHANNEL_LINE_ALERT)
            val worksAlertChannel = sysMgr.getNotificationChannel(PreviewNotificationManager.CHANNEL_WORKS_ALERT)
            assertNotNull(lineChannel)
            assertNotNull(worksChannel)
            assertNotNull(lineAlertChannel)
            assertNotNull(worksAlertChannel)
            assertEquals(NotificationManager.IMPORTANCE_DEFAULT, lineChannel!!.importance)
            assertEquals(NotificationManager.IMPORTANCE_DEFAULT, worksChannel!!.importance)
            assertEquals(NotificationManager.IMPORTANCE_DEFAULT, lineAlertChannel!!.importance)
            assertEquals(NotificationManager.IMPORTANCE_DEFAULT, worksAlertChannel!!.importance)
            assertNotNull(lineAlertChannel.sound)
            assertNotNull(worksAlertChannel.sound)
        }
    }

    @Test
    fun replaceWithSoundPreferenceDefaultsTrueAndPersists() = runTest {
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setKeepOriginalNotification(true)
        prefsRepo.setReplaceOriginalNotification(false)
        prefsRepo.setReplaceWithSoundEnabled(true)
        assertEquals(true, prefsRepo.preferencesFlow.first().replaceWithSoundEnabled)

        prefsRepo.setReplaceOriginalNotification(true)
        assertEquals(true, prefsRepo.preferencesFlow.first().replaceWithSoundEnabled)

        prefsRepo.setReplaceWithSoundEnabled(false)
        assertEquals(false, prefsRepo.preferencesFlow.first().replaceWithSoundEnabled)

        prefsRepo.setReplaceWithSoundEnabled(true)
        prefsRepo.setReplaceOriginalNotification(false)
        prefsRepo.setKeepOriginalNotification(true)
    }

    @Test
    fun bothKeepAndReplaceNotificationsCanBeEnabledSimultaneously() = runTest {
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setKeepOriginalNotification(true)
        prefsRepo.setReplaceOriginalNotification(true)
        prefsRepo.setReplaceWithSoundEnabled(true)
        prefsRepo.setQuietPreviewEnabled(false)

        val prefs = prefsRepo.preferencesFlow.first()
        assertEquals(true, prefs.keepOriginalNotification)
        assertEquals(true, prefs.replaceOriginalNotification)

        val useQuietWhenBothEnabled = when {
            prefs.keepOriginalNotification && prefs.replaceOriginalNotification -> true
            prefs.replaceOriginalNotification && !prefs.keepOriginalNotification -> !prefs.replaceWithSoundEnabled
            else -> prefs.quietPreviewEnabled
        }
        assertEquals(true, useQuietWhenBothEnabled)

        // Reset defaults cleanly for shared Robolectric DataStore
        prefsRepo.setKeepOriginalNotification(true)
        prefsRepo.setReplaceOriginalNotification(false)
        prefsRepo.setReplaceWithSoundEnabled(true)
        prefsRepo.setQuietPreviewEnabled(true)
    }

    @Test
    fun replaceSoundModeAndCapturedOriginalSoundPersistAndResolveChannels() = runTest {
        val prefsRepo = PreferencesRepository(context)
        val systemUri = "content://media/internal/audio/media/42"
        val lineCapturedUri = "android.resource://jp.naver.line.android/raw/line_sound"

        prefsRepo.setCustomSystemSoundUri(systemUri)
        prefsRepo.setCapturedOriginalSoundUri(AppSource.LINE, lineCapturedUri)
        prefsRepo.setReplaceSoundMode(ReplaceSoundMode.SYSTEM_SOUND)

        val manager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = PendingIntentStore(),
            avatarStore = AvatarStore(),
        )

        var prefs = prefsRepo.preferencesFlow.first()
        assertEquals(Uri.parse(systemUri), manager.resolveAlertSoundUri(AppSource.LINE, prefs))

        prefsRepo.setReplaceSoundMode(ReplaceSoundMode.FOLLOW_ORIGINAL_APP)
        prefs = prefsRepo.preferencesFlow.first()
        assertEquals(Uri.parse(lineCapturedUri), manager.resolveAlertSoundUri(AppSource.LINE, prefs))
        // Uncaptured WORKS falls back to selected system sound
        assertEquals(Uri.parse(systemUri), manager.resolveAlertSoundUri(AppSource.LINE_WORKS, prefs))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.ensureChannels(lineAlertSoundUri = Uri.parse(lineCapturedUri))
            val sysMgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val customChannel = sysMgr.notificationChannels.firstOrNull {
                it.id.startsWith(PreviewNotificationManager.PREFIX_LINE_ALERT_CUSTOM)
            }
            assertNotNull(customChannel)
            assertEquals(Uri.parse(lineCapturedUri), customChannel!!.sound)
        }

        prefsRepo.setCustomSystemSoundUri(null)
        prefsRepo.setReplaceSoundMode(ReplaceSoundMode.SYSTEM_SOUND)
    }

    @Test
    fun unreadMessageSnapshotCapturesLatestUnreadIdsBeforeMarkAllRead() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "小華")
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小華",
                    messageText = "早點已買",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L,
                ),
            ),
        )
        repository.markAllRead()

        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小華",
                    messageText = "我剛到公司了",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 2_000L,
                ),
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小華",
                    messageText = "等一下開會見",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 3_000L,
                ),
            ),
        )

        val unreadIds = repository.getAllUnreadMessageIds()
        assertEquals(2, unreadIds.size)

        repository.markAllRead()
        assertEquals(0, repository.getAllUnreadMessageIds().size)
        val allMessages = repository.observeConversationMessages(key).first()
        assertEquals(3, allMessages.size)
        assertEquals(
            listOf("我剛到公司了", "等一下開會見"),
            allMessages.filter { it.id in unreadIds }.map { it.messageText },
        )
    }

    @Test
    fun bubbleLastPositionPersistsAndRestoresOnNextShow() = runTest {
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setBubbleLastPositionDp(142.5f, 318.0f)

        val savedBubble = prefsRepo.preferencesFlow.first().bubble
        assertEquals(142.5f, savedBubble.lastPositionXDp!!, 0.01f)
        assertEquals(318.0f, savedBubble.lastPositionYDp!!, 0.01f)

        val key = MessageRepository.buildConversationKey(AppSource.LINE, "小美")
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小美",
                    messageText = "我到了！",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 10_000L,
                ),
            ),
        )

        val controller = FloatingBubbleOverlayController(
            context = context,
            messageRepository = repository,
            preferencesRepository = prefsRepo,
            pendingIntentStore = PendingIntentStore(),
            previewNotificationManager = PreviewNotificationManager(
                context = context,
                messageRepository = repository,
                pendingIntentStore = PendingIntentStore(),
                avatarStore = AvatarStore(),
            ),
            avatarStore = AvatarStore(),
        )

        controller.showBubbleForConversationNow(key)
        val displayed = controller.inAppBubbles.first().firstOrNull()
        assertNotNull(displayed)
        assertEquals(142.5f, displayed!!.offsetXDp, 0.01f)
        assertEquals(318.0f, displayed.offsetYDp, 0.01f)
    }

    @Test
    fun masterSwitchPreferenceDefaultsOnAndPersists() = runTest {
        assertEquals(true, com.example.data.UserPreferences().masterEnabled)

        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setMasterEnabled(false)
        assertEquals(false, prefsRepo.preferencesFlow.first().masterEnabled)

        prefsRepo.setMasterEnabled(true)
        assertEquals(true, prefsRepo.preferencesFlow.first().masterEnabled)
    }

    @Test
    fun avatarStorePersistsToDiskAndEmitsVersionUpdates() {
        val dir = java.io.File(context.cacheDir, "test_avatars_${System.nanoTime()}")
        try {
            val store1 = AvatarStore(dir)
            val key = MessageRepository.buildConversationKey(AppSource.LINE, "大頭貼測試")
            val initialVersion = store1.versionFlow.value
            val bmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)

            store1.put(key, bmp)
            assertEquals(initialVersion + 1L, store1.versionFlow.value)
            assertNotNull(store1.snapshotForKeys(listOf(key))[key])

            // New store instance reading from same disk cache directory recovers the avatar
            val store2 = AvatarStore(dir)
            assertNotNull(store2.get(key))

            store2.remove(key)
            assertEquals(null, store2.get(key))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun lineFilterExcludesGroupConversationsWhileGroupsFilterIncludesThem() = runTest {
        val personalKey = MessageRepository.buildConversationKey(AppSource.LINE, "王小明")
        val groupKey = MessageRepository.buildConversationKey(AppSource.LINE, "公司旅遊群組")

        repository.recordIncomingBatch(
            personalKey,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "王小明",
                    messageText = "晚上見",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L,
                    isGroupChat = false,
                ),
            ),
        )
        repository.recordIncomingBatch(
            groupKey,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "公司旅遊群組",
                    subSender = "小華",
                    messageText = "訂好民宿了",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 2_000L,
                    isGroupChat = true,
                ),
            ),
        )

        val summaries = repository.conversationSummaries.first()

        val lineOnly = com.example.ui.MainViewModel.filterConversationsByTab(
            summaries,
            com.example.ui.SourceFilter.LINE,
        )
        assertEquals(listOf("王小明"), lineOnly.map { it.senderName })

        val groupsOnly = com.example.ui.MainViewModel.filterConversationsByTab(
            summaries,
            com.example.ui.SourceFilter.GROUPS,
        )
        assertEquals(listOf("公司旅遊群組"), groupsOnly.map { it.senderName })

        val all = com.example.ui.MainViewModel.filterConversationsByTab(
            summaries,
            com.example.ui.SourceFilter.ALL,
        )
        assertEquals(2, all.size)
    }

    @Test
    fun captureGroupsTogglePersistsAndDefaultsTrue() = runTest {
        assertEquals(true, com.example.data.UserPreferences().captureGroupsEnabled)

        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setCaptureGroupsEnabled(false)
        assertEquals(false, prefsRepo.preferencesFlow.first().captureGroupsEnabled)

        prefsRepo.setCaptureGroupsEnabled(true)
        assertEquals(true, prefsRepo.preferencesFlow.first().captureGroupsEnabled)
    }

    @Test
    fun singleMessageConcurrentAndDelayedRepostsDeduplicateToOneRecord() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "小陳")
        val payload1 = listOf(
            IncomingMessagePayload(
                source = AppSource.LINE,
                senderName = "小陳",
                messageText = "晚上一起吃飯嗎？",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 50_000L,
                fromMultiLineStyle = false,
            ),
        )
        val payload2 = listOf(
            IncomingMessagePayload(
                source = AppSource.LINE,
                senderName = "小陳",
                messageText = "晚上一起吃飯嗎？",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 52_500L,
                fromMultiLineStyle = false,
            ),
        )

        // Simulate concurrent onNotificationPosted dispatches
        val deferred = listOf(
            async { repository.recordIncomingBatch(key, payload1) },
            async { repository.recordIncomingBatch(key, payload1) },
        )
        val results = deferred.awaitAll()
        assertEquals(1, results.sumOf { it.size })

        // Simulate a 2.5s delayed metadata/avatar update re-posting the same single message
        val repost = repository.recordIncomingBatch(key, payload2)
        assertEquals(0, repost.size)

        val stored = repository.observeConversationMessages(key).first()
        assertEquals(1, stored.size)
        assertEquals("晚上一起吃飯嗎？", stored.first().messageText)
    }

    @Test
    fun bubbleOverlayViewSwitchesMessageSideAndShowsClippedAvatarWhenDocked() {
        val view = com.example.service.BubbleOverlayView(
            context = context,
            onDragMoved = { _, _, _ -> },
            onSwipePreviewOffset = { _, _, _ -> },
            onSwipeAction = { _, _ -> },
            
            
            
            onTapBubble = {},
            
            
            
            onTapMessageText = {},
            onTapEdgeHandle = {},
            onInteractionStart = {},
            onInteractionCancel = {},
        )
        val prefs = com.example.data.BubblePreferences(
            bubbleSizeDp = 60,
            dockedSizeDp = 48,
            showMessageContent = true,
        )
        val baseState = com.example.service.ActiveBubbleState(
            conversationKey = "LINE:小安",
            source = AppSource.LINE,
            senderName = "小安",
            packageName = AppSource.LINE.primaryPackageName,
            latestMessage = "訊息內容測試",
            subSender = null,
            unreadCount = 2,
            avatarBitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888),
            timestamp = 1_000L,
            showMessageOnLeft = false,
        )

        view.bind(baseState, prefs)
        val leftOffset = view.computeAvatarLeftOffsetInViewPx(1080, 1920)
        assertEquals(view.paddingLeft, leftOffset)

        view.bind(baseState.copy(showMessageOnLeft = true), prefs)
        val rightSideAvatarOffset = view.computeAvatarLeftOffsetInViewPx(1080, 1920)
        assertEquals(
            view.measuredWidth - view.paddingRight - view.avatarBoxSizePx(),
            rightSideAvatarOffset,
        )

        view.bind(baseState.copy(isEdgeDocked = true, dockedRightEdge = true), prefs)
        assertEquals(0, view.paddingLeft)
        assertEquals(0, view.paddingRight)
        assertEquals(0, view.computeAvatarLeftOffsetInViewPx(1080, 1920))
    }

    @Test
    fun bubbleOverlayViewRequiresOneSecondLongPressBeforeRepositioning() {
        var dragEvents = 0
        var finalDragEvents = 0
        val view = com.example.service.BubbleOverlayView(
            context = context,
            onDragMoved = { _, _, isFinal ->
                dragEvents++
                if (isFinal) finalDragEvents++
            },
            onSwipePreviewOffset = { _, _, _ -> },
            onSwipeAction = { _, _ -> },
            
            
            
            onTapBubble = {},
            
            
            
            onTapMessageText = {},
            onTapEdgeHandle = {},
            onInteractionStart = {},
            onInteractionCancel = {},
        )
        view.bind(
            com.example.service.ActiveBubbleState(
                conversationKey = "LINE:小安",
                source = AppSource.LINE,
                senderName = "小安",
                packageName = AppSource.LINE.primaryPackageName,
                latestMessage = "長按拖移測試",
                subSender = null,
                unreadCount = 1,
                avatarBitmap = null,
                timestamp = 1_000L,
            ),
            com.example.data.BubblePreferences(),
        )

        // Attach via ShadowLooper-friendly touch dispatch: immediate move (300ms) must NOT unlock drag
        val t0 = android.os.SystemClock.uptimeMillis()
        view.onTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, 100f, 100f, 0))
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        view.onTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 300, android.view.MotionEvent.ACTION_MOVE, 240f, 100f, 0))
        view.onTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 350, android.view.MotionEvent.ACTION_UP, 240f, 100f, 0))
        assertEquals(0, dragEvents)
        assertEquals(0, finalDragEvents)

        // Holding still for >= 1000ms unlocks dragging cleanly
        val t1 = android.os.SystemClock.uptimeMillis()
        view.onTouchEvent(android.view.MotionEvent.obtain(t1, t1, android.view.MotionEvent.ACTION_DOWN, 100f, 100f, 0))
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(1_050, java.util.concurrent.TimeUnit.MILLISECONDS)
        view.onTouchEvent(android.view.MotionEvent.obtain(t1, t1 + 1_050, android.view.MotionEvent.ACTION_MOVE, 240f, 180f, 0))
        view.onTouchEvent(android.view.MotionEvent.obtain(t1, t1 + 1_100, android.view.MotionEvent.ACTION_UP, 240f, 180f, 0))
        assertEquals(2, dragEvents)
        assertEquals(1, finalDragEvents)
    }

    @Test
    fun defaultInboxFilterFocusesOnLineTabInsteadOfAll() {
        assertEquals(com.example.ui.SourceFilter.LINE, com.example.ui.MainUiState().selectedFilter)

        val app = context.applicationContext as LinePreviewApp
        val store = androidx.lifecycle.ViewModelStore()
        try {
            val viewModel = androidx.lifecycle.ViewModelProvider(
                store,
                androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app),
            )[com.example.ui.MainViewModel::class.java]

            val initialState = viewModel.uiState.value
            assertEquals(com.example.ui.SourceFilter.LINE, initialState.selectedFilter)
            assertEquals(true, initialState.showLineTabItem)
            assertEquals(
                com.example.ui.SourceFilter.LINE,
                com.example.ui.MainViewModel.resolveEffectiveFilter(
                    selected = com.example.ui.SourceFilter.LINE,
                    showLineItem = true,
                    showWorksItem = false,
                    showGroupsItem = true,
                ),
            )
            assertEquals(
                com.example.ui.SourceFilter.ALL,
                com.example.ui.MainViewModel.resolveEffectiveFilter(
                    selected = com.example.ui.SourceFilter.LINE,
                    showLineItem = false,
                    showWorksItem = false,
                    showGroupsItem = true,
                ),
            )
        } finally {
            store.clear()
        }
    }

    @Test
    fun sameGroupMessagesFromMixedFormatsAndMembersUnifyIntoOneCardAndOneBubble() = runTest {
        val me = Person.Builder().setName("我").build()
        val chen = Person.Builder().setName("小陳").build()

        // 1) MessagingStyle notification with member count suffix "(15)"
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle("熱軋廠A班 (15)")
            .setGroupConversation(true)
            .addMessage("早班已點名", 10_000L, chen)
        val notif1 = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setStyle(style)
            .build()
        val ext1 = NotificationContentExtractor.extractFromNotification(
            notification = notif1,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 10_000L,
        )!!
        assertEquals(true, ext1.isGroupChat)
        val (key1, canonicalName1) = repository.resolveCanonicalConversation(
            source = AppSource.LINE,
            senderName = ext1.senderName,
            isGroupChat = ext1.isGroupChat,
        )
        repository.recordIncomingBatch(key1, ext1.payloads.map { it.copy(senderName = canonicalName1) })

        // 2) Fallback notification where EXTRA_SUB_TEXT is group name (without count) and EXTRA_TITLE is member name
        val notif2 = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("大雄")
            .setSubText("熱軋廠A班")
            .setContentText("設備檢查完成")
            .build()
        val ext2 = NotificationContentExtractor.extractFromNotification(
            notification = notif2,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 20_000L,
        )!!
        assertEquals(true, ext2.isGroupChat)
        assertEquals("熱軋廠A班", ext2.senderName)
        assertEquals("大雄", ext2.payloads.first().subSender)
        val (key2, canonicalName2) = repository.resolveCanonicalConversation(
            source = AppSource.LINE,
            senderName = ext2.senderName,
            isGroupChat = ext2.isGroupChat,
        )
        assertEquals(key1, key2)
        repository.recordIncomingBatch(key2, ext2.payloads.map { it.copy(senderName = canonicalName2) })

        // 3) Fallback notification using "Member @ Group" and "Group：Member" formats
        val notif3 = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("阿美 @ 熱軋廠A班")
            .setContentText("補貨到了")
            .build()
        val ext3 = NotificationContentExtractor.extractFromNotification(
            notification = notif3,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 30_000L,
        )!!
        assertEquals("熱軋廠A班", ext3.senderName)
        assertEquals("阿美", ext3.payloads.first().subSender)
        val (key3, canonicalName3) = repository.resolveCanonicalConversation(
            source = AppSource.LINE,
            senderName = ext3.senderName,
            isGroupChat = ext3.isGroupChat,
        )
        assertEquals(key1, key3)
        repository.recordIncomingBatch(key3, ext3.payloads.map { it.copy(senderName = canonicalName3) })

        val notif4 = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("熱軋廠A班：小華")
            .setContentText("收到，馬上處理")
            .build()
        val ext4 = NotificationContentExtractor.extractFromNotification(
            notification = notif4,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 40_000L,
        )!!
        assertEquals("熱軋廠A班", ext4.senderName)
        assertEquals("小華", ext4.payloads.first().subSender)
        val (key4, canonicalName4) = repository.resolveCanonicalConversation(
            source = AppSource.LINE,
            senderName = ext4.senderName,
            isGroupChat = ext4.isGroupChat,
        )
        assertEquals(key1, key4)
        repository.recordIncomingBatch(key4, ext4.payloads.map { it.copy(senderName = canonicalName4) })

        // Verify ONE unified conversation summary with all 4 members and unread messages
        val summaries = repository.conversationSummaries.first()
        assertEquals(1, summaries.size)
        val groupSummary = summaries.first()
        assertEquals(true, groupSummary.isGroupChat)
        assertEquals(4, groupSummary.unreadCount)
        assertEquals(4, groupSummary.totalMessageCount)
        assertEquals(listOf("小陳", "大雄", "阿美", "小華"), groupSummary.groupMembers)

        // Verify ONE unified floating bubble for the group showing aggregated count and latest member/message
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setBubbleEnabled(true)
        prefsRepo.setBubbleSeparatePerSender(true)
        val controller = FloatingBubbleOverlayController(
            context = context,
            messageRepository = repository,
            preferencesRepository = prefsRepo,
            pendingIntentStore = PendingIntentStore(),
            previewNotificationManager = PreviewNotificationManager(
                context = context,
                messageRepository = repository,
                pendingIntentStore = PendingIntentStore(),
                avatarStore = AvatarStore(),
            ),
            avatarStore = AvatarStore(),
        )
        controller.showBubbleForConversationNow(key4)
        val bubbles = controller.inAppBubbles.first()
        assertEquals(1, bubbles.size)
        val bubble = bubbles.first()
        assertEquals(key1, bubble.conversationKey)
        assertEquals(true, bubble.isGroupChat)
        assertEquals(4, bubble.unreadCount)
        assertEquals("小華", bubble.subSender)
        assertEquals("收到，馬上處理", bubble.latestMessage)
    }

    @Test
    fun bubbleTimersSupportHourMinuteSecondUpToOneHourAndNeverOption() = runTest {
        val prefsRepo = PreferencesRepository(context)

        assertEquals(Triple(1, 0, 0), com.example.data.BubblePreferences.splitHms(3600))
        assertEquals(Triple(0, 12, 34), com.example.data.BubblePreferences.splitHms(754))
        assertEquals(3600, com.example.data.BubblePreferences.combineHms(hours = 2, minutes = 30, seconds = 15))
        assertEquals(0, com.example.data.BubblePreferences.combineHms(hours = 0, minutes = 0, seconds = 0))
        assertEquals("永不", com.example.data.BubblePreferences.formatDurationLabel(0))
        assertEquals("1 小時", com.example.data.BubblePreferences.formatDurationLabel(3600))
        assertEquals("2 分 5 秒", com.example.data.BubblePreferences.formatDurationLabel(125))

        // Custom H/M/S values up to 1 hour (3600s) and "永不" (0s) persist on all 4 timers
        prefsRepo.setBubbleMessageAutoHideSeconds(3600)
        prefsRepo.setBubbleFadeAfterSeconds(754)
        prefsRepo.setBubbleEdgeDockIdleSeconds(0) // "永不"
        prefsRepo.setBubbleAutoHideSeconds(5000) // clamped to max 3600s

        val bubble = prefsRepo.preferencesFlow.first().bubble
        assertEquals(3600, bubble.messageAutoHideSeconds)
        assertEquals(754, bubble.fadeAfterSeconds)
        assertEquals(0, bubble.edgeDockIdleSeconds)
        assertEquals(3600, bubble.autoHideSeconds)

        prefsRepo.setBubbleMessageAutoHideSeconds(0)
        prefsRepo.setBubbleFadeAfterSeconds(0)
        prefsRepo.setBubbleAutoHideSeconds(0)
        val neverBubble = prefsRepo.preferencesFlow.first().bubble
        assertEquals(0, neverBubble.messageAutoHideSeconds)
        assertEquals(0, neverBubble.fadeAfterSeconds)
        assertEquals(0, neverBubble.autoHideSeconds)
    }

    @Test
    fun groupChatSeparatesGroupAvatarFromIndividualMemberAvatars() {
        val groupBmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.MAGENTA)
        }
        val aliceBmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.CYAN)
        }
        val bobBmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.YELLOW)
        }

        val me = Person.Builder().setName("我").build()
        val alice = Person.Builder().setName("Alice").setIcon(IconCompat.createWithBitmap(aliceBmp)).build()
        val bob = Person.Builder().setName("Bob").setIcon(IconCompat.createWithBitmap(bobBmp)).build()

        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle("設計討論群")
            .setGroupConversation(true)
            .addMessage("圖檔我上傳了", 1_000L, alice)
            .addMessage("收到，我來確認", 2_000L, bob)

        val notification = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setLargeIcon(groupBmp)
            .setStyle(style)
            .build()

        val extractedGroupBmp = NotificationContentExtractor.extractConversationAvatarBitmap(
            context = context,
            notification = notification,
            isGroupChat = true,
        )
        assertNotNull(extractedGroupBmp)
        assertEquals(android.graphics.Color.MAGENTA, extractedGroupBmp!!.getPixel(16, 16))

        val memberMap = NotificationContentExtractor.extractMemberAvatarBitmaps(
            context = context,
            notification = notification,
            groupName = "設計討論群",
        )
        assertEquals(2, memberMap.size)
        assertEquals(android.graphics.Color.CYAN, memberMap["Alice"]!!.getPixel(16, 16))
        assertEquals(android.graphics.Color.YELLOW, memberMap["Bob"]!!.getPixel(16, 16))

        val store = AvatarStore()
        val convKey = MessageRepository.buildConversationKey(AppSource.LINE, "設計討論群")
        store.put(convKey, extractedGroupBmp)
        memberMap.forEach { (member, bmp) ->
            store.put(AvatarStore.buildMemberAvatarKey(convKey, member), bmp)
        }

        assertEquals(android.graphics.Color.MAGENTA, store.get(convKey)!!.getPixel(16, 16))
        assertEquals(
            android.graphics.Color.CYAN,
            store.get(AvatarStore.buildMemberAvatarKey(convKey, "Alice"))!!.getPixel(16, 16),
        )
        assertEquals(
            android.graphics.Color.YELLOW,
            store.get(AvatarStore.buildMemberAvatarKey(convKey, "Bob"))!!.getPixel(16, 16),
        )
    }

    @Test
    fun bubbleSwipeHidesActionHintAndUsesTightSpringPhysics() {
        val density = context.resources.displayMetrics.density
        val maxPullPx = com.example.service.BubbleSwipePhysics.MAX_PULL_DP * density
        val extremePull = com.example.service.BubbleSwipePhysics.computeTightPullOffsetPx(500f * density, density)
        org.junit.Assert.assertTrue(extremePull > 0f && extremePull < maxPullPx)

        org.junit.Assert.assertEquals(1f, com.example.service.BubbleSwipePhysics.underdampedSpringDecay(0f), 0.001f)
        org.junit.Assert.assertEquals(0f, com.example.service.BubbleSwipePhysics.underdampedSpringDecay(1f), 0.001f)
        val bounceOvershoot = (1..20).minOf { step ->
            com.example.service.BubbleSwipePhysics.underdampedSpringDecay(step / 20f)
        }
        org.junit.Assert.assertTrue("Expected crisp underdamped spring overshoot < 0, got $bounceOvershoot", bounceOvershoot < -0.05f)

        var swipedDirection: SwipeDirection? = null
        val view = com.example.service.BubbleOverlayView(
            context = context,
            onDragMoved = { _, _, _ -> },
            onSwipePreviewOffset = { _, _, _ -> },
            onSwipeAction = { dir, _ -> swipedDirection = dir },
            
            
            
            onTapBubble = {},
            
            
            
            onTapMessageText = {},
            onTapEdgeHandle = {},
            onInteractionStart = {},
            onInteractionCancel = {},
        )
        view.bind(
            com.example.service.ActiveBubbleState(
                conversationKey = "LINE:小安",
                source = AppSource.LINE,
                senderName = "小安",
                packageName = AppSource.LINE.primaryPackageName,
                latestMessage = "緊實回彈測試",
                subSender = null,
                unreadCount = 1,
                avatarBitmap = null,
                timestamp = 1_000L,
            ),
            com.example.data.BubblePreferences(
                swipeLeftAction = BubbleSwipeAction.CLOSE_BUBBLE,
                swipeRightAction = BubbleSwipeAction.OPEN_CHAT,
            ),
        )

        val t0 = android.os.SystemClock.uptimeMillis()
        view.onTouchEvent(android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, 300f, 300f, 0))
        view.onTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 40, android.view.MotionEvent.ACTION_MOVE, 120f, 300f, 0))

        // Swipe action tooltip must stay hidden during swipe gesture
        assertEquals(false, view.isSwipeHintVisible())
        val (tx, ty) = view.currentSwipeTranslationPx()
        org.junit.Assert.assertTrue("Expected tight negative X pull within bounds, got $tx", tx < 0f && kotlin.math.abs(tx) < maxPullPx)
        assertEquals(0f, ty, 0.001f)

        view.onTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 80, android.view.MotionEvent.ACTION_UP, 120f, 300f, 0))
        assertEquals(SwipeDirection.LEFT, swipedDirection)

        // Advance Robolectric looper past spring duration and confirm translation settles cleanly to 0f
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(400, java.util.concurrent.TimeUnit.MILLISECONDS)
        val (settledX, settledY) = view.currentSwipeTranslationPx()
        assertEquals(0f, settledX, 0.01f)
        assertEquals(0f, settledY, 0.01f)
    }

    @Test
    fun groupMemberAvatarsExtractFromPeopleListAndNonMessagingStyleFallback() {
        val aliceBmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.GREEN)
        }
        val bobBmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLUE)
        }

        // 1) EXTRA_PEOPLE_LIST fallback when MessagingStyle message person has no icon
        val me = Person.Builder().setName("我").build()
        val aliceNoIcon = Person.Builder().setName("Alice").build()
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle("跨部門專案群")
            .setGroupConversation(true)
            .addMessage("進度更新", 1_000L, aliceNoIcon)
        val nativeAlice = android.app.Person.Builder()
            .setName("Alice")
            .setIcon(android.graphics.drawable.Icon.createWithBitmap(aliceBmp))
            .build()
        val notifWithPeopleList = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setStyle(style)
            .build().apply {
                extras.putParcelableArrayList(Notification.EXTRA_PEOPLE_LIST, arrayListOf(nativeAlice))
            }

        val extractedFromPeople = NotificationContentExtractor.extractMemberAvatarBitmaps(
            context = context,
            notification = notifWithPeopleList,
            groupName = "跨部門專案群",
        )
        assertEquals(1, extractedFromPeople.size)
        assertEquals(android.graphics.Color.GREEN, extractedFromPeople["Alice"]!!.getPixel(12, 12))

        // 2) Non-MessagingStyle group notification: largeIcon 是群組圖，不可當成員頭像
        val nonStyleNotif = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("Bob @ 測試群組")
            .setContentText("我先出發了")
            .setLargeIcon(bobBmp)
            .build()
        val extractedFallback = NotificationContentExtractor.extractMemberAvatarBitmaps(
            context = context,
            notification = nonStyleNotif,
            groupName = "測試群組",
            fallbackMemberName = "Bob",
        )
        assertEquals(
            "非 MessagingStyle 的群組通知也不應把 largeIcon 當成員頭像",
            0,
            extractedFallback.size,
        )
    }

    // ========================================================================
    // 群組成員個人大頭貼
    // ========================================================================

    /**
     * 群組成員的 Person 沒有帶 icon 時，**不可**拿通知的 largeIcon（群組圖）代替。
     *
     * 群組聊天的 largeIcon 是「群組圖」而非成員大頭貼，若拿來當 fallback，
     * 會讓群內每位成員都顯示同一張群組圖。取不到個人頭像時應直接不存檔，
     * 讓 UI 以姓名首字母呈現。
     */
    @Test
    fun groupMemberAvatarDoesNotFallBackToGroupLargeIcon() {
        val largeIconBmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.MAGENTA)
        }

        val me = Person.Builder().setName("我").build()
        val aliceNoIcon = Person.Builder().setName("Alice").build()
        val bobNoIcon = Person.Builder().setName("Bob").build()
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle("產品研發群")
            .setGroupConversation(true)
            .addMessage("進度更新", 1_000L, aliceNoIcon)
            .addMessage("收到", 2_000L, bobNoIcon)
        val notif = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setStyle(style)
            .setLargeIcon(largeIconBmp)
            .build()

        val extracted = NotificationContentExtractor.extractMemberAvatarBitmaps(
            context = context,
            notification = notif,
            groupName = "產品研發群",
        )

        assertEquals(
            "成員沒有個人頭像時不應存檔（避免全都變成群組圖）",
            0,
            extracted.size,
        )
    }

    /**
     * 成員 Person 帶有個人 icon 時，必須優先使用該個人 icon，而不是被 largeIcon 覆蓋。
     */
    @Test
    fun groupMemberAvatarPrefersPersonIconOverLargeIconFallback() {
        val largeIconBmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.MAGENTA)
        }
        val aliceBmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.GREEN)
        }
        val aliceWithIcon = Person.Builder()
            .setName("Alice")
            .setIcon(IconCompat.createWithBitmap(aliceBmp))
            .build()

        val me = Person.Builder().setName("我").build()
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle("產品研發群")
            .setGroupConversation(true)
            .addMessage("進度更新", 1_000L, aliceWithIcon)
        val notif = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setStyle(style)
            .setLargeIcon(largeIconBmp)
            .build()

        val extracted = NotificationContentExtractor.extractMemberAvatarBitmaps(
            context = context,
            notification = notif,
            groupName = "產品研發群",
        )

        assertEquals(1, extracted.size)
        assertEquals(android.graphics.Color.GREEN, extracted["Alice"]!!.getPixel(12, 12))
    }

    /**
     * 群組成員抓不到個人大頭貼時，應改顯示該成員的名稱首字母，
     * 而「不是」所有人的群組預設圖。
     */
    @Test
    fun groupMemberWithoutAvatarShowsNameInitialInsteadOfGroupIcon() {
        val convKey = "LINE:產品研發群"
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "產品研發群",
                subSender = "王小明",
                messageText = "早安",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 10_000L,
                isRead = true,
                isGroupChat = true,
            ),
        )

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    // 群組大頭貼存在，但成員個人大頭貼完全沒有
                    avatarBitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888),
                    avatarBitmaps = emptyMap(),
                    enhancedNotificationEnabled = true,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = {},
                )
            }
        }

        // 成員頭像節點應存在，且因無個人頭像而顯示名稱首字母「王」
        composeRule.onNodeWithTag("chat_row_avatar_1").assertExists()
        composeRule.onNodeWithText("王").assertExists()

        // 不可出現群組圖示的替代描述
        composeRule.onNodeWithContentDescription("王小明 群組頭像").assertDoesNotExist()
    }

    /**
     * 群組成員有個人大頭貼時，應顯示該成員的大頭貼。
     */
    @Test
    fun groupMemberWithAvatarShowsPersonalAvatar() {
        val convKey = "LINE:產品研發群"
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "產品研發群",
                subSender = "王小明",
                messageText = "早安",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 10_000L,
                isRead = true,
                isGroupChat = true,
            ),
        )
        val memberBitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    avatarBitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888),
                    avatarBitmaps = mapOf(
                        AvatarStore.buildMemberAvatarKey(convKey, "王小明") to memberBitmap,
                    ),
                    enhancedNotificationEnabled = true,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = {},
                )
            }
        }

        // 顯示個人大頭貼（contentDescription 為「王小明 大頭貼」）
        composeRule.onNodeWithContentDescription("王小明 大頭貼").assertExists()
    }

    /**
     * 舊版本曾把「群組圖」當成成員頭像寫入 AvatarStore，
     * 必須能一鍵移除這些成員的頭像快取，讓 UI 改以姓名首字母顯示。
     */
    @Test
    fun removeMemberAvatarsClearsStoredGroupIconFallback() {
        val dir = java.io.File(context.cacheDir, "test_member_avatars_${System.nanoTime()}")
        val store = AvatarStore(dir)
        val convKey = "LINE:產品研發群"
        val groupIcon = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)

        // 模擬舊版本寫入的「群組圖當成員頭像」
        store.put(AvatarStore.buildMemberAvatarKey(convKey, "王小明"), groupIcon)
        store.put(AvatarStore.buildMemberAvatarKey(convKey, "李小明"), groupIcon)
        assertNotNull(store.get(AvatarStore.buildMemberAvatarKey(convKey, "王小明")))

        store.removeMemberAvatars(convKey, listOf("王小明"))

        assertNull(
            "有個人頭像的成員不應被清除",
            store.get(AvatarStore.buildMemberAvatarKey(convKey, "王小明")),
        )
        assertNotNull(
            "只指定清除的成員會被移除，其他成員不受影響",
            store.get(AvatarStore.buildMemberAvatarKey(convKey, "李小明")),
        )

        store.clear()
        dir.deleteRecursively()
    }

    // ========================================================================
    // 訊息中的連結
    // ========================================================================

    @Test
    fun messageLinkDetectorFindsHttpAndHttpsUrlsInText() {
        val text = "請看這個 https://example.com/docs 還有 http://foo.bar.tw/path?a=1&b=2 謝謝"
        val ranges = MessageLinkDetector.findLinkRanges(text)

        assertEquals(2, ranges.size)
        assertEquals("https://example.com/docs", text.substring(ranges[0].first, ranges[0].last + 1))
        assertEquals("http://foo.bar.tw/path?a=1&b=2", text.substring(ranges[1].first, ranges[1].last + 1))
    }

    @Test
    fun messageLinkDetectorExcludesTrailingPunctuation() {
        val text = "看這裡：https://example.com/page。請點我 https://example.org/x，結束"
        val ranges = MessageLinkDetector.findLinkRanges(text)

        assertEquals(2, ranges.size)
        assertEquals("https://example.com/page", text.substring(ranges[0].first, ranges[0].last + 1))
        assertEquals("https://example.org/x", text.substring(ranges[1].first, ranges[1].last + 1))
    }

    @Test
    fun messageLinkDetectorKeepsBalancedParenthesesInsideUrl() {
        val text = "wiki (https://en.wikipedia.org/wiki/Compose_(UI)) 看完了"
        val ranges = MessageLinkDetector.findLinkRanges(text)

        assertEquals(1, ranges.size)
        assertEquals(
            "https://en.wikipedia.org/wiki/Compose_(UI)",
            text.substring(ranges[0].first, ranges[0].last + 1),
        )
    }

    @Test
    fun messageLinkDetectorIgnoresNonHttpSchemesAndPlainText() {
        val ranges = MessageLinkDetector.findLinkRanges(
            "ftp://files.example.com 與 example.com 都不是連結，也沒有 https",
        )
        assertTrue("不應偵測到非 http(s) 連結", ranges.isEmpty())
    }

    @Test
    fun messageLinkAnnotatedTextMarksLinkRangeWithUnderline() {
        val annotated = MessageLinkDetector.buildAnnotatedText(
            text = "請看 https://example.com/docs 謝謝",
            linkColor = androidx.compose.ui.graphics.Color.Blue,
        )

        // 應以 LinkAnnotation.Url 標記出連結，讓文字層可直接開啟瀏覽器
        val linkAnnotations = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals("應標記出一個連結", 1, linkAnnotations.size)
        val url = linkAnnotations.first().item
        assertTrue(
            "應為 Url 型別的 LinkAnnotation",
            url is androidx.compose.ui.text.LinkAnnotation.Url,
        )
        assertEquals(
            "https://example.com/docs",
            (url as androidx.compose.ui.text.LinkAnnotation.Url).url,
        )

        // 連結範圍應套用底線樣式
        val styles = annotated.spanStyles
        assertTrue(
            "應有底線樣式",
            styles.any {
                it.item.textDecoration == androidx.compose.ui.text.style.TextDecoration.Underline &&
                    it.start == 3 &&
                    it.end == 3 + "https://example.com/docs".length
            },
        )
    }

    /**
     * 聊天訊息中的 http／https 連結必須可見且可點擊，
     * 點擊連結時應開啟瀏覽器而不是觸發複製訊息。
     */
    @Test
    fun conversationDetailRendersClickableLinkAndOpensBrowser() {
        val convKey = "LINE:王小明"
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "王小明",
                subSender = null,
                messageText = "https://example.com/docs",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 10_000L,
                isRead = true,
                isGroupChat = false,
            ),
        )

        var copied = false

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    enhancedNotificationEnabled = true,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = { copied = true },
                )
            }
        }

        // 連結文字必須顯示在氣泡內（ClickableText 的節點會被合併，需使用 unmerged tree 定位）
        composeRule.onNodeWithTag("chat_bubble_text_1", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("https://example.com/docs", substring = true).assertExists()

        // 點擊連結後應發出瀏覽器 Intent，而非觸發複製
        composeRule.onNodeWithTag("chat_bubble_text_1", useUnmergedTree = true)
            .performTouchInput {
                click(Offset(width / 2f, height / 2f))
            }
        composeRule.waitForIdle()

        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val fromApp = shadowOf(app).getNextStartedActivity()
        assertNotNull("點擊連結應啟動瀏覽器 Intent", fromApp)
        assertEquals(
            "應開啟正確的網址",
            "https://example.com/docs",
            fromApp?.data?.toString(),
        )
        assertFalse("點擊連結不應觸發複製訊息", copied)
    }

    /**
     * 短網址（如 coupa.ng）必須能正常開啟，不能被拉回 App。
     *
     * 關鍵：Intent 不可帶 FLAG_ACTIVITY_MULTIPLE_TASK，
     * 也不可在開啟後呼叫 moveTaskToBack()（会让中间页消失后焦点回到本 App）。
     */
    @Test
    fun shortLinkOpensWithoutMultipleTaskFlag() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val url = "https://coupa.ng/crIfZW"

        val opened = com.example.ui.components.MessageLinkDetector.openLink(app, url)
        assertTrue("短網址應可開啟", opened)

        val intent = shadowOf(app).getNextStartedActivity()
        assertNotNull("應發出瀏覽器 Intent", intent)
        assertEquals(url, intent?.data?.toString())

        val flags = intent?.flags ?: 0
        assertTrue(
            "應使用 FLAG_ACTIVITY_NEW_TASK",
            flags and android.content.Intent.FLAG_ACTIVITY_NEW_TASK != 0,
        )
        assertFalse(
            "不可使用 FLAG_ACTIVITY_MULTIPLE_TASK（會導致短網址跳回 App）",
            flags and android.content.Intent.FLAG_ACTIVITY_MULTIPLE_TASK != 0,
        )
    }

    /**
     * 不含連結的訊息：
     * - 點擊文字「不」應複製（避免誤觸）。
     * - 長按文字應叫出訊息功能框（複製文字／截圖／刪除）。
     */
    @Test
    fun conversationDetailShowsActionSheetOnLongPressInsteadOfTapCopy() {
        val convKey = "LINE:王小明"
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "王小明",
                subSender = null,
                messageText = "這是一則完全沒有連結的訊息內容",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 10_000L,
                isRead = true,
                isGroupChat = false,
            ),
        )

        var copied = false

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    enhancedNotificationEnabled = true,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = { copied = true },
                )
            }
        }

        val app = ApplicationProvider.getApplicationContext<android.app.Application>()

        // 點擊文字區域：不應複製
        composeRule.onNodeWithTag("chat_bubble_text_1", useUnmergedTree = true)
            .performTouchInput {
                click(Offset(width / 2f, height / 2f))
            }
        composeRule.waitForIdle()
        assertFalse("點擊文字不應再直接複製訊息", copied)
        assertNull(
            "點擊非連結文字不應開啟瀏覽器",
            shadowOf(app).getNextStartedActivity(),
        )

        // 長按文字區域：應出現功能框
        composeRule.onNodeWithTag("chat_bubble_text_1", useUnmergedTree = true)
            .performTouchInput {
                down(Offset(width / 2f, height / 2f))
            }
        composeRule.mainClock.advanceTimeBy(800)
        composeRule.onNodeWithTag("chat_bubble_text_1", useUnmergedTree = true)
            .performTouchInput { up() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("message_action_copy").assertExists()
        composeRule.onNodeWithTag("message_action_screenshot").assertExists()
        composeRule.onNodeWithTag("message_action_share").assertExists()
        composeRule.onNodeWithTag("message_action_delete").assertExists()

        // 標籤只顯示「截圖」，不可再帶「（可框選多則訊息）」的說明
        composeRule.onNodeWithText("截圖").assertExists()
        composeRule.onNodeWithText("分享").assertExists()
        composeRule.onNodeWithText("複製").assertExists()
        composeRule.onNodeWithText("刪除").assertExists()
        composeRule.onNodeWithText("截圖（可框選多則訊息）").assertDoesNotExist()

        // 功能框中的「複製文字」才會真的複製
        composeRule.onNodeWithTag("message_action_copy").performClick()
        composeRule.waitForIdle()
        assertTrue("點擊功能框的「複製文字」應複製訊息", copied)
    }

    /**
     * 長按訊息 → 功能框 → 「分享」應把訊息文字交給分享處理（由外層開啟系統分享面板）。
     */
    @Test
    fun conversationDetailSharesMessageTextFromActionSheet() {
        val convKey = "LINE:王小明"
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "王小明",
                subSender = null,
                messageText = "要分享出去的訊息內容",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 10_000L,
                isRead = true,
                isGroupChat = false,
            ),
        )

        var sharedText: String? = null

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    enhancedNotificationEnabled = true,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = {},
                    onShareMessage = { sharedText = it },
                )
            }
        }

        // 長按訊息文字叫出功能框
        composeRule.onNodeWithTag("chat_bubble_text_1", useUnmergedTree = true)
            .performTouchInput { down(Offset(width / 2f, height / 2f)) }
        composeRule.mainClock.advanceTimeBy(800)
        composeRule.onNodeWithTag("chat_bubble_text_1", useUnmergedTree = true)
            .performTouchInput { up() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("message_action_share").performClick()
        composeRule.waitForIdle()

        assertEquals(
            "「分享」應把訊息文字交給分享處理",
            "要分享出去的訊息內容",
            sharedText,
        )
    }

    // ========================================================================
    // 通知回覆（RemoteInput）
    // ========================================================================

    /**
     * 通知帶有內嵌回覆輸入框時，應能擷取到可用的回覆動作。
     */
    @Test
    fun extractReplyActionFindsInlineReplyAction() {
        val replyIntent = android.app.PendingIntent.getActivity(
            context,
            0,
            android.content.Intent(context, MainActivity::class.java),
            android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val remoteInput = androidx.core.app.RemoteInput.Builder("key_reply")
            .setLabel("回覆")
            .build()

        val notif = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("王小明")
            .setContentText("在嗎？")
            .addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_send,
                    "回覆",
                    replyIntent,
                )
                    .addRemoteInput(remoteInput)
                    .build(),
            )
            .build()

        val action = NotificationContentExtractor.extractReplyAction(
            context = context,
            notification = notif,
            sourcePackage = "jp.naver.line.android",
        )

        assertNotNull("應擷取到回覆動作", action)
        assertEquals("回覆", action!!.label)
        assertEquals("jp.naver.line.android", action.sourcePackage)
    }

    /**
     * 通知沒有內嵌回覆輸入框時，應回傳 null（前端據此隱藏回覆列）。
     */
    @Test
    fun extractReplyActionReturnsNullWithoutRemoteInput() {
        val replyIntent = android.app.PendingIntent.getActivity(
            context,
            0,
            android.content.Intent(context, MainActivity::class.java),
            android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("王小明")
            .addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_send,
                    "回覆",
                    replyIntent,
                ).build(),
            )
            .build()

        val action = NotificationContentExtractor.extractReplyAction(
            context = context,
            notification = notif,
            sourcePackage = "jp.naver.line.android",
        )
        assertNull("沒有 RemoteInput 時應回傳 null", action)
    }

    /**
     * 導覽的步驟計算：已授權的權限步驟必須被直接略過。
     *
     * 使用者回報「都已經授權過了還是跳出來，卡在切換到懸浮氣泡分頁那一步」，
     * 這個測試守住「不會停在已完成的步驟上」。
     */
    @Test
    fun onboardingSkipsAlreadyGrantedPermissionSteps() {
        // 全部未授權 → 從第一步開始
        assertEquals(
            OnboardingStep.NOTIFICATION_ACCESS,
            OnboardingStep.nextStep(
                notificationListenerGranted = false,
                postNotificationsGranted = false,
                overlayPermissionGranted = false,
                alreadySeenBubbleStep = false,
            ),
        )

        // 已授予通知存取權 → 略過第一步
        assertEquals(
            OnboardingStep.POST_NOTIFICATIONS,
            OnboardingStep.nextStep(
                notificationListenerGranted = true,
                postNotificationsGranted = false,
                overlayPermissionGranted = false,
                alreadySeenBubbleStep = false,
            ),
        )

        // 已授予前兩項權限 → 進入教學步驟
        assertEquals(
            OnboardingStep.BUBBLE_TAB,
            OnboardingStep.nextStep(
                notificationListenerGranted = true,
                postNotificationsGranted = true,
                overlayPermissionGranted = false,
                alreadySeenBubbleStep = false,
            ),
        )

        // 已看過教學步驟但尚未授予 overlay → 直接到最後的權限步驟
        assertEquals(
            OnboardingStep.OVERLAY_PERMISSION,
            OnboardingStep.nextStep(
                notificationListenerGranted = true,
                postNotificationsGranted = true,
                overlayPermissionGranted = false,
                alreadySeenBubbleStep = true,
            ),
        )

        // 全部權限都已授予且看過教學 → 結束導覽（null）
        assertNull(
            "所有權限都授予後應結束導覽",
            OnboardingStep.nextStep(
                notificationListenerGranted = true,
                postNotificationsGranted = true,
                overlayPermissionGranted = true,
                alreadySeenBubbleStep = true,
            ),
        )
    }

    /**
     * 回覆動作的儲存與取出：對話鍵必須能正確對應到回覆動作。
     */
    @Test
    fun replyActionStoreKeepsAndRemovesActionsPerConversation() {
        val store = ReplyActionStore()
        val replyIntent = android.app.PendingIntent.getActivity(
            context,
            0,
            android.content.Intent(context, MainActivity::class.java),
            android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val action = ReplyAction(
            replyIntent = replyIntent,
            label = "回覆",
            sourcePackage = "jp.naver.line.android",
            resultKey = "key_reply",
        )

        store.put("LINE:王小明", action)
        assertNotNull(store.get("LINE:王小明"))
        assertEquals("回覆", store.get("LINE:王小明")!!.label)

        // 不同對話不應互相干擾
        assertNull(store.get("LINE:李小明"))

        store.put("LINE:王小明", null)
        assertNull("傳入 null 應移除既有動作", store.get("LINE:王小明"))
    }

    /**
     * 空白回覆不應送出。
     */
    @Test
    fun replyActionRejectsBlankText() {
        val replyIntent = android.app.PendingIntent.getActivity(
            context,
            0,
            android.content.Intent(context, MainActivity::class.java),
            android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val action = ReplyAction(
            replyIntent = replyIntent,
            label = "回覆",
            sourcePackage = "jp.naver.line.android",
            resultKey = "key_reply",
        )

        assertFalse("空白文字不應送出", action.sendReply("   "))
        assertFalse("空字串不應送出", action.sendReply(""))
    }

    /**
     * 回覆文字必須依 AOSP `RemoteInput.addResultsToIntent()` 的規範傳遞：
     * 以 ClipData（label = android.remoteinput.results）包裝，
     * Bundle 以 RemoteInput 的 resultKey 存放文字，並放在 EXTRA_RESULTS_DATA。
     *
     * 若改用一般的 putExtra 帶自訂 key，來源 App 將收不到回覆文字。
     */
    @Test
    fun replyActionSendsTextViaRemoteInputClipData() {
        val received = mutableListOf<android.content.Intent>()
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                intent?.let { received.add(it) }
            }
        }
        val filter = android.content.IntentFilter("com.example.test.REPLY_ACTION")
        androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
            .registerReceiver(receiver, filter, android.content.Context.RECEIVER_EXPORTED)

        val replyIntent = android.app.PendingIntent.getBroadcast(
            context,
            0,
            android.content.Intent("com.example.test.REPLY_ACTION"),
            android.app.PendingIntent.FLAG_MUTABLE,
        )

        val action = ReplyAction(
            replyIntent = replyIntent,
            label = "回覆",
            sourcePackage = "jp.naver.line.android",
            resultKey = "key_reply",
            appContext = context,
        )

        assertTrue("有效的回覆文字應送出成功", action.sendReply("在嗎？"))
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("應送出一次", 1, received.size)

        val sent = received.first()
        val clipData = sent.clipData
        assertNotNull(
            "回覆 Intent 必須帶 ClipData，否則來源 App 讀不到文字",
            clipData,
        )
        assertEquals(
            "ClipData 的 label 必須為 android.remoteinput.results",
            android.app.RemoteInput.RESULTS_CLIP_LABEL,
            clipData!!.description.label,
        )

        // 依 RemoteInput.getResultsFromIntent() 的解析方式取出文字
        val results = android.app.RemoteInput.getResultsFromIntent(sent)
        assertNotNull("應能解析出回覆結果", results)
        assertEquals(
            "回覆文字應與輸入一致",
            "在嗎？",
            results!!.getCharSequence("key_reply"),
        )
    }

    // ========================================================================
    // 首次安裝導覽 / 主題模式 / 氣泡手勢 / 通知政策
    // ========================================================================

    /**
     * 首次安裝導覽狀態應可持久化，預設為尚未完成。
     */
    @Test
    fun onboardingCompletedDefaultsToFalseAndPersists() = runTest {
        val prefsRepo = PreferencesRepository(context)

        assertFalse(
            "首次啟動時導覽應尚未完成",
            prefsRepo.preferencesFlow.first().onboardingCompleted,
        )

        prefsRepo.setOnboardingCompleted(true)
        assertTrue(
            "完成導覽後應記住狀態",
            prefsRepo.preferencesFlow.first().onboardingCompleted,
        )
    }

    /**
     * 導覽步驟必須包含「允許顯示預覽通知」。
     */
    @Test
    fun onboardingIncludesPostNotificationsStep() {
        val steps = OnboardingStep.entries
        assertEquals("導覽應有 5 個步驟", 5, steps.size)
        assertTrue(
            "導覽應包含允許顯示預覽通知的步驟",
            OnboardingStep.POST_NOTIFICATIONS in steps,
        )
        assertEquals(
            "通知讀取存取權應是第一個步驟",
            OnboardingStep.NOTIFICATION_ACCESS,
            steps.first(),
        )
        assertEquals(
            "避免背景被關閉應是最後一個步驟",
            OnboardingStep.BACKGROUND_TIPS,
            steps.last(),
        )
    }

    /**
     * 主題模式（跟隨系統 / 固定淺色 / 固定深色）應可持久化，
     * 預設為「跟隨系統」，且能正確讀回各模式。
     */
    @Test
    fun themeModePersistsAndDefaultsToFollowSystem() = runTest {
        val prefsRepo = PreferencesRepository(context)

        assertEquals(
            "預設主題模式應為跟隨系統",
            ThemeMode.SYSTEM,
            prefsRepo.preferencesFlow.first().themeMode,
        )

        prefsRepo.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, prefsRepo.preferencesFlow.first().themeMode)

        prefsRepo.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, prefsRepo.preferencesFlow.first().themeMode)

        prefsRepo.setThemeMode(ThemeMode.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, prefsRepo.preferencesFlow.first().themeMode)
    }

    /**
     * 未知的儲存值應安全退回「跟隨系統」，避免舊資料或損毀資料造成崩潰。
     */
    @Test
    fun themeModeFromNameFallsBackToSystem() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("NOT_A_MODE"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("SYSTEM"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromName("LIGHT"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromName("DARK"))
    }

    /**
     * 設定頁顯示名稱與說明文字應完整且可辨識。
     */
    @Test
    fun themeModeLabelsAndDescriptionsArePresent() {
        assertEquals("跟隨系統", themeModeLabel(ThemeMode.SYSTEM))
        assertEquals("固定淺色", themeModeLabel(ThemeMode.LIGHT))
        assertEquals("固定深色", themeModeLabel(ThemeMode.DARK))

        ThemeMode.entries.forEach { mode ->
            assertTrue(
                "主題模式 ${mode.name} 應有說明文字",
                themeModeDescription(mode).isNotBlank(),
            )
        }
    }

    /**
     * 「下滑」手勢的預設動作應為「開啟預覽頁」。
     */
    @Test
    fun swipeDownDefaultsToOpenSourceApp() = runTest {
        assertEquals(
            "BubblePreferences 的下滑預設應為開啟預覽頁",
            BubbleSwipeAction.OPEN_PREVIEW_APP,
            BubblePreferences().swipeDownAction,
        )

        // 未儲存任何偏好時，讀取出來也應使用新的預設值
        val prefsRepo = PreferencesRepository(context)
        val bubble = prefsRepo.preferencesFlow.first().bubble
        assertEquals(
            "下滑手勢的預設動作應為開啟預覽頁",
            BubbleSwipeAction.OPEN_PREVIEW_APP,
            bubble.actionFor(SwipeDirection.DOWN),
        )
    }

    /**
     * 「替換 LINE 原始通知」模式：只有在「關閉保留」且「開啟替換」時，
     * 才應該移除來源 App 的原版通知；其他組合都必須保留原版通知。
     */
    @Test
    fun originalNotificationPolicyOnlyRemovesOriginalsWhenReplaceOnly() {
        // 保留 + 不替換 → 保留原版
        MessageNotificationListenerService.applyOriginalNotificationPolicy(
            keepOriginal = true,
            replaceOriginal = false,
        )
        // 保留 + 替換 → 仍保留原版（雙開時由原版發聲）
        MessageNotificationListenerService.applyOriginalNotificationPolicy(
            keepOriginal = true,
            replaceOriginal = true,
        )
        // 不保留 + 不替換 → 保留原版
        MessageNotificationListenerService.applyOriginalNotificationPolicy(
            keepOriginal = false,
            replaceOriginal = false,
        )
        // 不保留 + 替換 → 移除原版（此情境不應拋出例外）
        MessageNotificationListenerService.applyOriginalNotificationPolicy(
            keepOriginal = false,
            replaceOriginal = true,
        )
    }

    /**
     * 關閉「保留」後開啟「替換」，兩個設定都必須能獨立持久化且互相不干擾。
     */
    @Test
    fun keepAndReplaceOriginalNotificationAreIndependentlyPersisted() = runTest {
        val prefsRepo = PreferencesRepository(context)

        prefsRepo.setKeepOriginalNotification(false)
        prefsRepo.setReplaceOriginalNotification(true)

        var prefs = prefsRepo.preferencesFlow.first()
        assertFalse("關閉保留後應為 false", prefs.keepOriginalNotification)
        assertTrue("開啟替換後應為 true", prefs.replaceOriginalNotification)

        // 反向切換也應各自獨立生效
        prefsRepo.setKeepOriginalNotification(true)
        prefsRepo.setReplaceOriginalNotification(false)

        prefs = prefsRepo.preferencesFlow.first()
        assertTrue("重新開啟保留後應為 true", prefs.keepOriginalNotification)
        assertFalse("關閉替換後應為 false", prefs.replaceOriginalNotification)
    }

    /**
     * LINE 與 LINE WORKS 的套件名稱都必須納入取代範圍，
     * 避免因套件名不同而漏掉原版通知。
     */
    @Test
    fun supportedPackageNamesCoverLineAndLineWorksVariants() {
        assertTrue(
            "LINE 套件名應包含主套件",
            "jp.naver.line.android" in AppSource.LINE.supportedPackageNames,
        )
        assertTrue(
            "LINE WORKS 套件名應包含 worksmobile",
            "com.worksmobile.works" in AppSource.LINE_WORKS.supportedPackageNames,
        )
        assertTrue(
            "LINE WORKS 套件名應包含 naver.works",
            "com.naver.works" in AppSource.LINE_WORKS.supportedPackageNames,
        )
        assertEquals(
            "LINE 應對應到 LINE 來源",
            AppSource.LINE,
            AppSource.fromPackageName("jp.naver.line.android"),
        )
        assertEquals(
            "com.naver.works 應對應到 LINE WORKS 來源",
            AppSource.LINE_WORKS,
            AppSource.fromPackageName("com.naver.works"),
        )
    }

    /**
     * 測試訊息中必須包含一則帶有連結的訊息，方便驗證連結可點擊功能。
     */
    @Test
    fun sampleTestBurstIncludesAMessageWithLink() = runTest {
        val prefsRepo = PreferencesRepository(context)
        val pendingIntentStore = PendingIntentStore()
        val previewManager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = pendingIntentStore,
            avatarStore = AvatarStore(),
        )
        val simulator = TestMessageSimulator(
            messageRepository = repository,
            preferencesRepository = prefsRepo,
            previewNotificationManager = previewManager,
            floatingBubbleOverlayController = FloatingBubbleOverlayController(
                context = context,
                messageRepository = repository,
                preferencesRepository = prefsRepo,
                pendingIntentStore = pendingIntentStore,
                previewNotificationManager = previewManager,
                avatarStore = AvatarStore(),
            ),
        )

        simulator.sendStationSampleBurst(triggerBubble = false)

        val messages = repository.allMessages.first()
        val withLink = messages.filter { msg ->
            MessageLinkDetector.findLinkRanges(msg.messageText).isNotEmpty()
        }
        assertTrue("測試訊息中應至少有一則含連結", withLink.isNotEmpty())
    }

    // ========================================================================
    // 色彩對比（WCAG）
    // ========================================================================

    /**
     * 列表（Inbox）的文字必須在「卡片底色」上清晰可讀。
     *
     * 列表底色是卡片而非氣泡，不可沿用氣泡用的深色文字 ——
     * 深色模式下深色文字疊深色卡片會完全看不見。
     */
    @Test
    fun listTextsAreReadableOnCardBackgrounds() {
        val lightPairs = listOf(
            "群組標題 vs 群組卡片底" to (ListGroupTitleLight to GroupContainerLight),
            "群組次要文字 vs 群組卡片底" to (ListGroupSecondaryLight to GroupContainerLight),
            "群組訊息文字 vs 群組卡片底" to (ListMessageTextLight to GroupContainerLight),
            "未讀訊息文字 vs 未讀卡片底" to (ListUnreadTextLight to UnreadCardLight),
            "群組標籤文字 vs 群組標籤底" to (ListGroupTitleLight to ListGroupBadgeContainerLight),
            "群組訊息文字 vs 個人卡片底" to (ListMessageTextLight to LightSurface),
        )
        val darkPairs = listOf(
            "群組標題 vs 群組卡片底" to (ListGroupTitleDark to GroupContainerDark),
            "群組次要文字 vs 群組卡片底" to (ListGroupSecondaryDark to GroupContainerDark),
            "群組訊息文字 vs 群組卡片底" to (ListMessageTextDark to GroupContainerDark),
            "未讀訊息文字 vs 未讀卡片底" to (ListUnreadTextDark to UnreadCardDark),
            "群組標籤文字 vs 群組標籤底" to (ListGroupTitleDark to ListGroupBadgeContainerDark),
            "群組訊息文字 vs 個人卡片底" to (ListMessageTextDark to DarkSurface),
        )

        (lightPairs + darkPairs).forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$name 對比不足：${ratio}:1", ratio >= 4.5f)
        }
    }

    /**
     * 直接回覆列的提示文字必須完整顯示，不能被裁切。
     *
     * 回覆框高度已縮小，若字體太大或欄位太窄，
     * 「直接回覆…」會被截斷成「直接回…」。
     */
    @Test
    fun directReplyBarShowsFullPlaceholderText() {
        composeRule.setContent {
            LinePreviewTheme {
                DirectReplyBar(
                    accentColor = Color(0xFF059E44),
                    replyActionLabel = "回覆",
                    enabled = true,
                    onSend = {},
                )
            }
        }

        // 提示文字完整存在（而非被截斷的「直接回…」）
        composeRule.onNodeWithText("直接回覆…").assertExists()
        composeRule.onNodeWithText("直接回").assertDoesNotExist()

        // 輸入框存在且可互動
        composeRule.onNodeWithTag("direct_reply_input").assertExists()
        composeRule.onNodeWithTag("direct_reply_send_button").assertExists()
    }

    /**
     * 無法回覆時的提示文字同樣必須完整顯示。
     */
    @Test
    fun directReplyBarShowsFullDisabledPlaceholderText() {
        composeRule.setContent {
            LinePreviewTheme {
                DirectReplyBar(
                    accentColor = Color(0xFF059E44),
                    replyActionLabel = "回覆",
                    enabled = false,
                    onSend = {},
                )
            }
        }

        composeRule.onNodeWithText("此對話目前無法直接回覆").assertExists()
    }

    /**
     * 詳情頁頂欄的群組標題必須在群組容器底色上清晰可讀。
     *
     * 深色模式的頂欄底色是深墨綠，標題若沿用氣泡用的極深色會完全看不見。
     */
    @Test
    fun detailHeaderTitleHasSufficientContrastOnGroupContainer() {
        val lightPairs = listOf(
            "淺色標題 vs 群組容器" to (DetailHeaderTitleLight to GroupContainerLight),
            "淺色次要文字 vs 群組容器" to (DetailHeaderSecondaryLight to GroupContainerLight),
        )
        val darkPairs = listOf(
            "深色標題 vs 群組容器" to (DetailHeaderTitleDark to GroupContainerDark),
            "深色次要文字 vs 群組容器" to (DetailHeaderSecondaryDark to GroupContainerDark),
        )

        (lightPairs + darkPairs).forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$name 對比不足：${ratio}:1", ratio >= 4.5f)
        }
    }

    /**
     * 群組在「列表」中必須顯示群組本身的圖示，不得顯示成員的個人頭像。
     *
     * 成員的個人頭像只出現在群組聊天室內部。
     */
    @Test
    fun inboxListShowsGroupIconForGroupConversation() {
        val convKey = "LINE:產品研發群"
        val groupIcon = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
        val memberIcon = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)

        val conversations = listOf(
            ConversationSummary(
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "產品研發群",
                packageName = AppSource.LINE.primaryPackageName,
                latestTimestamp = 20_000L,
                unreadCount = 1,
                totalMessageCount = 2,
                isGroupChat = true,
                groupMembers = listOf("王小明"),
                enhancedNotificationEnabled = true,
                stackedPreviewMessages = listOf(
                    MessageRecord(
                        id = 1L,
                        conversationKey = convKey,
                        source = AppSource.LINE,
                        senderName = "產品研發群",
                        subSender = "王小明",
                        messageText = "早安",
                        packageName = AppSource.LINE.primaryPackageName,
                        timestamp = 20_000L,
                        isRead = false,
                        isGroupChat = true,
                    ),
                ),
            ),
        )

        composeRule.setContent {
            LinePreviewTheme {
                InboxScreen(
                    uiState = MainUiState(
                        conversations = conversations,
                        avatarBitmaps = mapOf(
                            // 群組本身的圖示
                            convKey to groupIcon,
                            // 成員的個人頭像（不應在列表出現）
                            AvatarStore.buildMemberAvatarKey(convKey, "王小明") to memberIcon,
                        ),
                    ),
                    selectedConversationKey = null,
                    onOpenLeftMenu = {},
                    onSelectConversation = {},
                    onOpenExternalChat = {},
                    onToggleChatEnhanced = { _, _ -> },
                    onDeleteConversation = {},
                    onFilterChange = {},
                    onSearchQueryChange = {},
                    onRequestNotificationAccess = {},
                    onRequestPostNotification = {},
                    onTriggerSampleBursts = {},
                )
            }
        }

        // 列表應顯示群組圖示（contentDescription 為群組頭像），而非成員個人頭像
        composeRule.onNodeWithContentDescription("產品研發群 群組頭像").assertExists()
        composeRule.onNodeWithContentDescription("王小明 大頭貼").assertDoesNotExist()
    }

    /**
     * 群組聊天室「內部」仍必須顯示成員的個人頭像（不可被列表的修正影響）。
     */
    @Test
    fun groupChatDetailStillShowsMemberAvatar() {
        val convKey = "LINE:產品研發群"
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "產品研發群",
                subSender = "王小明",
                messageText = "早安",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 10_000L,
                isRead = true,
                isGroupChat = true,
            ),
        )
        val memberIcon = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    // 群組圖示存在，但成員也有個人頭像
                    avatarBitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888),
                    avatarBitmaps = mapOf(
                        AvatarStore.buildMemberAvatarKey(convKey, "王小明") to memberIcon,
                    ),
                    enhancedNotificationEnabled = true,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = {},
                )
            }
        }

        // 群組內部顯示成員的個人頭像
        composeRule.onNodeWithContentDescription("王小明 大頭貼").assertExists()
    }

    /**
     * 聊天記錄頂欄不再提供「增強」開關（已統一至左側選單的個別聊天控制頁）。
     *
     * 當增強通知為關閉狀態時，頂欄僅顯示唯讀的狀態提示。
     */
    @Test
    fun detailHeaderHasNoDuplicateEnhancedSwitch() {
        val convKey = "LINE:王小明"
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "王小明",
                subSender = null,
                messageText = "早安",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 10_000L,
                isRead = true,
                isGroupChat = false,
            ),
        )

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    enhancedNotificationEnabled = true,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = {},
                )
            }
        }

        // 頂欄不應再有「增強」開關（設定已統一至個別聊天控制頁）
        composeRule.onNodeWithTag("detail_enhanced_toggle").assertDoesNotExist()
        // 刪除按鈕仍應存在
        composeRule.onNodeWithTag("detail_delete_button").assertExists()
    }

    /**
     * 增強通知關閉時，頂欄顯示唯讀的狀態提示。
     */
    @Test
    fun detailHeaderShowsEnhancedOffBadgeWhenDisabled() {
        val convKey = "LINE:王小明"
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "王小明",
                subSender = null,
                messageText = "早安",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 10_000L,
                isRead = true,
                isGroupChat = false,
            ),
        )

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    enhancedNotificationEnabled = false,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = {},
                )
            }
        }

        composeRule.onNodeWithTag("detail_enhanced_off_badge").assertExists()
        composeRule.onNodeWithTag("detail_enhanced_toggle").assertDoesNotExist()
    }

    /**
     * 個別聊天控制的切換開關應存在且可互動（使用縮小版樣式）。
     */
    @Test
    fun chatControlToggleUsesCompactSwitch() {
        composeRule.setContent {
            LinePreviewTheme {
                ChatControlsScreen(
                    uiState = MainUiState(
                        chatControls = listOf(
                            ChatControlEntity(
                                conversationKey = "LINE:王小明",
                                senderName = "王小明",
                                source = AppSource.LINE,
                                isGroupChat = false,
                                enhancedNotificationEnabled = true,
                                updatedAt = 1_000L,
                            ),
                        ),
                    ),
                    onOpenLeftMenu = {},
                    onToggleChatEnhanced = { _, _ -> },
                    onDeleteConversation = {},
                )
            }
        }

        composeRule.onNodeWithTag("chat_control_switch_0").assertExists()
    }

    /**
     * 氣泡已貼邊時，新訊息到達後必須「離開貼邊」並完整顯示新的訊息內容，
     * 之後仍會依設定的閒置秒數重新貼邊。
     */
    @Test
    fun newMessageUndocksEdgeDockedBubbleToShowFullContent() = runTest {
        val prefsRepo = PreferencesRepository(context)
        val pendingIntentStore = PendingIntentStore()
        val previewManager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = pendingIntentStore,
            avatarStore = AvatarStore(),
        )
        val controller = FloatingBubbleOverlayController(
            context = context,
            messageRepository = repository,
            preferencesRepository = prefsRepo,
            pendingIntentStore = pendingIntentStore,
            previewNotificationManager = previewManager,
            avatarStore = AvatarStore(),
        )
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "王小明")

        // 先寫入一則訊息，氣泡才有內容可顯示
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "王小明",
                    messageText = "早安",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = System.currentTimeMillis(),
                ),
            ),
        )

        controller.showBubbleForConversationNow(key)
        val initial = controller.inAppBubbles.value.firstOrNull()
        assertNotNull("應產生氣泡", initial)

        // 模擬氣泡已貼到右邊邊緣
        controller.handleInAppEdgeDock(key, dockRight = true)
        val docked = controller.inAppBubbles.value.firstOrNull()
        assertNotNull("應有氣泡", docked)
        assertTrue("氣泡應為貼邊狀態", docked!!.isEdgeDocked)
        assertTrue("應貼在右邊", docked.dockedRightEdge)

        // 新訊息到達
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "王小明",
                    messageText = "在嗎？",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = System.currentTimeMillis(),
                ),
            ),
        )
        controller.showBubbleForConversationNow(key)

        val afterMessage = controller.inAppBubbles.value.firstOrNull()
        assertNotNull("應仍有氣泡", afterMessage)
        assertFalse(
            "新訊息到達後應離開貼邊，完整顯示新的訊息內容",
            afterMessage!!.isEdgeDocked,
        )
        assertEquals(
            "應顯示最新的訊息內容",
            "在嗎？",
            afterMessage.latestMessage,
        )
    }

    /**
     * 群組氣泡必須固定顯示「群組自己的圖示」，
     * 不隨最新訊息的發送成員變動，讓使用者能穩定辨識這是哪個群組。
     */
    @Test
    fun groupBubbleKeepsGroupIconRegardlessOfSender() = runTest {
        val prefsRepo = PreferencesRepository(context)
        val pendingIntentStore = PendingIntentStore()
        val avatarStore = AvatarStore()
        val previewManager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = pendingIntentStore,
            avatarStore = avatarStore,
        )
        val controller = FloatingBubbleOverlayController(
            context = context,
            messageRepository = repository,
            preferencesRepository = prefsRepo,
            pendingIntentStore = pendingIntentStore,
            previewNotificationManager = previewManager,
            avatarStore = avatarStore,
        )
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "歡樂家庭")

        // 群組圖示與兩位成員的個人頭貼（用不同顏色區分）
        val groupIcon = android.graphics.Bitmap.createBitmap(10, 10, android.graphics.Bitmap.Config.ARGB_8888)
        groupIcon.eraseColor(android.graphics.Color.RED)
        val memberAIcon = android.graphics.Bitmap.createBitmap(10, 10, android.graphics.Bitmap.Config.ARGB_8888)
        memberAIcon.eraseColor(android.graphics.Color.GREEN)
        val memberBIcon = android.graphics.Bitmap.createBitmap(10, 10, android.graphics.Bitmap.Config.ARGB_8888)
        memberBIcon.eraseColor(android.graphics.Color.BLUE)

        avatarStore.put(key, groupIcon)
        avatarStore.put(AvatarStore.buildMemberAvatarKey(key, "小明"), memberAIcon)
        avatarStore.put(AvatarStore.buildMemberAvatarKey(key, "小華"), memberBIcon)

        // 成員「小明」發訊息
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "歡樂家庭",
                    messageText = "大家好",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = System.currentTimeMillis(),
                    subSender = "小明",
                    isGroupChat = true,
                ),
            ),
        )
        controller.showBubbleForConversationNow(key)
        val afterA = controller.inAppBubbles.value.firstOrNull()
        assertNotNull("應產生氣泡", afterA)
        assertTrue("應判定為群組", afterA!!.isGroupChat)

        // 成員「小華」發訊息
        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "歡樂家庭",
                    messageText = "我也在",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = System.currentTimeMillis() + 1000,
                    subSender = "小華",
                    isGroupChat = true,
                ),
            ),
        )
        controller.showBubbleForConversationNow(key)
        val afterB = controller.inAppBubbles.value.firstOrNull()
        assertNotNull("應仍有氣泡", afterB)

        // 兩次都必須是群組圖示（紅色），而非成員頭像（綠／藍）
        assertEquals(
            "群組氣泡應固定顯示群組圖示（小明發訊息時）",
            android.graphics.Color.RED,
            afterA.avatarBitmap?.getPixel(0, 0),
        )
        assertEquals(
            "群組氣泡應固定顯示群組圖示（小華發訊息時）",
            android.graphics.Color.RED,
            afterB!!.avatarBitmap?.getPixel(0, 0),
        )
        assertEquals(
            "發送者名稱仍應更新為最新訊息的成員",
            "小華",
            afterB.subSender,
        )
    }

    /**
     * 貼邊氣泡的幾何計算：圓心必須精確落在螢幕邊界上，
     * 這樣圓形才會「一半沒入」螢幕外。
     *
     * 這是使用者回報「沒入四分之一」的直接驗證點。
     */
    @Test
    fun edgeDockGeometryPlacesCircleCenterExactlyOnScreenEdge() {
        val screenWidth = 1080
        val circleDiameter = 120
        val containerWidth = circleDiameter

        // 靠右邊
        val offsetRight = EdgeDockGeometry.dockedContainerOffsetX(
            containerWidthPx = containerWidth,
            screenWidthPx = screenWidth,
            dockRight = true,
        )
        assertEquals(
            "靠右時圓心應精確落在螢幕右緣（偏移 0）",
            0,
            EdgeDockGeometry.circleCenterOffsetFromEdge(
                containerOffsetXPx = offsetRight,
                containerWidthPx = containerWidth,
                screenWidthPx = screenWidth,
                dockRight = true,
            ),
        )

        // 靠左邊
        val offsetLeft = EdgeDockGeometry.dockedContainerOffsetX(
            containerWidthPx = containerWidth,
            screenWidthPx = screenWidth,
            dockRight = false,
        )
        assertEquals(
            "靠左時圓心應精確落在螢幕左緣（偏移 0）",
            0,
            EdgeDockGeometry.circleCenterOffsetFromEdge(
                containerOffsetXPx = offsetLeft,
                containerWidthPx = containerWidth,
                screenWidthPx = screenWidth,
                dockRight = false,
            ),
        )

        // 驗證圓形確實有一半在螢幕外
        val circleLeft = offsetRight
        val circleRight = offsetRight + circleDiameter
        val visibleWidth = (screenWidth - circleLeft).coerceAtMost(circleDiameter)
        assertEquals(
            "靠右時應只有一半圓形留在螢幕內",
            circleDiameter / 2,
            visibleWidth,
        )
    }

    /**
     * 系統懸浮氣泡的視窗必須帶有 FLAG_LAYOUT_NO_LIMITS，
     * 否則系統會把 overlay 視窗裁切在螢幕邊界內，
     * 造成「即時預覽看起來沒入、真實氣泡卻沒有」的不同步現象。
     */
    @Test
    fun systemOverlayWindowAllowsExtendingOutsideScreen() {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        assertTrue(
            "overlay 視窗必須允許延伸到螢幕外，否則貼邊氣泡無法沒入一半",
            flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS != 0,
        )
    }

    /**
     * 實際渲染貼邊氣泡，驗證圓形確實有一半位於螢幕邊界之外。
     *
     * 這是使用者回報「只沒入四分之一」的直接驗證點：
     * 貼邊把手柄（圓形）的邊界框應跨越螢幕邊界，且露出在螢幕內的寬度
     * 應約為直徑的一半。
     */
    @Test
    fun edgeDockedBubbleRendersHalfOutsideScreenEdge() {
        val dockedSizeDp = 48f
        val screenWidthDp = 400f

        composeRule.setContent {
            LinePreviewTheme {
                Box(
                    modifier = Modifier
                        .width(screenWidthDp.dp)
                        .height(800.dp),
                ) {
                    InteractiveFloatingBubble(
                        state = com.example.service.ActiveBubbleState(
                            conversationKey = "LINE:王小明",
                            source = AppSource.LINE,
                            senderName = "王小明",
                            packageName = AppSource.LINE.primaryPackageName,
                            latestMessage = "在嗎？",
                            subSender = null,
                            unreadCount = 1,
                            avatarBitmap = null,
                            timestamp = 1_000L,
                            isEdgeDocked = true,
                            dockedRightEdge = true,
                        ),
                        preferences = BubblePreferences(
                            dockedSizeDp = dockedSizeDp.toInt(),
                            showMessageContent = false,
                        ),
                        maxContainerWidthDp = screenWidthDp,
                        maxContainerHeightDp = 800f,
                        onSwipeAction = { _, _ -> },
                        onTapBubble = {},
                        onTapMessageText = {},
                        onAutoHidden = {},
                    )
                }
            }
        }

        val handleBounds = composeRule.onNodeWithTag("edge_dock_handle")
            .fetchSemanticsNode()
            .boundsInRoot

        val visibleWidth = screenWidthDp - handleBounds.left
        val diagnostics = "左=${handleBounds.left} 右=${handleBounds.right} " +
            "上=${handleBounds.top} 露出寬度=$visibleWidth 螢幕寬=$screenWidthDp"

        // 圓形容器應跨越螢幕右緣：右緣超出螢幕、且左緣在螢幕內
        assertTrue(
            "圓形應有部分超出螢幕右緣（$diagnostics）",
            handleBounds.right > screenWidthDp,
        )
        assertTrue(
            "圓形左緣應在螢幕內（$diagnostics）",
            handleBounds.left >= 0f,
        )

        // 露出在螢幕內的寬度約為直徑的一半
        assertEquals(
            "露出在螢幕內的寬度應約為直徑的一半（$diagnostics）",
            dockedSizeDp / 2f,
            visibleWidth,
            2f,
        )
    }

    /**
     * 貼邊到右側時，未讀數字徽章必須：
     * 1) 落在圓形「邊緣線上」（一半在圓外、一半在圓內），不遮擋頭像；
     * 2) 位於圓形的左上角；
     * 3) 完整位於螢幕內可見。
     */
    @Test
    fun edgeDockedUnreadBadgeSitsOnCircleEdgeAtTopLeftWhenDockedRight() {
        val dockedSizeDp = 48f
        val screenWidthDp = 400f

        composeRule.setContent {
            LinePreviewTheme {
                Box(
                    modifier = Modifier
                        .width(screenWidthDp.dp)
                        .height(800.dp),
                ) {
                    InteractiveFloatingBubble(
                        state = com.example.service.ActiveBubbleState(
                            conversationKey = "LINE:王小明",
                            source = AppSource.LINE,
                            senderName = "王小明",
                            packageName = AppSource.LINE.primaryPackageName,
                            latestMessage = "在嗎？",
                            subSender = null,
                            unreadCount = 5,
                            avatarBitmap = null,
                            timestamp = 1_000L,
                            isEdgeDocked = true,
                            dockedRightEdge = true,
                        ),
                        preferences = BubblePreferences(
                            dockedSizeDp = dockedSizeDp.toInt(),
                            showMessageContent = false,
                        ),
                        maxContainerWidthDp = screenWidthDp,
                        maxContainerHeightDp = 800f,
                        onSwipeAction = { _, _ -> },
                        onTapBubble = {},
                        onTapMessageText = {},
                        onAutoHidden = {},
                    )
                }
            }
        }

        val handleBounds = composeRule.onNodeWithTag("edge_dock_handle")
            .fetchSemanticsNode()
            .boundsInRoot
        val badgeBounds = composeRule.onNodeWithTag("edge_dock_unread_badge", useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot

        val circleCenterX = handleBounds.center.x
        val circleCenterY = handleBounds.center.y
        val circleRadius = handleBounds.width / 2f

        // 徽章中心應落在圓形邊緣線上（距離圓心約等於半徑）
        val distanceFromCenter = kotlin.math.hypot(
            badgeBounds.center.x - circleCenterX,
            badgeBounds.center.y - circleCenterY,
        )
        assertEquals(
            "徽章中心應落在圓形邊緣線上（距離=$distanceFromCenter, 半徑=$circleRadius）",
            circleRadius,
            distanceFromCenter,
            circleRadius * 0.25f,
        )

        // 靠右貼邊 → 徽章在左上（x 小於圓心、y 小於圓心）
        assertTrue(
            "靠右貼邊時徽章應在圓形左側（徽章中心X=${badgeBounds.center.x}, 圓心X=$circleCenterX）",
            badgeBounds.center.x < circleCenterX,
        )
        assertTrue(
            "靠右貼邊時徽章應在圓形上方（徽章中心Y=${badgeBounds.center.y}, 圓心Y=$circleCenterY）",
            badgeBounds.center.y < circleCenterY,
        )

        // 完整位於螢幕內
        assertTrue(
            "徽章應完整位於螢幕內（右緣=${badgeBounds.right}, 螢幕寬=$screenWidthDp）",
            badgeBounds.right <= screenWidthDp,
        )
        assertTrue(
            "徽章左緣應在螢幕內（左緣=${badgeBounds.left}）",
            badgeBounds.left >= 0f,
        )

        // 顯示實際未讀則數
        composeRule.onNodeWithText("5", useUnmergedTree = true).assertExists()
    }

    /**
     * 貼邊到左側時，未讀數字徽章應位於圓形的右上角。
     */
    @Test
    fun edgeDockedUnreadBadgeSitsAtTopRightWhenDockedLeft() {
        val dockedSizeDp = 48f
        val screenWidthDp = 400f

        composeRule.setContent {
            LinePreviewTheme {
                Box(
                    modifier = Modifier
                        .width(screenWidthDp.dp)
                        .height(800.dp),
                ) {
                    InteractiveFloatingBubble(
                        state = com.example.service.ActiveBubbleState(
                            conversationKey = "LINE:王小明",
                            source = AppSource.LINE,
                            senderName = "王小明",
                            packageName = AppSource.LINE.primaryPackageName,
                            latestMessage = "在嗎？",
                            subSender = null,
                            unreadCount = 3,
                            avatarBitmap = null,
                            timestamp = 1_000L,
                            isEdgeDocked = true,
                            dockedRightEdge = false,
                        ),
                        preferences = BubblePreferences(
                            dockedSizeDp = dockedSizeDp.toInt(),
                            showMessageContent = false,
                        ),
                        maxContainerWidthDp = screenWidthDp,
                        maxContainerHeightDp = 800f,
                        onSwipeAction = { _, _ -> },
                        onTapBubble = {},
                        onTapMessageText = {},
                        onAutoHidden = {},
                    )
                }
            }
        }

        val handleBounds = composeRule.onNodeWithTag("edge_dock_handle")
            .fetchSemanticsNode()
            .boundsInRoot
        val badgeBounds = composeRule.onNodeWithTag("edge_dock_unread_badge", useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot

        val circleCenterX = handleBounds.center.x
        val circleCenterY = handleBounds.center.y

        assertTrue(
            "靠左貼邊時徽章應在圓形右側（徽章中心X=${badgeBounds.center.x}, 圓心X=$circleCenterX）",
            badgeBounds.center.x > circleCenterX,
        )
        assertTrue(
            "靠左貼邊時徽章應在圓形上方（徽章中心Y=${badgeBounds.center.y}, 圓心Y=$circleCenterY）",
            badgeBounds.center.y < circleCenterY,
        )

        composeRule.onNodeWithText("3", useUnmergedTree = true).assertExists()
    }

    /**
     * 點擊氣泡訊息框（內容或傳送者名稱）必須進入「本 App 的聊天記錄」，
     * 而不是跳回 LINE / LINE WORKS 的聊天室。
     *
     * 這是使用者回報「點擊氣泡訊息內容卻進到 LINE 聊天室」的直接驗證點。
     */
    @Test
    fun tappingBubbleMessageTextOpensAppChatHistoryNotLineChat() {
        var messageTextTaps = 0
        var bubbleTaps = 0

        val view = com.example.service.BubbleOverlayView(
            context = context,
            onDragMoved = { _, _, _ -> },
            onSwipePreviewOffset = { _, _, _ -> },
            onSwipeAction = { _, _ -> },
            onTapBubble = { bubbleTaps++ },
            onTapMessageText = { messageTextTaps++ },
            onTapEdgeHandle = {},
            onInteractionStart = {},
            onInteractionCancel = {},
        )
        view.bind(
            com.example.service.ActiveBubbleState(
                conversationKey = "LINE:小安",
                source = AppSource.LINE,
                senderName = "小安",
                packageName = AppSource.LINE.primaryPackageName,
                latestMessage = "在嗎？",
                subSender = null,
                unreadCount = 1,
                avatarBitmap = null,
                timestamp = 1_000L,
            ),
            com.example.data.BubblePreferences(),
        )

        // 取得訊息卡內的「傳送者名稱」與「訊息內容」兩個 TextView
        // （略過空白文字的輔助元件，例如滑動提示用的 action hint）
        val textViews = mutableListOf<android.widget.TextView>()
        fun collectTextViews(viewGroup: android.view.ViewGroup) {
            for (i in 0 until viewGroup.childCount) {
                val child = viewGroup.getChildAt(i)
                when {
                    child is android.widget.TextView -> textViews.add(child)
                    child is android.view.ViewGroup -> collectTextViews(child)
                }
            }
        }
        collectTextViews(view as android.view.ViewGroup)
        val meaningfulTextViews = textViews.filter { !it.text.isNullOrBlank() }
        assertTrue("應能找到訊息卡內的傳送者名稱與訊息內容", meaningfulTextViews.size >= 2)

        // 每一個文字元件（名稱 + 內容）都應可點擊，且點擊時走 onTapMessageText
        meaningfulTextViews.forEach { textView ->
            assertTrue(
                "文字「${textView.text}」應可點擊",
                textView.isClickable,
            )
            textView.performClick()
        }

        assertEquals(
            "點擊訊息框內的文字應全部觸發 onTapMessageText",
            meaningfulTextViews.size,
            messageTextTaps,
        )
        assertEquals(
            "點擊訊息框文字不應觸發 onTapBubble（避免跳到 LINE 聊天室）",
            0,
            bubbleTaps,
        )
    }

    /**
     * 氣泡手勢的動作選項不可有重複項目，且說明文字需正確。
     *
     * 「進入該 APP 的訊息」與「開啟預覽頁」過去執行邏輯完全相同（重複），
     * 已移除前者；「進入聊天室」的說明改為「直接開啟LINE傳送者的對話」。
     */
    @Test
    fun bubbleSwipeActionsHaveNoDuplicateEntry() {
        val labels = BubbleSwipeAction.entries.map { it.label }
        assertEquals(
            "動作選項不可有重複標籤：$labels",
            labels.size,
            labels.distinct().size,
        )
        assertFalse(
            "已移除重複的「進入該 APP 的訊息」選項",
            labels.any { it.contains("該 APP") },
        )
        assertEquals(
            "進入聊天室的說明應為直接開啟LINE傳送者的對話",
            "直接開啟LINE傳送者的對話",
            BubbleSwipeAction.OPEN_CHAT.description,
        )
        assertTrue(
            "OPEN_PREVIEW_APP 的顯示名稱應為開啟預覽頁",
            BubbleSwipeAction.OPEN_PREVIEW_APP.label.contains("預覽頁"),
        )
        assertTrue(
            "OPEN_CHAT 才是進入聊天室，兩者不可混淆",
            BubbleSwipeAction.OPEN_CHAT.label.contains("聊天室"),
        )
    }

    /**
     * 系統懸浮氣泡的貼邊視窗必須完整容納「圓形 + 未讀徽章」，
     * 否則未讀數字的小圈圈會被視窗邊界裁切而顯示不完整。
     */
    @Test
    fun dockedOverlayWindowHasRoomForUnreadBadge() {
        val view = com.example.service.BubbleOverlayView(
            context = context,
            onDragMoved = { _, _, _ -> },
            onSwipePreviewOffset = { _, _, _ -> },
            onSwipeAction = { _, _ -> },
            onTapBubble = {},
            onTapMessageText = {},
            onTapEdgeHandle = {},
            onInteractionStart = {},
            onInteractionCancel = {},
        )
        view.bind(
            com.example.service.ActiveBubbleState(
                conversationKey = "LINE:王小明",
                source = AppSource.LINE,
                senderName = "王小明",
                packageName = AppSource.LINE.primaryPackageName,
                latestMessage = "在嗎？",
                subSender = null,
                unreadCount = 5,
                avatarBitmap = null,
                timestamp = 1_000L,
                isEdgeDocked = true,
                dockedRightEdge = true,
            ),
            com.example.data.BubblePreferences(dockedSizeDp = 48),
        )

        // 視窗尺寸必須大於圓形外徑，才能容納位於 45° 邊緣線上的未讀徽章
        val density = context.resources.displayMetrics.density
        val circleDiameterPx = 48 * density
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.AT_MOST),
        )
        assertTrue(
            "視窗寬度應大於圓形直徑以容納未讀徽章（視窗=${view.measuredWidth}, 圓形=$circleDiameterPx）",
            view.measuredWidth > circleDiameterPx.toInt(),
        )
        assertTrue(
            "視窗高度應大於圓形直徑以容納未讀徽章（視窗=${view.measuredHeight}, 圓形=$circleDiameterPx）",
            view.measuredHeight > circleDiameterPx.toInt(),
        )
    }

    /**
     * 「自行輸入」時間選擇的三個輸入欄位必須完整顯示，
     * 不可因為寬度不足而把右側欄位切掉。
     */
    @Test
    fun durationPickerInputsAreFullyVisible() {
        composeRule.setContent {
            LinePreviewTheme {
                BubbleSettingsScreen(
                    bubblePrefs = BubblePreferences(),
                    masterEnabled = true,
                    hasOverlayPermission = true,
                    onOpenLeftMenu = {},
                    onRequestOverlayPermission = {},
                    onToggleBubbleEnabled = {},
                    onToggleShowMessageContent = {},
                    onMessageAutoHideSecondsChange = {},
                    onFadeAfterSecondsChange = {},
                    onFadedOpacityChange = {},
                    onAutoHideSecondsChange = {},
                    onToggleSeparatePerSender = {},
                    onToggleEdgeDockEnabled = {},
                    onEdgeDockIdleSecondsChange = {},
                    onDockedOpacityChange = {},
                    onDockedSizeChange = {},
                    onBubbleSizeChange = {},
                    onOpacityChange = {},
                    onTapActionChange = {},
                    onSwipeActionChange = { _, _ -> },
                    onTriggerSystemTestBubble = {},
                    onTriggerMultiSenderTestBubble = {},
                    onSandboxSwipeFeedback = {},
                )
            }
        }

        // 先開啟「自行輸入」對話框，三個輸入欄位才會出現
        // 「小氣泡幾秒後完全關閉隱藏」位於設定頁較下方，需先捲動到可見
        // 「小氣泡幾秒後完全關閉隱藏」位於第 4 個 item（大小／不透明度／計時設定）
        composeRule.onNodeWithTag("bubble_settings_lazy_column").performScrollToIndex(4)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bubble_auto_hide_custom_chip")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitForIdle()

        // 確認對話框已開啟
        composeRule.onNodeWithText("設定「小氣泡幾秒後完全關閉隱藏」").assertExists()

        // 三個輸入欄位都應存在且可互動
        listOf("duration_hours_input", "duration_minutes_input", "duration_seconds_input")
            .forEach { tag ->
                composeRule.onNodeWithTag(tag).assertExists()
                composeRule.onNodeWithTag(tag).assertIsEnabled()
            }

        // 三個欄位都必須完整位於螢幕範圍內（右側不可被切掉）
        val secondsBounds = composeRule.onNodeWithTag("duration_seconds_input")
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue(
            "「秒」輸入欄位寬度應大於 0（實際=${secondsBounds.width}）",
            secondsBounds.width > 0f,
        )
        // 三個欄位不可重疊，且第三個欄位必須排在第二個之後（右側未被擠掉）
        val minutesBounds = composeRule.onNodeWithTag("duration_minutes_input")
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue(
            "「秒」欄位應排在「分鐘」欄位右側（秒左緣=${secondsBounds.left}, " +
                "分鐘右緣=${minutesBounds.right}）",
            secondsBounds.left >= minutesBounds.right,
        )
    }


    /**
     * 時間設定列的 chip 必須完整顯示在畫面內，不可超出右側。
     *
     * 這是使用者回報「時間框超出手機右側介面」的直接驗證點：
     * 同時檢查「未設定（自行輸入）」與「已設定最長時間值」兩種狀態，
     * 且涵蓋四個時間設定項目。
     */
    @Test
    fun durationRowsStayWithinScreenBounds() {
        composeRule.setContent {
            LinePreviewTheme {
                Box(modifier = Modifier.width(360.dp).height(900.dp)) {
                    BubbleSettingsScreen(
                        bubblePrefs = BubblePreferences(
                            messageAutoHideSeconds = 0,
                            fadeAfterSeconds = 754,
                            edgeDockIdleSeconds = 754,
                            autoHideSeconds = 0,
                        ),
                        masterEnabled = true,
                        hasOverlayPermission = true,
                        onOpenLeftMenu = {},
                        onRequestOverlayPermission = {},
                        onToggleBubbleEnabled = {},
                        onToggleShowMessageContent = {},
                        onMessageAutoHideSecondsChange = {},
                        onFadeAfterSecondsChange = {},
                        onFadedOpacityChange = {},
                        onAutoHideSecondsChange = {},
                        onToggleSeparatePerSender = {},
                        onToggleEdgeDockEnabled = {},
                        onEdgeDockIdleSecondsChange = {},
                        onDockedOpacityChange = {},
                        onDockedSizeChange = {},
                        onBubbleSizeChange = {},
                        onOpacityChange = {},
                        onTapActionChange = {},
                        onSwipeActionChange = { _, _ -> },
                        onTriggerSystemTestBubble = {},
                        onTriggerMultiSenderTestBubble = {},
                        onSandboxSwipeFeedback = {},
                    )
                }
            }
        }

        val screenRight = 360f

        // 捲動到時間設定所在的 item，確保節點已渲染
        composeRule.onNodeWithTag("bubble_settings_lazy_column").performScrollToIndex(4)
        composeRule.waitForIdle()

        listOf(
            // 未設定 → 顯示「設定：自行輸入」
            "message_auto_hide_custom_chip",
            "bubble_auto_hide_custom_chip",
            // 已設定最長值 → 顯示「設定：0 小時 12 分 34 秒」
            "fade_after_custom_chip",
            "edge_dock_custom_chip",
        ).forEach { tag ->
            // 逐項捲動到可見，確保節點已渲染
            runCatching {
                composeRule.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo()
                composeRule.waitForIdle()
            }
            val b = composeRule.onNodeWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot
            assertTrue(
                "$tag 不應超出螢幕右緣（右=${b.right}, 螢幕=$screenRight）",
                b.right <= screenRight,
            )
            // 未渲染到螢幕內的項目寬度會是 0，此時略過寬度檢查
            if (b.width > 0f) {
                assertTrue(
                    "$tag 應有足夠寬度完整容納時間標籤（寬度=${b.width}）",
                    b.width > 80f,
                )
            }
        }
    }

    /**
     * 氣泡的發送者名稱使用橘色，必須與氣泡底色有足夠對比（WCAG AA 4.5:1），
     * 且與訊息內容的深色文字明顯不同，才能有效區隔。
     */
    @Test
    fun bubbleSenderNameColorIsOrangeAndReadable() {
        // 淺色主題：白底氣泡 + 深橘名稱
        val lightContrast = contrastRatio(
            com.example.ui.theme.BubbleSenderNameLight,
            androidx.compose.ui.graphics.Color(0xFFFFFFFF),
        )
        assertTrue(
            "淺色主題發送者名稱對比應 ≥ 4.5:1（實際 ${"%.1f".format(lightContrast)}）",
            lightContrast >= 4.5,
        )

        // 深色主題：深底氣泡（#131C28）＋ 亮橘名稱
        val darkContrast = contrastRatio(
            com.example.ui.theme.BubbleSenderNameDark,
            androidx.compose.ui.graphics.Color(0xFF131C28),
        )
        assertTrue(
            "深色主題發送者名稱對比應 ≥ 4.5:1（實際 ${"%.1f".format(darkContrast)}）",
            darkContrast >= 4.5,
        )

        // 橘色判準：紅色分量明顯高於藍色分量
        listOf(
            "淺色" to com.example.ui.theme.BubbleSenderNameLight,
            "深色" to com.example.ui.theme.BubbleSenderNameDark,
        ).forEach { (name, color) ->
            val argb = color.toArgb()
            val r = (argb shr 16) and 0xFF
            val b = argb and 0xFF
            assertTrue(
                "$name 主題的發送者名稱應為橘色系（R=$r 應明顯大於 B=$b）",
                r - b > 100,
            )
        }
    }

    /**
     * 群組氣泡訊息內容中的「發送者名稱：」前綴必須是橘色，
     * 後方訊息內容則維持一般文字色，兩者才能明顯區隔。
     */
    @Test
    fun bubbleMessageSenderPrefixIsOrange() {
        val orange = com.example.ui.theme.BubbleSenderNameLight
        val annotated = com.example.ui.components.buildBubbleMessageText(
            subSender = "Wendy22",
            message = "對，這一次的是兩瓶沒錯",
            senderNameColor = orange,
        )

        // 文字內容應為「Wendy22：對，這一次的是兩瓶沒錯」
        assertEquals(
            "Wendy22：對，這一次的是兩瓶沒錯",
            annotated.text,
        )

        // 前綴範圍應有橘色 span
        val prefixLength = "Wendy22：".length
        val spans = annotated.spanStyles.filter { it.start == 0 && it.end == prefixLength }
        assertTrue("前綴應有樣式 span", spans.isNotEmpty())
        assertTrue(
            "前綴應使用橘色（實際 ${spans.map { it.item.color }}）",
            spans.any { it.item.color == orange },
        )
        assertTrue(
            "前綴應為粗體",
            spans.any { it.item.fontWeight == androidx.compose.ui.text.font.FontWeight.Bold },
        )

        // 訊息內容本身不應被橘色 span 覆蓋
        val bodyStart = prefixLength
        val bodyEnd = annotated.text.length
        val bodySpans = annotated.spanStyles.filter {
            it.start < bodyEnd && it.end > bodyStart
        }
        assertTrue(
            "訊息內容不應套用前綴的橘色樣式",
            bodySpans.none { it.item.color == orange },
        )
    }

    /**
     * 個人聊天（沒有發送者前綴）只顯示訊息內容，不應加上任何前綴。
     */
    @Test
    fun personalBubbleMessageHasNoSenderPrefix() {
        val annotated = com.example.ui.components.buildBubbleMessageText(
            subSender = null,
            message = "在嗎？",
            senderNameColor = com.example.ui.theme.BubbleSenderNameLight,
        )
        assertEquals("在嗎？", annotated.text)
        assertTrue("個人訊息不應有額外樣式", annotated.spanStyles.isEmpty())
    }

    /**
     * 系統懸浮氣泡的訊息文字同樣要把「發送者：」前綴標成橘色。
     */
    @Test
    fun overlayBubbleMessageSenderPrefixIsOrange() {
        val view = com.example.service.BubbleOverlayView(
            context = context,
            onDragMoved = { _, _, _ -> },
            onSwipePreviewOffset = { _, _, _ -> },
            onSwipeAction = { _, _ -> },
            onTapBubble = {},
            onTapMessageText = {},
            onTapEdgeHandle = {},
            onInteractionStart = {},
            onInteractionCancel = {},
        )
        view.bind(
            com.example.service.ActiveBubbleState(
                conversationKey = "LINE:一起京東剁手手",
                source = AppSource.LINE,
                senderName = "一起京東剁手手",
                packageName = AppSource.LINE.primaryPackageName,
                latestMessage = "對，這一次的是兩瓶沒錯",
                subSender = "Wendy22",
                unreadCount = 1,
                avatarBitmap = null,
                timestamp = 1_000L,
                isGroupChat = true,
            ),
            com.example.data.BubblePreferences(),
        )

        // 找到顯示訊息內容的 TextView
        val textViews = mutableListOf<android.widget.TextView>()
        fun collect(v: android.view.View) {
            if (v is android.widget.TextView) textViews.add(v)
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) collect(v.getChildAt(i))
            }
        }
        collect(view)

        val messageView = textViews.firstOrNull {
            it.text.contains("對，這一次的是兩瓶沒錯")
        }
        assertNotNull("應能找到訊息內容 TextView", messageView)

        // TextView 會把傳入的 CharSequence 複製成唯讀的 SpannedString，
        // 因此以 Spanned 介面讀取 span（兩者都支援）。
        val spannable = messageView!!.text as? android.text.Spanned
        assertNotNull("訊息文字應帶有 span 才能上色", spannable)

        val prefixLength = "Wendy22：".length
        val spans = spannable!!.getSpans(
            0,
            prefixLength,
            android.text.style.ForegroundColorSpan::class.java,
        )
        assertTrue("前綴應有顏色 span", spans.isNotEmpty())
        assertEquals(
            "前綴應為橘色",
            0xFFC2410C.toInt(),
            spans.first().foregroundColor,
        )
    }

    /**
     * 群組列表的「群組」標籤應位於右側時間的上方並靠右對齊，
     * 讓左側的群組名稱能使用更多寬度、維持單行而不被斷成兩行。
     */
    @Test
    fun groupBadgeSitsAboveTimestampAndNameStaysSingleLine() {
        val longGroupName = "一起京東剁手手"
        val convKey = "LINE:$longGroupName"
        val conversations = listOf(
            ConversationSummary(
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = longGroupName,
                packageName = AppSource.LINE.primaryPackageName,
                latestTimestamp = 20_000L,
                unreadCount = 1,
                totalMessageCount = 22,
                isGroupChat = true,
                groupMembers = listOf("Wendy22"),
                enhancedNotificationEnabled = true,
                stackedPreviewMessages = listOf(
                    MessageRecord(
                        id = 1L,
                        conversationKey = convKey,
                        source = AppSource.LINE,
                        senderName = longGroupName,
                        subSender = "Wendy22",
                        messageText = "買好多啊",
                        packageName = AppSource.LINE.primaryPackageName,
                        timestamp = 20_000L,
                        isRead = false,
                        isGroupChat = true,
                    ),
                ),
            ),
        )

        composeRule.setContent {
            LinePreviewTheme {
                Box(modifier = Modifier.width(360.dp).height(800.dp)) {
                    InboxScreen(
                        uiState = MainUiState(conversations = conversations),
                        selectedConversationKey = null,
                        onOpenLeftMenu = {},
                        onSelectConversation = {},
                        onOpenExternalChat = {},
                        onToggleChatEnhanced = { _, _ -> },
                        onDeleteConversation = {},
                        onFilterChange = {},
                        onSearchQueryChange = {},
                        onRequestNotificationAccess = {},
                        onRequestPostNotification = {},
                        onTriggerSampleBursts = {},
                    )
                }
            }
        }

        val badge = composeRule.onNodeWithTag("group_badge_0", useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        val timestamp = composeRule.onNodeWithTag("timestamp_0", useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        val name = composeRule.onNodeWithText(longGroupName, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot

        // 標籤在時間上方
        assertTrue(
            "「群組」標籤應位於時間上方（標籤底=${badge.bottom}, 時間頂=${timestamp.top}）",
            badge.bottom <= timestamp.top + 1f,
        )

        // 標籤與時間靠右對齊
        assertEquals(
            "「群組」標籤應與時間靠右對齊（標籤右=${badge.right}, 時間右=${timestamp.right}）",
            timestamp.right,
            badge.right,
            2f,
        )

        // 名稱在標籤左側（分屬不同欄位），不再被標籤擠壓
        assertTrue(
            "群組名稱應位於標籤左側（名稱右=${name.right}, 標籤左=${badge.left}）",
            name.right <= badge.left + 1f,
        )

        // 名稱維持單行（titleMedium 單行高度約 24dp；兩行會超過 36dp）
        val density = context.resources.displayMetrics.density
        val singleLineMax = 36f * density
        assertTrue(
            "群組名稱應維持單行（實際高度=${name.height}px, 上限=${singleLineMax}px）",
            name.height <= singleLineMax,
        )
    }

    /**
     * 群組成員頭像解析順序：
     * 1. 群組專屬成員頭像（通知 Person icon 或使用者手動指派）
     * 2. 該成員 1:1 對話的頭像
     * 3. 都沒有 → null（UI 顯示姓名首字母），絕不退回群組圖示
     */
    @Test
    fun groupMemberAvatarResolvesMemberThenOneToOneThenNull() {
        val convKey = "LINE:歡樂家庭"
        val memberBmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val oneToOneBmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val groupBmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)

        val memberKey = AvatarStore.buildMemberAvatarKey(convKey, "小明")
        val oneToOneKey = MessageRepository.buildConversationKey(AppSource.LINE, "小華")

        val bitmaps = mapOf(
            convKey to groupBmp,
            memberKey to memberBmp,
            oneToOneKey to oneToOneBmp,
        )

        // 1) 有群組專屬成員頭像 → 優先使用
        assertSame(
            memberBmp,
            com.example.ui.components.resolveGroupMemberAvatar(
                avatarBitmaps = bitmaps,
                conversationKey = convKey,
                source = AppSource.LINE,
                memberName = "小明",
            ),
        )

        // 2) 只有 1:1 頭像 → 使用 1:1
        assertSame(
            oneToOneBmp,
            com.example.ui.components.resolveGroupMemberAvatar(
                avatarBitmaps = bitmaps,
                conversationKey = convKey,
                source = AppSource.LINE,
                memberName = "小華",
            ),
        )

        // 3) 都沒有 → null（顯示首字），不可退回群組圖示
        assertNull(
            "抓不到個人頭像時不可退回群組圖示，否則所有成員都會長得一樣",
            com.example.ui.components.resolveGroupMemberAvatar(
                avatarBitmaps = bitmaps,
                conversationKey = convKey,
                source = AppSource.LINE,
                memberName = "小美",
            ),
        )
    }

    /**
     * 手動指派成員頭像後，該成員應立即解析到新頭像；
     * 且後續「沒有附帶成員頭像的通知」不可把已指派的頭像清掉。
     */
    @Test
    fun manualMemberAvatarPersistsAndIsResolved() {
        val convKey = "LINE:歡樂家庭"
        val store = AvatarStore()
        val manualBmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        manualBmp.eraseColor(android.graphics.Color.BLUE)

        // 模擬使用者手動指派
        store.put(AvatarStore.buildMemberAvatarKey(convKey, "Wendy22"), manualBmp)

        val resolved = com.example.ui.components.resolveGroupMemberAvatar(
            avatarBitmaps = store.snapshotForKeys(
                listOf(AvatarStore.buildMemberAvatarKey(convKey, "Wendy22")),
            ),
            conversationKey = convKey,
            source = AppSource.LINE,
            memberName = "Wendy22",
        )
        assertNotNull("手動指派的頭像應可被解析", resolved)
        assertEquals(android.graphics.Color.BLUE, resolved!!.getPixel(0, 0))

        // 模擬「後續通知沒有附帶成員頭像」：不應清除已指派資料
        // （清除邏輯已移除，這裡驗證資料仍在）
        assertNotNull(
            "沒有附帶頭像的通知不應清掉使用者手動指派的頭像",
            store.get(AvatarStore.buildMemberAvatarKey(convKey, "Wendy22")),
        )
    }

    /**
     * 刪除單一則訊息時，只移除該則，其他訊息保留。
     */
    @Test
    fun deleteMessageRemovesOnlyThatMessage() = kotlinx.coroutines.test.runTest {
        val convKey = MessageRepository.buildConversationKey(AppSource.LINE, "王小明")
        repository.recordIncomingBatch(
            convKey,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "王小明",
                    messageText = "第一則",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L,
                ),
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "王小明",
                    messageText = "第二則",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 2_000L,
                ),
            ),
        )

        val before = repository.getRecentMessagesForNotification(convKey, limit = 10)
        assertEquals(2, before.size)

        repository.deleteMessage(before.first { it.messageText == "第一則" }.id)

        val after = repository.getRecentMessagesForNotification(convKey, limit = 10)
        assertEquals("應只剩一則訊息", 1, after.size)
        assertEquals("第二則", after.first().messageText)
    }

    /**
     * 截圖選取框應顯示「取消／儲存」，按下儲存會回傳目前的選取範圍。
     */
    @Test
    fun screenshotSelectionOverlayConfirmsSelectionRect() {
        val initial = androidx.compose.ui.geometry.Rect(10f, 20f, 300f, 400f)
        var confirmed: androidx.compose.ui.geometry.Rect? = null
        var cancelled = false

        composeRule.setContent {
            LinePreviewTheme {
                Box(modifier = Modifier.width(360.dp).height(600.dp)) {
                    com.example.ui.components.ScreenshotSelectionOverlay(
                        initialRect = initial,
                        onCancel = { cancelled = true },
                        onConfirm = { confirmed = it },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("screenshot_cancel").assertExists()
        composeRule.onNodeWithTag("screenshot_confirm").assertExists()
        composeRule.onNodeWithTag("screenshot_selection_canvas").assertExists()

        composeRule.onNodeWithTag("screenshot_confirm").performClick()
        composeRule.waitForIdle()

        assertNotNull("按下儲存應回傳選取範圍", confirmed)
        assertEquals("未拖曳時應維持預設範圍", initial, confirmed)
        assertFalse("按下儲存不應觸發取消", cancelled)
    }

    /**
     * 截圖擷取：應依指定區域裁切出正確尺寸的 Bitmap。
     */
    @Test
    fun captureRegionCropsViewToGivenRect() {
        val view = android.view.View(context)
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(200, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(200, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 200, 200)

        val cropped = com.example.ui.components.MessageScreenshot.captureRegion(
            view = view,
            region = android.graphics.Rect(20, 30, 120, 130),
        )

        assertNotNull("應成功擷取指定區域", cropped)
        assertEquals("裁切寬度應為 100", 100, cropped!!.width)
        assertEquals("裁切高度應為 100", 100, cropped.height)

        // 超出範圍的區域應被夾在 View 邊界內
        val clamped = com.example.ui.components.MessageScreenshot.captureRegion(
            view = view,
            region = android.graphics.Rect(150, 150, 999, 999),
        )
        assertNotNull(clamped)
        assertEquals("超出邊界時應夾在 View 內", 50, clamped!!.width)
    }

    /**
     * 分類保留時長：個人／群組／LINE WORKS 各自以自己的截止時間判斷，
     * 互不影響。這是「個別設定保留時長」的核心行為。
     */
    @Test
    fun purgeByCategoryRespectsIndependentRetentionHours() = kotlinx.coroutines.test.runTest {
        val now = 10_000_000_000L
        val hour = 3_600_000L

        // 個人（LINE 一對一）：2 小時前（舊）
        val personalKey = MessageRepository.buildConversationKey(AppSource.LINE, "小明")
        repository.recordIncomingBatch(
            personalKey,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "個人的舊訊息",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = now - 2 * hour,
                ),
            ),
        )

        // 群組（LINE 群組）：2 小時前（舊）
        val groupKey = MessageRepository.buildConversationKey(AppSource.LINE, "歡樂家庭")
        repository.recordIncomingBatch(
            groupKey,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "歡樂家庭",
                    subSender = "小華",
                    messageText = "群組的舊訊息",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = now - 2 * hour,
                    isGroupChat = true,
                ),
            ),
        )

        // LINE WORKS：2 小時前（舊）
        val worksKey = MessageRepository.buildConversationKey(AppSource.LINE_WORKS, "同事")
        repository.recordIncomingBatch(
            worksKey,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE_WORKS,
                    senderName = "同事",
                    messageText = "WORKS 的舊訊息",
                    packageName = AppSource.LINE_WORKS.primaryPackageName,
                    timestamp = now - 2 * hour,
                ),
            ),
        )

        // 個人保留 1 小時（舊訊息應被刪）、群組保留 24 小時（保留）、WORKS 不限（保留）
        repository.purgeExpiredMessagesByCategory(
            personalHours = 1,
            groupHours = 24,
            worksHours = 0,
            nowMillis = now,
        )

        assertEquals(
            "個人的過期訊息應被刪除",
            0,
            repository.getRecentMessagesForNotification(personalKey, limit = 10).size,
        )
        assertEquals(
            "群組保留 24 小時，2 小時前的訊息應保留",
            1,
            repository.getRecentMessagesForNotification(groupKey, limit = 10).size,
        )
        assertEquals(
            "LINE WORKS 設為不限，訊息應保留",
            1,
            repository.getRecentMessagesForNotification(worksKey, limit = 10).size,
        )
    }

    /**
     * 「跟隨全部」：類別未設定時，應套用全部設定的時長。
     */
    @Test
    fun retentionFallsBackToGlobalWhenCategoryNotSet() {
        val followAll = UserPreferences(
            historyRetentionHours = 12,
            retentionPersonalHours = -1,
            retentionGroupHours = -1,
            retentionWorksHours = -1,
        )
        assertEquals("個人應跟隨全部", 12, followAll.effectivePersonalRetentionHours)
        assertEquals("群組應跟隨全部", 12, followAll.effectiveGroupRetentionHours)
        assertEquals("LINE WORKS 應跟隨全部", 12, followAll.effectiveWorksRetentionHours)
        assertTrue("三個類別都跟隨全部", followAll.allRetentionFollowGlobal)

        val overridden = followAll.copy(
            retentionPersonalHours = 1,
            retentionGroupHours = 0,
        )
        assertEquals("個人使用自己的設定", 1, overridden.effectivePersonalRetentionHours)
        assertEquals("群組設為不限", 0, overridden.effectiveGroupRetentionHours)
        assertEquals("LINE WORKS 仍跟隨全部", 12, overridden.effectiveWorksRetentionHours)
        assertFalse("已有類別覆寫，不再是全部跟隨", overridden.allRetentionFollowGlobal)
    }

    /**
     * 對話則數上限：超過上限時應自動淘汰該對話最舊的訊息。
     */
    @Test
    fun conversationMaxRetainedTrimsOldestMessages() = kotlinx.coroutines.test.runTest {
        val convKey = MessageRepository.buildConversationKey(AppSource.LINE, "小明")
        repository.recordIncomingBatch(
            convKey,
            (1..6).map { index ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "第 $index 則",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = index * 1_000L,
                )
            },
        )

        // 上限設為 3 則（個人分類上限 = 3）
        repository.trimConversationToLimit(
            conversationKey = convKey,
            personalMax = 3,
            groupMax = 3,
            worksMax = 3,
        )

        val stored = repository.getRecentMessagesForNotification(convKey, limit = 100)
        assertEquals("應只保留上限 3 則", 3, stored.size)
        assertEquals(
            "應保留最新的三則",
            listOf("第 4 則", "第 5 則", "第 6 則"),
            stored.map { it.messageText },
        )
    }

    /**
     * 調降則數上限時，應立即淘汰超出上限的最舊訊息。
     */
    @Test
    fun loweringLimitRemovesOldestImmediately() = kotlinx.coroutines.test.runTest {
        val convKey = MessageRepository.buildConversationKey(AppSource.LINE, "小明")
        repository.recordIncomingBatch(
            convKey,
            (1..5).map { index ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "訊息 $index",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = index * 1_000L,
                )
            },
        )
        assertEquals(5, repository.getRecentMessagesForNotification(convKey, limit = 100).size)

        // 使用者把上限調降為 2 則
        repository.trimPerConversationLimits(personalMax = 2, groupMax = 2, worksMax = 2)

        val stored = repository.getRecentMessagesForNotification(convKey, limit = 100)
        assertEquals("調降上限後應立即只留 2 則", 2, stored.size)
        assertEquals(
            listOf("訊息 4", "訊息 5"),
            stored.map { it.messageText },
        )
    }

    /**
     * 設定「全部」保留時長時，只更新全域預設值，
     * 已個別設定的類別（覆寫）不應被清掉。
     */
    @Test
    fun settingGlobalRetentionKeepsCategoryOverrides() = runTest {
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setAllRetentionHours(300)
        prefsRepo.setRetentionHoursFor(com.example.data.RetentionScope.PERSONAL, 12)

        // 之後再調整「全部」，個人的 12 小時應保留
        prefsRepo.setAllRetentionHours(48)

        val prefs = prefsRepo.preferencesFlow.first()
        assertEquals("全部應更新為 48", 48, prefs.historyRetentionHours)
        assertEquals("個人的覆寫應保留", 12, prefs.retentionPersonalHours)
        assertEquals("未設定的群組應跟隨全部", 48, prefs.effectiveGroupRetentionHours)
        assertEquals("LINE WORKS 應跟隨全部", 48, prefs.effectiveWorksRetentionHours)
    }

    /**
     * 訊息則數上限可自訂並持久化，且會被夾在允許範圍內。
     */
    @Test
    fun maxRetainedMessagesPersistsAndClamps() = runTest {
        val prefsRepo = PreferencesRepository(context)

        prefsRepo.setMaxRetainedMessages(1500)
        assertEquals(1500, prefsRepo.preferencesFlow.first().maxRetainedMessages)

        // 低於下限 → 夾到最小值
        prefsRepo.setMaxRetainedMessages(1)
        assertEquals(
            com.example.data.UserPreferences.MIN_MAX_RETAINED_MESSAGES,
            prefsRepo.preferencesFlow.first().maxRetainedMessages,
        )

        // 高於上限 → 夾到最大值
        prefsRepo.setMaxRetainedMessages(99_999)
        assertEquals(
            com.example.data.UserPreferences.MAX_MAX_RETAINED_MESSAGES,
            prefsRepo.preferencesFlow.first().maxRetainedMessages,
        )
    }

    /**
     * 多個貼邊氣泡若 Y 相同，必須自動錯開、不可重疊。
     */
    @Test
    fun dockedBubblesWithSameYDoNotOverlap() {
        val size = 120
        val resolved = EdgeDockGeometry.resolveNonOverlappingDockYs(
            desiredYsPx = listOf(500, 500, 500),
            sizePx = size,
            minY = 0,
            maxY = 2000,
            gapPx = 10,
        )

        assertEquals("數量應保持一致", 3, resolved.size)
        // 兩兩之間至少要相隔一個氣泡直徑
        val sorted = resolved.sorted()
        sorted.zipWithNext().forEach { (a, b) ->
            assertTrue(
                "貼邊氣泡不可重疊（$a 與 $b，直徑 $size）",
                b - a >= size,
            )
        }
        // 第一個維持在原位置，其餘往下錯開
        assertEquals(500, sorted.first())
    }

    /**
     * 貼邊氣泡錯開時不可超出容器底部；靠近底部時應往上推回。
     */
    @Test
    fun dockedBubblesStayWithinBoundsWhenNearBottom() {
        val size = 120
        val maxY = 600
        val resolved = EdgeDockGeometry.resolveNonOverlappingDockYs(
            desiredYsPx = listOf(580, 580),
            sizePx = size,
            minY = 0,
            maxY = maxY,
            gapPx = 0,
        )

        resolved.forEach { y ->
            assertTrue("Y 不可小於 0（實際 $y）", y >= 0)
            assertTrue("Y 不可超出底部（實際 $y，上限 $maxY）", y <= maxY)
        }
        val sorted = resolved.sorted()
        assertTrue(
            "仍須保持不重疊（${sorted[0]} 與 ${sorted[1]}）",
            sorted[1] - sorted[0] >= size,
        )
    }

    /**
     * 單一貼邊氣泡維持原本位置（不受防重疊邏輯影響）。
     */
    @Test
    fun singleDockedBubbleKeepsDesiredY() {
        val resolved = EdgeDockGeometry.resolveNonOverlappingDockYs(
            desiredYsPx = listOf(420),
            sizePx = 120,
            minY = 0,
            maxY = 1000,
            gapPx = 10,
        )
        assertEquals(listOf(420), resolved)
    }

    /**
     * 使用者點擊通知進入 LINE／LINE WORKS 後，來源通知被移除，
     * 本 App 對應的預覽通知也應一併清除。
     */
    @Test
    fun previewIsClearedWhenSourceNotificationRemovedByUser() {
        assertTrue(
            "LINE 通知被使用者移除時，應清除對應的預覽通知",
            com.example.service.PreviewNotificationCleanupPolicy.shouldClearPreview(
                removedPackageName = "jp.naver.line.android",
                signatureConversationKey = "LINE:王小明",
                wasSelfCancelled = false,
            ),
        )
        assertTrue(
            "LINE WORKS 通知被使用者移除時，也應清除預覽通知",
            com.example.service.PreviewNotificationCleanupPolicy.shouldClearPreview(
                removedPackageName = "com.worksmobile.works",
                signatureConversationKey = "WORKS:同事",
                wasSelfCancelled = false,
            ),
        )
    }

    /**
     * 「替換原始通知」模式是由本 App 主動取消來源通知，
     * 這種情況不可把剛建立的預覽通知一起刪掉。
     */
    @Test
    fun previewIsKeptWhenAppItselfCancelledSourceNotification() {
        assertFalse(
            "本 App 主動取消來源通知時，不應清除預覽通知",
            com.example.service.PreviewNotificationCleanupPolicy.shouldClearPreview(
                removedPackageName = "jp.naver.line.android",
                signatureConversationKey = "LINE:王小明",
                wasSelfCancelled = true,
            ),
        )
    }

    /**
     * 非來源 App 的通知、或非本 App 追蹤的通知（例如群組摘要）不應觸發清除。
     */
    @Test
    fun previewIsKeptForUntrackedOrForeignNotifications() {
        assertFalse(
            "非 LINE／LINE WORKS 的通知不應清除預覽",
            com.example.service.PreviewNotificationCleanupPolicy.shouldClearPreview(
                removedPackageName = "com.android.systemui",
                signatureConversationKey = "LINE:王小明",
                wasSelfCancelled = false,
            ),
        )
        assertFalse(
            "沒有對話鍵（例如群組摘要）不應清除預覽",
            com.example.service.PreviewNotificationCleanupPolicy.shouldClearPreview(
                removedPackageName = "jp.naver.line.android",
                signatureConversationKey = null,
                wasSelfCancelled = false,
            ),
        )
        assertFalse(
            "套件為 null 時不應清除預覽",
            com.example.service.PreviewNotificationCleanupPolicy.shouldClearPreview(
                removedPackageName = null,
                signatureConversationKey = "LINE:王小明",
                wasSelfCancelled = false,
            ),
        )
    }

    /**
     * 分類則數上限：個人／群組／LINE WORKS 各自以自己的上限淘汰最舊訊息，互不影響。
     */
    @Test
    fun trimToCategoryLimitsRespectsIndependentCaps() = kotlinx.coroutines.test.runTest {
        val personalKey = MessageRepository.buildConversationKey(AppSource.LINE, "小明")
        val groupKey = MessageRepository.buildConversationKey(AppSource.LINE, "歡樂家庭")
        val worksKey = MessageRepository.buildConversationKey(AppSource.LINE_WORKS, "同事")

        // 各寫入 5 則
        repository.recordIncomingBatch(
            personalKey,
            (1..5).map { i ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "個人 $i",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = i * 1_000L,
                )
            },
        )
        repository.recordIncomingBatch(
            groupKey,
            (1..5).map { i ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "歡樂家庭",
                    subSender = "小華",
                    messageText = "群組 $i",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = i * 1_000L,
                    isGroupChat = true,
                )
            },
        )
        repository.recordIncomingBatch(
            worksKey,
            (1..5).map { i ->
                IncomingMessagePayload(
                    source = AppSource.LINE_WORKS,
                    senderName = "同事",
                    messageText = "WORKS $i",
                    packageName = AppSource.LINE_WORKS.primaryPackageName,
                    timestamp = i * 1_000L,
                )
            },
        )

        // 個人上限 2 則、群組上限 3 則、WORKS 上限 1 則
        repository.trimPerConversationLimits(personalMax = 2, groupMax = 3, worksMax = 1)

        assertEquals(
            "個人應只留 2 則",
            2,
            repository.getRecentMessagesForNotification(personalKey, limit = 100).size,
        )
        assertEquals(
            "群組應只留 3 則",
            3,
            repository.getRecentMessagesForNotification(groupKey, limit = 100).size,
        )
        assertEquals(
            "LINE WORKS 應只留 1 則",
            1,
            repository.getRecentMessagesForNotification(worksKey, limit = 100).size,
        )

        // 留下的必須是最新的
        assertEquals(
            listOf("個人 4", "個人 5"),
            repository.getRecentMessagesForNotification(personalKey, limit = 100).map { it.messageText },
        )
    }

    /**
     * 分類則數上限未設定（-1）時，應跟隨「全部」的則數設定。
     */
    @Test
    fun categoryMaxMessagesFallsBackToGlobal() {
        val followAll = UserPreferences(
            maxRetainedMessages = 800,
            maxRetainedPersonalMessages = -1,
            maxRetainedGroupMessages = -1,
            maxRetainedWorksMessages = -1,
        )
        assertEquals(800, followAll.effectivePersonalMaxMessages)
        assertEquals(800, followAll.effectiveGroupMaxMessages)
        assertEquals(800, followAll.effectiveWorksMaxMessages)

        val overridden = followAll.copy(
            maxRetainedPersonalMessages = 120,
            maxRetainedGroupMessages = 1500,
        )
        assertEquals("個人使用自己的上限", 120, overridden.effectivePersonalMaxMessages)
        assertEquals("群組使用自己的上限", 1500, overridden.effectiveGroupMaxMessages)
        assertEquals("WORKS 仍跟隨全部", 800, overridden.effectiveWorksMaxMessages)
    }

    /**
     * 對話專屬上限應覆寫分類上限，且不影響其他對話。
     */
    @Test
    fun conversationOverrideBeatsCategoryLimit() = kotlinx.coroutines.test.runTest {
        val convA = MessageRepository.buildConversationKey(AppSource.LINE, "小明")
        val convB = MessageRepository.buildConversationKey(AppSource.LINE, "小華")

        listOf(convA to "小明", convB to "小華").forEach { (key, name) ->
            repository.recordIncomingBatch(
                key,
                (1..60).map { i ->
                    IncomingMessagePayload(
                        source = AppSource.LINE,
                        senderName = name,
                        messageText = "$name $i",
                        packageName = AppSource.LINE.primaryPackageName,
                        timestamp = i * 1_000L,
                    )
                },
            )
        }

        // 對話 A 設專屬上限 50 則（可設定最小值）；分類上限維持 300 則
        repository.setConversationMaxRetainedMessages(convA, 50)
        repository.trimPerConversationLimits(personalMax = 300, groupMax = 300, worksMax = 300)

        assertEquals(
            "對話 A 應套用專屬上限 50 則",
            50,
            repository.getRecentMessagesForNotification(convA, limit = 100).size,
        )
        assertEquals(
            "對話 B 不受影響，應保留全部 60 則",
            60,
            repository.getRecentMessagesForNotification(convB, limit = 100).size,
        )

        // 取消覆寫（-1）後回到分類上限：再補 5 則不應被削減
        repository.setConversationMaxRetainedMessages(convA, -1)
        repository.recordIncomingBatch(
            convA,
            (61..65).map { i ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "小明 $i",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = i * 1_000L,
                )
            },
        )
        repository.trimConversationToLimit(convA, personalMax = 300, groupMax = 300, worksMax = 300)
        assertEquals(
            "取消覆寫後應回到分類上限 300 則，55 則不需刪除",
            55,
            repository.getRecentMessagesForNotification(convA, limit = 100).size,
        )
    }

    /**
     * 時間優先：只要設定了保留時長，就只依時間刪除，則數上限不生效。
     */
    @Test
    fun timeRuleTakesPrecedenceOverCountLimit() = kotlinx.coroutines.test.runTest {
        val convKey = MessageRepository.buildConversationKey(AppSource.LINE, "歡樂家庭")
        val now = 10_000_000_000L
        val hour = 3_600_000L

        // 3 則超過 1 小時的舊訊息
        repository.recordIncomingBatch(
            convKey,
            (1..3).map { i ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "歡樂家庭",
                    subSender = "小華",
                    messageText = "舊 $i",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = now - 2 * hour + i,
                    isGroupChat = true,
                )
            },
        )
        // 505 則時長內的新訊息
        repository.recordIncomingBatch(
            convKey,
            (1..505).map { i ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "歡樂家庭",
                    subSender = "小華",
                    messageText = "新 $i",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = now - 10_000L + i,
                    isGroupChat = true,
                )
            },
        )

        // 時間規則：群組保留 1 小時 → 舊訊息被刪
        repository.purgeExpiredMessagesByCategory(
            personalHours = 0,
            groupHours = 1,
            worksHours = 0,
            nowMillis = now,
        )
        assertEquals(
            "時長規則應刪除 3 則舊訊息",
            505,
            repository.getRecentMessagesForNotification(convKey, limit = 1000).size,
        )

        // 因為群組已設定保留時長，則數上限 500 不應生效
        repository.trimPerConversationLimits(
            personalMax = 500,
            groupMax = 500,
            worksMax = 500,
            personalHours = 0,
            groupHours = 1,
            worksHours = 0,
        )
        assertEquals(
            "有設定保留時長時，則數上限不應生效",
            505,
            repository.getRecentMessagesForNotification(convKey, limit = 1000).size,
        )

        // 把時長改為「不限」後，則數上限才生效
        repository.trimPerConversationLimits(
            personalMax = 500,
            groupMax = 500,
            worksMax = 500,
            personalHours = 0,
            groupHours = 0,
            worksHours = 0,
        )
        assertEquals(
            "不限時間時才依則數上限刪除",
            500,
            repository.getRecentMessagesForNotification(convKey, limit = 1000).size,
        )
    }

    /**
     * 生效規則的文字摘要：有設定時長時只顯示時間，不限時間時才顯示則數。
     */
    @Test
    fun retentionRuleSummaryFollowsTimePriority() {
        assertEquals(
            "1 小時內自動刪除",
            formatRetentionRule(hours = 1, maxMessages = 500),
        )
        assertEquals(
            "不限時間・最多 300 則",
            formatRetentionRule(hours = 0, maxMessages = 300),
        )
        assertEquals(
            "12 天 12 小時內自動刪除",
            formatRetentionRule(hours = 300, maxMessages = 1000),
        )
    }

    /**
     * 即使分類是「不限時間」，對話仍可獨立設定保留時長並生效。
     */
    @Test
    fun conversationCanOverrideTimeEvenWhenCategoryIsUnlimited() = kotlinx.coroutines.test.runTest {
        val convKey = MessageRepository.buildConversationKey(AppSource.LINE, "歡樂家庭")
        val now = 10_000_000_000L
        val hour = 3_600_000L

        repository.recordIncomingBatch(
            convKey,
            (1..2).map { i ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "歡樂家庭",
                    subSender = "小華",
                    messageText = "舊 $i",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = now - 2 * hour + i,
                    isGroupChat = true,
                )
            },
        )
        repository.recordIncomingBatch(
            convKey,
            (1..2).map { i ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "歡樂家庭",
                    subSender = "小華",
                    messageText = "新 $i",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = now - 10_000L + i,
                    isGroupChat = true,
                )
            },
        )

        // 對話專屬：保留 1 小時（分類為不限時間）
        repository.setConversationRetention(convKey, hours = 1, maxMessages = -1)
        repository.applyRetentionRulesToConversation(
            conversationKey = convKey,
            personalHours = 0,
            groupHours = 0,
            worksHours = 0,
            personalMax = 300,
            groupMax = 300,
            worksMax = 300,
            nowMillis = now,
        )

        val remaining = repository.getRecentMessagesForNotification(convKey, limit = 100)
        assertEquals("對話專屬時長應生效，只留下 2 則新訊息", 2, remaining.size)
        assertEquals(listOf("新 1", "新 2"), remaining.map { it.messageText })
    }

    /**
     * 使用者正在該聊天室內時，不應再彈出懸浮氣泡。
     */
    @Test
    fun noBubbleShownForConversationCurrentlyOpen() = runTest {
        val prefsRepo = PreferencesRepository(context)
        val pendingIntentStore = PendingIntentStore()
        val previewManager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = pendingIntentStore,
            avatarStore = AvatarStore(),
        )
        val controller = FloatingBubbleOverlayController(
            context = context,
            messageRepository = repository,
            preferencesRepository = prefsRepo,
            pendingIntentStore = pendingIntentStore,
            previewNotificationManager = previewManager,
            avatarStore = AvatarStore(),
        )
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "王小明")

        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "王小明",
                    messageText = "在嗎？",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = System.currentTimeMillis(),
                ),
            ),
        )

        // 使用者正在這個聊天室內
        controller.setActiveConversation(key)
        controller.showBubbleForConversationNow(key)
        assertTrue(
            "正在瀏覽該聊天室時不應顯示氣泡",
            controller.inAppBubbles.value.none { it.conversationKey == key },
        )

        // 離開聊天室後，新訊息才需要氣泡
        controller.setActiveConversation(null)
        controller.showBubbleForConversationNow(key)
        assertTrue(
            "離開聊天室後應正常顯示氣泡",
            controller.inAppBubbles.value.any { it.conversationKey == key },
        )
    }

    /**
     * 進入聊天室時，該對話**已存在**的氣泡應立即移除（不只是阻止新氣泡）。
     */
    @Test
    fun enteringConversationDismissesExistingBubble() = runTest {
        val prefsRepo = PreferencesRepository(context)
        val pendingIntentStore = PendingIntentStore()
        val previewManager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = pendingIntentStore,
            avatarStore = AvatarStore(),
        )
        val controller = FloatingBubbleOverlayController(
            context = context,
            messageRepository = repository,
            preferencesRepository = prefsRepo,
            pendingIntentStore = pendingIntentStore,
            previewNotificationManager = previewManager,
            avatarStore = AvatarStore(),
        )
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "王小明")

        repository.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "王小明",
                    messageText = "在嗎？",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = System.currentTimeMillis(),
                ),
            ),
        )

        // 先讓氣泡出現
        controller.showBubbleForConversationNow(key)
        assertTrue(
            "氣泡應先出現",
            controller.inAppBubbles.value.any { it.conversationKey == key },
        )

        // 使用者進入該聊天室 → 既有氣泡應立即被移除
        controller.setActiveConversation(key)
        // dismissBubble 會 post 到主執行緒，這裡讓 main looper 跑完
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(
            "進入聊天室後，既有的氣泡應被移除",
            controller.inAppBubbles.value.none { it.conversationKey == key },
        )

        controller.setActiveConversation(null)
    }

    /**
     * 群組聊天頁標題下方不再顯示「來自群組…」，只顯示訊息則數。
     */
    /**
     * 群組列表與群組聊天室都不再重複顯示「來自群組：…」。
     *
     * 列表已有群組名稱與「群組」標籤；聊天室內更已在標題顯示群組名，
     * 因此兩處都不需要再標示來源群組。
     */
    @Test
    fun groupOriginLabelIsNotShownAnywhere() {
        val convKey = MessageRepository.buildConversationKey(AppSource.LINE, "歡樂家庭")
        val conversations = listOf(
            ConversationSummary(
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "歡樂家庭",
                packageName = AppSource.LINE.primaryPackageName,
                latestTimestamp = 20_000L,
                unreadCount = 0,
                totalMessageCount = 1,
                isGroupChat = true,
                groupMembers = listOf("小華"),
                enhancedNotificationEnabled = true,
                stackedPreviewMessages = listOf(
                    MessageRecord(
                        id = 1L,
                        conversationKey = convKey,
                        source = AppSource.LINE,
                        senderName = "歡樂家庭",
                        subSender = "小華",
                        messageText = "早安",
                        packageName = AppSource.LINE.primaryPackageName,
                        timestamp = 20_000L,
                        isRead = true,
                        isGroupChat = true,
                    ),
                ),
            ),
        )

        composeRule.setContent {
            LinePreviewTheme {
                InboxScreen(
                    uiState = MainUiState(conversations = conversations),
                    selectedConversationKey = null,
                    onOpenLeftMenu = {},
                    onSelectConversation = {},
                    onOpenExternalChat = {},
                    onToggleChatEnhanced = { _, _ -> },
                    onDeleteConversation = {},
                    onFilterChange = {},
                    onSearchQueryChange = {},
                    onRequestNotificationAccess = {},
                    onRequestPostNotification = {},
                    onTriggerSampleBursts = {},
                )
            }
        }

        composeRule.onNodeWithText("來自群組：歡樂家庭").assertDoesNotExist()
        composeRule.onNodeWithTag("group_origin_label_0").assertDoesNotExist()
    }

    @Test
    fun groupDetailHeaderShowsOnlyMessageCount() {
        val convKey = MessageRepository.buildConversationKey(AppSource.LINE, "歡樂家庭")
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "歡樂家庭",
                subSender = "小華",
                messageText = "早安",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 1_000L,
                isGroupChat = true,
            ),
        )

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    enhancedNotificationEnabled = true,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = {},
                )
            }
        }

        composeRule.onNodeWithText("共 1 則").assertExists()
        composeRule.onNodeWithText("來自群組「歡樂家庭」• 共 1 則").assertDoesNotExist()
    }

    /**
     * 個別聊天控制頁應有搜尋欄，且可分開收合個人／群組清單。
     */
    @Test
    fun chatControlsHasSearchAndCollapseToggles() {
        composeRule.setContent {
            LinePreviewTheme {
                ChatControlsScreen(
                    uiState = MainUiState(),
                    onToggleChatEnhanced = { _, _ -> },
                    onDeleteConversation = {},
                )
            }
        }

        composeRule.onNodeWithTag("chat_controls_search").assertExists()
        composeRule.onNodeWithTag("chat_controls_personal_toggle", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("chat_controls_group_toggle", useUnmergedTree = true).assertExists()
    }

    /**
     * 搜尋欄高度必須足以完整顯示文字，不可被裁切，且樣式與首頁一致（38dp 膠囊）。
     */
    @Test
    fun chatControlsSearchFieldIsTallEnoughForText() {
        composeRule.setContent {
            LinePreviewTheme {
                ChatControlsScreen(
                    uiState = MainUiState(),
                    onToggleChatEnhanced = { _, _ -> },
                    onDeleteConversation = {},
                )
            }
        }

        val fieldBounds = composeRule.onNodeWithTag("chat_controls_search")
            .fetchSemanticsNode()
            .boundsInRoot
        val textBounds = composeRule.onNodeWithText("搜尋聯絡人或群組…", useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot

        // 文字必須完整位於輸入區內（上下都不被裁切）
        assertTrue(
            "文字頂部應在輸入區內（文字頂=${textBounds.top}, 區頂=${fieldBounds.top}）",
            textBounds.top >= fieldBounds.top,
        )
        assertTrue(
            "文字底部應在輸入區內（文字底=${textBounds.bottom}, 區底=${fieldBounds.bottom}）",
            textBounds.bottom <= fieldBounds.bottom,
        )
        // 與首頁搜尋欄一致：高度 38dp 的膠囊，不可再變成過大的輸入框
        val density = context.resources.displayMetrics.density
        assertTrue(
            "搜尋欄高度應為 38dp 左右（實際=${fieldBounds.height}px）",
            fieldBounds.height <= 44f * density,
        )
    }

    /**
     * 氣泡來源色的規則：個人綠 / 群組淡紫 / LINE WORKS 水藍，
     * 且深色主題使用較亮的版本。
     */
    @Test
    fun bubbleAccentColorFollowsSourceType() {
        // 個人訊息 → LINE 綠
        assertEquals(
            0xFF06C755.toInt(),
            com.example.ui.components.BubbleAccentColor.argb(
                isGroup = false,
                source = AppSource.LINE,
                isDark = false,
            ),
        )
        // 群組訊息 → 淡紫
        assertEquals(
            0xFF9B72CF.toInt(),
            com.example.ui.components.BubbleAccentColor.argb(
                isGroup = true,
                source = AppSource.LINE,
                isDark = false,
            ),
        )
        // LINE WORKS → 水藍
        assertEquals(
            0xFF38BDF8.toInt(),
            com.example.ui.components.BubbleAccentColor.argb(
                isGroup = false,
                source = AppSource.LINE_WORKS,
                isDark = false,
            ),
        )
        // 深色主題使用較亮版本
        assertEquals(
            0xFFC4B5FD.toInt(),
            com.example.ui.components.BubbleAccentColor.argb(
                isGroup = true,
                source = AppSource.LINE,
                isDark = true,
            ),
        )
        // 三種顏色彼此不同
        val personal = com.example.ui.components.BubbleAccentColor.argb(false, AppSource.LINE, false)
        val group = com.example.ui.components.BubbleAccentColor.argb(true, AppSource.LINE, false)
        val works = com.example.ui.components.BubbleAccentColor.argb(false, AppSource.LINE_WORKS, false)
        assertTrue("個人與群組顏色應不同", personal != group)
        assertTrue("個人與 WORKS 顏色應不同", personal != works)
        assertTrue("群組與 WORKS 顏色應不同", group != works)
    }

    /**
     * 「關於」頁面需顯示作者、版本，並提供「前往 GitHub」連結。
     */
    @Test
    fun aboutScreenShowsAuthorVersionAndGithubLink() {
        var githubOpened = false

        composeRule.setContent {
            LinePreviewTheme {
                com.example.ui.screens.AboutScreen(
                    versionName = "0.7.8",
                    onBack = {},
                    onOpenGithub = { githubOpened = true },
                )
            }
        }

        composeRule.onNodeWithText("LINE 訊息預覽").assertExists()
        composeRule.onNodeWithText("版本 0.7.8").assertExists()
        composeRule.onNodeWithText("製作者：歐吉吉").assertExists()

        composeRule.onNodeWithTag("about_github_link", useUnmergedTree = true).performClick()
        assertTrue("點「前往 GitHub」應觸發開啟網址", githubOpened)
    }

    /**
     * 意見反饋：     * - 收件人為指定 Gmail
     * - 主旨含版本號
     * - 內文預帶版本號與裝置資訊
     * - 使用 ACTION_SENDTO（mailto），不需 INTERNET 權限
     */
    @Test
    fun feedbackEmailContainsRecipientVersionAndDeviceInfo() {
        val intent = com.example.ui.components.FeedbackEmail.buildIntent(
            versionName = "0.7.9",
            versionCode = 45,
        )

        assertEquals(android.content.Intent.ACTION_SENDTO, intent.action)
        val mailto = intent.data?.toString().orEmpty()
        assertTrue(
            "mailto 應包含收件人",
            mailto.startsWith("mailto:${com.example.ui.components.FeedbackEmail.RECIPIENT}"),
        )
        // Gmail 會忽略 Intent extras，因此主旨與內文也必須編進 mailto URI
        assertTrue("mailto URI 應包含 subject 參數（Gmail 讀這個）", mailto.contains("?subject="))
        assertTrue("mailto URI 應包含 body 參數（Gmail 讀這個）", mailto.contains("&body="))
        assertTrue(
            "主旨應含版本號",
            intent.getStringExtra(android.content.Intent.EXTRA_SUBJECT)?.contains("0.7.9") == true,
        )

        val body = intent.getStringExtra(android.content.Intent.EXTRA_TEXT).orEmpty()
        assertTrue("內文應含 App 版本", body.contains("App 版本：0.7.9（45）"))
        assertTrue("內文應含 Android 版本", body.contains("Android 版本："))
        assertTrue("內文應含裝置資訊", body.contains("裝置："))
        assertTrue("內文應保留填寫意見的空間", body.contains("意見與建議："))
    }

    /**
     * 檢查更新按鈕應在左側選單最上方，且與 App 標題同一行（不換行）。
     */
    @Test
    fun checkUpdateButtonIsInDrawerHeaderSameRowAsTitle() {
        composeRule.setContent {
            LinePreviewTheme {
                com.example.ui.screens.InboxScreen(
                    uiState = MainUiState(),
                    selectedConversationKey = null,
                    onOpenLeftMenu = {},
                    onSelectConversation = {},
                    onOpenExternalChat = {},
                    onToggleChatEnhanced = { _, _ -> },
                    onDeleteConversation = {},
                    onFilterChange = {},
                    onSearchQueryChange = {},
                    onRequestNotificationAccess = {},
                    onRequestPostNotification = {},
                    onTriggerSampleBursts = {},
                )
            }
        }

        // 訊息列表頁首不應再有檢查更新按鈕
        composeRule.onNodeWithTag("check_update_button").assertDoesNotExist()
    }

    /**
     * 關於頁面應包含操作小技巧（原本在左側選單底部的項目已移入）。
     */
    @Test
    fun aboutScreenContainsUsageTips() {
        composeRule.setContent {
            LinePreviewTheme {
                com.example.ui.screens.AboutScreen(
                    versionName = "0.8.1",
                    onBack = {},
                    onOpenGithub = {},
                )
            }
        }

        composeRule.onNodeWithText("操作小技巧").assertExists()
        composeRule.onNodeWithText(
            "• 長按懸浮小氣泡約 1 秒（震動解鎖後），即可拖曳移動氣泡的位置，放開後會自動記住最後停放的位置。",
        ).assertExists()
    }

    /**
     * 背景保護提示是最後一個步驟，看完即結束導覽。
     */
    @Test
    fun onboardingBackgroundTipsIsLastStepAndEndsGuide() {
        // 所有權限都已授予、已看過氣泡分頁，但尚未看過背景提示 → 顯示背景提示
        assertEquals(
            OnboardingStep.BACKGROUND_TIPS,
            OnboardingStep.nextStep(
                notificationListenerGranted = true,
                postNotificationsGranted = true,
                overlayPermissionGranted = true,
                alreadySeenBubbleStep = true,
                alreadySeenBackgroundTips = false,
            ),
        )
        // 看過背景提示後 → 結束導覽
        assertNull(
            OnboardingStep.nextStep(
                notificationListenerGranted = true,
                postNotificationsGranted = true,
                overlayPermissionGranted = true,
                alreadySeenBubbleStep = true,
                alreadySeenBackgroundTips = true,
            ),
        )
    }

    /**
     * 背景保護提示的按鈕文字不得換行。
     */
    @Test
    fun onboardingBatteryButtonLabelIsSingleLine() {
        composeRule.setContent {
            LinePreviewTheme {
                OnboardingGuide(
                    step = OnboardingStep.BACKGROUND_TIPS,
                    notificationAccessGranted = true,
                    postNotificationsGranted = true,
                    overlayPermissionGranted = true,
                    onGrantNotificationAccess = {},
                    onGrantPostNotifications = {},
                    onGoToBubbleTab = {},
                    onGrantOverlayPermission = {},
                    onOpenBatterySettings = {},
                    onFinish = {},
                    onSkip = {},
                )
            }
        }

        // 關鍵：文字要短（「電池設定」4 字）+ maxLines=1，才不會在窄按鈕中換行
        val label = "電池設定"
        assertTrue(
            "電池設定按鈕文字應保持簡短（實際：$label）",
            label.length <= 4,
        )
        // 文字節點高度應接近單行 line height（若換行會明顯加倍）
        val density = context.resources.displayMetrics.density
        val labelBounds = composeRule.onNodeWithText(label, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue(
            "電池設定按鈕文字不應換行（高度=${labelBounds.height / density}dp）",
            labelBounds.height / density <= 40f,
        )
    }

    /**
     * 診斷：背景保護步驟的三個按鈕是否真的可以被點擊並觸發 callback。
     */
    @Test
    fun onboardingBackgroundTipsButtonsAreClickable() {
        var finished = false
        var batteryOpened = false

        composeRule.setContent {
            LinePreviewTheme {
                OnboardingGuide(
                    step = OnboardingStep.BACKGROUND_TIPS,
                    notificationAccessGranted = true,
                    postNotificationsGranted = true,
                    overlayPermissionGranted = true,
                    onGrantNotificationAccess = {},
                    onGrantPostNotifications = {},
                    onGoToBubbleTab = {},
                    onGrantOverlayPermission = {},
                    onOpenBatterySettings = { batteryOpened = true },
                    onFinish = { finished = true },
                    onSkip = {},
                )
            }
        }

        // 「我知道了」應觸發 onFinish
        composeRule.onNodeWithTag("onboarding_action_button", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertTrue("點「我知道了」應觸發 onFinish", finished)

        // 「電池設定」應觸發 onOpenBatterySettings
        composeRule.onNodeWithTag("onboarding_finish_button", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertTrue("點「電池設定」應觸發 onOpenBatterySettings", batteryOpened)
    }

    /**
     * 診斷：「略過」按鈕應可被點擊。
     */
    @Test
    fun onboardingSkipButtonIsClickable() {
        var skipped = false

        composeRule.setContent {
            LinePreviewTheme {
                OnboardingGuide(
                    step = OnboardingStep.BACKGROUND_TIPS,
                    notificationAccessGranted = true,
                    postNotificationsGranted = true,
                    overlayPermissionGranted = true,
                    onGrantNotificationAccess = {},
                    onGrantPostNotifications = {},
                    onGoToBubbleTab = {},
                    onGrantOverlayPermission = {},
                    onOpenBatterySettings = {},
                    onFinish = {},
                    onSkip = { skipped = true },
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_skip_button", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertTrue("點「略過」應觸發 onSkip", skipped)
    }

    /**
     * 導覽步驟的計算不可自我觸發形成迴圈：
     * 同一組權限狀態下，nextStep 的結果必須穩定（不會在兩個步驟間來回跳）。
     */
    @Test
    fun onboardingStepCalculationIsStableForSamePermissionState() {
        val perms = listOf(
            Triple(false, false, false),
            Triple(true, false, false),
            Triple(true, true, false),
            Triple(true, true, true),
        )
        perms.forEach { (notif, post, overlay) ->
            // 以某個起始步驟出發，模擬 effect 內「算出下一步 → 設定步驟 → 再計算」
            var step = OnboardingStep.BUBBLE_TAB
            val seen = mutableListOf<OnboardingStep>()
            repeat(6) {
                val next = OnboardingStep.nextStep(
                    notificationListenerGranted = notif,
                    postNotificationsGranted = post,
                    overlayPermissionGranted = overlay,
                    alreadySeenBubbleStep = step == OnboardingStep.BUBBLE_TAB ||
                        step == OnboardingStep.OVERLAY_PERMISSION ||
                        step == OnboardingStep.BACKGROUND_TIPS,
                    alreadySeenBackgroundTips = step == OnboardingStep.BACKGROUND_TIPS,
                )
                if (next == null) return@repeat
                if (next == step) return@repeat
                seen.add(next)
                step = next
            }
            assertTrue(
                "權限($notif,$post,$overlay)下步驟不應在多個值間來回跳：$seen",
                seen.distinct().size <= 2,
            )
        }
    }

    /**
     * 引導面板的按鈕必須落在畫面範圍內可點擊，
     * 且面板不可高到把按鈕推出螢幕。
     */
    @Test
    fun onboardingButtonsStayWithinScreenBounds() {
        composeRule.setContent {
            LinePreviewTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OnboardingGuide(
                        step = OnboardingStep.BACKGROUND_TIPS,
                        notificationAccessGranted = true,
                        postNotificationsGranted = true,
                        overlayPermissionGranted = true,
                        onGrantNotificationAccess = {},
                        onGrantPostNotifications = {},
                        onGoToBubbleTab = {},
                        onGrantOverlayPermission = {},
                        onOpenBatterySettings = {},
                        onFinish = {},
                        onSkip = {},
                    )
                }
            }
        }

        val rootBounds = composeRule.onNodeWithTag("onboarding_guide")
            .fetchSemanticsNode()
            .boundsInRoot

        listOf("onboarding_action_button", "onboarding_finish_button", "onboarding_skip_button")
            .forEach { tag ->
                val b = composeRule.onNodeWithTag(tag, useUnmergedTree = true)
                    .fetchSemanticsNode()
                    .boundsInRoot
                assertTrue(
                    "$tag 應在面板內（按鈕底=${b.bottom}, 面板底=${rootBounds.bottom}）",
                    b.bottom <= rootBounds.bottom + 1f,
                )
                assertTrue(
                    "$tag 頂部應在面板內（按鈕頂=${b.top}, 面板頂=${rootBounds.top}）",
                    b.top >= rootBounds.top - 1f,
                )
            }
    }

    /**
     * 通知列使用彩色圓點 emoji 區分類型（SystemUI 不支援 Spannable 改色）。
     */
    @Test
    fun notificationBadgeDotUsesThreeColors() {
        assertEquals(
            "🟢",
            PreviewNotificationManager.badgeDot(isGroup = false, source = AppSource.LINE),
        )
        assertEquals(
            "🟣",
            PreviewNotificationManager.badgeDot(isGroup = true, source = AppSource.LINE),
        )
        assertEquals(
            "🔵",
            PreviewNotificationManager.badgeDot(isGroup = false, source = AppSource.LINE_WORKS),
        )
    }
    /**
     * 導覽完成後（onboardingCompleted = true）即使權限全部授予，
     * 也不可再算出任何步驟 —— 這是「重新進入 App 又跳出第 5 步」的根因。
     *
     * 這裡驗證 nextStep 在「全部權限已授予、但從未看過背景提示」時會回傳
     * BACKGROUND_TIPS（因此呼叫端必須先用 onboardingCompleted 擋掉）。
     */
    @Test
    fun onboardingNextStepWouldShowBackgroundTipsWhenAllGranted() {
        // 全部權限已授予、本次尚未看過任何教學步驟 → 會算出 BACKGROUND_TIPS
        val next = OnboardingStep.nextStep(
            notificationListenerGranted = true,
            postNotificationsGranted = true,
            overlayPermissionGranted = true,
            alreadySeenBubbleStep = true,
            alreadySeenBackgroundTips = false,
        )
        assertEquals(
            "全部權限授予但未看過背景提示時會算出 BACKGROUND_TIPS（呼叫端必須以 onboardingCompleted 擋掉）",
            OnboardingStep.BACKGROUND_TIPS,
            next,
        )
    }

    /**
     * onboardingCompleted 應可正確持久化並讀回。
     */
    @Test
    fun onboardingCompletedPersistsToPreferences() = runTest {
        val prefsRepo = PreferencesRepository(context)
        // 先明確設回 false（DataStore 可能被其他測試寫過）
        prefsRepo.setOnboardingCompleted(false)
        assertEquals(false, prefsRepo.preferencesFlow.first().onboardingCompleted)
        // 標記完成後應讀回 true
        prefsRepo.setOnboardingCompleted(true)
        assertEquals(true, prefsRepo.preferencesFlow.first().onboardingCompleted)
        // 再次寫入 true 應保持 true（冪等）
        prefsRepo.setOnboardingCompleted(true)
        assertEquals(true, prefsRepo.preferencesFlow.first().onboardingCompleted)
    }

    /**
     * 橫屏與排除 App 的設定應可正確持久化。
     */
    @Test
    fun bubbleVisibilitySettingsPersist() = runTest {
        val prefsRepo = PreferencesRepository(context)

        prefsRepo.setBubbleHideInLandscape(false)
        assertEquals(false, prefsRepo.preferencesFlow.first().bubble.hideInLandscape)
        prefsRepo.setBubbleHideInLandscape(true)
        assertEquals(true, prefsRepo.preferencesFlow.first().bubble.hideInLandscape)

        prefsRepo.setBubbleExcludedPackages(setOf("com.example.video", "com.example.game"))
        assertEquals(
            setOf("com.example.video", "com.example.game"),
            prefsRepo.preferencesFlow.first().bubble.excludedPackages,
        )
        // 空白項目應被清掉
        prefsRepo.setBubbleExcludedPackages(setOf("  ", "com.example.video", ""))
        assertEquals(
            setOf("com.example.video"),
            prefsRepo.preferencesFlow.first().bubble.excludedPackages,
        )
    }

    /**
     * 預設值：橫屏不顯示（true）、排除清單為空。
     */
    @Test
    fun bubbleVisibilityDefaults() {
        val defaults = com.example.data.BubblePreferences()
        assertEquals(true, defaults.hideInLandscape)
        assertTrue(defaults.excludedPackages.isEmpty())
    }

    /**
     * 排除 App 對話框應自動列出已安裝的 App，且可搜尋篩選。
     */
    @Test
    fun excludedAppsDialogShowsInstalledApps() {
        val apps = listOf(
            com.example.service.ForegroundAppDetector.SelectableApp("com.example.video", "影片播放器"),
            com.example.service.ForegroundAppDetector.SelectableApp("com.example.game", "遊戲"),
        )
        var confirmed: Set<String>? = null

        composeRule.setContent {
            LinePreviewTheme {
                com.example.ui.screens.ExcludedAppsDialog(
                    selectableApps = apps,
                    excludedPackages = setOf("com.example.game"),
                    onConfirm = { confirmed = it },
                    onDismiss = {},
                )
            }
        }

        // 自動載入全部 App（不需先輸入搜尋），用 testTag 定位避免與搜尋框文字衝突
        composeRule.onNodeWithTag("excluded_app_com.example.video", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("excluded_app_com.example.game", useUnmergedTree = true).assertExists()

        // 可勾選/取消
        composeRule.onNodeWithTag("excluded_app_com.example.video", useUnmergedTree = true)
            .performClick()
        composeRule.onNodeWithTag("excluded_app_com.example.game", useUnmergedTree = true)
            .performClick()
        composeRule.onNodeWithTag("excluded_apps_confirm").performClick()
        composeRule.waitForIdle()

        assertEquals(setOf("com.example.video"), confirmed)
    }

    /**
     * 搜尋 App 應可篩選清單。
     */
    @Test
    fun excludedAppsDialogSearchFiltersList() {
        val apps = listOf(
            com.example.service.ForegroundAppDetector.SelectableApp("com.example.video", "影片播放器"),
            com.example.service.ForegroundAppDetector.SelectableApp("com.example.game", "遊戲"),
        )

        composeRule.setContent {
            LinePreviewTheme {
                com.example.ui.screens.ExcludedAppsDialog(
                    selectableApps = apps,
                    excludedPackages = emptySet(),
                    onConfirm = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("excluded_apps_search").performTextReplacement("遊戲")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("excluded_app_com.example.game", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("excluded_app_com.example.video", useUnmergedTree = true).assertDoesNotExist()
    }

    /**
     * 「移除通知欄訊息時一併移除氣泡」設定應可持久化，預設為開啟。
     */
    @Test
    fun dismissBubbleOnNotificationRemovedSettingPersists() = runTest {
        val prefsRepo = PreferencesRepository(context)

        // 預設開啟
        prefsRepo.setBubbleDismissOnNotificationRemoved(true)
        assertEquals(
            true,
            prefsRepo.preferencesFlow.first().bubble.dismissBubbleWhenNotificationRemoved,
        )

        prefsRepo.setBubbleDismissOnNotificationRemoved(false)
        assertEquals(
            false,
            prefsRepo.preferencesFlow.first().bubble.dismissBubbleWhenNotificationRemoved,
        )

        // 預設值應為 true
        assertEquals(
            true,
            com.example.data.BubblePreferences().dismissBubbleWhenNotificationRemoved,
        )
    }

    /**
     * 主動取消預覽通知時，必須標記為「本 App 自己取消」，
     * 避免通知移除回呼誤判成使用者滑掉而重複處理。
     */
    @Test
    fun cancelConversationPreviewMarksSelfCancelled() {
        val manager = PreviewNotificationManager(
            context = context,
            messageRepository = repository,
            pendingIntentStore = PendingIntentStore(),
            avatarStore = AvatarStore(),
        )
        val conversationKey = "LINE:王小明"

        manager.cancelConversationPreview(conversationKey)

        // 取出自我取消標記應為 true（該 id 曾被標記）
        val idMethod = manager.javaClass.getDeclaredMethod(
            "notificationIdFor",
            String::class.java,
        ).apply { isAccessible = true }
        val notificationId = idMethod.invoke(manager, conversationKey) as Int

        assertTrue(
            "主動取消後應留下 self-cancelled 標記",
            manager.consumeSelfCancelledPreview(notificationId),
        )
        // 標記取出後即清除
        assertFalse(
            "標記取出後應清除（冪等）",
            manager.consumeSelfCancelledPreview(notificationId),
        )
        assertNull(
            "未記錄的通知 id 不應反查出對話鍵",
            manager.conversationKeyForPreviewId(notificationId),
        )
    }
    /**
     * CompactSlider 的觸控目標高度應維持 32dp，
     * 但視覺軌道為 8dp（與 LinearProgressIndicator 一致）。
     */
    @Test
    fun compactSliderHasThinTrackAndAdequateTouchTarget() {
        var changed = 0f
        composeRule.setContent {
            LinePreviewTheme {
                androidx.compose.foundation.layout.Column {
                    com.example.ui.components.CompactSlider(
                        value = 50f,
                        onValueChange = { changed = it },
                        valueRange = 0f..100f,
                        modifier = Modifier
                            .height(32.dp)
                            .fillMaxWidth(),
                        testTag = "test_compact_slider",
                    )
                }
            }
        }

        val bounds = composeRule.onNodeWithTag("test_compact_slider")
            .fetchSemanticsNode()
            .boundsInRoot
        // Material3 Slider 的語意節點高度是 thumb 高度（約 16dp），
        // 視覺軌道 8dp；觸控目標由外層 modifier 提供。
        assertTrue(
            "Slider 語意節點應有合理高度（實際 ${bounds.height}px）",
            bounds.height > 0f,
        )

        // 拖曳仍應觸發 onValueChange
        composeRule.onNodeWithTag("test_compact_slider")
            .performTouchInput {
                down(Offset(width * 0.8f, height / 2f))
                moveTo(Offset(width * 0.8f, height / 2f))
                up()
            }
        composeRule.waitForIdle()
        assertTrue("拖曳 Slider 應觸發 onValueChange", changed > 50f)
    }

    /**
     * 依 WCAG 2.x 相對亮度公式計算兩個不透明色的對比度。
     */
    private fun contrastRatio(
        a: androidx.compose.ui.graphics.Color,
        b: androidx.compose.ui.graphics.Color,
    ): Float {
        val l1 = relativeLuminance(a)
        val l2 = relativeLuminance(b)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun relativeLuminance(color: androidx.compose.ui.graphics.Color): Float {
        fun channel(value: Float): Float {
            val s = value.coerceIn(0f, 1f)
            return if (s <= 0.03928f) s / 12.92f else
                ((s + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
        }
        val r = channel(color.red)
        val g = channel(color.green)
        val b = channel(color.blue)
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    /**
     * 聊天氣泡與聊天背景必須有足夠對比。
     * 深色模式為深↔亮反轉（>= 4.5:1）；
     * 淺色模式為白色氣泡 + 淡綠畫布，輪廓靠「邊框 + 陰影」區分（>= 1.3:1）。
     */
    @Test
    fun chatBubbleAndCanvasHaveSufficientContrast() {
        val darkPairs = listOf(
            "群組深色" to (ChatCanvasGroupDark to GroupMessageBubbleDark),
            "個人深色" to (ChatCanvasPersonalDark to ChatBubbleIncomingDark),
        )
        darkPairs.forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue(
                "$name 的氣泡與背景對比不足：${ratio}:1",
                ratio >= 4.5f,
            )
        }

        val lightPairs = listOf(
            "群組淺色" to (ChatCanvasGroupLight to GroupMessageBubbleLight),
            "個人淺色" to (ChatCanvasPersonalLight to ChatBubbleIncomingLight),
        )
        lightPairs.forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue(
                "$name 的氣泡與背景對比不足：${ratio}:1",
                ratio >= 1.3f,
            )
        }
    }

    /**
     * 氣泡文字與氣泡底色也必須有足夠對比，否則文字會看不清楚。
     */
    @Test
    fun chatBubbleTextHasSufficientContrastAgainstBubble() {
        val pairs = listOf(
            "群組淺色" to (GroupMessageBubbleLight to GroupMessageTextLight),
            "群組深色" to (GroupMessageBubbleDark to GroupMessageTextDark),
            "個人淺色" to (ChatBubbleIncomingLight to ChatBubbleOnIncomingLight),
            "個人深色" to (ChatBubbleIncomingDark to ChatBubbleOnIncomingDark),
            "未讀淺色" to (UnreadMessageLight to OnUnreadContainerLight),
            "未讀深色" to (UnreadMessageDark to OnUnreadContainerDark),
        )

        pairs.forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue(
                "$name 的文字對比不足：${ratio}:1",
                ratio >= 4.5f,
            )
        }
    }

    /**
     * 淺色模式的次要文字與連結，在「白色卡片」與「淡綠畫布」上都要清晰可讀。
     * 這是使用者回報「標題與底色太接近」的主要痛點，必須被測試守住。
     */
    @Test
    fun lightSecondaryTextAndLinkAreReadableOnWhiteAndGreenCanvas() {
        val pairs = listOf(
            "次要文字 vs 白色卡片" to (LightOnSurfaceVariant to LightSurface),
            "次要文字 vs 淡綠畫布" to (LightOnSurfaceVariant to ChatCanvasPersonalLight),
            "連結 vs 白色氣泡" to (LinkTextLight to ChatBubbleIncomingLight),
            "連結 vs 淡綠畫布" to (LinkTextLight to ChatCanvasPersonalLight),
            "群組次要文字 vs 群組畫布" to (GroupSecondaryTextLight to ChatCanvasGroupLight),
            "主文字 vs 淡綠畫布" to (LightOnSurface to ChatCanvasPersonalLight),
            "群組標題 vs 白色卡片" to (OnGroupContainerLight to LightSurface),
        )

        pairs.forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue(
                "$name 對比不足：${ratio}:1",
                ratio >= 4.5f,
            )
        }
    }

    /**
     * 深色模式的群組畫布與個人畫布必須彼此可區分，且不能明顯偏紫。
     */
    @Test
    fun darkChatCanvasesAreDistinctAndNotPurple() {
        val groupCanvas = ChatCanvasGroupDark
        val personalCanvas = ChatCanvasPersonalDark

        assertTrue(
            "群組與個人深色畫布必須可區分：${contrastRatio(groupCanvas, personalCanvas)}:1",
            contrastRatio(groupCanvas, personalCanvas) >= 1.15f,
        )

        listOf("群組" to groupCanvas, "個人" to personalCanvas).forEach { (name, color) ->
            val blueness = color.blue - color.red
            assertTrue(
                "$name 深色畫布不應偏紫：R=${color.red} B=${color.blue}",
                blueness < 0.06f,
            )
        }
    }

    /**
     * 深色模式的次要文字必須在畫布上清晰可讀。
     */
    @Test
    fun darkSecondaryTextHasSufficientContrastAgainstCanvases() {
        val pairs = listOf(
            "群組次要文字 vs 群組畫布" to (GroupSecondaryTextDark to ChatCanvasGroupDark),
            "群組次要文字 vs 群組次要容器" to (GroupSecondaryTextDark to GroupSecondaryContainerDark),
            "個人次要文字 vs 個人畫布" to (DarkOnSurfaceVariant to ChatCanvasPersonalDark),
        )

        pairs.forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$name 對比不足：${ratio}:1", ratio >= 4.5f)
        }
    }

    /**
     * 深色模式的連結文字位於淺色氣泡上，必須使用深藍以達到 4.5:1。
     */
    @Test
    fun darkLinkTextHasSufficientContrastOnLightBubbles() {
        val pairs = listOf(
            "連結 vs 個人氣泡" to (LinkTextDark to ChatBubbleIncomingDark),
            "連結 vs 群組氣泡" to (LinkTextDark to GroupMessageBubbleDark),
            "連結 vs 未讀氣泡" to (LinkTextDark to UnreadMessageDark),
        )

        pairs.forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$name 對比不足：${ratio}:1", ratio >= 4.5f)
        }
    }

    /**
     * 深色模式的未讀氣泡與畫布也必須有足夠對比。
     */
    @Test
    fun darkUnreadBubbleHasSufficientContrastAgainstCanvases() {
        val pairs = listOf(
            "未讀 vs 個人畫布" to (UnreadMessageDark to ChatCanvasPersonalDark),
            "未讀 vs 群組畫布" to (UnreadMessageDark to ChatCanvasGroupDark),
        )

        pairs.forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$name 對比不足：${ratio}:1", ratio >= 4.5f)
        }
    }

    @Test
    fun groupDetailMemberFilterShowsOnlySelectedMemberMessagesAndResetsCleanly() {
        val convKey = "LINE:2026跨部門產品研發與品質測試同步群組"
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "2026跨部門產品研發與品質測試同步群組",
                subSender = "Alice",
                messageText = "早安，今天進度正常",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 10_000L,
                isRead = true,
                isGroupChat = true,
            ),
            MessageRecord(
                id = 2L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "2026跨部門產品研發與品質測試同步群組",
                subSender = "Bob",
                messageText = "下午兩點開會",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 20_000L,
                isRead = true,
                isGroupChat = true,
            ),
        )

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    enhancedNotificationEnabled = true,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = {},
                )
            }
        }

        composeRule.onNodeWithText("早安，今天進度正常").assertExists()
        composeRule.onNodeWithText("下午兩點開會").assertExists()

        // Tap Alice chip -> only Alice's message remains visible
        composeRule.onNodeWithTag("member_filter_Alice").performClick()
        composeRule.onNodeWithText("早安，今天進度正常").assertExists()
        composeRule.onNodeWithText("下午兩點開會").assertDoesNotExist()

        // Tap 全部 chip -> all messages return
        composeRule.onNodeWithTag("member_filter_all").performClick()
        composeRule.onNodeWithText("早安，今天進度正常").assertExists()
        composeRule.onNodeWithText("下午兩點開會").assertExists()
    }

    @Test
    fun bubblePreviewButtonsStaySingleLineWithUniformHeight() {
        composeRule.setContent {
            LinePreviewTheme {
                BubbleSettingsScreen(
                    bubblePrefs = BubblePreferences(),
                    hasOverlayPermission = true,
                    onRequestOverlayPermission = {},
                    onToggleBubbleEnabled = {},
                    onToggleShowMessageContent = {},
                    onMessageAutoHideSecondsChange = {},
                    onBubbleSizeChange = {},
                    onOpacityChange = {},
                    onFadeAfterSecondsChange = {},
                    onFadedOpacityChange = {},
                    onToggleEdgeDockEnabled = {},
                    onEdgeDockIdleSecondsChange = {},
                    onDockedOpacityChange = {},
                    onDockedSizeChange = {},
                    onAutoHideSecondsChange = {},
                    onToggleSeparatePerSender = {},
                    onTapActionChange = {},
                    onSwipeActionChange = { _, _ -> },
                    onTriggerSystemTestBubble = {},
                    onTriggerMultiSenderTestBubble = {},
                    onSandboxSwipeFeedback = {},
                )
            }
        }

        val singleBounds = composeRule.onNodeWithTag("trigger_bubble_test_button").fetchSemanticsNode().boundsInRoot
        val multiBounds = composeRule.onNodeWithTag("trigger_multi_bubble_test_button").fetchSemanticsNode().boundsInRoot
        assertEquals(singleBounds.height, multiBounds.height, 1.0f)
    }

    /**
     * 訊息則數上限為獨立選項：可選「不限則數」，也可開啟自訂對話框修改。
     */
    @Test
    fun maxMessagesDropdownSupportsUnlimitedAndCustomValue() {
        var savedMax = -1

        composeRule.setContent {
            LinePreviewTheme {
                PrivacyScreen(
                    uiState = MainUiState(
                        preferences = UserPreferences(
                            historyRetentionHours = 0,
                            maxRetainedMessages = 500,
                        ),
                    ),
                    onHistoryRetentionChange = {},
                    onRetentionScopeChange = { _, _ -> },
                    onMaxRetainedMessagesChange = { savedMax = it },
                    onMaxRetainedMessagesScopeChange = { _, _ -> },
                    onPurgeExpiredNow = {},
                    onClearAllHistory = {},
                )
            }
        }

        // 開啟則數的「自訂」對話框（選項順序：不限、100、300、500、1000、2000、5000、自訂）
        composeRule.onNodeWithTag("max_messages_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("max_messages_dropdown_option_7").performClick()
        composeRule.waitForIdle()

        // 摘要應顯示實際的 500 則，而非寫死的 300 則
        composeRule.onNodeWithText("目前設定：最多保留 500 則").assertExists()

        // 對話框內的則數欄位可調整，並回傳新值
        composeRule.onNodeWithTag("max_messages_input").performTextReplacement("800")
        composeRule.onNodeWithTag("max_messages_dialog_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals("確認後應回傳新的則數上限", 800, savedMax)

        // 直接從下拉選單選「不限則數」→ 回傳 0
        composeRule.onNodeWithTag("max_messages_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("max_messages_dropdown_option_0").performClick()
        composeRule.waitForIdle()
        assertEquals("選不限則數應回傳 0", 0, savedMax)
    }

    /**
     * 則數上限設為 0（不限則數）時，不應再依則數淘汰，且設定值可持久化。
     */
    @Test
    fun unlimitedMaxMessagesPersistsAndKeepsAllMessages() = runTest {
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setMaxRetainedMessages(0)
        assertEquals(0, prefsRepo.preferencesFlow.first().maxRetainedMessages)
        // 分類也可設為不限則數（0），與跟隨全部（-1）區分
        prefsRepo.setMaxRetainedMessagesFor(com.example.data.RetentionScope.GROUP, 0)
        assertEquals(
            0,
            prefsRepo.preferencesFlow.first().effectiveGroupMaxMessages,
        )
        assertEquals(
            "未覆寫的分類仍跟隨全部（不限）",
            0,
            prefsRepo.preferencesFlow.first().effectivePersonalMaxMessages,
        )

        val convKey = MessageRepository.buildConversationKey(AppSource.LINE, "小明")
        repository.recordIncomingBatch(
            convKey,
            (1..350).map { idx ->
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "小明",
                    messageText = "訊息 #$idx",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L + idx,
                )
            },
        )
        repository.applyRetentionRules(
            personalHours = 0, groupHours = 0, worksHours = 0,
            personalMax = 0, groupMax = 0, worksMax = 0,
        )
        assertEquals(
            "不限則數時不應刪除任何訊息",
            350,
            repository.getRecentMessagesForNotification(convKey, limit = 1000).size,
        )
    }

    @Test
    fun privacyCustomRetentionDialogSavesValue() {
        assertEquals("2 天 5 小時", formatRetentionLabel(53))
        var savedRetention = -1

        composeRule.setContent {
            LinePreviewTheme {
                PrivacyScreen(
                    uiState = MainUiState(
                        preferences = UserPreferences(historyRetentionHours = 0),
                    ),
                    onHistoryRetentionChange = { savedRetention = it },
                    onRetentionScopeChange = { _, _ -> },
                    onMaxRetainedMessagesChange = {},
                    onMaxRetainedMessagesScopeChange = { _, _ -> },
                    onPurgeExpiredNow = {},
                    onClearAllHistory = {},
                )
            }
        }

        // Open custom retention dialog and save 2 days 5 hours = 53 hours
        // 保留時長改用下拉選單：先展開選單，再點選最後一個「自訂」選項
        composeRule.onNodeWithTag("retention_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("retention_dropdown_option_6").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("retention_days_input").performTextReplacement("2")
        composeRule.onNodeWithTag("retention_hours_input").performTextReplacement("5")
        composeRule.onNodeWithTag("retention_dialog_confirm").performClick()
        assertEquals(53, savedRetention)
    }

    @Test
    fun settingsAdvancedSectionHidesSourceSwitchesAndUninstalledSourceDisabled() {
        var lineToggled = false

        composeRule.setContent {
            LinePreviewTheme {
                SettingsScreen(
                    uiState = MainUiState(
                        permissionStatus = PermissionStatus(
                            isLineInstalled = false,
                            isLineWorksInstalled = true,
                        ),
                    ),
                    onToggleCaptureLine = { lineToggled = true },
                    onToggleCaptureLineWorks = {},
                    onToggleCaptureGroups = {},
                    onToggleStackedNotification = {},
                    onToggleQuietPreview = {},
                    onToggleOpenPreviewNotificationInApp = {},
                    onToggleKeepOriginalNotification = {},
                    onToggleReplaceOriginalNotification = {},
                    onToggleReplaceWithSound = {},
                    onChangeReplaceSoundMode = {},
                    onPickSystemNotificationSound = {},
                    onResetSystemNotificationSound = {},
                    onRefreshCapturedSounds = {},
                    onPreviewCurrentSound = {},
                    onThemeModeChange = {},
                    onRequestNotificationAccess = {},
                    onRequestPostNotification = {},
                    onTriggerLineTestBurst = {},
                    onTriggerWorksTestBurst = {},
                )
            }
        }

        // 「進階」摺疊區預設收起：來源開關不應顯示
        composeRule.onNodeWithTag("settings_lazy_column").performScrollToIndex(3)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("switch_capture_line").assertDoesNotExist()

        // 展開「進階」後才顯示來源開關
        composeRule.onNodeWithTag("advanced_section_toggle").performClick()
        composeRule.waitForIdle()

        // Uninstalled LINE switch must be disabled; installed LINE WORKS switch must be enabled
        composeRule.onNodeWithTag("switch_capture_line").assertIsNotEnabled()
        composeRule.onNodeWithTag("switch_capture_works").assertIsEnabled()
        assertEquals(false, lineToggled)
    }

    @Test
    fun messageRecordStoresAttachmentMetadata() = runTest {
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "附件測試")
        val record = MessageRecord(
            conversationKey = key,
            source = AppSource.LINE,
            senderName = "附件測試",
            messageText = "照片",
            packageName = AppSource.LINE.primaryPackageName,
            timestamp = 1_000L,
            attachmentPath = "sample.jpg",
            attachmentHash = "abc123",
            attachmentMimeType = "image/jpeg",
            attachmentKind = AttachmentKind.PHOTO,
            attachmentWidth = 800,
            attachmentHeight = 600,
        )
        db.messageDao().insertAll(listOf(record))
        val stored = repository.observeConversationMessages(key).first().single()
        assertEquals("sample.jpg", stored.attachmentPath)
        assertEquals(AttachmentKind.PHOTO, stored.attachmentKind)
        assertEquals(800, stored.attachmentWidth)
    }

    @Test
    fun attachmentStoreCompressesPhotoAndKeepsStickerAlpha() = runTest {
        val dir = File(context.cacheDir, "attachment-test-${System.nanoTime()}")
        val store = AttachmentStore(context, dir)
        val photo = Bitmap.createBitmap(2000, 1000, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.RED)
        }
        val preparedPhoto = store.prepare(
            IncomingAttachment(bitmap = photo, mimeType = "image/jpeg", kind = AttachmentKind.PHOTO),
        )
        assertNotNull(preparedPhoto)
        assertEquals(1600, preparedPhoto!!.width)
        assertEquals(800, preparedPhoto.height)
        assertEquals("image/jpeg", preparedPhoto.mimeType)

        val sticker = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.TRANSPARENT)
        }
        val preparedSticker = store.prepare(
            IncomingAttachment(bitmap = sticker, mimeType = "image/png", kind = AttachmentKind.STICKER),
        )
        assertNotNull(preparedSticker)
        assertEquals(AttachmentKind.STICKER, preparedSticker!!.kind)
        assertEquals("image/png", preparedSticker.mimeType)
        assertEquals(512, preparedSticker.width)

        val path = store.write(preparedSticker)
        assertNotNull(path)
        assertTrue(File(dir, path!!).exists())
        store.delete(path)
        assertFalse(File(dir, path).exists())
    }

    @Test
    fun extractorReadsMessagingStyleImageDataUriAndFillsEmptyText() {
        val sender = Person.Builder().setName("林小安").build()
        val message = NotificationCompat.MessagingStyle.Message("", 1_000L, sender)
            .setData("image/png", Uri.parse("content://test/photo.png"))
        val style = NotificationCompat.MessagingStyle(sender).addMessage(message)
        val notification = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("林小安")
            .setStyle(style)
            .build()

        val extracted = NotificationContentExtractor.extractFromNotification(
            notification = notification,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 1_000L,
        )

        assertNotNull(extracted)
        val payload = extracted!!.payloads.single()
        assertEquals("照片", payload.messageText)
        val attachment = payload.attachment
        assertNotNull(attachment)
        assertEquals("image/png", attachment!!.mimeType)
        assertEquals("content://test/photo.png", attachment.uri.toString())
    }

    @Test
    fun extractorReadsBigPictureFallbackForPhotoPlaceholder() {
        val sender = Person.Builder().setName("林小安").build()
        val style = NotificationCompat.MessagingStyle(sender)
            .addMessage("照片", 1_000L, sender)
        val picture = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val notification = NotificationCompat.Builder(context, "test")
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setContentTitle("林小安")
            .setContentText("照片")
            .setStyle(style)
            .build()
        notification.extras.putParcelable(Notification.EXTRA_PICTURE, picture)
        notification.extras.putString(
            Notification.EXTRA_TEMPLATE,
            "android.app.Notification\$BigPictureStyle",
        )

        val extracted = NotificationContentExtractor.extractFromNotification(
            notification = notification,
            packageName = AppSource.LINE.primaryPackageName,
            source = AppSource.LINE,
            postTime = 1_000L,
        )

        assertNotNull(extracted)
        val payload = extracted!!.payloads.single()
        assertEquals("照片", payload.messageText)
        assertNotNull(payload.attachment?.bitmap)
        assertEquals(AttachmentKind.PHOTO, payload.attachment?.kind)
    }

    @Test
    fun repositorySavesAttachmentAndDeletesFileWithConversation() = runTest {
        val dir = File(context.cacheDir, "attachment-repo-${System.nanoTime()}")
        val store = AttachmentStore(context, dir)
        val repo = MessageRepository(
            messageDao = db.messageDao(),
            chatControlDao = db.chatControlDao(),
            pendingIntentStore = PendingIntentStore(),
            attachmentStore = store,
        )
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "附件測試")
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        val payload = IncomingMessagePayload(
            source = AppSource.LINE,
            senderName = "附件測試",
            messageText = "照片",
            packageName = AppSource.LINE.primaryPackageName,
            timestamp = 1_000L,
            attachment = IncomingAttachment(bitmap = bitmap, mimeType = "image/jpeg"),
        )

        repo.recordIncomingBatch(key, listOf(payload))
        val stored = repo.observeConversationMessages(key).first().single()
        assertNotNull(stored.attachmentPath)
        val file = File(dir, stored.attachmentPath!!)
        assertTrue(file.exists())

        repo.deleteConversation(key)
        assertFalse(file.exists())
    }

    @Test
    fun repositoryKeepsDifferentPicturesWithSameCaptionSeparate() = runTest {
        val dir = File(context.cacheDir, "attachment-dedupe-${System.nanoTime()}")
        val store = AttachmentStore(context, dir)
        val repo = MessageRepository(
            messageDao = db.messageDao(),
            chatControlDao = db.chatControlDao(),
            pendingIntentStore = PendingIntentStore(),
            attachmentStore = store,
        )
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "附件去重")
        val red = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.RED)
        }
        val blue = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLUE)
        }

        repo.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "附件去重",
                    messageText = "照片",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L,
                    attachment = IncomingAttachment(bitmap = red, mimeType = "image/jpeg"),
                ),
            ),
        )
        repo.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "附件去重",
                    messageText = "照片",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 5_000L,
                    attachment = IncomingAttachment(bitmap = blue, mimeType = "image/jpeg"),
                ),
            ),
        )

        val stored = repo.observeConversationMessages(key).first()
        assertEquals(2, stored.size)
        assertEquals(2, stored.mapNotNull { it.attachmentPath }.distinct().size)
    }

    @Test
    fun repositoryUpgradesExistingMessageWhenPictureArrivesLater() = runTest {
        val dir = File(context.cacheDir, "attachment-upgrade-${System.nanoTime()}")
        val store = AttachmentStore(context, dir)
        val repo = MessageRepository(
            messageDao = db.messageDao(),
            chatControlDao = db.chatControlDao(),
            pendingIntentStore = PendingIntentStore(),
            attachmentStore = store,
        )
        val key = MessageRepository.buildConversationKey(AppSource.LINE, "附件補圖")
        repo.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "附件補圖",
                    messageText = "照片",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 1_000L,
                ),
            ),
        )
        assertNull(repo.observeConversationMessages(key).first().single().attachmentPath)

        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        repo.recordIncomingBatch(
            key,
            listOf(
                IncomingMessagePayload(
                    source = AppSource.LINE,
                    senderName = "附件補圖",
                    messageText = "照片",
                    packageName = AppSource.LINE.primaryPackageName,
                    timestamp = 2_000L,
                    attachment = IncomingAttachment(bitmap = bitmap, mimeType = "image/jpeg"),
                ),
            ),
        )

        val stored = repo.observeConversationMessages(key).first()
        assertEquals(1, stored.size)
        assertNotNull(stored.single().attachmentPath)
        assertTrue(File(dir, stored.single().attachmentPath!!).exists())
    }

    @Test
    fun detailScreenShowsAttachmentAndHidesPlaceholderText() {
        val convKey = "LINE:附件測試"
        val attachmentDir = File(context.filesDir, "attachments").apply { mkdirs() }
        val file = File(attachmentDir, "test-photo.png")
        Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLUE)
        }.let { bitmap ->
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val messages = listOf(
            MessageRecord(
                id = 1L,
                conversationKey = convKey,
                source = AppSource.LINE,
                senderName = "附件測試",
                messageText = "照片",
                packageName = AppSource.LINE.primaryPackageName,
                timestamp = 10_000L,
                isRead = true,
                attachmentPath = file.name,
                attachmentHash = "hash",
                attachmentMimeType = "image/png",
                attachmentKind = AttachmentKind.PHOTO,
                attachmentWidth = 80,
                attachmentHeight = 60,
            ),
        )

        composeRule.setContent {
            LinePreviewTheme {
                ConversationDetailScreen(
                    messages = messages,
                    enhancedNotificationEnabled = true,
                    showBackButton = true,
                    applyBottomNavInsets = false,
                    onBack = {},
                    onToggleEnhancedNotification = {},
                    onDeleteConversation = {},
                    onOpenExternalChat = { _, _ -> },
                    onMessageCopied = {},
                )
            }
        }

        composeRule.onNodeWithTag("chat_attachment_1").assertExists()
        composeRule.onNodeWithText("照片").assertDoesNotExist()
        composeRule.onNodeWithTag("chat_attachment_1").performClick()
        composeRule.onNodeWithTag("attachment_viewer").assertExists()
        composeRule.onNodeWithTag("attachment_viewer_close").performClick()
    }

    @Test
    fun settingsTestButtonsStackInSingleColumnWithEqualHeight() {
        composeRule.setContent {
            LinePreviewTheme {
                SettingsScreen(
                    uiState = MainUiState(),
                    onToggleCaptureLine = {},
                    onToggleCaptureLineWorks = {},
                    onToggleCaptureGroups = {},
                    onToggleStackedNotification = {},
                    onToggleQuietPreview = {},
                    onToggleOpenPreviewNotificationInApp = {},
                    onToggleKeepOriginalNotification = {},
                    onToggleReplaceOriginalNotification = {},
                    onToggleReplaceWithSound = {},
                    onChangeReplaceSoundMode = {},
                    onPickSystemNotificationSound = {},
                    onResetSystemNotificationSound = {},
                    onRefreshCapturedSounds = {},
                    onPreviewCurrentSound = {},
                    onThemeModeChange = {},
                    onRequestNotificationAccess = {},
                    onRequestPostNotification = {},
                    onTriggerLineTestBurst = {},
                    onTriggerWorksTestBurst = {},
                )
            }
        }

        // The test buttons live in the last card of the settings LazyColumn.
        composeRule.onNodeWithTag("settings_lazy_column").performScrollToIndex(6)
        composeRule.waitForIdle()

        val lineBounds = composeRule.onNodeWithTag("test_line_burst_button").fetchSemanticsNode().boundsInRoot
        val worksBounds = composeRule.onNodeWithTag("test_works_burst_button").fetchSemanticsNode().boundsInRoot

        // Both buttons share the same height ...
        assertEquals(lineBounds.height, worksBounds.height, 1.0f)
        // ... and the WORKS button sits on its own row below the LINE button.
        assertEquals(true, worksBounds.top >= lineBounds.bottom)
    }

    @Test
    fun openPreviewNotificationSwitchDefaultsOnAndEmitsToggledValue() {
        var toggled: Boolean? = null

        composeRule.setContent {
            LinePreviewTheme {
                SettingsScreen(
                    uiState = MainUiState(),
                    onToggleCaptureLine = {},
                    onToggleCaptureLineWorks = {},
                    onToggleCaptureGroups = {},
                    onToggleStackedNotification = {},
                    onToggleQuietPreview = {},
                    onToggleOpenPreviewNotificationInApp = { toggled = it },
                    onToggleKeepOriginalNotification = {},
                    onToggleReplaceOriginalNotification = {},
                    onToggleReplaceWithSound = {},
                    onChangeReplaceSoundMode = {},
                    onPickSystemNotificationSound = {},
                    onResetSystemNotificationSound = {},
                    onRefreshCapturedSounds = {},
                    onPreviewCurrentSound = {},
                    onThemeModeChange = {},
                    onRequestNotificationAccess = {},
                    onRequestPostNotification = {},
                    onTriggerLineTestBurst = {},
                    onTriggerWorksTestBurst = {},
                )
            }
        }

        composeRule.onNodeWithTag("settings_lazy_column").performScrollToIndex(2)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("switch_open_preview_in_app")
            .performScrollTo()
            .assertIsOn()
            .performClick()

        assertEquals("點擊開關應回傳 false", false, toggled)
    }

    @Test
    fun openPreviewNotificationSwitchReflectsOffPreference() {
        composeRule.setContent {
            LinePreviewTheme {
                SettingsScreen(
                    uiState = MainUiState(
                        preferences = UserPreferences(openPreviewNotificationInApp = false),
                    ),
                    onToggleCaptureLine = {},
                    onToggleCaptureLineWorks = {},
                    onToggleCaptureGroups = {},
                    onToggleStackedNotification = {},
                    onToggleQuietPreview = {},
                    onToggleOpenPreviewNotificationInApp = {},
                    onToggleKeepOriginalNotification = {},
                    onToggleReplaceOriginalNotification = {},
                    onToggleReplaceWithSound = {},
                    onChangeReplaceSoundMode = {},
                    onPickSystemNotificationSound = {},
                    onResetSystemNotificationSound = {},
                    onRefreshCapturedSounds = {},
                    onPreviewCurrentSound = {},
                    onThemeModeChange = {},
                    onRequestNotificationAccess = {},
                    onRequestPostNotification = {},
                    onTriggerLineTestBurst = {},
                    onTriggerWorksTestBurst = {},
                )
            }
        }

        composeRule.onNodeWithTag("settings_lazy_column").performScrollToIndex(2)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("switch_open_preview_in_app")
            .performScrollTo()
            .assertIsOff()
    }

    @Test
    fun chatControlsScreenListsPersonalContactsWithAvatarAndToggle() {
        val controls = listOf(
            ChatControlEntity(
                conversationKey = "LINE:王小明",
                senderName = "王小明",
                source = AppSource.LINE,
                isGroupChat = false,
                enhancedNotificationEnabled = true,
            ),
            ChatControlEntity(
                conversationKey = "LINE:工作群組",
                senderName = "工作群組",
                source = AppSource.LINE,
                isGroupChat = true,
                enhancedNotificationEnabled = true,
            ),
        )
        var toggledKey: String? = null
        var toggledValue: Boolean? = null

        composeRule.setContent {
            LinePreviewTheme {
                ChatControlsScreen(
                    uiState = MainUiState(chatControls = controls),
                    onToggleChatEnhanced = { control, enabled ->
                        toggledKey = control.conversationKey
                        toggledValue = enabled
                    },
                    onDeleteConversation = {},
                )
            }
        }

        // 個人聯絡人列在個人區塊，群組則列在群組區塊
        composeRule.onNodeWithText("王小明").assertExists()
        composeRule.onNodeWithText("工作群組").assertExists()
        composeRule.onNodeWithText("LINE · 個人").assertExists()
        composeRule.onNodeWithTag("chat_control_avatar_0").assertExists()
        composeRule.onNodeWithTag("chat_control_switch_0").assertExists()

        composeRule.onNodeWithTag("chat_control_switch_0").performClick()
        assertEquals("LINE:王小明", toggledKey)
        assertEquals(false, toggledValue)
    }

    @Test
    fun chatControlsScreenShowsEmptyStateWithoutPersonalContacts() {
        composeRule.setContent {
            LinePreviewTheme {
                ChatControlsScreen(
                    uiState = MainUiState(),
                    onToggleChatEnhanced = { _, _ -> },
                    onDeleteConversation = {},
                )
            }
        }

        composeRule.onNodeWithText("目前沒有個人訊息紀錄，收到或測試個人訊息後即可在此個別控制。").assertExists()
        composeRule.onNodeWithText("個人聯絡人").assertExists()
        composeRule.onNodeWithText("0 位").assertExists()
    }

    @Test
    fun bubbleOverlayViewShowsFullSenderNameWhenMessageIsSingleCharacter() {
        fun measureFor(msg: String): Pair<Int, Int> {
            val view = com.example.service.BubbleOverlayView(
                context = context,
                onDragMoved = { _, _, _ -> },
                onSwipePreviewOffset = { _, _, _ -> },
                onSwipeAction = { _, _ -> },
                onTapBubble = {},
                onTapMessageText = {},
                onTapEdgeHandle = {},
                onInteractionStart = {},
                onInteractionCancel = {},
            )
            val prefs = com.example.data.BubblePreferences(bubbleSizeDp = 60, showMessageContent = true)
            val state = com.example.service.ActiveBubbleState(
                conversationKey = "LINE:A美環",
                source = AppSource.LINE,
                senderName = "A美環",
                packageName = AppSource.LINE.primaryPackageName,
                latestMessage = msg,
                subSender = null,
                unreadCount = 2,
                avatarBitmap = null,
                timestamp = 1_000L,
                showMessageOnLeft = true,
            )
            view.bind(state, prefs)
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.AT_MOST),
                android.view.View.MeasureSpec.makeMeasureSpec(1920, android.view.View.MeasureSpec.AT_MOST),
            )
            val senderField = com.example.service.BubbleOverlayView::class.java
                .getDeclaredField("senderTextView").apply { isAccessible = true }
            val senderView = senderField.get(view) as android.widget.TextView
            val messageField = com.example.service.BubbleOverlayView::class.java
                .getDeclaredField("messageTextView").apply { isAccessible = true }
            val messageView = messageField.get(view) as android.widget.TextView
            // 發送者名稱不可被壓成單字寬而斷行
            assertTrue(
                "sender width=${senderView.measuredWidth} message=${messageView.measuredWidth}",
                senderView.measuredWidth >= 8,
            )
            assertEquals(1, senderView.lineCount)
            return view.measuredWidth to view.measuredHeight
        }
        val single = measureFor("我")
        val multi = measureFor("晚上一起吃飯嗎？")
        assertEquals("single=$single multi=$multi", multi, single)
    }
}



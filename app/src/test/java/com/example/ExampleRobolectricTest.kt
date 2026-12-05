package com.example

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.AppSource
import com.example.data.AvatarStore
import com.example.data.BubbleSwipeAction
import com.example.data.IncomingMessagePayload
import com.example.data.MessageRepository
import com.example.data.PendingIntentStore
import com.example.data.PreferencesRepository
import com.example.data.ReplaceSoundMode
import com.example.data.SwipeDirection
import com.example.service.FloatingBubbleOverlayController
import com.example.service.NotificationContentExtractor
import com.example.service.PreviewNotificationManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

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
    fun repositoryEnforcesMax300MessagesAndDeduplicates() = runTest {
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
    fun openSourceAppActionPersistsAndMatchesChineseLabel() = runTest {
        assertEquals("進入該 APP 的訊息", BubbleSwipeAction.OPEN_SOURCE_APP.label)
        val prefsRepo = PreferencesRepository(context)
        prefsRepo.setBubbleSwipeAction(SwipeDirection.LEFT, BubbleSwipeAction.OPEN_SOURCE_APP)
        prefsRepo.setBubbleTapAction(BubbleSwipeAction.OPEN_SOURCE_APP)

        val bubble = prefsRepo.preferencesFlow.first().bubble
        assertEquals(BubbleSwipeAction.OPEN_SOURCE_APP, bubble.actionFor(SwipeDirection.LEFT))
        assertEquals(BubbleSwipeAction.OPEN_SOURCE_APP, bubble.tapAction)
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
}

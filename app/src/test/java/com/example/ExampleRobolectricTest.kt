package com.example

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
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
import com.example.data.IncomingAttachment
import com.example.data.IncomingMessagePayload
import com.example.data.MessageRecord
import com.example.data.MessageRepository
import com.example.data.PendingIntentStore
import com.example.data.PreferencesRepository
import com.example.data.ReplaceSoundMode
import com.example.data.SwipeDirection
import com.example.data.UserPreferences
import com.example.service.FloatingBubbleOverlayController
import com.example.service.NotificationContentExtractor
import com.example.service.PreviewNotificationManager
import com.example.ui.MainUiState
import com.example.ui.PermissionStatus
import com.example.ui.screens.BubbleSettingsScreen
import com.example.ui.screens.ChatControlsScreen
import com.example.ui.screens.ConversationDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.formatRetentionLabel
import com.example.ui.theme.LinePreviewTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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

        // 2) Non-MessagingStyle group notification falls back to largeIcon for single resolved member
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
        assertEquals(1, extractedFallback.size)
        assertEquals(android.graphics.Color.BLUE, extractedFallback["Bob"]!!.getPixel(12, 12))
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

    @Test
    fun settingsCustomRetentionAndUninstalledSourceDisabledBehavior() {
        assertEquals("2 天 5 小時", formatRetentionLabel(53))
        var savedRetention = -1
        var lineToggled = false

        composeRule.setContent {
            LinePreviewTheme {
                SettingsScreen(
                    uiState = MainUiState(
                        preferences = UserPreferences(historyRetentionHours = 0),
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
                    onToggleKeepOriginalNotification = {},
                    onToggleReplaceOriginalNotification = {},
                    onToggleReplaceWithSound = {},
                    onChangeReplaceSoundMode = {},
                    onPickSystemNotificationSound = {},
                    onResetSystemNotificationSound = {},
                    onRefreshCapturedSounds = {},
                    onPreviewCurrentSound = {},
                    onHistoryRetentionChange = { savedRetention = it },
                    onPurgeExpiredNow = {},
                    onRequestNotificationAccess = {},
                    onRequestPostNotification = {},
                    onTriggerLineTestBurst = {},
                    onTriggerWorksTestBurst = {},
                    onClearAllHistory = {},
                )
            }
        }

        // Open custom retention dialog and save 2 days 5 hours = 53 hours (in item 1, visible first)
        composeRule.onNodeWithTag("retention_chip_custom").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("retention_days_input").performTextReplacement("2")
        composeRule.onNodeWithTag("retention_hours_input").performTextReplacement("5")
        composeRule.onNodeWithTag("retention_dialog_confirm").performClick()
        assertEquals(53, savedRetention)

        // Scroll LazyColumn to item 2 ("擷取來源與通知列預覽")
        composeRule.onNodeWithTag("settings_lazy_column").performScrollToIndex(2)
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
                    onToggleKeepOriginalNotification = {},
                    onToggleReplaceOriginalNotification = {},
                    onToggleReplaceWithSound = {},
                    onChangeReplaceSoundMode = {},
                    onPickSystemNotificationSound = {},
                    onResetSystemNotificationSound = {},
                    onRefreshCapturedSounds = {},
                    onPreviewCurrentSound = {},
                    onHistoryRetentionChange = {},
                    onPurgeExpiredNow = {},
                    onRequestNotificationAccess = {},
                    onRequestPostNotification = {},
                    onTriggerLineTestBurst = {},
                    onTriggerWorksTestBurst = {},
                    onClearAllHistory = {},
                )
            }
        }

        // The test buttons live in the last card of the settings LazyColumn.
        composeRule.onNodeWithTag("settings_lazy_column").performScrollToIndex(4)
        composeRule.waitForIdle()

        val lineBounds = composeRule.onNodeWithTag("test_line_burst_button").fetchSemanticsNode().boundsInRoot
        val worksBounds = composeRule.onNodeWithTag("test_works_burst_button").fetchSemanticsNode().boundsInRoot

        // Both buttons share the same height ...
        assertEquals(lineBounds.height, worksBounds.height, 1.0f)
        // ... and the WORKS button sits on its own row below the LINE button.
        assertEquals(true, worksBounds.top >= lineBounds.bottom)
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

        // Only personal contacts are listed, group chats are excluded.
        composeRule.onNodeWithText("王小明").assertExists()
        composeRule.onNodeWithText("工作群組").assertDoesNotExist()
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
        composeRule.onNodeWithText("個人聯絡人 0 位").assertExists()
    }
}



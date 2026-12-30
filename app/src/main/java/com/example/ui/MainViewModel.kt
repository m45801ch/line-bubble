package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.LinePreviewApp
import com.example.data.AppSource
import com.example.data.AvatarStore
import com.example.data.BubbleSwipeAction
import com.example.data.ConversationSummary
import com.example.data.MessageRecord
import com.example.data.MessageRepository
import com.example.data.ReplaceSoundMode
import com.example.data.ReplyAction
import com.example.data.SwipeDirection
import com.example.data.ThemeMode
import com.example.data.UserPreferences
import com.example.service.ActiveBubbleState
import com.example.service.ConversationLauncher
import com.example.service.LaunchChatResult
import com.example.service.MessageNotificationListenerService
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import com.example.data.ChatControlEntity

enum class SourceFilter {
    ALL,
    LINE,
    LINE_WORKS,
    GROUPS,
}

data class PermissionStatus(
    val notificationListenerGranted: Boolean = false,
    val postNotificationsGranted: Boolean = true,
    val overlayPermissionGranted: Boolean = false,
    val isLineInstalled: Boolean = false,
    val isLineWorksInstalled: Boolean = false,
)

data class ConversationMessageCount(
    val conversationKey: String,
    val senderName: String,
    val source: AppSource,
    val messageCount: Int,
)

data class MainUiState(
    val conversations: List<ConversationSummary> = emptyList(),
    val conversationMessageCounts: List<ConversationMessageCount> = emptyList(),
    val chatControls: List<ChatControlEntity> = emptyList(),
    val totalMessageCount: Int = 0,
    val maxRetentionCount: Int = UserPreferences.DEFAULT_MAX_RETAINED_MESSAGES,
    val selectedFilter: SourceFilter = SourceFilter.LINE,
    val searchQuery: String = "",
    val preferences: UserPreferences = UserPreferences(),
    val permissionStatus: PermissionStatus = PermissionStatus(),
    val highlightedUnreadIds: Set<Long> = emptySet(),
    val avatarBitmaps: Map<String, Bitmap> = emptyMap(),
    val showLineTabItem: Boolean = true,
    val showWorksTabItem: Boolean = true,
    val showGroupsTabItem: Boolean = true,
    val isLoading: Boolean = true,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LinePreviewApp
    private val messageRepository = app.messageRepository
    private val preferencesRepository = app.preferencesRepository
    private val previewNotificationManager = app.previewNotificationManager
    private val bubbleController = app.floatingBubbleOverlayController
    private val avatarStore = app.avatarStore
    private val testMessageSimulator = app.testMessageSimulator

    private val selectedFilter = MutableStateFlow(SourceFilter.LINE)
    private val searchQuery = MutableStateFlow("")
    private val permissionStatus = MutableStateFlow(readPermissionStatus(application))
    private val sessionHighlightedUnreadIds = MutableStateFlow<Set<Long>>(emptySet())

    val inAppBubbles: StateFlow<List<ActiveBubbleState>> = bubbleController.inAppBubbles
    val bubbleFeedback: StateFlow<String?> = bubbleController.lastBubbleFeedback

    /**
     * 取得某個對話目前的「直接回覆」動作；若來源 App 的通知沒有內嵌回覆框則回傳 null。
     */
    fun replyActionFor(conversationKey: String): ReplyAction? =
        app.replyActionStore.get(conversationKey)

    /**
     * 直接回覆訊息。
     *
     * 透過來源 App 通知內嵌的回覆 PendingIntent 送出文字，
     * 使用者不必切回 LINE / LINE WORKS 即可回覆。
     */
    fun sendDirectReply(conversationKey: String, text: String): Boolean =
        sendDirectReplyWithResult(conversationKey, text).success

    /**
     * 直接回覆訊息，並回傳可顯示給使用者的結果（成功或失敗原因）。
     */
    fun sendDirectReplyWithResult(conversationKey: String, text: String): com.example.data.ReplySendResult {
        val action = app.replyActionStore.get(conversationKey)
            ?: return com.example.data.ReplySendResult(
                success = false,
                message = "送出失敗：此對話沒有可用的回覆動作，請等新通知再試",
            )
        val result = action.sendReplyWithResult(text)
        if (result.success) {
            // 回覆後將該對話的未讀訊息標記為已讀，並更新預覽通知。
            viewModelScope.launch {
                messageRepository.markConversationRead(conversationKey)
                previewNotificationManager.cancelConversationPreview(conversationKey)
            }
        }
        return result
    }

    init {
        purgeExpiredMessagesFromPrefs()
        viewModelScope.launch {
            messageRepository.pruneOrphanAttachments()
        }
    }

    val uiState: StateFlow<MainUiState> = combine(
        messageRepository.allMessages,
        messageRepository.conversationSummaries,
        messageRepository.totalMessageCount,
        messageRepository.chatControls,
        combine(
            preferencesRepository.preferencesFlow,
            selectedFilter,
            searchQuery,
            permissionStatus,
            combine(sessionHighlightedUnreadIds, avatarStore.versionFlow) { unreadIds, avatarVersion ->
                unreadIds to avatarVersion
            },
        ) { prefs, filter, query, perms, (sessionUnreadIds, avatarVersion) ->
            FilterParams(prefs, filter, query, perms, sessionUnreadIds, avatarVersion)
        },
    ) { allMessages, summaries, totalCount, controls, (prefs, filter, query, perms, sessionUnreadIds, _) ->
        val trimmedQuery = query.trim()

        val showLineItem = prefs.captureLineEnabled
        val showWorksItem = prefs.captureLineWorksEnabled &&
            (perms.isLineWorksInstalled || summaries.any { it.source == AppSource.LINE_WORKS && !it.isGroupChat })
        val showGroupsItem = prefs.captureGroupsEnabled

        val effectiveFilter = resolveEffectiveFilter(
            selected = filter,
            showLineItem = showLineItem,
            showWorksItem = showWorksItem,
            showGroupsItem = showGroupsItem,
        )

        val activeSourceSummaries = summaries.filter { summary ->
            val sourceEnabled = when (summary.source) {
                AppSource.LINE -> prefs.captureLineEnabled
                AppSource.LINE_WORKS -> prefs.captureLineWorksEnabled
            }
            sourceEnabled && (!summary.isGroupChat || prefs.captureGroupsEnabled)
        }

        val filteredBySource = filterConversationsByTab(activeSourceSummaries, effectiveFilter)

        val filteredConversations = if (trimmedQuery.isEmpty()) {
            filteredBySource
        } else {
            val matchingKeys = allMessages
                .filter { msg ->
                    msg.senderName.contains(trimmedQuery, ignoreCase = true) ||
                        msg.messageText.contains(trimmedQuery, ignoreCase = true) ||
                        (msg.subSender?.contains(trimmedQuery, ignoreCase = true) == true)
                }
                .map { it.conversationKey }
                .toSet()

            filteredBySource
                .filter { it.conversationKey in matchingKeys }
                .map { summary ->
                    val matchingMessages = allMessages
                        .filter {
                            it.conversationKey == summary.conversationKey &&
                                (it.messageText.contains(trimmedQuery, ignoreCase = true) ||
                                    it.subSender?.contains(trimmedQuery, ignoreCase = true) == true)
                        }
                        .sortedWith(compareBy<MessageRecord> { it.timestamp }.thenBy { it.id })
                        .takeLast(5)
                    if (matchingMessages.isNotEmpty()) {
                        summary.copy(stackedPreviewMessages = matchingMessages)
                    } else {
                        summary
                    }
                }
        }

        val combinedHighlightedIds = sessionUnreadIds + allMessages.asSequence().filter { !it.isRead }.map { it.id }
        val conversationKeys = summaries.map { it.conversationKey }
        val memberAvatarKeys = summaries.flatMap { summary ->
            summary.groupMembers.flatMap { member ->
                listOf(
                    AvatarStore.buildMemberAvatarKey(summary.conversationKey, member),
                    MessageRepository.buildConversationKey(summary.source, member),
                )
            }
        }
        val avatarBitmaps = avatarStore.snapshotForKeys(conversationKeys + memberAvatarKeys)

        MainUiState(
            conversations = filteredConversations,
            conversationMessageCounts = summaries
                .map { ConversationMessageCount(it.conversationKey, it.senderName, it.source, it.totalMessageCount) }
                .sortedByDescending { it.messageCount },
            chatControls = controls,
            totalMessageCount = totalCount,
            maxRetentionCount = prefs.maxRetainedMessages,
            selectedFilter = effectiveFilter,
            searchQuery = query,
            preferences = prefs,
            permissionStatus = perms,
            highlightedUnreadIds = combinedHighlightedIds,
            avatarBitmaps = avatarBitmaps,
            showLineTabItem = showLineItem,
            showWorksTabItem = showWorksItem,
            showGroupsTabItem = showGroupsItem,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(permissionStatus = permissionStatus.value),
    )

    fun observeConversationMessages(conversationKey: String): Flow<List<MessageRecord>> =
        messageRepository.observeConversationMessages(conversationKey)

    fun observeConversationEnhancedEnabled(conversationKey: String): Flow<Boolean> =
        messageRepository.observeConversationControl(conversationKey)

    fun refreshPermissions() {
        permissionStatus.value = readPermissionStatus(getApplication())
        purgeExpiredMessagesFromPrefs()
    }

    private fun purgeExpiredMessagesFromPrefs() {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            // 每個對話各自套用保留規則（對話專屬優先；時間優先，不限時間才看則數）
            messageRepository.applyRetentionRules(
                personalHours = prefs.effectivePersonalRetentionHours,
                groupHours = prefs.effectiveGroupRetentionHours,
                worksHours = prefs.effectiveWorksRetentionHours,
                personalMax = prefs.effectivePersonalMaxMessages,
                groupMax = prefs.effectiveGroupMaxMessages,
                worksMax = prefs.effectiveWorksMaxMessages,
            )
        }
    }

    fun setFilter(filter: SourceFilter) {
        selectedFilter.value = filter
    }

    /** 設定目前正在瀏覽的對話；用於避免在該聊天室內重複顯示懸浮氣泡。 */
    fun setActiveConversation(conversationKey: String?) {
        bubbleController.setActiveConversation(conversationKey)
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun markConversationRead(conversationKey: String) {
        viewModelScope.launch {
            messageRepository.markConversationRead(conversationKey)
            previewNotificationManager.cancelConversationPreview(conversationKey)
        }
    }

    /** 設定「橫屏時是否不顯示氣泡」。 */
    fun setBubbleHideInLandscape(hide: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBubbleHideInLandscape(hide)
        }
    }

    /** 設定不顯示氣泡的來源 App 套件集合。 */
    fun setBubbleExcludedPackages(packages: Set<String>) {
        viewModelScope.launch {
            preferencesRepository.setBubbleExcludedPackages(packages)
        }
    }

    /** 設定「從通知欄移除訊息時，是否一併移除氣泡」。 */
    fun setBubbleDismissOnNotificationRemoved(dismiss: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBubbleDismissOnNotificationRemoved(dismiss)
        }
    }

    /**
     * 手動指派群組成員的頭像。     *
     * LINE 的群組通知不保證附帶成員個人頭像，因此提供手動設定；
     * 設定後會以「成員頭像」的 key 存入 [avatarStore]，UI 立即更新。
     */
    fun setMemberAvatar(conversationKey: String, memberName: String, bitmap: android.graphics.Bitmap) {
        if (conversationKey.isBlank() || memberName.isBlank()) return
        avatarStore.put(AvatarStore.buildMemberAvatarKey(conversationKey, memberName.trim()), bitmap)
    }

    /** 刪除單一則訊息（長按訊息 → 功能框 → 刪除）。 */
    fun deleteMessage(messageId: Long) {
        viewModelScope.launch {
            messageRepository.deleteMessage(messageId)
        }
    }

    fun clearConversationUnreadHighlight(conversationKey: String) {
        val current = sessionHighlightedUnreadIds.value
        if (current.isEmpty()) return
        val idsToClear = uiState.value.conversations
            .firstOrNull { it.conversationKey == conversationKey }
            ?.stackedPreviewMessages
            ?.map { it.id }
            ?.toSet()
        viewModelScope.launch {
            val convIds = messageRepository.observeConversationMessages(conversationKey)
                .first()
                .map { it.id }
                .toSet()
            val removeSet = convIds + (idsToClear ?: emptySet())
            sessionHighlightedUnreadIds.value = sessionHighlightedUnreadIds.value - removeSet
        }
    }

    fun markAllMessagesReadOnAppOpen() {
        viewModelScope.launch {
            val newUnreadIds = messageRepository.getAllUnreadMessageIds()
            if (newUnreadIds.isNotEmpty()) {
                sessionHighlightedUnreadIds.value = newUnreadIds.toSet()
            }
            messageRepository.markAllRead()
            previewNotificationManager.cancelAllPreviews()
        }
    }

    fun deleteConversation(conversationKey: String) {
        viewModelScope.launch {
            messageRepository.deleteConversation(conversationKey)
            avatarStore.remove(conversationKey)
            previewNotificationManager.cancelConversationPreview(conversationKey)
            bubbleController.dismissBubble(conversationKey)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            messageRepository.clearAllHistory()
            avatarStore.clear()
            previewNotificationManager.cancelAllPreviews()
            bubbleController.dismissAllBubbles()
        }
    }

    /** 設定「全部一起」的保留時長（同時套用到個人／群組／LINE WORKS）。 */
    fun setHistoryRetentionHours(hours: Int) {
        viewModelScope.launch {
            preferencesRepository.setAllRetentionHours(hours)
            purgeExpiredMessagesFromPrefs()
        }
    }

    /** 設定個別類別的保留時長；[hours] 為 -1 表示跟隨「全部」。 */
    fun setRetentionHoursFor(scope: com.example.data.RetentionScope, hours: Int) {
        viewModelScope.launch {
            preferencesRepository.setRetentionHoursFor(scope, hours)
            purgeExpiredMessagesFromPrefs()
        }
    }

    /** 設定預設的訊息則數上限（每個對話各自套用）；調降時立即淘汰超出上限的最舊訊息。 */
    fun setMaxRetainedMessages(count: Int) {
        viewModelScope.launch {
            preferencesRepository.setMaxRetainedMessages(count)
            val prefs = preferencesRepository.preferencesFlow.first()
            messageRepository.applyRetentionRules(
                personalHours = prefs.effectivePersonalRetentionHours,
                groupHours = prefs.effectiveGroupRetentionHours,
                worksHours = prefs.effectiveWorksRetentionHours,
                personalMax = prefs.effectivePersonalMaxMessages,
                groupMax = prefs.effectiveGroupMaxMessages,
                worksMax = prefs.effectiveWorksMaxMessages,
            )
        }
    }

    /**
     * 設定單一對話專屬的保留設定（時長 + 則數）。
     *
     * @param hours -1 = 跟隨分類／全域；0 = 不限時間；>0 = 指定小時
     * @param maxMessages -1 = 跟隨分類／全域；≥0 = 指定則數
     */
    fun setConversationRetention(conversationKey: String, hours: Int, maxMessages: Int) {
        viewModelScope.launch {
            messageRepository.setConversationRetention(conversationKey, hours, maxMessages)
            val prefs = preferencesRepository.preferencesFlow.first()
            messageRepository.applyRetentionRulesToConversation(
                conversationKey = conversationKey,
                personalHours = prefs.effectivePersonalRetentionHours,
                groupHours = prefs.effectiveGroupRetentionHours,
                worksHours = prefs.effectiveWorksRetentionHours,
                personalMax = prefs.effectivePersonalMaxMessages,
                groupMax = prefs.effectiveGroupMaxMessages,
                worksMax = prefs.effectiveWorksMaxMessages,
            )
        }
    }

    /**
     * 設定單一對話專屬的則數上限；[count] 為 -1 表示跟隨分類／全域設定。
     */
    fun setConversationMaxRetainedMessages(conversationKey: String, count: Int) {
        viewModelScope.launch {
            messageRepository.setConversationMaxRetainedMessages(conversationKey, count)
            val prefs = preferencesRepository.preferencesFlow.first()
            messageRepository.applyRetentionRulesToConversation(
                conversationKey = conversationKey,
                personalHours = prefs.effectivePersonalRetentionHours,
                groupHours = prefs.effectiveGroupRetentionHours,
                worksHours = prefs.effectiveWorksRetentionHours,
                personalMax = prefs.effectivePersonalMaxMessages,
                groupMax = prefs.effectiveGroupMaxMessages,
                worksMax = prefs.effectiveWorksMaxMessages,
            )
        }
    }

    /**
     * 設定個別類別的則數上限；[count] 為 -1 表示跟隨「全部」。
     * 調降時立即淘汰該類別超出上限的最舊訊息。
     */
    fun setMaxRetainedMessagesFor(scope: com.example.data.RetentionScope, count: Int) {
        viewModelScope.launch {
            preferencesRepository.setMaxRetainedMessagesFor(scope, count)
            val prefs = preferencesRepository.preferencesFlow.first()
            messageRepository.applyRetentionRules(
                personalHours = prefs.effectivePersonalRetentionHours,
                groupHours = prefs.effectiveGroupRetentionHours,
                worksHours = prefs.effectiveWorksRetentionHours,
                personalMax = prefs.effectivePersonalMaxMessages,
                groupMax = prefs.effectiveGroupMaxMessages,
                worksMax = prefs.effectiveWorksMaxMessages,
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    /**
     * 標記首次安裝導覽已完成，之後不再自動顯示。
     *
     * 使用 [NonCancellable]：即使使用者按完「我知道了」就立刻關閉 App、
     * ViewModel 被清除，這次寫入仍會完成，避免下次啟動又跳出導覽。
     */
    fun completeOnboarding() {
        viewModelScope.launch(NonCancellable) {
            preferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun purgeExpiredNow() {
        purgeExpiredMessagesFromPrefs()
    }

    fun openExternalChat(
        context: Context,
        conversationKey: String,
        source: AppSource,
        packageName: String,
    ): LaunchChatResult {
        markConversationRead(conversationKey)
        return ConversationLauncher.openConversation(
            context = context,
            pendingIntentStore = app.pendingIntentStore,
            conversationKey = conversationKey,
            source = source,
            preferredPackageName = packageName,
        )
    }

    fun setCaptureLineEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCaptureLineEnabled(enabled) }
    }

    fun setCaptureLineWorksEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCaptureLineWorksEnabled(enabled) }
    }

    fun setCaptureGroupsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCaptureGroupsEnabled(enabled) }
    }

    fun setShowStackedNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowStackedNotificationEnabled(enabled) }
    }

    fun setQuietPreviewEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setQuietPreviewEnabled(enabled) }
    }

    fun setOpenPreviewNotificationInApp(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setOpenPreviewNotificationInApp(enabled)
        }
    }

    fun setKeepOriginalNotification(keep: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setKeepOriginalNotification(keep)
            // 關閉「保留原始通知」時，若已啟用「替換」，需立即清除通知列中
            // 殘留的 LINE / LINE WORKS 原版通知，否則使用者仍會看到原版通知。
            val prefs = preferencesRepository.preferencesFlow.first()
            MessageNotificationListenerService.applyOriginalNotificationPolicy(
                keepOriginal = prefs.keepOriginalNotification,
                replaceOriginal = prefs.replaceOriginalNotification,
            )
        }
    }

    fun setReplaceOriginalNotification(replace: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setReplaceOriginalNotification(replace)
            if (replace) {
                preferencesRepository.setShowStackedNotificationEnabled(true)
            }
            // 啟用「替換原始通知」時，立即移除通知列中殘留的原版通知。
            val prefs = preferencesRepository.preferencesFlow.first()
            MessageNotificationListenerService.applyOriginalNotificationPolicy(
                keepOriginal = prefs.keepOriginalNotification,
                replaceOriginal = prefs.replaceOriginalNotification,
            )
        }
    }

    fun setReplaceWithSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setReplaceWithSoundEnabled(enabled) }
    }

    fun setReplaceSoundMode(mode: ReplaceSoundMode) {
        viewModelScope.launch {
            preferencesRepository.setReplaceSoundMode(mode)
            if (mode == ReplaceSoundMode.FOLLOW_ORIGINAL_APP) {
                MessageNotificationListenerService.refreshActiveNotificationSounds()
            }
            val prefs = preferencesRepository.preferencesFlow.first()
            previewNotificationManager.ensureChannels(
                lineAlertSoundUri = previewNotificationManager.resolveAlertSoundUri(AppSource.LINE, prefs),
                worksAlertSoundUri = previewNotificationManager.resolveAlertSoundUri(AppSource.LINE_WORKS, prefs),
            )
        }
    }

    fun setCustomSystemSoundUri(uri: String?) {
        viewModelScope.launch {
            preferencesRepository.setCustomSystemSoundUri(uri)
            val prefs = preferencesRepository.preferencesFlow.first()
            previewNotificationManager.ensureChannels(
                lineAlertSoundUri = previewNotificationManager.resolveAlertSoundUri(AppSource.LINE, prefs),
                worksAlertSoundUri = previewNotificationManager.resolveAlertSoundUri(AppSource.LINE_WORKS, prefs),
            )
        }
    }

    fun refreshCapturedAppSounds() {
        MessageNotificationListenerService.refreshActiveNotificationSounds()
    }

    fun setConversationEnhancedEnabled(
        conversationKey: String,
        senderName: String,
        source: AppSource,
        isGroupChat: Boolean,
        enabled: Boolean,
    ) {
        viewModelScope.launch {
            messageRepository.setEnhancedNotificationEnabled(
                conversationKey = conversationKey,
                senderName = senderName,
                source = source,
                isGroupChat = isGroupChat,
                enabled = enabled,
            )
            if (!enabled) {
                previewNotificationManager.cancelConversationPreview(conversationKey)
                bubbleController.dismissBubble(conversationKey)
            }
        }
    }

    fun setMasterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setMasterEnabled(enabled)
            if (!enabled) {
                previewNotificationManager.cancelAllPreviews()
                bubbleController.dismissAllBubbles()
            }
        }
    }

    private suspend fun isMasterEnabled(): Boolean =
        preferencesRepository.preferencesFlow.first().masterEnabled

    fun setBubbleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBubbleEnabled(enabled)
            if (!enabled) bubbleController.dismissAllBubbles()
        }
    }

    fun setBubbleShowMessageContent(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBubbleShowMessageContent(enabled) }
    }

    fun setBubbleRecentMessageCount(count: Int) {
        viewModelScope.launch { preferencesRepository.setBubbleRecentMessageCount(count) }
    }

    fun setBubbleMessageAutoHideSeconds(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setBubbleMessageAutoHideSeconds(seconds) }
    }

    fun setBubbleSizeDp(sizeDp: Int) {
        viewModelScope.launch { preferencesRepository.setBubbleSizeDp(sizeDp) }
    }

    fun setBubbleOpacityPercent(percent: Int) {
        viewModelScope.launch { preferencesRepository.setBubbleOpacityPercent(percent) }
    }

    fun setBubbleFadeAfterSeconds(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setBubbleFadeAfterSeconds(seconds) }
    }

    fun setBubbleFadedOpacityPercent(percent: Int) {
        viewModelScope.launch { preferencesRepository.setBubbleFadedOpacityPercent(percent) }
    }

    fun setBubbleEdgeDockEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBubbleEdgeDockEnabled(enabled) }
    }

    fun setBubbleEdgeDockIdleSeconds(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setBubbleEdgeDockIdleSeconds(seconds) }
    }

    fun setBubbleDockedOpacityPercent(percent: Int) {
        viewModelScope.launch { preferencesRepository.setBubbleDockedOpacityPercent(percent) }
    }

    fun setBubbleDockedSizeDp(sizeDp: Int) {
        viewModelScope.launch { preferencesRepository.setBubbleDockedSizeDp(sizeDp) }
    }

    fun setBubbleAutoHideSeconds(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setBubbleAutoHideSeconds(seconds) }
    }

    fun setBubbleSeparatePerSender(separate: Boolean) {
        viewModelScope.launch { preferencesRepository.setBubbleSeparatePerSender(separate) }
    }

    fun setBubbleTapAction(action: BubbleSwipeAction) {
        viewModelScope.launch { preferencesRepository.setBubbleTapAction(action) }
    }

    fun setBubbleSwipeAction(direction: SwipeDirection, action: BubbleSwipeAction) {
        viewModelScope.launch { preferencesRepository.setBubbleSwipeAction(direction, action) }
    }

    fun handleInAppBubbleDrag(conversationKey: String, offsetXDp: Float, offsetYDp: Float) {
        bubbleController.handleInAppDrag(conversationKey, offsetXDp, offsetYDp)
    }

    fun commitInAppBubblePosition(conversationKey: String, offsetXDp: Float, offsetYDp: Float) {
        bubbleController.commitInAppPosition(conversationKey, offsetXDp, offsetYDp)
    }

    fun handleInAppBubbleEdgeDock(conversationKey: String, dockRight: Boolean) {
        bubbleController.handleInAppEdgeDock(conversationKey, dockRight)
    }

    fun handleInAppBubbleUndock(conversationKey: String) {
        bubbleController.handleInAppUndock(conversationKey)
    }

    fun handleInAppBubbleSwipe(direction: SwipeDirection, action: BubbleSwipeAction, state: ActiveBubbleState) {
        bubbleController.handleInAppSwipe(direction, action, state)
    }

    fun handleInAppBubbleTap(state: ActiveBubbleState) {
        bubbleController.handleInAppTap(state)
    }

    /**
     * 點擊氣泡的訊息框文字 → 進入該 App 的訊息記錄介面。
     */
    fun handleInAppBubbleMessageTextTap(state: ActiveBubbleState) {
        bubbleController.handleInAppMessageTextTap(state)
    }

    fun dismissInAppBubble(conversationKey: String) {
        bubbleController.dismissBubble(conversationKey)
    }

    fun consumeBubbleFeedback() {
        bubbleController.consumeFeedback()
    }

    fun triggerLineTestBurst() {
        viewModelScope.launch {
            if (!isMasterEnabled()) return@launch
            testMessageSimulator.sendStationSampleBurst(triggerBubble = true)
        }
    }

    fun triggerLineWorksTestBurst() {
        viewModelScope.launch {
            if (!isMasterEnabled()) return@launch
            testMessageSimulator.sendLineWorksSampleBurst(triggerBubble = true)
        }
    }

    fun triggerBothTestBursts() {
        viewModelScope.launch {
            if (!isMasterEnabled()) return@launch
            testMessageSimulator.sendMultiSenderBubbleTest()
        }
    }

    fun triggerBubbleTestPopup() {
        viewModelScope.launch {
            if (!isMasterEnabled()) return@launch
            testMessageSimulator.sendStationSampleBurst(triggerBubble = true)
        }
    }

    fun triggerMultiSenderBubbleTest() {
        viewModelScope.launch {
            if (!isMasterEnabled()) return@launch
            testMessageSimulator.sendMultiSenderBubbleTest()
        }
    }

    private fun readPermissionStatus(context: Context): PermissionStatus {
        return PermissionStatus(
            notificationListenerGranted = MessageNotificationListenerService.isNotificationAccessGranted(context),
            postNotificationsGranted = previewNotificationManager.hasPostNotificationPermission(),
            overlayPermissionGranted = Settings.canDrawOverlays(context),
            isLineInstalled = ConversationLauncher.isSourceInstalled(context, AppSource.LINE),
            isLineWorksInstalled = ConversationLauncher.isSourceInstalled(context, AppSource.LINE_WORKS),
        )
    }

    private data class FilterParams(
        val preferences: UserPreferences,
        val filter: SourceFilter,
        val searchQuery: String,
        val permissions: PermissionStatus,
        val sessionUnreadIds: Set<Long>,
        val avatarVersion: Long,
    )

    companion object {
        fun resolveEffectiveFilter(
            selected: SourceFilter,
            showLineItem: Boolean,
            showWorksItem: Boolean,
            showGroupsItem: Boolean,
        ): SourceFilter = when {
            selected == SourceFilter.LINE && !showLineItem -> SourceFilter.ALL
            selected == SourceFilter.LINE_WORKS && !showWorksItem -> SourceFilter.ALL
            selected == SourceFilter.GROUPS && !showGroupsItem -> SourceFilter.ALL
            else -> selected
        }

        fun filterConversationsByTab(
            summaries: List<ConversationSummary>,
            filter: SourceFilter,
        ): List<ConversationSummary> = when (filter) {
            SourceFilter.ALL -> summaries
            SourceFilter.LINE -> summaries.filter { it.source == AppSource.LINE && !it.isGroupChat }
            SourceFilter.LINE_WORKS -> summaries.filter { it.source == AppSource.LINE_WORKS && !it.isGroupChat }
            SourceFilter.GROUPS -> summaries.filter { it.isGroupChat }
        }
    }
}

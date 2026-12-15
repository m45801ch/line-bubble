package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "line_preview_settings")

enum class ReplaceSoundMode {
    SYSTEM_SOUND,
    FOLLOW_ORIGINAL_APP;

    companion object {
        fun fromName(name: String?): ReplaceSoundMode {
            return entries.firstOrNull { it.name == name } ?: SYSTEM_SOUND
        }
    }
}

/**
 * App 主題模式。
 *
 * - [SYSTEM]：跟隨系統的深色模式設定（Android「設定 → 顯示 → 深色模式」）。
 * - [LIGHT]：固定使用淺色主題，不受系統設定影響。
 * - [DARK]：固定使用深色主題，不受系統設定影響。
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromName(name: String?): ThemeMode {
            return entries.firstOrNull { it.name == name } ?: SYSTEM
        }
    }
}

/** 歷史訊息保留時長的設定範圍。 */
enum class RetentionScope(val displayName: String) {
    /** LINE 一對一聊天。 */
    PERSONAL("個人"),

    /** LINE 群組聊天。 */
    GROUP("群組"),

    /** LINE WORKS（個人與群組共用同一個設定）。 */
    WORKS("LINE WORKS"),
}

data class UserPreferences(    val masterEnabled: Boolean = true,
    val captureLineEnabled: Boolean = true,
    val captureLineWorksEnabled: Boolean = true,
    val captureGroupsEnabled: Boolean = true,
    val showStackedNotificationEnabled: Boolean = true,
    val quietPreviewEnabled: Boolean = true,
    val openPreviewNotificationInApp: Boolean = true,
    val keepOriginalNotification: Boolean = true,
    val replaceOriginalNotification: Boolean = false,
    val replaceWithSoundEnabled: Boolean = true,
    val replaceSoundMode: ReplaceSoundMode = ReplaceSoundMode.SYSTEM_SOUND,
    val customSystemSoundUri: String? = null,
    val capturedLineSoundUri: String? = null,
    val capturedWorksSoundUri: String? = null,
    val historyRetentionHours: Int = 0,
    /** 個人（LINE 一對一）保留時長；-1 表示跟隨「全部」。 */
    val retentionPersonalHours: Int = RETENTION_FOLLOW_GLOBAL,
    /** 群組（LINE 群組）保留時長；-1 表示跟隨「全部」。 */
    val retentionGroupHours: Int = RETENTION_FOLLOW_GLOBAL,
    /** LINE WORKS（個人＋群組）保留時長；-1 表示跟隨「全部」。 */
    val retentionWorksHours: Int = RETENTION_FOLLOW_GLOBAL,
    /** 本機最多保留的訊息則數；超過時自動淘汰最舊的訊息。 */
    val maxRetainedMessages: Int = DEFAULT_MAX_RETAINED_MESSAGES,
    /** 個人（LINE 一對一）則數上限；-1 表示跟隨「全部」。 */
    val maxRetainedPersonalMessages: Int = RETENTION_FOLLOW_GLOBAL,
    /** 群組（LINE 群組）則數上限；-1 表示跟隨「全部」。 */
    val maxRetainedGroupMessages: Int = RETENTION_FOLLOW_GLOBAL,
    /** LINE WORKS 則數上限；-1 表示跟隨「全部」。 */
    val maxRetainedWorksMessages: Int = RETENTION_FOLLOW_GLOBAL,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,    val onboardingCompleted: Boolean = false,
    val bubble: BubblePreferences = BubblePreferences(),
) {
    /** 個人聊天實際生效的保留時長（小時，0 = 不限）。 */
    val effectivePersonalRetentionHours: Int
        get() = retentionPersonalHours.takeIf { it >= 0 } ?: historyRetentionHours

    /** 群組聊天實際生效的保留時長（小時，0 = 不限）。 */
    val effectiveGroupRetentionHours: Int
        get() = retentionGroupHours.takeIf { it >= 0 } ?: historyRetentionHours

    /** LINE WORKS 實際生效的保留時長（小時，0 = 不限）。 */
    val effectiveWorksRetentionHours: Int
        get() = retentionWorksHours.takeIf { it >= 0 } ?: historyRetentionHours

    /** 是否三個類別都跟隨「全部」設定。 */
    val allRetentionFollowGlobal: Boolean
        get() = retentionPersonalHours < 0 && retentionGroupHours < 0 && retentionWorksHours < 0

    /** 個人聊天實際生效的則數上限。 */
    val effectivePersonalMaxMessages: Int
        get() = maxRetainedPersonalMessages.takeIf { it >= 0 } ?: maxRetainedMessages

    /** 群組聊天實際生效的則數上限。 */
    val effectiveGroupMaxMessages: Int
        get() = maxRetainedGroupMessages.takeIf { it >= 0 } ?: maxRetainedMessages

    /** LINE WORKS 實際生效的則數上限。 */
    val effectiveWorksMaxMessages: Int
        get() = maxRetainedWorksMessages.takeIf { it >= 0 } ?: maxRetainedMessages

    companion object {
        /** 表示「跟隨全部設定」。 */
        const val RETENTION_FOLLOW_GLOBAL = -1

        /** 預設最多保留的訊息則數（與舊版行為一致）。 */
        const val DEFAULT_MAX_RETAINED_MESSAGES = 300

        /** 可設定的訊息則數範圍。 */
        const val MIN_MAX_RETAINED_MESSAGES = 50
        const val MAX_MAX_RETAINED_MESSAGES = 5000
    }
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val MASTER_ENABLED = booleanPreferencesKey("master_enabled")
        val CAPTURE_LINE = booleanPreferencesKey("capture_line_enabled")
        val CAPTURE_LINE_WORKS = booleanPreferencesKey("capture_line_works_enabled")
        val CAPTURE_GROUPS = booleanPreferencesKey("capture_groups_enabled")
        val SHOW_STACKED_NOTIFICATION = booleanPreferencesKey("show_stacked_notification_enabled")
        val QUIET_PREVIEW = booleanPreferencesKey("quiet_preview_enabled")
        val OPEN_PREVIEW_NOTIFICATION_IN_APP =
            booleanPreferencesKey("open_preview_notification_in_app")
        val KEEP_ORIGINAL_NOTIFICATION = booleanPreferencesKey("keep_original_notification")
        val REPLACE_ORIGINAL_NOTIFICATION = booleanPreferencesKey("replace_original_notification")
        val REPLACE_WITH_SOUND = booleanPreferencesKey("replace_with_sound_enabled")
        val REPLACE_SOUND_MODE = stringPreferencesKey("replace_sound_mode")
        val CUSTOM_SYSTEM_SOUND_URI = stringPreferencesKey("custom_system_sound_uri")
        val CAPTURED_LINE_SOUND_URI = stringPreferencesKey("captured_line_sound_uri")
        val CAPTURED_WORKS_SOUND_URI = stringPreferencesKey("captured_works_sound_uri")
        val HISTORY_RETENTION_HOURS = intPreferencesKey("history_retention_hours")
        val RETENTION_PERSONAL_HOURS = intPreferencesKey("retention_personal_hours")
        val RETENTION_GROUP_HOURS = intPreferencesKey("retention_group_hours")
        val RETENTION_WORKS_HOURS = intPreferencesKey("retention_works_hours")
        val MAX_RETAINED_MESSAGES = intPreferencesKey("max_retained_messages")
        val MAX_RETAINED_PERSONAL_MESSAGES = intPreferencesKey("max_retained_personal_messages")
        val MAX_RETAINED_GROUP_MESSAGES = intPreferencesKey("max_retained_group_messages")
        val MAX_RETAINED_WORKS_MESSAGES = intPreferencesKey("max_retained_works_messages")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")

        val BUBBLE_ENABLED = booleanPreferencesKey("bubble_enabled")
        val BUBBLE_SHOW_MESSAGE = booleanPreferencesKey("bubble_show_message")
        val BUBBLE_MESSAGE_AUTO_HIDE_SECONDS = intPreferencesKey("bubble_message_auto_hide_seconds")
        val BUBBLE_SIZE_DP = intPreferencesKey("bubble_size_dp")
        val BUBBLE_OPACITY_PERCENT = intPreferencesKey("bubble_opacity_percent")
        val BUBBLE_FADE_AFTER_SECONDS = intPreferencesKey("bubble_fade_after_seconds")
        val BUBBLE_FADED_OPACITY_PERCENT = intPreferencesKey("bubble_faded_opacity_percent")
        val BUBBLE_EDGE_DOCK_ENABLED = booleanPreferencesKey("bubble_edge_dock_enabled")
        val BUBBLE_EDGE_DOCK_IDLE_SECONDS = intPreferencesKey("bubble_edge_dock_idle_seconds")
        val BUBBLE_DOCKED_OPACITY_PERCENT = intPreferencesKey("bubble_docked_opacity_percent")
        val BUBBLE_DOCKED_SIZE_DP = intPreferencesKey("bubble_docked_size_dp")
        val BUBBLE_AUTO_HIDE_SECONDS = intPreferencesKey("bubble_auto_hide_seconds")
        val BUBBLE_SEPARATE_PER_SENDER = booleanPreferencesKey("bubble_separate_per_sender")
        val BUBBLE_TAP_ACTION = stringPreferencesKey("bubble_tap_action")
        val BUBBLE_SWIPE_UP = stringPreferencesKey("bubble_swipe_up")
        val BUBBLE_SWIPE_DOWN = stringPreferencesKey("bubble_swipe_down")
        val BUBBLE_SWIPE_LEFT = stringPreferencesKey("bubble_swipe_left")
        val BUBBLE_SWIPE_RIGHT = stringPreferencesKey("bubble_swipe_right")
        val BUBBLE_LAST_POS_X_DP = floatPreferencesKey("bubble_last_pos_x_dp")
        val BUBBLE_LAST_POS_Y_DP = floatPreferencesKey("bubble_last_pos_y_dp")
        val BUBBLE_HIDE_IN_LANDSCAPE = booleanPreferencesKey("bubble_hide_in_landscape")
        val BUBBLE_EXCLUDED_PACKAGES = stringSetPreferencesKey("bubble_excluded_packages")
        val BUBBLE_DISMISS_ON_NOTIFICATION_REMOVED =
            booleanPreferencesKey("bubble_dismiss_on_notification_removed")
        val BUBBLE_RECENT_MESSAGE_COUNT = intPreferencesKey("bubble_recent_message_count")
    }

    val preferencesFlow: Flow<UserPreferences> = context.settingsDataStore.data.map { prefs ->
        val storedIdle = prefs[Keys.BUBBLE_EDGE_DOCK_IDLE_SECONDS]
        val edgeDockEnabled = prefs[Keys.BUBBLE_EDGE_DOCK_ENABLED] ?: true
        val edgeDockIdleSeconds = (storedIdle ?: 6).coerceIn(0, BubblePreferences.MAX_TIMER_SECONDS)

        val replaceOriginal = prefs[Keys.REPLACE_ORIGINAL_NOTIFICATION] ?: false
        val keepOriginal = prefs[Keys.KEEP_ORIGINAL_NOTIFICATION] ?: !replaceOriginal

        UserPreferences(
            masterEnabled = prefs[Keys.MASTER_ENABLED] ?: true,
            captureLineEnabled = prefs[Keys.CAPTURE_LINE] ?: true,
            captureLineWorksEnabled = prefs[Keys.CAPTURE_LINE_WORKS] ?: true,
            captureGroupsEnabled = prefs[Keys.CAPTURE_GROUPS] ?: true,
            showStackedNotificationEnabled = prefs[Keys.SHOW_STACKED_NOTIFICATION] ?: true,
            quietPreviewEnabled = prefs[Keys.QUIET_PREVIEW] ?: true,
            openPreviewNotificationInApp =
                prefs[Keys.OPEN_PREVIEW_NOTIFICATION_IN_APP] ?: true,
            keepOriginalNotification = keepOriginal,
            replaceOriginalNotification = replaceOriginal,
            replaceWithSoundEnabled = prefs[Keys.REPLACE_WITH_SOUND] ?: true,
            replaceSoundMode = ReplaceSoundMode.fromName(prefs[Keys.REPLACE_SOUND_MODE]),
            customSystemSoundUri = prefs[Keys.CUSTOM_SYSTEM_SOUND_URI]?.takeIf { it.isNotBlank() },
            capturedLineSoundUri = prefs[Keys.CAPTURED_LINE_SOUND_URI]?.takeIf { it.isNotBlank() },
            capturedWorksSoundUri = prefs[Keys.CAPTURED_WORKS_SOUND_URI]?.takeIf { it.isNotBlank() },
            historyRetentionHours = (prefs[Keys.HISTORY_RETENTION_HOURS] ?: 0).coerceIn(0, 8760),
            retentionPersonalHours = (prefs[Keys.RETENTION_PERSONAL_HOURS] ?: UserPreferences.RETENTION_FOLLOW_GLOBAL)
                .coerceIn(UserPreferences.RETENTION_FOLLOW_GLOBAL, 8760),
            retentionGroupHours = (prefs[Keys.RETENTION_GROUP_HOURS] ?: UserPreferences.RETENTION_FOLLOW_GLOBAL)
                .coerceIn(UserPreferences.RETENTION_FOLLOW_GLOBAL, 8760),
            retentionWorksHours = (prefs[Keys.RETENTION_WORKS_HOURS] ?: UserPreferences.RETENTION_FOLLOW_GLOBAL)
                .coerceIn(UserPreferences.RETENTION_FOLLOW_GLOBAL, 8760),
            maxRetainedMessages = (prefs[Keys.MAX_RETAINED_MESSAGES]
                ?: UserPreferences.DEFAULT_MAX_RETAINED_MESSAGES)
                .coerceIn(
                    UserPreferences.MIN_MAX_RETAINED_MESSAGES,
                    UserPreferences.MAX_MAX_RETAINED_MESSAGES,
                ),
            maxRetainedPersonalMessages = (prefs[Keys.MAX_RETAINED_PERSONAL_MESSAGES]
                ?: UserPreferences.RETENTION_FOLLOW_GLOBAL)
                .let {
                    if (it < 0) UserPreferences.RETENTION_FOLLOW_GLOBAL
                    else it.coerceIn(
                        UserPreferences.MIN_MAX_RETAINED_MESSAGES,
                        UserPreferences.MAX_MAX_RETAINED_MESSAGES,
                    )
                },
            maxRetainedGroupMessages = (prefs[Keys.MAX_RETAINED_GROUP_MESSAGES]
                ?: UserPreferences.RETENTION_FOLLOW_GLOBAL)
                .let {
                    if (it < 0) UserPreferences.RETENTION_FOLLOW_GLOBAL
                    else it.coerceIn(
                        UserPreferences.MIN_MAX_RETAINED_MESSAGES,
                        UserPreferences.MAX_MAX_RETAINED_MESSAGES,
                    )
                },
            maxRetainedWorksMessages = (prefs[Keys.MAX_RETAINED_WORKS_MESSAGES]
                ?: UserPreferences.RETENTION_FOLLOW_GLOBAL)
                .let {
                    if (it < 0) UserPreferences.RETENTION_FOLLOW_GLOBAL
                    else it.coerceIn(
                        UserPreferences.MIN_MAX_RETAINED_MESSAGES,
                        UserPreferences.MAX_MAX_RETAINED_MESSAGES,
                    )
                },
            themeMode = ThemeMode.fromName(prefs[Keys.THEME_MODE]),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            bubble = BubblePreferences(
                bubbleEnabled = prefs[Keys.BUBBLE_ENABLED] ?: true,
                showMessageContent = prefs[Keys.BUBBLE_SHOW_MESSAGE] ?: true,
                messageAutoHideSeconds = (prefs[Keys.BUBBLE_MESSAGE_AUTO_HIDE_SECONDS] ?: 0).coerceIn(0, BubblePreferences.MAX_TIMER_SECONDS),
                bubbleSizeDp = (prefs[Keys.BUBBLE_SIZE_DP] ?: 60).coerceIn(44, 88),
                bubbleOpacityPercent = (prefs[Keys.BUBBLE_OPACITY_PERCENT] ?: 95).coerceIn(20, 100),
                fadeAfterSeconds = (prefs[Keys.BUBBLE_FADE_AFTER_SECONDS] ?: 4).coerceIn(0, BubblePreferences.MAX_TIMER_SECONDS),
                fadedOpacityPercent = (prefs[Keys.BUBBLE_FADED_OPACITY_PERCENT] ?: 35).coerceIn(10, 85),
                edgeDockEnabled = edgeDockEnabled,
                edgeDockIdleSeconds = edgeDockIdleSeconds,
                dockedOpacityPercent = (prefs[Keys.BUBBLE_DOCKED_OPACITY_PERCENT] ?: 75).coerceIn(15, 100),
                dockedSizeDp = (prefs[Keys.BUBBLE_DOCKED_SIZE_DP] ?: 48).coerceIn(32, 80),
                autoHideSeconds = (prefs[Keys.BUBBLE_AUTO_HIDE_SECONDS] ?: 0).coerceIn(0, BubblePreferences.MAX_TIMER_SECONDS),
                separateBubblesPerSender = prefs[Keys.BUBBLE_SEPARATE_PER_SENDER] ?: true,
                tapAction = BubbleSwipeAction.fromName(prefs[Keys.BUBBLE_TAP_ACTION], BubbleSwipeAction.OPEN_CHAT),
                swipeUpAction = BubbleSwipeAction.fromName(prefs[Keys.BUBBLE_SWIPE_UP], BubbleSwipeAction.CLOSE_BUBBLE),
                swipeDownAction = BubbleSwipeAction.fromName(prefs[Keys.BUBBLE_SWIPE_DOWN], BubbleSwipeAction.OPEN_PREVIEW_APP),
                swipeLeftAction = BubbleSwipeAction.fromName(prefs[Keys.BUBBLE_SWIPE_LEFT], BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW),
                swipeRightAction = BubbleSwipeAction.fromName(prefs[Keys.BUBBLE_SWIPE_RIGHT], BubbleSwipeAction.MARK_READ_AND_DISMISS),
                lastPositionXDp = prefs[Keys.BUBBLE_LAST_POS_X_DP],
                lastPositionYDp = prefs[Keys.BUBBLE_LAST_POS_Y_DP],
                hideInLandscape = prefs[Keys.BUBBLE_HIDE_IN_LANDSCAPE] ?: true,
                excludedPackages = prefs[Keys.BUBBLE_EXCLUDED_PACKAGES] ?: emptySet(),
                dismissBubbleWhenNotificationRemoved =
                    prefs[Keys.BUBBLE_DISMISS_ON_NOTIFICATION_REMOVED] ?: true,
                recentMessageCount = (prefs[Keys.BUBBLE_RECENT_MESSAGE_COUNT]
                    ?: BubblePreferences.DEFAULT_RECENT_MESSAGE_COUNT)
                    .coerceIn(
                        BubblePreferences.MIN_RECENT_MESSAGE_COUNT,
                        BubblePreferences.MAX_RECENT_MESSAGE_COUNT,
                    ),
            ),
        )
    }

    suspend fun setMasterEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.MASTER_ENABLED] = enabled }
    }

    suspend fun setCaptureLineEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CAPTURE_LINE] = enabled }
    }

    suspend fun setCaptureLineWorksEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CAPTURE_LINE_WORKS] = enabled }
    }

    suspend fun setCaptureGroupsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CAPTURE_GROUPS] = enabled }
    }

    suspend fun setShowStackedNotificationEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_STACKED_NOTIFICATION] = enabled }
    }

    suspend fun setQuietPreviewEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.QUIET_PREVIEW] = enabled }
    }

    suspend fun setOpenPreviewNotificationInApp(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.OPEN_PREVIEW_NOTIFICATION_IN_APP] = enabled
        }
    }

    suspend fun setKeepOriginalNotification(keep: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEEP_ORIGINAL_NOTIFICATION] = keep }
    }

    suspend fun setReplaceOriginalNotification(replace: Boolean) {
        context.settingsDataStore.edit { it[Keys.REPLACE_ORIGINAL_NOTIFICATION] = replace }
    }

    suspend fun setReplaceWithSoundEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.REPLACE_WITH_SOUND] = enabled }
    }

    suspend fun setReplaceSoundMode(mode: ReplaceSoundMode) {
        context.settingsDataStore.edit { it[Keys.REPLACE_SOUND_MODE] = mode.name }
    }

    suspend fun setCustomSystemSoundUri(uri: String?) {
        context.settingsDataStore.edit { prefs ->
            val clean = uri?.trim()?.takeIf { it.isNotEmpty() }
            if (clean == null) {
                prefs.remove(Keys.CUSTOM_SYSTEM_SOUND_URI)
            } else {
                prefs[Keys.CUSTOM_SYSTEM_SOUND_URI] = clean
            }
        }
    }

    suspend fun setCapturedOriginalSoundUri(source: AppSource, uri: String?) {
        val clean = uri?.trim()?.takeIf { it.isNotEmpty() } ?: return
        context.settingsDataStore.edit { prefs ->
            when (source) {
                AppSource.LINE -> prefs[Keys.CAPTURED_LINE_SOUND_URI] = clean
                AppSource.LINE_WORKS -> prefs[Keys.CAPTURED_WORKS_SOUND_URI] = clean
            }
        }
    }

    suspend fun setHistoryRetentionHours(hours: Int) {
        context.settingsDataStore.edit { it[Keys.HISTORY_RETENTION_HOURS] = hours.coerceIn(0, 8760) }
    }

    /**
     * 設定「全部一起」的保留時長。
     *
     * 只更新全域值；個別類別若已自行設定（覆寫），維持原設定不動。
     */
    suspend fun setAllRetentionHours(hours: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.HISTORY_RETENTION_HOURS] = hours.coerceIn(0, 8760)
        }
    }

    /** 設定最多保留的訊息則數（超過時自動淘汰最舊的訊息）。 */
    suspend fun setMaxRetainedMessages(count: Int) {
        val safe = count.coerceIn(
            UserPreferences.MIN_MAX_RETAINED_MESSAGES,
            UserPreferences.MAX_MAX_RETAINED_MESSAGES,
        )
        context.settingsDataStore.edit { it[Keys.MAX_RETAINED_MESSAGES] = safe }
    }

    /** 設定個別類別的則數上限；[count] 為 -1 表示跟隨「全部」。 */
    suspend fun setMaxRetainedMessagesFor(scope: RetentionScope, count: Int) {
        val safe = if (count < 0) {
            UserPreferences.RETENTION_FOLLOW_GLOBAL
        } else {
            count.coerceIn(
                UserPreferences.MIN_MAX_RETAINED_MESSAGES,
                UserPreferences.MAX_MAX_RETAINED_MESSAGES,
            )
        }
        context.settingsDataStore.edit { prefs ->
            when (scope) {
                RetentionScope.PERSONAL -> prefs[Keys.MAX_RETAINED_PERSONAL_MESSAGES] = safe
                RetentionScope.GROUP -> prefs[Keys.MAX_RETAINED_GROUP_MESSAGES] = safe
                RetentionScope.WORKS -> prefs[Keys.MAX_RETAINED_WORKS_MESSAGES] = safe
            }
        }
    }

    /** 設定個別類別的保留時長；[hours] 為 -1 表示跟隨「全部」。 */
    suspend fun setRetentionHoursFor(scope: RetentionScope, hours: Int) {
        val safe = hours.coerceIn(UserPreferences.RETENTION_FOLLOW_GLOBAL, 8760)
        context.settingsDataStore.edit { prefs ->
            when (scope) {
                RetentionScope.PERSONAL -> prefs[Keys.RETENTION_PERSONAL_HOURS] = safe
                RetentionScope.GROUP -> prefs[Keys.RETENTION_GROUP_HOURS] = safe
                RetentionScope.WORKS -> prefs[Keys.RETENTION_WORKS_HOURS] = safe
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setBubbleEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_ENABLED] = enabled }
    }

    suspend fun setBubbleShowMessageContent(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_SHOW_MESSAGE] = enabled }
    }

    suspend fun setBubbleRecentMessageCount(count: Int) {
        context.settingsDataStore.edit {
            it[Keys.BUBBLE_RECENT_MESSAGE_COUNT] = count.coerceIn(
                BubblePreferences.MIN_RECENT_MESSAGE_COUNT,
                BubblePreferences.MAX_RECENT_MESSAGE_COUNT,
            )
        }
    }

    suspend fun setBubbleMessageAutoHideSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_MESSAGE_AUTO_HIDE_SECONDS] = seconds.coerceIn(0, BubblePreferences.MAX_TIMER_SECONDS) }
    }

    suspend fun setBubbleSizeDp(sizeDp: Int) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_SIZE_DP] = sizeDp.coerceIn(44, 88) }
    }

    suspend fun setBubbleOpacityPercent(percent: Int) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_OPACITY_PERCENT] = percent.coerceIn(20, 100) }
    }

    suspend fun setBubbleFadeAfterSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_FADE_AFTER_SECONDS] = seconds.coerceIn(0, BubblePreferences.MAX_TIMER_SECONDS) }
    }

    suspend fun setBubbleFadedOpacityPercent(percent: Int) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_FADED_OPACITY_PERCENT] = percent.coerceIn(10, 85) }
    }

    suspend fun setBubbleEdgeDockEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_EDGE_DOCK_ENABLED] = enabled }
    }

    suspend fun setBubbleEdgeDockIdleSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_EDGE_DOCK_IDLE_SECONDS] = seconds.coerceIn(0, BubblePreferences.MAX_TIMER_SECONDS) }
    }

    suspend fun setBubbleDockedOpacityPercent(percent: Int) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_DOCKED_OPACITY_PERCENT] = percent.coerceIn(15, 100) }
    }

    suspend fun setBubbleDockedSizeDp(sizeDp: Int) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_DOCKED_SIZE_DP] = sizeDp.coerceIn(32, 80) }
    }

    suspend fun setBubbleAutoHideSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_AUTO_HIDE_SECONDS] = seconds.coerceIn(0, BubblePreferences.MAX_TIMER_SECONDS) }
    }

    suspend fun setBubbleSeparatePerSender(separate: Boolean) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_SEPARATE_PER_SENDER] = separate }
    }

    suspend fun setBubbleTapAction(action: BubbleSwipeAction) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_TAP_ACTION] = action.name }
    }

    suspend fun setBubbleSwipeAction(direction: SwipeDirection, action: BubbleSwipeAction) {
        context.settingsDataStore.edit { prefs ->
            when (direction) {
                SwipeDirection.UP -> prefs[Keys.BUBBLE_SWIPE_UP] = action.name
                SwipeDirection.DOWN -> prefs[Keys.BUBBLE_SWIPE_DOWN] = action.name
                SwipeDirection.LEFT -> prefs[Keys.BUBBLE_SWIPE_LEFT] = action.name
                SwipeDirection.RIGHT -> prefs[Keys.BUBBLE_SWIPE_RIGHT] = action.name
            }
        }
    }

    suspend fun setBubbleLastPositionDp(xDp: Float, yDp: Float) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.BUBBLE_LAST_POS_X_DP] = xDp.coerceAtLeast(0f)
            prefs[Keys.BUBBLE_LAST_POS_Y_DP] = yDp.coerceAtLeast(0f)
        }
    }

    /** 設定「橫屏時是否不顯示氣泡」。 */
    suspend fun setBubbleHideInLandscape(hide: Boolean) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_HIDE_IN_LANDSCAPE] = hide }
    }

    /** 設定不顯示氣泡的來源 App 套件集合。 */
    suspend fun setBubbleExcludedPackages(packages: Set<String>) {
        val cleaned = packages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        context.settingsDataStore.edit { it[Keys.BUBBLE_EXCLUDED_PACKAGES] = cleaned }
    }

    /** 設定「從通知欄移除訊息時，是否一併移除氣泡」。 */
    suspend fun setBubbleDismissOnNotificationRemoved(dismiss: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.BUBBLE_DISMISS_ON_NOTIFICATION_REMOVED] = dismiss
        }
    }
}

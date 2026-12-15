# 預覽通知點擊目標設定 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 新增「點擊預覽通知開啟本 App」設定，讓本 App 的預覽通知可依設定開啟本機對話詳情頁，或維持原本開啟原版 LINE 的行為。

**Architecture:** 在 DataStore 新增一個預設為 `true` 的布林偏好；設定頁新增開關；建立／更新預覽通知時把偏好傳入 `PreviewNotificationManager.postOrUpdatePreview()`，由 `resolveTapIntent()` 在「建立通知當下」決定 `contentIntent` 指向 `MainActivity` deep link 或已擷取的 LINE `PendingIntent`。

**Tech Stack:** Kotlin、Android Jetpack Compose、DataStore Preferences、Robolectric、JUnit4、Room（測試用 in-memory DB）。

## Global Constraints

- 此開關預設值必須為 `true`。
- 只影響本 App 建立的預覽通知；原版 LINE／LINE WORKS 通知行為不得改變。
- 不得新增 Activity、不得修改 `app/src/main/AndroidManifest.xml`。
- 不得加入 `setShowWhenLocked`、`turnScreenOn`、`setFullScreenIntent` 或任何繞過鎖定畫面的機制。
- 設定變更只影響之後建立或更新的預覽通知；不得主動重建目前顯示中的舊通知。
- 關閉開關且沒有已擷取的 LINE `PendingIntent` 時，仍 fallback 到本 App 的對話詳情頁。
- `PendingIntent` flags 維持 `PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE`。
- Intent flags 維持 `FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_CLEAR_TOP or FLAG_ACTIVITY_SINGLE_TOP`。
- 所有使用者可見文字使用繁體中文。
- 最終版本為 `versionName=0.9.11`、`versionCode=67`。

## Build Commands on Windows

專案只有 POSIX 的 `gradlew`，沒有 `gradlew.bat`。若 `.\gradlew` 無法執行，所有 Gradle 指令改用下列等價形式（Gradle 9.3.1 已快取在本機）：

```powershell
java -cp gradle\wrapper\gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain <tasks> --no-daemon
```

例如：

```powershell
java -cp gradle\wrapper\gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:testDebugUnitTest --tests "com.example.PreviewNotificationTapTargetTest" --no-daemon
```

---

## File Structure

| 檔案 | 責任 |
| --- | --- |
| `app/src/main/java/com/example/data/PreferencesRepository.kt` | 新增偏好欄位、DataStore key、讀取與寫入 |
| `app/src/main/java/com/example/ui/MainViewModel.kt` | 將 UI 切換事件寫入偏好 |
| `app/src/main/java/com/example/ui/screens/SettingsScreen.kt` | 新增設定列與回呼參數 |
| `app/src/main/java/com/example/MainActivity.kt` | 手機／平板兩個 `SettingsScreen` 呼叫點接線 |
| `app/src/main/java/com/example/service/PreviewNotificationManager.kt` | 依 `openInApp` 決定通知的 `contentIntent` |
| `app/src/main/java/com/example/service/MessageNotificationListenerService.kt` | 真實通知路徑傳入偏好 |
| `app/src/main/java/com/example/service/TestMessageSimulator.kt` | 測試訊息路徑傳入偏好 |
| `app/src/test/java/com/example/PreviewNotificationTapTargetTest.kt` | 偏好持久化與 `contentIntent` 目標的自動測試 |
| `app/src/test/java/com/example/ExampleRobolectricTest.kt` | 設定頁開關的 Compose 測試；既有 `SettingsScreen` 呼叫點補參數 |
| `CHANGELOG.md`、`version.properties` | 版本紀錄 |

---

### Task 1: 偏好資料與持久化

**Files:**
- Modify: `app/src/main/java/com/example/data/PreferencesRepository.kt:60-74`（`UserPreferences`）
- Modify: `app/src/main/java/com/example/data/PreferencesRepository.kt:134-145`（`Keys`）
- Modify: `app/src/main/java/com/example/data/PreferencesRepository.kt:195-205`（偏好讀取）
- Modify: `app/src/main/java/com/example/data/PreferencesRepository.kt:298-301`（setter 區塊）
- Test: `app/src/test/java/com/example/PreviewNotificationTapTargetTest.kt`（新建）

**Interfaces:**
- Produces:
  - `UserPreferences.openPreviewNotificationInApp: Boolean`（預設 `true`）
  - `PreferencesRepository.setOpenPreviewNotificationInApp(enabled: Boolean)`（`suspend`）

- [ ] **Step 1: 建立測試檔並寫入失敗測試**

建立 `app/src/test/java/com/example/PreviewNotificationTapTargetTest.kt`：

```kotlin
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
```

- [ ] **Step 2: 執行測試，確認失敗**

Run: `.\gradlew :app:testDebugUnitTest --tests "com.example.PreviewNotificationTapTargetTest" --no-daemon`

Windows 若無法直接執行 `gradlew`（專案沒有 `gradlew.bat`），改用：

```powershell
java -cp gradle\wrapper\gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:testDebugUnitTest --tests "com.example.PreviewNotificationTapTargetTest" --no-daemon
```

Expected: 編譯失敗，訊息含 `Unresolved reference: openPreviewNotificationInApp` 與 `Unresolved reference: setOpenPreviewNotificationInApp`。

- [ ] **Step 3: 新增偏好欄位、key、讀取與 setter**

在 `UserPreferences` 的 `quietPreviewEnabled` 之後新增：

```kotlin
    val openPreviewNotificationInApp: Boolean = true,
```

在 `Keys` 的 `QUIET_PREVIEW` 之後新增：

```kotlin
        val OPEN_PREVIEW_NOTIFICATION_IN_APP =
            booleanPreferencesKey("open_preview_notification_in_app")
```

在偏好讀取的 `quietPreviewEnabled = ...` 之後新增：

```kotlin
            openPreviewNotificationInApp =
                prefs[Keys.OPEN_PREVIEW_NOTIFICATION_IN_APP] ?: true,
```

在 `setQuietPreviewEnabled()` 之後新增：

```kotlin
    suspend fun setOpenPreviewNotificationInApp(enabled: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.OPEN_PREVIEW_NOTIFICATION_IN_APP] = enabled
        }
    }
```

- [ ] **Step 4: 執行測試，確認通過**

Run: `.\gradlew :app:testDebugUnitTest --tests "com.example.PreviewNotificationTapTargetTest" --no-daemon`

Expected: `BUILD SUCCESSFUL`，1 個測試通過。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/example/data/PreferencesRepository.kt app/src/test/java/com/example/PreviewNotificationTapTargetTest.kt
git commit -m "feat: add open preview notification in app preference"
```

---

### Task 2: 設定頁開關與 ViewModel／Activity 接線

**Files:**
- Modify: `app/src/main/java/com/example/ui/MainViewModel.kt:498-503`
- Modify: `app/src/main/java/com/example/ui/screens/SettingsScreen.kt:100-131`（參數）
- Modify: `app/src/main/java/com/example/ui/screens/SettingsScreen.kt:868-889`（新增設定列）
- Modify: `app/src/main/java/com/example/MainActivity.kt:686-710`（手機版呼叫點）
- Modify: `app/src/main/java/com/example/MainActivity.kt:885-910`（平板版呼叫點）
- Test: `app/src/test/java/com/example/ExampleRobolectricTest.kt`（3 個既有 `SettingsScreen` 呼叫點補參數；新增 1 個測試）

**Interfaces:**
- Consumes:
  - `UserPreferences.openPreviewNotificationInApp: Boolean`
  - `PreferencesRepository.setOpenPreviewNotificationInApp(enabled: Boolean)`
- Produces:
  - `MainViewModel.setOpenPreviewNotificationInApp(enabled: Boolean)`
  - `SettingsScreen(... onToggleOpenPreviewNotificationInApp: (Boolean) -> Unit ...)`
  - Compose testTag：`switch_open_preview_in_app`、`help_open_preview_in_app`

- [ ] **Step 1: 更新既有測試呼叫點並新增失敗測試**

在 `ExampleRobolectricTest.kt` 的 3 個 `SettingsScreen(` 呼叫點（`customRetentionDialogShowsActualConfiguredMaxMessages`、`settingsCustomRetentionAndUninstalledSourceDisabledBehavior`、`settingsTestButtonsStackInSingleColumnWithEqualHeight`），於 `onToggleQuietPreview = {},` 之後各新增一行：

```kotlin
                    onToggleOpenPreviewNotificationInApp = {},
```

在 `settingsTestButtonsStackInSingleColumnWithEqualHeight` 之後新增測試：

```kotlin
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
                    onHistoryRetentionChange = {},
                    onRetentionScopeChange = { _, _ -> },
                    onMaxRetainedMessagesChange = {},
                    onMaxRetainedMessagesScopeChange = { _, _ -> },
                    onPurgeExpiredNow = {},
                    onThemeModeChange = {},
                    onRequestNotificationAccess = {},
                    onRequestPostNotification = {},
                    onTriggerLineTestBurst = {},
                    onTriggerWorksTestBurst = {},
                    onClearAllHistory = {},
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
```

在 `ExampleRobolectricTest.kt` 的 import 區塊新增：

```kotlin
import androidx.compose.ui.test.assertIsOn
```

- [ ] **Step 2: 執行測試，確認失敗**

Run: `.\gradlew :app:testDebugUnitTest --tests "com.example.ExampleRobolectricTest.openPreviewNotificationSwitchDefaultsOnAndEmitsToggledValue" --no-daemon`

Expected: 編譯失敗，訊息含 `No value passed for parameter 'onToggleOpenPreviewNotificationInApp'`。

- [ ] **Step 3: 實作 ViewModel、設定列與 Activity 接線**

在 `MainViewModel.kt` 的 `setQuietPreviewEnabled()` 之後新增：

```kotlin
    fun setOpenPreviewNotificationInApp(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setOpenPreviewNotificationInApp(enabled)
        }
    }
```

在 `SettingsScreen` 參數的 `onToggleQuietPreview: (Boolean) -> Unit,` 之後新增：

```kotlin
    onToggleOpenPreviewNotificationInApp: (Boolean) -> Unit,
```

在「靜音預覽模式」`Row` 結束後、該 `SettingsCard` 結尾 `}` 之前新增：

```kotlin
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "點擊預覽通知開啟本 App",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    HelpIconButton(
                        title = "點擊預覽通知開啟本 App",
                        description = "開啟後，點擊本 App 的預覽通知會直接進入該對話的本機預覽頁；關閉時會嘗試開啟原版 LINE 對話。原版 LINE 通知不受影響。",
                        testTag = "help_open_preview_in_app",
                    )
                    CompactSwitch(
                        checked = uiState.preferences.openPreviewNotificationInApp,
                        onCheckedChange = onToggleOpenPreviewNotificationInApp,
                        testTag = "switch_open_preview_in_app",
                    )
                }
```

在 `MainActivity.kt` 兩個 `SettingsScreen(` 呼叫點，於 `onToggleQuietPreview = viewModel::setQuietPreviewEnabled,` 之後各新增：

```kotlin
                                            onToggleOpenPreviewNotificationInApp =
                                                viewModel::setOpenPreviewNotificationInApp,
```

平板版縮排若不同，沿用該呼叫點的參數縮排即可。

- [ ] **Step 4: 執行測試，確認通過**

Run: `.\gradlew :app:testDebugUnitTest --tests "com.example.ExampleRobolectricTest.openPreviewNotificationSwitchDefaultsOnAndEmitsToggledValue" --no-daemon`

Expected: `BUILD SUCCESSFUL`，1 個測試通過。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/example/ui/MainViewModel.kt app/src/main/java/com/example/ui/screens/SettingsScreen.kt app/src/main/java/com/example/MainActivity.kt app/src/test/java/com/example/ExampleRobolectricTest.kt
git commit -m "feat: add settings switch for preview notification tap target"
```

---

### Task 3: 預覽通知點擊意圖依設定切換

**Files:**
- Modify: `app/src/main/java/com/example/service/PreviewNotificationManager.kt:173-177`（參數）
- Modify: `app/src/main/java/com/example/service/PreviewNotificationManager.kt:257`（呼叫）
- Modify: `app/src/main/java/com/example/service/PreviewNotificationManager.kt:361-376`（決策）
- Modify: `app/src/main/java/com/example/service/MessageNotificationListenerService.kt:360-364`
- Modify: `app/src/main/java/com/example/service/TestMessageSimulator.kt:91-95`
- Modify: `app/src/main/java/com/example/service/TestMessageSimulator.kt:165-169`
- Test: `app/src/test/java/com/example/PreviewNotificationTapTargetTest.kt`

**Interfaces:**
- Consumes:
  - `UserPreferences.openPreviewNotificationInApp: Boolean`
- Produces:
  - `PreviewNotificationManager.postOrUpdatePreview(conversationKey: String, quietPreview: Boolean, alertSoundUri: Uri? = null, openInApp: Boolean): Boolean`
  - `private fun PreviewNotificationManager.resolveTapIntent(conversationKey: String, openInApp: Boolean): PendingIntent`

- [ ] **Step 1: 在測試檔新增 3 個失敗測試與輔助函式**

在 `PreviewNotificationTapTargetTest` 類別內、`openPreviewNotificationInAppDefaultsTrueAndPersists` 之後新增：

```kotlin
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
```

- [ ] **Step 2: 執行測試，確認失敗**

Run: `.\gradlew :app:testDebugUnitTest --tests "com.example.PreviewNotificationTapTargetTest" --no-daemon`

Expected: 編譯失敗，訊息含 `No value passed for parameter 'openInApp'`。

- [ ] **Step 3: 實作 `openInApp` 決策並更新所有呼叫端**

`PreviewNotificationManager.postOrUpdatePreview()` 簽章改為：

```kotlin
    suspend fun postOrUpdatePreview(
        conversationKey: String,
        quietPreview: Boolean,
        alertSoundUri: Uri? = null,
        openInApp: Boolean,
    ): Boolean {
```

同函式內：

```kotlin
        val tapIntent = resolveTapIntent(conversationKey)
```

改為：

```kotlin
        val tapIntent = resolveTapIntent(
            conversationKey = conversationKey,
            openInApp = openInApp,
        )
```

`resolveTapIntent()` 改為：

```kotlin
    private fun resolveTapIntent(
        conversationKey: String,
        openInApp: Boolean,
    ): PendingIntent {
        if (!openInApp) {
            val captured = pendingIntentStore.get(conversationKey)
            if (captured != null) {
                return captured
            }
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_CONVERSATION_KEY, conversationKey)
        }
        return PendingIntent.getActivity(
            context,
            notificationIdFor(conversationKey),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
```

`MessageNotificationListenerService.kt` 的呼叫改為：

```kotlin
                        stackedPosted = app.previewNotificationManager.postOrUpdatePreview(
                            conversationKey = conversationKey,
                            quietPreview = useQuiet,
                            alertSoundUri = alertSoundUri,
                            openInApp = prefs.openPreviewNotificationInApp,
                        )
```

`TestMessageSimulator.kt` 兩個呼叫點都改為：

```kotlin
            previewNotificationManager.postOrUpdatePreview(
                conversationKey = key,
                quietPreview = useQuiet,
                alertSoundUri = alertSoundUri,
                openInApp = prefs.openPreviewNotificationInApp,
            )
```

- [ ] **Step 4: 執行測試，確認通過**

Run: `.\gradlew :app:testDebugUnitTest --tests "com.example.PreviewNotificationTapTargetTest" --no-daemon`

Expected: `BUILD SUCCESSFUL`，4 個測試通過。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/example/service/PreviewNotificationManager.kt app/src/main/java/com/example/service/MessageNotificationListenerService.kt app/src/main/java/com/example/service/TestMessageSimulator.kt app/src/test/java/com/example/PreviewNotificationTapTargetTest.kt
git commit -m "feat: honor preview notification tap target preference"
```

---

### Task 4: 全量驗證與版本紀錄

**Files:**
- Modify: `CHANGELOG.md:1-5`
- Modify: `version.properties`
- Verify: 全專案測試與 debug 建置

**Interfaces:**
- Consumes: Task 1–3 完成的所有程式碼。
- Produces: 可供使用者手動驗證的版本 `0.9.11 (67)`。

- [ ] **Step 1: 執行完整單元測試**

Run: `.\gradlew :app:testDebugUnitTest --no-daemon`

Expected: `BUILD SUCCESSFUL`，且無測試失敗。

- [ ] **Step 2: 執行 debug 建置**

Run: `.\gradlew :app:assembleDebug --no-daemon`

Expected: `BUILD SUCCESSFUL`，產出 debug APK。

- [ ] **Step 3: 更新版本與 CHANGELOG**

`version.properties` 改為：

```properties
versionName=0.9.11
versionCode=67
```

在 `CHANGELOG.md` 的 `本專案之變更紀錄。` 之後、`## 0.9.10` 之前新增：

```markdown
## 0.9.11 - 2026-12-15

### 新增
- **點擊預覽通知開啟本 App**：設定 › 通知列下拉連環預覽新增開關，預設開啟。開啟時，點擊本 App 的預覽通知會進入該對話的本機預覽頁；關閉時維持原本行為，嘗試開啟原版 LINE 聊天室。原版 LINE 通知不受影響，鎖定畫面仍由系統決定是否要求解鎖。

```

- [ ] **Step 4: 手動驗證（由使用者在裝置上執行）**

依序確認：

1. 開啟設定 › 通知列下拉連環預覽，確認「點擊預覽通知開啟本 App」預設為開啟。
2. 以「測試 LINE」產生預覽通知，點擊後進入本 App 的該對話詳情頁。
3. 關閉該開關，再以「測試 LINE」產生新預覽通知，點擊後開啟原版 LINE 聊天室。
4. 在鎖定畫面點擊本 App 的預覽通知，確認需先解鎖，解鎖後進入本 App 詳情頁。
5. 點擊原版 LINE 通知，確認仍進入 LINE。
6. 關閉開關後，清除本 App 資料或重新開機使 LINE 捷徑不存在，確認點擊預覽通知仍可開啟本 App 詳情頁。

Expected: 以上 6 項皆符合描述。

- [ ] **Step 5: Commit**

```bash
git add CHANGELOG.md version.properties
git commit -m "chore: release 0.9.11"
```

---

## Self-Review Notes

- 規格中的 5 個目標皆有對應：偏好（Task 1）、設定開關（Task 2）、開啟本 App（Task 3）、關閉回原版 LINE（Task 3）、持久化（Task 1）。
- 邊界情況由 Task 3 的 fallback 測試與 Task 4 的手動驗證覆蓋。
- 型別與名稱一致：`openPreviewNotificationInApp`、`setOpenPreviewNotificationInApp`、`onToggleOpenPreviewNotificationInApp`、`openInApp`。

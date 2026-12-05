# App 一鍵啟閉（總開關）實作計畫

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在首頁加入總開關，關閉時停止擷取、通知與氣泡，但保留歷史訊息瀏覽。

**Architecture:** 以 DataStore 的 `masterEnabled` 作為單一狀態來源，在通知服務入口攔截所有事件；ViewModel 負責切換並清理既有通知與氣泡；首頁顯示狀態卡片。

**Tech Stack:** Kotlin、Jetpack Compose、DataStore Preferences、NotificationListenerService、JUnit4 + Robolectric。

## Global Constraints

- 版本號來源為根目錄 `version.properties`，本次發佈版本為 `0.02`。
- APK 輸出固定為 `dist/line-bubble.apk`，使用既有的 release 簽章金鑰。
- 不變更 AndroidManifest 或系統通知存取權。
- 所有 UI 文案使用繁體中文。
- 歷史訊息、搜尋、篩選、對話詳情在關閉狀態下仍可使用。

---

### Task 1: 新增 masterEnabled 偏好

**Files:**
- Modify: `app/src/main/java/com/example/data/PreferencesRepository.kt`
- Test: `app/src/test/java/com/example/ExampleRobolectricTest.kt`

**Interfaces:**
- Consumes: 現有 `UserPreferences`、`PreferencesRepository`。
- Produces: `UserPreferences.masterEnabled: Boolean`、`PreferencesRepository.setMasterEnabled(enabled: Boolean)`。

- [ ] **Step 1: 寫失敗測試**

在 `ExampleRobolectricTest` 類別內、最後一個 `}` 之前加入：

```kotlin
@Test
fun masterSwitchPreferenceDefaultsOnAndPersists() = runTest {
    assertEquals(true, com.example.data.UserPreferences().masterEnabled)

    val prefsRepo = PreferencesRepository(context)
    prefsRepo.setMasterEnabled(false)
    assertEquals(false, prefsRepo.preferencesFlow.first().masterEnabled)

    prefsRepo.setMasterEnabled(true)
    assertEquals(true, prefsRepo.preferencesFlow.first().masterEnabled)
}
```

- [ ] **Step 2: 執行測試確認失敗**

```powershell
$jdk = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory | Select-Object -First 1).FullName
$env:JAVA_HOME=$jdk
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
& 'C:\Program Files\Git\bin\bash.exe' -c "./gradlew testDebugUnitTest --tests 'com.example.ExampleRobolectricTest.masterSwitchPreferenceDefaultsOnAndPersists' --no-daemon"
```

Expected: 編譯失敗，指出 `masterEnabled` 與 `setMasterEnabled` 不存在。

- [ ] **Step 3: 實作偏好**

`UserPreferences` 新增欄位：

```kotlin
val masterEnabled: Boolean = true,
```

`Keys` 新增：

```kotlin
val MASTER_ENABLED = booleanPreferencesKey("master_enabled")
```

`preferencesFlow` 的 `UserPreferences(...)` 新增：

```kotlin
masterEnabled = prefs[Keys.MASTER_ENABLED] ?: true,
```

新增方法：

```kotlin
suspend fun setMasterEnabled(enabled: Boolean) {
    context.settingsDataStore.edit { it[Keys.MASTER_ENABLED] = enabled }
}
```

- [ ] **Step 4: 執行測試確認通過**

```powershell
$jdk = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory | Select-Object -First 1).FullName
$env:JAVA_HOME=$jdk
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
& 'C:\Program Files\Git\bin\bash.exe' -c "./gradlew testDebugUnitTest --tests 'com.example.ExampleRobolectricTest.masterSwitchPreferenceDefaultsOnAndPersists' --no-daemon"
```

Expected: `BUILD SUCCESSFUL`。

- [ ] **Step 5: 提交**

```powershell
git add app/src/main/java/com/example/data/PreferencesRepository.kt app/src/test/java/com/example/ExampleRobolectricTest.kt
git commit -m "feat: add master enabled preference"
```

---

### Task 2: 通知服務入口攔截

**Files:**
- Modify: `app/src/main/java/com/example/service/MessageNotificationListenerService.kt`

**Interfaces:**
- Consumes: `PreferencesRepository.preferencesFlow`、`UserPreferences.masterEnabled`。
- Produces: 關閉時 `handleNotificationPosted` 不產生任何副作用。

- [ ] **Step 1: 重寫 `handleNotificationPosted`**

將整個方法替換為：

```kotlin
private fun handleNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
    if (sbn == null) return
    val app = applicationContext as? LinePreviewApp ?: return
    val source = AppSource.fromPackageName(sbn.packageName) ?: return
    val effectiveRankingMap = rankingMap ?: runCatching { currentRanking }.getOrNull()

    serviceScope.launch {
        val prefs = app.preferencesRepository.preferencesFlow.first()
        if (!prefs.masterEnabled) return@launch

        val capturedSoundUri = NotificationContentExtractor.extractSoundUri(sbn, effectiveRankingMap)
        if (capturedSoundUri != null) {
            app.preferencesRepository.setCapturedOriginalSoundUri(source, capturedSoundUri.toString())
        }

        // Handle group summary notifications separately when replacing original notifications
        if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
            val sourceEnabled = when (source) {
                AppSource.LINE -> prefs.captureLineEnabled
                AppSource.LINE_WORKS -> prefs.captureLineWorksEnabled
            }
            val shouldCancelOriginal = prefs.replaceOriginalNotification && !prefs.keepOriginalNotification
            if (sourceEnabled && shouldCancelOriginal && app.previewNotificationManager.hasPostNotificationPermission()) {
                cancelSummaryIfNoChildren(sbn)
            }
            return@launch
        }

        val extracted = NotificationContentExtractor.extract(sbn) ?: return@launch
        val conversationKey = MessageRepository.buildConversationKey(
            source = extracted.source,
            senderName = extracted.senderName,
        )

        // Store the original PendingIntent & avatar immediately so tapping goes directly to chat
        val directChatIntent = sbn.notification.contentIntent
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) sbn.notification.bubbleMetadata?.intent else null
        app.pendingIntentStore.put(conversationKey, directChatIntent)
        val avatarBitmap = NotificationContentExtractor.extractAvatarBitmap(
            context = applicationContext,
            notification = sbn.notification,
        )
        app.avatarStore.put(conversationKey, avatarBitmap)

        val wakeLock = runCatching {
            val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "linepreview:notif_dispatch")?.apply {
                setReferenceCounted(false)
                acquire(10_000L)
            }
        }.getOrNull()

        try {
            app.messageRepository.purgeExpiredMessages(prefs.historyRetentionHours)

            val sourceEnabled = when (extracted.source) {
                AppSource.LINE -> prefs.captureLineEnabled
                AppSource.LINE_WORKS -> prefs.captureLineWorksEnabled
            }
            if (!sourceEnabled) return@launch

            val inserted = app.messageRepository.recordIncomingBatch(
                conversationKey = conversationKey,
                payloads = extracted.payloads,
            )

            val chatEnhancedEnabled = app.messageRepository.isEnhancedNotificationEnabled(conversationKey)
            if (!chatEnhancedEnabled) return@launch

            val hasUnread = inserted.isNotEmpty() ||
                app.messageRepository.getRecentUnreadMessagesForNotification(conversationKey, limit = 1).isNotEmpty()

            if (hasUnread) {
                var stackedPosted = false
                if (prefs.showStackedNotificationEnabled || prefs.replaceOriginalNotification) {
                    val useQuiet = when {
                        prefs.keepOriginalNotification && prefs.replaceOriginalNotification -> true
                        prefs.replaceOriginalNotification && !prefs.keepOriginalNotification -> !prefs.replaceWithSoundEnabled
                        else -> prefs.quietPreviewEnabled
                    }
                    val alertSoundUri = if (!useQuiet) {
                        app.previewNotificationManager.resolveAlertSoundUri(extracted.source, prefs)
                    } else {
                        null
                    }
                    stackedPosted = app.previewNotificationManager.postOrUpdatePreview(
                        conversationKey = conversationKey,
                        quietPreview = useQuiet,
                        alertSoundUri = alertSoundUri,
                    )
                }

                if (prefs.replaceOriginalNotification && !prefs.keepOriginalNotification && stackedPosted) {
                    cancelOriginalAndOrphanSummary(sbn)
                }

                if (prefs.bubble.bubbleEnabled) {
                    app.floatingBubbleOverlayController.showBubbleForConversationNow(
                        conversationKey = conversationKey,
                        preloadedPrefs = prefs.bubble,
                    )
                }
            }
        } finally {
            runCatching {
                if (wakeLock?.isHeld == true) wakeLock.release()
            }
        }
    }
}
```

- [ ] **Step 2: 編譯確認**

```powershell
$jdk = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory | Select-Object -First 1).FullName
$env:JAVA_HOME=$jdk
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
& 'C:\Program Files\Git\bin\bash.exe' -c "./gradlew compileDebugKotlin --no-daemon"
```

Expected: `BUILD SUCCESSFUL`。

- [ ] **Step 3: 提交**

```powershell
git add app/src/main/java/com/example/service/MessageNotificationListenerService.kt
git commit -m "feat: gate notification handling behind master switch"
```

---

### Task 3: ViewModel 切換與測試入口管制

**Files:**
- Modify: `app/src/main/java/com/example/ui/MainViewModel.kt`

**Interfaces:**
- Consumes: `PreferencesRepository.setMasterEnabled`、`PreviewNotificationManager.cancelAllPreviews()`、`FloatingBubbleOverlayController.dismissAllBubbles()`。
- Produces: `MainViewModel.setMasterEnabled(enabled: Boolean)`。

- [ ] **Step 1: 新增切換方法**

在 `setBubbleEnabled` 之前加入：

```kotlin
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
```

- [ ] **Step 2: 管制測試訊息入口**

將五個測試方法改為先檢查總開關：

```kotlin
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
```

- [ ] **Step 3: 編譯確認**

```powershell
$jdk = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory | Select-Object -First 1).FullName
$env:JAVA_HOME=$jdk
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
& 'C:\Program Files\Git\bin\bash.exe' -c "./gradlew compileDebugKotlin --no-daemon"
```

Expected: `BUILD SUCCESSFUL`。

- [ ] **Step 4: 提交**

```powershell
git add app/src/main/java/com/example/ui/MainViewModel.kt
git commit -m "feat: add master switch toggle to view model"
```

---

### Task 4: 首頁總開關 UI 與接線

**Files:**
- Modify: `app/src/main/java/com/example/ui/screens/InboxScreen.kt`
- Modify: `app/src/main/java/com/example/MainActivity.kt`

**Interfaces:**
- Consumes: `uiState.preferences.masterEnabled`、`MainViewModel.setMasterEnabled`。
- Produces: `InboxScreen` 新參數 `onToggleMasterEnabled: (Boolean) -> Unit`。

- [ ] **Step 1: 更新 imports**

在 `InboxScreen.kt` 加入：

```kotlin
import androidx.compose.material3.Switch
```

- [ ] **Step 2: 新增參數**

在 `onTriggerSampleBursts: () -> Unit,` 後加入：

```kotlin
onToggleMasterEnabled: (Boolean) -> Unit,
```

- [ ] **Step 3: 在標題列下方加入總開關卡片**

在標題 `Row` 結束後、`// Search Bar` 之前插入：

```kotlin
val masterEnabled = uiState.preferences.masterEnabled
Surface(
    modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 4.dp)
        .testTag("master_switch_card"),
    color = if (masterEnabled) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.errorContainer
    },
    contentColor = if (masterEnabled) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    },
    shape = RoundedCornerShape(16.dp),
) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = if (masterEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (masterEnabled) "App 總開關：運作中" else "App 總開關：已停用",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (masterEnabled) {
                    "接收 LINE / LINE WORKS 訊息並顯示通知與氣泡"
                } else {
                    "不接收新訊息、不顯示通知與氣泡；歷史訊息仍可瀏覽"
                },
                style = MaterialTheme.typography.bodySmall,
            )
            if (!masterEnabled) {
                Text(
                    text = "系統通知存取權仍開啟，但 App 已停止處理",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Switch(
            checked = masterEnabled,
            onCheckedChange = onToggleMasterEnabled,
            modifier = Modifier.testTag("master_switch"),
        )
    }
}
```

- [ ] **Step 4: 停用測試按鈕**

`InboxEmptyState` 新增參數：

```kotlin
masterEnabled: Boolean,
```

呼叫處改為：

```kotlin
InboxEmptyState(
    isFilteredOrSearching = uiState.searchQuery.isNotBlank() || uiState.selectedFilter != SourceFilter.ALL,
    onResetFilters = {
        onSearchQueryChange("")
        onFilterChange(SourceFilter.ALL)
    },
    onTriggerSampleBursts = onTriggerSampleBursts,
    masterEnabled = uiState.preferences.masterEnabled,
)
```

測試按鈕改為：

```kotlin
Button(
    onClick = onTriggerSampleBursts,
    enabled = masterEnabled,
    modifier = Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .testTag("empty_send_test_button"),
    colors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ),
    shape = RoundedCornerShape(12.dp),
) {
```

- [ ] **Step 5: MainActivity 接線**

兩個 `InboxScreen(` 呼叫都加入：

```kotlin
onToggleMasterEnabled = viewModel::setMasterEnabled,
```

- [ ] **Step 6: 編譯確認**

```powershell
$jdk = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory | Select-Object -First 1).FullName
$env:JAVA_HOME=$jdk
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
& 'C:\Program Files\Git\bin\bash.exe' -c "./gradlew compileDebugKotlin --no-daemon"
```

Expected: `BUILD SUCCESSFUL`。

- [ ] **Step 7: 提交**

```powershell
git add app/src/main/java/com/example/ui/screens/InboxScreen.kt app/src/main/java/com/example/MainActivity.kt
git commit -m "feat: add master switch card to inbox"
```

---

### Task 5: 全套測試、建置與發佈 v0.02

**Files:**
- Modify: `version.properties`（打包腳本自動遞增）

- [ ] **Step 1: 執行全部單元測試**

```powershell
$jdk = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory | Select-Object -First 1).FullName
$env:JAVA_HOME=$jdk
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
& 'C:\Program Files\Git\bin\bash.exe' -c "./gradlew testDebugUnitTest --no-daemon"
```

Expected: `BUILD SUCCESSFUL`，測試全數通過。

- [ ] **Step 2: 建立 v0.02 標籤（此時 version.properties 仍為 0.02）**

```powershell
git tag -a v0.02 -m "Line Bubble v0.02"
```

- [ ] **Step 3: 打包 release APK（會自動把版本遞增為 0.03）**

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\build-apk.ps1 -BuildType release
```

Expected: 產出 `dist\line-bubble.apk`，訊息顯示 `Version bumped: 0.02 -> 0.03`。

- [ ] **Step 4: 驗證 APK 版本與簽章**

```powershell
$jdk = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory | Select-Object -First 1).FullName
$env:JAVA_HOME=$jdk
$apk='dist\line-bubble.apk'
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\apkanalyzer.bat" manifest version-name $apk
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\apkanalyzer.bat" manifest version-code $apk
& "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.1.0\apksigner.bat" verify $apk
```

Expected: `0.02`、`2`、`Verified using v1/v2 scheme`。

- [ ] **Step 5: 提交版本遞增**

```powershell
git add version.properties
git commit -m "chore: bump version to 0.03"
```

- [ ] **Step 6: 推送程式碼與標籤**

```powershell
git push origin main
git push origin v0.02
```

- [ ] **Step 7: 建立 GitHub Release**

```powershell
$sha=(Get-FileHash 'dist\line-bubble.apk' -Algorithm SHA256).Hash
$notes=@"
## Line Bubble V0.02

新增 App 一鍵啟閉總開關。

### 新功能
- 首頁頂部新增總開關，一鍵啟閉所有背景功能。
- 關閉後停止擷取新訊息、預覽通知與懸浮氣泡。
- 關閉瞬間立即取消既有通知並收起所有氣泡。
- 歷史訊息、搜尋與對話詳情仍可瀏覽。
- 狀態會保留，重開 App 或重開機後維持。

### 檔案資訊
- 版本：0.02 (versionCode 2)
- 最低系統需求：Android 7.0 (API 24)
- SHA-256：``$sha``

### 安裝方式
下載 ``line-bubble.apk`` 後在手機上安裝。
"@
Set-Content -Encoding utf8 "$env:TEMP\line-bubble-release-notes-v0.02.md" $notes
gh release create v0.02 'dist\line-bubble.apk' --title 'V0.02' --notes-file "$env:TEMP\line-bubble-release-notes-v0.02.md"
```

Expected: 輸出 release URL，且 `gh release view v0.02` 可看到 `line-bubble.apk`。

---

## 自我檢查

- 規格中的「首頁總開關」、「關閉立即清理」、「歷史可讀」、「狀態持久化」、「測試入口停用」都有對應任務。
- 所有步驟均含實際程式碼與可執行命令，無 TBD／TODO。
- 名稱一致：`masterEnabled`、`setMasterEnabled`、`onToggleMasterEnabled`、`isMasterEnabled`。

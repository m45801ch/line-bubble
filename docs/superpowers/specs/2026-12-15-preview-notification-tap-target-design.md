# 預覽通知點擊目標設定設計

日期：2026-12-15  
狀態：已核准（方案 A：建立通知時決定）

## 背景

目前點擊本 App 的預覽通知時，`PreviewNotificationManager.resolveTapIntent()` 會優先使用收到 LINE／LINE WORKS 通知時擷取到的原始 `contentIntent`。因此正常情況下，點預覽通知會直接開啟原版 LINE 的該聊天室。

使用者希望在鎖定畫面點擊本 App 的預覽通知時，改為進入本 App 的該對話詳情頁，而不是原版 LINE；並希望用設定開關控制，預設開啟。

## 目標

1. 新增「點擊預覽通知開啟本 App」設定開關，預設開啟。
2. 開啟時：點擊本 App 的預覽通知，開啟本 App 的該對話詳情頁。
3. 關閉時：維持目前行為，優先開啟原版 LINE 的該聊天室。
4. 只影響本 App 建立的預覽通知；原版 LINE 通知不受影響。
5. 設定值需持久化，重開 App 後仍保留。

## 非目標

- 不改動原版 LINE 通知的內容或點擊行為。
- 不新增鎖定狀態偵測、`showWhenLocked`、`turnScreenOn` 或全螢幕通知。
- 不新增 Activity 或修改 `AndroidManifest.xml`。
- 不改動通知的鎖定畫面顯示內容或敏感通知設定。
- 不讓已顯示的舊通知立即套用新設定。
- 不重新設計通知列表或對話詳情頁。

## 已確認決策

- 使用單一開關，套用到鎖定與解鎖狀態。
- 開啟本 App 時，直接進該對話詳情頁。
- 開關預設開啟。
- 在建立／更新預覽通知時決定點擊目標；切換設定只影響之後建立或更新的通知。
- 關閉開關時，若沒有可用的 LINE 捷徑，沿用目前 fallback：開啟本 App 的對話詳情頁。

## 設計

### 1. 設定介面

檔案：`app/src/main/java/com/example/ui/screens/SettingsScreen.kt`

在「通知列下拉連環預覽」卡片內，於「靜音預覽模式」下方新增一列：

- 標題：`點擊預覽通知開啟本 App`
- 說明：`開啟後，點擊本 App 的預覽通知會直接進入該對話的本機預覽頁；關閉時會嘗試開啟原版 LINE 對話。原版 LINE 通知不受影響。`
- 控制項：沿用 `CompactSwitch`。
- 說明按鈕：沿用 `HelpIconButton`。
- testTag：
  - 開關：`switch_open_preview_in_app`
  - 說明：`help_open_preview_in_app`

`SettingsScreen` 新增參數：

```kotlin
onToggleOpenPreviewNotificationInApp: (Boolean) -> Unit
```

### 2. 偏好資料

檔案：`app/src/main/java/com/example/data/PreferencesRepository.kt`

`UserPreferences` 新增：

```kotlin
val openPreviewNotificationInApp: Boolean = true
```

DataStore key：

```kotlin
val OPEN_PREVIEW_NOTIFICATION_IN_APP =
    booleanPreferencesKey("open_preview_notification_in_app")
```

讀取時：

```kotlin
openPreviewNotificationInApp =
    prefs[Keys.OPEN_PREVIEW_NOTIFICATION_IN_APP] ?: true
```

新增寫入方法：

```kotlin
suspend fun setOpenPreviewNotificationInApp(enabled: Boolean)
```

### 3. ViewModel 與 Activity 接線

檔案：`app/src/main/java/com/example/ui/MainViewModel.kt`

新增：

```kotlin
fun setOpenPreviewNotificationInApp(enabled: Boolean)
```

檔案：`app/src/main/java/com/example/MainActivity.kt`

- 手機版與平板版的兩個 `SettingsScreen` 呼叫點都傳入：

```kotlin
onToggleOpenPreviewNotificationInApp =
    viewModel::setOpenPreviewNotificationInApp
```

- 不新增 deep link 邏輯；沿用既有 `EXTRA_CONVERSATION_KEY`、`onCreate`、`onNewIntent` 與導航到詳情頁的流程。

### 4. 預覽通知點擊意圖

檔案：`app/src/main/java/com/example/service/PreviewNotificationManager.kt`

`postOrUpdatePreview()` 新增參數：

```kotlin
openInApp: Boolean
```

`resolveTapIntent()` 改為：

```kotlin
private fun resolveTapIntent(
    conversationKey: String,
    openInApp: Boolean,
): PendingIntent
```

決策：

1. `openInApp == true`
   - 建立 `MainActivity` 的 `PendingIntent`。
   - Intent 帶入 `MainActivity.EXTRA_CONVERSATION_KEY = conversationKey`。
   - 使用既有 flags：
     - `FLAG_ACTIVITY_NEW_TASK`
     - `FLAG_ACTIVITY_CLEAR_TOP`
     - `FLAG_ACTIVITY_SINGLE_TOP`
   - `PendingIntent` flags 維持 `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`。
2. `openInApp == false`
   - 先使用 `pendingIntentStore.get(conversationKey)` 取得的 LINE `contentIntent`。
   - 若不存在，建立與上述相同的 `MainActivity` deep link `PendingIntent`。

通知建立時：

```kotlin
val tapIntent = resolveTapIntent(
    conversationKey = conversationKey,
    openInApp = openInApp,
)
...
.setContentIntent(tapIntent)
```

### 5. 呼叫端

檔案：`app/src/main/java/com/example/service/MessageNotificationListenerService.kt`

呼叫 `postOrUpdatePreview()` 時傳入：

```kotlin
openInApp = prefs.openPreviewNotificationInApp
```

檔案：`app/src/main/java/com/example/service/TestMessageSimulator.kt`

兩個測試訊息路徑都傳入：

```kotlin
openInApp = prefs.openPreviewNotificationInApp
```

確保測試模擬器產生的預覽通知與真實通知行為一致。

## 資料流

1. `MessageNotificationListenerService` 或 `TestMessageSimulator` 讀取 `UserPreferences`。
2. 建立預覽通知時，呼叫 `postOrUpdatePreview(..., openInApp = prefs.openPreviewNotificationInApp)`。
3. `resolveTapIntent()` 依 `openInApp` 選擇：
   - 本 App 的 `MainActivity` deep link。
   - 已擷取的 LINE `contentIntent`，沒有時退回本 App deep link。
4. 使用者點擊通知：
   - 本 App deep link → `MainActivity` → 既有流程開啟該對話詳情頁。
   - LINE `contentIntent` → 原版 LINE 開啟該聊天室。
5. 設定變更 → `MainViewModel` → `PreferencesRepository` 寫入 DataStore；下一次建立或更新預覽通知時生效。

## 錯誤與邊界情況

- **已顯示的舊通知**：不會立即改變點擊目標；下一次同對話通知更新時才套用新設定。
- **關閉開關且沒有 LINE 捷徑**：沿用目前 fallback，開啟本 App 的對話詳情頁。
- **關閉開關且 LINE 捷徑失效**：沿用目前行為，不新增自動 fallback；點擊可能沒有反應。
- **對話已被刪除**：沿用目前 deep link 行為，仍開啟詳情頁；本次不改成回首頁。
- **MainActivity 已存在**：`onNewIntent` 更新 deep link，導航到該對話詳情頁。
- **鎖定畫面**：不繞過系統鎖定；需要解鎖時，解鎖後才顯示本 App。
- **原版 LINE 通知**：完全不變；點原版通知仍由 LINE 處理。
- **總開關關閉**：不建立預覽通知，因此此設定不產生作用。

## 測試與驗證

### 自動測試

- `PreferencesRepository`：
  - 預設 `openPreviewNotificationInApp == true`。
  - `setOpenPreviewNotificationInApp(false)` 後讀回 `false`。
  - 再設回 `true` 後讀回 `true`。
- Robolectric 通知測試：
  - `openInApp = true`：預覽通知的 `contentIntent` 目標為 `MainActivity`，且 saved intent 含正確的 `EXTRA_CONVERSATION_KEY`。
  - `openInApp = false` 且有已擷取的 LINE `PendingIntent`：`contentIntent` 使用該 LINE `PendingIntent`。
  - `openInApp = false` 且沒有已擷取的 LINE `PendingIntent`：`contentIntent` 退回 `MainActivity`。
- Compose／Robolectric UI 測試：
  - `switch_open_preview_in_app` 存在，預設為開啟。
  - 切換開關會呼叫 `onToggleOpenPreviewNotificationInApp`。

### 建置與測試指令

```bash
./gradlew :app:testDebugUnitTest --no-daemon
./gradlew :app:assembleDebug --no-daemon
```

### 手動驗證

1. 開啟設定，確認「點擊預覽通知開啟本 App」預設為開啟。
2. 以「測試 LINE」產生預覽通知，點擊後進入本 App 該對話詳情頁。
3. 關閉設定，再以「測試 LINE」產生預覽通知，點擊後開啟原版 LINE 聊天室。
4. 在鎖定畫面重複步驟 2：解鎖後進入本 App，不會進 LINE。
5. 同時保留原版 LINE 通知時，點原版通知仍進 LINE；點本 App 預覽通知依設定決定。
6. 在沒有可擷取 LINE `contentIntent` 的情境（由 Robolectric 測試覆蓋）確認 fallback 仍可開啟本 App。
7. 切換設定後，舊通知維持原行為；下一則同對話通知更新後套用新設定。

## 影響檔案

- `app/src/main/java/com/example/data/PreferencesRepository.kt`
- `app/src/main/java/com/example/ui/MainViewModel.kt`
- `app/src/main/java/com/example/MainActivity.kt`
- `app/src/main/java/com/example/ui/screens/SettingsScreen.kt`
- `app/src/main/java/com/example/service/PreviewNotificationManager.kt`
- `app/src/main/java/com/example/service/MessageNotificationListenerService.kt`
- `app/src/main/java/com/example/service/TestMessageSimulator.kt`
- `app/src/test/java/com/example/ExampleRobolectricTest.kt`

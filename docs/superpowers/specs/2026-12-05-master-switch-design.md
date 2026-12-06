# App 一鍵啟閉（總開關）設計

日期：2026-12-05
狀態：已核准

## 目標

在 App 首頁提供一個總開關。關閉時停止所有背景功能（訊息擷取、預覽通知、懸浮氣泡），但保留已儲存歷史訊息的瀏覽能力。

## 需求

- 首頁頂部提供單一總開關。
- 關閉後：
  - 不再接收或記錄新訊息。
  - 不再建立預覽通知。
  - 不再顯示系統懸浮氣泡或 App 內氣泡。
  - 立即取消所有既有預覽通知與氣泡。
  - 測試訊息入口停用。
  - 歷史訊息、搜尋、篩選、對話詳情仍可使用。
- 狀態需持久化，重開 App 或重開機後維持。
- 重新開啟後只處理之後的新通知，不補抓關閉期間的訊息。
- 不變更系統「通知存取權」，僅在 App 內停止處理。

## 資料模型

`UserPreferences` 新增：

```kotlin
val masterEnabled: Boolean = true
```

DataStore key：`master_enabled`，預設 `true`。

## 元件變更

### PreferencesRepository

- 新增 `masterEnabled` 讀取與 `setMasterEnabled(enabled)` 寫入。

### MessageNotificationListenerService

- 在 `handleNotificationPosted` 的非同步處理最前面讀取偏好。
- `masterEnabled == false` 時直接返回，確保不執行：
  - 音效擷取
  - 頭像與 PendingIntent 儲存
  - 資料庫寫入
  - 預覽通知
  - 懸浮氣泡
- 群組摘要通知的處理同樣受總開關管制。

### MainViewModel

- 新增 `setMasterEnabled(enabled)`：
  - 寫入偏好。
  - 關閉時呼叫 `previewNotificationManager.cancelAllPreviews()` 與 `bubbleController.dismissAllBubbles()`。
- 測試訊息方法在 `masterEnabled == false` 時直接返回。

### InboxScreen

- 標題列下方、搜尋列上方新增總開關卡片：
  - 開啟狀態：顯示「運作中」與擷取來源。
  - 關閉狀態：顯示「已停用」與停止項目說明。
  - 說明 Android 不允許 App 自行撤銷通知存取權，但 App 已停止處理。
- 關閉時測試按鈕停用。
- 新增 `onToggleMasterEnabled` 回呼與 `testTag("master_switch")`。

### MainActivity

- 將 `onToggleMasterEnabled` 接到 ViewModel。

## 錯誤處理

- 偏好讀取失敗時視為開啟（維持既有行為），避免無聲停用。
- 關閉流程中的通知取消與氣泡收起使用現有安全呼叫，不因個別失敗中斷。

## 驗證

1. 關閉總開關後以測試模擬器發送訊息：資料庫筆數不變、無通知、無氣泡。
2. 重啟 App 後狀態仍為關閉。
3. 重新開啟後可正常擷取並顯示新訊息。
4. 關閉期間歷史訊息仍可瀏覽。
5. 建置 release APK 成功。

## 非目標

- 不新增快速設定磚、桌面小工具或常駐通知。
- 不主動撤銷系統通知存取權。
- 不刪除或壓縮既有歷史資料。

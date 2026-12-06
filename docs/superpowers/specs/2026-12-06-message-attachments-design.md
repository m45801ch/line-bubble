# 歷史訊息照片與貼圖擷取設計

日期：2026-12-06
狀態：已核准

## 背景

目前 App 只從 LINE／LINE WORKS 通知擷取文字，歷史訊息中的照片、貼圖若通知有附帶媒體，並不會被保存或顯示。使用者希望在不新增權限的前提下，盡可能把通知中可取得的圖片一併擷取到歷史紀錄。

## 目標

1. 從通知擷取 `MessagingStyle` 的圖片 `dataUri`。
2. 從 BigPictureStyle 通知擷取 `EXTRA_PICTURE` 作為備援。
3. 將圖片存到 App 私有空間，並在歷史訊息詳情頁顯示。
4. 照片與貼圖有不同呈現方式。
5. 圖片檔會隨歷史紀錄裁切、到期、刪除對話、清除全部而同步清理。
6. 抓不到圖片時維持原本文字，不顯示空白或破圖。

## 非目標

- 不擷取自己送出的訊息（自己送出的訊息不會產生通知）。
- 不讀取 LINE 的資料庫、相簿或檔案系統。
- 不新增 `READ_MEDIA_IMAGES`、儲存權限或無障礙服務。
- 不在首頁、懸浮氣泡、預覽通知顯示圖片；這些位置仍使用文字摘要。
- 不處理影片、語音、檔案附件。
- 不保證所有 LINE 版本都會在通知中提供圖片。

## 技術限制

- 通知只提供 `dataUri` 或 `EXTRA_PICTURE` 時才能取得圖片。
- 若通知只寫「照片」「貼圖」，沒有媒體資料，只能保留文字。
- 媒體 URI 可能沒有讀取權限，或內容已被清除；此時退回文字。
- 圖片只存在 App 私有目錄，不會出現在系統相簿。

## 資料模型

`MessageRecord` 新增欄位，皆有預設值以維持既有程式碼相容：

```kotlin
val attachmentPath: String? = null,
val attachmentHash: String? = null,
val attachmentMimeType: String? = null,
val attachmentKind: AttachmentKind? = null,
val attachmentWidth: Int = 0,
val attachmentHeight: Int = 0,
```

新增列舉與轉換器：

```kotlin
enum class AttachmentKind {
    PHOTO,
    STICKER,
}
```

- `attachmentPath`：相對於 `filesDir/attachments` 的檔名。
- `attachmentHash`：壓縮後內容的 SHA-256，用於去重與更新判斷。
- `attachmentMimeType`：`image/jpeg` 或 `image/png`。
- `attachmentWidth` / `attachmentHeight`：壓縮後尺寸，供 UI 計算顯示比例。

資料庫版本從 2 升到 3，新增 `MIGRATION_2_3`：

```sql
ALTER TABLE message_records ADD COLUMN attachmentPath TEXT
ALTER TABLE message_records ADD COLUMN attachmentHash TEXT
ALTER TABLE message_records ADD COLUMN attachmentMimeType TEXT
ALTER TABLE message_records ADD COLUMN attachmentKind TEXT
ALTER TABLE message_records ADD COLUMN attachmentWidth INTEGER NOT NULL DEFAULT 0
ALTER TABLE message_records ADD COLUMN attachmentHeight INTEGER NOT NULL DEFAULT 0
```

## 擷取流程

### 1. MessagingStyle 圖片

`NotificationContentExtractor` 逐一檢查 `messagingStyle.messages`：

- 讀取 `msg.dataUri` 與 `msg.dataMimeType`。
- 只接受 `image/*`。
- URI scheme 僅接受 `content`、`file`、`android.resource`，避免網路與未知 scheme。
- 有附件時，即使訊息文字為空也要保留；文字補為「照片」或「貼圖」。

### 2. BigPictureStyle 備援

- 檢查 `Notification.EXTRA_TEMPLATE` 是否包含 `BigPictureStyle`。
- 讀取 `Notification.EXTRA_PICTURE`；必要時讀 `Notification.EXTRA_PICTURE_ICON`。
- 只附掛到以下其中一種情況：
  - 通知只有一則訊息。
  - 最後一則訊息是圖片佔位文字，且尚未有附件。
- 避免把 LargeIcon 頭像誤認為照片。

### 3. 貼圖判斷

- 佔位文字符合「貼圖／Sticker／表情貼」→ 候選 `STICKER`。
- 實際保存時，若圖片不具透明通道，仍以 `PHOTO` 處理。
- 佔位文字符合「照片／圖片／相片／Photo／Image」→ `PHOTO`。

### 4. 去重

- 有附件時，使用 `attachmentHash` 比對。
- 文字相同但圖片雜湊不同 → 視為不同訊息，不可去重。
- 同一則訊息若先前的通知沒有圖片，後續通知補上圖片 → 更新既有紀錄的附件欄位，不新增重複訊息。

## 儲存

新增 `AttachmentStore`：

- 目錄：`filesDir/attachments`。
- 檔名：隨機 UUID + `.jpg`／`.png`，不使用原始檔名。
- 照片：長邊最大 1600px、JPEG 85%；有透明通道時先鋪白底。
- 貼圖：PNG、長邊最大 512px，保留透明。
- 壓縮後超過 4MB：先降到 JPEG 70，仍過大則放棄附件。
- 所有檔案操作在 `Dispatchers.IO` 執行。
- 讀取 URI 上限 20MB，避免異常大型內容。

`AttachmentStore` 介面：

```kotlin
suspend fun prepare(incoming: IncomingAttachment): PreparedAttachment?
suspend fun write(prepared: PreparedAttachment): String
suspend fun delete(path: String)
suspend fun deleteAll(paths: Collection<String>)
suspend fun clear()
suspend fun pruneOrphans(referencedPaths: Set<String>)
fun file(path: String): File?
```

## 歷史畫面

### 照片

- 顯示在訊息氣泡內，圓角沿用氣泡形狀。
- 最大 240×320dp，依 `attachmentWidth` / `attachmentHeight` 保持比例。
- 圖片與氣泡邊緣保留 3dp。
- 有 caption 時顯示在圖片下方，保留 10dp 內距。
- 只有佔位文字時隱藏文字，不重複顯示「照片」。

### 貼圖

- 透明背景，不畫氣泡底色與陰影。
- 固定最大 140×140dp，`ContentScale.Fit`。
- 仍保留左側頭像與右側時間。

### 互動

- 點照片或貼圖：開啟 App 內全螢幕檢視對話框。
- 長按：複製整則訊息文字（與目前行為一致）。
- 全螢幕檢視：黑色背景、圖片置中、右上角關閉按鈕、支援返回鍵。
- 檔案不存在或解碼失敗：退回顯示原本文字，不顯示空白氣泡。

### 測試標籤

- `chat_attachment_{messageId}`
- `attachment_viewer`
- `attachment_viewer_close`

## 清理機制

- `MessageDao.insertAndTrim` 在裁切前查出將被刪除的附件路徑並回傳。
- `purgeExpiredMessages` 先查詢到期附件路徑，再刪除訊息與檔案。
- `deleteConversation` 先查詢該對話附件路徑，再刪除。
- `clearAllHistory` 查詢全部附件路徑，刪除後清空附件目錄。
- `MessageRepository.pruneOrphanAttachments()` 在 App 啟動時比對資料庫參照與磁碟檔案，刪除孤兒檔。

## 測試

### 單元／Robolectric

- `MessageRecord` 新欄位可寫入並讀出。
- `AttachmentStore`：
  - 照片壓縮至長邊 1600px。
  - 貼圖保留 PNG 透明。
  - 寫入、刪除、清除、孤兒清理。
- `NotificationContentExtractor`：
  - `MessagingStyle` 的 `dataUri` 被取出。
  - BigPictureStyle 的 `EXTRA_PICTURE` 被取出。
  - 無圖片時不產生附件，文字維持原樣。
  - 空白文字但有圖片時補上「照片」。
- `MessageRepository`：
  - 圖片附件寫入且檔案存在。
  - 相同圖片去重。
  - 不同圖片同文字不去重。
  - 刪除對話、裁切、到期清除時同步刪檔。

### Compose

- 照片氣泡顯示 `chat_attachment_*`。
- 佔位文字「照片」在有附件時不顯示。
- 點擊附件開啟 `attachment_viewer`。
- 貼圖使用透明呈現（以 testTag 與 kind 驗證）。

### 手動

1. 執行預覽效果測試，確認照片訊息出現在歷史詳情頁。
2. 點圖片可全螢幕檢視與關閉。
3. 長按圖片氣泡可複製文字。
4. 刪除該對話後，確認附件檔已從 App 私有目錄消失。
5. 用真實 LINE 圖片訊息測試；若通知未帶圖片，確認仍顯示原本文字。

## 影響檔案

- `app/src/main/java/com/example/data/MessageRecord.kt`
- `app/src/main/java/com/example/data/AppDatabase.kt`
- `app/src/main/java/com/example/data/MessageDao.kt`
- `app/src/main/java/com/example/data/MessageRepository.kt`
- `app/src/main/java/com/example/data/AttachmentStore.kt`（新增）
- `app/src/main/java/com/example/service/NotificationContentExtractor.kt`
- `app/src/main/java/com/example/service/TestMessageSimulator.kt`
- `app/src/main/java/com/example/LinePreviewApp.kt`
- `app/src/main/java/com/example/ui/screens/ConversationDetailScreen.kt`
- `app/src/main/java/com/example/ui/components/AttachmentImage.kt`（新增）
- `app/build.gradle.kts`
- `app/src/test/java/com/example/ExampleRobolectricTest.kt`

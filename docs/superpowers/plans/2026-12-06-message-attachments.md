# 歷史訊息照片與貼圖擷取實作計畫

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 從 LINE／LINE WORKS 通知擷取可取得的照片與貼圖，保存到 App 私有空間，並在歷史訊息詳情頁顯示與全螢幕檢視。

**Architecture:** 擴充 `MessageRecord` 與 Room schema 保存附件中介資料；新增 `AttachmentStore` 負責解碼、壓縮、寫檔與清理；`NotificationContentExtractor` 從 `MessagingStyle.dataUri` 與 BigPictureStyle 取得媒體；`MessageRepository` 在寫入、去重、裁切與刪除時同步處理檔案；Compose 使用 Coil 顯示附件。

**Tech Stack:** Kotlin、Room、Coroutines、Jetpack Compose、Coil 2.7、Robolectric。

## Global Constraints

- 全部 UI 文案使用繁體中文。
- 不新增任何儲存、相簿或網路權限。
- 圖片只存 App 私有目錄 `filesDir/attachments`。
- 只處理 `image/*`，不處理影片、語音、檔案。
- 通知沒有媒體時，保留原本文字，不顯示空白。
- 首頁、懸浮氣泡、預覽通知不顯示圖片。
- 既有 37 項測試必須全數通過。
- 資料庫版本 2 → 3，必須提供 Migration，不可清空使用者資料。

---

### Task 1: 資料模型與資料庫 Migration

**Files:**
- Modify: `app/src/main/java/com/example/data/MessageRecord.kt`
- Modify: `app/src/main/java/com/example/data/AppDatabase.kt`
- Test: `app/src/test/java/com/example/ExampleRobolectricTest.kt`

**Interfaces:**
- Produces: `AttachmentKind.PHOTO`, `AttachmentKind.STICKER`
- Produces: `MessageRecord.attachmentPath: String?`, `attachmentHash: String?`, `attachmentMimeType: String?`, `attachmentKind: AttachmentKind?`, `attachmentWidth: Int`, `attachmentHeight: Int`

- [ ] **Step 1: 寫失敗測試**

在 `ExampleRobolectricTest` 新增：

```kotlin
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
```

- [ ] **Step 2: 執行測試確認失敗**

Run: `./gradlew testDebugUnitTest --tests "*messageRecordStoresAttachmentMetadata*" --no-daemon`
Expected: 編譯失敗，`AttachmentKind` 與新欄位不存在。

- [ ] **Step 3: 修改 `MessageRecord.kt`**

```kotlin
enum class AttachmentKind {
    PHOTO,
    STICKER,
}

@Entity(
    tableName = "message_records",
    indices = [
        Index(value = ["conversationKey"]),
        Index(value = ["timestamp"]),
    ],
)
data class MessageRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationKey: String,
    val source: AppSource,
    val senderName: String,
    val subSender: String? = null,
    val messageText: String,
    val packageName: String,
    val timestamp: Long,
    val isRead: Boolean = false,
    val isGroupChat: Boolean = false,
    val attachmentPath: String? = null,
    val attachmentHash: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentKind: AttachmentKind? = null,
    val attachmentWidth: Int = 0,
    val attachmentHeight: Int = 0,
)

class AttachmentKindConverter {
    @TypeConverter
    fun fromAttachmentKind(kind: AttachmentKind?): String? = kind?.name

    @TypeConverter
    fun toAttachmentKind(value: String?): AttachmentKind? =
        value?.let { name -> AttachmentKind.entries.firstOrNull { it.name == name } }
}
```

- [ ] **Step 4: 修改 `AppDatabase.kt`**

```kotlin
@Database(
    entities = [MessageRecord::class, ChatControlEntity::class],
    version = 3,
    exportSchema = false,
)
@TypeConverters(AppSourceConverter::class, AttachmentKindConverter::class)
abstract class AppDatabase : RoomDatabase() {
    // ...

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentPath TEXT")
            db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentHash TEXT")
            db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentMimeType TEXT")
            db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentKind TEXT")
            db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentWidth INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentHeight INTEGER NOT NULL DEFAULT 0")
        }
    }

    fun getInstance(context: Context): AppDatabase {
        return INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "line_preview_local.db",
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
                .also { INSTANCE = it }
        }
    }
}
```

- [ ] **Step 5: 執行測試確認通過**

Run: `./gradlew testDebugUnitTest --tests "*messageRecordStoresAttachmentMetadata*" --no-daemon`
Expected: PASS。

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/example/data/MessageRecord.kt app/src/main/java/com/example/data/AppDatabase.kt app/src/test/java/com/example/ExampleRobolectricTest.kt
git commit -m "feat: add attachment metadata to message records"
```

---

### Task 2: AttachmentStore 圖片保存

**Files:**
- Create: `app/src/main/java/com/example/data/AttachmentStore.kt`
- Test: `app/src/test/java/com/example/ExampleRobolectricTest.kt`

**Interfaces:**
- Produces: `IncomingAttachment(bitmap, uri, mimeType, kind, width, height)`
- Produces: `PreparedAttachment(bytes, mimeType, kind, width, height, hash, fallbackText)`
- Produces: `AttachmentStore(context, dir)`
- Produces: `prepare(incoming): PreparedAttachment?`、`write(prepared): String?`、`delete(path)`、`deleteAll(paths)`、`clear()`、`pruneOrphans(referencedPaths)`、`file(path): File?`

- [ ] **Step 1: 寫失敗測試**

```kotlin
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
```

- [ ] **Step 2: 執行測試確認失敗**

Run: `./gradlew testDebugUnitTest --tests "*attachmentStoreCompressesPhotoAndKeepsStickerAlpha*" --no-daemon`
Expected: 編譯失敗，`AttachmentStore` 不存在。

- [ ] **Step 3: 建立 `AttachmentStore.kt`**

```kotlin
package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class IncomingAttachment(
    val bitmap: Bitmap? = null,
    val uri: Uri? = null,
    val mimeType: String? = null,
    val kind: AttachmentKind = AttachmentKind.PHOTO,
    val width: Int = 0,
    val height: Int = 0,
)

data class PreparedAttachment(
    val bytes: ByteArray,
    val mimeType: String,
    val kind: AttachmentKind,
    val width: Int,
    val height: Int,
    val hash: String,
    val fallbackText: String,
)

class AttachmentStore(
    private val context: Context,
    private val dir: File,
) {
    init {
        dir.mkdirs()
    }

    suspend fun prepare(incoming: IncomingAttachment): PreparedAttachment? = withContext(Dispatchers.IO) {
        val bitmap = incoming.bitmap ?: incoming.uri?.let(::decodeUri) ?: return@withContext null
        val kind = resolveKind(incoming, bitmap)
        val maxSize = if (kind == AttachmentKind.STICKER) 512 else 1600
        val scaled = downscale(bitmap, maxSize)
        val hasAlpha = kind == AttachmentKind.STICKER || scaled.hasAlpha()
        val format = if (hasAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        var bytes = compress(scaled, format, 85)
        if (bytes == null && format == Bitmap.CompressFormat.JPEG) return@withContext null
        if (bytes != null && bytes.size > MAX_BYTES && format == Bitmap.CompressFormat.JPEG) {
            bytes = compress(scaled, format, 70)
        }
        if (bytes == null || bytes.size > MAX_BYTES) return@withContext null
        PreparedAttachment(
            bytes = bytes,
            mimeType = if (format == Bitmap.CompressFormat.PNG) "image/png" else "image/jpeg",
            kind = kind,
            width = scaled.width,
            height = scaled.height,
            hash = sha256(bytes),
            fallbackText = if (kind == AttachmentKind.STICKER) "貼圖" else "照片",
        )
    }

    suspend fun write(prepared: PreparedAttachment): String? = withContext(Dispatchers.IO) {
        val extension = if (prepared.mimeType == "image/png") "png" else "jpg"
        val name = "${UUID.randomUUID()}.$extension"
        runCatching {
            dir.mkdirs()
            File(dir, name).writeBytes(prepared.bytes)
        }.getOrNull()?.let { name }
    }

    suspend fun delete(path: String) = withContext(Dispatchers.IO) {
        file(path)?.delete()
        Unit
    }

    suspend fun deleteAll(paths: Collection<String>) = withContext(Dispatchers.IO) {
        paths.forEach { file(it)?.delete() }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
    }

    suspend fun pruneOrphans(referencedPaths: Set<String>) = withContext(Dispatchers.IO) {
        dir.listFiles()
            ?.filter { it.isFile && it.name !in referencedPaths }
            ?.forEach { it.delete() }
    }

    fun file(path: String): File? {
        if (path.isBlank()) return null
        val target = File(dir, path)
        val base = dir.canonicalFile
        val resolved = target.canonicalFile
        return resolved.takeIf { it.path.startsWith(base.path) }
    }

    private fun resolveKind(incoming: IncomingAttachment, bitmap: Bitmap): AttachmentKind {
        if (incoming.kind == AttachmentKind.STICKER && bitmap.hasAlpha()) return AttachmentKind.STICKER
        return AttachmentKind.PHOTO
    }

    private fun decodeUri(uri: Uri): Bitmap? {
        if (uri.scheme !in setOf("content", "file", "android.resource")) return null
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_SOURCE_BYTES) return@use null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        }.getOrNull() ?: return null
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
    }

    private fun downscale(source: Bitmap, maxSize: Int): Bitmap {
        if (source.width <= maxSize && source.height <= maxSize) return source
        val scale = minOf(maxSize.toFloat() / source.width, maxSize.toFloat() / source.height)
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }

    private fun compress(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val source = if (format == Bitmap.CompressFormat.JPEG && bitmap.hasAlpha()) {
            Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { flattened ->
                Canvas(flattened).apply {
                    drawColor(Color.WHITE)
                    drawBitmap(bitmap, null, Rect(0, 0, flattened.width, flattened.height), null)
                }
            }
        } else {
            bitmap
        }
        val success = runCatching { source.compress(format, quality, output) }.getOrDefault(false)
        return if (success) output.toByteArray() else null
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    companion object {
        private const val MAX_BYTES = 4 * 1024 * 1024
        private const val MAX_SOURCE_BYTES = 20 * 1024 * 1024
    }
}
```

- [ ] **Step 4: 執行測試確認通過**

Run: `./gradlew testDebugUnitTest --tests "*attachmentStoreCompressesPhotoAndKeepsStickerAlpha*" --no-daemon`
Expected: PASS。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/example/data/AttachmentStore.kt app/src/test/java/com/example/ExampleRobolectricTest.kt
git commit -m "feat: add attachment store with compression and cleanup"
```

---

### Task 3: 通知擷取照片與貼圖

**Files:**
- Modify: `app/src/main/java/com/example/data/MessageRepository.kt`
- Modify: `app/src/main/java/com/example/service/NotificationContentExtractor.kt`
- Test: `app/src/test/java/com/example/ExampleRobolectricTest.kt`

**Interfaces:**
- Consumes: `IncomingAttachment`、`AttachmentKind`
- Produces: `IncomingMessagePayload.attachment: IncomingAttachment?`

- [ ] **Step 1: 擴充 payload**

```kotlin
data class IncomingMessagePayload(
    val source: AppSource,
    val senderName: String,
    val subSender: String? = null,
    val messageText: String,
    val packageName: String,
    val timestamp: Long,
    val isGroupChat: Boolean = false,
    val fromMultiLineStyle: Boolean = false,
    val attachment: IncomingAttachment? = null,
)
```

- [ ] **Step 2: 寫失敗測試**

```kotlin
@Test
fun extractorReadsMessagingStyleImageDataUri() {
    val sender = Person.Builder().setName("林小安").build()
    val message = NotificationCompat.MessagingStyle.Message(
        "照片",
        1_000L,
        sender,
    ).setData("image/png", Uri.parse("content://test/photo.png"))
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
    val attachment = extracted!!.payloads.single().attachment
    assertNotNull(attachment)
    assertEquals("image/png", attachment!!.mimeType)
    assertEquals("content://test/photo.png", attachment.uri.toString())
}

@Test
fun extractorReadsBigPictureFallbackAndFillsEmptyText() {
    val sender = Person.Builder().setName("林小安").build()
    val style = NotificationCompat.MessagingStyle(sender)
        .addMessage("", 1_000L, sender)
    val picture = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
    val notification = NotificationCompat.Builder(context, "test")
        .setSmallIcon(R.drawable.ic_notification_preview)
        .setContentTitle("林小安")
        .setStyle(
            NotificationCompat.BigPictureStyle()
                .bigPicture(picture)
                .setSummaryText("照片"),
        )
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
    assertNotNull(payload.attachment?.bitmap)
}
```

注意：BigPictureStyle 與 MessagingStyle 不能同時套用在同一顆通知；第二個測試請改成只用 MessagingStyle，並把 `EXTRA_PICTURE` 手動塞進 extras：

```kotlin
val style = NotificationCompat.MessagingStyle(sender).addMessage("", 1_000L, sender)
val notification = NotificationCompat.Builder(context, "test")
    .setSmallIcon(R.drawable.ic_notification_preview)
    .setContentTitle("林小安")
    .setStyle(style)
    .build()
notification.extras.putParcelable(Notification.EXTRA_PICTURE, picture)
notification.extras.putString(Notification.EXTRA_TEMPLATE, "android.app.Notification\$BigPictureStyle")
```

- [ ] **Step 3: 執行測試確認失敗**

Run: `./gradlew testDebugUnitTest --tests "*extractorReadsMessagingStyleImageDataUri*" --no-daemon`
Expected: 失敗，`attachment` 為 null 或編譯錯誤。

- [ ] **Step 4: 修改 `NotificationContentExtractor.kt`**

新增常數與工具：

```kotlin
private val photoPlaceholderRegex = Regex(
    """^(照片|圖片|相片|影像|photo|image|picture|sent a photo|sent a picture|傳送了照片|已傳送照片|傳送了一張照片)$""",
    RegexOption.IGNORE_CASE,
)
private val stickerPlaceholderRegex = Regex(
    """^(貼圖|表情貼|sticker|sent a sticker|傳送了貼圖|已傳送貼圖)$""",
    RegexOption.IGNORE_CASE,
)

private fun attachmentKindForText(text: String): AttachmentKind? = when {
    stickerPlaceholderRegex.matches(text.trim()) -> AttachmentKind.STICKER
    photoPlaceholderRegex.matches(text.trim()) -> AttachmentKind.PHOTO
    else -> null
}

private fun isImageMime(mime: String?): Boolean = mime?.startsWith("image/", ignoreCase = true) == true
```

在 `messagingStyle.messages.mapNotNull` 內，改成先讀附件再判斷文字：

```kotlin
val rawMsgText = msg.text?.toString()?.trim().orEmpty()
val dataUri = msg.dataUri
val dataMime = msg.dataMimeType
val attachmentKind = attachmentKindForText(rawMsgText)
val attachment = if (dataUri != null && (isImageMime(dataMime) || dataMime == null)) {
    IncomingAttachment(
        uri = dataUri,
        mimeType = dataMime,
        kind = attachmentKind ?: AttachmentKind.PHOTO,
    )
} else {
    null
}
if (rawMsgText.isEmpty() && attachment == null) return@mapNotNull null
if (isIgnoredText(rawMsgText)) return@mapNotNull null
val cleanText = rawMsgText.ifEmpty {
    if (attachment?.kind == AttachmentKind.STICKER) "貼圖" else "照片"
}
```

最後建立 payload 時加入 `attachment = attachment`。

新增 BigPicture 備援：

```kotlin
private fun attachNotificationPicture(
    notification: Notification,
    payloads: List<IncomingMessagePayload>,
): List<IncomingMessagePayload> {
    val extras = notification.extras ?: return payloads
    val template = extras.getString(Notification.EXTRA_TEMPLATE).orEmpty()
    if (!template.contains("BigPictureStyle", ignoreCase = true)) return payloads
    val picture = extras.getParcelable<Bitmap>(Notification.EXTRA_PICTURE) ?: return payloads
    val targetIndex = payloads.indexOfLast { payload ->
        payload.attachment == null && attachmentKindForText(payload.messageText) != null
    }.takeIf { it >= 0 } ?: payloads.singleIndexOrNull()?.takeIf { payloads[it].attachment == null } ?: return payloads
    return payloads.toMutableList().also { list ->
        val target = list[targetIndex]
        list[targetIndex] = target.copy(
            messageText = target.messageText.ifEmpty {
                if (attachmentKindForText(target.messageText) == AttachmentKind.STICKER) "貼圖" else "照片"
            },
            attachment = IncomingAttachment(
                bitmap = picture,
                mimeType = "image/jpeg",
                kind = attachmentKindForText(target.messageText) ?: AttachmentKind.PHOTO,
            ),
        )
    }
}

private fun List<*>.singleIndexOrNull(): Int? = if (size == 1) 0 else null
```

在每個 `return ExtractedNotificationResult(...)` 前套用 `attachNotificationPicture(notification, payloads)`；Fallback 單則路徑也要套用。

- [ ] **Step 5: 執行測試確認通過**

Run: `./gradlew testDebugUnitTest --tests "*extractorReads*" --no-daemon`
Expected: PASS。

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/example/data/MessageRepository.kt app/src/main/java/com/example/service/NotificationContentExtractor.kt app/src/test/java/com/example/ExampleRobolectricTest.kt
git commit -m "feat: extract photos and stickers from notifications"
```

---

### Task 4: Repository 寫入、去重與清理

**Files:**
- Modify: `app/src/main/java/com/example/data/MessageDao.kt`
- Modify: `app/src/main/java/com/example/data/MessageRepository.kt`
- Test: `app/src/test/java/com/example/ExampleRobolectricTest.kt`

**Interfaces:**
- Consumes: `AttachmentStore`、`PreparedAttachment`
- Produces: `MessageRepository(..., attachmentStore: AttachmentStore? = null)`
- Produces: `MessageRepository.pruneOrphanAttachments()`
- Produces: `MessageDao.insertAndTrim(...): List<String>`

- [ ] **Step 1: 修改 DAO**

```kotlin
@Query("SELECT attachmentPath FROM message_records WHERE conversationKey = :conversationKey AND attachmentPath IS NOT NULL")
suspend fun getAttachmentPathsForConversation(conversationKey: String): List<String>

@Query("SELECT attachmentPath FROM message_records WHERE timestamp < :cutoffTimestamp AND attachmentPath IS NOT NULL")
suspend fun getAttachmentPathsOlderThan(cutoffTimestamp: Long): List<String>

@Query(
    """
    SELECT attachmentPath FROM message_records
    WHERE attachmentPath IS NOT NULL
      AND id NOT IN (
          SELECT id FROM message_records
          ORDER BY timestamp DESC, id DESC
          LIMIT :maxCount
      )
    """,
)
suspend fun getAttachmentPathsBeyondLimit(maxCount: Int): List<String>

@Query("SELECT attachmentPath FROM message_records WHERE attachmentPath IS NOT NULL")
suspend fun getAllAttachmentPaths(): List<String>

@Query(
    """
    UPDATE message_records
    SET attachmentPath = :path,
        attachmentHash = :hash,
        attachmentMimeType = :mimeType,
        attachmentKind = :kind,
        attachmentWidth = :width,
        attachmentHeight = :height
    WHERE id = :id
    """,
)
suspend fun updateAttachment(
    id: Long,
    path: String,
    hash: String,
    mimeType: String,
    kind: String,
    width: Int,
    height: Int,
)

@Transaction
suspend fun insertAndTrim(
    records: List<MessageRecord>,
    maxCount: Int = MAX_RETAINED_MESSAGES,
): List<String> {
    if (records.isEmpty()) return emptyList()
    insertAll(records)
    val removedPaths = getAttachmentPathsBeyondLimit(maxCount)
    trimToMaxCount(maxCount)
    return removedPaths
}
```

- [ ] **Step 2: 寫失敗測試**

```kotlin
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
```

- [ ] **Step 3: 執行測試確認失敗**

Run: `./gradlew testDebugUnitTest --tests "*repositorySavesAttachmentAndDeletesFileWithConversation*" --no-daemon`
Expected: 編譯失敗，`attachmentStore` 參數不存在。

- [ ] **Step 4: 修改 `MessageRepository`**

在建構子加入：

```kotlin
private val attachmentStore: AttachmentStore? = null,
```

在 `recordIncomingBatch` 迴圈內：

```kotlin
val prepared = payload.attachment?.let { attachmentStore?.prepare(it) }
val cleanText = payload.messageText.trim().ifEmpty {
    prepared?.fallbackText ?: ""
}
if (cleanText.isEmpty()) continue
val cleanSub = payload.subSender?.trim()?.takeIf { it.isNotEmpty() }

val matchingExisting = existingRecent.firstOrNull { existing ->
    existing.messageText == cleanText &&
        existing.subSender == cleanSub &&
        when {
            prepared == null -> true
            existing.attachmentHash != null -> existing.attachmentHash == prepared.hash
            else -> true
        }
}

if (matchingExisting != null) {
    if (prepared != null && matchingExisting.attachmentHash == null && attachmentStore != null) {
        val path = attachmentStore.write(prepared)
        if (path != null) {
            messageDao.updateAttachment(
                id = matchingExisting.id,
                path = path,
                hash = prepared.hash,
                mimeType = prepared.mimeType,
                kind = prepared.kind.name,
                width = prepared.width,
                height = prepared.height,
            )
        }
    }
    continue
}

val isDuplicate = existingRecent.any { existing ->
    existing.messageText == cleanText &&
        existing.subSender == cleanSub &&
        prepared != null &&
        existing.attachmentHash == prepared.hash
} || toInsert.any { pending ->
    pending.messageText == cleanText &&
        pending.subSender == cleanSub &&
        kotlin.math.abs(payload.timestamp - pending.timestamp) <= 1_000L &&
        (prepared == null || pending.attachmentHash == prepared.hash)
}

if (!isDuplicate) {
    val path = prepared?.let { attachmentStore?.write(it) }
    toInsert.add(
        MessageRecord(
            // ...既有欄位...
            attachmentPath = path,
            attachmentHash = prepared?.hash,
            attachmentMimeType = prepared?.mimeType,
            attachmentKind = prepared?.kind,
            attachmentWidth = prepared?.width ?: 0,
            attachmentHeight = prepared?.height ?: 0,
        ),
    )
}
```

`insertAndTrim` 回傳值改為接收被刪除的路徑：

```kotlin
val removedPaths = messageDao.insertAndTrim(toInsert, MessageDao.MAX_RETAINED_MESSAGES)
attachmentStore?.deleteAll(removedPaths)
```

`deleteConversation`：

```kotlin
suspend fun deleteConversation(conversationKey: String) {
    val paths = messageDao.getAttachmentPathsForConversation(conversationKey)
    messageDao.deleteConversation(conversationKey)
    chatControlDao.deleteByKey(conversationKey)
    pendingIntentStore.remove(conversationKey)
    attachmentStore?.deleteAll(paths)
}
```

`purgeExpiredMessages`：

```kotlin
suspend fun purgeExpiredMessages(retentionHours: Int, nowMillis: Long = System.currentTimeMillis()): Int {
    if (retentionHours <= 0) return 0
    val cutoff = nowMillis - retentionHours * 3_600_000L
    val paths = messageDao.getAttachmentPathsOlderThan(cutoff)
    val deleted = messageDao.deleteOlderThan(cutoff)
    attachmentStore?.deleteAll(paths)
    return deleted
}
```

`clearAllHistory`：

```kotlin
suspend fun clearAllHistory() {
    val paths = messageDao.getAllAttachmentPaths()
    messageDao.deleteAll()
    chatControlDao.deleteAll()
    pendingIntentStore.clear()
    attachmentStore?.clear()
}
```

新增：

```kotlin
suspend fun getAllAttachmentPaths(): List<String> = messageDao.getAllAttachmentPaths()

suspend fun pruneOrphanAttachments() {
    val store = attachmentStore ?: return
    store.pruneOrphans(messageDao.getAllAttachmentPaths().toSet())
}
```

- [ ] **Step 5: 執行測試確認通過**

Run: `./gradlew testDebugUnitTest --tests "*repositorySavesAttachment*" --no-daemon`
Expected: PASS。

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/example/data/MessageDao.kt app/src/main/java/com/example/data/MessageRepository.kt app/src/test/java/com/example/ExampleRobolectricTest.kt
git commit -m "feat: persist attachments and clean files with history"
```

---

### Task 5: App wiring 與測試圖片

**Files:**
- Modify: `app/src/main/java/com/example/LinePreviewApp.kt`
- Modify: `app/src/main/java/com/example/service/TestMessageSimulator.kt`
- Modify: `app/src/main/java/com/example/ui/MainViewModel.kt`

**Interfaces:**
- Consumes: `AttachmentStore`
- Produces: `LinePreviewApp.attachmentStore`

- [ ] **Step 1: 修改 `LinePreviewApp`**

```kotlin
val attachmentStore: AttachmentStore by lazy {
    AttachmentStore(this, File(filesDir, "attachments"))
}
val messageRepository: MessageRepository by lazy {
    MessageRepository(
        messageDao = database.messageDao(),
        chatControlDao = database.chatControlDao(),
        pendingIntentStore = pendingIntentStore,
        attachmentStore = attachmentStore,
    )
}
```

- [ ] **Step 2: 在 `MainViewModel.init` 加入孤兒清理**

```kotlin
init {
    purgeExpiredMessagesFromPrefs()
    viewModelScope.launch { messageRepository.pruneOrphanAttachments() }
}
```

- [ ] **Step 3: 在測試訊息加入一張照片**

在 `TestMessageSimulator` 新增：

```kotlin
private fun buildSamplePhoto(): Bitmap {
    val bitmap = Bitmap.createBitmap(960, 640, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.rgb(230, 241, 255))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(66, 133, 244)
    }
    canvas.drawCircle(180f, 200f, 90f, paint)
    paint.color = Color.rgb(15, 157, 88)
    canvas.drawRect(320f, 100f, 820f, 300f, paint)
    paint.color = Color.rgb(50, 50, 50)
    paint.textSize = 56f
    canvas.drawText("測試照片", 360f, 500f, paint)
    return bitmap
}
```

在 `sendStationSampleBurst` 的 payload 最後加入：

```kotlin
IncomingMessagePayload(
    source = source,
    senderName = sender,
    messageText = "照片",
    packageName = source.primaryPackageName,
    timestamp = now,
    isGroupChat = false,
    attachment = IncomingAttachment(
        bitmap = buildSamplePhoto(),
        mimeType = "image/jpeg",
        kind = AttachmentKind.PHOTO,
    ),
),
```

並把原本 `now` 的訊息時間往前移，避免同一時間：

```kotlin
timestamp = now - 2_000L,
```

- [ ] **Step 4: 編譯確認**

Run: `./gradlew compileDebugKotlin --no-daemon`
Expected: BUILD SUCCESSFUL。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/example/LinePreviewApp.kt app/src/main/java/com/example/ui/MainViewModel.kt app/src/main/java/com/example/service/TestMessageSimulator.kt
git commit -m "feat: wire attachment store and add sample photo"
```

---

### Task 6: 歷史畫面顯示與全螢幕檢視

**Files:**
- Modify: `app/build.gradle.kts`
- Create: `app/src/main/java/com/example/ui/components/AttachmentImage.kt`
- Modify: `app/src/main/java/com/example/ui/screens/ConversationDetailScreen.kt`
- Test: `app/src/test/java/com/example/ExampleRobolectricTest.kt`

**Interfaces:**
- Consumes: `MessageRecord.attachmentPath`、`attachmentKind`、`attachmentWidth`、`attachmentHeight`
- Produces: `MessageAttachmentBubble(msg, onOpen, modifier)`
- Produces: `AttachmentViewerDialog(msg, onDismiss)`

- [ ] **Step 1: 啟用 Coil**

把 `app/build.gradle.kts` 的：

```kotlin
// implementation(libs.coil.compose)
```

改為：

```kotlin
implementation(libs.coil.compose)
```

- [ ] **Step 2: 寫失敗測試**

```kotlin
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
```

- [ ] **Step 3: 執行測試確認失敗**

Run: `./gradlew testDebugUnitTest --tests "*detailScreenShowsAttachmentAndHidesPlaceholderText*" --no-daemon`
Expected: 失敗，找不到 `chat_attachment_1`。

- [ ] **Step 4: 建立 `AttachmentImage.kt`**

```kotlin
package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.AttachmentKind
import com.example.data.MessageRecord
import java.io.File

@Composable
fun MessageAttachmentBubble(
    msg: MessageRecord,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val file = rememberAttachmentFile(msg.attachmentPath) ?: return
    val isSticker = msg.attachmentKind == AttachmentKind.STICKER
    val shape = if (isSticker) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp)
    val targetModifier = if (isSticker) {
        Modifier
            .sizeIn(maxWidth = 140.dp, maxHeight = 140.dp)
            .clickable(onClick = onOpen)
    } else {
        Modifier
            .sizeIn(maxWidth = 240.dp, maxHeight = 320.dp)
            .clip(shape)
            .clickable(onClick = onOpen)
    }
    Box(
        modifier = modifier.then(targetModifier),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = file,
            contentDescription = "附件圖片",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun AttachmentViewerDialog(
    msg: MessageRecord,
    onDismiss: () -> Unit,
) {
    val file = rememberAttachmentFile(msg.attachmentPath) ?: return
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(16.dp),
        ) {
            AsyncImage(
                model = file,
                contentDescription = "附件預覽",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "關閉",
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
private fun rememberAttachmentFile(path: String?): File? {
    val context = LocalContext.current
    return androidx.compose.runtime.remember(path) {
        path?.let { File(context.filesDir, "attachments/$it").takeIf { file -> file.exists() } }
    }
}
```

注意：`MessageAttachmentBubble` 的 `return` 在 Composable 內需改用：

```kotlin
val file = rememberAttachmentFile(msg.attachmentPath)
if (file == null) return
```

並在檔案不存在時由呼叫端顯示文字，因此請把 `file == null` 的判斷留在 `ConversationDetailScreen`，`MessageAttachmentBubble` 只負責有檔案的情境。

- [ ] **Step 5: 修改 `ConversationDetailScreen`**

新增 state：

```kotlin
var viewerMessage by remember { mutableStateOf<MessageRecord?>(null) }
```

在 `LineChatBubbleRow` 參數加入：

```kotlin
onOpenAttachment: (() -> Unit)? = null,
```

計算：

```kotlin
val attachmentFile = remember(msg.attachmentPath) {
    msg.attachmentPath?.let { path ->
        File(LocalContext.current.filesDir, "attachments/$path").takeIf { it.exists() }
    }
}
val hidesPlaceholder = attachmentFile != null &&
    (msg.attachmentKind == AttachmentKind.PHOTO || msg.attachmentKind == AttachmentKind.STICKER) &&
    msg.messageText.trim() in setOf("照片", "圖片", "相片", "貼圖", "Sticker", "Photo")
```

氣泡內容改成：

```kotlin
if (attachmentFile != null) {
    Column {
        MessageAttachmentBubble(
            msg = msg,
            onOpen = onOpenAttachment ?: {},
            modifier = Modifier.testTag("chat_attachment_${msg.id}"),
        )
        if (!hidesPlaceholder && msg.messageText.isNotBlank()) {
            Text(
                text = msg.messageText,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp),
                color = bubbleTextColor,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
} else {
    Text(
        text = msg.messageText,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp),
        color = bubbleTextColor,
    )
}
```

照片氣泡的背景與 padding 保留；貼圖則不套用氣泡背景。最簡單做法是在 `LineChatBubbleRow` 內先判斷 `isStickerAttachment`，貼圖時使用 `Box` 直接放 `MessageAttachmentBubble`，不套 `bubbleBackground`、`shadow`、`border`、`combinedClickable` 的複製行為，只保留 `onOpenAttachment`。

在 `itemsIndexed` 呼叫 `LineChatBubbleRow` 時加入：

```kotlin
onOpenAttachment = {
    if (msg.attachmentPath != null) viewerMessage = msg
},
```

在 `Column` 結尾、`LazyColumn` 之後加入：

```kotlin
viewerMessage?.let { message ->
    AttachmentViewerDialog(
        msg = message,
        onDismiss = { viewerMessage = null },
    )
}
```

為 Dialog 加上 testTag：在 `AttachmentViewerDialog` 的 `Box` 加上 `.testTag("attachment_viewer")`，關閉按鈕加上 `.testTag("attachment_viewer_close")`。

- [ ] **Step 6: 執行測試確認通過**

Run: `./gradlew testDebugUnitTest --tests "*detailScreenShowsAttachmentAndHidesPlaceholderText*" --no-daemon`
Expected: PASS。

- [ ] **Step 7: Commit**

```bash
git add app/build.gradle.kts app/src/main/java/com/example/ui/components/AttachmentImage.kt app/src/main/java/com/example/ui/screens/ConversationDetailScreen.kt app/src/test/java/com/example/ExampleRobolectricTest.kt
git commit -m "feat: show message attachments and full screen viewer"
```

---

### Task 7: 完整驗證

- [ ] **Step 1: 執行所有單元測試**

Run: `./gradlew testDebugUnitTest --no-daemon`
Expected: BUILD SUCCESSFUL，0 failures，0 errors。

- [ ] **Step 2: 建置 Debug APK 驗證編譯**

Run: `./gradlew assembleDebug --no-daemon`
Expected: BUILD SUCCESSFUL。

- [ ] **Step 3: 手動驗證清單**

1. 開啟 App → 隱私與設定 → 預覽效果測試 → 測試 LINE。
2. 進入「林小安」歷史訊息，確認看到「測試照片」圖片。
3. 點圖片，確認全螢幕檢視可開啟與關閉。
4. 長按圖片氣泡，確認可複製文字。
5. 刪除該對話，確認圖片檔已從 `filesDir/attachments` 消失。
6. 用真實 LINE 圖片訊息測試；若通知沒有圖片，確認仍顯示「照片」文字。

- [ ] **Step 4: 最終 Commit**

```bash
git add -A
git commit -m "feat: capture and display photo and sticker attachments"
```

package com.example.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import java.io.File
import java.io.FileOutputStream

/**
 * 訊息截圖的擷取與儲存工具。
 */
object MessageScreenshot {

    /**
     * 把 [view] 目前畫面繪製成 Bitmap，並裁切成 [region]（view 座標，單位 px）。
     *
     * 使用 View 的軟體繪製（[View.draw]），因此不會把其他視窗
     * （例如覆蓋層對話框）一起拍進去。
     */
    fun captureRegion(view: View, region: android.graphics.Rect): Bitmap? {
        if (view.width <= 0 || view.height <= 0) return null
        val safe = android.graphics.Rect(region)
        safe.left = safe.left.coerceIn(0, view.width - 1)
        safe.top = safe.top.coerceIn(0, view.height - 1)
        safe.right = safe.right.coerceIn(safe.left + 1, view.width)
        safe.bottom = safe.bottom.coerceIn(safe.top + 1, view.height)
        if (safe.width() <= 0 || safe.height() <= 0) return null

        val full = runCatching {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        }.getOrNull() ?: return null

        runCatching {
            view.draw(Canvas(full))
        }.onFailure {
            full.recycle()
            return null
        }

        return runCatching {
            Bitmap.createBitmap(full, safe.left, safe.top, safe.width(), safe.height())
        }.getOrNull()?.also {
            if (it !== full) full.recycle()
        }
    }

    /**
     * 把 Bitmap 存成 PNG。
     *
     * - Android 10 以上：寫入 MediaStore 的 Pictures/LinePreview，會出現在相簿中。
     * - Android 9 以下：寫入 App 專屬外部目錄（不需額外權限）。
     *
     * @return 儲存後的 Uri；失敗時回傳 null。
     */
    fun saveToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String = "linepreview_${System.currentTimeMillis()}.png",
    ): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/LinePreview",
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = runCatching {
                resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            }.getOrNull() ?: return null

            val written = runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: false
            }.getOrDefault(false)

            if (!written) {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            runCatching { resolver.update(uri, values, null, null) }
            uri
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                "LinePreview",
            )
            if (!dir.exists() && !dir.mkdirs()) return null
            val file = File(dir, fileName)
            val ok = runCatching {
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }.isSuccess
            if (ok) Uri.fromFile(file) else null
        }
    }
}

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.AttachmentKind
import com.example.data.MessageRecord
import java.io.File

/** Resolves an attachment file inside the App private attachment directory. */
fun resolveAttachmentFile(context: android.content.Context, path: String?): File? {
    if (path.isNullOrBlank()) return null
    val dir = File(context.filesDir, "attachments")
    val file = File(dir, path)
    return if (file.exists()) file else null
}

@Composable
fun MessageAttachmentBubble(
    msg: MessageRecord,
    file: File,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSticker = msg.attachmentKind == AttachmentKind.STICKER
    if (isSticker) {
        AsyncImage(
            model = file,
            contentDescription = "貼圖",
            contentScale = ContentScale.Fit,
            modifier = modifier
                .sizeIn(maxWidth = 140.dp, maxHeight = 140.dp)
                .clickable(onClick = onOpen),
        )
        return
    }

    val ratio = remember(msg.attachmentWidth, msg.attachmentHeight) {
        val width = msg.attachmentWidth
        val height = msg.attachmentHeight
        if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 4f / 3f
    }
    val widthDp = 240.dp
    val heightDp = (widthDp.value / ratio).coerceIn(120f, 320f).dp

    AsyncImage(
        model = file,
        contentDescription = "照片",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .sizeIn(maxWidth = widthDp, maxHeight = 320.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen),
    )
}

@Composable
fun AttachmentViewerDialog(
    file: File,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(16.dp)
                .testTag("attachment_viewer"),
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
                    .padding(8.dp)
                    .testTag("attachment_viewer_close"),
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
fun rememberAttachmentFile(path: String?): File? {
    val context = LocalContext.current
    return remember(path) { resolveAttachmentFile(context, path) }
}

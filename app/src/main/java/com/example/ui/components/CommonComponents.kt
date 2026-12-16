package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppSource
import com.example.ui.PermissionStatus
import com.example.ui.theme.LocalBrandColors
import com.example.ui.theme.MonoCounterStyle
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

// 首字母底色：以綠色系為主，與 App 的綠色品牌調一致
private val AvatarPalette = listOf(
    Color(0xFF0F766E),
    Color(0xFF15803D),
    Color(0xFF047857),
    Color(0xFF0D9488),
    Color(0xFF4D7C0F),
    Color(0xFFB45309),
    Color(0xFF0369A1),
    Color(0xFF7C3AED),
)

@Composable
fun ThreeDotsMenuButton(
    masterEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("open_left_drawer_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "開啟左側功能選單",
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (!masterEnabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error),
            )
        }
    }
}

@Composable
fun HelpIconButton(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    testTag: String? = null,
) {
    var showDialog by remember { mutableStateOf(false) }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.HelpOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showDialog = false },
                    modifier = Modifier.testTag("help_dialog_confirm"),
                ) {
                    Text("我知道了")
                }
            },
            shape = RoundedCornerShape(20.dp),
        )
    }

    IconButton(
        onClick = { showDialog = true },
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Icon(
            imageVector = Icons.Outlined.HelpOutline,
            contentDescription = "${title}說明",
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
fun SenderAvatar(
    bitmap: Bitmap?,
    senderName: String,
    source: AppSource,
    isGroupChat: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
) {
    val brand = LocalBrandColors.current
    val badgeColor = when {
        isGroupChat -> brand.groupAccent
        source == AppSource.LINE -> brand.lineAccent
        else -> brand.worksAccent
    }
    val fallbackBg = remember(senderName, isGroupChat) {
        if (isGroupChat) {
            brand.groupAccent
        } else {
            val idx = abs(senderName.hashCode()) % AvatarPalette.size
            AvatarPalette[idx]
        }
    }
    val initialText = remember(senderName) {
        senderName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }

    Box(
        modifier = modifier.size(size),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(if (imageBitmap != null) MaterialTheme.colorScheme.surfaceVariant else fallbackBg)
                .border(
                    width = if (isGroupChat) 1.5.dp else 0.5.dp,
                    color = if (isGroupChat) brand.groupBorder else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = if (isGroupChat) {
                        "$senderName 群組頭像"
                    } else {
                        "$senderName 大頭貼"
                    },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (isGroupChat) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = "$senderName 群組頭像",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.5f),
                )
            } else {
                Text(
                    text = initialText,
                    color = Color.White,
                    fontSize = (size.value * 0.38f).sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // 來源圓點：只在 LINE WORKS 個人訊息顯示（需要與 LINE 區分）；
        // LINE 個人訊息與群組訊息不顯示，避免在多數都是 LINE 的畫面中造成干擾。
        if (!isGroupChat && source == AppSource.LINE_WORKS) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(brand.worksAccent),
            )
        }
    }
}

@Composable
fun SourceBadge(
    source: AppSource,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    val dotColor = if (source == AppSource.LINE) brand.lineAccent else brand.worksAccent
    val containerColor = if (source == AppSource.LINE) brand.lineContainer else brand.worksContainer
    val contentColor = if (source == AppSource.LINE) brand.onLineContainer else brand.onWorksContainer

    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(8.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = source.displayName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun LocalStorageBadge(
    currentCount: Int,
    maxCount: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
            shape = RoundedCornerShape(999.dp),
        ),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(999.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = if (maxCount <= 0) "本機 $currentCount 則（不限）" else "本機 $currentCount/$maxCount",
                style = MonoCounterStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PermissionSetupBanner(
    permissionStatus: PermissionStatus,
    onRequestNotificationAccess: () -> Unit,
    onRequestPostNotification: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = brand.onWarningContainer.copy(alpha = 0.25f),
                shape = RoundedCornerShape(16.dp),
            ),
        color = brand.warningContainer,
        contentColor = brand.onWarningContainer,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "還差一步即可開始擷取連環訊息",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                HelpIconButton(
                    title = "通知權限說明",
                    description = "請授權讀取通知（僅於本機處理 LINE / LINE WORKS 通知）並允許發送展開式預覽通知。",
                    tint = brand.onWarningContainer,
                    testTag = "help_permission_banner",
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!permissionStatus.notificationListenerGranted) {
                    Button(
                        onClick = onRequestNotificationAccess,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("grant_listener_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_grant_listener),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                if (!permissionStatus.postNotificationsGranted) {
                    OutlinedButton(
                        onClick = onRequestPostNotification,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("grant_post_notif_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_grant_post_notif),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

fun formatLineChatTimestamp(timestamp: Long): String {
    val msgCal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val nowCal = Calendar.getInstance()
    val sameDay = msgCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
        msgCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
    val sameYear = msgCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)

    return when {
        sameDay -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
        sameYear -> SimpleDateFormat("MM/dd", Locale.getDefault()).format(Date(timestamp))
        else -> SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(timestamp))
    }
}

fun formatRelativeTimestamp(timestamp: Long): String {
    val msgCal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val nowCal = Calendar.getInstance()
    val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    val dateFormat = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())

    val sameDay = msgCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
        msgCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)

    return if (sameDay) {
        timeFormat.format(Date(timestamp))
    } else {
        dateFormat.format(Date(timestamp))
    }
}

fun formatDetailedTimestamp(timestamp: Long): String {
    val format = SimpleDateFormat("MM/dd HH:mm:ss", Locale.getDefault())
    return format.format(Date(timestamp))
}

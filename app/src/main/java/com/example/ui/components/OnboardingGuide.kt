package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalBrandColors

/**
 * 首次安裝的權限導覽步驟。
 */
enum class OnboardingStep {
    /** 步驟一：授予「通知讀取存取權」。 */
    NOTIFICATION_ACCESS,

    /** 步驟二：授予「允許顯示預覽通知」（Android 13+ 的通知權限）。 */
    POST_NOTIFICATIONS,

    /** 步驟三：切換到「懸浮氣泡」分頁。 */
    BUBBLE_TAB,

    /** 步驟四：授予「顯示在其他應用程式上層」。 */
    OVERLAY_PERMISSION;

    companion object {
        /**
         * 計算導覽接下來應該顯示的步驟。
         *
         * 規則：
         * - 已經授予的權限步驟會被直接略過，不會停在已完成的步驟上。
         * - 「切換到懸浮氣泡分頁」是教學步驟，只有在使用者看過之後
         *   （[alreadySeenBubbleStep] 為 true）才會前進到最後的權限步驟。
         * - 全部完成時回傳 null，代表結束導覽。
         */
        fun nextStep(
            notificationListenerGranted: Boolean,
            postNotificationsGranted: Boolean,
            overlayPermissionGranted: Boolean,
            alreadySeenBubbleStep: Boolean,
        ): OnboardingStep? = when {
            !notificationListenerGranted -> NOTIFICATION_ACCESS
            !postNotificationsGranted -> POST_NOTIFICATIONS
            alreadySeenBubbleStep && !overlayPermissionGranted -> OVERLAY_PERMISSION
            !overlayPermissionGranted -> BUBBLE_TAB
            else -> null
        }
    }
}

/**
 * 首次安裝時顯示的權限導覽橫幅。
 *
 * 依序引導使用者完成：
 * 1. 授予「通知讀取存取權」，才能擷取 LINE / LINE WORKS 通知。
 * 2. 切換到「懸浮氣泡」分頁，讓使用者知道氣泡設定在哪裡。
 * 3. 授予「顯示在其他應用程式上層」，氣泡才能浮在其他 App 之上。
 *
 * 使用者可以跳過（不會阻擋 App 使用），也可在之後於設定頁重新授權。
 */
@Composable
fun OnboardingGuide(
    step: OnboardingStep,
    notificationAccessGranted: Boolean,
    postNotificationsGranted: Boolean,
    overlayPermissionGranted: Boolean,
    onGrantNotificationAccess: () -> Unit,
    onGrantPostNotifications: () -> Unit,
    onGoToBubbleTab: () -> Unit,
    onGrantOverlayPermission: () -> Unit,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    val stepIndex = OnboardingStep.entries.indexOf(step)
    val totalSteps = OnboardingStep.entries.size

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("onboarding_guide"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "完成設定即可開始使用",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "步驟 ${stepIndex + 1} / $totalSteps",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.testTag("onboarding_skip_button"),
                ) {
                    Text("略過")
                }
            }

            // Progress dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnboardingStep.entries.forEachIndexed { index, _ ->
                    Box(
                        modifier = Modifier
                            .size(if (index == stepIndex) 10.dp else 7.dp)
                            .background(
                                color = if (index <= stepIndex) {
                                    brand.lineAccent
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape,
                            ),
                    )
                }
            }

            val (icon, title, description, actionLabel, onAction, actionDone) = when (step) {
                OnboardingStep.NOTIFICATION_ACCESS -> {
                    val granted = notificationAccessGranted
                    OnboardingStepContent(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "1. 授予通知讀取存取權",
                        description = if (granted) {
                            "已完成，App 已可讀取 LINE / LINE WORKS 的通知並在本機產生預覽。"
                        } else {
                            "請在系統設定中允許「LINE 訊息預覽」讀取通知，才能擷取 LINE / LINE WORKS 的訊息內容。所有資料僅保存在您的手機本機。"
                        },
                        actionLabel = "前往授權",
                        onAction = onGrantNotificationAccess,
                        done = granted,
                    )
                }

                OnboardingStep.POST_NOTIFICATIONS -> {
                    val granted = postNotificationsGranted
                    OnboardingStepContent(
                        icon = Icons.Rounded.Visibility,
                        title = "2. 允許顯示預覽通知",
                        description = if (granted) {
                            "已完成，App 可在通知列顯示可展開的連環訊息預覽卡片。"
                        } else {
                            "請允許 App「顯示預覽通知」，才能在通知列產生可展開的連環訊息預覽卡片，方便直接讀取訊息內容。"
                        },
                        actionLabel = "前往授權",
                        onAction = onGrantPostNotifications,
                        done = granted,
                    )
                }

                OnboardingStep.BUBBLE_TAB -> OnboardingStepContent(
                    icon = Icons.Rounded.Layers,
                    title = "3. 切換到懸浮氣泡分頁",
                    description = "已為您切換到「懸浮氣泡」分頁。您可以在此調整氣泡大小、透明度、停留時間與四向滑動手勢。",
                    actionLabel = "我知道了",
                    onAction = onGoToBubbleTab,
                    done = false,
                )

                OnboardingStep.OVERLAY_PERMISSION -> {
                    val granted = overlayPermissionGranted
                    OnboardingStepContent(
                        icon = Icons.Rounded.Layers,
                        title = "4. 授予顯示在其他應用程式上層",
                        description = if (granted) {
                            "已完成，懸浮氣泡可以顯示在其他 App 之上。"
                        } else {
                            "請在系統設定中允許「LINE 訊息預覽」顯示在其他應用程式上層，懸浮氣泡才能浮在 LINE 或其他 App 之上。"
                        },
                        actionLabel = "前往授權",
                        onAction = onGrantOverlayPermission,
                        done = granted,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            color = if (actionDone) brand.lineContainer else brand.warningContainer,
                            shape = RoundedCornerShape(12.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (actionDone) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = if (actionDone) brand.onLineContainer else brand.onWarningContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (actionDone) {
                    Button(
                        onClick = onAction,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("onboarding_action_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(actionLabel)
                    }
                } else {
                    Button(
                        onClick = onAction,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("onboarding_action_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = brand.lineAccent,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(actionLabel)
                    }
                }

                OutlinedButton(
                    onClick = onFinish,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("onboarding_finish_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("完成")
                }
            }
        }
    }
}

private data class OnboardingStepContent(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val actionLabel: String,
    val onAction: () -> Unit,
    val done: Boolean,
)

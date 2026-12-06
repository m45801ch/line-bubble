package com.example.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class BrandColors(
    val lineAccent: Color,
    val lineContainer: Color,
    val onLineContainer: Color,
    val worksAccent: Color,
    val worksContainer: Color,
    val onWorksContainer: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val unreadCardContainer: Color,
    val unreadMessageContainer: Color,
    val unreadBorder: Color,
    val unreadAccent: Color,
    val onUnreadContainer: Color,
    val groupAccent: Color,
    val groupContainer: Color,
    val groupBorder: Color,
    val onGroupContainer: Color,
    val groupMessageBubble: Color,
    val groupMessageText: Color,
    val groupSecondaryText: Color,
    val groupSecondaryContainer: Color,
    val chatCanvasPersonal: Color,
    val chatCanvasGroup: Color,
    val chatBubbleIncoming: Color,
    val chatBubbleOnIncoming: Color,
    val linkText: Color,
    // 列表（Inbox）專用文字色票。
    // 列表的底色是「卡片底」而非「氣泡底」，不可沿用氣泡用的深色文字，
    // 否則深色模式下深色文字疊深色卡片會完全看不見。
    val listGroupTitle: Color,
    val listGroupSecondary: Color,
    val listMessageText: Color,
    val listUnreadText: Color,
    val listGroupBadgeContainer: Color,
    // 詳情頁頂欄專用文字色票（底色為群組容器，非氣泡底）
    val detailHeaderTitle: Color,
    val detailHeaderSecondary: Color,
)

val LocalBrandColors = staticCompositionLocalOf {
    BrandColors(
        lineAccent = LineGreen,
        lineContainer = LineGreenSoftLight,
        onLineContainer = Color(0xFF044D22),
        worksAccent = WorksBlue,
        worksContainer = WorksBlueSoftLight,
        onWorksContainer = Color(0xFF0A3678),
        warningContainer = AmberWarningLight,
        onWarningContainer = AmberWarningTextLight,
        unreadCardContainer = UnreadCardLight,
        unreadMessageContainer = UnreadMessageLight,
        unreadBorder = UnreadBorderLight,
        unreadAccent = UnreadAccentLight,
        onUnreadContainer = OnUnreadContainerLight,
        groupAccent = GroupAccentLight,
        groupContainer = GroupContainerLight,
        groupBorder = GroupBorderLight,
        onGroupContainer = OnGroupContainerLight,
        groupMessageBubble = GroupMessageBubbleLight,
        groupMessageText = GroupMessageTextLight,
        groupSecondaryText = GroupSecondaryTextLight,
        groupSecondaryContainer = GroupSecondaryContainerLight,
        chatCanvasPersonal = ChatCanvasPersonalLight,
        chatCanvasGroup = ChatCanvasGroupLight,
        chatBubbleIncoming = ChatBubbleIncomingLight,
        chatBubbleOnIncoming = ChatBubbleOnIncomingLight,
        linkText = LinkTextLight,
        listGroupTitle = ListGroupTitleLight,
        listGroupSecondary = ListGroupSecondaryLight,
        listMessageText = ListMessageTextLight,
        listUnreadText = ListUnreadTextLight,
        listGroupBadgeContainer = ListGroupBadgeContainerLight,
        detailHeaderTitle = DetailHeaderTitleLight,
        detailHeaderSecondary = DetailHeaderSecondaryLight,
    )
}

private val LightColorScheme = lightColorScheme(
    primary = LineGreenDark,
    onPrimary = Color.White,
    primaryContainer = LineGreenSoftLight,
    onPrimaryContainer = Color(0xFF044D22),
    secondary = GroupTealLight,
    onSecondary = Color.White,
    secondaryContainer = GroupTealContainerLight,
    onSecondaryContainer = Color(0xFF0B4A38),
    tertiary = WorksBlue,
    onTertiary = Color.White,
    tertiaryContainer = WorksBlueSoftLight,
    onTertiaryContainer = Color(0xFF0A3678),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = DangerRed,
    onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = LineGreen,
    onPrimary = Color(0xFF022610),
    primaryContainer = LineGreenSoftDark,
    onPrimaryContainer = Color(0xFF9DF4BD),
    secondary = GroupTealDark,
    onSecondary = Color(0xFF053731),
    secondaryContainer = GroupTealContainerDark,
    onSecondaryContainer = Color(0xFFB8F5E8),
    tertiary = Color(0xFF7EB6FF),
    onTertiary = Color(0xFF041D42),
    tertiaryContainer = WorksBlueSoftDark,
    onTertiaryContainer = Color(0xFFC8E0FF),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DangerRedDark,
    onError = Color(0xFF3F0606),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

/**
 * App 的動態效果（Motion）規格。
 *
 * 依 Material Design 3 Expressive 的 motion physics 系統：
 * 以「spring（阻尼 + 剛性）」取代傳統 easing curve，
 * 讓動畫在被中斷時能依當下速度自然接續，畫面更有動感但不會突兀。
 *
 * - [spatial]：位置／大小／形狀變化（會有輕微回彈）
 * - [effects]：顏色／透明度變化（不應有回彈）
 *
 * 時長控制在 150–300ms（skill 規範），並避免同時動太多元素。
 */
@Immutable
data class AppMotion(
    val spatialFast: FiniteAnimationSpec<Float>,
    val spatialDefault: FiniteAnimationSpec<Float>,
    val spatialSlow: FiniteAnimationSpec<Float>,
    val effectsFast: FiniteAnimationSpec<Float>,
    val effectsDefault: FiniteAnimationSpec<Float>,
)

val LocalAppMotion = staticCompositionLocalOf {
    AppMotion(
        spatialFast = spring(dampingRatio = 0.6f, stiffness = 1400f),
        spatialDefault = spring(dampingRatio = 0.7f, stiffness = 700f),
        spatialSlow = spring(dampingRatio = 0.8f, stiffness = 300f),
        effectsFast = tween(durationMillis = 150),
        effectsDefault = tween(durationMillis = 250),
    )
}

/**
 * 取得符合 Material 3 Expressive 節奏的 spring 動畫規格。
 */
@Composable
fun appSpatialSpec(
    fast: Boolean = false,
    slow: Boolean = false,
): FiniteAnimationSpec<Float> {
    val motion = LocalAppMotion.current
    return when {
        slow -> motion.spatialSlow
        fast -> motion.spatialFast
        else -> motion.spatialDefault
    }
}

/**
 * 取得符合 Material 3 Expressive 節奏的顏色／透明度動畫規格。
 */
@Composable
fun appEffectsSpec(
    fast: Boolean = false,
): FiniteAnimationSpec<Float> {
    val motion = LocalAppMotion.current
    return if (fast) motion.effectsFast else motion.effectsDefault
}

@Composable
fun LinePreviewTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val brandColors = if (darkTheme) {
        BrandColors(
            lineAccent = LineGreen,
            lineContainer = LineGreenSoftDark,
            onLineContainer = Color(0xFF9DF4BD),
            worksAccent = Color(0xFF4B95FF),
            worksContainer = WorksBlueSoftDark,
            onWorksContainer = Color(0xFFC8E0FF),
            warningContainer = AmberWarningDark,
            onWarningContainer = AmberWarningTextDark,
            unreadCardContainer = UnreadCardDark,
            unreadMessageContainer = UnreadMessageDark,
            unreadBorder = UnreadBorderDark,
            unreadAccent = UnreadAccentDark,
            onUnreadContainer = OnUnreadContainerDark,
            groupAccent = GroupAccentDark,
            groupContainer = GroupContainerDark,
            groupBorder = GroupBorderDark,
            onGroupContainer = OnGroupContainerDark,
            groupMessageBubble = GroupMessageBubbleDark,
            groupMessageText = GroupMessageTextDark,
            groupSecondaryText = GroupSecondaryTextDark,
            groupSecondaryContainer = GroupSecondaryContainerDark,
            chatCanvasPersonal = ChatCanvasPersonalDark,
            chatCanvasGroup = ChatCanvasGroupDark,
            chatBubbleIncoming = ChatBubbleIncomingDark,
            chatBubbleOnIncoming = ChatBubbleOnIncomingDark,
            linkText = LinkTextDark,
            listGroupTitle = ListGroupTitleDark,
            listGroupSecondary = ListGroupSecondaryDark,
            listMessageText = ListMessageTextDark,
            listUnreadText = ListUnreadTextDark,
            listGroupBadgeContainer = ListGroupBadgeContainerDark,
            detailHeaderTitle = DetailHeaderTitleDark,
            detailHeaderSecondary = DetailHeaderSecondaryDark,
        )
    } else {
        BrandColors(
            lineAccent = LineGreen,
            lineContainer = LineGreenSoftLight,
            onLineContainer = Color(0xFF044D22),
            worksAccent = WorksBlue,
            worksContainer = WorksBlueSoftLight,
            onWorksContainer = Color(0xFF0A3678),
            warningContainer = AmberWarningLight,
            onWarningContainer = AmberWarningTextLight,
            unreadCardContainer = UnreadCardLight,
            unreadMessageContainer = UnreadMessageLight,
            unreadBorder = UnreadBorderLight,
            unreadAccent = UnreadAccentLight,
            onUnreadContainer = OnUnreadContainerLight,
            groupAccent = GroupAccentLight,
            groupContainer = GroupContainerLight,
            groupBorder = GroupBorderLight,
            onGroupContainer = OnGroupContainerLight,
            groupMessageBubble = GroupMessageBubbleLight,
            groupMessageText = GroupMessageTextLight,
            groupSecondaryText = GroupSecondaryTextLight,
            groupSecondaryContainer = GroupSecondaryContainerLight,
            chatCanvasPersonal = ChatCanvasPersonalLight,
            chatCanvasGroup = ChatCanvasGroupLight,
            chatBubbleIncoming = ChatBubbleIncomingLight,
            chatBubbleOnIncoming = ChatBubbleOnIncomingLight,
            linkText = LinkTextLight,
            listGroupTitle = ListGroupTitleLight,
            listGroupSecondary = ListGroupSecondaryLight,
            listMessageText = ListMessageTextLight,
            listUnreadText = ListUnreadTextLight,
            listGroupBadgeContainer = ListGroupBadgeContainerLight,
            detailHeaderTitle = DetailHeaderTitleLight,
            detailHeaderSecondary = DetailHeaderSecondaryLight,
        )
    }

    CompositionLocalProvider(LocalBrandColors provides brandColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

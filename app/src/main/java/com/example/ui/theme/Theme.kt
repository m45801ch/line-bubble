package com.example.ui.theme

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
    val chatCanvasPersonal: Color,
    val chatCanvasGroup: Color,
    val chatBubbleIncoming: Color,
    val chatBubbleOnIncoming: Color,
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
        chatCanvasPersonal = ChatCanvasPersonalLight,
        chatCanvasGroup = ChatCanvasGroupLight,
        chatBubbleIncoming = ChatBubbleIncomingLight,
        chatBubbleOnIncoming = ChatBubbleOnIncomingLight,
    )
}

private val LightColorScheme = lightColorScheme(
    primary = LineGreenDark,
    onPrimary = Color.White,
    primaryContainer = LineGreenSoftLight,
    onPrimaryContainer = Color(0xFF044D22),
    secondary = WorksBlue,
    onSecondary = Color.White,
    secondaryContainer = WorksBlueSoftLight,
    onSecondaryContainer = Color(0xFF0A3678),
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
    secondary = Color(0xFF4B95FF),
    onSecondary = Color(0xFF041D42),
    secondaryContainer = WorksBlueSoftDark,
    onSecondaryContainer = Color(0xFFC8E0FF),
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
            chatCanvasPersonal = ChatCanvasPersonalDark,
            chatCanvasGroup = ChatCanvasGroupDark,
            chatBubbleIncoming = ChatBubbleIncomingDark,
            chatBubbleOnIncoming = ChatBubbleOnIncomingDark,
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
            chatCanvasPersonal = ChatCanvasPersonalLight,
            chatCanvasGroup = ChatCanvasGroupLight,
            chatBubbleIncoming = ChatBubbleIncomingLight,
            chatBubbleOnIncoming = ChatBubbleOnIncomingLight,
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

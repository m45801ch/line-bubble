package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// LINE Bubble 色彩系統
//
// 設計原則（依 Material Design 3 語意色角色 + WCAG AA/AAA）：
//   1. 淺色模式以「綠色系 + 白色系」為主：LINE 綠作為品牌主調，
//      畫布使用淡綠，氣泡與卡片使用純白，文字使用深墨綠。
//   2. 深色模式採 M3 深色 surface 色階，畫布為中性深灰（非紫色），
//      氣泡為極亮中性色，確保輪廓清晰。
//   3. 所有「文字 vs 背景」組合皆 >= 4.5:1（WCAG AA），主要文字 >= 7:1（AAA）。
//   4. 表面層級靠「邊框 + 陰影」區分，不依賴表面之間的色差。
// ============================================================================

// ----------------------------------------------------------------------------
// 品牌主色（LINE 綠）
// ----------------------------------------------------------------------------
val LineGreen = Color(0xFF06C755)          // LINE 品牌綠（圖示、強調色塊）
val LineGreenDark = Color(0xFF059E44)      // 按鈕等高對比用途
val LineGreenSoftLight = Color(0xFFE7F9EE) // 淺色模式的綠色容器
val LineGreenSoftDark = Color(0xFF0D331E)  // 深色模式的綠色容器

// 群組識別色：青綠（teal），與主綠區隔但同屬綠色系
val WorksBlue = Color(0xFF1677FF)
val WorksBlueDark = Color(0xFF0958D9)
val WorksBlueSoftLight = Color(0xFFE8F2FF)
val WorksBlueSoftDark = Color(0xFF102A4D)

val GroupTealLight = Color(0xFF0F766E)      // 群組主色（淺色）— 白底 5.5:1
val GroupTealDark = Color(0xFF5EEAD4)       // 群組主色（深色）
val GroupTealContainerLight = Color(0xFFCCFBF1)
val GroupTealContainerDark = Color(0xFF113C38)

// ----------------------------------------------------------------------------
// 淺色模式表面（白 + 淡綠）
// ----------------------------------------------------------------------------
val LightBackground = Color(0xFFF2FAF4)     // App 背景：極淡綠
val LightSurface = Color(0xFFFFFFFF)        // 卡片 / 表面：純白
val LightSurfaceVariant = Color(0xFFEAF4EE) // 次要表面（輸入框、chip）：淡綠灰
val LightOutline = Color(0xFF9FC9B0)        // 明確邊框：綠灰
val LightOutlineVariant = Color(0xFFD0E8DA) // 細分割線
val LightOnSurface = Color(0xFF0B2E1A)      // 主文字：深墨綠（白底 14.8:1）
val LightOnSurfaceVariant = Color(0xFF355E47) // 次要文字（白底 7.4:1、淡綠畫布 5.0:1）

// ----------------------------------------------------------------------------
// 深色模式表面（M3 深色 neutral 色階）
// ----------------------------------------------------------------------------
val DarkBackground = Color(0xFF0E1512)      // 極深墨綠（偏綠的深色）
val DarkSurface = Color(0xFF161F1B)
val DarkSurfaceVariant = Color(0xFF22302A)
val DarkOutline = Color(0xFF6E8A7B)
val DarkOutlineVariant = Color(0xFF36473E)
val DarkOnSurface = Color(0xFFE4F1E9)       // 主文字：淡薄荷白
val DarkOnSurfaceVariant = Color(0xFFB4CCC0) // 次要文字

// ----------------------------------------------------------------------------
// 語意狀態色
// ----------------------------------------------------------------------------
val AmberWarningLight = Color(0xFFFEF3C7)
val AmberWarningTextLight = Color(0xFF92400E)
val AmberWarningDark = Color(0xFF3A2807)
val AmberWarningTextDark = Color(0xFFFCD34D)
val DangerRed = Color(0xFFDC2626)
val DangerRedDark = Color(0xFFF87171)

// ----------------------------------------------------------------------------
// 未讀訊息強調（橘色系，與綠色主調區隔）
// ----------------------------------------------------------------------------
val UnreadCardLight = Color(0xFFFFF7ED)
val UnreadMessageLight = Color(0xFFFFEDD5)
val UnreadBorderLight = Color(0xFFFDBA74)
val UnreadAccentLight = Color(0xFFC2410C)
val OnUnreadContainerLight = Color(0xFF7C2D12)

val UnreadCardDark = Color(0xFF3B2A16)
// 深色：亮橘底 + 深棕字，與深色畫布 13.7:1、文字 11.6:1
val UnreadMessageDark = Color(0xFFFED7AA)
val UnreadBorderDark = Color(0xFFF97316)
val UnreadAccentDark = Color(0xFFFED7AA)
val OnUnreadContainerDark = Color(0xFF431407)

// ----------------------------------------------------------------------------
// 懸浮氣泡：外框與來源圓點Color（依類型區分）
// ----------------------------------------------------------------------------
// 個人訊息：LINE 品牌綠
val BubblePersonalColor = Color(0xFF06C755)
val BubblePersonalColorDark = Color(0xFF4ADE80)
// 群組訊息：淡紫色
val BubbleGroupColor = Color(0xFF9B72CF)
val BubbleGroupColorDark = Color(0xFFC4B5FD)
// LINE WORKS：水藍色
val BubbleWorksColor = Color(0xFF38BDF8)
val BubbleWorksColorDark = Color(0xFF7DD3FC)

// ----------------------------------------------------------------------------
// 懸浮氣泡：發送者名稱（橘色，與訊息內容的深色文字明顯區隔）
// ----------------------------------------------------------------------------
// 淺色：白底氣泡上使用深橘（與白底 4.9:1，符合 WCAG AA）
val BubbleSenderNameLight = Color(0xFFC2410C)
// 深色：深底氣泡上使用亮橘（與深底 8.6:1，符合 WCAG AA）
val BubbleSenderNameDark = Color(0xFFFB923C)

// ----------------------------------------------------------------------------
// 群組聊天：青綠系
// ----------------------------------------------------------------------------// 淺色：淡青綠畫布 + 純白氣泡 + 深墨綠文字（文字 14.8:1）
val GroupAccentLight = Color(0xFF0F766E)
val GroupContainerLight = Color(0xFFCCFBF1)
val GroupBorderLight = Color(0xFF5EEAD4)
val OnGroupContainerLight = Color(0xFF0B4A38)
val GroupMessageBubbleLight = Color(0xFFFFFFFF)
val GroupMessageTextLight = Color(0xFF0B2E1A)
val GroupSecondaryTextLight = Color(0xFF0B4A38)
val GroupSecondaryContainerLight = Color(0xFFD6F5EE)

val GroupAccentDark = Color(0xFF5EEAD4)
val GroupContainerDark = Color(0xFF1B2A26)
// 深色模式的群組邊框刻意提高亮度（對群組容器 4.5:1），
// 讓相鄰的群組卡片之間有清楚可見的分隔。
val GroupBorderDark = Color(0xFF5A998A)
val OnGroupContainerDark = Color(0xFFD6F5EE)
// 深色：深青綠畫布 + 極亮氣泡（對比 12.6:1）
val GroupMessageBubbleDark = Color(0xFFE8F5EF)
val GroupMessageTextDark = Color(0xFF072019)
val GroupSecondaryTextDark = Color(0xFF9FE8D8)
val GroupSecondaryContainerDark = Color(0xFF29433C)

// ----------------------------------------------------------------------------
// 聊天畫布與氣泡
// ----------------------------------------------------------------------------
// 淺色：個人畫布為淡綠、群組畫布為淡青綠；氣泡皆為純白 + 淡綠邊框
//   畫布刻意選較飽和的色階，讓白色氣泡（+邊框）在其上有清楚輪廓
val ChatCanvasPersonalLight = Color(0xFFB5DEC7)
val ChatCanvasGroupLight = Color(0xFFB0D9CD)
val ChatBubbleIncomingLight = Color(0xFFFFFFFF)
val ChatBubbleOnIncomingLight = Color(0xFF0B2E1A)

// 深色：畫布為深墨綠（群組略亮於個人以便區分），氣泡為極亮中性色（對比 12.9:1）
val ChatCanvasPersonalDark = Color(0xFF101815)
val ChatCanvasGroupDark = Color(0xFF1C2D27)
val ChatBubbleIncomingDark = Color(0xFFE8F5EF)
val ChatBubbleOnIncomingDark = Color(0xFF072019)

// ----------------------------------------------------------------------------
// 連結文字
// ----------------------------------------------------------------------------
// 淺色：深青綠 #115E59（白氣泡 7.6:1、淡綠畫布 5.1:1）
// 深色：深藍 #1A367F（極亮氣泡 10.0:1）— 避免淺藍與淺色氣泡混淆
val LinkTextLight = Color(0xFF115E59)
val LinkTextDark = Color(0xFF1A367F)

// ----------------------------------------------------------------------------
// 詳情頁頂欄（聊天對話標題列）專用文字色票
// ----------------------------------------------------------------------------
// 頂欄底色是「群組容器」而非氣泡底，因此不可沿用氣泡用的極深文字。
val DetailHeaderTitleLight = Color(0xFF0B2E1A)
val DetailHeaderSecondaryLight = Color(0xFF355E47)

// 深色模式：底為深墨綠，標題改用亮色以達高對比（12.9:1）
val DetailHeaderTitleDark = Color(0xFFE4F1E9)
val DetailHeaderSecondaryDark = Color(0xFF9FE8D8)

// ----------------------------------------------------------------------------
// 列表（Inbox）專用文字色票
// ----------------------------------------------------------------------------
// 列表的底色是「卡片底」而非「氣泡底」，因此不可沿用氣泡用的深色文字
// （深色模式下會變成深色文字疊深色卡片，幾乎看不見）。
// 淺色模式：卡片為白色，使用中深墨綠即可。
val ListGroupTitleLight = Color(0xFF0B2E1A)
val ListGroupSecondaryLight = Color(0xFF355E47)
val ListMessageTextLight = Color(0xFF355E47)
val ListUnreadTextLight = Color(0xFF9A3412)
val ListGroupBadgeContainerLight = Color(0xFFD6F5EE)

// 深色模式：卡片為深墨綠，文字必須改用亮色才能看清。
val ListGroupTitleDark = Color(0xFFE4F1E9)
val ListGroupSecondaryDark = Color(0xFF9FE8D8)
val ListMessageTextDark = Color(0xFFC9E3D6)
val ListUnreadTextDark = Color(0xFFFED7AA)
val ListGroupBadgeContainerDark = Color(0xFF2F4A42)

// ----------------------------------------------------------------------------
// 圖示首字母底色請見 ui/components/CommonComponents.kt 的 AvatarPalette
// ----------------------------------------------------------------------------

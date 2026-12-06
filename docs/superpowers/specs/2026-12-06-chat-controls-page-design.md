# 個別聊天控制獨立頁與測試按鈕排列設計

日期：2026-12-06
狀態：已核准（方案 A）

## 背景

「隱私與設定」頁最下方的「預覽效果測試」有兩顆並排按鈕。右側「測試 WORKS」文字在窄螢幕上會折成兩行，使右鍵比左側「測試 LINE」高，兩顆按鈕視覺不平衡。

同一頁中段的「個別聊天控制」目前是可折疊卡片，與其他設定項目混在一起。使用者希望將它獨立出來，放到左側抽屜「功能選單」成為獨立頁面，設定頁不再保留重複入口。

## 目標

1. 「測試 WORKS」維持在單行顯示，兩顆測試按鈕高度一致。
2. 「個別聊天控制」成為左側抽屜的獨立頁面，設定頁移除該卡片。
3. 行為維持不變：只管理個人聯絡人的增強通知；群組仍由全域開關與群組聊天室控制。

## 非目標

- 不新增群組層級的個別聊天控制。
- 不改動增強通知的資料模型、`ChatControlEntity` 或 ViewModel 邏輯。
- 不改動「隱私與設定」其他卡片內容與順序。
- 不重新設計左側抽屜的視覺風格。

## 設計

### 1. 預覽效果測試按鈕

檔案：`app/src/main/java/com/example/ui/screens/SettingsScreen.kt`

- 「測試 WORKS」改為單列（獨立一整列）顯示，不再與「測試 LINE」並排。
- 兩顆按鈕改用 `Column` 直向堆疊，各自 `fillMaxWidth()`。
- 兩顆按鈕文字設定：
  - `maxLines = 1`
  - `softWrap = false`
  - `overflow = TextOverflow.Ellipsis`
- 兩顆按鈕套用相同高度約束（`heightIn(min = 48.dp)`），確保高度一致。

驗收：兩顆按鈕高度相同，「測試 WORKS」位於「測試 LINE」下一列。

### 2. 個別聊天控制獨立頁

#### 共用元件

將 `SettingsScreen.kt` 內的私有 `SettingsCard` 抽出為共用元件：

- 新檔：`app/src/main/java/com/example/ui/components/SettingsCard.kt`
- 保留現有外觀：圓角 18dp、1dp 外框、標題、說明按鈕、12dp 間距。
- `SettingsScreen` 與新頁面都使用同一元件，避免樣式分歧。

#### 新頁面

新檔：`app/src/main/java/com/example/ui/screens/ChatControlsScreen.kt`

```text
ChatControlsScreen(
    uiState: MainUiState,
    onOpenLeftMenu: () -> Unit,
    onToggleChatEnhanced: (ChatControlEntity, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
    modifier: Modifier = Modifier,
)
```

版面：

1. 頂部列：`ThreeDotsMenuButton`＋標題「個別聊天控制」＋`HelpIconButton`。
2. 摘要列：「個人聯絡人 N 位」。
3. 控制列表：只取 `uiState.chatControls.filter { !it.isGroupChat }`。
   - 每列：`SenderAvatar` 個人頭像（40dp）、聯絡人名稱、`LINE / LINE WORKS · 個人`、刪除按鈕、增強通知開關。
   - 頭像來源：`uiState.avatarBitmaps[control.conversationKey]`；缺圖時由 `SenderAvatar` 顯示名稱首字與來源色點。
   - 列與列之間使用 `HorizontalDivider`。
4. 空狀態：沿用「目前沒有個人訊息紀錄，收到或測試個人訊息後即可在此個別控制。」
5. 刪除確認對話框：沿用目前文案與行為。

保留既有 testTag：

- `chat_control_switch_$index`
- `settings_delete_chat_$index`
- 新頁面根節點：`chat_controls_screen`

#### 設定頁調整

檔案：`app/src/main/java/com/example/ui/screens/SettingsScreen.kt`

移除：

- 「個別聊天控制」卡片區塊。
- `isChatControlsVisible`、`personalControls`、`pendingDeleteControl` 與其刪除對話框。
- `onToggleChatEnhanced`、`onDeleteConversation` 參數（若無其他用途）。

保留：其他設定卡片、`onClearAllHistory`、測試按鈕、權限區塊。

### 3. 導覽整合

檔案：`app/src/main/java/com/example/MainActivity.kt`

- 新增路由常數 `ROUTE_CHAT_CONTROLS = "chat_controls"`。
- `LeftAppDrawerContent` 新增第四個 `NavigationDrawerItem`：
  - 標籤：「個別聊天控制」
  - 圖示：`Icons.Rounded.NotificationsPaused` / `Icons.Outlined.NotificationsPaused`
  - testTag：`nav_chat_controls_tab`
  - 排序：收件匣 → 氣泡設定 → 個別聊天控制 → 隱私與設定
- 手機版 `NavHost`：
  - 新增 `composable(ROUTE_CHAT_CONTROLS)`。
  - `isTopLevelRoute` 納入新路由，抽屜手勢與返回行為與其他頂層頁一致。
  - 導覽參數沿用目前 `popUpTo(ROUTE_INBOX)`、`launchSingleTop`、`restoreState` 模式。
- 平板寬版：
  - `when (currentTab)` 新增 `ROUTE_CHAT_CONTROLS` 分支。
  - 內容以 `widthIn(max = 640.dp)` 居中，與設定頁一致。
- 返回鍵：
  - 手機版由 NavHost 正常返回。
  - 平板版既有 `BackHandler` 會回到收件匣，維持不變。

## 資料流

- 資料來源不變：`MainViewModel.uiState.chatControls`。
- 頭像來源不變：`MainViewModel.uiState.avatarBitmaps`，以個人聊天室的 `conversationKey` 取得；不新增頭像抽取邏輯。
- 開關：`onToggleChatEnhanced` → `viewModel.setConversationEnhancedEnabled(...)`。
- 刪除：`onDeleteConversation` → `viewModel.deleteConversation(key)`，並顯示 Snackbar。
- 不需要新增資料庫欄位或 Migration。

## 錯誤與邊界情況

- 無個人聯絡人：顯示空狀態，不顯示空白卡片。
- 刪除最後一筆：對話框關閉後列表即時更新為空狀態。
- 平板與手機：兩個版面都要能從抽屜進入新頁。
- 字型放大：測試按鈕文字維持單行；若空間不足以省略號收尾，不折行。

## 測試與驗證

自動驗證：

- `./gradlew compileDebugKotlin --no-daemon`
- `./gradlew testDebugUnitTest --no-daemon`（全部測試需全數通過）

新增測試：

- `settingsTestButtonsStackInSingleColumnWithEqualHeight`：驗證兩顆測試按鈕高度相同，且「測試 WORKS」位於下一列。
- `chatControlsScreenListsPersonalContactsWithAvatarAndToggle`：驗證只列個人聯絡人、顯示頭像與開關、開關可切換。
- `chatControlsScreenShowsEmptyStateWithoutPersonalContacts`：驗證無個人聯絡人時顯示空狀態。

手動驗證：

1. 手機版抽屜可見「個別聊天控制」，點擊進入獨立頁。
2. 個人聯絡人列可見個人頭像；有頭像時顯示照片，無頭像時顯示名稱首字。
3. 個人聯絡人開關可切換，離開再進入仍保持狀態。
4. 刪除確認後，該聯絡人從列表消失。
5. 沒有個人聯絡人時顯示空狀態。
6. 設定頁不再出現「個別聊天控制」。
7. 「測試 LINE」與「測試 WORKS」改為上下兩列，各佔滿整列且等高。
8. 平板寬版可從抽屜切換到新頁，返回鍵回到收件匣。

## 影響檔案

- `app/src/main/java/com/example/ui/screens/SettingsScreen.kt`
- `app/src/main/java/com/example/ui/screens/ChatControlsScreen.kt`（新增）
- `app/src/main/java/com/example/ui/components/SettingsCard.kt`（新增）
- `app/src/main/java/com/example/MainActivity.kt`

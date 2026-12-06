export const APP_VERSION_NAME = '0.03';
export const MAX_TIMER_SECONDS = 3600;

export enum AppSource {
  LINE = 'LINE',
  LINE_WORKS = 'LINE_WORKS',
}

export const APP_SOURCE_META: Record<
  AppSource,
  {
    displayName: string;
    primaryPackageName: string;
    supportedPackageNames: string[];
  }
> = {
  [AppSource.LINE]: {
    displayName: 'LINE',
    primaryPackageName: 'jp.naver.line.android',
    supportedPackageNames: ['jp.naver.line.android'],
  },
  [AppSource.LINE_WORKS]: {
    displayName: 'LINE WORKS',
    primaryPackageName: 'com.worksmobile.works',
    supportedPackageNames: ['com.worksmobile.works', 'com.naver.works'],
  },
};

export enum SourceFilter {
  ALL = 'ALL',
  LINE = 'LINE',
  LINE_WORKS = 'LINE_WORKS',
  GROUPS = 'GROUPS',
}

export enum SwipeDirection {
  UP = 'UP',
  DOWN = 'DOWN',
  LEFT = 'LEFT',
  RIGHT = 'RIGHT',
}

export const SWIPE_DIRECTION_META: Record<
  SwipeDirection,
  { label: string; arrow: string }
> = {
  [SwipeDirection.UP]: { label: '上滑', arrow: '↑' },
  [SwipeDirection.DOWN]: { label: '下滑', arrow: '↓' },
  [SwipeDirection.LEFT]: { label: '左滑', arrow: '←' },
  [SwipeDirection.RIGHT]: { label: '右滑', arrow: '→' },
};

export enum BubbleSwipeAction {
  CLOSE_BUBBLE = 'CLOSE_BUBBLE',
  OPEN_CHAT = 'OPEN_CHAT',
  OPEN_SOURCE_APP = 'OPEN_SOURCE_APP',
  OPEN_PREVIEW_APP = 'OPEN_PREVIEW_APP',
  MARK_READ_AND_DISMISS = 'MARK_READ_AND_DISMISS',
  TOGGLE_MESSAGE_PREVIEW = 'TOGGLE_MESSAGE_PREVIEW',
  NONE = 'NONE',
}

export const BUBBLE_SWIPE_ACTION_META: Record<
  BubbleSwipeAction,
  { label: string; description: string }
> = {
  [BubbleSwipeAction.CLOSE_BUBBLE]: {
    label: '關閉小氣泡',
    description: '關閉此懸浮氣泡通知',
  },
  [BubbleSwipeAction.OPEN_CHAT]: {
    label: '進入聊天室',
    description: '直接開啟該傳送者的對話',
  },
  [BubbleSwipeAction.OPEN_SOURCE_APP]: {
    label: '進入該 APP 的訊息',
    description: '進入本 App 查閱歷史訊息紀錄',
  },
  [BubbleSwipeAction.OPEN_PREVIEW_APP]: {
    label: '開啟預覽頁',
    description: '在 LINE 訊息預覽中查看完整對話',
  },
  [BubbleSwipeAction.MARK_READ_AND_DISMISS]: {
    label: '標記已讀並關閉',
    description: '將對話標記為已讀並關閉氣泡',
  },
  [BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW]: {
    label: '顯示／隱藏訊息',
    description: '切換氣泡旁的訊息內容顯示',
  },
  [BubbleSwipeAction.NONE]: {
    label: '無動作',
    description: '不觸發任何動作',
  },
};

export enum ReplaceSoundMode {
  SYSTEM_SOUND = 'SYSTEM_SOUND',
  FOLLOW_ORIGINAL_APP = 'FOLLOW_ORIGINAL_APP',
}

export interface BubblePreferences {
  bubbleEnabled: boolean;
  showMessageContent: boolean;
  messageAutoHideSeconds: number;
  bubbleSizeDp: number;
  bubbleOpacityPercent: number;
  fadeAfterSeconds: number;
  fadedOpacityPercent: number;
  edgeDockEnabled: boolean;
  edgeDockIdleSeconds: number;
  dockedOpacityPercent: number;
  dockedSizeDp: number;
  autoHideSeconds: number;
  separateBubblesPerSender: boolean;
  tapAction: BubbleSwipeAction;
  swipeUpAction: BubbleSwipeAction;
  swipeDownAction: BubbleSwipeAction;
  swipeLeftAction: BubbleSwipeAction;
  swipeRightAction: BubbleSwipeAction;
  lastPositionXDp: number | null;
  lastPositionYDp: number | null;
}

export interface UserPreferences {
  masterEnabled: boolean;
  captureLineEnabled: boolean;
  captureLineWorksEnabled: boolean;
  captureGroupsEnabled: boolean;
  showStackedNotificationEnabled: boolean;
  quietPreviewEnabled: boolean;
  keepOriginalNotification: boolean;
  replaceOriginalNotification: boolean;
  replaceWithSoundEnabled: boolean;
  replaceSoundMode: ReplaceSoundMode;
  customSystemSoundUri: string | null;
  capturedLineSoundUri: string | null;
  capturedWorksSoundUri: string | null;
  historyRetentionHours: number;
  bubble: BubblePreferences;
}

export interface MessageRecord {
  id: number;
  conversationKey: string;
  source: AppSource;
  senderName: string;
  subSender: string | null;
  messageText: string;
  packageName: string;
  timestamp: number;
  isRead: boolean;
  isGroupChat: boolean;
}

export interface ChatControlEntity {
  conversationKey: string;
  senderName: string;
  source: AppSource;
  isGroupChat: boolean;
  enhancedNotificationEnabled: boolean;
  updatedAt: number;
}

export interface ConversationSummary {
  conversationKey: string;
  source: AppSource;
  senderName: string;
  packageName: string;
  latestTimestamp: number;
  unreadCount: number;
  totalMessageCount: number;
  isGroupChat: boolean;
  groupMembers: string[];
  enhancedNotificationEnabled: boolean;
  stackedPreviewMessages: MessageRecord[];
}

export interface IncomingMessagePayload {
  source: AppSource;
  senderName: string;
  subSender?: string | null;
  messageText: string;
  packageName: string;
  timestamp: number;
  isGroupChat?: boolean;
  fromMultiLineStyle?: boolean;
}

export interface PermissionStatus {
  notificationListenerGranted: boolean;
  postNotificationsGranted: boolean;
  overlayPermissionGranted: boolean;
  isLineInstalled: boolean;
  isLineWorksInstalled: boolean;
}

export interface ActiveBubbleState {
  conversationKey: string;
  source: AppSource;
  senderName: string;
  packageName: string;
  latestMessage: string;
  subSender: string | null;
  unreadCount: number;
  timestamp: number;
  isGroupChat: boolean;
  showMessageOverride: boolean | null;
  isMessageAutoHidden: boolean;
  isEdgeDocked: boolean;
  dockedRightEdge: boolean;
  offsetXDp: number;
  offsetYDp: number;
}

export type AppRouteTab = 'inbox' | 'bubble' | 'settings';

export function actionForDirection(
  prefs: BubblePreferences,
  direction: SwipeDirection,
): BubbleSwipeAction {
  switch (direction) {
    case SwipeDirection.UP:
      return prefs.swipeUpAction;
    case SwipeDirection.DOWN:
      return prefs.swipeDownAction;
    case SwipeDirection.LEFT:
      return prefs.swipeLeftAction;
    case SwipeDirection.RIGHT:
      return prefs.swipeRightAction;
  }
}

export function splitHms(totalSeconds: number): { hours: number; minutes: number; seconds: number } {
  const clamped = Math.min(MAX_TIMER_SECONDS, Math.max(0, Math.round(totalSeconds)));
  const hours = Math.floor(clamped / 3600);
  const minutes = Math.floor((clamped % 3600) / 60);
  const seconds = clamped % 60;
  return { hours, minutes, seconds };
}

export function combineHms(hours: number, minutes: number, seconds: number): number {
  const total = Math.max(0, hours) * 3600 + Math.max(0, minutes) * 60 + Math.max(0, seconds);
  return Math.min(MAX_TIMER_SECONDS, Math.max(0, total));
}

export function formatDurationLabel(totalSeconds: number, neverLabel = '永不'): string {
  const clamped = Math.min(MAX_TIMER_SECONDS, Math.max(0, Math.round(totalSeconds)));
  if (clamped === 0) return neverLabel;
  const { hours, minutes, seconds } = splitHms(clamped);
  const parts: string[] = [];
  if (hours > 0) parts.push(`${hours} 小時`);
  if (minutes > 0) parts.push(`${minutes} 分`);
  if (seconds > 0) parts.push(`${seconds} 秒`);
  return parts.join(' ');
}

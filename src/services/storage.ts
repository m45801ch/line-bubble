import {
  BubblePreferences,
  BubbleSwipeAction,
  ChatControlEntity,
  MAX_TIMER_SECONDS,
  MessageRecord,
  PermissionStatus,
  ReplaceSoundMode,
  UserPreferences,
} from '../types/models';

export const MAX_RETAINED_MESSAGES = 300;

const STORAGE_KEYS = {
  MESSAGES: 'line_preview_messages_v1',
  CONTROLS: 'line_preview_chat_controls_v1',
  PREFS: 'line_preview_preferences_v1',
  PERMS: 'line_preview_permissions_v1',
  NEXT_ID: 'line_preview_next_msg_id_v1',
};

export const DEFAULT_BUBBLE_PREFERENCES: BubblePreferences = {
  bubbleEnabled: true,
  showMessageContent: true,
  messageAutoHideSeconds: 0,
  bubbleSizeDp: 60,
  bubbleOpacityPercent: 95,
  fadeAfterSeconds: 4,
  fadedOpacityPercent: 35,
  edgeDockEnabled: true,
  edgeDockIdleSeconds: 6,
  dockedOpacityPercent: 75,
  dockedSizeDp: 48,
  autoHideSeconds: 0,
  separateBubblesPerSender: true,
  tapAction: BubbleSwipeAction.OPEN_CHAT,
  swipeUpAction: BubbleSwipeAction.CLOSE_BUBBLE,
  swipeDownAction: BubbleSwipeAction.OPEN_CHAT,
  swipeLeftAction: BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW,
  swipeRightAction: BubbleSwipeAction.MARK_READ_AND_DISMISS,
  lastPositionXDp: null,
  lastPositionYDp: null,
};

export const DEFAULT_USER_PREFERENCES: UserPreferences = {
  masterEnabled: true,
  captureLineEnabled: true,
  captureLineWorksEnabled: true,
  captureGroupsEnabled: true,
  showStackedNotificationEnabled: true,
  quietPreviewEnabled: true,
  keepOriginalNotification: true,
  replaceOriginalNotification: false,
  replaceWithSoundEnabled: true,
  replaceSoundMode: ReplaceSoundMode.SYSTEM_SOUND,
  customSystemSoundUri: null,
  capturedLineSoundUri: null,
  capturedWorksSoundUri: null,
  historyRetentionHours: 0,
  bubble: DEFAULT_BUBBLE_PREFERENCES,
};

export function getBrowserPostNotificationGranted(): boolean {
  if (typeof window === 'undefined' || !('Notification' in window)) {
    return false;
  }
  return Notification.permission === 'granted';
}

export const DEFAULT_PERMISSION_STATUS: PermissionStatus = {
  notificationListenerGranted: false,
  postNotificationsGranted: false,
  overlayPermissionGranted: false,
  isLineInstalled: true,
  isLineWorksInstalled: true,
};

function safeReadJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function safeWriteJson<T>(key: string, value: T): void {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Ignore storage quota errors
  }
}

export function loadMessages(): MessageRecord[] {
  const list = safeReadJson<MessageRecord[]>(STORAGE_KEYS.MESSAGES, []);
  return Array.isArray(list) ? list : [];
}

export function saveMessages(messages: MessageRecord[]): void {
  safeWriteJson(STORAGE_KEYS.MESSAGES, messages);
}

export function loadChatControls(): ChatControlEntity[] {
  const list = safeReadJson<ChatControlEntity[]>(STORAGE_KEYS.CONTROLS, []);
  return Array.isArray(list) ? list : [];
}

export function saveChatControls(controls: ChatControlEntity[]): void {
  safeWriteJson(STORAGE_KEYS.CONTROLS, controls);
}

function clampTimer(val: number | undefined, fallback: number): number {
  const n = typeof val === 'number' && Number.isFinite(val) ? val : fallback;
  return Math.min(MAX_TIMER_SECONDS, Math.max(0, Math.round(n)));
}

export function loadPreferences(): UserPreferences {
  const stored = safeReadJson<Partial<UserPreferences>>(STORAGE_KEYS.PREFS, {});
  const mergedBubble = {
    ...DEFAULT_BUBBLE_PREFERENCES,
    ...(stored.bubble ?? {}),
  };
  return {
    ...DEFAULT_USER_PREFERENCES,
    ...stored,
    bubble: {
      ...mergedBubble,
      messageAutoHideSeconds: clampTimer(mergedBubble.messageAutoHideSeconds, 0),
      fadeAfterSeconds: clampTimer(mergedBubble.fadeAfterSeconds, 4),
      edgeDockIdleSeconds: clampTimer(mergedBubble.edgeDockIdleSeconds, 6),
      autoHideSeconds: clampTimer(mergedBubble.autoHideSeconds, 0),
    },
  };
}

export function savePreferences(prefs: UserPreferences): void {
  safeWriteJson(STORAGE_KEYS.PREFS, prefs);
}

export function loadPermissions(): PermissionStatus {
  const stored = safeReadJson<Partial<PermissionStatus>>(STORAGE_KEYS.PERMS, {});
  const browserNotif = getBrowserPostNotificationGranted();
  return {
    ...DEFAULT_PERMISSION_STATUS,
    ...stored,
    postNotificationsGranted: browserNotif || Boolean(stored.postNotificationsGranted),
  };
}

export function savePermissions(perms: PermissionStatus): void {
  safeWriteJson(STORAGE_KEYS.PERMS, perms);
}

export function allocateMessageId(): number {
  const current = safeReadJson<number>(STORAGE_KEYS.NEXT_ID, 1);
  const next = (typeof current === 'number' && Number.isFinite(current) ? current : 1) + 1;
  safeWriteJson(STORAGE_KEYS.NEXT_ID, next);
  return current;
}

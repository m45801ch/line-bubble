import React, { useEffect, useRef, useState } from 'react';
import {
  CheckCircle2,
  ChevronRight,
  Clock,
  Fingerprint,
  Layers,
  Pencil,
  Play,
  Sparkles,
} from 'lucide-react';
import {
  actionForDirection,
  ActiveBubbleState,
  APP_SOURCE_META,
  AppSource,
  BUBBLE_SWIPE_ACTION_META,
  BubblePreferences,
  BubbleSwipeAction,
  combineHms,
  formatDurationLabel,
  MAX_TIMER_SECONDS,
  splitHms,
  SWIPE_DIRECTION_META,
  SwipeDirection,
} from '../types/models';
import { HelpIconButton, SwitchControl, ThreeDotsMenuButton } from './CommonComponents';
import { InteractiveFloatingBubble } from './InteractiveFloatingBubble';

interface BubbleSettingsScreenProps {
  bubblePrefs: BubblePreferences;
  masterEnabled: boolean;
  hasOverlayPermission: boolean;
  onOpenLeftMenu: () => void;
  onRequestOverlayPermission: () => void;
  onToggleBubbleEnabled: (enabled: boolean) => void;
  onToggleShowMessageContent: (enabled: boolean) => void;
  onMessageAutoHideSecondsChange: (seconds: number) => void;
  onBubbleSizeChange: (sizeDp: number) => void;
  onOpacityChange: (percent: number) => void;
  onFadeAfterSecondsChange: (seconds: number) => void;
  onFadedOpacityChange: (percent: number) => void;
  onToggleEdgeDockEnabled: (enabled: boolean) => void;
  onEdgeDockIdleSecondsChange: (seconds: number) => void;
  onDockedOpacityChange: (percent: number) => void;
  onDockedSizeChange: (sizeDp: number) => void;
  onAutoHideSecondsChange: (seconds: number) => void;
  onToggleSeparatePerSender: (separate: boolean) => void;
  onTapActionChange: (action: BubbleSwipeAction) => void;
  onSwipeActionChange: (direction: SwipeDirection, action: BubbleSwipeAction) => void;
  onTriggerSystemTestBubble: () => void;
  onTriggerMultiSenderTestBubble: () => void;
  onSandboxSwipeFeedback: (msg: string) => void;
}

const SectionCard: React.FC<{
  title: string;
  helpDescription?: string;
  children: React.ReactNode;
}> = ({ title, helpDescription, children }) => (
  <div
    className="rounded-[18px] border p-4 space-y-3"
    style={{
      backgroundColor: 'var(--bg-surface)',
      borderColor: 'var(--border-outline-variant)',
    }}
  >
    <div className="flex items-center gap-2">
      <h2 className="flex-1 text-base font-bold" style={{ color: 'var(--text-on-surface)' }}>
        {title}
      </h2>
      {helpDescription && <HelpIconButton title={title} description={helpDescription} />}
    </div>
    {children}
  </div>
);

const DurationPickerDialog: React.FC<{
  title: string;
  initialSeconds: number;
  onConfirm: (seconds: number) => void;
  onDismiss: () => void;
}> = ({ title, initialSeconds, onConfirm, onDismiss }) => {
  const init = splitHms(initialSeconds);
  const [hoursText, setHoursText] = useState(String(init.hours));
  const [minutesText, setMinutesText] = useState(String(init.minutes));
  const [secondsText, setSecondsText] = useState(String(init.seconds));

  const parsedHours = Math.min(1, Math.max(0, Number.parseInt(hoursText || '0', 10) || 0));
  const parsedMinutes =
    parsedHours >= 1
      ? 0
      : Math.min(59, Math.max(0, Number.parseInt(minutesText || '0', 10) || 0));
  const parsedSeconds =
    parsedHours >= 1
      ? 0
      : Math.min(59, Math.max(0, Number.parseInt(secondsText || '0', 10) || 0));
  const computedTotal = combineHms(parsedHours, parsedMinutes, parsedSeconds);
  const rawHours = Number.parseInt(hoursText || '0', 10) || 0;
  const rawMinutes = Number.parseInt(minutesText || '0', 10) || 0;
  const rawSeconds = Number.parseInt(secondsText || '0', 10) || 0;
  const overOneHourInput = rawHours >= 1 && (rawMinutes > 0 || rawSeconds > 0 || rawHours > 1);

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      onClick={onDismiss}
    >
      <div
        className="w-full max-w-sm rounded-[20px] border p-5 shadow-xl space-y-3"
        style={{
          backgroundColor: 'var(--bg-surface)',
          borderColor: 'var(--border-outline-variant)',
          color: 'var(--text-on-surface)',
        }}
        onClick={(e) => e.stopPropagation()}
      >
        <h3 className="text-base font-bold">設定「{title}」</h3>
        <p className="text-xs leading-relaxed" style={{ color: 'var(--text-on-surface-variant)' }}>
          請分別輸入小時、分鐘、秒（最長 1 小時 / 3600 秒；全為 0 即為「永不」）。
        </p>

        <div className="grid grid-cols-3 gap-2">
          <label className="space-y-1">
            <span className="text-[11px] font-medium" style={{ color: 'var(--text-on-surface-variant)' }}>
              小時
            </span>
            <div className="flex items-center rounded-xl border px-2.5 py-2" style={{ borderColor: 'var(--border-outline)' }}>
              <input
                type="text"
                inputMode="numeric"
                value={hoursText}
                onChange={(e) => {
                  const digits = e.target.value.replace(/\D/g, '').slice(0, 1);
                  const clamped = Math.min(1, Math.max(0, Number.parseInt(digits || '0', 10) || 0));
                  setHoursText(digits === '' ? '' : String(clamped));
                  if (clamped >= 1) {
                    setMinutesText('0');
                    setSecondsText('0');
                  }
                }}
                className="w-full bg-transparent text-sm font-mono-tabular outline-none"
                aria-label="小時"
              />
              <span className="text-xs shrink-0" style={{ color: 'var(--text-on-surface-variant)' }}>
                時
              </span>
            </div>
          </label>

          <label className="space-y-1">
            <span className="text-[11px] font-medium" style={{ color: 'var(--text-on-surface-variant)' }}>
              分鐘
            </span>
            <div
              className={`flex items-center rounded-xl border px-2.5 py-2 ${parsedHours >= 1 ? 'opacity-45' : ''}`}
              style={{ borderColor: 'var(--border-outline)' }}
            >
              <input
                type="text"
                inputMode="numeric"
                disabled={parsedHours >= 1}
                value={minutesText}
                onChange={(e) => {
                  const digits = e.target.value.replace(/\D/g, '').slice(0, 2);
                  const clamped = Math.min(59, Math.max(0, Number.parseInt(digits || '0', 10) || 0));
                  setMinutesText(digits === '' ? '' : String(clamped));
                  if (clamped > 0 && parsedHours >= 1) setHoursText('0');
                }}
                className="w-full bg-transparent text-sm font-mono-tabular outline-none"
                aria-label="分鐘"
              />
              <span className="text-xs shrink-0" style={{ color: 'var(--text-on-surface-variant)' }}>
                分
              </span>
            </div>
          </label>

          <label className="space-y-1">
            <span className="text-[11px] font-medium" style={{ color: 'var(--text-on-surface-variant)' }}>
              秒
            </span>
            <div
              className={`flex items-center rounded-xl border px-2.5 py-2 ${parsedHours >= 1 ? 'opacity-45' : ''}`}
              style={{ borderColor: 'var(--border-outline)' }}
            >
              <input
                type="text"
                inputMode="numeric"
                disabled={parsedHours >= 1}
                value={secondsText}
                onChange={(e) => {
                  const digits = e.target.value.replace(/\D/g, '').slice(0, 2);
                  const clamped = Math.min(59, Math.max(0, Number.parseInt(digits || '0', 10) || 0));
                  setSecondsText(digits === '' ? '' : String(clamped));
                  if (clamped > 0 && parsedHours >= 1) setHoursText('0');
                }}
                className="w-full bg-transparent text-sm font-mono-tabular outline-none"
                aria-label="秒"
              />
              <span className="text-xs shrink-0" style={{ color: 'var(--text-on-surface-variant)' }}>
                秒
              </span>
            </div>
          </label>
        </div>

        <div
          className="rounded-xl px-3 py-2 space-y-0.5"
          style={{ backgroundColor: 'color-mix(in srgb, var(--bg-surface-variant) 65%, transparent)' }}
        >
          <div className="text-xs font-semibold" style={{ color: 'var(--primary)' }}>
            {computedTotal === 0
              ? '目前設定：永不'
              : `目前設定：${formatDurationLabel(computedTotal)}後（共 ${computedTotal} 秒）`}
          </div>
          {(overOneHourInput || computedTotal >= MAX_TIMER_SECONDS) && (
            <div className="text-[11px]" style={{ color: 'var(--secondary)' }}>
              已達最長時間上限：1 小時（3600 秒）
            </div>
          )}
        </div>

        <div className="flex justify-end gap-2 pt-1">
          <button
            type="button"
            onClick={onDismiss}
            className="min-h-[40px] rounded-xl px-4 py-2 text-sm font-medium hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
            style={{ color: 'var(--text-on-surface-variant)' }}
          >
            取消
          </button>
          <button
            type="button"
            onClick={() => onConfirm(computedTotal)}
            className="min-h-[40px] rounded-xl px-4 py-2 text-sm font-semibold cursor-pointer"
            style={{
              backgroundColor: 'var(--primary)',
              color: 'var(--on-primary)',
            }}
          >
            套用
          </button>
        </div>
      </div>
    </div>
  );
};

const DurationSettingRow: React.FC<{
  title: string;
  currentSeconds: number;
  helpDescription: string;
  onSecondsChange: (seconds: number) => void;
}> = ({ title, currentSeconds, helpDescription, onSecondsChange }) => {
  const [showPickerDialog, setShowPickerDialog] = useState(false);
  const statusLabel = currentSeconds === 0 ? '永不' : `${formatDurationLabel(currentSeconds)}後`;
  const hms = splitHms(currentSeconds);

  return (
    <div className="space-y-1.5">
      {showPickerDialog && (
        <DurationPickerDialog
          title={title}
          initialSeconds={currentSeconds}
          onConfirm={(sec) => {
            onSecondsChange(sec);
            setShowPickerDialog(false);
          }}
          onDismiss={() => setShowPickerDialog(false)}
        />
      )}

      <div className="flex items-center gap-2">
        <span className="flex-1 text-sm font-semibold">{title}</span>
        <span className="text-xs font-mono-tabular font-semibold" style={{ color: 'var(--primary)' }}>
          {statusLabel}
        </span>
        <HelpIconButton title={title} description={helpDescription} />
      </div>

      <div className="flex items-center gap-2 overflow-x-auto pb-1 no-scrollbar">
        <button
          type="button"
          onClick={() => onSecondsChange(0)}
          className="min-h-[36px] rounded-lg border px-3 py-1 text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer"
          style={
            currentSeconds === 0
              ? {
                  backgroundColor: 'var(--primary-container)',
                  color: 'var(--on-primary-container)',
                  borderColor: 'var(--primary)',
                }
              : {
                  backgroundColor: 'var(--bg-surface)',
                  color: 'var(--text-on-surface-variant)',
                  borderColor: 'var(--border-outline-variant)',
                }
          }
        >
          永不
        </button>

        <button
          type="button"
          onClick={() => setShowPickerDialog(true)}
          className="inline-flex min-h-[36px] items-center gap-1.5 rounded-lg border px-3 py-1 text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer"
          style={
            currentSeconds > 0
              ? {
                  backgroundColor: 'var(--primary-container)',
                  color: 'var(--on-primary-container)',
                  borderColor: 'var(--primary)',
                }
              : {
                  backgroundColor: 'var(--bg-surface)',
                  color: 'var(--text-on-surface-variant)',
                  borderColor: 'var(--border-outline-variant)',
                }
          }
        >
          {currentSeconds > 0 ? (
            <Pencil className="h-3.5 w-3.5 shrink-0" />
          ) : (
            <Clock className="h-3.5 w-3.5 shrink-0" />
          )}
          <span>
            {currentSeconds > 0
              ? `設定：${hms.hours} 小時 ${hms.minutes} 分 ${hms.seconds} 秒`
              : '自行輸入（時／分／秒）'}
          </span>
        </button>
      </div>
    </div>
  );
};

export const BubbleSettingsScreen: React.FC<BubbleSettingsScreenProps> = ({
  bubblePrefs,
  masterEnabled,
  hasOverlayPermission,
  onOpenLeftMenu,
  onRequestOverlayPermission,
  onToggleBubbleEnabled,
  onToggleShowMessageContent,
  onMessageAutoHideSecondsChange,
  onBubbleSizeChange,
  onOpacityChange,
  onFadeAfterSecondsChange,
  onFadedOpacityChange,
  onToggleEdgeDockEnabled,
  onEdgeDockIdleSecondsChange,
  onDockedOpacityChange,
  onDockedSizeChange,
  onAutoHideSecondsChange,
  onToggleSeparatePerSender,
  onTapActionChange,
  onSwipeActionChange,
  onTriggerSystemTestBubble,
  onTriggerMultiSenderTestBubble,
  onSandboxSwipeFeedback,
}) => {
  const [editingDirection, setEditingDirection] = useState<SwipeDirection | null>(null);
  const [editingTapAction, setEditingTapAction] = useState(false);

  const [sandboxBubbleVisible, setSandboxBubbleVisible] = useState(true);
  const [sandboxShowOverride, setSandboxShowOverride] = useState<boolean | null>(null);
  const [sandboxOffsetX, setSandboxOffsetX] = useState(28);
  const [sandboxOffsetY, setSandboxOffsetY] = useState(44);
  const [sandboxEdgeDocked, setSandboxEdgeDocked] = useState(false);
  const [sandboxDockedRight, setSandboxDockedRight] = useState(false);
  const [sandboxResetKey, setSandboxResetKey] = useState(0);

  const sandboxContainerRef = useRef<HTMLDivElement | null>(null);
  const [sandboxBounds, setSandboxBounds] = useState<{ w: number; h: number }>({
    w: 360,
    h: 220,
  });

  useEffect(() => {
    if (!sandboxContainerRef.current) return;
    const ro = new ResizeObserver((entries) => {
      for (const entry of entries) {
        setSandboxBounds({
          w: entry.contentRect.width || 360,
          h: entry.contentRect.height || 220,
        });
      }
    });
    ro.observe(sandboxContainerRef.current);
    return () => ro.disconnect();
  }, []);

  const sandboxState: ActiveBubbleState = {
    conversationKey: 'SANDBOX:林小安',
    source: AppSource.LINE,
    senderName: '林小安',
    packageName: APP_SOURCE_META[AppSource.LINE].primaryPackageName,
    latestMessage: '我穿藍色外套，在二號出口等你！',
    subSender: null,
    unreadCount: 3,
    timestamp: 1_700_000_000_000 + sandboxResetKey,
    isGroupChat: false,
    showMessageOverride: sandboxShowOverride,
    isMessageAutoHidden: false,
    isEdgeDocked: sandboxEdgeDocked,
    dockedRightEdge: sandboxDockedRight,
    offsetXDp: sandboxOffsetX,
    offsetYDp: sandboxOffsetY,
  };

  const resetSandbox = () => {
    setSandboxShowOverride(null);
    setSandboxEdgeDocked(false);
    setSandboxOffsetX(28);
    setSandboxOffsetY(44);
    setSandboxResetKey((k) => k + 1);
    setSandboxBubbleVisible(true);
  };

  const pickerModalTitle = editingDirection
    ? `${SWIPE_DIRECTION_META[editingDirection].arrow} 設定「${SWIPE_DIRECTION_META[editingDirection].label}」功能`
    : editingTapAction
      ? '設定「點擊小氣泡」功能'
      : null;

  const pickerCurrentAction = editingDirection
    ? actionForDirection(bubblePrefs, editingDirection)
    : editingTapAction
      ? bubblePrefs.tapAction
      : null;

  return (
    <div
      className="h-full overflow-y-auto px-4 py-3"
      style={{ backgroundColor: 'var(--bg-canvas)' }}
    >
      <div className="mx-auto max-w-2xl space-y-4 pb-8">
        {/* Action Picker Dialog */}
        {pickerModalTitle && pickerCurrentAction && (
          <div
            className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-xs"
            role="dialog"
            aria-modal="true"
            onClick={() => {
              setEditingDirection(null);
              setEditingTapAction(false);
            }}
          >
            <div
              className="w-full max-w-md rounded-2xl border p-5 shadow-xl space-y-3 max-h-[85vh] overflow-y-auto"
              style={{
                backgroundColor: 'var(--bg-surface)',
                borderColor: 'var(--border-outline-variant)',
                color: 'var(--text-on-surface)',
              }}
              onClick={(e) => e.stopPropagation()}
            >
              <h3 className="text-base font-bold">{pickerModalTitle}</h3>
              <div className="space-y-1">
                {Object.values(BubbleSwipeAction).map((option) => {
                  const meta = BUBBLE_SWIPE_ACTION_META[option];
                  const selected = option === pickerCurrentAction;
                  return (
                    <button
                      key={option}
                      type="button"
                      onClick={() => {
                        if (editingDirection) {
                          onSwipeActionChange(editingDirection, option);
                          setEditingDirection(null);
                        } else if (editingTapAction) {
                          onTapActionChange(option);
                          setEditingTapAction(false);
                        }
                      }}
                      className="flex w-full items-center gap-3 rounded-xl px-2.5 py-2.5 text-left transition-colors hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                    >
                      <span
                        className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full border-2"
                        style={{
                          borderColor: selected ? 'var(--primary)' : 'var(--border-outline)',
                        }}
                      >
                        {selected && (
                          <span
                            className="h-2.5 w-2.5 rounded-full"
                            style={{ backgroundColor: 'var(--primary)' }}
                          />
                        )}
                      </span>
                      <div className="min-w-0 flex-1">
                        <div className="text-sm font-semibold">{meta.label}</div>
                        <div
                          className="text-xs"
                          style={{ color: 'var(--text-on-surface-variant)' }}
                        >
                          {meta.description}
                        </div>
                      </div>
                    </button>
                  );
                })}
              </div>
              <div className="flex justify-end pt-1">
                <button
                  type="button"
                  onClick={() => {
                    setEditingDirection(null);
                    setEditingTapAction(false);
                  }}
                  className="min-h-[40px] rounded-xl px-4 py-2 text-sm font-semibold cursor-pointer"
                  style={{ color: 'var(--primary)' }}
                >
                  完成
                </button>
              </div>
            </div>
          </div>
        )}

        {/* Top Header with Left Three-Dots Menu Button + Help Icon */}
        <div className="flex items-center gap-1 -ml-2">
          <ThreeDotsMenuButton masterEnabled={masterEnabled} onClick={onOpenLeftMenu} />
          <h1
            className="flex-1 text-2xl font-bold tracking-tight"
            style={{ color: 'var(--text-on-surface)' }}
          >
            懸浮氣泡
          </h1>
          <HelpIconButton
            title="懸浮氣泡"
            description="支援長按 1 秒震動後拖移位置、自訂大小、大頭貼切邊收合，以及同群組所有成員整合顯示於單一小氣泡。"
          />
        </div>

        {/* 1. Overlay Permission Status Card */}
        <div
          className="rounded-[18px] border p-4 space-y-2.5"
          style={
            hasOverlayPermission
              ? {
                  backgroundColor: 'var(--line-container)',
                  color: 'var(--on-line-container)',
                  borderColor: 'color-mix(in srgb, var(--line-accent) 45%, transparent)',
                }
              : {
                  backgroundColor: 'var(--warning-container)',
                  color: 'var(--on-warning-container)',
                  borderColor: 'color-mix(in srgb, var(--on-warning-container) 25%, transparent)',
                }
          }
        >
          <div className="flex items-center gap-2.5">
            {hasOverlayPermission ? (
              <CheckCircle2 className="h-[22px] w-[22px] shrink-0" />
            ) : (
              <Layers className="h-[22px] w-[22px] shrink-0" />
            )}
            <div className="min-w-0 flex-1 text-sm font-bold">
              {hasOverlayPermission ? '已授權「顯示在其他應用程式上層」' : '尚未授權懸浮視窗權限'}
            </div>
            <HelpIconButton
              title="懸浮視窗權限說明"
              description={
                hasOverlayPermission
                  ? '收到 LINE / LINE WORKS 新訊息時，會在任何畫面彈出小氣泡。'
                  : '開啟權限後，小氣泡就能在使用其他 App 時直接浮現於畫面上。'
              }
              tintColor={
                hasOverlayPermission ? 'var(--on-line-container)' : 'var(--on-warning-container)'
              }
            />
          </div>

          {!hasOverlayPermission && (
            <button
              type="button"
              onClick={onRequestOverlayPermission}
              className="min-h-[44px] w-full rounded-xl px-4 py-2 text-sm font-semibold whitespace-nowrap transition-opacity hover:opacity-90 cursor-pointer"
              style={{
                backgroundColor: 'var(--primary)',
                color: 'var(--on-primary)',
              }}
            >
              開啟懸浮氣泡權限
            </button>
          )}
        </div>

        {/* 2. Live Interactive Bubble Sandbox */}
        <SectionCard
          title="即時氣泡互動預覽"
          helpDescription="按住 1 秒待震動解鎖後可拖移位置；快速輕撥可測試四向滑動；閒置後大頭貼會切邊收合，點擊即可呼出。"
        >
          <div
            ref={sandboxContainerRef}
            className="relative h-[220px] w-full overflow-hidden rounded-2xl border p-2.5"
            style={{
              backgroundColor: 'color-mix(in srgb, var(--bg-surface-variant) 85%, transparent)',
              borderColor: 'var(--border-outline-variant)',
            }}
          >
            {sandboxBubbleVisible ? (
              <InteractiveFloatingBubble
                state={sandboxState}
                preferences={bubblePrefs}
                maxContainerWidth={sandboxBounds.w}
                maxContainerHeight={sandboxBounds.h}
                onPositionChanged={(x, y) => {
                  setSandboxOffsetX(x);
                  setSandboxOffsetY(y);
                }}
                onEdgeDock={(dockRight) => {
                  setSandboxDockedRight(dockRight);
                  setSandboxEdgeDocked(true);
                }}
                onTapEdgeHandle={() => {
                  setSandboxEdgeDocked(false);
                  setSandboxResetKey((k) => k + 1);
                }}
                onSwipeAction={(dir, action) => {
                  const dirLabel = SWIPE_DIRECTION_META[dir].label;
                  const actLabel = BUBBLE_SWIPE_ACTION_META[action].label;
                  if (action === BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW) {
                    const cur = sandboxShowOverride ?? bubblePrefs.showMessageContent;
                    setSandboxShowOverride(!cur);
                    onSandboxSwipeFeedback(`${dirLabel}已切換訊息預覽顯示`);
                  } else if (action === BubbleSwipeAction.NONE) {
                    onSandboxSwipeFeedback(`${dirLabel}目前設為無動作`);
                  } else {
                    setSandboxBubbleVisible(false);
                    onSandboxSwipeFeedback(`${dirLabel}觸發「${actLabel}」`);
                  }
                }}
                onTapBubble={() => {
                  const tapAct = bubblePrefs.tapAction;
                  const actLabel = BUBBLE_SWIPE_ACTION_META[tapAct].label;
                  if (tapAct === BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW) {
                    const cur = sandboxShowOverride ?? bubblePrefs.showMessageContent;
                    setSandboxShowOverride(!cur);
                    onSandboxSwipeFeedback('點擊氣泡已切換訊息預覽顯示');
                  } else if (tapAct === BubbleSwipeAction.NONE) {
                    onSandboxSwipeFeedback('點擊氣泡目前設為無動作');
                  } else {
                    setSandboxBubbleVisible(false);
                    onSandboxSwipeFeedback(`點擊氣泡觸發「${actLabel}」`);
                  }
                }}
                onAutoHidden={() => setSandboxBubbleVisible(false)}
              />
            ) : (
              <div className="flex h-full flex-col items-center justify-center gap-2 text-center">
                <span className="text-xs" style={{ color: 'var(--text-on-surface-variant)' }}>
                  預覽氣泡已隱藏或關閉
                </span>
                <button
                  type="button"
                  onClick={resetSandbox}
                  className="min-h-[40px] rounded-[10px] border px-4 py-1.5 text-xs font-semibold hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                  style={{
                    borderColor: 'var(--border-outline)',
                    color: 'var(--primary)',
                  }}
                >
                  重新顯示預覽氣泡
                </button>
              </div>
            )}
          </div>

          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => {
                resetSandbox();
                onTriggerSystemTestBubble();
              }}
              className="inline-flex min-h-[44px] items-center justify-center gap-1.5 rounded-xl px-3 py-2 text-xs font-semibold whitespace-nowrap transition-opacity hover:opacity-90 cursor-pointer"
              style={{
                backgroundColor: 'var(--primary)',
                color: 'var(--on-primary)',
              }}
            >
              <Play className="h-4 w-4 shrink-0" />
              單人氣泡測試
            </button>
            <button
              type="button"
              onClick={() => {
                setSandboxEdgeDocked(false);
                setSandboxResetKey((k) => k + 1);
                setSandboxBubbleVisible(true);
                onTriggerMultiSenderTestBubble();
              }}
              className="inline-flex min-h-[44px] items-center justify-center rounded-xl border px-3 py-2 text-xs font-semibold whitespace-nowrap hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
              style={{
                borderColor: 'var(--border-outline)',
                color: 'var(--primary)',
              }}
            >
              雙發送者測試
            </button>
          </div>

          <button
            type="button"
            onClick={() => {
              setSandboxBubbleVisible(true);
              setSandboxDockedRight(sandboxOffsetX > sandboxBounds.w / 2);
              setSandboxEdgeDocked((prev) => !prev);
            }}
            className="inline-flex min-h-[44px] w-full items-center justify-center rounded-xl border px-3 py-2 text-xs font-semibold whitespace-nowrap hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
            style={{
              borderColor: 'var(--border-outline)',
              color: 'var(--text-on-surface)',
            }}
          >
            {sandboxEdgeDocked ? '從邊緣呼出預覽氣泡' : '預覽貼邊收合外觀（大小與透明度）'}
          </button>
        </SectionCard>

        {/* 3. Basic Display & Message Content Toggles */}
        <SectionCard title="顯示與內容設定">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2.5 min-w-0 flex-1">
              <Sparkles className="h-[22px] w-[22px] shrink-0" style={{ color: 'var(--line-accent)' }} />
              <span className="text-sm font-semibold">收到 LINE 訊息時彈出小氣泡</span>
            </div>
            <HelpIconButton
              title="收到 LINE 訊息時彈出小氣泡"
              description="顯示傳送人預設大頭貼與來源標記；來自同一群組的訊息會自動集中在同一個群組小氣泡中。"
            />
            <SwitchControl
              checked={bubblePrefs.bubbleEnabled}
              onChange={onToggleBubbleEnabled}
              ariaLabel="收到 LINE 訊息時彈出小氣泡"
            />
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          <div className="flex items-center justify-between gap-2">
            <span className="flex-1 text-sm font-semibold">顯示傳入訊息內容</span>
            <HelpIconButton
              title="顯示傳入訊息內容"
              description="關閉後氣泡僅顯示大頭貼與未讀數，保護旁人窺視隱私。"
            />
            <SwitchControl
              checked={bubblePrefs.showMessageContent}
              onChange={(val) => {
                setSandboxShowOverride(null);
                onToggleShowMessageContent(val);
              }}
              ariaLabel="顯示傳入訊息內容"
            />
          </div>

          {bubblePrefs.showMessageContent && (
            <div className="pt-1">
              <DurationSettingRow
                title="訊息內容幾秒後自動隱藏"
                currentSeconds={bubblePrefs.messageAutoHideSeconds}
                helpDescription="僅自動隱藏氣泡旁的文字訊息，圓形小氣泡會繼續保留（與整個氣泡隱藏分開設定）。最長可設定 1 小時，亦可選擇「永不」。"
                onSecondsChange={(sec) => {
                  setSandboxResetKey((k) => k + 1);
                  onMessageAutoHideSecondsChange(sec);
                }}
              />
            </div>
          )}

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          <div className="flex items-center justify-between gap-2">
            <span className="flex-1 text-sm font-semibold">不同發送者各自顯示獨立小氣泡</span>
            <HelpIconButton
              title="不同發送者各自顯示獨立小氣泡"
              description="開啟時每位個人聯絡人或每個群組會各自擁有獨立氣泡（同一群組的所有成員訊息會集中在該群組的單一小氣泡上）；關閉時所有新進訊息共用單一氣泡並依序替換更新。"
            />
            <SwitchControl
              checked={bubblePrefs.separateBubblesPerSender}
              onChange={onToggleSeparatePerSender}
              ariaLabel="不同發送者各自顯示獨立小氣泡"
            />
          </div>
        </SectionCard>

        {/* 4. Size, Opacity & Timed Fade / Edge Dock / Auto-Hide */}
        <SectionCard title="大小、透明度與閒置貼邊／隱藏">
          {/* Bubble Size */}
          <div className="space-y-1.5">
            <div className="flex items-center justify-between">
              <span className="text-sm font-semibold">氣泡大小</span>
              <span className="text-xs font-mono-tabular font-semibold" style={{ color: 'var(--primary)' }}>
                {bubblePrefs.bubbleSizeDp} dp
              </span>
            </div>
            <input
              type="range"
              min={44}
              max={88}
              step={4}
              value={bubblePrefs.bubbleSizeDp}
              onChange={(e) => onBubbleSizeChange(Number(e.target.value))}
              aria-label="氣泡大小"
              className="w-full accent-[var(--primary)] cursor-pointer"
            />
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          {/* Opacity */}
          <div className="space-y-1.5">
            <div className="flex items-center justify-between">
              <span className="text-sm font-semibold">氣泡不透明度</span>
              <span className="text-xs font-mono-tabular font-semibold" style={{ color: 'var(--primary)' }}>
                {bubblePrefs.bubbleOpacityPercent}%
              </span>
            </div>
            <input
              type="range"
              min={20}
              max={100}
              step={5}
              value={bubblePrefs.bubbleOpacityPercent}
              onChange={(e) => onOpacityChange(Number(e.target.value))}
              aria-label="氣泡不透明度"
              className="w-full accent-[var(--primary)] cursor-pointer"
            />
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          {/* Fade after N seconds */}
          <div className="space-y-2">
            <DurationSettingRow
              title="顯示幾秒後變為透明"
              currentSeconds={bubblePrefs.fadeAfterSeconds}
              helpDescription="氣泡閒置達到指定秒數後會自動降低不透明度（與是否貼邊分開設定）。最長可設定 1 小時，亦可選擇「永不」。"
              onSecondsChange={onFadeAfterSecondsChange}
            />

            {bubblePrefs.fadeAfterSeconds > 0 && (
              <div className="space-y-1.5 pt-1">
                <div className="flex items-center justify-between">
                  <span className="text-sm">變透明後的不透明度</span>
                  <span className="text-xs font-mono-tabular font-semibold" style={{ color: 'var(--secondary)' }}>
                    {bubblePrefs.fadedOpacityPercent}%
                  </span>
                </div>
                <input
                  type="range"
                  min={10}
                  max={80}
                  step={5}
                  value={bubblePrefs.fadedOpacityPercent}
                  onChange={(e) => onFadedOpacityChange(Number(e.target.value))}
                  aria-label="變透明後的不透明度"
                  className="w-full accent-[var(--secondary)] cursor-pointer"
                />
              </div>
            )}
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          {/* Edge Dock */}
          <div className="space-y-3">
            <div className="flex items-center justify-between gap-2">
              <span className="flex-1 text-sm font-semibold">閒置時自動貼邊隱藏</span>
              <HelpIconButton
                title="閒置時自動貼邊隱藏"
                description="開啟後閒置一段時間會讓大頭貼切邊縮入螢幕左右邊緣，點擊邊緣即可再次呼出。"
              />
              <SwitchControl
                checked={bubblePrefs.edgeDockEnabled}
                onChange={onToggleEdgeDockEnabled}
                ariaLabel="閒置時自動貼邊隱藏"
              />
            </div>

            {bubblePrefs.edgeDockEnabled && (
              <div className="space-y-3">
                <DurationSettingRow
                  title="閒置幾秒後貼邊"
                  currentSeconds={bubblePrefs.edgeDockIdleSeconds}
                  helpDescription="設定氣泡閒置多久後以大頭貼切邊方式靠向螢幕側邊；可選擇「永不」，或自訂最長 1 小時。"
                  onSecondsChange={onEdgeDockIdleSecondsChange}
                />

                <div className="space-y-1">
                  <div className="flex items-center justify-between">
                    <span className="text-sm">貼邊後的不透明度</span>
                    <span className="text-xs font-mono-tabular font-semibold" style={{ color: 'var(--secondary)' }}>
                      {bubblePrefs.dockedOpacityPercent}%
                    </span>
                  </div>
                  <input
                    type="range"
                    min={15}
                    max={100}
                    step={5}
                    value={bubblePrefs.dockedOpacityPercent}
                    onChange={(e) => onDockedOpacityChange(Number(e.target.value))}
                    aria-label="貼邊後的不透明度"
                    className="w-full accent-[var(--secondary)] cursor-pointer"
                  />
                </div>

                <div className="space-y-1">
                  <div className="flex items-center justify-between">
                    <span className="text-sm">貼邊後的大小</span>
                    <span className="text-xs font-mono-tabular font-semibold" style={{ color: 'var(--secondary)' }}>
                      {bubblePrefs.dockedSizeDp} dp
                    </span>
                  </div>
                  <input
                    type="range"
                    min={32}
                    max={80}
                    step={4}
                    value={bubblePrefs.dockedSizeDp}
                    onChange={(e) => onDockedSizeChange(Number(e.target.value))}
                    aria-label="貼邊後的大小"
                    className="w-full accent-[var(--secondary)] cursor-pointer"
                  />
                </div>
              </div>
            )}
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          {/* Auto Hide Entire Bubble */}
          <DurationSettingRow
            title="小氣泡幾秒後完全關閉隱藏"
            currentSeconds={bubblePrefs.autoHideSeconds}
            helpDescription="時間到後關閉整個小氣泡（與「訊息內容自動隱藏」獨立運作）。最長可設定 1 小時，亦可選擇「永不」。"
            onSecondsChange={onAutoHideSecondsChange}
          />
        </SectionCard>

        {/* 5. Tap + Four-Directional Swipe Gesture Customizer */}
        <SectionCard
          title="點擊與四向滑動自訂操作"
          helpDescription="可自由定製「點擊小氣泡」及上／下／左／右滑動時要執行的功能，點擊任一方向右側可更換動作。"
        >
          <div className="divide-y" style={{ borderColor: 'var(--border-outline-variant)' }}>
            {/* Tap Action */}
            <div className="flex w-full min-h-[54px] items-center justify-between gap-2 py-2">
              <button
                type="button"
                onClick={() => setEditingTapAction(true)}
                className="flex flex-1 min-w-0 items-center gap-3 text-left hover:bg-black/5 dark:hover:bg-white/5 rounded-xl px-1 py-1 transition-colors cursor-pointer"
              >
                <div
                  className="flex h-[34px] w-[34px] shrink-0 items-center justify-center rounded-full"
                  style={{
                    backgroundColor: 'var(--bg-surface-variant)',
                    color: 'var(--primary)',
                  }}
                >
                  <Fingerprint className="h-[18px] w-[18px]" />
                </div>
                <span className="text-sm font-semibold">點擊小氣泡</span>
              </button>

              <HelpIconButton
                title={`點擊小氣泡：${BUBBLE_SWIPE_ACTION_META[bubblePrefs.tapAction].label}`}
                description={BUBBLE_SWIPE_ACTION_META[bubblePrefs.tapAction].description}
              />

              <button
                type="button"
                onClick={() => setEditingTapAction(true)}
                className="flex items-center gap-1 shrink-0 cursor-pointer"
              >
                <span
                  className="rounded-lg px-2.5 py-1 text-xs font-medium whitespace-nowrap"
                  style={{
                    backgroundColor: 'var(--primary-container)',
                    color: 'var(--on-primary-container)',
                  }}
                >
                  {BUBBLE_SWIPE_ACTION_META[bubblePrefs.tapAction].label}
                </span>
                <ChevronRight
                  className="h-[18px] w-[18px]"
                  style={{ color: 'var(--text-on-surface-variant)' }}
                />
              </button>
            </div>

            {/* 4-way Swipe Directions */}
            {Object.values(SwipeDirection).map((direction) => {
              const dirMeta = SWIPE_DIRECTION_META[direction];
              const act = actionForDirection(bubblePrefs, direction);
              const actMeta = BUBBLE_SWIPE_ACTION_META[act];
              return (
                <div
                  key={direction}
                  className="flex w-full min-h-[54px] items-center justify-between gap-2 py-2"
                >
                  <button
                    type="button"
                    onClick={() => setEditingDirection(direction)}
                    className="flex flex-1 min-w-0 items-center gap-3 text-left hover:bg-black/5 dark:hover:bg-white/5 rounded-xl px-1 py-1 transition-colors cursor-pointer"
                  >
                    <div
                      className="flex h-[34px] w-[34px] shrink-0 items-center justify-center rounded-full text-base font-bold"
                      style={{
                        backgroundColor: 'var(--bg-surface-variant)',
                        color: 'var(--primary)',
                      }}
                    >
                      {dirMeta.arrow}
                    </div>
                    <span className="text-sm font-semibold">{dirMeta.label}</span>
                  </button>

                  <HelpIconButton
                    title={`${dirMeta.label}：${actMeta.label}`}
                    description={actMeta.description}
                  />

                  <button
                    type="button"
                    onClick={() => setEditingDirection(direction)}
                    className="flex items-center gap-1 shrink-0 cursor-pointer"
                  >
                    <span
                      className="rounded-lg px-2.5 py-1 text-xs font-medium whitespace-nowrap"
                      style={{
                        backgroundColor: 'var(--primary-container)',
                        color: 'var(--on-primary-container)',
                      }}
                    >
                      {actMeta.label}
                    </span>
                    <ChevronRight
                      className="h-[18px] w-[18px]"
                      style={{ color: 'var(--text-on-surface-variant)' }}
                    />
                  </button>
                </div>
              );
            })}
          </div>
        </SectionCard>
      </div>
    </div>
  );
};

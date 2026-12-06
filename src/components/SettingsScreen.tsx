import React, { useState } from 'react';
import {
  AlertTriangle,
  Bell,
  CheckCircle2,
  ChevronDown,
  ChevronRight,
  ChevronUp,
  Lock,
  Music,
  Play,
  RefreshCw,
  Trash,
  Trash2,
  Volume2,
} from 'lucide-react';
import {
  APP_SOURCE_META,
  AppSource,
  ChatControlEntity,
  PermissionStatus,
  ReplaceSoundMode,
  UserPreferences,
} from '../types/models';
import { formatRetentionLabel } from '../utils/formatters';
import { resolveSoundTitle, SYSTEM_SOUND_OPTIONS } from '../utils/soundPlayer';
import { ConfirmDialog, HelpIconButton, SwitchControl, ThreeDotsMenuButton } from './CommonComponents';

interface SettingsScreenProps {
  totalMessageCount: number;
  maxRetentionCount: number;
  chatControls: ChatControlEntity[];
  preferences: UserPreferences;
  permissionStatus: PermissionStatus;
  onOpenLeftMenu: () => void;
  onToggleCaptureLine: (enabled: boolean) => void;
  onToggleCaptureLineWorks: (enabled: boolean) => void;
  onToggleCaptureGroups: (enabled: boolean) => void;
  onToggleStackedNotification: (enabled: boolean) => void;
  onToggleQuietPreview: (enabled: boolean) => void;
  onToggleKeepOriginalNotification: (keep: boolean) => void;
  onToggleReplaceOriginalNotification: (replace: boolean) => void;
  onToggleReplaceWithSound: (enabled: boolean) => void;
  onChangeReplaceSoundMode: (mode: ReplaceSoundMode) => void;
  onSelectCustomSystemSoundUri: (uri: string | null) => void;
  onRefreshCapturedSounds: () => void;
  onPreviewCurrentSound: () => void;
  onHistoryRetentionChange: (hours: number) => void;
  onPurgeExpiredNow: () => void;
  onToggleChatEnhanced: (control: ChatControlEntity, enabled: boolean) => void;
  onDeleteConversation: (conversationKey: string) => void;
  onRequestNotificationAccess: () => void;
  onRequestPostNotification: () => void;
  onTriggerLineTestBurst: () => void;
  onTriggerWorksTestBurst: () => void;
  onClearAllHistory: () => void;
}

const SettingsCard: React.FC<{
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

export const SettingsScreen: React.FC<SettingsScreenProps> = ({
  totalMessageCount,
  maxRetentionCount,
  chatControls,
  preferences,
  permissionStatus,
  onOpenLeftMenu,
  onToggleCaptureLine,
  onToggleCaptureLineWorks,
  onToggleCaptureGroups,
  onToggleStackedNotification,
  onToggleQuietPreview,
  onToggleKeepOriginalNotification,
  onToggleReplaceOriginalNotification,
  onToggleReplaceWithSound,
  onChangeReplaceSoundMode,
  onSelectCustomSystemSoundUri,
  onRefreshCapturedSounds,
  onPreviewCurrentSound,
  onHistoryRetentionChange,
  onPurgeExpiredNow,
  onToggleChatEnhanced,
  onDeleteConversation,
  onRequestNotificationAccess,
  onRequestPostNotification,
  onTriggerLineTestBurst,
  onTriggerWorksTestBurst,
  onClearAllHistory,
}) => {
  const [showClearAllDialog, setShowClearAllDialog] = useState(false);
  const [pendingDeleteControl, setPendingDeleteControl] = useState<ChatControlEntity | null>(null);
  const [showSoundSettingsSheet, setShowSoundSettingsSheet] = useState(false);
  const [showSystemSoundPicker, setShowSystemSoundPicker] = useState(false);
  const [isChatControlsVisible, setIsChatControlsVisible] = useState(false);

  const personalControls = chatControls.filter((c) => !c.isGroupChat);
  const customSoundTitle = resolveSoundTitle(preferences.customSystemSoundUri);
  const capturedLineTitle = resolveSoundTitle(preferences.capturedLineSoundUri);
  const capturedWorksTitle = resolveSoundTitle(preferences.capturedWorksSoundUri);

  const storageProgress = Math.min(
    100,
    Math.max(0, (totalMessageCount / maxRetentionCount) * 100),
  );

  const activeSoundSummary =
    preferences.replaceSoundMode === ReplaceSoundMode.FOLLOW_ORIGINAL_APP
      ? `目前：沿用 LINE 原來聲音（${
          capturedLineTitle ??
          (preferences.capturedLineSoundUri ? '已擷取 LINE 原生音效' : '待擷取（暫用系統預設音）')
        }）`
      : `目前：${customSoundTitle ?? '系統預設通知音'}`;

  return (
    <div
      className="h-full overflow-y-auto px-4 py-3"
      style={{ backgroundColor: 'var(--bg-canvas)' }}
    >
      <div className="mx-auto max-w-2xl space-y-4 pb-8">
        {/* Confirm Single Conversation Delete */}
        <ConfirmDialog
          open={pendingDeleteControl !== null}
          title={`刪除「${pendingDeleteControl?.senderName ?? ''}」的歷史訊息？`}
          description="將僅刪除與此聯絡人的本機歷史紀錄，其他聯絡人紀錄會保留。"
          confirmLabel="刪除紀錄"
          onCancel={() => setPendingDeleteControl(null)}
          onConfirm={() => {
            if (pendingDeleteControl) {
              onDeleteConversation(pendingDeleteControl.conversationKey);
            }
            setPendingDeleteControl(null);
          }}
        />

        {/* Confirm Clear All */}
        <ConfirmDialog
          open={showClearAllDialog}
          title="清除全部本機訊息紀錄？"
          description={`將刪除裝置內保存的所有（${totalMessageCount} 則）預覽紀錄，並清除通知列的預覽卡片。`}
          confirmLabel="全部清除"
          onCancel={() => setShowClearAllDialog(false)}
          onConfirm={() => {
            setShowClearAllDialog(false);
            onClearAllHistory();
          }}
        />

        {/* Sound Settings Bottom Sheet / Modal */}
        {showSoundSettingsSheet && (
          <div
            className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/50 backdrop-blur-xs"
            role="dialog"
            aria-modal="true"
            onClick={() => {
              setShowSoundSettingsSheet(false);
              setShowSystemSoundPicker(false);
            }}
          >
            <div
              className="w-full max-w-lg rounded-t-3xl sm:rounded-2xl border p-5 shadow-2xl space-y-3 max-h-[88vh] overflow-y-auto"
              style={{
                backgroundColor: 'var(--bg-surface)',
                borderColor: 'var(--border-outline-variant)',
                color: 'var(--text-on-surface)',
              }}
              onClick={(e) => e.stopPropagation()}
            >
              <div className="mx-auto h-1.5 w-10 rounded-full bg-slate-300 dark:bg-slate-700 sm:hidden" />
              <h3 className="text-lg font-bold">設定替換通知提示音</h3>
              <p className="text-xs leading-relaxed" style={{ color: 'var(--text-on-surface-variant)' }}>
                選擇替換原版通知時要播放的系統通知音，或自動沿用 LINE / LINE WORKS 原來的通知聲音。
              </p>

              {/* Mode 1: System Notification Sound */}
              <div
                onClick={() => onChangeReplaceSoundMode(ReplaceSoundMode.SYSTEM_SOUND)}
                className="rounded-[14px] p-3.5 space-y-2.5 cursor-pointer transition-colors"
                style={{
                  backgroundColor:
                    preferences.replaceSoundMode === ReplaceSoundMode.SYSTEM_SOUND
                      ? 'color-mix(in srgb, var(--primary-container) 35%, transparent)'
                      : 'var(--bg-surface)',
                  border: `${
                    preferences.replaceSoundMode === ReplaceSoundMode.SYSTEM_SOUND ? '1.5px' : '1px'
                  } solid ${
                    preferences.replaceSoundMode === ReplaceSoundMode.SYSTEM_SOUND
                      ? 'var(--primary)'
                      : 'var(--border-outline-variant)'
                  }`,
                }}
              >
                <div className="flex items-center gap-2.5">
                  <span
                    className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full border-2"
                    style={{
                      borderColor:
                        preferences.replaceSoundMode === ReplaceSoundMode.SYSTEM_SOUND
                          ? 'var(--primary)'
                          : 'var(--border-outline)',
                    }}
                  >
                    {preferences.replaceSoundMode === ReplaceSoundMode.SYSTEM_SOUND && (
                      <span
                        className="h-2.5 w-2.5 rounded-full"
                        style={{ backgroundColor: 'var(--primary)' }}
                      />
                    )}
                  </span>
                  <div className="min-w-0 flex-1">
                    <div className="text-sm font-semibold">使用系統通知音</div>
                    <div className="text-xs" style={{ color: 'var(--primary)' }}>
                      目前音效：{customSoundTitle ?? '系統預設通知音'}
                    </div>
                  </div>
                </div>

                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={(e) => {
                      e.stopPropagation();
                      setShowSystemSoundPicker((prev) => !prev);
                    }}
                    className="inline-flex min-h-[40px] flex-1 items-center justify-center gap-1.5 rounded-[10px] px-3 py-2 text-xs font-semibold whitespace-nowrap cursor-pointer"
                    style={{
                      backgroundColor: 'var(--primary)',
                      color: 'var(--on-primary)',
                    }}
                  >
                    <Music className="h-4 w-4 shrink-0" />
                    進入替換系統通知音
                  </button>

                  {preferences.customSystemSoundUri && (
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        onSelectCustomSystemSoundUri(null);
                      }}
                      className="min-h-[40px] rounded-[10px] border px-3 py-2 text-xs font-semibold whitespace-nowrap cursor-pointer"
                      style={{
                        borderColor: 'var(--border-outline)',
                        color: 'var(--text-on-surface)',
                      }}
                    >
                      恢復預設
                    </button>
                  )}
                </div>

                {showSystemSoundPicker && (
                  <div
                    className="rounded-xl border p-2 space-y-1"
                    style={{
                      backgroundColor: 'var(--bg-surface)',
                      borderColor: 'var(--border-outline-variant)',
                    }}
                    onClick={(e) => e.stopPropagation()}
                  >
                    {SYSTEM_SOUND_OPTIONS.map((opt) => {
                      const active =
                        (preferences.customSystemSoundUri ?? 'system://default') === opt.uri;
                      return (
                        <button
                          key={opt.uri}
                          type="button"
                          onClick={() => {
                            onSelectCustomSystemSoundUri(
                              opt.uri === 'system://default' ? null : opt.uri,
                            );
                            onChangeReplaceSoundMode(ReplaceSoundMode.SYSTEM_SOUND);
                            setShowSystemSoundPicker(false);
                          }}
                          className="flex w-full items-center justify-between rounded-lg px-3 py-2 text-xs font-medium hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                          style={{
                            color: active ? 'var(--primary)' : 'var(--text-on-surface)',
                          }}
                        >
                          <span>{opt.title}</span>
                          {active && <CheckCircle2 className="h-4 w-4 shrink-0" />}
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>

              {/* Mode 2: Follow Original App Sound */}
              <div
                onClick={() => onChangeReplaceSoundMode(ReplaceSoundMode.FOLLOW_ORIGINAL_APP)}
                className="rounded-[14px] p-3.5 space-y-2.5 cursor-pointer transition-colors"
                style={{
                  backgroundColor:
                    preferences.replaceSoundMode === ReplaceSoundMode.FOLLOW_ORIGINAL_APP
                      ? 'color-mix(in srgb, var(--line-container) 45%, transparent)'
                      : 'var(--bg-surface)',
                  border: `${
                    preferences.replaceSoundMode === ReplaceSoundMode.FOLLOW_ORIGINAL_APP
                      ? '1.5px'
                      : '1px'
                  } solid ${
                    preferences.replaceSoundMode === ReplaceSoundMode.FOLLOW_ORIGINAL_APP
                      ? 'var(--line-accent)'
                      : 'var(--border-outline-variant)'
                  }`,
                }}
              >
                <div className="flex items-center gap-2.5">
                  <span
                    className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full border-2"
                    style={{
                      borderColor:
                        preferences.replaceSoundMode === ReplaceSoundMode.FOLLOW_ORIGINAL_APP
                          ? 'var(--line-accent)'
                          : 'var(--border-outline)',
                    }}
                  >
                    {preferences.replaceSoundMode === ReplaceSoundMode.FOLLOW_ORIGINAL_APP && (
                      <span
                        className="h-2.5 w-2.5 rounded-full"
                        style={{ backgroundColor: 'var(--line-accent)' }}
                      />
                    )}
                  </span>
                  <div className="min-w-0 flex-1">
                    <div className="text-sm font-semibold">沿用 LINE / LINE WORKS 原來的聲音</div>
                    <div className="text-xs" style={{ color: 'var(--text-on-surface-variant)' }}>
                      當收到 LINE / LINE WORKS 通知時自動擷取其頻道音效並套用；尚未擷取前會暫時使用系統通知音。
                    </div>
                  </div>
                </div>

                <div
                  className="rounded-[10px] p-2.5 text-xs space-y-1"
                  style={{
                    backgroundColor: 'color-mix(in srgb, var(--bg-surface) 75%, transparent)',
                  }}
                >
                  <div>
                    {preferences.capturedLineSoundUri
                      ? `• LINE：已擷取原生音效（${capturedLineTitle ?? 'LINE 專用通知音'}）`
                      : '• LINE：尚未擷取（收到下一則 LINE 通知後自動記憶）'}
                  </div>
                  <div>
                    {preferences.capturedWorksSoundUri
                      ? `• LINE WORKS：已擷取原生音效（${capturedWorksTitle ?? 'WORKS 專用通知音'}）`
                      : '• LINE WORKS：尚未擷取（收到下一則 WORKS 通知後自動記憶）'}
                  </div>
                </div>

                <button
                  type="button"
                  onClick={(e) => {
                    e.stopPropagation();
                    onRefreshCapturedSounds();
                  }}
                  className="inline-flex min-h-[40px] w-full items-center justify-center gap-1.5 rounded-[10px] border px-3 py-2 text-xs font-semibold whitespace-nowrap hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                  style={{
                    borderColor: 'var(--border-outline)',
                    color: 'var(--text-on-surface)',
                  }}
                >
                  <RefreshCw className="h-4 w-4 shrink-0" />
                  重新掃描通知列中的 LINE 音效
                </button>
              </div>

              <div className="grid grid-cols-2 gap-2.5 pt-1">
                <button
                  type="button"
                  onClick={onPreviewCurrentSound}
                  className="inline-flex min-h-[44px] items-center justify-center gap-1.5 rounded-xl border px-3 py-2 text-xs font-semibold whitespace-nowrap hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                  style={{
                    borderColor: 'var(--border-outline)',
                    color: 'var(--text-on-surface)',
                  }}
                >
                  <Volume2 className="h-4 w-4 shrink-0" />
                  試聽音效
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setShowSoundSettingsSheet(false);
                    setShowSystemSoundPicker(false);
                  }}
                  className="inline-flex min-h-[44px] items-center justify-center rounded-xl px-3 py-2 text-xs font-semibold whitespace-nowrap cursor-pointer"
                  style={{
                    backgroundColor: 'var(--primary)',
                    color: 'var(--on-primary)',
                  }}
                >
                  完成
                </button>
              </div>
            </div>
          </div>
        )}

        {/* Top Header with Left Three-Dots Menu Button + Help Icon */}
        <div className="flex items-center gap-1 -ml-2">
          <ThreeDotsMenuButton masterEnabled={preferences.masterEnabled} onClick={onOpenLeftMenu} />
          <h1
            className="flex-1 text-2xl font-bold tracking-tight"
            style={{ color: 'var(--text-on-surface)' }}
          >
            隱私與設定
          </h1>
          <HelpIconButton
            title="隱私與設定"
            description="純本機運作、無網路權限、不傳輸任何對話資料；可分別設定擷取來源、群組訊息、提示音及本機保存時間。"
          />
        </div>

        {/* 1. Local Storage & Privacy Card */}
        <SettingsCard title="隱私與本機容量">
          <div className="flex items-center gap-2.5">
            <div
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full"
              style={{
                backgroundColor: 'var(--line-container)',
                color: 'var(--on-line-container)',
              }}
            >
              <Lock className="h-[18px] w-[18px]" />
            </div>
            <span className="flex-1 text-sm font-semibold">訊息只留在自己的裝置</span>
            <HelpIconButton
              title="訊息只留在自己的裝置"
              description="所有紀錄僅存於瀏覽器本機儲存空間，不上傳至雲端，超過 300 則會自動淘汰最舊紀錄。"
            />
          </div>

          <div className="space-y-2 pt-1">
            <div className="flex items-center justify-between text-sm">
              <span>本機已儲存訊息</span>
              <span className="text-xs font-mono-tabular font-semibold" style={{ color: 'var(--primary)' }}>
                {totalMessageCount} / {maxRetentionCount} 則
              </span>
            </div>
            <div
              className="h-2 w-full overflow-hidden rounded-full"
              style={{ backgroundColor: 'var(--bg-surface-variant)' }}
            >
              <div
                className="h-full rounded-full transition-all duration-200"
                style={{
                  width: `${storageProgress}%`,
                  backgroundColor: 'var(--primary)',
                }}
              />
            </div>
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          <div className="space-y-2">
            <div className="flex items-center gap-2">
              <span className="flex-1 text-sm font-semibold">歷史訊息保留時長</span>
              <span className="text-xs font-mono-tabular font-semibold" style={{ color: 'var(--primary)' }}>
                {formatRetentionLabel(preferences.historyRetentionHours)}
              </span>
              <HelpIconButton
                title="歷史訊息保留時長"
                description={
                  preferences.historyRetentionHours <= 0
                    ? '目前設定為不限時間，最多保留最新 300 則本機訊息。'
                    : '超過保留時長的歷史訊息會自動刪除，您也可以點選下方按鈕立即清理過期紀錄。'
                }
              />
            </div>
            <div className="flex items-center gap-2 overflow-x-auto pb-1 no-scrollbar">
              {[0, 1, 6, 24, 72, 168].map((hours) => {
                const active = preferences.historyRetentionHours === hours;
                return (
                  <button
                    key={hours}
                    type="button"
                    onClick={() => onHistoryRetentionChange(hours)}
                    className="min-h-[36px] rounded-lg border px-3 py-1 text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer"
                    style={
                      active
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
                    {formatRetentionLabel(hours)}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="flex flex-wrap gap-2 pt-1">
            {preferences.historyRetentionHours > 0 && (
              <button
                type="button"
                disabled={totalMessageCount === 0}
                onClick={onPurgeExpiredNow}
                className="min-h-[44px] flex-1 rounded-xl border px-3 py-2 text-xs font-semibold whitespace-nowrap hover:bg-black/5 dark:hover:bg-white/5 disabled:opacity-45 cursor-pointer disabled:cursor-not-allowed"
                style={{
                  borderColor: 'var(--border-outline)',
                  color: 'var(--text-on-surface)',
                }}
              >
                清理過期訊息
              </button>
            )}
            <button
              type="button"
              disabled={totalMessageCount === 0}
              onClick={() => setShowClearAllDialog(true)}
              className="inline-flex min-h-[44px] flex-1 items-center justify-center gap-1.5 rounded-xl border px-3 py-2 text-xs font-semibold whitespace-nowrap hover:bg-black/5 dark:hover:bg-white/5 disabled:opacity-45 cursor-pointer disabled:cursor-not-allowed"
              style={{
                borderColor: 'var(--border-outline)',
                color: 'var(--text-on-surface)',
              }}
            >
              <Trash className="h-4 w-4 shrink-0" />
              立即刪除歷史訊息
            </button>
          </div>
        </SettingsCard>

        {/* 2. Source & Notification Toggles */}
        <SettingsCard title="擷取來源與通知列預覽">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2.5 min-w-0 flex-1">
              <span
                className="h-3 w-3 rounded-full shrink-0"
                style={{ backgroundColor: 'var(--line-accent)' }}
              />
              <span className="text-sm font-semibold">LINE</span>
            </div>
            <HelpIconButton
              title="LINE"
              description={
                permissionStatus.isLineInstalled
                  ? `已偵測安裝 (${APP_SOURCE_META[AppSource.LINE].primaryPackageName})。開啟後將擷取 LINE 的個人與群組通知並提供預覽。`
                  : `此裝置尚未安裝 LINE (${APP_SOURCE_META[AppSource.LINE].primaryPackageName})。開啟後可於安裝後自動擷取 LINE 訊息，亦可先使用測試功能預覽。`
              }
            />
            <SwitchControl
              checked={preferences.captureLineEnabled}
              onChange={onToggleCaptureLine}
              ariaLabel="擷取 LINE 訊息"
            />
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2.5 min-w-0 flex-1">
              <span
                className="h-3 w-3 rounded-full shrink-0"
                style={{ backgroundColor: 'var(--works-accent)' }}
              />
              <span className="text-sm font-semibold">LINE WORKS</span>
            </div>
            <HelpIconButton
              title="LINE WORKS"
              description={
                permissionStatus.isLineWorksInstalled
                  ? `已偵測安裝 (${APP_SOURCE_META[AppSource.LINE_WORKS].primaryPackageName})。開啟後將擷取 LINE WORKS 的通知進行預覽。`
                  : `此裝置尚未安裝 LINE WORKS (${APP_SOURCE_META[AppSource.LINE_WORKS].primaryPackageName})。開啟後將於安裝後自動擷取，亦可透過測試功能體驗。`
              }
            />
            <SwitchControl
              checked={preferences.captureLineWorksEnabled}
              onChange={onToggleCaptureLineWorks}
              ariaLabel="擷取 LINE WORKS 訊息"
            />
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2.5 min-w-0 flex-1">
              <span
                className="h-3 w-3 rounded-full shrink-0"
                style={{ backgroundColor: 'var(--group-accent)' }}
              />
              <span className="text-sm font-semibold">接收群組訊息</span>
            </div>
            <HelpIconButton
              title="接收群組訊息"
              description="開啟後會擷取並顯示來自群組的訊息與氣泡，同群組的所有成員訊息會整合在同一個群組卡片與同一個小氣泡內；關閉後，新的群組通知會保留原樣、不進入預覽。"
            />
            <SwitchControl
              checked={preferences.captureGroupsEnabled}
              onChange={onToggleCaptureGroups}
              ariaLabel="接收群組訊息"
            />
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          <div className="flex items-center justify-between gap-2">
            <span className="flex-1 text-sm font-semibold">通知列下拉連環預覽</span>
            <HelpIconButton
              title="通知列下拉連環預覽"
              description="在系統通知列產生可下拉逐則閱讀的預覽卡片。"
            />
            <SwitchControl
              checked={preferences.showStackedNotificationEnabled}
              onChange={onToggleStackedNotification}
              ariaLabel="通知列下拉連環預覽"
            />
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          <div className="flex items-center justify-between gap-2">
            <span className="flex-1 text-sm font-semibold">靜音預覽模式（保留原版時建議開啟）</span>
            <HelpIconButton
              title="靜音預覽模式"
              description={
                preferences.keepOriginalNotification && preferences.replaceOriginalNotification
                  ? '目前已同時開啟「保留」與「替換」原始通知，本預覽強制維持靜音，僅播放 LINE 原始通知音。'
                  : preferences.replaceOriginalNotification
                    ? '目前已開啟「替換 LINE 原始通知」，提示音改由下方「原始通知選項」控制。'
                    : '由原版 LINE 發出提示音，本預覽通知不重複響鈴震動。'
              }
            />
            <SwitchControl
              checked={preferences.quietPreviewEnabled}
              disabled={preferences.replaceOriginalNotification}
              onChange={onToggleQuietPreview}
              ariaLabel="靜音預覽模式"
            />
          </div>
        </SettingsCard>

        {/* 2b. Original Notification Options */}
        <SettingsCard title="原始通知選項">
          <div className="flex items-center justify-between gap-2 py-0.5">
            <span className="flex-1 text-sm font-semibold">保留 LINE 原始通知</span>
            <HelpIconButton
              title="保留 LINE 原始通知"
              description="保留原版 LINE / LINE WORKS 通知與其提示音。若與下方「替換」同時開啟，將僅播放 LINE 原始通知音。"
            />
            <SwitchControl
              checked={preferences.keepOriginalNotification}
              onChange={onToggleKeepOriginalNotification}
              ariaLabel="保留 LINE 原始通知"
            />
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          <div className="flex items-center justify-between gap-2 py-0.5">
            <span className="flex-1 text-sm font-semibold">替換 LINE 原始通知</span>
            <HelpIconButton
              title="替換 LINE 原始通知"
              description="啟用智能堆疊取代預覽；僅開啟此項且關閉「保留」時，會自動移除重複的原版通知。"
            />
            <SwitchControl
              checked={preferences.replaceOriginalNotification}
              onChange={onToggleReplaceOriginalNotification}
              ariaLabel="替換 LINE 原始通知"
            />
          </div>

          {preferences.keepOriginalNotification && preferences.replaceOriginalNotification ? (
            <div
              className="rounded-xl p-3 text-xs leading-relaxed"
              style={{
                backgroundColor: 'var(--secondary-container)',
                color: 'var(--on-secondary-container)',
              }}
            >
              目前同時開啟「保留」與「替換」，本 App 預覽通知會保持靜音，僅播放 LINE 原始通知音。
            </div>
          ) : (
            preferences.replaceOriginalNotification && (
              <>
                <hr style={{ borderColor: 'var(--border-outline-variant)' }} />
                <div
                  onClick={() => {
                    if (preferences.replaceWithSoundEnabled) {
                      onRefreshCapturedSounds();
                      setShowSoundSettingsSheet(true);
                    } else {
                      onToggleReplaceWithSound(true);
                    }
                  }}
                  className="flex items-center justify-between gap-2 rounded-xl pl-3 py-1.5 cursor-pointer hover:bg-black/5 dark:hover:bg-white/5"
                >
                  <span className="flex-1 text-sm font-semibold">替換通知時播放提示音與震動</span>
                  <HelpIconButton
                    title="替換通知時播放提示音與震動"
                    description="由於已取代並移除原版 LINE 通知，開啟此項可由本 App 發出新訊息提示音（點擊可設定音效）。"
                  />
                  <SwitchControl
                    checked={preferences.replaceWithSoundEnabled}
                    onChange={onToggleReplaceWithSound}
                    ariaLabel="替換通知時播放提示音與震動"
                  />
                </div>

                {preferences.replaceWithSoundEnabled && (
                  <button
                    type="button"
                    onClick={() => {
                      onRefreshCapturedSounds();
                      setShowSoundSettingsSheet(true);
                    }}
                    className="ml-3 flex w-[calc(100%-0.75rem)] items-center gap-2.5 rounded-xl border px-3 py-2.5 text-left transition-colors hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                    style={{
                      backgroundColor:
                        'color-mix(in srgb, var(--bg-surface-variant) 50%, transparent)',
                      borderColor: 'var(--border-outline-variant)',
                    }}
                  >
                    <Music className="h-5 w-5 shrink-0" style={{ color: 'var(--primary)' }} />
                    <div className="min-w-0 flex-1">
                      <div className="text-sm font-semibold">更換系統通知音 / 沿用 LINE 聲音</div>
                      <div
                        className="text-xs truncate"
                        style={{ color: 'var(--text-on-surface-variant)' }}
                      >
                        {activeSoundSummary}
                      </div>
                    </div>
                    <ChevronRight
                      className="h-5 w-5 shrink-0"
                      style={{ color: 'var(--text-on-surface-variant)' }}
                    />
                  </button>
                )}
              </>
            )
          )}

          {preferences.replaceOriginalNotification &&
            (!permissionStatus.postNotificationsGranted ||
              !permissionStatus.notificationListenerGranted) && (
              <div
                className="rounded-xl p-3 space-y-2"
                style={{
                  backgroundColor: 'var(--warning-container)',
                  color: 'var(--on-warning-container)',
                }}
              >
                <p className="text-xs leading-relaxed">
                  {preferences.keepOriginalNotification
                    ? '需要授權「通知讀取存取權」與「顯示通知權限」，才能即時顯示本 App 的訊息預覽。'
                    : '需要授權「通知讀取存取權」與「顯示通知權限」，才能移除 LINE 原生通知並顯示本 App 的取代預覽。'}
                </p>
                {!permissionStatus.postNotificationsGranted && (
                  <button
                    type="button"
                    onClick={onRequestPostNotification}
                    className="min-h-[38px] rounded-[10px] border px-3 py-1.5 text-xs font-semibold cursor-pointer"
                    style={{ borderColor: 'currentColor' }}
                  >
                    立即授權顯示通知
                  </button>
                )}
              </div>
            )}
        </SettingsCard>

        {/* 2c. Per-Chat Control List (Personal Contacts only, Collapsible) */}
        <div
          className="rounded-[18px] border p-4"
          style={{
            backgroundColor: 'var(--bg-surface)',
            borderColor: 'var(--border-outline-variant)',
          }}
        >
          <div
            role="button"
            tabIndex={0}
            onClick={() => setIsChatControlsVisible((prev) => !prev)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' || e.key === ' ') {
                e.preventDefault();
                setIsChatControlsVisible((prev) => !prev);
              }
            }}
            className="flex items-center gap-2 rounded-xl py-0.5 cursor-pointer"
          >
            <div className="min-w-0 flex-1">
              <div className="text-base font-bold" style={{ color: 'var(--text-on-surface)' }}>
                個別聊天控制
              </div>
              <div className="text-xs" style={{ color: 'var(--text-on-surface-variant)' }}>
                個人聯絡人 {personalControls.length} 位
              </div>
            </div>

            <HelpIconButton
              title="個別聊天控制"
              description="可針對特定個人聯絡人獨立開啟或關閉增強通知。群組訊息已統一以群組為單位運作，可由上方「接收群組訊息」或進入群組聊天室切換。"
            />

            <span
              className="inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-xs font-medium whitespace-nowrap shrink-0"
              style={{
                backgroundColor: 'var(--bg-surface-variant)',
                color: 'var(--text-on-surface-variant)',
              }}
            >
              <span>{isChatControlsVisible ? '點擊隱藏' : '點擊展開'}</span>
              {isChatControlsVisible ? (
                <ChevronUp className="h-4 w-4 shrink-0" />
              ) : (
                <ChevronDown className="h-4 w-4 shrink-0" />
              )}
            </span>
          </div>

          {isChatControlsVisible && (
            <div className="pt-3">
              {personalControls.length === 0 ? (
                <p className="text-xs py-2" style={{ color: 'var(--text-on-surface-variant)' }}>
                  目前沒有個人訊息紀錄，收到或測試個人訊息後即可在此個別控制。
                </p>
              ) : (
                <div className="divide-y" style={{ borderColor: 'var(--border-outline-variant)' }}>
                  {personalControls.map((control) => {
                    const dotColor =
                      control.source === AppSource.LINE
                        ? 'var(--line-accent)'
                        : 'var(--works-accent)';
                    return (
                      <div
                        key={control.conversationKey}
                        className="flex items-center justify-between gap-2 py-2.5"
                      >
                        <div className="flex items-center gap-2 min-w-0 flex-1">
                          <span
                            className="h-2.5 w-2.5 rounded-full shrink-0"
                            style={{ backgroundColor: dotColor }}
                          />
                          <div className="min-w-0">
                            <div className="text-sm font-semibold truncate">{control.senderName}</div>
                            <div className="text-xs" style={{ color: 'var(--text-on-surface-variant)' }}>
                              {APP_SOURCE_META[control.source].displayName}
                            </div>
                          </div>
                        </div>

                        <div className="flex items-center gap-1.5 shrink-0">
                          <button
                            type="button"
                            onClick={() => setPendingDeleteControl(control)}
                            aria-label={`刪除與「${control.senderName}」的歷史訊息`}
                            className="flex min-h-[40px] min-w-[40px] items-center justify-center rounded-xl hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                            style={{ color: 'var(--text-on-surface-variant)' }}
                          >
                            <Trash2 className="h-[18px] w-[18px]" />
                          </button>
                          <SwitchControl
                            checked={control.enhancedNotificationEnabled}
                            onChange={(enabled) => onToggleChatEnhanced(control, enabled)}
                            ariaLabel={`切換 ${control.senderName} 增強通知`}
                          />
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          )}
        </div>

        {/* 3. System Permissions */}
        <SettingsCard title="系統權限狀態">
          <div className="flex items-center gap-2">
            {permissionStatus.notificationListenerGranted ? (
              <CheckCircle2 className="h-[22px] w-[22px] shrink-0" style={{ color: 'var(--line-accent)' }} />
            ) : (
              <AlertTriangle
                className="h-[22px] w-[22px] shrink-0"
                style={{ color: 'var(--on-warning-container)' }}
              />
            )}
            <span className="flex-1 text-sm font-semibold">通知讀取存取權</span>
            <HelpIconButton
              title="通知讀取存取權"
              description="讓本工具即時讀取 LINE / LINE WORKS 新進通知。"
            />
            {permissionStatus.notificationListenerGranted ? (
              <span
                className="rounded-lg px-2.5 py-1 text-xs font-medium whitespace-nowrap shrink-0"
                style={{
                  backgroundColor: 'var(--line-container)',
                  color: 'var(--on-line-container)',
                }}
              >
                已開啟
              </span>
            ) : (
              <button
                type="button"
                onClick={onRequestNotificationAccess}
                className="min-h-[40px] rounded-[10px] border px-3 py-1.5 text-xs font-semibold whitespace-nowrap shrink-0 hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                style={{
                  borderColor: 'var(--border-outline)',
                  color: 'var(--primary)',
                }}
              >
                前往設定
              </button>
            )}
          </div>

          <hr style={{ borderColor: 'var(--border-outline-variant)' }} />

          <div className="flex items-center gap-2">
            {permissionStatus.postNotificationsGranted ? (
              <CheckCircle2 className="h-[22px] w-[22px] shrink-0" style={{ color: 'var(--line-accent)' }} />
            ) : (
              <AlertTriangle
                className="h-[22px] w-[22px] shrink-0"
                style={{ color: 'var(--on-warning-container)' }}
              />
            )}
            <span className="flex-1 text-sm font-semibold">顯示通知權限</span>
            <HelpIconButton
              title="顯示通知權限"
              description="讓本工具在通知列顯示展開式訊息預覽。"
            />
            {permissionStatus.postNotificationsGranted ? (
              <span
                className="rounded-lg px-2.5 py-1 text-xs font-medium whitespace-nowrap shrink-0"
                style={{
                  backgroundColor: 'var(--line-container)',
                  color: 'var(--on-line-container)',
                }}
              >
                已開啟
              </span>
            ) : (
              <button
                type="button"
                onClick={onRequestPostNotification}
                className="min-h-[40px] rounded-[10px] border px-3 py-1.5 text-xs font-semibold whitespace-nowrap shrink-0 hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                style={{
                  borderColor: 'var(--border-outline)',
                  color: 'var(--primary)',
                }}
              >
                立即授權
              </button>
            )}
          </div>
        </SettingsCard>

        {/* 4. Local Test Simulator */}
        <SettingsCard
          title="預覽效果測試"
          helpDescription="可立即模擬朋友或同事連傳多句訊息，測試通知列下拉展開、群組整合與本機紀錄上限功能。"
        >
          <div className="grid grid-cols-2 gap-2.5">
            <button
              type="button"
              onClick={onTriggerLineTestBurst}
              className="inline-flex min-h-[44px] items-center justify-center gap-1.5 rounded-xl px-3 py-2 text-xs font-semibold text-white whitespace-nowrap transition-opacity hover:opacity-90 cursor-pointer"
              style={{ backgroundColor: 'var(--line-accent)' }}
            >
              <Play className="h-4 w-4 shrink-0" />
              測試 LINE
            </button>
            <button
              type="button"
              onClick={onTriggerWorksTestBurst}
              className="inline-flex min-h-[44px] items-center justify-center gap-1.5 rounded-xl px-3 py-2 text-xs font-semibold text-white whitespace-nowrap transition-opacity hover:opacity-90 cursor-pointer"
              style={{ backgroundColor: 'var(--works-accent)' }}
            >
              <Bell className="h-4 w-4 shrink-0" />
              測試 WORKS
            </button>
          </div>
        </SettingsCard>
      </div>
    </div>
  );
};

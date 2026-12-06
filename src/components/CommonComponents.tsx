import React, { useMemo, useState } from 'react';
import { Bell, HelpCircle, MoreVertical, Shield, Users } from 'lucide-react';
import { APP_SOURCE_META, AppSource, PermissionStatus } from '../types/models';

const AVATAR_PALETTE = [
  '#06C755',
  '#1677FF',
  '#0EA5E9',
  '#8B5CF6',
  '#EC4899',
  '#F59E0B',
  '#10B981',
  '#6366F1',
];

function hashString(str: string): number {
  let hash = 0;
  for (let i = 0; i < str.length; i++) {
    hash = (hash * 31 + str.charCodeAt(i)) | 0;
  }
  return Math.abs(hash);
}

export const ThreeDotsMenuButton: React.FC<{
  masterEnabled: boolean;
  onClick: () => void;
}> = ({ masterEnabled, onClick }) => {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-label="開啟左側功能選單"
      className="relative flex min-h-[44px] min-w-[44px] items-center justify-center rounded-xl transition-colors hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer shrink-0"
      style={{ color: 'var(--text-on-surface)' }}
    >
      <MoreVertical className="h-5 w-5" />
      {!masterEnabled && (
        <span
          className="absolute top-2.5 right-2.5 h-2 w-2 rounded-full"
          style={{ backgroundColor: 'var(--error)' }}
          aria-hidden="true"
        />
      )}
    </button>
  );
};

export const HelpIconButton: React.FC<{
  title: string;
  description: string;
  tintColor?: string;
}> = ({ title, description, tintColor }) => {
  const [open, setOpen] = useState(false);

  return (
    <>
      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          setOpen(true);
        }}
        aria-label={`${title}說明`}
        className="flex min-h-[36px] min-w-[36px] items-center justify-center rounded-full transition-colors hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer shrink-0"
        style={{ color: tintColor ?? 'var(--text-on-surface-variant)' }}
      >
        <HelpCircle className="h-[18px] w-[18px]" />
      </button>

      {open && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-xs"
          role="dialog"
          aria-modal="true"
          onClick={(e) => {
            e.stopPropagation();
            setOpen(false);
          }}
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
            <div className="flex items-center gap-2.5">
              <HelpCircle className="h-5 w-5 shrink-0" style={{ color: 'var(--primary)' }} />
              <h3 className="text-base font-bold leading-snug">{title}</h3>
            </div>
            <p className="text-sm leading-relaxed" style={{ color: 'var(--text-on-surface-variant)' }}>
              {description}
            </p>
            <div className="flex justify-end pt-1">
              <button
                type="button"
                onClick={() => setOpen(false)}
                className="min-h-[40px] rounded-xl px-4 py-2 text-sm font-semibold cursor-pointer hover:bg-black/5 dark:hover:bg-white/5"
                style={{ color: 'var(--primary)' }}
              >
                我知道了
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
};

export const SenderAvatar: React.FC<{
  senderName: string;
  source: AppSource;
  isGroupChat: boolean;
  size?: number;
}> = ({ senderName, source, isGroupChat, size = 52 }) => {
  const badgeColor = isGroupChat
    ? 'var(--group-accent)'
    : source === AppSource.LINE
      ? 'var(--line-accent)'
      : 'var(--works-accent)';

  const fallbackBg = useMemo(() => {
    if (isGroupChat) return 'var(--group-accent)';
    return AVATAR_PALETTE[hashString(senderName) % AVATAR_PALETTE.length];
  }, [senderName, isGroupChat]);

  const initialText = senderName.trim().charAt(0).toUpperCase() || '?';
  const dotSize = Math.max(12, Math.round(size * 0.3));

  return (
    <div
      className="relative shrink-0"
      style={{ width: `${size}px`, height: `${size}px` }}
    >
      <div
        className="flex h-full w-full items-center justify-center rounded-full"
        style={{
          backgroundColor: fallbackBg,
          border: isGroupChat
            ? '1.5px solid var(--group-border)'
            : '1px solid var(--border-outline-variant)',
        }}
      >
        {isGroupChat ? (
          <Users
            className="text-white"
            style={{ width: `${size * 0.5}px`, height: `${size * 0.5}px` }}
          />
        ) : (
          <span
            className="font-bold text-white select-none"
            style={{ fontSize: `${Math.round(size * 0.38)}px` }}
          >
            {initialText}
          </span>
        )}
      </div>

      {/* Bottom-right corner badge dot (group violet vs LINE green vs WORKS blue) */}
      <span
        className="absolute bottom-0 right-0 flex items-center justify-center rounded-full p-[2px]"
        style={{
          width: `${dotSize}px`,
          height: `${dotSize}px`,
          backgroundColor: 'var(--bg-surface)',
        }}
        aria-hidden="true"
      >
        <span
          className="h-full w-full rounded-full"
          style={{ backgroundColor: badgeColor }}
        />
      </span>
    </div>
  );
};

export const SourceBadge: React.FC<{ source: AppSource; className?: string }> = ({
  source,
  className = '',
}) => {
  const isLine = source === AppSource.LINE;
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-lg px-2 py-0.5 text-[11px] font-semibold whitespace-nowrap shrink-0 ${className}`}
      style={{
        backgroundColor: isLine ? 'var(--line-container)' : 'var(--works-container)',
        color: isLine ? 'var(--on-line-container)' : 'var(--on-works-container)',
      }}
    >
      <span
        className="h-[7px] w-[7px] rounded-full shrink-0"
        style={{ backgroundColor: isLine ? 'var(--line-accent)' : 'var(--works-accent)' }}
        aria-hidden="true"
      />
      {APP_SOURCE_META[source].displayName}
    </span>
  );
};

export const LocalStorageBadge: React.FC<{ currentCount: number; maxCount: number }> = ({
  currentCount,
  maxCount,
}) => {
  return (
    <div
      className="inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-semibold font-mono-tabular whitespace-nowrap shrink-0"
      style={{
        backgroundColor: 'var(--bg-surface)',
        borderColor: 'var(--border-outline-variant)',
        color: 'var(--text-on-surface-variant)',
      }}
    >
      <Shield className="h-3.5 w-3.5 shrink-0" style={{ color: 'var(--primary)' }} />
      <span>
        本機 {currentCount}/{maxCount}
      </span>
    </div>
  );
};

export const PermissionSetupBanner: React.FC<{
  permissionStatus: PermissionStatus;
  onRequestNotificationAccess: () => void;
  onRequestPostNotification: () => void;
}> = ({ permissionStatus, onRequestNotificationAccess, onRequestPostNotification }) => {
  return (
    <div
      className="rounded-2xl border p-3.5 space-y-2.5"
      style={{
        backgroundColor: 'var(--warning-container)',
        color: 'var(--on-warning-container)',
        borderColor: 'color-mix(in srgb, var(--on-warning-container) 25%, transparent)',
      }}
    >
      <div className="flex items-center gap-2">
        <Bell className="h-5 w-5 shrink-0" />
        <h3 className="flex-1 text-sm font-bold">還差一步即可開始擷取連環訊息</h3>
        <HelpIconButton
          title="通知權限說明"
          description="請授權讀取通知（僅於本機處理 LINE / LINE WORKS 通知）並允許發送展開式預覽通知。"
          tintColor="var(--on-warning-container)"
        />
      </div>
      <div className="flex flex-wrap gap-2">
        {!permissionStatus.notificationListenerGranted && (
          <button
            type="button"
            onClick={onRequestNotificationAccess}
            className="flex-1 min-h-[44px] rounded-xl px-3.5 py-2 text-xs font-semibold whitespace-nowrap transition-opacity hover:opacity-90 focus-visible:outline-2 focus-visible:outline-offset-2 cursor-pointer"
            style={{
              backgroundColor: 'var(--primary)',
              color: 'var(--on-primary)',
            }}
          >
            開啟通知讀取權限
          </button>
        )}
        {!permissionStatus.postNotificationsGranted && (
          <button
            type="button"
            onClick={onRequestPostNotification}
            className="flex-1 min-h-[44px] rounded-xl border px-3.5 py-2 text-xs font-semibold whitespace-nowrap transition-colors hover:bg-black/5 dark:hover:bg-white/5 focus-visible:outline-2 focus-visible:outline-offset-2 cursor-pointer"
            style={{
              borderColor: 'currentColor',
              color: 'var(--on-warning-container)',
            }}
          >
            允許顯示預覽通知
          </button>
        )}
      </div>
    </div>
  );
};

export const SwitchControl: React.FC<{
  checked: boolean;
  disabled?: boolean;
  onChange: (checked: boolean) => void;
  ariaLabel: string;
}> = ({ checked, disabled = false, onChange, ariaLabel }) => {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={ariaLabel}
      disabled={disabled}
      onClick={(e) => {
        e.stopPropagation();
        if (!disabled) onChange(!checked);
      }}
      className={`relative inline-flex h-7 w-12 shrink-0 items-center rounded-full border-2 border-transparent transition-colors duration-150 focus-visible:outline-2 focus-visible:outline-offset-2 ${
        disabled ? 'opacity-45 cursor-not-allowed' : 'cursor-pointer'
      }`}
      style={{
        backgroundColor: checked ? 'var(--primary)' : 'var(--border-outline)',
      }}
    >
      <span
        className={`pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow-sm transition-transform duration-150 ${
          checked ? 'translate-x-5' : 'translate-x-0.5'
        }`}
      />
    </button>
  );
};

export const ConfirmDialog: React.FC<{
  open: boolean;
  title: string;
  description: string;
  confirmLabel: string;
  destructive?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}> = ({
  open,
  title,
  description,
  confirmLabel,
  destructive = true,
  onConfirm,
  onCancel,
}) => {
  if (!open) return null;
  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      onClick={onCancel}
    >
      <div
        className="w-full max-w-sm rounded-2xl border p-5 shadow-xl space-y-3"
        style={{
          backgroundColor: 'var(--bg-surface)',
          borderColor: 'var(--border-outline-variant)',
          color: 'var(--text-on-surface)',
        }}
        onClick={(e) => e.stopPropagation()}
      >
        <h3 className="text-base font-bold leading-snug">{title}</h3>
        <p className="text-sm leading-relaxed" style={{ color: 'var(--text-on-surface-variant)' }}>
          {description}
        </p>
        <div className="flex justify-end gap-2 pt-2">
          <button
            type="button"
            onClick={onCancel}
            className="min-h-[40px] rounded-xl px-4 py-2 text-sm font-medium hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
            style={{ color: 'var(--text-on-surface-variant)' }}
          >
            取消
          </button>
          <button
            type="button"
            onClick={onConfirm}
            className="min-h-[40px] rounded-xl px-4 py-2 text-sm font-semibold cursor-pointer hover:opacity-90"
            style={{
              color: destructive ? 'var(--error)' : 'var(--primary)',
            }}
          >
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
};

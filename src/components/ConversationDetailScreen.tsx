import React, { useEffect, useMemo, useRef, useState } from 'react';
import { ArrowLeft, ExternalLink, Trash2, Users } from 'lucide-react';
import { AppSource, MessageRecord } from '../types/models';
import { formatDateDivider, formatTimeOnly, isSameDay } from '../utils/formatters';
import { ConfirmDialog, SenderAvatar, SourceBadge, SwitchControl } from './CommonComponents';

interface ConversationDetailScreenProps {
  messages: MessageRecord[];
  highlightedUnreadIds: Set<number>;
  enhancedNotificationEnabled: boolean;
  showBackButton: boolean;
  onBack: () => void;
  onToggleEnhancedNotification: (enabled: boolean) => void;
  onDeleteConversation: () => void;
  onOpenExternalChat: (source: AppSource, senderName: string) => void;
  onMessageCopied: () => void;
}

export const ConversationDetailScreen: React.FC<ConversationDetailScreenProps> = ({
  messages,
  highlightedUnreadIds,
  enhancedNotificationEnabled,
  showBackButton,
  onBack,
  onToggleEnhancedNotification,
  onDeleteConversation,
  onOpenExternalChat,
  onMessageCopied,
}) => {
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const listBottomRef = useRef<HTMLDivElement | null>(null);
  const latest = messages.length > 0 ? messages[messages.length - 1] : null;

  useEffect(() => {
    if (messages.length > 0 && listBottomRef.current) {
      listBottomRef.current.scrollIntoView({ behavior: 'smooth' });
    }
  }, [messages.length]);

  const groupMembers = useMemo(() => {
    const set = new Set<string>();
    messages.forEach((m) => {
      const clean = m.subSender?.trim();
      if (clean) set.add(clean);
    });
    return Array.from(set);
  }, [messages]);

  const isGroup = messages.some((m) => m.isGroupChat) || groupMembers.length > 0;
  const source = latest?.source ?? AppSource.LINE;
  const accentColor = isGroup
    ? 'var(--group-accent)'
    : source === AppSource.LINE
      ? 'var(--line-accent)'
      : 'var(--works-accent)';
  const canvasColor = isGroup ? 'var(--chat-canvas-group)' : 'var(--chat-canvas-personal)';

  const handleCopyMessage = async (text: string) => {
    try {
      await navigator.clipboard.writeText(text);
    } catch {
      const area = document.createElement('textarea');
      area.value = text;
      document.body.appendChild(area);
      area.select();
      document.execCommand('copy');
      document.body.removeChild(area);
    }
    onMessageCopied();
  };

  return (
    <div
      className="flex h-full flex-col overflow-hidden"
      style={{ backgroundColor: canvasColor }}
    >
      <ConfirmDialog
        open={showDeleteConfirm}
        title="刪除此對話的本機紀錄？"
        description="這只會清除儲存在本機的預覽歷史，不會影響 LINE 或 LINE WORKS 內的原始聊天室。"
        confirmLabel="刪除"
        onCancel={() => setShowDeleteConfirm(false)}
        onConfirm={() => {
          setShowDeleteConfirm(false);
          onDeleteConversation();
        }}
      />

      {/* LINE-style Chatroom Top Bar */}
      <div
        className="shrink-0"
        style={{
          backgroundColor: isGroup
            ? 'color-mix(in srgb, var(--group-container) 88%, transparent)'
            : 'color-mix(in srgb, var(--chat-canvas-personal) 94%, transparent)',
          borderBottom: `0.7px solid ${
            isGroup
              ? 'var(--group-border)'
              : 'color-mix(in srgb, var(--border-outline-variant) 60%, transparent)'
          }`,
        }}
      >
        <div className="flex items-center gap-1.5 px-2 py-2">
          {showBackButton ? (
            <button
              type="button"
              onClick={onBack}
              aria-label="返回"
              className="flex min-h-[44px] min-w-[44px] items-center justify-center rounded-xl hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer shrink-0"
              style={{
                color: isGroup ? 'var(--on-group-container)' : 'var(--text-on-surface)',
              }}
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
          ) : (
            <div className="w-2 shrink-0" />
          )}

          {latest && (
            <SenderAvatar
              senderName={latest.senderName}
              source={latest.source}
              isGroupChat={isGroup}
              size={40}
            />
          )}

          <div className="flex-1 min-w-0 pl-1.5 space-y-0.5">
            <div className="flex items-center gap-1.5 min-w-0">
              <h2
                className="text-base font-bold truncate"
                style={{
                  color: isGroup ? 'var(--on-group-container)' : 'var(--text-on-surface)',
                }}
              >
                {latest?.senderName ?? '對話預覽'}
              </h2>
              {latest && isGroup && (
                <span
                  className="rounded-lg px-1.5 py-0.5 text-[11px] font-bold whitespace-nowrap shrink-0"
                  style={{
                    backgroundColor: 'color-mix(in srgb, var(--group-accent) 16%, transparent)',
                    color: 'var(--on-group-container)',
                    border: '0.8px solid var(--group-border)',
                  }}
                >
                  群組
                </span>
              )}
              {latest && <SourceBadge source={latest.source} />}
            </div>
            <p
              className="text-[11px] font-mono-tabular"
              style={{
                color: isGroup
                  ? 'color-mix(in srgb, var(--on-group-container) 75%, transparent)'
                  : 'var(--text-on-surface-variant)',
              }}
            >
              共 {messages.length} 則
            </p>
          </div>

          {latest && (
            <div className="flex items-center gap-1.5 shrink-0 pr-1">
              <SwitchControl
                checked={enhancedNotificationEnabled}
                onChange={onToggleEnhancedNotification}
                ariaLabel="切換此對話增強通知"
              />
              <button
                type="button"
                onClick={() => setShowDeleteConfirm(true)}
                aria-label="刪除此對話紀錄"
                className="flex min-h-[40px] min-w-[40px] items-center justify-center rounded-xl hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                style={{
                  color: isGroup ? 'var(--on-group-container)' : 'var(--text-on-surface-variant)',
                }}
              >
                <Trash2 className="h-5 w-5" />
              </button>
            </div>
          )}
        </div>

        {isGroup && groupMembers.length > 0 && (
          <div className="flex items-center gap-1.5 overflow-x-auto px-4 pb-2 no-scrollbar">
            <Users className="h-4 w-4 shrink-0" style={{ color: 'var(--group-accent)' }} />
            <span
              className="text-[11px] whitespace-nowrap shrink-0"
              style={{ color: 'var(--on-group-container)' }}
            >
              群組成員：
            </span>
            {groupMembers.map((member) => (
              <span
                key={member}
                className="inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-medium whitespace-nowrap shrink-0"
                style={{
                  backgroundColor: 'var(--group-container)',
                  color: 'var(--on-group-container)',
                  border: '0.8px solid var(--group-border)',
                }}
              >
                {member}
              </span>
            ))}
          </div>
        )}
      </div>

      {/* Body */}
      {!latest ? (
        <div className="flex flex-1 items-center justify-center p-6 text-center">
          <p className="text-sm" style={{ color: 'var(--text-on-surface-variant)' }}>
            請從左側選擇一筆對話以檢視完整訊息紀錄
          </p>
        </div>
      ) : (
        <>
          <div className="flex-1 overflow-y-auto px-3 py-3.5 space-y-1">
            {messages.map((msg, index) => {
              const prev = index > 0 ? messages[index - 1] : null;
              const newDay = !prev || !isSameDay(prev.timestamp, msg.timestamp);
              const currentAuthor = msg.subSender?.trim() || msg.senderName;
              const prevAuthor = prev ? prev.subSender?.trim() || prev.senderName : null;
              const isFirstInBurst =
                newDay || prevAuthor !== currentAuthor || msg.timestamp - prev!.timestamp > 120_000;
              const isMsgUnread = !msg.isRead || highlightedUnreadIds.has(msg.id);
              const isMsgGroup = msg.isGroupChat || Boolean(msg.subSender?.trim()) || isGroup;
              const rowMemberName = msg.subSender?.trim() || null;
              const showPersonalAvatar = !isMsgGroup || rowMemberName !== null;

              const bubbleBg = isMsgUnread
                ? 'var(--unread-message)'
                : isMsgGroup
                  ? 'var(--group-container)'
                  : 'var(--chat-bubble-incoming)';
              const bubbleTextColor = isMsgUnread
                ? 'var(--on-unread-container)'
                : isMsgGroup
                  ? 'var(--on-group-container)'
                  : 'var(--chat-bubble-on-incoming)';
              const bubbleBorder = isMsgUnread
                ? '1px solid var(--unread-border)'
                : isMsgGroup
                  ? '0.8px solid var(--group-border)'
                  : 'none';

              return (
                <React.Fragment key={msg.id}>
                  {newDay && (
                    <div className="flex justify-center py-2">
                      <span className="rounded-full bg-black/20 px-3 py-1 text-[11px] font-medium text-white">
                        {formatDateDivider(msg.timestamp)}
                      </span>
                    </div>
                  )}

                  <div
                    className={`flex items-start ${isFirstInBurst ? 'pt-1.5' : 'pt-0.5'}`}
                  >
                    {/* Left: Individual member avatar shown ONLY on first bubble of consecutive burst */}
                    {isFirstInBurst ? (
                      <SenderAvatar
                        senderName={rowMemberName ?? msg.senderName}
                        source={msg.source}
                        isGroupChat={!showPersonalAvatar}
                        size={36}
                      />
                    ) : (
                      <div className="w-[36px] shrink-0" />
                    )}

                    <div className="w-2 shrink-0" />

                    <div className="flex-1 min-w-0 space-y-1">
                      {isMsgGroup && isFirstInBurst && (
                        <div className="flex items-center gap-1.5 pl-1 flex-wrap">
                          {rowMemberName && (
                            <span
                              className="text-xs font-bold"
                              style={{ color: 'var(--group-accent)' }}
                            >
                              {rowMemberName}
                            </span>
                          )}
                          <span
                            className="rounded-full px-1.5 py-[1px] text-[10px] font-semibold truncate max-w-[180px]"
                            style={{
                              backgroundColor: 'var(--group-container)',
                              color: 'var(--on-group-container)',
                              border: '0.7px solid var(--group-border)',
                            }}
                          >
                            來自群組：{msg.senderName}
                          </span>
                        </div>
                      )}

                      <div className="flex items-end gap-1.5">
                        {/* LINE-style Speech Bubble */}
                        <button
                          type="button"
                          onClick={() => handleCopyMessage(msg.messageText)}
                          title="點擊複製訊息內容"
                          className={`max-w-[264px] text-left px-3.5 py-2 shadow-xs cursor-pointer transition-transform active:scale-[0.98] ${
                            isFirstInBurst
                              ? 'rounded-2xl rounded-tl-xs'
                              : 'rounded-2xl'
                          }`}
                          style={{
                            backgroundColor: bubbleBg,
                            color: bubbleTextColor,
                            border: bubbleBorder,
                          }}
                        >
                          <p className="text-[15px] leading-[21px] whitespace-pre-wrap break-words">
                            {msg.messageText}
                          </p>
                        </button>

                        {/* Bottom-right Timestamp & Latest Badge */}
                        <div className="flex flex-col items-start pb-0.5 shrink-0">
                          {isMsgUnread && (
                            <span
                              className="text-[10px] font-bold leading-tight"
                              style={{ color: 'var(--unread-accent)' }}
                            >
                              最新
                            </span>
                          )}
                          <span
                            className="text-[11px] font-mono-tabular leading-tight"
                            style={{ color: 'var(--text-on-surface-variant)' }}
                          >
                            {formatTimeOnly(msg.timestamp)}
                          </span>
                        </div>
                      </div>
                    </div>
                  </div>
                </React.Fragment>
              );
            })}
            <div ref={listBottomRef} />
          </div>

          {/* Bottom CTA Bar */}
          <div
            className="border-t px-4 py-2.5 shrink-0"
            style={{
              backgroundColor: 'var(--bg-surface)',
              borderColor: 'var(--border-outline-variant)',
            }}
          >
            <button
              type="button"
              onClick={() => onOpenExternalChat(source, latest.senderName)}
              className="inline-flex min-h-[46px] w-full items-center justify-center gap-2 rounded-[14px] px-4 py-2.5 text-sm font-semibold text-white whitespace-nowrap transition-opacity hover:opacity-90 cursor-pointer"
              style={{ backgroundColor: accentColor }}
            >
              <span>{source === AppSource.LINE ? '前往 LINE 對話' : '前往 LINE WORKS'}</span>
              <ExternalLink className="h-[18px] w-[18px] shrink-0" />
            </button>
          </div>
        </>
      )}
    </div>
  );
};

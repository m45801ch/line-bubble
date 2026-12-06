import React, { useEffect, useState } from 'react';
import {
  Bell,
  BellOff,
  MessageSquare,
  SlidersHorizontal,
  Sparkles,
  X,
} from 'lucide-react';
import {
  APP_VERSION_NAME,
  AppRouteTab,
  MAX_TIMER_SECONDS,
} from './types/models';
import { useLinePreviewStore } from './services/linePreviewStore';
import { HelpIconButton, SwitchControl } from './components/CommonComponents';
import { InboxScreen } from './components/InboxScreen';
import { ConversationDetailScreen } from './components/ConversationDetailScreen';
import { BubbleSettingsScreen } from './components/BubbleSettingsScreen';
import { SettingsScreen } from './components/SettingsScreen';
import { InAppFloatingBubblesLayer } from './components/InteractiveFloatingBubble';

export function App() {
  const store = useLinePreviewStore();
  const [currentTab, setCurrentTab] = useState<AppRouteTab>('inbox');
  const [selectedConversationKey, setSelectedConversationKey] = useState<string | null>(null);
  const [isCompactDetailOpen, setIsCompactDetailOpen] = useState(false);
  const [isDrawerOpen, setIsDrawerOpen] = useState(false);

  // Mark unread messages on app open once
  useEffect(() => {
    store.markAllMessagesReadOnAppOpen();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Close drawer on Escape
  useEffect(() => {
    if (!isDrawerOpen) return;
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setIsDrawerOpen(false);
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [isDrawerOpen]);

  // Auto-dismiss snackbar after 3.2s
  useEffect(() => {
    if (!store.snackbarMessage) return;
    const id = window.setTimeout(() => {
      store.consumeToast();
    }, 3200);
    return () => window.clearTimeout(id);
  }, [store.snackbarMessage, store]);

  const activeConversationKey =
    selectedConversationKey ?? store.conversations[0]?.conversationKey ?? null;

  const detailMessages = activeConversationKey
    ? store.getConversationMessages(activeConversationKey)
    : [];
  const detailEnhanced = activeConversationKey
    ? store.getConversationEnhancedEnabled(activeConversationKey)
    : true;

  const handleOpenConversationFromBubble = (conversationKey: string) => {
    setCurrentTab('inbox');
    setSelectedConversationKey(conversationKey);
    setIsCompactDetailOpen(true);
    store.markConversationRead(conversationKey);
  };

  const navItems: {
    id: AppRouteTab;
    label: string;
    icon: React.ReactNode;
    badge?: number;
  }[] = [
    {
      id: 'inbox',
      label: '訊息預覽',
      icon: <MessageSquare className="h-5 w-5" />,
      badge: store.totalUnreadCount,
    },
    {
      id: 'bubble',
      label: '懸浮氣泡',
      icon: <Sparkles className="h-5 w-5" />,
    },
    {
      id: 'settings',
      label: '隱私與設定',
      icon: <SlidersHorizontal className="h-5 w-5" />,
    },
  ];

  const masterEnabled = store.preferences.masterEnabled;

  return (
    <div
      className="relative flex h-dvh w-full flex-col overflow-hidden"
      style={{
        backgroundColor: 'var(--bg-canvas)',
        color: 'var(--text-on-surface)',
      }}
    >
      {/* Hidden Left Navigation Drawer */}
      {isDrawerOpen && (
        <div
          className="fixed inset-0 z-50 flex bg-black/45 backdrop-blur-xs"
          role="dialog"
          aria-modal="true"
          aria-label="功能選單"
          onClick={() => setIsDrawerOpen(false)}
        >
          <aside
            className="flex h-full w-[300px] max-w-[85vw] flex-col overflow-y-auto border-r py-4 shadow-2xl"
            style={{
              backgroundColor: 'var(--bg-surface)',
              borderColor: 'var(--border-outline-variant)',
              color: 'var(--text-on-surface)',
            }}
            onClick={(e) => e.stopPropagation()}
          >
            {/* Drawer Header with App Version */}
            <div className="flex items-start justify-between gap-2 px-5 py-2">
              <div className="space-y-1 min-w-0">
                <h2 className="text-xl font-bold tracking-tight truncate">LINE 訊息預覽</h2>
                <p
                  className="text-xs font-mono-tabular"
                  style={{ color: 'var(--text-on-surface-variant)' }}
                >
                  V{APP_VERSION_NAME} • 純本機運作 • 已儲存 {store.totalMessageCount} /{' '}
                  {store.maxRetentionCount} 則
                </p>
              </div>
              <button
                type="button"
                onClick={() => setIsDrawerOpen(false)}
                aria-label="關閉左側選單"
                className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full hover:bg-black/5 dark:hover:bg-white/5 cursor-pointer"
                style={{ color: 'var(--text-on-surface-variant)' }}
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="px-4 pt-2.5">
              {/* App Master Switch Card inside Left Drawer */}
              <div
                className="flex items-center gap-2 rounded-2xl px-3.5 py-3 transition-colors"
                style={{
                  backgroundColor: masterEnabled
                    ? 'var(--bg-surface-variant)'
                    : 'var(--error-container)',
                  color: masterEnabled
                    ? 'var(--text-on-surface-variant)'
                    : 'var(--on-error-container)',
                }}
              >
                {masterEnabled ? (
                  <Bell className="h-[22px] w-[22px] shrink-0" />
                ) : (
                  <BellOff className="h-[22px] w-[22px] shrink-0" />
                )}
                <span className="flex-1 text-sm font-bold leading-snug">
                  {masterEnabled ? 'App 總開關：運作中' : 'App 總開關：已停用'}
                </span>
                <HelpIconButton
                  title="App 總開關"
                  description={
                    masterEnabled
                      ? '目前運作中：會正常接收並預覽 LINE / LINE WORKS 訊息與懸浮氣泡。'
                      : '目前已停用：會暫停接收新訊息、不彈出通知列預覽與小氣泡，但仍可瀏覽歷史紀錄。'
                  }
                  tintColor={
                    masterEnabled ? 'var(--text-on-surface-variant)' : 'var(--on-error-container)'
                  }
                />
                <SwitchControl
                  checked={masterEnabled}
                  onChange={store.setMasterEnabled}
                  ariaLabel="App 總開關"
                />
              </div>
            </div>

            <div className="px-4 py-3.5">
              <hr style={{ borderColor: 'var(--border-outline-variant)' }} />
            </div>

            <div
              className="px-5 pb-1.5 text-xs font-semibold"
              style={{ color: 'var(--text-on-surface-variant)' }}
            >
              功能選單
            </div>

            <nav className="space-y-1 px-3">
              {navItems.map((item) => {
                const selected = currentTab === item.id;
                return (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => {
                      setCurrentTab(item.id);
                      setIsCompactDetailOpen(false);
                      setIsDrawerOpen(false);
                    }}
                    className="flex w-full min-h-[48px] items-center justify-between gap-3 rounded-full px-4 py-2.5 text-sm font-semibold transition-colors cursor-pointer"
                    style={
                      selected
                        ? {
                            backgroundColor: 'var(--primary-container)',
                            color: 'var(--on-primary-container)',
                          }
                        : {
                            color: 'var(--text-on-surface)',
                          }
                    }
                  >
                    <span className="flex items-center gap-3">
                      {item.icon}
                      <span>{item.label}</span>
                    </span>
                    {typeof item.badge === 'number' && item.badge > 0 && (
                      <span
                        className="rounded-full px-2 py-0.5 text-xs font-bold font-mono-tabular text-white"
                        style={{ backgroundColor: 'var(--line-unread-badge-red)' }}
                      >
                        {item.badge}
                      </span>
                    )}
                  </button>
                );
              })}
            </nav>

            <div className="flex-1" />

            <div className="px-4 py-2">
              <hr style={{ borderColor: 'var(--border-outline-variant)' }} />
            </div>

            <div className="flex items-center justify-between pl-5 pr-2 py-1">
              <span className="text-xs" style={{ color: 'var(--text-on-surface-variant)' }}>
                操作小技巧
              </span>
              <HelpIconButton
                title="操作小技巧"
                description="長按（或右鍵點擊）任一聊天室卡片可快速開啟 LINE、切換該聊天室的增強通知或刪除本機歷史紀錄。"
              />
            </div>
          </aside>
        </div>
      )}

      {/* Main Content Area */}
      <main className="flex-1 min-h-0 min-w-0 overflow-hidden">
        {currentTab === 'inbox' && (
          <>
            {/* Expanded Master-Detail Split on md+ */}
            <div className="hidden md:flex h-full w-full">
              <div
                className="w-[46%] min-w-[340px] max-w-[560px] h-full border-r overflow-hidden"
                style={{ borderColor: 'var(--border-outline-variant)' }}
              >
                <InboxScreen
                  conversations={store.conversations}
                  totalMessageCount={store.totalMessageCount}
                  maxRetentionCount={store.maxRetentionCount}
                  selectedFilter={store.selectedFilter}
                  searchQuery={store.searchQuery}
                  preferences={store.preferences}
                  permissionStatus={store.permissionStatus}
                  highlightedUnreadIds={store.highlightedUnreadIds}
                  showLineTabItem={store.showLineTabItem}
                  showWorksTabItem={store.showWorksTabItem}
                  showGroupsTabItem={store.showGroupsTabItem}
                  selectedConversationKey={activeConversationKey}
                  onOpenLeftMenu={() => setIsDrawerOpen(true)}
                  onSelectConversation={(key) => {
                    if (activeConversationKey && activeConversationKey !== key) {
                      store.clearConversationUnreadHighlight(activeConversationKey);
                    }
                    setSelectedConversationKey(key);
                    store.markConversationRead(key);
                  }}
                  onOpenExternalChat={(conv) =>
                    store.openExternalChat(conv.conversationKey, conv.source, conv.senderName)
                  }
                  onToggleChatEnhanced={(conv, enabled) =>
                    store.setConversationEnhancedEnabled(
                      conv.conversationKey,
                      conv.senderName,
                      conv.source,
                      conv.isGroupChat,
                      enabled,
                    )
                  }
                  onDeleteConversation={(key) => {
                    store.deleteConversation(key);
                    if (selectedConversationKey === key) setSelectedConversationKey(null);
                    store.showToast('已刪除與該聯絡人的歷史訊息');
                  }}
                  onFilterChange={store.setFilter}
                  onSearchQueryChange={store.setSearchQuery}
                  onRequestNotificationAccess={store.requestNotificationListenerPermission}
                  onRequestPostNotification={store.requestPostNotificationPermission}
                  onTriggerSampleBursts={store.triggerBothTestBursts}
                />
              </div>

              <div className="flex-1 h-full min-w-0 overflow-hidden">
                <ConversationDetailScreen
                  messages={detailMessages}
                  highlightedUnreadIds={store.highlightedUnreadIds}
                  enhancedNotificationEnabled={detailEnhanced}
                  showBackButton={false}
                  onBack={() => {}}
                  onToggleEnhancedNotification={(enabled) => {
                    const latest = detailMessages[detailMessages.length - 1];
                    if (activeConversationKey && latest) {
                      store.setConversationEnhancedEnabled(
                        activeConversationKey,
                        latest.senderName,
                        latest.source,
                        detailMessages.some((m) => m.isGroupChat || Boolean(m.subSender)),
                        enabled,
                      );
                    }
                  }}
                  onDeleteConversation={() => {
                    if (activeConversationKey) {
                      store.deleteConversation(activeConversationKey);
                      setSelectedConversationKey(null);
                      store.showToast('已刪除與該聯絡人的歷史訊息');
                    }
                  }}
                  onOpenExternalChat={(src, sender) => {
                    if (activeConversationKey) {
                      store.openExternalChat(activeConversationKey, src, sender);
                    }
                  }}
                  onMessageCopied={() => store.showToast('已複製訊息')}
                />
              </div>
            </div>

            {/* Compact Single-Pane Navigation on < md */}
            <div className="flex md:hidden h-full w-full flex-col">
              {isCompactDetailOpen && activeConversationKey ? (
                <ConversationDetailScreen
                  messages={detailMessages}
                  highlightedUnreadIds={store.highlightedUnreadIds}
                  enhancedNotificationEnabled={detailEnhanced}
                  showBackButton={true}
                  onBack={() => {
                    store.clearConversationUnreadHighlight(activeConversationKey);
                    setIsCompactDetailOpen(false);
                  }}
                  onToggleEnhancedNotification={(enabled) => {
                    const latest = detailMessages[detailMessages.length - 1];
                    if (latest) {
                      store.setConversationEnhancedEnabled(
                        activeConversationKey,
                        latest.senderName,
                        latest.source,
                        detailMessages.some((m) => m.isGroupChat || Boolean(m.subSender)),
                        enabled,
                      );
                    }
                  }}
                  onDeleteConversation={() => {
                    store.deleteConversation(activeConversationKey);
                    setSelectedConversationKey(null);
                    setIsCompactDetailOpen(false);
                    store.showToast('已刪除與該聯絡人的歷史訊息');
                  }}
                  onOpenExternalChat={(src, sender) =>
                    store.openExternalChat(activeConversationKey, src, sender)
                  }
                  onMessageCopied={() => store.showToast('已複製訊息')}
                />
              ) : (
                <InboxScreen
                  conversations={store.conversations}
                  totalMessageCount={store.totalMessageCount}
                  maxRetentionCount={store.maxRetentionCount}
                  selectedFilter={store.selectedFilter}
                  searchQuery={store.searchQuery}
                  preferences={store.preferences}
                  permissionStatus={store.permissionStatus}
                  highlightedUnreadIds={store.highlightedUnreadIds}
                  showLineTabItem={store.showLineTabItem}
                  showWorksTabItem={store.showWorksTabItem}
                  showGroupsTabItem={store.showGroupsTabItem}
                  selectedConversationKey={null}
                  onOpenLeftMenu={() => setIsDrawerOpen(true)}
                  onSelectConversation={(key) => {
                    store.markConversationRead(key);
                    setSelectedConversationKey(key);
                    setIsCompactDetailOpen(true);
                  }}
                  onOpenExternalChat={(conv) =>
                    store.openExternalChat(conv.conversationKey, conv.source, conv.senderName)
                  }
                  onToggleChatEnhanced={(conv, enabled) =>
                    store.setConversationEnhancedEnabled(
                      conv.conversationKey,
                      conv.senderName,
                      conv.source,
                      conv.isGroupChat,
                      enabled,
                    )
                  }
                  onDeleteConversation={(key) => {
                    store.deleteConversation(key);
                    store.showToast('已刪除與該聯絡人的歷史訊息');
                  }}
                  onFilterChange={store.setFilter}
                  onSearchQueryChange={store.setSearchQuery}
                  onRequestNotificationAccess={store.requestNotificationListenerPermission}
                  onRequestPostNotification={store.requestPostNotificationPermission}
                  onTriggerSampleBursts={store.triggerBothTestBursts}
                />
              )}
            </div>
          </>
        )}

        {currentTab === 'bubble' && (
          <BubbleSettingsScreen
            bubblePrefs={store.preferences.bubble}
            masterEnabled={store.preferences.masterEnabled}
            hasOverlayPermission={store.permissionStatus.overlayPermissionGranted}
            onOpenLeftMenu={() => setIsDrawerOpen(true)}
            onRequestOverlayPermission={store.requestOverlayPermission}
            onToggleBubbleEnabled={store.setBubbleEnabled}
            onToggleShowMessageContent={(enabled) =>
              store.updateBubblePrefs((prev) => ({ ...prev, showMessageContent: enabled }))
            }
            onMessageAutoHideSecondsChange={(seconds) =>
              store.updateBubblePrefs((prev) => ({
                ...prev,
                messageAutoHideSeconds: Math.min(MAX_TIMER_SECONDS, Math.max(0, seconds)),
              }))
            }
            onBubbleSizeChange={(sizeDp) =>
              store.updateBubblePrefs((prev) => ({
                ...prev,
                bubbleSizeDp: Math.min(88, Math.max(44, sizeDp)),
              }))
            }
            onOpacityChange={(percent) =>
              store.updateBubblePrefs((prev) => ({
                ...prev,
                bubbleOpacityPercent: Math.min(100, Math.max(20, percent)),
              }))
            }
            onFadeAfterSecondsChange={(seconds) =>
              store.updateBubblePrefs((prev) => ({
                ...prev,
                fadeAfterSeconds: Math.min(MAX_TIMER_SECONDS, Math.max(0, seconds)),
              }))
            }
            onFadedOpacityChange={(percent) =>
              store.updateBubblePrefs((prev) => ({
                ...prev,
                fadedOpacityPercent: Math.min(85, Math.max(10, percent)),
              }))
            }
            onToggleEdgeDockEnabled={(enabled) =>
              store.updateBubblePrefs((prev) => ({ ...prev, edgeDockEnabled: enabled }))
            }
            onEdgeDockIdleSecondsChange={(seconds) =>
              store.updateBubblePrefs((prev) => ({
                ...prev,
                edgeDockIdleSeconds: Math.min(MAX_TIMER_SECONDS, Math.max(0, seconds)),
              }))
            }
            onDockedOpacityChange={(percent) =>
              store.updateBubblePrefs((prev) => ({
                ...prev,
                dockedOpacityPercent: Math.min(100, Math.max(15, percent)),
              }))
            }
            onDockedSizeChange={(sizeDp) =>
              store.updateBubblePrefs((prev) => ({
                ...prev,
                dockedSizeDp: Math.min(80, Math.max(32, sizeDp)),
              }))
            }
            onAutoHideSecondsChange={(seconds) =>
              store.updateBubblePrefs((prev) => ({
                ...prev,
                autoHideSeconds: Math.min(MAX_TIMER_SECONDS, Math.max(0, seconds)),
              }))
            }
            onToggleSeparatePerSender={(separate) =>
              store.updateBubblePrefs((prev) => ({ ...prev, separateBubblesPerSender: separate }))
            }
            onTapActionChange={(action) =>
              store.updateBubblePrefs((prev) => ({ ...prev, tapAction: action }))
            }
            onSwipeActionChange={(direction, action) =>
              store.updateBubblePrefs((prev) => {
                if (direction === 'UP') return { ...prev, swipeUpAction: action };
                if (direction === 'DOWN') return { ...prev, swipeDownAction: action };
                if (direction === 'LEFT') return { ...prev, swipeLeftAction: action };
                return { ...prev, swipeRightAction: action };
              })
            }
            onTriggerSystemTestBubble={() => {
              store.triggerLineTestBurst(true);
              if (store.preferences.masterEnabled) {
                store.showToast('已彈出測試氣泡通知');
              }
            }}
            onTriggerMultiSenderTestBubble={() => {
              store.triggerBothTestBursts();
              if (store.preferences.masterEnabled) {
                store.showToast('已彈出雙發送者測試氣泡');
              }
            }}
            onSandboxSwipeFeedback={store.showToast}
          />
        )}

        {currentTab === 'settings' && (
          <SettingsScreen
            totalMessageCount={store.totalMessageCount}
            maxRetentionCount={store.maxRetentionCount}
            chatControls={store.chatControls}
            preferences={store.preferences}
            permissionStatus={store.permissionStatus}
            onOpenLeftMenu={() => setIsDrawerOpen(true)}
            onToggleCaptureLine={(enabled) =>
              store.updatePreferences((prev) => ({ ...prev, captureLineEnabled: enabled }))
            }
            onToggleCaptureLineWorks={(enabled) =>
              store.updatePreferences((prev) => ({ ...prev, captureLineWorksEnabled: enabled }))
            }
            onToggleCaptureGroups={store.setCaptureGroupsEnabled}
            onToggleStackedNotification={(enabled) =>
              store.updatePreferences((prev) => ({
                ...prev,
                showStackedNotificationEnabled: enabled,
              }))
            }
            onToggleQuietPreview={(enabled) =>
              store.updatePreferences((prev) => ({ ...prev, quietPreviewEnabled: enabled }))
            }
            onToggleKeepOriginalNotification={(keep) =>
              store.updatePreferences((prev) => ({ ...prev, keepOriginalNotification: keep }))
            }
            onToggleReplaceOriginalNotification={store.setReplaceOriginalNotification}
            onToggleReplaceWithSound={(enabled) =>
              store.updatePreferences((prev) => ({ ...prev, replaceWithSoundEnabled: enabled }))
            }
            onChangeReplaceSoundMode={(mode) =>
              store.updatePreferences((prev) => ({ ...prev, replaceSoundMode: mode }))
            }
            onSelectCustomSystemSoundUri={(uri) =>
              store.updatePreferences((prev) => ({ ...prev, customSystemSoundUri: uri }))
            }
            onRefreshCapturedSounds={store.refreshCapturedAppSounds}
            onPreviewCurrentSound={store.previewCurrentSound}
            onHistoryRetentionChange={store.setHistoryRetentionHours}
            onPurgeExpiredNow={() => {
              store.purgeExpiredNow();
              store.showToast('已清理過期歷史訊息');
            }}
            onToggleChatEnhanced={(control, enabled) =>
              store.setConversationEnhancedEnabled(
                control.conversationKey,
                control.senderName,
                control.source,
                control.isGroupChat,
                enabled,
              )
            }
            onDeleteConversation={(key) => {
              store.deleteConversation(key);
              if (selectedConversationKey === key) setSelectedConversationKey(null);
              store.showToast('已刪除與該聯絡人的歷史訊息');
            }}
            onRequestNotificationAccess={store.requestNotificationListenerPermission}
            onRequestPostNotification={store.requestPostNotificationPermission}
            onTriggerLineTestBurst={() => {
              store.triggerLineTestBurst(true);
              if (store.preferences.masterEnabled) {
                store.showToast('已發送 LINE 測試連環訊息');
              }
            }}
            onTriggerWorksTestBurst={() => {
              store.triggerLineWorksTestBurst(true);
              if (store.preferences.masterEnabled) {
                store.showToast('已發送 LINE WORKS 測試訊息');
              }
            }}
            onClearAllHistory={() => {
              store.clearAllHistory();
              setSelectedConversationKey(null);
              store.showToast('已清除全部本機紀錄');
            }}
          />
        )}
      </main>

      {/* Global In-App Floating Bubbles Overlay */}
      <InAppFloatingBubblesLayer
        bubbles={store.inAppBubbles}
        preferences={store.preferences.bubble}
        onDragMoved={store.handleInAppBubbleDrag}
        onDragCommitted={store.commitInAppBubblePosition}
        onEdgeDock={store.handleInAppBubbleEdgeDock}
        onEdgeUndock={store.handleInAppBubbleUndock}
        onSwipeAction={(state, dir, action) =>
          store.handleInAppBubbleSwipe(dir, action, state, handleOpenConversationFromBubble)
        }
        onTapBubble={(state) => store.handleInAppBubbleTap(state, handleOpenConversationFromBubble)}
        onAutoHidden={store.dismissInAppBubble}
      />

      {/* Snackbar Feedback */}
      {store.snackbarMessage && (
        <div className="pointer-events-none fixed bottom-6 left-1/2 z-50 -translate-x-1/2 px-4 max-w-md w-full flex justify-center">
          <div
            role="status"
            className="pointer-events-auto rounded-xl px-4 py-2.5 text-xs font-medium shadow-lg"
            style={{
              backgroundColor: 'var(--text-on-surface)',
              color: 'var(--bg-surface)',
            }}
          >
            {store.snackbarMessage}
          </div>
        </div>
      )}
    </div>
  );
}

export default App;

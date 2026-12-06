import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  ActiveBubbleState,
  APP_SOURCE_META,
  AppSource,
  BubblePreferences,
  BubbleSwipeAction,
  ChatControlEntity,
  ConversationSummary,
  IncomingMessagePayload,
  MessageRecord,
  PermissionStatus,
  SourceFilter,
  SwipeDirection,
  UserPreferences,
} from '../types/models';
import {
  allocateMessageId,
  loadChatControls,
  loadMessages,
  loadPermissions,
  loadPreferences,
  MAX_RETAINED_MESSAGES,
  saveChatControls,
  saveMessages,
  savePermissions,
  savePreferences,
} from './storage';
import { playNotificationSound, resolveAlertSoundUri } from '../utils/soundPlayer';

const GROUP_MEMBER_COUNT_SUFFIX_REGEX = /\s*[(（]\d+[)）]\s*$/;

export function buildConversationKey(source: AppSource, senderName: string): string {
  return `${source}:${senderName.trim()}`;
}

export function normalizeGroupNameForMatching(name: string): string {
  return name.trim().replace(GROUP_MEMBER_COUNT_SUFFIX_REGEX, '').trim();
}

function sortChronological(records: MessageRecord[]): MessageRecord[] {
  return [...records].sort((a, b) => a.timestamp - b.timestamp || a.id - b.id);
}

function trimMessagesToMax(records: MessageRecord[], maxCount = MAX_RETAINED_MESSAGES): MessageRecord[] {
  if (records.length <= maxCount) return records;
  const newestFirst = [...records].sort((a, b) => b.timestamp - a.timestamp || b.id - a.id);
  return newestFirst.slice(0, maxCount);
}

export function resolveEffectiveFilter(
  selected: SourceFilter,
  showLineItem: boolean,
  showWorksItem: boolean,
  showGroupsItem: boolean,
): SourceFilter {
  if (selected === SourceFilter.LINE && !showLineItem) return SourceFilter.ALL;
  if (selected === SourceFilter.LINE_WORKS && !showWorksItem) return SourceFilter.ALL;
  if (selected === SourceFilter.GROUPS && !showGroupsItem) return SourceFilter.ALL;
  return selected;
}

export function filterConversationsByTab(
  summaries: ConversationSummary[],
  filter: SourceFilter,
): ConversationSummary[] {
  switch (filter) {
    case SourceFilter.ALL:
      return summaries;
    case SourceFilter.LINE:
      return summaries.filter((s) => s.source === AppSource.LINE && !s.isGroupChat);
    case SourceFilter.LINE_WORKS:
      return summaries.filter((s) => s.source === AppSource.LINE_WORKS && !s.isGroupChat);
    case SourceFilter.GROUPS:
      return summaries.filter((s) => s.isGroupChat);
  }
}

export function useLinePreviewStore() {
  const [messages, setMessages] = useState<MessageRecord[]>(() => loadMessages());
  const [chatControls, setChatControls] = useState<ChatControlEntity[]>(() => loadChatControls());
  const [preferences, setPreferences] = useState<UserPreferences>(() => loadPreferences());
  const [permissionStatus, setPermissionStatus] = useState<PermissionStatus>(() => loadPermissions());
  const [selectedFilter, setSelectedFilter] = useState<SourceFilter>(SourceFilter.LINE);
  const [searchQuery, setSearchQuery] = useState<string>('');
  const [sessionHighlightedUnreadIds, setSessionHighlightedUnreadIds] = useState<Set<number>>(
    () => new Set(),
  );
  const [inAppBubbles, setInAppBubbles] = useState<ActiveBubbleState[]>([]);
  const [snackbarMessage, setSnackbarMessage] = useState<string | null>(null);

  useEffect(() => {
    saveMessages(messages);
  }, [messages]);

  useEffect(() => {
    saveChatControls(chatControls);
  }, [chatControls]);

  useEffect(() => {
    savePreferences(preferences);
  }, [preferences]);

  useEffect(() => {
    savePermissions(permissionStatus);
  }, [permissionStatus]);

  const showToast = useCallback((msg: string) => {
    setSnackbarMessage(msg);
  }, []);

  const consumeToast = useCallback(() => {
    setSnackbarMessage(null);
  }, []);

  const purgeExpiredWithHours = useCallback((hours: number) => {
    if (hours <= 0) return;
    const cutoff = Date.now() - hours * 3_600_000;
    setMessages((prev) => prev.filter((m) => m.timestamp >= cutoff));
  }, []);

  // Purge expired messages on startup if retentionHours > 0
  useEffect(() => {
    if (preferences.historyRetentionHours > 0) {
      purgeExpiredWithHours(preferences.historyRetentionHours);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Derived conversation summaries
  const allSummaries = useMemo<ConversationSummary[]>(() => {
    const controlMap = new Map<string, ChatControlEntity>();
    chatControls.forEach((c) => controlMap.set(c.conversationKey, c));

    const grouped = new Map<string, MessageRecord[]>();
    messages.forEach((m) => {
      const list = grouped.get(m.conversationKey);
      if (list) list.push(m);
      else grouped.set(m.conversationKey, [m]);
    });

    const result: ConversationSummary[] = [];
    grouped.forEach((group, key) => {
      const chronological = sortChronological(group);
      const latest = chronological[chronological.length - 1];
      const membersSet = new Set<string>();
      chronological.forEach((m) => {
        const clean = m.subSender?.trim();
        if (clean) membersSet.add(clean);
      });
      const members = Array.from(membersSet);
      const control = controlMap.get(key);
      const isGroup =
        Boolean(control?.isGroupChat) ||
        chronological.some((m) => m.isGroupChat) ||
        members.length > 0;

      result.push({
        conversationKey: key,
        source: latest.source,
        senderName: latest.senderName,
        packageName: latest.packageName,
        latestTimestamp: latest.timestamp,
        unreadCount: chronological.filter((m) => !m.isRead).length,
        totalMessageCount: chronological.length,
        isGroupChat: isGroup,
        groupMembers: members,
        enhancedNotificationEnabled: control ? control.enhancedNotificationEnabled : true,
        stackedPreviewMessages: chronological.slice(-5),
      });
    });

    return result.sort((a, b) => b.latestTimestamp - a.latestTimestamp);
  }, [messages, chatControls]);

  const totalUnreadCount = useMemo(
    () => allSummaries.reduce((acc, s) => acc + s.unreadCount, 0),
    [allSummaries],
  );

  const showLineTabItem = preferences.captureLineEnabled;
  const showWorksTabItem =
    preferences.captureLineWorksEnabled &&
    (permissionStatus.isLineWorksInstalled ||
      allSummaries.some((s) => s.source === AppSource.LINE_WORKS && !s.isGroupChat));
  const showGroupsTabItem = preferences.captureGroupsEnabled;

  const effectiveFilter = useMemo<SourceFilter>(
    () => resolveEffectiveFilter(selectedFilter, showLineTabItem, showWorksTabItem, showGroupsTabItem),
    [selectedFilter, showLineTabItem, showWorksTabItem, showGroupsTabItem],
  );

  const filteredConversations = useMemo<ConversationSummary[]>(() => {
    const activeSourceSummaries = allSummaries.filter((summary) => {
      const sourceEnabled =
        summary.source === AppSource.LINE
          ? preferences.captureLineEnabled
          : preferences.captureLineWorksEnabled;
      return sourceEnabled && (!summary.isGroupChat || preferences.captureGroupsEnabled);
    });

    const bySource = filterConversationsByTab(activeSourceSummaries, effectiveFilter);

    const trimmedQuery = searchQuery.trim().toLowerCase();
    if (!trimmedQuery) return bySource;

    const matchingKeys = new Set<string>();
    messages.forEach((msg) => {
      if (
        msg.senderName.toLowerCase().includes(trimmedQuery) ||
        msg.messageText.toLowerCase().includes(trimmedQuery) ||
        (msg.subSender && msg.subSender.toLowerCase().includes(trimmedQuery))
      ) {
        matchingKeys.add(msg.conversationKey);
      }
    });

    return bySource
      .filter((s) => matchingKeys.has(s.conversationKey))
      .map((summary) => {
        const matchingMessages = sortChronological(
          messages.filter(
            (m) =>
              m.conversationKey === summary.conversationKey &&
              (m.messageText.toLowerCase().includes(trimmedQuery) ||
                (m.subSender && m.subSender.toLowerCase().includes(trimmedQuery))),
          ),
        ).slice(-5);
        return matchingMessages.length > 0
          ? { ...summary, stackedPreviewMessages: matchingMessages }
          : summary;
      });
  }, [allSummaries, preferences, effectiveFilter, searchQuery, messages]);

  const highlightedUnreadIds = useMemo<Set<number>>(() => {
    const combined = new Set<number>(sessionHighlightedUnreadIds);
    messages.forEach((m) => {
      if (!m.isRead) combined.add(m.id);
    });
    return combined;
  }, [sessionHighlightedUnreadIds, messages]);

  const getConversationMessages = useCallback(
    (conversationKey: string): MessageRecord[] => {
      return sortChronological(messages.filter((m) => m.conversationKey === conversationKey));
    },
    [messages],
  );

  const getConversationEnhancedEnabled = useCallback(
    (conversationKey: string): boolean => {
      const found = chatControls.find((c) => c.conversationKey === conversationKey);
      return found ? found.enhancedNotificationEnabled : true;
    },
    [chatControls],
  );

  const resolveCanonicalConversation = useCallback(
    (source: AppSource, senderName: string, isGroupChat: boolean): { key: string; name: string } => {
      const cleanName = senderName.trim();
      const exactKey = buildConversationKey(source, cleanName);
      if (!isGroupChat || !cleanName) {
        return { key: exactKey, name: cleanName };
      }

      if (chatControls.some((c) => c.conversationKey === exactKey)) {
        return { key: exactKey, name: cleanName };
      }

      const normalizedIncoming = normalizeGroupNameForMatching(cleanName).toLowerCase();
      if (normalizedIncoming) {
        const matchingExisting = chatControls.find(
          (c) =>
            c.source === source &&
            c.isGroupChat &&
            normalizeGroupNameForMatching(c.senderName).toLowerCase() === normalizedIncoming,
        );
        if (matchingExisting) {
          return { key: matchingExisting.conversationKey, name: matchingExisting.senderName };
        }
      }
      return { key: exactKey, name: cleanName };
    },
    [chatControls],
  );

  const markConversationRead = useCallback((conversationKey: string) => {
    setMessages((prev) =>
      prev.map((m) => (m.conversationKey === conversationKey && !m.isRead ? { ...m, isRead: true } : m)),
    );
  }, []);

  const clearConversationUnreadHighlight = useCallback(
    (conversationKey: string) => {
      setSessionHighlightedUnreadIds((prev) => {
        if (prev.size === 0) return prev;
        const next = new Set(prev);
        messages.forEach((m) => {
          if (m.conversationKey === conversationKey) next.delete(m.id);
        });
        return next;
      });
    },
    [messages],
  );

  const markAllMessagesReadOnAppOpen = useCallback(() => {
    setMessages((prev) => {
      const unreadIds = prev.filter((m) => !m.isRead).map((m) => m.id);
      if (unreadIds.length > 0) {
        setSessionHighlightedUnreadIds(new Set(unreadIds));
      }
      return prev.map((m) => (m.isRead ? m : { ...m, isRead: true }));
    });
  }, []);

  const dismissBubble = useCallback((conversationKey: string) => {
    setInAppBubbles((prev) => prev.filter((b) => b.conversationKey !== conversationKey));
  }, []);

  const dismissAllBubbles = useCallback(() => {
    setInAppBubbles([]);
  }, []);

  const deleteConversation = useCallback(
    (conversationKey: string) => {
      setMessages((prev) => prev.filter((m) => m.conversationKey !== conversationKey));
      setChatControls((prev) => prev.filter((c) => c.conversationKey !== conversationKey));
      dismissBubble(conversationKey);
    },
    [dismissBubble],
  );

  const clearAllHistory = useCallback(() => {
    setMessages([]);
    setChatControls([]);
    setSessionHighlightedUnreadIds(new Set());
    dismissAllBubbles();
  }, [dismissAllBubbles]);

  const setConversationEnhancedEnabled = useCallback(
    (
      conversationKey: string,
      senderName: string,
      source: AppSource,
      isGroupChat: boolean,
      enabled: boolean,
    ) => {
      setChatControls((prev) => {
        const nextEntity: ChatControlEntity = {
          conversationKey,
          senderName,
          source,
          isGroupChat,
          enhancedNotificationEnabled: enabled,
          updatedAt: Date.now(),
        };
        const exists = prev.some((c) => c.conversationKey === conversationKey);
        return exists
          ? prev.map((c) => (c.conversationKey === conversationKey ? nextEntity : c))
          : [...prev, nextEntity];
      });
      if (!enabled) {
        dismissBubble(conversationKey);
      }
    },
    [dismissBubble],
  );

  const showOrUpdateBubble = useCallback(
    (
      conversationKey: string,
      latest: MessageRecord,
      unreadCount: number,
      bubblePrefs: BubblePreferences,
    ) => {
      if (!bubblePrefs.bubbleEnabled) return;

      const isGroupBubble = latest.isGroupChat || Boolean(latest.subSender);
      const baseState: ActiveBubbleState = {
        conversationKey,
        source: latest.source,
        senderName: latest.senderName,
        packageName: latest.packageName,
        latestMessage: latest.messageText,
        subSender: latest.subSender,
        unreadCount: Math.max(1, unreadCount),
        timestamp: latest.timestamp,
        isGroupChat: isGroupBubble,
        showMessageOverride: null,
        isMessageAutoHidden: false,
        isEdgeDocked: false,
        dockedRightEdge: false,
        offsetXDp: bubblePrefs.lastPositionXDp ?? 24,
        offsetYDp: bubblePrefs.lastPositionYDp ?? 82,
      };

      setInAppBubbles((prev) => {
        const savedX = bubblePrefs.lastPositionXDp ?? 24;
        const savedY = bubblePrefs.lastPositionYDp ?? 82;

        if (!bubblePrefs.separateBubblesPerSender) {
          const preserved = prev[0];
          const merged: ActiveBubbleState = preserved
            ? {
                ...baseState,
                offsetXDp: preserved.offsetXDp,
                offsetYDp: preserved.offsetYDp,
                isEdgeDocked: false,
              }
            : { ...baseState, offsetXDp: savedX, offsetYDp: savedY };
          return [merged];
        }

        const existingIndex = prev.findIndex((b) => b.conversationKey === conversationKey);
        if (existingIndex >= 0) {
          const existing = prev[existingIndex];
          const updated = [...prev];
          updated[existingIndex] = {
            ...baseState,
            offsetXDp: existing.offsetXDp,
            offsetYDp: existing.offsetYDp,
            isEdgeDocked: false,
            showMessageOverride: existing.showMessageOverride,
          };
          return updated;
        }

        const slot = prev.length;
        const yOffset = savedY + (slot % 4) * (bubblePrefs.bubbleSizeDp + 22);
        return [...prev, { ...baseState, offsetXDp: savedX, offsetYDp: yOffset }];
      });
    },
    [],
  );

  const recordIncomingBatch = useCallback(
    (
      rawConversationKey: string,
      payloads: IncomingMessagePayload[],
      options?: { triggerBubble?: boolean },
    ) => {
      if (!preferences.masterEnabled || payloads.length === 0) return;

      const source = payloads[0].source;
      if (source === AppSource.LINE && !preferences.captureLineEnabled) return;
      if (source === AppSource.LINE_WORKS && !preferences.captureLineWorksEnabled) return;

      const hasGroup = payloads.some((p) => Boolean(p.isGroupChat || p.subSender?.trim()));
      if (hasGroup && !preferences.captureGroupsEnabled) return;

      const canonical = resolveCanonicalConversation(source, payloads[0].senderName, hasGroup);
      const conversationKey = canonical.key || rawConversationKey;

      const currentExisting = sortChronological(
        messages.filter((m) => m.conversationKey === conversationKey),
      ).slice(-15);

      const toInsert: MessageRecord[] = [];
      for (const payload of payloads) {
        const cleanText = payload.messageText.trim();
        if (!cleanText) continue;
        const cleanSub = payload.subSender?.trim() || null;

        const isDuplicate =
          currentExisting.some((existing) => {
            const sameContent =
              existing.messageText === cleanText && existing.subSender === cleanSub;
            if (!sameContent) return false;
            return payload.fromMultiLineStyle
              ? Math.abs(payload.timestamp - existing.timestamp) <= 10 * 60 * 1000
              : Math.abs(payload.timestamp - existing.timestamp) <= 4_000;
          }) ||
          toInsert.some(
            (pending) =>
              pending.messageText === cleanText &&
              pending.subSender === cleanSub &&
              Math.abs(payload.timestamp - pending.timestamp) <= 1_000,
          );

        if (!isDuplicate) {
          toInsert.push({
            id: allocateMessageId(),
            conversationKey,
            source: payload.source,
            senderName: canonical.name || payload.senderName.trim(),
            subSender: cleanSub,
            messageText: cleanText,
            packageName: payload.packageName,
            timestamp: payload.timestamp,
            isRead: false,
            isGroupChat: Boolean(payload.isGroupChat || cleanSub !== null),
          });
        }
      }

      if (toInsert.length === 0) return;

      const nextAllMessages = trimMessagesToMax([...messages, ...toInsert]);
      setMessages(nextAllMessages);

      const latest = toInsert[toInsert.length - 1];
      const existingControl = chatControls.find((c) => c.conversationKey === conversationKey);
      const enhancedEnabled = existingControl ? existingControl.enhancedNotificationEnabled : true;

      setChatControls((prev) => {
        const nextEntity: ChatControlEntity = {
          conversationKey,
          senderName: latest.senderName,
          source: latest.source,
          isGroupChat:
            Boolean(existingControl?.isGroupChat) || toInsert.some((item) => item.isGroupChat),
          enhancedNotificationEnabled: enhancedEnabled,
          updatedAt: latest.timestamp,
        };
        const exists = prev.some((c) => c.conversationKey === conversationKey);
        return exists
          ? prev.map((c) => (c.conversationKey === conversationKey ? nextEntity : c))
          : [...prev, nextEntity];
      });

      // Simulate capturing original app sound when notifications arrive
      if (source === AppSource.LINE && !preferences.capturedLineSoundUri) {
        setPreferences((prev) => ({ ...prev, capturedLineSoundUri: 'line://original' }));
      } else if (source === AppSource.LINE_WORKS && !preferences.capturedWorksSoundUri) {
        setPreferences((prev) => ({ ...prev, capturedWorksSoundUri: 'works://original' }));
      }

      if (!enhancedEnabled) return;

      // Stacked notification & sound feedback
      if (preferences.showStackedNotificationEnabled || preferences.replaceOriginalNotification) {
        const useQuiet =
          preferences.keepOriginalNotification && preferences.replaceOriginalNotification
            ? true
            : preferences.replaceOriginalNotification && !preferences.keepOriginalNotification
              ? !preferences.replaceWithSoundEnabled
              : preferences.quietPreviewEnabled;

        if (!useQuiet) {
          const soundUri = resolveAlertSoundUri(source, preferences);
          playNotificationSound(soundUri);
        }

        // Fire browser notification if permission is granted
        if (
          typeof window !== 'undefined' &&
          'Notification' in window &&
          Notification.permission === 'granted'
        ) {
          try {
            const recentLines = toInsert
              .slice(-4)
              .map((m) => (m.subSender ? `${m.subSender}：${m.messageText}` : m.messageText))
              .join('\n');
            new Notification(`${latest.senderName} (${APP_SOURCE_META[source].displayName})`, {
              body: recentLines,
              tag: conversationKey,
              silent: useQuiet,
            });
          } catch {
            // Ignore browser notification errors in restricted contexts
          }
        }
      }

      if (options?.triggerBubble && preferences.bubble.bubbleEnabled) {
        const convMsgs = nextAllMessages.filter((m) => m.conversationKey === conversationKey);
        const unreadCount = convMsgs.filter((m) => !m.isRead).length;
        showOrUpdateBubble(conversationKey, latest, unreadCount, preferences.bubble);
      }
    },
    [messages, chatControls, preferences, resolveCanonicalConversation, showOrUpdateBubble],
  );

  const triggerLineTestBurst = useCallback(
    (triggerBubble = true) => {
      if (!preferences.masterEnabled) {
        showToast('App 總開關已停用，請先開啟後再測試');
        return;
      }
      const now = Date.now();
      const sender = '林小安';
      const source = AppSource.LINE;
      const key = buildConversationKey(source, sender);
      const pkg = APP_SOURCE_META[source].primaryPackageName;

      recordIncomingBatch(
        key,
        [
          {
            source,
            senderName: sender,
            messageText: '我到車站了！',
            packageName: pkg,
            timestamp: now - 16_000,
            isGroupChat: false,
          },
          {
            source,
            senderName: sender,
            messageText: '在二號出口等你。',
            packageName: pkg,
            timestamp: now - 8_000,
            isGroupChat: false,
          },
          {
            source,
            senderName: sender,
            messageText: '我穿藍色外套。',
            packageName: pkg,
            timestamp: now,
            isGroupChat: false,
          },
        ],
        { triggerBubble },
      );
    },
    [preferences.masterEnabled, recordIncomingBatch, showToast],
  );

  const triggerLineWorksTestBurst = useCallback(
    (triggerBubble = true) => {
      if (!preferences.masterEnabled) {
        showToast('App 總開關已停用，請先開啟後再測試');
        return;
      }
      if (!preferences.captureGroupsEnabled) {
        showToast('目前已關閉「接收群組訊息」，群組測試訊息不予擷取');
        return;
      }
      const now = Date.now();
      const sender = '產品研發週會群組';
      const source = AppSource.LINE_WORKS;
      const key = buildConversationKey(source, sender);
      const pkg = APP_SOURCE_META[source].primaryPackageName;

      recordIncomingBatch(
        key,
        [
          {
            source,
            senderName: sender,
            subSender: '陳主管',
            messageText: '下午兩點的同步會議改到 302 室',
            packageName: pkg,
            timestamp: now - 18_000,
            isGroupChat: true,
          },
          {
            source,
            senderName: sender,
            subSender: '陳主管',
            messageText: '新版時程表已更新到雲端簡報',
            packageName: pkg,
            timestamp: now - 10_000,
            isGroupChat: true,
          },
          {
            source,
            senderName: sender,
            subSender: 'Mia',
            messageText: '收到，我會提前五分鐘到！',
            packageName: pkg,
            timestamp: now - 4_000,
            isGroupChat: true,
          },
          {
            source,
            senderName: sender,
            subSender: 'Kevin',
            messageText: '我順便帶測試機過去',
            packageName: pkg,
            timestamp: now,
            isGroupChat: true,
          },
        ],
        { triggerBubble },
      );
    },
    [preferences.masterEnabled, preferences.captureGroupsEnabled, recordIncomingBatch, showToast],
  );

  const triggerBothTestBursts = useCallback(() => {
    if (!preferences.masterEnabled) {
      showToast('App 總開關已停用，請先開啟後再測試');
      return;
    }
    const now = Date.now();
    const worksSource = AppSource.LINE_WORKS;
    const worksSender = '產品研發週會群組';
    const worksKey = buildConversationKey(worksSource, worksSender);
    const worksPkg = APP_SOURCE_META[worksSource].primaryPackageName;

    const lineSource = AppSource.LINE;
    const lineSender = '林小安';
    const lineKey = buildConversationKey(lineSource, lineSender);
    const linePkg = APP_SOURCE_META[lineSource].primaryPackageName;

    const worksPayloads: IncomingMessagePayload[] = [
      {
        source: worksSource,
        senderName: worksSender,
        subSender: '陳主管',
        messageText: '下午兩點的同步會議改到 302 室',
        packageName: worksPkg,
        timestamp: now - 18_000,
        isGroupChat: true,
      },
      {
        source: worksSource,
        senderName: worksSender,
        subSender: '陳主管',
        messageText: '新版時程表已更新到雲端簡報',
        packageName: worksPkg,
        timestamp: now - 10_000,
        isGroupChat: true,
      },
      {
        source: worksSource,
        senderName: worksSender,
        subSender: 'Mia',
        messageText: '收到，我會提前五分鐘到！',
        packageName: worksPkg,
        timestamp: now - 4_000,
        isGroupChat: true,
      },
      {
        source: worksSource,
        senderName: worksSender,
        subSender: 'Kevin',
        messageText: '我順便帶測試機過去',
        packageName: worksPkg,
        timestamp: now - 1_000,
        isGroupChat: true,
      },
    ];

    const linePayloads: IncomingMessagePayload[] = [
      {
        source: lineSource,
        senderName: lineSender,
        messageText: '我到車站了！',
        packageName: linePkg,
        timestamp: now - 16_000,
        isGroupChat: false,
      },
      {
        source: lineSource,
        senderName: lineSender,
        messageText: '在二號出口等你。',
        packageName: linePkg,
        timestamp: now - 8_000,
        isGroupChat: false,
      },
      {
        source: lineSource,
        senderName: lineSender,
        messageText: '我穿藍色外套。',
        packageName: linePkg,
        timestamp: now,
        isGroupChat: false,
      },
    ];

    const newWorksRecords: MessageRecord[] = worksPayloads
      .filter(() => preferences.captureLineWorksEnabled && preferences.captureGroupsEnabled)
      .map((p) => ({
        id: allocateMessageId(),
        conversationKey: worksKey,
        source: p.source,
        senderName: p.senderName,
        subSender: p.subSender ?? null,
        messageText: p.messageText,
        packageName: p.packageName,
        timestamp: p.timestamp,
        isRead: false,
        isGroupChat: Boolean(p.isGroupChat),
      }));

    const newLineRecords: MessageRecord[] = linePayloads
      .filter(() => preferences.captureLineEnabled)
      .map((p) => ({
        id: allocateMessageId(),
        conversationKey: lineKey,
        source: p.source,
        senderName: p.senderName,
        subSender: p.subSender ?? null,
        messageText: p.messageText,
        packageName: p.packageName,
        timestamp: p.timestamp,
        isRead: false,
        isGroupChat: Boolean(p.isGroupChat),
      }));

    const combinedNew = [...newWorksRecords, ...newLineRecords];
    if (combinedNew.length === 0) return;

    setMessages((prev) => trimMessagesToMax([...prev, ...combinedNew]));
    setChatControls((prev) => {
      let next = [...prev];
      const ensureControl = (
        key: string,
        senderName: string,
        source: AppSource,
        isGroup: boolean,
        ts: number,
      ) => {
        const idx = next.findIndex((c) => c.conversationKey === key);
        const existing = idx >= 0 ? next[idx] : undefined;
        const item: ChatControlEntity = {
          conversationKey: key,
          senderName,
          source,
          isGroupChat: Boolean(existing?.isGroupChat) || isGroup,
          enhancedNotificationEnabled: existing?.enhancedNotificationEnabled ?? true,
          updatedAt: ts,
        };
        if (idx >= 0) next[idx] = item;
        else next = [...next, item];
      };
      if (newWorksRecords.length > 0) {
        ensureControl(worksKey, worksSender, worksSource, true, now - 1_000);
      }
      if (newLineRecords.length > 0) {
        ensureControl(lineKey, lineSender, lineSource, false, now);
      }
      return next;
    });

    if (preferences.bubble.bubbleEnabled) {
      if (newWorksRecords.length > 0 && getConversationEnhancedEnabled(worksKey)) {
        const lastW = newWorksRecords[newWorksRecords.length - 1];
        showOrUpdateBubble(worksKey, lastW, newWorksRecords.length, preferences.bubble);
      }
      if (newLineRecords.length > 0 && getConversationEnhancedEnabled(lineKey)) {
        const lastL = newLineRecords[newLineRecords.length - 1];
        showOrUpdateBubble(lineKey, lastL, newLineRecords.length, preferences.bubble);
      }
    }

    if (preferences.showStackedNotificationEnabled || preferences.replaceOriginalNotification) {
      const useQuiet =
        preferences.keepOriginalNotification && preferences.replaceOriginalNotification
          ? true
          : preferences.replaceOriginalNotification && !preferences.keepOriginalNotification
            ? !preferences.replaceWithSoundEnabled
            : preferences.quietPreviewEnabled;
      if (!useQuiet) {
        playNotificationSound(resolveAlertSoundUri(AppSource.LINE, preferences));
      }
    }
  }, [
    preferences,
    showToast,
    getConversationEnhancedEnabled,
    showOrUpdateBubble,
  ]);

  // Preference mutators
  const updatePreferences = useCallback((updater: (prev: UserPreferences) => UserPreferences) => {
    setPreferences((prev) => updater(prev));
  }, []);

  const updateBubblePrefs = useCallback(
    (updater: (prev: BubblePreferences) => BubblePreferences) => {
      setPreferences((prev) => ({
        ...prev,
        bubble: updater(prev.bubble),
      }));
    },
    [],
  );

  const setMasterEnabled = useCallback(
    (enabled: boolean) => {
      updatePreferences((prev) => ({ ...prev, masterEnabled: enabled }));
      if (!enabled) {
        dismissAllBubbles();
      }
    },
    [updatePreferences, dismissAllBubbles],
  );

  const setCaptureGroupsEnabled = useCallback(
    (enabled: boolean) => {
      updatePreferences((prev) => ({ ...prev, captureGroupsEnabled: enabled }));
      if (!enabled) {
        setInAppBubbles((prev) => prev.filter((b) => !b.isGroupChat));
      }
    },
    [updatePreferences],
  );

  const setBubbleEnabled = useCallback(
    (enabled: boolean) => {
      updateBubblePrefs((prev) => ({ ...prev, bubbleEnabled: enabled }));
      if (!enabled) {
        dismissAllBubbles();
      }
    },
    [updateBubblePrefs, dismissAllBubbles],
  );

  const setReplaceOriginalNotification = useCallback(
    (replace: boolean) => {
      updatePreferences((prev) => ({
        ...prev,
        replaceOriginalNotification: replace,
        showStackedNotificationEnabled: replace ? true : prev.showStackedNotificationEnabled,
      }));
    },
    [updatePreferences],
  );

  const setHistoryRetentionHours = useCallback(
    (hours: number) => {
      const clean = Math.max(0, hours);
      updatePreferences((prev) => ({ ...prev, historyRetentionHours: clean }));
      if (clean > 0) purgeExpiredWithHours(clean);
    },
    [updatePreferences, purgeExpiredWithHours],
  );

  // In-app Bubble handlers
  const handleInAppBubbleDrag = useCallback(
    (conversationKey: string, offsetXDp: number, offsetYDp: number) => {
      setInAppBubbles((prev) =>
        prev.map((b) =>
          b.conversationKey === conversationKey ? { ...b, offsetXDp, offsetYDp } : b,
        ),
      );
    },
    [],
  );

  const commitInAppBubblePosition = useCallback(
    (conversationKey: string, offsetXDp: number, offsetYDp: number) => {
      handleInAppBubbleDrag(conversationKey, offsetXDp, offsetYDp);
      updateBubblePrefs((prev) => ({
        ...prev,
        lastPositionXDp: Math.max(0, offsetXDp),
        lastPositionYDp: Math.max(0, offsetYDp),
      }));
    },
    [handleInAppBubbleDrag, updateBubblePrefs],
  );

  const handleInAppBubbleEdgeDock = useCallback(
    (conversationKey: string, dockRight: boolean) => {
      setInAppBubbles((prev) =>
        prev.map((b) =>
          b.conversationKey === conversationKey
            ? { ...b, isEdgeDocked: true, dockedRightEdge: dockRight }
            : b,
        ),
      );
    },
    [],
  );

  const handleInAppBubbleUndock = useCallback((conversationKey: string) => {
    setInAppBubbles((prev) =>
      prev.map((b) =>
        b.conversationKey === conversationKey
          ? { ...b, isEdgeDocked: false, timestamp: Date.now() }
          : b,
      ),
    );
  }, []);

  const executeBubbleAction = useCallback(
    (
      action: BubbleSwipeAction,
      state: ActiveBubbleState,
      onOpenConversationDetail: (conversationKey: string) => void,
    ) => {
      switch (action) {
        case BubbleSwipeAction.CLOSE_BUBBLE:
          dismissBubble(state.conversationKey);
          showToast('已關閉懸浮小氣泡');
          break;
        case BubbleSwipeAction.OPEN_CHAT:
          dismissBubble(state.conversationKey);
          markConversationRead(state.conversationKey);
          onOpenConversationDetail(state.conversationKey);
          showToast(`已開啟「${state.senderName}」的對話預覽`);
          break;
        case BubbleSwipeAction.OPEN_SOURCE_APP:
        case BubbleSwipeAction.OPEN_PREVIEW_APP:
          dismissBubble(state.conversationKey);
          markConversationRead(state.conversationKey);
          onOpenConversationDetail(state.conversationKey);
          break;
        case BubbleSwipeAction.MARK_READ_AND_DISMISS:
          dismissBubble(state.conversationKey);
          markConversationRead(state.conversationKey);
          showToast(`已將「${state.senderName}」標記為已讀`);
          break;
        case BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW:
          setInAppBubbles((prev) =>
            prev.map((b) => {
              if (b.conversationKey !== state.conversationKey) return b;
              const currentlyShown =
                (b.showMessageOverride ?? preferences.bubble.showMessageContent) &&
                !b.isMessageAutoHidden;
              return {
                ...b,
                showMessageOverride: !currentlyShown,
                isMessageAutoHidden: false,
              };
            }),
          );
          break;
        case BubbleSwipeAction.NONE:
          break;
      }
    },
    [dismissBubble, markConversationRead, preferences.bubble.showMessageContent, showToast],
  );

  const handleInAppBubbleSwipe = useCallback(
    (
      _direction: SwipeDirection,
      action: BubbleSwipeAction,
      state: ActiveBubbleState,
      onOpenConversationDetail: (conversationKey: string) => void,
    ) => {
      executeBubbleAction(action, state, onOpenConversationDetail);
    },
    [executeBubbleAction],
  );

  const handleInAppBubbleTap = useCallback(
    (
      state: ActiveBubbleState,
      onOpenConversationDetail: (conversationKey: string) => void,
    ) => {
      executeBubbleAction(preferences.bubble.tapAction, state, onOpenConversationDetail);
    },
    [executeBubbleAction, preferences.bubble.tapAction],
  );

  // Permission actions
  const requestNotificationListenerPermission = useCallback(() => {
    setPermissionStatus((prev) => ({ ...prev, notificationListenerGranted: true }));
    showToast('已開啟本機通知讀取權限');
  }, [showToast]);

  const requestPostNotificationPermission = useCallback(async () => {
    if (typeof window !== 'undefined' && 'Notification' in window) {
      try {
        const res = await Notification.requestPermission();
        if (res === 'granted') {
          setPermissionStatus((prev) => ({ ...prev, postNotificationsGranted: true }));
          showToast('已允許瀏覽器顯示展開式預覽通知');
          return;
        }
      } catch {
        // Fallback if blocked in embedded iframe
      }
    }
    setPermissionStatus((prev) => ({ ...prev, postNotificationsGranted: true }));
    showToast('已啟用預覽通知權限');
  }, [showToast]);

  const requestOverlayPermission = useCallback(() => {
    setPermissionStatus((prev) => ({ ...prev, overlayPermissionGranted: true }));
    showToast('已授權懸浮視窗氣泡顯示權限');
  }, [showToast]);

  const refreshCapturedAppSounds = useCallback(() => {
    setPreferences((prev) => ({
      ...prev,
      capturedLineSoundUri: prev.capturedLineSoundUri ?? 'line://original',
      capturedWorksSoundUri: prev.capturedWorksSoundUri ?? 'works://original',
    }));
    showToast('已重新掃描通知列中的 LINE / WORKS 音效');
  }, [showToast]);

  const previewCurrentSound = useCallback(() => {
    const uri = resolveAlertSoundUri(AppSource.LINE, preferences);
    const played = playNotificationSound(uri);
    if (!played) {
      showToast('無法在此瀏覽器環境直接試聽此音效');
    }
  }, [preferences, showToast]);

  const openExternalChat = useCallback(
    (conversationKey: string, source: AppSource, senderName: string) => {
      markConversationRead(conversationKey);
      const displayName = APP_SOURCE_META[source].displayName;
      showToast(`已開啟 ${displayName}（${senderName} 聊天室預覽並標記為已讀）`);
    },
    [markConversationRead, showToast],
  );

  return {
    // State
    conversations: filteredConversations,
    chatControls,
    totalMessageCount: messages.length,
    totalUnreadCount,
    maxRetentionCount: MAX_RETAINED_MESSAGES,
    selectedFilter: effectiveFilter,
    searchQuery,
    preferences,
    permissionStatus,
    highlightedUnreadIds,
    showLineTabItem,
    showWorksTabItem,
    showGroupsTabItem,
    inAppBubbles,
    snackbarMessage,

    // Selectors
    getConversationMessages,
    getConversationEnhancedEnabled,

    // Actions
    setFilter: setSelectedFilter,
    setSearchQuery,
    markConversationRead,
    clearConversationUnreadHighlight,
    markAllMessagesReadOnAppOpen,
    deleteConversation,
    clearAllHistory,
    setHistoryRetentionHours,
    purgeExpiredNow: () => purgeExpiredWithHours(preferences.historyRetentionHours),
    setConversationEnhancedEnabled,
    setMasterEnabled,
    setCaptureGroupsEnabled,
    updatePreferences,
    updateBubblePrefs,
    setBubbleEnabled,
    setReplaceOriginalNotification,
    refreshCapturedAppSounds,
    previewCurrentSound,
    openExternalChat,
    requestNotificationListenerPermission,
    requestPostNotificationPermission,
    requestOverlayPermission,
    triggerLineTestBurst,
    triggerLineWorksTestBurst,
    triggerBothTestBursts,
    handleInAppBubbleDrag,
    commitInAppBubblePosition,
    handleInAppBubbleEdgeDock,
    handleInAppBubbleUndock,
    handleInAppBubbleSwipe,
    handleInAppBubbleTap,
    dismissInAppBubble: dismissBubble,
    showToast,
    consumeToast,
  };
}

export type LinePreviewStore = ReturnType<typeof useLinePreviewStore>;

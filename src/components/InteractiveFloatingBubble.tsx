import React, { useEffect, useMemo, useRef, useState } from 'react';
import { User, Users } from 'lucide-react';
import {
  actionForDirection,
  ActiveBubbleState,
  APP_SOURCE_META,
  AppSource,
  BUBBLE_SWIPE_ACTION_META,
  BubblePreferences,
  BubbleSwipeAction,
  SWIPE_DIRECTION_META,
  SwipeDirection,
} from '../types/models';
import { LONG_PRESS_UNLOCK_MS, vibrateDragUnlocked } from '../utils/haptics';

function resolveSwipeDirection(dx: number, dy: number): SwipeDirection {
  if (Math.abs(dx) >= Math.abs(dy)) {
    return dx < 0 ? SwipeDirection.LEFT : SwipeDirection.RIGHT;
  }
  return dy < 0 ? SwipeDirection.UP : SwipeDirection.DOWN;
}

interface InteractiveFloatingBubbleProps {
  state: ActiveBubbleState;
  preferences: BubblePreferences;
  maxContainerWidth: number;
  maxContainerHeight: number;
  onPositionChanged: (offsetXDp: number, offsetYDp: number) => void;
  onPositionCommitted?: (offsetXDp: number, offsetYDp: number) => void;
  onEdgeDock: (dockRight: boolean) => void;
  onTapEdgeHandle: () => void;
  onSwipeAction: (direction: SwipeDirection, action: BubbleSwipeAction) => void;
  onTapBubble: () => void;
  onAutoHidden: () => void;
}

export const InteractiveFloatingBubble: React.FC<InteractiveFloatingBubbleProps> = ({
  state,
  preferences,
  maxContainerWidth,
  maxContainerHeight,
  onPositionChanged,
  onPositionCommitted,
  onEdgeDock,
  onTapEdgeHandle,
  onSwipeAction,
  onTapBubble,
  onAutoHidden,
}) => {
  const bubbleSize = Math.min(88, Math.max(44, preferences.bubbleSizeDp));
  const outerSize = bubbleSize + 4;
  const swipeThresholdPx = 44;
  const hintThresholdPx = 16;
  const touchSlopPx = 8;
  const holdSlopPx = 14;

  const [dragDelta, setDragDelta] = useState<{ x: number; y: number }>({ x: 0, y: 0 });
  const [isDragging, setIsDragging] = useState(false);
  const [isRepositioning, setIsRepositioning] = useState(false);
  const [isHoldingLockedHint, setIsHoldingLockedHint] = useState(false);
  const [isTouching, setIsTouching] = useState(false);
  const [isMessageHiddenByTimer, setIsMessageHiddenByTimer] = useState(false);
  const [isFaded, setIsFaded] = useState(false);
  const [timerResetTick, setTimerResetTick] = useState(0);
  const [measuredMessageWidth, setMeasuredMessageWidth] = useState(0);
  const [measuredRootSize, setMeasuredRootSize] = useState<{ w: number; h: number }>({
    w: outerSize,
    h: outerSize,
  });

  const bubbleRef = useRef<HTMLDivElement | null>(null);
  const msgCardRef = useRef<HTMLDivElement | null>(null);
  const longPressTimerRef = useRef<number | null>(null);
  const gestureRef = useRef<{
    active: boolean;
    pointerId: number;
    startClientX: number;
    startClientY: number;
    startTimeMs: number;
    startOffsetX: number;
    startOffsetY: number;
    latestOffsetX: number;
    latestOffsetY: number;
    anchorDx: number;
    anchorDy: number;
    hasMovedPastHoldSlop: boolean;
    unlocked: boolean;
    dragging: boolean;
  } | null>(null);

  const clearLongPressTimer = () => {
    if (longPressTimerRef.current !== null) {
      window.clearTimeout(longPressTimerRef.current);
      longPressTimerRef.current = null;
    }
  };

  useEffect(() => () => clearLongPressTimer(), []);

  useEffect(() => {
    if (!bubbleRef.current) return;
    const ro = new ResizeObserver((entries) => {
      for (const entry of entries) {
        setMeasuredRootSize({
          w: entry.contentRect.width || outerSize,
          h: entry.contentRect.height || outerSize,
        });
      }
    });
    ro.observe(bubbleRef.current);
    return () => ro.disconnect();
  }, [outerSize, state.isEdgeDocked, preferences.showMessageContent, state.showMessageOverride]);

  const baseShowMsg = state.showMessageOverride ?? preferences.showMessageContent;
  const showMsg = baseShowMsg && !isMessageHiddenByTimer && !state.isMessageAutoHidden;

  useEffect(() => {
    if (!showMsg || !msgCardRef.current) {
      setMeasuredMessageWidth(0);
      return;
    }
    const ro = new ResizeObserver((entries) => {
      for (const entry of entries) {
        setMeasuredMessageWidth(entry.contentRect.width);
      }
    });
    ro.observe(msgCardRef.current);
    return () => ro.disconnect();
  }, [showMsg, state.latestMessage, state.senderName]);

  const maxAvatarX = Math.max(0, maxContainerWidth - outerSize);
  const maxAvatarY = Math.max(0, maxContainerHeight - outerSize);
  const clampedX = Math.min(maxAvatarX, Math.max(0, state.offsetXDp));
  const clampedY = Math.min(maxAvatarY, Math.max(0, state.offsetYDp));
  const avatarCenterX = clampedX + outerSize / 2;
  const showMessageOnLeft = avatarCenterX > maxContainerWidth / 2;

  useEffect(() => {
    setIsMessageHiddenByTimer(false);
    setIsFaded(false);
  }, [state.conversationKey, state.timestamp, state.showMessageOverride, preferences.showMessageContent]);

  // Timed fade
  useEffect(() => {
    setIsFaded(false);
    if (!state.isEdgeDocked && preferences.fadeAfterSeconds > 0) {
      const id = window.setTimeout(() => setIsFaded(true), preferences.fadeAfterSeconds * 1000);
      return () => window.clearTimeout(id);
    }
  }, [state.conversationKey, state.timestamp, state.isEdgeDocked, preferences.fadeAfterSeconds, timerResetTick]);

  // Independent timed auto-hide for ONLY message content
  useEffect(() => {
    setIsMessageHiddenByTimer(false);
    if (!state.isEdgeDocked && baseShowMsg && preferences.messageAutoHideSeconds > 0) {
      const id = window.setTimeout(
        () => setIsMessageHiddenByTimer(true),
        preferences.messageAutoHideSeconds * 1000,
      );
      return () => window.clearTimeout(id);
    }
  }, [
    state.conversationKey,
    state.timestamp,
    state.isEdgeDocked,
    baseShowMsg,
    preferences.messageAutoHideSeconds,
    timerResetTick,
  ]);

  // Timed edge dock
  useEffect(() => {
    if (
      preferences.edgeDockEnabled &&
      !state.isEdgeDocked &&
      preferences.edgeDockIdleSeconds > 0
    ) {
      const id = window.setTimeout(() => {
        const dockRight = clampedX + outerSize / 2 > maxContainerWidth / 2;
        onEdgeDock(dockRight);
      }, preferences.edgeDockIdleSeconds * 1000);
      return () => window.clearTimeout(id);
    }
  }, [
    state.conversationKey,
    state.timestamp,
    state.isEdgeDocked,
    preferences.edgeDockEnabled,
    preferences.edgeDockIdleSeconds,
    timerResetTick,
    clampedX,
    outerSize,
    maxContainerWidth,
    onEdgeDock,
  ]);

  // Timed auto hide for ENTIRE bubble
  useEffect(() => {
    if (preferences.autoHideSeconds > 0) {
      const id = window.setTimeout(() => onAutoHidden(), preferences.autoHideSeconds * 1000);
      return () => window.clearTimeout(id);
    }
  }, [state.conversationKey, state.timestamp, preferences.autoHideSeconds, timerResetTick, onAutoHidden]);

  const targetAlpha = state.isEdgeDocked
    ? Math.min(1, Math.max(0.15, preferences.dockedOpacityPercent / 100))
    : isTouching || isDragging || isRepositioning
      ? Math.min(1, Math.max(0.2, preferences.bubbleOpacityPercent / 100))
      : isFaded
        ? Math.min(0.9, Math.max(0.1, preferences.fadedOpacityPercent / 100))
        : Math.min(1, Math.max(0.2, preferences.bubbleOpacityPercent / 100));

  const activeDirectionHint = useMemo(() => {
    const dist = Math.hypot(dragDelta.x, dragDelta.y);
    if (!isDragging || isRepositioning || dist < hintThresholdPx) return null;
    const dir = resolveSwipeDirection(dragDelta.x, dragDelta.y);
    const action = actionForDirection(preferences, dir);
    if (action === BubbleSwipeAction.NONE) return null;
    return { dir, action };
  }, [dragDelta, isDragging, isRepositioning, preferences]);

  const isGroupBubble = state.isGroupChat || Boolean(state.subSender);
  const accentColor = isGroupBubble
    ? 'var(--group-accent)'
    : state.source === AppSource.LINE
      ? 'var(--line-accent)'
      : 'var(--works-accent)';
  const initialChar = state.senderName.trim().charAt(0).toUpperCase() || '?';

  // Edge-Docked Tucked Circular Avatar Mode (matching InAppFloatingBubbleHost.kt)
  if (state.isEdgeDocked) {
    const dockedSize = Math.min(80, Math.max(32, preferences.dockedSizeDp));
    const visibleWidth = Math.min(52, Math.max(20, Math.round(dockedSize * 0.62)));
    const dockX = state.dockedRightEdge ? Math.max(0, maxContainerWidth - visibleWidth) : 0;
    const dockY = Math.min(Math.max(0, maxContainerHeight - dockedSize), Math.max(0, clampedY));
    const shiftPx = Math.round(dockedSize * 0.16);
    const dotSize = Math.min(13, Math.max(8, Math.round(dockedSize * 0.22)));

    return (
      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          onTapEdgeHandle();
        }}
        aria-label="展開隱藏的小氣泡"
        className="pointer-events-auto absolute overflow-hidden transition-opacity duration-300 cursor-pointer"
        style={{
          left: `${dockX}px`,
          top: `${dockY}px`,
          width: `${visibleWidth}px`,
          height: `${dockedSize}px`,
          opacity: targetAlpha,
        }}
      >
        <div
          className="absolute top-0 flex items-center justify-center rounded-full shadow-md"
          style={{
            width: `${dockedSize}px`,
            height: `${dockedSize}px`,
            left: state.dockedRightEdge ? '0px' : undefined,
            right: state.dockedRightEdge ? undefined : '0px',
            background: `linear-gradient(135deg, ${accentColor}, color-mix(in srgb, ${accentColor} 80%, #000))`,
            border: `2.2px solid ${accentColor}`,
            paddingLeft: state.dockedRightEdge ? undefined : `${shiftPx}px`,
            paddingRight: state.dockedRightEdge ? `${shiftPx}px` : undefined,
          }}
        >
          {isGroupBubble ? (
            <Users
              className="text-white/30 absolute"
              style={{ width: `${dockedSize * 0.58}px`, height: `${dockedSize * 0.58}px` }}
            />
          ) : (
            <User
              className="text-white/30 absolute"
              style={{ width: `${dockedSize * 0.58}px`, height: `${dockedSize * 0.58}px` }}
            />
          )}
          <span
            className="relative font-bold text-white"
            style={{ fontSize: `${Math.min(26, Math.max(12, Math.round(dockedSize * 0.36)))}px` }}
          >
            {initialChar}
          </span>
        </div>

        {state.unreadCount > 0 && (
          <span
            className="absolute top-[3px] rounded-full"
            style={{
              width: `${dotSize}px`,
              height: `${dotSize}px`,
              left: state.dockedRightEdge ? '3px' : undefined,
              right: state.dockedRightEdge ? undefined : '3px',
              backgroundColor: 'var(--error)',
              border: '1.4px solid var(--bg-surface)',
            }}
          />
        )}
      </button>
    );
  }

  const gapPx = 10;
  const leadingCardWidth =
    showMessageOnLeft && showMsg && measuredMessageWidth > 0
      ? measuredMessageWidth + gapPx
      : 0;

  const maxWindowX = Math.max(0, maxContainerWidth - measuredRootSize.w);
  const maxWindowY = Math.max(0, maxContainerHeight - measuredRootSize.h);

  const flickX =
    isDragging && !isRepositioning
      ? Math.min(24, Math.max(-24, dragDelta.x * 0.22))
      : 0;
  const flickY =
    isDragging && !isRepositioning
      ? Math.min(24, Math.max(-24, dragDelta.y * 0.22))
      : 0;

  const rawLeft = showMessageOnLeft ? clampedX - leadingCardWidth + flickX : clampedX + flickX;
  const finalLeft = Math.min(maxWindowX, Math.max(0, rawLeft));
  const finalTop = Math.min(maxWindowY, Math.max(0, clampedY + flickY));

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    e.stopPropagation();
    e.currentTarget.setPointerCapture(e.pointerId);
    clearLongPressTimer();

    gestureRef.current = {
      active: true,
      pointerId: e.pointerId,
      startClientX: e.clientX,
      startClientY: e.clientY,
      startTimeMs: Date.now(),
      startOffsetX: clampedX,
      startOffsetY: clampedY,
      latestOffsetX: clampedX,
      latestOffsetY: clampedY,
      anchorDx: 0,
      anchorDy: 0,
      hasMovedPastHoldSlop: false,
      unlocked: false,
      dragging: false,
    };

    setIsTouching(true);
    setDragDelta({ x: 0, y: 0 });
    setIsDragging(false);
    setIsRepositioning(false);
    setIsHoldingLockedHint(false);
    setIsFaded(false);

    longPressTimerRef.current = window.setTimeout(() => {
      const g = gestureRef.current;
      if (!g || !g.active || g.hasMovedPastHoldSlop) return;
      g.unlocked = true;
      g.anchorDx = e.clientX - g.startClientX;
      g.anchorDy = e.clientY - g.startClientY;
      setIsRepositioning(true);
      setIsHoldingLockedHint(true);
      setDragDelta({ x: 0, y: 0 });
      vibrateDragUnlocked();
    }, LONG_PRESS_UNLOCK_MS);
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    const g = gestureRef.current;
    if (!g || !g.active || g.pointerId !== e.pointerId) return;
    const rawDx = e.clientX - g.startClientX;
    const rawDy = e.clientY - g.startClientY;
    const dist = Math.hypot(rawDx, rawDy);

    if (g.unlocked) {
      const moveDx = rawDx - g.anchorDx;
      const moveDy = rawDy - g.anchorDy;
      if (Math.hypot(moveDx, moveDy) > touchSlopPx) {
        g.dragging = true;
        setIsDragging(true);
        setIsHoldingLockedHint(false);
      }
      const nextX = Math.min(maxAvatarX, Math.max(0, g.startOffsetX + moveDx));
      const nextY = Math.min(maxAvatarY, Math.max(0, g.startOffsetY + moveDy));
      g.latestOffsetX = nextX;
      g.latestOffsetY = nextY;
      onPositionChanged(nextX, nextY);
    } else {
      if (dist > holdSlopPx) {
        g.hasMovedPastHoldSlop = true;
        clearLongPressTimer();
      }
      if (dist > touchSlopPx) {
        g.dragging = true;
        setIsDragging(true);
      }
      setDragDelta({ x: rawDx, y: rawDy });
    }
  };

  const handlePointerUp = (e: React.PointerEvent<HTMLDivElement>) => {
    const g = gestureRef.current;
    if (!g || !g.active || g.pointerId !== e.pointerId) return;
    g.active = false;
    clearLongPressTimer();
    if (e.currentTarget.hasPointerCapture(e.pointerId)) {
      e.currentTarget.releasePointerCapture(e.pointerId);
    }

    const dx = e.clientX - g.startClientX;
    const dy = e.clientY - g.startClientY;
    const dist = Math.hypot(dx, dy);
    const elapsed = Date.now() - g.startTimeMs;

    if (g.unlocked) {
      onPositionCommitted?.(g.latestOffsetX, g.latestOffsetY);
    } else if (g.dragging && dist >= swipeThresholdPx) {
      const dir = resolveSwipeDirection(dx, dy);
      const action = actionForDirection(preferences, dir);
      onSwipeAction(dir, action);
    } else if (!g.dragging && dist < touchSlopPx && elapsed < 500) {
      onTapBubble();
    }

    setDragDelta({ x: 0, y: 0 });
    setIsTouching(false);
    setIsDragging(false);
    setIsRepositioning(false);
    setIsHoldingLockedHint(false);
    setTimerResetTick((t) => t + 1);
  };

  const handlePointerCancel = (e: React.PointerEvent<HTMLDivElement>) => {
    const g = gestureRef.current;
    if (!g) return;
    g.active = false;
    clearLongPressTimer();
    if (e.currentTarget.hasPointerCapture(e.pointerId)) {
      e.currentTarget.releasePointerCapture(e.pointerId);
    }
    setDragDelta({ x: 0, y: 0 });
    setIsTouching(false);
    setIsDragging(false);
    setIsRepositioning(false);
    setIsHoldingLockedHint(false);
    setTimerResetTick((t) => t + 1);
  };

  const hintText = isHoldingLockedHint
    ? '已解鎖移動，可拖移位置'
    : activeDirectionHint
      ? `${SWIPE_DIRECTION_META[activeDirectionHint.dir].arrow} ${BUBBLE_SWIPE_ACTION_META[activeDirectionHint.action].label}`
      : null;

  const avatarElement = (
    <div
      className="relative flex items-center justify-center shrink-0"
      style={{ width: `${outerSize}px`, height: `${outerSize}px` }}
    >
      <div
        className="relative flex items-center justify-center rounded-full shadow-lg overflow-hidden"
        style={{
          width: `${bubbleSize}px`,
          height: `${bubbleSize}px`,
          background: `linear-gradient(135deg, ${accentColor}, color-mix(in srgb, ${accentColor} 78%, #000))`,
          border: `2.5px solid ${accentColor}`,
        }}
      >
        {isGroupBubble ? (
          <Users
            className="absolute text-white/30"
            style={{ width: `${bubbleSize * 0.68}px`, height: `${bubbleSize * 0.68}px` }}
          />
        ) : (
          <User
            className="absolute text-white/25"
            style={{ width: `${bubbleSize * 0.68}px`, height: `${bubbleSize * 0.68}px` }}
          />
        )}
        <span className="relative text-xl font-bold text-white">{initialChar}</span>
      </div>

      {/* Bottom-right App Source Dot */}
      <div
        className="absolute bottom-0 right-0 flex h-4 w-4 items-center justify-center rounded-full p-[2px]"
        style={{ backgroundColor: 'var(--bg-surface)' }}
      >
        <span className="h-3 w-3 rounded-full" style={{ backgroundColor: accentColor }} />
      </div>

      {/* Top-right Unread Count Badge */}
      {state.unreadCount > 0 && (
        <div
          className="absolute -top-0.5 -right-0.5 rounded-full px-1.5 py-[1px] text-[11px] font-semibold font-mono-tabular text-white"
          style={{
            backgroundColor: 'var(--error)',
            border: '1.5px solid var(--bg-surface)',
          }}
        >
          {state.unreadCount > 99 ? '99+' : state.unreadCount}
        </div>
      )}
    </div>
  );

  const messageCardElement = showMsg ? (
    <div
      ref={msgCardRef}
      className="max-w-[220px] rounded-2xl border px-3 py-2 shadow-lg"
      style={{
        backgroundColor: 'var(--bg-surface)',
        borderColor: 'var(--border-outline-variant)',
      }}
    >
      <div className="text-xs font-bold truncate" style={{ color: accentColor }}>
        {isGroupBubble
          ? `${state.senderName} · 群組 · ${APP_SOURCE_META[state.source].displayName}`
          : `${state.senderName} · ${APP_SOURCE_META[state.source].displayName}`}
      </div>
      <div
        className="mt-0.5 text-xs line-clamp-2 leading-snug"
        style={{ color: 'var(--text-on-surface)' }}
      >
        {state.subSender ? `${state.subSender}：` : ''}
        {state.latestMessage}
      </div>
    </div>
  ) : null;

  return (
    <div
      ref={bubbleRef}
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerUp}
      onPointerCancel={handlePointerCancel}
      className={`pointer-events-auto absolute select-none touch-none flex flex-col gap-1.5 transition-opacity duration-300 ${
        isRepositioning ? 'cursor-grabbing' : 'cursor-pointer'
      }`}
      style={{
        left: `${finalLeft}px`,
        top: `${finalTop}px`,
        opacity: targetAlpha,
        transform: isHoldingLockedHint
          ? 'scale(1.12)'
          : isRepositioning
            ? 'scale(1.06)'
            : 'scale(1)',
        transition: 'transform 150ms ease, opacity 300ms ease',
      }}
    >
      {hintText && (
        <div
          className="self-start rounded-full px-3 py-1 text-xs font-bold shadow-md whitespace-nowrap"
          style={{
            backgroundColor: 'var(--text-on-surface)',
            color: 'var(--bg-surface)',
          }}
        >
          {hintText}
        </div>
      )}

      <div className="flex items-center gap-2.5">
        {showMessageOnLeft ? (
          <>
            {messageCardElement}
            {avatarElement}
          </>
        ) : (
          <>
            {avatarElement}
            {messageCardElement}
          </>
        )}
      </div>
    </div>
  );
};

interface InAppFloatingBubblesLayerProps {
  bubbles: ActiveBubbleState[];
  preferences: BubblePreferences;
  onDragMoved: (conversationKey: string, offsetXDp: number, offsetYDp: number) => void;
  onDragCommitted: (conversationKey: string, offsetXDp: number, offsetYDp: number) => void;
  onEdgeDock: (conversationKey: string, dockRight: boolean) => void;
  onEdgeUndock: (conversationKey: string) => void;
  onSwipeAction: (
    state: ActiveBubbleState,
    direction: SwipeDirection,
    action: BubbleSwipeAction,
  ) => void;
  onTapBubble: (state: ActiveBubbleState) => void;
  onAutoHidden: (conversationKey: string) => void;
}

export const InAppFloatingBubblesLayer: React.FC<InAppFloatingBubblesLayerProps> = ({
  bubbles,
  preferences,
  onDragMoved,
  onDragCommitted,
  onEdgeDock,
  onEdgeUndock,
  onSwipeAction,
  onTapBubble,
  onAutoHidden,
}) => {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const [bounds, setBounds] = useState<{ w: number; h: number }>({
    w: typeof window !== 'undefined' ? window.innerWidth : 360,
    h: typeof window !== 'undefined' ? window.innerHeight : 720,
  });

  useEffect(() => {
    if (!containerRef.current) return;
    const ro = new ResizeObserver((entries) => {
      for (const entry of entries) {
        setBounds({
          w: entry.contentRect.width || window.innerWidth,
          h: entry.contentRect.height || window.innerHeight,
        });
      }
    });
    ro.observe(containerRef.current);
    return () => ro.disconnect();
  }, [bubbles.length]);

  if (bubbles.length === 0) return null;

  return (
    <div
      ref={containerRef}
      className="pointer-events-none fixed inset-0 z-40 overflow-hidden"
    >
      {bubbles.map((state) => (
        <InteractiveFloatingBubble
          key={state.conversationKey}
          state={state}
          preferences={preferences}
          maxContainerWidth={bounds.w}
          maxContainerHeight={bounds.h}
          onPositionChanged={(x, y) => onDragMoved(state.conversationKey, x, y)}
          onPositionCommitted={(x, y) => onDragCommitted(state.conversationKey, x, y)}
          onEdgeDock={(dockRight) => onEdgeDock(state.conversationKey, dockRight)}
          onTapEdgeHandle={() => onEdgeUndock(state.conversationKey)}
          onSwipeAction={(dir, action) => onSwipeAction(state, dir, action)}
          onTapBubble={() => onTapBubble(state)}
          onAutoHidden={() => onAutoHidden(state.conversationKey)}
        />
      ))}
    </div>
  );
};

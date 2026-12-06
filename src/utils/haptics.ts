export const LONG_PRESS_UNLOCK_MS = 1000;

export function vibrateDragUnlocked(): void {
  try {
    if (typeof navigator !== 'undefined' && typeof navigator.vibrate === 'function') {
      navigator.vibrate(45);
    }
  } catch {
    // Ignore vibration errors in unsupported browsers
  }
}

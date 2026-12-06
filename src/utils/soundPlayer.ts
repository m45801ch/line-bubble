import { AppSource, ReplaceSoundMode, UserPreferences } from '../types/models';

export interface SystemSoundOption {
  uri: string;
  title: string;
  frequencies: number[];
}

export const SYSTEM_SOUND_OPTIONS: SystemSoundOption[] = [
  {
    uri: 'system://default',
    title: '系統預設通知音',
    frequencies: [587.33, 880],
  },
  {
    uri: 'system://crystal-chime',
    title: '清脆雙音鈴',
    frequencies: [783.99, 1046.5],
  },
  {
    uri: 'system://soft-marimba',
    title: '柔和木琴聲',
    frequencies: [523.25, 659.25, 783.99],
  },
  {
    uri: 'system://line-classic',
    title: 'LINE 經典雙音',
    frequencies: [659.25, 987.77],
  },
  {
    uri: 'system://works-chime',
    title: 'LINE WORKS 提示音',
    frequencies: [554.37, 830.61],
  },
];

export function resolveSoundTitle(uri: string | null): string | null {
  if (!uri) return null;
  const matched = SYSTEM_SOUND_OPTIONS.find((opt) => opt.uri === uri);
  if (matched) return matched.title;
  if (uri === 'line://original') return 'LINE 原生通知音';
  if (uri === 'works://original') return 'LINE WORKS 原生通知音';
  return uri;
}

export function resolveAlertSoundUri(source: AppSource, prefs: UserPreferences): string | null {
  if (prefs.replaceSoundMode === ReplaceSoundMode.FOLLOW_ORIGINAL_APP) {
    if (source === AppSource.LINE) {
      return prefs.capturedLineSoundUri ?? prefs.customSystemSoundUri ?? 'system://default';
    }
    return prefs.capturedWorksSoundUri ?? prefs.customSystemSoundUri ?? 'system://default';
  }
  return prefs.customSystemSoundUri ?? 'system://default';
}

export function playNotificationSound(uri: string | null): boolean {
  try {
    const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
    if (!AudioCtx) return false;
    const ctx = new AudioCtx();
    const option = SYSTEM_SOUND_OPTIONS.find((opt) => opt.uri === uri);
    const freqs =
      uri === 'line://original'
        ? [659.25, 987.77]
        : uri === 'works://original'
          ? [554.37, 830.61]
          : (option?.frequencies ?? [587.33, 880]);

    const now = ctx.currentTime;
    freqs.forEach((freq, idx) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(freq, now + idx * 0.09);

      gain.gain.setValueAtTime(0.0001, now + idx * 0.09);
      gain.gain.exponentialRampToValueAtTime(0.14, now + idx * 0.09 + 0.02);
      gain.gain.exponentialRampToValueAtTime(0.0001, now + idx * 0.09 + 0.22);

      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now + idx * 0.09);
      osc.stop(now + idx * 0.09 + 0.24);
    });
    return true;
  } catch {
    return false;
  }
}

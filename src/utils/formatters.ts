export function formatRelativeTimestamp(timestamp: number): string {
  const msgDate = new Date(timestamp);
  const now = new Date();
  const sameDay =
    msgDate.getFullYear() === now.getFullYear() &&
    msgDate.getMonth() === now.getMonth() &&
    msgDate.getDate() === now.getDate();

  const hh = String(msgDate.getHours()).padStart(2, '0');
  const mm = String(msgDate.getMinutes()).padStart(2, '0');

  if (sameDay) {
    return `${hh}:${mm}`;
  }
  const month = String(msgDate.getMonth() + 1).padStart(2, '0');
  const day = String(msgDate.getDate()).padStart(2, '0');
  return `${month}/${day} ${hh}:${mm}`;
}

export function formatLineChatTimestamp(timestamp: number): string {
  const msgDate = new Date(timestamp);
  const now = new Date();
  const sameYear = msgDate.getFullYear() === now.getFullYear();
  const sameDay =
    sameYear &&
    msgDate.getMonth() === now.getMonth() &&
    msgDate.getDate() === now.getDate();

  if (sameDay) {
    const hh = String(msgDate.getHours()).padStart(2, '0');
    const mm = String(msgDate.getMinutes()).padStart(2, '0');
    return `${hh}:${mm}`;
  }
  const month = String(msgDate.getMonth() + 1).padStart(2, '0');
  const day = String(msgDate.getDate()).padStart(2, '0');
  if (sameYear) {
    return `${month}/${day}`;
  }
  return `${msgDate.getFullYear()}/${month}/${day}`;
}

export function formatTimeOnly(timestamp: number): string {
  const d = new Date(timestamp);
  const hh = String(d.getHours()).padStart(2, '0');
  const mm = String(d.getMinutes()).padStart(2, '0');
  return `${hh}:${mm}`;
}

export function formatDetailedTimestamp(timestamp: number): string {
  const d = new Date(timestamp);
  const month = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  const hh = String(d.getHours()).padStart(2, '0');
  const mm = String(d.getMinutes()).padStart(2, '0');
  const ss = String(d.getSeconds()).padStart(2, '0');
  return `${month}/${day} ${hh}:${mm}:${ss}`;
}

export function isSameDay(t1: number, t2: number): boolean {
  const d1 = new Date(t1);
  const d2 = new Date(t2);
  return (
    d1.getFullYear() === d2.getFullYear() &&
    d1.getMonth() === d2.getMonth() &&
    d1.getDate() === d2.getDate()
  );
}

const WEEKDAY_ZH = ['週日', '週一', '週二', '週三', '週四', '週五', '週六'];

export function formatDateDivider(timestamp: number): string {
  if (isSameDay(timestamp, Date.now())) {
    return '今天';
  }
  const d = new Date(timestamp);
  return `${d.getMonth() + 1}月${d.getDate()}日 (${WEEKDAY_ZH[d.getDay()]})`;
}

export function formatRetentionLabel(hours: number): string {
  if (hours <= 0) return '不限時 (300則)';
  if (hours < 24) return `${hours} 小時`;
  return `${Math.floor(hours / 24)} 天`;
}

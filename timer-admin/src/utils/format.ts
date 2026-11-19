/** 服务端时间形如 "yyyy-MM-dd HH:mm:ss"，替换空格以兼容 Safari 解析 */
function parseTime(input?: string | null): Date | null {
  if (!input) return null;
  const date = new Date(input.includes(" ") ? input.replace(" ", "T") : input);
  return Number.isNaN(date.getTime()) ? null : date;
}

const pad = (value: number) => String(value).padStart(2, "0");

/** 完整时间：YYYY-MM-DD HH:mm */
export function formatDateTime(input?: string | null): string {
  const date = parseTime(input);
  if (!date) return input || "";
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** 短时间：MM-DD HH:mm */
export function formatMonthDayTime(input?: string | null): string {
  const date = parseTime(input);
  if (!date) return input || "";
  return `${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** 短日期：MM-DD */
export function formatMonthDay(input?: string | null): string {
  const date = parseTime(input);
  if (!date) return input || "";
  return `${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** 相对时间：刚刚 / N 分钟前 / N 小时前 / N 天前 / 完整时间 */
export function formatRelativeTime(input?: string | null): string {
  const date = parseTime(input);
  if (!date) return input || "";
  const diff = Date.now() - date.getTime();
  if (diff < 60_000) return "刚刚";
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)} 分钟前`;
  if (diff < 86_400_000) return `${Math.floor(diff / 3_600_000)} 小时前`;
  if (diff < 7 * 86_400_000) return `${Math.floor(diff / 86_400_000)} 天前`;
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}
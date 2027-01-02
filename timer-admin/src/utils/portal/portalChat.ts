export const groupKey = (group: { groupId: number | string }) => `group:${group.groupId}`;

export function parseTimestamp(value?: string | number): number {
  if (value === undefined || value === null || value === "") return 0;
  const date =
    typeof value === "number"
      ? new Date(value)
      : new Date(String(value).replace(" ", "T"));
  return Number.isNaN(date.getTime()) ? 0 : date.getTime();
}

export function formatTime(value?: string | number): string {
  if (value === undefined || value === null || value === "") return "";
  const date =
    typeof value === "number"
      ? new Date(value)
      : new Date(String(value).replace(" ", "T"));
  if (Number.isNaN(date.getTime())) return "";
  return `${String(date.getHours()).padStart(2, "0")}:${String(date.getMinutes()).padStart(2, "0")}`;
}

export const matchesKeyword = (values: Array<string | undefined>, q: string) =>
  values.some((value) => (value || "").toLowerCase().includes(q));

export function dayLabel(ts?: number): string {
  if (!ts) return "";
  const d = new Date(ts);
  const now = new Date();
  const startOf = (x: Date) => new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime();
  const diffDays = Math.round((startOf(now) - startOf(d)) / 86400000);
  if (diffDays === 0) return "今天";
  if (diffDays === 1) return "昨天";
  return `${d.getMonth() + 1}月${d.getDate()}日`;
}

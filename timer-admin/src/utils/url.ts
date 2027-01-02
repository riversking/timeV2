export function safeHttpUrl(value?: string | null): string {
  const raw = String(value ?? "").trim();
  return /^https?:\/\//i.test(raw) ? raw : "";
}

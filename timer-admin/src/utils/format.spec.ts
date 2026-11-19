import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  formatDateTime,
  formatMonthDay,
  formatMonthDayTime,
  formatRelativeTime,
} from "./format";

describe("format utils", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date("2026-11-18T12:00:00"));
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("formats full datetime and tolerates space separator", () => {
    expect(formatDateTime("2026-11-18 09:30:00")).toBe("2026-11-18 09:30");
  });

  it("keeps original text when input is invalid", () => {
    expect(formatDateTime("not-a-date")).toBe("not-a-date");
    expect(formatMonthDayTime("")).toBe("");
  });

  it("formats short date variants", () => {
    expect(formatMonthDayTime("2026-11-18 09:30:00")).toBe("11-18 09:30");
    expect(formatMonthDay("2026-11-18 09:30:00")).toBe("11-18");
  });

  it("formats relative time buckets", () => {
    expect(formatRelativeTime("2026-11-18 11:59:40")).toBe("刚刚");
    expect(formatRelativeTime("2026-11-18 11:55:00")).toBe("5 分钟前");
    expect(formatRelativeTime("2026-11-18 10:00:00")).toBe("2 小时前");
    expect(formatRelativeTime("2026-11-15 12:00:00")).toBe("3 天前");
  });

  it("falls back to full time after a week", () => {
    expect(formatRelativeTime("2026-11-01 08:05:00")).toBe("2026-11-01 08:05");
  });
});
import { describe, expect, it } from "vitest";
import {
  dayLabel,
  hasScore,
  liveText,
  periodLabel,
  shiftDay,
  sortGames,
} from "./portalSchedule";

describe("portalSchedule utils", () => {
  it("shifts days across month boundaries", () => {
    expect(shiftDay("2026-12-31", 1)).toBe("2027-01-01");
    expect(shiftDay("2027-01-01", -1)).toBe("2026-12-31");
  });

  it("builds relative day label", () => {
    expect(dayLabel("2026-12-31", "2026-12-31")).toContain("今天");
    expect(dayLabel("bad-date", "2026-12-31")).toBe("bad-date");
  });

  it("formats periods and live status", () => {
    expect(periodLabel(1)).toBe("第1节");
    expect(periodLabel(5)).toBe("加时");
    expect(periodLabel(6)).toBe("加时2");
    expect(liveText({ status: "InProgress", statusDetail: "Halftime" })).toBe("中场休息");
    expect(hasScore({ isClosed: true })).toBe(true);
    expect(hasScore({ status: "Scheduled" })).toBe(false);
  });

  it("sorts games by day, time and id", () => {
    const sorted = sortGames([
      { day: "2026-12-31", dateTime: "2026-12-31 10:00", id: 2 },
      { day: "2026-12-30", dateTime: "2026-12-30 10:00", id: 9 },
      { day: "2026-12-31", dateTime: "2026-12-31 09:00", id: 3 },
    ]);
    expect(sorted.map((g) => g.id)).toEqual([9, 3, 2]);
  });
});

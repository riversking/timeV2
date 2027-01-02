import { describe, expect, it } from "vitest";
import { groupKey, matchesKeyword, parseTimestamp, dayLabel } from "./portalChat";
import { dailyValueOf, formatStatValue, rankClass, streakClass, formatMargin } from "./portalRankings";
import { conferenceLabel, heightText, positionLabel, statValue } from "./portalTeamDetail";
import { chartColor, chartPct, formatChartValue } from "./aiChart";

describe("portalChat", () => {
  it("builds group key and keyword match", () => {
    expect(groupKey({ groupId: 3 })).toBe("group:3");
    expect(matchesKeyword(["LeBron", undefined], "bron")).toBe(true);
    expect(matchesKeyword(["LeBron"], "curry")).toBe(false);
  });

  it("parses timestamps and labels days", () => {
    expect(parseTimestamp("")).toBe(0);
    expect(parseTimestamp("not-a-date")).toBe(0);
    expect(parseTimestamp(0)).toBe(0);
    expect(dayLabel(0)).toBe("");
    const now = Date.now();
    expect(["今天", "昨天"]).toContain(dayLabel(now));
  });
});

describe("portalRankings", () => {
  it("formats stat values by mode and type", () => {
    expect(formatStatValue(52.345, true, false)).toBe("52.3%");
    expect(formatStatValue(12.345, false, false)).toBe("12.3");
    expect(formatStatValue(12.6, false, true)).toBe("13");
    expect(formatMargin(5)).toBe("+5");
    expect(rankClass(1)).toBe("gold");
    expect(streakClass("W3")).toBe("streak-win");
    expect(streakClass("L2")).toBe("streak-loss");
  });

  it("selects daily stat value", () => {
    const row = { points: 30, rebounds: 8, assists: 6, fieldGoalPercentage: 60 };
    expect(dailyValueOf(row, "points")).toBe(30);
    expect(dailyValueOf(row, "rebounds")).toBe(8);
    expect(dailyValueOf(row, "fieldGoalPercentage")).toBe(60);
  });
});

describe("portalTeamDetail", () => {
  it("formats team labels and heights", () => {
    expect(conferenceLabel("Eastern")).toBe("东部");
    expect(positionLabel("PG")).toBe("控球后卫");
    expect(heightText(198)).toBe(`6'6"`);
    expect(statValue({ percentage: true, value: 45.67 }, "avg")).toBe("45.7%");
    expect(statValue({ percentage: false, value: 20.1, total: 120 }, "total")).toBe("120");
  });
});

describe("aiChart", () => {
  it("normalizes chart values and colors", () => {
    const chart = { type: "bar", categories: ["a"], series: [{ name: "s", data: [50] }] };
    expect(chartPct(chart, 0, 25)).toBe(50);
    expect(formatChartValue(12.34)).toBe("12.3");
    expect(chartColor(4)).toBe(chartColor(0));
  });
});

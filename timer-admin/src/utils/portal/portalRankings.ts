import type { RankingRow } from "@/types/portal/portalSports";
export const formatMargin = (value?: number) => {
  const margin = value || 0;
  return margin > 0 ? `+${margin}` : `${margin}`;
};

export const statsOf = (row: RankingRow) => ({
  points: row.points || 0,
  rebounds: row.rebounds || 0,
  assists: row.assists || 0,
  steals: row.steals || 0,
  blocks: row.blocks || 0,
  threePointers: row.threePointers || 0,
  fieldGoalPercentage: row.fieldGoalPercentage || 0,
});

export const dailyValueOf = (row: RankingRow, statType: string) => {
  const stats = statsOf(row);
  switch (statType) {
    case "rebounds":
      return stats.rebounds;
    case "assists":
      return stats.assists;
    case "steals":
      return stats.steals;
    case "blocks":
      return stats.blocks;
    case "threePointers":
      return stats.threePointers;
    case "fieldGoalPercentage":
      return stats.fieldGoalPercentage;
    default:
      return stats.points;
  }
};

export const formatStatValue = (value: number | undefined, isPercentage: boolean, isDaily: boolean) => {
  if (isPercentage) return `${(value || 0).toFixed(1)}%`;
  return isDaily ? `${Math.round(value || 0)}` : (value || 0).toFixed(1);
};

export const dailyStatsOf = (row: RankingRow) => {
  const stats = statsOf(row);
  return [
    { label: "得分", value: stats.points },
    { label: "篮板", value: stats.rebounds },
    { label: "助攻", value: stats.assists },
    { label: "抢断", value: stats.steals },
    { label: "盖帽", value: stats.blocks },
    { label: "三分", value: stats.threePointers },
    { label: "命中率", value: `${stats.fieldGoalPercentage.toFixed(1)}%` },
  ];
};

export const playerExtraText = (row: RankingRow, isDaily: boolean) =>
  isDaily ? `${row.rebounds || 0} 板 / ${row.assists || 0} 助` : `${row.games || 0} 场`;

export const teamExtraText = (row: RankingRow, isDaily: boolean) =>
  isDaily ? formatMargin(row.margin || 0) : `${row.games || 0} 场`;

export const rankClass = (rank: number) => {
  if (rank === 1) return "gold";
  if (rank === 2) return "silver";
  if (rank === 3) return "bronze";
  return "";
};

export const formatPct = (pct?: number) => `${((pct || 0) * 100).toFixed(1)}%`;

export const formatGamesBack = (gb?: number) => (!gb ? "-" : gb.toFixed(1));

export const streakClass = (streak?: string) => {
  if (!streak) return "";
  if (streak.startsWith("W")) return "streak-win";
  if (streak.startsWith("L")) return "streak-loss";
  return "";
};

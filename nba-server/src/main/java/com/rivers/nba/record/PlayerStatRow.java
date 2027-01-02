package com.rivers.nba.record;

/**
 * 球员统计统一中间行：库内实体与 ESPN 数据均映射为此结构后计算榜单
 */
public record PlayerStatRow(long playerId, String name, String team, String position, int games,
                     double points, double rebounds, double assists, double steals,
                     double blockedShots, double threePointersMade, double fieldGoalsMade,
                     double fieldGoalsAttempted) {
}

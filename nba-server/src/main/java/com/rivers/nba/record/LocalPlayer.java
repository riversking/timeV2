package com.rivers.nba.record;

/**
 * 库内球员映射结果（photoUrl 仅用于优先选取有 NBA 官方头像的记录）
 */
public record LocalPlayer(long playerId, String position, String photoUrl) {
}

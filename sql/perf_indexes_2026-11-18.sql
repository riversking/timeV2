-- 2026-11-18 高频列表查询索引补齐
-- 执行前确认对应索引不存在；建议低峰期执行

-- 动态列表：team_id + status + 按 id 倒序分页
ALTER TABLE timer_moment.moment
    ADD KEY idx_team_status_id (team_id, status, id);

-- 比赛：按 game_id 查单场/更新比分；球队战绩按赛季聚合
ALTER TABLE timer_nba.game
    ADD KEY idx_game_id (game_id),
    ADD KEY idx_season_type_closed (season, season_type, is_closed);

-- 聊天历史：私聊双向 UNION ALL + 群聊游标分页（含 message_type，避免回表后过滤与 filesort）
-- 复合索引已覆盖单列前缀，删除旧单列索引减少写放大
ALTER TABLE timer_admin.timer_message
    DROP INDEX idx_from_user,
    DROP INDEX idx_to_user,
    DROP INDEX idx_group,
    ADD KEY idx_from_to_type_id (from_user_id, to_user_id, message_type, id),
    ADD KEY idx_to_from_type_id (to_user_id, from_user_id, message_type, id),
    ADD KEY idx_group_type_id (group_id, message_type, id);
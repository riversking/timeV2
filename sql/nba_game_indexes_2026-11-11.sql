-- 2026-11-11 已应用到本地 timer_nba / timer_batch
-- 每个环境执行一次；执行前确认没有 active 重复 game_id / 重复 task(task_name, server_name)

-- 1) 只约束有效比赛行的 game_id 唯一，软删除历史行保持可重复
ALTER TABLE timer_nba.game
    ADD COLUMN game_id_active INT
        GENERATED ALWAYS AS (IF(is_deleted = 0, game_id, NULL)) STORED,
    ADD UNIQUE KEY uk_game_id_active (game_id_active);

-- 2) 日期范围查询索引：day 范围 + 完场标记 + 逻辑删除
ALTER TABLE timer_nba.game
    ADD KEY idx_day_closed_deleted (day, is_closed, is_deleted);

-- 3) 防止同一任务在同一服务重复注册
ALTER TABLE timer_batch.task_info
    ADD UNIQUE KEY uk_task_server (task_name, server_name);
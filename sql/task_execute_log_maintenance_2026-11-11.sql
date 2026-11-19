-- 2026-11-11 已应用到本地 timer_batch
-- 每个环境执行一次；执行前确认 event_scheduler = ON

-- 日志查询联合索引：任务/状态/服务 + 时间范围
ALTER TABLE timer_batch.task_execute_log
    ADD KEY idx_task_time (task_name, create_time),
    ADD KEY idx_status_time (status, create_time),
    ADD KEY idx_server_time (server_name, create_time);

-- 联合索引已覆盖单列前缀，删除冗余单列索引；idx_create_time 保留用于全局最近日志
ALTER TABLE timer_batch.task_execute_log
    DROP INDEX idx_task_name,
    DROP INDEX idx_status,
    DROP INDEX idx_server_name;

-- 保留 30 天，每小时分批删除，避免单次大事务锁表
CREATE EVENT IF NOT EXISTS timer_batch.ev_task_execute_log_cleanup
ON SCHEDULE EVERY 1 HOUR STARTS CURRENT_TIMESTAMP + INTERVAL 1 HOUR
DO
  DELETE FROM timer_batch.task_execute_log
  WHERE create_time < NOW() - INTERVAL 30 DAY
  LIMIT 5000;
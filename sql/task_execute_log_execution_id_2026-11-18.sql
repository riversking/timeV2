-- 2026-11-18 task_execute_log 增加执行实例ID：调度端落 RUNNING，执行端完成后回调更新真实结果
-- 每个环境执行一次（执行前确认列不存在；本脚本可重复执行时会报错，属预期）

ALTER TABLE timer_batch.task_execute_log
    ADD COLUMN execution_id VARCHAR(64) DEFAULT NULL COMMENT '执行实例ID（执行端回报结果用）' AFTER id,
    ADD INDEX idx_execution_id (execution_id);
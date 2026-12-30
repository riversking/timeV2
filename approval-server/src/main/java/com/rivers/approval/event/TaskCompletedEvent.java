package com.rivers.approval.event;

/**
 * 任务完成事件。
 * <p>
 * advanceNode = true  — 节点可推进（单人模式 / 或签 / 会签已集齐 / 串签最后一人），
 *                       引擎标记节点完成并继续流转；
 * advanceNode = false — 仅办理记录（会签/串签尚未集齐），引擎不推进节点，
 *                       审计队列仍会落库本次办理历史。
 */
public record TaskCompletedEvent(
        FlowEventMetadata metadata,
        Long taskId,
        String taskNo,
        Long nodeInstanceId,
        String taskName,
        String result,
        String comment,
        String completedBy,
        boolean advanceNode
) implements FlowEvent {

    public static TaskCompletedEvent of(FlowEventMetadata meta, TaskIdentity task, TaskOutcome outcome) {
        return new TaskCompletedEvent(meta.withEventType("TASK_COMPLETED"),
                task.taskId(), task.taskNo(), task.nodeInstanceId(), task.taskName(),
                outcome.result(), outcome.comment(), outcome.completedBy(), outcome.advanceNode());
    }
}
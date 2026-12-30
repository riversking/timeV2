package com.rivers.approval.event;

import java.util.List;

/**
 * USER_TASK 节点到达时创建任务后发布。
 */
public record TaskCreatedEvent(
        FlowEventMetadata metadata,
        Long taskId,
        String taskNo,
        Long nodeInstanceId,
        String taskName,
        String assignee,
        List<String> candidateUsers
) implements FlowEvent {

    public static TaskCreatedEvent of(FlowEventMetadata meta, TaskIdentity task,
                                      String assignee, List<String> candidateUsers) {
        return new TaskCreatedEvent(meta.withEventType("TASK_CREATED"),
                task.taskId(), task.taskNo(), task.nodeInstanceId(), task.taskName(),
                assignee, candidateUsers);
    }
}

package com.rivers.approval.event;

/**
 * 任务标识信息（事件工厂参数对象）
 */
public record TaskIdentity(Long taskId, String taskNo, Long nodeInstanceId, String taskName) {
}

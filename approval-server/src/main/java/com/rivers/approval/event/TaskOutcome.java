package com.rivers.approval.event;

/**
 * 任务办理结果（事件工厂参数对象）
 */
public record TaskOutcome(String result, String comment, String completedBy, boolean advanceNode) {
}

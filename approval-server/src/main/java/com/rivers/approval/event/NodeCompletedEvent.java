package com.rivers.approval.event;

import java.util.Map;

/**
 * 节点完成事件。
 * 引擎订阅此事件以推进到后续节点。
 * 排他网关目标节点ID，非网关节点为 null
 */
public record NodeCompletedEvent(
        FlowEventMetadata metadata,
        Long nodeInstanceId,
        String nodeId,
        String nodeName,
        String nodeType,
        Map<String, Object> outputVariables,
        String targetNodeId
) implements FlowEvent {

    public static NodeCompletedEvent of(FlowEventMetadata meta, NodeIdentity node,
                                        Map<String, Object> outputVariables, String targetNodeId) {
        return new NodeCompletedEvent(meta.withEventType("NODE_COMPLETED"),
                node.nodeInstanceId(), node.nodeId(), node.nodeName(), node.nodeType(),
                outputVariables, targetNodeId);
    }
}

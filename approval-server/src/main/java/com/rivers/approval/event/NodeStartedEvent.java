package com.rivers.approval.event;

import java.util.Map;

/**
 * 节点开始执行事件。
 * START / END / USER_TASK / EXCLUSIVE_GATEWAY / PARALLEL_GATEWAY
 *
 */
public record NodeStartedEvent(
        FlowEventMetadata metadata,
        Long nodeInstanceId,
        String nodeId,
        String nodeName,
        String nodeType,
        Map<String, Object> inputVariables
) implements FlowEvent {

    public static NodeStartedEvent of(FlowEventMetadata meta, NodeIdentity node,
                                      Map<String, Object> inputVariables) {
        return new NodeStartedEvent(meta.withEventType("NODE_STARTED"),
                node.nodeInstanceId(), node.nodeId(), node.nodeName(), node.nodeType(),
                inputVariables);
    }
}

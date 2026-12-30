package com.rivers.approval.event;

/**
 * 节点实例标识信息（事件工厂参数对象）
 */
public record NodeIdentity(Long nodeInstanceId, String nodeId, String nodeName, String nodeType) {
}

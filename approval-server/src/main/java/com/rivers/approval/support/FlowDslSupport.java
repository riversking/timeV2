package com.rivers.approval.support;

import com.rivers.approval.event.NodeCompletedEvent;
import com.rivers.approval.event.TaskCompletedEvent;
import com.rivers.approval.model.EdgeDef;
import com.rivers.approval.model.NodeDef;
import com.rivers.approval.model.ProcessDefinition;
import org.jspecify.annotations.NonNull;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.MismatchedInputException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FlowDslSupport {

    private static final String PARALLEL_GATEWAY = "PARALLEL_GATEWAY";

    private FlowDslSupport() {
    }

    public static @NonNull List<EdgeDef> getEdgeDefs(NodeCompletedEvent event, ProcessDefinition definition) {
        var allEdges = definition.edgesFrom(event.nodeId());
        // 排他网关：只走 targetNodeId 指定的边
        return event.targetNodeId() != null
                ? allEdges.stream()
                .filter(e -> e.target().equals(event.targetNodeId()))
                .toList()
                : allEdges;
    }

    /**
     * 退回重审模式判定：节点 config.returnMode=REWORK 且本次结果为 RETURNED。
     * REJECTED 始终终止实例（一票否决不参与重审）。
     */
    public static boolean isReworkReturn(Map<String, Object> config, TaskCompletedEvent event) {
        return "RETURNED".equals(event.result())
                && "REWORK".equalsIgnoreCase(String.valueOf(
                        config.getOrDefault("returnMode", "TERMINATE")));
    }

    /**
     * 拒绝 / 退回为终态结果：流程不再推进，实例直接 COMPLETED。
     */
    public static boolean isFinalNegative(String result) {
        return "REJECTED".equals(result) || "RETURNED".equals(result);
    }

    public static @NonNull Map<String, Object> getOutPut(TaskCompletedEvent event) {
        return Map.of(
                "approvalResult", event.result() != null ? event.result() : "",
                "approvalComment", event.comment() != null ? event.comment() : "",
                "approvedBy", event.completedBy() != null ? event.completedBy() : "");
    }

    public static boolean isJoinGateway(ProcessDefinition definition, NodeDef node) {
        return PARALLEL_GATEWAY.equals(node.type())
                && incomingCount(definition, node.id()) >= 2;
    }

    public static int incomingCount(ProcessDefinition definition, String nodeId) {
        return (int) definition.edges().stream()
                .filter(edge -> nodeId.equals(edge.target()))
                .count();
    }

    public static ProcessDefinition parseDefinition(ObjectMapper objectMapper, String json) {
        return objectMapper.readValue(json, ProcessDefinition.class);
    }

    public static Map<String, Object> parseVariables(ObjectMapper objectMapper, String json) {
        if (json == null || json.isBlank() || "null".equalsIgnoreCase(json)) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json,
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
        } catch (MismatchedInputException _) {
            // 存量数据双重编码兼容：外层是 JSON 字符串，内层才是对象
            String inner = objectMapper.readValue(json, String.class);
            if (inner == null || inner.isBlank() || "null".equalsIgnoreCase(inner)) {
                return new LinkedHashMap<>();
            }
            return objectMapper.readValue(inner,
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
        }
    }

    public static Map<String, Object> mergeVariables(Map<String, Object> base,
                                                     Map<String, Object> overrides) {
        if (overrides.isEmpty()) {
            return base;
        }
        var merged = new LinkedHashMap<>(base);
        merged.putAll(overrides);
        return merged;
    }

    public static List<String> parseStringList(ObjectMapper objectMapper, String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        return objectMapper.readValue(json, new TypeReference<>() {
        });
    }

    public static String toJson(ObjectMapper objectMapper, Object obj) {
        if (obj == null) {
            return "";
        }
        return objectMapper.writeValueAsString(obj);
    }
}

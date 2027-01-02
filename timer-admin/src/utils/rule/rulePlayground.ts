export function validateSampleJson(): string {
  return JSON.stringify(
    {
      key: "leave_gw_demo",
      name: "请假流程-网关规则演示",
      nodes: [
        { id: "start", type: "START", name: "开始" },
        {
          id: "gw",
          type: "EXCLUSIVE_GATEWAY",
          name: "金额路由",
          config: {
            rules: [
              {
                condition: "#amount >= 500",
                targetNodeId: "big",
                priority: 10,
                outputMapping: { level: "BIG" },
              },
              { condition: "#amount > 0", targetNodeId: "small", priority: 1 },
            ],
          },
        },
        {
          id: "big",
          type: "USER_TASK",
          name: "大额审批",
          config: { candidateUsers: ["userD"], taskMode: "ANY_ONE" },
        },
        {
          id: "small",
          type: "USER_TASK",
          name: "小额审批",
          config: { candidateUsers: ["userE"], taskMode: "ANY_ONE" },
        },
        { id: "end", type: "END", name: "结束" },
      ],
      edges: [
        { id: "e1", source: "start", target: "gw" },
        { id: "e2", source: "gw", target: "big" },
        { id: "e3", source: "gw", target: "small", conditionExpression: "#amount > 0" },
        { id: "e4", source: "big", target: "end" },
        { id: "e5", source: "small", target: "end" },
      ],
    },
    null,
    2,
  );
}

export function assigneeSample() {
  return {
    expr: "$startUser,$leader,${deptManager}",
    initiator: "userA",
    variablesJson: JSON.stringify(
      { leaderChain: ["m1", "m2"], deptManager: "userB" },
      null,
      2,
    ),
  };
}

export function gatewaySample() {
  return {
    nodeId: "gw",
    rules: [
      {
        condition: "#amount >= 500",
        targetNodeId: "big",
        priority: 10,
        outputMappingJson: '{"level":"BIG"}',
      },
      {
        condition: "#amount > 0",
        targetNodeId: "small",
        priority: 1,
        outputMappingJson: "",
      },
    ],
    edges: [
      { target: "big", conditionExpression: "#amount >= 500" },
      { target: "small", conditionExpression: "#amount > 0" },
      { target: "small", conditionExpression: "" },
    ],
    variablesJson: JSON.stringify({ amount: 600 }, null, 2),
  };
}

export const hitSourceText = (source: string) => {
  const map: Record<string, string> = {
    EMBEDDED_RULE: "内嵌规则命中",
    EDGE_CONDITION: "边条件命中",
    DEFAULT_EDGE: "默认边兜底",
  };
  return map[source] || source;
};

export const hitSourceType = (source: string): "success" | "primary" | "info" => {
  const map: Record<string, "success" | "primary" | "info"> = {
    EMBEDDED_RULE: "success",
    EDGE_CONDITION: "primary",
    DEFAULT_EDGE: "info",
  };
  return map[source] || "info";
};

export const prettyJson = (raw: string) => {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
};

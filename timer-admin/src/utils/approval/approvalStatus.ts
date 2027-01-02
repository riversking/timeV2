export type ApprovalTagType = "primary" | "success" | "warning" | "info" | "danger";

const instanceStatusLabels: Record<string, string> = {
  RUNNING: "运行中",
  COMPLETED: "已完成",
  TERMINATED: "已终止",
  FAILED: "失败",
};

export const instanceStatusText = (status: string) =>
  instanceStatusLabels[status] || status;

export const instanceStatusType = (status: string): ApprovalTagType =>
  ({ RUNNING: "primary", COMPLETED: "success", TERMINATED: "info", FAILED: "danger" } as Record<string, ApprovalTagType>)[status] || "info";

const approvalResultLabels: Record<string, string> = {
  APPROVED: "通过",
  REJECTED: "拒绝",
  RETURNED: "退回",
  CANCELLED: "取消",
};

export const approvalResultText = (result: string) =>
  approvalResultLabels[result] || result;

export const approvalResultType = (result: string): ApprovalTagType =>
  ({ APPROVED: "success", REJECTED: "danger", RETURNED: "warning", CANCELLED: "info" } as Record<string, ApprovalTagType>)[result] || "info";

const taskStatusLabels: Record<string, string> = {
  PENDING: "待处理",
  CLAIMED: "已认领",
  WAITING: "等待中",
  COMPLETED: "已完成",
  TRANSFERRED: "已转交",
  CANCELLED: "已取消",
};

export const taskStatusText = (status: string) =>
  taskStatusLabels[status] || status;

export const taskStatusType = (status: string): ApprovalTagType =>
  ({ PENDING: "warning", CLAIMED: "primary", WAITING: "info", COMPLETED: "success", TRANSFERRED: "info", CANCELLED: "info" } as Record<string, ApprovalTagType>)[status] || "info";

const trackStatusLabels: Record<string, string> = {
  STARTED: "已发起",
  CLAIM: "已认领",
  PENDING: "待处理",
  TRANSFERRED: "已转交",
  APPROVED: "已通过",
  REJECTED: "已拒绝",
  RETURNED: "已退回",
  CANCELLED: "已取消",
};

export const trackStatusText = (status: string) =>
  trackStatusLabels[status] || status;

export const trackItemType = (status: string): ApprovalTagType =>
  ({ STARTED: "primary", CLAIM: "info", PENDING: "warning", TRANSFERRED: "info", APPROVED: "success", REJECTED: "danger", RETURNED: "danger", CANCELLED: "info" } as Record<string, ApprovalTagType>)[status] || "info";

export const riskTagType = (risk: string): ApprovalTagType =>
  risk === "HIGH" ? "danger" : risk === "MEDIUM" ? "warning" : "success";

export const riskText = (risk: string) =>
  risk === "HIGH" ? "高风险" : risk === "MEDIUM" ? "中风险" : risk === "LOW" ? "低风险" : "-";

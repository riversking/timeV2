import http from "@/services/http";

const API_PREFIX = "/api/approval-server/flow/review";

export interface ReviewTask {
  taskNo: string;
  instanceId: number;
  title: string;
  businessKey: string;
  status: "PENDING" | "CLAIMED";
  assignee: string;
  createTime: string;
  momentId: number;
  authorName: string;
  contentPreview: string;
  images: string[];
  riskLevel: "LOW" | "MEDIUM" | "HIGH" | "";
}

export interface ReviewPageReq {
  currentPage: number;
  pageSize: number;
  keyword?: string;
  riskLevel?: string;
  scope: "MINE" | "ALL";
}

export interface BatchFailure {
  taskNo: string;
  code: string;
  message: string;
}

export interface BatchReviewRes {
  success: string[];
  failures: BatchFailure[];
}

/** 待审核动态分页（含动态预览，操作人由网关注入） */
export function getReviewPage(data: ReviewPageReq) {
  return http.post(`${API_PREFIX}/page`, data).then((res: any) => res.data);
}

/** 批量认领 */
export function batchClaimReview(data: { taskNos: string[] }) {
  return http.post(`${API_PREFIX}/claim`, data).then((res: any) => res.data);
}

/** 批量通过 */
export function batchApproveReview(data: { taskNos: string[]; comment?: string }) {
  return http.post(`${API_PREFIX}/approve`, data).then((res: any) => res.data);
}

/** 批量驳回（原因必填） */
export function batchRejectReview(data: { taskNos: string[]; comment: string }) {
  return http.post(`${API_PREFIX}/reject`, data).then((res: any) => res.data);
}
package com.rivers.approval.review;

/**
 * 审核中心分页请求：scope=MINE/ALL，操作人取自网关注入的 X-User-Id
 */
public record ReviewPageReq(int currentPage, int pageSize, String keyword,
                            String riskLevel, String scope) {
}
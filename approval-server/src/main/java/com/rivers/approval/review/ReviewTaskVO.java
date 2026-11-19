package com.rivers.approval.review;

import java.util.List;

public record ReviewTaskVO(String taskNo, Long instanceId, String title, String businessKey,
                           String status, String assignee, String createTime, Long momentId,
                           String authorName, String contentPreview, List<String> images,
                           String riskLevel) {
}
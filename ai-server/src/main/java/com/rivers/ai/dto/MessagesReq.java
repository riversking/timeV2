package com.rivers.ai.dto;

public record MessagesReq(Long conversationId, Integer currentPage, Integer pageSize) {
}
package com.rivers.ai.dto;

public record MessageVO(Long id, String role, String content, Integer status, String createTime) {
}
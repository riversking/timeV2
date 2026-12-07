package com.rivers.ai.dto;

import java.util.List;

public record ConversationPageRes(List<ConversationVO> list, long total) {
}
package com.rivers.ai.dto;

import java.util.List;

public record MessagePageRes(List<MessageVO> list, long total) {
}
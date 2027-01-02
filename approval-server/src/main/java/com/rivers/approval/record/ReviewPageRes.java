package com.rivers.approval.record;

import java.util.List;

public record ReviewPageRes(List<ReviewTaskVO> records, long total) {
}
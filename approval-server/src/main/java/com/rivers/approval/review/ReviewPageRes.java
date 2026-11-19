package com.rivers.approval.review;

import java.util.List;

public record ReviewPageRes(List<ReviewTaskVO> records, long total) {
}
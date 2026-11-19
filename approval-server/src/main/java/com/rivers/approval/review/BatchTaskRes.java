package com.rivers.approval.review;

import java.util.List;

public record BatchTaskRes(List<String> success, List<BatchFailure> failures) {
}
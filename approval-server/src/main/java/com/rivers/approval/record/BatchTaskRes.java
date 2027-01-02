package com.rivers.approval.record;

import java.util.List;

public record BatchTaskRes(List<String> success, List<BatchFailure> failures) {
}
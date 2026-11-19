package com.rivers.approval.review;

import java.util.List;

public record BatchTaskReq(List<String> taskNos, String comment) {
}
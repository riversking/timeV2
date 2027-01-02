package com.rivers.approval.record;

import java.util.List;

public record BatchTaskReq(List<String> taskNos, String comment) {
}
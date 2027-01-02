package com.rivers.approval.service.impl;

import com.rivers.approval.repository.ReviewTaskRepository;

import com.rivers.approval.record.ReviewTaskVO;

import com.rivers.approval.record.ReviewPageRes;

import com.rivers.approval.record.ReviewPageReq;

import com.rivers.approval.record.BatchTaskRes;

import com.rivers.approval.record.BatchTaskReq;

import com.rivers.approval.record.BatchFailure;

import com.rivers.approval.service.ITaskService;
import com.rivers.core.vo.ResultVO;
import com.rivers.proto.ClaimTaskReq;
import com.rivers.proto.LoginUser;
import com.rivers.proto.TaskActionReq;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * <p>
 * 审核中心：待审分页与批量认领/通过/驳回。
 * 批量动作逐条独立处理，返回部分成功结果，不包大事务。
 * </p>
 *
 * @author rivers
 * @since 2026-11-17
 */
@Service
@Slf4j
public class ReviewCenterService {

    private static final int MAX_BATCH = 50;
    private static final int CONCURRENCY = 4;
    private static final int PAGE_SIZE_LIMIT = 50;
    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ReviewTaskRepository reviewTaskRepository;
    private final ITaskService taskService;
    private final ObjectMapper objectMapper;
    private final Duration actionTimeout;

    public ReviewCenterService(ReviewTaskRepository reviewTaskRepository,
                               ITaskService taskService, ObjectMapper objectMapper,
                               @Value("${approval.review.action-timeout-ms:10000}")
                               long actionTimeoutMs) {
        this.reviewTaskRepository = reviewTaskRepository;
        this.taskService = taskService;
        this.objectMapper = objectMapper;
        this.actionTimeout = Duration.ofMillis(actionTimeoutMs);
    }

    public Mono<ReviewPageRes> page(ReviewPageReq req, String userId, String definitionKey) {
        int page = Math.max(1, req.currentPage());
        int size = Math.min(Math.max(1, req.pageSize()), PAGE_SIZE_LIMIT);
        long offset = (long) (page - 1) * size;
        String scope = StringUtils.defaultIfBlank(req.scope(), "MINE").toUpperCase();
        String assignee = "ALL".equals(scope) ? "" : userId;
        String keyword = StringUtils.defaultString(req.keyword()).trim();
        String riskLevel = StringUtils.defaultString(req.riskLevel()).trim();
        return Mono.zip(
                        reviewTaskRepository.page(new ReviewTaskRepository.ReviewTaskQuery(
                                        definitionKey, assignee, keyword, riskLevel, size, offset))
                                .map(this::toVO)
                                .collectList(),
                        reviewTaskRepository.count(definitionKey, assignee, keyword, riskLevel))
                .map(tuple -> new ReviewPageRes(tuple.getT1(), tuple.getT2()));
    }

    private record BatchActor(String userId, String userName, String definitionKey) {
    }

    public Mono<BatchTaskRes> batchClaim(BatchTaskReq req, String userId, String userName,
                                         String definitionKey) {
        return execute("claim", req, new BatchActor(userId, userName, definitionKey));
    }

    public Mono<BatchTaskRes> batchApprove(BatchTaskReq req, String userId, String userName,
                                           String definitionKey) {
        return execute("approve", req, new BatchActor(userId, userName, definitionKey));
    }

    public Mono<BatchTaskRes> batchReject(BatchTaskReq req, String userId, String userName,
                                          String definitionKey) {
        return execute("reject", req, new BatchActor(userId, userName, definitionKey));
    }

    private Mono<BatchTaskRes> execute(String action, BatchTaskReq req, BatchActor actor) {
        String userId = actor.userId();
        String userName = actor.userName();
        String definitionKey = actor.definitionKey();
        List<String> rawTaskNos = req.taskNos() == null ? List.of() : req.taskNos();
        if (rawTaskNos.size() > MAX_BATCH) {
            List<BatchFailure> failures = rawTaskNos.stream()
                    .map(no -> new BatchFailure(no, "BATCH_TOO_LARGE",
                            "单批最多处理 " + MAX_BATCH + " 条"))
                    .toList();
            return Mono.just(new BatchTaskRes(List.of(), failures));
        }
        List<String> taskNos = rawTaskNos.stream()
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        if (taskNos.isEmpty()) {
            return Mono.just(new BatchTaskRes(List.of(), List.of()));
        }
        LoginUser loginUser = buildLoginUser(userId, userName);
        return reviewTaskRepository.filterAllowed(taskNos, definitionKey)
                .collectList()
                .flatMap(allowed -> {
                    List<BatchFailure> forbidden = taskNos.stream()
                            .filter(no -> !allowed.contains(no))
                            .map(no -> new BatchFailure(no, "FORBIDDEN", "任务不属于动态审核流程"))
                            .toList();
                    return Flux.fromIterable(taskNos)
                            .filter(allowed::contains)
                            .flatMapSequential(no -> actionOne(action, no, req.comment(), loginUser),
                                    CONCURRENCY)
                            .collectList()
                            .map(items -> new BatchTaskRes(
                                    items.stream().filter(BatchItem::success)
                                            .map(BatchItem::taskNo).toList(),
                                    Stream.concat(
                                            forbidden.stream(),
                                            items.stream().filter(item -> !item.success())
                                                    .map(item -> new BatchFailure(
                                                            item.taskNo(), item.code(), item.message())))
                                            .toList()));
                });
    }

    private Mono<BatchItem> actionOne(String action, String taskNo, String comment,
                                      LoginUser loginUser) {
        Mono<ResultVO<?>> call = switch (action) {
            case "claim" -> taskService.claim(ClaimTaskReq.newBuilder()
                            .setTaskNo(taskNo)
                            .setLoginUser(loginUser)
                            .build())
                    .map(result -> (ResultVO<?>) result);
            case "approve" -> taskService.approve(TaskActionReq.newBuilder()
                            .setTaskNo(taskNo)
                            .setComment(StringUtils.defaultString(comment))
                            .setLoginUser(loginUser)
                            .build())
                    .map(result -> (ResultVO<?>) result);
            default -> taskService.reject(TaskActionReq.newBuilder()
                            .setTaskNo(taskNo)
                            .setComment(StringUtils.defaultString(comment))
                            .setLoginUser(loginUser)
                            .build())
                    .map(result -> (ResultVO<?>) result);
        };
        return call.timeout(actionTimeout)
                .map(result -> Integer.valueOf(200).equals(result.getCode())
                        ? BatchItem.success(taskNo)
                        : BatchItem.failure(taskNo, "BIZ_" + result.getCode(),
                                StringUtils.defaultString(result.getMessage())))
                .onErrorResume(TimeoutException.class, e -> {
                    log.warn("[ReviewCenter] 批量处理超时 taskNo={}, action={}, timeout={}ms",
                            taskNo, action, actionTimeout.toMillis());
                    return Mono.just(BatchItem.failure(taskNo, "TIMEOUT", "处理超时"));
                })
                .onErrorResume(e -> {
                    log.warn("[ReviewCenter] 批量处理失败 taskNo={}, action={}", taskNo, action, e);
                    return Mono.just(BatchItem.failure(taskNo, "SYSTEM_ERROR", "处理失败"));
                });
    }

    private ReviewTaskVO toVO(ReviewTaskRepository.ReviewTaskRow row) {
        Map<String, Object> variables = parseVariables(row.variables());
        List<String> images = new ArrayList<>();
        Object imageValue = variables.get("images");
        if (imageValue instanceof List<?> list) {
            for (Object item : list) {
                if (images.size() >= 3) {
                    break;
                }
                if (item != null) {
                    images.add(String.valueOf(item));
                }
            }
        }
        long momentId = variables.get("momentId") instanceof Number number ? number.longValue() : 0L;
        return new ReviewTaskVO(
                row.taskNo(),
                row.instanceId(),
                StringUtils.defaultString(row.title()),
                StringUtils.defaultString(row.businessKey()),
                row.status(),
                StringUtils.defaultString(row.assignee()),
                row.createTime() == null ? "" : row.createTime().format(TIME_FORMATTER),
                momentId,
                StringUtils.defaultString(text(variables.get("authorName"))),
                StringUtils.abbreviate(text(variables.get("contentPreview")), 120),
                images,
                StringUtils.defaultString(text(variables.get("riskLevel"))));
    }

    private Map<String, Object> parseVariables(String json) {
        if (StringUtils.isBlank(json)) {
            return Map.of();
        }
        return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
        });
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private LoginUser buildLoginUser(String userId, String userName) {
        return LoginUser.newBuilder()
                .setUserId(userId)
                .setUsername(StringUtils.defaultIfBlank(userName, userId))
                .build();
    }

    private record BatchItem(boolean success, String taskNo, String code, String message) {

        static BatchItem success(String taskNo) {
            return new BatchItem(true, taskNo, "", "");
        }

        static BatchItem failure(String taskNo, String code, String message) {
            return new BatchItem(false, taskNo, code, message);
        }
    }
}
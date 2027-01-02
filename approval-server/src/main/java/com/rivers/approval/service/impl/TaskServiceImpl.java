package com.rivers.approval.service.impl;

import com.rivers.approval.engine.NextNodeProbe;
import com.rivers.approval.entity.FlowTask;
import com.rivers.approval.entity.FlowTrack;
import com.rivers.approval.event.FlowEventBus;
import com.rivers.approval.event.FlowEventMetadata;
import com.rivers.approval.event.TaskCompletedEvent;
import com.rivers.approval.repository.FlowTaskDoneRepository;
import com.rivers.approval.repository.FlowTaskRepository;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.approval.repository.FlowTrackRepository;
import com.rivers.approval.service.ITaskService;
import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.proto.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import com.rivers.approval.event.TaskIdentity;
import com.rivers.approval.event.TaskOutcome;
import com.rivers.core.proto.ProtoBeanMapper;
import com.rivers.core.proto.ProtoCopyOptions;

/**
 * 任务服务实现。
 * <p>
 * 新模型约定：
 * <ul>
 *   <li>待办表（flow_task）只存在 PENDING / CLAIMED / WAITING 三种活跃状态，任务终态物理删除</li>
 *   <li>终态快照（COMPLETED / TRANSFERRED / CANCELLED）统一归档到已办表（flow_task_done）</li>
 *   <li>所有写操作遵循"CAS 标记 → 归档 → 删除"三步，同一事务内完成</li>
 *   <li>业务失败不抛异常：统一返回 ResultVO.fail(msg)</li>
 *   <li>任务模式 taskMode：
 *       CLAIM 需领单 / ANY_ONE 任一人 / ALL 全部 / SEQUENTIAL 串签；
 *       推进判定统一在事务提交后当前读统计剩余活跃行，0 才发推进事件</li>
 *   <li>办理动作拆分为三个接口：approve（审批）/ reject（拒绝）/ return（退回），
 *       result 由服务端固定，前端不再传</li>
 *   <li>转交：目标人新任务直接 CLAIMED（已接单），无需再次认领</li>
 *   <li>跟踪链（行为流水）：待领单每人一行；认领=本人待领单行原地转 CLAIM（领单）+追加 CLAIMED（待审批）、
 *       其他候选隐藏、发起行 next 收敛为认领人、领单行前瞻展示下一环节处理人；
 *       转交=待审批行原地转 TRANSFERRED+追加目标人 PENDING（待处理）；
 *       办理=本人状态行（PENDING/CLAIMED）原地转终态，无则追加终态行</li>
 * </ul>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TaskServiceImpl implements ITaskService {

    private static final String CLAIM = "CLAIM";
    private static final String ANY_ONE = "ANY_ONE";
    private static final String ALL = "ALL";
    private static final String SEQUENTIAL = "SEQUENTIAL";
    private static final String PENDING = "PENDING";
    private static final String CLAIMED = "CLAIMED";
    private static final String COMPLETED = "COMPLETED";
    private static final String CANCELLED = "CANCELLED";
    private static final String TRANSFERRED = "TRANSFERRED";
    private static final String NO_TASK = "任务不存在";

    private final FlowTaskRepository taskRepo;
    private final FlowTaskDoneRepository taskDoneRepo;
    private final FlowTrackRepository trackRepo;
    private final FlowEventBus eventBus;
    private final TransactionalOperator txOperator;
    private final NextNodeProbe nextNodeProbe;

    // ==================== 查询 ====================

    @Override
    public Mono<ResultVO<TaskListRes>> listTodo(ListTaskReq req) {
        int currentPage = PageUtils.page(req.getCurrentPage());
        var pageSize = PageUtils.size(req.getPageSize());
        var loginUser = req.getLoginUser();
        var userId = loginUser.getUserId();
        LambdaQuery<FlowTask> query = LambdaQuery.of(FlowTask.class)
                .eq(FlowTask::getAssignee, userId)
                .and(nested -> nested.eq(FlowTask::getStatus, CLAIMED)
                        .or(pending -> pending.eq(FlowTask::getStatus, PENDING)
                                .ne(FlowTask::getTaskMode, "CLAIM")))
                .orderByDesc(FlowTask::getPriority)
                .orderByDesc(FlowTask::getCreateTime);
        return taskRepo.selectPage(query, currentPage, pageSize)
                .map(result -> ResultVO.ok(TaskListRes.newBuilder()
                        .addAllTasks(result.records().stream()
                                .map(this::toTaskRes)
                                .toList())
                        .build()));
    }

    @Override
    public Mono<ResultVO<TaskListRes>> listClaimable(ListTaskReq req) {
        int currentPage = PageUtils.page(req.getCurrentPage());
        var pageSize = PageUtils.size(req.getPageSize());
        var loginUser = req.getLoginUser();
        var userId = loginUser.getUserId();
        LambdaQuery<FlowTask> query = LambdaQuery.of(FlowTask.class)
                .eq(FlowTask::getAssignee, userId)
                .eq(FlowTask::getStatus, PENDING)
                .eq(FlowTask::getTaskMode, "CLAIM")
                .orderByDesc(FlowTask::getPriority)
                .orderByDesc(FlowTask::getCreateTime);
        return taskRepo.selectPage(query, currentPage, pageSize)
                .map(result -> ResultVO.ok(TaskListRes.newBuilder()
                        .addAllTasks(result.records().stream()
                                .map(this::toTaskRes)
                                .toList())
                        .build()));
    }

    @Override
    public Mono<ResultVO<FlowTaskRes>> getByTaskNo(TaskNoReq req, String requesterId) {
        String userId = requesterId == null ? "" : requesterId.trim();
        if (userId.isEmpty()) {
            return Mono.just(ResultVO.fail(401, "缺少登录身份"));
        }
        return taskRepo.findByTaskNo(req.getTaskNo())
                .flatMap(task -> Objects.equals(userId, task.getAssignee())
                        ? Mono.just(ResultVO.ok(toTaskRes(task)))
                        : Mono.just(ResultVO.<FlowTaskRes>fail(403, "无权查看该任务")))
                .switchIfEmpty(Mono.just(ResultVO.fail(NO_TASK + ": " + req.getTaskNo())));
    }

    // ==================== 操作 ====================

    @Override
    public Mono<ResultVO<Void>> claim(ClaimTaskReq req) {
        // 身份只认网关注入的 loginUser，请求体 userId 可被客户端伪造
        var userId = req.getLoginUser().getUserId().trim();
        log.info("[TaskServiceImpl] 认领任务 taskNo={}, userId={}", req.getTaskNo(), userId);
        if (userId.isBlank()) {
            return Mono.just(ResultVO.<Void>fail("缺少登录身份"));
        }
        Mono<ResultVO<Void>> claimed = taskRepo.findByTaskNo(req.getTaskNo())
                .flatMap(task -> {
                    var mode = modeOf(task);
                    if (!CLAIM.equals(mode)) {
                        return Mono.just(ResultVO.<Void>fail("该任务无需认领，请直接办理"));
                    }
                    if (!PENDING.equals(task.getStatus())) {
                        return Mono.just(ResultVO.<Void>fail("任务状态不允许认领: " + task.getStatus()));
                    }
                    if (!Objects.equals(userId, task.getAssignee())) {
                        return Mono.just(ResultVO.<Void>fail("不在认领名单内: assignee=" + task.getAssignee()));
                    }
                    // CAS 认领自己的行 → 认领人的待领单行原地流转为 CLAIM（领单）
                    // → 隐藏其他候选人的待领单行（A 领单完 B 不展示）
                    // → 收敛发起行 next 为认领人 + 领单行前瞻展示下一环节处理人 + 追加 CLAIMED（待审批）
                    // → 清理同节点其他候选任务行（同事务）；无待领单行时兜底插 CLAIM 行
                    return taskRepo.claim(task.getId(), userId)
                            .filter(rows -> rows > 0)
                            .flatMap(_ -> trackRepo.claimPendingRow(task.getInstanceId(),
                                            task.getNodeInstanceId(), userId, userId)
                                    .filter(rows -> rows > 0)
                                    .switchIfEmpty(Mono.defer(() -> trackRepo.save(FlowTrack.builder()
                                                    .instanceId(task.getInstanceId())
                                                    .nodeInstanceId(task.getNodeInstanceId())
                                                    .trackType(CLAIM)
                                                    .nodeName(task.getTaskName())
                                                    .assignee(userId)
                                                    .taskTime(task.getCreateTime())
                                                    .actionTime(LocalDateTime.now(ZoneId.systemDefault()))
                                                    .createUser(userId)
                                                    .updateUser(userId)
                                                    .build())
                                            .thenReturn(0)))
                                    .then(trackRepo.hideOtherPendingRows(task.getInstanceId(),
                                            task.getNodeInstanceId(), userId, userId))
                                    .then(convergeAndProbe(task, userId)))
                            .then(taskRepo.deleteOtherPending(
                                    task.getNodeInstanceId(), task.getId()))
                            .doOnNext(ignored -> log.info(
                                    "[TaskServiceImpl] 认领成功 taskNo={}", req.getTaskNo()))
                            .thenReturn(ResultVO.<Void>ok())
                            .switchIfEmpty(Mono.just(ResultVO.fail("认领失败：已被他人认领")));
                })
                .switchIfEmpty(Mono.just(ResultVO.fail(NO_TASK + ": " + req.getTaskNo())));
        return claimed.as(txOperator::transactional);
    }

    /**
     * 认领后的跟踪链收敛（同事务）：
     * 1) 上一环节行（发起行）next 收敛为认领人——其他候选已隐藏，不再聚合 "a,b"；
     * 2) 领单行（CLAIM）next 前瞻展示下一环节处理人——网关分流不确定时留空；
     *    注意须在追加待审批行之前执行，保证更新目标是最新有效行=领单行；
     * 3) 追加待审批状态行（CLAIMED）——A 领单后展示"领单一条 + 待审批一条"。
     */
    private Mono<Integer> convergeAndProbe(FlowTask task, String userId) {
        return Mono.defer(() -> trackRepo.firstRowIdOfNode(
                        task.getInstanceId(), task.getNodeInstanceId())
                .flatMap(firstId -> trackRepo.backfillNextAssignee(
                        task.getInstanceId(), firstId, userId))
                .then(nextNodeProbe.probeNextHandlers(
                                task.getInstanceId(), task.getNodeInstanceId())
                        .flatMap(joined -> joined.isEmpty()
                                ? Mono.<Integer>empty()
                                : trackRepo.setNextOfNode(task.getInstanceId(),
                                        task.getNodeInstanceId(), joined, userId)))
                .then(trackRepo.save(FlowTrack.builder()
                        .instanceId(task.getInstanceId())
                        .nodeInstanceId(task.getNodeInstanceId())
                        .trackType(CLAIMED)
                        .nodeName(task.getTaskName())
                        .assignee(userId)
                        .taskTime(LocalDateTime.now(ZoneId.systemDefault()))
                        .createUser(userId)
                        .updateUser(userId)
                        .build()))
                .thenReturn(0));
    }

    @Override
    public Mono<ResultVO<FlowTaskRes>> approve(TaskActionReq req) {
        return doComplete(req, "APPROVED");
    }

    @Override
    public Mono<ResultVO<FlowTaskRes>> reject(TaskActionReq req) {
        return doComplete(req, "REJECTED");
    }

    @Override
    public Mono<ResultVO<FlowTaskRes>> returnTask(TaskActionReq req) {
        return doComplete(req, "RETURNED");
    }

    /**
     * 三个办理接口的公共链路：加载任务 → 校验 → 事务内落库 → 提交后统计推进。
     * result 由入口固定，杜绝前端传错值。
     */
    private Mono<ResultVO<FlowTaskRes>> doComplete(TaskActionReq req, String result) {
        // 身份只认网关注入的 loginUser，请求体 userId 可被客户端伪造
        var userId = req.getLoginUser().getUserId().trim();
        log.info("[TaskServiceImpl] 办理任务 taskNo={}, result={}, userId={}",
                req.getTaskNo(), result, userId);
        if (userId.isBlank()) {
            return Mono.just(ResultVO.fail("缺少登录身份"));
        }
        return taskRepo.findByTaskNo(req.getTaskNo())
                .flatMap(task -> completeTask(task, result, req.getComment(), userId))
                .switchIfEmpty(Mono.just(ResultVO.fail(NO_TASK + ": " + req.getTaskNo())));
    }

    /**
     * 按任务模式完成：
     * <ul>
     *   <li>CLAIM      — 已认领行完成（原语义）</li>
     *   <li>ANY_ONE    — 任一人直接完成，同节点其他候选行作废</li>
     *   <li>ALL        — 各自完成，全部完成后节点才推进</li>
     *   <li>SEQUENTIAL — 按序完成，当前行完成后激活下一顺位</li>
     * </ul>
     * 推进判定统一放在事务提交后的当前读统计：剩余活跃行数为 0 才发推进事件，
     * 避免并发完成时（REPEATABLE READ 快照）漏推节点。
     */
    private Mono<ResultVO<FlowTaskRes>> completeTask(FlowTask task, String result,
                                                     String comment, String userId) {
        var mode = modeOf(task);
        switch (mode) {
            case CLAIM -> {
                if (!CLAIMED.equals(task.getStatus())) {
                    return Mono.just(ResultVO.fail("任务状态不允许完成: " + task.getStatus()));
                }
                if (!Objects.equals(userId, task.getAssignee())) {
                    return Mono.just(ResultVO.fail("只有认领人才能完成任务"));
                }
            }
            case ANY_ONE, ALL, SEQUENTIAL -> {
                if (!PENDING.equals(task.getStatus())) {
                    return Mono.just(ResultVO.fail("任务状态不允许完成: " + task.getStatus()));
                }
                if (!Objects.equals(userId, task.getAssignee())) {
                    return Mono.just(ResultVO.fail("只有任务办理人才能完成"));
                }
            }
            default -> {
                return Mono.just(ResultVO.fail("不支持的任务模式: " + mode));
            }
        }
        // 1) 事务内：CAS 标记 COMPLETED → 归档已办表 → 物理删除 → 模式收尾
        var cas = CLAIM.equals(mode)
                ? taskRepo.completeTask(task.getId(), userId)
                : taskRepo.completeNoClaim(task.getId(), userId);
        Mono<Void> done = cas.filter(rows -> rows > 0)
                .flatMap(_ -> taskDoneRepo.archiveById(task.getId(), COMPLETED,
                                result, comment, userId)
                        .then(taskRepo.deleteByIdAndStatus(task.getId(), COMPLETED))
                        .then(modeCleanup(task, mode, result)));
        // 2) 事务提交后：当前读统计剩余活跃行，0 才推进节点；事件恒发布（审计每次办理）
        return done.as(txOperator::transactional)
                .then(taskRepo.countActiveByNodeInstanceId(task.getNodeInstanceId()))
                .map(count -> {
                    boolean advance = count == 0;
                    publishCompleted(new TaskCompletion(task, result, comment, userId, advance));
                    return ResultVO.<FlowTaskRes>ok();
                })
                .switchIfEmpty(Mono.just(ResultVO.fail("任务完成失败")));
    }

    /**
     * 模式专属收尾（事务内执行）：
     * 退回/拒绝  — 不激活下一顺位，作废本节点全部剩余任务（WAITING/PENDING/CLAIMED）；
     *              重审模式下节点将整体重跑，终止模式由引擎实例级清理兜底
     * ANY_ONE    — 作废同节点其他候选行
     * SEQUENTIAL — 激活下一顺位（WAITING → PENDING）
     * 其余模式无收尾动作。
     */
    private Mono<Void> modeCleanup(FlowTask task, String mode, String result) {
        // 非通过结果（退回/拒绝）：串签不得继续推进（修复“退回反而激活下一级领导”缺陷），
        // 本节点剩余行全部作废——完成后活跃行数为 0，事件带 advance=true 促使节点级推进/分流
        if (!"APPROVED".equals(result)) {
            return taskRepo.deleteActiveByNodeInstanceId(task.getNodeInstanceId()).then();
        }
        return switch (mode) {
            case ANY_ONE -> taskRepo.deleteOtherPending(task.getNodeInstanceId(), task.getId())
                    .then();
            case SEQUENTIAL -> taskRepo.activateNextWaiting(task.getNodeInstanceId(),
                            task.getSeq() == null ? 1 : task.getSeq() + 1)
                    .then();
            default -> Mono.empty();
        };
    }

    private record TaskCompletion(FlowTask task, String result, String comment,
                                  String userId, boolean advance) {
    }

    private void publishCompleted(TaskCompletion completion) {
        var task = completion.task();
        var meta = FlowEventMetadata.of(task.getInstanceId(), "", "TASK_COMPLETED")
                .withOperator(completion.userId(), completion.userId());
        eventBus.publish(TaskCompletedEvent.of(
                meta,
                new TaskIdentity(task.getId(), task.getTaskNo(), task.getNodeInstanceId(),
                        task.getTaskName()),
                new TaskOutcome(completion.result(), completion.comment(),
                        completion.userId(), completion.advance())));
        if (!completion.advance()) {
            log.info("[TaskServiceImpl] 节点办理未集齐，暂不推进 taskNo={}", task.getTaskNo());
        }
    }

    @Override
    public Mono<ResultVO<Void>> cancel(CancelTaskReq req) {
        var operator = req.getLoginUser().getUserId().trim();
        log.info("[TaskServiceImpl] 取消任务 taskNo={}, operator={}", req.getTaskNo(), operator);
        if (operator.isBlank()) {
            return Mono.just(ResultVO.fail("缺少登录身份"));
        }
        Mono<ResultVO<Void>> cancelled = taskRepo.findByTaskNo(req.getTaskNo())
                .flatMap(task -> {
                    if (!Objects.equals(operator, task.getAssignee())) {
                        return Mono.just(ResultVO.<Void>fail(403, "只有任务责任人可以取消任务"));
                    }
                    if (!PENDING.equals(task.getStatus()) && !CLAIMED.equals(task.getStatus())) {
                        return Mono.just(ResultVO.<Void>fail("任务状态不允许取消: " + task.getStatus()));
                    }
                    return taskRepo.cancelTask(task.getId(), operator)
                            .filter(rows -> rows > 0)
                            .flatMap(_ -> taskDoneRepo.archiveById(
                                            task.getId(), CANCELLED, "", "", operator)
                                    .then(taskRepo.deleteByIdAndStatus(task.getId(), CANCELLED))
                                    .doOnNext(ignored -> log.info(
                                            "[TaskServiceImpl] 任务已取消 taskNo={}", req.getTaskNo()))
                                    .thenReturn(ResultVO.<Void>ok()))
                            .switchIfEmpty(Mono.just(ResultVO.fail("取消失败")));
                })
                .switchIfEmpty(Mono.just(ResultVO.fail(NO_TASK + ": " + req.getTaskNo())));
        return cancelled.as(txOperator::transactional);
    }

    @Override
    public Mono<ResultVO<Void>> transfer(TransferTaskReq req) {
        var operator = req.getLoginUser().getUserId().trim();
        log.info("[TaskServiceImpl] 转交任务 taskNo={}, targetUser={}, operator={}",
                req.getTaskNo(), req.getTargetUser(), operator);
        if (operator.isBlank()) {
            return Mono.just(ResultVO.fail("缺少登录身份"));
        }
        if (req.getTargetUser() == null || req.getTargetUser().isBlank()) {
            return Mono.just(ResultVO.fail("缺少转交目标人"));
        }
        Mono<ResultVO<Void>> transferred = taskRepo.findByTaskNo(req.getTaskNo())
                .flatMap(task -> {
                    if (!CLAIMED.equals(task.getStatus())) {
                        return Mono.just(ResultVO.<Void>fail("只能转交已认领的任务"));
                    }
                    if (!Objects.equals(operator, task.getAssignee())) {
                        return Mono.just(ResultVO.<Void>fail("只有认领人才能转交任务"));
                    }
                    // 旧任务：CAS 置 TRANSFERRED → 归档已办表 → 物理删除
                    // 新任务：目标人直接 CLAIMED（已接单），无需再次认领，出现在其待办列表
                    // 跟踪行（行为流水）：待审批行原地转 TRANSFERRED（assignee=转交人，next=目标人），
                    // 领单历史保留；追加目标人 PENDING 行（B 待处理）
                    return taskRepo.transferOut(task.getId(), operator)
                            .filter(rows -> rows > 0)
                            .flatMap(_ -> taskDoneRepo.archiveById(
                                            task.getId(), TRANSFERRED, "", "",
                                            operator)
                                    .then(taskRepo.deleteByIdAndStatus(task.getId(), TRANSFERRED))
                                    .then(Mono.defer(() -> {
                                        var newTask = FlowTask.builder()
                                                .instanceId(task.getInstanceId())
                                                .nodeInstanceId(task.getNodeInstanceId())
                                                .taskNo("T-" + UUID.randomUUID().toString()
                                                        .replace("-", "").substring(0, 16))
                                                .taskName(task.getTaskName())
                                                .status(CLAIMED)
                                                .assignee(req.getTargetUser())
                                                .priority(task.getPriority())
                                                .taskMode(task.getTaskMode())
                                                .seq(task.getSeq())
                                                .prevTaskId(task.getId())
                                                .createUser(operator)
                                                .updateUser(operator)
                                                .build();
                                        return taskRepo.save(newTask)
                                                .then(Mono.defer(() -> trackRepo.transferTrackRow(
                                                                task.getInstanceId(),
                                                                task.getNodeInstanceId(),
                                                                operator,
                                                                req.getTargetUser())
                                                        .filter(rows -> rows > 0)
                                                        .switchIfEmpty(Mono.defer(() -> trackRepo.save(
                                                                FlowTrack.builder()
                                                                        .instanceId(task.getInstanceId())
                                                                        .nodeInstanceId(task.getNodeInstanceId())
                                                                        .trackType(TRANSFERRED)
                                                                        .nodeName(task.getTaskName())
                                                                        .assignee(operator)
                                                                        .nextAssignee(req.getTargetUser())
                                                                        .taskTime(task.getCreateTime())
                                                                        .actionTime(LocalDateTime.now(ZoneId.systemDefault()))
                                                                        .createUser(operator)
                                                                        .updateUser(operator)
                                                                        .build())
                                                                .thenReturn(0)))))
                                                .then(trackRepo.save(FlowTrack.builder()
                                                        .instanceId(task.getInstanceId())
                                                        .nodeInstanceId(task.getNodeInstanceId())
                                                        .trackType(PENDING)
                                                        .nodeName(task.getTaskName())
                                                        .assignee(req.getTargetUser())
                                                        .taskTime(LocalDateTime.now(ZoneId.systemDefault()))
                                                        .createUser(operator)
                                                        .updateUser(operator)
                                                        .build()))
                                                .thenReturn(0);
                                    }))
                                    .thenReturn(ResultVO.<Void>ok()))
                            .switchIfEmpty(Mono.just(ResultVO.fail("转交失败")));
                })
                .switchIfEmpty(Mono.just(ResultVO.fail(NO_TASK + ": " + req.getTaskNo())));
        return transferred.as(txOperator::transactional);
    }

    // ==================== 辅助 ====================

    /**
     * 任务模式（存量行无该字段时按 CLAIM 处理）
     */
    private String modeOf(FlowTask task) {
        return Optional.ofNullable(task.getTaskMode())
                .filter(m -> !m.isBlank())
                .orElse(CLAIM);
    }

    /**
     * Entity → FlowTaskRes 内联转换。
     * proto 字段保持不变以兼容前端；终态数据（result/comment/completedBy）
     * 在待办视角下恒为空，完整信息见已办表。
     */
    private FlowTaskRes toTaskRes(FlowTask i) {
        return ProtoBeanMapper.copy(i, FlowTaskRes.newBuilder(), ProtoCopyOptions.DATE_TIME)
                .setCandidateUsers("[]")
                .setClaimedBy(CLAIMED.equals(i.getStatus()) ? i.getAssignee() : "")
                .build();
    }
}
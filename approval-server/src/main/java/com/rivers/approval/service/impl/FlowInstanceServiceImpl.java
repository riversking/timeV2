package com.rivers.approval.service.impl;

import com.rivers.approval.entity.FlowInstance;
import com.rivers.approval.repository.FlowInstanceRepository;
import com.rivers.approval.service.IFlowInstanceService;
import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.proto.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * 流程实例查询服务实现。
 * <p>
 * 业务失败不抛异常：统一返回 ResultVO.fail(msg)。
 */
@Service
@Slf4j
public class FlowInstanceServiceImpl implements IFlowInstanceService {

    private static final String YYYY_MM_DD_HH_MM_SS = "yyyy-MM-dd HH:mm:ss";

    private final FlowInstanceRepository instanceRepo;

    public FlowInstanceServiceImpl(FlowInstanceRepository instanceRepo) {
        this.instanceRepo = instanceRepo;
    }

    @Override
    public Mono<ResultVO<FlowInstanceRes>> getByNo(InstanceNoReq req) {
        return instanceRepo.findByInstanceNo(req.getInstanceNo())
                .map(this::toInstanceRes)
                .map(ResultVO::ok)
                .switchIfEmpty(Mono.just(ResultVO.fail(
                        "流程实例不存在: " + req.getInstanceNo())));
    }

    @Override
    public Mono<ResultVO<InstanceListRes>> listByBusinessKey(BusinessKeyReq req) {
        return instanceRepo.findRunningByBusinessKey(req.getBusinessKey())
                .map(this::toInstanceRes)
                .collectList()
                .map(list -> ResultVO.ok(
                        InstanceListRes.newBuilder().addAllInstances(list).build()));
    }

    @Override
    public Mono<ResultVO<InstanceListRes>> listMyInitiated(ListInstanceReq req) {
        var pageSize = PageUtils.size(req.getPageSize());
        var offset = PageUtils.offset(req.getCurrentPage(), pageSize);
        var loginUser = req.getLoginUser();
        var userId = loginUser.getUserId();
        return instanceRepo.findByInitiatorWithPage(
                        userId, offset, pageSize)
                .map(this::toInstanceRes)
                .collectList()
                .map(list -> ResultVO.ok(
                        InstanceListRes.newBuilder()
                                .addAllInstances(list)
                                .build()));
    }

    @Override
    public Mono<ResultVO<InstanceListRes>> listByStatus(ListInstanceByStatusReq req) {
        var pageSize = PageUtils.size(req.getPageSize());
        var offset = PageUtils.offset(req.getCurrentPage(), pageSize);
        return instanceRepo.findByStatusWithPage(
                        req.getStatus(), offset, pageSize)
                .map(this::toInstanceRes)
                .collectList()
                .map(list -> ResultVO.ok(
                        InstanceListRes.newBuilder().addAllInstances(list).build()));
    }

    // ==================== 辅助 ====================

    /**
     * Entity → FlowInstanceRes 转换
     */
    private FlowInstanceRes toInstanceRes(FlowInstance i) {
        log.info("toInstanceRes: {}", i.getInstanceNo());
        return FlowInstanceRes.newBuilder()
                .setId(i.getId())
                .setInstanceNo(i.getInstanceNo())
                .setDefinitionId(i.getDefinitionId())
                .setDefinitionKey(i.getDefinitionKey())
                .setDefinitionVersion(i.getDefinitionVersion())
                .setTitle(i.getTitle())
                .setInitiator(i.getInitiator())
                .setInitiatorName(i.getInitiatorName())
                .setBusinessKey(i.getBusinessKey())
                .setStatus(i.getStatus())
                .setVariables(i.getVariables())
                .setCurrentNodeIds(i.getCurrentNodeIds())
                .setStartTime(formatTime(i.getStartTime()))
                .setEndTime(formatTime(i.getEndTime()))
                .setApprovalResult(nvl(i.getApprovalResult()))
                .setApprovalComment(nvl(i.getApprovalComment()))
                .setApprovedBy(nvl(i.getApprovedBy()))
                .build();
    }

    private String nvl(String s) {
        return s == null ? "" : s;
    }

    private String formatTime(java.time.LocalDateTime time) {
        return Optional.ofNullable(time)
                .map(t -> DateTimeFormatter.ofPattern(YYYY_MM_DD_HH_MM_SS).format(t))
                .orElse("");
    }
}
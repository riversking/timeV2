package com.rivers.approval.service.impl;

import com.rivers.approval.entity.FlowInstance;
import com.rivers.approval.repository.FlowInstanceRepository;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.approval.service.IFlowInstanceService;
import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.proto.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import com.rivers.core.proto.ProtoBeanMapper;
import com.rivers.core.proto.ProtoCopyOptions;

/**
 * 流程实例查询服务实现。
 * <p>
 * 业务失败不抛异常：统一返回 ResultVO.fail(msg)。
 */
@Service
@Slf4j
public class FlowInstanceServiceImpl implements IFlowInstanceService {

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
        int currentPage = PageUtils.page(req.getCurrentPage());
        var pageSize = PageUtils.size(req.getPageSize());
        var loginUser = req.getLoginUser();
        var userId = loginUser.getUserId();
        LambdaQuery<FlowInstance> query = LambdaQuery.of(FlowInstance.class)
                .eq(FlowInstance::getInitiator, userId)
                .orderByDesc(FlowInstance::getCreateTime);
        return instanceRepo.selectPage(query, currentPage, pageSize)
                .map(result -> ResultVO.ok(InstanceListRes.newBuilder()
                        .addAllInstances(result.records().stream()
                                .map(this::toInstanceRes)
                                .toList())
                        .build()));
    }

    @Override
    public Mono<ResultVO<InstanceListRes>> listByStatus(ListInstanceByStatusReq req) {
        int currentPage = PageUtils.page(req.getCurrentPage());
        var pageSize = PageUtils.size(req.getPageSize());
        LambdaQuery<FlowInstance> query = LambdaQuery.of(FlowInstance.class)
                .eq(FlowInstance::getStatus, req.getStatus())
                .orderByDesc(FlowInstance::getCreateTime);
        return instanceRepo.selectPage(query, currentPage, pageSize)
                .map(result -> ResultVO.ok(InstanceListRes.newBuilder()
                        .addAllInstances(result.records().stream()
                                .map(this::toInstanceRes)
                                .toList())
                        .build()));
    }

    // ==================== 辅助 ====================

    /**
     * Entity → FlowInstanceRes 转换
     */
    private FlowInstanceRes toInstanceRes(FlowInstance i) {
        log.info("toInstanceRes: {}", i.getInstanceNo());
        return ProtoBeanMapper.copy(i, FlowInstanceRes.newBuilder(), ProtoCopyOptions.DATE_TIME).build();
    }
}
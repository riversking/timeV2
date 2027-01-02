package com.rivers.approval.service.impl;

import com.rivers.approval.entity.FlowHistory;
import com.rivers.approval.entity.FlowTrack;
import com.rivers.approval.repository.FlowHistoryRepository;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.approval.repository.FlowTrackRepository;
import com.rivers.approval.service.IFlowHistoryService;
import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;

import com.rivers.proto.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import com.rivers.core.proto.ProtoBeanMapper;
import com.rivers.core.proto.ProtoCopyOptions;
import com.rivers.core.util.DateTimeUtils;

/**
 * 流程历史服务实现。
 * <p>
 * 审计流水见 flow_history（listByInstance 等）；流程跟踪链直接读
 * flow_track 展示表 —— 每个行为发生时已按行入库，查询零聚合。
 */
@Service
@Slf4j
public class FlowHistoryServiceImpl implements IFlowHistoryService {

    private final FlowHistoryRepository historyRepo;
    private final FlowTrackRepository trackRepo;

    public FlowHistoryServiceImpl(FlowHistoryRepository historyRepo,
                                  FlowTrackRepository trackRepo) {
        this.historyRepo = historyRepo;
        this.trackRepo = trackRepo;
    }

    @Override
    public Mono<ResultVO<HistoryListRes>> listByInstance(InstanceIdReq req) {
        return historyRepo.findByInstanceId(req.getInstanceId())
                .map(this::toHistoryRes)
                .collectList()
                .map(list -> ResultVO.ok(
                        HistoryListRes.newBuilder().addAllHistories(list).build()));
    }

    @Override
    public Mono<ResultVO<HistoryListRes>> listByTask(TaskIdReq req) {
        return historyRepo.findByTaskId(req.getTaskId())
                .map(this::toHistoryRes)
                .collectList()
                .map(list -> ResultVO.ok(
                        HistoryListRes.newBuilder().addAllHistories(list).build()));
    }

    @Override
    public Mono<ResultVO<HistoryListRes>> listByOperator(OperatorHistoryReq req,
                                                         String requesterId) {
        if (requesterId == null || requesterId.isBlank()) {
            return Mono.just(ResultVO.fail("缺少登录身份"));
        }
        // 只允许查询自己的操作记录，忽略请求体 operatorId（可被伪造）
        int currentPage = PageUtils.page(req.getCurrentPage());
        var pageSize = PageUtils.size(req.getPageSize());
        LambdaQuery<FlowHistory> query = LambdaQuery.of(FlowHistory.class)
                .eq(FlowHistory::getOperatorId, requesterId)
                .orderByDesc(FlowHistory::getCreateTime);
        return historyRepo.selectPage(query, currentPage, pageSize)
                .map(result -> ResultVO.ok(HistoryListRes.newBuilder()
                        .addAllHistories(result.records().stream()
                                .map(this::toHistoryRes)
                                .toList())
                        .build()));
    }

    @Override
    public Mono<ResultVO<FlowTrackRes>> trackByInstance(InstanceIdReq req) {
        return trackRepo.findByInstanceId(req.getInstanceId())
                .map(this::toTrackItem)
                .collectList()
                .map(list -> ResultVO.ok(
                        FlowTrackRes.newBuilder().addAllTracks(list).build()));
    }

    /**
     * Entity → FlowHistoryRes：完整结构化映射（proto 已扩展字段）
     */
    private FlowHistoryRes toHistoryRes(FlowHistory i) {
        return ProtoBeanMapper.copy(i, FlowHistoryRes.newBuilder(), ProtoCopyOptions.DATE_TIME).build();
    }

    /**
     * 跟踪行直出：字段一一对应，无任何拼接。
     */
    private FlowTrackItem toTrackItem(FlowTrack t) {
        return ProtoBeanMapper.copy(t, FlowTrackItem.newBuilder(), ProtoCopyOptions.DATE_TIME)
                .setApproveTime(DateTimeUtils.formatDateTime(t.getActionTime()))
                .setStatus(t.getTrackType() == null ? "" : t.getTrackType())
                .build();
    }
}
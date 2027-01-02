package com.rivers.nba.service.impl;

import com.rivers.core.util.JsonUtils;
import com.rivers.core.client.WebClientUtil;
import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.nba.GetPlayerBasicsReq;
import com.rivers.nba.GetPlayerBasicsRes;
import com.rivers.nba.PlayerBasicInfo;
import com.rivers.nba.SyncPlayersByTeamReq;
import com.rivers.nba.entity.PlayerBasic;
import com.rivers.nba.repository.PlayerBasicRepository;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.nba.service.IPlayerBasicService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;

import com.rivers.core.proto.ProtoBeanMapper;
import com.rivers.core.proto.ProtoCopyOptions;

/**
 * <p>
 * 球员简档信息表 服务实现类
 * </p>
 *
 * @author rivers
 * @since 2026-10-02
 */
@Slf4j
@Service
public class PlayerBasicServiceImpl implements IPlayerBasicService {

    @Value("${nba.key}")
    private String nbaKey;

    @Value("${nba.url}")
    private String nbaUrl;

    private final PlayerBasicRepository playerBasicRepository;

    private final WebClientUtil webClientUtil;

    public PlayerBasicServiceImpl(PlayerBasicRepository playerBasicRepository, WebClientUtil webClientUtil) {
        this.playerBasicRepository = playerBasicRepository;
        this.webClientUtil = webClientUtil;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Mono<ResultVO<Void>> syncActivePlayers() {
        return syncBySource(1, "PlayersActiveBasic");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Mono<ResultVO<Void>> syncFreeAgents() {
        return syncBySource(2, "PlayersByFreeAgents");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Mono<ResultVO<Void>> syncPlayersByTeam(SyncPlayersByTeamReq req) {
        return syncBySource(3, "PlayersBasic/" + req.getTeam());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Mono<ResultVO<Void>> syncFreeAgentsFull() {
        return syncBySource(4, "FreeAgents");
    }

    private Mono<ResultVO<Void>> syncBySource(int source, String endpoint) {
        return playerBasicRepository.logicDeleteBySource(source)
                .then(webClientUtil.get(nbaUrl + endpoint + "?key=" + nbaKey))
                .map(result -> {
                    log.info("player basic source:{} result length:{}", source, StringUtils.length(result));
                    return Optional.of(result)
                            .map(i -> {
                                List<PlayerBasic> list = JsonUtils.readList(i, PlayerBasic.class);
                                return list.stream()
                                        .map(p -> {
                                            PlayerBasic entity = new PlayerBasic();
                                            BeanUtils.copyProperties(p, entity);
                                            entity.setSource(source);
                                            entity.setCreateUser("system");
                                            entity.setUpdateUser("system");
                                            return entity;
                                        })
                                        .toList();
                            }).orElse(null);
                })
                .flatMap(list -> {
                    if (CollectionUtils.isEmpty(list)) {
                        return Mono.just(ResultVO.ok());
                    }
                    return playerBasicRepository.saveAll(list).then(Mono.just(ResultVO.ok()));
                });
    }

    @Override
    public Mono<ResultVO<GetPlayerBasicsRes>> getPlayerBasicPage(GetPlayerBasicsReq req) {
        int currentPage = PageUtils.page(req.getCurrentPage());
        int pageSize = PageUtils.size(req.getPageSize());
        int source = resolveSource(req.getSource());
        String name = StringUtils.defaultIfBlank(req.getName(), "");
        LambdaQuery<PlayerBasic> query = LambdaQuery.of(PlayerBasic.class)
                .eq(PlayerBasic::getSource, source)
                .orderByAsc(PlayerBasic::getId);
        if (StringUtils.isNotBlank(name)) {
            query.and(nested -> nested.like(PlayerBasic::getLastName, name)
                    .or(first -> first.like(PlayerBasic::getFirstName, name))
                    .or(draft -> draft.like(PlayerBasic::getDraftKingsName, name)));
        }
        return playerBasicRepository.selectPage(query, currentPage, pageSize)
                .map(result -> {
                    if (result.total() == 0) {
                        return ResultVO.ok(GetPlayerBasicsRes.newBuilder().getDefaultInstanceForType());
                    }
                    List<PlayerBasicInfo> list = result.records().stream()
                            .map(this::toProto)
                            .toList();
                    return ResultVO.ok(GetPlayerBasicsRes.newBuilder()
                            .setTotal(result.total())
                            .addAllPlayerBasics(list)
                            .build());
                });
    }

    private PlayerBasicInfo toProto(PlayerBasic p) {
        return ProtoBeanMapper.copy(p, PlayerBasicInfo.newBuilder(), ProtoCopyOptions.DATE).build();
    }

    /**
     * 解析有效的数据来源（非正数时取默认值 1）
     */
    private static int resolveSource(int source) {
        if (source <= 0) {
            return 1;
        }
        return source;
    }
}

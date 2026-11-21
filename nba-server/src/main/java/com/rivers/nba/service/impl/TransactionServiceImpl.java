package com.rivers.nba.service.impl;

import com.rivers.core.util.JsonUtils;
import com.rivers.core.client.WebClientUtil;
import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.nba.EspnTransactionInfo;
import com.rivers.nba.EspnTransactionTeam;
import com.rivers.nba.GetEspnTransactionTeamsRes;
import com.rivers.nba.GetEspnTransactionsReq;
import com.rivers.nba.GetEspnTransactionsRes;
import com.rivers.nba.GetTransactionsReq;
import com.rivers.nba.GetTransactionsRes;
import com.rivers.nba.SyncTransactionsByDateReq;
import com.rivers.nba.TransactionInfo;
import com.rivers.nba.client.EspnTransactionsClient;
import com.rivers.nba.entity.TransactionRecord;
import com.rivers.nba.repository.TransactionRepository;
import com.rivers.nba.service.ITransactionService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static com.rivers.core.util.DateTimeUtils.formatDate;
import static com.rivers.core.util.DateTimeUtils.formatDateTime;
import static com.rivers.core.util.ValueUtils.defaultInt;
import static com.rivers.core.util.ValueUtils.defaultLong;
import static com.rivers.core.util.ValueUtils.defaultString;

/**
 * <p>
 * 交易记录表 服务实现类
 * </p>
 *
 * @author rivers
 * @since 2026-10-02
 */
@Slf4j
@Service
public class TransactionServiceImpl implements ITransactionService {

    @Value("${nba.key}")
    private String nbaKey;

    @Value("${nba.url}")
    private String nbaUrl;

    private final TransactionRepository transactionRepository;

    private final WebClientUtil webClientUtil;

    private final EspnTransactionsClient espnTransactionsClient;

    public TransactionServiceImpl(TransactionRepository transactionRepository,
                                  WebClientUtil webClientUtil,
                                  EspnTransactionsClient espnTransactionsClient) {
        this.transactionRepository = transactionRepository;
        this.webClientUtil = webClientUtil;
        this.espnTransactionsClient = espnTransactionsClient;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Mono<ResultVO<Void>> syncTransactionsByDate(SyncTransactionsByDateReq req) {
        String date = req.getDate();
        return transactionRepository.logicDeleteByDate(date)
                .then(webClientUtil.get(nbaUrl + "TransactionsByDate/" + date + "?key=" + nbaKey))
                .map(result -> {
                    log.info("transactions date:{} result length:{}", date, StringUtils.length(result));
                    return Optional.of(result)
                            .map(i -> {
                                List<TransactionRecord> transactions = JsonUtils.readList(i, TransactionRecord.class);
                                return transactions.stream()
                                        .map(t -> {
                                            TransactionRecord entity = new TransactionRecord();
                                            BeanUtils.copyProperties(t, entity);
                                            entity.setCreateUser("system");
                                            entity.setUpdateUser("system");
                                            return entity;
                                        })
                                        .toList();
                            }).orElse(null);
                })
                .flatMap(transactions -> {
                    if (CollectionUtils.isEmpty(transactions)) {
                        return Mono.just(ResultVO.ok());
                    }
                    return transactionRepository.saveAll(transactions).then(Mono.just(ResultVO.ok()));
                });
    }

    @Override
    public Mono<ResultVO<GetTransactionsRes>> getTransactionPage(GetTransactionsReq req) {
        int currentPage = PageUtils.page(req.getCurrentPage());
        int pageSize = PageUtils.size(req.getPageSize());
        String date = StringUtils.defaultIfBlank(req.getDate(), "");
        long offset = PageUtils.offset(currentPage, pageSize);
        Mono<Long> countMono = transactionRepository.countAll();
        if (StringUtils.isNotBlank(date)) {
            countMono = transactionRepository.countByDate(date);
        }
        return countMono
                .flatMap(total -> {
                    if (total == 0) {
                        return Mono.just(ResultVO.ok(GetTransactionsRes.newBuilder().getDefaultInstanceForType()));
                    }
                    return getPageFlux(date, pageSize, offset)
                            .map(t -> TransactionInfo.newBuilder()
                                    .setPlayerId(defaultLong(t.getPlayerId()))
                                    .setName(defaultString(t.getName()))
                                    .setFormerTeamId(defaultInt(t.getFormerTeamId()))
                                    .setFormerTeam(defaultString(t.getFormerTeam()))
                                    .setTeamId(defaultInt(t.getTeamId()))
                                    .setTeam(defaultString(t.getTeam()))
                                    .setType(defaultString(t.getType()))
                                    .setDate(formatDate(t.getDate()))
                                    .setNote(defaultString(t.getNote()))
                                    .setCreated(formatDateTime(t.getCreated()))
                                    .setUpdated(formatDateTime(t.getUpdated()))
                                    .build())
                            .collectList()
                            .map(list -> GetTransactionsRes.newBuilder()
                                    .setTotal(total)
                                    .addAllTransactions(list)
                                    .build())
                            .map(ResultVO::ok);
                });
    }

    /**
     * 按条件选择分页查询流（date 非空按日期，否则全量）
     */
    private Flux<TransactionRecord> getPageFlux(String date, int pageSize, long offset) {
        if (StringUtils.isNotBlank(date)) {
            return transactionRepository.pageByDate(date, pageSize, offset);
        }
        return transactionRepository.pageAll(pageSize, offset);
    }

    @Override
    public Mono<ResultVO<GetEspnTransactionsRes>> getEspnTransactionPage(
            GetEspnTransactionsReq req) {
        int currentPage = PageUtils.page(req.getCurrentPage());
        int pageSize = PageUtils.size(req.getPageSize());
        return espnTransactionsClient.fetchPage(currentPage, pageSize, req.getTeamId())
                .map(page -> ResultVO.ok(GetEspnTransactionsRes.newBuilder()
                        .setTotal(page.total())
                        .addAllTransactions(page.items().stream()
                                .map(item -> EspnTransactionInfo.newBuilder()
                                        .setDate(item.date())
                                        .setDescription(item.description())
                                        .setTeamId(item.teamId())
                                        .setTeamAbbr(item.teamAbbr())
                                        .setTeamName(item.teamName())
                                        .setLogo(item.logo())
                                        .build())
                                .toList())
                        .build()))
                .onErrorResume(e -> {
                    log.error("加载 ESPN 交易流水失败: page={}, size={}", currentPage, pageSize, e);
                    return Mono.just(ResultVO.fail("加载交易失败"));
                });
    }

    @Override
    public Mono<ResultVO<GetEspnTransactionTeamsRes>> getEspnTeams() {
        return espnTransactionsClient.fetchTeams()
                .map(teams -> ResultVO.ok(GetEspnTransactionTeamsRes.newBuilder()
                        .addAllTeams(teams.stream()
                                .map(team -> EspnTransactionTeam.newBuilder()
                                        .setId(team.id())
                                        .setAbbreviation(team.abbreviation())
                                        .setName(team.name())
                                        .setLogo(team.logo())
                                        .build())
                                .toList())
                        .build()))
                .onErrorResume(e -> {
                    log.error("加载 ESPN 球队列表失败", e);
                    return Mono.just(ResultVO.fail("加载球队失败"));
                });
    }
}

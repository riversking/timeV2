package com.rivers.nba.service.impl;

import com.rivers.core.vo.ResultVO;
import com.rivers.nba.BpiCategory;
import com.rivers.nba.BpiCategoryValues;
import com.rivers.nba.BpiColumn;
import com.rivers.nba.BpiTeamRow;
import com.rivers.nba.GetBpiReq;
import com.rivers.nba.GetBpiRes;
import com.rivers.nba.client.EspnBpiClient;
import com.rivers.nba.service.IBpiService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Locale;

/**
 * ESPN BPI 查询实现：直接映射官方 fitt v3 数据，支持按维度过滤。
 *
 * @author rivers
 * @since 2026-11-29
 */
@Slf4j
@Service
public class BpiServiceImpl implements IBpiService {

    private final EspnBpiClient espnBpiClient;

    public BpiServiceImpl(EspnBpiClient espnBpiClient) {
        this.espnBpiClient = espnBpiClient;
    }

    @Override
    public Mono<ResultVO<GetBpiRes>> getBpi(GetBpiReq req) {
        String view = StringUtils.trimToEmpty(req.getView()).toLowerCase(Locale.ROOT);
        return espnBpiClient.fetch()
                .map(snapshot -> {
                    List<EspnBpiClient.BpiCategoryData> categories = snapshot.categories().stream()
                            .filter(category -> view.isEmpty() || view.equals(category.name()))
                            .toList();
                    List<String> names = categories.stream()
                            .map(EspnBpiClient.BpiCategoryData::name)
                            .toList();
                    return ResultVO.ok(GetBpiRes.newBuilder()
                            .setSeason(snapshot.season())
                            .setLastUpdated(snapshot.lastUpdated())
                            .addAllCategories(categories.stream()
                                    .map(category -> BpiCategory.newBuilder()
                                            .setName(category.name())
                                            .setDisplayName(category.displayName())
                                            .addAllColumns(category.columns().stream()
                                                    .map(column -> BpiColumn.newBuilder()
                                                            .setName(column.name())
                                                            .setLabel(column.label())
                                                            .setDisplayName(column.displayName())
                                                            .setDescription(column.description())
                                                            .build())
                                                    .toList())
                                            .build())
                                    .toList())
                            .addAllTeams(snapshot.teams().stream()
                                    .map(team -> toTeamRow(team, names))
                                    .toList())
                            .build());
                })
                .onErrorResume(e -> {
                    log.error("组装 BPI 数据失败", e);
                    return Mono.just(ResultVO.fail("加载 BPI 失败"));
                });
    }

    private static BpiTeamRow toTeamRow(EspnBpiClient.BpiTeamRowData team, List<String> categories) {
        BpiTeamRow.Builder builder = BpiTeamRow.newBuilder()
                .setTeamId(team.teamId())
                .setAbbreviation(team.abbreviation())
                .setDisplayName(team.displayName())
                .setShortDisplayName(team.shortDisplayName())
                .setLogo(team.logo());
        for (String category : categories) {
            EspnBpiClient.BpiValues values = team.valuesByCategory().get(category);
            if (values == null) {
                continue;
            }
            builder.addCategoryValues(BpiCategoryValues.newBuilder()
                    .setCategory(category)
                    .addAllTotals(values.totals())
                    .addAllRanks(values.ranks())
                    .build());
        }
        return builder.build();
    }
}
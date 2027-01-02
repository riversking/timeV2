package com.rivers.nba.support;

import com.rivers.core.proto.ProtoBeanMapper;
import com.rivers.nba.LeagueCompareInfo;
import com.rivers.nba.PlayerSeasonHistoryInfo;
import com.rivers.nba.PlayerSeasonStatInfo;
import com.rivers.nba.entity.PlayerLeagueStat;
import com.rivers.nba.entity.PlayerSeasonHistory;
import com.rivers.nba.entity.PlayerSeasonStat;

import java.util.Collection;

import static com.rivers.core.util.ValueUtils.defaultDouble;
import static com.rivers.core.util.ValueUtils.defaultInt;
import static com.rivers.core.util.ValueUtils.defaultString;
import static com.rivers.nba.utils.RankingMetrics.perGame;
import static com.rivers.nba.utils.RankingMetrics.shootingPercentage;

/**
 * 排名服务实体 → proto 映射。
 */
public final class RankingProtoMapper {

    private RankingProtoMapper() {
    }

    public static PlayerSeasonStatInfo toSeasonInfo(PlayerSeasonStat entity,
                                                    Collection<PlayerLeagueStat> compareRows) {
        int games = defaultInt(entity.getGames());
        double fieldGoalsMade = defaultDouble(entity.getFieldGoalsMade());
        double fieldGoalsAttempted = defaultDouble(entity.getFieldGoalsAttempted());
        return PlayerSeasonStatInfo.newBuilder()
                .setSeason(defaultInt(entity.getSeason()))
                .setTeam(defaultString(entity.getTeam()))
                .setPosition(defaultString(entity.getPosition()))
                .setGames(games)
                .setAvgPoints(perGame(entity.getPoints(), games))
                .setAvgRebounds(perGame(entity.getRebounds(), games))
                .setAvgAssists(perGame(entity.getAssists(), games))
                .setAvgSteals(perGame(entity.getSteals(), games))
                .setAvgBlocks(perGame(entity.getBlockedShots(), games))
                .setAvgThreePointersMade(perGame(entity.getThreePointersMade(), games))
                .setAvgFieldGoalsMade(perGame(fieldGoalsMade, games))
                .setAvgFieldGoalsAttempted(perGame(fieldGoalsAttempted, games))
                .setFieldGoalPct(shootingPercentage(fieldGoalsMade, fieldGoalsAttempted))
                .addAllLeagueCompare(compareRows.stream().map(RankingProtoMapper::toLeagueCompareInfo).toList())
                .build();
    }

    /**
     * 历年数据落库为赛季合计，出参统一换算为场均与百分比（命中率由命中/出手自算）
     */
    public static PlayerSeasonHistoryInfo toHistoryInfo(PlayerSeasonHistory entity) {
        int games = defaultInt(entity.getGames());
        double fieldGoalsMade = defaultDouble(entity.getFieldGoalsMade());
        double fieldGoalsAttempted = defaultDouble(entity.getFieldGoalsAttempted());
        double threePointersMade = defaultDouble(entity.getThreePointersMade());
        double threePointersAttempted = defaultDouble(entity.getThreePointersAttempted());
        double freeThrowsMade = defaultDouble(entity.getFreeThrowsMade());
        double freeThrowsAttempted = defaultDouble(entity.getFreeThrowsAttempted());
        return PlayerSeasonHistoryInfo.newBuilder()
                .setSeason(defaultInt(entity.getSeason()))
                .setSeasonType(defaultInt(entity.getSeasonType()))
                .setTeam(defaultString(entity.getTeam()))
                .setGames(games)
                .setAvgPoints(perGame(entity.getPoints(), games))
                .setAvgMinutes(perGame(entity.getMinutes(), games))
                .setFieldGoalPct(shootingPercentage(fieldGoalsMade, fieldGoalsAttempted))
                .setAvgFieldGoalsAttempted(perGame(fieldGoalsAttempted, games))
                .setThreePointPct(shootingPercentage(threePointersMade, threePointersAttempted))
                .setAvgThreePointersAttempted(perGame(threePointersAttempted, games))
                .setFreeThrowPct(shootingPercentage(freeThrowsMade, freeThrowsAttempted))
                .setAvgFreeThrowsAttempted(perGame(freeThrowsAttempted, games))
                .setAvgRebounds(perGame(entity.getRebounds(), games))
                .setAvgAssists(perGame(entity.getAssists(), games))
                .setAvgSteals(perGame(entity.getSteals(), games))
                .setAvgBlocks(perGame(entity.getBlockedShots(), games))
                .setAvgFouls(perGame(entity.getFouls(), games))
                .build();
    }

    public static LeagueCompareInfo toLeagueCompareInfo(PlayerLeagueStat row) {
        return ProtoBeanMapper.copy(row, LeagueCompareInfo.newBuilder())
                .setKey(defaultString(row.getStatKey()))
                .setLabel(defaultString(row.getStatLabel()))
                .setRank(defaultInt(row.getRankNo()))
                .build();
    }
}

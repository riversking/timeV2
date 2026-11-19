package com.rivers.nba.repository;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * <p>
 * 球队赛季战绩（总/主/客）聚合查询：由库内已结束比赛实时汇总
 * </p>
 *
 * @author rivers
 * @since 2026-11-16
 */
@Repository
public class TeamRecordRepository {

    /**
     * 常规赛类型（1）：避免把杯赛/季前赛重复计入战绩
     */
    private static final int REGULAR_SEASON_TYPE = 1;

    private static final String RECORD_SQL = """
            SELECT t.team_key,
                   SUM(t.wins) AS wins,
                   SUM(t.losses) AS losses,
                   SUM(t.home_wins) AS home_wins,
                   SUM(t.home_losses) AS home_losses,
                   SUM(t.away_wins) AS away_wins,
                   SUM(t.away_losses) AS away_losses
            FROM (
              SELECT home_team AS team_key,
                     SUM(CASE WHEN home_team_score > away_team_score THEN 1 ELSE 0 END) AS wins,
                     SUM(CASE WHEN home_team_score < away_team_score THEN 1 ELSE 0 END) AS losses,
                     SUM(CASE WHEN home_team_score > away_team_score THEN 1 ELSE 0 END) AS home_wins,
                     SUM(CASE WHEN home_team_score < away_team_score THEN 1 ELSE 0 END) AS home_losses,
                     0 AS away_wins, 0 AS away_losses
              FROM game
              WHERE is_deleted = 0 AND season = :season AND season_type = :seasonType
                AND is_closed = 1 AND home_team_score IS NOT NULL AND away_team_score IS NOT NULL
              GROUP BY home_team
              UNION ALL
              SELECT away_team AS team_key,
                     SUM(CASE WHEN away_team_score > home_team_score THEN 1 ELSE 0 END) AS wins,
                     SUM(CASE WHEN away_team_score < home_team_score THEN 1 ELSE 0 END) AS losses,
                     0 AS home_wins, 0 AS home_losses,
                     SUM(CASE WHEN away_team_score > home_team_score THEN 1 ELSE 0 END) AS away_wins,
                     SUM(CASE WHEN away_team_score < home_team_score THEN 1 ELSE 0 END) AS away_losses
              FROM game
              WHERE is_deleted = 0 AND season = :season AND season_type = :seasonType
                AND is_closed = 1 AND home_team_score IS NOT NULL AND away_team_score IS NOT NULL
              GROUP BY away_team
            ) t
            GROUP BY t.team_key
            """;

    private final DatabaseClient databaseClient;

    public TeamRecordRepository(DatabaseClient databaseClient) {
        this.databaseClient = databaseClient;
    }

    public Flux<TeamRecord> findBySeason(int season) {
        return databaseClient.sql(RECORD_SQL)
                .bind("season", season)
                .bind("seasonType", REGULAR_SEASON_TYPE)
                .map((row, meta) -> new TeamRecord(
                        row.get("team_key", String.class),
                        intOf(row.get("wins")),
                        intOf(row.get("losses")),
                        intOf(row.get("home_wins")),
                        intOf(row.get("home_losses")),
                        intOf(row.get("away_wins")),
                        intOf(row.get("away_losses"))))
                .all();
    }

    private static int intOf(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    public record TeamRecord(String teamKey, int wins, int losses,
                             int homeWins, int homeLosses, int awayWins, int awayLosses) {
    }
}
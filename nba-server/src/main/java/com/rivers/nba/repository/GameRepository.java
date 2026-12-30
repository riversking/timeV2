package com.rivers.nba.repository;

import com.rivers.nba.entity.Game;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

/**
 * <p>
 * 比赛信息表 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-10-02
 */
public interface GameRepository extends ReactiveCrudRepository<Game, Long> {

    @Query("""
            SELECT * FROM game WHERE is_deleted = 0
            AND (:teamId = 0 OR away_team_id = :teamId OR home_team_id = :teamId)
            AND (:season = 0 OR season = :season)
            AND (:date = '' OR (day >= DATE_SUB(STR_TO_DATE(:date, '%Y-%m-%d'), INTERVAL 1 DAY)
                AND day < STR_TO_DATE(:date, '%Y-%m-%d')))
            ORDER BY day ASC, id ASC LIMIT :limit OFFSET :offset
            """)
    Flux<Game> pageByFilter(int teamId, int season, String date, int limit, long offset);

    @Query("""
            SELECT COUNT(*) FROM game WHERE is_deleted = 0
            AND (:teamId = 0 OR away_team_id = :teamId OR home_team_id = :teamId)
            AND (:season = 0 OR season = :season)
            AND (:date = '' OR (day >= DATE_SUB(STR_TO_DATE(:date, '%Y-%m-%d'), INTERVAL 1 DAY)
                AND day < STR_TO_DATE(:date, '%Y-%m-%d')))
            """)
    Mono<Long> countByFilter(int teamId, int season, String date);

    /**
     * 赛程时间线向前查询：游标为空时取中国观赛日不早于锚点日的比赛，否则取 (比赛日, id) 行游标之后的比赛；
     * 行级游标保证同一天跨批截断时不重复、不遗漏；按比赛日正序
     */
    @Query("""
            SELECT * FROM game WHERE is_deleted = 0
            AND (:teamId = 0 OR away_team_id = :teamId OR home_team_id = :teamId)
            AND (:season = 0 OR season = :season)
            AND (
              (:cursorId = 0 AND day >= DATE_SUB(STR_TO_DATE(:anchorDay, '%Y-%m-%d'), INTERVAL 1 DAY))
              OR (:cursorId > 0 AND (
                day >= STR_TO_DATE(:cursorDay, '%Y-%m-%d')
                OR (day >= DATE_SUB(STR_TO_DATE(:cursorDay, '%Y-%m-%d'), INTERVAL 1 DAY)
                    AND day < STR_TO_DATE(:cursorDay, '%Y-%m-%d') AND id > :cursorId)
              ))
            )
            ORDER BY day ASC, id ASC LIMIT :limit
            """)
    Flux<Game> timelineForward(int teamId, int season, String anchorDay, String cursorDay, long cursorId, int limit);

    /**
     * 赛程时间线向后查询：游标为空时取中国观赛日早于锚点日的比赛，否则取 (比赛日, id) 行游标之前的比赛；
     * 按比赛日倒序（服务端反转为正序返回）
     */
    @Query("""
            SELECT * FROM game WHERE is_deleted = 0
            AND (:teamId = 0 OR away_team_id = :teamId OR home_team_id = :teamId)
            AND (:season = 0 OR season = :season)
            AND (
              (:cursorId = 0 AND day < DATE_SUB(STR_TO_DATE(:anchorDay, '%Y-%m-%d'), INTERVAL 1 DAY))
              OR (:cursorId > 0 AND (
                day < DATE_SUB(STR_TO_DATE(:cursorDay, '%Y-%m-%d'), INTERVAL 1 DAY)
                OR (day >= DATE_SUB(STR_TO_DATE(:cursorDay, '%Y-%m-%d'), INTERVAL 1 DAY)
                    AND day < STR_TO_DATE(:cursorDay, '%Y-%m-%d') AND id < :cursorId)
              ))
            )
            ORDER BY day DESC, id DESC LIMIT :limit
            """)
    Flux<Game> timelineBackward(int teamId, int season, String anchorDay, String cursorDay, long cursorId, int limit);

    /**
     * 从当天起的最近几场比赛（day 列为美东比赛日零点，中国观赛日期 = 美东比赛日 + 1 天：
     * 中国当天凌晨仍在进行/刚结束的比赛归属美东昨日，故下界取 CURDATE() - 1 天；
     * 若用 NOW() 比较会把当天凌晨零点的记录整体排除，导致首页“最近的比赛”跳过当天）
     */
    /**
     * 最近一个比赛日（中国观赛日口径）：美东日 >= 中国今天-1 的最小比赛日。
     * 用于首页展示“今天或下一个比赛日”的完整赛程，避免固定条数截断导致当天比赛展示不全
     */
    @Query("SELECT MIN(day) FROM game WHERE is_deleted = 0 AND day >= CURDATE() - INTERVAL 1 DAY")
    Mono<java.time.LocalDateTime> findNextGameDay();

    /**
     * 某个美东比赛日的全部比赛
     */
    @Query("SELECT * FROM game WHERE is_deleted = 0 AND day >= :day AND day < DATE_ADD(:day, INTERVAL 1 DAY) ORDER BY date_time ASC, id ASC")
    Flux<Game> findByDay(java.time.LocalDateTime day);

    @Query("SELECT * FROM game WHERE is_deleted = 0 AND game_id = :gameId LIMIT 1")
    Mono<Game> findByGameId(int gameId);

    Flux<Game> findByGameIdIn(java.util.Collection<Integer> gameIds);

    /**
     * 指定美东比赛日的未结束比赛（比分监控专用：监控按美国东部日期拉取数据源，date 为美东比赛日）
     */
    @Query("""
            SELECT * FROM game WHERE is_deleted = 0 AND is_closed = 0
            AND day >= STR_TO_DATE(:date, '%Y-%m-%d')
            AND day < DATE_ADD(STR_TO_DATE(:date, '%Y-%m-%d'), INTERVAL 1 DAY)
            ORDER BY day ASC, id ASC
            """)
    Flux<Game> findActiveByDay(String date);

    /**
     * 指定美东比赛日的全部比赛（详情同步按日批量入库）
     */
    @Query("""
            SELECT * FROM game WHERE is_deleted = 0
            AND day >= STR_TO_DATE(:date, '%Y-%m-%d')
            AND day < DATE_ADD(STR_TO_DATE(:date, '%Y-%m-%d'), INTERVAL 1 DAY)
            ORDER BY day ASC, id ASC
            """)
    Flux<Game> findByDay(String date);

    /**
     * 更新比分类字段（比分参数用包装类型：未开赛比赛数据源无比分，传 null 写库保留 NULL，
     * 避免写出 0 后被下一轮检测判为与数据源 null 不一致而陷入反复纠错循环）
     */
    @Modifying
    @Query("""
            UPDATE game SET away_team_score = :awayTeamScore, home_team_score = :homeTeamScore,
            status = :status, period = :period, clock = :clock, status_detail = :statusDetail,
            is_closed = :isClosed, updated = :updated, update_user = :updateUser
            WHERE is_deleted = 0 AND game_id = :gameId
            """)
    Mono<Long> updateScore(int gameId, Integer awayTeamScore, Integer homeTeamScore, String status,
                           int period, String clock, String statusDetail, boolean isClosed,
                           LocalDateTime updated, String updateUser);

    @Query("""
            SELECT * FROM game WHERE is_deleted = 0
            AND day >= DATE_SUB(STR_TO_DATE(CONCAT(:month, '-01'), '%Y-%m-%d'), INTERVAL 1 DAY)
            AND day < DATE_SUB(DATE_ADD(STR_TO_DATE(CONCAT(:month, '-01'), '%Y-%m-%d'),
                INTERVAL 1 MONTH), INTERVAL 1 DAY)
            AND (:season = 0 OR season = :season)
            AND (:teamId = 0 OR away_team_id = :teamId OR home_team_id = :teamId)
            ORDER BY day ASC, id ASC
            """)
    Flux<Game> findByMonth(String month, int season, int teamId);

    @Modifying
    @Query("""
            UPDATE game SET season = :season, season_type = :seasonType, status = :status,
            day = :day, date_time = :dateTime, away_team = :awayTeam, home_team = :homeTeam,
            away_team_id = :awayTeamId, home_team_id = :homeTeamId, stadium_id = :stadiumId,
            channel = :channel, attendance = :attendance, away_team_score = :awayTeamScore,
            home_team_score = :homeTeamScore, updated = :updated, is_closed = :isClosed,
            game_end_date_time = :gameEndDateTime, neutral_venue = :neutralVenue,
            date_time_utc = :dateTimeUtc, inseason_tournament = :inseasonTournament,
            global_game_id = :globalGameId, update_user = :updateUser
            WHERE is_deleted = 0 AND game_id = :gameId
            """)
    Mono<Long> updateGame(int gameId, int season, int seasonType, String status, LocalDateTime day,
                          LocalDateTime dateTime, String awayTeam, String homeTeam, int awayTeamId, int homeTeamId,
                          int stadiumId, String channel, Integer attendance, Integer awayTeamScore,
                          Integer homeTeamScore, LocalDateTime updated, boolean isClosed,
                          LocalDateTime gameEndDateTime, boolean neutralVenue, LocalDateTime dateTimeUtc,
                          boolean inseasonTournament, int globalGameId, String updateUser);
}

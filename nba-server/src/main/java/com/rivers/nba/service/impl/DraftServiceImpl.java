package com.rivers.nba.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.rivers.core.client.WebClientUtil;
import com.rivers.core.util.JsonUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.nba.DraftAnalysisLink;
import com.rivers.nba.DraftAnalysisParagraph;
import com.rivers.nba.DraftAnalysisSection;
import com.rivers.nba.DraftMetaInfo;
import com.rivers.nba.DraftNewsInfo;
import com.rivers.nba.DraftNewsItemInfo;
import com.rivers.nba.DraftPickInfo;
import com.rivers.nba.DraftPreviewInfo;
import com.rivers.nba.DraftPreviewPickInfo;
import com.rivers.nba.DraftPreviewSourceInfo;
import com.rivers.nba.DraftProspectInfo;
import com.rivers.nba.DraftProspectsInfo;
import com.rivers.nba.DraftRoundInfo;
import com.rivers.nba.DraftRoundsInfo;
import com.rivers.nba.DraftSeasonInfo;
import com.rivers.nba.DraftTeamInfo;
import com.rivers.nba.DraftTeamsInfo;
import com.rivers.nba.GetDraftAthleteRes;
import com.rivers.nba.GetDraftPageRes;
import com.rivers.nba.GetDraftSeasonsRes;
import com.rivers.nba.entity.DraftSnapshot;
import com.rivers.nba.repository.DraftSnapshotRepository;
import com.rivers.nba.support.DraftNewsParser;
import com.rivers.nba.support.DraftProtoAssembler;
import com.rivers.nba.support.DraftAthleteMapper;
import com.rivers.nba.support.DraftPreviewParser;
import com.rivers.nba.support.DraftSnapshotBuilder;
import com.rivers.nba.support.DraftRichText;
import com.rivers.nba.service.IDraftAthleteService;
import com.rivers.nba.service.IDraftService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.util.retry.Retry;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.rivers.nba.constant.DraftJsonKeys.*;
import static com.rivers.nba.support.DraftProtoAssembler.parseOrEmpty;
import static com.rivers.nba.support.DraftProtoAssembler.text;

/**
 * NBA 选秀数据：ESPN Draft API 抓取入库（按届次分区快照），页面读取走库。
 * 赛季口径：ESPN 选秀年份，7 月之前取当年、7 月及以后取次年（如 2026-12 → 2027 届）。
 * 全量入库：页面按需回源指定届次；定时任务每轮额外回补一届历史（从 2003 起）。
 */
@Service
@Slf4j
public class DraftServiceImpl implements IDraftService {

    private static final String SITE_DRAFT = "https://site.web.api.espn.com/apis/site/v2/sports/basketball/nba/draft?season=";

    private static final String CORE = "https://sports.core.api.espn.com/v2/sports/basketball/leagues/nba/seasons/";

    private static final String NEWS_API = "https://site.api.espn.com/apis/site/v2/sports/basketball/nba/news?limit=50";

    private static final String NEWS_PAGE = "https://www.espn.com/nba/draft/news";







    private static final String DRAFT_HOME = "https://www.espn.com/nba/draft";

    private static final String NEWS_DETAIL = "https://now.core.api.espn.com/v1/sports/news/";






    private static final ZoneId ET = ZoneId.of("America/New_York");

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Pattern TEAM_REF = Pattern.compile("/teams/(\\d+)");

    private static final Pattern ATHLETE_ID_REF = Pattern.compile("/athletes/(\\d+)");












    private static final int ROUNDS_SCHEMA_VERSION = 3;

    private static final String ATHLETES_SECTION = ATHLETES;

    private static final int ATHLETES_SCHEMA_VERSION = 1;

    private static final List<String> REQUIRED_SECTIONS = List.of(META, TEAMS, ROUNDS);

    private static final int START_SEASON = 2003;

    private static final int ATHLETE_HYDRATE_LIMIT = 60;

    private static final int PROSPECT_LIMIT = 20;


    private final DraftSnapshotRepository snapshotRepository;

    private final WebClientUtil webClientUtil;


    private final IDraftAthleteService athleteService;

    public DraftServiceImpl(DraftSnapshotRepository snapshotRepository, WebClientUtil webClientUtil,
                            IDraftAthleteService athleteService) {
        this.snapshotRepository = snapshotRepository;
        this.webClientUtil = webClientUtil;
        this.athleteService = athleteService;
    }

    @Override
    public Mono<ResultVO<GetDraftPageRes>> getDraftPage(Integer requestedSeason) {
        int season = normalizeSeason(requestedSeason);
        int current = resolveSeason();
        return ensureLoaded(season)
                .flatMap(sections -> ensureRoundsAthleteIds(season, sections))
                .flatMap(sections -> {
                    athleteService.warmAthletesIfNeeded(season, sections);
                    return Mono.just(sections);
                })
                .flatMap(sections -> season == current
                        ? Mono.just(sections)
                        : loadSections(current).map(currentSections -> mergeNews(sections, currentSections)))
                .map(sections -> ResultVO.ok(DraftProtoAssembler.compose(season, sections)))
                .onErrorResume(e -> {
                    log.error("加载选秀数据失败: season={}", season, e);
                    return Mono.just(ResultVO.fail("选秀数据暂不可用"));
                });
    }

    @Override
    public Mono<ResultVO<GetDraftAthleteRes>> getDraftAthlete(Integer requestedSeason, String athleteId) {
        if (athleteId == null || !athleteId.matches("\\d{1,12}")) {
            return Mono.just(ResultVO.<GetDraftAthleteRes>fail("球员参数不合法"));
        }
        int season = normalizeSeason(requestedSeason);
        return Mono.fromCallable(() -> {
                    GetDraftAthleteRes detail = athleteService.loadOrFetchAthleteDetail(season, athleteId);
                    return detail == null
                            ? ResultVO.<GetDraftAthleteRes>fail("暂未获取到该球员的选秀资料")
                            : ResultVO.ok(detail);
                })
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorResume(e -> {
                    log.error("加载选秀球员资料失败 season={} athleteId={}", season, athleteId, e);
                    return Mono.just(ResultVO.fail("球员资料暂时无法获取"));
                });
    }

    @Override
    public Mono<ResultVO<GetDraftSeasonsRes>> getDraftSeasons() {
        int current = resolveSeason();
        return snapshotRepository.findSeasons()
                .collectList()
                .map(loaded -> {
                    GetDraftSeasonsRes.Builder builder = GetDraftSeasonsRes.newBuilder();
                    for (int year = current; year >= START_SEASON; year--) {
                        builder.addSeasons(DraftSeasonInfo.newBuilder()
                                .setSeason(year)
                                .setHasData(loaded.contains(year)));
                    }
                    return ResultVO.ok(builder.build());
                });
    }

    @Override
    public Mono<ResultVO<Void>> syncDraft() {
        int current = resolveSeason();
        return Mono.fromRunnable(() -> doSync(current))
                .subscribeOn(Schedulers.boundedElastic())
                .then(nextBackfillSeason(current))
                .flatMap(backfill -> Mono.fromRunnable(() -> {
                            log.info("选秀历史回补: season={}", backfill);
                            doSync(backfill);
                        })
                        .subscribeOn(Schedulers.boundedElastic()))
                .thenReturn(ResultVO.ok());
    }

    private Mono<Map<String, String>> ensureLoaded(int season) {
        return loadSections(season).flatMap(sections -> {
            if (REQUIRED_SECTIONS.stream().allMatch(sections::containsKey)) {
                return Mono.just(sections);
            }
            return sync(season).then(loadSections(season));
        });
    }

    private Mono<Map<String, String>> loadSections(int season) {
        return snapshotRepository.findBySeasonExcludeAthletes(season)
                .collectMap(DraftSnapshot::getSection, DraftSnapshot::getPayload);
    }

    private Mono<Void> sync(int season) {
        return Mono.fromRunnable(() -> doSync(season))
                .subscribeOn(Schedulers.boundedElastic())
                .then();
    }

    private void doSync(int season) {
        log.info("开始同步选秀数据, season={}", season);
        JsonNode site = getJson(SITE_DRAFT + season);
        if (site == null) {
            log.warn("选秀主数据拉取失败, season={}", season);
            return;
        }
        Map<String, JsonNode> teamsById = new HashMap<>();
        JsonNode teams = JsonUtils.array(site, TEAMS);
        if (teams != null) {
            for (JsonNode team : teams) {
                String id = JsonUtils.text(team, ID, "");
                if (!id.isEmpty()) {
                    teamsById.put(id, team);
                }
            }
        }
        JsonNode coreDraft = getJson(CORE + season + "/draft");
        ObjectNode meta = JsonUtils.newObject();
        meta.put(SEASON, season);
        meta.put(DISPLAY_NAME, JsonUtils.text(site, DISPLAY_NAME, ""));
        meta.put("shortName", JsonUtils.text(site, "shortDisplayName", ""));
        meta.put(ROUNDS, site.path(ROUNDS).asInt(2));
        meta.put(START_DATE, coreDraft == null ? "" : JsonUtils.text(coreDraft, START_DATE, ""));
        JsonNode status = JsonUtils.child(site, STATUS);
        meta.put(STATUS, status == null ? "" : JsonUtils.text(status, DESCRIPTION, ""));
        meta.put("updated", LocalDateTime.now().format(DATE_TIME));
        save(season, META, meta);
        JsonNode roundsJson = getJson(CORE + season + "/draft/rounds");
        JsonNode prospectsIndex = getJson(CORE + season + "/draft/athletes?limit=" + PROSPECT_LIMIT);
        List<String> prospectRefs = new ArrayList<>();
        Set<String> pickRefs = DraftSnapshotBuilder.collectPickRefs(roundsJson);
        DraftSnapshotBuilder.collectProspectRefs(prospectsIndex, prospectRefs);
        Set<String> allRefs = new LinkedHashSet<>(pickRefs);
        allRefs.addAll(prospectRefs);
        Map<String, JsonNode> athleteNodes = fetchAthleteNodes(allRefs);
        Map<String, String> athleteNames = new HashMap<>();
        athleteNodes.forEach((ref, node) ->
                athleteNames.put(ref, node == null ? "" : JsonUtils.text(node, FULL_NAME, "")));
        ArrayNode roundsArr = DraftSnapshotBuilder.buildRounds(roundsJson, teamsById, athleteNames);
        ObjectNode roundsNode = JsonUtils.newObject();
        roundsNode.put(SEASON, season);
        roundsNode.put(VERSION, ROUNDS_SCHEMA_VERSION);
        roundsNode.set(ROUNDS, roundsArr);
        save(season, ROUNDS, roundsNode);
        ObjectNode teamsNode = JsonUtils.newObject();
        teamsNode.put(SEASON, season);
        teamsNode.set(TEAMS, DraftSnapshotBuilder.buildTeams(teamsById, roundsArr));
        save(season, TEAMS, teamsNode);
        String draftHome = webClientUtil.get(DRAFT_HOME).block(Duration.ofSeconds(15));
        save(season, "preview", DraftPreviewParser.build(season, draftHome,
                id -> getJson(NEWS_DETAIL + id), teamsById));
        ArrayNode prospects = DraftSnapshotBuilder.buildProspects(prospectRefs, athleteNodes);
        ObjectNode prospectsNode = JsonUtils.newObject();
        prospectsNode.put(SEASON, season);
        prospectsNode.set(PROSPECTS, prospects);
        save(season, PROSPECTS, prospectsNode);
        athleteService.prefetchColleges(athleteNodes.values());
        Map<String, JsonNode> athleteDetails = new LinkedHashMap<>();
        for (String ref : allRefs) {
            String id = DraftSnapshotBuilder.athleteId(ref);
            JsonNode node = athleteNodes.get(ref);
            if (id.isEmpty() || node == null) {
                continue;
            }
            ObjectNode detail = athleteService.buildAthleteJson(node, id);
            athleteDetails.put(id, detail);
        }
        athleteService.mergeAndSaveAthletes(season, athleteDetails);
        athleteService.clearWarmed(season);
        // 资讯只跟当前届同步，历史届页面展示当前资讯（compose 时回填）
        if (season == resolveSeason()) {
            ObjectNode newsNode = JsonUtils.newObject();
            newsNode.put(SEASON, season);
            newsNode.set(NEWS, buildNews());
            save(season, NEWS, newsNode);
        }
        log.info("选秀数据同步完成, season={} rounds={} teams={} prospects={}",
                season, roundsArr.size(), teamsById.size(), prospects.size());
    }

    /**
     * 并发拉取球员详情（每个 ref 只拉一次），供签位姓名与待选新秀共用
     */
    private Map<String, JsonNode> fetchAthleteNodes(Set<String> refs) {
        Map<String, JsonNode> nodes = new ConcurrentHashMap<>();
        if (refs.isEmpty()) {
            return nodes;
        }
        DraftSnapshotBuilder.runConcurrently(refs, ref -> {
            JsonNode athlete = getJson(ref);
            if (athlete != null) {
                nodes.put(ref, athlete);
            }
        });
        return nodes;
    }

    private ArrayNode buildNews() {
        ArrayNode news = JsonUtils.newArray();
        Set<String> seen = new HashSet<>();
        String page = webClientUtil.get(NEWS_PAGE).block(Duration.ofSeconds(12));
        DraftNewsParser.collectPageNews(news, seen, page);
        DraftNewsParser.collectApiNews(news, seen, getJson(NEWS_API));
        return news;
    }

    /**
     * 历史快照的轮次分区缺少 athleteId 时，用 ESPN 实时轮次数据补全一次（schema 版本号防重复）
     */
    private Mono<Map<String, String>> ensureRoundsAthleteIds(int season, Map<String, String> sections) {
        String payload = sections.get(ROUNDS);
        if (payload == null || payload.isBlank()) {
            return Mono.just(sections);
        }
        return Mono.fromCallable(() -> {
                    JsonNode roundsNode = JsonUtils.readTree(payload);
                    if (roundsNode.path(VERSION).asInt(0) >= ROUNDS_SCHEMA_VERSION) {
                        return sections;
                    }
                    return patchRoundsAthleteIds(season, sections);
                })
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorResume(e -> {
                    log.warn("补全选秀签位球员ID失败 season={} err={}", season, e.toString());
                    return Mono.just(sections);
                });
    }

    private Map<String, String> patchRoundsAthleteIds(int season, Map<String, String> sections) {
        JsonNode stored = JsonUtils.readTree(sections.get(ROUNDS));
        if (!(stored instanceof ObjectNode roundsNode)) {
            return sections;
        }
        JsonNode live = getJson(CORE + season + "/draft/rounds");
        if (live == null) {
            return sections;
        }
        Map<Integer, String> idsByOverall = new HashMap<>();
        Map<Integer, String> notesByOverall = new HashMap<>();
        JsonNode liveRounds = JsonUtils.array(live, ITEMS);
        if (liveRounds != null) {
            for (JsonNode round : liveRounds) {
                JsonNode picks = JsonUtils.array(round, PICKS);
                if (picks == null) {
                    continue;
                }
                for (JsonNode pick : picks) {
                    int overall = pick.path(OVERALL).asInt();
                    String id = DraftSnapshotBuilder.athleteId(DraftSnapshotBuilder.athleteRef(pick));
                    if (!id.isEmpty()) {
                        idsByOverall.put(overall, id);
                    }
                    String note = JsonUtils.text(pick, TRADE_NOTE, "");
                    if (!note.isEmpty()) {
                        notesByOverall.put(overall, note);
                    }
                }
            }
        }
        JsonNode roundsArr = JsonUtils.array(roundsNode, ROUNDS);
        if (roundsArr != null) {
            for (JsonNode round : roundsArr) {
                JsonNode picks = JsonUtils.array(round, PICKS);
                if (picks == null) {
                    continue;
                }
                for (JsonNode pick : picks) {
                    if (pick instanceof ObjectNode pickNode) {
                        int overall = pickNode.path(OVERALL).asInt();
                        pickNode.put(ATHLETE_ID, idsByOverall.getOrDefault(overall, ""));
                        pickNode.put(TRADE_NOTE, notesByOverall.getOrDefault(overall, ""));
                    }
                }
            }
        }
        roundsNode.put(VERSION, ROUNDS_SCHEMA_VERSION);
        save(season, ROUNDS, roundsNode);
        Map<String, String> merged = new HashMap<>(sections);
        merged.put(ROUNDS, roundsNode.toString());
        return merged;
    }

    private JsonNode getJson(String url) {
        String body = webClientUtil.get(url).block(Duration.ofSeconds(12));
        return body == null ? null : JsonUtils.readTree(body);
    }

    private void save(int season, String section, ObjectNode payload) {
        snapshotRepository.upsert(season, section, payload.toString()).block(Duration.ofSeconds(10));
    }

    private Map<String, String> mergeNews(Map<String, String> target, Map<String, String> current) {
        if (!target.containsKey(NEWS) && current.containsKey(NEWS)) {
            Map<String, String> merged = new HashMap<>(target);
            merged.put(NEWS, current.get(NEWS));
            return merged;
        }
        return target;
    }

    /**
     * 下一个尚未入库的历史届次（从 current-1 回退到 START_SEASON），全部已入库时返回空
     */
    private Mono<Integer> nextBackfillSeason(int current) {
        return snapshotRepository.findSeasons()
                .collect(Collectors.toSet())
                .timeout(Duration.ofSeconds(10))
                .flatMap(loaded -> {
                    for (int year = current - 1; year >= START_SEASON; year--) {
                        if (!loaded.contains(year)) {
                            return Mono.just(year);
                        }
                    }
                    return Mono.empty();
                })
                .onErrorResume(e -> {
                    log.error("查询已入库选秀届次失败: {}", e.toString(), e);
                    return Mono.empty();
                });
    }

    private int normalizeSeason(Integer requested) {
        int current = resolveSeason();
        if (requested == null || requested <= 0) {
            return current;
        }
        return Math.clamp(current, START_SEASON, requested);
    }

    private int resolveSeason() {
        LocalDate today = LocalDate.now(ET);
        return today.getMonthValue() >= 7 ? today.getYear() + 1 : today.getYear();
    }
}

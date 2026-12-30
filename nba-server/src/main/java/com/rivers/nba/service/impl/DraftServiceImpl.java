package com.rivers.nba.service.impl;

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
import com.rivers.nba.service.IDraftService;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinPool;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import static com.rivers.nba.constant.DraftJsonKeys.*;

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

    private static final Pattern NEWS_ITEM = Pattern.compile(
            "<li class=\"text-container[^\"]*\"><a[^>]*href=\"([^\"]+)\"[^>]*data-article-id=\"([^\"]+)\"[^>]*>(.*?)</a></li>",
            Pattern.DOTALL);

    private static final Pattern NEWS_TITLE = Pattern.compile("<h2>(.*?)</h2>", Pattern.DOTALL);

    private static final Pattern NEWS_DESC = Pattern.compile("<p>(.*?)</p>", Pattern.DOTALL);

    private static final Pattern NEWS_IMG = Pattern.compile("data-src=\"([^\"]+)\"");

    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");

    private static final Pattern NUM_ENTITY = Pattern.compile("&#(x?[0-9a-fA-F]+);");

    private static final String DRAFT_HOME = "https://www.espn.com/nba/draft";

    private static final String NEWS_DETAIL = "https://now.core.api.espn.com/v1/sports/news/";

    private static final Pattern MOCK_LINK = Pattern.compile(
            "story/_/id/(\\d+)/(\\d{4})-nba-mock-draft[\\w-]*");

    private static final Pattern MOCK_H2 = Pattern.compile("<h2[^>]*>(.*?)</h2>", Pattern.DOTALL);

    private static final Pattern MOCK_PLAYER = Pattern.compile(
            "<a[^>]*>([^<]+)</a>\\s*,\\s*([^,<]+),\\s*<a[^>]*>([^<]+)</a>");

    private static final Pattern MOCK_P = Pattern.compile("<p[^>]*>(.*?)</p>", Pattern.DOTALL);

    private static final int NEWS_LIMIT = 12;

    private static final ZoneId ET = ZoneId.of("America/New_York");

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Pattern TEAM_REF = Pattern.compile("/teams/(\\d+)");

    private static final Pattern ATHLETE_ID_REF = Pattern.compile("/athletes/(\\d+)");

    private static final Pattern STYLE_BLOCK = Pattern.compile(
            "<style[^>]*>.*?</style>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private static final Pattern ANCHOR = Pattern.compile(
            "<a\\s+[^>]*href\\s*=\\s*\"([^\"]+)\"[^>]*>(.*?)</a>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private static final Pattern BLOCK_SPLIT = Pattern.compile(
            "<(?:br\\s*/?|/?(?:p|li|div|h[1-6])(?:\\s[^>]*)?)>", Pattern.CASE_INSENSITIVE);

    private static final Pattern LEAD_BOLD = Pattern.compile(
            "^\\s*<b>(.*?)</b>\\s*[:：]?\\s*", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private static final Map<String, String> ANALYSIS_TITLES = Map.of(
            "predraft", "选秀前瞻分析",
            "positives", "优势",
            "negatives", "劣势",
            "projection", "模板/预期",
            "notes", "选秀备注",
            "postdraft", "选中点评",
            "legacyDraftAnalysis", "选秀档案",
            "similarPicks", "球风模板",
            SUMMARY, "综合评价");

    private static final List<String> ANALYSIS_ORDER = List.of(
            "predraft", "positives", "negatives", "projection",
            "notes", "postdraft", "legacyDraftAnalysis", "similarPicks", SUMMARY);

    private static final String LABEL_STRENGTH = "优势";

    private static final String LABEL_WEAKNESS = "劣势";

    private static final String LABEL_VERDICT = "综合评价";

    private static final Map<String, String> PARAGRAPH_LABELS = Map.of(
            "strengths", LABEL_STRENGTH,
            "strength", LABEL_STRENGTH,
            "weaknesses", LABEL_WEAKNESS,
            "weakness", LABEL_WEAKNESS,
            "the verdict", LABEL_VERDICT,
            "verdict", LABEL_VERDICT);

    private static final int ANALYSIS_MAX_CHARS = 4500;

    private static final int ROUNDS_SCHEMA_VERSION = 3;

    private static final String ATHLETES_SECTION = ATHLETES;

    private static final int ATHLETES_SCHEMA_VERSION = 1;

    private static final List<String> REQUIRED_SECTIONS = List.of(META, TEAMS, ROUNDS);

    private static final int START_SEASON = 2003;

    private static final int ATHLETE_HYDRATE_LIMIT = 60;

    private static final int PROSPECT_LIMIT = 20;

    private final DraftSnapshotRepository snapshotRepository;

    private final WebClientUtil webClientUtil;

    private final Map<String, College> collegeCache = new ConcurrentHashMap<>();

    private final Set<Integer> warmingSeasons = ConcurrentHashMap.newKeySet();

    private final Set<Integer> warmedSeasons = ConcurrentHashMap.newKeySet();

    public DraftServiceImpl(DraftSnapshotRepository snapshotRepository, WebClientUtil webClientUtil) {
        this.snapshotRepository = snapshotRepository;
        this.webClientUtil = webClientUtil;
    }

    @Override
    public Mono<ResultVO<GetDraftPageRes>> getDraftPage(Integer requestedSeason) {
        int season = normalizeSeason(requestedSeason);
        int current = resolveSeason();
        return ensureLoaded(season)
                .flatMap(sections -> ensureRoundsAthleteIds(season, sections))
                .flatMap(sections -> {
                    warmAthletesIfNeeded(season);
                    return Mono.just(sections);
                })
                .flatMap(sections -> season == current
                        ? Mono.just(sections)
                        : loadSections(current).map(currentSections -> mergeNews(sections, currentSections)))
                .map(sections -> ResultVO.ok(compose(season, sections)))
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
                    GetDraftAthleteRes detail = loadOrFetchAthleteDetail(season, athleteId);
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
        Set<String> pickRefs = collectPickRefs(roundsJson);
        collectProspectRefs(prospectsIndex, prospectRefs);
        Set<String> allRefs = new LinkedHashSet<>(pickRefs);
        allRefs.addAll(prospectRefs);
        Map<String, JsonNode> athleteNodes = fetchAthleteNodes(allRefs);
        Map<String, String> athleteNames = new HashMap<>();
        athleteNodes.forEach((ref, node) ->
                athleteNames.put(ref, node == null ? "" : JsonUtils.text(node, FULL_NAME, "")));
        ArrayNode roundsArr = buildRounds(roundsJson, teamsById, athleteNames);
        ObjectNode roundsNode = JsonUtils.newObject();
        roundsNode.put(SEASON, season);
        roundsNode.put(VERSION, ROUNDS_SCHEMA_VERSION);
        roundsNode.set(ROUNDS, roundsArr);
        save(season, ROUNDS, roundsNode);
        ObjectNode teamsNode = JsonUtils.newObject();
        teamsNode.put(SEASON, season);
        teamsNode.set(TEAMS, buildTeams(teamsById, roundsArr));
        save(season, TEAMS, teamsNode);
        save(season, "preview", buildPreview(season, teamsById));
        ArrayNode prospects = buildProspects(prospectRefs, athleteNodes);
        ObjectNode prospectsNode = JsonUtils.newObject();
        prospectsNode.put(SEASON, season);
        prospectsNode.set(PROSPECTS, prospects);
        save(season, PROSPECTS, prospectsNode);
        prefetchColleges(athleteNodes.values());
        Map<String, JsonNode> athleteDetails = new LinkedHashMap<>();
        for (String ref : allRefs) {
            String id = athleteId(ref);
            JsonNode node = athleteNodes.get(ref);
            if (id.isEmpty() || node == null) {
                continue;
            }
            ObjectNode detail = buildAthleteJson(node, id);
            athleteDetails.put(id, detail);
        }
        mergeAndSaveAthletes(season, athleteDetails);
        warmedSeasons.remove(season);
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

    private Set<String> collectPickRefs(JsonNode roundsJson) {
        Set<String> refs = new LinkedHashSet<>();
        JsonNode items = roundsJson == null ? null : JsonUtils.array(roundsJson, ITEMS);
        if (items == null) {
            return refs;
        }
        for (JsonNode round : items) {
            JsonNode picks = JsonUtils.array(round, PICKS);
            if (picks == null) {
                continue;
            }
            for (JsonNode pick : picks) {
                if (refs.size() >= ATHLETE_HYDRATE_LIMIT) {
                    return refs;
                }
                String ref = athleteRef(pick);
                if (!ref.isEmpty()) {
                    refs.add(ref);
                }
            }
        }
        return refs;
    }

    private void collectProspectRefs(JsonNode prospectsIndex, List<String> refs) {
        JsonNode prospects = prospectsIndex == null ? null : JsonUtils.array(prospectsIndex, ITEMS);
        if (prospects == null) {
            return;
        }
        int count = 0;
        for (JsonNode item : prospects) {
            if (count++ >= PROSPECT_LIMIT) {
                break;
            }
            String ref = JsonUtils.text(item, REF, "");
            if (!ref.isEmpty() && !refs.contains(ref)) {
                refs.add(ref);
            }
        }
    }

    /**
     * 并发拉取球员详情（每个 ref 只拉一次），供签位姓名与待选新秀共用
     */
    private Map<String, JsonNode> fetchAthleteNodes(Set<String> refs) {
        Map<String, JsonNode> nodes = new ConcurrentHashMap<>();
        if (refs.isEmpty()) {
            return nodes;
        }
        try (ForkJoinPool pool = new ForkJoinPool(8)) {
            pool.submit(() -> refs.parallelStream().forEach(ref -> {
                JsonNode athlete = getJson(ref);
                if (athlete != null) {
                    nodes.put(ref, athlete);
                }
            })).join();
        }
        return nodes;
    }

    private ArrayNode buildRounds(JsonNode roundsJson, Map<String, JsonNode> teamsById,
                                  Map<String, String> athleteNames) {
        ArrayNode rounds = JsonUtils.newArray();
        JsonNode items = roundsJson == null ? null : JsonUtils.array(roundsJson, ITEMS);
        if (items == null) {
            return rounds;
        }
        for (JsonNode round : items) {
            ObjectNode roundNode = rounds.addObject();
            roundNode.put(NUMBER, round.path(NUMBER).asInt());
            roundNode.put(DISPLAY_NAME, JsonUtils.text(round, DISPLAY_NAME, ""));
            ArrayNode picksArr = roundNode.putArray(PICKS);
            JsonNode picks = JsonUtils.array(round, PICKS);
            if (picks == null) {
                continue;
            }
            for (JsonNode pick : picks) {
                ObjectNode pickNode = picksArr.addObject();
                pickNode.put(OVERALL, pick.path(OVERALL).asInt());
                pickNode.put(PICK, pick.path(PICK).asInt());
                pickNode.put(ROUND, pick.path(ROUND).asInt());
                pickNode.put(TRADED, pick.path(TRADED).asBoolean(false));
                pickNode.put(TRADE_NOTE, JsonUtils.text(pick, TRADE_NOTE, ""));
                JsonNode pickStatus = JsonUtils.child(pick, STATUS);
                pickNode.put(STATUS, pickStatus == null ? "" : JsonUtils.text(pickStatus, DESCRIPTION, ""));
                String teamId = refId(JsonUtils.child(pick, "team"));
                JsonNode team = teamsById.get(teamId);
                pickNode.put(TEAM_ID, teamId);
                pickNode.put(TEAM_ABBR, team == null ? "" : JsonUtils.text(team, ABBREVIATION, ""));
                pickNode.put("teamName", team == null ? "" : JsonUtils.text(team, DISPLAY_NAME, ""));
                pickNode.put(TEAM_LOGO, team == null ? "" : JsonUtils.text(team, LOGO, ""));
                String ref = athleteRef(pick);
                pickNode.put(ATHLETE_ID, athleteId(ref));
                pickNode.put("athleteName", ref.isEmpty() ? "" : athleteNames.getOrDefault(ref, ""));
            }
        }
        return rounds;
    }

    private ArrayNode buildProspects(List<String> refs, Map<String, JsonNode> athleteNodes) {
        ArrayNode prospects = JsonUtils.newArray();
        for (String ref : refs) {
            JsonNode athlete = athleteNodes.get(ref);
            if (athlete == null) {
                continue;
            }
            ObjectNode node = prospects.addObject();
            node.put(ID, JsonUtils.text(athlete, ID, ""));
            node.put(NAME, JsonUtils.text(athlete, FULL_NAME, ""));
            JsonNode position = JsonUtils.child(athlete, POSITION);
            node.put(POSITION, position == null ? "" : JsonUtils.text(position, ABBREVIATION, ""));
            node.put(HEIGHT, JsonUtils.text(athlete, "displayHeight", ""));
            node.put(WEIGHT, JsonUtils.text(athlete, "displayWeight", ""));
        }
        return prospects;
    }

    private ArrayNode buildTeams(Map<String, JsonNode> teamsById, ArrayNode rounds) {
        Map<String, Integer> pickCounts = new HashMap<>();
        for (JsonNode round : rounds) {
            JsonNode picks = JsonUtils.array(round, PICKS);
            if (picks == null) {
                continue;
            }
            for (JsonNode pick : picks) {
                pickCounts.merge(JsonUtils.text(pick, TEAM_ID, ""), 1, Integer::sum);
            }
        }
        ArrayNode teams = JsonUtils.newArray();
        List<JsonNode> ordered = new ArrayList<>(teamsById.values());
        ordered.sort(Comparator.comparing(a -> JsonUtils.text(a, ABBREVIATION, "")));
        for (JsonNode team : ordered) {
            ObjectNode node = teams.addObject();
            String id = JsonUtils.text(team, ID, "");
            node.put(ID, id);
            node.put("abbr", JsonUtils.text(team, ABBREVIATION, ""));
            node.put(NAME, JsonUtils.text(team, DISPLAY_NAME, ""));
            node.put(LOCATION, JsonUtils.text(team, LOCATION, ""));
            node.put(LOGO, JsonUtils.text(team, LOGO, ""));
            JsonNode record = JsonUtils.child(team, RECORD);
            node.put(RECORD, record == null ? "" : JsonUtils.text(record, SUMMARY, ""));
            node.put(STANDING, record == null ? "" : JsonUtils.text(record, STANDING, ""));
            node.put("pickCount", pickCounts.getOrDefault(id, 0));
        }
        return teams;
    }

    /**
     * 选秀前瞻：解析 ESPN「{season} NBA mock draft」文章，提取首轮 30 个预测签位。
     * 文章来自 now.core 新闻接口，入口链接从选秀首页内嵌数据中发现。
     */
    private ObjectNode buildPreview(int season, Map<String, JsonNode> teamsById) {
        ObjectNode node = JsonUtils.newObject();
        node.put(SEASON, season);
        ArrayNode picks = node.putArray(PICKS);
        String home = webClientUtil.get(DRAFT_HOME).block(Duration.ofSeconds(15));
        if (home == null || home.isBlank()) {
            return node;
        }
        String articleId = null;
        String articleSlug = null;
        Matcher matcher = MOCK_LINK.matcher(home);
        while (matcher.find()) {
            String year = matcher.group(2);
            if (year.equals(String.valueOf(season))) {
                articleId = matcher.group(1);
                articleSlug = matcher.group(2) + "-nba-mock-draft" + matcher.group().split("nba-mock-draft", 2)[1];
                break;
            }
        }
        if (articleId == null) {
            return node;
        }
        JsonNode detail = getJson(NEWS_DETAIL + articleId);
        JsonNode headlines = detail == null ? null : JsonUtils.array(detail, "headlines");
        if (headlines == null || headlines.isEmpty()) {
            return node;
        }
        JsonNode article = headlines.get(0);
        ObjectNode source = node.putObject("source");
        source.put(ID, articleId);
        source.put(HEADLINE, JsonUtils.text(article, HEADLINE, ""));
        source.put(PUBLISHED, JsonUtils.text(article, PUBLISHED, ""));
        source.put(URL, "https://www.espn.com/nba/story/_/id/" + articleId + "/" + articleSlug);
        String story = JsonUtils.text(article, "story", "");
        if (story.isEmpty()) {
            return node;
        }
        List<String> headings = new ArrayList<>();
        List<int[]> spans = new ArrayList<>();
        Matcher headingMatcher = MOCK_H2.matcher(story);
        while (headingMatcher.find()) {
            headings.add(cleanText(headingMatcher.group(1)));
            spans.add(new int[]{headingMatcher.start(), headingMatcher.end()});
        }
        for (int i = 0; i < headings.size() && picks.size() < 30; i++) {
            Matcher pickMatcher = Pattern.compile("^(\\d+)\\.\\s*(.+)$").matcher(headings.get(i));
            if (!pickMatcher.find()) {
                continue;
            }
            int pickNo = Integer.parseInt(pickMatcher.group(1));
            String teamLine = pickMatcher.group(2).trim();
            int contentStart = spans.get(i)[1];
            int contentEnd = i + 1 < spans.size() ? spans.get(i + 1)[0] : story.length();
            String segment = contentEnd > contentStart ? story.substring(contentStart, contentEnd) : "";
            if (segment.isBlank()) {
                continue;
            }
            ObjectNode pick = picks.addObject();
            pick.put(PICK, pickNo);
            pick.put("teamLine", teamLine);
            String teamName = teamLine;
            int paren = teamLine.indexOf('(');
            if (paren > 0) {
                teamName = teamLine.substring(0, paren).trim();
            }
            JsonNode team = matchTeam(teamName, teamsById);
            pick.put(TEAM_ABBR, team == null ? "" : JsonUtils.text(team, ABBREVIATION, ""));
            pick.put(TEAM_LOGO, team == null ? "" : JsonUtils.text(team, LOGO, ""));
            Matcher playerMatcher = MOCK_PLAYER.matcher(segment);
            if (playerMatcher.find()) {
                pick.put(PLAYER, cleanText(playerMatcher.group(1)));
                pick.put(POSITION, cleanText(playerMatcher.group(2)));
                pick.put(COLLEGE, cleanText(playerMatcher.group(3)));
            } else {
                Matcher plainMatcher = Pattern.compile(
                                "^([A-Z][A-Za-z'’.\\- ]{2,40})\\s*,\\s*([A-Za-z/ ]{1,15}),\\s*([A-Za-z'’.\\- ]{2,40})")
                        .matcher(cleanText(segment));
                if (plainMatcher.find()) {
                    pick.put(PLAYER, plainMatcher.group(1).trim());
                    pick.put(POSITION, plainMatcher.group(2).trim());
                    pick.put(COLLEGE, plainMatcher.group(3).trim());
                } else {
                    pick.put(PLAYER, "");
                    pick.put(POSITION, "");
                    pick.put(COLLEGE, "");
                }
            }
            Matcher pMatcher = MOCK_P.matcher(segment);
            String blurb = pMatcher.find() ? cleanText(pMatcher.group(1)) : "";
            pick.put("blurb", truncate(blurb, 180));
        }
        return node;
    }

    private JsonNode matchTeam(String name, Map<String, JsonNode> teamsById) {
        String normalized = name.contains(" via ") ? name.substring(0, name.indexOf(" via ")).trim() : name;
        for (JsonNode team : teamsById.values()) {
            if (normalized.equalsIgnoreCase(JsonUtils.text(team, DISPLAY_NAME, ""))) {
                return team;
            }
        }
        for (JsonNode team : teamsById.values()) {
            String display = JsonUtils.text(team, DISPLAY_NAME, "");
            if (!display.isEmpty() && (normalized.contains(display) || display.contains(normalized))) {
                return team;
            }
        }
        return null;
    }

    private ArrayNode buildNews() {
        ArrayNode news = JsonUtils.newArray();
        Set<String> seen = new HashSet<>();
        collectPageNews(news, seen);
        collectApiNews(news, seen);
        return news;
    }

    /**
     * 数据来源与 <a href="https://www.espn.com/nba/draft/news">...</a> 一致：
     * 页面为服务端渲染的 draftcast-automatednews 模块，无参数化公开 API，直接解析内嵌列表。
     */
    private void collectPageNews(ArrayNode news, Set<String> seen) {
        String page = webClientUtil.get(NEWS_PAGE).block(Duration.ofSeconds(12));
        if (page == null || page.isBlank()) {
            return;
        }
        int start = page.indexOf("id=\"draftcast-automatednews\"");
        if (start < 0) {
            return;
        }
        int end = page.indexOf("</ul>", start);
        String block = end > start ? page.substring(start, end) : page.substring(start);
        Matcher matcher = NEWS_ITEM.matcher(block);
        while (matcher.find() && news.size() < NEWS_LIMIT) {
            String href = matcher.group(1);
            String id = matcher.group(2);
            String inner = matcher.group(3);
            if (id.isEmpty() || !seen.add(id)) {
                continue;
            }
            ObjectNode node = news.addObject();
            node.put(ID, id);
            node.put(TITLE, cleanText(firstGroup(NEWS_TITLE, inner)));
            node.put(DESCRIPTION, truncate(cleanText(firstGroup(NEWS_DESC, inner)), 160));
            node.put(PUBLISHED, "");
            node.put(IMAGE, firstGroup(NEWS_IMG, inner));
            node.put(LINK, href.startsWith("http") ? href : "https://www.espn.com" + href);
        }
    }

    private void collectApiNews(ArrayNode news, Set<String> seen) {
        JsonNode root = getJson(NEWS_API);
        JsonNode articles = root == null ? null : JsonUtils.array(root, "articles");
        if (articles == null) {
            return;
        }
        List<JsonNode> matched = new ArrayList<>();
        List<JsonNode> fallback = new ArrayList<>();
        for (JsonNode article : articles) {
            if (fallback.size() < NEWS_LIMIT) {
                fallback.add(article);
            }
            String text = (JsonUtils.text(article, HEADLINE, "") + " "
                    + JsonUtils.text(article, DESCRIPTION, "")).toLowerCase();
            if (text.contains("draft") || text.contains("prospect") || text.contains("mock") || text.contains("选秀")) {
                matched.add(article);
            }
        }
        List<JsonNode> picked = matched.isEmpty() ? fallback : matched;
        for (JsonNode article : picked) {
            if (news.size() >= NEWS_LIMIT) {
                break;
            }
            String id = JsonUtils.text(article, ID, "");
            if (id.isEmpty() || !seen.add(id)) {
                continue;
            }
            ObjectNode node = news.addObject();
            node.put(ID, id);
            node.put(TITLE, JsonUtils.text(article, HEADLINE, ""));
            node.put(DESCRIPTION, JsonUtils.text(article, DESCRIPTION, ""));
            node.put(PUBLISHED, JsonUtils.text(article, PUBLISHED, ""));
            node.put(IMAGE, firstImage(article));
            node.put(LINK, articleLink(article));
        }
    }

    private String firstGroup(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1) : "";
    }

    private String cleanText(String raw) {
        return decodeEntities(HTML_TAG.matcher(raw).replaceAll("")).trim();
    }

    private String decodeEntities(String text) {
        Matcher matcher = getMatcher(text);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String group = matcher.group(1);
            int codePoint = group.startsWith("x") || group.startsWith("X")
                    ? Integer.parseInt(group.substring(1), 16)
                    : Integer.parseInt(group);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(codePoint))));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static @NonNull Matcher getMatcher(String text) {
        String s = text.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
                .replace("&mdash;", "—")
                .replace("&ndash;", "–")
                .replace("&rsquo;", "’")
                .replace("&lsquo;", "‘")
                .replace("&ldquo;", "“")
                .replace("&rdquo;", "”");
        return NUM_ENTITY.matcher(s);
    }

    private String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    private String firstImage(JsonNode article) {
        JsonNode images = JsonUtils.array(article, "images");
        if (images == null || images.isEmpty()) {
            return "";
        }
        return JsonUtils.text(images.get(0), URL, "");
    }

    private String articleLink(JsonNode article) {
        JsonNode links = JsonUtils.child(article, LINKS);
        JsonNode web = links == null ? null : JsonUtils.child(links, "web");
        return web == null ? "" : JsonUtils.text(web, HREF, "");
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
                    String id = athleteId(athleteRef(pick));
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

    /**
     * 球员选秀资料：读库优先（athletes 快照分区），未命中回源 ESPN 并写穿入库
     */
    private GetDraftAthleteRes loadOrFetchAthleteDetail(int season, String athleteId) {
        JsonNode stored = findStoredAthlete(season, athleteId);
        if (stored != null) {
            return toAthleteRes(stored);
        }
        JsonNode fetched = fetchAthleteJson(season, athleteId);
        if (fetched == null) {
            return null;
        }
        mergeAndSaveAthletes(season, Map.of(athleteId, fetched));
        return toAthleteRes(fetched);
    }

    private JsonNode fetchAthleteJson(int season, String athleteId) {
        JsonNode athlete = getJson(CORE + season + "/draft/athletes/" + athleteId + "?lang=en&region=us");
        if (athlete == null || JsonUtils.child(athlete, "error") != null) {
            return null;
        }
        return buildAthleteJson(athlete, athleteId);
    }

    private ObjectNode buildAthleteJson(JsonNode athlete, String fallbackId) {
        JsonNode position = JsonUtils.child(athlete, POSITION);
        College college = resolveCollege(athlete);
        JsonNode logo = JsonUtils.child(athlete, LOGO);
        String collegeLogo = logo == null ? "" : JsonUtils.text(logo, HREF, "");
        String overallRank = "";
        String positionRank = "";
        JsonNode attributes = JsonUtils.array(athlete, "attributes");
        if (attributes != null) {
            for (JsonNode attr : attributes) {
                String name = JsonUtils.text(attr, NAME, "");
                String display = JsonUtils.text(attr, "displayValue", "");
                if (display.isEmpty() || attr.path("value").asDouble(0) <= 0) {
                    continue;
                }
                if (OVERALL.equals(name)) {
                    overallRank = display;
                } else if ("rank".equals(name)) {
                    positionRank = display;
                }
            }
        }
        ObjectNode node = JsonUtils.newObject();
        node.put(ID, JsonUtils.text(athlete, ID, fallbackId));
        node.put(NAME, text(athlete, FULL_NAME));
        node.put(POSITION, position == null ? "" : text(position, ABBREVIATION));
        node.put("positionName", position == null ? "" : text(position, NAME));
        node.put(HEIGHT, text(athlete, "displayHeight"));
        node.put(WEIGHT, text(athlete, "displayWeight"));
        node.put(COLLEGE, college.name());
        node.put("collegeLogo", collegeLogo.isEmpty() ? college.logo() : collegeLogo);
        node.put("headshot", athleteHeadshot(athlete));
        node.put("overallRank", overallRank);
        node.put("positionRank", positionRank);
        node.set("sections", buildAnalysisSectionsJson(athlete));
        return node;
    }

    private GetDraftAthleteRes toAthleteRes(JsonNode node) {
        GetDraftAthleteRes.Builder builder = GetDraftAthleteRes.newBuilder()
                .setId(text(node, ID))
                .setName(text(node, NAME))
                .setPosition(text(node, POSITION))
                .setPositionName(text(node, "positionName"))
                .setHeight(text(node, HEIGHT))
                .setWeight(text(node, WEIGHT))
                .setCollege(text(node, COLLEGE))
                .setCollegeLogo(text(node, "collegeLogo"))
                .setHeadshot(text(node, "headshot"))
                .setOverallRank(text(node, "overallRank"))
                .setPositionRank(text(node, "positionRank"));
        JsonNode sections = JsonUtils.array(node, "sections");
        if (sections != null) {
            for (JsonNode section : sections) {
                DraftAnalysisSection.Builder sectionBuilder = DraftAnalysisSection.newBuilder()
                        .setKey(text(section, "key"))
                        .setTitle(text(section, TITLE));
                JsonNode paragraphs = JsonUtils.array(section, "paragraphs");
                if (paragraphs != null) {
                    for (JsonNode paragraph : paragraphs) {
                        sectionBuilder.addParagraphs(DraftAnalysisParagraph.newBuilder()
                                .setLabel(text(paragraph, "label"))
                                .setText(text(paragraph, TEXT)));
                    }
                }
                JsonNode links = JsonUtils.array(section, LINKS);
                if (links != null) {
                    for (JsonNode link : links) {
                        sectionBuilder.addLinks(DraftAnalysisLink.newBuilder()
                                .setText(text(link, TEXT))
                                .setUrl(text(link, URL)));
                    }
                }
                builder.addSections(sectionBuilder);
            }
        }
        return builder.build();
    }

    private JsonNode findStoredAthlete(int season, String athleteId) {
        JsonNode root = loadAthletesRoot(season);
        if (root == null) {
            return null;
        }
        JsonNode athletes = JsonUtils.array(root, ATHLETES);
        if (athletes == null) {
            return null;
        }
        for (JsonNode athlete : athletes) {
            if (athleteId.equals(text(athlete, ID))) {
                return athlete;
            }
        }
        return null;
    }

    private JsonNode loadAthletesRoot(int season) {
        DraftSnapshot snapshot = snapshotRepository
                .findBySeasonAndSection(season, ATHLETES_SECTION)
                .block(Duration.ofSeconds(10));
        if (snapshot == null || snapshot.getPayload() == null || snapshot.getPayload().isBlank()) {
            return null;
        }
        return JsonUtils.readTree(snapshot.getPayload());
    }

    /**
     * 合并写入 athletes 分区（按 id 覆盖去重），同实例内串行避免并发写互相覆盖
     */
    private synchronized void mergeAndSaveAthletes(int season, Map<String, JsonNode> details) {
        if (details.isEmpty()) {
            return;
        }
        Map<String, JsonNode> merged = new LinkedHashMap<>();
        JsonNode existingRoot = loadAthletesRoot(season);
        if (existingRoot != null) {
            JsonNode athletes = JsonUtils.array(existingRoot, ATHLETES);
            if (athletes != null) {
                for (JsonNode athlete : athletes) {
                    String id = text(athlete, ID);
                    if (!id.isEmpty()) {
                        merged.put(id, athlete);
                    }
                }
            }
        }
        merged.putAll(details);
        ObjectNode root = JsonUtils.newObject();
        root.put(SEASON, season);
        root.put(VERSION, ATHLETES_SCHEMA_VERSION);
        ArrayNode athletes = root.putArray(ATHLETES);
        for (JsonNode athlete : merged.values()) {
            athletes.add(athlete);
        }
        save(season, ATHLETES_SECTION, root);
    }

    /**
     * 页面加载后后台预热：把该届签位/待选新秀缺失的球员资料并发拉取并落库，点击时直接读库
     */
    private void warmAthletesIfNeeded(int season) {
        if (warmedSeasons.contains(season) || !warmingSeasons.add(season)) {
            return;
        }
        Mono.<Void>fromRunnable(() -> {
                    if (doWarmAthletes(season)) {
                        warmedSeasons.add(season);
                    }
                })
                .subscribeOn(Schedulers.boundedElastic())
                .doFinally(signal -> warmingSeasons.remove(season))
                .subscribe(ignored -> { },
                        e -> log.warn("预热选秀球员资料失败 season={} err={}", season, e.toString()));
    }

    private boolean doWarmAthletes(int season) {
        Set<String> needed = collectNeededAthleteIds(season);
        if (needed.isEmpty()) {
            return true;
        }
        JsonNode root = loadAthletesRoot(season);
        Set<String> stored = new HashSet<>();
        JsonNode athletes = root == null ? null : JsonUtils.array(root, ATHLETES);
        if (athletes != null) {
            for (JsonNode athlete : athletes) {
                String id = text(athlete, ID);
                if (!id.isEmpty()) {
                    stored.add(id);
                }
            }
        }
        List<String> missing = needed.stream().filter(id -> !stored.contains(id)).toList();
        if (missing.isEmpty()) {
            return true;
        }
        Map<String, JsonNode> nodes = fetchAthleteNodesByIds(season, missing);
        if (nodes.isEmpty()) {
            return false;
        }
        prefetchColleges(nodes.values());
        Map<String, JsonNode> details = new LinkedHashMap<>();
        nodes.forEach((id, athlete) -> details.put(id, buildAthleteJson(athlete, id)));
        mergeAndSaveAthletes(season, details);
        log.info("选秀球员资料预热完成 season={} 需要={} 新增={}", season, missing.size(), details.size());
        return true;
    }

    private Set<String> collectNeededAthleteIds(int season) {
        Set<String> ids = new LinkedHashSet<>();
        Map<String, String> sections = loadSections(season).block(Duration.ofSeconds(10));
        if (sections == null) {
            return ids;
        }
        JsonNode rounds = parseOrEmpty(sections.get(ROUNDS));
        JsonNode roundArr = JsonUtils.array(rounds, ROUNDS);
        if (roundArr != null) {
            for (JsonNode round : roundArr) {
                JsonNode picks = JsonUtils.array(round, PICKS);
                if (picks == null) {
                    continue;
                }
                for (JsonNode pick : picks) {
                    String id = text(pick, ATHLETE_ID);
                    if (!id.isEmpty()) {
                        ids.add(id);
                    }
                }
            }
        }
        JsonNode prospects = parseOrEmpty(sections.get(PROSPECTS));
        JsonNode prospectArr = JsonUtils.array(prospects, PROSPECTS);
        if (prospectArr != null) {
            for (JsonNode prospect : prospectArr) {
                String id = text(prospect, ID);
                if (!id.isEmpty()) {
                    ids.add(id);
                }
            }
        }
        return ids;
    }

    private Map<String, JsonNode> fetchAthleteNodesByIds(int season, List<String> ids) {
        Map<String, JsonNode> nodes = new ConcurrentHashMap<>();
        try (ForkJoinPool pool = new ForkJoinPool(8)) {
            pool.submit(() -> ids.parallelStream().forEach(id -> {
                JsonNode athlete = getJson(CORE + season + "/draft/athletes/" + id + "?lang=en&region=us");
                if (athlete != null && JsonUtils.child(athlete, "error") == null) {
                    nodes.put(id, athlete);
                }
            })).join();
        }
        return nodes;
    }

    private College resolveCollege(JsonNode athlete) {
        JsonNode collegeNode = JsonUtils.child(athlete, COLLEGE);
        String ref = collegeNode == null ? "" : JsonUtils.text(collegeNode, REF, "");
        if (!ref.isEmpty()) {
            College college = loadCollege(ref);
            if (!college.name().isEmpty()) {
                return college;
            }
        }
        return new College(JsonUtils.text(athlete, "leagueAffiliation", ""), "");
    }

    private void prefetchColleges(Collection<JsonNode> nodes) {
        Set<String> refs = new LinkedHashSet<>();
        for (JsonNode athlete : nodes) {
            JsonNode collegeNode = JsonUtils.child(athlete, COLLEGE);
            String ref = collegeNode == null ? "" : JsonUtils.text(collegeNode, REF, "");
            if (!ref.isEmpty() && !collegeCache.containsKey(ref)) {
                refs.add(ref);
            }
        }
        if (refs.isEmpty()) {
            return;
        }
        try (ForkJoinPool pool = new ForkJoinPool(8)) {
            pool.submit(() -> refs.parallelStream().forEach(ref -> {
                College college = loadCollege(ref);
                if (college.name().isEmpty()) {
                    collegeCache.putIfAbsent(ref, college);
                }
            })).join();
        }
    }

    private College loadCollege(String ref) {
        College cached = collegeCache.get(ref);
        if (cached != null) {
            return cached;
        }
        JsonNode collegeJson = getJson(ref);
        if (collegeJson == null) {
            return new College("", "");
        }
        String name = JsonUtils.text(collegeJson, NAME, "");
        if (name.isEmpty()) {
            return new College("", "");
        }
        String logo = "";
        JsonNode logos = JsonUtils.array(collegeJson, "logos");
        if (logos != null && !logos.isEmpty()) {
            logo = JsonUtils.text(logos.get(0), HREF, "");
        }
        College resolved = new College(name, logo);
        collegeCache.put(ref, resolved);
        return resolved;
    }

    private String athleteHeadshot(JsonNode athlete) {
        JsonNode athleteRef = JsonUtils.child(athlete, "athlete");
        if (athleteRef == null) {
            return "";
        }
        Matcher matcher = ATHLETE_ID_REF.matcher(JsonUtils.text(athleteRef, REF, ""));
        if (!matcher.find()) {
            return "";
        }
        return "https://a.espncdn.com/i/headshots/mens-college-basketball/players/full/"
                + matcher.group(1) + ".png";
    }

    private ArrayNode buildAnalysisSectionsJson(JsonNode athlete) {
        Map<String, String> rawByType = new LinkedHashMap<>();
        JsonNode analysis = JsonUtils.array(athlete, "analysis");
        if (analysis != null) {
            for (JsonNode item : analysis) {
                String type = JsonUtils.text(item, "type", "");
                String text = JsonUtils.text(item, TEXT, "");
                if (type.isEmpty() || "video".equals(type) || text.isBlank()) {
                    continue;
                }
                rawByType.put(type, text);
            }
        }
        ArrayNode sections = JsonUtils.newArray();
        LinkedHashSet<String> handled = new LinkedHashSet<>();
        for (String type : ANALYSIS_ORDER) {
            String raw = rawByType.get(type);
            if (raw != null) {
                appendSectionJson(sections, type, raw);
                handled.add(type);
            }
        }
        for (Map.Entry<String, String> entry : rawByType.entrySet()) {
            if (!handled.contains(entry.getKey())) {
                appendSectionJson(sections, entry.getKey(), entry.getValue());
            }
        }
        return sections;
    }

    private void appendSectionJson(ArrayNode sections, String type, String raw) {
        ParsedAnalysis parsed = parseAnalysis(raw);
        if (parsed.paragraphs().isEmpty() && parsed.links().isEmpty()) {
            return;
        }
        ObjectNode section = sections.addObject();
        section.put("key", type);
        section.put(TITLE, ANALYSIS_TITLES.getOrDefault(type, type));
        ArrayNode paragraphs = section.putArray("paragraphs");
        for (Paragraph paragraph : parsed.paragraphs()) {
            ObjectNode node = paragraphs.addObject();
            node.put("label", paragraph.label());
            node.put(TEXT, paragraph.text());
        }
        if (!parsed.links().isEmpty()) {
            ArrayNode links = section.putArray(LINKS);
            for (Link link : parsed.links()) {
                ObjectNode node = links.addObject();
                node.put(TEXT, link.text());
                node.put(URL, link.url());
            }
        }
    }

    /**
     * 选秀评析为 ESPN 富文本（b/br/a/li/i/style），转换为纯文本段落 + 外链，避免前端直接渲染 HTML
     */
    private ParsedAnalysis parseAnalysis(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ParsedAnalysis(List.of(), List.of());
        }
        String text = STYLE_BLOCK.matcher(raw).replaceAll("");
        Map<String, String> linkMap = new LinkedHashMap<>();
        Matcher anchor = ANCHOR.matcher(text);
        StringBuilder withoutAnchors = new StringBuilder();
        while (anchor.find()) {
            String href = anchor.group(1).trim();
            String title = decodeEntities(HTML_TAG.matcher(anchor.group(2)).replaceAll("")).trim();
            if ((href.startsWith("https://") || href.startsWith("http://"))
                    && !title.isEmpty() && !linkMap.containsKey(href)) {
                linkMap.put(href, title);
            }
            anchor.appendReplacement(withoutAnchors, "");
        }
        anchor.appendTail(withoutAnchors);
        List<Link> links = new ArrayList<>();
        linkMap.forEach((url, title) -> links.add(new Link(title, url)));
        List<Paragraph> paragraphs = new ArrayList<>();
        int totalChars = 0;
        for (String block : BLOCK_SPLIT.split(withoutAnchors.toString())) {
            String label = "";
            String rest = block;
            Matcher lead = LEAD_BOLD.matcher(block);
            if (lead.find()) {
                label = cleanLabel(lead.group(1));
                rest = block.substring(lead.end());
            }
            String content = decodeEntities(HTML_TAG.matcher(rest).replaceAll(""))
                    .replaceAll("[\\r\\n\\t]+", " ")
                    .replaceAll(" {2,}", " ")
                    .trim();
            if (content.isEmpty() || "read".equalsIgnoreCase(label)) {
                continue;
            }
            if (totalChars + content.length() > ANALYSIS_MAX_CHARS) {
                int remain = ANALYSIS_MAX_CHARS - totalChars;
                if (remain > 40) {
                    paragraphs.add(new Paragraph(label, content.substring(0, remain) + "…"));
                }
                break;
            }
            paragraphs.add(new Paragraph(label, content));
            totalChars += content.length();
        }
        return new ParsedAnalysis(paragraphs, links);
    }

    private String cleanLabel(String raw) {
        String label = decodeEntities(HTML_TAG.matcher(raw).replaceAll(""))
                .trim()
                .replaceAll("[:：]+$", "")
                .trim();
        return PARAGRAPH_LABELS.getOrDefault(label.toLowerCase(), label);
    }

    private record College(String name, String logo) {
    }

    private record Paragraph(String label, String text) {
    }

    private record Link(String text, String url) {
    }

    private record ParsedAnalysis(List<Paragraph> paragraphs, List<Link> links) {
    }

    private String athleteRef(JsonNode pick) {
        JsonNode athlete = JsonUtils.child(pick, "athlete");
        return athlete == null ? "" : JsonUtils.text(athlete, REF, "");
    }

    private String athleteId(String ref) {
        if (ref == null || ref.isEmpty()) {
            return "";
        }
        Matcher matcher = ATHLETE_ID_REF.matcher(ref);
        return matcher.find() ? matcher.group(1) : "";
    }

    private String refId(JsonNode refNode) {
        if (refNode == null) {
            return "";
        }
        String ref = JsonUtils.text(refNode, REF, "");
        Matcher matcher = TEAM_REF.matcher(ref);
        return matcher.find() ? matcher.group(1) : "";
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

    private GetDraftPageRes compose(int season, Map<String, String> sections) {
        return GetDraftPageRes.newBuilder()
                .setSeason(season)
                .setMeta(buildMetaInfo(parseOrEmpty(sections.get(META))))
                .setRounds(buildRoundsInfo(parseOrEmpty(sections.get(ROUNDS))))
                .setTeams(buildTeamsInfo(parseOrEmpty(sections.get(TEAMS))))
                .setProspects(buildProspectsInfo(parseOrEmpty(sections.get(PROSPECTS))))
                .setPreview(buildPreviewInfo(parseOrEmpty(sections.get("preview"))))
                .setNews(buildNewsInfo(parseOrEmpty(sections.get(NEWS))))
                .build();
    }

    private DraftMetaInfo buildMetaInfo(JsonNode node) {
        return DraftMetaInfo.newBuilder()
                .setSeason(node.path(SEASON).asInt())
                .setDisplayName(text(node, DISPLAY_NAME))
                .setShortName(text(node, "shortName"))
                .setRounds(node.path(ROUNDS).asInt())
                .setStartDate(text(node, START_DATE))
                .setStatus(text(node, STATUS))
                .setUpdated(text(node, "updated"))
                .build();
    }

    private DraftRoundsInfo buildRoundsInfo(JsonNode node) {
        DraftRoundsInfo.Builder builder = DraftRoundsInfo.newBuilder()
                .setSeason(node.path(SEASON).asInt())
                .setVersion(node.path(VERSION).asInt());
        JsonNode rounds = JsonUtils.array(node, ROUNDS);
        if (rounds != null) {
            for (JsonNode round : rounds) {
                DraftRoundInfo.Builder roundBuilder = DraftRoundInfo.newBuilder()
                        .setNumber(round.path(NUMBER).asInt())
                        .setDisplayName(text(round, DISPLAY_NAME));
                JsonNode picks = JsonUtils.array(round, PICKS);
                if (picks != null) {
                    for (JsonNode pick : picks) {
                        roundBuilder.addPicks(buildPickInfo(pick));
                    }
                }
                builder.addRounds(roundBuilder);
            }
        }
        return builder.build();
    }

    private DraftPickInfo buildPickInfo(JsonNode pick) {
        return DraftPickInfo.newBuilder()
                .setOverall(pick.path(OVERALL).asInt())
                .setPick(pick.path(PICK).asInt())
                .setRound(pick.path(ROUND).asInt())
                .setTraded(pick.path(TRADED).asBoolean(false))
                .setTradeNote(text(pick, TRADE_NOTE))
                .setStatus(text(pick, STATUS))
                .setTeamId(text(pick, TEAM_ID))
                .setTeamAbbr(text(pick, TEAM_ABBR))
                .setTeamName(text(pick, "teamName"))
                .setTeamLogo(text(pick, TEAM_LOGO))
                .setAthleteId(text(pick, ATHLETE_ID))
                .setAthleteName(text(pick, "athleteName"))
                .build();
    }

    private DraftTeamsInfo buildTeamsInfo(JsonNode node) {
        DraftTeamsInfo.Builder builder = DraftTeamsInfo.newBuilder()
                .setSeason(node.path(SEASON).asInt());
        JsonNode teams = JsonUtils.array(node, TEAMS);
        if (teams != null) {
            for (JsonNode team : teams) {
                builder.addTeams(DraftTeamInfo.newBuilder()
                        .setId(text(team, ID))
                        .setAbbr(text(team, "abbr"))
                        .setName(text(team, NAME))
                        .setLocation(text(team, LOCATION))
                        .setLogo(text(team, LOGO))
                        .setRecord(text(team, RECORD))
                        .setStanding(text(team, STANDING))
                        .setPickCount(team.path("pickCount").asInt()));
            }
        }
        return builder.build();
    }

    private DraftProspectsInfo buildProspectsInfo(JsonNode node) {
        DraftProspectsInfo.Builder builder = DraftProspectsInfo.newBuilder()
                .setSeason(node.path(SEASON).asInt());
        JsonNode prospects = JsonUtils.array(node, PROSPECTS);
        if (prospects != null) {
            for (JsonNode prospect : prospects) {
                builder.addProspects(DraftProspectInfo.newBuilder()
                        .setId(text(prospect, ID))
                        .setName(text(prospect, NAME))
                        .setPosition(text(prospect, POSITION))
                        .setHeight(text(prospect, HEIGHT))
                        .setWeight(text(prospect, WEIGHT)));
            }
        }
        return builder.build();
    }

    private DraftPreviewInfo buildPreviewInfo(JsonNode node) {
        DraftPreviewInfo.Builder builder = DraftPreviewInfo.newBuilder()
                .setSeason(node.path(SEASON).asInt());
        JsonNode source = JsonUtils.child(node, "source");
        if (source != null && source.isObject() && !source.isEmpty()) {
            builder.setSource(DraftPreviewSourceInfo.newBuilder()
                    .setId(text(source, ID))
                    .setHeadline(text(source, HEADLINE))
                    .setPublished(text(source, PUBLISHED))
                    .setUrl(text(source, URL)));
        }
        JsonNode picks = JsonUtils.array(node, PICKS);
        if (picks != null) {
            for (JsonNode pick : picks) {
                builder.addPicks(DraftPreviewPickInfo.newBuilder()
                        .setPick(pick.path(PICK).asInt())
                        .setTeamLine(text(pick, "teamLine"))
                        .setTeamAbbr(text(pick, TEAM_ABBR))
                        .setTeamLogo(text(pick, TEAM_LOGO))
                        .setPlayer(text(pick, PLAYER))
                        .setPosition(text(pick, POSITION))
                        .setCollege(text(pick, COLLEGE))
                        .setBlurb(text(pick, "blurb")));
            }
        }
        return builder.build();
    }

    private DraftNewsInfo buildNewsInfo(JsonNode node) {
        DraftNewsInfo.Builder builder = DraftNewsInfo.newBuilder()
                .setSeason(node.path(SEASON).asInt());
        JsonNode news = JsonUtils.array(node, NEWS);
        if (news != null) {
            for (JsonNode item : news) {
                builder.addNews(DraftNewsItemInfo.newBuilder()
                        .setId(text(item, ID))
                        .setTitle(text(item, TITLE))
                        .setDescription(text(item, DESCRIPTION))
                        .setPublished(text(item, PUBLISHED))
                        .setImage(text(item, IMAGE))
                        .setLink(text(item, LINK)));
            }
        }
        return builder.build();
    }

    private String text(JsonNode node, String field) {
        return JsonUtils.text(node, field, "");
    }

    private JsonNode parseOrEmpty(String payload) {
        return payload == null || payload.isBlank()
                ? JsonUtils.newObject()
                : JsonUtils.readTree(payload);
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
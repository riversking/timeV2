package com.rivers.nba.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.rivers.core.client.WebClientUtil;
import com.rivers.core.util.JsonUtils;
import com.rivers.nba.GetDraftAthleteRes;
import com.rivers.nba.entity.DraftSnapshot;
import com.rivers.nba.repository.DraftSnapshotRepository;
import com.rivers.nba.service.IDraftAthleteService;
import com.rivers.nba.support.DraftAthleteMapper;
import com.rivers.nba.support.DraftSnapshotBuilder;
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
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.rivers.nba.constant.DraftJsonKeys.*;
import static com.rivers.nba.support.DraftProtoAssembler.parseOrEmpty;
import static com.rivers.nba.support.DraftProtoAssembler.text;

@Service
@Slf4j
public class DraftAthleteServiceImpl implements IDraftAthleteService {

    private static final String CORE = "https://sports.core.api.espn.com/v2/sports/basketball/leagues/nba/seasons/";

    private static final String ATHLETES_SECTION = ATHLETES;

    private static final int ATHLETES_SCHEMA_VERSION = 1;

    private static final String ATHLETES_LOCK_PREFIX = "nba:draft:athletes:lock:";

    private static final Duration LOCK_TTL = Duration.ofSeconds(30);

    private static final int LOCK_MAX_RETRIES = 120;

    private static final Duration LOCK_RETRY_INTERVAL = Duration.ofMillis(100);

    private final DraftSnapshotRepository snapshotRepository;

    private final WebClientUtil webClientUtil;

    private final ReactiveStringRedisTemplate redisTemplate;

    private final Cache<String, College> collegeCache = Caffeine.newBuilder()
            .maximumSize(512)
            .expireAfterWrite(Duration.ofHours(12))
            .build();

    private final Set<Integer> warmingSeasons = ConcurrentHashMap.newKeySet();

    private final Set<Integer> warmedSeasons = ConcurrentHashMap.newKeySet();

    public DraftAthleteServiceImpl(DraftSnapshotRepository snapshotRepository, WebClientUtil webClientUtil,
                                   ReactiveStringRedisTemplate redisTemplate) {
        this.snapshotRepository = snapshotRepository;
        this.webClientUtil = webClientUtil;
        this.redisTemplate = redisTemplate;
    }

    /**
     * 球员选秀资料：读库优先（athletes 快照分区），未命中回源 ESPN 并写穿入库
     */
    @Override
    public GetDraftAthleteRes loadOrFetchAthleteDetail(int season, String athleteId) {
        JsonNode stored = findStoredAthlete(season, athleteId);
        if (stored != null) {
            return DraftAthleteMapper.toAthleteRes(stored);
        }
        JsonNode fetched = fetchAthleteJson(season, athleteId);
        if (fetched == null) {
            return null;
        }
        mergeAndSaveAthletes(season, Map.of(athleteId, fetched));
        return DraftAthleteMapper.toAthleteRes(fetched);
    }

    private JsonNode fetchAthleteJson(int season, String athleteId) {
        JsonNode athlete = getJson(CORE + season + "/draft/athletes/" + athleteId + "?lang=en&region=us");
        if (athlete == null || JsonUtils.child(athlete, "error") != null) {
            return null;
        }
        return buildAthleteJson(athlete, athleteId);
    }

    @Override
    public ObjectNode buildAthleteJson(JsonNode athlete, String fallbackId) {
        College college = resolveCollege(athlete);
        return DraftAthleteMapper.buildAthleteJson(athlete, fallbackId, college.name(), college.logo());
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
     * 合并写入 athletes 分区（按 id 覆盖去重）。
     * 多实例通过 Redis 短锁串行化读-合并-写；Redis 异常时降级为单实例内 synchronized。
     */
    @Override
    public void mergeAndSaveAthletes(int season, Map<String, JsonNode> details) {
        if (details.isEmpty()) {
            return;
        }
        String lockKey = ATHLETES_LOCK_PREFIX + season;
        String token = UUID.randomUUID().toString();
        boolean locked = tryLock(lockKey, token);
        try {
            synchronized (this) {
                mergeAndSaveAthletesLocked(season, details);
            }
        } finally {
            if (locked) {
                releaseLock(lockKey, token);
            }
        }
    }

    private void mergeAndSaveAthletesLocked(int season, Map<String, JsonNode> details) {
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

    private boolean tryLock(String lockKey, String token) {
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(lockKey, token, LOCK_TTL)
                .filter(Boolean::booleanValue)
                .switchIfEmpty(Mono.error(new LockNotAcquiredException()))
                .retryWhen(Retry.fixedDelay(LOCK_MAX_RETRIES, LOCK_RETRY_INTERVAL)
                        .filter(LockNotAcquiredException.class::isInstance))
                .onErrorResume(e -> {
                    log.warn("选秀资料写锁未获取，降级本地串行: key={}, err={}", lockKey, e.getMessage());
                    return Mono.just(false);
                })
                .block(Duration.ofSeconds(16));
        return Boolean.TRUE.equals(acquired);
    }

    private void releaseLock(String lockKey, String token) {
        redisTemplate.opsForValue().get(lockKey)
                .filter(token::equals)
                .flatMap(current -> redisTemplate.delete(lockKey))
                .onErrorResume(e -> {
                    log.warn("选秀资料写锁释放失败: key={}, err={}", lockKey, e.getMessage());
                    return Mono.empty();
                })
                .block(Duration.ofSeconds(2));
    }

    private static final class LockNotAcquiredException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /**
     * 页面加载后后台预热：把该届签位/待选新秀缺失的球员资料并发拉取并落库，点击时直接读库
     */
    @Override
    public void warmAthletesIfNeeded(int season, Map<String, String> sections) {
        if (warmedSeasons.contains(season) || !warmingSeasons.add(season)) {
            return;
        }
        Mono.<Void>fromRunnable(() -> {
                    if (doWarmAthletes(season, sections)) {
                        warmedSeasons.add(season);
                    }
                })
                .subscribeOn(Schedulers.boundedElastic())
                .doFinally(signal -> warmingSeasons.remove(season))
                .subscribe(ignored -> {
                        },
                        e -> log.warn("预热选秀球员资料失败 season={} err={}", season, e.toString()));
    }

    private boolean doWarmAthletes(int season, Map<String, String> sections) {
        Set<String> needed = collectNeededAthleteIds(sections);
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

    private Set<String> collectNeededAthleteIds(Map<String, String> sections) {
        Set<String> ids = new LinkedHashSet<>();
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
        DraftSnapshotBuilder.runConcurrently(ids, id -> {
            JsonNode athlete = getJson(CORE + season + "/draft/athletes/" + id + "?lang=en&region=us");
            if (athlete != null && JsonUtils.child(athlete, "error") == null) {
                nodes.put(id, athlete);
            }
        });
        return nodes;
    }

    @Override
    public void clearWarmed(int season) {
        warmedSeasons.remove(season);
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

    @Override
    public void prefetchColleges(Collection<JsonNode> nodes) {
        Set<String> refs = new LinkedHashSet<>();
        for (JsonNode athlete : nodes) {
            JsonNode collegeNode = JsonUtils.child(athlete, COLLEGE);
            String ref = collegeNode == null ? "" : JsonUtils.text(collegeNode, REF, "");
            if (!ref.isEmpty() && collegeCache.getIfPresent(ref) == null) {
                refs.add(ref);
            }
        }
        if (refs.isEmpty()) {
            return;
        }
        DraftSnapshotBuilder.runConcurrently(refs, ref -> {
            College college = loadCollege(ref);
            if (college.name().isEmpty()) {
                collegeCache.put(ref, college);
            }
        });
    }

    private College loadCollege(String ref) {
        College cached = collegeCache.getIfPresent(ref);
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

    /**
     * 选秀评析为 ESPN 富文本（b/br/a/li/i/style），转换为纯文本段落 + 外链，避免前端直接渲染 HTML
     */
    private record College(String name, String logo) {
    }

    private JsonNode getJson(String url) {
        String body = webClientUtil.get(url).block(Duration.ofSeconds(12));
        return body == null ? null : JsonUtils.readTree(body);
    }

    private void save(int season, String section, ObjectNode payload) {
        snapshotRepository.upsert(season, section, payload.toString()).block(Duration.ofSeconds(10));
    }

}

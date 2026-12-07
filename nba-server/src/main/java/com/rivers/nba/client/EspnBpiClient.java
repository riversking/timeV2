package com.rivers.nba.client;

import com.rivers.core.client.WebClientUtil;
import com.rivers.core.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * ESPN BPI（Basketball Power Index）客户端：一次返回 bpi / projections / playoffs 三个维度的
 * 球队实力与预测数据（官方 fitt v3 接口，无需密钥）。
 * <p>
 * 数据每日更新，本地缓存 10 分钟；启动时预热一次，避免首个请求等待上游。
 *
 * @author rivers
 * @since 2026-11-29
 */
@Slf4j
@Component
public class EspnBpiClient {

    private static final String URL =
            "https://site.api.espn.com/apis/fitt/v3/sports/basketball/nba/powerindex?limit=50";

    private static final long CACHE_MILLIS = 10 * 60 * 1000L;

    private final WebClientUtil webClientUtil;

    private final AtomicReference<CachedSnapshot> cache = new AtomicReference<>();

    public EspnBpiClient(WebClientUtil webClientUtil) {
        this.webClientUtil = webClientUtil;
    }

    public Mono<BpiSnapshot> fetch() {
        CachedSnapshot cached = cache.get();
        if (cached != null && System.currentTimeMillis() - cached.time() < CACHE_MILLIS) {
            return Mono.just(cached.snapshot());
        }
        return webClientUtil.get(URL)
                .map(EspnBpiClient::parse)
                .doOnNext(snapshot -> cache.set(new CachedSnapshot(snapshot, System.currentTimeMillis())))
                .onErrorResume(e -> {
                    log.warn("ESPN BPI 拉取失败: {}", e.getMessage());
                    CachedSnapshot stale = cache.get();
                    return stale != null
                            ? Mono.just(stale.snapshot())
                            : Mono.just(empty());
                });
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        fetch().subscribe(snapshot -> { },
                e -> log.warn("预热 ESPN BPI 失败: {}", e.getMessage()));
    }

    static BpiSnapshot parse(String json) {
        JsonNode root = JsonUtils.readTree(json);
        String season = JsonUtils.text(JsonUtils.child(root, "currentSeason"), "displayName", "");
        String lastUpdated = JsonUtils.text(root, "lastUpdated", "");
        List<BpiCategoryData> categories = parseCategories(JsonUtils.array(root, "categories"));
        List<BpiTeamRowData> teams = parseTeams(JsonUtils.array(root, "teams"));
        return new BpiSnapshot(season, lastUpdated, categories, teams);
    }

    private static List<BpiCategoryData> parseCategories(JsonNode rows) {
        if (rows == null) {
            return List.of();
        }
        List<BpiCategoryData> categories = new ArrayList<>(rows.size());
        for (JsonNode row : rows) {
            List<String> labels = textList(JsonUtils.array(row, "labels"));
            List<String> names = textList(JsonUtils.array(row, "names"));
            List<String> displayNames = textList(JsonUtils.array(row, "displayNames"));
            List<String> descriptions = textList(JsonUtils.array(row, "descriptions"));
            List<BpiColumnData> columns = new ArrayList<>(names.size());
            for (int i = 0; i < names.size(); i++) {
                columns.add(new BpiColumnData(
                        names.get(i),
                        at(labels, i),
                        at(displayNames, i),
                        at(descriptions, i)));
            }
            categories.add(new BpiCategoryData(
                    JsonUtils.text(row, "name", ""),
                    JsonUtils.text(row, "displayName", ""),
                    columns));
        }
        return categories;
    }

    private static List<BpiTeamRowData> parseTeams(JsonNode rows) {
        if (rows == null) {
            return List.of();
        }
        List<BpiTeamRowData> teams = new ArrayList<>(rows.size());
        for (JsonNode row : rows) {
            JsonNode team = JsonUtils.child(row, "team");
            if (team == null) {
                continue;
            }
            String abbr = StringUtils.trimToEmpty(JsonUtils.text(team, "abbreviation"));
            Map<String, BpiValues> values = new LinkedHashMap<>();
            JsonNode categories = JsonUtils.array(row, "categories");
            if (categories != null) {
                for (JsonNode category : categories) {
                    values.put(JsonUtils.text(category, "name", ""),
                            new BpiValues(textList(JsonUtils.array(category, "totals")),
                                    textList(JsonUtils.array(category, "ranks"))));
                }
            }
            teams.add(new BpiTeamRowData(
                    JsonUtils.text(team, "id", ""),
                    abbr,
                    JsonUtils.text(team, "displayName", ""),
                    JsonUtils.text(team, "shortDisplayName", ""),
                    logo(team, abbr),
                    values));
        }
        return teams;
    }

    private static String logo(JsonNode team, String abbr) {
        JsonNode logos = JsonUtils.array(team, "logos");
        if (logos != null) {
            for (JsonNode logo : logos) {
                JsonNode rel = JsonUtils.child(logo, "rel");
                if (rel != null && rel.toString().contains("default")) {
                    String href = JsonUtils.text(logo, "href");
                    if (StringUtils.isNotBlank(href)) {
                        return href;
                    }
                }
            }
        }
        return abbr.isEmpty() ? ""
                : "https://a.espncdn.com/i/teamlogos/nba/500/" + abbr.toLowerCase() + ".png";
    }

    private static List<String> textList(JsonNode array) {
        if (array == null) {
            return List.of();
        }
        List<String> values = new ArrayList<>(array.size());
        for (JsonNode node : array) {
            values.add(node.isNull() ? "-" : node.asString());
        }
        return values;
    }

    private static String at(List<String> values, int index) {
        return index < values.size() ? values.get(index) : "";
    }

    private static BpiSnapshot empty() {
        return new BpiSnapshot("", "", List.of(), List.of());
    }

    private record CachedSnapshot(BpiSnapshot snapshot, long time) {
    }

    public record BpiColumnData(String name, String label, String displayName, String description) {
    }

    public record BpiCategoryData(String name, String displayName, List<BpiColumnData> columns) {
    }

    public record BpiValues(List<String> totals, List<String> ranks) {
    }

    public record BpiTeamRowData(String teamId, String abbreviation, String displayName,
                                 String shortDisplayName, String logo,
                                 Map<String, BpiValues> valuesByCategory) {
    }

    public record BpiSnapshot(String season, String lastUpdated, List<BpiCategoryData> categories,
                              List<BpiTeamRowData> teams) {
    }
}
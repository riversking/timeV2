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

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ESPN 交易流水客户端：实时分页拉取联盟签约/裁掉/交易动态（公开接口，无需密钥）。
 * <p>
 * 接口返回 count/pageIndex/pageSize/pageCount + transactions[]（date、description、team），
 * 单页失败按空列表降级，不阻断页面展示。
 *
 * @author rivers
 * @since 2026-11-21
 */
@Slf4j
@Component
public class EspnTransactionsClient {

    private static final String URL =
            "https://site.api.espn.com/apis/site/v2/sports/basketball/nba/transactions?limit=";

    private static final ZoneId CHINA_ZONE = ZoneId.of("Asia/Shanghai");

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final long CACHE_MILLIS = 60_000L;

    private static final int CACHE_MAX = 64;

    private final Map<String, CachedPage> cache = new ConcurrentHashMap<>();

    private final WebClientUtil webClientUtil;

    public EspnTransactionsClient(WebClientUtil webClientUtil) {
        this.webClientUtil = webClientUtil;
    }

    public Mono<EspnTransactionPage> fetchPage(int page, int size) {
        String key = page + ":" + size;
        CachedPage cached = cache.get(key);
        if (cached != null && System.currentTimeMillis() - cached.time() < CACHE_MILLIS) {
            return Mono.just(cached.page());
        }
        return webClientUtil.get(URL + size + "&page=" + page)
                .map(EspnTransactionsClient::parse)
                .doOnNext(result -> {
                    if (!result.items().isEmpty()) {
                        if (cache.size() >= CACHE_MAX) {
                            cache.clear();
                        }
                        cache.put(key, new CachedPage(result, System.currentTimeMillis()));
                    }
                })
                .onErrorResume(e -> {
                    log.warn("ESPN 交易流水拉取失败: page={}, size={}, error={}",
                            page, size, e.getMessage());
                    return Mono.just(new EspnTransactionPage(0, List.of()));
                });
    }

    /** 启动预热门户首屏常用分页，避免首次打开等待 ESPN */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        fetchPage(1, 15).subscribe(result -> { },
                e -> log.warn("预热 ESPN 交易流水失败: {}", e.getMessage()));
    }

    private record CachedPage(EspnTransactionPage page, long time) {
    }

    static EspnTransactionPage parse(String json) {
        JsonNode root = JsonUtils.readTree(json);
        JsonNode rows = JsonUtils.array(root, "transactions");
        if (rows == null) {
            return new EspnTransactionPage(0, List.of());
        }
        List<EspnTransactionItem> items = new ArrayList<>(rows.size());
        for (JsonNode row : rows) {
            JsonNode team = JsonUtils.child(row, "team");
            String abbr = StringUtils.trimToEmpty(JsonUtils.text(team, "abbreviation"));
            items.add(new EspnTransactionItem(
                    formatDate(JsonUtils.text(row, "date")),
                    StringUtils.trimToEmpty(JsonUtils.text(row, "description")),
                    StringUtils.trimToEmpty(JsonUtils.text(team, "id")),
                    abbr,
                    StringUtils.trimToEmpty(JsonUtils.text(team, "displayName")),
                    logo(team, abbr)));
        }
        return new EspnTransactionPage(JsonUtils.longValue(root, "count", items.size()), items);
    }

    private static String formatDate(String raw) {
        if (StringUtils.isBlank(raw)) {
            return "";
        }
        try {
            return OffsetDateTime.parse(raw).atZoneSameInstant(CHINA_ZONE)
                    .format(DATE_TIME);
        } catch (DateTimeParseException e) {
            return raw;
        }
    }

    private static String logo(JsonNode team, String abbr) {
        JsonNode logos = JsonUtils.array(team, "logos");
        if (logos != null) {
            for (JsonNode logo : logos) {
                String href = JsonUtils.text(logo, "href");
                if (StringUtils.isNotBlank(href) && JsonUtils.child(logo, "rel") != null
                        && logo.get("rel").toString().contains("default")) {
                    return href;
                }
            }
            String href = JsonUtils.text(logos.get(0), "href");
            if (StringUtils.isNotBlank(href)) {
                return href;
            }
        }
        return abbr.isEmpty() ? ""
                : "https://a.espncdn.com/i/teamlogos/nba/500/" + abbr.toLowerCase() + ".png";
    }

    public record EspnTransactionItem(String date, String description, String teamId,
                                      String teamAbbr, String teamName, String logo) {
    }

    public record EspnTransactionPage(long total, List<EspnTransactionItem> items) {
    }
}
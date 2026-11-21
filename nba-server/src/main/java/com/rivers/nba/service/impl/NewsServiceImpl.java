package com.rivers.nba.service.impl;

import com.rivers.core.client.WebClientUtil;
import com.rivers.core.util.JsonUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.nba.GetNewsDetailReq;
import com.rivers.nba.GetNewsDetailRes;
import com.rivers.nba.GetNewsReq;
import com.rivers.nba.GetNewsRes;
import com.rivers.nba.NewsDetail;
import com.rivers.nba.NewsItem;
import com.rivers.nba.service.INewsService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * <p>
 * NBA 新闻资讯 服务实现类（数据源 ESPN 公开接口，列表 5 分钟 / 正文 10 分钟内存缓存）
 * </p>
 *
 * @author rivers
 * @since 2026-10-03
 */
@Slf4j
@Service
public class NewsServiceImpl implements INewsService {

    // ESPN 默认仅返回 6 篇，携带 limit 参数可获取更多（前端按需截取）
    private static final String NEWS_URL = "https://site.api.espn.com/apis/site/v2/sports/basketball/nba/news?limit=50";
    // ESPN 文章正文接口（列表条目 links.api.self 指向的地址，headlines[0].story 为正文 HTML）
    private static final String NEWS_DETAIL_URL_PREFIX = "https://content.core.api.espn.com/v1/sports/news/";
    private static final long DETAIL_CACHE_MILLIS = 10 * 60 * 1000L;
    private static final Duration NEWS_TIMEOUT = Duration.ofSeconds(8);
    private static final int DETAIL_CACHE_MAX = 200;
    private static final int DEFAULT_LIMIT = 10;

    private final AtomicReference<CachedNews> cache = new AtomicReference<>();

    private final AtomicReference<Mono<String>> inflight = new AtomicReference<>();

    private final Map<String, CachedDetail> detailCache = new ConcurrentHashMap<>();

    private final WebClientUtil webClientUtil;

    @Value("${nba.news.cache-millis:300000}")
    private long cacheMillis;

    public NewsServiceImpl(WebClientUtil webClientUtil) {
        this.webClientUtil = webClientUtil;
    }

    @Override
    public Mono<ResultVO<GetNewsRes>> getNews(GetNewsReq req) {
        int limit = resolveLimit(req.getLimit());
        return loadNewsJson()
                .map(json -> ResultVO.ok(GetNewsRes.newBuilder()
                        .addAllNews(parseNews(json, limit))
                        .build()))
                .onErrorResume(e -> {
                    log.error("拉取 NBA 新闻失败: {}", e.getMessage());
                    return Mono.just(ResultVO.ok(GetNewsRes.newBuilder().getDefaultInstanceForType()));
                });
    }

    /**
     * 列表缓存采用 stale-while-revalidate：过期后立即返回旧数据并后台刷新，
     * 避免 ESPN 抖动时首页/资讯页等待 1~2 秒；冷启动并发请求复用同一次上游拉取。
     */
    private Mono<String> loadNewsJson() {
        CachedNews cached = cache.get();
        if (cached != null) {
            if (System.currentTimeMillis() - cached.time() < cacheMillis) {
                return Mono.just(cached.json());
            }
            refreshAsync();
            return Mono.just(cached.json());
        }
        return refreshNews().switchIfEmpty(Mono.just(""));
    }

    private Mono<String> refreshNews() {
        Mono<String> current = inflight.get();
        if (current != null) {
            return current;
        }
        Mono<String> fresh = webClientUtil.get(NEWS_URL)
                .timeout(NEWS_TIMEOUT)
                .doOnNext(this::cacheNews)
                .onErrorResume(e -> {
                    log.warn("刷新 NBA 新闻失败，沿用旧缓存: {}", e.getMessage());
                    return Mono.empty();
                })
                .cache();
        if (!inflight.compareAndSet(null, fresh)) {
            Mono<String> winner = inflight.get();
            return winner == null ? fresh : winner;
        }
        return fresh.doFinally(signal -> inflight.compareAndSet(fresh, null));
    }

    private void cacheNews(String json) {
        if (StringUtils.isNotBlank(json)) {
            cache.set(new CachedNews(json, System.currentTimeMillis()));
        }
    }

    private void refreshAsync() {
        refreshNews().subscribe(json -> { },
                e -> log.warn("异步刷新 NBA 新闻失败: {}", e.getMessage()));
    }

    /** 启动后台预热列表缓存并预解析一次，避免发布/重启后首个请求等待上游与冷启动 */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        refreshNews().subscribe(json -> {
            if (StringUtils.isNotBlank(json)) {
                parseNews(json, DEFAULT_LIMIT);
            }
        }, e -> log.warn("预热 NBA 新闻失败: {}", e.getMessage()));
    }

    @Override
    public Mono<ResultVO<GetNewsDetailRes>> getNewsDetail(GetNewsDetailReq req) {
        String id = StringUtils.trimToEmpty(req.getId());
        if (StringUtils.isBlank(id) || !StringUtils.isNumeric(id)) {
            return Mono.just(ResultVO.fail("新闻ID不合法"));
        }
        return loadDetailJson(id)
                .map(json -> ResultVO.ok(GetNewsDetailRes.newBuilder()
                        .setDetail(parseDetail(id, json))
                        .build()))
                .onErrorResume(e -> {
                    log.error("拉取 NBA 新闻详情失败, id={}: {}", id, e.getMessage());
                    return Mono.just(ResultVO.ok(GetNewsDetailRes.newBuilder().getDefaultInstanceForType()));
                });
    }

    private Mono<String> loadDetailJson(String id) {
        CachedDetail cached = detailCache.get(id);
        if (cached != null && System.currentTimeMillis() - cached.time() < DETAIL_CACHE_MILLIS) {
            return Mono.just(cached.json());
        }
        return webClientUtil.get(NEWS_DETAIL_URL_PREFIX + id)
                .doOnNext(json -> {
                    if (StringUtils.isNotBlank(json)) {
                        if (detailCache.size() >= DETAIL_CACHE_MAX) {
                            detailCache.clear();
                        }
                        detailCache.put(id, new CachedDetail(json, System.currentTimeMillis()));
                    }
                });
    }

    private NewsDetail parseDetail(String id, String json) {
        NewsDetail.Builder builder = NewsDetail.newBuilder().setId(id);
        JsonNode root = JsonUtils.readTree(json);
        JsonNode items = JsonUtils.array(root, "headlines");
        JsonNode headline = items == null || items.isEmpty() ? null : items.get(0);
        if (headline == null) {
            return builder.build();
        }
        return builder
                .setTitle(StringUtils.defaultString(JsonUtils.text(headline, "headline")))
                .setDescription(StringUtils.defaultString(JsonUtils.text(headline, "description")))
                .setPublished(StringUtils.defaultString(JsonUtils.text(headline, "published")))
                .setByline(StringUtils.defaultString(JsonUtils.text(headline, "byline")))
                .setImageUrl(extractImageUrl(headline))
                .setLink(extractLink(headline))
                .setContent(sanitizeStory(JsonUtils.text(headline, "story")))
                .build();
    }

    /**
     * 正文 HTML 白名单清洗：仅保留排版类标签，剥离脚本/样式/内联属性，外链改为新窗口打开
     */
    private String sanitizeStory(String storyHtml) {
        if (StringUtils.isBlank(storyHtml)) {
            return "";
        }
        Safelist safelist = Safelist.relaxed().addTags("hr", "figure", "figcaption");
        Document doc = Jsoup.parse(Jsoup.clean(storyHtml, safelist));
        doc.outputSettings().prettyPrint(false);
        doc.select("a").attr("target", "_blank").attr("rel", "noopener noreferrer");
        doc.select("img").attr("loading", "lazy");
        return doc.body().html();
    }

    private List<NewsItem> parseNews(String json, int limit) {
        if (StringUtils.isBlank(json)) {
            return List.of();
        }
        JsonNode articles = JsonUtils.array(JsonUtils.readTree(json), "articles");
        if (articles == null) {
            return List.of();
        }
        return articles.values().stream()
                .limit(limit)
                .map(jo -> NewsItem.newBuilder()
                        .setTitle(StringUtils.defaultString(JsonUtils.text(jo, "headline")))
                        .setDescription(StringUtils.defaultString(JsonUtils.text(jo, "description")))
                        .setPublished(StringUtils.defaultString(JsonUtils.text(jo, "published")))
                        .setImageUrl(extractImageUrl(jo))
                        .setLink(extractLink(jo))
                        .setType(StringUtils.defaultString(JsonUtils.text(jo, "type")))
                        .setId(StringUtils.defaultString(JsonUtils.text(jo, "id")))
                        .build())
                .toList();
    }

    private String extractImageUrl(JsonNode jo) {
        JsonNode images = JsonUtils.array(jo, "images");
        if (images == null || images.isEmpty()) {
            return "";
        }
        return StringUtils.defaultString(JsonUtils.text(images.get(0), "url"));
    }

    private String extractLink(JsonNode jo) {
        JsonNode web = JsonUtils.child(JsonUtils.child(jo, "links"), "web");
        return StringUtils.defaultString(JsonUtils.text(web, "href"));
    }

    private record CachedNews(String json, long time) {
    }

    private record CachedDetail(String json, long time) {
    }

    /**
     * 解析有效的返回条数（非正数时取默认值）
     */
    private static int resolveLimit(int limit) {
        if (limit <= 0) {
            return DEFAULT_LIMIT;
        }
        return limit;
    }
}

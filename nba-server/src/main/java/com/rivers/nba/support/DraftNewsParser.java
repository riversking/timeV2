package com.rivers.nba.support;

import com.rivers.core.util.JsonUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.rivers.nba.constant.DraftJsonKeys.DESCRIPTION;
import static com.rivers.nba.constant.DraftJsonKeys.HEADLINE;
import static com.rivers.nba.constant.DraftJsonKeys.HREF;
import static com.rivers.nba.constant.DraftJsonKeys.ID;
import static com.rivers.nba.constant.DraftJsonKeys.IMAGE;
import static com.rivers.nba.constant.DraftJsonKeys.LINK;
import static com.rivers.nba.constant.DraftJsonKeys.LINKS;
import static com.rivers.nba.constant.DraftJsonKeys.PUBLISHED;
import static com.rivers.nba.constant.DraftJsonKeys.TITLE;
import static com.rivers.nba.constant.DraftJsonKeys.URL;
import static com.rivers.nba.support.DraftRichText.cleanText;
import static com.rivers.nba.support.DraftRichText.firstGroup;
import static com.rivers.nba.support.DraftRichText.truncate;

/**
 * 选秀资讯解析：ESPN 页面内嵌列表 + 新闻 API。
 */
public final class DraftNewsParser {

    private static final Pattern NEWS_ITEM = Pattern.compile(
            "<li class=\"text-container[^\"]*\"><a[^>]*href=\"([^\"]+)\"[^>]*data-article-id=\"([^\"]+)\"[^>]*>(.*?)</a></li>",
            Pattern.DOTALL);

    private static final Pattern NEWS_TITLE = Pattern.compile("<h2>(.*?)</h2>", Pattern.DOTALL);

    private static final Pattern NEWS_DESC = Pattern.compile("<p>(.*?)</p>", Pattern.DOTALL);

    private static final Pattern NEWS_IMG = Pattern.compile("data-src=\"([^\"]+)\"");

    public static final int NEWS_LIMIT = 12;

    private DraftNewsParser() {
    }

    /**
     * 页面为服务端渲染的 draftcast-automatednews 模块，无参数化公开 API，直接解析内嵌列表。
     */
    public static void collectPageNews(ArrayNode news, Set<String> seen, String page) {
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

    public static void collectApiNews(ArrayNode news, Set<String> seen, JsonNode root) {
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

    private static String firstImage(JsonNode article) {
        JsonNode images = JsonUtils.array(article, "images");
        if (images == null || images.isEmpty()) {
            return "";
        }
        return JsonUtils.text(images.get(0), URL, "");
    }

    private static String articleLink(JsonNode article) {
        JsonNode links = JsonUtils.child(article, LINKS);
        JsonNode web = links == null ? null : JsonUtils.child(links, "web");
        return web == null ? "" : JsonUtils.text(web, HREF, "");
    }
}

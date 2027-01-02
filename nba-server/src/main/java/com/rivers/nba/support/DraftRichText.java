package com.rivers.nba.support;

import com.rivers.core.util.JsonUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.rivers.nba.constant.DraftJsonKeys.LINKS;
import static com.rivers.nba.constant.DraftJsonKeys.SUMMARY;
import static com.rivers.nba.constant.DraftJsonKeys.TEXT;
import static com.rivers.nba.constant.DraftJsonKeys.TITLE;
import static com.rivers.nba.constant.DraftJsonKeys.URL;

/**
 * 选秀富文本解析：ESPN 球员选秀评析 HTML 清洗、段落/外链提取与快照 JSON 生成。
 */
public final class DraftRichText {

    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");

    private static final Pattern NUM_ENTITY = Pattern.compile("&#(x?[0-9a-fA-F]+);");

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

    private DraftRichText() {
    }

    public static String firstGroup(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1) : "";
    }

    public static String cleanText(String raw) {
        return decodeEntities(HTML_TAG.matcher(raw).replaceAll("")).trim();
    }

    public static String decodeEntities(String text) {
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

    public static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    public static ArrayNode buildAnalysisSectionsJson(JsonNode athlete) {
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

    private static void appendSectionJson(ArrayNode sections, String type, String raw) {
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

    private static ParsedAnalysis parseAnalysis(String raw) {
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

    private static String cleanLabel(String raw) {
        String label = decodeEntities(HTML_TAG.matcher(raw).replaceAll(""))
                .trim()
                .replaceAll("[:：]+$", "")
                .trim();
        return PARAGRAPH_LABELS.getOrDefault(label.toLowerCase(), label);
    }

    private static Matcher getMatcher(String text) {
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

    private record Paragraph(String label, String text) {
    }

    private record Link(String text, String url) {
    }

    private record ParsedAnalysis(List<Paragraph> paragraphs, List<Link> links) {
    }
}

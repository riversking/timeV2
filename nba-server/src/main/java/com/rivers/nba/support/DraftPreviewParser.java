package com.rivers.nba.support;

import com.rivers.core.util.JsonUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.rivers.nba.constant.DraftJsonKeys.ABBREVIATION;
import static com.rivers.nba.constant.DraftJsonKeys.COLLEGE;
import static com.rivers.nba.constant.DraftJsonKeys.DISPLAY_NAME;
import static com.rivers.nba.constant.DraftJsonKeys.HEADLINE;
import static com.rivers.nba.constant.DraftJsonKeys.ID;
import static com.rivers.nba.constant.DraftJsonKeys.LOGO;
import static com.rivers.nba.constant.DraftJsonKeys.PICK;
import static com.rivers.nba.constant.DraftJsonKeys.PICKS;
import static com.rivers.nba.constant.DraftJsonKeys.PLAYER;
import static com.rivers.nba.constant.DraftJsonKeys.POSITION;
import static com.rivers.nba.constant.DraftJsonKeys.PUBLISHED;
import static com.rivers.nba.constant.DraftJsonKeys.SEASON;
import static com.rivers.nba.constant.DraftJsonKeys.TEAM_ABBR;
import static com.rivers.nba.constant.DraftJsonKeys.TEAM_LOGO;
import static com.rivers.nba.constant.DraftJsonKeys.URL;
import static com.rivers.nba.support.DraftRichText.cleanText;
import static com.rivers.nba.support.DraftRichText.truncate;

/**
 * 选秀前瞻解析：从 ESPN mock draft 文章提取首轮预测签位。
 */
public final class DraftPreviewParser {

    private static final Pattern MOCK_LINK = Pattern.compile(
            "story/_/id/(\\d+)/(\\d{4})-nba-mock-draft[\\w-]*");

    private static final Pattern MOCK_H2 = Pattern.compile("<h2[^>]*>(.*?)</h2>", Pattern.DOTALL);

    private static final Pattern MOCK_PLAYER = Pattern.compile(
            "<a[^>]*>([^<]+)</a>\\s*,\\s*([^,<]+),\\s*<a[^>]*>([^<]+)</a>");

    private static final Pattern MOCK_P = Pattern.compile("<p[^>]*>(.*?)</p>", Pattern.DOTALL);

    private static final Pattern PICK_HEADING = Pattern.compile("^(\\d+)\\.\\s*(.+)$");

    private static final Pattern PLAIN_PLAYER = Pattern.compile(
            "^([A-Z][A-Za-z'’.\\- ]{2,40})\\s*,\\s*([A-Za-z/ ]{1,15}),\\s*([A-Za-z'’.\\- ]{2,40})");

    private static final int PICKS_LIMIT = 30;

    private DraftPreviewParser() {
    }

    public static ObjectNode build(int season, String homeHtml,
                                   Function<String, JsonNode> newsDetailLoader,
                                   Map<String, JsonNode> teamsById) {
        ObjectNode node = JsonUtils.newObject();
        node.put(SEASON, season);
        ArrayNode picks = node.putArray(PICKS);
        if (homeHtml == null || homeHtml.isBlank()) {
            return node;
        }
        String articleId = null;
        String articleSlug = null;
        Matcher matcher = MOCK_LINK.matcher(homeHtml);
        while (matcher.find()) {
            String year = matcher.group(2);
            if (year.equals(String.valueOf(season))) {
                articleId = matcher.group(1);
                articleSlug = matcher.group(2) + "-nba-mock-draft"
                        + matcher.group().split("nba-mock-draft", 2)[1];
                break;
            }
        }
        if (articleId == null) {
            return node;
        }
        JsonNode detail = newsDetailLoader.apply(articleId);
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
        appendPicks(story, picks, teamsById);
        return node;
    }

    private static void appendPicks(String story, ArrayNode picks, Map<String, JsonNode> teamsById) {
        List<String> headings = new ArrayList<>();
        List<int[]> spans = new ArrayList<>();
        Matcher headingMatcher = MOCK_H2.matcher(story);
        while (headingMatcher.find()) {
            headings.add(cleanText(headingMatcher.group(1)));
            spans.add(new int[]{headingMatcher.start(), headingMatcher.end()});
        }
        for (int i = 0; i < headings.size() && picks.size() < PICKS_LIMIT; i++) {
            Matcher pickMatcher = PICK_HEADING.matcher(headings.get(i));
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
            appendPick(picks, pickNo, teamLine, segment, teamsById);
        }
    }

    private static void appendPick(ArrayNode picks, int pickNo, String teamLine,
                                   String segment, Map<String, JsonNode> teamsById) {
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
            Matcher plainMatcher = PLAIN_PLAYER.matcher(cleanText(segment));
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

    private static JsonNode matchTeam(String name, Map<String, JsonNode> teamsById) {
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
}

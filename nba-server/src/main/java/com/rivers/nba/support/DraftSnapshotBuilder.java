package com.rivers.nba.support;

import com.rivers.core.util.JsonUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.rivers.nba.constant.DraftJsonKeys.*;

/**
 * 选秀快照分区构建：签位/球队/待选新秀 JSON 组装与 ESPN 引用解析。
 */
public final class DraftSnapshotBuilder {

    private static final int ATHLETE_HYDRATE_LIMIT = 60;
    private static final int PROSPECT_LIMIT = 20;
    private static final Pattern TEAM_REF = Pattern.compile("/teams/(\\d+)");
    private static final Pattern ATHLETE_ID_REF = Pattern.compile("/athletes/(\\d+)");

    private DraftSnapshotBuilder() {
    }

    public static Set<String> collectPickRefs(JsonNode roundsJson) {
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

    public static void collectProspectRefs(JsonNode prospectsIndex, List<String> refs) {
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

    public static ArrayNode buildRounds(JsonNode roundsJson, Map<String, JsonNode> teamsById,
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

    public static ArrayNode buildProspects(List<String> refs, Map<String, JsonNode> athleteNodes) {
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

    public static ArrayNode buildTeams(Map<String, JsonNode> teamsById, ArrayNode rounds) {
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

    public static String athleteHeadshot(JsonNode athlete) {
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

    public static String athleteRef(JsonNode pick) {
        JsonNode athlete = JsonUtils.child(pick, "athlete");
        return athlete == null ? "" : JsonUtils.text(athlete, REF, "");
    }

    public static String athleteId(String ref) {
        if (ref == null || ref.isEmpty()) {
            return "";
        }
        Matcher matcher = ATHLETE_ID_REF.matcher(ref);
        return matcher.find() ? matcher.group(1) : "";
    }

    public static String refId(JsonNode refNode) {
        if (refNode == null) {
            return "";
        }
        String ref = JsonUtils.text(refNode, REF, "");
        Matcher matcher = TEAM_REF.matcher(ref);
        return matcher.find() ? matcher.group(1) : "";
    }


    public static <T> void runConcurrently(Collection<T> items, Consumer<T> action) {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            CompletableFuture<?>[] futures = items.stream()
                    .map(item -> CompletableFuture.runAsync(() -> action.accept(item), executor))
                    .toArray(CompletableFuture[]::new);
            CompletableFuture.allOf(futures).join();
        }
    }
}

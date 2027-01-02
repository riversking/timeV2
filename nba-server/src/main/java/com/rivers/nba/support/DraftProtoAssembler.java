package com.rivers.nba.support;

import com.rivers.core.util.JsonUtils;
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
import com.rivers.nba.DraftTeamInfo;
import com.rivers.nba.DraftTeamsInfo;
import com.rivers.nba.GetDraftPageRes;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static com.rivers.nba.constant.DraftJsonKeys.*;

/**
 * 选秀快照 JSON 分区到 proto 响应的组装。
 */
public final class DraftProtoAssembler {

    private DraftProtoAssembler() {
    }

    public static GetDraftPageRes compose(int season, Map<String, String> sections) {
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

    private static DraftMetaInfo buildMetaInfo(JsonNode node) {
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

    private static DraftRoundsInfo buildRoundsInfo(JsonNode node) {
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

    private static DraftPickInfo buildPickInfo(JsonNode pick) {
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

    private static DraftTeamsInfo buildTeamsInfo(JsonNode node) {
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

    private static DraftProspectsInfo buildProspectsInfo(JsonNode node) {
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

    private static DraftPreviewInfo buildPreviewInfo(JsonNode node) {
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

    private static DraftNewsInfo buildNewsInfo(JsonNode node) {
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

    public static String text(JsonNode node, String field) {
        return JsonUtils.text(node, field, "");
    }

    public static JsonNode parseOrEmpty(String payload) {
        return payload == null || payload.isBlank()
                ? JsonUtils.newObject()
                : JsonUtils.readTree(payload);
    }

}

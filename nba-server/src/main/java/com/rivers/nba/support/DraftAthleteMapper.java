package com.rivers.nba.support;

import com.rivers.core.util.JsonUtils;
import com.rivers.nba.DraftAnalysisLink;
import com.rivers.nba.DraftAnalysisParagraph;
import com.rivers.nba.DraftAnalysisSection;
import com.rivers.nba.GetDraftAthleteRes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import static com.rivers.nba.constant.DraftJsonKeys.*;

/**
 * 选秀球员资料：ESPN 原始球员 JSON 压缩入库格式与 proto 出参映射。
 */
public final class DraftAthleteMapper {

    private DraftAthleteMapper() {
    }

    public static ObjectNode buildAthleteJson(JsonNode athlete, String fallbackId, String collegeName, String collegeLogo) {
        JsonNode position = JsonUtils.child(athlete, POSITION);
        JsonNode logo = JsonUtils.child(athlete, LOGO);
        String resolvedCollegeLogo = logo == null ? "" : JsonUtils.text(logo, HREF, "");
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
        node.put(COLLEGE, collegeName);
        node.put("collegeLogo", resolvedCollegeLogo.isEmpty() ? collegeLogo : resolvedCollegeLogo);
        node.put("headshot", DraftSnapshotBuilder.athleteHeadshot(athlete));
        node.put("overallRank", overallRank);
        node.put("positionRank", positionRank);
        node.set("sections", DraftRichText.buildAnalysisSectionsJson(athlete));
        return node;
    }

    public static GetDraftAthleteRes toAthleteRes(JsonNode node) {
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

    private static String text(JsonNode node, String field) {
        return JsonUtils.text(node, field, "");
    }
}

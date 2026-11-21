package com.rivers.nba.service;

import com.rivers.nba.GameInfo;
import com.rivers.nba.client.EspnScoreboardClient.EspnGame;
import com.rivers.nba.client.EspnScoreboardClient.EspnGameDetail;
import com.rivers.nba.client.EspnScoreboardClient.EspnPlayerLine;
import com.rivers.nba.client.EspnScoreboardClient.EspnShot;
import com.rivers.nba.client.EspnScoreboardClient.EspnTeamBox;
import com.rivers.nba.client.EspnScoreboardClient.EspnVideo;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameDetailCodecTest {

    private static final String STORED = """
            {
              "periods": [{"period": 1, "awayScore": 25, "homeScore": 30}],
              "videos": [{"id": 11, "headline": "Top Play", "description": "D", "duration": 60,
                          "thumbnail": "https://t", "mp4": "https://m", "webUrl": "https://w",
                          "published": "2026-11-01"}],
              "awayBox": {"team": "LAL", "columns": ["PTS", "REB", "AST"],
                "players": [{"id": "101", "name": "LeBron", "shortName": "L.James",
                             "jersey": "23", "headshot": "https://h", "starter": true, "played": true,
                             "stats": ["30", "10", "8"],
                             "shots": [{"period": 1, "clock": "PT11M", "x": 10, "y": 5,
                                        "made": true, "value": 2, "type": "Jump", "text": "made"}]}]},
              "homeBox": {"team": "BOS", "columns": ["PTS"],
                "players": [{"id": "201", "name": "Tatum", "shortName": "J.Tatum",
                             "jersey": "0", "headshot": "https://h2", "starter": true, "played": true,
                             "stats": ["28"]}]}
            }
            """;

    @Test
    void readsPeriodsPlayersAndVideos() {
        assertEquals(1, GameDetailCodec.periods(STORED).size());
        assertEquals(25, GameDetailCodec.periods(STORED).get(0).getAwayScore());

        GameDetailCodec.TopPlayers top = GameDetailCodec.topPlayers(STORED);
        assertNotNull(top.away());
        assertEquals("LeBron", top.away().getName());
        assertEquals(30, top.away().getPoints());
        assertEquals(8, top.away().getAssists());
        assertNotNull(top.home());
        assertEquals("Tatum", top.home().getName());

        assertEquals("Top Play", GameDetailCodec.topHighlight(STORED).getHeadline());
    }

    @Test
    void restoresProtoDetail() {
        GameInfo game = GameInfo.newBuilder().setGameId(9).build();
        var detail = GameDetailCodec.toProto(game, STORED);
        assertEquals(1, detail.getPeriodsCount());
        assertEquals("LAL", detail.getAwayBox().getTeam());
        assertEquals(1, detail.getAwayBox().getPlayersCount());
        assertEquals(1, detail.getAwayBox().getPlayers(0).getShotsCount());
        assertEquals("Tatum", detail.getHomeBox().getPlayers(0).getName());
        assertEquals(1, detail.getVideosCount());
    }

    @Test
    void preservesPreviousBoxesWhenMissing() {
        String next = "{\"periods\":[{\"period\":1,\"awayScore\":10,\"homeScore\":12}]}";
        JsonNode merged = tools.jackson.databind.json.JsonMapper.builder().build()
                .readTree(GameDetailCodec.preserveBoxes(next, STORED));
        assertTrue(merged.has("awayBox"));
        assertTrue(merged.has("homeBox"));
        assertTrue(merged.has("videos"));
        assertEquals(10, merged.get("periods").get(0).get("awayScore").asInt());
    }

    @Test
    void encodesDetailWithExpectedShape() {
        EspnGame game = new EspnGame("2026-11-01|LAL|BOS", 25, 30, "Final", true, "evt-1",
                List.of(25), List.of(30), "Final", 4, "0:00");
        EspnTeamBox box = new EspnTeamBox("LAL", List.of("PTS", "REB"),
                List.of(new EspnPlayerLine("101", "LeBron", "L.James", "23", "https://h",
                        true, true, List.of("30", "10"))));
        EspnShot shot = new EspnShot("101", 1, "PT11M", 10, 5, true, 2, "Jump", "made");
        EspnVideo video = new EspnVideo(11, "Top Play", "D", 60, "https://t",
                "https://m", "https://w", "2026-11-01");
        String json = GameDetailCodec.toJson(new EspnGameDetail(game, List.of(box),
                List.of(shot), List.of(video)), "LAL", "BOS");

        JsonNode root = tools.jackson.databind.json.JsonMapper.builder().build().readTree(json);
        assertEquals(25, root.get("periods").get(0).get("awayScore").asInt());
        assertEquals("LAL", root.get("awayBox").get("team").asString());
        assertEquals("101", root.get("awayBox").get("players").get(0).get("id").asString());
        assertEquals(1, root.get("awayBox").get("players").get(0).get("shots").size());
        assertEquals(11, root.get("videos").get(0).get("id").asInt());
        assertNull(root.get("homeBox"));
    }
}
package com.rivers.nba.client;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EspnBpiClientTest {

    private static final String JSON = """
            {
              "currentSeason": {"year": 2027, "displayName": "2026-27"},
              "lastUpdated": "2026-11-28T20:04Z",
              "categories": [
                {"name": "bpi", "displayName": "BPI",
                 "labels": ["BPI", "bpiRank", "Off"],
                 "names": ["bpi", "bpirank", "bpioffense"],
                 "displayNames": ["BPI", "BPI RANK", "BPI OFFENSE"],
                 "descriptions": ["desc1", "desc2", "desc3"]},
                {"name": "projections", "displayName": "Projections",
                 "labels": ["ProjW", "WinDiv%"],
                 "names": ["projw", "windivpct"],
                 "displayNames": ["PROJECTED WINS", "WIN DIV %"],
                 "descriptions": ["p1", "p2"]},
                {"name": "playoffs", "displayName": "Playoffs",
                 "labels": ["Playoffs%", "WinTitle%"],
                 "names": ["playoffpct", "wintitlepct"],
                 "displayNames": ["PLAYOFFS %", "WIN TITLE %"],
                 "descriptions": ["o1", "o2"]}
              ],
              "teams": [
                {"team": {"id": "24", "abbreviation": "SA", "displayName": "San Antonio Spurs",
                          "shortDisplayName": "Spurs",
                          "logos": [{"href": "https://cdn/sa-dark.png", "rel": ["full", "dark"]},
                                    {"href": "https://cdn/sa.png", "rel": ["full", "default"]}]},
                 "categories": [
                   {"name": "bpi", "totals": ["9.4", "1st", "3.9"], "ranks": ["1st", "1st", "2nd"]},
                   {"name": "projections", "totals": ["61.4", "86.6%"], "ranks": ["1st", "3rd"]},
                   {"name": "playoffs", "totals": [">99.9%", "28.7%"], "ranks": ["1st", "1st"]}
                 ]},
                {"team": {"id": "8", "abbreviation": "DET", "displayName": "Detroit Pistons",
                          "shortDisplayName": "Pistons"},
                 "categories": [
                   {"name": "bpi", "totals": [null, "2nd", "1.2"], "ranks": ["2nd", "2nd", "5th"]}
                 ]}
              ]
            }
            """;

    @Test
    void parsesThreeDimensionsWithAlignedColumns() {
        EspnBpiClient.BpiSnapshot snapshot = EspnBpiClient.parse(JSON);

        assertEquals("2026-27", snapshot.season());
        assertEquals("2026-11-28T20:04Z", snapshot.lastUpdated());
        assertEquals(3, snapshot.categories().size());

        EspnBpiClient.BpiCategoryData bpi = snapshot.categories().get(0);
        assertEquals("bpi", bpi.name());
        assertEquals(3, bpi.columns().size());
        assertEquals("bpioffense", bpi.columns().get(2).name());
        assertEquals("Off", bpi.columns().get(2).label());
        assertEquals("BPI OFFENSE", bpi.columns().get(2).displayName());
        assertEquals("desc3", bpi.columns().get(2).description());

        EspnBpiClient.BpiTeamRowData spurs = snapshot.teams().get(0);
        assertEquals("SA", spurs.abbreviation());
        assertEquals("https://cdn/sa.png", spurs.logo());
        assertEquals(List.of("9.4", "1st", "3.9"),
                spurs.valuesByCategory().get("bpi").totals());
        assertEquals(List.of(">99.9%", "28.7%"),
                spurs.valuesByCategory().get("playoffs").totals());

        EspnBpiClient.BpiTeamRowData pistons = snapshot.teams().get(1);
        assertEquals("https://a.espncdn.com/i/teamlogos/nba/500/det.png", pistons.logo());
        assertEquals("-", pistons.valuesByCategory().get("bpi").totals().get(0));
    }

    @Test
    void emptyPayloadReturnsEmptySnapshot() {
        EspnBpiClient.BpiSnapshot snapshot = EspnBpiClient.parse("{}");
        assertEquals("", snapshot.season());
        assertTrue(snapshot.categories().isEmpty());
        assertTrue(snapshot.teams().isEmpty());
    }
}
package com.rivers.nba.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EspnTransactionsClientTest {

    @Test
    void parsesTransactionsWithChinaTimeAndTeamLogo() {
        String json = """
                {
                  "count": 444,
                  "transactions": [
                    {
                      "date": "2026-11-18T08:00Z",
                      "description": "Signed G Zack Austin to a two-way contract.",
                      "team": {
                        "id": "5",
                        "abbreviation": "CLE",
                        "displayName": "Cleveland Cavaliers",
                        "logos": [
                          {"href": "https://cdn/cle-dark.png", "rel": ["full", "dark"]},
                          {"href": "https://cdn/cle.png", "rel": ["full", "default"]}
                        ]
                      }
                    },
                    {
                      "date": "2026-11-17T23:30Z",
                      "description": "Waived F Riley Minix.",
                      "team": {"id": "18", "abbreviation": "NYK", "displayName": "New York Knicks"}
                    }
                  ]
                }
                """;

        EspnTransactionsClient.EspnTransactionPage page = EspnTransactionsClient.parse(json);

        assertEquals(444L, page.total());
        assertEquals(2, page.items().size());
        var first = page.items().get(0);
        assertEquals("2026-11-18 16:00", first.date());
        assertEquals("CLE", first.teamAbbr());
        assertEquals("Cleveland Cavaliers", first.teamName());
        assertEquals("https://cdn/cle.png", first.logo());
        assertEquals("2026-11-18 07:30", page.items().get(1).date());
        assertTrue(page.items().get(1).logo().contains("/nyk.png"));
    }

    @Test
    void missingTransactionsReturnsEmpty() {
        EspnTransactionsClient.EspnTransactionPage page =
                EspnTransactionsClient.parse("{\"count\":0}");
        assertEquals(0L, page.total());
        assertTrue(page.items().isEmpty());
    }

    @Test
    void teamFilteredResponseUsesTopLevelTeam() {
        String json = """
                {
                  "count": 20,
                  "team": {"id": "5", "abbreviation": "CLE",
                           "displayName": "Cleveland Cavaliers",
                           "logos": [{"href": "https://cdn/cle.png", "rel": ["full", "default"]}]},
                  "transactions": [
                    {"date": "2026-11-18T08:00Z", "description": "Signed G Zack Austin."}
                  ]
                }
                """;
        EspnTransactionsClient.EspnTransactionPage page = EspnTransactionsClient.parse(json);
        assertEquals(20L, page.total());
        assertEquals("CLE", page.items().get(0).teamAbbr());
        assertEquals("Cleveland Cavaliers", page.items().get(0).teamName());
        assertEquals("https://cdn/cle.png", page.items().get(0).logo());
    }

    @Test
    void parsesTeamOptionsSortedByName() {
        String json = """
                {"sports":[{"leagues":[{"teams":[
                  {"team":{"id":"2","abbreviation":"BOS","displayName":"Boston Celtics",
                           "logos":[{"href":"https://cdn/bos.png","rel":["full","default"]}]}},
                  {"team":{"id":"1","abbreviation":"ATL","displayName":"Atlanta Hawks"}}
                ]}]}]}
                """;
        var teams = EspnTransactionsClient.parseTeams(json);
        assertEquals(2, teams.size());
        assertEquals("ATL", teams.get(0).abbreviation());
        assertEquals("BOS", teams.get(1).abbreviation());
        assertEquals("https://cdn/bos.png", teams.get(1).logo());
    }
}
package com.rivers.nba.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Collection;
import java.util.Map;

public interface IDraftAthleteService {

    com.rivers.nba.GetDraftAthleteRes loadOrFetchAthleteDetail(int season, String athleteId);

    void mergeAndSaveAthletes(int season, Map<String, JsonNode> details);

    ObjectNode buildAthleteJson(JsonNode athlete, String fallbackId);

    void prefetchColleges(Collection<JsonNode> nodes);

    void warmAthletesIfNeeded(int season, Map<String, String> sections);

    void clearWarmed(int season);
}

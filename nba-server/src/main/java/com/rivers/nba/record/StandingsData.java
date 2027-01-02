package com.rivers.nba.record;

import com.rivers.nba.model.StandingRow;

import java.util.List;

public record StandingsData(int resolvedSeason, List<StandingRow> rows) {
}

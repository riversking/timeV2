package com.rivers.nba.record;

import java.util.List;

public record LeadersData(int resolvedSeason, List<PlayerStatRow> rows) {
}

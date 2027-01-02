package com.rivers.nba.model;

/**
 * 球队排名可变中间行（proto 消息不可变，需先算出名次再构建）
 */
public final class StandingRow {

    public int teamId;

    public String key;

    public String city;

    public String name;

    public String conference;

    public String division;

    public int wins;

    public int losses;

    public double winPct;

    public double gamesBack;

    public int conferenceRank;

    public int divisionRank;

    public int lastTenWins;

    public int lastTenLosses;

    public String streakDescription;

    public double pointsPerGameFor;

    public double pointsPerGameAgainst;
}


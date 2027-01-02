package com.rivers.nba.utils;

/**
 * 排名/场均指标换算公共方法。
 */
public final class RankingMetrics {

    private RankingMetrics() {
    }

    public static double perGame(Double total, int games) {
        return perGameRaw(total, games);
    }

    public static double perGameRaw(Double total, int games) {
        if (total == null || games <= 0) {
            return 0;
        }
        return total / games;
    }

    public static double shootingPercentage(double made, double attempts) {
        if (attempts <= 0) {
            return 0;
        }
        return roundOneDecimal(made / attempts * 100.0);
    }

    public static double roundOneDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}

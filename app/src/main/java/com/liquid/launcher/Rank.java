package com.liquid.launcher;

/** The ladder from Bronze to God Like. Only survival matches move you up it. */
class Rank {
    static final String[] NAMES = {"Bronze", "Silver", "Gold", "Platinum", "Diamond", "Crown", "Ace", "Master", "God Like"};
    static final int[] FROM = {0, 200, 500, 1000, 1800, 2800, 4200, 6000, 8500};
    static final int[] COLOURS = {0xFFCD7F32, 0xFFC9D2DE, 0xFFF2C94C, 0xFF5EE0C8, 0xFF5AB8FF, 0xFFBF7AF2,
            0xFFFF6B5E, 0xFFFF9F1C, 0xFFFFF06A};

    static int of(int points) {
        int tier = 0;
        while (tier + 1 < FROM.length && points >= FROM[tier + 1]) tier++;
        return tier;
    }

    /** Points for one survival match: for taking part, for each elimination and for where you finished. */
    static int earned(int place, int kills, boolean won) {
        int finish = won ? 100 : place <= 3 ? 60 : place <= 5 ? 40 : place <= 10 ? 20 : 0;
        return 10 + kills * 15 + finish;
    }

    /** Ranks start again each calendar month: this number changes when they do. */
    static int season(java.util.Calendar now) {
        return now.get(java.util.Calendar.YEAR) * 12 + now.get(java.util.Calendar.MONTH);
    }

    static int daysLeft(java.util.Calendar now) {
        return now.getActualMaximum(java.util.Calendar.DAY_OF_MONTH) - now.get(java.util.Calendar.DAY_OF_MONTH) + 1;
    }

    /** How far through the present rank, from 0 to 1. */
    static float progress(int points) {
        int tier = of(points);
        return tier == FROM.length - 1 ? 1 : (points - FROM[tier]) / (float) (FROM[tier + 1] - FROM[tier]);
    }
}

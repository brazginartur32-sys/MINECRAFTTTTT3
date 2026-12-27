package com.mavmavcat.domkredit.war;

import java.util.Random;

/**
 * Характер военного дня: бывает тихо, бывает с утра покоя нет, бывает, что весь вечер в подвале, а бывает — все сутки без передышки.
 * Считается от номера дня, поэтому хранить нечего, а угадать нельзя.
 */
final class Rhythm {
    static final int QUIET = 0;
    static final int PLAIN = 1;
    static final int MORNING = 2;
    static final int EVENING = 3;
    static final int NIGHT = 4;
    static final int HELL = 5;

    /** Сколько тактов между отбоем и следующей сиреной: утро, день, вечер, ночь. */
    private static final int[][] GAP = {
        {11000, 13000, 9000, 6500},
        {4600, 5600, 4400, 3000},
        {1300, 5600, 5600, 4200},
        {6400, 5200, 1400, 2800},
        {4600, 7000, 3800, 1300},
        {1800, 1900, 1700, 1500}
    };
    /** С какой вероятностью сирена поднимет спящего этой ночью. */
    private static final double[] WAKE = {0.2, 0.5, 0.45, 0.5, 0.92, 0.95};

    private Rhythm() {
    }

    private static int raw(long seed, long day, int war) {
        int r = new Random(seed ^ day * 0x5DEECE66DL ^ war * 7919L).nextInt(100);
        return r < 13 ? QUIET : r < 40 ? PLAIN : r < 56 ? MORNING : r < 71 ? EVENING : r < 87 ? NIGHT : HELL;
    }

    /** Какой сегодня день. Двух тихих подряд не бывает, после тяжёлого — чаще передышка. */
    static int of(long seed, long day, int war) {
        int now = raw(seed, day, war);
        int was = raw(seed, day - 1L, war);
        if (now == QUIET && was == QUIET) {
            return PLAIN;
        }

        return now == HELL && was == HELL ? QUIET : now;
    }

    /** Часть суток: 0 — утро, 1 — день, 2 — вечер, 3 — ночь. */
    static int part(long now) {
        long h = Math.floorMod(now, 24000L);
        return h < 3600L || h > 22800L ? 0 : h < 9200L ? 1 : h < 13200L ? 2 : 3;
    }

    static long gap(int mode, long now, Random rng) {
        return (long)(GAP[mode][part(now)] * (0.55 + rng.nextDouble() * 0.9));
    }

    static double wake(int mode, int already) {
        return already == 0 ? WAKE[mode] : already == 1 ? WAKE[mode] * 0.4 : already == 2 ? WAKE[mode] * 0.15 : 0.0;
    }

    /** Чем запомнился вчерашний день — для утренней сводки. */
    static String title(int mode) {
        return switch (mode) {
            case QUIET -> "Сутки прошли почти тихо";
            case MORNING -> "Всё утро не выходили из укрытий";
            case EVENING -> "Вечер прошёл под сиренами";
            case NIGHT -> "Ночь была тяжёлой";
            case HELL -> "Сутки без передышки";
            default -> "Обычные военные сутки";
        };
    }
}

package com.mavmavcat.domkredit.client;

import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** Замер времени клиентского кода мода (только с -Ddkm.timing, иначе ничего не делает). */
@Environment(EnvType.CLIENT)
public final class PerfTimer {
    public static final boolean ON = System.getProperty("dkm.timing") != null;
    private static final Map<String, long[]> STATS = new TreeMap<>();

    private PerfTimer() {
    }

    public static long start() {
        return ON ? System.nanoTime() : 0L;
    }

    public static void stop(String name, long t0) {
        if (ON) {
            long dt = System.nanoTime() - t0;
            synchronized (STATS) {
                long[] s = STATS.computeIfAbsent(name, k -> new long[2]);
                s[0] += dt;
                s[1]++;
            }
        }
    }

    /** Строка «имя: среднее мкс × вызовов» и сброс. */
    public static String drain() {
        StringBuilder sb = new StringBuilder();
        synchronized (STATS) {
            for (Map.Entry<String, long[]> e : STATS.entrySet()) {
                long[] s = e.getValue();
                if (s[1] > 0) {
                    sb.append(e.getKey()).append(' ').append(String.format("%.0f", s[0] / 1000.0 / s[1])).append("мкс×").append(s[1]).append("; ");
                }
            }
            STATS.clear();
        }
        return sb.toString();
    }
}

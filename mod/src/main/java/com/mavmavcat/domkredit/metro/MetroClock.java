package com.mavmavcat.domkredit.metro;

public final class MetroClock {
    private static double now = Double.NaN;
    private static double prev;

    private MetroClock() {
    }

    public static void tick(long world, boolean paused) {
        if (Double.isNaN(now) || Math.abs(world - now) > 60.0) {
            now = world;
            prev = world;
        } else if (!paused) {
            prev = now;
            now = now + (1.0 + Math.max(-0.35, Math.min(0.35, (world - now) * 0.05)));
        }
    }

    public static void reset() {
        now = Double.NaN;
    }

    public static double now(double fallback) {
        return Double.isNaN(now) ? fallback : now;
    }

    public static double prev(double fallback) {
        return Double.isNaN(now) ? fallback - 1.0 : prev;
    }

    public static double at(float partial, double fallback) {
        return Double.isNaN(now) ? fallback - 2.0 + partial : prev + (now - prev) * partial;
    }
}

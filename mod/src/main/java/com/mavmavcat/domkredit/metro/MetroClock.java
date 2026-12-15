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

    // Часы метро на клиенте. Сервер шлёт своё время метро (оно идёт по реальным секундам, даже если
    // сервер телефона не успевает 20 тиков в секунду); между пакетами считаем сами, по тикам клиента.
    private static double mNow = Double.NaN;
    private static double mPrev;
    private static double mServer = Double.NaN;
    private static long mNanos;

    public static void metroSync(double serverTime) {
        mServer = serverTime;
        mNanos = System.nanoTime();
    }

    public static void metroTick(boolean paused) {
        if (Double.isNaN(mServer)) {
            return;
        }

        long nanos = System.nanoTime();
        double target = mServer + (nanos - mNanos) / 5.0E7;
        if (paused) {
            // На паузе сервер стоит — и мы стоим: сдвигаем опору, чтобы после паузы не прыгнуть вперёд.
            mServer = Double.isNaN(mNow) ? target : mNow;
            mNanos = nanos;
            return;
        }

        if (Double.isNaN(mNow) || Math.abs(target - mNow) > 60.0) {
            mNow = target;
            mPrev = target - 1.0;
        } else {
            mPrev = mNow;
            mNow = mNow + 1.0 + Math.max(-0.35, Math.min(0.35, (target - mNow) * 0.05));
        }
    }

    public static void metroReset() {
        mNow = Double.NaN;
        mServer = Double.NaN;
    }

    public static double metroNow(double fallback) {
        return Double.isNaN(mNow) ? now(fallback) : mNow;
    }

    public static double metroPrev(double fallback) {
        return Double.isNaN(mNow) ? prev(fallback) : mPrev;
    }

    public static double metroAt(float partial, double fallback) {
        return Double.isNaN(mNow) ? at(partial, fallback) : mPrev + (mNow - mPrev) * partial;
    }
}

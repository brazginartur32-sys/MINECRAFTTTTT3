package com.mavmavcat.domkredit.metro;

/**
 * Часы поездов на клиенте.
 * - Электричка идёт по игровому времени сервера ({@link #now}), метро — по своим часам реального времени ({@link #metroNow}).
 * - Обе — через {@link SmoothClock}: сервер раз в полсекунды шлёт обе отметки, клиент ведёт поезд плавно, без рывков «догнать расписание».
 * - Пока отметок нет (первые секунды в мире) — как раньше, по игровому времени клиента.
 */
public final class MetroClock {
    private static final SmoothClock RAIL = new SmoothClock(false);
    private static final SmoothClock METRO = new SmoothClock(true);
    /** Время суток: часы в руке, в телефоне и на вокзале, положение солнца. */
    private static final SmoothClock DAY = new SmoothClock(false);
    private static boolean dayRuns;
    // запасной вариант до первой отметки: игровое время клиента со сглаживанием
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
            now = now + (1.0 + Math.max(-0.05, Math.min(0.05, (world - now) * 0.02)));
        }

        RAIL.tick(paused);
        DAY.tick(paused);
    }

    public static void reset() {
        now = Double.NaN;
        RAIL.reset();
        DAY.reset();
        dayRuns = false;
    }

    /** Отметка сервера о времени суток (раз в секунду). Возвращает, что показывать: плавное время, а не скачок. */
    public static long daySync(long day, boolean runs) {
        if (!runs || !dayRuns) {
            // время остановлено командой или только что пошло — показываем как есть
            DAY.reset();
        }

        dayRuns = runs;
        if (!runs) {
            return day;
        }

        DAY.sync(day, System.nanoTime());
        double shown = DAY.now(day);
        return Math.abs(shown - day) > 60.0 ? day : (long)Math.floor(shown);
    }

    public static long dayNow(long fallback) {
        return dayRuns && DAY.ready() ? (long)Math.floor(DAY.now(fallback)) : fallback;
    }

    public static double now(double fallback) {
        return RAIL.ready() ? RAIL.now(fallback) : (Double.isNaN(now) ? fallback : now);
    }

    public static double prev(double fallback) {
        return RAIL.ready() ? RAIL.prev(fallback) : (Double.isNaN(now) ? fallback - 1.0 : prev);
    }

    public static double at(float partial, double fallback) {
        if (RAIL.ready()) {
            return RAIL.at(partial, fallback);
        }

        return Double.isNaN(now) ? fallback - 2.0 + partial : prev + (now - prev) * partial;
    }

    /** Отметка сервера: часы метро и игровое время (для электрички). */
    public static void metroSync(double serverTime, long gameTime) {
        long nanos = System.nanoTime();
        METRO.sync(serverTime, nanos);
        RAIL.sync(gameTime, nanos);
    }

    public static void metroTick(boolean paused) {
        METRO.tick(paused);
    }

    public static void metroReset() {
        METRO.reset();
    }

    public static double metroNow(double fallback) {
        return METRO.ready() ? METRO.now(now(fallback)) : now(fallback);
    }

    public static double metroPrev(double fallback) {
        return METRO.ready() ? METRO.prev(prev(fallback)) : prev(fallback);
    }

    public static double metroAt(float partial, double fallback) {
        return METRO.ready() ? METRO.at(partial, at(partial, fallback)) : at(partial, fallback);
    }

    /** Для отладки: оценка скорости сервера (1.0 — 20 тиков в секунду). */
    public static double railRate() {
        return RAIL.rate();
    }
}

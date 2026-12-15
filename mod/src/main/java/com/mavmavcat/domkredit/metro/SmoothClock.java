package com.mavmavcat.domkredit.metro;

import java.util.ArrayDeque;

/**
 * Плавные часы поезда на клиенте. Сервер шлёт своё время раз в полсекунды. Раньше клиент тянул поезд
 * к каждой отметке до ±35 % скорости — при лагах и задержках сети поезд то разгонялся, то притормаживал.
 *
 * Теперь:
 * - отметки сети идут с разной задержкой; из последних берём ту, что «приехала быстрее всех»
 *   (у неё самая большая оценка — запоздавшие пакеты всегда отстают);
 * - для игрового времени (электричка) скорость сервера меряем по отметкам за 4 с: если сервер
 *   телефона даёт 15 тиков в секунду, поезд плавно идёт на 75 %, а не дёргается;
 * - поправка к оценке — не больше 5 % скорости, поэтому её не видно; прыжок — только при расхождении больше 3 с.
 */
public final class SmoothClock {
    private static final double TICK_NS = 5.0E7;
    private final ArrayDeque<double[]> samples = new ArrayDeque<>();
    /** Часы сервера сами идут по реальному времени (метро): скорость всегда 1, загадывать вперёд можно сколько угодно. */
    private final boolean realTime;
    private double rate = 1.0;
    private double now = Double.NaN;
    private double prev;
    private long pausedAt;

    public SmoothClock(boolean realTime) {
        this.realTime = realTime;
    }

    public void reset() {
        this.samples.clear();
        this.now = Double.NaN;
        this.rate = 1.0;
        this.pausedAt = 0L;
    }

    public boolean ready() {
        return !this.samples.isEmpty();
    }

    public void sync(double value, long nanos) {
        double[] last = this.samples.peekLast();
        if (last != null && value + 200.0 < last[0]) {
            // время сервера ушло назад (новый мир, /time) — старые отметки не годятся
            this.samples.clear();
            this.now = Double.NaN;
        }

        this.samples.addLast(new double[]{value, nanos});
        while (this.samples.size() > 2 && nanos - (long)this.samples.peekFirst()[1] > 4_000_000_000L) {
            this.samples.removeFirst();
        }

        if (!this.realTime && this.samples.size() >= 2) {
            double[] a = this.samples.peekFirst();
            double[] b = this.samples.peekLast();
            double dt = (b[1] - a[1]) / TICK_NS;
            if (dt >= 30.0) {
                double r = (b[0] - a[0]) / dt;
                this.rate += (Math.max(0.05, Math.min(1.5, r)) - this.rate) * 0.25;
            }
        }
    }

    /** Где сейчас часы сервера (по самой свежей и самой быстрой отметке). */
    private double target(long nanos) {
        double[] last = this.samples.peekLast();
        // Игровое время сервер может остановить (замер, сохранение мира): дальше 1,2 с после последней
        // отметки его не угадываем — поезд плавно остановится вместе с сервером.
        long until = this.realTime ? nanos : Math.min(nanos, (long)last[1] + 1_200_000_000L);
        double best = -Double.MAX_VALUE;
        for (double[] s : this.samples) {
            best = Math.max(best, s[0] + Math.max(0L, until - (long)s[1]) / TICK_NS * this.rate);
        }

        return best;
    }

    public void tick(boolean paused) {
        if (this.samples.isEmpty()) {
            return;
        }

        long n = System.nanoTime();
        if (paused) {
            if (this.pausedAt == 0L) {
                this.pausedAt = n;
            }

            return;
        }

        if (this.pausedAt != 0L) {
            // после паузы не прыгаем вперёд: сдвигаем отметки на длину паузы
            long shift = n - this.pausedAt;
            for (double[] s : this.samples) {
                s[1] += shift;
            }

            this.pausedAt = 0L;
        }

        double t = this.target(n);
        if (Double.isNaN(this.now) || Math.abs(t - this.now) > 60.0) {
            this.now = t;
            this.prev = t - this.rate;
            return;
        }

        this.prev = this.now;
        double err = t - this.now;
        double step = this.rate + Math.max(-0.05, Math.min(0.05, err * 0.02));
        boolean stale = !this.realTime && n - (long)this.samples.peekLast()[1] > 1_000_000_000L;
        if (stale) {
            // сервер молчит больше секунды: не уезжаем вперёд него
            step = Math.max(0.0, Math.min(step, err));
        }

        this.now += Math.max(0.0, step);
    }

    public double now(double fallback) {
        return Double.isNaN(this.now) ? fallback : this.now;
    }

    public double prev(double fallback) {
        return Double.isNaN(this.now) ? fallback - 1.0 : this.prev;
    }

    public double at(float partial, double fallback) {
        return Double.isNaN(this.now) ? fallback - 1.0 + partial : this.prev + (this.now - this.prev) * partial;
    }

    public double rate() {
        return this.rate;
    }
}

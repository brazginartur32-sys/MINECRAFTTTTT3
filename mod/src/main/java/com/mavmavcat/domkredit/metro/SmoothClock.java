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
    /** Часы сервера сами идут по реальному времени (метро): скорость всегда 1, её не оцениваем. */
    private final boolean realTime;
    private double rate = 1.0;
    private boolean rateKnown;
    /** Средний промежуток между отметками (нс): при 10 тиках сервера в секунду отметки приходят раз в секунду, а не в полсекунды. */
    private double gap = 5.0E8;
    private double now = Double.NaN;
    private double prev;
    private long pausedAt;
    private long tickAt;
    /** Сколько на деле длится тик клиента (1 — ровно 50 мс): на перегруженном телефоне он дольше, и часы отставали, а потом прыгали. */
    private double tickLen = 1.0;

    public SmoothClock(boolean realTime) {
        this.realTime = realTime;
    }

    public void reset() {
        this.samples.clear();
        this.now = Double.NaN;
        this.rate = 1.0;
        this.rateKnown = false;
        this.pausedAt = 0L;
        this.tickAt = 0L;
        this.tickLen = 1.0;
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

        if (last != null && nanos > last[1]) {
            this.gap += (Math.min(4.0E9, nanos - last[1]) - this.gap) * 0.2;
        }

        this.samples.addLast(new double[]{value, nanos});
        while (this.samples.size() > 2 && nanos - (long)this.samples.peekFirst()[1] > 4_000_000_000L) {
            this.samples.removeFirst();
        }

        if (!this.realTime && this.samples.size() >= 2) {
            double[] a = this.samples.peekFirst();
            double[] b = this.samples.peekLast();
            double dt = (b[1] - a[1]) / TICK_NS;
            if (dt >= 20.0) {
                double r = Math.max(0.05, Math.min(1.5, (b[0] - a[0]) / dt));
                // первая оценка — сразу (иначе на медленном сервере поезд первые секунды убегает вперёд), дальше — плавно
                this.rate = this.rateKnown ? this.rate + (r - this.rate) * 0.25 : r;
                this.rateKnown = true;
            }
        }
    }

    /** Где сейчас часы сервера (по самой свежей и самой быстрой отметке). */
    private double target(long nanos) {
        double[] last = this.samples.peekLast();
        // Сервер может замереть (подгрузка чанков, сохранение мира, пауза): дальше чем на «молчание» после последней
        // отметки его не угадываем — поезд плавно остановится вместе с сервером и не уедет туда, где у вас нет чанков.
        long until = Math.min(nanos, (long)last[1] + this.silence() + 200_000_000L);
        double best = -Double.MAX_VALUE;
        for (double[] s : this.samples) {
            best = Math.max(best, s[0] + Math.max(0L, until - (long)s[1]) / TICK_NS * this.rate);
        }

        return best;
    }

    public void tick(boolean paused) {
        this.tick(paused, System.nanoTime());
    }

    /** То же с заданным временем (для проверки на симуляции). */
    public void tick(boolean paused, long n) {
        if (this.samples.isEmpty()) {
            return;
        }

        if (paused) {
            if (this.pausedAt == 0L) {
                this.pausedAt = n;
            }

            this.tickAt = 0L;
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

        if (this.tickAt != 0L) {
            this.tickLen += (Math.min(20.0, (n - this.tickAt) / TICK_NS) - this.tickLen) * 0.03;
        }

        this.tickAt = n;
        // обычная неровность кадров часы не трогает: учитываем только настоящую нехватку тиков
        double pace = this.rate * (Math.abs(this.tickLen - 1.0) < 0.2 ? 1.0 : this.tickLen);
        double t = this.target(n);
        if (Double.isNaN(this.now) || Math.abs(t - this.now) > 60.0) {
            this.now = t;
            this.prev = t - this.rate;
            return;
        }

        this.prev = this.now;
        double err = t - this.now;
        // обычно поправка до 5 % скорости — её не видно; после замирания сервера (расхождение больше 10 тиков) — до 15 %
        double lim = (Math.abs(err) > 10.0 ? 0.15 : 0.05) * Math.max(0.2, pace);
        double step = pace + Math.max(-lim, Math.min(lim, err * 0.02));
        boolean stale = n - (long)this.samples.peekLast()[1] > this.silence();
        if (stale) {
            // сервер молчит больше секунды: не уезжаем вперёд него
            step = Math.max(0.0, Math.min(step, err));
        }

        this.now += Math.max(0.0, step);
    }

    /** Сколько ждать отметку, прежде чем считать, что сервер замер: 0,8 с или 1,8 обычного промежутка. */
    private long silence() {
        return (long)Math.max(8.0E8, this.gap * 1.8);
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

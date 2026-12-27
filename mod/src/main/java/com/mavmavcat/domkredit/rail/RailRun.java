package com.mavmavcat.domkredit.rail;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

public final class RailRun {
    public static final double DOOR_OPEN_AT = 1.5;
    public static final double DOOR_CLOSE_BEFORE = 3.5;
    public static final double DOOR_ANIM = 1.2;
    public static final double OPEN = Double.MAX_VALUE;
    public static final double PASS = -1.0;
    public final int id;
    public final int dir;
    public final long depart;
    public boolean cancelled;
    public int delay;
    public boolean halted;
    public final List<RailRun.Seg> segs = new ArrayList<>();
    public double[] vlim;
    public boolean signal;
    public boolean express;
    public boolean gap;
    /** Когда поезд отправится с каждой станции по расписанию (без опозданий); у конечной — прибытие. */
    public double[] plan = new double[0];
    /** То же, но как выходит на деле: считает сервер с учётом поездов впереди, границы и света. */
    public double[] eta = new double[0];
    private double legV;

    public RailRun(int id, int dir, long depart) {
        this.id = id;
        this.dir = dir;
        this.depart = depart;
    }

    public RailRun.Seg seg(double t) {
        if (this.segs.isEmpty()) {
            return null;
        }

        for (int i = this.segs.size() - 1; i >= 0; i--) {
            if (t >= this.segs.get(i).t0()) {
                return this.segs.get(i);
            }
        }

        return this.segs.get(0);
    }

    public double d(double t) {
        RailRun.Seg s = this.seg(t);
        return s == null ? 0.0 : s.d(t);
    }

    public double v(double t) {
        RailRun.Seg s = this.seg(t);
        return s == null ? 0.0 : s.v(t);
    }

    public int stop(double t) {
        RailRun.Seg s = this.seg(t);
        return s != null && !(t > s.t1()) ? s.stop() : -1;
    }

    public double doors(double t) {
        RailRun.Seg s = this.seg(t);
        if (s != null && s.doors() && !(t > s.t1())) {
            double since = (t - s.t0()) / 20.0;
            double open = Math.max(0.0, Math.min(1.0, (since - 1.5) / 1.2));
            if (s.t1() == Double.MAX_VALUE) {
                return open;
            }

            double until = (s.t1() - t) / 20.0;
            double close = Math.max(0.0, Math.min(1.0, (until - 3.5) / 1.2));
            return Math.min(open, close);
        } else {
            return 0.0;
        }
    }

    public double until(double t) {
        RailRun.Seg s = this.seg(t);
        return s != null && s.stop() >= 0 && s.t1() != Double.MAX_VALUE ? (s.t1() - t) / 20.0 : Double.MAX_VALUE;
    }

    public double end() {
        return this.segs.isEmpty() ? this.depart : this.segs.get(this.segs.size() - 1).t1();
    }

    public double appear() {
        return this.segs.isEmpty() ? this.depart : this.segs.get(0).t0();
    }

    public double arrival(int stop) {
        for (RailRun.Seg s : this.segs) {
            if (s.stop() == stop) {
                return s.t0();
            }

            if (s.t1() == Double.MAX_VALUE) {
                return Double.MAX_VALUE;
            }
        }

        return Double.MAX_VALUE;
    }

    public double departure(int stop) {
        for (RailRun.Seg s : this.segs) {
            if (s.stop() == stop) {
                return s.t1();
            }

            if (s.t1() == Double.MAX_VALUE) {
                return Double.MAX_VALUE;
            }
        }

        return Double.MAX_VALUE;
    }

    /** Отправление со станции: точное, если оно уже решено, иначе — ожидаемое. */
    public double leaves(int stop) {
        double dep = this.departure(stop);
        double e = stop < this.eta.length ? this.eta[stop] : Double.MAX_VALUE;
        return dep == Double.MAX_VALUE ? e : (e == Double.MAX_VALUE ? dep : Math.max(dep, e));
    }

    /** Время ещё не решено окончательно: поезд ждёт света, пограничников или свободного пути. */
    public boolean guess(int stop) {
        double dep = this.departure(stop);
        return dep == Double.MAX_VALUE || this.leaves(stop) > dep + 40.0;
    }

    /** На сколько секунд поезд опаздывает на этой станции. */
    public int late(int stop) {
        double e = this.leaves(stop);
        return stop < this.plan.length && e != Double.MAX_VALUE ? (int)Math.max(0.0, (e - this.plan[stop]) / 20.0) : this.delay;
    }

    /** Когда голова поезда будет на этой отметке пути; MAX — не доедет. */
    public double passes(double at) {
        for (RailRun.Seg s : this.segs) {
            if (s.t1() == Double.MAX_VALUE) {
                return s.d0() >= at ? s.t0() : Double.MAX_VALUE;
            }

            if (s.d(s.t1()) >= at) {
                double a = s.t0();
                double b = s.t1();
                for (int i = 0; i < 40 && b - a > 0.5; i++) {
                    double m = (a + b) / 2.0;
                    if (s.d(m) >= at) {
                        b = m;
                    } else {
                        a = m;
                    }
                }

                return b;
            }
        }

        return Double.MAX_VALUE;
    }

    public RailRun copy() {
        RailRun r = new RailRun(this.id, this.dir, this.depart);
        r.cancelled = this.cancelled;
        r.delay = this.delay;
        r.halted = this.halted;
        r.segs.addAll(this.segs);
        r.vlim = this.vlim;
        r.signal = this.signal;
        r.express = this.express;
        r.gap = this.gap;
        r.plan = this.plan;
        r.eta = this.eta;
        return r;
    }

    public void planFrom(double t, double d, double v, int from, double[] stopD, double[] dwell, RailConfig c) {
        double now = t;
        double pos = d;
        double vel = v;

        for (int i = from; i < stopD.length; i++) {
            double lim = this.vlim != null && i < this.vlim.length ? this.vlim[i] : c.vmax;
            if (dwell[i] == -1.0 && i < stopD.length - 1) {
                double next = this.vlim != null && i + 1 < this.vlim.length ? this.vlim[i + 1] : c.vmax;
                now = this.leg(now, pos, vel, stopD[i], c, lim, Math.min(lim, next));
                pos = stopD[i];
                vel = this.legV;
            } else {
                now = this.leg(now, pos, vel, stopD[i], c, lim, 0.0);
                pos = stopD[i];
                vel = 0.0;
                boolean doors = dwell[i] > 0.0;
                if (dwell[i] == Double.MAX_VALUE) {
                    this.segs.add(new RailRun.Seg(now, Double.MAX_VALUE, pos, 0.0, 0.0, i, false));
                    return;
                }

                double end = now + Math.max(0.0, dwell[i]) * 20.0;
                this.segs.add(new RailRun.Seg(now, end, pos, 0.0, 0.0, i, doors));
                now = end;
                if (i == stopD.length - 1) {
                    this.segs.add(new RailRun.Seg(end, Double.MAX_VALUE, pos, 0.0, 0.0, i, false));
                }
            }
        }
    }

    private double leg(double t, double d, double v0, double at, RailConfig c, double vmax, double vEnd) {
        double dist = at - d;
        this.legV = vEnd;
        if (dist <= 1.0E-6) {
            this.legV = v0;
            return t;
        }

        double acc = c.accel;
        double dec = c.decel;
        if (v0 > vEnd && (v0 * v0 - vEnd * vEnd) / (2.0 * dec) >= dist) {
            double a = (vEnd * vEnd - v0 * v0) / (2.0 * dist);
            double dur = (vEnd - v0) / a;
            this.segs.add(new RailRun.Seg(t, t + dur * 20.0, d, v0, a, -1, false));
            return t + dur * 20.0;
        }

        if (v0 < vEnd && v0 * v0 + 2.0 * acc * dist <= vEnd * vEnd) {
            double v1 = Math.sqrt(v0 * v0 + 2.0 * acc * dist);
            double dur = (v1 - v0) / acc;
            this.segs.add(new RailRun.Seg(t, t + dur * 20.0, d, v0, acc, -1, false));
            this.legV = v1;
            return t + dur * 20.0;
        }

        double peak = Math.min(vmax, Math.sqrt((2.0 * acc * dec * dist + dec * v0 * v0 + acc * vEnd * vEnd) / (acc + dec)));
        peak = Math.max(peak, Math.min(v0, vmax));
        peak = Math.max(peak, vEnd);
        double now = t;
        double pos = d;
        if (peak > v0 + 1.0E-6) {
            double dur = (peak - v0) / acc;
            this.segs.add(new RailRun.Seg(now, now + dur * 20.0, pos, v0, acc, -1, false));
            pos += (peak * peak - v0 * v0) / (2.0 * acc);
            now += dur * 20.0;
        } else if (peak < v0 - 1.0E-6) {
            double dur = (v0 - peak) / dec;
            this.segs.add(new RailRun.Seg(now, now + dur * 20.0, pos, v0, -dec, -1, false));
            pos += (v0 * v0 - peak * peak) / (2.0 * dec);
            now += dur * 20.0;
        }

        double brake = (peak * peak - vEnd * vEnd) / (2.0 * dec);
        double cruise = at - pos - brake;
        if (cruise > 1.0E-6 && peak > 1.0E-6) {
            double dur = cruise / peak;
            this.segs.add(new RailRun.Seg(now, now + dur * 20.0, pos, peak, 0.0, -1, false));
            pos += cruise;
            now += dur * 20.0;
        }

        if (peak - vEnd > 1.0E-6) {
            double rest = Math.max(1.0E-6, at - pos);
            double a = (vEnd * vEnd - peak * peak) / (2.0 * rest);
            double dur = (vEnd - peak) / a;
            this.segs.add(new RailRun.Seg(now, now + dur * 20.0, pos, peak, a, -1, false));
            now += dur * 20.0;
        }

        return now;
    }

    public void brake(double t, RailConfig c) {
        double d = this.d(t);
        double v = this.v(t);
        this.cut(t);
        if (v > 0.001) {
            double dur = v / c.decel;
            this.segs.add(new RailRun.Seg(t, t + dur * 20.0, d, v, -c.decel, -1, false));
            t += dur * 20.0;
            d += v * v / (2.0 * c.decel);
        }

        this.segs.add(new RailRun.Seg(t, Double.MAX_VALUE, d, 0.0, 0.0, -1, false));
    }

    public void cut(double t) {
        while (!this.segs.isEmpty() && this.segs.get(this.segs.size() - 1).t0() >= t) {
            this.segs.remove(this.segs.size() - 1);
        }

        if (!this.segs.isEmpty()) {
            RailRun.Seg last = this.segs.remove(this.segs.size() - 1);
            this.segs.add(new RailRun.Seg(last.t0(), t, last.d0(), last.v0(), last.a(), last.stop(), last.doors()));
        }
    }

    public void halt(double t, RailConfig c) {
        RailRun.Seg s = this.seg(t);
        if (s != null && !this.halted) {
            this.halted = true;
            double d = this.d(t);
            double v = this.v(t);
            if (s.hold() && t < s.t1()) {
                this.cut(t);
                this.segs.add(new RailRun.Seg(t, Double.MAX_VALUE, d, 0.0, 0.0, s.stop(), s.doors()));
            } else {
                this.cut(t);
                if (v > 0.001) {
                    double dur = v / c.decel;
                    this.segs.add(new RailRun.Seg(t, t + dur * 20.0, d, v, -c.decel, -1, false));
                    t += dur * 20.0;
                    d += v * v / (2.0 * c.decel);
                }

                this.segs.add(new RailRun.Seg(t, Double.MAX_VALUE, d, 0.0, 0.0, -1, false));
            }
        }
    }

    public void resume(double t, double[] stopD, double[] dwell, RailConfig c, double stay) {
        if (!this.segs.isEmpty()) {
            RailRun.Seg last = this.segs.get(this.segs.size() - 1);
            if (last.t1() == Double.MAX_VALUE && t < last.t0()) {
                // ещё тормозит — едет дальше с той скорости, какая есть (раньше вставал посреди перегона навсегда)
                double d = this.d(t);
                double v = this.v(t);
                this.halted = false;
                this.cut(t);
                this.planFrom(t, d, v, firstAfter(stopD, d), stopD, dwell, c);
            } else if (last.t1() == Double.MAX_VALUE) {
                this.halted = false;
                this.segs.remove(this.segs.size() - 1);
                double end = t;
                if (last.stop() >= 0 && last.doors() && stay > 0.0) {
                    end = t + stay * 20.0;
                }

                this.segs.add(new RailRun.Seg(last.t0(), Math.max(end, last.t0()), last.d0(), 0.0, 0.0, last.stop(), last.doors()));
                int next = last.stop() >= 0 ? last.stop() + 1 : firstAfter(stopD, last.d0());
                this.planFrom(Math.max(end, last.t0()), last.d0(), 0.0, next, stopD, dwell, c);
            }
        }
    }

    static int firstAfter(double[] stopD, double d) {
        for (int i = 0; i < stopD.length; i++) {
            if (stopD[i] > d + 0.5) {
                return i;
            }
        }

        return stopD.length;
    }

    public void shift(double dt) {
        for (int i = 0; i < this.segs.size(); i++) {
            RailRun.Seg s = this.segs.get(i);
            this.segs
                .set(i, new RailRun.Seg(s.t0() + dt, s.t1() == Double.MAX_VALUE ? Double.MAX_VALUE : s.t1() + dt, s.d0(), s.v0(), s.a(), s.stop(), s.doors()));
        }

        this.delay = this.delay + (int)Math.round(dt / 20.0);
    }

    public void hold(double t) {
        RailRun.Seg s = this.seg(t);
        if (s != null && s.hold() && !(t >= s.t1())) {
            this.cut(t);
            this.segs.add(new RailRun.Seg(t, Double.MAX_VALUE, s.d0(), 0.0, 0.0, s.stop(), s.doors()));
            this.signal = true;
        }
    }

    public boolean parked(double t, int last) {
        RailRun.Seg s = this.seg(t);
        return s != null && s.stop() == last && s.t1() == Double.MAX_VALUE && !s.doors() && t >= s.t0();
    }

    public boolean waiting(double t) {
        RailRun.Seg s = this.seg(t);
        return s != null && s.t1() == Double.MAX_VALUE && t >= s.t0();
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(this.id);
        buf.writeByte(this.dir | (this.express ? 2 : 0));
        buf.writeVarLong(this.depart);
        buf.writeBoolean(this.cancelled);
        buf.writeVarInt(this.delay);
        buf.writeBoolean(this.halted);
        times(buf, this.plan);
        times(buf, this.eta);
        buf.writeVarInt(this.segs.size());

        for (RailRun.Seg s : this.segs) {
            buf.writeDouble(s.t0());
            buf.writeDouble(s.t1());
            buf.writeDouble(s.d0());
            buf.writeDouble(s.v0());
            buf.writeDouble(s.a());
            buf.writeVarInt(s.stop() + 1);
            buf.writeBoolean(s.doors());
        }
    }

    private static void times(FriendlyByteBuf buf, double[] a) {
        buf.writeByte(a.length);
        for (double v : a) {
            buf.writeVarLong(v == Double.MAX_VALUE ? 0L : (long)v + 1L);
        }
    }

    private static double[] times(FriendlyByteBuf buf) {
        double[] a = new double[buf.readByte()];
        for (int i = 0; i < a.length; i++) {
            long v = buf.readVarLong();
            a[i] = v == 0L ? Double.MAX_VALUE : v - 1L;
        }

        return a;
    }

    public static RailRun read(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        int b = buf.readByte();
        RailRun r = new RailRun(id, b & 1, buf.readVarLong());
        r.express = (b & 2) != 0;
        r.cancelled = buf.readBoolean();
        r.delay = buf.readVarInt();
        r.halted = buf.readBoolean();
        r.plan = times(buf);
        r.eta = times(buf);
        int n = buf.readVarInt();

        for (int i = 0; i < n; i++) {
            r.segs
                .add(
                    new RailRun.Seg(
                        buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt() - 1, buf.readBoolean()
                    )
                );
        }

        return r;
    }

    public record Seg(double t0, double t1, double d0, double v0, double a, int stop, boolean doors) {
        double dt(double t) {
            return (Math.min(t, this.t1) - this.t0) / 20.0;
        }

        double d(double t) {
            double s = Math.max(0.0, this.dt(t));
            return this.d0 + this.v0 * s + this.a * s * s / 2.0;
        }

        double v(double t) {
            return Math.max(0.0, this.v0 + this.a * Math.max(0.0, this.dt(t)));
        }

        boolean hold() {
            return this.v0 == 0.0 && this.a == 0.0;
        }
    }
}

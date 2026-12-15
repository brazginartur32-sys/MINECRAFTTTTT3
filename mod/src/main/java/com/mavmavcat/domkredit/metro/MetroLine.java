package com.mavmavcat.domkredit.metro;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

public final class MetroLine {
    public static final double TRACK = 2.5;
    public static final double CAR_LEN = 12.0;
    public static final double CAR_GAP = 0.7;
    public static final int CARS = 5;
    public static final double BOGIE = 4.3;
    public static final double TRAIN_LEN = 62.8;
    public static final double VMAX = 40.0;
    public static final double VBOOST = 55.0;
    public static final double VMIN = 7.0;
    public static final double ACC = 1.4;
    public static final double DEC = 1.3;
    public static final double DEC_SOFT = 0.85;
    public static final double LAT = 6.0;
    public static final double LEG_TARGET = 45.0;
    /** Перегон между станциями — от 40 до 50 секунд: быстрее разгоняемся на длинных, не ползём на коротких. */
    static final double LEG_LO = 40.0;
    static final double LEG_HI = 50.0;
    /** Ниже этой скорости (≈90 км/ч) поезд на перегоне не сбавляет ради расписания. */
    static final double CRUISE_MIN = 25.0;
    public static final double LEG_MIN = 40.0;
    public static final double LEG_MAX = 60.0;
    public static final double DWELL = 20.0;
    public static final double DOOR_OPEN_AT = 1.5;
    public static final double DOOR_CLOSE_BEFORE = 3.5;
    public static final double DOOR_ANIM = 1.2;
    public static final double HEADWAY = 150.0;
    public static final int SEATS = 10;
    public final int n;
    public final double[] cx;
    public final double[] cz;
    public final double[] cy;
    public final MetroLine.Station[] stations;
    public final MetroLine.Track[] tracks = new MetroLine.Track[2];
    final int[] qx;
    final int[] qz;
    final int[] qy;

    MetroLine(int[] qx, int[] qz, int[] qy, MetroLine.Station[] stations) {
        this.qx = qx;
        this.qz = qz;
        this.qy = qy;
        this.n = qx.length;
        this.cx = new double[this.n];
        this.cz = new double[this.n];
        this.cy = new double[this.n];

        for (int i = 0; i < this.n; i++) {
            this.cx[i] = qx[i] / 16.0;
            this.cz[i] = qz[i] / 16.0;
            this.cy[i] = qy[i] / 16.0;
        }

        this.stations = stations;
        this.tracks[0] = this.buildTrack(1);
        this.tracks[1] = this.buildTrack(-1);

        for (MetroLine.Track t : this.tracks) {
            this.timetable(t, t == this.tracks[0]);
        }
    }

    public double[] dir(int k) {
        int a = Math.floorMod(k - 1, this.n);
        int b = Math.floorMod(k + 1, this.n);
        double dx = this.cx[b] - this.cx[a];
        double dz = this.cz[b] - this.cz[a];
        double l = Math.sqrt(dx * dx + dz * dz);
        return l < 1.0E-9 ? new double[]{0.0, 1.0} : new double[]{dx / l, dz / l};
    }

    private MetroLine.Track buildTrack(int sign) {
        MetroLine.Track t = new MetroLine.Track();
        t.x = new double[this.n];
        t.y = new double[this.n];
        t.z = new double[this.n];
        t.s = new double[this.n];

        for (int m = 0; m < this.n; m++) {
            int k = sign > 0 ? m : this.n - 1 - m;
            double[] d = this.dir(k);
            double off = 2.5 * sign;
            t.x[m] = this.cx[k] - d[1] * off;
            t.z[m] = this.cz[k] + d[0] * off;
            t.y[m] = this.cy[k];
        }

        double s = 0.0;

        for (int m = 0; m < this.n; m++) {
            t.s[m] = s;
            int nx = (m + 1) % this.n;
            s += Math.hypot(t.x[nx] - t.x[m], t.z[nx] - t.z[m]);
        }

        t.length = s;
        return t;
    }

    private int stationPoint(boolean forward, MetroLine.Station st) {
        return forward ? st.at : this.n - 1 - st.at;
    }

    private int pointAt(MetroLine.Track t, double s) {
        s = wrap(s, t.length);
        int lo = 0;
        int hi = this.n - 1;

        while (lo < hi) {
            int mid = lo + hi + 1 >>> 1;
            if (t.s[mid] <= s) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }

        return lo;
    }

    static double wrap(double s, double len) {
        return s - len * Math.floor(s / len);
    }

    public double[] at(int track, double s) {
        MetroLine.Track t = this.tracks[track];
        s = wrap(s, t.length);
        int k = this.pointAt(t, s);
        int k1 = (k + 1) % this.n;
        double seg = (k1 == 0 ? t.length : t.s[k1]) - t.s[k];
        double f = seg < 1.0E-9 ? 0.0 : (s - t.s[k]) / seg;
        return new double[]{t.x[k] + (t.x[k1] - t.x[k]) * f, t.y[k] + (t.y[k1] - t.y[k]) * f, t.z[k] + (t.z[k1] - t.z[k]) * f};
    }

    private void timetable(MetroLine.Track t, boolean forward) {
        int ns = this.stations.length;
        int[] stopPoint = new int[ns];
        boolean[] isStop = new boolean[this.n];
        int[] stopOf = new int[this.n];
        Arrays.fill(stopOf, -1);
        int i = 0;

        while (i < ns) {
            int c = this.stationPoint(forward, this.stations[i]);
            int p = this.pointAt(t, t.s[c] + 31.4);
            stopPoint[i] = p;
            isStop[p] = true;
            stopOf[p] = i++;
        }

        double[] lim = new double[this.n + 1];

        for (int k = 0; k < this.n; k++) {
            lim[k] = Math.min(55.0, Math.sqrt(6.0 * this.radius(t, k)));
        }

        int start = ns > 0 ? stopPoint[0] : 0;
        t.idx = new int[this.n + 1];
        t.u = new double[this.n + 1];
        t.v = new double[this.n + 1];
        t.tIn = new double[this.n + 1];
        t.tOut = new double[this.n + 1];
        t.stop = new int[this.n + 1];
        t.stopM = new int[ns];
        double u = 0.0;

        for (int m = 0; m <= this.n; m++) {
            int k = (start + m) % this.n;
            t.idx[m] = k;
            t.u[m] = u;
            t.stop[m] = m < this.n && isStop[k] ? stopOf[k] : (m == this.n && ns > 0 ? stopOf[start] : -1);
            int k1 = (k + 1) % this.n;
            u += (k1 == 0 ? t.length : t.s[k1]) - t.s[k];
        }

        for (int m = 0; m < this.n; m++) {
            if (t.stop[m] >= 0) {
                t.stopM[t.stop[m]] = m;
            }
        }

        List<Integer> stops = new ArrayList<>();

        for (int m = 0; m <= this.n; m++) {
            if (t.stop[m] >= 0) {
                stops.add(m);
            }
        }

        if (stops.size() < 2) {
            stops.clear();
            stops.add(0);
            stops.add(this.n);
        }

        t.legSpeed = new double[stops.size() - 1];
        double[] cap = new double[this.n + 1];

        for (int si = 0; si + 1 < stops.size(); si++) {
            int m0 = stops.get(si);
            int m1 = stops.get(si + 1);
            double lo = 7.0;
            double hi = 40.0;
            double best = 40.0;
            double curveBoost = 1.0;
            double drive = 1.0;
            double atMax = this.leg(t, lim, m0, m1, 40.0, cap);
            if (atMax > LEG_HI) {
                lo = 40.0;
                hi = 55.0;
                if (this.leg(t, lim, m0, m1, hi, cap) >= LEG_HI) {
                    best = hi;
                    double cl = 1.0;
                    double ch = 2.5;
                    if (this.leg(t, lim, m0, m1, 55.0, ch, cap) >= LEG_HI) {
                        curveBoost = ch;
                        double dl = 1.0;
                        double dh = 1.7;
                        if (this.leg(t, lim, m0, m1, 55.0, ch, dh, cap) >= LEG_HI) {
                            drive = dh;
                        } else {
                            for (int it = 0; it < 20; it++) {
                                double mid = (dl + dh) / 2.0;
                                if (this.leg(t, lim, m0, m1, 55.0, ch, mid, cap) > LEG_HI) {
                                    dl = mid;
                                } else {
                                    dh = mid;
                                }
                            }

                            drive = dh;
                        }
                    } else {
                        for (int it = 0; it < 20; it++) {
                            double mid = (cl + ch) / 2.0;
                            if (this.leg(t, lim, m0, m1, 55.0, mid, cap) > LEG_HI) {
                                cl = mid;
                            } else {
                                ch = mid;
                            }
                        }

                        curveBoost = ch;
                    }
                } else {
                    for (int it = 0; it < 22; it++) {
                        double mid = (lo + hi) / 2.0;
                        if (this.leg(t, lim, m0, m1, mid, cap) > LEG_HI) {
                            lo = mid;
                        } else {
                            hi = mid;
                        }
                    }

                    best = hi;
                }
            } else if (atMax < LEG_LO && this.leg(t, lim, m0, m1, CRUISE_MIN, cap) > LEG_LO) {
                // Короткий перегон: чуть сбавляем, чтобы ехать не меньше LEG_LO секунд, но не медленнее CRUISE_MIN.
                lo = CRUISE_MIN;
                for (int it = 0; it < 22; it++) {
                    double mid = (lo + hi) / 2.0;
                    if (this.leg(t, lim, m0, m1, mid, cap) > LEG_LO) {
                        lo = mid;
                    } else {
                        hi = mid;
                    }
                }

                best = hi;
            }

            t.legSpeed[si] = best;
            this.leg(t, lim, m0, m1, best, curveBoost, drive, cap);

            for (int m = m0; m <= m1; m++) {
                t.v[m] = cap[m];
            }
        }

        double time = 0.0;

        for (int m = 0; m <= this.n; m++) {
            if (m > 0) {
                double ds = t.u[m] - t.u[m - 1];
                double vv = t.v[m - 1] + t.v[m];
                time += vv < 1.0E-6 ? 0.0 : 2.0 * ds / vv;
            }

            t.tIn[m] = time;
            if (t.stop[m] >= 0 && m > 0 && m < this.n) {
                time += 20.0;
            }

            t.tOut[m] = time;
        }

        t.period = t.tIn[this.n] + (ns > 0 ? 20.0 : 0.0);
        t.trains = Math.max(2, (int)Math.round(t.period / 150.0));
        t.origin = t.s[start];
    }

    private double leg(MetroLine.Track t, double[] lim, int m0, int m1, double vcap, double[] out) {
        return this.leg(t, lim, m0, m1, vcap, 1.0, 1.0, out);
    }

    private double leg(MetroLine.Track t, double[] lim, int m0, int m1, double vcap, double curve, double[] out) {
        return this.leg(t, lim, m0, m1, vcap, curve, 1.0, out);
    }

    private double leg(MetroLine.Track t, double[] lim, int m0, int m1, double vcap, double curve, double drive, double[] out) {
        double end = t.u[m1];

        for (int m = m0; m <= m1; m++) {
            double c = m != m0 && m != m1 ? Math.min(vcap, lim[t.idx[m]] * curve) : 0.0;
            double left = end - t.u[m];
            if (left < 100.0) {
                c = Math.min(c, Math.sqrt(1.7 * Math.max(0.0, left)) + 0.4);
            }

            if (m > m0) {
                double ds = t.u[m] - t.u[m - 1];
                c = Math.min(c, Math.sqrt(out[m - 1] * out[m - 1] + 2.8 * drive * ds));
            }

            out[m] = c;
        }

        out[m1] = 0.0;

        for (int m = m1 - 1; m >= m0; m--) {
            double ds = t.u[m + 1] - t.u[m];
            out[m] = Math.min(out[m], Math.sqrt(out[m + 1] * out[m + 1] + 2.6 * drive * ds));
        }

        double time = 0.0;

        for (int m = m0 + 1; m <= m1; m++) {
            double ds = t.u[m] - t.u[m - 1];
            double vv = out[m - 1] + out[m];
            time += vv < 1.0E-6 ? 0.0 : 2.0 * ds / vv;
        }

        return time;
    }

    private double radius(MetroLine.Track t, int k) {
        int a = Math.floorMod(k - 4, this.n);
        int b = Math.floorMod(k + 4, this.n);
        double ax = t.x[k] - t.x[a];
        double az = t.z[k] - t.z[a];
        double bx = t.x[b] - t.x[k];
        double bz = t.z[b] - t.z[k];
        double la = Math.hypot(ax, az);
        double lb = Math.hypot(bx, bz);
        if (!(la < 1.0E-6) && !(lb < 1.0E-6)) {
            double cross = ax * bz - az * bx;
            double dot = ax * bx + az * bz;
            double ang = Math.abs(Math.atan2(cross, dot));
            return ang < 1.0E-6 ? 1.0E9 : (la + lb) / 2.0 / ang;
        } else {
            return 1.0E9;
        }
    }

    public double tau(int track, int train, double gameTicks) {
        MetroLine.Track t = this.tracks[track];
        double x = gameTicks / 20.0 + train * t.period / t.trains;
        return wrap(x, t.period);
    }

    public MetroLine.State state(int track, int train, double gameTicks) {
        MetroLine.Track t = this.tracks[track];
        double tau = this.tau(track, train, gameTicks);
        if (tau >= t.tIn[this.n]) {
            double since = tau - t.tIn[this.n];
            double until = t.period - tau;
            return new MetroLine.State(t.origin + t.u[this.n], 0.0, t.stop[this.n], doors(since, until), since, until);
        }

        int lo = 0;
        int hi = this.n;

        while (lo < hi) {
            int mid = lo + hi + 1 >>> 1;
            if (t.tIn[mid] <= tau) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }

        int m = lo;
        if (tau < t.tOut[m]) {
            double since = tau - t.tIn[m];
            double until = t.tOut[m] - tau;
            return new MetroLine.State(t.origin + t.u[m], 0.0, t.stop[m], t.stop[m] >= 0 ? doors(since, until) : 0.0, since, until);
        } else {
            double ds = t.u[m + 1] - t.u[m];
            double v0 = t.v[m];
            double v1 = t.v[m + 1];
            double a = ds < 1.0E-9 ? 0.0 : (v1 * v1 - v0 * v0) / (2.0 * ds);
            double dt = tau - t.tOut[m];
            double off = Math.min(ds, Math.max(0.0, v0 * dt + 0.5 * a * dt * dt));
            return new MetroLine.State(t.origin + t.u[m] + off, Math.max(0.0, v0 + a * dt), -1, 0.0, 0.0, 0.0);
        }
    }

    private static double doors(double since, double until) {
        double open = Math.max(0.0, Math.min(1.0, (since - 1.5) / 1.2));
        double close = Math.max(0.0, Math.min(1.0, (until - 3.5) / 1.2));
        return Math.min(open, close);
    }

    public static double carCenter(double head, int car) {
        return head - 6.0 - car * 12.7;
    }

    public MetroLine.Pose pose(int track, int train, int car, double gameTicks) {
        return this.poseAt(track, carCenter(this.state(track, train, gameTicks).head(), car));
    }

    public MetroLine.Pose poseAt(int track, double s) {
        double[] f = this.at(track, s + 4.3);
        double[] r = this.at(track, s - 4.3);
        double dx = f[0] - r[0];
        double dz = f[2] - r[2];
        double h = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float)(-Math.toDegrees(Math.atan2(f[1] - r[1], Math.max(1.0E-6, h))));
        return new MetroLine.Pose((f[0] + r[0]) / 2.0, (f[1] + r[1]) / 2.0, (f[2] + r[2]) / 2.0, yaw, pitch);
    }

    /** Для проверки: время каждого перегона (с) и максимальная скорость на нём (км/ч). */
    public String legReport(int track) {
        MetroLine.Track t = this.tracks[track];
        StringBuilder sb = new StringBuilder();
        int last = -1;
        double vmax = 0.0;
        for (int m = 0; m <= this.n; m++) {
            vmax = Math.max(vmax, t.v[m]);
            if (t.stop[m] >= 0) {
                if (last >= 0) {
                    sb.append(String.format(java.util.Locale.ROOT, "%.0fс/%dкм/ч ", t.tIn[m] - t.tOut[last], Math.round(vmax * 3.6)));
                }

                last = m;
                vmax = 0.0;
            }
        }

        return sb.toString().trim();
    }

    public double nextArrival(int track, int station, double gameTicks) {
        MetroLine.Track t = this.tracks[track];
        int m = t.stopM[station] == 0 ? this.n : t.stopM[station];
        double arrive = t.tIn[m];
        double depart = m == this.n ? t.period : t.tOut[m];
        double best = Double.MAX_VALUE;

        for (int j = 0; j < t.trains; j++) {
            double tau = this.tau(track, j, gameTicks);
            if (tau >= arrive && tau < depart - 3.5) {
                return 0.0;
            }

            best = Math.min(best, wrap(arrive - tau, t.period));
        }

        return best;
    }

    public double travel(int track, int a, int b) {
        MetroLine.Track t = this.tracks[track];
        double dep = t.stopM[a] == 0 ? 0.0 : t.tOut[t.stopM[a]];
        int mb = t.stopM[b] == 0 ? this.n : t.stopM[b];
        return wrap(t.tIn[mb] - dep, t.period);
    }

    public double[] between(int track, double head) {
        MetroLine.Track t = this.tracks[track];
        int ns = this.stations.length;
        double u = wrap(head - t.origin, t.length);
        Integer[] order = new Integer[ns];

        for (int i = 0; i < ns; i++) {
            order[i] = i;
        }

        Arrays.sort(order, (a, b) -> Integer.compare(t.stopM[a], t.stopM[b]));

        for (int k = 0; k < ns; k++) {
            double u0 = t.u[t.stopM[order[k]]];
            double u1 = k + 1 < ns ? t.u[t.stopM[order[k + 1]]] : t.u[this.n];
            if (u >= u0 && u < u1 || k == ns - 1) {
                double f = u1 - u0 < 1.0E-9 ? 0.0 : Math.max(0.0, Math.min(1.0, (u - u0) / (u1 - u0)));
                return new double[]{order[k].intValue(), order[(k + 1) % ns].intValue(), f};
            }
        }

        return new double[]{0.0, 0.0, 0.0};
    }

    public int nextStation(int track, int a) {
        int ns = this.stations.length;
        return track == 0 ? (a + 1) % ns : Math.floorMod(a - 1, ns);
    }

    public byte[] encode() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        this.write(buf);
        byte[] out = new byte[buf.readableBytes()];
        buf.readBytes(out);
        buf.release();
        return out;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(this.n);
        int px = 0;
        int pz = 0;
        int py = 0;

        for (int i = 0; i < this.n; i++) {
            buf.writeVarInt(zig(this.qx[i] - px));
            buf.writeVarInt(zig(this.qz[i] - pz));
            buf.writeVarInt(zig(this.qy[i] - py));
            px = this.qx[i];
            pz = this.qz[i];
            py = this.qy[i];
        }

        buf.writeVarInt(this.stations.length);

        for (MetroLine.Station s : this.stations) {
            buf.writeUtf(s.name, 64);
            buf.writeVarInt(s.at);
            buf.writeInt(s.px);
            buf.writeInt(s.pz);
            buf.writeByte(s.dx);
            buf.writeByte(s.dz);
            buf.writeInt(s.y0);
            buf.writeByte(s.side);
            buf.writeVarInt(s.rise);
            buf.writeInt(s.node);
        }
    }

    public static MetroLine decode(byte[] data) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));

        try {
            return read(buf);
        } finally {
            buf.release();
        }
    }

    public static MetroLine read(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        int[] qx = new int[n];
        int[] qz = new int[n];
        int[] qy = new int[n];
        int px = 0;
        int pz = 0;
        int py = 0;

        for (int i = 0; i < n; i++) {
            px += unzig(buf.readVarInt());
            pz += unzig(buf.readVarInt());
            py += unzig(buf.readVarInt());
            qx[i] = px;
            qz[i] = pz;
            qy[i] = py;
        }

        int ns = buf.readVarInt();
        MetroLine.Station[] st = new MetroLine.Station[ns];

        for (int i = 0; i < ns; i++) {
            MetroLine.Station s = new MetroLine.Station();
            s.name = buf.readUtf(64);
            s.at = buf.readVarInt();
            s.px = buf.readInt();
            s.pz = buf.readInt();
            s.dx = buf.readByte();
            s.dz = buf.readByte();
            s.y0 = buf.readInt();
            s.side = buf.readByte();
            s.rise = buf.readVarInt();
            s.node = buf.readInt();
            st[i] = s;
        }

        return new MetroLine(qx, qz, qy, st);
    }

    private static int zig(int v) {
        return v << 1 ^ v >> 31;
    }

    private static int unzig(int v) {
        return v >>> 1 ^ -(v & 1);
    }

    public double length() {
        double s = 0.0;

        for (int i = 0; i < this.n; i++) {
            int j = (i + 1) % this.n;
            s += Math.hypot(this.cx[j] - this.cx[i], this.cz[j] - this.cz[i]);
        }

        return s;
    }

    public record Pose(double x, double y, double z, float yaw, float pitch) {
    }

    public record State(double head, double speed, int station, double doors, double since, double until) {
    }

    public static final class Station {
        public String name = "";
        public int at;
        public int px;
        public int pz;
        public int dx;
        public int dz;
        public int y0;
        public int side;
        public int rise;
        public int node = -1;

        public double u(double x, double z) {
            return (x - this.px) * this.dx + (z - this.pz) * this.dz;
        }

        public double v(double x, double z) {
            return (x - this.px) * -this.dz + (z - this.pz) * this.dx;
        }

        public double wx(double u, double v) {
            return this.px + this.dx * u - this.dz * v;
        }

        public double wz(double u, double v) {
            return this.pz + this.dz * u + this.dx * v;
        }

        public int bx(int j, int i) {
            return (int)Math.floor(this.wx(j + 0.5, i + 0.5));
        }

        public int bz(int j, int i) {
            return (int)Math.floor(this.wz(j + 0.5, i + 0.5));
        }

        public int mirror(int i) {
            return this.side > 0 ? i : -1 - i;
        }

        public int ground() {
            return this.y0 + 6 + this.rise;
        }
    }

    public static final class Track {
        public double[] x;
        public double[] y;
        public double[] z;
        public double[] s;
        public double length;
        int[] idx;
        double[] u;
        double[] v;
        double[] tIn;
        double[] tOut;
        int[] stop;
        int[] stopM;
        public double period;
        public int trains;
        public double[] legSpeed;
        double origin;
    }
}

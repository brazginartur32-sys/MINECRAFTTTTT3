package com.mavmavcat.domkredit.metro;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadTerrain;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.server.level.ServerLevel;

public final class MetroPlanner {
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "domkredit-metro-planner");
        t.setDaemon(true);
        t.setPriority(1);
        return t;
    });
    static final int HALF = 34;
    static final int STAIRS_FROM = 14;
    static final int MERGE = 220;
    static final double GRADE = 0.035;
    private final RoadTerrain terrain;
    private final List<MetroPlanner.Place> places;
    private final List<MetroPlanner.Road> roads;
    private final List<int[]> boxes;
    public final StringBuilder log = new StringBuilder();
    private MetroLine result;
    private String failure;

    private MetroPlanner(ServerLevel level, List<MetroPlanner.Place> places, List<MetroPlanner.Road> roads, List<int[]> boxes) {
        this.terrain = new RoadTerrain(level);
        this.places = places;
        this.roads = roads;
        this.boxes = boxes;
    }

    public static CompletableFuture<MetroPlanner> start(ServerLevel level, List<MetroPlanner.Place> places, List<MetroPlanner.Road> roads, List<int[]> boxes) {
        MetroPlanner p = new MetroPlanner(level, places, roads, boxes);
        return CompletableFuture.supplyAsync(() -> {
            try {
                p.run();
            } catch (RuntimeException e) {
                p.failure = "ошибка: " + e;
                DomKredit.LOGGER.error("Метро: не удалось спланировать линию", e);
            }

            return p;
        }, EXEC);
    }

    public MetroLine result() {
        return this.result;
    }

    public String failure() {
        return this.failure;
    }

    private static int priority(int type) {
        return switch (type) {
            case 0 -> 0;
            case 1 -> 1;
            case 2 -> 3;
            case 3 -> 2;
            case 4 -> 4;
            case 5 -> 5;
            default -> 6;
        };
    }

    private void run() {
        long t0 = System.currentTimeMillis();
        List<MetroPlanner.Place> sorted = new ArrayList<>(this.places);
        sorted.sort((a, b) -> Integer.compare(priority(a.type()), priority(b.type())));
        List<MetroPlanner.Site> sites = new ArrayList<>();

        for (MetroPlanner.Place p : sorted) {
            boolean near = false;

            for (MetroPlanner.Site s : sites) {
                if (Math.hypot(s.rx - p.x(), s.rz - p.z()) < 220.0) {
                    near = true;
                    break;
                }
            }

            if (!near) {
                MetroPlanner.Site s = new MetroPlanner.Site();
                s.place = p;
                s.rx = p.x();
                s.rz = p.z();
                s.name = p.name().isEmpty() ? RoadNet.typeName(p.type()) : p.name();
                sites.add(s);
            }
        }

        for (int i = 0; i < sites.size(); i++) {
            int same = 1;

            for (int j = 0; j < i; j++) {
                if (sites.get(j).name.equals(sites.get(i).name)) {
                    same++;
                }
            }

            if (same > 1) {
                sites.get(i).name = sites.get(i).name + " " + same;
            }
        }

        if (sites.size() < 3) {
            this.failure = "мало мест для кольца метро: " + sites.size();
        } else {
            order(sites);

            for (MetroPlanner.Site s : sites) {
                this.entrance(s);
            }

            double[][] axis = null;
            double[] ys = null;

            for (int pass = 0; pass < 3; pass++) {
                this.orient(sites);
                axis = this.centerline(sites);
                if (axis == null) {
                    return;
                }

                ys = this.profile(sites, axis);

                for (MetroPlanner.Site s : sites) {
                    for (int it = 0; it < 3; it++) {
                        double off = 14 + s.rise + 2;
                        int gx = (int)Math.floor(s.px - s.dz * off * s.side);
                        int gz = (int)Math.floor(s.pz + s.dx * off * s.side);
                        s.rise = Math.max(4, Math.min(110, this.ground(gx, gz) - (s.y0 + 6)));
                    }
                }
            }

            int n = axis[0].length;
            int[] qx = new int[n];
            int[] qz = new int[n];
            int[] qy = new int[n];

            for (int i = 0; i < n; i++) {
                qx[i] = (int)Math.round(axis[0][i] * 16.0);
                qz[i] = (int)Math.round(axis[1][i] * 16.0);
                qy[i] = (int)Math.round(ys[i] * 16.0);
            }

            MetroLine.Station[] st = new MetroLine.Station[sites.size()];

            for (int i = 0; i < sites.size(); i++) {
                MetroPlanner.Site s = sites.get(i);
                MetroLine.Station m = new MetroLine.Station();
                m.name = s.name;
                m.px = s.px;
                m.pz = s.pz;
                m.dx = s.dx;
                m.dz = s.dz;
                m.y0 = s.y0;
                m.side = s.side;
                m.rise = s.rise;
                m.node = s.place.node();
                m.at = nearest(axis, s.px, s.pz);
                st[i] = m;
            }

            for (MetroLine.Station m : st) {
                for (int k = -34; k <= 34; k++) {
                    qy[Math.floorMod(m.at + k, n)] = m.y0 * 16;
                }
            }

            this.result = new MetroLine(qx, qz, qy, st);
            this.log
                .append("станций ")
                .append(st.length)
                .append(", ось ")
                .append(n)
                .append(" блоков, круг ")
                .append(Math.round(this.result.tracks[0].period))
                .append(" с, поездов в каждую сторону ")
                .append(this.result.tracks[0].trains)
                .append(", за ")
                .append(System.currentTimeMillis() - t0)
                .append(" мс");
        }
    }

    private static void order(List<MetroPlanner.Site> s) {
        int n = s.size();
        List<MetroPlanner.Site> out = new ArrayList<>();
        boolean[] used = new boolean[n];
        int cur = 0;
        used[0] = true;
        out.add(s.get(0));

        for (int step = 1; step < n; step++) {
            int best = -1;
            double bd = Double.MAX_VALUE;

            for (int j = 0; j < n; j++) {
                if (!used[j]) {
                    double d = dist(s.get(cur), s.get(j));
                    if (d < bd) {
                        bd = d;
                        best = j;
                    }
                }
            }

            used[best] = true;
            out.add(s.get(best));
            cur = best;
        }

        boolean better = true;

        while (better) {
            better = false;

            for (int i = 0; i < n - 1; i++) {
                for (int j = i + 2; j < n; j++) {
                    if (i != 0 || j != n - 1) {
                        MetroPlanner.Site a = out.get(i);
                        MetroPlanner.Site b = out.get(i + 1);
                        MetroPlanner.Site c = out.get(j);
                        MetroPlanner.Site d = out.get((j + 1) % n);
                        if (dist(a, c) + dist(b, d) < dist(a, b) + dist(c, d) - 1.0E-6) {
                            Collections.reverse(out.subList(i + 1, j + 1));
                            better = true;
                        }
                    }
                }
            }
        }

        s.clear();
        s.addAll(out);
    }

    private static double dist(MetroPlanner.Site a, MetroPlanner.Site b) {
        return Math.hypot(a.rx - b.rx, a.rz - b.rz);
    }

    private int ground(int x, int z) {
        return this.terrain.surface(x, z) - this.terrain.depth(x, z);
    }

    private void entrance(MetroPlanner.Site s) {
        int[] radii = s.place.type() == 0 ? new int[]{30, 34, 38, 44, 50, 56} : new int[]{20, 24, 28, 32, 37, 42, 48, 54};
        int[] at = this.entrance(s, radii, 4);
        if (at == null) {
            // Рядом ровного места нет (деревня, обрыв, вода): ищем дальше и чуть менее ровное,
            // но всё так же не у построек и не у дороги.
            at = this.entrance(s, new int[]{60, 66, 72, 80, 88, 96, 104}, 6);
        }

        s.ex = at == null ? s.rx + 24 : at[0];
        s.ez = at == null ? s.rz : at[1];
    }

    private int[] entrance(MetroPlanner.Site s, int[] radii, int tol) {
        int[] best = null;
        double bs = Double.MAX_VALUE;

        for (int r : radii) {
            for (int a = 0; a < 24; a++) {
                double ang = a * Math.PI / 12.0;
                int x = (int)Math.round(s.rx + r * Math.cos(ang));
                int z = (int)Math.round(s.rz + r * Math.sin(ang));
                if (this.dry(x, z) && !this.nearRoad(x, z, 15) && !this.inBox(x, z, 8)) {
                    int lo = Integer.MAX_VALUE;
                    int hi = Integer.MIN_VALUE;

                    for (int ox = -8; ox <= 8; ox += 4) {
                        for (int oz = -8; oz <= 8; oz += 4) {
                            if (Math.abs(ox) <= 4 && Math.abs(oz) <= 4 || ox * ox + oz * oz <= 64) {
                                int g = this.ground(x + ox, z + oz);
                                lo = Math.min(lo, g);
                                hi = Math.max(hi, g);
                            }
                        }
                    }

                    if (hi - lo <= tol) {
                        double score = r * 0.5 + (hi - lo) * 4 + Math.max(0, lo - this.ground(s.rx, s.rz) + 12) * 0.8;
                        if (score < bs) {
                            bs = score;
                            best = new int[]{x, z};
                        }
                    }
                }
            }

            if (best != null && r >= 26) {
                break;
            }
        }

        return best;
    }

    private boolean dry(int x, int z) {
        for (int ox = -4; ox <= 4; ox += 4) {
            for (int oz = -4; oz <= 4; oz += 4) {
                if (this.terrain.depth(x + ox, z + oz) > 0) {
                    return false;
                }
            }
        }

        return true;
    }

    private boolean nearRoad(int x, int z, int margin) {
        for (MetroPlanner.Road r : this.roads) {
            double lim = r.width() / 2.0 + margin;
            double lim2 = lim * lim;

            for (int i = 0; i < r.xs().length; i++) {
                double dx = r.xs()[i] - x;
                double dz = r.zs()[i] - z;
                if (dx * dx + dz * dz < lim2) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean inBox(int x, int z, int margin) {
        for (int[] b : this.boxes) {
            if (x >= b[0] - margin && x <= b[2] + margin && z >= b[1] - margin && z <= b[3] + margin) {
                return true;
            }
        }

        return false;
    }

    private void orient(List<MetroPlanner.Site> s) {
        int n = s.size();

        for (int i = 0; i < n; i++) {
            MetroPlanner.Site a = s.get(Math.floorMod(i - 1, n));
            MetroPlanner.Site c = s.get(i);
            MetroPlanner.Site b = s.get((i + 1) % n);
            double tx = b.ex - a.ex;
            double tz = b.ez - a.ez;
            if (Math.abs(tx) >= Math.abs(tz)) {
                c.dx = tx >= 0.0 ? 1 : -1;
                c.dz = 0;
            } else {
                c.dx = 0;
                c.dz = tz >= 0.0 ? 1 : -1;
            }

            double off = 14 + c.rise + 2;
            double best = Double.MAX_VALUE;

            for (int side : new int[]{1, -1}) {
                double px = c.ex + c.dz * off * side;
                double pz = c.ez - c.dx * off * side;
                // Ступени выхода идут от павильона наружу (в сторону от тоннеля) до 24 блоков. Если с этой стороны
                // дорога или чужая площадка — выход ставим на другую сторону: иначе дорога и метро «берегут» друг
                // друга, и на стыке не строит никто — ступени висят без опоры.
                double d = segDist(px, pz, a.ex, a.ez, b.ex, b.ez) + 1000.0 * this.exitClash(c, side);
                if (d < best) {
                    best = d;
                    c.side = side;
                    c.px = (int)Math.round(px);
                    c.pz = (int)Math.round(pz);
                }
            }
        }
    }

    /** Сколько точек будущих ступеней выхода (с площадкой у двери) задевают дорогу или чужую площадку. */
    private int exitClash(MetroPlanner.Site c, int side) {
        double ox = -c.dz * side;
        double oz = c.dx * side;
        int n = 0;
        for (int w = 2; w <= 26; w += 2) {
            for (int j = -2; j <= 2; j += 2) {
                int x = (int)Math.round(c.ex + ox * w + c.dx * j);
                int z = (int)Math.round(c.ez + oz * w + c.dz * j);
                if (this.nearRoad(x, z, 3) || this.inBox(x, z, 2)) {
                    n++;
                }
            }
        }

        return n;
    }

    private static double segDist(double px, double pz, double ax, double az, double bx, double bz) {
        double vx = bx - ax;
        double vz = bz - az;
        double l2 = vx * vx + vz * vz;
        double t = l2 < 1.0E-9 ? 0.0 : Math.max(0.0, Math.min(1.0, ((px - ax) * vx + (pz - az) * vz) / l2));
        return Math.hypot(ax + vx * t - px, az + vz * t - pz);
    }

    private double[][] centerline(List<MetroPlanner.Site> s) {
        List<double[]> pts = new ArrayList<>();
        int n = s.size();

        for (int i = 0; i < n; i++) {
            MetroPlanner.Site a = s.get(i);
            MetroPlanner.Site b = s.get((i + 1) % n);
            double ax0 = a.px - a.dx * 34;
            double az0 = a.pz - a.dz * 34;
            double ax1 = a.px + a.dx * 34;
            double az1 = a.pz + a.dz * 34;

            for (int k = 0; k < 68; k++) {
                double f = k / 68.0;
                pts.add(new double[]{ax0 + (ax1 - ax0) * f, az0 + (az1 - az0) * f});
            }

            double bx0 = b.px - b.dx * 34;
            double bz0 = b.pz - b.dz * 34;
            double gap = Math.hypot(bx0 - ax1, bz0 - az1);
            double r = Math.max(50.0, Math.min(170.0, gap / 2.4));
            List<double[]> d = Dubins.path(ax1, az1, Math.atan2(a.dz, a.dx), bx0, bz0, Math.atan2(b.dz, b.dx), r, 1.0);
            if (d == null) {
                this.failure = "не удалось провести тоннель " + a.name + " → " + b.name;
                return null;
            }

            for (int k = 0; k < d.size() - 1; k++) {
                pts.add(d.get(k));
            }
        }

        int m = pts.size();
        double[] cum = new double[m + 1];

        for (int i = 0; i < m; i++) {
            double[] p = pts.get(i);
            double[] q = pts.get((i + 1) % m);
            cum[i + 1] = cum[i] + Math.hypot(q[0] - p[0], q[1] - p[1]);
        }

        double total = cum[m];
        int count = (int)Math.round(total);
        double step = total / count;
        double[] xs = new double[count];
        double[] zs = new double[count];
        int seg = 0;

        for (int k = 0; k < count; k++) {
            double t = k * step;

            while (seg < m - 1 && cum[seg + 1] <= t) {
                seg++;
            }

            double[] p = pts.get(seg);
            double[] q = pts.get((seg + 1) % m);
            double l = cum[seg + 1] - cum[seg];
            double f = l < 1.0E-9 ? 0.0 : (t - cum[seg]) / l;
            xs[k] = p[0] + (q[0] - p[0]) * f;
            zs[k] = p[1] + (q[1] - p[1]) * f;
        }

        return new double[][]{xs, zs};
    }

    private static int nearest(double[][] axis, double x, double z) {
        int best = 0;
        double bd = Double.MAX_VALUE;

        for (int i = 0; i < axis[0].length; i++) {
            double d = (axis[0][i] - x) * (axis[0][i] - x) + (axis[1][i] - z) * (axis[1][i] - z);
            if (d < bd) {
                bd = d;
                best = i;
            }
        }

        return best;
    }

    private double[] profile(List<MetroPlanner.Site> sites, double[][] axis) {
        double[] xs = axis[0];
        double[] zs = axis[1];
        int n = xs.length;
        int[] qx = new int[n * 3];
        int[] qz = new int[n * 3];
        int q = 0;

        for (int k = 0; k < n; k += 2) {
            double[] d = dir(xs, zs, k);

            for (int v = -7; v <= 7; v += 7) {
                qx[q] = (int)Math.floor(xs[k] - d[1] * v);
                qz[q] = (int)Math.floor(zs[k] + d[0] * v);
                q++;
            }
        }

        this.terrain.prefetch(qx, qz, q);
        double[] cap = new double[n];

        for (int k = 0; k < n; k += 2) {
            double[] d = dir(xs, zs, k);
            int g = Integer.MAX_VALUE;

            for (int v = -7; v <= 7; v += 7) {
                g = Math.min(g, this.ground((int)Math.floor(xs[k] - d[1] * v), (int)Math.floor(zs[k] + d[0] * v)));
            }

            cap[k] = g - 11;
        }

        for (int k = 1; k < n; k += 2) {
            cap[k] = Math.min(cap[k - 1], cap[(k + 1) % n]);
        }

        int[] at = new int[sites.size()];

        for (int i = 0; i < sites.size(); i++) {
            MetroPlanner.Site s = sites.get(i);
            at[i] = nearest(axis, s.px, s.pz);
            int g = Integer.MAX_VALUE;

            for (int u = -28; u <= 28; u += 4) {
                for (int v = -12; v <= 12; v += 4) {
                    g = Math.min(g, this.ground(s.px + s.dx * u - s.dz * v, s.pz + s.dz * u + s.dx * v));
                }
            }

            double c = g - 14;

            for (int k = -34; k <= 34; k++) {
                c = Math.min(c, cap[Math.floorMod(at[i] + k, n)]);
            }

            for (int k = -34; k <= 34; k++) {
                cap[Math.floorMod(at[i] + k, n)] = c;
            }
        }

        double[] y = new double[n];

        for (int k = 0; k < n; k++) {
            y[k] = Math.max(6.0, cap[k]);
        }

        flatten(y, at);
        slopes(y);
        double[] sm = new double[n];
        int w = 20;
        double acc = 0.0;

        for (int k = -w; k <= w; k++) {
            acc += y[Math.floorMod(k, n)];
        }

        for (int k = 0; k < n; k++) {
            sm[k] = acc / (2 * w + 1);
            acc += y[Math.floorMod(k + w + 1, n)] - y[Math.floorMod(k - w, n)];
        }

        for (int k = 0; k < n; k++) {
            y[k] = Math.min(y[k], sm[k]);
        }

        for (int it = 0; it < 6; it++) {
            flatten(y, at);
            slopes(y);
        }

        flatten(y, at);
        slopes(y);

        for (int i = 0; i < sites.size(); i++) {
            sites.get(i).y0 = (int)Math.floor(y[at[i]]);
        }

        return y;
    }

    private static void flatten(double[] y, int[] at) {
        int n = y.length;

        for (int a : at) {
            double lo = Double.MAX_VALUE;

            for (int k = -34; k <= 34; k++) {
                lo = Math.min(lo, y[Math.floorMod(a + k, n)]);
            }

            lo = Math.floor(lo);

            for (int k = -34; k <= 34; k++) {
                y[Math.floorMod(a + k, n)] = lo;
            }
        }
    }

    private static void slopes(double[] y) {
        int n = y.length;

        for (int lap = 0; lap < 3; lap++) {
            for (int k = 0; k < n; k++) {
                y[k] = Math.min(y[k], y[Math.floorMod(k - 1, n)] + 0.035);
            }

            for (int k = n - 1; k >= 0; k--) {
                y[k] = Math.min(y[k], y[(k + 1) % n] + 0.035);
            }
        }
    }

    private static double[] dir(double[] xs, double[] zs, int k) {
        int n = xs.length;
        int a = Math.floorMod(k - 1, n);
        int b = (k + 1) % n;
        double dx = xs[b] - xs[a];
        double dz = zs[b] - zs[a];
        double l = Math.hypot(dx, dz);
        return l < 1.0E-9 ? new double[]{0.0, 1.0} : new double[]{dx / l, dz / l};
    }

    public record Place(int node, int type, String name, int x, int z, int fx, int fz) {
    }

    public record Road(float[] xs, float[] zs, int width) {
    }

    private static final class Site {
        MetroPlanner.Place place;
        String name;
        int rx;
        int rz;
        int ex;
        int ez;
        int dx;
        int dz;
        int side;
        int px;
        int pz;
        int y0;
        int rise = 12;
    }
}

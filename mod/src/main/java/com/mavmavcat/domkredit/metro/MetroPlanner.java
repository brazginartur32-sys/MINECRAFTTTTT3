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
            double[][] axis = null;
            double[] ys = null;

            while (true) {
                order(sites);
                double[][] best = this.lay(sites);
                if (best != null) {
                    axis = best;
                    ys = this.lastProfile;
                    break;
                }

                // Кольцо без пересечений с этой станцией не складывается: её обходим. Лучше без одной станции,
                // чем с тоннелем поперёк чужой платформы.
                if (sites.size() <= 3) {
                    this.failure = "не удалось провести кольцо метро без пересечений";
                    return;
                }

                MetroPlanner.Site out = this.worst == null ? sites.get(sites.size() - 1) : this.worst;
                sites.remove(out);
                this.log.append("без станции «").append(out.name).append("»; ");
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
                .append(this.passes < 0 ? ", глубины не сошлись" : ", глубины сошлись за " + this.passes)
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

    /** Клетки дорог с обочиной → самый низкий верх полотна в них. */
    private it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap decks;

    /** Земля или дорога, если она в выемке: тоннель и зал должны пройти и под ней, с подушкой под полотном. */
    private int cover(int x, int z) {
        return Math.min(this.ground(x, z), this.deck(x, z) - 1);
    }

    private int deck(int x, int z) {
        if (this.decks == null) {
            this.decks = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
            this.decks.defaultReturnValue(100000);
            for (MetroPlanner.Road r : this.roads) {
                int w = r.width() / 2 + 2;
                for (int i = 0; i < r.xs().length; i++) {
                    int cx = (int)Math.floor(r.xs()[i]);
                    int cz = (int)Math.floor(r.zs()[i]);
                    int y = (int)Math.floor(r.tops()[i]);
                    for (int dx = -w; dx <= w; dx++) {
                        for (int dz = -w; dz <= w; dz++) {
                            long k = (long)(cx + dx) << 32 | cz + dz & 4294967295L;
                            if (y < this.decks.get(k)) {
                                this.decks.put(k, y);
                            }
                        }
                    }
                }
            }
        }

        return this.decks.get((long)x << 32 | z & 4294967295L);
    }

    /** Сколько клеток лестницы (зал → павильон) упираются в дорогу над ней: на склоне дорога бывает ниже павильона. */
    private int stairClash(MetroLayout.Pose c, int rise) {
        int off = 14 + rise + 2;
        int g = this.ground(c.ex, c.ez);
        int n = 0;
        for (int io = 13; io <= 8 + rise; io++) {
            for (int j = -3; j <= 3; j += 3) {
                int x = c.ex + c.dz * c.side * (off - io) + c.dx * j;
                int z = c.ez - c.dx * c.side * (off - io) + c.dz * j;
                if (this.deck(x, z) - 3 < g - 8 + io - rise) {
                    n++;
                }
            }
        }

        return n;
    }

    private double[] lastProfile;
    private int passes;
    private MetroPlanner.Site worst;

    /**
     * Кольцо через эти станции: раскладка без пересечений + профиль. Глубина станции зависит от рельефа, а место зала —
     * от глубины (лестница длиннее), поэтому считаем по кругу, пока глубины не сойдутся. null — чисто не вышло.
     */
    private double[][] lay(List<MetroPlanner.Site> sites) {
        this.worst = null;
        int n = sites.size();
        for (MetroPlanner.Site s : sites) {
            if (s.entries == null) {
                s.entries = this.entrances(s);
            }

            s.picked = null;
        }

        double[][] axis = null;
        for (int pass = 0; pass < 14; pass++) {
            List<MetroLayout.Pose[]> poses = new ArrayList<>();
            int[] start = new int[n];
            for (int i = 0; i < n; i++) {
                MetroPlanner.Site s = sites.get(i);
                MetroLayout.Pose[] p = this.poses(s, sites.get(Math.floorMod(i - 1, n)), sites.get((i + 1) % n));
                poses.add(p);
                for (int k = 0; k < p.length; k++) {
                    MetroLayout.Pose a = p[k];
                    MetroLayout.Pose b = s.picked;
                    if (b != null ? a.entry == b.entry && a.dx == b.dx && a.dz == b.dz && a.side == b.side : a.cost < p[start[i]].cost) {
                        start[i] = k;
                    }
                }
            }

            MetroLayout lay = new MetroLayout(poses, start);
            int bad = lay.solve();
            if (bad > 0) {
                int top = -1;
                for (int i = 0; i < n; i++) {
                    // первую станцию (Кредитоград) не выкидываем
                    int t = lay.trouble(i);
                    if (sites.get(i).place.type() != 0 && t > top) {
                        top = t;
                        this.worst = sites.get(i);
                    }
                }

                return null;
            }

            for (int i = 0; i < n; i++) {
                MetroPlanner.Site s = sites.get(i);
                MetroLayout.Pose p = lay.pose(i);
                s.picked = p;
                s.ex = p.ex;
                s.ez = p.ez;
                s.dx = p.dx;
                s.dz = p.dz;
                s.side = p.side;
                s.px = p.px;
                s.pz = p.pz;
            }

            // На холмах глубина и место зала гоняли друг друга по кругу, счёт не сходился, и павильон съезжал со своего
            // места на полтора десятка блоков — вплотную к дороге. С четвёртого прохода лестница только удлиняется,
            // а зал опускается ровно под неё: так расчёт сходится всегда.
            for (MetroPlanner.Site s : sites) {
                s.hold = pass < 3 ? Integer.MAX_VALUE : this.ground(s.ex, s.ez) - 6 - s.rise;
            }

            axis = this.centerline(sites, lay.legs);
            this.lastProfile = this.profile(sites, axis);
            boolean same = true;
            for (MetroPlanner.Site s : sites) {
                int was = s.rise;
                s.rise = Math.max(4, Math.min(110, this.ground(s.ex, s.ez) - (s.y0 + 6)));
                same &= was == s.rise;
                if (System.getProperty("dkm.audit") != null && was != s.rise && pass >= 2) {
                    DomKredit.LOGGER.info("AUDIT метро проход {}: «{}» вход {},{} сторона {} {},{} земля {} пол {} лестница {} → {} (не выше {})", pass, s.name, s.ex, s.ez, s.side, s.dx, s.dz, this.ground(s.ex, s.ez), s.y0, was, s.rise, s.hold);
                }
            }

            this.passes = same ? pass + 1 : -1;
            if (same) {
                break;
            }
        }

        // лестница обязана выйти ровно на землю: зал уже стоит, высоту подгоняем под место павильона
        for (MetroPlanner.Site s : sites) {
            for (int it = 0; it < 3; it++) {
                double off = 14 + s.rise + 2;
                int gx = (int)Math.floor(s.px - s.dz * off * s.side);
                int gz = (int)Math.floor(s.pz + s.dx * off * s.side);
                s.rise = Math.max(4, Math.min(110, this.ground(gx, gz) - (s.y0 + 6)));
            }
        }

        return axis;
    }

    /** До четырёх мест под вход, по возможности с разных сторон от места. */
    private List<int[]> entrances(MetroPlanner.Site s) {
        int[] radii = s.place.type() == 0 ? new int[]{30, 34, 38, 44, 50, 56} : new int[]{20, 24, 28, 32, 37, 42, 48, 54};
        List<int[]> out = new ArrayList<>();
        List<double[]> all = this.entrance(s, radii, 4);
        if (all.isEmpty()) {
            // Рядом ровного места нет (деревня, обрыв, вода): ищем дальше и чуть менее ровное,
            // но всё так же не у построек и не у дороги.
            all = this.entrance(s, new int[]{60, 66, 72, 80, 88, 96, 104}, 6);
        }

        // Одни склоны вокруг: лучше павильон на откосе или подальше, чем наугад — раньше он вставал вплотную к дороге,
        // и лестница обрывала ей полотно.
        int[] wide = new int[]{28, 36, 44, 52, 60, 70, 80, 92, 104};
        for (int tol = 9; tol <= 18 && all.isEmpty(); tol += 3) {
            all = this.entrance(s, wide, tol);
            if (all.isEmpty()) {
                all = this.entrance(s, new int[]{116, 130, 145, 160, 180, 200}, tol);
            }
        }

        all.sort((a, b) -> Double.compare(a[2], b[2]));
        for (double[] c : all) {
            boolean far = true;
            for (int[] o : out) {
                far &= Math.hypot(o[0] - c[0], o[1] - c[1]) >= 24.0;
            }

            if (far) {
                out.add(new int[]{(int)c[0], (int)c[1], (int)Math.round(c[2] * 4.0)});
                if (out.size() >= 4) {
                    break;
                }
            }
        }

        if (out.isEmpty()) {
            out.add(new int[]{s.rx + 24, s.rz, 0});
        }

        return out;
    }

    private MetroLayout.Pose[] poses(MetroPlanner.Site s, MetroPlanner.Site prev, MetroPlanner.Site next) {
        List<MetroLayout.Pose> out = new ArrayList<>();
        double tx = next.rx - prev.rx;
        double tz = next.rz - prev.rz;
        double tl = Math.max(1.0, Math.hypot(tx, tz));
        int off = 14 + s.rise + 2;
        for (int e = 0; e < s.entries.size(); e++) {
            int[] at = s.entries.get(e);
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                for (int side : new int[]{1, -1}) {
                    MetroLayout.Pose p = new MetroLayout.Pose();
                    p.entry = e;
                    p.ex = at[0];
                    p.ez = at[1];
                    p.dx = d[0];
                    p.dz = d[1];
                    p.side = side;
                    p.px = p.ex + p.dz * off * side;
                    p.pz = p.ez - p.dx * off * side;
                    // Ступени выхода идут от павильона наружу (в сторону от тоннеля) до 24 блоков. Если с этой стороны
                    // дорога или чужая площадка — выход ставим на другую сторону: иначе дорога и метро «берегут» друг
                    // друга, и на стыке не строит никто — ступени висят без опоры.
                    p.cost = 400.0 * (this.exitClash(p) + this.stairClash(p, s.rise)) + (at[2] - s.entries.get(0)[2]) + 60.0 * (1.0 - (d[0] * tx + d[1] * tz) / tl);
                    out.add(p);
                }
            }
        }

        return out.toArray(new MetroLayout.Pose[0]);
    }

    /** Подходящие места под павильон: x, z, оценка (меньше — лучше). */
    private List<double[]> entrance(MetroPlanner.Site s, int[] radii, int tol) {
        List<double[]> found = new ArrayList<>();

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
                        found.add(new double[]{x, z, score});
                    }
                }
            }
        }

        return found;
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

    /** Сколько точек будущих ступеней выхода (с площадкой у двери) задевают дорогу или чужую площадку. */
    private int exitClash(MetroLayout.Pose c) {
        double ox = -c.dz * c.side;
        double oz = c.dx * c.side;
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

    private double[][] centerline(List<MetroPlanner.Site> s, MetroLayout.Leg[] legs) {
        List<double[]> pts = new ArrayList<>();
        int n = s.size();

        for (int i = 0; i < n; i++) {
            MetroPlanner.Site a = s.get(i);
            double ax0 = a.px - a.dx * 34;
            double az0 = a.pz - a.dz * 34;
            double ax1 = a.px + a.dx * 34;
            double az1 = a.pz + a.dz * 34;

            for (int k = 0; k < 68; k++) {
                double f = k / 68.0;
                pts.add(new double[]{ax0 + (ax1 - ax0) * f, az0 + (az1 - az0) * f});
            }

            List<double[]> d = legs[i].path;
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

            for (int v = -8; v <= 8; v += 2) {
                g = Math.min(g, this.deck((int)Math.floor(xs[k] - d[1] * v), (int)Math.floor(zs[k] + d[0] * v)) - 1);
            }

            cap[k] = g - 11;

            // карьер — яма на 8 блоков: тоннель под ним проходит глубже
            for (MetroPlanner.Place p : this.places) {
                if (p.type() == 5 && Math.hypot(p.fx() - xs[k], p.fz() - zs[k]) < 20.0) {
                    cap[k] -= 10.0;
                }
            }
        }

        for (int k = 1; k < n; k += 2) {
            cap[k] = Math.min(cap[k - 1], cap[(k + 1) % n]);
        }

        int[] at = new int[sites.size()];
        int[] lim = new int[sites.size()];

        for (int i = 0; i < sites.size(); i++) {
            MetroPlanner.Site s = sites.get(i);
            at[i] = nearest(axis, s.px, s.pz);
            lim[i] = s.hold;
            int g = Integer.MAX_VALUE;

            for (int u = -28; u <= 28; u += 4) {
                for (int v = -12; v <= 12; v += 4) {
                    g = Math.min(g, this.cover(s.px + s.dx * u - s.dz * v, s.pz + s.dz * u + s.dx * v));
                }
            }

            // сглаживание ниже отнимает доли блока, а пол зала целый: без запаса зал каждый проход опускался ещё на блок
            double c = Math.min(g - 14, s.hold + 1.0);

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

        flatten(y, at, null);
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
            flatten(y, at, lim);
            slopes(y);
        }

        flatten(y, at, lim);
        slopes(y);

        for (int i = 0; i < sites.size(); i++) {
            sites.get(i).y0 = (int)Math.floor(y[at[i]]);
        }

        return y;
    }

    private static void flatten(double[] y, int[] at, int[] lim) {
        int n = y.length;

        for (int i = 0; i < at.length; i++) {
            int a = at[i];
            double lo = lim == null ? Double.MAX_VALUE : lim[i];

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

    /** tops — верх полотна в каждой точке: в выемке дорога на несколько блоков ниже рельефа. */
    public record Road(float[] xs, float[] zs, float[] tops, int width) {
    }

    private static final class Site {
        MetroPlanner.Place place;
        String name;
        int rx;
        int rz;
        /** Выше этого зал поднимать нельзя: лестница такой длины уже выбрана. */
        int hold = Integer.MAX_VALUE;
        int ex;
        int ez;
        int dx;
        int dz;
        int side;
        int px;
        int pz;
        int y0;
        int rise = 12;
        List<int[]> entries;
        MetroLayout.Pose picked;
    }
}

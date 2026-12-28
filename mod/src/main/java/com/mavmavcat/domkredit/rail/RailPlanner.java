package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.TreeTidy;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadTerrain;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;

public final class RailPlanner {
    public static final int TERMINAL_IN = 50;
    static final int PLATEAU = 70;
    static final double GRADE = 0.012;

    private RailPlanner() {
    }

    public static RailPlanner.Result plan(ServerLevel level, RailConfig c) {
        return plan(level, c, RoadNet.get(level.getServer()));
    }

    /** Можно вызывать из фонового потока: сеть дорог передаётся готовой, мир только читается через шум рельефа. */
    public static RailPlanner.Result plan(ServerLevel level, RailConfig c, RoadNet roads) {
        RoadTerrain terrain = new RoadTerrain(level);
        double[] at = anchor(level, roads, c);
        if (at == null) {
            return new RailPlanner.Result(null, "нет города: сеть дорог ещё не готова");
        }

        // Деревни и постройки мира: у города они уже известны сети дорог, вдоль линии ищем отдельно.
        List<int[]> zones = new ArrayList<>(roads.zones);
        if (c.angle < 0.0 && !c.fixedStart) {
            zones.addAll(lineZones(level, at, c));
        }

        // То, что уже построил сам мод, тоже не задеваем: павильоны метро со ступенями, площадки мест, Кредитоград.
        // Эти коробки — только для выбора линии (в охрану стройки не идут, иначе дороги к местам не построятся).
        List<int[]> avoid = new ArrayList<>(zones);
        avoid.addAll(builtAvoid(roads));
        double angle = c.angle;
        double lat = 0.0;
        if (c.angle < 0.0) {
            double[] pick = chooseAngle(terrain, roads, at, c, avoid);
            angle = pick[0];
            lat = pick[1];
        }

        double yaw = Math.toRadians(angle);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        // Линия может быть сдвинута вбок от станции метро, чтобы обойти деревню (направление — только по сторонам света:
        // вокзал и Штайнбург строятся по сетке).
        at = new double[]{at[0] - fz * lat, at[1] + fx * lat};
        double off = c.fixedStart ? 0.0 : 60.0;
        if (!c.fixedStart) {
            LongOpenHashSet roadCells = roadCells(roads, at);
            boolean found = false;

            // Из свободных мест — самое ровное: вокзал не вырубают в горе и не ставят на столб.
            double bestRelief = Double.MAX_VALUE;
            for (double o : OFFS) {
                if (!metroClash(terrain, at, yaw, o) && !roadClash(roadCells, at, yaw, o) && !zoneClash(avoid, at, yaw, o)) {
                    double relief = stationRelief(terrain, at, yaw, o) + Math.abs(o - 60.0) * 0.15;
                    if (relief < bestRelief - 1.0) {
                        bestRelief = relief;
                        off = o;
                        found = true;
                    }
                }
            }

            if (!found) {
                // Главное — не сносить деревню: если идеального места нет, берём то, где вокзал меньше всего задевает дороги.
                int least = Integer.MAX_VALUE;
                for (double o : OFFS) {
                    if (!zoneClash(avoid, at, yaw, o)) {
                        int hit = roadCount(roadCells, at, yaw, o) + (metroClash(terrain, at, yaw, o) ? 1000 : 0);
                        if (hit < least) {
                            least = hit;
                            off = o;
                        }
                    }
                }
            }
        }

        double sx = at[0] + fx * off;
        double sz = at[1] + fz * off;
        double x0 = sx - fx * 50.0;
        double z0 = sz - fz * 50.0;
        int len = Math.max(1200, c.length);
        double[][] xz = axis(x0, z0, yaw, len, curves(c));
        double[] y = profile(terrain, xz, len, c);
        List<RailRoute.Stop> stops = new ArrayList<>();
        stops.add(new RailRoute.Stop(c.homeStation, 50.0, 0));
        stops.add(new RailRoute.Stop(c.platform1, c.stop1, 1));
        stops.add(new RailRoute.Stop(c.platform2, c.stop2, 1));
        stops.add(new RailRoute.Stop(c.borderStation, c.border, 2));
        stops.add(new RailRoute.Stop(c.foreignStation, len - 50, 0));
        RailRoute r = new RailRoute(
            xz[0],
            xz[1],
            y,
            stops.toArray(RailRoute.Stop[]::new),
            c.river,
            c.riverWidth,
            c.forestFrom,
            c.forestTo,
            c.gorge,
            c.gorgeWidth,
            c.tunnelFrom,
            c.tunnelTo,
            c.corridor
        );
        List<int[]> near = new ArrayList<>();
        for (int[] z : zones) {
            boolean known = false;
            for (int[] q : roads.zones) {
                if (java.util.Arrays.equals(q, z)) {
                    known = true;
                    break;
                }
            }

            if (!known) {
                near.add(z);
            }
        }

        return new RailPlanner.Result(r.quantized(), "", near);
    }

    /** Вид коробки «постройка мода» (метро, площадка места): весит как деревня, но коробка уже с запасом. */
    static final int PLACE = 3;

    /** Наземные части метро (павильон, площадка, ступени) и площадки мест — коробки «как у деревни» (PLACE). */
    static List<int[]> builtAvoid(RoadNet roads) {
        List<int[]> out = new ArrayList<>();
        for (int[] b : metroBoxes()) {
            out.add(new int[]{b[0], b[1], b[2], b[3], PLACE, 0, 0});
        }

        for (RoadNet.Node n : roads.nodes) {
            if (n.type >= 2 && n.type <= 6) {
                int[] b = com.mavmavcat.domkredit.road.RoadPlaces.bounds(roads, n);
                if (b != null) {
                    out.add(new int[]{b[0], b[1], b[2], b[3], PLACE, 0, 0});
                }
            }
        }

        return out;
    }

    /** Наземные части станций метро: павильон, площадка у двери, ступени до земли (x0, z0, x1, z1). */
    public static List<int[]> metroBoxes() {
        return metroBoxes(false);
    }

    /** upper — только то, что у самой поверхности: над глубокой частью лестницы ездить можно. */
    public static List<int[]> metroBoxes(boolean upper) {
        List<int[]> out = new ArrayList<>();
        MetroLine m = MetroService.line();
        if (m != null) {
            for (MetroLine.Station st : m.stations) {
                int t = 13 + st.rise;
                int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
                for (int io : new int[]{upper ? Math.max(14, t - 16) : 14, t + 36}) {
                    for (int j : new int[]{-6, 6}) {
                        int x = st.bx(j, st.mirror(io));
                        int z = st.bz(j, st.mirror(io));
                        x0 = Math.min(x0, x);
                        z0 = Math.min(z0, z);
                        x1 = Math.max(x1, x);
                        z1 = Math.max(z1, z);
                    }
                }

                out.add(new int[]{x0, z0, x1, z1});
            }
        }

        return out;
    }

    /** Вокзал (площадка вдоль пути и здание сбоку) задевает деревню или постройку мира. */
    static boolean zoneClash(List<int[]> zones, double[] at, double yaw, double off) {
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double rx = -fz;
        double rz = fx;
        double cx = at[0] + fx * off;
        double cz = at[1] + fz * off;

        for (int a = -64; a <= 56; a += 4) {
            for (int v = -24; v <= 44; v += 4) {
                int x = (int)Math.floor(cx + fx * a + rx * v);
                int z = (int)Math.floor(cz + fz * a + rz * v);
                if (com.mavmavcat.domkredit.road.Zones.near(zones, x, z, 10) != null) {
                    return true;
                }
            }
        }

        return false;
    }

    static final int DIRS = 4;
    private static final double[] OFFS = {60.0, 80.0, 100.0, 120.0, 140.0, 160.0, 40.0, 180.0, 200.0, 220.0, 250.0, 280.0};

    /**
     * Насколько неровно место: средний перепад сверх 4 блоков от высоты самой линии. Вокзал с площадью — по сторонам
     * от путей (a — вдоль, v — вбок), город другой страны — так же, только больше.
     */
    static double relief(RoadTerrain terrain, double[] at, double yaw, double off, int a0, int a1, int v0, int v1, int step) {
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        List<int[]> p = new ArrayList<>();
        for (int a = a0; a <= a1; a += step) {
            for (int v = v0; v <= v1; v += step) {
                p.add(new int[]{(int)Math.floor(at[0] + fx * (off + a) - fz * v), (int)Math.floor(at[1] + fz * (off + a) + fx * v), Math.abs(v) <= step ? 1 : 0});
            }
        }

        int n = p.size();
        int[] xs = new int[n];
        int[] zs = new int[n];
        for (int i = 0; i < n; i++) {
            xs[i] = p.get(i)[0];
            zs[i] = p.get(i)[1];
        }

        terrain.prefetch(xs, zs, n);
        double level = 0.0;
        int c = 0;
        for (int i = 0; i < n; i++) {
            if (p.get(i)[2] == 1) {
                level += terrain.surface(xs[i], zs[i]);
                c++;
            }
        }

        level /= Math.max(1, c);
        double sum = 0.0;
        for (int i = 0; i < n; i++) {
            sum += Math.max(0.0, Math.abs(terrain.surface(xs[i], zs[i]) - level) - 4.0) + Math.min(12, terrain.depth(xs[i], zs[i])) * 0.5;
        }

        return sum / n;
    }

    static double stationRelief(RoadTerrain terrain, double[] at, double yaw, double off) {
        return relief(terrain, at, yaw, off, -60, 60, -24, 72, 12);
    }

    /** Постройки мира вдоль всех возможных направлений линии (поиск только рядом с осями). */
    static List<int[]> lineZones(ServerLevel level, double[] at, RailConfig c) {
        LongOpenHashSet chunks = new LongOpenHashSet();
        int len = Math.max(1200, c.length) + 80;

        for (int a = 0; a < DIRS; a++) {
            double[][] ax = axis(at[0], at[1], Math.toRadians(a * 360.0 / DIRS), len, curves(c));
            // Покрываем и сдвиги линии вбок (LATS): ±160 блоков = ±10 чанков.
            for (int k = 0; k <= len; k += 16) {
                int cx = (int)Math.floor(ax[0][k]) >> 4;
                int cz = (int)Math.floor(ax[1][k]) >> 4;
                int rr = k >= len - 400 ? 36 : 19;
                for (int dx = -rr; dx <= rr; dx++) {
                    for (int dz = -rr; dz <= rr; dz++) {
                        chunks.add(net.minecraft.world.level.ChunkPos.asLong(cx + dx, cz + dz));
                    }
                }
            }
        }

        return com.mavmavcat.domkredit.road.Zones.find(level, (int)at[0], (int)at[1], len + 200, p -> chunks.contains(p.toLong()));
    }

    /** Постройки мира там, где на конечной вырастет Штайнбург (с запасом в обе стороны от пути). */
    static double cityPenalty(List<int[]> zones, double[][] ax, int at) {
        int k = Math.max(1, Math.min(ax[0].length - 2, at));
        double fx = ax[0][k + 1] - ax[0][k - 1];
        double fz = ax[1][k + 1] - ax[1][k - 1];
        double l = Math.hypot(fx, fz);
        fx /= l;
        fz /= l;
        java.util.Set<int[]> hit = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (int a = -152; a <= 152; a += 16) {
            for (int w = -344; w <= 344; w += 16) {
                int x = (int)Math.floor(ax[0][k] + fx * a - fz * w);
                int z = (int)Math.floor(ax[1][k] + fz * a + fx * w);
                int[] zz = com.mavmavcat.domkredit.road.Zones.near(zones, x, z, 8);
                if (zz != null) {
                    hit.add(zz);
                }
            }
        }

        return weigh(hit) * 0.5;
    }

    /** Деревня — 3000, храм/аванпост/хижина — 800, руины портала и т.п. — 300. */
    static double weigh(java.util.Set<int[]> hit) {
        double w = 0.0;
        for (int[] z : hit) {
            w += z[4] == com.mavmavcat.domkredit.road.Zones.VILLAGE || z[4] == PLACE ? 3000.0 : (z[4] == com.mavmavcat.domkredit.road.Zones.SOFT ? 300.0 : 800.0);
        }

        return w;
    }

    /** Клетки 8×8 у дорог (полотно с откосами и полосой отвода линии). */
    static LongOpenHashSet roadGrid(RoadNet roads) {
        LongOpenHashSet g = new LongOpenHashSet();
        for (RoadNet.Edge e : roads.edges) {
            for (int i = 0; i < e.n(); i += 2) {
                int cx = Math.floorDiv((int)Math.floor(e.xs[i]), 8);
                int cz = Math.floorDiv((int)Math.floor(e.zs[i]), 8);
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        g.add(net.minecraft.world.level.ChunkPos.asLong(cx + dx, cz + dz));
                    }
                }
            }
        }

        return g;
    }

    /**
     * Сколько точек оси (через 4 блока) идут ВДОЛЬ дорог: пересечь дорогу — нормально (это переезд, ~10 точек),
     * а длинный участок рядом с дорогой (больше 48 блоков подряд) — плохо, считаем только этот избыток.
     */
    static int roadHits(LongOpenHashSet grid, double[][] ax, int len) {
        int n = 0;
        int run = 0;
        for (int k = 0; k <= len; k += 4) {
            if (grid.contains(net.minecraft.world.level.ChunkPos.asLong(Math.floorDiv((int)Math.floor(ax[0][k]), 8), Math.floorDiv((int)Math.floor(ax[1][k]), 8)))) {
                run++;
                if (run > 12) {
                    n++;
                }
            } else {
                run = 0;
            }
        }

        return n;
    }

    /** Сколько разных построек мира задевает полоса отвода линии в этом направлении. */
    static double zonePenalty(List<int[]> zones, double[][] ax, int len, int margin) {
        return zonePenalty(zones, ax, len, margin, null, 0);
    }

    /**
     * То же, плюс автотрасса до КПП: она идёт сбоку от путей (в {@link RailRoad#V} блоках), поэтому постройки
     * проверяем и вдоль неё — иначе рельсы проходят мимо кемпинга или озера, а трасса — прямо через площадку.
     */
    static double zonePenalty(List<int[]> zones, double[][] ax, int len, int margin, double[][] hw, int hwMargin) {
        java.util.Set<int[]> hit = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (int k = 0; k <= len; k += 4) {
            int[] z = com.mavmavcat.domkredit.road.Zones.near(zones, (int)Math.floor(ax[0][k]), (int)Math.floor(ax[1][k]), margin);
            if (z != null) {
                hit.add(z);
            }

            if (hw != null) {
                z = com.mavmavcat.domkredit.road.Zones.near(zones, (int)Math.floor(hw[0][k]), (int)Math.floor(hw[1][k]), hwMargin);
                if (z != null) {
                    hit.add(z);
                }
            }
        }

        return weigh(hit);
    }

    /**
     * Штраф направления за постройки по реальному расстоянию — и от путей, и от автотрассы до КПП:
     * насыпь вплотную к постройке (до 16 блоков от оси) или трасса прямо через площадку весят как деревня;
     * постройка в полосе отвода, но в стороне — как раньше.
     */
    static double corridorPenalty(List<int[]> zones, double[][] ax, double[][] hw, int len, int margin) {
        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (double[][] a : new double[][][]{ax, hw}) {
            for (int k = 0; k <= len; k += 16) {
                minX = Math.min(minX, a[0][k]);
                maxX = Math.max(maxX, a[0][k]);
                minZ = Math.min(minZ, a[1][k]);
                maxZ = Math.max(maxZ, a[1][k]);
            }
        }

        double pen = 0.0;
        for (int[] z : zones) {
            if (z[2] < minX - 80 || z[0] > maxX + 80 || z[3] < minZ - 80 || z[1] > maxZ + 80) {
                continue;
            }

            double dA = boxDist(z, ax, len);
            double dH = boxDist(z, hw, len);
            int kind = z[4];
            if (kind == com.mavmavcat.domkredit.road.Zones.VILLAGE) {
                pen += dA <= margin || dH <= 18 ? 3000.0 : 0.0;
            } else if (kind == PLACE) {
                pen += dA <= 30 || dH <= 6 ? 3000.0 : 0.0;
            } else if (kind == com.mavmavcat.domkredit.road.Zones.SOFT) {
                pen += dA <= 16 || dH <= 10 ? 800.0 : (dA <= margin || dH <= 18 ? 300.0 : 0.0);
            } else {
                pen += dA <= 16 || dH <= 10 ? 3000.0 : (dA <= margin || dH <= 18 ? 800.0 : 0.0);
            }
        }

        return pen;
    }

    /** Ближайшее расстояние от линии (точки через 4 блока) до коробки x0,z0,x1,z1. */
    static double boxDist(int[] z, double[][] a, int len) {
        double best = Double.MAX_VALUE;
        for (int k = 0; k <= len; k += 4) {
            double dx = Math.max(0.0, Math.max(z[0] - a[0][k], a[0][k] - z[2]));
            double dz = Math.max(0.0, Math.max(z[1] - a[1][k], a[1][k] - z[3]));
            double d = dx * dx + dz * dz;
            if (d < best) {
                best = d;
            }
        }

        return Math.sqrt(best);
    }

    /** Линия, сдвинутая вбок от оси на off блоков (в сторону +v, где идёт трасса до КПП). */
    static double[][] offsetAxis(double[][] ax, double off) {
        int n = ax[0].length;
        double[][] o = new double[2][n];
        for (int k = 0; k < n; k++) {
            int a = Math.max(0, k - 2);
            int b = Math.min(n - 1, k + 2);
            double fx = ax[0][b] - ax[0][a];
            double fz = ax[1][b] - ax[1][a];
            double l = Math.hypot(fx, fz);
            if (l < 1.0E-9) {
                fx = 1.0;
                fz = 0.0;
            } else {
                fx /= l;
                fz /= l;
            }

            o[0][k] = ax[0][k] - fz * off;
            o[1][k] = ax[1][k] + fx * off;
        }

        return o;
    }

    static boolean metroClash(RoadTerrain terrain, double[] at, double yaw, double off) {
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double rx = -fz;
        double rz = fx;
        double cx = at[0] + fx * off;
        double cz = at[1] + fz * off;
        int y0 = terrain.surface((int)Math.floor(cx), (int)Math.floor(cz));

        for (int a = -52; a <= 46; a += 2) {
            for (int v = -12; v <= 35; v += 2) {
                if (v <= 12 || Math.abs(a) <= 24) {
                    int x = (int)Math.floor(cx + fx * a + rx * v);
                    int z = (int)Math.floor(cz + fz * a + rz * v);

                    for (int y = y0 - 4; y <= y0 + 12; y += 2) {
                        if (MetroService.guarded(x, y, z)) {
                            return true;
                        }
                    }
                }
            }
        }

        return false;
    }

    static LongOpenHashSet roadCells(RoadNet roads, double[] at) {
        LongOpenHashSet cells = new LongOpenHashSet();

        for (RoadNet.Edge e : roads.edges) {
            int r = e.width() / 2 + 3;

            for (int i = 0; i < e.n(); i++) {
                int x = (int)Math.floor(e.xs[i]);
                int z = (int)Math.floor(e.zs[i]);
                if (!(Math.abs(x - at[0]) > 300.0) && !(Math.abs(z - at[1]) > 300.0)) {
                    for (int dx = -r; dx <= r; dx++) {
                        for (int dz = -r; dz <= r; dz++) {
                            cells.add(TreeTidy.key(x + dx, z + dz));
                        }
                    }
                }
            }
        }

        for (RoadNet.Node n : roads.nodes) {
            if (!(Math.abs(n.x - at[0]) > 300.0) && !(Math.abs(n.z - at[1]) > 300.0)) {
                for (int[] p : new int[][]{{n.x, n.z}, {n.fx, n.fz}}) {
                    for (int dx = -12; dx <= 12; dx++) {
                        for (int dz = -12; dz <= 12; dz++) {
                            if (dx * dx + dz * dz <= 144) {
                                cells.add(TreeTidy.key(p[0] + dx, p[1] + dz));
                            }
                        }
                    }
                }
            }
        }

        return cells;
    }

    static boolean roadClash(LongOpenHashSet cells, double[] at, double yaw, double off) {
        return roadCount(cells, at, yaw, off) > 0;
    }

    /** Сколько клеток дорог попадает под здание вокзала и площадь перед ним. */
    static int roadCount(LongOpenHashSet cells, double[] at, double yaw, double off) {
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double cx = at[0] + fx * off;
        double cz = at[1] + fz * off;
        int hit = 0;

        for (int a = -24; a <= 24; a += 2) {
            for (int v = 8; v <= 35; v += 2) {
                int x = (int)Math.floor(cx + fx * a - fz * v);
                int z = (int)Math.floor(cz + fz * a + fx * v);
                if (cells.contains(TreeTidy.key(x, z))) {
                    hit++;
                }
            }
        }

        // тупик за вокзалом: дорога, огибающая вокзал вплотную, упиралась бы в упоры путей
        for (int a = -62; a <= -44; a += 2) {
            for (int v = -8; v <= 8; v += 2) {
                if (cells.contains(TreeTidy.key((int)Math.floor(cx + fx * a - fz * v), (int)Math.floor(cz + fz * a + fx * v)))) {
                    hit++;
                }
            }
        }

        return hit;
    }

    static double[] anchor(ServerLevel level, RoadNet roads, RailConfig c) {
        if (c.fixedStart) {
            return new double[]{c.startX, c.startZ};
        }

        MetroLine m = MetroService.line();
        if (m != null) {
            for (MetroLine.Station st : m.stations) {
                RoadNet.Node n = st.node >= 0 ? roads.node(st.node) : null;
                if (n != null && n.type == 0) {
                    return new double[]{st.px, st.pz};
                }
            }
        }

        return !roads.ready ? null : new double[]{roads.hubX, roads.hubZ};
    }

    static double[][] curves(RailConfig c) {
        double m1 = (c.stop1 + c.stop2) / 2.0;
        double m2 = (c.stop2 + c.border) / 2.0;
        return new double[][]{
            {c.river - 240, c.river - 100, 0.0014285714285714286},
            {m1 - 100.0, m1 + 100.0, -0.00125},
            {m2 - 110.0, m2 + 110.0, 9.090909090909091E-4},
            {c.border + 450, c.border + 650, -7.5E-4}
        };
    }

    static double[][] axis(double x0, double z0, double yaw, int len, double[][] curves) {
        double[] xs = new double[len + 1];
        double[] zs = new double[len + 1];
        xs[0] = x0;
        zs[0] = z0;
        double h = yaw;

        for (int k = 1; k <= len; k++) {
            double kappa = 0.0;

            for (double[] cv : curves) {
                if (k - 0.5 >= cv[0] && k - 0.5 < cv[1]) {
                    kappa = cv[2];
                }
            }

            h += kappa;
            xs[k] = xs[k - 1] - Math.sin(h - kappa / 2.0);
            zs[k] = zs[k - 1] + Math.cos(h - kappa / 2.0);
        }

        return new double[][]{xs, zs};
    }

    /** Сдвиги линии вбок (блоки) — чтобы при четырёх направлениях было из чего выбрать, если на пути деревня. */
    static final double[] LATS = {0.0, 40.0, -40.0, 80.0, -80.0, 120.0, -120.0, 160.0, -160.0};

    /** Направление (только стороны света) и сдвиг линии вбок: {угол, сдвиг}. */
    static double[] chooseAngle(RoadTerrain terrain, RoadNet roads, double[] at0, RailConfig c, List<int[]> zones) {
        int dirs = DIRS;
        int samples = c.length / 30;
        int cands = dirs * LATS.length;
        int[] xs = new int[cands * samples];
        int[] zs = new int[cands * samples];
        int n = 0;
        double[][][] axes = new double[cands][][];
        double[][] starts = new double[cands][];

        for (int q = 0; q < cands; q++) {
            double yaw = Math.toRadians((q / LATS.length) * 360.0 / dirs);
            double lat = LATS[q % LATS.length];
            starts[q] = new double[]{at0[0] - Math.cos(yaw) * lat, at0[1] - Math.sin(yaw) * lat};
            axes[q] = axis(starts[q][0], starts[q][1], yaw, c.length + 80, curves(c));

            for (int i = 0; i < samples; i++) {
                int k = 80 + i * 30;
                xs[n] = (int)Math.floor(axes[q][0][k]);
                zs[n] = (int)Math.floor(axes[q][1][k]);
                n++;
            }
        }

        terrain.prefetch(xs, zs, n);
        int y0 = terrain.surface((int)at0[0], (int)at0[1]);
        MetroLine m = MetroService.line();
        LongOpenHashSet townRoads = roadCells(roads, at0);
        LongOpenHashSet roadGrid = roadGrid(roads);
        double best = Double.MAX_VALUE;
        double[] pick = new double[]{0.0, 0.0};

        for (int q = 0; q < cands; q++) {
            double angle = (q / LATS.length) * 360.0 / dirs;
            double yaw = Math.toRadians(angle);
            double lat = LATS[q % LATS.length];
            double[] at = starts[q];
            double pen = Math.abs(lat) / 40.0 * 4.0;

            for (int i = 0; i < samples; i++) {
                int x = xs[q * samples + i];
                int z = zs[q * samples + i];
                int depth = terrain.depth(x, z);
                if (depth > 0) {
                    pen += depth > 4 ? 6.0 : 3.0;
                }

                int dev = Math.abs(terrain.surface(x, z) - y0);
                if (dev > 10) {
                    pen += (dev - 10) / 4.0;
                }

                double s = 80 + i * 30;
                if (s > 300.0) {
                    for (RoadNet.Node node : roads.nodes) {
                        if (node.type != 0 && (double)(node.x - x) * (node.x - x) + (double)(node.z - z) * (node.z - z) < 22500.0) {
                            pen += 8.0;
                        }
                    }

                    if (m != null) {
                        for (MetroLine.Station st : m.stations) {
                            if ((double)(st.px - x) * (st.px - x) + (double)(st.pz - z) * (st.pz - z) < 12100.0) {
                                pen += 5.0;
                            }
                        }
                    }
                }
            }

            // Где вдоль линии вокзал встаёт свободно: ни на дороге, ни на метро, ни на постройке.
            List<Double> free = new ArrayList<>();
            for (double o : OFFS) {
                if (free.size() < 4 && !roadClash(townRoads, at, yaw, o) && !zoneClash(zones, at, yaw, o) && !metroClash(terrain, at, yaw, o)) {
                    free.add(o);
                }
            }

            if (free.isEmpty()) {
                pen += 4000.0;
            }

            // Через деревню путь не прокладываем: каждая задетая деревня — огромный штраф,
            // прочая постройка (руины портала, храм) — тоже большой.
            double[][] hw = offsetAxis(axes[q], RailRoad.V);
            pen += corridorPenalty(zones, axes[q], hw, c.length + 80, c.corridor / 2 + 4);
            // Идти вдоль дороги (а не пересекать её) — плохо: насыпь и дорога наползают друг на друга.
            // 100 блоков вдоль дороги ≈ 65 очков, руина портала — 300; считаем и для путей, и для трассы до КПП
            pen += 5.0 * (roadHits(roadGrid, axes[q], c.length + 80) + roadHits(roadGrid, hw, c.length + 80));
            pen += cityPenalty(zones, axes[q], c.length - 50);
            if (zoneClash(zones, at, yaw, 60.0)) {
                pen += 400.0;
            }

            // Вокзал в горе или в озере, город другой страны на обрыве — тоже плохо (10 блоков перепада ≈ 250 очков).
            double flat = Double.MAX_VALUE;
            for (double o : free.isEmpty() ? List.of(60.0, 100.0, 140.0, 180.0) : free) {
                flat = Math.min(flat, stationRelief(terrain, at, yaw, o));
            }

            double other = pen;
            // квадрат — чтобы гора посреди вокзала перевесила даже пару построек вдоль линии
            pen += 25.0 * flat + 14.0 * flat * flat;
            int e = Math.min(axes[q][0].length - 3, c.length - 50);
            double ey = Math.atan2(-(axes[q][0][e + 2] - axes[q][0][e - 2]), axes[q][1][e + 2] - axes[q][1][e - 2]);
            pen += 18.0 * relief(terrain, new double[]{axes[q][0][e], axes[q][1][e]}, ey, 0.0, -128, 128, -104, 320, 32);

            if (com.mavmavcat.domkredit.debug.Audit.on()) {
                com.mavmavcat.domkredit.DomKredit.LOGGER.info(
                    "AUDIT   линия {}° сдвиг {}: штраф {}, из них вокзал {}, город {}", angle, lat, Math.round(pen), Math.round(25.0 * flat + 14.0 * flat * flat), Math.round(pen - other - 25.0 * flat - 14.0 * flat * flat)
                );
            }

            if (pen < best) {
                best = pen;
                pick = new double[]{angle, lat};
            }
        }

        return pick;
    }

    static double[] profile(RoadTerrain terrain, double[][] xz, int len, RailConfig c) {
        int n = len + 1;
        int[] xs = new int[n];
        int[] zs = new int[n];

        for (int k = 0; k < n; k++) {
            xs[k] = (int)Math.floor(xz[0][k]);
            zs[k] = (int)Math.floor(xz[1][k]);
        }

        terrain.prefetch(xs, zs, n);
        int sea = terrainSea(terrain, xs, zs);
        double[] raw = new double[n];

        for (int k = 0; k < n; k++) {
            raw[k] = terrain.depth(xs[k], zs[k]) > 0 ? sea + 2 : terrain.surface(xs[k], zs[k]);
        }

        double[] y = smooth(raw, 40);
        List<double[]> fixed = new ArrayList<>();

        for (double s : new double[]{50.0, c.stop1, c.stop2, c.border, len - 50}) {
            fixed.add(new double[]{s - 70.0, s + 70.0});
        }

        fixed.add(new double[]{c.river - c.riverWidth / 2.0 - 40.0, c.river + c.riverWidth / 2.0 + 40.0});
        fixed.add(new double[]{c.gorge - c.gorgeWidth / 2.0 - 30.0, c.gorge + c.gorgeWidth / 2.0 + 30.0});
        fixed.add(new double[]{c.tunnelFrom - 20, c.tunnelTo + 20});

        for (int pass = 0; pass < 30; pass++) {
            for (double[] f : fixed) {
                int a = clamp((int)f[0], 0, n - 1);
                int b = clamp((int)f[1], 0, n - 1);
                double level = 0.0;

                for (int k = a; k <= b; k++) {
                    level += y[k];
                }

                level /= Math.max(1, b - a + 1);

                for (int k = a; k <= b; k++) {
                    y[k] = level;
                }
            }

            for (int k = 1; k < n; k++) {
                y[k] = Math.max(y[k - 1] - 0.012, Math.min(y[k - 1] + 0.012, y[k]));
            }

            for (int k = n - 2; k >= 0; k--) {
                y[k] = Math.max(y[k + 1] - 0.012, Math.min(y[k + 1] + 0.012, y[k]));
            }
        }

        for (int k = 0; k < n; k++) {
            y[k] = Math.max(sea + 2, Math.round(y[k] * 8.0) / 8.0);
        }

        return y;
    }

    private static int terrainSea(RoadTerrain terrain, int[] xs, int[] zs) {
        int sea = 62;

        for (int k = 0; k < xs.length; k += 25) {
            if (terrain.depth(xs[k], zs[k]) > 0) {
                sea = Math.max(sea, terrain.surface(xs[k], zs[k]) - 1);
            }
        }

        return sea;
    }

    private static double[] smooth(double[] v, int r) {
        int n = v.length;
        double[] pre = new double[n + 1];

        for (int i = 0; i < n; i++) {
            pre[i + 1] = pre[i] + v[i];
        }

        double[] out = new double[n];

        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - r);
            int b = Math.min(n, i + r + 1);
            out[i] = (pre[b] - pre[a]) / (b - a);
        }

        return out;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public record Result(RailRoute route, String failure, List<int[]> zones) {
        public Result(RailRoute route, String failure) {
            this(route, failure, List.of());
        }
    }
}

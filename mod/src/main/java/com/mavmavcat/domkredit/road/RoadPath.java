package com.mavmavcat.domkredit.road;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

final class RoadPath {
    static final int G = 8;
    static final double GRADE = 0.25;
    private static final double SQRT2 = Math.sqrt(2.0);
    private static final int[][] DIRS = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    static final int BUMP = 12;

    private RoadPath() {
    }

    private static long key(int gx, int gz) {
        return (long)gx << 32 | gz & 4294967295L;
    }

    private static int kx(long k) {
        return (int)(k >> 32);
    }

    private static int kz(long k) {
        return (int)k;
    }

    private static int center(int g) {
        return g * 8 + 4;
    }

    private static boolean sea(RoadTerrain t, int x, int z) {
        int d = t.depth(x, z);
        return d > 0 && (d >= 5 || t.ocean(x, z));
    }

    /** Сколько клеток назад смотреть, не вернулась ли дорога к самой себе. */
    private static final int BACK = 14;

    static List<int[]> search(RoadTerrain t, RoadPath.Blocked blocked, int x0, int z0, int x1, int z1, RoadPath.Params p) {
        boolean[] cut = new boolean[1];
        List<int[]> path = search(t, blocked, x0, z0, x1, z1, p, true, cut);
        if (path == null && cut[0] && !p.exhausted) {
            // тесное место (город на макушке горы): перебираем подробнее, потом разрешаем склон покруче
            path = winding(t, blocked, x0, z0, x1, z1, p, p.slope);
            if (path == null && p.slope < 1.0) {
                path = winding(t, blocked, x0, z0, x1, z1, p, 1.0);
            }
        }

        if (path == null && cut[0] && !p.exhausted) {
            // без тесного серпантина пути нет — лучше такой, чем никакого
        if (Integer.getInteger("dkm.audit", 0) > 0) {
            com.mavmavcat.domkredit.DomKredit.LOGGER.info("AUDIT путь {},{} → {},{}: без наползания не найден", x0, z0, x1, z1);
        }

            path = search(t, blocked, x0, z0, x1, z1, p, false, cut);
        }

        return path;
    }

    private static long state(int gx, int gz, int dir) {
        return (long)gx << 36 | (gz & 4294967295L) << 4 | dir;
    }

    private static int sx(long s) {
        return (int)(s >> 36);
    }

    private static int sz(long s) {
        return (int)(s >> 4);
    }

    /**
     * Тот же поиск, но в каждую клетку можно прийти с восьми сторон: находит серпантин без самоналожений там, где
     * обычный поиск запирает сам себя первой же петлёй.
     */
    private static List<int[]> winding(RoadTerrain t, RoadPath.Blocked blocked, int x0, int z0, int x1, int z1, RoadPath.Params p, double slope) {
        int gx = Math.floorDiv(x1, 8);
        int gz = Math.floorDiv(z1, 8);
        long start = state(Math.floorDiv(x0, 8), Math.floorDiv(z0, 8), 8);
        Long2DoubleOpenHashMap g = new Long2DoubleOpenHashMap();
        g.defaultReturnValue(Double.MAX_VALUE);
        Long2LongOpenHashMap parent = new Long2LongOpenHashMap();
        LongOpenHashSet closed = new LongOpenHashSet();
        PriorityQueue<RoadPath.Item> open = new PriorityQueue<>(Comparator.comparingDouble(RoadPath.Item::f));
        g.put(start, 0.0);
        open.add(new RoadPath.Item(heuristic(sx(start), sz(start), gx, gz), start));
        double was = p.slope;
        p.slope = slope;
        int expanded = 0;
        try {
            while (!open.isEmpty()) {
                long k = open.poll().key();
                if (!closed.add(k)) {
                    continue;
                }

                int cx = sx(k);
                int cz = sz(k);
                if (cx == gx && cz == gz) {
                    Long2LongOpenHashMap flat = new Long2LongOpenHashMap();
                    long goal = k;
                    // клетка может встретиться в пути лишь раз: петли ближе двух клеток запрещены
                    for (long a = goal; a != start; a = parent.get(a)) {
                        long b = parent.get(a);
                        flat.putIfAbsent(key(sx(a), sz(a)), key(sx(b), sz(b)));
                    }

                    return finish(t, flat, key(sx(start), sz(start)), key(gx, gz), x0, z0, x1, z1, p);
                }

                if (++expanded > p.maxNodes * 3) {
                    return null;
                }

                double gk = g.get(k);
                for (int di = 0; di < DIRS.length; di++) {
                    int nx = cx + DIRS[di][0];
                    int nz = cz + DIRS[di][1];
                    long nk = state(nx, nz, di);
                    if (closed.contains(nk)) {
                        continue;
                    }

                    int wx = center(nx);
                    int wz = center(nz);
                    if (nx != gx || nz != gz) {
                        long dx = wx - p.cx;
                        long dz = wz - p.cz;
                        if (dx * dx + dz * dz > (long)p.bound * p.bound || blocked.test(wx, wz)) {
                            continue;
                        }
                    }

                    double c = cost(t, center(cx), center(cz), wx, wz, DIRS[di][0] != 0 && DIRS[di][1] != 0, p);
                    if (c == Double.MAX_VALUE || !(gk + c < g.get(nk)) || foldsBack(parent, k, start, nx, nz)) {
                        continue;
                    }

                    g.put(nk, gk + c);
                    parent.put(nk, k);
                    open.add(new RoadPath.Item(gk + c + heuristic(nx, nz, gx, gz), nk));
                }
            }

            return null;
        } finally {
            p.slope = was;
        }
    }

    private static boolean foldsBack(Long2LongOpenHashMap parent, long k, long start, int nx, int nz) {
        long a = k;
        if (sx(a) == nx && sz(a) == nz) {
            return true;
        }

        for (int m = 1; m <= BACK * 2 && a != start; m++) {
            a = parent.get(a);
            int dx = Math.abs(sx(a) - nx);
            int dz = Math.abs(sz(a) - nz);
            if (m == 1 ? dx + dz < 2 : Math.max(dx, dz) < 2) {
                return true;
            }
        }

        return false;
    }

    /**
     * Серпантин на крутом склоне не наползает сам на себя: новая клетка не ближе двух клеток к пройденному, кроме последних шагов.
     * Иначе соседние петли легли бы внахлёст на разной высоте.
     */
    private static boolean folds(Long2LongOpenHashMap parent, long k, long start, int nx, int nz) {
        long a = k;
        for (int m = 1; m <= BACK && a != start; m++) {
            a = parent.get(a);
            int dx = Math.abs(kx(a) - nx);
            int dz = Math.abs(kz(a) - nz);
            if (m == 1 ? dx + dz < 2 : Math.max(dx, dz) < 2) {
                return true;
            }
        }

        return false;
    }

    private static List<int[]> search(
        RoadTerrain t, RoadPath.Blocked blocked, int x0, int z0, int x1, int z1, RoadPath.Params p, boolean apart, boolean[] cut
    ) {
        int sx = Math.floorDiv(x0, 8);
        int sz = Math.floorDiv(z0, 8);
        int gx = Math.floorDiv(x1, 8);
        int gz = Math.floorDiv(z1, 8);
        long start = key(sx, sz);
        long goal = key(gx, gz);
        Long2DoubleOpenHashMap g = new Long2DoubleOpenHashMap();
        g.defaultReturnValue(Double.MAX_VALUE);
        Long2LongOpenHashMap parent = new Long2LongOpenHashMap();
        LongOpenHashSet closed = new LongOpenHashSet();
        PriorityQueue<RoadPath.Item> open = new PriorityQueue<>(Comparator.comparingDouble(RoadPath.Item::f));
        g.put(start, 0.0);
        open.add(new RoadPath.Item(heuristic(sx, sz, gx, gz), start));
        int expanded = 0;

        while (!open.isEmpty()) {
            RoadPath.Item it = open.poll();
            long k = it.key();
            if (closed.add(k)) {
                if (k == goal) {
                    return finish(t, parent, start, goal, x0, z0, x1, z1, p);
                }

                if (++expanded > p.maxNodes) {
                    p.exhausted = true;
                    return null;
                }

                int cx = kx(k);
                int cz = kz(k);
                double gk = g.get(k);
                int[] px = new int[25];
                int[] pz = new int[25];
                int pm = 0;

                for (int ddx = -2; ddx <= 2; ddx++) {
                    for (int ddz = -2; ddz <= 2; ddz++) {
                        if ((ddx != 0 || ddz != 0) && !closed.contains(key(cx + ddx, cz + ddz))) {
                            px[pm] = center(cx + ddx);
                            pz[pm] = center(cz + ddz);
                            pm++;
                        }
                    }
                }

                t.prefetch(px, pz, pm);

                for (int[] d : DIRS) {
                    int nx = cx + d[0];
                    int nz = cz + d[1];
                    long nk = key(nx, nz);
                    if (!closed.contains(nk)) {
                        int wx = center(nx);
                        int wz = center(nz);
                        if (nk != goal && nk != start) {
                            long dx = wx - p.cx;
                            long dz = wz - p.cz;
                            if (dx * dx + dz * dz > (long)p.bound * p.bound || blocked.test(wx, wz)) {
                                continue;
                            }
                        }

                        double c = cost(t, center(cx), center(cz), wx, wz, d[0] != 0 && d[1] != 0, p);
                        if (c != Double.MAX_VALUE) {
                            double ng = gk + c;
                            if (ng < g.get(nk)) {
                                if (apart && folds(parent, k, start, nx, nz)) {
                                    cut[0] = true;
                                    continue;
                                }

                                g.put(nk, ng);
                                parent.put(nk, k);
                                open.add(new RoadPath.Item(ng + heuristic(nx, nz, gx, gz), nk));
                            }
                        }
                    }
                }
            }
        }

        return null;
    }

    private static double heuristic(int ax, int az, int bx, int bz) {
        double dx = (ax - bx) * 8.0;
        double dz = (az - bz) * 8.0;
        return Math.sqrt(dx * dx + dz * dz) * 1.3;
    }

    private static double cost(RoadTerrain t, int ax, int az, int bx, int bz, boolean diag, RoadPath.Params p) {
        return cost(t, ax, az, bx, bz, 8.0 * (diag ? SQRT2 : 1.0), p);
    }

    private static double cost(RoadTerrain t, int ax, int az, int bx, int bz, double d, RoadPath.Params p) {
        int ha = t.roadHeight(ax, az);
        int hb = t.roadHeight(bx, bz);
        double slope = Math.abs(hb - ha) / d;
        if (slope > p.slope) {
            return Double.MAX_VALUE;
        }

        // Дорога поднимается не круче четверти блока на шаг: всё, что круче, превращается в насыпь или выемку.
        // Поэтому крутой склон стоит дорого — лучше обойти его, чем строить стену.
        double c = d * (1.0 + 5.0 * slope * slope + Math.max(0.0, slope - 0.22) * 20.0);
        double nx = -(bz - az) / d;
        double nz = (bx - ax) / d;
        int side = Math.abs(t.roadHeight(snap(bx + nx * 8.0), snap(bz + nz * 8.0)) - t.roadHeight(snap(bx - nx * 8.0), snap(bz - nz * 8.0)));
        c *= 1.0 + Math.max(0.0, side / 16.0 - 0.35) * 1.6;
        if (t.depth(bx, bz) > 0) {
            if (sea(t, bx, bz)) {
                if (!p.allowSea) {
                    return Double.MAX_VALUE;
                }

                c *= 4.5;
            } else {
                c *= 2.0;
            }
        }

        if (hb > t.sea + 55) {
            c *= 1.35;
        }

        return c;
    }

    /** Боковые точки — тоже по сетке 4×4: их высоты уже посчитаны соседними шагами. */
    private static int snap(double v) {
        return (int)Math.round(v / 4.0) * 4;
    }

    private static List<int[]> finish(RoadTerrain t, Long2LongOpenHashMap parent, long start, long goal, int x0, int z0, int x1, int z1, RoadPath.Params p) {
        List<long[]> cells = new ArrayList<>();
        long k = goal;
        cells.add(new long[]{k});

        while (k != start) {
            k = parent.get(k);
            cells.add(new long[]{k});
        }

        List<int[]> pts = new ArrayList<>();
        pts.add(new int[]{x0, z0});
        int seaRun = 0;
        int maxRun = 0;

        for (int i = cells.size() - 2; i >= 1; i--) {
            long c = cells.get(i)[0];
            int x = center(kx(c));
            int z = center(kz(c));
            pts.add(new int[]{x, z});
            seaRun = sea(t, x, z) ? seaRun + 8 : 0;
            maxRun = Math.max(maxRun, seaRun);
        }

        pts.add(new int[]{x1, z1});
        return maxRun > p.seaMax ? null : pts;
    }

    static List<int[]> straighten(RoadTerrain t, RoadPath.Blocked blocked, RoadPath.Blocked roads, List<int[]> path, RoadPath.Params p) {
        int n = path.size();
        if (n < 3) {
            return path;
        }

        double[] cum = new double[n];

        for (int i = 1; i < n; i++) {
            int[] a = path.get(i - 1);
            int[] b = path.get(i);
            double c = cost(t, a[0], a[1], b[0], b[1], Math.max(1.0, Math.hypot(b[0] - a[0], b[1] - a[1])), p);
            cum[i] = cum[i - 1] + (c == Double.MAX_VALUE ? 1000000.0 : c);
        }

        List<int[]> out = new ArrayList<>();
        out.add(path.get(0));
        int i = 0;
        int[] strides = new int[]{64, 48, 32, 24, 16, 12, 8, 6, 4, 3, 2};

        while (i < n - 1) {
            int best = i + 1;

            for (int st : strides) {
                int j = Math.min(n - 1, i + st);
                if (j > best && straightOk(t, blocked, roads, path, i, j, cum, p)) {
                    best = j;
                    break;
                }
            }

            out.add(path.get(best));
            i = best;
        }

        return out;
    }

    private static boolean straightOk(
        RoadTerrain t, RoadPath.Blocked blocked, RoadPath.Blocked roads, List<int[]> path, int i, int j, double[] cum, RoadPath.Params p
    ) {
        int[] a = path.get(i);
        int[] b = path.get(j);
        double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
        int steps = Math.max(1, (int)Math.ceil(len / 8.0));
        int[] xs = new int[steps + 1];
        int[] zs = new int[steps + 1];

        for (int k = 0; k <= steps; k++) {
            double x = a[0] + (double)(b[0] - a[0]) * k / steps;
            double z = a[1] + (double)(b[1] - a[1]) * k / steps;
            xs[k] = k != 0 && k != steps ? (int)Math.round(x / 4.0) * 4 : (int)Math.round(x);
            zs[k] = k != 0 && k != steps ? (int)Math.round(z / 4.0) * 4 : (int)Math.round(z);
        }

        t.prefetch(xs, zs, steps + 1);
        double d = len / steps;
        double c = 0.0;
        int near = 0;
        int seaRun = 0;

        for (int k = 1; k <= steps; k++) {
            if (k < steps) {
                long dx = xs[k] - p.cx;
                long dz = zs[k] - p.cz;
                if (dx * dx + dz * dz > (long)p.bound * p.bound || blocked.test(xs[k], zs[k])) {
                    return false;
                }

                if (roads.test(xs[k], zs[k])) {
                    near++;
                }
            }

            double sc = cost(t, xs[k - 1], zs[k - 1], xs[k], zs[k], d, p);
            if (sc == Double.MAX_VALUE) {
                return false;
            }

            c += sc;
            seaRun = sea(t, xs[k], zs[k]) ? seaRun + (int)Math.ceil(d) : 0;
            if (seaRun > p.seaMax) {
                return false;
            }
        }

        int pathNear = 0;

        for (int k = i + 1; k < j; k++) {
            if (roads.test(path.get(k)[0], path.get(k)[1])) {
                pathNear++;
            }
        }

        return near > pathNear ? false : c <= (cum[j] - cum[i]) * p.loose + 2.0;
    }

    static List<int[]> densify(List<int[]> pts, double step) {
        List<int[]> out = new ArrayList<>();
        out.add(pts.get(0));

        for (int i = 1; i < pts.size(); i++) {
            int[] a = pts.get(i - 1);
            int[] b = pts.get(i);
            double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
            int k = Math.max(1, (int)Math.round(len / step));

            for (int q = 1; q < k; q++) {
                out.add(new int[]{(int)Math.round(a[0] + (double)(b[0] - a[0]) * q / k), (int)Math.round(a[1] + (double)(b[1] - a[1]) * q / k)});
            }

            out.add(b);
        }

        return out;
    }

    static float[][] smooth(List<int[]> pts) {
        List<double[]> cur = new ArrayList<>();

        for (int[] q : densify(pts, 8.0)) {
            cur.add(new double[]{q[0] + 0.5, q[1] + 0.5});
        }

        return smoothLine(cur);
    }

    static float[][] smoothExact(List<double[]> pts) {
        List<double[]> cur = new ArrayList<>();
        cur.add(pts.get(0));

        for (int i = 1; i < pts.size(); i++) {
            double[] a = pts.get(i - 1);
            double[] b = pts.get(i);
            int k = Math.max(1, (int)Math.round(Math.hypot(b[0] - a[0], b[1] - a[1]) / 8.0));

            for (int q = 1; q < k; q++) {
                cur.add(new double[]{a[0] + (b[0] - a[0]) * q / k, a[1] + (b[1] - a[1]) * q / k});
            }

            cur.add(b);
        }

        return smoothLine(cur);
    }

    private static float[][] smoothLine(List<double[]> cur) {
        for (int it = 0; it < 3 && cur.size() > 2; it++) {
            List<double[]> next = new ArrayList<>();
            next.add(cur.get(0));

            for (int i = 0; i < cur.size() - 1; i++) {
                double[] a = cur.get(i);
                double[] b = cur.get(i + 1);
                next.add(new double[]{a[0] * 0.75 + b[0] * 0.25, a[1] * 0.75 + b[1] * 0.25});
                next.add(new double[]{a[0] * 0.25 + b[0] * 0.75, a[1] * 0.25 + b[1] * 0.75});
            }

            next.add(cur.get(cur.size() - 1));
            cur = next;
        }

        return resample(cur, 1.0);
    }

    static float[][] resample(List<double[]> line, double step) {
        List<float[]> out = new ArrayList<>();
        double[] prev = line.get(0);
        out.add(new float[]{(float)prev[0], (float)prev[1]});
        double carry = 0.0;

        for (int i = 1; i < line.size(); i++) {
            double[] cur = line.get(i);
            double dx = cur[0] - prev[0];
            double dz = cur[1] - prev[1];
            double len = Math.sqrt(dx * dx + dz * dz);

            double pos;
            for (pos = step - carry; pos <= len; pos += step) {
                double f = pos / len;
                out.add(new float[]{(float)(prev[0] + dx * f), (float)(prev[1] + dz * f)});
            }

            carry = len - (pos - step);
            prev = cur;
        }

        double[] end = line.get(line.size() - 1);
        float[] last = out.get(out.size() - 1);
        double gap = Math.hypot(last[0] - end[0], last[1] - end[1]);
        if (gap < 0.35 && out.size() > 1) {
            out.set(out.size() - 1, new float[]{(float)end[0], (float)end[1]});
        } else if (gap > 0.001) {
            out.add(new float[]{(float)end[0], (float)end[1]});
        }

        float[] xs = new float[out.size()];
        float[] zs = new float[out.size()];

        for (int i = 0; i < out.size(); i++) {
            xs[i] = out.get(i)[0];
            zs[i] = out.get(i)[1];
        }

        return new float[][]{xs, zs};
    }

    static void profile(RoadTerrain t, RoadNet.Edge e, double y0, double y1, int pin0, int pin1, int seaDeck) {
        int n = e.n();
        double[] target = new double[n];
        byte[] kind = new byte[n];
        int[] fx = new int[n];
        int[] fz = new int[n];

        for (int i = 0; i < n; i++) {
            fx[i] = (int)Math.floor(e.xs[i]);
            fz[i] = (int)Math.floor(e.zs[i]);
        }

        t.prefetch(fx, fz, n);

        for (int i = 0; i < n; i++) {
            int x = (int)Math.floor(e.xs[i]);
            int z = (int)Math.floor(e.zs[i]);
            int d = t.depth(x, z);
            if (d > 0) {
                kind[i] = (byte)(d < 5 && !t.ocean(x, z) ? 1 : 2);
            }

            target[i] = t.surface(x, z);
        }

        fillGaps(kind, 5);
        byte[] grown = (byte[])kind.clone();

        for (int i = 0; i < n; i++) {
            if (kind[i] != 0) {
                for (int j = Math.max(0, i - 2); j <= Math.min(n - 1, i + 2); j++) {
                    if (grown[j] == 0 || grown[j] < kind[i]) {
                        grown[j] = kind[i];
                    }
                }
            }
        }

        kind = grown;
        int i = 0;

        while (i < n) {
            if (kind[i] == 0) {
                i++;
            } else {
                int j = i;
                boolean ocean = false;

                while (j < n && kind[j] != 0) {
                    if (!ocean && kind[j] == 2) {
                        ocean = t.ocean((int)Math.floor(e.xs[j]), (int)Math.floor(e.zs[j]));
                    }

                    j++;
                }

                byte k2 = (byte)(!ocean && j - i < 40 ? 1 : 2);

                for (int k = i; k < j; k++) {
                    kind[k] = k2;
                }

                i = j;
            }
        }

        double[] smooth = new double[n];

        for (int ix = 0; ix < n; ix++) {
            if (kind[ix] == 1) {
                smooth[ix] = t.sea + 2;
            } else if (kind[ix] == 2) {
                smooth[ix] = t.sea + seaDeck;
            } else {
                double s = 0.0;
                int c = 0;

                for (int j = Math.max(0, ix - 10); j <= Math.min(n - 1, ix + 10); j++) {
                    if (kind[j] == 0) {
                        s += target[j];
                        c++;
                    }
                }

                smooth[ix] = c > 0 ? s / c : target[ix];
            }
        }

        for (int ix = 0; ix < Math.min(pin0, n); ix++) {
            smooth[ix] = y0;
        }

        for (int ix = Math.max(0, n - pin1); ix < n; ix++) {
            smooth[ix] = y1;
        }

        smooth[0] = y0;
        smooth[n - 1] = y1;
        double[] y = limit(smooth, y0, y1, pin0, pin1);
        boolean raised = false;

        for (int ix = 0; ix < n; ix++) {
            double min = kind[ix] == 2 ? t.sea + Math.max(3, seaDeck - 2) : (kind[ix] == 1 ? t.sea + 1.5 : -1.0E9);
            if (y[ix] < min) {
                y[ix] = min;
                raised = true;
            }
        }

        if (raised) {
            for (int ix = 1; ix < n; ix++) {
                y[ix] = Math.max(y[ix], y[ix - 1] - 0.25);
            }

            for (int ix = n - 2; ix >= 0; ix--) {
                y[ix] = Math.max(y[ix], y[ix + 1] - 0.25);
            }
        }

        e.ys = new short[n];

        for (int ix = 0; ix < n; ix++) {
            e.ys[ix] = (short)Math.round(y[ix] * 2.0);
        }

        for (int ix = 1; ix < n; ix++) {
            if (e.ys[ix] > e.ys[ix - 1] + 1) {
                e.ys[ix] = (short)(e.ys[ix - 1] + 1);
            } else if (e.ys[ix] < e.ys[ix - 1] - 1) {
                e.ys[ix] = (short)(e.ys[ix - 1] - 1);
            }
        }

        boolean[] fix = new boolean[n];

        for (int ix = 0; ix < n; ix++) {
            fix[ix] = ix < Math.max(1, pin0) || ix >= n - Math.max(1, pin1) || kind[ix] != 0;
        }

        flattenBumps(e.ys, fix, 12);
        e.kind = kind;
    }

    static void flattenBumps(short[] ys, boolean[] fix, int minRun) {
        int n = ys.length;

        for (int pass = 0; pass < 40; pass++) {
            List<int[]> runs = new ArrayList<>();
            int start = 0;

            for (int k = 1; k <= n; k++) {
                if (k == n || ys[k] != ys[start]) {
                    runs.add(new int[]{start, k});
                    start = k;
                }
            }

            boolean changed = false;

            for (int r = 1; r + 1 < runs.size(); r++) {
                int[] a = runs.get(r - 1);
                int[] b = runs.get(r);
                int[] c = runs.get(r + 1);
                if (b[1] - b[0] < minRun && ys[a[0]] == ys[c[0]]) {
                    boolean free = true;

                    for (int k = b[0]; k < b[1] && free; k++) {
                        free = !fix[k];
                    }

                    if (free) {
                        for (int k = b[0]; k < b[1]; k++) {
                            ys[k] = ys[a[0]];
                        }

                        changed = true;
                        r++;
                    }
                }
            }

            if (!changed) {
                break;
            }
        }
    }

    static void repin(RoadNet.Edge e, int from, int to, double yv) {
        int n = e.n();
        if (n >= 2) {
            double[] y = new double[n];
            boolean[] fix = new boolean[n];

            for (int i = 0; i < n; i++) {
                y[i] = e.ys[i] / 2.0;
                fix[i] = e.kind[i] != 0;
            }

            int lo = Math.max(0, from);
            int hi = Math.min(n - 1, to);
            if (lo == 0) {
                for (int i = 0; i <= hi; i++) {
                    if (e.kind[i] != 0) {
                        hi = Math.max(-1, i - 4);
                        break;
                    }
                }
            } else {
                for (int i = hi; i >= lo; i--) {
                    if (e.kind[i] != 0) {
                        lo = Math.min(n, i + 4);
                        break;
                    }
                }
            }

            for (int i = lo; i <= hi; i++) {
                if (e.kind[i] == 0) {
                    y[i] = yv;
                    fix[i] = true;
                }
            }

            fix[0] = true;
            fix[n - 1] = true;

            for (int pass = 0; pass < 12; pass++) {
                for (int i = 1; i < n; i++) {
                    if (!fix[i]) {
                        y[i] = Math.max(y[i - 1] - 0.25, Math.min(y[i - 1] + 0.25, y[i]));
                    }
                }

                for (int i = n - 2; i >= 0; i--) {
                    if (!fix[i]) {
                        y[i] = Math.max(y[i + 1] - 0.25, Math.min(y[i + 1] + 0.25, y[i]));
                    }
                }
            }

            for (int i = 0; i < n; i++) {
                e.ys[i] = (short)Math.round(y[i] * 2.0);
            }

            for (int i = 1; i < n; i++) {
                if (!fix[i]) {
                    if (e.ys[i] > e.ys[i - 1] + 1) {
                        e.ys[i] = (short)(e.ys[i - 1] + 1);
                    } else if (e.ys[i] < e.ys[i - 1] - 1) {
                        e.ys[i] = (short)(e.ys[i - 1] - 1);
                    }
                }
            }

            flattenBumps(e.ys, fix, 12);
        }
    }

    private static double[] limit(double[] target, double y0, double y1, int pin0, int pin1) {
        int n = target.length;
        double[] y = (double[])target.clone();
        boolean[] fix = new boolean[n];

        for (int i = 0; i < Math.min(pin0, n); i++) {
            y[i] = y0;
            fix[i] = true;
        }

        for (int i = Math.max(0, n - pin1); i < n; i++) {
            y[i] = y1;
            fix[i] = true;
        }

        y[0] = y0;
        y[n - 1] = y1;
        fix[0] = true;
        fix[n - 1] = true;

        for (int pass = 0; pass < 12; pass++) {
            boolean changed = false;

            for (int i = 1; i < n; i++) {
                if (!fix[i]) {
                    double v = Math.max(y[i - 1] - 0.25, Math.min(y[i - 1] + 0.25, y[i]));
                    changed |= v != y[i];
                    y[i] = v;
                }
            }

            for (int i = n - 2; i >= 0; i--) {
                if (!fix[i]) {
                    double v = Math.max(y[i + 1] - 0.25, Math.min(y[i + 1] + 0.25, y[i]));
                    changed |= v != y[i];
                    y[i] = v;
                }
            }

            if (!changed) {
                break;
            }
        }

        return y;
    }

    private static void fillGaps(byte[] kind, int gap) {
        int n = kind.length;
        int last = -1;

        for (int i = 0; i < n; i++) {
            if (kind[i] != 0) {
                if (last >= 0 && i - last > 1 && i - last <= gap) {
                    byte k = (byte)Math.max(kind[last], kind[i]);

                    for (int j = last + 1; j < i; j++) {
                        kind[j] = k;
                    }
                }

                last = i;
            }
        }
    }

    interface Blocked {
        boolean test(int var1, int var2);
    }

    private record Item(double f, long key) {
    }

    static final class Params {
        int seaMax = 180;
        boolean allowSea = true;
        int maxNodes = 30000;
        double slope = 0.6;
        boolean exhausted;
        int cx;
        int cz;
        int bound = Integer.MAX_VALUE;
        /** Насколько дороже может быть прямая, чем изгиб в обход: у подъездов к домам — больше, чтобы дорога не виляла. */
        double loose = 1.03;
    }
}

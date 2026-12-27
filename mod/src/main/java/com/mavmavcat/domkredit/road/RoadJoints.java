package com.mavmavcat.domkredit.road;

import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;

/**
 * Стыки дорог. Раньше высоту каждой дороги правили отдельно (выезд с вокзала, переезды, полоса трассы до КПП),
 * и на развилке концы расходились: дорога обрывалась на столбе над соседней или не доходила до неё.
 *
 * Здесь вся сеть — один граф. Точки, высота которых обязательна (переезды, трасса вдоль путей, площади, парковки), —
 * «гвозди». Остальные высоты подбираются так, чтобы:
 *  - в «гвоздях» высота была ровно заданной;
 *  - соседние точки (и на развилках тоже — узел у дорог общий) отличались не больше чем на полблока;
 *  - в остальном дорога оставалась там, где её провёл проект.
 */
public final class RoadJoints {
    /** Дальше этого конец дороги к узлу не тянем: значит, это не стык, а ошибка данных. */
    private static final double REACH = 48.0;

    private RoadJoints() {
    }

    /** Чинит стыки. fixed — обязательные точки переездов (по id дороги). Возвращает чанки, где что-то изменилось. */
    public static LongOpenHashSet solve(RoadNet net, Map<Integer, byte[]> fixed) {
        LongOpenHashSet dirty = new LongOpenHashSet();
        // мир, где дороги уже построены: прежнее полотно запоминаем, чтобы стройка его убрала
        List<RoadNet.Edge> was = new ArrayList<>();
        if (!net.built.isEmpty()) {
            for (RoadNet.Edge e : net.edges) {
                was.add(copy(e));
            }
        }

        Map<Integer, float[]> anchors = anchors(net);
        for (RoadNet.Edge e : net.edges) {
            byte[] fx = fixed.get(e.id);
            float[] a = anchors.get(e.a);
            float[] b = anchors.get(e.b);
            boolean grow = stretch(e, a, true) | stretch(e, b, false);
            if (fx != null && fx.length != e.n()) {
                // дорогу удлинили — отметки переездов сдвигаем вместе с ней
                byte[] nf = new byte[e.n()];
                int shift = grow ? shiftOf(e, fx.length) : 0;
                for (int i = 0; i < fx.length; i++) {
                    if (fx[i] != 0 && i + shift < nf.length) {
                        nf[i + shift] = fx[i];
                    }
                }

                fixed.put(e.id, nf);
            }

            if (grow) {
                mark(dirty, e, 0, e.n() - 1);
            }
        }

        heights(net, fixed, dirty);
        for (RoadNet.Node n : net.nodes) {
            // стоянка — тоже по концу дороги: если дорога после моста не успела спуститься до земли, поднимаем площадку
            if (n.type == 8 || n.type == 9 || RoadPlaces.hasParking(n.type)) {
                for (RoadNet.Edge e : net.edges) {
                    if (e.a == n.id || e.b == n.id) {
                        n.y = (int)Math.floor(e.top(e.a == n.id ? 0 : e.n() - 1));
                        break;
                    }
                }
            }
        }

        for (RoadNet.Edge o : was) {
            RoadNet.Edge e = net.edge(o.id);
            if (e != null && (e.n() != o.n() || !Arrays.equals(e.ys, o.ys))) {
                net.old.add(o);
            }
        }

        return dirty;
    }

    /** Запоминает сеть, чтобы вернуть её, если расчёт придётся повторить с другими условиями. */
    public static Runnable remember(RoadNet net) {
        List<RoadNet.Edge> was = new ArrayList<>();
        for (RoadNet.Edge e : net.edges) {
            was.add(copy(e));
        }

        List<RoadNet.Edge> old = new ArrayList<>(net.old);
        int[] ys = net.nodes.stream().mapToInt(n -> n.y).toArray();
        return () -> {
            for (int i = 0; i < was.size(); i++) {
                RoadNet.Edge o = was.get(i);
                RoadNet.Edge e = net.edges.get(i);
                e.xs = o.xs;
                e.zs = o.zs;
                e.ys = o.ys;
                e.kind = o.kind;
            }

            net.old.clear();
            net.old.addAll(old);
            for (int i = 0; i < ys.length; i++) {
                net.nodes.get(i).y = ys[i];
            }
        };
    }

    private static RoadNet.Edge copy(RoadNet.Edge e) {
        RoadNet.Edge o = new RoadNet.Edge();
        o.id = e.id;
        o.a = e.a;
        o.b = e.b;
        o.cls = e.cls;
        o.xs = e.xs.clone();
        o.zs = e.zs.clone();
        o.ys = e.ys.clone();
        o.kind = e.kind.clone();
        return o;
    }

    private static final Map<Integer, Integer> SHIFT = new HashMap<>();

    private static int shiftOf(RoadNet.Edge e, int was) {
        return SHIFT.getOrDefault(e.id, 0);
    }

    /** Точка узла: конец самой важной дороги (трасса вдоль путей → шоссе → обычная), а если дорога одна — её конец. */
    private static Map<Integer, float[]> anchors(RoadNet net) {
        SHIFT.clear();
        Map<Integer, float[]> out = new HashMap<>();
        Map<Integer, Integer> rank = new HashMap<>();
        for (RoadNet.Edge e : net.edges) {
            if (e.n() < 2) {
                continue;
            }

            for (int end = 0; end < 2; end++) {
                int id = end == 0 ? e.a : e.b;
                int i = end == 0 ? 0 : e.n() - 1;
                int r = e.kind[i] == 3 ? 0 : 1 + e.cls;
                if (r < rank.getOrDefault(id, 99)) {
                    rank.put(id, r);
                    out.put(id, new float[]{e.xs[i], e.zs[i]});
                }
            }
        }

        return out;
    }

    /** Дотягивает конец дороги до узла (по прямой, точками через блок). */
    private static boolean stretch(RoadNet.Edge e, float[] to, boolean start) {
        int n = e.n();
        if (to == null || n < 2) {
            return false;
        }

        int i = start ? 0 : n - 1;
        double dx = to[0] - e.xs[i];
        double dz = to[1] - e.zs[i];
        double d = Math.hypot(dx, dz);
        if (d < 0.75 || d > REACH || e.kind[i] == 3) {
            return false;
        }

        int add = (int)Math.ceil(d);
        float[] xs = new float[n + add];
        float[] zs = new float[n + add];
        short[] ys = new short[n + add];
        byte[] kind = new byte[n + add];
        System.arraycopy(e.xs, 0, xs, start ? add : 0, n);
        System.arraycopy(e.zs, 0, zs, start ? add : 0, n);
        System.arraycopy(e.ys, 0, ys, start ? add : 0, n);
        System.arraycopy(e.kind, 0, kind, start ? add : 0, n);
        for (int k = 1; k <= add; k++) {
            int at = start ? add - k : n - 1 + k;
            double f = (double)k / add;
            xs[at] = (float)(e.xs[i] + dx * f);
            zs[at] = (float)(e.zs[i] + dz * f);
            ys[at] = e.ys[i];
            kind[at] = e.kind[i];
        }

        e.xs = xs;
        e.zs = zs;
        e.ys = ys;
        e.kind = kind;
        if (start) {
            SHIFT.merge(e.id, add, Integer::sum);
        }

        return true;
    }

    private static void heights(RoadNet net, Map<Integer, byte[]> fixed, LongOpenHashSet dirty) {
        // вершины графа: все внутренние точки дорог + общий узел на концах
        Map<Integer, Integer> nodeV = new HashMap<>();
        List<int[]> idx = new ArrayList<>();
        int count = 0;
        for (RoadNet.Edge e : net.edges) {
            int[] v = new int[e.n()];
            for (int i = 0; i < v.length; i++) {
                if (i == 0 || i == v.length - 1) {
                    int id = i == 0 ? e.a : e.b;
                    Integer have = nodeV.get(id);
                    if (have == null) {
                        have = count++;
                        nodeV.put(id, have);
                    }

                    v[i] = have;
                } else {
                    v[i] = count++;
                }
            }

            idx.add(v);
        }

        // точки, которым над трассой (или под ней) не хватает высоты на мост: они сходятся с трассой на её уровне
        LongOpenHashSet low = new LongOpenHashSet();
        int[] h2 = attempt(net, fixed, idx, count, low);
        for (int turn = 0; turn < 6 && grazes(net, idx, h2, low); turn++) {
            h2 = attempt(net, fixed, idx, count, low);
        }

        for (int q = 0; q < idx.size(); q++) {
            RoadNet.Edge e = net.edges.get(q);
            int[] v = idx.get(q);
            for (int i = 0; i < v.length; i++) {
                if (e.kind[i] == 3) {
                    continue;
                }

                short h = (short)h2[v[i]];
                if (h != e.ys[i]) {
                    e.ys[i] = h;
                    mark(dirty, e, i, i);
                }
            }
        }
    }

    /**
     * Дорога задевает полотно трассы, а разница высот — ни стык, ни мост (от блока до пяти): трасса срезала бы ей край,
     * и рядом осталась бы ступень. Весь такой отрезок привязываем к трассе. Возвращает, нашлось ли новое.
     */
    private static boolean grazes(RoadNet net, List<int[]> idx, int[] h2, LongOpenHashSet low) {
        Map<Long, List<int[]>> grid = highway(net);
        if (grid.isEmpty()) {
            return false;
        }

        boolean any = false;
        for (int q = 0; q < idx.size(); q++) {
            RoadNet.Edge e = net.edges.get(q);
            int[] v = idx.get(q);
            boolean[] by = new boolean[e.n()];
            boolean[] bad = new boolean[e.n()];
            for (int i = 1; i < e.n() - 1; i++) {
                if (e.kind[i] == 3) {
                    continue;
                }

                double reach = 5.5 + e.width() / 2.0;
                double best = reach + 8.0;
                int top = 0;
                int cx = Mth.floor(e.xs[i]) >> 3;
                int cz = Mth.floor(e.zs[i]) >> 3;
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        for (int[] o : grid.getOrDefault(ChunkPos.asLong(cx + dx, cz + dz), List.of())) {
                            RoadNet.Edge f = net.edges.get(o[0]);
                            double d = Math.hypot(e.xs[i] - f.xs[o[1]], e.zs[i] - f.zs[o[1]]);
                            if (d < best) {
                                best = d;
                                top = f.ys[o[1]];
                                by[i] = true;
                            }
                        }
                    }
                }

                int dh = Math.abs(h2[v[i]] - top);
                bad[i] = by[i] && best < reach && dh > 1 && dh < 10;
            }

            for (int i = 0; i < e.n(); i++) {
                int j = i;
                boolean hit = false;
                while (j < e.n() && by[j]) {
                    hit |= bad[j++];
                }

                for (int k = i; hit && k < j; k++) {
                    any |= low.add((long)q << 32 | k);
                }

                i = Math.max(i, j - 1);
            }
        }

        return any;
    }

    /** Точки трассы вдоль путей по клеткам 8×8. */
    private static Map<Long, List<int[]>> highway(RoadNet net) {
        Map<Long, List<int[]>> grid = new HashMap<>();
        for (int q = 0; q < net.edges.size(); q++) {
            RoadNet.Edge e = net.edges.get(q);
            for (int i = 0; i < e.n(); i++) {
                if (e.kind[i] == 3) {
                    grid.computeIfAbsent(ChunkPos.asLong(Mth.floor(e.xs[i]) >> 3, Mth.floor(e.zs[i]) >> 3), k -> new ArrayList<>()).add(new int[]{q, i});
                }
            }
        }

        return grid;
    }

    /** Высоты всех вершин сети в полублоках. */
    private static int[] attempt(RoadNet net, Map<Integer, byte[]> fixed, List<int[]> idx, int count, LongOpenHashSet low) {
        // высоты — в четвертях блока: обычный уклон — четверть на шаг (как и в проекте дорог)
        int[] sum = new int[count];
        int[] cnt = new int[count];
        int[] pin = new int[count];
        int[] pinRank = new int[count];
        Arrays.fill(pinRank, 99);
        Graph g = new Graph(count);
        for (int q = 0; q < idx.size(); q++) {
            RoadNet.Edge e = net.edges.get(q);
            int[] v = idx.get(q);
            byte[] fx = fixed.get(e.id);
            int flatA = flat(net.node(e.a));
            int flatB = flat(net.node(e.b));
            for (int i = 0; i < v.length; i++) {
                sum[v[i]] += e.ys[i] * 2;
                cnt[v[i]]++;
                int rank = e.kind[i] == 3 ? 0 : (fx != null && fx[i] != 0 ? 1 : (i < flatA || i >= v.length - flatB ? 2 : 99));
                if (rank < pinRank[v[i]]) {
                    pinRank[v[i]] = rank;
                    pin[v[i]] = e.ys[i] * 2;
                }

                if (i > 0) {
                    g.link(v[i], v[i - 1]);
                }
            }
        }

        tie(net, idx, pinRank, g, low);
        // границы от «гвоздей»: выше чем (гвоздь + уклон) или ниже чем (гвоздь − уклон) быть нельзя.
        // Не сошлось (два «гвоздя» слишком близко) — на этом отрезке уклон круче: полблока на шаг.
        int[] hi = new int[count];
        int[] lo = new int[count];
        for (int turn = 0; turn < 40; turn++) {
            Arrays.fill(hi, 200000);
            Arrays.fill(lo, -200000);
            for (int rank = 0; rank <= 2; rank++) {
                for (int i = 0; i < count; i++) {
                    if (pinRank[i] == rank) {
                        // площадь или парковка уступает переезду, если до неё уклоном не добраться
                        int h = rank < 2 ? pin[i] : Mth.clamp(pin[i], lo[i], Math.max(lo[i], hi[i]));
                        hi[i] = Math.min(hi[i], h);
                        lo[i] = Math.max(lo[i], h);
                    }
                }

                g.spread(hi, 1);
                g.spread(lo, -1);
            }

            boolean steeper = false;
            for (int i = 0; i < count; i++) {
                if (lo[i] > hi[i]) {
                    steeper |= g.steepen(i);
                }
            }

            if (!steeper) {
                break;
            }
        }

        int[] up = new int[count];
        int[] down = new int[count];
        for (int i = 0; i < count; i++) {
            int want = Math.round((float)sum[i] / Math.max(1, cnt[i]));
            int t = lo[i] > hi[i] ? (lo[i] + hi[i]) / 2 : Mth.clamp(want, lo[i], hi[i]);
            up[i] = t;
            down[i] = t;
        }

        g.spread(up, 1);
        g.spread(down, -1);
        for (int q = 0; q < idx.size(); q++) {
            if (net.edges.get(q).id == Integer.getInteger("dkm.joint", -1)) {
                for (int i = 0; i < Math.min(30, idx.get(q).length); i++) {
                    int v = idx.get(q)[i];
                    com.mavmavcat.domkredit.DomKredit.LOGGER.info("AUDIT стык {}: ранг {} гвоздь {} низ {} верх {} хотим {} вышло {}…{}", i, pinRank[v], pin[v], lo[v], hi[v], sum[v] / cnt[v], down[v], up[v]);
                }
            }
        }

        for (int i = 0; i < count; i++) {
            up[i] = Math.floorDiv(Math.floorDiv(up[i] + down[i], 2) + 1, 2);
        }

        return up;
    }

    /**
     * Две дороги, полотна которых касаются (расходятся от развилки под острым углом, идут вплотную), — почти на одной высоте:
     * иначе одна обрезает другой половину полотна и рядом остаётся ступень. То же — с петлёй серпантина (у вершины её
     * половины касаются друг друга) и с трассой вдоль путей: у неё высота своя, под неё подстраивается обычная дорога.
     * Дороги чуть поодаль — не выше и не ниже, чем позволяет откос в 45° между ними, иначе вместо откоса выходит стена.
     */
    private static void tie(RoadNet net, List<int[]> idx, int[] pinRank, Graph g, LongOpenHashSet low) {
        Map<Long, List<int[]>> grid = new HashMap<>();
        for (int q = 0; q < idx.size(); q++) {
            RoadNet.Edge e = net.edges.get(q);
            for (int i = 1; i < e.n() - 1; i++) {
                grid.computeIfAbsent(ChunkPos.asLong(Mth.floor(e.xs[i]) >> 3, Mth.floor(e.zs[i]) >> 3), k -> new ArrayList<>()).add(new int[]{q, i});
            }
        }

        for (int q = 0; q < idx.size(); q++) {
            RoadNet.Edge e = net.edges.get(q);
            for (int i = 1; i < e.n() - 1; i++) {
                if (e.kind[i] == 3) {
                    continue;
                }

                int cx = Mth.floor(e.xs[i]) >> 3;
                int cz = Mth.floor(e.zs[i]) >> 3;
                Map<Integer, double[]> near = new HashMap<>();
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        for (int[] o : grid.getOrDefault(ChunkPos.asLong(cx + dx, cz + dz), List.of())) {
                            RoadNet.Edge f = net.edges.get(o[0]);
                            boolean highway = f.kind[o[1]] == 3;
                            if (!highway && o[0] < q || o[0] == q && o[1] < i + 9) {
                                continue;
                            }

                            double d = Math.hypot(e.xs[i] - f.xs[o[1]], e.zs[i] - f.zs[o[1]]);
                            // выше или ниже трассы на четыре блока — это мост или проезд под ней; свои же соседние точки — не петля
                            if (d >= touch(e, f, highway) + 8.0 || highway && Math.abs(e.ys[i] - f.ys[o[1]]) > 8 && !low.contains((long)q << 32 | i) || o[0] == q && d > 0.6 * (o[1] - i)) {
                                continue;
                            }

                            double[] best = near.get(o[0]);
                            if (best == null || d < best[0]) {
                                near.put(o[0], new double[]{d, o[1]});
                            }
                        }
                    }
                }

                for (Map.Entry<Integer, double[]> en : near.entrySet()) {
                    int k = (int)en.getValue()[1];
                    int a = idx.get(q)[i];
                    int b = idx.get(en.getKey())[k];
                    if (pinRank[a] == 99 || pinRank[b] == 99) {
                        RoadNet.Edge f = net.edges.get(en.getKey());
                        double gap = en.getValue()[0] - touch(e, f, f.kind[k] == 3);
                        g.link(a, b, 2 + (int)Math.round(Math.max(0.0, gap) * 4.0));
                    }
                }
            }
        }
    }

    /** На каком расстоянии между осями полотна (у трассы — вместе с её обочиной) ещё касаются. */
    private static double touch(RoadNet.Edge e, RoadNet.Edge f, boolean highway) {
        return highway ? 5.5 + e.width() / 2.0 : (e.width() + f.width()) / 2.0 + 1.0;
    }

    /** Точки дорог и связи между соседними; у связи — наибольший перепад (в четвертях блока). */
    private static final class Graph {
        private final int[] head;
        private int[] next = new int[1024];
        private int[] to = new int[1024];
        private byte[] step = new byte[1024];
        private int size;

        Graph(int n) {
            this.head = new int[n];
            Arrays.fill(this.head, -1);
        }

        void link(int a, int b) {
            this.link(a, b, 1);
        }

        void link(int a, int b, int step) {
            if (this.size + 2 > this.to.length) {
                this.next = Arrays.copyOf(this.next, this.size * 2);
                this.to = Arrays.copyOf(this.to, this.size * 2);
                this.step = Arrays.copyOf(this.step, this.size * 2);
            }

            this.half(a, b, step);
            this.half(b, a, step);
        }

        private void half(int a, int b, int step) {
            this.to[this.size] = b;
            this.step[this.size] = (byte)step;
            this.next[this.size] = this.head[a];
            this.head[a] = this.size++;
        }

        boolean steepen(int a) {
            boolean any = false;
            for (int k = this.head[a]; k >= 0; k = this.next[k]) {
                if (this.step[k] < 2) {
                    this.step[k] = 2;
                    this.step[k ^ 1] = 2;
                    any = true;
                }
            }

            return any;
        }

        /** sign > 0: h[x] = min(h[y] + уклон по пути); sign < 0: h[x] = max(h[y] − уклон по пути). */
        void spread(int[] h, int sign) {
            IntArrayFIFOQueue q = new IntArrayFIFOQueue();
            boolean[] in = new boolean[h.length];
            for (int i = 0; i < h.length; i++) {
                q.enqueue(i);
                in[i] = true;
            }

            while (!q.isEmpty()) {
                int x = q.dequeueInt();
                in[x] = false;
                for (int k = this.head[x]; k >= 0; k = this.next[k]) {
                    int y = this.to[k];
                    int c = h[x] + sign * this.step[k];
                    if (sign > 0 ? c < h[y] : c > h[y]) {
                        h[y] = c;
                        if (!in[y]) {
                            in[y] = true;
                            q.enqueue(y);
                        }
                    }
                }
            }
        }
    }

    /**
     * Где дорога идёт высоко над землёй (овраг, склон), вместо земляной стены-столба — мост на опорах:
     * такой же, как через реку. Переезды остаются на насыпи путей.
     */
    public static void viaducts(RoadNet net, Map<Integer, byte[]> fixed, RoadTerrain t, LongOpenHashSet dirty) {
        for (RoadNet.Edge e : net.edges) {
            int n = e.n();
            int[] x = new int[n];
            int[] z = new int[n];
            for (int i = 0; i < n; i++) {
                x[i] = (int)Math.floor(e.xs[i]);
                z[i] = (int)Math.floor(e.zs[i]);
            }

            t.prefetch(x, z, n);
            byte[] fx = fixed.get(e.id);
            boolean[] high = new boolean[n];
            for (int i = 0; i < n; i++) {
                high[i] = e.kind[i] == 0 && e.top(i) - (t.surface(x[i], z[i]) - t.depth(x[i], z[i])) > 5.0;
            }

            // у площадей и парковок — на земле; развилка в воздухе — часть моста (все её дороги там тоже мосты)
            int groundA = joint(net.node(e.a)) ? 0 : 10;
            int groundB = joint(net.node(e.b)) ? 0 : 10;
            // короткие просветы между высокими местами — тоже мост
            int last = -1;
            for (int i = 0; i < n; i++) {
                if (high[i]) {
                    if (last >= 0 && i - last < 12) {
                        Arrays.fill(high, last, i, true);
                    }

                    last = i;
                }
            }

            for (int i = 0; i < n; i++) {
                boolean ground = i < groundA || i >= n - groundB;
                if (high[i] && (ground || e.kind[i] != 0 || fx != null && crossing(fx, i, 5))) {
                    high[i] = false;
                }
            }

            for (int i = 0; i < n; i++) {
                if (high[i]) {
                    int j = i;
                    while (j + 1 < n && high[j + 1]) {
                        j++;
                    }

                    if (j - i >= 7) {
                        for (int k = i; k <= j; k++) {
                            e.kind[k] = 1;
                        }

                        mark(dirty, e, i, j);
                    }

                    i = j;
                }
            }
        }
    }

    private static boolean joint(RoadNet.Node n) {
        return n != null && (n.type == 8 || n.type == 9 || n.type == 10);
    }

    private static boolean crossing(byte[] fx, int i, int r) {
        for (int k = Math.max(0, i - r); k <= Math.min(fx.length - 1, i + r); k++) {
            if (fx[k] == 2) {
                return true;
            }
        }

        return false;
    }

    /** Сколько точек у конца дороги обязаны быть ровными (площадь города, парковка). */
    private static int flat(RoadNet.Node n) {
        if (n == null) {
            return 0;
        }

        return n.type == 0 ? 12 : (RoadPlaces.hasParking(n.type) ? 4 : 0);
    }

    static void mark(LongOpenHashSet dirty, RoadNet.Edge e, int i0, int i1) {
        double r = e.width() / 2.0 + 11.0;
        for (int i = i0; i <= i1; i++) {
            for (int cx = Mth.floor((e.xs[i] - r) / 16.0); cx <= Mth.floor((e.xs[i] + r) / 16.0); cx++) {
                for (int cz = Mth.floor((e.zs[i] - r) / 16.0); cz <= Mth.floor((e.zs[i] + r) / 16.0); cz++) {
                    dirty.add(ChunkPos.asLong(cx, cz));
                }
            }
        }
    }

    /** Точки через блок: после сдвига дороги вбок от путей соседние точки не должны разъезжаться (иначе в асфальте дыра). */
    public static byte[] resample(RoadNet.Edge e, byte[] fixed) {
        int n = e.n();
        List<float[]> p = new ArrayList<>();
        List<Byte> fx = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                double d = Math.hypot(e.xs[i] - e.xs[i - 1], e.zs[i] - e.zs[i - 1]);
                int parts = (int)Math.ceil(d / 1.25);
                for (int k = 1; k < parts; k++) {
                    float f = (float)k / parts;
                    p.add(new float[]{e.xs[i - 1] + (e.xs[i] - e.xs[i - 1]) * f, e.zs[i - 1] + (e.zs[i] - e.zs[i - 1]) * f,
                        e.ys[i - 1] + (e.ys[i] - e.ys[i - 1]) * f, e.kind[i]});
                    fx.add((byte)Math.min(fixed[i], fixed[i - 1]));
                }
            }

            p.add(new float[]{e.xs[i], e.zs[i], e.ys[i], e.kind[i]});
            fx.add(fixed[i]);
        }

        int m = p.size();
        if (m == n) {
            return fixed;
        }

        e.xs = new float[m];
        e.zs = new float[m];
        e.ys = new short[m];
        e.kind = new byte[m];
        byte[] out = new byte[m];
        for (int i = 0; i < m; i++) {
            float[] q = p.get(i);
            e.xs[i] = q[0];
            e.zs[i] = q[1];
            e.ys[i] = (short)Math.round(q[2]);
            e.kind[i] = (byte)q[3];
            out[i] = fx.get(i);
        }

        return out;
    }

    // ===================== проверка (аудит и автотесты) =====================

    /** Все нестыковки сети: разрывы, ступени больше полублока, концы дорог мимо узла. Пусто — всё сходится. */
    public static List<String> problems(RoadNet net) {
        List<String> out = new ArrayList<>();
        Map<Integer, float[]> at = new HashMap<>();
        Map<Integer, Integer> h = new HashMap<>();
        for (RoadNet.Edge e : net.edges) {
            for (int i = 1; i < e.n(); i++) {
                double d = Math.hypot(e.xs[i] - e.xs[i - 1], e.zs[i] - e.zs[i - 1]);
                if (d > 2.5) {
                    out.add(String.format(java.util.Locale.ROOT, "разрыв %.1f бл в дороге %d у %.0f,%.0f", d, e.id, e.xs[i], e.zs[i]));
                }

                if (Math.abs(e.ys[i] - e.ys[i - 1]) > 1) {
                    out.add(String.format(java.util.Locale.ROOT, "ступень %.1f бл в дороге %d (вид %d) у %.0f,%.0f", Math.abs(e.ys[i] - e.ys[i - 1]) / 2.0, e.id, e.kind[i], e.xs[i], e.zs[i]));
                }
            }

            for (int end = 0; end < 2; end++) {
                int id = end == 0 ? e.a : e.b;
                int i = end == 0 ? 0 : e.n() - 1;
                float[] p = at.putIfAbsent(id, new float[]{e.xs[i], e.zs[i]});
                Integer y = h.putIfAbsent(id, (int)e.ys[i]);
                RoadNet.Node nd = net.node(id);
                String name = nd == null ? "?" : RoadNet.typeName(nd.type) + " " + nd.name;
                if (p != null && Math.hypot(p[0] - e.xs[i], p[1] - e.zs[i]) > 1.5) {
                    out.add(String.format(java.util.Locale.ROOT, "дорога %d не доходит %.1f бл до узла «%s» у %.0f,%.0f", e.id, Math.hypot(p[0] - e.xs[i], p[1] - e.zs[i]), name, p[0], p[1]));
                }

                if (nd != null && RoadPlaces.hasParking(nd.type) && Math.abs(nd.y * 2 - e.ys[i]) > 1) {
                    out.add(String.format(java.util.Locale.ROOT, "стоянка «%s» на высоте %d, а дорога приходит на %.1f у %.0f,%.0f", name, nd.y, e.top(i), e.xs[i], e.zs[i]));
                }

                if (y != null && Math.abs(y - e.ys[i]) > 1) {
                    out.add(String.format(java.util.Locale.ROOT, "перепад %.1f бл на узле «%s» у %.0f,%.0f", Math.abs(y - e.ys[i]) / 2.0, name, e.xs[i], e.zs[i]));
                }
            }
        }

        return out;
    }
}

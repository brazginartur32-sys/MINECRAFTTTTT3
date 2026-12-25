package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.road.RoadNet;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class RailCrossings {
    private static Long2IntOpenHashMap cells = new Long2IntOpenHashMap();
    private static List<int[]> gates = new ArrayList<>();
    private static LongOpenHashSet chunks = new LongOpenHashSet();
    private static boolean indexed;
    private static int indexedVersion = Integer.MIN_VALUE;
    private static int crossings;

    private RailCrossings() {
    }

    public static void reset() {
        cells = new Long2IntOpenHashMap();
        gates = new ArrayList<>();
        chunks = new LongOpenHashSet();
        indexed = false;
        indexedVersion = Integer.MIN_VALUE;
    }

    public static boolean indexed() {
        return indexed;
    }

    public static int crossTop(int x, int z) {
        return cells.getOrDefault(key(x, z), Integer.MIN_VALUE);
    }

    public static int count() {
        return crossings;
    }

    static long key(int x, int z) {
        return (long)x << 32 | z & 4294967295L;
    }

    static double zone(RailRoute r, double s) {
        if (!(s < 2.0) && !(s > r.length - 2.0) && RailSpans.into(s) < 0) {
            if ((RailSpans.dry() || !(Math.abs(s - r.river) < r.riverWidth / 2.0 + 45.0))
                && !(Math.abs(s - r.gorge) < r.gorgeWidth / 2.0 + 35.0)
                && (!(s > r.tunnelFrom - 160) || !(s < r.tunnelTo + 160))) {
                RailRoute.Stop end = r.stops[r.stops.length - 1];
                if (s > end.s() - 112.0 - 40.0) {
                    return -1.0;
                }

                for (RailRoute.Stop st : r.stops) {
                    if (Math.abs(s - st.s()) <= 43.0) {
                        return 11.0;
                    }
                }

                return 6.7;
            } else {
                return -1.0;
            }
        } else {
            return -1.0;
        }
    }

    /** Свободная высота от дороги до низа моста. */
    private static final double HEADROOM = 8.0;

    /**
     * Дороги у виадуков. Дорога, которая пересекает линию поперёк и идёт достаточно низко, проходит под мостом: запоминаем, где не
     * ставить опоры. Возвращает первое место {от, до}, где так не выходит (вдоль путей, развилка, мало высоты), или null.
     */
    static double[] underpasses(RoadNet net, RailRoute r) {
        RailCrossings.Grid g = new RailCrossings.Grid(r);
        List<Integer> passes = new ArrayList<>();
        for (RoadNet.Edge e : net.edges) {
            int n = e.n();
            double half = e.width() / 2.0;
            double[][] at = new double[n][];
            for (int i = 0; i < n; i++) {
                double[] p = e.kind[i] == 3 ? null : g.place(e.xs[i], e.zs[i], 60.0);
                if (p != null && p[1] > -13.0 - half && p[1] < 46.0 + half && RailSpans.near(p[0], 16.0)) {
                    at[i] = p;
                }
            }

            for (int i = 0; i < n; i++) {
                if (at[i] == null) {
                    continue;
                }

                int j = i;
                double from = at[i][0];
                double to = at[i][0];
                boolean ok = true;
                for (int m = i; m < n && at[m] != null; m++) {
                    j = m;
                    double s = at[m][0];
                    float[] d = e.dir(m);
                    for (int side = -1; side <= 1; side++) {
                        double[] p = g.place(e.xs[m] - d[1] * side * (half + 2.0), e.zs[m] + d[0] * side * (half + 2.0), 70.0);
                        if (p != null) {
                            from = Math.min(from, p[0]);
                            to = Math.max(to, p[0]);
                        }
                    }

                    double bed = Math.floor(r.at(Mth.clamp(s, 0.0, r.length))[1]) - 1.0;
                    double under = Math.min(bed - 1.0, RailRoad.top(r, s) - 2.0);
                    ok &= e.top(m) <= under - HEADROOM && RailSpans.into(s) >= bed - e.top(m) + 3.0;
                }

                double v0 = Math.min(at[i][1], at[j][1]);
                double v1 = Math.max(at[i][1], at[j][1]);
                ok &= i > 0 && j < n - 1 && v0 < -9.0 && v1 > 42.0 && to - from <= 120.0;
                if (!ok) {
                    double s = (at[i][0] + at[j][0]) / 2.0;
                    int m = (i + j) / 2;
                    com.mavmavcat.domkredit.DomKredit.LOGGER.info(
                        "Электричка: насыпь вместо виадука {}…{}: дорога {} точки {}–{} из {}, поперёк {}…{}, высота {}…{}…{}, путь {}, до конца виадука {}",
                        (int)from, (int)to, e.id, i, j, n, (int)v0, (int)v1, e.top(i), e.top(m), e.top(j), (int)r.at(Mth.clamp(s, 0.0, r.length))[1], RailSpans.into(s));
                    return new double[]{from - 30.0, to + 30.0};
                }

                passes.add((int)Math.floor(from));
                passes.add((int)Math.ceil(to));
                i = j;
            }
        }

        RailSpans.passes(RailSpans.array(passes));
        return null;
    }

    static int railTop2(double yr) {
        int f = Mth.floor(yr);
        return 2 * f + (yr - f >= 0.55 ? 1 : 0);
    }

    public static LongOpenHashSet adjust(RoadNet net, RailRoute r, com.mavmavcat.domkredit.road.RoadTerrain t) {
        RailCrossings.Grid g = new RailCrossings.Grid(r);
        LongOpenHashSet dirty = new LongOpenHashSet();
        java.util.Map<Integer, byte[]> pins = new java.util.HashMap<>();

        for (RoadNet.Edge e : net.edges) {
            int n = e.n();
            if (n >= 3) {
                double half = e.width() / 2.0;
                RoadNet.Edge source = copy(e);
                boolean ground = overWater(g, r, e, half);
                double[] s = new double[n];
                double[] v = new double[n];
                double[] zn = new double[n];
                boolean[] in = new boolean[n];
                int[] band = new int[n];
                Arrays.fill(band, Integer.MIN_VALUE);
                boolean any = false;

                for (int i = 0; i < n; i++) {
                    double[] p = g.place(e.xs[i], e.zs[i]);
                    if (p != null) {
                        s[i] = p[0];
                        v[i] = p[1];
                        zn[i] = zone(r, p[0]);
                        in[i] = zn[i] >= 0.0 && Math.abs(p[1]) <= zn[i] + half + 1.0 && e.kind[i] == 0;
                        any |= in[i];
                        if (!in[i] && zn[i] >= 0.0 && e.kind[i] == 0 && RailRoad.on(r, p[0]) && p[1] > 0.0 && p[1] <= 44.0 + half + 1.0) {
                            double v0 = zn[i] + half + 1.0;
                            double v1 = 32.0 - half - 1.0;
                            int a2 = railTop2(r.at(Mth.clamp(p[0], 0.0, r.length))[1]);
                            int b2 = RailRoad.top2(r, p[0]);
                            double f = Mth.clamp((p[1] - v0) / Math.max(1.0, v1 - v0), 0.0, 1.0);
                            band[i] = (int)Math.round(a2 + (b2 - a2) * f);
                            any = true;
                        }
                    }
                }

                if (any) {
                    RoadNet.Edge before = source;
                    boolean moved = false;
                    byte[] fixed = new byte[n];
                    boolean changed = ground;

                    for (int i = 0; i < n; i++) {
                        if (band[i] != Integer.MIN_VALUE) {
                            fixed[i] = 1;
                            if (e.ys[i] != band[i]) {
                                e.ys[i] = (short)band[i];
                                changed = true;
                            }
                        }
                    }

                    for (int i = 0; i < n; i++) {
                        if (in[i]) {
                            int j = i;

                            while (j + 1 < n && in[j + 1]) {
                                j++;
                            }

                            boolean cross = false;
                            double minAv = Double.MAX_VALUE;

                            for (int m = i; m <= j; m++) {
                                minAv = Math.min(minAv, Math.abs(v[m]));
                                if (m > i && Math.signum(v[m]) != Math.signum(v[m - 1])) {
                                    cross = true;
                                }
                            }

                            // у самой развилки дорогу вбок не тянем: узел общий с другими дорогами, и стык бы разъехался
                            cross |= minAv <= 4.7 + half || i <= 15 || j >= n - 16;
                            if (cross) {
                                for (int m = i; m <= j; m++) {
                                    short y2 = (short)railTop2(r.at(Mth.clamp(s[m], 0.0, r.length))[1]);
                                    fixed[m] = 2;
                                    if (e.ys[m] != y2) {
                                        e.ys[m] = y2;
                                        changed = true;
                                    }
                                }
                            } else {
                                int blend = 14;

                                for (int m = Math.max(1, i - blend); m <= Math.min(n - 2, j + blend); m++) {
                                    double wgt = m < i ? 1.0 - (double)(i - m) / (blend + 1) : (m > j ? 1.0 - (double)(m - j) / (blend + 1) : 1.0);
                                    double target = zone(r, s[m]) < 0.0 ? 0.0 : zone(r, s[m]) + half + 2.0;
                                    double av = Math.abs(v[m]);
                                    if (!(av >= target) && !(target <= 0.0)) {
                                        double[] f = r.dir((int)Mth.clamp(Math.round(s[m]), 0L, r.n - 1));
                                        double sign = v[m] >= 0.0 ? 1.0 : -1.0;
                                        double d = (target - av) * sign * wgt;
                                        e.xs[m] = e.xs[m] + (float)(-f[1] * d);
                                        e.zs[m] = e.zs[m] + (float)(f[0] * d);
                                        moved = true;
                                        changed = true;
                                    }
                                }
                            }

                            i = j;
                        }
                    }

                    pins.put(e.id, fixed);
                    if (changed) {
                        // старый асфальт убираем и при смене одной только высоты — иначе он остаётся висеть на столбах
                        net.old.add(before);

                        for (int i = 0; i < n; i++) {
                            if (e.ys[i] != before.ys[i] || e.kind[i] != before.kind[i] || e.xs[i] != before.xs[i] || e.zs[i] != before.zs[i]) {
                                double rr = half + 11.0;

                                for (int cx = Mth.floor((e.xs[i] - rr) / 16.0); cx <= Mth.floor((e.xs[i] + rr) / 16.0); cx++) {
                                    for (int cz = Mth.floor((e.zs[i] - rr) / 16.0); cz <= Mth.floor((e.zs[i] + rr) / 16.0); cz++) {
                                        dirty.add(ChunkPos.asLong(cx, cz));
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        for (RoadNet.Edge e : net.edges) {
            byte[] fx = pins.get(e.id);
            if (fx != null && fx.length == e.n()) {
                pins.put(e.id, com.mavmavcat.domkredit.road.RoadJoints.resample(e, fx));
            }
        }

        // высоты — сразу на всю сеть: переезды и трасса до КПП заданы, развилки у всех дорог общие
        dirty.addAll(com.mavmavcat.domkredit.road.RoadJoints.solve(net, pins));
        com.mavmavcat.domkredit.road.RoadJoints.viaducts(net, pins, t, dirty);
        return dirty;
    }

    /**
     * Дорога подходит к путям мостиком через воду. Путь здесь идёт по насыпи, поэтому и дорога у переезда — насыпь:
     * иначе мостик упирался бы в пути на своей высоте. Возвращает, поменялось ли что-нибудь.
     */
    private static boolean overWater(RailCrossings.Grid g, RailRoute r, RoadNet.Edge e, double half) {
        int n = e.n();
        boolean changed = false;
        for (int i = 0; i < n; i++) {
            if (e.kind[i] != 1 && e.kind[i] != 2) {
                continue;
            }

            double[] p = g.place(e.xs[i], e.zs[i]);
            double zn = p == null ? -1.0 : zone(r, p[0]);
            if (zn >= 0.0 && (Math.abs(p[1]) <= zn + half + 3.0 || RailRoad.on(r, p[0]) && p[1] > 0.0 && p[1] <= 44.0 + half + 3.0)) {
                e.kind[i] = 0;
                changed = true;
            }
        }

        // огрызок мостика короче восьми блоков смысла не имеет
        for (int i = 0; changed && i < n; i++) {
            int j = i;
            while (j < n && e.kind[j] == e.kind[i]) {
                j++;
            }

            if (e.kind[i] == 1 && j - i < 8) {
                for (int m = i; m < j; m++) {
                    e.kind[m] = 0;
                }
            }

            i = j - 1;
        }

        return changed;
    }

    private static RoadNet.Edge copy(RoadNet.Edge e) {
        RoadNet.Edge o = new RoadNet.Edge();
        o.id = e.id;
        o.a = e.a;
        o.b = e.b;
        o.cls = e.cls;
        o.xs = (float[])e.xs.clone();
        o.zs = (float[])e.zs.clone();
        o.ys = (short[])e.ys.clone();
        o.kind = (byte[])e.kind.clone();
        return o;
    }

    public static LongOpenHashSet index(RoadNet net, RailRoute r) {
        RailCrossings.Grid g = new RailCrossings.Grid(r);
        Long2IntOpenHashMap c = new Long2IntOpenHashMap();
        List<int[]> gs = new ArrayList<>();
        LongOpenHashSet ch = new LongOpenHashSet();
        int no = 0;

        for (RoadNet.Edge e : net.edges) {
            int n = e.n();
            double half = e.width() / 2.0;
            boolean[] in = new boolean[n];
            double[] v = new double[n];
            double[] zn = new double[n];

            for (int i = 0; i < n; i++) {
                double[] p = g.place(e.xs[i], e.zs[i]);
                if (p != null) {
                    v[i] = p[1];
                    zn[i] = zone(r, p[0]);
                    in[i] = zn[i] >= 0.0 && Math.abs(p[1]) <= zn[i] + half + 1.0 && e.kind[i] == 0;
                }
            }

            for (int i = 0; i < n; i++) {
                if (in[i]) {
                    int j = i;

                    while (j + 1 < n && in[j + 1]) {
                        j++;
                    }

                    for (int m = i; m <= j; m++) {
                        float[] d = e.dir(m);

                        for (double o = -half - 0.5; o <= half + 0.5 + 1.0E-6; o += 0.35) {
                            for (double a = -0.5; a <= 0.5; a += 0.5) {
                                int x = Mth.floor(e.xs[m] - d[1] * o + d[0] * a);
                                int z = Mth.floor(e.zs[m] + d[0] * o + d[1] * a);
                                double[] p = g.place(x + 0.5, z + 0.5);
                                if (p != null && !(zone(r, p[0]) < 0.0) && !(Math.abs(p[1]) > zone(r, p[0]) + 0.5)) {
                                    long k = key(x, z);
                                    if (!c.containsKey(k)) {
                                        c.put(k, e.ys[m]);
                                        ch.add(ChunkPos.asLong(x >> 4, z >> 4));
                                    }
                                }
                            }
                        }
                    }

                    no++;

                    for (int end = 0; end < 2; end++) {
                        int best = -1;
                        double bd = Double.MAX_VALUE;

                        for (int m = i; m <= j; m++) {
                            double want = zn[m] - 0.8;
                            if (end == 0 ? m <= (i + j) / 2 : m >= (i + j) / 2) {
                                double dd = Math.abs(Math.abs(v[m]) - want);
                                if (dd < bd) {
                                    bd = dd;
                                    best = m;
                                }
                            }
                        }

                        if (best >= 0) {
                            float[] d = e.dir(best);
                            double out = end == 0 ? -1.0 : 1.0;
                            float yaw = (float)Math.toDegrees(Math.atan2(-d[0] * out, d[1] * out));

                            for (int side = -1; side <= 1; side += 2) {
                                double o = side * (half + 1.2);
                                int x = Mth.floor(e.xs[best] - d[1] * o);
                                int z = Mth.floor(e.zs[best] + d[0] * o);
                                double[] p = g.place(x + 0.5, z + 0.5);
                                if (p != null && !(zone(r, p[0]) < 0.0) && !(Math.abs(p[1]) > zone(r, p[0])) && !(Math.abs(p[1]) < 4.6)) {
                                    gs.add(new int[]{x, z, Math.round(yaw * 10.0F), no});
                                    ch.add(ChunkPos.asLong(x >> 4, z >> 4));
                                }
                            }
                        }
                    }

                    i = j;
                }
            }
        }

        cells = c;
        gates = gs;
        chunks = ch;
        crossings = no;
        indexed = true;
        indexedVersion = net.version;
        return ch;
    }

    public static int indexedVersion() {
        return indexedVersion;
    }

    public static LongOpenHashSet chunks() {
        return chunks;
    }

    static void deck(ServerLevel level, int x, int z, int top2, double yr, double av, MutableBlockPos pos) {
        int t2 = av <= 5.7 ? Math.min(top2, railTop2(yr)) : top2;
        boolean slab = (t2 & 1) != 0;
        int full = (slab ? (t2 - 1) / 2 : t2 / 2) - 1;

        for (int y = full - 3; y < full; y++) {
            pos.set(x, y, z);
            BlockState cur = level.getBlockState(pos);
            if (cur.isAir() || cur.canBeReplaced() || cur.liquid()) {
                RailBuilder.put(level, pos, Blocks.STONE.defaultBlockState(), 2);
            }
        }

        pos.set(x, full, z);
        RailBuilder.put(level, pos, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 2);
        int from = full + 1;
        if (slab) {
            pos.set(x, full + 1, z);
            RailBuilder.put(level, pos, Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), 2);
            from = full + 2;
        }

        for (int y = from; y <= full + 7; y++) {
            pos.set(x, y, z);
            if (!level.getBlockState(pos).isAir()) {
                RailBuilder.put(level, pos, Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    static void gates(ServerLevel level, int cx, int cz, MutableBlockPos pos) {
        for (int[] gt : gates) {
            if (gt[0] >> 4 == cx && gt[1] >> 4 == cz) {
                int x = gt[0];
                int z = gt[1];
                int y0 = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);

                for (int h = 0; h < 4; h++) {
                    pos.set(x, y0 + h, z);
                    RailBuilder.put(level, pos, (h & 1) == 0 ? Blocks.RED_NETHER_BRICK_WALL.defaultBlockState() : Blocks.DIORITE_WALL.defaultBlockState(), 3);
                }

                pos.set(x, y0 + 4, z);
                RailBuilder.put(level, pos, Blocks.REDSTONE_LAMP.defaultBlockState(), 2);
                float yaw = gt[2] / 10.0F;
                int rot = Math.floorMod(Math.round((yaw + 180.0F) / 22.5F), 16);
                double fx = -Math.sin(Math.toRadians(yaw));
                double fz = Math.cos(Math.toRadians(yaw));
                BlockPos sp = new BlockPos(x + (int)Math.round(fx), y0, z + (int)Math.round(fz));
                if (level.getBlockState(sp).isAir() && !level.getBlockState(sp.below()).isAir()) {
                    RailBuilder.put(level, sp, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rot), 3);
                    if (level.getBlockEntity(sp) instanceof SignBlockEntity sb) {
                        sb.setText(
                            sb.getFrontText()
                                .setMessage(0, Component.literal("ЖЕЛЕЗНОДОРОЖНЫЙ"))
                                .setMessage(1, Component.literal("ПЕРЕЕЗД"))
                                .setMessage(2, Component.literal("Пропусти поезд!")),
                            true
                        );
                        sb.setChanged();
                    }
                }
            }
        }
    }

    public static int cellCount() {
        return cells.size();
    }

    private static final class Grid {
        final Long2ObjectOpenHashMap<IntArrayList> m = new Long2ObjectOpenHashMap<>();
        final RailRoute r;

        Grid(RailRoute r) {
            this.r = r;

            for (int k = 0; k < r.n; k += 2) {
                this.m.computeIfAbsent(ChunkPos.asLong(Mth.floor(r.x[k]) >> 5, Mth.floor(r.z[k]) >> 5), q -> new IntArrayList()).add(k);
            }
        }

        double[] place(double x, double z) {
            return this.place(x, z, 40.0);
        }

        /** Место относительно пути {s, v, k}; null — дальше reach блоков. */
        double[] place(double x, double z, double reach) {
            int cx = Mth.floor(x) >> 5;
            int cz = Mth.floor(z) >> 5;
            int best = -1;
            double bd = reach * reach;
            int cells = (int)Math.ceil(reach / 32.0);
            if (reach == 40.0) {
                cells = 1;
            }

            for (int dx = -cells; dx <= cells; dx++) {
                for (int dz = -cells; dz <= cells; dz++) {
                    IntArrayList ks = this.m.get(ChunkPos.asLong(cx + dx, cz + dz));
                    if (ks != null) {
                        for (int i = 0; i < ks.size(); i++) {
                            int k = ks.getInt(i);
                            double d = (this.r.x[k] - x) * (this.r.x[k] - x) + (this.r.z[k] - z) * (this.r.z[k] - z);
                            if (d < bd) {
                                bd = d;
                                best = k;
                            }
                        }
                    }
                }
            }

            if (best < 0) {
                return null;
            }

            best = this.r.nearest(x, z, best, 2);
            double[] f = this.r.dir(best);
            double ddx = x - this.r.x[best];
            double ddz = z - this.r.z[best];
            return new double[]{best + ddx * f[0] + ddz * f[1], ddx * -f[1] + ddz * f[0], best};
        }
    }
}

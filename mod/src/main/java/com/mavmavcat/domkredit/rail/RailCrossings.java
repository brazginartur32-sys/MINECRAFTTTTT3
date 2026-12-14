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
        if (!(s < 2.0) && !(s > r.length - 2.0)) {
            if (!(Math.abs(s - r.river) < r.riverWidth / 2.0 + 45.0)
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

    static int railTop2(double yr) {
        int f = Mth.floor(yr);
        return 2 * f + (yr - f >= 0.55 ? 1 : 0);
    }

    public static LongOpenHashSet adjust(RoadNet net, RailRoute r) {
        RailCrossings.Grid g = new RailCrossings.Grid(r);
        LongOpenHashSet dirty = new LongOpenHashSet();

        for (RoadNet.Edge e : net.edges) {
            int n = e.n();
            if (n >= 3) {
                double half = e.width() / 2.0;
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
                    RoadNet.Edge before = copy(e);
                    boolean moved = false;
                    boolean[] fixed = new boolean[n];
                    boolean changed = false;

                    for (int i = 0; i < n; i++) {
                        if (band[i] != Integer.MIN_VALUE) {
                            fixed[i] = true;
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

                            cross |= minAv <= 4.7 + half || i == 0 || j == n - 1;
                            if (cross) {
                                for (int m = i; m <= j; m++) {
                                    short y2 = (short)railTop2(r.at(Mth.clamp(s[m], 0.0, r.length))[1]);
                                    fixed[m] = true;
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

                    if (changed) {
                        smooth(e.ys, fixed);
                        if (moved) {
                            net.old.add(before);
                        }

                        for (int i = 0; i < n; i++) {
                            if (e.ys[i] != before.ys[i] || e.xs[i] != before.xs[i] || e.zs[i] != before.zs[i]) {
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

        return dirty;
    }

    static void smooth(short[] ys, boolean[] fixed) {
        int n = ys.length;
        int[] near = new int[n];
        Arrays.fill(near, Integer.MAX_VALUE);

        for (int i = 0; i < n; i++) {
            if (fixed[i]) {
                near[i] = 0;
            } else if (i > 0 && near[i - 1] != Integer.MAX_VALUE) {
                near[i] = near[i - 1] + 1;
            }
        }

        for (int i = n - 2; i >= 0; i--) {
            if (near[i + 1] != Integer.MAX_VALUE) {
                near[i] = Math.min(near[i], near[i + 1] + 1);
            }
        }

        for (int pass = 0; pass < 2; pass++) {
            for (int i = 1; i < n; i++) {
                if (!fixed[i]) {
                    int lo = ys[i - 1] - 1;
                    int hi = ys[i - 1] + 1;
                    if (i >= 2 && near[i] <= 40) {
                        lo = Math.max(lo, ys[i - 2] - 1);
                        hi = Math.min(hi, ys[i - 2] + 1);
                    }

                    ys[i] = (short)Mth.clamp(ys[i], lo, hi);
                }
            }

            for (int i = n - 2; i >= 0; i--) {
                if (!fixed[i]) {
                    int lo = ys[i + 1] - 1;
                    int hi = ys[i + 1] + 1;
                    if (i <= n - 3 && near[i] <= 40) {
                        lo = Math.max(lo, ys[i + 2] - 1);
                        hi = Math.min(hi, ys[i + 2] + 1);
                    }

                    ys[i] = (short)Mth.clamp(ys[i], lo, hi);
                }
            }
        }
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
            int cx = Mth.floor(x) >> 5;
            int cz = Mth.floor(z) >> 5;
            int best = -1;
            double bd = 1600.0;

            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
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

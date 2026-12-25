package com.mavmavcat.domkredit.rail;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

public final class RailRoad {
    public static final double V = 38.0;
    public static final double HALF = 3.5;
    static final double EDGE = 6.0;
    static final int TUNNEL_H = 6;
    private static final BlockState ASPHALT = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState ASPHALT_SLAB = Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    private static final BlockState MARK = Blocks.SMOOTH_QUARTZ.defaultBlockState();
    private static final BlockState MARK_SLAB = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    private static double[] tunnelCache;
    private static RailRoute tunnelRoute;

    private RailRoad() {
    }

    public static double from(RailRoute r) {
        return r.stops[0].s() - 20.0 - 10.0;
    }

    public static double border(RailRoute r) {
        for (RailRoute.Stop st : r.stops) {
            if (st.kind() == 2) {
                return st.s();
            }
        }

        return r.length / 2.0;
    }

    public static double to(RailRoute r) {
        return r.stops[r.stops.length - 1].s() - 40.0;
    }

    public static boolean on(RailRoute r, double s) {
        return s >= from(r) && s <= to(r);
    }

    static boolean strip(RailRoute r, RailBuilder.Place pl, double extra) {
        return on(r, pl.s()) && Math.abs(pl.v() - 38.0) <= 6.0 + extra;
    }

    static double cityCore(RailRoute r) {
        return r.stops[r.stops.length - 1].s() - 112.0 - 16.0;
    }

    public static int top(RailRoute r, double s) {
        double yr = r.at(Mth.clamp(s, 0.0, r.length))[1];
        int base = Mth.floor(yr + 1.25);
        double c = cityCore(r);
        if (s > c - 60.0) {
            int g = Mth.floor(r.at(r.stops[r.stops.length - 1].s())[1] + 1.25);
            double f = Mth.clamp((s - (c - 60.0)) / 60.0, 0.0, 1.0);
            return (int)Math.round(base + (g - base) * f);
        } else {
            return base;
        }
    }

    public static int top2(RailRoute r, double s) {
        int t = top(r, s);
        // весь промежуток, а не только его край: на гребне холма верхний ряд бывает уже полутора блоков, и вместо
        // двух полуступеней поперёк трассы вставал целый блок
        for (int k = 1; k <= 6; k++) {
            if (top(r, s + k * 0.25) > t || top(r, s - k * 0.25) > t) {
                return 2 * t + 1;
            }
        }

        return 2 * t;
    }

    static boolean bridge(RailRoute r, double s, double x, double z) {
        if (RailSpans.into(s) >= 0) {
            return true;
        }

        double[] ruw = RailBuilder.riverUW(r, x, z);
        if (!RailSpans.dry() && Math.abs(ruw[0]) < 320.0 && Math.abs(ruw[1]) < r.riverWidth / 2.0 + 16.0) {
            return true;
        }

        double[] guw = RailBuilder.gorgeUW(r, x, z);
        return Math.abs(guw[0]) < 200.0 && Math.abs(guw[1]) < r.gorgeWidth / 2.0 + 4.0;
    }

    static double[] tunnel(RailRoute r) {
        if (tunnelRoute != r) {
            double mid = (r.tunnelFrom + r.tunnelTo) / 2.0;
            double a = mid;
            double b = mid;

            while (a > r.tunnelFrom - 160 && cover(r, a - 1.0) > 7) {
                a--;
            }

            while (b < r.tunnelTo + 160 && cover(r, b + 1.0) > 7) {
                b++;
            }

            tunnelCache = cover(r, mid) > 7 ? new double[]{a, b} : new double[]{1.0, 0.0};
            tunnelRoute = r;
        }

        return tunnelCache;
    }

    private static int cover(RailRoute r, double s) {
        int k = (int)Mth.clamp(Math.round(s), 0L, r.n - 1);
        double yr = r.at(s)[1];
        int m = RailBuilder.mountainTop(r, new RailBuilder.Place(s, 38.0, k), yr);
        return m <= 0 ? 0 : m - top(r, s);
    }

    static boolean inTunnel(RailRoute r, double s) {
        double[] t = tunnel(r);
        return s >= t[0] && s <= t[1];
    }

    static int mountain(RailRoute r, RailBuilder.Place pl, int mountain) {
        if (mountain > 0 && on(r, pl.s()) && !inTunnel(r, pl.s())) {
            double ad = Math.abs(pl.v() - 38.0);
            return ad > 80.0 ? mountain : Math.min(mountain, top(r, pl.s()) - 1 + (int)Math.round(Math.max(0.0, ad - 6.0) * 1.1));
        } else {
            return mountain;
        }
    }

    static boolean underStation(RailRoute r, RailBuilder.Place pl) {
        RailRoute.Stop home = r.stops[0];
        if (Math.abs(pl.s() - home.s()) <= 25.0 && pl.v() > 0.0 && pl.v() <= 34.0) {
            return true;
        }

        double b = border(r);
        return Math.abs(pl.s() - b) <= 20.0 && pl.v() > 0.0 && pl.v() <= 20.5;
    }

    static int target(RailRoute r, RailBuilder.Place pl, int bed, int nat, double corridor) {
        if (on(r, pl.s()) && !(pl.v() <= 9.0) && !underStation(r, pl) && !(pl.s() > cityCore(r) - 2.0)) {
            int rt = top(r, pl.s());
            double dv = pl.v() - 38.0;
            double ad = Math.abs(dv);
            int t;
            if (ad <= 6.0) {
                t = rt - 1;
            } else if (dv < 0.0) {
                double f = Mth.clamp((pl.v() - 9.0) / 23.0, 0.0, 1.0);
                t = (int)Math.round(bed - 1 + (rt - 1 - (bed - 1)) * f);
            } else {
                double over = ad - 6.0;
                int formation = rt - 1;
                t = nat > formation ? (int)Math.round(Math.min(nat, formation + over / 2.5)) : (int)Math.round(Math.max(nat, formation - over / 2.0));
            }

            if (pl.v() > corridor) {
                double f = Mth.clamp((pl.v() - corridor) / 24.0, 0.0, 1.0);
                t = (int)Math.round(t + (nat - t) * f);
            }

            return t;
        } else {
            return Integer.MIN_VALUE;
        }
    }

    static void column(ServerLevel level, RailRoute r, int x, int z, RailBuilder.Place pl, MutableBlockPos pos) {
        double s = pl.s();
        double ad = Math.abs(pl.v() - 38.0);
        if (on(r, s) && !(ad > 6.5)) {
            int t2 = top2(r, s);
            boolean slab = (t2 & 1) != 0;
            int full = (slab ? (t2 - 1) / 2 : t2 / 2) - 1;
            int rt = top(r, s);
            boolean asphalt = ad <= 3.5;
            boolean mark = asphalt && (ad < 0.5 && Math.floorMod((int)Math.floor(s / 3.0), 2) == 0 || ad >= 2.5 && ad < 3.5);
            if (inTunnel(r, s) && ad <= 5.0) {
                for (int y = full - 1; y <= rt + 6; y++) {
                    pos.set(x, y, z);
                    int h = y - rt;
                    BlockState want;
                    if (y < full) {
                        want = Blocks.STONE_BRICKS.defaultBlockState();
                    } else if (y == full) {
                        want = ad <= 3.5 ? (mark ? MARK : ASPHALT) : Blocks.STONE_BRICKS.defaultBlockState();
                    } else if (ad <= 4.0 && h < 6) {
                        want = slab && y == full + 1 && ad <= 3.5 ? (mark ? MARK_SLAB : ASPHALT_SLAB) : Blocks.AIR.defaultBlockState();
                    } else if (ad > 4.0 && h == 3 && Math.floorMod((int)Math.round(s), 16) == 0) {
                        want = Blocks.OCHRE_FROGLIGHT.defaultBlockState();
                    } else {
                        want = Math.floorMod((int)Math.round(s), 12) == 0
                            ? Blocks.DEEPSLATE_BRICKS.defaultBlockState()
                            : Blocks.STONE_BRICKS.defaultBlockState();
                    }

                    RailBuilder.put(level, pos, want, 2);
                }
            } else if (bridge(r, s, x + 0.5, z + 0.5) && (asphalt || !joined(x, z, t2))) {
                if (!(ad > 5.0)) {
                    pos.set(x, full - 1, z);
                    RailBuilder.put(level, pos, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP), 2);
                    pos.set(x, full, z);
                    RailBuilder.put(level, pos, asphalt ? (mark ? MARK : ASPHALT) : Blocks.STONE_BRICKS.defaultBlockState(), 2);
                    if (slab && asphalt) {
                        pos.set(x, full + 1, z);
                        RailBuilder.put(level, pos, mark ? MARK_SLAB : ASPHALT_SLAB, 2);
                    }

                    if (!asphalt) {
                        pos.set(x, full + 1, z);
                        RailBuilder.put(level, pos, Blocks.STONE_BRICK_WALL.defaultBlockState(), 3);
                    }

                    if (Math.floorMod((int)Math.round(s), 14) == 0 && ad <= 3.0 && !RailSpans.pass(s, 1.0)) {
                        for (int y = full - 2; y > full - 110; y--) {
                            pos.set(x, y, z);
                            if (RailBuilder.firm(level.getBlockState(pos))) {
                                break;
                            }

                            RailBuilder.put(level, pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
                        }
                    }

                    for (int y = full + (!slab && asphalt ? 1 : 2); y <= full + 6; y++) {
                        pos.set(x, y, z);
                        if (!level.getBlockState(pos).isAir()) {
                            RailBuilder.put(level, pos, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
            } else if (asphalt || joined(x, z, t2)) {
                if (!asphalt) {
                    // обочина трассы, а поперёк идёт обычная дорога: асфальт сходится без полоски травы
                    int f = com.mavmavcat.domkredit.road.RoadService.footprint(x, z) >> 2;
                    slab = (f & 1) != 0;
                    full = (slab ? (f - 1) / 2 : f / 2) - 1;
                }

                for (int y = full - 1; y > full - 14; y--) {
                    pos.set(x, y, z);
                    BlockState cur = level.getBlockState(pos);
                    if (!cur.isAir() && !cur.canBeReplaced() && !cur.liquid()) {
                        break;
                    }

                    RailBuilder.put(level, pos, Blocks.STONE.defaultBlockState(), 2);
                }

                pos.set(x, full, z);
                RailBuilder.put(level, pos, mark ? MARK : ASPHALT, 2);
                if (slab) {
                    pos.set(x, full + 1, z);
                    RailBuilder.put(level, pos, mark ? MARK_SLAB : ASPHALT_SLAB, 2);
                }

                for (int y = full + (slab ? 2 : 1); y <= full + 6; y++) {
                    pos.set(x, y, z);
                    if (!level.getBlockState(pos).isAir()) {
                        RailBuilder.put(level, pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
    }

    /** На обочину трассы выходит обычная дорога примерно той же высоты (мост над трассой и проезд под ней — выше и ниже). */
    private static boolean joined(int x, int z, int top2) {
        int f = com.mavmavcat.domkredit.road.RoadService.footprint(x, z);
        return f >= 0 && (f & 3) == 0 && Math.abs((f >> 2) - top2) <= 8;
    }

    static void city(ServerLevel level, RailRoute r, int x, int z, RailBuilder.Place pl, int g, MutableBlockPos pos) {
        double ad = Math.abs(pl.v() - 38.0);
        if (on(r, pl.s()) && !(ad > 3.5)) {
            boolean mark = ad < 0.5 && Math.floorMod((int)Math.floor(pl.s() / 3.0), 2) == 0 || ad >= 2.5;
            pos.set(x, g - 1, z);
            RailBuilder.put(level, pos, mark ? MARK : ASPHALT, 2);

            for (int y = g; y <= g + 5; y++) {
                pos.set(x, y, z);
                if (!level.getBlockState(pos).isAir()) {
                    RailBuilder.put(level, pos, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    public static double barrierS(RailRoute r) {
        return border(r);
    }

    static boolean barrierCell(RailRoute r, RailBuilder.Place pl) {
        return Math.abs(pl.s() - barrierS(r)) < 0.5 && Math.abs(pl.v() - 38.0) <= 3.5;
    }

    static void checkpoint(ServerLevel level, RailRoute r, int x, int z, RailBuilder.Place pl, MutableBlockPos pos, List<Runnable> later) {
        double b = barrierS(r);
        double ds = pl.s() - b;
        double dv = pl.v() - 38.0;
        if (!(Math.abs(ds) > 16.0) && !(Math.abs(dv) > 14.0)) {
            int rt = top(r, b);
            Direction out = RailStations.cardinal(-r.dir(b)[1], r.dir(b)[0]);
            if (Math.abs(ds) <= 14.0 && Math.abs(Math.abs(dv) - 4.5) < 0.5) {
                pos.set(x, rt, z);
                RailBuilder.put(level, pos, Blocks.STONE_BRICK_WALL.defaultBlockState(), 3);
            }

            if (barrierCell(r, pl)) {
                pos.set(x, rt, z);
                RailBuilder.put(level, pos, barrier(pl.v()), 3);
            }

            int a = (int)Math.floor(ds);
            int w = (int)Math.floor(dv - 6.0);
            if (a >= -3 && a <= 3 && w >= 0 && w <= 5) {
                boolean wall = a == -3 || a == 3 || w == 0 || w == 5;

                for (int h = 0; h <= 5; h++) {
                    pos.set(x, rt + h - 1, z);
                    BlockState want;
                    if (h == 0) {
                        want = Blocks.SMOOTH_STONE.defaultBlockState();
                    } else if (h == 5) {
                        want = Blocks.GREEN_CONCRETE.defaultBlockState();
                    } else if (!wall) {
                        want = Blocks.AIR.defaultBlockState();
                    } else if (w == 0 && h >= 2 && h <= 3 && Math.abs(a) <= 1) {
                        want = Blocks.AIR.defaultBlockState();
                    } else if (w == 5 && a == 0 && h <= 2) {
                        want = Blocks.AIR.defaultBlockState();
                    } else {
                        want = h == 1 ? Blocks.GRAY_CONCRETE.defaultBlockState() : Blocks.WHITE_CONCRETE.defaultBlockState();
                    }

                    RailBuilder.put(level, pos, want, 2);
                }

                if (w == 0 && a == 0) {
                    BlockPos sp = new BlockPos(x, rt + 4, z).relative(out.getOpposite());
                    later.add(
                        () -> {
                            RailBuilder.put(level, sp, Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, out.getOpposite()), 3);
                            if (level.getBlockEntity(sp) instanceof SignBlockEntity sb) {
                                sb.setText(
                                    sb.getFrontText()
                                        .setMessage(0, Component.literal("КПП"))
                                        .setMessage(1, Component.literal("«" + RailConfig.get().borderStation + "»"))
                                        .setMessage(2, Component.literal("Пограничный контроль"))
                                        .setHasGlowingText(true),
                                    true
                                );
                                sb.setChanged();
                            }
                        }
                    );
                }

                if (!wall && w == 2 && a == 0) {
                    pos.set(x, rt + 3, z);
                    RailBuilder.put(level, pos, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 2);
                }
            }

            if (w == 6 && (a == -3 || a == 3)) {
                for (int h = 0; h < 6; h++) {
                    pos.set(x, rt + h, z);
                    RailBuilder.put(level, pos, Blocks.IRON_BARS.defaultBlockState(), 3);
                }

                pos.set(x, rt + 5, z);
                RailBuilder.put(level, pos, (a < 0 ? Blocks.BLUE_WOOL : Blocks.GREEN_WOOL).defaultBlockState(), 2);
            }
        }
    }

    static BlockState barrier(double v) {
        return Math.floorMod((int)Math.floor(v), 2) == 0 ? Blocks.RED_NETHER_BRICK_WALL.defaultBlockState() : Blocks.DIORITE_WALL.defaultBlockState();
    }

    public static String debugCheck(MinecraftServer server) {
        RailLine l = RailService.line();
        if (l == null) {
            return "пути нет";
        }

        RailRoute r = l.route;
        ServerLevel level = server.overworld();
        int n = 0;
        int ok = 0;
        int bridges = 0;
        int tunnel = 0;
        int gaps = 0;
        StringBuilder where = new StringBuilder();

        for (double s = from(r) + 2.0; s < to(r) - 2.0; s += 7.0) {
            double[] c = r.at(s);
            double[] f = r.dir(s);
            int x = (int)Math.floor(c[0] - f[1] * 39.2);
            int z = (int)Math.floor(c[2] + f[0] * 39.2);
            level.getChunk(x >> 4, z >> 4);
            n++;
            int t2 = top2(r, s);
            int full = ((t2 & 1) != 0 ? (t2 - 1) / 2 : t2 / 2) - 1;
            BlockState b = level.getBlockState(new BlockPos(x, full, z));
            BlockState b1 = level.getBlockState(new BlockPos(x, full + 1, z));
            BlockState up = level.getBlockState(new BlockPos(x, full + 2, z));
            boolean surf = b.is(Blocks.POLISHED_DEEPSLATE)
                || b.is(Blocks.SMOOTH_QUARTZ)
                || b.is(Blocks.POLISHED_DEEPSLATE_SLAB)
                || b.is(Blocks.SMOOTH_QUARTZ_SLAB)
                || b1.is(Blocks.POLISHED_DEEPSLATE_SLAB)
                || b1.is(Blocks.SMOOTH_QUARTZ_SLAB)
                || b1.is(Blocks.POLISHED_DEEPSLATE);
            boolean asphalt = surf && up.isAir();
            if (asphalt) {
                ok++;
                if (inTunnel(r, s)) {
                    tunnel++;
                } else if (bridge(r, s, x + 0.5, z + 0.5)) {
                    bridges++;
                }
            } else {
                gaps++;
                if (where.length() < 240) {
                    where.append((int)s)
                        .append(':')
                        .append(b.getBlock().getName().getString())
                        .append('/')
                        .append(up.getBlock().getName().getString())
                        .append(' ');
                }
            }
        }

        return "проверено "
            + n
            + " точек, асфальт "
            + ok
            + " (на мостах "
            + bridges
            + ", в тоннеле "
            + tunnel
            + "), разрывов "
            + gaps
            + (gaps > 0 ? " (" + where + ")" : "");
    }

    public static double[] point(RailRoute r, double s, double dv) {
        double[] c = r.at(s);
        double[] f = r.dir(s);
        return new double[]{c[0] - f[1] * (38.0 + dv), top(r, s), c[2] + f[0] * (38.0 + dv)};
    }

    static boolean ours(BlockState st) {
        return st.is(Blocks.POLISHED_DEEPSLATE)
            || st.is(Blocks.POLISHED_DEEPSLATE_SLAB)
            || st.is(Blocks.SMOOTH_QUARTZ)
            || st.is(Blocks.SMOOTH_QUARTZ_SLAB)
            || st.is(Blocks.RED_NETHER_BRICK_WALL)
            || st.is(Blocks.DIORITE_WALL);
    }
}

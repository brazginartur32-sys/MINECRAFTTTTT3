package com.mavmavcat.domkredit.debug;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.metro.MetroNet;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.RailNet;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadJoints;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.RoadTerrain;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.material.MapColor;

/**
 * Проверка мира без игрока: выключена, пока сервер не запущен с -Ddkm.audit=1 (проект) или 2 (ещё и настоящие блоки).
 * Печатает строки «AUDIT …» и гасит сервер. Игрокам не мешает: без ключа — одна проверка поля за тик.
 */
public final class Audit {
    private static final int MODE = Integer.getInteger("dkm.audit", 0);
    private static boolean planned;
    private static boolean finished;
    private static long since;
    private static int spot = -1;
    private static final List<int[]> SPOTS = new ArrayList<>();
    private static int bad;
    private static int seen;

    private Audit() {
    }

    public static boolean on() {
        return MODE > 0;
    }

    private static void say(String f, Object... a) {
        DomKredit.LOGGER.info("AUDIT " + String.format(Locale.ROOT, f, a));
    }

    public static void tick(MinecraftServer server) {
        if (MODE == 0 || finished) {
            return;
        }

        if (since == 0L) {
            since = System.currentTimeMillis();
        }

        if (!planned) {
            RoadNet net = RoadNet.get(server);
            MetroNet m = MetroNet.get(server);
            RailNet r = RailNet.get(server);
            if (net.ready && m.planned && (r.planned || !r.failure.isEmpty()) && RoadService.settled(server) && (net.rail >= 3 || !r.failure.isEmpty())) {
                planned = true;
                plan(server, net, m, r);
                if (MODE == 1) {
                    done(server);
                }
            } else if (System.currentTimeMillis() - since > 600000L) {
                say("НЕ СПЛАНИРОВАНО за 10 минут: дороги %s, метро %s, электричка %s %s, rail=%d", net.ready, m.planned, r.planned, r.failure, net.rail);
                done(server);
            }

            return;
        }

        if (MODE == 3) {
            int left = RailService.debugBuildCity(server, 4000L);
            if (left == 0) {
                for (String l : com.mavmavcat.domkredit.rail.CityBuilder.audit(server.overworld())) {
                    say("ГОРОД %s", l);
                }

                cityPicture(server.overworld(), 400, "audit_city.png");
                cityPicture(server.overworld(), 2, "audit_floor.png");
                cityPicture(server.overworld(), 7, "audit_floor2.png");
                oblique(server.overworld(), 1, "audit_south.png");
                oblique(server.overworld(), -1, "audit_north.png");
                done(server);
            } else {
                say("город: осталось %d", left);
            }

            return;
        }

        if (MODE == 4) {
            int left = MetroService.debugBuildSome(server, 24);
            if (left <= 0) {
                metro(server);
                done(server);
            } else if (server.getTickCount() % 10 == 0) {
                say("метро: осталось %d", left);
            }

            return;
        }

        if (MODE == 5 || MODE == 6) {
            border(server);
            return;
        }

        physical(server);
    }

    private static final List<double[]> WAY = new ArrayList<>();
    private static int way;

    /**
     * Трасса до границы: у домашнего вокзала, у КПП и на въезде в Штайнбург сначала строятся дороги, поверх — путь
     * (так же, как в игре), потом смотрим, что на всех дорогах в этих местах есть полотно.
     */
    private static void border(MinecraftServer server) {
        var r = RailService.line().route;
        if (WAY.isEmpty()) {
            double kpp = com.mavmavcat.domkredit.rail.RailRoad.border(r);
            List<double[]> parts = MODE == 6 ? com.mavmavcat.domkredit.rail.RailSpans.debugPlaces()
                : List.of(new double[]{0.0, 420.0}, new double[]{kpp - 160.0, kpp + 160.0}, new double[]{r.length - 420.0, r.length - 200.0});
            for (double[] s : parts) {
                say("  смотрим путь %.0f…%.0f", s[0], s[1]);
                for (double q = s[0]; q <= s[1]; q += 14.0) {
                    WAY.add(r.at(Math.max(0.0, Math.min(r.length, q))));
                }
            }
        }

        long until = System.nanoTime() + 3_000_000_000L;
        while (way < WAY.size() && System.nanoTime() < until) {
            double[] c = WAY.get(way++);
            int cx = (int)Math.floor(c[0]) >> 4;
            int cz = (int)Math.floor(c[2]) >> 4;
            RoadService.buildAround(server, (int)c[0], (int)c[2]);
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    RailService.debugBuildChunk(server, cx + dx, cz + dz);
                }
            }
        }

        if (way < WAY.size()) {
            say("трасса: участок %d из %d", way, WAY.size());
            return;
        }

        ServerLevel level = server.overworld();
        RoadNet net = RoadNet.get(server);
        int n = 0;
        int miss = 0;
        int low = 0;
        for (RoadNet.Edge e : net.edges) {
            int run = 0;
            for (int i = 0; i <= e.n(); i++) {
                boolean gap = false;
                if (i < e.n() && (e.kind[i] == 0 || e.kind[i] == 3)) {
                    int x = (int)Math.floor(e.xs[i]);
                    int z = (int)Math.floor(e.zs[i]);
                    if (RailService.debugBuilt(server, x >> 4, z >> 4) && (e.kind[i] == 3 || net.built.contains(ChunkPos.asLong(x >> 4, z >> 4)))) {
                        n++;
                        gap = !surface(level, x, z, e.top(i));
                        if (MODE == 6 && !gap && e.kind[i] == 0) {
                            for (int h = 1; h <= 5; h++) {
                                if (level.getBlockState(new BlockPos(x, (int)Math.floor(e.top(i)) + h, z)).blocksMotion()) {
                                    low++;
                                    break;
                                }
                            }
                        }
                    }
                }

                if (gap) {
                    miss++;
                    run++;
                } else if (run > 0) {
                    int k = i - 1;
                    BlockPos q = BlockPos.containing(e.xs[k], e.top(k) - 0.75, e.zs[k]);
                    say("  нет полотна %d бл, вид %d: %s высота %.1f, там %s%s", run, e.kind[k], where(net, e, k), e.top(k), level.getBlockState(q).getBlock(),
                        RailService.debugAt(q.getX(), q.getZ()));
                    if (MODE == 6) {
                        StringBuilder b = new StringBuilder();
                        for (int m = Math.max(0, i - run - 8); m < Math.min(e.n(), i + 8); m++) {
                            int x = (int)Math.floor(e.xs[m]);
                            int z = (int)Math.floor(e.zs[m]);
                            int y = (int)Math.floor(e.top(m)) - 1;
                            b.append(String.format(Locale.ROOT, " [%d: %.1f,%.1f в%.1f%s%s%s %s]", m, e.xs[m], e.zs[m], e.top(m), RailService.railGuard(x, y, z) ? " путь" : "",
                                MetroService.guarded(x, y, z) ? " метро" : "", com.mavmavcat.domkredit.road.Zones.protectedAt(x, y, z) ? " зона" : "",
                                level.getBlockState(new BlockPos(x, y, z)).getBlock().getName().getString()));
                        }

                        say("   %s", b);
                    }

                    run = 0;
                }
            }
        }

        say("ТРАССА точек %d, без полотна %d", n, miss);
        if (MODE == 6) {
            say("НАД ДОРОГОЙ низко (меньше 5 блоков) %d", low);
            viaducts(server, r);
            floating(server, r);
        }

        done(server);
    }

    /** Деревья в воздухе вдоль пути: ни одно бревно не стоит на земле. Только там, где построены и все соседние чанки. */
    private static void floating(MinecraftServer server, com.mavmavcat.domkredit.rail.RailRoute r) {
        ServerLevel level = server.overworld();
        it.unimi.dsi.fastutil.longs.LongOpenHashSet chunks = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (int k = 0; k < r.n; k += 4) {
            double[] f = r.dir(k);
            for (int v = -90; v <= 90; v += 8) {
                int cx = (int)Math.floor(r.x[k] - f[1] * v) >> 4;
                int cz = (int)Math.floor(r.z[k] + f[0] * v) >> 4;
                boolean all = true;
                for (int d = 0; d < 9 && all; d++) {
                    int qx = cx + d % 3 - 1;
                    int qz = cz + d / 3 - 1;
                    all = RailService.debugBuilt(server, qx, qz) || !RailService.corridorChunk(ChunkPos.asLong(qx, qz)) && level.getChunkSource().getChunkNow(qx, qz) != null;
                }

                if (all && RailService.debugBuilt(server, cx, cz)) {
                    chunks.add(ChunkPos.asLong(cx, cz));
                }
            }
        }

        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        int trees = 0;
        int bad = 0;
        String at = "";
        for (long c : chunks) {
            LevelChunk ch = level.getChunk(ChunkPos.getX(c), ChunkPos.getZ(c));
            for (int i = 0; i < 256; i++) {
                int x = (ChunkPos.getX(c) << 4) + (i & 15);
                int z = (ChunkPos.getZ(c) << 4) + (i >> 4);
                int top = ch.getHeight(Types.MOTION_BLOCKING, x, z);
                for (int y = top; y > top - 30; y--) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (!ch.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS) || !seen.add(p)) {
                        continue;
                    }

                    java.util.ArrayDeque<BlockPos> q = new java.util.ArrayDeque<>(List.of(p));
                    boolean rooted = false;
                    int n = 0;
                    while (!q.isEmpty() && n < 3000) {
                        BlockPos b = q.poll();
                        n++;
                        BlockState below = level.getBlockState(b.below());
                        rooted |= below.blocksMotion() && !below.is(net.minecraft.tags.BlockTags.LOGS) && !below.is(net.minecraft.tags.BlockTags.LEAVES);
                        for (BlockPos o : BlockPos.betweenClosed(b.offset(-1, -1, -1), b.offset(1, 1, 1))) {
                            if (level.getBlockState(o).is(net.minecraft.tags.BlockTags.LOGS) && seen.add(o.immutable())) {
                                q.add(o.immutable());
                            }
                        }
                    }

                    trees++;
                    if (!rooted) {
                        bad++;
                        at += bad <= 12 ? " " + p.toShortString() + " x" + n + RailService.debugAt(x, z) + ";" : "";
                        if (bad <= 40) {
                            StringBuilder b = new StringBuilder();
                            for (int q2 = y + 3; q2 > y - 60; q2--) {
                                BlockState st = level.getBlockState(new BlockPos(x, q2, z));
                                b.append(st.isAir() ? "." : st.is(net.minecraft.tags.BlockTags.LOGS) ? "L" : st.is(net.minecraft.tags.BlockTags.LEAVES) ? "l" : st.blocksMotion() ? "#" : "~");
                                if (st.blocksMotion() && !st.is(net.minecraft.tags.BlockTags.LOGS) && !st.is(net.minecraft.tags.BlockTags.LEAVES)) {
                                    break;
                                }
                            }

                            com.mavmavcat.domkredit.road.RoadBuilder.Painter pt = new com.mavmavcat.domkredit.road.RoadBuilder.Painter(level, x >> 4 << 4, z >> 4 << 4, (x >> 4 << 4) + 15, (z >> 4 << 4) + 15, List.of());
                            say("   дерево %s x%d %s столб %s чужое %b дорога %d", p.toShortString(), n, level.getBlockState(p).getBlock().getName().getString(), b, pt.forbidden(x, y, z),
                                RoadService.footprint(x, z));
                        }
                    }
                }
            }
        }

        say("ДЕРЕВЬЯ у пути: %d, висят в воздухе %d%s", trees, bad, at);
    }

    /** Виадуки в настоящих блоках: полотно без дыр, габарит свободен, нет земли в воздухе и стен воды. */
    private static void viaducts(MinecraftServer server, com.mavmavcat.domkredit.rail.RailRoute r) {
        ServerLevel level = server.overworld();
        int n = 0;
        int hole = 0;
        int block = 0;
        int dirt = 0;
        int wall = 0;
        int high = 0;
        int piers = 0;
        int hang = 0;
        int gap = 0;
        int maxGap = 0;
        String[] at = new String[]{"", "", "", "", ""};
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < r.n; k++) {
            if (!com.mavmavcat.domkredit.rail.RailSpans.debugOn(k) || !RailService.debugBuilt(server, (int)Math.floor(r.x[k]) >> 4, (int)Math.floor(r.z[k]) >> 4)) {
                continue;
            }

            double[] f = r.dir(k);
            int bed = (int)Math.floor(r.y[k]) - 1;
            gap++;
            maxGap = Math.max(maxGap, gap);
            if (com.mavmavcat.domkredit.rail.RailSpans.debugPier(k) < 0.8) {
                piers++;
                int y = bed - 2;
                while (y > bed - 200 && (level.getBlockState(p.set((int)Math.floor(r.x[k]), y, (int)Math.floor(r.z[k]))).is(Blocks.STONE_BRICKS) || level.getBlockState(p).is(Blocks.CHISELED_STONE_BRICKS))) {
                    y--;
                }

                gap = 0;
                if (!level.getBlockState(p).blocksMotion()) {
                    hang++;
                    at[4] += String.format(Locale.ROOT, " опора с=%d до %d, путь %d, там %s, дно %d;", k, y, bed, level.getBlockState(p).getBlock(), level.getHeight(Types.OCEAN_FLOOR, p.getX(), p.getZ()));
                }
            }

            for (int v = -60; v <= 60; v++) {
                int x = (int)Math.floor(r.x[k] - f[1] * v);
                int z = (int)Math.floor(r.z[k] + f[0] * v);
                if (!RailService.debugBuilt(server, x >> 4, z >> 4)) {
                    continue;
                }

                if (Math.abs(v) <= 4) {
                    n++;
                    if (!level.getBlockState(p.set(x, bed, z)).blocksMotion() && !level.getBlockState(p.set(x, bed - 1, z)).blocksMotion()) {
                        hole++;
                        at[0] += String.format(Locale.ROOT, " дыра %d,%d,%d", x, bed, z);
                    }

                    for (int h = 2; h <= 6; h++) {
                        if (level.getBlockState(p.set(x, bed + h, z)).blocksMotion()) {
                            block++;
                            at[1] += String.format(Locale.ROOT, " %s %d,%d,%d", level.getBlockState(p).getBlock(), x, bed + h, z);
                        }
                    }
                }

                int g = level.getHeight(Types.OCEAN_FLOOR, x, z);
                if (v == 20) {
                    high = Math.max(high, bed - g);
                }

                for (int y = bed + 12; y > bed - 70; y--) {
                    BlockState s = level.getBlockState(p.set(x, y, z));
                    boolean soil = s.is(Blocks.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.COARSE_DIRT);
                    if (soil && level.getBlockState(p.set(x, y - 1, z)).isAir() && level.getBlockState(p.set(x, y - 2, z)).isAir()) {
                        dirt++;
                        at[2] += dirt % 97 == 1 ? String.format(Locale.ROOT, " земля %d,%d,%d с=%d в=%d путь %d мост %d", x, y, z, k, v, bed, com.mavmavcat.domkredit.rail.RailSpans.debugInto(k)) : "";
                    }
                }

                if (level.getBlockState(p.set(x, 62, z)).is(Blocks.WATER)) {
                    for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                        if (level.getBlockState(new BlockPos(x + d.getStepX(), 62, z + d.getStepZ())).isAir()) {
                            wall++;
                            at[3] += wall % 97 == 1 || wall < 9 ? String.format(Locale.ROOT, " вода %d,62,%d с=%d в=%d", x, z, k, v) : "";
                        }
                    }
                }
            }
        }

        say("ВИАДУКИ %s; полотна %d, дыр %d, помех поезду %d, земля в воздухе %d, стены воды %d, высота над землёй до %d%s",
            com.mavmavcat.domkredit.rail.RailSpans.describe(), n, hole, block, dirt, wall, high, "");
        say("  опор %d, не достают до дна %d, самый длинный пролёт %d", piers, hang, maxGap);
        for (String q : at) {
            say("  %s", q.length() > 400 ? q.substring(0, 400) : q);
        }
    }

    /**
     * Метро в настоящих блоках: проезжаем обе колеи вагоном и смотрим, не упирается ли он во что-нибудь; залы всех
     * станций построены по одному чертежу, поэтому сравниваем их между собой — лишний или пропавший блок виден сразу.
     */
    private static void metro(MinecraftServer server) {
        ServerLevel level = server.overworld();
        com.mavmavcat.domkredit.metro.MetroLine l = MetroService.line();
        for (int track = 0; track < 2; track++) {
            int hits = 0;
            int wet = 0;
            int n = 0;
            String at = "";
            for (double t = 0.0; t < l.tracks[track].period * 20.0; t += 1.0) {
                var p = l.pose(track, 0, 0, t);
                double r = Math.toRadians(p.yaw());
                n++;
                for (double side : new double[]{-1.1, 0.0, 1.1}) {
                    for (double h : new double[]{0.7, 1.7, 2.5}) {
                        BlockPos q = BlockPos.containing(p.x() + Math.cos(r) * side, p.y() + h, p.z() + Math.sin(r) * side);
                        level.getChunk(q);
                        BlockState s = level.getBlockState(q);
                        if (!s.getFluidState().isEmpty()) {
                            wet++;
                        }

                        if (!s.getCollisionShape(level, q).isEmpty()) {
                            hits++;
                            if (at.length() < 300) {
                                at += String.format(Locale.ROOT, " %s@%d,%d,%d", s.getBlock().getName().getString(), q.getX(), q.getY(), q.getZ());
                            }
                        }
                    }
                }
            }

            say("МЕТРО путь %d: точек %d, вагон задевает %d%s, воды в тоннеле %d", track, n, hits, at, wet);
        }

        int all = l.stations.length;
        int odd = 0;
        java.util.Map<String, Integer> who = new java.util.TreeMap<>();
        String ex = "";
        for (int j = -33; j <= 32; j++) {
            for (int i = -9; i <= 8; i++) {
                for (int y = -1; y <= 5; y++) {
                    int solid = 0;
                    boolean[] v = new boolean[all];
                    for (int k = 0; k < all; k++) {
                        var st = l.stations[k];
                        BlockPos q = new BlockPos(st.bx(j, st.mirror(i)), st.y0 + y, st.bz(j, st.mirror(i)));
                        level.getChunk(q);
                        v[k] = !level.getBlockState(q).getCollisionShape(level, q).isEmpty();
                        solid += v[k] ? 1 : 0;
                    }

                    for (int k = 0; k < all; k++) {
                        if (v[k] ? solid <= 2 : all - solid <= 2) {
                            odd++;
                            who.merge(l.stations[k].name, 1, Integer::sum);
                            if (ex.length() < 300) {
                                ex += String.format(" %s j%d i%d y%+d %s", l.stations[k].name, j, i, y, v[k] ? "лишний" : "нет блока");
                            }
                        }
                    }
                }
            }
        }

        say("МЕТРО залов %d, блоков не как у всех %d %s%s", all, odd, who, ex);
    }

    /** Косой вид на город: крыши и фасады, смотрящие на зрителя (side 1 — со стороны реки, −1 — со стороны путей). */
    private static void oblique(ServerLevel level, int side, String file) {
        int k = 6;
        int h = 46;
        int na = 257;
        int nw = 425;
        BufferedImage im = new BufferedImage(na * k, nw * 3 + h * k + 40, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < nw; i++) {
            int w = side > 0 ? -104 + i : 320 - i;
            for (int j = 0; j < na; j++) {
                int a = side > 0 ? -128 + j : 128 - j;
                net.minecraft.world.phys.Vec3 v = com.mavmavcat.domkredit.rail.CityLife.point(a + 0.5, w + 0.5, 0.0);
                if (v == null) {
                    return;
                }

                BlockPos base = BlockPos.containing(v);
                LevelChunk c = level.getChunk(base.getX() >> 4, base.getZ() >> 4);
                for (int y = -2; y < h; y++) {
                    BlockPos p = base.above(y);
                    BlockState s = c.getBlockState(p);
                    MapColor mc = s.getMapColor(level, p);
                    if (s.isAir() || mc == MapColor.NONE && !s.getSoundType().equals(net.minecraft.world.level.block.SoundType.GLASS)) {
                        continue;
                    }

                    int rgb = mc == MapColor.NONE ? 0xA8D8F0 : mc.col;
                    int px = j * k;
                    int py = 20 + i * 3 + (h - y) * k;
                    boolean thin = !s.isCollisionShapeFullBlock(level, p);
                    for (int dx = 0; dx < k; dx++) {
                        for (int dy = -3; dy < k; dy++) {
                            double f = dy < 0 ? 1.0 : (thin ? 0.86 : 0.72);
                            if (dy == k - 1 || dx == 0 && dy >= 0) {
                                f -= 0.1;
                            }

                            int col = (int)((rgb >> 16 & 255) * f) << 16 | (int)((rgb >> 8 & 255) * f) << 8 | (int)((rgb & 255) * f);
                            if (py + dy >= 0 && py + dy < im.getHeight()) {
                                im.setRGB(px + dx, py + dy, col);
                            }
                        }
                    }
                }
            }
        }

        try {
            javax.imageio.ImageIO.write(im, "png", new File(file));
        } catch (java.io.IOException e) {
            say("вид не записан: %s", e);
        }
    }

    private static void done(MinecraftServer server) {
        finished = true;
        say("КОНЕЦ за %d с", (System.currentTimeMillis() - since) / 1000L);
        server.halt(false);
    }

    /** Где полотну не дадут лечь: чужая охраняемая зона, метро или путь. По всей ширине всех дорог. */
    private static void blocked(RoadNet net) {
        int[] n = new int[3];
        String[] ex = new String[]{"", "", ""};
        it.unimi.dsi.fastutil.longs.LongOpenHashSet seen = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (RoadNet.Edge e : net.edges) {
            double half = e.width() / 2.0 - 0.5;
            for (int i = 0; i < e.n(); i++) {
                if (e.kind[i] != 0) {
                    continue;
                }

                float[] d = e.dir(i);
                for (double o = -half; o <= half + 1.0E-6; o += 0.5) {
                    int x = (int)Math.floor(e.xs[i] - d[1] * o);
                    int z = (int)Math.floor(e.zs[i] + d[0] * o);
                    if (!seen.add(BlockPos.asLong(x, 0, z)) || RailService.crossing(x, z)) {
                        continue;
                    }

                    int y = (int)Math.floor(e.top(i)) - 1;
                    int why = com.mavmavcat.domkredit.road.Zones.protectedAt(x, y, z) ? 0 : (MetroService.guarded(x, y, z) ? 1 : (RailService.railGuard(x, y, z) ? 2 : -1));
                    if (why >= 0) {
                        n[why]++;
                        if (ex[why].isEmpty()) {
                            ex[why] = ", например " + x + "," + z + " " + where(net, e, i);
                        }
                    }
                }
            }
        }

        say("ПОЛОТНО не ляжет: зоны %d%s; метро %d%s; путь %d%s", n[0], ex[0], n[1], ex[1], n[2], ex[2]);
    }

    private static void plan(MinecraftServer server, RoadNet net, MetroNet m, RailNet r) {
        long seed = server.overworld().getSeed();
        say("сид %d: дорог %d, узлов %d, знаков %d, время плана %d с", seed, net.edges.size(), net.nodes.size(), net.signs.size(), (System.currentTimeMillis() - since) / 1000L);
        List<String> p = RoadJoints.problems(net);
        say("СТЫКИ нестыковок %d", p.size());
        for (String s : p.subList(0, Math.min(12, p.size()))) {
            say("  %s", s);
        }

        RoadTerrain t = new RoadTerrain(server.overworld());
        say("ВЫСОТЫ %s", t.debugCompare(400));
        int high = 0;
        int deep = 0;
        double worstUp = 0.0;
        double worstDown = 0.0;
        String upAt = "";
        String downAt = "";
        int total = 0;
        for (RoadNet.Edge e : net.edges) {
            for (int i = 0; i < e.n(); i++) {
                if (e.kind[i] != 0) {
                    continue;
                }

                total++;
                double d = e.top(i) - t.surface((int)Math.floor(e.xs[i]), (int)Math.floor(e.zs[i]));
                if (d > 6.0) {
                    high++;
                }

                if (d < -8.0) {
                    deep++;
                }

                if (d > worstUp) {
                    worstUp = d;
                    upAt = where(net, e, i);
                }

                if (d < worstDown) {
                    worstDown = d;
                    downAt = where(net, e, i);
                }
            }
        }

        say("РЕЛЬЕФ точек %d, выше земли на 6+ %d, глубже 8 %d; выше всего %.1f %s; глубже всего %.1f %s", total, high, deep, worstUp, upAt, worstDown, downAt);
        for (RoadNet.Edge e : net.edges) {
            for (int i = 0; i < e.n(); i++) {
                int j = i;
                double w = 0.0;
                while (j < e.n() && e.kind[j] == 0 && e.top(j) - t.surface((int)Math.floor(e.xs[j]), (int)Math.floor(e.zs[j])) > 6.0) {
                    w = Math.max(w, e.top(j) - t.surface((int)Math.floor(e.xs[j]), (int)Math.floor(e.zs[j])));
                    j++;
                }

                if (j - i > 3) {
                    say("  насыпь %d бл, до %.1f над землёй %s", j - i, w, where(net, e, i));
                    i = j;
                }
            }
        }

        near(net);
        blocked(net);
        if (MetroService.line() == null) {
            say("МЕТРО не построено: %s", m.failure);
        } else {
            List<String> q = MetroService.debugProblems();
            say("МЕТРО станций %d, пересечений %d", MetroService.line().stations.length, q.size());
            for (String s : q.subList(0, Math.min(8, q.size()))) {
                say("  %s", s);
            }
        }

        say("ЭЛЕКТРИЧКА %s %s", r.planned ? "спланирована" : "НЕТ", r.failure);
        if (RailService.line() != null) {
            say("  %s", com.mavmavcat.domkredit.rail.RailSpans.describe());
            railRelief(t);
        }

        map(server, net);
    }

    /** Где путь идёт высоко над землёй или глубоко в ней (без реки, ущелья, тоннеля). */
    private static void railRelief(RoadTerrain t) {
        com.mavmavcat.domkredit.rail.RailRoute q = RailService.line().route;
        int from = -1;
        double w = 0.0;
        for (int i = 0; i <= q.n; i++) {
            double d = 0.0;
            if (i < q.n && Math.abs(i - q.river) > q.riverWidth / 2.0 + 14.0 && Math.abs(i - q.gorge) > q.gorgeWidth / 2.0 && (i < q.tunnelFrom || i > q.tunnelTo) && !com.mavmavcat.domkredit.rail.RailSpans.debugOn(i)) {
                int x = (int)Math.floor(q.x[i]);
                int z = (int)Math.floor(q.z[i]);
                d = q.y[i] - (t.surface(x, z) - t.depth(x, z));
            }

            boolean big = Math.abs(d) > 12.0;
            if (big && from >= 0 && d * w > 0.0) {
                w = Math.abs(d) > Math.abs(w) ? d : w;
            } else {
                if (from >= 0 && i - from >= 4) {
                    say("  путь %s: %d бл, до %.0f, с=%d (%.0f,%.0f)", w > 0.0 ? "насыпь" : "выемка", i - from, w, from, q.x[from], q.z[from]);
                }

                from = big ? i : -1;
                w = big ? d : 0.0;
            }
        }
    }

    private static String where(RoadNet net, RoadNet.Edge e, int i) {
        RoadNet.Node a = net.node(e.a);
        RoadNet.Node b = net.node(e.b);
        return String.format(Locale.ROOT, "(%.0f,%.0f дорога %d %s→%s точка %d/%d)", e.xs[i], e.zs[i], e.id, name(a), name(b), i, e.n());
    }

    private static String name(RoadNet.Node n) {
        return n == null ? "?" : n.type + ":" + n.name;
    }

    /** Две дороги вплотную на разной высоте — та самая «дорога на столбе рядом с дорогой». */
    private static void near(RoadNet net) {
        int hits = 0;
        String at = "";
        double worst = 0.0;
        for (int a = 0; a < net.edges.size(); a++) {
            RoadNet.Edge e = net.edges.get(a);
            for (int b = a + 1; b < net.edges.size(); b++) {
                RoadNet.Edge f = net.edges.get(b);
                double lim = (e.width() + f.width()) / 2.0 + 1.0;
                for (int i = 0; i < e.n(); i += 2) {
                    double best = lim * lim;
                    int bk = -1;
                    for (int k = 0; k < f.n(); k += 2) {
                        double dx = e.xs[i] - f.xs[k];
                        double dz = e.zs[i] - f.zs[k];
                        double d = dx * dx + dz * dz;
                        if (d < best) {
                            best = d;
                            bk = k;
                        }
                    }

                    if (bk >= 0 && e.kind[i] == 0 && f.kind[bk] == 0) {
                        double dh = Math.abs(e.top(i) - f.top(bk));
                        if (dh > 1.5) {
                            hits++;
                            if (dh > worst) {
                                worst = dh;
                                at = where(net, e, i) + " и " + where(net, f, bk);
                            }
                        }
                    }
                }
            }
        }

        say("РЯДОМ на разной высоте точек %d, худшее %.1f %s", hits, worst, at);
    }

    /** Карта проекта: рельеф не рисуем (долго), дороги по видам, метро, места. */
    private static void map(MinecraftServer server, RoadNet net) {
        int s = 2;
        int half = 900;
        BufferedImage im = new BufferedImage(2 * half / s, 2 * half / s, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < im.getWidth(); x++) {
            for (int z = 0; z < im.getHeight(); z++) {
                im.setRGB(x, z, 0xF2F2EC);
            }
        }

        if (MetroService.line() != null) {
            var l = MetroService.line();
            for (int k = 0; k < l.n; k++) {
                dot(im, l.cx[k], l.cz[k], net, half, s, 0xD04040, 2);
            }

            for (var st : l.stations) {
                for (int u = -34; u <= 34; u++) {
                    for (int v = -10; v <= 10; v++) {
                        dot(im, st.wx(u, v), st.wz(u, v), net, half, s, 0xF0A0A0, 0);
                    }
                }
            }
        }

        if (RailService.line() != null) {
            var rt = RailService.line().route;
            for (int k = 0; k < rt.length; k += 2) {
                double[] c = rt.at(k);
                dot(im, c[0], c[2], net, half, s, 0x207030, 2);
            }
        }

        for (RoadNet.Edge e : net.edges) {
            int col = e.cls == 0 ? 0x303030 : (e.cls == 1 ? 0x5060A0 : 0xA08040);
            for (int i = 0; i < e.n(); i++) {
                dot(im, e.xs[i], e.zs[i], net, half, s, e.kind[i] == 0 ? col : 0x40B0E0, 1);
            }
        }

        for (RoadNet.Node n : net.nodes) {
            dot(im, n.x, n.z, net, half, s, n.type == 8 ? 0xFF8000 : 0x8000FF, 2);
        }

        try {
            javax.imageio.ImageIO.write(im, "png", new File("audit_plan.png"));
        } catch (java.io.IOException e) {
            say("карта не записана: %s", e);
        }
    }

    private static void dot(BufferedImage im, double x, double z, RoadNet net, int half, int s, int rgb, int r) {
        int px = (int)Math.floor((x - net.hubX + half) / s);
        int pz = (int)Math.floor((z - net.hubZ + half) / s);
        for (int a = -r / 2; a <= r / 2; a++) {
            for (int b = -r / 2; b <= r / 2; b++) {
                if (px + a >= 0 && pz + b >= 0 && px + a < im.getWidth() && pz + b < im.getHeight()) {
                    im.setRGB(px + a, pz + b, rgb);
                }
            }
        }
    }

    // ===================== настоящие блоки =====================

    /** Едем по всем развилкам и концам дорог, строим всё вокруг и смотрим, лежит ли асфальт там, где должен. */
    private static void physical(MinecraftServer server) {
        RoadNet net = RoadNet.get(server);
        ServerLevel level = server.overworld();
        if (spot < 0) {
            for (RoadNet.Node n : net.nodes) {
                SPOTS.add(new int[]{n.x, n.z, n.id});
            }

            spot = 0;
        }

        if (spot < SPOTS.size()) {
            int[] s = SPOTS.get(spot++);
            for (int ox = -1; ox <= 1; ox++) {
                for (int oz = -1; oz <= 1; oz++) {
                    RoadService.buildAround(server, s[0] + ox * 32, s[1] + oz * 32);
                }
            }

            RoadNet.Node n = net.node(s[2]);
            check(level, net, n);
            return;
        }

        if (spot == SPOTS.size()) {
            spot++;
            say("АСФАЛЬТ у узлов: точек %d, без асфальта %d", seen, bad);
        }

        int[] city = RailService.debugProgress(server);
        boolean metro = MetroService.line() == null || MetroService.open(server);
        long sec = (System.currentTimeMillis() - since) / 1000L;
        if (city[0] >= city[1] && metro || sec > Long.getLong("dkm.audit.max", 900L)) {
            say("СТРОЙКА электричка и город %d/%d, метро открыто %s", city[0], city[1], metro);
            for (String l : com.mavmavcat.domkredit.rail.CityBuilder.audit(level)) {
                say("ГОРОД %s", l);
            }

            // трасса вдоль путей строится вместе с ними — её асфальт проверяем в конце
            int all = 0;
            int none = 0;
            String at = "";
            for (RoadNet.Edge e : net.edges) {
                for (int i = 0; i < e.n(); i++) {
                    int x = (int)Math.floor(e.xs[i]);
                    int z = (int)Math.floor(e.zs[i]);
                    if (e.kind[i] == 3 && RailService.debugBuilt(server, x >> 4, z >> 4)) {
                        all++;
                        level.getChunk(x >> 4, z >> 4);
                        if (!surface(level, x, z, e.top(i))) {
                            none++;
                            at += none <= 6 ? " " + where(net, e, i) : "";
                        }
                    }
                }
            }

            say("ТРАССА после стройки: точек %d, без полотна %d%s", all, none, at);
            cityPicture(level, 400, "audit_city.png");
            done(server);
        } else if (server.getTickCount() % 400 == 0) {
            say("стройка %d/%d, метро %d%%, прошло %d с", city[0], city[1], MetroService.progress(server), sec);
        }
    }

    private static void check(ServerLevel level, RoadNet net, RoadNet.Node n) {
        for (RoadNet.Edge e : net.edges) {
            if (e.a != n.id && e.b != n.id) {
                continue;
            }

            boolean start = e.a == n.id;
            int gap = 0;
            int miss = 0;
            int first = -1;
            for (int q = 0; q < Math.min(e.n(), 40); q++) {
                int i = start ? q : e.n() - 1 - q;
                if (e.kind[i] != 0 || Math.hypot(e.xs[i] - net.hubX, e.zs[i] - net.hubZ) < 16.0) {
                    continue;
                }

                int x = (int)Math.floor(e.xs[i]);
                int z = (int)Math.floor(e.zs[i]);
                if (!net.built.contains(ChunkPos.asLong(x >> 4, z >> 4))) {
                    continue;
                }

                gap++;
                if (!surface(level, x, z, e.top(i))) {
                    miss++;
                    if (first < 0) {
                        first = i;
                    }
                }
            }

            seen += gap;
            bad += miss;
            if (miss > 0 && Boolean.getBoolean("dkm.audit.points")) {
                StringBuilder sb = new StringBuilder();
                for (int q = 0; q < Math.min(e.n(), 40); q++) {
                    int i = start ? q : e.n() - 1 - q;
                    int x = (int)Math.floor(e.xs[i]);
                    int z = (int)Math.floor(e.zs[i]);
                    if (e.kind[i] == 0 && net.built.contains(ChunkPos.asLong(x >> 4, z >> 4)) && !surface(level, x, z, e.top(i))) {
                        int hy = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                        sb.append(String.format(" %d(%d,%d h%.1f земля %d %s%s)", i, x, z, e.top(i), hy, level.getBlockState(new BlockPos(x, hy, z)).getBlock().getName().getString(),
                            (com.mavmavcat.domkredit.road.Zones.protectedAt(x, (int)e.top(i) - 1, z) ? " зона" : "")
                                + (MetroService.guarded(x, (int)e.top(i) - 1, z) ? " метро" : "")
                                + (RailService.railGuard(x, (int)e.top(i) - 1, z) ? " путь" : "") + RailService.debugAt(x, z)));
                    }
                }

                say("  точки дороги %d (вид %d):%s", e.id, e.cls, sb);
            }

            if (miss > 0) {
                int x = (int)Math.floor(e.xs[first]);
                int z = (int)Math.floor(e.zs[first]);
                BlockPos q = BlockPos.containing(x, e.top(first) - 0.75, z);
                say("  нет асфальта: %d из %d, %s высота %.1f, там %s / %s", miss, gap, where(net, e, first), e.top(first), level.getBlockState(q).getBlock(), level.getBlockState(q.above()).getBlock());
            }
        }
    }

    private static boolean surface(ServerLevel level, int x, int z, double top) {
        for (int y = (int)Math.floor(top) + 1; y >= (int)Math.floor(top) - 2; y--) {
            BlockState s = level.getBlockState(new BlockPos(x, y, z));
            if (com.mavmavcat.domkredit.road.RoadBuilder.asphalt(s)) {
                return true;
            }
        }

        return false;
    }

    /** Город сверху: цвет карты с тенью по высоте — видно улицы, крыши, дыры. */
    private static void cityPicture(ServerLevel level, int above, String file) {
        int[] box = com.mavmavcat.domkredit.rail.CityBuilder.worldBox();
        if (box == null) {
            return;
        }

        int k = above < 20 ? 6 : 3;
        int feet = (int)Math.floor(com.mavmavcat.domkredit.rail.CityLife.point(0.0, 60.0, 0.0).y);
        BufferedImage im = new BufferedImage((box[2] - box[0] + 1) * k, (box[3] - box[1] + 1) * k, BufferedImage.TYPE_INT_RGB);
        for (int x = box[0]; x <= box[2]; x++) {
            int last = Integer.MIN_VALUE;
            for (int z = box[1]; z <= box[3]; z++) {
                LevelChunk c = level.getChunk(x >> 4, z >> 4);
                int y = Math.min(c.getHeight(Types.WORLD_SURFACE, x & 15, z & 15), feet + above - 1);
                BlockPos p = new BlockPos(x, y, z);
                BlockState s = c.getBlockState(p);
                while (s.getMapColor(level, p) == MapColor.NONE && p.getY() > level.getMinY()) {
                    p = p.below();
                    s = c.getBlockState(p);
                }

                MapColor.Brightness b = last == Integer.MIN_VALUE || p.getY() == last ? MapColor.Brightness.NORMAL : (p.getY() > last ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW);
                last = p.getY();
                int rgb = s.is(Blocks.WATER) ? 0x4060E0 : s.getMapColor(level, p).calculateARGBColor(b);
                for (int a = 0; a < k; a++) {
                    for (int d = 0; d < k; d++) {
                        im.setRGB((x - box[0]) * k + a, (z - box[1]) * k + d, rgb & 0xFFFFFF);
                    }
                }
            }
        }

        try {
            javax.imageio.ImageIO.write(im, "png", new File(file));
        } catch (java.io.IOException e) {
            say("город не записан: %s", e);
        }
    }
}

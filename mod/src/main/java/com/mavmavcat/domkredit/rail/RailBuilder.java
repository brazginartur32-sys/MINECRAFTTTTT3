package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.TreeTidy;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.road.RoadBuilder;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.RoadTerrain;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;

public final class RailBuilder {
    public static final int VERSION = 4;
    static final double BED = 4.7;
    static final double SHOULDER = 9.0;
    static final double PLAT_IN = 4.1;
    static final double PLAT_OUT = 8.5;
    public static final double PLAT_OUT_PUBLIC = 8.5;
    static final double PLAT_HALF = 40.0;
    static final double RIVER_LEN = 320.0;
    static final double GORGE_LEN = 200.0;
    static final int GORGE_DEPTH = 46;
    static final int MOUNTAIN = 78;
    static final double MOUNTAIN_HALF = 190.0;
    static final double TUNNEL_HALF = 6.5;
    static final int TUNNEL_TOP = 8;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final LongOpenHashSet CUT = new LongOpenHashSet();

    private RailBuilder() {
    }

    public static Long2ObjectOpenHashMap<int[]> index(RailRoute r) {
        Long2ObjectOpenHashMap<LongArrayList> tmp = new Long2ObjectOpenHashMap<>();
        LongArrayList order = new LongArrayList();

        for (int k = 0; k < r.n; k += 2) {
            double reach = r.corridor + 16;
            if (Math.abs(k - r.river) < r.riverWidth / 2 + 60) {
                reach = 340.0;
            } else if (Math.abs(k - r.gorge) < r.gorgeWidth / 2 + 30) {
                reach = 220.0;
            } else if (k > r.tunnelFrom - 160 && k < r.tunnelTo + 160) {
                reach = 304.0;
            }

            double[] f = r.dir(k);

            for (double v = -reach; v <= reach; v += 8.0) {
                int x = (int)Math.floor(r.x[k] - f[1] * v);
                int z = (int)Math.floor(r.z[k] + f[0] * v);
                long c = ChunkPos.asLong(x >> 4, z >> 4);
                LongArrayList ks = tmp.get(c);
                if (ks == null) {
                    ks = new LongArrayList();
                    tmp.put(c, ks);
                    order.add(c);
                }

                if (ks.isEmpty() || ks.getLong(ks.size() - 1) != k) {
                    ks.add(k);
                }
            }
        }

        RailRoute.Stop end = r.stops[r.stops.length - 1];
        double[] e = r.at(end.s());
        double[] ef = r.dir(end.s());
        int k0 = (int)end.s();

        for (int a = -152; a <= 152; a += 8) {
            for (int w = -128; w <= 344; w += 8) {
                int x = (int)Math.floor(e[0] + ef[0] * a - ef[1] * w);
                int z = (int)Math.floor(e[2] + ef[1] * a + ef[0] * w);
                long c = ChunkPos.asLong(x >> 4, z >> 4);
                LongArrayList ks = tmp.get(c);
                if (ks == null) {
                    ks = new LongArrayList();
                    tmp.put(c, ks);
                    order.add(c);
                }

                long kk = Math.min(r.n - 1, Math.max(0, k0 + a));
                if (ks.isEmpty() || ks.getLong(ks.size() - 1) != kk) {
                    ks.add(kk);
                }
            }
        }

        Long2ObjectOpenHashMap<int[]> out = new Long2ObjectOpenHashMap<>();

        for (long c : order) {
            LongArrayList ks = tmp.get(c);
            int lo = (int)ks.getLong(0);
            int hi = (int)ks.getLong(ks.size() - 1);
            out.put(c, new int[]{Math.max(0, Math.min(lo, hi) - 24), Math.min(r.n - 1, Math.max(lo, hi) + 24)});
        }

        return out;
    }

    public static LongArrayList order(RailRoute r, Long2ObjectOpenHashMap<int[]> index) {
        LongArrayList o = new LongArrayList(index.keySet());
        o.sort((a, b) -> {
            int[] u = index.get(a);
            int[] v = index.get(b);
            int d = Integer.compare(stage(r, u), stage(r, v));
            return d != 0 ? d : Integer.compare(u[0], v[0]);
        });
        return o;
    }

    /**
     * Очередь фоновой стройки: домашний вокзал, потом сразу Штайнбург, потом перегон между ними. Перегон достраивается
     * перед самым поездом, а город к приезду должен стоять готовым — раньше он был последним и строился на глазах, с тормозами.
     */
    private static int stage(RailRoute r, int[] range) {
        return range[0] < 400 ? 0 : (range[1] > r.length - 420.0 ? 1 : 2);
    }

    static RailBuilder.Place place(RailRoute r, double px, double pz, int lo, int hi) {
        int best = lo;
        double bd = Double.MAX_VALUE;

        for (int k = lo; k <= hi; k++) {
            double dx = px - r.x[k];
            double dz = pz - r.z[k];
            double d = dx * dx + dz * dz;
            if (d < bd) {
                bd = d;
                best = k;
            }
        }

        double[] f = r.dir(best);
        double dx = px - r.x[best];
        double dz = pz - r.z[best];
        return new RailBuilder.Place(best + dx * f[0] + dz * f[1], dx * -f[1] + dz * f[0], best);
    }

    static double[] riverUW(RailRoute r, double px, double pz) {
        return crossUW(r, r.river, px, pz, 26.0, 95.0);
    }

    static double[] gorgeUW(RailRoute r, double px, double pz) {
        return crossUW(r, r.gorge, px, pz, 9.0, 60.0);
    }

    private static double[] crossUW(RailRoute r, double at, double px, double pz, double amp, double wave) {
        double[] c = r.at(at);
        double[] f = r.dir(at);
        double dx = px - c[0];
        double dz = pz - c[2];
        double u = dx * -f[1] + dz * f[0];
        double w = dx * f[0] + dz * f[1];
        double bend = amp * Math.sin(u / wave) * Mth.clamp((Math.abs(u) - 40.0) / 60.0, 0.0, 1.0);
        return new double[]{u, w - bend};
    }

    static boolean put(ServerLevel level, BlockPos pos, BlockState st, int flags) {
        if (MetroService.guarded(pos.getX(), pos.getY(), pos.getZ()) || com.mavmavcat.domkredit.road.Zones.protectedAt(pos.getX(), pos.getY(), pos.getZ())) {
            return false;
        }

        BlockState cur = level.getBlockState(pos);
        if ((cur.is(BlockTags.LOGS) || cur.getBlock() instanceof LeavesBlock) && cur != st) {
            CUT.add(TreeTidy.key(pos.getX(), pos.getZ()));
        }

        return level.setBlock(pos, st, flags);
    }

    public static void build(ServerLevel level, RailRoute r, int cx, int cz, int[] range, RoadTerrain terrain, List<int[]> houses) {
        LevelChunk chunk = level.getChunk(cx, cz);
        MutableBlockPos pos = new MutableBlockPos();
        int minY = level.getMinY() + 1;

        for (WaterAnimal e : level.getEntitiesOfClass(WaterAnimal.class, new AABB(cx << 4, minY, cz << 4, (cx << 4) + 16, level.getMaxY(), (cz << 4) + 16))) {
            e.discard();
        }

        List<Runnable> later = new ArrayList<>();
        List<double[]> decks = new ArrayList<>();
        CUT.clear();
        int[] land = land(chunk, r, cx << 4, cz << 4, range, terrain, RailNet.get(level.getServer()).dried);

        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = (cx << 4) + lx;
                int z = (cz << 4) + lz;
                RailBuilder.Place pl = place(r, x + 0.5, z + 0.5, range[0], range[1]);
                int ct = RailCrossings.crossTop(x, z);
                if (ct != Integer.MIN_VALUE && !inHouse(x, z, houses)) {
                    decks.add(new double[]{x, z, ct, r.at(Mth.clamp(pl.s(), 0.0, r.length))[1], Math.abs(pl.v())});
                }

                // за тупиком дорога важнее последних метров насыпи
                boolean onBed = Math.abs(pl.v()) <= 4.7 && pl.s() >= -2.0 && pl.s() <= r.length + 2.0 && !(pl.s() < 2.0 && asphalt(x, z));
                RailRoute.Stop fin = r.stops[r.stops.length - 1];
                boolean road = !onBed
                    && !RailRoad.strip(r, pl, 0.0)
                    && !RailRoad.underStation(r, pl)
                    && !CityBuilder.inCity((int)Math.floor(pl.s() - fin.s()), (int)Math.floor(pl.v()))
                    && RoadService.footprint(x, z) >= 0;
                // Штайнбург строится целиком, что бы ни было на этом месте раньше: дом с дырой до воды никому не нужен
                boolean core = CityBuilder.core((int)Math.floor(pl.s() - fin.s()), (int)Math.floor(pl.v()));
                // и у самого города: что глубже улиц на шесть блоков — овраг с шахтой, руины или корабль на дне, а не чей-то дом
                boolean city = CityBuilder.inCity((int)Math.floor(pl.s() - fin.s()), (int)Math.floor(pl.v()));
                if (!inHouse(x, z, houses) && !road && (onBed || core || RailRoad.strip(r, pl, 0.0) || city && ground(chunk, x, z) < platTop(r.at(fin.s())[1]) - 6 || !protectedColumn(chunk, x, z, houses, city ? 0 : 2, pos))) {
                    column(level, chunk, r, x, z, pl, pos, minY, terrain, land, later);
                }
            }
        }

        for (Runnable run : later) {
            run.run();
        }

        for (double[] d : decks) {
            RailCrossings.deck(level, (int)d[0], (int)d[1], (int)d[2], d[3], d[4], pos);
        }

        RailCrossings.gates(level, cx, cz, pos);
        settle(level, cx, cz, pos);
        RoadBuilder.fences(level, cx, cz, true);
        if (!CUT.isEmpty()) {
            RoadBuilder.Painter p = new RoadBuilder.Painter(level, cx << 4, cz << 4, (cx << 4) + 15, (cz << 4) + 15, houses);
            p.tidyTrees(CUT);
        }
    }

    /**
     * Земля чанка у Штайнбурга без провалов: устье пещеры или промоина не должны тянуть за собой вниз откос вокруг города.
     * Высота берётся из рельефа мира и сглаживается, поэтому на границах чанков ступенек нет. null — города здесь нет.
     * Вторая половина ответа — верх моря, которое прошлая версия мода осушила у берега (dried), или MIN_VALUE.
     */
    private static int[] land(LevelChunk chunk, RailRoute r, int x0, int z0, int[] range, RoadTerrain terrain, boolean dried) {
        if (terrain == null) {
            return null;
        }

        RailRoute.Stop fin = r.stops[r.stops.length - 1];
        boolean near = false;
        for (int k = 0; k < 4 && !near; k++) {
            RailBuilder.Place pl = place(r, x0 + (k & 1) * 15 + 0.5, z0 + (k >> 1) * 15 + 0.5, range[0], range[1]);
            int a = (int)Math.floor(pl.s() - fin.s());
            int w = (int)Math.floor(pl.v());
            near = CityBuilder.inCity(a, w) && !CityBuilder.core(a, w);
        }

        if (!near) {
            return null;
        }

        // точки через 4 блока, на 16 блоков шире чанка
        int[] xs = new int[169];
        int[] zs = new int[169];
        for (int i = 0; i < 169; i++) {
            xs[i] = x0 - 16 + i / 13 * 4;
            zs[i] = z0 - 16 + i % 13 * 4;
        }

        terrain.prefetch(xs, zs, 169);
        int[] bed = new int[169];
        boolean[] damp = new boolean[169];
        for (int i = 0; i < 169; i++) {
            int depth = terrain.depth(xs[i], zs[i]);
            bed[i] = terrain.surface(xs[i], zs[i]) - depth;
            damp[i] = depth > 0;
        }

        // узлы через 4 блока: средняя по счёту высота в квадрате 33×33 — бездонный провал генератора шириной
        // в десяток блоков её не сдвигает (среднее арифметическое он утягивал за собой на двадцать блоков вниз)
        int[] knots = new int[25];
        int[] near81 = new int[81];
        for (int k = 0; k < 25; k++) {
            for (int q = 0; q < 81; q++) {
                near81[q] = bed[(k / 5 + q / 9) * 13 + k % 5 + q % 9];
            }

            java.util.Arrays.sort(near81);
            knots[k] = near81[44];
        }

        int[] raw = new int[256];
        for (int i = 0; i < 256; i++) {
            raw[i] = ground(chunk, x0 + (i >> 4), z0 + (i & 15));
        }

        int sea = chunk.getLevel().getSeaLevel() - 1;
        int[] out = new int[512];
        for (int i = 0; i < 256; i++) {
            int kx = (i >> 4) / 4;
            int kz = (i & 15) / 4;
            double fx = (i >> 4) % 4 / 4.0;
            double fz = (i & 15) % 4 / 4.0;
            double low = Mth.lerp2(fx, fz, knots[kx * 5 + kz], knots[(kx + 1) * 5 + kz], knots[kx * 5 + kz + 1], knots[(kx + 1) * 5 + kz + 1]);
            boolean wet = false;
            for (int q = 0; q < 16; q++) {
                wet |= damp[(kx + 3 + q / 4) * 13 + kz + 3 + q % 4];
            }

            out[i] = Math.max(raw[i], (int)Math.round(low) - 4);
            if (dried) {
                // откос здесь уже насыпан прошлой версией: провалы в нём меряем по нему самому
                out[i] = Math.max(out[i], median(raw, i) - 2);
            }

            out[256 + i] = dried && wet && out[i] < sea ? sea : Integer.MIN_VALUE;
            if (dried && !wet) {
                // дальше от берега суша не ниже моря: иначе у последней клетки воды стояла бы её стенка
                out[i] = Math.max(out[i], sea);
            }
        }

        return out;
    }

    /** Средняя по счёту высота земли в квадрате 9×9 вокруг клетки (в пределах чанка). */
    private static int median(int[] raw, int i) {
        int[] near = new int[81];
        int n = 0;
        for (int lx = Math.max(0, (i >> 4) - 4); lx <= Math.min(15, (i >> 4) + 4); lx++) {
            for (int lz = Math.max(0, (i & 15) - 4); lz <= Math.min(15, (i & 15) + 4); lz++) {
                near[n++] = raw[lx << 4 | lz];
            }
        }

        java.util.Arrays.sort(near, 0, n);
        return near[n / 2];
    }

    /** Здесь проезжая часть или обочина обычной дороги. */
    static boolean asphalt(int x, int z) {
        int f = RoadService.footprint(x, z);
        return f >= 0 && (f & 3) <= 1;
    }

    /** Висящий над пустотой гравий/песок после стройки закрепляется, чтобы не сыпался на пути и соседнюю дорогу. */
    static void settle(ServerLevel level, int cx, int cz, MutableBlockPos pos) {
        for (int x = cx << 4; x < (cx << 4) + 16; x++) {
            for (int z = cz << 4; z < (cz << 4) + 16; z++) {
                int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                for (int y = top; y >= top - 30 && y > level.getMinY(); y--) {
                    BlockState s = level.getBlockState(pos.set(x, y, z));
                    if (s.getBlock() instanceof net.minecraft.world.level.block.FallingBlock && com.mavmavcat.domkredit.road.RoadBuilder.natural(s)) {
                        BlockState below = level.getBlockState(pos.set(x, y - 1, z));
                        if (below.isAir() || !below.getFluidState().isEmpty() || com.mavmavcat.domkredit.road.RoadBuilder.vegetation(below) && !below.is(BlockTags.LOGS)) {
                            put(level, new BlockPos(x, y, z), com.mavmavcat.domkredit.road.RoadBuilder.stable(s), 18);
                        }
                    }
                }
            }
        }
    }

    static boolean protectedColumn(LevelChunk chunk, int x, int z, List<int[]> houses, MutableBlockPos pos) {
        return protectedColumn(chunk, x, z, houses, 2, pos);
    }

    /** under — на сколько блоков смотреть вглубь: у города (0) балки шахты под самым дном моря — не чья-то постройка. */
    private static boolean protectedColumn(LevelChunk chunk, int x, int z, List<int[]> houses, int under, MutableBlockPos pos) {
        if (inHouse(x, z, houses)) {
            return true;
        }

        int top = ground(chunk, x, z);
        for (int y = top - under; y <= top + 8; y++) {
            pos.set(x, y, z);
            BlockState st = chunk.getBlockState(pos);
            if (!st.isAir() && !st.canBeReplaced() && !natural(st) && !ours(st)) {
                return true;
            }
        }

        return false;
    }

    static boolean inHouse(int x, int z, List<int[]> houses) {
        for (int[] h : houses) {
            if (x >= h[0] - 3 && x <= h[2] + 3 && z >= h[1] - 3 && z <= h[3] + 3) {
                return true;
            }
        }

        return false;
    }

    static boolean natural(BlockState st) {
        Block b = st.getBlock();
        String id = BuiltInRegistries.BLOCK.getKey(b).getPath();
        if (id.endsWith("_ore")
            || id.startsWith("infested_")
            || id.contains("moss")
            || id.contains("mushroom")
            || id.contains("roots")
            || id.contains("dripleaf")
            || id.contains("vine")
            || id.contains("lichen")
            || id.equals("lily_pad")
            || id.equals("kelp_plant")
            || id.equals("kelp")
            || id.contains("coral")
            || id.equals("mud")
            || id.equals("packed_mud")
            || id.contains("basalt")) {
            return true;
        } else {
            return !st.liquid()
                    && !(b instanceof LeavesBlock)
                    && !st.is(BlockTags.LOGS)
                    && !st.is(BlockTags.DIRT)
                    && !st.is(BlockTags.SAND)
                    && !st.is(BlockTags.BASE_STONE_OVERWORLD)
                    && !st.is(BlockTags.TERRACOTTA)
                    && !st.is(BlockTags.ICE)
                    && !st.is(BlockTags.SNOW)
                    && !st.is(BlockTags.FLOWERS)
                    && !st.is(BlockTags.SAPLINGS)
                ? b == Blocks.GRAVEL
                    || b == Blocks.CLAY
                    || b == Blocks.SANDSTONE
                    || b == Blocks.RED_SANDSTONE
                    || b == Blocks.CALCITE
                    || b == Blocks.SNOW_BLOCK
                    || b == Blocks.POWDER_SNOW
                    || b == Blocks.DRIPSTONE_BLOCK
                    || b == Blocks.POINTED_DRIPSTONE
                    || b == Blocks.COBBLESTONE
                    || b == Blocks.MOSSY_COBBLESTONE
                    || b == Blocks.BROWN_MUSHROOM_BLOCK
                    || b == Blocks.RED_MUSHROOM_BLOCK
                    || b == Blocks.MUSHROOM_STEM
                    || b == Blocks.BAMBOO
                    || b == Blocks.SUGAR_CANE
                    || b == Blocks.CACTUS
                    || b == Blocks.PUMPKIN
                    || b == Blocks.MELON
                    || b == Blocks.BEE_NEST
                    || b == Blocks.SWEET_BERRY_BUSH
                    || b == Blocks.AMETHYST_BLOCK
                    || b == Blocks.OBSIDIAN
                    || b == Blocks.MAGMA_BLOCK
                : true;
        }
    }

    static boolean ours(BlockState st) {
        Block b = st.getBlock();
        return b == Blocks.STONE_BRICKS
            || b == Blocks.CHISELED_STONE_BRICKS
            || b == Blocks.DEEPSLATE_BRICKS
            || b == Blocks.STONE_BRICK_WALL
            || b == Blocks.STONE_BRICK_SLAB
            || b == Blocks.POLISHED_ANDESITE
            || b == Blocks.SMOOTH_STONE
            || b == Blocks.YELLOW_CONCRETE
            || b == Blocks.DARK_OAK_SLAB
            || b == Blocks.DARK_OAK_FENCE
            || b == Blocks.SPRUCE_STAIRS
            || b == Blocks.SPRUCE_WALL_SIGN
            || b == Blocks.WHITE_TERRACOTTA
            || b == Blocks.RED_TERRACOTTA
            || b == Blocks.GLASS
            || b == Blocks.IRON_BARS
            || b == Blocks.SPRUCE_SIGN
            || b == Blocks.CUT_SANDSTONE_SLAB
            || b == Blocks.WATER
            || b == Blocks.POLISHED_DIORITE
            || b == Blocks.OCHRE_FROGLIGHT
            || b == Blocks.FARMLAND
            || b == Blocks.WHEAT
            || b == Blocks.POTATOES
            || b == Blocks.WHITE_CONCRETE
            || b == Blocks.LIGHT_GRAY_CONCRETE
            || b == Blocks.GRAY_CONCRETE
            || b == Blocks.BLACK_CONCRETE
            || b == Blocks.GLASS_PANE
            || b == Blocks.SMOOTH_QUARTZ
            || b == Blocks.SMOOTH_QUARTZ_SLAB
            || b == Blocks.SPRUCE_PLANKS
            || b == Blocks.LANTERN
            || b == Blocks.DARK_PRISMARINE
            || b == Blocks.LIGHTNING_ROD
            || b == Blocks.DARK_OAK_WALL_SIGN
            || b == Blocks.GREEN_CONCRETE
            || b == Blocks.SMOOTH_STONE_SLAB
            || b == Blocks.SPRUCE_LOG
            || b == Blocks.SPRUCE_FENCE
            || b == Blocks.SPRUCE_SLAB
            || b == Blocks.LADDER
            || b == Blocks.BLUE_WOOL
            || b == Blocks.YELLOW_WOOL
            || b == Blocks.GREEN_WOOL
            || b == Blocks.WHITE_WOOL
            || b == Blocks.IRON_BLOCK;
    }

    /** Верхний блок самой земли: карта высот считает землёй и кроны деревьев, и тогда грунт насыпался прямо на листву. */
    private static int ground(LevelChunk chunk, int x, int z) {
        return ground(chunk, x, z, Integer.MAX_VALUE);
    }

    /** То же под готовым виадуком: ищем землю ниже deck, мимо опор. */
    private static int ground(LevelChunk chunk, int x, int z, int deck) {
        int top = chunk.getHeight(Types.OCEAN_FLOOR, x & 15, z & 15);
        MutableBlockPos p = new MutableBlockPos();
        boolean under = top >= deck;
        int y = under ? deck - 1 : top;
        int stop = y - (under ? 120 : 48);
        while (y > chunk.getMinY() && y > stop) {
            BlockState st = chunk.getBlockState(p.set(x, y, z));
            if (firm(st) && !(under && (st.is(Blocks.STONE_BRICKS) || st.is(Blocks.CHISELED_STONE_BRICKS)))) {
                break;
            }

            y--;
        }

        return y;
    }

    /** Низ полотна виадука (путь или трасса рядом) над этим местом; MAX_VALUE — над ним ничего нет. */
    static int deckBottom(RailRoute r, RailBuilder.Place pl) {
        if (pl.s() < 0.0 || pl.s() > r.length || RailSpans.into(pl.s()) < 0) {
            return Integer.MAX_VALUE;
        }

        if (Math.abs(pl.v()) <= 7.0) {
            return (int)Math.floor(r.at(pl.s())[1]) - 5;
        }

        return RailRoad.strip(r, pl, 0.5) ? RailRoad.top(r, pl.s()) - 4 : Integer.MAX_VALUE;
    }

    /** Земля, камень или постройка — не воздух, не вода, не трава и не дерево. */
    public static boolean firm(BlockState st) {
        return st.blocksMotion()
            && !(st.getBlock() instanceof LeavesBlock)
            && !st.is(BlockTags.LOGS)
            && !st.is(Blocks.BAMBOO)
            && !st.is(Blocks.CACTUS)
            && !st.is(Blocks.BEE_NEST)
            && !st.is(Blocks.RED_MUSHROOM_BLOCK)
            && !st.is(Blocks.BROWN_MUSHROOM_BLOCK)
            && !st.is(Blocks.MUSHROOM_STEM);
    }

    private static void column(
        ServerLevel level,
        LevelChunk chunk,
        RailRoute r,
        int x,
        int z,
        RailBuilder.Place pl,
        MutableBlockPos pos,
        int minY,
        RoadTerrain terrain,
        int[] land,
        List<Runnable> later
    ) {
        RailRoute.Stop end = r.stops[r.stops.length - 1];
        int ca = (int)Math.floor(pl.s() - end.s());
        int cw = (int)Math.floor(pl.v());
        if (!CityBuilder.inCity(ca, cw) || !(Math.abs(pl.v()) > 9.5) && !(pl.s() > r.length - 2.0)) {
            double s = Mth.clamp(pl.s(), 0.0, r.length);
            double av = Math.abs(pl.v());
            double yr = r.at(s)[1];
            int bed = (int)Math.floor(yr) - 1;
            int nat = ground(chunk, x, z, deckBottom(r, pl));
            boolean onAxis = pl.s() >= -2.0 && pl.s() <= r.length + 2.0;
            double[] ruw = riverUW(r, x + 0.5, z + 0.5);
            double[] guw = gorgeUW(r, x + 0.5, z + 0.5);
            boolean tunnel = onAxis && s > r.tunnelFrom && s < r.tunnelTo;
            int target = nat;
            double corridor = r.corridor;
            if (onAxis && av < corridor + 24.0) {
                double over = av <= 9.0 ? 0.0 : av - 9.0;
                int formation = av <= 4.7 ? bed : bed - (av <= 9.0 ? 0 : 1);
                if (nat > formation) {
                    target = (int)Math.round(Math.min(nat, formation + over / 2.5));
                } else {
                    target = (int)Math.round(Math.max(nat, formation - over / 2.0));
                }

                if (fields(r, s) && av > 9.0 && av <= corridor - 8.0) {
                    target = formation - 1;
                }

                if (av > corridor) {
                    double f = (av - corridor) / 24.0;
                    target = (int)Math.round(target + (nat - target) * f);
                }

                int road = RailRoad.target(r, pl, bed, nat, corridor);
                if (road != Integer.MIN_VALUE) {
                    target = road;
                }
            }

            // виадук: земля остаётся как есть, у концов насыпь сходит на нет откосом
            int span = onAxis ? RailSpans.into(s) : -1;
            if (span >= 0 && target > nat) {
                target = Math.max(nat, target - span);
            }

            int mountain = RailRoad.mountain(r, pl, mountainTop(r, pl, yr));
            if (mountain > target) {
                target = mountain;
            }

            int water = Integer.MIN_VALUE;
            double rw = r.riverWidth / 2.0;
            if (!RailSpans.dry() && Math.abs(ruw[0]) < 320.0 && Math.abs(ruw[1]) < rw + 14.0) {
                double[] c = r.at(r.river);
                int wl = (int)Math.floor(c[1]) - 6;
                double aw = Math.abs(ruw[1]);
                double fade = Mth.clamp((320.0 - Math.abs(ruw[0])) / 40.0, 0.0, 1.0);
                if (aw < rw && Math.abs(ruw[0]) < 308.0) {
                    int depth = (int)Math.round(2.0 + 5.0 * (1.0 - aw / rw * (aw / rw)) * fade);
                    target = Math.min(target, wl - depth);
                    water = wl;
                } else {
                    target = Math.max(wl + 1, Math.min(target, wl + 1 + (int)Math.round(Math.max(0.0, aw - rw) * 0.6)));
                }
            }

            double gw = r.gorgeWidth / 2.0;
            if (Math.abs(guw[0]) < 200.0 && Math.abs(guw[1]) < gw) {
                double[] c = r.at(r.gorge);
                double aw = Math.abs(guw[1]);
                double fade = Mth.clamp((200.0 - Math.abs(guw[0])) / 50.0, 0.0, 1.0);
                double edge = Mth.clamp((gw - aw) / (gw - 9.0), 0.0, 1.0);
                int depth = (int)Math.round(46.0 * Math.pow(edge, 0.55) * fade);
                int floor = (int)Math.floor(c[1]) - 1 - depth;
                if (floor < target) {
                    target = floor;
                    if (aw < 4.0 && depth > 23) {
                        water = floor + 1;
                    }
                }
            }

            int top = Math.max(nat, target) + 2;
            int bottom = Math.min(nat, target) - 4;

            if (span >= 0) {
                if (target == nat) {
                    bottom = nat + 1;
                }

                // под мостом не трогаем ни воду, ни деревья; чистим только габарит поезда
                if (target >= nat) {
                    top = target - 8;
                }

                if (av <= 9.0) {
                    for (int y = bed - 1; y <= bed + 10; y++) {
                        BlockState cur = level.getBlockState(pos.set(x, y, z));
                        if (y > nat && y > target && !cur.isAir() && (y > bed || cur.getFluidState().isEmpty())) {
                            put(level, pos, AIR, 2);
                        }
                    }
                }
            }

            for (int y = Math.max(minY, bottom); y <= top + (mountain > 0 ? 0 : 8); y++) {
                pos.set(x, y, z);
                BlockState want;
                if (y <= target) {
                    want = earth(r, pl, s, av, y, target, bed, water != Integer.MIN_VALUE, tunnel, onAxis);
                } else if (water != Integer.MIN_VALUE && y <= water) {
                    want = Blocks.WATER.defaultBlockState();
                } else {
                    want = AIR;
                }

                BlockState cur = chunk.getBlockState(pos);
                // море и озеро у насыпи остаются: иначе вдоль неё стояли сухие ямы со стенами воды
                if (want == AIR && water == Integer.MIN_VALUE && y < bed && !cur.getFluidState().isEmpty()) {
                    continue;
                }

                if (!CityBuilder.keeps(level, pos, cur)) {
                    boolean tree = cur.is(BlockTags.LOGS) || cur.getBlock() instanceof LeavesBlock;
                    if (want == AIR && av > corridor && (tree || y > Math.max(nat, target) + 1 && !cur.canBeReplaced())) {
                        if (tree && y <= Math.max(nat, target) + 1) {
                            CUT.add(TreeTidy.key(x, z));
                        }
                    } else if (cur != want) {
                        if (tree) {
                            CUT.add(TreeTidy.key(x, z));
                        }

                        put(level, pos, want, 2);
                    }
                }
            }

            if (tunnel && av < 8.5) {
                for (int y = bed - 1; y <= bed + 8 + 2; y++) {
                    pos.set(x, y, z);
                    BlockState want = tunnelBlock(av, y - bed, (int)s);
                    if (want != null) {
                        put(level, pos, want, 2);
                    }
                }
            }

            if (onAxis) {
                RailRoad.column(level, r, x, z, pl, pos);
                RailRoad.checkpoint(level, r, x, z, pl, pos, later);
            }

            if (onAxis) {
                structures(level, r, x, z, pl, s, av, yr, bed, target, pos, later);
            }
        } else {
            double[] ef = r.dir(end.s());
            double eyr = r.at(end.s())[1];
            CityBuilder.column(
                level,
                x,
                z,
                ca,
                cw,
                platTop(eyr) + 1,
                ground(chunk, x, z) + 1,
                land == null ? Integer.MIN_VALUE : land[(x & 15) << 4 | z & 15] + 1,
                land == null ? Integer.MIN_VALUE : land[256 + ((x & 15) << 4 | z & 15)],
                RailStations.cardinal(ef[0], ef[1]),
                RailStations.cardinal(-ef[1], ef[0]),
                pos,
                later
            );
            if (RailRoad.strip(r, pl, 0.0)) {
                if (pl.s() < RailRoad.cityCore(r)) {
                    RailRoad.column(level, r, x, z, pl, pos);
                } else {
                    RailRoad.city(level, r, x, z, pl, platTop(eyr) + 1, pos);
                }
            }
        }
    }

    static int mountainTop(RailRoute r, RailBuilder.Place pl, double yr) {
        double mid = (r.tunnelFrom + r.tunnelTo) / 2.0;
        double half = (r.tunnelTo - r.tunnelFrom) / 2.0 + 150.0;
        double fs = 1.0 - Math.abs(pl.s() - mid) / half;
        if (fs <= 0.0) {
            return 0;
        }

        double fv = Math.exp(-(pl.v() / 190.0) * (pl.v() / 190.0));
        double noise = 6.0 * Math.sin(pl.v() / 23.0 + pl.s() / 37.0) + 4.0 * Math.sin(pl.s() / 13.0 - pl.v() / 17.0);
        double h = 78.0 * Math.sin(fs * Math.PI / 2.0) * fv + noise * fv;
        if (pl.s() < r.tunnelFrom || pl.s() > r.tunnelTo) {
            double out = pl.s() < r.tunnelFrom ? r.tunnelFrom - pl.s() : pl.s() - r.tunnelTo;
            double face = Math.abs(pl.v()) <= 7.5 ? 0.0 : Math.max(0.0, 12.0 - out * 3.0);
            double cut = Math.max(0.0, Math.abs(pl.v()) - 9.0 - 1.0) * 1.1;
            h = Math.min(h, face + cut);
        }

        double cityStart = r.stops[r.stops.length - 1].s() - 112.0 - 16.0 - 24.0;
        if (pl.s() > r.tunnelTo) {
            h *= Mth.clamp((cityStart - pl.s()) / 50.0, 0.0, 1.0);
        }

        return h < 2.0 ? 0 : (int)Math.floor(yr) + (int)h;
    }

    private static BlockState earth(
        RailRoute r, RailBuilder.Place pl, double s, double av, int y, int target, int bed, boolean wet, boolean tunnel, boolean onAxis
    ) {
        int below = target - y;
        boolean mountain = onAxis && s > r.tunnelFrom - 150 && s < r.tunnelTo + 150 && target > bed + 6;
        if (wet) {
            return below == 0 ? Blocks.SAND.defaultBlockState() : (below < 3 ? Blocks.GRAVEL.defaultBlockState() : Blocks.STONE.defaultBlockState());
        }

        if (onAxis && av <= 4.7 && target == bed && !tunnel) {
            return below < 1 ? Blocks.GRAVEL.defaultBlockState() : Blocks.STONE.defaultBlockState();
        }

        if (mountain) {
            if (below == 0) {
                return target > bed + 55
                    ? Blocks.SNOW_BLOCK.defaultBlockState()
                    : (target > bed + 30 ? Blocks.STONE.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
            } else {
                return below < 3 && target <= bed + 30 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
            }
        } else if (below != 0) {
            return below < 4 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
        } else {
            return onAxis && av <= 9.0 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
        }
    }

    private static BlockState tunnelBlock(double av, int h, int s) {
        if (h < 0) {
            return av <= 4.7 ? Blocks.GRAVEL.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
        }

        double roof = 8.0 - Math.max(0.0, av - 3.5) * 0.9;
        if (av <= 6.5 && h >= 1 && h <= roof) {
            return AIR;
        }

        if (av <= 8.0 && h <= roof + 1.5) {
            if (h == 4 && av > 6.5 && s % 24 == 0) {
                return Blocks.OCHRE_FROGLIGHT.defaultBlockState();
            } else {
                return s % 12 == 0 ? Blocks.DEEPSLATE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
            }
        } else if (h == 0 && av <= 6.5) {
            return av <= 4.7 ? Blocks.GRAVEL.defaultBlockState() : Blocks.POLISHED_ANDESITE.defaultBlockState();
        } else {
            return null;
        }
    }

    private static void structures(
        ServerLevel level,
        RailRoute r,
        int x,
        int z,
        RailBuilder.Place pl,
        double s,
        double av,
        double yr,
        int bed,
        int target,
        MutableBlockPos pos,
        List<Runnable> later
    ) {
        for (RailRoute.Stop st : r.stops) {
            if (st.kind() == 2) {
                int ba = (int)Math.floor(s - st.s());
                int bw = (int)Math.floor(pl.v() - 8.5 - 1.0);
                if (pl.v() > 0.0 && Math.abs(ba) <= 18 && bw >= -1 && bw <= 9) {
                    double[] f = r.dir(st.s());
                    int top = platTop(r.at(st.s())[1]);
                    RailStations.border(level, x, z, ba, bw, top, RailStations.cardinal(-f[1], f[0]), pos, later);
                }
            }
        }

        RailRoute.Stop home = r.stops[0];
        int ha = (int)Math.floor(s - home.s());
        int hw = (int)Math.floor(pl.v() - 10.0);
        if (pl.v() > 0.0 && Math.abs(ha) <= 21 && hw >= -1 && hw <= 13) {
            double[] f = r.dir(home.s());
            int top = platTop(r.at(home.s())[1]);
            RailStations.home(level, x, z, ha, hw, top, RailStations.cardinal(f[0], f[1]), RailStations.cardinal(-f[1], f[0]), pos, later);
        }

        if (pl.v() > 0.0 && Math.abs(ha) <= 23 && hw >= 14 && hw <= 23) {
            double[] f = r.dir(home.s());
            int top = platTop(r.at(home.s())[1]);
            RailStations.square(level, x, z, ha, hw, top, RailStations.cardinal(-f[1], f[0]), pos, later);
        }

        for (RailRoute.Stop st : r.stops) {
            double ds = s - st.s();
            if (Math.abs(ds) <= 41.0 && av >= 4.1 && av <= 9.5) {
                platform(level, r, x, z, pl, st, ds, av, yr, pos, later);
            }
        }

        RailRoute.Stop fin = r.stops[r.stops.length - 1];
        double fds = s - fin.s();
        if (Math.abs(fds) <= 44.0 && av <= 9.5) {
            int top = platTop(r.at(fin.s())[1]);
            boolean rib = Math.floorMod((int)Math.floor(fds), 6) == 0;
            pos.set(x, top + 9, z);
            put(level, pos, rib ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.GLASS.defaultBlockState(), 2);
            if (rib && av > 8.5 && av <= 9.5) {
                for (int y = top + 1; y <= top + 8; y++) {
                    pos.set(x, y, z);
                    put(level, pos, Blocks.IRON_BARS.defaultBlockState(), 2);
                }
            }
        }

        double rw = r.riverWidth / 2.0 + 10.0;
        boolean over = RailSpans.into(s) >= 0;
        if (Math.abs(s - r.river) <= rw && av <= 5.7 && !over) {
            pos.set(x, bed, z);
            put(level, pos, av <= 4.7 ? Blocks.GRAVEL.defaultBlockState() : Blocks.POLISHED_ANDESITE.defaultBlockState(), 2);
            pos.set(x, bed - 1, z);
            put(level, pos, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
            pos.set(x, bed - 2, z);
            put(level, pos, Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 2);
            if (Math.abs(((s - r.river) % 24.0 + 24.0) % 24.0 - 12.0) < 2.5 && av <= 4.5) {
                for (int y = bed - 3; y > bed - 30; y--) {
                    pos.set(x, y, z);
                    BlockState cur = level.getBlockState(pos);
                    if (!cur.isAir() && !cur.liquid() && y < bed - 8) {
                        break;
                    }

                    put(level, pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
                }
            }
        }

        double gw = r.gorgeWidth / 2.0 + 6.0;
        if (Math.abs(s - r.gorge) <= gw && av <= 6.0 && !over) {
            double ph = ((s - r.gorge) % 22.0 + 22.0) % 22.0;
            viaduct(level, x, z, Math.min(ph, 22.0 - ph), av, bed, pos);
        }

        if (av <= 6.0 && over) {
            viaduct(level, x, z, RailSpans.fromPier(s), av, bed, pos);
        }

        for (int at : new int[]{r.tunnelFrom, r.tunnelTo}) {
            double ds = Math.abs(s - at);
            if (ds < 1.5 && av < 10.5) {
                portal(level, x, z, av, bed, pos);
            }
        }

        if (av > 12.0 && av < r.corridor && target >= bed - 3 && target <= bed + 6 && !RailRoad.strip(r, pl, 4.0)) {
            int seed = Mth.murmurHash3Mixer(x * 73856093 ^ z * 19349663);
            if (s > r.forestFrom && s < r.forestTo) {
                if ((seed & 63) == 0 && (x & 15) > 2 && (x & 15) < 13 && (z & 15) > 2 && (z & 15) < 13) {
                    int top = target;
                    later.add(() -> tree(level, x, top + 1, z, seed));
                }
            } else if (fields(r, s) && av > 15.0 && av <= r.corridor - 8) {
                field(level, x, z, target, seed, pos, av <= r.corridor - 11);
            }
        }
    }

    private static void platform(
        ServerLevel level,
        RailRoute r,
        int x,
        int z,
        RailBuilder.Place pl,
        RailRoute.Stop st,
        double ds,
        double av,
        double yr,
        MutableBlockPos pos,
        List<Runnable> later
    ) {
        int top = platTop(yr);
        boolean slab = platSlab(yr);
        boolean edge = av < 5.1;
        boolean end = Math.abs(ds) > 40.0;
        if (!end) {
            for (int y = top - 3; y <= top; y++) {
                pos.set(x, y, z);
                BlockState want = y < top
                    ? Blocks.STONE_BRICKS.defaultBlockState()
                    : (
                        edge
                            ? Blocks.YELLOW_CONCRETE.defaultBlockState()
                            : (st.kind() == 0 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState())
                    );
                put(level, pos, want, 2);
            }

            if (slab) {
                pos.set(x, top + 1, z);
                put(level, pos, (edge ? Blocks.CUT_SANDSTONE_SLAB : Blocks.SMOOTH_STONE_SLAB).defaultBlockState(), 2);
            }

            for (int y = top + (slab ? 2 : 1); y <= top + 5; y++) {
                pos.set(x, y, z);
                if (!level.getBlockState(pos).isAir()) {
                    put(level, pos, AIR, 2);
                }
            }

            boolean canopy = Math.abs(ds) < (st.kind() == 1 ? 9 : 26);
            double outer = 8.5;
            if (canopy && av > 5.6) {
                pos.set(x, top + 5, z);
                put(level, pos, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), 2);
                if (av > outer - 0.8 && Math.abs(((int)Math.floor(ds) % 6 + 6) % 6) == 0) {
                    for (int y = top + 1; y <= top + 4; y++) {
                        pos.set(x, y, z);
                        put(level, pos, Blocks.DARK_OAK_FENCE.defaultBlockState(), 2);
                    }
                }
            }

            int ids = (int)Math.floor(ds);
            if (av > outer - 0.8 && av <= outer + 0.2) {
                if (ids == -4 || ids == -3 || ids == 3 || ids == 4) {
                    pos.set(x, top + 1, z);
                    Direction face = facing(r, pl, true);
                    put(level, pos, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, face.getOpposite()), 2);
                }

                if (ids == 0) {
                    BlockPos signPos = new BlockPos(x, top + 3, z);
                    Direction face = facing(r, pl, true);
                    later.add(() -> sign(level, signPos, face, st.name()));
                    pos.set(x, top + 1, z);
                    put(level, pos, Blocks.DARK_OAK_FENCE.defaultBlockState(), 2);
                    pos.set(x, top + 2, z);
                    put(level, pos, Blocks.DARK_OAK_FENCE.defaultBlockState(), 2);
                }

                if (ids >= 10 && ids <= 12 && st.kind() != 2) {
                    for (int y = top + 1; y <= top + 3; y++) {
                        pos.set(x, y, z);
                        put(level, pos, y == top + 2 ? Blocks.GLASS.defaultBlockState() : Blocks.WHITE_TERRACOTTA.defaultBlockState(), 2);
                    }

                    pos.set(x, top + 4, z);
                    put(level, pos, Blocks.RED_TERRACOTTA.defaultBlockState(), 2);
                }
            }

            boolean station = (st == r.stops[0] && Math.abs(ds) <= 20.0 || st.kind() == 2 && Math.abs(ds) <= 10.0) && pl.v() > 0.0;
            if (av > outer + 0.2 && !station) {
                pos.set(x, top + 1, z);
                if (ids < -1 || ids > 1) {
                    put(level, pos, Blocks.IRON_BARS.defaultBlockState(), 2);
                }
            }
        }
    }

    public static int platTop(double yr) {
        double f = yr + 1.0;
        int base = (int)Math.floor(f);
        return f - base >= 0.75 ? base : base - 1;
    }

    public static boolean platSlab(double yr) {
        double fr = yr + 1.0 - Math.floor(yr + 1.0);
        return fr >= 0.25 && fr < 0.75;
    }

    public static double platSurface(double yr) {
        return platTop(yr) + 1 + (platSlab(yr) ? 0.5 : 0.0);
    }

    private static Direction facing(RailRoute r, RailBuilder.Place pl, boolean toTrack) {
        double[] f = r.dir(pl.k());
        double rx = -f[1] * Math.signum(pl.v());
        double rz = f[0] * Math.signum(pl.v());
        if (toTrack) {
            rx = -rx;
            rz = -rz;
        }

        return Math.abs(rx) > Math.abs(rz) ? (rx > 0.0 ? Direction.EAST : Direction.WEST) : (rz > 0.0 ? Direction.SOUTH : Direction.NORTH);
    }

    private static void sign(ServerLevel level, BlockPos pos, Direction face, String name) {
        int rot = switch (face) {
            case SOUTH -> 0;
            case WEST -> 4;
            case NORTH -> 8;
            default -> 12;
        };
        put(level, pos, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rot), 3);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sb) {
            String a = name.length() > 15 ? name.substring(0, Math.min(15, name.lastIndexOf(32) > 0 ? name.lastIndexOf(32) : 15)) : name;
            String b = name.length() > a.length() ? name.substring(a.length()).trim() : "";
            sb.setText(
                sb.getFrontText().setMessage(0, Component.literal("● Электричка ●")).setMessage(1, Component.literal(a)).setMessage(2, Component.literal(b)),
                true
            );
            sb.setText(sb.getBackText().setMessage(1, Component.literal(a)).setMessage(2, Component.literal(b)), false);
            sb.setChanged();
        }
    }

    private static void viaduct(ServerLevel level, int x, int z, double fromPier, double av, int bed, MutableBlockPos pos) {
        pos.set(x, bed, z);
        put(level, pos, av <= 4.7 ? Blocks.GRAVEL.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState(), 2);
        pos.set(x, bed - 1, z);
        put(level, pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
        if (av > 5.0) {
            pos.set(x, bed + 1, z);
            put(level, pos, Blocks.STONE_BRICK_WALL.defaultBlockState(), 2);
        }

        double arch = 2.0 + Math.max(0.0, 9.0 - fromPier) * 1.6;

        for (int y = bed - 2; y > bed - 2 - arch && y > bed - 70; y--) {
            pos.set(x, y, z);
            if (firm(level.getBlockState(pos))) {
                break;
            }

            put(level, pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
        }

        if (fromPier < 2.5) {
            for (int y = bed - 2; y > bed - 110; y--) {
                pos.set(x, y, z);
                BlockState cur = level.getBlockState(pos);
                if (firm(cur) && !cur.is(Blocks.STONE_BRICKS)) {
                    break;
                }

                put(level, pos, y % 7 == 0 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
        }
    }

    private static void portal(ServerLevel level, int x, int z, double av, int bed, MutableBlockPos pos) {
        for (int h = 0; h <= 11; h++) {
            double roof = 8.0 - Math.max(0.0, av - 3.5) * 0.9;
            boolean opening = av <= 6.5 && h >= 1 && h <= roof;
            if (!opening) {
                pos.set(x, bed + h, z);
                BlockState want = h == 11
                    ? Blocks.STONE_BRICK_SLAB.defaultBlockState()
                    : (av < 7.7 && h <= roof + 1.2 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
                put(level, pos, want, 2);
            }
        }
    }

    private static void tree(ServerLevel level, int x, int y, int z, int seed) {
        boolean spruce = (seed >> 8 & 3) != 0;
        int h = 6 + (seed >> 10 & 3);
        BlockState log = spruce ? Blocks.SPRUCE_LOG.defaultBlockState() : Blocks.BIRCH_LOG.defaultBlockState();
        BlockState leaf = (spruce ? Blocks.SPRUCE_LEAVES : Blocks.BIRCH_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        MutableBlockPos p = new MutableBlockPos();

        for (int i = 0; i < h; i++) {
            p.set(x, y + i, z);
            put(level, p, log, 2);
        }

        for (int dy = 2; dy <= h + 1; dy++) {
            int rad = spruce ? Math.max(0, (h + 1 - dy) / 2) : (dy > h - 2 ? 1 : 2);
            if (dy == h + 1) {
                rad = 0;
            }

            for (int dx = -rad; dx <= rad; dx++) {
                for (int dz = -rad; dz <= rad; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) <= rad + (spruce ? 0 : 1)) {
                        p.set(x + dx, y + dy, z + dz);
                        if (level.getBlockState(p).isAir()) {
                            put(level, p, leaf, 2);
                        }
                    }
                }
            }
        }
    }

    static boolean fields(RailRoute r, double s) {
        return s > 160.0 && s < r.river - r.riverWidth / 2.0 - 30.0;
    }

    private static void field(ServerLevel level, int x, int z, int target, int seed, MutableBlockPos pos, boolean ditch) {
        int band = Math.floorMod((x + z) / 6, 5);
        if (band != 4) {
            pos.set(x, target, z);
            if (Math.floorMod(x + z, 9) == 0 && ditch) {
                put(level, pos, Blocks.WATER.defaultBlockState(), 2);
            } else {
                put(level, pos, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7), 2);
                pos.set(x, target + 1, z);
                Block crop = band == 3 ? Blocks.POTATOES : Blocks.WHEAT;
                put(level, pos, crop.defaultBlockState().setValue(CropBlock.AGE, 4 + (seed & 3)), 2);
            }
        }
    }

    record Place(double s, double v, int k) {
    }
}

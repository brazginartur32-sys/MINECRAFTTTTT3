package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.ChunkReady;
import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.house.Furniture;
import com.mavmavcat.domkredit.war.WarService;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

/**
 * Сторож Штайнбурга: лишняя лава, вода и огонь исчезают, выжженное и сломанное возвращается по чертежу.
 * <p>Откуда бралась лава: город стирает гору по чанкам, и пока соседний чанк ещё стоит нетронутый, из его среза успевал вытечь
 * подземный источник. Потом исток исчезал вместе с горой, а потёк, которому уже никто не сообщал об изменениях, висел в воздухе вечно.
 */
public final class CityKeeper {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
    /** На сколько блоков выше и ниже улиц смотрим. */
    private static final int UP = 110;
    private static final int DOWN = 7;
    /** Сколько ждать после того, как игрок что-то сломал. */
    private static final long WAIT = 1200L;
    private static final long BUDGET_NS = 350000L;
    private static final LongArrayFIFOQueue HOT = new LongArrayFIFOQueue();
    private static final LongOpenHashSet HOT_SET = new LongOpenHashSet();
    /** Чанк → отпечаток воды, которая в нём законна: второй раз по чертежу её не сверяем. */
    private static final Long2IntOpenHashMap CLEAN = new Long2IntOpenHashMap();
    /** Чанки, где что-то сломали: когда можно чинить. */
    private static final Long2LongOpenHashMap HURT = new Long2LongOpenHashMap();
    private static LongArrayList all;
    private static CityLife.Frame of;
    private static int next;
    private static int walk;
    private static long job = Long.MIN_VALUE;
    private static int jobAt;
    private static int drained;
    private static int mended;
    private static boolean off;

    private CityKeeper() {
    }

    public static void reset() {
        HOT.clear();
        HOT_SET.clear();
        CLEAN.clear();
        HURT.clear();
        all = null;
        of = null;
        job = Long.MIN_VALUE;
        next = 0;
        walk = 0;
        drained = 0;
        mended = 0;
    }

    private static LongArrayList chunks(CityLife.Frame f) {
        if (all == null || of != f) {
            LongOpenHashSet seen = new LongOpenHashSet();
            all = new LongArrayList();
            of = f;
            for (int a = -152; a <= 152; a += 4) {
                for (int w = -128; w <= 344; w += 4) {
                    var v = f.world(a + 0.5, w + 0.5, 0.0);
                    long k = ChunkPos.asLong((int)Math.floor(v.x) >> 4, (int)Math.floor(v.z) >> 4);
                    if (seen.add(k)) {
                        all.add(k);
                    }
                }
            }
        }

        return all;
    }

    /** Чанк только что построен: проверить его и соседей на потёки. */
    static void fresh(long k) {
        CLEAN.remove(k);
        hot(k);
    }

    private static void hot(long k) {
        if (HOT_SET.add(k)) {
            HOT.enqueue(k);
        }
    }

    /** Что-то сломали или взорвали: починить, но не из-под рук. */
    public static void hurt(ServerLevel level, BlockPos pos) {
        if (CityLife.inCity(level, pos)) {
            HURT.put(ChunkPos.asLong(pos), level.getGameTime() + WAIT);
        }
    }

    /** Городское имущество: улицы и здания, кроме купленных домов. */
    public static boolean guards(ServerLevel level, BlockPos pos, BlockState state) {
        CityLife.Frame f = level == level.getServer().overworld() ? CityLife.frame() : null;
        if (f == null || pos.getY() < f.g() - 1 - DOWN || pos.getY() > f.g() + 51) {
            return false;
        }

        double[] aw = f.local(pos.getX() + 0.5, pos.getZ() + 0.5);
        int a = (int)Math.floor(aw[0]);
        int w = (int)Math.floor(aw[1]);
        if (!CityBuilder.core(a, w)) {
            return false;
        }

        if (rails(w)) {
            return !state.isAir() && RailBuilder.ours(state);
        }

        BlockState[] col = CityBuilder.plan(
            level, pos.getX(), pos.getZ(), a, w, f.g(), RailStations.cardinal(f.fx(), f.fz()), RailStations.cardinal(-f.fz(), f.fx()), new ArrayList<>()
        );
        int i = pos.getY() - (f.g() - 1) + CityBuilder.FLOOR;
        return col != null && i >= 0 && i < col.length && (col[i].getBlock() == state.getBlock() || state.is(com.mavmavcat.domkredit.ModBlocks.STREET_LAMP));
    }

    /** Пути, платформы и крыша над ними ставятся поверх чертежа города. */
    private static boolean rails(int w) {
        return Math.abs(w) <= 13;
    }

    static void tick(MinecraftServer server) {
        CityLife.Frame f = off ? null : CityLife.frame();
        if (f == null) {
            return;
        }

        ServerLevel level = server.overworld();
        RailNet net = RailNet.get(server);
        LongArrayList list = chunks(f);
        // потёки: сперва горячие чанки, потом по кругу
        for (int i = 0; i < 2 && !HOT.isEmpty(); i++) {
            long k = HOT.dequeueLong();
            HOT_SET.remove(k);
            if (net.done.contains(k) && ChunkReady.has(level, ChunkPos.getX(k), ChunkPos.getZ(k))) {
                drain(level, f, k);
            }
        }

        if (server.getTickCount() % 2 == 0) {
            for (int i = 0; i < 8; i++) {
                long k = list.getLong(next++ % list.size());
                if (net.done.contains(k) && ChunkReady.has(level, ChunkPos.getX(k), ChunkPos.getZ(k))) {
                    drain(level, f, k);
                    break;
                }
            }
        }

        mend(level, net, f, list);
    }

    // ------------------------------------------------------------------ лава, вода, огонь

    private static boolean wet(BlockState s) {
        return s.is(Blocks.LAVA) || s.is(Blocks.WATER) || s.getBlock() instanceof BaseFireBlock;
    }

    private static void drain(ServerLevel level, CityLife.Frame f, long k) {
        LevelChunk c = level.getChunk(ChunkPos.getX(k), ChunkPos.getZ(k));
        LongArrayList cells = null;
        int hash = 1;
        boolean alarm = false;
        int lo = f.g() - 1 - DOWN;
        for (int y0 = lo & ~15; y0 <= f.g() + UP; y0 += 16) {
            int i = level.getSectionIndex(y0);
            if (i < 0 || i >= c.getSections().length) {
                continue;
            }

            LevelChunkSection sec = c.getSection(i);
            if (sec.hasOnlyAir() || !sec.maybeHas(CityKeeper::wet)) {
                continue;
            }

            for (int q = 0; q < 4096; q++) {
                BlockState s = sec.getBlockState(q & 15, q >> 8, q >> 4 & 15);
                int y = y0 + (q >> 8);
                if (y >= lo && wet(s)) {
                    if (cells == null) {
                        cells = new LongArrayList();
                    }

                    cells.add(BlockPos.asLong(c.getPos().getMinBlockX() + (q & 15), y, c.getPos().getMinBlockZ() + (q >> 4 & 15)));
                    hash = hash * 31 + (y0 << 12 | q) + (s.getFluidState().isSource() ? 7 : 0);
                    alarm |= !s.is(Blocks.WATER);
                }
            }
        }

        if (cells == null || !alarm && CLEAN.get(k) == hash) {
            return;
        }

        int before = drained;
        Direction along = RailStations.cardinal(f.fx(), f.fz());
        Direction right = RailStations.cardinal(-f.fz(), f.fx());
        BlockState[][] cols = new BlockState[256][];
        List<Runnable> later = new ArrayList<>();
        for (int n = 0; n < cells.size(); n++) {
            BlockPos p = BlockPos.of(cells.getLong(n));
            BlockState s = level.getBlockState(p);
            double[] aw = f.local(p.getX() + 0.5, p.getZ() + 0.5);
            int a = (int)Math.floor(aw[0]);
            int w = (int)Math.floor(aw[1]);
            if (!wet(s)) {
                continue;
            }

            if (!CityBuilder.core(a, w)) {
                if (CityBuilder.inCity(a, w)) {
                    slope(level, f, p, s);
                }

                continue;
            }

            if (!s.getFluidState().is(FluidTags.LAVA) && Math.hypot(a, w - 60) < 7.0) {
                // фонтан на вокзальной площади
                continue;
            }

            if (rails(w)) {
                set(level, p, Blocks.AIR.defaultBlockState());
                continue;
            }

            int ci = (p.getX() & 15) << 4 | p.getZ() & 15;
            if (cols[ci] == null) {
                BlockState[] col = CityBuilder.plan(level, p.getX(), p.getZ(), a, w, f.g(), along, right, later);
                cols[ci] = col == null ? new BlockState[0] : col;
            }

            int i = p.getY() - (f.g() - 1) + CityBuilder.FLOOR;
            if (cols[ci].length == 0) {
                // купленный дом: своя вода хозяина остаётся, а натёкшая, лава и пожар — нет
                if (!s.is(Blocks.WATER) || !s.getFluidState().isSource()) {
                    set(level, p, Blocks.AIR.defaultBlockState());
                }

                continue;
            }

            BlockState want = i >= 0 && i < cols[ci].length ? cols[ci][i] : Blocks.AIR.defaultBlockState();
            if (want.getBlock() != s.getBlock() || s.is(Blocks.WATER) && !s.getFluidState().isSource()) {
                set(level, p, want);
            }
        }

        if (drained > before) {
            // рядом почти наверняка есть ещё, и что-то успело сгореть
            CLEAN.remove(k);
            for (int d = 0; d < 9; d++) {
                long q = ChunkPos.asLong(ChunkPos.getX(k) + d % 3 - 1, ChunkPos.getZ(k) + d / 3 - 1);
                if (alarm) {
                    HURT.putIfAbsent(q, level.getGameTime() + 100L);
                }

                if (q != k) {
                    hot(q);
                }
            }

            DomKredit.LOGGER.info("Штайнбург: в чанке {} {} убрано лишней лавы, воды и огня: {} (всего {})", ChunkPos.getX(k), ChunkPos.getZ(k), drained - before, drained);
        } else {
            CLEAN.put(k, hash);
        }
    }

    private static void set(ServerLevel level, BlockPos p, BlockState want) {
        level.setBlock(p, want, FLAGS);
        drained++;
    }

    /** Откос вокруг города: море и озёра остаются, а родник с лавой или водой, бьющий из склона, затыкается у истока. */
    private static void slope(ServerLevel level, CityLife.Frame f, BlockPos p, BlockState s) {
        FluidState fluid = s.getFluidState();
        boolean lava = fluid.is(FluidTags.LAVA);
        if (s.getBlock() instanceof BaseFireBlock) {
            set(level, p, Blocks.AIR.defaultBlockState());
            return;
        }

        if (!lava && (fluid.isSource() || p.getY() <= Math.max(f.g(), level.getSeaLevel()))) {
            return;
        }

        LongOpenHashSet seen = new LongOpenHashSet();
        LongArrayFIFOQueue q = new LongArrayFIFOQueue();
        List<BlockPos> sources = new ArrayList<>();
        List<BlockPos> flow = new ArrayList<>();
        q.enqueue(p.asLong());
        seen.add(p.asLong());
        while (!q.isEmpty() && seen.size() < 900 && sources.size() <= 24) {
            BlockPos c = BlockPos.of(q.dequeueLong());
            FluidState cf = level.getFluidState(c);
            (cf.isSource() ? sources : flow).add(c);
            for (Direction d : Direction.values()) {
                BlockPos n = c.relative(d);
                if (ChunkReady.has(level, n.getX() >> 4, n.getZ() >> 4) && !seen.contains(n.asLong()) && level.getBlockState(n).is(s.getBlock())) {
                    seen.add(n.asLong());
                    q.enqueue(n.asLong());
                }
            }
        }

        // большое озеро не засыпаем: только загораживаем место, откуда оно потекло
        boolean lake = sources.size() > 24;
        for (BlockPos c : flow) {
            boolean mouth = false;
            for (Direction d : Direction.values()) {
                mouth |= lake && level.getFluidState(c.relative(d)).isSource();
            }

            set(level, c, mouth ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }

        if (!lake) {
            for (BlockPos c : sources) {
                set(level, c, Blocks.STONE.defaultBlockState());
            }
        }
    }

    // ------------------------------------------------------------------ починка

    private static long pick(ServerLevel level, RailNet net, LongArrayList list) {
        long now = level.getGameTime();
        for (var e : HURT.long2LongEntrySet()) {
            long k = e.getLongKey();
            if (now >= e.getLongValue() && ChunkReady.has(level, ChunkPos.getX(k), ChunkPos.getZ(k))) {
                HURT.remove(k);
                return net.done.contains(k) ? k : Long.MIN_VALUE;
            }
        }

        for (int i = 0; i < 16; i++) {
            long k = list.getLong(walk++ % list.size());
            if (net.done.contains(k) && !HURT.containsKey(k) && ChunkReady.has(level, ChunkPos.getX(k), ChunkPos.getZ(k))) {
                return k;
            }
        }

        return Long.MIN_VALUE;
    }

    private static void mend(ServerLevel level, RailNet net, CityLife.Frame f, LongArrayList list) {
        if (job == Long.MIN_VALUE) {
            job = pick(level, net, list);
            jobAt = 0;
            if (job == Long.MIN_VALUE) {
                return;
            }
        }

        if (!ChunkReady.has(level, ChunkPos.getX(job), ChunkPos.getZ(job))) {
            job = Long.MIN_VALUE;
            return;
        }

        long until = System.nanoTime() + BUDGET_NS;
        Direction along = RailStations.cardinal(f.fx(), f.fz());
        Direction right = RailStations.cardinal(-f.fz(), f.fx());
        while (jobAt < 256 && System.nanoTime() < until) {
            column(level, f, (ChunkPos.getX(job) << 4) + (jobAt >> 4), (ChunkPos.getZ(job) << 4) + (jobAt & 15), along, right);
            jobAt++;
        }

        if (jobAt >= 256) {
            job = Long.MIN_VALUE;
        }
    }

    private static void column(ServerLevel level, CityLife.Frame f, int x, int z, Direction along, Direction right) {
        double[] aw = f.local(x + 0.5, z + 0.5);
        int a = (int)Math.floor(aw[0]);
        int w = (int)Math.floor(aw[1]);
        if (!CityBuilder.core(a, w) || rails(w) || WarService.scarred(level, x - 1, z - 1, x + 1, z + 1)) {
            return;
        }

        List<Runnable> later = new ArrayList<>();
        BlockState[] col = CityBuilder.plan(level, x, z, a, w, f.g(), along, right, later);
        if (col == null) {
            return;
        }

        MutableBlockPos p = new MutableBlockPos();
        int fixed = 0;
        for (int i = CityBuilder.FLOOR - DOWN; i < col.length; i++) {
            BlockState want = col[i];
            if (want.isAir() || want.is(Blocks.WATER)) {
                continue;
            }

            BlockState cur = level.getBlockState(p.set(x, f.g() - 1 + i - CityBuilder.FLOOR, z));
            if (!cur.isAir() && !wet(cur)) {
                continue;
            }

            if (want.blocksMotion() && !level.getEntitiesOfClass(LivingEntity.class, new AABB(p), e -> !e.isSpectator()).isEmpty()) {
                continue;
            }

            level.setBlock(p, want, FLAGS);
            fixed++;
            if (Furniture.isFurniture(want)) {
                CityBuilder.connect(level, p.immutable());
            }
        }

        if (fixed > 0) {
            mended += fixed;
            BuildCleanup.run(() -> later.forEach(Runnable::run));
        }
    }

    // ------------------------------------------------------------------ проверка

    /** Проверка: выключить сторожа, чтобы увидеть, что было бы без него. */
    public static void debugOff(boolean v) {
        off = v;
    }

    /** Проверка: лишняя лава и вода во всём городе прямо сейчас. */
    public static String debugCount(MinecraftServer server) {
        CityLife.Frame f = CityLife.frame();
        ServerLevel level = server.overworld();
        int lava = 0;
        int water = 0;
        int hang = 0;
        String where = "";
        Direction along = RailStations.cardinal(f.fx(), f.fz());
        Direction right = RailStations.cardinal(-f.fz(), f.fx());
        for (int a = -128; a <= 128; a++) {
            for (int w = -104; w <= 320; w++) {
                var v = f.world(a + 0.5, w + 0.5, 0.0);
                int x = (int)Math.floor(v.x);
                int z = (int)Math.floor(v.z);
                if (!RailNet.get(server).done.contains(ChunkPos.asLong(x >> 4, z >> 4))) {
                    // этот край ещё не построен — там пока обычная гора со своей водой
                    continue;
                }

                level.getChunk(x >> 4, z >> 4);
                BlockState[] col = null;
                for (int y = f.g() - 1; y <= f.g() + UP; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    BlockState s = level.getBlockState(p);
                    if (!s.is(Blocks.LAVA) && !s.is(Blocks.WATER)) {
                        continue;
                    }

                    col = col == null && !rails(w) ? CityBuilder.plan(level, x, z, a, w, f.g(), along, right, new ArrayList<>()) : col;
                    int i = y - (f.g() - 1) + CityBuilder.FLOOR;
                    if (col != null && i < col.length && col[i].is(s.getBlock())) {
                        continue;
                    }

                    lava += s.is(Blocks.LAVA) ? 1 : 0;
                    water += s.is(Blocks.WATER) ? 1 : 0;
                    hang += s.getFluidState().isSource() ? 0 : 1;
                    if (where.isEmpty()) {
                        where = " например " + s + " в " + p.toShortString() + " (a " + a + ", w " + w + ", +" + (y - f.g() + 1) + ")";
                    }
                }
            }
        }

        return "лишней лавы " + lava + ", воды " + water + ", из них потёков без источника " + hang + where + "; сторож убрал " + drained + ", вернул блоков " + mended;
    }
}

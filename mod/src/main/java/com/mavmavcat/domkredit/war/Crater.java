package com.mavmavcat.domkredit.war;

import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.grid.PylonBlock;
import com.mavmavcat.domkredit.road.RoadService;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/**
 * Сам взрыв: дыра, обрушение того, что потеряло опору, груды обломков, выжженная земля, сорванная листва и выбитые окна.
 *
 * <p>Каждая тронутая клетка записывается один раз: что было до взрыва и что стало. По этой записи {@link Scars} потом возвращает всё
 * блок в блок. Сундуки, печи, кровати, розетки и прочее с содержимым не трогаем и оставляем под ними опору.
 */
final class Crater {
    private static final BlockState[] SCORCH = new BlockState[]{
        Blocks.COARSE_DIRT.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
        Blocks.BASALT.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState()
    };
    private static final BlockState[] RUBBLE = new BlockState[]{
        Blocks.COBBLESTONE.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.COBBLESTONE_SLAB.defaultBlockState(),
        Blocks.COBBLED_DEEPSLATE_SLAB.defaultBlockState(), Blocks.ANDESITE.defaultBlockState()
    };
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final int MANY = 9000;

    private final ServerLevel level;
    private final Scar s;
    private final RandomSource rng;
    private final LongOpenHashSet taken;
    private final LongOpenHashSet keep = new LongOpenHashSet();
    private final LongOpenHashSet gone = new LongOpenHashSet();
    private final Long2ObjectLinkedOpenHashMap<BlockState> was = new Long2ObjectLinkedOpenHashMap<>();
    private final Long2ObjectOpenHashMap<BlockState> put = new Long2ObjectOpenHashMap<>();
    /** Из чего было построено — из того и груды. */
    private final List<BlockState> junk = new ArrayList<>();
    private final List<int[]> homes;
    private final List<AABB> bodies = new ArrayList<>();
    private final int[] station;
    private final int[] police;
    private final int R;
    private final Kind kind;
    /** Центры дыр: x, y, z, радиус. У кассетной их много, у остальных одна. */
    private final List<double[]> cores = new ArrayList<>();
    private final MutableBlockPos n = new MutableBlockPos();

    private Crater(ServerLevel level, WarData d, Scar s) {
        this.level = level;
        this.s = s;
        this.rng = RandomSource.create(s.id * 341873128712L + s.x * 31L + s.z);
        this.taken = taken(d, s);
        this.kind = s.kindOf();
        if (this.kind == Kind.CLUSTER && s.r > 1.5) {
            int n = 7 + this.rng.nextInt(4);
            for (int i = 0; i < n; i++) {
                double a = i * 2.4 + this.rng.nextDouble();
                double q = i == 0 ? 0.0 : 3.0 + 11.0 * Math.sqrt(this.rng.nextDouble());
                int x = (int)Math.floor(s.x + Math.cos(a) * q);
                int z = (int)Math.floor(s.z + Math.sin(a) * q);
                int y = level.hasChunk(x >> 4, z >> 4) ? level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1 : s.y;
                if (Math.abs(y - s.y) < 16) {
                    this.cores.add(new double[]{x, y, z, s.r * (0.7 + this.rng.nextDouble() * 0.45)});
                }
            }

            this.R = 16;
        } else {
            this.cores.add(new double[]{s.x, s.y, s.z, s.r});
            this.R = (int)Math.ceil(s.r * 1.13);
        }

        // в чужом городе и при прямом попадании в дом стены не щадим
        this.homes = s.foreign || s.kind == Scar.HOME ? List.of() : RoadService.houseBoxes(level.getServer());
        this.station = com.mavmavcat.domkredit.grid.GridService.box(level.getServer());
        this.police = com.mavmavcat.domkredit.law.PoliceHouse.box(level.getServer());
    }

    static void dig(ServerLevel level, WarData d, Scar s) {
        Crater c = new Crater(level, d, s);
        s.open = true;
        c.hold();
        BuildCleanup.run(() -> {
            for (double[] q : c.cores) {
                c.hole((int)q[0], (int)q[1], (int)q[2], q[3]);
            }

            c.collapse();
            c.loose();
            for (double[] q : c.cores) {
                c.around((int)q[0], (int)q[1], (int)q[2], q[3]);
            }

            c.shards();
            c.glass();
            c.hanging();
        });
        for (Long2ObjectMap.Entry<BlockState> e : c.was.long2ObjectEntrySet()) {
            BlockState now = c.put.get(e.getLongKey());
            if (now != e.getValue()) {
                s.add(e.getLongKey(), e.getValue(), now);
            }
        }

        s.sort();
        d.setDirty();
    }

    /** Клетки чужих ещё не заделанных воронок: их снимок уже есть. */
    private static LongOpenHashSet taken(WarData d, Scar me) {
        LongOpenHashSet out = new LongOpenHashSet();
        for (Scar s : d.scars) {
            if (s != me && s.open && Math.abs(s.x - me.x) < 128 && Math.abs(s.z - me.z) < 128) {
                for (int i = s.next; i < s.size(); i++) {
                    out.add(s.cells.getLong(i));
                }
            }
        }

        return out;
    }

    // ------------------------------------------------------------------ что можно трогать

    /** Чего взрыв не берёт: содержимое, вода, коренная порода, порталы, рабочие места жителей. */
    private boolean firm(BlockPos p, BlockState b) {
        return b.hasBlockEntity() || b.getDestroySpeed(this.level, p) < 0.0F || !b.getFluidState().isEmpty() || b.getBlock().getExplosionResistance() >= 900.0F || PoiTypes.forState(b).isPresent();
    }

    static boolean solid(BlockState s) {
        return !s.isAir() && !(s.getBlock() instanceof LiquidBlock);
    }

    /** Рядом вода или лава: стенку не рушим, иначе воронку зальёт. */
    private boolean wet(BlockPos p) {
        for (Direction dir : Direction.values()) {
            if (dir != Direction.DOWN && !this.level.getFluidState(this.n.setWithOffset(p, dir)).isEmpty()) {
                return true;
            }
        }

        return false;
    }

    /** Дом игрока: соседний взрыв выбивает в нём только стёкла, стены — лишь прямое попадание. */
    private boolean own(int x, int z) {
        for (int[] b : this.homes) {
            if (x >= b[0] - 1 && x <= b[2] + 1 && z >= b[1] - 1 && z <= b[3] + 1 && !same(b, this.station) && !same(b, this.police)) {
                return true;
            }
        }

        return false;
    }

    private static boolean same(int[] a, int[] b) {
        return b != null && java.util.Arrays.equals(a, b);
    }

    private boolean free(BlockPos p, BlockState b) {
        return this.solid(p, b) && !this.wet(p);
    }

    private boolean solid(BlockPos p, BlockState b) {
        long k = p.asLong();
        return solid(b) && !this.taken.contains(k) && !this.keep.contains(k) && !this.firm(p, b);
    }

    private void set(BlockPos p, BlockState b) {
        long k = p.asLong();
        BlockState old = this.level.getBlockState(p);
        if (old != b) {
            this.was.putIfAbsent(k, old);
            this.put.put(k, b);
            this.level.setBlock(p, b, Scars.FLAGS);
        }
    }

    private void clear(BlockPos p) {
        this.gone.add(p.asLong());
        this.set(p, AIR);
    }

    /** Опоры под тем, что остаётся: за стену держатся картины, на полу стоят сундуки, опора ЛЭП — на своём столбе. */
    private void hold() {
        double wide = Math.max(this.s.r * 2.4, this.R) + 2.0;
        AABB box = new AABB(new BlockPos(this.s.x, this.s.y, this.s.z)).inflate(wide);
        for (HangingEntity h : this.level.getEntitiesOfClass(HangingEntity.class, box.inflate(Math.max(0.0, this.kind.glass * 0.7 - wide), 12.0, Math.max(0.0, this.kind.glass * 0.7 - wide)))) {
            BlockPos.betweenClosedStream(h.getBoundingBox().inflate(0.6)).forEach(q -> this.keep.add(q.asLong()));
        }

        for (LivingEntity e : this.level.getEntitiesOfClass(LivingEntity.class, box)) {
            this.bodies.add(e.getBoundingBox());
        }

        int q = this.R + 2;
        for (int cx = this.s.x - q >> 4; cx <= this.s.x + q >> 4; cx++) {
            for (int cz = this.s.z - q >> 4; cz <= this.s.z + q >> 4; cz++) {
                LevelChunk c = this.level.getChunkSource().getChunkNow(cx, cz);
                if (c == null) {
                    continue;
                }

                for (BlockEntity e : c.getBlockEntities().values()) {
                    BlockPos p = e.getBlockPos();
                    if (Math.abs(p.getX() - this.s.x) > q || Math.abs(p.getZ() - this.s.z) > q || p.getY() < this.s.y - q || p.getY() > this.s.y + q + 26) {
                        continue;
                    }

                    BlockState b = e.getBlockState();
                    if (b.getBlock() instanceof PylonBlock) {
                        for (int k = 1; k <= 16 && solid(this.level.getBlockState(p.below(k))); k++) {
                            this.keep.add(p.below(k).asLong());
                        }

                        continue;
                    }

                    Direction face = b.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? b.getValue(BlockStateProperties.HORIZONTAL_FACING)
                        : b.hasProperty(BlockStateProperties.FACING) ? b.getValue(BlockStateProperties.FACING) : null;
                    boolean low = solid(this.level.getBlockState(p.below()));
                    this.keep.add(low ? p.below().asLong() : p.above().asLong());
                    // печная труба, столб с фонарём: сплошной столб под ними стоит до самой земли, а не висит куском
                    int tall = 0;
                    while (tall < 18 && this.pillar(p.below(tall + 1))) {
                        tall++;
                    }

                    if (tall >= 3) {
                        for (int k = 1; k <= tall; k++) {
                            this.keep.add(p.below(k).asLong());
                        }
                    }

                    if (face != null && !low) {
                        this.keep.add(p.relative(face.getOpposite()).asLong());
                    }
                }
            }
        }
    }

    /** Блок отдельного столба: сам плотный, а хотя бы с двух сторон от него пусто или стенка другого толка. */
    private boolean pillar(BlockPos p) {
        BlockState b = this.level.getBlockState(p);
        if (!solid(b) || !b.isCollisionShapeFullBlock(this.level, p)) {
            return false;
        }

        int open = 0;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockState side = this.level.getBlockState(this.n.setWithOffset(p, dir));
            open += side.getBlock() != b.getBlock() ? 1 : 0;
        }

        return open >= 2;
    }

    // ------------------------------------------------------------------ дыра

    private static double noise(int id, double x, double y, double z) {
        return 0.5 + 0.25 * Math.sin(x * 0.9 + id) + 0.15 * Math.sin(z * 1.3 + id * 2.1 + y * 0.7) + 0.1 * Math.sin((x + z) * 2.3 + id * 0.7);
    }

    private void hole(int cx, int cy, int cz, double r) {
        List<BlockPos> dry = new ArrayList<>();
        List<BlockPos> flood = new ArrayList<>();
        LongOpenHashSet pool = new LongOpenHashSet();
        MutableBlockPos m = new MutableBlockPos();
        boolean lake = this.s.kind == Scar.LAKE;
        int top = cy;
        int wide = (int)Math.ceil(r * 1.13);
        // насколько выше дыры рушатся этажи: тяжёлое складывает дом, лёгкое срывает крышу
        int high = (int)Math.ceil(r * 1.13 / Math.sqrt(this.kind.up));
        // на глубоком месте взрывается у дна: иначе воронки не будет вовсе
        int sink = 0;
        if (lake) {
            int floor = this.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, cx, cz) - 1;
            sink = Math.max(0, Math.min(24, (int)Math.round(top - floor - r * 0.3)));
        }

        for (int dx = -wide; dx <= wide; dx++) {
            for (int dz = -wide; dz <= wide; dz++) {
                int x = cx + dx;
                int z = cz + dz;
                if (this.own(x, z)) {
                    continue;
                }

                for (int dy = -wide - sink; dy <= high; dy++) {
                    int up = dy <= 0 ? dy + sink : dy;
                    double e = Math.sqrt(dx * dx + dz * dz + (up < 0 ? up * up * (lake ? 1.6 : this.kind.deep) : up * up * this.kind.up));
                    if (e > r * (0.72 + 0.4 * noise(this.s.id, x, cy + dy, z))) {
                        continue;
                    }

                    m.set(x, cy + dy, z);
                    BlockState b = this.level.getBlockState(m);
                    if (!this.solid(m, b)) {
                        continue;
                    }

                    if (lake && m.getY() <= top) {
                        flood.add(m.immutable());
                        pool.add(m.asLong());
                    } else if (!this.wet(m)) {
                        dry.add(m.immutable());
                    }
                }
            }
        }

        for (BlockPos q : dry) {
            BlockState b = this.level.getBlockState(q);
            if (this.junk.size() < 60 && rubbly(b, q)) {
                this.junk.add(b.getBlock().defaultBlockState());
            }

            this.clear(q);
        }

        // дно озера: выбитое сразу заполняет вода — и никуда не течёт, потому что вокруг неё нет пустоты
        boolean more = true;
        while (more) {
            more = false;
            for (int i = flood.size() - 1; i >= 0; i--) {
                BlockPos q = flood.get(i);
                for (Direction dir : Direction.values()) {
                    this.n.setWithOffset(q, dir);
                    if (dir != Direction.UP && !pool.contains(this.n.asLong())) {
                        BlockState b = this.level.getBlockState(this.n);
                        if (b.getFluidState().isEmpty() && !b.isCollisionShapeFullBlock(this.level, this.n)) {
                            pool.remove(q.asLong());
                            flood.remove(i);
                            more = true;
                            break;
                        }
                    }
                }
            }
        }

        for (BlockPos q : flood) {
            this.gone.add(q.asLong());
            this.set(q, Blocks.WATER.defaultBlockState());
        }
    }

    private static boolean rubbly(BlockState b, BlockPos p) {
        String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
        return b.getBlock().defaultBlockState().canOcclude() && !(b.getBlock() instanceof FallingBlock) && (b.is(BlockTags.PLANKS) || id.endsWith("bricks") || id.endsWith("concrete") || id.endsWith("terracotta")
            || id.equals("stone") || id.equals("andesite") || id.equals("diorite") || id.equals("granite"));
    }

    // ------------------------------------------------------------------ обрушение

    /** Куски стен, крыш и крон, которые после взрыва ни на чём не держатся. */
    private void collapse() {
        int q = this.R + 5;
        int w = 2 * q + 1;
        int low = this.s.y - this.R - 2;
        int h = 2 * this.R + 30;
        if (this.gone.isEmpty()) {
            return;
        }

        BitSet full = new BitSet(w * w * h);
        MutableBlockPos m = new MutableBlockPos();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < w; z++) {
                    if (solid(this.level.getBlockState(m.set(this.s.x - q + x, low + y, this.s.z - q + z)))) {
                        full.set((y * w + x) * w + z);
                    }
                }
            }
        }

        // держится всё, что связано с землёй снизу или с краем области
        BitSet held = new BitSet(w * w * h);
        IntArrayFIFOQueue go = new IntArrayFIFOQueue();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                for (int z = 0; z < w; z++) {
                    int i = (y * w + x) * w + z;
                    if ((y == 0 || x == 0 || z == 0 || x == w - 1 || z == w - 1) && full.get(i)) {
                        held.set(i);
                        go.enqueue(i);
                    }
                }
            }
        }

        while (!go.isEmpty()) {
            int i = go.dequeueInt();
            int z = i % w;
            int x = i / w % w;
            int y = i / w / w;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        int a = x + dx;
                        int b = y + dy;
                        int c = z + dz;
                        if (a >= 0 && a < w && c >= 0 && c < w && b >= 0 && b < h) {
                            int j = (b * w + a) * w + c;
                            if (full.get(j) && !held.get(j)) {
                                held.set(j);
                                go.enqueue(j);
                            }
                        }
                    }
                }
            }
        }

        // падает только то, что касается дыры: чужие висячие украшения ни при чём
        BitSet seen = new BitSet(w * w * h);
        IntArrayList piece = new IntArrayList();
        for (int i = full.nextSetBit(0); i >= 0; i = full.nextSetBit(i + 1)) {
            if (held.get(i) || seen.get(i)) {
                continue;
            }

            piece.clear();
            seen.set(i);
            piece.add(i);
            boolean touch = false;
            for (int at = 0; at < piece.size(); at++) {
                int k = piece.getInt(at);
                int z = k % w;
                int x = k / w % w;
                int y = k / w / w;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            int a = x + dx;
                            int b = y + dy;
                            int c = z + dz;
                            touch |= this.gone.contains(BlockPos.asLong(this.s.x - q + a, low + b, this.s.z - q + c));
                            if (a >= 0 && a < w && c >= 0 && c < w && b >= 0 && b < h) {
                                int j = (b * w + a) * w + c;
                                if (full.get(j) && !held.get(j) && !seen.get(j)) {
                                    seen.set(j);
                                    piece.add(j);
                                }
                            }
                        }
                    }
                }
            }

            if (!touch || piece.size() > 4000) {
                continue;
            }

            LongArrayList fall = new LongArrayList();
            for (int at = 0; at < piece.size(); at++) {
                int k = piece.getInt(at);
                m.set(this.s.x - q + k / w % w, low + k / w / w, this.s.z - q + k % w);
                BlockState b = this.level.getBlockState(m);
                if (this.free(m, b) && !this.own(m.getX(), m.getZ())) {
                    fall.add(m.asLong());
                }
            }

            for (long k : fall) {
                if (this.was.size() < MANY) {
                    this.clear(BlockPos.of(k));
                }
            }
        }
    }

    /** Песок и гравий над дырой: сами бы осыпались и смешались с ремонтом. */
    private void loose() {
        for (long k : new LongArrayList(this.gone)) {
            BlockPos p = BlockPos.of(k).above();
            for (int i = 0; i < 12; i++) {
                BlockState b = this.level.getBlockState(p);
                if (!(b.getBlock() instanceof FallingBlock) || !this.free(p, b) || !this.level.getBlockState(p.below()).isAir()) {
                    break;
                }

                this.clear(p);
                p = p.above();
            }
        }
    }

    // ------------------------------------------------------------------ вокруг дыры

    private void around(int cx, int cy, int cz, double r) {
        int R = (int)Math.ceil(r * 1.13);
        double wide = r * 1.65;
        int q = (int)Math.ceil(wide);
        MutableBlockPos m = new MutableBlockPos();
        // опалённые стенки воронки
        for (long k : new LongArrayList(this.gone)) {
            BlockPos p = BlockPos.of(k);
            for (Direction dir : Direction.values()) {
                if (dir == Direction.UP) {
                    continue;
                }

                m.setWithOffset(p, dir);
                if (this.gone.contains(m.asLong()) || this.was.containsKey(m.asLong())) {
                    continue;
                }

                BlockState b = this.level.getBlockState(m);
                if (this.solid(m, b) && b.isCollisionShapeFullBlock(this.level, m) && !(b.getBlock() instanceof LeavesBlock) && !this.own(m.getX(), m.getZ()) && this.rng.nextInt(10) < (dir == Direction.DOWN ? 8 : 4)) {
                    this.set(m.immutable(), this.rng.nextInt(18) == 0 ? Blocks.MAGMA_BLOCK.defaultBlockState() : SCORCH[this.rng.nextInt(SCORCH.length)]);
                }
            }
        }

        for (int dx = -q; dx <= q; dx++) {
            for (int dz = -q; dz <= q; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz) / r;
                int x = cx + dx;
                int z = cz + dz;
                if (d > 1.65 || this.own(x, z)) {
                    continue;
                }

                // листва и трава в волне огня
                for (int y = cy - 4; y <= cy + R + 8; y++) {
                    BlockState b = this.level.getBlockState(m.set(x, y, z));
                    if (b.getBlock() instanceof LeavesBlock && this.free(m, b) && this.rng.nextDouble() < 1.45 - d * 0.8) {
                        this.clear(m.immutable());
                    }
                }

                // верхняя плоскость: пол, земля или крыша рядом
                int y = cy + R + 2;
                while (y > cy - R - 2 && !solid(this.level.getBlockState(m.set(x, y, z)))) {
                    y--;
                }

                BlockState floor = this.level.getBlockState(m);
                BlockPos under = m.immutable();
                if (floor.canBeReplaced() && this.free(under, floor)) {
                    // цветы и снег сгорают
                    this.set(under, AIR);
                    under = under.below();
                    floor = this.level.getBlockState(under);
                }

                if (!floor.isCollisionShapeFullBlock(this.level, under) || floor.getBlock() instanceof LeavesBlock || !this.solid(under, floor)) {
                    continue;
                }

                boolean soil = floor.is(BlockTags.DIRT) || floor.is(BlockTags.SAND) || floor.is(Blocks.SNOW_BLOCK) || floor.is(BlockTags.BASE_STONE_OVERWORLD);
                boolean black = soil && this.rng.nextDouble() < 1.3 + this.kind.fire * 0.1 - d * 0.85;
                if (this.junk.isEmpty() && this.s.kind == Scar.LAKE || !this.heap(under, d)) {
                    if (black) {
                        this.set(under, SCORCH[this.rng.nextInt(SCORCH.length)]);
                    }
                } else if (soil) {
                    // под камнем трава сама стала бы землёй — ремонт её не вернул бы
                    this.set(under, SCORCH[this.rng.nextInt(SCORCH.length)]);
                }
            }
        }
    }

    /** Груда обломков на клетке: гуще всего по краю воронки. */
    private boolean heap(BlockPos under, double d) {
        double chance = d < 0.85 ? 0.12 : d < 1.3 ? 0.3 : 0.09;
        BlockPos p = under.above();
        if (this.rng.nextDouble() >= chance || !this.level.getBlockState(p).isAir() || !this.level.getFluidState(p.below()).isEmpty() || this.taken.contains(p.asLong()) || this.keep.contains(p.asLong())) {
            return false;
        }

        AABB cell = new AABB(p).inflate(0.1).expandTowards(0.0, 1.0, 0.0);
        for (AABB b : this.bodies) {
            if (b.intersects(cell)) {
                return false;
            }
        }

        this.set(p, this.lump());
        if (d > 0.8 && d < 1.2 && this.rng.nextInt(4) == 0 && this.level.getBlockState(p).isCollisionShapeFullBlock(this.level, p) && this.level.getBlockState(p.above()).isAir() && !this.taken.contains(p.above().asLong())) {
            this.set(p.above(), this.lump());
        }

        return true;
    }

    private BlockState lump() {
        return !this.junk.isEmpty() && this.rng.nextInt(5) < 3 ? this.junk.get(this.rng.nextInt(this.junk.size())) : RUBBLE[this.rng.nextInt(RUBBLE.length)];
    }

    /** Осколки секут стены далеко от воронки: выбоины, трещины, дыры в тонких перегородках и крышах. Дома игроков они не дырявят. */
    private void shards() {
        double power = this.s.r / Math.max(0.5, this.kind.crater);
        int n = (int)(this.kind.shards * Math.min(1.3, power));
        double far = this.kind.glass * 0.62 * Math.min(1.2, power);
        MutableBlockPos m = new MutableBlockPos();
        for (int i = 0; i < n; i++) {
            double[] c = this.cores.get(i % this.cores.size());
            double a = this.rng.nextDouble() * Math.PI * 2.0;
            double up = this.rng.nextDouble() * 0.75 - 0.06;
            double flat = Math.sqrt(1.0 - up * up);
            double x = c[0] + 0.5;
            double y = c[1] + 1.8;
            double z = c[2] + 0.5;
            for (double t = 0.0; t < far; t += 0.8) {
                m.set((int)Math.floor(x + Math.cos(a) * flat * t), (int)Math.floor(y + up * t - t * t * 0.004), (int)Math.floor(z + Math.sin(a) * flat * t));
                if (t < c[3] * 0.9) {
                    continue;
                }

                if (!this.level.hasChunk(m.getX() >> 4, m.getZ() >> 4)) {
                    break;
                }

                BlockState b = this.level.getBlockState(m);
                if (!solid(b) || b.getBlock() instanceof LeavesBlock) {
                    continue;
                }

                if (this.free(m, b) && !this.was.containsKey(m.asLong()) && !this.own(m.getX(), m.getZ()) && b.isCollisionShapeFullBlock(this.level, m)) {
                    BlockState hurt = cracked(b);
                    if (hurt != null) {
                        this.set(m.immutable(), hurt);
                    } else if (this.rng.nextInt(5) < 2 && this.lonely(m)) {
                        this.clear(m.immutable());
                    }
                }

                break;
            }
        }
    }

    /** Рядом нет ничего с содержимым или осыпающегося: вынуть блок можно, никого не обидев. */
    private boolean lonely(BlockPos p) {
        for (Direction dir : Direction.values()) {
            BlockState b = this.level.getBlockState(this.n.setWithOffset(p, dir));
            if (b.hasBlockEntity() || b.getBlock() instanceof FallingBlock) {
                return false;
            }
        }

        return true;
    }

    private static BlockState cracked(BlockState b) {
        Block k = b.getBlock();
        return k == Blocks.STONE_BRICKS ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : k == Blocks.DEEPSLATE_BRICKS ? Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState()
            : k == Blocks.DEEPSLATE_TILES ? Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState() : k == Blocks.POLISHED_BLACKSTONE_BRICKS ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
            : k == Blocks.NETHER_BRICKS ? Blocks.CRACKED_NETHER_BRICKS.defaultBlockState() : k == Blocks.GRASS_BLOCK || k == Blocks.DIRT ? Blocks.COARSE_DIRT.defaultBlockState()
            : k == Blocks.STONE || k == Blocks.SMOOTH_STONE ? Blocks.COBBLESTONE.defaultBlockState() : null;
    }

    /** Окна вылетают дальше всего — и в доме игрока тоже. Смотрим только те куски чанков, где стекло вообще есть. */
    private void glass() {
        double wide = this.s.weapon < 0 ? Math.min(24.0, this.s.r * 2.3) : this.kind.glass * Math.min(1.25, Math.max(0.25, this.s.r / Math.max(0.5, this.kind.crater)));
        int q = (int)Math.ceil(wide);
        int n = 0;
        MutableBlockPos m = new MutableBlockPos();
        List<BlockPos> out = new ArrayList<>();
        for (int cx = this.s.x - q >> 4; cx <= this.s.x + q >> 4; cx++) {
            for (int cz = this.s.z - q >> 4; cz <= this.s.z + q >> 4; cz++) {
                LevelChunk c = this.level.getChunkSource().getChunkNow(cx, cz);
                if (c == null) {
                    continue;
                }

                for (int sy = this.s.y - 12 >> 4; sy <= this.s.y + 28 >> 4; sy++) {
                    int i = c.getSectionIndexFromSectionY(sy);
                    if (i < 0 || i >= c.getSectionsCount() || !c.getSection(i).maybeHas(Crater::pane)) {
                        continue;
                    }

                    for (int k = 0; k < 4096; k++) {
                        BlockState b = c.getSection(i).getBlockState(k & 15, k >> 8, k >> 4 & 15);
                        if (!pane(b)) {
                            continue;
                        }

                        m.set((cx << 4) + (k & 15), (sy << 4) + (k >> 8), (cz << 4) + (k >> 4 & 15));
                        double d = Math.sqrt(m.distToCenterSqr(this.s.x + 0.5, this.s.y + 1.0, this.s.z + 0.5)) / wide;
                        // вблизи — всё подчистую, дальше — через одно
                        if (d < 1.0 && this.free(m, b) && this.rng.nextDouble() < 1.12 - d * d) {
                            out.add(m.immutable());
                        }
                    }
                }
            }
        }

        for (BlockPos p : out) {
            BlockState b = this.level.getBlockState(p);
            if (this.was.size() >= MANY + 2500) {
                break;
            }

            this.set(p, AIR);
            this.gone.add(p.asLong());
            n++;
            // звон и осколки стекла — там, где это услышат
            if (n <= 40 || n % 6 == 0) {
                this.level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, b), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 7, 0.3, 0.3, 0.3, 0.12);
            }

            if (n % 9 == 1 && n < 120) {
                this.level.playSound(null, p, net.minecraft.sounds.SoundEvents.GLASS_BREAK, net.minecraft.sounds.SoundSource.BLOCKS, 1.6F, 0.75F + this.rng.nextFloat() * 0.4F);
            }
        }

        this.s.panes = n;
    }

    private static boolean pane(BlockState b) {
        return b.is(ConventionalBlockTags.GLASS_BLOCKS) || b.is(ConventionalBlockTags.GLASS_PANES);
    }

    /** Что повисло в воздухе: двери, факелы, трава, рельсы, ковры. */
    private void hanging() {
        LongOpenHashSet look = new LongOpenHashSet();
        for (long k : this.was.keySet()) {
            for (Direction dir : Direction.values()) {
                look.add(this.n.set(k).move(dir).asLong());
            }
        }

        MutableBlockPos m = new MutableBlockPos();
        for (int pass = 0; pass < 6 && !look.isEmpty(); pass++) {
            LongOpenHashSet next = new LongOpenHashSet();
            for (long k : look) {
                BlockState b = this.level.getBlockState(m.set(k));
                if (solid(b) && !b.hasBlockEntity() && !this.taken.contains(k) && b.getFluidState().isEmpty() && !b.isCollisionShapeFullBlock(this.level, m) && !b.canSurvive(this.level, m)) {
                    this.set(m.immutable(), AIR);
                    for (Direction dir : Direction.values()) {
                        next.add(this.n.set(k).move(dir).asLong());
                    }
                }
            }

            look = next;
        }
    }
}

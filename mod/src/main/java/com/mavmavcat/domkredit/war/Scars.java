package com.mavmavcat.domkredit.war;

import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.ChunkReady;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.SignView;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;

/** Воронки: рвёт землю и стены, помнит каждый блок, потом ремонтная бригада всё возвращает. */
public final class Scars {
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;
    private static final BlockState[] SCORCH = new BlockState[]{
        Blocks.COARSE_DIRT.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
        Blocks.BASALT.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState()
    };
    private static final int MAX = 48;

    private Scars() {
    }

    /** Чанки вокруг воронки в памяти. */
    static boolean loaded(ServerLevel level, int x, int z, double r) {
        int d = (int)Math.ceil(r) + 3;
        for (int cx = x - d >> 4; cx <= x + d >> 4; cx++) {
            for (int cz = z - d >> 4; cz <= z + d >> 4; cz++) {
                if (!ChunkReady.has(level, cx, cz)) {
                    return false;
                }
            }
        }

        return true;
    }

    /** Попадание: заводит воронку (вырывает сразу или когда сюда кто-то придёт). */
    static Scar hit(ServerLevel level, WarData d, int kind, int x, int y, int z, double r, boolean foreign, String where) {
        long now = BankService.now(level.getServer());
        Scar s = new Scar();
        s.id = d.nextScar++;
        s.kind = kind;
        s.x = x;
        s.y = y;
        s.z = z;
        s.r = r;
        s.foreign = foreign;
        s.where = where;
        s.hitAt = now;
        long[] t = switch (kind) {
            case Scar.ROAD -> new long[]{1800L, 2400L};
            case Scar.STATION -> new long[]{5000L, 9000L};
            case Scar.CITY -> new long[]{3000L, 4200L};
            case Scar.METRO -> new long[]{2400L, 3600L};
            case Scar.POLICE -> new long[]{3000L, 4800L};
            default -> new long[]{3600L, 3000L};
        };
        s.fixAt = now + t[0];
        s.fixEnd = s.fixAt + t[1];
        while (d.scars.size() >= MAX) {
            Scar old = d.scars.stream().filter(q -> q.kind != Scar.CAMP).findFirst().orElse(null);
            if (old == null || !finish(level, old)) {
                break;
            }

            d.scars.remove(old);
        }

        d.scars.add(s);
        if (loaded(level, x, z, r)) {
            carve(level, d, s);
        }

        d.setDirty();
        return s;
    }

    /** Клетки чужих ещё не заделанных воронок: их снимок уже есть. */
    private static LongOpenHashSet taken(WarData d, Scar me) {
        LongOpenHashSet out = new LongOpenHashSet();
        for (Scar s : d.scars) {
            if (s != me && s.open && Math.abs(s.x - me.x) < 40 && Math.abs(s.z - me.z) < 40) {
                for (int i = s.next; i < s.size(); i++) {
                    out.add(s.cells.getLong(i));
                }
            }
        }

        return out;
    }

    private static double noise(int id, double x, double y, double z) {
        return 0.5 + 0.25 * Math.sin(x * 0.9 + id) + 0.15 * Math.sin(z * 1.3 + id * 2.1 + y * 0.7) + 0.1 * Math.sin((x + z) * 2.3 + id * 0.7);
    }

    private static boolean solid(BlockState s) {
        return !s.isAir() && !(s.getBlock() instanceof LiquidBlock);
    }

    private static boolean firm(ServerLevel level, BlockPos p, BlockState s) {
        return s.hasBlockEntity() || s.getDestroySpeed(level, p) < 0.0F || !s.getFluidState().isEmpty();
    }

    static void carve(ServerLevel level, WarData d, Scar s) {
        s.open = true;
        RandomSource rng = RandomSource.create(s.id * 341873128712L + s.x * 31L + s.z);
        LongOpenHashSet taken = taken(d, s);
        int R = (int)Math.ceil(s.r) + 2;
        // картины и рамки держатся за стену — такие стены не трогаем
        LongOpenHashSet keep = new LongOpenHashSet();
        for (HangingEntity h : level.getEntitiesOfClass(HangingEntity.class, new AABB(new BlockPos(s.x, s.y, s.z)).inflate(R + 1))) {
            BlockPos.betweenClosedStream(h.getBoundingBox().inflate(0.6)).forEach(q -> keep.add(q.asLong()));
        }

        List<int[]> homes = s.foreign ? List.of() : RoadService.houseBoxes(level.getServer());
        int[] station = com.mavmavcat.domkredit.grid.GridService.box(level.getServer());
        int[] police = com.mavmavcat.domkredit.law.PoliceHouse.box(level.getServer());
        MutableBlockPos m = new MutableBlockPos();
        MutableBlockPos n = new MutableBlockPos();
        LongOpenHashSet gone = new LongOpenHashSet();
        List<BlockPos> hole = new ArrayList<>();
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                int x = s.x + dx;
                int z = s.z + dz;
                if (own(homes, station, police, x, z)) {
                    continue;
                }

                for (int dy = -R; dy <= R + 2; dy++) {
                    double e = Math.sqrt(dx * dx + dz * dz + (dy < 0 ? dy * dy * 3.0 : dy * dy * 0.75));
                    if (e > s.r * (0.72 + 0.4 * noise(s.id, x, s.y + dy, z))) {
                        continue;
                    }

                    m.set(x, s.y + dy, z);
                    BlockState b = level.getBlockState(m);
                    if (!solid(b) || taken.contains(m.asLong()) || keep.contains(m.asLong()) || firm(level, m, b) || wet(level, m, n)) {
                        continue;
                    }

                    gone.add(m.asLong());
                    hole.add(m.immutable());
                }
            }
        }

        BuildCleanup.run(
            () -> {
                for (BlockPos q : hole) {
                    BlockState b = level.getBlockState(q);
                    s.add(q.asLong(), b, Blocks.AIR.defaultBlockState());
                    level.setBlock(q, Blocks.AIR.defaultBlockState(), FLAGS);
                }

                // края: опалённая земля и сколотый асфальт
                for (BlockPos q : hole) {
                    for (Direction dir : Direction.values()) {
                        n.setWithOffset(q, dir);
                        if (dir == Direction.UP || !gone.add(n.asLong()) || taken.contains(n.asLong()) || keep.contains(n.asLong())) {
                            continue;
                        }

                        BlockState b = level.getBlockState(n);
                        if (solid(b) && !firm(level, n, b) && b.isCollisionShapeFullBlock(level, n) && !(b.getBlock() instanceof LeavesBlock)
                            && !own(homes, station, police, n.getX(), n.getZ()) && rng.nextInt(10) < (dir == Direction.DOWN ? 8 : 4)) {
                            BlockState w = rng.nextInt(26) == 0 ? Blocks.MAGMA_BLOCK.defaultBlockState() : SCORCH[rng.nextInt(SCORCH.length)];
                            s.add(n.asLong(), b, w);
                            level.setBlock(n, w, FLAGS);
                        }
                    }
                }

                // что повисло в воздухе: двери, факелы, трава, рельсы
                for (int pass = 0; pass < 5; pass++) {
                    boolean any = false;
                    for (int dy = -R - 1; dy <= R + 4; dy++) {
                        for (int dx = -R - 1; dx <= R + 1; dx++) {
                            for (int dz = -R - 1; dz <= R + 1; dz++) {
                                m.set(s.x + dx, s.y + dy, s.z + dz);
                                BlockState b = level.getBlockState(m);
                                if (solid(b) && !b.hasBlockEntity() && !taken.contains(m.asLong()) && !b.isCollisionShapeFullBlock(level, m) && !b.canSurvive(level, m)) {
                                    s.add(m.asLong(), b, Blocks.AIR.defaultBlockState());
                                    level.setBlock(m, Blocks.AIR.defaultBlockState(), FLAGS);
                                    any = true;
                                }
                            }
                        }
                    }

                    if (!any) {
                        break;
                    }
                }
            }
        );
        s.sort();
        d.setDirty();
    }

    /** Дом игрока в Кредитограде: взрыв рядом его не ломает (станция и участок — городские, их чинит город). */
    private static boolean own(List<int[]> homes, int[] station, int[] police, int x, int z) {
        for (int[] b : homes) {
            if (x >= b[0] - 1 && x <= b[2] + 1 && z >= b[1] - 1 && z <= b[3] + 1 && !same(b, station) && !same(b, police)) {
                return true;
            }
        }

        return false;
    }

    private static boolean same(int[] a, int[] b) {
        return b != null && java.util.Arrays.equals(a, b);
    }

    /** Рядом вода или лава: стенку не рушим, иначе воронку зальёт. */
    private static boolean wet(ServerLevel level, BlockPos p, MutableBlockPos n) {
        for (Direction dir : Direction.values()) {
            if (dir != Direction.DOWN && !level.getFluidState(n.setWithOffset(p, dir)).isEmpty()) {
                return true;
            }
        }

        return false;
    }

    // ------------------------------------------------------------------ ремонт

    static void tick(MinecraftServer server, ServerLevel level, WarData d) {
        if (d.scars.isEmpty()) {
            return;
        }

        long now = BankService.now(server);
        int tick = server.getTickCount();
        Iterator<Scar> it = d.scars.iterator();
        int budget = 60;
        while (it.hasNext()) {
            Scar s = it.next();
            if (s.kind == Scar.CAMP) {
                continue;
            }

            if (!s.open) {
                if (now >= s.fixEnd) {
                    // пока никто не видел — и починили
                    it.remove();
                    d.setDirty();
                } else if (tick % 20 == s.id % 20 && loaded(level, s.x, s.z, s.r)) {
                    carve(level, d, s);
                }

                continue;
            }

            boolean here = loaded(level, s.x, s.z, s.r);
            if (now < s.fixAt) {
                if (here && tick % 8 == s.id % 8) {
                    smoke(level, s, now);
                }

                continue;
            }

            if (!here) {
                continue;
            }

            if (tick % 40 == s.id % 40) {
                crew(level, s, true);
            }

            int n = s.size();
            int want = now >= s.fixEnd ? n : (int)(n * (double)(now - s.fixAt) / Math.max(1L, s.fixEnd - s.fixAt));
            int step = 0;
            while (s.next < want && budget > 0 && step < 30) {
                if (!restore(level, s, s.next, true)) {
                    break;
                }

                s.next++;
                step++;
                budget--;
                d.setDirty();
            }

            if (s.next >= n) {
                crew(level, s, false);
                it.remove();
                d.setDirty();
                if (d.phase >= WarData.TENSION) {
                    Messenger.post(server, Messenger.SKY, done(s));
                }
            }
        }
    }

    private static String done(Scar s) {
        return "✅ " + switch (s.kind) {
            case Scar.ROAD -> "Дорога восстановлена";
            case Scar.STATION -> "Электростанция восстановлена, свет вернулся";
            case Scar.CITY -> "Разрушения устранены";
            case Scar.METRO -> "Вход в метро починен";
            case Scar.POLICE -> "Участок полиции починен";
            default -> "Воронка засыпана";
        } + ": " + s.where + ".";
    }

    /** Возвращает клетку. false — мешает игрок, подождём. */
    private static boolean restore(ServerLevel level, Scar s, int i, boolean show) {
        BlockPos p = BlockPos.of(s.cells.getLong(i));
        BlockState was = s.was(i);
        BlockState cur = level.getBlockState(p);
        BlockState put = s.put(i);
        // игрок успел что-то поставить — его блок остаётся
        boolean free = cur == put || cur.isAir() || cur.is(Blocks.FIRE) || cur.getBlock() instanceof LiquidBlock || cur.canBeReplaced();
        if (!free || cur == was) {
            return true;
        }

        if (was.blocksMotion()) {
            List<LivingEntity> in = level.getEntitiesOfClass(LivingEntity.class, new AABB(p), e -> !e.isSpectator());
            for (LivingEntity e : in) {
                if (e instanceof ServerPlayer && s.blocked++ < 400) {
                    if (s.blocked % 100 == 1) {
                        ((ServerPlayer)e).displayClientMessage(net.minecraft.network.chat.Component.literal("Здесь идёт ремонт — отойдите, пожалуйста"), true);
                    }

                    return false;
                }
            }

            for (LivingEntity e : in) {
                int top = level.getHeight(Types.MOTION_BLOCKING, p.getX(), p.getZ());
                e.teleportTo(e.getX(), Math.max(top, p.getY() + 1.0), e.getZ());
            }

            s.blocked = 0;
        }

        level.setBlock(p, was, FLAGS);
        if (show && was.blocksMotion() && level.random.nextInt(4) == 0) {
            level.playSound(null, p, was.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.5F, 0.9F);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, was), p.getX() + 0.5, p.getY() + 1.0, p.getZ() + 0.5, 4, 0.3, 0.1, 0.3, 0.02);
        }

        return true;
    }

    /** Сразу возвращает всё (лагеря, конец войны, слишком много воронок). false — чанк не в памяти. */
    static boolean finish(ServerLevel level, Scar s) {
        if (!s.open) {
            return true;
        }

        if (!loaded(level, s.x, s.z, s.r)) {
            return false;
        }

        BuildCleanup.run(() -> {
            s.blocked = 10000;
            for (; s.next < s.size(); s.next++) {
                restore(level, s, s.next, false);
            }
        });
        crew(level, s, false);
        return true;
    }

    private static void smoke(ServerLevel level, Scar s, long now) {
        boolean fresh = now - s.hitAt < 1600L;
        double w = s.r * 0.5;
        level.sendParticles(
            fresh ? ParticleTypes.CAMPFIRE_SIGNAL_SMOKE : ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, s.x + 0.5, s.y - s.r * 0.3, s.z + 0.5, fresh ? 3 : 1, w, 0.4, w, 0.012
        );
        if (fresh) {
            level.sendParticles(ParticleTypes.FLAME, s.x + 0.5, s.y - s.r * 0.35, s.z + 0.5, 4, w, 0.3, w, 0.02);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, s.x + 0.5, s.y, s.z + 0.5, 3, w, 0.5, w, 0.02);
        }
    }

    // ------------------------------------------------------------------ бригада

    private static final String[] CREW = new String[]{"Монтёр Остап", "Каменщик Богдан", "Крановщица Рита", "Прораб Семёныч", "Асфальтчик Лёня", "Сварщица Нина"};

    private static void crew(ServerLevel level, Scar s, boolean on) {
        String tag = "dkm_scar_" + s.id;
        AABB box = new AABB(new BlockPos(s.x, s.y, s.z)).inflate(s.r + 8.0, 14.0, s.r + 8.0);
        List<OfficerEntity> men = level.getEntitiesOfClass(OfficerEntity.class, box, e -> e.getTags().contains(tag));
        if (!on) {
            men.forEach(Entity::discard);
            level.getEntitiesOfClass(Display.class, box, e -> e.getTags().contains(tag)).forEach(Entity::discard);
            s.crew = 0;
            return;
        }

        if (level.getNearestPlayer(s.x, s.y, s.z, 96.0, false) == null) {
            return;
        }

        if (s.crew == 0) {
            s.crew = 1;
            SignView.put(level, tag, "Идут восстановительные работы", s.x + 0.5, s.y + 3.2, s.z + 0.5, 0.0F, 0xFFE08A00, 0xFFFFFFFF, 1.3F);
            level.getEntitiesOfClass(Display.TextDisplay.class, box, e -> e.getTags().contains(tag)).forEach(e -> e.setBillboardConstraints(Display.BillboardConstraints.VERTICAL));
        }

        for (int k = men.size(); k < 2; k++) {
            BlockPos at = spot(level, s, k);
            OfficerEntity m = at == null ? null : ModEntities.OFFICER.create(level, EntitySpawnReason.TRIGGERED);
            if (m != null) {
                m.addTag(tag);
                float yaw = (float)Math.toDegrees(Math.atan2(at.getX() - s.x, s.z - at.getZ()));
                m.setup(OfficerEntity.WORKER, 3, CREW[Math.floorMod(s.id * 2 + k, CREW.length)], at, yaw);
                level.addFreshEntity(m);
            }
        }

        for (OfficerEntity m : men) {
            m.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

    /** Где встать рабочему: на краю воронки, на твёрдом. */
    private static BlockPos spot(ServerLevel level, Scar s, int k) {
        for (int i = 0; i < 16; i++) {
            double a = (k * 8 + i) * Math.PI / 8.0;
            int x = (int)Math.round(s.x + Math.cos(a) * (s.r + 2.5));
            int z = (int)Math.round(s.z + Math.sin(a) * (s.r + 2.5));
            for (int y = s.y + 3; y > s.y - 6; y--) {
                BlockPos p = new BlockPos(x, y, z);
                if (level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                    && level.getFluidState(p).isEmpty() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) {
                    return p;
                }
            }
        }

        return null;
    }

    /** Военный лагерь и прочее временное: ставит блоки, помня, что было. */
    static void place(ServerLevel level, Scar s, BlockPos p, BlockState b) {
        BlockState old = level.getBlockState(p);
        if (old != b && !old.hasBlockEntity() && old.getFluidState().isEmpty()) {
            s.add(p.asLong(), old, b);
            level.setBlock(p, b, FLAGS);
        }
    }

    static boolean inChunk(Scar s, long k) {
        return s.x >> 4 == ChunkPos.getX(k) && s.z >> 4 == ChunkPos.getZ(k);
    }
}

package com.mavmavcat.domkredit.war;

import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.tags.ItemTags;
import com.mavmavcat.domkredit.grid.GridService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.ChunkReady;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.UtilityService;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mavmavcat.domkredit.road.SignView;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;

/** Воронки: рвёт землю и стены, помнит каждый блок, потом ремонтная бригада всё возвращает. */
public final class Scars {
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;
    private static final int MAX = 64;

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
    static Scar hit(ServerLevel level, WarData d, int kind, int x, int y, int z, double r, boolean foreign, String where, Kind weapon) {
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
        s.weapon = weapon.ordinal();
        s.hitAt = now;
        // сколько ждать бригаду и сколько она работает (такты)
        long[] t = switch (kind) {
            case Scar.ROAD -> new long[]{3000L, 4800L};
            case Scar.STATION -> new long[]{5000L, 11000L};
            case Scar.CITY -> new long[]{5400L, 8400L};
            case Scar.HOME -> new long[]{4200L, 7200L};
            case Scar.METRO -> new long[]{3000L, 5400L};
            case Scar.POLICE, Scar.COLONY -> new long[]{4200L, 6600L};
            case Scar.TOWER -> new long[]{4200L, 7800L};
            case Scar.RAIL -> new long[]{3000L, 5400L};
            case Scar.LAKE, Scar.DEBRIS -> new long[]{2400L, 3000L};
            default -> new long[]{5400L, 5400L};
        };
        if (weapon == Kind.DEBRIS || r < 2.0) {
            t = new long[]{1600L, 1800L};
        }

        s.fixAt = now + t[0];
        s.fixEnd = s.fixAt + t[1];
        while (d.scars.size() >= MAX) {
            // самое старое из того, до чего сейчас можно дотянуться: далёкие открытые воронки ждут, пока к ним придут
            Scar old = d.scars.stream().filter(q -> q.kind != Scar.CAMP && (!q.open || loaded(level, q.x, q.z, q.reach()))).findFirst().orElse(null);
            if (old == null || !finish(level, old)) {
                break;
            }

            d.scars.remove(old);
            UtilityService.repaired(level.getServer(), old::over);
        }

        d.scars.add(s);
        if (loaded(level, x, z, s.reach())) {
            Crater.dig(level, d, s);
        }

        d.setDirty();
        return s;
    }

    /** Незаделанные разрушения внутри прямоугольника. */
    static boolean over(WarData d, int x0, int z0, int x1, int z1) {
        for (Scar s : d.scars) {
            if (s.over(x0, z0, x1, z1)) {
                return true;
            }
        }

        return false;
    }

    /** Кто-то начинает здесь большую стройку (или снос): сначала вернуть всё как было, иначе ремонт потом поставит старое. */
    static void settle(ServerLevel level, WarData d, int x0, int z0, int x1, int z1) {
        for (Iterator<Scar> it = d.scars.iterator(); it.hasNext(); ) {
            Scar s = it.next();
            if (s.over(x0, z0, x1, z1)) {
                if (!s.open || finish(level, s)) {
                    UtilityService.repaired(level.getServer(), s::over);
                    it.remove();
                    d.setDirty();
                }
            }
        }
    }

    // ------------------------------------------------------------------ ремонт

    /** Приехала помощь: всё, что осталось, починят в k раз быстрее. */
    static void hurry(MinecraftServer server, WarData d, double k) {
        long now = BankService.now(server);
        for (Scar s : d.scars) {
            if (s.kind != Scar.CAMP) {
                s.fixAt = Math.min(s.fixAt, now + (long)(Math.max(0L, s.fixAt - now) / k));
                s.fixEnd = Math.max(s.fixAt + 100L, now + (long)(Math.max(0L, s.fixEnd - now) / k));
                if (s.kind == Scar.STATION) {
                    GridService.sooner(server, s.fixEnd);
                }
            }
        }

        d.cityDark = Math.min(d.cityDark, now + (long)(Math.max(0L, d.cityDark - now) / k));
        d.setDirty();
    }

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
                } else if (tick % 20 == s.id % 20 && loaded(level, s.x, s.z, s.reach())) {
                    Crater.dig(level, d, s);
                }

                continue;
            }

            boolean here = loaded(level, s.x, s.z, s.reach());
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
                UtilityService.repaired(server, s::over);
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
            case Scar.COLONY -> "Колония отстроена";
            case Scar.HOME -> "Дом отстроен, стёкла вставлены";
            case Scar.TOWER -> "Вышка стоит, связь вернулась";
            case Scar.RAIL -> "Пути уложены заново";
            case Scar.LAKE -> "Берег и причал починены";
            case Scar.PLACE -> "Место приведено в порядок";
            case Scar.DEBRIS -> "Обломки убраны";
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

        if (!loaded(level, s.x, s.z, s.reach())) {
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
        boolean fresh = now - s.hitAt < 2400L;
        double w = s.r * 0.45;
        if (s.kind == Scar.LAKE) {
            level.sendParticles(ParticleTypes.BUBBLE_POP, s.x + 0.5, s.y + 1.1, s.z + 0.5, 8, w, 0.05, w, 0.02);
            return;
        }

        // столб дыма видно издалека — по нему и ищут место прилёта
        level.sendParticles(
            fresh ? ParticleTypes.CAMPFIRE_SIGNAL_SMOKE : ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, s.x + 0.5, s.y - s.r * 0.2, s.z + 0.5, fresh ? 3 : 1, w, 0.4, w, 0.012
        );
        if (!fresh || s.size() == 0) {
            return;
        }

        // огоньки на выжженных клетках: настоящий огонь пожёг бы то, что потом не восстановить
        int fire = s.kindOf().fire;
        for (int k = 0; k < 4 + fire * 4; k++) {
            int i = level.random.nextInt(s.size());
            BlockPos p = BlockPos.of(s.cells.getLong(i));
            if (!s.put(i).isAir() && level.getBlockState(p.above()).isAir()) {
                level.sendParticles(s.put(i).is(Blocks.MAGMA_BLOCK) || k < fire * 3 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 1.05, p.getZ() + 0.5, 3, 0.25, 0.1, 0.25, 0.012);
            }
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

        for (int k = men.size(); k < (s.r > 7.0 ? 3 : 2); k++) {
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

    /** Помощь бригаде: восемь камней, кирпичей или досок — ремонт ближе к концу, а помощнику спасибо и немного кредо. */
    static String help(ServerPlayer p, OfficerEntity npc) {
        MinecraftServer server = p.level().getServer();
        WarData d = WarData.get(server);
        Scar s = null;
        for (Scar q : d.scars) {
            if (npc.getTags().contains("dkm_scar_" + q.id)) {
                s = q;
            }
        }

        ItemStack it = p.getMainHandItem();
        if (s == null || !(it.is(ItemTags.PLANKS) || it.is(ItemTags.STONE_CRAFTING_MATERIALS) || it.is(ItemTags.STONE_BRICKS) || it.is(Items.STONE) || it.is(Items.BRICK) || it.is(Items.BRICKS) || it.is(Items.IRON_INGOT))) {
            return null;
        } else if (s.helped >= 8) {
            return "Материалов уже с запасом, спасибо! Дальше только руки.";
        } else if (it.getCount() < 8 && !p.hasInfiniteMaterials()) {
            return "Нужно хотя бы восемь штук — на одно ведро раствора.";
        }

        long now = BankService.now(server);
        it.consume(8, p);
        s.helped++;
        s.fixEnd = Math.max(now + 100L, s.fixEnd - Math.max(400L, (s.fixEnd - now) / 8L));
        d.setDirty();
        if (s.kind == Scar.STATION) {
            GridService.sooner(server, s.fixEnd);
        } else if (d.cityDark > now && s.foreign) {
            d.cityDark = Math.min(d.cityDark, Math.max(s.fixEnd, now));
        }

        Wallet.earn(p, 15, "помощь ремонтной бригаде");
        long min = Math.max(1L, (s.fixEnd - now) / 1200L);
        return "Вот это дело! Закончим через ~" + min + " мин. Держите за труды " + Wallet.text(p, 15) + ".";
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

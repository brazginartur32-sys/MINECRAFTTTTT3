package com.mavmavcat.domkredit.grid;

import com.mavmavcat.domkredit.ChunkReady;
import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.metro.MetroNet;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.mobile.MobileConfig;
import com.mavmavcat.domkredit.power.DtekService;
import com.mavmavcat.domkredit.rail.RailConfig;
import com.mavmavcat.domkredit.rail.RailNet;
import com.mavmavcat.domkredit.road.RoadBuilder;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.RoadTerrain;
import com.mavmavcat.domkredit.road.Zones;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap.Types;

/**
 * Городская электросеть Кредитограда: электростанция, опоры с проводами вдоль дорог и уличные фонари. Фонарь горит, когда темно и
 * в сети есть ток; ток пропадает по графику ДТЕК и после попадания по станции.
 */
public final class GridService {
    /** Запас вокруг станции: здесь земля плавно сходится с рельефом. */
    private static final int SKIRT = 7;
    private static final int FLAGS = Plot.FLAGS;
    /** Держит чанки, пока в них идёт стройка. */
    public static TicketType ticket;
    private static CompletableFuture<List<GridPlanner.Site>> planning;
    private static CompletableFuture<GridData> routing;
    private static GridPlanner planner;
    private static List<GridPlanner.Site> sites;
    private static int siteAt;
    /** Загруженные фонари по чанкам. */
    private static final Long2ObjectOpenHashMap<LongArrayList> LAMPS = new Long2ObjectOpenHashMap<>();
    private static final LongArrayList ORDER = new LongArrayList();
    /** Только что найденные фонари: их включают вне очереди. */
    private static final LongArrayList JUST = new LongArrayList();
    private static boolean orderDirty;
    private static int cursor;
    /** Чанки, которые надо осмотреть: найти фонари и поставить опоры. */
    private static final LongOpenHashSet FRESH = new LongOpenHashSet();
    private static int flicker;
    private static boolean flickerOff;
    private static boolean lastOn = true;

    private GridService() {
    }

    public static void init() {
        ticket = Registry.register(BuiltInRegistries.TICKET_TYPE, DomKredit.id("grid_build"), new TicketType(80L, 2));
    }

    public static void reset() {
        planning = null;
        routing = null;
        planner = null;
        sites = null;
        siteAt = 0;
        LAMPS.clear();
        ORDER.clear();
        JUST.clear();
        orderDirty = false;
        cursor = 0;
        FRESH.clear();
        LATER.clear();
        flicker = 0;
        flickerOff = false;
        lastOn = true;
    }

    public static void onChunkLoad(ServerLevel level, LevelChunk c) {
        if (level == level.getServer().overworld()) {
            FRESH.add(c.getPos().toLong());
        }
    }

    // ------------------------------------------------------------------ ток

    /** Станция разрушена и ещё не восстановлена. */
    public static boolean broken(MinecraftServer server) {
        long until = GridData.get(server).downUntil;
        return until > 0L && BankService.now(server) < until;
    }

    public static long brokenUntil(MinecraftServer server) {
        return GridData.get(server).downUntil;
    }

    /** Есть ли ток в городской сети Кредитограда. */
    public static boolean on(MinecraftServer server) {
        return !DtekService.outageNow(server);
    }

    /** Попадание по станции: свет моргает и гаснет до указанного времени. */
    public static void strike(MinecraftServer server, long until) {
        GridData d = GridData.get(server);
        if (!DtekService.outageNow(server)) {
            flicker = 36;
        }

        d.downUntil = Math.max(d.downUntil, until);
        d.setDirty();
    }

    /** Станцию чинят быстрее обещанного: ток вернётся раньше. */
    public static void sooner(MinecraftServer server, long until) {
        GridData d = GridData.get(server);
        if (d.downUntil > until) {
            d.downUntil = until;
            d.setDirty();
        }
    }

    /** Моргает прямо сейчас и в этот миг погасло. */
    private static boolean dark(MinecraftServer server) {
        return flicker > 0 ? flickerOff : !on(server);
    }

    private static boolean night(ServerLevel level) {
        long t = Math.floorMod(level.getDayTime(), 24000L);
        return t >= 12400L && t <= 23600L || level.isThundering();
    }

    // ------------------------------------------------------------------ такт

    public static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        GridData d = GridData.get(server);
        if (!d.planned) {
            plan(server, level, d);
        } else if (d.station && d.cols < columns(d)) {
            construct(server, level, d);
        }

        // часы перевели назад командой — авария не растягивается на недели
        if (d.downUntil > BankService.now(server) + 48000L) {
            d.downUntil = BankService.now(server);
        }

        if (d.downUntil > 0L && BankService.now(server) >= d.downUntil) {
            d.downUntil = 0L;
            d.setDirty();
        }

        survey(server, level, d);
        if (flicker > 0) {
            flicker--;
            boolean off = flicker < 4 || flicker / 3 % 3 == 0;
            if (off != flickerOff) {
                flickerOff = off;
                DtekService.flick(server, !off);
                for (var p : server.getPlayerList().getPlayers()) {
                    p.level().playSound(null, p.blockPosition(), off ? SoundEvents.REDSTONE_TORCH_BURNOUT : SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 0.5F, 0.8F);
                }
            }
        }

        boolean on = !dark(server);
        boolean city = !com.mavmavcat.domkredit.war.WarService.cityDark(server);
        lamps(level, on && night(level), city && night(level), flicker > 0 || on != lastOn || city != lastCity);
        lastOn = on;
        lastCity = city;
        if (d.station && server.getTickCount() % 40 == 9) {
            smoke(level, d, !broken(server));
        }
    }

    /** Осмотр загрузившихся чанков понемногу. */
    private static void survey(MinecraftServer server, ServerLevel level, GridData d) {
        if (FRESH.isEmpty()) {
            return;
        }

        int budget = 6;
        LongArrayList done = new LongArrayList();
        LongArrayList work = new LongArrayList(FRESH);
        int start = server.getTickCount() % Math.max(1, work.size());
        for (int i = 0; i < Math.min(work.size(), 48) && budget > 0; i++) {
            long k = work.getLong((start + i) % work.size());
            LevelChunk c = level.getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k));
            if (c == null) {
                done.add(k);
                forget(k);
                continue;
            }

            if (!ChunkReady.ready(level, k)) {
                continue;
            }

            budget--;
            scan(level, c, RoadService.roadChunk(k));
            if (d.planned && !d.poles.isEmpty()) {
                if (RoadService.pending(server, k)) {
                    continue;
                }

                poles(level, d, k);
                glade(level, d, k);
            } else if (!d.planned) {
                // линии ещё не рассчитаны: чанк понадобится снова
                LATER.add(k);
            }

            done.add(k);
        }

        done.forEach((java.util.function.LongConsumer)FRESH::remove);
    }

    private static final LongOpenHashSet LATER = new LongOpenHashSet();

    private static void forget(long k) {
        if (LAMPS.remove(k) != null) {
            orderDirty = true;
        }
    }

    /** Дорогу в чанке построили или перестроили: фонари могли появиться. */
    public static void rebuilt(long k) {
        FRESH.add(k);
    }

    // ------------------------------------------------------------------ фонари

    /** Фонарь поставлен. */
    static void lamp(ServerLevel level, BlockPos pos) {
        if (level == level.getServer().overworld()) {
            LongArrayList l = LAMPS.computeIfAbsent(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4), k -> {
                abroad(k);
                return new LongArrayList();
            });
            if (!l.contains(pos.asLong())) {
                l.add(pos.asLong());
                JUST.add(pos.asLong());
                orderDirty = true;
            }
        }
    }

    /** Фонари за границей питает Штадтверке, а не наша станция. */
    private static final LongOpenHashSet CITY = new LongOpenHashSet();
    private static boolean lastCity = true;

    private static void abroad(long k) {
        if (com.mavmavcat.domkredit.rail.Country.foreignAt(ChunkPos.getX(k) * 16 + 8.0, ChunkPos.getZ(k) * 16 + 8.0)) {
            CITY.add(k);
        } else {
            CITY.remove(k);
        }
    }

    /** Старый фонарь Штайнбурга: кованая лампа на столбе из двух жердей и каменной тумбы. */
    private static boolean cityLamp(ServerLevel level, BlockPos p) {
        return level.getBlockState(p.below()).is(Blocks.DARK_OAK_FENCE) && level.getBlockState(p.below(2)).is(Blocks.DARK_OAK_FENCE) && level.getBlockState(p.below(3)).is(Blocks.STONE_BRICK_WALL)
            && com.mavmavcat.domkredit.rail.CityLife.inCity(level, p);
    }

    /** Собирает фонари чанка; старые (лампа с датчиком света) меняет на новые. */
    private static void scan(ServerLevel level, LevelChunk c, boolean road) {
        LongArrayList found = new LongArrayList();
        boolean city = com.mavmavcat.domkredit.rail.CityLife.inCity(level, new BlockPos(c.getPos().getMinBlockX() + 8, 64, c.getPos().getMinBlockZ() + 8));
        LevelChunkSection[] secs = c.getSections();
        MutableBlockPos m = new MutableBlockPos();
        for (int i = 0; i < secs.length; i++) {
            LevelChunkSection s = secs[i];
            if (s.hasOnlyAir() || !s.maybeHas(b -> b.is(ModBlocks.STREET_LAMP) || road && b.is(Blocks.REDSTONE_LAMP) || city && b.is(Blocks.LANTERN))) {
                continue;
            }

            int y0 = level.getSectionYFromSectionIndex(i) << 4;
            for (int q = 0; q < 4096; q++) {
                BlockState b = s.getBlockState(q & 15, q >> 8, q >> 4 & 15);
                boolean mine = b.is(ModBlocks.STREET_LAMP);
                if (city && b.is(Blocks.LANTERN)) {
                    m.set(c.getPos().getMinBlockX() + (q & 15), y0 + (q >> 8), c.getPos().getMinBlockZ() + (q >> 4 & 15));
                    if (cityLamp(level, m)) {
                        level.setBlock(m, ModBlocks.STREET_LAMP.defaultBlockState(), FLAGS | Block.UPDATE_SKIP_ON_PLACE);
                        found.add(m.asLong());
                    }

                    continue;
                }

                if (!mine && !(road && b.is(Blocks.REDSTONE_LAMP))) {
                    continue;
                }

                m.set(c.getPos().getMinBlockX() + (q & 15), y0 + (q >> 8), c.getPos().getMinBlockZ() + (q >> 4 & 15));
                if (!mine) {
                    if (!level.getBlockState(m.above()).is(Blocks.DAYLIGHT_DETECTOR) || !level.getBlockState(m.below()).is(Blocks.STONE_BRICK_WALL)) {
                        continue;
                    }

                    level.setBlock(m.above(), Blocks.AIR.defaultBlockState(), FLAGS);
                    level.setBlock(m, ModBlocks.STREET_LAMP.defaultBlockState(), FLAGS);
                }

                found.add(m.asLong());
            }
        }

        long k = c.getPos().toLong();
        if (!found.isEmpty()) {
            abroad(k);
            LAMPS.put(k, found);
            JUST.addAll(found);
            orderDirty = true;
        } else {
            forget(k);
        }
    }

    /** Загруженные фонари — по кругу, за две секунды все (при аварии — за пару тактов, волной). */
    private static void lamps(ServerLevel level, boolean home, boolean city, boolean fast) {
        if (orderDirty) {
            orderDirty = false;
            ORDER.clear();
            for (LongArrayList l : LAMPS.values()) {
                ORDER.addAll(l);
            }

        }

        for (int i = 0; i < 48 && !JUST.isEmpty(); i++) {
            light(level, JUST.removeLong(JUST.size() - 1), home, city);
        }

        // место в круге не сбрасываем: на ходу чанки меняются каждый такт, и хвост списка не дождался бы очереди никогда
        int n = ORDER.size();
        int step = n == 0 ? 0 : fast ? n : Math.max(1, n / 40);
        for (int i = 0; i < step; i++) {
            cursor = (cursor + 1) % n;
            light(level, ORDER.getLong(cursor), home, city);
        }
    }

    private static void light(ServerLevel level, long at, boolean home, boolean city) {
        BlockPos m = BlockPos.of(at);
        long k = ChunkPos.asLong(m.getX() >> 4, m.getZ() >> 4);
        LevelChunk c = level.getChunkSource().getChunkNow(m.getX() >> 4, m.getZ() >> 4);
        if (c == null) {
            forget(k);
            return;
        }

        BlockState s = c.getBlockState(m);
        boolean lit = CITY.contains(k) ? city : home;
        if (s.is(ModBlocks.STREET_LAMP) && s.getValue(StreetLampBlock.LIT) != lit) {
            level.setBlock(m, s.setValue(StreetLampBlock.LIT, lit), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** Для аудита: поставить опору сразу. */
    public static void debugPole(ServerLevel level, GridData.Pole p) {
        long k = ChunkPos.asLong(p.x >> 4, p.z >> 4);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.getChunk((p.x >> 4) + dx, (p.z >> 4) + dz);
            }
        }

        scan(level, level.getChunk(p.x >> 4, p.z >> 4), true);
        poles(level, GridData.get(level.getServer()), k);
        glade(level, GridData.get(level.getServer()), k);
    }

    /** Автотест: моргает ли, есть ли ток и какие фонари горят. */
    public static String debugState(MinecraftServer server) {
        StringBuilder b = new StringBuilder("моргает " + flicker + ", ток " + on(server) + ", в круге " + ORDER.size() + ", новых " + JUST.size());
        ServerLevel level = server.overworld();
        LAMPS.forEach((k, l) -> {
            boolean near = level.getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k)) != null;
            for (long q : l) {
                BlockState s = level.getBlockState(BlockPos.of(q));
                if (s.is(ModBlocks.STREET_LAMP) && s.getValue(StreetLampBlock.LIT)) {
                    b.append("; ").append(BlockPos.of(q).toShortString()).append(near ? "" : " (чанк не загружен)");
                }
            }
        });
        return b.toString();
    }

    public static int[] debugLamps(ServerLevel level) {
        int lit = 0;
        int all = 0;
        for (LongArrayList l : LAMPS.values()) {
            for (long q : l) {
                BlockState s = level.getBlockState(BlockPos.of(q));
                if (s.is(ModBlocks.STREET_LAMP)) {
                    all++;
                    lit += s.getValue(StreetLampBlock.LIT) ? 1 : 0;
                }
            }
        }

        return new int[]{all, lit};
    }

    /** Автотест: фонари Штайнбурга в памяти — {всего, горят}. */
    public static int[] debugCityLamps(ServerLevel level) {
        int[] out = new int[2];
        LAMPS.forEach((k, l) -> {
            if (CITY.contains((long)k) && level.hasChunk(ChunkPos.getX(k), ChunkPos.getZ(k))) {
                for (long q : l) {
                    BlockState s = level.getBlockState(BlockPos.of(q));
                    if (s.is(ModBlocks.STREET_LAMP)) {
                        out[0]++;
                        out[1] += s.getValue(StreetLampBlock.LIT) ? 1 : 0;
                    }
                }
            }
        });
        return out;
    }

    // ------------------------------------------------------------------ планирование

    private static void plan(MinecraftServer server, ServerLevel level, GridData d) {
        if (routing != null) {
            if (routing.isDone()) {
                GridData r;
                try {
                    r = routing.join();
                } catch (RuntimeException e) {
                    DomKredit.LOGGER.error("Электросеть: линии не рассчитаны", e);
                    r = null;
                }

                routing = null;
                planner = null;
                if (r != null) {
                    d.poles.clear();
                    d.poles.addAll(r.poles);
                }

                d.planned = true;
                d.setDirty();
                FRESH.addAll(LATER);
                LATER.clear();
                DomKredit.LOGGER.info("Электросеть: станция {} ({}, {}, {}), опор {}", d.station ? "есть" : "негде", d.x, d.y, d.z, d.poles.size());
            }

            return;
        }

        if (planning == null && sites == null) {
            if (server.getTickCount() % 40 != 11 || !settled(server)) {
                return;
            }

            RoadNet net = RoadNet.get(server);
            List<int[]> houses = RoadService.houseBoxes(server);
            int sea = level.getSeaLevel();
            planner = new GridPlanner(net, new RoadTerrain(level), houses, sea);
            GridPlanner p = planner;
            planning = CompletableFuture.supplyAsync(p::sites);
            return;
        }

        if (planning != null) {
            if (planning.isDone()) {
                try {
                    sites = planning.join();
                } catch (RuntimeException e) {
                    DomKredit.LOGGER.error("Электросеть: ошибка поиска места", e);
                    sites = List.of();
                }

                planning = null;
                siteAt = 0;
            }

            return;
        }

        // место проверяется по настоящим блокам: в старом мире там может стоять чужая постройка
        if (siteAt >= Math.min(sites.size(), 24)) {
            d.failure = sites.isEmpty() ? "нет ровного места" : "все места заняты";
            d.station = false;
            route(d);
            return;
        }

        GridPlanner.Site s = sites.get(siteAt);
        GridData t = new GridData();
        t.x = s.x();
        t.y = s.y();
        t.z = s.z();
        t.turn = s.turn();
        if (!plot(t).load(level, ticket)) {
            return;
        }

        if (!plot(t).natural(level, 3, null)) {
            siteAt++;
            return;
        }

        d.x = t.x;
        d.y = t.y;
        d.z = t.z;
        d.turn = t.turn;
        d.station = true;
        d.cols = 0;
        d.failure = "";
        d.setDirty();
        route(d);
    }

    private static void route(GridData d) {
        GridPlanner p = planner;
        GridData t = new GridData();
        t.station = d.station;
        t.x = d.x;
        t.y = d.y;
        t.z = d.z;
        t.turn = d.turn;
        routing = CompletableFuture.supplyAsync(() -> {
            if (t.station) {
                p.lines(t);
            }

            return t;
        });
    }

    private static boolean settled(MinecraftServer server) {
        RoadNet net = RoadService.ready(server);
        if (net == null || !net.zoned || !RoadService.settled(server) || !RoadService.indexed()) {
            return false;
        }

        if (MetroService.enabled() && !MetroNet.get(server).planned && MetroNet.get(server).failure.isEmpty()) {
            return false;
        }

        RailNet rail = RailNet.get(server);
        return !RailConfig.get().enabled || rail.planned && net.rail >= 3 || !rail.failure.isEmpty();
    }

    // ------------------------------------------------------------------ стройка станции

    private static Plot plot(GridData d) {
        return new Plot(PowerStation.get(), PowerStation.W, PowerStation.D, PowerStation.H, d.x, d.y, d.z, d.turn, SKIRT);
    }

    private static int columns(GridData d) {
        return (d.sizeX() + SKIRT * 2) * (d.sizeZ() + SKIRT * 2);
    }

    public static boolean ready(MinecraftServer server) {
        GridData d = GridData.get(server);
        return d.planned && d.station && d.cols >= columns(d);
    }

    private static void construct(MinecraftServer server, ServerLevel level, GridData d) {
        Plot plot = plot(d);
        if (!plot.load(level, ticket)) {
            return;
        }

        long until = System.nanoTime() + MobileConfig.get().budgetNs(6000000L, 2);
        int all = columns(d);
        while (d.cols < all && System.nanoTime() < until) {
            for (int i = 0; i < 16 && d.cols < all; i++, d.cols++) {
                plot.column(level, d.cols);
            }
        }

        d.setDirty();
        if (d.cols >= all) {
            DomKredit.LOGGER.info("Электростанция построена: ({}, {}, {})", d.x, d.y, d.z);
            for (int cx = d.x >> 4; cx <= d.x + d.sizeX() >> 4; cx++) {
                for (int cz = d.z >> 4; cz <= d.z + d.sizeZ() >> 4; cz++) {
                    FRESH.add(ChunkPos.asLong(cx, cz));
                }
            }
        }
    }

    /** Дым из труб и пар градирен: есть, пока станция работает. */
    private static void smoke(ServerLevel level, GridData d, boolean lit) {
        if (d.cols < columns(d)) {
            return;
        }

        MutableBlockPos m = new MutableBlockPos();
        for (int[] q : PowerStation.campfires()) {
            m.set(d.wx(q[0], q[2]), d.y + q[1], d.wz(q[0], q[2]));
            LevelChunk c = level.getChunkSource().getChunkNow(m.getX() >> 4, m.getZ() >> 4);
            if (c != null) {
                BlockState s = c.getBlockState(m);
                if (s.is(Blocks.CAMPFIRE) && s.getValue(BlockStateProperties.LIT) != lit) {
                    level.setBlock(m, s.setValue(BlockStateProperties.LIT, lit), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }

    // ------------------------------------------------------------------ опоры

    private static void poles(ServerLevel level, GridData d, long k) {
        for (int i = 0; i < d.poles.size(); i++) {
            GridData.Pole p = d.poles.get(i);
            if (ChunkPos.asLong(p.x >> 4, p.z >> 4) != k || p.gone) {
                continue;
            }

            if (i == 0) {
                p.built = d.cols >= columns(d);
                continue;
            }

            boolean fresh = !p.built;
            if (fresh) {
                raise(level, d, p);
                d.setDirty();
            }

            if (p.built) {
                wire(level, d, p);
            }

            if (fresh) {
                // опора сдвинулась или не встала: провода следующих тянутся куда надо
                for (GridData.Pole q : d.poles) {
                    if (q.built && q != p && (q.parent == i || p.gone && parent(d, q) == parent(d, p))) {
                        wire(level, d, q);
                    }
                }
            }
        }
    }

    /** Просека под проводами: ветки над линией и деревья, которые в неё лезут. Один раз на чанк. */
    private static void glade(ServerLevel level, GridData d, long k) {
        if (!d.cleared.add(k)) {
            return;
        }

        d.setDirty();
        int x0 = ChunkPos.getX(k) << 4;
        int z0 = ChunkPos.getZ(k) << 4;
        LongOpenHashSet cut = new LongOpenHashSet();
        MutableBlockPos m = new MutableBlockPos();
        List<int[]> houses = null;
        for (GridData.Pole p : d.poles) {
            if (p.gone) {
                continue;
            }

            GridData.Pole q = parent(d, p);
            if (q == null || Math.max(p.x, q.x) < x0 - 4 || Math.min(p.x, q.x) > x0 + 19 || Math.max(p.z, q.z) < z0 - 4 || Math.min(p.z, q.z) > z0 + 19) {
                continue;
            }

            if (houses == null) {
                houses = RoadService.houseBoxes(level.getServer());
            }

            double len = Math.hypot(q.x - p.x, q.z - p.z);
            double sag = Math.min(2.6, len * len * 0.0016);
            double nx = -(q.z - p.z) / Math.max(1.0, len);
            double nz = (q.x - p.x) / Math.max(1.0, len);
            for (double s = 0.0; s <= len; s += 0.7) {
                double f = s / Math.max(1.0, len);
                int low = (int)Math.floor(p.y + (q.y - p.y) * f - sag * 4.0 * f * (1.0 - f)) - 1;
                for (int o = -3; o <= 3; o++) {
                    int x = (int)Math.floor(p.x + 0.5 + (q.x - p.x) * f + nx * o);
                    int z = (int)Math.floor(p.z + 0.5 + (q.z - p.z) * f + nz * o);
                    if (x < x0 || x > x0 + 15 || z < z0 || z > z0 + 15 || Zones.protectedAt(x, low, z) || Zones.near(houses, x, z, 3) != null) {
                        continue;
                    }

                    int top = level.getHeight(Types.MOTION_BLOCKING, x, z);
                    for (int y = top; y >= low; y--) {
                        BlockState b = level.getBlockState(m.set(x, y, z));
                        if (b.is(BlockTags.LEAVES) || b.is(BlockTags.LOGS)) {
                            level.setBlock(m, Blocks.AIR.defaultBlockState(), FLAGS);
                            cut.add(com.mavmavcat.domkredit.TreeTidy.key(x, z));
                        }
                    }
                }
            }
        }

        if (!cut.isEmpty()) {
            List<int[]> boxes = houses;
            com.mavmavcat.domkredit.TreeTidy.fell(level, cut, x0 - 4, z0 - 4, x0 + 19, z0 + 19,
                q -> Zones.protectedAt(q.getX(), q.getY(), q.getZ()) || Zones.near(boxes, q.getX(), q.getZ(), 3) != null);
        }
    }

    /** Ближайшая стоящая опора по направлению к станции. */
    private static GridData.Pole parent(GridData d, GridData.Pole p) {
        int i = p.parent;
        for (int n = 0; n < 8 && i >= 0; n++) {
            GridData.Pole q = d.poles.get(i);
            if (!q.gone) {
                return q;
            }

            i = q.parent;
        }

        return null;
    }

    private static void wire(ServerLevel level, GridData d, GridData.Pole p) {
        BlockPos at = new BlockPos(p.x, p.y, p.z);
        if (level.hasChunk(p.x >> 4, p.z >> 4) && level.getBlockEntity(at) instanceof PylonBlockEntity be) {
            GridData.Pole q = parent(d, p);
            BlockPos to = q == null || Math.hypot(q.x - p.x, q.z - p.z) > 150.0 ? null : new BlockPos(q.x, q.y, q.z);
            if (to == null ? be.link() != null : !to.equals(be.link())) {
                be.link(to, q != null && q.alongX, q != null && q.wide ? 3 : 2);
            }
        }
    }

    private static final int[][] SHIFTS = new int[][]{{0, 0}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}, {3, 3}, {-3, 3}, {3, -3}, {-3, -3}, {4, 0}, {-4, 0}, {0, 4}, {0, -4}};

    /** Высота земли под опорой, если место свободно: ствол и траверса проходят только сквозь природу. */
    private static int footing(ServerLevel level, GridData.Pole p, int px, int pz, int leg) {
        MutableBlockPos m = new MutableBlockPos();
        int g = p.y;
        for (int dx = -leg; dx <= leg; dx++) {
            for (int dz = -leg; dz <= leg; dz++) {
                int y = p.y + 1;
                while (y > p.y - 40) {
                    BlockState s = level.getBlockState(m.set(px + dx, y, pz + dz));
                    if (!s.isAir() && !RoadBuilder.vegetation(s)) {
                        break;
                    }

                    y--;
                }

                BlockState s = level.getBlockState(m);
                if (!RoadBuilder.natural(s) || !s.getFluidState().isEmpty() || Zones.protectedAt(px + dx, y, pz + dz)) {
                    return Integer.MIN_VALUE;
                }

                g = Math.min(g, y);
            }
        }

        return g;
    }

    private static void raise(ServerLevel level, GridData d, GridData.Pole p) {
        MutableBlockPos m = new MutableBlockPos();
        int arm = p.wide ? 3 : 2;
        int leg = p.wide ? 1 : 0;
        // место занято — сдвигаемся на пару блоков, но в пределах того же чанка
        int g = Integer.MIN_VALUE;
        for (int[] o : SHIFTS) {
            if (p.x + o[0] >> 4 == p.x >> 4 && p.z + o[1] >> 4 == p.z >> 4) {
                g = footing(level, p, p.x + o[0], p.z + o[1], leg);
                if (g != Integer.MIN_VALUE) {
                    p.x += o[0];
                    p.z += o[1];
                    break;
                }
            }
        }

        if (g == Integer.MIN_VALUE) {
            p.gone = true;
            return;
        }

        if (p.y - g < 6) {
            p.y = g + (p.wide ? 14 : 9);
        }

        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        BlockState post = Blocks.ANDESITE_WALL.defaultBlockState();
        for (int k = -arm; k <= arm; k++) {
            for (int y = p.y - 1; y <= p.y + 2; y++) {
                clear(level, m.set(p.x + (p.alongX ? k : 0), y, p.z + (p.alongX ? 0 : k)));
            }
        }

        if (p.wide) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int y = p.y - 2; y > g - 1; y--) {
                        boolean corner = dx != 0 && dz != 0;
                        boolean core = dx == 0 && dz == 0;
                        boolean low = y < p.y - 6;
                        boolean ring = low && Math.floorMod(p.y - 6 - y, 4) == 0 || y == p.y - 6;
                        if (y <= g) {
                            level.setBlock(m.set(p.x + dx, y, p.z + dz), Blocks.POLISHED_ANDESITE.defaultBlockState(), FLAGS);
                        } else if (low ? corner || ring && !core : core || ring) {
                            level.setBlock(m.set(p.x + dx, y, p.z + dz), bars, FLAGS);
                        } else {
                            clear(level, m.set(p.x + dx, y, p.z + dz));
                        }
                    }
                }
            }
        } else {
            for (int y = p.y - 2; y > g; y--) {
                level.setBlock(m.set(p.x, y, p.z), post, FLAGS);
            }

            level.setBlock(m.set(p.x, g, p.z), Blocks.POLISHED_ANDESITE.defaultBlockState(), FLAGS);
        }

        BlockState beam = p.wide ? bars : Blocks.DARK_OAK_FENCE.defaultBlockState();
        for (int k = -arm; k <= arm; k++) {
            level.setBlock(m.set(p.x + (p.alongX ? k : 0), p.y - 1, p.z + (p.alongX ? 0 : k)), beam, FLAGS);
        }

        for (int k : new int[]{-arm, 0, arm}) {
            BlockState s = ModBlocks.PYLON.defaultBlockState()
                .setValue(PylonBlock.AXIS, p.alongX ? Axis.X : Axis.Z)
                .setValue(PylonBlock.MAIN, k == 0)
                .setValue(PylonBlock.WIDE, p.wide);
            level.setBlock(m.set(p.x + (p.alongX ? k : 0), p.y, p.z + (p.alongX ? 0 : k)), s, FLAGS);
        }

        // решётки и перекладины смыкаются с соседями
        for (int y = g; y <= p.y; y++) {
            for (int dx = -arm; dx <= arm; dx++) {
                for (int dz = -arm; dz <= arm; dz++) {
                    BlockState s = level.getBlockState(m.set(p.x + dx, y, p.z + dz));
                    if (s.getBlock() instanceof CrossCollisionBlock) {
                        for (Direction dir : Direction.Plane.HORIZONTAL) {
                            BlockState o = level.getBlockState(m.set(p.x + dx + dir.getStepX(), y, p.z + dz + dir.getStepZ()));
                            var prop = switch (dir) {
                                case NORTH -> BlockStateProperties.NORTH;
                                case EAST -> BlockStateProperties.EAST;
                                case SOUTH -> BlockStateProperties.SOUTH;
                                default -> BlockStateProperties.WEST;
                            };
                            s = s.setValue(prop, o.getBlock() == s.getBlock());
                        }

                        level.setBlock(m.set(p.x + dx, y, p.z + dz), s, FLAGS);
                    }
                }
            }
        }

        p.built = true;
    }

    private static void clear(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (!s.isAir() && RoadBuilder.vegetation(s)) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
        }
    }

    /** Коробка станции (для планировщиков дорог, метро и домов) или null. */
    public static int[] box(MinecraftServer server) {
        GridData d = GridData.get(server);
        return d.station ? new int[]{d.x - 1, d.z - 1, d.x + d.sizeX(), d.z + d.sizeZ()} : null;
    }

    public static List<int[]> targets(MinecraftServer server) {
        GridData d = GridData.get(server);
        List<int[]> out = new ArrayList<>();
        if (ready(server)) {
            for (int[] q : PowerStation.TARGETS) {
                out.add(new int[]{d.wx(q[0], q[2]), d.y + q[1], d.wz(q[0], q[2])});
            }
        }

        return out;
    }
}

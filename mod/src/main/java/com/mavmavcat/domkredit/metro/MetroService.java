package com.mavmavcat.domkredit.metro;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.ChunkReady;
import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.net.MetroPayload;
import com.mavmavcat.domkredit.net.MetroTimePayload;
import com.mavmavcat.domkredit.net.MetroWalkPayload;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadConfig;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadPlaces;
import com.mavmavcat.domkredit.road.RoadService;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class MetroService {
    /** Проход через турникет, кредо. */
    public static final int FARE = 4;
    private static TicketType ticket;
    private static TicketType ahead;
    private static final int AHEAD = 288;
    private static MetroLine line;
    private static byte[] encoded;
    private static Long2ObjectOpenHashMap<MetroService.Work> index;
    private static LongArrayList order;
    private static int orderPos;
    private static final LongArrayFIFOQueue QUEUE = new LongArrayFIFOQueue();
    private static final LongOpenHashSet QUEUED = new LongOpenHashSet();
    private static final LongOpenHashSet LOADING = new LongOpenHashSet();
    private static CompletableFuture<MetroPlanner> planning;
    private static String log = "";
    private static final Map<Integer, MetroCarEntity> CARS = new HashMap<>();
    private static final Map<BlockPos, Integer> GATES = new HashMap<>();
    private static final Map<BlockPos, Long> CLOSE_AT = new HashMap<>();
    private static final Map<BlockPos, String> BOARDS = new HashMap<>();
    private static final Map<Integer, int[]> TRAINS = new HashMap<>();
    private static final Map<Integer, MetroStandEntity> STANDS = new HashMap<>();
    private static final Map<Integer, Long> HORN = new HashMap<>();
    private static int sentVersion = -1;
    private static final Long2ObjectOpenHashMap<int[]> GUARD = new Long2ObjectOpenHashMap<>();
    private static final int[] NONE = new int[0];
    private static final int NEAR = 10;
    private static final int REPAIR = 1;
    private static int builtCache = -1;
    private static int builtCacheSize = -1;

    private MetroService() {
    }

    public static void init() {
        ticket = Registry.register(BuiltInRegistries.TICKET_TYPE, DomKredit.id("metro_build"), new TicketType(0L, 2));
        ahead = Registry.register(BuiltInRegistries.TICKET_TYPE, DomKredit.id("metro_ahead"), new TicketType(60L, 2));
    }

    /** Бюджет стройки метро за тик (оригинал 12 мс, на телефоне меньше). */
    private static final long BUILD_BUDGET_NS = com.mavmavcat.domkredit.mobile.MobileConfig.get()
        .budgetNs(12000000L, com.mavmavcat.domkredit.mobile.MobileConfig.get().metroBudgetMs);

    public static boolean enabled() {
        return RoadConfig.get().enabled && RoadConfig.get().metro;
    }

    public static MetroLine line() {
        return line;
    }

    public static int key(int track, int train, int car) {
        return track * 100000 + train * 10 + car;
    }

    public static void onStart(MinecraftServer server) {
        reset();
        if (enabled()) {
            MetroNet net = MetroNet.get(server);
            ServerLevel level = server.overworld();

            for (long k : net.loading) {
                level.getChunkSource().removeTicketWithRadius(ticket, new ChunkPos(k), 1);
            }

            net.loading.clear();
            if (net.planned && net.line.length > 0) {
                try {
                    setLine(MetroLine.decode(net.line), net.line);
                } catch (RuntimeException e) {
                    DomKredit.LOGGER.error("Метро: не удалось прочитать линию", e);
                    net.planned = false;
                }
            }
        }
    }

    public static void onStop(MinecraftServer server) {
        reset();
    }

    private static void reset() {
        clock = Double.NaN;
        line = null;
        encoded = null;
        index = null;
        order = null;
        orderPos = 0;
        QUEUE.clear();
        QUEUED.clear();
        LOADING.clear();
        planning = null;
        log = "";
        CARS.clear();
        GATES.clear();
        CLOSE_AT.clear();
        BOARDS.clear();
        TRAINS.clear();
        STANDS.clear();
        TrainBoarding.reset();
        HORN.clear();
        sentVersion = -1;
    }

    private static void setLine(MetroLine l, byte[] bytes) {
        line = l;
        encoded = bytes;
        synchronized (GUARD) {
            GUARD.clear();
        }
        reindex();
    }

    public static boolean guarded(int x, int y, int z) {
        MetroLine l = line;
        Long2ObjectOpenHashMap<MetroService.Work> idx = index;
        if (l != null && idx != null) {
            MetroService.Work w = idx.get(ChunkPos.asLong(x >> 4, z >> 4));
            if (w == null) {
                return false;
            }

            long key = (long)x << 32 | z & 4294967295L;
            // Кэш общий для игрового потока и фонового проектирования электрички.
            int[] r;
            synchronized (GUARD) {
                r = GUARD.get(key);
            }
            if (r == null) {
                r = ranges(l, w, x, z);
                synchronized (GUARD) {
                    GUARD.put(key, r);
                }
            }

            for (int i = 0; i < r.length; i += 2) {
                if (y >= r[i] && y <= r[i + 1]) {
                    return true;
                }
            }

            return false;
        } else {
            return false;
        }
    }

    /** Для проверки: что именно метро бережёт в этой клетке. */
    public static String debugGuard(int x, int z) {
        MetroService.Work w = line == null || index == null ? null : index.get(ChunkPos.asLong(x >> 4, z >> 4));
        if (w == null) {
            return "метро здесь нет";
        }

        StringBuilder b = new StringBuilder("метро y ").append(java.util.Arrays.toString(ranges(line, w, x, z)));
        for (int si : w.stations) {
            MetroLine.Station st = line.stations[si];
            b.append(String.format(java.util.Locale.ROOT, "; «%s» вдоль %.0f к выходу %d пол %d подъём %d", st.name, st.u(x + 0.5, z + 0.5), st.mirror((int)Math.floor(st.v(x + 0.5, z + 0.5))), st.y0, st.rise));
        }

        return b.toString();
    }

    private static int[] ranges(MetroLine l, MetroService.Work w, int x, int z) {
        IntArrayList out = new IntArrayList();
        double px = x + 0.5;
        double pz = z + 0.5;

        for (int si : w.stations) {
            MetroLine.Station st = l.stations[si];
            int j = (int)Math.floor(st.u(px, pz));
            int io = st.mirror((int)Math.floor(st.v(px, pz)));
            int r = st.rise;
            int t = 13 + r;
            int hall = 33;
            if (j >= -hall - 2 && j <= hall + 1 && io >= -11 && io <= 10) {
                out.add(st.y0 - 2);
                out.add(st.y0 + 12);
            }

            if (io >= 8 && io <= 14 && j >= -3 && j <= 3) {
                out.add(st.y0 - 2);
                out.add(st.y0 + 12);
            }

            // Лестница поднимается по блоку за шаг: бережём её саму, а не весь столб до неба над ней — иначе дорога,
            // под которой проходит нижняя, глубокая часть лестницы, обрывалась на семь блоков.
            if (io >= 13 && io <= t && j >= -3 && j <= 3) {
                out.add(st.y0 - 2);
                out.add(st.y0 + 11 + io - 13);
            }

            if (io >= t - 5 && io <= t + 7 && j >= -4 && j <= 4) {
                out.add(st.y0 + r - 3);
                out.add(st.y0 + 17 + r);
            }

            if (io >= t + 6 && io <= t + 11 && j >= -3 && j <= 3) {
                out.add(st.y0 + 4 + r);
                out.add(st.y0 + 11 + r);
            }
        }

        double best = 56.25;
        int bestK = -1;

        for (int k : w.samples) {
            double dx = l.cx[k] - px;
            double dz = l.cz[k] - pz;
            double d = dx * dx + dz * dz;
            if (d < best) {
                best = d;
                bestK = k;
            }
        }

        if (bestK >= 0) {
            int base = (int)Math.floor(l.cy[bestK] - 0.3);
            out.add(base - 2);
            out.add(base + 8);
        }

        return out.isEmpty() ? NONE : out.toIntArray();
    }

    private static void nearPlayers(MinecraftServer server, MetroNet net, ServerLevel level) {
        if (server.getTickCount() % 20 == 9 && index != null) {
            int near = Math.max(10, Math.min(16, server.getPlayerList().getViewDistance()));

            for (ServerPlayer p : level.players()) {
                int pcx = p.blockPosition().getX() >> 4;
                int pcz = p.blockPosition().getZ() >> 4;

                for (int r = 0; r <= near; r++) {
                    for (int dx = -r; dx <= r; dx++) {
                        for (int dz = -r; dz <= r; dz++) {
                            if (Math.max(Math.abs(dx), Math.abs(dz)) == r) {
                                long k = ChunkPos.asLong(pcx + dx, pcz + dz);
                                if (index.containsKey(k) && !net.built.contains(k) && !QUEUED.contains(k) && ChunkReady.ready(level, k)) {
                                    QUEUED.add(k);
                                    QUEUE.enqueueFirst(k);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public static int debugUnbuiltNear(MinecraftServer server, ServerPlayer p, int r) {
        if (index == null) {
            return -1;
        }

        MetroNet net = MetroNet.get(server);
        int n = 0;

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                long k = ChunkPos.asLong((p.blockPosition().getX() >> 4) + dx, (p.blockPosition().getZ() >> 4) + dz);
                if (index.containsKey(k) && !net.built.contains(k)) {
                    n++;
                }
            }
        }

        return n;
    }

    private static void startPlanning(MinecraftServer server, RoadNet roads) {
        List<MetroPlanner.Place> places = new ArrayList<>();
        List<int[]> boxes = new ArrayList<>(RoadService.houseBoxes(server));

        for (RoadNet.Node n : roads.nodes) {
            if (RoadNet.place(n.type) && n.type != 7) {
                places.add(new MetroPlanner.Place(n.id, n.type, n.name, n.x, n.z, n.fx, n.fz));
                int[] b = RoadPlaces.bounds(roads, n);
                if (b != null) {
                    boxes.add(b);
                }

                if (n.type == 1) {
                    boxes.add(new int[]{n.fx - 40, n.fz - 40, n.fx + 40, n.fz + 40});
                }
            }
        }

        // Деревни и постройки мира: вход в метро не ставим ближе 36 блоков (8 + 28) — чтобы и павильон,
        // и площадка у двери, и ступени до земли (до 24 шагов) не упёрлись в чужие дома.
        for (int[] z : roads.zones) {
            boxes.add(new int[]{z[0] - 28, z[1] - 28, z[2] + 28, z[3] + 28});
        }

        List<MetroPlanner.Road> rs = new ArrayList<>();

        for (RoadNet.Edge e : roads.edges) {
            float[] tops = new float[e.xs.length];
            for (int i = 0; i < tops.length; i++) {
                tops[i] = (float)e.top(i);
            }

            rs.add(new MetroPlanner.Road((float[])e.xs.clone(), (float[])e.zs.clone(), tops, e.width()));
        }

        planning = MetroPlanner.start(server.overworld(), places, rs, boxes);
    }

    private static void applyPlan(MinecraftServer server) {
        MetroPlanner p;
        try {
            p = planning.join();
        } catch (RuntimeException e) {
            p = null;
        }

        planning = null;
        MetroNet net = MetroNet.get(server);
        net.planned = true;
        net.version++;
        if (p != null && p.result() != null) {
            byte[] bytes = p.result().encode();
            net.line = bytes;
            net.failure = "";
            setLine(MetroLine.decode(bytes), bytes);
            log = p.log.toString();
            DomKredit.LOGGER.info("Метро спланировано: {}", log);
        } else {
            net.failure = p == null ? "ошибка планирования" : p.failure();
            net.line = new byte[0];
            log = "метро не спланировано: " + net.failure;
            DomKredit.LOGGER.warn("Метро: {}", log);
        }

        net.built.clear();
        net.stations = 2;
        net.setDirty();
    }

    private static void reindex() {
        Long2ObjectOpenHashMap<MetroService.Work> idx = new Long2ObjectOpenHashMap<>();
        LongArrayList ord = new LongArrayList();
        LongOpenHashSet seen = new LongOpenHashSet();
        int si = 0;

        for (int k = 0; k < line.n; k++) {
            while (si < line.stations.length && line.stations[si].at <= k) {
                addStation(idx, ord, seen, si);
                si++;
            }

            int r = 10;
            int c0x = (int)Math.floor((line.cx[k] - r) / 16.0);
            int c1x = (int)Math.floor((line.cx[k] + r) / 16.0);
            int c0z = (int)Math.floor((line.cz[k] - r) / 16.0);
            int c1z = (int)Math.floor((line.cz[k] + r) / 16.0);

            for (int cx = c0x; cx <= c1x; cx++) {
                for (int cz = c0z; cz <= c1z; cz++) {
                    long key = ChunkPos.asLong(cx, cz);
                    idx.computeIfAbsent(key, kk -> new MetroService.Work()).samples.add(k);
                    if (seen.add(key)) {
                        ord.add(key);
                    }
                }
            }
        }

        while (si < line.stations.length) {
            addStation(idx, ord, seen, si);
            si++;
        }

        index = idx;
        order = ord;
        orderPos = 0;
        GATES.clear();

        for (int i = 0; i < line.stations.length; i++) {
            for (BlockPos g : MetroBuilder.gates(line.stations[i])) {
                GATES.put(g, i);
            }
        }
    }

    private static void addStation(Long2ObjectOpenHashMap<MetroService.Work> idx, LongArrayList ord, LongOpenHashSet seen, int si) {
        MetroLine.Station st = line.stations[si];
        int t = 13 + st.rise;
        // Боковая часть — до конца ступеней выхода к земле (MetroBuilder.RAMP), иначе они обрываются на границе чанка.
        int[][] rects = new int[][]{{-37, 37, -12, 11}, {-6, 6, 8, t + 12 + MetroBuilder.RAMP}};

        for (int[] r : rects) {
            for (int j = r[0]; j <= r[1]; j++) {
                for (int io = r[2]; io <= r[3]; io++) {
                    int i = st.side > 0 ? io : -1 - io;
                    int x = st.bx(j, i);
                    int z = st.bz(j, i);
                    long key = ChunkPos.asLong(x >> 4, z >> 4);
                    MetroService.Work w = idx.computeIfAbsent(key, kk -> new MetroService.Work());
                    if (!w.stations.contains(si)) {
                        w.stations.add(si);
                    }

                    if (seen.add(key)) {
                        ord.add(key);
                    }
                }
            }
        }
    }

    /** Пересечения построенной линии (пусто — кольцо чистое). */
    public static List<String> debugProblems() {
        return line == null ? List.of() : MetroLayout.problems(line);
    }

    public static boolean open(MinecraftServer server) {
        return line != null && index != null && MetroNet.get(server).built.size() >= index.size() && countBuilt(server) >= index.size();
    }

    private static int countBuilt(MinecraftServer server) {
        MetroNet net = MetroNet.get(server);
        if (builtCacheSize != net.built.size()) {
            int n = 0;

            for (long k : index.keySet()) {
                if (net.built.contains(k)) {
                    n++;
                }
            }

            builtCache = n;
            builtCacheSize = net.built.size();
        }

        return builtCache;
    }

    public static int progress(MinecraftServer server) {
        return line != null && index != null && !index.isEmpty() ? (int)Math.floor(100.0 * countBuilt(server) / index.size()) : 0;
    }

    /** Стройка закончена — или её здесь не будет (выключено, места не нашлось). */
    public static boolean finished(MinecraftServer server) {
        MetroNet net = MetroNet.get(server);
        return !enabled() || net.planned && line == null && !net.failure.isEmpty() || progress(server) >= 100;
    }

    public static void onChunkLoad(ServerLevel level, LevelChunk chunk) {
        if (index != null && level == level.getServer().overworld()) {
            LongOpenHashSet built = MetroNet.get(level.getServer()).built;
            ChunkReady.loaded(chunk.getPos().toLong(), k -> index.containsKey(k) && !built.contains(k), QUEUED, QUEUE);
        }
    }

    // Часы метро (в тиках). Идут по реальному времени: если сервер телефона не успевает 20 тиков
    // в секунду, поезд не замедляется — расписание и км/ч на табло совпадают с тем, что видно.
    // Раньше после заминки часы «догоняли» реальное время рывками (до +3 тика за тик), и клиент видел
    // разгон поезда. Теперь часы — ровная линия реального времени; паузу (больше 2 с без тиков) не догоняем.
    private static double clock = Double.NaN;
    private static long clockNanos;
    // Разрыв больше 2 с (пауза меню, долгая заминка) часы не догоняют: расписание просто сдвигается. Иначе вагон с
    // пассажиром за один тик улетает на сотни блоков — в чанки, которые сервер ещё не загрузил, и там замирает.
    // Клиент при молчании сервера тоже притормаживает (SmoothClock), так что поезд у всех в одном месте.

    /** Текущее время метро на сервере (для поездов, табло, дверей). */
    public static double clock(long fallback) {
        return Double.isNaN(clock) ? fallback : clock;
    }

    private static void advanceClock(MinecraftServer server) {
        ServerLevel level = server.overworld();
        long nanos = System.nanoTime();
        if (Double.isNaN(clock)) {
            clock = level.getGameTime();
            clockNanos = nanos;
        } else {
            double real = (nanos - clockNanos) / 5.0E7;
            clockNanos = nanos;
            clock += real < 40.0 ? Math.max(0.0, real) : 1.0;
        }

        if (server.getTickCount() % 10 == 0 && !server.getPlayerList().getPlayers().isEmpty()) {
            MetroTimePayload pkt = new MetroTimePayload(clock, level.getGameTime());
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                ServerPlayNetworking.send(p, pkt);
            }
        }
    }

    public static void tick(MinecraftServer server) {
        if (enabled()) {
            advanceClock(server);
            if (planning != null && planning.isDone()) {
                applyPlan(server);
            }

            MetroNet net = MetroNet.get(server);
            if (!net.planned && planning == null) {
                RoadNet roads = RoadService.ready(server);
                if (roads != null && !roads.nodes.isEmpty() && roads.zoned) {
                    startPlanning(server, roads);
                }
            } else if (line != null) {
                if (net.stations < 2 && index != null) {
                    for (Entry<MetroService.Work> e : index.long2ObjectEntrySet()) {
                        if (!e.getValue().stations.isEmpty()) {
                            net.built.remove(e.getLongKey());
                        }
                    }

                    net.stations = 2;
                    net.setDirty();
                    orderPos = 0;
                    DomKredit.LOGGER.info("Метро: станции перестраиваются под длинные поезда");
                }

                if (net.repair < 1 && index != null && RailService.corridorReady()) {
                    int n = 0;

                    for (long k : index.keySet()) {
                        if (RailService.corridorChunk(k) && net.built.remove(k)) {
                            n++;
                        }
                    }

                    net.repair = 1;
                    net.setDirty();
                    orderPos = 0;
                    DomKredit.LOGGER.info("Метро: перестраиваю {} чанков на пересечении с электричкой", n);
                }

                if (sentVersion != net.version) {
                    sentVersion = net.version;

                    for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                        ServerPlayNetworking.send(p, new MetroPayload(encoded));
                    }
                }

                ServerLevel level = server.overworld();
                boolean open = open(server);
                if (!open) {
                    construct(server, net, level);
                }

                nearPlayers(server, net, level);
                buildQueued(server, net, level);
                long time = level.getGameTime();
                if (open && time % 4L == 0L) {
                    trains(server, level, time);
                }

                if (open) {
                    announce(server, level, time);
                }

                if (time % 20L == 3L) {
                    boards(server, level, time, open);
                }

                escalators(server, level, time);
                TrainBoarding.processStandRequests(server);
                if (open) {
                    TrainBoarding.walkIn(server, level, time, CARS.values());
                }

                if (open && time % 10L == 7L) {
                    preload(server, level, time);
                }

                if (open) {
                    clearTrack(server, level, time);
                }

                closeGates(level, time);
            }
        }
    }

    private static void preload(MinecraftServer server, ServerLevel level, long time) {
        LongOpenHashSet want = new LongOpenHashSet();
        Iterator var5 = server.getPlayerList().getPlayers().iterator();

        while (true) {
            int track;
            int train;
            while (true) {
                if (!var5.hasNext()) {
                    for (long k : want) {
                        level.getChunkSource().addTicketWithRadius(ahead, new ChunkPos(k), 1);
                    }

                    return;
                }

                ServerPlayer p = (ServerPlayer)var5.next();
                if (p.level() == level) {
                    if (p.getVehicle() instanceof MetroCarEntity c) {
                        track = c.track();
                        train = c.train();
                        break;
                    }

                    if (p.getVehicle() instanceof MetroStandEntity s) {
                        track = s.track();
                        train = s.train();
                        break;
                    }
                }
            }

            if (track >= 0 && track <= 1 && train < line.tracks[track].trains) {
                double head = line.state(track, train, clock(time)).head();

                for (int d = 0; d <= 288; d += 8) {
                    double[] q = line.at(track, head + d);
                    want.add(ChunkPos.asLong((int)Math.floor(q[0]) >> 4, (int)Math.floor(q[2]) >> 4));
                }
            }
        }
    }

    private static void construct(MinecraftServer server, MetroNet net, ServerLevel level) {
        LongArrayList done = new LongArrayList();

        for (long k : LOADING) {
            if (net.built.contains(k)) {
                done.add(k);
            }
        }

        for (long k : done) {
            LOADING.remove(k);
            net.loading.remove(k);
            level.getChunkSource().removeTicketWithRadius(ticket, new ChunkPos(k), 1);
        }

        if (done.size() > 0) {
            net.setDirty();
        }

        while (LOADING.size() < 4 && orderPos < order.size()) {
            long k = order.getLong(orderPos++);
            if (!net.built.contains(k)) {
                if (ChunkReady.ready(level, k)) {
                    if (QUEUED.add(k)) {
                        QUEUE.enqueue(k);
                    }
                } else {
                    LOADING.add(k);
                    net.loading.add(k);
                    level.getChunkSource().addTicketWithRadius(ticket, new ChunkPos(k), 1);
                }
            }
        }

        for (long k : LOADING) {
            if (!QUEUED.contains(k) && ChunkReady.ready(level, k)) {
                QUEUED.add(k);
                QUEUE.enqueue(k);
            }
        }

        if (orderPos >= order.size() && LOADING.isEmpty() && QUEUE.isEmpty()) {
            orderPos = 0;
        }

        if (server.getTickCount() % 100 == 51) {
            for (long k : index.keySet()) {
                if (!net.built.contains(k) && !QUEUED.contains(k) && ChunkReady.ready(level, k)) {
                    QUEUED.add(k);
                    QUEUE.enqueue(k);
                }
            }
        }
    }

    /** Строит чанк метро и осушает уже готовых соседей: торцы их тоннелей теперь закрыты. */
    private static void raise(ServerLevel level, MetroNet net, long k, MetroService.Work w, List<int[]> houses) {
        int cx = ChunkPos.getX(k);
        int cz = ChunkPos.getZ(k);
        BuildCleanup.run(level, cx, cz, () -> {
            MetroBuilder.build(level, line, cx, cz, w.samples.toIntArray(), w.stations.toIntArray(), houses);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    long q = ChunkPos.asLong(cx + dx, cz + dz);
                    MetroService.Work n = q == k ? null : index.get(q);
                    if (n != null && net.built.contains(q) && ChunkReady.has(level, cx + dx, cz + dz)) {
                        MetroBuilder.dry(level, line, cx + dx, cz + dz, n.samples.toIntArray(), n.stations.toIntArray());
                    }
                }
            }
        });
    }

    private static void buildQueued(MinecraftServer server, MetroNet net, ServerLevel level) {
        long start = System.nanoTime();
        int done = 0;
        List<int[]> houses = null;

        while (!QUEUE.isEmpty() && done < 3 && System.nanoTime() - start < BUILD_BUDGET_NS) {
            long k = QUEUE.dequeueLong();
            QUEUED.remove(k);
            if (!net.built.contains(k)) {
                int cx = ChunkPos.getX(k);
                int cz = ChunkPos.getZ(k);
                if (ChunkReady.ready(level, k)) {
                    MetroService.Work w = index.get(k);
                    if (w != null) {
                        if (houses == null) {
                            houses = RoadService.houseBoxes(server);
                        }

                        try {
                            List<int[]> hs = houses;
                            raise(level, net, k, w, hs);
                        } catch (RuntimeException e) {
                            DomKredit.LOGGER.error("Метро: ошибка постройки чанка {} {}", cx, cz, e);
                        }
                    }

                    net.built.add(k);
                    net.setDirty();
                    done++;
                }
            }
        }
    }

    private static void trains(MinecraftServer server, ServerLevel level, long time) {
        STANDS.values().removeIf(Entity::isRemoved);
        List<ServerPlayer> players = new ArrayList<>();

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() == level && !p.isSpectator()) {
                players.add(p);
            }
        }

        for (int d = 0; d < 2; d++) {
            for (int j = 0; j < line.tracks[d].trains; j++) {
                MetroLine.State s = line.state(d, j, clock(time));

                for (int c = 0; c < 5; c++) {
                    MetroLine.Pose pose = line.poseAt(d, MetroLine.carCenter(s.head(), c));
                    int key = key(d, j, c);
                    MetroCarEntity e = CARS.get(key);
                    if (e != null && e.isRemoved()) {
                        CARS.remove(key);
                        e = null;
                    }

                    boolean want = false;

                    for (ServerPlayer p : players) {
                        double dx = p.getX() - pose.x();
                        double dz = p.getZ() - pose.z();
                        if (dx * dx + dz * dz < 16384.0 && Math.abs(p.getY() - pose.y()) < 64.0) {
                            want = true;
                            break;
                        }
                    }

                    BlockPos at = BlockPos.containing(pose.x(), pose.y() + 1.0, pose.z());
                    want = want && level.isPositionEntityTicking(at);
                    if (want && e == null) {
                        MetroCarEntity car = ModEntities.METRO_CAR.create(level, EntitySpawnReason.TRIGGERED);
                        if (car != null) {
                            car.setup(d, j, c);
                            car.snapTo(pose.x(), pose.y(), pose.z(), pose.yaw(), pose.pitch());
                            level.addFreshEntity(car);
                            CARS.put(key, car);
                        }
                    } else if (!want && e != null && !e.isVehicle()) {
                        e.discard();
                        CARS.remove(key);
                    }
                }
            }
        }
    }

    static boolean claim(MetroCarEntity car) {
        int key = car.key();
        MetroCarEntity other = CARS.get(key);
        if (other == car) {
            return true;
        }

        if (other == null || other.isRemoved()) {
            CARS.put(key, car);
            return true;
        }

        if (car.isVehicle() && !other.isVehicle()) {
            other.discard();
            CARS.put(key, car);
            return true;
        }

        if (car.isVehicle()) {
            return true;
        }

        car.discard();
        return false;
    }

    private static void announce(MinecraftServer server, ServerLevel level, long time) {
        for (int d = 0; d < 2; d++) {
            for (int j = 0; j < line.tracks[d].trains; j++) {
                int key = d * 1000 + j;
                MetroLine.State s = line.state(d, j, clock(time));
                int[] mem = TRAINS.computeIfAbsent(key, k -> new int[]{s.station(), 0, s.doors() > 0.0 ? 1 : 0});
                List<ServerPlayer> riders = new ArrayList<>();
                List<MetroCarEntity> cars = new ArrayList<>();

                for (int c = 0; c < 5; c++) {
                    MetroCarEntity e = CARS.get(key(d, j, c));
                    if (e != null && !e.isRemoved()) {
                        cars.add(e);

                        for (Entity p : e.getPassengers()) {
                            if (p instanceof ServerPlayer sp) {
                                riders.add(sp);
                            }
                        }
                    }

                    for (MetroStandEntity st : STANDS.values()) {
                        if (!st.isRemoved() && st.track() == d && st.train() == j && st.car() == c && st.getFirstPassenger() instanceof ServerPlayer sp) {
                            riders.add(sp);
                        }
                    }
                }

                if (s.station() != mem[0]) {
                    if (s.station() >= 0) {
                        String name = line.stations[s.station()].name;

                        for (ServerPlayer p : riders) {
                            ModChat.send(p, metro("Станция «" + name + "».").withStyle(ChatFormatting.WHITE));
                            ding(p, SoundEvents.NOTE_BLOCK_CHIME, 0.7F, 1.2F);
                        }
                    }

                    mem[0] = s.station();
                    mem[1] = 0;
                }

                boolean doors = s.doors() > 0.0;
                if (doors != (mem[2] == 1)) {
                    mem[2] = doors ? 1 : 0;

                    for (MetroCarEntity e : cars) {
                        level.playSound(
                            null,
                            e.getX(),
                            e.getY() + 1.5,
                            e.getZ(),
                            doors ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE,
                            SoundSource.BLOCKS,
                            0.8F,
                            doors ? 1.3F : 1.1F
                        );
                    }
                }

                if (s.station() >= 0 && mem[1] == 0 && s.until() < 6.0) {
                    mem[1] = 1;
                    String next = line.stations[line.nextStation(d, s.station())].name;

                    for (ServerPlayer p : riders) {
                        ModChat.send(p, metro("Осторожно, двери закрываются! Следующая станция — «" + next + "».").withStyle(ChatFormatting.GRAY));
                        ding(p, SoundEvents.NOTE_BLOCK_BELL, 0.5F, 0.9F);
                    }
                }
            }
        }
    }

    private static void clearTrack(MinecraftServer server, ServerLevel level, long time) {
        if (!CARS.isEmpty()) {
            List<ServerPlayer> walkers = new ArrayList<>();

            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.level() == level && !p.isSpectator() && !(p.getVehicle() instanceof MetroCarEntity) && !(p.getVehicle() instanceof MetroStandEntity)) {
                    walkers.add(p);
                }
            }

            if (!walkers.isEmpty()) {
                for (MetroCarEntity car : CARS.values()) {
                    if (!car.isRemoved()) {
                        double yaw = Math.toRadians(car.getYRot());
                        double fx = -Math.sin(yaw);
                        double fz = Math.cos(yaw);

                        for (ServerPlayer p : walkers) {
                            double dx = p.getX() - car.getX();
                            double dz = p.getZ() - car.getZ();
                            double dy = p.getY() - car.getY();
                            if (!(dx * dx + dz * dz > 5625.0) && !(dy < -1.0) && !(dy > 4.0)) {
                                double along = dx * fx + dz * fz;
                                double lat = dx * -fz + dz * fx;
                                if (Math.abs(along) < 6.4 && Math.abs(lat) < 1.75 && !car.doorsOpen()) {
                                    double side = lat >= 0.0 ? 1.0 : -1.0;
                                    p.setDeltaMovement(-fz * side * 0.55, 0.25, fx * side * 0.55);
                                    p.hurtMarked = true;
                                }

                                if (car.car() == 0 && Math.abs(lat) < 2.2 && along > 6.0 && along < 70.0) {
                                    int tk = car.track() * 1000 + car.train();
                                    MetroLine.State st = line.state(car.track(), car.train(), clock(time));
                                    Long last = HORN.get(tk);
                                    if (st.speed() > 2.0 && (last == null || time - last > 120L)) {
                                        HORN.put(tk, time);
                                        level.playSound(
                                            null,
                                            car.getX() + fx * 6.0,
                                            car.getY() + 2.0,
                                            car.getZ() + fz * 6.0,
                                            SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(),
                                            SoundSource.NEUTRAL,
                                            3.0F,
                                            0.75F
                                        );
                                        level.playSound(
                                            null,
                                            car.getX() + fx * 6.0,
                                            car.getY() + 2.0,
                                            car.getZ() + fz * 6.0,
                                            SoundEvents.NOTE_BLOCK_BASS.value(),
                                            SoundSource.NEUTRAL,
                                            3.0F,
                                            0.6F
                                        );
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static void ding(ServerPlayer p, Holder<SoundEvent> sound, float volume, float pitch) {
        p.connection.send(new ClientboundSoundPacket(sound, SoundSource.NEUTRAL, p.getX(), p.getEyeY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
    }

    public static MutableComponent metro(String text) {
        return Component.literal("[Метро] ").withStyle(ChatFormatting.RED).append(Component.literal(text).withStyle(ChatFormatting.WHITE));
    }

    public static String debugWalkIn(ServerPlayer p) {
        return TrainBoarding.debugWalkIn(p, CARS.values());
    }

    static void registerStand(MetroStandEntity st) {
        STANDS.putIfAbsent(st.getId(), st);
    }

    public static void walkTo(ServerPlayer p, MetroWalkPayload w) {
        TrainBoarding.walkTo(p, w);
    }

    public static void requestStand(ServerPlayer p) {
        TrainBoarding.requestStand(p);
    }

    public static void exitBlocked(ServerPlayer p) {
        TrainBoarding.exitBlocked(p);
    }

    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        MetroLine l = level.isClientSide() ? MetroCarEntity.clientLine.get() : line;
        if (l == null) {
            return InteractionResult.PASS;
        }

        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof FenceGateBlock)) {
            return InteractionResult.PASS;
        }

        Integer si = level.isClientSide() ? clientGate(l, pos) : GATES.get(pos);
        if (si == null) {
            return InteractionResult.PASS;
        }

        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer p) {
            MinecraftServer server = p.level().getServer();
            if (!open(server)) {
                p.displayClientMessage(
                    Component.literal("Метро ещё строится: " + progress(server) + "%. Скоро откроемся!").withStyle(ChatFormatting.YELLOW), true
                );
                return InteractionResult.SUCCESS;
            }

            if (state.getValue(FenceGateBlock.OPEN)) {
                return InteractionResult.SUCCESS;
            }

            MetroLine.Station st = l.stations[si];
            double out = st.side * st.v(p.getX(), p.getZ());
            if (out > 11.5) {
                boolean gift = com.mavmavcat.domkredit.law.President.freeRide();
                String lack = gift ? null : com.mavmavcat.domkredit.bank.Wallet.pay(p, FARE, "метро");
                if (lack != null) {
                    p.displayClientMessage(Component.literal("Проезд — " + FARE + " ₭. " + lack).withStyle(ChatFormatting.RED), true);
                    level.playSound(null, pos, SoundEvents.VILLAGER_NO, SoundSource.BLOCKS, 0.6F, 1.0F);
                    return InteractionResult.SUCCESS;
                }

                p.displayClientMessage(Component.literal(gift ? "Проезд за счёт казны. Приятной поездки!" : "Проход оплачен картой: " + FARE + " ₭. Приятной поездки!").withStyle(ChatFormatting.GREEN), true);
                level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.6F, 1.6F);
            }

            level.setBlock(pos, state.setValue(FenceGateBlock.OPEN, true), 3);
            level.playSound(null, pos, SoundEvents.FENCE_GATE_OPEN, SoundSource.BLOCKS, 0.8F, 1.2F);
            CLOSE_AT.put(pos.immutable(), level.getGameTime() + 50L);
            return InteractionResult.SUCCESS;
        } else {
            return InteractionResult.SUCCESS;
        }
    }

    private static Integer clientGate(MetroLine l, BlockPos pos) {
        for (int i = 0; i < l.stations.length; i++) {
            for (BlockPos g : MetroBuilder.gates(l.stations[i])) {
                if (g.equals(pos)) {
                    return i;
                }
            }
        }

        return null;
    }

    private static void closeGates(ServerLevel level, long time) {
        if (!CLOSE_AT.isEmpty()) {
            Iterator<java.util.Map.Entry<BlockPos, Long>> it = CLOSE_AT.entrySet().iterator();

            while (it.hasNext()) {
                java.util.Map.Entry<BlockPos, Long> e = it.next();
                if (time >= e.getValue()) {
                    it.remove();
                    BlockPos pos = e.getKey();
                    if (level.isLoaded(pos)) {
                        BlockState s = level.getBlockState(pos);
                        if (s.getBlock() instanceof FenceGateBlock && s.getValue(FenceGateBlock.OPEN)) {
                            level.setBlock(pos, s.setValue(FenceGateBlock.OPEN, false), 3);
                            level.playSound(null, pos, SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS, 0.8F, 1.2F);
                        }
                    }
                }
            }
        }
    }

    private static void escalators(MinecraftServer server, ServerLevel level, long time) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() == level && !p.isPassenger() && !p.isSpectator() && !p.getAbilities().flying && !p.isShiftKeyDown()) {
                for (MetroLine.Station st : line.stations) {
                    double dx = p.getX() - st.px;
                    double dz = p.getZ() - st.pz;
                    if (!(dx * dx + dz * dz > 14400.0)) {
                        int j = (int)Math.floor(st.u(p.getX(), p.getZ()));
                        int io = st.mirror((int)Math.floor(st.v(p.getX(), p.getZ())));
                        if ((j == 1 || j == -1) && io >= 14 && io <= 13 + st.rise) {
                            double walk = st.y0 + 6 + (io - 13);
                            if (!(Math.abs(p.getY() - walk) > 1.6)) {
                                int dir = j == 1 ? 1 : -1;
                                double ox = -st.dz * st.side;
                                double oz = st.dx * st.side;
                                Vec3 m = p.getDeltaMovement();
                                double along = m.x * ox + m.z * oz;
                                double px = m.x - along * ox;
                                double pz = m.z - along * oz;
                                double v = 0.25 * dir;
                                p.setDeltaMovement(px * 0.5 + ox * v, m.y, pz * 0.5 + oz * v);
                                p.hurtMarked = true;
                                if (time % 60L == 0L) {
                                    p.displayClientMessage(
                                        Component.literal(dir > 0 ? "Эскалатор ↑ наверх (Shift — стоять)" : "Эскалатор ↓ вниз (Shift — стоять)")
                                            .withStyle(ChatFormatting.GRAY),
                                        true
                                    );
                                }
                                break;
                            }
                        }
                    }
                }
            }
        }
    }

    private static void boards(MinecraftServer server, ServerLevel level, long time, boolean open) {
        for (int si = 0; si < line.stations.length; si++) {
            MetroLine.Station st = line.stations[si];
            boolean near = false;

            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.level() == level && p.distanceToSqr(st.px, st.y0, st.pz) < 9216.0) {
                    near = true;
                    break;
                }
            }

            if (near) {
                prices(level, si, st);
                for (int d = 0; d < 2; d++) {
                    BlockPos pos = MetroBuilder.boardPos(st, d);
                    if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
                        String next = line.stations[line.nextStation(d, si)].name;
                        String l2;
                        String l3;
                        if (!open) {
                            l2 = "Строится";
                            l3 = progress(server) + "%";
                        } else {
                            // отсчёт до поезда рисует клиент по своим плавным часам (MetroClient.boards):
                            // с сервера он приходил раз в секунду с задержкой, и секунды на табло прыгали
                            l2 = "";
                            l3 = "";
                        }

                        String text = next + "|" + l2 + "|" + l3;
                        if (!text.equals(BOARDS.get(pos))) {
                            BOARDS.put(pos.immutable(), text);
                            SignText t = new SignText()
                                .setColor(DyeColor.WHITE)
                                .setHasGlowingText(true)
                                .setMessage(0, Component.literal("→ " + next).withStyle(ChatFormatting.YELLOW))
                                .setMessage(1, Component.literal(l2))
                                .setMessage(2, Component.literal(l3).withStyle(ChatFormatting.AQUA))
                                .setMessage(3, Component.literal("М").withStyle(ChatFormatting.RED));
                            sign.setText(t, true);
                            sign.setChanged();
                            level.sendBlockUpdated(pos, sign.getBlockState(), sign.getBlockState(), 2);
                        }
                    }
                }
            }
        }
    }

    /** Станции, где вывески уже проверены: в мирах до 1.27 на них осталась цена в меди. */
    private static final java.util.Set<Integer> PRICED = new java.util.HashSet<>();

    private static void prices(ServerLevel level, int si, MetroLine.Station st) {
        if (PRICED.contains(si)) {
            return;
        }

        List<BlockPos> old = new ArrayList<>();
        for (int cx = (int)st.px - 72 >> 4; cx <= (int)st.px + 72 >> 4; cx++) {
            for (int cz = (int)st.pz - 72 >> 4; cz <= (int)st.pz + 72 >> 4; cz++) {
                LevelChunk c = level.getChunkSource().getChunkNow(cx, cz);
                if (c == null) {
                    return;
                }

                c.getBlockEntities().forEach((pos, be) -> {
                    if (be instanceof SignBlockEntity sign) {
                        for (int i = 0; i < 4; i++) {
                            if (sign.getFrontText().getMessage(i, false).getString().contains("медн")) {
                                old.add(pos.immutable());
                                break;
                            }
                        }
                    }
                });
            }
        }

        old.forEach(pos -> MetroBuilder.writeSign(level, line, pos));
        PRICED.add(si);
    }

    public static String clock(double seconds) {
        int s = (int)Math.ceil(seconds);
        return s / 60 + ":" + String.format("%02d", s % 60);
    }

    public static boolean inMetro(ServerPlayer p) {
        if (line == null || p.level() != p.level().getServer().overworld()) {
            return false;
        } else {
            return p.getVehicle() instanceof MetroCarEntity ? true : inMetroAt(p.getX(), p.getY(), p.getZ(), 0.0);
        }
    }

    public static boolean inMetroAt(double x, double y, double z, double m) {
        MetroLine line = MetroService.line;
        if (line == null) {
            return false;
        }

        for (MetroLine.Station st : line.stations) {
            double u = st.u(x, z);
            double io = st.side * st.v(x, z);
            double h = y - st.y0;
            if (Math.abs(u) <= 34.0 + m && Math.abs(io) <= 10.0 + m && h >= -1.0 - m && h <= 11.0 + m
                || Math.abs(u) <= 3.0 + m && io >= 9.0 - m && io <= 14 + st.rise + m && h >= 4.0 - m && h <= 12 + st.rise + m) {
                return true;
            }
        }

        double r = 7.0 + m;

        for (int k = 0; k < line.n; k += 2) {
            double dx = line.cx[k] - x;
            double dz = line.cz[k] - z;
            if (dx * dx + dz * dz < r * r && Math.abs(y - line.cy[k] - 2.0) < 6.0 + m) {
                return true;
            }
        }

        return false;
    }

    public static void onJoin(ServerPlayer p) {
        if (encoded != null && enabled()) {
            ServerPlayNetworking.send(p, new MetroPayload(encoded));
        }

        if (!Double.isNaN(clock)) {
            ServerPlayNetworking.send(p, new MetroTimePayload(clock, p.level().getServer().overworld().getGameTime()));
        }
    }

    public static JsonObject json(ServerPlayer p) {
        JsonObject o = new JsonObject();
        MinecraftServer server = p.level().getServer();
        MetroNet net = MetroNet.get(server);
        String state;
        if (!enabled()) {
            state = "off";
        } else if (!net.planned) {
            state = "planning";
        } else if (line == null) {
            state = "fail";
            o.addProperty("why", net.failure);
        } else {
            state = open(server) ? "open" : "building";
        }

        o.addProperty("state", state);
        o.addProperty("progress", progress(server));
        o.addProperty("fare", 4);
        if (line != null) {
            JsonArray st = new JsonArray();

            for (MetroLine.Station s : line.stations) {
                JsonObject j = new JsonObject();
                j.addProperty("name", s.name);
                int t = 13 + s.rise;
                int i = s.side > 0 ? t + 2 : -1 - (t + 2);
                j.addProperty("x", s.bx(0, i));
                j.addProperty("y", s.ground());
                j.addProperty("z", s.bz(0, i));
                st.add(j);
            }

            o.add("stations", st);
        }

        return o;
    }

    public static String debugInfo(MinecraftServer server) {
        MetroNet net = MetroNet.get(server);
        return "planned="
            + net.planned
            + (net.failure.isEmpty() ? "" : " (" + net.failure + ")")
            + ", построено "
            + progress(server)
            + "% ("
            + (index == null ? 0 : countBuilt(server))
            + "/"
            + (index == null ? 0 : index.size())
            + "), грузится "
            + LOADING.size()
            + ", в очереди "
            + QUEUE.size()
            + ", вагонов "
            + CARS.size()
            + "; "
            + log;
    }

    public static void debugBuildAround(MinecraftServer server, int x, int z, int r) {
        if (line != null) {
            ServerLevel level = server.overworld();
            MetroNet net = MetroNet.get(server);
            List<int[]> houses = RoadService.houseBoxes(server);

            for (int cx = (x >> 4) - r; cx <= (x >> 4) + r; cx++) {
                for (int cz = (z >> 4) - r; cz <= (z >> 4) + r; cz++) {
                    long k = ChunkPos.asLong(cx, cz);
                    MetroService.Work w = index.get(k);
                    if (w != null && !net.built.contains(k)) {
                        level.getChunk(cx, cz);
                        raise(level, net, k, w, houses);
                        net.built.add(k);
                    }
                }
            }

            net.setDirty();
        }
    }

    /** Проверка выходов: достраивает станции и считает, где пол дорожки от двери висит над пустотой. */
    public static String debugExits(MinecraftServer server) {
        if (line == null) {
            return "метро не готово";
        }

        StringBuilder out = new StringBuilder();
        for (MetroLine.Station st : line.stations) {
            debugBuildAround(server, st.px, st.pz, 9);
            out.append(' ').append(st.name).append(": ").append(MetroBuilder.exitReport(server.overworld(), st)).append(';');
        }

        return out.toString();
    }

    /** Сколько «препятствий» осталось в построенных тоннелях (см. MetroBuilder.obstructions). */
    public static String debugObstructions(MinecraftServer server) {
        if (line == null || index == null) {
            return "метро не готово";
        }

        ServerLevel level = server.overworld();
        MetroNet net = MetroNet.get(server);
        StringBuilder ex = new StringBuilder();
        int n = 0;
        int chunks = 0;
        for (long k : index.keySet()) {
            int cx = ChunkPos.getX(k);
            int cz = ChunkPos.getZ(k);
            if (net.built.contains(k)) {
                level.getChunk(cx, cz);
                MetroService.Work w = index.get(k);
                n += MetroBuilder.obstructions(level, line, cx, cz, w.samples.toIntArray(), w.stations.toIntArray(), ex);
                chunks++;
            }
        }

        return "препятствий в тоннеле " + n + " (проверено чанков " + chunks + " из " + index.size() + ")" + ex;
    }

    /** Для автотеста: достроить до limit чанков метро за вызов (сколько ещё осталось). */
    public static int debugBuildSome(MinecraftServer server, int limit) {
        if (line == null || index == null) {
            return -1;
        }

        ServerLevel level = server.overworld();
        MetroNet net = MetroNet.get(server);
        List<int[]> houses = RoadService.houseBoxes(server);
        int left = 0;
        int done = 0;
        for (Entry<MetroService.Work> e : index.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            if (!net.built.contains(k)) {
                if (done < limit) {
                    int cx = ChunkPos.getX(k);
                    int cz = ChunkPos.getZ(k);
                    level.getChunk(cx, cz);
                    raise(level, net, k, e.getValue(), houses);
                    net.built.add(k);
                    done++;
                } else {
                    left++;
                }
            }
        }

        net.setDirty();
        return left;
    }

    public static Map<Integer, MetroCarEntity> debugCars() {
        return CARS;
    }

    private static final class Work {
        final IntArrayList samples = new IntArrayList();
        final IntArrayList stations = new IntArrayList();
    }
}

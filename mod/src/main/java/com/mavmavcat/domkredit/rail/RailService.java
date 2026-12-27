package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ChunkReady;
import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroNet;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.metro.MetroStandEntity;
import com.mavmavcat.domkredit.metro.TrainBoarding;
import com.mavmavcat.domkredit.net.RailRoutePayload;
import com.mavmavcat.domkredit.net.RailRunsPayload;
import com.mavmavcat.domkredit.power.DtekService;
import com.mavmavcat.domkredit.road.RailRoads;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.RoadTerrain;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

public final class RailService {
    private static RailLine line;
    private static byte[] encodedRoute = new byte[0];
    private static int sentVersion = -1;
    private static boolean dirty;
    /** Поезда стоят без тока. */
    private static boolean outage;
    /** С какого тика нет света (−1 — свет есть). */
    private static long darkSince = -1L;
    /** Сколько поезда ждут без света: потом включают резервную подстанцию. */
    private static final int RESERVE = 900;
    private static final Map<Long, RailCarEntity> CARS = new HashMap<>();
    private static final Map<Integer, MetroStandEntity> STANDS = new HashMap<>();
    private static long seed;
    private static final LongOpenHashSet RETIRED = new LongOpenHashSet();
    private static TicketType ticket;
    private static TicketType ahead;
    private static Long2ObjectOpenHashMap<int[]> index;
    private static LongArrayList order;
    private static int orderPos;
    private static final LongOpenHashSet LOADING = new LongOpenHashSet();
    private static final LongArrayFIFOQueue QUEUE = new LongArrayFIFOQueue();
    private static final LongOpenHashSet QUEUED = new LongOpenHashSet();
    private static RoadTerrain terrain;
    private static MinecraftServer server;
    private static final int NEAR = 10;
    private static final double[] EXPRESS_TO_BORDER = new double[2];
    private static int extra = 1000000;

    private RailService() {
    }

    public static void init() {
        ticket = Registry.register(BuiltInRegistries.TICKET_TYPE, DomKredit.id("rail_build"), new TicketType(0L, 2));
        ahead = Registry.register(BuiltInRegistries.TICKET_TYPE, DomKredit.id("rail_ahead"), new TicketType(60L, 2));
    }

    public static RailLine line() {
        return line;
    }

    public static void onStart(MinecraftServer server) {
        reset();
        seed = server.overworld().getSeed();
        RailNet net = RailNet.get(server);
        if (!net.loading.isEmpty()) {
            net.loading.clear();
            net.setDirty();
        }
    }

    public static void onStop() {
        reset();
    }

    private static void reset() {
        if (planning != null) {
            planning.cancel(false);
            planning = null;
        }
        line = null;
        encodedRoute = new byte[0];
        sentVersion = -1;
        dirty = false;
        outage = false;
        darkSince = -1L;
        war = false;
        RailNpcs.reset();
        RailBorder.reset();
        RailCrossings.reset();
        RoadBorder.reset();
        RailPassengers.reset();
        RailRoads.reset();
        EXPRESS_TO_BORDER[0] = 0.0;
        EXPRESS_TO_BORDER[1] = 0.0;
        server = null;
        CARS.clear();
        STANDS.clear();
        RETIRED.clear();
        index = null;
        live = null;
        order = null;
        orderPos = 0;
        LOADING.clear();
        QUEUE.clear();
        QUEUED.clear();
        terrain = null;
        warming = null;
        bridging = null;
        RailSpans.set(new int[0], new int[0], false);
    }

    public static MutableComponent tag(String text) {
        return Component.literal("[Электричка] ").withStyle(ChatFormatting.DARK_GREEN).append(Component.literal(text).withStyle(ChatFormatting.WHITE));
    }

    public static void join(ServerPlayer p) {
        if (line != null) {
            ServerPlayNetworking.send(p, new RailRoutePayload(encodedRoute, line.cars));
            ServerPlayNetworking.send(p, new RailRunsPayload(RailLine.encodeRuns(line.runs.values())));
        }
    }

    static MinecraftServer server() {
        return server;
    }

    /** Бюджет работ электрички и города за тик (оригинал 14 мс, на телефоне меньше). */
    private static final long BUILD_BUDGET_NS = com.mavmavcat.domkredit.mobile.MobileConfig.get()
        .budgetNs(14000000L, com.mavmavcat.domkredit.mobile.MobileConfig.get().railBudgetMs);

    private static final ExecutorService PLANNER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "domkredit-rail-planner");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static CompletableFuture<RailPlanner.Result> planning;
    private static long planningT0;

    public static void tick(MinecraftServer server) {
        RailService.server = server;
        RailConfig c = RailConfig.get();
        if (c.enabled) {
            RailNet net = RailNet.get(server);
            ServerLevel level = server.overworld();
            if (!net.planned) {
                if (planning == null && (server.getTickCount() % 100 != 17 || !RoadNet.get(server).ready || !RoadNet.get(server).zoned)) {
                    return;
                }

                MetroNet metroNet = MetroNet.get(server);
                if (MetroService.enabled() && !metroNet.planned && metroNet.failure.isEmpty()) {
                    return;
                }

                // Раньше путь считался прямо в игровом потоке: мир замирал на ~15 с (на телефоне дольше).
                // Теперь тот же расчёт идёт в фоне, результат применяется здесь же, когда готов.
                if (planning == null) {
                    planningT0 = System.currentTimeMillis();
                    RoadNet roads = RoadNet.get(server);
                    planning = CompletableFuture.supplyAsync(() -> RailPlanner.plan(level, c, roads), PLANNER);
                    return;
                }

                if (!planning.isDone()) {
                    return;
                }

                long t0 = planningT0;
                RailPlanner.Result r;
                try {
                    r = planning.join();
                } catch (RuntimeException e) {
                    planning = null;
                    DomKredit.LOGGER.error("Электричка: ошибка планирования, повторю позже", e);
                    return;
                }

                planning = null;
                if (r.route() == null) {
                    net.failure = r.failure();
                    net.setDirty();
                    return;
                }

                if (!r.zones().isEmpty()) {
                    // Постройки вдоль линии тоже берегутся при стройке (как деревни у города).
                    RoadNet roadNet = RoadNet.get(server);
                    roadNet.zones.addAll(r.zones());
                    roadNet.setDirty();
                    com.mavmavcat.domkredit.road.Zones.setActive(roadNet.zones);
                }

                net.route = r.route().encode();
                net.planned = true;
                net.spans = null;
                net.passes = new int[0];
                net.dry = false;
                net.failure = "";
                net.version++;
                net.setDirty();
                RailRoute.Stop a = r.route().stops[0];
                double[] p0 = r.route().at(a.s());
                DomKredit.LOGGER
                    .info(
                        "Электричка: путь спланирован за {} мс, вокзал у ({}, {}), длина {}",
                        System.currentTimeMillis() - t0,
                        (int)p0[0],
                        (int)p0[2],
                        (int)r.route().length
                    );
            }

            if (line == null) {
                if (net.route.length == 0) {
                    return;
                }

                try {
                    line = new RailLine(RailRoute.decode(net.route), c.cars);
                    encodedRoute = net.route;
                } catch (RuntimeException e) {
                    DomKredit.LOGGER.error("Электричка: путь не читается — перепланирую", e);
                    net.planned = false;
                    net.setDirty();
                    return;
                }
            }

            if (sentVersion != net.version) {
                sentVersion = net.version;

                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    join(p);
                }
            }

            long now = level.getGameTime();
            schedule(c, now);
            blackout(server, c, now);
            traffic(c, now);
            if (dirty || now % 200L == 0L) {
                dirty = false;
                byte[] runs = RailLine.encodeRuns(line.runs.values());

                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    ServerPlayNetworking.send(p, new RailRunsPayload(runs));
                }
            }

            if (now % 4L == 1L) {
                trains(server, level, now);
            }

            RailNpcs.tick(server, line, c, now, seed);
            RailBorder.tick(server, line, now);
            RoadBorder.tick(server, line, now);
            RailPassengers.tick(server, line, now);
            TrainBoarding.walkIn(server, level, now, CARS.values());
            if (now % 10L == 3L) {
                preload(server, level, now);
            }

            if (now % 20L == 7L) {
                RailRoads.tick(server, RoadNet.get(server), line.route);
            }

            works(server, net, level);
        }
    }

    /** Рельеф под всеми дорогами считается в фоне: на игровом потоке это была остановка на несколько секунд. */
    private static CompletableFuture<Void> warming;

    private static boolean warm(MinecraftServer server, RoadNet roads) {
        if (warming == null) {
            if (terrain == null) {
                terrain = new RoadTerrain(server.overworld());
            }

            RoadTerrain t = terrain;
            List<int[][]> lines = new ArrayList<>();
            for (RoadNet.Edge e : roads.edges) {
                int n = e.n();
                int[][] p = new int[2][n];
                for (int i = 0; i < n; i++) {
                    p[0][i] = (int)Math.floor(e.xs[i]);
                    p[1][i] = (int)Math.floor(e.zs[i]);
                }

                lines.add(p);
            }

            warming = CompletableFuture.runAsync(() -> {
                for (int[][] p : lines) {
                    t.prefetch(p[0], p[1], p[0].length);
                }
            });
        }

        return warming.isDone();
    }

    /** Виадуки считаются один раз, пока путь ещё не начали строить. */
    private static CompletableFuture<Object[]> bridging;

    private static boolean spans(RailNet net, RoadNet roads) {
        if (net.spans == null) {
            if (!net.done.isEmpty() || RoadService.enabled() && roads.ready && roads.rail > 2) {
                net.spans = new int[0];
            } else {
                if (bridging == null) {
                    RailRoute r = line.route;
                    RoadTerrain t = terrain;
                    bridging = CompletableFuture.supplyAsync(() -> {
                        boolean dry = RailSpans.tooHigh(r, t);
                        return new Object[]{RailSpans.find(r, t, dry), dry};
                    });
                }

                if (!bridging.isDone()) {
                    return false;
                }

                net.spans = (int[])bridging.join()[0];
                net.dry = (Boolean)bridging.join()[1];
            }

            net.setDirty();
        }

        RailSpans.set(net.spans, net.passes, net.dry);
        return true;
    }

    /** Переезды и высоты дорог. Дорога, которой не хватило высоты под виадуком, получает вместо него насыпь и переезд. */
    private static LongOpenHashSet settle(RoadNet roads, RailNet net) {
        for (int turn = 0; ; turn++) {
            for (double[] bad = RailCrossings.underpasses(roads, line.route); bad != null; bad = RailCrossings.underpasses(roads, line.route)) {
                RailSpans.exclude(bad[0], bad[1]);
            }

            Runnable undo = com.mavmavcat.domkredit.road.RoadJoints.remember(roads);
            LongOpenHashSet dirty = RailCrossings.adjust(roads, line.route, terrain);
            double[] bad = RailCrossings.underpasses(roads, line.route);
            if (bad == null) {
                net.spans = RailSpans.spans();
                net.passes = RailSpans.passes();
                net.setDirty();
                DomKredit.LOGGER.info("Электричка: {}", RailSpans.describe());
                return dirty;
            }

            // переезды рядом подняли дорогу: здесь виадука не будет, считаем заново
            undo.run();
            RailSpans.exclude(turn < 8 ? bad[0] : -1.0E9, turn < 8 ? bad[1] : 1.0E9);
        }
    }

    private static void crossings(MinecraftServer server, RailNet net) {
        RoadNet roads = RoadNet.get(server);
        if (RoadService.enabled() && roads.ready) {
            if (!RailCrossings.indexed() || RailCrossings.indexedVersion() != roads.version && server.getTickCount() % 40 == 21) {
                LongOpenHashSet dirty = new LongOpenHashSet();
                if (roads.rail == 2) {
                    if (!warm(server, roads)) {
                        return;
                    }

                    // Один раз, когда известны и вокзал, и трасса до КПП: переезды, стыки, высоты, знаки. После этого
                    // сеть больше не меняется, и только теперь дороги начинают строиться (RoadService.settled).
                    dirty = settle(roads, net);
                    com.mavmavcat.domkredit.road.RoadService.settle(roads);
                    if (!dirty.isEmpty()) {
                        RoadService.rebuild(roads, dirty);
                    }

                    List<String> bad = com.mavmavcat.domkredit.road.RoadJoints.problems(roads);
                    DomKredit.LOGGER.info("Дороги: сеть готова, нестыковок {} {}", bad.size(), bad.size() > 6 ? bad.subList(0, 6) : bad);
                } else if (roads.rail < 2) {
                    return;
                }

                LongOpenHashSet ch = RailCrossings.index(roads, line.route);
                boolean any = false;

                for (long k : ch) {
                    if (net.cross.add(k) || dirty.contains(k)) {
                        any |= net.done.remove(k);
                    }
                }

                if (any || !dirty.isEmpty()) {
                    orderPos = 0;
                    net.setDirty();
                    DomKredit.LOGGER.info("Электричка: переездов {}, дорог перестроить {} чанков", RailCrossings.count(), dirty.size());
                }
            }
        }
    }

    /** Место угла чанка (0…3) относительно линии. */
    private static RailBuilder.Place corner(long k, int q, int[] range) {
        return RailBuilder.place(line.route, ChunkPos.getX(k) * 16 + (q & 1) * 15 + 0.5, ChunkPos.getZ(k) * 16 + (q >> 1) * 15 + 0.5, range[0], range[1]);
    }

    private static void works(MinecraftServer server, RailNet net, ServerLevel level) {
        if (index == null) {
            live = net;
            index = RailBuilder.index(line.route);
            order = RailBuilder.order(line.route, index);
            if (terrain == null) {
                terrain = new RoadTerrain(level);
            }

            if (net.built != 4) {
                net.done.clear();
                net.built = 4;
                net.setDirty();
            }
        }

        CityBuilder.replan(Country.get(server).owners.keySet());
        if (net.city < CityBuilder.VERSION) {
            RailRoute.Stop fin = line.route.stops[line.route.stops.length - 1];
            boolean shore = net.city >= CityBuilder.SHORE;
            int n = 0;

            for (Entry<int[]> e : index.long2ObjectEntrySet()) {
                long k = e.getLongKey();
                int city = 0;
                int core = 0;
                for (int q = 0; q < 4; q++) {
                    RailBuilder.Place pl = corner(k, q, e.getValue());
                    int a = (int)Math.floor(pl.s() - fin.s());
                    int w = (int)Math.floor(pl.v());
                    city += CityBuilder.inCity(a, w) ? 1 : 0;
                    core += CityBuilder.core(a, w) ? 1 : 0;
                }

                if (city > 0 && !(shore && core == 4) && net.done.remove(k)) {
                    n++;
                }
            }

            net.dried |= net.city >= 3;
            net.city = CityBuilder.VERSION;
            if (!shore) {
                Eldaria.cityRebuilt(server);
            }

            net.setDirty();
            orderPos = 0;
            DomKredit.LOGGER.info("Электричка: {} другой страны перестраивается ({} чанков)", shore ? "окраина города" : "город", n);
        }

        if (!spans(net, RoadNet.get(server))) {
            return;
        }

        crossings(server, net);
        if (!RoadService.enabled() || RailCrossings.indexed() && RoadService.indexed()) {
            LongArrayList released = new LongArrayList();

            for (long k : LOADING) {
                if (net.done.contains(k)) {
                    released.add(k);
                }
            }

            for (long k : released) {
                LOADING.remove(k);
                net.loading.remove(k);
                level.getChunkSource().removeTicketWithRadius(ticket, new ChunkPos(k), 1);
            }

            while (LOADING.size() < 4 && orderPos < order.size()) {
                long k = order.getLong(orderPos++);
                if (!net.done.contains(k)) {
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

            if (orderPos >= order.size() && LOADING.isEmpty() && QUEUE.isEmpty() && net.done.size() < index.size()) {
                orderPos = 0;
            }

            for (long k : LOADING) {
                if (!QUEUED.contains(k) && ChunkReady.ready(level, k)) {
                    QUEUED.add(k);
                    QUEUE.enqueue(k);
                }
            }

            if (server.getTickCount() % 20 == 13) {
                int near = Math.max(10, Math.min(16, server.getPlayerList().getViewDistance()));

                for (ServerPlayer p : level.players()) {
                    int pcx = p.blockPosition().getX() >> 4;
                    int pcz = p.blockPosition().getZ() >> 4;

                    for (int r = near; r >= 0; r--) {
                        for (int dx = -r; dx <= r; dx++) {
                            for (int dz = -r; dz <= r; dz++) {
                                if (Math.max(Math.abs(dx), Math.abs(dz)) == r) {
                                    long k = ChunkPos.asLong(pcx + dx, pcz + dz);
                                    if (index.containsKey(k) && !net.done.contains(k) && !QUEUED.contains(k) && ChunkReady.ready(level, k)) {
                                        QUEUED.add(k);
                                        QUEUE.enqueueFirst(k);
                                    }
                                }
                            }
                        }
                    }
                }
            }

            long start = System.nanoTime();
            int done = 0;
            List<int[]> houses = null;

            while (!QUEUE.isEmpty() && done < 2 && System.nanoTime() - start < BUILD_BUDGET_NS) {
                long k = QUEUE.dequeueLong();
                QUEUED.remove(k);
                if (!net.done.contains(k) && ChunkReady.ready(level, k)) {
                    if (houses == null) {
                        houses = RoadService.houseBoxes(server);
                    }

                    buildChunk(level, k, houses);
                    net.done.add(k);
                    net.setDirty();
                    CityKeeper.fresh(k);
                    done++;
                }
            }
        }
    }

    private static void buildChunk(ServerLevel level, long k, List<int[]> houses) {
        int[] range = index.get(k);
        if (range != null) {
            try {
                BuildCleanup.run(
                    level,
                    ChunkPos.getX(k),
                    ChunkPos.getZ(k),
                    () -> RailBuilder.build(level, line.route, ChunkPos.getX(k), ChunkPos.getZ(k), range, terrain, houses)
                );
            } catch (RuntimeException e) {
                DomKredit.LOGGER.error("Электричка: ошибка постройки чанка {} {}", ChunkPos.getX(k), ChunkPos.getZ(k), e);
            }
        }
    }

    /** Земля под путь, вокзал или трассу до границы — даже если они здесь ещё не построены. */
    public static boolean reserved(int x, int y0, int z) {
        RailLine l = line;
        Long2ObjectOpenHashMap<int[]> idx = index;
        int[] range = l == null || idx == null ? null : idx.get(ChunkPos.asLong(x >> 4, z >> 4));
        if (range == null) {
            return false;
        }

        RailRoute r = l.route;
        RailBuilder.Place pl = RailBuilder.place(r, x + 0.5, z + 0.5, range[0], range[1]);
        if (pl.s() < -4.0 || pl.s() > r.length + 4.0) {
            return false;
        }

        double s = Math.max(0.0, Math.min(r.length, pl.s()));
        if (s > r.tunnelFrom && s < r.tunnelTo) {
            return Math.abs(pl.v()) <= 8.5 && y0 <= r.at(s)[1] + 11.0 || RailRoad.strip(r, pl, 1.0) && y0 <= RailRoad.top(r, s) + 8;
        }

        return Math.abs(pl.v()) <= 9.0 || RailRoad.strip(r, pl, 1.0) || RailRoad.underStation(r, pl);
    }

    /** Для аудита: рядом (±1 чанк) строится путь. */
    public static boolean near(int x, int z) {
        for (int dx = -1; index != null && dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (index.containsKey(ChunkPos.asLong((x >> 4) + dx, (z >> 4) + dz))) {
                    return true;
                }
            }
        }

        return false;
    }

    /** Для аудита: здесь переезд — его кладут строители пути. */
    public static boolean crossing(int x, int z) {
        return RailCrossings.crossTop(x, z) != Integer.MIN_VALUE;
    }

    /** Для аудита: где это место относительно пути. */
    public static String debugAt(int x, int z) {
        RailLine l = line;
        int[] range = index == null || l == null ? null : index.get(ChunkPos.asLong(x >> 4, z >> 4));
        if (range == null) {
            return "";
        }

        RailBuilder.Place pl = RailBuilder.place(l.route, x + 0.5, z + 0.5, range[0], range[1]);
        double s = Math.max(0.0, Math.min(l.route.length, pl.s()));
        return String.format(java.util.Locale.ROOT, " s=%.0f v=%.1f рельсы %.1f туннель %b дорога %b готов %b", pl.s(), pl.v(), l.route.at(s)[1],
            s > l.route.tunnelFrom && s < l.route.tunnelTo, RailRoad.on(l.route, pl.s()), live != null && live.done.contains(ChunkPos.asLong(x >> 4, z >> 4)));
    }

    /** Сколько чанков электрички и города готово: {готово, всего}. */
    public static int[] debugProgress(MinecraftServer server) {
        return index == null ? new int[]{0, line == null ? 0 : 1} : new int[]{RailNet.get(server).done.size(), index.size()};
    }

    /** Для аудита: построить путь в этом чанке прямо сейчас. */
    public static boolean debugBuildChunk(MinecraftServer server, int cx, int cz) {
        long k = ChunkPos.asLong(cx, cz);
        RailNet net = RailNet.get(server);
        if (index == null || !index.containsKey(k) || net.done.contains(k)) {
            return false;
        }

        ServerLevel level = server.overworld();
        level.getChunk(cx, cz);
        buildChunk(level, k, RoadService.houseBoxes(server));
        net.done.add(k);
        return true;
    }

    /** Для аудита: построен ли путь в этом чанке. */
    public static boolean debugBuilt(MinecraftServer server, int cx, int cz) {
        return RailNet.get(server).done.contains(ChunkPos.asLong(cx, cz));
    }

    private static boolean cityChunk(long k, int[] range) {
        RailRoute.Stop fin = line.route.stops[line.route.stops.length - 1];
        for (int q = 0; q < 4; q++) {
            RailBuilder.Place pl = corner(k, q, range);
            if (CityBuilder.inCity((int)Math.floor(pl.s() - fin.s()), (int)Math.floor(pl.v()))) {
                return true;
            }
        }

        return false;
    }

    /** Для аудита: сколько чанков города ещё не построено обычным порядком. */
    public static int debugCityLeft(MinecraftServer server) {
        if (index == null || line == null) {
            return Integer.MAX_VALUE;
        }

        RailNet net = RailNet.get(server);
        int left = 0;
        for (Entry<int[]> e : index.long2ObjectEntrySet()) {
            left += !net.done.contains(e.getLongKey()) && cityChunk(e.getLongKey(), e.getValue()) ? 1 : 0;
        }

        return left;
    }

    /** Для аудита: этот чанк в плане есть, но ещё не построен. */
    static boolean debugRaw(MinecraftServer server, long k) {
        return index != null && index.containsKey(k) && !RailNet.get(server).done.contains(k);
    }

    /** Для аудита: подержать весь город в памяти. */
    public static void debugHoldCity(MinecraftServer server) {
        for (Entry<int[]> e : index.long2ObjectEntrySet()) {
            if (cityChunk(e.getLongKey(), e.getValue())) {
                server.overworld().getChunkSource().addTicketWithRadius(ticket, new ChunkPos(e.getLongKey()), 1);
            }
        }
    }

    /** Для аудита: построить только город, прямо сейчас (budgetMs за вызов). Возвращает, сколько чанков осталось. */
    public static int debugBuildCity(MinecraftServer server, long budgetMs) {
        if (index == null || line == null) {
            return Integer.MAX_VALUE;
        }

        RailNet net = RailNet.get(server);
        ServerLevel level = server.overworld();
        RailRoute.Stop fin = line.route.stops[line.route.stops.length - 1];
        List<int[]> houses = RoadService.houseBoxes(server);
        long until = System.nanoTime() + budgetMs * 1000000L;
        int left = 0;
        for (Entry<int[]> e : index.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            if (net.done.contains(k)) {
                continue;
            }

            // хотя бы один угол чанка в городе: по середине терялась крайняя полоса
            boolean city = false;
            for (int q = 0; q < 4 && !city; q++) {
                RailBuilder.Place pl = corner(k, q, e.getValue());
                city = CityBuilder.inCity((int)Math.floor(pl.s() - fin.s()), (int)Math.floor(pl.v()));
            }

            if (!city) {
                continue;
            }

            if (System.nanoTime() < until) {
                level.getChunk(ChunkPos.getX(k), ChunkPos.getZ(k));
                buildChunk(level, k, houses);
                net.done.add(k);
            } else {
                left++;
            }
        }

        return left;
    }

    /** Пути, трасса до границы или город в этом чанке ещё только будут построены. */
    public static boolean waiting(MinecraftServer server, int cx, int cz) {
        long k = ChunkPos.asLong(cx, cz);
        return corridorChunk(k) && !RailNet.get(server).done.contains(k);
    }

    public static boolean corridorReady() {
        return index != null;
    }

    public static boolean corridorChunk(long k) {
        Long2ObjectOpenHashMap<int[]> idx = index;
        return idx != null && idx.containsKey(k);
    }

    /** Сеть, по которой сейчас строим (чтобы не искать её на каждый блок). */
    private static RailNet live;

    public static boolean railGuard(int x, int y, int z) {
        RailLine l = line;
        Long2ObjectOpenHashMap<int[]> idx = index;
        if (l != null && idx != null) {
            int[] range = idx.get(ChunkPos.asLong(x >> 4, z >> 4));
            if (range == null) {
                return false;
            }

            RailRoute r = l.route;
            RailBuilder.Place pl = RailBuilder.place(r, x + 0.5, z + 0.5, range[0], range[1]);
            if (!(pl.s() < -4.0) && !(pl.s() > r.length + 4.0) && !(pl.s() < 2.0 && RailBuilder.asphalt(x, z))) {
                double s = Math.max(0.0, Math.min(r.length, pl.s()));
                int ry = (int)Math.floor(r.at(s)[1]);
                double av = Math.abs(pl.v());
                // Путь здесь ещё не построен: дорога идёт сплошной, а не обрывается перед будущим переездом.
                // Строители пути потом сами положат поверх рельсы, настил и шлагбаумы.
                boolean ahead = live != null && !live.done.contains(ChunkPos.asLong(x >> 4, z >> 4));
                if (s > r.tunnelFrom - 2 && s < r.tunnelTo + 2 && av <= 8.5) {
                    return y >= ry - 2 && y <= ry + 8 + 3;
                }

                if (!ahead && RailRoad.on(r, pl.s()) && Math.abs(pl.v() - 38.0) <= 5.0) {
                    int rt = RailRoad.top(r, pl.s());
                    if (y >= rt - 2 && y <= rt + (RailRoad.inTunnel(r, pl.s()) ? 7 : 6)) {
                        return true;
                    }
                }

                for (int i = 0; i < r.stops.length; i++) {
                    RailRoute.Stop st = r.stops[i];
                    double ds = Math.abs(s - st.s());
                    if ((i == 0 || st.kind() == 2) && ds <= 24.0 && pl.v() > 0.0 && pl.v() <= 22 + (i == 0 ? 13 : 4)) {
                        return y >= ry - 3 && y <= ry + 28;
                    }

                    if (ds <= 42.0 && av <= 10.5) {
                        return y >= ry - 2 && y <= ry + (i == r.stops.length - 1 ? 12 : 8);
                    }
                }

                if (!ahead && av <= 6.5 && RailSpans.into(s) >= 0) {
                    return y <= ry + 8 && (y >= ry - 4 || RailSpans.fromPier(s) < 3.0);
                }

                return !ahead && av <= 6.2 && y >= ry - 1 && y <= ry + 8;
            } else {
                return false;
            }
        } else {
            return false;
        }
    }

    /** Низ построенного виадука над этим местом (опоры не в счёт) или Integer.MAX_VALUE. */
    public static int viaductAbove(int x, int z) {
        RailLine l = line;
        Long2ObjectOpenHashMap<int[]> idx = index;
        long k = ChunkPos.asLong(x >> 4, z >> 4);
        int[] range = l == null || idx == null || RailSpans.spans().length == 0 ? null : idx.get(k);
        if (range == null || live == null || !live.done.contains(k)) {
            return Integer.MAX_VALUE;
        }

        RailBuilder.Place pl = RailBuilder.place(l.route, x + 0.5, z + 0.5, range[0], range[1]);
        return RailBuilder.deckBottom(l.route, pl);
    }

    public static boolean mobZone(double x, double y, double z) {
        RailLine l = line;
        Long2ObjectOpenHashMap<int[]> idx = index;
        if (l != null && idx != null) {
            int[] range = idx.get(ChunkPos.asLong((int)Math.floor(x) >> 4, (int)Math.floor(z) >> 4));
            if (range == null) {
                return false;
            }

            RailRoute r = l.route;
            RailBuilder.Place pl = RailBuilder.place(r, x, z, range[0], range[1]);
            RailRoute.Stop fin = r.stops[r.stops.length - 1];
            if (CityBuilder.inCity((int)Math.floor(pl.s() - fin.s()), (int)Math.floor(pl.v())) && y >= RailBuilder.platTop(r.at(fin.s())[1]) - 12) {
                return true;
            }

            if (!(pl.s() < -12.0) && !(pl.s() > r.length + 12.0)) {
                double s = Math.max(0.0, Math.min(r.length, pl.s()));
                double yr = r.at(s)[1];
                double av = Math.abs(pl.v());
                if (s > r.tunnelFrom - 2 && s < r.tunnelTo + 2) {
                    if (av <= 9.5 && y >= yr - 3.0 && y <= yr + 8.0 + 3.0) {
                        return true;
                    }
                } else if (av <= 11.5 && y >= yr - 4.0 && y <= yr + 8.0) {
                    return true;
                }

                if (RailRoad.on(r, pl.s()) && Math.abs(pl.v() - 38.0) <= 9.5) {
                    int rt = RailRoad.top(r, pl.s());
                    if (y >= rt - 4 && y <= rt + (RailRoad.inTunnel(r, pl.s()) ? 8 : 8)) {
                        return true;
                    }
                }

                RailRoute.Stop end = r.stops[r.stops.length - 1];
                int ca = (int)Math.floor(pl.s() - end.s());
                int cw = (int)Math.floor(pl.v());
                return CityBuilder.inCity(ca, cw) && y >= RailBuilder.platTop(r.at(end.s())[1]) - 12;
            } else {
                return false;
            }
        } else {
            return false;
        }
    }

    public static int debugUnbuiltNear(MinecraftServer server, ServerPlayer p, int r) {
        if (index == null) {
            return -1;
        }

        RailNet net = RailNet.get(server);
        int n = 0;

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                long k = ChunkPos.asLong((p.blockPosition().getX() >> 4) + dx, (p.blockPosition().getZ() >> 4) + dz);
                if (index.containsKey(k) && !net.done.contains(k)) {
                    n++;
                }
            }
        }

        return n;
    }

    public static int progress(MinecraftServer server) {
        return index != null && !index.isEmpty() ? (int)Math.min(100L, RailNet.get(server).done.size() * 100L / index.size()) : 0;
    }

    /** Стройка закончена — или её здесь не будет (выключено, маршрут не нашёлся). */
    public static boolean finished(MinecraftServer server) {
        return !RailConfig.get().enabled || line == null && !RailNet.get(server).failure.isEmpty() || progress(server) >= 100;
    }

    private static void preload(MinecraftServer server, ServerLevel level, long now) {
        LongOpenHashSet want = new LongOpenHashSet();
        Iterator var5 = riders(server).iterator();

        while (true) {
            int dir;
            int id;
            while (true) {
                if (!var5.hasNext()) {
                    for (long k : want) {
                        level.getChunkSource().addTicketWithRadius(ahead, new ChunkPos(k), 1);
                    }

                    return;
                }

                ServerPlayer p = (ServerPlayer)var5.next();
                if (p.getVehicle() instanceof RailCarEntity c) {
                    dir = c.track();
                    id = c.train();
                    break;
                }

                if (p.getVehicle() instanceof RailStandEntity s) {
                    dir = s.track();
                    id = s.train();
                    break;
                }
            }

            RailRun r = line.run(dir, id);
            if (r != null) {
                double head = r.d(now);

                for (int d = 0; d <= 320; d += 12) {
                    double[] q = line.route.track(dir, head + d);
                    want.add(ChunkPos.asLong((int)Math.floor(q[0]) >> 4, (int)Math.floor(q[2]) >> 4));
                }
            }
        }
    }

    public static int debugBuildAround(MinecraftServer server, int x, int z, int radius) {
        if (line == null) {
            return 0;
        }

        ServerLevel level = server.overworld();
        RailNet net = RailNet.get(server);
        if (index == null) {
            works(server, net, level);
        }

        List<int[]> houses = RoadService.houseBoxes(server);
        int n = 0;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                long k = ChunkPos.asLong((x >> 4) + dx, (z >> 4) + dz);
                if (index.containsKey(k) && !net.done.contains(k)) {
                    level.getChunk(ChunkPos.getX(k), ChunkPos.getZ(k));
                    buildChunk(level, k, houses);
                    net.done.add(k);
                    n++;
                }
            }
        }

        net.setDirty();
        return n;
    }

    public static int debugBuildAll(MinecraftServer server) {
        if (line == null) {
            return 0;
        }

        ServerLevel level = server.overworld();
        RailNet net = RailNet.get(server);
        if (index == null) {
            works(server, net, level);
        }

        List<int[]> houses = RoadService.houseBoxes(server);
        int n = 0;

        for (long k : order) {
            if (!net.done.contains(k)) {
                level.getChunk(ChunkPos.getX(k), ChunkPos.getZ(k));
                buildChunk(level, k, houses);
                net.done.add(k);
                n++;
            }
        }

        net.setDirty();
        return n;
    }

    static long depart(int dir, long k, RailConfig c) {
        long i = c.intervalTicks();
        return k * i + (dir == 1 ? i / 2L : 0L);
    }

    private static boolean war;

    /** Война: рейсы, что ещё не вышли, отменены; мир — расписание снова живое. */
    public static void wartime(boolean on) {
        boolean was = war;
        war = on;
        if (line == null || server == null || was == on) {
            return;
        }

        long now = server.overworld().getGameTime();
        if (on) {
            for (RailRun r : line.runs.values()) {
                if (!r.cancelled && now < r.appear() - 20.0) {
                    r.cancelled = true;
                }
            }

            Messenger.post(server, Messenger.BORDER, "Рейсы через границу отменены до особого распоряжения. Проезд — только на машине, для жителей и работающих, с фильтрацией.", true);
        } else {
            line.runs.values().removeIf(r -> r.cancelled && r.depart > now);
            Messenger.post(server, Messenger.BORDER, "Электрички снова ходят по расписанию. Счастливого пути!", true);
        }

        dirty = true;
    }

    /** Сколько ждать, по-человечески: «50 с», «1 мин 20 с». */
    static String span(int sec) {
        int s = Math.max(5, Math.round(sec / 5.0F) * 5);
        return s < 60 ? s + " с" : s / 60 + " мин" + (s % 60 > 0 ? " " + s % 60 + " с" : "");
    }

    private static void schedule(RailConfig c, long now) {
        long interval = c.intervalTicks();
        long trip = 12000L;

        for (int dir = 0; dir < 2; dir++) {
            long kFrom = Math.max(0L, (now - trip) / interval - 1L);
            long kTo = (now + 2L * interval) / interval + 1L;

            for (long k = kFrom; k <= kTo; k++) {
                long dep = depart(dir, k, c);
                long key = RailLine.key(dir, (int)k);
                if (dep <= now + 2L * interval && !line.runs.containsKey(key) && !RETIRED.contains(key)) {
                    RailRun r = newRun(dir, (int)k, dep, c);
                    boolean past = r.cancelled ? dep + 2400L <= now : r.appear() < now - 600L;
                    if (past) {
                        RETIRED.add(key);
                    } else {
                        line.runs.put(key, r);
                        dirty = true;
                        if (server != null && !war && (r.cancelled || r.delay >= 45) && dep > now) {
                            RailRoute.Stop[] st = line.route.stops(dir);
                            Messenger.post(
                                server,
                                4,
                                "Рейс №"
                                    + k
                                    + " «"
                                    + st[0].name()
                                    + "» → «"
                                    + st[st.length - 1].name()
                                    + "», отправление через "
                                    + Math.max(1L, (dep - now) / 1200L)
                                    + " мин: "
                                    + (r.cancelled ? "ОТМЕНЁН." : "задерживается на " + span(r.delay) + ".")
                            );
                        }
                    }
                }
            }
        }

        Iterator<RailRun> it = line.runs.values().iterator();

        while (it.hasNext()) {
            RailRun r = it.next();
            double gone = r.cancelled ? r.depart + 2400L : r.end() + 20.0;
            if (gone < now && !r.waiting(now)) {
                RETIRED.add(RailLine.key(r.dir, r.id));
                it.remove();
                dirty = true;
            }
        }
    }

    static RailRun newRun(int dir, int k, long depart, RailConfig c) {
        RailRun r = new RailRun(k, dir, depart);
        Random rng = new Random(net.minecraft.util.Mth.murmurHash3Mixer((int)(seed ^ seed >>> 32) + k * 31 + dir * 7919) * 1000003L ^ seed);
        r.cancelled = rng.nextDouble() < c.cancelChance || war;
        if (!r.cancelled && rng.nextDouble() < c.delayChance) {
            r.delay = c.delayMin + rng.nextInt(Math.max(1, c.delayMax - c.delayMin + 1));
        }

        if (r.cancelled) {
            return r;
        }

        double go = depart + r.delay * 20.0;
        double appear = go - c.terminalDwell * 20.0;
        double[] stopD = line.stopD(dir);
        r.vlim = line.legVmax(dir, c);
        r.express = rng.nextDouble() < c.expressChance;
        r.segs.add(new RailRun.Seg(appear, go, stopD[0], 0.0, 0.0, 0, true));
        r.planFrom(go, stopD[0], 0.0, 1, stopD, dwellOf(r, c), c);
        r.plan = departures(ghost(r, List.of(), c, 0.0), stopD.length);
        for (int i = 0; i < r.plan.length; i++) {
            r.plan[i] = r.plan[i] == Double.MAX_VALUE ? r.plan[i] : r.plan[i] - r.delay * 20.0;
        }

        return r;
    }

    static double[] dwellOf(RailRun r, RailConfig c) {
        double[] d = line.dwell(r.dir, c);
        if (r.express) {
            RailRoute.Stop[] st = line.route.stops(r.dir);

            for (int i = 1; i < d.length - 1; i++) {
                if (st[i].kind() == 1) {
                    d[i] = -1.0;
                }
            }
        }

        return d;
    }

    public static boolean atControl(RailRun r, long now) {
        RailRun.Seg s = r.seg(now);
        return s != null && !(now < s.t0()) && !(now > s.t1()) && s.stop() >= 0 ? s.stop() == borderStop(r.dir) : false;
    }

    private static double expressToBorder(int dir, RailConfig c) {
        if (EXPRESS_TO_BORDER[dir] <= 0.0) {
            RailRun t = new RailRun(-1, dir, 0L);
            t.express = true;
            t.vlim = line.legVmax(dir, c);
            double[] sd = line.stopD(dir);
            t.planFrom(0.0, sd[0], 0.0, 1, sd, dwellOf(t, c), c);
            EXPRESS_TO_BORDER[dir] = t.arrival(borderStop(dir));
        }

        return EXPRESS_TO_BORDER[dir];
    }

    private static boolean expressGo(RailRun r, RailConfig c, long now) {
        int b = borderStop(r.dir);
        if (b < 0) {
            return true;
        }

        double bd = line.stopD(r.dir)[b];
        double eta = now + expressToBorder(r.dir, c);

        for (RailRun o : line.runs.values()) {
            if (o != r && o.dir == r.dir && !o.cancelled && !(now < o.appear()) && !(o.d(now) <= r.d(now) + 1.0) && !(o.d(now) > bd + 1.0)) {
                double dep = o.departure(b);
                if (dep == Double.MAX_VALUE) {
                    double arr = o.arrival(b);
                    if (arr == Double.MAX_VALUE) {
                        return false;
                    }

                    dep = Math.max(arr + (c.borderMin + 10.0) * 20.0, now + 200L);
                }

                if (dep + 400.0 > eta) {
                    return false;
                }
            }
        }

        return true;
    }

    /** Всё движение за тик. Решает состояние поезда, а не событие: кто может ехать — едет, кто бы его ни остановил. */
    private static void traffic(RailConfig c, long now) {
        border(c, now);
        signals(c, now);
        spacing(c, now);
        depot(server, now);
        if (now % 20L == 11L) {
            forecast(c, now);
        }
    }

    /** Поезд уже на линии. */
    private static boolean active(RailRun r, long now) {
        return !r.cancelled && !(now < r.appear()) && (!(now >= r.end()) || r.waiting(now));
    }

    /** Расстояние от головы поезда до хвоста того, кто впереди. */
    private static double gapAhead(RailRun r, long now) {
        double d = r.d(now);
        double gap = Double.MAX_VALUE;
        for (RailRun o : line.runs.values()) {
            if (o != r && o.dir == r.dir && active(o, now)) {
                double od = o.d(now);
                if (od > d + 1.0) {
                    gap = Math.min(gap, od - line.trainLen() - d);
                }
            }
        }

        return gap;
    }

    /** Дистанция в перегоне: экспресс тормозит перед тем, кого догнал, а любой вставший в пути едет, как только впереди свободно. */
    private static void spacing(RailConfig c, long now) {
        for (RailRun r : line.runs.values()) {
            if (r.halted || !active(r, now)) {
                continue;
            }

            RailRun.Seg s = r.seg(now);
            if (s == null || s.stop() >= 0) {
                r.gap = false;
                continue;
            }

            if (r.waiting(now)) {
                r.gap = true;
            }

            if (!r.gap && !r.express) {
                continue;
            }

            double v = r.v(now);
            double need = v * v / (2.0 * c.decel) + 150.0;
            double gap = gapAhead(r, now);
            if (r.gap) {
                if (gap > need + 450.0) {
                    r.gap = false;
                    r.resume(now, line.stopD(r.dir), dwellOf(r, c), c, 0.0);
                    dirty = true;
                }
            } else if (v > 0.5 && gap < need) {
                r.brake(now, c);
                r.gap = true;
                dirty = true;
            }
        }
    }

    // ---------------------------------------------------------------- прогноз для табло

    /**
     * Когда каждый поезд отправится с каждой станции на самом деле. Считается от переднего поезда к заднему: кто ждёт границу,
     * свет или свободный путь, поедет, когда это кончится. Рейс, которому пока некуда выйти, сразу сдвигается на честное время —
     * раньше его сдвигали на секунду каждую секунду, и табло вечно показывало 0:40. Опоздал почти на интервал — снимается.
     */
    private static void forecast(RailConfig c, long now) {
        for (int dir = 0; dir < 2; dir++) {
            List<RailRun> on = new ArrayList<>();
            List<RailRun> queue = new ArrayList<>();
            for (RailRun r : line.runs.values()) {
                if (r.dir == dir && !r.cancelled) {
                    if (now < r.appear()) {
                        queue.add(r);
                    } else if (active(r, now)) {
                        on.add(r);
                    }
                }
            }

            on.sort((a, b) -> Double.compare(b.d(now), a.d(now)));
            queue.sort((a, b) -> a.appear() == b.appear() ? Integer.compare(a.id, b.id) : Double.compare(a.appear(), b.appear()));
            double[] sd = line.stopD(dir);
            double len = line.trainLen();
            List<RailRun> ahead = new ArrayList<>();
            for (RailRun r : on) {
                RailRun g = ghost(r, ahead, c, now);
                eta(r, g, sd.length);
                ahead.add(g);
            }

            for (RailRun r : queue) {
                double shift = 0.0;
                for (RailRun a : ahead) {
                    shift = Math.max(shift, gone(a, sd[0] + 5.0 + len, c) - r.appear());
                    if (sd.length > 2) {
                        shift = Math.max(shift, gone(a, sd[1] + 5.0 + len, c) - r.departure(0));
                    }
                }

                if (shift > 0.0) {
                    r.shift(Math.ceil(shift / 20.0) * 20.0);
                    dirty = true;
                    if (r.delay * 20L > c.intervalTicks() * 85L / 100L) {
                        r.cancelled = true;
                        if (server != null && !war) {
                            Messenger.post(server, Messenger.BORDER, "Рейс " + title(r) + " снят: путь занят, поезд опоздал бы больше чем на " + span(r.delay) + ". Билет действует на следующий.");
                        }

                        continue;
                    }
                }

                RailRun g = ghost(r, ahead, c, now);
                eta(r, g, sd.length);
                ahead.add(g);
            }
        }
    }

    private static String title(RailRun r) {
        RailRoute.Stop[] st = line.route.stops(r.dir);
        return "№" + r.id + " «" + st[0].name() + "» → «" + st[st.length - 1].name() + "»";
    }

    private static void eta(RailRun r, RailRun g, int stops) {
        double[] e = departures(g, stops);
        boolean moved = r.eta.length != e.length;
        for (int i = 0; i < e.length && !moved; i++) {
            moved = Math.abs(e[i] - r.eta[i]) > 40.0;
        }

        if (moved) {
            r.eta = e;
            dirty = true;
        }
    }

    private static double[] departures(RailRun g, int stops) {
        double[] e = new double[stops];
        for (int i = 0; i < stops; i++) {
            e[i] = i == stops - 1 ? g.arrival(i) : g.departure(i);
        }

        return e;
    }

    /** Когда хвост поезда минует отметку; с конечной его убирают в депо. */
    private static double gone(RailRun g, double at, RailConfig c) {
        double t = g.passes(at);
        return t == Double.MAX_VALUE ? g.end() == Double.MAX_VALUE ? g.arrival(line.route.stops.length - 1) + c.terminalDwell * 20.0 + 40.0 : g.end() : t;
    }

    /** Поезд, доигранный до конечной: все ожидания заменены на ожидаемое время. */
    private static RailRun ghost(RailRun r, List<RailRun> ahead, RailConfig c, double now) {
        RailRun g = r.copy();
        double[] sd = line.stopD(r.dir);
        double[] dwell = dwellOf(r, c);
        double len = line.trainLen();
        int last = sd.length - 1;
        int b = borderStop(r.dir);
        for (int guard = 0; guard < 24; guard++) {
            // стоянка, с которой не выпустит светофор: следующий перегон ещё занят
            int held = -1;
            for (RailRun.Seg s : g.segs) {
                if (s.stop() >= 0 && s.stop() < last && s.stop() != b && s.t1() != Double.MAX_VALUE && s.t1() > now) {
                    double free = 0.0;
                    for (RailRun a : ahead) {
                        free = Math.max(free, gone(a, sd[s.stop() + 1] + 5.0 + len, c));
                    }

                    if (free > s.t1() + 1.0) {
                        held = s.stop();
                        g.cut(s.t1() - 1.0);
                        g.segs.add(new RailRun.Seg(s.t1() - 1.0, Double.MAX_VALUE, s.d0(), 0.0, 0.0, held, true));
                        break;
                    }
                }
            }

            RailRun.Seg s = g.segs.get(g.segs.size() - 1);
            if (s.t1() != Double.MAX_VALUE || s.stop() == last && !g.halted) {
                break;
            }

            double go = Math.max(now + 20.0, s.t0());
            if (g.halted && darkSince >= 0L) {
                go = Math.max(go, darkSince + RESERVE);
            }

            if (s.stop() == b) {
                go = Math.max(go, s.t0() + c.borderMin * 20.0 + 20.0);
            }

            for (RailRun a : ahead) {
                double at = s.stop() < 0 ? s.d0() + len + 600.0 : sd[Math.min(last, s.stop() + 1)] + 5.0 + len;
                go = Math.max(go, gone(a, at, c));
            }

            g.resume(go, sd, dwell, c, s.stop() >= 0 && s.stop() != b ? 6.2 : 0.0);
        }

        return g;
    }

    static int borderStop(int dir) {
        RailRoute.Stop[] st = line.route.stops(dir);

        for (int i = 0; i < st.length; i++) {
            if (st[i].kind() == 2) {
                return i;
            }
        }

        return -1;
    }

    private static void border(RailConfig c, long now) {
        for (RailRun r : line.runs.values()) {
            if (!r.cancelled && !r.halted && r.waiting(now)) {
                RailRun.Seg s = r.seg(now);
                if (atControl(r, now) && (now - s.t0()) / 20.0 >= c.borderMin && RailBorder.cleared(r, now) && clear(r, s.stop(), now)) {
                    r.resume(now, line.stopD(r.dir), dwellOf(r, c), c, 0.0);
                    dirty = true;
                }
            }
        }
    }

    private static void signals(RailConfig c, long now) {
        double closeAt = 114.0;

        for (RailRun r : line.runs.values()) {
            if (!r.cancelled && !r.halted) {
                if (now < r.appear() && r.appear() - now <= 20.0 && !originFree(r, now)) {
                    // прогноз ошибся: место у платформы ещё занято
                    r.shift(100.0);
                    dirty = true;
                } else {
                    RailRun.Seg s = r.seg(now);
                    if (s != null && !(now < s.t0()) && s.stop() >= 0 && s.hold()) {
                        int i = s.stop();
                        if (i < line.route.stops.length - 1 && line.route.stops(r.dir)[i].kind() != 2) {
                            boolean free = clear(r, i, now) && (!r.express || i != 0 || expressGo(r, c, now));
                            if (r.waiting(now)) {
                                if (free) {
                                    r.signal = false;
                                    r.resume(now, line.stopD(r.dir), dwellOf(r, c), c, 6.2);
                                    dirty = true;
                                }
                            } else if (!free && now >= s.t1() - closeAt && now < s.t1() - closeAt + 20.0) {
                                r.hold(now);
                                dirty = true;
                            }
                        }
                    }
                }
            }
        }
    }

    static boolean clear(RailRun r, int i, long now) {
        double[] sd = line.stopD(r.dir);
        if (i + 1 >= sd.length) {
            return true;
        }

        double len = line.trainLen();

        for (RailRun o : line.runs.values()) {
            if (o != r && o.dir == r.dir && active(o, now)) {
                double head = o.d(now);
                if (head > sd[i] + 0.5 && head - len < sd[i + 1] + 5.0) {
                    return false;
                }
            }
        }

        return true;
    }

    static boolean originFree(RailRun r, long now) {
        double[] sd = line.stopD(r.dir);
        double len = line.trainLen();

        for (RailRun o : line.runs.values()) {
            if (o != r && o.dir == r.dir && active(o, now) && o.d(now) - len < sd[0] + 5.0) {
                return false;
            }
        }

        return true;
    }

    private static void depot(MinecraftServer server, long now) {
        if (now % 20L == 5L) {
            int last = line.route.stops.length - 1;
            Iterator<RailRun> it = line.runs.values().iterator();

            while (it.hasNext()) {
                RailRun r = it.next();
                if (!r.cancelled && r.parked(now, last)) {
                    boolean needed = false;

                    for (RailRun o : line.runs.values()) {
                        needed |= o != r && o.dir == r.dir && !o.cancelled && o.stop(now) == last - 1;
                        needed |= o != r
                            && o.dir == r.dir
                            && !o.cancelled
                            && now >= o.appear()
                            && !o.parked(now, last)
                            && o.d(now) > (o.express ? line.stopD(o.dir)[last] - 2500.0 : line.stopD(o.dir)[last - 1] + 1.0);
                    }

                    MetroLine.Pose p = line.pose(r.dir, r.id, 1, now);
                    boolean watched = server == null;

                    if (server != null) {
                        for (ServerPlayer pl : server.overworld().players()) {
                            watched |= pl.distanceToSqr(p.x(), p.y(), p.z()) < 5184.0;
                        }
                    }

                    if (!watched || needed) {
                        RETIRED.add(RailLine.key(r.dir, r.id));
                        it.remove();
                        dirty = true;
                    }
                }
            }
        }
    }

    /** Свет пропал — поезда встают; через {@link #RESERVE} тиков едут на резервной подстанции, даже если города без света. */
    private static void blackout(MinecraftServer server, RailConfig c, long now) {
        boolean out = DtekService.outageNow(server);
        darkSince = out ? (darkSince < 0L ? now : darkSince) : -1L;
        boolean off = out && now - darkSince < RESERVE;
        current(c, now, off);
        if (off != outage) {
            outage = off;
            for (ServerPlayer p : riders(server)) {
                ModChat.send(
                    p,
                    tag(
                        off
                            ? "Уважаемые пассажиры! Нет напряжения, поезд стоит. Не позже чем через минуту включат резервную подстанцию."
                            : out ? "Включена резервная подстанция. Поезд продолжает движение." : "Подача электроэнергии восстановлена. Поезд продолжает движение."
                    )
                );
            }

            Messenger.post(
                server,
                4,
                off
                    ? "Отключение электроэнергии: поезда стоят, пока не включат резервную подстанцию (до минуты). Следите за табло."
                    : out ? "Поезда поехали на резервной подстанции." : "Электроэнергию дали — движение поездов восстановлено."
            );
        }
    }

    /** Нет тока — встают все, кто на линии; дали — каждый снова слушает светофор, границу и дистанцию. */
    private static void current(RailConfig c, long now, boolean off) {
        int last = line.route.stops.length - 1;
        for (RailRun r : line.runs.values()) {
            if (!active(r, now) || r.parked(now, last) || r.halted == off) {
                continue;
            }

            dirty = true;
            if (off) {
                r.halt(now, c);
                continue;
            }

            r.halted = false;
            int stop = r.stop(now);
            if (stop == last) {
                r.resume(now, line.stopD(r.dir), dwellOf(r, c), c, 8.0);
            } else if (stop < 0) {
                r.gap = true;
            }
        }
    }

    /**
     * Для проверки: прогнать движение поездов на много тиков вперёд с отключениями света и вернуть всё странное —
     * столкновения, поезда, стоящие дольше положенного, и время на табло, которое не идёт.
     */
    public static List<String> debugTraffic(int ticks, long rnd, boolean lights) {
        List<String> bad = new ArrayList<>();
        if (line == null) {
            bad.add("нет линии");
            return bad;
        }

        RailLine keepLine = line;
        MinecraftServer keepServer = server;
        LongOpenHashSet keepRetired = new LongOpenHashSet(RETIRED);
        boolean keepOut = outage;
        long keepDark = darkSince;
        boolean keepDirty = dirty;
        RailConfig c = RailConfig.get();
        Random rng = new Random(rnd);
        int arrived = 0;
        int off = 0;
        int cancelled = 0;
        double worst = 0.0;
        double slowest = 0.0;
        try {
            line = new RailLine(keepLine.route, keepLine.cars);
            server = null;
            RETIRED.clear();
            outage = false;
            darkSince = -1L;
            int last = line.route.stops.length - 1;
            long outEnd = -1L;
            Map<Long, double[]> still = new HashMap<>();
            java.util.Set<Long> home = new HashSet<>();
            java.util.Set<Long> gone = new HashSet<>();
            for (long now = 1000000L; now < 1000000L + ticks && bad.size() < 12; now++) {
                schedule(c, now);
                if (lights && outEnd < now && rng.nextInt(4000) == 0) {
                    // и моргание на пару секунд, и долгое отключение
                    outEnd = now + (rng.nextInt(3) == 0 ? 20 + rng.nextInt(500) : 1000 + rng.nextInt(9000));
                    off++;
                }

                boolean out = now < outEnd;
                darkSince = out ? (darkSince < 0L ? now : darkSince) : -1L;
                current(c, now, out && now - darkSince < RESERVE);
                traffic(c, now);
                if (now % 20L != 0L) {
                    continue;
                }

                for (RailRun r : line.runs.values()) {
                    long key = RailLine.key(r.dir, r.id);
                    if (r.cancelled) {
                        if (gone.add(key)) {
                            cancelled++;
                        }

                        continue;
                    }

                    if (!active(r, now)) {
                        continue;
                    }

                    if (r.parked(now, last)) {
                        if (home.add(key)) {
                            arrived++;
                            worst = Math.max(worst, (r.arrival(last) - r.plan[last]) / 20.0);
                        }

                        continue;
                    }

                    double d = r.d(now);
                    double[] st = still.computeIfAbsent(key, k -> new double[]{-1.0, 0.0});
                    if (d > st[0] + 0.01) {
                        st[0] = d;
                        st[1] = now;
                    }

                    double sec = (now - st[1]) / 20.0;
                    slowest = Math.max(slowest, sec);
                    if (sec > 240.0) {
                        bad.add("№" + r.id + "/" + r.dir + " стоит " + (int)sec + " с на " + (int)d + " (станция " + r.stop(now) + ", ток " + r.halted + ", дистанция " + r.gap + ")");
                        st[1] = now;
                    }

                    for (RailRun o : line.runs.values()) {
                        if (o != r && o.dir == r.dir && active(o, now) && o.d(now) >= d && o.d(now) - line.trainLen() < d - 0.5) {
                            bad.add("№" + r.id + " въехал в №" + o.id + "/" + r.dir + " на " + (int)d + " из " + (int)line.stopD(r.dir)[last]);
                        }
                    }
                }
            }

            // табло: время до отправления с первой станции обязано уменьшаться
            for (RailRun r : line.runs.values()) {
                if (!r.cancelled && r.eta.length != last + 1) {
                    bad.add("№" + r.id + ": нет прогноза");
                }
            }
        } finally {
            line = keepLine;
            server = keepServer;
            RETIRED.clear();
            RETIRED.addAll(keepRetired);
            outage = keepOut;
            darkSince = keepDark;
            dirty = keepDirty;
        }

        bad.add(0, "за " + ticks / 1200 + " мин: доехало " + arrived + ", снято " + cancelled + ", отключений " + off + ", худшее опоздание " + (int)worst + " с, дольше всего стоял " + (int)slowest + " с");
        return bad;
    }

    private static void trains(MinecraftServer server, ServerLevel level, long now) {
        STANDS.values().removeIf(Entity::isRemoved);
        List<ServerPlayer> players = new ArrayList<>();

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() == level && !p.isSpectator()) {
                players.add(p);
            }
        }

        Set<Long> live = new HashSet<>();

        for (RailRun r : line.runs.values()) {
            if (!r.cancelled && !(now < r.appear()) && !(now >= r.end())) {
                double head = r.d(now);
                boolean parked = r.parked(now, line.route.stops.length - 1);

                for (int c = 0; c < line.cars; c++) {
                    MetroLine.Pose pose = line.poseAt(r.dir, RailLine.carCenter(head, c));
                    long key = carKey(r.dir, r.id, c);
                    RailCarEntity e = CARS.get(key);
                    if (e != null && e.isRemoved()) {
                        CARS.remove(key);
                        e = null;
                    }

                    if (parked && e != null) {
                        for (MetroStandEntity st : STANDS.values()) {
                            if (st.track() == r.dir && st.train() == r.id && st.car() == c && st.isVehicle()) {
                                st.ejectPassengers();
                            }
                        }

                        if (e.isVehicle()) {
                            e.ejectPassengers();
                        }
                    }

                    boolean want = false;

                    for (ServerPlayer p : players) {
                        double dx = p.getX() - pose.x();
                        double dz = p.getZ() - pose.z();
                        if (dx * dx + dz * dz < 25600.0 && Math.abs(p.getY() - pose.y()) < 80.0) {
                            want = true;
                            break;
                        }
                    }

                    want = want && level.isPositionEntityTicking(BlockPos.containing(pose.x(), pose.y() + 1.0, pose.z()));
                    if (want) {
                        live.add(key);
                    }

                    if (want && e == null) {
                        RailCarEntity car = ModEntities.RAIL_CAR.create(level, EntitySpawnReason.TRIGGERED);
                        if (car != null) {
                            car.setup(r.dir, r.id, c);
                            car.snapTo(pose.x(), pose.y(), pose.z(), pose.yaw(), pose.pitch());
                            level.addFreshEntity(car);
                            CARS.put(key, car);
                        }
                    } else if (!want && e != null && !hasWalkers(e)) {
                        RailPassengers.dropRiders(e);
                        if (!e.isVehicle()) {
                            e.discard();
                            CARS.remove(key);
                        }
                    }
                }
            }
        }

        Iterator<java.util.Map.Entry<Long, RailCarEntity>> it = CARS.entrySet().iterator();

        while (it.hasNext()) {
            java.util.Map.Entry<Long, RailCarEntity> e = it.next();
            if (!live.contains(e.getKey())) {
                RailCarEntity car = e.getValue();
                RailRun r = line.run(car.track(), car.train());
                if (r == null || now >= r.end() || r.cancelled) {
                    for (MetroStandEntity st : STANDS.values()) {
                        if (st.track() == car.track() && st.train() == car.train() && st.car() == car.car()) {
                            st.ejectPassengers();
                        }
                    }

                    RailPassengers.dropRiders(car);
                    car.ejectPassengers();
                    car.discard();
                    it.remove();
                }
            }
        }
    }

    private static boolean hasWalkers(RailCarEntity car) {
        for (MetroStandEntity st : STANDS.values()) {
            if (!st.isRemoved() && st.track() == car.track() && st.train() == car.train() && st.car() == car.car() && st.isVehicle()) {
                return true;
            }
        }

        return false;
    }

    static long carKey(int dir, int id, int car) {
        return RailLine.key(dir, id) << 4 | car;
    }

    static boolean claim(RailCarEntity car) {
        long key = carKey(car.track(), car.train(), car.car());
        RailCarEntity other = CARS.get(key);
        if (other == car) {
            return true;
        }

        if (other == null || other.isRemoved()) {
            CARS.put(key, car);
            return true;
        }

        if (car.isVehicle()) {
            return true;
        }

        car.discard();
        return false;
    }

    static void registerStand(MetroStandEntity st) {
        STANDS.putIfAbsent(st.getId(), st);
    }

    static List<ServerPlayer> riders(MinecraftServer server) {
        List<ServerPlayer> out = new ArrayList<>();

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.getVehicle() instanceof RailCarEntity || p.getVehicle() instanceof RailStandEntity) {
                out.add(p);
            }
        }

        return out;
    }

    public static int debugRun(MinecraftServer server, int dir, double inSeconds) {
        return debugRun(server, dir, inSeconds, false);
    }

    public static int debugRun(MinecraftServer server, int dir, double inSeconds, boolean express) {
        if (line == null) {
            return -1;
        }

        RailConfig c = RailConfig.get();
        long now = server.overworld().getGameTime();
        int id = extra++;
        Set<Long> busy = new HashSet<>();

        for (ServerPlayer p : riders(server)) {
            if (p.getVehicle() instanceof RailCarEntity rc) {
                busy.add(RailLine.key(rc.track(), rc.train()));
            } else if (p.getVehicle() instanceof RailStandEntity rs) {
                busy.add(RailLine.key(rs.track(), rs.train()));
            }
        }

        line.runs.values().removeIf(o -> o.dir == dir && !busy.contains(RailLine.key(o.dir, o.id)) && o.appear() < now + 6000L);

        for (long k = Math.max(0L, now / c.intervalTicks() - 3L); k <= now / c.intervalTicks() + 3L; k++) {
            RETIRED.add(RailLine.key(dir, (int)k));
        }

        RailRun r = new RailRun(id, dir, now + (long)(inSeconds * 20.0));
        r.vlim = line.legVmax(dir, c);
        r.express = express;
        double[] stopD = line.stopD(dir);
        r.segs.add(new RailRun.Seg(now, r.depart, stopD[0], 0.0, 0.0, 0, true));
        r.planFrom(r.depart, stopD[0], 0.0, 1, stopD, dwellOf(r, c), c);
        line.runs.put(RailLine.key(dir, id), r);
        dirty = true;
        return id;
    }

    public static RailRun debugNewRun(int dir, int k) {
        return line == null ? null : newRun(dir, k, depart(dir, k, RailConfig.get()), RailConfig.get());
    }

    public static int debugRunAtBorder(MinecraftServer server, int dir) {
        int id = debugRun(server, dir, 600.0);
        if (id < 0) {
            return id;
        }

        RailRun r = line.runs.get(RailLine.key(dir, id));
        long now = server.overworld().getGameTime();
        int k = borderStop(dir);
        r.segs.clear();
        r.segs.add(new RailRun.Seg(now, Double.MAX_VALUE, line.stopD(dir)[k], 0.0, 0.0, k, false));
        dirty = true;
        return id;
    }

    public static int[] debugPair(MinecraftServer server, int dir, double inSeconds, double gap) {
        int a = debugRun(server, dir, inSeconds);
        if (a < 0) {
            return null;
        }

        RailConfig c = RailConfig.get();
        long now = server.overworld().getGameTime();
        int id = extra++;
        long depart = now + (long)((inSeconds + gap) * 20.0);
        RailRun r = new RailRun(id, dir, depart);
        r.vlim = line.legVmax(dir, c);
        double[] stopD = line.stopD(dir);
        long appear = Math.max(now + 40L, depart - 20L * (long)c.dwell);
        r.segs.add(new RailRun.Seg(appear, depart, stopD[0], 0.0, 0.0, 0, true));
        r.planFrom(depart, stopD[0], 0.0, 1, stopD, line.dwell(dir, c), c);
        line.runs.put(RailLine.key(dir, id), r);
        dirty = true;
        return new int[]{a, id};
    }

    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        RailLine l = level.isClientSide() ? RailCarEntity.clientRail.get() : line;
        if (l != null && hand == InteractionHand.MAIN_HAND) {
            BlockPos pos = hit.getBlockPos();
            RailRoute.Stop home = l.route.stops[0];
            double[] c = l.route.at(home.s());
            if (!(Math.abs(pos.getX() - c[0]) > 40.0) && !(Math.abs(pos.getZ() - c[2]) > 40.0)) {
                double[] f = l.route.dir(home.s());
                double dx = pos.getX() + 0.5 - c[0];
                double dz = pos.getZ() + 0.5 - c[2];
                int a = (int)Math.floor(dx * f[0] + dz * f[1]);
                int w = (int)Math.floor(dx * -f[1] + dz * f[0] - 10.0);
                int top = RailBuilder.platTop(c[1]);
                if (!RailStations.kassa(a, w, pos.getY() - top)) {
                    return InteractionResult.PASS;
                }

                if (player instanceof ServerPlayer sp) {
                    BankService.sync(sp, true, null, "RAIL");
                }

                return InteractionResult.SUCCESS;
            } else {
                return InteractionResult.PASS;
            }
        } else {
            return InteractionResult.PASS;
        }
    }

    public static String deadZone(BlockPos pos) {
        RailLine l = line;
        if (l == null) {
            return null;
        } else {
            RailRoute r = l.route;
            int k = r.nearest(pos.getX() + 0.5, pos.getZ() + 0.5, -1, 0);
            double[] a = r.at(k);
            double off = Math.hypot(a[0] - pos.getX() - 0.5, a[2] - pos.getZ() - 0.5);
            if (k > r.tunnelFrom && k < r.tunnelTo && off < 12.0 && pos.getY() < a[1] + 12.0) {
                return "Тоннель — нет сети";
            } else {
                return k > r.forestFrom + 60 && k < r.forestTo - 60 && off < r.corridor ? "Лес у железной дороги — нет сети" : null;
            }
        }
    }

    public static Map<Long, RailCarEntity> debugCars() {
        return CARS;
    }

    public static String debugWalkIn(ServerPlayer p) {
        return TrainBoarding.debugWalkIn(p, CARS.values());
    }

    public static long debugCarKey(int dir, int id, int car) {
        return carKey(dir, id, car);
    }
}

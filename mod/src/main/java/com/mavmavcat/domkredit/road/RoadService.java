package com.mavmavcat.domkredit.road;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.server.level.TicketType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import com.mavmavcat.domkredit.ChunkReady;
import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.net.RoadNetPayload;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

public final class RoadService {
    private static CompletableFuture<RoadPlanner> planning;
    private static CompletableFuture<RoadUpgrade.Result> upgrading;
    /** Поиск охранных зон для сетей из старых сохранений (там их ещё нет). */
    private static CompletableFuture<List<int[]>> zoning;
    private static String upgradeLog = "";
    private static Long2ObjectOpenHashMap<RoadService.Work> index;
    private static final LongArrayFIFOQueue QUEUE = new LongArrayFIFOQueue();
    private static final LongOpenHashSet QUEUED = new LongOpenHashSet();
    private static int sentVersion = -1;
    private static byte[] encoded;
    private static List<int[]> houses = List.of();
    private static long housesAt = -1L;
    private static String planLog = "";
    private static long planStarted;
    private static long planMillis = -1L;
    private static int builtChunks;
    private static final Long2ObjectOpenHashMap<Long2IntOpenHashMap> FOOT = new Long2ObjectOpenHashMap<>();
    private static Long2ObjectOpenHashMap<RoadService.Work> footIndex;
    private static RoadNet footNet;
    private static final Set<Integer> STAIRS_CHECKED = new HashSet<>();
    /** Достройка в фоне: что осталось (ближние к посёлку первыми) и какие чанки сейчас подгружаем. */
    private static TicketType ticket;
    private static final LongArrayList ORDER = new LongArrayList();
    private static int orderPos;
    private static Object orderOf;
    private static final LongOpenHashSet LOADING = new LongOpenHashSet();
    private static int doneCache;
    private static int doneSize = -1;
    private static Object doneOf;

    private RoadService() {
    }

    public static void init() {
        ticket = Registry.register(BuiltInRegistries.TICKET_TYPE, DomKredit.id("road_build"), new TicketType(0L, 2));
    }

    /** Сколько наносекунд тика можно тратить на стройку дорог (оригинал 8 мс, на телефоне меньше). */
    private static final long BUILD_BUDGET_NS = com.mavmavcat.domkredit.mobile.MobileConfig.get()
        .budgetNs(8000000L, com.mavmavcat.domkredit.mobile.MobileConfig.get().roadBudgetMs);

    public static boolean enabled() {
        return RoadConfig.get().enabled;
    }

    public static void onStart(MinecraftServer server) {
        RoadConfig.reload();
        reset();
        if (enabled()) {
            RoadNet net = RoadNet.get(server);
            if (!net.ready) {
                startPlanning(server);
            } else if (net.format < 2) {
                upgrading = RoadUpgrade.start(server.overworld(), net, houseBoxes(server));
                planStarted = System.currentTimeMillis();
            } else if (net.decor < 2) {
                upgrading = RoadUpgrade.start(server.overworld(), net, houseBoxes(server), false);
                planStarted = System.currentTimeMillis();
            } else {
                reindex(net);
            }
        }
    }

    public static void onStop(MinecraftServer server) {
        reset();
    }

    private static void reset() {
        wasSettled = false;
        RoadPlaces.reset();
        AccessRoads.reset();
        zoning = null;
        Zones.setActive(List.of());
        STAIRS_CHECKED.clear();
        ORDER.clear();
        orderPos = 0;
        orderOf = null;
        LOADING.clear();
        doneSize = -1;
        doneOf = null;
        planning = null;
        upgrading = null;
        upgradeLog = "";
        index = null;
        QUEUE.clear();
        QUEUED.clear();
        sentVersion = -1;
        encoded = null;
        houses = List.of();
        housesAt = -1L;
        planLog = "";
        planMillis = -1L;
        builtChunks = 0;
    }

    private static void startPlanning(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos spawn = level.getRespawnData().pos();
        planStarted = System.currentTimeMillis();
        planning = RoadPlanner.start(level, RoadConfig.get(), houseBoxes(server), spawn);
    }

    public static List<int[]> houseBoxes(MinecraftServer server) {
        List<int[]> out = new ArrayList<>();
        BankData data = BankData.get(server);
        ServerLevel level = server.overworld();

        for (BankData.OwnedHouse h : data.houses) {
            if (h.placed && h.dimension.equals("minecraft:overworld")) {
                BoundingBox b = BuildManager.bounds(BuildManager.blueprintOf(level, h), h.origin, h.rotation);
                out.add(new int[]{b.minX(), b.minZ(), b.maxX(), b.maxZ()});
            }
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.min != null && s.max != null && s.dimension.equals("minecraft:overworld")) {
                out.add(new int[]{s.min.getX(), s.min.getZ(), s.max.getX(), s.max.getZ()});
            }
        }

        int[] station = com.mavmavcat.domkredit.grid.GridService.box(server);
        if (station != null) {
            out.add(station);
        }

        int[] police = com.mavmavcat.domkredit.law.PoliceHouse.box(server);
        if (police != null) {
            out.add(police);
        }

        int[] rada = com.mavmavcat.domkredit.law.Rada.box(server);
        if (rada != null) {
            out.add(rada);
        }

        return out;
    }

    private static List<int[]> houses(MinecraftServer server) {
        long now = server.getTickCount();
        if (housesAt < 0L || now - housesAt > 600L) {
            houses = houseBoxes(server);
            housesAt = now;
        }

        return houses;
    }

    public static int footprint(int x, int z) {
        Long2ObjectOpenHashMap<RoadService.Work> idx = index;
        RoadNet net = footNet;
        if (idx != null && net != null) {
            if (footIndex != idx) {
                FOOT.clear();
                footIndex = idx;
            }

            long ck = ChunkPos.asLong(x >> 4, z >> 4);
            Long2IntOpenHashMap cells = FOOT.get(ck);
            if (cells == null) {
                cells = footCells(net, idx.get(ck), x >> 4, z >> 4);
                FOOT.put(ck, cells);
            }

            return cells.getOrDefault(BlockPos.asLong(x, 0, z), -1);
        } else {
            return -1;
        }
    }

    public static boolean protects(int x, int y, int z) {
        int f = footprint(x, z);
        if (f >= 0 && (f & 3) <= 1) {
            int top = (f >> 2) / 2;
            return y >= top - 3 && y <= top + 5;
        } else {
            return false;
        }
    }

    private static Long2IntOpenHashMap footCells(RoadNet net, RoadService.Work w, int cx, int cz) {
        Long2IntOpenHashMap out = new Long2IntOpenHashMap();
        out.defaultReturnValue(-1);
        if (w == null) {
            return out;
        }

        it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap dist = new it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap();
        int x0 = cx << 4;
        int z0 = cz << 4;

        for (Entry<Integer, int[]> en : w.ranges.entrySet()) {
            RoadNet.Edge e = net.edge(en.getKey());
            if (e != null) {
                double half = e.width() / 2.0;
                double reach = half + 10.5;

                e.rays(en.getValue()[0], Math.min(e.n() - 1, en.getValue()[1]), reach, (i, px, pz, nx, nz) -> {
                    if (e.kind[i] == 3) {
                        return;
                    }

                    for (double o = -reach; o <= reach + 1.0E-6; o += 0.35) {
                        int x = (int)Math.floor(px + nx * o);
                        int z = (int)Math.floor(pz + nz * o);
                        if (x >= x0 && x <= x0 + 15 && z >= z0 && z <= z0 + 15) {
                            double a = Math.abs(o);
                            int role = a <= half ? 0 : (a <= half + 2.5 ? 1 : 2);
                            long k = BlockPos.asLong(x, 0, z);
                            int cur = out.get(k);
                            double near = Math.hypot(x + 0.5 - px, z + 0.5 - pz);
                            if (cur < 0 || role < (cur & 3) || role == (cur & 3) && near < dist.get(k)) {
                                out.put(k, e.ys[i] << 2 | role);
                                dist.put(k, near);
                            }
                        }
                    }
                });
            }
        }

        for (RoadNet.Node n : w.nodes) {
            int[] b = RoadPlaces.bounds(net, n);
            if (b != null) {
                for (int x = Math.max(b[0], x0); x <= Math.min(b[2], x0 + 15); x++) {
                    for (int z = Math.max(b[1], z0); z <= Math.min(b[3], z0 + 15); z++) {
                        long k = BlockPos.asLong(x, 0, z);
                        if (out.get(k) < 0) {
                            out.put(k, n.y * 2 << 2 | 1);
                        }
                    }
                }
            }
        }

        return out;
    }

    static void reindex(RoadNet net) {
        footNet = net;
        Zones.setActive(net.zones);
        Long2ObjectOpenHashMap<RoadService.Work> idx = new Long2ObjectOpenHashMap<>();

        for (RoadNet.Edge e : net.edges) {
            double r = e.width() / 2.0 + 10.5;

            for (int i = 0; i < e.n(); i++) {
                int c0x = (int)Math.floor((e.xs[i] - r) / 16.0);
                int c1x = (int)Math.floor((e.xs[i] + r) / 16.0);
                int c0z = (int)Math.floor((e.zs[i] - r) / 16.0);
                int c1z = (int)Math.floor((e.zs[i] + r) / 16.0);

                for (int cx = c0x; cx <= c1x; cx++) {
                    for (int cz = c0z; cz <= c1z; cz++) {
                        RoadService.Work w = idx.computeIfAbsent(ChunkPos.asLong(cx, cz), kx -> new RoadService.Work());
                        int ii = i;
                        w.ranges.merge(e.id, new int[]{i, i}, (a, bx) -> new int[]{Math.min(a[0], ii), Math.max(a[1], ii)});
                    }
                }
            }
        }

        for (RoadNet.Node n : net.nodes) {
            int[] b = RoadPlaces.bounds(net, n);
            if (b != null) {
                for (int cx = b[0] >> 4; cx <= b[2] >> 4; cx++) {
                    for (int cz = b[1] >> 4; cz <= b[3] >> 4; cz++) {
                        idx.computeIfAbsent(ChunkPos.asLong(cx, cz), kx -> new RoadService.Work()).nodes.add(n);
                    }
                }
            }
        }

        for (RoadNet.Sign s : net.signs) {
            idx.computeIfAbsent(ChunkPos.asLong(s.x >> 4, s.z >> 4), kx -> new RoadService.Work()).signs.add(s);
        }

        for (long k : net.legacy) {
            idx.computeIfAbsent(k, kk -> new RoadService.Work());
        }

        index = idx;
    }

    public static void onChunkLoad(ServerLevel level, LevelChunk chunk) {
        if (index != null && level == level.getServer().overworld()) {
            LongOpenHashSet built = RoadNet.get(level.getServer()).built;
            ChunkReady.loaded(chunk.getPos().toLong(), k -> index.containsKey(k) && !built.contains(k), QUEUED, QUEUE);
        }
    }

    private static void enqueue(MinecraftServer server, long k) {
        if (index != null && index.containsKey(k) && !RoadNet.get(server).built.contains(k) && QUEUED.add(k)) {
            QUEUE.enqueue(k);
        }
    }

    private static void enqueueLoaded(MinecraftServer server) {
        ServerLevel level = server.overworld();

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() == level) {
                int pcx = p.blockPosition().getX() >> 4;
                int pcz = p.blockPosition().getZ() >> 4;

                for (int dx = -12; dx <= 12; dx++) {
                    for (int dz = -12; dz <= 12; dz++) {
                        if (level.hasChunk(pcx + dx, pcz + dz)) {
                            enqueue(server, ChunkPos.asLong(pcx + dx, pcz + dz));
                        }
                    }
                }
            }
        }
    }

    public static void tick(MinecraftServer server) {
        if (enabled()) {
            if (planning != null && planning.isDone()) {
                applyPlan(server);
            }

            RoadNet net = RoadNet.get(server);
            if (net.ready) {
                if (upgrading != null) {
                    if (!upgrading.isDone()) {
                        return;
                    }

                    applyUpgrade(server, net);
                }

                if (index == null) {
                    reindex(net);
                    enqueueLoaded(server);
                }

                zones(server, net);
                if (!settled(server)) {
                    return;
                }

                if (!wasSettled) {
                    wasSettled = true;
                    enqueueLoaded(server);
                }

                if (server.getTickCount() % 100 == 37) {
                    sweep(server, net);
                }

                buildQueued(server, net);
                if (server.getTickCount() % 5 == 2) {
                    complete(server, net);
                }

                if (server.getTickCount() % 40 == 11) {
                    sweepLitter(server);
                }

                if (net.legacy.isEmpty() && (!net.old.isEmpty() || net.nodes.stream().anyMatch(RoadNet.Node::moved))) {
                    net.old.clear();

                    for (RoadNet.Node n : net.nodes) {
                        n.ofx = Integer.MIN_VALUE;
                    }

                    net.setDirty();
                    index = null;
                }

                AccessRoads.tick(server, net);
                if (server.getTickCount() % 100 == 63) {
                    quarryStairs(server, net);
                }

                if (sentVersion != net.version) {
                    sentVersion = net.version;
                    encoded = net.encode();

                    for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                        ServerPlayNetworking.send(p, new RoadNetPayload(encoded));
                    }
                }
            }
        }
    }

    /** Старая сеть без охранных зон: находим деревни и постройки в фоне и дальше их берегём. */
    private static void zones(MinecraftServer server, RoadNet net) {
        if (net.zoned) {
            return;
        }

        if (zoning == null) {
            ServerLevel level = server.overworld();
            int x = net.hubX;
            int z = net.hubZ;
            int r = RoadConfig.get().radius + 500;
            zoning = CompletableFuture.supplyAsync(() -> Zones.find(level, x, z, r), RoadPlanner.EXEC);
        } else if (zoning.isDone()) {
            try {
                net.zones.clear();
                net.zones.addAll(zoning.join());
            } catch (RuntimeException e) {
                planLog = planLog + "; ошибка поиска зон: " + e;
            }

            zoning = null;
            net.zoned = true;
            net.setDirty();
            Zones.setActive(net.zones);
        }
    }

    /** Охранные зоны известны (метро и электричка проектируются только после этого). */
    public static boolean zonesReady(MinecraftServer server) {
        RoadNet net = RoadNet.get(server);
        return net.ready && net.zoned;
    }

    private static void applyUpgrade(MinecraftServer server, RoadNet net) {
        RoadUpgrade.Result r;
        try {
            r = upgrading.join();
        } catch (RuntimeException e) {
            upgradeLog = "ошибка пересчёта: " + e;
            upgrading = null;
            net.format = 2;
            return;
        }

        upgrading = null;
        int straightened = 0;

        for (RoadNet.Edge e : net.edges) {
            float[][] g = r.geom().get(e.id);
            short[] ys = r.ys().get(e.id);
            byte[] kind = r.kind().get(e.id);
            if (g != null && ys != null && kind != null && ys.length == g[0].length && kind.length == g[0].length) {
                RoadNet.Edge o = new RoadNet.Edge();
                o.id = e.id;
                o.a = e.a;
                o.b = e.b;
                o.cls = e.cls;
                o.xs = e.xs;
                o.zs = e.zs;
                o.ys = e.ys;
                o.kind = e.kind;
                net.old.add(o);
                e.xs = g[0];
                e.zs = g[1];
                e.ys = ys;
                e.kind = kind;
                straightened++;
            } else if (ys != null && kind != null && ys.length == e.n() && kind.length == e.n()) {
                e.ys = ys;
                e.kind = kind;
            }
        }

        for (RoadNet.Node n : net.nodes) {
            int[] f = r.places().get(n.id);
            if (f != null && (f[0] != n.fx || f[1] != n.fy || f[2] != n.fz)) {
                if (!n.moved()) {
                    n.ofx = n.fx;
                    n.ofy = n.fy;
                    n.ofz = n.fz;
                }

                n.fx = f[0];
                n.fy = f[1];
                n.fz = f[2];
            }
        }

        RoadSigns.compute(net, RoadConfig.get());
        net.legacy.addAll(net.built);

        for (RoadNet.Edge e : net.edges) {
            RoadNet.Node a = net.node(e.a);
            if (a != null && a.type == 7) {
                for (int i = 0; i < e.n(); i++) {
                    net.legacy.add(ChunkPos.asLong((int)Math.floor(e.xs[i]) >> 4, (int)Math.floor(e.zs[i]) >> 4));
                }
            }
        }

        net.built.clear();
        net.format = 2;
        net.decor = 2;
        net.version++;
        net.setDirty();
        upgradeLog = "сеть пересчитана за "
            + (System.currentTimeMillis() - planStarted)
            + " мс, выпрямлено дорог "
            + straightened
            + ", перестроить "
            + net.legacy.size()
            + " чанков";
        index = null;
    }

    private static void sweepLitter(MinecraftServer server) {
        ServerLevel level = server.overworld();

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() == level) {
                AABB box = p.getBoundingBox().inflate(40.0, 16.0, 40.0);

                for (ItemEntity it : level.getEntitiesOfClass(
                    ItemEntity.class,
                    box,
                    e -> e.getOwner() == null
                        && (RoadBuilder.litterItem(e.getItem()) || RoadBuilder.fallen(e.getItem()) || RoadBuilder.mobDrop(e.getItem()) && e.getAge() > 200)
                )) {
                    BlockPos under = BlockPos.containing(it.getX(), it.getY() - 0.2, it.getZ());
                    if (index != null
                        && index.containsKey(ChunkPos.asLong(under.getX() >> 4, under.getZ() >> 4))
                        && (roadSurface(level.getBlockState(under)) || roadSurface(level.getBlockState(under.below())))) {
                        it.discard();
                    }
                }
            }
        }
    }

    private static boolean roadSurface(BlockState s) {
        return s.is(Blocks.POLISHED_DEEPSLATE)
            || s.is(Blocks.POLISHED_DEEPSLATE_SLAB)
            || s.is(Blocks.SMOOTH_QUARTZ)
            || s.is(Blocks.SMOOTH_QUARTZ_SLAB)
            || s.is(Blocks.GRAVEL)
            || s.is(Blocks.ANDESITE_SLAB);
    }

    private static void quarryStairs(MinecraftServer server, RoadNet net) {
        ServerLevel level = server.overworld();

        for (RoadNet.Node n : net.nodes) {
            if (n.type == 5 && !STAIRS_CHECKED.contains(n.id)) {
                boolean ready = true;

                for (int dx = -12; dx <= 12 && ready; dx += 12) {
                    for (int dz = -12; dz <= 12 && ready; dz += 12) {
                        long k = ChunkPos.asLong(n.fx + dx >> 4, n.fz + dz >> 4);
                        ready = level.hasChunk(ChunkPos.getX(k), ChunkPos.getZ(k)) && (net.built.contains(k) || index == null || !index.containsKey(k));
                    }
                }

                if (ready) {
                    STAIRS_CHECKED.add(n.id);
                    RoadBuilder.Painter p = new RoadBuilder.Painter(level, n.fx - 12, n.fz - 12, n.fx + 12, n.fz + 12, houses(server));
                    RoadPlaces.quarryStairs(p, n);
                    p.finish();
                }
            }
        }
    }

    private static void sweep(MinecraftServer server, RoadNet net) {
        ServerLevel level = server.overworld();

        for (long k : index.keySet()) {
            if (!net.built.contains(k) && !QUEUED.contains(k) && ChunkReady.ready(level, k)) {
                enqueue(server, k);
            }
        }
    }

    /** Сколько процентов дорожной сети уже построено. */
    public static int progress(MinecraftServer server) {
        if (index == null || index.isEmpty()) {
            return 0;
        }

        LongOpenHashSet built = RoadNet.get(server).built;
        if (doneSize != built.size() || doneOf != index) {
            int n = 0;
            for (long k : index.keySet()) {
                if (built.contains(k)) {
                    n++;
                }
            }

            doneCache = n;
            doneSize = built.size();
            doneOf = index;
        }

        return doneCache >= index.size() ? 100 : (int)Math.min(99L, doneCache * 100L / index.size());
    }

    /**
     * Дальние дороги, до которых игрок ещё не доехал, достраиваются сами — понемногу и только после метро и электрички, чтобы
     * стройки не мешали друг другу. Если сервер телефона и так не успевает, новые куски не берём.
     */
    private static void complete(MinecraftServer server, RoadNet net) {
        ServerLevel level = server.overworld();
        if (!LOADING.isEmpty()) {
            for (it.unimi.dsi.fastutil.longs.LongIterator it = LOADING.iterator(); it.hasNext(); ) {
                long k = it.nextLong();
                if (net.built.contains(k) || !index.containsKey(k)) {
                    it.remove();
                    level.getChunkSource().removeTicketWithRadius(ticket, new ChunkPos(k), 1);
                } else if (!QUEUED.contains(k) && ChunkReady.ready(level, k)) {
                    enqueue(server, k);
                }
            }
        }

        if (progress(server) >= 100 || server.getPlayerList().getPlayers().isEmpty() && !com.mavmavcat.domkredit.debug.Audit.alone()) {
            return;
        }

        boolean others = com.mavmavcat.domkredit.metro.MetroService.finished(server) && com.mavmavcat.domkredit.rail.RailService.finished(server);
        boolean phone = com.mavmavcat.domkredit.mobile.MobileConfig.get().perfActive();
        if (!others || LOADING.size() >= (phone ? 1 : 3) || server.getAverageTickTimeNanos() > 42000000L) {
            return;
        }

        if (orderOf != index) {
            orderOf = index;
            orderPos = 0;
            ORDER.clear();
            for (long k : index.keySet()) {
                if (!net.built.contains(k)) {
                    ORDER.add(k);
                }
            }

            int hx = net.hubX >> 4;
            int hz = net.hubZ >> 4;
            ORDER.sort((a, b) -> Long.compare(far(a, hx, hz), far(b, hx, hz)));
        }

        while (orderPos < ORDER.size()) {
            long k = ORDER.getLong(orderPos++);
            if (!net.built.contains(k) && index.containsKey(k) && LOADING.add(k)) {
                level.getChunkSource().addTicketWithRadius(ticket, new ChunkPos(k), 1);
                return;
            }
        }

        // прошли весь список, а что-то осталось (перестройка вернула чанки) — ещё круг
        if (LOADING.isEmpty()) {
            orderOf = null;
        }
    }

    /** Ревизия: какие куски дорог не построены и почему (загружен ли чанк, готов ли, в очереди ли). */
    public static List<String> debugLeft(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        LongOpenHashSet built = RoadNet.get(server).built;
        for (long k : index.keySet()) {
            if (!built.contains(k) && out.size() < 20) {
                out.add((ChunkPos.getX(k) << 4) + "," + (ChunkPos.getZ(k) << 4) + " готов " + ChunkReady.ready(server.overworld(), k) + ", в очереди " + QUEUED.contains(k) + ", грузится " + LOADING.contains(k));
            }
        }

        return out;
    }

    private static long far(long k, int hx, int hz) {
        long dx = ChunkPos.getX(k) - hx;
        long dz = ChunkPos.getZ(k) - hz;
        return dx * dx + dz * dz;
    }

    private static void applyPlan(MinecraftServer server) {
        RoadPlanner plan;
        try {
            plan = planning.join();
        } catch (RuntimeException e) {
            planLog = "ошибка планирования: " + e;
            planning = null;
            return;
        }

        planning = null;
        planMillis = System.currentTimeMillis() - planStarted;
        RoadNet src = plan.result();
        RoadNet net = RoadNet.get(server);
        net.nodes.clear();
        net.nodes.addAll(src.nodes);
        net.edges.clear();
        net.edges.addAll(src.edges);
        net.signs.clear();
        net.signs.addAll(src.signs);
        net.zones.clear();
        net.zones.addAll(src.zones);
        net.zoned = src.zoned;
        net.hubX = src.hubX;
        net.hubY = src.hubY;
        net.hubZ = src.hubZ;
        net.seed = src.seed;
        net.nextNode = src.nextNode;
        net.nextEdge = src.nextEdge;
        net.format = 2;
        net.decor = 2;
        net.ready = true;
        RoadJoints.solve(net, new java.util.HashMap<>());
        if (!com.mavmavcat.domkredit.rail.RailConfig.get().enabled) {
            // без электрички сеть уже окончательная
            RoadJoints.viaducts(net, new java.util.HashMap<>(), new RoadTerrain(server.overworld()), new LongOpenHashSet());
        }

        net.version++;
        net.setDirty();
        planLog = plan.log.toString();
        reindex(net);
        enqueueLoaded(server);
    }

    private static boolean wasSettled;

    private static void buildQueued(MinecraftServer server, RoadNet net) {
        long start = System.nanoTime();
        int done = 0;
        ServerLevel level = server.overworld();
        int deferred = 0;

        while (!QUEUE.isEmpty() && done < 2 && deferred < 8 && System.nanoTime() - start < BUILD_BUDGET_NS) {
            long k = QUEUE.dequeueLong();
            QUEUED.remove(k);
            if (!net.built.contains(k)) {
                int cx = ChunkPos.getX(k);
                int cz = ChunkPos.getZ(k);
                if (ChunkReady.ready(level, k)) {
                    if (net.legacy.contains(k) && !level.areEntitiesLoaded(k)) {
                        enqueue(server, k);
                        deferred++;
                    } else {
                        RoadService.Work w = index.get(k);
                        if (w != null) {
                            BuildCleanup.run(
                                level,
                                cx,
                                cz,
                                () -> RoadBuilder.build(
                                    level, net, RoadConfig.get(), cx << 4, cz << 4, (cx << 4) + 15, (cz << 4) + 15, houses(server), w.ranges, w.nodes, w.signs
                                )
                            );
                        }

                        net.built.add(k);
                        com.mavmavcat.domkredit.grid.GridService.rebuilt(k);
                        net.setDirty();
                        builtChunks++;
                        done++;
                    }
                }
            }
        }
    }

    public static void buildAround(MinecraftServer server, int x, int z) {
        RoadNet net = ready(server);
        if (net != null && index != null && settled(server)) {
            ServerLevel level = server.overworld();

            for (int cx = (x >> 4) - 1; cx <= (x >> 4) + 1; cx++) {
                for (int cz = (z >> 4) - 1; cz <= (z >> 4) + 1; cz++) {
                    long k = ChunkPos.asLong(cx, cz);
                    level.getChunk(cx, cz);
                    RoadService.Work w = index.get(k);
                    if (w != null && !net.built.contains(k) && (!net.legacy.contains(k) || level.areEntitiesLoaded(k))) {
                        int bx = cx;
                        int bz = cz;
                        BuildCleanup.run(
                            level,
                            cx,
                            cz,
                            () -> RoadBuilder.build(
                                level, net, RoadConfig.get(), bx << 4, bz << 4, (bx << 4) + 15, (bz << 4) + 15, houses(server), w.ranges, w.nodes, w.signs
                            )
                        );
                        net.built.add(k);
                        com.mavmavcat.domkredit.grid.GridService.rebuilt(k);
                        net.setDirty();
                        builtChunks++;
                    }
                }
            }
        }
    }

    public static void rebuild(RoadNet net, LongOpenHashSet chunks) {
        for (long k : chunks) {
            if (net.built.remove(k)) {
                net.legacy.add(k);
            }
        }

        net.version++;
        net.setDirty();
        reindex(net);
    }

    /**
     * Сеть окончательная: сначала целиком проектируется всё (дороги → метро → электричка → подъезд к вокзалу → переезды),
     * и только потом дороги строятся — один раз. Раньше они строились сразу, а проект электрички потом менял им
     * высоты и трассы: оставались куски старого асфальта на столбах и дороги, не доходящие до развилки.
     */
    public static boolean settled(MinecraftServer server) {
        RoadNet net = RoadNet.get(server);
        com.mavmavcat.domkredit.rail.RailConfig rc = com.mavmavcat.domkredit.rail.RailConfig.get();
        return net.rail >= 3 || !rc.enabled || !com.mavmavcat.domkredit.rail.RailNet.get(server).failure.isEmpty() || !net.built.isEmpty();
    }

    /** Вызывается один раз, когда готовы переезды и подъезд к вокзалу. */
    public static void settle(RoadNet net) {
        net.rail = 3;
        RoadSigns.compute(net, RoadConfig.get());
        net.setDirty();
    }

    /** В этом чанке дорога ещё только будет построена. */
    public static boolean pending(MinecraftServer server, long k) {
        return waiting(server, ChunkPos.getX(k), ChunkPos.getZ(k));
    }

    /** Здесь проходит дорога или стоит её площадка. */
    public static boolean roadChunk(long k) {
        return index != null && index.containsKey(k);
    }

    static boolean waiting(MinecraftServer server, int cx, int cz) {
        long k = ChunkPos.asLong(cx, cz);
        return index != null && index.containsKey(k) && !RoadNet.get(server).built.contains(k);
    }

    public static boolean indexed() {
        return index != null;
    }

    public static void onJoin(ServerPlayer p) {
        if (encoded != null && enabled()) {
            ServerPlayNetworking.send(p, new RoadNetPayload(encoded));
        }
    }

    public static RoadNet ready(MinecraftServer server) {
        if (!enabled()) {
            return null;
        }

        RoadNet net = RoadNet.get(server);
        return net.ready ? net : null;
    }

    public static void debugDecorUpgrade(MinecraftServer server) {
        RoadNet net = RoadNet.get(server);
        net.decor = 1;
        upgrading = RoadUpgrade.start(server.overworld(), net, houseBoxes(server), false);
        planStarted = System.currentTimeMillis();
    }

    public static void debugUpgrade(MinecraftServer server) {
        RoadNet net = RoadNet.get(server);
        net.format = 1;
        upgrading = RoadUpgrade.start(server.overworld(), net, houseBoxes(server));
        planStarted = System.currentTimeMillis();
    }

    public static boolean debugUpgrading() {
        return upgrading != null;
    }

    public static String debugInfo(MinecraftServer server) {
        RoadNet net = RoadNet.get(server);
        return (upgradeLog.isEmpty() ? "" : upgradeLog + "; ")
            + "ready="
            + net.ready
            + ", planning "
            + (planning != null ? "идёт " + (System.currentTimeMillis() - planStarted) / 1000L + " с" : planMillis + " мс")
            + ", узлов "
            + net.nodes.size()
            + ", дорог "
            + net.edges.size()
            + ", знаков "
            + net.signs.size()
            + ", построено чанков "
            + builtChunks
            + ", в очереди "
            + QUEUE.size()
            + "; "
            + planLog;
    }

    public static String digest(RoadNet net) {
        long h = 1125899906842597L;

        for (RoadNet.Node n : net.nodes) {
            h = 31L * h + n.type;
            h = 31L * h + n.x;
            h = 31L * h + n.y;
            h = 31L * h + n.z;
            h = 31L * h + n.name.hashCode();
        }

        for (RoadNet.Edge e : net.edges) {
            h = 31L * h + e.a;
            h = 31L * h + e.b;
            h = 31L * h + e.cls;

            for (int i = 0; i < e.n(); i++) {
                h = 31L * h + Float.floatToIntBits(e.xs[i]);
                h = 31L * h + Float.floatToIntBits(e.zs[i]);
                h = 31L * h + e.ys[i];
            }
        }

        for (RoadNet.Sign g : net.signs) {
            h = 31L * h + g.kind;
            h = 31L * h + g.x;
            h = 31L * h + g.z;
        }

        return net.nodes.size() + " узлов / " + net.edges.size() + " дорог / " + net.signs.size() + " знаков / " + Long.toHexString(h);
    }

    public static CompletableFuture<String> debugReplan(MinecraftServer server) {
        ServerLevel level = server.overworld();
        return RoadPlanner.start(level, RoadConfig.get(), houseBoxes(server), level.getRespawnData().pos()).thenApply(p -> digest(p.result()));
    }

    public static int debugQueue() {
        return QUEUE.size();
    }

    public static boolean debugBuilt(MinecraftServer server, int x, int z) {
        return RoadNet.get(server).built.contains(ChunkPos.asLong(x >> 4, z >> 4));
    }

    /** Почему дорога в этом чанке не построена. */
    public static String debugWork(ServerLevel level, int x, int z) {
        RoadNet net = RoadNet.get(level.getServer());
        long k = ChunkPos.asLong(x >> 4, z >> 4);
        return (index == null || !index.containsKey(k) ? "нет в списке работ" : "в списке работ")
            + (net.legacy.contains(k) ? ", перестройка" : "")
            + (level.areEntitiesLoaded(k) ? "" : ", существа не загружены");
    }

    public static void debugReindex(MinecraftServer server) {
        reindex(RoadNet.get(server));
    }

    public static int debugPending(MinecraftServer server, int x, int z, int r) {
        if (index == null) {
            return -1;
        }

        RoadNet net = RoadNet.get(server);
        ServerLevel level = server.overworld();
        int n = 0;

        for (int cx = (x >> 4) - r; cx <= (x >> 4) + r; cx++) {
            for (int cz = (z >> 4) - r; cz <= (z >> 4) + r; cz++) {
                long k = ChunkPos.asLong(cx, cz);
                if (index.containsKey(k) && !net.built.contains(k) && level.hasChunk(cx, cz)) {
                    n++;
                }
            }
        }

        return n;
    }

    static final class Work {
        final Map<Integer, int[]> ranges = new HashMap<>();
        final List<RoadNet.Node> nodes = new ArrayList<>();
        final List<RoadNet.Sign> signs = new ArrayList<>();
    }
}

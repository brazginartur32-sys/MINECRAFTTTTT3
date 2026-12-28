package com.mavmavcat.domkredit.road;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.HouseType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public final class AccessRoads {
    private static final int CURRENCY = 1;
    private static final Map<Integer, CompletableFuture<List<int[]>>> TRACING = new HashMap<>();

    private AccessRoads() {
    }

    public static int price(int length) {
        return com.mavmavcat.domkredit.bank.Wallet.FINE * Math.max(3, (length + 19) / 20);
    }

    public static List<AccessRoads.Home> homes(MinecraftServer server, UUID owner) {
        List<AccessRoads.Home> out = new ArrayList<>();
        BankData data = BankData.get(server);
        ServerLevel level = server.overworld();

        for (BankData.OwnedHouse h : data.housesOf(owner)) {
            if (h.placed && h.soldTo.isEmpty() && h.dimension.equals("minecraft:overworld") && !HouseType.byId(h.type).isGazebo()) {
                Blueprint b = BuildManager.blueprintOf(level, h);
                BlockPos door = BuildManager.toWorld(h.origin, h.rotation, b, b.width / 2, 1, -2);
                BoundingBox box = BuildManager.bounds(b, h.origin, h.rotation);
                out.add(new AccessRoads.Home(h.id, HouseType.byId(h.type).title, door, new int[]{box.minX(), box.minZ(), box.maxX(), box.maxZ()}));
            }
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.owner.equals(owner) && s.state == 9 && s.soldTo.isEmpty() && s.min != null && s.dimension.equals("minecraft:overworld")) {
                BlockPos door = door(level, s);
                out.add(new AccessRoads.Home(-s.id, "Дом №" + s.number, door, new int[]{s.min.getX(), s.min.getZ(), s.max.getX(), s.max.getZ()}));
            }
        }

        return out;
    }

    private static final Map<Long, BlockPos> DOORS = new HashMap<>();

    /** Настоящая входная дверь самостроя: раньше дорогу вели к середине южной стены, даже если дверь с другой стороны. */
    private static BlockPos door(ServerLevel level, BankData.SelfBuilt s) {
        BlockPos middle = new BlockPos((s.min.getX() + s.max.getX()) / 2, s.min.getY(), s.max.getZ() + 2);
        if (!level.hasChunk(s.min.getX() >> 4, s.min.getZ() >> 4) || !level.hasChunk(s.max.getX() >> 4, s.max.getZ() >> 4)) {
            return DOORS.getOrDefault((long)s.id, middle);
        }

        return DOORS.computeIfAbsent((long)s.id, k -> {
            BlockPos best = middle;
            int low = Integer.MAX_VALUE;
            for (BlockPos p : BlockPos.betweenClosed(s.min, s.max)) {
                boolean ew = p.getX() == s.min.getX() || p.getX() == s.max.getX();
                boolean ns = p.getZ() == s.min.getZ() || p.getZ() == s.max.getZ();
                if (ew != ns && p.getY() < low && level.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.DoorBlock) {
                    low = p.getY();
                    best = ew
                        ? new BlockPos(p.getX() + (p.getX() == s.min.getX() ? -2 : 2), p.getY(), p.getZ())
                        : new BlockPos(p.getX(), p.getY(), p.getZ() + (p.getZ() == s.min.getZ() ? -2 : 2));
                }
            }

            return best;
        });
    }

    public static RoadNet.Node node(RoadNet net, UUID owner, int ref) {
        for (RoadNet.Node n : net.nodes) {
            if (n.type == 7 && owner.equals(n.owner) && n.house == ref) {
                return n;
            }
        }

        return null;
    }

    private static RoadNet.Access pending(RoadNet net, UUID owner, int ref) {
        for (RoadNet.Access a : net.access) {
            if (a.owner.equals(owner) && a.house == ref) {
                return a;
            }
        }

        return null;
    }

    private static int estimate(RoadNet net, BlockPos door) {
        double[] near = net.nearest(door.getX() + 0.5, door.getZ() + 0.5);
        return near == null ? -1 : (int)Math.ceil(Math.sqrt(near[2]) * 1.25) + 4;
    }

    public static String apply(ServerPlayer p, int ref) {
        MinecraftServer server = p.level().getServer();
        RoadNet net = RoadService.ready(server);
        if (net == null) {
            return "Відмовлено: мережа доріг ще проєктується. Спробуйте трохи згодом.";
        }

        AccessRoads.Home home = null;

        for (AccessRoads.Home h : homes(server, p.getUUID())) {
            if (h.ref() == ref) {
                home = h;
            }
        }

        if (home == null) {
            return "Будинок не знайдено (потрібен ваш зареєстрований будинок).";
        }

        if (node(net, p.getUUID(), ref) != null) {
            return "До будинку вже є під'їзна дорога.";
        }

        if (pending(net, p.getUUID(), ref) != null) {
            return "Заява на дорогу вже в роботі.";
        }

        int len = estimate(net, home.door());
        if (len < 0) {
            return "Відмовлено: поруч немає доріг мережі.";
        }

        if (len > 900) {
            return "Відмовлено: до найближчої дороги понад 900 блоків.";
        }

        int price = price(len);
        String lack = com.mavmavcat.domkredit.bank.Wallet.pay(p, price, "під'їзна дорога");
        if (lack != null) {
            return "Недостатньо коштів: потрібно " + BankService.money(price, 5) + ".";
        }

        RoadNet.Access a = new RoadNet.Access();
        a.id = net.nextAccess++;
        a.owner = p.getUUID();
        a.house = ref;
        a.title = home.title();
        a.price = price;
        a.start = BankService.now(server);
        a.duration = (long)((2.0 + Math.min(3.0, len / 150.0)) * 24000.0);
        double[] near = net.nearest(home.door().getX() + 0.5, home.door().getZ() + 0.5);
        a.joinEdge = (int)near[0];
        a.joinAt = (int)near[1];
        net.access.add(a);
        net.setDirty();
        trace(server, net, a, home);
        ModChat.send(
            p,
            BankService.diia(
                "Заяву на під'їзну дорогу прийнято: «"
                    + home.title()
                    + "», близько "
                    + len
                    + " блоків. Сплачено "
                    + BankService.money(price, 5)
                    + ". Будуємо "
                    + Math.round(a.duration / 24000.0)
                    + " дн."
            )
        );
        return "Заяву прийнято! Дорогу збудують за " + Math.round(a.duration / 24000.0) + " дн.";
    }

    /** Что подъезд обходит: чужие дома, участок, электростанция, кемпинги и прочие места, метро, вокзал с путями. */
    private static List<int[]> obstacles(MinecraftServer server, RoadNet net, int[] own) {
        List<int[]> out = new ArrayList<>();
        for (int[] b : RoadService.houseBoxes(server)) {
            if (b[0] != own[0] || b[1] != own[1]) {
                out.add(new int[]{b[0], b[1], b[2], b[3], 6, 3});
            }
        }

        for (RoadNet.Node n : net.nodes) {
            if (n.type >= 2 && n.type <= 6) {
                // просторно — вся площадка с парковкой; тесно — само место и сама парковка
                int[] b = RoadPlaces.bounds(net, n);
                out.add(new int[]{b[0], b[1], b[2], b[3], 4, -99});
                out.add(new int[]{n.fx - 10, n.fz - 10, n.fx + 10, n.fz + 10, 4, 3});
                out.add(new int[]{n.x - 11, n.z - 11, n.x + 11, n.z + 11, 4, 0});
            }
        }

        for (int[] b : com.mavmavcat.domkredit.rail.RailPlanner.metroBoxes(true)) {
            out.add(new int[]{b[0], b[1], b[2], b[3], 6, 4});
        }

        return out;
    }

    private static boolean hit(List<int[]> boxes, int x, int z, boolean tight) {
        for (int[] b : boxes) {
            int m = tight ? b[5] : b[4];
            if (m > -50 && x >= b[0] - m && x <= b[2] + m && z >= b[1] - m && z <= b[3] + m) {
                return true;
            }
        }

        return false;
    }

    /** Полотно (от середины до края — 3 блока) задевает сам чужой участок, без запаса. */
    private static boolean touch(List<int[]> boxes, int x, int z) {
        for (int[] b : boxes) {
            int m = Math.min(b[5], 3);
            if (m > -50 && x >= b[0] - m && x <= b[2] + m && z >= b[1] - m && z <= b[3] + m) {
                return true;
            }
        }

        return false;
    }

    /** Дорога задевает чужое: кемпинг, метро, чужой дом (для старых миров). Первые блоки у своего дома не в счёт. */
    private static boolean trespass(List<int[]> boxes, RoadNet.Edge e, List<int[]> zones) {
        for (int i = 6; i < e.n(); i++) {
            int x = (int)Math.floor(e.xs[i]);
            int z = (int)Math.floor(e.zs[i]);
            for (int[] b : boxes) {
                // дальний край подъезда может законно выйти на дорогу у самой парковки
                if (b[5] > -50 && x >= b[0] - 2 && x <= b[2] + 2 && z >= b[1] - 2 && z <= b[3] + 2 && !(b[5] == 0 && i > e.n() - 14)) {
                    return true;
                }
            }

            if (Zones.near(zones, x, z, 2) != null) {
                return true;
            }
        }

        return false;
    }

    /** Ближайшая к точке дорога, на которую можно выехать: не мост, не тоннель, не трасса за вокзалом. */
    private static double[] contact(RoadNet net, double x, double z, RoadNet.Edge except) {
        double best = Double.MAX_VALUE;
        int be = -1;
        int bi = -1;
        for (RoadNet.Edge e : net.edges) {
            if (e != except) {
                for (int i = 0; i < e.n(); i++) {
                    if (e.kind[i] == 0) {
                        double d = (e.xs[i] - x) * (e.xs[i] - x) + (e.zs[i] - z) * (e.zs[i] - z);
                        if (d < best) {
                            best = d;
                            be = e.id;
                            bi = i;
                        }
                    }
                }
            }
        }

        return be < 0 ? null : new double[]{be, bi, best};
    }

    /** Проект подъезда. Пустой ответ — проложить нельзя: прямую «напролом» мы больше не строим. */
    private static CompletableFuture<List<int[]>> plan(MinecraftServer server, RoadNet net, AccessRoads.Home home, RoadNet.Edge except) {
        int[] own = home.box();
        BlockPos door = home.door();
        List<int[]> boxes = obstacles(server, net, own);
        RoadTerrain t = new RoadTerrain(server.overworld());
        com.mavmavcat.domkredit.rail.RailLine rail = com.mavmavcat.domkredit.rail.RailService.line();
        com.mavmavcat.domkredit.rail.RailRoute rr = rail == null ? null : rail.route;
        List<float[]> pts = new ArrayList<>();
        for (RoadNet.Edge e : net.edges) {
            if (e != except) {
                for (int i = 2; i < e.n() - 2; i += 2) {
                    int x = Math.round(e.xs[i]);
                    int z = Math.round(e.zs[i]);
                    double d = Math.hypot(x - door.getX(), z - door.getZ());
                    if (e.kind[i] == 0 && d < 1000.0) {
                        pts.add(new float[]{x, z, (float)(d + (hit(boxes, x, z, false) ? 120.0 : 0.0) + (hit(boxes, x, z, true) ? 500.0 : 0.0))});
                    }
                }
            }
        }

        double ox = door.getX() + 0.5 - (own[0] + own[2] + 1) / 2.0;
        double oz = door.getZ() + 0.5 - (own[1] + own[3] + 1) / 2.0;
        int ux = Math.abs(ox) > Math.abs(oz) ? (int)Math.signum(ox) : 0;
        int uz = ux == 0 ? (oz >= 0.0 ? 1 : -1) : 0;
        int sx = door.getX() + ux * 6;
        int sz = door.getZ() + uz * 6;
        List<int[]> zones = Zones.active();
        return CompletableFuture.supplyAsync(() -> {
            pts.sort((u, v) -> Float.compare(u[2], v[2]));
            List<float[]> goals = new ArrayList<>();
            for (float[] q : pts) {
                boolean apart = true;
                for (float[] o : goals) {
                    apart &= Math.hypot(o[0] - q[0], o[1] - q[1]) >= 40.0;
                }

                if (apart) {
                    goals.add(q);
                    if (goals.size() >= 5) {
                        break;
                    }
                }
            }

            List<int[]> out = new ArrayList<>();
            // сперва просторно и полого, потом вплотную к чужим участкам, потом круче — но никогда сквозь
            for (int hard = 0; hard < 3 && out.isEmpty(); hard++) {
                boolean tight = hard > 0;
                boolean cross = hard > 0;
                RoadPath.Blocked closed = (x, z) -> {
                    if (x >= own[0] - 3 && x <= own[2] + 3 && z >= own[1] - 3 && z <= own[3] + 3) {
                        return true;
                    }

                    // дом может стоять впритык к чужому участку: у самой двери отступ меньше, иначе не выехать вообще
                    boolean gate = tight && Math.hypot(x - door.getX(), z - door.getZ()) < 16.0;
                    if (gate ? touch(boxes, x, z) : hit(boxes, x, z, tight) || Zones.near(zones, x, z, tight ? 5 : 10) != null) {
                        return true;
                    }

                    if (gate && Zones.near(zones, x, z, 4) != null) {
                        return true;
                    }

                    return rr != null && RailRoads.onRail(rr, x + 0.5, z + 0.5, cross);
                };
                double best = Double.MAX_VALUE;
                for (float[] to : goals) {
                    if (to[2] >= best) {
                        // даже по прямой дальше, чем уже найденный путь
                        break;
                    }

                    RoadPath.Params p = new RoadPath.Params();
                    p.allowSea = false;
                    p.slope = hard == 2 ? 1.4 : 0.6;
                    p.cx = door.getX();
                    p.cz = door.getZ();
                    p.bound = 1200;
                    p.maxNodes = 30000;
                    p.loose = 1.2;
                    List<int[]> path = RoadPath.search(t, closed, sx, sz, Math.round(to[0]), Math.round(to[1]), p);
                    if (path == null) {
                        continue;
                    }

                    path = RoadPath.straighten(t, closed, (x, z) -> false, path, p);
                    double len = 0.0;
                    for (int i = 1; i < path.size(); i++) {
                        len += Math.hypot(path.get(i)[0] - path.get(i - 1)[0], path.get(i)[1] - path.get(i - 1)[1]);
                    }

                    if (len < best) {
                        best = len;
                        out = new ArrayList<>();
                        out.add(new int[]{door.getX(), door.getZ()});
                        out.addAll(path);
                    }
                }
            }

            return out;
        });
    }

    /** Из точек проекта — готовая дорога: сглаженная, обрезанная у первой же встреченной дороги, с высотами. */
    private static RoadNet.Edge shape(MinecraftServer server, RoadNet net, AccessRoads.Home home, List<int[]> path, RoadNet.Edge except, int[] join) {
        ServerLevel level = server.overworld();
        RoadTerrain t = new RoadTerrain(level);
        float[][] line = RoadPath.smooth(path);
        int n = line[0].length;
        double[] end = null;
        for (int i = Math.min(8, n - 1); i < n; i++) {
            double[] c = contact(net, line[0][i], line[1][i], except);
            if (c != null && c[2] < (i == n - 1 ? 64.0 : 16.0)) {
                List<double[]> pts = new ArrayList<>();
                for (int k = 0; k < i; k++) {
                    pts.add(new double[]{line[0][k], line[1][k]});
                }

                RoadNet.Edge j = net.edge((int)c[0]);
                pts.add(new double[]{j.xs[(int)c[1]], j.zs[(int)c[1]]});
                line = RoadPath.resample(pts, 1.0);
                end = c;
                break;
            }
        }

        if (end == null || line[0].length < 3) {
            return null;
        }

        RoadNet.Edge e = new RoadNet.Edge();
        e.cls = 1;
        e.xs = line[0];
        e.zs = line[1];
        join[0] = (int)end[0];
        join[1] = (int)end[1];
        BlockPos d = home.door();
        double y0 = home.ref() > 0
            ? d.getY()
            : (level.hasChunk(d.getX() >> 4, d.getZ() >> 4) ? level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, d.getX(), d.getZ()) : t.surface(d.getX(), d.getZ()));
        RoadPath.profile(t, e, y0, net.edge(join[0]).top(join[1]), 6, 3, 5);
        return e;
    }

    private static void trace(MinecraftServer server, RoadNet net, RoadNet.Access a, AccessRoads.Home home) {
        CompletableFuture<List<int[]>> f = plan(server, net, home, null);
        TRACING.put(a.id, f);
        f.whenCompleteAsync(
            (path, err) -> {
                TRACING.remove(a.id);
                int[] join = new int[2];
                RoadNet.Edge e = err != null || path.isEmpty() ? null : shape(server, net, home, path, null, join);
                if (e == null) {
                    if (err != null) {
                        com.mavmavcat.domkredit.DomKredit.LOGGER.warn("Подъезд к дому не спроектирован", err);
                    }

                    com.mavmavcat.domkredit.DomKredit.LOGGER.info("Подъезд к «{}» не проложить: {}", a.title, err != null ? "сбой" : path.isEmpty() ? why(server, net, home) : "проект не дотянулся до дороги, точек " + path.size());
                    refuse(server, net, a);
                    return;
                }

                a.joinEdge = join[0];
                a.joinAt = join[1];
                a.edge = e;
                net.setDirty();
            },
            server
        );
    }

    /** Что мешает выехать от двери: в журнал. */
    private static String why(MinecraftServer server, RoadNet net, AccessRoads.Home home) {
        int[] own = home.box();
        BlockPos door = home.door();
        double ox = door.getX() + 0.5 - (own[0] + own[2] + 1) / 2.0;
        double oz = door.getZ() + 0.5 - (own[1] + own[3] + 1) / 2.0;
        int ux = Math.abs(ox) > Math.abs(oz) ? (int)Math.signum(ox) : 0;
        int uz = ux == 0 ? (oz >= 0.0 ? 1 : -1) : 0;
        int x = door.getX() + ux * 6;
        int z = door.getZ() + uz * 6;
        RoadTerrain t = new RoadTerrain(server.overworld());
        double[] c = contact(net, x, z, null);
        StringBuilder b = new StringBuilder("дверь " + door.toShortString() + ", выезд " + x + " " + z + ", земля " + t.roadHeight(x, z) + ", глубина " + t.depth(x, z));
        for (int[] q : obstacles(server, net, own)) {
            if (hit(List.of(q), x, z, true)) {
                b.append(", чужой участок ").append(java.util.Arrays.toString(q));
            }
        }

        b.append(Zones.near(Zones.active(), x, z, 5) != null ? ", постройка рядом" : "");
        return b.append(c == null ? ", дорог нет" : ", до дороги " + Math.round(Math.sqrt(c[2]))).toString();
    }

    /** Проложить нельзя: заявку снимаем, деньги возвращаем. */
    private static void refuse(MinecraftServer server, RoadNet net, RoadNet.Access a) {
        net.access.remove(a);
        net.setDirty();
        com.mavmavcat.domkredit.bank.Wallet.earn(server, a.owner, a.price, "повернення: під'їзна дорога");
        ServerPlayer p = server.getPlayerList().getPlayer(a.owner);
        if (p != null) {
            ModChat.send(p, BankService.diia("Проєктанти не знайшли, де прокласти дорогу до «" + a.title + "»: заважають чужі будівлі, вода або прірва. Гроші — " + BankService.money(a.price, 5) + " — повернено."));
        }
    }

    // ------------------------------------------------------------------ старые миры

    private static CompletableFuture<List<int[]>> fixing;
    private static final java.util.Set<Integer> FIXED = new java.util.HashSet<>();

    static void reset() {
        TRACING.clear();
        DOORS.clear();
        FIXED.clear();
        fixing = null;
    }

    /** До 1.29 подъезд шёл напрямик через кемпинги и вход в метро. Такие перекладываем бесплатно, по одному. */
    private static void fix(MinecraftServer server, RoadNet net) {
        if (net.homeFix >= 1 || fixing != null || !net.zoned || !net.old.isEmpty() || !net.legacy.isEmpty()) {
            return;
        }

        boolean later = false;
        for (RoadNet.Node n : net.nodes) {
            if (n.type != 7 || FIXED.contains(n.id)) {
                continue;
            }

            if (n.house < 0 && !server.overworld().hasChunk(n.x >> 4, n.z >> 4)) {
                // где у самостроя дверь, видно только вблизи: дорогу переложим, когда хозяин будет рядом
                later = true;
                continue;
            }

            FIXED.add(n.id);

            RoadNet.Edge e = net.edgesOf(n.id).isEmpty() ? null : net.edgesOf(n.id).get(0);
            AccessRoads.Home home = null;
            for (AccessRoads.Home h : homes(server, n.owner)) {
                home = h.ref() == n.house ? h : home;
            }

            if (e == null || home == null || e.b == n.id || !trespass(obstacles(server, net, home.box()), e, Zones.active())) {
                continue;
            }

            AccessRoads.Home to = home;
            fixing = plan(server, net, home, e);
            fixing.whenCompleteAsync((path, err) -> {
                fixing = null;
                int[] join = new int[2];
                RoadNet.Edge fresh = err != null || path.isEmpty() ? null : shape(server, net, to, path, e, join);
                if (fresh != null) {
                    relay(server, net, n, e, fresh, join);
                } else {
                    com.mavmavcat.domkredit.DomKredit.LOGGER.info("Подъезд «{}» задевает чужое, но объехать негде: {}", n.name, err != null ? "сбой " + err : path.isEmpty() ? why(server, net, to) : "проект не дотянулся до дороги");
                }
            }, server);
            return;
        }

        if (!later) {
            net.homeFix = 1;
            net.setDirty();
        }
    }

    private static void relay(MinecraftServer server, RoadNet net, RoadNet.Node home, RoadNet.Edge was, RoadNet.Edge now, int[] join) {
        it.unimi.dsi.fastutil.longs.LongOpenHashSet redo = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (RoadNet.Edge e : new RoadNet.Edge[]{was, now}) {
            for (int i = 0; i < e.n(); i++) {
                RailRoads.chunksAround(redo, e.xs[i], e.zs[i], e.width() / 2.0 + 11.0);
            }
        }

        // кемпинг целиком: часть его могла попасть в соседние чанки
        for (RoadNet.Node n : net.nodes) {
            int[] b = n.type >= 2 && n.type <= 6 ? RoadPlaces.bounds(net, n) : null;
            for (int i = 0; b != null && i < was.n(); i += 2) {
                if (was.xs[i] >= b[0] - 6 && was.xs[i] <= b[2] + 6 && was.zs[i] >= b[1] - 6 && was.zs[i] <= b[3] + 6) {
                    for (int x = b[0]; x <= b[2] + 15; x += 16) {
                        for (int z = b[1]; z <= b[3] + 15; z += 16) {
                            RailRoads.chunksAround(redo, Math.min(x, b[2]), Math.min(z, b[3]), 1.0);
                        }
                    }

                    break;
                }
            }
        }

        net.old.add(was);
        net.edges.remove(was);
        RoadNet.Node j = net.split(net.edge(join[0]), join[1]);
        home.x = Math.round(now.xs[0]);
        home.y = (int)Math.floor(now.top(0));
        home.z = Math.round(now.zs[0]);
        int last = now.n() - 1;
        home.dir = RoadPlanner.yaw(now.xs[0] - now.xs[Math.min(3, last)], now.zs[0] - now.zs[Math.min(3, last)]);
        net.addEdge(now, home.id, j.id);
        RoadService.rebuild(net, redo);
        // подъезд строится сам, до обхода чанков: где обхода ещё не было, старое полотно всё равно надо снять
        it.unimi.dsi.fastutil.longs.LongOpenHashSet laid = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (int i = 0; i < was.n(); i++) {
            RailRoads.chunksAround(laid, was.xs[i], was.zs[i], was.width() / 2.0 + 3.0);
        }

        net.legacy.addAll(laid);
        RoadService.reindex(net);
        RoadSigns.compute(net, RoadConfig.get());
        com.mavmavcat.domkredit.DomKredit.LOGGER.info("Подъезд «{}» переложен в обход: было {} блоков, стало {}", home.name, was.n(), now.n());
        ServerPlayer p = server.getPlayerList().getPlayer(home.owner);
        if (p != null) {
            ModChat.send(p, BankService.diia("Вибачте: під'їзну дорогу до «" + home.name.replace("Дом: ", "") + "» проклали через чуже майно. Перекладаємо її в обхід — безкоштовно."));
        }
    }

    static void tick(MinecraftServer server, RoadNet net) {
        if (server.getTickCount() % 200 == 109) {
            fix(server, net);
        }

        if (server.getTickCount() % 20 == 9 && !net.access.isEmpty()) {
            ServerLevel level = server.overworld();
            long now = BankService.now(server);

            for (RoadNet.Access a : new ArrayList<>(net.access)) {
                if (a.edge != null) {
                    int n = a.edge.n();
                    double f = Math.max(0.0, Math.min(1.0, (double)(now - a.start) / Math.max(1L, a.duration)));
                    int target = (int)Math.ceil(n * f) - 1;
                    int to = a.built;

                    while (to < target && level.hasChunk((int)Math.floor(a.edge.xs[to + 1]) >> 4, (int)Math.floor(a.edge.zs[to + 1]) >> 4)) {
                        to++;
                    }

                    if (to > a.built) {
                        RoadBuilder.buildRange(level, net, a.edge, Math.max(0, a.built - 2), to, RoadService.houseBoxes(server));
                        a.built = to;
                        net.setDirty();
                    }

                    if (a.built >= n - 1) {
                        complete(server, net, a);
                    }
                } else if (!TRACING.containsKey(a.id)) {
                    for (AccessRoads.Home h : homes(server, a.owner)) {
                        if (h.ref() == a.house) {
                            trace(server, net, a, h);
                        }
                    }
                }
            }
        }
    }

    private static void complete(MinecraftServer server, RoadNet net, RoadNet.Access a) {
        RoadNet.Edge e = a.edge;
        int last = e.n() - 1;
        double[] near = net.nearest(e.xs[last], e.zs[last]);
        RoadNet.Node j;
        if (near != null) {
            j = net.split(net.edge((int)near[0]), (int)near[1]);
        } else {
            j = net.addNode(8, "", Math.round(e.xs[last]), (int)Math.floor(e.top(last)), Math.round(e.zs[last]));
        }

        RoadNet.Node home = net.addNode(7, "Дом: " + a.title, Math.round(e.xs[0]), (int)Math.floor(e.top(0)), Math.round(e.zs[0]));
        home.owner = a.owner;
        home.house = a.house;
        home.dir = RoadPlanner.yaw(e.xs[0] - e.xs[Math.min(3, last)], e.zs[0] - e.zs[Math.min(3, last)]);
        net.addEdge(e, home.id, j.id);
        net.access.remove(a);
        net.version++;
        net.setDirty();
        RoadService.reindex(net);
        ServerPlayer p = server.getPlayerList().getPlayer(a.owner);
        if (p != null) {
            ModChat.send(p, BankService.diia("Під'їзну дорогу до «" + a.title + "» збудовано! Тепер будинок — на мапі навігатора."));
        }
    }

    public static JsonArray json(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        JsonArray arr = new JsonArray();
        RoadNet net = RoadService.ready(server);

        for (AccessRoads.Home h : homes(server, p.getUUID())) {
            JsonObject j = new JsonObject();
            j.addProperty("ref", h.ref());
            j.addProperty("title", h.title());
            j.addProperty("x", h.door().getX());
            j.addProperty("z", h.door().getZ());
            if (net == null) {
                j.addProperty("state", "wait");
            } else if (node(net, p.getUUID(), h.ref()) != null) {
                j.addProperty("state", "done");
                j.addProperty("node", node(net, p.getUUID(), h.ref()).id);
            } else {
                RoadNet.Access a = pending(net, p.getUUID(), h.ref());
                if (a != null) {
                    j.addProperty("state", "build");
                    double f = a.edge == null ? 0.0 : Math.max(0.0, Math.min(1.0, (double)(a.built + 1) / a.edge.n()));
                    j.addProperty("progress", (int)Math.round(f * 100.0));
                } else {
                    int len = estimate(net, h.door());
                    j.addProperty("state", len < 0 ? "none" : "offer");
                    j.addProperty("length", len);
                    j.addProperty("price", price(Math.max(0, len)));
                }
            }

            arr.add(j);
        }

        return arr;
    }

    public static void debugFinish(MinecraftServer server) {
        RoadNet net = RoadNet.get(server);

        for (RoadNet.Access a : net.access) {
            a.start = a.start - (a.duration + 24000L);
        }
    }

    /** Проверка: подъезд, каким его строили до 1.29, — напрямик через точку x, z. */
    public static boolean debugOld(ServerPlayer p, int ref, int x, int z) {
        MinecraftServer server = p.level().getServer();
        RoadNet net = RoadNet.get(server);
        for (AccessRoads.Home h : homes(server, p.getUUID())) {
            double[] c = contact(net, x, z, null);
            if (h.ref() == ref && c != null) {
                RoadNet.Edge to = net.edge((int)c[0]);
                RoadNet.Access a = new RoadNet.Access();
                a.id = net.nextAccess++;
                a.owner = p.getUUID();
                a.house = ref;
                a.title = h.title();
                a.duration = 1L;
                a.start = BankService.now(server) - 24000L;
                a.edge = new RoadNet.Edge();
                a.edge.cls = 1;
                float[][] line = RoadPath.smooth(List.of(new int[]{h.door().getX(), h.door().getZ()}, new int[]{x, z}, new int[]{Math.round(to.xs[(int)c[1]]), Math.round(to.zs[(int)c[1]])}));
                a.edge.xs = line[0];
                a.edge.zs = line[1];
                RoadPath.profile(new RoadTerrain(server.overworld()), a.edge, server.overworld().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, h.door().getX(), h.door().getZ()), to.top((int)c[1]), 6, 3, 5);
                net.access.add(a);
                return true;
            }
        }

        return false;
    }

    /** Проверка: мир из прошлой версии — подъезды ещё не пересмотрены. */
    public static void debugFix(MinecraftServer server) {
        RoadNet.get(server).homeFix = 0;
        FIXED.clear();
    }

    /** Проверка: что осталось от старого подъезда вне новых дорог и площадок. */
    public static String debugLeft(MinecraftServer server, float[] xs, float[] zs) {
        RoadNet net = RoadNet.get(server);
        ServerLevel level = server.overworld();
        java.util.Set<BlockPos> bad = new java.util.TreeSet<>();
        for (int i = 0; i < xs.length; i++) {
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    int x = (int)Math.floor(xs[i]) + dx;
                    int z = (int)Math.floor(zs[i]) + dz;
                    boolean mine = RoadService.footprint(x, z) >= 0;
                    for (RoadNet.Edge e : net.edges) {
                        // фонари новых дорог стоят за обочиной
                        for (int k = 0; !mine && k < e.n(); k += 2) {
                            mine = Math.hypot(e.xs[k] - x, e.zs[k] - z) < e.width() / 2.0 + 4.0;
                        }
                    }

                    for (RoadNet.Node n : net.nodes) {
                        int[] b = !mine && n.type >= 2 && n.type <= 6 ? RoadPlaces.bounds(net, n) : null;
                        mine |= b != null && x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3];
                    }

                    int y = level.getHeight(Types.WORLD_SURFACE, x, z);
                    for (int k = -4; !mine && k < 2; k++) {
                        BlockPos q = new BlockPos(x, y + k, z);
                        if (RoadBuilder.ours(level.getBlockState(q))) {
                            bad.add(q);
                        }
                    }
                }
            }
        }

        StringBuilder b = new StringBuilder("" + bad.size());
        bad.stream().limit(8).forEach(q -> b.append("; ").append(q.toShortString()).append(' ').append(level.getBlockState(q).getBlock().getName().getString()));
        bad.stream().limit(1).forEach(q -> {
            double far = 1.0E9;
            int at = 0;
            for (int i = 0; i < xs.length; i++) {
                double d = Math.hypot(xs[i] - q.getX() - 0.5, zs[i] - q.getZ() - 0.5);
                if (d < far) {
                    far = d;
                    at = i;
                }
            }

            b.append(String.format(java.util.Locale.ROOT, " (до старой оси %.1f у точки %d из %d; рядом%s; запрет %s; ниже %s)", far, at, xs.length, RoadBuilder.debugCell(net, q.getX(), q.getZ()), Zones.near(Zones.active(), q.getX(), q.getZ(), 5) != null, level.getBlockState(q.below())));
        });
        return b.toString();
    }

    public static String debugState(MinecraftServer server) {
        RoadNet net = RoadNet.get(server);
        StringBuilder sb = new StringBuilder();

        for (RoadNet.Access a : net.access) {
            sb.append("«").append(a.title).append("» ").append(a.edge == null ? "трассируется" : a.built + 1 + "/" + a.edge.n()).append("; ");
        }

        return sb.length() == 0 ? "заявок нет" : sb.toString();
    }

    public record Home(int ref, String title, BlockPos door, int[] box) {
    }
}

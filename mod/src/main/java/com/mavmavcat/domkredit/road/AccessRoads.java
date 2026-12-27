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
                BlockPos door = new BlockPos((s.min.getX() + s.max.getX()) / 2, s.min.getY(), s.max.getZ() + 2);
                out.add(new AccessRoads.Home(-s.id, "Дом №" + s.number, door, new int[]{s.min.getX(), s.min.getZ(), s.max.getX(), s.max.getZ()}));
            }
        }

        return out;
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

    private static void trace(MinecraftServer server, RoadNet net, RoadNet.Access a, AccessRoads.Home home) {
        RoadNet.Edge join = net.edge(a.joinEdge);
        if (join != null) {
            int tx = Math.round(join.xs[a.joinAt]);
            int tz = Math.round(join.zs[a.joinAt]);
            List<int[]> boxes = RoadService.houseBoxes(server);
            ServerLevel level = server.overworld();
            RoadTerrain t = new RoadTerrain(level);
            CompletableFuture<List<int[]>> f = CompletableFuture.supplyAsync(() -> {
                RoadPath.Params p = new RoadPath.Params();
                p.allowSea = false;
                p.cx = home.door().getX();
                p.cz = home.door().getZ();
                p.bound = 1200;
                p.maxNodes = 30000;
                int[] own = home.box();
                BlockPos door = home.door();
                double ox = door.getX() + 0.5 - (own[0] + own[2] + 1) / 2.0;
                double oz = door.getZ() + 0.5 - (own[1] + own[3] + 1) / 2.0;
                int ux = Math.abs(ox) > Math.abs(oz) ? (int)Math.signum(ox) : 0;
                int uz = ux == 0 ? (oz >= 0.0 ? 1 : -1) : 0;
                int sx = door.getX() + ux * 6;
                int sz = door.getZ() + uz * 6;
                List<int[]> zones = Zones.active();
                RoadPath.Blocked closed = (x, z) -> {
                    if (x >= own[0] - 3 && x <= own[2] + 3 && z >= own[1] - 3 && z <= own[3] + 3) {
                        return true;
                    }

                    for (int[] b : boxes) {
                        if ((b[0] != own[0] || b[1] != own[1]) && x >= b[0] - 6 && x <= b[2] + 6 && z >= b[1] - 6 && z <= b[3] + 6) {
                            return true;
                        }
                    }

                    // Подъезд к дому не режет деревни и постройки мира.
                    return Zones.near(zones, x, z, 10) != null;
                };
                List<int[]> path = RoadPath.search(t, closed, sx, sz, tx, tz, p);
                if (path != null) {
                    path = RoadPath.straighten(t, closed, (x, z) -> false, path, p);
                }

                List<int[]> out = new ArrayList<>();
                out.add(new int[]{door.getX(), door.getZ()});
                if (path != null) {
                    out.addAll(path);
                } else {
                    out.add(new int[]{sx, sz});
                    out.add(new int[]{tx, tz});
                }

                return out;
            });
            TRACING.put(a.id, f);
            f.thenAcceptAsync(
                path -> {
                    RoadNet.Edge e = new RoadNet.Edge();
                    e.cls = 1;
                    float[][] line = RoadPath.smooth((List<int[]>)path);
                    e.xs = line[0];
                    e.zs = line[1];
                    RoadNet.Edge j = net.edge(a.joinEdge);
                    double y1 = j != null ? j.top(Math.min(a.joinAt, j.n() - 1)) : t.surface(tx, tz);
                    BlockPos d = home.door();
                    double y0 = home.ref() > 0
                        ? d.getY()
                        : (
                            level.hasChunk(d.getX() >> 4, d.getZ() >> 4)
                                ? level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, d.getX(), d.getZ())
                                : t.surface(d.getX(), d.getZ())
                        );
                    RoadPath.profile(t, e, y0, y1, 6, 3, 5);
                    a.edge = e;
                    net.setDirty();
                    TRACING.remove(a.id);
                },
                server
            );
        }
    }

    static void tick(MinecraftServer server, RoadNet net) {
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

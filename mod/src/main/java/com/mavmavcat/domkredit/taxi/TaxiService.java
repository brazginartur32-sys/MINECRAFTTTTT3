package com.mavmavcat.domkredit.taxi;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.net.FadePayload;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class TaxiService {
    private static final int CURRENCY = 4;
    /** Тариф за поездку, кредо. */
    public static final int FARE = 9;
    public static final String[] DEST = new String[]{"В горы", "На природу", "Домой", "В деревню"};
    private static final String[] DRIVERS = new String[]{"Ашот", "Олег", "Надежда", "Ринат", "Светлана", "Богдан", "Мирон", "Тимур"};
    static final int ORDERED = 0;
    static final int ARRIVING = 1;
    static final int WAITING = 2;
    static final int SEATED = 3;
    static final int TRIP = 4;
    static final int ARRIVED = 5;
    private static final Map<UUID, TaxiService.Ride> RIDES = new HashMap<>();
    private static final Map<UUID, String> LAST_TRIP = new HashMap<>();
    private static int nextId = 1;

    private TaxiService() {
    }

    public static MutableComponent tag(String text) {
        return Component.literal("[Такси] ")
            .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    private static void say(ServerPlayer p, TaxiService.Ride r, String text) {
        ModChat.send(
            p,
            Component.literal("[Такси] ")
                .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
                .append(Component.literal("Водитель " + r.driver + ": ").withStyle(s -> s.withBold(false).withColor(ChatFormatting.GOLD)))
                .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)))
        );
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    public static void refundAll(MinecraftServer server) {
        for (TaxiService.Ride r : RIDES.values()) {
            ServerPlayer p = server.getPlayerList().getPlayer(r.player);
            if (p != null && r.paid && r.state < 5) {
                com.mavmavcat.domkredit.bank.Wallet.refund(p, r.fare, "возврат за такси");
            }
        }

        RIDES.clear();
    }

    /** Игрок вышел из игры: заказ снимается, оплаченная, но не состоявшаяся поездка возвращается деньгами. */
    public static void onLeave(ServerPlayer p) {
        TaxiService.Ride r = RIDES.remove(p.getUUID());
        if (r != null) {
            TaxiEntity t = taxi(p.level().getServer(), r);
            if (t != null) {
                t.vanish();
            }

            if (r.paid && r.state < 5) {
                com.mavmavcat.domkredit.bank.Wallet.refund(p, r.fare, "возврат за такси");
            }
        }
    }

    /** Пассажира увезла другая машина. */
    public static void arrested(ServerPlayer p) {
        TaxiService.Ride r = RIDES.get(p.getUUID());
        if (r != null && r.state < 4) {
            finish(p.level().getServer(), r, true, "Вас увезли без меня — заказ снял" + (r.paid ? ", деньги вернул." : "."));
        }
    }

    public static void reset() {
        RIDES.clear();
        LAST_TRIP.clear();
    }

    public static String order(ServerPlayer p, boolean prepaid) {
        if (RIDES.containsKey(p.getUUID())) {
            return "Такси уже вызвано — посмотрите статус в приложении.";
        }

        if (p.level().dimension() != Level.OVERWORLD) {
            return "Сюда такси не ездит. Возвращайтесь в обычный мир!";
        }

        if (com.mavmavcat.domkredit.rail.Country.away(p)) {
            return "За границу наше такси не ездит: через КПП — только электричкой или на своей машине.";
        }

        String shut = com.mavmavcat.domkredit.war.Hours.closed(p, com.mavmavcat.domkredit.war.Hours.Place.TAXI);
        if (shut != null) {
            return com.mavmavcat.domkredit.war.WarService.alert(p) ? "Воздушная тревога: водители в укрытии. Вызовите после отбоя." : shut;
        }

        int fare = com.mavmavcat.domkredit.law.President.freeRide() ? 0 : com.mavmavcat.domkredit.war.WarEconomy.price(p, FARE);
        if (prepaid) {
            String lack = com.mavmavcat.domkredit.bank.Wallet.pay(p, fare, "такси");
            if (lack != null) {
                return lack;
            }
        }

        com.mavmavcat.domkredit.law.Breakout.taxi(p);
        RandomSource rnd = p.getRandom();
        TaxiService.Ride r = new TaxiService.Ride();
        r.id = nextId++;
        r.player = p.getUUID();
        r.fare = fare;
        r.prepaid = prepaid;
        r.paid = prepaid;
        r.driver = DRIVERS[rnd.nextInt(DRIVERS.length)];
        r.state = 0;
        r.stateAt = now(p.level().getServer());
        r.eta = r.stateAt + 200L + rnd.nextInt(300);
        RIDES.put(p.getUUID(), r);
        long sec = (r.eta - r.stateAt) / 20L;
        ModChat.send(
            p,
            tag(
                "Заказ №"
                    + r.id
                    + " принят! Водитель "
                    + r.driver
                    + " будет примерно через "
                    + sec
                    + " сек."
                    + (prepaid ? " Оплачено на сайте." : " Оплата водителю: " + fare + " ₭, когда сядете.")
            )
        );
        return "Такси вызвано! Водитель " + r.driver + " будет через " + sec + " сек.";
    }

    public static String cancel(ServerPlayer p) {
        TaxiService.Ride r = RIDES.get(p.getUUID());
        if (r == null) {
            return "Такси не вызвано.";
        }

        if (r.state >= 4) {
            return "Вы уже в пути.";
        }

        finish(p.level().getServer(), r, true, null);
        return "Заказ отменён" + (r.prepaid ? ". Деньги за поездку вернули." : ".");
    }

    static void boarded(ServerPlayer p, TaxiEntity taxi) {
        TaxiService.Ride r = RIDES.get(p.getUUID());
        if (r != null && r.taxi != null && r.taxi.equals(taxi.getUUID())) {
            if (r.state == 2 || r.state == 3) {
                r.state = 3;
                r.stateAt = now(p.level().getServer());
                say(
                    p,
                    r,
                    "Здравствуйте! Куда едем? Выберите в телефоне: в горы, на природу, домой, в деревню или в любое место на карте."
                        + (r.paid ? "" : " С вас " + r.fare + " ₭ — спишу, как выберете.")
                );
                BankService.sync(p, true, null, "TAXI");
            }
        }
    }

    public static String go(ServerPlayer p, int dest) {
        TaxiService.Ride r = RIDES.get(p.getUUID());
        if (r != null && r.state == 3) {
            MinecraftServer srv = p.level().getServer();
            RoadNet.Node node = null;
            if (dest >= 1000) {
                RoadNet net = RoadService.ready(srv);
                node = net == null ? null : net.node(dest - 1000);
                if (node == null || !RoadNet.place(node.type) || node.type == 12 || node.type == 7 && !p.getUUID().equals(node.owner)) {
                    return "Такого места на карте нет.";
                }
            } else {
                if (dest < 0 || dest >= DEST.length) {
                    return null;
                }

                if (dest == 2) {
                    RoadNet net = RoadService.ready(srv);
                    if (net != null) {
                        for (RoadNet.Node n : net.nodes) {
                            if (n.type == 7 && p.getUUID().equals(n.owner)) {
                                node = n;
                                break;
                            }
                        }
                    }
                }
            }

            if (!r.paid) {
                String lack = com.mavmavcat.domkredit.bank.Wallet.pay(p, r.fare, "такси");
                if (lack != null) {
                    say(p, r, "Не хватает денег: поездка стоит " + com.mavmavcat.domkredit.bank.Wallet.text(p, r.fare) + ".");
                    return lack;
                }

                r.paid = true;
                r.paidNow = true;
            }

            MinecraftServer server = p.level().getServer();
            r.dest = dest;
            r.state = 4;
            r.stateAt = now(server);
            r.from = p.blockPosition();
            r.place = node != null && dest >= 1000 ? node.name : null;
            r.search = node != null
                ? TaxiPlaces.node(server.overworld(), p.blockPosition(), node)
                : TaxiPlaces.create(server.overworld(), dest, p.blockPosition(), p.getUUID());
            String var10002;
            if (r.place != null) {
                var10002 = "Едем: «" + r.place + "». Поехали!";
            } else {
                switch (dest) {
                    case 0:
                        var10002 = "В горы? Знаю одну невысокую — вид оттуда отличный. Поехали!";
                        break;
                    case 1:
                        var10002 = "На природу — в лесок, где не заблудишься. Поехали!";
                        break;
                    case 2:
                        var10002 = "Домой так домой. Поехали!";
                        break;
                    default:
                        var10002 = "В деревню, к жителям. Поехали!";
                }
            }

            say(p, r, var10002);
            p.level().playSound(null, p.blockPosition(), SoundEvents.MINECART_RIDING, SoundSource.NEUTRAL, 0.6F, 0.6F);
            ServerPlayNetworking.send(p, new FadePayload(1, "Такси · " + (r.place != null ? r.place : DEST[dest]) + "…"));
            return null;
        } else {
            return "Сначала сядьте в такси.";
        }
    }

    public static void tick(MinecraftServer server) {
        if (!RIDES.isEmpty()) {
            long now = now(server);
            ServerLevel level = server.overworld();

            for (TaxiService.Ride r : new ArrayList<>(RIDES.values())) {
                ServerPlayer p = server.getPlayerList().getPlayer(r.player);
                if (p == null) {
                    TaxiEntity t = taxi(server, r);
                    if (t != null) {
                        t.vanish();
                    }

                    RIDES.remove(r.player);
                } else if (r.state == 4) {
                    trip(server, p, r, now);
                } else if (server.getTickCount() % 10 == 0) {
                    TaxiEntity t = taxi(server, r);
                    switch (r.state) {
                        case 0:
                            if (now >= r.eta && p.isAlive() && p.level().dimension() == Level.OVERWORLD) {
                                spawn(level, p, r);
                            }
                            break;
                        case 1:
                            if (t == null) {
                                spawn(level, p, r);
                            } else {
                                if (!t.arrived() && now - r.stateAt <= 600L) {
                                    continue;
                                }

                                BlockPos pick = r.pickup != null ? r.pickup : pickup(level, p);
                                if (!t.arrived() || t.blockPosition().distSqr(pick) > 36.0) {
                                    t.teleportTo(pick.getX() + 0.5, pick.getY(), pick.getZ() + 0.5);
                                    t.driveTo(t.position());
                                }

                                r.state = 2;
                                r.stateAt = now;
                                r.waitUntil = now + 3600L;
                                t.honk();
                                say(p, r, "Я тут! Жёлтое такси с шашечками " + where(p, t) + ". Садитесь — ПКМ по машине.");
                            }
                            break;
                        case 2:
                            if (t == null) {
                                finish(server, r, true, "Машина потерялась по дороге — заказ отменён" + (r.paid ? ", деньги вернули." : "."));
                            } else if (p.getVehicle() == t) {
                                boarded(p, t);
                            } else if (now > r.waitUntil) {
                                finish(server, r, true, "Не дождался — уехал на другой заказ" + (r.paid ? ". Деньги за поездку вернули." : "."));
                            } else if (p.distanceTo(t) > 120.0F) {
                                finish(server, r, true, "Вы ушли далеко — такси уехало" + (r.paid ? ". Деньги за поездку вернули." : "."));
                            } else if (!r.remindedWait && r.waitUntil - now < 1200L) {
                                r.remindedWait = true;
                                t.honk();
                                say(p, r, "Жду ещё минуту, потом уеду.");
                            }
                            break;
                        case 3:
                            if (t == null || p.getVehicle() != t) {
                                r.state = 2;
                                r.stateAt = now;
                                r.waitUntil = now + 2400L;
                                r.remindedWait = false;
                                say(p, r, "Передумали? Подожду пару минут.");
                            }
                        case 4:
                        default:
                            break;
                        case 5:
                            if (now - r.stateAt >= 30L) {
                                if (t != null) {
                                    t.leave(awayPoint(level, t));
                                }

                                String var10002;
                                if (r.place != null) {
                                    var10002 = "Приехали: «" + r.place + "». Хорошего дня!";
                                } else {
                                    switch (r.dest) {
                                        case 0:
                                            var10002 = "Приехали — вершина! Осторожно на склонах. Хорошего дня!";
                                            break;
                                        case 1:
                                            var10002 = "Приехали: тут и лес, и полянки. Отдыхайте!";
                                            break;
                                        case 2:
                                            var10002 = "Приехали, вы дома. Всего доброго!";
                                            break;
                                        default:
                                            var10002 = "Приехали — деревня. Жители здесь приветливые. Удачи!";
                                    }
                                }

                                say(p, r, var10002);
                                RIDES.remove(r.player);
                            }
                    }
                }
            }
        }
    }

    private static void trip(MinecraftServer server, ServerPlayer p, TaxiService.Ride r, long now) {
        if (!r.search.done) {
            r.search.step();
        }

        if (r.search.done && now - r.stateAt >= 50L) {
            ServerLevel level = server.overworld();
            TaxiEntity old = taxi(server, r);
            if (r.search.result != null && com.mavmavcat.domkredit.rail.Country.foreignAt(r.search.result.getX(), r.search.result.getZ())) {
                // лес или деревня нашлись уже за линией границы — такси мимо паспортного контроля не возит
                r.search.result = null;
                r.search.fail = "Ближайшее такое место — уже за границей, а такси через КПП не ездит.";
            }

            if (r.search.result == null) {
                if (r.paidNow) {
                    com.mavmavcat.domkredit.bank.Wallet.refund(p, r.fare, "возврат за такси");
                    r.paid = false;
                    r.paidNow = false;
                }

                r.state = 3;
                r.stateAt = now;
                ServerPlayNetworking.send(p, new FadePayload(2, ""));
                say(p, r, r.search.fail + " Выберите другое место" + (r.prepaid ? "." : " — деньги я вернул."));
                BankService.sync(p, true, null, "TAXI");
            } else {
                BlockPos spot = r.search.result;
                LAST_TRIP.put(p.getUUID(), r.search.name + " @ " + spot.toShortString() + ", " + (int)Math.sqrt(spot.distSqr(r.from)) + " блоков от посадки");
                float yaw = r.dest == 0
                    ? TaxiPlaces.viewYaw(level, spot)
                    : (float)Math.toDegrees(Math.atan2(-(spot.getX() - r.from.getX()), spot.getZ() - r.from.getZ()));
                p.stopRiding();
                if (old != null) {
                    old.discard();
                }

                p.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), yaw, 0.0F, true);
                TaxiEntity t = ModEntities.TAXI.create(level, EntitySpawnReason.EVENT);
                if (t != null) {
                    BlockPos at = beside(level, spot, yaw);
                    t.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0.0F);
                    t.setup(r.id, p.getUUID());
                    t.driveTo(t.position());
                    level.addFreshEntity(t);
                    r.taxi = t.getUUID();
                }

                r.state = 5;
                r.stateAt = now;
                ServerPlayNetworking.send(p, new FadePayload(2, ""));
                p.level().playSound(null, p.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.NEUTRAL, 0.8F, 1.2F);
            }
        }
    }

    private static void finish(MinecraftServer server, TaxiService.Ride r, boolean refund, String driverWords) {
        ServerPlayer p = server.getPlayerList().getPlayer(r.player);
        TaxiEntity t = taxi(server, r);
        if (t != null) {
            if (t.isVehicle()) {
                t.ejectPassengers();
            }

            t.leave(awayPoint(server.overworld(), t));
        }

        if (p != null) {
            if (refund && r.paid) {
                com.mavmavcat.domkredit.bank.Wallet.refund(p, r.fare, "возврат за такси");
            }

            if (driverWords != null) {
                say(p, r, driverWords);
            }
        }

        RIDES.remove(r.player);
    }

    private static TaxiEntity taxi(MinecraftServer server, TaxiService.Ride r) {
        if (r.taxi == null) {
            return null;
        } else {
            return server.overworld().getEntity(r.taxi) instanceof TaxiEntity t && t.isAlive() ? t : null;
        }
    }

    private static BlockPos pickup(ServerLevel level, ServerPlayer p) {
        BlockPos door = BankService.entranceNear(p, 48);
        if (door != null) {
            BlockPos s = TaxiPlaces.nearest(level, door, 8, true);
            if (s == null) {
                s = TaxiPlaces.nearest(level, door, 12, false);
            }

            if (s != null) {
                return s;
            }
        }

        BlockPos s = TaxiPlaces.nearest(level, p.blockPosition(), 6, true);
        if (s == null) {
            s = TaxiPlaces.nearest(level, p.blockPosition(), 10, false);
        }

        return s != null ? s : p.blockPosition();
    }

    private static void spawn(ServerLevel level, ServerPlayer p, TaxiService.Ride r) {
        TaxiEntity t = ModEntities.TAXI.create(level, EntitySpawnReason.EVENT);
        if (t != null) {
            BlockPos pick = pickup(level, p);
            r.pickup = pick;
            int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
            BlockPos start = null;

            for (int len : new int[]{22, 16, 10}) {
                int k0 = p.getRandom().nextInt(dirs.length);

                for (int k = 0; k < dirs.length && start == null; k++) {
                    int[] d = dirs[(k0 + k) % dirs.length];
                    if (clearRun(level, pick, d[0], d[1], len)) {
                        start = top(level, pick.getX() + d[0] * len, pick.getZ() + d[1] * len);
                    }
                }

                if (start != null) {
                    break;
                }
            }

            if (start == null) {
                start = pick;
            }

            float yaw = (float)Math.toDegrees(Math.atan2(-(pick.getX() - start.getX()), pick.getZ() - start.getZ()));
            t.snapTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, yaw, 0.0F);
            t.setup(r.id, p.getUUID());
            t.driveTo(new Vec3(pick.getX() + 0.5, pick.getY(), pick.getZ() + 0.5));
            level.addFreshEntity(t);
            r.taxi = t.getUUID();
            r.state = 1;
            r.stateAt = now(level.getServer());
            t.honk();
        }
    }

    private static BlockPos top(ServerLevel level, int x, int z) {
        return new BlockPos(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    public static boolean clearRun(ServerLevel level, BlockPos from, int dx, int dz, int len) {
        int prev = from.getY();

        for (int i = 1; i <= len; i++) {
            for (int side = 0; side <= 1; side++) {
                int x = from.getX() + dx * i + (dz != 0 ? side : 0);
                int z = from.getZ() + dz * i + (dx != 0 ? side : 0);
                if (!level.isLoaded(new BlockPos(x, 0, z))) {
                    return false;
                }

                BlockPos p = top(level, x, z);
                if (Math.abs(p.getY() - prev) > 1
                    || !level.getBlockState(p.below()).getFluidState().isEmpty()
                    || !level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                    || !level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                    || !level.getBlockState(p.above(2)).getCollisionShape(level, p.above(2)).isEmpty()) {
                    return false;
                }

                if (side == 0) {
                    prev = p.getY();
                }
            }
        }

        return true;
    }

    private static BlockPos beside(ServerLevel level, BlockPos spot, float yaw) {
        int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};

        for (int d = 2; d <= 6; d++) {
            for (int[] o : dirs) {
                BlockPos p = top(level, spot.getX() + o[0] * d, spot.getZ() + o[1] * d);
                if (Math.abs(p.getY() - spot.getY()) <= 2 && TaxiPlaces.standable(level, p)) {
                    for (int[] w : dirs) {
                        if (clearRun(level, p, w[0], w[1], 12)) {
                            return p;
                        }
                    }
                }
            }
        }

        double a = Math.toRadians(yaw + 90.0F);

        for (int d = 3; d >= 2; d--) {
            for (int s : new int[]{1, -1}) {
                int x = spot.getX() + (int)Math.round(-Math.sin(a) * d * s);
                int z = spot.getZ() + (int)Math.round(Math.cos(a) * d * s);
                BlockPos p = top(level, x, z);
                if (Math.abs(p.getY() - spot.getY()) <= 1 && TaxiPlaces.standable(level, p)) {
                    return p;
                }
            }
        }

        return spot;
    }

    static Vec3 awayPoint(ServerLevel level, TaxiEntity t) {
        BlockPos from = t.blockPosition();
        int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};

        for (int len : new int[]{30, 20, 12}) {
            for (int[] d : dirs) {
                if (clearRun(level, from, d[0], d[1], len)) {
                    BlockPos end = top(level, from.getX() + d[0] * len, from.getZ() + d[1] * len);
                    return new Vec3(end.getX() + 0.5, end.getY(), end.getZ() + 0.5);
                }
            }
        }

        Vec3 look = Vec3.directionFromRotation(0.0F, t.getYRot());
        return t.position().add(look.scale(20.0));
    }

    private static String where(ServerPlayer p, TaxiEntity t) {
        return BankService.entranceNear(p, 48) != null ? "у входа в ваш дом" : "рядом с вами";
    }

    public static JsonObject json(ServerPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("fare", RIDES.containsKey(p.getUUID()) ? RIDES.get(p.getUUID()).fare : com.mavmavcat.domkredit.war.WarEconomy.price(p, FARE));
        RoadNet net = RoadService.ready(p.level().getServer());
        if (net != null) {
            JsonArray places = new JsonArray();

            for (RoadNet.Node n : net.nodes) {
                if (RoadNet.place(n.type) && n.type != 12 && (n.type != 7 || p.getUUID().equals(n.owner))) {
                    JsonObject j = new JsonObject();
                    j.addProperty("id", n.id);
                    j.addProperty("name", n.name);
                    j.addProperty("type", n.type);
                    j.addProperty("dist", (int)Math.hypot(n.x - p.getX(), n.z - p.getZ()));
                    places.add(j);
                }
            }

            o.add("places", places);
        }

        TaxiService.Ride r = RIDES.get(p.getUUID());
        if (r == null) {
            o.addProperty("state", -1);
            return o;
        } else {
            long now = now(p.level().getServer());
            o.addProperty("state", r.state);
            o.addProperty("id", r.id);
            o.addProperty("driver", r.driver);
            o.addProperty("prepaid", r.prepaid);
            o.addProperty("paid", r.paid);
            o.addProperty("eta", Math.max(0L, r.eta - now));
            o.addProperty("wait", Math.max(0L, r.waitUntil - now));
            o.addProperty("dest", r.dest);
            return o;
        }
    }

    public static int debugState(ServerPlayer p) {
        TaxiService.Ride r = RIDES.get(p.getUUID());
        return r == null ? -1 : r.state;
    }

    public static void debugHurry(ServerPlayer p) {
        TaxiService.Ride r = RIDES.get(p.getUUID());
        if (r != null) {
            r.eta = now(p.level().getServer());
        }
    }

    public static TaxiEntity debugTaxi(ServerPlayer p) {
        TaxiService.Ride r = RIDES.get(p.getUUID());
        return r == null ? null : taxi(p.level().getServer(), r);
    }

    public static String debugSearch(ServerPlayer p) {
        TaxiService.Ride r = RIDES.get(p.getUUID());
        if (r != null && r.search != null) {
            return r.search.done ? (r.search.result != null ? r.search.name + " @ " + r.search.result.toShortString() : "не нашли: " + r.search.fail) : "ищем";
        } else {
            return LAST_TRIP.getOrDefault(p.getUUID(), "нет");
        }
    }

    static List<UUID> riders() {
        return new ArrayList<>(RIDES.keySet());
    }

    private static final class Ride {
        int id;
        int fare = FARE;
        UUID player;
        boolean prepaid;
        boolean paid;
        boolean paidNow;
        String driver;
        int state;
        long eta;
        long stateAt;
        long waitUntil;
        UUID taxi;
        int dest = -1;
        TaxiPlaces.Search search;
        BlockPos from;
        String place;
        BlockPos pickup;
        boolean remindedWait;
    }
}

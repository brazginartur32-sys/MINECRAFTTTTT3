package com.mavmavcat.domkredit.law;

import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.car.CarType;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.entity.SuspectEntity;
import com.mavmavcat.domkredit.grid.GridData;
import com.mavmavcat.domkredit.grid.Plot;
import com.mavmavcat.domkredit.mobile.MobileConfig;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.SignView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;

/**
 * Участок полиции: сам встаёт у площадки «Полиция» на месте старой будки (и в старых мирах тоже), внутри — дежурный, начальник
 * и бюро находок. Здесь платят штраф со скидкой, сдаются сами, берут справку о несудимости, вступают в дружину: обходы и розыск за деньги.
 */
public final class PoliceHouse {
    private static final String[] RANKS = new String[]{"Новичок", "Дружинник", "Старший дружинник", "Почётный дружинник"};
    private static final int[] RANK_AT = new int[]{0, 3, 8, 16};
    private static final String[] MOST = new String[]{
        "Лёня Шило", "Кузьма Отвёртка", "Гоша Самокат", "Боря Чужой Вай-Фай", "Сеня Два Кредита", "Витёк Заяц", "Рома Проводок", "Яша Семь Паспортов", "Тоха Кассир", "Эдик Без Чека"
    };
    private static final String[] DEEDS = new String[]{
        "воровал лампочки из подъездов", "катался в метро без билета сорок дней", "продавал чужие гаражи", "угнал тележку электрички", "жил в кредит под чужим именем", "снимал медь с опор ЛЭП"
    };
    public static final int CERT_PRICE = 30;
    private static final long CERT_DAYS = 10L;
    private static final int TOW_PRICE = 25;
    private static final int PHONE_PRICE = 60;
    private static final int LOST_TAKE = 27;
    private static TicketType ticket;
    private static int waits;
    /** Сотрудники, которые сейчас стоят в участке. */
    private static final UUID[] STAFF = new UUID[3];
    private static final Map<UUID, UUID> SUSPECTS = new HashMap<>();

    private PoliceHouse() {
    }

    public static void init() {
        ticket = Registry.register(BuiltInRegistries.TICKET_TYPE, DomKredit.id("police_build"), new TicketType(80L, 2));
    }

    public static void reset() {
        waits = 0;
        far = null;
        spots = null;
        gaveUp = false;
        hidden = false;
        java.util.Arrays.fill(STAFF, null);
        SUSPECTS.clear();
    }

    // ------------------------------------------------------------------ здание

    public static Plot plot(LawData d) {
        return new Plot(PoliceStation.get(), PoliceStation.W, PoliceStation.D, PoliceStation.H, d.hx, d.hy, d.hz, d.hturn, 4);
    }

    /** Старой будки больше нет: дорожники её не ставят. */
    public static boolean replaced(MinecraftServer server) {
        return LawData.get(server).hutGone;
    }

    public static boolean ready(MinecraftServer server) {
        LawData d = LawData.get(server);
        return d.house == 1 && d.hcols < 0;
    }

    /** Участок разбит прилётом и ещё не отстроен. */
    public static boolean broken(MinecraftServer server) {
        int[] b = ready(server) ? box(server) : null;
        return b != null && com.mavmavcat.domkredit.war.WarService.ruined(server.overworld(), b[0], b[1], b[2], b[3]);
    }

    /** Построен и цел: сюда можно везти и сажать. */
    public static boolean fit(MinecraftServer server) {
        return ready(server) && !broken(server);
    }

    /** Держать участок в памяти, пока его чинят. */
    static void wake(MinecraftServer server) {
        plot(LawData.get(server)).load(server.overworld(), ticket);
    }

    public static int[] box(MinecraftServer server) {
        LawData d = LawData.get(server);
        if (d.house != 1) {
            return null;
        }

        Plot p = plot(d);
        return new int[]{d.hx, d.hz, d.hx + p.sizeX() - 1, d.hz + p.sizeZ() - 1};
    }

    private static RoadNet.Node node(MinecraftServer server) {
        for (RoadNet.Node n : RoadNet.get(server).nodes) {
            if (n.type == RoadNet.POLICE) {
                return n;
            }
        }

        return null;
    }

    /** Крыльцо участка (или площадка у старой будки); null — полиции в мире нет. */
    public static BlockPos porch(MinecraftServer server) {
        LawData d = LawData.get(server);
        if (d.house == 1) {
            return plot(d).at(PoliceStation.DOOR_U, 1, -1);
        }

        RoadNet.Node n = node(server);
        return n == null ? null : new BlockPos(n.x, n.y, n.z);
    }

    /** Камера в участке: место узника. */
    static BlockPos cell(MinecraftServer server, int i) {
        return plot(LawData.get(server)).at(3, 1, i == 0 ? 5 : 10);
    }

    static AABB cellBox(MinecraftServer server, int i) {
        Plot p = plot(LawData.get(server));
        BlockPos a = p.at(2, 1, i == 0 ? 3 : 8);
        BlockPos b = p.at(3, 4, i == 0 ? 6 : 12);
        return new AABB(
            Math.min(a.getX(), b.getX()) - 0.2, a.getY() - 0.6, Math.min(a.getZ(), b.getZ()) - 0.2, Math.max(a.getX(), b.getX()) + 1.2, b.getY() + 1.0, Math.max(a.getZ(), b.getZ()) + 1.2
        );
    }

    private static void choose(MinecraftServer server, ServerLevel level, LawData d) {
        if (server.getTickCount() % 20 != 13 || !GridData.get(server).planned) {
            return;
        }

        RoadNet.Node n = node(server);
        if (n == null) {
            return;
        }

        boolean all = true;
        for (int cx = n.x - PoliceSite.R - 6 >> 4; cx <= n.x + PoliceSite.R + 6 >> 4; cx++) {
            for (int cz = n.z - PoliceSite.R - 6 >> 4; cz <= n.z + PoliceSite.R + 6 >> 4; cz++) {
                long k = ChunkPos.asLong(cx, cz);
                boolean here = com.mavmavcat.domkredit.ChunkReady.ready(level, k);
                all &= here && !RoadService.pending(server, k);
                if (waits < 600 && server.getTickCount() % 40 == 13) {
                    level.getChunkSource().addTicketWithRadius(ticket, new ChunkPos(cx, cz), 2);
                }
            }
        }

        waits++;
        if (!all) {
            return;
        }

        PoliceSite site = new PoliceSite(level, n);
        Plot p = TIGHT ? null : site.find(RoadService.houseBoxes(server));
        if (p == null) {
            d.house = 2;
            d.setDirty();
            DomKredit.LOGGER.info("Полиция: у площадки для участка нет места, ищем подальше");
            return;
        }

        d.house = 1;
        d.hx = p.x();
        d.hy = p.y();
        d.hz = p.z();
        d.hturn = p.turn();
        d.hcols = 0;
        List<ItemStack> kept = new ArrayList<>();
        if (site.overHut(p)) {
            kept.addAll(empty(level, n));
            PoliceSite.razeHut(level, n);
            d.hutGone = true;
        }

        d.setDirty();
        if (!kept.isEmpty()) {
            // вещи из бочек старой будки переезжают в бюро находок в тот же миг
            BlockPos at = plot(d).at(PoliceStation.LOST[0], PoliceStation.LOST[1], PoliceStation.LOST[2]);
            for (int i = 0; i < p.columns(); i++) {
                int w = p.sizeX() + 8;
                if (p.x() - 4 + i % w == at.getX() && p.z() - 4 + i / w == at.getZ()) {
                    p.column(level, i);
                }
            }

            for (ItemStack s : kept) {
                store(level, at, s);
            }
        }

        DomKredit.LOGGER.info("Полиция: участок будет в ({}, {}, {}), поворот {}, будка {}", d.hx, d.hy, d.hz, d.hturn, d.hutGone ? "снесена" : "остаётся");
    }

    /** Проверка: будто у площадки тесно. */
    private static final boolean TIGHT = Boolean.getBoolean("dkm.tight");
    /** Кольца вокруг площадки «Полиция», где участок ищут, если рядом с ней тесно. */
    private static final double[][] RINGS = {{45, 150, 4}, {45, 280, 6}, {90, 500, 9}, {200, 900, 12}};
    private static final double GAP = 28.0;
    private static java.util.concurrent.CompletableFuture<List<int[]>> far;
    private static List<int[]> spots;
    private static boolean gaveUp;

    /** Участок вот-вот появится: место ищут или стены уже растут. */
    static boolean coming(MinecraftServer server) {
        LawData d = LawData.get(server);
        return d.house == 2 && !gaveUp && far != null || d.house == 1 && d.hcols >= 0;
    }

    /** У площадки места не нашлось (и в старых мирах тоже): участок встаёт на ближайшей свободной поляне. */
    private static void wide(MinecraftServer server, ServerLevel level, LawData d) {
        RoadNet net = RoadNet.get(server);
        RoadNet.Node n = node(server);
        if (gaveUp || n == null || !net.ready || !GridData.get(server).planned || server.getTickCount() < 200 || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }

        if (spots == null) {
            if (far == null) {
                List<int[]> busy = RoadService.houseBoxes(server);
                List<int[]> nodes = Rada.nodes(net);
                far = java.util.concurrent.CompletableFuture.supplyAsync(
                    () -> Rada.search(level, n.x, n.z, busy, nodes, PoliceStation.W, PoliceStation.D, RINGS, 70.0, GAP), Rada.PLANNER
                );
                return;
            }

            if (!far.isDone()) {
                return;
            }

            try {
                spots = new ArrayList<>(far.join());
            } catch (RuntimeException e) {
                DomKredit.LOGGER.error("Полиция: поиск места не удался", e);
                spots = new ArrayList<>();
            }

            waits = 0;
            int all = spots.size();
            spots.removeIf(o -> Rada.crossed(server, level, net, o, PoliceStation.W, PoliceStation.D, GAP));
            DomKredit.LOGGER.info("Полиция: ровных мест {}, свободных {}", all, spots.size());
        }

        if (spots.isEmpty()) {
            gaveUp = true;
            DomKredit.LOGGER.info("Полиция: и вокруг места нет, остаётся будка");
            return;
        }

        int[] o = spots.get(0);
        Plot p = new Plot(PoliceStation.get(), PoliceStation.W, PoliceStation.D, PoliceStation.H, o[0], o[1], o[2], o[3], 4);
        if (!p.load(level, ticket)) {
            if (++waits > 600) {
                waits = 0;
                spots.remove(0);
            }

            return;
        }

        waits = 0;
        int[] h = new int[p.sizeX() * p.sizeZ()];
        for (int i = 0; i < h.length; i++) {
            h[i] = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, o[0] + i % p.sizeX(), o[2] + i / p.sizeX()) - 1;
        }

        java.util.Arrays.sort(h);
        int y = h[h.length / 2];
        Plot q = new Plot(PoliceStation.get(), PoliceStation.W, PoliceStation.D, PoliceStation.H, o[0], y, o[2], o[3], 4);
        if (h[h.length - 1] - y > 12 || !q.natural(level, 3, null) || Rada.crossed(server, level, net, o, PoliceStation.W, PoliceStation.D, GAP)) {
            spots.remove(0);
            return;
        }

        d.house = 1;
        d.hx = o[0];
        d.hy = y;
        d.hz = o[2];
        d.hturn = o[3];
        d.hcols = 0;
        d.setDirty();
        spots = null;
        far = null;
        DomKredit.LOGGER.info("Полиция: участок будет поодаль в ({}, {}, {}), поворот {}, до площадки {}", d.hx, d.hy, d.hz, d.hturn, (int)Math.hypot(d.hx - n.x, d.hz - n.z));
    }

    private static List<ItemStack> empty(ServerLevel level, RoadNet.Node n) {
        List<ItemStack> out = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(n.fx - 5, n.fy - 1, n.fz - 5, n.fx + 5, n.fy + 5, n.fz + 5)) {
            if (level.getBlockEntity(q) instanceof Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) {
                    ItemStack s = c.removeItemNoUpdate(i);
                    if (!s.isEmpty()) {
                        out.add(s);
                    }
                }
            }
        }

        return out;
    }

    private static void store(ServerLevel level, BlockPos at, ItemStack s) {
        if (level.getBlockEntity(at) instanceof Container c) {
            for (int i = 0; i < c.getContainerSize(); i++) {
                if (c.getItem(i).isEmpty()) {
                    c.setItem(i, s);
                    return;
                }
            }
        }

        net.minecraft.world.level.block.Block.popResource(level, at.above(2), s);
    }

    private static void construct(MinecraftServer server, ServerLevel level, LawData d) {
        Plot p = plot(d);
        if (!p.load(level, ticket)) {
            return;
        }

        long until = System.nanoTime() + MobileConfig.get().budgetNs(4000000L, 2);
        int all = p.columns();
        while (d.hcols < all && System.nanoTime() < until) {
            for (int i = 0; i < 8 && d.hcols < all; i++, d.hcols++) {
                p.column(level, d.hcols);
            }
        }

        if (d.hcols >= all) {
            RoadNet.Node n = node(server);
            int path = n == null ? 0 : PoliceSite.pave(level, p, n);
            if (path == 0) {
                Rada.path(level, p, PoliceStation.DOOR_U);
            }

            signs(level, d);
            d.hcols = -1;
            BlockPos door = p.at(PoliceStation.DOOR_U, 1, -1);
            for (ServerPlayer q : server.getPlayerList().getPlayers()) {
                com.mavmavcat.domkredit.ModChat.send(q, LawService.police("Участок полиции открыт: X " + door.getX() + ", Z " + door.getZ() + "."));
            }

            d.look = PoliceStation.LOOK;
            DomKredit.LOGGER.info("Участок полиции построен: ({}, {}, {}), дорожка {}", d.hx, d.hy, d.hz, path);
            for (int cx = d.hx - 4 >> 4; cx <= d.hx + p.sizeX() + 4 >> 4; cx++) {
                for (int cz = d.hz - 4 >> 4; cz <= d.hz + p.sizeZ() + 4 >> 4; cz++) {
                    com.mavmavcat.domkredit.grid.GridService.rebuilt(ChunkPos.asLong(cx, cz));
                }
            }
        }

        d.setDirty();
    }

    /** Участок из старого мира: ситуационный центр становится комнатой допросов, под коридором роют укрытие; остальное не трогаем. */
    private static void renew(ServerLevel level, LawData d) {
        Plot p = plot(d);
        if (!p.load(level, ticket) || broken(level.getServer())) {
            return;
        }

        for (ServerPlayer q : level.players()) {
            if (Custody.busy(q) && q.blockPosition().distSqr(p.at(8, 1, 7)) < 900.0) {
                // кого-то как раз ведут по коридору
                return;
            }
        }

        if (d.look < 1) {
            put(level, p, 8, 6, 3, 14, 8, 7);
        }

        int[] c = PoliceStation.CELLAR;
        boolean free = true;
        for (int u = c[0]; u <= c[3] && free; u++) {
            for (int t = c[2]; t <= c[5] && free; t++) {
                for (int y = c[1] - 1; y < c[4]; y++) {
                    // чужой погреб, шахта или сундук под участком — не роем
                    net.minecraft.world.level.block.state.BlockState s = level.getBlockState(p.at(u, y, t));
                    if (!com.mavmavcat.domkredit.road.RoadBuilder.natural(s) && !s.is(net.minecraft.world.level.block.Blocks.STONE_BRICKS)) {
                        free = false;
                        break;
                    }
                }
            }
        }

        if (free) {
            int[] h = PoliceStation.HALLWAY;
            for (int t = 11; t <= 12; t++) {
                BlockPos at = p.at(14, 1, t);
                if (level.getBlockEntity(at) instanceof Container k) {
                    // бочки уступают место спуску: что в них лежало — в бюро находок
                    for (int i = 0; i < k.getContainerSize(); i++) {
                        ItemStack s = k.removeItemNoUpdate(i);
                        if (!s.isEmpty()) {
                            store(level, p.at(PoliceStation.LOST[0], PoliceStation.LOST[1], PoliceStation.LOST[2]), s);
                        }
                    }
                }
            }

            put(level, p, h[0], h[1], h[2], h[3], h[4], h[5]);
            put(level, p, c[0], c[1], c[2], c[3], c[4], c[5]);
        }

        signs(level, d);
        d.look = PoliceStation.LOOK;
        d.setDirty();
        DomKredit.LOGGER.info("Участок полиции: комната допросов готова, укрытие {}", free ? "выкопано" : "не вырыть — под полом чужое");
    }

    /** Положить кусок чертежа поверх того, что стоит; под землёй пустоту чертежа не трогаем — там грунт. */
    private static void put(ServerLevel level, Plot p, int u1, int y1, int t1, int u2, int y2, int t2) {
        com.mavmavcat.domkredit.house.Blueprint b = PoliceStation.get();
        for (int u = u1; u <= u2; u++) {
            for (int t = t1; t <= t2; t++) {
                for (int y = y2; y >= y1; y--) {
                    net.minecraft.world.level.block.state.BlockState want = b.get(u, y, t);
                    if (y <= 0 && want.is(net.minecraft.world.level.block.Blocks.AIR)) {
                        continue;
                    }

                    want = want.rotate(p.rotation());
                    BlockPos at = p.at(u, y, t);
                    if (level.getBlockState(at) != want) {
                        level.setBlock(at, want, Plot.FLAGS);
                    }
                }
            }
        }
    }

    /** Есть ли под участком укрытие (в старом мире под полом могло оказаться чужое). */
    static boolean cellar(MinecraftServer server) {
        if (!ready(server)) {
            return false;
        }

        Plot p = plot(LawData.get(server));
        ServerLevel level = server.overworld();
        return level.getBlockState(p.at(5, PoliceStation.LOW - 1, 8)).is(net.minecraft.world.level.block.Blocks.SMOOTH_STONE) && level.getBlockState(p.at(5, PoliceStation.LOW, 8)).isAir()
            && level.getBlockState(p.at(12, 0, 11)).isAir();
    }

    /** Тревога: дежурный, начальник и Оксана спускаются в подвал, после отбоя поднимаются по местам. */
    private static void shelter(MinecraftServer server, ServerLevel level, LawData d) {
        boolean on = Shift.alarm() && cellar(server);
        if (!on && !hidden) {
            return;
        }

        Plot p = plot(d);
        int[][] posts = {PoliceStation.DUTY, PoliceStation.CHIEF, PoliceStation.CLERK};
        Direction[] faces = {Direction.NORTH, Direction.NORTH, Direction.WEST};
        boolean all = true;
        for (int i = 0; i < 3; i++) {
            if (STAFF[i] == null || !(level.getEntity(STAFF[i]) instanceof OfficerEntity o)) {
                continue;
            }

            if (o.borrowed) {
                all = false;
                continue;
            }

            int[] to = on ? PoliceStation.BELOW[i] : posts[i];
            o.send(p.at(to[0], to[1], to[2]), p.dir(on ? Direction.WEST : faces[i]).toYRot(), on ? 1.35 : 1.0, on ? i == 1 ? com.mavmavcat.domkredit.entity.Act.CROSSED : com.mavmavcat.domkredit.entity.Act.TALK : com.mavmavcat.domkredit.entity.Act.STAND);
            if (on && !hidden && !o.speaking()) {
                o.bubble(new String[]{"В подвал! Протокол — с собой!", "Без паники. Паниковать буду я.", "Чайник! Чайник возьмите!"}[i]);
            }
        }

        hidden = on || !all;
    }

    private static boolean hidden;

    private static void sign(ServerLevel level, Plot p, String tag, String text, double u, double y, double t, Direction face, int bg, int fg, float scale) {
        // точка чертежа → мир: углы клеток переводятся через середины
        double[] c = world(p, u, t);
        SignView.put(level, tag, text, c[0], p.y() + y, c[1], p.dir(face).toYRot(), bg, fg, scale);
    }

    static double[] world(Plot p, double u, double t) {
        return switch (p.turn()) {
            case 0 -> new double[]{p.x() + u, p.z() + t};
            case 1 -> new double[]{p.x() + p.d() - t, p.z() + u};
            case 2 -> new double[]{p.x() + p.w() - u, p.z() + p.d() - t};
            default -> new double[]{p.x() + t, p.z() + p.w() - u};
        };
    }

    private static void signs(ServerLevel level, LawData d) {
        Plot p = plot(d);
        sign(level, p, "dkm_police_a", "ПОЛИЦИЯ", 8.5, 5.28, -0.06, Direction.NORTH, 0, -1, 2.2F);
        sign(level, p, "dkm_police_b", "Дежурная часть", 8.5, 3.55, 7.94, Direction.NORTH, 0, -1, 0.7F);
        sign(level, p, "dkm_police_c", "Бюро\nнаходок", 11.94, 3.4, 4.5, Direction.WEST, -15060854, -1, 0.7F);
        sign(level, p, "dkm_police_e", "Комната допросов", 11.5, 8.4, 8.06, Direction.SOUTH, 0, -1, 0.5F);
        sign(level, p, "dkm_police_d", "Служебный вход", 11.5, 3.2, 7.94, Direction.NORTH, 0, -1, 0.45F);
        if (cellar(level.getServer())) {
            sign(level, p, "dkm_police_f", "↓ УКРЫТИЕ", 13.0, 2.3, 12.94, Direction.NORTH, -5111766, -1, 0.7F);
        }
        poster(level, d);
    }

    /** Плакат «Разыскивается» в приёмной. */
    private static void poster(ServerLevel level, LawData d) {
        sign(
            level, plot(d), "dkm_police_w", "РАЗЫСКИВАЕТСЯ\n\n" + MOST[Math.floorMod(d.most, MOST.length)] + "\n" + DEEDS[Math.floorMod(d.most, DEEDS.length)] + "\n\nНаграда — у начальника", 11.94, 1.5, 6.5,
            Direction.WEST, -2241386, -13096418, 0.42F
        );
    }

    // ------------------------------------------------------------------ сотрудники

    private static void staff(MinecraftServer server, ServerLevel level, LawData d) {
        Plot p = plot(d);
        BlockPos mid = p.at(8, 1, 6);
        boolean near = false;
        for (ServerPlayer pl : level.players()) {
            near |= pl.blockPosition().distSqr(mid) < 72.0 * 72.0;
        }

        if (!near || !level.areEntitiesLoaded(ChunkPos.asLong(mid.getX() >> 4, mid.getZ() >> 4))) {
            return;
        }

        if (broken(server)) {
            // среди обломков за стойкой никто не стоит: работают строители
            for (int i = 0; i < STAFF.length; i++) {
                if (STAFF[i] != null && level.getEntity(STAFF[i]) instanceof OfficerEntity o) {
                    o.discard();
                }

                STAFF[i] = null;
            }

            return;
        }

        int[][] posts = new int[][]{PoliceStation.DUTY, PoliceStation.CHIEF, PoliceStation.CLERK};
        Direction[] faces = new Direction[]{Direction.NORTH, Direction.NORTH, Direction.WEST};
        String[] names = new String[]{"Дежурный Марченко", "Майор Гайдук", "Старшина Оксана"};
        for (int i = 0; i < 3; i++) {
            Entity e = STAFF[i] == null ? null : level.getEntity(STAFF[i]);
            if (e != null && e.isAlive()) {
                continue;
            }

            BlockPos at = p.at(posts[i][0], posts[i][1], posts[i][2]);
            if (!level.areEntitiesLoaded(ChunkPos.asLong(at.getX() >> 4, at.getZ() >> 4))) {
                continue;
            }

            for (OfficerEntity old : level.getEntitiesOfClass(OfficerEntity.class, new AABB(at).inflate(5.0), q -> q.skin() == 0)) {
                if (old.slot == i) {
                    old.discard();
                }
            }

            OfficerEntity o = ModEntities.OFFICER.create(level, EntitySpawnReason.EVENT);
            if (o != null) {
                o.slot = i;
                o.setup(i, 0, names[i], at, p.dir(faces[i]).toYRot());
                level.addFreshEntity(o);
                STAFF[i] = o.getUUID();
            }
        }
    }

    // ------------------------------------------------------------------ дружина

    public static int rank(LawData.Record r) {
        int score = r.patrols + r.catches * 2;
        int k = 0;
        while (k + 1 < RANK_AT.length && score >= RANK_AT[k + 1]) {
            k++;
        }

        return k;
    }

    /** Скидка на штраф у стойки, %: своим — больше. */
    public static int discount(LawData.Record r) {
        return r.volunteer ? 30 + rank(r) * 5 : 25;
    }

    private static int fineAt(ServerPlayer p, LawData.Record r) {
        int owed = BankData.get(p.level().getServer()).fines(p.getUUID());
        return owed <= 0 ? 0 : Math.max(1, (owed * (100 - discount(r)) + 50) / 100);
    }

    private static int patrolPay(LawData.Record r) {
        return 90 + rank(r) * 15;
    }

    private static int huntPay(LawData.Record r) {
        return 150 + rank(r) * 30;
    }

    public static boolean hunts(ServerPlayer p) {
        LawData.Record r = LawData.get(p.level().getServer()).records.get(p.getUUID());
        return r != null && r.task == 2 && !r.jailed;
    }

    private static boolean clean(ServerPlayer p, LawData.Record r) {
        return r.wanted.isEmpty() && !r.jailed && BankData.get(p.level().getServer()).fines(p.getUUID()) <= 0;
    }

    /** Действует ли справка о несудимости. */
    public static boolean certified(ServerPlayer p) {
        LawData.Record r = LawData.get(p.level().getServer()).records.get(p.getUUID());
        return r != null && r.certUntil > BankService.now(p.level().getServer()) && r.wanted.isEmpty();
    }

    /** Точки на дорогах города: недалеко от участка и друг от друга на удобном расстоянии, на земле (не мост и не тоннель). */
    private static long[] points(MinecraftServer server, BlockPos from, int count, int min, int max) {
        RandomSource r = server.overworld().getRandom();
        List<BlockPos> all = new ArrayList<>();
        for (RoadNet.Edge e : RoadNet.get(server).edges) {
            for (int i = 8; i < e.n() - 8; i += 7) {
                double q = Math.hypot(e.xs[i] - from.getX(), e.zs[i] - from.getZ());
                if (e.kind[i] == 0 && q >= min && q <= max) {
                    float[] dir = e.dir(i);
                    int side = e.width() / 2 + 2;
                    all.add(new BlockPos((int)Math.floor(e.xs[i] - dir[1] * side), (int)Math.ceil(e.top(i)), (int)Math.floor(e.zs[i] + dir[0] * side)));
                }
            }
        }

        if (all.size() < count) {
            return new long[0];
        }

        long[] out = new long[count];
        BlockPos at = from;
        for (int k = 0; k < count; k++) {
            BlockPos best = null;
            double bs = Double.MAX_VALUE;
            for (int t = 0; t < 40; t++) {
                BlockPos c = all.get(r.nextInt(all.size()));
                double q = Math.sqrt(c.distSqr(at));
                double s = Math.abs(q - (count == 1 ? (min + max) / 2.0 : 90.0)) + r.nextDouble() * 40.0;
                for (int j = 0; j < k; j++) {
                    s += Math.max(0.0, 60.0 - Math.sqrt(c.distSqr(BlockPos.of(out[j])))) * 5.0;
                }

                if (s < bs) {
                    bs = s;
                    best = c;
                }
            }

            out[k] = best.asLong();
            at = best;
        }

        return out;
    }

    private static String start(ServerPlayer p, LawData.Record r, int task) {
        MinecraftServer server = p.level().getServer();
        long now = BankService.now(server);
        if (!clean(p, r)) {
            return "Сначала разберитесь с законом: дружинник не может быть с долгами и в розыске.";
        }

        if (r.task != 0) {
            return "Сначала закончите текущее задание.";
        }

        if (now < r.restUntil) {
            return "Отдохните: следующее задание — через " + Math.max(1L, (r.restUntil - now) / 1200L) + " мин.";
        }

        BlockPos home = porch(server);
        r.points = points(server, home, task == 1 ? 4 : 1, task == 1 ? 24 : 70, task == 1 ? 260 : 220);
        if (r.points.length == 0) {
            return "Сейчас в городе всё спокойно. Загляните позже.";
        }

        r.task = task;
        r.step = 0;
        r.taskUntil = now + (task == 1 ? 24000L : 18000L);
        LawData.get(server).setDirty();
        return task == 1
            ? "Обход начат: четыре точки, стрелка внизу экрана ведёт к каждой."
            : "Ориентировка: " + MOST[Math.floorMod(LawData.get(server).most, MOST.length)] + ". Видели недалеко — идите по стрелке и коснитесь его три раза.";
    }

    private static void finish(ServerPlayer p, LawData.Record r, int pay, String what) {
        MinecraftServer server = p.level().getServer();
        int before = rank(r);
        if (r.task == 1) {
            r.patrols++;
        } else {
            r.catches++;
        }

        r.task = 0;
        r.points = new long[0];
        r.step = 0;
        r.restUntil = BankService.now(server) + 6000L;
        LawData.get(server).setDirty();
        Wallet.earn(p, pay, what);
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.1F);
        ModChat.send(p, LawService.police(what + ": +" + Wallet.text(p, pay) + ". Спасибо за службу!"));
        if (rank(r) > before) {
            ModChat.send(p, LawService.police("Вам присвоено звание «" + RANKS[rank(r)] + "». Снаряжение — у начальника участка."));
        }
    }

    public static void caught(ServerPlayer p, String name) {
        MinecraftServer server = p.level().getServer();
        LawData d = LawData.get(server);
        LawData.Record r = d.record(p.getUUID());
        SUSPECTS.remove(p.getUUID());
        if (r.task == 2) {
            d.most++;
            finish(p, r, huntPay(r), "Задержание: " + name);
            if (ready(server) && server.overworld().isLoaded(plot(d).at(8, 1, 5))) {
                poster(server.overworld(), d);
            }
        }
    }

    private static void tasks(MinecraftServer server, LawData d) {
        long now = BankService.now(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            LawData.Record r = d.records.get(p.getUUID());
            if (r == null || r.task == 0) {
                continue;
            }

            if (r.jailed || !r.wanted.isEmpty()) {
                r.task = 0;
                d.setDirty();
                continue;
            }

            if (now > r.taskUntil) {
                r.task = 0;
                r.restUntil = now + 3000L;
                d.setDirty();
                ModChat.send(p, LawService.police("Время вышло — задание передали другому наряду."));
                continue;
            }

            if (p.level() != server.overworld() || Country.away(p)) {
                continue;
            }

            BlockPos at = BlockPos.of(r.points[r.step]);
            double dist = Math.hypot(at.getX() + 0.5 - p.getX(), at.getZ() + 0.5 - p.getZ());
            if (r.task == 1) {
                if (dist < 5.0 && Math.abs(p.getY() - at.getY()) < 8.0) {
                    r.step++;
                    d.setDirty();
                    p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.0F, 1.0F + r.step * 0.15F);
                    if (r.step >= r.points.length) {
                        finish(p, r, patrolPay(r), "Обход завершён");
                    } else {
                        p.displayClientMessage(Component.literal("Здесь спокойно. Следующая точка — " + (r.step + 1) + " из " + r.points.length).withStyle(ChatFormatting.GREEN), true);
                    }
                } else {
                    Guide.point(p, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, "Обход " + (r.step + 1) + "/" + r.points.length);
                }
            } else {
                hunt(server, p, at, dist);
            }
        }
    }

    private static void hunt(MinecraftServer server, ServerPlayer p, BlockPos at, double dist) {
        ServerLevel level = server.overworld();
        UUID id = SUSPECTS.get(p.getUUID());
        if (id != null && level.getEntity(id) instanceof SuspectEntity s && s.isAlive()) {
            Guide.point(p, s.getX(), s.getY(), s.getZ(), "Подозреваемый");
            return;
        }

        SUSPECTS.remove(p.getUUID());
        if (dist > 40.0 || !level.isLoaded(at)) {
            Guide.point(p, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, "Видели здесь");
            return;
        }

        RandomSource r = p.getRandom();
        for (int i = 0; i < 24; i++) {
            int x = at.getX() + r.nextInt(13) - 6;
            int z = at.getZ() + r.nextInt(13) - 6;
            int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos q = new BlockPos(x, y, z);
            if (Math.abs(y - at.getY()) > 5 || !level.getFluidState(q.below()).isEmpty() || Math.hypot(x - p.getX(), z - p.getZ()) < 9.0) {
                continue;
            }

            SuspectEntity s = ModEntities.SUSPECT.create(level, EntitySpawnReason.EVENT);
            if (s != null) {
                s.setup(p, MOST[Math.floorMod(LawData.get(server).most, MOST.length)]);
                s.snapTo(x + 0.5, y, z + 0.5, r.nextFloat() * 360.0F, 0.0F);
                level.addFreshEntity(s);
                SUSPECTS.put(p.getUUID(), s.getUUID());
                p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 0.6F);
                ModChat.send(p, LawService.police("Подозреваемый рядом! Подойдите и коснитесь его три раза — он будет вырываться."));
            }

            return;
        }
    }

    // ------------------------------------------------------------------ такт

    public static void tick(MinecraftServer server) {
        LawData d = LawData.get(server);
        ServerLevel level = server.overworld();
        if (d.house == 0) {
            choose(server, level, d);
        } else if (d.house == 1 && d.hcols >= 0) {
            construct(server, level, d);
        } else if (d.house == 2) {
            wide(server, level, d);
        }

        int t = server.getTickCount();
        if (t % 40 == 1 && ready(server) && d.look < PoliceStation.LOOK) {
            renew(level, d);
        }

        if (t % 40 == 21 && ready(server)) {
            staff(server, level, d);
            shelter(server, level, d);
        }

        if (t % 10 == 4) {
            tasks(server, d);
        }
    }

    // ------------------------------------------------------------------ меню

    private static int phones(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            n += p.getInventory().getItem(i).is(ModItems.PHONE) ? 1 : 0;
        }

        return n;
    }

    public static Menu menu(ServerPlayer p, OfficerEntity npc) {
        MinecraftServer server = p.level().getServer();
        LawData.Record r = LawData.get(server).record(p.getUUID());
        BankData bank = BankData.get(server);
        long now = BankService.now(server);
        Menu m = new Menu(npc);
        if (npc.role() == OfficerEntity.DUTY) {
            int owed = bank.fines(p.getUUID());
            m.line(!r.wanted.isEmpty() ? "Так-так… да вы же в розыске!" : owed > 0 ? "За вами неоплаченный штраф." : "Доброго дня! По вам всё чисто.");
            if (!r.wanted.isEmpty()) {
                m.line("Дело: " + r.wanted + "." + Crime.more(r));
                boolean fine = r.wanted.equals("неуплата штрафа") && owed > 0;
                m.item(2, 0, "Явка с повинной", r.fugitive ? "Обратно в колонию: досидеть остаток, без прибавки и без суда." : Crime.petty(r.wanted) ? "Срок вдвое меньше: " + Math.max(30, r.sentence / 2) + " сек. вместо " + Math.max(60, r.sentence) + (fine ? ". Или просто оплатите штраф ниже." : ".") : "Дело серьёзное: допрос и суд будут, но явка сильно смягчает приговор.", true);
            }

            if (owed > 0) {
                int pay = fineAt(p, r);
                m.item(1, 0, "Оплатить штраф — " + Wallet.text(p, pay), "Полная сумма " + Wallet.text(p, owed) + ", в участке скидка " + discount(r) + "%.", true);
            }

            boolean cert = r.certUntil > now;
            m.item(
                3, 0, "Справка о несудимости — " + Wallet.text(p, CERT_PRICE),
                cert ? "Действует ещё " + Math.max(1L, (r.certUntil - now) / 24000L) + " дн." : "Нужна на границе во время войны: с ней проверка короче. Действует " + CERT_DAYS + " дней.", clean(p, r) && !cert && !Convict.active(p)
            );
            if (com.mavmavcat.domkredit.war.Hours.war(server)) {
                boolean has = com.mavmavcat.domkredit.war.Hours.pass(p);
                m.item(
                    5, 0, has ? "Пропуск на ночь — есть" : "Пропуск на комендантский час — " + Wallet.text(p, PASS_PRICE),
                    "С " + com.mavmavcat.domkredit.war.Hours.curfewText(false).replace("–", " до ") + " на улицах города патруль. Пропуск — на 5 дней, действует и в Штайнбурге" + (r.volunteer ? "; дружинникам бесплатно." : "."), clean(p, r) && !has
                );
            }

            if (Convict.active(p)) {
                String no = Convict.early(p, r, now);
                m.item(
                    9, 0, "Снять судимость досрочно — " + Wallet.text(p, Convict.fee(p)),
                    no != null ? no : "Погаснет сама через " + Convict.days(p) + " дн. А можно сегодня" + (Convict.praise(p).isEmpty() ? "." : ": с характеристикой от «" + Convict.praise(p) + "» вдвое дешевле."), no == null
                );
            }

            m.item(6, 0, "Кодекс Кредитограда", "Все статьи, наказания и права — одной книгой. Бесплатно: читайте, пригодится.", true);
            if (r.arrests > 0) {
                m.line("Задержаний: " + r.arrests + ".");
            }
        } else if (npc.role() == OfficerEntity.CHIEF) {
            if (!r.volunteer) {
                m.line("Городу нужны дружинники.").line("Обходы улиц и розыск — за кредо. Звание растёт с каждым выходом.");
                m.item(1, 0, "Вступить в дружину", clean(p, r) ? "Скидка на штрафы сразу 30%." : "Сначала разберитесь со штрафами и розыском.", clean(p, r));
            } else {
                int k = rank(r);
                int score = r.patrols + r.catches * 2;
                m.line(RANKS[k] + ". Обходов: " + r.patrols + ", задержаний: " + r.catches + ".");
                m.line(k + 1 < RANKS.length ? "До звания «" + RANKS[k + 1] + "» — ещё " + (RANK_AT[k + 1] - score) + " (задержание считается за два)." : "Выше звания нет: город вами гордится.");
                if (r.task != 0) {
                    m.item(4, 0, "Отказаться от задания", r.task == 1 ? "Сейчас: обход, точка " + (r.step + 1) + " из " + r.points.length + "." : "Сейчас: розыск.", true);
                } else {
                    long rest = r.restUntil - now;
                    String wait = rest > 0L ? " Отдых ещё " + Math.max(1L, rest / 1200L) + " мин." : "";
                    m.item(2, 0, "Обход города — " + Wallet.text(p, patrolPay(r)), "Четыре точки на улицах, стрелка покажет дорогу." + wait, rest <= 0L && clean(p, r));
                    m.item(3, 0, "Розыск — " + Wallet.text(p, huntPay(r)), MOST[Math.floorMod(LawData.get(server).most, MOST.length)] + ": " + DEEDS[Math.floorMod(LawData.get(server).most, DEEDS.length)] + "." + wait, rest <= 0L && clean(p, r));
                }

                for (int g = 1; g <= 3; g++) {
                    if (k >= g && (r.gear & 1 << g) == 0) {
                        m.item(5, g, "Получить снаряжение", GEAR[g], true);
                        break;
                    }
                }
            }
        } else {
            m.line("Бюро находок. Что потеряли?");
            m.item(1, 0, "Телефон взамен потерянного — " + Wallet.text(p, PHONE_PRICE), phones(p) > 0 ? "Телефон у вас с собой." : "Дешевле, чем новый.", phones(p) == 0);
            int shown = 0;
            for (BankData.OwnedCar c : bank.cars) {
                if (c.owner.equals(p.getUUID()) && shown < 4) {
                    shown++;
                    m.item(2, c.id, "Пригнать «" + CarType.byId(c.type).title + "» — " + Wallet.text(p, TOW_PRICE), "Эвакуатор поставит машину на площадку у участка, где бы она ни стояла.", true);
                }
            }

            int lost = LostFound.count(p);
            m.item(3, 0, "Забрать находки (" + lost + ")", lost > 0 ? "Вещи, которые вы обронили и не успели подобрать." : "Если обронённые вещи пропали — ищите их здесь.", lost > 0);
        }

        return m;
    }

    private static final int PASS_PRICE = 16;
    private static final String[] GEAR = new String[]{"", "Подзорная труба и сухпаёк.", "Щит и железный нагрудник.", "Именной тотем почётного дружинника."};

    public static String act(ServerPlayer p, OfficerEntity npc, int a, int b) {
        MinecraftServer server = p.level().getServer();
        LawData law = LawData.get(server);
        LawData.Record r = law.record(p.getUUID());
        BankData bank = BankData.get(server);
        long now = BankService.now(server);
        if (npc.role() == OfficerEntity.DUTY) {
            switch (a) {
                case 1: {
                    int pay = fineAt(p, r);
                    if (pay <= 0) {
                        return "Штрафов нет.";
                    }

                    String lack = Wallet.pay(p, pay, "штраф в участке");
                    if (lack != null) {
                        return lack;
                    }

                    bank.clearFines(p.getUUID(), BankData.Fine.PAID);
                    p.level().playSound(null, npc.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.NEUTRAL, 1.0F, 1.0F);
                    return "Штраф оплачен: " + Wallet.text(p, pay) + ". Квитанция подшита.";
                }
                case 2:
                    if (r.wanted.isEmpty()) {
                        return "Вы не в розыске.";
                    }

                    if (Shift.why(server) == Shift.ALARM) {
                        return "Похвально, но сейчас тревога: никого не оформляем. Марш в укрытие, приходите после отбоя.";
                    }

                    if (r.fugitive && Campus.ready(server)) {
                        Breakout.surrender(p, npc);
                        return null;
                    }

                    if (Custody.busy(p)) {
                        return "Одну минуту.";
                    }

                    Custody.surrender(p, npc);
                    return null;
                case 6: {
                    for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                        if (p.getInventory().getItem(i).is(Items.WRITTEN_BOOK) && p.getInventory().getItem(i).getHoverName().getString().contains("Кодекс")) {
                            return "Одного кодекса на человека достаточно. Он у вас в кармане.";
                        }
                    }

                    BankService.give(p, Code.book());
                    return "Держите. Закладка — на правах задержанного. Просто так, на всякий случай.";
                }
                case 5: {
                    if (!clean(p, r)) {
                        return "Сначала закройте штрафы и розыск.";
                    }

                    if (com.mavmavcat.domkredit.war.Hours.pass(p)) {
                        return "Пропуск уже есть.";
                    }

                    String lack = r.volunteer ? null : Wallet.pay(p, PASS_PRICE, "пропуск на ночь");
                    if (lack != null) {
                        return lack;
                    }

                    com.mavmavcat.domkredit.war.Hours.grant(p, 5);
                    return "Пропуск выдан на 5 дней. Патрулю покажут его в базе — носить с собой не нужно.";
                }
                case 9:
                    return Convict.remove(p, r, now);
                case 3: {
                    if (!clean(p, r) || Convict.active(p)) {
                        return Convict.active(p) ? "Справку не дам: судимость не погашена." : "Справку не дам: сначала штрафы и розыск.";
                    }

                    if (r.certUntil > now) {
                        return "Ваша справка ещё действует.";
                    }

                    String lack = Wallet.pay(p, CERT_PRICE, "справка о несудимости");
                    if (lack != null) {
                        return lack;
                    }

                    r.certUntil = now + CERT_DAYS * 24000L;
                    law.setDirty();
                    ItemStack paper = new ItemStack(Items.PAPER);
                    paper.set(DataComponents.ITEM_NAME, Component.literal("Справка о несудимости"));
                    paper.set(
                        DataComponents.LORE,
                        new ItemLore(
                            List.of(
                                lore("Выдана: " + p.getName().getString(), ChatFormatting.GRAY),
                                lore("Участок полиции Кредитограда", ChatFormatting.BLUE),
                                lore("Запись в базе действует " + CERT_DAYS + " игровых дней", ChatFormatting.DARK_GRAY)
                            )
                        )
                    );
                    BankService.give(p, paper);
                    return "Готово. Справка у вас, запись — в базе.";
                }
                default:
                    return null;
            }
        } else if (npc.role() == OfficerEntity.CHIEF) {
            if (a == 1) {
                if (r.volunteer || !clean(p, r)) {
                    return r.volunteer ? "Вы уже в дружине." : "Сначала разберитесь с законом.";
                }

                r.volunteer = true;
                law.setDirty();
                return "Добро пожаловать в дружину! Начните с обхода.";
            }

            if (!r.volunteer) {
                return null;
            }

            if (a == 2 || a == 3) {
                return start(p, r, a - 1);
            }

            if (a == 4 && r.task != 0) {
                r.task = 0;
                r.restUntil = now + 1200L;
                law.setDirty();
                return "Задание снято.";
            }

            if (a == 5 && b >= 1 && b <= 3 && rank(r) >= b && (r.gear & 1 << b) == 0) {
                r.gear |= 1 << b;
                law.setDirty();
                if (b == 1) {
                    BankService.give(p, new ItemStack(Items.SPYGLASS));
                    BankService.give(p, new ItemStack(Items.BREAD, 8));
                } else if (b == 2) {
                    BankService.give(p, new ItemStack(Items.SHIELD));
                    BankService.give(p, new ItemStack(Items.IRON_CHESTPLATE));
                } else {
                    ItemStack totem = new ItemStack(Items.TOTEM_OF_UNDYING);
                    totem.set(DataComponents.ITEM_NAME, Component.literal("Тотем почётного дружинника"));
                    BankService.give(p, totem);
                }

                return "Распишитесь здесь. Носите с честью!";
            }

            return null;
        } else {
            return switch (a) {
                case 1 -> {
                    if (phones(p) > 0) {
                        yield "Телефон у вас с собой.";
                    }

                    String lack = Wallet.pay(p, PHONE_PRICE, "телефон в бюро находок");
                    if (lack == null) {
                        BankService.give(p, new ItemStack(ModItems.PHONE));
                    }

                    yield lack != null ? lack : "Вот, как новенький. SIM ваша — номер сохранён.";
                }
                case 2 -> deliver(p, b);
                case 3 -> LostFound.take(p, LOST_TAKE);
                default -> null;
            };
        }
    }

    /** Дежурный за стойкой, если он сейчас в игре. */
    static OfficerEntity duty(MinecraftServer server) {
        return STAFF[0] != null && server.overworld().getEntity(STAFF[0]) instanceof OfficerEntity o && o.isAlive() ? o : null;
    }

    private static Component lore(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(s -> s.withItalic(false).withColor(color));
    }

    /** Эвакуатор ставит машину на площадку участка: старая исчезает, где бы ни стояла, ключи остаются недействительными. */
    private static String deliver(ServerPlayer p, int carId) {
        MinecraftServer server = p.level().getServer();
        ServerLevel level = server.overworld();
        BankData bank = BankData.get(server);
        BankData.OwnedCar c = bank.car(carId);
        RoadNet.Node n = node(server);
        if (c == null || !c.owner.equals(p.getUUID()) || n == null) {
            return "Такой машины за вами нет.";
        }

        CarType type = CarType.byId(c.type);
        for (int i = 0; i < 25; i++) {
            int x = n.x + (i % 5 - 2) * 3;
            int z = n.z + (i / 5 - 2) * 3;
            int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - n.y) > 2) {
                continue;
            }

            CarEntity car = ModEntities.car(type).create(level, EntitySpawnReason.EVENT);
            if (car == null) {
                return "Эвакуатор сломался. Попробуйте позже.";
            }

            car.snapTo(x + 0.5, y, z + 0.5, n.dir, 0.0F);
            car.setYBodyRot(n.dir);
            car.setYHeadRot(n.dir);
            if (!level.noCollision(car) || !level.getEntitiesOfClass(CarEntity.class, car.getBoundingBox().inflate(0.4)).isEmpty()) {
                car.discard();
                continue;
            }

            String lack = Wallet.pay(p, TOW_PRICE, "эвакуатор");
            if (lack != null) {
                car.discard();
                return lack;
            }

            BankService.recallCar(p, c);
            c.token++;
            c.parked = true;
            c.lastPos = new BlockPos(x, y, z);
            bank.setDirty();
            car.setOwner(p.getUUID(), c.id, c.token);
            level.addFreshEntity(car);
            return "«" + type.title + "» стоит на площадке у участка.";
        }

        return "На площадке у участка нет свободного места.";
    }

    // ------------------------------------------------------------------ телефон

    public static JsonObject json(ServerPlayer p) {
        JsonObject o = new JsonObject();
        MinecraftServer server = p.level().getServer();
        LawData.Record r = LawData.get(server).records.get(p.getUUID());
        BlockPos at = porch(server);
        if (at != null) {
            o.addProperty("where", Guide.where(p, at.getX(), at.getZ()));
        }

        o.addProperty("ready", ready(server));
        o.addProperty("discount", r == null ? 25 : discount(r));
        if (r != null) {
            o.addProperty("volunteer", r.volunteer);
            o.addProperty("rank", RANKS[rank(r)]);
            o.addProperty("patrols", r.patrols);
            o.addProperty("catches", r.catches);
            o.addProperty("task", r.task);
            o.addProperty("cert", r.certUntil > BankService.now(server));
        }

        return o;
    }

    /** Проверка: построить сейчас же. */
    public static int debugFloor(MinecraftServer server) {
        return LawData.get(server).hy;
    }

    public static String debugBuild(MinecraftServer server) {
        LawData d = LawData.get(server);
        return "house=" + d.house + " cols=" + d.hcols + " at=" + d.hx + "," + d.hy + "," + d.hz + " turn=" + d.hturn + " hutGone=" + d.hutGone;
    }
}

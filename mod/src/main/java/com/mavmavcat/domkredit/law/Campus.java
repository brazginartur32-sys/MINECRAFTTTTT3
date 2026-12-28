package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.grid.Plot;
import com.mavmavcat.domkredit.mobile.MobileConfig;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.RoadTerrain;
import com.mavmavcat.domkredit.road.SignView;
import com.mavmavcat.domkredit.road.Zones;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

/**
 * Где стоят суд и колония: 2,6–3,5 тысячи блоков от Кредитограда, в стороне от железной дороги, чтобы случайно не наткнуться.
 * Место ищется в фоне и только когда кто-то всерьёз попался; строится, пока идут задержание и допрос.
 */
public final class Campus {
    private static TicketType ticket;
    private static final ExecutorService PLANNER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "domkredit-court-planner");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static boolean wanted;
    private static CompletableFuture<List<int[]>> planning;
    private static List<int[]> options;
    private static int waits;

    private Campus() {
    }

    public static void init() {
        ticket = Registry.register(BuiltInRegistries.TICKET_TYPE, DomKredit.id("court_build"), new TicketType(100L, 2));
    }

    public static void reset() {
        wanted = false;
        planning = null;
        options = null;
        waits = 0;
        fresh = -1;
    }

    /** Пора готовить суд: первое серьёзное дело. */
    public static void want(MinecraftServer server) {
        wanted = true;
    }

    public static boolean ready(MinecraftServer server) {
        LawData d = LawData.get(server);
        return d.camp == 1 && d.ccols < 0;
    }

    static boolean nowhere(MinecraftServer server) {
        return LawData.get(server).camp == 2;
    }

    static Plot plot(LawData d) {
        return plot(d.cx, d.cy, d.cz);
    }

    private static Plot plot(int x, int y, int z) {
        return new Plot(CampusPlan.get(), CampusPlan.W, CampusPlan.D, CampusPlan.H, x, y, z, 0, CampusPlan.SKIRT);
    }

    static Vec3 at(MinecraftServer server, double u, double y, double t) {
        LawData d = LawData.get(server);
        return new Vec3(d.cx + u, d.cy + y, d.cz + t);
    }

    /** Территория суда и колонии: ломать нельзя, монстров нет. */
    public static boolean inside(MinecraftServer server, double x, double z) {
        LawData d = LawData.get(server);
        return d.camp == 1 && x >= d.cx - CampusPlan.SKIRT && z >= d.cz - CampusPlan.SKIRT && x < d.cx + CampusPlan.W + CampusPlan.SKIRT && z < d.cz + CampusPlan.D + CampusPlan.SKIRT;
    }

    static boolean near(MinecraftServer server, double x, double z) {
        LawData d = LawData.get(server);
        return d.camp == 1 && Math.hypot(x - d.cx - CampusPlan.W / 2.0, z - d.cz - CampusPlan.D / 2.0) < 700.0;
    }

    // ------------------------------------------------------------------ поиск места

    private static List<int[]> search(ServerLevel level, int hx, int hz, double away, long seed) {
        RoadTerrain land = new RoadTerrain(level);
        Random rnd = new Random(seed * 31L + 4177L);
        List<double[]> good = new ArrayList<>();
        long until = System.currentTimeMillis() + 45000L;
        for (int pass = 0; pass < 2 && good.size() < 6; pass++) {
            for (int k = 0; k < 900 && System.currentTimeMillis() < until && good.size() < 40; k++) {
                double a = away + (rnd.nextDouble() - 0.5) * (pass == 0 ? Math.PI * 0.9 : Math.PI * 1.5);
                double r = pass == 0 ? 2600.0 + rnd.nextDouble() * 900.0 : 2000.0 + rnd.nextDouble() * 2400.0;
                int x = hx + (int)Math.round(Math.cos(a) * r) - CampusPlan.W / 2;
                int z = hz + (int)Math.round(Math.sin(a) * r) - CampusPlan.D / 2;
                double[] c = rate(land, x, z, pass == 0 ? 7 : 13);
                if (c != null) {
                    good.add(c);
                }
            }
        }

        good.sort((p, q) -> Double.compare(p[3], q[3]));
        List<int[]> out = new ArrayList<>();
        for (double[] g : good) {
            if (out.size() >= 8 || System.currentTimeMillis() > until + 20000L) {
                break;
            }

            int x = (int)g[0];
            int z = (int)g[2];
            boolean clear = true;
            for (int[] v : Zones.find(level, x + CampusPlan.W / 2, z + CampusPlan.D / 2, 120)) {
                clear &= v[2] < x - 16 || v[0] > x + CampusPlan.W + 16 || v[3] < z - 16 || v[1] > z + CampusPlan.D + 16;
            }

            if (clear) {
                out.add(new int[]{x, (int)g[1], z});
            }
        }

        return out;
    }

    private static double[] rate(RoadTerrain land, int x, int z, int limit) {
        int[] h = new int[14 * 10];
        int n = 0;
        // сперва углы и середина: почти все плохие места отпадают сразу
        int lo = Integer.MAX_VALUE;
        int hi = Integer.MIN_VALUE;
        for (int[] q : new int[][]{{0, 0}, {CampusPlan.W, 0}, {0, CampusPlan.D}, {CampusPlan.W, CampusPlan.D}, {CampusPlan.W / 2, CampusPlan.D / 2}}) {
            if (land.depth(x + q[0], z + q[1]) > 0) {
                return null;
            }

            int s = land.surface(x + q[0], z + q[1]);
            lo = Math.min(lo, s);
            hi = Math.max(hi, s);
        }

        if (hi - lo > limit + 2) {
            return null;
        }

        for (int i = 0; i <= CampusPlan.W; i += 8) {
            for (int j = 0; j <= CampusPlan.D; j += 8) {
                if (land.depth(x + i, z + j) > 0) {
                    return null;
                }

                h[n++] = land.surface(x + i, z + j);
            }
        }

        int[] v = Arrays.copyOf(h, n);
        Arrays.sort(v);
        int y = v[n / 2];
        if (v[n - 1] - y > limit || y - v[0] > limit) {
            return null;
        }

        double cost = 0.0;
        for (int q : v) {
            cost += Math.abs(q - y);
        }

        return new double[]{x, y, z, cost / n};
    }

    private static boolean taken(ServerLevel level, RoadNet net, int x, int z) {
        for (RoadNet.Node n : net.nodes) {
            if (Math.hypot(n.x - x - CampusPlan.W / 2.0, n.z - z - CampusPlan.D / 2.0) < 240.0) {
                return true;
            }
        }

        for (int i = -16; i <= CampusPlan.W + 16; i += 6) {
            for (int j = -16; j <= CampusPlan.D + 16; j += 6) {
                if (RoadService.footprint(x + i, z + j) >= 0 || RailService.near(x + i, z + j) || !level.getWorldBorder().isWithinBounds(x + i, z + j)) {
                    return true;
                }
            }
        }

        return Country.foreignAt(x, z) || Country.foreignAt(x + CampusPlan.W, z + CampusPlan.D);
    }

    private static void choose(MinecraftServer server, ServerLevel level, LawData d) {
        RoadNet net = RoadNet.get(server);
        if (options == null) {
            if (planning == null) {
                if (!net.ready) {
                    return;
                }

                double away = level.getSeed() % 628L / 100.0;
                RailLine rail = RailService.line();
                if (rail != null && rail.route.n > 1) {
                    int e = rail.route.n - 1;
                    away = Math.atan2(rail.route.z[e] - net.hubZ, rail.route.x[e] - net.hubX) + Math.PI;
                }

                double dir = away;
                planning = CompletableFuture.supplyAsync(() -> search(level, net.hubX, net.hubZ, dir, level.getSeed()), PLANNER);
                return;
            }

            if (!planning.isDone()) {
                return;
            }

            try {
                options = new ArrayList<>(planning.join());
            } catch (RuntimeException e) {
                DomKredit.LOGGER.error("Суд: поиск места не удался", e);
                options = new ArrayList<>();
            }

            options.removeIf(o -> taken(level, net, o[0], o[2]));
            DomKredit.LOGGER.info("Суд и колония: подходящих мест {}", options.size());
            planning = null;
            waits = 0;
        }

        if (options.isEmpty()) {
            d.camp = 2;
            d.setDirty();
            DomKredit.LOGGER.info("Суд и колония: места нет, заседания будут по видеосвязи");
            return;
        }

        int[] o = options.get(0);
        Plot p = plot(o[0], o[1], o[2]);
        if (!p.load(level, ticket)) {
            if (++waits > 2400) {
                waits = 0;
                options.remove(0);
            }

            return;
        }

        waits = 0;
        int[] h = new int[CampusPlan.W * CampusPlan.D / 16 + 200];
        int n = 0;
        for (int i = 0; i < CampusPlan.W; i += 4) {
            for (int j = 0; j < CampusPlan.D; j += 4) {
                h[n++] = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, o[0] + i, o[2] + j) - 1;
            }
        }

        h = Arrays.copyOf(h, n);
        Arrays.sort(h);
        int y = h[n / 2];
        if (!plot(o[0], y, o[2]).natural(level, 3, null)) {
            options.remove(0);
            return;
        }

        d.camp = 1;
        d.cx = o[0];
        d.cy = y;
        d.cz = o[2];
        d.ccols = 0;
        d.setDirty();
        options = null;
        DomKredit.LOGGER.info("Суд и колония будут в ({}, {}, {})", d.cx, d.cy, d.cz);
    }

    // ------------------------------------------------------------------ стройка

    private static void construct(ServerLevel level, LawData d) {
        Plot p = plot(d);
        if (!p.load(level, ticket)) {
            return;
        }

        long until = System.nanoTime() + MobileConfig.get().budgetNs(5000000L, 3);
        int all = p.columns();
        while (d.ccols < all && System.nanoTime() < until) {
            for (int i = 0; i < 8 && d.ccols < all; i++, d.ccols++) {
                p.column(level, d.ccols);
            }
        }

        if (d.ccols >= all) {
            signs(level, d);
            d.ccols = -1;
            d.clook = CampusPlan.LOOK;
            DomKredit.LOGGER.info("Суд и колония построены: ({}, {}, {})", d.cx, d.cy, d.cz);
        }

        d.setDirty();
    }

    /** Сколько столбцов новой колонии уже легло поверх старой; −1 — ещё не начинали. */
    private static int fresh = -1;

    /**
     * Колония из прошлой версии: новый чертёж ложится поверх, столбец за столбцом, пока место в памяти и никого никуда не ведут.
     * Меняются только отличия, поэтому сидеть при этом можно.
     */
    private static void renew(MinecraftServer server, ServerLevel level, LawData d) {
        Plot p = plot(d);
        if (server.getTickCount() % 2 != 0 || !p.load(level, null)) {
            return;
        }

        for (ServerPlayer q : level.players()) {
            if (inside(server, q.getX(), q.getZ()) && (Custody.busy(q) || Life.firm(q))) {
                return;
            }
        }

        if (fresh < 0) {
            // разбитое сперва возвращаем, иначе ремонтники потом поставят старое
            com.mavmavcat.domkredit.war.WarService.settle(level, d.cx, d.cz, d.cx + CampusPlan.W - 1, d.cz + CampusPlan.D - 1);
            fresh = 0;
            DomKredit.LOGGER.info("Колония: перестраиваем по новому чертежу");
        }

        long until = System.nanoTime() + MobileConfig.get().budgetNs(4000000L, 3);
        int all = p.columns();
        while (fresh < all && System.nanoTime() < until) {
            for (int i = 0; i < 16 && fresh < all; i++, fresh++) {
                p.column(level, fresh);
            }
        }

        if (fresh < all) {
            return;
        }

        fresh = -1;
        signs(level, d);
        d.clook = CampusPlan.LOOK;
        d.setDirty();
        for (ServerPlayer q : level.players()) {
            LawData.Record r = d.records.get(q.getUUID());
            if (r != null && r.jailed && r.stage == LawData.Record.COLONY) {
                if (!level.noCollision(q, q.getBoundingBox().deflate(0.05))) {
                    Colony.toBed(q);
                }

                Colony.tell(q, "Пока вы сидели, колонию отремонтировали: крыши, койки в два яруса, прачечная за столовой. Стены, увы, тоже целы.");
            }
        }

        DomKredit.LOGGER.info("Колония перестроена");
    }

    /** Книга на пюпитр: кодекс в библиотеке можно читать прямо там. */
    private static void books(ServerLevel level, LawData d) {
        net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(d.cx + CampusPlan.LAW[0], d.cy + 1, d.cz + CampusPlan.LAW[2]);
        if (level.getBlockEntity(at) instanceof net.minecraft.world.level.block.entity.LecternBlockEntity l && !l.hasBook()) {
            l.setBook(Code.book());
            level.setBlock(at, level.getBlockState(at).setValue(net.minecraft.world.level.block.LecternBlock.HAS_BOOK, true), Plot.FLAGS);
        }
    }

    private static void sign(ServerLevel level, LawData d, String tag, String text, double u, double y, double t, Direction face, int bg, int fg, float scale) {
        SignView.put(level, "dkm_court_" + tag, text, d.cx + u, d.cy + y, d.cz + t, face.toYRot(), bg, fg, scale);
    }

    private static void signs(ServerLevel level, LawData d) {
        books(level, d);
        int dark = -15060854;
        sign(level, d, "a", "ОКРУЖНОЙ СУД", 17.5, 8.05, 9.94, Direction.NORTH, 0, -13096418, 3.4F);
        sign(level, d, "b", "Зал заседаний", 17.5, 4.2, 18.94, Direction.NORTH, dark, -1, 0.8F);
        sign(level, d, "c", "Исправительная колония № 7", 67.5, 5.3, 11.94, Direction.NORTH, dark, -1, 1.5F);
        sign(level, d, "d", "КПП", 67.5, 3.3, 11.94, Direction.NORTH, dark, -1, 0.7F);
        sign(level, d, "e", "НАЧАЛЬНИК", 48.5, 3.4, 23.06, Direction.SOUTH, dark, -1, 0.7F);
        sign(level, d, "f", "МЕДЧАСТЬ", 56.5, 3.4, 23.06, Direction.SOUTH, -5570561 & -65536 | 0xB02A2A, -1, 0.7F);
        sign(level, d, "g", "БАРАК № 1", 50.5, 3.4, 33.94, Direction.NORTH, dark, -1, 0.8F);
        sign(level, d, "h", "СТОЛОВАЯ · ЛАРЁК", 71.0, 3.4, 33.94, Direction.NORTH, dark, -1, 0.8F);
        sign(level, d, "i", "ШВЕЙНЫЙ ЦЕХ", 81.94, 3.4, 24.5, Direction.WEST, dark, -1, 0.8F);
        sign(level, d, "j", "ШИЗО", 83.94, 3.4, 39.5, Direction.WEST, dark, -1, 0.8F);
        sign(level, d, "k", "БИБЛИОТЕКА", 51.5, 3.4, 49.94, Direction.NORTH, dark, -1, 0.8F);
        sign(level, d, "l", "Таксофон", 61.06, 2.2, 20.5, Direction.EAST, dark, -1, 0.5F);
        sign(level, d, "m", "Ткань", 94.94, 2.5, 21.5, Direction.WEST, 0, -1, 0.7F);
        sign(level, d, "n", "Готовые рукавицы", 94.94, 2.2, 27.5, Direction.WEST, 0, -1, 0.6F);
        sign(level, d, "o", "Раздача", 69.0, 3.4, 45.94, Direction.NORTH, 0, -13096418, 0.7F);
        sign(level, d, "p", "Ларёк", 77.0, 3.6, 45.94, Direction.NORTH, 0, -13096418, 0.7F);
        sign(
            level, d, "q", "РАСПОРЯДОК\n6 — подъём, проверка\n7 — завтрак\n8–12 — работа\n12 — обед\n13–16 — работа\n16 — проверка\n17 — ужин\n18–22 — личное время\n22–6 — отбой", 50.5, 1.7, 45.94,
            Direction.NORTH, -2241386, -13096418, 0.5F
        );
        sign(level, d, "r", "На свободу —\nс чистой совестью", 67.5, 2.4, 18.94 + 0.12, Direction.SOUTH, 0, -1, 0.45F);
        sign(level, d, "t", "↓ УКРЫТИЕ", 53.5, 2.4, 45.94, Direction.NORTH, -5570561 & -65536 | 0xB02A2A, -1, 0.8F);
        sign(level, d, "u", "Черта. Рассчитайсь!", 52.5, -2.6, 36.06, Direction.SOUTH, dark, -1, 0.7F);
        sign(level, d, "v", "Лопаты", 57.0, -3.6, 45.94, Direction.NORTH, 0, -1, 0.6F);
        sign(level, d, "w", "ПРАЧЕЧНАЯ", 87.5, 3.4, 48.94, Direction.NORTH, dark, -1, 0.8F);
        sign(level, d, "x", "Чистое бельё", 89.94, 3.8, 55.5, Direction.WEST, 0, -13096418, 0.5F);
        sign(level, d, "y", "ДОСКА ПОЧЁТА\nДед Михалыч — 40 лет без отпуска\nЛёха Швырь — 100 отжиманий\nАркадий — сосчитал кирпичи (9412)\nЗдесь могли быть вы", 78.94, 2.35, 26.5, Direction.WEST, -2241386, -13096418, 0.42F);
        sign(level, d, "z", "Склад вещей", 69.94, 2.3, 17.5, Direction.WEST, dark, -1, 0.5F);
        sign(level, d, "k2", "Кодекс", 53.5, 2.35, 55.5, Direction.NORTH, 0, -1, 0.5F);
        sign(level, d, "j2", "IIII IIII IIII II\nздесь был Толик", 95.94, 2.0, 36.4, Direction.WEST, 0, -5592406, 0.4F);
        sign(level, d, "s", "Спортгородок", 70.5, 3.6, 59.94, Direction.NORTH, 0, -13096418, 0.7F);
    }

    /** Держать место в памяти: туда едут или там сидят. */
    private static void keep(MinecraftServer server, ServerLevel level, LawData d) {
        for (ServerPlayer p : level.players()) {
            LawData.Record r = d.records.get(p.getUUID());
            if (r != null && r.jailed && (r.stage == LawData.Record.TRIAL || r.stage == LawData.Record.COLONY || r.heard && r.stage == LawData.Record.HELD)) {
                plot(d).load(level, ticket);
                return;
            }
        }
    }

    public static void tick(MinecraftServer server) {
        LawData d = LawData.get(server);
        ServerLevel level = server.overworld();
        if (d.camp == 0) {
            if (wanted) {
                choose(server, level, d);
            }
        } else if (d.camp == 1 && d.ccols >= 0) {
            if (wanted || busy(d)) {
                construct(level, d);
            }
        } else if (d.camp == 1) {
            keep(server, level, d);
            if (d.clook < CampusPlan.LOOK) {
                renew(server, level, d);
            }
        }
    }

    private static boolean busy(LawData d) {
        for (LawData.Record r : d.records.values()) {
            if (r.jailed && r.stage != LawData.Record.JAIL || !r.wanted.isEmpty()) {
                return true;
            }
        }

        return d.ccols > 0;
    }

    // ------------------------------------------------------------------ для проверки

    /** Автотест: колония «из прошлой версии» — без лишних крыш и прачечной. */
    public static void debugOld(MinecraftServer server) {
        LawData d = LawData.get(server);
        ServerLevel level = server.overworld();
        for (int x = 83; x <= 91; x++) {
            for (int z = 49; z <= 57; z++) {
                for (int y = 1; y < 10; y++) {
                    level.setBlock(new net.minecraft.core.BlockPos(d.cx + x, d.cy + y, d.cz + z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Plot.FLAGS);
                }
            }
        }

        d.clook = 0;
    }

    public static boolean debugFresh(MinecraftServer server) {
        return LawData.get(server).clook == CampusPlan.LOOK;
    }

    public static String debug(MinecraftServer server) {
        LawData d = LawData.get(server);
        return "кампус " + d.camp + " (" + d.cx + ", " + d.cy + ", " + d.cz + "), столбцов " + d.ccols;
    }

    /** Проверка: поставить суд и колонию сразу здесь, без поиска места. */
    public static void debugPlace(MinecraftServer server, int x, int y, int z) {
        LawData d = LawData.get(server);
        wanted = true;
        d.camp = 1;
        d.cx = x;
        d.cy = y;
        d.cz = z;
        d.ccols = 0;
        d.setDirty();
    }

    public static Vec3 debugAt(MinecraftServer server, double u, double y, double t) {
        return at(server, u, y, t);
    }
}

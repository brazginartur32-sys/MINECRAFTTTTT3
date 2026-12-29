package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.mobile.MobileConfig;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.grid.GridData;
import com.mavmavcat.domkredit.grid.Plot;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadBuilder;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.RoadTerrain;
import com.mavmavcat.domkredit.road.Zones;
import com.mavmavcat.domkredit.war.General;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

/**
 * Верховная Рада Кредитограда: 170–460 блоков от центра, на ровном месте в стороне от дорог, метро, рельсов, столбов и чужих построек.
 * Внутри — депутаты, кабинет президента, трибуна, балкон и бункер; всё нажимается.
 */
public final class Rada {
    private static final int NONE = 0;
    private static final int BUILT = 1;
    private static final int NOWHERE = 2;
    // LawData.rada
    private static final int STATE = 0;
    private static final int X = 1;
    private static final int Y = 2;
    private static final int Z = 3;
    private static final int TURN = 4;
    private static final int COLS = 5;
    static final int SPEECH = 29;
    static final int WINDOW = 30;
    static final int DESK = 31;
    private static final String[] NAMES = {
        "Депутат Кнопкин", "Депутат Громова", "Депутат Тихий", "Депутат Борщевик", "Депутат Протокольная", "Депутат Обедов", "Депутат Шумилина", "Депутат Воздержался",
        "Депутат Регламентов", "Депутат Правкина", "Депутат Кворум", "Депутат Сонин", "Депутат Против", "Депутат Дачный"
    };
    private static TicketType ticket;
    static final ExecutorService PLANNER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "domkredit-rada-planner");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static CompletableFuture<List<int[]>> planning;
    private static List<int[]> options;
    private static int waits;
    private static final List<OfficerEntity> PEOPLE = new ArrayList<>();
    /** 0 — пусто, 1 — заседание, 2 — ночь, 3 — все в бункере. */
    private static int mood;
    private static int nextTalk;

    private Rada() {
    }

    public static void init() {
        ticket = Registry.register(BuiltInRegistries.TICKET_TYPE, DomKredit.id("rada_build"), new TicketType(100L, 2));
    }

    static void reset() {
        planning = null;
        options = null;
        waits = 0;
        PEOPLE.clear();
        mood = 0;
        nextTalk = 0;
    }

    public static boolean ready(MinecraftServer server) {
        int[] r = LawData.get(server).rada;
        return r[STATE] == BUILT && r[COLS] < 0;
    }

    private static Plot plot(int[] r) {
        return new Plot(RadaPlan.get(), RadaPlan.W, RadaPlan.D, RadaPlan.H, r[X], r[Y], r[Z], r[TURN], RadaPlan.SKIRT);
    }

    /** Коробка здания с площадью: x1, z1, x2, z2. null — Рады нет. */
    public static int[] box(MinecraftServer server) {
        int[] r = LawData.get(server).rada;
        if (r[STATE] != BUILT) {
            return null;
        }

        boolean side = r[TURN] % 2 != 0;
        return new int[]{r[X], r[Z], r[X] + (side ? RadaPlan.D : RadaPlan.W) - 1, r[Z] + (side ? RadaPlan.W : RadaPlan.D) - 1};
    }

    public static boolean inside(MinecraftServer server, double x, double z) {
        int[] b = box(server);
        return b != null && x >= b[0] && z >= b[1] && x < b[2] + 1.0 && z < b[3] + 1.0;
    }

    static Vec3 at(MinecraftServer server, double u, double y, double t) {
        Plot p = plot(LawData.get(server).rada);
        double[] w = PoliceHouse.world(p, u, t);
        return new Vec3(w[0], p.y() + y, w[1]);
    }

    private static float yaw(MinecraftServer server, Direction d) {
        return plot(LawData.get(server).rada).dir(d).toYRot();
    }

    /** Площадь перед входом; null — ещё не построена. */
    static Vec3 porch(MinecraftServer server) {
        return ready(server) ? at(server, 24.5, 1.0, 3.5) : null;
    }

    static String where(MinecraftServer server, ServerPlayer p) {
        int[] r = LawData.get(server).rada;
        if (r[STATE] != BUILT) {
            return null;
        }

        Vec3 v = at(server, 24.5, 1.0, 1.5);
        return "X " + (int)v.x + ", Z " + (int)v.z + (p.level() == server.overworld() ? ", " + (int)Math.hypot(v.x - p.getX(), v.z - p.getZ()) + " м отсюда" : "") + (r[COLS] >= 0 ? " (ещё строят)" : "");
    }

    // ------------------------------------------------------------------ место

    /** Кольца поиска: от и до скольких блоков, и какой перепад земли терпим. */
    private static final double[][] RINGS = {{170, 320, 4}, {150, 460, 7}, {140, 700, 11}, {300, 1000, 13}};

    /** Ровные свободные места под здание W×D вокруг точки, лучшие первыми; ideal — желанное расстояние, gap — отступ от площадок. */
    static List<int[]> search(ServerLevel level, int hx, int hz, List<int[]> busy, List<int[]> nodes, int W, int D, double[][] rings, double ideal, double gap) {
        RoadTerrain land = new RoadTerrain(level);
        Random rnd = new Random(level.getSeed() * 37L + 9187L);
        List<double[]> good = new ArrayList<>();
        long until = System.currentTimeMillis() + 40000L;
        for (int pass = 0; pass < 4; pass++) {
            // запас большой: половину ровных мест потом займут дороги, рельсы и метро
            int enough = 50 + pass * 45;
            for (int k = 0; k < 1200 && System.currentTimeMillis() < until && good.size() < enough; k++) {
                double a = rnd.nextDouble() * Math.PI * 2.0;
                double r = rings[pass][0] + rnd.nextDouble() * (rings[pass][1] - rings[pass][0]);
                double cx = hx + Math.cos(a) * r;
                double cz = hz + Math.sin(a) * r;
                double dx = hx - cx;
                double dz = hz - cz;
                // фасадом к центру города
                int turn = Math.abs(dx) > Math.abs(dz) ? dx > 0 ? 1 : 3 : dz < 0 ? 0 : 2;
                int w = turn % 2 == 0 ? W : D;
                int d = turn % 2 == 0 ? D : W;
                int x = (int)Math.round(cx) - w / 2;
                int z = (int)Math.round(cz) - d / 2;
                if (taken(busy, x, z, w, d) || close(nodes, x, z, w, d, gap)) {
                    continue;
                }

                double[] c = rate(land, x, z, w, d, (int)rings[pass][2]);
                if (c != null) {
                    good.add(new double[]{x, c[0], z, turn, c[1] + Math.abs(r - ideal) / 90.0});
                }
            }
        }

        good.sort((p, q) -> Double.compare(p[4], q[4]));
        List<int[]> out = new ArrayList<>();
        List<int[]> zones = Zones.find(level, hx, hz, (int)rings[3][1] + 60);
        for (double[] g : good) {
            int x = (int)g[0];
            int z = (int)g[2];
            int w = (int)g[3] % 2 == 0 ? W : D;
            int d = (int)g[3] % 2 == 0 ? D : W;
            if (!taken(zones, x, z, w, d)) {
                out.add(new int[]{x, (int)g[1], z, (int)g[3]});
            }
        }

        return out;
    }

    /** Рядом перекрёсток или место с площадкой. */
    private static boolean close(List<int[]> nodes, int x, int z, int w, int d, double gap) {
        for (int[] n : nodes) {
            if (Math.hypot(Math.max(Math.max(x - n[0], n[0] - (x + w)), 0), Math.max(Math.max(z - n[1], n[1] - (z + d)), 0)) < gap) {
                return true;
            }
        }

        return false;
    }

    /** Ближе 12 блоков к чужой коробке не строим. */
    private static boolean taken(List<int[]> boxes, int x, int z, int w, int d) {
        for (int[] v : boxes) {
            if (v[2] >= x - 12 && v[0] <= x + w + 12 && v[3] >= z - 12 && v[1] <= z + d + 12) {
                return true;
            }
        }

        return false;
    }

    /** Ровно ли здесь: высота пола и цена, или null — вода, склон. */
    private static double[] rate(RoadTerrain land, int x, int z, int w, int d, int limit) {
        int[] h = new int[100];
        int n = 0;
        for (int i = 0; i <= 8; i++) {
            for (int j = 0; j <= 8; j++) {
                // углы первыми: почти все плохие места отпадают сразу
                int qx = x + w * (i * 8 % 9) / 8;
                int qz = z + d * (j * 8 % 9) / 8;
                if (land.depth(qx, qz) > 0) {
                    return null;
                }

                h[n++] = land.surface(qx, qz);
                if (Math.abs(h[n - 1] - h[0]) > limit * 2) {
                    return null;
                }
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

        return new double[]{y, cost / n};
    }

    /** Дороги с обочинами, площадки мест, рельсы, метро, столбы, граница — по проекту, а не по тому, что уже стоит. */
    static boolean crossed(MinecraftServer server, ServerLevel level, RoadNet net, int[] o, int W, int D, double gap) {
        int w = o[3] % 2 == 0 ? W : D;
        int d = o[3] % 2 == 0 ? D : W;
        if (close(nodes(net), o[0], o[2], w, d, gap)) {
            return true;
        }

        for (int i = -14; i <= w + 14; i += 2) {
            for (int j = -14; j <= d + 14; j += 2) {
                int x = o[0] + i;
                int z = o[2] + j;
                if (RoadService.footprint(x, z) >= 0 || RailService.near(x, z) || !level.getWorldBorder().isWithinBounds(x, z)) {
                    return true;
                }

                if (i % 6 == 0 && j % 6 == 0) {
                    for (int y = o[1] - 9; y <= o[1] + 3; y += 3) {
                        if (MetroService.guarded(x, y, z) || MetroService.inMetroAt(x, y, z, 3.0)) {
                            return true;
                        }
                    }
                }
            }
        }

        for (GridData.Pole p : GridData.get(server).poles) {
            if (!p.gone && p.x > o[0] - 8 && p.x < o[0] + w + 8 && p.z > o[2] - 8 && p.z < o[2] + d + 8) {
                return true;
            }
        }

        return taken(RoadService.houseBoxes(server), o[0], o[2], w, d) || Country.foreignAt(o[0], o[2]) || Country.foreignAt(o[0] + w, o[2] + d);
    }

    static List<int[]> nodes(RoadNet net) {
        List<int[]> l = new ArrayList<>();
        for (RoadNet.Node n : net.nodes) {
            l.add(new int[]{n.x, n.z});
        }

        return l;
    }

    private static void choose(MinecraftServer server, ServerLevel level, LawData law) {
        RoadNet net = RoadNet.get(server);
        if (options == null) {
            if (planning == null) {
                // сперва все остальные стройки узнают свои места
                if (!net.ready || !GridData.get(server).planned || law.house == 0 || RailService.line() == null || server.getTickCount() < 400) {
                    return;
                }

                List<int[]> busy = RoadService.houseBoxes(server);
                List<int[]> nodes = nodes(net);
                planning = CompletableFuture.supplyAsync(() -> search(level, net.hubX, net.hubZ, busy, nodes, RadaPlan.W, RadaPlan.D, RINGS, 240.0, 44.0), PLANNER);
                return;
            }

            if (!planning.isDone()) {
                return;
            }

            try {
                options = new ArrayList<>(planning.join());
            } catch (RuntimeException e) {
                DomKredit.LOGGER.error("Рада: поиск места не удался", e);
                options = new ArrayList<>();
            }

            planning = null;
            waits = 0;
            int all = options.size();
            options.removeIf(o -> crossed(server, level, net, o, RadaPlan.W, RadaPlan.D, 44.0));
            DomKredit.LOGGER.info("Рада: ровных мест {}, свободных {}", all, options.size());
        }

        if (options.isEmpty()) {
            law.rada[STATE] = NOWHERE;
            law.setDirty();
            return;
        }

        int[] o = options.get(0);
        int[] r = {BUILT, o[0], o[1], o[2], o[3], 0, 0};
        Plot p = plot(r);
        if (!p.load(level, ticket)) {
            if (++waits > 1200) {
                waits = 0;
                options.remove(0);
            }

            return;
        }

        waits = 0;
        int[] h = new int[400];
        int n = 0;
        for (int i = 0; i < p.sizeX(); i += 4) {
            for (int j = 0; j < p.sizeZ(); j += 4) {
                h[n++] = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, o[0] + i, o[2] + j) - 1;
            }
        }

        h = Arrays.copyOf(h, n);
        Arrays.sort(h);
        r[Y] = h[n / 2];
        if (h[n - 1] - r[Y] > 14 || !plot(r).natural(level, 3, null) || crossed(server, level, net, o, RadaPlan.W, RadaPlan.D, 44.0)) {
            options.remove(0);
            return;
        }

        law.rada = r;
        law.setDirty();
        options = null;
        DomKredit.LOGGER.info("Верховная Рада будет в ({}, {}, {}), поворот {}, до центра {}", r[X], r[Y], r[Z], r[TURN], (int)Math.hypot(r[X] + 24 - net.hubX, r[Z] + 24 - net.hubZ));
    }

    private static void construct(MinecraftServer server, ServerLevel level, LawData law) {
        int[] r = law.rada;
        Plot p = plot(r);
        if (!p.load(level, ticket)) {
            return;
        }

        long until = System.nanoTime() + MobileConfig.get().budgetNs(4000000L, 3);
        int all = p.columns();
        while (r[COLS] < all && System.nanoTime() < until) {
            for (int i = 0; i < 6 && r[COLS] < all; i++, r[COLS]++) {
                p.column(level, r[COLS]);
            }
        }

        if (r[COLS] >= all) {
            r[COLS] = -1;
            signs(server, level);
            path(server, level);
            DomKredit.LOGGER.info("Верховная Рада построена");
            for (ServerPlayer q : server.getPlayerList().getPlayers()) {
                ModChat.send(q, President.tag("В Кредитограде открыли Верховную Раду: " + where(server, q) + ". " + (President.is(q) ? "Ваш кабинет — на втором этаже, с балконом." : "Вход свободный.")));
            }
        }

        law.setDirty();
    }

    /** Дорожка от площади в сторону города: до дороги или на сорок шагов. Только верхний слой земли, поэтому ничего не ломает. */
    private static void path(MinecraftServer server, ServerLevel level) {
        path(level, plot(LawData.get(server).rada), 24);
    }

    /** Прямая дорожка от двери вперёд — до дороги или на сорок блоков. */
    static void path(ServerLevel level, Plot p, int mid) {
        for (int t = -1; t >= -40; t--) {
            for (int u = mid - 1; u <= mid + 1; u++) {
                int x = p.wx(u, t);
                int z = p.wz(u, t);
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    return;
                }

                if (RoadService.footprint(x, z) >= 0) {
                    return;
                }

                BlockPos at = new BlockPos(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
                BlockState s = level.getBlockState(at);
                if (RoadBuilder.natural(s) && s.isSolidRender() && level.getBlockState(at.above()).getFluidState().isEmpty()) {
                    level.setBlock(at, (u == mid ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS).defaultBlockState(), Plot.FLAGS);
                }
            }
        }
    }

    // ------------------------------------------------------------------ таблички

    private static void sign(MinecraftServer server, String tag, String text, double u, double y, double t, Direction face, int bg, int fg, float scale) {
        Vec3 v = at(server, u, y, t);
        com.mavmavcat.domkredit.road.SignView.put(server.overworld(), "dkm_rada_" + tag, text, v.x, v.y, v.z, yaw(server, face), bg, fg, scale);
    }

    private static void signs(MinecraftServer server, ServerLevel level) {
        int dark = -15060854;
        sign(server, "a", "ВЕРХОВНАЯ РАДА КРЕДИТОГРАДА", 24.5, 14.15, 7.94, Direction.NORTH, 0, -13096418, 2.9F);
        sign(server, "b", "Зал заседаний", 24.5, 5.2, 20.94, Direction.NORTH, dark, -1, 1.7F);
        sign(server, "c", "← Столовая · Архив · Пресса", 7.5, 3.2, 18.94, Direction.NORTH, dark, -1, 0.8F);
        sign(server, "d", "Приёмная · Комитеты · Укрытие →", 41.5, 3.2, 18.94, Direction.NORTH, dark, -1, 0.8F);
        sign(server, "e", "ПРЕЗИДЕНТ", 12.94, 10.6, 15.5, Direction.WEST, dark, -10496, 1.3F);
        sign(server, "f", "СОВБЕЗ", 43.5, 10.4, 20.94, Direction.NORTH, dark, -1, 0.8F);
        sign(server, "g", "↓ УКРЫТИЕ", 34.5, 3.4, 48.94, Direction.NORTH, -5111766, -1, 1.2F);
        sign(server, "h", "СТОЛОВАЯ\nкомпот — 0 ₭\nсовесть — по записи", 11.94, 4.2, 25.5, Direction.WEST, dark, -1, 0.8F);
        sign(server, "i", "ПРЕСС-ЦЕНТР", 8.5, 5.2, 44.94, Direction.NORTH, dark, -1, 1.1F);
        sign(server, "j", "Приёмная граждан", 40.5, 4.2, 29.94, Direction.NORTH, dark, -1, 1.1F);
        sign(server, "k", "ЛОЖА ПРЕССЫ\nне бросать кексы", 40.5, 11.0, 38.06, Direction.SOUTH, dark, -1, 0.8F);
        sign(server, "l", "ШТАБ", 24.5, -2.4, 36.06, Direction.SOUTH, dark, -1, 0.8F);
        sign(server, "m", "Подарки друзей страны", 40.5, 11.2, 12.06, Direction.SOUTH, dark, -1, 0.8F);
        board(server, "ТАБЛО\nЗаседание открыто", "Кворум есть.\nКексов нет.");
    }

    private static void board(MinecraftServer server, String left, String right) {
        sign(server, "t1", left, 32.5, 9.4, 44.94, Direction.NORTH, 0, -10496, 1.7F);
        sign(server, "t2", right, 16.5, 9.4, 44.94, Direction.NORTH, 0, -1, 1.7F);
    }

    /** Проголосовали: табло и руки, если президент в зале. */
    static void voted(ServerPlayer p, String law, int yes, boolean ok) {
        MinecraftServer server = p.level().getServer();
        if (!ready(server) || !inside(server, p.getX(), p.getZ()) || p.level() != server.overworld()) {
            return;
        }

        board(server, "«" + law + "»\nЗА " + yes + "\nПРОТИВ " + (360 - yes), ok ? "ПРИНЯТО" : "НЕ ПРИНЯТО");
        int n = 0;
        int all = 0;
        for (OfficerEntity o : PEOPLE) {
            all += o.isAlive() && o.act() == Act.SIT ? 1 : 0;
        }

        for (OfficerEntity o : PEOPLE) {
            if (o.isAlive() && o.act() == Act.SIT && n++ * 360 < yes * all) {
                o.gesture(Act.WAVE, 60, null);
            }
        }

        p.level().playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    // ------------------------------------------------------------------ люди

    private static void person(MinecraftServer server, int role, int skin, String name, double u, double y, double t, float yaw, int act) {
        ServerLevel level = server.overworld();
        OfficerEntity o = ModEntities.OFFICER.create(level, EntitySpawnReason.EVENT);
        if (o == null) {
            return;
        }

        Vec3 v = at(server, u, y, t);
        o.setup(role, skin, name, BlockPos.containing(v), yaw);
        o.snapTo(v.x, v.y, v.z, yaw, 0.0F);
        o.puppet();
        o.act(act);
        level.addFreshEntity(o);
        PEOPLE.add(o);
    }

    private static void clear() {
        for (OfficerEntity o : PEOPLE) {
            o.discard();
        }

        PEOPLE.clear();
    }

    private static void people(MinecraftServer server) {
        ServerPlayer near = null;
        Vec3 mid = at(server, 24.5, 1.0, 28.0);
        for (ServerPlayer p : server.overworld().players()) {
            if (!p.isSpectator() && Math.hypot(p.getX() - mid.x, p.getZ() - mid.z) < (mood == 0 ? 48.0 : 60.0)) {
                near = p;
            }
        }

        long h = Math.floorMod(BankService.now(server), 24000L);
        int want = near == null ? 0 : WarService.alert(false) ? 3 : h > 1000L && h < 13000L ? 1 : 2;
        PEOPLE.removeIf(o -> !o.isAlive());
        if (want != mood || want != 0 && PEOPLE.isEmpty()) {
            clear();
            mood = want;
            if (want != 0) {
                gather(server, want);
            }
        }

        if (near == null || want != 1 || server.getTickCount() < nextTalk || Custody.busy(near) || !inside(server, near.getX(), near.getZ())) {
            return;
        }

        // кто ближе, тот и ворчит
        ServerPlayer p = near;
        nextTalk = server.getTickCount() + 260 + p.getRandom().nextInt(320);
        PEOPLE.stream().filter(o -> !o.speaking() && o.distanceTo(p) < 14.0F && o.hasLineOfSight(p)).skip(p.getRandom().nextInt(3)).findFirst()
            .ifPresent(o -> o.sayTo(p, Lines.pick(p, President.is(p) ? "rada.chat.pres" : "rada.chat")));
    }

    private static void gather(MinecraftServer server, int kind) {
        float north = yaw(server, Direction.NORTH);
        float south = yaw(server, Direction.SOUTH);
        float west = yaw(server, Direction.WEST);
        float east = yaw(server, Direction.EAST);
        if (kind == 3) {
            for (int i = 0; i < 4; i++) {
                person(server, OfficerEntity.PUBLIC, 13 + i % 3, NAMES[i], 21.5 + i * 2, RadaPlan.LOW, i % 2 == 0 ? 39.62 : 43.38, i % 2 == 0 ? south : north, Act.SIT);
            }

            person(server, OfficerEntity.SOLDIER, 1, "Комендант бункера", 29.5, RadaPlan.LOW, 45.5, west, Act.GUARD);
            return;
        }

        person(server, OfficerEntity.SOLDIER, 1, "Гвардеец у входа", 21.5, 1.0, 9.5, north, Act.GUARD);
        person(server, OfficerEntity.SOLDIER, 2, "Гвардеец у входа", 27.5, 1.0, 9.5, north, Act.GUARD);
        person(server, OfficerEntity.SOLDIER, 3, "Охрана кабинета", 12.4, RadaPlan.UP, 17.4, west, Act.GUARD);
        if (kind == 2) {
            person(server, OfficerEntity.WORKER, 1, "Ночная уборщица Рая", 20.5, 1.0, 17.5, east, Act.SWEEP);
            return;
        }

        person(server, OfficerEntity.SECRETARY, 0, "Секретарь Ольга Львовна", 10.38, RadaPlan.UP, 14.5, west, Act.SIT);
        person(server, OfficerEntity.JUDGE, 0, "Спикер Молоточек", 24.5, 2.0, 43.38, north, Act.SIT);
        person(server, OfficerEntity.COOK, 0, "Буфетчица Зоя", 10.5, 1.0, 25.5, west, Act.STAND);
        person(server, OfficerEntity.PUBLIC, 14, "Журналистка Скандалова", 9.5, 1.0, 40.62, south, Act.SIT);
        person(server, OfficerEntity.PUBLIC, 13, "Дежурный Рады", 32.5, 1.0, 17.5, north, Act.STAND);
        List<int[]> seats = RadaPlan.SEATS;
        for (int i = 0; i < NAMES.length && !seats.isEmpty(); i++) {
            int[] q = seats.get((i * 2 + 1) * seats.size() / (NAMES.length * 2));
            double dx = 24.5 - (q[0] + 0.5);
            double dz = 41.0 - (q[2] + 0.5);
            // лицом туда же, куда смотрит кресло
            Direction to = Math.abs(dx) > dz * 1.2 ? dx > 0 ? Direction.EAST : Direction.WEST : Direction.SOUTH;
            person(server, OfficerEntity.PUBLIC, 13 + i % 3, NAMES[i], q[0] + 0.5 + to.getStepX() * 0.12, q[1], q[2] + 0.5 + to.getStepZ() * 0.12, yaw(server, to), Act.SIT);
        }
    }

    // ------------------------------------------------------------------ такт

    public static void tick(MinecraftServer server) {
        LawData d = LawData.get(server);
        ServerLevel level = server.overworld();
        if (d.rada[STATE] == NONE) {
            if (!server.getPlayerList().getPlayers().isEmpty()) {
                choose(server, level, d);
            }
        } else if (d.rada[STATE] == BUILT) {
            if (d.rada[COLS] >= 0) {
                construct(server, level, d);
            } else if (server.getTickCount() % 20 == 7) {
                people(server);
            }
        }
    }

    // ------------------------------------------------------------------ руками

    private static boolean hit(Plot p, BlockPos pos, int[] at) {
        return p.at(at[0], at[1], at[2]).equals(pos);
    }

    private static boolean hit(Plot p, BlockPos pos, int u1, int u2, int y1, int y2, int t1, int t2) {
        for (int u = u1; u <= u2; u++) {
            for (int t = t1; t <= t2; t++) {
                for (int y = y1; y <= y2; y++) {
                    if (p.at(u, y, t).equals(pos)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    /** Нажал на блок в Раде: true — это была трибуна, стол или карта. */
    static boolean use(ServerPlayer p, BlockPos pos) {
        MinecraftServer server = p.level().getServer();
        if (p.level() != server.overworld() || !ready(server) || !inside(server, pos.getX(), pos.getZ()) || Custody.busy(p)) {
            return false;
        }

        Plot q = plot(LawData.get(server).rada);
        int up = RadaPlan.UP;
        String page = null;
        if (hit(q, pos, RadaPlan.TRIBUNE)) {
            page = "трибуна";
        } else if (hit(q, pos, RadaPlan.BALCONY)) {
            page = "балкон";
        } else if (hit(q, pos, RadaPlan.PHONE)) {
            page = "книга";
        } else if (hit(q, pos, 21, 27, up, up + 1, 17, 18)) {
            page = "";
        } else if (hit(q, pos, 37, 41, up + 1, up + 4, 37, 37) || hit(q, pos, 39, 40, up, up, 24, 33) || hit(q, pos, 20, 27, RadaPlan.LOW + 1, RadaPlan.LOW + 2, 35, 35) || hit(q, pos, 21, 27, RadaPlan.LOW, RadaPlan.LOW, 40, 42)) {
            page = "война";
        } else if (hit(q, pos, RadaPlan.PRESS)) {
            page = "интервью";
        } else if (hit(q, pos, 38, 41, 1, 1, 26, 26)) {
            page = "народ";
        } else if (hit(q, pos, 9, 9, up, up + 1, 13, 15)) {
            page = "государство";
        } else if (hit(q, pos, 11, 11, 1, 2, 23, 28)) {
            compote(p);
            return true;
        }

        if (page == null) {
            return false;
        }

        if (!President.is(p)) {
            ModChat.send(p, Component.literal("[Рада] ").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD).append(Component.literal(Lines.pick(p, "rada.no")).withStyle(ChatFormatting.WHITE)));
            return true;
        }

        PresidentData d = PresidentData.get(server);
        String toast = null;
        if (page.isEmpty() && d.fresh(DESK, President.today(server))) {
            d.done(DESK, President.today(server));
            d.rate(1);
            d.setDirty();
            toast = Lines.pick(p, "rada.desk") + " Рейтинг +1.";
        }

        Office.page(p, page.isEmpty() ? null : page);
        Office.open(p, toast);
        return true;
    }

    /** Буфет: компот бесплатный, раз в две минуты. */
    private static int fed;

    private static void compote(ServerPlayer p) {
        int now = p.level().getServer().getTickCount();
        if (now < fed && now > fed - 2400) {
            p.displayClientMessage(Component.literal("Зоя: «Компот не резиновый. Через пару минут подойдите»"), true);
            return;
        }

        fed = now + 2400;
        p.getFoodData().eat(6, 0.6F);
        p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK.value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.7F, 1.0F);
        ModChat.send(p, Component.literal("<Буфетчица Зоя> ").append(Component.literal(Lines.pick(p, "rada.food")).withStyle(ChatFormatting.GRAY)));
    }

    // ------------------------------------------------------------------ страницы кабинета

    static Office.Board page(ServerPlayer p, PresidentData d, String page, MinecraftServer server) {
        if (page == null) {
            return null;
        }

        return switch (page) {
            case "трибуна" -> tribune(p, d, server);
            case "балкон" -> balcony(p, d, server);
            default -> null;
        };
    }

    private static Office.Board tribune(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Office.Board b = new Office.Board(p, "Трибуна Верховной Рады");
        boolean here = ready(server) && p.position().distanceTo(at(server, 24.5, 1.0, 39.5)) < 9.0;
        boolean full = mood == 1;
        boolean can = d.fresh(SPEECH, President.today(server));
        b.line(full ? "Зал затих. Почти. Кто-то доедает." : "В зале пусто. Заседания — с утра и до вечера, без тревоги.");
        b.act("Выступить перед депутатами", !here ? "Нужно стоять на трибуне." : !can ? "Сегодня уже выступали. Протокол ещё дописывают." : "Один вопрос из зала. Удачный ответ — и закон пройдёт легче.", here && can && full, () -> speech(p, d, server));
        b.go("Поставить закон на голосование", "Депутаты поднимут руки, счёт появится на табло.", "парламент");
        return b.go("В кабинет", "", "");
    }

    private static String speech(ServerPlayer p, PresidentData d, MinecraftServer server) {
        d.done(SPEECH, President.today(server));
        Event s = new Event(p, "речь в Раде");
        List<OfficerEntity> l = PEOPLE.stream().filter(o -> o.isAlive() && o.act() == Act.SIT && o.distanceTo(p) < 24.0F && o.role() == OfficerEntity.PUBLIC).toList();
        OfficerEntity who = l.isEmpty() ? null : l.get(p.getRandom().nextInt(l.size()));
        int[] sum = new int[2];
        s.run(() -> s.sound(SoundEvents.BELL_BLOCK, 1.0F, 1.1F)).pause(20);
        Summit.ask(s, () -> who, "Трибуна", "rada.speech", q -> {
            sum[0] += Integer.parseInt(q[1].trim());
            sum[1] += Integer.parseInt(q[2].trim());
        });
        s.run(() -> {
            for (OfficerEntity o : l) {
                o.gesture(sum[0] > 0 ? Act.WAVE : Act.CROSSED, 70, null);
            }

            s.sound(sum[0] > 0 ? SoundEvents.VILLAGER_CELEBRATE : SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
            d.rate(sum[0]);
            d.lobby = Math.max(0, Math.min(2, d.lobby + sum[1]));
            d.setDirty();
            General.post(server, "🏛 {pK} [pK:выступил/выступила] в Раде. " + (sum[0] > 0 ? "Аплодировали стоя, кроме тех, кто спал" : "Зал ответил тишиной и одним «ну-ну»"), false);
            ModChat.send(s.p, President.tag("Рейтинг " + (sum[0] >= 0 ? "+" : "−") + Math.abs(sum[0]) + ". " + (sum[1] > 0 ? "Депутаты настроены добрее: ставьте закон на голосование сейчас." : "Депутаты думают о своём.")));
        }).pause(20);
        Custody.start(p, s);
        return "";
    }

    private static Office.Board balcony(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Office.Board b = new Office.Board(p, "Балкон президента");
        boolean here = ready(server) && p.position().distanceTo(at(server, 24.5, RadaPlan.UP, 10.0)) < 5.0;
        boolean can = d.fresh(WINDOW, President.today(server));
        boolean calm = !WarService.alert(false);
        b.line("Внизу площадь. Ветер. Микрофон работает со второго раза.");
        b.act("Обратиться к народу", !here ? "Нужно стоять на балконе." : !can ? "Сегодня уже обращались." : !calm ? "Воздушная тревога: площадь пуста." : "Соберётся толпа. Слова выбирайте сами.", here && can && calm, () -> address(p, d, server));
        b.act("Просто помахать", "Кто-нибудь да помашет в ответ.", here, () -> {
            for (OfficerEntity o : PEOPLE) {
                if (o.distanceTo(p) < 26.0F) {
                    o.gesture(Act.WAVE, 50, null);
                }
            }

            return "Дворник помахал метлой. Засчитано.";
        });
        return b.go("В кабинет", "", "");
    }

    private static String address(ServerPlayer p, PresidentData d, MinecraftServer server) {
        d.done(WINDOW, President.today(server));
        Event s = new Event(p, "речь с балкона");
        List<OfficerEntity> l = new ArrayList<>();
        int[] sum = new int[2];
        s.run(() -> {
            float south = yaw(server, Direction.SOUTH);
            for (int i = 0; i < 9; i++) {
                Vec3 v = at(server, 18.5 + i % 5 * 3 + (i / 5) * 1.5, 1.0, i < 5 ? 2.5 : 0.5);
                l.add(s.actor(OfficerEntity.PUBLIC, 13 + i % 3, "Горожанин", Office.land(s.p.level(), v), south));
            }

            s.sound(SoundEvents.VILLAGER_CELEBRATE, 1.0F, 1.0F);
        }).pause(30);
        Summit.ask(s, () -> l.isEmpty() ? null : l.get(2), "Речь с балкона", "rada.balcony", q -> {
            sum[0] += Integer.parseInt(q[1].trim());
            sum[1] += Integer.parseInt(q[2].trim());
        });
        s.run(() -> {
            for (OfficerEntity o : l) {
                if (o != null) {
                    o.gesture(sum[0] > 0 ? Act.CHEER : Act.CROSSED, 90, null);
                }
            }

            s.sound(sum[0] > 0 ? SoundEvents.VILLAGER_CELEBRATE : SoundEvents.VILLAGER_NO, 1.2F, 1.0F);
            d.rate(sum[0]);
            General.mood(server, 0, sum[1]);
            General.post(server, "📣 {pK} [pK:обратился/обратилась] к народу с балкона Рады. " + (sum[0] > 0 ? "Площадь кричала «ура», голуби — «кыш»" : "Площадь переглянулась и пошла за хлебом"), false);
            ModChat.send(s.p, President.tag("Рейтинг " + (sum[0] >= 0 ? "+" : "−") + Math.abs(sum[0]) + "."));
        }).pause(70);
        Custody.start(p, s);
        return "";
    }

    /** Кортеж: к Раде или сразу к столу. */
    static void trip(Office.Board b, ServerPlayer p, MinecraftServer server) {
        String where = where(server, p);
        boolean on = ready(server);
        b.act("Верховная Рада", where == null ? "Место для Рады ещё ищут." : where + ".", on, () -> Office.ride(p, at(server, 24.5, 1.0, 3.5), "Кортеж: Верховная Рада…"));
        b.act("Мой кабинет в Раде", "Прямо к столу: второй этаж, окно в зал, балкон.", on, () -> Office.ride(p, at(server, 24.5, RadaPlan.UP, 15.5), "Кортеж: ваш кабинет…"));
    }

    // ------------------------------------------------------------------ для проверки

    public static String debug(MinecraftServer server) {
        int[] r = LawData.get(server).rada;
        RoadNet net = RoadNet.get(server);
        return "Рада " + r[STATE] + " (" + r[X] + ", " + r[Y] + ", " + r[Z] + "), поворот " + r[TURN] + ", столбцов " + r[COLS] + ", до центра " + (int)Math.hypot(r[X] + 24 - net.hubX, r[Z] + 24 - net.hubZ) + ", людей " + PEOPLE.size() + ", режим " + mood;
    }

    public static Vec3 debugAt(MinecraftServer server, double u, double y, double t) {
        return at(server, u, y, t);
    }

    public static float debugYaw(MinecraftServer server, Direction d) {
        return yaw(server, d);
    }

    /** Нажать на блок чертежа. */
    public static boolean debugUse(ServerPlayer p, int u, int y, int t) {
        return use(p, plot(LawData.get(p.level().getServer()).rada).at(u, y, t));
    }

    /** Сколько клеток вокруг (с отступом) занято дорогой, рельсами или метро; −1 — Рады нет. */
    public static int debugClash(MinecraftServer server, int margin) {
        int[] b = box(server);
        if (b == null) {
            return -1;
        }

        int bad = 0;
        for (int x = b[0] - margin; x <= b[2] + margin; x++) {
            for (int z = b[1] - margin; z <= b[3] + margin; z++) {
                bad += RoadService.footprint(x, z) >= 0 || RailService.near(x, z) ? 1 : 0;
            }
        }

        return bad;
    }

    /** Блоки, которые не совпали с чертежом. */
    public static int debugWrong(MinecraftServer server) {
        Plot p = plot(LawData.get(server).rada);
        int[] n = new int[1];
        p.b().forEach((x, y, z, s) -> {
            Block have = server.overworld().getBlockState(p.at(x, y, z)).getBlock();
            n[0] += y > 0 && have != s.getBlock() ? 1 : 0;
        });
        return n[0];
    }
}

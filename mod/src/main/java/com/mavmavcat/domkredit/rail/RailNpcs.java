package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

public final class RailNpcs {
    static final double STEP = 0.065;
    static final int PAUSE = 50;
    static final int PAUSE_VENDOR = 180;
    private static final List<RailNpcs.Walker> WALKERS = new ArrayList<>();
    private static final Set<Long> PASSED = new HashSet<>();
    private static final Map<UUID, double[]> BOARD = new HashMap<>();
    private static final Map<UUID, Long> EJECT = new HashMap<>();
    /** Кого контролёр уже высадил: в этот же поезд (рейс) обратно не пустят — только в следующий. */
    private static final Map<UUID, Long> BARRED = new HashMap<>();
    /** С внутренним билетом в поезде за границу: на пограничной станции высадят, если не купит международный. */
    private static final Map<UUID, Long> LIMIT = new HashMap<>();

    /** Можно ли игроку зайти в этот вагон (высаженного «зайцем» обратно в тот же рейс не пускают). */
    public static boolean barred(ServerPlayer p, com.mavmavcat.domkredit.metro.MetroCarEntity car) {
        Long k = BARRED.get(p.getUUID());
        return k != null && car instanceof RailCarEntity && k == RailLine.key(car.track(), car.train());
    }

    private RailNpcs() {
    }

    public static void reset() {
        for (RailNpcs.Walker w : WALKERS) {
            remove(w);
        }

        WALKERS.clear();
        PASSED.clear();
        BOARD.clear();
        EJECT.clear();
    }

    static MutableComponent tag(String who, String text) {
        return Component.literal("[" + who + "] ").withStyle(ChatFormatting.GOLD).append(Component.literal(text).withStyle(ChatFormatting.WHITE));
    }

    static double[] riding(ServerPlayer p) {
        if (p.getVehicle() instanceof RailCarEntity c) {
            return new double[]{c.track(), c.train(), c.car(), c.seatOf(p)[0]};
        } else {
            return p.getVehicle() instanceof RailStandEntity s && !(s.getFirstPassenger() instanceof RailNpcEntity)
                ? new double[]{s.track(), s.train(), s.car(), s.along()}
                : null;
        }
    }

    static void tick(MinecraftServer server, RailLine line, RailConfig c, long now, long seed) {
        ServerLevel level = server.overworld();

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            double[] r = riding(p);
            if (r != null) {
                long key = RailLine.key((int)r[0], (int)r[1]);
                double[] b = BOARD.get(p.getUUID());
                if (b == null || (long)b[0] != key) {
                    RailRun run = line.run((int)r[0], (int)r[1]);
                    BOARD.put(p.getUUID(), new double[]{key, run == null ? 0.0 : run.d(now)});
                }
            }
        }

        eject(server, line, now);
        limit(server, line, now);
        Map<Long, List<ServerPlayer>> aboard = new HashMap<>();

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            double[] r = riding(p);
            if (r != null) {
                aboard.computeIfAbsent(RailLine.key((int)r[0], (int)r[1]), k -> new ArrayList<>()).add(p);
            }
        }

        for (Entry<Long, List<ServerPlayer>> e : aboard.entrySet()) {
            RailRun run = line.runs.get(e.getKey());
            if (run != null && run.stop(now) < 0 && !(run.v(now) < 3.0)) {
                Random rng = new Random(seed ^ e.getKey() * 31L + 17L);
                boolean inspector = rng.nextDouble() < c.inspectorChance;
                boolean vendor = rng.nextDouble() < c.vendorChance;
                int legI = domesticLeg(line, run.dir, rng.nextInt(Math.max(1, line.route.stops.length - 1)));
                int legV = rng.nextInt(Math.max(1, line.route.stops.length - 1));
                int leg = lastStop(line, run, now);
                if (inspector && leg == legI && PASSED.add(e.getKey() * 2L)) {
                    spawn(level, line, run, e.getValue(), true);
                }

                if (vendor && leg == legV && PASSED.add(e.getKey() * 2L + 1L)) {
                    spawn(level, line, run, e.getValue(), false);
                }
            }
        }

        walk(level, line, c, now);
        if (PASSED.size() > 4000) {
            PASSED.clear();
        }
    }

    /**
     * На пути в Штайнбург контролёр проверяет билеты только до границы: перегоны, которые кончаются обычной
     * остановкой перед границей. Безбилетника высаживают там же, а не за границей. (На самой пограничной станции
     * двери не открываются, а обратно до границы есть только перегон от Штайнбурга, поэтому на обратном пути
     * контролёр ходит по нашей стороне.) Шанс встретить контролёра прежний, меняется только перегон.
     */
    static int domesticLeg(RailLine line, int dir, int pick) {
        int border = borderIndex(line, dir);
        if (border < 0) {
            return pick;
        }

        RailRoute.Stop[] st = line.route.stops(dir);
        List<Integer> legs = new ArrayList<>();
        for (int i = 0; i + 1 < st.length; i++) {
            if (dir == 0 ? i + 1 < border : i >= border) {
                legs.add(i);
            }
        }

        if (legs.isEmpty() && dir == 0) {
            for (int i = 0; i < border; i++) {
                legs.add(i);
            }
        }

        return legs.isEmpty() ? pick : legs.get(Math.floorMod(pick, legs.size()));
    }

    private static int lastStop(RailLine line, RailRun run, long now) {
        double d = run.d(now);
        double[] sd = line.stopD(run.dir);
        int i = 0;

        while (i + 1 < sd.length && sd[i + 1] <= d + 0.5) {
            i++;
        }

        return i;
    }

    static void guard(ServerLevel level, RailLine line, RailRun run, List<ServerPlayer> players, int kind) {
        RailNpcs.Walker w = spawn(level, line, run, players, kind == 2 ? ModEntities.RAIL_BORDER : ModEntities.RAIL_CUSTOMS, true, null);
        if (w != null) {
            w.kind = kind;
        }
    }

    private static void spawn(ServerLevel level, RailLine line, RailRun run, List<ServerPlayer> players, boolean inspector) {
        spawn(
            level,
            line,
            run,
            players,
            inspector ? ModEntities.RAIL_INSPECTOR : ModEntities.RAIL_VENDOR,
            inspector,
            inspector
                ? tag("Контролёр", "Проверка билетов! Приготовьте проездные документы.")
                : tag("Продавец", "Чипсы, вода, батарейки, «чудо-клей»! Недорого, можно картой — ПКМ по мне.")
        );
    }

    private static RailNpcs.Walker spawn(
        ServerLevel level, RailLine line, RailRun run, List<ServerPlayer> players, EntityType<RailNpcEntity> type, boolean inspector, MutableComponent hello
    ) {
        Map<Integer, Integer> cars = new HashMap<>();

        for (ServerPlayer p : players) {
            double[] r = riding(p);
            cars.merge((int)r[2], 1, Integer::sum);
        }

        int car = cars.entrySet().stream().max(Entry.comparingByValue()).get().getKey();
        RailNpcEntity npc = type.create(level, EntitySpawnReason.TRIGGERED);
        RailStandEntity stand = ModEntities.RAIL_STAND.create(level, EntitySpawnReason.TRIGGERED);
        if (npc != null && stand != null) {
            stand.setup(run.dir, run.id, car);
            stand.place(-5.0, 0.0);
            Vec3 at = stand.floorAt(stand.along(), stand.lat(), level.getGameTime());
            stand.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
            npc.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
            level.addFreshEntity(stand);
            level.addFreshEntity(npc);
            npc.startRiding(stand, true, true);
            RailNpcs.Walker w = new RailNpcs.Walker();
            w.npc = npc;
            w.stand = stand;
            w.run = RailLine.key(run.dir, run.id);
            w.car = car;
            w.inspector = inspector;
            WALKERS.add(w);
            if (hello != null) {
                for (ServerPlayer p : players) {
                    ModChat.send(p, hello);
                }
            }

            return w;
        } else {
            return null;
        }
    }

    private static void walk(ServerLevel level, RailLine line, RailConfig c, long now) {
        Iterator<RailNpcs.Walker> it = WALKERS.iterator();

        while (it.hasNext()) {
            RailNpcs.Walker w = it.next();
            RailRun run = line.runs.get(w.run);
            boolean gone = w.kind < 0 ? run != null && run.stop(now) >= 0 && run.doors(now) > 0.0 : run != null && run.stop(now) < 0;
            if (run != null && !w.npc.isRemoved() && !w.stand.isRemoved() && !gone) {
                double a = w.stand.along();
                ServerPlayer near = null;

                for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
                    double[] r = riding(p);
                    if (r != null
                        && RailLine.key((int)r[0], (int)r[1]) == w.run
                        && (int)r[2] == w.car
                        && Math.abs(r[3] - a) < 1.3
                        && !w.done.contains(p.getUUID())) {
                        near = p;
                        break;
                    }
                }

                if (near != null) {
                    face(w.npc, near);
                    if (++w.wait >= (!w.inspector && w.kind < 0 ? 180 : 50)) {
                        w.wait = 0;
                        w.done.add(near.getUUID());
                        if (w.kind >= 0) {
                            RailBorder.walkerCheck(near, run, w.kind);
                        } else if (w.inspector) {
                            check(near, line, run, c, now);
                        }
                    }
                } else {
                    w.wait = 0;
                    if (a >= 5.0) {
                        remove(w);
                        it.remove();
                    } else {
                        w.stand.walkTo(a + 0.065, 0.0);
                        w.npc.setYRot(w.stand.getYRot());
                        w.npc.setYHeadRot(w.stand.getYRot());
                        w.npc.yBodyRot = w.stand.getYRot();
                    }
                }
            } else {
                remove(w);
                it.remove();
            }
        }
    }

    private static void face(RailNpcEntity npc, ServerPlayer p) {
        double dx = p.getX() - npc.getX();
        double dz = p.getZ() - npc.getZ();
        float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
        npc.setYRot(yaw);
        npc.setYHeadRot(yaw);
        npc.yBodyRot = yaw;
    }

    static void check(ServerPlayer p, RailLine line, RailRun run, RailConfig c, long now) {
        if (RailBorder.escorted(p, RailLine.key(run.dir, run.id))) {
            ModChat.send(p, tag("Контролёр", "Вас сопровождает пограничная служба — проезд бесплатный. Счастливого пути!"));
        } else {
            boolean intl = needsInternational(p, line, run, now);
            if (RailTickets.check(p, RailLine.key(run.dir, run.id), intl)) {
                int border = borderIndex(line, run.dir);
                if (!intl && run.dir == 0 && border > 0 && run.d(now) < line.headD(run.dir, border)
                    && !RailTickets.hasInternational(p, RailLine.key(run.dir, run.id))) {
                    // Контролёр ходит только до границы, поэтому внутренний билет он предупреждает сразу.
                    LIMIT.put(p.getUUID(), RailLine.key(run.dir, run.id));
                    ModChat.send(
                        p,
                        tag(
                            "Контролёр",
                            "Билет внутренний — по нему можно доехать до «" + line.route.stops(run.dir)[Math.max(0, border - 1)].name()
                                + "», последней остановки до границы. Дальше нужен международный: купите его в приложении «Электричка», иначе там и высадят."
                        )
                    );
                } else {
                    ModChat.send(p, tag("Контролёр", "Спасибо, ваш билет в порядке. Счастливого пути!"));
                }
            } else {
                com.mavmavcat.domkredit.diia.Fines.give(p, c.fareFineGold * com.mavmavcat.domkredit.bank.Wallet.FINE, com.mavmavcat.domkredit.diia.Fines.TICKET, intl ? "Проїзд в електричці без міжнародного квитка." : "Проїзд в електричці без квитка.");
                EJECT.put(p.getUUID(), RailLine.key(run.dir, run.id));
                ModChat.send(
                    p,
                    tag(
                        "Контролёр",
                        (intl ? "Нужен международный билет. " : "Билета нет. ")
                            + "Штраф "
                            + com.mavmavcat.domkredit.bank.Wallet.text(p, c.fareFineGold * com.mavmavcat.domkredit.bank.Wallet.FINE)
                            + " — отправлен в Дію. На ближайшей остановке выходите."
                    )
                );
            }
        }
    }

    static boolean needsInternational(ServerPlayer p, RailLine line, RailRun run, long now) {
        if (run.express) {
            return true;
        }

        int border = -1;
        RailRoute.Stop[] st = line.route.stops(run.dir);

        for (int i = 0; i < st.length; i++) {
            if (st[i].kind() == 2) {
                border = i;
            }
        }

        if (border < 0) {
            return false;
        }

        double borderD = line.headD(run.dir, border);
        double[] b = BOARD.get(p.getUUID());
        double boarded = b == null ? 0.0 : b[1];
        return run.dir != 0 ? boarded < borderD - 1.0 : run.d(now) > borderD + 1.0 || boarded > borderD + 1.0;
    }

    private static void eject(MinecraftServer server, RailLine line, long now) {
        if (!EJECT.isEmpty()) {
            Iterator<Entry<UUID, Long>> it = EJECT.entrySet().iterator();

            while (it.hasNext()) {
                Entry<UUID, Long> e = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                double[] r = p == null ? null : riding(p);
                if (r != null && RailLine.key((int)r[0], (int)r[1]) == e.getValue()) {
                    RailRun run = line.runs.get(e.getValue());
                    if (run != null && run.stop(now) >= 0 && run.doors(now) > 0.6) {
                        String name = line.route.stops(run.dir)[run.stop(now)].name();
                        Entity v = p.getVehicle();
                        p.stopRiding();
                        if (v instanceof RailStandEntity) {
                            v.discard();
                        }

                        ModChat.send(p, tag("Контролёр", "Выходите, пожалуйста. Вас высадили на остановке «" + name + "». В этот поезд больше нельзя — купите билет и ждите следующий."));
                        BARRED.put(p.getUUID(), e.getValue());
                        it.remove();
                    } else if (run != null && run.dir == 0 && RailService.atControl(run, now)) {
                        // Экспресс до границы не останавливается: безбилетника снимают на границе, дальше он не едет —
                        // пограничник сажает его в обратный поезд, как при отказе во въезде.
                        RailBorder.turnBack(p, "Без билета за границу не поедете. Ждите здесь, на платформе: посажу вас в обратный поезд.");
                        BARRED.put(p.getUUID(), e.getValue());
                        it.remove();
                    }
                } else {
                    it.remove();
                }
            }
        }
    }

    /** Для автотеста: на каких перегонах может появиться контролёр (в каждую сторону). */
    public static String debugLegs(RailLine line) {
        StringBuilder sb = new StringBuilder();
        for (int dir = 0; dir < 2; dir++) {
            RailRoute.Stop[] st = line.route.stops(dir);
            java.util.TreeSet<Integer> legs = new java.util.TreeSet<>();
            for (int pick = 0; pick < 64; pick++) {
                legs.add(domesticLeg(line, dir, pick % Math.max(1, st.length - 1)));
            }

            sb.append(dir == 0 ? "туда: " : "; обратно: ");
            for (int i = 0; i < st.length; i++) {
                sb.append(i == 0 ? "" : " → ").append(st[i].name()).append(st[i].kind() == 2 ? " [граница]" : "");
            }

            sb.append("; контролёр на перегонах:");
            for (int i : legs) {
                sb.append(" «").append(st[i].name()).append("→").append(st[i + 1].name()).append('»');
            }
        }

        return sb.toString();
    }

    static int borderIndex(RailLine line, int dir) {
        RailRoute.Stop[] st = line.route.stops(dir);
        int border = -1;
        for (int i = 0; i < st.length; i++) {
            if (st[i].kind() == 2) {
                border = i;
            }
        }

        return border;
    }

    /** Пограничная станция: кого контролёр предупредил про внутренний билет и кто так и не купил международный — выходит здесь. */
    private static void limit(MinecraftServer server, RailLine line, long now) {
        if (LIMIT.isEmpty()) {
            return;
        }

        Iterator<Entry<UUID, Long>> it = LIMIT.entrySet().iterator();
        while (it.hasNext()) {
            Entry<UUID, Long> e = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            double[] r = p == null ? null : riding(p);
            RailRun run = line.runs.get(e.getValue());
            if (r == null || run == null || RailLine.key((int)r[0], (int)r[1]) != e.getValue()) {
                it.remove();
                continue;
            }

            int border = borderIndex(line, run.dir);
            int at = run.stop(now);
            if (RailTickets.hasInternational(p, e.getValue())) {
                ModChat.send(p, tag("Контролёр", "Вижу международный билет — всё в порядке, проезжайте."));
                it.remove();
            } else if (at >= 0 && at == border - 1 && at > 0 && run.doors(now) > 0.6) {
                Entity v = p.getVehicle();
                p.stopRiding();
                if (v instanceof RailStandEntity) {
                    v.discard();
                }

                ModChat.send(
                    p,
                    tag("Контролёр", "Остановка «" + line.route.stops(run.dir)[at].name() + "» — последняя до границы, а билет у вас внутренний. Выходите: купите международный и садитесь на следующий.")
                );
                BARRED.put(p.getUUID(), e.getValue());
                it.remove();
            } else if (border < 0 || run.d(now) > line.headD(run.dir, Math.max(0, border - 1)) + 30.0) {
                it.remove();
            }
        }
    }

    private static void remove(RailNpcs.Walker w) {
        if (w.npc != null && !w.npc.isRemoved()) {
            w.npc.discard();
        }

        if (w.stand != null && !w.stand.isRemoved()) {
            w.stand.discard();
        }
    }

    public static boolean vendorNear(ServerPlayer p) {
        for (RailNpcs.Walker w : WALKERS) {
            if (!w.inspector && w.kind < 0 && !w.npc.isRemoved() && w.npc.distanceToSqr(p) < 20.25) {
                return true;
            }
        }

        return false;
    }

    public static String debugCall(ServerPlayer p, boolean inspector) {
        RailLine line = RailService.line();
        double[] r = riding(p);
        if (line != null && r != null) {
            RailRun run = line.run((int)r[0], (int)r[1]);
            if (run == null) {
                return "рейса нет";
            }

            long now = p.level().getGameTime();
            if (run.stop(now) >= 0 && run.doors(now) > 0.0) {
                return "поезд стоит на остановке с открытыми дверями — " + (inspector ? "контролёр" : "продавец") + " зайдёт в пути";
            }

            spawn(p.level(), line, run, List.of(p), inspector);
            return null;
        } else {
            return "игрок не в электричке";
        }
    }

    public static boolean debugCheck(ServerPlayer p) {
        RailLine line = RailService.line();
        double[] r = riding(p);
        if (line != null && r != null) {
            RailRun run = line.run((int)r[0], (int)r[1]);
            long now = p.level().getGameTime();
            boolean before = EJECT.containsKey(p.getUUID());
            check(p, line, run, RailConfig.get(), now);
            return !EJECT.containsKey(p.getUUID()) || before;
        } else {
            return false;
        }
    }

    public static int debugWalkers() {
        return WALKERS.size();
    }

    public static String debugWalkerInfo() {
        StringBuilder sb = new StringBuilder();

        for (RailNpcs.Walker w : WALKERS) {
            sb.append(w.kind >= 0 ? "гвардия" + w.kind : (w.inspector ? "контролёр" : "продавец"))
                .append(" вагон ")
                .append(w.car)
                .append(String.format(Locale.ROOT, " вдоль %.2f", w.stand.along()))
                .append(w.npc.isRemoved() ? " (убран)" : "")
                .append(", ждёт ")
                .append(w.wait)
                .append("; ");
        }

        return sb.isEmpty() ? "никого" : sb.toString();
    }

    private static final class Walker {
        RailNpcEntity npc;
        RailStandEntity stand;
        long run;
        int car;
        boolean inspector;
        int kind = -1;
        int wait;
        final Set<UUID> done = new HashSet<>();
    }
}

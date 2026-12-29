package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.Safe;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.diia.Fines;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import com.mavmavcat.domkredit.grid.Plot;
import com.mavmavcat.domkredit.road.RoadNet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

/**
 * Путь задержанного: руки за голову → наручники → машина → оформление в участке → изолятор → допрос → суд.
 * Стадия дела хранится в LawData, сами сценки — здесь: вышел и зашёл — продолжится с той же стадии.
 */
public final class Custody {
    private static final Map<UUID, Scene> SCENES = new HashMap<>();
    /** Сколько секунд осталось ждать в изоляторе. */
    private static final Map<UUID, Integer> WAIT = new HashMap<>();
    private static final Map<UUID, Talk> TALKS = new HashMap<>();
    private static final Map<UUID, ServerBossEvent> BARS = new HashMap<>();
    static final int HOLD = 22;
    static final int LAWYER_PRICE = 80;

    /** Допрос: на каком вопросе, когда спросили и чем кончилось. */
    static final class Talk {
        int q;
        int asked;
        /** 0 — ещё идёт, 1 — отпустить, 2 — в суд, 3 — оплатил, 4 — арест без суда. */
        int end;
        OfficerEntity by;
        boolean smiled;
        /** Что уже просил: вода, звонок, запись, сделка (биты); терпение следователя 0…100; детали для проверки. */
        int used;
        int mood = 60;
        boolean checked;
        int hour;
        int coat;
        /** Что он сейчас делает и до какого такта. */
        int act;
        int until;
    }

    private Custody() {
    }

    public static void reset() {
        SCENES.clear();
        Platform.reset();
        WAIT.clear();
        TALKS.clear();
        BARS.clear();
        Life.reset();
        Patrol.reset();
        Shift.reset();
        Walk.reset();
        Grab.reset();
        Abroad.reset();
        Beat.reset();
        Street.reset();
        President.reset();
    }

    public static void onLeave(ServerPlayer p) {
        Scene s = SCENES.remove(p.getUUID());
        if (s != null) {
            s.p = p;
            s.end();
        }

        Life.leave(p);
        TALKS.remove(p.getUUID());
        bar(p, null, 0.0F, null);
    }

    static LawData.Record rec(ServerPlayer p) {
        return LawData.get(p.level().getServer()).record(p.getUUID());
    }

    static void dirty(ServerPlayer p) {
        LawData.get(p.level().getServer()).setDirty();
    }

    static long day(MinecraftServer server) {
        return Math.floorDiv(BankService.now(server), 24000L);
    }

    static boolean scene(ServerPlayer p) {
        // закрытая сцена не в счёт: из её последнего шага начинается следующий случай (поймали у стен → карцер)
        Scene s = SCENES.get(p.getUUID());
        return s != null && !s.over();
    }

    /** Сцена, которая идёт сейчас; null — никакой. */
    static Scene current(ServerPlayer p) {
        Scene s = SCENES.get(p.getUUID());
        return s == null || s.over() ? null : s;
    }

    /** Сцена, в которой задают вопросы; null — не такая. */
    static Event event(ServerPlayer p) {
        return SCENES.get(p.getUUID()) instanceof Event e && !e.over() ? e : null;
    }

    /** Сейчас с ним идёт сцена: задержание, допрос, конвой. */
    /** Человек колонии занят большой сценой: проверкой президента. */
    static boolean holds(OfficerEntity o) {
        for (Scene s : SCENES.values()) {
            if (s instanceof Event e && e.lent.contains(o)) {
                return true;
            }
        }

        return false;
    }

    public static boolean busy(ServerPlayer p) {
        return SCENES.containsKey(p.getUUID()) || Life.controls(p);
    }

    /** Тронул блок посреди сцены: колотит в дверь камеры, пока воет сирена. */
    static boolean tap(ServerPlayer p, BlockPos pos) {
        return SCENES.get(p.getUUID()) instanceof Event e && e.onTap != null && e.onTap.test(pos);
    }

    static void start(ServerPlayer p, Scene s) {
        // случай в колонии уступает большой сцене: освобождению, побегу, сну
        Life.stop(p.getUUID());
        Scene old = SCENES.put(p.getUUID(), s);
        if (old != null && old != s) {
            old.end();
        }
    }

    // ------------------------------------------------------------------ полоска сверху

    static void bar(ServerPlayer p, String text, float part, BossEvent.BossBarColor color) {
        ServerBossEvent b = BARS.get(p.getUUID());
        if (text == null) {
            if (b != null) {
                b.removeAllPlayers();
                BARS.remove(p.getUUID());
            }

            return;
        }

        if (b == null) {
            b = new ServerBossEvent(Component.literal(text), color, BossEvent.BossBarOverlay.NOTCHED_12);
            b.addPlayer(p);
            BARS.put(p.getUUID(), b);
        }

        b.setName(Component.literal(text));
        b.setColor(color);
        b.setProgress(Math.max(0.0F, Math.min(1.0F, part)));
    }

    // ------------------------------------------------------------------ такт

    public static void tick(MinecraftServer server) {
        Patrol.tick(server);
        Beat.tick(server);
        Shift.tick(server);
        Walk.tick(server);
        Safe.run("Street", () -> Street.tick(server));
        Safe.run("President", () -> President.tick(server));
        if (server.getTickCount() % 20 == 11) {
            Safe.run("Order", () -> Order.tick(server));
        }
        for (UUID id : new ArrayList<>(SCENES.keySet())) {
            Scene s = SCENES.get(id);
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive() || p.isRemoved()) {
                SCENES.remove(id);
                s.end();
                continue;
            }

            boolean done;
            try {
                done = s.tick(p);
            } catch (RuntimeException e) {
                Safe.report("Custody:" + s.title + ":" + s.step(), e);
                done = true;
                s.show();
            }

            if (done && SCENES.get(id) == s) {
                SCENES.remove(id);
                s.end();
            }
        }

        Colony.tick(server);
        Life.tick(server);
        if (server.getTickCount() % 20 == 3 && Campus.ready(server)) {
            Plan.tick(server);
        }

        if (server.getTickCount() % 20 == 11) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                LawData.Record r = LawData.get(server).records.get(p.getUUID());
                if (r != null && r.jailed && p.isAlive() && !SCENES.containsKey(p.getUUID())) {
                    second(server, p, r);
                } else if (r == null || !r.jailed) {
                    if (BARS.containsKey(p.getUUID()) && !Breakout.chased(p)) {
                        bar(p, null, 0.0F, null);
                    }

                    if (r != null && r.fugitive && p.isAlive() && !SCENES.containsKey(p.getUUID())) {
                        Breakout.runaway(p, r);
                    }
                }
            }
        }
    }

    /** Сцены нет: что делать дальше, решает стадия дела. */
    private static void second(MinecraftServer server, ServerPlayer p, LawData.Record r) {
        if (!r.searched && r.stage != LawData.Record.COLONY && r.stage != LawData.Record.FREE) {
            // вышел из игры до обыска или сидит ещё с прошлой версии
            Search.quiet(p, false);
        }

        switch (r.stage) {
            case LawData.Record.TAKEN -> {
                LawService.toCell(p);
                r.stage = LawData.Record.HELD;
                dirty(p);
            }
            case LawData.Record.HELD -> {
                if (!Isolator.station(p)) {
                    held(server, p, r);
                }
            }
            case LawData.Record.ASKED -> question(p, true);
            case LawData.Record.TRIAL -> Court.resume(p);
            case LawData.Record.COLONY -> Colony.second(p, r);
            default -> {
                // камера участка: секунды считает LawService
                if (r.stage == LawData.Record.JAIL && Isolator.station(p)) {
                    return;
                }

                bar(p, null, 0.0F, null);
                if (r.stage == LawData.Record.FREE) {
                    r.stage = LawData.Record.JAIL;
                    dirty(p);
                }
            }
        }
    }

    private static void held(MinecraftServer server, ServerPlayer p, LawData.Record r) {
        LawService.keepIn(p);
        int left = WAIT.getOrDefault(p.getUUID(), HOLD) - 1;
        WAIT.put(p.getUUID(), left);
        if (!r.heard) {
            bar(p, "Изолятор временного содержания · следователь придёт через " + Math.max(0, left) + " с", left / (float)HOLD, BossEvent.BossBarColor.YELLOW);
            if (left <= 0) {
                WAIT.remove(p.getUUID());
                question(p, false);
            }

            return;
        }

        bar(p, "Изолятор · ждём конвой в суд", Math.max(0.05F, Math.min(1.0F, 1.0F + left / 240.0F)), BossEvent.BossBarColor.PURPLE);
        if (left % 40 == 0 && left < 0) {
            ModChat.send(p, LawService.police("Судья ещё в пути. Чай будет?.. Чая не будет."));
        }

        if (Campus.ready(server) && left <= HOLD - 6) {
            WAIT.remove(p.getUUID());
            Court.convoy(p);
        } else if (Campus.nowhere(server) && left <= HOLD - 10 || left < -240) {
            WAIT.remove(p.getUUID());
            Court.video(p);
        }
    }

    /** Лёг на нары в изоляторе: время до следователя пролетает. */
    static void nap(ServerPlayer p) {
        if (WAIT.getOrDefault(p.getUUID(), HOLD) > 3 && !rec(p).heard && !busy(p)) {
            WAIT.put(p.getUUID(), 3);
            bunk(p, "Вы задремали на нарах… но тут загремел замок.");
        }
    }

    /** Лечь на нары камеры на пару секунд: видно, что лежит, а не «моргнул». */
    static void bunk(ServerPlayer p, String text) {
        MinecraftServer server = p.level().getServer();
        if (busy(p) || !PoliceHouse.fit(server)) {
            p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.GRAY), true);
            return;
        }

        Plot h = station(server);
        int i = LawService.cellNumber(p);
        Scene s = new Scene(p, "нары");
        s.run(() -> {
            s.hold(pt(h, 3.0, 1.56, i == 0 ? 3.5 : 12.5), face(h, Direction.WEST), EscortEntity.LIE);
            s.sound(SoundEvents.WOOL_PLACE, 1.0F, 0.7F);
            p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.GRAY), true);
        }).pause(64);
        s.run(() -> s.loose(pt(h, 3.0, 1, i == 0 ? 5.4 : 10.4), face(h, Direction.EAST)));
        start(p, s);
    }

    // ------------------------------------------------------------------ участок: точки чертежа

    static Plot station(MinecraftServer server) {
        return PoliceHouse.plot(LawData.get(server));
    }

    static Vec3 pt(Plot h, double u, double y, double t) {
        double[] c = PoliceHouse.world(h, u, t);
        return new Vec3(c[0], h.y() + y, c[1]);
    }

    static List<Vec3> pts(Plot h, double[]... q) {
        List<Vec3> out = new ArrayList<>();
        for (double[] v : q) {
            out.add(pt(h, v[0], v[1], v[2]));
        }

        return out;
    }

    private static final double[][] IN = {{8.5, 1, -0.6}, {8.5, 1, 2.5}, {8.5, 1, 5.3}};
    private static final double[][][] TO_CELL = {
        {{5.7, 1, 5.5}, {4.5, 1, 5.5}, {3.4, 1, 5.4}}, {{11.5, 1, 5.7}, {11.5, 1, 8.5}, {11.4, 1, 9.5}, {6.0, 1, 9.5}, {5.6, 1, 10.5}, {4.5, 1, 10.5}, {3.4, 1, 10.5}}
    };
    private static final double[][][] FROM_CELL = {
        {{4.5, 1, 5.5}, {5.7, 1, 5.5}, {8.5, 1, 5.2}, {11.5, 1, 5.7}, {11.5, 1, 8.5}, {11.4, 1, 9.5}, {6.4, 1, 9.6}}, {{4.5, 1, 10.5}, {5.7, 1, 10.5}, {6.2, 1, 11.4}}
    };
    private static final double[][] UP = {{6.3, 1, 12.0}, {7.0, 1, 12.0}, {12.0, 6, 12.0}, {12.6, 6, 11.8}, {12.4, 6, 9.6}, {11.5, 6, 9.4}, {11.5, 6, 7.4}, {12.5, 6, 6.6}};
    private static final double[][] DOWN = {{11.5, 6, 7.4}, {11.5, 6, 9.4}, {12.4, 6, 9.6}, {12.6, 6, 11.8}, {12.0, 6, 12.0}, {7.0, 1, 12.0}, {6.3, 1, 11.9}, {6.4, 1, 9.6}, {11.4, 1, 9.5}, {11.5, 1, 8.5}, {11.5, 1, 5.7}, {8.5, 1, 5.2}};

    private static double[][] join(double[][]... parts) {
        List<double[]> l = new ArrayList<>();
        for (double[][] q : parts) {
            l.addAll(List.of(q));
        }

        return l.toArray(double[][]::new);
    }

    static float face(Plot h, Direction d) {
        return h.dir(d).toYRot();
    }

    // ------------------------------------------------------------------ задержание

    static void capture(ServerPlayer p, PatrolCarEntity car, List<PoliceEntity> cops, boolean calmly) {
        capture(p, car, cops, List.of(), null, calmly);
    }

    /** squad и van — группа захвата и её фургон: берёт она, а наряд прикрывает. */
    static void capture(ServerPlayer p, PatrolCarEntity car, List<PoliceEntity> cops, List<PoliceEntity> squad, PatrolCarEntity van, boolean calmly) {
        LawData.Record r = rec(p);
        // после оформления побеги обнулятся — строгость считаем до него
        int danger = Crime.danger(r);
        boolean deal = calmly && Abroad.deal(p);
        LawService.detain(p);
        if (deal) {
            // вернулся сам, как и договаривались со следователем
            r.confessed = true;
            r.sorry = true;
            r.resisted = 0;
            ModChat.send(p, LawService.police(Lines.pick(p, "abroad.deal.done")));
        }

        Event s = new Event(p, "задержание");
        // шаги этой сцены идут в конец, как в обычной; вопросы — через split
        s.inline = false;
        s.shy = true;
        s.car = car;
        if (car != null) {
            car.siren(false);
            car.ttl = 4800;
        }

        List<PoliceEntity> men = new ArrayList<>(squad.size() > 1 ? squad : cops);
        for (PoliceEntity c : squad.size() > 1 ? cops : squad) {
            men.add(c);
        }

        for (PoliceEntity c : men) {
            c.puppet();
            s.cast.add(c);
        }

        PoliceEntity a = men.get(0);
        PoliceEntity b = men.size() > 1 ? men.get(1) : a;
        List<PoliceEntity> rest = men.size() > 2 ? new ArrayList<>(men.subList(2, men.size())) : List.of();
        Vec3 at = Scene.ground(p.level(), p);
        float yaw = p.getYRot();
        s.run(() -> {
            s.hold(at, yaw, calmly ? EscortEntity.HANDS : EscortEntity.STAND);
            Scene.title(p, Component.empty(), Component.literal(calmly ? "Вы подняли руки. Не двигайтесь." : "Догнали!").withStyle(ChatFormatting.YELLOW), 40);
        });
        Grab.Manner how = new Grab.Manner(calmly, danger);
        how.car = car;
        how.more = rest;
        Grab.player(
            s, () -> a, () -> b == a ? null : b, how, Lines.pick(p, danger == 0 ? "cop.lie.soft" : r.charge.equals(Crime.ESCAPE) ? "cop.order.run" : "cop.order"), Lines.pick(p, "cop.frisk")
        );
        if (!rest.isEmpty()) {
            s.run(() -> s.also(withdraw(s, rest, van)));
        }

        s.say(b, "Вы задержаны. Подозрение: " + r.charge + ", " + Crime.article(r.charge) + "." + Crime.more(r), 38 + 14 * Crime.also(r).size());
        s.say(a, Lines.pick(p, "cop.rights"), 34);
        Search.show(s, () -> a, true);
        if (!calmly) {
            s.say(b, "И за бег — отдельное спасибо. Впишем в протокол.", 24);
        }

        OfficerEntity[] o = new OfficerEntity[1];
        s.split(() -> Booking.chat(s, o, a, b, danger, calmly));
        s.run(() -> s.speak(o[0] == null ? b : o[0], "Пошли. " + (s.car != null ? "В машину." : "Машина за углом."))).pause(18);
        s.run(() -> {
            // кто крутил — тот слева, у заломленной руки; второй справа
            s.front = b == a ? null : o[0] == null ? b : o[0];
            s.rear = a;
        });
        ride(s, r);
        start(p, s);
    }

    /** Прикрытие больше не нужно: к своей машине и следом; машины нет — просто расходятся. */
    static java.util.function.BooleanSupplier withdraw(Scene s, List<? extends ModNpc> men, PatrolCarEntity van) {
        int[] t = {0};
        Vec3[] to = new Vec3[men.size()];
        return () -> {
            t[0]++;
            boolean all = true;
            boolean car = van != null && van.isAlive();
            for (int i = 0; i < men.size(); i++) {
                ModNpc n = men.get(i);
                if (!n.isAlive() || n.isPassenger()) {
                    continue;
                }

                n.act(Act.STAND);
                if (to[i] == null) {
                    Vec3 d = n.position().subtract(s.p.position());
                    Vec3 v = Walk.stand(s.level, n.position(), new Vec3(d.x, 0.0, d.z).normalize().scale(9.0));
                    to[i] = car ? Walk.floor(s.level, van.beside(i % 2 == 0, 0.0)) : v == null ? n.position() : v;
                }

                if (Walk.toward(n, to[i], 0.17) || n.position().distanceTo(to[i]) < 0.9) {
                    if (car) {
                        n.startRiding(van, true, true);
                        s.sound(SoundEvents.IRON_DOOR_CLOSE, 0.6F, 1.0F);
                    } else if (t[0] > 60) {
                        s.dismiss(n);
                        continue;
                    }
                }

                all &= n.isPassenger();
            }

            if (car && (all || t[0] > 260)) {
                for (ModNpc n : men) {
                    // с машиной уедут и пропадут вместе с ней
                    if (n.isPassenger()) {
                        s.cast.remove(n);
                    } else {
                        s.dismiss(n);
                    }
                }

                van.siren(false);
                Patrol.home(s.level, van);
                return true;
            }

            return all || t[0] > 260;
        };
    }

    private static boolean near(ModNpc n, Vec3 to, double speed, Vec3 look) {
        return Grab.near(n, to, speed, look);
    }

    /** До машины, на заднее сиденье и в участок. */
    static void ride(Scene s, LawData.Record r) {
        RoadNet.Node st = Patrol.station(s.server);
        if (s.car != null) {
            s.walk(() -> Walk.path(s.level, s.esc.position(), s.car.beside(false, -0.6)), 0.19);
            board(s);
            List<Vec3>[] way = new List[]{List.of()};
            s.run(() -> {
                if (st != null) {
                    List<Vec3> all = RoadRide.to(RoadNet.get(s.server), s.car.getX(), s.car.getZ(), st);
                    if (all.size() > 6 && all.get(0).distanceTo(s.car.position()) < 14.0) {
                        double len = RoadRide.length(all);
                        way[0] = RoadRide.firmHead(s.level, all, len <= 320.0 ? len : 170.0);
                    }
                }

                if (RoadRide.length(way[0]) > 12.0) {
                    s.car.drive(way[0], 0.85, false);
                    s.car.siren(true);
                }
            });
            s.say(s.front, Lines.pick(s.p, "cop.ride"), 50);
            s.then("едут в участок", 420, null, () -> s.car == null || s.car.left() < 26.0);
        } else {
            s.pause(10);
        }

        s.run(() -> s.fade("Участок полиции"));
        s.pause(24);
        s.run(() -> arrive(s, r, st));
    }

    /** Посадить в машину: игрок сзади, конвой впереди. */
    static void board(Scene s) {
        s.run(() -> {
            s.sound(SoundEvents.IRON_DOOR_OPEN, 0.7F, 1.4F);
            s.p.stopRiding();
            if (s.esc != null) {
                s.esc.discard();
                s.esc = null;
            }

            s.p.startRiding(s.car, true, true);
        }).pause(10).run(() -> {
            for (ModNpc n : new ModNpc[]{s.front, s.rear}) {
                if (n != null) {
                    n.startRiding(s.car, true, true);
                }
            }

            s.sound(SoundEvents.IRON_DOOR_CLOSE, 0.8F, 1.3F);
        }).pause(14);
    }

    /** Машина на новом месте: старая с людьми убирается, всё собирается заново у въезда. */
    static void jump(Scene s, List<Vec3> way, double speed) {
        Vec3 at = way.get(0);
        s.p.stopRiding();
        for (ModNpc n : new ModNpc[]{s.front, s.rear}) {
            if (n != null) {
                n.stopRiding();
            }
        }

        if (s.esc != null) {
            s.esc.discard();
            s.esc = null;
        }

        if (s.car != null) {
            s.car.discard();
        }

        s.level.getChunk(BlockPos.containing(at));
        s.p.teleportTo(s.level, at.x, at.y, at.z, java.util.Set.of(), 0.0F, 0.0F, true);
        s.car = ModEntities.PATROL_CAR.create(s.level, EntitySpawnReason.EVENT);
        if (s.car == null) {
            return;
        }

        s.car.ttl = 6000;
        s.car.drive(way, speed, true);
        s.level.addFreshEntity(s.car);
        s.p.startRiding(s.car, true, true);
        s.front = again(s, s.front, at);
        s.rear = again(s, s.rear, at);
    }

    /** Тот же человек в новом месте: у сущности, оставшейся в выгруженном чанке, жизни уже нет. */
    private static ModNpc again(Scene s, ModNpc old, Vec3 at) {
        if (old == null) {
            return null;
        }

        String name = old.getCustomName() == null ? "Конвой" : old.getCustomName().getString();
        int skin = old instanceof OfficerEntity o ? o.skin() : old instanceof PoliceEntity q ? q.skin() : 0;
        s.dismiss(old);
        OfficerEntity n = s.actor(OfficerEntity.CONVOY, skin, name, at, 0.0F);
        if (n != null) {
            n.startRiding(s.car, true, true);
        }

        return n;
    }

    /**
     * Пришёл в участок сам: конвой, скрутка у стойки, оформление. Мелочь — сразу камера на полсрока; серьёзное дело всё равно идёт
     * через допрос и суд, но явка записана как признание и раскаяние.
     */
    static void surrender(ServerPlayer p, OfficerEntity desk) {
        LawData.Record r = rec(p);
        Plot h = station(p.level().getServer());
        int half = Math.max(30, r.sentence / 2);
        // взрывчатка в кармане найдётся при обыске — и дело сразу не мелкое
        boolean petty = Crime.petty(r.wanted) && !Search.carries(p);
        Scene s = new Scene(p, "явка с повинной");
        s.run(() -> {
            LawService.detain(p);
            r.confessed = true;
            r.sorry = true;
            r.resisted = 0;
            dirty(p);
            s.speak(desk, Lines.pick(p, "desk.come"));
            s.hold(pt(h, 8.5, 1, 4.2), face(h, Direction.SOUTH), EscortEntity.HANDS);
            s.sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 0.8F);
            s.front = s.actor(OfficerEntity.CONVOY, 0, "Конвоир Бойко", pt(h, 8.5, 1, 1.2), face(h, Direction.SOUTH));
            s.rear = s.actor(OfficerEntity.CONVOY, 9, "Конвоир Лысенко", pt(h, 9.6, 1, 1.2), face(h, Direction.SOUTH));
        }).pause(40);
        Grab.player(s, () -> s.rear, () -> s.front, true, Lines.pick(p, "desk.lie"), Lines.pick(p, "cop.frisk"));
        Search.show(s, () -> s.front, true);
        s.say(desk, "Дело: " + Crime.main(r) + "." + Crime.more(r) + " Явку записал: признание и раскаяние.", 40);
        s.run(() -> s.sound(SoundEvents.VILLAGER_WORK_CARTOGRAPHER, 1.0F, 1.0F)).pause(12);
        s.say(desk, petty ? "Мелочь. " + LawService.time(half) + " в камере вместо " + LawService.time(Math.max(60, r.sentence)) + " — и домой." : Lines.pick(p, "desk.court"), 40);
        lock(s, h, r, false, petty);
        if (petty) {
            s.run(() -> LawService.jail(p, half, r.charge));
        }

        start(p, s);
    }

    /** Высадить у борта: задержанный в наручниках, конвой рядом. */
    static void alight(Scene s) {
        s.run(() -> {
            if (s.car == null) {
                return;
            }

            s.car.siren(false);
            s.sound(SoundEvents.IRON_DOOR_OPEN, 0.8F, 1.3F);
            for (ModNpc n : new ModNpc[]{s.front, s.rear}) {
                if (n != null) {
                    n.stopRiding();
                    n.puppet();
                }
            }

            Vec3 at = Walk.floor(s.level, s.car.beside(false, -0.6));
            // у участка уже не спешат: разогнули
            s.led = EscortEntity.CUFFED;
            s.hold(at, s.car.getYRot(), EscortEntity.CUFFED);
            if (s.front != null) {
                s.front.setPos(Walk.floor(s.level, at.add(s.car.beside(false, 0.8).subtract(s.car.position()).scale(0.4))));
            }

            if (s.rear != null) {
                s.rear.setPos(Walk.floor(s.level, s.car.beside(false, -2.0)));
            }
        }).pause(12);
    }

    /** Участок стоит не у площадки: машина подъезжает прямо к крыльцу. */
    static boolean apart(Plot h, RoadNet.Node st) {
        return h != null && pt(h, 8.5, 1, -1.5).distanceTo(new Vec3(st.x + 0.5, st.y, st.z + 0.5)) > 46.0;
    }

    private static void arrive(Scene s, LawData.Record r, RoadNet.Node st) {
        s.skip();
        if (!PoliceHouse.ready(s.server) || st == null) {
            s.run(() -> {
                s.end();
                LawService.toCell(s.p);
                r.stage = LawData.Record.HELD;
                dirty(s.p);
                s.show();
            });
            // end() закрывает сцену: дальше — изолятор
            return;
        }

        Plot h = station(s.server);
        List<Vec3> way = List.of();
        boolean apart = apart(h, st);
        if (s.car != null && !apart) {
            List<Vec3> all = RoadRide.to(RoadNet.get(s.server), s.car.getX(), s.car.getZ(), st);
            way = RoadRide.tail(all, 46.0);
            if (way.size() > 4) {
                // не доезжая до самой середины площадки
                way = RoadRide.head(way, RoadRide.length(way) - 2.0);
            }
        }

        if (RoadRide.length(way) > 10.0) {
            jump(s, way, 0.6);
            s.car.siren(true);
        } else if (apart) {
            jump(s, List.of(pt(h, 1.5, 1, -3.0), pt(h, 7.5, 1, -3.0)), 0.3);
        } else {
            Vec3 at = new Vec3(st.x + 0.5, st.y, st.z + 0.5);
            Vec3 door = pt(h, 8.5, 1, -1.5);
            Vec3 d = door.subtract(at);
            Vec3 from = at.subtract(new Vec3(d.x, 0.0, d.z).normalize().scale(2.0));
            jump(s, List.of(from, at), 0.3);
        }

        s.pause(6).run(s::show);
        s.then("подъезжают", 260, null, () -> s.car == null || s.car.arrived());
        s.pause(6);
        alight(s);
        if (PoliceHouse.broken(s.server)) {
            ruins(s);
            return;
        }

        s.walk(() -> {
            List<Vec3> l = Walk.path(s.level, s.esc.position(), pt(h, 8.5, 1, -0.6));
            l.addAll(pts(h, IN));
            return l;
        }, 0.19);
        s.run(() -> {
            if (s.car != null) {
                s.car.ttl = 200;
                s.car = null;
            }

            s.esc.face(face(h, Direction.SOUTH));
        });
        // дежурный оформляет
        ModNpc[] duty = new ModNpc[1];
        s.run(() -> duty[0] = PoliceHouse.duty(s.server) == null ? s.front : PoliceHouse.duty(s.server)).pause(8);
        s.then("слова", 46 + 12 * Crime.also(r).size(), () -> s.speak(duty[0], "Так, кто у нас? " + s.p.getName().getString() + "… Записал. Статья: " + r.charge + "." + Crime.more(r)), () -> false);
        Search.desk(s, () -> duty[0]);
        s.then("слова", 40, () -> s.speak(duty[0], Search.count(s.p) > 0 ? "Вещи — на склад, ремень и шнурки — на стол. Распишитесь." : "Ремень и шнурки — на стол. Распишитесь."), () -> false);
        s.run(() -> s.sound(SoundEvents.VILLAGER_WORK_CARTOGRAPHER, 1.0F, 1.0F)).pause(14);
        Booking.photo(s, () -> duty[0], face(h, Direction.SOUTH));
        s.then("слова", 24, () -> s.speak(duty[0], r.arrests > 1 ? "Опять к нам. Камера ваша, матрас помнит." : "В камеру. Следователь скоро подойдёт."), () -> false);
        lock(s, h, r, false, false);
    }

    /** Привезли, а участка нет: пока ехали, прилетело. Сажать некуда — снимают наручники и отпускают под подписку. */
    private static void ruins(Scene s) {
        s.run(() -> {
            for (ModNpc n : new ModNpc[]{s.front, s.rear}) {
                if (n != null) {
                    n.lookAt(pt(station(s.server), 8.5, 3, 6));
                }
            }
        }).pause(24);
        s.run(() -> s.speak(s.front, Lines.pick(s.p, "ruins.where"))).pause(50);
        s.run(() -> s.speak(s.rear == null ? s.front : s.rear, Lines.pick(s.p, "ruins.next"))).pause(50);
        Grab.off(s, () -> s.front, null, s.p.getYRot());
        s.run(() -> LawService.bail(s.p)).pause(16);
        s.run(() -> {
            if (s.car != null) {
                for (ModNpc n : new ModNpc[]{s.front, s.rear}) {
                    if (n != null) {
                        n.startRiding(s.car, true, true);
                    }
                }

                s.sound(SoundEvents.IRON_DOOR_CLOSE, 0.8F, 1.3F);
                RoadNet.Node st = Patrol.station(s.server);
                List<Vec3> way = st == null ? List.of() : RoadRide.head(RoadRide.from(RoadNet.get(s.server), st, s.car.getX() + 90.0, s.car.getZ() + 90.0), 60.0);
                if (way.size() > 4 && way.get(0).distanceTo(s.car.position()) < 14.0) {
                    s.car.drive(way, 0.6, false);
                }
            }
        }).pause(50);
    }

    /** Из приёмной (или сверху) — в камеру, дверь закрывается, сцена кончается. arrest — срок уже назначен, допроса не будет. */
    private static void lock(Scene s, Plot h, LawData.Record r, boolean above, boolean arrest) {
        int i = LawService.cellNumber(s.p);
        s.walk(() -> pts(h, above ? join(DOWN, TO_CELL[i]) : TO_CELL[i]), 0.2);
        s.run(() -> {
            s.sound(SoundEvents.CHAIN_BREAK, 1.0F, 1.5F);
            s.loose(pt(h, 2.9, 1, i == 0 ? 5.4 : 10.5), face(h, Direction.EAST));
            r.stage = LawData.Record.HELD;
            WAIT.put(s.p.getUUID(), HOLD);
            dirty(s.p);
        });
        s.then("уходят", 60, null, () -> {
            boolean a = s.front == null || near(s.front, pt(h, i == 0 ? 8.5 : 9.0, 1, i == 0 ? 4.0 : 9.5), 0.17, pt(h, 8.5, 1, -4));
            boolean b = s.rear == null || near(s.rear, pt(h, i == 0 ? 7.4 : 10.0, 1, i == 0 ? 3.6 : 9.5), 0.17, pt(h, 8.5, 1, -4));
            return a & b;
        });
        s.run(() -> s.sound(SoundEvents.IRON_DOOR_CLOSE, 1.0F, 0.8F));
        s.run(() -> {
            if (!r.heard && !arrest) {
                ModChat.send(s.p, LawService.police("Вы в изоляторе временного содержания. Скоро допрос: признание, адвокат и возмещение ущерба смягчают приговор, ложь — наоборот."));
            }
        });
    }

    // ------------------------------------------------------------------ допрос

    static void question(ServerPlayer p, boolean resumed) {
        LawData.Record r = rec(p);
        MinecraftServer server = p.level().getServer();
        r.stage = LawData.Record.ASKED;
        dirty(p);
        bar(p, null, 0.0F, null);
        Scene s = new Scene(p, "допрос");
        Talk t = new Talk();
        TALKS.put(p.getUUID(), t);
        if (!PoliceHouse.fit(server)) {
            // участка нет — следователь приходит к решётке старой тюрьмы
            LawService.toCell(p);
            BlockPos c = p.blockPosition();
            s.run(() -> t.by = s.actor(OfficerEntity.INVESTIGATOR, 7, "Следователь Ковальчук", new Vec3(c.getX() + 3.5, c.getY(), c.getZ() + 0.5), 90.0F));
            s.pause(20);
            talk(s, t);
            s.run(() -> decide(s, t, null));
            start(p, s);
            return;
        }

        Plot h = station(server);
        int i = LawService.cellNumber(p);
        if (!resumed) {
            double[][] in = i == 0 ? new double[][]{{11.5, 1, 9.4}, {11.5, 1, 8.5}, {11.5, 1, 5.8}, {8.0, 1, 5.2}, {5.9, 1, 5.5}} : new double[][]{{8.6, 1, 9.5}, {6.6, 1, 9.6}, {5.8, 1, 10.5}};
            s.run(() -> {
                t.by = s.actor(OfficerEntity.INVESTIGATOR, 7, "Следователь Ковальчук", pt(h, in[0][0], 1, in[0][2]), 0.0F);
                s.rear = s.actor(OfficerEntity.CONVOY, 0, "Конвоир Бойко", pt(h, i == 0 ? 11.5 : 12.6, 1, 9.5), 0.0F);
            });
            s.stroll(() -> t.by, pts(h, in), 0.17);
            s.run(() -> s.speak(t.by, "Следователь Ковальчук. На допрос. Руки за спину."));
            s.pause(26);
            s.run(() -> {
                s.hold(pt(h, 3.4, 1, i == 0 ? 5.4 : 10.5), face(h, Direction.EAST), EscortEntity.CUFFED);
                s.sound(SoundEvents.CHAIN_PLACE, 1.0F, 1.6F);
                s.front = t.by;
            }).pause(10);
            s.walk(() -> pts(h, join(FROM_CELL[i], UP)), 0.21);
        } else {
            s.run(() -> {
                s.hold(pt(h, 12.5, 6, 6.6), face(h, Direction.NORTH), EscortEntity.SIT);
                t.by = s.actor(OfficerEntity.INVESTIGATOR, 7, "Следователь Ковальчук", pt(h, 10.0, 6, 6.4), 0.0F);
                s.rear = s.actor(OfficerEntity.CONVOY, 0, "Конвоир Бойко", pt(h, 11.5, 6, 7.4), 0.0F);
            }).pause(10);
        }

        s.run(() -> s.front = null);
        s.seat(pt(h, 12.5, 6, 6.5), face(h, Direction.NORTH));
        s.run(() -> {
            if (s.rear != null) {
                s.rear.stand(pt(h, 10.2, 6, 7.4), face(h, Direction.EAST));
            }
        });
        s.stroll(() -> t.by, pts(h, new double[]{10.0, 6, 6.4}, new double[]{10.0, 6, 4.4}, new double[]{12.5, 6, 4.4}), 0.17);
        s.run(() -> t.by.look(face(h, Direction.SOUTH), 0.0F));
        s.pause(6);
        talk(s, t);
        s.run(() -> decide(s, t, h));
        start(p, s);
    }

    private static void talk(Scene s, Talk t) {
        LawData.Record r = rec(s.p);
        t.hour = 1 + s.p.getRandom().nextInt(5);
        t.coat = s.p.getRandom().nextInt(4);
        s.run(() -> Booking.enter(s, t)).pause(10);
        s.run(() -> s.speak(t.by, "Запись пошла. Дело: " + r.charge + "." + Crime.more(r) + " У нас " + Crime.proof(r.evidence) + "."));
        s.pause(16);
        s.run(() -> {
            t.asked = s.total;
            Menu.open(s.p, t.by, null);
        });
        s.then("допрос", 3600, null, () -> {
            if (t.end != 0) {
                return true;
            }

            Booking.mind(s, t);
            int gone = s.total - t.asked;
            if (gone > 0 && gone % 160 == 0) {
                // закрыл окно — следователь терпеливо спрашивает ещё раз
                Menu.open(s.p, t.by, null);
            }

            if (gone > 900) {
                s.speak(t.by, "Молчите? Так и запишем.");
                next(s.p, t, null);
            }

            return t.end != 0;
        });
        s.run(() -> Menu.close(s.p));
        s.pause(8);
    }

    /** Окно допроса. */
    public static Menu menu(ServerPlayer p, OfficerEntity npc) {
        Talk t = TALKS.get(p.getUUID());
        if (t == null || t.by != npc || t.end != 0) {
            return null;
        }

        LawData.Record r = rec(p);
        Menu m = new Menu(npc).leave("Молчать");
        boolean own = r.lawyer > 0;
        if (t.q == Booking.CHECK) {
            Booking.check(m, t);
        } else if (t.q == 0) {
            m.line("Вас подозревают: " + r.charge + "." + Crime.more(r)).line("Доказательства: " + Crime.proof(r.evidence) + "." + (own ? " Адвокат рядом." : ""));
            m.item(1, 0, "Признаюсь, это я", "Признание смягчает приговор.", true);
            m.item(1, 1, "Это не я", r.evidence >= 2 ? "Доказательства сильные — ложь запишут в дело." : "Доказательства слабые — могут и отпустить.", true);
            m.item(1, 2, "Без комментариев", "Ваше право: не поможет, но и не навредит.", true);
            if (!own) {
                m.item(2, 0, "Позвать своего адвоката — " + Wallet.text(p, LAWYER_PRICE), "Оспорит улики и скостит срок в суде. Без него дадут бесплатного.", Wallet.able(p) >= LAWYER_PRICE);
            }
        } else if (t.q == 1) {
            String[] e = Crime.excuse(r.charge);
            m.line(Crime.ask(r.charge)).line(Booking.detail(t));
            m.item(1, 0, "«" + e[0] + "»", "Раскаяние суд учтёт.", true);
            m.item(1, 1, "«" + e[1] + "»", r.confessed ? "Вы только что признались… Смело." : "Вдруг поверит.", true);
            m.item(1, 2, "«" + e[2] + "»", "Шутить со следователем — на свой риск.", true);
        } else if (t.q == 2) {
            m.line("Ущерб хозяину — " + Wallet.text(p, r.damage) + ". Возместите сейчас?");
            m.item(1, 0, "Возместить " + Wallet.text(p, r.damage), "Заметно смягчает приговор.", Wallet.able(p) >= r.damage);
            m.item(1, 1, "Не буду", "Сумму взыщут по решению суда.", true);
        } else {
            int owed = BankData.get(p.level().getServer()).fines(p.getUUID());
            m.line("Дело простое, суд не нужен. За вами " + Wallet.text(p, owed) + ".");
            m.item(1, 0, "Оплатить " + Wallet.text(p, owed) + " и уйти", "И вы свободны прямо сейчас.", owed > 0 && Wallet.able(p) >= owed);
            m.item(1, 1, "Отсидеть вместо штрафа", "Арест на " + LawService.time(Math.max(60, r.sentence)) + ", долг после него списан.", true);
        }

        Booking.asks(p, m, r, t);
        return m;
    }

    public static String act(ServerPlayer p, OfficerEntity npc, int a, int b) {
        Talk t = TALKS.get(p.getUUID());
        if (t == null || t.by != npc || t.end != 0) {
            return null;
        }

        LawData.Record r = rec(p);
        if (a == 3) {
            String said = Booking.request(p, r, t, b);
            dirty(p);
            return said;
        }

        if (a == 2) {
            if (r.lawyer == 0) {
                String lack = Wallet.pay(p, LAWYER_PRICE, "адвокат");
                if (lack != null) {
                    return lack;
                }

                r.lawyer = 1;
                r.evidence = Math.max(0, r.evidence - 1);
                dirty(p);
                return "Адвокат приехал и уже придрался к протоколу: улик стало меньше.";
            }

            return null;
        }

        String say = null;
        if (t.q == Booking.CHECK) {
            say = Booking.checked(r, t, b);
        } else if (t.q == 0) {
            if (b == 0) {
                r.confessed = true;
                t.mood += 20;
                say = "Правильное решение. Так и запишем: чистосердечное.";
            } else if (b == 1) {
                if (r.evidence >= 2) {
                    r.lies++;
                    t.mood -= 25;
                    Booking.move(t, Act.SLAM, 34);
                    say = "Не вы? А на записи — ваша куртка, ваша походка и ваше лицо.";
                } else {
                    say = "Хм. Доказать обратное мне пока нечем…";
                }
            } else {
                say = "Молчание — золото. Кредо за него, правда, не дают.";
            }
        } else if (t.q == 1) {
            if (b == 0) {
                r.sorry = true;
                say = "Раскаяние — это хорошо. Суд любит раскаяние.";
            } else if (b == 1) {
                r.lies += r.evidence >= 2 || r.confessed ? 1 : 0;
                say = r.evidence >= 2 || r.confessed ? "Записал: «путается в показаниях»." : "Допустим…";
            } else {
                t.smiled = p.getRandom().nextBoolean();
                if (!t.smiled) {
                    r.lies++;
                }

                say = t.smiled ? "*следователь фыркнул в чай* Ладно, это мы не запишем." : "Очень смешно. Записал дословно, судья оценит.";
            }
        } else if (t.q == 2) {
            if (b == 0) {
                String lack = Wallet.pay(p, r.damage, "возмещение ущерба");
                if (lack != null) {
                    return lack;
                }

                r.paid = true;
                say = "Квитанцию подшиваю. Хозяин претензий не имеет.";
            } else {
                say = "Значит, взыщут через суд.";
            }
        } else {
            if (b == 0) {
                BankData bank = BankData.get(p.level().getServer());
                int owed = bank.fines(p.getUUID());
                String lack = owed <= 0 ? null : Wallet.pay(p, owed, "штраф");
                if (lack != null) {
                    return lack;
                }

                bank.clearFines(p.getUUID(), BankData.Fine.PAID);
                t.end = 3;
                say = "Оплата прошла. Распишитесь и свободны.";
            } else {
                t.end = 4;
                say = "Как скажете. Камера проветрена.";
            }
        }

        dirty(p);
        if (t.end == 0) {
            next(p, t, say);
        }

        return say;
    }

    private static void next(ServerPlayer p, Talk t, String said) {
        LawData.Record r = rec(p);
        t.asked = SCENES.containsKey(p.getUUID()) ? SCENES.get(p.getUUID()).total : 0;
        boolean petty = Crime.petty(r) && r.resisted == 0;
        if (t.q == 1 && !t.checked && !petty) {
            t.q = Booking.CHECK;
            return;
        }

        t.q = t.q == Booking.CHECK ? 2 : t.q + 1;
        if (t.q == 2 && (r.damage <= 0 || r.paid)) {
            t.q++;
        }

        if (t.q == 3 && !petty) {
            t.end = r.evidence <= 1 && !r.confessed && r.lies == 0 && !r.charge.equals(Crime.ESCAPE) ? 1 : 2;
        } else if (t.q == 3 && BankData.get(p.level().getServer()).fines(p.getUUID()) <= 0) {
            t.end = 1;
        } else if (t.q > 3) {
            t.end = 4;
        }
    }

    private static void decide(Scene s, Talk t, Plot h) {
        LawData.Record r = rec(s.p);
        TALKS.remove(s.p.getUUID());
        s.skip();
        switch (t.end) {
            case 1, 3 -> {
                s.say(t.by, t.end == 3 ? "Больше не копите. Дія сама напомнит, если что." : Crime.petty(r.charge) ? "Предупреждение на первый раз. Идите." : "Улик не хватает. Отпускаю… но камеры в городе работают.", 34);
                s.run(() -> s.fade("Через полчаса…")).pause(26);
                s.run(() -> {
                    String why = t.end == 3 ? "штраф оплачен, дело закрыто" : "отпущен после допроса — " + (Crime.petty(r.charge) ? "предупреждение" : "не хватило улик");
                    BlockPos out = h == null ? null : h.at(PoliceStation.DOOR_U, 1, -2);
                    s.end();
                    LawService.free(s.p, "Вы свободны: " + why + ".", why, out);
                    s.show();
                });
            }
            case 4 -> {
                s.say(t.by, "Арест на " + LawService.time(Math.max(60, r.sentence)) + ". Судья подтвердил по телефону.", 30);
                if (h != null) {
                    lock(s, h, r, true, true);
                }

                s.run(() -> LawService.jail(s.p, Math.max(60, r.sentence), r.charge));
            }
            default -> {
                r.heard = true;
                r.stage = LawData.Record.HELD;
                dirty(s.p);
                s.say(t.by, "Всё ясно. Материалы передаю в суд, там и решат.", 34);
                if (h == null) {
                    return;
                }

                if (Campus.ready(s.server)) {
                    r.stage = LawData.Record.TRIAL;
                    s.front = t.by;
                    s.walk(() -> pts(h, join(DOWN, new double[][]{{8.5, 1, 2.5}, {8.5, 1, -0.8}})), 0.21);
                    Court.depart(s);
                } else {
                    s.front = t.by;
                    lock(s, h, r, true, false);
                    s.run(() -> ModChat.send(s.p, LawService.police("Суд заседает далеко за городом. Конвой уже выехал — подождите в камере.")));
                }
            }
        }
    }

    // ------------------------------------------------------------------ для проверки

    public static String debug(ServerPlayer p) {
        LawData.Record r = rec(p);
        Scene s = SCENES.get(p.getUUID());
        return "стадия " + r.stage + ", сцена " + (s == null ? "—" : s.title + "/" + s.step() + "/" + s.age) + ", патруль " + Patrol.debug(p.getUUID()) + ", статья «" + r.charge + "», улики " + r.evidence;
    }

    public static OfficerEntity debugAsker(ServerPlayer p) {
        Talk t = TALKS.get(p.getUUID());
        return t == null ? null : t.by;
    }

    public static String debugStep(ServerPlayer p) {
        Scene s = SCENES.get(p.getUUID());
        LawData.Record r = rec(p);
        return r.stage + ":" + (s == null ? Patrol.active(p.getUUID()) ? "патруль" : r.wanted.isEmpty() ? "—" : "розыск" : s.title + "/" + s.step());
    }

    public static boolean debugBusy(ServerPlayer p) {
        return SCENES.containsKey(p.getUUID()) || Patrol.active(p.getUUID());
    }

    public static void debugHurry(ServerPlayer p) {
        WAIT.put(p.getUUID(), 1);
    }
}

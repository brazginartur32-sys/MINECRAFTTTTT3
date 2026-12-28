package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.war.Hours;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Колония в войну: утром и вечером расчёт в подвале, ночёвка там же, тревоги, прилёты по самой колонии и что бывает потом. */
final class LifeWar {
    /** Куда может прилететь: точка и коробка здания (u1, t1, u2, t2). */
    private static final double[][] SPOTS = {{45, 5, 38}, {75, 5, 37}, {86, 5, 27}, {38, 3, 53}, {49, 5, 18}, {68, 0, 24}};
    static final int[][] BOXES = {{39, 32, 61, 48}, {62, 32, 81, 48}, {80, 16, 97, 32}, {34, 46, 43, 60}, {43, 12, 61, 24}, {62, 19, 79, 32}};
    private static final String[] WHERE = {"барак колонии № 7", "столовая колонии № 7", "швейный цех колонии № 7", "стена колонии № 7", "штаб колонии № 7", "плац колонии № 7"};
    private static final String[] MOVE = {"move.barrack", "move.canteen", "move.factory", "move.wall", "move.office", "rubble"};
    static final int BARRACK = 0;
    static final int CANTEEN = 1;
    static final int FACTORY = 2;
    static final int WALL = 3;
    static final int OFFICE = 4;
    /** Кто эту тревогу уже встретил. */
    private static final Set<UUID> MET = new HashSet<>();
    private static final Map<UUID, Integer> AWAY = new HashMap<>();
    /** Завал на лестнице: клетки подвала. */
    private static final int[][] RUBBLE = {{53, -1, 44}, {53, 0, 44}, {53, -1, 45}, {53, 0, 45}, {52, -2, 44}, {52, -1, 44}, {52, -2, 45}, {52, -1, 45}};
    private static boolean evacuated;
    private static boolean digging;
    /** Проверка: тревога и попадание без настоящей войны. */
    private static boolean drill;
    /** Проверка: война идёт, но сейчас тихо. */
    static boolean wartime;
    private static int aim = -1;

    private LifeWar() {
    }

    static void reset() {
        MET.clear();
        AWAY.clear();
        evacuated = false;
        digging = false;
        drill = false;
        wartime = false;
        aim = -1;
    }

    static void debugAlarm(boolean on, int where) {
        drill = on;
        aim = where;
    }

    static boolean war(MinecraftServer server) {
        return drill || wartime || Hours.war(server);
    }

    static boolean alarm() {
        return drill || WarService.alert(false);
    }

    static boolean under(double[] q) {
        return q[1] < -0.6 && Colony.box(q, 43, 36, 61, 45);
    }

    /** Здание разбито и ещё не отстроено. */
    static boolean broken(MinecraftServer server, int i) {
        LawData d = LawData.get(server);
        int[] b = BOXES[i];
        return d.camp == 1 && WarService.scarred(server.overworld(), d.cx + b[0], d.cz + b[1], d.cx + b[2], d.cz + b[3]);
    }

    private static int struck(MinecraftServer server) {
        for (int i = 0; i < BOXES.length; i++) {
            if (broken(server, i)) {
                return i;
            }
        }

        return -1;
    }

    // ------------------------------------------------------------------ каждый тик и каждая секунда

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 40 != 9 || !Campus.ready(server)) {
            return;
        }

        ServerLevel level = server.overworld();
        if (Colony.person(0, level) == null) {
            evacuated = false;
            return;
        }

        if (!digging) {
            clear(level);
        }

        boolean on = alarm();
        if (on || evacuated) {
            // вольные тоже спускаются
            double[][] to = {{57, 42}, {59, 40}, {60, 44}, {58, 43}, {56, 43}};
            for (int i = 0; i < 5; i++) {
                OfficerEntity o = Colony.person(i, level);
                if (o != null && !o.borrowed) {
                    if (on) {
                        o.send(BlockPos.containing(Campus.at(server, to[i][0], CampusPlan.LOW + 0.1, to[i][1])), 90.0F, 1.35, i % 2 == 0 ? Act.CROSSED : Act.COWER);
                    } else {
                        Colony.home(o);
                    }
                }
            }

            evacuated = on;
        }

        OfficerEntity cook = Colony.person(Life.ZHORA, level);
        if (!on && cook != null && !cook.borrowed && server.getTickCount() % 200 == 9) {
            // кухня разбита — варит на улице
            if (broken(server, CANTEEN)) {
                cook.send(BlockPos.containing(Campus.at(server, 63, 1.1, 31)), 90.0F, 1.0, Act.SWEEP);
            } else if (cook.act() == Act.SWEEP) {
                Colony.home(cook);
            }
        }
    }

    /** Важнее всего прочего: тревога; потом — разбор завалов. true — случай начат. */
    static boolean second(ServerPlayer p, LawData.Record r, int part, double[] q) {
        if (!alarm()) {
            MET.remove(p.getUUID());
        } else if (MET.add(p.getUUID())) {
            return Life.start(p, siren(p, part));
        }

        if (!Life.debugIdle(p) || part == Colony.P_NIGHT || q[1] < 0.0) {
            return false;
        }

        int i = struck(p.level().getServer());
        if (i >= 0 && i != WALL) {
            double du = q[0] - SPOTS[i][0];
            double dt = q[2] - SPOTS[i][2];
            if (Math.hypot(du, dt) < 8.0 && p.isCrouching()) {
                return Life.start(p, rubble(p, i));
            }

            if (part == Colony.P_WORK1 || part == Colony.P_WORK2 || part == Colony.P_FREE) {
                Colony.info(p, "Завал: подойдите и присядьте — разбирать", ChatFormatting.GOLD);
            }
        }

        return false;
    }

    /** Одиночка: подвала нет, но про неё помнят. */
    static void locked(ServerPlayer p) {
        if (!alarm()) {
            MET.remove(p.getUUID());
        } else if (!Life.controls(p) && !Life.firm(p) && MET.add(p.getUUID())) {
            Event e = new Event(p, "тревога в ШИЗО");
            e.firm = true;
            OfficerEntity k = e.lend(Life.KABAN);
            e.run(() -> {
                e.goal = "Тревога! Вы под замком";
                Colony.tell(p, "Сирена. Шаги в коридоре удаляются… Кажется, про вас забыли.");
                e.pose(Scene.ground(e.level, p), 90.0F, EscortEntity.COWER);
            }).pause(70);
            e.run(() -> {
                if (k != null) {
                    Vec3 v = Campus.at(e.server, 89.6, 1, 36.5);
                    k.snapTo(v.x, v.y, v.z, -90.0F, 0.0F);
                    k.puppet();
                }

                e.sound(SoundEvents.IRON_DOOR_OPEN, 1.0F, 0.8F);
                e.speak(k, "Живой, одиночка? Бегом вниз! Досиживать потом будешь!");
            }).pause(26);
            e.run(() -> e.fade("Бегом через плац, под сирену…")).pause(26);
            e.run(() -> {
                e.loose(Campus.at(e.server, 49.0, CampusPlan.LOW, 42.0), 0.0F);
                e.giveBack(k);
            }).pause(6).run(e::show);
            e.run(() -> below(e, Colony.period(e.server)));
            Life.start(p, e);
        }
    }

    /** Распорядок военного времени. true — обычный не нужен. */
    static boolean duty(ServerPlayer p, LawData.Record r, int part, double[] q) {
        if (!war(p.level().getServer())) {
            return false;
        }

        if (part == Colony.P_ROLL1 || part == Colony.P_ROLL2) {
            int bit = part == Colony.P_ROLL1 ? Colony.ROLL1 : Colony.ROLL2;
            if ((r.marks & bit) == 0) {
                if (under(q) && Math.abs(q[2] - CampusPlan.LOW_LINE - 0.5) < 3.0) {
                    if (Life.debugIdle(p) || !Life.firm(p)) {
                        Life.start(p, rollcall(p, bit));
                    }
                } else {
                    lead(p, q);
                }
            }

            return true;
        }

        if (part == Colony.P_NIGHT) {
            Colony.night(p, r, under(q), () -> lead(p, q));
            if (!alarm() && Plan.tonight(p, r)) {
                Plan.guide(p, r, part);
            }

            if (under(q) && p.getRandom().nextInt(45) == 0) {
                OfficerEntity o = Colony.person(Life.DED + p.getRandom().nextInt(6), p.level());
                if (o != null && !o.borrowed && !o.speaking() && o.distanceTo(p) < 16.0F) {
                    o.bubble(Lines.pick(p, "bunk"));
                }
            }

            return true;
        }

        return false;
    }

    private static void lead(ServerPlayer p, double[] q) {
        MinecraftServer server = p.level().getServer();
        boolean in = Colony.inBarrack(p) && q[1] > 0.0;
        // лестница огорожена: сначала обойти перила с востока, потом — вниз по ступеням
        boolean top = in && (q[2] >= 43.9 && q[0] >= 51.9 || Math.hypot(q[0] - 57.0, q[2] - 44.6) < 2.0);
        boolean stairs = !in && Colony.box(q, 49, 44, 56, 45) && q[1] > -6.0 && q[1] <= 0.0;
        Vec3 v = under(q) && !stairs ? Campus.at(server, 52.5, CampusPlan.LOW, 40.5)
            : top || stairs ? Campus.at(server, 48.6, CampusPlan.LOW, 44.6)
            : in ? Campus.at(server, 57.0, 1, 44.6) : Campus.at(server, 50.5, 1, 35.5);
        if (v.distanceTo(p.position()) > 2.0) {
            Guide.point(p, v.x, v.y, v.z, under(q) && !stairs ? "Черта" : top || stairs ? "Вниз по лестнице" : in ? "Лестница в подвал" : alarm() ? "Тревога! Барак, вход в подвал" : "Проверка: барак, подвал");
        }
    }

    static boolean inmate(MinecraftServer server, OfficerEntity o, int k, int part) {
        boolean on = alarm();
        if (!on && !war(server)) {
            return false;
        }

        if (on || part == Colony.P_ROLL1 || part == Colony.P_ROLL2) {
            if (o.isSleeping()) {
                o.stopSleeping();
            }

            o.hold(null);
            o.send(low(server, 46 + k * 2, CampusPlan.LOW_LINE), 0.0F, on ? 1.45 : 1.0, Act.BACK);
            return true;
        }

        if (part == Colony.P_NIGHT) {
            o.hold(null);
            int u = CampusPlan.LOW_BED[0] + 2 + k * 2;
            Colony.sleep(o, low(server, u, 36), low(server, u, 38), 180.0F);
            return true;
        }

        return false;
    }

    static boolean patrol(MinecraftServer server, OfficerEntity o, int part) {
        boolean on = alarm();
        if (!on && !war(server) || !on && part != Colony.P_ROLL1 && part != Colony.P_ROLL2 && part != Colony.P_NIGHT) {
            return false;
        }

        int beat = server.getTickCount() / 500;
        if (part == Colony.P_NIGHT && !on && beat % 6 == 4) {
            // поднимается проверить пустой барак: у стены с ложкой его лучше не дожидаться
            o.send(Colony.post(server, 50, 1, 40), 90.0F, 0.9, Act.BACK);
            if (server.getTickCount() % 500 < 20) {
                Colony.steps(server.overworld(), "Шаги на лестнице! Инспектор поднимается…");
            }

            return true;
        }

        boolean walk = part == Colony.P_NIGHT && beat % 2 == 0;
        o.send(low(server, walk ? 58 : 52, 42), 180.0F, on ? 1.4 : 0.9, Act.BACK);
        return true;
    }

    private static BlockPos low(MinecraftServer server, int u, int t) {
        return BlockPos.containing(Campus.at(server, u + 0.5, CampusPlan.LOW + 0.1, t + 0.5));
    }

    // ------------------------------------------------------------------ расчёт

    static Event rollcall(ServerPlayer p, int bit) {
        Event e = new Event(p, "расчёт");
        e.goal = "Проверка в подвале. Тревоги нет";
        OfficerEntity k = e.lend(Life.KABAN);
        boolean[] ok = {true};
        count(e, k, ok, 0);
        e.run(() -> {
            e.r.marks |= bit;
            Custody.dirty(p);
            e.letGo();
            e.goal = null;
            if (!ok[0]) {
                Colony.bad(p, e.r, "сорвал расчёт");
            }
        });
        return e;
    }

    /** «По порядку рассчитайсь!»: место в строю каждый раз новое, свой номер надо услышать. */
    private static void count(Event e, OfficerEntity k, boolean[] ok, int tries) {
        ServerPlayer p = e.p;
        int mine = 2 + p.getRandom().nextInt(6);
        List<OfficerEntity> men = new ArrayList<>();
        e.run(() -> {
            for (int i = Life.DED; i <= Life.ARKADY; i++) {
                OfficerEntity o = Colony.person(i, e.level);
                if (o != null && (!o.borrowed || e.lent.contains(o))) {
                    e.lend(i);
                    o.hold(null);
                    men.add(o);
                }
            }

            Collections.shuffle(men, new java.util.Random(p.getRandom().nextLong()));
            for (int i = 0, n = 1; i < men.size(); i++, n++) {
                n += n == mine ? 1 : 0;
                e.go(men.get(i), 44 + n * 2, CampusPlan.LOW, CampusPlan.LOW_LINE, Direction.SOUTH, 1.3, Act.BACK);
            }

            if (k != null) {
                k.hold(Items.WRITABLE_BOOK);
                e.go(k, 52, CampusPlan.LOW, 42, Direction.NORTH, 1.3, Act.BACK);
            }

            e.pose(Campus.at(e.server, 44.5 + mine * 2, CampusPlan.LOW, CampusPlan.LOW_LINE + 0.5), 0.0F, EscortEntity.LINE);
        });
        e.then("строятся", 90, null, () -> e.age > 24 && men.stream().allMatch(OfficerEntity::there));
        e.say(() -> k, "count.start", 34);
        e.run(() -> {
            for (int n = 1; n < mine; n++) {
                shout(e, men, n, mine);
            }

            // кто стоит перед вами и что он крикнул: гадать не надо, надо слушать
            String left = mine - 2 < men.size() ? men.get(mine - 2).title() : "сосед слева";

            List<Integer> say = new ArrayList<>();
            for (int n = 1; n <= 7; n++) {
                if (n != mine) {
                    say.add(n);
                }
            }

            Collections.shuffle(say, new java.util.Random(p.getRandom().nextLong()));
            int at = p.getRandom().nextInt(3);
            e.ask(() -> k, 240, 3, () -> List.of("…Следующий! Громче!", "Последним крикнул " + left + ": «" + NUMBER[mine - 1] + "!»", "Вы стоите сразу за ним, ваш номер — следующий."), () -> {
                List<Event.Option> l = new ArrayList<>();
                for (int i = 0; i < 3; i++) {
                    int n = i == at ? mine : say.get(i);
                    l.add(Event.opt("«" + NUMBER[n] + "!»", "", () -> {
                        e.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F, 0.8F + n * 0.12F);
                        if (n == mine) {
                            for (int q = mine + 1; q <= 7; q++) {
                                shout(e, men, q, mine);
                            }

                            e.say(() -> k, "count.end", 30);
                        } else {
                            again(e, k, ok, tries, men, "count.wrong", NUMBER[n]);
                        }
                    }));
                }

                l.add(Event.opt("(Молчать)", "Вас спросят ещё раз. Злее.", () -> again(e, k, ok, tries, men, "count.silent", NUMBER[mine])));
                return l;
            });
        });
    }

    static final String[] NUMBER = {"", "Первый", "Второй", "Третий", "Четвёртый", "Пятый", "Шестой", "Седьмой"};

    private static void again(Event e, OfficerEntity k, boolean[] ok, int tries, List<OfficerEntity> men, String key, String said) {
        e.say(() -> k, key, 32, "n", said);
        e.run(() -> {
            if (!men.isEmpty()) {
                e.mutter(men.get(e.p.getRandom().nextInt(men.size())), "count.groan");
            }

            Life.rep(e.p, e.r, -2);
        }).pause(24);
        if (tries >= 2) {
            e.run(() -> {
                ok[0] = false;
                e.speak(k, "Всё. Ваш номер впишу сам. И взыскание — тоже.");
            }).pause(20);
        } else {
            count(e, k, ok, tries + 1);
        }
    }

    private static void shout(Event e, List<OfficerEntity> men, int n, int mine) {
        int i = n < mine ? n - 1 : n - 2;
        if (i >= men.size()) {
            return;
        }

        e.run(() -> {
            OfficerEntity o = men.get(i);
            o.bubble(e.line("count." + n));
            o.act(Act.ATTENTION);
            e.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.5F, 0.8F + n * 0.12F);
        }).pause(15);
    }

    // ------------------------------------------------------------------ тревога

    static Event siren(ServerPlayer p, int part) {
        Event e = new Event(p, "тревога");
        e.firm = true;
        OfficerEntity k = e.lend(Life.KABAN);
        int[] late = {0};
        boolean[] in = {false};
        e.run(() -> {
            e.goal = "Тревога! В подвал барака";
            e.speak(k, e.line(part == Colony.P_NIGHT ? "siren.night" : "siren"));
            e.go(k, 52, CampusPlan.LOW, 42, Direction.NORTH, 1.5, Act.BACK);
            LifeDay.title(p, "ВОЗДУШНАЯ ТРЕВОГА", ChatFormatting.RED, "Лестница в подвал — в бараке, у задней стены");
            if (p.isSleeping()) {
                p.stopSleepInBed(true, true);
            }

            LifeFight.alarm(e);
            // отбой не дадут, пока отряд бежит по лестнице
            WarService.hold(e.level, false, 1300L);
            for (int i = Life.DED; i <= Life.ARKADY; i++) {
                OfficerEntity o = Colony.person(i, e.level);
                if (o != null && !o.borrowed && o.distanceTo(p) < 14.0F && p.getRandom().nextBoolean()) {
                    o.bubble(e.line("siren"));
                }
            }
        });
        e.then("вниз", 1000, null, () -> {
            double[] q = Colony.local(p);
            in[0] = under(q);
            if (e.total % 20 == 0 && !in[0]) {
                lead(p, q);
                if (++late[0] == 18 || late[0] == 34) {
                    e.speak(k, e.line("late"));
                    e.sound(SoundEvents.NOTE_BLOCK_BIT.value(), 1.0F, 1.6F);
                }
            }

            return in[0] || !alarm();
        });
        e.run(() -> {
            if (!in[0] && !alarm()) {
                // тревогу сняли раньше, чем вы добежали: наказывать не за что
                e.goal = null;
                e.speak(k, e.line("clear.early"));
                LifeDay.title(p, "ОТБОЙ ТРЕВОГИ", ChatFormatting.GREEN, "Все по местам");
                return;
            }

            if (!in[0]) {
                // не дошёл: за шиворот и вниз
                e.run(() -> e.fade("Кабан тащит вас за шиворот по лестнице…")).pause(26);
                e.run(() -> e.loose(Campus.at(e.server, 49.0, CampusPlan.LOW, 42.0), 0.0F)).pause(6).run(e::show);
                e.run(() -> Colony.bad(p, e.r, "не спустился в укрытие"));
            }

            e.run(() -> below(e, part));
        });
        return e;
    }

    /** Внизу: расчёт, ожидание, возможно — прилёт, потом отбой. */
    private static void below(Event e, int part) {
        OfficerEntity k = e.lend(Life.KABAN);
        boolean[] ok = {true};
        WarService.hold(e.level, false, 1500L);
        count(e, k, ok, 0);
        int[] w = new int[8];
        w[HIT] = -1;
        w[TARGET] = -1;
        e.run(() -> {
            e.letGo();
            e.goal = "В подвале, до отбоя";
            // посчитались — и сидим: тревога настоящая, наверху гудит
            WarService.hold(e.level, false, 700L + e.p.getRandom().nextInt(900));
            sitDown(e);
        });
        waiting(e, k, w);
    }

    private static final int T = 0;
    /** Во что попали (−1 — ни во что). */
    private static final int HIT = 1;
    /** Во что летит (−1 — пока ни во что). */
    private static final int TARGET = 2;
    private static final int DUE = 3;
    private static final int OUT = 4;
    private static final int CHAT = 5;
    private static final int TRIED = 6;

    private static void sitDown(Event e) {
        int n = 0;
        for (int i = Life.DED; i <= Life.ARKADY; i++) {
            OfficerEntity o = e.lend(i);
            if (o != null) {
                boolean west = n < 3;
                int t = west ? 39 + n * 2 : 38 + (n - 3) * 2;
                o.settle(low(e.server, west ? 44 : 60, t), Campus.at(e.server, west ? 43.62 : 61.38, CampusPlan.LOW, t + 0.5), west ? -90.0F : 90.0F, Act.SIT, 1.0);
                n++;
            }
        }
    }

    private static List<OfficerEntity> men(Event e) {
        List<OfficerEntity> l = new ArrayList<>();
        for (int i = Life.DED; i <= Life.ARKADY; i++) {
            OfficerEntity o = Colony.person(i, e.level);
            if (o != null && e.lent.contains(o)) {
                l.add(o);
            }
        }

        return l;
    }

    private static OfficerEntity one(Event e) {
        List<OfficerEntity> l = men(e);
        return l.isEmpty() ? null : l.get(e.p.getRandom().nextInt(l.size()));
    }

    private static void waiting(Event e, OfficerEntity k, int[] w) {
        ServerPlayer p = e.p;
        e.then("ждут", 20 * 60 * 14, null, () -> {
            w[T]++;
            double[] q = Colony.local(p);
            if (!under(q)) {
                if (++w[OUT] == 60) {
                    e.speak(k, e.line("late"));
                    LifeDay.title(p, "НАЗАД В ПОДВАЛ", ChatFormatting.RED, "Тревога не кончилась");
                } else if (w[OUT] > 260) {
                    w[OUT] = 0;
                    e.run(() -> e.fade("Вас затаскивают обратно…")).pause(20);
                    e.run(() -> e.loose(Campus.at(e.server, 49.0, CampusPlan.LOW, 42.0), 0.0F)).pause(4).run(e::show);
                    e.run(() -> Colony.bad(p, e.r, "вышел из укрытия"));
                    waiting(e, k, w);
                    return true;
                }
            } else {
                w[OUT] = Math.max(0, w[OUT] - 2);
            }

            if (w[TARGET] < 0 && w[TRIED] == 0 && w[T] >= 160) {
                w[TRIED] = 1;
                if (struck(e.server) < 0 && (aim >= 0 || p.getRandom().nextInt(100) < 24)) {
                    int i = aim >= 0 ? aim : p.getRandom().nextInt(SPOTS.length);
                    Vec3 v = Campus.at(e.server, SPOTS[i][0], SPOTS[i][1], SPOTS[i][2]);
                    w[TARGET] = i;
                    w[DUE] = w[T] + WarService.colony(e.level, (int)Math.floor(v.x), (int)Math.floor(v.y), (int)Math.floor(v.z), WHERE[i], aim >= 0) + 160;
                    e.mutter(one(e), "wait");
                    Colony.info(p, "Гул нарастает…", ChatFormatting.GOLD);
                }
            }

            if (w[TARGET] >= 0 && w[HIT] < 0) {
                if (broken(e.server, w[TARGET])) {
                    w[HIT] = w[TARGET];
                    hit(e, k, w[HIT]);
                    waiting(e, k, w);
                    return true;
                }

                if (w[T] > w[DUE]) {
                    w[TARGET] = -1;
                    OfficerEntity o = one(e);
                    if (o != null) {
                        o.bubble(new String[]{"Сбили! Прямо над нами сбили!", "Хлопнуло высоко. Наши сработали!", "Мимо… Пронесло, братцы."}[p.getRandom().nextInt(3)]);
                    }
                }
            }

            if (drill && w[HIT] >= 0) {
                // проверка: попали — отбой
                drill = false;
            }

            if (!alarm() && w[T] > 120 && (w[TARGET] < 0 || w[HIT] >= 0)) {
                clearSky(e, k, w[HIT]);
                return true;
            }

            if (w[T] % 330 == 70 && alarm() && w[TARGET] < 0) {
                boom(e);
            } else if (w[T] % 150 == 90) {
                OfficerEntity o = p.getRandom().nextInt(3) == 0 ? Colony.person(Life.DED, e.level) : one(e);
                if (o != null && !o.speaking()) {
                    e.mutter(o, o == Colony.person(Life.DED, e.level) ? "stories" : "wait");
                }
            }

            if (w[CHAT] == 0 && w[T] > 420 && under(q)) {
                w[CHAT] = 1;
                nerves(e);
                waiting(e, k, w);
                return true;
            }

            return false;
        });
    }

    /** Далёкий взрыв: пыль с потолка, все пригнулись. */
    private static void boom(Event e) {
        e.sound(SoundEvents.GENERIC_EXPLODE.value(), 0.7F, 0.5F);
        dust(e, 12);
        List<OfficerEntity> l = men(e);
        for (OfficerEntity o : l) {
            if (o.settled()) {
                o.act(Act.COWER);
            }
        }

        e.mutter(one(e), "boom");
        int[] t = {0};
        e.also(() -> {
            if (++t[0] < 50) {
                return false;
            }

            for (OfficerEntity o : l) {
                if (o.act() == Act.COWER) {
                    o.act(Act.SIT);
                }
            }

            return true;
        });
    }

    private static void dust(Event e, int n) {
        for (int i = 0; i < n; i++) {
            Vec3 v = Campus.at(e.server, 44.0 + e.p.getRandom().nextDouble() * 17.0, -1.1, 37.0 + e.p.getRandom().nextDouble() * 6.0);
            e.level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.STONE_BRICKS.defaultBlockState()), v.x, v.y, v.z, 4, 0.4, 0.0, 0.4, 0.0);
        }
    }

    /** Толика трясёт: поговорить или нет. */
    private static void nerves(Event e) {
        OfficerEntity t = Colony.person(Life.TOLIK, e.level);
        if (t == null || !e.lent.contains(t)) {
            return;
        }

        e.come(() -> t, 2.2, 1.0, 120);
        e.ask(() -> t, 200, 2, () -> List.of(new String[]{"Мы тут все умрём, да? Скажи честно!", "У меня руки трясутся. У тебя тоже?", "А если завалит? А если насовсем?"}[e.p.getRandom().nextInt(3)]), () -> List.of(Event.opt("«Дыши. Я рядом»", "Иногда этого хватает.", () -> {
            Life.rep(e.p, e.r, 6);
            t.bubble(new String[]{"Спасибо… Дышу. Вдох. Выдох. Кекс.", "Ладно. Рядом — это хорошо.", "Ты нормальный. Я запомню."}[e.p.getRandom().nextInt(3)]);
        }), Event.opt("Рассказать анекдот", "«Приходит как-то ракета в банк…»", () -> {
            boolean good = e.p.getRandom().nextInt(100) < 60;
            Life.rep(e.p, e.r, good ? 5 : -1);
            for (OfficerEntity o : men(e)) {
                if (e.p.getRandom().nextBoolean()) {
                    e.mutter(o, good ? "roll.laugh" : "count.groan");
                }
            }
        }), Event.opt("Промолчать", "Все боятся.", () -> {
        })));
        e.pause(20);
    }

    // ------------------------------------------------------------------ прилетело

    private static void hit(Event e, OfficerEntity k, int i) {
        ServerPlayer p = e.p;
        e.run(() -> {
            e.goal = "Прилёт! Голову вниз";
            Menu(p);
            e.pose(Scene.ground(e.level, p), p.getYRot(), EscortEntity.COWER);
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 130, 0, false, false));
            e.sound(SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.6F);
            e.sound(SoundEvents.GLASS_BREAK, 1.0F, 0.6F);
            dust(e, 50);
            for (OfficerEntity o : men(e)) {
                if (o.settled()) {
                    o.act(Act.COWER);
                } else {
                    o.act(Act.PRONE);
                }
            }

            Grab.act(k, Act.COWER);
            LifeDay.title(p, "ПРИЛЁТ", ChatFormatting.DARK_RED, "По самой колонии");
        }).pause(34);
        e.run(() -> e.mutter(one(e), "hit")).pause(30);
        e.say(() -> k, "hit." + i, 34);
        e.run(() -> {
            for (OfficerEntity o : men(e)) {
                o.act(o.settled() ? Act.SIT : Act.STAND);
            }

            Grab.act(k, Act.STAND);
            e.letGo();
            e.goal = "В подвале, до отбоя";
        });
        if (i == BARRACK) {
            digOut(e, k);
        }

        if (i == BARRACK || p.getRandom().nextInt(100) < 45) {
            wounded(e);
        }
    }

    private static void Menu(ServerPlayer p) {
        com.mavmavcat.domkredit.entity.Menu.close(p);
    }

    static void clear(ServerLevel level) {
        for (int[] c : RUBBLE) {
            BlockPos q = BlockPos.containing(Campus.at(level.getServer(), c[0] + 0.5, c[1] + 0.1, c[2] + 0.5));
            if (junk(level.getBlockState(q).getBlock())) {
                level.setBlock(q, Blocks.CAVE_AIR.defaultBlockState(), 2);
            }
        }
    }

    private static boolean junk(Block b) {
        return b == Blocks.COBBLED_DEEPSLATE || b == Blocks.TUFF || b == Blocks.COBBLESTONE;
    }

    /** Лестницу завалило: разбирают все вместе. */
    private static void digOut(Event e, OfficerEntity k) {
        ServerPlayer p = e.p;
        List<BlockPos> left = new ArrayList<>();
        int[] taps = {0};
        e.run(() -> {
            digging = true;
            Block[] kinds = {Blocks.COBBLED_DEEPSLATE, Blocks.TUFF, Blocks.COBBLESTONE};
            for (int[] c : RUBBLE) {
                BlockPos q = BlockPos.containing(Campus.at(e.server, c[0] + 0.5, c[1] + 0.1, c[2] + 0.5));
                e.level.setBlock(q, kinds[p.getRandom().nextInt(3)].defaultBlockState(), 2);
                left.add(0, q);
            }

            e.sound(SoundEvents.GRAVEL_BREAK, 1.6F, 0.5F);
            e.speak(k, e.line("blocked"));
            int n = 0;
            for (OfficerEntity o : men(e)) {
                if (n < 2) {
                    o.hold(Items.IRON_SHOVEL);
                    e.go(o, 49, CampusPlan.LOW, 44 + n, Direction.EAST, 1.2, Act.DIG);
                } else if (n < 5) {
                    o.hold(null);
                    e.go(o, 48 - (n - 2) * 2, CampusPlan.LOW, 43, Direction.WEST, 1.2, Act.CARRY);
                }

                n++;
            }

            e.onTap = q -> {
                if (!left.contains(q)) {
                    return false;
                }

                p.swing(InteractionHand.MAIN_HAND, true);
                e.level.levelEvent(2001, q, Block.getId(e.level.getBlockState(q)));
                if (++taps[0] % 3 == 0) {
                    remove(e, left, q);
                }

                return true;
            };
        });
        e.then("копают", 1500, null, () -> {
            e.goal = "Разберите завал на лестнице: осталось " + left.size();
            if (e.total % 20 == 0 && !left.isEmpty()) {
                BlockPos q = left.get(0);
                Guide.point(p, q.getX() + 0.5, q.getY(), q.getZ() + 0.5, "Завал: нажимайте");
            }

            if (e.total % 110 == 60 && !left.isEmpty()) {
                e.mutter(one(e), "dig");
                remove(e, left, left.get(0));
            }

            return left.isEmpty();
        });
        e.run(() -> {
            e.onTap = null;
            digging = false;
            clear(e.level);
            e.mutter(one(e), "dig.done");
            Life.rep(p, e.r, taps[0] > 8 ? 8 : 2);
            if (taps[0] > 8) {
                Colony.less(p, e.r, 30);
                Colony.info(p, "За лопату — срок −30 минут", ChatFormatting.GREEN);
            }

            e.goal = "В подвале, до отбоя";
            sitDown(e);
        }).pause(30);
    }

    private static void remove(Event e, List<BlockPos> left, BlockPos q) {
        if (left.remove(q)) {
            e.level.setBlock(q, Blocks.CAVE_AIR.defaultBlockState(), 2);
            e.level.playSound(null, q, SoundEvents.STONE_BREAK, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 0.8F);
        }
    }

    private static void wounded(Event e) {
        ServerPlayer p = e.p;
        OfficerEntity[] o = new OfficerEntity[1];
        int[] held = {0};
        e.run(() -> {
            o[0] = one(e);
            if (o[0] == null) {
                return;
            }

            o[0].rise();
            o[0].puppet();
            o[0].act(Act.LIE);
            e.speak(k(e), e.line("wounded").replace("Лёхе", Life.dative(o[0])));
            e.goal = "Раненый: подойдите и присядьте рядом";
        });
        e.then("раненый", 700, null, () -> {
            if (o[0] == null) {
                return true;
            }

            if (e.total % 20 == 0) {
                Guide.point(p, o[0].getX(), o[0].getY(), o[0].getZ(), "Раненый");
            }

            if (o[0].distanceTo(p) < 2.8F && p.isCrouching()) {
                if (++held[0] % 14 == 0) {
                    Colony.info(p, "Перевязка " + "▮".repeat(held[0] / 14) + "▯".repeat(Math.max(0, 5 - held[0] / 14)), ChatFormatting.AQUA);
                    e.sound(SoundEvents.WOOL_PLACE, 0.8F, 1.2F);
                }
            }

            return held[0] >= 70;
        });
        e.run(() -> {
            if (o[0] == null) {
                return;
            }

            o[0].act(Act.COWER);
            if (held[0] >= 70) {
                o[0].bubble(e.line("wounded.ok"));
                Life.rep(p, e.r, 10);
                Colony.less(p, e.r, 40);
                Colony.info(p, "Помогли раненому: срок −40 минут", ChatFormatting.GREEN);
            } else {
                OfficerEntity z = Colony.person(Life.ZOYA, e.level);
                if (z != null) {
                    z.bubble("Пустите! Дайте бинт! Сама, всё сама…");
                }
            }

            o[0].free();
            e.goal = "В подвале, до отбоя";
        }).pause(24);
    }

    private static OfficerEntity k(Event e) {
        return Colony.person(Life.KABAN, e.level);
    }

    // ------------------------------------------------------------------ отбой и что дальше

    private static void clearSky(Event e, OfficerEntity k, int hit) {
        ServerPlayer p = e.p;
        e.run(() -> LifeDay.title(p, "ОТБОЙ ТРЕВОГИ", ChatFormatting.GREEN, hit >= 0 ? "Попали: " + WHERE[hit].replace(" колонии № 7", "") : "По колонии не попали"));
        e.say(() -> k, "clear", 40);
        if (hit >= 0) {
            boolean[] ok = {true};
            e.say(() -> k, "after", 20);
            count(e, k, ok, 1);
            e.say(() -> k, "after.ok", 40);
        }

        e.run(() -> {
            e.letGo();
            e.goal = hit < 0 ? null : "Наверх";
            if (hit < 0) {
                p.level().playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.4F);
                Colony.less(p, e.r, 15);
                if (e.r.shizo > 0L) {
                    back(e);
                }

                return;
            }

            if (hit == BARRACK && !drill && p.getRandom().nextInt(100) < 65 || aim == BARRACK) {
                e.say(() -> k, "move.out", 50);
                e.run(() -> Custody.start(p, moveOut(p)));
                return;
            }

            if (hit == FACTORY) {
                fire(e, k);
            } else if (hit == WALL) {
                breach(e, k);
            } else if (hit == OFFICE) {
                warden(e, k);
            }

            e.say(() -> k, MOVE[hit], 50);
            e.run(() -> {
                e.goal = null;
                Colony.tell(p, "Бригада отстроит всё, как было. Разбирать завал можно и вам: подойдите к воронке и присядьте — за каждый заход минус полчаса срока.");
                if (e.r.shizo > 0L) {
                    back(e);
                }
            });
        });
    }

    /** Досиживать в одиночку. */
    private static void back(Event e) {
        e.run(() -> e.fade("Обратно в одиночку. Служба…")).pause(24);
        e.run(() -> {
            Colony.toBed(e.p);
            e.goal = null;
        }).pause(6).run(e::show);
    }

    /** Горит цех: вода — в баке барака. */
    private static void fire(Event e, OfficerEntity k) {
        ServerPlayer p = e.p;
        int[] s = {0, 0};
        Vec3 tank = Campus.at(e.server, 43.5, 1, 45.0);
        Vec3 door = Campus.at(e.server, 81.5, 1, 24.5);
        e.run(() -> {
            e.speak(k, e.line("fire"));
            int n = 0;
            for (OfficerEntity o : men(e)) {
                o.hold(Items.WATER_BUCKET);
                e.go(o, 79 - n * 3, 24 + n % 2, Direction.EAST, 1.4, Act.CARRY);
                n++;
            }
        });
        e.then("пожар", 1700, null, () -> {
            e.goal = s[0] == 0 ? "Пожар! Ведро воды — бак в бараке (" + s[1] + "/2)" : "Несите воду к цеху (" + s[1] + "/2)";
            Vec3 to = s[0] == 0 ? tank : door;
            if (e.total % 20 == 0) {
                Guide.point(p, to.x, to.y, to.z, s[0] == 0 ? "Бак с водой" : "Пожар");
            }

            if (e.total % 5 == 0) {
                Vec3 v = Campus.at(e.server, 82.5 + p.getRandom().nextDouble() * 5.0, 1.5 + p.getRandom().nextDouble() * 3.0, 22.0 + p.getRandom().nextDouble() * 6.0);
                e.level.sendParticles(ParticleTypes.FLAME, v.x, v.y, v.z, 6, 0.4, 0.4, 0.4, 0.02);
                e.level.sendParticles(ParticleTypes.LARGE_SMOKE, v.x, v.y + 1.0, v.z, 4, 0.4, 0.4, 0.4, 0.02);
            }

            if (to.distanceTo(p.position()) < 2.8) {
                e.sound(s[0] == 0 ? SoundEvents.BUCKET_FILL : SoundEvents.BUCKET_EMPTY, 1.0F, 1.0F);
                if (s[0] == 1) {
                    s[1]++;
                    e.sound(SoundEvents.FIRE_EXTINGUISH, 0.8F, 1.0F);
                    p.swing(InteractionHand.MAIN_HAND, true);
                }

                s[0] = 1 - s[0];
            }

            return s[1] >= 2;
        });
        e.run(() -> {
            if (s[1] > 0) {
                e.speak(k, e.line("fire.ok"));
                Life.rep(p, e.r, 8);
                Colony.less(p, e.r, 40 * s[1]);
                Colony.info(p, "Срок −" + 40 * s[1] + " минут за пожар", ChatFormatting.GREEN);
            }
        }).pause(40);
    }

    /** Стены нет: дым, никто не смотрит. */
    private static void breach(Event e, OfficerEntity k) {
        ServerPlayer p = e.p;
        OfficerEntity g = Colony.person(Life.GREY, e.level);
        boolean[] run = {false};
        e.come(() -> g, 2.4, 1.4, 200);
        e.ask(() -> g, 220, 1, () -> List.of(e.line("flee")), () -> List.of(Event.opt("Бежать", "Пролом — за библиотекой, у западной стены. Погоня будет.", () -> run[0] = true), Event.opt("Остаться", "За это спасибо скажут не только вслух.", () -> {
            e.say(() -> g, "flee.stay", 40);
            e.run(() -> Colony.good(p, e.r, "не воспользовался проломом"));
            e.run(() -> Colony.less(p, e.r, 120));
        }), Event.opt("Крикнуть охране", "Серый этого не забудет.", () -> {
            e.r.snitch++;
            Life.rep(p, e.r, -15);
            e.run(() -> Colony.less(p, e.r, 180));
        })));
        e.run(() -> {
            if (!run[0]) {
                return;
            }

            e.goal = "К пролому в западной стене!";
            Breakout.open(p);
            e.then("к пролому", 900, null, () -> {
                double[] q = Colony.local(p);
                if (e.total % 20 == 0) {
                    Vec3 v = Campus.at(e.server, q[0] < 45.0 ? 36.0 : 42.0, 1, 52.5);
                    Guide.point(p, v.x, v.y, v.z, "Пролом");
                    e.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, v.x, v.y + 1.0, v.z, 12, 2.0, 1.0, 2.0, 0.01);
                }

                return q[0] < 36.6;
            });
            e.run(() -> {
                Breakout.close(p);
                if (Colony.local(p)[0] < 38.0) {
                    Breakout.out(p, "побег через пролом в стене", true);
                } else {
                    e.goal = null;
                    Colony.tell(p, "Пролом оцепили. Окно закрылось — до следующего раза.");
                }
            });
        });
    }

    /** Штаб: Суров под обломками. */
    private static void warden(Event e, OfficerEntity k) {
        ServerPlayer p = e.p;
        OfficerEntity[] w = new OfficerEntity[1];
        int[] held = {0};
        e.run(() -> {
            w[0] = e.lend(Life.WARDEN);
            if (w[0] != null) {
                Vec3 v = Campus.at(e.server, 48.5, 1, 25.2);
                w[0].snapTo(v.x, v.y, v.z, 90.0F, 0.0F);
                w[0].puppet();
                w[0].act(Act.LIE);
            }

            e.goal = "Суров ранен! К штабу, присядьте рядом";
        });
        e.then("Суров", 1100, null, () -> {
            if (w[0] == null) {
                return true;
            }

            if (e.total % 20 == 0) {
                Colony.guide(p, 48.5, 25.2, "Начальник ранен");
            }

            if (w[0].distanceTo(p) < 2.8F && p.isCrouching() && ++held[0] % 14 == 0) {
                Colony.info(p, "Перевязка " + "▮".repeat(held[0] / 14) + "▯".repeat(Math.max(0, 5 - held[0] / 14)), ChatFormatting.AQUA);
            }

            return held[0] >= 70;
        });
        e.run(() -> {
            if (w[0] != null && held[0] >= 70) {
                w[0].act(Act.COWER);
                e.speak(w[0], new String[]{"Ты?.. Ну, спасибо. Не ожидал. Два часа долой — и это не за красивые глаза.", "Жив, кажется. Запишу: «проявил себя». И минус два часа. Рука-то пишет.", "Подполковник Суров долги помнит. Минус два часа, и руку жму. Левую."}[p.getRandom().nextInt(3)]);
                Colony.less(p, e.r, 120);
                e.run(() -> Colony.good(p, e.r, "спас начальника"));
            }
        }).pause(50);
    }

    /** Разбор завала: прыжок или присед — обломок. */
    private static Event rubble(ServerPlayer p, int i) {
        Event e = new Event(p, "завал");
        int[] n = {0};
        boolean[] was = {true};
        e.run(() -> {
            OfficerEntity o = e.lend(Life.PETROVICH);
            if (o != null) {
                e.speak(o, e.line("rubble"));
            }

            e.pose(Scene.ground(e.level, p), p.getYRot(), EscortEntity.WORK);
        });
        e.then("завал", 700, null, () -> {
            e.goal = "Разбор завала: прыжок — обломок (" + n[0] + "/10)";
            boolean now = e.jump() || p.swinging && p.swingTime <= 1;
            if (now && !was[0]) {
                n[0]++;
                e.sound(SoundEvents.STONE_BREAK, 0.8F, 0.8F + n[0] * 0.03F);
                e.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE_BRICKS.defaultBlockState()), p.getX(), p.getY() + 0.8, p.getZ(), 10, 0.4, 0.2, 0.4, 0.05);
            }

            was[0] = now;
            return n[0] >= 10 || e.crouch() && e.age > 30;
        });
        e.run(() -> {
            e.letGo();
            e.goal = null;
            if (n[0] >= 10) {
                Colony.less(p, e.r, 30);
                Life.rep(p, e.r, 2);
                Colony.info(p, "Срок −30 минут", ChatFormatting.GREEN);
                e.mutter(Colony.person(Life.PETROVICH, e.level), "help");
            }
        }).pause(20);
        return e;
    }

    // ------------------------------------------------------------------ этап в город и обратно

    private static Scene moveOut(ServerPlayer p) {
        Scene s = new Scene(p, "этап");
        LawData.Record r = Custody.rec(p);
        s.run(() -> {
            Custody.bar(p, "Этап в город · пока чинят барак", 1.0F, BossEvent.BossBarColor.YELLOW);
            Vec3 at = Scene.ground(s.level, p);
            if (Colony.local(p)[1] < 0.0) {
                at = Campus.at(s.server, 50.5, 1, 33.0);
            }

            s.hold(at, 0.0F, EscortEntity.STAND);
            s.front = s.actor(OfficerEntity.CONVOY, 0, "Конвоир Бойко", at.add(1.6, 0.0, -1.0), 90.0F);
            s.rear = s.actor(OfficerEntity.CONVOY, 9, "Конвоир Лысенко", at.add(-1.6, 0.0, -1.0), -90.0F);
        }).pause(8);
        Grab.player(s, () -> s.rear, () -> s.front, true, "На этап — только в наручниках. Порядок.", null);
        s.walk(() -> List.of(Campus.at(s.server, 60.5, 1, 33.0), Campus.at(s.server, 67.5, 1, 21.0), Campus.at(s.server, 67.5, 1, 18.5), Campus.at(s.server, 67.5, 1, 15.0), Campus.at(s.server, 67.5, 1, 12.5), Campus.at(s.server, 67.5, 1, 9.5)), 0.24);
        s.run(() -> {
            s.car = com.mavmavcat.domkredit.ModEntities.PATROL_CAR.create(s.level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            if (s.car != null) {
                s.car.ttl = 2400;
                s.car.park(Campus.at(s.server, 67.5, 1, 6.2), -90.0F);
                s.level.addFreshEntity(s.car);
            }
        }).pause(4);
        s.walk(() -> s.car == null ? List.of() : List.of(s.car.beside(false, -0.6)), 0.2);
        s.run(() -> {
            if (s.car != null) {
                Custody.board(s);
                s.run(() -> s.car.drive(List.of(Campus.at(s.server, 67.5, 1, 6.2), Campus.at(s.server, 97.0, 1, 6.2)), 0.7, false));
                s.then("уезжают", 70, null, () -> s.car == null || s.car.left() < 4.0);
            }

            s.run(() -> s.fade("Этап. Ночь, колёса, чужой плащ на плечах…")).pause(50);
            s.run(() -> {
                s.end();
                r.moved = true;
                AWAY.put(s.who, 80);
                LawService.toCell(s.p);
                Custody.dirty(s.p);
                s.show();
                Colony.tell(s.p, "Пока колонию чинят, вы в изоляторе участка. Срок идёт. Скоро повезут обратно.");
            });
        });
        return s;
    }

    /** Колония в ремонте: сидит в участке. true — обычная жизнь колонии пока не для него. */
    static boolean away(ServerPlayer p, LawData.Record r) {
        if (!r.moved) {
            return false;
        }

        int left = AWAY.merge(p.getUUID(), 80, (a, b) -> a - 1);
        if (r.termLeft <= 0L) {
            r.moved = false;
            r.termLeft = 0L;
            return false;
        }

        LawService.keepIn(p);
        Custody.bar(p, "Изолятор · колонию чинят, этап обратно через " + Math.max(0, left) + " с · до свободы " + Crime.left(r.termLeft), 1.0F - Math.max(0, left) / 80.0F, BossEvent.BossBarColor.YELLOW);
        if (left <= 0 && !alarm()) {
            Custody.start(p, moveBack(p, r));
        }

        return true;
    }

    private static Scene moveBack(ServerPlayer p, LawData.Record r) {
        Scene s = new Scene(p, "этап обратно");
        s.run(() -> {
            Custody.bar(p, "Этап обратно · колонию отстроили", 1.0F, BossEvent.BossBarColor.YELLOW);
            s.hold(Scene.ground(s.level, p), p.getYRot(), EscortEntity.CUFFED);
            s.sound(SoundEvents.CHAIN_PLACE, 1.0F, 1.6F);
            s.fade("Этап обратно…");
        }).pause(40);
        s.run(() -> {
            LawData d = LawData.get(s.server);
            WarService.settle(s.level, d.cx, d.cz, d.cx + CampusPlan.W, d.cz + CampusPlan.D);
            r.moved = false;
            AWAY.remove(s.who);
            Custody.dirty(s.p);
            s.front = s.actor(OfficerEntity.CONVOY, 0, "Конвоир Бойко", Campus.at(s.server, 96, 1, 6.2), 90.0F);
            s.rear = s.actor(OfficerEntity.CONVOY, 9, "Конвоир Лысенко", Campus.at(s.server, 96, 1, 6.2), 90.0F);
            List<Vec3> way = new ArrayList<>();
            for (int x = 96; x >= 71; x -= 5) {
                way.add(Campus.at(s.server, x, 1, 6.2));
            }

            Custody.jump(s, way, 0.5);
        }).pause(16).run(s::show);
        s.then("въезжают", 200, null, () -> s.car == null || s.car.arrived());
        Custody.alight(s);
        s.run(() -> {
            Colony.staff(s.level, s.server);
            s.speak(s.front, Lines.pick(s.p, "move.back"));
        });
        s.walk(() -> List.of(Campus.at(s.server, 67.5, 1, 10.0), Campus.at(s.server, 67.5, 1, 12.5), Campus.at(s.server, 67.5, 1, 15.0), Campus.at(s.server, 67.5, 1, 18.5), Campus.at(s.server, 67.5, 1, 21.0)), 0.2);
        s.run(() -> {
            s.sound(SoundEvents.CHAIN_BREAK, 1.0F, 1.5F);
            s.loose(Campus.at(s.server, 67.5, 1, 21.0));
            Scene.title(s.p, Component.literal("СНОВА ДОМА").withStyle(ChatFormatting.GOLD), Component.literal("Колонию отстроили"), 40);
        });
        return s;
    }
}

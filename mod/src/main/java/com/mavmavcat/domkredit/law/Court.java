package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.diia.Fines;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.grid.Plot;
import com.mavmavcat.domkredit.road.RoadNet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

/** Суд: конвой, заседание с судьёй, прокурором и адвокатом, приговор. */
public final class Court {
    private static final Map<UUID, Trial> TRIALS = new HashMap<>();
    private static final double[][] INTO = {
        {17.5, 1, 9.6}, {17.5, 1, 12.5}, {17.5, 1, 15.5}, {17.5, 1, 19.5}, {17.5, 1, 25.6}, {20.5, 1, 25.9}, {20.5, 1, 28.6}, {21.4, 1, 29.2}
    };
    private static final double[][] AWAY = {{20.5, 1, 28.6}, {20.5, 1, 25.9}, {17.5, 1, 25.6}, {17.5, 1, 19.5}, {17.5, 1, 12.5}, {17.5, 1, 9.6}};
    private static final String[] WITNESS = {"Я всё видел! Ну, почти всё. Очки запотели.", "Это он! Я эту куртку из тысячи узнаю.", "Шум стоял такой, что у меня сервиз треснул!"};

    static final class Trial {
        OfficerEntity judge;
        OfficerEntity secretary;
        OfficerEntity accuser;
        OfficerEntity lawyer;
        OfficerEntity witness;
        /** 1 — признаёт ли вину, 2 — последнее слово; 0 — сейчас не спрашивают. */
        int q;
        int asked;
        /** Просил ли на коленях: 0 — нет, 1 — просит сейчас, 2 — уже просил. */
        int beg;
        int held;
        int look;
        /** Где сидел до мольбы: на колени встаёт перед скамьёй, а не внутри неё. */
        Vec3 place;
        float turn;
        int plea = -1;
        Scene s;
        int[] verdict;
    }

    private Court() {
    }

    public static void reset() {
        TRIALS.clear();
    }

    private static Vec3 at(Scene s, double u, double y, double t) {
        return Campus.at(s.server, u, y, t);
    }

    private static List<Vec3> pts(Scene s, double[][] q) {
        List<Vec3> out = new ArrayList<>();
        for (double[] v : q) {
            out.add(at(s, v[0], v[1], v[2]));
        }

        return out;
    }

    // ------------------------------------------------------------------ конвой

    /** Игрок в наручниках у крыльца участка: посадить в машину и отвезти. */
    static void depart(Scene s) {
        RoadNet.Node st = Patrol.station(s.server);
        LawData d = LawData.get(s.server);
        List<Vec3>[] way = new List[]{List.of()};
        s.run(() -> {
            if (st == null) {
                return;
            }

            RoadNet net = RoadNet.get(s.server);
            Plot h = Custody.station(s.server);
            // участок поодаль от дороги: машина ждёт прямо у крыльца
            boolean apart = Custody.apart(h, st);
            List<Vec3> all = apart ? List.of(Custody.pt(h, 7.5, 1, -3.0), Custody.pt(h, 13.5, 1, -3.0)) : RoadRide.from(net, st, d.cx, d.cz);
            way[0] = apart ? List.of() : RoadRide.firmHead(s.level, all, 130.0);
            Vec3 here = all.size() > 1 ? all.get(0) : new Vec3(st.x + 0.5, st.y, st.z + 0.5);
            Vec3 next = all.size() > 1 ? all.get(1) : here.add(1.0, 0.0, 0.0);
            s.car = ModEntities.PATROL_CAR.create(s.level, EntitySpawnReason.EVENT);
            if (s.car != null) {
                s.car.park(here, (float)Math.toDegrees(Math.atan2(-(next.x - here.x), next.z - here.z)));
                s.car.ttl = 6000;
                s.level.addFreshEntity(s.car);
            }
        });
        s.walk(() -> s.car == null ? List.of() : Walk.path(s.level, s.esc.position(), s.car.beside(false, -0.6)), 0.2);
        Custody.board(s);
        s.run(() -> {
            if (s.car != null && RoadRide.length(way[0]) > 16.0) {
                s.car.drive(way[0], 0.85, false);
            }
        });
        s.say(s.front, "Едем в окружной суд. Далеко, за городом. Можете подремать.", 60);
        s.then("едут в суд", 260, null, () -> s.car == null || s.car.left() < 20.0);
        s.run(() -> s.fade("Дорога в окружной суд…")).pause(40);
        s.run(() -> reach(s));
    }

    /** Въезд на площадку суда и само заседание. */
    private static void reach(Scene s) {
        s.skip();
        if (!Campus.ready(s.server)) {
            s.run(() -> {
                s.end();
                LawService.toCell(s.p);
                Custody.rec(s.p).stage = LawData.Record.HELD;
                Custody.dirty(s.p);
                s.show();
            });
            return;
        }

        if (s.front == null) {
            s.front = s.actor(OfficerEntity.CONVOY, 0, "Конвоир Бойко", s.p.position(), 0.0F);
        }

        if (s.rear == null) {
            s.rear = s.actor(OfficerEntity.CONVOY, 9, "Конвоир Лысенко", s.p.position(), 0.0F);
        }

        List<Vec3> way = new ArrayList<>();
        for (int x = 96; x >= 21; x -= 5) {
            way.add(at(s, x, 1, 6.2));
        }

        Custody.jump(s, way, 0.62);
        s.pause(16).run(s::show);
        s.then("въезжают", 260, null, () -> s.car == null || s.car.arrived());
        s.pause(6);
        Custody.alight(s);
        s.say(s.front, "Приехали. Головой не вертеть, ногами шевелить.", 14);
        Trial t = new Trial();
        TRIALS.put(s.who, t);
        s.run(() -> cast(s, t));
        s.walk(() -> pts(s, INTO), 0.2);
        s.run(() -> {
            if (s.car != null) {
                s.car.ttl = 60;
                s.car = null;
            }
        });
        s.seat(at(s, 21.5, 1, 29.5), Direction.SOUTH.toYRot());
        s.run(() -> {
            if (s.front != null) {
                s.front.stand(at(s, 18.3, 1, 28.5), Direction.SOUTH.toYRot());
            }

            if (s.rear != null) {
                s.rear.stand(at(s, 24.4, 1, 26.4), Direction.SOUTH.toYRot());
            }
        }).pause(16);
        session(s, t);
    }

    static void convoy(ServerPlayer p) {
        Scene s = new Scene(p, "конвой");
        LawData.Record r = Custody.rec(p);
        if (!PoliceHouse.fit(s.server)) {
            resume(p);
            return;
        }

        r.stage = LawData.Record.TRIAL;
        Custody.dirty(p);
        Custody.bar(p, null, 0.0F, null);
        Plot h = Custody.station(s.server);
        int i = LawService.cellNumber(p);
        double t = i == 0 ? 5.5 : 10.5;
        s.run(() -> {
            s.front = s.actor(OfficerEntity.CONVOY, 9, "Конвоир Лысенко", Custody.pt(h, 6.0, 1, t), h.dir(Direction.WEST).toYRot());
            s.rear = s.actor(OfficerEntity.CONVOY, 0, "Конвоир Бойко", Custody.pt(h, 7.2, 1, i == 0 ? 5.2 : 9.6), h.dir(Direction.WEST).toYRot());
        }).pause(6);
        s.run(() -> s.speak(s.front, "С вещами на выход! Суд ждать не любит."));
        s.pause(28);
        s.run(() -> {
            s.hold(Custody.pt(h, 3.4, 1, t), h.dir(Direction.EAST).toYRot(), EscortEntity.CUFFED);
            s.sound(SoundEvents.CHAIN_PLACE, 1.0F, 1.6F);
        }).pause(12);
        s.walk(() -> i == 0
            ? Custody.pts(h, new double[][]{{4.5, 1, 5.5}, {5.7, 1, 5.5}, {8.5, 1, 5.2}, {8.5, 1, 2.5}, {8.5, 1, -0.8}})
            : Custody.pts(h, new double[][]{{4.5, 1, 10.5}, {5.7, 1, 10.5}, {6.0, 1, 9.5}, {11.4, 1, 9.5}, {11.5, 1, 8.5}, {11.5, 1, 5.7}, {8.5, 1, 5.2}, {8.5, 1, 2.5}, {8.5, 1, -0.8}}), 0.21);
        depart(s);
        Custody.start(p, s);
    }

    /** Вышел из игры по дороге или посреди заседания: продолжается с приезда в суд. */
    static void resume(ServerPlayer p) {
        LawData.Record r = Custody.rec(p);
        if (!Campus.ready(p.level().getServer())) {
            Campus.want(p.level().getServer());
            r.stage = LawData.Record.HELD;
            r.heard = true;
            Custody.dirty(p);
            return;
        }

        r.stage = LawData.Record.TRIAL;
        Custody.dirty(p);
        Custody.bar(p, null, 0.0F, null);
        Scene s = new Scene(p, "дорога в суд");
        s.run(() -> s.fade("Дорога в окружной суд…")).pause(40).run(() -> reach(s));
        Custody.start(p, s);
    }

    // ------------------------------------------------------------------ заседание

    private static void cast(Scene s, Trial t) {
        float south = Direction.SOUTH.toYRot();
        float north = Direction.NORTH.toYRot();
        t.judge = s.actor(OfficerEntity.JUDGE, 4, "Судья Праведная", at(s, 17.5, 2, 39.0), north);
        t.secretary = s.actor(OfficerEntity.SECRETARY, 8, "Секретарь Нина", at(s, 12.5, 1, 31.5), north);
        t.accuser = s.actor(OfficerEntity.PROSECUTOR, 5, "Прокурор Грозный", at(s, 8.5, 1, 27.5), Direction.EAST.toYRot());
        boolean own = Custody.rec(s.p).lawyer > 0;
        t.lawyer = s.actor(OfficerEntity.LAWYER, 6, own ? "Адвокат Хитрук" : "Адвокат Сонько (бесплатный)", at(s, 26.5, 1, 29.5), Direction.WEST.toYRot());
        t.witness = s.actor(OfficerEntity.PUBLIC, 13, "Свидетель", at(s, 13.5, 1, 22.5), south);
        String[] names = {"Зритель", "Журналистка", "Бабушка с пирожками", "Студент-юрист"};
        int[] skins = {14, 15, 13, 14};
        double[][] seats = {{9.5, 24.5}, {12.5, 24.5}, {22.5, 22.5}, {25.5, 24.5}};
        for (int i = 0; i < names.length; i++) {
            s.actor(OfficerEntity.PUBLIC, skins[i], names[i], at(s, seats[i][0], 1, seats[i][1]), south);
        }
    }

    private static void session(Scene s, Trial t) {
        LawData.Record r = Custody.rec(s.p);
        MinecraftServer server = s.server;
        long now = BankService.now(server);
        t.s = s;
        r.mercy = 0;
        s.run(() -> {
            s.also(() -> knees(s, t, r));
            ModChat.send(s.p, LawService.police("До приговора можно один раз встать на колени и попросить о пощаде: зажмите Shift. Поможет ли — решит судья."));
        });
        s.run(() -> {
            s.speak(t.secretary, "Всем встать! Суд идёт!");
            s.mode(EscortEntity.STAND);
        });
        s.stroll(() -> t.judge, List.of(at(s, 17.5, 2, 37.5), at(s, 17.5, 2, 34.6)), 0.12);
        s.run(() -> t.judge.look(Direction.NORTH.toYRot(), 12.0F)).pause(8);
        s.run(() -> gavel(s));
        s.say(t.judge, "Прошу садиться.", 14);
        s.seat(at(s, 21.5, 1, 29.5), Direction.SOUTH.toYRot());
        s.pause(8);
        s.then("слова", 54, () -> s.speak(t.judge, "Слушается дело № " + (100 + r.arrests * 7) + ". Подсудимый " + s.p.getName().getString() + ": " + r.charge + ", " + Crime.article(r.charge) + "." + Crime.more(r)), () -> false);
        s.then("слова", 50, () -> {
            if (!Code.more(r).isEmpty()) {
                s.speak(t.judge, "А также: " + String.join(", ", Code.more(r)) + ". Богато.");
            }
        }, () -> Code.more(r).isEmpty());
        s.then("слова", 56, () -> s.speak(t.accuser, "Обвинение располагает следующим: " + Crime.proof(r.evidence) + "." + (r.resisted > 0 ? " При задержании оказал сопротивление!" : "") + (r.lies > 0 ? " Следствию врал." : "")), () -> false);
        s.then("слова", 40, () -> s.speak(t.accuser, "Прошу назначить " + Crime.text(harsher(Crime.verdict(r, now))) + "."), () -> false);
        ask(s, t, 1);
        s.then("слова", 50, () -> s.speak(t.lawyer, defence(r)), () -> false);
        s.then("слова", 40, () -> {
            if (r.evidence >= 2) {
                s.speak(t.witness, WITNESS[s.p.getRandom().nextInt(WITNESS.length)]);
            } else {
                s.speak(t.witness, "Темно было. Может, он, а может, и корова.");
            }
        }, () -> false);
        ask(s, t, 2);
        s.then("слова", 26, () -> s.speak(t.judge, "Суд удаляется… впрочем, нет, решу тут."), () -> false);
        s.run(() -> Scene.title(s.p, Component.empty(), Component.literal("Суд совещается…").withStyle(ChatFormatting.GRAY), 40));
        s.pause(50);
        s.run(() -> {
            s.speak(t.secretary, "Всем встать!");
            s.mode(EscortEntity.STAND);
        }).pause(20);
        s.run(() -> {
            t.verdict = Crime.verdict(r, now);
            s.speak(t.judge, "Именем Кредитограда. По делу «" + r.charge + "» суд постановил: " + Crime.text(t.verdict) + ".");
            boolean soft = t.verdict[0] <= Crime.PROBATION;
            Scene.title(
                s.p,
                Component.literal(t.verdict[0] == Crime.FREE ? "ОПРАВДАН" : "ПРИГОВОР").withStyle(soft ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD),
                Component.literal(Crime.text(t.verdict)).withStyle(ChatFormatting.WHITE), 80
            );
            gavel(s);
        }).pause(10);
        s.run(() -> {
            List<String> soft = Code.soft(r);
            List<String> hard = Code.hard(r, now);
            if (t.verdict[0] != Crime.FREE && (!soft.isEmpty() || !hard.isEmpty())) {
                ModChat.send(
                    s.p,
                    LawService.police(
                        "Суд учёл." + (soft.isEmpty() ? "" : " В вашу пользу: " + String.join(", ", soft) + ".") + (hard.isEmpty() ? "" : " Против: " + String.join(", ", hard) + ".")
                    )
                );
            }
        });
        s.run(() -> gavel(s)).pause(60);
        s.run(() -> {
            TRIALS.remove(s.who);
            finish(s, r, t.verdict);
        });
    }

    // ------------------------------------------------------------------ на коленях

    /** Каждый тик до приговора: зажал Shift — опускается на колени. true — уже поздно или уже просил. */
    private static boolean knees(Scene s, Trial t, LawData.Record r) {
        if (t.verdict != null || t.beg > 0 || s.over()) {
            return true;
        }

        boolean down = s.p.getLastClientInput().shift() || s.p.isCrouching();
        t.held = down ? t.held + 1 : 0;
        if (t.held < 6 || t.judge == null || s.esc == null || !(s.step().equals("слова") || s.step().equals("пауза"))) {
            return false;
        }

        kneel(s, t, 0);
        s.hop();
        return true;
    }

    /** Шаги мольбы встают сразу за нынешним; q — какой вопрос судьи прервали (0 — никакого). */
    private static void kneel(Scene s, Trial t, int q) {
        t.beg = 1;
        LawData.Record r = Custody.rec(s.p);
        boolean was = s.inline;
        s.inline = true;
        try {
            s.nest(() -> {
                s.run(() -> {
                    t.look = s.esc == null ? 0 : s.esc.mode();
                    if (s.esc != null) {
                        t.place = s.esc.position();
                        t.turn = s.esc.getYRot();
                        s.pose(at(s, 20.6, 1, 30.6), Direction.SOUTH.toYRot(), EscortEntity.KNEEL);
                    }

                    s.sound(SoundEvents.CHAIN_FALL, 1.0F, 0.8F);
                    s.sound(SoundEvents.PLAYER_SMALL_FALL, 1.0F, 0.6F);
                    Scene.title(s.p, Component.empty(), Component.literal("Наручники звякнули об пол. В зале стало тихо.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 50);
                }).pause(26);
                s.then("слова", 40, () -> s.speak(t.secretary, Lines.pick(s.p, "court.kneel")), () -> false);
                ask(s, t, 3);
                s.split(() -> plead(s, t, r));
                s.run(() -> {
                    t.beg = 2;
                    int back = t.look == EscortEntity.KNEEL ? EscortEntity.STAND : t.look;
                    if (t.place != null && s.esc != null) {
                        s.pose(t.place, t.turn, back);
                    } else {
                        s.mode(back);
                    }

                    s.sound(SoundEvents.CHAIN_PLACE, 0.8F, 1.3F);
                }).pause(12);
                if (q > 0) {
                    ask(s, t, q);
                }
            });
        } finally {
            s.inline = was;
        }
    }

    /** Чем кончилась мольба. */
    private static void plead(Scene s, Trial t, LawData.Record r) {
        if (t.plea < 0) {
            s.then("слова", 40, () -> s.speak(t.judge, Lines.pick(s.p, "court.silent")), () -> false);
            return;
        }

        int k = 32 + (r.confessed ? 18 : 0) + (r.sorry ? 6 : 0) + (r.damage > 0 && r.paid ? 14 : 0) + (r.lawyer > 0 ? 6 : 0) - Math.min(30, r.convictions * 10) - Math.min(16, r.resisted * 8)
            - Math.min(16, r.lies * 8) - (Crime.weight(r.charge) >= 5.0 ? 12 : 0);
        k += switch (t.plea) {
            // сердце, труд, «подставили», молчание
            case 0 -> r.convictions == 0 ? 12 : -6;
            case 1 -> r.goods > 0 || r.confessed ? 14 : 4;
            case 2 -> r.confessed ? -40 : r.evidence <= 1 ? 26 : -22;
            default -> 6;
        };
        int roll = s.p.getRandom().nextInt(100);
        boolean ok = roll < Math.max(5, k);
        r.mercy = ok ? roll < k / 3 ? 2 : 1 : roll > 91 || t.plea == 2 && r.confessed ? -1 : 0;
        if (t.plea == 2 && r.confessed) {
            r.lies++;
        }

        Custody.dirty(s.p);
        s.then("слова", 44, () -> s.speak(t.accuser, Lines.pick(s.p, "court.theatre")), () -> false);
        if (r.mercy > 0) {
            s.then("слова", 44, () -> {
                ModNpc old = s.cast.stream().filter(n -> n instanceof OfficerEntity o && o.getName().getString().contains("Бабушка")).findFirst().orElse(null);
                s.speak(old == null ? t.lawyer : old, Lines.pick(s.p, "court.granny"));
            }, () -> false);
        }

        s.then("слова", 60, () -> {
            s.speak(t.judge, Lines.pick(s.p, r.mercy == 2 ? "court.mercy.big" : r.mercy == 1 ? "court.mercy.yes" : r.mercy < 0 ? "court.mercy.angry" : "court.mercy.no"));
            gavel(s);
        }, () -> false);
    }

    private static void gavel(Scene s) {
        s.sound(SoundEvents.WOOD_HIT, 1.6F, 0.7F);
        s.sound(SoundEvents.ANVIL_PLACE, 0.25F, 1.8F);
    }

    private static int[] harsher(int[] v) {
        return switch (v[0]) {
            case Crime.FREE -> new int[]{Crime.PROBATION, 5};
            case Crime.FINE -> new int[]{Crime.JAIL, 90};
            case Crime.PROBATION -> new int[]{Crime.JAIL, 180};
            case Crime.JAIL -> new int[]{Crime.COLONY, 16};
            default -> new int[]{Crime.COLONY, (int)Math.round(v[1] * 1.4)};
        };
    }

    private static String defence(LawData.Record r) {
        if (r.lawyer > 0) {
            return r.confessed ? "Мой подзащитный признался сам и готов исправиться. Прошу строго не наказывать." : "Протокол составлен с тремя ошибками, а понятым был кот. Прошу учесть!";
        } else {
            return r.confessed ? "А? Да-да, он же признался, чего вам ещё… *зевает*" : "Ваша честь, мой подзащитный… как вас там?.. в общем, он хороший. Наверное.";
        }
    }

    private static void ask(Scene s, Trial t, int q) {
        s.run(() -> {
            t.q = q;
            t.asked = s.total;
            Menu.open(s.p, t.judge, null);
        });
        s.then("вопрос судьи", 1200, null, () -> {
            int gone = s.total - t.asked;
            if (t.q == q && gone > 0 && gone % 160 == 0) {
                Menu.open(s.p, t.judge, null);
            }

            if (t.q == q && gone > 800) {
                s.speak(t.judge, "Подсудимый молчит. Так и запишем.");
                t.q = 0;
            }

            return t.q != q;
        });
        s.run(() -> Menu.close(s.p)).pause(14);
    }

    public static Menu menu(ServerPlayer p, OfficerEntity npc) {
        Trial t = TRIALS.get(p.getUUID());
        if (t == null || t.judge != npc || t.q == 0) {
            return null;
        }

        LawData.Record r = Custody.rec(p);
        Menu m = new Menu(npc).leave("Молчать");
        if (t.q == 3) {
            m = new Menu(npc).leave("Промолчать и встать");
            m.line(Lines.pick(p, "court.why"));
            m.item(1, 0, "«Пощадите. Дома кот и ипотека»", r.convictions == 0 ? "Первый раз — может и тронуть." : "Кота суд помнит ещё с прошлого раза.", true);
            m.item(1, 1, "«Дайте отработать, а не сидеть»", "Судьи любят тех, кто готов платить делом.", true);
            m.item(1, 2, "«Меня подставили, клянусь!»", r.confessed ? "Но вы же признались." : r.evidence <= 1 ? "Улик мало — вдруг поверят." : "Улик много.", true);
            m.item(1, 3, "Молча смотреть в глаза", "Иногда это громче слов.", true);
            return m;
        }

        if (t.q == 1) {
            m.line("Подсудимый, вы признаёте вину?").line("Обвинение: " + r.charge + "." + Crime.more(r));
            m.item(1, 0, r.confessed ? "Да, как и на допросе" : "Да, признаю", "Признание смягчает приговор.", true);
            m.item(1, 1, "Нет, не признаю", r.confessed ? "На допросе вы говорили другое — суд это заметит." : r.evidence >= 2 ? "Доказательства против вас сильные." : "Улик немного, шанс есть.", true);
            if (r.damage > 0 && !r.paid) {
                m.item(2, 0, "Возместить ущерб — " + Wallet.text(p, r.damage), "Прямо в зале суда. Заметно смягчает.", Wallet.able(p) >= r.damage);
            }
        } else {
            m.line("Вам предоставляется последнее слово.");
            m.item(1, 0, "«Простите. Больше не повторится»", "Раскаяние суд учтёт.", true);
            m.item(1, 1, "«Я невиновен, и точка»", "Гордо. На приговор почти не влияет.", true);
            m.item(1, 2, "«Красивый у вас суд. Сами строили?»", "Риск: судья может и улыбнуться.", true);
        }

        if (t.beg == 0) {
            m.item(3, 0, "Встать на колени и просить", "Один раз за суд. То же самое — зажать Shift до приговора.", true);
        }

        return m;
    }

    public static String act(ServerPlayer p, OfficerEntity npc, int a, int b) {
        Trial t = TRIALS.get(p.getUUID());
        if (t == null || t.judge != npc || t.q == 0) {
            return null;
        }

        LawData.Record r = Custody.rec(p);
        String say;
        if (a == 3) {
            if (t.beg > 0 || t.s == null || t.q == 3) {
                return null;
            }

            int q = t.q;
            t.q = 0;
            kneel(t.s, t, q);
            return "…Подсудимый?";
        }

        if (t.q == 3) {
            t.plea = Math.max(0, Math.min(3, b));
            t.q = 0;
            return b == 3 ? "…" : "Я вас слышу.";
        }

        if (a == 2) {
            if (t.q != 1 || r.damage <= 0 || r.paid) {
                return null;
            }

            String lack = Wallet.pay(p, r.damage, "возмещение ущерба");
            if (lack != null) {
                return lack;
            }

            r.paid = true;
            Custody.dirty(p);
            return "Суд принимает возмещение. Так вы признаёте вину?";
        } else if (t.q == 1) {
            if (b == 0) {
                r.confessed = true;
                say = "Суд это учтёт.";
            } else {
                if (r.confessed) {
                    r.confessed = false;
                    r.lies++;
                }

                say = "Хорошо. Тогда послушаем стороны.";
            }
        } else if (b == 0) {
            r.sorry = true;
            say = "Приятно слышать. Записано.";
        } else if (b == 1) {
            say = "Суд услышал.";
        } else if (p.getRandom().nextBoolean()) {
            r.sorry = true;
            say = "*судья прячет улыбку* Колонны — моя идея. Спасибо.";
        } else {
            r.lies++;
            say = "Лесть суд не принимает. Запишите в протокол.";
        }

        Custody.dirty(p);
        t.q = 0;
        return say;
    }

    // ------------------------------------------------------------------ приговор

    private static void finish(Scene s, LawData.Record r, int[] v) {
        ServerPlayer p = s.p;
        long day = Custody.day(s.server);
        if (v[0] != Crime.FREE) {
            r.convictions++;
            Convict.sentenced(p, r, v);
            if (r.damage > 0 && !r.paid) {
                Fines.give(p, r.damage, Fines.COURT, "Відшкодування збитків за рішенням суду: " + r.charge + ".");
                ModChat.send(p, LawService.police("Ущерб " + Wallet.text(p, r.damage) + " взыскан по решению суда — он в Дії, раздел «Штрафи»."));
            }
        }

        s.skip();
        switch (v[0]) {
            case Crime.FREE, Crime.FINE, Crime.PROBATION -> {
                String text;
                if (v[0] == Crime.FREE) {
                    text = "Суд вас оправдал. Конвой подвёз обратно.";
                } else if (v[0] == Crime.FINE) {
                    Fines.give(p, v[1], Fines.COURT, "Вирок окружного суду: " + r.charge + ".");
                    text = "Приговор — штраф " + Wallet.text(p, v[1]) + ". Он в Дії, оплатите за три дня.";
                } else {
                    r.probation = BankService.now(s.server) + v[1] * 24000L;
                    text = "Условный срок — " + v[1] + " дней. Попадётесь снова — приговор будет строже.";
                }

                String note = "суд: " + r.charge + " — " + Crime.text(v);
                s.run(() -> s.speak(s.front, "Повезло. Наручники давайте сюда, подбросим до города.")).pause(24);
                s.run(() -> s.fade("Обратно в город…")).pause(36);
                s.run(() -> {
                    s.end();
                    LawService.free(s.p, text, note, null);
                    s.show();
                });
            }
            case Crime.JAIL -> {
                s.run(() -> s.fade("Обратно в участок…")).pause(36);
                s.run(() -> {
                    s.end();
                    LawService.jail(s.p, v[1], r.charge);
                    s.show();
                });
            }
            default -> {
                r.note(day, "суд: " + r.charge + " — " + Crime.text(v));
                s.run(() -> s.speak(s.front, "Пошли. Колония тут рядом, пешком дойдём.")).pause(16);
                s.walk(() -> pts(s, AWAY), 0.24);
                Colony.admit(s, v[1]);
            }
        }

        Custody.dirty(p);
    }

    /** Места для суда нет: заседание по видеосвязи прямо в камере. */
    static void video(ServerPlayer p) {
        LawData.Record r = Custody.rec(p);
        Scene s = new Scene(p, "видеосвязь");
        Custody.bar(p, "Заседание по видеосвязи", 1.0F, BossEvent.BossBarColor.PURPLE);
        s.run(() -> Scene.title(p, Component.literal("СУД ПО ВИДЕОСВЯЗИ").withStyle(ChatFormatting.GOLD), Component.literal("Соединение… пожалуйста, не жуйте в кадре"), 60)).pause(50);
        s.run(() -> ModChat.send(s.p, LawService.police("Судья: слушается дело — " + r.charge + "." + Crime.more(r) + " Доказательства: " + Crime.proof(r.evidence) + "."))).pause(50);
        s.run(() -> ModChat.send(s.p, LawService.police(r.lawyer > 0 ? "Адвокат: прошу учесть, что мой подзащитный готов исправиться." : "Бесплатный адвокат: алло? Меня слышно? Меня не слышно."))).pause(50);
        s.run(() -> {
            int[] v = Crime.verdict(r, BankService.now(s.server));
            if (v[0] == Crime.COLONY) {
                v = new int[]{Crime.JAIL, 360};
            }

            Scene.title(s.p, Component.literal(v[0] == Crime.FREE ? "ОПРАВДАН" : "ПРИГОВОР").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal(Crime.text(v)), 70);
            gavel(s);
            Custody.bar(s.p, null, 0.0F, null);
            if (v[0] == Crime.JAIL) {
                r.convictions++;
                Convict.sentenced(s.p, r, v);
                int sec = v[1];
                s.pause(40).run(() -> LawService.jail(s.p, sec, r.charge));
            } else {
                finish(s, r, v);
            }
        });
        Custody.start(p, s);
    }

    public static void debugTrial(ServerPlayer p) {
        resume(p);
    }

    public static OfficerEntity debugJudge(ServerPlayer p) {
        Trial t = TRIALS.get(p.getUUID());
        return t == null || t.q == 0 ? null : t.judge;
    }
}

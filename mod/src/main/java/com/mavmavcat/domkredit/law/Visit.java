package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.war.General;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Президент в колонии: начальник бегает следом, заключённые жалуются — или боятся. Приезжать можно хоть сто раз в день. */
public final class Visit {
    static final String TITLE = "визит";
    private static final int BOSS = 0;
    private static final int MEDIC = 1;
    private static final int COOK = 2;
    private static final int KEEPER = 3;
    private static final int MASTER = 4;
    private static final int GATE = 5;
    private static final int KABAN = 8;
    private static final int FIRST = 9;
    /** Жалобы шестерых: отопление, поборы Кабана, книги, кексы, горячая вода, недостача. */
    private static final int[] COST = {180, 0, 90, 60, 110, 0};
    private static final String[] FIX = {"Починить отопление", "Разобраться с Кабаном", "Новые книги в библиотеку", "Кексы по воскресеньям", "Горячая вода в душе", "Проверить бухгалтерию колонии"};
    private static final int KASHA = 17;
    private static final int DRUGS = 18;
    private static final String[] ZONE = {"barrack", "canteen", "factory", "wall", "office", "yard", "shizo"};
    private static final int[] SHIZO = {87, 35, 94, 44};

    private static Tour tour;

    private Visit() {
    }

    private static final class Tour {
        Event s;
        boolean warned;
        int zones;
        /** До какого такта сцены начальник стоит в стороне. */
        int apart;
        int gone;
        final Set<Integer> hi = new HashSet<>();
        boolean fixed;
        boolean line;
    }

    static void reset() {
        tour = null;
    }

    static boolean on(ServerPlayer p) {
        return tour != null && !tour.s.over() && tour.s.who.equals(p.getUUID());
    }

    private static boolean here(ServerPlayer p) {
        double[] q = Colony.local(p);
        return q[0] > 20.0 && q[0] < 116.0 && q[2] > -6.0 && q[2] < 76.0 && q[1] > -8.0 && q[1] < 30.0;
    }

    static void second(ServerPlayer p, PresidentData d) {
        MinecraftServer server = p.level().getServer();
        if (!Campus.ready(server) || p.level() != server.overworld() || LawService.jailed(p) || !here(p)) {
            return;
        }

        Colony.guest(server);
        if (!on(p) && !Custody.busy(p) && !p.isPassenger() && Colony.person(BOSS, server.overworld()) != null && Colony.person(GATE, server.overworld()) != null) {
            begin(p, d);
        }
    }

    private static void begin(ServerPlayer p, PresidentData d) {
        Event s = new Event(p, TITLE);
        Tour t = new Tour();
        t.s = s;
        t.warned = d.warned;
        tour = t;
        OfficerEntity[] o = new OfficerEntity[3];
        s.every = () -> {
            if (s.total % 3 == 0) {
                s.open(s.p.position());
            }
        };
        s.run(() -> {
            o[0] = s.lend(BOSS);
            o[1] = s.lend(GATE);
            o[2] = t.warned ? s.lend(KABAN) : null;
            if (t.warned) {
                // встречают строем у ворот
                double[][] at = {{67.5, 10.4}, {65.2, 10.4}, {69.8, 10.4}};
                for (int i = 0; i < 3; i++) {
                    if (o[i] != null) {
                        Vec3 v = Walk.floor(s.level, Campus.at(s.server, at[i][0], 1.0, at[i][1]));
                        o[i].puppet();
                        o[i].stand(v, 180.0F);
                        o[i].act(Act.SALUTE);
                        o[i].lookAt(s.p.position());
                    }
                }
            }
        });
        if (t.warned) {
            s.pause(16);
            s.say(() -> o[0], "pres.col.hello.warned", 70);
            s.run(() -> {
                for (OfficerEntity q : o) {
                    if (q != null) {
                        q.free();
                        q.act(Act.STAND);
                    }
                }

                s.giveBack(o[1]);
                s.giveBack(o[2]);
            });
        } else {
            s.run(() -> {
                if (o[1] != null) {
                    o[1].act(Act.RADIO);
                    s.speak(o[1], s.line("pres.col.gate"));
                    s.sound(SoundEvents.BELL_BLOCK, 0.7F, 1.3F);
                }
            }).pause(50);
            s.run(() -> s.giveBack(o[1]));
            s.come(() -> o[0], 2.6, 1.7, 420);
            s.say(() -> o[0], "pres.col.hello", 70);
        }

        s.then("обход", 72000, null, () -> walk(t, o[0]));
        s.run(() -> end(t, o[0]));
        Custody.start(p, s);
    }

    /** Обход: каждый такт, пока президент на территории. true — уехал. */
    private static boolean walk(Tour t, OfficerEntity boss) {
        Event s = t.s;
        ServerPlayer p = s.p;
        if (!President.is(p) || boss == null || !boss.isAlive()) {
            return true;
        }

        t.gone = here(p) && !p.isPassenger() ? 0 : t.gone + 1;
        if (t.gone > 40) {
            return true;
        }

        double far = boss.distanceTo(p);
        if (s.age < t.apart) {
            // отошёл и делает вид, что считает окна
            if (far < 10.0 && s.age % 40 == 0) {
                Vec3 back = boss.position().add(boss.position().subtract(p.position()).normalize().scale(9.0));
                Vec3 v = Walk.beside(s.level, boss.position(), new Vec3(back.x - boss.getX(), 0.0, back.z - boss.getZ()));
                boss.send(net.minecraft.core.BlockPos.containing(v), boss.getYRot(), 1.2, Act.BACK);
            }
        } else if (far > 3.4 || boss.isPuppet() && far > 2.3) {
            s.run(boss, p.position(), 2.3, far > 9.0 ? 1.8 : 1.25);
        } else if (s.age % 10 == 0) {
            if (boss.isPuppet()) {
                boss.free();
            }

            boss.stay();
            boss.lookAt(p.position());
        }

        if (s.age % 20 != 0) {
            return false;
        }

        int z = zone(p);
        if (z >= 0 && (t.zones & 1 << z) == 0 && !boss.speaking() && far < 9.0) {
            t.zones |= 1 << z;
            s.speak(boss, s.line("pres.zone." + ZONE[z] + (t.warned ? "" : ".raw")));
        }

        for (int i = MEDIC; i < 15; i++) {
            OfficerEntity o = Colony.person(i, s.level);
            if (o == null || o == boss || t.hi.contains(i) || o.isSleeping() || o.speaking() || o.distanceTo(p) > 5.5 || !o.hasLineOfSight(p)) {
                continue;
            }

            t.hi.add(i);
            o.watch(p, 80, true);
            if (i < FIRST) {
                o.gesture(Act.SALUTE, 40, null);
            }

            o.bubble(s.line(i < FIRST ? "pres.salute" : near(t) && t.warned ? "pres.inm.hush" : "pres.inm.hello"));
            break;
        }

        return false;
    }

    private static int zone(ServerPlayer p) {
        double[] q = Colony.local(p);
        if (Colony.box(q, SHIZO[0], SHIZO[1], SHIZO[2], SHIZO[3])) {
            return 6;
        }

        for (int i = 0; i < LifeWar.BOXES.length; i++) {
            int[] b = LifeWar.BOXES[i];
            if (i != LifeWar.WALL && Colony.box(q, b[0] + 1, b[1] + 1, b[2] - 1, b[3] - 1)) {
                return i;
            }
        }

        return -1;
    }

    /** Начальник стоит над душой. */
    private static boolean near(Tour t) {
        OfficerEntity boss = Colony.person(BOSS, t.s.level);
        return boss != null && t.s.age >= t.apart && boss.distanceTo(t.s.p) < 8.0F;
    }

    private static void end(Tour t, OfficerEntity boss) {
        Event s = t.s;
        PresidentData d = PresidentData.get(s.server);
        d.warned = false;
        d.setDirty();
        if (!President.is(s.p)) {
            return;
        }

        if (boss != null && boss.distanceTo(s.p) < 40.0) {
            boss.sayTo(s.p, s.line("pres.col.bye"));
        }

        long day = President.today(s.server);
        int zones = Integer.bitCount(t.zones);
        if (d.fresh(PresidentData.VISIT, day) && (zones >= 2 || t.fixed)) {
            d.done(PresidentData.VISIT, day);
            d.rate(t.warned ? 2 : 4);
            General.post(s.server, t.warned ? "🏢 {pK} в колонии № 7: чисто, строем, пахнет свежей краской. Говорят, краска не досохла" : "🏢 {pK} без предупреждения [pK:приехал/приехала] в колонию № 7. Начальник встретил в одном погоне", true);
        }

        President.tell(s.server, d, "Проверка окончена: осмотрено мест — " + zones + (t.fixed ? ", жалобы не остались на бумаге." : ".") + " Приезжать можно сколько угодно.", false);
    }

    // ------------------------------------------------------------------ разговоры

    private static boolean known(PresidentData d, int k) {
        return (d.care & 1 << k) != 0;
    }

    private static boolean done(PresidentData d, int k) {
        return (d.care & 1 << 8 + k) != 0;
    }

    private static String fix(ServerPlayer p, PresidentData d, int k, int cost, int rate, String key) {
        d.money(-cost);
        d.care |= 1 << 8 + k;
        d.rate(rate);
        tour.fixed = true;
        return Lines.pick(p, key);
    }

    /** Окно разговора с человеком колонии; null — пусть говорит как обычно. */
    public static Menu menu(ServerPlayer p, OfficerEntity npc) {
        Menu g = Fame.menu(p, npc);
        if (g != null) {
            return g;
        }

        if (!on(p)) {
            return null;
        }

        int i = -1;
        for (int k = 0; k < 15; k++) {
            if (Colony.person(k, p.level().getServer().overworld()) == npc) {
                i = k;
            }
        }

        if (i < 0) {
            return null;
        }

        PresidentData d = PresidentData.get(p.level().getServer());
        Office.Board b = new Office.Board(p, new Menu(npc));
        if (i >= FIRST) {
            inmate(p, d, b, i - FIRST);
        } else {
            switch (i) {
                case BOSS -> warden(p, d, b);
                case COOK -> cook(p, d, b);
                case KABAN -> kaban(p, d, b);
                case MEDIC -> medic(p, d, b);
                default -> {
                    b.line(Lines.pick(p, i == KEEPER ? "pres.keeper" : i == MASTER ? "pres.master" : "pres.guard"));
                    b.act("Как служба?", "", true, () -> Lines.pick(p, "pres.service"));
                }
            }
        }

        b.menu.leave("Продолжить обход");
        return Office.keep(p, b);
    }

    public static boolean act(ServerPlayer p, OfficerEntity npc, int a, int b) {
        String[] r = Office.press(p, a, b);
        if (r == null || p.distanceTo(npc) > 9.0F) {
            return false;
        }

        if (r[0] != null && r[0].startsWith("!")) {
            Menu.close(p);
            if (r[0].length() > 1) {
                npc.sayTo(p, r[0].substring(1));
            }
        } else {
            Menu.open(p, npc, r[0]);
        }

        return true;
    }

    private static void inmate(ServerPlayer p, PresidentData d, Office.Board b, int k) {
        boolean over = near(tour);
        b.line(over ? "Подполковник Суров стоит за плечом и дышит." : "Рядом никого. Можно говорить честно.");
        b.act("Как вам тут живётся?", over && tour.warned ? "При начальнике правды не скажут." : "", true, () -> {
            if (over && tour.warned) {
                return Lines.pick(p, "pres.inm.fear");
            } else if (done(d, k)) {
                return Lines.pick(p, "pres.inm.thanks");
            }

            d.care |= 1 << k;
            d.setDirty();
            return Lines.pick(p, "pres.inm.truth." + k);
        });
        if (over) {
            b.act("— Подполковник, отойдите-ка", "Минуты на две.", true, () -> {
                tour.apart = tour.s.age + 2400;
                return "Суров отошёл и считает окна. Второй раз.";
            });
        }

        b.act("За что сидите?", "", true, () -> Lines.pick(p, "pres.inm.why." + k));
        if (known(d, k) && !done(d, k)) {
            b.act(FIX[k] + (COST[k] > 0 ? " — " + COST[k] + " ₭ из казны" : ""), "Казна: " + d.treasury + " ₭.", d.treasury >= COST[k], () -> {
                if (k == 5) {
                    d.money(240);
                    General.post(p.level().getServer(), "🔎 Проверка в колонии № 7 нашла 240 ₭ в сейфе с надписью «Не деньги»", true);
                }

                return fix(p, d, k, COST[k], 3, "pres.inm.fix." + k);
            });
        }

        b.act("Предложить помилование", "Один росчерк — и свобода.", true, () -> Lines.pick(p, "pres.inm.pardon." + k));
        b.act("Пожать руку", "", true, () -> {
            p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            OfficerEntity o = Colony.person(FIRST + k, tour.s.level);
            if (o != null) {
                o.gesture(Act.SHAKE, 40, null);
            }

            return "!" + Lines.pick(p, "pres.inm.hand");
        });
    }

    private static void warden(ServerPlayer p, PresidentData d, Office.Board b) {
        MinecraftServer server = p.level().getServer();
        int known = 0;
        int left = 0;
        for (int k = 0; k < 6; k++) {
            known += known(d, k) ? 1 : 0;
            left += known(d, k) && !done(d, k) ? 1 : 0;
        }

        b.line(known == 0 ? "«Жалоб нет! Заключённые довольны, забор тоже!»" : left == 0 ? "«Всё исправлено! Сам удивляюсь!»" : "Жалоб на руках: " + left + ". Суров потеет.");
        b.act("Доложите обстановку", "", true, () -> Lines.pick(p, "pres.col.report"));
        b.act("Построить людей на плацу", tour.line ? "Уже строили. Люди устали." : "Обратиться ко всем сразу.", !tour.line && Custody.event(p) == tour.s, () -> {
            tour.line = true;
            parade(p, d);
            return "!" + Lines.pick(p, "pres.col.parade");
        });
        b.act("Жить мне с вами и работать", "Похвалить. Или пожалеть.", true, () -> {
            d.rate(0);
            return Lines.pick(p, "pres.col.praise");
        });
        b.act("Вы уволены!", "С формулировкой «за кашу».", true, () -> Lines.pick(p, "pres.col.fired"));
        for (ServerPlayer q : server.getPlayerList().getPlayers()) {
            LawData.Record r = Custody.rec(q);
            if (q != p && r.jailed && r.stage == LawData.Record.COLONY && !Custody.scene(q)) {
                b.act("Помиловать: " + q.getName().getString(), "Осталось " + Crime.left(r.termLeft) + ".", true, () -> {
                    if (r.jailed) {
                        Colony.release(q, r, "Вас помиловал президент — лично.", "помилование");
                        General.post(server, "🕊 {pK} лично [pK:помиловал/помиловала] заключённого. Тот вышел и сразу попросил автограф", true);
                    }

                    return "Бумага подписана. Ворота уже открывают.";
                });
            }
        }
    }

    /** Построение на плацу и слово президента. */
    private static void parade(ServerPlayer p, PresidentData d) {
        Event s = tour.s;
        OfficerEntity[] o = new OfficerEntity[6];
        s.nest(() -> {
            s.then("строятся", 420, () -> {
                for (int i = 0; i < 6; i++) {
                    OfficerEntity q = Colony.person(FIRST + i, s.level);
                    if (q != null && !q.isSleeping()) {
                        o[i] = s.lend(FIRST + i);
                        s.go(o[i], 65 + i * 2, 25, Direction.SOUTH, 1.45, Act.ATTENTION);
                    }
                }

                Colony.guide(s.p, 70.5, 29.5, "Плац");
            }, () -> {
                boolean all = Math.hypot(Colony.local(s.p)[0] - 70.5, Colony.local(s.p)[2] - 28.0) < 9.0;
                for (OfficerEntity q : o) {
                    all &= q == null || q.there();
                }

                return all;
            });
            Office.ask(s, () -> Colony.person(BOSS, s.level), "Слово президента", 400, 3, () -> List.of(Lines.pick(s.p, "pres.col.word")), () -> List.of(
                Event.opt("Пообещать амнистию", "Они запомнят.", () -> cheer(s, d, o, 2, "pres.crowd.amnesty")),
                Event.opt("Рассказать анекдот про кашу", "Рискованно.", () -> cheer(s, d, o, s.p.getRandom().nextInt(3) == 0 ? 0 : 1, "pres.crowd.joke")),
                Event.opt("Угостить всех кексами — 40 ₭", "Из казны.", () -> {
                    d.money(-40);
                    cheer(s, d, o, 3, "pres.crowd.cake");
                }),
                Event.opt("«Работайте, братцы»", "Коротко и по делу.", () -> cheer(s, d, o, 0, "pres.crowd.work"))));
            s.run(() -> {
                for (OfficerEntity q : o) {
                    s.giveBack(q);
                }
            });
            // и дальше по кругу
            s.then("обход", 72000, null, () -> walk(tour, Colony.person(BOSS, s.level)));
            s.run(() -> end(tour, Colony.person(BOSS, s.level)));
        });
        s.hop();
    }

    private static void cheer(Event s, PresidentData d, OfficerEntity[] o, int rate, String key) {
        s.run(() -> {
            if (d.fresh(PresidentData.VISIT, President.today(s.server))) {
                d.rate(rate);
            }

            int n = 0;
            for (OfficerEntity q : o) {
                if (q != null) {
                    q.act(rate > 0 ? Act.CHEER : Act.CROSSED);
                    if (n++ < 3) {
                        s.mutter(q, key);
                    }
                }
            }

            s.sound(rate > 0 ? SoundEvents.VILLAGER_CELEBRATE : SoundEvents.VILLAGER_NO, 1.0F, 0.9F);
        }).pause(80);
    }

    private static void cook(ServerPlayer p, PresidentData d, Office.Board b) {
        b.line(tour.warned ? "На плите — жаркое. На жарком — этикетка «для проверки»." : "В кастрюле что-то вздохнуло.");
        b.act("Попробовать", tour.warned ? "Пахнет подозрительно хорошо." : "Смело.", true, () -> {
            if (tour.warned || done(d, KASHA - 8)) {
                p.getFoodData().eat(8, 0.8F);
                return Lines.pick(p, "pres.cook.good");
            }

            d.care |= 1 << 7;
            d.setDirty();
            p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 160));
            return Lines.pick(p, "pres.cook.bad");
        });
        if ((d.care & 1 << 7) != 0 && !done(d, KASHA - 8)) {
            b.act("Нормальные продукты — 140 ₭ из казны", "Казна: " + d.treasury + " ₭.", d.treasury >= 140, () -> fix(p, d, KASHA - 8, 140, 4, "pres.cook.fix"));
        }
    }

    private static void medic(ServerPlayer p, PresidentData d, Office.Board b) {
        boolean ok = done(d, DRUGS - 8);
        b.line(ok ? "Шкаф полон. Зоя гладит бинты." : "В шкафу — зелёнка, пластырь и надежда.");
        b.act("Чего не хватает?", "", true, () -> Lines.pick(p, ok ? "pres.medic.ok" : "pres.medic"));
        if (!ok) {
            b.act("Закупить лекарства — 110 ₭ из казны", "Казна: " + d.treasury + " ₭.", d.treasury >= 110, () -> fix(p, d, DRUGS - 8, 110, 3, "pres.medic.fix"));
        }
    }

    private static void kaban(ServerPlayer p, PresidentData d, Office.Board b) {
        b.line("Кабан встал так ровно, что хрустнул.");
        b.act("Как служба?", "", true, () -> Lines.pick(p, "pres.service"));
        if (known(d, 1) && !done(d, 1)) {
            b.act("«Говорят, вы берёте с людей чай и мелочь»", "Лёха рассказал. Имя можно не называть.", true, () -> {
                BankService.give(p, new ItemStack(Items.PAPER));
                return fix(p, d, 1, 0, 4, "pres.kaban");
            });
        }
    }
}

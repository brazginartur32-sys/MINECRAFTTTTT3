package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

/** Свободное время: армрестлинг, «двадцать одно» под столом, зарядка на плацу и концерт под гитару. */
final class LifeFun {
    private LifeFun() {
    }

    // ------------------------------------------------------------------ общее

    /** Позвать игрока на место: ждём, пока сам не придёт. Пришёл или нет — проверяет следующий шаг. */
    private static void reach(Event e, String goal, String mark, double u, double t, int[] box) {
        e.then("ждут", 1000, () -> e.goal = goal, () -> {
            if (e.total % 20 == 0) {
                Colony.guide(e.p, u, t, mark);
            }

            return in(e, box);
        });
    }

    private static boolean in(Event e, int[] box) {
        double[] q = Colony.local(e.p);
        return Colony.box(q, box[0], box[1], box[2], box[3]) && q[1] > 0.0 && q[1] < 4.0;
    }

    /** Свободные люди отряда, кроме уже занятых: зрители. */
    private static List<OfficerEntity> crowd(Event e, int most) {
        List<OfficerEntity> l = new ArrayList<>();
        for (int i = Life.DED; i <= Life.ARKADY && l.size() < most; i++) {
            OfficerEntity o = Colony.person(i, e.level);
            if (o != null && !Life.taken(o) && !e.lent.contains(o) && o.position().y > LawData.get(e.server).cy) {
                l.add(e.lend(i));
            }
        }

        return l;
    }

    /** За столом столовой: north — на северной лавке, лицом на юг. */
    private static Vec3 bench(Event e, int u, boolean north) {
        return Campus.at(e.server, u + 0.5, 1.0, north ? 37.62 : 39.38);
    }

    private static void settle(Event e, OfficerEntity o, int u, boolean north, int act) {
        o.settle(BlockPos.containing(Campus.at(e.server, u + 0.5, 1.1, north ? 36.5 : 40.5)), bench(e, u, north), north ? 0.0F : 180.0F, act, 1.35);
    }

    /** Встать из-за стола: шаг назад, на свободный пол. */
    private static void rise(Event e, int u, boolean north) {
        if (e.esc != null) {
            e.loose(Campus.at(e.server, u + 0.5, 1.0, north ? 36.4 : 40.6), north ? 0.0F : 180.0F);
        }
    }

    /** Полоска над хотбаром: k зелёных клеток из n. */
    private static void bar(Event e, String left, int k, int n, String right, ChatFormatting tail) {
        e.p.displayClientMessage(
            Component.literal(left).append(Component.literal("█".repeat(k)).withStyle(ChatFormatting.GREEN)).append(Component.literal("█".repeat(n - k)).withStyle(ChatFormatting.DARK_GRAY)).append(Component.literal(right).withStyle(tail)), true
        );
    }

    private static void note(Event e, Vec3 at, SoundEvent s, int key, float volume) {
        e.level.playSound(null, at.x, at.y, at.z, s, SoundSource.NEUTRAL, volume, (float)Math.pow(2.0, (key - 12) / 12.0));
    }

    // ------------------------------------------------------------------ армрестлинг

    static Event arm(ServerPlayer p) {
        Event e = new Event(p, "армрестлинг");
        boolean tough = Custody.rec(p).rep >= 30 || p.getRandom().nextInt(3) == 0;
        OfficerEntity o = e.lend(tough ? Life.GREY : Life.LYOHA);
        if (o == null) {
            return null;
        }

        String foe = tough ? "Серый" : "Лёха";
        int[] box = {72, 35, 78, 42};
        boolean[] yes = {false, true};
        // −100 — ваша рука на столе, 100 — его
        double[] f = {0.0};
        int[] n = {0, 0};
        List<OfficerEntity> fans = new ArrayList<>();
        e.come(() -> o, 2.6, 1.3, 200);
        e.ask(() -> o, 200, 1, () -> List.of(e.line("arm.start")), () -> List.of(
            Event.opt("Ну давай", "За столом в столовой. Победа — 4 ₭ и уважение.", () -> yes[0] = true), Event.opt("Рука болит", "Сегодня без подвигов.", () -> e.mutter(o, "arm.no"))
        ));
        e.run(() -> {
            if (!yes[0]) {
                return;
            }

            settle(e, o, 75, true, Act.SIT);
            for (OfficerEntity k : crowd(e, 3)) {
                fans.add(k);
                e.go(k, 72 + fans.size() * 2 - (fans.size() == 1 ? 1 : 0), 36, Direction.SOUTH, 1.4, Act.CHEER);
            }

            reach(e, "Армрестлинг: идите к столу в столовой", foe, 75.5, 40.6, box);
            e.run(() -> {
                if (!in(e, box)) {
                    e.goal = null;
                    e.mutter(o, "arm.late");
                    Life.rep(p, e.r, -2);
                    return;
                }

                e.then("садится", 160, null, o::settled);
                e.run(() -> {
                    e.goal = "Армрестлинг: " + foe;
                    e.pose(bench(e, 75, false), 180.0F, EscortEntity.ARM);
                    o.settle(o.blockPosition(), bench(e, 75, true), 0.0F, Act.ARM, 1.0);
                    o.act(Act.ARM);
                    Colony.info(p, "Быстро жмите ПРЫЖОК. Пойдёт рывок — держите ПРИСЕСТЬ", ChatFormatting.AQUA);
                }).pause(50);
                for (int i = 3; i > 0; i--) {
                    int k = i;
                    e.run(() -> {
                        Colony.info(p, k + "…", ChatFormatting.YELLOW);
                        e.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F, 1.0F);
                    }).pause(16);
                }

                e.then("борются", 900, () -> e.sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 1.2F), () -> wrestle(e, o, foe, tough, f, n, yes, fans));
                e.run(() -> {
                    boolean win = f[0] > 0.0;
                    e.goal = null;
                    e.mode(win ? EscortEntity.ARM_UP : EscortEntity.ARM_DOWN);
                    o.act(win ? Act.ARM_DOWN : Act.ARM_UP);
                    e.sound(SoundEvents.WOOD_HIT, 1.0F, 0.6F);
                    e.sound(win ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_NO, 0.7F, win ? 1.4F : 0.8F);
                    Colony.info(p, win ? "Победа! +4 ₭" : "Положили. Бывает", win ? ChatFormatting.GREEN : ChatFormatting.RED);
                    for (OfficerEntity k : fans) {
                        e.mutter(k, win ? "arm.fan.win" : "arm.fan.lose");
                    }
                }).pause(24);
                e.run(() -> {
                    boolean win = f[0] > 0.0;
                    e.speak(o, e.line(win ? "arm.win" : "arm.lose"));
                    if (win) {
                        e.r.account += 4;
                        Habits.rumor(p, "arm", o);
                    }

                    // проигравшего, который бился честно, тоже уважают
                    Life.rep(p, e.r, win ? tough ? 9 : 6 : n[0] > 260 ? 2 : 0);
                }).pause(34);
                e.run(() -> rise(e, 75, false));
            });
        });
        return e;
    }

    private static boolean wrestle(Event e, OfficerEntity o, String foe, boolean tough, double[] f, int[] n, boolean[] held, List<OfficerEntity> fans) {
        n[0]++;
        int c = n[0] % 110;
        boolean jerk = c >= 78;
        boolean now = e.jump() || e.p.swinging && e.p.swingTime <= 1;
        boolean tap = now && !held[1] && n[0] - n[1] >= 3;
        held[1] = now;
        if (c == 60) {
            e.mutter(o, "arm.surge");
            e.sound(SoundEvents.RAVAGER_STEP, 0.7F, 0.7F);
        }

        double push = jerk ? e.crouch() ? 0.3 : 1.9 : tough ? 0.8 : 0.6;
        if (tap && !(jerk && e.crouch())) {
            n[1] = n[0];
            f[0] += 6.0;
            e.sound(SoundEvents.PLAYER_BREATH, 0.25F, 0.8F + (float)f[0] * 0.003F);
        }

        f[0] = Mth.clamp(f[0] - push, -100.0, 100.0);
        if (n[0] % 3 == 0) {
            int k = Mth.clamp((int)Math.round((f[0] + 100.0) / 200.0 * 10.0), 0, 10);
            boolean warn = c >= 60;
            bar(e, "Вы ", k, 10, " " + foe + (warn ? jerk ? "  РЫВОК! Присядьте!" : "  Сейчас рванёт…" : "  Прыжок!"), warn ? ChatFormatting.RED : ChatFormatting.WHITE);
            int now2 = f[0] > 32.0 ? 1 : f[0] < -32.0 ? -1 : 0;
            e.mode(now2 > 0 ? EscortEntity.ARM_UP : now2 < 0 ? EscortEntity.ARM_DOWN : EscortEntity.ARM);
            o.act(now2 > 0 ? Act.ARM_DOWN : now2 < 0 ? Act.ARM_UP : Act.ARM);
        }

        if (n[0] % 70 == 35 && !fans.isEmpty()) {
            e.mutter(fans.get(e.p.getRandom().nextInt(fans.size())), "arm.fan");
        }

        return Math.abs(f[0]) >= 100.0;
    }

    // ------------------------------------------------------------------ двадцать одно

    private static final String[] CARDS = {"", "", "валет", "дама", "король", "", "шестёрка", "семёрка", "восьмёрка", "девятка", "десятка", "туз"};
    private static final int[] DECK = {2, 3, 4, 6, 7, 8, 9, 10, 11};
    private static final int BET = 2;

    private static final class Game {
        final List<String> hand = new ArrayList<>();
        int sum;
        int round;
        int got;
        boolean raided;
        boolean over;
        OfficerEntity bank;
        OfficerEntity third;
    }

    static Event cards(ServerPlayer p) {
        Event e = new Event(p, "двадцать одно");
        Game g = new Game();
        g.bank = e.lend(Life.DED);
        g.third = e.lend(Life.ARKADY);
        if (g.bank == null || g.third == null) {
            return null;
        }

        int[] box = {63, 35, 70, 42};
        boolean[] yes = {false};
        e.come(() -> g.bank, 2.6, 1.2, 200);
        e.ask(() -> g.bank, 200, 1, () -> List.of(e.line("cards.start")), () -> List.of(
            Event.opt("Раздавай", "Ставка " + BET + " ₭ со счёта. Игры запрещены: увидите охрану — прячьте карты.", () -> yes[0] = true), Event.opt("Не играю", "Кто не играет, тот не проигрывает.", () -> e.mutter(g.bank, "cards.no"))
        ));
        e.run(() -> {
            if (!yes[0]) {
                return;
            }

            settle(e, g.bank, 66, false, Act.READ);
            settle(e, g.third, 65, false, Act.READ);
            g.bank.hold(Items.PAPER, null);
            g.third.hold(Items.PAPER, null);
            reach(e, "Карты: к столу в столовой", "Стол", 66.5, 36.5, box);
            e.run(() -> {
                if (!in(e, box)) {
                    e.goal = null;
                    e.mutter(g.bank, "cards.no");
                    return;
                }

                e.then("садится", 160, null, () -> g.bank.settled() && g.third.settled());
                e.run(() -> {
                    e.goal = "Двадцать одно";
                    e.pose(bench(e, 66, true), 0.0F, EscortEntity.REST);
                }).pause(12);
                e.run(() -> deal(e, g));
                e.run(() -> {
                    e.goal = null;
                    g.bank.hold(null);
                    g.third.hold(null);
                    rise(e, 66, true);
                    if (g.got != 0) {
                        Colony.tell(p, g.got > 0 ? "За игрой выиграно " + g.got + " ₭ — на счёте." : "За игрой проиграно " + -g.got + " ₭.");
                    }
                });
            });
        });
        return e;
    }

    private static int draw(Event e, List<String> hand) {
        int v = DECK[e.p.getRandom().nextInt(DECK.length)];
        hand.add(CARDS[v]);
        e.sound(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.3F);
        return v;
    }

    private static void deal(Event e, Game g) {
        if (g.over) {
            return;
        }

        if (e.r.account < BET) {
            e.say(() -> g.bank, "cards.broke", 40);
            return;
        }

        g.round++;
        g.hand.clear();
        g.sum = draw(e, g.hand) + draw(e, g.hand);
        g.bank.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        OfficerEntity k = Colony.person(Life.KABAN, e.level);
        if (!g.raided && g.round > 1 && k != null && !Life.taken(k) && e.p.getRandom().nextInt(100) < (g.round == 2 ? 45 : 80)) {
            g.raided = true;
            raid(e, g, e.lend(Life.KABAN));
        }

        e.run(() -> turn(e, g));
    }

    private static void turn(Event e, Game g) {
        if (g.over) {
            return;
        }

        if (g.sum >= 21) {
            e.run(() -> open(e, g));
            return;
        }

        e.ask(() -> g.bank, 400, 1, () -> List.of(e.line("cards.turn"), "У вас " + g.sum + ": " + String.join(", ", g.hand) + ".", "Ставка " + BET + " ₭, на счёте " + e.r.account + " ₭. Партия " + g.round + "."), () -> List.of(
            Event.opt("Ещё карту", "Больше 21 — перебор.", () -> {
                e.run(() -> g.sum += draw(e, g.hand)).pause(14);
                e.run(() -> turn(e, g));
            }), Event.opt("Хватит", "Дед берёт себе до семнадцати.", () -> e.run(() -> open(e, g))), Event.opt("Туз из рукава", "Или выйдет ровно 21, или выйдете вы.", () -> e.run(() -> {
                if (e.p.getRandom().nextInt(100) < 45) {
                    g.sum = 21;
                    g.hand.add("туз из рукава");
                    e.sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.5F, 1.6F);
                    open(e, g);
                    return;
                }

                g.over = true;
                e.r.account -= BET;
                g.got -= BET;
                g.third.act(Act.CHEER);
                e.sound(SoundEvents.VILLAGER_NO, 1.0F, 0.8F);
                Life.rep(e.p, e.r, -9);
                e.say(() -> g.bank, "cards.cheat", 60);
            }))
        ));
    }

    /** Вскрылись: банк добирает и сравнивают. */
    private static void open(Event e, Game g) {
        List<String> his = new ArrayList<>();
        int[] sum = {0};
        boolean bust = g.sum > 21;
        while (!bust && sum[0] < 17) {
            sum[0] += draw(e, his);
        }

        int win = bust ? -1 : sum[0] > 21 || g.sum > sum[0] ? 1 : g.sum == sum[0] ? 0 : -1;
        e.r.account += win * BET;
        g.got += win * BET;
        Custody.dirty(e.p);
        e.sound(win > 0 ? SoundEvents.PLAYER_LEVELUP : win == 0 ? SoundEvents.UI_BUTTON_CLICK.value() : SoundEvents.VILLAGER_NO, 0.6F, win > 0 ? 1.5F : 1.0F);
        Colony.info(e.p, "У вас " + g.sum + (bust ? " — перебор" : ", у Деда " + sum[0] + (sum[0] > 21 ? " — перебор" : "")) + (win > 0 ? " · +" + BET + " ₭" : win == 0 ? " · ничья" : " · −" + BET + " ₭"), win > 0 ? ChatFormatting.GREEN : win == 0 ? ChatFormatting.YELLOW : ChatFormatting.RED);
        e.speak(g.bank, e.line(win > 0 ? "cards.win" : win == 0 ? "cards.draw" : "cards.lose"));
        if (g.round >= 4) {
            e.pause(44);
            e.say(() -> g.bank, "cards.end", 40);
            return;
        }

        e.pause(44);
        e.ask(() -> g.bank, 200, 1, () -> List.of("Ещё партию?", "На счёте " + e.r.account + " ₭."), () -> List.of(
            Event.opt("Раздавай", "Сейчас точно повезёт.", () -> e.run(() -> deal(e, g))), Event.opt("Хватит на сегодня", "Уйти вовремя — тоже искусство.", () -> e.mutter(g.bank, "cards.end"))
        ));
    }

    private static void raid(Event e, Game g, OfficerEntity k) {
        boolean[] hid = {false, false};
        e.run(() -> {
            e.mutter(g.third, "cards.alarm");
            e.goal = "ШУХЕР! Присядьте — спрячьте карты";
            e.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 1.0F, 0.7F);
            Scene.title(e.p, Component.literal("ШУХЕР!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Присядьте, чтобы спрятать карты"), 30);
            // из-за угла: времени ровно столько, чтобы сунуть карты в рукав
            k.act(Act.STAND);
            hid[1] = e.crouch();
        });
        e.then("шухер", 64, null, () -> {
            e.chase(k, 3.0, 1.5);
            boolean c = e.crouch();
            hid[0] |= c && !hid[1];
            hid[1] = c;
            if (hid[0]) {
                e.mode(EscortEntity.EAT);
            }

            return hid[0];
        });
        e.run(() -> {
            // спрятали или нет, а старые картёжники успели всегда
            for (OfficerEntity o : new OfficerEntity[]{g.bank, g.third}) {
                o.hold(Items.BOWL, null);
                o.act(Act.EAT);
            }

            e.goal = hid[0] ? "Мы просто едим. Да, пустую миску" : "Поздно!";
            Colony.info(e.p, hid[0] ? "Карты в рукаве" : "Карты на столе…", hid[0] ? ChatFormatting.GREEN : ChatFormatting.RED);
        });
        e.come(() -> k, 3.0, 1.6, 160);
        e.run(() -> {
            e.speak(k, e.line(hid[0] ? "cards.raid.ok" : "cards.raid.bad"));
            k.act(hid[0] ? Act.BACK : Act.TALK);
            if (!hid[0]) {
                g.over = true;
                e.r.account = Math.max(0, e.r.account - BET);
                g.got -= BET;
                Colony.bad(e.p, e.r, "азартные игры");
            }
        }).pause(56);
        e.run(() -> {
            e.giveBack(k);
            e.mode(EscortEntity.REST);
            e.goal = "Двадцать одно";
            for (OfficerEntity o : new OfficerEntity[]{g.bank, g.third}) {
                o.hold(Items.PAPER, null);
                o.act(Act.READ);
            }

            if (hid[0]) {
                Life.rep(e.p, e.r, 3);
                e.mutter(g.bank, "cards.phew");
            }
        }).pause(20);
    }

    // ------------------------------------------------------------------ зарядка

    private static final String[] MOVES = {"ПРИСЕЛИ!", "ПРЫЖОК!", "ЗАМРИ!"};
    private static final int[][] ROWS = {{66, 27}, {68, 28}, {72, 28}, {74, 27}, {67, 30}, {73, 30}};

    static Event drill(ServerPlayer p) {
        Event e = new Event(p, "зарядка");
        OfficerEntity b = e.lend(Life.BOYKO);
        if (b == null) {
            return null;
        }

        int[] box = {63, 21, 78, 32};
        // что велено, сколько осталось, засчитано, номер упражнения
        int[] s = {-1, 0, 0, 0};
        boolean[] key = {true, true, false};
        List<OfficerEntity> row = new ArrayList<>();
        e.run(() -> {
            Colony.tell(p, "«" + e.line("drill.start") + "» Десять упражнений: за чистую работу скостят срок.");
            e.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.2F, 1.8F);
            e.go(b, 70, 23, Direction.SOUTH, 1.3, Act.BACK);
            for (OfficerEntity o : crowd(e, 6)) {
                int[] at = ROWS[row.size()];
                row.add(o);
                e.go(o, at[0], at[1], Direction.NORTH, 1.35, Act.STAND);
            }
        });
        reach(e, "Зарядка на плацу", "Зарядка", 70.5, 26.5, box);
        e.run(() -> {
            if (!in(e, box)) {
                e.goal = null;
                Colony.tell(p, "Зарядку провели без вас.");
                e.mutter(b, "drill.late");
                return;
            }

            e.then("строятся", 160, null, () -> b.there() && row.stream().filter(OfficerEntity::there).count() >= Math.min(3, row.size()));
            e.run(() -> {
                e.goal = "Зарядка: повторяйте за командой";
                e.pose(Campus.at(e.server, 70.5, 1, 26.5), 180.0F, EscortEntity.STAND);
                Colony.info(p, "«Присели» — присядьте, «Прыжок» — прыгните, «Замри» — ничего не жмите", ChatFormatting.AQUA);
            }).pause(60);
            e.then("упражнения", 900, null, () -> exercise(e, b, row, s, key));
            e.run(() -> {
                e.goal = null;
                e.mode(EscortEntity.STAND);
                for (OfficerEntity o : row) {
                    o.act(Act.STAND);
                }

                if (s[2] >= 5) {
                    boolean good = s[2] >= 8;
                    boolean again = (e.r.marks & Colony.TRAINED) != 0;
                    e.speak(b, e.line(good ? "drill.good" : "drill.so"));
                    Life.rep(p, e.r, good ? 3 : 1);
                    if (!again) {
                        e.r.marks |= Colony.TRAINED;
                        Colony.less(p, e.r, good ? 25 : 10);
                    }

                    Colony.tell(p, "Зарядка: " + s[2] + " из 10." + (again ? " Второй раз за день срок не скашивают." : " Срок −" + (good ? 25 : 10) + " минут."));
                } else {
                    e.speak(b, e.line("drill.bad"));
                    LifeDay.pushups(e, 8, () -> b);
                }
            }).pause(30);
            e.run(e::letGo);
        });
        return e;
    }

    private static boolean exercise(Event e, OfficerEntity b, List<OfficerEntity> row, int[] s, boolean[] key) {
        boolean c = e.crouch();
        boolean j = e.jump();
        boolean down = c && !key[0];
        boolean up = j && !key[1];
        key[0] = c;
        key[1] = j;
        if (s[1] <= 0) {
            if (s[0] == 2 && !key[2]) {
                score(e, s, true);
            } else if (s[0] >= 0 && !key[2]) {
                score(e, s, false);
            }

            if (s[3] >= 10) {
                return true;
            }

            int was = s[0];
            s[0] = e.p.getRandom().nextInt(3);
            if (s[0] == was) {
                s[0] = (was + 1 + e.p.getRandom().nextInt(2)) % 3;
            }

            s[1] = 52 - s[3] * 2;
            s[3]++;
            key[2] = false;
            b.act(Act.TALK);
            b.bubble(e.line(s[0] == 0 ? "drill.sit" : s[0] == 1 ? "drill.jump" : "drill.still"), 40);
            e.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.0F, s[0] == 0 ? 0.9F : s[0] == 1 ? 1.5F : 1.2F);
            Scene.title(e.p, Component.literal(MOVES[s[0]]).withStyle(s[0] == 2 ? ChatFormatting.RED : ChatFormatting.YELLOW, ChatFormatting.BOLD), Component.literal(s[3] + " из 10"), 16);
            for (int i = 0; i < row.size(); i++) {
                // один всегда путает
                int k = i == s[3] % 5 && s[3] % 3 == 0 ? (s[0] + 1) % 3 : s[0];
                row.get(i).act(k == 0 ? Act.SQUAT : k == 1 ? Act.JACK : Act.ATTENTION);
                if (k != s[0]) {
                    e.mutter(row.get(i), "drill.oops");
                }
            }

            e.mode(EscortEntity.STAND);
            return false;
        }

        s[1]--;
        if (!key[2] && (down || up)) {
            // первое движение и есть ответ
            key[2] = true;
            e.mode(down ? EscortEntity.SQUAT : EscortEntity.JACK);
            score(e, s, down && s[0] == 0 || up && s[0] == 1);
        }

        return false;
    }

    private static void score(Event e, int[] s, boolean ok) {
        s[2] += ok ? 1 : 0;
        e.sound(ok ? SoundEvents.EXPERIENCE_ORB_PICKUP : SoundEvents.VILLAGER_NO, 0.5F, ok ? 1.4F : 1.0F);
        Colony.info(e.p, (ok ? "Есть! " : "Мимо. ") + s[2] + " из " + s[3], ok ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    // ------------------------------------------------------------------ картошка

    /** Наряд по кухне: шесть картофелин, на каждую — четыре движения ножом. */
    static Event potato(ServerPlayer p) {
        Event e = new Event(p, "картошка");
        OfficerEntity z = Colony.person(Life.ZHORA, e.level);
        int[] box = {63, 35, 78, 42};
        int[] s = {0, 0, 0};
        boolean[] held = {true};
        reach(e, "Наряд по кухне: садитесь за стол", "Картошка", 67.5, 40.6, box);
        e.run(() -> {
            if (!in(e, box)) {
                e.goal = null;
                e.r.marks &= ~Colony.DUTY;
                Colony.tell(p, "Картошка вас не дождалась.");
                return;
            }

            e.run(() -> {
                e.pose(bench(e, 67, false), 180.0F, EscortEntity.EAT);
                e.goal = "Картошка: жмите ПРЫЖОК · 0 из 6";
                Colony.info(p, "Каждое нажатие — одно движение ножом", ChatFormatting.AQUA);
            }).pause(20);
            e.then("чистит", 1200, null, () -> {
                boolean now = e.jump() || p.swinging && p.swingTime <= 1;
                boolean cut = now && !held[0];
                held[0] = now;
                s[2]++;
                if (!cut) {
                    return e.crouch() && s[2] > 60 || s[0] >= 6;
                }

                Vec3 v = bench(e, 67, false).add(0.0, 1.05, -0.85);
                e.level.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.POTATO)), v.x, v.y, v.z, 5, 0.12, 0.05, 0.12, 0.03);
                e.sound(SoundEvents.PUMPKIN_CARVE, 0.6F, 1.3F + 0.1F * s[1]);
                if (++s[1] >= 4) {
                    s[1] = 0;
                    s[0]++;
                    e.goal = "Картошка: жмите ПРЫЖОК · " + s[0] + " из 6";
                    e.sound(SoundEvents.ITEM_PICKUP, 0.6F, 0.8F);
                    if (z != null && s[0] % 2 == 0) {
                        e.mutter(z, "potato.zhora");
                    }
                }

                bar(e, "Картошка " + Math.min(6, s[0] + 1) + " из 6  ", s[1], 4, "", ChatFormatting.WHITE);
                return s[0] >= 6;
            });
            e.run(() -> {
                e.goal = null;
                rise(e, 67, false);
                if (s[0] >= 6) {
                    Colony.less(p, e.r, 30);
                    com.mavmavcat.domkredit.bank.BankService.give(p, new ItemStack(Items.BAKED_POTATO, 2));
                    e.speak(z, e.line("potato.end"));
                    Colony.tell(p, "Наряд выполнен: срок −30 минут и две печёные картошки.");
                } else {
                    Colony.tell(p, "Мешок не дочищен — не засчитано. До вечера можно вернуться.");
                    e.r.marks &= ~Colony.DUTY;
                }
            });
        });
        return e;
    }

    // ------------------------------------------------------------------ концерт

    /** Гитара: обычная палка с моделью гитары — в руках у людей, в сундуки не попадает. */
    static ItemStack guitar() {
        ItemStack s = new ItemStack(Items.STICK);
        s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("domkredit", "guitar"));
        return s;
    }

    static boolean guitar(ItemStack s) {
        Identifier m = s.get(DataComponents.ITEM_MODEL);
        return m != null && m.getPath().equals("guitar");
    }

    /** Аккорды по три ноты: Am, Dm, E, Am. */
    private static final int[][] CHORDS = {{3, 6, 10}, {8, 11, 15}, {10, 14, 17}, {3, 10, 15}};

    static Event song(ServerPlayer p) {
        Event e = new Event(p, "концерт");
        OfficerEntity l = e.lend(Life.LYOHA);
        if (l == null) {
            return null;
        }

        int[] box = {48, 22, 61, 31};
        String[] text = e.line("song").split("\\|");
        int[] s = {0, 0, 0};
        boolean[] held = {true, false};
        List<OfficerEntity> row = new ArrayList<>();
        int[][] seat = {{53, 26}, {58, 26}, {53, 24}, {58, 24}};
        e.run(() -> {
            Colony.tell(p, e.line("song.call"));
            l.settle(BlockPos.containing(Campus.at(e.server, 55.5, 1.1, 26.5)), Campus.at(e.server, 55.5, 1.0, 25.62), 0.0F, Act.GUITAR, 1.3);
            l.hold(null);
            l.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, guitar());
            for (OfficerEntity o : crowd(e, 4)) {
                int[] at = seat[row.size()];
                row.add(o);
                e.go(o, at[0], at[1], at[0] < 55 ? Direction.EAST : Direction.WEST, 1.3, Act.SQUAT);
            }
        });
        reach(e, "Лёха с гитарой у клумбы", "Концерт", 56.5, 23.5, box);
        e.run(() -> {
            if (!in(e, box)) {
                e.goal = null;
                Colony.tell(p, "Концерт прошёл без вас. Говорят, на бис звали дважды.");
                return;
            }

            e.onTap = q -> {
                LawData d = LawData.get(e.server);
                if (e.level.getBlockState(q).getBlock() instanceof StairBlock && e.esc == null && q.getX() - d.cx != 55) {
                    e.pose(Campus.at(e.server, q.getX() - d.cx + 0.5, 1.0, q.getZ() - d.cz + 0.62), 0.0F, EscortEntity.REST);
                    return true;
                }

                return false;
            };
            e.then("садится", 200, null, l::settled);
            e.run(() -> {
                e.goal = "Концерт: подпевайте — ПРЫЖОК на каждую ♪";
                e.speak(l, e.line("song.start"));
            }).pause(50);
            e.then("песня", text.length * 80 + 40, null, () -> sing(e, l, row, text, s, held));
            e.run(() -> {
                int all = text.length * 4;
                boolean good = s[1] * 10 >= all * 6;
                e.goal = null;
                e.onTap = null;
                l.act(Act.SIT);
                for (OfficerEntity o : row) {
                    o.act(Act.CHEER);
                    e.mutter(o, "song.crowd");
                }

                e.speak(l, e.line(good ? "song.good" : "song.end"));
                Life.rep(p, e.r, good ? 5 : 1);
                if ((e.r.marks & Colony.SANG) == 0) {
                    e.r.marks |= Colony.SANG;
                    Colony.less(p, e.r, good ? 25 : 10);
                    Colony.tell(p, (good ? "Подпели: " + s[1] + " из " + all + ". " : "") + "Срок −" + (good ? 25 : 10) + " минут: время пролетело.");
                }
            }).pause(46);
            e.run(() -> {
                if (e.esc != null) {
                    e.letGo();
                }
            });
        });
        return e;
    }

    private static boolean sing(Event e, OfficerEntity l, List<OfficerEntity> row, String[] text, int[] s, boolean[] held) {
        int t = s[0]++;
        int beat = t / 18;
        int in = t % 18;
        int line = beat / 4;
        if (line >= text.length) {
            return true;
        }

        if (in == 0) {
            Vec3 at = l.position().add(0.0, 1.0, 0.0);
            if (beat % 4 == 0) {
                l.bubble("♪ " + text[line].strip(), 70);
                com.mavmavcat.domkredit.ModChat.send(e.p, Component.literal("♪ " + text[line].strip()).withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
            }

            for (int k : CHORDS[line % 4]) {
                note(e, at, SoundEvents.NOTE_BLOCK_GUITAR.value(), k, 0.7F);
            }

            e.level.sendParticles(ParticleTypes.NOTE, at.x, at.y + 1.1, at.z, 1, 0.3, 0.1, 0.3, 1.0);
            held[1] = false;
            if (row.size() > 0 && beat % 7 == 5) {
                e.mutter(row.get(beat % row.size()), "song.crowd");
            }
        } else if (in % 6 == 0) {
            note(e, l.position(), SoundEvents.NOTE_BLOCK_GUITAR.value(), CHORDS[line % 4][in / 6 % 3] + 12 > 24 ? CHORDS[line % 4][in / 6 % 3] : CHORDS[line % 4][in / 6 % 3] + 12, 0.35F);
        }

        // окно широкое: полтакта после ноты — на телефоне палец не всегда успевает
        boolean open = in <= 11;
        if (in % 3 == 0) {
            Colony.info(e.p, (open ? held[1] ? "♪ есть ♪" : "♪ ♪ ♪" : "· · ·") + "   " + s[1] + " из " + text.length * 4, held[1] ? ChatFormatting.GREEN : open ? ChatFormatting.YELLOW : ChatFormatting.GRAY);
        }

        boolean now = e.jump() || e.p.swinging && e.p.swingTime <= 1;
        if (now && !held[0] && open && !held[1]) {
            held[1] = true;
            s[1]++;
            note(e, e.p.position(), SoundEvents.NOTE_BLOCK_PLING.value(), CHORDS[line % 4][beat % 3] + 6, 0.5F);
            e.level.sendParticles(ParticleTypes.NOTE, e.p.getX(), e.p.getY() + 2.1, e.p.getZ(), 1, 0.2, 0.1, 0.2, 1.0);
        }

        held[0] = now;
        if (e.esc != null && e.crouch()) {
            e.letGo();
        }

        return !in(e, new int[]{44, 18, 63, 33});
    }
}

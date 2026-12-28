package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.war.General;
import com.mavmavcat.domkredit.war.WarData;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Встречи двух президентов вживую: переговоры на поляне и рыбалка на мостках. Чем кончится — решает игрок. */
final class Summit {
    static final String TALKS = "встреча";
    static final String FISHING = "рыбалка";
    /** С какого расстояния видно, что гость приехал. */
    private static final double NEAR = 48.0;
    private static boolean told;

    private Summit() {
    }

    static void reset() {
        told = false;
    }

    private static RoadNet.Node node(MinecraftServer server, PresidentData d) {
        RoadNet net = RoadService.ready(server);
        if (net != null) {
            for (RoadNet.Node n : net.nodes) {
                if (n.fx == d.mx && n.fz == d.mz) {
                    return n;
                }
            }
        }

        return null;
    }

    /** Куда от дороги смотрит место: по этой оси строили мостки. */
    private static int[] axis(RoadNet.Node n) {
        int dx = n.fx - n.x;
        int dz = n.fz - n.z;
        return Math.abs(dx) >= Math.abs(dz) ? new int[]{dx < 0 ? -1 : 1, 0} : new int[]{0, dz < 0 ? -1 : 1};
    }

    /**
     * Точка на площадке, которую место построило само: по озеру — шаги по мосткам от берега к воде, в кемпинге — от костра к дороге.
     * Вокруг бывают и скала, и вода, поэтому дальше площадки никого не ставим.
     */
    private static Vec3 pad(MinecraftServer server, PresidentData d, double steps) {
        RoadNet.Node n = node(server, d);
        Vec3 c = new Vec3(d.mx + 0.5, d.my, d.mz + 0.5);
        if (n == null) {
            return c;
        }

        if (n.type == RoadNet.LAKE) {
            int[] u = axis(n);
            return c.add(u[0] * steps, 0.0, u[1] * steps);
        }

        double l = Math.max(1.0, Math.hypot(n.x - n.fx, n.z - n.fz));
        return c.add((n.x - n.fx) / l * steps, 0.0, (n.z - n.fz) / l * steps);
    }

    private static boolean lake(MinecraftServer server, PresidentData d) {
        RoadNet.Node n = node(server, d);
        return n != null && n.type == RoadNet.LAKE;
    }

    /** Где высадить президента: на берегу у мостков или на поляне со стороны дороги. */
    static Vec3 arrive(MinecraftServer server, PresidentData d) {
        return pad(server, d, lake(server, d) ? 1.0 : 6.5);
    }

    /** Где ждёт сосед. */
    static Vec3 host(MinecraftServer server, PresidentData d) {
        return pad(server, d, lake(server, d) ? 5.0 : 2.8);
    }

    static void second(MinecraftServer server, PresidentData d, long now) {
        if (d.meetAt <= 0L) {
            told = false;
            return;
        }

        ServerPlayer p = server.getPlayerList().getPlayer(d.who);
        if (p != null && Custody.event(p) instanceof Event e && (e.title.equals(TALKS) || e.title.equals(FISHING))) {
            return;
        }

        if (d.meetAt > now + 3L * President.DAY) {
            // часы перевели назад
            d.meetAt = now + 2400L;
            d.setDirty();
        }

        if (p != null && !told && now >= d.meetAt - 700L) {
            told = true;
            Guide.point(p, d.mx + 0.5, d.my, d.mz + 0.5, d.meetKind == 1 ? "Рыбалка" : "Встреча");
            President.tell(server, d, (d.meetKind == 1 ? "Скоро рыбалка" : "Скоро встреча") + ": «" + d.mname + "». Быстрее всего — кортежем.", true);
        }

        if (p != null && now >= d.meetAt - 2300L && p.level() == server.overworld() && Math.hypot(p.getX() - d.mx, p.getZ() - d.mz) < NEAR && !Custody.busy(p) && !p.isPassenger() && General.loaded(server.overworld(), d.mx, d.mz)
            && (Office.free(server.overworld(), net.minecraft.core.BlockPos.containing(arrive(server, d))) || now > d.meetAt + 1500L)) {
            if (d.meetKind == 1) {
                fishing(p, d);
            } else {
                talks(p, d);
            }
        } else if (now > d.meetAt + 3000L) {
            miss(server, d);
        }
    }

    static Vec3 debugSeat(MinecraftServer server, boolean pier) {
        PresidentData d = PresidentData.get(server);
        Vec3 c = new Vec3(d.mx + 0.5, d.my, d.mz + 0.5);
        RoadNet.Node n = node(server, d);
        if (n == null || !pier) {
            return Office.land(server.overworld(), arrive(server, d));
        }

        int[] u = axis(n);
        return c.add(u[1] * 1.0 + u[0] * 11.0, 0.0, -u[0] * 1.0 + u[1] * 11.0);
    }

    private static void miss(MinecraftServer server, PresidentData d) {
        boolean war = d.auto;
        boolean fish = d.meetKind == 1;
        d.meetAt = 0L;
        d.auto = false;
        d.trust(-12);
        if (war) {
            General.envoys(server);
        } else {
            General.post(server, fish ? "🎣 {pS} [pS:просидел/просидела] на мостках два часа [pS:один/одна]. Рыба была, соседа не было" : "🪑 На встрече президентов был только один президент. {pS}: «Я всё [pS:понял/поняла]»", true);
        }

        President.tell(server, d, war ? "Вы не приехали — говорили послы. Соседи обиделись." : "Вас ждали и не дождались. Доверие соседей упало.", true);
    }

    // ------------------------------------------------------------------ общие шаги

    /** Реплика-вопрос из файла: «Вопрос|ответ;число;число;что скажет|…». */
    static String[] quest(ServerPlayer p, String key) {
        return Lines.pick(p, key).split("\\|");
    }

    static void ask(Event s, java.util.function.Supplier<? extends ModNpc> who, String title, String key, Consumer<String[]> then) {
        String[][] q = new String[1][];
        Office.ask(s, who, title, 400, 0, () -> {
            q[0] = quest(s.p, key);
            return List.of(q[0][0]);
        }, () -> {
            List<Event.Option> l = new ArrayList<>();
            for (int i = 1; i < q[0].length; i++) {
                String[] a = q[0][i].split(";");
                l.add(Event.opt(a[0], "", () -> {
                    then.accept(a);
                    s.run(() -> s.speak(who.get(), a[3])).pause(50);
                }));
            }

            return l;
        });
    }

    private static final class Table {
        int score;
        int gain;
        OfficerEntity boss;
        final List<OfficerEntity> guards = new ArrayList<>();
        final List<OfficerEntity> press = new ArrayList<>();
        String name;
        boolean lost;
    }

    private static float yaw(Vec3 from, Vec3 to) {
        return (float)Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
    }

    private static OfficerEntity put(Event s, int skin, String name, Vec3 at, Vec3 look) {
        Vec3 v = Office.land(s.level, at);
        return s.actor(OfficerEntity.PUBLIC, skin, name, v, yaw(v, look));
    }

    private static Table gather(Event s, Vec3 c, Vec3 to, Vec3 boss, double wide) {
        Table t = new Table();
        t.name = General.enemy(s.server);
        Vec3 dir = new Vec3(to.x - c.x, 0.0, to.z - c.z);
        dir = dir.lengthSqr() < 1.0 ? new Vec3(0.0, 0.0, 1.0) : dir.normalize();
        Vec3 side = new Vec3(-dir.z, 0.0, dir.x);
        t.boss = put(s, General.lady(s.server) ? 57 : 56, t.name, boss, to);
        for (int k = -1; k <= 1; k += 2) {
            OfficerEntity g = put(s, 55, "Охрана Штайнбурга", c.subtract(dir.scale(4.0)).add(side.scale(k * 3.0 * wide)), to);
            if (g != null) {
                g.act(Act.GUARD);
                t.guards.add(g);
            }

            OfficerEntity f = put(s, k < 0 ? 27 + s.p.getRandom().nextInt(6) : 33 + s.p.getRandom().nextInt(6), k < 0 ? "Репортёр «Вестника»" : "Репортёр «Штайнбург-ТВ»", c.add(dir.scale(1.5)).add(side.scale(k * 5.0 * wide)), c);
            if (f != null) {
                f.hold(com.mavmavcat.domkredit.ModItems.PHONE);
                f.act(Act.FILM);
                t.press.add(f);
            }
        }

        s.every = () -> {
            for (OfficerEntity f : t.press) {
                f.lookAt(s.p.position());
                if (s.p.getRandom().nextInt(420) == 0 && !f.speaking()) {
                    s.mutter(f, "pres.press");
                    s.level.playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.SPYGLASS_USE, net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.7F);
                }
            }

            if (!t.lost && t.boss != null && s.p.distanceTo(t.boss) > 80.0) {
                // встал и ушёл: обида на всю неделю
                t.lost = true;
                s.skip();
                snub(s, t);
            }
        };
        return t;
    }

    private static void snub(Event s, Table t) {
        PresidentData d = PresidentData.get(s.server);
        d.meetAt = 0L;
        d.auto = false;
        d.trust(-14);
        General.met(s.server);
        General.post(s.server, "🚶 {pK} [pK:ушёл/ушла] посреди встречи. {pS} [pS:доел/доела] печенье за двоих", true);
        President.tell(s.server, d, "Вы ушли посреди разговора. Доверие соседей упало.", true);
    }

    private static void greet(Event s, Table t, boolean fish) {
        PresidentData d = PresidentData.get(s.server);
        s.then("ждёт гостя", 2400, null, () -> {
            t.boss.lookAt(s.p.position());
            return s.p.distanceTo(t.boss) < 11.0;
        });
        s.come(() -> t.boss, 2.0, 1.1, 260);
        boolean war = General.phase(s.server) >= WarData.ULTIMATUM;
        s.say(() -> t.boss, fish ? "pres.fish.hello" : war ? "pres.sum.hello.war" : d.trust >= 55 ? "pres.sum.hello.friend" : "pres.sum.hello", 60);
        Office.ask(s, () -> t.boss, t.name, 300, 2, () -> List.of(Lines.pick(s.p, "pres.sum.hand")), () -> List.of(Event.opt("Пожать руку", "Камеры уже наготове", () -> {
            t.score++;
            shake(s, t, 44);
        }), Event.opt("Обнять по-соседски", war ? "Смело" : "Тепло", () -> {
            boolean ok = d.trust >= 50;
            t.score += ok ? 2 : -1;
            shake(s, t, 24);
            s.say(() -> t.boss, ok ? "pres.sum.hug" : "pres.sum.nohug", 50);
        }), Event.opt("Просто кивнуть", "Руки в карманах", () -> {
            t.gain++;
            s.say(() -> t.boss, "pres.sum.nod", 50);
        })));
    }

    private static void shake(Event s, Table t, int ticks) {
        s.then("рукопожатие", ticks, () -> {
            t.boss.lookAt(s.p.position());
            t.boss.act(Act.SHAKE);
            s.p.swing(InteractionHand.MAIN_HAND, true);
            s.sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.8F, 0.9F);
            for (OfficerEntity f : t.press) {
                s.level.playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.SPYGLASS_USE, net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.6F);
            }
        }, () -> {
            if (s.age == 14 || s.age == 28) {
                s.p.swing(InteractionHand.MAIN_HAND, true);
            }

            return false;
        });
        s.run(() -> t.boss.act(Act.STAND));
    }

    private static void leave(Event s, Table t, String text) {
        s.run(() -> t.boss.act(Act.WAVE)).pause(36);
        s.run(() -> s.fade(text)).pause(24).run(() -> {
            for (ModNpc n : new ArrayList<>(s.cast)) {
                s.dismiss(n);
            }

            s.every = null;
        }).pause(6).run(s::show);
    }

    // ------------------------------------------------------------------ переговоры

    static void talks(ServerPlayer p, PresidentData d) {
        Event s = new Event(p, TALKS);
        MinecraftServer server = s.server;
        Vec3 c = host(server, d);
        // на мостках тесно: охрана остаётся на берегу, пресса — рядом
        Table t = lake(server, d) ? gather(s, pad(server, d, 0.0), pad(server, d, 2.0), c, 0.24) : gather(s, c, arrive(server, d), c, 1.0);
        if (t.boss == null) {
            return;
        }

        int phase = General.phase(server);
        String key = phase == WarData.WAR || phase == WarData.TRUCE ? "pres.sum.q.war" : phase == WarData.PEACE ? "pres.sum.q.peace" : "pres.sum.q.tense";
        greet(s, t, false);
        for (int i = 0; i < 3; i++) {
            s.run(() -> t.boss.act(Act.TALK));
            ask(s, () -> t.boss, t.name, key, a -> weigh(server, t, a));
        }

        s.run(() -> t.boss.act(Act.STAND));
        s.run(() -> result(s, t, phase));
        leave(s, t, "Кортеж Штайнбурга уезжает…");
        Custody.start(p, s);
    }

    /** Ответ на переговорах: жёсткий работает, только если соседям и правда тяжело. */
    private static void weigh(MinecraftServer server, Table t, String[] a) {
        int x = Integer.parseInt(a[1]);
        if (x < 0 && (General.strain(server, 1) > 0.3 || General.mood(server, 1) > 66)) {
            x = 1;
        }

        t.score += x;
        t.gain += Integer.parseInt(a[2]);
    }

    private static void result(Event s, Table t, int phase) {
        MinecraftServer server = s.server;
        PresidentData d = PresidentData.get(server);
        d.meetAt = 0L;
        d.auto = false;
        General.met(server);
        int sum = t.score + d.trust / 25 + General.mood(server, 1) / 40 + s.p.getRandom().nextInt(3);
        String key;
        String big;
        String small;
        if (phase == WarData.WAR || phase == WarData.TRUCE) {
            if (sum >= 9) {
                key = "pres.sum.peace";
                big = "МИР";
                small = "Подписали. Ручку просят вернуть";
                General.peace(server, t.gain > 2 ? 1 : t.gain < -2 ? 2 : 0);
                d.trust(14);
                d.rate(t.gain);
            } else if (sum >= 6) {
                key = "pres.sum.truce";
                big = "ПЕРЕМИРИЕ";
                small = "На двое суток. А там посмотрим";
                General.truce(server, 2, true);
                d.trust(8);
                d.rate(5 + t.gain);
            } else if (sum >= 4) {
                key = "pres.sum.spare";
                big = "ДОГОВОРЁННОСТЬ";
                small = "Двое суток не бить по энергетике и домам";
                General.spare(server, 2);
                d.trust(4);
                d.rate(3 + t.gain);
            } else if (sum >= 2) {
                key = "pres.sum.hush";
                big = "СУТКИ ТИШИНЫ";
                small = "Больше ни о чём не договорились";
                General.hush(server);
                d.rate(1 + t.gain);
            } else {
                key = "pres.sum.fail";
                big = "НЕ ДОГОВОРИЛИСЬ";
                small = "Зато печенье было вкусным";
                d.trust(-4);
                d.rate(t.gain - 2);
            }
        } else if (phase != WarData.PEACE) {
            if (sum >= 4) {
                key = "pres.sum.calm";
                big = "ВОЙНЫ НЕ БУДЕТ";
                small = "Войска возвращаются по домам";
                General.settle(server, "После встречи {pK} и {pS} стороны развели войска. Коза на границе снова одна", 55);
                d.trust(12);
                d.rate(6 + t.gain);
            } else {
                key = "pres.sum.fail";
                big = "НЕ ДОГОВОРИЛИСЬ";
                small = "Напряжение осталось";
                d.trust(-3);
                d.rate(t.gain - 2);
            }
        } else if (sum >= 5) {
            key = "pres.sum.deal";
            big = "ДРУЖБА И ТОРГОВЛЯ";
            small = "Отношения стали лучше";
            General.relations(server, 12);
            d.trust(10);
            d.money(150);
            d.rate(4 + t.gain);
        } else {
            key = "pres.sum.fail";
            big = "ПОГОВОРИЛИ";
            small = "И разошлись при своём";
            General.relations(server, sum >= 3 ? 3 : -4);
            d.trust(sum >= 3 ? 2 : -3);
            d.rate(t.gain);
        }

        s.say(() -> t.boss, key, 70);
        s.run(() -> {
            s.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6F, 1.1F);
            Scene.title(s.p, Component.literal(big).withStyle(ChatFormatting.GOLD), Component.literal(small), 60);
            General.post(server, "📸 Встреча президентов: «" + big.toLowerCase(java.util.Locale.ROOT) + "». " + small + ". Фото с рукопожатием — на первой полосе, с печеньем — на второй", true);
        }).pause(30);
    }

    // ------------------------------------------------------------------ рыбалка

    static void fishing(ServerPlayer p, PresidentData d) {
        Event s = new Event(p, FISHING);
        MinecraftServer server = s.server;
        RoadNet.Node n = node(server, d);
        if (n == null) {
            d.meetKind = 0;
            return;
        }

        int[] u = axis(n);
        Vec3 o = new Vec3(n.fx + 0.5, n.fy, n.fz + 0.5);
        java.util.function.BiFunction<Double, Double, Vec3> at = (a, b) -> o.add(-u[1] * a + u[0] * b, 0.0, u[0] * a + u[1] * b);
        Table t = gather(s, at.apply(0.0, 0.0), at.apply(0.0, 2.0), at.apply(0.0, 5.0), 0.24);
        if (t.boss == null) {
            return;
        }

        boolean war = General.phase(server) >= WarData.WAR;
        float out = yaw(Vec3.ZERO, new Vec3(u[0], 0.0, u[1]));
        greet(s, t, true);
        s.run(() -> t.boss.hold(Items.FISHING_ROD));
        s.then("на мостки", 500, null, () -> s.run(t.boss, at.apply(2.0, 12.0), 0.3, 1.0));
        s.run(() -> {
            t.boss.stand(t.boss.position(), out);
            t.boss.act(Act.FISH);
            if (!s.p.getInventory().contains(new ItemStack(Items.FISHING_ROD))) {
                BankService.give(s.p, new ItemStack(Items.FISHING_ROD));
                s.p.displayClientMessage(Component.literal("Вам выдали удочку. Подходите к краю мостков.").withStyle(ChatFormatting.AQUA), false);
            }
        });
        s.say(() -> t.boss, "pres.fish.come", 40);
        s.then("ждёт на мостках", 900, null, () -> s.p.distanceTo(t.boss) < 5.5);
        int[] fish = new int[2];
        for (int i = 0; i < 4; i++) {
            bite(s, t, fish);
            if (i < 3) {
                ask(s, () -> t.boss, t.name, war ? "pres.fish.q.war" : "pres.fish.q", a -> weigh(server, t, a));
                s.run(() -> {
                    t.boss.look(out, 12.0F);
                    t.boss.act(Act.FISH);
                });
            }
        }

        s.run(() -> {
            long day = President.today(server);
            d.meetAt = 0L;
            d.auto = false;
            d.done(PresidentData.FISH, day);
            General.met(server);
            d.trust(8 + Math.max(-6, t.score * 2) + (fish[0] <= fish[1] ? 2 : 0));
            d.rate(3 + t.gain);
            General.relations(server, 5 + Math.max(-4, t.score));
            boolean quiet = war && t.score >= 4;
            if (quiet) {
                General.truce(server, 1, d.trust >= 60);
            }

            t.boss.act(Act.STAND);
            t.boss.hold(null);
            s.say(() -> t.boss, fish[0] > fish[1] ? "pres.fish.lost" : fish[0] < fish[1] ? "pres.fish.won" : "pres.fish.draw", 60);
            s.run(() -> {
                Scene.title(s.p, Component.literal("Рыбалка: " + fish[0] + " : " + fish[1]).withStyle(ChatFormatting.AQUA), Component.literal(quiet ? "И сутки перемирия впридачу" : "Доверие соседей выросло"), 60);
                General.post(server, "🎣 {pK} — " + fish[0] + ", {pS} — " + fish[1] + ". " + (quiet ? "Под уху договорились о сутках тишины" : fish[0] > fish[1] ? "Сосед требует пересчёта рыбы" : "{pK} [pK:уверяет/уверяет], что [pK:поддавался/поддавалась]"), true);
            }).pause(30);
        });
        leave(s, t, "Уха доедена, пора и порулить…");
        Custody.start(p, s);
    }

    /** Поклёвка: поплавок ныряет — прыжок или взмах рукой, и рыба ваша. */
    private static void bite(Event s, Table t, int[] fish) {
        s.then("ждём поклёвку", 60 + s.p.getRandom().nextInt(80), () -> s.p.displayClientMessage(Component.literal("Тихо. Поплавок стоит…").withStyle(ChatFormatting.GRAY), true), () -> false);
        boolean[] got = new boolean[2];
        s.then("клюёт", 34, () -> {
            got[1] = s.p.swinging || s.jump();
            s.sound(SoundEvents.FISHING_BOBBER_SPLASH, 0.7F, 1.0F);
            Scene.title(s.p, Component.literal("КЛЮЁТ!").withStyle(ChatFormatting.AQUA), Component.literal("Прыжок или взмах — подсекай!"), 24);
        }, () -> {
            boolean now = s.p.swinging || s.jump();
            got[0] |= now && !got[1] && s.age > 2;
            got[1] &= now;
            return got[0];
        });
        s.run(() -> {
            boolean his = s.p.getRandom().nextInt(100) < 48;
            if (got[0]) {
                fish[0]++;
                BankService.give(s.p, new ItemStack(s.p.getRandom().nextInt(3) == 0 ? Items.SALMON : Items.COD));
                s.sound(SoundEvents.FISHING_BOBBER_RETRIEVE, 0.8F, 1.1F);
            }

            if (his) {
                fish[1]++;
            }

            s.p.displayClientMessage(Component.literal((got[0] ? "Есть! " : "Сорвалась. ") + "Счёт " + fish[0] + " : " + fish[1]).withStyle(got[0] ? ChatFormatting.GREEN : ChatFormatting.GRAY), true);
            s.say(() -> t.boss, got[0] ? "pres.fish.got" : his ? "pres.fish.mine" : "pres.fish.none", 44);
        });
    }
}

package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.rail.CityFront;
import com.mavmavcat.domkredit.rail.CityNpcEntity;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.war.General;
import com.mavmavcat.domkredit.war.WarData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Узнают на улице: машут, снимают, отворачиваются, подходят с вопросом. Отдельно — вход в кафе Штайнбурга. И охрана за спиной. */
final class Fame {
    private static final Map<UUID, Long> MET = new HashMap<>();
    private static final Map<Integer, Long> SERVED = new HashMap<>();
    private static final List<OfficerEntity> GUARD = new ArrayList<>();
    private static final Vec3[] GOAL = new Vec3[2];
    /** Гости кафе, которых подсадили ради полного зала. */
    private static final List<OfficerEntity> EXTRA = new ArrayList<>();
    private static int extraAt;
    private static boolean escort;
    private static boolean wait;
    private static int nextAsk;
    private static int saluted;

    private Fame() {
    }

    static void reset() {
        MET.clear();
        SERVED.clear();
        GUARD.clear();
        EXTRA.clear();
        escort = wait = false;
        nextAsk = saluted = 0;
    }

    static void tick(MinecraftServer server, int t) {
        ServerPlayer p = server.getPlayerList().getPlayers().stream().filter(President::is).findFirst().orElse(null);
        if (p == null || !p.isAlive()) {
            clear();
            leave();
            return;
        }

        if (t % 20 == 9 && !EXTRA.isEmpty() && (p.level() != server.overworld() || CityFront.cafeAt(p.getX(), p.getZ()) != extraAt && EXTRA.get(0).distanceTo(p) > 14.0F)) {
            leave();
        }

        guard(p, t);
        if (t % 10 != 4 || p.isPassenger() || p.isInvisible() || p.isSpectator() || Custody.busy(p) || p.level() != server.overworld()) {
            return;
        }

        cafe(p);
        if (t > saluted) {
            for (ModNpc n : p.level().getEntitiesOfClass(ModNpc.class, p.getBoundingBox().inflate(6.0), e -> !e.isPuppet() && !e.speaking() && (e instanceof OfficerEntity o && o.role() <= OfficerEntity.SOLDIER || e instanceof com.mavmavcat.domkredit.entity.PoliceEntity) && e.hasLineOfSight(p))) {
                if (!Country.away(p)) {
                    n.gesture(Act.SALUTE, 46, null);
                    n.bubble(Lines.pick(p, "pres.salute"));
                    saluted = t + 500;
                    break;
                }
            }
        }

        if (t > nextAsk && !Custody.busy(p)) {
            boolean first = nextAsk == 0;
            nextAsk = t + 1600 + p.getRandom().nextInt(1800);
            if (!first) {
                List<ModNpc> l = Street.people(p, 9.0);
                l.removeIf(n -> n instanceof CityNpcEntity c && c.role() != CityNpcEntity.RESIDENT || n.speaking() || !n.hasLineOfSight(p) || Math.abs(n.getY() - p.getY()) > 1.5);
                if (!l.isEmpty()) {
                    question(p, l.get(p.getRandom().nextInt(l.size())));
                }
            }
        }
    }

    // ------------------------------------------------------------------ улица

    /** Как к нему относятся там, где он сейчас: 0 — любят, 1 — просто узнали, 2 — не рады. */
    static int mood(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        PresidentData d = PresidentData.get(server);
        if (!Country.away(p)) {
            return d.rating >= 62 ? 0 : d.rating >= 34 ? 1 : 2;
        }

        int phase = General.phase(server);
        return phase == WarData.WAR || phase == WarData.ULTIMATUM || d.trust < 20 ? 2 : phase == WarData.PEACE && d.trust >= 52 ? 0 : 1;
    }

    static void street(ServerPlayer p, int now) {
        long half = p.level().getGameTime() / 6000L;
        int mood = mood(p);
        boolean away = Country.away(p);
        String key = (away ? "pres.de." : "pres.hi.") + (mood == 0 ? "love" : mood == 1 ? "ok" : "bad");
        for (ModNpc n : Street.people(p, 9.0)) {
            boolean clerk = n instanceof CityNpcEntity c && c.role() != CityNpcEntity.RESIDENT;
            if (n.speaking() || MET.getOrDefault(n.getUUID(), -1L) == half || !n.hasLineOfSight(p)) {
                continue;
            }

            MET.put(n.getUUID(), half);
            RandomSource r = p.getRandom();
            if (!clerk) {
                n.gape(p, mood == 2 ? 50 : 90);
                if (mood < 2 && r.nextInt(5) < 3) {
                    n.gesture(Act.FILM, 90, ModItems.PHONE);
                } else {
                    n.gesture(mood == 0 ? Act.CHEER : mood == 1 ? Act.WAVE : r.nextBoolean() ? Act.CROSSED : Act.POINT, 60, null);
                }
            }

            if (!Street.quiet(p, now)) {
                Street.say(p, n, key, now, 40);
                return;
            }
        }

        if (MET.size() > 400) {
            MET.clear();
        }
    }

    /** Человек подошёл с вопросом: ответ слышат и другие. */
    static void question(ServerPlayer p, ModNpc n) {
        MinecraftServer server = p.level().getServer();
        boolean away = Country.away(p);
        String key = !away ? "pres.ask.home" : General.phase(server) == WarData.WAR || General.phase(server) == WarData.TRUCE ? "pres.ask.de.war" : "pres.ask.de";
        Event s = new Event(p, "вопрос");
        s.then("подходит", 110, () -> n.approach(p, 1.9, 900), () -> n.distanceTo(p) < 2.6);
        s.run(() -> {
            if (n.distanceTo(p) > 7.0F) {
                s.skip();
            }
        });
        String name = n.hasCustomName() ? n.getCustomName().getString() : "Житель";
        Summit.ask(s, () -> n, name, key, a -> {
            PresidentData d = PresidentData.get(server);
            int x = Integer.parseInt(a[1]);
            int y = Integer.parseInt(a[2]);
            if (away) {
                d.trust(x);
                General.relations(server, y);
            } else {
                d.rate(x);
                d.money(y);
            }
        });
        s.run(() -> n.gape(p, 10));
        Custody.start(p, s);
    }

    // ------------------------------------------------------------------ кафе в Штайнбурге

    private static void cafe(ServerPlayer p) {
        if (!Country.away(p)) {
            return;
        }

        int id = CityFront.cafeAt(p.getX(), p.getZ());
        long now = p.level().getGameTime();
        if (id < 0 || p.level().canSeeSky(p.blockPosition().above()) || SERVED.getOrDefault(id, -99999L) > now - 6000L) {
            return;
        }

        SERVED.put(id, now);
        enter(p, id);
    }

    /** Дверь звякнула, вошёл президент Кредитограда — и весь зал это увидел. */
    static void enter(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        ServerLevel level = server.overworld();
        PresidentData d = PresidentData.get(server);
        int mood = mood(p);
        String m = mood == 0 ? "love" : mood == 1 ? "ok" : "bad";
        Event s = new Event(p, "кафе");
        List<ModNpc> room = new ArrayList<>(level.getEntitiesOfClass(CityNpcEntity.class, p.getBoundingBox().inflate(14.0, 3.0, 14.0), n -> CityFront.cafeAt(n.getX(), n.getZ()) == id && !n.isPassenger()));
        List<ModNpc> guests = new ArrayList<>(room);
        ModNpc[] host = new ModNpc[1];
        for (ModNpc n : room) {
            if (n instanceof CityNpcEntity c && c.role() == CityNpcEntity.SERVICE) {
                host[0] = n;
                guests.remove(n);
            }
        }

        // пустой зал — не зал: сажаем ещё несколько человек
        List<Vec3> free = CityFront.room(level, id);
        Collections.shuffle(free);
        for (Vec3 v : free) {
            if (guests.size() >= 5) {
                break;
            }

            double q = Math.hypot(v.x - p.getX(), v.z - p.getZ());
            if (q < 2.4 || q > 11.0 || Math.abs(v.y - p.getY()) > 1.2 || guests.stream().anyMatch(g -> g.position().distanceTo(v) < 1.6) || host[0] != null && host[0].position().distanceTo(v) < 1.6) {
                continue;
            }

            boolean lady = p.getRandom().nextBoolean();
            OfficerEntity o = s.actor(OfficerEntity.PUBLIC, (lady ? 33 : 27) + p.getRandom().nextInt(6), lady ? "Гостья" : "Гость", v, p.getRandom().nextInt(360));
            if (o != null) {
                o.hold(p.getRandom().nextBoolean() ? Items.COOKIE : Items.PUMPKIN_PIE);
                o.act(Act.EAT);
                guests.add(o);
            }
        }

        if (guests.isEmpty()) {
            return;
        }

        ModNpc loud = guests.get(0);
        s.run(() -> s.sound(SoundEvents.NOTE_BLOCK_BELL.value(), 0.7F, 1.6F)).pause(12);
        s.run(() -> {
            // тишина. Вилка упала
            s.sound(mood == 2 ? SoundEvents.CHAIN_FALL : SoundEvents.VILLAGER_AMBIENT, 0.8F, 1.4F);
            int i = 0;
            for (ModNpc g : guests) {
                turn(g, p);
                int k = i++;
                if (k > 0) {
                    pose(g, mood == 2 ? Act.CROSSED : mood == 0 ? k % 2 == 0 ? Act.CHEER : Act.FILM : k % 2 == 0 ? Act.STAND : Act.FILM);
                }
            }
        }).pause(26);
        s.run(() -> loud.bubble(Lines.pick(p, "pres.cafe.see." + m))).pause(44);
        if (guests.size() > 1) {
            s.run(() -> guests.get(1).bubble(Lines.pick(p, "pres.cafe.whisper." + m))).pause(44);
        }

        s.run(() -> {
            ModNpc h = host[0] != null ? host[0] : guests.get(guests.size() - 1);
            turn(h, p);
            h.sayTo(p, Lines.pick(p, "pres.cafe.host." + m));
            if (mood == 0) {
                BankService.give(p, new ItemStack(Items.PUMPKIN_PIE));
                s.sound(SoundEvents.ITEM_PICKUP, 0.6F, 1.0F);
            } else if (mood == 1) {
                BankService.give(p, new ItemStack(Items.COOKIE, 2));
            }
        }).pause(60);
        s.run(() -> {
            if (loud instanceof OfficerEntity o && o.isPuppet()) {
                o.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                o.act(Act.STAND);
            } else {
                loud.approach(p, 2.0, 900);
            }
        });
        s.then("встал из-за стола", 90, null, () -> loud instanceof OfficerEntity o && o.isPuppet() ? s.run(o, p.position(), 2.0, 0.9) : loud.distanceTo(p) < 2.8F);
        String name = loud.hasCustomName() ? loud.getCustomName().getString() : "Гость";
        int[] sum = new int[1];
        Summit.ask(s, () -> loud, name, "pres.cafe.q." + (mood == 2 ? "bad" : "love"), a -> {
            int x = Integer.parseInt(a[1]);
            sum[0] = x;
            d.trust(x);
            General.relations(server, Integer.parseInt(a[2]));
        });
        s.run(() -> {
            for (ModNpc g : guests) {
                pose(g, sum[0] > 2 ? Act.CHEER : sum[0] < 0 ? Act.POINT : Act.WAVE);
            }

            int k = guests.size() > 2 ? 2 : 0;
            guests.get(k).bubble(Lines.pick(p, sum[0] > 2 ? "pres.cafe.end.good" : sum[0] < 0 ? "pres.cafe.end.bad" : "pres.cafe.end"));
            s.sound(sum[0] > 2 ? SoundEvents.VILLAGER_CELEBRATE : sum[0] < 0 ? SoundEvents.VILLAGER_NO : SoundEvents.VILLAGER_YES, 1.0F, 1.0F);
            if (d.fresh(PresidentData.CAFE, President.today(server))) {
                d.done(PresidentData.CAFE, President.today(server));
                General.post(server, sum[0] > 2 ? "☕ {pK} [pK:зашёл/зашла] в кафе {Sа}. Весь зал аплодировал, кофе остыл" : sum[0] < 0 ? "☕ {pK} в кафе {Sа}: разговор вышел громким, официант — в подсобку" : "☕ {pK} в кафе {Sа}: [pK:пил/пила] кофе, [pK:отвечал/отвечала] на вопросы. Чаевые [pK:оставил/оставила]", true);
            }
        }).pause(110);
        // дальше можно заказывать и ехать куда угодно, а гости доедают, пока он не выйдет
        s.run(() -> {
            for (ModNpc g : new ArrayList<>(s.cast)) {
                if (g instanceof OfficerEntity o) {
                    o.hold(Items.COOKIE);
                    o.act(o == loud ? Act.PHONE : Act.EAT);
                    EXTRA.add(o);
                }
            }

            s.cast.clear();
            extraAt = id;
        });
        Custody.start(p, s);
    }

    private static void turn(ModNpc n, ServerPlayer p) {
        if (n.isPuppet()) {
            n.lookAt(p.position());
        } else {
            n.gape(p, 260);
        }
    }

    private static void pose(ModNpc n, int act) {
        if (n.isPuppet()) {
            if (act == Act.FILM && n instanceof OfficerEntity o) {
                o.hold(ModItems.PHONE);
            }

            n.act(act);
        } else if (!(n instanceof CityNpcEntity c) || c.role() == CityNpcEntity.RESIDENT) {
            n.gesture(act, 90, act == Act.FILM ? ModItems.PHONE : null);
        }
    }

    // ------------------------------------------------------------------ охрана

    /** Двое в чёрном: выходят из машины вместе с президентом и идут следом. */
    static void escort() {
        escort = true;
        wait = false;
    }

    static void dismiss() {
        escort = false;
        clear();
        leave();
    }

    /** Подсаженные гости расходятся, когда на них уже никто не смотрит. */
    private static void leave() {
        for (OfficerEntity g : EXTRA) {
            g.discard();
        }

        EXTRA.clear();
    }

    private static void clear() {
        for (OfficerEntity g : GUARD) {
            g.discard();
        }

        GUARD.clear();
    }

    private static void guard(ServerPlayer p, int t) {
        GUARD.removeIf(g -> !g.isAlive() || g.isRemoved());
        if (!escort) {
            return;
        }

        ServerLevel level = p.level().getServer().overworld();
        if (p.level() != level || p.isPassenger() || p.isSleeping() || p.isSpectator() || p.getAbilities().flying || LawService.jailed(p) || Visit.on(p)) {
            // едут следом в другой машине
            clear();
            return;
        }

        if (GUARD.size() < 2) {
            if (t % 30 == 0 && p.onGround()) {
                int k = GUARD.size();
                double a = Math.toRadians(p.getYRot() + 180.0 + (k == 0 ? 38.0 : -38.0));
                Vec3 v = Walk.beside(level, p.position(), new Vec3(-Math.sin(a) * 2.6, 0.0, Math.cos(a) * 2.6));
                OfficerEntity g = ModEntities.OFFICER.create(level, EntitySpawnReason.EVENT);
                if (g != null) {
                    g.setup(OfficerEntity.PUBLIC, 55, k == 0 ? "Охрана · Тихон" : "Охрана · Гром", BlockPos.containing(v), p.getYRot());
                    g.snapTo(v.x, v.y, v.z, p.getYRot(), 0.0F);
                    g.puppet();
                    level.addFreshEntity(g);
                    GUARD.add(g);
                    GOAL[k] = v;
                }
            }

            return;
        }

        for (int i = 0; i < 2; i++) {
            OfficerEntity g = GUARD.get(i);
            double far = g.distanceTo(p);
            if (far > 26.0) {
                g.discard();
                continue;
            }

            if (wait || GOAL[i] == null) {
                GOAL[i] = g.position();
            } else if (t % 8 == i * 4 && far > 3.2) {
                double a = Math.toRadians(p.getYRot() + 180.0 + (i == 0 ? 38.0 : -38.0));
                GOAL[i] = Walk.beside(level, p.position(), new Vec3(-Math.sin(a) * 2.2, 0.0, Math.cos(a) * 2.2));
            }

            if (g.position().distanceTo(GOAL[i]) > 0.15) {
                g.act(Act.STAND);
                Walk.toward(g, GOAL[i], far > 8.0 ? 0.36 : 0.22);
            } else if (t % 60 == i * 30) {
                g.act(Act.GUARD);
                g.look(p.getYRot() + (i == 0 ? 70.0F : -70.0F) + p.getRandom().nextInt(40) - 20, 0.0F);
            }
        }
    }

    /** Поговорить с охраной: подождать, идти, отпустить. */
    static Menu menu(ServerPlayer p, OfficerEntity npc) {
        if (!GUARD.contains(npc)) {
            return null;
        }

        Office.Board b = new Office.Board(p, new Menu(npc));
        b.line(Lines.pick(p, "pres.bodyguard"));
        b.act(wait ? "Идём" : "Подождите здесь", "", true, () -> {
            wait = !wait;
            return "!" + (wait ? "Стоим." : "Идём.");
        });
        b.act("На сегодня свободны", "Вернутся со следующим кортежем.", true, () -> {
            dismiss();
            return "!";
        });
        b.menu.leave("Отойти");
        return Office.keep(p, b);
    }

    static int debugGuards() {
        return GUARD.size();
    }
}

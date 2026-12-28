package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.taxi.TaxiService;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

/**
 * Наряд: едет по дороге с мигалкой, двое выходят, приказывают поднять руки, а если побежишь — догоняют.
 * Кто приедет, решает дело (Crime.danger): с мелочью приходит вежливый участковый, за две статьи берут жёстко и бьют током
 * бегущего, а за три следом идёт чёрный фургон с группой захвата. Тот же порядок у пешего наряда и у полиции Штайнбурга.
 */
final class Patrol {
    private static final Map<UUID, Patrol> ALL = new HashMap<>();
    /** Сколько надо простоять смирно, чтобы это сочли сдачей. */
    private static final int CALM = 34;
    private static final String[][] TITLE = {
        {"ПОЛИЦИЯ", "Остановитесь, есть разговор. Руки — на виду."},
        {"РУКИ ЗА ГОЛОВУ!", "Замрите или присядьте. Побежите — будет хуже."},
        {"РУКИ! НА КОЛЕНИ!", "Дело толстое, шутить не будут. Замрите или присядьте."},
        {"ЛЕЖАТЬ! РАБОТАЕТ СПЕЦНАЗ", "Не двигайтесь. Совсем не двигайтесь."},
    };
    private final ServerLevel level;
    private final UUID who;
    private final int danger;
    private PatrolCarEntity car;
    private final List<PoliceEntity> cops = new ArrayList<>();
    /** Группа захвата и её фургон: едет следом, останавливается чуть раньше. */
    private final List<PoliceEntity> squad = new ArrayList<>();
    private PatrolCarEntity van;
    private List<Vec3> vanWay = List.of();
    private int vanIn = -1;
    private boolean vanOut;
    private boolean out;
    private int age;
    private int ordered = -1;
    private int calm;
    private int run;
    private int zap;
    private boolean fled;
    /** Видели своими глазами: бегут сразу. */
    private boolean hot;
    /** Полиция Штайнбурга ищет по запросу: не наша машина, не наш участок. */
    private boolean foreign;
    /** Взяли прямо на границе: по какую сторону шлагбаума он стоит — неважно. */
    private Vec3 post;
    private Vec3 last;
    /** Сирена: сколько тактов бегут к машине. */
    private int back;

    private Patrol(ServerPlayer p, int danger) {
        this.level = p.level();
        this.who = p.getUUID();
        this.danger = danger;
    }

    /** Дело кончилось: идут к машине, садятся и уезжают. */
    private record Going(PatrolCarEntity car, List<PoliceEntity> men, int[] age) {
    }

    private static final List<Going> GOING = new ArrayList<>();

    static void reset() {
        ALL.clear();
        GOING.clear();
    }

    static boolean active(UUID who) {
        return ALL.containsKey(who);
    }

    static String debug(UUID who) {
        Patrol a = ALL.get(who);
        return a == null ? "нет" : (a.car == null ? "пешком" : a.out ? "вышли" : "едут, осталось " + Math.round(a.car.left())) + ", строгость " + a.danger + (a.van == null ? "" : ", фургон" + (a.vanOut ? " здесь" : ""))
            + ", приказ " + a.ordered + ", смирно " + a.calm + ", бегство " + a.run;
    }

    static RoadNet.Node station(MinecraftServer server) {
        for (RoadNet.Node n : RoadNet.get(server).nodes) {
            if (n.type == RoadNet.POLICE) {
                return n;
            }
        }

        return null;
    }

    // ------------------------------------------------------------------ вызов

    private PatrolCarEntity car(ServerPlayer p, List<Vec3> way, double top, boolean riot) {
        PatrolCarEntity c = ModEntities.PATROL_CAR.create(this.level, EntitySpawnReason.EVENT);
        if (c == null) {
            return null;
        }

        c.look(riot ? 2 : 0);
        c.drive(way, top, true);
        c.siren(this.danger > 0);
        this.level.addFreshEntity(c);
        int k = p.getRandom().nextInt(PoliceEntity.NAMES.length);
        for (int i = 0; i < (riot ? 3 : 2); i++) {
            PoliceEntity o = this.man(p, k + i, riot);
            if (o != null) {
                o.setPos(c.position());
                this.level.addFreshEntity(o);
                o.startRiding(c, true, true);
                (riot ? this.squad : this.cops).add(o);
            }
        }

        return c;
    }

    private PoliceEntity man(ServerPlayer p, int k, boolean riot) {
        PoliceEntity c = ModEntities.POLICE.create(this.level, EntitySpawnReason.EVENT);
        if (c != null) {
            name(c, k, riot, this.foreign);
            c.after(p);
        }

        return c;
    }

    static void name(PoliceEntity c, int k, boolean riot, boolean foreign) {
        if (riot) {
            c.setup("Спецназ", PoliceEntity.SQUAD[Math.floorMod(k, PoliceEntity.SQUAD.length)], PoliceEntity.RIOT);
        } else if (foreign) {
            c.setup("Вахмистр", PoliceEntity.ABROAD[Math.floorMod(k, PoliceEntity.ABROAD.length)], PoliceEntity.POLIZEI);
        } else {
            c.setup(PoliceEntity.NAMES[Math.floorMod(k, PoliceEntity.NAMES.length)]);
        }
    }

    private void walk(ServerPlayer p, int n, boolean riot) {
        int k = p.getRandom().nextInt(PoliceEntity.NAMES.length);
        for (int i = 0; i < n; i++) {
            PoliceEntity c = ModNpc.spawn(ModEntities.POLICE, p, this.foreign ? null : LawService.streetDoor(p));
            if (c != null) {
                name(c, k + i, riot, this.foreign);
                (riot ? this.squad : this.cops).add(c);
            }
        }
    }

    static void send(ServerPlayer p, boolean again) {
        Patrol a = new Patrol(p, Crime.danger(Custody.rec(p)));
        List<Vec3> way = a.road(p);
        if (way.size() < 2) {
            way = a.field(p);
        }

        if (way.size() >= 2) {
            a.car = a.car(p, way, a.danger == 0 ? 0.55 : 0.75, false);
        }

        String n = String.valueOf(1 + Crime.also(Custody.rec(p)).size());
        if (a.car != null) {
            if (a.danger >= 3) {
                a.vanWay = RoadRide.head(way, Math.max(6.0, RoadRide.length(way) - 7.5));
                a.vanIn = 32;
            }

            ModChat.send(p, LawService.police(Lines.pick(p, a.danger == 0 ? "patrol.soft" : a.danger == 2 ? "patrol.hard" : a.danger >= 3 ? "patrol.squad" : again ? "patrol.again" : "patrol.come", "n", n)));
        } else {
            a.walk(p, 2, false);
            if (a.danger >= 3) {
                a.walk(p, 2, true);
                a.vanOut = true;
            }

            a.out = true;
            ModChat.send(p, LawService.police(Lines.pick(p, a.danger >= 3 ? "patrol.squad.foot" : again ? "patrol.again.foot" : "patrol.foot", "n", n)));
            p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 0.5F);
        }

        if (!a.cops.isEmpty()) {
            ALL.put(p.getUUID(), a);
        } else if (a.car != null) {
            a.car.discard();
        }
    }

    /** Полиция Штайнбурга пришла по запросу: пешком, вдвоём, без сирены. */
    static boolean abroad(ServerPlayer p) {
        Patrol a = new Patrol(p, Math.min(2, Crime.danger(Custody.rec(p))));
        a.foreign = true;
        a.out = true;
        a.walk(p, 2, false);
        if (a.cops.isEmpty()) {
            return false;
        }

        ALL.put(p.getUUID(), a);
        return true;
    }

    /** Паспортный контроль узнал: двое подходят тут же. */
    static boolean post(ServerPlayer p) {
        Patrol a = new Patrol(p, Math.max(1, Crime.danger(Custody.rec(p))));
        a.out = true;
        a.post = p.position();
        a.walk(p, 2, false);
        if (a.cops.isEmpty()) {
            return false;
        }

        Custody.rec(p).nextPatrol = Math.max(Custody.rec(p).nextPatrol, LawService.now(p.level().getServer()) + 600L);
        ALL.put(p.getUUID(), a);
        return true;
    }

    /** Напали на того, кто сам не бегает (дежурный, солдат на посту): к нему выбегают двое. */
    static void help(ServerPlayer p, ModNpc cop) {
        List<PoliceEntity> men = new ArrayList<>();
        boolean foreign = Country.away(p);
        int k = p.getRandom().nextInt(PoliceEntity.NAMES.length);
        for (int i = 0; i < 2; i++) {
            PoliceEntity c = ModEntities.POLICE.create(p.level(), EntitySpawnReason.EVENT);
            if (c == null) {
                continue;
            }

            Vec3 off = p.position().subtract(cop.position());
            Vec3 at = Walk.beside(p.level(), cop.position(), new Vec3(-off.x, 0.0, -off.z).normalize().scale(1.4 + i * 0.9));
            name(c, k + i, false, foreign);
            c.snapTo(at.x, at.y, at.z, cop.getYRot(), 0.0F);
            p.level().addFreshEntity(c);
            men.add(c);
        }

        join(p, men, true);
    }

    /** Наряд, который уже рядом: узнал на улице — окликнет; hot — видел всё своими глазами и бежит сразу. */
    static boolean join(ServerPlayer p, List<PoliceEntity> cops, boolean hot) {
        if (cops.isEmpty() || ALL.containsKey(p.getUUID())) {
            return false;
        }

        Patrol a = new Patrol(p, Math.max(hot ? 1 : 0, Crime.danger(Custody.rec(p))));
        a.foreign = cops.get(0).foreign();
        a.out = true;
        a.hot = hot;
        for (PoliceEntity c : cops) {
            if (c.isPuppet()) {
                c.free();
            }

            c.act(Act.STAND);
            c.after(p);
            c.chasing = hot;
            a.cops.add(c);
        }

        if (hot) {
            a.ordered = 0;
            a.title(p);
            p.level().playSound(null, cops.get(0).blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1.6F, 1.9F);
        }

        ALL.put(p.getUUID(), a);
        return true;
    }

    private void title(ServerPlayer p) {
        String[] t = this.hot ? new String[]{"НА ГЛАЗАХ У ПОЛИЦИИ", "Присядьте — ляжете сами. Побежите — помогут."} : TITLE[Math.min(3, this.danger)];
        Scene.title(
            p, Component.literal(t[0]).withStyle(this.danger == 0 ? ChatFormatting.BLUE : ChatFormatting.RED, ChatFormatting.BOLD), Component.literal(t[1]).withStyle(ChatFormatting.YELLOW), 60
        );
    }

    /** По дороге от участка: последние ~85 блоков до ближайшего к игроку места. */
    private List<Vec3> road(ServerPlayer p) {
        RoadNet net = RoadNet.get(this.level.getServer());
        RoadNet.Node st = station(this.level.getServer());
        if (st == null) {
            return List.of();
        }

        List<Vec3> all = RoadRide.from(net, st, p.getX(), p.getZ());
        while (all.size() > 1 && all.get(all.size() - 1).distanceTo(p.position()) < 6.5) {
            all.remove(all.size() - 1);
        }

        if (all.size() < 2) {
            return List.of();
        }

        Vec3 end = all.get(all.size() - 1);
        if (Math.hypot(end.x - p.getX(), end.z - p.getZ()) > 34.0 || Math.abs(end.y - p.getY()) > 24.0) {
            return List.of();
        }

        List<Vec3> way = RoadRide.firmTail(this.level, all, 85.0);
        return RoadRide.length(way) < 14.0 ? List.of() : way;
    }

    /** Дороги рядом нет: по ровному месту, как такси. */
    private List<Vec3> field(ServerPlayer p) {
        int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
        for (int len : new int[]{26, 19, 13}) {
            int k0 = p.getRandom().nextInt(8);
            for (int k = 0; k < 8; k++) {
                int[] d = dirs[(k0 + k) % 8];
                BlockPos near = this.top(p.getBlockX() + d[0] * 6, p.getBlockZ() + d[1] * 6);
                if (Math.abs(near.getY() - p.getY()) <= 4.0 && TaxiService.clearRun(this.level, near, d[0], d[1], len)) {
                    List<Vec3> way = new ArrayList<>();
                    for (int i = len; i >= 0; i--) {
                        way.add(Vec3.atBottomCenterOf(this.top(near.getX() + d[0] * i, near.getZ() + d[1] * i)));
                    }

                    return way;
                }
            }
        }

        return List.of();
    }

    private BlockPos top(int x, int z) {
        return new BlockPos(x, this.level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    // ------------------------------------------------------------------ погоня

    static void tick(MinecraftServer server) {
        GOING.removeIf(Patrol::going);
        if (ALL.isEmpty()) {
            return;
        }

        for (Patrol a : new ArrayList<>(ALL.values())) {
            ServerPlayer p = server.getPlayerList().getPlayer(a.who);
            if (p == null || p.level() != a.level || !p.isAlive()) {
                a.leave(p, false);
                if (p != null && p.level() != a.level) {
                    a.gone(p);
                }
            } else if (LawService.jailed(p) || !LawService.wanted(p)) {
                if (!a.cops.isEmpty()) {
                    a.cops.get(0).calmed(p);
                }

                a.leave(p, false);
            } else if (a.post != null ? a.post.distanceTo(p.position()) > 70.0 : Country.away(p) != a.foreign) {
                // граница: дальше — не их земля
                a.border(p);
            } else if (Platform.aboard(p) && a.post == null) {
                // сел в поезд: за вагоном не бегут, а звонят на станцию
                if (!a.cops.isEmpty() && a.out) {
                    a.cops.get(0).sayTo(p, Lines.pick(p, "patrol.train"));
                }

                Platform.call(p);
                a.leave(p, false);
            } else if (a.back > 0 || (a.foreign ? WarService.alert(true) : Shift.why(server) != Shift.ON)) {
                a.retreat(p);
            } else {
                a.step(p);
            }
        }
    }

    private void border(ServerPlayer p) {
        if (!this.cops.isEmpty() && this.out) {
            this.cops.get(0).sayTo(p, Lines.pick(p, "patrol.border"));
        }

        this.leave(p, false);
        this.gone(p);
    }

    /** Ушёл: наши запомнят, местные вернут бумагу. */
    private void gone(ServerPlayer p) {
        if (this.foreign) {
            Abroad.lost(p);
        } else {
            LawService.escaped(p);
        }
    }

    private void leave(ServerPlayer p, boolean lost) {
        ALL.remove(this.who);
        this.go(this.car, this.cops);
        this.go(this.van, this.squad);
        if (lost && p != null) {
            this.gone(p);
        }
    }

    /** Машина уезжает; кто сел — вместе с ней, остальные уходят пешком. */
    private void go(PatrolCarEntity car, List<PoliceEntity> men) {
        if (car == null || !car.isAlive()) {
            men.forEach(Beat::release);
            return;
        }

        car.siren(false);
        car.ttl = Math.max(car.ttl, 400);
        for (PoliceEntity c : men) {
            if (c.isAlive() && c.getVehicle() != car) {
                c.chasing = false;
                c.idle();
                c.puppet();
                c.act(Act.STAND);
            }
        }

        GOING.add(new Going(car, new ArrayList<>(men), new int[]{0}));
    }

    private static boolean going(Going g) {
        g.men.removeIf(c -> !c.isAlive());
        if (!g.car.isAlive()) {
            g.men.forEach(Beat::release);
            return true;
        }

        ServerLevel level = (ServerLevel)g.car.level();
        if (!board(level, g.car, g.men, 0.19) && ++g.age[0] < 240) {
            return false;
        }

        for (PoliceEntity c : g.men) {
            if (c.getVehicle() != g.car) {
                Beat.release(c);
            }
        }

        home(level, g.car);
        return true;
    }

    /** Дойти до дверей и сесть; true — все в машине. */
    private static boolean board(ServerLevel level, PatrolCarEntity car, List<PoliceEntity> men, double speed) {
        boolean all = true;
        for (int i = 0; i < men.size(); i++) {
            PoliceEntity c = men.get(i);
            if (c.getVehicle() == car) {
                continue;
            }

            Vec3 to = Walk.floor(level, car.beside(i % 2 == 0, i % 2 == 0 ? 0.0 : 0.2));
            if (c.position().distanceTo(to) < 0.8 || Walk.toward(c, to, speed)) {
                c.startRiding(car, true, true);
                level.playSound(null, car.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.NEUTRAL, 0.8F, 1.3F);
            } else {
                all = false;
            }
        }

        return all;
    }

    /** Пустить машину к участку: проедет немного и пропадёт за кадром. */
    static void home(ServerLevel level, PatrolCarEntity car) {
        RoadNet.Node st = station(level.getServer());
        List<Vec3> way = st == null ? List.of() : RoadRide.firmHead(level, RoadRide.to(RoadNet.get(level.getServer()), car.getX(), car.getZ(), st), 70.0);
        if (way.size() > 4 && way.get(0).distanceTo(car.position()) < 12.0) {
            car.drive(way, 0.6, false);
            car.ttl = 110;
        } else {
            car.ttl = 60;
        }
    }

    /** Тревога: задержания не будет. Кто в пути — разворачивается, кто вышел — бегом к машине и в укрытие. */
    private void retreat(ServerPlayer p) {
        this.cops.removeIf(c -> !c.isAlive());
        this.squad.removeIf(c -> !c.isAlive());
        if (this.back++ == 0) {
            if (!this.out || this.cops.isEmpty()) {
                ModChat.send(p, LawService.police(Lines.pick(p, "cop.alarm.car")));
                this.leave(p, false);
                return;
            }

            this.cops.get(0).sayTo(p, Lines.pick(p, "cop.alarm"));
            Scene.title(p, Component.literal("ТРЕВОГА").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Наряд бежит в укрытие. Вам бы тоже").withStyle(ChatFormatting.YELLOW), 60);
            for (PoliceEntity c : this.all()) {
                c.chasing = false;
                c.puppet();
            }
        }

        boolean car = this.car != null && this.car.isAlive();
        boolean all = this.aboard(p, this.car, this.cops) & this.aboard(p, this.van, this.squad);
        if (all && car || this.back > (car ? 160 : 60)) {
            this.leave(p, false);
        }
    }

    private boolean aboard(ServerPlayer p, PatrolCarEntity car, List<PoliceEntity> men) {
        if (car != null && car.isAlive()) {
            return board(this.level, car, men, 0.3);
        }

        for (PoliceEntity c : men) {
            Vec3 d = new Vec3(c.getX() - p.getX(), 0.0, c.getZ() - p.getZ());
            Vec3 to = c.position().add(d.lengthSqr() < 0.01 ? new Vec3(12.0, 0.0, 0.0) : d.normalize().scale(12.0));
            Walk.toward(c, Walk.floor(this.level, to), 0.3);
        }

        return true;
    }

    /** Все, кто уже на ногах. */
    private List<PoliceEntity> all() {
        List<PoliceEntity> l = new ArrayList<>(this.cops);
        l.addAll(this.squad);
        l.removeIf(c -> !c.isAlive() || c.isPassenger());
        return l;
    }

    private void step(ServerPlayer p) {
        this.age++;
        this.cops.removeIf(c -> !c.isAlive());
        this.squad.removeIf(c -> !c.isAlive());
        if (this.cops.isEmpty()) {
            this.leave(p, true);
            return;
        }

        if (this.vanIn >= 0 && --this.vanIn < 0) {
            this.van = this.car(p, this.vanWay, 0.82, true);
            this.vanOut = this.van == null;
        }

        if (this.van != null && !this.vanOut && (!this.van.isAlive() || this.van.arrived() || this.van.distanceTo(p) < 9.0F)) {
            this.vanOut = true;
            this.unload(p, this.van, this.squad);
        }

        Vec3 now = p.position();
        double moved = this.last == null ? 0.0 : Math.hypot(now.x - this.last.x, now.z - this.last.z);
        this.last = now;
        if (!this.out) {
            boolean here = this.car == null || !this.car.isAlive() || this.car.arrived() || this.car.distanceTo(p) < 7.5F;
            if (here || this.age > 700) {
                this.out = true;
                this.unload(p, this.car, this.cops);
            }

            return;
        }

        PoliceEntity near = this.cops.get(0);
        for (PoliceEntity c : this.all()) {
            if (c.distanceTo(p) < near.distanceTo(p)) {
                near = c;
            }
        }

        double dist = near.distanceTo(p);
        boolean sees = near.hasLineOfSight(p);
        if (dist > 42.0 && !sees || dist > 90.0 || this.age > 3000) {
            this.leave(p, true);
            return;
        }

        if (this.ordered < 0) {
            if (dist < 8.5 && sees) {
                this.ordered = this.age;
                near.order(p, this.danger);
                this.title(p);
                p.level().playSound(null, p.blockPosition(), this.danger == 0 ? SoundEvents.VILLAGER_AMBIENT : SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 0.6F);
                if (this.danger >= 2) {
                    // тяжёлое дело: подходят с нацеленным
                    for (PoliceEntity c : this.all()) {
                        c.act(c.skin() == PoliceEntity.RIOT ? Act.SHIELD : Act.AIM);
                    }
                }
            }

            return;
        }

        int since = this.age - this.ordered;
        if (moved < 0.05) {
            this.calm += p.isCrouching() ? 3 : 1;
            this.run = Math.max(0, this.run - 2);
        } else {
            this.calm = Math.max(0, this.calm - 3);
            this.run += moved > 0.1 ? 1 : 0;
        }

        if (since > 25 && this.run > 26 && !this.fled) {
            this.fled = true;
            for (PoliceEntity c : this.all()) {
                c.chasing = true;
                c.act(Act.STAND);
            }

            LawService.fled(p);
            p.displayClientMessage(Component.literal("Побег с места задержания — срок вырастет.").withStyle(ChatFormatting.RED), true);
        }

        if (this.fled && this.run > 0 && dist < 24.0) {
            near.shout(p);
        }

        // бежит от тяжёлого дела — получает разряд: два раза за погоню, не чаще
        if (this.fled && this.danger >= 2 && this.zap < 2 && since > 60 + this.zap * 200 && this.run > 0 && dist < (this.danger >= 3 ? 7.5 : 5.0) && sees) {
            this.zap++;
            near.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            jolt(p);
        }

        if (this.calm >= (this.danger >= 3 ? 20 : CALM) && dist < 9.0 && sees) {
            this.catchHim(p, !this.fled);
        } else if ((this.fled || this.hot) && dist < 1.9 && sees) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0F, 0.7F);
            this.catchHim(p, false);
        }
    }

    private void unload(ServerPlayer p, PatrolCarEntity car, List<PoliceEntity> men) {
        boolean riot = men == this.squad;
        for (int i = 0; i < men.size(); i++) {
            PoliceEntity c = men.get(i);
            c.stopRiding();
            Vec3 at = Walk.floor(this.level, car == null || !car.isAlive() ? p.position() : car.beside(i % 2 == 0, i * 0.5 - 0.2));
            c.snapTo(at.x, at.y, at.z, car == null ? 0.0F : car.getYRot(), 0.0F);
            c.chasing |= riot || this.fled || this.hot;
            if (riot) {
                c.act(Act.SHIELD);
            }
        }

        if (car != null && car.isAlive()) {
            this.level.playSound(null, car.blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.NEUTRAL, 0.8F, riot ? 0.9F : 1.3F);
        }
    }

    /** Ударил сотрудника: электрошокер. */
    static void shock(ServerPlayer p) {
        Patrol a = ALL.get(p.getUUID());
        if (a != null && a.out) {
            a.fled = true;
            if (a.ordered < 0) {
                a.ordered = a.age;
            }

            for (PoliceEntity c : a.all()) {
                c.chasing = true;
            }
        }

        jolt(p);
    }

    private static void jolt(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 70, 3, false, false));
        p.level().playSound(null, p.blockPosition(), SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, 0.8F, 1.8F);
        p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1.0, p.getZ(), 18, 0.3, 0.5, 0.3, 0.1);
        p.displayClientMessage(Component.literal("⚡ Электрошокер! Ноги не слушаются.").withStyle(ChatFormatting.YELLOW), true);
    }

    private void catchHim(ServerPlayer p, boolean calmly) {
        ALL.remove(this.who);
        for (PoliceEntity c : this.all()) {
            c.act(Act.STAND);
        }

        if (this.foreign) {
            Abroad.caught(p, this.cops, calmly);
            return;
        }

        // фургон ещё едет — обойдутся без него
        if (!this.vanOut || this.squad.isEmpty()) {
            if (this.van != null) {
                this.van.siren(false);
                home(this.level, this.van);
            }

            this.squad.clear();
            this.van = null;
        }

        Custody.capture(p, this.car != null && this.car.isAlive() ? this.car : null, this.cops, this.squad, this.van != null && this.van.isAlive() ? this.van : null, calmly);
    }
}

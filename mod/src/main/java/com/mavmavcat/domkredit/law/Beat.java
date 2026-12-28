package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;

/**
 * Пеший наряд: двое гуляют по городу, здороваются, зевают, шнуруют ботинки и смотрят по сторонам. Разыскиваемого узнают
 * в лицо, а что сделано у них на глазах — за то берут сразу, без заявлений и ожидания. В Штайнбурге ходят свои.
 */
final class Beat {
    private static final int[] IDLE = {Act.RADIO, Act.YAWN, Act.LACE, Act.CROSSED, Act.WRITE};
    private static final List<Pair> PAIRS = new ArrayList<>();
    /** Кто закончил и уходит: пропадает, когда на него никто не смотрит. */
    private static final Map<PoliceEntity, int[]> GONE = new HashMap<>();
    /** Сколько секунд игрок на улице и когда выйдет следующий наряд. */
    private static final Map<UUID, int[]> OUT = new HashMap<>();

    private static final class Pair {
        final ServerLevel level;
        UUID near;
        final boolean foreign;
        final List<PoliceEntity> men = new ArrayList<>();
        final List<BlockPos> way = new ArrayList<>();
        int at;
        int age;
        int wait;
        int seen;
        int slow;
        double left = 1.0E9;
        boolean hello;
        /** Кто кричал и сколько ещё к нему бежать. */
        Entity victim;
        int heard;

        Pair(ServerPlayer p, boolean foreign) {
            this.level = p.level();
            this.near = p.getUUID();
            this.foreign = foreign;
        }
    }

    private Beat() {
    }

    static void reset() {
        PAIRS.clear();
        GONE.clear();
        OUT.clear();
    }

    // ------------------------------------------------------------------ такт

    static void tick(MinecraftServer server) {
        int t = server.getTickCount();
        if (t % 20 == 14) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                call(server, p);
            }
        }

        if (!GONE.isEmpty() && t % 10 == 6) {
            leave();
        }

        for (Pair q : new ArrayList<>(PAIRS)) {
            if (PAIRS.contains(q) && !step(server, q)) {
                PAIRS.remove(q);
                for (PoliceEntity c : q.men) {
                    release(c);
                }
            }
        }
    }

    /** Улица, где есть кому патрулировать: наш город, двор своего дома, Штайнбург. */
    private static boolean street(MinecraftServer server, ServerPlayer p, boolean foreign) {
        BlockPos at = p.blockPosition();
        if (p.level() != server.overworld() || !p.isAlive() || p.isSpectator() || p.isSleeping() || p.isPassenger() || !p.level().canSeeSky(at.above())) {
            return false;
        }

        if (foreign) {
            return CityLife.inCity(p);
        }

        RoadNet net = RoadNet.get(server);
        return net.ready && Math.hypot(at.getX() - net.hubX, at.getZ() - net.hubZ) < 170.0 || Math.sqrt(LawService.home(p).distSqr(at)) < 48.0 && PoliceHouse.ready(server);
    }

    private static boolean quiet(MinecraftServer server, boolean foreign) {
        return foreign ? !WarService.alert(true) : Shift.why(server) == Shift.ON;
    }

    private static void call(MinecraftServer server, ServerPlayer p) {
        boolean foreign = Country.away(p);
        if (LawService.jailed(p) || Custody.busy(p) || Patrol.active(p.getUUID()) || !quiet(server, foreign) || !street(server, p, foreign)) {
            return;
        }

        int[] o = OUT.computeIfAbsent(p.getUUID(), k -> new int[]{0, 70 + p.getRandom().nextInt(70)});
        if (++o[0] < o[1] || PAIRS.stream().anyMatch(q -> q.near.equals(p.getUUID()))) {
            return;
        }

        o[0] = 0;
        o[1] = 200 + p.getRandom().nextInt(200);
        send(p, foreign);
    }

    /** Вышли издалека, пройдут мимо и уйдут в другую сторону. */
    private static Pair send(ServerPlayer p, boolean foreign) {
        PoliceEntity a = ModEntities.POLICE.create(p.level(), EntitySpawnReason.EVENT);
        PoliceEntity b = ModEntities.POLICE.create(p.level(), EntitySpawnReason.EVENT);
        if (a == null || b == null) {
            return null;
        }

        BlockPos from = ModNpc.findSpot(p.level(), a, p, null, 20, 30, true);
        if (from.distSqr(p.blockPosition()) < 14.0 * 14.0) {
            return null;
        }

        Pair q = new Pair(p, foreign);
        BlockPos by = ModNpc.findSpot(p.level(), a, p, null, 4, 7, false);
        BlockPos to = null;
        double turn = 2.0;
        for (int i = 0; i < 8; i++) {
            BlockPos v = ModNpc.findSpot(p.level(), a, p, null, 24, 38, false);
            // дальше всего в ту сторону, откуда не пришли
            double dx = from.getX() - p.getX();
            double dz = from.getZ() - p.getZ();
            double ex = v.getX() - p.getX();
            double ez = v.getZ() - p.getZ();
            double cos = (dx * ex + dz * ez) / Math.max(1.0, Math.hypot(dx, dz) * Math.hypot(ex, ez));
            if (cos < turn) {
                turn = cos;
                to = v;
            }
        }

        q.way.add(by);
        if (to != null) {
            q.way.add(to);
        }

        int k = p.getRandom().nextInt(6);
        PoliceEntity[] men = {a, b};
        for (int i = 0; i < 2; i++) {
            Patrol.name(men[i], k + i, false, foreign);
            men[i].snapTo(from.getX() + 0.5 + i * 0.6, from.getY(), from.getZ() + 0.5, p.getRandom().nextFloat() * 360.0F, 0.0F);
            p.level().addFreshEntity(men[i]);
            q.men.add(men[i]);
        }

        PAIRS.add(q);
        return q;
    }

    /** false — обход окончен. */
    private static boolean step(MinecraftServer server, Pair q) {
        q.men.removeIf(c -> !c.isAlive() || c.isRemoved());
        ServerPlayer p = server.getPlayerList().getPlayer(q.near);
        if (q.men.isEmpty() || p == null || p.level() != q.level || ++q.age > 2600 || q.at >= q.way.size()) {
            return false;
        }

        PoliceEntity a = q.men.get(0);
        PoliceEntity b = q.men.size() > 1 ? q.men.get(1) : null;
        double d = a.distanceTo(p);
        if (d > 80.0) {
            return false;
        }

        if (!quiet(server, q.foreign)) {
            a.sayTo(p, Lines.pick(p, "beat.alarm"));
            return false;
        }

        if (q.age % 5 == 0 && watch(p, q)) {
            return true;
        }

        if (q.victim != null) {
            return runs(p, q);
        }

        if (d < 9.0F && !p.isInvisible()) {
            // идут и поглядывают
            for (PoliceEntity c : q.men) {
                c.getLookControl().setLookAt(p, 20.0F, 20.0F);
            }
        }

        if (q.wait > 0) {
            if (--q.wait == 0) {
                for (PoliceEntity c : q.men) {
                    c.act(Act.STAND);
                }
            }

            return true;
        }

        if (!q.hello && d < 6.5 && a.hasLineOfSight(p) && !LawService.jailed(p)) {
            q.hello = true;
            boolean night = p.level().isDarkOutside();
            a.getNavigation().stop();
            a.act(p.getRandom().nextInt(3) == 0 ? Act.SALUTE : Act.WAVE);
            a.sayTo(p, Lines.pick(p, q.foreign ? "beat.hello.de" : night ? "beat.night" : "beat.hello"));
            q.wait = 34;
            return true;
        }

        if (q.age % 10 != 0) {
            return true;
        }

        if (p.getRandom().nextInt(55) == 0) {
            // остановились по своим делам
            PoliceEntity c = b != null && p.getRandom().nextBoolean() ? b : a;
            a.getNavigation().stop();
            c.act(IDLE[p.getRandom().nextInt(IDLE.length)]);
            q.wait = 50 + p.getRandom().nextInt(50);
            if (d < 16.0 && p.getRandom().nextBoolean()) {
                c.bubble(Lines.pick(p, "beat.talk"));
            }

            return true;
        }

        BlockPos to = q.way.get(q.at);
        double left = Math.sqrt(a.distanceToSqr(to.getX() + 0.5, to.getY(), to.getZ() + 0.5));
        q.slow = left < q.left - 0.3 ? 0 : q.slow + 1;
        q.left = Math.min(left, q.left);
        if (left < 2.2 || q.slow > 12) {
            // дошли или дальше не пройти
            q.at++;
            q.slow = 0;
            q.left = 1.0E9;
            return q.at < q.way.size();
        }

        if (a.getNavigation().isDone() || q.age % 60 == 0) {
            a.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.72);
        }

        if (b != null) {
            double s = b.distanceTo(a);
            if (s > 1.9) {
                b.getNavigation().moveTo(a, s > 5.0 ? 1.15 : 0.8);
            } else if (s < 1.2) {
                b.getNavigation().stop();
            }
        }

        return true;
    }

    /** Драку никто при погонах не видел, но крик слышно и за углом: обход разворачивается и бежит. */
    static void heard(ServerPlayer p, Entity victim) {
        boolean foreign = Country.away(p);
        if (Patrol.active(p.getUUID()) || Custody.busy(p) || !quiet(p.level().getServer(), foreign)) {
            return;
        }

        for (Pair q : PAIRS) {
            if (q.foreign != foreign || q.level != p.level() || q.victim != null || q.men.isEmpty() || q.men.get(0).distanceTo(victim) > 30.0F) {
                continue;
            }

            q.victim = victim;
            q.heard = 320;
            q.near = p.getUUID();
            q.hello = true;
            q.wait = 0;
            for (PoliceEntity c : q.men) {
                c.act(Act.STAND);
            }

            q.men.get(0).sayTo(p, Lines.pick(p, "beat.heard"));
            return;
        }
    }

    /** Бегут на крик. Застали обоих — побитый показывает пальцем; драчуна и след простыл — записали приметы и пошли дальше. */
    private static boolean runs(ServerPlayer p, Pair q) {
        Entity v = q.victim;
        PoliceEntity a = q.men.get(0);
        if (--q.heard <= 0 || !v.isAlive() || v.isRemoved() || LawService.jailed(p) || Custody.busy(p)) {
            q.victim = null;
            return true;
        }

        if (a.distanceTo(v) < 6.0F) {
            PoliceEntity by = q.men.stream().filter(c -> Eyes.sees(c, p, 16.0)).findFirst().orElse(null);
            if (by != null && p.distanceTo(v) < 14.0F && !p.isInvisible()) {
                q.victim = null;
                if (v instanceof net.minecraft.world.entity.npc.villager.AbstractVillager) {
                    p.level().broadcastEntityEvent(v, (byte)13);
                }

                LawService.witness(p, by);
                return PAIRS.contains(q);
            }

            if (a.distanceTo(v) < 3.2F) {
                q.victim = null;
                q.wait = 70;
                a.getNavigation().stop();
                a.act(Act.WRITE);
                a.sayTo(p, Lines.pick(p, "beat.late"));
                return true;
            }
        }

        if (q.age % 10 == 0) {
            for (int i = 0; i < q.men.size(); i++) {
                PoliceEntity c = q.men.get(i);
                if (c.distanceTo(v) > 2.6F) {
                    c.getNavigation().moveTo(v, 1.2 - i * 0.06);
                }
            }
        }

        return true;
    }

    /** Разыскиваемого узнают: чем толще дело, тем издалека. true — уже занялись им. */
    private static boolean watch(ServerPlayer p, Pair q) {
        if (p.isCreative() || !LawService.wanted(p) || q.foreign && !Abroad.sought(p) || Custody.busy(p) || Patrol.active(p.getUUID())) {
            return false;
        }

        LawData.Record r = Custody.rec(p);
        double far = new double[]{7.0, 12.0, 16.0, 20.0}[Crime.danger(r)] + ((r.bag & Life.ROBE) != 0 ? 8.0 : 0.0) - (p.isCrouching() ? 4.0 : 0.0);
        boolean eyes = q.men.stream().anyMatch(c -> Eyes.sees(c, p, far));
        q.seen = eyes ? q.seen + 1 : Math.max(0, q.seen - 1);
        if (q.seen < 5) {
            return false;
        }

        PAIRS.remove(q);
        q.men.get(0).sayTo(p, Lines.pick(p, "beat.spot"));
        r.nextPatrol = Math.max(r.nextPatrol, LawService.now(p.level().getServer()) + 600L);
        Patrol.join(p, q.men, false);
        return true;
    }

    // ------------------------------------------------------------------ уходят

    /** Дальше сам по себе: уйдёт в сторону и пропадёт, когда его не видно. */
    static void release(PoliceEntity c) {
        if (!c.isAlive()) {
            return;
        }

        if (c.isPuppet()) {
            c.free();
        }

        if (c.isPassenger()) {
            c.discard();
            return;
        }

        c.idle();
        c.act(Act.STAND);
        GONE.put(c, new int[]{0});
    }

    private static void leave() {
        for (Iterator<Map.Entry<PoliceEntity, int[]>> it = GONE.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<PoliceEntity, int[]> e = it.next();
            PoliceEntity c = e.getKey();
            if (!c.isAlive() || c.isPuppet() || c.target() != null) {
                it.remove();
                continue;
            }

            Player p = c.level().getNearestPlayer(c, 60.0);
            int age = ++e.getValue()[0];
            if (p == null || c.distanceTo(p) > 34.0F || age > 6 && c.distanceTo(p) > 7.0F && !c.hasLineOfSight(p) || age > 60) {
                it.remove();
                c.discard();
            } else if (c.getNavigation().isDone() || age % 8 == 1) {
                double dx = c.getX() - p.getX();
                double dz = c.getZ() - p.getZ();
                double l = Math.max(0.5, Math.hypot(dx, dz));
                double turn = (age / 8 % 3 - 1) * 0.7;
                double ux = (dx * Math.cos(turn) - dz * Math.sin(turn)) / l;
                double uz = (dx * Math.sin(turn) + dz * Math.cos(turn)) / l;
                c.getNavigation().moveTo(c.getX() + ux * 14.0, c.getY(), c.getZ() + uz * 14.0, 0.95);
            }
        }
    }

    // ------------------------------------------------------------------ на глазах

    /** Свободные полицейские рядом: из обхода, уходящие и сам cop; больше нигде не числятся. */
    static List<PoliceEntity> take(ServerPlayer p, ModNpc cop, boolean foreign, double far) {
        List<PoliceEntity> l = new ArrayList<>();
        if (cop instanceof PoliceEntity c && !c.isPuppet() && c.foreign() == foreign) {
            l.add(c);
        }

        for (Pair q : new ArrayList<>(PAIRS)) {
            if (q.foreign == foreign && q.men.stream().anyMatch(c -> l.contains(c) || c.distanceTo(p) < far)) {
                PAIRS.remove(q);
                for (PoliceEntity c : q.men) {
                    if (!l.contains(c)) {
                        l.add(c);
                    }
                }
            }
        }

        for (PoliceEntity c : new ArrayList<>(GONE.keySet())) {
            if (c.isAlive() && c.foreign() == foreign && c.distanceTo(p) < far && !l.contains(c)) {
                l.add(c);
            }
        }

        while (l.size() > 3) {
            release(l.remove(l.size() - 1));
        }

        GONE.keySet().removeAll(l);
        return l;
    }

    /** Кто-то при погонах видел это своими глазами: берут на месте. */
    static void strike(ServerPlayer p, ModNpc cop) {
        strike(p, cop, "beat.strike");
    }

    static void strike(ServerPlayer p, ModNpc cop, String key) {
        if (President.is(p)) {
            // президента не вяжут: краснеют и смотрят в сторону
            cop.sayTo(p, Lines.pick(p, "pres.cop"));
            return;
        }

        if (Patrol.active(p.getUUID())) {
            Patrol.shock(p);
            return;
        }

        boolean foreign = Country.away(p);
        List<PoliceEntity> men = take(p, cop, foreign, 24.0);
        cop.sayTo(p, Lines.pick(p, key));
        if (men.isEmpty() || !Patrol.join(p, men, true)) {
            Patrol.help(p, cop);
        }
    }

    // ------------------------------------------------------------------ проверки

    static boolean debugSend(ServerPlayer p) {
        return send(p, Country.away(p)) != null;
    }

    /** Крик, который услышали, но не видели. */
    static boolean debugHeard(ServerPlayer p, Entity victim) {
        heard(p, victim);
        return PAIRS.stream().anyMatch(q -> q.victim != null);
    }

    static int debugCount(ServerPlayer p) {
        return (int)PAIRS.stream().filter(q -> q.near.equals(p.getUUID())).count();
    }
}

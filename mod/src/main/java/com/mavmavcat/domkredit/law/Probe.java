package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Проверка в игре: то, что снаружи пакета не видно. В обычной игре не вызывается. */
public final class Probe {
    private Probe() {
    }

    private static Scene scene(ServerPlayer p) {
        Event e = Life.of(p.getUUID());
        return e != null ? e : Custody.current(p);
    }

    /** Каким приёмом брать следующего; −1 — как выйдет. */
    public static void grab(int style) {
        Grab.forced = style;
    }

    public static int grab() {
        return Grab.last;
    }

    public static int tugs(ServerPlayer p) {
        Scene s = scene(p);
        return s == null ? -1 : s.tugs;
    }

    /** Оборвать всё, что сейчас идёт с игроком. */
    public static void stop(ServerPlayer p) {
        Custody.onLeave(p);
    }

    /** Поза игрока под конвоем; −1 — сам на ногах. */
    public static int mode(ServerPlayer p) {
        Scene s = scene(p);
        return s == null || s.esc == null ? -1 : s.esc.mode();
    }

    public static boolean walking(ServerPlayer p) {
        Scene s = scene(p);
        return s != null && s.esc != null && s.esc.moving();
    }

    public static boolean beat(ServerPlayer p) {
        return Beat.debugSend(p);
    }

    public static int beats(ServerPlayer p) {
        return Beat.debugCount(p);
    }

    public static void met(ServerPlayer p) {
        Isolator.debugMet(p.getUUID());
    }

    public static void rumor(ServerPlayer p, String key, int who) {
        Habits.rumor(p, key, who < 0 ? null : Colony.person(who, p.level()));
    }

    /** Кто рядом, что делает и что говорит. */
    public static String around(ServerPlayer p, double far) {
        StringBuilder b = new StringBuilder();
        for (ModNpc n : p.level().getEntitiesOfClass(ModNpc.class, p.getBoundingBox().inflate(far))) {
            b.append(b.isEmpty() ? "" : "; ").append(n.getName().getString()).append(String.format(Locale.ROOT, " %.1f м поза %d", n.distanceTo(p), n.act()));
            if (n.speaking()) {
                b.append(" «").append(n.speech()).append("»");
            }
        }

        return b.toString();
    }

    /** Люди колонии: где, в какой позе, заняты ли, дошли ли до места. */
    public static String people(ServerPlayer p) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i <= Life.ARKADY; i++) {
            OfficerEntity o = Colony.person(i, p.level());
            if (o == null) {
                b.append(i).append(":нет ");
                continue;
            }

            double[] q = Colony.local(p.level().getServer(), o.position());
            b.append(String.format(Locale.ROOT, "%d:(%.1f %.1f %.1f)п%d%s%s%s%s ", i, q[0], q[1], q[2], o.act(), o.borrowed ? " занят" : "", o.there() || o.settled() ? "" : " идёт", o.isSleeping() ? " спит" : "", o.wild ? " сам" : ""));
        }

        return b.toString().strip();
    }

    /** Кто стоит ближе полутора шагов к месту игрока в строю. */
    public static String onSpot(ServerPlayer p, double u, double t) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i <= Life.ARKADY; i++) {
            OfficerEntity o = Colony.person(i, p.level());
            if (o != null && o.isAlive()) {
                double[] q = Colony.local(p.level().getServer(), o.position());
                if (Math.hypot(q[0] - u, q[2] - t) < 0.9 && Math.abs(q[1]) < 2.5) {
                    b.append(o.getName().getString()).append(' ');
                }
            }
        }

        return b.toString().strip();
    }

    /** Ночь: где пятно прожектора, держит ли кого-то. */
    public static String spot() {
        double[] q = Night.debugSpot();
        return String.format(java.util.Locale.ROOT, "%.1f %.1f%s", q[0], q[1], Night.debugOn() ? " держит" : "");
    }

    public static void raise(ServerPlayer p, int why) {
        Night.raise(p, why);
    }

    /** Проверка: отпустили после отбоя своими ногами. */
    public static void pass(ServerPlayer p) {
        Night.debugPass(p);
    }

    public static void bunk(ServerPlayer p, int u, int y, int t) {
        LawData d = LawData.get(p.level().getServer());
        Isolator.tap(p, p.level().getBlockState(new BlockPos(d.cx + u, d.cy + y, d.cz + t)));
    }

    /** Нажать на блок колонии (координаты чертежа). */
    public static void tap(ServerPlayer p, int u, int y, int t) {
        LawData d = LawData.get(p.level().getServer());
        Colony.use(p, new BlockPos(d.cx + u, d.cy + y, d.cz + t), net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    /** Поговорить с человеком колонии: открыть его окно. */
    public static boolean talk(ServerPlayer p, int i) {
        OfficerEntity o = Colony.person(i, p.level());
        if (o == null) {
            return false;
        }

        o.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
        return true;
    }

    /** Обход услышал крик побитого, но драки не видел. */
    public static boolean heard(ServerPlayer p, net.minecraft.world.entity.Entity victim) {
        return Beat.debugHeard(p, victim);
    }

    public static boolean near(ServerPlayer p, int i, double far) {
        OfficerEntity o = Colony.person(i, p.level());
        return o != null && o.distanceTo(p) < far;
    }

    public static net.minecraft.world.phys.Vec3 where(ServerPlayer p, int i) {
        OfficerEntity o = Colony.person(i, p.level());
        return o == null ? p.position() : o.position();
    }

    /** Ударить человека колонии по-настоящему. */
    public static void hit(ServerPlayer p, int i) {
        OfficerEntity o = Colony.person(i, p.level());
        if (o != null) {
            p.attack(o);
        }
    }

    /** Запрос о выдаче принят: придут сейчас; knocks — сколько раз уже стучали в дверь. */
    public static void sought(ServerPlayer p, int knocks) {
        Abroad.debugSought(p, knocks);
    }

    /** Ударить ближайшего жителя Штайнбурга. */
    public static String hitCitizen(ServerPlayer p) {
        com.mavmavcat.domkredit.rail.CityNpcEntity best = null;
        for (com.mavmavcat.domkredit.rail.CityNpcEntity n : p.level().getEntitiesOfClass(com.mavmavcat.domkredit.rail.CityNpcEntity.class, p.getBoundingBox().inflate(40.0))) {
            if (best == null || n.distanceTo(p) < best.distanceTo(p)) {
                best = n;
            }
        }

        if (best != null) {
            Abroad.hit(p, best);
        }

        return best == null ? "" : best.getName().getString();
    }

    /** Поставить рядом соседей: кто-то же должен это видеть. */
    public static void neighbours(ServerPlayer p, int n) {
        for (com.mavmavcat.domkredit.entity.ResidentEntity r : p.level().getEntitiesOfClass(com.mavmavcat.domkredit.entity.ResidentEntity.class, p.getBoundingBox().inflate(40.0), r -> r.houseId() < 0)) {
            r.discard();
        }

        String[] names = com.mavmavcat.domkredit.work.SaleService.BUYERS;
        for (int i = 0; i < n; i++) {
            com.mavmavcat.domkredit.entity.ResidentEntity r = com.mavmavcat.domkredit.ModEntities.RESIDENT.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
            double a = Math.PI * 2.0 * (i + 0.3) / n;
            net.minecraft.world.phys.Vec3 at = Walk.floor(p.level(), p.position().add(Math.cos(a) * 5.0, 0.0, Math.sin(a) * 5.0));
            r.setPos(at);
            r.setup(-1, names[(i * 3 + p.tickCount) % names.length], BlockPos.containing(at), 5);
            p.level().addFreshEntity(r);
        }
    }

    /** Двое подошли и берут прямо здесь, где бы ни стоял. */
    public static void now(ServerPlayer p) {
        LawData.Record r = Custody.rec(p);
        r.wanted = Crime.BREAKING;
        r.charge = Crime.BREAKING;
        java.util.List<com.mavmavcat.domkredit.entity.PoliceEntity> men = new java.util.ArrayList<>();
        for (int i = 0; i < 2; i++) {
            com.mavmavcat.domkredit.entity.PoliceEntity c = com.mavmavcat.domkredit.ModEntities.POLICE.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
            BlockPos q = p.blockPosition().offset(7, 0, i * 2 - 1);
            c.setPos(q.getX() + 0.5, p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.getX(), q.getZ()), q.getZ() + 0.5);
            Patrol.name(c, i, false, false);
            p.level().addFreshEntity(c);
            men.add(c);
        }

        Custody.capture(p, null, men, true);
    }

    /** Как будто вчера вышел. */
    public static void back(ServerPlayer p) {
        LawData.get(p.level().getServer()).record(p.getUUID()).back = Custody.day(p.level().getServer());
    }

    public static int said() {
        return Street.said;
    }

    public static int gaping(ServerPlayer p) {
        return Street.debugGaping(p);
    }

    public static int detours() {
        return OfficerEntity.detours;
    }

    public static int jumps() {
        return OfficerEntity.jumps;
    }

    /** Посадить в любой едущий вагон. */
    public static boolean sit(ServerPlayer p) {
        for (com.mavmavcat.domkredit.rail.RailCarEntity c : com.mavmavcat.domkredit.rail.RailService.debugCars().values()) {
            if (!c.isRemoved() && c.freeSeats() > 0) {
                p.teleportTo(p.level(), c.getX(), c.getY() + 1.0, c.getZ(), java.util.Set.of(), 0.0F, 0.0F, true);
                com.mavmavcat.domkredit.metro.TrainBoarding.sit(p, c);
                if (Platform.aboard(p)) {
                    return true;
                }
            }
        }

        return Platform.aboard(p);
    }

    /** Повернуться к ближайшему человеку: чтобы на снимке было видно, с кем говорят. */
    public static void face(ServerPlayer p) {
        p.level().getEntitiesOfClass(ModNpc.class, p.getBoundingBox().inflate(12.0)).stream().min(java.util.Comparator.comparingDouble(n -> n.distanceTo(p))).ifPresent(n ->
            p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), java.util.Set.of(), (float)Math.toDegrees(Math.atan2(p.getX() - n.getX(), n.getZ() - p.getZ())), 6.0F, true));
    }

    public static boolean patrol(ServerPlayer p) {
        return Patrol.active(p.getUUID());
    }
}

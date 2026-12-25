package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ModEntities;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

public final class RailPassengers {
    private static final Map<UUID, RailPassengers.P> ALL = new HashMap<>();
    private static final Set<Long> SPAWNED = new HashSet<>();
    private static final int MAX = 40;

    private RailPassengers() {
    }

    static void reset() {
        ALL.clear();
        SPAWNED.clear();
    }

    public static int[] debugCount() {
        int riding = 0;

        for (RailPassengers.P p : ALL.values()) {
            riding += p.state == 1 ? 1 : 0;
        }

        return new int[]{ALL.size(), riding};
    }

    private static Vec3 point(RailRoute r, double s, double v, double y) {
        double[] c = r.at(Mth.clamp(s, 0.0, r.length));
        double[] f = r.dir(Mth.clamp(s, 0.0, r.length));
        return new Vec3(c[0] - f[1] * v, y, c[2] + f[0] * v);
    }

    private static int side(int dir) {
        return dir == 0 ? 1 : -1;
    }

    private static double doorS(RailLine line, RailRun r, int car, double door, long now) {
        double c = RailLine.carCenter(r.d(now), car);
        double d = c + door;
        return r.dir == 0 ? d : line.route.length - d;
    }

    static void tick(MinecraftServer server, RailLine line, long now) {
        if (now % 10L == 4L) {
            ServerLevel level = server.overworld();
            RailRoute r = line.route;
            int last = r.stops.length - 1;

            for (RailRun run : line.runs.values()) {
                if (!run.cancelled && ALL.size() < 40) {
                    int st = run.stop(now);
                    if (st >= 0 && st != last && !(run.doors(now) < 0.99) && !(run.until(now) < 10.5)) {
                        RailRoute.Stop stop = r.stops(run.dir)[st];
                        if (stop.kind() != 2) {
                            long key = RailLine.key(run.dir, run.id) * 16L + st;
                            if (!SPAWNED.contains(key)) {
                                List<RailCarEntity> cars = new ArrayList<>();

                                for (RailCarEntity c : RailService.debugCars().values()) {
                                    if (c.track() == run.dir && c.train() == run.id && !c.isRemoved()) {
                                        cars.add(c);
                                    }
                                }

                                double stopS = stop.s();
                                Vec3 mid = point(r, stopS, 0.0, r.at(stopS)[1]);
                                boolean near = false;

                                for (ServerPlayer p : level.players()) {
                                    near |= p.position().distanceToSqr(mid) < 8100.0;
                                }

                                if (!cars.isEmpty() && near) {
                                    SPAWNED.add(key);
                                    Random rng = new Random(key * 31L + 7L);
                                    int n = st == 0 ? 3 + rng.nextInt(4) : rng.nextInt(3);
                                    int top = RailBuilder.platTop(r.at(stopS)[1]) + 1;

                                    for (int i = 0; i < n && ALL.size() < 40; i++) {
                                        RailCarEntity car = cars.get(rng.nextInt(cars.size()));
                                        double[] doors = car.layout().doors;
                                        double door = doors[rng.nextInt(doors.length)];
                                        double ds = doorS(line, run, car.car(), door, now);
                                        double off = (rng.nextBoolean() ? 1 : -1) * (2.0 + rng.nextDouble() * 5.0);
                                        Vec3 at = point(r, ds + off, side(run.dir) * (7.1 - rng.nextDouble() * 1.5), top);
                                        CityNpcEntity npc = ModEntities.CITY_NPC.create(level, EntitySpawnReason.EVENT);
                                        if (npc != null && level.hasChunkAt(BlockPos.containing(at))) {
                                            npc.setup(7, rng.nextInt(6), name(rng));
                                            npc.setPos(at.x, at.y, at.z);
                                            npc.setYRot(rng.nextFloat() * 360.0F);
                                            if (level.addFreshEntity(npc)) {
                                                RailPassengers.P p = new RailPassengers.P();
                                                p.dir = run.dir;
                                                p.id = run.id;
                                                p.car = car.car();
                                                p.dest = st + 1 + (rng.nextInt(3) == 0 ? rng.nextInt(Math.max(1, last - st)) : last - st - 1);
                                                p.dest = Math.min(last, p.dest);
                                                if (run.express && r.stops(run.dir)[p.dest].kind() == 1) {
                                                    p.dest = last;
                                                }

                                                p.to = r.stops(run.dir)[p.dest].name();
                                                p.state = 0;
                                                p.since = now;
                                                p.goal = point(r, ds, side(run.dir) * 4.8, top);
                                                ALL.put(npc.getUUID(), p);
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Iterator<Entry<UUID, RailPassengers.P>> it = ALL.entrySet().iterator();

            while (it.hasNext()) {
                Entry<UUID, RailPassengers.P> e = it.next();
                if (level.getEntity(e.getKey()) instanceof CityNpcEntity npc && npc.isAlive()) {
                    RailPassengers.P p = e.getValue();
                    RailRun run = line.run(p.dir, p.id);
                    ServerPlayer watcher = level.getNearestPlayer(npc, 200.0) instanceof ServerPlayer sp ? sp : null;
                    if (watcher == null && !npc.isPassenger()) {
                        npc.discard();
                        it.remove();
                    } else {
                        switch (p.state) {
                            case 0:
                                RailCarEntity car = RailService.debugCars().get(RailService.debugCarKey(p.dir, p.id, p.car));
                                if (run != null && car != null && !car.isRemoved() && !(run.doors(now) < 0.5)) {
                                    double best = Double.MAX_VALUE;

                                    for (double door : car.layout().doors) {
                                        double ds = doorS(line, run, p.car, door, now);
                                        Vec3 g = point(r, ds, side(p.dir) * 4.8, p.goal.y);
                                        double d = g.distanceToSqr(npc.position());
                                        if (d < best) {
                                            best = d;
                                            p.goal = g;
                                        }
                                    }

                                    double d = Math.sqrt(best);
                                    if (d < 1.9) {
                                        if (car.freeSeats() > car.layout().seats.length / 2) {
                                            npc.getNavigation().stop();
                                            npc.startRiding(car, true, true);
                                            p.state = 1;
                                            p.since = now;
                                        } else {
                                            leave(r, npc, p, now);
                                        }
                                        break;
                                    }

                                    if (!npc.getNavigation().isDone() && now - p.since <= 500L) {
                                        break;
                                    }

                                    npc.getNavigation().moveTo(p.goal.x, p.goal.y, p.goal.z, 0.75);
                                    if (now - p.since > 500L) {
                                        leave(r, npc, p, now);
                                    }
                                    break;
                                }

                                leave(r, npc, p, now);
                                break;
                            case 1:
                                if (!npc.isPassenger()) {
                                    leave(r, npc, p, now);
                                } else if (run != null && run.stop(now) == p.dest && run.doors(now) > 0.9) {
                                    npc.stopRiding();
                                    leave(r, npc, p, now);
                                }
                                break;
                            default:
                                double d = npc.position().distanceTo(p.goal);
                                boolean seen = level.getNearestPlayer(npc, 14.0) != null;
                                if ((!(d < 2.5) || seen) && (now - p.since <= 1800L || level.getNearestPlayer(npc, 8.0) != null)) {
                                    if (d >= 2.5 && npc.getNavigation().isDone()) {
                                        npc.getNavigation().moveTo(p.goal.x, p.goal.y, p.goal.z, 0.7);
                                    }
                                } else {
                                    npc.discard();
                                    it.remove();
                                }
                        }
                    }
                } else {
                    it.remove();
                }
            }
        }
    }

    private static void leave(RailRoute r, CityNpcEntity npc, RailPassengers.P p, long now) {
        int at = -1;
        double best = Double.MAX_VALUE;
        RailRoute.Stop[] stops = r.stops(p.dir);

        for (int i = 0; i < stops.length; i++) {
            double[] c = r.at(stops[i].s());
            double d = (c[0] - npc.getX()) * (c[0] - npc.getX()) + (c[2] - npc.getZ()) * (c[2] - npc.getZ());
            if (d < best) {
                best = d;
                at = i;
            }
        }

        double s = at < 0 ? 0.0 : stops[at].s();
        int top = RailBuilder.platTop(r.at(s)[1]) + 1;
        double[] c = r.at(s);
        double[] f = r.dir(s);
        double v = (npc.getX() - c[0]) * -f[1] + (npc.getZ() - c[2]) * f[0];
        double sign = v >= 0.0 ? 1.0 : -1.0;
        double along = (npc.getX() - c[0]) * f[0] + (npc.getZ() - c[2]) * f[1];
        p.goal = point(r, s + Mth.clamp(along * 0.3, -6.0, 6.0), sign * 7.7, top);
        p.state = 2;
        p.since = now;
        npc.getNavigation().moveTo(p.goal.x, p.goal.y, p.goal.z, 0.7);
    }

    static void dropRiders(RailCarEntity car) {
        for (Entity e : new ArrayList<>(car.getPassengers())) {
            if (e instanceof CityNpcEntity npc && npc.role() == 7) {
                ALL.remove(npc.getUUID());
                npc.discard();
            }
        }
    }

    static void idle(CityNpcEntity npc) {
        if (npc.tickCount > 40 && !ALL.containsKey(npc.getUUID())) {
            npc.discard();
        }
    }

    static void talk(ServerPlayer pl, CityNpcEntity npc) {
        RailPassengers.P p = ALL.get(npc.getUUID());
        String to = p == null ? "" : p.to;
        String[] lines = new String[]{
            "Еду в «" + to + "». Надеюсь, без задержек.",
            "До «" + to + "», а вы куда?",
            "Мне до «" + to + "» — к родне.",
            "«" + to + "». Электричка — лучше пробок на трассе!"
        };
        npc.sayTo(pl, lines[Math.floorMod(npc.getId(), lines.length)]);
    }

    private static String name(Random rng) {
        String[] first = new String[]{
            "Олег",
            "Ирина",
            "Тарас",
            "Мария",
            "Богдан",
            "Светлана",
            "Андрей",
            "Наталья",
            "Пётр",
            "Ганна",
            "Юрий",
            "Ольга",
            "Грета",
            "Маттиас",
            "Клара",
            "Оскар"
        };
        String[] last = new String[]{
            "Ковальчук", "Мельник", "Бондаренко", "Шевчук", "Ткаченко", "Кравец", "Савчук", "Лысенко", "Фельдгоф", "Остерлинг", "Тальгрен", "Штайнер"
        };
        return first[rng.nextInt(first.length)] + " " + last[rng.nextInt(last.length)];
    }

    private static final class P {
        int dir;
        int id;
        int car;
        int dest;
        int state;
        long since;
        Vec3 goal;
        String to = "";
    }
}

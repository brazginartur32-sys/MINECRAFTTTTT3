package com.mavmavcat.domkredit.rail;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

/** Штайнбург глазами войны: куда могут попасть и как называется это место. */
public final class CityFront {
    /** kind: 0 — дом или лавка, 1 — улица, 2 — Штадтверке (городская электростанция). */
    public record Spot(int x, int y, int z, int kind, String where) {
    }

    private CityFront() {
    }

    /** Случайная цель в городе. works — можно бить по Штадтверке, homes — дома игроков, которым сейчас можно достаться. */
    public static Spot pick(ServerLevel level, Random rng, boolean works, java.util.Collection<Integer> homes) {
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return null;
        }

        List<CityPlan.Parcel> l = new ArrayList<>();
        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            boolean depot = p.type() == CityPlan.Type.DEPOT;
            boolean mine = Country.get(level.getServer()).owners.containsKey(p.id());
            if (p.id() == CityPlan.TOWNHALL_ID || depot && !works || mine && !homes.contains(p.id())) {
                continue;
            }

            for (int i = depot || mine ? 4 : 1; i > 0; i--) {
                l.add(p);
            }
        }

        if (l.isEmpty()) {
            return null;
        }

        CityPlan.Parcel p = l.get(rng.nextInt(l.size()));
        boolean depot = p.type() == CityPlan.Type.DEPOT;
        boolean open = p.type() == CityPlan.Type.PARK || p.type() == CityPlan.Type.PARKING || p.type() == CityPlan.Type.ALLOTMENT || p.type() == CityPlan.Type.CEMETERY;
        boolean street = !depot && !open && rng.nextInt(4) == 0;
        // улица — в трёх клетках перед фасадом, дом — в середине участка
        double u = p.width() * (0.3 + rng.nextDouble() * 0.4);
        double[] aw = p.aw(u, street ? -3.0 : p.depth() * (0.35 + rng.nextDouble() * 0.3));
        String name = !p.name().isEmpty() ? p.name() : CityBuilder.PLAN.address(p);
        return spot(level, f, aw[0], aw[1], depot ? 2 : street ? 1 : 0, street || open, street ? "улица у " + com.mavmavcat.domkredit.war.Cases.of(com.mavmavcat.domkredit.war.Cases.low(name), 'р') : name);
    }

    /** Площадь и рынок: туда бьют, когда ждали людей. */
    public static Spot crowd(ServerLevel level, Random rng) {
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return null;
        }

        double a = (rng.nextDouble() * 2.0 - 1.0) * (CityPlan.MARKET_HALF - 6);
        double w = CityPlan.MARKET_W0 + 5 + rng.nextDouble() * (CityPlan.MARKET_W1 - CityPlan.MARKET_W0 - 10);
        return spot(level, f, a, w, 1, true, "Рыночная площадь");
    }

    private static Spot spot(ServerLevel level, CityLife.Frame f, double a, double w, int kind, boolean flat, String name) {
        Vec3 at = f.world(a, w, 0.0);
        int x = (int)Math.floor(at.x);
        int z = (int)Math.floor(at.z);
        int y = f.g() - 1;
        if (!flat) {
            // чанк не загружен — высоты крыши не узнать, берём второй этаж
            y = level.hasChunk(x >> 4, z >> 4) ? Math.max(y, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 3) : y + 6;
        }

        return new Spot(x, y, z, kind, name);
    }

    /** Что видно разведке: по одному-два здания каждого рода. group: 0 — энергетика, 1 — казармы, 2 — склады и цеха, 3 — улицы, 4 — жильё. */
    public record Mark(int x, int y, int z, int group, String where) {
    }

    public static List<Mark> marks(ServerLevel level) {
        List<Mark> out = new ArrayList<>();
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return out;
        }

        java.util.Map<Integer, Integer> had = new java.util.HashMap<>();
        java.util.Set<String> names = new java.util.HashSet<>();
        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            int g = switch (p.type()) {
                case DEPOT -> 0;
                case GUARD -> 1;
                case GOODS, BUILDERS, LABOUR, ARTEL, POST -> 2;
                case PARKING, YARD, PARK -> 3;
                case TOWNHOUSE, VILLA, APARTMENTS, WORKERS -> 4;
                default -> -1;
            };
            String name = !p.name().isEmpty() ? p.name() : CityBuilder.PLAN.address(p);
            if (g < 0 || Country.get(level.getServer()).owners.containsKey(p.id()) || had.getOrDefault(g, 0) >= 6 || !names.add(name)) {
                continue;
            }

            had.merge(g, 1, Integer::sum);
            double[] aw = p.aw(p.width() * 0.5, p.depth() * 0.5);
            Spot s = spot(level, f, aw[0], aw[1], g == 0 ? 2 : 0, g == 3, name);
            out.add(new Mark(s.x(), s.y(), s.z(), g, name));
        }

        return out;
    }

    /** Кафе, где можно посидеть: номер участка, вывеска, тротуар перед дверью, середина. */
    public record Cafe(int id, String name, Vec3 door, Vec3 mid) {
    }

    public static List<Cafe> cafes() {
        List<Cafe> out = new ArrayList<>();
        CityLife.Frame f = CityLife.frame();
        if (f != null) {
            for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
                if (p.type() == CityPlan.Type.CAFE || p.type() == CityPlan.Type.RESTAURANT) {
                    double[] d = p.aw(p.width() / 2, -2.0);
                    out.add(new Cafe(p.id(), p.name(), f.world(d[0], d[1], 0.0), f.world((p.a0() + p.a1() + 1) / 2.0, (p.w0() + p.w1() + 1) / 2.0, 0.0)));
                }
            }
        }

        return out;
    }

    /** В каком он кафе: номер участка или −1. */
    public static int cafeAt(double x, double z) {
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return -1;
        }

        double[] aw = f.local(x, z);
        CityPlan.Parcel p = CityBuilder.PLAN.at((int)Math.floor(aw[0]), (int)Math.floor(aw[1]));
        return p != null && (p.type() == CityPlan.Type.CAFE || p.type() == CityPlan.Type.RESTAURANT) ? p.id() : -1;
    }

    /** Свободный пол под крышей этого участка. */
    public static List<Vec3> room(ServerLevel level, int id) {
        List<Vec3> out = new ArrayList<>();
        CityLife.Frame f = CityLife.frame();
        CityPlan.Parcel p = f == null ? null : CityBuilder.PLAN.byId(id);
        if (p == null) {
            return out;
        }

        for (int t = 2; t < p.depth() - 1; t++) {
            for (int u = 1; u < p.width() - 1; u++) {
                double[] aw = p.aw(u, t);
                net.minecraft.core.BlockPos q = net.minecraft.core.BlockPos.containing(f.world(aw[0], aw[1], 0.0));
                if (level.hasChunk(q.getX() >> 4, q.getZ() >> 4) && level.getBlockState(q).isAir() && level.getBlockState(q.above()).isAir() && level.getBlockState(q.below()).isSolidRender() && !level.canSeeSky(q)) {
                    out.add(Vec3.atBottomCenterOf(q));
                }
            }
        }

        return out;
    }

    /** Чей участок здесь: номер, если он куплен. */
    public static Integer ownedAt(net.minecraft.server.MinecraftServer server, int x, int z) {
        for (java.util.Map.Entry<Integer, double[]> e : owned(server).entrySet()) {
            CityPlan.Parcel p = CityBuilder.PLAN.byId(e.getKey());
            double half = Math.max(p.a1() - p.a0(), p.w1() - p.w0()) / 2.0 + 1.0;
            if (Math.abs(e.getValue()[0] - x) < half && Math.abs(e.getValue()[2] - z) < half) {
                return e.getKey();
            }
        }

        return null;
    }

    /** Дома игроков в городе: номер участка и его середина. */
    public static java.util.Map<Integer, double[]> owned(net.minecraft.server.MinecraftServer server) {
        java.util.Map<Integer, double[]> out = new java.util.HashMap<>();
        CityLife.Frame f = CityLife.frame();
        if (f != null) {
            for (Integer id : Country.get(server).owners.keySet()) {
                CityPlan.Parcel p = CityBuilder.PLAN.byId(id);
                if (p != null) {
                    Vec3 at = f.world((p.a0() + p.a1()) / 2.0, (p.w0() + p.w1()) / 2.0, 0.0);
                    out.put(id, new double[]{at.x, f.g(), at.z});
                }
            }
        }

        return out;
    }

    /** Ближайший адрес. */
    public static String near(double x, double z) {
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return RailConfig.get().foreignCity;
        }

        double[] aw = f.local(x, z);
        CityPlan.Parcel best = null;
        double bd = 70.0 * 70.0;
        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            double da = (p.a0() + p.a1()) / 2.0 - aw[0];
            double dw = (p.w0() + p.w1()) / 2.0 - aw[1];
            double d = da * da + dw * dw;
            if (d < bd) {
                bd = d;
                best = p;
            }
        }

        return best == null ? "окрестности города" : !best.name().isEmpty() ? best.name() : CityBuilder.PLAN.address(best);
    }

    /** Середина города. */
    public static Vec3 center() {
        CityLife.Frame f = CityLife.frame();
        return f == null ? null : f.world(0.0, 150.0, 0.0);
    }
}

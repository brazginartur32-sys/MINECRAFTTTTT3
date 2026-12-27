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

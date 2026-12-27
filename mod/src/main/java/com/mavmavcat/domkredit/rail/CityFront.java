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

    /** Случайная цель в городе. works — можно бить по Штадтверке. */
    public static Spot pick(ServerLevel level, Random rng, boolean works) {
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return null;
        }

        List<CityPlan.Parcel> l = new ArrayList<>();
        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            boolean depot = p.type() == CityPlan.Type.DEPOT;
            if (p.id() == CityPlan.TOWNHALL_ID || depot && !works) {
                continue;
            }

            l.add(p);
            if (depot) {
                l.add(p);
                l.add(p);
            }
        }

        if (l.isEmpty()) {
            return null;
        }

        CityPlan.Parcel p = l.get(rng.nextInt(l.size()));
        boolean depot = p.type() == CityPlan.Type.DEPOT;
        boolean street = !depot && rng.nextInt(4) == 0;
        // улица — в трёх клетках перед фасадом, дом — в середине участка
        double u = p.width() * (0.3 + rng.nextDouble() * 0.4);
        double[] aw = p.aw(u, street ? -3.0 : p.depth() * (0.35 + rng.nextDouble() * 0.3));
        Vec3 at = f.world(aw[0], aw[1], 0.0);
        int x = (int)Math.floor(at.x);
        int z = (int)Math.floor(at.z);
        int y = f.g() - 1;
        if (!street) {
            y = level.hasChunk(x >> 4, z >> 4) ? Math.max(y, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 2) : y + 6;
        }

        String name = !p.name().isEmpty() ? p.name() : CityBuilder.PLAN.address(p);
        return new Spot(x, y, z, depot ? 2 : street ? 1 : 0, name);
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

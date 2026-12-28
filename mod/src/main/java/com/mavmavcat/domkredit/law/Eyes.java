package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.entity.GuardEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Кто из охраны (в колонии) и полиции (в городе) видит игрока прямо сейчас, а кто только слышит шум. Заметил — вмешается:
 * драться и ломать «на глазах» нельзя, за углом — как повезёт.
 */
final class Eyes {
    /** Кто и как далеко разглядит: патрульный, дежурный, начальник, две вышки. */
    private static final int[][] GUARDS = {{Life.KABAN, 28}, {Life.BOYKO, 26}, {Life.WARDEN, 18}, {6, 62}, {7, 62}};
    /** Врач, повар, кладовщица, мастер: сами не крутят, но охрану позовут. */
    private static final int[] STAFF = {Life.ZOYA, Life.ZHORA, 3, Life.PETROVICH};

    private Eyes() {
    }

    /** Видит ли: не спит, смотрит примерно туда (вблизи — в любую сторону), и между ними нет стены. */
    static boolean sees(ModNpc o, Entity p, double far) {
        if (o == null || !o.isAlive() || o.isSleeping() || o.level() != p.level()) {
            return false;
        }

        double dx = p.getX() - o.getX();
        double dz = p.getZ() - o.getZ();
        double d = Math.hypot(dx, dz);
        if (d > far || !tower(o) && Math.abs(p.getY() - o.getY()) > 4.0) {
            return false;
        }

        if (d > 7.0) {
            double a = Math.toRadians(o.getYHeadRot());
            if ((-Math.sin(a) * dx + Math.cos(a) * dz) / d < -0.25) {
                return false;
            }
        }

        return o.hasLineOfSight(p);
    }

    static boolean tower(ModNpc o) {
        return o instanceof OfficerEntity f && (f.slot == 206 || f.slot == 207);
    }

    /** Кто из охраны колонии его видит; сперва те, кто может добежать. */
    static OfficerEntity guard(Entity p) {
        for (int[] g : GUARDS) {
            OfficerEntity o = Colony.person(g[0], (ServerLevel)p.level());
            if (sees(o, p, g[1])) {
                return o;
            }
        }

        return null;
    }

    /** Вольные: дерутся не при них — и они молчат. */
    static OfficerEntity staff(ServerPlayer p) {
        for (int i : STAFF) {
            OfficerEntity o = Colony.person(i, p.level());
            if (o != null && !Life.taken(o) && sees(o, p, 16.0)) {
                return o;
            }
        }

        return null;
    }

    /** Кто из ходячей охраны слышит шум за стеной. */
    static OfficerEntity ear(ServerPlayer p, double far) {
        for (int i : new int[]{Life.KABAN, Life.BOYKO}) {
            OfficerEntity o = Colony.person(i, p.level());
            if (o != null && o.isAlive() && !o.isSleeping() && o.distanceTo(p) < far && Math.abs(o.getY() - p.getY()) < 7.0) {
                return o;
            }
        }

        return null;
    }

    /** Полицейский (наряд, дежурный участка, конвой, солдат), который это видит; null — никого. */
    static ModNpc cop(ServerPlayer p, double far) {
        ModNpc best = null;
        for (ModNpc n : p.level().getEntitiesOfClass(ModNpc.class, p.getBoundingBox().inflate(far, 8.0, far), Eyes::police)) {
            if (sees(n, p, far) && (best == null || n.distanceTo(p) < best.distanceTo(p))) {
                best = n;
            }
        }

        return best;
    }

    /** Человек при погонах: может задержать сам. */
    static boolean police(ModNpc n) {
        if (n instanceof PoliceEntity || n instanceof GuardEntity) {
            return !n.isPuppet();
        }

        if (!(n instanceof OfficerEntity o) || o.isPuppet() || o.slot >= 200) {
            return false;
        }

        return switch (o.role()) {
            case OfficerEntity.DUTY, OfficerEntity.CHIEF, OfficerEntity.CONVOY, OfficerEntity.SOLDIER, OfficerEntity.FILTER -> true;
            default -> false;
        };
    }
}

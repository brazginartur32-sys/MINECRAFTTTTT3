package com.mavmavcat.domkredit.entity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

/** Подсказка дороги к цели: стрелка с расстоянием внизу экрана и столб света вблизи. */
public final class Guide {
    private static final String[] ARROWS = new String[]{"⬆ прямо", "⬈ правее", "➡ направо", "⬊ назад и направо", "⬇ назад", "⬋ назад и налево", "⬅ налево", "⬉ левее"};
    private static final String[] SIDES = new String[]{"юг", "юго-запад", "запад", "северо-запад", "север", "северо-восток", "восток", "юго-восток"};

    /** Куда показывали последним: по этому ходит автотест. */
    public static net.minecraft.world.phys.Vec3 last;

    private Guide() {
    }

    public static void point(ServerPlayer p, double x, double y, double z, String what) {
        last = new net.minecraft.world.phys.Vec3(x, y, z);
        double dist = Math.hypot(x - p.getX(), z - p.getZ());
        double want = Math.toDegrees(Math.atan2(-(x - p.getX()), z - p.getZ()));
        double rel = Mth.wrapDegrees(want - p.getYRot());
        String arrow = dist < 4.0 ? "✔ вы на месте" : ARROWS[Math.floorMod((int)Math.round(rel / 45.0), 8)];
        p.displayClientMessage(Component.literal("➜ " + what + " · " + Math.round(dist) + " бл · " + arrow).withStyle(ChatFormatting.GOLD), true);
        if (dist < 64.0) {
            ServerLevel level = p.level();
            for (int q = 0; q < 10; q++) {
                level.sendParticles(p, ParticleTypes.END_ROD, true, false, x, y + 0.5 + q * 0.9, z, 1, 0.05, 0.1, 0.05, 0.0);
            }
        }
    }

    /** «230 блоков на север». */
    public static String where(ServerPlayer p, double x, double z) {
        double dx = x - p.getX();
        double dz = z - p.getZ();
        int d = (int)Math.round(Math.hypot(dx, dz));
        return d < 6 ? "рядом с вами" : d + " бл. на " + SIDES[Math.floorMod((int)Math.round(Math.toDegrees(Math.atan2(-dx, dz)) / 45.0), 8)];
    }
}

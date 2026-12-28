package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.metro.MetroCarEntity;
import com.mavmavcat.domkredit.metro.MetroStandEntity;
import com.mavmavcat.domkredit.rail.RailCarEntity;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailRoute;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.rail.RailStandEntity;
import com.mavmavcat.domkredit.war.WarService;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Беглец в электричке или метро: бежать за поездом никто не станет — предупреждают станцию и ждут у дверей. */
final class Platform {
    /** Кто едет: звонили ли уже, метро ли это. */
    private static final Map<UUID, boolean[]> RIDE = new HashMap<>();

    private Platform() {
    }

    static void reset() {
        RIDE.clear();
    }

    static boolean aboard(ServerPlayer p) {
        Entity v = p.getRootVehicle();
        return v instanceof RailCarEntity || v instanceof RailStandEntity || metro(v);
    }

    private static boolean metro(Entity v) {
        return v instanceof MetroCarEntity || v instanceof MetroStandEntity;
    }

    private static boolean[] ride(ServerPlayer p) {
        return RIDE.computeIfAbsent(p.getUUID(), k -> new boolean[]{false, metro(p.getRootVehicle())});
    }

    /** Узнали в вагоне или сел в поезд на глазах у наряда: на станции уже знают. */
    static void call(ServerPlayer p) {
        ride(p)[0] = true;
    }

    /** Раз в секунду для того, кого ищут: true — наряд сейчас не высылать. */
    static boolean hold(ServerPlayer p, LawData.Record r, long now) {
        if (aboard(p)) {
            boolean[] w = ride(p);
            if (now >= r.nextPatrol) {
                if (!w[0]) {
                    w[0] = true;
                    say(p, w[1] ? "run.metro" : "run.train");
                }

                r.nextPatrol = now + 100L;
            }

            return true;
        }

        boolean[] w = RIDE.remove(p.getUUID());
        if (w == null || !w[0] || !p.isAlive()) {
            return false;
        }

        if ((w[1] || station(p)) && p.getRandom().nextInt(100) < 85 && Patrol.post(p)) {
            r.nextPatrol = now + 3000L;
            say(p, "run.platform");
            Scene.title(p, Component.literal("ВАС ВСТРЕЧАЮТ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Наряд ждал на станции").withStyle(ChatFormatting.YELLOW), 50);
        } else {
            r.nextPatrol = now + (35 + p.getRandom().nextInt(30)) * 20L;
            say(p, "run.missed");
        }

        Custody.dirty(p);
        return true;
    }

    private static void say(ServerPlayer p, String key) {
        com.mavmavcat.domkredit.ModChat.send(p, LawService.police(Lines.pick(p, key)));
    }

    private static boolean station(ServerPlayer p) {
        RailLine l = RailService.line();
        if (l == null) {
            return false;
        }

        for (RailRoute.Stop q : l.route.stops) {
            double[] a = l.route.at(q.s());
            if (Math.hypot(a[0] - p.getX(), a[2] - p.getZ()) < 48.0) {
                return true;
            }
        }

        return false;
    }
}

package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Может ли полиция сейчас кого-нибудь брать. В тревогу наряды сидят в укрытии, а разбитый участок никого не посылает, пока его
 * не отстроят. Розыск при этом никуда не девается: после отбоя (или ремонта) за человеком приедут.
 */
public final class Shift {
    static final int ON = 0;
    static final int ALARM = 1;
    static final int RUINS = 2;
    /** Что игроку уже сказали: причина и сколько секунд она длится. */
    private static final Map<UUID, int[]> TOLD = new HashMap<>();

    private Shift() {
    }

    static void reset() {
        TOLD.clear();
    }

    static boolean alarm() {
        return LifeWar.alarm();
    }

    static int why(MinecraftServer server) {
        return alarm() ? ALARM : PoliceHouse.broken(server) ? RUINS : ON;
    }

    /** Чем кончается сообщение о розыске: когда ждать наряд. */
    static String eta(MinecraftServer server, boolean hot) {
        return switch (why(server)) {
            case ALARM -> ". Но воет тревога: выедут после отбоя.";
            case RUINS -> ". Участок разбит: пока ищут по приметам, а приедут, когда его отстроят.";
            default -> hot ? ". Наряд уже в пути." : ". Скоро к вам приедут.";
        };
    }

    private static void say(ServerPlayer p, String key) {
        ModChat.send(p, LawService.police(Lines.pick(p, key)));
    }

    /** Уже предупредили — второй раз о том же не говорить. */
    static void told(ServerPlayer p) {
        TOLD.put(p.getUUID(), new int[]{why(p.level().getServer()), 0});
    }

    static void forget(ServerPlayer p) {
        TOLD.remove(p.getUUID());
    }

    /** Раз в секунду для каждого, кого ищут: true — выезда сейчас не будет. */
    static boolean hold(ServerPlayer p, LawData.Record r, long now) {
        MinecraftServer server = p.level().getServer();
        int why = why(server);
        int[] t = TOLD.computeIfAbsent(p.getUUID(), k -> new int[2]);
        if (why != t[0]) {
            int was = t[0];
            t[0] = why;
            t[1] = 0;
            if (why == ON) {
                r.nextPatrol = now + (was == RUINS ? 40 + p.getRandom().nextInt(30) : 25 + p.getRandom().nextInt(20)) * 20L;
                Custody.dirty(p);
            }

            if (!Breakout.chased(p)) {
                say(p, why == ALARM ? "halt.alarm" : why == RUINS ? "halt.ruins" : was == RUINS ? "halt.fixed" : "halt.clear");
            }
        }

        if (why == ON) {
            return false;
        }

        r.nextPatrol = Math.max(r.nextPatrol, now + 600L);
        t[1]++;
        if (why == RUINS && t[1] % 170 == 0) {
            say(p, "halt.search");
        }

        return true;
    }

    /** Каждый тик: участок чинят, даже если рядом никого нет, — иначе беглеца не взяли бы никогда. */
    static void tick(MinecraftServer server) {
        if (!TOLD.isEmpty() && PoliceHouse.broken(server) && TOLD.values().stream().anyMatch(t -> t[0] != ON)) {
            PoliceHouse.wake(server);
        }
    }
}

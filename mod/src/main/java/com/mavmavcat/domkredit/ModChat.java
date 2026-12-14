package com.mavmavcat.domkredit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class ModChat {
    private static final int WINDOW = 60;
    private static final Map<UUID, Map<String, Integer>> RECENT = new HashMap<>();

    private ModChat() {
    }

    public static void send(ServerPlayer p, Component message) {
        MinecraftServer server = p.level().getServer();
        int now = server == null ? 0 : server.getTickCount();
        String text = message.getString();
        Map<String, Integer> seen = RECENT.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        Integer last = seen.get(text);
        if (last == null || now - last < 0 || now - last >= 60) {
            seen.put(text, now);
            if (seen.size() > 64) {
                seen.values().removeIf(t -> now - t > 240 || now - t < 0);
            }

            p.sendSystemMessage(message);
        }
    }

    public static void forget(ServerPlayer p) {
        RECENT.remove(p.getUUID());
    }

    public static void reset() {
        RECENT.clear();
    }
}

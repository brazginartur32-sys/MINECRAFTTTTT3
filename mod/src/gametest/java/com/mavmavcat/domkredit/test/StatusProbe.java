package com.mavmavcat.domkredit.test;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Отладка: раз в 10 с пишет в лог состояние дорог, метро и электрички (только с -Ddkm.probe). */
public class StatusProbe implements ModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-PROBE");
    private static long started;

    @Override
    public void onInitialize() {
        if (System.getProperty("dkm.probe") == null) {
            return;
        }
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (started == 0L) {
                started = System.currentTimeMillis();
            }
            if (server.getTickCount() % 200 == 0) {
                LOG.info("t={}s | дороги: {} | метро: {} | электричка: {}",
                        (System.currentTimeMillis() - started) / 1000L,
                        call("com.mavmavcat.domkredit.road.RoadService", "debugInfo", server),
                        net("com.mavmavcat.domkredit.metro.MetroNet", server) + " прогресс " + call("com.mavmavcat.domkredit.metro.MetroService", "progress", server) + "%",
                        net("com.mavmavcat.domkredit.rail.RailNet", server) + " прогресс " + call("com.mavmavcat.domkredit.rail.RailService", "progress", server) + "%");
            }
        });
    }

    private static Object call(String cls, String m, MinecraftServer s) {
        try {
            return Class.forName(cls).getMethod(m, MinecraftServer.class).invoke(null, s);
        } catch (Throwable t) {
            return "?" + t.getClass().getSimpleName();
        }
    }

    private static String net(String cls, MinecraftServer s) {
        try {
            Object n = Class.forName(cls).getMethod("get", MinecraftServer.class).invoke(null, s);
            Object planned = n.getClass().getField("planned").get(n);
            Object failure = n.getClass().getField("failure").get(n);
            return "planned=" + planned + (String.valueOf(failure).isEmpty() ? "" : " failure=" + failure);
        } catch (Throwable t) {
            return "?" + t.getClass().getSimpleName();
        }
    }
}

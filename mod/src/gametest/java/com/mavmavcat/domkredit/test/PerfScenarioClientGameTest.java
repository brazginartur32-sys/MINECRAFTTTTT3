package com.mavmavcat.domkredit.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;

/**
 * Замер нагрузки мода (включается -Ddkm.perfTest). Пишет в лог «PERF» строки:
 * фаза, мс на тик (клиент+кадр+сервер в связке), сглаженный тик сервера, сущностей рядом.
 * Профиль CPU пишет JFR (см. build.gradle), фазы отмечены временем.
 */
public class PerfScenarioClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("PERF");

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.perfTest") == null) {
            return;
        }
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(6);
            mc.options.simulationDistance().set(5);
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false)
                .adjustSettings(s -> s.setSeed("12345")).create()) {
            sp.getClientWorld().waitForChunksDownload();
            long t0 = System.currentTimeMillis();
            boolean done = false;
            for (int i = 0; i < 12 * 60 / 5 && !done; i++) {
                ctx.waitTicks(100);
                done = sp.getServer().computeOnServer(PerfScenarioClientGameTest::railPlanned);
            }
            LOG.info("PERF проект готов={} за {} с", done, (System.currentTimeMillis() - t0) / 1000L);

            phase(ctx, sp, "spawn", 600);

            int[] st = sp.getServer().computeOnServer(PerfScenarioClientGameTest::station);
            if (st != null) {
                sp.getServer().runCommand("tp @p " + st[0] + " " + (st[1] + 2) + " " + st[2]);
                sp.getClientWorld().waitForChunksDownload();
                ctx.waitTicks(200);
                phase(ctx, sp, "station", 800);
            }

            sp.getServer().runCommand("execute as @p run dkrail city");
            sp.getClientWorld().waitForChunksDownload();
            ctx.waitTicks(400);
            ctx.takeScreenshot("perf_city");
            phase(ctx, sp, "city", 800);

            sp.getServer().runOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                try {
                    Class.forName("com.mavmavcat.domkredit.bank.BankService").getMethod("sync", ServerPlayer.class, boolean.class, String.class)
                            .invoke(null, p, true, null);
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException(e);
                }
            });
            ctx.waitTicks(20);
            ctx.runOnClient(mc -> open(mc.screen, "CATALOG"));
            ctx.waitTicks(100);
            phase(ctx, sp, "phone_catalog", 400);
            ctx.runOnClient(mc -> open(mc.screen, "MARKET"));
            ctx.waitTicks(100);
            phase(ctx, sp, "phone_market", 400);
            ctx.getInput().pressKey(256);
            ctx.getInput().pressKey(256);
            ctx.waitTicks(10);
        }
        LOG.info("PERF: ГОТОВО");
    }

    private static boolean want(String name) {
        String only = System.getProperty("dkm.perfPhases");
        return only == null || only.isEmpty() || ("," + only + ",").contains("," + name + ",");
    }

    private static void phase(ClientGameTestContext ctx, TestSingleplayerContext sp, String name, int ticks) {
        if (!want(name)) {
            return;
        }
        ctx.runOnClient(mc -> timing());
        LOG.info("PERF-PHASE-START {} {}", name, System.currentTimeMillis());
        long start = System.nanoTime();
        int chunk = 100;
        double worst = 0;
        for (int done = 0; done < ticks; done += chunk) {
            long a = System.nanoTime();
            ctx.waitTicks(chunk);
            double ms = (System.nanoTime() - a) / 1e6 / chunk;
            worst = Math.max(worst, ms);
        }
        double avg = (System.nanoTime() - start) / 1e6 / ticks;
        float server = sp.getServer().computeOnServer(MinecraftServer::getCurrentSmoothedTickTime);
        int ents = sp.getServer().computeOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().get(0);
            return p.level().getEntities(p, p.getBoundingBox().inflate(128)).size();
        });
        String t = ctx.computeOnClient(mc -> timing());
        LOG.info("PERF-PHASE-END {} {} | мс/тик (кадр+клиент+сервер) средн {} худш {} | тик сервера {} мс | сущностей в 128 бл: {} | клиентский код мода: {}",
                name, System.currentTimeMillis(), String.format("%.1f", avg), String.format("%.1f", worst), String.format("%.1f", server), ents, t);
    }

    private static String timing() {
        try {
            return (String) Class.forName("com.mavmavcat.domkredit.client.PerfTimer").getMethod("drain").invoke(null);
        } catch (ReflectiveOperationException e) {
            return "?";
        }
    }

    private static boolean railPlanned(MinecraftServer s) {
        try {
            Object net = Class.forName("com.mavmavcat.domkredit.rail.RailNet").getMethod("get", MinecraftServer.class).invoke(null, s);
            return (Boolean) net.getClass().getField("planned").get(net);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static int[] station(MinecraftServer s) {
        try {
            Object line = Class.forName("com.mavmavcat.domkredit.rail.RailService").getMethod("line").invoke(null);
            if (line == null) return null;
            Object route = line.getClass().getField("route").get(line);
            Object[] stops = (Object[]) route.getClass().getField("stops").get(route);
            double sPos = (Double) stops[0].getClass().getMethod("s").invoke(stops[0]);
            double[] p = (double[]) route.getClass().getMethod("at", double.class).invoke(route, sPos);
            return new int[]{(int) p[0], (int) p[1], (int) p[2]};
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void open(Screen screen, String page) {
        if (screen == null) return;
        try {
            screen.getClass().getMethod("openPage", String.class).invoke(screen, page);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}

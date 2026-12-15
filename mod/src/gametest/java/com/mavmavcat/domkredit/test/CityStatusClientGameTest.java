package com.mavmavcat.domkredit.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;

/**
 * Обычный (не плоский) мир: пока мод проектирует дороги/метро/электричку, игрок видит подсказку
 * над хотбаром, а в конце — сообщение, где вокзал. Заодно меряем, сколько длится проектирование.
 */
public class CityStatusClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-TEST");

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.cityTest") == null) {
            LOG.info("DKM-TEST: тест города пропущен (нет -Ddkm.cityTest)");
            return;
        }
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).create()) {
            sp.getClientWorld().waitForChunksDownload();
            ctx.waitTicks(100);
            String bar = ctx.computeOnClient(CityStatusClientGameTest::overlay);
            LOG.info("DKM-TEST подсказка над хотбаром: {}", bar);
            ctx.takeScreenshot("dkm_city_01_planning");
            if (bar == null || !bar.contains("проектирую")) {
                throw new AssertionError("Нет подсказки о проектировании, над хотбаром: " + bar);
            }
            long t0 = System.currentTimeMillis();
            boolean done = false;
            for (int i = 0; i < 25 * 60 / 5 && !done; i++) {
                ctx.waitTicks(100);
                done = sp.getServer().computeOnServer(CityStatusClientGameTest::planned);
                if (i % 6 == 0) {
                    LOG.info("DKM-TEST ждём проект… {} с, над хотбаром: {}", (System.currentTimeMillis() - t0) / 1000L,
                            ctx.computeOnClient(CityStatusClientGameTest::overlay));
                }
            }
            if (!done) {
                throw new AssertionError("Электричка не спроектировалась за 25 минут");
            }
            LOG.info("DKM-TEST электричка спроектирована через {} с после входа в мир", (System.currentTimeMillis() - t0) / 1000L);
            ctx.waitTicks(60);
            ctx.takeScreenshot("dkm_city_02_ready");
            LOG.info("DKM-TEST: ТЕСТ ГОРОДА ПРОЙДЕН");
        }
    }

    private static boolean planned(MinecraftServer s) {
        try {
            Object net = Class.forName("com.mavmavcat.domkredit.rail.RailNet").getMethod("get", MinecraftServer.class).invoke(null, s);
            return (Boolean) net.getClass().getField("planned").get(net);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static String overlay(Minecraft mc) {
        try {
            Field f = mc.gui.getClass().getDeclaredField("overlayMessageString");
            f.setAccessible(true);
            Object c = f.get(mc.gui);
            return c instanceof Component comp ? comp.getString() : null;
        } catch (ReflectiveOperationException e) {
            return "<нет поля: " + e + ">";
        }
    }
}

package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.rail.CityBuilder;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.CityNpcEntity;
import com.mavmavcat.domkredit.rail.RailNet;
import com.mavmavcat.domkredit.rail.RailService;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Прогулка по Штайнбургу (включается DKM_TOWN_TEST): снимки улиц и домов, ходят ли жители, не толпятся ли,
 * плавно ли идут часы, экран начальника.
 */
public class TownClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-TOWN");
    /** Имя, откуда {a, w, высота}, куда смотрим {a, w, высота}. */
    private static final Object[][] VIEWS = new Object[][]{
        {"square", -30.0, 74.0, 3.0, 4.0, 46.0, 8.0},
        {"avenue", 5.0, 80.0, 2.0, -2.0, 130.0, 6.0},
        {"market", -20.0, 152.0, 4.0, 8.0, 178.0, 2.0},
        {"townhall", 0.5, 168.0, 3.0, 0.5, 200.0, 12.0},
        {"villas", -70.0, 100.0, 2.6, -72.0, 116.0, 4.0},
        {"oldtown", 46.5, 128.0, 2.6, 66.0, 142.0, 4.0},
        {"church", 46.5, 184.0, 3.0, 70.0, 205.0, 12.0},
        {"quay", -40.0, 263.0, 3.0, 20.0, 268.0, 3.0},
        {"riverhouses", 20.0, 296.0, 9.0, 34.0, 250.0, 5.0},
        {"workers", 30.0, -14.0, 3.0, 50.0, -36.0, 2.0},
        {"blocks", -90.0, 126.0, 3.0, -110.0, 145.0, 9.0},
        {"park", -46.0, 152.0, 5.0, -70.0, 172.0, 1.0},
        {"roofs", -60.0, 40.0, 60.0, 10.0, 160.0, 0.0}
    };
    private int failures;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.townTest") == null) {
            return;
        }

        ctx.runOnClient(mc -> mc.options.renderDistance().set(6));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (slow > 0) {
                try {
                    Thread.sleep(slow);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getProperty("dkm.seed", "12345"))).create()) {
            // чанки ждём сами: пока сервер занят планом мира, штатное ожидание не дожидается
            ctx.waitTicks(200);
            sp.getServer().runCommand("gamemode creative @p");
            sp.getServer().runCommand("weather clear");
            boolean planned = false;
            for (int i = 0; i < 300 && !planned; i++) {
                ctx.waitTicks(100);
                planned = sp.getServer().computeOnServer(s -> RailNet.get(s).planned && RailService.line() != null && RailService.debugBuildCity(s, 0L) != Integer.MAX_VALUE);
            }

            int left = 1;
            for (int i = 0; i < 80 && left > 0; i++) {
                left = sp.getServer().computeOnServer(s -> RailService.debugBuildCity(s, 3000L));
                ctx.waitTicks(1);
            }

            LOG.info("DKM-TOWN: город построен, осталось {}", left);
            ctx.runOnClient(mc -> mc.options.renderDistance().set(9));
            time(sp, 2500L);
            sp.getServer().runOnServer(s -> {
                player(s).getAbilities().flying = true;
                player(s).onUpdateAbilities();
            });
            for (Object[] v : VIEWS) {
                look(ctx, sp, v);
                ctx.waitTicks(70);
                ctx.runOnClient(mc -> mc.options.hideGui = true);
                ctx.waitTicks(4);
                ctx.takeScreenshot("town_" + v[0]);
                ctx.runOnClient(mc -> mc.options.hideGui = false);
            }

            double[] in = sp.getServer().computeOnServer(s -> CityBuilder.debugHouseView());
            if (in != null) {
                aim(ctx, sp, new Vec3(in[0], in[1], in[2]), new Vec3(in[3], in[4], in[5]));
                ctx.waitTicks(60);
                ctx.takeScreenshot("town_inside");
            }

            // жители: идут на работу, гуляют вечером
            for (long[] t : new long[][]{{900L, 1L}, {12800L, 2L}}) {
                time(sp, t[0]);
                look(ctx, sp, t[1] == 1L ? VIEWS[1] : VIEWS[2]);
                ctx.waitTicks(80);
                this.walk(ctx, sp, t[0]);
                ctx.takeScreenshot("town_people_" + t[1]);
            }

            this.clock(ctx, sp);
            this.boss(ctx, sp);
            LOG.info("DKM-TOWN: провалов {}", this.failures);
            if (this.failures > 0) {
                throw new AssertionError("город: провалов " + this.failures);
            }
        }
    }

    private void walk(ClientGameTestContext ctx, TestSingleplayerContext sp, long tod) {
        Map<Integer, double[]> first = new HashMap<>();
        Map<Integer, Double> path = new HashMap<>();
        Map<Integer, double[]> last = new HashMap<>();
        Map<Integer, Integer> streetTicks = new HashMap<>();
        Map<String, Integer> pairs = new java.util.TreeMap<>();
        double worstLag = 0.0;
        int close = 0;
        int samples = 0;
        int most = 0;
        for (int k = 0; k < 40; k++) {
            List<double[]> at = sp.getServer().computeOnServer(CityLife::debugFolk);
            most = Math.max(most, at.size());
            samples++;
            for (double[] q : at) {
                int id = (int)q[0];
                first.putIfAbsent(id, q);
                double[] l = last.put(id, q);
                if (l != null) {
                    path.merge(id, Math.hypot(q[1] - l[1], q[2] - l[2]), Double::sum);
                    if (l[3] == 1.0 && q[3] == 1.0) {
                        streetTicks.merge(id, 1, Integer::sum);
                    }
                }

                worstLag = Math.max(worstLag, Math.abs(q[4]));
                for (double[] w : at) {
                    if (w[0] < q[0] && Math.hypot(w[1] - q[1], w[2] - q[2]) < 0.6 && w[3] != 1.0 && q[3] != 1.0) {
                        close++;
                        pairs.merge((int)w[0] + "+" + (int)q[0] + String.format(Locale.ROOT, " у %.1f,%.1f", q[1], q[2]), 1, Integer::sum);
                    }
                }
            }

            ctx.waitTicks(20);
        }

        int walkers = 0;
        int stuck = 0;
        for (Map.Entry<Integer, Integer> e : streetTicks.entrySet()) {
            if (e.getValue() >= 8) {
                walkers++;
                // шаг жителя — примерно 2,3 блока в секунду
                if (path.getOrDefault(e.getKey(), 0.0) < e.getValue() * 1.0) {
                    stuck++;
                    LOG.info("DKM-TOWN: стоит на улице: {} {}", e.getKey(), java.util.Arrays.toString(last.get(e.getKey())));
                }
            }
        }

        LOG.info(String.format(Locale.ROOT, "DKM-TOWN: время %d: жителей рядом до %d, всего показалось %d, шли по улицам %d, застряли %d, стоят вплотную (сумма за %d с) %d, отставание до %.1f",
            tod, most, first.size(), walkers, stuck, samples, close, worstLag));
        LOG.info("DKM-TOWN: вплотную: {}; тик сервера {} мс", pairs, String.format(Locale.ROOT, "%.1f", (double)sp.getServer().computeOnServer(CityLife::debugTickMs)));
        this.check("жители есть (" + most + ")", most >= 6);
        this.check("идут по улицам: " + walkers, walkers >= 3);
        this.check("не застревают: " + stuck, stuck <= walkers / 6);
        this.check("не толпятся: " + close, close <= samples / 4);
    }

    /** Часы на клиенте при медленном сервере не идут назад и не прыгают. */
    private void clock(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        long[] back = new long[]{0L, 0L, 0L};
        long prev = ctx.computeOnClient(mc -> mc.level.getDayTime());
        sp.getServer().runOnServer(s -> slow = 75);
        for (int k = 0; k < 400; k++) {
            ctx.waitTicks(1);
            long now = ctx.computeOnClient(mc -> mc.level.getDayTime());
            back[0] = Math.min(back[0], now - prev);
            back[1] = Math.max(back[1], now - prev);
            prev = now;
        }

        sp.getServer().runOnServer(s -> slow = 0);
        LOG.info("DKM-TOWN: часы клиента: шаг за тик от {} до {}", back[0], back[1]);
        this.check("часы не идут назад", back[0] >= 0L);
        this.check("часы не прыгают вперёд", back[1] <= 3L);
    }

    static volatile int slow;

    private void boss(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        for (int slot : new int[]{1020, 1030}) {
            Vec3 at = sp.getServer().computeOnServer(s -> CityLife.debugPost(slot, 2.5));
            Vec3 to = sp.getServer().computeOnServer(s -> CityLife.debugPost(slot, 0.0));
            time(sp, 3000L);
            aim(ctx, sp, at.add(0.0, 1.62, 0.0), to.add(0.0, 1.4, 0.0));
            ctx.waitTicks(100);
            ctx.takeScreenshot("town_boss_" + slot);
            boolean found = ctx.computeOnClient(mc -> {
                for (var e : mc.level.entitiesForRendering()) {
                    if (e instanceof CityNpcEntity n && n.role() == CityNpcEntity.BOSS && n.distanceTo(mc.player) < 6.0F) {
                        mc.gameMode.interact(mc.player, n, net.minecraft.world.InteractionHand.MAIN_HAND);
                        return true;
                    }
                }

                return false;
            });
            this.check("начальник " + slot + " на месте", found);
            ctx.waitTicks(30);
            ctx.takeScreenshot("town_boss_screen_" + slot);
            ctx.runOnClient(mc -> mc.setScreen(null));
            ctx.waitTicks(5);
        }
    }

    private void check(String what, boolean ok) {
        LOG.info("DKM-TOWN: {} {}", ok ? "OK" : "ПРОВАЛ", what);
        this.failures += ok ? 0 : 1;
    }

    private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    private static void time(TestSingleplayerContext sp, long tod) {
        sp.getServer().runOnServer(s -> {
            for (ServerLevel l : s.getAllLevels()) {
                long d = l.getDayTime();
                l.setDayTime(d - Math.floorMod(d, 24000L) + tod + (Math.floorMod(d, 24000L) > tod ? 24000L : 0L));
            }
        });
    }

    private static void look(ClientGameTestContext ctx, TestSingleplayerContext sp, Object[] v) {
        Vec3 from = sp.getServer().computeOnServer(s -> CityLife.point((double)v[1], (double)v[2], (double)v[3]));
        Vec3 to = sp.getServer().computeOnServer(s -> CityLife.point((double)v[4], (double)v[5], (double)v[6]));
        aim(ctx, sp, from, to);
    }

    /** from — где глаза. */
    private static void aim(ClientGameTestContext ctx, TestSingleplayerContext sp, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float)-Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        sp.getServer().runOnServer(s -> player(s).teleportTo(s.overworld(), from.x, from.y - 1.62, from.z, java.util.Set.of(), yaw, pitch, false));
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> {
            Minecraft.getInstance().player.setYRot(yaw);
            Minecraft.getInstance().player.setXRot(pitch);
        });
    }
}

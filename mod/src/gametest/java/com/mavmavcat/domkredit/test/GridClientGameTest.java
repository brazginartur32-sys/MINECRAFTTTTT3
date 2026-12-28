package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.grid.GridData;
import com.mavmavcat.domkredit.grid.GridService;
import com.mavmavcat.domkredit.power.DtekService;
import com.mavmavcat.domkredit.road.RoadNet;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Электростанция, провода, фонари и блэкаут (включается -Ddkm.gridTest). */
public class GridClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-GRID");
    private int failures;

    private void check(String what, boolean ok) {
        if (ok) {
            LOG.info("DKM-GRID OK: {}", what);
        } else {
            this.failures++;
            LOG.error("DKM-GRID FAIL: {}", what);
        }
    }

    private static int[] lamps(TestSingleplayerContext sp) {
        return sp.getServer().computeOnServer(s -> GridService.debugLamps(s.overworld()));
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.gridTest") == null) {
            return;
        }

        String seed = System.getProperty("dkm.seed", "777");
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(9);
            mc.options.simulationDistance().set(5);
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
            ctx.waitTicks(100);
            sp.getServer().runCommand("gamemode spectator @p");
            sp.getServer().runCommand("time set noon");
            boolean ready = false;
            for (int i = 0; i < 100 && !ready; i++) {
                ctx.waitTicks(60);
                ready = sp.getServer().computeOnServer(GridService::ready);
            }

            this.check("станция построена", ready);
            if (!ready) {
                return;
            }

            // четыре вида: от ворот, сверху сбоку, распредустройство вблизи, линия вдоль дороги
            double[][] eye = sp.getServer().computeOnServer(s -> {
                GridData d = GridData.get(s);
                return new double[][]{
                    {d.wx(28, -34), d.y + 26, d.wz(28, -34), d.wx(28, 24), d.y + 10, d.wz(28, 24)},
                    {d.wx(-22, -16), d.y + 34, d.wz(-22, -16), d.wx(28, 24), d.y + 8, d.wz(28, 24)},
                    {d.wx(27, 3), d.y + 5, d.wz(27, 3), d.wx(10, 14), d.y + 5, d.wz(10, 14)},
                };
            });
            for (int i = 0; i < eye.length; i++) {
                this.shot(ctx, sp, eye[i], "grid_station" + i, i == 0 ? 400 : 100);
            }

            double[] line = sp.getServer().computeOnServer(s -> {
                GridData d = GridData.get(s);
                for (int i = 8; i < d.poles.size(); i++) {
                    GridData.Pole p = d.poles.get(i);
                    if (p.built && p.parent > 0) {
                        GridData.Pole q = d.poles.get(p.parent);
                        double len = Math.hypot(q.x - p.x, q.z - p.z);
                        return new double[]{p.x - (q.x - p.x) / len * 14 + 5, p.y + 1, p.z - (q.z - p.z) / len * 14 + 5, q.x, q.y - 3, q.z};
                    }
                }

                return null;
            });
            if (line != null) {
                this.shot(ctx, sp, line, "grid_line", 300);
            }

            // посёлок ночью
            double[] hub = sp.getServer().computeOnServer(s -> {
                RoadNet n = RoadNet.get(s);
                return new double[]{n.hubX - 26, n.hubY + 14, n.hubZ - 26, n.hubX, n.hubY + 1, n.hubZ};
            });
            this.shot(ctx, sp, hub, "grid_day", 300);
            int[] day = lamps(sp);
            this.check("днём фонари не горят (" + day[1] + " из " + day[0] + ")", day[0] > 3 && day[1] == 0);
            sp.getServer().runCommand("time set 15000");
            ctx.waitTicks(120);
            int[] night = lamps(sp);
            this.check("ночью горят (" + night[1] + " из " + night[0] + ")", night[1] == night[0]);
            ctx.takeScreenshot("grid_night");
            sp.getServer().runOnServer(s -> {
                DtekService.debugAnnounce(s, 1);
                DtekService.debugShift(s, -10L);
            });
            ctx.waitTicks(120);
            int[] out = lamps(sp);
            this.check("по графику ДТЕК фонари погасли (" + out[1] + " горит)", out[1] == 0 && sp.getServer().computeOnServer(DtekService::outageNow));
            ctx.takeScreenshot("grid_outage");
            sp.getServer().runOnServer(DtekService::debugClear);
            ctx.waitTicks(120);
            int[] back = lamps(sp);
            // пока шла проверка, могли догрузиться новые куски города — сравниваем с тем, что есть сейчас
            this.check("свет вернулся (" + back[1] + " из " + back[0] + ", раньше " + night[0] + "; отключение " + sp.getServer().computeOnServer(DtekService::outageNow) + ")", back[1] == back[0]);
            sp.getServer().runOnServer(s -> GridService.strike(s, BankService.now(s) + 400L));
            boolean blink = false;
            for (int i = 0; i < 30; i++) {
                ctx.waitTicks(1);
                int[] l = lamps(sp);
                blink |= i > 1 && l[1] == l[0];
            }

            this.check("после попадания моргнуло", blink);
            // сервер под нагрузкой отстаёт от игрока: ждём его тактов, а не наших
            int t = 30;
            int still = lamps(sp)[1];
            while (still > 0 && t < 200) {
                ctx.waitTicks(5);
                t += 5;
                still = lamps(sp)[1];
                LOG.info("DKM-GRID через {} тиков горит {}, такт сервера {}: {}", t, still, sp.getServer().computeOnServer(s -> s.getTickCount()), sp.getServer().computeOnServer(GridService::debugState));
            }

            this.check("после попадания темно через " + t + " тиков (" + still + ")", still == 0);
            ctx.waitTicks(20);
            this.check("и дальше темно (" + lamps(sp)[1] + ")", lamps(sp)[1] == 0);
            ctx.waitTicks(470);
            this.check("станцию починили — свет есть (" + lamps(sp)[1] + ")", lamps(sp)[1] == night[0]);
        }

        LOG.info("DKM-GRID: ОШИБОК: {}", this.failures);
    }

    private void shot(ClientGameTestContext ctx, TestSingleplayerContext sp, double[] e, String name, int wait) {
        double dx = e[3] - e[0];
        double dy = e[4] - e[1] - 1.6;
        double dz = e[5] - e[2];
        sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.1f %.1f %.1f %.1f %.1f", e[0], e[1], e[2], Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)))));
        ctx.waitTicks(wait);
        ctx.takeScreenshot(name);
    }
}

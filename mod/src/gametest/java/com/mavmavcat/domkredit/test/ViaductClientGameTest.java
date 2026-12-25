package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.rail.RailRoute;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.rail.RailSpans;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Виадуки электрички на снимках (включается -Ddkm.viaTest): сбоку и вдоль пути, с дорогами под ними. */
public class ViaductClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-VIA");

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.viaTest") == null) {
            return;
        }

        String seed = System.getProperty("dkm.seed", "31337");
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(9);
            mc.options.simulationDistance().set(5);
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
            ctx.waitTicks(200);
            sp.getServer().runCommand("gamemode spectator @p");
            sp.getServer().runCommand("time set noon");
            boolean ready = false;
            for (int i = 0; i < 400 && !ready; i++) {
                ctx.waitTicks(100);
                ready = sp.getServer().computeOnServer(s -> RoadNet.get(s).ready && RoadNet.get(s).rail > 2 && RailService.line() != null && RailService.corridorReady());
            }

            LOG.info("DKM-VIA: готово={} {}", ready, sp.getServer().computeOnServer(s -> RailSpans.describe()));
            List<double[]> places = sp.getServer().computeOnServer(s -> RailSpans.debugPlaces());
            int shot = 0;
            String only = System.getenv("DKM_VIA_ONLY");
            for (int i = 0; i < places.size() && shot < 14; i++) {
                if (only != null && !("," + only + ",").contains("," + i + ",")) {
                    continue;
                }

                double mid = (places.get(i)[0] + places.get(i)[1]) / 2.0;
                double[] at = sp.getServer().computeOnServer(s -> {
                    RailRoute r = RailService.line().route;
                    double[] c = r.at(mid);
                    double[] f = r.dir(mid);
                    return new double[]{c[0], c[1], c[2], f[0], f[1]};
                });
                for (int o = -64; o <= 64; o += 32) {
                    int x = (int)(at[0] + at[3] * o);
                    int z = (int)(at[2] + at[4] * o);
                    sp.getServer().runOnServer(s -> {
                        RoadService.buildAround(s, x, z);
                        RailService.debugBuildAround(s, x, z, 4);
                    });
                    ctx.waitTicks(2);
                }

                // со стороны трассы и с другой стороны, оба раза чуть выше полотна
                for (int side : new int[]{-1, 1}) {
                    double dx = -at[4] * side;
                    double dz = at[3] * side;
                    double yaw = Math.toDegrees(Math.atan2(dx, -dz)) + 25.0 * side;
                    String tp = String.format(Locale.ROOT, "tp @p %.1f %.1f %.1f %.1f 18", at[0] + dx * (side > 0 ? 95 : 55) - at[3] * 30, at[1] + 14, at[2] + dz * (side > 0 ? 95 : 55) - at[4] * 30, yaw);
                    sp.getServer().runCommand(tp);
                    ctx.waitTicks(only != null ? 700 : 160);
                    ctx.takeScreenshot(String.format(Locale.ROOT, "via_%s_%d_%s", seed, i, side > 0 ? "right" : "left"));
                    LOG.info("DKM-VIA: снимок {} s={} {}", i, (int)mid, tp);
                    shot++;
                }
            }
        }

        LOG.info("DKM-VIA: ГОТОВО");
    }
}

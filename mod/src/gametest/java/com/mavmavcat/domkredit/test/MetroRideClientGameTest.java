package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.metro.MetroCarEntity;
import com.mavmavcat.domkredit.metro.MetroNet;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.metro.TrainBoarding;
import com.mavmavcat.domkredit.road.RoadNet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Поездка в метро (включается -Ddkm.rideTest): строим всё метро, садим игрока в вагон и едем.
 * Каждый тик на клиенте смотрим:
 * - не оказалась ли камера внутри блока (это и есть «чёрный блок» перед глазами);
 * - есть ли у клиента чанки впереди по ходу (нет — под землёй видна чёрная пустота);
 * - ровно ли едет поезд (резкие скачки скорости между тиками = «дёргается»).
 */
public class MetroRideClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-RIDE");

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.rideTest") == null) {
            return;
        }

        String seed = System.getProperty("dkm.seed", "12345");
        int seconds = Integer.getInteger("dkm.rideSeconds", 180);
        int render = Integer.getInteger("dkm.render", 6);
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(render);
            mc.options.simulationDistance().set(5);
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
            // чанки ждём сами: пока сервер занят планом мира, штатное ожидание не дожидается
            ctx.waitTicks(200);
            sp.getServer().runCommand("gamemode creative @p");
            long t0 = System.currentTimeMillis();
            boolean planned = false;
            for (int i = 0; i < 25 * 12 && !planned; i++) {
                ctx.waitTicks(100);
                planned = sp.getServer().computeOnServer(s -> RoadNet.get(s).ready && MetroNet.get(s).planned && MetroService.line() != null
                    && com.mavmavcat.domkredit.rail.RailNet.get(s).planned);
            }

            LOG.info("DKM-RIDE: метро спроектировано={} за {} с", planned, (System.currentTimeMillis() - t0) / 1000L);
            if (!planned) {
                return;
            }

            // электричка после проекта просит метро перестроить чанки на пересечении — достраиваем, пока метро не откроется
            for (int round = 0; round < 40; round++) {
                int left = Integer.MAX_VALUE;
                while (left > 0) {
                    left = sp.getServer().computeOnServer(s -> MetroService.debugBuildSome(s, 24));
                    ctx.waitTicks(2);
                }

                ctx.waitTicks(40);
                if (sp.getServer().computeOnServer(MetroService::open) && sp.getServer().computeOnServer(s -> MetroService.debugBuildSome(s, 0)) == 0) {
                    break;
                }
            }

            LOG.info("DKM-RIDE: метро построено за {} с, открыто={}", (System.currentTimeMillis() - t0) / 1000L, sp.getServer().computeOnServer(MetroService::open));
            // сама траектория: нет ли места, где поза вагона скачет за один тик (разрыв пути, стык круга, станция)
            LOG.info("DKM-RIDE: траектория: {}", (Object) sp.getServer().computeOnServer(s -> {
                com.mavmavcat.domkredit.metro.MetroLine l = MetroService.line();
                StringBuilder sb = new StringBuilder();
                for (int track = 0; track < 2; track++) {
                    double period = l.tracks[track].period;
                    com.mavmavcat.domkredit.metro.MetroLine.Pose prev = null;
                    double maxStep = 0.0;
                    int bad = 0;
                    StringBuilder ex = new StringBuilder();
                    for (double t = 0; t <= period * 20.0 + 40.0; t += 1.0) {
                        com.mavmavcat.domkredit.metro.MetroLine.Pose p = l.pose(track, 0, 0, t);
                        if (prev != null) {
                            double d = Math.sqrt(Math.pow(p.x() - prev.x(), 2) + Math.pow(p.y() - prev.y(), 2) + Math.pow(p.z() - prev.z(), 2));
                            maxStep = Math.max(maxStep, d);
                            if (d > 4.0) {
                                bad++;
                                if (ex.length() < 300) {
                                    ex.append(String.format(Locale.ROOT, " t=%.0f(%.1f бл)", t, d));
                                }
                            }
                        }

                        prev = p;
                    }

                    sb.append(String.format(Locale.ROOT, "путь %d: круг %.0f с, макс шаг %.2f бл/тик, скачков %d%s; ", track, period, maxStep, bad, ex));
                }

                return sb.toString();
            }));
            // встаём на первую станцию: вагоны появляются только рядом с игроком
            sp.getServer().runOnServer(s -> {
                com.mavmavcat.domkredit.metro.MetroLine.Station st = MetroService.line().stations[0];
                ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                s.overworld().getChunk(st.px >> 4, st.pz >> 4);
                p.teleportTo(s.overworld(), st.px + 0.5, st.y0 + 3.0, st.pz + 0.5, java.util.Set.of(), 0.0F, 0.0F, false);
            });
            ctx.waitTicks(100);
            ctx.waitTicks(100);
            // садимся в первый вагон ближайшего к игроку поезда
            boolean seated = false;
            for (int attempt = 0; attempt < 60 && !seated; attempt++) {
                seated = sp.getServer().computeOnServer(MetroRideClientGameTest::board);
                if (!seated) {
                    ctx.waitTicks(40);
                }
            }

            LOG.info("DKM-RIDE: сел в вагон={}", seated);
            if (!seated) {
                return;
            }

            Stats st = new Stats();
            for (int i = 0; i < seconds * 20; i++) {
                ctx.waitTick();
                ctx.runOnClient(st::sample);
                if (i % 400 == 0) {
                    double[] srv = sp.getServer().computeOnServer(s -> {
                        ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                        return new double[]{p.getX(), p.getY(), p.getZ(), MetroService.clock(s.overworld().getGameTime())};
                    });
                    double[] cli = ctx.computeOnClient(mc -> mc.player == null ? new double[4]
                        : new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ(), com.mavmavcat.domkredit.metro.MetroClock.metroNow(0.0)});
                    LOG.info("DKM-RIDE: {} с: {} | клиент↔сервер: {} бл, часы метро сервер {} / клиент {}", i / 20, st.brief(),
                        String.format(Locale.ROOT, "%.1f", Math.sqrt(Math.pow(srv[0] - cli[0], 2) + Math.pow(srv[2] - cli[2], 2))),
                        String.format(Locale.ROOT, "%.1f", srv[3]), String.format(Locale.ROOT, "%.1f", cli[3]));
                }
            }

            LOG.info("DKM-RIDE: ИТОГ {}", st.full());
        }

        LOG.info("DKM-RIDE: ГОТОВО");
    }

    private static boolean board(MinecraftServer s) {
        ServerPlayer p = s.getPlayerList().getPlayers().get(0);
        MetroCarEntity best = null;
        for (MetroCarEntity car : MetroService.debugCars().values()) {
            if (!car.isRemoved() && car.freeSeats() > 0 && (best == null || car.car() < best.car())) {
                best = car;
            }
        }

        if (best == null) {
            return false;
        }

        p.teleportTo(best.getX(), best.getY() + 1.0, best.getZ());
        TrainBoarding.sit(p, best);
        return p.getVehicle() == best;
    }

    static final class Stats {
        int ticks;
        int riding;
        int inWall;
        int fluid;
        int noChunkHere;
        int noChunkAhead;
        int maxQueue;
        int unbuiltAhead;
        int snaps;
        double lastClock;
        int lastId;
        final StringBuilder snapLog = new StringBuilder();
        int jerks;
        double maxSpeed;
        double lastSpeed = Double.NaN;
        Vec3 last;
        final Map<String, Integer> blocks = new HashMap<>();
        final StringBuilder where = new StringBuilder();

        void sample(Minecraft mc) {
            this.ticks++;
            if (mc.player == null || mc.level == null) {
                return;
            }

            Entity v = mc.player.getVehicle();
            if (!(v instanceof MetroCarEntity)) {
                this.last = null;
                this.lastSpeed = Double.NaN;
                return;
            }

            this.riding++;
            Camera cam = mc.gameRenderer.getMainCamera();
            Vec3 eye = mc.player.getEyePosition();
            BlockPos bp = BlockPos.containing(eye);
            BlockState s = mc.level.getBlockState(bp);
            if (!s.getCollisionShape(mc.level, bp).isEmpty() || s.isSolidRender()) {
                this.inWall++;
                String name = s.getBlock().getName().getString();
                this.blocks.merge(name, 1, Integer::sum);
                if (this.where.length() < 600) {
                    this.where.append(' ').append(name).append('@').append(bp.toShortString()).append(';');
                }
            }

            if (cam.getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) {
                this.fluid++;
            }

            int cx = bp.getX() >> 4;
            int cz = bp.getZ() >> 4;
            if (!mc.level.getChunkSource().hasChunk(cx, cz)) {
                this.noChunkHere++;
            }

            double yaw = Math.toRadians(v.getYRot());
            double fx = -Math.sin(yaw);
            double fz = Math.cos(yaw);
            for (int d : new int[]{24, 48}) {
                int ax = (int)Math.floor(eye.x + fx * d) >> 4;
                int az = (int)Math.floor(eye.z + fz * d) >> 4;
                int bx = (int)Math.floor(eye.x - fx * d) >> 4;
                int bz = (int)Math.floor(eye.z - fz * d) >> 4;
                if (!mc.level.getChunkSource().hasChunk(ax, az) || !mc.level.getChunkSource().hasChunk(bx, bz)) {
                    this.noChunkAhead++;
                    break;
                }
            }

            this.maxQueue = Math.max(this.maxQueue, mc.levelRenderer.getSectionRenderDispatcher().getCompileQueueSize());
            // секция тоннеля впереди ещё не собрана (геометрии нет) — под землёй это тоже чёрная пустота
            for (int d : new int[]{16, 32}) {
                BlockPos ahead = BlockPos.containing(eye.x + fx * d, eye.y, eye.z + fz * d);
                if (!compiled(mc, ahead)) {
                    this.unbuiltAhead++;
                    break;
                }
            }
            Vec3 pos = v.position();
            if (this.last != null) {
                double speed = pos.distanceTo(this.last);
                if (speed > 4.0) {
                    this.snaps++;
                    double clockNow = com.mavmavcat.domkredit.metro.MetroClock.metroNow(0.0);
                    if (this.snapLog.length() < 900) {
                        this.snapLog.append(String.format(Locale.ROOT, " [тик %d: %.1f бл, часы +%.2f, вагон %d→%d]", this.ticks, speed,
                            clockNow - this.lastClock, this.lastId, v.getId()));
                    }
                }

                if (speed < 4.0) {
                    this.maxSpeed = Math.max(this.maxSpeed, speed);
                    if (!Double.isNaN(this.lastSpeed) && Math.abs(speed - this.lastSpeed) > 0.12) {
                        this.jerks++;
                    }

                    this.lastSpeed = speed;
                }
            }

            this.last = pos;
            this.lastClock = com.mavmavcat.domkredit.metro.MetroClock.metroNow(0.0);
            this.lastId = v.getId();
        }

        String brief() {
            return String.format(Locale.ROOT, "в вагоне %d/%d тиков, камера в блоке %d, нет чанка впереди/сзади %d, не собрана секция впереди %d, рывков %d, прыжков %d, макс %.0f км/ч, очередь сборки %d",
                this.riding, this.ticks, this.inWall, this.noChunkAhead, this.unbuiltAhead, this.jerks, this.snaps, this.maxSpeed * 20 * 3.6, this.maxQueue);
        }

        private static java.lang.reflect.Field viewArea;
        private static java.lang.reflect.Method sectionAt;

        static boolean compiled(Minecraft mc, BlockPos pos) {
            try {
                if (viewArea == null) {
                    viewArea = net.minecraft.client.renderer.LevelRenderer.class.getDeclaredField("viewArea");
                    viewArea.setAccessible(true);
                    sectionAt = net.minecraft.client.renderer.ViewArea.class.getDeclaredMethod("getRenderSectionAt", BlockPos.class);
                    sectionAt.setAccessible(true);
                }

                Object va = viewArea.get(mc.levelRenderer);
                Object rs = va == null ? null : sectionAt.invoke(va, pos);
                if (rs == null) {
                    return false;
                }

                Object mesh = ((net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection)rs).getSectionMesh();
                return mesh != net.minecraft.client.renderer.chunk.CompiledSectionMesh.UNCOMPILED;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return true;
            }
        }

        String full() {
            return this.brief() + String.format(Locale.ROOT, ", нет чанка под камерой %d, в жидкости %d | блоки: %s | где: %s | прыжки:%s", this.noChunkHere, this.fluid, this.blocks, this.where, this.snapLog);
        }
    }
}

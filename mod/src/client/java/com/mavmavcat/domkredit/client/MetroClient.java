package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.metro.MetroCarEntity;
import com.mavmavcat.domkredit.metro.MetroClock;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroStandEntity;
import com.mavmavcat.domkredit.net.MetroPayload;
import com.mavmavcat.domkredit.net.MetroWalkPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

@Environment(EnvType.CLIENT)
public final class MetroClient {
    public static final Identifier TEX = DomKredit.id("textures/entity/metro.png");
    public static MetroLine line;
    static final SoundEvent SND_RIDE = sound("metro.ride");
    static final SoundEvent SND_ROAR = sound("metro.roar");
    static final SoundEvent SND_MOTOR_LO = sound("metro.motor_lo");
    static final SoundEvent SND_MOTOR_HI = sound("metro.motor_hi");
    static final SoundEvent SND_BPSN = sound("metro.bpsn");
    static final SoundEvent SND_CLACK = sound("metro.clack");
    static final SoundEvent SND_CLACK_DOUBLE = sound("metro.clack_double");
    static final SoundEvent SND_HISS = sound("metro.hiss_brake");
    static final SoundEvent SND_DOOR_OPEN = sound("metro.door_open");
    static final SoundEvent SND_DOOR_CLOSE = sound("metro.door_close");
    static final SoundEvent SND_SQUEAL = sound("metro.squeal");

    private MetroClient() {
    }

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(DomKredit.id(name));
    }

    public static void init() {
        MetroCarEntity.clientLine = () -> line;
        ClientPlayNetworking.registerGlobalReceiver(MetroPayload.TYPE, (payload, context) -> {
            try {
                line = payload.data().length == 0 ? null : MetroLine.decode(payload.data());
            } catch (RuntimeException e) {
                DomKredit.LOGGER.error("Метро: не удалось прочитать линию", e);
                line = null;
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(com.mavmavcat.domkredit.net.MetroTimePayload.TYPE, (payload, context) -> MetroClock.metroSync(payload.time(), payload.game()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            line = null;
            MetroClock.reset();
            MetroClock.metroReset();
            MetroSounds.stopAll();
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(MetroClient::renderTracks);
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (mc.level == null) {
                MetroClock.reset();
                MetroClock.metroReset();
            } else {
                MetroClock.tick(mc.level.getGameTime(), mc.isPaused());
                MetroClock.metroTick(mc.isPaused());
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(MetroClient::tick);
        MetroStandEntity.clientWalker = new MetroClient.Walker();
    }

    /** Пути метро рисуются в радиусе 84 блоков (на телефоне — меньше, см. MobileConfig). */
    private static final double TRACK_R2 = trackR2();

    private static final double DETAIL_R2 = detailR2();
    private static boolean lodFar;

    private static double detailR2() {
        com.mavmavcat.domkredit.mobile.MobileConfig c = com.mavmavcat.domkredit.mobile.MobileConfig.get();
        return c.perfActive() && c.trackDetailDistance > 0 ? (double)c.trackDetailDistance * c.trackDetailDistance : 0.0;
    }

    private static double trackR2() {
        com.mavmavcat.domkredit.mobile.MobileConfig c = com.mavmavcat.domkredit.mobile.MobileConfig.get();
        double r = c.perfActive() ? Math.min(84, c.metroTrackDistance) : 84;
        return r * r;
    }

    /** Табло на платформах: секунды до поезда считаются здесь, по тем же часам, по которым едут поезда. */
    private static void boards(Minecraft mc) {
        MetroLine l = line;
        if (l == null || mc.level == null || mc.player == null) {
            return;
        }

        for (int si = 0; si < l.stations.length; si++) {
            MetroLine.Station st = l.stations[si];
            if (mc.player.distanceToSqr(st.px, st.y0, st.pz) > 6400.0) {
                continue;
            }

            for (int d = 0; d < 2; d++) {
                net.minecraft.core.BlockPos pos = com.mavmavcat.domkredit.metro.MetroBuilder.boardPos(st, d);
                if (!(mc.level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)) {
                    continue;
                }

                net.minecraft.world.level.block.entity.SignText t = sign.getFrontText();
                if (!t.getMessage(0, false).getString().startsWith("→") || t.getMessage(1, false).getString().equals("Строится")) {
                    continue;
                }

                double wait = l.nextArrival(d, si, MetroClock.metroNow(mc.level.getGameTime()));
                String l2 = wait <= 0.0 ? "ПОСАДКА" : "через";
                String l3 = wait <= 0.0 ? "двери открыты" : com.mavmavcat.domkredit.metro.MetroService.clock(wait);
                if (!t.getMessage(2, false).getString().equals(l3) || !t.getMessage(1, false).getString().equals(l2)) {
                    sign.setText(
                        t.setMessage(1, net.minecraft.network.chat.Component.literal(l2))
                            .setMessage(2, net.minecraft.network.chat.Component.literal(l3).withStyle(net.minecraft.ChatFormatting.AQUA)),
                        true
                    );
                }
            }
        }
    }

    private static void tick(Minecraft mc) {
        boards(mc);
        MetroSounds.tick(mc);
        buildAhead(mc);
    }

    private static net.minecraft.client.renderer.chunk.RenderRegionCache regionCache;

    /**
     * «Чёрные блоки» в метро: поезд идёт 150+ км/ч, а телефон собирает геометрию чанков в общей очереди —
     * тоннель впереди иногда ещё не собран, и под землёй на его месте видна чёрная пустота.
     * Пока игрок едет в метро, секции тоннеля прямо по ходу собираем сразу, без очереди (до 2 за тик).
     */
    private static void buildAhead(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return;
        }

        net.minecraft.world.entity.Entity v = mc.player.getVehicle();
        if (!(v instanceof MetroCarEntity) && !(v instanceof MetroStandEntity)) {
            return;
        }

        try {
            net.minecraft.client.renderer.ViewArea area = ((com.mavmavcat.domkredit.client.mixin.LevelRendererAccess)mc.levelRenderer).dkm$viewArea();
            if (area == null) {
                return;
            }

            if (regionCache == null) {
                regionCache = new net.minecraft.client.renderer.chunk.RenderRegionCache();
            }

            double yaw = Math.toRadians(v.getYRot());
            double fx = -Math.sin(yaw);
            double fz = Math.cos(yaw);
            Vec3 eye = mc.player.getEyePosition();
            int built = 0;
            for (int d = 0; d <= 48 && built < 2; d += 8) {
                for (int dy : new int[]{0, -4}) {
                    BlockPos p = BlockPos.containing(eye.x + fx * d, eye.y + dy, eye.z + fz * d);
                    if (!mc.level.getChunkSource().hasChunk(p.getX() >> 4, p.getZ() >> 4)) {
                        continue;
                    }

                    net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection rs =
                        ((com.mavmavcat.domkredit.client.mixin.ViewAreaAccess)area).dkm$sectionAt(p);
                    if (rs != null && rs.getSectionMesh() == net.minecraft.client.renderer.chunk.CompiledSectionMesh.UNCOMPILED && rs.hasAllNeighbors()) {
                        rs.compileSync(regionCache);
                        built++;
                        if (built >= 2) {
                            break;
                        }
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // рендер устроен иначе (другая версия, мод на графику) — просто не помогаем
        }
    }

    private static void renderTracks(WorldRenderContext ctx) {
        long dkmT0 = PerfTimer.start();
        try {
        MetroLine l = line;
        Minecraft mc = Minecraft.getInstance();
        if (l != null && mc.level != null && mc.level.dimension() == Level.OVERWORLD) {
            Vec3 cam = ctx.worldState().cameraRenderState.pos;
            Level level = mc.level;
            ViewCull view = ViewCull.of(ctx.worldState().cameraRenderState);
            ctx.commandQueue().submitCustomGeometry(ctx.matrices(), RenderTypes.entityCutoutNoCull(TEX), (pose, vc) -> {
                    long dkmG0 = PerfTimer.start();
                    try {
                MetroGeo.Brush b = new MetroGeo.Brush();
                b.pose = pose;
                b.vc = vc;

                for (int d = 0; d < 2; d++) {
                    MetroLine.Track t = l.tracks[d];
                    int n = t.x.length;

                    for (int m = 0; m < n; m++) {
                        double dx = t.x[m] - cam.x;
                        double dz = t.z[m] - cam.z;
                        if (!(dx * dx + dz * dz > TRACK_R2) && !(Math.abs(t.y[m] - cam.y) > 48.0) && !view.behind(t.x[m], t.y[m] - 1.0, t.z[m], 4.0)) {
                            int m1 = (m + 1) % n;
                            lodFar = DETAIL_R2 > 0.0 && dx * dx + dz * dz > DETAIL_R2;
                            b.light(LevelRenderer.getLightColor(level, BlockPos.containing(t.x[m], t.y[m] + 0.6, t.z[m])));
                            segment(b, t, m, m1, cam);
                        }
                    }
                }
            
                    } finally {
                        PerfTimer.stop("metroTracksGeometry", dkmG0);
                    }
                });
        }
    
        } finally {
            PerfTimer.stop("metroTracks", dkmT0);
        }
    }

    private static void segment(MetroGeo.Brush b, MetroLine.Track t, int m, int m1, Vec3 cam) {
        double x0 = t.x[m] - cam.x;
        double y0 = t.y[m] - cam.y;
        double z0 = t.z[m] - cam.z;
        double x1 = t.x[m1] - cam.x;
        double y1 = t.y[m1] - cam.y;
        double z1 = t.z[m1] - cam.z;
        double tx = x1 - x0;
        double tz = z1 - z0;
        double len = Math.sqrt(tx * tx + tz * tz);
        if (!(len < 1.0E-6)) {
            tx /= len;
            tz /= len;
            double rx = -tz;
            double rz = tx;
            b.tex(8.0F, 0.0F, 24.0F, 16.0F);
            ribbon(b, x0, y0 - 0.02, z0, x1, y1 - 0.02, z1, rx, rz, -1.3, 1.3, 0.0, 0.0);
            b.color(6185318);
            ribbon(b, x0, y0 - 0.02, z0, x1, y1 - 0.02, z1, rx, rz, 1.3, 1.75, 0.0, -1.3);
            ribbon(b, x0, y0 - 0.02, z0, x1, y1 - 0.02, z1, rx, rz, -1.75, -1.3, -1.3, 0.0);
            double s0 = t.s[m];
            double s1 = m1 == 0 ? t.length : t.s[m1];
            b.tex(24.0F, 0.0F, 40.0F, 16.0F);

            // Вдали (только на телефоне) шпалы не строим: на экране телефона это меньше пикселя.
            for (double s = Math.ceil(s0 / 0.65) * 0.65; !lodFar && s < s1; s += 0.65) {
                double f = (s - s0) / (s1 - s0);
                double cx = x0 + (x1 - x0) * f;
                double cy = y0 + (y1 - y0) * f;
                double cz = z0 + (z1 - z0) * f;
                obox(b, cx, cy - 0.02, cz, tx, tz, 0.12, 1.2, 0.14);
            }

            for (double side : new double[]{-0.72, 0.72}) {
                rail(b, x0 + rx * side, y0 + 0.12, z0 + rz * side, x1 + rx * side, y1 + 0.12, z1 + rz * side, rx, rz, 0.055, 0.18, 8027780, 13685976);
            }

            rail(b, x0 + rx * 1.42, y0 + 0.08, z0 + rz * 1.42, x1 + rx * 1.42, y1 + 0.08, z1 + rz * 1.42, rx, rz, 0.07, 0.26, 3816512, 14202432);
        }
    }

    static void ribbon(
        MetroGeo.Brush b, double x0, double y0, double z0, double x1, double y1, double z1, double rx, double rz, double a, double c, double ha, double hc
    ) {
        b.quad(x0 + rx * a, y0 + ha, z0 + rz * a, x1 + rx * a, y1 + ha, z1 + rz * a, x1 + rx * c, y1 + hc, z1 + rz * c, x0 + rx * c, y0 + hc, z0 + rz * c);
    }

    static void rail(
        MetroGeo.Brush b, double x0, double y0, double z0, double x1, double y1, double z1, double rx, double rz, double hw, double h, int side, int top
    ) {
        b.color(top);
        ribbon(b, x0, y0 + h, z0, x1, y1 + h, z1, rx, rz, -hw, hw, 0.0, 0.0);
        b.color(side);
        ribbon(b, x0, y0, z0, x1, y1, z1, rx, rz, -hw, -hw, 0.0, h);
        ribbon(b, x0, y0, z0, x1, y1, z1, rx, rz, hw, hw, 0.0, h);
    }

    static void obox(MetroGeo.Brush b, double cx, double cy, double cz, double tx, double tz, double ha, double hw, double h) {
        double rx = -tz;
        double rz = tx;
        double[][] c = new double[4][];
        int k = 0;

        for (int sa : new int[]{-1, 1}) {
            for (int sw : new int[]{-1, 1}) {
                c[k++] = new double[]{cx + tx * ha * sa + rx * hw * sw, cz + tz * ha * sa + rz * hw * sw};
            }
        }

        double y1 = cy + h;
        b.quad(c[0][0], y1, c[0][1], c[2][0], y1, c[2][1], c[3][0], y1, c[3][1], c[1][0], y1, c[1][1]);
        b.quad(c[0][0], cy, c[0][1], c[1][0], cy, c[1][1], c[1][0], y1, c[1][1], c[0][0], y1, c[0][1]);
        b.quad(c[2][0], cy, c[2][1], c[3][0], cy, c[3][1], c[3][0], y1, c[3][1], c[2][0], y1, c[2][1]);
        b.quad(c[0][0], cy, c[0][1], c[2][0], cy, c[2][1], c[2][0], y1, c[2][1], c[0][0], y1, c[0][1]);
        b.quad(c[1][0], cy, c[1][1], c[3][0], cy, c[3][1], c[3][0], y1, c[3][1], c[1][0], y1, c[1][1]);
    }

    @Environment(EnvType.CLIENT)
    private static final class Walker implements MetroStandEntity.Walker {
        private double steps;

        @Override
        public double[] move(MetroStandEntity stand) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.player.getVehicle() != stand) {
                return null;
            }

            if (mc.screen != null) {
                return new double[]{0.0, 0.0};
            }

            Vec2 mv = mc.player.input.getMoveVector();
            double x = mv.x;
            double z = mv.y;
            double len = Math.hypot(x, z);
            if (len < 1.0E-4) {
                return new double[]{0.0, 0.0};
            }

            if (len > 1.0) {
                x /= len;
                z /= len;
            }

            double speed = mc.options.keySprint.isDown() && z > 0.0 ? 0.28 : 0.2;
            double yaw = Math.toRadians(mc.player.getYRot());
            double sin = Math.sin(yaw);
            double cos = Math.cos(yaw);
            return new double[]{(x * cos - z * sin) * speed, (z * cos + x * sin) * speed};
        }

        @Override
        public void moved(MetroStandEntity stand, double along, double lat, double dist) {
            ClientPlayNetworking.send(new MetroWalkPayload(stand.getId(), (float)along, (float)lat));
            this.steps += dist;
            Minecraft mc = Minecraft.getInstance();
            if (this.steps > 1.7 && mc.level != null) {
                this.steps = 0.0;
                mc.level.playLocalSound(stand.getX(), stand.getY(), stand.getZ(), SoundEvents.STONE_STEP, SoundSource.PLAYERS, 0.15F, 1.1F, false);
            }
        }
    }
}

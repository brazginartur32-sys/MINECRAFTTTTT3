package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.net.PushPayload;
import com.mavmavcat.domkredit.net.RailRoutePayload;
import com.mavmavcat.domkredit.net.RailRunsPayload;
import com.mavmavcat.domkredit.rail.RailBuilder;
import com.mavmavcat.domkredit.rail.RailCarEntity;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailRoute;
import com.mavmavcat.domkredit.rail.RailRun;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

@Environment(EnvType.CLIENT)
public final class RailClient {
    public static RailLine line;
    static final double MAST = 60.0;
    static final double WIRE = 5.6;
    static final double CABLE = 6.7;
    private static boolean[] crossK = new boolean[0];
    private static int crossVersion = Integer.MIN_VALUE;
    private static RailRoute crossRoute;

    private static final java.util.ArrayDeque<Long> PUSHED = new java.util.ArrayDeque<>();

    private RailClient() {
    }

    public static void init() {
        RailCarEntity.clientRail = () -> line;
        ClientPlayNetworking.registerGlobalReceiver(RailRoutePayload.TYPE, (payload, context) -> {
            try {
                line = payload.data().length == 0 ? null : new RailLine(RailRoute.decode(payload.data()), payload.cars());
            } catch (RuntimeException e) {
                DomKredit.LOGGER.error("Электричка: не удалось прочитать путь", e);
                line = null;
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(
            PushPayload.TYPE,
            (payload, context) -> {
                Minecraft mc = context.client();
                // телефон в руках — плашка закрыла бы пол-экрана: хватит счётчика непрочитанного; и не больше трёх за десять секунд
                long t = System.currentTimeMillis();
                PUSHED.removeIf(q -> t - q > 10000L);
                if (mc.screen instanceof PhoneScreen || PUSHED.size() >= 3) {
                    return;
                }

                PUSHED.add(t);
                mc.getToastManager()
                    .addToast(
                        SystemToast.multiline(mc, SystemToastId.PERIODIC_NOTIFICATION, Component.literal(payload.title()), Component.literal(payload.text()))
                    );
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6F, 0.5F));
            }
        );
        ClientPlayNetworking.registerGlobalReceiver(
            com.mavmavcat.domkredit.net.MenuPayload.TYPE, (payload, context) -> context.client().execute(() -> MenuScreen.receive(payload.json()))
        );
        ClientPlayNetworking.registerGlobalReceiver(RailRunsPayload.TYPE, (payload, context) -> {
            if (line != null) {
                try {
                    line.decodeRuns(payload.data());
                } catch (RuntimeException e) {
                    DomKredit.LOGGER.error("Электричка: не удалось прочитать рейсы", e);
                }
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            line = null;
            RailSounds.stopAll();
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(RailClient::renderTracks);
        ClientTickEvents.END_CLIENT_TICK.register(RailSounds::tick);
    }

    /** Пути электрички рисуются на 140 точек в каждую сторону (на телефоне — меньше, см. MobileConfig). */
    private static final int TRACK_SPAN = com.mavmavcat.domkredit.mobile.MobileConfig.get().perfActive()
        ? Math.min(140, com.mavmavcat.domkredit.mobile.MobileConfig.get().railTrackDistance) : 140;

    /** Дальше этого (квадрат расстояния) — без шпал и проводов; 0 = всегда полная детализация (ПК). */
    private static final double DETAIL_R2 = detailR2();
    private static boolean lodFar;
    private static RailRoute nearRoute;
    private static int nearLast = -1;
    private static double nearX;
    private static double nearZ;

    private static double detailR2() {
        com.mavmavcat.domkredit.mobile.MobileConfig c = com.mavmavcat.domkredit.mobile.MobileConfig.get();
        return c.perfActive() && c.trackDetailDistance > 0 ? (double)c.trackDetailDistance * c.trackDetailDistance : 0.0;
    }

    /**
     * Ближайшая точка пути. Раньше — полный перебор линии каждый кадр; теперь поиск в окне вокруг
     * прошлого ответа, а полный — если камера сдвинулась больше чем на 24 блока (телепорт, поезд).
     */
    private static int nearestCached(RailRoute r, Vec3 cam) {
        double mx = cam.x - nearX;
        double mz = cam.z - nearZ;
        if (r != nearRoute || nearLast < 0 || mx * mx + mz * mz > 576.0) {
            nearLast = r.nearest(cam.x, cam.z, -1, 0);
            nearRoute = r;
            nearX = cam.x;
            nearZ = cam.z;
            return nearLast;
        }

        nearLast = r.nearest(cam.x, cam.z, nearLast, 48);
        return nearLast;
    }

    private static void renderTracks(WorldRenderContext ctx) {
        long dkmT0 = PerfTimer.start();
        try {
        RailLine l = line;
        Minecraft mc = Minecraft.getInstance();
        if (l != null && mc.level != null && mc.level.dimension() == Level.OVERWORLD) {
            RailRoute r = l.route;
            Vec3 cam = ctx.worldState().cameraRenderState.pos;
            long dkmN0 = PerfTimer.start();
            int near = nearestCached(r, cam);
            PerfTimer.stop("railNearest", dkmN0);
            double[] p = r.at(near);
            if (!((p[0] - cam.x) * (p[0] - cam.x) + (p[2] - cam.z) * (p[2] - cam.z) > 32400.0)) {
                int from = Math.max(0, near - TRACK_SPAN);
                int to = Math.min(r.n - 2, near + TRACK_SPAN);
                Level level = mc.level;
                ViewCull view = ViewCull.of(ctx.worldState().cameraRenderState);
                ctx.commandQueue().submitCustomGeometry(ctx.matrices(), RenderTypes.entityCutoutNoCull(MetroClient.TEX), (pose, vc) -> {
                    long dkmG0 = PerfTimer.start();
                    try {
                    MetroGeo.Brush b = new MetroGeo.Brush();
                    b.pose = pose;
                    b.vc = vc;

                    for (int k = from; k < to; k++) {
                        double[] a = r.at(k);
                        if (view.behind(a[0], a[1] - 2.0, a[2], 14.0)) {
                            continue;
                        }

                        b.light(LevelRenderer.getLightColor(level, BlockPos.containing(a[0], a[1] + 1.5, a[2])));
                        boolean deck = crossing(r, k);
                        double ddx = a[0] - cam.x;
                        double ddz = a[2] - cam.z;
                        lodFar = DETAIL_R2 > 0.0 && ddx * ddx + ddz * ddz > DETAIL_R2;

                        for (int dir = 0; dir < 2; dir++) {
                            segment(b, r, dir, k, cam, deck);
                        }

                        if (k % 60 == 0 && !inTunnel(r, k) && !onBridge(r, k) && !crossing(r, k - 3) && !crossing(r, k + 3) && !deck) {
                            mast(b, r, k, cam);
                        }
                    }

                    if (Math.abs(near - r.river) < 260) {
                        bridge(b, r, cam, level);
                    }

                    if (near < 200) {
                        clockHands(b, r, cam, level);
                    }
                
                    } finally {
                        PerfTimer.stop("railTracksGeometry", dkmG0);
                    }
                });
                if (near < 200) {
                    long dkmB0 = PerfTimer.start();
                    board(ctx, l, cam, mc, view);
                    PerfTimer.stop("railBoard", dkmB0);
                }
            }
        }
    
        } finally {
            PerfTimer.stop("railTracks", dkmT0);
        }
    }

    private static double[] station(RailRoute r, double a, double v, double h) {
        RailRoute.Stop home = r.stops[0];
        double[] c = r.at(home.s());
        double[] f = r.dir(home.s());
        double top = RailBuilder.platTop(c[1]) + 1;
        return new double[]{c[0] + f[0] * a - f[1] * v, top + h, c[2] + f[1] * a + f[0] * v};
    }

    /** Строка табло: когда поезд отправится с этой станции, почему стоит и на сколько опаздывает. */
    static String when(RailLine l, RailRun run, int idx, double now) {
        double at = run.leaves(idx);
        if (at == Double.MAX_VALUE) {
            return "время уточняется";
        }

        double sec = Math.max(0.0, (at - now) / 20.0);
        boolean here = run.stop(now) == idx;
        String t = (run.guess(idx) ? "≈ " : "") + clock(sec);
        String s;
        if (run.halted) {
            s = "нет тока, " + t;
        } else if (here && run.waiting(now)) {
            s = (l.route.stops(run.dir)[idx].kind() == 2 ? "проверка, " : "ждёт путь, ") + t;
        } else if (sec < 10.0) {
            s = "отправляется";
        } else {
            s = (here ? "посадка, " : "через ") + t;
        }

        int late = run.late(idx);
        return late >= 30 ? s + " (+" + Math.max(1, Math.round(late / 60.0F)) + " мин)" : s;
    }

    private static void board(WorldRenderContext ctx, RailLine l, Vec3 cam, Minecraft mc, ViewCull view) {
        RailRoute r = l.route;
        double[] p = station(r, 0.5, 11.02, 4.0);
        // Табло — 5 строк текста каждый кадр (~1 мс на ПК). На телефоне: только ближе boardDistance и не за спиной.
        if (!((p[0] - cam.x) * (p[0] - cam.x) + (p[2] - cam.z) * (p[2] - cam.z) > BOARD_R2) && !view.behind(p[0], p[1] - 2.0, p[2], 4.0)) {
            double[] f = r.dir(r.stops[0].s());
            float yaw = (float)Math.toDegrees(Math.atan2(-f[1], f[0]));
            double now = com.mavmavcat.domkredit.metro.MetroClock.now(mc.level.getGameTime());
            // Табло меняется только раз в игровой тик: строки считаем один раз на тик, а не каждый кадр.
            long dkmR0 = PerfTimer.start();
            if (boardLine == l && boardTick == now && boardRows != null) {
                submitBoard(ctx, p, cam, yaw, mc, boardRows, boardColors);
                return;
            }

            List<String> rows = new ArrayList<>();
            List<Integer> colors = new ArrayList<>();
            List<RailRun> deps = new ArrayList<>();

            for (RailRun run : l.runs.values()) {
                if (run.dir == 0 && (run.cancelled ? run.depart >= now : run.leaves(0) >= now - 20L)) {
                    deps.add(run);
                }
            }

            deps.sort((a, b) -> Double.compare(a.cancelled ? a.depart : a.leaves(0), b.cancelled ? b.depart : b.leaves(0)));
            String to = r.stops[r.stops.length - 1].name();

            for (int i = 0; i < Math.min(3, deps.size()); i++) {
                RailRun run = deps.get(i);
                int color = -16320;
                String when;
                if (run.cancelled) {
                    when = "ОТМЕНЁН";
                    color = -44992;
                } else {
                    when = when(l, run, 0, now);
                    if (run.halted) {
                        color = -32720;
                    } else if (run.late(0) >= 30) {
                        color = -26048;
                    }
                }

                rows.add(String.format("№%03d  %s%s  —  %s", run.id % 1000, run.express ? "ЭКСПРЕСС · " : "", to, when));
                colors.add(color);
            }

            if (rows.isEmpty()) {
                rows.add("Рейсов пока нет");
                colors.add(-5197648);
            }

            List<FormattedCharSequence> seqs = new ArrayList<>();
            for (String row : rows) {
                seqs.add(Component.literal(row).getVisualOrderText());
            }

            boardLine = l;
            boardTick = (long)now;
            boardRows = seqs;
            boardColors = colors;
            PerfTimer.stop("railBoardRows", dkmR0);
            long dkmS0 = PerfTimer.start();
            submitBoard(ctx, p, cam, yaw, mc, seqs, colors);
            PerfTimer.stop("railBoardSubmit", dkmS0);
        }
    }

    private static final double BOARD_R2 = boardR2();

    private static double boardR2() {
        com.mavmavcat.domkredit.mobile.MobileConfig c = com.mavmavcat.domkredit.mobile.MobileConfig.get();
        double d = c.perfActive() ? Math.min(40, c.boardDistance) : 40;
        return d * d;
    }

    private static RailLine boardLine;
    private static long boardTick = Long.MIN_VALUE;
    private static List<FormattedCharSequence> boardRows;
    private static List<Integer> boardColors;
    private static final FormattedCharSequence BOARD_TITLE = Component.literal("ОТПРАВЛЕНИЕ ПОЕЗДОВ").getVisualOrderText();

    private static void submitBoard(WorldRenderContext ctx, double[] p, Vec3 cam, float yaw, Minecraft mc, List<FormattedCharSequence> rows, List<Integer> colors) {
        {
            PoseStack pose = ctx.matrices();
            pose.pushPose();
            pose.translate(p[0] - cam.x, p[1] - cam.y, p[2] - cam.z);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            float sc = 0.01923077F;
            pose.scale(sc, -sc, sc);
            Font font = mc.font;
            ctx.commandQueue()
                .submitText(
                    pose,
                    -font.width("ОТПРАВЛЕНИЕ ПОЕЗДОВ") / 2.0F,
                    -48.0F,
                    BOARD_TITLE,
                    false,
                    DisplayMode.POLYGON_OFFSET,
                    15728880,
                    -1,
                    0,
                    0
                );

            for (int i = 0; i < rows.size(); i++) {
                ctx.commandQueue().submitText(pose, -250.0F, -34 + i * 12, rows.get(i), false, DisplayMode.POLYGON_OFFSET, 15728880, colors.get(i), 0, 0);
            }

            pose.popPose();
        }
    }

    static String clock(double sec) {
        int s = (int)Math.max(0.0, sec);
        return s / 60 + ":" + String.format("%02d", s % 60);
    }

    private static void clockHands(MetroGeo.Brush b, RailRoute r, Vec3 cam, Level level) {
        int front = 23;
        double[] c = station(r, 0.5, front + 0.02, 12.5);
        if (!((c[0] - cam.x) * (c[0] - cam.x) + (c[2] - cam.z) * (c[2] - cam.z) > 14400.0)) {
            double[] f = r.dir(r.stops[0].s());
            double rx = f[0];
            double rz = f[1];
            long day = (level.getDayTime() + 6000L) % 24000L;
            double hours = day / 1000.0;
            double minutes = day % 1000L * 60L / 1000.0;
            b.light(15728880);
            hand(b, c, cam, rx, rz, hours % 12.0 / 12.0 * Math.PI * 2.0, 0.9, 0.12, 1710622);
            hand(b, c, cam, rx, rz, minutes / 60.0 * Math.PI * 2.0, 1.35, 0.08, 1710622);

            for (int i = 0; i < 12; i++) {
                double a = i / 12.0 * Math.PI * 2.0;
                double x = Math.sin(a) * 1.35;
                double y = Math.cos(a) * 1.35;
                double[] q = new double[]{c[0] + rx * x - cam.x, c[1] + y - cam.y, c[2] + rz * x - cam.z};
                b.color(i % 3 == 0 ? 1710622 : 5593180);
                MetroClient.obox(b, q[0], q[1] - 0.06, q[2], rx, rz, 0.06, 0.02, 0.12);
            }
        }
    }

    private static void hand(MetroGeo.Brush b, double[] c, Vec3 cam, double rx, double rz, double ang, double len, double w, int color) {
        double x = Math.sin(ang) * len;
        double y = Math.cos(ang) * len;
        double[] p0 = new double[]{c[0] - cam.x, c[1] - cam.y, c[2] - cam.z};
        double[] p1 = new double[]{c[0] + rx * x - cam.x, c[1] + y - cam.y, c[2] + rz * x - cam.z};
        b.color(color);
        beam(b, p0, p1, w);
    }

    static double[] bridgeSpan(RailRoute r) {
        double half = r.riverWidth / 2.0 + 10.0;
        return new double[]{r.river - half, r.river + half};
    }

    static boolean onBridge(RailRoute r, double s) {
        double[] sp = bridgeSpan(r);
        return s >= sp[0] - 2.0 && s <= sp[1] + 2.0;
    }

    private static void bridge(MetroGeo.Brush b, RailRoute r, Vec3 cam, Level level) {
        double[] sp = bridgeSpan(r);
        double panel = (sp[1] - sp[0]) / Math.max(1L, Math.round((sp[1] - sp[0]) / 11.0));
        double side = 5.9;
        double low = -0.6;
        double high = 7.8;
        int steel = 4017222;
        int dark = 3095093;
        double[] mid = r.at(r.river);
        b.light(LevelRenderer.getLightColor(level, BlockPos.containing(mid[0], mid[1] + 3.0, mid[2])));

        for (int sd : new int[]{1, -1}) {
            double prevS = Double.NaN;

            for (double s = sp[0]; s <= sp[1] + 1.0E-6; s += panel) {
                double[] lo = pt(r, s, sd * side, low, cam);
                double[] hi = pt(r, s, sd * side, high, cam);
                b.color(steel);
                beam(b, lo, hi, 0.32);
                if (!Double.isNaN(prevS)) {
                    double[] plo = pt(r, prevS, sd * side, low, cam);
                    double[] phi = pt(r, prevS, sd * side, high, cam);
                    b.color(dark);
                    beam(b, plo, lo, 0.45);
                    beam(b, phi, hi, 0.4);
                    b.color(steel);
                    boolean toMid = s <= r.river;
                    beam(b, toMid ? phi : plo, toMid ? lo : hi, 0.26);
                }

                prevS = s;
            }
        }

        for (double s = sp[0]; s <= sp[1] + 1.0E-6; s += panel) {
            b.color(dark);
            beam(b, pt(r, s, side, high, cam), pt(r, s, -side, high, cam), 0.3);
            beam(b, pt(r, s, side, low, cam), pt(r, s, -side, low, cam), 0.35);
            boolean portal = s < sp[0] + 1.0 || s > sp[1] - panel + 0.001;
            if (portal) {
                b.color(steel);
                beam(b, pt(r, s, side, high - 1.6, cam), pt(r, s, -side, high - 1.6, cam), 0.3);
                beam(b, pt(r, s, side, high - 1.6, cam), pt(r, s, side * 0.4, high, cam), 0.22);
                beam(b, pt(r, s, -side, high - 1.6, cam), pt(r, s, -side * 0.4, high, cam), 0.22);
            }
        }

        for (double s = sp[0]; s + panel <= sp[1] + 1.0E-6; s += panel) {
            b.color(steel);
            beam(b, pt(r, s, side, high + 0.05, cam), pt(r, s + panel, -side, high + 0.05, cam), 0.14);
            beam(b, pt(r, s, -side, high + 0.05, cam), pt(r, s + panel, side, high + 0.05, cam), 0.14);
        }
    }

    private static double[] pt(RailRoute r, double s, double v, double h, Vec3 cam) {
        double[] a = r.at(s);
        double[] f = r.dir(s);
        return new double[]{a[0] - f[1] * v - cam.x, a[1] + h - cam.y, a[2] + f[0] * v - cam.z};
    }

    static void beam(MetroGeo.Brush b, double[] p0, double[] p1, double w) {
        double dx = p1[0] - p0[0];
        double dy = p1[1] - p0[1];
        double dz = p1[2] - p0[2];
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(len < 1.0E-6)) {
            dx /= len;
            dy /= len;
            dz /= len;
            double ux;
            double uy;
            double uz;
            if (Math.abs(dy) < 0.9) {
                ux = -dz;
                uy = 0.0;
                uz = dx;
            } else {
                ux = 1.0;
                uy = 0.0;
                uz = 0.0;
            }

            double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= ul;
            uy /= ul;
            uz /= ul;
            double vx = dy * uz - dz * uy;
            double vy = dz * ux - dx * uz;
            double vz = dx * uy - dy * ux;
            double h = w / 2.0;
            double[][] c = new double[4][];
            int[][] sg = new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};

            for (int i = 0; i < 4; i++) {
                c[i] = new double[]{(ux * sg[i][0] + vx * sg[i][1]) * h, (uy * sg[i][0] + vy * sg[i][1]) * h, (uz * sg[i][0] + vz * sg[i][1]) * h};
            }

            for (int i = 0; i < 4; i++) {
                double[] a = c[i];
                double[] d = c[(i + 1) % 4];
                b.quad(
                    p0[0] + a[0],
                    p0[1] + a[1],
                    p0[2] + a[2],
                    p1[0] + a[0],
                    p1[1] + a[1],
                    p1[2] + a[2],
                    p1[0] + d[0],
                    p1[1] + d[1],
                    p1[2] + d[2],
                    p0[0] + d[0],
                    p0[1] + d[1],
                    p0[2] + d[2]
                );
            }
        }
    }

    static boolean inTunnel(RailRoute r, double s) {
        return s > r.tunnelFrom && s < r.tunnelTo;
    }

    static boolean crossing(RailRoute r, int k) {
        if (crossRoute != r || crossVersion != ClientRoads.version) {
            crossRoute = r;
            crossVersion = ClientRoads.version;
            boolean[] c = new boolean[r.n];

            for (ClientRoads.Edge e : ClientRoads.EDGES) {
                double half = RoadNet.WIDTH[Math.max(0, Math.min(2, e.cls))] / 2.0;
                int hint = -1;

                for (int i = 0; i < e.n(); i++) {
                    int kk = r.nearest(e.x[i], e.z[i], hint, hint < 0 ? 0 : 30);
                    hint = kk;
                    double[] a = r.at(kk);
                    double[] f = r.dir(kk);
                    double dx = e.x[i] - a[0];
                    double dz = e.z[i] - a[2];
                    double v = dx * -f[1] + dz * f[0];
                    if (Math.hypot(dx, dz) > 60.0) {
                        hint = -1;
                    }

                    if (Math.abs(v) <= 8.5 + half + 1.0 && Math.abs(e.y[i] - a[1]) < 3.0) {
                        double s = kk + dx * f[0] + dz * f[1];

                        for (int m = (int)Math.floor(s - half - 1.5); m <= (int)Math.ceil(s + half + 1.5); m++) {
                            if (m >= 0 && m < c.length) {
                                c[m] = true;
                            }
                        }
                    }
                }
            }

            crossK = c;
        }

        return k >= 0 && k < crossK.length && crossK[k];
    }

    private static void segment(MetroGeo.Brush b, RailRoute r, int dir, int k, Vec3 cam, boolean deck) {
        double off = dir == 0 ? 2.5 : -2.5;
        double[] a = r.at(k);
        double[] c = r.at(k + 1);
        double[] f = r.dir(k);
        double rx = -f[1];
        double rz = f[0];
        double x0 = a[0] + rx * off - cam.x;
        double y0 = a[1] - cam.y;
        double z0 = a[2] + rz * off - cam.z;
        double x1 = c[0] + rx * off - cam.x;
        double y1 = c[1] - cam.y;
        double z1 = c[2] + rz * off - cam.z;
        double tx = f[0];
        double tz = f[1];
        if (deck) {
            b.color(2895153);
            MetroClient.ribbon(b, x0, y0 - 0.12, z0, x1, y1 - 0.12, z1, rx, rz, -2.7, 2.7, 0.0, 0.0);
        } else {
            b.tex(8.0F, 0.0F, 24.0F, 16.0F);
            MetroClient.ribbon(b, x0, y0 - 0.02, z0, x1, y1 - 0.02, z1, rx, rz, -1.6, 1.6, 0.0, 0.0);
            b.color(6974834);
            MetroClient.ribbon(b, x0, y0 - 0.02, z0, x1, y1 - 0.02, z1, rx, rz, 1.6, 2.7, 0.0, -1.08);
            MetroClient.ribbon(b, x0, y0 - 0.02, z0, x1, y1 - 0.02, z1, rx, rz, -2.7, -1.6, -1.08, 0.0);
            b.color(11117980);
            if (!lodFar) {
                for (double s = Math.ceil(k / 0.6) * 0.6; s < k + 1; s += 0.6) {
                    double t = s - k;
                    MetroClient.obox(b, x0 + (x1 - x0) * t, y0 + (y1 - y0) * t - 0.02, z0 + (z1 - z0) * t, tx, tz, 0.13, 1.25, 0.16);
                }
            }
        }

        for (double side : new double[]{-0.72, 0.72}) {
            MetroClient.rail(b, x0 + rx * side, y0 + 0.14, z0 + rz * side, x1 + rx * side, y1 + 0.14, z1 + rz * side, rx, rz, 0.05, 0.17, 7238264, 14080734);
        }

        if (lodFar) {
            // Вдали (только на телефоне): контактный провод толщиной 0,04 блока — меньше пикселя.
            return;
        }

        double wire = inTunnel(r, k) ? 5.0 : 5.6;
        double sag = sag(k);
        double sag1 = sag(k + 1);
        b.color(3877406);
        MetroClient.ribbon(b, x0, y0 + wire, z0, x1, y1 + wire, z1, rx, rz, -0.02, 0.02, 0.0, 0.0);
        if (!inTunnel(r, k)) {
            b.color(5593180);
            MetroClient.ribbon(b, x0, y0 + 6.7 - sag, z0, x1, y1 + 6.7 - sag1, z1, rx, rz, -0.025, 0.025, 0.0, 0.0);
            if (k % 6 == 3) {
                MetroClient.obox(b, x0, y0 + wire, z0, tx, tz, 0.01, 0.01, 6.7 - sag - wire);
            }
        }
    }

    private static double sag(double s) {
        double f = s % 60.0 / 60.0;
        return 3.6 * f * (1.0 - f);
    }

    private static void mast(MetroGeo.Brush b, RailRoute r, int k, Vec3 cam) {
        double[] a = r.at(k);
        double[] f = r.dir(k);
        double rx = -f[1];
        double rz = f[0];

        for (int side : new int[]{1, -1}) {
            double m = side * 5.5;
            double mx = a[0] + rx * m - cam.x;
            double mz = a[2] + rz * m - cam.z;
            double y = a[1] - cam.y;
            b.color(10263188);
            MetroClient.obox(b, mx, y - 1.0, mz, f[0], f[1], 0.18, 0.18, 8.3);
            b.color(7238006);
            double arm = -side * 3.2;
            double ax = mx + rx * arm / 2.0;
            double az = mz + rz * arm / 2.0;
            MetroClient.obox(b, ax, y + 6.7 - 0.05, az, f[0], f[1], 0.06, Math.abs(arm) / 2.0, 0.1);
            MetroClient.obox(b, ax, y + 5.6 + 0.3, az, f[0], f[1], 0.04, Math.abs(arm) / 2.0, 0.06);
            b.color(7031342);
            MetroClient.obox(b, mx + rx * arm, y + 5.6, mz + rz * arm, f[0], f[1], 0.05, 0.05, 1.1000000000000005);
        }
    }
}

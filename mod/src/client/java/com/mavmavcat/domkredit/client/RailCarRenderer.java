package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.metro.MetroClock;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.rail.RailCarEntity;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailRoute;
import com.mavmavcat.domkredit.rail.RailRun;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

@Environment(EnvType.CLIENT)
public class RailCarRenderer extends EntityRenderer<RailCarEntity, RailCarRenderer.State> {
    static final Identifier TEX = DomKredit.id("textures/entity/rail.png");
    private static final int FULL = 15728880;
    private static final int BODY = 15856372;
    private static final int BAND = 2040875;
    private static final int RED = 12849711;
    private static final int ROOF = 12567754;
    private static final int SKIRT = 3817286;
    private static final int UNDER = 2895668;
    private static final int BOGIE = 3422013;
    private static final int STEEL = 10791345;
    private static final int RUBBER = 1316120;
    private static final int CHROME = 13225427;
    private static final int YELLOW = 15253536;
    private static final int WALL_IN = 15328991;
    private static final int REVEAL = 14144975;
    private static final int SHELL = 7238523;
    private static final int ARM = 3816772;
    private static final int CURTAIN = 9054778;
    private static final int DOOR_IN = 12896462;
    private static final int LAMP_ON = 16777204;
    private static final int LAMP_OFF = 13158594;
    private static final float[] UPH = new float[]{8.0F, 0.0F, 40.0F, 32.0F};
    private static final float[] COVER = new float[]{40.0F, 0.0F, 56.0F, 16.0F};
    private static final float[] CARPET = new float[]{56.0F, 0.0F, 72.0F, 16.0F};
    private static final float[] VINYL = new float[]{72.0F, 0.0F, 88.0F, 16.0F};
    private static final float[] RIBBED = new float[]{88.0F, 0.0F, 104.0F, 16.0F};
    private static final float[] PANEL = new float[]{104.0F, 0.0F, 120.0F, 16.0F};
    private static final float[] PERF = new float[]{120.0F, 0.0F, 136.0F, 16.0F};
    private static final float[] DIFF = new float[]{136.0F, 0.0F, 152.0F, 16.0F};
    private static final float[] WOOD = new float[]{152.0F, 0.0F, 168.0F, 16.0F};
    private static final float[] RACK = new float[]{168.0F, 0.0F, 184.0F, 16.0F};
    private static final float[] LED = new float[]{184.0F, 0.0F, 200.0F, 16.0F};
    private static final float[] SOCKET = new float[]{200.0F, 0.0F, 216.0F, 16.0F};
    private static final float[] NOSMOKE = new float[]{216.0F, 0.0F, 232.0F, 16.0F};
    private static final float[] ACCESS = new float[]{232.0F, 0.0F, 248.0F, 16.0F};
    private static final float[] READ = new float[]{40.0F, 16.0F, 56.0F, 32.0F};
    private static final float[] MAP = new float[]{56.0F, 16.0F, 88.0F, 32.0F};
    private static final float[] AD = new float[]{88.0F, 16.0F, 120.0F, 32.0F};
    private static final float[] EXT = new float[]{120.0F, 16.0F, 136.0F, 32.0F};
    private static final float[] SOS = new float[]{136.0F, 16.0F, 152.0F, 32.0F};
    private static final float[] BTN = new float[]{152.0F, 16.0F, 168.0F, 32.0F};
    private static final float[] VALID = new float[]{168.0F, 16.0F, 184.0F, 32.0F};
    private static final float[] DESK = new float[]{184.0F, 16.0F, 200.0F, 32.0F};
    private static final float[] GRILLE = new float[]{200.0F, 16.0F, 216.0F, 32.0F};
    private static final float[] WHEEL = new float[]{216.0F, 16.0F, 232.0F, 32.0F};
    private static final float[] HEADL = new float[]{232.0F, 16.0F, 248.0F, 32.0F};
    private static final float[] BELLOWS = new float[]{0.0F, 32.0F, 32.0F, 48.0F};
    private static final float[] ACTOP = new float[]{64.0F, 32.0F, 96.0F, 48.0F};
    private static final float[] CURT = new float[]{96.0F, 32.0F, 112.0F, 48.0F};
    private static final float[] VENT = new float[]{112.0F, 32.0F, 128.0F, 48.0F};
    private static final float[] SPEAKER = new float[]{128.0F, 32.0F, 144.0F, 48.0F};
    private static final float[] BIN = new float[]{144.0F, 32.0F, 160.0F, 48.0F};
    private static final float[] BUTTONS = new float[]{160.0F, 32.0F, 176.0F, 48.0F};
    private static final float[] LOGO = new float[]{176.0F, 32.0F, 192.0F, 48.0F};
    private static final float[] TAILL = new float[]{192.0F, 32.0F, 208.0F, 48.0F};
    private static final float[] STOPK = new float[]{240.0F, 32.0F, 256.0F, 48.0F};
    private static final double L2 = 8.0;
    private static final double WO = 1.5;
    private static final double WI = 1.42;
    private static final double FLOOR_Y = 1.0;
    private static final double BODY_Y0 = 0.85;
    private static final double BAND0 = 1.77;
    private static final double BAND1 = 2.98;
    private static final double WIN0 = 1.85;
    private static final double WIN1 = 2.9;
    private static final double SIDE_TOP = 3.25;
    private static final double[][] PROF = new double[][]{{1.5, 3.25}, {1.38, 3.58}, {1.1, 3.8}, {0.6, 3.92}, {0.0, 3.95}};
    private static final double CEIL_Y = 3.45;
    private static final double COVE_Y = 3.22;
    private static final double COVE_X = 0.75;
    private static final double DOOR_Z = 6.2;
    private static final double DOOR_HW = 0.65;
    private static final double DOOR_TOP = 3.15;
    private static final double PART = 5.5;
    private static final double CAB = 7.0;
    private static final double AISLE = 0.48;
    private static final double[] BAYS = new double[]{-4.5, -2.7, -0.9, 0.9, 2.7, 4.5};
    private static final double WIN_HL = 0.72;
    private static final double[][] NOSE = new double[][]{
        {0.55, 1.36, 1.02},
        {0.85, 1.5, 1.12},
        {1.3, 1.5, 1.1},
        {1.62, 1.5, 1.0},
        {1.95, 1.5, 0.86},
        {2.6, 1.5, 0.56},
        {3.25, 1.5, 0.22},
        {3.58, 1.38, 0.06},
        {3.8, 1.1, 0.0}
    };
    private static final int NN = 12;
    private static final int GLASS_J0 = 4;
    private static final int GLASS_J1 = 6;
    private static final double GLASS_HW = 1.24;

    public RailCarRenderer(Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    public RailCarRenderer.State createRenderState() {
        return new RailCarRenderer.State();
    }

    protected int getBlockLightLevel(RailCarEntity entity, BlockPos pos) {
        return Math.max(4, entity.level().getBrightness(LightLayer.BLOCK, pos.above(2)));
    }

    protected int getSkyLightLevel(RailCarEntity entity, BlockPos pos) {
        return entity.level().getBrightness(LightLayer.SKY, pos.above(3));
    }

    protected boolean affectedByCulling(RailCarEntity entity) {
        return false;
    }

    public void extractRenderState(RailCarEntity car, RailCarRenderer.State st, float partial) {
        super.extractRenderState(car, st, partial);
        RailLine l = RailClient.line;
        RailRun r = l == null ? null : l.run(car.track(), car.train());
        st.ok = r != null && !r.cancelled && car.car() < l.cars;
        if (st.ok) {
            double t = MetroClock.at(partial, car.level().getGameTime());
            double head = r.d(t);
            double center = RailLine.carCenter(head, car.car());
            MetroLine.Pose p = l.poseAt(car.track(), center);
            st.ox = p.x() - st.x;
            st.oy = p.y() - st.y;
            st.oz = p.z() - st.z;
            st.yaw = p.yaw();
            st.pitch = p.pitch();
            st.doors = (float)r.doors(t);
            st.head = car.car() == 0;
            st.tail = car.car() == l.cars - 1;
            st.motor = car.car() == 1 || car.car() == l.cars - 2 && l.cars > 3;
            st.wheel = -center / 0.45;
            st.number = 6000 + car.track() * 500 + Math.floorMod(car.train(), 50) * 10 + car.car() + 1;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().position();
            st.near = cam.distanceToSqr(p.x(), p.y() + 2.0, p.z()) < 4096.0;
            double s = car.track() == 0 ? center : l.route.length - center;
            boolean tunnel = s > l.route.tunnelFrom && s < l.route.tunnelTo;
            long day = car.level().getDayTime() % 24000L;
            st.emergency = r.halted;
            boolean parked = r.parked(t, l.route.stops.length - 1);
            st.lamps = !st.emergency && !parked && (tunnel || day > 12800L && day < 23200L);
            RailRoute.Stop[] stops = l.route.stops(car.track());
            RailRoute.Stop[] line = l.route.stops(0);
            st.dest = stops[stops.length - 1].name();
            st.route = shortName(line[0].name()) + " — " + shortName(line[line.length - 1].name());
            int at = r.stop(t);
            double until = r.until(t);
            st.closing = at >= 0 && st.doors > 0.01 && until > 0.0 && until < 5.0;
            st.blink = (long)(t / 6.0) % 2L == 0L;
            boolean second = (long)(t / 70.0) % 2L == 1L;
            if (st.emergency) {
                st.display = "Задержка по техническим причинам";
            } else if (parked) {
                st.display = "Поезд дальше не идёт · посадки нет";
            } else if (at >= 0 && stops[at].kind() == 2) {
                st.display = second ? "Пограничный и таможенный контроль" : "Станция «" + stops[at].name() + "»";
            } else if (at >= 0 && st.doors > 0.01) {
                st.display = st.closing ? "Осторожно, двери закрываются!" : (at == stops.length - 1 ? "Конечная: «" : "Станция «") + stops[at].name() + "»";
            } else {
                int next = l.nextStop(r, t);
                if (next < 0) {
                    st.display = "";
                } else if (at < 0 && second && r.arrival(next) != Double.MAX_VALUE) {
                    double sec = Math.max(0.0, (r.arrival(next) - t) / 20.0);
                    String eta = sec >= 90.0 ? Math.round(sec / 60.0) + " мин" : (long)Math.ceil(sec) + " с";
                    st.display = "Через " + eta + "  ·  " + Math.round(r.v(t) * 3.6) + " км/ч";
                } else if (r.express) {
                    st.display = "Экспресс · следующая: «" + stops[next].name() + "»";
                } else {
                    st.display = "Следующая: «" + stops[next].name() + "»";
                }
            }
        }
    }

    private static String shortName(String name) {
        int i = name.indexOf(45);
        return i > 0 ? name.substring(0, i) : name;
    }

    public void submit(RailCarRenderer.State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (st.ok) {
            pose.pushPose();
            pose.translate(st.ox, st.oy, st.oz);
            pose.mulPose(Axis.YP.rotationDegrees(-st.yaw));
            pose.mulPose(Axis.XP.rotationDegrees(st.pitch));
            int sky = LightTexture.sky(st.lightCoords);
            int outside = LightTexture.pack(Math.max(5, LightTexture.block(st.lightCoords)), sky);
            int inside = st.lamps
                ? 15728880
                : (st.emergency ? LightTexture.pack(4, Math.min(sky, 4)) : LightTexture.pack(Math.max(9, LightTexture.block(st.lightCoords)), sky));
            collector.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(TEX), (p, vc) -> {
                MetroGeo.Brush b = new MetroGeo.Brush();
                b.pose = p;
                b.vc = vc;
                exterior(b.light(outside), st, outside);
                interior(b.light(inside), st);
                lamps(b.light(st.lamps ? 15728880 : inside), st, inside);
            });
            collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(TEX), (p, vc) -> {
                MetroGeo.Brush b = new MetroGeo.Brush();
                b.pose = p;
                b.vc = vc;
                glass(b.light(outside), st);
            });
            if (st.near) {
                this.texts(st, pose, collector);
            }

            pose.popPose();
            super.submit(st, pose, collector, camera);
        }
    }

    private static MetroGeo.Brush tex(MetroGeo.Brush b, float[] r) {
        return b.tex(r[0], r[1], r[2], r[3]);
    }

    private static MetroGeo.Brush tint(MetroGeo.Brush b, float[] r, int rgb) {
        return b.tint(r[0], r[1], r[2], r[3], rgb);
    }

    private static void decalX(MetroGeo.Brush b, int s, double x, double z0, double z1, double y0, double y1, float[] r) {
        float u0 = r[0] / 256.0F;
        float v0 = r[1] / 256.0F;
        float u1 = r[2] / 256.0F;
        float v1 = r[3] / 256.0F;
        b.r = b.g = b.b = 255;
        if (s > 0) {
            b.quadUv(x, y1, z0, x, y1, z1, x, y0, z1, x, y0, z0, u1, v0, u0, v1);
        } else {
            b.quadUv(x, y1, z1, x, y1, z0, x, y0, z0, x, y0, z1, u1, v0, u0, v1);
        }
    }

    private static void decalZ(MetroGeo.Brush b, int f, double x0, double x1, double y0, double y1, double zLo, double zHi, float[] r) {
        float u0 = r[0] / 256.0F;
        float v0 = r[1] / 256.0F;
        float u1 = r[2] / 256.0F;
        float v1 = r[3] / 256.0F;
        b.r = b.g = b.b = 255;
        if (f > 0) {
            b.quadUv(x1, y1, zHi, x0, y1, zHi, x0, y0, zLo, x1, y0, zLo, u1, v0, u0, v1);
        } else {
            b.quadUv(x0, y1, zHi, x1, y1, zHi, x1, y0, zLo, x0, y0, zLo, u1, v0, u0, v1);
        }
    }

    private static void decalDown(MetroGeo.Brush b, double y, double x0, double x1, double z0, double z1, float[] r) {
        b.r = b.g = b.b = 255;
        b.quadUv(x0, y, z0, x1, y, z0, x1, y, z1, x0, y, z1, r[0] / 256.0F, r[1] / 256.0F, r[2] / 256.0F, r[3] / 256.0F);
    }

    private static void face(MetroGeo.Brush b, double wx, double wy, double wz, double[] p0, double[] p1, double[] p2, double[] p3) {
        double ux = p1[0] - p0[0];
        double uy = p1[1] - p0[1];
        double uz = p1[2] - p0[2];
        double vx = p3[0] - p0[0];
        double vy = p3[1] - p0[1];
        double vz = p3[2] - p0[2];
        double nx = uy * vz - uz * vy;
        double ny = uz * vx - ux * vz;
        double nz = ux * vy - uy * vx;
        if (nx * nx + ny * ny + nz * nz < 1.0E-12) {
            vx = p2[0] - p0[0];
            vy = p2[1] - p0[1];
            vz = p2[2] - p0[2];
            nx = uy * vz - uz * vy;
            ny = uz * vx - ux * vz;
            nz = ux * vy - uy * vx;
        }

        if (nx * wx + ny * wy + nz * wz >= 0.0) {
            b.quad(p0[0], p0[1], p0[2], p1[0], p1[1], p1[2], p2[0], p2[1], p2[2], p3[0], p3[1], p3[2]);
        } else {
            b.quad(p0[0], p0[1], p0[2], p3[0], p3[1], p3[2], p2[0], p2[1], p2[2], p1[0], p1[1], p1[2]);
        }
    }

    private static void hex(MetroGeo.Brush b, double[][] c) {
        double cx = 0.0;
        double cy = 0.0;
        double cz = 0.0;

        for (double[] p : c) {
            cx += p[0] / 8.0;
            cy += p[1] / 8.0;
            cz += p[2] / 8.0;
        }

        int[][] faces = new int[][]{{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
        int r0 = b.r;
        int g0 = b.g;
        int b0 = b.b;

        for (int[] f : faces) {
            double fx = (c[f[0]][0] + c[f[1]][0] + c[f[2]][0] + c[f[3]][0]) / 4.0 - cx;
            double fy = (c[f[0]][1] + c[f[1]][1] + c[f[2]][1] + c[f[3]][1]) / 4.0 - cy;
            double fz = (c[f[0]][2] + c[f[1]][2] + c[f[2]][2] + c[f[3]][2]) / 4.0 - cz;
            double len = Math.sqrt(fx * fx + fy * fy + fz * fz) + 1.0E-9;
            double k = fy / len > 0.6 ? 1.0 : (fy / len < -0.6 ? 0.55 : (Math.abs(fx) > Math.abs(fz) ? 0.7 : 0.82));
            b.r = (int)(r0 * k);
            b.g = (int)(g0 * k);
            b.b = (int)(b0 * k);
            face(b, fx, fy, fz, c[f[0]], c[f[1]], c[f[2]], c[f[3]]);
        }

        b.r = r0;
        b.g = g0;
        b.b = b0;
    }

    private static void rod(MetroGeo.Brush b, double x0, double y0, double z0, double x1, double y1, double z1, double r) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(l < 1.0E-6)) {
            dx /= l;
            dy /= l;
            dz /= l;
            double ax = Math.abs(dy) < 0.9 ? 0.0 : 1.0;
            double ay = Math.abs(dy) < 0.9 ? 1.0 : 0.0;
            double ux = dy * 0.0 - dz * ay;
            double uy = dz * ax - dx * 0.0;
            double uz = dx * ay - dy * ax;
            double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux = ux / ul * r;
            uy = uy / ul * r;
            uz = uz / ul * r;
            double vx = dy * uz - dz * uy;
            double vy = dz * ux - dx * uz;
            double vz = dx * uy - dy * ux;
            double[][] c = new double[8][];

            for (int i = 0; i < 8; i++) {
                double su = (i & 1) == 0 ? -1.0 : 1.0;
                double sv = (i & 2) == 0 ? -1.0 : 1.0;
                double bx = (i & 4) == 0 ? x0 : x1;
                double by = (i & 4) == 0 ? y0 : y1;
                double bz = (i & 4) == 0 ? z0 : z1;
                c[i] = new double[]{bx + su * ux + sv * vx, by + su * uy + sv * vy, bz + su * uz + sv * vz};
            }

            hex(b, c);
        }
    }

    private static void wallXs(MetroGeo.Brush b, int s, double x, double y0, double y1, double z0, double z1) {
        if (s < 0) {
            b.wallX(x, y0, y1, z0, z1);
        } else {
            b.quad(x, y0, z1, x, y0, z0, x, y1, z0, x, y1, z1);
        }
    }

    private static void wallZs(MetroGeo.Brush b, int f, double z, double y0, double y1, double x0, double x1) {
        if (f > 0) {
            b.wallZ(z, y0, y1, x0, x1);
        } else {
            b.quad(x1, y0, z, x0, y0, z, x0, y1, z, x1, y1, z);
        }
    }

    private static void tiledXs(MetroGeo.Brush b, int s, double x, double y0, double y1, double z0, double z1, double tileZ, double tileY, float[] r) {
        double z = z0;

        while (z < z1 - 1.0E-6) {
            double ze = Math.min(z1, z + tileZ);
            float ue = r[0] + (r[2] - r[0]) * (float)((ze - z) / tileZ);
            double y = y0;

            while (y < y1 - 1.0E-6) {
                double yt = Math.min(y1, y + tileY);
                float vs = r[3] - (r[3] - r[1]) * (float)((yt - y) / tileY);
                float a = 256.0F;
                if (s < 0) {
                    b.quadUv(x, y, z, x, y, ze, x, yt, ze, x, yt, z, r[0] / a, r[3] / a, ue / a, vs / a);
                } else {
                    b.quadUv(x, y, ze, x, y, z, x, yt, z, x, yt, ze, ue / a, r[3] / a, r[0] / a, vs / a);
                }

                y += tileY;
            }

            z += tileZ;
        }
    }

    private static List<double[]> cut(double z0, double z1, List<double[]> holes) {
        List<double[]> out = new ArrayList<>();
        out.add(new double[]{z0, z1});

        for (double[] h : holes) {
            List<double[]> next = new ArrayList<>();

            for (double[] seg : out) {
                if (!(h[1] <= seg[0]) && !(h[0] >= seg[1])) {
                    if (h[0] > seg[0]) {
                        next.add(new double[]{seg[0], h[0]});
                    }

                    if (h[1] < seg[1]) {
                        next.add(new double[]{h[1], seg[1]});
                    }
                } else {
                    next.add(seg);
                }
            }

            out = next;
        }

        return out;
    }

    private static List<double[]> doorHoles() {
        List<double[]> h = new ArrayList<>();

        for (int e : new int[]{1, -1}) {
            h.add(new double[]{e * 6.2 - 0.65, e * 6.2 + 0.65});
        }

        return h;
    }

    private static List<double[]> windowHoles() {
        List<double[]> h = new ArrayList<>();

        for (double c : BAYS) {
            h.add(new double[]{c - 0.72, c + 0.72});
        }

        return h;
    }

    private static double[] cabWindow(int dir) {
        return dir > 0 ? new double[]{7.15, 7.85} : new double[]{-7.85, -7.15};
    }

    private static boolean cab(RailCarRenderer.State st, int dir) {
        return dir > 0 ? st.head : st.tail;
    }

    private static double lerp(double f, double a, double b) {
        return a + (b - a) * f;
    }

    private static void exterior(MetroGeo.Brush b, RailCarRenderer.State st, int outside) {
        for (int s : new int[]{1, -1}) {
            side(b, st, s);
        }

        roof(b, st);
        under(b, st);

        for (int dir : new int[]{1, -1}) {
            if (cab(st, dir)) {
                nose(b, st, dir, false);
                noseDetails(b, st, dir, outside);
            } else {
                gangway(b, dir);
            }
        }
    }

    private static double[] stripe(RailCarRenderer.State st, double z) {
        double yb = 1.2;
        double yt = 1.42;

        for (int dir : new int[]{1, -1}) {
            if (cab(st, dir)) {
                double f = Math.max(0.0, Math.min(1.0, (dir * z - 6.8500000000000005) / 1.15));
                f = f * f * (3.0 - 2.0 * f);
                yb = lerp(f, yb, 0.86);
                yt = lerp(f, yt, 1.62);
            }
        }

        return new double[]{yb, yt};
    }

    private static void side(MetroGeo.Brush b, RailCarRenderer.State st, int s) {
        double x = s * 1.5;
        List<double[]> doors = doorHoles();

        for (double[] seg : cut(-8.0, 8.0, doors)) {
            wallXs(b.color(15856372), s, x, 0.85, 1.77, seg[0], seg[1]);

            for (double z = seg[0]; z < seg[1] - 1.0E-6; z += 0.25) {
                double ze = Math.min(seg[1], z + 0.25);
                double[] a = stripe(st, z);
                double[] c = stripe(st, ze);
                double xo = x + s * 0.003;
                face(
                    b.color(12849711),
                    s,
                    0.0,
                    0.0,
                    new double[]{xo, a[0], z},
                    new double[]{xo, c[0], ze},
                    new double[]{xo, c[1], ze},
                    new double[]{xo, a[1], z}
                );
                face(
                    b.color(2040875),
                    s,
                    0.0,
                    0.0,
                    new double[]{xo, a[1] + 0.03, z},
                    new double[]{xo, c[1] + 0.03, ze},
                    new double[]{xo, c[1] + 0.07, ze},
                    new double[]{xo, a[1] + 0.07, z}
                );
            }
        }

        List<double[]> holes = new ArrayList<>(doors);
        List<double[]> wins = windowHoles();
        holes.addAll(wins);
        List<double[]> cabWins = new ArrayList<>();

        for (int dir : new int[]{1, -1}) {
            if (cab(st, dir)) {
                cabWins.add(cabWindow(dir));
            }
        }

        holes.addAll(cabWins);
        b.color(2040875);

        for (double[] seg : cut(-8.0, 8.0, holes)) {
            wallXs(b, s, x, 1.77, 2.98, seg[0], seg[1]);
        }

        for (double[] w : wins) {
            wallXs(b, s, x, 1.77, 1.85, w[0], w[1]);
            wallXs(b, s, x, 2.9, 2.98, w[0], w[1]);
            b.color(1316120);
            wallXs(b, s, x + s * 0.002, 1.85, 1.8800000000000001, w[0], w[1]);
            wallXs(b, s, x + s * 0.002, 2.87, 2.9, w[0], w[1]);
            b.color(2040875);
        }

        for (double[] w : cabWins) {
            wallXs(b, s, x, 1.77, 2.0, w[0], w[1]);
            wallXs(b, s, x, 2.85, 2.98, w[0], w[1]);
        }

        b.color(15856372);

        for (double[] seg : cut(-8.0, 8.0, doors)) {
            wallXs(b, s, x, 2.98, 3.15, seg[0], seg[1]);
        }

        wallXs(b, s, x, 3.15, 3.25, -8.0, 8.0);

        for (int e : new int[]{1, -1}) {
            door(b, st, s, e);
        }

        if (st.near) {
            for (double zc : new double[]{-2.2, 2.2}) {
                tex(b, LOGO);
                decalX(b, s, x + s * 0.004, zc - 0.12, zc + 0.12, 1.52, 1.76, LOGO);
            }

            for (int e : new int[]{1, -1}) {
                double zc = e * 5.38;
                decalX(b, s, x + s * 0.004, zc - 0.11, zc + 0.11, 2.3, 2.52, ACCESS);
                if (!cab(st, e)) {
                    double zd = e * 7.3500000000000005;
                    b.color(1710878).box(x, 2.28, zd - 0.4, x + s * 0.02, 2.56, zd + 0.4);
                    decalX(b, s, x + s * 0.021, zd - 0.38, zd + 0.38, 2.3, 2.54, LED);
                }
            }
        }
    }

    private static void door(MetroGeo.Brush b, RailCarRenderer.State st, int s, int e) {
        double x = s * 1.5;
        double c = e * 6.2;
        boolean opens = s < 0;
        double open = opens ? st.doors : 0.0;
        double slide = open * 0.61;
        double plug = Math.min(1.0, open * 5.0) * 0.05;

        for (int leaf : new int[]{-1, 1}) {
            double z0 = c + leaf * slide + (leaf < 0 ? -0.65 : 0.0);
            double z1 = z0 + 0.65;
            double xo = x + s * (0.012 + plug);
            double xi = xo - s * 0.05;
            double edge = leaf < 0 ? z1 : z0;
            double far = leaf < 0 ? z0 : z1;
            b.color(12849711);
            b.box(xi, 1.0, z0, xo, 2.02, z1);
            b.box(xi, 2.86, z0, xo, 3.15, z1);
            b.box(xi, 2.02, far - Math.signum(far - edge) * 0.1, xo, 2.86, far);
            b.box(xi, 2.02, edge, xo, 2.86, edge + Math.signum(far - edge) * 0.1);
            b.color(1316120).box(xo, 1.0, edge - 0.015, xo + s * 0.004, 3.15, edge + 0.015);
            if (st.near) {
                double zb = edge + Math.signum(far - edge) * 0.16;
                decalX(b, s, xo + s * 0.003, zb - 0.06, zb + 0.06, 1.88, 2.0, BTN);
            }
        }

        b.color(1316120);
        wallXs(b, s, x + s * 0.003, 1.0, 3.15, c - 0.65 - 0.03, c - 0.65);
        wallXs(b, s, x + s * 0.003, 1.0, 3.15, c + 0.65, c + 0.65 + 0.03);
        wallXs(b, s, x + s * 0.003, 3.15, 3.1799999999999997, c - 0.65 - 0.03, c + 0.65 + 0.03);
        b.color(9080726).box(x, 0.88, c - 0.65, x + s * 0.12, 0.98, c + 0.65);
        b.color(15253536).box(x + s * 0.1, 0.981, c - 0.65, x + s * 0.12, 0.985, c + 0.65);
        int lamp = open > 0.01 ? (st.closing ? (st.blink ? 16752672 : 3811856) : 3203168) : 3026996;
        int keep = b.light;
        if (open > 0.01) {
            b.light(15728880);
        }

        b.color(lamp).box(x, 3.19, c - 0.3, x + s * 0.03, 3.23, c + 0.3);
        b.light(keep);
    }

    private static void roof(MetroGeo.Brush b, RailCarRenderer.State st) {
        double z0 = -8.0;
        double z1 = 8.0;

        for (int s : new int[]{1, -1}) {
            for (int k = 0; k < PROF.length - 1; k++) {
                double xa = s * PROF[k][0];
                double ya = PROF[k][1];
                double xb = s * PROF[k + 1][0];
                double yb = PROF[k + 1][1];
                b.color(k == 0 ? 15856372 : 12567754);
                face(b, s, 1.0, 0.0, new double[]{xa, ya, z0}, new double[]{xa, ya, z1}, new double[]{xb, yb, z1}, new double[]{xb, yb, z0});
            }

            b.color(10133671).box(s * 1.4, 3.5, z0 + 0.1, s * 1.44, 3.56, z1 - 0.1);
        }

        double a0 = -4.4;
        double a1 = -1.6;
        b.color(13488598).box(-0.95, 3.9, a0, 0.95, 4.22, a1);
        tex(b, ACTOP);
        b.flat(4.222, -0.92, 0.92, a0 + 0.05, a1 - 0.05);

        for (int s : new int[]{1, -1}) {
            tiledXs(tex(b, GRILLE), s, s * 0.952, 3.94, 4.18, a0 + 0.2, a1 - 0.2, 0.6, 0.24, GRILLE);
        }

        for (int e : new int[]{1, -1}) {
            double ze = e > 0 ? a1 : a0;
            b.color(12764876);
            hex(
                b,
                new double[][]{
                    {-0.95, 3.9, ze},
                    {0.95, 3.9, ze},
                    {-0.95, 4.22, ze},
                    {0.95, 4.22, ze},
                    {-0.95, 3.9, ze + e * 0.45},
                    {0.95, 3.9, ze + e * 0.45},
                    {-0.95, 3.91, ze + e * 0.45},
                    {0.95, 3.91, ze + e * 0.45}
                }
            );
        }

        b.color(11909824).box(-0.4, 3.92, 4.0, 0.4, 3.99, 4.8);
        b.color(2763824).box(-0.04, 3.95, 5.6, 0.04, 4.25, 5.68);
        if (st.motor) {
            pantograph(b, 2.6);
        }

        for (int dir : new int[]{1, -1}) {
            if (cab(st, dir)) {
                double zh = dir * 7.4;

                for (int s : new int[]{1, -1}) {
                    b.cylZ(s * 0.3, 3.99, Math.min(zh, zh + dir * 0.3), Math.max(zh, zh + dir * 0.3), 0.045, 8, 2763824);
                }

                rod(b, 0.5, 3.92, dir * 6.7, 0.5, 4.3, dir * 6.7, 0.012);
                b.color(2763824).box(-0.5, 3.92, dir * 6.4 - 0.1, -0.3, 3.98, dir * 6.4 + 0.1);
            }
        }
    }

    private static void pantograph(MetroGeo.Brush b, double zc) {
        double base = 3.93;
        double top = 5.58;
        b.color(3026996).box(-0.62, base, zc - 0.85, 0.62, base + 0.06, zc + 0.85);

        for (int sx : new int[]{1, -1}) {
            for (int sz : new int[]{1, -1}) {
                double ix = sx * 0.48;
                double iz = zc + sz * 0.68;
                b.cylY(ix, iz, base + 0.06, base + 0.3, 0.05, 8, 11094060);

                for (double y = base + 0.1; y < base + 0.29; y += 0.06) {
                    b.cylY(ix, iz, y, y + 0.02, 0.075, 8, 12606008);
                }
            }
        }

        b.color(3816770).box(-0.55, base + 0.3, zc - 0.75, 0.55, base + 0.36, zc + 0.75);
        double yk = (base + 0.4 + top) / 2.0 + 0.1;
        double zk = zc + 0.62;
        b.color(5593182);

        for (int sx : new int[]{1, -1}) {
            rod(b, sx * 0.32, base + 0.4, zc - 0.55, sx * 0.16, yk, zk, 0.025);
            rod(b, sx * 0.15, yk, zk, sx * 0.05, top - 0.14, zc - 0.12, 0.018);
        }

        b.color(2763824).box(-0.18, yk - 0.03, zk - 0.03, 0.18, yk + 0.03, zk + 0.03);
        b.color(8027782);
        rod(b, 0.0, base + 0.36, zc + 0.25, 0.0, yk - 0.35, zk - 0.2, 0.03);
        b.color(3816770).box(-0.5, top - 0.14, zc - 0.2, 0.5, top - 0.09, zc - 0.04);
        b.color(1710877).box(-0.62, top - 0.06, zc - 0.19, 0.62, top, zc - 0.13);
        b.color(1710877).box(-0.62, top - 0.06, zc - 0.11, 0.62, top, zc - 0.05);
        b.color(5593182);

        for (int sx : new int[]{1, -1}) {
            rod(b, sx * 0.62, top - 0.03, zc - 0.12, sx * 0.86, top - 0.22, zc - 0.12, 0.012);
        }

        b.cylZ(0.35, base + 0.05, zc + 0.85, zc + 1.8, 0.03, 6, 1710877);
        b.color(6975093).box(-0.35, base, zc + 1.8, 0.45, base + 0.35, zc + 2.4);
        b.cylZ(0.35, base + 0.05, zc + 2.4, 7.7, 0.03, 6, 1710877);
    }

    private static void under(MetroGeo.Brush b, RailCarRenderer.State st) {
        b.color(2895668).flatDown(0.85, -1.5, 1.5, -8.0, 8.0);
        b.color(2895668).box(-1.25, 0.75, -7.4, 1.25, 0.85, 7.4);
        double sk = 3.8999999999999995;

        for (int s : new int[]{1, -1}) {
            double x = s * 1.47;
            wallXs(b.color(3817286), s, x, 0.5, 0.85, -sk, sk);
            b.color(2764082).flatDown(0.5, Math.min(x, x - s * 0.06), Math.max(x, x - s * 0.06), -sk, sk);

            for (double zc : new double[]{-2.6, 0.0, 2.6}) {
                tiledXs(tex(b, GRILLE), s, x + s * 0.003, 0.56, 0.8, zc - 0.6, zc + 0.6, 0.4, 0.24, GRILLE);
            }

            for (int e : new int[]{1, -1}) {
                double za = e * 7.25;
                double zb = e * 7.9;
                wallXs(b.color(3817286), s, x, 0.62, 0.85, Math.min(za, zb), Math.max(za, zb));
            }
        }

        for (double z : new double[]{-3.4, -1.0, 1.4}) {
            b.color(2763824).box(-1.1, 0.42, z, 1.1, 0.75, z + 1.7);
        }

        for (double c : new double[]{-5.6, 5.6}) {
            bogie(b, st, c);
        }
    }

    private static void bogie(MetroGeo.Brush b, RailCarRenderer.State st, double c) {
        for (int s : new int[]{1, -1}) {
            b.color(3422013).box(s * 0.98, 0.4, c - 1.35, s * 1.12, 0.58, c + 1.35);
            b.color(3422013).box(s * 0.96, 0.32, c - 0.45, s * 1.14, 0.52, c + 0.45);

            for (double a : new double[]{-1.0, 1.0}) {
                b.color(4869717).box(s * 0.88, 0.33, c + a - 0.17, s * 1.16, 0.58, c + a + 0.17);
                b.color(5922406).box(s * 1.16, 0.38, c + a - 0.09, s * 1.19, 0.53, c + a + 0.09);
                b.cylY(s * 1.02, c + a, 0.58, 0.76, 0.08, 8, 5264476);

                for (double y = 0.6; y < 0.75; y += 0.045) {
                    b.cylY(s * 1.02, c + a, y, y + 0.018, 0.092, 8, 8422540);
                }

                b.color(3816770).box(s * 0.56, 0.36, c + a * 0.62 - 0.1, s * 0.8, 0.56, c + a * 0.62 + 0.1);
                float[] wf = new float[]{WHEEL[0], WHEEL[1], WHEEL[2], WHEEL[3]};
                b.cylX(s * 0.72, 0.45, c + a, 0.45, 0.06, 18, st.wheel, wf, 10791345);
                b.cylX(s * 0.645, 0.45, c + a, 0.49, 0.015, 18, st.wheel, null, 7238522);
            }

            b.cylY(s * 0.85, c, 0.58, 0.8, 0.17, 12, 1974050);
            b.color(4869717).box(s * 0.68, 0.8, c - 0.2, s * 1.02, 0.84, c + 0.2);
            b.color(12097066);
            rod(b, s * 1.15, 0.5, c - 0.95, s * 1.2, 0.74, c - 0.3, 0.03);
            b.color(2763824);
            rod(b, s * 0.72, 0.58, c - 1.38, s * 0.72, 0.1, c - 1.5, 0.015);
        }

        b.color(3422013).box(-1.0, 0.38, c - 0.2, 1.0, 0.52, c + 0.2);

        for (double a : new double[]{-1.0, 1.0}) {
            b.cylX(0.0, 0.45, c + a, 0.07, 0.66, 8, 0.0, null, 3816770);
            if (st.motor) {
                b.color(3027253).box(-0.45, 0.24, c + a * 0.52 - 0.18, 0.45, 0.62, c + a * 0.52 + 0.18);
                b.color(3816770).box(0.3, 0.3, c + a * 0.82 - 0.1, 0.55, 0.58, c + a * 0.82 + 0.1);
            }
        }
    }

    private static void gangway(MetroGeo.Brush b, int dir) {
        double z = dir * 8.0;
        wallZs(b.color(15856372), dir, z, 0.85, 3.25, -1.5, 1.5);
        endCap(b, z, 0.0);
        double z1 = z + dir * 0.4;
        double lo = Math.min(z, z1);
        double hi = Math.max(z, z1);

        for (int s : new int[]{1, -1}) {
            tiledXs(tex(b, BELLOWS), s, s * 0.62, 0.98, 3.3, lo, hi, 0.4, 0.5, BELLOWS);
            b.color(1842464).box(s * 0.6, 0.98, z1 - 0.03, s * 0.66, 3.3, z1 + 0.03);
            rod(b.color(13225427), s * 0.9, 1.25, z + dir * 0.04, s * 0.9, 2.6, z + dir * 0.04, 0.02);
            b.color(2763824).box(s * 1.02, 0.95, z, s * 1.22, 1.15, z + dir * 0.12);
        }

        b.color(1842464).flat(3.3, -0.62, 0.62, lo, hi);
        b.color(1842464).box(-0.66, 3.27, z1 - 0.03, 0.66, 3.33, z1 + 0.03);
        b.color(3816770).flat(0.99, -0.6, 0.6, lo, hi);
        b.color(2763824).box(-0.08, 0.55, Math.min(z, z + dir * 0.55), 0.08, 0.7, Math.max(z, z + dir * 0.55));
        b.color(3816770).box(-0.17, 0.5, Math.min(z + dir * 0.32, z + dir * 0.4), 0.17, 0.78, Math.max(z + dir * 0.32, z + dir * 0.4));
    }

    private static void endCap(MetroGeo.Brush b, double z, double yFrom) {
        b.color(12567754);

        for (int k = 0; k < PROF.length - 1; k++) {
            if (!(PROF[k][1] < yFrom - 1.0E-6)) {
                double xa = PROF[k][0];
                double ya = PROF[k][1];
                double xb = PROF[k + 1][0];
                double yb = PROF[k + 1][1];
                face(b, 0.0, 0.0, Math.signum(z), new double[]{-xa, ya, z}, new double[]{xa, ya, z}, new double[]{xb, yb, z}, new double[]{-xb, yb, z});
            }
        }
    }

    private static double[] nosePt(int dir, int j, int i) {
        double hw = NOSE[j][1];
        double x = -hw + 2.0 * hw * i / 12.0;
        return new double[]{x, NOSE[j][0], dir * (8.0 + NOSE[j][2] * shape(Math.abs(x) / hw))};
    }

    private static double shape(double u) {
        return Math.sqrt(Math.max(0.0, 1.0 - u * u * u));
    }

    private static double noseZ(double x, double y) {
        for (int j = 0; j < NOSE.length - 1; j++) {
            if (y <= NOSE[j + 1][0] || j == NOSE.length - 2) {
                double f = Math.max(0.0, Math.min(1.0, (y - NOSE[j][0]) / (NOSE[j + 1][0] - NOSE[j][0])));
                double hw = lerp(f, NOSE[j][1], NOSE[j + 1][1]);
                double dz = lerp(f, NOSE[j][2], NOSE[j + 1][2]);
                return 8.0 + dz * shape(Math.min(1.0, Math.abs(x) / hw));
            }
        }

        return 8.0;
    }

    private static void nose(MetroGeo.Brush b, RailCarRenderer.State st, int dir, boolean glass) {
        for (int j = 0; j < NOSE.length - 1; j++) {
            for (int i = 0; i < 12; i++) {
                double[] p0 = nosePt(dir, j, i);
                double[] p1 = nosePt(dir, j, i + 1);
                double[] p2 = nosePt(dir, j + 1, i + 1);
                double[] p3 = nosePt(dir, j + 1, i);
                double xm = (p0[0] + p1[0]) / 2.0;
                boolean isGlass = j >= 4 && j < 6 && Math.abs(xm) < 1.24;
                if (isGlass == glass) {
                    if (!glass) {
                        b.color(j == 0 ? 3817286 : (j <= 2 ? 12849711 : (j == 3 ? 15856372 : (j <= 6 ? 2040875 : 15856372))));
                    }

                    face(b, xm, 0.2, dir * 0.6, p0, p1, p2, p3);
                }
            }
        }

        if (!glass) {
            b.color(2895668);

            for (int i = 0; i < 12; i++) {
                double[] p0 = nosePt(dir, 0, i);
                double[] p1 = nosePt(dir, 0, i + 1);
                face(b, 0.0, -1.0, 0.0, p0, p1, new double[]{p1[0], p1[1], dir * 8.0}, new double[]{p0[0], p0[1], dir * 8.0});
            }

            endCap(b, dir * 8.0, NOSE[NOSE.length - 1][0]);
        }
    }

    private static void onNose(MetroGeo.Brush b, int dir, double x0, double x1, double y0, double y1, float[] r) {
        double o = 0.015;
        double za0 = dir * (noseZ(x0, y0) + o);
        double zb0 = dir * (noseZ(x1, y0) + o);
        double za1 = dir * (noseZ(x0, y1) + o);
        double zb1 = dir * (noseZ(x1, y1) + o);
        float u0 = r[0] / 256.0F;
        float v0 = r[1] / 256.0F;
        float u1 = r[2] / 256.0F;
        float v1 = r[3] / 256.0F;
        b.r = b.g = b.b = 255;
        if (dir > 0) {
            b.quadUv(x1, y1, zb1, x0, y1, za1, x0, y0, za0, x1, y0, zb0, u1, v0, u0, v1);
        } else {
            b.quadUv(x0, y1, za1, x1, y1, zb1, x1, y0, zb0, x0, y0, za0, u1, v0, u0, v1);
        }
    }

    private static void noseDetails(MetroGeo.Brush b, RailCarRenderer.State st, int dir, int outside) {
        boolean front = dir > 0 && st.head;
        boolean rear = dir < 0 && st.tail;

        for (int s : new int[]{1, -1}) {
            b.light(front ? 15728880 : outside);
            onNose(b, dir, s * 0.72, s * 1.12, 1.22, 1.4, HEADL);
            b.light(rear ? 15728880 : outside);
            onNose(b, dir, s * 1.16, s * 1.36, 1.24, 1.38, TAILL);
        }

        b.light(front ? 15728880 : outside);
        onNose(b, dir, -0.18, 0.18, 3.32, 3.44, HEADL);
        b.light(outside);

        for (int s : new int[]{1, -1}) {
            onNose(b, dir, s * 0.25, s * 0.55, 0.92, 1.06, GRILLE);
        }

        b.color(1710877);

        for (int s : new int[]{1, -1}) {
            double xa = s * 0.25;
            double xb = s * 0.95;
            rod(b, xa, 2.02, dir * (noseZ(xa, 2.02) + 0.03), xb, 2.55, dir * (noseZ(xb, 2.55) + 0.03), 0.012);
        }

        double za = dir * 9.0;
        double zb = dir * 8.9;
        b.color(2763824);
        face(b, 0.0, -0.3, dir, new double[]{-1.25, 0.55, za}, new double[]{1.25, 0.55, za}, new double[]{1.1, 0.3, zb}, new double[]{-1.1, 0.3, zb});
        b.color(3356219).box(-0.95, 0.62, dir * 9.02, 0.95, 0.8, dir * 9.15);

        for (double y = 0.65; y < 0.79; y += 0.04) {
            b.color(4869717).box(-0.95, y, dir * 9.15, 0.95, y + 0.015, dir * 9.17);
        }

        b.color(1052690).box(-0.74, 2.98, dir * 8.02, 0.74, 3.2, dir * 8.12);
        decalZ(b, dir, -0.72, 0.72, 3.0, 3.18, dir * 8.121, dir * 8.121, LED);
        cabInside(b, st, dir);
    }

    private static void cabInside(MetroGeo.Brush b, RailCarRenderer.State st, int dir) {
        double zb = dir * 7.0;
        b.color(3816770).flat(1.002, -1.42, 1.42, Math.min(zb, dir * 8.8), Math.max(zb, dir * 8.8));
        b.color(3027512).box(-1.25, 1.0, dir * 8.05, 1.25, 1.72, dir * 8.58);
        double zf = dir * 8.58;
        double zr = dir * 8.12;
        tex(b, DESK);
        face(b, 0.0, 1.0, -dir, new double[]{-0.5, 1.72, zf}, new double[]{0.5, 1.72, zf}, new double[]{0.5, 1.88, zr}, new double[]{-0.5, 1.88, zr});

        for (int s : new int[]{1, -1}) {
            tex(b, BUTTONS);
            face(
                b,
                0.0,
                1.0,
                -dir,
                new double[]{s * 0.5, 1.72, zf},
                new double[]{s * 1.2, 1.72, zf},
                new double[]{s * 1.2, 1.8, zr},
                new double[]{s * 0.5, 1.8, zr}
            );
        }

        b.cylY(0.0, dir * 7.5, 1.0, 1.4, 0.05, 8, 2763824);
        b.color(2764083).box(-0.28, 1.4, dir * 7.25, 0.28, 1.52, dir * 7.72);
        b.color(2764083).box(-0.26, 1.52, dir * 7.18, 0.26, 2.35, dir * 7.28);
        b.color(1710877).box(-0.6, 3.12, dir * 8.05, 0.6, 3.16, dir * 8.25);
        wallZs(b.color(9212827), -dir, zb, 1.0, 3.22, -1.42, -0.45);
        wallZs(b.color(9212827), -dir, zb, 1.0, 3.22, 0.45, 1.42);
        wallZs(b.color(9212827), -dir, zb, 2.75, 3.22, -0.45, 0.45);
        wallZs(b.color(7568003), -dir, zb - dir * 0.004, 1.0, 2.75, -0.45, 0.45);
        wallZs(b.color(2502714), -dir, zb - dir * 0.006, 1.9, 2.5, -0.25, 0.25);
        b.color(13225427).box(0.25, 1.55, zb - dir * 0.06, 0.38, 1.6, zb - dir * 0.006);
        b.color(9212827).quad(-1.42, 3.22, zb, 1.42, 3.22, zb, 0.75, 3.45, zb, -0.75, 3.45, zb);
        b.color(10133671).flatDown(3.45, -1.42, 1.42, Math.min(zb, dir * 8.0), Math.max(zb, dir * 8.0));
    }

    private static void glass(MetroGeo.Brush b, RailCarRenderer.State st) {
        for (int dir : new int[]{1, -1}) {
            if (cab(st, dir)) {
                b.color(2109504).alpha(130);
                nose(b, st, dir, true);
                b.alpha(255);
            }
        }
    }

    private static void interior(MetroGeo.Brush b, RailCarRenderer.State st) {
        double zMin = st.tail ? -7.0 : -7.95;
        double zMax = st.head ? 7.0 : 7.95;
        tex(b, VINYL);
        b.tiledY(1.002, -1.42, 1.42, -5.5, 5.5, 1.0, VINYL[0], VINYL[1], VINYL[2], VINYL[3]);
        tex(b, CARPET);
        b.tiledY(1.004, -0.45, 0.45, -5.5, 5.5, 0.9, CARPET[0], CARPET[1], CARPET[2], CARPET[3]);
        tex(b, RIBBED);
        b.tiledY(1.002, -1.42, 1.42, 5.5, zMax, 0.8, RIBBED[0], RIBBED[1], RIBBED[2], RIBBED[3]);
        tex(b, RIBBED);
        b.tiledY(1.002, -1.42, 1.42, zMin, -5.5, 0.8, RIBBED[0], RIBBED[1], RIBBED[2], RIBBED[3]);

        for (int s : new int[]{1, -1}) {
            for (int e : new int[]{1, -1}) {
                double c = e * 6.2;
                b.color(15253536).flat(1.006, Math.min(s * 1.2999999999999998, s * 1.42), Math.max(s * 1.2999999999999998, s * 1.42), c - 0.65, c + 0.65);
                b.color(6975093).flat(1.002, Math.min(s * 1.42, s * 1.5), Math.max(s * 1.42, s * 1.5), c - 0.65, c + 0.65);
            }
        }

        ceiling(b, st, zMin, zMax);

        for (int s : new int[]{1, -1}) {
            walls(b, st, s, zMin, zMax);
        }

        for (int e : new int[]{1, -1}) {
            partition(b, st, e);
            vestibule(b, st, e, e > 0 ? zMax : zMin);
        }

        for (double c : BAYS) {
            for (int s : new int[]{1, -1}) {
                for (int f : new int[]{1, -1}) {
                    seat(b, st, c, s, f);
                }

                table(b, st, c, s);
            }
        }
    }

    private static void ceiling(MetroGeo.Brush b, RailCarRenderer.State st, double zMin, double zMax) {
        tex(b, PERF);
        b.tiledYDown(3.45, -0.75, 0.75, zMin, zMax, 0.75, PERF[0], PERF[1], PERF[2], PERF[3]);

        for (int s : new int[]{1, -1}) {
            tint(b, PANEL, 15328991);
            face(
                b,
                -s,
                -1.0,
                0.0,
                new double[]{s * 1.42, 3.22, zMin},
                new double[]{s * 1.42, 3.22, zMax},
                new double[]{s * 0.75, 3.45, zMax},
                new double[]{s * 0.75, 3.45, zMin}
            );
            if (st.near) {
                for (double z = -5.1; z < 5.2; z += 1.2) {
                    decalDown(b, 3.447, Math.min(s * 0.42, s * 0.62), Math.max(s * 0.42, s * 0.62), z, z + 0.7, DIFF);
                }

                for (double zc : new double[]{-3.6, 0.0, 3.6}) {
                    double xa = s * 1.18;
                    double xb = s * 0.98;
                    double ya = 3.2983880597014927;
                    double yb = 3.3670447761194033;
                    tex(b, SPEAKER);
                    face(
                        b,
                        -s,
                        -1.0,
                        0.0,
                        new double[]{xa, ya, zc - 0.1},
                        new double[]{xa, ya, zc + 0.1},
                        new double[]{xb, yb, zc + 0.1},
                        new double[]{xb, yb, zc - 0.1}
                    );
                }
            }
        }

        if (st.near) {
            for (double zc : new double[]{-5.2, 5.2}) {
                b.color(1710877).box(-0.06, 3.3800000000000003, zc - 0.06, 0.06, 3.45, zc + 0.06);
            }
        }
    }

    private static void walls(MetroGeo.Brush b, RailCarRenderer.State st, int s, double zMin, double zMax) {
        double x = s * 1.42;
        List<double[]> wins = windowHoles();
        tiledXs(tint(b, PANEL, 15328991), -s, x, 1.0, 1.85, -5.5, 5.5, 1.0, 0.8500000000000001, PANEL);
        tiledXs(tint(b, PANEL, 15328991), -s, x, 2.9, 3.22, -5.5, 5.5, 1.0, 0.3200000000000003, PANEL);

        for (double[] seg : cut(-5.5, 5.5, wins)) {
            tiledXs(tint(b, PANEL, 15328991), -s, x, 1.85, 2.9, seg[0], seg[1], seg[1] - seg[0], 1.0499999999999998, PANEL);
        }

        for (double[] w : wins) {
            b.color(14144975);

            for (int k = 0; k < 2; k++) {
                double z = w[k];
                face(
                    b,
                    0.0,
                    0.0,
                    k == 0 ? 1.0 : -1.0,
                    new double[]{x, 1.85, z},
                    new double[]{s * 1.5, 1.85, z},
                    new double[]{s * 1.5, 2.9, z},
                    new double[]{x, 2.9, z}
                );
            }

            b.color(14144975).flatDown(2.9, Math.min(x, s * 1.5), Math.max(x, s * 1.5), w[0], w[1]);
            b.color(15000284).flat(1.85, Math.min(x, s * 1.5), Math.max(x, s * 1.5), w[0], w[1]);
            b.color(15000284).box(x, 1.82, w[0], x - s * 0.06, 1.85, w[1]);
            if (st.near) {
                tint(b, CURT, 7232080).box(x - s * 0.02, 2.81, w[0] + 0.02, x - s * 0.08, 2.9, w[1] - 0.02);
            }
        }

        if (st.near) {
            for (double[] seg : cut(-5.5, 5.5, wins)) {
                double zc = (seg[0] + seg[1]) / 2.0;
                double hw = Math.min(0.11, (seg[1] - seg[0]) / 2.0 - 0.01);
                tint(b, CURT, 9054778).box(x - s * 0.02, 1.71, zc - hw, x - s * 0.11, 2.96, zc + hw);
                b.color(13214247).box(x - s * 0.02, 2.19, zc - hw - 0.005, x - s * 0.12, 2.23, zc + hw + 0.005);
            }
        }

        double rx = s * 0.98;
        tex(b, RACK).box(x - s * 0.02, 2.98, -5.4, rx, 3.01, 5.4);
        b.cylZ(rx, 3.04, -5.4, 5.4, 0.018, 6, 13225427);
        b.color(11580860);

        for (double[] seg : cut(-5.5, 5.5, wins)) {
            double zc = (seg[0] + seg[1]) / 2.0;
            b.box(x, 2.92, zc - 0.015, rx - s * 0.02, 3.08, zc + 0.015);
        }

        b.color(14342612).box(x - s * 0.002, 2.9, -5.4, x - s * 0.3, 2.95, 5.4);
        if (st.near) {
            for (double c : BAYS) {
                for (int f : new int[]{1, -1}) {
                    double zc = c - f * 0.55;
                    tex(b, READ);
                    decalDown(b, 2.898, Math.min(x - s * 0.06, x - s * 0.26), Math.max(x - s * 0.06, x - s * 0.26), zc - 0.08, zc + 0.08, READ);
                }

                decalDown(b, 2.898, Math.min(x - s * 0.06, x - s * 0.26), Math.max(x - s * 0.06, x - s * 0.26), c - 0.1, c + 0.1, VENT);
            }
        }
    }

    private static void partition(MetroGeo.Brush b, RailCarRenderer.State st, int e) {
        double z = e * 5.5;
        wallZs(tint(b, PANEL, 15328991), -e, z, 1.0, 3.22, -1.42, -0.48);
        wallZs(tint(b, PANEL, 15328991), -e, z, 1.0, 3.22, 0.48, 1.42);
        wallZs(tint(b, PANEL, 15328991), -e, z, 2.72, 3.22, -0.48, 0.48);
        b.color(15328991).quad(-1.42, 3.22, z, 1.42, 3.22, z, 0.75, 3.45, z, -0.75, 3.45, z);
        b.color(11120309);

        for (int s : new int[]{1, -1}) {
            b.box(s * 0.48, 1.0, z - 0.04, s * 0.52, 2.72, z + 0.04);
        }

        b.box(-0.52, 2.68, z - 0.04, 0.52, 2.72, z + 0.04);
        b.color(2763824).box(-0.82, 2.78, z - 0.07, 0.82, 3.16, z + 0.07);

        for (int f : new int[]{1, -1}) {
            double zf = z + f * 0.071;
            decalZ(b, f, -0.78, 0.78, 2.82, 3.12, zf, zf, LED);
        }

        if (st.near) {
            int f = -e;
            double zs = z + f * 0.004;
            decalZ(b, f, -1.36, -0.58, 1.95, 2.35, zs, zs, MAP);
            decalZ(b, f, 0.58, 1.36, 1.95, 2.35, zs, zs, AD);
            decalZ(b, f, 0.62, 0.78, 2.42, 2.58, zs, zs, NOSMOKE);
            decalZ(b, f, -0.78, -0.62, 2.42, 2.58, zs, zs, ACCESS);
        }
    }

    private static void vestibule(MetroGeo.Brush b, RailCarRenderer.State st, int e, double zEnd) {
        double c = e * 6.2;
        double zPart = e * 5.5;

        for (int s : new int[]{1, -1}) {
            double x = s * 1.42;

            for (double[] seg : cut(Math.min(zPart, zEnd), Math.max(zPart, zEnd), List.of(new double[]{c - 0.65, c + 0.65}))) {
                wallXs(tint(b, PANEL, 15328991), -s, x, 1.0, 3.22, seg[0], seg[1]);
            }

            wallXs(tint(b, PANEL, 15328991), -s, x, 3.15, 3.22, c - 0.65, c + 0.65);
            b.color(10396843);

            for (int k = 0; k < 2; k++) {
                double z = k == 0 ? c - 0.65 : c + 0.65;
                face(
                    b,
                    0.0,
                    0.0,
                    k == 0 ? 1.0 : -1.0,
                    new double[]{x, 1.0, z},
                    new double[]{s * 1.5, 1.0, z},
                    new double[]{s * 1.5, 3.15, z},
                    new double[]{x, 3.15, z}
                );
            }

            b.color(10396843).flatDown(3.15, Math.min(x, s * 1.5), Math.max(x, s * 1.5), c - 0.65, c + 0.65);
            doorInside(b, st, s, e);

            for (int k : new int[]{-1, 1}) {
                b.cylY(s * 1.3399999999999999, c + k * 0.72, 1.15, 2.75, 0.022, 8, 14268462);
                b.color(9080726).box(s * 1.42, 1.13, c + k * 0.72 - 0.02, s * 1.3399999999999999, 1.17, c + k * 0.72 + 0.02);
                b.color(9080726).box(s * 1.42, 2.73, c + k * 0.72 - 0.02, s * 1.3399999999999999, 2.77, c + k * 0.72 + 0.02);
            }

            if (st.near) {
                double zb = c + e * 0.8300000000000001;
                if (Math.abs(zb) < Math.abs(zEnd) - 0.1) {
                    decalX(b, -s, x - s * 0.003, zb - 0.07, zb + 0.07, 1.86, 2.0, BTN);
                }
            }

            int lamp = s < 0 && st.doors > 0.01 ? (st.closing ? (st.blink ? 16752672 : 3811856) : 3203168) : 3026996;
            int keep = b.light;
            if (s < 0 && st.doors > 0.01) {
                b.light(15728880);
            }

            b.color(lamp).box(x, 3.17, c - 0.25, x - s * 0.03, 3.21, c + 0.25);
            b.light(keep);
        }

        b.color(15328991).flatDown(3.45, -1.42, 1.42, Math.min(zPart, zEnd), Math.max(zPart, zEnd));
        if (st.near) {
            int f = e;
            double zs = zPart + f * 0.004;
            tex(b, VALID).box(-1.3, 1.88, zs, -1.06, 2.14, zs + f * 0.1);
            decalZ(b, f, -0.95, -0.65, 1.62, 1.84, zs, zs, SOS);
            tex(b, EXT).box(0.95, 1.08, zs, 1.15, 1.46, zs + f * 0.16);
            decalZ(b, f, 0.58, 1.36, 1.98, 2.38, zs, zs, MAP);
            decalZ(b, f, 0.7, 0.86, 2.48, 2.64, zs, zs, STOPK);
        }

        if (Math.abs(zEnd) > 7.01) {
            double z = zEnd;
            wallZs(tint(b, PANEL, 15328991), -e, z, 1.0, 3.22, -1.42, -0.5);
            wallZs(tint(b, PANEL, 15328991), -e, z, 1.0, 3.22, 0.5, 1.42);
            wallZs(b.color(15328991), -e, z, 2.85, 3.22, -0.5, 0.5);
            b.color(15328991).quad(-1.42, 3.22, z, 1.42, 3.22, z, 0.75, 3.45, z, -0.75, 3.45, z);
            double zd = z - e * 0.004;
            b.color(10133929);
            wallZs(b, -e, zd, 1.0, 1.75, -0.48, 0.48);
            wallZs(b, -e, zd, 2.55, 2.85, -0.48, 0.48);
            wallZs(b, -e, zd, 1.75, 2.55, -0.48, -0.3);
            wallZs(b, -e, zd, 1.75, 2.55, 0.3, 0.48);
            b.color(13225427).box(0.32, 1.55, zd - e * 0.05, 0.42, 1.6, zd);
            if (st.near) {
                decalZ(b, -e, -1.3, -1.1, 2.3, 2.5, zd, zd, NOSMOKE);
                tex(b, BIN).box(1.0, 1.0, zd - e * 0.22, 1.32, 1.45, zd);
            }
        }
    }

    private static void doorInside(MetroGeo.Brush b, RailCarRenderer.State st, int s, int e) {
        double c = e * 6.2;
        double open = s < 0 ? st.doors : 0.0;
        double slide = open * 0.61;
        double plug = Math.min(1.0, open * 5.0) * 0.05;
        double xi = s * (1.512 + plug - 0.05) - s * 0.002;
        b.color(12896462);

        for (int leaf : new int[]{-1, 1}) {
            double z0 = c + leaf * slide + (leaf < 0 ? -0.65 : 0.0);
            double z1 = z0 + 0.65;
            double edge = leaf < 0 ? z1 : z0;
            double far = leaf < 0 ? z0 : z1;
            double in = Math.signum(far - edge);
            wallXs(b, -s, xi, 1.0, 2.02, z0, z1);
            wallXs(b, -s, xi, 2.86, 3.15, z0, z1);
            wallXs(b, -s, xi, 2.02, 2.86, Math.min(far, far - in * 0.1), Math.max(far, far - in * 0.1));
            wallXs(b, -s, xi, 2.02, 2.86, Math.min(edge, edge + in * 0.1), Math.max(edge, edge + in * 0.1));
        }
    }

    private static void seat(MetroGeo.Brush b, RailCarRenderer.State st, double c, int s, int f) {
        double zc = c - f * 0.55;
        double zb = zc - f * 0.3;
        double zf = zc + f * 0.25;
        double xa = s * 0.53;
        double xw = s * 1.38;
        double xl = Math.min(xa, xw);
        double xh = Math.max(xa, xw);
        tex(b, UPH).box(xl, 1.3, zb + f * 0.04, xh, 1.5, zf - f * 0.04);
        b.cylX((xl + xh) / 2.0, 1.44, zf - f * 0.05, 0.06, (xh - xl) / 2.0, 8, 0.0, null, 2504814);
        b.color(7238523).box(xl + 0.02, 1.12, zb, xh - 0.02, 1.3, zf - f * 0.08);
        b.cylY(s * 0.64, zc, 1.0, 1.12, 0.035, 8, 13225427);
        b.color(13225427).box(s * 0.56, 1.0, zc - 0.12, s * 0.72, 1.02, zc + 0.12);
        double fb = zb + f * 0.04;
        double ft = zb - f * 0.015;
        double bb = zb - f * 0.045;
        double bt = bb;
        double y0 = 1.5;
        double y1 = 2.52;
        tex(b, UPH);
        hex(b, new double[][]{{xl, y0, fb}, {xh, y0, fb}, {xl, y1, ft}, {xh, y1, ft}, {xl, y0, bb}, {xh, y0, bb}, {xl, y1, bt}, {xh, y1, bt}});
        b.color(7238523);
        face(
            b,
            0.0,
            0.0,
            -f,
            new double[]{xl, y0, bb - f * 0.003},
            new double[]{xh, y0, bb - f * 0.003},
            new double[]{xh, y1, bt - f * 0.003},
            new double[]{xl, y1, bt - f * 0.003}
        );
        if (st.near) {
            double k = (2.36 - y0) / (y1 - y0);
            double zh = lerp(k, fb, ft);
            tex(b, UPH).box(xl + 0.12, 2.22, zh, xh - 0.12, 2.5, zh + f * 0.07);
            decalZ(b, f, xl + 0.16, xh - 0.16, 2.26, 2.48, zh + f * 0.072, zh + f * 0.072, COVER);

            for (double[] wx : new double[][]{{xl, xl + 0.1}, {xh - 0.1, xh}}) {
                tex(b, UPH).box(wx[0], 2.1, zh, wx[1], 2.52, zh + f * 0.1);
            }

            b.color(3816772).box(xa, 1.5, zb + f * 0.08, xa + s * 0.08, 1.7, zf - f * 0.06);
            b.color(4869717).box(xa - s * 0.005, 1.7, zb + f * 0.08, xa + s * 0.085, 1.73, zf - f * 0.06);
            b.color(3816772).box(s * 1.3, 1.55, zb + f * 0.08, s * 1.4, 1.68, zf - f * 0.06);
            b.color(13225427).box(xa + s * 0.03, y1, ft, xa + s * 0.15, y1 + 0.05, bt);
        }
    }

    private static void table(MetroGeo.Brush b, RailCarRenderer.State st, double c, int s) {
        double x = s * 1.42;
        tex(b, WOOD).box(x - s * 0.02, 1.76, c - 0.24, x - s * 0.5, 1.8, c + 0.24);
        b.color(13225427).box(x - s * 0.5, 1.755, c - 0.24, x - s * 0.52, 1.805, c + 0.24);
        b.color(3816770);
        rod(b, x - s * 0.02, 1.45, c, x - s * 0.32, 1.755, c, 0.02);
        if (st.near) {
            decalX(b, -s, x - s * 0.003, c - 0.08, c + 0.08, 1.56, 1.7, SOCKET);
        }
    }

    private static void lamps(MetroGeo.Brush b, RailCarRenderer.State st, int inside) {
        int c = st.lamps ? 16777204 : 13158594;
        double zMin = st.tail ? -7.0 : -7.95;
        double zMax = st.head ? 7.0 : 7.95;
        b.color(c).flatDown(3.446, -0.16, 0.16, -5.3, 5.3);

        for (int s : new int[]{1, -1}) {
            double xa = s * 1.4;
            double xb = s * 1.3199999999999998;
            double ya = 3.2218656716417913;
            double yb = 3.2493283582089556;
            b.color(st.lamps ? 16774364 : 13158594);
            face(b, -s, -1.0, 0.0, new double[]{xa, ya, -5.4}, new double[]{xa, ya, 5.4}, new double[]{xb, yb, 5.4}, new double[]{xb, yb, -5.4});
        }

        for (int e : new int[]{1, -1}) {
            double zv = e > 0 ? (5.5 + zMax) / 2.0 : (5.5 - zMin) / -2.0;
            b.color(c).flatDown(3.446, -0.22, 0.22, zv - 0.22, zv + 0.22);
        }

        if (st.emergency) {
            for (double z : new double[]{-5.0, 0.0, 5.0}) {
                b.color(16756800).light(15728880).box(-0.15, 3.39, z - 0.15, 0.15, 3.4400000000000004, z + 0.15);
            }

            b.light(inside);
        }
    }

    private void texts(RailCarRenderer.State st, PoseStack pose, SubmitNodeCollector collector) {
        Font font = this.getFont();
        int amber = st.emergency ? -40896 : -20440;
        if (!st.display.isEmpty()) {
            FormattedCharSequence seq = Component.literal(st.display).getVisualOrderText();
            int w = Math.max(1, font.width(seq));

            for (int e : new int[]{1, -1}) {
                for (int f : new int[]{1, -1}) {
                    pose.pushPose();
                    pose.translate(0.0, 2.97, e * 5.5 + f * 0.073);
                    pose.mulPose(Axis.YP.rotationDegrees(f > 0 ? 0.0F : 180.0F));
                    float scale = (float)Math.min(0.011111111111111112, 1.45 / w);
                    pose.scale(scale, -scale, scale);
                    collector.submitText(pose, -w / 2.0F, -4.0F, seq, false, DisplayMode.POLYGON_OFFSET, 15728880, amber, 0, 0);
                    pose.popPose();
                }
            }
        }

        FormattedCharSequence dest = Component.literal(st.dest).getVisualOrderText();
        int dw = Math.max(1, font.width(dest));

        for (int dir : new int[]{1, -1}) {
            if (cab(st, dir)) {
                pose.pushPose();
                pose.translate(0.0, 3.09, dir * 8.123);
                pose.mulPose(Axis.YP.rotationDegrees(dir > 0 ? 0.0F : 180.0F));
                float sc = (float)Math.min(0.014285714285714285, 1.3 / dw);
                pose.scale(sc, -sc, sc);
                collector.submitText(pose, -dw / 2.0F, -4.0F, dest, false, DisplayMode.POLYGON_OFFSET, 15728880, -20440, 0, 0);
                pose.popPose();
            } else {
                for (int s : new int[]{1, -1}) {
                    pose.pushPose();
                    pose.translate(s * 1.523, 2.42, dir * 7.3500000000000005);
                    pose.mulPose(Axis.YP.rotationDegrees(s > 0 ? 90.0F : -90.0F));
                    float sc = (float)Math.min(0.00909090909090909, 0.7 / dw);
                    pose.scale(sc, -sc, sc);
                    collector.submitText(pose, -dw / 2.0F, -4.0F, dest, false, DisplayMode.POLYGON_OFFSET, 15728880, -20440, 0, 0);
                    pose.popPose();
                }
            }
        }

        FormattedCharSequence num = Component.literal(String.valueOf(st.number)).getVisualOrderText();
        int nw = font.width(num);
        FormattedCharSequence route = Component.literal(st.route).getVisualOrderText();
        int rw = Math.max(1, font.width(route));

        for (int s : new int[]{1, -1}) {
            for (double zc : new double[]{-3.6, 3.6}) {
                pose.pushPose();
                pose.translate(s * 1.506, 1.64, zc);
                pose.mulPose(Axis.YP.rotationDegrees(s > 0 ? 90.0F : -90.0F));
                float sc = 0.014285714F;
                pose.scale(sc, -sc, sc);
                collector.submitText(pose, -nw / 2.0F, -4.0F, num, false, DisplayMode.POLYGON_OFFSET, 15728880, -13946824, 0, 0);
                pose.popPose();
            }

            pose.pushPose();
            pose.translate(s * 1.506, 3.115, 0.0);
            pose.mulPose(Axis.YP.rotationDegrees(s > 0 ? 90.0F : -90.0F));
            float sc = (float)Math.min(0.014285714285714285, 4.0 / rw);
            pose.scale(sc, -sc, sc);
            collector.submitText(pose, -rw / 2.0F, -4.0F, route, false, DisplayMode.POLYGON_OFFSET, 15728880, -3927505, 0, 0);
            pose.popPose();
        }
    }

    @Environment(EnvType.CLIENT)
    public static class State extends EntityRenderState {
        boolean ok;
        double ox;
        double oy;
        double oz;
        float yaw;
        float pitch;
        float doors;
        boolean closing;
        boolean blink;
        boolean head;
        boolean tail;
        boolean motor;
        boolean near;
        boolean lamps;
        boolean emergency;
        double wheel;
        String display = "";
        String dest = "";
        String route = "";
        int number;
    }
}

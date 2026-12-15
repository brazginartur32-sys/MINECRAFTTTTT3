package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.metro.MetroCarEntity;
import com.mavmavcat.domkredit.metro.MetroClock;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Locale;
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
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

@Environment(EnvType.CLIENT)
public class MetroCarRenderer extends EntityRenderer<MetroCarEntity, MetroCarRenderer.State> {
    private static final int FULL = 15728880;
    private static final int BODY = 2777782;
    private static final int BAND = 2304049;
    private static final int UPPER = 14212322;
    private static final int ROOF = 11449275;
    private static final int STRIPE = 15921906;
    private static final int RED = 13641768;
    private static final int RUBBER = 1118742;
    private static final int DOOR = 13489114;
    private static final int SKIRT = 4870233;
    private static final int UNDER = 3488064;
    private static final int BOGIE = 3816772;
    private static final int STEEL = 10791345;
    private static final int CHROME = 13225427;
    private static final int WALL_IN = 15591384;
    private static final int FRAME_IN = 5922662;
    private static final int LAMP = 16777206;
    private static final int POLE = 15778354;
    private static final int SEAT_ROLL = 1913976;
    private static final int KICK = 8291468;
    private static final int DOOR_IN = 12831184;
    private static final int GLASS = 10336464;
    private static final double L2 = 6.0;
    private static final double WO = 1.4;
    private static final double WI = 1.32;
    private static final double FLOOR_Y = 1.0;
    private static final double WIN0 = 1.85;
    private static final double WIN1 = 2.85;
    private static final double DOOR1 = 2.95;
    private static final double CEIL_Y = 3.3;
    private static final double CAB = 5.0;
    private static final int WALL = 0;
    private static final int WIN = 1;
    private static final int DOORWAY = 2;
    private static final double[][] SIDE = new double[][]{
        {-6.0, -5.6, 0.0},
        {-5.6, -3.85, 1.0},
        {-3.85, -3.65, 0.0},
        {-3.65, -2.35, 2.0},
        {-2.35, -2.15, 0.0},
        {-2.15, 2.15, 1.0},
        {2.15, 2.35, 0.0},
        {2.35, 3.65, 2.0},
        {3.65, 3.85, 0.0},
        {3.85, 5.6, 1.0},
        {5.6, 6.0, 0.0}
    };
    private static final double[][] CUSHIONS = new double[][]{{-2.07, -0.72}, {-0.68, 0.68}, {0.72, 2.07}, {3.95, 4.95}, {-4.95, -3.95}};

    public MetroCarRenderer(Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    public MetroCarRenderer.State createRenderState() {
        return new MetroCarRenderer.State();
    }

    protected int getBlockLightLevel(MetroCarEntity entity, BlockPos pos) {
        return Math.max(6, entity.level().getBrightness(LightLayer.BLOCK, pos.above(2)));
    }

    protected int getSkyLightLevel(MetroCarEntity entity, BlockPos pos) {
        return entity.level().getBrightness(LightLayer.SKY, pos.above(2));
    }

    protected boolean affectedByCulling(MetroCarEntity entity) {
        return false;
    }

    public void extractRenderState(MetroCarEntity car, MetroCarRenderer.State st, float partial) {
        super.extractRenderState(car, st, partial);
        MetroLine l = MetroClient.line;
        st.ok = l != null && car.track() >= 0 && car.track() < 2 && car.train() < l.tracks[car.track()].trains;
        if (st.ok) {
            double t = MetroClock.metroAt(partial, car.level().getGameTime());
            MetroLine.State s = l.state(car.track(), car.train(), t);
            double center = MetroLine.carCenter(s.head(), car.car());
            MetroLine.Pose p = l.poseAt(car.track(), center);
            st.ox = p.x() - st.x;
            st.oy = p.y() - st.y;
            st.oz = p.z() - st.z;
            st.yaw = p.yaw();
            st.pitch = p.pitch();
            st.doors = (float)s.doors();
            st.closing = s.station() >= 0 && s.until() < 5.0 && s.until() > 0.0;
            st.blink = (long)(t / 6.0) % 2L == 0L;
            st.head = car.car() == 0;
            st.tail = car.car() == 4;
            st.wheel = -center / 0.3;
            st.number = 2000 + car.track() * 100 + car.train() * 10 + car.car() + 1;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().position();
            st.near = cam.distanceToSqr(p.x(), p.y() + 2.0, p.z()) < 3136.0;
            int stn = s.station();
            if (stn >= 0 && s.doors() > 0.01) {
                st.display = st.closing ? "Осторожно, двери закрываются!" : "Станция «" + l.stations[stn].name + "»";
            } else if (stn >= 0) {
                st.display = "Следующая: «" + l.stations[l.nextStation(car.track(), stn)].name + "»";
            } else {
                int next = (int)l.between(car.track(), s.head())[1];
                if ((long)(t / 70.0) % 2L == 0L) {
                    st.display = "Следующая: «" + l.stations[next].name + "»";
                } else {
                    st.display = String.format(
                        Locale.ROOT, "Через %.0f с  ·  %d км/ч", Math.ceil(l.nextArrival(car.track(), next, t)), Math.round(s.speed() * 3.6)
                    );
                }
            }
        }
    }

    public void submit(MetroCarRenderer.State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (st.ok) {
            pose.pushPose();
            pose.translate(st.ox, st.oy, st.oz);
            pose.mulPose(Axis.YP.rotationDegrees(-st.yaw));
            pose.mulPose(Axis.XP.rotationDegrees(st.pitch));
            int sky = LightTexture.sky(st.lightCoords);
            int light = LightTexture.pack(Math.max(6, LightTexture.block(st.lightCoords)), sky);
            collector.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(MetroClient.TEX), (p, vc) -> {
                MetroGeo.Brush b = new MetroGeo.Brush();
                b.pose = p;
                b.vc = vc;
                exterior(b.light(light), st);
                interior(b.light(15728880), st);
            });
            collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(MetroClient.TEX), (p, vc) -> {
                MetroGeo.Brush b = new MetroGeo.Brush();
                b.pose = p;
                b.vc = vc;
                glass(b.light(light), st);
            });
            if (st.near) {
                this.texts(st, pose, collector);
            }

            pose.popPose();
            super.submit(st, pose, collector, camera);
        }
    }

    private static void exterior(MetroGeo.Brush b, MetroCarRenderer.State st) {
        for (int s : new int[]{1, -1}) {
            side(b, st, s);
        }

        roof(b, st);
        under(b, st);
        if (st.head) {
            cab(b, 1);
        } else {
            gangway(b, 1);
        }

        if (st.tail) {
            cab(b, -1);
        } else {
            gangway(b, -1);
        }
    }

    private static void side(MetroGeo.Brush b, MetroCarRenderer.State st, int s) {
        double x = s * 1.4;
        double xo = x + s * 0.004;

        for (double[] seg : SIDE) {
            double z0 = seg[0];
            double z1 = seg[1];
            int kind = (int)seg[2];
            if (kind == 2) {
                b.color(1118742).wallX(xo, 1.0, 2.95, z0, z0 + 0.05);
                b.color(1118742).wallX(xo, 1.0, 2.95, z1 - 0.05, z1);
                b.color(1118742).wallX(xo, 2.91, 2.95, z0, z1);
                b.color(11054515).box(s * 1.3, 0.98, z0, s * 1.43, 1.015, z1);
            } else {
                b.tint(0.0F, 64.0F, 64.0F, 80.0F, 2777782);
                b.tiledX(x, 1.05, 1.52, z0, z1, 4.0, 1.0, 0.0F, 64.0F, 64.0F, 80.0F);
                b.color(15921906).wallX(xo, 1.52, 1.58, z0, z1);
                b.color(13641768).wallX(xo, 1.58, 1.61, z0, z1);
                if (kind == 0) {
                    b.color(2304049).wallX(x, 1.61, 2.95, z0, z1);
                } else {
                    b.color(2304049).wallX(x, 1.61, 1.85, z0, z1);
                    b.color(2304049).wallX(x, 2.85, 2.95, z0, z1);
                    b.color(1118742).wallX(xo, 1.85, 1.9000000000000001, z0, z1);
                    b.color(1118742).wallX(xo, 2.8000000000000003, 2.85, z0, z1);
                    b.color(1118742).wallX(xo, 1.85, 2.85, z0, z0 + 0.05);
                    b.color(1118742).wallX(xo, 1.85, 2.85, z1 - 0.05, z1);
                    b.color(1118742).wallX(xo, 2.53, 2.57, z0, z1);
                    if (z1 - z0 > 3.0) {
                        double zc = (z0 + z1) / 2.0;
                        b.color(1118742).wallX(xo, 1.85, 2.85, zc - 0.025, zc + 0.025);
                    }

                    b.color(9080984).flat(1.85, s * 1.32, x, z0, z1);
                    b.color(9080984).flat(2.85, s * 1.32, x, z0, z1);
                }

                b.color(1985680).quad(s * 1.36, 0.95, z0, s * 1.36, 0.95, z1, x, 1.05, z1, x, 1.05, z0);
            }
        }

        b.tex(217.0F, 49.0F, 231.0F, 63.0F);
        b.wallX(x + s * 0.006, 1.18, 1.46, -0.14, 0.14);

        for (double zc : new double[]{-4.8, 4.8}) {
            b.tex(224.0F, 0.0F, 256.0F, 16.0F);
            b.wallX(x + s * 0.006, 1.22, 1.4, zc - 0.36, zc + 0.36);
        }

        double open = s < 0 ? st.doors * 0.62 : 0.0;

        for (double c : new double[]{-3.0, 3.0}) {
            leaf(b, s * 1.37, c - 0.65 - open, c - open, true);
            leaf(b, s * 1.37, c + open, c + 0.65 + open, false);
            int lamp = s < 0 && st.closing ? (st.blink ? 16722464 : 5246992) : (s < 0 && st.doors > 0.05 ? 4259680 : 2763824);
            int keep = b.light;
            if (lamp != 2763824) {
                b.light(15728880);
            }

            b.color(lamp).box(s * 1.4, 3.0, c - 0.08, s * 1.44, 3.07, c + 0.08);
            b.light(keep);
        }
    }

    private static void leaf(MetroGeo.Brush b, double x, double z0, double z1, boolean left) {
        double o = Math.signum(x);
        b.tint(0.0F, 64.0F, 64.0F, 80.0F, 13489114);
        b.tiledX(x, 1.0, 1.85, z0, z1, 4.0, 1.0, 0.0F, 64.0F, 64.0F, 80.0F);
        b.color(13489114).wallX(x, 2.7, 2.91, z0, z1);
        b.color(13489114).wallX(x, 1.85, 2.7, z0, z0 + 0.08);
        b.color(13489114).wallX(x, 1.85, 2.7, z1 - 0.08, z1);
        b.color(1118742).wallX(x + o * 0.002, 1.85, 2.7, z0 + 0.08, z0 + 0.1);
        b.color(1118742).wallX(x + o * 0.002, 1.85, 2.7, z1 - 0.1, z1 - 0.08);
        double seal = left ? z1 : z0;
        b.color(1118742).wallX(x + o * 0.003, 1.0, 2.91, seal - 0.025, seal + 0.025);
        b.color(9344156).wallX(x + o * 0.002, 1.0, 1.12, z0, z1);
    }

    private static void roof(MetroGeo.Brush b, MetroCarRenderer.State st) {
        double[][] prof = new double[][]{
            {1.4, 2.95},
            {1.385, 3.1},
            {1.33, 3.22},
            {1.22, 3.36},
            {1.02, 3.52},
            {0.7, 3.64},
            {0.3, 3.7},
            {0.0, 3.71},
            {-0.3, 3.7},
            {-0.7, 3.64},
            {-1.02, 3.52},
            {-1.22, 3.36},
            {-1.33, 3.22},
            {-1.385, 3.1},
            {-1.4, 2.95}
        };

        for (int i = 0; i < prof.length - 1; i++) {
            double[] p = prof[i];
            double[] q = prof[i + 1];
            int c = Math.max(p[1], q[1]) <= 3.22 ? 14212322 : 11449275;
            b.color(c).quad(p[0], p[1], -6.0, q[0], q[1], -6.0, q[0], q[1], 6.0, p[0], p[1], 6.0);

            for (double z : new double[]{-6.0, 6.0}) {
                b.color(c).quad(p[0], 2.95, z, p[0], p[1], z, q[0], q[1], z, q[0], 2.95, z);
            }
        }

        for (int s : new int[]{1, -1}) {
            b.color(9409692).box(s * 1.22, 3.34, -6.0, s * 1.27, 3.4, 6.0);
        }

        for (double x : new double[]{-0.45, 0.0, 0.45}) {
            b.color(10659759).box(x - 0.03, 3.68, -5.8, x + 0.03, 3.725, 5.8);
        }

        for (double c : new double[]{-2.7, 2.7}) {
            b.color(12764876).box(-0.64, 3.7, c - 1.05, 0.64, 3.94, c + 1.05);

            for (int s : new int[]{1, -1}) {
                b.tex(32.0F, 32.0F, 48.0F, 48.0F);
                b.tiledX(s * 0.645, 3.74, 3.9, c - 0.95, c + 0.95, 0.6, 0.16, 32.0F, 32.0F, 48.0F, 48.0F);
            }

            for (double f : new double[]{-0.48, 0.48}) {
                b.cylY(0.0, c + f, 3.94, 3.965, 0.3, 12, 3816770);
                b.cylY(0.0, c + f, 3.965, 3.975, 0.1, 8, 1974308);
                b.color(2764082).flat(3.966, -0.29, 0.29, c + f - 0.02, c + f + 0.02);
                b.color(2764082).flat(3.966, -0.02, 0.02, c + f - 0.29, c + f + 0.29);
            }
        }

        for (double z : new double[]{-5.25, -0.1, 5.25}) {
            for (double x : new double[]{-0.42, 0.42}) {
                b.color(10330794).box(x - 0.09, 3.68, z - 0.09, x + 0.09, 3.8, z + 0.09);
                b.color(8817555).box(x - 0.12, 3.8, z - 0.12, x + 0.12, 3.83, z + 0.12);
            }
        }

        if (st.head) {
            b.cylY(0.55, 4.6, 3.7, 4.15, 0.018, 6, 2763824);
            b.color(2763824).box(-0.18, 3.7, 5.55, 0.18, 3.8, 5.85);
        }
    }

    private static void under(MetroGeo.Brush b, MetroCarRenderer.State st) {
        b.color(3488064).flat(0.92, -1.3599999999999999, 1.3599999999999999, -6.0, 6.0);

        for (int s : new int[]{1, -1}) {
            double x = s * 1.33;
            b.color(4870233).wallX(x, 0.58, 0.95, -2.85, 2.85);

            for (double z = -2.7; z < 2.6; z += 1.1) {
                b.tex(32.0F, 32.0F, 48.0F, 48.0F);
                b.wallX(x + s * 0.004, 0.64, 0.88, z, z + 0.8);
            }

            b.color(4870233).wallX(x, 0.62, 0.95, 5.72, 5.98);
            b.color(4870233).wallX(x, 0.62, 0.95, -5.98, -5.72);
        }

        b.color(3488064).box(-1.15, 0.5, -2.6, 1.15, 0.92, -1.25);
        b.color(2830133).box(-1.0, 0.56, -1.0, 1.0, 0.92, 0.55);
        b.color(3488064).box(-1.15, 0.48, 0.85, 1.15, 0.92, 2.6);
        b.cylZ(0.62, 0.64, -2.5, 2.5, 0.15, 10, 3159098);
        b.cylZ(-0.62, 0.64, -2.5, 2.5, 0.15, 10, 3159098);

        for (double c : new double[]{-4.3, 4.3}) {
            bogie(b, st, c);
        }
    }

    private static void bogie(MetroGeo.Brush b, MetroCarRenderer.State st, double c) {
        float[] wheelFace = new float[]{48.0F, 32.0F, 64.0F, 48.0F};

        for (int s : new int[]{1, -1}) {
            b.color(3816772).box(s * 0.98, 0.4, c - 1.35, s * 1.1, 0.6, c + 1.35);

            for (double a : new double[]{-0.85, 0.85}) {
                b.color(5264475).box(s * 0.82, 0.48, c + a - 0.16, s * 0.98, 0.74, c + a + 0.16);
                b.cylY(s * 0.9, c + a, 0.74, 0.88, 0.07, 8, 9080726);
                b.cylX(s * 0.72, 0.62, c + a, 0.3, 0.06, 14, st.wheel, wheelFace, 10791345);
                b.cylX(s * 0.645, 0.62, c + a, 0.335, 0.015, 14, st.wheel, null, 7238522);
                double t0 = a > 0.0 ? c + a - 0.62 : c + a + 0.4;
                b.color(4869717).box(s * 0.48, 0.52, t0, s * 0.62, 0.74, t0 + 0.22);
            }

            b.cylY(s * 0.75, c, 0.62, 0.9, 0.16, 12, 2763566);
        }

        b.color(3816772).box(-1.0, 0.44, c - 0.18, 1.0, 0.58, c + 0.18);

        for (double a : new double[]{-0.85, 0.85}) {
            b.cylX(0.0, 0.62, c + a, 0.07, 0.66, 8, 0.0, null, 3816770);
        }

        b.color(15054894).box(-1.1, 0.36, c + 0.55, -1.4, 0.42, c + 0.75);
        b.color(1842464).box(-1.52, 0.34, c + 0.45, -1.34, 0.38, c + 0.85);
    }

    private static void gangway(MetroGeo.Brush b, int dir) {
        double z = dir * 6.0;
        b.tint(0.0F, 64.0F, 64.0F, 80.0F, 2777782).wallZ(z, 1.0, 1.52, -1.4, 1.4);
        b.color(2304049).wallZ(z, 1.52, 2.95, -1.4, -0.6);
        b.color(2304049).wallZ(z, 1.52, 2.95, 0.6, 1.4);
        b.color(2304049).wallZ(z, 2.9, 2.95, -0.6, 0.6);
        double z1 = z + dir * 0.36;
        double lo = Math.min(z, z1);
        double hi = Math.max(z, z1);
        b.tex(104.0F, 32.0F, 120.0F, 48.0F);
        b.tiledX(-0.78, 0.98, 3.05, lo, hi, 0.36, 0.5, 104.0F, 32.0F, 120.0F, 48.0F);
        b.tex(104.0F, 32.0F, 120.0F, 48.0F);
        b.tiledX(0.78, 0.98, 3.05, lo, hi, 0.36, 0.5, 104.0F, 32.0F, 120.0F, 48.0F);
        b.color(1974050).flat(3.05, -0.78, 0.78, lo, hi);
        b.color(1974050).flat(0.98, -0.78, 0.78, lo, hi);
        b.color(2500652).box(-0.12, 0.66, lo, 0.12, 0.84, hi);
        b.color(3816770).box(-0.2, 0.62, z1 - dir * 0.06, 0.2, 0.88, z1);
        b.color(1447446).box(0.3, 0.7, z, 0.36, 0.76, z1 - dir * 0.1);
        b.color(9050650).box(-0.36, 0.7, z, -0.3, 0.76, z1 - dir * 0.1);
    }

    private static void cab(MetroGeo.Brush b, int dir) {
        double z = dir * 6.0;
        double zf = dir * 6.1;
        b.tint(0.0F, 64.0F, 64.0F, 80.0F, 2777782).wallZ(zf, 0.95, 1.52, -1.3, 1.3);
        b.color(15921906).wallZ(zf + dir * 0.002, 1.52, 1.58, -1.3, 1.3);
        b.color(13641768).wallZ(zf + dir * 0.002, 1.58, 1.61, -1.3, 1.3);
        b.tint(0.0F, 64.0F, 64.0F, 80.0F, 2777782).wallZ(zf, 1.61, 1.95, -1.3, 1.3);

        for (int s : new int[]{1, -1}) {
            b.color(2382248).quad(s * 1.4, 0.95, z, s * 1.4, 1.95, z, s * 1.3, 1.95, zf, s * 1.3, 0.95, zf);
        }

        b.color(1985680).flat(1.95, -1.3, 1.3, Math.min(z, zf), Math.max(z, zf));
        b.tex(217.0F, 49.0F, 231.0F, 63.0F);
        b.wallZ(zf + dir * 0.004, 1.64, 1.92, -0.14, 0.14);
        int keep = b.light;

        for (int s : new int[]{1, -1}) {
            for (double hx : new double[]{0.98, 0.72}) {
                b.color(13225427).box(s * hx - 0.12, 1.22, zf, s * hx + 0.12, 1.43, zf + dir * 0.03);
                b.light(15728880);
                if (dir > 0) {
                    b.tex(96.0F, 32.0F, 104.0F, 40.0F);
                } else {
                    b.color(16720920);
                }

                b.wallZ(zf + dir * 0.034, 1.25, 1.4, s * hx - 0.09, s * hx + 0.09);
                b.light(keep);
            }

            b.light(15728880);
            b.color(dir > 0 ? 16774358 : 16724000).box(s * 1.12 - 0.05, 1.7, zf, s * 1.12 + 0.05, 1.78, zf + dir * 0.03);
            b.light(keep);
        }

        for (int i = 0; i < 3; i++) {
            double y = 1.0 + i * 0.045;
            b.color(3816770).box(-1.1, y, zf, 1.1, y + 0.025, zf + dir * 0.1);
        }

        b.color(3027254).quad(-1.2, 0.42, zf + dir * 0.3, 1.2, 0.42, zf + dir * 0.3, 1.2, 0.95, zf, -1.2, 0.95, zf);
        b.color(2500652).box(-0.14, 0.66, z, 0.14, 0.86, zf + dir * 0.45);
        b.color(3816770).box(-0.24, 0.6, zf + dir * 0.38, 0.24, 0.92, zf + dir * 0.48);
        double zt = dir * 5.88;

        for (int s : new int[]{1, -1}) {
            b.color(2777782).quad(s * 1.4, 1.95, z, s * 1.4, 2.95, z, s * 1.1, 2.95, zt, s * 1.1, 1.95, zf);
        }

        b.color(1118742).quad(-1.1, 1.95, zf, 1.1, 1.95, zf, 1.1, 2.0, zf - dir * 0.012, -1.1, 2.0, zf - dir * 0.012);
        b.color(1118742).quad(-1.1, 2.9000000000000004, zt + dir * 0.006, 1.1, 2.9000000000000004, zt + dir * 0.006, 1.1, 2.95, zt, -1.1, 2.95, zt);

        for (int s : new int[]{1, -1}) {
            b.color(1118742).quad(s * 1.1, 1.95, zf, s * 1.05, 1.95, zf, s * 1.05, 2.95, zt, s * 1.1, 2.95, zt);
            b.color(921104)
                .quad(
                    s * 0.45,
                    1.99,
                    zf + dir * 0.004,
                    s * 0.47,
                    1.99,
                    zf + dir * 0.004,
                    s * 0.1,
                    2.55,
                    dir * 5.98 + dir * 0.004,
                    s * 0.08,
                    2.55,
                    dir * 5.98 + dir * 0.004
                );
        }

        b.tex(128.0F, 48.0F, 192.0F, 64.0F);
        b.wallZ(zt + dir * 0.003, 2.95, 3.17, -0.78, 0.78);
        b.light(15728880);
        b.tex(40.0F, 0.0F, 56.0F, 16.0F);
        b.wallZ(zt + dir * 0.006, 2.98, 3.14, -0.74, -0.58);
        b.light(keep);
        b.color(14212322).wallZ(zt, 2.95, 3.17, -1.4, -0.78);
        b.color(14212322).wallZ(zt, 2.95, 3.17, 0.78, 1.4);
        b.light(10485920);
        double zc = dir * 5.55;
        b.color(2895669).box(-1.25, 1.0, zc - 0.25, 1.25, 1.8, zc + 0.25);
        b.tex(0.0F, 32.0F, 32.0F, 48.0F);
        b.quad(-1.2, 1.8, zc - dir * 0.25, 1.2, 1.8, zc - dir * 0.25, 1.2, 1.7, zc + dir * 0.25, -1.2, 1.7, zc + dir * 0.25);
        b.color(2042436).box(0.25, 1.38, dir * 5.05, 0.85, 1.5, dir * 5.35);
        b.color(2042436).box(0.25, 1.5, dir * 5.02, 0.85, 2.15, dir * 5.1);
        b.color(1382170).box(-0.35, 1.8, zc - 0.05, -0.28, 1.98, zc + 0.05);
        b.color(4869975).flat(1.002, -1.32, 1.32, Math.min(dir * 5.0, dir * 6.0), Math.max(dir * 5.0, dir * 6.0));
        b.color(3817030).flatDown(3.1999999999999997, -1.32, 1.32, Math.min(dir * 5.0, dir * 6.0), Math.max(dir * 5.0, dir * 6.0));
        b.light(keep);
    }

    private static void interior(MetroGeo.Brush b, MetroCarRenderer.State st) {
        double zMin = st.tail ? -5.0 : -5.95;
        double zMax = st.head ? 5.0 : 5.95;
        b.tex(96.0F, 0.0F, 128.0F, 32.0F).tiledY(1.002, -1.32, 1.32, zMin, zMax, 1.0, 96.0F, 0.0F, 128.0F, 32.0F);

        for (int s : new int[]{1, -1}) {
            for (double c : new double[]{-3.0, 3.0}) {
                b.color(11844031).flat(1.004, Math.min(s * 1.0, s * 1.32), Math.max(s * 1.0, s * 1.32), c - 0.65, c + 0.65);
            }
        }

        for (int s : new int[]{1, -1}) {
            double x = s * 1.32;
            double xf = x - s * 0.004;

            for (double[] seg : SIDE) {
                double z0 = Math.max(seg[0], zMin);
                double z1 = Math.min(seg[1], zMax);
                if (!(z1 <= z0)) {
                    int kind = (int)seg[2];
                    if (kind == 2) {
                        b.color(5922662).wallX(xf, 1.0, 2.95, z0, z0 + 0.04);
                        b.color(5922662).wallX(xf, 1.0, 2.95, z1 - 0.04, z1);
                    } else if (kind == 0) {
                        b.tint(64.0F, 48.0F, 96.0F, 64.0F, 15591384).tiledX(x, 1.0, 2.95, z0, z1, 1.0, 1.0, 64.0F, 48.0F, 96.0F, 64.0F);
                    } else {
                        b.tint(64.0F, 48.0F, 96.0F, 64.0F, 15591384).tiledX(x, 1.0, 1.85, z0, z1, 1.0, 1.0, 64.0F, 48.0F, 96.0F, 64.0F);
                        b.tint(64.0F, 48.0F, 96.0F, 64.0F, 15591384).tiledX(x, 2.85, 2.95, z0, z1, 1.0, 1.0, 64.0F, 48.0F, 96.0F, 64.0F);
                        b.color(5922662).wallX(xf, 1.85, 1.9000000000000001, z0, z1);
                        b.color(5922662).wallX(xf, 2.8000000000000003, 2.85, z0, z1);
                        b.color(5922662).wallX(xf, 1.85, 2.85, z0, z0 + 0.05);
                        b.color(5922662).wallX(xf, 1.85, 2.85, z1 - 0.05, z1);
                        b.color(5922662).wallX(xf, 2.53, 2.57, z0, z1);
                        if (z1 - z0 > 3.0) {
                            double zc = (z0 + z1) / 2.0;
                            b.color(5922662).wallX(xf, 1.85, 2.85, zc - 0.025, zc + 0.025);
                        }

                        b.color(14276042).box(s * 1.25, 1.83, z0, s * 1.32, 1.85, z1);
                    }
                }
            }

            cove(b, st, s, zMin, zMax);
            double open = s < 0 ? st.doors * 0.62 : 0.0;

            for (double c : new double[]{-3.0, 3.0}) {
                leafInside(b, st, s * 1.335, c - 0.65 - open, c - open, true);
                leafInside(b, st, s * 1.335, c + open, c + 0.65 + open, false);
                int lamp = s < 0 && st.closing ? (st.blink ? 16724000 : 6297624) : (s < 0 && st.doors > 0.05 ? 5308272 : 3816512);
                b.color(lamp).box(s * 1.24, 2.96, c - 0.06, s * 1.31, 3.01, c + 0.06);
                b.tex(128.0F, 48.0F, 192.0F, 64.0F);
                b.box(s * 1.18, 3.02, c - 0.56, s * 1.27, 3.16, c + 0.56);
            }

            seats(b, st, s, zMin, zMax);
        }

        b.tex(96.0F, 48.0F, 128.0F, 64.0F).tiledYDown(3.3, -0.86, 0.86, zMin, zMax, 1.6, 96.0F, 48.0F, 128.0F, 64.0F);

        for (double z : new double[]{-4.3, -1.3, 1.3, 4.3}) {
            if (z > zMin + 0.3 && z < zMax - 0.3) {
                b.tex(64.0F, 32.0F, 96.0F, 40.0F);
                b.flatDown(3.296, -0.42, 0.42, z - 0.12, z + 0.12);
            }
        }

        for (double z : new double[]{-3.0, 0.0, 3.0}) {
            b.tex(192.0F, 16.0F, 208.0F, 32.0F);
            b.flatDown(3.296, -0.13, 0.13, z - 0.13, z + 0.13);
        }

        poles(b, st, zMin, zMax);
        ends(b, st, zMin, zMax);
    }

    private static void cove(MetroGeo.Brush b, MetroCarRenderer.State st, int s, double zMin, double zMax) {
        double x0 = s * 1.32;
        double x1 = s * 1.18;
        double x2 = s * 0.86;
        int n = 0;

        for (double[] seg : SIDE) {
            double z0 = Math.max(seg[0], zMin);
            double z1 = Math.min(seg[1], zMax);
            if (!(z1 <= z0)) {
                b.tint(64.0F, 48.0F, 96.0F, 64.0F, 15591384).quad(x0, 2.95, z0, x0, 2.95, z1, x1, 3.17, z1, x1, 3.17, z0);
                if ((int)seg[2] == 1 && st.near) {
                    double pad = Math.min(0.15, (z1 - z0) * 0.08);
                    int kind = n++ % 3;
                    if (kind == 0) {
                        b.tex(128.0F, 0.0F, 192.0F, 16.0F);
                    } else if (kind == 1) {
                        b.tex(128.0F, 16.0F, 192.0F, 32.0F);
                    } else {
                        b.tex(128.0F, 32.0F, 192.0F, 40.0F);
                    }

                    double sx = s * 0.012;
                    b.quad(x0 - sx, 2.98, z0 + pad, x0 - sx, 2.98, z1 - pad, x1 - sx, 3.15, z1 - pad, x1 - sx, 3.15, z0 + pad);
                }
            }
        }

        b.color(16777206).quad(x1, 3.17, zMin, x1, 3.17, zMax, x2, 3.3, zMax, x2, 3.3, zMin);
        b.color(14211284).quad(x1, 3.165, zMin, x1, 3.165, zMax, x1 + s * 0.01, 3.13, zMax, x1 + s * 0.01, 3.13, zMin);
    }

    private static void leafInside(MetroGeo.Brush b, MetroCarRenderer.State st, double x, double z0, double z1, boolean left) {
        double o = Math.signum(x);
        b.color(12831184).wallX(x, 1.0, 1.85, z0, z1);
        b.color(12831184).wallX(x, 2.7, 2.95, z0, z1);
        b.color(12831184).wallX(x, 1.85, 2.7, z0, z0 + 0.08);
        b.color(12831184).wallX(x, 1.85, 2.7, z1 - 0.08, z1);
        double seal = left ? z1 : z0;
        b.color(1118742).wallX(x - o * 0.002, 1.0, 2.95, seal - 0.02, seal + 0.02);
        if (st.near) {
            b.tex(192.0F, 0.0F, 224.0F, 16.0F);
            b.wallX(x - o * 0.003, 1.95, 2.1, (z0 + z1) / 2.0 - 0.15, (z0 + z1) / 2.0 + 0.15);
        }
    }

    private static void seats(MetroGeo.Brush b, MetroCarRenderer.State st, int s, double zMin, double zMax) {
        for (double[] cu : CUSHIONS) {
            double a0 = cu[0];
            double a1 = cu[1];
            if (!(a0 < zMin + 0.02) && !(a1 > zMax - 0.02)) {
                b.tex(64.0F, 0.0F, 96.0F, 32.0F);
                b.box(s * 0.9, 1.36, a0 + 0.02, s * 1.3, 1.5, a1 - 0.02);
                b.tex(64.0F, 0.0F, 96.0F, 32.0F);
                b.box(s * 1.2, 1.5, a0 + 0.03, s * 1.3, 2.06, a1 - 0.03);
                b.color(1913976).box(s * 1.17, 2.04, a0 + 0.03, s * 1.3, 2.13, a1 - 0.03);
                b.color(8291468).wallX(s * 0.92, 1.0, 1.36, a0, a1);
                if (st.near) {
                    b.tex(32.0F, 32.0F, 48.0F, 48.0F);
                    b.wallX(s * 0.915, 1.06, 1.26, a0 + 0.15, a1 - 0.15);
                    b.color(13225427).box(s * 0.92, 1.62, a1 - 0.02, s * 1.26, 1.66, a1 + 0.02);
                    b.cylY(s * 0.94, a1, 1.36, 1.64, 0.018, 6, 13225427);
                }
            }
        }

        for (double z : new double[]{-3.88, -2.12, 2.12, 3.88}) {
            if (z > zMin && z < zMax) {
                b.cylY(s * 0.95, z, 1.0, 2.95, 0.024, 8, 13225427);
                b.color(13225427).box(s * 0.95, 2.43, z - 0.012, s * 1.32, 2.46, z + 0.012);
                b.color(13225427).box(s * 0.95, 1.4, z - 0.012, s * 1.32, 1.43, z + 0.012);
            }
        }
    }

    private static void poles(MetroGeo.Brush b, MetroCarRenderer.State st, double zMin, double zMax) {
        for (double c : new double[]{-3.0, 3.0}) {
            b.cylY(0.0, c, 1.0, 3.3, 0.026, 10, 15778354);
            b.color(9071120).box(-0.05, 1.0, c - 0.05, 0.05, 1.04, c + 0.05);
        }

        for (int s : new int[]{1, -1}) {
            double x = s * 0.52;
            b.color(13225427).box(x - 0.018, 2.93, zMin + 0.3, x + 0.018, 2.966, zMax - 0.3);

            for (double z = zMin + 0.6; z < zMax - 0.3; z += 2.4) {
                b.color(13225427).box(x - 0.012, 2.966, z - 0.012, x + 0.012, 3.3, z + 0.012);
            }

            if (st.near) {
                for (double z = zMin + 0.55; z < zMax - 0.4; z += 0.48) {
                    if (!(Math.abs(Math.abs(z) - 3.0) < 0.35)) {
                        b.color(2763824).box(x - 0.008, 2.82, z - 0.012, x + 0.008, 2.93, z + 0.012);
                        b.color(3948357).box(x - 0.008, 2.76, z - 0.035, x + 0.008, 2.82, z - 0.025);
                        b.color(3948357).box(x - 0.008, 2.76, z + 0.025, x + 0.008, 2.82, z + 0.035);
                        b.color(3948357).box(x - 0.008, 2.755, z - 0.035, x + 0.008, 2.765, z + 0.035);
                    }
                }
            }
        }
    }

    private static void ends(MetroGeo.Brush b, MetroCarRenderer.State st, double zMin, double zMax) {
        for (int dir : new int[]{1, -1}) {
            boolean cab = dir > 0 ? st.head : st.tail;
            double z = dir > 0 ? zMax : zMin;
            b.tint(64.0F, 48.0F, 96.0F, 64.0F, 15591384).wallZ(z, 1.0, 3.3, -1.32, -0.55);
            b.tint(64.0F, 48.0F, 96.0F, 64.0F, 15591384).wallZ(z, 1.0, 3.3, 0.55, 1.32);
            b.tint(64.0F, 48.0F, 96.0F, 64.0F, 15591384).wallZ(z, 2.88, 3.3, -0.55, 0.55);
            int dc = cab ? 7238780 : 10133929;
            b.color(dc).wallZ(z - dir * 0.004, 1.0, 1.85, -0.5, 0.5);
            b.color(dc).wallZ(z - dir * 0.004, 2.62, 2.88, -0.5, 0.5);
            b.color(dc).wallZ(z - dir * 0.004, 1.85, 2.62, -0.5, -0.36);
            b.color(dc).wallZ(z - dir * 0.004, 1.85, 2.62, 0.36, 0.5);
            b.color(13225427).box(0.3, 1.55, z - dir * 0.05, 0.42, 1.6, z - dir * 0.004);
            if (st.near) {
                b.tex(192.0F, 48.0F, 208.0F, 64.0F);
                b.box(0.82, 1.12, z - dir * 0.16, 0.98, 1.5, z - dir * 0.006);
                b.tex(208.0F, 16.0F, 224.0F, 32.0F);
                b.wallZ(z - dir * 0.006, 1.72, 1.92, -1.0, -0.8);
                b.tex(224.0F, 0.0F, 256.0F, 16.0F);
                b.wallZ(z - dir * 0.006, 2.93, 3.1, -0.25, 0.25);
            }
        }
    }

    private static void glass(MetroGeo.Brush b, MetroCarRenderer.State st) {
        for (int dir : new int[]{1, -1}) {
            boolean cab = dir > 0 ? st.head : st.tail;
            if (cab) {
                double zf = dir * 6.1;
                double zt = dir * 5.88;
                b.color(1581616)
                    .alpha(120)
                    .quad(
                        -1.05,
                        2.0,
                        zf - dir * 0.012,
                        1.05,
                        2.0,
                        zf - dir * 0.012,
                        1.05,
                        2.9000000000000004,
                        zt + dir * 0.006,
                        -1.05,
                        2.9000000000000004,
                        zt + dir * 0.006
                    );
            }
        }
    }

    private void texts(MetroCarRenderer.State st, PoseStack pose, SubmitNodeCollector collector) {
        Font font = this.getFont();
        FormattedCharSequence seq = Component.literal(st.display).getVisualOrderText();
        int w = Math.max(1, font.width(seq));

        for (int s : new int[]{1, -1}) {
            for (double c : new double[]{-3.0, 3.0}) {
                pose.pushPose();
                pose.translate(s * 1.177, 3.09, c);
                pose.mulPose(Axis.YP.rotationDegrees(s > 0 ? -90.0F : 90.0F));
                float scale = (float)Math.min(0.00909090909090909, 1.0 / w);
                pose.scale(scale, -scale, scale);
                collector.submitText(pose, -w / 2.0F, -4.0F, seq, false, DisplayMode.POLYGON_OFFSET, 15728880, -20440, 0, 0);
                pose.popPose();
            }
        }

        FormattedCharSequence num = Component.literal(String.valueOf(st.number)).getVisualOrderText();
        int nw = font.width(num);

        for (int s : new int[]{1, -1}) {
            for (double zc : new double[]{-4.8, 4.8}) {
                pose.pushPose();
                pose.translate(s * 1.408, 1.7, zc);
                pose.mulPose(Axis.YP.rotationDegrees(s > 0 ? 90.0F : -90.0F));
                float sc = 0.014285714F;
                pose.scale(sc, -sc, sc);
                collector.submitText(pose, -nw / 2.0F, -4.0F, num, false, DisplayMode.POLYGON_OFFSET, 15728880, -1512206, 0, 0);
                pose.popPose();
            }
        }

        FormattedCharSequence route = Component.literal("КОЛЬЦЕВАЯ").getVisualOrderText();
        int rw = font.width(route);

        for (int dir : new int[]{1, -1}) {
            if (dir > 0 ? st.head : st.tail) {
                pose.pushPose();
                pose.translate(0.08, 3.06, dir * 5.88 + dir * 0.008);
                pose.mulPose(Axis.YP.rotationDegrees(dir > 0 ? 0.0F : 180.0F));
                float sc = (float)Math.min(0.010526315789473684, 1.2 / rw);
                pose.scale(sc, -sc, sc);
                collector.submitText(pose, -rw / 2.0F, -4.0F, route, false, DisplayMode.POLYGON_OFFSET, 15728880, -20440, 0, 0);
                pose.popPose();
            }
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
        boolean near;
        double wheel;
        String display = "";
        int number;
    }
}

package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.mobile.MobileConfig;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Прожекторы колонии: конус света от лампы и пятно там, куда он упал. Где светит — решает сервер, здесь только плавно рисуем. */
@Environment(EnvType.CLIENT)
final class Searchlight {
    private static final int SIDES = MobileConfig.get().perfActive() ? 8 : 12;
    private static final int PARTS = MobileConfig.get().perfActive() ? 3 : 5;
    private static final double WIDE = 2.3;
    private static final List<Beam> BEAMS = new ArrayList<>();
    private static int age = 1000;

    private static final class Beam {
        Vec3 from;
        Vec3 to;
        Vec3 was;
        Vec3 now;
        Direction side;
        boolean hot;
        float glow;
    }

    private Searchlight() {
    }

    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Searchlight::tick);
        WorldRenderEvents.BEFORE_ENTITIES.register(Searchlight::render);
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(BEAMS::clear));
    }

    static int debugCount() {
        return BEAMS.size();
    }

    static void accept(String text) {
        String[] all = text.split("\\|");
        while (BEAMS.size() > all.length) {
            BEAMS.remove(BEAMS.size() - 1);
        }

        for (int i = 0; i < all.length; i++) {
            String[] v = all[i].split(",");
            if (v.length < 8) {
                return;
            }

            Beam b = i < BEAMS.size() ? BEAMS.get(i) : new Beam();
            b.from = new Vec3(Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2]));
            b.to = new Vec3(Double.parseDouble(v[3]), Double.parseDouble(v[4]), Double.parseDouble(v[5]));
            int side = Integer.parseInt(v[6]);
            b.side = side > 5 ? null : Direction.from3DDataValue(side);
            b.hot = v[7].equals("1");
            if (b.now == null || b.now.distanceTo(b.to) > 24.0) {
                b.now = b.was = b.to;
            }

            if (i >= BEAMS.size()) {
                BEAMS.add(b);
            }
        }

        age = 0;
    }

    private static void tick(Minecraft mc) {
        if (BEAMS.isEmpty() || mc.isPaused()) {
            return;
        }

        if (mc.level == null || ++age > 30) {
            BEAMS.clear();
            return;
        }

        for (Beam b : BEAMS) {
            b.was = b.now;
            b.now = b.now.lerp(b.to, 0.42);
            b.glow += ((b.hot ? 1.0F : 0.0F) - b.glow) * 0.2F;
        }
    }

    private static void render(WorldRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (BEAMS.isEmpty() || mc.level == null) {
            return;
        }

        float part = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 cam = ctx.worldState().cameraRenderState.pos;
        List<Beam> all = new ArrayList<>(BEAMS);
        ctx.commandQueue().submitCustomGeometry(ctx.matrices(), RenderTypes.entityTranslucent(MetroClient.TEX), (pose, vc) -> {
            MetroGeo.Brush b = new MetroGeo.Brush();
            b.pose = pose;
            b.vc = vc;
            b.light(LightTexture.FULL_BRIGHT);
            for (Beam q : all) {
                Vec3 to = q.was.lerp(q.now, part);
                if (q.from.distanceTo(cam) < 150.0) {
                    spot(b, q, to.subtract(cam));
                    cone(b, q, q.from.subtract(cam), to.subtract(cam));
                }
            }
        });
    }

    private static void cone(MetroGeo.Brush b, Beam q, Vec3 from, Vec3 to) {
        Vec3 dir = to.subtract(from);
        double len = dir.length();
        if (len < 1.0) {
            return;
        }

        dir = dir.scale(1.0 / len);
        Vec3 r = dir.cross(new Vec3(0.0, 1.0, 0.0));
        r = r.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : r.normalize();
        Vec3 n = r.cross(dir).normalize();
        // камера внутри конуса — почти не видно, иначе всё белое
        double in = from.scale(-1.0).dot(dir);
        double off = from.add(dir.scale(in)).length();
        boolean inside = in > 0.0 && in < len + 1.0 && off < 0.3 + (WIDE - 0.3) * in / len + 0.5;
        for (int i = 0; i < PARTS; i++) {
            double k0 = (double)i / PARTS;
            double k1 = (i + 1.0) / PARTS;
            double w0 = 0.25 + (WIDE - 0.35) * k0;
            double w1 = 0.25 + (WIDE - 0.35) * k1;
            Vec3 a = from.add(dir.scale(len * k0));
            Vec3 c = from.add(dir.scale(len * k1));
            int alpha = (int)((26.0 - 19.0 * k0) * (1.0 + q.glow * 0.7) * (inside ? 0.45 : 1.0));
            b.color(0xFFF4D6).alpha(Math.max(3, alpha));
            for (int s = 0; s < SIDES; s++) {
                double p0 = Math.PI * 2.0 * s / SIDES;
                double p1 = Math.PI * 2.0 * (s + 1) / SIDES;
                Vec3 u0 = r.scale(Math.cos(p0)).add(n.scale(Math.sin(p0)));
                Vec3 u1 = r.scale(Math.cos(p1)).add(n.scale(Math.sin(p1)));
                b.quad(a.x + u0.x * w0, a.y + u0.y * w0, a.z + u0.z * w0, a.x + u1.x * w0, a.y + u1.y * w0, a.z + u1.z * w0, c.x + u1.x * w1, c.y + u1.y * w1, c.z + u1.z * w1, c.x + u0.x * w1, c.y + u0.y * w1, c.z + u0.z * w1);
            }
        }
    }

    /** Пятно на том, во что упёрся луч: земля, стена или крыша. */
    private static void spot(MetroGeo.Brush b, Beam q, Vec3 at) {
        if (q.side == null) {
            return;
        }

        Vec3 up = new Vec3(q.side.getStepX(), q.side.getStepY(), q.side.getStepZ());
        Vec3 r = Math.abs(up.y) > 0.5 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 n = up.cross(r);
        double[] ring = {0.0, WIDE * 0.55, WIDE * 0.85, WIDE};
        int[] alpha = {96, 62, 26};
        int sides = SIDES + 4;
        for (int i = 0; i < 3; i++) {
            Vec3 c = at.add(up.scale(0.035 + i * 0.004));
            b.color(0xFFF1C4).alpha((int)(alpha[i] * (1.0 + q.glow * 0.5)));
            for (int s = 0; s < sides; s++) {
                double p0 = Math.PI * 2.0 * s / sides;
                double p1 = Math.PI * 2.0 * (s + 1) / sides;
                Vec3 u0 = r.scale(Math.cos(p0)).add(n.scale(Math.sin(p0)));
                Vec3 u1 = r.scale(Math.cos(p1)).add(n.scale(Math.sin(p1)));
                double w0 = ring[i];
                double w1 = ring[i + 1];
                b.quad(c.x + u0.x * w0, c.y + u0.y * w0, c.z + u0.z * w0, c.x + u0.x * w1, c.y + u0.y * w1, c.z + u0.z * w1, c.x + u1.x * w1, c.y + u1.y * w1, c.z + u1.z * w1, c.x + u1.x * w0, c.y + u1.y * w0, c.z + u1.z * w0);
            }
        }
    }
}

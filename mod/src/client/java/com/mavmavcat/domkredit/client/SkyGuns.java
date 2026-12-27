package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.mobile.MobileConfig;
import com.mavmavcat.domkredit.war.Flight;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

/**
 * Зенитные расчёты: спарки, пулемёты на пикапах и пушки. Стоят в каждом квартале на своих местах (место считается от координат, поэтому
 * у всех игроков одинаковое), ведут ближайшую цель, бьют очередями с упреждением, а ночью светят прожекторами. На исход не влияют: сбили
 * или нет — решает сервер.
 */
@Environment(EnvType.CLIENT)
final class SkyGuns {
    private static final boolean MOBILE = MobileConfig.get().perfActive();
    private static final int CELL = 112;
    private static final int MOST = MOBILE ? 90 : 180;
    private static final Map<Long, Gun> GUNS = new HashMap<>();
    private static final List<Shell> SHELLS = new ArrayList<>();
    private static final RandomSource RNG = RandomSource.create();

    private static final class Gun {
        double x;
        double y;
        double z;
        /** 0 — спарка, 1 — пулемёт на пикапе, 2 — пушка. */
        int type;
        int seed;
        boolean placed;
        Flight target;
        double range;
        Vec3 aim = new Vec3(0.3, 0.9, 0.3).normalize();
        int fired = 100;
        int unseen;

        Vec3 at() {
            return new Vec3(this.x, this.y, this.z);
        }
    }

    private static final class Shell {
        Vec3 at;
        Vec3 dir;
        double speed;
        int age;
        int life;
        int rgb;
        boolean pops;
    }

    private SkyGuns() {
    }

    static void reset() {
        GUNS.clear();
        SHELLS.clear();
    }

    static boolean idle() {
        return GUNS.isEmpty() && SHELLS.isEmpty();
    }

    static int debugShells() {
        return SHELLS.size();
    }

    private static boolean night(ClientLevel level) {
        long day = Math.floorMod(level.getDayTime(), 24000L);
        return day > 12800L && day < 23000L;
    }

    // ------------------------------------------------------------------ расчёты

    private static Gun gun(ClientLevel level, int cx, int cz, int i) {
        long key = ((long)cx << 34) ^ ((long)(cz & 0xFFFFFFFL) << 4) ^ i;
        Gun g = GUNS.get(key);
        if (g == null) {
            g = new Gun();
            g.seed = (int)(key * 0x9E3779B97F4A7C15L >>> 40);
            g.type = Math.floorMod(g.seed + i, 3);
            g.y = Double.NaN;
            GUNS.put(key, g);
        }

        if (!g.placed) {
            RandomSource r = RandomSource.create(g.seed);
            for (int k = 0; k < 8 && !g.placed; k++) {
                double a = r.nextDouble() * Math.PI * 2.0;
                double q = 22.0 + r.nextDouble() * 30.0;
                int x = (int)Math.floor((cx + 0.5) * CELL + Math.cos(a) * q);
                int z = (int)Math.floor((cz + 0.5) * CELL + Math.sin(a) * q);
                g.x = x + 0.5;
                g.z = z + 0.5;
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    break;
                }

                int top = level.getHeight(Types.MOTION_BLOCKING, x, z);
                g.y = top;
                // не на воде и не на краю крыши
                g.placed = level.getFluidState(new BlockPos(x, top - 1, z)).isEmpty() && Math.abs(level.getHeight(Types.MOTION_BLOCKING, x + 2, z) - top) < 2 && Math.abs(level.getHeight(Types.MOTION_BLOCKING, x - 2, z) - top) < 2
                    && Math.abs(level.getHeight(Types.MOTION_BLOCKING, x, z + 2) - top) < 2 && Math.abs(level.getHeight(Types.MOTION_BLOCKING, x, z - 2) - top) < 2;
            }
        }

        return g;
    }

    static void tick(Minecraft mc, ClientLevel level, double t, Vec3 me) {
        for (Gun g : GUNS.values()) {
            g.target = null;
            g.range = 210.0;
            g.fired++;
            g.unseen++;
        }

        for (Flight f : SkyClient.flights()) {
            if (!f.kind.raid() || f.kind.steep() || !f.flying(t)) {
                continue;
            }

            Vec3 p = f.at(t);
            int cx = Math.floorDiv((int)Math.floor(f.x1), CELL);
            int cz = Math.floorDiv((int)Math.floor(f.z1), CELL);
            if (Math.hypot((cx + 0.5) * CELL - me.x, (cz + 0.5) * CELL - me.z) > 330.0) {
                continue;
            }

            for (int i = 0; i < 3; i++) {
                Gun g = gun(level, cx, cz, i);
                if (Double.isNaN(g.y)) {
                    g.y = f.y1 + 1.0;
                }

                g.unseen = 0;
                double d = p.distanceTo(g.at());
                if (d < g.range && d > 12.0) {
                    g.range = d;
                    g.target = f;
                }
            }
        }

        boolean alert = SkyClient.alert();
        GUNS.values().removeIf(g -> g.unseen > (alert ? 4000 : 160));
        for (Gun g : GUNS.values()) {
            if (g.target != null) {
                fire(level, g, t, me);
            }
        }

        SHELLS.removeIf(s -> {
            s.at = s.at.add(s.dir.scale(s.speed));
            if (++s.age < s.life) {
                return false;
            }

            if (s.pops) {
                double d = s.at.distanceTo(me);
                for (int i = 0; i < (MOBILE ? 4 : 8); i++) {
                    level.addParticle(i == 0 ? ParticleTypes.EXPLOSION : ParticleTypes.LARGE_SMOKE, true, true, s.at.x + RNG.nextGaussian() * 0.8, s.at.y + RNG.nextGaussian() * 0.8, s.at.z + RNG.nextGaussian() * 0.8, 0.0, 0.0, 0.0);
                }

                if (d < 260.0) {
                    SkyClient.hear(SkyClient.gunSound(2), s.at, t, me, 280.0, 0.5F, 1.15F + RNG.nextFloat() * 0.3F);
                }
            }

            return true;
        });
    }

    private static void fire(ClientLevel level, Gun g, double t, Vec3 me) {
        Vec3 muzzle = g.at().add(0.0, 1.5, 0.0);
        double speed = g.type == 1 ? 8.5 : 7.5;
        Vec3 now = g.target.at(t);
        double fly = now.distanceTo(muzzle) / speed;
        Vec3 lead = g.target.at(Math.min(g.target.t1, t + fly));
        Vec3 want = lead.subtract(muzzle).normalize();
        // стволы доворачивают, а не прыгают
        g.aim = g.aim.scale(0.72).add(want.scale(0.28)).normalize();
        long beat = Math.floorMod(level.getGameTime() + g.seed, g.type == 0 ? 48L : g.type == 1 ? 37L : 27L);
        boolean shot = switch (g.type) {
            case 0 -> beat < 28L && beat % 2L == 0L;
            case 1 -> beat < 23L;
            default -> beat == 0L;
        };
        if (beat == 0L) {
            SkyClient.hear(SkyClient.gunSound(g.type), g.at(), t, me, g.type == 1 ? 170.0 : 240.0, g.type == 1 ? 0.6F : g.type == 0 ? 0.65F : 0.9F, g.type == 2 ? 0.68F : 0.93F + RNG.nextFloat() * 0.12F);
        }

        if (!shot) {
            return;
        }

        g.fired = 0;
        if (SHELLS.size() < MOST) {
            double miss = g.type == 2 ? 7.0 : 4.5;
            Shell s = new Shell();
            s.dir = lead.add(RNG.nextGaussian() * miss, RNG.nextGaussian() * miss * 0.7, RNG.nextGaussian() * miss).subtract(muzzle).normalize();
            s.at = muzzle.add(s.dir.scale(1.8));
            s.speed = speed;
            s.life = g.type == 2 ? Math.max(4, (int)Math.round(fly) + RNG.nextInt(3) - 1) : 34;
            s.rgb = g.type == 0 ? 0xFF5533 : g.type == 1 ? 0xFFC94A : 0xFFF0B8;
            s.pops = g.type == 2;
            SHELLS.add(s);
        }
    }

    // ------------------------------------------------------------------ картинка

    private static void box(MetroGeo.Brush b, Vec3 c, Vec3 f, Vec3 r, Vec3 u, double lf, double lr, double lu, int rgb) {
        Vec3 a = f.scale(lf);
        Vec3 d = r.scale(lr);
        Vec3 e = u.scale(lu);
        face(b, c.add(e), a, d, SkyShapes.shade(rgb, 1.0));
        face(b, c.subtract(e), a, d, SkyShapes.shade(rgb, 0.5));
        face(b, c.add(a), d, e, SkyShapes.shade(rgb, 0.8));
        face(b, c.subtract(a), d, e, SkyShapes.shade(rgb, 0.8));
        face(b, c.add(d), a, e, SkyShapes.shade(rgb, 0.66));
        face(b, c.subtract(d), a, e, SkyShapes.shade(rgb, 0.66));
    }

    private static void face(MetroGeo.Brush b, Vec3 c, Vec3 p, Vec3 q, int rgb) {
        b.color(rgb);
        b.quad(
            c.x - p.x - q.x, c.y - p.y - q.y, c.z - p.z - q.z, c.x + p.x - q.x, c.y + p.y - q.y, c.z + p.z - q.z, c.x + p.x + q.x, c.y + p.y + q.y, c.z + p.z + q.z, c.x - p.x + q.x,
            c.y - p.y + q.y, c.z - p.z + q.z
        );
    }

    /** Установки и трассеры. */
    static void solid(MetroGeo.Brush b, Minecraft mc, Vec3 cam, double far, float partial) {
        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        for (Gun g : GUNS.values()) {
            Vec3 c = g.at().subtract(cam);
            if (!g.placed || c.length() > Math.min(far, 150.0)) {
                continue;
            }

            BlockPos pos = BlockPos.containing(g.x, g.y + 1.0, g.z);
            int light = LightTexture.pack(mc.level.getBrightness(LightLayer.BLOCK, pos), mc.level.getBrightness(LightLayer.SKY, pos));
            b.light(light);
            Vec3 flat = new Vec3(g.aim.x, 0.0, g.aim.z);
            flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : flat.normalize();
            Vec3 side = new Vec3(-flat.z, 0.0, flat.x);
            Vec3 over = side.cross(g.aim).normalize();
            double kick = g.fired < 3 ? -0.14 : 0.0;
            int olive = 0x5C6440;
            if (g.type == 1) {
                // пикап: едет носом в одну сторону, а пулемёт крутится в кузове
                double a = g.seed * 0.7;
                Vec3 f = new Vec3(Math.cos(a), 0.0, Math.sin(a));
                Vec3 r = new Vec3(-f.z, 0.0, f.x);
                box(b, c.add(0.0, 0.72, 0.0), f, r, up, 2.3, 0.92, 0.3, 0x6B7050);
                box(b, c.add(f.scale(0.7)).add(0.0, 1.35, 0.0), f, r, up, 0.72, 0.84, 0.36, 0x59604A);
                box(b, c.add(f.scale(0.72)).add(0.0, 1.38, 0.0), f, r, up, 0.6, 0.87, 0.22, 0x20272E);
                for (int i = 0; i < 4; i++) {
                    box(b, c.add(f.scale(i < 2 ? 1.45 : -1.45)).add(r.scale(i % 2 == 0 ? 0.85 : -0.85)).add(0.0, 0.36, 0.0), f, r, up, 0.36, 0.14, 0.36, 0x1C1C1C);
                }

                Vec3 m = c.subtract(f.scale(1.1)).add(0.0, 1.75, 0.0);
                box(b, m.add(0.0, -0.45, 0.0), f, r, up, 0.07, 0.07, 0.4, 0x2A2A2A);
                box(b, m, g.aim, side, over, 0.45, 0.12, 0.14, 0x30332B);
                box(b, m.add(g.aim.scale(1.05 + kick)), g.aim, side, over, 0.75, 0.045, 0.045, 0x1E1E1E);
                flash(b, g, m.add(g.aim.scale(1.95)), side, over, light);
            } else {
                double len = g.type == 0 ? 1.15 : 1.9;
                box(b, c.add(0.0, 0.16, 0.0), flat, side, up, 1.25, 0.22, 0.14, olive);
                box(b, c.add(0.0, 0.16, 0.0), side, flat, up, 1.25, 0.22, 0.14, olive);
                box(b, c.add(0.0, 0.62, 0.0), flat, side, up, 0.42, 0.42, 0.4, 0x4C5436);
                Vec3 m = c.add(0.0, 1.3, 0.0);
                box(b, m, g.aim, side, over, 0.62, g.type == 0 ? 0.42 : 0.26, 0.24, olive);
                box(b, m.add(g.aim.scale(0.5)).add(over.scale(0.12)), g.aim, side, over, 0.05, 0.78, 0.5, 0x545C3A);
                for (int i = -1; i <= 1; i += 2) {
                    if (g.type == 0 || i > 0) {
                        Vec3 q = m.add(side.scale(g.type == 0 ? i * 0.24 : 0.0)).add(g.aim.scale(0.6 + len + kick));
                        double w = g.type == 0 ? 0.05 : 0.09;
                        box(b, q, g.aim, side, over, len, w, w, 0x23251F);
                        flash(b, g, q.add(g.aim.scale(len + 0.2)), side, over, light);
                    }
                }
            }
        }

        b.light(LightTexture.FULL_BRIGHT);
        for (Shell s : SHELLS) {
            Vec3 p0 = s.at.add(s.dir.scale(s.speed * partial)).subtract(cam);
            Vec3 p1 = p0.add(s.dir.scale(s.pops ? 2.2 : 3.8));
            Vec3 side = s.dir.cross(p0);
            if (side.lengthSqr() < 1.0E-9) {
                continue;
            }

            side = side.normalize().scale(0.055 + p0.length() * 0.0012);
            Vec3 q0 = SkyClient.shrink(p0, far);
            Vec3 q1 = SkyClient.shrink(p1, far);
            b.color(s.rgb);
            b.quad(q0.x - side.x, q0.y - side.y, q0.z - side.z, q0.x + side.x, q0.y + side.y, q0.z + side.z, q1.x + side.x, q1.y + side.y, q1.z + side.z, q1.x - side.x, q1.y - side.y, q1.z - side.z);
        }
    }

    private static void flash(MetroGeo.Brush b, Gun g, Vec3 at, Vec3 side, Vec3 over, int light) {
        if (g.fired < 2) {
            b.light(LightTexture.FULL_BRIGHT);
            box(b, at, g.aim, side, over, g.type == 2 ? 0.7 : 0.34, 0.14, 0.14, 0xFFE08A);
            b.light(light);
        }
    }

    /** Прожекторы: ночью ведут цель, а в паузах шарят по небу. */
    static void beams(MetroGeo.Brush b, Minecraft mc, double t, Vec3 cam, double far) {
        if (!night(mc.level) || !SkyClient.alert()) {
            return;
        }

        b.light(LightTexture.FULL_BRIGHT);
        for (Gun g : GUNS.values()) {
            if (g.type == 1 || Double.isNaN(g.y)) {
                continue;
            }

            Vec3 from = g.at().add(1.2, 1.4, 0.0);
            Vec3 dir;
            double len = 170.0;
            if (g.target != null) {
                Vec3 v = g.target.at(t).subtract(from);
                len = Math.min(200.0, v.length() + 12.0);
                dir = v.normalize();
            } else {
                double a = t * 0.011 + g.seed;
                double lift = 0.95 + 0.25 * Math.sin(t * 0.017 + g.seed);
                dir = new Vec3(Math.cos(a) * Math.cos(lift), Math.sin(lift), Math.sin(a) * Math.cos(lift));
            }

            Vec3 a0 = from.subtract(cam);
            if (a0.length() > 320.0) {
                continue;
            }

            int n = 7;
            for (int i = 0; i < n; i++) {
                double s0 = len * i / n;
                double s1 = len * (i + 1) / n;
                Vec3 p0 = a0.add(dir.scale(s0));
                Vec3 p1 = a0.add(dir.scale(s1));
                Vec3 side = dir.cross(p0.add(p1));
                if (side.lengthSqr() < 1.0E-6) {
                    continue;
                }

                side = side.normalize();
                double k0 = p0.length() > far ? far / p0.length() : 1.0;
                double k1 = p1.length() > far ? far / p1.length() : 1.0;
                double w0 = (0.35 + s0 * 0.028) * k0;
                double w1 = (0.35 + s1 * 0.028) * k1;
                p0 = p0.scale(k0);
                p1 = p1.scale(k1);
                b.color(0xE8F2FF).alpha((int)(58.0 * (1.0 - (i + 0.3) / n)) + 6);
                b.quad(p0.x - side.x * w0, p0.y - side.y * w0, p0.z - side.z * w0, p0.x + side.x * w0, p0.y + side.y * w0, p0.z + side.z * w0, p1.x + side.x * w1, p1.y + side.y * w1, p1.z + side.z * w1, p1.x - side.x * w1, p1.y - side.y * w1, p1.z - side.z * w1);
            }
        }
    }
}

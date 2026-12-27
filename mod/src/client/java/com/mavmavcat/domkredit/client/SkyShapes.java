package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.war.Kind;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.phys.Vec3;

/** Модели всего, что летает: рисуются гранями в осях «вперёд, вправо, вверх» — поэтому крыло шахеда треугольное, а не кубиками. */
@Environment(EnvType.CLIENT)
final class SkyShapes {
    private static final int SIDES = 8;
    private final MetroGeo.Brush b;
    private final double cx;
    private final double cy;
    private final double cz;
    private final Vec3 f;
    private final Vec3 r;
    private final Vec3 u;
    private final double k;

    SkyShapes(MetroGeo.Brush b, Vec3 at, Vec3 forward, double scale) {
        this.b = b;
        this.cx = at.x;
        this.cy = at.y;
        this.cz = at.z;
        this.f = forward;
        Vec3 side = new Vec3(-forward.z, 0.0, forward.x);
        this.r = side.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : side.normalize();
        this.u = this.r.cross(this.f).normalize();
        this.k = scale;
    }

    private double x(double z, double x, double y) {
        return this.cx + (this.f.x * z + this.r.x * x + this.u.x * y) * this.k;
    }

    private double y(double z, double x, double y) {
        return this.cy + (this.f.y * z + this.r.y * x + this.u.y * y) * this.k;
    }

    private double z(double z, double x, double y) {
        return this.cz + (this.f.z * z + this.r.z * x + this.u.z * y) * this.k;
    }

    /** Четырёхугольник по точкам (вперёд, вправо, вверх). */
    private void quad(double... p) {
        this.b.quad(
            this.x(p[0], p[1], p[2]), this.y(p[0], p[1], p[2]), this.z(p[0], p[1], p[2]), this.x(p[3], p[4], p[5]), this.y(p[3], p[4], p[5]), this.z(p[3], p[4], p[5]),
            this.x(p[6], p[7], p[8]), this.y(p[6], p[7], p[8]), this.z(p[6], p[7], p[8]), this.x(p[9], p[10], p[11]), this.y(p[9], p[10], p[11]), this.z(p[9], p[10], p[11])
        );
    }

    /** Труба или конус вдоль оси: от z0 с радиусом r0 до z1 с радиусом r1. */
    private void tube(double z0, double r0, double z1, double r1, double dy, int rgb) {
        for (int i = 0; i < SIDES; i++) {
            double a = i * Math.PI * 2.0 / SIDES;
            double c = (i + 1) * Math.PI * 2.0 / SIDES;
            // верх светлее низа — видна форма
            double lit = 0.72 + 0.28 * Math.sin((a + c) / 2.0);
            this.b.color(shade(rgb, lit));
            this.quad(
                z0, Math.cos(a) * r0, Math.sin(a) * r0 + dy, z0, Math.cos(c) * r0, Math.sin(c) * r0 + dy, z1, Math.cos(c) * r1, Math.sin(c) * r1 + dy, z1, Math.cos(a) * r1,
                Math.sin(a) * r1 + dy
            );
        }
    }

    /** Плоское крыло с двух сторон: корень z0..z1 на x0, конец t0..t1 на x1. */
    private void wing(double z0, double z1, double x0, double t0, double t1, double x1, double y0, double y1, int rgb) {
        for (int s = -1; s <= 1; s += 2) {
            this.b.color(rgb);
            this.quad(z0, x0 * s, y0, z1, x0 * s, y0, t1, x1 * s, y1, t0, x1 * s, y1);
            this.b.color(shade(rgb, 0.62));
            this.quad(z0, x0 * s, y0 - 0.05, z1, x0 * s, y0 - 0.05, t1, x1 * s, y1 - 0.05, t0, x1 * s, y1 - 0.05);
        }
    }

    /** Вертикальный киль на x (и зеркально). */
    private void fin(double z0, double z1, double t0, double t1, double x, double y0, double y1, int rgb) {
        for (int s = x == 0.0 ? 1 : -1; s <= 1; s += 2) {
            this.b.color(shade(rgb, 0.85));
            this.quad(z0, x * s, y0, z1, x * s, y0, t1, x * s, y1, t0, x * s, y1);
        }
    }

    static int shade(int rgb, double k) {
        int r = (int)Math.min(255.0, (rgb >> 16 & 255) * k);
        int g = (int)Math.min(255.0, (rgb >> 8 & 255) * k);
        int b = (int)Math.min(255.0, (rgb & 255) * k);
        return r << 16 | g << 8 | b;
    }

    void body(Kind kind, double t) {
        switch (kind) {
            case SHAHED: {
                int skin = 0xD8D4C4;
                this.tube(-1.5, 0.24, 0.9, 0.26, 0.0, skin);
                this.tube(0.9, 0.26, 1.9, 0.03, 0.0, 0x8E8B80);
                this.wing(1.25, -1.45, 0.15, -0.95, -1.5, 1.75, 0.02, 0.02, skin);
                this.fin(-0.8, -1.5, -1.1, -1.55, 1.75, -0.28, 0.42, 0xBDB8A6);
                this.tube(-1.75, 0.17, -1.5, 0.2, 0.0, 0x3A3A3A);
                // винт
                double a = t * 2.4;
                this.b.color(0x2B2B2B);
                for (int i = 0; i < 2; i++) {
                    double c = Math.cos(a + i * Math.PI);
                    double s = Math.sin(a + i * Math.PI);
                    this.quad(-1.82, -s * 0.07, c * 0.07, -1.82, s * 0.07, -c * 0.07, -1.8, c * 0.72 + s * 0.05, s * 0.72 - c * 0.05, -1.8, c * 0.72 - s * 0.05, s * 0.72 + c * 0.05);
                }

                break;
            }
            case JET: {
                int skin = 0x5B6169;
                this.tube(-1.6, 0.24, 1.0, 0.28, 0.0, skin);
                this.tube(1.0, 0.28, 2.2, 0.02, 0.0, 0x33373C);
                this.wing(0.9, -1.3, 0.2, -0.9, -1.5, 1.6, 0.0, 0.0, 0x6C737C);
                this.tube(-1.9, 0.18, -0.2, 0.2, 0.36, 0x2E3135);
                this.fin(-0.9, -1.6, -1.3, -1.7, 0.45, 0.1, 0.75, skin);
                break;
            }
            case CRUISE: {
                int skin = 0xB9BEC4;
                this.tube(-2.4, 0.26, 1.9, 0.3, 0.0, skin);
                this.tube(1.9, 0.3, 2.8, 0.08, 0.0, 0x9298A0);
                this.wing(0.35, -0.35, 0.25, -0.1, -0.5, 1.9, 0.06, 0.06, 0xA4AAB1);
                this.wing(-1.8, -2.35, 0.2, -2.1, -2.4, 0.85, 0.0, 0.0, 0xA4AAB1);
                this.fin(-1.8, -2.35, -2.1, -2.4, 0.0, 0.2, 0.85, 0xA4AAB1);
                this.tube(-1.7, 0.12, -0.5, 0.16, -0.36, 0x50555B);
                break;
            }
            case GLIDE: {
                int skin = 0x6E7A55;
                this.tube(-1.5, 0.2, 0.9, 0.36, 0.0, skin);
                this.tube(0.9, 0.36, 1.7, 0.05, 0.0, 0x4E573C);
                this.wing(0.35, -0.1, 0.2, -0.5, -0.8, 1.7, 0.36, 0.36, 0x8A9372);
                this.wing(-1.1, -1.5, 0.15, -1.3, -1.55, 0.6, 0.0, 0.0, 0x4E573C);
                this.fin(-1.1, -1.5, -1.3, -1.55, 0.0, -0.6, 0.6, 0x4E573C);
                break;
            }
            case BALLISTIC:
            case CLUSTER: {
                int skin = 0xDDDCD6;
                this.tube(-3.2, 0.42, 1.8, 0.42, 0.0, skin);
                this.tube(1.8, 0.42, 3.6, 0.02, 0.0, 0x8C1F1F);
                this.tube(0.7, 0.44, 1.1, 0.44, 0.0, 0x30343A);
                this.tube(-1.6, 0.44, -1.3, 0.44, 0.0, 0x30343A);
                this.wing(-2.2, -3.2, 0.4, -2.9, -3.3, 1.05, 0.0, 0.0, 0x6B7078);
                this.fin(-2.2, -3.2, -2.9, -3.3, 0.0, -1.05, 1.05, 0x6B7078);
                break;
            }
            case FIGHTER: {
                int skin = 0x8D99A6;
                this.tube(-2.6, 0.5, 1.6, 0.55, 0.0, skin);
                this.tube(1.6, 0.55, 4.2, 0.04, 0.0, 0x77838F);
                this.tube(0.7, 0.3, 2.3, 0.1, 0.45, 0x2B3A4A);
                this.wing(1.3, -1.9, 0.4, -1.1, -2.0, 2.9, 0.0, 0.0, 0xA3AEB9);
                this.wing(-1.9, -3.0, 0.4, -2.6, -3.2, 1.6, 0.0, 0.0, 0x8D99A6);
                this.fin(-1.3, -2.8, -2.3, -3.1, 0.55, 0.3, 1.7, 0x6F7B87);
                break;
            }
            case DEBRIS: {
                // обугленный кусок крыла, кувыркается
                double q = Math.sin(t * 0.9) * 0.4;
                this.tube(-0.7, 0.2, 0.6, 0.3, q * 0.5, 0x2E2A28);
                this.wing(0.4, -0.5, 0.1, 0.1 + q, -0.6, 0.9, q, -q, 0x4A443F);
                break;
            }
            default: {
                this.tube(-1.5, 0.15, 1.1, 0.15, 0.0, 0xF0F0F0);
                this.tube(1.1, 0.15, 1.7, 0.01, 0.0, 0xC03A2B);
                this.wing(-1.0, -1.5, 0.1, -1.3, -1.6, 0.5, 0.0, 0.0, 0x9AA0A6);
                this.fin(-1.0, -1.5, -1.3, -1.6, 0.0, -0.5, 0.5, 0x9AA0A6);
            }
        }
    }

    /** Факел из сопла: внутри белый, снаружи рыжий, дрожит. */
    void flame(Kind kind, double t) {
        double tail = switch (kind) {
            case JET -> -1.9;
            case CRUISE -> -2.4;
            case BALLISTIC, CLUSTER -> -3.2;
            case FIGHTER -> -2.6;
            case SAM -> -1.5;
            case DEBRIS -> -0.7;
            default -> 0.0;
        };
        if (tail == 0.0) {
            return;
        }

        double size = kind.steep() || kind == Kind.FIGHTER ? 1.0 : kind == Kind.SAM ? 0.55 : 0.4;
        double dy = kind == Kind.JET ? 0.36 : 0.0;
        double w = 0.85 + 0.15 * Math.sin(t * 2.9) + 0.1 * Math.sin(t * 7.3);
        this.glow(tail, 0.36 * size, tail - 3.0 * size * w, 0.02, dy, 0xFF8A1E);
        this.glow(tail, 0.2 * size, tail - 1.7 * size * w, 0.01, dy, 0xFFF3C0);
    }

    private void glow(double z0, double r0, double z1, double r1, double dy, int rgb) {
        this.b.color(rgb);
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3.0;
            double c = (i + 1) * Math.PI / 3.0;
            this.quad(
                z0, Math.cos(a) * r0, Math.sin(a) * r0 + dy, z0, Math.cos(c) * r0, Math.sin(c) * r0 + dy, z1, Math.cos(c) * r1, Math.sin(c) * r1 + dy, z1, Math.cos(a) * r1,
                Math.sin(a) * r1 + dy
            );
        }
    }
}

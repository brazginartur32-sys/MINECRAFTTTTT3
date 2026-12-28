package com.mavmavcat.domkredit.entity;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Ломаная, по которой ведут людей и машины: точка и направление на любом расстоянии от начала. */
public final class Track {
    private final Vec3[] p;
    private final double[] mark;

    public Track(List<Vec3> points) {
        List<Vec3> q = new ArrayList<>();
        for (Vec3 v : points) {
            if (q.isEmpty() || q.get(q.size() - 1).distanceToSqr(v) > 1.0E-4) {
                q.add(v);
            }
        }

        this.p = q.toArray(Vec3[]::new);
        this.mark = new double[this.p.length];
        for (int i = 1; i < this.p.length; i++) {
            this.mark[i] = this.mark[i - 1] + Math.max(this.p[i].distanceTo(this.p[i - 1]), 1.0E-3);
        }
    }

    public double length() {
        return this.mark.length == 0 ? 0.0 : this.mark[this.mark.length - 1];
    }

    public Vec3 end() {
        return this.p[this.p.length - 1];
    }

    /** Точки, до которых ещё не дошли. */
    public List<Vec3> rest(double s) {
        List<Vec3> l = new ArrayList<>();
        for (int i = 0; i < this.p.length; i++) {
            if (this.mark[i] > s + 0.05) {
                l.add(this.p[i]);
            }
        }

        return l;
    }

    /** До начала и за концом — продолжение крайних отрезков (не дальше двух блоков). */
    public Vec3 at(double s) {
        int n = this.p.length;
        if (n == 1) {
            return this.p[0];
        }

        if (s < 0.0) {
            return out(this.p[0], this.p[1], Math.min(2.0, -s));
        }

        if (s > this.mark[n - 1]) {
            return out(this.p[n - 1], this.p[n - 2], Math.min(2.0, s - this.mark[n - 1]));
        }

        int lo = 0;
        int hi = n - 1;
        while (hi - lo > 1) {
            int m = lo + hi >> 1;
            if (this.mark[m] <= s) {
                lo = m;
            } else {
                hi = m;
            }
        }

        return this.p[lo].lerp(this.p[hi], (s - this.mark[lo]) / (this.mark[hi] - this.mark[lo]));
    }

    private static Vec3 out(Vec3 edge, Vec3 inner, double d) {
        Vec3 v = new Vec3(edge.x - inner.x, 0.0, edge.z - inner.z);
        return v.lengthSqr() < 1.0E-6 ? edge : edge.add(v.normalize().scale(d));
    }

    public float yaw(double s) {
        Vec3 a = this.at(Math.max(0.0, s - 0.35));
        Vec3 b = this.at(Math.min(this.length(), s + 0.35));
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        return dx * dx + dz * dz < 1.0E-6 ? 0.0F : (float)Math.toDegrees(Math.atan2(-dx, dz));
    }
}

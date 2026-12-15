package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.mobile.MobileConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.state.CameraRenderState;
import org.joml.Vector3f;

/**
 * Отсечение геометрии ПОЗАДИ камеры для путей метро и электрички.
 * Отрезок пропускается, только если он дальше 8 блоков и больше чем на ~96° в стороне от направления
 * взгляда (и низ, и верх на заданной высоте). Половина угла обзора на телефоне ~60–70°, поэтому
 * на экране ничего не пропадает — просто не строятся вершины того, что всё равно не видно.
 */
@Environment(EnvType.CLIENT)
final class ViewCull {
    private static final ViewCull NONE = new ViewCull(0, 0, 0, 0, 0, 0, false);
    private final double cx;
    private final double cy;
    private final double cz;
    private final double fx;
    private final double fy;
    private final double fz;
    private final boolean on;

    private ViewCull(double cx, double cy, double cz, double fx, double fy, double fz, boolean on) {
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        this.fx = fx;
        this.fy = fy;
        this.fz = fz;
        this.on = on;
    }

    static ViewCull of(CameraRenderState cam) {
        if (cam == null || cam.orientation == null || cam.pos == null || !MobileConfig.get().cullBehind) {
            return NONE;
        }

        Vector3f f = new Vector3f(0.0F, 0.0F, -1.0F).rotate(cam.orientation);
        return new ViewCull(cam.pos.x, cam.pos.y, cam.pos.z, f.x, f.y, f.z, true);
    }

    /** true — точка (x,y,z) и точка на height выше неё обе заведомо позади камеры. */
    boolean behind(double x, double y, double z, double height) {
        return this.on && this.behind1(x, y, z) && this.behind1(x, y + height, z);
    }

    private boolean behind1(double x, double y, double z) {
        double dx = x - this.cx;
        double dy = y - this.cy;
        double dz = z - this.cz;
        double d2 = dx * dx + dy * dy + dz * dz;
        if (d2 < 64.0) {
            return false;
        }

        double dot = dx * this.fx + dy * this.fy + dz * this.fz;
        return dot < -0.1 * Math.sqrt(d2);
    }
}

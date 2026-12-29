package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Камера, пока игрока крутят: сама выбирает сторону, откуда видно лучше всего (ни стена, ни спина участкового не мешают),
 * и плавно облетает. Пальцем по экрану её можно довернуть — потом она вернётся.
 */
@Environment(EnvType.CLIENT)
public final class Director {
    /** Стороны по предпочтению: угол между взглядом камеры и взглядом задержанного. */
    private static final float[] FACE = {150.0F, -150.0F, 122.0F, -122.0F, 95.0F, -95.0F, 60.0F, -60.0F, 28.0F, -28.0F};
    private static final float[] SIDE = {105.0F, -105.0F, 78.0F, -78.0F, 135.0F, -135.0F, 50.0F, -50.0F, 165.0F, 20.0F};
    /** На койке — от ног: сбоку соседи, сверху второй ярус. */
    private static final float[] BED = {155.0F, -155.0F, 180.0F, 128.0F, -128.0F, 104.0F, -104.0F, 78.0F, -78.0F, 40.0F, -40.0F};
    /** На коленях в клетке подсудимых: из-за плеча, чтобы в кадре были и он, и судья. */
    private static final float[] PLEA = {-6.0F, -10.0F, 0.0F, 22.0F, 12.0F, 32.0F};
    private static final float[] BACK = {38.0F, -38.0F, 62.0F, -62.0F, 100.0F, -100.0F, 140.0F, -140.0F, 12.0F, 170.0F};

    /** Доля режиссёрской камеры: 0 — обычная. */
    private static float weight;
    private static float yaw;
    private static float pitch;
    private static float dist;
    private static double x;
    private static double y;
    private static double z;
    private static float side;
    /** Перед самым лицом решётка: снимать надо изнутри. */
    private static boolean caged;
    private static int pickedAt = -100;
    private static int pickedMode = -1;
    private static long last;
    /** Насколько игрок сам довернул камеру. */
    private static float ownYaw;
    private static float ownPitch;
    private static int ownAge;
    /** На каком месте сидел в прошлый раз: сменилось — сцена началась заново. */
    private static int seat = -1;
    static boolean on = true;

    private Director() {
    }

    /** Игрок провёл пальцем (мышью) по экрану. */
    static void look(float dy, float dp) {
        if (Math.abs(dy) > 0.05F || Math.abs(dp) > 0.05F) {
            ownYaw = Mth.clamp(ownYaw + dy, -170.0F, 170.0F);
            ownPitch = Mth.clamp(ownPitch + dp, -40.0F, 45.0F);
            ownAge = 0;
        } else if (++ownAge > 50) {
            ownYaw *= 0.93F;
            ownPitch *= 0.93F;
        }
    }

    static boolean active() {
        return weight > 0.5F;
    }

    /** Какие минуты достойны отдельного ракурса; просто идти под конвоем — обычная камера, чтобы видеть дорогу. */
    private static boolean worth(EscortEntity e) {
        return switch (e.mode()) {
            case EscortEntity.DOWN, EscortEntity.PRONE, EscortEntity.KNEEL, EscortEntity.SPREAD, EscortEntity.HOOD, EscortEntity.HOODED, EscortEntity.WALL, EscortEntity.LOCK, EscortEntity.THROWN, EscortEntity.DRAG,
                EscortEntity.RUSH, EscortEntity.BENT, EscortEntity.LIE -> true;
            case EscortEntity.HANDS, EscortEntity.CUFFED -> !e.moving();
            default -> false;
        };
    }

    private static boolean lying(int m) {
        return m == EscortEntity.DOWN || m == EscortEntity.PRONE || m == EscortEntity.THROWN || m == EscortEntity.LIE;
    }

    /** {поворот, наклон, расстояние, x, y, z} — куда поставить камеру; null — оставить обычную. */
    public static double[] frame(Entity who, boolean detached, float partial, float camYaw, float camPitch, Vec3 eye) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = Mth.clamp((now - last) / 1.0E9F, 0.0F, 0.1F);
        last = now;
        EscortEntity e = on && who == mc.player && detached && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK && who.getVehicle() instanceof EscortEntity q && worth(q) ? q : null;
        if (e == null && weight <= 0.0F) {
            pickedMode = -1;
            return null;
        }

        if (!detached) {
            weight = 0.0F;
            return null;
        }

        if (e != null) {
            if (weight <= 0.0F) {
                yaw = camYaw;
                pitch = camPitch;
                dist = 4.0F;
                x = eye.x;
                y = eye.y;
                z = eye.z;
                pickedMode = -1;
                ownYaw = 0.0F;
                ownPitch = 0.0F;
            }

            weight = 1.0F;
            int m = e.mode();
            float body = Mth.rotLerp(partial, e.yRotO, e.getYRot());
            double ex = Mth.lerp(partial, e.xo, e.getX());
            double ey = Mth.lerp(partial, e.yo, e.getY()) + (lying(m) ? 0.42 : m == EscortEntity.KNEEL ? 0.8 : 1.1);
            double ez = Mth.lerp(partial, e.zo, e.getZ());
            float far = lying(m) ? 3.7F : m == EscortEntity.HANDS ? 4.9F : e.moving() ? 4.6F : 3.9F;
            float tilt = lying(m) ? 27.0F : m == EscortEntity.KNEEL ? 24.0F : m == EscortEntity.HANDS ? 11.0F : 13.0F;
            if (m == EscortEntity.LIE && !mc.level.getBlockState(net.minecraft.core.BlockPos.containing(ex, ey + 0.75, ez)).isAir()) {
                // над головой второй ярус: смотрим из прохода, почти с уровня матраса
                tilt = 4.0F;
                far = 3.3F;
            }

            caged = m == EscortEntity.KNEEL && wall(mc, new Vec3(ex, ey, ez), Vec3.directionFromRotation(0.0F, body), 2.1) < 2.1;
            if (caged) {
                // чуть выше головы и почти ровно: он внизу кадра, судья — вверху
                tilt = 10.0F;
                far = 3.4F;
                ey += 0.45;
            }

            if (m != pickedMode || e.tickCount - pickedAt > 14 || e.tickCount < pickedAt) {
                pick(mc, e, m, body, new Vec3(ex, ey, ez), far, tilt);
            }

            if (m == EscortEntity.LIE && seat != e.getId()) {
                // уложили на койку — это новый кадр: монтажная склейка, а не пролёт сквозь соседей
                yaw = body + side;
                pitch = tilt;
                dist = far;
                x = ex;
                y = ey;
                z = ez;
            }

            seat = e.getId();

            glide(body + side + ownYaw, Mth.clamp(tilt + ownPitch, -25.0F, 75.0F), far, dt, 3.1F);
            // за идущим — без отставания, по высоте — мягко
            double k = 1.0 - Math.exp(-dt * 9.0F);
            x += (ex - x) * Math.max(k, e.moving() ? 0.6 : 0.0);
            z += (ez - z) * Math.max(k, e.moving() ? 0.6 : 0.0);
            y += (ey - y) * (1.0 - Math.exp(-dt * 4.0F));
            if (Math.abs(ex - x) + Math.abs(ez - z) + Math.abs(ey - y) > 6.0) {
                x = ex;
                y = ey;
                z = ez;
            }

            return new double[]{yaw, pitch, bars(mc, new Vec3(x, y, z), Vec3.directionFromRotation(pitch, yaw).scale(-1.0), dist), x, y, z};
        }

        // отпустили: возвращается за спину
        weight -= dt * 1.5F;
        if (weight <= 0.0F || eye.distanceToSqr(x, y, z) > 30.0) {
            weight = 0.0F;
            pickedMode = -1;
            return null;
        }

        float s = weight * weight * (3.0F - 2.0F * weight);
        return new double[]{
            camYaw + Mth.wrapDegrees(yaw - camYaw) * s, camPitch + (pitch - camPitch) * s, 4.0F + (dist - 4.0F) * s, eye.x + (x - eye.x) * s, eye.y + (y - eye.y) * s, eye.z + (z - eye.z) * s
        };
    }

    private static void glide(float toYaw, float toPitch, float toDist, float dt, float speed) {
        float k = 1.0F - (float)Math.exp(-dt * speed);
        yaw = Mth.wrapDegrees(yaw + Mth.clamp(Mth.wrapDegrees(toYaw - yaw) * k, -210.0F * dt, 210.0F * dt));
        pitch += (toPitch - pitch) * k;
        dist += (toDist - dist) * k;
    }

    /** Выбрать сторону: ближе к любимой, без стен и чужих спин между камерой и задержанным, без резких скачков. */
    private static void pick(Minecraft mc, EscortEntity e, int m, float body, Vec3 focus, float far, float tilt) {
        float[] l = caged ? PLEA : m == EscortEntity.LIE ? BED : m == EscortEntity.HANDS || e.moving() || m == EscortEntity.CUFFED ? FACE : m == EscortEntity.WALL || m == EscortEntity.HOOD || m == EscortEntity.HOODED ? BACK : SIDE;
        List<ModNpc> near = mc.level.getEntitiesOfClass(ModNpc.class, e.getBoundingBox().inflate(6.0), n -> !n.isInvisible());
        boolean fresh = m != pickedMode;
        double best = Double.MAX_VALUE;
        double have = fresh ? Double.MAX_VALUE : score(mc, e, near, focus, body + side, far, tilt) - 1.1;
        float to = side;
        for (int i = 0; i < l.length; i++) {
            double v = score(mc, e, near, focus, body + l[i], far, tilt) + i * 0.16;
            if (v < best) {
                best = v;
                to = l[i];
            }
        }

        if (best < have) {
            side = to;
        }

        pickedMode = m;
        pickedAt = e.tickCount;
    }

    /** Сквозь решётку луч пролетает, а снимать через неё нельзя: камера остаётся по эту сторону — если там есть куда встать. */
    private static double bars(Minecraft mc, Vec3 from, Vec3 dir, double far) {
        for (double d = 0.6; d < far; d += 0.3) {
            net.minecraft.world.level.block.Block b = mc.level.getBlockState(net.minecraft.core.BlockPos.containing(from.x + dir.x * d, from.y + dir.y * d, from.z + dir.z * d)).getBlock();
            if (b instanceof net.minecraft.world.level.block.IronBarsBlock || b instanceof net.minecraft.world.level.block.LeavesBlock) {
                // ближе двух с половиной метров — уже внутри самого человека: лучше через прутья
                return d < 2.8 ? far : d - 0.35;
            }
        }

        return far;
    }

    /** То же для выбора стороны: за решёткой — хуже, даже когда она у самого носа. */
    private static double wall(Minecraft mc, Vec3 from, Vec3 dir, double far) {
        for (double d = 0.6; d < far; d += 0.3) {
            if (mc.level.getBlockState(net.minecraft.core.BlockPos.containing(from.x + dir.x * d, from.y + dir.y * d, from.z + dir.z * d)).getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock) {
                return d;
            }
        }

        return far;
    }

    private static double score(Minecraft mc, EscortEntity e, List<ModNpc> near, Vec3 focus, float look, float far, float tilt) {
        Vec3 back = Vec3.directionFromRotation(tilt, look).scale(-far);
        Vec3 cam = focus.add(back);
        HitResult hit = mc.level.clip(new ClipContext(focus, cam, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
        double open = Math.min(hit.getType() == HitResult.Type.MISS ? 1.0 : Math.sqrt(hit.getLocation().distanceToSqr(focus)) / far, wall(mc, focus, back.normalize(), far) / far);
        double v = (1.0 - open) * 5.0 + Math.abs(Mth.wrapDegrees(look - yaw)) / 180.0 * 0.9;
        for (ModNpc n : near) {
            // насколько человек закрывает кадр: ближе к лучу и к камере — хуже
            Vec3 d = n.position().add(0.0, 1.0, 0.0).subtract(focus);
            double along = d.dot(back) / back.lengthSqr();
            if (along > 0.12 && along < 1.1) {
                double off = Math.hypot(d.x - back.x * along, d.z - back.z * along);
                if (off < 0.85) {
                    v += (0.85 - off) * (1.6 + 2.2 * along);
                }
            }
        }

        return v;
    }
}

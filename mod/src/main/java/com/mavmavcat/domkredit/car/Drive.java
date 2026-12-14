package com.mavmavcat.domkredit.car;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Drive {
    private Drive() {
    }

    public static float surface(Mob m) {
        BlockPos under = BlockPos.containing(m.getX(), m.getY() - 0.2, m.getZ());
        BlockState s = m.level().getBlockState(under);
        if (s.isAir()) {
            s = m.level().getBlockState(under.below());
        }

        if (s.is(Blocks.POLISHED_DEEPSLATE)
            || s.is(Blocks.POLISHED_DEEPSLATE_SLAB)
            || s.is(Blocks.SMOOTH_QUARTZ)
            || s.is(Blocks.SMOOTH_QUARTZ_SLAB)
            || s.is(Blocks.STONE_BRICKS)
            || s.is(Blocks.POLISHED_ANDESITE)
            || s.is(Blocks.POLISHED_BLACKSTONE)
            || s.is(Blocks.SMOOTH_STONE)
            || s.is(Blocks.STONE_BRICK_SLAB)) {
            return 1.0F;
        } else {
            return !s.is(Blocks.GRAVEL) && !s.is(Blocks.ANDESITE_SLAB) && !s.is(Blocks.DIRT_PATH) && !s.is(Blocks.COARSE_DIRT) ? 0.6F : 0.8F;
        }
    }

    public static double[] stepAhead(Mob m, double fx, double fz, double reach) {
        double len = Math.sqrt(fx * fx + fz * fz);
        if (len < 1.0E-4) {
            return new double[]{0.0, 0.0};
        }

        fx /= len;
        fz /= len;
        AABB base = m.getBoundingBox();

        for (double d = 0.35; d <= Math.max(0.35, reach) + 1.0E-6; d += 0.35) {
            AABB box = base.move(fx * d, 0.0, fz * d);
            if (!m.level().noCollision(m, box)) {
                for (double h = 0.0625; h <= 1.000001; h += 0.0625) {
                    if (m.level().noCollision(m, box.move(0.0, h, 0.0))) {
                        return new double[]{h, d};
                    }
                }

                return new double[]{-1.0, d};
            }
        }

        return new double[]{0.0, 0.0};
    }

    public static final class Climb {
        double left;
        int ticks;
        int hold;

        public void start(Mob m, double fx, double fz, double speed) {
            if (this.ticks <= 0 && this.hold <= 0 && m.onGround()) {
                double v = Math.max(0.05, Math.abs(speed));
                double[] s = Drive.stepAhead(m, fx, fz, Math.min(3.0, v * 5.0));
                if (s[0] > 0.0) {
                    this.left = s[0] + 0.02;
                    int arrive = (int)Math.round(s[1] / v);
                    this.ticks = Math.max(s[0] > 0.55 ? 3 : 2, Math.min(5, arrive));
                }
            }
        }

        public void tick(Mob m) {
            if (this.ticks > 0) {
                double v = this.left / this.ticks;
                this.left -= v;
                this.ticks--;
                Vec3 d = m.getDeltaMovement();
                m.setDeltaMovement(d.x, v, d.z);
                m.resetFallDistance();
                if (this.ticks == 0) {
                    this.hold = 8;
                }
            } else {
                if (this.hold > 0) {
                    this.hold--;
                    Vec3 d = m.getDeltaMovement();
                    boolean ground = !m.level().noCollision(m, m.getBoundingBox().move(0.0, -0.08, 0.0));
                    if (ground) {
                        this.hold = 0;
                    }

                    if (d.y > 0.0 || !ground) {
                        m.setDeltaMovement(d.x, 0.0, d.z);
                    }

                    m.resetFallDistance();
                }
            }
        }

        public boolean active() {
            return this.ticks > 0 || this.hold > 0;
        }
    }
}

package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.metro.CarLayout;
import com.mavmavcat.domkredit.metro.MetroCarEntity;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroStandEntity;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class RailCarEntity extends MetroCarEntity {
    public static Supplier<RailLine> clientRail = () -> null;
    public static final CarLayout RAIL;
    public static final double LANDING_LAT = 3.4;

    public RailCarEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        double door = this.layout().nearestDoor(this.seatOf(passenger)[0]);
        double[] a = this.axes();
        Vec3 at = new Vec3(this.getX() + a[0] * door + a[2] * 3.4, this.getY() + 1.02, this.getZ() + a[1] * door + a[3] * 3.4);
        return landing(this.level(), at);
    }

    static Vec3 landing(Level level, Vec3 at) {
        MutableBlockPos m = new MutableBlockPos();
        int x = Mth.floor(at.x);
        int z = Mth.floor(at.z);
        int y0 = Mth.floor(at.y);

        for (int dy : new int[]{0, 1, -1, 2, -2, 3}) {
            int y = y0 + dy;
            boolean feet = level.getBlockState(m.set(x, y, z)).getCollisionShape(level, m).isEmpty();
            boolean head = level.getBlockState(m.set(x, y + 1, z)).getCollisionShape(level, m).isEmpty();
            BlockState below = level.getBlockState(m.set(x, y - 1, z));
            if (feet && head && !below.getCollisionShape(level, m).isEmpty()) {
                double top = below.getCollisionShape(level, m).max(Axis.Y);
                return new Vec3(at.x, y - 1 + top + 0.01, at.z);
            }
        }

        return at;
    }

    RailLine rail() {
        return this.level().isClientSide() ? clientRail.get() : RailService.line();
    }

    RailRun run() {
        RailLine l = this.rail();
        return l == null ? null : l.run(this.track(), this.train());
    }

    @Override
    public CarLayout layout() {
        return RAIL;
    }

    @Override
    public int cars() {
        RailLine l = this.rail();
        return l == null ? 4 : l.cars;
    }

    @Override
    protected boolean realClock() {
        return false;
    }

    @Override
    protected boolean valid() {
        RailRun r = this.run();
        return r != null && !r.cancelled && this.car() >= 0 && this.car() < this.cars();
    }

    @Override
    public MetroLine.Pose poseAt(double t) {
        return this.rail().pose(this.track(), this.train(), this.car(), t);
    }

    @Override
    public double doorsAt(double t) {
        RailRun r = this.run();
        return r == null ? 0.0 : r.doors(t);
    }

    @Override
    protected boolean claimed() {
        return RailService.claim(this);
    }

    @Override
    public String nextStop() {
        RailLine l = this.rail();
        RailRun r = this.run();
        if (l != null && r != null) {
            int next = l.nextStop(r, this.time());
            return next < 0 ? "" : l.route.stops(r.dir)[next].name();
        } else {
            return "";
        }
    }

    @Override
    public MetroStandEntity newStand(ServerLevel level) {
        return ModEntities.RAIL_STAND.create(level, EntitySpawnReason.TRIGGERED);
    }

    @Override
    public EntityType<? extends MetroStandEntity> standType() {
        return ModEntities.RAIL_STAND;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 67600.0;
    }

    static {
        double[] bays = new double[]{-0.9, 0.9, -2.7, 2.7, -4.5, 4.5};
        double[][] seats = new double[bays.length * 4][];
        int i = 0;

        for (double c : bays) {
            for (int side : new int[]{1, -1}) {
                seats[i++] = new double[]{c - 0.55, side, 0.0};
                seats[i++] = new double[]{c + 0.55, side, 180.0};
            }
        }

        RAIL = new CarLayout(
            16.0,
            3.0,
            seats,
            0.95,
            1.47,
            new double[]{-6.2, 6.2},
            0.35000000000000003,
            1.0999999999999999,
            0.25000000000000006,
            new double[][]{{0.0, 5.5}},
            7.0,
            1.6,
            2.4,
            0.55,
            1.4,
            1.4,
            1.5,
            1.5,
            1.0
        );
    }
}

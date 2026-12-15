package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.metro.CarLayout;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroStandEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class RailStandEntity extends MetroStandEntity {
    public RailStandEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (!this.valid()) {
            return super.getDismountLocationForPassenger(passenger);
        }

        double a = this.along();
        double door = this.layout().inDoor(a) ? a : this.layout().nearestDoor(a);
        Vec3 at = this.floorAt(door, 3.4, this.time());
        return RailCarEntity.landing(this.level(), new Vec3(at.x, at.y + 0.02, at.z));
    }

    private RailLine rail() {
        return this.level().isClientSide() ? RailCarEntity.clientRail.get() : RailService.line();
    }

    private RailRun run() {
        RailLine l = this.rail();
        return l == null ? null : l.run(this.track(), this.train());
    }

    @Override
    public CarLayout layout() {
        return RailCarEntity.RAIL;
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
        return r != null && !r.cancelled;
    }

    @Override
    public MetroLine.Pose poseAt(double t) {
        return this.rail().pose(this.track(), this.train(), this.car(), t);
    }

    @Override
    protected double doorsAt(double t) {
        RailRun r = this.run();
        return r == null ? 0.0 : r.doors(t);
    }

    @Override
    protected void register() {
        RailService.registerStand(this);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dims, float scale) {
        return passenger instanceof Player ? super.getPassengerAttachmentPoint(passenger, dims, scale) : Vec3.ZERO;
    }
}

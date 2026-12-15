package com.mavmavcat.domkredit.metro;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.MoveFunction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public class MetroStandEntity extends Entity {
    private static final EntityDataAccessor<Integer> TRACK = SynchedEntityData.defineId(MetroStandEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TRAIN = SynchedEntityData.defineId(MetroStandEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CAR = SynchedEntityData.defineId(MetroStandEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> ALONG = SynchedEntityData.defineId(MetroStandEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LAT = SynchedEntityData.defineId(MetroStandEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> WARP = SynchedEntityData.defineId(MetroStandEntity.class, EntityDataSerializers.INT);
    public static final double WALK = 0.2;
    public static final double RUN = 0.28;
    public static MetroStandEntity.Walker clientWalker;
    private final InterpolationHandler schedule = new InterpolationHandler(this);
    private float deltaYaw;
    private boolean placed;
    private boolean predicted;
    private double curA;
    private double curL;
    private double lastA;
    private double lastL;
    private int warp = -1;

    public MetroStandEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvisible(true);
    }

    public void setup(int track, int train, int car) {
        this.entityData.set(TRACK, track);
        this.entityData.set(TRAIN, train);
        this.entityData.set(CAR, car);
    }

    public int track() {
        return this.entityData.get(TRACK);
    }

    public int train() {
        return this.entityData.get(TRAIN);
    }

    public int car() {
        return this.entityData.get(CAR);
    }

    public double along() {
        return this.level().isClientSide() && this.placed ? this.curA : this.entityData.get(ALONG).floatValue();
    }

    public double lat() {
        return this.level().isClientSide() && this.placed ? this.curL : this.entityData.get(LAT).floatValue();
    }

    public void place(double along, double lat) {
        CarLayout lay = this.layout();
        double a = Mth.clamp(along, lay.minA(this.car(), this.cars()), lay.maxA(this.car(), this.cars()));
        double lim = lay.side(a);
        this.entityData.set(ALONG, (float)a);
        this.entityData.set(LAT, (float)Mth.clamp(lat, -lim, lim));
        this.entityData.set(WARP, this.entityData.get(WARP) + 1);
    }

    @Override
    protected void defineSynchedData(Builder builder) {
        builder.define(TRACK, 0);
        builder.define(TRAIN, 0);
        builder.define(CAR, 0);
        builder.define(ALONG, 3.0F);
        builder.define(LAT, 0.5F);
        builder.define(WARP, 0);
    }

    protected MetroLine line() {
        return this.level().isClientSide() ? MetroCarEntity.clientLine.get() : MetroService.line();
    }

    public CarLayout layout() {
        return CarLayout.METRO;
    }

    public int cars() {
        return 5;
    }

    protected boolean valid() {
        MetroLine l = this.line();
        return l != null && this.track() >= 0 && this.track() <= 1 && this.train() < l.tracks[this.track()].trains;
    }

    public MetroLine.Pose poseAt(double t) {
        return this.line().pose(this.track(), this.train(), this.car(), t);
    }

    protected double doorsAt(double t) {
        return this.line().state(this.track(), this.train(), t).doors();
    }

    protected void register() {
        MetroService.registerStand(this);
    }

    public Vec3 floorAt(double along, double lat, double t) {
        MetroLine.Pose p = this.poseAt(t);
        double yaw = Math.toRadians(p.yaw());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double rise = -Math.sin(Math.toRadians(p.pitch())) * along;
        return new Vec3(p.x() + fx * along - fz * lat, p.y() + this.layout().floor + rise, p.z() + fz * along + fx * lat);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.valid()) {
            if (!this.level().isClientSide()) {
                this.ejectPassengers();
                this.discard();
            }
        } else {
            double t = this.time();
            if (!this.level().isClientSide()) {
                if (!this.isVehicle()) {
                    this.discard();
                    return;
                }

                this.register();
                if (this.layout().outside(this.along(), this.lat(), this.doorsOpen(t))) {
                    this.ejectPassengers();
                    this.discard();
                    return;
                }
            } else {
                double sa = this.entityData.get(ALONG).floatValue();
                double sl = this.entityData.get(LAT).floatValue();
                double[] mv = clientWalker == null ? null : clientWalker.move(this);
                if (mv == null) {
                    this.predicted = false;
                    this.curA = sa;
                    this.curL = sl;
                } else {
                    if (!this.predicted || this.warp != this.entityData.get(WARP) || Math.abs(sa - this.curA) > 2.5) {
                        this.curA = sa;
                        this.curL = sl;
                        this.warp = this.entityData.get(WARP);
                    }

                    this.predicted = true;
                    MetroLine.Pose p = this.poseAt(t);
                    double yaw = Math.toRadians(p.yaw());
                    double fx = -Math.sin(yaw);
                    double fz = Math.cos(yaw);
                    double da = mv[0] * fx + mv[1] * fz;
                    double dl = mv[0] * -fz + mv[1] * fx;
                    double[] r = this.layout().step(this.curA, this.curL, da, dl, this.car(), this.cars(), this.doorsOpen(t));
                    double dist = Math.hypot(r[0] - this.curA, r[1] - this.curL);
                    this.curA = r[0];
                    this.curL = r[1];
                    if (dist > 1.0E-5) {
                        clientWalker.moved(this, this.curA, this.curL, dist);
                    }
                }

                if (!this.placed) {
                    this.lastA = this.curA;
                    this.lastL = this.curL;
                }
            }

            MetroLine.Pose pose = this.poseAt(t);
            Vec3 cur = this.floorAt(this.along(), this.lat(), t);
            float before = this.getYRot();
            this.setYRot(pose.yaw());
            this.deltaYaw = this.placed ? Mth.wrapDegrees(pose.yaw() - before) : 0.0F;
            this.setPos(cur.x, cur.y, cur.z);
            if (this.level().isClientSide()) {
                double tp = this.realClock() ? MetroClock.metroPrev(t) : MetroClock.prev(t);
                Vec3 prev = this.floorAt(this.lastA, this.lastL, tp);
                this.xo = prev.x;
                this.yo = prev.y;
                this.zo = prev.z;
                this.yRotO = this.placed ? this.poseAt(tp).yaw() : pose.yaw();
                this.lastA = this.curA;
                this.lastL = this.curL;
            }

            this.placed = true;
        }
    }

    public void walkTo(double along, double lat) {
        if (this.valid() && Double.isFinite(along) && Double.isFinite(lat)) {
            double ca = this.entityData.get(ALONG).floatValue();
            double cl = this.entityData.get(LAT).floatValue();
            double max = 0.56;
            double[] r = this.layout()
                .step(ca, cl, Mth.clamp(along - ca, -max, max), Mth.clamp(lat - cl, -max, max), this.car(), this.cars(), this.doorsOpen(this.time()));
            this.entityData.set(ALONG, (float)r[0]);
            this.entityData.set(LAT, (float)r[1]);
        }
    }

    private boolean doorsOpen(double t) {
        return this.doorsAt(t) > 0.6;
    }

    /** Метро идёт по своим часам (реальное время), электричка (наследник) — по игровому. */
    protected boolean realClock() {
        return true;
    }

    protected double time() {
        long gt = this.level().getGameTime();
        if (this.level().isClientSide()) {
            return this.realClock() ? MetroClock.metroNow(gt) : MetroClock.now(gt);
        } else {
            return this.realClock() ? MetroService.clock(gt) : gt;
        }
    }

    public boolean canExit() {
        return !this.valid() || this.doorsOpen(this.time());
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dims, float scale) {
        return new Vec3(0.0, 0.6, 0.0);
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        super.positionRider(passenger, move);
        if (this.deltaYaw != 0.0F) {
            passenger.setYRot(passenger.getYRot() + this.deltaYaw);
            passenger.setYHeadRot(passenger.getYHeadRot() + this.deltaYaw);
            if (passenger instanceof LivingEntity le) {
                le.yBodyRot = le.yBodyRot + this.deltaYaw;
            }
        }
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().isEmpty();
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (!this.valid()) {
            return super.getDismountLocationForPassenger(passenger);
        }

        CarLayout lay = this.layout();
        double a = this.along();
        double door = lay.inDoor(a) ? a : lay.nearestDoor(a);
        Vec3 at = this.floorAt(door, lay.platformLat, this.time());
        return new Vec3(at.x, at.y + 0.02, at.z);
    }

    public float faceYaw() {
        return this.getYRot() + 90.0F;
    }

    @Override
    public InterpolationHandler getInterpolation() {
        return this.schedule;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        this.setup(in.getIntOr("track", 0), in.getIntOr("train", 0), in.getIntOr("car", 0));
        this.entityData.set(ALONG, in.getFloatOr("along", 3.0F));
        this.entityData.set(LAT, in.getFloatOr("lat", 0.5F));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putInt("track", this.track());
        out.putInt("train", this.train());
        out.putInt("car", this.car());
        out.putFloat("along", this.entityData.get(ALONG));
        out.putFloat("lat", this.entityData.get(LAT));
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    public interface Walker {
        double[] move(MetroStandEntity var1);

        void moved(MetroStandEntity var1, double var2, double var4, double var6);
    }
}

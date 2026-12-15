package com.mavmavcat.domkredit.metro;

import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.item.PhoneItem;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Supplier;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.MoveFunction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class MetroCarEntity extends Entity {
    private static final EntityDataAccessor<Integer> TRACK = SynchedEntityData.defineId(MetroCarEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TRAIN = SynchedEntityData.defineId(MetroCarEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CAR = SynchedEntityData.defineId(MetroCarEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> SEATS = SynchedEntityData.defineId(MetroCarEntity.class, EntityDataSerializers.STRING);
    public static Supplier<MetroLine> clientLine = () -> null;
    public static final float WIDTH = 2.8F;
    public static final float HEIGHT = 3.8F;
    private final InterpolationHandler schedule = new InterpolationHandler(this);
    private float deltaYaw;
    private boolean placed;
    private String seatsCache = "";
    private final Map<Integer, Integer> seatOf = new HashMap<>();
    public int preferSeat = -1;

    public MetroCarEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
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

    public int key() {
        return MetroService.key(this.track(), this.train(), this.car());
    }

    @Override
    protected void defineSynchedData(Builder builder) {
        builder.define(TRACK, 0);
        builder.define(TRAIN, 0);
        builder.define(CAR, 0);
        builder.define(SEATS, "");
    }

    public MetroLine line() {
        return this.level().isClientSide() ? clientLine.get() : MetroService.line();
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

    public double doorsAt(double t) {
        MetroLine l = this.line();
        return l == null ? 0.0 : l.state(this.track(), this.train(), t).doors();
    }

    protected boolean claimed() {
        return MetroService.claim(this);
    }

    public String nextStop() {
        MetroLine l = this.line();
        if (l == null) {
            return "";
        }

        MetroLine.State s = l.state(this.track(), this.train(), this.time());
        return s.station() >= 0 ? l.stations[l.nextStation(this.track(), s.station())].name : "";
    }

    public MetroStandEntity newStand(ServerLevel level) {
        return ModEntities.METRO_STAND.create(level, EntitySpawnReason.TRIGGERED);
    }

    public EntityType<? extends MetroStandEntity> standType() {
        return ModEntities.METRO_STAND;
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

    protected double prevTime(double t) {
        return this.realClock() ? MetroClock.metroPrev(t) : MetroClock.prev(t);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.valid()) {
            if (!this.level().isClientSide()) {
                this.ejectPassengers();
                this.discard();
            }
        } else if (this.level().isClientSide() || this.claimed()) {
            double t = this.time();
            MetroLine.Pose cur = this.poseAt(t);
            float before = this.getYRot();
            this.setYRot(cur.yaw());
            this.setXRot(cur.pitch());
            this.deltaYaw = this.placed ? Mth.wrapDegrees(cur.yaw() - before) : 0.0F;
            this.setPos(cur.x(), cur.y(), cur.z());
            if (this.level().isClientSide()) {
                MetroLine.Pose prev = this.poseAt(this.prevTime(t));
                this.xo = prev.x();
                this.yo = prev.y();
                this.zo = prev.z();
                this.yRotO = this.placed ? prev.yaw() : cur.yaw();
                this.xRotO = prev.pitch();
            }

            this.placed = true;
        }
    }

    public boolean doorsOpen() {
        return this.valid() && this.doorsAt(this.time()) > 0.6;
    }

    public boolean canExit() {
        return !this.valid() || this.doorsOpen();
    }

    @Override
    protected AABB makeBoundingBox(Vec3 pos) {
        double yaw = Math.toRadians(this.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        CarLayout lay = this.layout();
        double hx = Math.abs(fx) * lay.len / 2.0 + Math.abs(fz) * lay.width / 2.0;
        double hz = Math.abs(fz) * lay.len / 2.0 + Math.abs(fx) * lay.width / 2.0;
        return new AABB(pos.x - hx, pos.y + 0.3, pos.z - hz, pos.x + hx, pos.y + 3.8F, pos.z + hz);
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 48400.0;
    }

    private static boolean usesItem(Player player) {
        return player.getMainHandItem().getItem() instanceof PhoneItem;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && !player.isSecondaryUseActive() && !usesItem(player)) {
            if (player instanceof ServerPlayer sp) {
                double[] t = this.lookTarget(player);
                TrainBoarding.board(sp, this, t[0], t[1]);
            }

            return InteractionResult.SUCCESS;
        } else {
            return InteractionResult.PASS;
        }
    }

    @Override
    public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && !player.isSecondaryUseActive() && !usesItem(player)) {
            if (player instanceof ServerPlayer sp) {
                double[] t = this.lookTarget(player);
                if (Double.isNaN(t[0])) {
                    double[] a = this.axes();
                    t[0] = hit.x * a[0] + hit.z * a[1];
                }

                TrainBoarding.board(sp, this, t[0], t[1]);
            }

            return InteractionResult.SUCCESS;
        } else {
            return InteractionResult.PASS;
        }
    }

    public double[] lookTarget(Player player) {
        CarLayout lay = this.layout();
        double seatFront = lay.seatFront;
        double seatTop = lay.seatTop;
        double seatFoot = lay.floor;
        double[] a = this.axes();
        Vec3 e = player.getEyePosition().subtract(this.position());
        Vec3 d = player.getViewVector(1.0F);
        double ea = e.x * a[0] + e.z * a[1];
        double el = e.x * a[2] + e.z * a[3];
        double da = d.x * a[0] + d.z * a[1];
        double dl = d.x * a[2] + d.z * a[3];
        double best = Double.MAX_VALUE;
        if (d.y < -0.001) {
            double t = (seatTop - e.y) / d.y;
            double l = Math.abs(el + dl * t);
            if (t > 0.0 && l >= seatFront && l <= lay.seatWall) {
                best = t;
            }
        }

        if (Math.abs(dl) > 0.001) {
            double side = Math.signum(dl);

            for (double[] face : new double[][]{{seatFront, seatFoot, seatTop}, {lay.seatBack, seatTop, lay.backTop}}) {
                double t = (side * face[0] - el) / dl;
                double y = e.y + d.y * t;
                if (t > 0.0 && t < best && y >= face[1] && y <= face[2]) {
                    best = t;
                }
            }

            if (best == Double.MAX_VALUE) {
                double t = (side * (seatFront + 0.05) - el) / dl;
                if (t > 0.0) {
                    best = t;
                }
            }
        }

        if (best == Double.MAX_VALUE && d.y < -0.001) {
            double t = (seatFoot - e.y) / d.y;
            if (t > 0.0) {
                best = t;
            }
        }

        return best > 5.0 ? new double[]{Double.NaN, 0.0} : new double[]{ea + da * best, el + dl * best};
    }

    public int seatNear(double along, double lat) {
        Set<Integer> taken = new HashSet<>(this.seats().values());
        double[][] seat = this.layout().seats;
        int best = -1;
        double bd = Double.MAX_VALUE;

        for (int i = 0; i < seat.length; i++) {
            if (!taken.contains(i)) {
                double d = Math.abs(seat[i][0] - along) + (Math.signum(lat) != seat[i][1] && !(Math.abs(lat) < 0.3) ? 2.5 : 0.0);
                if (d < bd) {
                    bd = d;
                    best = i;
                }
            }
        }

        return best;
    }

    public int freeSeats() {
        return this.layout().seats.length - this.getPassengers().size();
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().size() < this.layout().seats.length;
    }

    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (!this.level().isClientSide()) {
            Map<Integer, Integer> map = this.seats();
            Set<Integer> taken = new HashSet<>(map.values());
            int n = this.layout().seats.length;
            int seat = this.preferSeat >= 0 && this.preferSeat < n && !taken.contains(this.preferSeat) ? this.preferSeat : 0;
            this.preferSeat = -1;

            while (taken.contains(seat) && seat < n - 1) {
                seat++;
            }

            map.put(passenger.getId(), seat);
            this.writeSeats(map);
        }
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!this.level().isClientSide()) {
            Map<Integer, Integer> map = this.seats();
            map.remove(passenger.getId());
            this.writeSeats(map);
        }
    }

    private Map<Integer, Integer> seats() {
        String s = this.entityData.get(SEATS);
        if (!s.equals(this.seatsCache)) {
            this.seatOf.clear();

            for (String part : s.split(";")) {
                int eq = part.indexOf(61);
                if (eq > 0) {
                    try {
                        this.seatOf.put(Integer.parseInt(part.substring(0, eq)), Integer.parseInt(part.substring(eq + 1)));
                    } catch (NumberFormatException var8) {
                    }
                }
            }

            this.seatsCache = s;
        }

        return new HashMap<>(this.seatOf);
    }

    private void writeSeats(Map<Integer, Integer> map) {
        StringBuilder sb = new StringBuilder();

        for (Entry<Integer, Integer> e : map.entrySet()) {
            if (sb.length() > 0) {
                sb.append(';');
            }

            sb.append(e.getKey()).append('=').append(e.getValue());
        }

        this.entityData.set(SEATS, sb.toString());
    }

    public double[] seatOf(Entity passenger) {
        Integer s = this.seats().get(passenger.getId());
        int idx = s == null ? Math.max(0, this.getPassengers().indexOf(passenger)) : s;
        double[][] seat = this.layout().seats;
        return seat[Math.min(seat.length - 1, idx)];
    }

    public double[] axes() {
        double yaw = Math.toRadians(this.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        return new double[]{fx, fz, -fz, fx};
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dims, float scale) {
        double[] seat = this.seatOf(passenger);
        double[] a = this.axes();
        double along = seat[0];
        double lat = seat[1] * this.layout().seatLat;
        double rise = -Math.sin(Math.toRadians(this.getXRot())) * along;
        return new Vec3(a[0] * along + a[2] * lat, this.layout().seatY + rise, a[1] * along + a[3] * lat);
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

    public float seatYaw(Entity passenger) {
        double[] seat = this.seatOf(passenger);
        return seat.length > 2 ? this.getYRot() + (float)seat[2] : this.getYRot() + (seat[1] > 0.0 ? -90 : 90);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        double[] seat = this.seatOf(passenger);
        double[] a = this.axes();
        double door = this.layout().nearestDoor(seat[0]);
        double side = this.layout().platformLat;
        return new Vec3(this.getX() + a[0] * door + a[2] * side, this.getY() + 1.02, this.getZ() + a[1] * door + a[3] * side);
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
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putInt("track", this.track());
        out.putInt("train", this.train());
        out.putInt("car", this.car());
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}

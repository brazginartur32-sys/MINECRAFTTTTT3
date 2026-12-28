package com.mavmavcat.domkredit.entity;

import java.util.List;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Невидимая «рука конвоя»: пока игрок на ней, он сам не ходит — его кладут, поднимают, ведут по точкам и сажают на стул.
 * Позу (руки за голову, лёжа, в наручниках) по полю MODE рисует клиент.
 */
public class EscortEntity extends Entity {
    /** Просто стоит. */
    public static final int STAND = 0;
    /** Руки за голову. */
    public static final int HANDS = 1;
    /** Лицом вниз на земле. */
    public static final int DOWN = 2;
    /** Стоит или идёт, руки за спиной. */
    public static final int CUFFED = 3;
    /** Сидит. */
    public static final int SIT = 4;
    /** На коленях, руки за голову. */
    public static final int KNEEL = 5;
    /** Сидит свободно: на стуле, на лавке, на койке. */
    public static final int REST = 6;
    /** Сидит и ест. */
    public static final int EAT = 7;
    public static final int PUSHUP = 8;
    /** Лежит на спине: койка медчасти, носилки, нокаут. */
    public static final int LIE = 9;
    /** Стоит, руки в стороны: обыск. */
    public static final int SPREAD = 10;
    public static final int PULLUP = 11;
    /** Стоит в строю, руки за спиной, без наручников. */
    public static final int LINE = 12;
    /** Присел, закрыл голову руками. */
    public static final int COWER = 13;
    /** Метёт, копает, перевязывает — работает руками. */
    public static final int WORK = 14;

    /** Лицом вниз, руки на затылке: ещё без наручников. */
    public static final int PRONE = 15;
    /** За столом, руки сцеплены: борются, вы одолеваете, вас одолевают. */
    public static final int ARM = 16;
    public static final int ARM_UP = 17;
    public static final int ARM_DOWN = 18;
    /** Зарядка: прыжки и приседания. */
    public static final int JACK = 19;
    public static final int SQUAT = 20;
    /** «Ласточка»: согнут пополам, скованные руки задраны за спиной; так и ведут. */
    public static final int BENT = 21;
    /** Лицом на капот (на стол, на лавку): руки ещё врозь. */
    public static final int HOOD = 22;
    /** То же, руки уже в наручниках за спиной. */
    public static final int HOODED = 23;
    /** Лицом к стене, ладони на стене над головой, ноги врозь. */
    public static final int WALL = 24;
    /** Рука заломлена за спину, перегнулся вперёд от боли. */
    public static final int LOCK = 25;
    /** Летит через бедро: ногами вверх, спиной вниз. */
    public static final int THROWN = 26;
    /** Тащат под мышки: ноги волочатся, голова упала. */
    public static final int DRAG = 27;
    /** Бежит, а двое держат его за локти: корпус вперёд, ноги еле успевают. */
    public static final int RUSH = 28;
    /** Последняя поза: для витрины в проверке. */
    public static final int LAST = RUSH;

    public static boolean arm(int m) {
        return m >= ARM && m <= ARM_DOWN;
    }

    /** Лежит: −1 — лицом вниз, 1 — на спине, 0 — нет. */
    public static int lying(int m) {
        return m == DOWN || m == PRONE || m == PUSHUP ? -1 : m == LIE ? 1 : 0;
    }

    private int modeNow;
    private int modeWas;
    private int modeAt;

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MODE.equals(key) && this.mode() != this.modeNow) {
            this.modeWas = this.modeNow;
            this.modeNow = this.mode();
            this.modeAt = this.tickCount;
        }
    }

    public int modeWas() {
        return this.modeWas;
    }

    public float modeEase(float partial) {
        return Mth.clamp((this.tickCount - this.modeAt + partial) / (this.modeNow == THROWN ? 9.0F : 7.0F), 0.0F, 1.0F);
    }

    /** Согнут пополам: голова ниже плеч стоящего. */
    public static boolean bent(int m) {
        return m == BENT || m == HOOD || m == HOODED || m == LOCK;
    }

    /** На запястьях наручники. */
    public static boolean cuffed(int m) {
        return m == CUFFED || m == SIT || m == DOWN || m == BENT || m == HOODED;
    }

    /** Сидит: точка опоры ниже. */
    public static boolean seated(int m) {
        return m == SIT || m == REST || m == EAT || arm(m);
    }
    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(EscortEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> MOVING = SynchedEntityData.defineId(EscortEntity.class, EntityDataSerializers.BOOLEAN);
    private final InterpolationHandler smooth = new InterpolationHandler(this, 3);
    private List<Vec3> way = List.of();
    private int at;
    private double speed = 0.12;
    private int empty;
    private int steered;

    public EscortEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvisible(true);
    }

    @Override
    protected void defineSynchedData(Builder builder) {
        builder.define(MODE, 0);
        builder.define(MOVING, false);
    }

    public int mode() {
        return this.entityData.get(MODE);
    }

    public void mode(int m) {
        this.entityData.set(MODE, m);
    }

    public boolean moving() {
        return this.entityData.get(MOVING);
    }

    /** Повести по точкам (ноги), блоков за тик. */
    public void lead(List<Vec3> points, double speed) {
        this.way = List.copyOf(points);
        this.at = 0;
        this.speed = speed;
    }

    public void stop() {
        this.way = List.of();
        this.at = 0;
        this.entityData.set(MOVING, false);
    }

    public boolean arrived() {
        return this.at >= this.way.size();
    }

    public Vec3 goal() {
        return this.way.isEmpty() ? this.position() : this.way.get(this.way.size() - 1);
    }

    /** Последние точки пути не нужны — сразу на место. */
    public void finish() {
        if (!this.way.isEmpty()) {
            Vec3 g = this.goal();
            this.at = this.way.size();
            this.setPos(g);
        }

        this.entityData.set(MOVING, false);
    }

    /** Сцена ведёт сама: место, взгляд, идёт ли. */
    public void place(Vec3 p, float yaw, boolean moving) {
        this.way = List.of();
        this.at = 0;
        this.setPos(p);
        this.setYRot(this.getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - this.getYRot()), -16.0F, 16.0F));
        this.steered = 2;
        this.entityData.set(MOVING, moving);
    }

    public void face(float yaw) {
        this.setYRot(yaw);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            this.smooth.interpolate();
            return;
        }

        // остался без задержанного — исчезает сам
        this.empty = this.isVehicle() ? 0 : this.empty + 1;
        if (this.empty > 100) {
            this.discard();
            return;
        }

        double left = this.speed;
        boolean moved = false;
        while (left > 1.0E-4 && this.at < this.way.size()) {
            Vec3 g = this.way.get(this.at);
            Vec3 d = g.subtract(this.position());
            double flat = Math.hypot(d.x, d.z);
            double len = Math.max(flat, Math.abs(d.y) * 0.7);
            if (len <= left) {
                this.setPos(g);
                this.at++;
                left -= len;
            } else {
                double k = left / len;
                this.setPos(this.getX() + d.x * k, this.getY() + d.y * k, this.getZ() + d.z * k);
                left = 0.0;
            }

            if (flat > 0.05) {
                float want = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
                this.setYRot(this.getYRot() + Mth.clamp(Mth.wrapDegrees(want - this.getYRot()), -14.0F, 14.0F));
            }

            moved = true;
        }

        if (this.steered > 0) {
            this.steered--;
        } else {
            this.entityData.set(MOVING, moved);
        }
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dims, float scale) {
        // точка «сиденья» у стоящего на 0,6 выше ног, у лежащего — прямо у земли
        int m = this.mode();
        double low = seated(m) ? 0.1 : m == KNEEL ? 0.3 : m == COWER ? 0.25 : m == DRAG ? 0.12 : 0.0;
        return new Vec3(0.0, passenger.getVehicleAttachmentPoint(this).y - low, 0.0);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().isEmpty();
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return this.position();
    }

    @Override
    public InterpolationHandler getInterpolation() {
        return this.smooth;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}

package com.mavmavcat.domkredit.entity;

import java.util.List;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Машина патруля: едет точно по заданной линии (дорога или ровная земля), впереди двое полицейских, сзади — задержанный. */
public class PatrolCarEntity extends Mob {
    private static final EntityDataAccessor<Boolean> SIREN = SynchedEntityData.defineId(PatrolCarEntity.class, EntityDataSerializers.BOOLEAN);
    /** 0 — патруль, 1 — гражданская: хлебный фургон, попутка, друг; 2 — фургон группы захвата. */
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(PatrolCarEntity.class, EntityDataSerializers.INT);
    private List<Vec3> way = List.of();
    private double[] mark = new double[0];
    private double done;
    private double now;
    private double top = 0.65;
    /** Разгоняться и тормозить у конца линии (false — исчезнуть за кадром на полном ходу). */
    private boolean brake = true;
    private int idle;
    /** За кем закреплена: сцена сама убирает машину, а забытая уезжает через две минуты. */
    public int ttl = 2400;

    public PatrolCarEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvulnerable(true);
        this.setNoAi(true);
    }

    @Override
    protected void defineSynchedData(Builder b) {
        super.defineSynchedData(b);
        b.define(SIREN, false);
        b.define(LOOK, 0);
    }

    public int look() {
        return this.entityData.get(LOOK);
    }

    public void look(int kind) {
        this.entityData.set(LOOK, kind);
    }

    public boolean siren() {
        return this.entityData.get(SIREN);
    }

    public void siren(boolean on) {
        this.entityData.set(SIREN, on);
    }

    /** Ехать по линии: точки — середина днища, top — блоков за тик. */
    public void drive(List<Vec3> line, double top, boolean brake) {
        List<Vec3> l = new java.util.ArrayList<>(line);
        if (this.tickCount > 0 && !l.isEmpty() && l.get(0).distanceToSqr(this.position()) < 200.0) {
            // разворот с места: плавно выезжает на линию
            l.add(0, this.position());
        }

        this.way = List.copyOf(l);
        this.mark = new double[this.way.size()];
        for (int i = 1; i < this.mark.length; i++) {
            this.mark[i] = this.mark[i - 1] + this.way.get(i).distanceTo(this.way.get(i - 1));
        }

        this.done = 0.0;
        this.top = top;
        this.brake = brake;
        this.now = brake ? Math.max(this.now, 0.05) : this.now;
        if (this.way.size() > 1 && this.tickCount == 0) {
            this.place(0.0, true);
        }
    }

    /** Поставить на место и развернуть. */
    public void park(Vec3 at, float yaw) {
        this.way = List.of();
        this.mark = new double[0];
        this.now = 0.0;
        this.snapTo(at.x, at.y, at.z, yaw, 0.0F);
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
    }

    /** Место у борта: где выходит задержанный (или полицейский — с другой стороны). */
    public Vec3 beside(boolean cop, double back) {
        return new Vec3(cop ? 1.7 : -1.7, 0.0, back).yRot(-this.getYRot() * (float) (Math.PI / 180.0)).add(this.position());
    }

    /** Где встать, чтобы лечь грудью на капот: 0 — слева, 1 — справа, 2 — спереди. */
    public Vec3 hood(int k) {
        Vec3 v = k == 2 ? new Vec3(0.0, 0.0, 2.05) : new Vec3(k == 0 ? 1.18 : -1.18, 0.0, 1.05);
        return v.yRot(-this.getYRot() * (float) (Math.PI / 180.0)).add(this.position());
    }

    public float hoodYaw(int k) {
        return this.getYRot() + (k == 2 ? 180.0F : k == 0 ? 90.0F : -90.0F);
    }

    /** Точка внутри кузова (с запасом). */
    public boolean inside(Vec3 p, double gap) {
        Vec3 v = p.subtract(this.position()).yRot(this.getYRot() * (float) (Math.PI / 180.0));
        return Math.abs(v.x) < 0.86 + gap && v.z > -1.7 - gap && v.z < 1.7 + gap;
    }

    public boolean arrived() {
        return this.mark.length < 2 || this.done >= this.mark[this.mark.length - 1] - 0.02;
    }

    public double left() {
        return this.mark.length < 2 ? 0.0 : this.mark[this.mark.length - 1] - this.done;
    }

    private Vec3 at(double s) {
        int n = this.mark.length;
        if (s <= 0.0) {
            return this.way.get(0);
        }

        if (s >= this.mark[n - 1]) {
            return this.way.get(n - 1);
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

        double len = Math.max(1.0E-6, this.mark[hi] - this.mark[lo]);
        return this.way.get(lo).lerp(this.way.get(hi), (s - this.mark[lo]) / len);
    }

    private void place(double s, boolean snap) {
        Vec3 p = this.at(s);
        double end = this.mark[this.mark.length - 1];
        // смотрит туда, куда едет: от точки за собой к точке перед собой
        Vec3 a = this.at(Math.max(0.0, Math.min(end - 3.0, s - 1.2)));
        Vec3 b = this.at(Math.min(end, Math.max(3.0, s + 1.8)));
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        if (dx * dx + dz * dz > 1.0E-4) {
            float want = (float)Math.toDegrees(Math.atan2(-dx, dz));
            float yaw = snap ? want : this.getYRot() + Mth.clamp(Mth.wrapDegrees(want - this.getYRot()), -9.0F, 9.0F);
            this.setYRot(yaw);
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
        }

        if (snap) {
            this.snapTo(p.x, p.y, p.z, this.getYRot(), 0.0F);
        } else {
            this.setPos(p);
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }

        if (--this.ttl <= 0) {
            for (Entity e : List.copyOf(this.getPassengers())) {
                // уехали вместе с машиной
                if (e instanceof ModNpc) {
                    e.discard();
                }
            }

            this.ejectPassengers();
            this.discard();
            return;
        }

        if (!this.arrived()) {
            double left = this.left();
            double want = this.brake ? Math.min(this.top, Math.max(0.05, left * 0.09)) : this.top;
            this.now += Mth.clamp(want - this.now, -0.06, 0.03);
            this.done = Math.min(this.mark[this.mark.length - 1], this.done + this.now);
            this.place(this.done, false);
            if (this.tickCount % 7 == 0) {
                sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.MINECART_RIDING, SoundSource.NEUTRAL, 0.12F, 0.7F);
            }
        } else {
            this.now = 0.0;
        }

        if (this.siren() && this.tickCount % 9 == 0) {
            // «виу-виу»: два тона по очереди
            float pitch = this.tickCount / 9 % 2 == 0 ? 0.84F : 1.12F;
            sl.playSound(null, this.getX(), this.getY() + 1.6, this.getZ(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, this.arrived() ? 0.5F : 1.6F, pitch);
        }
    }

    @Override
    public void travel(Vec3 input) {
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().size() < 4;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    /** Первый полицейский — за рулём, второй — рядом, задержанные — сзади. Полицейские без ног в салоне сидят ниже. */
    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dims, float scale) {
        int cops = 0;
        int others = 0;
        for (Entity e : this.getPassengers()) {
            if (e == passenger) {
                break;
            }

            if (e instanceof ModNpc) {
                cops++;
            } else {
                others++;
            }
        }

        Vec3 seat = passenger instanceof ModNpc ? new Vec3(cops == 0 ? 0.34 : -0.34, -0.42, -0.1) : new Vec3(others == 0 ? -0.36 : 0.36, 0.45, -0.68);
        return seat.yRot(-this.getYRot() * (float) (Math.PI / 180.0));
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        double side = passenger instanceof Player ? -1.7 : 1.7;
        Vec3 out = new Vec3(side, 0.0, -0.4).yRot(-this.getYRot() * (float) (Math.PI / 180.0)).add(this.position());
        return new Vec3(out.x, this.getY() + 0.05, out.z);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return null;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return InteractionResult.PASS;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}

package com.mavmavcat.domkredit.car;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.power.Battery;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public class CarEntity extends Mob {
    public final CarType type;
    private UUID owner;
    private int carId = -1;
    private int token;
    private float speed;
    /** Плавный руль: ввод (джойстик/кнопки) доводится до цели за несколько тиков, без рывков. */
    private float steerNow;
    /** На сколько повернулась машина за тик — на столько же поворачиваем взгляд водителя (как в лодке). */
    private float turnDelta;
    private final Drive.Climb climb = new Drive.Climb();
    /** В держателе на панели стоит телефон водителя и заряжается от провода машины. */
    private static final EntityDataAccessor<Boolean> CHARGING = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);

    public CarEntity(EntityType<? extends Mob> entityType, Level level, CarType type) {
        super(entityType, level);
        this.type = type;
        this.setPersistenceRequired();
    }

    public static Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 2.0)
            .add(Attributes.MOVEMENT_SPEED, 0.1)
            .add(Attributes.STEP_HEIGHT, 0.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CHARGING, false);
    }

    public boolean charging() {
        return this.entityData.get(CHARGING);
    }

    public void setCharging(boolean on) {
        if (this.charging() != on) {
            this.entityData.set(CHARGING, on);
        }
    }

    public void setOwner(UUID owner, int carId, int token) {
        this.owner = owner;
        this.carId = carId;
        this.token = token;
    }

    public int carId() {
        return this.carId;
    }

    public float speed() {
        return this.speed;
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return this.getFirstPassenger() instanceof Player p ? p : null;
    }

    @Override
    protected void tickRidden(Player player, Vec3 input) {
        super.tickRidden(player, input);
        if (this.isLocalInstanceAuthoritative()) {
            float forward = player.zza;
            float target = Mth.clamp(player.xxa, -1.0F, 1.0F);
            // Джойстик и кнопки дают только «влево/прямо/вправо» — сглаживаем, чтобы машину не дёргало.
            this.steerNow += Mth.clamp(target - this.steerNow, -0.25F, 0.25F);
            if (Math.abs(this.steerNow) < 0.01F && target == 0.0F) {
                this.steerNow = 0.0F;
            }

            float steer = this.steerNow;
            float max = this.type.maxSpeed * Drive.surface(this);
            if (forward > 0.0F) {
                this.speed = this.speed > max ? Math.max(max, this.speed - this.type.accel * 1.5F) : Math.min(max, this.speed + this.type.accel);
            } else if (forward < 0.0F) {
                this.speed = this.speed > 0.02F ? this.speed - this.type.accel * 2.5F : Math.max(-max * 0.35F, this.speed - this.type.accel);
            } else {
                this.speed *= 0.975F;
                if (Math.abs(this.speed) < 0.005F) {
                    this.speed = 0.0F;
                }
            }

            if (this.isInWater()) {
                this.speed *= 0.85F;
            }

            if (this.horizontalCollision && Math.abs(this.speed) > 0.3F && !this.climb.active()) {
                this.speed *= 0.4F;
                this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.3F, 1.5F, false);
            }

            float grip = Mth.clamp(Math.abs(this.speed) / (this.type.maxSpeed * 0.35F), 0.0F, 1.0F);
            // На большой скорости руль чуть мягче — легче держать трассу пальцем.
            float soft = 1.0F - 0.35F * Mth.clamp((Math.abs(this.speed) - this.type.maxSpeed * 0.5F) / (this.type.maxSpeed * 0.5F), 0.0F, 1.0F);
            float yaw = this.getYRot() - steer * this.type.turn * grip * soft * Math.signum(this.speed == 0.0F ? 1.0F : this.speed);
            this.turnDelta = Mth.wrapDegrees(yaw - this.getYRot());
            this.setYRot(yaw);
            this.yRotO = yaw;
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
            if (this.tickCount % 4 == 0) {
                int kmh = Math.round(Math.abs(this.speed) * 20.0F * 3.6F);
                String charge = "";
                if (this.charging()) {
                    ItemStack phone = phoneOf(player);
                    if (!phone.isEmpty()) {
                        int pct = Battery.percent(phone);
                        charge = pct >= 100 ? " · ⚡ телефон 100%" : " · ⚡ заряжается " + pct + "%";
                    }
                }

                player.displayClientMessage(
                    Component.literal(this.type.title + " · " + kmh + " км/ч" + (this.speed < -0.01F ? " (задний ход)" : "") + charge)
                        .withStyle(ChatFormatting.WHITE),
                    true
                );
            }

            if (Math.abs(this.speed) > 0.05F && this.tickCount % 6 == 0) {
                this.level()
                    .playLocalSound(
                        this.getX(),
                        this.getY(),
                        this.getZ(),
                        SoundEvents.MINECART_RIDING,
                        SoundSource.NEUTRAL,
                        0.15F,
                        0.5F + Math.abs(this.speed) / this.type.maxSpeed * 0.8F,
                        false
                    );
            }
        }
    }

    /** Взгляд водителя поворачивается вместе с машиной — как в лодке: на телефоне не нужно доворачивать камеру пальцем. */
    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        super.positionRider(passenger, move);
        if (passenger == this.getControllingPassenger() && this.turnDelta != 0.0F) {
            passenger.setYRot(passenger.getYRot() + this.turnDelta);
            passenger.setYHeadRot(passenger.getYHeadRot() + this.turnDelta);
            if (passenger instanceof LivingEntity le) {
                le.yBodyRot += this.turnDelta;
            }

            this.turnDelta = 0.0F;
        }
    }

    /** Телефон водителя для зарядки: тот, что в руке, иначе первый в инвентаре. */
    public static ItemStack phoneOf(Player p) {
        if (Battery.isPhone(p.getMainHandItem())) {
            return p.getMainHandItem();
        }

        if (Battery.isPhone(p.getOffhandItem())) {
            return p.getOffhandItem();
        }

        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (Battery.isPhone(s)) {
                return s;
            }
        }

        return ItemStack.EMPTY;
    }

    @Override
    public void travel(Vec3 input) {
        super.travel(input);
        if (Math.abs(this.speed) > 0.02F) {
            float yaw = this.getYRot() * (float) (Math.PI / 180.0);
            float sign = Math.signum(this.speed);
            this.climb.start(this, -Mth.sin(yaw) * sign, Mth.cos(yaw) * sign, this.speed);
        }

        this.climb.tick(this);
    }

    @Override
    public void jumpFromGround() {
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 input) {
        return new Vec3(0.0, 0.0, this.speed >= 0.0F ? 1.0 : -1.0);
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        return Math.abs(this.speed) * 0.4545F;
    }

    @Override
    public void tick() {
        super.tick();
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();
        if (!this.isVehicle()) {
            this.speed = 0.0F;
            this.steerNow = 0.0F;
        }

        if (this.level() instanceof ServerLevel) {
            this.setCharging(this.getControllingPassenger() instanceof Player p && !phoneOf(p).isEmpty());
        }

        if (this.level() instanceof ServerLevel && this.tickCount % 40 == 0 && this.carId >= 0) {
            BankData.OwnedCar rec = BankData.get(this.level().getServer()).car(this.carId);
            if (rec != null && rec.parked && rec.token == this.token) {
                if (!rec.lastPos.equals(this.blockPosition())) {
                    rec.lastPos = this.blockPosition();
                    BankData.get(this.level().getServer()).setDirty();
                }
            } else {
                this.ejectPassengers();
                this.discard();
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        ServerPlayer sp = (ServerPlayer)player;
        boolean mine = this.owner == null || this.owner.equals(player.getUUID());
        if (!mine) {
            ModChat.send(sp, BankService.bank("Это чужая машина. Угон — не наш метод."));
            return InteractionResult.FAIL;
        }

        if (player.isSecondaryUseActive() && player.getItemInHand(hand).isEmpty()) {
            this.pickUp(sp);
            return InteractionResult.SUCCESS;
        }

        if (!this.isVehicle()) {
            player.startRiding(this);
            ModChat.send(
                sp,
                Component.literal(
                        "Джойстик (или W/S/A/D): вперёд — газ, назад — тормоз и задний ход, вбок — руль; можно сразу по диагонали. "
                            + "Выйти — Shift (◇). Вид сзади — F5. Телефон сам заряжается от провода машины."
                    )
                    .withStyle(ChatFormatting.GRAY)
            );
        }

        return InteractionResult.SUCCESS;
    }

    private void pickUp(ServerPlayer p) {
        BankData data = BankData.get(p.level().getServer());
        BankData.OwnedCar rec = data.car(this.carId);
        if (rec != null) {
            rec.parked = false;
            data.setDirty();
            BankService.give(p, CarKeysItem.create(rec, this.type));
        }

        ((ServerLevel)this.level()).sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.5, this.getZ(), 12, 0.8, 0.4, 0.8, 0.02);
        this.level().playSound(null, this.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.NEUTRAL, 1.0F, 1.0F);
        ModChat.send(p, BankService.bank("Машина отправлена в гараж. Ключи — в инвентаре."));
        this.discard();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? super.hurtServer(level, source, amount) : false;
    }

    @Override
    public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putString("carOwner", this.owner == null ? "" : this.owner.toString());
        out.putInt("carId", this.carId);
        out.putInt("carToken", this.token);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        String o = in.getStringOr("carOwner", "");

        try {
            this.owner = o.isEmpty() ? null : UUID.fromString(o);
        } catch (IllegalArgumentException e) {
            this.owner = null;
        }

        this.carId = in.getIntOr("carId", -1);
        this.token = in.getIntOr("carToken", 0);
    }
}

package com.mavmavcat.domkredit.taxi;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.car.Drive;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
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
import net.minecraft.world.phys.Vec3;

public class TaxiEntity extends Mob {
    private int mode;
    private Vec3 goal;
    private int leaveTicks;
    private int stuckTicks;
    private int turns;
    private final Drive.Climb climb = new Drive.Climb();
    private UUID rider;
    private int rideId = -1;

    public TaxiEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
    }

    public static Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 2.0)
            .add(Attributes.MOVEMENT_SPEED, 0.25)
            .add(Attributes.STEP_HEIGHT, 0.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
            .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    void setup(int rideId, UUID rider) {
        this.rideId = rideId;
        this.rider = rider;
    }

    public int rideId() {
        return this.rideId;
    }

    void driveTo(Vec3 target) {
        this.goal = target;
        this.mode = 1;
        this.stuckTicks = 0;
    }

    void leave(Vec3 away) {
        this.goal = away;
        this.mode = 2;
        this.leaveTicks = 0;
        this.stuckTicks = 0;
        this.rider = null;
    }

    boolean arrived() {
        return this.mode == 0;
    }

    boolean leaving() {
        return this.mode == 2;
    }

    @Override
    public void tick() {
        super.tick();
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();
        if (this.level() instanceof ServerLevel sl) {
            if (this.mode != 0 && this.goal != null) {
                double dx = this.goal.x - this.getX();
                double dz = this.goal.z - this.getZ();
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (this.mode == 2) {
                    this.leaveTicks++;
                    if (this.stuckTicks > 20 && this.turns < 3) {
                        this.turns++;
                        this.stuckTicks = 0;
                        this.goal = TaxiService.awayPoint(sl, this);
                    }

                    if (dist < 2.0 || this.leaveTicks > 240 || this.stuckTicks > 30) {
                        this.discard();
                        return;
                    }
                } else if (dist < 1.2 || this.stuckTicks > 60) {
                    this.mode = 0;
                    this.halt();
                    this.setDeltaMovement(Vec3.ZERO);
                    return;
                }

                double speed = (this.mode == 2 ? Math.min(1.8, 0.9 + this.leaveTicks / 30.0) : Math.max(0.8, Math.min(1.6, dist / 6.0)))
                    * Drive.surface(this)
                    / 0.8;
                this.getMoveControl().setWantedPosition(this.goal.x, this.goal.y, this.goal.z, speed);
                this.stuckTicks = this.getDeltaMovement().horizontalDistanceSqr() < 4.0E-4 && this.tickCount > 10 ? this.stuckTicks + 1 : 0;
                if (this.tickCount % 8 == 0) {
                    sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.MINECART_RIDING, SoundSource.NEUTRAL, 0.12F, 0.7F);
                }
            } else {
                this.halt();
            }
        }
    }

    @Override
    public void travel(Vec3 input) {
        super.travel(input);
        if (this.mode != 0 && this.goal != null) {
            this.climb.start(this, this.goal.x - this.getX(), this.goal.z - this.getZ(), Math.sqrt(this.getDeltaMovement().horizontalDistanceSqr()));
        }

        this.climb.tick(this);
    }

    @Override
    public void jumpFromGround() {
    }

    private void halt() {
        this.getMoveControl().setWantedPosition(this.getX(), this.getY(), this.getZ(), 0.0);
        this.setZza(0.0F);
    }

    void honk() {
        this.level().playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 1.2F, 0.7F);
        this.level().playSound(null, this.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 1.2F, 0.9F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        ServerPlayer sp = (ServerPlayer)player;
        if (this.rider != null && this.rider.equals(sp.getUUID()) && this.mode != 2) {
            if (!this.isVehicle() && this.mode == 0) {
                sp.startRiding(this);
                TaxiService.boarded(sp, this);
            } else if (this.mode == 1) {
                sp.displayClientMessage(Component.literal("Такси ещё паркуется…").withStyle(ChatFormatting.YELLOW), true);
            }

            return InteractionResult.SUCCESS;
        } else {
            ModChat.send(sp, TaxiService.tag("Это такси уже занято. Своё можно вызвать в телефоне — приложение «Такси»."));
            return InteractionResult.FAIL;
        }
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return null;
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
    public boolean shouldBeSaved() {
        return false;
    }

    void vanish() {
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.5, this.getZ(), 10, 0.8, 0.3, 0.8, 0.02);
        }

        this.ejectPassengers();
        this.discard();
    }
}

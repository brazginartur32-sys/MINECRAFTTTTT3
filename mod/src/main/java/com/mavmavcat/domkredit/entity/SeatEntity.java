package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.ModEntities;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Plane;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class SeatEntity extends Entity {
    public SeatEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvisible(true);
    }

    public static boolean canSit(BlockState s) {
        if (s.getBlock() instanceof StairBlock) {
            return s.getValue(BlockStateProperties.HALF) == Half.BOTTOM;
        } else {
            return s.getBlock() instanceof SlabBlock ? s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM : false;
        }
    }

    public static boolean isBath(BlockState s) {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("_bath");
    }

    public static void sitInBath(ServerPlayer p, BlockPos pos) {
        ServerLevel sl = p.level();
        BlockState s = sl.getBlockState(pos);
        if (isBath(s) && !p.isPassenger() && !p.isSpectator() && p.isAlive() && !(p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 36.0)
            )
         {
            BlockPos other = null;

            for (Direction d : Plane.HORIZONTAL) {
                if (isBath(sl.getBlockState(pos.relative(d)))) {
                    other = pos.relative(d);
                    break;
                }
            }

            BlockPos head = pos;
            BlockPos foot = other != null ? other : pos;
            if (other != null && part(sl.getBlockState(other)).equals("head")) {
                head = other;
                foot = pos;
            }

            double x = (head.getX() + foot.getX()) / 2.0 + 0.5 + (head.getX() - foot.getX()) * 0.3;
            double z = (head.getZ() + foot.getZ()) / 2.0 + 0.5 + (head.getZ() - foot.getZ()) * 0.3;
            if (sl.getEntitiesOfClass(SeatEntity.class, new AABB(x - 0.4, pos.getY(), z - 0.4, x + 0.4, pos.getY() + 1, z + 0.4)).isEmpty()) {
                SeatEntity seat = ModEntities.SEAT.create(sl, EntitySpawnReason.TRIGGERED);
                if (seat != null) {
                    float yaw = head.equals(foot) ? p.getYRot() : (float)Math.toDegrees(Math.atan2(-(foot.getX() - head.getX()), foot.getZ() - head.getZ()));
                    seat.snapTo(x, pos.getY() + 0.1, z, yaw, 0.0F);
                    sl.addFreshEntity(seat);
                    p.startRiding(seat);
                    p.setYRot(yaw);
                    p.setYHeadRot(yaw);
                    sl.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.5F, 1.2F);
                    p.displayClientMessage(Component.literal("Вы в ванне. Вылезти — Shift."), true);
                }
            }
        }
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        BlockPos here = BlockPos.containing(this.getX(), this.getY() + 0.2, this.getZ());
        if (isBath(this.level().getBlockState(here))) {
            Vec3 out = this.besideBath(here, passenger);
            if (out != null) {
                return out;
            }
        }

        return super.getDismountLocationForPassenger(passenger);
    }

    private Vec3 besideBath(BlockPos pos, LivingEntity who) {
        List<BlockPos> parts = new ArrayList<>();
        parts.add(pos);

        for (Direction d : Plane.HORIZONTAL) {
            if (isBath(this.level().getBlockState(pos.relative(d)))) {
                parts.add(pos.relative(d));
            }
        }

        Vec3 best = null;
        double bd = Double.MAX_VALUE;

        for (BlockPos part : parts) {
            for (Direction d : Plane.HORIZONTAL) {
                BlockPos c = part.relative(d);
                if (!isBath(this.level().getBlockState(c))) {
                    for (int dy = 0; dy >= -1; dy--) {
                        Vec3 v = DismountHelper.findSafeDismountLocation(who.getType(), this.level(), c.above(dy), true);
                        if (v != null) {
                            double dd = v.distanceToSqr(this.getX(), this.getY(), this.getZ());
                            if (dd < bd) {
                                bd = dd;
                                best = v;
                            }
                            break;
                        }
                    }
                }
            }
        }

        return best;
    }

    private static String part(BlockState s) {
        for (Property<?> prop : s.getProperties()) {
            if (prop.getName().equals("type")) {
                return valueName(s, prop);
            }
        }

        return "";
    }

    private static <T extends Comparable<T>> String valueName(BlockState s, Property<T> prop) {
        return prop.getName(s.getValue(prop));
    }

    public static InteractionResult onUse(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (hand == InteractionHand.MAIN_HAND
            && !player.isSecondaryUseActive()
            && player.getMainHandItem().isEmpty()
            && !player.isPassenger()
            && !player.isSpectator()
            && hit.getDirection() != Direction.DOWN) {
            BlockPos pos = hit.getBlockPos();
            BlockState s = level.getBlockState(pos);
            if (canSit(s)
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && !(player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 9.0)) {
                if (level instanceof ServerLevel sl) {
                    if (!sl.getEntitiesOfClass(SeatEntity.class, new AABB(pos)).isEmpty()) {
                        return InteractionResult.PASS;
                    }

                    SeatEntity seat = ModEntities.SEAT.create(sl, EntitySpawnReason.TRIGGERED);
                    if (seat == null) {
                        return InteractionResult.PASS;
                    }

                    float yaw = player.getYRot();
                    if (s.getBlock() instanceof StairBlock) {
                        yaw = s.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite().toYRot();
                    }

                    seat.snapTo(pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5, yaw, 0.0F);
                    sl.addFreshEntity(seat);
                    player.startRiding(seat);
                    player.setYRot(yaw);
                    player.setYHeadRot(yaw);
                }

                return InteractionResult.SUCCESS;
            } else {
                return InteractionResult.PASS;
            }
        } else {
            return InteractionResult.PASS;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            BlockPos pos = BlockPos.containing(this.getX(), this.getY(), this.getZ());
            BlockState st = this.level().getBlockState(pos);
            if (!this.isVehicle() || !canSit(st) && !isBath(st)) {
                this.ejectPassengers();
                this.discard();
            }
        }
    }

    @Override
    protected void defineSynchedData(Builder builder) {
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

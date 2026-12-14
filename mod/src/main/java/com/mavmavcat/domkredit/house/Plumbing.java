package com.mavmavcat.domkredit.house;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class Plumbing {
    private Plumbing() {
    }

    private static boolean drainable(BlockState s) {
        if (!Furniture.isFurniture(s)) {
            return false;
        }

        String name = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return name.endsWith("_kitchen_sink") || name.endsWith("_basin") || name.endsWith("_bath");
    }

    public static InteractionResult onUse(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (hand == InteractionHand.MAIN_HAND && player.isShiftKeyDown() && player.getMainHandItem().isEmpty() && !player.isSpectator()) {
            BlockPos pos = hit.getBlockPos();
            BlockState state = level.getBlockState(pos);
            if (!drainable(state)) {
                return InteractionResult.PASS;
            }

            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }

            BlockEntity be = level.getBlockEntity(pos);
            long drained = drain(be);
            if (drained < 0L) {
                return InteractionResult.PASS;
            }

            if (drained == 0L) {
                player.displayClientMessage(Component.literal("Здесь уже пусто. Воду набирают краном: ПКМ пустой рукой."), true);
            } else {
                level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.7F, 0.6F);
                level.playSound(null, pos, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.25F, 0.6F);
                player.displayClientMessage(Component.literal("Вода ушла в слив."), true);
            }

            return InteractionResult.SUCCESS;
        } else {
            return InteractionResult.PASS;
        }
    }

    public static long drain(BlockEntity be) {
        if (be == null) {
            return -1L;
        }

        try {
            Class<?> holder = Class.forName("com.mrcrayfish.furniture.refurbished.blockentity.fluid.IFluidContainerBlock");
            Class<?> tankType = Class.forName("com.mrcrayfish.furniture.refurbished.blockentity.fluid.FluidContainer");
            if (!holder.isInstance(be)) {
                return -1L;
            }

            Object tank = holder.getMethod("getFluidContainer").invoke(be);
            if (tank == null) {
                return -1L;
            }

            long stored = (Long)tankType.getMethod("getStoredAmount").invoke(tank);
            if (stored <= 0L) {
                return 0L;
            }

            tankType.getMethod("pull", long.class, boolean.class).invoke(tank, stored, false);
            tankType.getMethod("sync", BlockEntity.class).invoke(tank, be);
            be.setChanged();
            if (be.getLevel() != null) {
                be.getLevel().sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), 3);
            }

            return stored;
        } catch (ReflectiveOperationException | RuntimeException e) {
            DomKredit.LOGGER.warn("Слив не сработал: {}", e.toString());
            return -1L;
        }
    }
}

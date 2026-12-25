package com.mavmavcat.domkredit.mixin;

import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.MobFence;
import com.mavmavcat.domkredit.rail.CityLife;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void domkredit$buildDrops(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof ItemEntity item && BuildCleanup.reject((ServerLevel)(Object)this, item) || MobFence.reject((ServerLevel)(Object)this, entity)) {
            cir.setReturnValue(false);
        }
    }

    /** Река, фонтан и пруды Штайнбурга не замерзают: на них рыбачат, да и лёд пятнами у стен выглядит мусором. */
    @ModifyExpressionValue(
        method = "tickPrecipitation",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z")
    )
    private boolean domkredit$noIceInCity(boolean freeze, BlockPos pos) {
        return freeze && !CityLife.inCity((ServerLevel)(Object)this, pos);
    }
}

package com.mavmavcat.domkredit.mixin;

import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.MobFence;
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
}

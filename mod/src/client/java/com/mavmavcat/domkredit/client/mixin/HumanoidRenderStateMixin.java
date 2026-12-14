package com.mavmavcat.domkredit.client.mixin;

import com.mavmavcat.domkredit.metro.MetroStandEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(HumanoidMobRenderer.class)
public abstract class HumanoidRenderStateMixin {
    @Inject(method = "extractHumanoidRenderState", at = @At("TAIL"))
    private static void domkredit$metroStanding(LivingEntity entity, HumanoidRenderState state, float partial, ItemModelResolver items, CallbackInfo ci) {
        if (entity.getVehicle() instanceof MetroStandEntity) {
            state.isPassenger = false;
        }
    }
}

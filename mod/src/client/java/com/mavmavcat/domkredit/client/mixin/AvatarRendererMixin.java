package com.mavmavcat.domkredit.client.mixin;

import com.mavmavcat.domkredit.client.CustodyClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Поза задержанного: руки за голову, лёжа, в наручниках. */
@Environment(EnvType.CLIENT)
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
        at = @At("TAIL")
    )
    private void domkredit$custody(Avatar who, AvatarRenderState state, float partial, CallbackInfo ci) {
        CustodyClient.pose(who, state, partial);
    }

    @Inject(
        method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
        at = @At("TAIL")
    )
    private void domkredit$lay(AvatarRenderState state, com.mojang.blaze3d.vertex.PoseStack pose, float bodyRot, float scale, CallbackInfo ci) {
        CustodyClient.body(state, pose);
    }
}

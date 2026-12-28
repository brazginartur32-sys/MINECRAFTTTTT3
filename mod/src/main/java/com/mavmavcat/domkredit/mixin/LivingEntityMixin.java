package com.mavmavcat.domkredit.mixin;

import com.mavmavcat.domkredit.entity.EscortEntity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow
    private float swimAmount;
    @Shadow
    private float swimAmountO;

    /** Лежал в сцене — это не «плыл»: отпустили, и он стоит, а не ползёт полсекунды по полу. */
    @Inject(method = "updateSwimAmount", at = @At("TAIL"))
    private void domkredit$noCrawl(CallbackInfo ci) {
        if (((LivingEntity)(Object)this).getVehicle() instanceof EscortEntity) {
            this.swimAmount = 0.0F;
            this.swimAmountO = 0.0F;
        }
    }
}

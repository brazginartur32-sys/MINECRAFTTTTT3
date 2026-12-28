package com.mavmavcat.domkredit.mixin;

import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import com.mavmavcat.domkredit.metro.MetroCarEntity;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.metro.MetroStandEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {
    /** Лежит в сцене — лежит и по-настоящему: глаза у земли, в лазу голова не в потолке. */
    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void domkredit$lying(CallbackInfo ci) {
        Player self = (Player)(Object)this;
        if (self.getVehicle() instanceof EscortEntity e && EscortEntity.lying(e.mode()) != 0) {
            self.setPose(Pose.SWIMMING);
            ci.cancel();
        }
    }

    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void domkredit$metroDoors(CallbackInfoReturnable<Boolean> cir) {
        Player self = (Player)(Object)this;
        if (self.getVehicle() instanceof EscortEntity || self.getVehicle() instanceof PatrolCarEntity) {
            // под конвоем сам не слезешь
            cir.setReturnValue(false);
            return;
        }

        if (self.isShiftKeyDown()) {
            if (self.getVehicle() instanceof MetroCarEntity car && !car.canExit()) {
                if (self instanceof ServerPlayer sp) {
                    MetroService.requestStand(sp);
                }

                cir.setReturnValue(false);
            } else if (self.getVehicle() instanceof MetroStandEntity stand && !stand.canExit()) {
                if (self instanceof ServerPlayer sp) {
                    MetroService.exitBlocked(sp);
                }

                cir.setReturnValue(false);
            }
        }
    }
}

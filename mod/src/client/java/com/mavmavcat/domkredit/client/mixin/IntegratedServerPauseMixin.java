package com.mavmavcat.domkredit.client.mixin;

import com.mavmavcat.domkredit.metro.MetroService;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Одиночная игра на паузе: сервер отмечает это сам — часы метро паузу не «догоняют», а обычную заминку догоняют. */
@Mixin(IntegratedServer.class)
public class IntegratedServerPauseMixin {
    @Inject(method = "tickPaused", at = @At("HEAD"))
    private void domkredit$paused(CallbackInfo ci) {
        MetroService.pausedAt = System.nanoTime();
    }
}

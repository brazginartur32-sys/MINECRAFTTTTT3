package com.mavmavcat.domkredit.client.mixin;

import com.mavmavcat.domkredit.metro.MetroClock;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Время суток на клиенте идёт плавно. Когда серверу тяжело (стройка метро и города, поезда), он делает меньше 20 тиков
 * в секунду, а клиент продолжает считать по 20 — и раз в секунду откатывался назад по отметке сервера: часы в руке,
 * в телефоне и на вокзале «дёргались». Теперь клиент ведёт время со скоростью сервера и не прыгает.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelTimeMixin {
    @Shadow
    @Final
    private ClientLevel.ClientLevelData clientLevelData;
    @Shadow
    private boolean tickDayTime;

    @Inject(method = "setTimeFromServer", at = @At("TAIL"))
    private void dkm$sync(long game, long day, boolean runs, CallbackInfo ci) {
        this.clientLevelData.setDayTime(MetroClock.daySync(day, runs));
    }

    @Inject(method = "tickTime", at = @At("TAIL"))
    private void dkm$tick(CallbackInfo ci) {
        if (this.tickDayTime) {
            this.clientLevelData.setDayTime(MetroClock.dayNow(this.clientLevelData.getDayTime()));
        }
    }
}

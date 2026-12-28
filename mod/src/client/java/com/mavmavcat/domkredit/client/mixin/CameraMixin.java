package com.mavmavcat.domkredit.client.mixin;

import com.mavmavcat.domkredit.client.Director;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ракурс, пока игрока крутят: Director. */
@Environment(EnvType.CLIENT)
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private float yRot;
    @Shadow
    private float xRot;

    @Shadow
    protected abstract void setRotation(float y, float x);

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void move(float forward, float up, float left);

    @Shadow
    private float getMaxZoom(float far) {
        throw new AssertionError();
    }

    @Inject(method = "setup", at = @At("TAIL"))
    private void domkredit$shot(Level level, Entity who, boolean detached, boolean reverse, float partial, CallbackInfo ci) {
        double[] s = Director.frame(who, detached, partial, this.yRot, this.xRot, who.getEyePosition(partial));
        if (s != null) {
            this.setRotation((float)s[0], (float)s[1]);
            this.setPosition(s[3], s[4], s[5]);
            this.move(-this.getMaxZoom((float)s[2]), 0.0F, 0.0F);
        }
    }
}

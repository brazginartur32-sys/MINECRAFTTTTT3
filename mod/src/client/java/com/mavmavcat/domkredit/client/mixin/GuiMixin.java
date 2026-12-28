package com.mavmavcat.domkredit.client.mixin;

import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(Gui.class)
public abstract class GuiMixin {
    /** «Нажмите Shift, чтобы слезть» — под конвоем это неправда. */
    @Inject(method = "setOverlayMessage", at = @At("HEAD"), cancellable = true)
    private void domkredit$noDismount(Component text, boolean colors, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && (mc.player.getVehicle() instanceof EscortEntity || mc.player.getVehicle() instanceof PatrolCarEntity)
            && text.getContents() instanceof TranslatableContents t && t.getKey().equals("mount.onboard")) {
            ci.cancel();
        }
    }
}

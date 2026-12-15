package com.mavmavcat.domkredit.client.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Доступ к сетке секций рендера — чтобы в метро собирать тоннель впереди поезда без очереди. */
@Mixin(LevelRenderer.class)
public interface LevelRendererAccess {
    @Accessor("viewArea")
    ViewArea dkm$viewArea();
}

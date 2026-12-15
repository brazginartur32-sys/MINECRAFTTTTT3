package com.mavmavcat.domkredit.road;

import com.mavmavcat.domkredit.mobile.MobileConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;

/** Уже стоящие дорожные знаки при загрузке получают дальность видимости под текущий режим (телефон/ПК). */
public final class SignView {
    private SignView() {
    }

    public static void onLoad(Entity e, ServerLevel level) {
        if (e instanceof Display d && d.getTags().contains("domkredit_sign")) {
            d.setViewRange(MobileConfig.get().signView());
        }
    }
}

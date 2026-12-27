package com.mavmavcat.domkredit.road;

import com.mavmavcat.domkredit.mobile.MobileConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;

/** Уже стоящие дорожные знаки при загрузке получают дальность видимости под текущий режим (телефон/ПК). */
public final class SignView {
    private SignView() {
    }

    /** Надпись на здании (вывеска): прежние с той же меткой в округе убирает. */
    public static void put(ServerLevel level, String tag, String text, double x, double y, double z, float yaw, int bg, int fg, float scale) {
        for (Display d : level.getEntitiesOfClass(Display.class, new net.minecraft.world.phys.AABB(x - 2.0, y - 2.0, z - 2.0, x + 2.0, y + 2.0, z + 2.0))) {
            if (d.getTags().contains(tag)) {
                d.discard();
            }
        }

        RoadSigns.text(level, text, x, y, z, yaw, bg, fg, scale, tag);
    }

    public static void onLoad(Entity e, ServerLevel level) {
        if (e instanceof Display d && d.getTags().contains("domkredit_sign")) {
            d.setViewRange(MobileConfig.get().signView());
        }
    }
}

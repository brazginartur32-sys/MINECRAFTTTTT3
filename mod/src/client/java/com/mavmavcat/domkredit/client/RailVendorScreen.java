package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.rail.RailGoods;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

@Environment(EnvType.CLIENT)
public class RailVendorScreen extends Screen {
    public RailVendorScreen() {
        super(Component.literal("Продавец"));
    }

    @Override
    protected void init() {
        int w = 200;
        int x = (this.width - w) / 2;
        int y = this.height / 2 - 52;

        for (int i = 0; i < RailGoods.PRICE.length; i++) {
            int item = i;
            this.addRenderableWidget(
                Button.builder(
                        Component.literal(RailGoods.NAMES[i] + " — " + RailGoods.PRICE[i] + " меди"), b -> ClientState.send("rail_vendor", item, 0, 0, false)
                    )
                    .bounds(x + 22, y + i * 24, w - 22, 20)
                    .build()
            );
        }

        this.addRenderableWidget(Button.builder(Component.literal("Спасибо, ничего"), b -> this.onClose()).bounds(x, y + 96 + 6, w, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int w = 200;
        int x = (this.width - w) / 2;
        int y = this.height / 2 - 52;
        g.drawCenteredString(this.font, "Продавец: «Чипсы, вода, батарейки, чудо-клей!»", this.width / 2, y - 18, -11654);

        for (int i = 0; i < RailGoods.PRICE.length; i++) {
            g.renderItem(new ItemStack(RailGoods.item(i)), x, y + i * 24 + 2);
        }

        if (ClientState.toast != null && System.currentTimeMillis() < ClientState.toastUntil) {
            g.drawCenteredString(this.font, ClientState.toast, this.width / 2, y + 120 + 12, -1);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

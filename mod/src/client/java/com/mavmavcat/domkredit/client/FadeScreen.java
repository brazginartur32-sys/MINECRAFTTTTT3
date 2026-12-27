package com.mavmavcat.domkredit.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

@Environment(EnvType.CLIENT)
public class FadeScreen extends Screen {
    private static final long OUT_MS = 1000L;
    private static final long IN_MS = 1500L;
    private static final long MAX_MS = 30000L;
    private final String text;
    private final long started = System.currentTimeMillis();
    private long inAt = -1L;

    public FadeScreen(String text) {
        super(Component.literal(text));
        this.text = text;
    }

    public void fadeIn() {
        if (this.inAt < 0L) {
            this.inAt = System.currentTimeMillis();
        }
    }

    private float alpha() {
        long now = System.currentTimeMillis();
        if (this.inAt < 0L && now - this.started > 30000L) {
            this.fadeIn();
        }

        return this.inAt >= 0L ? 1.0F - Math.min(1.0F, (float)(now - this.inAt) / 1500.0F) : Math.min(1.0F, (float)(now - this.started) / 1000.0F);
    }

    @Override
    public void tick() {
        if (this.inAt >= 0L && System.currentTimeMillis() - this.inAt > 1500L) {
            this.onClose();
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        float a = this.alpha();
        int alpha = Math.round(a * 255.0F);
        g.fill(0, 0, this.width, this.height, alpha << 24);
        if (a > 0.6F && this.inAt < 0L && !this.text.isEmpty()) {
            int ta = Math.round((a - 0.6F) / 0.4F * 255.0F);
            int dots = (int)(System.currentTimeMillis() / 400L % 4L);
            String line = this.text;
            String sub = (this.text.startsWith("Такси") ? "в пути" : "") + ".".repeat(dots);
            g.drawCenteredString(this.font, line, this.width / 2, this.height / 2 - 8, ta << 24 | 16237082);
            g.drawCenteredString(this.font, sub, this.width / 2, this.height / 2 + 6, ta << 24 | 12303291);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}

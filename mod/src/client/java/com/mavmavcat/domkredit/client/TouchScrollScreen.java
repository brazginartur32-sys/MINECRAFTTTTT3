package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.mobile.MobileConfig;
import java.util.IdentityHashMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Экран с кнопками, который на низком экране телефона не влезает целиком.
 * Если кнопки уходят за нижний край, их можно листать пальцем или колёсиком: касание кнопки
 * срабатывает при отпускании, а движение пальца — прокрутка (чтобы свайп ничего не покупал).
 * Пока всё помещается, экран ведёт себя как обычный.
 */
@Environment(EnvType.CLIENT)
public abstract class TouchScrollScreen extends Screen {
    protected int scrollY;
    private int maxScroll;
    private final Map<AbstractWidget, Integer> baseY = new IdentityHashMap<>();
    private boolean pending;
    private boolean dragging;
    private MouseButtonEvent press;
    private boolean pressDouble;
    private double acc;

    protected TouchScrollScreen(Component title) {
        super(title);
    }

    /** Вызвать в конце init(): верх текста и низ последней кнопки в координатах без прокрутки. */
    protected void layoutDone(int contentTop, int contentBottom) {
        this.baseY.clear();
        for (GuiEventListener c : this.children()) {
            if (c instanceof AbstractWidget w) {
                this.baseY.put(w, w.getY());
            }
        }

        this.maxScroll = Math.max(0, contentBottom - (this.height - 6));

        this.scrollY = Math.max(0, Math.min(this.maxScroll, this.scrollY));
        this.applyScroll();
    }

    private void applyScroll() {
        for (Map.Entry<AbstractWidget, Integer> e : this.baseY.entrySet()) {
            e.getKey().setY(e.getValue() - this.scrollY);
        }
    }

    private void scrollBy(double d) {
        int before = this.scrollY;
        this.scrollY = (int)Math.max(0, Math.min(this.maxScroll, Math.round(this.scrollY + d)));
        if (before != this.scrollY) {
            this.applyScroll();
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (this.maxScroll > 0) {
            this.scrollBy(-vertical * 22.0);
            return true;
        }

        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (this.maxScroll > 0 && event.button() == 0 && MobileConfig.get().touchScroll) {
            this.pending = true;
            this.dragging = false;
            this.acc = 0.0;
            this.press = event;
            this.pressDouble = doubleClick;
            return true;
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (this.pending && event.button() == 0) {
            if (!this.dragging) {
                this.acc += dragY;
                if (Math.abs(this.acc) >= MobileConfig.get().dragThreshold) {
                    this.dragging = true;
                    this.scrollBy(-this.acc);
                }
            } else {
                this.scrollBy(-dragY);
            }

            return true;
        }

        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.pending && event.button() == 0) {
            this.pending = false;
            MouseButtonEvent p = this.press;
            this.press = null;
            if (!this.dragging && p != null) {
                super.mouseClicked(p, this.pressDouble);
                return super.mouseReleased(event);
            }

            this.dragging = false;
            return true;
        }

        return super.mouseReleased(event);
    }
}

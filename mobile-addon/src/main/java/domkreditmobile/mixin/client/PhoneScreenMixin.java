package domkreditmobile.mixin.client;

import com.mavmavcat.domkredit.client.PhoneScreen;
import domkreditmobile.MobileConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Смартфон мода на сенсорном экране.
 *
 * Проблемы оригинала на Android:
 *  - страницы листаются только колёсиком мыши, которого на телефоне нет;
 *  - кнопка срабатывает в момент касания, поэтому попытка «протянуть» список нажимает кнопки;
 *  - мелкие кнопки (полоска «домой», цвета мебели, +/-) трудно попасть пальцем;
 *  - системная кнопка «Назад» (она же ESC) сразу закрывает телефон.
 *
 * Решение: нажатие откладывается до отпускания пальца; если палец сдвинулся — это прокрутка
 * (с инерцией), иначе — обычное нажатие, причём промах на несколько пикселей засчитывается
 * ближайшей кнопке. Сами кнопки и их действия — оригинальные.
 */
@Mixin(PhoneScreen.class)
public abstract class PhoneScreenMixin extends Screen {
    @Shadow(remap = false) private float scroll;
    @Shadow(remap = false) private int contentHeight;
    @Shadow(remap = false) private float scale;
    @Shadow(remap = false) private int ox;
    @Shadow(remap = false) private int oy;
    @Shadow(remap = false) @Final private List<Object> hits;

    @Shadow(remap = false)
    private void back() {
        throw new AssertionError();
    }

    @Unique private boolean domkreditmobile$pending;
    @Unique private boolean domkreditmobile$dragging;
    @Unique private boolean domkreditmobile$replaying;
    @Unique private MouseButtonEvent domkreditmobile$pressEvent;
    @Unique private boolean domkreditmobile$pressDouble;
    @Unique private double domkreditmobile$dragAccum;
    @Unique private float domkreditmobile$velocity;
    @Unique private long domkreditmobile$lastMoveMs;
    @Unique private long domkreditmobile$lastFrameMs;

    @Unique private static Field domkreditmobile$pageField;
    @Unique private static boolean domkreditmobile$pageFieldFailed;

    protected PhoneScreenMixin(Component title) {
        super(title);
    }

    // ---------------------------------------------------------------- нажатие / прокрутка

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void domkreditmobile$deferClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (this.domkreditmobile$replaying || event.button() != 0 || !MobileConfig.get().touchScroll) {
            return;
        }
        this.domkreditmobile$pending = true;
        this.domkreditmobile$dragging = false;
        this.domkreditmobile$dragAccum = 0.0;
        this.domkreditmobile$velocity = 0.0F;
        this.domkreditmobile$pressEvent = event;
        this.domkreditmobile$pressDouble = doubleClick;
        this.domkreditmobile$lastMoveMs = Util.getMillis();
        cir.setReturnValue(true);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (this.domkreditmobile$pending && event.button() == 0) {
            MobileConfig c = MobileConfig.get();
            float s = this.scale > 0.0F ? this.scale : 1.0F;
            long now = Util.getMillis();
            if (!this.domkreditmobile$dragging) {
                this.domkreditmobile$dragAccum += dragY;
                if (Math.abs(this.domkreditmobile$dragAccum) >= c.dragThreshold) {
                    this.domkreditmobile$dragging = true;
                    this.domkreditmobile$scrollBy((float) (-this.domkreditmobile$dragAccum / s));
                    this.domkreditmobile$lastMoveMs = now;
                }
            } else {
                float delta = (float) (-dragY / s);
                this.domkreditmobile$scrollBy(delta);
                long dt = Math.max(1L, now - this.domkreditmobile$lastMoveMs);
                float instant = delta / dt;
                this.domkreditmobile$velocity = this.domkreditmobile$velocity * 0.5F + instant * 0.5F;
                this.domkreditmobile$lastMoveMs = now;
            }
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.domkreditmobile$pending && event.button() == 0) {
            this.domkreditmobile$pending = false;
            if (this.domkreditmobile$dragging) {
                this.domkreditmobile$dragging = false;
                // Палец остановился перед отпусканием — без инерции.
                if (Util.getMillis() - this.domkreditmobile$lastMoveMs > 90L || !MobileConfig.get().flingScroll) {
                    this.domkreditmobile$velocity = 0.0F;
                }
                return true;
            }
            this.domkreditmobile$velocity = 0.0F;
            MouseButtonEvent press = this.domkreditmobile$pressEvent;
            this.domkreditmobile$pressEvent = null;
            if (press != null) {
                this.domkreditmobile$tap(press, this.domkreditmobile$pressDouble);
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    @Unique
    private void domkreditmobile$tap(MouseButtonEvent press, boolean doubleClick) {
        double lx = (press.x() - this.ox) / (this.scale > 0.0F ? this.scale : 1.0F);
        double ly = (press.y() - this.oy) / (this.scale > 0.0F ? this.scale : 1.0F);
        int slop = MobileConfig.get().touchSlop;
        if (slop > 0 && !this.domkreditmobile$exactHit(lx, ly)) {
            Runnable near = this.domkreditmobile$nearestHit(lx, ly, slop);
            if (near != null) {
                if (this.minecraft != null) {
                    this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.35F));
                }
                near.run();
                return;
            }
        }
        // Точное попадание или пустое место — оригинальная обработка нажатия.
        this.domkreditmobile$replaying = true;
        try {
            this.mouseClicked(press, doubleClick);
        } finally {
            this.domkreditmobile$replaying = false;
        }
    }

    @Unique
    private boolean domkreditmobile$exactHit(double lx, double ly) {
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            PhoneHitAccessor h = (PhoneHitAccessor) this.hits.get(i);
            if (lx >= h.domkreditmobile$x() && lx < h.domkreditmobile$x() + h.domkreditmobile$w()
                    && ly >= h.domkreditmobile$y() && ly < h.domkreditmobile$y() + h.domkreditmobile$h()
                    && ly >= h.domkreditmobile$clipTop() && ly < h.domkreditmobile$clipBottom()) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private Runnable domkreditmobile$nearestHit(double lx, double ly, int slop) {
        Runnable best = null;
        double bestDist = Double.MAX_VALUE;
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            PhoneHitAccessor h = (PhoneHitAccessor) this.hits.get(i);
            // Кнопка, уехавшая за край прокручиваемой области, не нажимается.
            if (ly < h.domkreditmobile$clipTop() || ly >= h.domkreditmobile$clipBottom()) {
                continue;
            }
            double x0 = h.domkreditmobile$x();
            double y0 = h.domkreditmobile$y();
            double x1 = x0 + h.domkreditmobile$w();
            double y1 = y0 + h.domkreditmobile$h();
            double dx = lx < x0 ? x0 - lx : (lx >= x1 ? lx - x1 + 1.0 : 0.0);
            double dy = ly < y0 ? y0 - ly : (ly >= y1 ? ly - y1 + 1.0 : 0.0);
            if (dx > slop || dy > slop) {
                continue;
            }
            double d = dx * dx + dy * dy;
            if (d < bestDist) {
                bestDist = d;
                best = h.domkreditmobile$action();
            }
        }
        return best;
    }

    @Unique
    private void domkreditmobile$scrollBy(float delta) {
        float max = Math.max(0, this.contentHeight);
        this.scroll = Math.max(0.0F, Math.min(max, this.scroll + delta));
    }

    // ---------------------------------------------------------------- инерция

    @Inject(method = "render", at = @At("HEAD"))
    private void domkreditmobile$fling(GuiGraphics g, int mx, int my, float partialTick, CallbackInfo ci) {
        long now = Util.getMillis();
        long dt = this.domkreditmobile$lastFrameMs == 0L ? 0L : Math.min(50L, now - this.domkreditmobile$lastFrameMs);
        this.domkreditmobile$lastFrameMs = now;
        if (this.domkreditmobile$pending || dt <= 0L || Math.abs(this.domkreditmobile$velocity) < 0.01F) {
            return;
        }
        float before = this.scroll;
        this.domkreditmobile$scrollBy(this.domkreditmobile$velocity * dt);
        this.domkreditmobile$velocity *= (float) Math.exp(-dt / 325.0);
        if (this.scroll == before) {
            this.domkreditmobile$velocity = 0.0F;
        }
    }

    // ---------------------------------------------------------------- «Назад»

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void domkreditmobile$escGoesBack(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (event.key() == 256 && MobileConfig.get().backNavigatesActive() && !this.domkreditmobile$onHome()) {
            this.domkreditmobile$velocity = 0.0F;
            this.back();
            cir.setReturnValue(true);
        }
    }

    @Unique
    private boolean domkreditmobile$onHome() {
        if (domkreditmobile$pageFieldFailed) {
            return true;
        }
        try {
            if (domkreditmobile$pageField == null) {
                Field f = PhoneScreen.class.getDeclaredField("page");
                f.setAccessible(true);
                domkreditmobile$pageField = f;
            }
            Object page = domkreditmobile$pageField.get(this);
            return !(page instanceof Enum<?> e) || "HOME".equals(e.name());
        } catch (ReflectiveOperationException | RuntimeException e) {
            domkreditmobile$pageFieldFailed = true;
            return true;
        }
    }

    // ---------------------------------------------------------------- иконки

    /** Тот же рисунок, но горизонтальные отрезки одного цвета — одним прямоугольником. */
    @Inject(method = "pixelArt", at = @At("HEAD"), cancellable = true, remap = false)
    private static void domkreditmobile$pixelArtRuns(GuiGraphics g, String[] art, int x, int y, int px, int color, CallbackInfo ci) {
        if (!MobileConfig.get().fastIcons) {
            return;
        }
        for (int j = 0; j < art.length; j++) {
            String row = art[j];
            int n = row.length();
            int i = 0;
            while (i < n) {
                char c = row.charAt(i);
                if (c == '.') {
                    i++;
                    continue;
                }
                boolean dark = c == 'D';
                int start = i;
                while (i < n) {
                    char d = row.charAt(i);
                    if (d == '.' || (d == 'D') != dark) {
                        break;
                    }
                    i++;
                }
                g.fill(x + start * px, y + j * px, x + i * px, y + (j + 1) * px, dark ? 0x66000000 : color);
            }
        }
        ci.cancel();
    }
}

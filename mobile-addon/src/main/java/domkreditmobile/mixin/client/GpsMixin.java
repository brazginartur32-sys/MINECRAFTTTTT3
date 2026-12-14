package domkreditmobile.mixin.client;

import com.mavmavcat.domkredit.client.Gps;
import domkreditmobile.MobileConfig;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Карта GPS рисует каждую дорогу квадратиком толщиной t на КАЖДЫЙ пиксель длины.
 * Шаг t-1 даёт ту же сплошную линию (соседние квадраты перекрываются), но в 1.5–3 раза
 * меньше прямоугольников за кадр — заметно на слабых процессорах телефонов.
 */
@Mixin(value = Gps.class, remap = false)
public abstract class GpsMixin {
    @Inject(method = "line", at = @At("HEAD"), cancellable = true, require = 0)
    private static void domkreditmobile$fastLine(GuiGraphics g, double x0, double y0, double x1, double y1, int t, int color, CallbackInfo ci) {
        if (!MobileConfig.get().fastGpsLines || t < 3) {
            return;
        }
        ci.cancel();
        double dx = x1 - x0;
        double dy = y1 - y0;
        int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
        if (steps > 2000) {
            return;
        }
        int stride = t - 1;
        int last = Math.max(1, steps);
        for (int i = 0; ; i += stride) {
            if (i > last) {
                i = last;
            }
            double f = steps == 0 ? 0.0 : (double) i / steps;
            int x = (int) Math.round(x0 + dx * f - t / 2.0);
            int y = (int) Math.round(y0 + dy * f - t / 2.0);
            g.fill(x, y, x + t, y + t, color);
            if (i >= last) {
                break;
            }
        }
    }
}

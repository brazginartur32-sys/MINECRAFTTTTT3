package domkreditmobile.mixin.client;

import com.mavmavcat.domkredit.client.MetroClient;
import domkreditmobile.MobileConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Пути метро строятся геометрией каждый кадр в радиусе 84 блоков; на телефоне — меньше. */
@Mixin(value = MetroClient.class, remap = false)
public abstract class MetroClientMixin {
    @ModifyConstant(method = "lambda$renderTracks$4", constant = @Constant(doubleValue = 7056.0), require = 0)
    private static double domkreditmobile$trackDistance(double original) {
        MobileConfig c = MobileConfig.get();
        if (!c.perfActive()) {
            return original;
        }
        double r = c.metroTrackDistance;
        return Math.min(original, r * r);
    }
}

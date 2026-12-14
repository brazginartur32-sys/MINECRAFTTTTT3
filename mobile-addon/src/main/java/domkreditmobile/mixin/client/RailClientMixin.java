package domkreditmobile.mixin.client;

import com.mavmavcat.domkredit.client.RailClient;
import domkreditmobile.MobileConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Пути электрички рисуются на 140 блоков в обе стороны от игрока; на телефоне — короче. */
@Mixin(value = RailClient.class, remap = false)
public abstract class RailClientMixin {
    @ModifyConstant(method = "renderTracks", constant = @Constant(intValue = 140), require = 0)
    private static int domkreditmobile$trackSpan(int original) {
        MobileConfig c = MobileConfig.get();
        return c.perfActive() ? Math.min(original, c.railTrackDistance) : original;
    }
}

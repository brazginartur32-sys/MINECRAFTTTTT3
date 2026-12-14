package domkreditmobile.mixin;

import com.mavmavcat.domkredit.metro.MetroService;
import domkreditmobile.MobileConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Стройка метро: бюджет на тик (оригинал 12 мс). */
@Mixin(value = MetroService.class, remap = false)
public abstract class MetroServiceMixin {
    @ModifyConstant(method = "buildQueued", constant = @Constant(longValue = 12000000L), require = 0)
    private static long domkreditmobile$metroBudget(long original) {
        MobileConfig c = MobileConfig.get();
        return c.budgetNs(original, c.metroBudgetMs);
    }
}

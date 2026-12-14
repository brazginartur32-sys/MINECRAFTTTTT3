package domkreditmobile.mixin;

import com.mavmavcat.domkredit.rail.RailService;
import domkreditmobile.MobileConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Стройка электрички, станций и города: бюджет на тик (оригинал 14 мс). */
@Mixin(value = RailService.class, remap = false)
public abstract class RailServiceMixin {
    @ModifyConstant(method = "works", constant = @Constant(longValue = 14000000L), require = 0)
    private static long domkreditmobile$railBudget(long original) {
        MobileConfig c = MobileConfig.get();
        return c.budgetNs(original, c.railBudgetMs);
    }
}

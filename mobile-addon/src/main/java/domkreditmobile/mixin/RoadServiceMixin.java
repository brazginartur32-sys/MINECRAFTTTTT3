package domkreditmobile.mixin;

import com.mavmavcat.domkredit.road.RoadService;
import domkreditmobile.MobileConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Стройка дорог: сколько миллисекунд тика можно тратить на очередь чанков (оригинал 8 мс). */
@Mixin(value = RoadService.class, remap = false)
public abstract class RoadServiceMixin {
    @ModifyConstant(method = "buildQueued", constant = @Constant(longValue = 8000000L), require = 0)
    private static long domkreditmobile$roadBudget(long original) {
        MobileConfig c = MobileConfig.get();
        return c.budgetNs(original, c.roadBudgetMs);
    }
}

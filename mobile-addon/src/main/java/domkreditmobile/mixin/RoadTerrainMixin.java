package domkreditmobile.mixin;

import com.mavmavcat.domkredit.road.RoadTerrain;
import domkreditmobile.MobileConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Оригинал создаёт пул из min(6, ядра-2) потоков для расчёта рельефа дорог.
 * На телефоне (big.LITTLE, троттлинг) 6 потоков на 100% отнимают ядра у рендера и сервера.
 * Пул берёт число ядер ровно один раз в статическом инициализаторе — подменяем ответ.
 */
@Mixin(value = RoadTerrain.class, remap = false)
public abstract class RoadTerrainMixin {
    @Redirect(method = "<clinit>", at = @At(value = "INVOKE", target = "Ljava/lang/Runtime;availableProcessors()I"), require = 0)
    private static int domkreditmobile$terrainThreads(Runtime runtime) {
        int real = runtime.availableProcessors();
        MobileConfig c = MobileConfig.get();
        if (!c.perfActive()) {
            return real;
        }
        // Оригинал: max(1, min(6, cpus - 2)) -> подставляем cpus = threads + 2.
        return Math.min(real, c.terrainThreads + 2);
    }
}

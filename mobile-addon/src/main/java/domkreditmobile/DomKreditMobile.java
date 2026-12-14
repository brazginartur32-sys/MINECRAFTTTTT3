package domkreditmobile;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DomKreditMobile implements ModInitializer {
    public static final String MOD_ID = "domkredit_mobile";
    public static final Logger LOGGER = LoggerFactory.getLogger("domkredit-mobile");

    @Override
    public void onInitialize() {
        MobileConfig c = MobileConfig.get();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> CityStatus.reset());
        ServerTickEvents.END_SERVER_TICK.register(CityStatus::tick);
        LOGGER.info("Дом в кредит: Mobile — Android: {}, мобильная нагрузка: {}, потоков рельефа: {}, бюджеты стройки мс: дороги {} / метро {} / электричка {}",
                Platform.isAndroid(), c.perfActive(), c.perfActive() ? c.terrainThreads : "как в оригинале",
                c.perfActive() ? c.roadBudgetMs : 8, c.perfActive() ? c.metroBudgetMs : 12, c.perfActive() ? c.railBudgetMs : 14);
    }
}

package domkreditmobile.client;

import domkreditmobile.DomKreditMobile;
import domkreditmobile.MobileConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public class DomKreditMobileClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MobileConfig c = MobileConfig.get();
        DomKreditMobile.LOGGER.info("Телефон: свайп-прокрутка {}, инерция {}, зона нажатия +{}px, «Назад» листает страницы: {}",
                c.touchScroll, c.flingScroll, c.touchSlop, c.backNavigatesActive());
    }
}

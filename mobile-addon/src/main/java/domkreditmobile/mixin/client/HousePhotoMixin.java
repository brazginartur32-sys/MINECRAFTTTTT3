package domkreditmobile.mixin.client;

import com.mavmavcat.domkredit.client.HousePhoto;
import domkreditmobile.DomKreditMobile;
import domkreditmobile.MobileConfig;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Фото дома в каталоге — картинка в несколько тысяч пикселей, которую оригинал каждый кадр
 * рисует сотнями отдельных прямоугольников. Тот же массив пикселей один раз загружаем в
 * текстуру и рисуем одним квадратом (без сглаживания — картинка выглядит точно так же).
 */
@Mixin(value = HousePhoto.class, remap = false)
public abstract class HousePhotoMixin {
    @Shadow @Final public int width;
    @Shadow @Final public int height;
    @Shadow @Final private int[] px;

    @Unique private Identifier domkreditmobile$texture;
    @Unique private boolean domkreditmobile$failed;
    @Unique private static int domkreditmobile$counter;

    @Inject(method = "draw", at = @At("HEAD"), cancellable = true)
    private void domkreditmobile$drawCached(GuiGraphics g, int x, int y, int w, int h, boolean withSky, CallbackInfo ci) {
        if (!MobileConfig.get().photoTextures || this.domkreditmobile$failed || this.width <= 0 || this.height <= 0) {
            return;
        }
        Identifier tex = this.domkreditmobile$texture();
        if (tex == null) {
            return;
        }
        if (withSky) {
            g.fillGradient(x, y, x + w, y + h, -8468238, -2756869);
            g.fill(x, y + h - 4, x + w, y + h, -9721284);
        }
        float scale = Math.min((float) (w - 4) / this.width, (float) (h - 4) / this.height);
        int dw = (int) (this.width * scale);
        int dh = (int) (this.height * scale);
        float ox = x + (w - dw) / 2.0F;
        float oy = y + h - dh - 2;
        g.pose().pushMatrix();
        g.pose().translate(ox, oy);
        g.pose().scale(scale, scale);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0.0F, 0.0F, this.width, this.height, this.width, this.height);
        g.pose().popMatrix();
        ci.cancel();
    }

    @Unique
    private Identifier domkreditmobile$texture() {
        if (this.domkreditmobile$texture != null) {
            return this.domkreditmobile$texture;
        }
        try {
            NativeImage img = new NativeImage(this.width, this.height, true);
            for (int j = 0; j < this.height; j++) {
                for (int i = 0; i < this.width; i++) {
                    img.setPixel(i, j, this.px[j * this.width + i]);
                }
            }
            Identifier id = Identifier.fromNamespaceAndPath(DomKreditMobile.MOD_ID, "house_photo/" + (domkreditmobile$counter++));
            DynamicTexture dyn = new DynamicTexture(() -> "domkredit_mobile house photo " + id, img);
            Minecraft.getInstance().getTextureManager().register(id, dyn);
            this.domkreditmobile$texture = id;
            return id;
        } catch (Throwable t) {
            DomKreditMobile.LOGGER.warn("Не удалось сделать текстуру фото дома, рисую по-старому", t);
            this.domkreditmobile$failed = true;
            return null;
        }
    }
}

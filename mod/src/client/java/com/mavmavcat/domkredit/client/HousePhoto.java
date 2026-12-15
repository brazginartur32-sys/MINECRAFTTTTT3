package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.mobile.MobileConfig;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.HouseType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

@Environment(EnvType.CLIENT)
public final class HousePhoto {
    private static final Map<String, HousePhoto> CACHE = new HashMap<>();
    public final int width;
    public final int height;
    private final int[] px;
    private Identifier texture;
    private boolean textureFailed;
    private static int textureCounter;

    private HousePhoto(int width, int height) {
        this.width = width;
        this.height = height;
        this.px = new int[width * height];
    }

    public static HousePhoto of(HouseType type, boolean furnished) {
        return CACHE.computeIfAbsent(type.id + furnished, k -> render(type.blueprint(furnished)));
    }

    private static HousePhoto render(Blueprint b) {
        int hTotal = b.height - b.minY;
        HousePhoto img = new HousePhoto(b.width * 2 + b.depth + 1, hTotal * 2 + b.depth + 2);
        List<HousePhoto.Cell> cells = new ArrayList<>();
        b.forEach((x, y, z, s) -> cells.add(new HousePhoto.Cell(x, y, z, s)));
        cells.sort((a, cx) -> {
            if (a.z != cx.z) {
                return Integer.compare(cx.z, a.z);
            } else {
                return a.y != cx.y ? Integer.compare(a.y, cx.y) : Integer.compare(cx.x, a.x);
            }
        });

        for (HousePhoto.Cell c : cells) {
            int color = colorOf(c.s);
            if (color != 0) {
                int sx = (b.width - 1 - c.x) * 2 + c.z;
                int sy = (b.height - 1 - c.y) * 2 + (b.depth - 1 - c.z) + 1;
                img.put(sx, sy, shade(color, 0.92));
                img.put(sx + 1, sy, shade(color, 0.92));
                img.put(sx, sy + 1, shade(color, 0.85));
                img.put(sx + 1, sy + 1, shade(color, 0.85));
                img.put(sx + 1, sy - 1, shade(color, 1.12));
                img.put(sx + 2, sy - 1, shade(color, 1.12));
                img.put(sx + 2, sy, shade(color, 0.66));
                img.put(sx + 2, sy + 1, shade(color, 0.62));
            }
        }

        return img;
    }

    private void put(int x, int y, int argb) {
        if (x >= 0 && y >= 0 && x < this.width && y < this.height) {
            int i = y * this.width + x;
            int a = argb >>> 24;
            if (a < 250 && this.px[i] != 0) {
                int old = this.px[i];
                float t = a / 255.0F;
                int r = (int)((argb >> 16 & 0xFF) * t + (old >> 16 & 0xFF) * (1.0F - t));
                int g = (int)((argb >> 8 & 0xFF) * t + (old >> 8 & 0xFF) * (1.0F - t));
                int bl = (int)((argb & 0xFF) * t + (old & 0xFF) * (1.0F - t));
                this.px[i] = 0xFF000000 | r << 16 | g << 8 | bl;
            } else {
                this.px[i] = argb;
            }
        }
    }

    private static int colorOf(BlockState s) {
        if (s.is(Blocks.WATER)) {
            return -1338018076;
        } else {
            MapColor mc = s.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (mc != null && mc != MapColor.NONE && mc.col != 0) {
                return 0xFF000000 | mc.col;
            } else {
                String id = s.getBlock().getDescriptionId();
                if (id.contains("glass")) {
                    return 1891624693;
                } else {
                    return !id.contains("lantern") && !id.contains("end_rod") ? 0 : -8054;
                }
            }
        }
    }

    private static int shade(int argb, double f) {
        int a = argb & 0xFF000000;
        int r = (int)Math.min(255.0, (argb >> 16 & 0xFF) * f);
        int g = (int)Math.min(255.0, (argb >> 8 & 0xFF) * f);
        int b = (int)Math.min(255.0, (argb & 0xFF) * f);
        return a | r << 16 | g << 8 | b;
    }

    public void draw(GuiGraphics g, int x, int y, int w, int h, boolean withSky) {
        if (withSky) {
            g.fillGradient(x, y, x + w, y + h, -8468238, -2756869);
            g.fill(x, y + h - 4, x + w, y + h, -9721284);
        }

        float scale = Math.min((float)(w - 4) / this.width, (float)(h - 4) / this.height);
        int dw = (int)(this.width * scale);
        int dh = (int)(this.height * scale);
        float ox = x + (w - dw) / 2.0F;
        float oy = y + h - dh - 2;
        g.pose().pushMatrix();
        g.pose().translate(ox, oy);
        g.pose().scale(scale, scale);
        Identifier tex = MobileConfig.get().photoTextures ? this.texture() : null;
        if (tex != null) {
            // Та же картинка одним квадратом вместо сотен прямоугольников каждый кадр.
            g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0.0F, 0.0F, this.width, this.height, this.width, this.height);
        } else {
            for (int j = 0; j < this.height; j++) {
                int i = 0;

                while (i < this.width) {
                    int c = this.px[j * this.width + i];
                    if (c == 0) {
                        i++;
                    } else {
                        int start = i;

                        while (i < this.width && this.px[j * this.width + i] == c) {
                            i++;
                        }

                        g.fill(start, j, i, j + 1, c);
                    }
                }
            }
        }

        g.pose().popMatrix();
    }

    private Identifier texture() {
        if (this.texture != null || this.textureFailed || this.width <= 0 || this.height <= 0) {
            return this.texture;
        }

        try {
            NativeImage img = new NativeImage(this.width, this.height, true);
            for (int j = 0; j < this.height; j++) {
                for (int i = 0; i < this.width; i++) {
                    img.setPixel(i, j, this.px[j * this.width + i]);
                }
            }

            Identifier id = DomKredit.id("house_photo/" + textureCounter++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "domkredit house photo " + id, img));
            this.texture = id;
        } catch (Throwable t) {
            DomKredit.LOGGER.warn("Фото дома: текстура не создалась, рисую по-старому", t);
            this.textureFailed = true;
        }

        return this.texture;
    }


    @Environment(EnvType.CLIENT)
    private record Cell(int x, int y, int z, BlockState s) {
    }
}

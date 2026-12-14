package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.taxi.TaxiEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class TaxiRenderer extends MobRenderer<TaxiEntity, CarRenderer.State, CarRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(DomKredit.id("car_taxi"), "main");
    private static final Identifier TEXTURE = DomKredit.id("textures/entity/car_taxi.png");

    public TaxiRenderer(Context context) {
        super(context, new CarRenderer.Model(context.bakeLayer(LAYER)), 1.1F);
    }

    public Identifier getTextureLocation(CarRenderer.State state) {
        return TEXTURE;
    }

    public CarRenderer.State createRenderState() {
        return new CarRenderer.State();
    }
}

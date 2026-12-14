package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.car.CarType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class CarRenderer extends MobRenderer<CarEntity, CarRenderer.State, CarRenderer.Model> {
    private final Identifier texture;

    public static ModelLayerLocation layer(CarType t) {
        return new ModelLayerLocation(DomKredit.id("car_" + t.id), "main");
    }

    public CarRenderer(Context context, CarType type) {
        super(context, new CarRenderer.Model(context.bakeLayer(layer(type))), type.width * 0.6F);
        this.texture = DomKredit.id("textures/entity/car_" + type.id + ".png");
    }

    public Identifier getTextureLocation(CarRenderer.State state) {
        return this.texture;
    }

    public CarRenderer.State createRenderState() {
        return new CarRenderer.State();
    }

    @Environment(EnvType.CLIENT)
    public static class Model extends EntityModel<CarRenderer.State> {
        private final ModelPart[] wheels;

        public Model(ModelPart root) {
            super(root, RenderTypes::entityCutout);
            this.wheels = new ModelPart[]{root.getChild("wheel_fl"), root.getChild("wheel_fr"), root.getChild("wheel_bl"), root.getChild("wheel_br")};
        }

        public void setupAnim(CarRenderer.State state) {
            super.setupAnim(state);

            for (ModelPart w : this.wheels) {
                w.xRot = state.walkAnimationPos * 1.2F;
            }
        }
    }

    @Environment(EnvType.CLIENT)
    public static class State extends LivingEntityRenderState {
    }
}

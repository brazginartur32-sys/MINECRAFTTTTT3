package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

/** Машина патруля: половины мигалки загораются по очереди. */
@Environment(EnvType.CLIENT)
public class PatrolCarRenderer extends MobRenderer<PatrolCarEntity, CarRenderer.State, CarRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(DomKredit.id("car_police"), "main");
    private static final Identifier TEXTURE = DomKredit.id("textures/entity/car_police.png");

    public PatrolCarRenderer(Context context) {
        super(context, new Model(context.bakeLayer(LAYER)), 1.1F);
    }

    @Override
    public Identifier getTextureLocation(CarRenderer.State state) {
        return TEXTURE;
    }

    @Override
    public CarRenderer.State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PatrolCarEntity car, CarRenderer.State state, float partial) {
        super.extractRenderState(car, state, partial);
        if (state instanceof State s) {
            int beat = car.tickCount % 10;
            s.red = car.siren() && beat < 5;
            s.blue = car.siren() && beat >= 5;
        }
    }

    @Environment(EnvType.CLIENT)
    public static class Model extends CarRenderer.Model {
        private final ModelPart[] parts;

        public Model(ModelPart root) {
            super(root);
            this.parts = new ModelPart[]{root.getChild("flash_r"), root.getChild("dim_r"), root.getChild("flash_b"), root.getChild("dim_b")};
        }

        @Override
        public void setupAnim(CarRenderer.State state) {
            super.setupAnim(state);
            boolean red = state instanceof State s && s.red;
            boolean blue = state instanceof State s && s.blue;
            this.parts[0].visible = red;
            this.parts[1].visible = !red;
            this.parts[2].visible = blue;
            this.parts[3].visible = !blue;
        }
    }

    @Environment(EnvType.CLIENT)
    public static class State extends CarRenderer.State {
        boolean red;
        boolean blue;
    }
}

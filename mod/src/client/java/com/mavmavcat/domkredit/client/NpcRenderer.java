package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.client.renderer.entity.state.HoldingEntityRenderState;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class NpcRenderer<T extends ModNpc> extends MobRenderer<T, VillagerRenderState, VillagerModel> {
    private final Identifier texture;

    public NpcRenderer(Context context, ModelLayerLocation layer, Identifier texture) {
        super(context, new Body(context.bakeLayer(layer)), 0.5F);
        this.texture = texture;
        this.addLayer(new CrossedArmsItemLayer<>(this));
    }

    public Identifier getTextureLocation(VillagerRenderState state) {
        return this.texture;
    }

    public VillagerRenderState createRenderState() {
        return new NpcState();
    }

    public void extractRenderState(T entity, VillagerRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        HoldingEntityRenderState.extractHoldingEntityRenderState(entity, state, this.itemModelResolver);
        state.isUnhappy = false;
        if (state instanceof NpcState s) {
            s.seated = entity.getVehicle() instanceof PatrolCarEntity;
            s.speech = Bubble.of(this.getFont(), entity, state.distanceToCameraSq);
        }
    }

    @Override
    public void submit(VillagerRenderState state, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector out, net.minecraft.client.renderer.state.CameraRenderState camera) {
        super.submit(state, pose, out, camera);
        if (state instanceof NpcState s) {
            Bubble.submit(this.getFont(), s.speech, state.nameTag == null ? 2.25 : 2.57, state.lightCoords, pose, out, camera);
        }
    }

    /** Конвоир за спиной задержанного загораживал бы весь экран: пока он вплотную к камере, его не рисуем. */
    @Override
    public boolean shouldRender(T entity, Frustum frustum, double x, double y, double z) {
        return !CustodyClient.blocks(entity, x, y, z) && super.shouldRender(entity, frustum, x, y, z);
    }

    /** В машине имя соседа закрывало бы пол-экрана. */
    @Override
    protected boolean shouldShowName(T entity, double distance) {
        return !(entity.getVehicle() instanceof PatrolCarEntity) && super.shouldShowName(entity, distance);
    }

    /** Сидящим в машине ноги не рисуем: у жителя нет сидячей позы. */
    @Environment(EnvType.CLIENT)
    private static class Body extends VillagerModel {
        private final ModelPart[] legs;

        Body(ModelPart root) {
            super(root);
            this.legs = new ModelPart[]{root.getChild("right_leg"), root.getChild("left_leg")};
        }

        @Override
        public void setupAnim(VillagerRenderState state) {
            super.setupAnim(state);
            boolean seated = state instanceof NpcState s && s.seated;
            this.legs[0].visible = !seated;
            this.legs[1].visible = !seated;
        }
    }

    @Environment(EnvType.CLIENT)
    public static class NpcState extends VillagerRenderState {
        boolean seated;
        java.util.List<net.minecraft.util.FormattedCharSequence> speech = java.util.List.of();
    }
}

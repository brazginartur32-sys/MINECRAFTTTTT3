package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.entity.ModNpc;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.npc.VillagerModel;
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
        super(context, new VillagerModel(context.bakeLayer(layer)), 0.5F);
        this.texture = texture;
        this.addLayer(new CrossedArmsItemLayer<>(this));
    }

    public Identifier getTextureLocation(VillagerRenderState state) {
        return this.texture;
    }

    public VillagerRenderState createRenderState() {
        return new VillagerRenderState();
    }

    public void extractRenderState(T entity, VillagerRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        HoldingEntityRenderState.extractHoldingEntityRenderState(entity, state, this.itemModelResolver);
        state.isUnhappy = false;
    }
}

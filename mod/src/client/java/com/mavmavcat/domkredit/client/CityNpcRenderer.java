package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.rail.CityNpcEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.state.HoldingEntityRenderState;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class CityNpcRenderer extends MobRenderer<CityNpcEntity, CityNpcRenderer.State, VillagerModel> {
    private static final Identifier[] SKINS = new Identifier[13];

    public CityNpcRenderer(Context context) {
        super(context, new VillagerModel(context.bakeLayer(ModelLayers.VILLAGER)), 0.5F);
    }

    public Identifier getTextureLocation(CityNpcRenderer.State state) {
        return SKINS[Math.floorMod(state.skin, SKINS.length)];
    }

    public CityNpcRenderer.State createRenderState() {
        return new CityNpcRenderer.State();
    }

    public void extractRenderState(CityNpcEntity entity, CityNpcRenderer.State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        HoldingEntityRenderState.extractHoldingEntityRenderState(entity, state, this.itemModelResolver);
        state.isUnhappy = false;
        state.skin = entity.skin();
    }

    static {
        for (int i = 0; i < SKINS.length; i++) {
            SKINS[i] = DomKredit.id("textures/entity/city_" + i + ".png");
        }
    }

    @Environment(EnvType.CLIENT)
    public static class State extends VillagerRenderState {
        int skin;
    }
}

package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;

/** Полицейские и военные: форма зависит от службы. */
@Environment(EnvType.CLIENT)
public class OfficerRenderer extends NpcRenderer<OfficerEntity> {
    private static final Identifier[] SKINS = new Identifier[]{
        DomKredit.id("textures/entity/police.png"), DomKredit.id("textures/entity/soldier_0.png"), DomKredit.id("textures/entity/soldier_1.png"),
        DomKredit.id("textures/entity/worker.png"), DomKredit.id("textures/entity/judge.png"), DomKredit.id("textures/entity/prosecutor.png"),
        DomKredit.id("textures/entity/lawyer.png"), DomKredit.id("textures/entity/investigator.png"), DomKredit.id("textures/entity/clerk.png"),
        DomKredit.id("textures/entity/convoy.png"), DomKredit.id("textures/entity/inmate.png"), DomKredit.id("textures/entity/cook.png"),
        DomKredit.id("textures/entity/medic.png"), DomKredit.id("textures/entity/city_3.png"), DomKredit.id("textures/entity/city_7.png"),
        DomKredit.id("textures/entity/resident.png"), DomKredit.id("textures/entity/guard.png")
    };

    public OfficerRenderer(Context context) {
        super(context, ModelLayers.VILLAGER, SKINS[0]);
    }

    @Override
    public Identifier getTextureLocation(VillagerRenderState state) {
        return SKINS[state instanceof State s ? Math.floorMod(s.skin, SKINS.length) : 0];
    }

    @Override
    public VillagerRenderState createRenderState() {
        return new OfficerRenderer.State();
    }

    @Override
    public void extractRenderState(OfficerEntity entity, VillagerRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        if (state instanceof State s) {
            s.skin = entity.skin();
        }
    }

    @Environment(EnvType.CLIENT)
    public static class State extends NpcRenderer.NpcState {
        int skin;
    }
}

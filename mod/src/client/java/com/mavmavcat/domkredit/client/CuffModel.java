package com.mavmavcat.domkredit.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

/** Браслет наручников вокруг руки игрока. */
@Environment(EnvType.CLIENT)
final class CuffModel {
    private CuffModel() {
    }

    static ModelPart ring() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("ring", CubeListBuilder.create().texOffs(0, 0).addBox(-2.6F, -0.6F, -2.6F, 5.2F, 1.4F, 5.2F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 32, 32).bakeRoot().getChild("ring");
    }
}

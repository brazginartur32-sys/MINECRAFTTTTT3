package com.mavmavcat.domkredit.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

@Environment(EnvType.CLIENT)
public final class CarModels {
    private CarModels() {
    }

    public static LayerDefinition mini() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-13.0F, 10.0F, -22.0F, 26.0F, 10.0F, 44.0F), PartPose.ZERO);
        root.addOrReplaceChild("cabin", CubeListBuilder.create().texOffs(140, 0).addBox(-12.0F, 0.0F, -10.0F, 24.0F, 10.0F, 26.0F), PartPose.ZERO);
        root.addOrReplaceChild("bumper_f", CubeListBuilder.create().texOffs(112, 54).addBox(-12.0F, 17.0F, -23.0F, 24.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("bumper_b", CubeListBuilder.create().texOffs(162, 54).addBox(-12.0F, 17.0F, 22.0F, 24.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("mirror_l", CubeListBuilder.create().texOffs(212, 54).addBox(13.0F, 8.0F, -9.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild("mirror_r", CubeListBuilder.create().texOffs(220, 54).addBox(-15.0F, 8.0F, -9.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild(
            "wheel_fl", CubeListBuilder.create().texOffs(0, 54).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(12.0F, 19.0F, -14.0F)
        );
        root.addOrReplaceChild(
            "wheel_fr", CubeListBuilder.create().texOffs(28, 54).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(-12.0F, 19.0F, -14.0F)
        );
        root.addOrReplaceChild(
            "wheel_bl", CubeListBuilder.create().texOffs(56, 54).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(12.0F, 19.0F, 14.0F)
        );
        root.addOrReplaceChild(
            "wheel_br", CubeListBuilder.create().texOffs(84, 54).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(-12.0F, 19.0F, 14.0F)
        );
        return LayerDefinition.create(mesh, 256, 256);
    }

    public static LayerDefinition sedan() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-14.0F, 11.0F, -29.0F, 28.0F, 9.0F, 58.0F), PartPose.ZERO);
        root.addOrReplaceChild("cabin", CubeListBuilder.create().texOffs(0, 67).addBox(-13.0F, 1.0F, -10.0F, 26.0F, 10.0F, 24.0F), PartPose.ZERO);
        root.addOrReplaceChild("bumper_f", CubeListBuilder.create().texOffs(0, 101).addBox(-13.0F, 17.0F, -30.0F, 26.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("bumper_b", CubeListBuilder.create().texOffs(54, 101).addBox(-13.0F, 17.0F, 29.0F, 26.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("mirror_l", CubeListBuilder.create().texOffs(108, 101).addBox(14.0F, 9.0F, -9.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild("mirror_r", CubeListBuilder.create().texOffs(116, 101).addBox(-16.0F, 9.0F, -9.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild(
            "wheel_fl", CubeListBuilder.create().texOffs(100, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(13.0F, 19.0F, -19.0F)
        );
        root.addOrReplaceChild(
            "wheel_fr", CubeListBuilder.create().texOffs(128, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(-13.0F, 19.0F, -19.0F)
        );
        root.addOrReplaceChild(
            "wheel_bl", CubeListBuilder.create().texOffs(156, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(13.0F, 19.0F, 19.0F)
        );
        root.addOrReplaceChild(
            "wheel_br", CubeListBuilder.create().texOffs(184, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(-13.0F, 19.0F, 19.0F)
        );
        return LayerDefinition.create(mesh, 256, 256);
    }

    public static LayerDefinition suv() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-15.0F, 5.0F, -30.0F, 30.0F, 12.0F, 60.0F), PartPose.ZERO);
        root.addOrReplaceChild("cabin", CubeListBuilder.create().texOffs(0, 72).addBox(-14.0F, -7.0F, -12.0F, 28.0F, 12.0F, 38.0F), PartPose.ZERO);
        root.addOrReplaceChild("bumper_f", CubeListBuilder.create().texOffs(164, 122).addBox(-14.0F, 14.0F, -31.0F, 28.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("bumper_b", CubeListBuilder.create().texOffs(0, 150).addBox(-14.0F, 14.0F, 30.0F, 28.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("mirror_l", CubeListBuilder.create().texOffs(58, 150).addBox(15.0F, 3.0F, -11.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild("mirror_r", CubeListBuilder.create().texOffs(66, 150).addBox(-17.0F, 3.0F, -11.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild(
            "wheel_fl", CubeListBuilder.create().texOffs(0, 122).addBox(-2.0F, -7.0F, -7.0F, 4.0F, 14.0F, 14.0F), PartPose.offset(14.0F, 17.0F, -19.0F)
        );
        root.addOrReplaceChild(
            "wheel_fr", CubeListBuilder.create().texOffs(36, 122).addBox(-2.0F, -7.0F, -7.0F, 4.0F, 14.0F, 14.0F), PartPose.offset(-14.0F, 17.0F, -19.0F)
        );
        root.addOrReplaceChild(
            "wheel_bl", CubeListBuilder.create().texOffs(72, 122).addBox(-2.0F, -7.0F, -7.0F, 4.0F, 14.0F, 14.0F), PartPose.offset(14.0F, 17.0F, 19.0F)
        );
        root.addOrReplaceChild(
            "wheel_br", CubeListBuilder.create().texOffs(108, 122).addBox(-2.0F, -7.0F, -7.0F, 4.0F, 14.0F, 14.0F), PartPose.offset(-14.0F, 17.0F, 19.0F)
        );
        root.addOrReplaceChild("rack", CubeListBuilder.create().texOffs(132, 72).addBox(-13.0F, -9.0F, -11.0F, 26.0F, 2.0F, 36.0F), PartPose.ZERO);
        root.addOrReplaceChild("spare", CubeListBuilder.create().texOffs(144, 122).addBox(-4.0F, 6.0F, 31.0F, 8.0F, 8.0F, 2.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 256, 256);
    }

    public static LayerDefinition sport() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-15.0F, 14.0F, -30.0F, 30.0F, 7.0F, 60.0F), PartPose.ZERO);
        root.addOrReplaceChild("cabin", CubeListBuilder.create().texOffs(0, 67).addBox(-14.0F, 6.0F, -6.0F, 28.0F, 8.0F, 20.0F), PartPose.ZERO);
        root.addOrReplaceChild("bumper_f", CubeListBuilder.create().texOffs(64, 95).addBox(-14.0F, 18.0F, -31.0F, 28.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("bumper_b", CubeListBuilder.create().texOffs(122, 95).addBox(-14.0F, 18.0F, 30.0F, 28.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("mirror_l", CubeListBuilder.create().texOffs(180, 95).addBox(15.0F, 12.0F, -5.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild("mirror_r", CubeListBuilder.create().texOffs(188, 95).addBox(-17.0F, 12.0F, -5.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild(
            "wheel_fl", CubeListBuilder.create().texOffs(96, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(14.0F, 19.0F, -20.0F)
        );
        root.addOrReplaceChild(
            "wheel_fr", CubeListBuilder.create().texOffs(124, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(-14.0F, 19.0F, -20.0F)
        );
        root.addOrReplaceChild(
            "wheel_bl", CubeListBuilder.create().texOffs(152, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(14.0F, 19.0F, 20.0F)
        );
        root.addOrReplaceChild(
            "wheel_br", CubeListBuilder.create().texOffs(180, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(-14.0F, 19.0F, 20.0F)
        );
        root.addOrReplaceChild("spoiler", CubeListBuilder.create().texOffs(0, 95).addBox(-14.0F, 10.0F, 26.0F, 28.0F, 1.0F, 4.0F), PartPose.ZERO);
        root.addOrReplaceChild("spoiler_posts", CubeListBuilder.create().texOffs(196, 95).addBox(-6.0F, 11.0F, 27.0F, 12.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("scoop", CubeListBuilder.create().texOffs(208, 67).addBox(-4.0F, 13.0F, -24.0F, 8.0F, 1.0F, 8.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 256, 256);
    }

    public static LayerDefinition taxi() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-14.0F, 11.0F, -29.0F, 28.0F, 9.0F, 58.0F), PartPose.ZERO);
        root.addOrReplaceChild("cabin", CubeListBuilder.create().texOffs(0, 67).addBox(-13.0F, 1.0F, -10.0F, 26.0F, 10.0F, 24.0F), PartPose.ZERO);
        root.addOrReplaceChild("bumper_f", CubeListBuilder.create().texOffs(0, 101).addBox(-13.0F, 17.0F, -30.0F, 26.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("bumper_b", CubeListBuilder.create().texOffs(54, 101).addBox(-13.0F, 17.0F, 29.0F, 26.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("mirror_l", CubeListBuilder.create().texOffs(108, 101).addBox(14.0F, 9.0F, -9.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild("mirror_r", CubeListBuilder.create().texOffs(116, 101).addBox(-16.0F, 9.0F, -9.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        root.addOrReplaceChild(
            "wheel_fl", CubeListBuilder.create().texOffs(100, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(13.0F, 19.0F, -19.0F)
        );
        root.addOrReplaceChild(
            "wheel_fr", CubeListBuilder.create().texOffs(128, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(-13.0F, 19.0F, -19.0F)
        );
        root.addOrReplaceChild(
            "wheel_bl", CubeListBuilder.create().texOffs(156, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(13.0F, 19.0F, 19.0F)
        );
        root.addOrReplaceChild(
            "wheel_br", CubeListBuilder.create().texOffs(184, 67).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 10.0F, 10.0F), PartPose.offset(-13.0F, 19.0F, 19.0F)
        );
        root.addOrReplaceChild("sign", CubeListBuilder.create().texOffs(212, 67).addBox(-6.0F, -3.0F, 0.0F, 12.0F, 4.0F, 4.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 256, 256);
    }
}

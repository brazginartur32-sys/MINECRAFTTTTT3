package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.entity.Act;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** Лицо жителя, но руки и ноги отдельные, с локтями и коленями: такие люди дерутся, отжимаются, едят и ходят строем. */
@Environment(EnvType.CLIENT)
public class PersonModel extends EntityModel<PersonState> implements ArmedModel<PersonState>, HeadedModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(DomKredit.id("person"), "main");
    private static final float PI = (float)Math.PI;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart jacket;
    private final ModelPart robe;
    /** Правая и левая: плечо, предплечье, бедро, голень. */
    private final ModelPart[] arm = new ModelPart[2];
    private final ModelPart[] fore = new ModelPart[2];
    private final ModelPart[] leg = new ModelPart[2];
    private final ModelPart[] shin = new ModelPart[2];

    public PersonModel(ModelPart root) {
        super(root);
        this.head = root.getChild("head");
        this.body = root.getChild("body");
        this.jacket = this.body.getChild("jacket");
        this.robe = this.body.getChild("robe");
        for (int i = 0; i < 2; i++) {
            String side = i == 0 ? "right" : "left";
            this.arm[i] = root.getChild(side + "_arm");
            this.fore[i] = this.arm[i].getChild("fore");
            this.leg[i] = root.getChild(side + "_leg");
            this.shin[i] = this.leg[i].getChild("shin");
        }
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F), PartPose.ZERO);
        PartDefinition hat = head.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(32, 0).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F, new CubeDeformation(0.51F)), PartPose.ZERO);
        hat.addOrReplaceChild("hat_rim", CubeListBuilder.create().texOffs(30, 47).addBox(-8.0F, -8.0F, -6.0F, 16.0F, 16.0F, 1.0F), PartPose.rotation(-PI / 2.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(24, 0).addBox(-1.0F, -1.0F, -6.0F, 2.0F, 4.0F, 2.0F), PartPose.offset(0.0F, -2.0F, 0.0F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 20).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 12.0F, 6.0F), PartPose.ZERO);
        body.addOrReplaceChild("jacket", CubeListBuilder.create().texOffs(0, 38).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 13.0F, 6.0F, new CubeDeformation(0.45F)), PartPose.ZERO);
        body.addOrReplaceChild("robe", CubeListBuilder.create().texOffs(0, 38).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 20.0F, 6.0F, new CubeDeformation(0.5F)), PartPose.ZERO);
        for (int i = 0; i < 2; i++) {
            boolean left = i == 1;
            String side = left ? "left" : "right";
            float x = left ? -1.0F : -3.0F;
            PartDefinition arm = root.addOrReplaceChild(
                side + "_arm", CubeListBuilder.create().texOffs(64, 0).mirror(left).addBox(x, -2.0F, -2.0F, 4.0F, 6.0F, 4.0F), PartPose.offset(left ? 5.0F : -5.0F, 2.0F, 0.0F)
            );
            arm.addOrReplaceChild(
                "fore", CubeListBuilder.create().texOffs(64, 16).mirror(left).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(-0.06F)), PartPose.offset(left ? 1.0F : -1.0F, 4.0F, 0.0F)
            );
            PartDefinition leg = root.addOrReplaceChild(
                side + "_leg", CubeListBuilder.create().texOffs(80, 0).mirror(left).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F), PartPose.offset(left ? 2.0F : -2.0F, 12.0F, 0.0F)
            );
            leg.addOrReplaceChild("shin", CubeListBuilder.create().texOffs(80, 16).mirror(left).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(-0.06F)), PartPose.offset(0.0F, 6.0F, 0.0F));
        }

        return LayerDefinition.create(mesh, 128, 64);
    }

    @Override
    public ModelPart getHead() {
        return this.head;
    }

    @Override
    public void translateToHand(PersonState state, HumanoidArm side, PoseStack pose) {
        int i = side == HumanoidArm.RIGHT ? 0 : 1;
        this.root().translateAndRotate(pose);
        this.arm[i].translateAndRotate(pose);
        this.fore[i].translateAndRotate(pose);
        // слой предмета ждёт кисть на десять пикселей ниже плеча и чуть сбоку, а у нас — шесть от локтя и посередине
        pose.translate((i == 0 ? 1.0F : -1.0F) / 16.0F, -4.0F / 16.0F, 0.0F);
    }

    /** К запястью: правому или левому. */
    public void wrist(int i, PoseStack pose) {
        this.root().translateAndRotate(pose);
        this.arm[i].translateAndRotate(pose);
        this.fore[i].translateAndRotate(pose);
        pose.translate(0.0F, 3.6F / 16.0F, 0.0F);
    }

    private void arms(float x, float y, float z, float bend) {
        for (int i = 0; i < 2; i++) {
            this.arm(i, x, y, z, bend);
        }
    }

    /** z — в сторону от тела, y — внутрь к середине, bend — сгиб локтя вперёд. */
    private void arm(int i, float x, float y, float z, float bend) {
        float k = i == 0 ? 1.0F : -1.0F;
        this.arm[i].xRot = x;
        this.arm[i].yRot = -y * k;
        this.arm[i].zRot = z * k;
        this.fore[i].xRot = -bend;
        this.fore[i].yRot = 0.0F;
        this.fore[i].zRot = 0.0F;
    }

    private void legs(float x, float z, float bend) {
        for (int i = 0; i < 2; i++) {
            this.leg(i, x, z, bend);
        }
    }

    private void leg(int i, float x, float z, float bend) {
        this.leg[i].xRot = x;
        this.leg[i].yRot = 0.0F;
        this.leg[i].zRot = z * (i == 0 ? 1.0F : -1.0F);
        this.shin[i].xRot = bend;
    }

    @Override
    public void setupAnim(PersonState s) {
        super.setupAnim(s);
        this.robe.visible = s.robe;
        this.jacket.visible = !s.robe;
        this.head.yRot = s.yRot * PI / 180.0F;
        this.head.xRot = s.xRot * PI / 180.0F;
        this.head.zRot = 0.0F;
        this.body.xRot = 0.0F;
        this.body.yRot = 0.0F;
        float t = s.ageInTicks + s.phase;
        float walk = Mth.cos(s.walkAnimationPos * 0.6662F);
        float speed = Math.min(1.0F, s.walkAnimationSpeed);
        for (int i = 0; i < 2; i++) {
            float k = i == 0 ? walk : -walk;
            this.leg(i, k * 1.1F * speed, 0.0F, Math.max(0.0F, -k) * 0.9F * speed);
            this.arm(i, -k * 0.85F * speed, 0.0F, 0.06F + 0.03F * Mth.cos(t * 0.09F), 0.12F + 0.35F * speed);
        }

        this.act(s, t, walk, speed);
        this.punch(s);
        if (s.seated) {
            this.legs(-1.5F, 0.08F, 1.45F);
            if (s.act != Act.CUFFED) {
                this.arms(-0.95F, 0.15F, 0.0F, 0.45F);
            }
        }
    }

    private void act(PersonState s, float t, float walk, float speed) {
        boolean still = speed < 0.12F;
        switch (s.act) {
            case Act.ATTENTION -> {
                if (still) {
                    this.arms(0.0F, 0.0F, 0.02F, 0.0F);
                    this.head.xRot -= 0.06F;
                }
            }
            case Act.BACK, Act.CUFFED -> this.arms(0.5F, -0.62F, 0.1F, -0.42F);
            case Act.CROSSED -> {
                if (still) {
                    this.arms(-0.75F, 0.45F, 0.0F, 1.35F);
                    this.arm[1].xRot = -0.88F;
                }
            }
            case Act.TALK -> {
                float a = Mth.sin(t * 0.23F);
                this.arm(0, -0.55F + a * 0.3F, 0.15F, 0.12F, 1.0F + 0.35F * Mth.sin(t * 0.31F));
                this.arm(1, -0.2F + 0.2F * Mth.sin(t * 0.17F + 1.0F), 0.0F, 0.1F, 0.7F + 0.3F * Mth.cos(t * 0.21F));
                this.head.xRot += 0.06F * Mth.sin(t * 0.35F);
            }
            case Act.FIGHT -> {
                float b = Mth.sin(t * 0.45F);
                this.arm(0, -0.95F + b * 0.08F, 0.25F, 0.05F, 1.75F);
                this.arm(1, -1.15F - b * 0.08F, 0.35F, 0.05F, 1.6F);
                if (still) {
                    this.leg(0, 0.28F + b * 0.05F, 0.12F, 0.35F);
                    this.leg(1, -0.35F + b * 0.05F, 0.12F, 0.35F);
                }

                this.body.yRot = 0.12F;
            }
            case Act.PUSHUP -> {
                float k = this.wave(t);
                this.arms(-1.42F + 0.75F * k, -0.1F, 0.25F + 0.55F * k, 0.05F + 1.35F * k);
                this.legs(0.0F, 0.04F, 0.0F);
                this.head.xRot = -0.55F;
                this.head.yRot = 0.0F;
            }
            case Act.PULLUP -> {
                float k = this.wave(t);
                this.arms(-2.95F + 0.25F * k, -0.05F, 0.35F * k + 0.08F, 0.05F + 1.5F * k);
                this.legs(0.18F, 0.04F, 0.75F);
                this.head.xRot = -0.35F;
            }
            case Act.SIT -> {
                this.legs(-1.45F, 0.1F, 1.4F);
                this.arms(-0.75F, 0.12F, 0.0F, 0.55F);
            }
            case Act.EAT -> {
                this.legs(-1.45F, 0.1F, 1.4F);
                float k = 0.5F + 0.5F * Mth.sin(t * 0.22F);
                this.arm(0, -0.75F - 0.4F * k, 0.4F, 0.0F, 0.55F + 1.35F * k);
                this.arm(1, -0.95F, 0.2F, 0.0F, 0.55F);
                this.head.xRot = 0.38F - 0.25F * k;
                this.head.yRot *= 0.4F;
            }
            case Act.SEW -> {
                if (still) {
                    float k = Mth.sin(t * 0.9F);
                    this.arm(0, -0.8F + 0.12F * k, 0.2F, 0.0F, 0.75F);
                    this.arm(1, -0.8F - 0.12F * k, 0.2F, 0.0F, 0.75F);
                    this.head.xRot = 0.42F;
                    this.head.yRot *= 0.3F;
                }
            }
            case Act.SWEEP -> {
                float k = Mth.sin(t * 0.26F);
                this.arm(0, -0.85F, 0.55F + 0.35F * k, 0.0F, 0.35F);
                this.arm(1, -0.75F, 0.35F - 0.35F * k, 0.0F, 0.6F);
                this.body.yRot = 0.22F * k;
                this.head.xRot = 0.35F;
            }
            case Act.READ -> {
                this.legs(-1.45F, 0.1F, 1.4F);
                this.arms(-0.85F, 0.3F, 0.0F, 1.0F);
                this.fore[0].xRot -= 0.35F * Math.max(0.0F, Mth.sin(t * 0.035F) - 0.8F) * 5.0F;
                this.head.xRot = 0.5F;
                this.head.yRot = 0.1F * Mth.sin(t * 0.06F);
            }
            case Act.HANDS -> {
                this.arms(-2.35F, -0.25F, 0.55F, 1.45F);
                this.head.xRot = 0.2F;
            }
            case Act.KNEEL -> {
                this.arms(-2.35F, -0.25F, 0.55F, 1.45F);
                this.legs(0.05F, 0.1F, 1.55F);
                this.head.xRot = 0.35F;
            }
            case Act.PRONE -> {
                this.arms(-2.55F, -0.25F, 0.6F, 1.35F);
                this.legs(0.0F, 0.16F, 0.0F);
                this.head.yRot = 0.7F;
                this.head.xRot = -0.1F;
            }
            case Act.PIN -> {
                float k = Mth.sin(t * 0.5F);
                this.leg(0, -0.1F, 0.12F, 1.6F);
                this.leg(1, -1.45F, 0.12F, 1.45F);
                this.arm(0, -0.75F + 0.08F * k, 0.3F, 0.0F, 0.15F);
                this.arm(1, -0.75F - 0.08F * k, 0.3F, 0.0F, 0.15F);
                this.body.xRot = 0.4F;
                this.head.xRot = 0.55F;
                this.head.yRot *= 0.3F;
            }
            case Act.HOLD -> {
                this.arm(0, -0.45F, -0.35F, 0.42F, 0.55F);
                this.arm(1, 0.0F + walk * 0.4F * speed, 0.0F, 0.06F, 0.2F);
            }
            case Act.HOLD_LEFT -> {
                this.arm(1, -0.45F, -0.35F, 0.42F, 0.55F);
                this.arm(0, -walk * 0.4F * speed, 0.0F, 0.06F, 0.2F);
            }
            case Act.SWING -> {
                this.arm(0, -2.75F, 0.1F, 0.2F, 0.9F);
                this.arm(1, -0.8F, 0.3F, 0.0F, 0.9F);
                if (still) {
                    this.leg(0, 0.3F, 0.1F, 0.25F);
                    this.leg(1, -0.35F, 0.1F, 0.3F);
                }
            }
            case Act.SPREAD -> {
                this.arms(0.0F, 0.0F, 1.5F, 0.0F);
                if (still) {
                    this.legs(0.0F, 0.28F, 0.0F);
                }
            }
            case Act.DOWN -> {
                this.arms(0.5F, -0.62F, 0.1F, -0.42F);
                this.legs(0.0F, 0.08F, 0.0F);
                this.head.yRot = 0.9F;
                this.head.xRot = -0.15F;
            }
            case Act.FRISK -> {
                float k = Mth.sin(t * 0.3F);
                this.arm(0, -1.1F + 0.5F * k, 0.1F, 0.1F, 0.4F);
                this.arm(1, -1.1F - 0.5F * k, 0.1F, 0.1F, 0.4F);
                this.head.xRot = 0.25F + 0.15F * k;
                if (still) {
                    this.legs(-0.2F, 0.08F, 0.4F);
                }
            }
            case Act.WRITE -> {
                this.arm(1, -0.85F, 0.55F, 0.0F, 0.75F);
                this.arm(0, -0.85F + 0.05F * Mth.sin(t * 0.9F), 0.45F + 0.12F * Mth.sin(t * 0.5F), 0.0F, 0.85F);
                this.head.xRot = 0.4F;
            }
            case Act.AIM -> {
                this.arm(0, -1.5F + this.head.xRot, 0.05F, 0.0F, 0.0F);
                this.arm(1, -1.45F + this.head.xRot, 0.65F, 0.0F, 0.15F);
                if (still) {
                    this.leg(0, 0.22F, 0.1F, 0.1F);
                    this.leg(1, -0.22F, 0.1F, 0.1F);
                }
            }
            case Act.CHEER -> {
                float k = Mth.sin(t * 0.55F);
                this.arm(0, -2.55F + 0.45F * k, 0.0F, 0.3F, 0.6F + 0.4F * k);
                this.arm(1, -2.55F - 0.45F * k, 0.0F, 0.3F, 0.6F - 0.4F * k);
                this.head.xRot -= 0.15F;
            }
            case Act.SHIELD -> {
                this.arm(1, -0.95F, 0.35F, 0.0F, 0.75F);
                this.arm(0, -0.5F + 0.08F * Mth.sin(t * 0.3F), 0.0F, 0.15F, 1.3F);
                if (still) {
                    this.legs(-0.25F, 0.12F, 0.5F);
                }
            }
            case Act.COWER -> {
                this.legs(-1.75F, 0.12F, 2.3F);
                this.arms(-2.3F + 0.05F * Mth.sin(t * 1.3F), 0.35F, 0.0F, 1.75F);
                this.body.xRot = 0.35F;
                this.head.xRot = 0.75F;
            }
            case Act.OUT -> {
                this.arm(0, -0.35F, 0.0F, 1.1F, 0.2F);
                this.arm(1, 0.1F, 0.0F, 0.75F, 0.3F);
                this.leg(0, 0.0F, 0.18F, 0.15F);
                this.leg(1, -0.35F, 0.1F, 0.7F);
                this.head.yRot = 0.55F;
                this.head.xRot = 0.1F;
            }
            case Act.LIE -> {
                this.arms(-0.3F, 0.55F, 0.05F, 0.75F);
                this.legs(0.0F, 0.04F, 0.0F);
                this.head.yRot = 0.0F;
                this.head.xRot = 0.12F + 0.03F * Mth.sin(t * 0.08F);
            }
            case Act.SQUAT -> {
                this.legs(-1.9F, 0.2F, 2.3F);
                this.arms(-1.05F, 0.15F, 0.0F, 0.5F);
            }
            case Act.BOX -> {
                float k = t * 0.42F % (2.0F * PI);
                float a = Math.max(0.0F, Mth.sin(k));
                float b = Math.max(0.0F, -Mth.sin(k));
                this.arm(0, -0.95F - 0.6F * a, 0.2F, 0.05F, 1.75F * (1.0F - a));
                this.arm(1, -0.95F - 0.6F * b, 0.2F, 0.05F, 1.75F * (1.0F - b));
                this.leg(0, 0.28F, 0.1F, 0.3F);
                this.leg(1, -0.32F, 0.1F, 0.3F);
                this.body.yRot = 0.3F * (b - a);
            }
            case Act.SALUTE -> {
                if (still) {
                    this.arm(0, -1.35F, 0.0F, 0.75F, 2.15F);
                    this.arm(1, 0.0F, 0.0F, 0.02F, 0.0F);
                }
            }
            case Act.RADIO -> {
                this.arm(0, -1.05F, 0.35F, 0.05F, 1.75F);
                this.head.xRot += 0.12F;
                this.head.zRot = 0.08F;
            }
            case Act.CARRY -> this.arms(-0.75F + 0.05F * walk * speed, 0.1F, 0.0F, 0.75F);
            case Act.DIG -> {
                float k = 0.5F + 0.5F * Mth.sin(t * 0.24F);
                this.arm(0, -0.5F - 0.8F * k, 0.45F, 0.0F, 0.45F);
                this.arm(1, -0.75F - 0.7F * k, 0.35F, 0.0F, 0.25F);
                this.body.xRot = 0.3F - 0.25F * k;
                this.head.xRot = 0.45F;
                if (still) {
                    this.leg(0, 0.18F, 0.08F, 0.2F);
                    this.leg(1, -0.35F, 0.08F, 0.45F);
                }
            }
            case Act.ARM, Act.ARM_UP, Act.ARM_DOWN -> {
                float lean = s.act == Act.ARM_UP ? 0.55F : s.act == Act.ARM_DOWN ? -0.6F : 0.0F;
                float shake = 0.05F * Mth.sin(t * 1.7F);
                this.legs(-1.45F, 0.12F, 1.4F);
                // локоть на столе, кисть поднята; кто одолевает — валит внутрь
                this.arm(0, -0.95F, 0.35F + lean * 0.35F, 0.0F, 1.15F);
                this.fore[0].zRot = -lean * 0.9F + shake;
                this.arm(1, -0.8F, 0.35F, 0.0F, 0.6F);
                this.body.xRot = 0.1F;
                this.head.xRot = 0.18F + shake;
                this.head.zRot = -lean * 0.35F;
            }
            case Act.JACK -> {
                float k = 0.5F - 0.5F * Mth.cos(t * 0.3F * 2.0F);
                this.arms(0.0F, 0.0F, 0.15F + 2.5F * k, 0.1F);
                this.legs(0.0F, 0.04F + 0.42F * k, 0.08F);
            }
            case Act.GUITAR -> {
                float k = Mth.sin(t * 0.55F);
                this.legs(-1.45F, 0.1F, 1.4F);
                this.leg(0, -1.55F, 0.12F, 1.5F);
                this.arm(0, -0.32F + 0.08F * k, 0.6F, 0.12F, 1.05F + 0.24F * k);
                this.arm(1, -0.85F, 0.1F, 0.35F, 1.05F + 0.06F * Mth.sin(t * 0.14F));
                this.head.xRot = 0.16F + 0.08F * Mth.sin(t * 0.275F);
                this.head.zRot = 0.07F * Mth.sin(t * 0.14F);
            }
            case Act.GUARD -> {
                this.arm(0, -0.6F, 0.45F, 0.05F, 0.9F);
                this.arm(1, -0.85F, 0.35F, 0.0F, 0.95F);
            }
            case Act.BENT -> {
                this.bend(1.3F);
                this.arms(2.6F + 0.05F * Mth.sin(t * 0.7F), 0.0F, -0.3F, 0.0F);
                this.head.xRot = 0.8F;
                this.head.yRot = 0.0F;
            }
            case Act.LIFT -> this.lift(0, t);
            case Act.LIFT_LEFT -> this.lift(1, t);
            case Act.LEGS -> {
                this.legs(-0.1F, 0.14F, 1.6F);
                this.arms(-0.95F + 0.05F * Mth.sin(t * 0.6F), 0.12F, 0.0F, 0.05F);
                this.bend(0.42F);
                this.head.xRot = 0.5F;
                this.head.yRot *= 0.3F;
            }
            case Act.POINT -> {
                this.arm(0, -1.5F + this.head.xRot, 0.04F + 0.04F * Mth.sin(t * 0.8F), 0.0F, 0.0F);
                this.arm(1, 0.25F, 0.55F, 0.45F, 1.15F);
                if (still) {
                    this.leg(0, 0.2F, 0.08F, 0.1F);
                    this.leg(1, -0.25F, 0.08F, 0.15F);
                }
            }
            case Act.LEAN -> {
                this.bend(0.5F);
                this.arm(0, -0.78F, 0.1F, 0.12F, 0.08F);
                this.arm(1, -0.78F, 0.1F, 0.12F, 0.08F);
                this.head.xRot = 0.1F + 0.04F * Mth.sin(t * 0.2F);
            }
            case Act.SLAM -> {
                // замах — удар — рука остаётся на столе
                float k = Mth.clamp((t % 40.0F) / 7.0F, 0.0F, 1.0F);
                float up = k < 0.55F ? k / 0.55F : Math.max(0.0F, 1.0F - (k - 0.55F) / 0.2F);
                this.bend(0.15F + 0.3F * (1.0F - up));
                this.arm(0, -0.75F - 1.5F * up, 0.1F, 0.05F, 0.1F + 0.9F * up);
                this.arm(1, -0.7F, 0.1F, 0.1F, 0.1F);
                this.head.xRot = 0.05F;
            }
            case Act.SHAKE -> {
                this.arm(0, -1.0F + 0.12F * Mth.sin(t * 0.7F), 0.2F, 0.0F, 0.35F);
                this.arm(1, 0.0F, 0.0F, 0.08F, 0.2F);
            }
            case Act.WHISTLE -> {
                this.arm(0, -1.2F, 0.6F, 0.05F, 1.9F);
                this.arm(1, -2.35F, 0.0F, 0.25F + 0.3F * Mth.sin(t * 0.6F), 0.35F);
                this.head.xRot -= 0.08F;
            }
            case Act.WAVE -> {
                this.arm(0, -2.55F, 0.0F, 0.3F + 0.32F * Mth.sin(t * 0.5F), 0.4F);
                this.head.zRot = 0.05F * Mth.sin(t * 0.25F);
            }
            case Act.YAWN -> {
                float k = 0.5F - 0.5F * Mth.cos(t * 0.09F);
                this.arms(-2.75F * k, 0.0F, 0.12F + 0.5F * k, 0.2F + 1.1F * k * (1.0F - k) * 2.0F);
                this.head.xRot = 0.1F - 0.55F * k;
                this.head.yRot *= 0.3F;
            }
            case Act.LOOKOUT -> {
                if (still) {
                    this.arms(0.12F, 0.25F, 0.24F, 0.62F);
                    this.leg(1, -0.3F, 0.1F, 0.55F);
                }

                this.head.yRot = 0.95F * Mth.sin(t * 0.07F) + 0.2F * Mth.sin(t * 0.19F);
            }
            case Act.LACE -> {
                this.leg(0, -0.1F, 0.1F, 1.65F);
                this.leg(1, -1.5F, 0.08F, 1.5F);
                this.arm(0, -0.75F + 0.1F * Mth.sin(t * 0.7F), 0.35F, 0.0F, 0.2F);
                this.arm(1, -0.75F - 0.1F * Mth.sin(t * 0.7F), 0.1F, 0.0F, 0.2F);
                this.bend(0.5F);
                this.head.xRot = 0.55F;
                this.head.yRot *= 0.3F;
            }
            case Act.LOUD -> {
                this.arm(0, -1.3F, 0.42F, 0.05F, 1.35F);
                this.arm(1, 0.25F, 0.55F, 0.45F, 1.15F);
                this.head.xRot -= 0.06F + 0.03F * Mth.sin(t * 0.5F);
            }
            case Act.PHONE -> {
                this.arm(0, -0.62F, 0.42F, 0.0F, 1.5F + 0.05F * Mth.sin(t * 0.8F));
                this.head.xRot = 0.5F + 0.06F * Mth.sin(t * 0.05F);
                this.head.yRot *= 0.25F;
            }
            case Act.FILM -> {
                this.arm(0, -1.3F + this.head.xRot * 0.6F, 0.38F, 0.0F, 0.5F);
                this.arm(1, -1.3F + this.head.xRot * 0.6F, 0.42F, 0.0F, 0.5F);
                this.head.zRot = 0.05F * Mth.sin(t * 0.07F);
            }
            case Act.FISH -> {
                float k = 9.0F * Math.max(0.0F, Mth.sin(t * 0.021F) - 0.89F);
                this.arm(0, -0.72F - 0.75F * k, 0.2F, 0.0F, 0.42F);
                this.arm(1, -0.55F - 0.45F * k, 0.5F, 0.0F, 0.95F);
                this.head.xRot = 0.22F - 0.3F * k;
                if (still) {
                    this.leg(0, 0.14F, 0.08F, 0.08F);
                    this.leg(1, -0.18F, 0.08F, 0.12F);
                }
            }
            case Act.HAUL -> this.haul(0, walk * speed);
            case Act.HAUL_LEFT -> this.haul(1, walk * speed);
            default -> {
            }
        }
    }

    /** Ближней рукой держит задранные запястья, дальней давит на затылок. */
    private void lift(int near, float t) {
        int far = 1 - near;
        this.arm(near, -1.0F + 0.04F * Mth.sin(t * 0.6F), -0.6F, 0.35F, 0.45F);
        this.arm(far, -0.85F, 0.75F, 0.0F, 0.35F);
        this.head.yRot = (near == 0 ? 0.4F : -0.4F) + this.head.yRot * 0.3F;
        this.head.xRot = 0.25F;
    }

    /** Тянет под мышку: ближняя рука — под плечом, корпус вперёд. */
    private void haul(int near, float step) {
        int far = 1 - near;
        this.arm(near, -0.5F, -0.35F, 0.45F, 1.25F);
        this.arm(far, -0.7F + 0.12F * step, 0.75F, 0.0F, 0.7F);
        this.bend(0.22F);
        this.head.xRot = -0.05F;
    }

    /** Согнуться вперёд от бедра: ноги стоят, плечи и голова едут вперёд и вниз. */
    private void bend(float a) {
        float down = 12.0F - 12.0F * Mth.cos(a);
        float fore = -12.0F * Mth.sin(a);
        this.body.xRot = a;
        this.body.y = down;
        this.body.z = fore;
        this.head.y = down;
        this.head.z = fore;
        for (int i = 0; i < 2; i++) {
            this.arm[i].y = down + 2.0F * Mth.cos(a);
            this.arm[i].z = fore + 2.0F * Mth.sin(a);
        }
    }

    /** Повтор упражнения: 0 — вверху, 1 — внизу. */
    static float wave(float t) {
        return 0.5F - 0.5F * Mth.cos(t * 0.17F);
    }

    /** Удар: корпус доворачивается, рука выстреливает вперёд. */
    private void punch(PersonState s) {
        float a = s.attackTime;
        if (a <= 0.0F || Act.low(s.act)) {
            return;
        }

        float k = Mth.sin(Mth.sqrt(a) * PI);
        if (s.act == Act.SHIELD || s.act == Act.GUARD) {
            // дубинкой — сверху вниз
            this.arm(0, -2.6F + 2.0F * a, 0.1F, 0.05F, 0.9F * (1.0F - k));
            return;
        }

        int i = s.act == Act.FIGHT && (int)(s.ageInTicks / 24.0F) % 2 == 1 ? 1 : 0;
        this.arm(i, -1.5F * k - 0.55F * (1.0F - k), 0.15F, 0.05F, 1.4F * (1.0F - k));
        this.body.yRot = (i == 0 ? -0.4F : 0.4F) * k;
    }
}

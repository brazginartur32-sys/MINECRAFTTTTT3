package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Задержание глазами клиента: поза игрока, наручники и камера от третьего лица, пока его кладут и ведут. */
@Environment(EnvType.CLIENT)
public final class CustodyClient {
    /** Что делают руки: режим EscortEntity, −1 — обычные, 10 — в машине, руки в наручниках спереди. */
    public static final RenderStateDataKey<Integer> HANDS = RenderStateDataKey.create(() -> "domkredit:custody");
    public static final int CAR = 10;
    private static CameraType before;
    private static boolean forced;
    private static Entity seat;
    private static int mode = -1;
    private static int turning;

    private CustodyClient() {
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(CustodyClient::tick);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) {
                helper.register(new Cuffs(avatar));
            }
        });
    }

    private static void tick(Minecraft mc) {
        Entity v = mc.player == null ? null : mc.player.getVehicle();
        if (v != seat) {
            seat = v;
            if (v instanceof EscortEntity || v instanceof PatrolCarEntity) {
                // «Нажмите Shift, чтобы слезть» — не тот случай
                mc.gui.setOverlayMessage(Component.empty(), false);
            }
        }

        steer(mc, v);
        boolean want = v instanceof EscortEntity e && e.mode() != EscortEntity.SIT;
        if (want && !forced) {
            forced = true;
            before = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (!want && forced) {
            forced = false;
            if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK && before != null) {
                mc.options.setCameraType(before);
            }
        }
    }

    /** Взгляд сам поворачивается туда, куда ведут или усадили; чуть осмотреться по сторонам это не мешает. */
    private static void steer(Minecraft mc, Entity v) {
        if (!(v instanceof EscortEntity e)) {
            mode = -1;
            turning = 0;
            return;
        }

        if (e.mode() != mode) {
            mode = e.mode();
            turning = 24;
        }

        if (turning <= 0 && !e.moving()) {
            return;
        }

        float free = turning > 0 ? 3.0F : 28.0F;
        turning = Math.max(0, turning - 1);
        float d = Mth.wrapDegrees(e.getYRot() - mc.player.getYRot());
        if (Math.abs(d) > free) {
            float y = mc.player.getYRot() + Mth.clamp(d * 0.2F, -14.0F, 14.0F);
            mc.player.setYRot(y);
            mc.player.setYHeadRot(y);
        }

        if (turning > 0 && Math.abs(mc.player.getXRot()) > 20.0F) {
            mc.player.setXRot(mc.player.getXRot() * 0.85F);
        }
    }

    /** Стоит вплотную к камере, пока игрока ведут. */
    static boolean blocks(Entity npc, double x, double y, double z) {
        return forced && Math.hypot(npc.getX() - x, npc.getZ() - z) < 1.05 && y > npc.getY() - 0.4 && y < npc.getY() + 2.6;
    }

    /** Поза: вызывается из AvatarRendererMixin, когда состояние для отрисовки уже собрано. */
    public static void pose(Entity who, AvatarRenderState state, float partial) {
        Entity v = who.getVehicle();
        if (v instanceof PatrolCarEntity) {
            state.setData(HANDS, CAR);
            return;
        }

        if (!(v instanceof EscortEntity e)) {
            state.setData(HANDS, -1);
            return;
        }

        int mode = e.mode();
        float yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        state.setData(HANDS, mode);
        state.isPassenger = mode == EscortEntity.SIT;
        state.isCrouching = false;
        state.bodyRot = yaw;
        state.yRot = Mth.clamp(Mth.wrapDegrees(state.yRot), -35.0F, 35.0F);
        if (mode == EscortEntity.DOWN) {
            state.swimAmount = 1.0F;
            state.isVisuallySwimming = true;
            state.yRot = 50.0F;
            state.xRot = -20.0F;
            state.walkAnimationSpeed = 0.0F;
        } else {
            state.swimAmount = 0.0F;
            state.isVisuallySwimming = false;
            state.walkAnimationSpeed = e.moving() ? 0.55F : 0.0F;
            state.walkAnimationPos = e.moving() ? (e.tickCount + partial) * 0.75F : 0.0F;
        }
    }

    /** Руки и ноги поверх обычной анимации. */
    public static void limbs(PlayerModel m, AvatarRenderState state) {
        int mode = state.getDataOrDefault(HANDS, -1);
        switch (mode) {
            case EscortEntity.HANDS, EscortEntity.KNEEL -> {
                m.rightArm.xRot = -2.75F;
                m.leftArm.xRot = -2.75F;
                m.rightArm.yRot = -0.35F;
                m.leftArm.yRot = 0.35F;
                m.rightArm.zRot = 0.55F;
                m.leftArm.zRot = -0.55F;
                m.head.xRot = 0.25F;
                if (mode == EscortEntity.KNEEL) {
                    m.rightLeg.xRot = 1.35F;
                    m.leftLeg.xRot = 1.35F;
                }
            }
            case EscortEntity.DOWN, EscortEntity.CUFFED, EscortEntity.SIT -> {
                m.rightArm.xRot = 0.62F;
                m.leftArm.xRot = 0.62F;
                m.rightArm.yRot = 0.0F;
                m.leftArm.yRot = 0.0F;
                m.rightArm.zRot = -0.42F;
                m.leftArm.zRot = 0.42F;
                if (mode == EscortEntity.DOWN) {
                    m.rightLeg.xRot = 0.0F;
                    m.leftLeg.xRot = 0.0F;
                    m.rightLeg.zRot = 0.12F;
                    m.leftLeg.zRot = -0.12F;
                }
            }
            case CAR -> {
                m.rightArm.xRot = -0.85F;
                m.leftArm.xRot = -0.85F;
                m.rightArm.yRot = -0.42F;
                m.leftArm.yRot = 0.42F;
                m.rightArm.zRot = 0.0F;
                m.leftArm.zRot = 0.0F;
            }
            default -> {
            }
        }
    }

    /** Наручники: стальные браслеты на обоих запястьях. */
    @Environment(EnvType.CLIENT)
    private static final class Cuffs extends RenderLayer<AvatarRenderState, PlayerModel> {
        private static final Identifier STEEL = Identifier.withDefaultNamespace("textures/block/iron_block.png");
        private final ModelPart ring;

        Cuffs(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
            super(parent);
            this.ring = CuffModel.ring();
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yaw, float pitch) {
            int mode = state.getDataOrDefault(HANDS, -1);
            if (mode != EscortEntity.CUFFED && mode != EscortEntity.SIT && mode != CAR && mode != EscortEntity.DOWN) {
                return;
            }

            for (int i = 0; i < 2; i++) {
                pose.pushPose();
                (i == 0 ? this.getParentModel().rightArm : this.getParentModel().leftArm).translateAndRotate(pose);
                pose.translate(i == 0 ? -1.0F / 16.0F : 1.0F / 16.0F, 7.6F / 16.0F, 0.0F);
                out.submitModelPart(this.ring, pose, RenderTypes.entityCutoutNoCull(STEEL), light, OverlayTexture.NO_OVERLAY, null);
                pose.popPose();
            }
        }
    }
}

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
    /** Что делают руки: режим EscortEntity, −1 — обычные, 30 — в машине, руки в наручниках спереди. */
    public static final RenderStateDataKey<Integer> HANDS = RenderStateDataKey.create(() -> "domkredit:custody");
    public static final int CAR = 30;
    /** Кто сейчас в робе колонии. */
    public static final RenderStateDataKey<Integer> ROBE = RenderStateDataKey.create(() -> "domkredit:robe");
    private static final java.util.Map<java.util.UUID, Integer> DRESSED = new java.util.HashMap<>();
    private static CameraType before;
    private static boolean forced;
    private static Entity seat;
    private static int mode = -1;
    private static int turning;

    private CustodyClient() {
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(CustodyClient::tick);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> DRESSED.clear());
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) {
                helper.register(new Cuffs(avatar));
                helper.register(new Robe(avatar));
            }
        });
    }

    /** 0 — своё, 1 — роба, 2 — форма охранника. */
    static void dress(int what, String who) {
        try {
            java.util.UUID id = java.util.UUID.fromString(who);
            if (what != 0) {
                DRESSED.put(id, what);
            } else {
                DRESSED.remove(id);
            }
        } catch (IllegalArgumentException e) {
            // чужой пакет — пропускаем
        }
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
        boolean want = v instanceof EscortEntity e && !first(e.mode());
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

    /** Сидя видно и из глаз; остальное — от третьего лица, чтобы видеть себя. */
    private static boolean first(int mode) {
        return mode == EscortEntity.SIT || mode == EscortEntity.REST || mode == EscortEntity.LINE;
    }

    /** Взгляд сам поворачивается туда, куда ведут или усадили; чуть осмотреться по сторонам это не мешает. */
    private static void steer(Minecraft mc, Entity v) {
        if (!(v instanceof EscortEntity e)) {
            mode = -1;
            turning = 0;
            setYaw = Float.NaN;
            return;
        }

        if (!Float.isNaN(setYaw)) {
            // что игрок довернул сам с прошлого такта
            Director.look(Mth.wrapDegrees(mc.player.getYRot() - setYaw), mc.player.getXRot() - setPitch);
        }

        turn(mc, e);
        setYaw = mc.player.getYRot();
        setPitch = mc.player.getXRot();
    }

    private static float setYaw = Float.NaN;
    private static float setPitch;

    private static void turn(Minecraft mc, EscortEntity e) {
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
        if (!forced) {
            return false;
        }

        // спящий сосед — длинный и низкий
        boolean low = npc.getPose() == net.minecraft.world.entity.Pose.SLEEPING;
        return Math.hypot(npc.getX() - x, npc.getZ() - z) < (low ? 1.5 : 1.05) && y > npc.getY() - 0.4 && y < npc.getY() + (low ? 1.0 : 2.6);
    }

    /** Поза: вызывается из AvatarRendererMixin, когда состояние для отрисовки уже собрано. */
    public static void pose(Entity who, AvatarRenderState state, float partial) {
        state.setData(ROBE, DRESSED.getOrDefault(who.getUUID(), 0));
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
        state.isPassenger = EscortEntity.seated(mode);
        state.setData(BEAT, (e.tickCount + partial) * 0.17F);
        state.isCrouching = false;
        state.bodyRot = yaw;
        state.yRot = Mth.clamp(Mth.wrapDegrees(state.yRot), -35.0F, 35.0F);
        state.swimAmount = 0.0F;
        state.isVisuallySwimming = false;
        float ease = e.modeEase(partial);
        state.setData(EASE, ease);
        int now = EscortEntity.lying(mode);
        // после броска лежит на спине: лицом вниз его перекатывают, а не ставят и кладут заново
        boolean roll = now < 0 && e.modeWas() == EscortEntity.THROWN;
        int was = roll ? now : EscortEntity.lying(e.modeWas());
        state.setData(LAY, (now != 0 ? was == now ? 1.0F : ease : was != 0 ? 1.0F - ease : 0.0F) * (now != 0 ? now : was));
        state.setData(ROLL, roll ? 1.0F - ease : 0.0F);
        if (now != 0) {
            state.yRot = mode == EscortEntity.PUSHUP || now > 0 ? 0.0F : 50.0F;
            state.xRot = mode == EscortEntity.PUSHUP ? -35.0F : now > 0 ? 5.0F : -8.0F;
            state.walkAnimationSpeed = 0.0F;
        } else {
            boolean run = mode == EscortEntity.RUSH;
            state.walkAnimationSpeed = e.moving() ? run ? 1.0F : 0.55F : 0.0F;
            state.walkAnimationPos = e.moving() ? (e.tickCount + partial) * (run ? 1.15F : 0.75F) : 0.0F;
        }
    }

    /** Насколько ещё не перекатился с той спины, на которую его бросили: 1…0. */
    private static final RenderStateDataKey<Float> ROLL = RenderStateDataKey.create(() -> "domkredit:roll");
    /** Насколько лежит и как: знак — лицом вниз (−) или на спине (+). */
    private static final RenderStateDataKey<Float> LAY = RenderStateDataKey.create(() -> "domkredit:lay");

    /** Опустить стоящую фигуру на землю: k — насколько, side — лицом вниз (−1) или на спину (1). */
    static void lay(PoseStack pose, float k, int side) {
        pose.translate(0.0F, 0.2F * k, -0.85F * k * side);
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90.0F * k * side));
    }

    /** Поворот всего тела игрока: лежит, отжимается, висит на турнике. */
    public static void body(AvatarRenderState state, PoseStack pose) {
        int mode = state.getDataOrDefault(HANDS, -1);
        if (mode < 0 || mode == CAR) {
            return;
        }

        float wave = 0.5F - 0.5F * Mth.cos(state.getDataOrDefault(BEAT, 0.0F));
        float lay = state.getDataOrDefault(LAY, 0.0F);
        if (mode == EscortEntity.PUSHUP) {
            pose.translate(0.0F, 0.1F * Math.abs(lay), 0.75F * Math.abs(lay));
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees((-66.0F - 15.0F * wave) * Math.abs(lay)));
        } else if (lay != 0.0F) {
            lay(pose, Math.abs(lay), lay < 0.0F ? -1 : 1);
            float roll = state.getDataOrDefault(ROLL, 0.0F);
            if (roll > 0.0F) {
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180.0F * roll));
            }
        } else if (mode == EscortEntity.JACK) {
            pose.translate(0.0F, 0.16F * Math.abs(Mth.sin(state.getDataOrDefault(BEAT, 0.0F) * 1.8F)), 0.0F);
        } else if (mode == EscortEntity.SQUAT) {
            pose.translate(0.0F, -0.34F, 0.0F);
        } else if (mode == EscortEntity.PULLUP) {
            pose.translate(0.0F, 0.12F + 0.52F * (1.0F - wave), 0.0F);
        } else if (mode == EscortEntity.THROWN) {
            // через бедро: оборот вокруг пояса с доворотом — приземляется на спину, головой туда же, куда смотрел
            float k = state.getDataOrDefault(EASE, 1.0F);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180.0F * k));
            pose.translate(0.0F, 1.0F - 0.8F * k + 0.75F * Mth.sin(k * (float)Math.PI), 0.15F * k);
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-270.0F * k));
            pose.translate(0.0F, -1.0F, 0.0F);
        } else if (mode == EscortEntity.RUSH) {
            // подпрыгивает на бегу: ноги не всегда достают до земли
            pose.translate(0.0F, 0.07F * Math.abs(Mth.sin(state.walkAnimationPos * 0.6662F)) * state.walkAnimationSpeed, 0.0F);
        } else if (mode == EscortEntity.DRAG) {
            // под мышки: корпус навалился вперёд, плечи — вровень с конвоем, носки волочатся сзади
            float k = state.getDataOrDefault(EASE, 1.0F);
            pose.translate(0.0F, 0.03F * k, 0.66F * k);
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-31.0F * k));
        }
    }

    /** Насколько уже принял нынешнюю позу: 0…1. */
    private static final RenderStateDataKey<Float> EASE = RenderStateDataKey.create(() -> "domkredit:ease");

    /** Согнуть корпус вперёд от бедра: ноги стоят, плечи и голова едут вперёд и вниз. */
    private static void bend(PlayerModel m, float a) {
        float down = 12.0F - 12.0F * Mth.cos(a);
        float fore = -12.0F * Mth.sin(a);
        m.body.xRot = a;
        m.body.y = down;
        m.body.z = fore;
        m.head.y = down;
        m.head.z = fore;
        float ay = down + 2.0F * Mth.cos(a);
        float az = fore + 2.0F * Mth.sin(a);
        m.rightArm.y = ay;
        m.rightArm.z = az;
        m.leftArm.y = ay;
        m.leftArm.z = az;
    }

    /** Такт упражнения: растёт, пока игрок отжимается или ест. */
    private static final RenderStateDataKey<Float> BEAT = RenderStateDataKey.create(() -> "domkredit:beat");

    private static void arms(PlayerModel m, float x, float y, float z) {
        m.rightArm.xRot = x;
        m.leftArm.xRot = x;
        m.rightArm.yRot = -y;
        m.leftArm.yRot = y;
        m.rightArm.zRot = z;
        m.leftArm.zRot = -z;
    }

    /** Руки и ноги поверх обычной анимации. */
    public static void limbs(PlayerModel m, AvatarRenderState state) {
        int mode = state.getDataOrDefault(HANDS, -1);
        float beat = state.getDataOrDefault(BEAT, 0.0F);
        float wave = 0.5F - 0.5F * Mth.cos(beat);
        switch (mode) {
            case EscortEntity.REST -> arms(m, -0.6F, 0.1F, 0.0F);
            case EscortEntity.EAT -> {
                arms(m, -0.75F, 0.25F, 0.0F);
                m.rightArm.xRot = -0.8F - 0.75F * wave;
                m.rightArm.yRot = -0.45F;
                m.head.xRot = 0.35F - 0.25F * wave;
            }
            case EscortEntity.PUSHUP -> {
                arms(m, -1.42F + 0.6F * wave, -0.1F, 0.25F + 0.7F * wave);
                m.rightLeg.xRot = 0.0F;
                m.leftLeg.xRot = 0.0F;
                m.rightLeg.zRot = 0.04F;
                m.leftLeg.zRot = -0.04F;
            }
            case EscortEntity.PULLUP -> {
                arms(m, -3.0F, 0.0F, 0.1F + 0.25F * wave);
                m.rightLeg.xRot = 0.35F;
                m.leftLeg.xRot = 0.35F;
            }
            case EscortEntity.LIE -> {
                arms(m, -0.1F, 0.0F, 0.12F);
                m.rightLeg.xRot = 0.0F;
                m.leftLeg.xRot = 0.0F;
            }
            case EscortEntity.ARM, EscortEntity.ARM_UP, EscortEntity.ARM_DOWN -> {
                float lean = mode == EscortEntity.ARM_UP ? 0.5F : mode == EscortEntity.ARM_DOWN ? -0.55F : 0.0F;
                arms(m, -0.75F, 0.35F, 0.0F);
                m.rightArm.xRot = -1.45F + 0.04F * Mth.sin(beat * 9.0F);
                m.rightArm.yRot = -0.45F - lean;
                m.head.xRot = 0.2F;
                m.head.zRot = -lean * 0.4F;
            }
            case EscortEntity.JACK -> {
                float k = 0.5F - 0.5F * Mth.cos(beat * 3.6F);
                arms(m, 0.0F, 0.0F, 0.15F + 2.5F * k);
                m.rightLeg.xRot = 0.0F;
                m.leftLeg.xRot = 0.0F;
                m.rightLeg.zRot = 0.04F + 0.4F * k;
                m.leftLeg.zRot = -0.04F - 0.4F * k;
            }
            case EscortEntity.SQUAT -> {
                arms(m, -1.45F, 0.1F, 0.0F);
                m.rightLeg.xRot = -1.05F;
                m.leftLeg.xRot = -1.05F;
                m.rightLeg.yRot = 0.3F;
                m.leftLeg.yRot = -0.3F;
            }
            case EscortEntity.SPREAD -> arms(m, 0.0F, 0.0F, 1.5F);
            case EscortEntity.WALL -> {
                arms(m, -2.65F, 0.0F, 0.32F);
                bend(m, 0.24F * state.getDataOrDefault(EASE, 1.0F));
                m.rightLeg.xRot = 0.0F;
                m.leftLeg.xRot = 0.0F;
                m.rightLeg.zRot = 0.24F;
                m.leftLeg.zRot = -0.24F;
                m.head.xRot = 0.35F;
            }
            case EscortEntity.LOCK -> {
                float k = state.getDataOrDefault(EASE, 1.0F);
                bend(m, 0.95F * k);
                // левая заломлена вверх за лопатку, правая ищет опору
                m.leftArm.xRot = 0.95F + 1.15F * k;
                m.leftArm.yRot = 0.0F;
                m.leftArm.zRot = 0.55F;
                m.rightArm.xRot = -0.35F + 0.12F * Mth.sin(beat * 5.0F);
                m.rightArm.yRot = 0.0F;
                m.rightArm.zRot = 0.25F;
                m.head.xRot = 0.35F;
                m.rightLeg.xRot += 0.18F;
                m.leftLeg.xRot -= 0.22F;
            }
            case EscortEntity.BENT -> {
                float k = state.getDataOrDefault(EASE, 1.0F);
                bend(m, 1.32F * k);
                // скованные руки задраны почти до неба
                m.rightArm.xRot = 0.62F + 2.05F * k + 0.05F * Mth.sin(beat * 4.0F);
                m.leftArm.xRot = m.rightArm.xRot;
                m.rightArm.yRot = 0.0F;
                m.leftArm.yRot = 0.0F;
                m.rightArm.zRot = -0.34F;
                m.leftArm.zRot = 0.34F;
                m.head.xRot = 0.85F * k;
                m.rightLeg.xRot *= 0.8F;
                m.leftLeg.xRot *= 0.8F;
            }
            case EscortEntity.HOOD, EscortEntity.HOODED -> {
                float k = mode == EscortEntity.HOODED ? 1.0F : state.getDataOrDefault(EASE, 1.0F);
                bend(m, 1.18F * k);
                m.head.xRot = 1.05F * k;
                m.head.yRot = 0.75F;
                m.rightLeg.xRot = 0.1F;
                m.leftLeg.xRot = 0.1F;
                m.rightLeg.zRot = 0.18F;
                m.leftLeg.zRot = -0.18F;
                if (mode == EscortEntity.HOOD) {
                    arms(m, -1.35F, 0.0F, 0.75F);
                } else {
                    arms(m, 1.75F, 0.0F, -0.42F);
                }
            }
            case EscortEntity.THROWN -> {
                float k = state.getDataOrDefault(EASE, 1.0F);
                arms(m, -1.2F, 0.0F, 1.2F - 0.4F * k);
                m.rightLeg.xRot = -0.5F * (1.0F - k);
                m.leftLeg.xRot = 0.45F * (1.0F - k);
                m.rightLeg.zRot = 0.25F;
                m.leftLeg.zRot = -0.25F;
            }
            case EscortEntity.DRAG -> {
                arms(m, -0.1F, 0.0F, 1.25F);
                m.head.xRot = 0.42F;
                m.head.zRot = 0.18F * Mth.sin(beat * 1.6F);
                m.rightLeg.xRot = 0.1F + 0.09F * Mth.sin(beat * 2.2F);
                m.leftLeg.xRot = 0.02F - 0.09F * Mth.sin(beat * 2.2F);
                m.rightLeg.zRot = 0.08F;
                m.leftLeg.zRot = -0.05F;
            }
            case EscortEntity.LINE -> arms(m, 0.62F, 0.0F, -0.42F);
            case EscortEntity.RUSH -> {
                float k = state.getDataOrDefault(EASE, 1.0F);
                bend(m, 0.36F * k);
                // локти отведены назад: за них и держат
                arms(m, 0.55F, 0.0F, 0.62F);
                m.head.xRot = -0.1F + 0.08F * Mth.sin(beat * 6.0F);
                m.rightLeg.xRot *= 1.15F;
                m.leftLeg.xRot *= 1.15F;
            }
            case EscortEntity.COWER -> {
                arms(m, -2.7F, 0.35F, 0.45F);
                m.rightLeg.xRot = -1.3F;
                m.leftLeg.xRot = -1.3F;
                m.rightLeg.yRot = 0.2F;
                m.leftLeg.yRot = -0.2F;
                m.head.xRot = 0.7F;
            }
            case EscortEntity.WORK -> {
                arms(m, -0.9F, 0.45F, 0.0F);
                m.rightArm.yRot -= 0.35F * Mth.sin(beat * 1.6F);
                m.leftArm.yRot -= 0.35F * Mth.sin(beat * 1.6F);
                m.head.xRot = 0.35F;
            }
            case EscortEntity.HANDS, EscortEntity.KNEEL, EscortEntity.PRONE -> {
                m.rightArm.xRot = -2.75F;
                m.leftArm.xRot = -2.75F;
                m.rightArm.yRot = -0.35F;
                m.leftArm.yRot = 0.35F;
                m.rightArm.zRot = 0.55F;
                m.leftArm.zRot = -0.55F;
                if (mode == EscortEntity.PRONE) {
                    m.rightLeg.xRot = 0.0F;
                    m.leftLeg.xRot = 0.0F;
                    m.rightLeg.zRot = 0.16F;
                    m.leftLeg.zRot = -0.16F;
                } else {
                    m.head.xRot = 0.25F;
                }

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
            if (mode != CAR && !EscortEntity.cuffed(mode)) {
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

    /** Роба: одежда колонии поверх обычного скина. */
    @Environment(EnvType.CLIENT)
    private static final class Robe extends RenderLayer<AvatarRenderState, PlayerModel> {
        private static final Identifier CLOTH = com.mavmavcat.domkredit.DomKredit.id("textures/entity/person/robe.png");
        private static final Identifier GUARD = com.mavmavcat.domkredit.DomKredit.id("textures/entity/person/uniform.png");
        private final PlayerModel model;

        Robe(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
            super(parent);
            this.model = new PlayerModel(net.minecraft.client.model.geom.builders.LayerDefinition.create(PlayerModel.createMesh(new net.minecraft.client.model.geom.builders.CubeDeformation(0.3F), false), 64, 64).bakeRoot(), false);
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yaw, float pitch) {
            int what = state.getDataOrDefault(ROBE, 0);
            if (state.isInvisible || what == 0) {
                return;
            }

            out.submitModel(this.model, state, pose, RenderTypes.entityCutoutNoCull(what == 2 ? GUARD : CLOTH), light, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        }
    }
}

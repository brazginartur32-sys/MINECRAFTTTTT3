package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.resources.Identifier;

/** Все, у кого есть руки: полиция, конвой, суд, колония, соседи и горожане. Движения и реплики над головой. */
@Environment(EnvType.CLIENT)
public class PersonRenderer<T extends ModNpc> extends MobRenderer<T, PersonState, PersonModel> {
    private static final String[] NAMES = {
        "police", "soldier_0", "soldier_1", "worker", "judge", "prosecutor", "lawyer", "investigator", "clerk", "convoy", "inmate", "cook", "medic", "city_3", "city_7", "resident", "guard", "suspect", "inmate_0",
        "inmate_1", "inmate_2", "inmate_3", "inmate_4", "inmate_5", "general", "riot", "polizei", "folk_0", "folk_1", "folk_2", "folk_3", "folk_4", "folk_5", "folk_6", "folk_7", "folk_8", "folk_9",
        "folk_10", "folk_11", "resident_0", "resident_1", "resident_2", "resident_3", "city_6", "city_7", "city_8", "city_9", "city_10", "city_11", "city_12", "city_6w", "city_7w", "city_8w", "city_9w",
        "city_10w", "collector", "inspector", "appraiser"
    };
    /** Откуда в списке начинаются горожане, соседи, служащие и служащие женщины. */
    private static final int FOLK = java.util.Arrays.asList(NAMES).indexOf("folk_0");
    private static final int HOUSE = java.util.Arrays.asList(NAMES).indexOf("resident_0");
    private static final int STAFF = java.util.Arrays.asList(NAMES).indexOf("city_6");
    private static final int LADY = java.util.Arrays.asList(NAMES).indexOf("city_6w");
    /** Кому к лицу длинное: мантия судьи, халат врача, пальто. */
    private static final java.util.Set<String> ROBES = java.util.Set.of(
        "judge", "medic", "clerk", "resident", "city_3", "folk_6", "folk_7", "folk_8", "folk_9", "folk_10", "folk_11", "resident_1", "resident_2", "resident_3", "city_6w", "city_7w", "city_8w", "city_9w", "city_10w", "appraiser"
    );
    private static final Identifier[] SKINS = new Identifier[NAMES.length];

    static {
        for (int i = 0; i < NAMES.length; i++) {
            SKINS[i] = DomKredit.id("textures/entity/person/" + NAMES[i] + ".png");
        }
    }

    private final int fixed;

    public PersonRenderer(Context context, String skin) {
        super(context, new PersonModel(context.bakeLayer(PersonModel.LAYER)), 0.45F);
        this.fixed = skin == null ? -1 : java.util.Arrays.asList(NAMES).indexOf(skin);
        this.addLayer(new ItemInHandLayer<>(this));
        this.addLayer(new Cuffs(this));
    }

    @Override
    public Identifier getTextureLocation(PersonState s) {
        return SKINS[Math.floorMod(s.skin, SKINS.length)];
    }

    @Override
    public PersonState createRenderState() {
        return new PersonState();
    }

    @Override
    public void extractRenderState(T e, PersonState s, float partial) {
        super.extractRenderState(e, s, partial);
        ArmedEntityRenderState.extractArmedEntityRenderState(e, s, this.itemModelResolver, partial);
        s.skin = this.skin(e);
        s.robe = ROBES.contains(NAMES[Math.floorMod(s.skin, NAMES.length)]);
        s.speech = e.getVehicle() instanceof PatrolCarEntity ? java.util.List.of() : Bubble.of(this.getFont(), e, s.distanceToCameraSq);
        s.act = e.act();
        if (s.act == Act.STAND && !s.speech.isEmpty() && s.walkAnimationSpeed < 0.2F) {
            // говорит — значит, и руками тоже
            s.act = Act.TALK;
        }

        float k = e.actEase(partial);
        int now = Act.lying(s.act);
        int was = Act.lying(e.actWas());
        s.side = now != 0 ? now : was;
        s.lay = now != 0 ? was == now ? 1.0F : k : was != 0 ? 1.0F - k : 0.0F;
        s.cuffed = Act.cuffed(s.act);
        s.seated = e.getVehicle() instanceof PatrolCarEntity || e.getVehicle() instanceof com.mavmavcat.domkredit.rail.RailCarEntity;
        s.phase = e.getId() * 37 % 200;
        if (s.bedOrientation != null) {
            s.act = Act.LIE;
            // во сне голову за прохожими не поворачивают
            s.yRot = 0.0F;
            s.xRot = 0.0F;
        }
    }

    private int skin(T e) {
        if (e instanceof com.mavmavcat.domkredit.entity.PoliceEntity q) {
            return q.skin();
        }

        if (this.fixed >= 0) {
            return this.fixed;
        }

        if (e instanceof OfficerEntity o) {
            return o.skin();
        }

        if (e instanceof com.mavmavcat.domkredit.rail.CityNpcEntity c) {
            int k = c.skin() % com.mavmavcat.domkredit.rail.CityNpcEntity.LADY;
            boolean she = c.skin() >= com.mavmavcat.domkredit.rail.CityNpcEntity.LADY;
            return k < 6 ? FOLK + k + (she ? 6 : 0) : she && k < 11 ? LADY + k - 6 : STAFF + Math.min(k, 12) - 6;
        }

        // сосед: у каждого имени — своё лицо
        String name = e.getCustomName() == null ? "" : e.getCustomName().getString();
        return HOUSE + (com.mavmavcat.domkredit.rail.CityNpcEntity.lady(name.substring(name.lastIndexOf(' ') + 1)) ? 2 : 0) + (name.hashCode() >> 3 & 1);
    }

    @Override
    public boolean shouldRender(T entity, Frustum frustum, double x, double y, double z) {
        return !CustodyClient.blocks(entity, x, y, z) && super.shouldRender(entity, frustum, x, y, z);
    }

    @Override
    protected boolean shouldShowName(T entity, double distance) {
        return !(entity.getVehicle() instanceof PatrolCarEntity) && distance < 24.0 * 24.0 && super.shouldShowName(entity, distance);
    }

    @Override
    protected void scale(PersonState s, PoseStack pose) {
        pose.scale(0.9375F, 0.9375F, 0.9375F);
    }

    /** Кладёт, сажает и подвешивает всё тело целиком. */
    @Override
    protected void setupRotations(PersonState s, PoseStack pose, float bodyRot, float scale) {
        super.setupRotations(s, pose, bodyRot, scale);
        if (s.bedOrientation != null) {
            return;
        }

        if (s.lay > 0.0F) {
            CustodyClient.lay(pose, s.lay, s.side);
            return;
        }

        float t = s.ageInTicks + s.phase;
        switch (s.act) {
            case Act.PUSHUP -> {
                float k = PersonModel.wave(t);
                pose.translate(0.0F, 0.1F, 0.75F);
                pose.mulPose(Axis.XP.rotationDegrees(-66.0F - 15.0F * k));
            }
            case Act.PULLUP -> pose.translate(0.0F, 0.12F + 0.52F * (1.0F - PersonModel.wave(t)), 0.0F);
            case Act.JACK -> pose.translate(0.0F, 0.16F * Math.abs(net.minecraft.util.Mth.sin(t * 0.3F)), 0.0F);
            case Act.SIT, Act.EAT, Act.READ, Act.ARM, Act.ARM_UP, Act.ARM_DOWN, Act.GUITAR -> pose.translate(0.0F, -0.14F, 0.0F);
            case Act.SQUAT -> pose.translate(0.0F, -0.42F, 0.0F);
            case Act.COWER -> pose.translate(0.0F, -0.4F, 0.0F);
            case Act.PIN -> pose.translate(0.0F, -0.34F, 0.0F);
            case Act.KNEEL -> pose.translate(0.0F, -0.36F, 0.0F);
            case Act.LEGS, Act.LACE -> pose.translate(0.0F, -0.35F, 0.0F);
            default -> {
            }
        }
    }

    /** Реплика над именем: до четырёх коротких строк. */
    @Override
    public void submit(PersonState s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        super.submit(s, pose, out, camera);
        boolean lying = Act.lying(s.act) != 0 || s.act == Act.PUSHUP;
        boolean low = Act.low(s.act) && s.act != Act.PULLUP;
        Bubble.submit(this.getFont(), s.speech, (lying ? 0.75 : low ? 1.65 : 2.15) + (s.nameTag == null ? 0.1 : 0.42), s.lightCoords, pose, out, camera);
    }

    /** Наручники на запястьях у тех, кого скрутили. */
    @Environment(EnvType.CLIENT)
    private static final class Cuffs extends net.minecraft.client.renderer.entity.layers.RenderLayer<PersonState, PersonModel> {
        private static final Identifier STEEL = Identifier.withDefaultNamespace("textures/block/iron_block.png");
        private final net.minecraft.client.model.geom.ModelPart ring = CuffModel.ring();

        Cuffs(net.minecraft.client.renderer.entity.RenderLayerParent<PersonState, PersonModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector out, int light, PersonState s, float yaw, float pitch) {
            if (!s.cuffed || s.isInvisible) {
                return;
            }

            for (int i = 0; i < 2; i++) {
                pose.pushPose();
                this.getParentModel().wrist(i, pose);
                out.submitModelPart(this.ring, pose, net.minecraft.client.renderer.rendertype.RenderTypes.entityCutoutNoCull(STEEL), light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, null);
                pose.popPose();
            }
        }
    }
}

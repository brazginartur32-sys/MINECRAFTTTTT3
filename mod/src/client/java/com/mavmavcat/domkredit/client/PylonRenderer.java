package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.grid.PylonBlock;
import com.mavmavcat.domkredit.grid.PylonBlockEntity;
import com.mavmavcat.domkredit.mobile.MobileConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Провода между опорами ЛЭП: три нити с провисом. */
@Environment(EnvType.CLIENT)
public class PylonRenderer implements BlockEntityRenderer<PylonBlockEntity, PylonRenderer.State> {
    private static final Identifier TEX = DomKredit.id("textures/block/socket.png");
    private static final boolean MOBILE = MobileConfig.get().perfActive();

    public PylonRenderer(Context ctx) {
    }

    public PylonRenderer.State createRenderState() {
        return new PylonRenderer.State();
    }

    public void extractRenderState(PylonBlockEntity be, PylonRenderer.State st, float partial, Vec3 camera, CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(be, st, partial, camera, crumbling);
        st.to = null;
        BlockPos link = be.link();
        if (link == null || be.getLevel() == null || !be.getBlockState().hasProperty(PylonBlock.AXIS)) {
            return;
        }

        BlockPos pos = be.getBlockPos();
        st.to = new Vec3(link.getX() - pos.getX(), link.getY() - pos.getY(), link.getZ() - pos.getZ());
        double r = be.getBlockState().getValue(PylonBlock.WIDE) ? 3.0 : 2.0;
        st.side = be.getBlockState().getValue(PylonBlock.AXIS) == Axis.X ? new Vec3(r, 0.0, 0.0) : new Vec3(0.0, 0.0, r);
        Vec3 far = be.alongX() ? new Vec3(be.reach(), 0.0, 0.0) : new Vec3(0.0, 0.0, be.reach());
        // нити не перекрещиваются: у соседа тот же порядок слева направо
        Vec3 d = st.to;
        double a = st.side.x * -d.z + st.side.z * d.x;
        double b = far.x * -d.z + far.z * d.x;
        st.far = a * b < 0.0 ? far.scale(-1.0) : far;
        st.light = LevelRenderer.getLightColor(be.getLevel(), pos.above());
        double mx = st.to.x * 0.5 + pos.getX() - camera.x;
        double mz = st.to.z * 0.5 + pos.getZ() - camera.z;
        st.near = Math.hypot(mx, mz) < 40.0;
    }

    public void submit(PylonRenderer.State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (st.to != null) {
            Vec3 to = st.to;
            Vec3 side = st.side;
            Vec3 far = st.far;
            int light = st.light;
            int seg = MOBILE ? (st.near ? 8 : 5) : (st.near ? 14 : 8);
            collector.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(TEX), (p, vc) -> {
                for (int k = -1; k <= 1; k++) {
                    Vec3 a = new Vec3(0.5, 0.92, 0.5).add(side.scale(k));
                    Vec3 b = new Vec3(0.5, 0.92, 0.5).add(to).add(far.scale(k));
                    wire(p, vc, a, b, seg, light);
                }
            });
        }
    }

    private static void wire(Pose p, VertexConsumer vc, Vec3 a, Vec3 b, int seg, int light) {
        double len = Math.hypot(b.x - a.x, b.z - a.z);
        double sag = Math.min(2.6, len * len * 0.0016);
        double r = 0.035;
        Vec3 flat = new Vec3(b.x - a.x, 0.0, b.z - a.z);
        if (flat.lengthSqr() < 1.0E-4) {
            return;
        }

        flat = flat.normalize();
        Vec3 side = new Vec3(-flat.z * r, 0.0, flat.x * r);
        Vec3 up = new Vec3(0.0, r, 0.0);
        Vec3 q0 = a;
        for (int i = 1; i <= seg; i++) {
            double f = (double)i / seg;
            Vec3 q1 = new Vec3(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f - sag * 4.0 * f * (1.0 - f), a.z + (b.z - a.z) * f);
            // две скрещённые ленты: видны с любой стороны и вдвое дешевле трубки
            quad(vc, p, q0.add(side), q0.subtract(side), q1.subtract(side), q1.add(side), light);
            quad(vc, p, q0.add(up), q0.subtract(up), q1.subtract(up), q1.add(up), light);
            q0 = q1;
        }
    }

    private static void quad(VertexConsumer vc, Pose p, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int light) {
        for (Vec3 q : new Vec3[]{a, b, c, d}) {
            vc.addVertex(p, (float)q.x, (float)q.y, (float)q.z)
                .setColor(26, 26, 30, 255)
                .setUv(0.703125F, 0.015625F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(p, 0.0F, 1.0F, 0.0F);
        }
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return MOBILE ? 112 : 176;
    }

    @Environment(EnvType.CLIENT)
    public static class State extends BlockEntityRenderState {
        Vec3 to;
        Vec3 side;
        Vec3 far;
        int light;
        boolean near;
    }
}

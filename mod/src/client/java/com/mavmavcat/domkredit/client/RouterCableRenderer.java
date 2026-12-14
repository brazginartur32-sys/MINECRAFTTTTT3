package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.power.RouterBlock;
import com.mavmavcat.domkredit.power.RouterBlockEntity;
import com.mavmavcat.domkredit.power.SocketBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

@Environment(EnvType.CLIENT)
public class RouterCableRenderer implements BlockEntityRenderer<RouterBlockEntity, RouterCableRenderer.State> {
    private static final Identifier CABLE_TEX = DomKredit.id("textures/block/socket.png");
    public static int debugExtract;
    public static int debugSubmit;

    public RouterCableRenderer(Context ctx) {
    }

    public RouterCableRenderer.State createRenderState() {
        return new RouterCableRenderer.State();
    }

    public void extractRenderState(RouterBlockEntity be, RouterCableRenderer.State st, float partial, Vec3 camera, CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(be, st, partial, camera, crumbling);
        debugExtract++;
        st.from = null;
        BlockPos link = be.link();
        if (link != null && be.getLevel() != null) {
            BlockState sock = be.getLevel().getBlockState(link);
            if (sock.is(ModBlocks.SOCKET)) {
                BlockPos pos = be.getBlockPos();
                Direction rf = be.getBlockState().hasProperty(RouterBlock.FACING) ? be.getBlockState().getValue(RouterBlock.FACING) : Direction.NORTH;
                Direction back = rf.getOpposite();
                st.back = back;
                st.from = new Vec3(0.5 + back.getStepX() * 0.4, 0.07, 0.5 + back.getStepZ() * 0.4);
                Direction sf = sock.getValue(SocketBlock.FACING);
                double ax = link.getX() - pos.getX() + 0.5 - sf.getStepX() * 0.34;
                double az = link.getZ() - pos.getZ() + 0.5 - sf.getStepZ() * 0.34;
                double ay = link.getY() - pos.getY() + 0.375;
                st.adapter = new Vec3(ax, ay, az);
                st.out = sf;
                st.to = new Vec3(ax, ay - 0.125, az);
                st.lightTo = LevelRenderer.getLightColor(be.getLevel(), link);
                st.path = route(be.getLevel(), pos, st.from, st.to, sf);
            }
        }
    }

    static List<Vec3> route(Level level, BlockPos origin, Vec3 a, Vec3 b, Direction wall) {
        List<Vec3> pts = new ArrayList<>();
        Vec3 cur = new Vec3(a.x, 0.03, a.z);
        pts.add(a);
        pts.add(cur);
        double tx = b.x + wall.getStepX() * 0.04;
        double tz = b.z + wall.getStepZ() * 0.04;
        double dist = Math.hypot(tx - cur.x, tz - cur.z);
        int steps = Math.max(1, (int)Math.ceil(dist / 0.15));
        double sx = cur.x;
        double sz = cur.z;
        double ceiling = Math.max(cur.y, b.y) + 0.2;

        for (int i = 1; i <= steps; i++) {
            double x = sx + (tx - sx) * i / steps;
            double z = sz + (tz - sz) * i / steps;
            double top = surface(level, origin, x, ceiling, z);
            double y = Double.isNaN(top) ? cur.y : top + 0.03;
            if (y < cur.y - 0.04) {
                pts.add(new Vec3(x, cur.y, z));
                pts.add(new Vec3(x + (tx - sx) / steps * 0.6, y, z + (tz - sz) / steps * 0.6));
            } else if (y > cur.y + 0.04) {
                pts.add(new Vec3(cur.x, y, cur.z));
            }

            cur = new Vec3(x, y, z);
            pts.add(cur);
        }

        pts.add(new Vec3(tx, b.y - 0.06, tz));
        pts.add(b);
        return smooth(pts);
    }

    private static double surface(Level level, BlockPos origin, double x, double from, double z) {
        MutableBlockPos m = new MutableBlockPos();
        int bx = origin.getX() + (int)Math.floor(x);
        int bz = origin.getZ() + (int)Math.floor(z);
        int top = origin.getY() + (int)Math.floor(from);
        double fx = x - Math.floor(x);
        double fz = z - Math.floor(z);

        for (int y = top; y >= top - 6; y--) {
            m.set(bx, y, bz);
            if (!m.equals(origin)) {
                BlockState s = level.getBlockState(m);
                VoxelShape shape = s.getCollisionShape(level, m);
                if (!shape.isEmpty()) {
                    double best = Double.NaN;

                    for (AABB box : shape.toAabbs()) {
                        if (fx >= box.minX - 0.05 && fx <= box.maxX + 0.05 && fz >= box.minZ - 0.05 && fz <= box.maxZ + 0.05) {
                            best = Double.isNaN(best) ? box.maxY : Math.max(best, box.maxY);
                        }
                    }

                    if (!Double.isNaN(best)) {
                        double h = y - origin.getY() + best;
                        if (h <= from + 0.001) {
                            return h;
                        }
                    }
                }
            }
        }

        return Double.NaN;
    }

    private static List<Vec3> smooth(List<Vec3> in) {
        List<Vec3> pts = new ArrayList<>();

        for (Vec3 v : in) {
            if (pts.isEmpty() || pts.get(pts.size() - 1).distanceToSqr(v) > 1.0E-6) {
                pts.add(v);
            }
        }

        for (int pass = 0; pass < 3 && pts.size() > 2; pass++) {
            List<Vec3> out = new ArrayList<>();
            out.add(pts.get(0));

            for (int i = 0; i < pts.size() - 1; i++) {
                Vec3 p0 = pts.get(i);
                Vec3 p1 = pts.get(i + 1);
                out.add(p0.scale(0.75).add(p1.scale(0.25)));
                out.add(p0.scale(0.25).add(p1.scale(0.75)));
            }

            out.add(pts.get(pts.size() - 1));
            pts = out;
        }

        return pts;
    }

    public void submit(RouterCableRenderer.State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (st.from != null) {
            debugSubmit++;
            int light = Math.max(st.lightCoords, st.lightTo);
            collector.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(CABLE_TEX), (p, vc) -> {
                tube(p, vc, st.path, light);
                box(p, vc, st.adapter, st.out, 0.125, 0.125, 0.094, light, 1974050);
                box(p, vc, st.from.add(st.back.getStepX() * 0.05, 0.035, st.back.getStepZ() * 0.05), st.back, 0.045, 0.035, 0.05, light, 2500395);
            });
        }
    }

    private static void tube(Pose p, VertexConsumer vc, List<Vec3> path, int light) {
        double r = 0.026;
        int sides = 6;
        int ov = OverlayTexture.NO_OVERLAY;
        Vec3 prevSide = null;

        for (int i = 0; i + 1 < path.size(); i++) {
            Vec3 q0 = path.get(i);
            Vec3 q1 = path.get(i + 1);
            Vec3 d = q1.subtract(q0);
            if (!(d.lengthSqr() < 1.0E-8)) {
                d = d.normalize();
                Vec3 side = Math.abs(d.y) > 0.9 ? (prevSide != null ? prevSide : new Vec3(1.0, 0.0, 0.0)) : new Vec3(-d.z, 0.0, d.x).normalize();
                side = side.subtract(d.scale(side.dot(d))).normalize();
                prevSide = side;
                Vec3 up = side.cross(d).normalize();

                for (int k = 0; k < sides; k++) {
                    double a0 = k * Math.PI * 2.0 / sides;
                    double a1 = (k + 1) * Math.PI * 2.0 / sides;
                    Vec3 e0 = side.scale(Math.cos(a0) * r).add(up.scale(Math.sin(a0) * r));
                    Vec3 e1 = side.scale(Math.cos(a1) * r).add(up.scale(Math.sin(a1) * r));
                    Vec3 nrm = e0.add(e1).normalize();
                    int shade = nrm.y > 0.3 ? 4540495 : (nrm.y < -0.3 ? 2303016 : 3421756);
                    quad(vc, p, q0.add(e0), q0.add(e1), q1.add(e1), q1.add(e0), shade, ov, light, nrm);
                }
            }
        }
    }

    private static void box(Pose p, VertexConsumer vc, Vec3 c, Direction dir, double w, double h, double depth, int light, int rgb) {
        int ov = OverlayTexture.NO_OVERLAY;
        Vec3 f = new Vec3(dir.getStepX(), 0.0, dir.getStepZ()).scale(depth);
        Vec3 s = new Vec3(-dir.getStepZ(), 0.0, dir.getStepX()).scale(w);
        Vec3 u = new Vec3(0.0, h, 0.0);
        Vec3[] corners = new Vec3[8];

        for (int i = 0; i < 8; i++) {
            corners[i] = c.add(f.scale((i & 1) == 0 ? -1.0 : 1.0)).add(s.scale((i & 2) == 0 ? -1.0 : 1.0)).add(u.scale((i & 4) == 0 ? -1.0 : 1.0));
        }

        int[][] faces = new int[][]{{0, 2, 6, 4}, {1, 5, 7, 3}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 6, 7, 5}};

        for (int[] fc : faces) {
            Vec3 nrm = corners[fc[1]].subtract(corners[fc[0]]).cross(corners[fc[3]].subtract(corners[fc[0]])).normalize();
            quad(vc, p, corners[fc[0]], corners[fc[1]], corners[fc[2]], corners[fc[3]], rgb, ov, light, nrm);
        }
    }

    private static void quad(VertexConsumer vc, Pose p, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, int ov, int light, Vec3 n) {
        float u = 0.703125F;
        float v = 0.015625F;
        int r = rgb >> 16 & 0xFF;
        int g = rgb >> 8 & 0xFF;
        int bl = rgb & 0xFF;

        for (Vec3 q : new Vec3[]{a, b, c, d}) {
            vc.addVertex(p, (float)q.x, (float)q.y, (float)q.z)
                .setColor(r, g, bl, 255)
                .setUv(u, v)
                .setOverlay(ov)
                .setLight(light)
                .setNormal(p, (float)n.x, (float)n.y, (float)n.z);
        }
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Environment(EnvType.CLIENT)
    public static class State extends BlockEntityRenderState {
        Vec3 from;
        Vec3 to;
        int lightTo;
        Vec3 adapter;
        Direction out;
        Direction back;
        List<Vec3> path = List.of();
    }
}

package com.mavmavcat.domkredit.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.texture.OverlayTexture;

@Environment(EnvType.CLIENT)
final class MetroGeo {
    static final float ATLAS = 256.0F;
    static final float WU = 0.015625F;
    static final float WV = 0.015625F;

    private MetroGeo() {
    }

    @Environment(EnvType.CLIENT)
    static final class Brush {
        Pose pose;
        VertexConsumer vc;
        int light;
        int r;
        int g;
        int b;
        int a = 255;
        float[] uv;

        MetroGeo.Brush color(int rgb) {
            this.r = rgb >> 16 & 0xFF;
            this.g = rgb >> 8 & 0xFF;
            this.b = rgb & 0xFF;
            this.a = 255;
            this.uv = null;
            return this;
        }

        MetroGeo.Brush alpha(int alpha) {
            this.a = alpha;
            return this;
        }

        MetroGeo.Brush tex(float u0, float v0, float u1, float v1) {
            this.uv = new float[]{u0 / 256.0F, v0 / 256.0F, u1 / 256.0F, v1 / 256.0F};
            this.r = this.g = this.b = 255;
            this.a = 255;
            return this;
        }

        MetroGeo.Brush tint(float u0, float v0, float u1, float v1, int rgb) {
            this.uv = new float[]{u0 / 256.0F, v0 / 256.0F, u1 / 256.0F, v1 / 256.0F};
            this.r = rgb >> 16 & 0xFF;
            this.g = rgb >> 8 & 0xFF;
            this.b = rgb & 0xFF;
            this.a = 255;
            return this;
        }

        MetroGeo.Brush light(int l) {
            this.light = l;
            return this;
        }

        void quad(double x0, double y0, double z0, double x1, double y1, double z1, double x2, double y2, double z2, double x3, double y3, double z3) {
            if (this.uv == null) {
                this.quadUv(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, 0.015625F, 0.015625F, 0.015625F, 0.015625F);
            } else {
                this.quadUv(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, this.uv[0], this.uv[1], this.uv[2], this.uv[3]);
            }
        }

        void quadUv(
            double x0,
            double y0,
            double z0,
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2,
            double x3,
            double y3,
            double z3,
            float u0,
            float v0,
            float u1,
            float v1
        ) {
            double ux = x1 - x0;
            double uy = y1 - y0;
            double uz = z1 - z0;
            double vx = x3 - x0;
            double vy = y3 - y0;
            double vz = z3 - z0;
            float nx = (float)(uy * vz - uz * vy);
            float ny = (float)(uz * vx - ux * vz);
            float nz = (float)(ux * vy - uy * vx);
            float l = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l < 1.0E-9F) {
                double wx = x2 - x0;
                double wy = y2 - y0;
                double wz = z2 - z0;
                nx = (float)(uy * wz - uz * wy);
                ny = (float)(uz * wx - ux * wz);
                nz = (float)(ux * wy - uy * wx);
                l = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (l < 1.0E-9F) {
                    return;
                }
            }

            nx /= l;
            ny /= l;
            nz /= l;
            this.v(x0, y0, z0, u0, v0, nx, ny, nz);
            this.v(x1, y1, z1, u1, v0, nx, ny, nz);
            this.v(x2, y2, z2, u1, v1, nx, ny, nz);
            this.v(x3, y3, z3, u0, v1, nx, ny, nz);
        }

        void tri(double[] p0, float[] t0, double[] p1, float[] t1, double[] p2, float[] t2) {
            double ux = p1[0] - p0[0];
            double uy = p1[1] - p0[1];
            double uz = p1[2] - p0[2];
            double vx = p2[0] - p0[0];
            double vy = p2[1] - p0[1];
            double vz = p2[2] - p0[2];
            float nx = (float)(uy * vz - uz * vy);
            float ny = (float)(uz * vx - ux * vz);
            float nz = (float)(ux * vy - uy * vx);
            float l = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (!(l < 1.0E-9F)) {
                nx /= l;
                ny /= l;
                nz /= l;
                this.v(p0[0], p0[1], p0[2], t0[0], t0[1], nx, ny, nz);
                this.v(p1[0], p1[1], p1[2], t1[0], t1[1], nx, ny, nz);
                this.v(p2[0], p2[1], p2[2], t2[0], t2[1], nx, ny, nz);
                this.v(p2[0], p2[1], p2[2], t2[0], t2[1], nx, ny, nz);
            }
        }

        private void v(double x, double y, double z, float u, float vv, float nx, float ny, float nz) {
            this.vc
                .addVertex(this.pose, (float)x, (float)y, (float)z)
                .setColor(this.r, this.g, this.b, this.a)
                .setUv(u, vv)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(this.light)
                .setNormal(this.pose, nx, ny, nz);
        }

        void box(double x0, double y0, double z0, double x1, double y1, double z1) {
            if (x0 > x1) {
                double t = x0;
                x0 = x1;
                x1 = t;
            }

            if (y0 > y1) {
                double t = y0;
                y0 = y1;
                y1 = t;
            }

            if (z0 > z1) {
                double t = z0;
                z0 = z1;
                z1 = t;
            }

            int r0 = this.r;
            int g0 = this.g;
            int b0 = this.b;
            this.quad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
            this.shade(r0, g0, b0, 0.55);
            this.quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
            this.shade(r0, g0, b0, 0.82);
            this.quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
            this.quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);
            this.shade(r0, g0, b0, 0.7);
            this.quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);
            this.quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
            this.r = r0;
            this.g = g0;
            this.b = b0;
        }

        private void shade(int r0, int g0, int b0, double f) {
            this.r = (int)(r0 * f);
            this.g = (int)(g0 * f);
            this.b = (int)(b0 * f);
        }

        void wallX(double x, double y0, double y1, double z0, double z1) {
            this.quad(x, y0, z0, x, y0, z1, x, y1, z1, x, y1, z0);
        }

        void wallZ(double z, double y0, double y1, double x0, double x1) {
            this.quad(x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z);
        }

        void flat(double y, double x0, double x1, double z0, double z1) {
            this.quad(x0, y, z0, x0, y, z1, x1, y, z1, x1, y, z0);
        }

        void flatDown(double y, double x0, double x1, double z0, double z1) {
            this.quad(x0, y, z0, x1, y, z0, x1, y, z1, x0, y, z1);
        }

        void tiledX(double x, double y0, double y1, double z0, double z1, double tileZ, double tileY, float u0, float v0, float u1, float v1) {
            double z = z0;

            while (z < z1 - 1.0E-6) {
                double ze = Math.min(z1, z + tileZ);
                float ue = u0 + (u1 - u0) * (float)((ze - z) / tileZ);
                double y = y0;

                while (y < y1 - 1.0E-6) {
                    double yt = Math.min(y1, y + tileY);
                    float vs = v1 - (v1 - v0) * (float)((yt - y) / tileY);
                    this.quadUv(x, y, z, x, y, ze, x, yt, ze, x, yt, z, u0 / 256.0F, v1 / 256.0F, ue / 256.0F, vs / 256.0F);
                    y += tileY;
                }

                z += tileZ;
            }
        }

        void tiledYDown(double y, double x0, double x1, double z0, double z1, double tile, float u0, float v0, float u1, float v1) {
            double x = x0;

            while (x < x1 - 1.0E-6) {
                double xe = Math.min(x1, x + tile);
                float ue = u0 + (u1 - u0) * (float)((xe - x) / tile);

                for (double z = z0; z < z1 - 1.0E-6; z += tile) {
                    double ze = Math.min(z1, z + tile);
                    float ve = v0 + (v1 - v0) * (float)((ze - z) / tile);
                    this.quadUv(xe, y, z, xe, y, ze, x, y, ze, x, y, z, ue / 256.0F, v0 / 256.0F, u0 / 256.0F, ve / 256.0F);
                }

                x += tile;
            }
        }

        void tiledY(double y, double x0, double x1, double z0, double z1, double tile, float u0, float v0, float u1, float v1) {
            double x = x0;

            while (x < x1 - 1.0E-6) {
                double xe = Math.min(x1, x + tile);
                float ue = u0 + (u1 - u0) * (float)((xe - x) / tile);

                for (double z = z0; z < z1 - 1.0E-6; z += tile) {
                    double ze = Math.min(z1, z + tile);
                    float ve = v0 + (v1 - v0) * (float)((ze - z) / tile);
                    this.quadUv(x, y, z, x, y, ze, xe, y, ze, xe, y, z, u0 / 256.0F, v0 / 256.0F, ue / 256.0F, ve / 256.0F);
                }

                x += tile;
            }
        }

        void cylX(double cx, double cy, double cz, double rad, double hw, int n, double turn, float[] face, int sideRgb) {
            int keepR = this.r;
            int keepG = this.g;
            int keepB = this.b;

            for (int i = 0; i < n; i++) {
                double a0 = turn + i * Math.PI * 2.0 / n;
                double a1 = turn + (i + 1) * Math.PI * 2.0 / n;
                double y0 = cy + Math.cos(a0) * rad;
                double z0 = cz + Math.sin(a0) * rad;
                double y1 = cy + Math.cos(a1) * rad;
                double z1 = cz + Math.sin(a1) * rad;
                this.color(sideRgb);
                this.quad(cx - hw, y0, z0, cx - hw, y1, z1, cx + hw, y1, z1, cx + hw, y0, z0);
                float[] c = face == null
                    ? new float[]{0.015625F, 0.015625F}
                    : new float[]{(face[0] + face[2]) / 2.0F / 256.0F, (face[1] + face[3]) / 2.0F / 256.0F};
                float ru = face == null ? 0.0F : (face[2] - face[0]) / 2.0F / 256.0F;
                float rv = face == null ? 0.0F : (face[3] - face[1]) / 2.0F / 256.0F;
                double ta0 = i * Math.PI * 2.0 / n;
                double ta1 = (i + 1) * Math.PI * 2.0 / n;
                float[] t0 = new float[]{c[0] + ru * (float)Math.cos(ta0), c[1] + rv * (float)Math.sin(ta0)};
                float[] t1 = new float[]{c[0] + ru * (float)Math.cos(ta1), c[1] + rv * (float)Math.sin(ta1)};
                if (face == null) {
                    this.color(sideRgb);
                } else {
                    this.r = this.g = this.b = 255;
                }

                for (int sd : new int[]{-1, 1}) {
                    double x = cx + sd * hw;
                    this.tri(new double[]{x, cy, cz}, c, new double[]{x, y0, z0}, t0, new double[]{x, y1, z1}, t1);
                }
            }

            this.r = keepR;
            this.g = keepG;
            this.b = keepB;
            this.uv = null;
        }

        void cylZ(double cx, double cy, double z0, double z1, double rad, int n, int rgb) {
            this.color(rgb);

            for (int i = 0; i < n; i++) {
                double a0 = i * Math.PI * 2.0 / n;
                double a1 = (i + 1) * Math.PI * 2.0 / n;
                double x0 = cx + Math.cos(a0) * rad;
                double y0 = cy + Math.sin(a0) * rad;
                double x1 = cx + Math.cos(a1) * rad;
                double y1 = cy + Math.sin(a1) * rad;
                double f = 0.7 + 0.3 * Math.max(0.0, Math.sin((a0 + a1) / 2.0));
                int keepR = this.r;
                int keepG = this.g;
                int keepB = this.b;
                this.r = (int)(this.r * f);
                this.g = (int)(this.g * f);
                this.b = (int)(this.b * f);
                this.quad(x0, y0, z0, x1, y1, z0, x1, y1, z1, x0, y0, z1);
                this.r = keepR;
                this.g = keepG;
                this.b = keepB;
                this.tri(
                    new double[]{cx, cy, z0},
                    new float[]{0.015625F, 0.015625F},
                    new double[]{x1, y1, z0},
                    new float[]{0.015625F, 0.015625F},
                    new double[]{x0, y0, z0},
                    new float[]{0.015625F, 0.015625F}
                );
                this.tri(
                    new double[]{cx, cy, z1},
                    new float[]{0.015625F, 0.015625F},
                    new double[]{x0, y0, z1},
                    new float[]{0.015625F, 0.015625F},
                    new double[]{x1, y1, z1},
                    new float[]{0.015625F, 0.015625F}
                );
            }
        }

        void cylY(double cx, double cz, double y0, double y1, double rad, int n, int rgb) {
            this.color(rgb);

            for (int i = 0; i < n; i++) {
                double a0 = i * Math.PI * 2.0 / n;
                double a1 = (i + 1) * Math.PI * 2.0 / n;
                double x0 = cx + Math.cos(a0) * rad;
                double z0 = cz + Math.sin(a0) * rad;
                double x1 = cx + Math.cos(a1) * rad;
                double z1 = cz + Math.sin(a1) * rad;
                double f = 0.72 + 0.28 * Math.cos((a0 + a1) / 2.0 - 0.8);
                int keepR = this.r;
                int keepG = this.g;
                int keepB = this.b;
                this.r = (int)(this.r * f);
                this.g = (int)(this.g * f);
                this.b = (int)(this.b * f);
                this.quad(x0, y0, z0, x1, y0, z1, x1, y1, z1, x0, y1, z0);
                this.r = keepR;
                this.g = keepG;
                this.b = keepB;
            }
        }
    }
}

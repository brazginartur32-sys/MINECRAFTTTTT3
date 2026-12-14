package com.mavmavcat.domkredit.road;

import java.util.List;

final class RoadSpots {
    private RoadSpots() {
    }

    static int[] summit(RoadTerrain t, int x0, int z0, int r) {
        int m = 0;
        int[] xs = new int[(r + 1) * (r + 1) * 4 + 8];
        int[] zs = new int[xs.length];

        for (int dx = -r; dx <= r; dx += 2) {
            for (int dz = -r; dz <= r; dz += 2) {
                if (dx * dx + dz * dz <= r * r && m < xs.length) {
                    xs[m] = x0 + dx;
                    zs[m] = z0 + dz;
                    m++;
                }
            }
        }

        t.prefetch(xs, zs, m);
        int[] best = new int[]{x0, t.surface(x0, z0), z0};
        double bestD = 0.0;

        for (int k = 0; k < m; k++) {
            if (t.depth(xs[k], zs[k]) <= 0) {
                int h = t.surface(xs[k], zs[k]);
                double d = Math.hypot(xs[k] - x0, zs[k] - z0);
                if (h > best[1] || h == best[1] && d < bestD) {
                    best = new int[]{xs[k], h, zs[k]};
                    bestD = d;
                }
            }
        }

        return best;
    }

    static int[] policeSide(RoadTerrain t, RoadNet.Node n, List<RoadNet.Edge> edges) {
        double[] a = RoadPlaces.axes(n);
        int[] best = null;
        double bestScore = Double.MAX_VALUE;
        int[] spare = null;
        double spareClear = 7.0;

        for (int off : new int[]{13, 18, 23}) {
            for (int side = 1; side >= -1; side -= 2) {
                for (int u : new int[]{5, 2, 8, 11}) {
                    int x = (int)Math.floor(n.x + 0.5 + a[0] * u + a[2] * side * off);
                    int z = (int)Math.floor(n.z + 0.5 + a[1] * u + a[3] * side * off);
                    double clear = clearance(edges, x, z);
                    if (!(clear < 7.0)) {
                        int lo = Integer.MAX_VALUE;
                        int hi = Integer.MIN_VALUE;
                        boolean wet = false;

                        for (int dx = -4; dx <= 4; dx += 2) {
                            for (int dz = -4; dz <= 4; dz += 2) {
                                int h = t.surface(x + dx, z + dz);
                                lo = Math.min(lo, h);
                                hi = Math.max(hi, h);
                                wet |= t.depth(x + dx, z + dz) > 0;
                            }
                        }

                        if (!wet) {
                            if (clear < 10.0) {
                                if (clear > spareClear) {
                                    spareClear = clear;
                                    spare = new int[]{x, n.y, z};
                                }
                            } else {
                                double score = hi - lo
                                    + Math.abs(t.surface(x, z) - n.y) * 0.5
                                    + Math.abs(u - 5) * 0.3
                                    + (off - 13) * 0.4
                                    + (side < 0 ? 0.1 : 0.0);
                                if (score < bestScore) {
                                    bestScore = score;
                                    best = new int[]{x, n.y, z};
                                }
                            }
                        }
                    }
                }
            }
        }

        return best != null ? best : spare;
    }

    static double clearance(List<RoadNet.Edge> edges, int x, int z) {
        double best = Double.MAX_VALUE;

        for (RoadNet.Edge e : edges) {
            double half = e.width() / 2.0;

            for (int i = 0; i < e.n(); i++) {
                double d = Math.hypot(e.xs[i] - x, e.zs[i] - z) - half;
                if (d < best) {
                    best = d;
                }
            }
        }

        return best;
    }

    static boolean nearRoad(List<RoadNet.Edge> edges, int x, int z, double r) {
        return clearance(edges, x, z) < r;
    }
}

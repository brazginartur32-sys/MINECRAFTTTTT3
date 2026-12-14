package com.mavmavcat.domkredit.road;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;

final class RoadUpgrade {
    private static final double MIN_GAIN = 0.01;
    private static final double CORRIDOR = 12.0;

    private RoadUpgrade() {
    }

    static CompletableFuture<RoadUpgrade.Result> start(ServerLevel level, RoadNet net, List<int[]> houses) {
        return start(level, net, houses, true);
    }

    static CompletableFuture<RoadUpgrade.Result> start(ServerLevel level, RoadNet net, List<int[]> houses, boolean profiles) {
        List<RoadNet.Edge> copies = new ArrayList<>();

        for (RoadNet.Edge e : net.edges) {
            RoadNet.Edge c = new RoadNet.Edge();
            c.id = e.id;
            c.a = e.a;
            c.b = e.b;
            c.cls = e.cls;
            c.xs = (float[])e.xs.clone();
            c.zs = (float[])e.zs.clone();
            c.ys = (short[])e.ys.clone();
            c.kind = (byte[])e.kind.clone();
            copies.add(c);
        }

        Map<Integer, Integer> types = new HashMap<>();

        for (RoadNet.Node n : net.nodes) {
            types.put(n.id, n.type);
        }

        Set<Integer> busy = new HashSet<>();

        for (RoadNet.Access a : net.access) {
            busy.add(a.joinEdge);
        }

        RoadTerrain t = new RoadTerrain(level);
        List<int[]> hs = new ArrayList<>(houses);
        List<RoadUpgrade.NodeCopy> nodes = new ArrayList<>();

        for (RoadNet.Node n : net.nodes) {
            nodes.add(new RoadUpgrade.NodeCopy(n.id, n.type, n.x, n.y, n.z, n.dir, n.fx, n.fy, n.fz));
        }

        return CompletableFuture.supplyAsync(
            () -> {
                RoadUpgrade.Result r = profiles
                    ? run(t, copies, types, busy, hs)
                    : new RoadUpgrade.Result(new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>());
                places(t, copies, nodes, r.places());
                return r;
            },
            RoadPlanner.EXEC
        );
    }

    private static void places(RoadTerrain t, List<RoadNet.Edge> edges, List<RoadUpgrade.NodeCopy> nodes, Map<Integer, int[]> out) {
        for (RoadUpgrade.NodeCopy c : nodes) {
            if (c.type() == 6) {
                int[] side = RoadSpots.policeSide(t, c.node(), edges);
                if (side != null) {
                    out.put(c.id(), side);
                }
            } else if (c.type() == 4) {
                out.put(c.id(), RoadSpots.summit(t, c.fx(), c.fz(), 20));
            }
        }
    }

    private static int keep(Integer type) {
        if (type == null) {
            return 12;
        }

        if (RoadNet.parking(type)) {
            return 20;
        }

        return switch (type) {
            case 0 -> 18;
            case 7 -> 14;
            default -> 12;
        };
    }

    private static boolean land(RoadNet.Edge e, int k) {
        for (int q = Math.max(0, k - 12); q <= Math.min(e.n() - 1, k + 12); q++) {
            if (e.kind[q] != 0) {
                return false;
            }
        }

        return true;
    }

    private static float[][] straighten(RoadTerrain t, RoadNet.Edge e, int head, int tail, List<int[]> houses) {
        int n = e.n();
        int end = n - 1 - tail;
        if (end - head < 40) {
            return null;
        }

        List<double[]> out = new ArrayList<>();

        for (int i = 0; i <= head; i++) {
            out.add(new double[]{e.xs[i], e.zs[i]});
        }

        RoadPath.Params p = new RoadPath.Params();
        p.allowSea = false;
        boolean changed = false;
        int i = head;

        while (i < end) {
            if (!land(e, i)) {
                out.add(new double[]{e.xs[i + 1], e.zs[i + 1]});
                i++;
            } else {
                int j = i;

                while (j < end && land(e, j + 1)) {
                    j++;
                }

                if (j == i) {
                    out.add(new double[]{e.xs[i + 1], e.zs[i + 1]});
                    i++;
                } else {
                    if (j - i >= 24) {
                        int r0 = i;
                        int r1 = j;
                        List<int[]> path = new ArrayList<>();

                        for (int k = r0; k < r1; k += 8) {
                            path.add(new int[]{Math.round(e.xs[k]), Math.round(e.zs[k])});
                        }

                        path.add(new int[]{Math.round(e.xs[r1]), Math.round(e.zs[r1])});
                        RoadPath.Blocked closed = (x, z) -> t.depth(x, z) > 0 || far(e, r0, r1, x, z) || house(houses, x, z);
                        List<int[]> st = RoadPath.straighten(t, closed, (x, z) -> false, path, p);
                        if (st.size() < path.size()) {
                            List<double[]> pts = new ArrayList<>();
                            pts.add(new double[]{e.xs[r0], e.zs[r0]});

                            for (int k = 1; k < st.size() - 1; k++) {
                                pts.add(new double[]{st.get(k)[0] + 0.5, st.get(k)[1] + 0.5});
                            }

                            pts.add(new double[]{e.xs[r1], e.zs[r1]});
                            float[][] line = RoadPath.smoothExact(pts);

                            for (int k = 1; k < line[0].length; k++) {
                                out.add(new double[]{line[0][k], line[1][k]});
                            }

                            changed = true;
                            i = r1;
                            continue;
                        }
                    }

                    for (int k = i + 1; k <= j; k++) {
                        out.add(new double[]{e.xs[k], e.zs[k]});
                    }

                    i = j;
                }
            }
        }

        for (int k = Math.max(end, i) + 1; k < n; k++) {
            out.add(new double[]{e.xs[k], e.zs[k]});
        }

        if (!changed) {
            return null;
        }

        float[][] line = RoadPath.resample(out, 1.0);
        double oldLen = 0.0;

        for (int k = 1; k < n; k++) {
            oldLen += Math.hypot(e.xs[k] - e.xs[k - 1], e.zs[k] - e.zs[k - 1]);
        }

        double newLen = 0.0;

        for (int k = 1; k < line[0].length; k++) {
            newLen += Math.hypot(line[0][k] - line[0][k - 1], line[1][k] - line[1][k - 1]);
        }

        return newLen < oldLen * 0.99 ? line : null;
    }

    private static boolean far(RoadNet.Edge e, int r0, int r1, int x, int z) {
        double best = 144.0;

        for (int k = r0; k <= r1; k++) {
            double dx = e.xs[k] - x;
            double dz = e.zs[k] - z;
            if (dx * dx + dz * dz <= best) {
                return false;
            }
        }

        return true;
    }

    private static boolean house(List<int[]> houses, int x, int z) {
        for (int[] b : houses) {
            if (x >= b[0] - 6 && x <= b[2] + 6 && z >= b[1] - 6 && z <= b[3] + 6) {
                return true;
            }
        }

        return false;
    }

    private static int pin(Integer type, boolean start) {
        if (type == null) {
            return 3;
        }

        return switch (type) {
            case 0 -> 12;
            case 1, 6, 8, 9 -> 7;
            default -> 3;
            case 7 -> 6;
        };
    }

    private static RoadUpgrade.Result run(RoadTerrain t, List<RoadNet.Edge> edges, Map<Integer, Integer> types, Set<Integer> busy, List<int[]> houses) {
        Map<Integer, Double> nodeY = new HashMap<>();

        for (RoadNet.Edge e : edges) {
            nodeY.putIfAbsent(e.a, e.top(0));
            nodeY.putIfAbsent(e.b, e.top(e.n() - 1));
        }

        Map<Integer, float[][]> geom = new HashMap<>();

        for (RoadNet.Edge e : edges) {
            Integer ta = types.get(e.a);
            Integer tb = types.get(e.b);
            if (!busy.contains(e.id) && (ta == null || ta != 7) && (tb == null || tb != 7)) {
                float[][] line = straighten(t, e, keep(ta), keep(tb), houses);
                if (line != null) {
                    e.xs = line[0];
                    e.zs = line[1];
                    e.ys = new short[e.xs.length];
                    e.kind = new byte[e.xs.length];
                    geom.put(e.id, line);
                }
            }
        }

        for (RoadNet.Edge e : edges) {
            if (e.n() >= 2) {
                double y0 = nodeY.getOrDefault(e.a, e.top(0));
                double y1 = nodeY.getOrDefault(e.b, e.top(e.n() - 1));
                RoadPath.profile(t, e, y0, y1, pin(types.get(e.a), true), pin(types.get(e.b), false), 7);
            }
        }

        for (Entry<Integer, Integer> tn : types.entrySet()) {
            int type = tn.getValue();
            if (type == 8 || type == 9 || type == 1 || type == 6) {
                Double y = nodeY.get(tn.getKey());
                if (y != null) {
                    for (RoadNet.Edge e : edges) {
                        int n = e.n();
                        if (e.a == tn.getKey()) {
                            RoadPath.repin(e, 0, Math.min(n - 1, 6), y);
                        }

                        if (e.b == tn.getKey()) {
                            RoadPath.repin(e, Math.max(0, n - 7), n - 1, y);
                        }
                    }
                }
            }
        }

        Map<Integer, short[]> ys = new HashMap<>();
        Map<Integer, byte[]> kind = new HashMap<>();

        for (RoadNet.Edge e : edges) {
            ys.put(e.id, e.ys);
            kind.put(e.id, e.kind);
        }

        return new RoadUpgrade.Result(ys, kind, geom, new HashMap<>());
    }

    private record NodeCopy(int id, int type, int x, int y, int z, float dir, int fx, int fy, int fz) {
        RoadNet.Node node() {
            RoadNet.Node n = new RoadNet.Node();
            n.id = this.id;
            n.type = this.type;
            n.x = this.x;
            n.y = this.y;
            n.z = this.z;
            n.dir = this.dir;
            n.fx = this.fx;
            n.fy = this.fy;
            n.fz = this.fz;
            return n;
        }
    }

    record Result(Map<Integer, short[]> ys, Map<Integer, byte[]> kind, Map<Integer, float[][]> geom, Map<Integer, int[]> places) {
    }
}

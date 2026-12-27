package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.road.RoadNet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Маршрут машины патруля по дорожной сети: от участка к игроку и обратно, по своей полосе. */
final class RoadRide {
    /** x, y, z, сдвиг до середины правой полосы. */
    private record Pt(double x, double y, double z, double lane) {
    }

    private RoadRide() {
    }

    private static Pt pt(RoadNet.Edge e, int i) {
        return new Pt(e.xs[i], e.top(i), e.zs[i], e.cls == RoadNet.HIGHWAY ? 1.75 : e.cls == RoadNet.SECONDARY ? 1.2 : 0.0);
    }

    static double[] near(RoadNet net, double x, double z) {
        double[] n = net.nearest(x, z);
        return n == null ? new double[]{-1, 0, Double.MAX_VALUE} : n;
    }

    private static void run(List<Pt> out, RoadNet.Edge e, int from, int to) {
        int step = Integer.compare(to, from);
        for (int i = from; ; i += step) {
            out.add(pt(e, i));
            if (i == to) {
                break;
            }
        }
    }

    /** Самый короткий путь по дорогам от ближайшей к (x, z) точки до узла; null — дороги нет. */
    private static List<Pt> route(RoadNet net, double x, double z, RoadNet.Node goal) {
        List<Pt> out = new ArrayList<>();
        double[] at = near(net, x, z);
        RoadNet.Edge e = net.edge((int)at[0]);
        int i = (int)at[1];
        if (e == null) {
            return null;
        }

        // дом может стоять на своём подъезде — тогда начинаем с него
        RoadNet.Access drive = null;
        int di = 0;
        double best = at[2];
        for (RoadNet.Access a : net.access) {
            if (a.edge == null || net.edge(a.joinEdge) == null) {
                continue;
            }

            for (int k = 0; k < a.edge.n(); k++) {
                double d = (a.edge.xs[k] - x) * (a.edge.xs[k] - x) + (a.edge.zs[k] - z) * (a.edge.zs[k] - z);
                if (d < best) {
                    best = d;
                    drive = a;
                    di = k;
                }
            }
        }

        if (drive != null) {
            RoadNet.Edge j = net.edge(drive.joinEdge);
            int ji = Math.max(0, Math.min(j.n() - 1, drive.joinAt));
            int last = drive.edge.n() - 1;
            boolean head = Math.hypot(drive.edge.xs[0] - j.xs[ji], drive.edge.zs[0] - j.zs[ji]) < Math.hypot(drive.edge.xs[last] - j.xs[ji], drive.edge.zs[last] - j.zs[ji]);
            run(out, drive.edge, di, head ? 0 : last);
            e = j;
            i = ji;
        }

        Map<Integer, Double> dist = new HashMap<>();
        Map<Integer, RoadNet.Edge> by = new HashMap<>();
        PriorityQueue<double[]> q = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        dist.put(e.a, (double)i);
        q.add(new double[]{i, e.a});
        double back = e.n() - 1 - i;
        if (back < dist.getOrDefault(e.b, Double.MAX_VALUE)) {
            dist.put(e.b, back);
            q.add(new double[]{back, e.b});
        }

        while (!q.isEmpty()) {
            double[] c = q.poll();
            int node = (int)c[1];
            if (c[0] > dist.getOrDefault(node, Double.MAX_VALUE)) {
                continue;
            }

            if (node == goal.id) {
                break;
            }

            for (RoadNet.Edge w : net.edgesOf(node)) {
                int o = w.a == node ? w.b : w.a;
                double d = c[0] + w.length();
                if (d < dist.getOrDefault(o, Double.MAX_VALUE)) {
                    dist.put(o, d);
                    by.put(o, w);
                    q.add(new double[]{d, o});
                }
            }
        }

        if (!dist.containsKey(goal.id)) {
            return null;
        }

        List<Pt> tail = new ArrayList<>();
        int node = goal.id;
        while (by.containsKey(node)) {
            RoadNet.Edge w = by.get(node);
            boolean toB = w.b == node;
            List<Pt> part = new ArrayList<>();
            run(part, w, toB ? w.n() - 1 : 0, toB ? 0 : w.n() - 1);
            tail.addAll(part);
            node = toB ? w.a : w.b;
        }

        Collections.reverse(tail);
        run(out, e, i, node == e.a && (node != e.b || i <= back) ? 0 : e.n() - 1);
        out.addAll(tail);
        return out;
    }

    private static List<Vec3> lane(List<Pt> pts) {
        List<Vec3> out = new ArrayList<>();
        int n = pts.size();
        for (int i = 0; i < n; i++) {
            Pt a = pts.get(Math.max(0, i - 2));
            Pt b = pts.get(Math.min(n - 1, i + 2));
            Pt c = pts.get(i);
            double dx = b.x - a.x;
            double dz = b.z - a.z;
            double l = Math.hypot(dx, dz);
            if (l < 0.01) {
                continue;
            }

            // правая сторона по ходу
            out.add(new Vec3(c.x - dz / l * c.lane, c.y, c.z + dx / l * c.lane));
        }

        // сглаживание: на стыках дорог полосы не должны ломаться под прямым углом
        for (int k = 0; k < 3; k++) {
            List<Vec3> s = new ArrayList<>(out);
            for (int i = 1; i + 1 < out.size(); i++) {
                s.set(i, out.get(i - 1).add(out.get(i).scale(2.0)).add(out.get(i + 1)).scale(0.25));
            }

            out = s;
        }

        return out;
    }

    /** От места (x, z) до площадки узла. */
    static List<Vec3> to(RoadNet net, double x, double z, RoadNet.Node goal) {
        List<Pt> r = route(net, x, z, goal);
        return r == null || r.size() < 4 ? List.of() : lane(r);
    }

    static List<Vec3> from(RoadNet net, RoadNet.Node start, double x, double z) {
        List<Pt> r = route(net, x, z, start);
        if (r == null || r.size() < 4) {
            return List.of();
        }

        Collections.reverse(r);
        return lane(r);
    }

    static double length(List<Vec3> l) {
        double d = 0.0;
        for (int i = 1; i < l.size(); i++) {
            d += l.get(i).distanceTo(l.get(i - 1));
        }

        return d;
    }

    /** Первые len блоков. */
    static List<Vec3> head(List<Vec3> l, double len) {
        double d = 0.0;
        for (int i = 1; i < l.size(); i++) {
            d += l.get(i).distanceTo(l.get(i - 1));
            if (d >= len) {
                return new ArrayList<>(l.subList(0, i + 1));
            }
        }

        return new ArrayList<>(l);
    }

    static List<Vec3> tail(List<Vec3> l, double len) {
        List<Vec3> r = new ArrayList<>(l);
        Collections.reverse(r);
        r = head(r, len);
        Collections.reverse(r);
        return r;
    }

    /** Полотно под точкой на месте и чанк загружен. */
    static boolean firm(ServerLevel level, Vec3 v) {
        BlockPos p = BlockPos.containing(v.x, v.y - 0.3, v.z);
        if (!level.isLoaded(p)) {
            // впереди ещё не загружено, но дорога там уже построена
            return RoadNet.get(level.getServer()).built.contains(net.minecraft.world.level.ChunkPos.asLong(p));
        }

        BlockState s = level.getBlockState(p);
        BlockPos up = BlockPos.containing(v.x, v.y + 1.2, v.z);
        return !s.getCollisionShape(level, p).isEmpty() && level.getBlockState(up).getCollisionShape(level, up).isEmpty();
    }

    /** Кусок пути перед концом, где по дороге действительно можно проехать. */
    static List<Vec3> firmTail(ServerLevel level, List<Vec3> l, double len) {
        List<Vec3> t = tail(l, len);
        int bad = -1;
        int row = 0;
        for (int i = 0; i < t.size(); i++) {
            row = firm(level, t.get(i)) ? 0 : row + 1;
            if (row > 1) {
                bad = i;
            }
        }

        return new ArrayList<>(t.subList(bad + 1, t.size()));
    }

    static List<Vec3> firmHead(ServerLevel level, List<Vec3> l, double len) {
        List<Vec3> t = head(l, len);
        int row = 0;
        for (int i = 0; i < t.size(); i++) {
            row = firm(level, t.get(i)) ? 0 : row + 1;
            if (row > 1) {
                return new ArrayList<>(t.subList(0, Math.max(0, i - 1)));
            }
        }

        return t;
    }
}

package com.mavmavcat.domkredit.road;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.rail.RailBuilder;
import com.mavmavcat.domkredit.rail.RailConfig;
import com.mavmavcat.domkredit.rail.RailRoad;
import com.mavmavcat.domkredit.rail.RailRoute;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;

public final class RailRoads {
    public static final int VERSION = 2;
    private static CompletableFuture<List<int[]>> tracing;
    private static RailRoute tracingFor;

    private RailRoads() {
    }

    public static void reset() {
        tracing = null;
        tracingFor = null;
    }

    static double[] at(RailRoute r, double s, double v) {
        double[] c = r.at(Mth.clamp(s, 0.0, r.length));
        double[] f = r.dir(Mth.clamp(s, 0.0, r.length));
        return new double[]{c[0] - f[1] * v, c[1], c[2] + f[0] * v};
    }

    public static void tick(MinecraftServer server, RoadNet net, RailRoute r) {
        if (RoadService.enabled() && net.ready && net.rail < 2) {
            if (tracing == null || tracingFor != r) {
                tracingFor = r;
                tracing = trace(server, net, r);
            } else if (tracing.isDone()) {
                List<int[]> path;
                try {
                    path = tracing.join();
                } catch (RuntimeException e) {
                    DomKredit.LOGGER.warn("Дороги к электричке: подъезд не протрассирован", e);
                    path = null;
                }

                tracing = null;
                apply(server, net, r, path);
            }
        }
    }

    static double[] nearestRoad(RoadNet net, double x, double z) {
        double best = Double.MAX_VALUE;
        int be = -1;
        int bi = -1;

        for (RoadNet.Edge e : net.edges) {
            RoadNet.Node a = net.node(e.a);
            RoadNet.Node b = net.node(e.b);
            if ((a == null || a.type != 7 && a.type != 10 && a.type != 11 && a.type != 12)
                && (b == null || b.type != 7 && b.type != 10 && b.type != 11 && b.type != 12)) {
                for (int i = 2; i < e.n() - 2; i++) {
                    if (e.kind[i] == 0) {
                        double d = (e.xs[i] - x) * (e.xs[i] - x) + (e.zs[i] - z) * (e.zs[i] - z);
                        if (d < best) {
                            best = d;
                            be = e.id;
                            bi = i;
                        }
                    }
                }
            }
        }

        return be < 0 ? null : new double[]{be, bi, best};
    }

    private static double[] sv(RailRoute r, double x, double z) {
        int k = r.nearest(x, z, -1, 0);
        double[] c = r.at(k);
        double[] f = r.dir(k);
        double dx = x - c[0];
        double dz = z - c[2];
        return new double[]{k + dx * f[0] + dz * f[1], dx * -f[1] + dz * f[0]};
    }

    private static CompletableFuture<List<int[]>> trace(MinecraftServer server, RoadNet net, RailRoute r) {
        double s0 = r.stops[0].s();
        double[] start = at(r, s0, 45.5);
        int sx = (int)Math.floor(start[0]);
        int sz = (int)Math.floor(start[2]);
        List<int[]> boxes = new ArrayList<>(RoadService.houseBoxes(server));
        // Подъезд к вокзалу не идёт через кемпинг, озеро, смотровую, карьер или полицию.
        for (RoadNet.Node n : net.nodes) {
            if (n.type >= 2 && n.type <= 6) {
                int[] b = RoadPlaces.bounds(net, n);
                if (b != null) {
                    boxes.add(b);
                }
            }
        }

        // ...и не упирается в павильон метро, его площадку и ступени.
        // (Коробку, в которой стоит сам выезд с вокзала, не берём: иначе подъезд не найдёт дорогу вовсе.)
        for (int[] b : com.mavmavcat.domkredit.rail.RailPlanner.metroBoxes()) {
            if (!(sx >= b[0] - 16 && sx <= b[2] + 16 && sz >= b[1] - 16 && sz <= b[3] + 16)) {
                boxes.add(b);
            }
        }
        RoadTerrain t = new RoadTerrain(server.overworld());
        List<float[]> pts = new ArrayList<>();

        for (RoadNet.Edge e : net.edges) {
            RoadNet.Node a = net.node(e.a);
            RoadNet.Node b = net.node(e.b);
            if ((a == null || a.type != 7 && a.type < 10) && (b == null || b.type != 7 && b.type < 10)) {
                for (int i = 2; i < e.n() - 2; i += 2) {
                    if (e.kind[i] == 0) {
                        pts.add(new float[]{e.xs[i], e.zs[i], (float)e.top(i)});
                    }
                }
            }
        }

        int y0 = RailRoad.top(r, s0);
        return CompletableFuture.supplyAsync(() -> {
            // Несколько мест, куда можно выехать, — от лучшего к худшему, не ближе 70 блоков друг к другу.
            List<float[]> ranked = new ArrayList<>();
            for (float[] q : pts) {
                double d = Math.hypot(q[0] - sx, q[1] - sz);
                if (d > 1400.0) {
                    continue;
                }

                double dy = Math.abs(q[2] - y0);
                double[] w = sv(r, q[0], q[1]);
                boolean own = w[1] > 44.5 || w[0] < 0.0 || w[0] > r.length;
                ranked.add(new float[]{q[0], q[1], (float)(d + 6.0 * Math.max(0.0, dy - d * 0.2) + dy + (own ? 0.0 : 400.0))});
            }

            ranked.sort((u, v) -> Float.compare(u[2], v[2]));
            List<float[]> goals = new ArrayList<>();
            for (float[] q : ranked) {
                boolean far = true;
                for (float[] o : goals) {
                    far &= Math.hypot(o[0] - q[0], o[1] - q[1]) >= 70.0;
                }

                if (far) {
                    goals.add(q);
                    if (goals.size() >= 6) {
                        break;
                    }
                }
            }

            if (goals.isEmpty()) {
                return null;
            }

            List<int[]> zones = Zones.active();
            RoadPath.Blocked houses = (x, z) -> {
                for (int[] bx : boxes) {
                    if (x >= bx[0] - 6 && x <= bx[2] + 6 && z >= bx[1] - 6 && z <= bx[3] + 6) {
                        return true;
                    }
                }

                return Zones.near(zones, x, z, Zones.ROAD_MARGIN) != null;
            };
            RoadPath.Blocked closed = (x, z) -> {
                double[] wx = sv(r, x + 0.5, z + 0.5);
                return wx[0] > 0.0 && wx[0] < r.length && wx[1] > -12.5 && wx[1] < 43.5 || deadEnd(wx) || houses.test(x, z);
            };
            // Через сам вокзал — здание, площадь перед ним и перроны — подъезд не идёт никогда, даже если иначе никак.
            RoadPath.Blocked station = (x, z) -> atStation(r, x + 0.5, z + 0.5) || houses.test(x, z);

            // Сначала — не пересекая пути, потом — с переездом, потом — по крутому склону и через воду.
            // Прямой линии «напролом» больше нет: именно она уходила сквозь гору или обрывалась в воздухе.
            for (int hard = 0; hard < 4; hard++) {
                RoadPath.Blocked no = hard == 0 || hard == 2 ? closed : station;
                for (float[] to : goals) {
                    RoadPath.Params p = new RoadPath.Params();
                    p.allowSea = hard >= 2;
                    p.slope = hard >= 2 ? 1.6 : 0.6;
                    p.cx = sx;
                    p.cz = sz;
                    p.bound = 1500;
                    p.maxNodes = 40000;
                    List<int[]> path = RoadPath.search(t, no, sx, sz, Math.round(to[0]), Math.round(to[1]), p);
                    if (path != null) {
                        return RoadPath.straighten(t, no, (x, z) -> false, path, p);
                    }
                }
            }

            return null;
        });
    }

    /** Пути, вокзал и трасса у путей: подъезд к дому их обходит (cross — через сами пути можно, переездом). */
    static boolean onRail(RailRoute r, double x, double z, boolean cross) {
        double[] q = sv(r, x, z);
        return atStation(r, x, z) || !cross && q[0] > 0.0 && q[0] < r.length && q[1] > -14.0 && q[1] < 43.5;
    }

    /** Вокзал с площадью (с запасом на половину дороги и откос) или перроны у путей. */
    private static boolean atStation(RailRoute r, double x, double z) {
        double[] q = sv(r, x, z);
        double ds = Math.abs(q[0] - r.stops[0].s());
        return ds <= 36.0 && q[1] > 0.0 && q[1] < 43.5 || ds <= 52.0 && Math.abs(q[1]) < 17.0 || deadEnd(q);
    }

    /** Тупик за вокзалом: переезда там нет, дорога упёрлась бы в конец путей. */
    private static boolean deadEnd(double[] q) {
        return q[0] > -15.0 && q[0] < 2.0 && Math.abs(q[1]) < 14.0;
    }

    /** Подъезд обрывается у первой же дороги, до которой дошёл: дальше ехать по ней, а не строить вторую рядом. */
    private static float[][] cutAtRoad(RoadNet net, RailRoute r, float[][] line) {
        int n = line[0].length;
        for (int i = 14; i < n; i++) {
            double[] near = nearestRoad(net, line[0][i], line[1][i]);
            RoadNet.Edge e = near != null && near[2] < 20.0 ? net.edge((int)near[0]) : null;
            if (e != null && !atStation(r, e.xs[(int)near[1]], e.zs[(int)near[1]])) {
                List<double[]> pts = new ArrayList<>();
                for (int k = 0; k < i; k++) {
                    pts.add(new double[]{line[0][k], line[1][k]});
                }

                pts.add(new double[]{e.xs[(int)near[1]], e.zs[(int)near[1]]});
                return RoadPath.resample(pts, 1.0);
            }
        }

        return line;
    }

    private static void apply(MinecraftServer server, RoadNet net, RailRoute r, List<int[]> path) {
        List<Integer> gone = new ArrayList<>();

        for (RoadNet.Node n : net.nodes) {
            if (n.type == 10 || n.type == 11 || n.type == 12) {
                gone.add(n.id);
            }
        }

        LongOpenHashSet redo = new LongOpenHashSet();

        for (RoadNet.Edge e : net.edges) {
            if (gone.contains(e.a) || gone.contains(e.b)) {
                boolean ground = false;

                for (byte k : e.kind) {
                    ground |= k == 0;
                }

                if (ground) {
                    net.old.add(e);

                    for (int i = 0; i < e.n(); i++) {
                        chunksAround(redo, e.xs[i], e.zs[i], e.width() / 2.0 + 11.0);
                    }
                }
            }
        }

        net.edges.removeIf(ex -> gone.contains(ex.a) || gone.contains(ex.b));
        net.nodes.removeIf(n -> gone.contains(n.id));
        double[][] axis = new double[(int)(r.length / 8.0) + 1][];

        for (int k = 0; k < axis.length; k++) {
            axis[k] = r.at(Math.min(r.length, k * 8.0));
        }

        for (RoadNet.Edge e : net.edges) {
            for (int i = 0; i < e.n(); i += 3) {
                if (e.kind[i] == 0) {
                    for (double[] c : axis) {
                        double dx = e.xs[i] - c[0];
                        double dz = e.zs[i] - c[2];
                        if (dx * dx + dz * dz < 10000.0) {
                            chunksAround(redo, e.xs[i], e.zs[i], e.width() / 2.0 + 11.0);
                            break;
                        }
                    }
                }
            }
        }

        double s0 = r.stops[0].s();
        double sb = RailRoad.barrierS(r) - 12.0;
        double s1 = RailRoad.to(r);
        RoadTerrain t = new RoadTerrain(server.overworld());
        double[] vp = at(r, s0, 38.0);
        RoadNet.Node station = net.addNode(10, "Вокзал электричек", (int)Math.floor(vp[0]), RailRoad.top(r, s0), (int)Math.floor(vp[2]));
        double[] sq = at(r, s0, 27.5);
        station.fx = (int)Math.floor(sq[0]);
        station.fz = (int)Math.floor(sq[2]);
        station.fy = RailBuilder.platTop(r.at(s0)[1]) + 1;
        double[] bp = at(r, sb, 38.0);
        RoadNet.Node border = net.addNode(
            11, "Граница · КПП «" + RailConfig.get().borderStation + "»", (int)Math.floor(bp[0]), RailRoad.top(r, sb), (int)Math.floor(bp[2])
        );
        double[] booth = at(r, RailRoad.barrierS(r), 46.5);
        border.fx = (int)Math.floor(booth[0]);
        border.fz = (int)Math.floor(booth[2]);
        border.fy = RailRoad.top(r, RailRoad.barrierS(r));
        double[] cp = at(r, s1, 38.0);
        RoadNet.Node city = net.addNode(12, RailConfig.get().foreignCity, (int)Math.floor(cp[0]), RailRoad.top(r, s1), (int)Math.floor(cp[2]));
        RailRoute.Stop end = r.stops[r.stops.length - 1];
        double[] fountain = at(r, end.s(), 60.0);
        city.fx = (int)Math.floor(fountain[0]);
        city.fz = (int)Math.floor(fountain[2]);
        city.fy = RailBuilder.platTop(r.at(end.s())[1]) + 1;
        RoadNet.Edge a = railside(r, s0, sb);
        RoadNet.Edge b = railside(r, sb, s1);
        station.dir = RoadPlanner.yaw(a.xs[0] - a.xs[3], a.zs[0] - a.zs[3]);
        border.dir = RoadPlanner.yaw(a.xs[a.n() - 1] - a.xs[a.n() - 4], a.zs[a.n() - 1] - a.zs[a.n() - 4]);
        city.dir = RoadPlanner.yaw(b.xs[b.n() - 1] - b.xs[b.n() - 4], b.zs[b.n() - 1] - b.zs[b.n() - 4]);
        net.addEdge(a, station.id, border.id);
        net.addEdge(b, border.id, city.id);
        if (path != null && path.size() >= 2) {
            List<int[]> pts = new ArrayList<>();
            pts.add(new int[]{(int)Math.floor(vp[0]), (int)Math.floor(vp[2])});
            pts.addAll(path);
            RoadNet.Edge e = new RoadNet.Edge();
            e.cls = 1;
            float[][] line = cutAtRoad(net, r, RoadPath.smooth(pts));
            e.xs = line[0];
            e.zs = line[1];
            int last = e.n() - 1;
            double[] near = nearestRoad(net, e.xs[last], e.zs[last]);
            RoadNet.Node j;
            if (near != null && near[2] < 36.0) {
                RoadNet.Edge je = net.edge((int)near[0]);
                double y1 = je.top((int)near[1]);
                RoadPath.profile(t, e, RailRoad.top(r, s0), y1, 6, 3, 5);
                j = net.split(je, (int)near[1]);
            } else {
                DomKredit.LOGGER.warn("Дороги к электричке: подъезд не дошёл до сети дорог");
                RoadPath.profile(t, e, RailRoad.top(r, s0), t.surface(Math.round(e.xs[last]), Math.round(e.zs[last])), 6, 3, 5);
                j = net.addNode(8, "", Math.round(e.xs[last]), (int)Math.floor(e.top(last)), Math.round(e.zs[last]));
            }

            net.addEdge(e, station.id, j.id);
        }

        net.rail = 2;
        RoadService.rebuild(net, redo);
        DomKredit.LOGGER
            .info("Дороги к электричке: подъезд к вокзалу {}, трасса до КПП и в {}", path == null ? "не найден" : path.size() + " точек", city.name);
    }

    static void chunksAround(LongOpenHashSet out, double x, double z, double r) {
        for (int cx = Mth.floor((x - r) / 16.0); cx <= Mth.floor((x + r) / 16.0); cx++) {
            for (int cz = Mth.floor((z - r) / 16.0); cz <= Mth.floor((z + r) / 16.0); cz++) {
                out.add(ChunkPos.asLong(cx, cz));
            }
        }
    }

    private static RoadNet.Edge railside(RailRoute r, double s0, double s1) {
        int n = (int)Math.ceil(s1 - s0) + 1;
        RoadNet.Edge e = new RoadNet.Edge();
        e.cls = 0;
        e.xs = new float[n];
        e.zs = new float[n];
        e.ys = new short[n];
        e.kind = new byte[n];

        for (int i = 0; i < n; i++) {
            double s = Math.min(s1, s0 + i);
            double[] p = at(r, s, 38.0);
            e.xs[i] = (float)p[0];
            e.zs[i] = (float)p[2];
            e.ys[i] = (short)RailRoad.top2(r, s);
            e.kind[i] = 3;
        }

        return e;
    }

    public static String debugInfo(RoadNet net) {
        StringBuilder sb = new StringBuilder();

        for (RoadNet.Node n : net.nodes) {
            if (n.type == 10 || n.type == 11 || n.type == 12) {
                sb.append("«").append(n.name).append("» дорог ").append(net.edgesOf(n.id).size()).append("; ");
            }
        }

        return sb.length() == 0 ? "нет" : sb.toString();
    }
}

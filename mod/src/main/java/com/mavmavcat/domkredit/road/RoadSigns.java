package com.mavmavcat.domkredit.road;

import com.mavmavcat.domkredit.ModItems;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Map.Entry;
import java.util.function.IntUnaryOperator;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Display.ItemDisplay;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class RoadSigns {
    static final float FACE_YAW = 0.0F;
    static final float TEXT_YAW = 0.0F;

    private RoadSigns() {
    }

    static void compute(RoadNet net, RoadConfig cfg) {
        net.signs.clear();

        for (RoadNet.Edge e : net.edges) {
            speed(net, e, 1);
            speed(net, e, -1);
        }

        boards(net, cfg);
        special(net);
    }

    private static void speed(RoadNet net, RoadNet.Edge e, int dir) {
        int n = e.n();
        if (n >= 30) {
            int[] zone = new int[n];
            RoadNet.Node from = net.node(dir > 0 ? e.a : e.b);
            RoadNet.Node to = net.node(dir > 0 ? e.b : e.a);
            IntUnaryOperator idx = kx -> dir > 0 ? kx : n - 1 - kx;

            for (int k = 0; k < n; k++) {
                int z = 0;
                if (from != null && (from.type == 0 || from.type == 1) && k <= 110 || to != null && (to.type == 0 || to.type == 1) && k >= n - 111) {
                    z = 50;
                }

                zone[k] = z;
            }

            for (int k = 0; k < n; k++) {
                if (e.kind[idx.applyAsInt(k)] == 2) {
                    int s = k;

                    while (k < n && e.kind[idx.applyAsInt(k)] == 2) {
                        k++;
                    }

                    for (int j = Math.max(0, s - 50); j < Math.min(n, k + 10); j++) {
                        zone[j] = strict(zone[j], 50);
                    }
                }
            }

            for (int k = 0; k + 24 < n; k++) {
                double drop = e.top(idx.applyAsInt(k)) - e.top(idx.applyAsInt(k + 24));
                if (drop >= 4.0) {
                    for (int j = Math.max(0, k - 30); j <= k + 24; j++) {
                        zone[j] = strict(zone[j], 50);
                    }
                }
            }

            for (int k = 10; k + 10 < n; k++) {
                float[] a = e.dir(idx.applyAsInt(k - 10));
                float[] b = e.dir(idx.applyAsInt(k + 10));
                double ang = Math.toDegrees(Math.acos(Math.max(-1.0F, Math.min(1.0F, a[0] * b[0] + a[1] * b[1]))));
                if (ang > 55.0) {
                    for (int j = Math.max(0, k - 35); j <= Math.min(n - 1, k + 8); j++) {
                        zone[j] = strict(zone[j], 30);
                    }
                }
            }

            if (to != null && (to.type == 8 && net.edgesOf(to.id).size() >= 3 || RoadPlaces.hasParking(to.type))) {
                int len = RoadPlaces.hasParking(to.type) ? 50 : 40;

                for (int j = Math.max(0, n - len); j < n; j++) {
                    zone[j] = strict(zone[j], 30);
                }
            }

            if (e.cls == 2) {
                for (int j = 0; j < n; j++) {
                    zone[j] = strict(zone[j], 30);
                }
            }

            clean(zone);
            int prev = 0;

            for (int k = 0; k < n; k++) {
                int z = zone[k];
                if (z != prev) {
                    int at = k == 0 ? Math.min(n - 1, 14) : k;
                    if (z == 0) {
                        add(net, e, idx.applyAsInt(at), dir, prev == 30 ? 2 : 3, "", "");
                    } else {
                        add(net, e, idx.applyAsInt(at), dir, z == 30 ? 0 : 1, "", "");
                    }

                    prev = z;
                }
            }
        }
    }

    private static int strict(int a, int b) {
        if (a == 0) {
            return b;
        } else {
            return b == 0 ? a : Math.min(a, b);
        }
    }

    private static void clean(int[] zone) {
        int n = zone.length;

        for (int k = 0; k < n; k++) {
            if (zone[k] == 0) {
                int s = k;

                while (k < n && zone[k] == 0) {
                    k++;
                }

                if (s > 0 && k < n && k - s < 40) {
                    int fill = strict(zone[s - 1], zone[k]);

                    for (int j = s; j < k; j++) {
                        zone[j] = fill;
                    }
                }
            }
        }

        for (int k = 0; k < n; k++) {
            if (zone[k] != 0) {
                int s = k;
                int v = zone[k];

                while (k < n && zone[k] == v) {
                    k++;
                }

                if (k - s < 12 && (s > 0 || k < n)) {
                    int left = s > 0 ? zone[s - 1] : 0;

                    for (int j = s; j < k; j++) {
                        zone[j] = left;
                    }
                }

                k--;
            }
        }
    }

    private static void add(RoadNet net, RoadNet.Edge e, int i, int dir, int kind, String front, String back) {
        add(net, e, i, dir, kind, k -> new String[]{front, back});
    }

    private static void add(RoadNet net, RoadNet.Edge e, int i, int dir, int kind, RoadSigns.Texts texts) {
        int n = e.n();
        int guard = 0;
        i = Math.max(0, Math.min(n - 1, i));

        while (e.kind[i] != 0 && guard++ < 40) {
            i = Math.max(0, Math.min(n - 1, i - dir));
        }

        if (e.kind[i] == 0) {
            int x = 0;
            int z = 0;
            float yaw = 0.0F;
            boolean free = false;

            for (int shift = 0; shift < 4 && !free; shift++) {
                int ii = i - dir * 4 * shift;
                if (ii >= 0 && ii < n && e.kind[ii] == 0) {
                    float[] d = e.dir(ii);
                    double hx = d[0] * dir;
                    double hz = d[1] * dir;
                    double off = e.width() / 2.0 + 1.6;
                    x = (int)Math.floor(e.xs[ii] - hz * off);
                    z = (int)Math.floor(e.zs[ii] + hx * off);
                    yaw = RoadPlanner.yaw(-hx, -hz);

                    for (RoadNet.Sign s : net.signs) {
                        if (s.kind == kind && Math.hypot(s.x - x, s.z - z) < 25.0 && Math.abs(wrap(s.yaw - yaw)) < 45.0) {
                            return;
                        }
                    }

                    if (Math.hypot(x - net.hubX, z - net.hubZ) < 12.5) {
                        return;
                    }

                    free = !onOtherRoad(net, e, x + 0.5, z + 0.5);

                    for (RoadNet.Sign s : net.signs) {
                        if (Math.hypot(s.x - x, s.z - z) < 3.0) {
                            free = false;
                            break;
                        }
                    }

                    if (free) {
                        i = ii;
                    }
                }
            }

            if (free) {
                String[] t = texts.at(i);
                if (t != null && (kind != 6 || !t[0].isEmpty())) {
                    RoadNet.Sign s = new RoadNet.Sign();
                    s.kind = kind;
                    s.x = x;
                    s.z = z;
                    s.y = (int)Math.ceil(e.top(i));
                    s.yaw = yaw;
                    s.front = t[0];
                    s.back = t[1];
                    net.signs.add(s);
                }
            }
        }
    }

    private static boolean onOtherRoad(RoadNet net, RoadNet.Edge own, double x, double z) {
        for (RoadNet.Edge o : net.edges) {
            double r = o.width() / 2.0 + 1.2;

            for (int k = 0; k < o.n(); k++) {
                double dx = o.xs[k] - x;
                double dz = o.zs[k] - z;
                if (dx * dx + dz * dz < r * r) {
                    return true;
                }
            }
        }

        return Math.hypot(x - net.hubX, z - net.hubZ) < 14.0;
    }

    private static double wrap(double a) {
        a %= 360.0;
        if (a > 180.0) {
            a -= 360.0;
        }

        if (a < -180.0) {
            a += 360.0;
        }

        return a;
    }

    private static void boards(RoadNet net, RoadConfig cfg) {
        for (RoadNet.Node j : net.nodes) {
            List<RoadNet.Edge> es = net.edgesOf(j.id);
            boolean town = j.type == 0;
            if (town || j.type == 8 && es.size() >= 3) {
                Map<Integer, List<double[]>> via = destinations(net, j);

                for (RoadNet.Edge e : es) {
                    boolean atA = e.a == j.id;
                    int n = e.n();
                    if (n >= 40) {
                        float[] out = atA ? e.dir(Math.min(n - 1, 8)) : e.dir(Math.max(0, n - 9));
                        double ox = atA ? out[0] : -out[0];
                        double oz = atA ? out[1] : -out[1];
                        if (town) {
                            List<double[]> places = via.getOrDefault(e.id, List.of());
                            if (!places.isEmpty()) {
                                add(net, e, atA ? 20 : n - 21, atA ? 1 : -1, 6, i -> {
                                    double along = along(e, atA, i);
                                    return new String[]{lines(net, "↑", places, -along), "↑ " + j.name + " (центр)  " + km(along)};
                                });
                            }
                        } else {
                            double ax = -ox;
                            double az = -oz;
                            add(net, e, atA ? 28 : n - 29, atA ? -1 : 1, 6, i -> {
                                double along = along(e, atA, i);
                                StringBuilder front = new StringBuilder();

                                for (RoadNet.Edge f : es) {
                                    if (f != e) {
                                        boolean fa = f.a == j.id;
                                        float[] fd = fa ? f.dir(Math.min(f.n() - 1, 8)) : f.dir(Math.max(0, f.n() - 9));
                                        double fx = fa ? fd[0] : -fd[0];
                                        double fz = fa ? fd[1] : -fd[1];
                                        String l = lines(net, arrow(ax, az, fx, fz, cfg.turnThreshold), via.getOrDefault(f.id, List.of()), along);
                                        if (!l.isEmpty()) {
                                            if (front.length() > 0) {
                                                front.append('\n');
                                            }

                                            front.append(l);
                                        }
                                    }
                                }

                                return new String[]{front.toString(), lines(net, "↑", via.getOrDefault(e.id, List.of()), -along)};
                            });
                        }
                    }
                }
            }
        }
    }

    static String arrow(double ax, double az, double bx, double bz, int threshold) {
        double dot = ax * bx + az * bz;
        double cross = ax * bz - az * bx;
        double ang = Math.toDegrees(Math.atan2(cross, dot));
        if (Math.abs(ang) <= threshold) {
            return "↑";
        } else {
            return ang > 0.0 ? "→" : "←";
        }
    }

    private static double along(RoadNet.Edge e, boolean atA, int i) {
        double d = 0.0;
        if (atA) {
            for (int k = 1; k <= i; k++) {
                d += Math.hypot(e.xs[k] - e.xs[k - 1], e.zs[k] - e.zs[k - 1]);
            }
        } else {
            for (int k = i + 1; k < e.n(); k++) {
                d += Math.hypot(e.xs[k] - e.xs[k - 1], e.zs[k] - e.zs[k - 1]);
            }
        }

        return d;
    }

    private static String lines(RoadNet net, String arrow, List<double[]> places, double shift) {
        StringBuilder sb = new StringBuilder();

        for (double[] d : places) {
            RoadNet.Node n = net.node((int)d[1]);
            double walk = n == null ? 0.0 : Math.hypot(n.fx - n.x, n.fz - n.z);
            if (sb.length() > 0) {
                sb.append('\n');
            }

            sb.append(arrow).append(' ').append(n == null ? "?" : n.name).append("  ").append(km(Math.max(0.0, d[0] + shift) + walk));
        }

        return sb.toString();
    }

    private static Map<Integer, List<double[]>> destinations(RoadNet net, RoadNet.Node j) {
        Map<Integer, Double> dist = new HashMap<>();
        Map<Integer, Integer> first = new HashMap<>();
        PriorityQueue<double[]> q = new PriorityQueue<>(Comparator.comparingDouble(a -> a[0]));
        dist.put(j.id, 0.0);
        q.add(new double[]{0.0, j.id, -1.0});

        while (!q.isEmpty()) {
            double[] cur = q.poll();
            int u = (int)cur[1];
            if (!(cur[0] > dist.getOrDefault(u, Double.MAX_VALUE))) {
                for (RoadNet.Edge e : net.edges) {
                    if (e.a == u || e.b == u) {
                        int v = e.a == u ? e.b : e.a;
                        double nd = cur[0] + e.length();
                        if (nd < dist.getOrDefault(v, Double.MAX_VALUE)) {
                            dist.put(v, nd);
                            first.put(v, u == j.id ? e.id : (int)cur[2]);
                            q.add(new double[]{nd, v, u == j.id ? e.id : cur[2]});
                        }
                    }
                }
            }
        }

        Map<Integer, List<double[]>> byEdge = new HashMap<>();

        for (RoadNet.Node n : net.nodes) {
            if (n != j && RoadNet.place(n.type) && first.containsKey(n.id)) {
                byEdge.computeIfAbsent(first.get(n.id), k -> new ArrayList<>()).add(new double[]{dist.get(n.id), n.id});
            }
        }

        Map<Integer, List<double[]>> out = new HashMap<>();

        for (Entry<Integer, List<double[]>> en : byEdge.entrySet()) {
            en.getValue().sort(Comparator.comparingDouble(a -> a[0]));
            out.put(en.getKey(), new ArrayList<>(en.getValue().subList(0, Math.min(2, en.getValue().size()))));
        }

        return out;
    }

    static String km(double blocks) {
        return blocks < 1000.0 ? Math.round(blocks / 10.0) * 10L + " м" : String.format(Locale.ROOT, "%.1f км", blocks / 1000.0).replace('.', ',');
    }

    private static void special(RoadNet net) {
        for (RoadNet.Node n : net.nodes) {
            for (RoadNet.Edge e : net.edgesOf(n.id)) {
                boolean atB = e.b == n.id;
                int len = e.n();
                if (RoadPlaces.hasParking(n.type) && atB && len > 8) {
                    add(net, e, len - 4, 1, 4, "", "");
                    add(net, e, Math.max(0, len - 70), 1, 7, n.name, n.name);
                    if (len > 40) {
                        // Название ещё раз у самого въезда на площадку — чтобы было ясно, куда приехал.
                        add(net, e, len - 16, 1, 7, n.name, n.name);
                    }
                }

                if (n.type == 9 && e.a == n.id && e.cls == 2 && len > 8) {
                    add(net, e, 4, 1, 5, "", "");
                }

                if (n.type == 0 && len > 130) {
                    add(net, e, e.a == n.id ? 118 : len - 119, e.a == n.id ? -1 : 1, 7, n.name, n.name);
                }
            }
        }
    }

    static void place(RoadBuilder.Painter p, RoadNet.Sign s) {
        if (p.inside(s.x, s.z) && !p.forbidden(s.x, s.y, s.z) && !p.built(s.x, s.y, s.y + 3, s.z)) {
            boolean tall = s.kind == 6 || s.kind == 7 || s.kind == 5;
            int h = tall ? 3 : 2;
            p.clearAbove(s.x, s.y, s.z, h + 2, 6);
            p.fillBelow(s.x, s.y - 1, s.z, 12);

            for (int k = 0; k < h; k++) {
                p.set(s.x, s.y + k, s.z, Blocks.IRON_BARS.defaultBlockState());
            }

            ServerLevel level = p.level;
            double cx = s.x + 0.5;
            double cz = s.z + 0.5;
            double yaw = Math.toRadians(s.yaw);
            double fx = -Math.sin(yaw) * 0.09;
            double fz = Math.cos(yaw) * 0.09;
            switch (s.kind) {
                case 0:
                    item(level, ModItems.SIGN_30, cx + fx, s.y + h + 0.45, cz + fz, s.yaw, 0.95F);
                    break;
                case 1:
                    item(level, ModItems.SIGN_50, cx + fx, s.y + h + 0.45, cz + fz, s.yaw, 0.95F);
                    break;
                case 2:
                    item(level, ModItems.SIGN_END30, cx + fx, s.y + h + 0.45, cz + fz, s.yaw, 0.95F);
                    break;
                case 3:
                    item(level, ModItems.SIGN_END50, cx + fx, s.y + h + 0.45, cz + fz, s.yaw, 0.95F);
                    break;
                case 4:
                    item(level, ModItems.SIGN_STOP, cx + fx, s.y + h + 0.5, cz + fz, s.yaw, 0.95F);
                    item(level, ModItems.SIGN_PARKING, cx + fx, s.y + h - 0.45, cz + fz, s.yaw, 0.75F);
                    break;
                case 5:
                    item(level, ModItems.SIGN_NATURE, cx + fx, s.y + h + 0.55, cz + fz, s.yaw, 1.0F);
                    break;
                case 6:
                default:
                    text(level, s.front, cx + fx, s.y + h - 0.2, cz + fz, s.yaw, -14787794, -1, 1.5F);
                    if (!s.back.isEmpty()) {
                        text(level, s.back, cx - fx, s.y + h - 0.2, cz - fz, s.yaw + 180.0F, -14787794, -1, 1.5F);
                    }
                    break;
                case 7:
                    text(level, s.front, cx + fx, s.y + h - 0.1, cz + fz, s.yaw, -723724, -15658735, 2.2F);
                    text(level, s.back.isEmpty() ? s.front : s.back, cx - fx, s.y + h - 0.1, cz - fz, s.yaw + 180.0F, -723724, -15658735, 2.2F);
            }
        }
    }

    private static void item(ServerLevel level, Item item, double x, double y, double z, float yaw, float scale) {
        ItemDisplay d = EntityType.ITEM_DISPLAY.create(level, EntitySpawnReason.COMMAND);
        if (d != null) {
            d.setItemStack(new ItemStack(item));
            d.setItemTransform(ItemDisplayContext.FIXED);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()));
            d.setBrightnessOverride(new Brightness(12, 15));
            d.setViewRange(com.mavmavcat.domkredit.mobile.MobileConfig.get().signView());
            d.snapTo(x, y, z, yaw + 0.0F, 0.0F);
            d.addTag("domkredit_sign");
            level.addFreshEntity(d);
        }
    }

    static void text(ServerLevel level, String text, double x, double y, double z, float yaw, int bg, int fg, float scale) {
        text(level, text, x, y, z, yaw, bg, fg, scale, "domkredit_sign");
    }

    static void text(ServerLevel level, String text, double x, double y, double z, float yaw, int bg, int fg, float scale, String tag) {
        TextDisplay d = EntityType.TEXT_DISPLAY.create(level, EntitySpawnReason.COMMAND);
        if (d != null) {
            d.setText(Component.literal(text).withStyle(st -> st.withColor(fg & 16777215)));
            d.setBackgroundColor(bg);
            d.setLineWidth(220);
            d.setFlags((byte)(bg == -14787794 ? 8 : 0));
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()));
            d.setBrightnessOverride(new Brightness(12, 15));
            d.setViewRange(com.mavmavcat.domkredit.mobile.MobileConfig.get().signView());
            d.snapTo(x, y, z, yaw + 0.0F, 0.0F);
            d.addTag(tag);
            level.addFreshEntity(d);
        }
    }

    private interface Texts {
        String[] at(int var1);
    }
}

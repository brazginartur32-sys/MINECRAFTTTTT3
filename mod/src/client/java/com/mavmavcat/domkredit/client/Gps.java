package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.mobile.MobileConfig;
import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.road.RoadConfig;
import com.mavmavcat.domkredit.taxi.TaxiEntity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.Entity;

@Environment(EnvType.CLIENT)
public final class Gps {
    static final int STRAIGHT = 0;
    static final int LEFT = 1;
    static final int RIGHT = 2;
    static final int SHARP_LEFT = 3;
    static final int SHARP_RIGHT = 4;
    static final int UTURN = 5;
    static final int FREE = 6;
    static final int ARRIVE = 7;
    static final int ROUND = 8;
    private static final double RING_R = 8.5;
    static final int DRIVE = 0;
    static final int WALK = 1;
    private static boolean active;
    private static int targetNode = -1;
    private static String targetName = "";
    private static boolean offroad;
    private static double fx;
    private static double fz;
    private static double arriveR = 4.0;
    private static float[] rx = new float[0];
    private static float[] rz = new float[0];
    private static float[] ry = new float[0];
    private static float[] cum = new float[0];
    private static float total;
    private static final List<float[]> MANEUVERS = new ArrayList<>();
    private static float prog;
    private static int offTicks;
    private static boolean joining;
    private static int phase = 0;
    private static int arrivedTicks = -1;
    private static int wrongTicks;
    private static boolean wrong;
    private static float shownAt = -1.0F;
    private static double heading;
    private static double lastX = Double.NaN;
    private static double lastZ;
    private static boolean moving;
    private static int sinceMove = 100;
    static String lineA = "";
    static String lineB = "";
    static String bottom = "";
    static int arrow = 0;
    static double arrowAngle;
    private static final String[] ICON_STRAIGHT = new String[]{
        "....WW....", "...WWWW...", "..WWWWWW..", ".WW.WW.WW.", "....WW....", "....WW....", "....WW....", "....WW....", "....WW....", "....WW...."
    };
    private static final String[] ICON_RIGHT = new String[]{
        "......W...", "......WW..", "WWWWWWWWW.", "WWWWWWWWWW", "WW....WW..", "WW....W...", "WW........", "WW........", "WW........", "WW........"
    };
    private static final String[] ICON_UTURN = new String[]{
        "..WWWWW...", ".WWWWWWW..", "WW.....WW.", "WW.....WW.", "WW.....WW.", "WW...WWWWW", "WW....WWW.", "WW.....W..", "WW........", "WW........"
    };
    private static final String[] ICON_ROUND = new String[]{
        "....WW....", "...WWWW...", "..WWWWWW..", ".WW.WW.WW.", "WW..WW..WW", "WW......WW", ".WW....WW.", "..WWWWWW..", "....WW....", "....WW...."
    };
    private static final String[] ICON_ARRIVE = new String[]{
        "..WWWWWW..", ".WWWWWWWW.", "WWW....WWW", "WW......WW", "WW......WW", "WWW....WWW", ".WWWWWWWW.", "..WWWWWW..", "....WW....", "....WW...."
    };

    private Gps() {
    }

    public static boolean active() {
        return active;
    }

    public static String targetName() {
        return targetName;
    }

    public static int targetNode() {
        return targetNode;
    }

    public static float remaining() {
        return rx.length == 0 ? 0.0F : (float)(phase == 1 ? walkLeft() : Math.max(0.0F, total - prog) + walkLen());
    }

    public static boolean start(int node, String name) {
        ClientRoads.Node n = ClientRoads.node(node);
        if (n == null) {
            return false;
        }

        targetNode = node;
        offroad = false;
        targetName = name;
        fx = n.fx + 0.5;
        fz = n.fz + 0.5;
        arriveR = n.type == 0 ? 11.0 : (n.type == 6 ? 5.0 : (n.type == 1 ? 7.0 : 4.0));
        return begin();
    }

    public static boolean startOffroad(double x, double z, String name) {
        targetNode = -1;
        offroad = true;
        fx = x;
        fz = z;
        arriveR = 5.0;
        targetName = name;
        return begin();
    }

    public static void stop() {
        if (active) {
            tellServer(false);
        }

        active = false;
        targetNode = -1;
        rx = new float[0];
        MANEUVERS.clear();
        arrivedTicks = -1;
    }

    private static void tellServer(boolean on) {
        if (Minecraft.getInstance().getConnection() != null) {
            try {
                ClientState.send("ph_gps", 0, 0, 0, on);
            } catch (RuntimeException var2) {
            }
        }
    }

    private static boolean begin() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && !ClientState.phoneDead() && route(p.getX(), p.getZ())) {
            if (!active) {
                tellServer(true);
            }

            active = true;
            arrivedTicks = -1;
            phase = 0;
            wrong = false;
            wrongTicks = 0;
            offTicks = 0;
            shownAt = -1.0F;
            heading = Math.toRadians(p.getVehicle() != null ? p.getVehicle().getYRot() : p.getYRot());
            lastX = Double.NaN;
            return true;
        } else {
            active = false;
            return false;
        }
    }

    private static double walkLen() {
        return rx.length == 0 ? 0.0 : Math.hypot(fx - rx[rx.length - 1], fz - rz[rz.length - 1]);
    }

    private static double walkLeft() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? 0.0 : Math.hypot(fx - p.getX(), fz - p.getZ());
    }

    private static Gps.Proj project(double px, double pz) {
        Gps.Proj best = null;

        for (ClientRoads.Edge e : ClientRoads.EDGES) {
            if (!(px < e.minX - 400.0F) && !(px > e.maxX + 400.0F) && !(pz < e.minZ - 400.0F) && !(pz > e.maxZ + 400.0F)
                || best == null
                || !(best.dist() < 400.0)) {
                for (int k = 0; k + 1 < e.n(); k++) {
                    double[] q = onSegment(px, pz, e.x[k], e.z[k], e.x[k + 1], e.z[k + 1]);
                    if (best == null || q[0] < best.dist()) {
                        float pos = (float)(e.cum[k] + q[1] * (e.cum[k + 1] - e.cum[k]));
                        best = new Gps.Proj(e, pos, q[0], q[2], q[3]);
                    }
                }
            }
        }

        return best;
    }

    private static double[] onSegment(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax;
        double dz = bz - az;
        double l2 = dx * dx + dz * dz;
        double t = l2 < 1.0E-9 ? 0.0 : Math.max(0.0, Math.min(1.0, ((px - ax) * dx + (pz - az) * dz) / l2));
        double qx = ax + dx * t;
        double qz = az + dz * t;
        return new double[]{Math.hypot(px - qx, pz - qz), t, qx, qz};
    }

    private static boolean route(double px, double pz) {
        if (ClientRoads.ready && !ClientRoads.EDGES.isEmpty()) {
            Gps.Proj s = project(px, pz);
            if (s == null) {
                return false;
            }

            Gps.Proj q = offroad ? project(fx, fz) : null;
            if (!offroad && ClientRoads.node(targetNode) == null) {
                return false;
            }

            Map<Integer, Double> dist = new HashMap<>();
            Map<Integer, Integer> via = new HashMap<>();
            PriorityQueue<double[]> pq = new PriorityQueue<>(Comparator.comparingDouble(a -> a[0]));
            dist.put(s.e().a, (double)s.pos());
            dist.put(s.e().b, (double)(s.e().length() - s.pos()));
            via.put(s.e().a, -1);
            via.put(s.e().b, -1);
            pq.add(new double[]{s.pos(), s.e().a});
            pq.add(new double[]{s.e().length() - s.pos(), s.e().b});

            while (!pq.isEmpty()) {
                double[] cur = pq.poll();
                int u = (int)cur[1];
                if (!(cur[0] > dist.getOrDefault(u, Double.MAX_VALUE))) {
                    for (ClientRoads.Edge e : ClientRoads.EDGES) {
                        if (e.a == u || e.b == u) {
                            int v = e.a == u ? e.b : e.a;
                            double nd = cur[0] + e.length();
                            if (nd < dist.getOrDefault(v, Double.MAX_VALUE)) {
                                dist.put(v, nd);
                                via.put(v, e.id);
                                pq.add(new double[]{nd, v});
                            }
                        }
                    }
                }
            }

            List<Gps.Piece> pieces = new ArrayList<>();
            Gps.Piece tail = null;
            int endNode;
            if (offroad) {
                ClientRoads.Edge qe = q.e();
                double viaA = dist.getOrDefault(qe.a, Double.MAX_VALUE) + q.pos();
                double viaB = dist.getOrDefault(qe.b, Double.MAX_VALUE) + (qe.length() - q.pos());
                if (qe == s.e()) {
                    pieces.add(new Gps.Piece(qe, s.pos(), q.pos()));
                    return finish(pieces, px, pz);
                }

                if (viaA <= viaB) {
                    endNode = qe.a;
                    tail = new Gps.Piece(qe, 0.0F, q.pos());
                } else {
                    endNode = qe.b;
                    tail = new Gps.Piece(qe, qe.length(), q.pos());
                }
            } else {
                endNode = targetNode;
                if (!dist.containsKey(endNode)) {
                    return false;
                }
            }

            List<Gps.Piece> middle = new ArrayList<>();
            int cur = endNode;
            int guard = 0;

            while (via.containsKey(cur) && via.get(cur) != -1 && guard++ < 500) {
                ClientRoads.Edge e = ClientRoads.edge(via.get(cur));
                int prev = e.a == cur ? e.b : e.a;
                middle.add(0, new Gps.Piece(e, e.a == prev ? 0.0F : e.length(), e.a == prev ? e.length() : 0.0F));
                cur = prev;
            }

            ClientRoads.Edge se = s.e();
            pieces.add(new Gps.Piece(se, s.pos(), cur == se.a ? 0.0F : se.length()));
            pieces.addAll(middle);
            if (tail != null) {
                pieces.add(tail);
            }

            return finish(pieces, px, pz);
        } else {
            return false;
        }
    }

    private static void addPiece(Gps.Piece pc, List<float[]> out) {
        ClientRoads.Edge e = pc.e();
        boolean fwd = pc.to() >= pc.from();
        float lo = Math.min(pc.from(), pc.to());
        float hi = Math.max(pc.from(), pc.to());
        List<float[]> pts = new ArrayList<>();
        pts.add(at(e, lo));

        for (int k = 0; k < e.n(); k++) {
            if (e.cum[k] > lo + 0.05F && e.cum[k] < hi - 0.05F) {
                pts.add(new float[]{e.x[k], e.z[k], e.y[k]});
            }
        }

        pts.add(at(e, hi));
        if (!fwd) {
            Collections.reverse(pts);
        }

        for (float[] p : pts) {
            if (out.isEmpty() || Math.hypot(out.get(out.size() - 1)[0] - p[0], out.get(out.size() - 1)[1] - p[1]) > 0.05) {
                out.add(p);
            }
        }
    }

    private static float[] at(ClientRoads.Edge e, float pos) {
        for (int k = 0; k + 1 < e.n(); k++) {
            if (pos <= e.cum[k + 1] || k + 2 == e.n()) {
                float seg = Math.max(1.0E-4F, e.cum[k + 1] - e.cum[k]);
                float f = Math.max(0.0F, Math.min(1.0F, (pos - e.cum[k]) / seg));
                return new float[]{e.x[k] + (e.x[k + 1] - e.x[k]) * f, e.z[k] + (e.z[k + 1] - e.z[k]) * f, e.y[k] + (e.y[k + 1] - e.y[k]) * f};
            }
        }

        return new float[]{e.x[0], e.z[0], e.y[0]};
    }

    private static boolean finish(List<Gps.Piece> pieces, double px, double pz) {
        List<float[]> pts = new ArrayList<>();
        List<float[]> joints = new ArrayList<>();

        for (Gps.Piece pc : pieces) {
            if (!pts.isEmpty()) {
                joints.add(pts.get(pts.size() - 1));
            }

            addPiece(pc, pts);
        }

        if (pts.size() < 2) {
            float[] a = pts.isEmpty() ? new float[]{(float)px, (float)pz, 64.0F} : pts.get(0);
            pts.clear();
            pts.add(a);
            pts.add(new float[]{a[0] + 0.1F, a[1], a[2]});
        }

        List<Gps.Ring> rings = roundabouts(pts, joints);
        int n = pts.size();
        rx = new float[n];
        rz = new float[n];
        ry = new float[n];
        cum = new float[n];

        for (int i = 0; i < n; i++) {
            rx[i] = pts.get(i)[0];
            rz[i] = pts.get(i)[1];
            ry[i] = pts.get(i)[2];
            if (i > 0) {
                cum[i] = cum[i - 1] + (float)Math.hypot(rx[i] - rx[i - 1], rz[i] - rz[i - 1]);
            }
        }

        total = cum[n - 1];
        prog = 0.0F;
        joining = Math.hypot(px - rx[0], pz - rz[0]) > 12.0;
        IdentityHashMap<float[], Integer> index = new IdentityHashMap<>();

        for (int i = 0; i < n; i++) {
            index.put(pts.get(i), i);
        }

        List<Float> jointPos = new ArrayList<>();

        for (float[] j : joints) {
            Integer i = index.get(j);
            if (i != null) {
                jointPos.add(cum[i]);
            }
        }

        List<float[]> ringPos = new ArrayList<>();

        for (Gps.Ring r : rings) {
            Integer a = index.get(r.in());
            Integer b = index.get(r.out());
            if (a != null && b != null) {
                ringPos.add(new float[]{cum[a], cum[b], r.exit()});
            }
        }

        maneuvers(jointPos, ringPos);
        return true;
    }

    private static List<Gps.Ring> roundabouts(List<float[]> pts, List<float[]> joints) {
        List<Gps.Ring> out = new ArrayList<>();
        ClientRoads.Node town = null;

        for (ClientRoads.Node nd : ClientRoads.NODES) {
            if (nd.type == 0) {
                town = nd;
            }
        }

        if (town == null) {
            return out;
        }

        double hx = town.x + 0.5;
        double hz = town.z + 0.5;
        List<Double> exits = new ArrayList<>();

        for (ClientRoads.Edge e : ClientRoads.EDGES) {
            if (e.a == town.id || e.b == town.id) {
                for (int k = 0; k < e.n(); k++) {
                    int i = e.a == town.id ? k : e.n() - 1 - k;
                    if (Math.hypot(e.x[i] - hx, e.z[i] - hz) >= 8.5) {
                        exits.add(Math.atan2(e.z[i] - hz, e.x[i] - hx));
                        break;
                    }
                }
            }
        }

        for (int ji = joints.size() - 1; ji >= 0; ji--) {
            float[] jp = joints.get(ji);
            int j = indexOf(pts, jp);
            if (j >= 0 && !(Math.hypot(jp[0] - hx, jp[1] - hz) > 2.5)) {
                int a = j;

                while (a > 0 && Math.hypot(pts.get(a)[0] - hx, pts.get(a)[1] - hz) < 8.5) {
                    a--;
                }

                int b = j;

                while (b < pts.size() - 1 && Math.hypot(pts.get(b)[0] - hx, pts.get(b)[1] - hz) < 8.5) {
                    b++;
                }

                if (!(Math.hypot(pts.get(a)[0] - hx, pts.get(a)[1] - hz) < 8.5) && !(Math.hypot(pts.get(b)[0] - hx, pts.get(b)[1] - hz) < 8.5)) {
                    float[] en = cross(pts.get(a), pts.get(a + 1), hx, hz);
                    float[] ex = cross(pts.get(b), pts.get(b - 1), hx, hz);
                    double aE = Math.atan2(en[1] - hz, en[0] - hx);
                    double aX = Math.atan2(ex[1] - hz, ex[0] - hx);
                    double sweep = aE - aX;

                    while (sweep <= 0.3) {
                        sweep += Math.PI * 2;
                    }

                    while (sweep > 6.583185307179586) {
                        sweep -= Math.PI * 2;
                    }

                    int passed = 0;

                    for (double ak : exits) {
                        double d = aE - ak;

                        while (d <= 0.0) {
                            d += Math.PI * 2;
                        }

                        while (d > Math.PI * 2) {
                            d -= Math.PI * 2;
                        }

                        if (d > 0.3 && d < sweep - 0.3) {
                            passed++;
                        }
                    }

                    float y = jp[2];
                    en[2] = y;
                    ex[2] = y;
                    List<float[]> arc = new ArrayList<>();
                    arc.add(en);
                    int steps = Math.max(2, (int)Math.ceil(sweep * 8.5 / 1.5));

                    for (int k = 1; k < steps; k++) {
                        double ang = aE - sweep * k / steps;
                        arc.add(new float[]{(float)(hx + Math.cos(ang) * 8.5), (float)(hz + Math.sin(ang) * 8.5), y});
                    }

                    arc.add(ex);

                    for (int k = b - 1; k > a; k--) {
                        pts.remove(k);
                    }

                    pts.addAll(a + 1, arc);
                    joints.remove(ji);
                    out.add(new Gps.Ring(en, ex, passed + 1));
                }
            }
        }

        return out;
    }

    private static int indexOf(List<float[]> pts, float[] p) {
        for (int i = 0; i < pts.size(); i++) {
            if (pts.get(i) == p) {
                return i;
            }
        }

        return -1;
    }

    private static float[] cross(float[] outside, float[] inside, double hx, double hz) {
        double lo = 0.0;
        double hi = 1.0;

        for (int k = 0; k < 30; k++) {
            double m = (lo + hi) / 2.0;
            double x = outside[0] + (inside[0] - outside[0]) * m;
            double z = outside[1] + (inside[1] - outside[1]) * m;
            if (Math.hypot(x - hx, z - hz) >= 8.5) {
                lo = m;
            } else {
                hi = m;
            }
        }

        return new float[]{(float)(outside[0] + (inside[0] - outside[0]) * lo), (float)(outside[1] + (inside[1] - outside[1]) * lo), outside[2]};
    }

    private static void maneuvers(List<Float> joints, List<float[]> rings) {
        MANEUVERS.clear();
        int threshold = RoadConfig.get().turnThreshold;

        for (float at : joints) {
            double ang = turn(at, 10.0F);
            if (Math.abs(ang) >= threshold) {
                MANEUVERS.add(new float[]{at, type(ang), (float)ang, at});
            }
        }

        for (float[] r : rings) {
            MANEUVERS.add(new float[]{r[0], 8.0F, r[2], r[1]});
        }

        float last = -100.0F;

        for (float pos = 15.0F; pos < total - 15.0F; pos += 2.0F) {
            double ang = turn(pos, 10.0F);
            if (!(Math.abs(ang) < 70.0)) {
                double peak = ang;

                float peakPos;
                for (peakPos = pos; pos + 2.0F < total - 15.0F && Math.abs(turn(pos + 2.0F, 10.0F)) >= Math.abs(peak); peakPos = pos) {
                    pos += 2.0F;
                    peak = turn(pos, 10.0F);
                }

                boolean nearJoint = false;

                for (float[] m : MANEUVERS) {
                    if (peakPos > m[0] - 25.0F && peakPos < m[3] + 25.0F) {
                        nearJoint = true;
                    }
                }

                if (!nearJoint && peakPos - last > 30.0F) {
                    MANEUVERS.add(new float[]{peakPos, type(peak), (float)peak, peakPos});
                    last = peakPos;
                }
            }
        }

        MANEUVERS.sort(Comparator.comparingDouble(mx -> mx[0]));
    }

    private static int type(double ang) {
        if (ang > 0.0) {
            return ang > 120.0 ? 4 : 2;
        } else {
            return ang < -120.0 ? 3 : 1;
        }
    }

    private static double turn(float pos, float d) {
        float[] a = point(pos - d);
        float[] b = point(pos);
        float[] c = point(pos + d);
        double ax = b[0] - a[0];
        double az = b[1] - a[1];
        double bx = c[0] - b[0];
        double bz = c[1] - b[1];
        return !(ax * ax + az * az < 1.0E-4) && !(bx * bx + bz * bz < 1.0E-4) ? Math.toDegrees(Math.atan2(ax * bz - az * bx, ax * bx + az * bz)) : 0.0;
    }

    static float[] point(float pos) {
        int n = rx.length;
        if (n == 0) {
            return new float[]{0.0F, 0.0F, 0.0F};
        }

        pos = Math.max(0.0F, Math.min(total, pos));
        int lo = 0;
        int hi = n - 1;

        while (lo + 1 < hi) {
            int mid = lo + hi >>> 1;
            if (cum[mid] <= pos) {
                lo = mid;
            } else {
                hi = mid;
            }
        }

        float seg = Math.max(1.0E-4F, cum[hi] - cum[lo]);
        float f = Math.max(0.0F, Math.min(1.0F, (pos - cum[lo]) / seg));
        return new float[]{rx[lo] + (rx[hi] - rx[lo]) * f, rz[lo] + (rz[hi] - rz[lo]) * f, ry[lo] + (ry[hi] - ry[lo]) * f};
    }

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (active && p != null) {
            double x = p.getX();
            double z = p.getZ();
            updateHeading(p, x, z);
            if (arrivedTicks >= 0) {
                if (++arrivedTicks > 60) {
                    stop();
                }
            } else if (Math.hypot(fx - x, fz - z) < arriveR) {
                arrivedTicks = 0;
                instruction(x, z);
            } else {
                if (phase == 0) {
                    drive(x, z);
                } else if (Math.hypot(fx - x, fz - z) > Math.max(30.0, walkLen() * 1.5 + 20.0)) {
                    route(x, z);
                    phase = 0;
                    shownAt = -1.0F;
                }

                instruction(x, z);
                if (RoadConfig.get().blueStrip && p.tickCount % 4 == 0) {
                    strip(mc, x, z);
                }
            }
        } else {
            lastX = Double.NaN;
        }
    }

    private static void drive(double x, double z) {
        double best = Double.MAX_VALUE;
        float bestPos = prog;

        for (int i = 0; i + 1 < rx.length; i++) {
            if (!(cum[i + 1] < prog - 12.0F) && !(cum[i] > prog + 60.0F)) {
                double[] q = onSegment(x, z, rx[i], rz[i], rx[i + 1], rz[i + 1]);
                float pos = (float)(cum[i] + q[1] * (cum[i + 1] - cum[i]));
                if (q[0] < best - 0.5 || Math.abs(q[0] - best) <= 0.5 && Math.abs(pos - prog) < Math.abs(bestPos - prog)) {
                    best = q[0];
                    bestPos = pos;
                }
            }
        }

        boolean nearPlace = Math.hypot(fx - x, fz - z) < Math.max(40.0, walkLen() + 20.0);
        if (joining) {
            if (best < 10.0) {
                joining = false;
                prog = bestPos;
                offTicks = 0;
            } else {
                if (nearPlace) {
                    phase = 1;
                    return;
                }

                if (++offTicks > 60) {
                    route(x, z);
                    offTicks = 0;
                    shownAt = -1.0F;
                }
            }
        } else if (best < 14.0) {
            prog = bestPos;
            offTicks = 0;
        } else {
            if (nearPlace) {
                phase = 1;
                offTicks = 0;
                return;
            }

            offTicks++;
            if (offTicks > 60 && best > 25.0) {
                route(x, z);
                offTicks = 0;
                shownAt = -1.0F;
                wrong = false;
                wrongTicks = 0;
            }
        }

        double toEnd = Math.hypot(rx[rx.length - 1] - x, rz[rz.length - 1] - z);
        if (!joining && (total - prog < 6.0F || toEnd < 6.0)) {
            phase = 1;
        }
    }

    private static void updateHeading(LocalPlayer p, double x, double z) {
        Entity v = p.getVehicle();
        double dx = Double.isNaN(lastX) ? 0.0 : x - lastX;
        double dz = Double.isNaN(lastX) ? 0.0 : z - lastZ;
        moving = dx * dx + dz * dz > 0.0036;
        sinceMove = moving ? 0 : Math.min(100, sinceMove + 1);
        if (v instanceof CarEntity || v instanceof TaxiEntity) {
            heading = Math.toRadians(v.getYRot());
        } else if (moving) {
            turnHeading(Math.atan2(-dx, dz), 0.35);
        } else if (sinceMove > 10) {
            turnHeading(Math.toRadians(p.getYRot()), 0.25);
        }

        lastX = x;
        lastZ = z;
    }

    private static void turnHeading(double to, double k) {
        double diff = Math.atan2(Math.sin(to - heading), Math.cos(to - heading));
        heading += diff * k;
    }

    private static void instruction(double x, double z) {
        double toF = Math.hypot(fx - x, fz - z);
        if (arrivedTicks >= 0) {
            arrow = 7;
            lineA = "Вы прибыли";
            lineB = targetName;
            bottom = targetName;
        } else if (phase == 1) {
            arrow = 6;
            arrowAngle = relative(fx - x, fz - z);
            lineA = offroad ? "Далее без дороги" : "Дальше пешком";
            lineB = fmt(toF);
            bottom = targetName + " · " + fmt(toF);
        } else {
            double remaining = Math.max(0.0F, total - prog);
            double walk = walkLen();
            bottom = targetName + " · " + fmt(remaining + walk);
            if (joining) {
                float[] s = point(prog);
                arrow = 6;
                arrowAngle = relative(s[0] - x, s[1] - z);
                lineA = "Выезд на дорогу";
                lineB = fmt(Math.hypot(s[0] - x, s[1] - z));
            } else {
                float[] a = point(prog);
                float[] b = point(prog + 12.0F);
                double diff = Math.abs(Math.toDegrees(relative(b[0] - a[0], b[1] - a[1])));
                if (!wrong) {
                    if (diff <= 110.0) {
                        wrongTicks = 0;
                    } else if (sinceMove < 10 && ++wrongTicks > 25) {
                        wrong = true;
                    }
                } else if (diff < 70.0) {
                    wrong = false;
                    wrongTicks = 0;
                }

                if (wrong) {
                    arrow = 5;
                    lineA = "Развернитесь";
                    lineB = "";
                } else {
                    float[] next = null;

                    for (float[] m : MANEUVERS) {
                        if (m[3] > prog + 2.0F) {
                            next = m;
                            break;
                        }
                    }

                    if (next != null && next[1] == 8.0F && next[0] - prog <= 400.0F) {
                        double d = Math.max(0.0F, next[0] - prog);
                        if (!(d <= 150.0) && shownAt != next[0]) {
                            arrow = 0;
                        } else {
                            arrow = 8;
                            shownAt = next[0];
                        }

                        String exit = (int)next[2] + "-й съезд";
                        if (d < 25.0) {
                            lineA = "На кольце";
                            lineB = exit;
                        } else {
                            lineA = "Через " + fmtRound(d);
                            lineB = "на кольце " + exit;
                        }
                    } else if (next != null && next[0] - prog <= 400.0F) {
                        double d = next[0] - prog;

                        String turn = switch ((int)next[1]) {
                            case 1 -> "налево";
                            case 2 -> "направо";
                            default -> "резко налево";
                            case 4 -> "резко направо";
                        };
                        if (!(d <= 150.0) && shownAt != next[0]) {
                            arrow = 0;
                        } else {
                            arrow = (int)next[1];
                            shownAt = next[0];
                        }

                        if (d < 25.0) {
                            lineA = "Поверните";
                            lineB = turn;
                        } else {
                            lineA = "Через " + fmtRound(d);
                            lineB = "поверните " + turn;
                        }
                    } else {
                        arrow = 0;
                        if (walk > 6.0 && remaining <= 200.0) {
                            lineA = "Прямо " + fmtRound(remaining);
                            lineB = offroad ? "дальше без дороги" : "там парковка, дальше пешком";
                        } else {
                            lineA = "Прямо";
                            lineB = fmt(remaining);
                        }
                    }
                }
            }
        }
    }

    private static double relative(double dx, double dz) {
        double fx0 = -Math.sin(heading);
        double fz0 = Math.cos(heading);
        return Math.atan2(fx0 * dz - fz0 * dx, fx0 * dx + fz0 * dz);
    }

    static String fmt(double m) {
        return m >= 1000.0 ? String.format(Locale.ROOT, "%.1f км", m / 1000.0).replace('.', ',') : Math.round(m / 10.0) * 10L + " м";
    }

    private static String fmtRound(double m) {
        return m >= 1000.0 ? fmt(m) : (m < 100.0 ? Math.round(m / 10.0) * 10L : Math.round(m / 50.0) * 50L) + " м";
    }

    private static void strip(Minecraft mc, double x, double z) {
        if (mc.level != null) {
            DustParticleOptions dust = new DustParticleOptions(3113197, 1.3F);
            if (phase == 1) {
                double d = Math.hypot(fx - x, fz - z);
                double y = mc.player.getY();

                for (double t = 2.0; t < Math.min(d, 24.0); t += 2.0) {
                    mc.level.addParticle(dust, x + (fx - x) * t / d, y + 0.12, z + (fz - z) * t / d, 0.0, 0.0, 0.0);
                }
            } else {
                for (float pos = prog + 3.0F; pos < Math.min(total, prog + 45.0F); pos += 2.5F) {
                    float[] q = point(pos);
                    mc.level.addParticle(dust, q[0], q[2] + 0.12, q[1], 0.0, 0.0, 0.0);
                }
            }
        }
    }

    public static void render(GuiGraphics g, DeltaTracker dt) {
        long dkmT0 = PerfTimer.start();
        try {
        Minecraft mc = Minecraft.getInstance();
        RoadConfig cfg = RoadConfig.get();
        if (active && cfg.enabled && cfg.gpsHud && !mc.options.hideGui && mc.player != null && rx.length != 0) {
            float s = cfg.hudSize;
            int w = Math.round(118.0F * s);
            int mh = Math.round(100.0F * s);
            int th = Math.round(30.0F * s);
            int bh = Math.round(13.0F * s);
            int x0 = g.guiWidth() - w - 6;
            int y0 = Math.max(4, g.guiHeight() / 2 - (th + mh + bh) / 2 - 10);
            g.fill(x0, y0, x0 + w, y0 + th, arrow == 7 ? -265380280 : -266375205);
            icon(g, x0 + Math.round(4.0F * s), y0 + Math.round(5.0F * s), Math.max(1, Math.round(2.0F * s)));
            int tx0 = x0 + Math.round(30.0F * s);
            text(g, lineA, tx0, y0 + Math.round(5.0F * s), w - (tx0 - x0) - 3, -1, 1.0F * s);
            text(g, lineB, tx0, y0 + Math.round(17.0F * s), w - (tx0 - x0) - 3, -1839361, 0.8F * s);
            int my = y0 + th;
            map(g, mc, x0, my, w, mh, s, dt.getGameTimeDeltaPartialTick(true));
            int by = my + mh;
            g.fill(x0, by, x0 + w, by + bh, -266329048);
            text(g, bottom, x0 + 4, by + Math.round(3.0F * s), w - 8, -1, 0.8F * s);
        }
    
        } finally {
            PerfTimer.stop("gpsHud", dkmT0);
        }
    }

    private static void text(GuiGraphics g, String t, int x, int y, int maxW, int color, float scale) {
        Font font = Minecraft.getInstance().font;
        float sc = scale;
        int wpx = font.width(t);
        if (wpx * sc > maxW) {
            sc = (float)maxW / Math.max(1, wpx);
        }

        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(sc, sc);
        g.drawString(font, t, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private static void map(GuiGraphics g, Minecraft mc, int x0, int y0, int w, int h, float s, float pt) {
        g.fill(x0, y0, x0 + w, y0 + h, -535487968);
        double px = mc.player.xo + (mc.player.getX() - mc.player.xo) * pt;
        double pz = mc.player.zo + (mc.player.getZ() - mc.player.zo) * pt;
        double scale = 0.75 * s;
        int cx = x0 + w / 2;
        int cy = y0 + Math.round(h * 0.64F);
        double fx0 = -Math.sin(heading);
        double fz0 = Math.cos(heading);
        double rxv = -Math.cos(heading);
        double rzv = -Math.sin(heading);
        double reach = (w + h) / scale;
        g.enableScissor(x0, y0, x0 + w, y0 + h);

        for (ClientRoads.Edge e : ClientRoads.EDGES) {
            if (!(px < e.minX - reach) && !(px > e.maxX + reach) && !(pz < e.minZ - reach) && !(pz > e.maxZ + reach)) {
                int color = e.cls == 0 ? -3551530 : (e.cls == 1 ? -6643285 : -6518938);
                int thick = Math.max(1, Math.round((e.cls == 0 ? 3 : 2) * s));

                for (int k = 0; k + 1 < e.n(); k++) {
                    double dx0 = e.x[k] - px;
                    double dz0 = e.z[k] - pz;
                    if (!(Math.abs(dx0) > reach) || !(Math.abs(dz0) > reach)) {
                        double dx1 = e.x[k + 1] - px;
                        double dz1 = e.z[k + 1] - pz;
                        line(
                            g,
                            cx + (dx0 * rxv + dz0 * rzv) * scale,
                            cy - (dx0 * fx0 + dz0 * fz0) * scale,
                            cx + (dx1 * rxv + dz1 * rzv) * scale,
                            cy - (dx1 * fx0 + dz1 * fz0) * scale,
                            thick,
                            color
                        );
                    }
                }
            }
        }

        int rt = Math.max(2, Math.round(4.0F * s));
        if (phase == 0 && joining) {
            float[] st = point(0.0F);
            dashed(g, cx, cy, 0.0, 0.0, st[0] - px, st[1] - pz, rxv, rzv, fx0, fz0, scale, Math.max(1, rt - 1));
        }

        if (phase == 0) {
            float[] prev = point(prog);

            for (float pos = prog + 2.0F; pos <= total + 0.001; pos += 2.0F) {
                float[] q = point(Math.min(pos, total));
                double dx0 = prev[0] - px;
                double dz0 = prev[1] - pz;
                double dx1 = q[0] - px;
                double dz1 = q[1] - pz;
                if (Math.abs(dx0) < reach || Math.abs(dz0) < reach) {
                    line(
                        g,
                        cx + (dx0 * rxv + dz0 * rzv) * scale,
                        cy - (dx0 * fx0 + dz0 * fz0) * scale,
                        cx + (dx1 * rxv + dz1 * rzv) * scale,
                        cy - (dx1 * fx0 + dz1 * fz0) * scale,
                        rt,
                        -13664019
                    );
                }

                prev = q;
            }
        }

        double sx0 = phase == 1 ? px : rx[rx.length - 1];
        double sz0 = phase == 1 ? pz : rz[rz.length - 1];
        dashed(g, cx, cy, sx0 - px, sz0 - pz, fx - px, fz - pz, rxv, rzv, fx0, fz0, scale, Math.max(1, rt - 1));
        double ex = fx - px;
        double ez = fz - pz;
        int sx = (int)Math.round(cx + (ex * rxv + ez * rzv) * scale);
        int sy = (int)Math.round(cy - (ex * fx0 + ez * fz0) * scale);
        g.fill(sx - 3, sy - 7, sx + 3, sy - 1, -1754827);
        g.fill(sx - 1, sy - 1, sx + 1, sy + 2, -1754827);
        g.disableScissor();
        int a = Math.max(3, Math.round(5.0F * s));

        for (int row = 0; row < a * 2; row++) {
            int half = row / 2;
            g.fill(cx - half - 1, cy - a + row, cx + half + 2, cy - a + row + 1, row < 2 ? -1 : -13664019);
        }

        g.fill(cx - 1, cy - a, cx + 2, cy + a - 1, -1);
    }

    private static void dashed(
        GuiGraphics g, int cx, int cy, double ax, double az, double bx, double bz, double rxv, double rzv, double fx0, double fz0, double scale, int t
    ) {
        double wl = Math.hypot(bx - ax, bz - az);

        for (double k = 0.0; k < wl; k += 4.0) {
            double k2 = Math.min(wl, k + 2.0);
            double x0 = ax + (bx - ax) * k / wl;
            double z0 = az + (bz - az) * k / wl;
            double x1 = ax + (bx - ax) * k2 / wl;
            double z1 = az + (bz - az) * k2 / wl;
            line(
                g,
                cx + (x0 * rxv + z0 * rzv) * scale,
                cy - (x0 * fx0 + z0 * fz0) * scale,
                cx + (x1 * rxv + z1 * rzv) * scale,
                cy - (x1 * fx0 + z1 * fz0) * scale,
                t,
                -8408321
            );
        }
    }

    private static void line(GuiGraphics g, double x0, double y0, double x1, double y1, int t, int color) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        int steps = (int)Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
        if (steps <= 2000) {
            // Квадраты толщиной t с шагом t-1 перекрываются — линия та же, а прямоугольников в 2–3 раза меньше.
            int stride = t >= 3 && MobileConfig.get().fastGpsLines ? t - 1 : 1;
            int last = Math.max(1, steps);
            for (int i = 0; ; i += stride) {
                if (i > last) {
                    i = last;
                }

                double f = steps == 0 ? 0.0 : (double)i / steps;
                int x = (int)Math.round(x0 + dx * f - t / 2.0);
                int y = (int)Math.round(y0 + dy * f - t / 2.0);
                g.fill(x, y, x + t, y + t, color);
                if (i >= last) {
                    break;
                }
            }
        }
    }

    private static void icon(GuiGraphics g, int x, int y, int px) {
        if (arrow == 6) {
            int c = x + 5 * px;
            int cy = y + 5 * px;
            double sx = Math.sin(arrowAngle);
            double sy = -Math.cos(arrowAngle);
            line(g, c - sx * 4.0 * px, cy - sy * 4.0 * px, c + sx * 4.0 * px, cy + sy * 4.0 * px, Math.max(2, px), -1);
            double hx = c + sx * 4.0 * px;
            double hy = cy + sy * 4.0 * px;

            for (int k = -1; k <= 1; k += 2) {
                double ang = arrowAngle + Math.PI + k * 0.6;
                line(g, hx, hy, hx + Math.sin(ang) * 3.0 * px, hy - Math.cos(ang) * 3.0 * px, Math.max(2, px), -1);
            }
        } else {
            String[] art = switch (arrow) {
                case 1, 2, 3, 4 -> ICON_RIGHT;
                case 5 -> ICON_UTURN;
                default -> ICON_STRAIGHT;
                case 7 -> ICON_ARRIVE;
                case 8 -> ICON_ROUND;
            };
            boolean mirror = arrow == 1 || arrow == 3;

            for (int j = 0; j < art.length; j++) {
                for (int i = 0; i < art[j].length(); i++) {
                    char ch = art[j].charAt(mirror ? art[j].length() - 1 - i : i);
                    if (ch != '.') {
                        g.fill(x + i * px, y + j * px, x + (i + 1) * px, y + (j + 1) * px, -1);
                    }
                }
            }
        }
    }

    public static String debug() {
        return !active
            ? "маршрута нет"
            : String.format(
                Locale.ROOT,
                "цель «%s», длина %.0f, пройдено %.0f, пешком %.0f, этап %s, манёвров %d, на дороге %s, «%s / %s», стрелка %d, внизу «%s»",
                targetName,
                total,
                prog,
                walkLen(),
                phase == 0 ? "дорога" : "пешком",
                MANEUVERS.size(),
                !joining,
                lineA,
                lineB,
                arrow,
                bottom
            );
    }

    public static List<float[]> debugManeuvers() {
        return new ArrayList<>(MANEUVERS);
    }

    public static float[] debugPoint(float pos) {
        return point(pos);
    }

    public static float debugTotal() {
        return total;
    }

    public static float debugProg() {
        return prog;
    }

    public static int debugArrow() {
        return arrow;
    }

    public static String debugLineA() {
        return lineA;
    }

    public static String debugLineB() {
        return lineB;
    }

    public static String debugBottom() {
        return bottom;
    }

    public static int debugPhase() {
        return phase;
    }

    public static double[] debugFinal() {
        return new double[]{fx, fz, arriveR};
    }

    public static double[] debugArrowAngle() {
        return new double[]{Math.toDegrees(arrowAngle), Math.toDegrees(heading)};
    }

    public static boolean debugArrived() {
        return arrivedTicks >= 0;
    }

    @Environment(EnvType.CLIENT)
    private record Piece(ClientRoads.Edge e, float from, float to) {
    }

    @Environment(EnvType.CLIENT)
    private record Proj(ClientRoads.Edge e, float pos, double dist, double x, double z) {
    }

    @Environment(EnvType.CLIENT)
    private record Ring(float[] in, float[] out, int exit) {
    }
}

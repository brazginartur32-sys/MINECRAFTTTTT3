package com.mavmavcat.domkredit.metro;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Раскладка кольца метро. Раньше направление и сторона каждой станции выбирались сами по себе, а тоннели
 * проводились кратчайшей дугой, и никто не проверял, что́ они пересекают: тоннель одного перегона проходил
 * сквозь зал чужой станции — рельсы и поезд ехали поперёк платформы.
 *
 * Теперь у каждой станции несколько вариантов (место входа × 4 направления × 2 стороны), у каждого перегона —
 * несколько вариантов дуг, и перебор ищет кольцо без единого пересечения: тоннель с тоннелем, тоннель с залом,
 * тоннель с лестницей выхода. Чистая геометрия без мира — поэтому проверяется отдельно.
 */
final class MetroLayout {
    /** Половина длины зала. */
    static final int HALF = 34;
    /** Ближе этого оси двух тоннелей не сходятся (тоннель со стенами — 13 блоков в ширину). */
    static final double GAP = 17.0;
    /** Ближе этого ось чужого тоннеля не подходит к залу и лестнице. */
    static final double WALL = 9.5;
    private static final int STEP = 6;
    private static final int KEEP = 5;

    /** Вариант станции: вход, направление пути, сторона выхода и получившийся центр зала. */
    static final class Pose {
        int entry;
        int ex;
        int ez;
        int dx;
        int dz;
        int side;
        int px;
        int pz;
        double cost;
    }

    /** Вариант перегона. */
    static final class Leg {
        List<double[]> path;
        double[] x;
        double[] z;
        double x0;
        double z0;
        double x1;
        double z1;
        double cost;
    }

    private final Pose[][] poses;
    private final int n;
    private final Map<Long, Leg[]> cache = new HashMap<>();
    final int[] pick;
    final Leg[] legs;

    MetroLayout(List<Pose[]> poses, int[] start) {
        this.n = poses.size();
        this.poses = poses.toArray(new Pose[0][]);
        this.pick = start.clone();
        this.legs = new Leg[this.n];
    }

    /** Лучшая раскладка. Возвращает число оставшихся конфликтов (0 — кольцо чистое). */
    int solve() {
        for (int i = 0; i < this.n; i++) {
            this.legs[i] = this.first(i, this.pick[i], this.pick[(i + 1) % this.n]);
        }

        for (int sweep = 0; sweep < 14; sweep++) {
            boolean better = false;
            for (int i = 0; i < this.n; i++) {
                better |= this.improve(i);
            }

            if (!better || Thread.currentThread().isInterrupted()) {
                break;
            }
        }

        // остались пересечения — пробуем менять две соседние станции сразу
        for (int round = 0; round < 3 && this.conflicts() > 0; round++) {
            boolean better = false;
            for (int i = 0; i < this.n; i++) {
                if (this.trouble(i) > 0 || this.trouble((i + 1) % this.n) > 0) {
                    better |= this.improvePair(i);
                }
            }

            for (int i = 0; i < this.n; i++) {
                better |= this.improve(i);
            }

            if (!better) {
                break;
            }
        }

        return this.conflicts();
    }

    private boolean improve(int i) {
        int p = Math.floorMod(i - 1, this.n);
        int q = (i + 1) % this.n;
        double best = this.local(i, this.pick[i], this.legs[p], this.legs[i], Double.MAX_VALUE);
        int bp = -1;
        Leg ba = null;
        Leg bb = null;
        for (int c = 0; c < this.poses[i].length; c++) {
            for (Leg a : this.options(p, this.pick[p], c)) {
                for (Leg b : this.options(i, c, this.pick[q])) {
                    double v = this.local(i, c, a, b, best - 1.0);
                    if (v < best - 1.0) {
                        best = v;
                        bp = c;
                        ba = a;
                        bb = b;
                    }
                }
            }
        }

        if (bp < 0) {
            return false;
        }

        this.pick[i] = bp;
        this.legs[p] = ba;
        this.legs[i] = bb;
        return true;
    }

    private boolean improvePair(int i) {
        int j = (i + 1) % this.n;
        int before = this.conflicts();
        int[] keep = this.pick.clone();
        Leg[] keepLegs = this.legs.clone();
        int bestConf = before;
        int[] bestPick = null;
        Leg[] bestLegs = null;
        for (int c = 0; c < this.poses[i].length; c++) {
            this.pick[i] = c;
            int p = Math.floorMod(i - 1, this.n);
            this.legs[p] = this.first(p, this.pick[p], c);
            this.legs[i] = this.first(i, c, keep[j]);
            this.improve(j);
            this.improve(i);
            int now = this.conflicts();
            if (now < bestConf) {
                bestConf = now;
                bestPick = this.pick.clone();
                bestLegs = this.legs.clone();
            }

            System.arraycopy(keep, 0, this.pick, 0, this.n);
            System.arraycopy(keepLegs, 0, this.legs, 0, this.n);
        }

        if (bestPick == null) {
            return false;
        }

        System.arraycopy(bestPick, 0, this.pick, 0, this.n);
        System.arraycopy(bestLegs, 0, this.legs, 0, this.n);
        return true;
    }

    /** Цена всего, что меняется вместе со станцией i; дальше limit не считает. */
    private double local(int i, int c, Leg a, Leg b, double limit) {
        int p = Math.floorMod(i - 1, this.n);
        Pose me = this.poses[i][c];
        double v = a.cost + b.cost + me.cost;
        if (v >= limit) {
            return v;
        }

        v += 4000.0 * cross(a, b);
        for (int k = 0; k < this.n && v < limit; k++) {
            Pose other = this.poses[k][this.pick[k]];
            if (k != i) {
                v += 6000.0 * hits(a, other, k == p) + 6000.0 * hits(b, other, k == (i + 1) % this.n);
                v += 9000.0 * overlap(me, other);
            }

            if (k != i && k != p) {
                Leg l = this.legs[k];
                v += 4000.0 * (cross(a, l) + cross(b, l)) + 6000.0 * hits(l, me, false);
            }
        }

        return v + 6000.0 * (hits(a, me, true) + hits(b, me, true));
    }

    /** Сколько пересечений у станции i и двух её перегонов. */
    int trouble(int i) {
        int p = Math.floorMod(i - 1, this.n);
        Pose me = this.poses[i][this.pick[i]];
        int t = hits(this.legs[p], me, true) + hits(this.legs[i], me, true);
        for (int k = 0; k < this.n; k++) {
            if (k != i) {
                t += overlap(me, this.poses[k][this.pick[k]]);
                if (k != p) {
                    t += hits(this.legs[k], me, false) + cross(this.legs[p], this.legs[k]) + cross(this.legs[i], this.legs[k]);
                }
            }
        }

        return t + cross(this.legs[p], this.legs[i]);
    }

    int conflicts() {
        int t = 0;
        for (int i = 0; i < this.n; i++) {
            for (int k = i + 1; k < this.n; k++) {
                t += cross(this.legs[i], this.legs[k]) + overlap(this.poses[i][this.pick[i]], this.poses[k][this.pick[k]]);
            }

            for (int k = 0; k < this.n; k++) {
                t += hits(this.legs[i], this.poses[k][this.pick[k]], k == i || k == (i + 1) % this.n);
            }
        }

        return t;
    }

    Pose pose(int i) {
        return this.poses[i][this.pick[i]];
    }

    // ===================== перегоны =====================

    private Leg first(int i, int a, int b) {
        return this.options(i, a, b)[0];
    }

    private Leg[] options(int i, int ca, int cb) {
        long key = (long)i << 40 | (long)ca << 20 | cb;
        Leg[] have = this.cache.get(key);
        if (have != null) {
            return have;
        }

        Pose a = this.poses[i][ca];
        Pose b = this.poses[(i + 1) % this.n][cb];
        double ax = a.px + a.dx * HALF;
        double az = a.pz + a.dz * HALF;
        double bx = b.px - b.dx * HALF;
        double bz = b.pz - b.dz * HALF;
        double gap = Math.hypot(bx - ax, bz - az);
        List<Leg> all = new ArrayList<>();
        for (double r : new double[]{Math.max(50.0, Math.min(170.0, gap / 2.4)), 55.0, 80.0, 120.0}) {
            for (List<double[]> path : Dubins.paths(ax, az, Math.atan2(a.dz, a.dx), bx, bz, Math.atan2(b.dz, b.dx), r, 1.0)) {
                all.add(leg(path, r));
            }
        }

        all.sort((l, m) -> Double.compare(l.cost, m.cost));
        List<Leg> keep = new ArrayList<>();
        for (Leg l : all) {
            if (keep.size() >= KEEP) {
                break;
            }

            // свой зал и петля сама через себя — брак сразу
            if (hits(l, a, true) + hits(l, b, true) + self(l) == 0) {
                keep.add(l);
            }
        }

        if (keep.isEmpty()) {
            Leg l = all.get(0);
            l.cost += 20000.0;
            keep.add(l);
        }

        have = keep.toArray(new Leg[0]);
        this.cache.put(key, have);
        return have;
    }

    private static Leg leg(List<double[]> path, double r) {
        Leg l = new Leg();
        l.path = path;
        int m = (path.size() - 1) / STEP + 2;
        l.x = new double[m];
        l.z = new double[m];
        l.x0 = l.z0 = Double.MAX_VALUE;
        l.x1 = l.z1 = -Double.MAX_VALUE;
        double turn = 0.0;
        for (int k = 0; k < m; k++) {
            double[] p = path.get(Math.min(path.size() - 1, k * STEP));
            l.x[k] = p[0];
            l.z[k] = p[1];
            l.x0 = Math.min(l.x0, p[0]);
            l.x1 = Math.max(l.x1, p[0]);
            l.z0 = Math.min(l.z0, p[1]);
            l.z1 = Math.max(l.z1, p[1]);
            if (k >= 2) {
                double ux = l.x[k - 1] - l.x[k - 2];
                double uz = l.z[k - 1] - l.z[k - 2];
                double vx = p[0] - l.x[k - 1];
                double vz = p[1] - l.z[k - 1];
                turn += Math.abs(Math.atan2(ux * vz - uz * vx, ux * vx + uz * vz));
            }
        }

        // короче и прямее — лучше; крутая дуга — медленный поезд
        l.cost = path.size() + 45.0 * turn + Math.max(0.0, 90.0 - r) * 1.5;
        return l;
    }

    // ===================== пересечения =====================

    /** Перегон с перегоном: сколько точек первого ближе GAP ко второму. */
    static int cross(Leg a, Leg b) {
        if (a.x0 - GAP > b.x1 || b.x0 - GAP > a.x1 || a.z0 - GAP > b.z1 || b.z0 - GAP > a.z1) {
            return 0;
        }

        int hit = 0;
        for (int i = 0; i < a.x.length; i++) {
            double x = a.x[i];
            double z = a.z[i];
            if (x < b.x0 - GAP || x > b.x1 + GAP || z < b.z0 - GAP || z > b.z1 + GAP) {
                continue;
            }

            for (int k = 0; k < b.x.length; k++) {
                double dx = b.x[k] - x;
                double dz = b.z[k] - z;
                if (dx * dx + dz * dz < GAP * GAP) {
                    hit++;
                    break;
                }
            }
        }

        return hit;
    }

    /** Петля, которая возвращается к самой себе. */
    static int self(Leg l) {
        int hit = 0;
        for (int i = 0; i < l.x.length; i++) {
            for (int k = i + 10; k < l.x.length; k++) {
                if (Math.hypot(l.x[i] - l.x[k], l.z[i] - l.z[k]) < GAP) {
                    hit++;
                    break;
                }
            }
        }

        return hit;
    }

    /** Перегон с залом и лестницей станции. own — перегон начинается или кончается на этой станции. */
    static int hits(Leg l, Pose s, boolean own) {
        double reach = HALF + 80.0;
        if (l.x0 - reach > s.px || l.x1 + reach < s.px || l.z0 - reach > s.pz || l.z1 + reach < s.pz) {
            return 0;
        }

        double off = Math.abs((s.ex - s.px) * -s.dz + (s.ez - s.pz) * s.dx);
        int hit = 0;
        for (int k = 0; k < l.x.length; k++) {
            double u = (l.x[k] - s.px) * s.dx + (l.z[k] - s.pz) * s.dz;
            double v = ((l.x[k] - s.px) * -s.dz + (l.z[k] - s.pz) * s.dx) * s.side;
            // у своей станции тоннель начинается от торца зала — там он и должен быть
            boolean hall = Math.abs(u) < HALF + (own ? -2.0 : WALL) && Math.abs(v) < 10.0 + WALL;
            boolean stairs = Math.abs(u) < 4.0 + WALL && v > 0.0 && v < off + 10.0 + WALL;
            if (hall || stairs) {
                hit++;
            }
        }

        return hit;
    }

    /** Залы двух станций (с лестницами) не накладываются. */
    static int overlap(Pose a, Pose b) {
        double[] p = box(a);
        double[] q = box(b);
        return p[0] < q[2] + 4.0 && q[0] < p[2] + 4.0 && p[1] < q[3] + 4.0 && q[1] < p[3] + 4.0 ? 1 : 0;
    }

    private static double[] box(Pose s) {
        double off = Math.abs((s.ex - s.px) * -s.dz + (s.ez - s.pz) * s.dx);
        double[] out = new double[]{Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (double u : new double[]{-HALF, HALF}) {
            for (double v : new double[]{-11.0, off + 12.0}) {
                double x = s.px + s.dx * u - s.dz * v * s.side;
                double z = s.pz + s.dz * u + s.dx * v * s.side;
                out[0] = Math.min(out[0], x);
                out[1] = Math.min(out[1], z);
                out[2] = Math.max(out[2], x);
                out[3] = Math.max(out[3], z);
            }
        }

        return out;
    }

    // ===================== проверка готовой линии =====================

    /** Пересечения готовой линии: тоннель с тоннелем и тоннель с чужим залом (аудит и автотесты). */
    static List<String> problems(MetroLine m) {
        List<String> out = new ArrayList<>();
        int[] owner = new int[m.n];
        Arrays.fill(owner, -1);
        for (int s = 0; s < m.stations.length; s++) {
            for (int k = -HALF; k <= HALF; k++) {
                owner[Math.floorMod(m.stations[s].at + k, m.n)] = s;
            }
        }

        for (int i = 0; i < m.n; i += 4) {
            for (int k = i + 60; k < m.n; k += 4) {
                if (m.n - k + i < 60) {
                    break;
                }

                double d = Math.hypot(m.cx[i] - m.cx[k], m.cz[i] - m.cz[k]);
                if (d < 13.0 && Math.abs(m.cy[i] - m.cy[k]) < 12.0) {
                    out.add(String.format(java.util.Locale.ROOT, "тоннели сошлись до %.0f бл у %.0f,%.0f%s", d, m.cx[i], m.cz[i], owner[i] >= 0 ? " в зале «" + m.stations[owner[i]].name + "»" : ""));
                }
            }
        }

        for (MetroLine.Station st : m.stations) {
            for (int k = 0; k < m.n; k += 3) {
                int dk = Math.min(Math.floorMod(k - st.at, m.n), Math.floorMod(st.at - k, m.n));
                double u = st.u(m.cx[k], m.cz[k]);
                double v = st.v(m.cx[k], m.cz[k]);
                if (dk > HALF + 3 && Math.abs(u) < HALF && Math.abs(v) < 16.0) {
                    out.add(String.format(java.util.Locale.ROOT, "тоннель в зале «%s» у %.0f,%.0f", st.name, m.cx[k], m.cz[k]));
                }
            }
        }

        return out;
    }
}

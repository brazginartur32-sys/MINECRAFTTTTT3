package com.mavmavcat.domkredit.rail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Карта улиц Штайнбурга для пешеходов: перекрёстки и участки между ними. По ней ходят жители и ведёт навигатор —
 * по улицам, а не напрямик сквозь дома.
 */
final class CityWays {
    /** Прямая, по которой ходят: улица или проход на площади; lane — насколько правее середины идёт пешеход. */
    private record Line(boolean across, double c, double from, double to, double lane) {
    }

    private record Link(int to, double length, int line) {
    }

    /** Где входят на улицу: линия и место на ней (line < 0 — узел node). */
    record Anchor(int line, double q, int node) {
    }

    /** Ломаная с длиной. */
    static final class Path {
        final double[] a;
        final double[] w;
        final double[] cum;

        Path(List<double[]> pts) {
            List<double[]> p = new ArrayList<>();
            for (double[] q : pts) {
                if (p.isEmpty() || Math.hypot(p.get(p.size() - 1)[0] - q[0], p.get(p.size() - 1)[1] - q[1]) > 0.05) {
                    p.add(q);
                }
            }

            int n = p.size();
            this.a = new double[n];
            this.w = new double[n];
            this.cum = new double[n];
            for (int i = 0; i < n; i++) {
                this.a[i] = p.get(i)[0];
                this.w[i] = p.get(i)[1];
                this.cum[i] = i == 0 ? 0.0 : this.cum[i - 1] + Math.hypot(this.a[i] - this.a[i - 1], this.w[i] - this.w[i - 1]);
            }
        }

        double length() {
            return this.cum.length == 0 ? 0.0 : this.cum[this.cum.length - 1];
        }

        double[] at(double s) {
            int n = this.cum.length;
            if (s <= 0.0 || n == 1) {
                return new double[]{this.a[0], this.w[0]};
            }

            if (s >= this.length()) {
                return new double[]{this.a[n - 1], this.w[n - 1]};
            }

            int i = Arrays.binarySearch(this.cum, s);
            i = i >= 0 ? i : -i - 2;
            i = Math.max(0, Math.min(n - 2, i));
            double f = (s - this.cum[i]) / (this.cum[i + 1] - this.cum[i]);
            return new double[]{this.a[i] + (this.a[i + 1] - this.a[i]) * f, this.w[i] + (this.w[i + 1] - this.w[i]) * f};
        }

        /** Ближайшая к точке длина по ломаной в пределах [s0, s1]. */
        double project(double pa, double pw, double s0, double s1) {
            double best = Double.MAX_VALUE;
            double at = s0;
            for (int i = 0; i + 1 < this.cum.length; i++) {
                if (this.cum[i + 1] < s0 || this.cum[i] > s1) {
                    continue;
                }

                double da = this.a[i + 1] - this.a[i];
                double dw = this.w[i + 1] - this.w[i];
                double l2 = da * da + dw * dw;
                double f = Math.max(0.0, Math.min(1.0, ((pa - this.a[i]) * da + (pw - this.w[i]) * dw) / l2));
                double s = Math.max(s0, Math.min(s1, this.cum[i] + f * Math.sqrt(l2)));
                double[] q = this.at(s);
                double d = Math.hypot(q[0] - pa, q[1] - pw);
                if (d < best - 1.0E-9) {
                    best = d;
                    at = s;
                }
            }

            return at;
        }
    }

    /** Свободные проходы (площадь у вокзала, рынок, мост, тот берег): точки и связи между ними. */
    static final int HALL = 0;
    static final int SQUARE = 4;
    static final int MARKET = 5;
    private static final double[][] FREE = new double[][]{
        {0.5, 46.0}, {-8.3, 51.0}, {9.3, 51.0}, {-8.3, 70.5}, {9.3, 70.5},
        {0.5, 158.0}, {-3.9, 163.5}, {6.0, 164.0}, {-5.5, 176.0}, {6.5, 176.0}, {0.5, 183.5},
        {0.5, 270.0}, {0.5, 299.0}, {0.5, 304.0}, {-60.0, 304.5}, {60.0, 304.5}, {-112.0, 304.5}, {112.0, 304.5}, {0.5, 38.0}
    };
    private static final int[][] FREE_LINKS = new int[][]{
        {0, 1}, {0, 2}, {1, 3}, {2, 4}, {5, 6}, {5, 7}, {6, 8}, {7, 9}, {8, 10}, {9, 10}, {11, 12}, {12, 13}, {13, 14}, {13, 15}, {14, 16}, {15, 17}, {0, 18}
    };
    /** Проход → улица, на которую он выходит (индекс в STREETS), и место на ней. */
    private static final double[][] FREE_TO_STREET = new double[][]{{3, 11, 0.5}, {4, 11, 0.5}, {5, 14, 0.5}, {10, 15, 0.5}, {11, 17, 0.5}};

    private static CityWays ways;
    private final List<Line> lines = new ArrayList<>();
    private final List<double[]> nodes = new ArrayList<>();
    private final List<List<Link>> links = new ArrayList<>();
    /** На каждой линии — узлы по порядку: {место, номер узла}. */
    private final List<List<double[]>> onLine = new ArrayList<>();

    static synchronized CityWays get() {
        if (ways == null) {
            ways = new CityWays();
        }

        return ways;
    }

    private CityWays() {
        for (CityPlan.Street s : CityPlan.STREETS) {
            this.lines.add(new Line(s.across(), s.c() + 0.5, s.from(), s.to(), s.half() >= CityPlan.AVENUE_HALF ? 3.5 : 1.4));
        }

        // проходы вдоль домов по краям рынка
        this.lines.add(new Line(false, -21.5, 153.0, 188.0, 0.0));
        this.lines.add(new Line(false, 21.5, 153.0, 188.0, 0.0));
        for (int i = 0; i < this.lines.size(); i++) {
            this.onLine.add(new ArrayList<>());
        }

        for (double[] f : FREE) {
            this.node(f[0], f[1]);
        }

        for (int i = 0; i < this.lines.size(); i++) {
            Line x = this.lines.get(i);
            if (!x.across) {
                continue;
            }

            for (int j = 0; j < this.lines.size(); j++) {
                Line y = this.lines.get(j);
                if (!y.across && x.c >= y.from - 8.0 && x.c <= y.to + 8.0 && y.c >= x.from - 4.0 && y.c <= x.to + 4.0) {
                    int n = this.node(y.c, x.c);
                    this.onLine.get(i).add(new double[]{y.c, n});
                    this.onLine.get(j).add(new double[]{x.c, n});
                }
            }
        }

        for (double[] f : FREE_TO_STREET) {
            int line = (int)f[1];
            Line l = this.lines.get(line);
            int n = -1;
            for (double[] q : this.onLine.get(line)) {
                if (Math.abs(q[0] - f[2]) < 1.0) {
                    n = (int)q[1];
                }
            }

            if (n < 0) {
                n = this.node(l.across ? f[2] : l.c, l.across ? l.c : f[2]);
                this.onLine.get(line).add(new double[]{f[2], n});
            }

            this.link((int)f[0], n, -1);
        }

        for (int i = 0; i < this.lines.size(); i++) {
            List<double[]> on = this.onLine.get(i);
            on.sort((u, v) -> Double.compare(u[0], v[0]));
            for (int k = 0; k + 1 < on.size(); k++) {
                this.link((int)on.get(k)[1], (int)on.get(k + 1)[1], i);
            }
        }

        for (int[] f : FREE_LINKS) {
            this.link(f[0], f[1], -1);
        }
    }

    private int node(double a, double w) {
        this.nodes.add(new double[]{a, w});
        this.links.add(new ArrayList<>());
        return this.nodes.size() - 1;
    }

    private void link(int a, int b, int line) {
        double[] p = this.nodes.get(a);
        double[] q = this.nodes.get(b);
        double l = Math.hypot(p[0] - q[0], p[1] - q[1]);
        this.links.get(a).add(new Link(b, l, line));
        this.links.get(b).add(new Link(a, l, line));
    }

    int size() {
        return this.nodes.size();
    }

    double[] nodeAt(int i) {
        return this.nodes.get(i);
    }

    static Anchor node(int i) {
        return new Anchor(-1, 0.0, i);
    }

    /** Двор между домами открыт с торцов: выход — там, где он упирается в улицу. Возвращает {a, w, линия}. */
    double[] yardGate(CityPlan.Parcel p) {
        double t = p.depth() / 2;
        double[] best = null;
        double bd = Double.MAX_VALUE;
        for (double u : new double[]{-1.0, p.width()}) {
            double[] q = p.aw(u, t);
            for (int i = 0; i < CityPlan.STREETS.length; i++) {
                Line l = this.lines.get(i);
                double d = Math.abs(l.c - q[0]);
                if (!l.across && q[1] > l.from && q[1] < l.to && d < bd) {
                    bd = d;
                    best = new double[]{q[0], q[1], i};
                }
            }
        }

        return best;
    }

    /** Вход на улицу у двери (или у калитки парка). */
    Anchor anchor(CityPlan.Parcel p) {
        double[] d = p.aw(p.width() / 2, -1);
        int s = CityPlan.street(p);
        if (s >= 0) {
            return new Anchor(s, CityPlan.STREETS[s].across() ? d[0] : d[1], -1);
        }

        return this.nearest(d[0], d[1]);
    }

    /** Проверка: можно ли пройти по прямой. */
    interface Clear {
        boolean ok(double a0, double w0, double a1, double w1);
    }

    /** Ближайшее место улиц, от которого до точки можно пройти по прямой, ничего не задев. */
    Anchor nearest(double a, double w, Clear clear) {
        double best = Double.MAX_VALUE;
        Anchor out = null;
        for (int i = 0; i < this.lines.size(); i++) {
            Line l = this.lines.get(i);
            if (this.onLine.get(i).size() < 2) {
                continue;
            }

            for (double off = -12.0; off <= 12.0; off += 1.0) {
                double q = Math.max(l.from, Math.min(l.to, (l.across ? a : w) + off));
                double qa = l.across ? q : l.c;
                double qw = l.across ? l.c : q;
                double d = Math.hypot(a - qa, w - qw) + Math.abs(off) * 0.01;
                if (d < best && d < 40.0 && clear.ok(qa, qw, a, w)) {
                    best = d;
                    out = new Anchor(i, q, -1);
                }
            }
        }

        for (int i = 0; i < FREE.length; i++) {
            double d = Math.hypot(a - FREE[i][0], w - FREE[i][1]);
            if (d < best && clear.ok(FREE[i][0], FREE[i][1], a, w)) {
                best = d;
                out = node(i);
            }
        }

        return out == null ? this.nearest(a, w) : out;
    }

    /** Ближайшее место улиц к точке. */
    Anchor nearest(double a, double w) {
        double best = Double.MAX_VALUE;
        Anchor out = node(0);
        for (int i = 0; i < this.lines.size(); i++) {
            Line l = this.lines.get(i);
            List<double[]> on = this.onLine.get(i);
            if (on.size() < 2) {
                continue;
            }

            double q = Math.max(l.from, Math.min(l.to, l.across ? a : w));
            double d = l.across ? Math.hypot(a - q, w - l.c) : Math.hypot(a - l.c, w - q);
            if (d < best) {
                best = d;
                out = new Anchor(i, q, -1);
            }
        }

        for (int i = 0; i < FREE.length; i++) {
            double d = Math.hypot(a - FREE[i][0], w - FREE[i][1]);
            if (d < best) {
                best = d;
                out = node(i);
            }
        }

        return out;
    }

    private double[] point(Anchor x) {
        if (x.node >= 0) {
            return this.nodes.get(x.node);
        }

        Line l = this.lines.get(x.line);
        return l.across ? new double[]{x.q, l.c} : new double[]{l.c, x.q};
    }

    /** Соседние узлы входа: {узел, расстояние}. */
    private List<double[]> around(Anchor x) {
        List<double[]> out = new ArrayList<>();
        if (x.node >= 0) {
            out.add(new double[]{x.node, 0.0});
            return out;
        }

        double[] lo = null;
        double[] hi = null;
        for (double[] q : this.onLine.get(x.line)) {
            if (q[0] <= x.q) {
                lo = q;
            } else if (hi == null) {
                hi = q;
            }
        }

        if (lo != null) {
            out.add(new double[]{lo[1], x.q - lo[0]});
        }

        if (hi != null) {
            out.add(new double[]{hi[1], hi[0] - x.q});
        }

        return out;
    }

    /** Путь от точки from (вход fa) до точки to (вход ta) по улицам, правой стороной. */
    Path route(double[] from, Anchor fa, double[] to, Anchor ta) {
        if (Math.hypot(from[0] - to[0], from[1] - to[1]) < 0.1) {
            // то же здание: на улицу выходить незачем
            return new Path(List.of(from));
        }

        // точки оси пути и линии отрезков между ними
        List<double[]> pts = new ArrayList<>();
        List<Integer> seg = new ArrayList<>();
        pts.add(from);
        pts.add(this.point(fa));
        seg.add(-1);
        boolean direct = false;
        if (fa.line >= 0 && fa.line == ta.line) {
            double q0 = Math.min(fa.q, ta.q);
            double q1 = Math.max(fa.q, ta.q);
            direct = true;
            for (double[] q : this.onLine.get(fa.line)) {
                direct &= q[0] <= q0 || q[0] >= q1;
            }
        }

        if (direct) {
            pts.add(this.point(ta));
            seg.add(fa.line);
        } else if (!(fa.node >= 0 && fa.node == ta.node)) {
            int n = this.nodes.size();
            double[] dist = new double[n];
            int[] prev = new int[n];
            int[] via = new int[n];
            boolean[] done = new boolean[n];
            Arrays.fill(dist, Double.MAX_VALUE);
            Arrays.fill(prev, -1);
            for (double[] q : this.around(fa)) {
                dist[(int)q[0]] = q[1];
            }

            for (int it = 0; it < n; it++) {
                int u = -1;
                for (int i = 0; i < n; i++) {
                    if (!done[i] && dist[i] < Double.MAX_VALUE && (u < 0 || dist[i] < dist[u])) {
                        u = i;
                    }
                }

                if (u < 0) {
                    break;
                }

                done[u] = true;
                for (Link l : this.links.get(u)) {
                    double d = dist[u] + l.length;
                    if (d < dist[l.to]) {
                        dist[l.to] = d;
                        prev[l.to] = u;
                        via[l.to] = l.line;
                    }
                }
            }

            int end = -1;
            double best = Double.MAX_VALUE;
            for (double[] q : this.around(ta)) {
                double d = dist[(int)q[0]] + q[1];
                if (dist[(int)q[0]] < Double.MAX_VALUE && d < best) {
                    best = d;
                    end = (int)q[0];
                }
            }

            if (end >= 0) {
                List<Integer> chain = new ArrayList<>();
                for (int u = end; u >= 0; u = prev[u]) {
                    chain.add(0, u);
                }

                for (int i = 0; i < chain.size(); i++) {
                    pts.add(this.nodes.get(chain.get(i)));
                    seg.add(i == 0 ? fa.line : via[chain.get(i)]);
                }

                pts.add(this.point(ta));
                seg.add(ta.line);
            } else {
                pts.add(this.point(ta));
                seg.add(-1);
            }
        }

        pts.add(to);
        seg.add(-1);
        return new Path(this.lanes(pts, seg));
    }

    /** Сдвигает ось пути на полосу: каждый отрезок улицы — на lane вправо по ходу, на углах — пересечение полос. */
    private List<double[]> lanes(List<double[]> pts, List<Integer> seg) {
        List<double[]> p = new ArrayList<>();
        List<Integer> s = new ArrayList<>();
        for (int i = 0; i < pts.size(); i++) {
            double[] q = pts.get(i);
            if (!p.isEmpty() && Math.hypot(p.get(p.size() - 1)[0] - q[0], p.get(p.size() - 1)[1] - q[1]) < 0.05) {
                continue;
            }

            if (!p.isEmpty()) {
                s.add(seg.get(i - 1));
            }

            p.add(q);
        }

        int n = p.size();
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double oa = 0.0;
            double ow = 0.0;
            if (i > 0 && i < n - 1) {
                double[] in = this.offset(p.get(i - 1), p.get(i), s.get(i - 1));
                double[] ex = this.offset(p.get(i), p.get(i + 1), s.get(i));
                oa = in[0];
                ow = in[1];
                // параллельные отрезки не складываем
                double dot = in[0] * ex[0] + in[1] * ex[1];
                if (Math.abs(dot) < 1.0E-6) {
                    oa += ex[0];
                    ow += ex[1];
                }
            }

            out.add(new double[]{p.get(i)[0] + oa, p.get(i)[1] + ow});
        }

        return out;
    }

    private double[] offset(double[] p, double[] q, int line) {
        double lane = line < 0 ? 0.0 : this.lines.get(line).lane;
        double da = q[0] - p[0];
        double dw = q[1] - p[1];
        double l = Math.hypot(da, dw);
        return l < 1.0E-6 || lane == 0.0 ? new double[]{0.0, 0.0} : new double[]{-dw / l * lane, da / l * lane};
    }
}

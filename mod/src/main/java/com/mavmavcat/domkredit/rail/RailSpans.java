package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.road.RoadTerrain;
import java.util.ArrayList;
import java.util.List;

/**
 * Виадуки электрички. Там, где путь идёт высоко над землёй или над морем, раньше насыпалась гора земли — до восьмидесяти
 * блоков в высоту и на сотни блоков в длину. Теперь земля, вода и лес остаются как есть, а путь и трасса рядом идут по мосту на
 * опорах. Дороги, которым хватает высоты, проходят под ним.
 *
 * <p>Места виадуков считаются один раз, до начала стройки, и хранятся в мире: чанки строятся в разное время и должны видеть одно
 * и то же. В мирах, где путь уже построен, виадуков нет — там остаются насыпи.
 */
public final class RailSpans {
    /** Насыпь выше этого — уже мост; его концы — там, где насыпь становится ниже LOW. */
    private static final int HIGH = 12;
    private static final int LOW = 8;
    /** Короче этого мост не нужен. */
    private static final int MIN = 40;
    private static final double PIERS = 22.0;
    /** Подряд: начало и конец каждого виадука (по длине пути). */
    private static volatile int[] spans = new int[0];
    /** Подряд: начало и конец мест, где под виадуком идёт дорога и опор быть не должно. */
    private static volatile int[] passes = new int[0];
    private static volatile boolean dry;

    private RailSpans() {
    }

    static void set(int[] s, int[] p, boolean noRiver) {
        spans = s;
        passes = p;
        dry = noRiver;
    }

    /** Реки под большим мостом нет: земля там намного ниже пути, и вода стояла бы стеной над долиной. */
    static boolean dry() {
        return dry;
    }

    /** Встанет ли река на уровень земли: смотрим всю её длину по обе стороны от моста. */
    static boolean tooHigh(RailRoute r, RoadTerrain t) {
        double[] c = r.at(r.river);
        double[] f = r.dir(r.river);
        int level = (int)Math.floor(c[1]) - 6;
        List<int[]> at = new ArrayList<>();
        for (int u = -300; u <= 300; u += 20) {
            for (double w = -r.riverWidth / 2.0 - 10.0; w <= r.riverWidth / 2.0 + 10.0; w += 20.0) {
                at.add(new int[]{(int)Math.floor(c[0] + f[0] * w - f[1] * u), (int)Math.floor(c[2] + f[1] * w + f[0] * u)});
            }
        }

        t.prefetch(at.stream().mapToInt(p -> p[0]).toArray(), at.stream().mapToInt(p -> p[1]).toArray(), at.size());
        int low = 0;
        for (int[] p : at) {
            if (t.surface(p[0], p[1]) < level - 3) {
                low++;
            }
        }

        return low * 8 > at.size();
    }

    static int[] spans() {
        return spans;
    }

    static int[] passes() {
        return passes;
    }

    static void passes(int[] p) {
        passes = p;
    }

    /** Сколько блоков пути до ближайшего конца виадука; −1 — здесь не виадук. */
    static int into(double s) {
        int[] a = spans;
        for (int i = 0; i < a.length; i += 2) {
            if (s >= a[i] && s <= a[i + 1]) {
                return (int)Math.min(s - a[i], a[i + 1] - s);
            }
        }

        return -1;
    }

    /** Рядом с виадуком: на нём или не дальше margin от его конца. */
    static boolean near(double s, double margin) {
        int[] a = spans;
        for (int i = 0; i < a.length; i += 2) {
            if (s >= a[i] - margin && s <= a[i + 1] + margin) {
                return true;
            }
        }

        return false;
    }

    /** Под этим местом виадука проходит дорога. */
    static boolean pass(double s, double margin) {
        int[] a = passes;
        for (int i = 0; i < a.length; i += 2) {
            if (s >= a[i] - margin && s <= a[i + 1] + margin) {
                return true;
            }
        }

        return false;
    }

    /** Расстояние вдоль пути до ближайшей опоры виадука. */
    static double fromPier(double s) {
        int[] a = spans;
        double best = 99.0;
        for (int i = 0; i < a.length; i += 2) {
            if (s >= a[i] && s <= a[i + 1]) {
                int k = (int)Math.floor((s - a[i]) / PIERS);
                for (int q = k - 1; q <= k + 1; q++) {
                    double at = a[i] + PIERS / 2.0 + q * PIERS;
                    if (q >= 0 && at <= a[i + 1] && !pass(at, 9.0)) {
                        best = Math.min(best, Math.abs(s - at));
                    }
                }
            }
        }

        return best;
    }

    /** Где нужны виадуки: насыпь высокая и рядом нет станций, реки, тоннеля и города. */
    static int[] find(RailRoute r, RoadTerrain t, boolean noRiver) {
        int n = r.n;
        int[] x = new int[n];
        int[] z = new int[n];
        for (int k = 0; k < n; k++) {
            x[k] = (int)Math.floor(r.x[k]);
            z[k] = (int)Math.floor(r.z[k]);
        }

        t.prefetch(x, z, n);
        int[] fill = new int[n];
        for (int k = 0; k < n; k++) {
            fill[k] = allowed(r, k, noRiver) ? (int)Math.floor(r.y[k]) - 1 - (t.surface(x[k], z[k]) - t.depth(x[k], z[k])) : 0;
        }

        List<Integer> out = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            if (fill[k] >= HIGH) {
                int a = k;
                int b = k;
                while (a > 0 && fill[a - 1] >= LOW) {
                    a--;
                }

                // короткий бугор посреди низины мост не прерывает
                int last = b;
                while (b + 1 < n && allowed(r, b + 1, noRiver) && b + 1 - last <= 24) {
                    b++;
                    if (fill[b] >= LOW) {
                        last = b;
                    }
                }

                b = last;
                int size = out.size();
                if (size > 0 && a <= out.get(size - 1) + 1) {
                    out.set(size - 1, Math.max(b, out.get(size - 1)));
                } else if (b - a >= MIN) {
                    out.add(a);
                    out.add(b);
                }

                k = b;
            }
        }

        return array(out);
    }

    private static boolean allowed(RailRoute r, int k, boolean noRiver) {
        if (!noRiver && Math.abs(k - r.river) < r.riverWidth / 2.0 + 16.0
            || k > r.tunnelFrom - 165 && k < r.tunnelTo + 165) {
            return false;
        }

        for (RailRoute.Stop st : r.stops) {
            if (Math.abs(k - st.s()) < (st.kind() == 1 ? 48.0 : 75.0)) {
                return false;
            }
        }

        return k > 10 && k < r.stops[r.stops.length - 1].s() - 160.0;
    }

    /** На этом отрезке виадука не будет: остаётся насыпь (здесь обычный переезд). */
    static void exclude(double from, double to) {
        List<Integer> out = new ArrayList<>();
        int[] a = spans;
        for (int i = 0; i < a.length; i += 2) {
            int[][] parts = to < a[i] || from > a[i + 1]
                ? new int[][]{{a[i], a[i + 1]}}
                : new int[][]{{a[i], (int)Math.floor(from)}, {(int)Math.ceil(to), a[i + 1]}};
            for (int[] p : parts) {
                if (p[1] - p[0] >= MIN) {
                    out.add(p[0]);
                    out.add(p[1]);
                }
            }
        }

        spans = array(out);
    }

    static int[] array(List<Integer> l) {
        return l.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Для аудита: где смотреть — начало и середина трёх самых длинных виадуков и все проходы под ними (от, до). */
    public static List<double[]> debugPlaces() {
        List<double[]> out = new ArrayList<>();
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i < spans.length; i += 2) {
            l.add(new int[]{spans[i], spans[i + 1]});
        }

        l.sort((a, b) -> Integer.compare(b[1] - b[0], a[1] - a[0]));
        for (int[] a : l.subList(0, Math.min(3, l.size()))) {
            out.add(new double[]{a[0] - 30.0, a[0] + 60.0});
            out.add(new double[]{(a[0] + a[1]) / 2.0 - 20.0, (a[0] + a[1]) / 2.0 + 20.0});
        }

        for (int i = 0; i < passes.length; i += 2) {
            out.add(new double[]{passes[i] - 40.0, passes[i + 1] + 40.0});
        }

        return out;
    }

    public static double debugPier(double s) {
        return fromPier(s);
    }

    public static int debugInto(double s) {
        return into(s);
    }

    public static boolean debugOn(double s) {
        return into(s) >= 0;
    }

    /** Для отчёта: сколько виадуков, их общая длина и сколько дорог проходит под ними. */
    public static String describe() {
        int sum = 0;
        for (int i = 0; i < spans.length; i += 2) {
            sum += spans[i + 1] - spans[i];
        }

        return (dry ? "реки нет, " : "") + "виадуков " + spans.length / 2 + " (" + sum + " бл), дорог под ними " + passes.length / 2;
    }
}

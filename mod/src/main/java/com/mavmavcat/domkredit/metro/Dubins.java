package com.mavmavcat.domkredit.metro;

import java.util.ArrayList;
import java.util.List;

final class Dubins {
    private static final int LSL = 0;
    private static final int LSR = 1;
    private static final int RSL = 2;
    private static final int RSR = 3;
    private static final int RLR = 4;
    private static final int LRL = 5;
    private static final char[][] KIND = new char[][]{{'L', 'S', 'L'}, {'L', 'S', 'R'}, {'R', 'S', 'L'}, {'R', 'S', 'R'}, {'R', 'L', 'R'}, {'L', 'R', 'L'}};

    private Dubins() {
    }

    private static double mod2pi(double a) {
        double t = a % (Math.PI * 2);
        return t < 0.0 ? t + (Math.PI * 2) : t;
    }

    static List<double[]> path(double x0, double z0, double th0, double x1, double z1, double th1, double r, double step) {
        List<double[]> best = null;
        for (List<double[]> p : paths(x0, z0, th0, x1, z1, th1, r, step)) {
            if (best == null || p.size() < best.size()) {
                best = p;
            }
        }

        return best;
    }

    /** Все варианты дуг (до шести) — точками через step. Вариант, который не приходит в цель, отбрасывается. */
    static List<List<double[]>> paths(double x0, double z0, double th0, double x1, double z1, double th1, double r, double step) {
        double dx = x1 - x0;
        double dz = z1 - z0;
        double d = Math.hypot(dx, dz) / r;
        double theta = d > 0.0 ? mod2pi(Math.atan2(dz, dx)) : 0.0;
        double alpha = mod2pi(th0 - theta);
        double beta = mod2pi(th1 - theta);
        double sa = Math.sin(alpha);
        double sb = Math.sin(beta);
        double ca = Math.cos(alpha);
        double cb = Math.cos(beta);
        double cab = Math.cos(alpha - beta);
        List<List<double[]>> all = new ArrayList<>();

        for (int k = 0; k < 6; k++) {
            double[] p = word(k, d, alpha, beta, sa, sb, ca, cb, cab);
            if (p != null) {
                List<double[]> line = trace(KIND[k], p, x0, z0, th0, x1, z1, r, step);
                if (line != null) {
                    all.add(line);
                }
            }
        }

        return all;
    }

    private static List<double[]> trace(char[] kind, double[] bp, double x0, double z0, double th0, double x1, double z1, double r, double step) {
        List<double[]> out = new ArrayList<>();
        double x = x0;
        double z = z0;
        double th = th0;
        out.add(new double[]{x, z});
        double carry = 0.0;

        for (int seg = 0; seg < 3; seg++) {
            char c = kind[seg];
            double len = bp[seg] * r;
            double pos = step - carry;
            double sx = x;
            double sz = z;
            double sth = th;

            while (pos <= len + 1.0E-9) {
                double[] q = advance(sx, sz, sth, c, pos, r);
                out.add(new double[]{q[0], q[1]});
                pos += step;
            }

            carry = len - (pos - step);
            double[] e = advance(sx, sz, sth, c, len, r);
            x = e[0];
            z = e[1];
            th = e[2];
        }

        if (Math.hypot(x - x1, z - z1) > 0.75) {
            return null;
        }

        double[] last = out.get(out.size() - 1);
        if (Math.hypot(last[0] - x1, last[1] - z1) > step * 0.3) {
            out.add(new double[]{x1, z1});
        } else {
            out.set(out.size() - 1, new double[]{x1, z1});
        }

        return out;
    }

    private static double[] advance(double x, double z, double th, char c, double len, double r) {
        if (c == 'S') {
            return new double[]{x + Math.cos(th) * len, z + Math.sin(th) * len, th};
        } else {
            double phi = len / r;
            if (c == 'L') {
                double cx = x - r * Math.sin(th);
                double cz = z + r * Math.cos(th);
                double t = th + phi;
                return new double[]{cx + r * Math.sin(t), cz - r * Math.cos(t), t};
            } else {
                double cx = x + r * Math.sin(th);
                double cz = z - r * Math.cos(th);
                double t = th - phi;
                return new double[]{cx - r * Math.sin(t), cz + r * Math.cos(t), t};
            }
        }
    }

    private static double[] word(int k, double d, double alpha, double beta, double sa, double sb, double ca, double cb, double cab) {
        switch (k) {
            case 0: {
                double tmp0 = d + sa - sb;
                double psq = 2.0 + d * d - 2.0 * cab + 2.0 * d * (sa - sb);
                if (psq < 0.0) {
                    return null;
                }

                double tmp1 = Math.atan2(cb - ca, tmp0);
                return new double[]{mod2pi(tmp1 - alpha), Math.sqrt(psq), mod2pi(beta - tmp1)};
            }
            case 1: {
                double psq = -2.0 + d * d + 2.0 * cab + 2.0 * d * (sa + sb);
                if (psq < 0.0) {
                    return null;
                }

                double p = Math.sqrt(psq);
                double tmp0 = Math.atan2(-ca - cb, d + sa + sb) - Math.atan2(-2.0, p);
                return new double[]{mod2pi(tmp0 - alpha), p, mod2pi(tmp0 - mod2pi(beta))};
            }
            case 2: {
                double psq = -2.0 + d * d + 2.0 * cab - 2.0 * d * (sa + sb);
                if (psq < 0.0) {
                    return null;
                }

                double p = Math.sqrt(psq);
                double tmp0 = Math.atan2(ca + cb, d - sa - sb) - Math.atan2(2.0, p);
                return new double[]{mod2pi(alpha - tmp0), p, mod2pi(beta - tmp0)};
            }
            case 3: {
                double tmp0 = d - sa + sb;
                double psq = 2.0 + d * d - 2.0 * cab + 2.0 * d * (sb - sa);
                if (psq < 0.0) {
                    return null;
                }

                double tmp1 = Math.atan2(ca - cb, tmp0);
                return new double[]{mod2pi(alpha - tmp1), Math.sqrt(psq), mod2pi(tmp1 - beta)};
            }
            case 4: {
                double tmp0 = (6.0 - d * d + 2.0 * cab + 2.0 * d * (sa - sb)) / 8.0;
                if (Math.abs(tmp0) > 1.0) {
                    return null;
                }

                double phi = Math.atan2(ca - cb, d - sa + sb);
                double p = mod2pi((Math.PI * 2) - Math.acos(tmp0));
                double t = mod2pi(alpha - phi + mod2pi(p / 2.0));
                return new double[]{t, p, mod2pi(alpha - beta - t + mod2pi(p))};
            }
            case 5: {
                double tmp0 = (6.0 - d * d + 2.0 * cab + 2.0 * d * (sb - sa)) / 8.0;
                if (Math.abs(tmp0) > 1.0) {
                    return null;
                }

                double phi = Math.atan2(ca - cb, d + sa - sb);
                double p = mod2pi((Math.PI * 2) - Math.acos(tmp0));
                double t = mod2pi(-alpha - phi + p / 2.0);
                return new double[]{t, p, mod2pi(mod2pi(beta) - alpha - t + mod2pi(p))};
            }
            default:
                return null;
        }
    }
}

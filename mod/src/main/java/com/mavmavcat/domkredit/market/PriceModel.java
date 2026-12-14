package com.mavmavcat.domkredit.market;

import java.util.random.RandomGenerator;

public final class PriceModel {
    public static final int X = 0;
    public static final int F = 1;
    public static final int V = 2;
    public static final int MU = 3;
    public static final int LEFT = 4;
    public static final int SHOCK = 5;
    public static final int RATE = 6;
    public static final int VOLX = 7;
    public static final int X2 = 8;
    public static final int V2 = 9;
    public static final int REGIME = 10;
    public static final int SIZE = 11;
    public static final int G = 0;
    public static final int GMU = 1;
    public static final int GLEFT = 2;
    public static final int GREGIME = 3;
    public static final int GSIZE = 4;
    private static final double KD = 0.07;
    private static final double KD2 = 0.1;
    private static final double KP2 = 0.01;
    private static final double VOL_DECAY = Math.exp(-0.006666666666666667);
    private static final double MIN_LOG = Math.log(1.0E-6);
    private static final double MAX_LOG = Math.log(1.0E7);

    private PriceModel() {
    }

    public static double impact(Coin c, double diamonds) {
        double k = c.stable() ? 0.003 : 0.06 * Math.sqrt(c.hourVol / 0.07);
        return Math.min(0.4, k * Math.pow(Math.max(0.0, diamonds) / 100.0, 1.5));
    }

    public static double stakeFor(Coin c, double logMove) {
        double k = c.stable() ? 0.003 : 0.06 * Math.sqrt(c.hourVol / 0.07);
        return 100.0 * Math.pow(Math.max(0.0, logMove) / k, 0.6666666666666666);
    }

    public static void applyImpact(double[] s, double imp) {
        s[0] += imp;
        s[1] += imp;
        s[7] += Math.min(0.6, Math.abs(imp) * 4.0);
    }

    public static double[] fresh(double price) {
        double[] s = new double[11];
        s[0] = Math.log(price);
        s[1] = s[0];
        s[6] = 0.05;
        return s;
    }

    public static double[] upgrade(Coin c, double[] old) {
        if (old != null && old.length == 11 && valid(old)) {
            return old;
        }

        double price = old != null && old.length > 0 && old[0] > 0.0 && Double.isFinite(old[0]) ? old[0] : c.basePrice;
        return fresh(price);
    }

    private static boolean valid(double[] s) {
        for (double v : s) {
            if (!Double.isFinite(v)) {
                return false;
            }
        }

        return true;
    }

    public static double price(double[] s) {
        return Math.exp(s[0] + s[8]);
    }

    public static double secondVol(Coin c) {
        return 0.55 * c.hourVol / 60.0;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static double globalStep(double[] g, RandomGenerator r) {
        if (g[2] <= 0.0) {
            double z = clamp(g[0] / Math.log(1.8), -1.0, 1.0);
            double pb = 0.35 - 0.25 * z;
            double pr = 0.35 + 0.25 * z;
            double u = r.nextDouble();
            double dur = 600.0 + r.nextDouble() * 1800.0;
            double mag = 0.06 * (0.3 + Math.abs(r.nextGaussian()) * 0.8);
            double move = u < pb ? mag : (u < pb + pr ? -mag : 0.1 * mag);
            g[3] = u < pb ? 1.0 : (u < pb + pr ? -1.0 : 0.0);
            g[1] = move / dur;
            g[2] = dur;
        }

        g[2]--;
        double dg = g[1] + 4.0E-4 * r.nextGaussian() - g[0] / 14400.0;
        g[0] += dg;
        if (!Double.isFinite(g[0])) {
            g[0] = 0.0;
            return 0.0;
        } else {
            return dg;
        }
    }

    private static void newRegime(Coin c, double[] s, RandomGenerator r) {
        double lb = Math.log(c.basePrice);
        double z = clamp((s[1] - lb) / Math.log(c.range), -1.0, 1.0);
        double pb = 0.33 - 0.22 * z;
        double pr = 0.33 + 0.22 * z;
        double u = r.nextDouble();
        double dur = 150.0 + r.nextDouble() * 950.0;
        double swing = 0.75 * c.hourVol / 1.85;
        double mag = swing * (0.3 + Math.abs(r.nextGaussian()) * 0.8);
        double move;
        if (c.stable()) {
            move = 0.0;
            s[10] = 0.0;
        } else if (u < pb) {
            move = mag;
            s[10] = 1.0;
        } else if (u < pb + pr) {
            move = -mag;
            s[10] = -1.0;
        } else {
            move = (r.nextBoolean() ? 1 : -1) * mag * 0.15;
            s[10] = 0.0;
        }

        s[3] = move / dur;
        s[4] = dur;
    }

    public static double step(Coin c, double[] s, double dg, RandomGenerator r) {
        if (s[4] <= 0.0) {
            newRegime(c, s, r);
        }

        s[4]--;
        double lb = Math.log(c.basePrice);
        if (c.stable()) {
            s[1] = lb;
        } else {
            double z = (s[1] - lb) / Math.log(c.range);
            double kappa = 9.259259259259259E-5 + Math.max(0.0, Math.abs(z) - 0.8) / 600.0;
            s[1] += c.beta * dg + s[3] + 0.3 * c.hourVol / 60.0 * r.nextGaussian() - kappa * (s[1] - lb);
        }

        double vm = 1.0 + s[7];
        s[7] *= VOL_DECAY;
        double sig = secondVol(c);
        double theta = c.stable() ? 0.03333333333333333 : 0.006666666666666667;
        s[2] += -theta * 0.07 * (s[0] - s[1]) - 0.07 * s[2] + 0.07 * sig * vm * r.nextGaussian();
        double ds = s[5] * s[6];
        s[5] -= ds;
        s[0] += s[2] + ds;
        s[9] += -0.01 * s[8] - 0.1 * s[9] + 8.0E-4 * c.hourVol * vm * r.nextGaussian();
        s[8] += s[9];
        double jump = 0.0;
        if (c.jumpChance > 0.0 && r.nextDouble() < c.jumpChance) {
            double size = 0.1 + r.nextDouble() * 0.25;
            jump = r.nextBoolean() ? size : -size;
            s[5] += jump;
            s[6] = 0.15;
            s[7] += 2.0;
            s[1] += jump * r.nextDouble() * 0.3;
        }

        s[0] = clamp(s[0], MIN_LOG, MAX_LOG);
        s[1] = clamp(s[1], MIN_LOG, MAX_LOG);
        if (!valid(s)) {
            double[] f = fresh(c.basePrice);
            System.arraycopy(f, 0, s, 0, 11);
        }

        return jump;
    }

    public static void news(double[] s, double logEffect, double rate, double persist) {
        s[5] += logEffect;
        s[6] = rate;
        s[1] += logEffect * persist;
        s[7] += 0.8;
    }
}

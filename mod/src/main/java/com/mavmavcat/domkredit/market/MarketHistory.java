package com.mavmavcat.domkredit.market;

import java.util.random.RandomGenerator;

public final class MarketHistory {
    public static final int SEC = 3600;
    public static final int MIN = 1500;
    final double[] sClose = new double[3600];
    final double[] sHi = new double[3600];
    final double[] sLo = new double[3600];
    final double[] sVol = new double[3600];
    final double[] mClose = new double[1500];
    final double[] mHi = new double[1500];
    final double[] mLo = new double[1500];
    final double[] mVol = new double[1500];
    boolean secondsReady;
    boolean minutesReady;

    private static int si(long sec) {
        return (int)Math.floorMod(sec, 3600L);
    }

    private static int mi(long minute) {
        return (int)Math.floorMod(minute, 1500L);
    }

    public void put(long sec, double close, double hi, double lo, double vol) {
        int i = si(sec);
        this.sClose[i] = close;
        this.sHi[i] = hi;
        this.sLo[i] = lo;
        this.sVol[i] = vol;
        if (Math.floorMod(sec, 60L) == 59L) {
            this.closeMinute(Math.floorDiv(sec, 60L));
        }
    }

    private void closeMinute(long minute) {
        long start = minute * 60L;
        double open = this.sClose[si(start - 1L)];
        double hi = open;
        double lo = open;
        double vol = 0.0;

        for (long t = start; t < start + 60L; t++) {
            int i = si(t);
            hi = Math.max(hi, this.sHi[i]);
            lo = Math.min(lo, this.sLo[i]);
            vol += this.sVol[i];
        }

        int m = mi(minute);
        this.mClose[m] = this.sClose[si(start + 59L)];
        this.mHi[m] = hi;
        this.mLo[m] = lo;
        this.mVol[m] = vol;
    }

    public void trade(long sec, double price, double volume) {
        int i = si(sec);
        this.sClose[i] = price;
        this.sHi[i] = Math.max(this.sHi[i], price);
        this.sLo[i] = Math.min(this.sLo[i], price);
        this.sVol[i] = this.sVol[i] + volume;
        if (Math.floorMod(sec, 60L) == 59L) {
            this.closeMinute(Math.floorDiv(sec, 60L));
        }
    }

    public static double[] bar(Coin c, double open, double close, double volx, RandomGenerator r) {
        double sv = PriceModel.secondVol(c);
        double move = Math.abs(Math.log(close / open)) / Math.max(1.0E-12, sv);
        double noise = Math.exp(0.5 * r.nextGaussian());
        double vol = 0.5 * noise * (1.0 + volx) * (0.25 + 3.0 * move * move);
        return new double[]{Math.max(open, close), Math.min(open, close), vol};
    }

    public double highAt(long sec) {
        return this.sHi[si(sec)];
    }

    public double lowAt(long sec) {
        return this.sLo[si(sec)];
    }

    public double priceAt(long now, long sec) {
        return now - sec < 3600L && sec <= now ? this.sClose[si(sec)] : this.mClose[mi(Math.floorDiv(Math.min(sec, now), 60L))];
    }

    public double[][] candles(long now, int tf, int n) {
        long idx = Math.floorDiv((long)now, (long)tf);
        double[][] out = new double[n + 1][];

        for (int k = 0; k <= n; k++) {
            long start = (idx - n + k) * tf;
            out[k] = this.candle(now, start, Math.min(start + tf - 1L, now));
        }

        return out;
    }

    private double[] candle(long now, long start, long end) {
        double open = this.priceAt(now, start - 1L);
        double hi = open;
        double lo = open;
        double close = open;
        double vol = 0.0;
        long nowMinute = Math.floorDiv(now, 60L);
        long t = start;

        while (t <= end) {
            long minute = Math.floorDiv(t, 60L);
            boolean wholeMinute = Math.floorMod(t, 60L) == 0L && t + 59L <= end && nowMinute - minute < 1500L;
            if (wholeMinute) {
                int m = mi(minute);
                hi = Math.max(hi, this.mHi[m]);
                lo = Math.min(lo, this.mLo[m]);
                close = this.mClose[m];
                vol += this.mVol[m];
                t += 60L;
            } else if (now - t < 3600L) {
                int i = si(t);
                hi = Math.max(hi, this.sHi[i]);
                lo = Math.min(lo, this.sLo[i]);
                close = this.sClose[i];
                vol += this.sVol[i];
                t++;
            } else {
                int m = mi(minute);
                close = this.mClose[m];
                hi = Math.max(hi, close);
                lo = Math.min(lo, close);
                t = (minute + 1L) * 60L;
            }
        }

        return new double[]{open, hi, lo, close, vol};
    }

    public double[] highLow(long now, int minutes) {
        double hi = this.sClose[si(now)];
        double lo = hi;
        long nowMinute = Math.floorDiv(now, 60L);

        for (long m = nowMinute - minutes; m < nowMinute; m++) {
            hi = Math.max(hi, this.mHi[mi(m)]);
            lo = Math.min(lo, this.mLo[mi(m)]);
        }

        for (long t = nowMinute * 60L; t <= now; t++) {
            hi = Math.max(hi, this.sHi[si(t)]);
            lo = Math.min(lo, this.sLo[si(t)]);
        }

        return new double[]{hi, lo};
    }

    public static MarketHistory synthesize(Coin c, double[] state, double[] dgPath, long now, RandomGenerator r) {
        int total = dgPath.length;
        double[] sim = (double[])state.clone();
        double[] path = new double[total];
        double[] volx = new double[total];
        path[0] = PriceModel.price(sim);

        for (int k = 1; k < total; k++) {
            PriceModel.step(c, sim, dgPath[k], r);
            path[k] = PriceModel.price(sim);
            volx[k] = sim[7];
        }

        MarketHistory h = new MarketHistory();
        long oldest = now - (total - 2);
        double[] close = new double[total];
        double[] hi = new double[total];
        double[] lo = new double[total];
        double[] vol = new double[total];

        for (int k = total - 2; k >= 0; k--) {
            int j = total - 2 - k;
            double[] b = bar(c, path[k + 1], path[k], volx[k], r);
            close[j] = path[k];
            hi[j] = b[0];
            lo[j] = b[1];
            vol[j] = b[2];
        }

        int n = total - 1;

        for (int j = 0; j < n; j++) {
            long sec = oldest + j;
            if (now - sec < 3600L) {
                int i = si(sec);
                h.sClose[i] = close[j];
                h.sHi[i] = hi[j];
                h.sLo[i] = lo[j];
                h.sVol[i] = vol[j];
            }
        }

        long firstMinute = Math.floorDiv(oldest + 1L, 60L) + 1L;
        long lastMinute = Math.floorDiv(now + 1L, 60L) - 1L;

        for (long minute = firstMinute; minute <= lastMinute; minute++) {
            int j0 = (int)(minute * 60L - oldest);
            double open = close[j0 - 1];
            double mh = open;
            double ml = open;
            double mv = 0.0;

            for (int j = j0; j < j0 + 60; j++) {
                mh = Math.max(mh, hi[j]);
                ml = Math.min(ml, lo[j]);
                mv += vol[j];
            }

            int m = mi(minute);
            h.mClose[m] = close[j0 + 59];
            h.mHi[m] = mh;
            h.mLo[m] = ml;
            h.mVol[m] = mv;
        }

        h.secondsReady = true;
        h.minutesReady = true;
        return h;
    }

    public void rebuildSeconds(Coin c, long now, double current, RandomGenerator r) {
        long nowMinute = Math.floorDiv(now, 60L);
        int count = 0;
        long[] kt = new long[70];
        double[] kv = new double[70];

        for (long m = nowMinute - 62L; m <= nowMinute; m++) {
            long t = m * 60L + 59L;
            if (t >= now) {
                break;
            }

            kt[count] = t;
            kv[count] = Math.log(Math.max(1.0E-9, this.mClose[mi(m)]));
            count++;
        }

        kt[count] = now;
        kv[count] = Math.log(current);
        double[] tan = new double[++count];

        for (int i = 0; i < count; i++) {
            int a = Math.max(0, i - 1);
            int b = Math.min(count - 1, i + 1);
            tan[i] = b == a ? 0.0 : (kv[b] - kv[a]) / (kt[b] - kt[a]);
        }

        double prev = Math.exp(kv[0]);
        int seg = 0;

        for (long t = now - 3600L + 1L; t <= now; t++) {
            while (seg < count - 2 && t > kt[seg + 1]) {
                seg++;
            }

            double value;
            if (t <= kt[0]) {
                value = kv[0];
            } else {
                long t0 = kt[seg];
                long t1 = kt[seg + 1];
                double h = t1 - t0;
                double u = (t - t0) / h;
                double h00 = 2.0 * u * u * u - 3.0 * u * u + 1.0;
                double h10 = u * u * u - 2.0 * u * u + u;
                double h01 = -2.0 * u * u * u + 3.0 * u * u;
                double h11 = u * u * u - u * u;
                value = h00 * kv[seg] + h10 * h * tan[seg] + h01 * kv[seg + 1] + h11 * h * tan[seg + 1];
                long m = Math.floorDiv(t1, 60L);
                if (t1 != now) {
                    value = Math.max(Math.log(Math.max(1.0E-9, this.mLo[mi(m)])), Math.min(Math.log(Math.max(1.0E-9, this.mHi[mi(m)])), value));
                }
            }

            double price = t == now ? current : Math.exp(value);
            double[] b = bar(c, prev, price, 0.0, r);
            int i = si(t);
            this.sClose[i] = price;
            this.sHi[i] = b[0];
            this.sLo[i] = b[1];
            this.sVol[i] = b[2];
            prev = price;
        }

        this.secondsReady = true;
    }

    void scalePrices(double k) {
        for (double[] arr : new double[][]{this.sClose, this.sHi, this.sLo, this.mClose, this.mHi, this.mLo}) {
            for (int i = 0; i < arr.length; i++) {
                arr[i] *= k;
            }
        }
    }

    public int[][] exportSeconds() {
        return new int[][]{pack(this.sClose), pack(this.sVol), pack(this.sHi), pack(this.sLo)};
    }

    public boolean importSeconds(long now, int[][] a) {
        if (a != null && a.length >= 2) {
            for (int[] x : a) {
                if (x == null || x.length != 3600) {
                    return false;
                }
            }

            double[] close = new double[3600];
            double[] vol = new double[3600];
            unpack(a[0], close);
            unpack(a[1], vol);

            for (double v : close) {
                if (!(v > 0.0) || !Double.isFinite(v)) {
                    return false;
                }
            }

            System.arraycopy(close, 0, this.sClose, 0, 3600);
            System.arraycopy(vol, 0, this.sVol, 0, 3600);

            for (long t = now - 3600L + 1L; t <= now; t++) {
                double c = this.sClose[si(t)];
                double prev = t == now - 3600L + 1L ? c : this.sClose[si(t - 1L)];
                this.sHi[si(t)] = Math.max(prev, c);
                this.sLo[si(t)] = Math.min(prev, c);
            }

            if (a.length >= 4) {
                double[] hi = new double[3600];
                double[] lo = new double[3600];
                unpack(a[2], hi);
                unpack(a[3], lo);

                for (int i = 0; i < 3600; i++) {
                    if (hi[i] > 0.0 && lo[i] > 0.0 && Double.isFinite(hi[i]) && Double.isFinite(lo[i])) {
                        this.sHi[i] = Math.max(this.sHi[i], hi[i]);
                        this.sLo[i] = Math.min(this.sLo[i], lo[i]);
                    }
                }
            }

            this.secondsReady = true;
            return true;
        } else {
            return false;
        }
    }

    public int[][] exportMinutes() {
        return new int[][]{pack(this.mClose), pack(this.mHi), pack(this.mLo), pack(this.mVol)};
    }

    public static MarketHistory importMinutes(int[][] a) {
        if (a != null && a.length == 4) {
            for (int[] x : a) {
                if (x == null || x.length != 1500) {
                    return null;
                }
            }

            MarketHistory h = new MarketHistory();
            unpack(a[0], h.mClose);
            unpack(a[1], h.mHi);
            unpack(a[2], h.mLo);
            unpack(a[3], h.mVol);

            for (int i = 0; i < 1500; i++) {
                if (!(h.mClose[i] > 0.0) || !Double.isFinite(h.mClose[i])) {
                    return null;
                }
            }

            h.minutesReady = true;
            return h;
        } else {
            return null;
        }
    }

    private static int[] pack(double[] v) {
        int[] out = new int[v.length];

        for (int i = 0; i < v.length; i++) {
            out[i] = Float.floatToRawIntBits((float)v[i]);
        }

        return out;
    }

    private static void unpack(int[] bits, double[] out) {
        for (int i = 0; i < out.length; i++) {
            out[i] = Float.intBitsToFloat(bits[i]);
        }
    }
}

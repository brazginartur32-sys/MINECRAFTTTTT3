package com.mavmavcat.domkredit.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.market.Coin;
import com.mavmavcat.domkredit.market.MarketService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleUnaryOperator;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

@Environment(EnvType.CLIENT)
final class MarketChart {
    static final int UP = -14634388;
    static final int DOWN = -1096374;
    static final int LINE = -547328;
    private static final int GRID = -14539476;
    private static final int TEXT = -7630952;
    private static List<double[]> trace;
    private static final List<String> traceWhy = new ArrayList<>();
    private int lastDrawnCoin = -1;
    private int lastDrawnTf = -1;
    private double shownLo = Double.NaN;
    private double shownHi = Double.NaN;
    private long lastFrameNs;
    private String lastKey = "";

    static void trace(boolean on) {
        trace = on ? new ArrayList<>() : null;
        traceWhy.clear();
    }

    static String traceStats() {
        if (trace != null && trace.size() >= 3) {
            int loading = 0;
            double maxStall = 0.0;
            double stallClock = 0.0;
            double lastChange = trace.get(0)[0];
            double lastChangeClock = trace.get(0)[4];
            double prevHead = Double.NaN;
            double minX = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE;
            List<Double> steps = new ArrayList<>();
            double maxStep = 0.0;
            double t0 = Double.NaN;
            double c0 = Double.NaN;
            double t1 = Double.NaN;
            double c1 = Double.NaN;

            for (double[] t : trace) {
                if (Double.isNaN(t[1])) {
                    loading++;
                } else {
                    if (Double.isNaN(t0)) {
                        t0 = t[0];
                        c0 = t[4];
                    }

                    t1 = t[0];
                    c1 = t[4];
                    minX = Math.min(minX, t[2]);
                    maxX = Math.max(maxX, t[2]);
                    if (!Double.isNaN(prevHead)) {
                        double r = Math.abs(t[1] - prevHead) / prevHead;
                        if (r > 0.0) {
                            steps.add(r);
                            maxStep = Math.max(maxStep, r);
                            lastChange = t[0];
                            lastChangeClock = t[4];
                        } else if (t[0] - lastChange > maxStall) {
                            maxStall = t[0] - lastChange;
                            stallClock = t[4] - lastChangeClock;
                        }
                    } else {
                        lastChange = t[0];
                        lastChangeClock = t[4];
                    }

                    prevHead = t[1];
                }
            }

            steps.sort(null);
            double median = steps.isEmpty() ? 0.0 : steps.get(steps.size() / 2);
            double p99 = steps.isEmpty() ? 0.0 : steps.get(Math.min(steps.size() - 1, (int)(steps.size() * 0.99)));
            double span = (trace.get(trace.size() - 1)[0] - trace.get(0)[0]) / 1000.0;
            double avg = t1 > t0 ? (c1 - c0) / ((t1 - t0) / 1000.0) : 0.0;
            List<Double> rates = new ArrayList<>();
            double slow = 0.0;
            double slowRun = 0.0;
            double wt = Double.NaN;
            double wc = Double.NaN;

            for (double[] t : trace) {
                if (!Double.isNaN(t[1])) {
                    if (Double.isNaN(wt)) {
                        wt = t[0];
                        wc = t[4];
                    } else if (t[0] - wt >= 100.0) {
                        double r = avg > 0.0 ? (t[4] - wc) / ((t[0] - wt) / 1000.0) / avg : 0.0;
                        rates.add(r);
                        slowRun = r < 0.33 ? slowRun + (t[0] - wt) : 0.0;
                        slow = Math.max(slow, slowRun);
                        wt = t[0];
                        wc = t[4];
                    }
                }
            }

            rates.sort(null);
            String flow = rates.isEmpty()
                ? "нет"
                : String.format(
                    Locale.ROOT,
                    "%.2f с рынка/с, темп p5 %.2f p95 %.2f (мин %.2f, макс %.2f), почти стоп %.0f мс",
                    avg,
                    rates.get((int)(rates.size() * 0.05)),
                    rates.get(Math.min(rates.size() - 1, (int)(rates.size() * 0.95))),
                    rates.get(0),
                    rates.get(rates.size() - 1),
                    slow
                );
            return String.format(
                Locale.ROOT,
                "%d frames in %.1fs, loading %d, longest stall %.0f ms (часы за это время +%.2f с), step median %.5f%% p99 %.5f%% max %.5f%% (max/median %.1f), dot x %.3f..%.3f of width; время: %s; %s%s",
                trace.size(),
                span,
                loading,
                maxStall,
                stallClock,
                median * 100.0,
                p99 * 100.0,
                maxStep * 100.0,
                median > 0.0 ? maxStep / median : 0.0,
                minX,
                maxX,
                flow,
                ClientState.clockInfo(),
                traceWhy.isEmpty() ? "" : "; загрузка: " + String.join(" | ", traceWhy)
            );
        } else {
            return "no frames";
        }
    }

    private static double[] row(JsonArray cs, int i) {
        JsonArray k = cs.get(i).getAsJsonArray();
        return new double[]{
            k.get(0).getAsDouble(), k.get(1).getAsDouble(), k.get(2).getAsDouble(), k.get(3).getAsDouble(), k.size() > 4 ? k.get(4).getAsDouble() : 0.0
        };
    }

    static MarketChart.Frame frame(int coin, int tf) {
        int tfSec = MarketService.TIMEFRAMES[Math.max(0, Math.min(MarketService.TIMEFRAMES.length - 1, tf))];
        JsonObject cur = ClientState.candles(coin, tf, tfSec);
        double d = ClientState.displaySec();
        if (cur != null && !Double.isNaN(d)) {
            JsonArray cs = cur.getAsJsonArray("candles");
            int total = cs.size();
            if (total < 2) {
                return null;
            }

            long idx = cur.get("idx").getAsLong();
            long k0 = idx - (total - 1);
            double u = d + 1.0;
            long kd = (long)Math.floor(u / tfSec);
            kd = Math.max(k0 + 1L, Math.min(idx + 1L, kd));
            int n = (int)(kd - k0 + 1L);
            MarketChart.Frame fr = new MarketChart.Frame();
            fr.n = n;
            fr.k0 = k0;
            fr.u = u;
            fr.tf = tfSec;
            fr.o = new double[n];
            fr.h = new double[n];
            fr.l = new double[n];
            fr.c = new double[n];
            fr.v = new double[n];
            long psec = cur.get("sec").getAsLong();

            for (int i = 0; i < n; i++) {
                if (i < total) {
                    double[] r = row(cs, i);
                    fr.o[i] = r[0];
                    fr.h[i] = r[1];
                    fr.l[i] = r[2];
                    fr.c[i] = r[3];
                    fr.v[i] = r[4];
                } else {
                    fr.o[i] = fr.c[i - 1];
                    fr.h[i] = fr.o[i];
                    fr.l[i] = fr.o[i];
                    fr.c[i] = fr.o[i];
                    fr.v[i] = 0.0;
                }

                long k = k0 + i;
                double end = Math.min((double)(k + 1L) * tfSec - 1.0, d);
                if (end > psec) {
                    double from = Math.max(Math.max(psec, (double)k * tfSec - 1.0), ClientState.tapeStart(coin));

                    for (double t = Math.floor(from) + 1.0; t < end; t++) {
                        double p = ClientState.priceAt(coin, t);
                        if (!Double.isNaN(p)) {
                            fr.h[i] = Math.max(fr.h[i], p);
                            fr.l[i] = Math.min(fr.l[i], p);
                        }
                    }

                    double pe = ClientState.priceAt(coin, end);
                    if (!Double.isNaN(pe)) {
                        fr.c[i] = pe;
                        fr.h[i] = Math.max(fr.h[i], pe);
                        fr.l[i] = Math.min(fr.l[i], pe);
                    }
                }
            }

            double head = ClientState.priceAt(coin, d);
            int j = n - 1;
            if (Double.isNaN(head)) {
                head = fr.c[j];
            }

            fr.c[j] = head;
            if (tfSec == 1) {
                fr.h[j] = Math.max(fr.o[j], head);
                fr.l[j] = Math.min(fr.o[j], head);
                fr.v[j] = fr.v[j] * Math.max(0.0, Math.min(1.0, u - kd));
            } else {
                fr.h[j] = Math.max(fr.h[j], Math.max(fr.o[j], head));
                fr.l[j] = Math.min(fr.l[j], Math.min(fr.o[j], head));
            }

            fr.head = head;
            fr.headUp = head >= fr.o[j];
            return fr;
        } else {
            return null;
        }
    }

    private static double[] slopes(double[] x, double[] y) {
        int n = y.length;
        double[] d = new double[n - 1];

        for (int i = 0; i < n - 1; i++) {
            double hx = x[i + 1] - x[i];
            d[i] = hx > 1.0E-9 ? (y[i + 1] - y[i]) / hx : 0.0;
        }

        double[] m = new double[n];
        m[0] = d[0];
        m[n - 1] = d[n - 2];

        for (int i = 1; i < n - 1; i++) {
            if (d[i - 1] * d[i] <= 0.0) {
                m[i] = 0.0;
            } else {
                double h0 = x[i] - x[i - 1];
                double h1 = x[i + 1] - x[i];
                double w1 = 2.0 * h1 + h0;
                double w2 = h1 + 2.0 * h0;
                m[i] = (w1 + w2) / (w1 / d[i - 1] + w2 / d[i]);
            }
        }

        return m;
    }

    private static double curve(double[] x, double[] y, double[] m, int i, double t) {
        double h = x[i + 1] - x[i];
        if (h <= 1.0E-9) {
            return y[i + 1];
        }

        double u = Math.max(0.0, Math.min(1.0, (t - x[i]) / h));
        double u2 = u * u;
        double u3 = u2 * u;
        return (2.0 * u3 - 3.0 * u2 + 1.0) * y[i] + (u3 - 2.0 * u2 + u) * h * m[i] + (-2.0 * u3 + 3.0 * u2) * y[i + 1] + (u3 - u2) * h * m[i + 1];
    }

    void draw(
        GuiGraphics g, Font font, int x, int y, int w, int h, float ss, double mx, double my, int coin, int tf, int ore, boolean lineMode, JsonObject account
    ) {
        JsonArray positions = account != null && account.has("pos") ? account.getAsJsonArray("pos") : new JsonArray();
        MarketChart.Frame fr = frame(coin, tf);
        if (fr == null && this.lastDrawnCoin == coin && this.lastDrawnTf >= 0 && this.lastDrawnTf != tf) {
            fr = frame(coin, this.lastDrawnTf);
            if (fr != null) {
                tf = this.lastDrawnTf;
            }
        }

        if (fr != null) {
            this.lastDrawnCoin = coin;
            this.lastDrawnTf = tf;
        }

        if (fr == null) {
            if (trace != null) {
                trace.add(new double[]{System.nanoTime() / 1000000.0, Double.NaN, Double.NaN, tf, Double.NaN});
                if (traceWhy.size() < 4) {
                    traceWhy.add(
                        "tf "
                            + tf
                            + ": "
                            + ClientState.candlesWhy(coin, tf)
                            + ", прежний tf "
                            + this.lastDrawnTf
                            + (this.lastDrawnTf >= 0 ? ": " + ClientState.candlesWhy(coin, this.lastDrawnTf) : "")
                    );
                }
            }

            String s = "Загрузка графика…";
            g.drawString(font, s, x + w / 2 - font.width(s) / 2, y + h / 2 - 4, -7630952, false);
        } else {
            int n = fr.n;
            float axisW = 30.0F;
            float plotW = w - axisW;
            double dx = plotW / 48.0F;
            double padR = Math.max(dx, 4.0);
            MarketChart.Frame f0 = fr;
            DoubleUnaryOperator xOf = u -> plotW - padR - (f0.u - u) / f0.tf * dx;
            double lo = Double.MAX_VALUE;
            double hi = -Double.MAX_VALUE;

            for (int i = 0; i < n; i++) {
                double cx = xOf.applyAsDouble((fr.k0 + i + 0.5) * fr.tf);
                if (!(cx < -dx) && !(cx > plotW + dx)) {
                    lo = Math.min(lo, lineMode ? Math.min(fr.o[i], fr.c[i]) : fr.l[i]);
                    hi = Math.max(hi, lineMode ? Math.max(fr.o[i], fr.c[i]) : fr.h[i]);
                }
            }

            lo = Math.min(lo, fr.head);
            hi = Math.max(hi, fr.head);
            double pad = Math.max((hi - lo) * 0.12, hi * 4.0E-4);
            double targetLo = lo - pad;
            double targetHi = hi + pad;
            long nowNs = System.nanoTime();
            String key = coin + "/" + tf + "/" + lineMode;
            if (key.equals(this.lastKey) && !Double.isNaN(this.shownLo) && !(targetHi < this.shownLo) && !(targetLo > this.shownHi)) {
                double dt = Math.min(0.25, (nowNs - this.lastFrameNs) / 1.0E9);
                double k = 1.0 - Math.exp(-dt * 4.0);
                this.shownLo = this.shownLo + (targetLo - this.shownLo) * k;
                this.shownHi = this.shownHi + (targetHi - this.shownHi) * k;
                this.shownLo = Math.min(this.shownLo, lo);
                this.shownHi = Math.max(this.shownHi, hi);
            } else {
                this.shownLo = targetLo;
                this.shownHi = targetHi;
            }

            this.lastKey = key;
            this.lastFrameNs = nowNs;
            double sLo = this.shownLo;
            double sHi = this.shownHi;
            int W = Math.round(plotW * ss);
            int H = Math.round(h * ss);
            int volH = Math.round(h * 0.15F * ss);
            int top = Math.round(4.0F * ss);
            int bottom = H - volH - Math.round(3.0F * ss);
            double dxs = dx * ss;
            DoubleUnaryOperator py = v -> top + (sHi - v) / (sHi - sLo) * (bottom - top);
            DoubleUnaryOperator xs = u -> xOf.applyAsDouble(u) * ss;
            g.enableScissor(x, y, x + (int)plotW, y + h);
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            g.pose().scale(1.0F / ss, 1.0F / ss);

            for (int i = 0; i <= 4; i++) {
                int gy = top + (bottom - top) * i / 4;
                g.fill(0, gy, W, gy + 1, -14539476);
            }

            double vmax = 1.0E-12;

            for (int i = 0; i < n; i++) {
                vmax = Math.max(vmax, fr.v[i]);
            }

            for (int i = 0; i < n; i++) {
                double cx = xs.applyAsDouble((fr.k0 + i + 0.5) * fr.tf);
                if (!(cx < -dxs) && !(cx > W + dxs)) {
                    int bw = Math.max(1, (int)Math.floor(dxs * 0.7));
                    int vh = (int)Math.round(fr.v[i] / vmax * volH);
                    int col = (fr.c[i] >= fr.o[i] ? -14634388 : -1096374) & 16777215 | 1426063360;
                    g.fill((int)Math.round(cx - bw / 2.0), H - vh, (int)Math.round(cx - bw / 2.0) + bw, H, col);
                }
            }

            double headX = xs.applyAsDouble(fr.u);
            int hy = (int)Math.round(py.applyAsDouble(fr.head));
            if (trace != null) {
                trace.add(new double[]{System.nanoTime() / 1000000.0, fr.head, headX / W, tf, fr.u - 1.0});
            }

            if (lineMode) {
                double[] kx = new double[n + 1];
                double[] ky = new double[n + 1];
                kx[0] = xs.applyAsDouble((double)fr.k0 * fr.tf);
                ky[0] = fr.o[0];

                for (int i = 0; i < n - 1; i++) {
                    kx[i + 1] = xs.applyAsDouble((double)(fr.k0 + i + 1L) * fr.tf);
                    ky[i + 1] = fr.c[i];
                }

                kx[n] = headX;
                ky[n] = fr.head;
                double[] m = slopes(kx, ky);
                int prevY = Integer.MIN_VALUE;
                int th = Math.max(2, Math.round(ss * 0.7F));
                int fillTop = 1358407168;
                int fillBottom = 16229888;
                int seg = 0;
                int last = (int)Math.floor(headX);

                for (int px = Math.max(0, (int)Math.ceil(kx[0])); px <= Math.min(W - 1, last); px++) {
                    double t = px + 0.5;

                    while (seg < n - 1 && t > kx[seg + 1]) {
                        seg++;
                    }

                    int yy = (int)Math.round(py.applyAsDouble(curve(kx, ky, m, seg, Math.min(t, headX))));
                    if (px == last) {
                        yy = hy;
                    }

                    g.fillGradient(px, yy, px + 1, bottom, fillTop, fillBottom);
                    int a = prevY == Integer.MIN_VALUE ? yy : prevY;
                    g.fill(px, Math.min(a, yy) - th / 2, px + 1, Math.max(a, yy) - th / 2 + th, -547328);
                    prevY = yy;
                }
            } else {
                int wick = Math.max(1, Math.round(ss * 0.3F));
                int body = Math.max(1, (int)Math.floor(dxs * 0.72));

                for (int i = 0; i < n; i++) {
                    double cx = xs.applyAsDouble((fr.k0 + i + 0.5) * fr.tf);
                    if (!(cx < -dxs) && !(cx > W + dxs)) {
                        int col = fr.c[i] >= fr.o[i] ? -14634388 : -1096374;
                        int x0 = (int)Math.round(cx - body / 2.0);
                        int wx = (int)Math.round(cx - wick / 2.0);
                        int yh = (int)Math.round(py.applyAsDouble(fr.h[i]));
                        int yl = (int)Math.round(py.applyAsDouble(fr.l[i]));
                        int yo = (int)Math.round(py.applyAsDouble(fr.o[i]));
                        int yc = (int)Math.round(py.applyAsDouble(fr.c[i]));
                        g.fill(wx, yh, wx + wick, yl + 1, col);
                        g.fill(x0, Math.min(yo, yc), x0 + body, Math.max(yo, yc) + Math.max(1, wick), col);
                    }
                }
            }

            List<float[]> labels = new ArrayList<>();

            for (JsonElement e : positions) {
                JsonObject p = e.getAsJsonObject();
                if (p.get("c").getAsInt() == coin) {
                    double entry = p.get("e").getAsDouble();
                    line(g, W, py, entry, -855638017, ss, labels, 0);
                    line(g, W, py, p.get("liq").getAsDouble(), -26624, ss, labels, 1);
                    if (p.has("tp") && p.get("tp").getAsDouble() > 0.0) {
                        line(g, W, py, p.get("tp").getAsDouble(), -14634388, ss, labels, 2);
                    }

                    if (p.has("sl") && p.get("sl").getAsDouble() > 0.0) {
                        line(g, W, py, p.get("sl").getAsDouble(), -1096374, ss, labels, 3);
                    }

                    if (p.has("open")) {
                        marker(g, fr, xs, py, entry, p.get("open").getAsLong(), p.get("long").getAsBoolean() ? -14634388 : -1096374, ss);
                    }
                }
            }

            if (account != null && account.has("entry")) {
                double entry = account.getAsJsonArray("entry").size() > coin ? account.getAsJsonArray("entry").get(coin).getAsDouble() : 0.0;
                double hold = account.getAsJsonArray("hold").size() > coin ? account.getAsJsonArray("hold").get(coin).getAsDouble() : 0.0;
                if (entry > 0.0 && hold > 0.0) {
                    line(g, W, py, entry, -867187721, ss, labels, 4);
                    JsonArray ord = account.getAsJsonArray("orders").size() > coin
                        ? account.getAsJsonArray("orders").get(coin).getAsJsonArray()
                        : new JsonArray();
                    if (ord.size() == 2 && ord.get(0).getAsDouble() > 0.0) {
                        line(g, W, py, ord.get(0).getAsDouble(), -14634388, ss, labels, 2);
                    }

                    if (ord.size() == 2 && ord.get(1).getAsDouble() > 0.0) {
                        line(g, W, py, ord.get(1).getAsDouble(), -1096374, ss, labels, 3);
                    }

                    long bought = account.getAsJsonArray("bought").size() > coin ? account.getAsJsonArray("bought").get(coin).getAsLong() : 0L;
                    if (bought > 0L) {
                        marker(g, fr, xs, py, entry, bought, -11549705, ss);
                    }
                }
            }

            int headCol = fr.headUp ? -14634388 : -1096374;
            dashed(g, 0, W, hy, headCol & 16777215 | -1442840576, ss);
            if (lineMode) {
                double pulse = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 180.0);
                int r = Math.round(ss * (1.6F + (float)pulse * 1.4F));
                int glow = 16229888 | (int)(96.0 * (1.0 - pulse)) << 24;
                int cx = (int)Math.round(Math.min(headX, W - r - 1));
                disc(g, cx, hy, r + Math.round(ss), glow);
                disc(g, cx, hy, Math.round(ss * 1.3F), -1);
            }

            double lx = mx - x;
            double ly = my - y;
            boolean hover = lx >= 0.0 && lx < plotW && ly >= 0.0 && ly < h;
            int hoverI = -1;
            if (hover) {
                double u = fr.u - (plotW - padR - lx) / dx * fr.tf;
                int var116 = (int)(Math.floorDiv((long)((long)Math.floor(u)), (long)fr.tf) - fr.k0);
                hoverI = Math.max(0, Math.min(n - 1, var116));
                int cxs = (int)Math.round(xs.applyAsDouble((fr.k0 + hoverI + 0.5) * fr.tf));
                int cys = (int)Math.round(ly * ss);
                dashed(g, 0, W, cys, -1996488705, ss);

                for (int yy = 0; yy < H; yy += Math.round(4.0F * ss)) {
                    g.fill(cxs, yy, cxs + 1, Math.min(H, yy + Math.round(2.0F * ss)), -1996488705);
                }
            }

            g.pose().popMatrix();
            g.disableScissor();
            String[] names = new String[]{"Вход", "Ликв.", "TP", "SL", "Вход спот"};
            int[] colors = new int[]{-1381137, -26624, -14634388, -1096374, -11549705};

            for (float[] lb : labels) {
                float labelY = y + lb[0] / ss - 5.0F;
                if (labelY > y && labelY < y + h - 6) {
                    small(g, font, names[(int)lb[1]], x + 2, labelY, colors[(int)lb[1]], 30.0F);
                }
            }

            for (int i = 0; i <= 4; i++) {
                double v = sHi - (sHi - sLo) * i / 4.0;
                double gy = (top + (bottom - top) * i / 4.0) / ss;
                small(g, font, MarketService.fmt(v / Coin.ORE_VALUE[ore]), x + plotW + 2.0F, (float)(y + gy - 2.0), -7630952, axisW - 3.0F);
            }

            float tagY = y + hy / ss;
            tagY = Math.max(y + 1, Math.min(y + h - 8, tagY - 3.5F));
            g.fill(x + (int)plotW, Math.round(tagY), x + w, Math.round(tagY) + 8, headCol);
            small(g, font, MarketService.fmt(fr.head / Coin.ORE_VALUE[ore]), x + plotW + 2.0F, tagY + 2.0F, -1, axisW - 3.0F);
            if (hover && hoverI >= 0) {
                double price = sHi - (ly * ss - top) / (bottom - top) * (sHi - sLo);
                float cy = (float)Math.max(y + 1, Math.min(y + h - 8, y + ly - 3.5));
                g.fill(x + (int)plotW, Math.round(cy), x + w, Math.round(cy) + 8, -12959925);
                small(g, font, MarketService.fmt(price / Coin.ORE_VALUE[ore]), x + plotW + 2.0F, cy + 2.0F, -1, axisW - 3.0F);
                long ago = (long)(n - 1 - hoverI) * fr.tf;
                String when = ago == 0L ? "сейчас" : "−" + agoText(ago);
                String info = lineMode
                    ? MarketService.fmt(fr.c[hoverI] / Coin.ORE_VALUE[ore]) + "  " + when
                    : "O "
                        + MarketService.fmt(fr.o[hoverI] / Coin.ORE_VALUE[ore])
                        + " H "
                        + MarketService.fmt(fr.h[hoverI] / Coin.ORE_VALUE[ore])
                        + " L "
                        + MarketService.fmt(fr.l[hoverI] / Coin.ORE_VALUE[ore])
                        + " C "
                        + MarketService.fmt(fr.c[hoverI] / Coin.ORE_VALUE[ore])
                        + "  "
                        + when;
                int iw = Math.min((int)plotW - 2, Math.round(font.width(info) * 0.5F) + 4);
                g.fill(x + 1, y + 1, x + 1 + iw, y + 8, -535817964);
                small(g, font, info, x + 3, y + 2.5F, -1381137, iw - 3);
            }
        }
    }

    static String agoText(long seconds) {
        if (seconds < 60L) {
            return seconds + "с";
        } else {
            return seconds < 3600L ? seconds / 60L + "м" : seconds / 3600L + "ч " + seconds % 3600L / 60L + "м";
        }
    }

    private static void line(GuiGraphics g, int w, DoubleUnaryOperator py, double price, int color, float ss, List<float[]> labels, int kind) {
        int yy = (int)Math.round(py.applyAsDouble(price));
        dashed(g, 0, w, yy, color, ss);
        labels.add(new float[]{yy, kind});
    }

    private static void marker(GuiGraphics g, MarketChart.Frame fr, DoubleUnaryOperator xs, DoubleUnaryOperator py, double price, long sec, int color, float ss) {
        if (sec > 0L) {
            long k = Math.floorDiv((long)sec, (long)fr.tf);
            int i = (int)(k - fr.k0);
            if (i >= 0 && i < fr.n) {
                int cx = (int)Math.round(xs.applyAsDouble((k + 0.5) * fr.tf));
                int cy = (int)Math.round(py.applyAsDouble(price));
                int r = Math.max(2, Math.round(ss * 1.6F));
                disc(g, cx, cy, r + Math.max(1, Math.round(ss * 0.6F)), -15724268);
                disc(g, cx, cy, r, color);
            }
        }
    }

    private static void dashed(GuiGraphics g, int x0, int x1, int y, int color, float ss) {
        int dash = Math.max(2, Math.round(3.0F * ss));

        for (int x = x0; x < x1; x += dash * 2) {
            g.fill(x, y, Math.min(x + dash, x1), y + 1, color);
        }
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int)Math.floor(Math.sqrt(Math.max(0, r * r - dy * dy)));
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    static void small(GuiGraphics g, Font font, String s, float x, float y, int color, float maxW) {
        small(g, font, s, x, y, color, maxW, 0.5F);
    }

    static void small(GuiGraphics g, Font font, String s, float x, float y, int color, float maxW, float scale) {
        float k = Math.min(scale, maxW / Math.max(1, font.width(s)));
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(k, k);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popMatrix();
    }

    @Environment(EnvType.CLIENT)
    static final class Frame {
        double[] o;
        double[] h;
        double[] l;
        double[] c;
        double[] v;
        long k0;
        double u;
        int tf;
        double head;
        boolean headUp;
        int n;
    }
}

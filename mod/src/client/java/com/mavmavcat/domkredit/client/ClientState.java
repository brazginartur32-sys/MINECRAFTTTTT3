package com.mavmavcat.domkredit.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mavmavcat.domkredit.net.ActionPayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

@Environment(EnvType.CLIENT)
public final class ClientState {
    public static JsonObject data = new JsonObject();
    public static JsonObject status = new JsonObject();
    public static int[] coverage = new int[0];
    public static long coverageAtMs;
    public static JsonObject market = new JsonObject();
    public static long marketAtMs;
    private static final double MIN_LEAD = 1.5;
    private static final double MAX_LEAD = 3.0;
    private static final double BRAKE = 0.35;
    private static final int TAPE = 12;
    private static double[][] tapeT = new double[0][];
    private static double[][] tapeP = new double[0][];
    private static int[] tapeN = new int[0];
    private static long latestSec = -1L;
    private static long latestAtMs;
    private static double secMs = 1000.0;
    private static double jitMs = 30.0;
    /** Раз во сколько секунд рынка приходят котировки: при слабой связи реже, и запас нужен больше. */
    private static double gapSec = 1.0;
    private static double clock = Double.NaN;
    private static long clockNs;
    private static double rate = 1.0;
    private static double brake = 1.0;
    private static int flatSeconds;
    private static final Map<String, JsonObject> CANDLES = new HashMap<>();
    public static JsonArray news = new JsonArray();
    public static int newsVersion;
    public static long syncedAt;
    public static String toast;
    public static long toastUntil;
    private static int[] foodCart = new int[0];
    public static final List<int[]> FURN_CART = new ArrayList<>();
    public static boolean furnCartSent;
    public static boolean foodCartSent;
    public static int marketPackets;

    private ClientState() {
    }

    public static int[] foodCart(int size) {
        if (foodCart.length != size) {
            foodCart = Arrays.copyOf(foodCart, size);
        }

        return foodCart;
    }

    public static void furnCartAdd(int product, int variant, int qty, int max) {
        for (int[] l : FURN_CART) {
            if (l[0] == product && l[1] == variant) {
                l[2] = Math.min(max, l[2] + qty);
                return;
            }
        }

        FURN_CART.add(new int[]{product, variant, Math.min(max, qty)});
    }

    public static int furnCartCount() {
        int n = 0;

        for (int[] l : FURN_CART) {
            n += l[2];
        }

        return n;
    }

    public static void accept(String json) {
        data = JsonParser.parseString(json).getAsJsonObject();
        syncedAt = gameTime();
        if (data.has("toast")) {
            toast = data.get("toast").getAsString();
            toastUntil = System.currentTimeMillis() + 4500L;
            if (furnCartSent) {
                furnCartSent = false;
                if (toast.startsWith("Заказ оформлен")) {
                    FURN_CART.clear();
                }
            }

            if (foodCartSent) {
                foodCartSent = false;
                if (toast.startsWith("Заказ принят")) {
                    Arrays.fill(foodCart, 0);
                }
            }
        }
    }

    public static void acceptStatus(String json) {
        status = JsonParser.parseString(json).getAsJsonObject();
        if (status.has("map") && status.get("map").isJsonArray()) {
            JsonArray m = status.getAsJsonArray("map");
            coverage = new int[m.size()];

            for (int i = 0; i < coverage.length; i++) {
                coverage[i] = m.get(i).getAsInt();
            }

            coverageAtMs = System.currentTimeMillis();
        }
    }

    private static int si(String key, int def) {
        return status.has(key) ? status.get(key).getAsInt() : def;
    }

    public static int battery() {
        return si("b", -1);
    }

    public static int signal() {
        return si("s", 3);
    }

    public static boolean statusFlag(String key) {
        return status.has(key) && status.get(key).getAsBoolean();
    }

    public static String statusText(String key) {
        return status.has(key) ? status.get(key).getAsString() : "";
    }

    public static long statusLong(String key, long def) {
        return status.has(key) ? status.get(key).getAsLong() : def;
    }

    public static boolean phoneDead() {
        return battery() == 0;
    }

    public static void reset() {
        data = new JsonObject();
        status = new JsonObject();
        coverage = new int[0];
        market = new JsonObject();
        marketAtMs = 0L;
        tapeT = new double[0][];
        tapeP = new double[0][];
        tapeN = new int[0];
        latestSec = -1L;
        secMs = 1000.0;
        jitMs = 30.0;
        gapSec = 1.0;
        clock = Double.NaN;
        rate = 1.0;
        brake = 1.0;
        CANDLES.clear();
        news = new JsonArray();
        newsVersion = 0;
        toast = null;
        Arrays.fill(foodCart, 0);
        FURN_CART.clear();
        furnCartSent = false;
        foodCartSent = false;
    }

    public static void acceptMarket(String json) {
        marketPackets++;
        JsonObject m = JsonParser.parseString(json).getAsJsonObject();
        long now = System.currentTimeMillis();
        long sec = m.has("sec") ? m.get("sec").getAsLong() : -1L;
        if (sec > latestSec) {
            if (latestSec >= 0L && sec - latestSec <= 10L) {
                gapSec += (sec - latestSec - gapSec) * 0.3;
                double per = (double)(now - latestAtMs) / (sec - latestSec);
                if (per < 5000.0) {
                    jitMs = jitMs + (Math.abs(per - secMs) - jitMs) * 0.1;
                    secMs = Math.max(600.0, Math.min(3000.0, secMs + (per - secMs) * 0.1));
                }
            }

            latestSec = sec;
            latestAtMs = now;
            marketAtMs = now;
        }

        if (m.has("coins") && m.get("coins").isJsonArray()) {
            JsonArray coins = m.getAsJsonArray("coins");
            if (tapeN.length != coins.size()) {
                tapeT = new double[coins.size()][12];
                tapeP = new double[coins.size()][12];
                tapeN = new int[coins.size()];
            }

            for (int i = 0; i < coins.size(); i++) {
                JsonObject c = coins.get(i).getAsJsonObject();
                if (c.has("p") && sec >= 0L) {
                    tape(i, sec, c.get("p").getAsDouble());
                }
            }
        }

        if (m.has("candles") && m.has("coin") && m.has("tf")) {
            CANDLES.put(m.get("coin").getAsInt() + "/" + m.get("tf").getAsInt(), m);
        }

        market = m;
        if (m.has("news") && m.get("news").isJsonArray()) {
            news = m.getAsJsonArray("news");
            newsVersion = m.has("nv") ? m.get("nv").getAsInt() : newsVersion;
        }

        if (m.has("toast")) {
            toast = m.get("toast").getAsString();
            toastUntil = now + 4500L;
        }
    }

    private static void tape(int coin, long sec, double price) {
        double[] t = tapeT[coin];
        double[] p = tapeP[coin];
        int n = tapeN[coin];
        if (n > 0 && t[n - 1] == sec) {
            p[n - 1] = price;
        } else if (n <= 0 || !(t[n - 1] > sec)) {
            if (n > 0 && p[n - 1] == price) {
                flatSeconds++;
            }

            if (n == 12) {
                System.arraycopy(t, 1, t, 0, 11);
                System.arraycopy(p, 1, p, 0, 11);
                n--;
            }

            t[n] = sec;
            p[n] = price;
            tapeN[coin] = n + 1;
        }
    }

    public static double displaySec() {
        if (latestSec < 0L) {
            return Double.NaN;
        }

        long ns = System.nanoTime();
        double lead = lead();
        double since = Math.min((System.currentTimeMillis() - latestAtMs) / secMs, 1.0 + lead);
        double target = latestSec + since - lead;
        if (!Double.isNaN(clock) && !(Math.abs(target - clock) > 4.0)) {
            double dt = Math.min(1.0, Math.max(0.0, (ns - clockNs) / 1.0E9));
            int parts = Math.max(1, (int)Math.ceil(dt / 0.05));
            double h = dt / parts;

            for (int i = 0; i < parts; i++) {
                double want = 1000.0 / secMs * (1.0 + Math.max(-0.35, Math.min(0.35, (target - clock) * 0.6)));
                rate = rate + (want - rate) * Math.min(1.0, h / 0.3);
                double x = Math.max(0.0, Math.min(1.0, (latestSec - clock) / 0.35));
                double b = x * x * (3.0 - 2.0 * x);
                brake = b < brake ? b : brake + (b - brake) * Math.min(1.0, h / 0.25);
                clock = Math.min(clock + rate * brake * h, latestSec);
            }
        } else {
            clock = Math.min(target, latestSec);
            rate = 1000.0 / secMs;
            brake = 1.0;
        }

        clockNs = ns;
        return clock;
    }

    private static double lead() {
        return Math.max(1.15, Math.min(3.5, 0.15 + gapSec + 2.0 * jitMs / secMs));
    }

    public static String clockInfo() {
        return String.format(Locale.ROOT, "секунда рынка %.0f мс, разброс %.0f мс, запас %.2f с, ровных секунд в ленте %d", secMs, jitMs, lead(), flatSeconds);
    }

    public static double priceAt(int coin, double t) {
        if (coin >= 0 && coin < tapeN.length && tapeN[coin] != 0) {
            double[] x = tapeT[coin];
            double[] y = tapeP[coin];
            int n = tapeN[coin];
            if (n == 1 || t <= x[0]) {
                return y[0];
            }

            if (t >= x[n - 1]) {
                return y[n - 1];
            }

            int i = 0;

            while (i < n - 2 && t >= x[i + 1]) {
                i++;
            }

            double h = x[i + 1] - x[i];
            double m0 = tangent(x, y, n, i);
            double m1 = tangent(x, y, n, i + 1);
            double u = (t - x[i]) / h;
            double u2 = u * u;
            double u3 = u2 * u;
            return (2.0 * u3 - 3.0 * u2 + 1.0) * y[i] + (u3 - 2.0 * u2 + u) * h * m0 + (-2.0 * u3 + 3.0 * u2) * y[i + 1] + (u3 - u2) * h * m1;
        } else {
            return Double.NaN;
        }
    }

    private static double tangent(double[] x, double[] y, int n, int k) {
        double left = k > 0 ? (y[k] - y[k - 1]) / (x[k] - x[k - 1]) : Double.NaN;
        double right = k < n - 1 ? (y[k + 1] - y[k]) / (x[k + 1] - x[k]) : Double.NaN;
        if (Double.isNaN(left)) {
            return right;
        }

        if (Double.isNaN(right)) {
            return left;
        }

        if (left * right <= 0.0) {
            return 0.0;
        }

        double m = (left + right) / 2.0;
        double lim = 3.0 * Math.min(Math.abs(left), Math.abs(right));
        return Math.signum(m) * Math.min(Math.abs(m), lim);
    }

    public static double tapeStart(int coin) {
        return coin >= 0 && coin < tapeN.length && tapeN[coin] != 0 ? tapeT[coin][0] : Double.MAX_VALUE;
    }

    public static double headPrice(int coin) {
        return priceAt(coin, displaySec());
    }

    public static JsonObject candles(int coin, int tf, int tfSec) {
        JsonObject m = CANDLES.get(coin + "/" + tf);
        if (m != null && m.has("sec")) {
            long age = latestSec - m.get("sec").getAsLong();
            return age <= Math.max(10, tfSec - 1) ? m : null;
        } else {
            return null;
        }
    }

    public static String candlesWhy(int coin, int tf) {
        JsonObject m = CANDLES.get(coin + "/" + tf);
        return m != null && m.has("sec") ? "возраст " + (latestSec - m.get("sec").getAsLong()) + " с" : "нет";
    }

    public static long gameTime() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0L : (long)com.mavmavcat.domkredit.metro.MetroClock.now(mc.level.getGameTime());
    }

    public static long elapsed() {
        return Math.max(0L, gameTime() - syncedAt);
    }

    public static void send(String action, int a, int b, int c, boolean flag) {
        send(action, a, b, c, 0, flag);
    }

    public static void send(String action, int a, int b, int c, int d, boolean flag) {
        ClientPlayNetworking.send(new ActionPayload(action, a, b, c, d, flag));
    }
}

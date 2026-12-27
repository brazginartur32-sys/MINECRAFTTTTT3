package com.mavmavcat.domkredit.market;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class MarketData extends SavedData {
    public static final Codec<MarketData> CODEC = CompoundTag.CODEC.xmap(MarketData::fromTag, MarketData::toTag);
    public static final SavedDataType<MarketData> TYPE = new SavedDataType<>("domkredit_market", MarketData::new, CODEC, null);
    public static final long START_SEC = 200000L;
    public static final int MAX_NEWS = 40;
    public long sec = 200000L;
    public double[] global = new double[4];
    public final Map<String, double[]> coins = new HashMap<>();
    public final Map<String, MarketHistory> history = new HashMap<>();
    public final List<MarketNews.News> news = new ArrayList<>();
    public final List<Whale> whales = Whale.roster();
    public final Map<UUID, MarketData.Account> accounts = new HashMap<>();
    public int nextId = 1;
    public static final int VERSION = 3;
    private static final double RATE_SHIFT = 0.6;

    public static MarketData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public double[] state(Coin c) {
        double[] s = this.coins.get(c.ticker);
        if (s == null || s.length != 11) {
            s = PriceModel.upgrade(c, s);
            this.coins.put(c.ticker, s);
            this.setDirty();
        }

        return s;
    }

    public MarketData.Account account(UUID id) {
        return this.accounts.computeIfAbsent(id, k -> {
            this.setDirty();
            return new MarketData.Account();
        });
    }

    public void addNews(MarketNews.News n) {
        this.news.add(0, n);

        while (this.news.size() > 40) {
            this.news.remove(this.news.size() - 1);
        }

        this.setDirty();
    }

    private static double[] longsToDoubles(long[] a) {
        double[] out = new double[a.length];

        for (int i = 0; i < a.length; i++) {
            out[i] = Double.longBitsToDouble(a[i]);
        }

        return out;
    }

    private static long[] doublesToLongs(double[] a) {
        long[] out = new long[a.length];

        for (int i = 0; i < a.length; i++) {
            out[i] = Double.doubleToRawLongBits(a[i]);
        }

        return out;
    }

    private static MarketData fromTag(CompoundTag tag) {
        MarketData d = new MarketData();
        d.nextId = tag.getIntOr("nextId", 1);
        d.sec = tag.getLongOr("sec", 200000L);
        tag.getLongArray("global").ifPresent(g -> {
            if (g.length == 4) {
                d.global = longsToDoubles(g);
            }
        });
        CompoundTag c = tag.getCompoundOrEmpty("coins");

        for (String k : c.keySet()) {
            CompoundTag ct = c.getCompoundOrEmpty(k);
            Optional<long[]> state = ct.getLongArray("s");
            if (state.isPresent()) {
                d.coins.put(k, longsToDoubles(state.get()));
            } else {
                d.coins.put(k, new double[]{ct.getDoubleOr("price", 0.0)});
            }

            int[][] minutes = new int[4][];
            String[] keys = new String[]{"mc", "mh", "ml", "mv"};
            boolean ok = true;

            for (int i = 0; i < 4; i++) {
                Optional<int[]> arr = ct.getIntArray(keys[i]);
                if (arr.isEmpty()) {
                    ok = false;
                    break;
                }

                minutes[i] = arr.get();
            }

            MarketHistory h = ok ? MarketHistory.importMinutes(minutes) : null;
            if (h != null) {
                Optional<int[]> sc = ct.getIntArray("sc");
                Optional<int[]> sv = ct.getIntArray("sv");
                Optional<int[]> sh = ct.getIntArray("sh");
                Optional<int[]> sl = ct.getIntArray("sl");
                if (sc.isPresent() && sv.isPresent()) {
                    h.importSeconds(
                        d.sec, sh.isPresent() && sl.isPresent() ? new int[][]{sc.get(), sv.get(), sh.get(), sl.get()} : new int[][]{sc.get(), sv.get()}
                    );
                }

                d.history.put(k, h);
            }
        }

        for (Tag x : tag.getListOrEmpty("news")) {
            if (x instanceof CompoundTag n) {
                d.news
                    .add(
                        new MarketNews.News(
                            n.getLongOr("t", d.sec), n.getStringOr("c", ""), n.getStringOr("cat", "Рынок"), n.getStringOr("text", ""), n.getDoubleOr("e", 0.0)
                        )
                    );
            }
        }

        CompoundTag acc = tag.getCompoundOrEmpty("accounts");

        for (String k : acc.keySet()) {
            try {
                d.accounts.put(UUID.fromString(k), MarketData.Account.load(acc.getCompoundOrEmpty(k)));
            } catch (IllegalArgumentException var15) {
            }
        }

        CompoundTag wt = tag.getCompoundOrEmpty("whales");

        for (Whale w : d.whales) {
            if (wt.contains(w.name)) {
                w.load(wt.getCompoundOrEmpty(w.name));
            }
        }

        int ver = tag.getIntOr("ver", 1);
        if (ver < 2 && !tag.getCompoundOrEmpty("coins").isEmpty()) {
            d.migrateOreRates();
        }

        if (ver < 3 && !tag.getCompoundOrEmpty("coins").isEmpty()) {
            d.migrateOreRatesV3();
        }

        return d;
    }

    public static MarketData debugReload(MarketData d, int ver) {
        CompoundTag t = d.toTag();
        t.putInt("ver", ver);
        return fromTag(t);
    }

    private void migrateOreRatesV3() {
        for (MarketData.Account a : this.accounts.values()) {
            for (MarketData.Position p : a.positions) {
                if (p.ore >= 0 && p.ore < Coin.V2_ORE_VALUE.length) {
                    p.size = p.size * (Coin.ORE_VALUE[p.ore] / Coin.V2_ORE_VALUE[p.ore]);
                }
            }
        }

        this.setDirty();
    }

    private void migrateOreRates() {
        double log = Math.log(0.6);

        for (Entry<String, double[]> e : this.coins.entrySet()) {
            double[] s = e.getValue();
            if (s.length == 11) {
                s[0] += log;
                s[1] += log;
            } else if (s.length > 0) {
                s[0] *= 0.6;
            }
        }

        for (MarketHistory h : this.history.values()) {
            h.scalePrices(0.6);
        }

        for (MarketData.Account a : this.accounts.values()) {
            a.realized *= 0.6;

            for (MarketData.Position p : a.positions) {
                p.entry *= 0.6;
                if (p.ore < Coin.OLD_ORE_VALUE.length) {
                    p.size = p.size * (Coin.V2_ORE_VALUE[p.ore] / (0.6 * Coin.OLD_ORE_VALUE[p.ore]));
                } else {
                    p.size /= 0.6;
                }
            }
        }

        this.setDirty();
    }

    private CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("ver", 3);
        tag.putInt("nextId", this.nextId);
        tag.putLong("sec", this.sec);
        tag.putLongArray("global", doublesToLongs(this.global));
        CompoundTag c = new CompoundTag();
        this.coins.forEach((k, v) -> {
            CompoundTag ct = new CompoundTag();
            ct.putLongArray("s", doublesToLongs(v));
            MarketHistory h = this.history.get(k);
            if (h != null && h.minutesReady) {
                int[][] m = h.exportMinutes();
                ct.putIntArray("mc", m[0]);
                ct.putIntArray("mh", m[1]);
                ct.putIntArray("ml", m[2]);
                ct.putIntArray("mv", m[3]);
                if (h.secondsReady) {
                    int[][] sec = h.exportSeconds();
                    ct.putIntArray("sc", sec[0]);
                    ct.putIntArray("sv", sec[1]);
                    ct.putIntArray("sh", sec[2]);
                    ct.putIntArray("sl", sec[3]);
                }
            }

            c.put(k, ct);
        });
        tag.put("coins", c);
        ListTag nl = new ListTag();

        for (MarketNews.News n : this.news) {
            CompoundTag nt = new CompoundTag();
            nt.putLong("t", n.sec());
            nt.putString("c", n.coin());
            nt.putString("cat", n.category());
            nt.putString("text", n.text());
            nt.putDouble("e", n.effect());
            nl.add(nt);
        }

        tag.put("news", nl);
        CompoundTag acc = new CompoundTag();
        this.accounts.forEach((k, v) -> acc.put(k.toString(), v.save()));
        tag.put("accounts", acc);
        CompoundTag wt = new CompoundTag();

        for (Whale w : this.whales) {
            wt.put(w.name, w.save());
        }

        tag.put("whales", wt);
        return tag;
    }

    public static class Account {
        public final double[] balance = new double[Coin.ORES];
        public final Map<String, Double> holdings = new HashMap<>();
        public final Map<String, Double> avgEntry = new HashMap<>();
        public final Map<String, Long> lastBuy = new HashMap<>();
        public final Map<String, double[]> spotOrders = new HashMap<>();
        public final List<MarketData.Position> positions = new ArrayList<>();
        public final Map<String, Double> selfImpact = new HashMap<>();
        public final List<String> history = new ArrayList<>();
        public double realized;

        public double hold(Coin c) {
            return this.holdings.getOrDefault(c.ticker, 0.0);
        }

        public void log(String line) {
            this.history.add(0, line);

            while (this.history.size() > 12) {
                this.history.remove(this.history.size() - 1);
            }
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();

            for (int i = 0; i < Coin.ORES; i++) {
                t.putDouble("b" + i, this.balance[i]);
            }

            CompoundTag ae = new CompoundTag();
            this.avgEntry.forEach((k, v) -> {
                if (Double.isFinite(v)) {
                    ae.putDouble(k, v);
                }
            });
            t.put("entry", ae);
            CompoundTag lb = new CompoundTag();
            this.lastBuy.forEach(lb::putLong);
            t.put("lastBuy", lb);
            CompoundTag so = new CompoundTag();
            this.spotOrders.forEach((k, v) -> so.putLongArray(k, new long[]{Double.doubleToRawLongBits(v[0]), Double.doubleToRawLongBits(v[1]), (long)v[2]}));
            t.put("spotOrders", so);
            CompoundTag si = new CompoundTag();
            this.selfImpact.forEach((k, v) -> {
                if (Double.isFinite(v)) {
                    si.putDouble(k, v);
                }
            });
            t.put("selfImpact", si);
            CompoundTag h = new CompoundTag();
            this.holdings.forEach((k, v) -> {
                if (v > 1.0E-12) {
                    h.putDouble(k, v);
                }
            });
            t.put("hold", h);
            ListTag pl = new ListTag();

            for (MarketData.Position p : this.positions) {
                pl.add(p.save());
            }

            t.put("pos", pl);
            ListTag hl = new ListTag();

            for (String s : this.history) {
                hl.add(StringTag.valueOf(s));
            }

            t.put("hist", hl);
            t.putDouble("realized", this.realized);
            return t;
        }

        static MarketData.Account load(CompoundTag t) {
            MarketData.Account a = new MarketData.Account();
            CompoundTag ae = t.getCompoundOrEmpty("entry");

            for (String k : ae.keySet()) {
                a.avgEntry.put(k, ae.getDoubleOr(k, 0.0));
            }

            CompoundTag lb = t.getCompoundOrEmpty("lastBuy");

            for (String k : lb.keySet()) {
                a.lastBuy.put(k, lb.getLongOr(k, 0L));
            }

            CompoundTag si = t.getCompoundOrEmpty("selfImpact");

            for (String k : si.keySet()) {
                a.selfImpact.put(k, si.getDoubleOr(k, 0.0));
            }

            CompoundTag so = t.getCompoundOrEmpty("spotOrders");

            for (String k : so.keySet()) {
                so.getLongArray(k).ifPresent(v -> {
                    if (v.length == 3) {
                        a.spotOrders.put(k, new double[]{Double.longBitsToDouble(v[0]), Double.longBitsToDouble(v[1]), v[2]});
                    }
                });
            }

            for (int i = 0; i < Coin.ORES; i++) {
                double b = t.getDoubleOr("b" + i, 0.0);
                a.balance[i] = Double.isFinite(b) ? Math.max(0.0, b) : 0.0;
            }

            CompoundTag h = t.getCompoundOrEmpty("hold");

            for (String k : h.keySet()) {
                double v = h.getDoubleOr(k, 0.0);
                if (v > 0.0 && Double.isFinite(v)) {
                    a.holdings.put(k, v);
                }
            }

            for (Tag x : t.getListOrEmpty("pos")) {
                if (x instanceof CompoundTag c) {
                    a.positions.add(MarketData.Position.load(c));
                }
            }

            for (Tag x : t.getListOrEmpty("hist")) {
                x.asString().ifPresent(a.history::add);
            }

            a.realized = t.getDoubleOr("realized", 0.0);
            return a;
        }
    }

    public static class Position {
        public int id;
        public String coin;
        public boolean isLong;
        public int leverage;
        public int ore;
        public double margin;
        public double entry;
        public double size;
        public double tp;
        public double sl;
        public long openSec;

        public double pnl(double price) {
            return this.size * (price - this.entry) * (this.isLong ? 1 : -1) / Coin.ORE_VALUE[this.ore];
        }

        public double liqPrice() {
            double move = 0.9 / this.leverage;
            return this.isLong ? this.entry * (1.0 - move) : this.entry * (1.0 + move);
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("id", this.id);
            t.putString("coin", this.coin);
            t.putBoolean("long", this.isLong);
            t.putInt("lev", this.leverage);
            t.putInt("ore", this.ore);
            t.putDouble("margin", this.margin);
            t.putDouble("entry", this.entry);
            t.putDouble("size", this.size);
            t.putDouble("tp", this.tp);
            t.putDouble("sl", this.sl);
            t.putLong("open", this.openSec);
            return t;
        }

        static MarketData.Position load(CompoundTag t) {
            MarketData.Position p = new MarketData.Position();
            p.id = t.getIntOr("id", 0);
            p.coin = t.getStringOr("coin", "BALM");
            p.isLong = t.getBooleanOr("long", true);
            p.leverage = Math.max(1, t.getIntOr("lev", 1));
            p.ore = Math.max(0, Math.min(Coin.ORES - 1, t.getIntOr("ore", 2)));
            p.margin = t.getDoubleOr("margin", 0.0);
            p.entry = t.getDoubleOr("entry", 1.0);
            p.size = t.getDoubleOr("size", 0.0);
            p.tp = t.getDoubleOr("tp", 0.0);
            p.sl = t.getDoubleOr("sl", 0.0);
            p.openSec = t.getLongOr("open", 0L);
            return p;
        }
    }
}

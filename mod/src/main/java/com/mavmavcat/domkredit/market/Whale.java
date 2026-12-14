package com.mavmavcat.domkredit.market;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;

public final class Whale {
    public final String name;
    public final Whale.Style style;
    public final double startCash;
    public double cash;
    public double realized;
    public int trades;
    public long nextThink;
    public long lastNews = -1L;
    public long cooldownUntil;
    public final Map<String, Whale.Pos> pos = new LinkedHashMap<>();

    public Whale(String name, Whale.Style style, double cash) {
        this.name = name;
        this.style = style;
        this.startCash = cash;
        this.cash = cash;
    }

    public static List<Whale> roster() {
        List<Whale> out = new ArrayList<>();
        out.add(new Whale("Пан Грицько", Whale.Style.NEWS, 1200.0));
        out.add(new Whale("Вероника Тренд", Whale.Style.TREND, 1600.0));
        out.add(new Whale("Аркадий Изумрудов", Whale.Style.VALUE, 1800.0));
        out.add(new Whale("Мем-Боря", Whale.Style.MEME, 600.0));
        out.add(new Whale("Сэр Скептик", Whale.Style.FADE, 1400.0));
        return out;
    }

    public String label() {
        return this.name + " (" + this.style.title + ")";
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putDouble("cash", this.cash);
        t.putDouble("realized", this.realized);
        t.putInt("trades", this.trades);
        t.putLong("lastNews", this.lastNews);
        CompoundTag ps = new CompoundTag();
        this.pos.forEach((k, p) -> {
            CompoundTag pt = new CompoundTag();
            pt.putDouble("qty", p.qty);
            pt.putDouble("entry", p.entry);
            pt.putLong("opened", p.opened);
            pt.putDouble("stake", p.stake);
            ps.put(k, pt);
        });
        t.put("pos", ps);
        return t;
    }

    void load(CompoundTag t) {
        double c = t.getDoubleOr("cash", this.startCash);
        this.cash = Double.isFinite(c) ? c : this.startCash;
        this.realized = t.getDoubleOr("realized", 0.0);
        this.trades = t.getIntOr("trades", 0);
        this.lastNews = t.getLongOr("lastNews", -1L);
        CompoundTag ps = t.getCompoundOrEmpty("pos");

        for (String k : ps.keySet()) {
            CompoundTag pt = ps.getCompoundOrEmpty(k);
            Whale.Pos p = new Whale.Pos();
            p.qty = pt.getDoubleOr("qty", 0.0);
            p.entry = pt.getDoubleOr("entry", 0.0);
            p.opened = pt.getLongOr("opened", 0L);
            p.stake = pt.getDoubleOr("stake", 0.0);
            if (Coin.byTicker(k) != null && p.qty != 0.0 && p.entry > 0.0 && Double.isFinite(p.qty)) {
                this.pos.put(k, p);
            }
        }
    }

    public static final class Pos {
        public double qty;
        public double entry;
        public long opened;
        public double stake;
    }

    public enum Style {
        NEWS("новостник", 0.06, 1.0, 1.5, 1500),
        TREND("трендовик", 0.06, 0.8, 2.5, 3600),
        VALUE("охотник за скидками", 0.07, 1.5, 2.0, 10800),
        MEME("мем-лорд", 0.1, 0.6, 1.0, 1200),
        FADE("контрарианец", 0.05, 0.8, 0.8, 1200);

        public final String title;
        public final double stake;
        public final double stop;
        public final double take;
        public final int maxHold;

        Style(String title, double stake, double stop, double take, int maxHold) {
            this.title = title;
            this.stake = stake;
            this.stop = stop;
            this.take = take;
            this.maxHold = maxHold;
        }
    }
}

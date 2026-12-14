package com.mavmavcat.domkredit.market;

import java.util.ArrayList;
import java.util.List;
import java.util.Map.Entry;
import java.util.random.RandomGenerator;

public final class WhaleBrain {
    static final double DIAMOND = 48.0;
    static final int MAX_POSITIONS = 2;
    static final double MAX_STAKE = 150.0;
    static final double MIN_STAKE = 20.0;

    private WhaleBrain() {
    }

    public static boolean meme(Coin c) {
        return c.jumpChance > 0.0;
    }

    static double momentum(WhaleBrain.MarketView m, Coin c, int seconds) {
        double past = m.priceAgo(c, seconds);
        double now = m.price(c);
        return past > 0.0 && now > 0.0 ? Math.log(now / past) : 0.0;
    }

    public static void think(Whale w, WhaleBrain.MarketView m) {
        long now = m.sec();
        if (now >= w.nextThink) {
            RandomGenerator r = m.rng();
            w.nextThink = now + 15L + r.nextInt(16);
            if (w.cash < w.startCash) {
                w.cash = Math.min(w.startCash, Math.max(0.0, w.cash) + w.startCash * 2.0E-4);
            }

            manage(w, m);
            readNews(w, m);
            if (r.nextDouble() < 0.1) {
                scan(w, m);
            }
        }
    }

    private static void manage(Whale w, WhaleBrain.MarketView m) {
        for (Entry<String, Whale.Pos> e : new ArrayList<>(w.pos.entrySet())) {
            Coin c = Coin.byTicker(e.getKey());
            if (c == null) {
                w.pos.remove(e.getKey());
            } else {
                Whale.Pos p = e.getValue();
                double side = Math.signum(p.qty);
                double ret = (m.price(c) / p.entry - 1.0) * side;
                double stop = w.style.stop * c.hourVol;
                double take = w.style.take * c.hourVol;
                String why = null;
                if (ret <= -stop) {
                    why = "стоп-лосс";
                } else if (ret >= take) {
                    why = "фиксирует прибыль";
                } else if (m.sec() - p.opened > w.style.maxHold) {
                    why = "закрывает позицию: идея не сработала";
                } else if (w.style == Whale.Style.TREND && momentum(m, c, 300) * side < -0.25 * c.hourVol) {
                    why = "тренд сломался — выходит";
                } else if (w.style == Whale.Style.FADE && ret >= take * 0.6 && momentum(m, c, 120) * side < 0.0) {
                    why = "откат случился — забирает прибыль";
                }

                if (why != null) {
                    close(w, m, c, why);
                }
            }
        }
    }

    static void close(Whale w, WhaleBrain.MarketView m, Coin c, String why) {
        Whale.Pos p = w.pos.remove(c.ticker);
        if (p != null) {
            double value = Math.abs(p.qty) * m.price(c) / 48.0;
            double px = m.execute(w, c, value, p.qty > 0.0 ? -1 : 1, why);
            double pnl = p.qty * (px - p.entry) / 48.0;
            w.cash = Math.max(0.0, w.cash + p.stake + pnl);
            w.realized += pnl;
            w.trades++;
        }
    }

    static boolean open(Whale w, WhaleBrain.MarketView m, Coin c, int dir, double confidence, String why) {
        if (c != null && !c.stable() && dir != 0 && m.sec() >= w.cooldownUntil) {
            Whale.Pos cur = w.pos.get(c.ticker);
            if (cur != null) {
                if (Math.signum(cur.qty) == dir) {
                    return false;
                }

                close(w, m, c, "передумал и разворачивается");
            }

            if (w.pos.size() >= 2) {
                return false;
            }

            double conf = Math.max(0.0, Math.min(1.0, confidence));
            double stake = Math.min(Math.min(150.0, PriceModel.stakeFor(c, 0.4 * c.hourVol)), w.cash * w.style.stake * (0.6 + 0.8 * conf));
            if (stake < 20.0) {
                return false;
            }

            double px = m.execute(w, c, stake, dir, why);
            Whale.Pos p = new Whale.Pos();
            p.qty = dir * stake * 48.0 / px;
            p.entry = px;
            p.opened = m.sec();
            p.stake = stake;
            w.cash -= stake;
            w.pos.put(c.ticker, p);
            w.trades++;
            w.cooldownUntil = m.sec() + 720L + m.rng().nextInt(1081);
            return true;
        } else {
            return false;
        }
    }

    private static void readNews(Whale w, WhaleBrain.MarketView m) {
        List<MarketNews.News> list = new ArrayList<>(m.news());
        long newest = list.isEmpty() ? w.lastNews : list.get(0).sec();
        if (w.lastNews < 0L) {
            w.lastNews = newest;
        } else {
            for (int i = list.size() - 1; i >= 0; i--) {
                MarketNews.News n = list.get(i);
                if (n.sec() > w.lastNews && !n.text().contains(w.name)) {
                    react(w, m, n);
                }
            }

            w.lastNews = Math.max(w.lastNews, newest);
        }
    }

    private static void react(Whale w, WhaleBrain.MarketView m, MarketNews.News n) {
        RandomGenerator r = m.rng();
        Coin c = n.coin().isEmpty() ? null : Coin.byTicker(n.coin());
        int mood = MarketNews.mood(n);
        double mag = Math.abs(n.effect());
        boolean whales = n.category().equals("Киты");
        boolean rumor = n.category().equals("Слухи");
        boolean analytics = n.category().equals("Аналитика");
        if (mood != 0) {
            switch (w.style) {
                case NEWS:
                    if (whales) {
                        return;
                    }

                    if (c == null) {
                        if (r.nextDouble() < 0.15) {
                            open(w, m, r.nextBoolean() ? Coin.BALM : Coin.BLOCK, mood, 0.4, mood > 0 ? "рынок растёт — покупает" : "рынок падает — шортит");
                        }

                        return;
                    }

                    double conf = analytics ? 0.3 : Math.min(1.0, mag / 12.0);
                    double prob = rumor ? 0.08 : (analytics ? 0.12 : 0.15 + 0.35 * conf);
                    if (r.nextDouble() < prob) {
                        open(w, m, c, mood, conf, mood > 0 ? "хорошие новости — покупает" : "плохие новости — продаёт");
                    }
                    break;
                case FADE:
                    if (c == null) {
                        return;
                    }

                    if (whales && mag >= 3.0 && r.nextDouble() < 0.45 || rumor && r.nextDouble() < 0.15) {
                        open(w, m, c, -mood, Math.min(1.0, mag / 15.0), mood > 0 ? "не верит росту — шортит" : "выкупает панику");
                    }
                    break;
                case VALUE:
                    if (c == null || mood > 0 || meme(c)) {
                        return;
                    }

                    if (m.price(c) < c.basePrice * 0.9 && r.nextDouble() < 0.3) {
                        open(w, m, c, 1, 0.6, "паника, но монета дешёвая — покупает");
                    }
                    break;
                case MEME:
                    if (c == null || !meme(c)) {
                        return;
                    }

                    Whale.Pos p = w.pos.get(c.ticker);
                    if (mood < 0 && p != null && p.qty > 0.0) {
                        close(w, m, c, "сливает, пока не поздно");
                    } else if (mood > 0 && r.nextDouble() < 0.35) {
                        open(w, m, c, 1, Math.min(1.0, mag / 20.0), "в погоне за пампом");
                    }
                    break;
                case TREND:
                    if (c == null || !analytics) {
                        return;
                    }

                    double mom = momentum(m, c, 900);
                    if (Math.signum(mom) == mood && Math.abs(mom) > 0.3 * c.hourVol && r.nextDouble() < 0.25) {
                        open(w, m, c, mood, 0.5, "аналитика подтвердила тренд");
                    }
            }
        }
    }

    private static void scan(Whale w, WhaleBrain.MarketView m) {
        RandomGenerator r = m.rng();
        switch (w.style) {
            case NEWS:
            default:
                break;
            case FADE:
                for (Coin c : Coin.values()) {
                    double m5 = momentum(m, c, 300);
                    if (!c.stable() && Math.abs(m5) > 0.8 * c.hourVol) {
                        open(
                            w,
                            m,
                            c,
                            m5 > 0.0 ? -1 : 1,
                            Math.min(1.0, Math.abs(m5) / c.hourVol - 0.8),
                            m5 > 0.0 ? "рост слишком резкий — шортит" : "падение слишком резкое — выкупает"
                        );
                        return;
                    }
                }
                break;
            case VALUE:
                Coin pick = Coin.values()[r.nextInt(Coin.values().length)];
                if (pick.stable() || meme(pick)) {
                    return;
                }

                double rel = m.price(pick) / pick.basePrice;
                if (rel < 0.75) {
                    open(w, m, pick, 1, Math.min(1.0, (0.75 - rel) * 4.0), "монета дешёвая — покупает");
                } else if (rel > 1.4) {
                    open(w, m, pick, -1, Math.min(1.0, (rel - 1.4) * 2.0), "монета перегрета — шортит");
                }
                break;
            case MEME:
                for (Coin c : Coin.values()) {
                    if (meme(c) && momentum(m, c, 60) > 0.25 * c.hourVol && r.nextDouble() < 0.5) {
                        open(w, m, c, 1, 0.5, "видит ракету — запрыгивает");
                        return;
                    }
                }
                break;
            case TREND:
                Coin best = null;
                double score = 0.0;

                for (Coin c : Coin.values()) {
                    if (!c.stable()) {
                        double m15 = momentum(m, c, 900);
                        double m5 = momentum(m, c, 300);
                        double s = Math.abs(m15) / c.hourVol;
                        if (Math.signum(m15) == Math.signum(m5) && Math.abs(m5) > 0.1 * c.hourVol && s > score) {
                            best = c;
                            score = s;
                        }
                    }
                }

                if (best != null && score > 0.6) {
                    int dir = momentum(m, best, 900) > 0.0 ? 1 : -1;
                    open(w, m, best, dir, Math.min(1.0, score / 1.5), dir > 0 ? "поймал тренд вверх" : "шортит нисходящий тренд");
                }
        }
    }

    public interface MarketView {
        long sec();

        double price(Coin var1);

        double priceAgo(Coin var1, int var2);

        List<MarketNews.News> news();

        double execute(Whale var1, Coin var2, double var3, int var5, String var6);

        RandomGenerator rng();
    }
}

package com.mavmavcat.domkredit.market;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.net.MarketPayload;
import com.mavmavcat.domkredit.power.PhonePower;
import com.mavmavcat.domkredit.rail.Messenger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.random.RandomGenerator;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class MarketService {
    public static final double SPOT_FEE = 0.001;
    public static final double FUT_FEE = 6.0E-4;
    public static final int[] LEVERAGES = new int[]{2, 5, 10, 25, 50, 100};
    public static final int[] TIMEFRAMES = new int[]{1, 15, 60, 300, 1800};
    public static final String[] TF_NAMES = new String[]{"1с", "15с", "1м", "5м", "30м"};
    public static final int CANDLES = 48;
    public static final int MAX_POSITIONS = 8;
    public static final int[] TP_PCT = new int[]{0, 2, 5, 10, 25, 50, 100};
    public static final int[] SL_PCT = new int[]{0, 2, 5, 10, 25, 50};
    public static final int PAGE_LIST = 0;
    public static final int PAGE_COIN = 1;
    public static final int PAGE_WALLET = 2;
    public static final int PAGE_NEWS = 3;
    private static final Random RNG = new Random();
    private static final Map<UUID, MarketService.Watch> WATCH = new HashMap<>();
    private static int newsVersion = 1;
    private static int nextNews = 30;
    private static long lastNs;
    private static double owed;
    private static final Map<UUID, Integer> SLOW = new HashMap<>();
    private static final double DIAMOND = 48.0;
    private static final double SELF_DECAY = Math.exp(-9.259259259259259E-5);

    private MarketService() {
    }

    private static MutableComponent tag(String text) {
        return Component.literal("[БанкоБит] ")
            .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    public static double price(MarketData d, Coin c) {
        return PriceModel.price(d.state(c));
    }

    private static double selfShift(MarketData.Account a, Coin c) {
        return Math.exp(a.selfImpact.getOrDefault(c.ticker, 0.0));
    }

    public static double indexPrice(MarketData d, MarketData.Account a, Coin c) {
        return price(d, c) / selfShift(a, c);
    }

    private static void ensureHistory(MarketData d) {
        List<Coin> missing = new ArrayList<>();

        for (Coin c : Coin.values()) {
            MarketHistory h = d.history.get(c.ticker);
            if (h == null) {
                missing.add(c);
            } else if (!h.secondsReady) {
                h.rebuildSeconds(c, d.sec, price(d, c), RNG);
            }
        }

        if (!missing.isEmpty()) {
            int total = 90120;
            SplittableRandom r = new SplittableRandom(RNG.nextLong());
            double[] g = (double[])d.global.clone();
            double[] dg = new double[total];

            for (int k = 1; k < total; k++) {
                dg[k] = PriceModel.globalStep(g, r);
            }

            for (Coin c : missing) {
                d.history.put(c.ticker, MarketHistory.synthesize(c, d.state(c), dg, d.sec, r));
            }

            d.setDirty();
        }
    }

    public static void onStart(MinecraftServer server) {
        WATCH.clear();
        newsVersion++;
        nextNews = 30;
        ensureHistory(MarketData.get(server));
    }

    public static void onLeave(ServerPlayer p) {
        WATCH.remove(p.getUUID());
    }

    /**
     * Секунда рынка — настоящая секунда. Раньше она отмерялась двадцатью тиками, и когда серверу было тяжело, биржа шла
     * медленнее часов и отставала. Пауза в одиночной игре рынок не двигает.
     */
    public static void tick(MinecraftServer server) {
        long ns = System.nanoTime();
        double dt = (ns - lastNs) / 1.0E9;
        lastNs = ns;
        owed += dt > 0.0 && dt < 2.5 ? dt : 0.05;
        if (owed >= 1.0) {
            int steps = Math.min(3, (int)owed);
            owed = Math.min(1.0, owed - steps);
            for (int i = 0; i < steps; i++) {
                second(server);
            }

            pushWatchers(server);
        }
    }

    private static void second(MinecraftServer server) {
        MarketData d = MarketData.get(server);
        ensureHistory(d);
        d.sec++;

        for (MarketData.Account a : d.accounts.values()) {
            if (!a.selfImpact.isEmpty()) {
                a.selfImpact.replaceAll((k, v) -> v * SELF_DECAY);
                a.selfImpact.values().removeIf(v -> Math.abs(v) < 1.0E-5);
            }
        }

        double dg = PriceModel.globalStep(d.global, RNG);

        for (Coin c : Coin.values()) {
            double[] s = d.state(c);
            double before = PriceModel.price(s);
            double jump = PriceModel.step(c, s, dg, RNG);
            double after = PriceModel.price(s);
            double[] b = MarketHistory.bar(c, before, after, s[7], RNG);
            d.history.get(c.ticker).put(d.sec, after, b[0], b[1], b[2]);
            if (jump != 0.0) {
                publish(server, d, MarketNews.jump(c, jump, d.sec));
            }
        }

        if (--nextNews <= 0) {
            nextNews = 30 + RNG.nextInt(51);
            publish(server, d, MarketNews.random(d::state, RNG, d.sec));
        }

        MarketService.LiveMarket view = new MarketService.LiveMarket(server, d);

        for (Whale w : d.whales) {
            WhaleBrain.think(w, view);
        }

        d.setDirty();
        checkOrders(server, d);
        checkLiquidations(server, d);
    }

    private static void publish(MinecraftServer server, MarketData d, MarketNews.News n) {
        d.addNews(n);
        newsVersion++;
        Messenger.post(
            server,
            5,
            (n.coin().isEmpty() ? "РЫНОК" : n.coin()) + ": " + n.text() + String.format(Locale.ROOT, " (%s%.1f%%)", n.effect() >= 0.0 ? "+" : "", n.effect())
        );
        if (!(Math.abs(n.effect()) < 3.0)) {
            for (Entry<UUID, MarketData.Account> e : d.accounts.entrySet()) {
                boolean affected = false;

                for (MarketData.Position pos : e.getValue().positions) {
                    affected |= n.coin().isEmpty() || pos.coin.equals(n.coin());
                }

                ServerPlayer p = affected ? server.getPlayerList().getPlayer(e.getKey()) : null;
                if (p != null) {
                    ModChat.send(
                        p,
                        tag("Новость: " + n.text() + " (" + (n.effect() > 0.0 ? "+" : "") + Math.round(n.effect()) + "%)")
                            .withStyle(n.effect() > 0.0 ? ChatFormatting.GREEN : ChatFormatting.RED)
                    );
                }
            }
        }
    }

    private static void checkLiquidations(MinecraftServer server, MarketData d) {
        for (Entry<UUID, MarketData.Account> e : d.accounts.entrySet()) {
            MarketData.Account a = e.getValue();
            Iterator<MarketData.Position> it = a.positions.iterator();

            while (it.hasNext()) {
                MarketData.Position pos = it.next();
                Coin c = Coin.byTicker(pos.coin);
                if (c == null) {
                    it.remove();
                } else {
                    MarketHistory h = d.history.get(c.ticker);
                    double k = selfShift(a, c);
                    double worst = (pos.isLong ? Math.min(price(d, c), h.lowAt(d.sec)) : Math.max(price(d, c), h.highAt(d.sec))) / k;
                    if (!(pos.margin + pos.pnl(worst) > pos.margin * 0.1)) {
                        it.remove();
                        a.realized = a.realized - pos.margin * Coin.ORE_VALUE[pos.ore];
                        String msg = "Ликвидация: "
                            + (pos.isLong ? "LONG " : "SHORT ")
                            + c.ticker
                            + " ×"
                            + pos.leverage
                            + ", потеряно "
                            + fmt(pos.margin)
                            + " "
                            + Coin.ORE_NAMES[pos.ore]
                            + ".";
                        a.log(msg);
                        d.setDirty();
                        ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                        if (p != null) {
                            ModChat.send(p, tag(msg).withStyle(ChatFormatting.RED));
                            p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.4F, 1.6F);
                        }
                    }
                }
            }
        }
    }

    public static void politicsNews(MinecraftServer server, Coin coin, double log, String text) {
        MarketData d = MarketData.get(server);
        ensureHistory(d);
        PriceModel.news(d.state(coin), log, 0.1, 0.6);
        publish(server, d, new MarketNews.News(d.sec, coin.ticker, "Политика", text, Math.expm1(log) * 100.0));
        d.setDirty();
    }

    public static void energyNews(MinecraftServer server, double log, String text) {
        MarketData d = MarketData.get(server);
        ensureHistory(d);

        for (Coin c : Coin.values()) {
            if (!c.stable()) {
                PriceModel.news(d.state(c), log * c.beta * (0.8 + RNG.nextDouble() * 0.4), 0.1, 0.6);
            }
        }

        publish(server, d, new MarketNews.News(d.sec, "", "Энергетика", text, Math.expm1(log) * 100.0));
        d.setDirty();
    }

    private static void pushWatchers(MinecraftServer server) {
        Iterator<Entry<UUID, MarketService.Watch>> it = WATCH.entrySet().iterator();

        while (it.hasNext()) {
            Entry<UUID, MarketService.Watch> e = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null && server.getTickCount() - e.getValue().lastPing <= 60) {
                int lv = PhonePower.signalLevel(p);
                if (lv > 0) {
                    int every = lv >= 3 ? 1 : (lv == 2 ? 2 : 5 + RNG.nextInt(4));
                    if (PhonePower.eco(p)) {
                        every = Math.max(every, 2);
                    }

                    if (every > 1) {
                        int left = SLOW.getOrDefault(p.getUUID(), 0) - 1;
                        if (left > 0) {
                            SLOW.put(p.getUUID(), left);
                            continue;
                        }

                        SLOW.put(p.getUUID(), every);
                    } else {
                        SLOW.remove(p.getUUID());
                    }

                    send(p, null);
                }
            } else {
                it.remove();
                SLOW.remove(e.getKey());
            }
        }
    }

    private static boolean validOre(int ore) {
        return ore >= 0 && ore < Coin.ORES;
    }

    public static String deposit(ServerPlayer p, int ore, int amount) {
        if (!validOre(ore)) {
            return null;
        }

        Item item = Coin.oreItem(ore);
        int have = ore == Coin.KREDO ? com.mavmavcat.domkredit.bank.Wallet.have(p) : BankService.count(p, item);
        int n = amount < 0 ? have : Math.min(amount, have);
        if (n <= 0) {
            return ore == Coin.KREDO ? "На карте нет денег." : "В инвентаре нет: " + Coin.ORE_NAMES[ore] + ".";
        }

        int taken = ore == Coin.KREDO ? com.mavmavcat.domkredit.bank.Wallet.move(p, n, "пополнение биржи") : BankService.take(p, item, n);
        MarketData d = MarketData.get(p.level().getServer());
        MarketData.Account a = d.account(p.getUUID());
        a.balance[ore] = a.balance[ore] + taken;
        a.log("Пополнение: +" + taken + " " + Coin.ORE_NAMES[ore]);
        d.setDirty();
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.5F);
        return "Зачислено " + taken + " " + Coin.ORE_NAMES[ore] + " на биржу.";
    }

    public static String withdraw(ServerPlayer p, int ore, int amount) {
        if (!validOre(ore)) {
            return null;
        }

        MarketData d = MarketData.get(p.level().getServer());
        MarketData.Account a = d.account(p.getUUID());
        int max = (int)Math.floor(a.balance[ore] + 1.0E-9);
        int n = amount < 0 ? max : Math.min(amount, max);
        if (n <= 0) {
            return "На балансе нет целых слитков: " + Coin.ORE_NAMES[ore] + ".";
        }

        a.balance[ore] = Math.max(0.0, a.balance[ore] - n);
        a.log("Вывод: −" + n + " " + Coin.ORE_NAMES[ore]);
        d.setDirty();
        if (ore == Coin.KREDO) {
            com.mavmavcat.domkredit.bank.Wallet.earn(p, n, "вывод с биржи");
            return "Выведено " + n + " ₭ на карту.";
        }

        BankService.give(p, new ItemStack(Coin.oreItem(ore), n));
        p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0F, 1.0F);
        return "Выведено " + n + " " + Coin.ORE_NAMES[ore] + " в инвентарь.";
    }

    public static String buy(ServerPlayer p, Coin c, int ore, int amount) {
        if (validOre(ore) && amount > 0) {
            MarketData d = MarketData.get(p.level().getServer());
            MarketData.Account a = d.account(p.getUUID());
            if (a.balance[ore] + 1.0E-9 < amount) {
                return "Недостаточно на балансе: " + fmt(a.balance[ore]) + " " + Coin.ORE_NAMES[ore] + ". Пополните в «Кошельке».";
            }

            String moved = impact(p, d, c, amount * Coin.ORE_VALUE[ore] / 48.0, 1, "купил");
            double qty = amount * Coin.ORE_VALUE[ore] / price(d, c) * 0.999;
            a.balance[ore] = Math.max(0.0, a.balance[ore] - amount);
            double had = a.hold(c);
            double oldAvg = a.avgEntry.getOrDefault(c.ticker, Double.NaN);
            double paid = amount * Coin.ORE_VALUE[ore];
            double avg = had > 1.0E-12 && Double.isFinite(oldAvg) ? (had * oldAvg + paid) / (had + qty) : paid / qty;
            a.avgEntry.put(c.ticker, avg);
            a.lastBuy.put(c.ticker, d.sec);
            a.holdings.merge(c.ticker, qty, Double::sum);
            a.log("Покупка " + fmt(qty) + " " + c.ticker + " за " + amount + " " + Coin.ORE_NAMES[ore]);
            d.setDirty();
            p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 0.6F, 1.6F);
            return "Куплено " + fmt(qty) + " " + c.ticker + "." + moved;
        } else {
            return "Укажите сумму.";
        }
    }

    public static String sell(ServerPlayer p, Coin c, int ore, int pct) {
        if (validOre(ore) && pct > 0) {
            MarketData d = MarketData.get(p.level().getServer());
            MarketData.Account a = d.account(p.getUUID());
            double have = a.hold(c);
            if (have <= 1.0E-12) {
                return "У вас нет " + c.ticker + ".";
            }

            double qty = pct >= 100 ? have : have * pct / 100.0;
            String moved = impact(p, d, c, qty * price(d, c) / 48.0, -1, "продал");
            double got = qty * price(d, c) / Coin.ORE_VALUE[ore] * 0.999;
            double left = have - qty;
            a.realized += got * Coin.ORE_VALUE[ore] - qty * a.avgEntry.getOrDefault(c.ticker, price(d, c));
            if (left <= 1.0E-12) {
                a.holdings.remove(c.ticker);
                a.avgEntry.remove(c.ticker);
                a.lastBuy.remove(c.ticker);
                a.spotOrders.remove(c.ticker);
            } else {
                a.holdings.put(c.ticker, left);
            }

            a.balance[ore] = a.balance[ore] + got;
            a.log("Продажа " + fmt(qty) + " " + c.ticker + " → " + fmt(got) + " " + Coin.ORE_NAMES[ore]);
            d.setDirty();
            p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 0.6F, 1.2F);
            return "Продано " + fmt(qty) + " " + c.ticker + " → " + fmt(got) + " " + Coin.ORE_NAMES[ore] + "." + moved;
        } else {
            return null;
        }
    }

    public static String open(ServerPlayer p, Coin c, int ore, int margin, int levCode, boolean isLong) {
        if (validOre(ore) && margin > 0) {
            int levIdx = levCode & 15;
            int tpIdx = levCode >> 4 & 15;
            int slIdx = levCode >> 8 & 15;
            int lev = LEVERAGES[Math.max(0, Math.min(LEVERAGES.length - 1, levIdx))];
            MarketData d = MarketData.get(p.level().getServer());
            MarketData.Account a = d.account(p.getUUID());
            if (a.positions.size() >= 8) {
                return "Максимум 8 открытых позиций.";
            }

            double fee = margin * lev * 6.0E-4;
            if (a.balance[ore] + 1.0E-9 < margin + fee) {
                return "Нужно " + fmt(margin + fee) + " " + Coin.ORE_NAMES[ore] + " (маржа + комиссия), на балансе " + fmt(a.balance[ore]) + ".";
            }

            double price = indexPrice(d, a, c);
            MarketData.Position pos = new MarketData.Position();
            pos.id = d.nextId++;
            pos.coin = c.ticker;
            pos.isLong = isLong;
            pos.leverage = lev;
            pos.ore = ore;
            pos.margin = margin;
            pos.entry = price;
            pos.size = margin * Coin.ORE_VALUE[ore] * lev / price;
            pos.openSec = d.sec;
            setTpSl(pos, tpIdx, slIdx);
            a.balance[ore] = Math.max(0.0, a.balance[ore] - margin - fee);
            a.positions.add(pos);
            a.log((isLong ? "LONG " : "SHORT ") + c.ticker + " ×" + lev + ", маржа " + margin + " " + Coin.ORE_NAMES[ore]);
            d.setDirty();
            p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.PLAYERS, 0.8F, isLong ? 1.4F : 0.8F);
            return (isLong ? "Лонг" : "Шорт")
                + " открыт: "
                + c.ticker
                + " ×"
                + lev
                + ". Ликвидация при "
                + priceText(pos.liqPrice() * selfShift(a, c), ore)
                + tpSlText(pos, ore, selfShift(a, c))
                + ".";
        } else {
            return "Укажите маржу.";
        }
    }

    public static double impactOf(Coin c, double diamonds) {
        return PriceModel.impact(c, diamonds);
    }

    private static String impact(ServerPlayer p, MarketData d, Coin c, double diamonds, int dir, String what) {
        double imp = impactOf(c, diamonds) * dir;
        if (Math.abs(imp) < 1.0E-6) {
            return "";
        } else {
            PriceModel.applyImpact(d.state(c), imp);
            d.account(p.getUUID()).selfImpact.merge(c.ticker, imp, Double::sum);
            d.history.get(c.ticker).trade(d.sec, price(d, c), Math.min(40.0, diamonds / 5.0));
            d.setDirty();
            double pctMove = Math.expm1(imp) * 100.0;
            String move = (pctMove > 0.0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", pctMove) + "%";
            if (Math.abs(imp) >= 0.02) {
                MinecraftServer server = p.level().getServer();
                String text = "Кит " + what + " " + c.ticker + " на " + Math.round(diamonds) + " алм. — цена " + move;
                publish(server, d, new MarketNews.News(d.sec, c.ticker, "Киты", text, pctMove));
                return " Вы сдвинули рынок: " + move + ", об этом уже пишут новости!";
            } else {
                return Math.abs(pctMove) >= 0.5 ? " Цена сдвинулась: " + move + "." : "";
            }
        }
    }

    private static double pct(int[] table, int idx) {
        return table[Math.max(0, Math.min(table.length - 1, idx))] / 100.0;
    }

    private static void setTpSl(MarketData.Position pos, int tpIdx, int slIdx) {
        double tp = pct(TP_PCT, tpIdx);
        double sl = pct(SL_PCT, slIdx);
        pos.tp = tp == 0.0 ? 0.0 : Math.max(0.0, pos.entry * (pos.isLong ? 1.0 + tp : 1.0 - tp));
        pos.sl = sl == 0.0 ? 0.0 : pos.entry * (pos.isLong ? 1.0 - sl : 1.0 + sl);
    }

    private static String tpSlText(MarketData.Position pos, int ore, double shown) {
        String out = "";
        if (pos.tp > 0.0) {
            out = out + ", TP " + priceText(pos.tp * shown, ore);
        }

        if (pos.sl > 0.0) {
            out = out + ", SL " + priceText(pos.sl * shown, ore);
            boolean afterLiq = pos.isLong ? pos.sl <= pos.liqPrice() : pos.sl >= pos.liqPrice();
            if (afterLiq) {
                out = out + " (дальше ликвидации — раньше сработает ликвидация)";
            }
        }

        return out;
    }

    public static String tpSl(ServerPlayer p, int id, int tpIdx, int slIdx) {
        MarketData d = MarketData.get(p.level().getServer());
        MarketData.Account a = d.account(p.getUUID());

        for (MarketData.Position pos : a.positions) {
            if (pos.id == id) {
                setTpSl(pos, tpIdx, slIdx);
                d.setDirty();
                Coin pc = Coin.byTicker(pos.coin);
                return pos.tp == 0.0 && pos.sl == 0.0
                    ? "TP и SL сняты."
                    : "Установлено: " + tpSlText(pos, pos.ore, pc == null ? 1.0 : selfShift(a, pc)).substring(2) + ".";
            }
        }

        return "Позиция уже закрыта.";
    }

    public static String spotTpSl(ServerPlayer p, Coin c, int tpIdx, int slIdx, int ore) {
        if (!validOre(ore)) {
            return null;
        }

        MarketData d = MarketData.get(p.level().getServer());
        MarketData.Account a = d.account(p.getUUID());
        if (a.hold(c) <= 1.0E-12) {
            return "У вас нет " + c.ticker + ".";
        }

        double avg = a.avgEntry.getOrDefault(c.ticker, Double.NaN);
        if (!Double.isFinite(avg)) {
            avg = price(d, c);
            a.avgEntry.put(c.ticker, avg);
        }

        double tp = pct(TP_PCT, tpIdx);
        double sl = pct(SL_PCT, slIdx);
        if (tp == 0.0 && sl == 0.0) {
            a.spotOrders.remove(c.ticker);
            d.setDirty();
            return "TP и SL по " + c.ticker + " сняты.";
        } else {
            a.spotOrders.put(c.ticker, new double[]{tp == 0.0 ? 0.0 : avg * (1.0 + tp), sl == 0.0 ? 0.0 : avg * (1.0 - sl), ore});
            d.setDirty();
            return c.ticker
                + ": "
                + (tp > 0.0 ? "TP " + priceText(avg * (1.0 + tp), ore) : "")
                + (tp > 0.0 && sl > 0.0 ? ", " : "")
                + (sl > 0.0 ? "SL " + priceText(avg * (1.0 - sl), ore) : "")
                + " — продам всё автоматически.";
        }
    }

    public static String close(ServerPlayer p, int id) {
        MarketData d = MarketData.get(p.level().getServer());
        MarketData.Account a = d.account(p.getUUID());
        MarketData.Position pos = null;

        for (MarketData.Position x : a.positions) {
            if (x.id == id) {
                pos = x;
            }
        }

        if (pos == null) {
            return "Позиция уже закрыта.";
        }

        Coin c = Coin.byTicker(pos.coin);
        String res = settle(d, a, pos, c == null ? pos.entry : indexPrice(d, a, c), "Закрыт");
        p.level()
            .playSound(null, p.blockPosition(), res.startsWith("+") ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.6F, 1.3F);
        return "Позиция закрыта: " + res + ".";
    }

    private static String settle(MarketData d, MarketData.Account a, MarketData.Position pos, double price, String why) {
        double pnl = pos.pnl(price);
        double fee = pos.size * price / Coin.ORE_VALUE[pos.ore] * 6.0E-4;
        double back = Math.max(0.0, pos.margin + pnl - fee);
        a.positions.remove(pos);
        a.balance[pos.ore] = a.balance[pos.ore] + back;
        a.realized = a.realized + (back - pos.margin) * Coin.ORE_VALUE[pos.ore];
        String res = (pnl >= 0.0 ? "+" : "") + fmt(pnl) + " " + Coin.ORE_NAMES[pos.ore];
        a.log(why + " " + (pos.isLong ? "LONG " : "SHORT ") + pos.coin + " ×" + pos.leverage + ": " + res);
        d.setDirty();
        return res;
    }

    /**
     * Цена исполнения приказа. Обычно это сама цена приказа, но если рынок уже ушёл дальше неё (или приказ поставили задним
     * числом), сделка идёт по рынку: стоп-лосс не может вернуть деньги, которые уже потеряны.
     */
    private static double fill(double order, double hi, double lo, boolean rising) {
        return rising ? Math.max(order, lo) : Math.min(order, hi);
    }

    private static void checkOrders(MinecraftServer server, MarketData d) {
        for (Entry<UUID, MarketData.Account> e : d.accounts.entrySet()) {
            MarketData.Account a = e.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());

            for (MarketData.Position pos : new ArrayList<>(a.positions)) {
                Coin c = Coin.byTicker(pos.coin);
                if (c != null && (!(pos.tp <= 0.0) || !(pos.sl <= 0.0))) {
                    MarketHistory h = d.history.get(c.ticker);
                    double k = selfShift(a, c);
                    double hi = Math.max(price(d, c), h.highAt(d.sec)) / k;
                    double lo = Math.min(price(d, c), h.lowAt(d.sec)) / k;
                    boolean slHit = pos.sl > 0.0 && (pos.isLong ? lo <= pos.sl : hi >= pos.sl);
                    boolean tpHit = pos.tp > 0.0 && (pos.isLong ? hi >= pos.tp : lo <= pos.tp);
                    if (slHit || tpHit) {
                        double at = slHit ? fill(pos.sl, hi, lo, !pos.isLong) : fill(pos.tp, hi, lo, pos.isLong);
                        String res = settle(d, a, pos, at, slHit ? "Стоп-лосс" : "Тейк-профит");
                        if (p != null) {
                            ModChat.send(
                                p,
                                tag(
                                        (slHit ? "Стоп-лосс" : "Тейк-профит")
                                            + " сработал: "
                                            + (pos.isLong ? "LONG " : "SHORT ")
                                            + c.ticker
                                            + " по "
                                            + priceText(at, pos.ore)
                                            + ", итог "
                                            + res
                                            + "."
                                    )
                                    .withStyle(slHit ? ChatFormatting.RED : ChatFormatting.GREEN)
                            );
                            p.level()
                                .playSound(
                                    null, p.blockPosition(), slHit ? SoundEvents.VILLAGER_NO : SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.3F
                                );
                        }
                    }
                }
            }

            for (Entry<String, double[]> o : new ArrayList<>(a.spotOrders.entrySet())) {
                Coin c = Coin.byTicker(o.getKey());
                double qty = c == null ? 0.0 : a.hold(c);
                if (c != null && !(qty <= 1.0E-12)) {
                    double[] v = o.getValue();
                    MarketHistory h = d.history.get(c.ticker);
                    double hi = Math.max(price(d, c), h.highAt(d.sec));
                    double lo = Math.min(price(d, c), h.lowAt(d.sec));
                    boolean slHit = v[1] > 0.0 && lo <= v[1];
                    boolean tpHit = v[0] > 0.0 && hi >= v[0];
                    if (slHit || tpHit) {
                        int ore = Math.max(0, Math.min(5, (int)v[2]));
                        double at = slHit ? fill(v[1], hi, lo, false) : fill(v[0], hi, lo, true);
                        double got = qty * at / Coin.ORE_VALUE[ore] * 0.999;
                        double avg = a.avgEntry.getOrDefault(c.ticker, at);
                        a.balance[ore] = a.balance[ore] + got;
                        a.realized += got * Coin.ORE_VALUE[ore] - qty * avg;
                        a.holdings.remove(c.ticker);
                        a.avgEntry.remove(c.ticker);
                        a.lastBuy.remove(c.ticker);
                        a.spotOrders.remove(c.ticker);
                        String line = (slHit ? "Стоп-лосс" : "Тейк-профит")
                            + ": продано "
                            + fmt(qty)
                            + " "
                            + c.ticker
                            + " по "
                            + priceText(at, ore)
                            + " → "
                            + fmt(got)
                            + " "
                            + Coin.ORE_NAMES[ore];
                        a.log(line);
                        d.setDirty();
                        if (p != null) {
                            ModChat.send(p, tag(line + ".").withStyle(slHit ? ChatFormatting.RED : ChatFormatting.GREEN));
                        }
                    }
                } else {
                    a.spotOrders.remove(o.getKey());
                }
            }
        }
    }

    public static String fmt(double v) {
        double a = Math.abs(v);
        if (a != 0.0 && Double.isFinite(v)) {
            String s;
            if (a >= 1000.0) {
                s = String.format(Locale.ROOT, "%.0f", v);
            } else if (a >= 10.0) {
                s = String.format(Locale.ROOT, "%.2f", v);
            } else if (a >= 0.01) {
                s = String.format(Locale.ROOT, "%.4f", v);
            } else {
                s = String.format(Locale.ROOT, "%.3g", v);
            }

            if (s.contains(".") && !s.contains("e")) {
                s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
            }

            return s;
        } else {
            return "0";
        }
    }

    public static String priceText(double base, int ore) {
        return fmt(base / Coin.ORE_VALUE[ore]) + " " + Coin.ORE_SHORT[ore];
    }

    private static double round(double v) {
        return round(v, 6);
    }

    private static double round(double v, int digits) {
        if (v != 0.0 && !Double.isNaN(v) && !Double.isInfinite(v)) {
            double scale = Math.pow(10.0, digits - Math.ceil(Math.log10(Math.abs(v))));
            return Math.round(v * scale) / scale;
        } else {
            return 0.0;
        }
    }

    public static void handle(ServerPlayer p, String action, int a, int b, int c, int dd, boolean flag) {
        MinecraftServer server = p.level().getServer();
        if (!action.equals("mkt")) {
            String toast = switch (action) {
                case "mkt_dep" -> deposit(p, a, b);
                case "mkt_wd" -> withdraw(p, a, b);
                case "mkt_buy" -> buy(p, Coin.byIndex(a), b, c);
                case "mkt_sell" -> sell(p, Coin.byIndex(a), b, c);
                case "mkt_open" -> open(p, Coin.byIndex(a), b, c, dd, flag);
                case "mkt_close" -> close(p, a);
                case "mkt_tpsl" -> tpSl(p, a, b, c);
                case "mkt_spot_tpsl" -> spotTpSl(p, Coin.byIndex(a), b, c, dd);
                default -> null;
            };
            send(p, toast);
        } else {
            MarketService.Watch w = WATCH.computeIfAbsent(p.getUUID(), k -> new MarketService.Watch());
            int coin = Math.max(0, Math.min(Coin.values().length - 1, a));
            int tf = Math.max(0, Math.min(TIMEFRAMES.length - 1, b));
            int page = Math.max(0, Math.min(3, c));
            boolean changed = w.coin != coin || w.tf != tf || w.page != page || w.newsVer != dd;
            w.coin = coin;
            w.tf = tf;
            w.page = page;
            w.newsVer = dd;
            w.lastPing = server.getTickCount();
            if (changed) {
                send(p, null);
            }
        }
    }

    public static void send(ServerPlayer p, String toast) {
        ServerPlayNetworking.send(p, new MarketPayload(json(p, toast).toString()));
    }

    public static JsonObject json(ServerPlayer p, String toast) {
        MinecraftServer server = p.level().getServer();
        MarketData d = MarketData.get(server);
        ensureHistory(d);
        MarketService.Watch w = WATCH.computeIfAbsent(p.getUUID(), k -> new MarketService.Watch());
        long now = d.sec;
        JsonObject o = new JsonObject();
        if (toast != null) {
            o.addProperty("toast", toast);
        }

        o.addProperty("sec", now);
        o.addProperty("page", w.page);
        JsonArray coins = new JsonArray();

        for (Coin c : Coin.values()) {
            MarketHistory h = d.history.get(c.ticker);
            JsonObject j = new JsonObject();
            j.addProperty("p", round(price(d, c), 10));
            j.addProperty("h1", round(h.priceAt(now, now - 3600L)));
            j.addProperty("h24", round(h.priceAt(now, now - 86400L)));
            if (w.page == 0) {
                JsonArray sp = new JsonArray();

                for (int i = 30; i >= 1; i--) {
                    sp.add(round(h.priceAt(now, now - i * 120L)));
                }

                sp.add(round(price(d, c)));
                j.add("sp", sp);
            }

            coins.add(j);
        }

        o.add("coins", coins);
        if (w.page == 1) {
            Coin sel = Coin.byIndex(w.coin);
            MarketHistory h = d.history.get(sel.ticker);
            int tf = TIMEFRAMES[w.tf];
            o.addProperty("coin", w.coin);
            o.addProperty("tf", w.tf);
            o.addProperty("idx", Math.floorDiv((long)now, (long)tf));
            JsonArray candles = new JsonArray();

            for (double[] k : h.candles(now, tf, 48)) {
                JsonArray cd = new JsonArray();

                for (double v : k) {
                    cd.add(round(v));
                }

                candles.add(cd);
            }

            o.add("candles", candles);
            double[] hl = h.highLow(now, 1440);
            o.addProperty("hi24", round(hl[0]));
            o.addProperty("lo24", round(hl[1]));
            o.addProperty("regime", (int)d.state(sel)[10]);
        }

        MarketData.Account a = d.account(p.getUUID());
        JsonObject acc = new JsonObject();
        JsonArray bal = new JsonArray();
        JsonArray inv = new JsonArray();

        for (int i = 0; i < Coin.ORES; i++) {
            bal.add(round(a.balance[i]));
            inv.add(i == Coin.KREDO ? com.mavmavcat.domkredit.bank.Wallet.have(p) : BankService.count(p, Coin.oreItem(i)));
        }

        acc.add("bal", bal);
        o.add("inv", inv);
        JsonArray hold = new JsonArray();
        JsonArray entry = new JsonArray();
        JsonArray bought = new JsonArray();
        JsonArray orders = new JsonArray();

        for (Coin c : Coin.values()) {
            hold.add(round(a.hold(c)));
            double avg = a.avgEntry.getOrDefault(c.ticker, 0.0);
            entry.add(round(Double.isFinite(avg) ? avg : 0.0));
            bought.add(a.lastBuy.getOrDefault(c.ticker, 0L));
            double[] so = a.spotOrders.get(c.ticker);
            JsonArray oj = new JsonArray();
            oj.add(so == null ? 0.0 : round(so[0]));
            oj.add(so == null ? 0.0 : round(so[1]));
            oj.add(so == null ? -1 : (int)so[2]);
            orders.add(oj);
        }

        acc.add("hold", hold);
        acc.add("entry", entry);
        acc.add("bought", bought);
        acc.add("orders", orders);
        JsonArray pos = new JsonArray();

        for (MarketData.Position x : a.positions) {
            Coin c = Coin.byTicker(x.coin);
            if (c != null) {
                JsonObject j = new JsonObject();
                double k = selfShift(a, c);
                j.addProperty("id", x.id);
                j.addProperty("c", c.ordinal());
                j.addProperty("long", x.isLong);
                j.addProperty("lev", x.leverage);
                j.addProperty("ore", x.ore);
                j.addProperty("m", round(x.margin));
                j.addProperty("e", round(x.entry * k));
                j.addProperty("sz", round(x.size / k));
                j.addProperty("pnl", round(x.pnl(indexPrice(d, a, c))));
                j.addProperty("liq", round(x.liqPrice() * k));
                j.addProperty("tp", round(x.tp * k));
                j.addProperty("sl", round(x.sl * k));
                j.addProperty("open", x.openSec);
                pos.add(j);
            }
        }

        acc.add("pos", pos);
        JsonArray hist = new JsonArray();
        a.history.forEach(hist::add);
        acc.add("hist", hist);
        acc.addProperty("real", round(a.realized));
        o.add("acc", acc);
        o.addProperty("nv", newsVersion);
        if (w.newsVer != newsVersion) {
            JsonArray news = new JsonArray();

            for (MarketNews.News n : d.news) {
                JsonObject j = new JsonObject();
                j.addProperty("t", n.sec());
                Coin c = Coin.byTicker(n.coin());
                j.addProperty("c", c == null ? -1 : c.ordinal());
                j.addProperty("cat", n.category());
                j.addProperty("text", n.text());
                j.addProperty("e", Math.round(n.effect() * 10.0) / 10.0);
                news.add(j);
            }

            o.add("news", news);
            w.newsVer = newsVersion;
        }

        return o;
    }

    private static final class LiveMarket implements WhaleBrain.MarketView {
        private final MinecraftServer server;
        private final MarketData d;

        LiveMarket(MinecraftServer server, MarketData d) {
            this.server = server;
            this.d = d;
        }

        @Override
        public long sec() {
            return this.d.sec;
        }

        @Override
        public double price(Coin c) {
            return MarketService.price(this.d, c);
        }

        @Override
        public double priceAgo(Coin c, int seconds) {
            return this.d.history.get(c.ticker).priceAt(this.d.sec, this.d.sec - Math.min(3599, Math.max(0, seconds)));
        }

        @Override
        public List<MarketNews.News> news() {
            return this.d.news;
        }

        @Override
        public RandomGenerator rng() {
            return MarketService.RNG;
        }

        @Override
        public double execute(Whale w, Coin c, double diamonds, int dir, String why) {
            double imp = MarketService.impactOf(c, diamonds) * dir;
            PriceModel.applyImpact(this.d.state(c), imp);
            double px = MarketService.price(this.d, c);
            this.d.history.get(c.ticker).trade(this.d.sec, px, Math.min(40.0, diamonds / 5.0));
            this.d.setDirty();
            if (Math.abs(imp) >= 0.015) {
                double pct = Math.expm1(imp) * 100.0;
                String text = "Кит "
                    + w.name
                    + (dir > 0 ? " купил " : " продал ")
                    + c.ticker
                    + " на "
                    + Math.round(diamonds)
                    + " алм.: "
                    + why
                    + " ("
                    + (pct > 0.0 ? "+" : "")
                    + String.format(Locale.ROOT, "%.1f", pct)
                    + "%)";
                MarketService.publish(this.server, this.d, new MarketNews.News(this.d.sec, c.ticker, "Киты", text, pct));
            }

            return px;
        }
    }

    private static final class Watch {
        int coin;
        int tf;
        int page = -1;
        int newsVer;
        int lastPing;
    }
}

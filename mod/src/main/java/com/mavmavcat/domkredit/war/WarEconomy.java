package com.mavmavcat.domkredit.war;

import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.market.Coin;
import com.mavmavcat.domkredit.market.MarketService;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.Messenger;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Хозяйство во время войны. Каждая сторона копит «напряжение» от попаданий (0–1): от него дорожает еда и такси, слабеет валюта,
 * дешевеют дома и растут военные надбавки. В тишине напряжение спадает, после мира — вдвое быстрее.
 */
public final class WarEconomy {
    public static final int BOND = 100;
    private static final int BONDS = 30;
    /** Купон облигации в день. */
    private static final int COUPON = 3;
    /** Военный сбор с зарплаты, %. */
    public static final int TAX = 5;

    private WarEconomy() {
    }

    // ------------------------------------------------------------------ напряжение

    /** Насколько больно ударило по хозяйству. */
    static void hit(WarData d, int s, int kind, float power) {
        double k = switch (kind) {
            case Scar.STATION -> 0.11;
            case Scar.RAIL, Scar.TOWER -> 0.05;
            case Scar.ROAD, Scar.METRO, Scar.BORDER -> 0.035;
            case Scar.HOME, Scar.CITY -> 0.028;
            default -> 0.016;
        };
        d.strain[s] = Math.min(1.0, d.strain[s] + k * power * (1.0 - d.strain[s] * 0.6));
        d.setDirty();
    }

    private static double level(MinecraftServer server, boolean foreign) {
        WarData d = WarData.get(server);
        double war = d.phase == WarData.WAR ? 0.12 : d.phase == WarData.ULTIMATUM ? 0.1 : d.phase == WarData.TRUCE ? 0.06 : d.phase == WarData.TENSION ? 0.04 : 0.0;
        return Math.min(1.0, war + d.strain[foreign ? 1 : 0] * 0.9);
    }

    /** Во сколько раз дороже еда, такси и лавки: до +45 %. */
    public static double prices(MinecraftServer server, boolean foreign) {
        return 1.0 + Math.round(level(server, foreign) * 45.0) / 100.0;
    }

    public static int price(ServerPlayer p, int base) {
        boolean away = Country.away(p);
        return base <= 0 ? base : (int)Math.round(base * prices(p.level().getServer(), away) * (away ? 1.0 : com.mavmavcat.domkredit.law.President.prices()));
    }

    /** Цена в лавках, кафе и такси Штайнбурга, талеры: базовая с городской и военной наценкой. */
    public static int city(int base, double k) {
        return base <= 0 ? 0 : Math.max(1, (int)Math.round(base * k));
    }

    /** Наценка Штайнбурга целиком: город и война. */
    public static double cityFactor(MinecraftServer server) {
        return com.mavmavcat.domkredit.rail.RailConfig.get().cityPrices * prices(server, true);
    }

    /** Дома во время войны продаются дешевле: до −35 %. */
    public static double homes(MinecraftServer server) {
        return 1.0 - level(server, false) * 0.35;
    }

    /** Куда тянет курс талера: наши беды его поднимают, их беды — опускают. */
    public static double rate(MinecraftServer server) {
        return 1.0 + level(server, false) * 0.5 - level(server, true) * 0.3;
    }

    /** Надбавка к зарплате: работать под сиренами дороже. */
    public static double wage(MinecraftServer server, boolean foreign) {
        int phase = WarData.get(server).phase;
        return phase == WarData.WAR ? WarService.alert(foreign) ? 1.4 : 1.2 : phase == WarData.TRUCE ? 1.1 : 1.0;
    }

    /** Зарплата на руки: надбавка минус военный сбор. Возвращает {на руки, надбавка, сбор}. */
    public static int[] pay(MinecraftServer server, int sum, boolean foreign) {
        if (!foreign && sum > 0) {
            // налоги и новые заводы президента
            sum = Math.max(1, (int)Math.round(sum * com.mavmavcat.domkredit.law.President.wages()));
        }

        double k = wage(server, foreign);
        if (k <= 1.0 || sum <= 0) {
            return new int[]{sum, 0, 0};
        }

        int more = Math.max(1, (int)Math.round(sum * (k - 1.0)));
        int tax = Math.max(1, (int)Math.floor((sum + more) * TAX / 100.0));
        return new int[]{sum + more - tax, more, tax};
    }

    /** Приписка к сообщению о зарплате; пусто в мирное время. */
    public static String payNote(int[] pay, String sign) {
        return pay[1] == 0 ? "" : " (военная надбавка +" + pay[1] + " " + sign + ", военный сбор −" + pay[2] + " " + sign + ")";
    }

    // ------------------------------------------------------------------ день

    static void began(MinecraftServer server, WarData d) {
        Country.shock(server, 0.07);
        MarketService.energyNews(server, -0.12, "Рынок уходит в защиту: началась война Кредитограда и Штайнбурга");
        Reports.later(server, 500L, Messenger.INSIDER, "Что изменится в кошельке: еда и такси дорожают, если бьют по дорогам и станции; к зарплате — военная надбавка 20 %, во время тревоги 40 %; с зарплаты — военный сбор " + TAX
            + " %. В приложении «Тревога» открыта продажа военных облигаций: " + BOND + " ₭, купон " + COUPON + " ₭ в день.", true);
    }

    static void day(MinecraftServer server, WarData d, Random rng) {
        boolean war = d.phase == WarData.WAR;
        double was = Math.max(d.strain[0], d.strain[1]);
        for (int s = 0; s < 2; s++) {
            d.strain[s] *= war ? 0.86 : 0.55;
            if (d.strain[s] < 0.01) {
                d.strain[s] = 0.0;
            }
        }

        if (d.phase == WarData.WAR || d.phase == WarData.TRUCE) {
            for (Map.Entry<UUID, Integer> e : d.bonds.entrySet()) {
                Wallet.earn(server, e.getKey(), e.getValue() * COUPON, "купон по военным облигациям");
            }
        }

        if (war && was > 0.0 && rng.nextInt(100) < 55) {
            Coin[] all = Coin.values();
            Coin c = all[rng.nextInt(all.length)];
            for (int i = 0; i < 8 && c.stable(); i++) {
                c = all[rng.nextInt(all.length)];
            }

            boolean up = rng.nextInt(3) == 0;
            MarketService.politicsNews(
                server, c, Math.log1p((up ? 1.0 : -1.0) * (0.03 + was * 0.12)),
                up ? "Деньги ищут, где спрятаться от войны, и сегодня это " + c.ticker : "Инвесторы боятся новых ударов и продают " + c.ticker
            );
        }

        if (war && rng.nextInt(100) < 70) {
            int k = (int)Math.round((prices(server, false) - 1.0) * 100.0);
            int f = (int)Math.round((prices(server, true) - 1.0) * 100.0);
            String[] l = {
                "Рынок сегодня: еда у нас +" + k + " % к мирной цене, у соседей +" + f + " %. Чините дороги — подешевеет.",
                "Гречку разобрали, свечи разобрали, пауэрбанки разобрали. Наценка за войну: +" + k + " %.",
                "Дома отдают на " + Math.round((1.0 - homes(server)) * 100.0) + " % дешевле. Смелые покупают, умные ждут отбоя.",
                "Стекольщик теперь — самая уважаемая профессия. Очередь на неделю, цены +" + k + " %.",
                "Зарплаты с военной надбавкой, минус сбор. Бухгалтеры плачут, но считают."
            };
            Messenger.quiet(server, Messenger.INSIDER, l[rng.nextInt(l.length)]);
        }

        d.setDirty();
    }

    /** Строчка про деньги для утренней сводки. */
    static String line(MinecraftServer server, WarData d) {
        return String.format(Locale.ROOT, "Цены за войну: у нас +%d %%, у соседей +%d %%. Талер — %.2f ₭.", Math.round((prices(server, false) - 1.0) * 100.0), Math.round((prices(server, true) - 1.0) * 100.0), Country.get(server).rate);
    }

    // ------------------------------------------------------------------ облигации

    static String bond(ServerPlayer p, WarData d) {
        if (d.phase != WarData.WAR && d.phase != WarData.ULTIMATUM) {
            return "Военные облигации продают только во время войны.";
        }

        int have = d.bonds.getOrDefault(p.getUUID(), 0);
        if (have >= BONDS) {
            return "Больше " + BONDS + " облигаций в одни руки не дают.";
        }

        String why = Wallet.pay(p, BOND, "военная облигация");
        if (why != null) {
            return why;
        }

        d.bonds.put(p.getUUID(), have + 1);
        d.setDirty();
        return "Облигация куплена, у вас их " + (have + 1) + ". Купон " + COUPON + " ₭ в день, после войны вернут " + BOND + " ₭ и премию.";
    }

    /** Война кончилась: облигации гасят. Премия зависит от итога. */
    static void redeem(MinecraftServer server, WarData d, int bonus) {
        for (Map.Entry<UUID, Integer> e : d.bonds.entrySet()) {
            int sum = e.getValue() * (BOND + bonus);
            Wallet.earn(server, e.getKey(), sum, "погашение военных облигаций");
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) {
                com.mavmavcat.domkredit.ModChat.send(p, Wallet.tag("Военные облигации погашены: " + e.getValue() + " шт. → " + sum + " ₭ (премия " + bonus + " ₭ за каждую)."));
            }
        }

        d.bonds.clear();
        d.setDirty();
    }

    static void json(ServerPlayer p, WarData d, JsonObject o, boolean away) {
        MinecraftServer server = p.level().getServer();
        o.addProperty("bonds", d.bonds.getOrDefault(p.getUUID(), 0));
        o.addProperty("bond", BOND);
        o.addProperty("coupon", COUPON);
        o.addProperty("priceK", (int)Math.round((prices(server, false) - 1.0) * 100.0));
        o.addProperty("priceS", (int)Math.round((prices(server, true) - 1.0) * 100.0));
        o.addProperty("wage", (int)Math.round((wage(server, away) - 1.0) * 100.0));
        o.addProperty("tax", TAX);
        o.addProperty("fund", d.fund);
        o.addProperty("k", prices(server, away));
    }
}

package com.mavmavcat.domkredit.client;

import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Деньги на экране. Все цены мода — в кредо; за границей телефон молча показывает их в талерах по курсу дня,
 * а дома — снова в кредо. Считает ровно так же, как сервер ({@link Wallet#foreign}).
 */
@Environment(EnvType.CLIENT)
final class Cash {
    private Cash() {
    }

    static JsonObject data() {
        return ClientState.data.has("money") && ClientState.data.get("money").isJsonObject() ? ClientState.data.getAsJsonObject("money") : new JsonObject();
    }

    private static double dbl(String key, double def) {
        JsonObject m = data();
        return m.has(key) ? m.get(key).getAsDouble() : def;
    }

    static int num(String key) {
        return (int)dbl(key, 0.0);
    }

    static boolean flag(String key) {
        JsonObject m = data();
        return m.has(key) && m.get(key).getAsBoolean();
    }

    static boolean abroad() {
        return flag("abroad");
    }

    static double rate() {
        return Math.max(0.01, dbl("rate", 2.5));
    }

    /** Во сколько раз сейчас всё дороже из-за войны (1 — мир). */
    static double war() {
        JsonObject w = ClientState.data.has("war") && ClientState.data.get("war").isJsonObject() ? ClientState.data.getAsJsonObject("war") : null;
        return w != null && w.has("k") ? w.get("k").getAsDouble() : 1.0;
    }

    /** Цена в деньгах страны, где стоит игрок. */
    static int price(int kredo) {
        return abroad() && kredo > 0 ? Math.max(1, (int)Math.ceil(kredo * dbl("factor", 0.85) / rate() - 1.0E-9)) : kredo;
    }

    /** Наценка на еду там, где стоит игрок: дома — война, в Штайнбурге — город и война. */
    static double food() {
        return war() * (abroad() ? dbl("city", 2.0) : 1.0);
    }

    static String sign() {
        return abroad() ? Wallet.TSIGN : Wallet.SIGN;
    }

    static String txt(int kredo) {
        return price(kredo) + " " + sign();
    }

    /** Сколько игрок может заплатить (в деньгах этой страны). */
    static int able() {
        return abroad() ? num("ableT") : num("able");
    }

    static boolean enough(int kredo) {
        return able() >= price(kredo);
    }

    /** «У вас …»: карта, наличные и руда, которую банк купит при оплате. */
    static String mine() {
        return able() + " " + sign();
    }

    /** Платежи по кредиту: «110» или «109–110». */
    static String per(BankService.Plan p) {
        int first = price(p.first());
        int last = price(p.last());
        return (first == last ? String.valueOf(first) : last + "–" + first) + " " + sign();
    }

    static int talerCost(int talers) {
        return (int)Math.ceil(talers * rate() * (1.0 + dbl("spread", 0.03)) - 1.0E-9);
    }

    static int talerWorth(int talers) {
        return (int)Math.floor(talers * rate() * (1.0 - dbl("spread", 0.03)) + 1.0E-9);
    }

    static String fmt(int n) {
        StringBuilder sb = new StringBuilder(String.valueOf(n));
        for (int i = sb.length() - 3; i > 0; i -= 3) {
            sb.insert(i, ' ');
        }

        return sb.toString();
    }
}

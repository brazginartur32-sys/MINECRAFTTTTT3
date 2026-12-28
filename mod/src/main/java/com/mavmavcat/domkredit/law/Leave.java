package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.UtilityService;
import com.mavmavcat.domkredit.food.FoodService;
import com.mavmavcat.domkredit.rail.Eldaria;
import com.mavmavcat.domkredit.taxi.TaxiService;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Пока человек под арестом, дела на воле ждут: телефон изъят, ни заплатить, ни прийти на смену, ни открыть
 * инспектору он не может. Сроки сдвигаются ровно на то время, что он сидел, — и в участке, и в колонии.
 */
public final class Leave {
    /** Когда последний раз сдвигали и сколько набежало всего. */
    private static final Map<UUID, long[]> SEEN = new HashMap<>();

    private Leave() {
    }

    public static void reset() {
        SEEN.clear();
    }

    public static void forget(ServerPlayer p) {
        SEEN.remove(p.getUUID());
    }

    /** Идёт раньше банка, Дії и работы: они проверяют сроки в эти же такты. */
    public static void tick(MinecraftServer server) {
        int k = server.getTickCount() % 20;
        if (k != 0 && k != 7 && k != 11 && k != 13) {
            return;
        }

        long now = BankService.now(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            if (!LawService.jailed(p)) {
                long[] was = SEEN.remove(id);
                if (was != null) {
                    Eldaria.served(server, id, (was[1] + 12000L) / 24000L);
                }

                if (was != null && was[1] >= 6000L && !LawService.wanted(p)) {
                    ModChat.send(p, LawService.police("Пока вы были под арестом, банк, коммуналка, работа и Дія ждали: сроки сдвинуты на " + Crime.left(was[1]) + "."));
                }

                continue;
            }

            long[] was = SEEN.get(id);
            if (was == null) {
                SEEN.put(id, new long[]{now, 0L});
                FoodService.arrested(p);
                TaxiService.arrested(p);
                Eldaria.arrested(p);
                continue;
            }

            // часы перевели назад командой — сдвигать нечего; за раз — не больше суток
            long gone = Math.max(0L, Math.min(24000L, now - was[0]));
            was[0] = now;
            if (gone > 0L) {
                was[1] += gone;
                shift(server, id, gone);
            }
        }
    }

    private static void shift(MinecraftServer server, UUID who, long gone) {
        BankData bank = BankData.get(server);
        for (BankData.Loan l : bank.loans) {
            if (who.equals(l.owner) && !l.closed) {
                l.nextDue += gone;
                if (l.warnedAt != Long.MIN_VALUE) {
                    l.warnedAt += gone;
                }
            }
        }

        for (BankData.Work w : bank.work) {
            if (w.active && who.equals(w.owner)) {
                w.due += gone;
            }
        }

        // оценка дома действует неделю — неделю на воле
        for (BankData.Sale s : bank.sales) {
            if (s.state == BankData.Sale.APPRAISED && who.equals(s.owner)) {
                s.until += gone;
            }
        }

        // инспектор ждёт хозяина: и с протоколом, и с осмотром
        for (BankData.SelfBuilt s : bank.selfBuilt) {
            if ((s.state == 0 || s.state == 5) && who.equals(s.owner)) {
                s.due += gone;
            }
        }

        UtilityService.postpone(server, who, gone);
        bank.setDirty();
    }
}

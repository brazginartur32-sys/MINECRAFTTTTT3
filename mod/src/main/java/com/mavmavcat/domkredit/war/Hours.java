package com.mavmavcat.domkredit.war;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.diia.Fines;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mavmavcat.domkredit.road.AccessRoads;
import com.mavmavcat.domkredit.road.RoadNet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Военный режим работы и комендантский час в обеих странах.
 * <p>В мирное время всё открыто круглосуточно. На войне у заведений появляются часы, в тревогу закрыто всё, кроме больницы, метро
 * и гостиницы, а после отбоя персонал ещё полминуты возвращается из укрытия. Ночью — комендантский час.
 */
public final class Hours {
    /** Часы работы на войне: с какого и по какой час в Кредитограде и в Штайнбурге (−1 — такого там нет). */
    public enum Place {
        CAFE("Кафе и ресторан", -1, 0, 8, 20, false),
        SHOP("Лавки и рынок", -1, 0, 8, 18, false),
        FUN("Кино и бассейн", -1, 0, 10, 18, false),
        EXCHANGE("Обменник", -1, 0, 8, 18, false),
        CLINIC("Больница и аптека", -1, 0, 0, 24, true),
        HOTEL("Гостиница", -1, 0, 0, 24, true),
        FOOD("Доставка еды", 7, 22, -1, 0, false),
        TAXI("Такси", 5, 23, 6, 22, false),
        LOADERS("Грузчики мебели", 8, 20, -1, 0, false),
        POLICE("Полиция", 0, 24, -1, 0, true),
        METRO("Метро (укрытие)", 0, 24, -1, 0, true);

        public final String title;
        final int[] from;
        final int[] to;
        /** Работает и под сиреной. */
        final boolean raid;

        Place(String title, int kf, int kt, int sf, int st, boolean raid) {
            this.title = title;
            this.from = new int[]{kf, sf};
            this.to = new int[]{kt, st};
            this.raid = raid;
        }
    }

    /** Комендантский час: с и до, Кредитоград и Штайнбург. */
    private static final int[] CURFEW_FROM = new int[]{23, 22};
    private static final int[] CURFEW_TO = new int[]{5, 6};
    /** Сколько после отбоя закрыто: люди поднимаются из подвалов. */
    private static final long BACK = 600L;
    /** Сколько тактов на улице до патруля. */
    private static final int PATIENCE = 1200;
    /** Штраф за комендантский час, кредо. */
    public static final int FINE = 32;
    private static final long[] CLEAR = new long[2];
    private static final boolean[] WAS = new boolean[2];
    private static final boolean[] NIGHT = new boolean[2];
    private static final long[] SOON = new long[]{-1L, -1L};
    private static final Map<UUID, Integer> OUTSIDE = new HashMap<>();
    /** Когда патруль уже разобрался с игроком: до утра не трогает. */
    private static final Map<UUID, Long> CHECKED = new HashMap<>();

    private Hours() {
    }

    public static void reset() {
        OUTSIDE.clear();
        CHECKED.clear();
        for (int s = 0; s < 2; s++) {
            CLEAR[s] = 0L;
            WAS[s] = false;
            NIGHT[s] = false;
            SOON[s] = -1L;
        }
    }

    /** Час суток с долями: 6.0 — рассвет. */
    public static double hour(MinecraftServer server) {
        return Math.floorMod(BankService.now(server) + 6000L, 24000L) / 1000.0;
    }

    public static boolean war(MinecraftServer server) {
        return WarService.phase(server) == WarData.WAR;
    }

    private static boolean within(double h, int from, int to) {
        return from <= to ? h >= from && h < to : h >= from || h < to;
    }

    public static boolean curfew(MinecraftServer server, boolean foreign) {
        int s = foreign ? 1 : 0;
        return war(server) && (foreign || !com.mavmavcat.domkredit.law.President.free()) && within(hour(server), CURFEW_FROM[s], CURFEW_TO[s]);
    }

    public static String curfewText(boolean foreign) {
        int s = foreign ? 1 : 0;
        return CURFEW_FROM[s] + ":00–" + CURFEW_TO[s] + ":00";
    }

    /** Почему заведение сейчас закрыто; null — открыто. */
    public static String closed(ServerPlayer p, Place place) {
        return closed(p.level().getServer(), Country.away(p), place);
    }

    public static String closed(MinecraftServer server, boolean foreign, Place place) {
        int s = foreign ? 1 : 0;
        if (place.raid) {
            return null;
        }

        if (WarService.alert(foreign)) {
            return "Закрыто: воздушная тревога, все в укрытии. Откроемся через полминуты после отбоя.";
        }

        long left = CLEAR[s] + BACK - server.overworld().getGameTime();
        if (CLEAR[s] > 0L && left > 0L) {
            return "Отбой был только что — персонал поднимается из укрытия. Откроемся через " + Math.max(1L, left / 20L) + " с.";
        }

        if (war(server) && place.from[s] >= 0 && !within(hour(server), place.from[s], place.to[s])) {
            return "Закрыто: военный режим работы, с " + place.from[s] + ":00 до " + place.to[s] + ":00. Сейчас " + clock(server) + ".";
        }

        return null;
    }

    public static String clock(MinecraftServer server) {
        long t = Math.floorMod(BankService.now(server) + 6000L, 24000L);
        return t / 1000L + ":" + String.format("%02d", t % 1000L * 60L / 1000L);
    }

    // ------------------------------------------------------------------ такт

    static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        for (int s = 0; s < 2; s++) {
            boolean on = WarService.alert(s == 1);
            if (WAS[s] && !on) {
                CLEAR[s] = now;
            }

            WAS[s] = on;
        }

        if (server.getTickCount() % 20 != 11) {
            return;
        }

        boolean war = war(server);
        double h = hour(server);
        long day = BankService.now(server) / 24000L;
        for (int s = 0; s < 2; s++) {
            boolean foreign = s == 1;
            boolean night = curfew(server, foreign);
            // предупреждаем за час
            if (war && !night && within(h, CURFEW_FROM[s] - 1, CURFEW_FROM[s]) && SOON[s] != day) {
                SOON[s] = day;
                say(server, foreign, "Через час — комендантский час (" + curfewText(foreign) + "). Доберитесь до дома, гостиницы или метро.");
            }

            if (night != NIGHT[s]) {
                NIGHT[s] = night;
                if (night) {
                    say(server, foreign, "Начался комендантский час: до " + CURFEW_TO[s] + ":00 на улицах города нельзя находиться без пропуска. Патруль проверяет документы.");
                } else if (war) {
                    say(server, foreign, "Комендантский час закончился. Доброе утро.");
                }
            }
        }

        if (war) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                patrol(server, p, now);
            }
        } else {
            OUTSIDE.clear();
        }
    }

    private static void say(MinecraftServer server, boolean foreign, String text) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (Country.away(p) == foreign && p.level() == server.overworld()) {
                ModChat.send(p, Component.literal("[" + (foreign ? "Комендатура Штайнбурга" : "Комендатура") + "] ").withStyle(ChatFormatting.GOLD).append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
            }
        }
    }

    /** Объявление войны: режим вступает в силу. */
    static void began(MinecraftServer server) {
        Messenger.post(
            server, Messenger.SKY,
            "🕚 Военный режим. Комендантский час: " + WarService.HOME + " " + curfewText(false) + ", " + WarService.foreign() + " " + curfewText(true)
                + ". Кафе " + WarService.foreign() + "а работают с 8 до 20, лавки и обменник с 8 до 18, доставка еды у нас с 7 до 22, такси с 5 до 23. В тревогу закрыто всё, кроме метро, больницы и гостиницы. Полное расписание — в приложении «Тревога».",
            true
        );
    }

    /** Место, где действует комендантский час: город, а не лес и не шахта. */
    private static boolean street(ServerPlayer p) {
        if (p.level().dimension() != Level.OVERWORLD || p.isCreative() || p.isSpectator() || !p.isAlive() || p.isSleeping()) {
            return false;
        }

        BlockPos at = p.blockPosition();
        if (!p.level().canSeeSky(at.above())) {
            return false;
        }

        if (Country.away(p)) {
            return CityLife.inCity(p.level(), at) && !CityLife.atHome(p, 6);
        }

        MinecraftServer server = p.level().getServer();
        RoadNet net = RoadNet.get(server);
        if (!net.ready || Math.hypot(at.getX() - net.hubX, at.getZ() - net.hubZ) > 170.0) {
            return false;
        }

        // у своего дома можно: двор, крыльцо, гараж
        for (AccessRoads.Home h : AccessRoads.homes(server, p.getUUID())) {
            int[] b = h.box();
            if (at.getX() >= b[0] - 16 && at.getX() <= b[2] + 16 && at.getZ() >= b[1] - 16 && at.getZ() <= b[3] + 16) {
                return false;
            }
        }

        return true;
    }

    public static boolean pass(ServerPlayer p) {
        return WarData.get(p.level().getServer()).nightPass.getOrDefault(p.getUUID(), 0L) > BankService.now(p.level().getServer());
    }

    /** Пропуск на комендантский час: выдаёт участок. */
    public static void grant(ServerPlayer p, int days) {
        WarData d = WarData.get(p.level().getServer());
        d.nightPass.put(p.getUUID(), BankService.now(p.level().getServer()) + days * 24000L);
        d.setDirty();
    }

    private static void patrol(MinecraftServer server, ServerPlayer p, long now) {
        boolean foreign = Country.away(p);
        if (!foreign && LawService.wanted(p) && curfew(server, false) && street(p) && !WarService.alert(false)) {
            // пустая улица, один прохожий, и тот в розыске: узнают быстро
            LawService.noticed(p);
            return;
        }

        // дома разыскиваемым занимается наряд, а в Штайнбурге чужая бумага на войне не действует: там он такой же нарушитель режима
        boolean busy = foreign ? LawService.jailed(p) : LawService.busy(p);
        if (!curfew(server, foreign) || com.mavmavcat.domkredit.law.President.is(p) || !street(p) || WarService.alert(p) || !foreign && com.mavmavcat.domkredit.law.PoliceHouse.broken(server) || busy) {
            OUTSIDE.computeIfPresent(p.getUUID(), (k, v) -> v > 60 ? v - 60 : null);
            return;
        }

        if (CHECKED.getOrDefault(p.getUUID(), 0L) > now) {
            return;
        }

        int t = OUTSIDE.merge(p.getUUID(), 20, Integer::sum);
        boolean pass = pass(p);
        if (!pass && t < PATIENCE) {
            p.displayClientMessage(Component.literal("Комендантский час до " + CURFEW_TO[foreign ? 1 : 0] + ":00 — зайдите в дом. Патруль через " + Math.max(1, (PATIENCE - t) / 20) + " с").withStyle(ChatFormatting.GOLD), true);
            return;
        }

        if (t < PATIENCE) {
            return;
        }

        OUTSIDE.remove(p.getUUID());
        // до утра больше не останавливают
        CHECKED.put(p.getUUID(), now + 8000L);
        if (pass) {
            ModChat.send(p, LawService.police("Патруль: «Пропуск в порядке. Осторожнее там, ночь неспокойная»."));
            return;
        }

        WarData d = WarData.get(server);
        int n = d.curfew.merge(p.getUUID(), 1, Integer::sum);
        d.setDirty();
        if (n == 1) {
            if (!com.mavmavcat.domkredit.law.Stops.curfew(p, n, "Предупреждение за комендантский час. Дальше — штраф " + Wallet.text(p, FINE) + ". Пропуск выдают в участке.")) {
                ModChat.send(p, LawService.police("Патруль: «Комендантский час, гражданин. На первый раз — предупреждение: идите домой». Дальше — штраф " + Wallet.text(p, FINE) + ". Пропуск выдают в участке."));
            }
        } else {
            Fines.give(server, p.getUUID(), FINE, Fines.POLICE, "Порушення комендантської години (" + curfewText(foreign) + ").", p.blockPosition(), -1);
            if (com.mavmavcat.domkredit.law.Stops.curfew(p, n, "Комендантский час: штраф " + Wallet.text(p, FINE) + " — в Дії. Пропуск на ночь выдаёт участок, дежурная часть.")) {
                return;
            }

            ModChat.send(p, LawService.police("Патруль: «Снова вы? Комендантский час». Штраф " + Wallet.text(p, FINE) + " — в Дії. Пропуск на ночь выдаёт участок, дежурная часть."));
        }
    }

    // ------------------------------------------------------------------ телефон

    static JsonObject json(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        boolean foreign = Country.away(p);
        int s = foreign ? 1 : 0;
        JsonObject o = new JsonObject();
        o.addProperty("war", war(server));
        o.addProperty("curfew", curfewText(foreign));
        o.addProperty("night", curfew(server, foreign));
        o.addProperty("pass", pass(p));
        JsonArray list = new JsonArray();
        for (Place q : Place.values()) {
            if (q.from[s] >= 0) {
                JsonObject j = new JsonObject();
                j.addProperty("name", q.title);
                j.addProperty("hours", !war(server) || q.raid ? "круглосуточно" : q.from[s] + ":00–" + q.to[s] + ":00");
                String shut = closed(server, foreign, q);
                j.addProperty("id", q.name());
                j.addProperty("open", shut == null);
                j.addProperty("why", shut == null ? "" : shut);
                list.add(j);
            }
        }

        o.add("list", list);
        return o;
    }
}

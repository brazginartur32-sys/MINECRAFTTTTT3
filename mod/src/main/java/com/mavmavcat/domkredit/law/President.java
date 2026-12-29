package com.mavmavcat.domkredit.law;

import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.net.PushPayload;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.Eldaria;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.war.General;
import com.mavmavcat.domkredit.war.WarData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Президент Кредитограда — сам игрок. Стать им можно честно (условия, подписи, кампания, выборы) или командой /президент вкл.
 * Здесь выборы, срок, рейтинг, казна и стройки; кабинет с кнопками — {@link Office}, встречи — {@link Summit}, проверки колонии — {@link Visit},
 * реакция людей — {@link Fame}.
 */
public final class President {
    static final int SIGNS = 25;
    static final int DEPOSIT = 800;
    static final long DAY = 24000L;
    static final long TERM = 14L * DAY;
    static final int SALARY = 45;

    static final String[] BUILD = {"Дороги и мосты", "Электросети", "Противовоздушная оборона", "Больницы и школы", "Заводы и рабочие места", "Ракетный завод"};
    static final String[] BUILD_NOTE = {
        "Воронки, рельсы и дома чинят быстрее.", "Плановых отключений света меньше.", "Сбивает больше ракет над Кредитоградом.", "Люди довольнее каждый день.", "Зарплаты выше, в казну приходит больше.", "Каждый день — новые ракеты на склад."
    };
    static final int[] BUILD_COST = {420, 520, 620, 380, 560, 700};
    static final int MOST = 3;

    // то же самое, но без обращения к миру: спрашивают из тех мест, где сервера под рукой нет
    private static UUID who;
    private static String name;
    private static boolean lady;
    private static boolean orders;
    private static boolean free;
    private static int tax = 1;
    private static final int[] LEVEL = new int[6];

    private President() {
    }

    static void reset() {
        who = null;
        name = null;
        lady = orders = free = false;
        tax = 1;
        java.util.Arrays.fill(LEVEL, 0);
        Office.reset();
        Fame.reset();
        Summit.reset();
        Visit.reset();
        State.reset();
    }

    static void sync(PresidentData d) {
        who = d.who;
        name = d.who == null ? null : d.name;
        lady = d.who != null && d.lady;
        orders = d.who != null && d.orders;
        free = d.who != null && d.free;
        tax = d.who == null ? 1 : d.tax;
        for (int i = 0; i < LEVEL.length; i++) {
            LEVEL[i] = d.level[i];
        }
    }

    // ------------------------------------------------------------------ для остального мода

    /** Имя президента-игрока; null — правит обычный политик. */
    public static String name() {
        return name;
    }

    public static boolean lady() {
        return lady;
    }

    public static boolean is(ServerPlayer p) {
        return who != null && who.equals(p.getUUID());
    }

    /** Ракеты летят только по личному приказу. */
    public static boolean orders() {
        return orders;
    }

    /** Комендантский час отменён. */
    public static boolean free() {
        return free;
    }

    /** Насколько больше сбивает ПВО. */
    public static double shield() {
        return LEVEL[PresidentData.SKY] * 0.14 + State.shield();
    }

    /** Метро и такси за счёт казны. */
    public static boolean freeRide() {
        return State.freeRide();
    }

    /** Уровень ракетного завода: запас восполняется быстрее. */
    public static int rockets() {
        return LEVEL[PresidentData.ROCKETS] + State.plant();
    }

    /** Сколько плановых отключений (в процентах) уже не нужно. */
    public static int light() {
        return Math.min(100, LEVEL[PresidentData.POWER] * 28 + State.light());
    }

    public static double prices() {
        return (tax == 0 ? 0.95 : tax == 2 ? 1.08 : 1.0) * State.prices();
    }

    public static double wages() {
        return ((tax == 0 ? 1.05 : tax == 2 ? 0.92 : 1.0) + LEVEL[PresidentData.WORKS] * 0.04) * State.wages();
    }

    /** Нарушил закон на посту: неприкосновенность держит, рейтинг — нет. */
    private static final int GRAVE = 3;
    private static int grave;
    private static long graveOf;

    static boolean shielded(ServerPlayer p, String reason) {
        if (!is(p)) {
            return false;
        }

        PresidentData d = PresidentData.get(p.level().getServer());
        double w = Crime.weight(reason);
        d.sins++;
        if (d.sin.isEmpty() || w > Crime.weight(d.sin)) {
            d.sin = reason;
        }

        d.rate(-(int)Math.round(3.0 + w * 2.0));
        if (w >= 4.5) {
            // за одно тяжкое прощают, за три подряд — снимают и везут, как всех
            grave = graveOf == d.since ? grave + 1 : 1;
            graveOf = d.since;
            if (grave >= GRAVE) {
                grave = 0;
                General.post(p.level().getServer(), "🏛 Парламент снял неприкосновенность за " + GRAVE + " тяжких дела. Последнее: " + reason + ".", true);
                leave(p.level().getServer(), d, "лишение неприкосновенности", 3);
                Scene.title(p, Component.literal("НЕПРИКОСНОВЕННОСТЬ СНЯТА").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Парламент проголосовал. Теперь отвечаете, как все"), 90);
                return false;
            }

            Scene.title(p, Component.literal("ВАС СПАСЛА ДОЛЖНОСТЬ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("Тяжких дел: " + grave + " из " + GRAVE + ". Потом парламент снимет неприкосновенность"), 90);
        }

        ModChat.send(p, tag(Lines.pick(p, "pres.immune", "статья", reason)));
        if (d.fresh(PresidentData.NEWS, d.day)) {
            d.done(PresidentData.NEWS, d.day);
            General.post(p.level().getServer(), "📸 {pK} и " + reason + ": видео уже в сети. Депутаты просят объяснений, адвокаты просят не снимать", true);
        }

        return true;
    }

    /** Ударил вахмистра в Штайнбурге: дипломатический скандал вместо наручников. */
    static void scandal(ServerPlayer p, com.mavmavcat.domkredit.entity.ModNpc cop) {
        MinecraftServer server = p.level().getServer();
        PresidentData d = PresidentData.get(server);
        cop.sayTo(p, Lines.pick(p, cop instanceof com.mavmavcat.domkredit.entity.PoliceEntity ? "pres.cop.de" : "pres.hit.de"));
        d.trust(-10);
        General.relations(server, -8);
        if (d.fresh(PresidentData.NEWS, d.day)) {
            d.done(PresidentData.NEWS, d.day);
            General.post(server, cop instanceof com.mavmavcat.domkredit.entity.PoliceEntity ? "🥊 {pK} и вахмистр в {Sе}: сначала спор, потом фуражка в луже. Посол уже репетирует извинения" : "🥊 {pK} и житель {Sа}: беседа вышла слишком близкой. Посол уже репетирует извинения", true);
        }
    }

    /** Куда политикам ехать на встречу, раз приедет настоящий президент; null — игрок не у власти. */
    public static String venue(MinecraftServer server) {
        if (name == null) {
            return null;
        }

        PresidentData d = PresidentData.get(server);
        ServerPlayer p = server.getPlayerList().getPlayer(d.who);
        RoadNet.Node n = p == null ? null : place(p, false);
        if (n == null) {
            return null;
        }

        set(d, n);
        return d.mname;
    }

    /** Место на карте дорог поближе: кемпинг или озеро. */
    static RoadNet.Node place(ServerPlayer p, boolean lake) {
        RoadNet net = RoadService.ready(p.level().getServer());
        RoadNet.Node best = null;
        double cost = Double.MAX_VALUE;
        if (net != null) {
            for (RoadNet.Node n : net.nodes) {
                if ((n.type == RoadNet.LAKE || !lake && n.type == RoadNet.CAMP) && !Country.foreignAt(n.fx, n.fz)) {
                    double q = Math.abs(Math.hypot(n.fx - p.getX(), n.fz - p.getZ()) - 160.0);
                    if (q < cost) {
                        cost = q;
                        best = n;
                    }
                }
            }
        }

        return best;
    }

    static void set(PresidentData d, RoadNet.Node n) {
        d.mx = n.fx;
        d.my = n.fy;
        d.mz = n.fz;
        d.mname = n.name == null || n.name.isBlank() ? n.type == RoadNet.LAKE ? "Тихое озеро" : "Старый кемпинг" : n.name;
        d.setDirty();
    }

    // ------------------------------------------------------------------ слова

    static MutableComponent tag(String text) {
        return Component.literal("[Администрация президента] ").withStyle(ChatFormatting.GOLD).append(Component.literal(text).withStyle(ChatFormatting.WHITE));
    }

    static void tell(MinecraftServer server, PresidentData d, String text, boolean push) {
        ServerPlayer p = d.who == null ? null : server.getPlayerList().getPlayer(d.who);
        if (p != null) {
            ModChat.send(p, tag(text));
            if (push) {
                ServerPlayNetworking.send(p, new PushPayload("Администрация", text.length() > 90 ? text.substring(0, 88) + "…" : text));
            }
        }
    }

    static long now(MinecraftServer server) {
        return BankService.now(server);
    }

    static long today(MinecraftServer server) {
        return Math.floorDiv(now(server), DAY);
    }

    // ------------------------------------------------------------------ такт

    static void tick(MinecraftServer server) {
        int t = server.getTickCount();
        if (t % 20 == 5) {
            PresidentData d = PresidentData.get(server);
            sync(d);
            State.sync(d, now(server));
            second(server, d);
        }

        if (who != null) {
            State.tick(server, t);
            Fame.tick(server, t);
        }
    }

    private static void second(MinecraftServer server, PresidentData d) {
        long now = now(server);
        if (d.runner != null && d.stage >= 2) {
            if (d.voteAt > now + 3L * DAY) {
                d.voteAt = now + DAY;
            }

            if (now >= d.voteAt) {
                count(server, d, now);
            }
        }

        if (d.who == null) {
            return;
        }

        for (int i = 0; i < d.ready.length; i++) {
            if (d.ready[i] > 0L && now >= d.ready[i]) {
                d.ready[i] = 0L;
                d.level[i] = Math.min(MOST, d.level[i] + 1);
                d.rate(5);
                sync(d);
                tell(server, d, "Стройка закончена: " + BUILD[i].toLowerCase(java.util.Locale.ROOT) + ", уровень " + d.level[i] + ". " + BUILD_NOTE[i] + " Ленточку перерезали, ножницы вернули.", true);
                General.post(server, "🏗 Готово: " + BUILD[i].toLowerCase(java.util.Locale.ROOT) + ". {pK}: «Обещали — построили». Оппозиция: «Обещали вчера»", false);
            }
        }

        long day = Math.floorDiv(now, DAY);
        if (day != d.day) {
            boolean first = d.day < 0L || day < d.day || day > d.day + 3L;
            d.day = day;
            d.setDirty();
            if (!first) {
                daily(server, d);
            }
        }

        if (d.who == null) {
            return;
        }

        int phase = General.phase(server);
        if (phase != d.phase) {
            phase(server, d, d.phase, phase);
            d.phase = phase;
            d.setDirty();
        }

        if (now >= d.until && d.until > 0L) {
            tell(server, d, "Ваш срок закончился. Спасибо за службу! Хотите ещё — выборы открыты в приложении «Выборы».", true);
            leave(server, d, "срок вышел", 6);
            return;
        }

        long war = General.meetAt(server);
        if (war > 0L && war != d.meetAt) {
            // политики договорились о встрече на войне: едет на неё президент сам
            d.meetAt = war;
            d.meetKind = 0;
            d.auto = true;
            d.setDirty();
            tell(server, d, "Переговоры с " + (General.lady(server) ? "госпожой " : "господином ") + General.enemy(server) + ": «" + d.mname + "», в " + clock(d.meetAt) + ". Приезжайте сами — кортеж в приложении «Президент». Не приедете — поедут послы, и как выйдет.", true);
        }

        Summit.second(server, d, now);
        ServerPlayer p = server.getPlayerList().getPlayer(d.who);
        if (p != null) {
            Visit.second(p, d);
        }
    }

    static String clock(long at) {
        long h = Math.floorMod(at, DAY) + 6000L;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", h / 1000L % 24L, h % 1000L * 60L / 1000L);
    }

    private static void phase(MinecraftServer server, PresidentData d, int was, int is) {
        if (is == WarData.TENSION) {
            tell(server, d, "Штайнбург недоволен, к границе стягивают войска. Позвоните соседям или готовьтесь: приложение «Президент» → «Телефонная книга».", true);
        } else if (is == WarData.ULTIMATUM && General.pressed(server)) {
            tell(server, d, "Штайнбург предъявил ультиматум! Ответ за вами: принять, отказать или предложить встречу — приложение «Президент» → «Война и мир».", true);
        } else if (is == WarData.WAR && was != WarData.TRUCE) {
            d.trust(-10);
            tell(server, d, d.orders ? "Война. Ракеты — только по вашему приказу." : "Война. Генштаб отвечает на удары сам; хотите решать лично — «Война и мир» → «Кто отдаёт приказ».", true);
        } else if (is == WarData.PEACE && was >= WarData.WAR) {
            d.rate(12);
            tell(server, d, "Мир! Рейтинг вырос. Теперь можно и на рыбалку.", true);
        }
    }

    /** Новый день у власти: доходы, расходы, рейтинг. */
    private static void daily(MinecraftServer server, PresidentData d) {
        RandomSource r = server.overworld().getRandom();
        boolean war = General.phase(server) == WarData.WAR;
        int in = 230 + d.rating * 2 + d.level[PresidentData.WORKS] * 70 + (d.tax == 0 ? -110 : d.tax == 2 ? 150 : 0) + (Country.get(server).relations - 50) * 2;
        in = (int)Math.round(in * (1.0 - General.strain(server, 0) * 0.6));
        int out = 90 + d.level[PresidentData.SOCIAL] * 30 + (war ? 120 : 0) + d.level[PresidentData.ROCKETS] * 25;
        d.money(in - out);
        d.rate(Integer.signum(50 - d.rating) * (d.rating > 75 || d.rating < 25 ? 2 : 1) + (d.tax == 0 ? 2 : d.tax == 2 ? -3 : 0) + d.level[PresidentData.SOCIAL] - (war ? General.mood(server, 0) > 60 ? 3 : 1 : 0));
        d.trust(Integer.signum(45 - d.trust));
        for (int i = 0; i < d.level[PresidentData.ROCKETS]; i++) {
            d.ammo[r.nextInt(5)]++;
            d.ammo[0]++;
        }

        if (d.level[PresidentData.ROADS] > 0) {
            General.hurry(server, 1.0 + 0.4 * d.level[PresidentData.ROADS]);
        }

        Wallet.earn(server, d.who, SALARY, "зарплата президента");
        String extra = State.daily(server, d);
        if (d.stolen > 0 && r.nextInt(100) < Math.min(60, 12 + d.stolen / 12)) {
            // журналисты умеют считать
            d.rate(-22);
            d.sins++;
            d.sin = d.sin.isEmpty() ? Crime.THEFT : d.sin;
            extra += " Плохая новость: пресса нашла в казне дыру на " + d.stolen + " ₭. Рейтинг рухнул.";
            General.post(server, "🔎 Расследование: из казны ушло " + d.stolen + " ₭ «на представительские». {pK} [pK:говорит/говорит], что это были кексы для гостей. Гости кексов не видели", true);
            d.stolen = 0;
        }

        d.setDirty();
        tell(server, d, "Сводка: рейтинг " + d.rating + " %, казна " + d.treasury + " ₭ (за день +" + in + " и −" + out + "). " + General.status(server) + "." + extra, false);
        if (d.rating < 12) {
            d.low++;
            if (d.low >= 2) {
                General.post(server, "🏛 Парламент проголосовал за импичмент. {pK} [pK:собирает/собирает] вещи и кружку «Лучшему президенту»", true);
                tell(server, d, "Импичмент! Депутаты проголосовали, охрана попросила сдать пропуск.", true);
                leave(server, d, "импичмент", 10);
                return;
            }

            tell(server, d, "Рейтинг ниже 12 %: парламент готовит импичмент. Есть день, чтобы это исправить.", true);
        } else {
            d.low = 0;
        }
    }

    // ------------------------------------------------------------------ вступить и уйти

    static void inaugurate(ServerPlayer p, PresidentData d, int rating, String how) {
        MinecraftServer server = p.level().getServer();
        if (d.who != null && !d.who.equals(p.getUUID())) {
            tell(server, d, "Новый президент — " + p.getName().getString() + ". Вам пора освободить кабинет.", true);
        }

        d.who = p.getUUID();
        d.name = p.getName().getString();
        d.since = now(server);
        d.until = d.since + TERM;
        d.day = Math.floorDiv(d.since, DAY);
        d.rating = rating;
        d.phase = General.phase(server);
        d.meetAt = 0L;
        d.low = 0;
        d.sins = 0;
        d.sin = "";
        d.stolen = 0;
        d.terms++;
        d.folders = 3;
        d.statue = false;
        d.treasury = Math.max(d.treasury, 1200);
        if (d.runner != null && d.runner.equals(d.who)) {
            d.runner = null;
            d.stage = 0;
        }

        com.mavmavcat.domkredit.rail.Travel.clean(server, p.getUUID());
        // пожелания на бумаге: дело, если было, ложится в стол
        LawData.Record r = Custody.rec(p);
        if (!r.wanted.isEmpty() && !r.jailed) {
            d.sins++;
            d.sin = r.wanted;
            LawService.free(p, "Розыск приостановлен: у президента неприкосновенность.", null, null);
        }

        d.setDirty();
        sync(d);
        Scene.title(p, Component.literal("ПРЕЗИДЕНТ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("Кредитоград теперь ваш. Весь. С ямами."), 80);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        General.post(server, "🏛 У Кредитограда новый президент — {pK}! " + how, true);
        ModChat.send(p, tag("Поздравляю! Кабинет — приложение «Президент» в телефоне (последний ряд). Там министры, казна, война и мир, стройки, кортеж и телефон президента Штайнбурга. Срок — 14 дней. Уйти: /президент выкл или «Отставка»."));
        BankService.sync(p, false, null);
    }

    static void leave(MinecraftServer server, PresidentData d, String why, int days) {
        ServerPlayer p = d.who == null ? null : server.getPlayerList().getPlayer(d.who);
        if (d.who != null) {
            com.mavmavcat.domkredit.rail.Travel.clean(server, d.who);
        }

        String old = d.name;
        int sins = d.sins;
        String sin = d.sin;
        d.who = null;
        d.meetAt = 0L;
        d.free = false;
        d.banUntil = today(server) + days;
        d.stolen = 0;
        d.acts = 0;
        java.util.Arrays.fill(d.team, -1);
        d.poll = 0;
        d.festUntil = 0L;
        d.shieldUntil = 0L;
        d.setDirty();
        sync(d);
        State.sync(d, now(server));
        Fame.dismiss();
        String heir = General.heir(server);
        Messenger.post(server, Messenger.POLITICS, "👋 " + old + " больше не президент (" + why + "). Обязанности исполняет " + heir + ". Первое распоряжение: найти, куда делись все скрепки", true);
        if (p != null) {
            if (sins > 0 && !sin.isEmpty()) {
                ModChat.send(p, tag("Неприкосновенность закончилась, и дело достали из стола."));
                LawService.file(p, sin);
            }

            BankService.sync(p, false, null);
        }
    }

    /** Команда /президент. 0 — статус, 1 — вкл, 2 — выкл. */
    public static String command(ServerPlayer p, int op) {
        MinecraftServer server = p.level().getServer();
        PresidentData d = PresidentData.get(server);
        sync(d);
        if (op == 1) {
            if (is(p)) {
                return "Вы и так президент. Кабинет — в телефоне, приложение «Президент».";
            } else if (LawService.jailed(p)) {
                return "Из-за решётки страной не руководят. Сначала выйдите — потом приходите.";
            }

            inaugurate(p, d, 55, "Без выборов, зато быстро. Конституционный суд изучает вопрос и просит чаю");
            return "Готово: вы президент Кредитограда.";
        } else if (op == 2) {
            if (!is(p)) {
                return "Вы не президент — и сниматься не с чего.";
            }

            leave(server, d, "отставка по собственному желанию", 0);
            return "Вы ушли с поста. Кабинет опечатан, кружку можно забрать.";
        }

        return d.who == null ? "Президент-игрок не избран. /президент вкл — вступить в должность сразу, честный путь — приложение «Выборы»."
            : "Президент — " + d.name + ": рейтинг " + d.rating + " %, казна " + d.treasury + " ₭, доверие Штайнбурга " + d.trust + " %. " + General.status(server) + ".";
    }

    // ------------------------------------------------------------------ выборы

    record Need(String text, boolean ok) {
    }

    /** Что нужно, чтобы стать кандидатом. */
    static List<Need> needs(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        PresidentData d = PresidentData.get(server);
        BankData bank = BankData.get(server);
        LawData.Record r = Custody.rec(p);
        List<Need> l = new ArrayList<>();
        long day = today(server);
        int played = p.getStats().getValue(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.PLAY_TIME)) / 1200;
        l.add(new Need("Прожить в стране 7 дней и час на ногах (сейчас день " + (day + 1L) + ", " + played + " мин)", day >= 6L && played >= 60));
        l.add(new Need("Свой дом в Кредитограде", bank.houses.stream().anyMatch(h -> p.getUUID().equals(h.owner) && h.placed && h.soldTo.isEmpty()) || bank.selfBuilt.stream().anyMatch(h -> p.getUUID().equals(h.owner) && h.soldTo.isEmpty())));
        l.add(new Need(Convict.active(p) ? "Без судимости (погасится через " + Convict.days(p) + " дн.)" : "Без судимости", !Convict.active(p)));
        l.add(new Need("Не в розыске и без неоплаченных штрафов", r.wanted.isEmpty() && !r.jailed && bank.fines(p.getUUID()) == 0));
        l.add(new Need("Без второго гражданства", !Eldaria.citizen(server, p.getUUID())));
        int rep = bank.work.stream().filter(w -> p.getUUID().equals(w.owner)).mapToInt(w -> w.rep).max().orElse(0);
        l.add(new Need("Трудовая репутация от 55 (сейчас " + rep + ")", rep >= 55));
        l.add(new Need("Залог " + DEPOSIT + " ₭ — вернут, если наберёте 20 %", Wallet.able(p) >= DEPOSIT));
        if (d.banUntil > day) {
            l.add(new Need("После прошлого срока подождать ещё " + (d.banUntil - day) + " дн.", false));
        }

        return l;
    }

    static String register(ServerPlayer p, PresidentData d) {
        for (Need n : needs(p)) {
            if (!n.ok) {
                return "Избирком отказал: " + n.text + ".";
            }
        }

        String why = Wallet.pay(p, DEPOSIT, "избирательный залог");
        if (why != null) {
            return why;
        }

        d.runner = p.getUUID();
        d.runName = p.getName().getString();
        d.stage = 1;
        d.signs = 0;
        d.program = -1;
        d.signed.clear();
        d.support = 30;
        d.setDirty();
        Messenger.post(p.level().getServer(), Messenger.POLITICS, "🗳 Новый кандидат в президенты — " + d.runName + ". Действующая власть: «Пусть попробует». Люди: «А что, и попробует»", true);
        return "Вы зарегистрированы! Нужно " + SIGNS + " подписей: подходите к соседям и жителям посёлков и нажимайте на них.";
    }

    static boolean running(ServerPlayer p) {
        PresidentData d = PresidentData.get(p.level().getServer());
        return p.getUUID().equals(d.runner) && d.stage > 0;
    }

    /** Кандидат подошёл к жителю: просит подпись или жмёт руку. true — разговор был об этом. */
    public static boolean meet(ServerPlayer p, net.minecraft.world.entity.Entity e) {
        if (!running(p) || Country.away(p)) {
            return false;
        }

        PresidentData d = PresidentData.get(p.level().getServer());
        String who = e.hasCustomName() ? e.getCustomName().getString() : "Житель";
        if (!d.signed.add(e.getUUID())) {
            return false;
        }

        boolean yes = p.getRandom().nextInt(100) < (d.stage == 1 ? 74 : 60 + d.support / 4);
        String line = Lines.pick(p, d.stage == 1 ? yes ? "vote.sign" : "vote.nosign" : yes ? "vote.shake" : "vote.noshake");
        if (e instanceof com.mavmavcat.domkredit.entity.ModNpc n) {
            n.sayTo(p, line);
            n.gesture(yes ? com.mavmavcat.domkredit.entity.Act.WAVE : com.mavmavcat.domkredit.entity.Act.CROSSED, 40, null);
        } else {
            ModChat.send(p, Component.literal("<" + who + "> " + line));
        }

        if (d.stage == 1) {
            d.signs += yes ? 2 : 0;
            signs(p, d);
        } else if (yes) {
            d.support = Math.min(70, d.support + 1);
        }

        d.setDirty();
        return true;
    }

    static void signs(ServerPlayer p, PresidentData d) {
        if (d.stage == 1 && d.signs >= SIGNS) {
            d.stage = 2;
            d.voteAt = now(p.level().getServer()) + 36000L;
            d.signed.clear();
            ModChat.send(p, tag("Подписи собраны! Кампания идёт до " + clock(d.voteAt) + " завтра или послезавтра: программа, плакаты, речь, дебаты и рукопожатия — в приложении «Выборы»."));
            Messenger.post(p.level().getServer(), Messenger.POLITICS, "🖊 " + d.runName + " сдаёт подписи в избирком. Все настоящие: одна даже с отпечатком варенья", true);
        } else if (d.stage == 1) {
            p.displayClientMessage(Component.literal("Подписей: " + Math.min(SIGNS, d.signs) + " из " + SIGNS).withStyle(ChatFormatting.GOLD), true);
        }

        d.setDirty();
    }

    private static void count(MinecraftServer server, PresidentData d, long now) {
        RandomSource r = server.overworld().getRandom();
        ServerPlayer p = server.getPlayerList().getPlayer(d.runner);
        if (p == null) {
            // подождём, пока кандидат вернётся: без него и считать скучно
            return;
        }

        int got = Math.max(3, Math.min(88, d.support + r.nextInt(13) - 6));
        String rival = d.who == null ? General.fill(server, "{pK}") : d.name;
        if (got >= 50) {
            Wallet.earn(p, DEPOSIT, "возврат избирательного залога");
            inaugurate(p, d, Math.min(80, 40 + got / 2), "За — " + got + " % голосов. Соперник (" + rival + ") поздравляет сквозь зубы");
        } else if (d.stage == 2 && got >= 40) {
            d.stage = 3;
            d.voteAt = now + 8000L;
            d.support += 5;
            d.setDirty();
            ModChat.send(p, tag("Первый тур: у вас " + got + " %. Вы во втором туре! Голосование через 8 часов — можно успеть пожать ещё рук."));
            Messenger.post(server, Messenger.POLITICS, "🗳 Второй тур: " + d.runName + " против " + rival + ". У избиркома закончились ручки, пишут карандашом", true);
        } else {
            boolean back = got >= 20;
            if (back) {
                Wallet.earn(p, DEPOSIT, "возврат избирательного залога");
            }

            d.runner = null;
            d.stage = 0;
            d.banUntil = today(server) + 2L;
            d.setDirty();
            ModChat.send(p, tag("Выборы проиграны: " + got + " % голосов. " + (back ? "Залог вернули" : "Залог остался избиркому") + ". Попробовать снова можно через два дня."));
            Messenger.post(server, Messenger.POLITICS, "🗳 Выборы позади: " + d.runName + " — " + got + " %. Побеждает " + rival + ". Кандидат обещает вернуться, избирком обещает новые ручки", true);
            BankService.sync(p, false, null);
        }
    }

    // ------------------------------------------------------------------ телефон

    public static JsonObject json(ServerPlayer p) {
        PresidentData d = PresidentData.get(p.level().getServer());
        JsonObject o = new JsonObject();
        o.addProperty("me", p.getUUID().equals(d.who));
        o.addProperty("run", p.getUUID().equals(d.runner) ? d.stage : 0);
        o.addProperty("alert", p.getUUID().equals(d.who) && (d.meetAt > 0L || General.pressed(p.level().getServer())) || p.getUUID().equals(d.runner) && d.stage > 1);
        return o;
    }

    // ------------------------------------------------------------------ проверки

    public static String debug(MinecraftServer server) {
        PresidentData d = PresidentData.get(server);
        return "президент " + (d.who == null ? "—" : d.name) + ", рейтинг " + d.rating + ", казна " + d.treasury + ", доверие " + d.trust + ", встреча " + (d.meetAt == 0L ? "—" : d.mname + " в " + clock(d.meetAt)) + ", колония " + d.care + ", фаза " + General.phase(server)
            + ", стадия " + d.stage + ", подписей " + d.signs + ", поддержка " + d.support;
    }

    public static void debugSet(MinecraftServer server, int rating, int treasury, int trust) {
        PresidentData d = PresidentData.get(server);
        d.rating = rating;
        d.treasury = treasury;
        d.trust = trust;
        d.setDirty();
    }

    /** Проверка: кандидат с готовыми подписями и такой поддержкой, голосование прямо сейчас. */
    /** Проверка: наступило утро. */
    public static void debugDay(MinecraftServer server) {
        daily(server, PresidentData.get(server));
    }

    public static void debugVote(ServerPlayer p, int support) {
        PresidentData d = PresidentData.get(p.level().getServer());
        d.runner = p.getUUID();
        d.runName = p.getName().getString();
        d.stage = 2;
        d.support = support;
        d.voteAt = now(p.level().getServer());
        d.setDirty();
    }

    public static int debugGuards() {
        return Fame.debugGuards();
    }

    /** Проверка: место рядом с соседом на встрече; pier — у воды. */
    public static Vec3 debugSeat(ServerPlayer p, boolean pier) {
        return Summit.debugSeat(p.level().getServer(), pier);
    }

    public static int debugCare(MinecraftServer server) {
        return PresidentData.get(server).care;
    }

    public static int[] debugAmmo(MinecraftServer server) {
        return PresidentData.get(server).ammo.clone();
    }

    /** Проверка: назначить встречу здесь и сейчас. */
    public static int[] debugMeet(ServerPlayer p, int kind) {
        PresidentData d = PresidentData.get(p.level().getServer());
        RoadNet.Node n = place(p, kind == 1);
        if (n == null) {
            return null;
        }

        set(d, n);
        d.meetKind = kind;
        d.auto = false;
        d.meetAt = now(p.level().getServer()) + 100L;
        d.setDirty();
        return new int[]{d.mx, d.my, d.mz};
    }
}

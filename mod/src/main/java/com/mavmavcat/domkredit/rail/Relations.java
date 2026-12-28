package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.market.Coin;
import com.mavmavcat.domkredit.market.MarketService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;

public final class Relations {
    public static final int NONE = 0;
    public static final int TALKS = 1;
    public static final int VISA_FREE = 2;
    public static final int SUSPEND = 3;
    public static final int CUSTOMS = 4;
    public static final int TRADE = 5;
    public static final List<Relations.Type> TYPES = new ArrayList<>(
        List.of(
            new Relations.Type(
                "МИД: начались переговоры с %w о безвизовом режиме",
                "Источник в МИДе: на этой неделе сядут за стол переговоров о безвизе с %w",
                "Наше правительство готово обсуждать безвиз с соседями",
                6,
                -1.0,
                4.0,
                0.0,
                1
            ),
            new Relations.Type(
                "Решено: безвиз с %w вводится через %n дн.",
                "Инсайд: безвиз с %w — дело решённое, объявят вот-вот",
                "Граница откроется: безвиз для соседей через %n дн.",
                10,
                -2.0,
                8.0,
                0.0,
                2
            ),
            new Relations.Type(
                "%c приостанавливает безвиз: через %n дн. — визовый режим. Действующие визы остаются в силе",
                "Слышал от пограничников: безвиз с %w скоро прикроют",
                "Правительство приостанавливает безвиз для соседей",
                -14,
                4.0,
                -9.0,
                0.0,
                3
            ),
            new Relations.Type(
                "Новые правила таможни %o: лимиты ввоза и вывоза изменены",
                "Таможня %o готовит новые правила — лимиты поменяют",
                "Таможня вводит новые правила для приезжих",
                -2,
                0.0,
                -2.0,
                0.0,
                4
            ),
            new Relations.Type(
                "Подписано торговое соглашение с %w: пошлины снижены",
                "По секрету: торговое соглашение с %w почти готово",
                "Торговое соглашение подписано — на рынке %T подешевеют товары",
                12,
                -3.0,
                9.0,
                -10.0,
                5
            ),
            new Relations.Type(
                "%c вводит пошлины на наши товары",
                "Слух из Минэкономики: %c готовит пошлины",
                "Мы защищаем свой рынок: пошлины на импорт",
                -10,
                3.0,
                -9.0,
                8.0,
                5
            ),
            new Relations.Type(
                "Инцидент на станции «%b»: проверки на границе усилены",
                "На «%b» что-то случилось, говорят, будут шмонать всех",
                "На границе задержаны нарушители, контроль усилен",
                -12,
                4.0,
                -7.0,
                0.0,
                0
            ),
            new Relations.Type(
                "Туристический сезон: в %t пустили дополнительные поезда",
                "Инсайд: на лето добавят электрички в %t",
                "Ждём гостей: сезон открыт, в %i праздник",
                5,
                -1.0,
                5.0,
                0.0,
                0
            ),
            new Relations.Type(
                "%c отозвала посла для консультаций", "Посла %o, по слухам, отзывают", "Наш посол вызван домой для консультаций", -18, 6.0, -12.0, 0.0, 0
            ),
            new Relations.Type(
                "Центробанк %o поднял ставку: талер укрепляется", "Говорят, их центробанк поднимет ставку", "Центробанк поднял ставку", 0, 5.0, -3.0, 0.0, 0
            )
        )
    );
    private static final String[] PANIC = new String[]{
        "СРОЧНО!!! Границу ЗАКРЫВАЮТ навсегда, электрички отменят ЗАВТРА!!!",
        "Талер обвалится в 10 раз — продавайте ВСЁ!!!",
        "Инопланетяне на станции «%b»?! Пограничники молчат!",
        "В %i запретили кур! Срочно вывозите своих!",
        "Говорят, за визу теперь берут алмазный блок!",
        "ВСЕХ, у кого есть талеры, будут проверять!!! Перешлите всем!",
        "Тоннель под горой ОБРУШИТСЯ, уже трещит!!!",
        "Шок: в %i отменили деньги, только бартер!"
    };

    /** Пока соседи в ссоре, про «электрички отменят завтра» и визы не пугают: их уже отменили. */
    private static final String[] PANIC_WAR = new String[]{
        "Сосед сказал, что ему сказали, что ВСЁ!!! Что именно — не сказали!!!",
        "Видели ТАНК!!! Оказалось, каток. Но ВДРУГ!!!",
        "Из города уходят кошки!!! Две! Одна вернулась!",
        "Соль, спички и мыло ЗАВТРА исчезнут!!! У меня уже 40 кило!!!",
        "Талер обвалится в 10 раз — продавайте ВСЁ!!!",
        "В %i запретили кур! Срочно вывозите своих!",
        "Говорят, свет отключат НАВСЕГДА!!! Заряжайте всё, даже чайник!",
        "Шок: в %i отменили деньги, только бартер!",
        "Ночью над крышей летал НЛО!!! А, это был аист. Но ночью!!!",
        "Кто-то купил ВЕСЬ скотч в магазине! Он что-то ЗНАЕТ!!!"
    };

    private Relations() {
    }

    private static String fill(String text, double days) {
        RailConfig c = RailConfig.get();
        return text.replace("%c", c.country)
            .replace("%o", c.countryOf)
            .replace("%w", c.countryWith())
            .replace("%T", c.city("а"))
            .replace("%i", c.city("е"))
            .replace("%b", c.borderStation)
            .replace("%t", c.foreignCity)
            .replace("%n", String.valueOf((int)Math.round(days)));
    }

    private static long now(MinecraftServer s) {
        return BankService.now(s);
    }

    static void daily(MinecraftServer server, Random rng) {
        RailConfig c = RailConfig.get();
        Country co = Country.get(server);
        if (rng.nextDouble() < 1.0 / Math.max(1, c.eventEveryDays)) {
            schedule(server, pick(co, rng, cold(server)), rng, false);
        }

        if (rng.nextDouble() < c.insiderFakeChance) {
            schedule(server, cold(server) ? pick(co, rng, true) : rng.nextInt(TYPES.size()), rng, true);
        }

        String[] l = cold(server) ? PANIC_WAR : PANIC;
        int first = rng.nextInt(l.length);
        Messenger.post(server, 2, fill(l[first], 0.0));
        if (rng.nextBoolean()) {
            Messenger.post(server, 2, fill(l[(first + 1 + rng.nextInt(l.length - 1)) % l.length], 0.0));
        }
    }

    /** Соседям сейчас не до дружбы: назревает война, она идёт или только что стихла. */
    private static boolean cold(MinecraftServer server) {
        com.mavmavcat.domkredit.war.WarData d = com.mavmavcat.domkredit.war.WarData.get(server);
        return d.phase != com.mavmavcat.domkredit.war.WarData.PEACE || d.omenAt > 0L;
    }

    private static int pick(Country co, Random rng, boolean cold) {
        for (int tries = 0; tries < 10; tries++) {
            int i = rng.nextInt(TYPES.size());
            int action = TYPES.get(i).action();
            if (cold && TYPES.get(i).relations() >= 0) {
                // в кризис и войну не подписывают соглашений и не открывают туристический сезон
                continue;
            }

            if (action != 2
                && (action != 1 || !co.visaFree)
                && (action != 3 || co.visaFree)
                && (action != 3 || co.relations <= 50 || !(rng.nextDouble() < 0.7))) {
                return i;
            }
        }

        return 6;
    }

    public static void schedule(MinecraftServer server, int type, Random rng, boolean fake) {
        RailConfig c = RailConfig.get();
        Country co = Country.get(server);
        long t = now(server);
        Relations.Pending p = new Relations.Pending();
        p.type = Math.floorMod(type, TYPES.size());
        p.fake = fake;
        p.officialAt = t + (long)(c.officialDelayHours * 1000.0);
        if (fake || rng.nextDouble() < c.insiderAccuracy) {
            p.insiderAt = t + 100L + rng.nextInt((int)Math.max(1.0, c.officialDelayHours * 500.0));
        }

        if (!fake && rng.nextDouble() < c.panicGuessChance) {
            p.panicAt = t + 50L + rng.nextInt((int)Math.max(1.0, c.officialDelayHours * 700.0));
        }

        Relations.Type ty = TYPES.get(p.type);
        if (ty.action() == 2 || ty.action() == 3) {
            p.param = c.regimeDelayDays;
            p.applyAt = p.officialAt + c.regimeDelayDays * 24000L;
        } else if (ty.action() == 4) {
            p.param = rng.nextBoolean() ? 0.6 + rng.nextDouble() * 0.25 : 1.2 + rng.nextDouble() * 0.4;
        }

        co.pending.add(p);
        co.setDirty();
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 7 && !Country.get(server).pending.isEmpty()) {
            processAll(server);
        }
    }

    private static void official(MinecraftServer server, Country co, Relations.Type ty, Relations.Pending p, Random rng) {
        RailConfig c = RailConfig.get();
        String text = fill(ty.official(), p.param);
        co.relations = Math.max(0, Math.min(100, co.relations + ty.relations()));
        Messenger.post(server, 0, text, Math.abs(ty.relations()) >= 10 || ty.action() == 2 || ty.action() == 3);
        Messenger.post(server, 3, fill(ty.neighbor(), p.param));
        if (ty.fx() != 0.0) {
            co.rate = Math.max(0.1, co.rate * (1.0 + ty.fx() / 100.0));
            Messenger.post(
                server,
                0,
                String.format(Locale.ROOT, "Нацбанк: курс %s — %.2f ₭ (%s%.0f%%).", c.currency + "а", co.rate, ty.fx() > 0.0 ? "+" : "−", Math.abs(ty.fx()))
            );
        }

        if (ty.market() != 0.0) {
            co.marketFactor = Math.max(0.5, Math.min(2.0, co.marketFactor * (1.0 + ty.market() / 100.0)));
            Messenger.post(
                server,
                3,
                String.format(Locale.ROOT, "Рынок %s: цены %s на %.0f%%.", c.city("а"), ty.market() > 0.0 ? "выросли" : "снизились", Math.abs(ty.market()))
            );
        }

        if (ty.coins() != 0.0) {
            for (String tk : c.sensitiveCoins) {
                Coin coin = Coin.byTicker(tk);
                if (coin != null) {
                    double pct = ty.coins() * c.sensitiveCoinFactor * (0.8 + rng.nextDouble() * 0.4);
                    MarketService.politicsNews(server, coin, Math.log1p(pct / 100.0), text);
                }
            }
        }

        switch (ty.action()) {
            case 1:
                if (rng.nextDouble() < c.talksSuccess) {
                    Relations.Pending q = new Relations.Pending();
                    q.type = indexOf(2);
                    q.officialAt = now(server) + 24000L;
                    q.insiderAt = rng.nextDouble() < c.insiderAccuracy ? now(server) + 12000L : -1L;
                    q.param = c.regimeDelayDays;
                    q.applyAt = q.officialAt + c.regimeDelayDays * 24000L;
                    co.pending.add(q);
                }
                break;
            case 2:
            case 3:
                Messenger.post(server, 4, text);
                break;
            case 4:
                co.customsFactor = Math.max(0.3, Math.min(3.0, p.param));
                Messenger.post(
                    server, 4, "Новые правила таможни: лимиты " + (p.param < 1.0 ? "снижены" : "повышены") + " — теперь " + RailBorder.limitsText(server) + "."
                );
                Messenger.pin(server, 4, "Лимиты таможни: " + RailBorder.limitsText(server) + ". Сверх — декларация и пошлина.");
        }
    }

    /** Указ президента: визы вводят и отменяют сразу, без недель согласований. */
    public static void order(MinecraftServer server, boolean free) {
        regime(server, Country.get(server), free);
    }

    static void regime(MinecraftServer server, Country co, boolean free) {
        RailConfig c = RailConfig.get();
        if (co.visaFree != free) {
            co.visaFree = free;
            if (!free) {
                co.graceUntil = BankService.dayIndex(now(server)) + c.leaveDays;
            }

            String text = free
                ? "С сегодняшнего дня действует безвиз с "
                    + c.countryWith()
                    + ": "
                    + c.visaFreeDays
                    + " дней из "
                    + c.visaFreeWindow
                    + " — только с загранпаспортом."
                : "С сегодняшнего дня для въезда в " + c.countryIn + " нужна виза. Кто там по безвизу — " + c.leaveDays + " дн. на выезд.";
            Messenger.post(server, 0, text, true);
            Messenger.post(server, 4, text);
            Messenger.pin(server, 0, free ? "Режим: безвиз (" + c.visaFreeDays + " из " + c.visaFreeWindow + " дней)." : "Режим: нужна виза (Дія → Подорожі).");
            co.setDirty();
        }
    }

    private static int indexOf(int action) {
        for (int i = 0; i < TYPES.size(); i++) {
            if (TYPES.get(i).action() == action) {
                return i;
            }
        }

        return 0;
    }

    public static void debugNow(MinecraftServer server, int i) {
        Country co = Country.get(server);
        Relations.Pending p = new Relations.Pending();
        p.type = Math.floorMod(i, TYPES.size());
        Relations.Type ty = TYPES.get(p.type);
        RailConfig c = RailConfig.get();
        p.officialAt = now(server);
        p.insiderAt = now(server);
        if (ty.action() == 2 || ty.action() == 3) {
            p.param = c.regimeDelayDays;
            p.applyAt = p.officialAt + c.regimeDelayDays * 24000L;
        } else if (ty.action() == 4) {
            p.param = 0.7;
        }

        co.pending.add(p);
        co.setDirty();
        tick0(server);
    }

    public static int pending(MinecraftServer server) {
        return Country.get(server).pending.size();
    }

    public static void tick0(MinecraftServer server) {
        processAll(server);
    }

    private static void processAll(MinecraftServer server) {
        Country co = Country.get(server);
        long t = now(server);
        Random rng = new Random(t * 31L + co.pending.size());

        for (Relations.Pending p : new ArrayList<>(co.pending)) {
            Relations.Type ty = TYPES.get(Math.floorMod(p.type, TYPES.size()));
            if (p.insiderAt >= 0L && !p.insiderDone && t >= p.insiderAt) {
                p.insiderDone = true;
                Messenger.post(server, 1, fill(ty.insider(), p.param));
            }

            if (p.panicAt >= 0L && !p.panicDone && t >= p.panicAt) {
                p.panicDone = true;
                Messenger.post(server, 2, "СЛИВ!!! " + fill(ty.official(), p.param).toUpperCase(Locale.ROOT) + "!!!");
            }

            if (!p.officialDone && t >= p.officialAt) {
                p.officialDone = true;
                if (p.fake) {
                    if (p.insiderDone) {
                        Messenger.post(server, 1, "Уточнение: информация «" + fill(ty.insider(), p.param) + "» не подтвердилась. Приносим извинения.");
                    }

                    co.pending.remove(p);
                    continue;
                }

                if (cold(server) && ty.relations() > 0) {
                    // договаривались до ссоры — теперь не до того
                    Messenger.post(server, 0, "МИД: «" + fill(ty.official(), p.param).replaceAll("[.]$", "") + "» — отложено до лучших времён. Сторонам сейчас не до этого.");
                    co.pending.remove(p);
                    continue;
                }

                official(server, co, ty, p, rng);
            }

            if (p.officialDone && p.applyAt >= 0L && !p.applied && t >= p.applyAt) {
                if (ty.action() == 2 && cold(server)) {
                    // безвиз вступит в силу, когда всё уляжется
                    p.applyAt = t + 24000L;
                    continue;
                }

                p.applied = true;
                regime(server, co, ty.action() == 2);
            }

            if (p.officialDone && (p.applyAt < 0L || p.applied)) {
                co.pending.remove(p);
            }
        }

        co.setDirty();
    }

    static final class Pending {
        int type;
        long insiderAt = -1L;
        long officialAt;
        long applyAt = -1L;
        boolean insiderDone;
        boolean officialDone;
        boolean applied;
        boolean fake;
        long panicAt = -1L;
        boolean panicDone;
        double param;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("type", this.type);
            t.putLong("ins", this.insiderAt);
            t.putLong("off", this.officialAt);
            t.putLong("app", this.applyAt);
            t.putBoolean("insD", this.insiderDone);
            t.putBoolean("offD", this.officialDone);
            t.putBoolean("appD", this.applied);
            t.putBoolean("fake", this.fake);
            t.putLong("pan", this.panicAt);
            t.putBoolean("panD", this.panicDone);
            t.putDouble("param", this.param);
            return t;
        }

        static Relations.Pending load(CompoundTag t) {
            Relations.Pending p = new Relations.Pending();
            p.type = t.getIntOr("type", 0);
            p.insiderAt = t.getLongOr("ins", -1L);
            p.officialAt = t.getLongOr("off", 0L);
            p.applyAt = t.getLongOr("app", -1L);
            p.insiderDone = t.getBooleanOr("insD", false);
            p.officialDone = t.getBooleanOr("offD", false);
            p.applied = t.getBooleanOr("appD", false);
            p.fake = t.getBooleanOr("fake", false);
            p.panicAt = t.getLongOr("pan", -1L);
            p.panicDone = t.getBooleanOr("panD", false);
            p.param = t.getDoubleOr("param", 0.0);
            return p;
        }
    }

    public record Type(String official, String insider, String neighbor, int relations, double fx, double coins, double market, int action) {
    }
}

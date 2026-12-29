package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.rail.CityFront;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailRoad;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.rail.Relations;
import com.mavmavcat.domkredit.rail.Travel;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.war.General;
import com.mavmavcat.domkredit.war.WarData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Кабинет президента в телефоне: телефонная книга, казна, стройки, указы, война и мир, кортеж. Здесь же — штаб кандидата. */
public final class Office {
    /** Номер окна вместо собеседника. */
    public static final int ID = -2;

    private static final Map<UUID, Nav> NAV = new HashMap<>();
    private static final Map<UUID, Ask> ASKS = new HashMap<>();
    private static int serial = 1;

    private Office() {
    }

    static void reset() {
        NAV.clear();
        ASKS.clear();
    }

    /** На какой странице кабинета сейчас и что выбрано. */
    private static final class Nav {
        String page = "";
        int group;
        General.Aim aim;
        boolean volley;
        Board board;
    }

    /** Окно с кнопками: каждая кнопка — действие на сервере, ответ — строка или null. */
    static final class Board {
        final ServerPlayer p;
        final Menu menu;
        final List<Supplier<String>> acts = new ArrayList<>();
        final int no = serial = serial % 800 + 1;

        Board(ServerPlayer p, String title) {
            this.p = p;
            this.menu = new Menu(ID, title).leave("Закрыть");
        }

        Board(ServerPlayer p, Menu menu) {
            this.p = p;
            this.menu = menu;
        }

        Board line(String text) {
            this.menu.line(text);
            return this;
        }

        Board act(String text, String note, boolean on, Supplier<String> what) {
            this.menu.item(this.no, this.acts.size(), text, note, on);
            this.acts.add(what);
            return this;
        }

        Board go(String text, String note, String page) {
            return this.act(text, note, true, () -> {
                nav(this.p).page = page;
                return null;
            });
        }
    }

    static Nav nav(ServerPlayer p) {
        return NAV.computeIfAbsent(p.getUUID(), k -> new Nav());
    }

    /** Окно собеседника с кнопками-действиями: запомнить, что на них висит. */
    static Menu keep(ServerPlayer p, Board b) {
        nav(p).board = b;
        return b.menu;
    }

    /** Нажали кнопку в окне собеседника. null — кнопка не из этого окна. */
    static String[] press(ServerPlayer p, int a, int b) {
        Board q = nav(p).board;
        return q == null || q.no != a || b < 0 || b >= q.acts.size() ? null : new String[]{q.acts.get(b).get()};
    }

    // ------------------------------------------------------------------ вопросы посреди сцены

    private static final class Ask {
        final Event s;
        final String title;
        final List<String> lines;
        final List<Event.Option> options;
        final int def;
        boolean done;

        Ask(Event s, String title, List<String> lines, List<Event.Option> options, int def) {
            this.s = s;
            this.title = title;
            this.lines = lines;
            this.options = options;
            this.def = def;
        }

        void pick(int i) {
            if (!this.done) {
                this.done = true;
                Event.Option o = this.options.get(i < 0 || i >= this.options.size() ? this.def : i);
                this.s.nest(o.then());
            }
        }
    }

    /** Шаг сцены: собеседник спрашивает, ответ — кнопкой. Молчание — вариант def. */
    static void ask(Event s, Supplier<? extends ModNpc> who, String title, int ticks, int def, Supplier<List<String>> lines, Supplier<List<Event.Option>> options) {
        Ask[] a = new Ask[1];
        s.then("вопрос", ticks + 30, () -> {
            a[0] = new Ask(s, title, lines.get(), options.get(), def);
            ASKS.put(s.who, a[0]);
            ModNpc n = who.get();
            if (n != null && n.isAlive()) {
                n.sayTo(s.p, a[0].lines.get(0));
                if (n.isPuppet()) {
                    n.lookAt(s.p.position());
                }
            }

            show(s.p, a[0]);
        }, () -> {
            if (!a[0].done && s.age > ticks) {
                a[0].pick(-1);
                Menu.close(s.p);
            }

            if (a[0].done) {
                ASKS.remove(s.who, a[0]);
            }

            return a[0].done;
        });
    }

    private static void show(ServerPlayer p, Ask a) {
        Menu m = new Menu(ID, a.title);
        a.lines.forEach(m::line);
        for (int i = 0; i < a.options.size(); i++) {
            Event.Option o = a.options.get(i);
            m.item(900, i, o.text(), o.note(), o.on());
        }

        Menu.open(p, m.leave("Промолчать"), null);
    }

    /** Проверка: вопрос на экране. */
    public static boolean debugAsked(ServerPlayer p) {
        Ask a = ASKS.get(p.getUUID());
        return a != null && !a.done && a.s.age > 20;
    }

    /** Проверка: какой вопрос сейчас задан и ответ на него. */
    public static String debugAsk(ServerPlayer p, int i) {
        Ask a = ASKS.get(p.getUUID());
        if (a == null || a.done) {
            return null;
        }

        String t = a.title + ": " + a.lines.get(0) + " → " + a.options.get(Math.floorMod(i, a.options.size())).text();
        a.pick(Math.floorMod(i, a.options.size()));
        Menu.close(p);
        return t;
    }

    // ------------------------------------------------------------------ нажатия

    public static void act(ServerPlayer p, int a, int b) {
        Ask q = ASKS.get(p.getUUID());
        if (q != null && !q.done && !q.s.over()) {
            if (a == Life.CHOICE) {
                q.pick(b);
                Menu.close(p);
            } else {
                show(p, q);
            }

            return;
        }

        if (a == Life.CHOICE) {
            return;
        }

        if (a == 0) {
            // иконка в телефоне
            nav(p).page = "";
            open(p, null);
            return;
        }

        String[] r = press(p, a, b);
        if (nav(p).page != null) {
            open(p, r == null ? null : r[0]);
        } else {
            Menu.close(p);
            if (r != null && r[0] != null) {
                ModChat.send(p, President.tag(r[0]));
            }
        }
    }

    static void open(ServerPlayer p, String toast) {
        MinecraftServer server = p.level().getServer();
        PresidentData d = PresidentData.get(server);
        President.sync(d);
        Nav n = nav(p);
        if (n.page == null) {
            n.page = "";
        }

        if (LawService.jailed(p)) {
            Menu.close(p);
            return;
        }

        n.board = President.is(p) ? cabinet(p, d, n, server) : campaign(p, d, n);
        Menu.open(p, n.board.menu, toast);
    }

    /** Закрыть кабинет: началось что-то живое. */
    private static String shut(ServerPlayer p, String text) {
        nav(p).page = null;
        return text;
    }

    // ------------------------------------------------------------------ штаб кандидата

    private static Board campaign(ServerPlayer p, PresidentData d, Nav n) {
        MinecraftServer server = p.level().getServer();
        long day = President.today(server);
        if (!p.getUUID().equals(d.runner)) {
            Board b = new Board(p, "Выборы президента Кредитограда");
            if (Rada.where(server, p) != null) {
                b.line("Верховная Рада открыта для всех: " + Rada.where(server, p) + ".");
            }

            b.line("Сейчас страной правит " + (d.who == null ? General.fill(server, "{pK}") : d.name) + ". Условия для кандидата:");
            boolean all = true;
            for (President.Need q : President.needs(p)) {
                b.line((q.ok() ? "✔ " : "✘ ") + q.text());
                all &= q.ok();
            }

            b.act("Подать документы", all ? "Залог спишут с карты, дальше — подписи." : "Сначала выполните условия выше.", all, () -> President.register(p, d));
            return b;
        }

        Board b = new Board(p, "Штаб кандидата: " + d.runName);
        if (d.stage == 1) {
            b.line("Подписей: " + d.signs + " из " + President.SIGNS + ". Подходите к соседям и жителям посёлков в Кредитограде и нажимайте на них.");
            boolean can = d.fresh(PresidentData.HELPERS, day);
            b.act("Нанять сборщиков — 60 ₭", can ? "Обойдут подъезды и принесут 8 подписей. Раз в день." : "Сегодня уже обошли всех, кто открыл дверь.", can, () -> {
                String why = Wallet.pay(p, 60, "сборщики подписей");
                if (why == null) {
                    d.done(PresidentData.HELPERS, day);
                    d.signs += 8;
                    President.signs(p, d);
                }

                return why != null ? why : "Восемь подписей. Одна — кота, но кот настаивал.";
            });
        } else {
            b.line("Поддержка: около " + d.support + " %. " + (d.stage == 3 ? "Второй тур" : "Голосование") + " в " + President.clock(d.voteAt) + (d.voteAt - President.now(server) > President.DAY ? " (не сегодня)" : "") + ". Нужно больше половины.");
            if (d.program < 0) {
                b.line("Программа — главное. Люди слушают то, что болит.");
                int war = General.phase(server);
                String[] names = {"«Экономика и кексы»", "«Мир и рыбалка»", "«Сила и порядок»"};
                String[] notes = {"Работает почти всегда.", war >= WarData.TENSION ? "Сейчас людям это нужнее всего." : "Люди и так живут мирно.", war == WarData.WAR ? "На войне многим нравится." : "В мирное время пугает бабушек."};
                int[] gain = {8, war >= WarData.TENSION ? General.mood(server, 0) / 6 : 4, war == WarData.WAR ? (100 - General.mood(server, 0)) / 5 : 2};
                for (int i = 0; i < 3; i++) {
                    int k = i;
                    b.act("Программа " + names[i], notes[i], true, () -> {
                        d.program = k;
                        d.support += gain[k];
                        d.setDirty();
                        return "Программу напечатали. С обратной стороны — рецепт кекса.";
                    });
                }
            }

            spend(b, d, day, PresidentData.POSTER, "Расклеить плакаты — 50 ₭", 50, 4, "На каждом столбе — вы. Голуби уже дорисовали усы.");
            spend(b, d, day, PresidentData.GIFT, "Починить качели во дворах — 90 ₭", 90, 7, "Качели не скрипят. Дети за вас, но у детей нет голоса. Зато он есть у бабушек.");
            boolean talk = d.fresh(PresidentData.RALLY, day);
            b.act("Речь на площади", talk ? "Три минуты, один микрофон. Раз в день." : "Сегодня уже выступали.", talk, () -> {
                d.done(PresidentData.RALLY, day);
                int by = p.getRandom().nextInt(100) < 72 ? 5 : -2;
                d.support += by;
                d.setDirty();
                return by > 0 ? "Аплодировали! Микрофон фонил, но искренне." : "Перепутали листочки и прочитали список покупок. Молоко людям понравилось.";
            });
            if (d.fresh(PresidentData.DEBATE, -7L - d.terms)) {
                b.go("Дебаты", "Один раз за кампанию: три вопроса в прямом эфире.", "дебаты");
            }
        }

        b.act("Снять кандидатуру", "Залог не вернут.", true, () -> {
            d.runner = null;
            d.stage = 0;
            d.setDirty();
            return "Вы вышли из гонки. Плакаты просьба снять за собой.";
        });
        if (n.page.startsWith("дебаты") && d.stage >= 2) {
            return debate(p, d, n);
        }

        return b;
    }

    private static void spend(Board b, PresidentData d, long day, int what, String text, int cost, int gain, String done) {
        boolean can = d.fresh(what, day);
        b.act(text, can ? "Плюс к поддержке. Раз в день." : "Сегодня уже сделано.", can && Wallet.able(b.p) >= cost, () -> {
            String why = Wallet.pay(b.p, cost, "предвыборная кампания");
            if (why == null) {
                d.done(what, day);
                d.support += gain;
                d.setDirty();
            }

            return why != null ? why : done;
        });
    }

    private static final String[][] DEBATE = {
        {"Ведущая: почему на дорогах ямы?", "Потому что их считают, а не чинят. Починим|4", "Это не ямы, а резерв пруда|1", "Соперник сам в одной живёт|-2"},
        {"Соперник: у вас нет опыта!", "Зато у меня нет и ваших долгов|4", "Опыт — это имя, которым называют ошибки|2", "Сам дурак|-3"},
        {"Звонок в студию: а что насчёт соседей?", "Дружить и держать порох сухим|3", "Позову их президента на рыбалку|4", "Каких соседей?|-4"}
    };

    private static Board debate(ServerPlayer p, PresidentData d, Nav n) {
        int k = n.page.length() - "дебаты".length();
        String[] q = DEBATE[Math.min(k, 2)];
        Board b = new Board(p, "Дебаты в прямом эфире");
        b.line(q[0]);
        for (int i = 1; i < q.length; i++) {
            String[] o = q[i].split("\\|");
            b.act(o[0], "", true, () -> {
                d.support += Integer.parseInt(o[1]);
                n.page += "+";
                boolean over = k >= 2;
                if (over) {
                    d.done(PresidentData.DEBATE, -7L - d.terms);
                    n.page = "";
                }

                d.setDirty();
                return Integer.parseInt(o[1]) > 2 ? "Зал аплодирует." : Integer.parseInt(o[1]) > 0 ? "Зал хихикнул. Засчитано." : "Тишина. Где-то упал стул.";
            });
        }

        return b;
    }

    // ------------------------------------------------------------------ кабинет

    private static Board cabinet(ServerPlayer p, PresidentData d, Nav n, MinecraftServer server) {
        return switch (n.page) {
            case "книга" -> book(p, d, server);
            case "сосед" -> neighbour(p, d, server);
            case "война" -> war(p, d, n, server);
            case "цели" -> groups(p, d, n, server);
            case "цель" -> aims(p, d, n, server);
            case "оружие" -> arms(p, d, n, server);
            case "склад" -> store(p, d);
            case "казна" -> money(p, d, server);
            case "стройки" -> build(p, d, server);
            case "указы" -> laws(p, d, server);
            case "кортеж" -> trip(p, d, server);
            case "пресса" -> press(p, d, server);
            case "колония" -> colony(p, d, server);
            case "отставка" -> quit(p, d, server);
            default -> {
                Board s = Rada.page(p, d, n.page, server);
                s = s != null ? s : State.page(p, d, n.page, server);
                yield s != null ? s : home(p, d, server);
            }
        };
    }

    private static Board home(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long left = Math.max(1L, (d.until - President.now(server) + President.DAY - 1L) / President.DAY);
        Board b = new Board(p, "Президент Кредитограда");
        b.line(d.name + " · до конца срока " + left + " дн.");
        b.line("Рейтинг " + d.rating + " % · казна " + d.treasury + " ₭ · отношения со Штайнбургом " + Country.get(server).relations + " из 100");
        b.line(General.status(server) + (d.meetAt > 0L ? ". " + (d.meetKind == 1 ? "Рыбалка" : "Встреча") + ": «" + d.mname + "» в " + President.clock(d.meetAt) : ""));
        b.go("Государство" + (d.folders > 0 ? " · папок: " + d.folders : ""), "Папки, парламент, министры, разведка, праздники, рубильник.", "государство");
        b.go("Телефонная книга", "Президент Штайнбурга, министры, начальник колонии.", "книга");
        b.go("Война и мир", "Ультиматумы, цели, пуски, перемирие.", "война");
        b.go("Казна и налоги", "", "казна");
        b.go("Стройки", "", "стройки");
        b.go("Указы", "Граница, пошлины, амнистия, день кекса.", "указы");
        b.go("Кортеж", "Поехать куда угодно, хоть сто раз в день.", "кортеж");
        b.go("Пресса и обращения", "", "пресса");
        b.go("Отставка", "", "отставка");
        return b;
    }

    private static Board book(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Board b = new Board(p, "Телефонная книга");
        b.line("Прямые номера. Гудков не бывает: берут с первого.");
        b.go("Штайнбург — " + General.enemy(server), "Президент соседей. Доверие " + trust(d.trust) + ".", "сосед");
        b.go("Оборона — генерал Щитов", "Склад, цели, кто отдаёт приказ.", "война");
        b.go("Финансы — Казначеева", "Налоги, казна.", "казна");
        b.go("Стройки — Дорожкин", "Министр инфраструктуры. Каска при себе.", "стройки");
        b.go("Иностранные дела — Посланникова", "Визы, пошлины, указы.", "указы");
        b.go("Пресс-секретарь — Громкова", "Обращения и рейтинг.", "пресса");
        b.go("Колония № 7 — подполковник Суров", d.warned ? "Знает, что вы приедете." : "Можно предупредить о визите. А можно не предупреждать.", "колония");
        return back(b, "");
    }

    static void page(ServerPlayer p, String page) {
        nav(p).page = page;
    }

    private static Board back(Board b, String page) {
        return b.go("← Назад", "", page);
    }

    static String trust(int t) {
        return t >= 75 ? "почти друзья" : t >= 55 ? "хорошее" : t >= 35 ? "осторожное" : t >= 15 ? "холодное" : "ледяное";
    }

    // ------------------------------------------------------------------ президент Штайнбурга

    private static Board neighbour(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long day = President.today(server);
        int phase = General.phase(server);
        boolean war = phase == WarData.WAR;
        String who = General.enemy(server);
        Board b = new Board(p, "На линии — " + who);
        b.line("Президент Штайнбурга · доверие " + d.trust + " %, " + trust(d.trust) + ".");
        b.line(General.status(server) + ". За мир у них " + General.mood(server, 1) + " % людей.");
        boolean chat = d.fresh(PresidentData.PHONE, day);
        b.act("Просто поболтать", chat ? "Как семья, как погода, как ракеты." : "Сегодня уже болтали: ещё один звонок — и это слежка.", chat, () -> {
            d.done(PresidentData.PHONE, day);
            boolean ok = !war || p.getRandom().nextInt(100) < 45;
            d.trust(ok ? 4 : -1);
            return who + ": «" + Lines.pick(p, war ? "pres.call.war" : d.trust >= 55 ? "pres.call.friend" : "pres.call") + "»";
        });
        boolean busy = d.meetAt > 0L;
        b.act("Предложить встречу", busy ? "Уже договорились: «" + d.mname + "», " + President.clock(d.meetAt) + "." : "Настоящую: место, время, рукопожатие и три часа споров.", !busy, () -> {
            RoadNet.Node q = President.place(p, false);
            if (q == null) {
                return "Дороги ещё не построены — встречаться негде.";
            }

            int want = d.trust + General.mood(server, 1) / 2 + (int)(General.strain(server, 1) * 40.0) - (war ? 25 : 0);
            if (want < 22 + p.getRandom().nextInt(20)) {
                d.trust(-1);
                return who + ": «" + Lines.pick(p, "pres.meet.no") + "»";
            }

            agree(p, d, server, q, 0);
            return who + ": «" + Lines.pick(p, "pres.meet.yes") + "» Место: «" + d.mname + "», в " + President.clock(d.meetAt) + ".";
        });
        boolean fish = d.fresh(PresidentData.FISH, day);
        b.act("Позвать на рыбалку", busy ? "Сначала разберитесь с назначенной встречей." : !fish ? "Сегодня уже рыбачили. Рыба тоже хочет мира." : "Два стула, две удочки и ни одного советника.", !busy && fish, () -> {
            RoadNet.Node q = President.place(p, true);
            if (q == null) {
                return "На карте нет озера с мостками. Придётся дружить на суше.";
            } else if (d.trust < (war ? 62 : phase == WarData.PEACE ? 25 : 40)) {
                d.trust(-1);
                return who + ": «" + Lines.pick(p, war ? "pres.fish.war" : "pres.fish.no") + "»";
            }

            agree(p, d, server, q, 1);
            return who + ": «" + Lines.pick(p, "pres.fish.yes") + "» Озеро: «" + d.mname + "», в " + President.clock(d.meetAt) + ".";
        });
        if (war) {
            boolean can = d.fresh(PresidentData.TALK, day);
            b.act("Предложить перемирие по телефону", can ? "На сутки. По телефону соглашаются неохотно." : "Сегодня уже предлагали.", can, () -> {
                d.done(PresidentData.TALK, day);
                if (d.trust + General.mood(server, 1) / 2 + General.strain(server, 1) * 60.0 > 62 + p.getRandom().nextInt(40)) {
                    General.truce(server, 1, d.trust > 45);
                    d.rate(4);
                    return who + ": «Сутки. И ни минутой меньше».";
                }

                return who + ": «" + Lines.pick(p, "pres.truce.no") + "»";
            });
        }

        boolean threat = d.fresh(PresidentData.THREAT, day);
        b.act("Пригрозить", threat ? "«Ещё одна выходка — и…» Может испугаться, а может и нет." : "Сегодня уже грозили. Дважды — это уже песня.", threat, () -> {
            d.done(PresidentData.THREAT, day);
            d.trust(-9);
            General.relations(server, -5);
            if (phase == WarData.TENSION && p.getRandom().nextInt(100) < 30) {
                d.rate(3);
                General.settle(server, "После разговора на повышенных тонах стороны развели войска. О чём кричали — не говорят", 42);
                return who + ": «Хорошо, хорошо. Отводим. Но вы так и знайте!»";
            }

            return who + ": «" + Lines.pick(p, "pres.threat") + "»";
        });
        b.act("Обозвать", "Недипломатично. Зато от души.", true, () -> {
            d.trust(-16);
            General.relations(server, -9);
            d.rate(p.getRandom().nextInt(3) == 0 ? 2 : -2);
            if (p.getRandom().nextInt(3) == 0) {
                General.post(server, "📞 Запись разговора президентов утекла в сеть. Самое приличное слово там — «кекс»", true);
            }

            return who + ": «" + Lines.pick(p, "pres.insult") + "»";
        });
        State.neighbour(b, p, d, server);
        return back(b, "книга");
    }

    /** Договорились: место на карте, время — через пару минут, чтобы успеть доехать. */
    private static void agree(ServerPlayer p, PresidentData d, MinecraftServer server, RoadNet.Node q, int kind) {
        President.set(d, q);
        d.meetKind = kind;
        d.auto = false;
        d.meetAt = President.now(server) + 2400L;
        d.setDirty();
        Guide.point(p, d.mx + 0.5, d.my, d.mz + 0.5, kind == 1 ? "Рыбалка" : "Встреча");
        General.post(server, kind == 1 ? "🎣 {pK} и {pS} едут на рыбалку: «" + d.mname + "». Прессу просят не шуметь, рыбу — не разглашать" : "🤝 {pK} и {pS} встретятся сегодня: «" + d.mname + "», " + President.clock(d.meetAt) + ". Журналисты уже занимают кусты", true);
    }

    // ------------------------------------------------------------------ война и мир

    private static Board war(ServerPlayer p, PresidentData d, Nav n, MinecraftServer server) {
        int phase = General.phase(server);
        Board b = new Board(p, "Война и мир");
        b.line(General.status(server) + ". За мир у нас " + General.mood(server, 0) + " % людей, у них " + General.mood(server, 1) + " %.");
        if (phase == WarData.WAR) {
            b.line("Наш запас ракет — " + General.power(server, 0) + " %. " + (d.orders ? "Стреляем только по вашему приказу." : "Генштаб отвечает сам, пока есть чем: бой длится минуты три-четыре, потом обе стороны перезаряжаются."));
        }

        if (General.pressed(server)) {
            b.act("Принять условия Штайнбурга", "Войны не будет. Рейтинг пострадает.", true, () -> {
                General.settle(server, "{K} принял условия {Sа}. Войны не будет, споры — будут", 50);
                d.rate(General.mood(server, 0) >= 60 ? -4 : -12);
                d.trust(8);
                return "Ультиматум снят. Генералы вздыхают, мамы — тоже, но радостно.";
            });
            b.act("Отказать", "Скорее всего — война, когда выйдет срок.", true, () -> {
                d.rate(3);
                General.post(server, "✋ {pK} [pK:ответил/ответила] на ультиматум одним словом. Слово цензура не пропустила", true);
                return "Ответ отправлен. Срок ультиматума идёт.";
            });
        }

        if (phase == WarData.PEACE) {
            b.act("Потребовать своё и стянуть войска", "Ссора. Отношения просядут, дальше — ультиматум или разговор.", true, () -> {
                String why = General.quarrel(server);
                if (why == null) {
                    d.trust(-14);
                    d.rate(General.mood(server, 0) > 60 ? -5 : 2);
                }

                return why != null ? why : "Приказ отдан. Соседи уже считают наши грузовики.";
            });
        } else if (phase == WarData.TENSION) {
            b.act("Предъявить ультиматум", "Восемь часов на ответ, потом — война.", true, () -> {
                String why = General.ultimatum(server);
                d.trust(why == null ? -10 : 0);
                return why != null ? why : "Ультиматум вручён. Посол читал его дважды: первый раз — вверх ногами.";
            });
            b.act("Отвести войска", "Спокойно и без победных речей.", true, () -> {
                General.settle(server, "{K} отводит войска. Козы на границе вздохнули первыми", 48);
                d.trust(7);
                d.rate(1);
                return "Войска возвращаются. Кашу доедят дома.";
            });
        }

        if (phase != WarData.WAR && phase != WarData.TRUCE) {
            b.act("Объявить войну", "Прямо сейчас. Обратной кнопки нет — только переговоры.", true, () -> {
                String why = General.war(server);
                if (why == null) {
                    d.trust(-40);
                    d.rate(General.mood(server, 0) > 60 ? -14 : -5);
                }

                return why != null ? why : "Война объявлена. Сирены проверены, министры — в подвале.";
            });
        }

        b.go("Нанести удар", phase == WarData.WAR ? "Выбрать цель и оружие." : "Без войны это и будет началом войны.", "цели");
        b.go("Арсенал", stock(d), "склад");
        b.act("Кто отдаёт приказ: " + (d.orders ? "только вы" : "генштаб отвечает сам"), d.orders ? "Без вас не взлетит ни одна ракета. Соседи этого не учтут." : "На удары отвечают без звонка вам.", true, () -> {
            d.orders = !d.orders;
            d.setDirty();
            President.sync(d);
            return d.orders ? "Теперь пуск — только после вашего приказа." : "Генштаб снова отвечает сам.";
        });
        boolean see = p.pick(160.0, 1.0F, false) instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK && Country.foreignAt(h.getBlockPos().getX(), h.getBlockPos().getZ());
        b.act("Отметить место, куда смотрю", see ? "Точка попадёт в «Мои отметки» среди целей." : "Нужно быть в Штайнбурге и смотреть на здание или улицу.", see, () -> {
            if (!(p.pick(160.0, 1.0F, false) instanceof BlockHitResult h) || h.getType() != HitResult.Type.BLOCK) {
                return "Туда не дотянуться взглядом.";
            }

            BlockPos q = h.getBlockPos();
            String at = CityFront.near(q.getX(), q.getZ());
            d.marks.add(new General.Aim("Отметка: " + at, 5, q.getX(), q.getY(), q.getZ()));
            while (d.marks.size() > 6) {
                d.marks.remove(0);
            }

            d.setDirty();
            return "Записано: " + at + ". Главное — не путать эту карту с туристической.";
        });
        return back(b, "");
    }

    private static String stock(PresidentData d) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            s.append(i == 0 ? "" : ", ").append(General.ARMS[i].toLowerCase(java.util.Locale.ROOT)).append(" ").append(d.ammo[i]);
        }

        return s + ".";
    }

    private static Board groups(ServerPlayer p, PresidentData d, Nav n, MinecraftServer server) {
        Board b = new Board(p, "Карта целей: Штайнбург");
        b.line("Больница, школа, церковь и ратуша на карту не нанесены — и не будут. Генштаб извиняется.");
        for (int i = 0; i < General.GROUPS.length; i++) {
            int k = i;
            int m = i == 5 ? d.marks.size() : General.aims(server, i).size();
            b.act(General.GROUPS[i] + " (" + m + ")", i == 0 ? "Без неё город сидит без света." : i == 4 ? "Там живут люди. Вам этого не забудут." : i == 5 ? "Места, которые вы отметили сами." : "", m > 0, () -> {
                n.group = k;
                n.page = "цель";
                return null;
            });
        }

        return back(b, "война");
    }

    private static Board aims(ServerPlayer p, PresidentData d, Nav n, MinecraftServer server) {
        Board b = new Board(p, General.GROUPS[n.group]);
        List<General.Aim> l = n.group == 5 ? new ArrayList<>(d.marks) : General.aims(server, n.group);
        b.line(l.isEmpty() ? "Здесь пусто." : "Что именно?");
        for (General.Aim a : l) {
            b.act(a.name(), "x " + a.x() + ", z " + a.z(), true, () -> {
                n.aim = a;
                n.page = "оружие";
                return null;
            });
        }

        if (n.group == 5 && !l.isEmpty()) {
            b.act("Стереть отметки", "", true, () -> {
                d.marks.clear();
                d.setDirty();
                return "Карта чистая.";
            });
        }

        return back(b, "цели");
    }

    private static Board arms(ServerPlayer p, PresidentData d, Nav n, MinecraftServer server) {
        Board b = new Board(p, "Цель: " + (n.aim == null ? "—" : n.aim.name()));
        b.line(General.phase(server) == WarData.WAR ? "Чем бьём?" : General.phase(server) == WarData.TRUCE ? "Сейчас перемирие. Пуск его сорвёт." : "Сейчас мир. Пуск станет объявлением войны.");
        b.act(n.volley ? "Залп: двойной" : "Залп: обычный", "Двойной труднее сбить, но и улетает вдвое больше.", true, () -> {
            n.volley = !n.volley;
            return null;
        });
        for (int i = 0; i < 6 && n.aim != null; i++) {
            int k = i;
            int m = General.SHOT[i] * (n.volley ? 2 : 1);
            b.act("Пуск: " + General.ARMS[i] + " ×" + m, "На складе " + d.ammo[i] + (i == 5 ? ". Запрещена конвенцией, соседи это помнят." : "."), d.ammo[i] >= m, () -> fire(p, d, server, n.aim, k, m));
        }

        return back(b, "цель");
    }

    static String fire(ServerPlayer p, PresidentData d, MinecraftServer server, General.Aim a, int kind, int n) {
        if (d.ammo[kind] < n) {
            return "На складе столько нет.";
        }

        Object[] r = General.fire(server, a, kind, n);
        if (r[0] != null) {
            return (String)r[0];
        }

        d.ammo[kind] -= n;
        int broke = (Integer)r[1];
        boolean doves = General.mood(server, 0) > 55;
        d.trust(broke == General.STARTED ? -45 : broke == General.BROKE ? -32 : broke == General.CHEATED ? -16 : -3);
        d.rate(broke == General.STARTED ? doves ? -16 : -6 : broke == General.BROKE ? doves ? -12 : -5 : broke == General.CHEATED ? -6 : doves ? -1 : 1);
        if (a.group() == 4) {
            d.trust(-12);
            d.rate(-6);
            General.mood(server, 1, -6);
            General.post(server, "🏚 Удар по жилому кварталу. {pK}: «Целились не туда». В {Sе}: «Нам всё равно, куда вы целились»", true);
        }

        if (kind == 5) {
            d.trust(-14);
            d.rate(-5);
            General.relations(server, -8);
        }

        return "Приказ принят, ракеты ушли. Попали или нет — напишут в канале «" + Messenger.channelName(Messenger.SKY) + "».";
    }

    private static final int[] PRICE = {30, 45, 80, 70, 130, 240};

    private static Board store(ServerPlayer p, PresidentData d) {
        Board b = new Board(p, "Арсенал");
        b.line("Казна: " + d.treasury + " ₭. " + stock(d));
        for (int i = 0; i < 6; i++) {
            int k = i;
            int m = General.SHOT[i];
            int c = PRICE[i] * m;
            b.act(General.ARMS[i] + " ×" + m + " — " + c + " ₭", "На складе " + d.ammo[i] + ".", d.treasury >= c, () -> {
                d.money(-c);
                d.ammo[k] += m;
                return "Доставлено. Расписались, пересчитали, накрыли брезентом.";
            });
        }

        return back(b, "война");
    }

    // ------------------------------------------------------------------ деньги, стройки, указы

    private static Board money(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long day = President.today(server);
        Board b = new Board(p, "Казна и налоги");
        b.line("В казне " + d.treasury + " ₭. Каждое утро приходит больше, если высок рейтинг, работают заводы и по стране не бьют.");
        String[] names = {"Низкие", "Обычные", "Высокие"};
        String[] notes = {"Цены −5 %, зарплаты +5 %, рейтинг растёт, казна худеет.", "Как было.", "Цены +8 %, зарплаты −8 %, казна полная, люди злые."};
        for (int i = 0; i < 3; i++) {
            int k = i;
            b.act("Налоги: " + names[i].toLowerCase(java.util.Locale.ROOT) + (d.tax == i ? " ✔" : ""), notes[i], d.tax != i, () -> {
                d.rate(k < d.tax ? 4 : -5);
                d.tax = k;
                President.sync(d);
                General.post(server, k == 2 ? "💸 Налоги выросли. {pK}: «Это временно». Никто не спросил, что именно" : k == 0 ? "🎉 Налоги снижены! {pK} [pK:получил/получила] от народа открытку и банку варенья" : "Налоги вернули к обычным. Бухгалтеры просят больше так не шутить", false);
                return "Указ подписан.";
            });
        }

        b.act("Внести в казну 100 ₭ своих", "Люди такое замечают.", Wallet.able(p) >= 100, () -> {
            String why = Wallet.pay(p, 100, "пожертвование в казну");
            if (why == null) {
                d.money(100);
                d.rate(d.fresh(PresidentData.GIFT, day) ? 3 : 0);
                d.done(PresidentData.GIFT, day);
            }

            return why != null ? why : "Принято. Казначеева прослезилась и выписала квитанцию.";
        });
        boolean can = d.fresh(PresidentData.PURSE, day) && d.treasury >= 150;
        b.act("Взять 150 ₭ «на представительские»", can ? "Никто не узнает. Наверное. Журналисты тоже умеют считать." : "Сегодня уже брали или брать нечего.", can, () -> {
            d.done(PresidentData.PURSE, day);
            d.money(-150);
            d.stolen += 150;
            Wallet.earn(p, 150, "представительские расходы");
            return "Деньги у вас. Казначеева смотрит в окно и ничего не видела.";
        });
        return back(b, "");
    }

    private static Board build(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Board b = new Board(p, "Стройки");
        b.line("Казна: " + d.treasury + " ₭. Одна стройка идёт сутки.");
        for (int i = 0; i < President.BUILD.length; i++) {
            int k = i;
            int cost = President.BUILD_COST[i] * (d.level[i] + 2) / 2;
            boolean going = d.ready[i] > 0L;
            boolean full = d.level[i] >= President.MOST;
            b.act(President.BUILD[i] + " · " + d.level[i] + " из " + President.MOST + (full ? "" : going ? " · строят" : " — " + cost + " ₭"), full ? "Лучше уже некуда." : going ? "Сдадут в " + President.clock(d.ready[i]) + "." : President.BUILD_NOTE[i], !full && !going && d.treasury >= cost, () -> {
                d.money(-cost);
                d.ready[k] = President.now(server) + President.DAY;
                d.rate(2);
                return "Дорожкин уже в каске. Обещает к завтрашнему дню и называет дату, а не месяц.";
            });
        }

        return back(b, "");
    }

    private static Board laws(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Country c = Country.get(server);
        long day = President.today(server);
        int phase = General.phase(server);
        Board b = new Board(p, "Указы");
        b.line("Граница: " + (c.visaFree ? "безвиз" : "нужна виза") + ". Пошлины: " + (c.customsFactor > 1.05 ? "мягкие лимиты" : c.customsFactor < 0.95 ? "жёсткие лимиты" : "обычные") + ". Отношения " + c.relations + ".");
        boolean calm = phase == WarData.PEACE || phase == WarData.TRUCE;
        b.act(c.visaFree ? "Ввести визы со Штайнбургом" : "Отменить визы со Штайнбургом", !calm ? "Сейчас граница живёт по военным правилам." : c.visaFree ? "Соседи обидятся." : c.relations < 45 ? "Соседи откажут: отношения хуже 45." : "Соседи согласны.", calm && (c.visaFree || c.relations >= 45), () -> {
            boolean was = c.visaFree;
            Relations.order(server, !was);
            General.relations(server, was ? -10 : 8);
            d.trust(was ? -8 : 6);
            d.rate(was ? -4 : 5);
            return was ? "Визы введены. Туристы плачут в чемоданы." : "Безвиз! Очередь за загранпаспортами уже до булочной.";
        });
        b.act(c.customsFactor > 1.05 ? "Ужесточить таможню" : "Смягчить таможню", "Лимиты на провоз: " + (c.customsFactor > 1.05 ? "меньше, казне — пошлины." : "больше, соседям приятно."), true, () -> {
            boolean soft = c.customsFactor <= 1.05;
            c.customsFactor = soft ? 1.6 : 0.8;
            c.setDirty();
            General.relations(server, soft ? 5 : -5);
            d.trust(soft ? 4 : -4);
            d.money(soft ? 0 : 60);
            Messenger.post(server, Messenger.BORDER, soft ? "Указ президента: лимиты таможни подняты. Можно везти и торт, и коробку от торта." : "Указ президента: лимиты таможни снижены. Второй чемодан — уже подозрительно.", true);
            return "Подписано.";
        });
        b.act(d.free ? "Вернуть комендантский час" : "Отменить комендантский час", phase == WarData.WAR ? d.free ? "Патрули снова на улицах." : "Ночью можно гулять. Генералы против." : "Нужен только на войне: указ подождёт в папке.", true, () -> {
            d.free = !d.free;
            d.rate(d.free ? 3 : -2);
            President.sync(d);
            return d.free ? "Гуляйте! Но в подвал — по сирене." : "Комендантский час вернулся.";
        });
        boolean cake = d.fresh(PresidentData.CAKE, day) && d.treasury >= 120;
        b.act("Объявить День кекса — 120 ₭", cake ? "Каждому гражданину по кексу. Рейтинг вырастет." : "Раз в день и если есть деньги.", cake, () -> {
            d.done(PresidentData.CAKE, day);
            d.money(-120);
            d.rate(5);
            for (ServerPlayer q : server.getPlayerList().getPlayers()) {
                BankService.give(q, new ItemStack(Items.CAKE));
                q.level().playSound(null, q.getX(), q.getY(), q.getZ(), net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_TWINKLE, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.0F);
            }

            General.post(server, "🧁 Сегодня в Кредитограде День кекса! {pK}: «Кекс — это скрепа». В {Sе} завидуют и пекут свои", true);
            return "Страна жуёт и любит вас.";
        });
        boolean am = d.did[PresidentData.AMNESTY] < 0L || d.did[PresidentData.AMNESTY] < day - 4L;
        b.act("Амнистия", am ? "Кто сидит за мелочи — выйдет. Раз в пять дней." : "Недавно уже была.", am, () -> {
            d.done(PresidentData.AMNESTY, day);
            int n = 0;
            for (ServerPlayer q : server.getPlayerList().getPlayers()) {
                LawData.Record r = Custody.rec(q);
                if (q != p && r.jailed && r.stage == LawData.Record.COLONY && !Custody.scene(q)) {
                    Colony.release(q, r, "Амнистия президента.", "амнистия");
                    n++;
                }
            }

            d.rate(n > 0 ? 4 : 2);
            General.post(server, "🕊 Амнистия: на свободу выходят те, кто украл мелочь и раскаялся крупно. {pK} [pK:просит/просит] больше так не делать", true);
            return n > 0 ? "Вышло игроков: " + n + "." : "Указ прочитали в колонии вслух. Дед Михалыч остался: «Мне тут до пенсии ближе».";
        });
        return back(b, "");
    }

    private static Board press(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long day = President.today(server);
        boolean can = d.fresh(PresidentData.SPEECH, day);
        int phase = General.phase(server);
        Board b = new Board(p, "Пресса и обращения");
        b.line("Рейтинг " + d.rating + " %. " + (d.rating >= 70 ? "Вас любят. Не привыкайте." : d.rating >= 45 ? "Терпят, местами любят." : d.rating >= 20 ? "Ворчат на каждой кухне." : "Депутаты уже репетируют импичмент."));
        b.line(can ? "О чём обращение к стране? Одно в день." : "Сегодня вы уже выступали: второй раз за день страну не соберёшь.");
        speech(b, d, can, day, "Спокойное: «всё под контролем»", phase >= WarData.TENSION ? 5 : 2, phase >= WarData.TENSION ? 0 : 1, "спокойн");
        speech(b, d, can, day, "Честное: «будет трудно»", d.rating < 45 ? 7 : 1, 2, "честн");
        speech(b, d, can, day, "Жёсткое: «ответим всем»", phase == WarData.WAR && General.mood(server, 0) < 55 ? 7 : -3, -7, "жёстк");
        speech(b, d, can, day, "Про кексы", p.getRandom().nextInt(3) == 0 ? 6 : 1, 1, "кекс");
        b.act("Как о вас писать: " + (d.lady ? "«президент сказала»" : "«президент сказал»"), "Нажмите, чтобы поменять.", true, () -> {
            d.lady = !d.lady;
            d.setDirty();
            President.sync(d);
            return "Редакции предупреждены.";
        });
        return back(b, "");
    }

    private static void speech(Board b, PresidentData d, boolean can, long day, String text, int rate, int trust, String key) {
        b.act(text, "", can, () -> {
            MinecraftServer server = b.p.level().getServer();
            d.done(PresidentData.SPEECH, day);
            d.rate(rate);
            d.trust(trust);
            if (key.equals("жёстк")) {
                General.mood(server, 0, -4);
            } else if (key.equals("честн")) {
                General.mood(server, 0, 3);
            }

            General.post(server, "📺 Обращение президента. {pK}: «" + Lines.pick(b.p, "pres.speech." + key) + "»", true);
            return rate > 3 ? "Страна слушала стоя. Кто сидел — встал." : rate > 0 ? "Послушали, покивали, пошли пить чай." : "Кажется, это было лишнее.";
        });
    }

    // ------------------------------------------------------------------ колония по телефону

    private static Board colony(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Board b = new Board(p, "На линии — подполковник Суров");
        b.line(d.warned ? "«Ждём! Бордюры красим, плац метём, кашу варим с мясом!»" : "«Колония № 7, Суров. Ой. Здравия желаю!»");
        b.act("Предупредить: еду с проверкой", d.warned ? "Он уже знает." : "Встретят строем. Правду увидеть труднее.", !d.warned, () -> {
            d.warned = true;
            d.setDirty();
            return "Суров: «" + Lines.pick(p, "pres.col.warned") + "»";
        });
        b.act("Как там дела?", "Отчёт по телефону. Верить не обязательно.", true, () -> "Суров: «" + Lines.pick(p, "pres.col.phone") + "»");
        b.act("Поехать", d.warned ? "Кортеж довезёт до ворот." : "Без предупреждения: увидите всё как есть.", true, () -> drive(p, d, 0));
        return back(b, "книга");
    }

    private static Board quit(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Board b = new Board(p, "Отставка");
        b.line("Уйти с поста? Кабинет, кортеж и телефон соседа останутся следующему. Вернуться можно выборами или командой.");
        if (d.sins > 0) {
            b.line("Неприкосновенность закончится: в столе лежит дело — " + d.sin + ".");
        }

        b.act("Да, ухожу", "", true, () -> {
            President.leave(server, d, "отставка по собственному желанию", 0);
            return shut(p, "Вы ушли с поста.");
        });
        return back(b, "");
    }

    // ------------------------------------------------------------------ кортеж

    private static final String[] PLACES = {"Колония № 7", "Граница, КПП", "Штайнбург, центр", "Кафе в Штайнбурге", "Место встречи", "Вокзал Кредитограда", "Участок полиции"};

    private static Board trip(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Board b = new Board(p, "Кортеж");
        boolean war = General.phase(server) == WarData.WAR;
        b.line("Куда едем? Пробок у вас не бывает.");
        Rada.trip(b, p, server);
        b.act("Домой", "К своему порогу. Борщ стынет.", true, () -> {
            com.mavmavcat.domkredit.bank.BankData.OwnedHouse h = com.mavmavcat.domkredit.bank.BankData.get(server).houses.stream().filter(q -> q.placed && p.getUUID().equals(q.owner) && q.dimension.equals("minecraft:overworld")).findFirst().orElse(null);
            if (h == null) {
                return "Своего дома на карте пока нет. Президент без дома — это сильно.";
            }

            BlockPos q = LawService.outside(server, h.origin);
            return ride(p, Vec3.atBottomCenterOf(q == null ? h.origin : q), "Кортеж: домой…");
        });
        b.go("Любой адрес", "Все места, куда ведут дороги.", "адреса");
        for (int i = 0; i < PLACES.length; i++) {
            int k = i;
            String no = i == 4 && d.meetAt == 0L ? "Встреча не назначена." : (i == 2 || i == 3) && war ? "Во время войны охрана туда не повезёт." : null;
            b.act(PLACES[i] + (i == 4 && d.meetAt > 0L ? ": «" + d.mname + "»" : ""), no != null ? no : i == 0 ? d.warned ? "Вас ждут." : "Не предупреждены." : i == 4 ? "Начало в " + President.clock(d.meetAt) + "." : "", no == null, () -> drive(p, d, k));
        }

        return back(b, "");
    }

    /** Кортеж по любому адресу: высадить у дороги, охрана следом. */
    static String ride(ServerPlayer p, Vec3 at, String text) {
        if (Custody.scene(p)) {
            return "Сейчас не до поездок.";
        }

        MinecraftServer server = p.level().getServer();
        Event s = new Event(p, "кортеж");
        s.run(() -> s.fade(text)).pause(26);
        s.run(() -> {
            ServerLevel level = server.overworld();
            Vec3 v = land(level, at);
            s.p.stopRiding();
            s.p.teleportTo(level, v.x, v.y, v.z, java.util.Set.of(), s.p.getYRot(), 0.0F, true);
            Fame.dismiss();
            Fame.escort();
        }).pause(14).run(s::show);
        Custody.start(p, s);
        return shut(p, null);
    }

    static String drive(ServerPlayer p, PresidentData d, int where) {
        MinecraftServer server = p.level().getServer();
        if (Custody.scene(p) && !Visit.on(p)) {
            return "Сейчас не до поездок.";
        }

        Vec3 to = null;
        float yaw = p.getYRot();
        RailLine line = RailService.line();
        switch (where) {
            case 0 -> {
                if (!Campus.ready(server)) {
                    Campus.want(server);
                    return "Колонию ещё достраивают. Загляните через пару минут.";
                }

                to = Campus.at(server, 67.5, 1.0, 8.5);
                yaw = 0.0F;
            }
            case 1 -> {
                if (line != null) {
                    double[] at = RailRoad.point(line.route, RailRoad.barrierS(line.route) - 40.0, 11.0);
                    to = new Vec3(at[0], at[1], at[2]);
                }
            }
            case 2 -> to = CityFront.center();
            case 3 -> {
                List<CityFront.Cafe> l = CityFront.cafes();
                if (!l.isEmpty()) {
                    CityFront.Cafe c = l.get(p.getRandom().nextInt(l.size()));
                    to = c.door();
                    yaw = (float)Math.toDegrees(Math.atan2(-(c.mid().x - to.x), c.mid().z - to.z));
                }
            }
            case 4 -> {
                to = Summit.arrive(server, d);
                Vec3 h = Summit.host(server, d);
                yaw = (float)Math.toDegrees(Math.atan2(-(h.x - to.x), h.z - to.z));
            }
            case 5 -> to = Travel.homeStop();
            default -> {
                int[] b = PoliceHouse.box(server);
                if (PoliceHouse.ready(server) && b != null) {
                    BlockPos q = LawService.outside(server, new BlockPos((b[0] + b[2]) / 2, 64, (b[1] + b[3]) / 2));
                    to = q == null ? null : Vec3.atBottomCenterOf(q);
                }
            }
        }

        if (to == null) {
            return "Туда ещё нет дороги: место не построено.";
        }

        Vec3 at = to;
        float turn = yaw;
        Event s = new Event(p, "кортеж");
        s.run(() -> s.fade(where == 4 ? "Кортеж президента… Соперник, говорят, уже на месте." : "Кортеж президента…")).pause(26);
        s.run(() -> {
            ServerLevel level = server.overworld();
            level.getChunk((int)Math.floor(at.x) >> 4, (int)Math.floor(at.z) >> 4);
            Vec3 v = where == 0 || where == 5 ? at : land(level, at);
            s.p.stopRiding();
            s.p.teleportTo(level, v.x, v.y, v.z, java.util.Set.of(), turn, 0.0F, true);
            Fame.dismiss();
            if (where != 0) {
                Fame.escort();
            }
        }).pause(14).run(s::show);
        Custody.start(p, s);
        return shut(p, null);
    }

    /** Здесь можно стоять: под ногами твёрдо, голова не в стене и не под водой. */
    static boolean free(ServerLevel level, BlockPos q) {
        return level.getFluidState(q.below()).isEmpty() && level.getBlockState(q.below()).isFaceSturdy(level, q.below(), net.minecraft.core.Direction.UP) && level.getFluidState(q).isEmpty()
            && level.getFluidState(q.above()).isEmpty() && level.getBlockState(q).getCollisionShape(level, q).isEmpty() && level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty();
    }

    /** Где стоять в этой точке: улица или тротуар, а не крыша и не вода. */
    static Vec3 land(ServerLevel level, Vec3 at) {
        BlockPos own = BlockPos.containing(at.x, at.y + 0.01, at.z);
        level.getChunk(own);
        if (free(level, own)) {
            return at;
        }

        for (int r = 0; r < 9; r++) {
            for (int i = 0; i < Math.max(1, r * 6); i++) {
                // сначала — под открытым небом: рядом бывают пещеры на той же высоте
                double a = i * Math.PI * 2.0 / Math.max(1, r * 6);
                int x = (int)Math.floor(at.x + Math.cos(a) * r);
                int z = (int)Math.floor(at.z + Math.sin(a) * r);
                level.getChunk(x >> 4, z >> 4);
                BlockPos q = new BlockPos(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                if (Math.abs(q.getY() - at.y) < 5.0 && level.getFluidState(q.below()).isEmpty() && level.getBlockState(q.below()).isFaceSturdy(level, q.below(), net.minecraft.core.Direction.UP)
                    && level.getBlockState(q).getCollisionShape(level, q).isEmpty() && level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty()) {
                    return Vec3.atBottomCenterOf(q);
                }
            }
        }

        for (int r = 0; r < 9; r++) {
            for (int i = 0; i < Math.max(1, r * 6); i++) {
                double a = i * Math.PI * 2.0 / Math.max(1, r * 6);
                int x = (int)Math.floor(at.x + Math.cos(a) * r);
                int z = (int)Math.floor(at.z + Math.sin(a) * r);
                level.getChunk(x >> 4, z >> 4);
                BlockPos near = BlockPos.containing(x, at.y, z);
                for (int dy : new int[]{0, 1, -1, 2, -2, 3}) {
                    BlockPos q = near.above(dy);
                    if (!level.getBlockState(q.below()).getCollisionShape(level, q.below()).isEmpty() && level.getBlockState(q).getCollisionShape(level, q).isEmpty() && level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty()
                        && level.getFluidState(q).isEmpty()) {
                        return Vec3.atBottomCenterOf(q);
                    }
                }
            }
        }

        for (int r = 10; r < 48; r += 2) {
            for (int i = 0; i < 24; i++) {
                // рядом одна вода: до ближайшего берега
                int x = (int)Math.floor(at.x + Math.cos(i * Math.PI / 12.0) * r);
                int z = (int)Math.floor(at.z + Math.sin(i * Math.PI / 12.0) * r);
                level.getChunk(x >> 4, z >> 4);
                BlockPos q = new BlockPos(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                if (free(level, q)) {
                    return Vec3.atBottomCenterOf(q);
                }
            }
        }

        int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(at.x), (int)Math.floor(at.z));
        return new Vec3(at.x, y, at.z);
    }

    // ------------------------------------------------------------------ проверки

    /** Проверка: открыть страницу и нажать кнопку, в названии которой есть это слово. */
    public static String debugPress(ServerPlayer p, String page, String text) {
        MinecraftServer server = p.level().getServer();
        PresidentData d = PresidentData.get(server);
        President.sync(d);
        Nav n = nav(p);
        n.page = page;
        n.board = President.is(p) ? cabinet(p, d, n, server) : campaign(p, d, n);
        com.google.gson.JsonArray l = n.board.menu.debugItems();
        for (int i = 0; i < l.size(); i++) {
            com.google.gson.JsonObject o = l.get(i).getAsJsonObject();
            if (o.get("t").getAsString().contains(text)) {
                if (!o.get("on").getAsBoolean()) {
                    return "кнопка выключена: " + o.get("n").getAsString();
                }

                String s = n.board.acts.get(i).get();
                return s == null ? "ок" : s;
            }
        }

        return "нет кнопки «" + text + "»";
    }

    /** Проверка: сколько кнопок на странице. */
    public static int debugPage(ServerPlayer p, String page) {
        nav(p).page = page;
        open(p, null);
        return nav(p).board.acts.size();
    }
}

package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.Zones;
import com.mavmavcat.domkredit.war.General;
import com.mavmavcat.domkredit.war.WarData;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Государство: папки на столе, парламент с законами, министры, разведка, парад, памятник, референдум и рубильник страны.
 * Кнопки живут в {@link Office}, счёт — в {@link PresidentData}.
 */
final class State {
    // ------------------------------------------------------------------ законы парламента

    static final int FREE_RIDE = 0;
    static final int NIGHT = 1;
    static final int SOFT = 2;
    static final int HARD = 3;
    static final int LUXURY = 4;
    static final int CAKE = 5;
    static final int WEEK = 6;
    static final int ARMS = 7;
    static final int LAMPS = 8;
    static final int FRIENDS = 9;
    static final int ANTHEM = 10;
    static final int CLEAN = 11;

    private static final String[][] ACTS = {
        {"Бесплатный проезд", "Метро и такси за счёт казны. −40 ₭ в день, люди довольны."},
        {"Ночь музыки", "Шуметь ночью можно: ст. 173 не действует. Рейтинг +1 в день, выспавшихся −1."},
        {"Гуманный суд", "Приговоры мягче — всем, и вам после срока. Рейтинг −1 в день."},
        {"Суровый суд", "Приговоры жёстче. Рейтинг +1 в день, пока судят не вас."},
        {"Налог на роскошь", "Казне +70 ₭ в день. Богатые ворчат: рейтинг −1."},
        {"Кекс каждое утро", "Каждому гражданину — кекс с рассветом. −30 ₭ в день, рейтинг +2."},
        {"Четырёхдневка", "Зарплаты +12 %, казна −55 ₭ в день."},
        {"Военный заказ", "Запас ракет растёт быстрее. −50 ₭ в день, соседи косятся."},
        {"Фонари до утра", "Плановых отключений света почти нет. −35 ₭ в день."},
        {"Дружба народов", "Доверие соседей растёт каждый день. В войну не работает."},
        {"Гимн по утрам", "Каждый рассвет — гимн. Рейтинг скачет как хочет."},
        {"Прозрачная казна", "Министры не воруют, «представительских» тоже нет. Рейтинг +1 в день."}
    };
    private static final int MOST = 5;

    // ------------------------------------------------------------------ люди

    private static final String[] POSTS = {"Оборона", "Финансы", "Стройки", "Иностранные дела", "Пресса"};
    private static final String[] POST_NOTE = {"Запас ракет и ПВО.", "Сколько приходит в казну.", "Ремонт и цена строек.", "Доверие Штайнбурга.", "Рейтинг."};
    /** Имя, чем славится, толк (−1…3), насколько тянет к чужому (0…2). */
    private static final Object[][] PEOPLE = {
        {"Карп Валерьянович Мозговой", "профессор, забывает зонты, но не цифры", 3, 0},
        {"Стелла Прибылько", "считает в уме быстрее калькулятора", 3, 1},
        {"Гена Временный", "пришёл заменить кого-то в прошлом году", 0, 0},
        {"Богдан Карманов", "обаятельный. Карманы глубокие", 2, 2},
        {"Зинаида Порядок", "построит даже голубей", 2, 0},
        {"Эдуард Красивый", "отлично смотрится на фото", 1, 1},
        {"Бабушка Нюра", "воспитала семерых, воспитает и министерство", 2, 0},
        {"Племянник Стас", "ваш дальний родственник. Очень дальний", -1, 2},
        {"Инженер Гайкин", "чинит всё, включая то, что работало", 2, 0},
        {"Маргарита Тайная", "про неё ничего не известно. Это настораживает", 3, 1},
        {"Лёва Полдник", "лучшие решения принимает после обеда", 1, 0},
        {"Ипполит Громкий", "говорит много и уверенно", 0, 1},
        {"Дядя Сёма", "знает всех, и все ему должны", 2, 2},
        {"Кот Арсений", "формально кот. Но на совещаниях не спорит", 1, 0}
    };

    private static final String[][] POLLS = {
        {"Назвать главную дорогу вашим именем?", "Табличку уже отлили."}, {"Сделать кота гербом страны?", "Герб мурчит."}, {"Перенести понедельник на вторник?", "Вторников теперь два."},
        {"Разрешить тапочки на совещаниях?", "Депутаты прослезились."}, {"Считать борщ стратегическим запасом?", "Кастрюли взяты под охрану."}
    };
    private static final String[] GIFTS = {"Коробка кексов", "Кот в бантике", "Портрет соседа во весь рост", "Танк из марципана"};
    private static final int[] GIFT_COST = {30, 60, 90, 120};
    private static final String[] CELL = {"Дед Михалыч", "Лёха", "Аркадий Львович"};
    private static final String[] CELL_NOTE = {
        "Сидит дольше всех. Уже сам не помнит за что.", "Молодой, глупый, поёт под гитару.", "Бухгалтер. Обещает больше не считать чужое."
    };

    // то же, но без мира под рукой
    private static int acts;
    private static boolean lit;
    private static boolean decoy;
    private static boolean fest;
    private static String[] card;
    private static String[] press;

    private State() {
    }

    static void reset() {
        acts = 0;
        lit = decoy = fest = false;
        card = press = null;
    }

    static void sync(PresidentData d, long now) {
        acts = d.who == null ? 0 : d.acts;
        lit = d.who != null && now < d.lightUntil;
        decoy = d.who != null && now < d.shieldUntil;
        fest = d.who != null && now < d.festUntil;
    }

    private static boolean law(int i) {
        return (acts & 1 << i) != 0;
    }

    static boolean freeRide() {
        return law(FREE_RIDE);
    }

    static boolean quiet(MinecraftServer server) {
        return law(NIGHT) || fest;
    }

    /** Поправка к строгости суда. */
    static double court() {
        return law(SOFT) ? -0.6 : law(HARD) ? 0.7 : 0.0;
    }

    static double wages() {
        return (law(WEEK) ? 1.12 : 1.0) * (fest ? 1.25 : 1.0);
    }

    static double prices() {
        return fest ? 0.85 : 1.0;
    }

    static int light() {
        return lit ? 100 : law(LAMPS) ? 70 : 0;
    }

    static double shield() {
        return decoy ? 0.28 : 0.0;
    }

    static int plant() {
        return law(ARMS) ? 2 : 0;
    }

    // ------------------------------------------------------------------ каждый день

    private static int skill(PresidentData d, int post) {
        int k = d.team[post];
        return k < 0 ? 0 : (Integer)PEOPLE[k][2];
    }

    /** Утро страны: что дали законы и министры. Возвращает строку для сводки. */
    static String daily(MinecraftServer server, PresidentData d) {
        sync(d, President.now(server));
        RandomSource r = server.overworld().getRandom();
        boolean war = General.phase(server) == WarData.WAR;
        int money = (law(FREE_RIDE) ? -40 : 0) + (law(LUXURY) ? 70 : 0) + (law(CAKE) ? -30 : 0) + (law(WEEK) ? -55 : 0) + (law(ARMS) ? -50 : 0) + (law(LAMPS) ? -35 : 0);
        int rate = (law(FREE_RIDE) ? 1 : 0) + (law(NIGHT) ? r.nextInt(3) - 1 : 0) + (law(SOFT) ? -1 : 0) + (law(HARD) ? 1 : 0) + (law(LUXURY) ? -1 : 0) + (law(CAKE) ? 2 : 0)
            + (law(ANTHEM) ? r.nextInt(5) - 2 : 0) + (law(CLEAN) ? 1 : 0);
        if (law(FRIENDS) && !war) {
            d.trust(2);
            General.relations(server, 1);
        } else if (law(ARMS)) {
            d.trust(-1);
        }

        StringBuilder say = new StringBuilder();
        for (int i = 0; i < POSTS.length; i++) {
            int k = d.team[i];
            if (k < 0) {
                continue;
            }

            int s = skill(d, i);
            money -= 12;
            switch (i) {
                case 0 -> General.power(server, 0, s * 4);
                case 1 -> money += s * 30;
                case 2 -> {
                    if (s > 0) {
                        General.hurry(server, 1.0 + s * 0.2);
                    }
                }
                case 3 -> d.trust(s > 0 && r.nextInt(3) < s ? 1 : s < 0 ? -1 : 0);
                default -> rate += s > 0 && r.nextInt(4) < s ? 1 : s < 0 ? -1 : 0;
            }

            int greedy = (Integer)PEOPLE[k][3];
            if (greedy > 0 && !law(CLEAN) && r.nextInt(100) < greedy * 9) {
                int gone = 40 + r.nextInt(50) * greedy;
                money -= gone;
                rate -= 4;
                say.append(" ").append(PEOPLE[k][0]).append(": в ведомстве «").append(POSTS[i]).append("» не хватает ").append(gone).append(" ₭. Говорит — скрепки.");
                General.post(server, "🕵 Министр (" + POSTS[i].toLowerCase(java.util.Locale.ROOT) + ") " + PEOPLE[k][0] + " потерял " + gone + " ₭ и нашёл новую машину. {pK} [pK:разбирается/разбирается]", false);
            }
        }

        d.money(money);
        d.rate(rate);
        d.folders = 3;
        card = null;
        if (d.poll > 0 && President.now(server) >= d.pollAt) {
            int yes = Math.max(3, Math.min(97, 25 + d.rating / 2 + r.nextInt(40) - 10));
            String[] q = POLLS[d.poll - 1];
            d.poll = 0;
            d.rate(yes >= 50 ? 3 : -3);
            say.append(" Референдум: «").append(q[0]).append("» — за ").append(yes).append(" %. ").append(yes >= 50 ? q[1] : "Народ сказал «нет». Обидно, но честно.");
            General.post(server, "🗳 Референдум «" + q[0] + "»: «за» — " + yes + " %. " + (yes >= 50 ? q[1] : "Инициатива похоронена с оркестром."), true);
        }

        if (law(CAKE)) {
            for (ServerPlayer q : server.getPlayerList().getPlayers()) {
                BankService.give(q, new ItemStack(Items.CAKE));
            }
        }

        if (law(ANTHEM)) {
            anthem = 1;
        }

        say.append(" На столе три папки: телефон → Кабинет → «Папки».");
        d.setDirty();
        return say.toString();
    }

    private static int anthem;
    private static final float[] TUNE = {0.79F, 1.06F, 1.06F, 1.19F, 1.33F, 1.06F, 1.33F, 1.59F, 1.59F, 1.33F, 1.19F, 1.06F};

    static void tick(MinecraftServer server, int t) {
        if (anthem > 0 && t % 7 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (anthem == 1) {
                    p.displayClientMessage(Component.literal("♪ Гимн Кредитограда. Кто стоит — стойте. Кто лежит — лежите смирно.").withStyle(ChatFormatting.GOLD), true);
                }

                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.RECORDS, 0.7F, TUNE[anthem - 1]);
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.RECORDS, 0.5F, TUNE[anthem - 1]);
            }

            anthem = anthem >= TUNE.length ? 0 : anthem + 1;
        }
    }

    // ------------------------------------------------------------------ страницы кабинета

    static Office.Board page(ServerPlayer p, PresidentData d, String page, MinecraftServer server) {
        if (page.startsWith("пост")) {
            return hire(p, d, page.charAt(4) - '0', server);
        }

        return switch (page) {
            case "государство" -> state(p, d);
            case "папки" -> folders(p, d, server);
            case "парламент" -> parliament(p, d, server);
            case "министры" -> team(p, d);
            case "разведка" -> spies(p, d, server);
            case "народ" -> people(p, d, server);
            case "референдум" -> poll(p, d, server);
            case "помилование" -> pardon(p, d, server);
            case "рубильник" -> controls(p, d, server);
            case "подарок" -> gift(p, d, server);
            case "интервью" -> talk(p, d, server);
            case "адреса" -> places(p, d, server);
            default -> null;
        };
    }

    private static Office.Board state(ServerPlayer p, PresidentData d) {
        Office.Board b = new Office.Board(p, "Государство");
        b.line("Папок на столе: " + d.folders + ". Законов действует: " + Integer.bitCount(d.acts) + " из " + MOST + ".");
        b.go("Папки на столе" + (d.folders > 0 ? " · " + d.folders : ""), "Три дела в день. Решать вам, расхлёбывать — всем.", "папки");
        b.go("Парламент", "Провести закон: проезд, суд, кексы, четырёхдневка…", "парламент");
        b.go("Министры", "Нанять, уволить, пожалеть.", "министры");
        b.go("Разведка", "Что у соседей на складах и когда ждать налёта.", "разведка");
        b.go("Народ и праздники", "Парад, памятник, награды, салют, референдум.", "народ");
        b.go("Рубильник страны", "Погода, свет, срочный ремонт.", "рубильник");
        b.go("Интервью", "Три вопроса от журналистов в прямом эфире.", "интервью");
        return b.go("← Назад", "", "");
    }

    // ------------------------------------------------------------------ папки

    private static Office.Board folders(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Office.Board b = new Office.Board(p, "Папки на столе");
        if (d.folders <= 0) {
            return b.line("Стол пуст. Видно даже кружку «Лучшему президенту». Новые папки принесут утром.").go("← Назад", "", "государство");
        }

        if (card == null) {
            boolean war = General.phase(server) == WarData.WAR;
            card = Lines.pick(p, war && p.getRandom().nextInt(5) < 2 ? "state.desk.war" : "state.desk").split("\\|");
        }

        String[] q = card;
        b.line(q[0]);
        for (int i = 1; i < q.length; i++) {
            String[] a = q[i].split(";");
            int cost = Integer.parseInt(a[1]);
            b.act(a[0], cost < 0 ? "Казна " + cost + " ₭." : cost > 0 ? "Казна +" + cost + " ₭." : "", d.treasury + cost >= 0, () -> {
                d.money(cost);
                d.rate(Integer.parseInt(a[2]));
                d.trust(Integer.parseInt(a[3]));
                d.folders--;
                d.solved++;
                card = null;
                if (d.solved % 7 == 0) {
                    General.post(server, "🗂 {pK} [pK:разобрал/разобрала] уже " + d.solved + " папок. Стол впервые видно целиком", false);
                }

                d.setDirty();
                return a[4] + sum(Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            });
        }

        return b.go("← Отложить", "До завтра точно не убежит.", "государство");
    }

    private static String sum(int rate, int trust) {
        return (rate == 0 ? "" : " Рейтинг " + (rate > 0 ? "+" : "−") + Math.abs(rate) + ".") + (trust == 0 ? "" : " Доверие соседей " + (trust > 0 ? "+" : "−") + Math.abs(trust) + ".");
    }

    // ------------------------------------------------------------------ парламент

    private static Office.Board parliament(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long day = President.today(server);
        boolean can = d.fresh(PresidentData.VOTE, day);
        Office.Board b = new Office.Board(p, "Парламент");
        if (Rada.ready(server)) {
            b.go("Трибуна Верховной Рады", "Выступить лично: " + Rada.where(server, p) + ".", "трибуна");
        }

        int chance = 30 + d.rating / 2 + d.lobby * 18 - Integer.bitCount(d.acts) * 5;
        b.line("Голосование раз в день. Сейчас закон прошёл бы с вероятностью ~" + Math.max(5, Math.min(97, chance)) + " %. " + (can ? "" : "Сегодня уже голосовали."));
        b.act("Кексы депутатам — 60 ₭", d.lobby >= 2 ? "Больше не влезет." : "Мнение парламента станет мягче. Вместе с парламентом.", d.lobby < 2 && d.treasury >= 60, () -> {
            d.money(-60);
            d.lobby++;
            d.setDirty();
            return "Депутаты жуют и кивают. Кивают охотнее, чем жуют.";
        });
        for (int i = 0; i < ACTS.length; i++) {
            int k = i;
            boolean on = (d.acts & 1 << i) != 0;
            boolean full = Integer.bitCount(d.acts) >= MOST;
            b.act(ACTS[i][0] + (on ? " ✔ отменить" : ""), ACTS[i][1] + (!on && full ? " Сначала отмените что-нибудь: больше пяти законов никто не помнит." : ""), on || can && !full, () -> {
                if (on) {
                    d.acts &= ~(1 << k);
                    d.rate(-1);
                    d.setDirty();
                    sync(d, President.now(server));
                    return "Закон «" + ACTS[k][0] + "» отменён. Архив чихнул.";
                }

                d.done(PresidentData.VOTE, day);
                int yes = 180 + (chance - 50) * 2 + p.getRandom().nextInt(120) - 60;
                boolean ok = yes >= 180;
                yes = Math.max(12, Math.min(355, yes));
                d.lobby = 0;
                if (ok) {
                    d.acts |= 1 << k;
                    // мягкий и суровый суд вместе не живут
                    d.acts &= k == SOFT ? ~(1 << HARD) : k == HARD ? ~(1 << SOFT) : -1;
                }

                d.setDirty();
                sync(d, President.now(server));
                Rada.voted(p, ACTS[k][0], yes, ok);
                General.post(server, ok ? "🏛 Принят закон «" + ACTS[k][0] + "»: за — " + yes + ", против — " + (360 - yes) + ", спали — 14" : "🏛 Парламент завалил закон «" + ACTS[k][0] + "». За — " + yes + " из 360. {pK} [pK:обещал/обещала] вернуться с кексами", true);
                return ok ? "Принято! За — " + yes + " из 360." : "Не прошло: за — " + yes + " из 360. Завтра можно снова.";
            });
        }

        return b.go("← Назад", "", "государство");
    }

    // ------------------------------------------------------------------ министры

    private static Office.Board team(ServerPlayer p, PresidentData d) {
        Office.Board b = new Office.Board(p, "Правительство");
        b.line("У каждого поста свой толк. Зарплата министра — 12 ₭ в день, аппетит — отдельно.");
        for (int i = 0; i < POSTS.length; i++) {
            int k = d.team[i];
            b.go(POSTS[i] + ": " + (k < 0 ? "обычный чиновник" : PEOPLE[k][0]), k < 0 ? POST_NOTE[i] : Character.toUpperCase(((String)PEOPLE[k][1]).charAt(0)) + ((String)PEOPLE[k][1]).substring(1) + ".", "пост" + i);
        }

        return b.go("← Назад", "", "государство");
    }

    private static Office.Board hire(ServerPlayer p, PresidentData d, int post, MinecraftServer server) {
        Office.Board b = new Office.Board(p, "Пост: " + POSTS[post]);
        b.line(POST_NOTE[post] + " Сегодня в приёмной трое. Анкеты у всех прекрасные, правда видна потом.");
        Random r = new Random(President.today(server) * 131L + post * 17L);
        List<Integer> l = new ArrayList<>();
        while (l.size() < 3) {
            int k = r.nextInt(PEOPLE.length);
            boolean busy = l.contains(k);
            for (int t : d.team) {
                busy |= t == k;
            }

            if (!busy) {
                l.add(k);
            }
        }

        for (int k : l) {
            b.act("Назначить: " + PEOPLE[k][0], Character.toUpperCase(((String)PEOPLE[k][1]).charAt(0)) + ((String)PEOPLE[k][1]).substring(1) + ".", true, () -> {
                d.team[post] = k;
                d.setDirty();
                General.post(server, "🪑 Новый министр (" + POSTS[post].toLowerCase(java.util.Locale.ROOT) + ") — " + PEOPLE[k][0] + ": " + PEOPLE[k][1], false);
                return PEOPLE[k][0] + ": «" + Lines.pick(p, "state.oath") + "»";
            });
        }

        if (d.team[post] >= 0) {
            b.act("Уволить: " + PEOPLE[d.team[post]][0], "Вещи в коробку, коробку — в такси.", true, () -> {
                String who = (String)PEOPLE[d.team[post]][0];
                d.team[post] = -1;
                d.setDirty();
                return who + ": «" + Lines.pick(p, "state.fired") + "»";
            });
        }

        return b.go("← Назад", "", "министры");
    }

    // ------------------------------------------------------------------ разведка

    private static Office.Board spies(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long now = President.now(server);
        int phase = General.phase(server);
        boolean war = phase == WarData.WAR;
        Office.Board b = new Office.Board(p, "Разведка");
        b.line("Голос в трубке: «Меня нет. Слушаю». Наш запас ракет — " + General.power(server, 0) + " %.");
        b.act("Что у них на складах? — 50 ₭", "Запас, настроение и время следующего налёта.", d.treasury >= 50, () -> {
            d.money(-50);
            long at = General.wave(server);
            return "У соседей осталось ~" + General.power(server, 1) + " % ракет, за мир там " + General.mood(server, 1) + " %." + (war && at > now ? " Следующий налёт готовят примерно к " + President.clock(at) + "." : " Налётов не готовят.");
        });
        b.act("Диверсия на складе — 240 ₭", war ? "Сгорит — стрелять им станет нечем. Поймают — скандал." : "Только во время войны: в мире это называется иначе.", war && d.treasury >= 240 && d.fresh(PresidentData.SPY, President.today(server)), () -> {
            d.money(-240);
            d.done(PresidentData.SPY, President.today(server));
            if (p.getRandom().nextInt(100) < 58 + skill(d, 0) * 6) {
                General.power(server, 1, -32);
                General.post(server, "🔥 На складе в {Sе} «неосторожно покурили». Минус треть запаса. {pK} [pK:сказал/сказала]: «Курить вредно»", true);
                return "Склад сгорел. Запас соседей — ~" + General.power(server, 1) + " %.";
            }

            d.trust(-10);
            General.relations(server, -5);
            General.post(server, "🕶 В {Sе} поймали двух туристов с дровами и спичками. Туристы сказали, что приехали на шпили посмотреть", true);
            return "Поймали. Туристы уже дают интервью. Доверие −10.";
        });
        boolean cover = now < d.shieldUntil;
        b.act("Ложные цели и ночные расчёты — 160 ₭", cover ? "Уже стоят до " + President.clock(d.shieldUntil) + "." : "Сутки ПВО сбивает заметно больше.", !cover && d.treasury >= 160, () -> {
            d.money(-160);
            d.shieldUntil = now + President.DAY;
            d.setDirty();
            sync(d, now);
            return "Надувные танки надуты. Один улетел, но красиво.";
        });
        b.act("Послушать чужие переговоры — 20 ₭", "Бывает полезно. Чаще смешно.", d.treasury >= 20, () -> {
            d.money(-20);
            return "Запись: «" + Lines.pick(p, "state.wire") + "»";
        });
        return b.go("← Назад", "", "государство");
    }

    // ------------------------------------------------------------------ народ

    private static Office.Board people(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long day = President.today(server);
        Office.Board b = new Office.Board(p, "Народ и праздники");
        b.line("Рейтинг " + d.rating + " %. Хлеба людям хватает, пора к зрелищам.");
        boolean home = !Country.away(p) && p.level() == server.overworld() && p.onGround() && !p.isPassenger();
        boolean march = d.did[PresidentData.PARADE] < 0L || d.did[PresidentData.PARADE] < day - 1L;
        b.act("Парад прямо здесь — 150 ₭", !home ? "Нужна своя земля под ногами и ровное место." : march ? "Восемь гвардейцев, салют и вы с рукой у виска." : "Гвардия ещё гладит форму. Раз в два дня.", home && march && d.treasury >= 150, () -> parade(p, d, server));
        b.act("Памятник себе — 250 ₭", d.statue ? "Один уже есть. Скромность." : "Поставят в трёх шагах перед вами. Золотой, как вы.", !d.statue && home && d.treasury >= 250, () -> monument(p, d, server));
        b.act("Наградить того, кто рядом", "Медаль, рукопожатие, слёзы. Подойдите поближе.", home, () -> medal(p, d, day));
        b.act("Салют — 40 ₭", "Просто так. Потому что можно.", d.treasury >= 40, () -> {
            d.money(-40);
            salute(p, 9);
            d.rate(d.fresh(PresidentData.SALUTE, day) ? 2 : 0);
            d.done(PresidentData.SALUTE, day);
            return "Небо в искрах. Собаки против, дети за.";
        });
        boolean guests = d.fresh(PresidentData.GUESTS, day);
        b.act("Приём граждан", !home ? "На своей земле и на своих ногах." : guests ? "Трое подойдут по очереди, каждый со своей бедой. Раз в день." : "Сегодня уже принимали. Очередь разошлась довольная.", home && guests, () -> reception(p, d, server, false));
        boolean envoy = General.phase(server) != WarData.WAR && (d.did[PresidentData.ENVOY] < 0L || d.did[PresidentData.ENVOY] < day - 1L);
        b.act("Принять посла Штайнбурга", !home ? "На своей земле и на своих ногах." : envoy ? "Приедет сам, с подарком и вопросом." : "Посол занят или война. Раз в два дня.", home && envoy, () -> reception(p, d, server, true));
        boolean party = President.now(server) < d.festUntil;
        boolean rest = d.did[PresidentData.FEST] < 0L || d.did[PresidentData.FEST] < day - 4L;
        b.act("Объявить праздник — 220 ₭", party ? "Уже гуляют." : rest ? "Сутки: цены −15 %, зарплаты +25 %, шуметь ночью можно." : "Недавно гуляли: раз в пять дней.", !party && rest && d.treasury >= 220, () -> {
            d.money(-220);
            d.rate(6);
            d.done(PresidentData.FEST, day);
            d.festUntil = President.now(server) + President.DAY;
            sync(d, President.now(server));
            String name = Lines.pick(p, "state.fest");
            salute(p, 6);
            General.post(server, "🎊 Указ: сегодня в Кредитограде " + name + "! Скидки, премии и песни до утра", true);
            return "Сегодня " + name + "! Страна уже накрывает столы.";
        });
        b.go("Референдум", d.poll > 0 ? "Идёт: «" + POLLS[d.poll - 1][0] + "»" : "Спросить у всех сразу.", "референдум");
        b.go("Помиловать заключённого", "Позвонить в колонию и назвать фамилию.", "помилование");
        return b.go("← Назад", "", "государство");
    }

    private static final String[] VISITORS = {"Марья Петровна", "Водитель Остап", "Студентка Ася", "Фермер Кузьма", "Учитель труда", "Папа с петицией", "Пекарь Лев", "Дачница Роза"};

    /** Приём: гости подходят настоящие, говорят, ждут ответа и уходят. */
    private static String reception(ServerPlayer p, PresidentData d, MinecraftServer server, boolean envoy) {
        if (Custody.scene(p) || Custody.busy(p)) {
            return "Сейчас не до гостей.";
        }

        d.done(envoy ? PresidentData.ENVOY : PresidentData.GUESTS, President.today(server));
        ServerLevel level = p.level();
        Event s = new Event(p, envoy ? "посол" : "приём граждан");
        double a = Math.toRadians(p.getYRot());
        Vec3 far = Office.land(level, p.position().add(-Math.sin(a) * 9.0, 0.0, Math.cos(a) * 9.0));
        int[] sum = new int[2];
        int first = p.getRandom().nextInt(VISITORS.length);
        for (int i = 0; i < (envoy ? 1 : 3); i++) {
            int k = i;
            OfficerEntity[] g = new OfficerEntity[1];
            s.run(() -> g[0] = s.actor(OfficerEntity.PUBLIC, envoy ? 15 : 13 + (first + k) % 3, envoy ? "Посол Штайнбурга" : VISITORS[(first + k * 3) % VISITORS.length], far, p.getYRot() + 180.0F));
            s.then("подходит", 160, null, () -> {
                if (g[0] == null || s.p.distanceTo(g[0]) < 2.0F) {
                    return true;
                }

                // встаёт чуть сбоку: ровно впереди гостя не видно из-за собственной спины
                Vec3 l = g[0].position().subtract(s.p.position()).multiply(1.0, 0.0, 1.0).normalize();
                Vec3 to = s.p.position().add(-Math.sin(a) * 2.3 - Math.cos(a) * 1.2, 0.0, Math.cos(a) * 2.3 - Math.sin(a) * 1.2);
                if (Math.hypot(g[0].getX() - to.x, g[0].getZ() - to.z) < 0.5) {
                    return true;
                }

                // отошли от места приёма — идут прямо к вам
                Walk.toward(g[0], s.p.distanceTo(g[0]) > 14.0F ? s.p.position().add(l.scale(2.4)) : to, 0.2);
                return false;
            });
            s.run(() -> {
                if (g[0] != null) {
                    g[0].lookAt(s.p.position());
                    g[0].act(Act.TALK);
                }
            }).pause(8);
            Summit.ask(s, () -> g[0], envoy ? "Посол Штайнбурга" : "Приём граждан", envoy ? "state.envoy" : "state.guest", q -> {
                sum[0] += Integer.parseInt(q[1].trim());
                sum[1] += Integer.parseInt(q[2].trim());
            });
            s.run(() -> {
                if (g[0] != null) {
                    g[0].act(Act.WAVE);
                }
            }).pause(16);
            s.then("уходит", 90, null, () -> g[0] == null || !Walk.toward(g[0], far, 0.24) || Math.hypot(g[0].getX() - far.x, g[0].getZ() - far.z) < 0.8);
            s.run(() -> s.dismiss(g[0]));
        }

        s.run(() -> {
            d.rate(sum[0]);
            d.trust(sum[1]);
            if (envoy) {
                BankService.give(s.p, new ItemStack(s.p.getRandom().nextBoolean() ? Items.PUMPKIN_PIE : Items.COOKIE, 4));
                General.relations(server, sum[1] > 0 ? 3 : -1);
                General.post(server, "🎩 {pK} [pK:принял/приняла] посла {Sа}. " + (sum[1] > 0 ? "Говорили тепло, подарили печенье" : "Говорили коротко, печенье забрали обратно… почти"), false);
            } else {
                General.post(server, "🪑 Приём граждан: {pK} [pK:выслушал/выслушала] троих. " + (sum[0] > 0 ? "Вышли довольные, один — с обещанием в рамке" : "Вышли молча. Дверь закрыли громко"), false);
            }

            ModChat.send(s.p, President.tag((envoy ? "Посол уехал." : "Приём окончен.") + sum(sum[0], sum[1])));
        });
        Custody.start(p, s);
        return "";
    }

    private static String parade(ServerPlayer p, PresidentData d, MinecraftServer server) {
        if (Custody.scene(p) || Custody.busy(p)) {
            return "Сейчас не до парада.";
        }

        ServerLevel level = p.level();
        double a = Math.toRadians(Math.round(p.getYRot() / 90.0F) * 90.0F);
        Vec3 f = new Vec3(-Math.sin(a), 0.0, Math.cos(a));
        Vec3 l = new Vec3(f.z, 0.0, -f.x);
        Vec3 mid = p.position().add(f.scale(5.0));
        for (int i = -3; i <= 3; i++) {
            Vec3 v = mid.add(l.scale(i * 3.0));
            if (Math.abs(Office.land(level, v).y - p.getY()) > 1.6) {
                return "Здесь негде маршировать: найдите площадку поровнее, шагов двадцать в ширину.";
            }
        }

        d.done(PresidentData.PARADE, President.today(server));
        d.money(-150);
        Event s = new Event(p, "парад");
        List<OfficerEntity> men = new ArrayList<>();
        int[] n = new int[1];
        s.run(() -> {
            Scene.title(p, Component.literal("ПАРАД").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("Гвардия Кредитограда. Равнение на президента!").withStyle(ChatFormatting.WHITE), 60);
            for (int i = 0; i < 8; i++) {
                Vec3 v = Office.land(level, mid.add(l.scale(11.0 + (i / 2) * 1.7)).add(f.scale(i % 2 * 1.4)));
                men.add(s.actor(OfficerEntity.SOLDIER, i % 6, i == 0 ? "Капитан гвардии Орлов" : "Гвардеец", v, (float)Math.toDegrees(Math.atan2(l.x, -l.z))));
            }
        }).pause(14);
        s.then("марш", 460, null, () -> {
            boolean all = true;
            n[0]++;
            for (int i = 0; i < men.size(); i++) {
                OfficerEntity o = men.get(i);
                if (o == null || !o.isAlive()) {
                    continue;
                }

                Vec3 to = Office.land(level, mid.add(l.scale(-11.0 + (i / 2) * 1.7)).add(f.scale(i % 2 * 1.4)));
                double side = o.position().subtract(mid).dot(l);
                boolean here = Math.hypot(o.getX() - to.x, o.getZ() - to.z) < 0.7 || !Walk.toward(o, to, 0.13) && n[0] > 420;
                all &= here;
                if (Math.abs(side) < 4.0 && o.act() != Act.SALUTE) {
                    o.act(Act.SALUTE);
                } else if (side < -4.0 && o.act() == Act.SALUTE) {
                    o.act(Act.STAND);
                }
            }

            if (n[0] % 8 == 0) {
                level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.RECORDS, 0.9F, n[0] % 32 == 0 ? 0.8F : 1.1F);
                level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.RECORDS, 0.5F, TUNE[n[0] / 8 % TUNE.length]);
            }

            if (n[0] % 60 == 30) {
                salute(p, 2);
            }

            if (n[0] == 90 && !men.isEmpty() && men.get(0) != null) {
                men.get(0).sayTo(p, Lines.pick(p, "state.parade"));
            }

            return all;
        });
        s.run(() -> {
            salute(p, 8);
            d.rate(5);
            General.mood(server, 0, -2);
            General.post(server, "🎖 Парад гвардии! {pK} [pK:принимал/принимала] его лично. Один гвардеец чихнул, но в ногу", true);
            for (ModNpc q : Street.people(p, 22.0)) {
                q.gesture(Act.CHEER, 80, null);
            }
        }).pause(50);
        Custody.start(p, s);
        return "";
    }

    /** Залпы вокруг президента. */
    static void salute(ServerPlayer p, int n) {
        ServerLevel level = p.level();
        RandomSource r = p.getRandom();
        int[] colors = {0xF2C230, 0x2F6FE0, 0xE8413C, 0xFFFFFF, 0x35C06B};
        for (int i = 0; i < n; i++) {
            ItemStack st = new ItemStack(Items.FIREWORK_ROCKET);
            st.set(
                DataComponents.FIREWORKS,
                new Fireworks(1 + r.nextInt(2), List.of(new FireworkExplosion(r.nextInt(3) == 0 ? FireworkExplosion.Shape.STAR : FireworkExplosion.Shape.LARGE_BALL, IntList.of(colors[r.nextInt(5)], colors[r.nextInt(5)]), IntList.of(0xFFF4B0), true, r.nextBoolean())))
            );
            double a = r.nextDouble() * Math.PI * 2.0;
            double far = 7.0 + r.nextDouble() * 9.0;
            level.addFreshEntity(new FireworkRocketEntity(level, p.getX() + Math.cos(a) * far, p.getY() + 5.0 + r.nextInt(5), p.getZ() + Math.sin(a) * far, st));
        }
    }

    private static String monument(ServerPlayer p, PresidentData d, MinecraftServer server) {
        ServerLevel level = p.level();
        double a = Math.toRadians(Math.round(p.getYRot() / 90.0F) * 90.0F);
        BlockPos c = BlockPos.containing(p.getX() - Math.sin(a) * 3.0, p.getY() + 0.01, p.getZ() + Math.cos(a) * 3.0);
        if (Zones.near(Zones.active(), c.getX(), c.getZ(), 3) != null || LawService.foreignHouse(p, c)) {
            return "Здесь чужая земля или дорога. Отойдите туда, где памятник никому не помешает.";
        }

        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos q = c.offset(x, 0, z);
                if (!level.getBlockState(q.below()).isFaceSturdy(level, q.below(), net.minecraft.core.Direction.UP) || !level.getBlockState(q).canBeReplaced() || !level.getBlockState(q.above()).canBeReplaced()
                    || !level.getBlockState(q.above(2)).isAir() || !level.getFluidState(q).isEmpty()) {
                    return "Нужна ровная свободная площадка три на три прямо перед вами.";
                }
            }
        }

        ArmorStand s = EntityType.ARMOR_STAND.create(level, EntitySpawnReason.EVENT);
        if (s == null) {
            return "Скульптор заболел.";
        }

        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                level.setBlockAndUpdate(c.offset(x, 0, z), x == 0 && z == 0 ? Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState() : Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState());
            }
        }

        s.snapTo(c.getX() + 0.5, c.getY() + 1.0, c.getZ() + 0.5, p.getYRot() + 180.0F, 0.0F);
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(p.getGameProfile()));
        s.setItemSlot(EquipmentSlot.HEAD, head);
        s.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
        s.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.GOLDEN_LEGGINGS));
        s.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
        s.setShowArms(true);
        s.setCustomName(Component.literal(d.name + " · от благодарного народа").withStyle(ChatFormatting.GOLD));
        s.setCustomNameVisible(true);
        s.setInvulnerable(true);
        level.addFreshEntity(s);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, c.getX() + 0.5, c.getY() + 2.0, c.getZ() + 0.5, 30, 0.8, 1.0, 0.8, 0.0);
        level.playSound(null, c, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        d.money(-250);
        d.statue = true;
        d.rate(p.getRandom().nextInt(100) < d.rating ? 4 : -4);
        General.post(server, "🗽 В Кредитограде открыт памятник: золотой, в полный рост. {pK} [pK:сказал/сказала]: «Это не я просил, это скульптор». Голуби уже осматривают", true);
        return "Готово. Голуби довольны.";
    }

    private static String medal(ServerPlayer p, PresidentData d, long day) {
        ModNpc best = null;
        for (ModNpc n : p.level().getEntitiesOfClass(ModNpc.class, p.getBoundingBox().inflate(5.0), q -> q.isAlive() && !q.isPuppet() && !q.speaking() && q.hasLineOfSight(p))) {
            best = best == null || n.distanceTo(p) < best.distanceTo(p) ? n : best;
        }

        if (best == null) {
            return "Рядом никого. Голубя наградить нельзя: он уже полковник.";
        }

        best.lookAt(p.position());
        best.gesture(Act.SALUTE, 60, null);
        best.sayTo(p, Lines.pick(p, "state.medal"));
        p.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, best.getX(), best.getY() + 1.4, best.getZ(), 16, 0.3, 0.4, 0.3, 0.1);
        p.level().playSound(null, best.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.3F);
        if (d.did[PresidentData.MEDAL] / 10L != day) {
            d.did[PresidentData.MEDAL] = day * 10L;
        }

        boolean more = d.did[PresidentData.MEDAL] % 10L < 3L;
        d.did[PresidentData.MEDAL] += more ? 1L : 0L;
        d.rate(more ? 1 : 0);
        d.setDirty();
        return more ? "Медаль «За терпение» вручена. Рейтинг +1." : "Вручена. Но медалей сегодня уже больше, чем героев: рейтинг не меняется.";
    }

    private static Office.Board poll(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Office.Board b = new Office.Board(p, "Референдум");
        if (d.poll > 0) {
            return b.line("Идёт голосование: «" + POLLS[d.poll - 1][0] + "» Итоги — завтра утром.").go("← Назад", "", "народ");
        }

        b.line("О чём спросим страну? Итоги утром. Чем выше рейтинг, тем охотнее скажут «да».");
        for (int i = 0; i < POLLS.length; i++) {
            int k = i;
            b.act(POLLS[i][0], "", true, () -> {
                d.poll = k + 1;
                d.pollAt = President.now(server) + 6000L;
                d.setDirty();
                General.post(server, "🗳 Завтра референдум: «" + POLLS[k][0] + "» Участки откроют в школах, буфет — везде", true);
                return "Бюллетени печатают. Ручки привязаны.";
            });
        }

        return b.go("← Назад", "", "народ");
    }

    private static Office.Board pardon(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long day = President.today(server);
        boolean can = d.did[PresidentData.PARDON] < 0L || d.did[PresidentData.PARDON] < day - 2L;
        Office.Board b = new Office.Board(p, "Помилование");
        b.line(can ? "Кому подпишем? Раз в три дня." : "Недавно уже миловали. Колония просит дать ей соскучиться.");
        for (int i = 0; i < CELL.length; i++) {
            int k = i;
            b.act(CELL[i], CELL_NOTE[i], can, () -> {
                d.done(PresidentData.PARDON, day);
                int rate = p.getRandom().nextInt(100) < 70 ? 4 : -3;
                d.rate(rate);
                General.post(server, "🕊 {pK} [pK:помиловал/помиловала] — " + CELL[k] + ". " + (rate > 0 ? "Бабушки у подъезда одобряют" : "Потерпевшие купили замки покрепче"), true);
                return CELL[k] + ": «" + Lines.pick(p, "state.pardon." + k) + "»" + sum(rate, 0);
            });
        }

        return b.go("← Назад", "", "народ");
    }

    // ------------------------------------------------------------------ рубильник

    private static Office.Board controls(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long now = President.now(server);
        ServerLevel level = server.overworld();
        Office.Board b = new Office.Board(p, "Рубильник страны");
        b.line("Большие кнопки. Ни одна не подписана «не нажимать», и это настораживает.");
        b.act("Разогнать тучи — 40 ₭", level.isRaining() ? "Метеослужба уже заряжает самолёт." : "Небо и так чистое. Но сутки хорошей погоды — это сутки.", d.treasury >= 40, () -> {
            d.money(-40);
            level.setWeatherParameters(24000, 0, false, false);
            d.rate(d.fresh(PresidentData.SKYWARD, President.today(server)) ? 1 : 0);
            d.done(PresidentData.SKYWARD, President.today(server));
            return "Солнце по расписанию. Метеоролог просит отпуск.";
        });
        b.act("Дождь на огороды — 30 ₭", "Дачники голосуют на выборах.", d.treasury >= 30 && !level.isRaining(), () -> {
            d.money(-30);
            level.setWeatherParameters(0, 9000, true, false);
            return "Полили всё, включая депутатов на веранде.";
        });
        boolean on = now < d.lightUntil;
        b.act("Свет в каждый дом на сутки — 110 ₭", on ? "Уже горит до " + President.clock(d.lightUntil) + "." : "Плановое отключение снимут сразу, новых сутки не будет.", !on && d.treasury >= 110, () -> {
            d.money(-110);
            d.lightUntil = now + President.DAY;
            d.rate(3);
            d.setDirty();
            sync(d, now);
            com.mavmavcat.domkredit.power.DtekService.spare(server, d.lightUntil);
            return "Рубильник вверх! Где-то радостно загудел холодильник.";
        });
        b.act("Все бригады на ремонт — 170 ₭", "Воронки, дома, рельсы и линии: сутки работы сделают сразу.", d.treasury >= 170, () -> {
            d.money(-170);
            General.hurry(server, 3.0);
            d.rate(1);
            return "Дорожкин выгнал на улицу всех, у кого есть лопата. И двоих без лопаты.";
        });
        b.act(d.orders ? "Генштаб отвечает сам" : "Ракеты — только по моему приказу", d.orders ? "Сейчас без вас никто не стреляет." : "Сейчас генштаб отвечает на каждый налёт, пока есть чем.", true, () -> {
            d.orders = !d.orders;
            d.setDirty();
            President.sync(d);
            return d.orders ? "Щитов: «Есть ждать приказа!»" : "Щитов: «Есть отвечать! Но экономно».";
        });
        return b.go("← Назад", "", "государство");
    }

    // ------------------------------------------------------------------ сосед: подарки, ярмарка, большой договор

    static void neighbour(Office.Board b, ServerPlayer p, PresidentData d, MinecraftServer server) {
        int phase = General.phase(server);
        long day = President.today(server);
        b.go("Отправить подарок", "Кексы, кот или танк из марципана.", "подарок");
        boolean calm = phase == WarData.PEACE;
        boolean fair = d.did[PresidentData.FAIR] < 0L || d.did[PresidentData.FAIR] < day - 3L;
        b.act("Ярмарка дружбы — 180 ₭", !calm ? "Только в мирное время." : d.trust < 45 ? "Доверия маловато: приедут, но хмурые." : fair ? "Обе стороны торгуют, поют и едят. Отношения растут." : "Недавно была. Раз в четыре дня.", calm && fair && d.trust >= 45 && d.treasury >= 180, () -> {
            d.money(-180);
            d.done(PresidentData.FAIR, day);
            d.trust(9);
            d.rate(4);
            General.relations(server, 9);
            d.festUntil = President.now(server) + 12000L;
            sync(d, President.now(server));
            General.post(server, "🎪 Ярмарка дружбы на границе! {pK} и {pS} мерились караваями. Победила бабушка из очереди", true);
            return "Ярмарка гудит. Полдня скидки, отношения +9.";
        });
        boolean pact = calm && d.trust >= 72 && Country.get(server).relations >= 68;
        b.act("Большой договор: неделя без ссор", pact ? "Подписать: восемь дней политикам запрещено ругаться." : "Нужны мир, доверие от 72 % и отношения от 68. Сейчас " + d.trust + " % и " + Country.get(server).relations + ".", pact, () -> {
            General.pact(server, 8);
            d.rate(8);
            d.trust(5);
            salute(p, 8);
            General.post(server, "🤝 {pK} и {pS} подписали Большой договор: восемь дней ни одной ссоры. Ручки забрали на память, обе — одну", true);
            return "Подписано! Восемь дней тишины. Настоящей.";
        });
    }

    private static Office.Board gift(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long day = President.today(server);
        boolean can = d.fresh(PresidentData.PRESENT, day);
        String who = General.enemy(server);
        Office.Board b = new Office.Board(p, "Подарок: " + who);
        b.line(can ? "Что положить в посылку? Вкусы у президентов разные: угадаете — запомнят." : "Сегодня посылка уже ушла.");
        int love = Math.floorMod(who.hashCode(), GIFTS.length);
        int hate = Math.floorMod(who.hashCode() / 7 + 1, GIFTS.length);
        for (int i = 0; i < GIFTS.length; i++) {
            int k = i;
            b.act(GIFTS[i] + " — " + GIFT_COST[i] + " ₭", "", can && d.treasury >= GIFT_COST[i], () -> {
                d.money(-GIFT_COST[k]);
                d.done(PresidentData.PRESENT, day);
                int by = k == love ? 9 : k == hate ? -3 : 3;
                d.trust(by);
                return who + ": «" + Lines.pick(p, by > 5 ? "state.gift.love" : by < 0 ? "state.gift.hate" : "state.gift.ok") + "»" + sum(0, by);
            });
        }

        return b.go("← Назад", "", "сосед");
    }

    // ------------------------------------------------------------------ интервью

    private static Office.Board talk(ServerPlayer p, PresidentData d, MinecraftServer server) {
        long day = President.today(server);
        Office.Board b = new Office.Board(p, "Интервью в прямом эфире");
        if (!d.fresh(PresidentData.SHOW, day) && d.asked <= 0) {
            return b.line("Сегодня вы уже были в эфире. Гримёр ещё отмывает кресло.").go("← Назад", "", "государство");
        }

        if (press == null) {
            press = Lines.pick(p, "state.press").split("\\|");
        }

        String[] q = press;
        b.line("Вопрос " + (d.asked + 1) + " из 3. " + q[0]);
        for (int i = 1; i < q.length; i++) {
            String[] a = q[i].split(";");
            b.act(a[0], "", true, () -> {
                int rate = Integer.parseInt(a[1]);
                d.rate(rate);
                d.trust(Integer.parseInt(a[2]));
                press = null;
                d.done(PresidentData.SHOW, day);
                d.asked++;
                d.buzz += rate;
                if (d.asked >= 3) {
                    General.post(server, d.buzz >= 5 ? "📺 Интервью года! {pK} [pK:ответил/ответила] на всё и [pK:унёс/унесла] кружку ведущей" : d.buzz >= 0 ? "📺 {pK} в эфире: сказано много, понято половина, зато честно" : "📺 Интервью смотрели всей страной. Молча. {pK} [pK:просит/просит] не пересматривать", true);
                    d.asked = 0;
                    d.buzz = 0;
                    Office.page(p, "государство");
                }

                d.setDirty();
                return a[3] + sum(rate, Integer.parseInt(a[2]));
            });
        }

        return b;
    }

    // ------------------------------------------------------------------ кортеж по адресам

    private static Office.Board places(ServerPlayer p, PresidentData d, MinecraftServer server) {
        Office.Board b = new Office.Board(p, "Кортеж: любой адрес");
        RoadNet net = RoadService.ready(server);
        int n = 0;
        if (net != null) {
            for (RoadNet.Node q : net.nodes) {
                if (q.name == null || q.name.isBlank() || n >= 16 || Country.foreignAt(q.fx, q.fz)) {
                    continue;
                }

                n++;
                b.act("«" + q.name + "»", (int)Math.hypot(q.fx - p.getX(), q.fz - p.getZ()) + " м отсюда.", true, () -> Office.ride(p, new Vec3(q.fx + 0.5, q.y + 1.0, q.fz + 0.5), "Кортеж: «" + q.name + "»"));
            }
        }

        b.line(n == 0 ? "Дороги ещё не построены: ехать пока некуда." : "Все места, куда ведёт дорога.");
        return b.go("← Назад", "", "кортеж");
    }
}

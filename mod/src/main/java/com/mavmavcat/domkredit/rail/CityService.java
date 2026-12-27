package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.food.Spoilage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Магазины, кафе и заведения Штайнбурга: у каждого за стойкой стоит продавец, меню — у него (ПКМ), цены — в талерах.
 * В кафе еду можно съесть за столиком: посидели — отдохнули. В кино показывают фильм, в бассейне плавают, в больнице лечат.
 */
public final class CityService {
    static final int SLOT = 1100;
    static final int GOODS = 0;
    static final int DISH = 1;
    static final int DRINK = 2;
    static final int HEAL = 3;
    static final int ROOM = 4;
    static final int FILM = 5;
    static final int SWIM = 6;
    static final int SAUNA = 7;

    /** Строка меню: название, что дают, сколько, цена в талерах, вид. */
    public record Offer(String name, Item item, int count, int price, int kind) {
    }

    /** Заведение: вывеска, имя продавца, что говорит, меню. */
    public record Menu(String title, String staff, String hello, Offer... offers) {
    }

    public static final Menu[] MENU = new Menu[]{
        new Menu("Кафе «Штрудель»", "Марта Штрудель", "Садитесь за любой столик — за столиком еда вкуснее!",
            new Offer("Кофе с молоком", Items.MILK_BUCKET, 0, 2, DRINK), new Offer("Яблочный штрудель", Items.PUMPKIN_PIE, 1, 3, DISH), new Offer("Гороховый суп", Items.BEETROOT_SOUP, 1, 3, DISH),
            new Offer("Брецель с маслом", Items.BREAD, 2, 2, DISH), new Offer("Омлет с грибами", Items.MUSHROOM_STEW, 1, 3, DISH)),
        new Menu("Кафе «У реки»", "Эмиль Вельле", "Столики на террасе — с видом на реку.",
            new Offer("Кофе", Items.MILK_BUCKET, 0, 2, DRINK), new Offer("Уха с набережной", Items.RABBIT_STEW, 1, 4, DISH), new Offer("Лосось на гриле", Items.COOKED_SALMON, 2, 4, DISH),
            new Offer("Жареная треска", Items.COOKED_COD, 2, 3, DISH), new Offer("Лимонад", Items.HONEY_BOTTLE, 0, 2, DRINK)),
        new Menu("Айс-кафе «Пломбир»", "Джованни Гелато", "Лучшее мороженое по эту сторону границы!",
            new Offer("Пломбир в рожке", Items.COOKIE, 4, 2, DISH), new Offer("Ягодный сорбет", Items.SWEET_BERRIES, 6, 2, DISH), new Offer("Айс-кофе", Items.MILK_BUCKET, 0, 2, DRINK),
            new Offer("Банановый сплит", Items.PUMPKIN_PIE, 1, 3, DISH)),
        new Menu("Кондитерская «Захер»", "Фрау Захер", "Рецепт торта не скажу даже под пыткой.",
            new Offer("Торт «Захер» целиком", Items.CAKE, 1, 8, GOODS), new Offer("Кусочек торта", Items.PUMPKIN_PIE, 1, 3, DISH), new Offer("Печенье к чаю", Items.COOKIE, 8, 2, GOODS),
            new Offer("Горячий шоколад", Items.HONEY_BOTTLE, 0, 2, DRINK)),
        new Menu("Ресторан «Ратскеллер»", "Обер Франц", "Столик на двоих? Ну хорошо, на одного.",
            new Offer("Венский шницель", Items.COOKED_PORKCHOP, 2, 5, DISH), new Offer("Гуляш", Items.RABBIT_STEW, 1, 4, DISH), new Offer("Стейк «Адлер»", Items.COOKED_BEEF, 2, 6, DISH),
            new Offer("Запечённый картофель", Items.BAKED_POTATO, 3, 3, DISH), new Offer("Курица по-штайнбургски", Items.COOKED_CHICKEN, 2, 4, DISH), new Offer("Виноградный сок", Items.HONEY_BOTTLE, 0, 2, DRINK)),
        new Menu("Кинотеатр «Люмьер»", "Билетёрша Лотта", "Попкорн в зале не разбрасывать!",
            new Offer("Билет на сеанс", Items.PAPER, 0, 3, FILM), new Offer("Попкорн", Items.COOKIE, 5, 1, GOODS), new Offer("Лимонад", Items.HONEY_BOTTLE, 0, 1, DRINK)),
        new Menu("Штадтбад", "Спасатель Уве", "По бортику не бегать, с вышки не прыгать — вышки нет.",
            new Offer("Плавание с дорожкой", Items.HEART_OF_THE_SEA, 0, 2, SWIM), new Offer("Сауна", Items.CAMPFIRE, 0, 3, SAUNA), new Offer("Полотенце на память", Items.WHITE_CARPET, 1, 2, GOODS)),
        new Menu("Гостиница «Адлер»", "Портье Генрих", "Номера с видом на вокзал: свой ключ, своя кровать — до полудня.",
            new Offer("Номер на ночь", Items.RED_BED, 0, 5, ROOM), new Offer("Завтрак в номер", Items.BREAD, 3, 2, DISH)),
        new Menu("Городская больница", "Доктор Пульс", "На что жалуетесь? Только коротко.",
            new Offer("Приём и лечение", Items.GLISTERING_MELON_SLICE, 0, 4, HEAL), new Offer("Аптечка (золотое яблоко)", Items.GOLDEN_APPLE, 1, 12, GOODS)),
        new Menu("Аптека «Каланча»", "Провизор Анна", "По рецепту — скидка. Рецепта нет? Скидки тоже.",
            new Offer("Средство от яда (молоко)", Items.MILK_BUCKET, 1, 2, GOODS), new Offer("Мёд от кашля", Items.HONEY_BOTTLE, 2, 3, GOODS), new Offer("Бинты (бумага)", Items.PAPER, 8, 2, GOODS),
            new Offer("Золотая морковь — для зрения", Items.GOLDEN_CARROT, 3, 5, GOODS)),
        new Menu("Книжная лавка", "Букинист Отто", "Читать не вредно, вредно не читать.",
            new Offer("Книга", Items.BOOK, 3, 3, GOODS), new Offer("Блокнот с пером", Items.WRITABLE_BOOK, 1, 2, GOODS), new Offer("Карта", Items.MAP, 1, 2, GOODS), new Offer("Книжная полка", Items.BOOKSHELF, 2, 6, GOODS)),
        new Menu("Цветы «Флора»", "Флора Блюм", "Кому букет? Ой, вы покраснели!",
            new Offer("Букет: тюльпаны и маки", Items.RED_TULIP, 6, 2, GOODS), new Offer("Розовый куст", Items.ROSE_BUSH, 2, 2, GOODS), new Offer("Саженец вишни", Items.CHERRY_SAPLING, 1, 3, GOODS),
            new Offer("Горшок", Items.FLOWER_POT, 2, 1, GOODS), new Offer("Костная мука", Items.BONE_MEAL, 16, 3, GOODS)),
        new Menu("Лавка «Молоток»", "Мастер Хаммер", "Инструмент вечный. Ну, почти.",
            new Offer("Железная кирка", Items.IRON_PICKAXE, 1, 6, GOODS), new Offer("Железный топор", Items.IRON_AXE, 1, 6, GOODS), new Offer("Железная лопата", Items.IRON_SHOVEL, 1, 3, GOODS),
            new Offer("Ведро", Items.BUCKET, 1, 5, GOODS), new Offer("Фонари", Items.LANTERN, 4, 4, GOODS), new Offer("Батарейки", null, 4, 3, GOODS)),
        new Menu("Лавка «Колоняль»", "Бабушка Гретель", "Всё свежее, вчера ещё бегало.",
            new Offer("Хлеб", Items.BREAD, 4, 3, GOODS), new Offer("Яйца", Items.EGG, 8, 2, GOODS), new Offer("Сахар", Items.SUGAR, 12, 2, GOODS), new Offer("Картофель", Items.POTATO, 8, 2, GOODS),
            new Offer("Сырая говядина", Items.BEEF, 4, 4, GOODS)),
        new Menu("Мясо и рыба Отто", "Мясник Отто", "Нож острый, шутки тупые.",
            new Offer("Говядина", Items.BEEF, 4, 4, GOODS), new Offer("Свинина", Items.PORKCHOP, 4, 4, GOODS), new Offer("Лосось", Items.SALMON, 4, 3, GOODS), new Offer("Жаркое", Items.COOKED_BEEF, 3, 5, GOODS))
    };

    /** Фильмы: название и что происходит на экране. */
    private static final String[][] FILMS = new String[][]{
        {"«Крипер, который хотел обниматься»", "Он родился зелёным и одиноким.", "Все от него убегали. Даже кошки. Особенно кошки.", "Но однажды он встретил глухую бабушку с вязанием…", "«Какой тёплый мальчик!» — сказала она.",
            "Он шипел от счастья. Очень долго шипел.", "Титры. В зале подозрительно тихо, и пахнет порохом."},
        {"«Последний медяк Кредитограда»", "Город перешёл на кредо. Меди больше нет.", "Только у одного деда под матрасом — старый слиток.", "Банк звонит. Дед не берёт трубку. Трубки у деда нет.", "Погоня на такси! Счётчик тикает: девять, восемнадцать…",
            "«Это не деньги, — шепчет дед. — Это память».", "Титры. Кто-то на заднем ряду всхлипывает."},
        {"«Ночной поезд в Штайнбург»", "Купе №7. Четыре пассажира, один чемодан.", "Проводник гасит свет. Свет зажигается — чемодана нет!", "Инспектор допрашивает всех. Все врут. Инспектор тоже.", "На границе находят чемодан. В нём — ещё один инспектор.",
            "«Я следил за собой», — признаётся он.", "Титры. Вы ничего не поняли, но было красиво."},
        {"«Шахтёр и Алмаз»", "Глубина минус пятьдесят девять. Факелов — два.", "«Не копай под себя», — учил отец. Герой не слушал отца.", "Лава слева. Лава справа. Сверху — гравий.", "Она сверкнула в темноте… Это была лазуритовая руда.",
            "Но он всё равно полюбил её.", "Титры. Весь зал аплодирует кирке."}
    };

    private static final class Visit {
        int parcel;
        int kind;
        long until;
        int step;
        int film;
    }

    private static final Map<UUID, Visit> VISITS = new HashMap<>();

    private CityService() {
    }

    static boolean has(CityPlan.Type type) {
        return switch (type) {
            case CAFE, RESTAURANT, CINEMA, POOL, HOTEL, CLINIC, SHOP_PHARMACY, SHOP_BOOKS, SHOP_FLOWERS, SHOP_TOOLS, SHOP_GROCERY, FISH -> true;
            default -> false;
        };
    }

    /** По какому расписанию работает заведение на войне. */
    static com.mavmavcat.domkredit.war.Hours.Place shift(int menu) {
        return switch (menu) {
            case 0, 1, 2, 3, 4 -> com.mavmavcat.domkredit.war.Hours.Place.CAFE;
            case 5, 6 -> com.mavmavcat.domkredit.war.Hours.Place.FUN;
            case 7 -> com.mavmavcat.domkredit.war.Hours.Place.HOTEL;
            case 8, 9 -> com.mavmavcat.domkredit.war.Hours.Place.CLINIC;
            default -> com.mavmavcat.domkredit.war.Hours.Place.SHOP;
        };
    }

    /** Меню участка (−1 — здесь ничего не продают). */
    static int menu(CityPlan.Parcel p) {
        return switch (p.type()) {
            case CAFE -> p.name().contains("реки") ? 1 : (p.name().contains("Айс") ? 2 : (p.name().contains("Захер") ? 3 : 0));
            case RESTAURANT -> 4;
            case CINEMA -> 5;
            case POOL -> 6;
            case HOTEL -> 7;
            case CLINIC -> 8;
            case SHOP_PHARMACY -> 9;
            case SHOP_BOOKS -> 10;
            case SHOP_FLOWERS -> 11;
            case SHOP_TOOLS -> 12;
            case SHOP_GROCERY -> 13;
            case FISH -> 14;
            default -> -1;
        };
    }

    static List<CityPlan.Parcel> places() {
        List<CityPlan.Parcel> out = new ArrayList<>();
        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            if (menu(p) >= 0) {
                out.add(p);
            }
        }

        return out;
    }

    static CityPlan.Parcel byMenu(int menu) {
        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            if (menu(p) == menu) {
                return p;
            }
        }

        return null;
    }

    public static ItemStack icon(Offer o) {
        return new ItemStack(o.item() == null ? ModItems.RAIL_BATTERY : o.item(), Math.max(1, o.count()));
    }

    /** Сколько это стоит сегодня: в войну дороже. */
    static int cost(net.minecraft.server.MinecraftServer server, Offer o) {
        return com.mavmavcat.domkredit.war.WarEconomy.city(o.price(), com.mavmavcat.domkredit.war.WarEconomy.cityFactor(server));
    }

    private static void say(ServerPlayer p, Menu m, String text) {
        com.mavmavcat.domkredit.ModChat.send(p, Country.tag(m.staff(), text));
    }

    /** Покупка у продавца. null — всё хорошо (или текст отказа). */
    static String buy(ServerPlayer p, CityNpcEntity npc, int item) {
        int k = npc.slot - SLOT;
        if (k < 0 || k >= MENU.length || item < 0 || item >= MENU[k].offers().length) {
            return "Нет такого в меню.";
        }

        String shut = com.mavmavcat.domkredit.war.Hours.closed(p.level().getServer(), true, shift(k));
        if (shut != null) {
            return shut;
        }

        Menu m = MENU[k];
        Offer o = m.offers()[item];
        CityPlan.Parcel at = byMenu(k);
        ServerLevel level = p.level();
        if (o.kind() == HEAL && p.getHealth() >= p.getMaxHealth() && p.getActiveEffects().stream().noneMatch(e -> !e.getEffect().value().isBeneficial())) {
            return "Доктор Пульс: «Вы здоровы как бык. Не занимайте очередь».";
        }

        if (o.kind() == ROOM) {
            String full = Hotel.full(p);
            if (full != null) {
                return full;
            }
        }

        String why = Country.pay(p, cost(p.level().getServer(), o), o.name());
        if (why != null) {
            return why;
        }

        level.playSound(null, npc.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 0.4F, 1.4F);
        switch (o.kind()) {
            case GOODS -> {
                hand(p, o);
                say(p, m, "«" + o.name() + " — ваше. Заходите ещё!»");
            }
            case DISH -> {
                hand(p, o);
                visit(p, at, DISH, 1200);
                say(p, m, "«" + o.name() + "! Присаживайтесь (ПКМ по стулу) — за столиком и отдохнёте, и наедитесь досыта».");
            }
            case DRINK -> {
                p.getFoodData().eat(2, 0.4F);
                effect(p, MobEffects.SPEED, 1800, 0);
                visit(p, at, DISH, 900);
                level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.6F, 1.0F);
                say(p, m, "«" + o.name() + ", пожалуйста». Бодрит!");
            }
            case HEAL -> {
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                level.sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 2.0, p.getZ(), 6, 0.4, 0.3, 0.4, 0.0);
                say(p, m, "«Дышите. Не дышите. Всё, здоровы. Следующий!»");
            }
            case ROOM -> say(p, m, Hotel.checkIn(p));
            case FILM -> {
                Visit v = visit(p, at, FILM, 1200);
                v.film = p.getRandom().nextInt(FILMS.length);
                say(p, m, "«Зал — за красной стеной, садитесь на любой диван. Сеанс через пару секунд: " + FILMS[v.film][0] + "».");
            }
            case SWIM -> {
                effect(p, MobEffects.DOLPHINS_GRACE, 2400, 0);
                effect(p, MobEffects.WATER_BREATHING, 2400, 0);
                visit(p, at, SWIM, 2400);
                say(p, m, "«Дорожка ваша на две минуты. Вода — двадцать шесть градусов!»");
            }
            default -> {
                visit(p, at, SAUNA, 1800);
                say(p, m, "«Сауна — деревянный домик в углу. Посидите минутку — как заново родитесь».");
            }
        }

        BankService.sync(p, false, null);
        return null;
    }

    private static void hand(ServerPlayer p, Offer o) {
        ItemStack s = icon(o);
        Spoilage.stamp(s, com.mavmavcat.domkredit.bank.BankService.now(p.level().getServer()));
        BankService.give(p, s);
    }

    private static Visit visit(ServerPlayer p, CityPlan.Parcel at, int kind, int ticks) {
        Visit v = new Visit();
        v.parcel = at == null ? -1 : at.id();
        v.kind = kind;
        v.until = p.level().getGameTime() + ticks;
        VISITS.put(p.getUUID(), v);
        return v;
    }

    private static void effect(ServerPlayer p, net.minecraft.core.Holder<MobEffect> e, int ticks, int level) {
        p.addEffect(new MobEffectInstance(e, ticks, level, false, false, true));
    }

    /** Раз в секунду: сидит за столиком — отдыхает, смотрит кино, плавает, парится. */
    static void tick(MinecraftServer server) {
        if (VISITS.isEmpty()) {
            return;
        }

        CityLife.Frame f = CityLife.frame();
        long now = server.overworld().getGameTime();
        VISITS.entrySet().removeIf(e -> {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            Visit v = e.getValue();
            if (p == null || f == null || now >= v.until || p.isRemoved()) {
                return true;
            }

            double[] aw = f.local(p.getX(), p.getZ());
            CityPlan.Parcel here = CityBuilder.PLAN.at((int)Math.floor(aw[0]), (int)Math.floor(aw[1]));
            if (here == null || here.id() != v.parcel) {
                return v.kind == FILM && v.step > 0;
            }

            v.step++;
            switch (v.kind) {
                case DISH -> {
                    if (p.isPassenger()) {
                        if (v.step % 4 == 0) {
                            p.getFoodData().eat(1, 0.6F);
                        }

                        if (v.step == 6) {
                            effect(p, MobEffects.REGENERATION, 300, 0);
                            effect(p, MobEffects.LUCK, 6000, 0);
                            p.displayClientMessage(Component.literal("Как же хорошо посидели… Вы отдохнули.").withStyle(ChatFormatting.GOLD), true);
                        }
                    }
                }
                case FILM -> {
                    String[] film = FILMS[v.film];
                    int k = (v.step - 3) / 5;
                    if (v.step >= 3 && (v.step - 3) % 5 == 0 && k < film.length) {
                        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 80, 10));
                        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(Component.literal(film[k]).withStyle(ChatFormatting.GRAY)));
                        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.literal(k == 0 ? "Люмьер" : " ").withStyle(ChatFormatting.WHITE)));
                    }

                    if (k >= film.length) {
                        effect(p, MobEffects.HASTE, 6000, 0);
                        effect(p, MobEffects.LUCK, 12000, 0);
                        p.displayClientMessage(Component.literal("Отличный фильм! Настроение на весь день.").withStyle(ChatFormatting.GOLD), true);
                        return true;
                    }
                }
                case SWIM -> {
                    if (p.isInWater() && v.step % 10 == 0) {
                        effect(p, MobEffects.REGENERATION, 100, 0);
                    }
                }
                case SAUNA -> {
                    // домик в углу участка
                    if (here.u((int)Math.floor(aw[0]), (int)Math.floor(aw[1])) >= here.width() - 5) {
                        p.level().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 1.6, p.getZ(), 4, 0.8, 0.3, 0.8, 0.01);
                        if (v.step % 20 == 0) {
                            p.setHealth(p.getMaxHealth());
                            effect(p, MobEffects.RESISTANCE, 6000, 0);
                            p.displayClientMessage(Component.literal("Пар костей не ломит! Вы полны сил.").withStyle(ChatFormatting.GOLD), true);
                            return true;
                        }
                    }
                }
                default -> {
                }
            }

            return false;
        });
    }

    static void reset() {
        VISITS.clear();
    }
}

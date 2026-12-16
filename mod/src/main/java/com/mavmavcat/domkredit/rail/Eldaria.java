package com.mavmavcat.domkredit.rail;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.law.LawService;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/**
 * Жизнь в Эльдарии: документы и работа.
 *
 * Лестница документов: загранпаспорт (Дія) → виза (туристическая / рабочая по приглашению)
 * → ВНЖ (вид на жительство: работа по контракту + свой дом в Штайнбурге) → гражданство
 * (ВНЖ, стаж, дом, экзамен, чистая репутация) → присяга в ратуше и паспорт гражданина.
 * Подать можно на месте, в ратуше (решение быстрее), или онлайн из телефона («Эльдария»).
 *
 * Работа: 8 профессий с настоящими делами в городе (письма, чемоданы, хлеб, мусор, рыба,
 * кирпичи, ночной обход, разбор заявлений в ратуше). Смена — задание на 5–10 минут,
 * до 2 смен в игровой день. Разряд растёт со стажем (×1,0 → ×1,75), зарплаты растут вместе
 * с индексом зарплат страны, налог зависит от статуса (виза 15 %, ВНЖ 10 %, гражданство 6 %).
 */
public class Eldaria extends SavedData {
    public static final Codec<Eldaria> CODEC = CompoundTag.CODEC.xmap(Eldaria::fromTag, Eldaria::toTag);
    public static final SavedDataType<Eldaria> TYPE = new SavedDataType<>("domkredit_eldaria", Eldaria::new, CODEC, null);
    public final Map<UUID, Eldaria.Person> people = new HashMap<>();

    // --- документы ---
    public static final int RESIDENT_FEE = 150;
    public static final int RESIDENT_DAYS = 60;
    public static final int RESIDENT_RENEW = 15;
    public static final int RESIDENT_PROBATION = 3;
    public static final int CITIZEN_FEE = 400;
    public static final int CITIZEN_STAGE = 15;
    public static final int CITIZEN_RESIDENT_DAYS = 7;
    public static final int DAILY_SHIFTS = 2;
    public static final int MAX_STRIKES = 3;

    // --- места города (координаты в системе города: a — поперёк, w — вдоль главной улицы) ---
    static final String[] PLACE = new String[]{
        "Вокзал", "Рыночная площадь", "Ратуша", "Церковь", "Набережная", "Западная набережная", "Восточная набережная",
        "Палатка «Овощи и фрукты»", "Пекарня «Брецель»", "Палатка «Мясо и рыба»", "Палатка «Мёд и сувениры»", "Фонтан на привокзальной площади"
    };
    static final double[][] PLACE_AT = new double[][]{
        {12.0, 52.0}, {0.0, 146.0}, {0.0, 188.0}, {70.0, 188.0}, {20.0, 262.0}, {-60.0, 262.0}, {60.0, 262.0},
        {9.5, 161.5}, {-14.5, 161.5}, {17.5, 171.5}, {-14.5, 181.5}, {0.0, 64.0}
    };
    static final double[] CLERK_AT = new double[]{0.5, 200.5};

    // --- профессии ---
    public static final int POST = 0;
    public static final int PORTER = 1;
    public static final int BAKERY = 2;
    public static final int CLEANER = 3;
    public static final int FISHER = 4;
    public static final int MASON = 5;
    public static final int WATCH = 6;
    public static final int CLERK = 7;
    public static final Eldaria.Job[] JOBS = new Eldaria.Job[]{
        new Eldaria.Job("Почтальон", "Почта Эльдарии", 44, 6, 0, 9000,
            "Разнести 6 писем по домам Штайнбурга. Письма выдают в начале смены, адрес — на конверте."),
        new Eldaria.Job("Носильщик", "Вокзал Штайнбург-Центральный", 40, 4, 0, 9000,
            "Отнести 4 чемодана с вокзала по адресам. С чемоданом идёшь медленнее."),
        new Eldaria.Job("Развозчик хлеба", "Пекарня «Брецель»", 38, 5, 0, 9000,
            "Развезти 5 корзин свежего хлеба: палатки рынка и дома горожан. Хлеб не есть!"),
        new Eldaria.Job("Дворник", "Штадтверке Штайнбург", 36, 12, 0, 9000,
            "Собрать 12 мешков мусора на улицах рядом с вами (они появятся в начале смены)."),
        new Eldaria.Job("Рыбак", "Рыбная артель «Набережная»", 52, 8, 0, 12000,
            "Наловить 8 рыб — любую сырую, кроме фугу (удочку дадут) — и сдать Отто в палатке «Мясо и рыба» на рынке."),
        new Eldaria.Job("Каменщик", "Штайнбау", 68, 48, 1, 12000,
            "Сдать 48 каменных кирпичей на стройку у ратуши. Нужен ВНЖ или гражданство."),
        new Eldaria.Job("Ночной сторож", "Городская стража", 62, 6, 1, 0,
            "Ночью обойти 6 постов города и прогнать 4 монстров. Смена с 18:00 до рассвета. Нужен ВНЖ или гражданство."),
        new Eldaria.Job("Делопроизводитель ратуши", "Магистрат Штайнбурга", 95, 6, 2, 6000,
            "Разобрать 6 заявлений (визы, ВНЖ, гражданство) по правилам. Ошибка — минус 15 % к оплате. Только для граждан.")
    };
    static final String[] GRADE = new String[]{"Стажёр", "Работник", "Старший", "Мастер"};
    static final int[] GRADE_FROM = new int[]{0, 5, 15, 30};
    static final double[] GRADE_MULT = new double[]{1.0, 1.2, 1.45, 1.75};

    // --- экзамен на гражданство ---
    static final int EXAM_SIZE = 5;
    static final int EXAM_PASS = 4;

    public static Eldaria get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public Eldaria.Person of(UUID id) {
        return this.people.computeIfAbsent(id, k -> new Eldaria.Person());
    }

    private static long now(MinecraftServer s) {
        return BankService.now(s);
    }

    private static long today(MinecraftServer s) {
        return BankService.dayIndex(now(s));
    }

    private static void tell(ServerPlayer p, String who, String text) {
        ModChat.send(p, Country.tag(who, text));
    }

    // ===================== статусы =====================

    public static boolean citizen(MinecraftServer s, UUID id) {
        Eldaria.Person p = get(s).people.get(id);
        return p != null && p.citizen;
    }

    public static boolean resident(MinecraftServer s, UUID id) {
        Eldaria.Person p = get(s).people.get(id);
        return p != null && (p.citizen || p.residentUntil >= today(s));
    }

    /** Паспорт гражданина Эльдарии при себе. */
    public static boolean hasCitizenPassport(ServerPlayer pl) {
        Eldaria.Person p = get(pl.level().getServer()).people.get(pl.getUUID());
        return p != null && p.citizen && Travel.hasPassportItem(pl, p.passport);
    }

    /** Можно ли работать легально: гражданство, ВНЖ или рабочая виза. */
    static boolean legal(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        return resident(s, pl.getUUID()) || Travel.visa(s, Travel.get(s).of(pl.getUUID()), 1) != null;
    }

    static int access(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        return citizen(s, pl.getUUID()) ? 2 : (resident(s, pl.getUUID()) ? 1 : (legal(pl) ? 0 : -1));
    }

    static double taxRate(ServerPlayer pl) {
        return switch (access(pl)) {
            case 2 -> 0.06;
            case 1 -> 0.10;
            case 0 -> 0.15;
            default -> 0.0;
        };
    }

    static String statusName(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria.Person p = get(s).of(pl.getUUID());
        if (p.citizen) {
            return "гражданин Эльдарии";
        } else if (p.residentUntil >= today(s)) {
            return "ВНЖ до дня " + (p.residentUntil + 1L);
        } else {
            return Travel.visa(s, Travel.get(s).of(pl.getUUID()), 1) != null ? "рабочая виза" : "без права на работу";
        }
    }

    static boolean ownsHouse(ServerPlayer pl) {
        return Country.get(pl.level().getServer()).owners.containsValue(pl.getUUID());
    }

    static boolean deportedRecently(MinecraftServer s, Travel.Person tp, int days) {
        long d = today(s);
        for (long[] st : tp.stamps) {
            if (st[1] == 3L && st[0] >= d - days) {
                return true;
            }
        }

        return false;
    }

    /** В ратуше (рядом с чиновником) — подача «на месте». */
    static boolean atTownHall(ServerPlayer pl) {
        double[] aw = local(pl);
        return aw != null && Math.hypot(aw[0] - CLERK_AT[0], aw[1] - CLERK_AT[1]) <= 16.0;
    }

    static double[] local(ServerPlayer pl) {
        CityLife.Frame f = CityLife.frame();
        return f == null || pl.level() != pl.level().getServer().overworld() ? null : f.local(pl.getX(), pl.getZ());
    }

    /** Что мешает подать на ВНЖ (null — всё в порядке). */
    static String residentBlocker(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria.Person p = get(s).of(pl.getUUID());
        Travel.Person tp = Travel.get(s).of(pl.getUUID());
        if (p.citizen) {
            return "Вы уже гражданин — ВНЖ не нужен.";
        } else if (p.residentUntil >= today(s) && p.residentUntil - today(s) > RESIDENT_RENEW) {
            return "ВНЖ действует до дня " + (p.residentUntil + 1L) + ". Продлить можно за " + RESIDENT_RENEW + " дней до конца.";
        } else if (!Travel.passportOk(s, tp)) {
            return "Нужен действующий загранпаспорт.";
        } else if (p.job < 0) {
            return "Нужна работа по контракту в Штайнбурге (Биржа труда).";
        } else if (p.total < RESIDENT_PROBATION) {
            return "Нужно отработать испытательный срок: " + RESIDENT_PROBATION + " смены (у вас " + p.total + ").";
        } else if (!ownsHouse(pl)) {
            return "Нужно своё жильё в Штайнбурге (купить в ратуше).";
        } else if (BankData.get(s).fines(pl.getUUID()) > 0) {
            return "Сначала оплатите штрафы в Дії.";
        } else if (LawService.wanted(pl)) {
            return "Вы в розыске.";
        } else if (tp.banUntil >= today(s)) {
            return "Действует запрет въезда.";
        } else {
            return deportedRecently(s, tp, 30) ? "Депортация меньше 30 дней назад." : null;
        }
    }

    /** Что мешает подать на гражданство (null — всё в порядке). */
    static String citizenBlocker(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria.Person p = get(s).of(pl.getUUID());
        Travel.Person tp = Travel.get(s).of(pl.getUUID());
        long d = today(s);
        if (p.citizen) {
            return "Вы уже гражданин Эльдарии.";
        } else if (p.citizenApproved) {
            return "Гражданство уже одобрено — придите в ратушу на присягу.";
        } else if (p.residentUntil < d) {
            return "Нужен действующий ВНЖ.";
        } else if (p.residentFrom > d - CITIZEN_RESIDENT_DAYS) {
            return "С ВНЖ нужно прожить " + CITIZEN_RESIDENT_DAYS + " дней (ещё " + (p.residentFrom + CITIZEN_RESIDENT_DAYS - d) + ").";
        } else if (p.job < 0) {
            return "Нужна работа по контракту в Штайнбурге.";
        } else if (p.total < CITIZEN_STAGE) {
            return "Нужен стаж " + CITIZEN_STAGE + " смен в Эльдарии (у вас " + p.total + ").";
        } else if (!ownsHouse(pl)) {
            return "Нужно своё жильё в Штайнбурге.";
        } else if (!p.exam) {
            return "Нужно сдать экзамен на знание Эльдарии (в телефоне или в ратуше).";
        } else if (BankData.get(s).fines(pl.getUUID()) > 0) {
            return "Сначала оплатите штрафы в Дії.";
        } else if (LawService.wanted(pl)) {
            return "Вы в розыске.";
        } else if (tp.violations > 0 && deportedRecently(s, tp, 60)) {
            return "Нарушения визового режима и депортация за последние 60 дней.";
        } else {
            return tp.illegalWork > 0 && p.total < CITIZEN_STAGE * 2 ? "Была работа без визы — нужен двойной стаж (" + CITIZEN_STAGE * 2 + " смен)." : null;
        }
    }

    public static String applyResident(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (p.applyKind >= 0) {
            return "Заявление уже на рассмотрении.";
        }

        if (p.reapplyDay > today(s)) {
            return "После отказа подать снова можно с дня " + (p.reapplyDay + 1L) + ".";
        }

        String why = residentBlocker(pl);
        if (why != null) {
            return why;
        }

        why = Country.pay(pl, RESIDENT_FEE);
        if (why != null) {
            return why;
        }

        boolean onSite = atTownHall(pl);
        p.applyKind = 0;
        p.applyOnline = !onSite;
        p.applyDecide = now(s) + (onSite ? 3000L : 12000L);
        e.setDirty();
        tell(pl, onSite ? "Ратуша Штайнбурга" : "Эльдария.Онлайн",
            "Заявление на ВНЖ принято (пошлина " + RESIDENT_FEE + " т). Решение " + (onSite ? "через 3 игровых часа." : "через полдня — на месте, в ратуше, было бы быстрее."));
        return null;
    }

    public static String applyCitizen(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (p.applyKind >= 0) {
            return "Заявление уже на рассмотрении.";
        }

        if (p.reapplyDay > today(s)) {
            return "После отказа подать снова можно с дня " + (p.reapplyDay + 1L) + ".";
        }

        String why = citizenBlocker(pl);
        if (why != null) {
            return why;
        }

        why = Country.pay(pl, CITIZEN_FEE);
        if (why != null) {
            return why;
        }

        boolean onSite = atTownHall(pl);
        p.applyKind = 1;
        p.applyOnline = !onSite;
        p.applyDecide = now(s) + (onSite ? 24000L : 48000L);
        e.setDirty();
        tell(pl, onSite ? "Ратуша Штайнбурга" : "Эльдария.Онлайн",
            "Заявление на гражданство принято (пошлина " + CITIZEN_FEE + " т). Решение — через " + (onSite ? "1 игровой день." : "2 игровых дня.")
                + " После одобрения — присяга в ратуше и паспорт гражданина.");
        return null;
    }

    public static String oath(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (p.citizen) {
            return "Вы уже гражданин.";
        }

        if (!p.citizenApproved) {
            return "Гражданство ещё не одобрено.";
        }

        if (!atTownHall(pl)) {
            return "Присягу приносят лично — в ратуше Штайнбурга, у господина Аммермана.";
        }

        p.citizen = true;
        p.citizenApproved = false;
        p.citizenSince = today(s);
        p.passport = String.format(Locale.ROOT, "ЭЛ %06d", Math.floorMod(pl.getUUID().hashCode() * 17 + (int)now(s), 1000000));
        e.setDirty();
        BankService.give(pl, citizenPassport(pl, p));
        RailConfig c = RailConfig.get();
        tell(pl, "Ратуша Штайнбурга",
            "Поздравляем! Вы принесли присягу и стали гражданином " + c.countryOf + ". Паспорт " + p.passport
                + " у вас. Теперь: въезд без визы и без срока, налог 6 %, работа в ратуше, дома в " + c.foreignCity + " на 10 % дешевле.");
        Messenger.post(s, 3, "В ратуше " + c.foreignCity + " новый гражданин: " + pl.getGameProfile().name() + " принёс присягу.");
        Travel.record(pl, "гражданство " + c.countryOf + " (паспорт " + p.passport + ")");
        return null;
    }

    static ItemStack citizenPassport(ServerPlayer pl, Eldaria.Person p) {
        ItemStack st = new ItemStack(ModItems.PASSPORT);
        CompoundTag tag = new CompoundTag();
        tag.putString("passport", p.passport);
        tag.putString("owner", pl.getUUID().toString());
        tag.putBoolean("citizen", true);
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        st.set(DataComponents.CUSTOM_NAME, Component.literal("Паспорт гражданина " + RailConfig.get().countryOf).withStyle(s -> s.withItalic(false)));
        st.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("№ " + p.passport), Component.literal("Владелец: " + pl.getGameProfile().name()), Component.literal("Бессрочный"))));
        return st;
    }

    // ===================== экзамен =====================

    static String[][] examBank() {
        RailConfig c = RailConfig.get();
        return new String[][]{
            {"Главный город " + c.countryOf + "?", c.homeStation.split("-")[0], c.foreignCity, c.borderStation, "1"},
            {"Деньги " + c.countryOf + "?", "медь", c.currency, "золото", "1"},
            {"Где проходят границу на поезде?", c.platform1, c.borderStation, c.platform2, "1"},
            {"Где приносят присягу гражданина?", "в Дії", "на вокзале", "в ратуше " + c.foreignCity, "2"},
            {"Сколько смен в день можно отработать?", "одну", "две", "сколько угодно", "1"},
            {"Можно ли поставить свой дом в " + c.countryIn.replace("ию", "ии") + "?", "да, где угодно", "только купить в ратуше", "только у реки", "1"},
            {"Налог гражданина с зарплаты?", "6 %", "15 %", "30 %", "0"},
            {"Кто ведёт дела в ратуше?", "Господин Аммерман", "Ральф", "Ханна Вексель", "0"},
            {"Что нужно для ВНЖ?", "только деньги", "работа по контракту и своё жильё", "туристическая виза", "1"},
            {"Где обменять " + c.currency + "ы на медь?", "только в Кредитограде", "у обменника и в кассе вокзала", "нигде", "1"}
        };
    }

    public static String examStart(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (p.exam) {
            return "Экзамен уже сдан.";
        }

        if (p.examDay == today(s) && p.examAt < 0) {
            return "Пересдать можно завтра.";
        }

        String[][] bank = examBank();
        Random rng = new Random(pl.getUUID().getLeastSignificantBits() ^ now(s));
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < bank.length; i++) {
            idx.add(i);
        }

        java.util.Collections.shuffle(idx, rng);
        p.examQ = new int[EXAM_SIZE];
        for (int i = 0; i < EXAM_SIZE; i++) {
            p.examQ[i] = idx.get(i);
        }

        p.examAt = 0;
        p.examRight = 0;
        p.examDay = today(s);
        e.setDirty();
        return null;
    }

    public static String examAnswer(ServerPlayer pl, int option) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (p.examQ == null || p.examAt < 0 || p.examAt >= p.examQ.length) {
            return "Экзамен не начат.";
        }

        String[] q = examBank()[p.examQ[p.examAt]];
        if (option == Integer.parseInt(q[4])) {
            p.examRight++;
        }

        p.examAt++;
        if (p.examAt >= p.examQ.length) {
            boolean ok = p.examRight >= EXAM_PASS;
            p.exam = ok;
            p.examAt = -1;
            tell(pl, "Эльдария.Онлайн", ok
                ? "Экзамен сдан: " + p.examRight + " из " + EXAM_SIZE + ". Можно подавать на гражданство."
                : "Экзамен не сдан: " + p.examRight + " из " + EXAM_SIZE + " (нужно " + EXAM_PASS + "). Пересдача — завтра.");
        }

        e.setDirty();
        return null;
    }

    // ===================== работа =====================

    static int grade(int shifts) {
        int g = 0;
        for (int i = 0; i < GRADE_FROM.length; i++) {
            if (shifts >= GRADE_FROM[i]) {
                g = i;
            }
        }

        return g;
    }

    /** Ставка за смену с разрядом и индексом зарплат (до налога). */
    static int wage(MinecraftServer s, int job, int shifts) {
        return (int)Math.round(JOBS[job].pay * GRADE_MULT[grade(shifts)] * Country.get(s).wageIndex);
    }

    public static String sign(ServerPlayer pl, int job) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (job < 0 || job >= JOBS.length) {
            return "Нет такой вакансии.";
        }

        if (!CityLife.inCity(pl)) {
            return "Контракт подписывают на месте — в Штайнбурге (Биржа труда в ратуше или в телефоне, когда вы в городе).";
        }

        if (p.shift >= 0) {
            return "Сначала закончите смену.";
        }

        if (p.job == job) {
            return "Вы уже работаете здесь.";
        }

        if (p.firedJob == job && p.firedUntil >= today(s)) {
            return "Вас уволили отсюда — снова возьмут с дня " + (p.firedUntil + 1L) + ".";
        }

        int acc = access(pl);
        Eldaria.Job j = JOBS[job];
        if (acc < 0) {
            return "Без рабочей визы, ВНЖ или гражданства контракт не подпишут. Рабочая виза — Дія → Подорожі (по приглашению с вакансии).";
        }

        if (acc < j.access) {
            return j.access == 2 ? "Эта работа — только для граждан Эльдарии." : "Эта работа — для обладателей ВНЖ или граждан.";
        }

        p.job = job;
        p.jobSince = today(s);
        p.strikes = 0;
        e.setDirty();
        tell(pl, j.employer, "Контракт подписан: «" + j.title + "». Ставка — " + wage(s, job, p.shifts[job]) + " т за смену (" + GRADE[grade(p.shifts[job])] + "), до "
            + DAILY_SHIFTS + " смен в день. Начать смену — в телефоне («Эльдария») или в ратуше.");
        return null;
    }

    public static String quit(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (p.job < 0) {
            return "Вы нигде не работаете.";
        }

        if (p.shift >= 0) {
            abandon(pl, p, "смена прервана: увольнение");
        }

        tell(pl, JOBS[p.job].employer, "Вы уволились по собственному желанию. Стаж сохраняется.");
        p.job = -1;
        e.setDirty();
        return null;
    }

    public static String startShift(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (p.job < 0) {
            return "Сначала устройтесь на работу (Биржа труда).";
        }

        if (p.shift >= 0) {
            return "Смена уже идёт.";
        }

        if (!CityLife.inCity(pl)) {
            return "Смена начинается в Штайнбурге.";
        }

        Eldaria.Job j = JOBS[p.job];
        if (access(pl) < j.access) {
            return "Контракт приостановлен: продлите рабочую визу или ВНЖ.";
        }

        long d = today(s);
        if (p.day != d) {
            p.day = d;
            p.today = 0;
        }

        if (p.today >= DAILY_SHIFTS) {
            return "На сегодня хватит: " + DAILY_SHIFTS + " смены в день. Новая — завтра.";
        }

        long tod = Math.floorMod(pl.level().getDayTime(), 24000L);
        long t = now(s);
        long until;
        if (p.job == WATCH) {
            if (tod < 12000L || tod > 23000L) {
                return "Ночная стража заступает с 18:00 до 5:00.";
            }

            until = t + (24000L - tod);
        } else {
            if (tod > 14000L) {
                return "Дневные смены — с 6:00 до 20:00. Ночью работает только стража.";
            }

            until = t + j.time;
        }

        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return "Город ещё строится.";
        }

        int slots = p.job == POST || p.job == PORTER || p.job == BAKERY ? j.quota : (p.job == FISHER ? 1 : 0);
        int free = 0;
        for (int i = 0; i < 36; i++) {
            if (pl.getInventory().getItem(i).isEmpty()) {
                free++;
            }
        }

        if (free < slots) {
            return "Освободите место в инвентаре: для смены нужно " + slots + " свободных ячеек (сейчас " + free + ").";
        }

        Random rng = new Random(pl.getUUID().getMostSignificantBits() ^ t);
        p.shift = p.job;
        p.started = t;
        p.deadline = until;
        p.need = j.quota;
        p.done = 0;
        p.kills = 0;
        p.mistakes = 0;
        p.targets.clear();
        p.today++;
        String first = "";
        switch (p.job) {
            case POST, PORTER, BAKERY -> {
                List<CityPlan.Parcel> homes = homes();
                for (int i = 0; i < j.quota; i++) {
                    if (p.job == BAKERY && i < 3) {
                        // хлеб — сначала в палатки рынка (кроме самой пекарни)
                        int[] stalls = new int[]{7, 9, 10};
                        p.targets.add(-(stalls[i] + 1));
                    } else if (p.job == PORTER && i == 0) {
                        p.targets.add(-(2 + 1));
                    } else if (!homes.isEmpty()) {
                        p.targets.add(homes.get(rng.nextInt(homes.size())).id());
                    } else {
                        p.targets.add(-(1 + 1));
                    }
                }

                Item item = p.job == POST ? Items.PAPER : (p.job == PORTER ? Items.LEATHER : Items.BREAD);
                for (int code : p.targets) {
                    BankService.give(pl, carried(pl, item, p.job, address(code)));
                }

                first = p.job == POST ? "Письма у вас: адрес на каждом конверте." : (p.job == PORTER ? "Чемоданы у вас (с ними вы медленнее)." : "Корзины с хлебом у вас.");
            }
            case CLEANER -> {
                int spawned = litter(pl, f, j.quota, rng);
                first = "На улицах вокруг вас " + spawned + " мешков мусора — соберите их (подберите).";
                com.mavmavcat.domkredit.DomKredit.LOGGER.info("Эльдария: мусор {} из {} ({})", spawned, j.quota, litterWhy);
            }
            case FISHER -> {
                if (BankService.count(pl, Items.FISHING_ROD) <= 0) {
                    BankService.give(pl, new ItemStack(Items.FISHING_ROD));
                }

                first = "Удочка у вас. Ловите на набережной, сдавайте Отто в палатке «Мясо и рыба».";
            }
            case MASON -> first = "Несите каменные кирпичи (48) на стройку у ратуши — к господину Аммерману.";
            case WATCH -> {
                for (int k : new int[]{0, 11, 1, 2, 3, 4}) {
                    p.targets.add(-(k + 1));
                }

                int made = prowlers(pl, f, rng);
                first = "Обойдите посты (вокзал, фонтан, рынок, ратуша, церковь, набережная) и прогоните 4 монстров в городе"
                    + (made > 0 ? " — у постов уже бродят " + made + "." : ".");
            }
            case CLERK -> {
                newCase(p, rng);
                first = "Заявления — в телефоне («Эльдария»): одобрить или отказать по правилам.";
            }
            default -> {
            }
        }

        e.setDirty();
        tell(pl, j.employer, "Смена началась: " + j.desc + " " + first + " Время — до " + clock(until - t + tod) + ".");
        return null;
    }

    static String clock(long tod) {
        long t = Math.floorMod(tod, 24000L);
        long h = (t / 1000L + 6L) % 24L;
        long m = t % 1000L * 60L / 1000L;
        return String.format(Locale.ROOT, "%02d:%02d", h, m);
    }

    public static String abandonShift(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (p.shift < 0) {
            return "Смены нет.";
        }

        abandon(pl, p, "смена брошена");
        e.setDirty();
        return null;
    }

    private static void abandon(ServerPlayer pl, Eldaria.Person p, String why) {
        Eldaria.Job j = JOBS[p.shift];
        removeCarried(pl);
        p.shift = -1;
        p.targets.clear();
        p.strikes++;
        String fired = "";
        if (p.strikes >= MAX_STRIKES && p.job >= 0) {
            p.firedJob = p.job;
            p.firedUntil = today(pl.level().getServer()) + 3L;
            p.job = -1;
            fired = " Это " + MAX_STRIKES + "-е замечание — вы уволены (снова возьмут через 3 дня).";
        }

        tell(pl, j.employer, "Замечание: " + why + " (" + p.strikes + " из " + MAX_STRIKES + ")." + fired);
    }

    static List<CityPlan.Parcel> homes() {
        List<CityPlan.Parcel> out = new ArrayList<>();
        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            if (p.kind() == 0 && p.w0() > 0) {
                out.add(p);
            }
        }

        return out;
    }

    static String address(int code) {
        if (code < 0) {
            int k = -code - 1;
            return k >= 0 && k < PLACE.length ? PLACE[k] : "город";
        }

        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            if (p.id() == code) {
                double[] d = CityLife.door(p, false);
                String side = d[0] < -6.0 ? "левее главной" : (d[0] > 6.0 ? "правее главной" : "главная улица");
                return CityPlan.title(p) + " (" + side + ", " + (int)Math.round(d[1]) + " бл. от вокзала)";
            }
        }

        return "дом";
    }

    static double[] at(int code) {
        if (code < 0) {
            int k = -code - 1;
            return PLACE_AT[Math.max(0, Math.min(PLACE_AT.length - 1, k))];
        }

        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            if (p.id() == code) {
                return CityLife.door(p, false);
            }
        }

        return PLACE_AT[1];
    }

    static ItemStack carried(ServerPlayer pl, Item item, int job, String address) {
        ItemStack st = new ItemStack(item);
        CompoundTag tag = new CompoundTag();
        tag.putString("eldOwner", pl.getUUID().toString());
        tag.putInt("eldJob", job);
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        String name = switch (job) {
            case POST -> "Письмо: " + address;
            case PORTER -> "Чемодан: " + address;
            case BAKERY -> "Корзина хлеба: " + address;
            default -> "Мешок мусора";
        };
        st.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GOLD)));
        st.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Работа в " + RailConfig.get().foreignCity).withStyle(ChatFormatting.GRAY))));
        return st;
    }

    private static boolean ours(ItemStack st, ServerPlayer pl, int job) {
        if (st.isEmpty() || !st.has(DataComponents.CUSTOM_DATA)) {
            return false;
        }

        CompoundTag t = st.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return t.getIntOr("eldJob", -1) == job && (job == CLEANER || pl.getUUID().toString().equals(t.getStringOr("eldOwner", "")));
    }

    private static int countCarried(ServerPlayer pl, int job) {
        int n = 0;
        Inventory inv = pl.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (ours(inv.getItem(i), pl, job)) {
                n += inv.getItem(i).getCount();
            }
        }

        return n;
    }

    private static int takeCarried(ServerPlayer pl, int job, int max, String nameHas) {
        int n = 0;
        Inventory inv = pl.getInventory();
        for (int i = 0; i < inv.getContainerSize() && n < max; i++) {
            ItemStack st = inv.getItem(i);
            if (ours(st, pl, job) && (nameHas == null || st.getHoverName().getString().contains(nameHas))) {
                int k = Math.min(max - n, st.getCount());
                st.shrink(k);
                n += k;
            }
        }

        return n;
    }

    private static void removeCarried(ServerPlayer pl) {
        Inventory inv = pl.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.has(DataComponents.CUSTOM_DATA)) {
                CompoundTag t = st.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                if (t.contains("eldJob") && pl.getUUID().toString().equals(t.getStringOr("eldOwner", ""))) {
                    inv.setItem(i, ItemStack.EMPTY);
                }
            }
        }
    }

    static String litterWhy = "";

    private static int litter(ServerPlayer pl, CityLife.Frame f, int count, Random rng) {
        ServerLevel level = pl.level();
        double[] me = f.local(pl.getX(), pl.getZ());
        int made = 0;
        int[] why = new int[4];
        for (int tries = 0; tries < 600 && made < count; tries++) {
            double a = me[0] + (rng.nextDouble() * 2.0 - 1.0) * 45.0;
            double w = me[1] + (rng.nextDouble() * 2.0 - 1.0) * 45.0;
            if (!CityBuilder.core((int)Math.floor(a), (int)Math.floor(w)) || CityBuilder.PLAN.at((int)Math.floor(a), (int)Math.floor(w)) != null) {
                why[0]++;
                continue;
            }

            Vec3 v = f.world(a, w, 0.0);
            BlockPos bp = ground(level, BlockPos.containing(v));
            if (bp == null) {
                why[1]++;
                continue;
            }

            spawnLitter(pl, level, bp, rng);
            made++;
        }

        // на улицах места не нашлось (стройка, вода, тесно) — мешки появляются вокруг самого игрока
        for (int tries = 0; tries < 200 && made < count; tries++) {
            BlockPos near = pl.blockPosition().offset(rng.nextInt(15) - 7, 0, rng.nextInt(15) - 7);
            BlockPos bp = ground(level, near);
            if (bp == null) {
                why[2]++;
                continue;
            }

            spawnLitter(pl, level, bp, rng);
            made++;
        }

        litterWhy = "участки/вне города " + why[0] + ", нет земли " + why[1] + ", рядом нет земли " + why[2];
        return made;
    }

    /** Ближайший к pos (±4 по высоте) воздух над твёрдой не жидкой опорой, null — нет. */
    private static BlockPos ground(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return null;
        }

        for (int dy = 0; dy <= 8; dy++) {
            int off = (dy & 1) == 0 ? dy / 2 : -(dy + 1) / 2;
            BlockPos bp = pos.above(off);
            BlockPos below = bp.below();
            if (level.getBlockState(bp).getCollisionShape(level, bp).isEmpty()
                && level.getBlockState(bp).getFluidState().isEmpty()
                && !level.getBlockState(below).getCollisionShape(level, below).isEmpty()
                && level.getBlockState(below).getFluidState().isEmpty()) {
                return bp;
            }
        }

        return null;
    }

    private static void spawnLitter(ServerPlayer pl, ServerLevel level, BlockPos bp, Random rng) {
        ItemStack st = carried(pl, rng.nextBoolean() ? Items.BROWN_DYE : Items.GRAY_DYE, CLEANER, "");
        ItemEntity it = new ItemEntity(level, bp.getX() + 0.5, bp.getY() + 0.1, bp.getZ() + 0.5, st);
        it.setUnlimitedLifetime();
        it.setDeltaMovement(Vec3.ZERO);
        // мешок «адресный»: подобрать может только этот дворник, и уборка мусора мода (свежая стройка, дороги) его не тронет
        it.setTarget(pl.getUUID());
        level.addFreshEntity(it);
    }

    /** Ночью в освещённом городе монстры почти не появляются — стража выпускает «хулиганов» у постов сама. */
    private static int prowlers(ServerPlayer pl, CityLife.Frame f, Random rng) {
        ServerLevel level = pl.level();
        int made = 0;
        for (int tries = 0; tries < 60 && made < 4; tries++) {
            double[] at = PLACE_AT[new int[]{1, 2, 3, 4, 11}[rng.nextInt(5)]];
            double a = at[0] + (rng.nextDouble() * 2.0 - 1.0) * 8.0;
            double w = at[1] + (rng.nextDouble() * 2.0 - 1.0) * 8.0;
            if (CityBuilder.PLAN.at((int)Math.floor(a), (int)Math.floor(w)) != null) {
                continue;
            }

            BlockPos bp = BlockPos.containing(f.world(a, w, 0.0));
            if (!level.hasChunkAt(bp)) {
                continue;
            }

            for (int k = 0; k < 4 && !level.getBlockState(bp).getCollisionShape(level, bp).isEmpty(); k++) {
                bp = bp.above();
            }

            if (!level.getBlockState(bp).getCollisionShape(level, bp).isEmpty() || !level.getBlockState(bp.above()).getCollisionShape(level, bp.above()).isEmpty()) {
                continue;
            }

            net.minecraft.world.entity.monster.zombie.Zombie z = net.minecraft.world.entity.EntityType.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            if (z != null) {
                z.snapTo(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5, rng.nextFloat() * 360.0F, 0.0F);
                z.setCustomName(Component.literal("Хулиган"));
                level.addFreshEntity(z);
                made++;
            }
        }

        return made;
    }

    // --- разбор заявлений (делопроизводитель) ---
    static void newCase(Eldaria.Person p, Random rng) {
        // [вид: 0 туристическая виза, 1 рабочая виза, 2 ВНЖ, 3 гражданство; паспорт; приглашение/контракт; жильё; штрафы; депортация; экзамен]
        int kind = rng.nextInt(4);
        p.caseData = new int[]{kind, rng.nextDouble() < 0.85 ? 1 : 0, rng.nextDouble() < 0.7 ? 1 : 0, rng.nextDouble() < 0.65 ? 1 : 0,
            rng.nextDouble() < 0.2 ? 1 : 0, rng.nextDouble() < 0.12 ? 1 : 0, rng.nextDouble() < 0.7 ? 1 : 0, rng.nextInt(CASE_NAMES.length)};
    }

    static final String[] CASE_NAMES = new String[]{
        "Пётр Кошелёк", "Мария Ссудная", "Игорь Ипотекин", "Анна Процентова", "Семён Залогов", "Ольга Рассрочкина", "Виктор Кредитный", "Лиза Вкладова"
    };
    static final String[] CASE_KIND = new String[]{"туристическая виза", "рабочая виза", "ВНЖ", "гражданство"};

    /** Правильное решение по правилам Эльдарии (те же, что для самого игрока). */
    static boolean caseOk(int[] c) {
        boolean passport = c[1] == 1;
        boolean job = c[2] == 1;
        boolean house = c[3] == 1;
        boolean fines = c[4] == 1;
        boolean deported = c[5] == 1;
        boolean exam = c[6] == 1;
        return switch (c[0]) {
            case 0 -> passport && !deported;
            case 1 -> passport && job && !deported;
            case 2 -> passport && job && house && !fines && !deported;
            default -> passport && job && house && !fines && !deported && exam;
        };
    }

    public static String decide(ServerPlayer pl, boolean approve) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (p.shift != CLERK || p.caseData == null) {
            return "Сейчас нет заявлений.";
        }

        boolean right = approve == caseOk(p.caseData);
        if (!right) {
            p.mistakes++;
        }

        p.done++;
        tell(pl, "Магистрат", (right ? "Верно. " : "Ошибка: по правилам нужно было " + (caseOk(p.caseData) ? "одобрить" : "отказать") + ". ") + "Заявлений разобрано " + p.done + " из " + p.need + ".");
        if (p.done >= p.need) {
            finish(pl, p);
        } else {
            newCase(p, new Random(pl.getUUID().getLeastSignificantBits() ^ now(s) ^ p.done));
        }

        e.setDirty();
        return null;
    }

    // ===================== ход смены =====================

    public static void tick(MinecraftServer s) {
        if (s.getTickCount() % 10 != 3) {
            return;
        }

        Eldaria e = get(s);
        long t = now(s);
        for (Entry<UUID, Eldaria.Person> en : e.people.entrySet()) {
            ServerPlayer pl = s.getPlayerList().getPlayer(en.getKey());
            if (pl == null) {
                continue;
            }

            Eldaria.Person p = en.getValue();
            boolean changed = false;
            if (p.applyKind >= 0 && t >= p.applyDecide && s.getTickCount() % 40 == 3) {
                decideApplication(pl, p);
                changed = true;
            }

            if (p.shift >= 0) {
                if (t > p.deadline) {
                    timeout(pl, p);
                    changed = true;
                } else {
                    changed |= progress(pl, p);
                }
            }

            if (changed) {
                e.setDirty();
                // телефон сразу показывает новый прогресс смены и решения по заявлениям
                BankService.sync(pl, false, null);
            }
        }
    }

    private static void decideApplication(ServerPlayer pl, Eldaria.Person p) {
        MinecraftServer s = pl.level().getServer();
        int kind = p.applyKind;
        p.applyKind = -1;
        String who = p.applyOnline ? "Эльдария.Онлайн" : "Ратуша Штайнбурга";
        long d = today(s);
        if (kind == 0) {
            String why = residentBlocker(pl);
            if (why != null && !(p.residentUntil >= d && why.startsWith("ВНЖ действует"))) {
                p.refusal = why;
                p.reapplyDay = d + 2L;
                tell(pl, who, "В ВНЖ отказано: " + why + " Подать снова — с дня " + (p.reapplyDay + 1L) + ".");
                return;
            }

            if (p.residentUntil < d) {
                p.residentFrom = d;
            }

            p.residentUntil = Math.max(p.residentUntil, d - 1L) + RESIDENT_DAYS;
            p.refusal = "";
            tell(pl, who, "ВНЖ выдан до дня " + (p.residentUntil + 1L) + ": живёте и работаете без визы, налог 10 %, доступны работы каменщика и стражи, дома у реки.");
            Travel.record(pl, "вид на жительство до дня " + (p.residentUntil + 1L));
        } else {
            String why = citizenBlocker(pl);
            if (why != null) {
                p.refusal = why;
                p.reapplyDay = d + 3L;
                tell(pl, who, "В гражданстве отказано: " + why + " Подать снова — с дня " + (p.reapplyDay + 1L) + ".");
                return;
            }

            p.citizenApproved = true;
            p.refusal = "";
            tell(pl, who, "Гражданство одобрено! Придите в ратушу " + RailConfig.get().foreignCity + " к господину Аммерману — присяга и паспорт гражданина.");
        }
    }

    private static void timeout(ServerPlayer pl, Eldaria.Person p) {
        Eldaria.Job j = JOBS[p.shift];
        int part = p.need <= 0 ? 0 : (int)Math.floor(wage(pl.level().getServer(), p.shift, p.shifts[p.shift]) * 0.5 * p.done / p.need);
        if (part > 0) {
            BankService.give(pl, new ItemStack(ModItems.TALER, part));
        }

        int job = p.shift;
        abandon(pl, p, "не успели к концу смены (" + p.done + " из " + p.need + "), за сделанное — " + part + " т");
        Travel.illegalWork(pl);
        p.shift = -1;
        if (job != WATCH) {
            p.targets.clear();
        }
    }

    /** Проверка дел смены (раз в полсекунды). true — что-то изменилось. */
    private static boolean progress(ServerPlayer pl, Eldaria.Person p) {
        double[] me = local(pl);
        if (me == null) {
            return false;
        }

        boolean changed = false;
        navigate(pl, p, me);
        switch (p.shift) {
            case POST, PORTER, BAKERY -> {
                if (p.shift == PORTER && countCarried(pl, PORTER) > 0) {
                    pl.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 0, false, false));
                }

                for (int i = 0; i < p.targets.size(); i++) {
                    int code = p.targets.get(i);
                    double[] at = at(code);
                    if (Math.hypot(me[0] - at[0], me[1] - at[1]) <= 3.5) {
                        String addr = address(code);
                        if (takeCarried(pl, p.shift, 1, addr) > 0 || takeCarried(pl, p.shift, 1, null) > 0) {
                            p.targets.remove(i);
                            p.done++;
                            tell(pl, JOBS[p.shift].employer, "Доставлено: " + addr + " (" + p.done + " из " + p.need + ").");
                            changed = true;
                            break;
                        }
                    }
                }
            }
            case CLEANER -> {
                int got = takeCarried(pl, CLEANER, p.need - p.done, null);
                if (got > 0) {
                    p.done += got;
                    pl.displayClientMessage(Component.literal("Мусор: " + p.done + " из " + p.need).withStyle(ChatFormatting.GOLD), true);
                    changed = true;
                }
            }
            case FISHER -> {
                double[] st = PLACE_AT[9];
                if (Math.hypot(me[0] - st[0], me[1] - st[1]) <= 5.0) {
                    int got = takeItems(pl, Eldaria::rawFish, p.need - p.done);
                    if (got > 0) {
                        p.done += got;
                        tell(pl, JOBS[FISHER].employer, "Отто принял рыбу: " + p.done + " из " + p.need + ".");
                        changed = true;
                    }
                }
            }
            case MASON -> {
                if (Math.hypot(me[0] - CLERK_AT[0], me[1] - CLERK_AT[1]) <= 8.0) {
                    int got = takeItems(pl, st -> st.is(Items.STONE_BRICKS), p.need - p.done);
                    if (got > 0) {
                        p.done += got;
                        tell(pl, JOBS[MASON].employer, "Прораб принял кирпичи: " + p.done + " из " + p.need + ".");
                        changed = true;
                    }
                }
            }
            case WATCH -> {
                for (int i = 0; i < p.targets.size(); i++) {
                    double[] at = at(p.targets.get(i));
                    if (Math.hypot(me[0] - at[0], me[1] - at[1]) <= 5.0) {
                        String name = address(p.targets.get(i));
                        p.targets.remove(i);
                        p.done++;
                        tell(pl, JOBS[WATCH].employer, "Пост «" + name + "» обойдён (" + p.done + " из " + p.need + "), монстров прогнано " + p.kills + " из 4.");
                        changed = true;
                        break;
                    }
                }
            }
            default -> {
            }
        }

        boolean complete = p.done >= p.need && (p.shift != WATCH || p.kills >= 4);
        if (complete && p.shift != CLERK) {
            finish(pl, p);
            changed = true;
        }

        return changed;
    }

    // ===================== навигатор смены =====================

    /**
     * Навигатор: что у вас в руке, туда и ведём. Письмо/чемодан/хлеб — к дому с адреса на нём, рыба — к Отто,
     * кирпичи — на стройку у ратуши; ночной сторож — к ближайшему посту. Над хотбаром — стрелка и расстояние,
     * над дверью — светящийся столб, а от вас в сторону цели — «хлебные крошки» из частиц.
     */
    private static void navigate(ServerPlayer pl, Eldaria.Person p, double[] me) {
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return;
        }

        ItemStack hand = pl.getMainHandItem();
        double[] goal = null;
        String what = null;
        switch (p.shift) {
            case POST, PORTER, BAKERY -> {
                if (ours(hand, pl, p.shift)) {
                    String name = hand.getHoverName().getString();
                    for (int code : p.targets) {
                        if (name.contains(address(code))) {
                            goal = at(code);
                            what = address(code);
                            break;
                        }
                    }

                    if (goal == null && !p.targets.isEmpty()) {
                        goal = at(p.targets.get(0));
                        what = address(p.targets.get(0));
                    }
                }
            }
            case FISHER -> {
                if (rawFish(hand)) {
                    goal = PLACE_AT[9];
                    what = "Отто, палатка «Мясо и рыба»";
                } else if (hand.is(Items.FISHING_ROD)) {
                    goal = PLACE_AT[4];
                    what = "набережная — ловите рыбу";
                }
            }
            case MASON -> {
                if (hand.is(Items.STONE_BRICKS)) {
                    goal = CLERK_AT;
                    what = "стройка у ратуши";
                }
            }
            case WATCH -> {
                double best = Double.MAX_VALUE;
                for (int code : p.targets) {
                    double[] at = at(code);
                    double d = Math.hypot(me[0] - at[0], me[1] - at[1]);
                    if (d < best) {
                        best = d;
                        goal = at;
                        what = "пост «" + address(code) + "»";
                    }
                }
            }
            default -> {
            }
        }

        if (goal == null) {
            return;
        }

        Vec3 target = f.world(goal[0], goal[1], 0.0);
        double dx = target.x - pl.getX();
        double dz = target.z - pl.getZ();
        double dist = Math.hypot(dx, dz);
        // направление к цели относительно взгляда игрока
        double want = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = net.minecraft.util.Mth.wrapDegrees(want - pl.getYRot());
        String[] arrows = new String[]{"⬆ прямо", "⬈ правее", "➡ направо", "⬊ направо и назад", "⬇ назад", "⬋ налево и назад", "⬅ налево", "⬉ левее"};
        int k = Math.floorMod((int)Math.round(rel / 45.0), 8);
        String arrow = dist < 4.0 ? "✔ вы на месте" : arrows[k];
        pl.displayClientMessage(
            Component.literal("➜ " + what + " · " + Math.round(dist) + " бл · " + arrow).withStyle(ChatFormatting.GOLD), true
        );
        ServerLevel level = pl.level();
        // столб света над дверью (виден издалека, только вам)
        for (int y = 0; y < 8; y++) {
            level.sendParticles(pl, net.minecraft.core.particles.ParticleTypes.END_ROD, true, false, target.x, target.y + 0.5 + y * 0.9, target.z, 1, 0.05, 0.1, 0.05, 0.0);
        }

        // «хлебные крошки» по направлению к цели
        if (dist > 4.0) {
            double ux = dx / dist;
            double uz = dz / dist;
            for (int i = 2; i <= 10; i += 2) {
                if (i >= dist) {
                    break;
                }

                level.sendParticles(pl, net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, true, false,
                    pl.getX() + ux * i, pl.getY() + 0.3, pl.getZ() + uz * i, 1, 0.05, 0.05, 0.05, 0.0);
            }
        }
    }

    private static boolean rawFish(ItemStack s) {
        // любая сырая рыба, кроме фугу (ядовитая — Отто её не берёт)
        return s.is(Items.COD) || s.is(Items.SALMON) || s.is(Items.TROPICAL_FISH);
    }

    private static int takeItems(ServerPlayer pl, java.util.function.Predicate<ItemStack> what, int max) {
        int n = 0;
        Inventory inv = pl.getInventory();
        for (int i = 0; i < inv.getContainerSize() && n < max; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && what.test(st) && !st.has(DataComponents.CUSTOM_DATA)) {
                int k = Math.min(max - n, st.getCount());
                st.shrink(k);
                n += k;
            }
        }

        return n;
    }

    public static void onKill(ServerPlayer pl, LivingEntity victim) {
        if (!(victim instanceof Enemy) || !CityLife.inCity(pl)) {
            return;
        }

        Eldaria e = get(pl.level().getServer());
        Eldaria.Person p = e.people.get(pl.getUUID());
        if (p != null && p.shift == WATCH && p.kills < 4) {
            p.kills++;
            pl.displayClientMessage(Component.literal("Стража: монстров прогнано " + p.kills + " из 4").withStyle(ChatFormatting.GOLD), true);
            e.setDirty();
        }
    }

    /** Смена выполнена: расчётный листок и выплата. */
    private static void finish(ServerPlayer pl, Eldaria.Person p) {
        MinecraftServer s = pl.level().getServer();
        int job = p.shift;
        Eldaria.Job j = JOBS[job];
        int g = grade(p.shifts[job]);
        int base = wage(s, job, p.shifts[job]);
        long used = now(s) - p.started;
        long allowed = Math.max(1L, p.deadline - p.started);
        int bonus = job != WATCH && job != CLERK && used * 2L < allowed ? (int)Math.round(base * 0.15) : 0;
        int penalty = job == CLERK ? (int)Math.round(base * Math.min(0.6, 0.15 * p.mistakes)) : 0;
        int gross = base + bonus - penalty;
        double rate = taxRate(pl);
        int tax = (int)Math.round(gross * rate);
        int net = gross - tax;
        removeCarried(pl);
        BankService.give(pl, new ItemStack(ModItems.TALER, net));
        p.shifts[job]++;
        p.total++;
        p.earned += net;
        p.taxes += tax;
        p.shift = -1;
        p.targets.clear();
        p.caseData = null;
        if (p.strikes > 0 && p.total % 5 == 0) {
            p.strikes--;
        }

        StringBuilder slip = new StringBuilder();
        slip.append("День ").append(today(s) + 1L).append(" · ").append(j.title).append(" (").append(GRADE[g]).append("): ставка ").append(base).append(" т");
        if (bonus > 0) {
            slip.append(", премия за скорость +").append(bonus);
        }

        if (penalty > 0) {
            slip.append(", ошибки −").append(penalty);
        }

        slip.append(", налог ").append(Math.round(rate * 100.0)).append("% −").append(tax).append(" → на руки ").append(net).append(" т");
        p.slips.add(slip.toString());
        while (p.slips.size() > 8) {
            p.slips.remove(0);
        }

        int ng = grade(p.shifts[job]);
        tell(pl, j.employer, "Смена закрыта! Расчётный листок: " + slip.substring(slip.indexOf(":") + 2) + "." + (ng > g ? " Повышение: вы теперь «" + GRADE[ng] + "» (×" + GRADE_MULT[ng] + ")!" : ""));
        if (access(pl) < 0) {
            Travel.illegalWork(pl);
        }
    }

    // ===================== телефон =====================

    public static JsonObject json(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria.Person p = get(s).of(pl.getUUID());
        Country co = Country.get(s);
        RailConfig c = RailConfig.get();
        long d = today(s);
        long t = now(s);
        JsonObject o = new JsonObject();
        o.addProperty("country", c.country);
        o.addProperty("city", c.foreignCity);
        o.addProperty("status", statusName(pl));
        o.addProperty("citizen", p.citizen);
        o.addProperty("approved", p.citizenApproved);
        o.addProperty("passport", p.passport);
        o.addProperty("resident", p.residentUntil >= d ? p.residentUntil + 1L : -1L);
        o.addProperty("inCity", CityLife.inCity(pl));
        o.addProperty("townHall", atTownHall(pl));
        o.addProperty("index", co.wageIndex);
        o.addProperty("tax", Math.round(taxRate(pl) * 100.0));
        String rb = residentBlocker(pl);
        String cb = citizenBlocker(pl);
        o.addProperty("resBlock", rb == null ? "" : rb);
        o.addProperty("citBlock", cb == null ? "" : cb);
        o.addProperty("resFee", RESIDENT_FEE);
        o.addProperty("citFee", CITIZEN_FEE);
        o.addProperty("apply", p.applyKind);
        o.addProperty("applyLeft", Math.max(0L, p.applyDecide - t));
        o.addProperty("refusal", p.refusal);
        o.addProperty("exam", p.exam);
        if (p.examQ != null && p.examAt >= 0 && p.examAt < p.examQ.length) {
            String[] q = examBank()[p.examQ[p.examAt]];
            JsonObject ex = new JsonObject();
            ex.addProperty("n", p.examAt + 1);
            ex.addProperty("of", p.examQ.length);
            ex.addProperty("q", q[0]);
            JsonArray opts = new JsonArray();
            opts.add(q[1]);
            opts.add(q[2]);
            opts.add(q[3]);
            ex.add("opts", opts);
            o.add("examQ", ex);
        }

        o.addProperty("examRetry", p.examDay == d && p.examAt < 0 && !p.exam);
        o.addProperty("job", p.job);
        o.addProperty("total", p.total);
        o.addProperty("strikes", p.strikes);
        o.addProperty("todayLeft", Math.max(0, DAILY_SHIFTS - (p.day == d ? p.today : 0)));
        o.addProperty("earned", p.earned);
        o.addProperty("taxes", p.taxes);
        o.addProperty("access", access(pl));
        JsonArray jobs = new JsonArray();
        for (int i = 0; i < JOBS.length; i++) {
            Eldaria.Job j = JOBS[i];
            JsonObject jo = new JsonObject();
            jo.addProperty("title", j.title);
            jo.addProperty("employer", j.employer);
            jo.addProperty("pay", wage(s, i, p.shifts[i]));
            jo.addProperty("grade", GRADE[grade(p.shifts[i])]);
            jo.addProperty("shifts", p.shifts[i]);
            int g = grade(p.shifts[i]);
            jo.addProperty("next", g + 1 < GRADE_FROM.length ? GRADE_FROM[g + 1] : -1);
            jo.addProperty("access", j.access);
            jo.addProperty("desc", j.desc);
            jo.addProperty("fired", p.firedJob == i && p.firedUntil >= d ? p.firedUntil + 1L : -1L);
            jobs.add(jo);
        }

        o.add("jobs", jobs);
        if (p.shift >= 0) {
            JsonObject sh = new JsonObject();
            sh.addProperty("job", p.shift);
            sh.addProperty("done", p.done);
            sh.addProperty("need", p.need);
            sh.addProperty("kills", p.kills);
            sh.addProperty("left", Math.max(0L, p.deadline - t));
            JsonArray tg = new JsonArray();
            for (int code : p.targets) {
                tg.add(address(code));
            }

            sh.add("targets", tg);
            if (p.shift == CLERK && p.caseData != null) {
                int[] cd = p.caseData;
                JsonObject cs = new JsonObject();
                cs.addProperty("name", CASE_NAMES[cd[7] % CASE_NAMES.length]);
                cs.addProperty("kind", CASE_KIND[cd[0]]);
                cs.addProperty("facts", (cd[1] == 1 ? "паспорт есть" : "паспорта нет") + ", " + (cd[2] == 1 ? "работа/приглашение есть" : "работы нет") + ", "
                    + (cd[3] == 1 ? "жильё в городе есть" : "жилья нет") + ", " + (cd[4] == 1 ? "есть долги по штрафам" : "штрафов нет") + ", "
                    + (cd[5] == 1 ? "была депортация" : "депортаций нет") + ", " + (cd[6] == 1 ? "экзамен сдан" : "экзамен не сдан"));
                sh.add("case", cs);
            }

            o.add("shift", sh);
        }

        JsonArray slips = new JsonArray();
        for (int i = p.slips.size() - 1; i >= 0 && slips.size() < 5; i--) {
            slips.add(p.slips.get(i));
        }

        o.add("slips", slips);
        return o;
    }

    // ===================== для автотестов =====================

    public static void debugExamPass(ServerPlayer pl) {
        examStart(pl);
        Eldaria.Person p = get(pl.level().getServer()).of(pl.getUUID());
        String[][] bank = examBank();
        while (p.examQ != null && p.examAt >= 0 && p.examAt < p.examQ.length) {
            examAnswer(pl, Integer.parseInt(bank[p.examQ[p.examAt]][4]));
        }
    }

    public static void debugAge(ServerPlayer pl, int total, int residentDaysAgo) {
        MinecraftServer s = pl.level().getServer();
        Eldaria.Person p = get(s).of(pl.getUUID());
        p.total = Math.max(p.total, total);
        if (p.residentUntil >= today(s)) {
            p.residentFrom = today(s) - residentDaysAgo;
        }

        get(s).setDirty();
    }

    /** Правильный ответ по текущему заявлению (для автотеста делопроизводителя). */
    public static boolean debugCaseOk(ServerPlayer pl) {
        Eldaria.Person p = get(pl.level().getServer()).of(pl.getUUID());
        return p.caseData != null && caseOk(p.caseData);
    }

    public static void debugDecideNow(ServerPlayer pl) {
        Eldaria.Person p = get(pl.level().getServer()).of(pl.getUUID());
        p.applyDecide = 0L;
    }

    /** Мировые координаты оставшихся целей смены (куда нести письма, посты стражи). */
    public static List<Vec3> debugTargets(ServerPlayer pl) {
        List<Vec3> out = new ArrayList<>();
        CityLife.Frame f = CityLife.frame();
        Eldaria.Person p = get(pl.level().getServer()).of(pl.getUUID());
        if (f != null) {
            for (int code : p.targets) {
                double[] at = at(code);
                out.add(f.world(at[0], at[1], 0.0));
            }
        }

        return out;
    }

    public static Vec3 debugPlace(int place) {
        CityLife.Frame f = CityLife.frame();
        return f == null ? null : f.world(PLACE_AT[place][0], PLACE_AT[place][1], 0.0);
    }

    public static Vec3 debugClerk() {
        CityLife.Frame f = CityLife.frame();
        return f == null ? null : f.world(CLERK_AT[0], CLERK_AT[1] - 3.0, 0.0);
    }

    public static String debugState(ServerPlayer pl) {
        Eldaria.Person p = get(pl.level().getServer()).of(pl.getUUID());
        return "работа " + p.job + ", смена " + p.shift + " (" + p.done + "/" + p.need + "), стаж " + p.total + ", сегодня " + p.today + ", замечаний " + p.strikes
            + ", ВНЖ до " + p.residentUntil + ", гражданин " + p.citizen + ", одобрено " + p.citizenApproved + ", экзамен " + p.exam + ", заявление " + p.applyKind
            + ", отказ «" + p.refusal + "», заработано " + p.earned + ", листок: " + (p.slips.isEmpty() ? "-" : p.slips.get(p.slips.size() - 1));
    }

    // ===================== хранение =====================

    static Eldaria fromTag(CompoundTag tag) {
        Eldaria e = new Eldaria();
        CompoundTag ppl = tag.getCompoundOrEmpty("people");
        for (String k : ppl.keySet()) {
            CompoundTag c = ppl.getCompoundOrEmpty(k);
            Eldaria.Person p = new Eldaria.Person();
            p.residentFrom = c.getLongOr("resFrom", -1L);
            p.residentUntil = c.getLongOr("resUntil", -1L);
            p.citizen = c.getBooleanOr("citizen", false);
            p.citizenApproved = c.getBooleanOr("approved", false);
            p.citizenSince = c.getLongOr("citSince", -1L);
            p.passport = c.getStringOr("passport", "");
            p.applyKind = c.getIntOr("apply", -1);
            p.applyDecide = c.getLongOr("decide", 0L);
            p.applyOnline = c.getBooleanOr("online", false);
            p.refusal = c.getStringOr("refusal", "");
            p.reapplyDay = c.getLongOr("reapply", -1L);
            p.exam = c.getBooleanOr("exam", false);
            p.examDay = c.getLongOr("examDay", -1L);
            p.job = c.getIntOr("job", -1);
            p.jobSince = c.getLongOr("jobSince", -1L);
            int[] sh = c.getIntArray("shifts").orElse(new int[0]);
            System.arraycopy(sh, 0, p.shifts, 0, Math.min(sh.length, p.shifts.length));
            p.total = c.getIntOr("total", 0);
            p.strikes = c.getIntOr("strikes", 0);
            p.firedJob = c.getIntOr("firedJob", -1);
            p.firedUntil = c.getLongOr("firedUntil", -1L);
            p.day = c.getLongOr("day", -1L);
            p.today = c.getIntOr("today", 0);
            p.earned = c.getLongOr("earned", 0L);
            p.taxes = c.getLongOr("taxes", 0L);
            p.shift = c.getIntOr("shift", -1);
            p.started = c.getLongOr("started", 0L);
            p.deadline = c.getLongOr("deadline", 0L);
            p.need = c.getIntOr("need", 0);
            p.done = c.getIntOr("done", 0);
            p.kills = c.getIntOr("kills", 0);
            p.mistakes = c.getIntOr("mistakes", 0);
            for (int v : c.getIntArray("targets").orElse(new int[0])) {
                p.targets.add(v);
            }

            int[] cd = c.getIntArray("case").orElse(new int[0]);
            p.caseData = cd.length == 8 ? cd : null;
            for (Tag x : c.getListOrEmpty("slips")) {
                x.asString().ifPresent(p.slips::add);
            }

            try {
                e.people.put(UUID.fromString(k), p);
            } catch (IllegalArgumentException ignored) {
            }
        }

        return e;
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        CompoundTag ppl = new CompoundTag();
        for (Entry<UUID, Eldaria.Person> en : this.people.entrySet()) {
            Eldaria.Person p = en.getValue();
            CompoundTag c = new CompoundTag();
            c.putLong("resFrom", p.residentFrom);
            c.putLong("resUntil", p.residentUntil);
            c.putBoolean("citizen", p.citizen);
            c.putBoolean("approved", p.citizenApproved);
            c.putLong("citSince", p.citizenSince);
            c.putString("passport", p.passport);
            c.putInt("apply", p.applyKind);
            c.putLong("decide", p.applyDecide);
            c.putBoolean("online", p.applyOnline);
            c.putString("refusal", p.refusal);
            c.putLong("reapply", p.reapplyDay);
            c.putBoolean("exam", p.exam);
            c.putLong("examDay", p.examDay);
            c.putInt("job", p.job);
            c.putLong("jobSince", p.jobSince);
            c.putIntArray("shifts", p.shifts);
            c.putInt("total", p.total);
            c.putInt("strikes", p.strikes);
            c.putInt("firedJob", p.firedJob);
            c.putLong("firedUntil", p.firedUntil);
            c.putLong("day", p.day);
            c.putInt("today", p.today);
            c.putLong("earned", p.earned);
            c.putLong("taxes", p.taxes);
            c.putInt("shift", p.shift);
            c.putLong("started", p.started);
            c.putLong("deadline", p.deadline);
            c.putInt("need", p.need);
            c.putInt("done", p.done);
            c.putInt("kills", p.kills);
            c.putInt("mistakes", p.mistakes);
            c.putIntArray("targets", p.targets.stream().mapToInt(Integer::intValue).toArray());
            if (p.caseData != null) {
                c.putIntArray("case", p.caseData);
            }

            ListTag sl = new ListTag();
            for (String x : p.slips) {
                sl.add(StringTag.valueOf(x));
            }

            c.put("slips", sl);
            ppl.put(en.getKey().toString(), c);
        }

        tag.put("people", ppl);
        return tag;
    }

    public record Job(String title, String employer, int pay, int quota, int access, long time, String desc) {
    }

    public static class Person {
        public long residentFrom = -1L;
        public long residentUntil = -1L;
        public boolean citizen;
        public boolean citizenApproved;
        public long citizenSince = -1L;
        public String passport = "";
        public int applyKind = -1;
        public long applyDecide;
        public boolean applyOnline;
        public String refusal = "";
        public long reapplyDay = -1L;
        public boolean exam;
        public long examDay = -1L;
        int[] examQ;
        int examAt = -1;
        int examRight;
        public int job = -1;
        public long jobSince = -1L;
        public final int[] shifts = new int[JOBS.length];
        public int total;
        public int strikes;
        public int firedJob = -1;
        public long firedUntil = -1L;
        public long day = -1L;
        public int today;
        public long earned;
        public long taxes;
        public int shift = -1;
        public long started;
        public long deadline;
        public int need;
        public int done;
        public int kills;
        public int mistakes;
        public final List<Integer> targets = new ArrayList<>();
        int[] caseData;
        public final List<String> slips = new ArrayList<>();
    }
}

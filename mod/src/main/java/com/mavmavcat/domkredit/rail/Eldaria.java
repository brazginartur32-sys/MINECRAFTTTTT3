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
 * Работа: 8 профессий, у каждой своё место и свой начальник (почта, вокзал, пекарня, Штадтверке, артель,
 * стройка, стража, канцелярия). Смена: прийти на место → получить задание и вещи → сделать дело в городе.
 * Задание на 5–10 минут, до 2 смен в игровой день. Разряд растёт со стажем (×1,0 → ×1,75), зарплаты растут вместе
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
    public static final int PASSPORT_FEE = 40;
    public static final int CITIZEN_STAGE = 15;
    public static final int CITIZEN_RESIDENT_DAYS = 7;
    public static final int DAILY_SHIFTS = 2;
    public static final int MAX_STRIKES = 3;

    // --- места города (координаты в системе города: a — поперёк, w — вдоль главной улицы) ---
    static final String[] PLACE = new String[]{
        "Вокзал", "Рыночная площадь", "Ратуша", "Церковь", "Набережная", "Западная набережная", "Восточная набережная",
        "Палатка «Овощи и фрукты»", "Палатка «Брецель»", "Палатка «Мясо и рыба»", "Палатка «Мёд и сувениры»", "Фонтан на привокзальной площади"
    };
    static final double[][] PLACE_AT = new double[][]{
        {0.5, 48.5}, {0.5, 158.5}, {0.5, 188.5}, {70.5, 188.5}, {20.5, 262.5}, {-59.5, 262.5}, {60.5, 262.5},
        {9.5, 159.4}, {-14.5, 159.4}, {17.5, 169.4}, {-14.5, 179.4}, {9.5, 70.5}
    };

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
            "Забрать на почте 6 писем и разнести по домам: улица и номер — на конверте и на табличке у двери."),
        new Eldaria.Job("Носильщик", "Вокзал Штайнбург-Центральный", 40, 4, 0, 9000,
            "Взять у багажной стойки на вокзале 4 чемодана: один — в гостиницу, три — по домам. С ними идёшь медленнее."),
        new Eldaria.Job("Развозчик хлеба", "Пекарня «Брецель»", 38, 5, 0, 9000,
            "Забрать в пекарне 5 корзин хлеба и разнести: палатка на рынке, кафе, гостиница, школа и дом. Хлеб не есть!"),
        new Eldaria.Job("Дворник", "Штадтверке Штайнбург", 36, 12, 0, 9000,
            "Получить задание в Штадтверке и собрать 12 мешков мусора на улицах вокруг: навигатор ведёт к ближайшему."),
        new Eldaria.Job("Рыбак", "Рыбная артель «Набережная»", 52, 8, 0, 12000,
            "Взять в артели удочку, наловить на набережной 8 рыб (любую сырую, кроме фугу) и сдать их там же, дяде Хеннингу."),
        new Eldaria.Job("Каменщик", "Штайнбау", 68, 48, 1, 12000,
            "Перенести с Грузового двора на стройку «Штайнбау» 48 кирпичей — три ходки по 16. Нужен ВНЖ или гражданство."),
        new Eldaria.Job("Ночной сторож", "Городская стража", 62, 6, 1, 0,
            "Ночью обойти 6 постов и прогнать 4 хулиганов — они ждут у постов. С 18:00 до рассвета. Нужен ВНЖ или гражданство."),
        new Eldaria.Job("Делопроизводитель ратуши", "Магистрат Штайнбурга", 95, 6, 2, 6000,
            "В канцелярии ратуши разобрать 6 заявлений (визы, ВНЖ, гражданство) по правилам. Ошибка — минус 15 % к оплате. Только для граждан.")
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

    /** Что-то держит его в Штайнбурге: дом, работа, ВНЖ или гражданство. */
    public static boolean tied(ServerPlayer pl) {
        return ownsHouse(pl) || resident(pl.level().getServer(), pl.getUUID()) || jobOf(pl) != null;
    }

    /** Должность по контракту или null. */
    public static String jobOf(ServerPlayer pl) {
        Eldaria.Person p = get(pl.level().getServer()).people.get(pl.getUUID());
        return p == null || p.job < 0 || p.job >= JOBS.length ? null : JOBS[p.job].title;
    }

    /** Название купленного дома или null. */
    public static String houseOf(ServerPlayer pl) {
        for (Map.Entry<Integer, UUID> e : Country.get(pl.level().getServer()).owners.entrySet()) {
            CityPlan.Parcel p = e.getValue().equals(pl.getUUID()) ? CityBuilder.PLAN.byId(e.getKey()) : null;
            if (p != null) {
                return CityPlan.title(p);
            }
        }

        return null;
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
        double[] at = CityLife.post(CityLife.CLERK_SLOT);
        return aw != null && at != null && Math.hypot(aw[0] - at[0], aw[1] - at[1]) <= 16.0;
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
        } else if (com.mavmavcat.domkredit.law.Convict.active(pl)) {
            return "Судимость не погашена (ещё " + com.mavmavcat.domkredit.law.Convict.days(pl) + " дн.).";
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
        } else if (com.mavmavcat.domkredit.law.Convict.active(pl)) {
            return "Судимость не погашена (ещё " + com.mavmavcat.domkredit.law.Convict.days(pl) + " дн.).";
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
                + " у вас. Теперь: въезд без визы и без срока, налог 6 %, работа в ратуше, дома в " + c.city("е") + " на 10 % дешевле.");
        Messenger.post(s, 3, "В ратуше " + c.city("а") + " новый гражданин: " + pl.getGameProfile().name() + " принёс присягу.");
        Travel.record(pl, "гражданство " + c.countryOf + " (паспорт " + p.passport + ")");
        return null;
    }

    /** Паспорт гражданина потерян (сгорел, утонул): новый взамен, старый номер больше не действует. */
    public static String reissue(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (!p.citizen) {
            return "Вы не гражданин " + RailConfig.get().countryOf + ".";
        }

        if (hasCitizenPassport(pl)) {
            return "Паспорт гражданина у вас при себе.";
        }

        String why = Country.pay(pl, PASSPORT_FEE);
        if (why != null) {
            return why;
        }

        String old = p.passport;
        int no = Math.floorMod(pl.getUUID().hashCode() * 17 + (int)now(s), 1000000);
        p.passport = String.format(Locale.ROOT, "ЭЛ %06d", no);
        if (p.passport.equals(old)) {
            p.passport = String.format(Locale.ROOT, "ЭЛ %06d", (no + 1) % 1000000);
        }

        e.setDirty();
        BankService.give(pl, citizenPassport(pl, p));
        tell(pl, "Эльдария.Онлайн", "Паспорт " + old + " аннулирован, вместо него выдан " + p.passport + ". Держите его при себе на границе.");
        return "Новый паспорт у вас.";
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
            {"Деньги " + c.countryOf + "?", "кредо", c.currency, "золото", "1"},
            {"Где проходят границу на поезде?", c.platform1, c.borderStation, c.platform2, "1"},
            {"Где приносят присягу гражданина?", "в Дії", "на вокзале", "в ратуше " + c.city("а"), "2"},
            {"Сколько смен в день можно отработать?", "одну", "две", "сколько угодно", "1"},
            {"Можно ли поставить свой дом в " + c.countryIn.replace("ию", "ии") + "?", "да, где угодно", "только купить в ратуше", "только у реки", "1"},
            {"Налог гражданина с зарплаты?", "6 %", "15 %", "30 %", "0"},
            {"Кто ведёт дела в ратуше?", "Господин Аммерман", "Ральф", "Ханна Вексель", "0"},
            {"Что нужно для ВНЖ?", "только деньги", "работа по контракту и своё жильё", "туристическая виза", "1"},
            {"Где обменять " + c.currency + "ы на кредо?", "только в Кредитограде", "у обменника и в кассе вокзала", "нигде", "1"}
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
            return "Контракт подписывают на месте — в Штайнбурге: на Бирже труда, у начальника или в телефоне, когда вы в городе.";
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
        com.mavmavcat.domkredit.law.Abroad.desk(pl, 60);
        tell(pl, j.employer, "Контракт подписан: «" + j.title + "». Ставка — " + wage(s, job, p.shifts[job]) + " т за смену (" + GRADE[grade(p.shifts[job])] + "), до "
            + DAILY_SHIFTS + " смен в день. Место работы: " + officeName(job) + ". Смену можно начать у начальника или в телефоне («Эльдария»).");
        return null;
    }

    public static String quit(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Eldaria e = get(s);
        Eldaria.Person p = e.of(pl.getUUID());
        if (p.job < 0) {
            return "Вы нигде не работаете.";
        }

        // третье замечание само снимает с работы (p.job = -1), поэтому место запоминаем заранее; не начатая смена — не нарушение
        int job = p.job;
        if (p.shift >= 0 && p.stage > 0) {
            abandon(pl, p, "смена прервана: увольнение");
        }

        p.shift = -1;
        if (p.job < 0) {
            e.setDirty();
            return null;
        }

        tell(pl, JOBS[job].employer, "Вы уволились по собственному желанию. Стаж сохраняется.");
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
        if (p.job == WATCH) {
            if (tod < 12000L || tod > 22000L) {
                return "Ночная стража заступает с 18:00 до 4:00.";
            }
        } else if (tod > 14000L) {
            return "Дневные смены — с 6:00 до 20:00. Ночью работает только стража.";
        }

        if (CityLife.frame() == null || office(p.job) == null) {
            return "Город ещё строится.";
        }

        p.shift = p.job;
        p.stage = 0;
        p.started = now(s);
        p.deadline = now(s) + 9000L;
        p.need = j.quota;
        p.done = 0;
        p.kills = 0;
        p.spawned = 0;
        p.waiting = 0;
        p.mistakes = 0;
        p.targets.clear();
        p.caseData = null;
        e.setDirty();
        if (atOffice(pl, p.job)) {
            begin(pl, p);
        } else {
            tell(pl, j.employer, "Ждём вас на смене: " + officeName(p.job) + ". Навигатор ведёт — идите по зелёным искрам. Задание и вещи получите на месте, время пойдёт оттуда же.");
        }

        return null;
    }

    /** Место работы: клетка у стойки начальника. */
    static double[] office(int job) {
        return CityLife.post(CityLife.BOSS_SLOT + job);
    }

    static boolean atOffice(ServerPlayer pl, int job) {
        double[] me = local(pl);
        double[] at = office(job);
        return me != null && at != null && Math.hypot(me[0] - at[0], me[1] - at[1]) <= 6.5;
    }

    /** «Почта Эльдарии — Вокзальная улица, 5, спросить: Курт Штемпель». */
    static String officeName(int job) {
        CityPlan.Type t = CityLife.office(job);
        CityPlan.Parcel p = t == null ? null : CityBuilder.PLAN.byType(t);
        String boss = CityLife.BOSS[job];
        int k = boss.indexOf(" (");
        return (p == null ? "вокзал, багажная стойка" : CityPlan.title(p) + " (" + CityBuilder.PLAN.address(p) + ")") + ", спросить: " + (k > 0 ? boss.substring(0, k) : boss);
    }

    /** Поговорил с начальником (job) или с Биржей труда (job вне списка). */
    static void met(ServerPlayer pl, int job) {
        Eldaria.Person p = get(pl.level().getServer()).of(pl.getUUID());
        if (p.shift >= 0 && p.shift == job && p.stage == 0) {
            begin(pl, p);
        }

        BankService.sync(pl, false, null);
    }

    /** Пришёл на место: задание, вещи, и только теперь пошло время. */
    private static void begin(ServerPlayer pl, Eldaria.Person p) {
        MinecraftServer s = pl.level().getServer();
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return;
        }

        int job = p.shift;
        Eldaria.Job j = JOBS[job];
        int slots = job == POST || job == PORTER || job == BAKERY ? j.quota : (job == FISHER || job == MASON ? 1 : 0);
        int free = 0;
        for (int i = 0; i < 36; i++) {
            if (pl.getInventory().getItem(i).isEmpty()) {
                free++;
            }
        }

        long t = now(s);
        if (free < slots) {
            if (t - p.nagged > 200L) {
                p.nagged = t;
                tell(pl, j.employer, "Освободите место в инвентаре: для смены нужно " + slots + " свободных ячеек (сейчас " + free + ").");
            }

            return;
        }

        long tod = Math.floorMod(pl.level().getDayTime(), 24000L);
        long until = job == WATCH ? t + Math.max(4000L, 24000L - tod) : t + j.time;
        Random rng = new Random(pl.getUUID().getMostSignificantBits() ^ t);
        long d = today(s);
        if (p.day != d) {
            p.day = d;
            p.today = 0;
        }

        p.stage = 1;
        p.started = t;
        p.deadline = until;
        p.targets.clear();
        p.today++;
        String first = "";
        switch (job) {
            case POST, PORTER, BAKERY -> {
                p.targets.addAll(route(job, j.quota, rng));
                p.need = p.targets.size();
                Item item = job == POST ? Items.PAPER : (job == PORTER ? Items.LEATHER : Items.BREAD);
                for (int code : p.targets) {
                    BankService.give(pl, carried(pl, item, job, code));
                }

                first = job == POST ? "Письма у вас: возьмите конверт в руку — навигатор поведёт к этому дому."
                    : (job == PORTER ? "Чемоданы у вас (с ними вы медленнее): возьмите чемодан в руку — навигатор покажет, куда его." : "Корзины у вас: возьмите корзину в руку — навигатор покажет, кому она.");
            }
            case CLEANER -> {
                int spawned = litter(pl, f, j.quota, rng);
                first = "На улицах вокруг " + spawned + " мешков — подберите их, навигатор ведёт к ближайшему.";
                com.mavmavcat.domkredit.DomKredit.LOGGER.info("Эльдария: мусор {} из {} ({})", spawned, j.quota, litterWhy);
            }
            case FISHER -> {
                if (BankService.count(pl, Items.FISHING_ROD) <= 0) {
                    BankService.give(pl, new ItemStack(Items.FISHING_ROD));
                }

                first = "Удочка у вас. Ловите прямо напротив, на набережной, и несите рыбу сюда.";
            }
            case MASON -> first = "Кирпич — на Грузовом дворе у путей: берите по 16 и несите сюда, на стройку. Свои каменные кирпичи тоже примем.";
            case WATCH -> {
                for (int k : new int[]{0, 11, 1, 2, 3, 4}) {
                    p.targets.add(-(k + 1));
                }

                first = "Посты: вокзал, фонтан, рынок, ратуша, церковь, набережная. У постов бродят хулиганы — прогоните четверых.";
            }
            case CLERK -> {
                newCase(p, rng);
                first = "Заявления — в телефоне («Эльдария»): одобрить или отказать по правилам, не уходя из ратуши.";
            }
            default -> {
            }
        }

        get(s).setDirty();
        BankService.sync(pl, false, null);
        tell(pl, j.employer, "Смена началась. " + first + " Время — до " + clock(until - t + tod) + ".");
    }

    /** Кому нести: адреса рядом друг с другом и по порядку, чтобы не бегать через весь город туда-обратно. */
    private static List<Integer> route(int job, int quota, Random rng) {
        List<Integer> out = new ArrayList<>();
        if (job == BAKERY) {
            out.add(-(7 + 1));
            for (CityPlan.Type t : new CityPlan.Type[]{CityPlan.Type.CAFE, CityPlan.Type.HOTEL, CityPlan.Type.SCHOOL}) {
                CityPlan.Parcel p = CityBuilder.PLAN.byType(t);
                if (p != null) {
                    out.add(p.id());
                }
            }
        } else if (job == PORTER) {
            CityPlan.Parcel p = CityBuilder.PLAN.byType(CityPlan.Type.HOTEL);
            if (p != null) {
                out.add(p.id());
            }
        }

        List<CityPlan.Parcel> homes = homes();
        double[] from = office(job);
        while (out.size() < quota && !homes.isEmpty()) {
            double[] at = from;
            homes.sort((u, v) -> Double.compare(far(u, at), far(v, at)));
            CityPlan.Parcel p = homes.remove(rng.nextInt(Math.min(homes.size(), out.isEmpty() ? 24 : 9)));
            out.add(p.id());
            from = CityLife.door(p, false);
        }

        return out;
    }

    private static double far(CityPlan.Parcel p, double[] at) {
        double[] d = CityLife.door(p, false);
        return Math.abs(d[0] - at[0]) + Math.abs(d[1] - at[1]);
    }

    /** Город перестроили: старые адреса и вещи больше не годятся — смена просто снимается, без замечаний. */
    static void cityRebuilt(MinecraftServer s) {
        Eldaria e = get(s);
        for (Entry<UUID, Eldaria.Person> en : e.people.entrySet()) {
            Eldaria.Person p = en.getValue();
            if (p.shift >= 0) {
                p.shift = -1;
                p.targets.clear();
                p.caseData = null;
                p.today = Math.max(0, p.today - 1);
                ServerPlayer pl = s.getPlayerList().getPlayer(en.getKey());
                if (pl != null) {
                    tell(pl, "Биржа труда", "Штайнбург перестраивается, поэтому смену сняли — без замечаний. Начните новую, когда достроят.");
                }
            }
        }

        e.setDirty();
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

        if (p.stage == 0) {
            // ещё не дошёл до места — передумать можно без последствий
            tell(pl, JOBS[p.shift].employer, "Хорошо, сегодня не ждём.");
            p.shift = -1;
            e.setDirty();
            return null;
        }

        abandon(pl, p, "смена брошена");
        e.setDirty();
        return null;
    }

    /** Работника задержали дома: смену отдают другому, без замечания — он не прогуливал. */
    public static void arrested(ServerPlayer pl) {
        Eldaria e = get(pl.level().getServer());
        Eldaria.Person p = e.people.get(pl.getUUID());
        if (p != null && p.shift >= 0) {
            String employer = JOBS[p.shift].employer;
            removeCarried(pl);
            clearLitter(pl);
            p.shift = -1;
            p.stage = 0;
            p.targets.clear();
            e.setDirty();
            tell(pl, employer, "Нам позвонили: вы под арестом. Смену отдали другому, замечания нет. Держитесь там.");
        }
    }

    /** Дни под арестом не съедают вид на жительство. */
    public static void served(MinecraftServer s, UUID id, long days) {
        Eldaria e = get(s);
        Eldaria.Person p = e.people.get(id);
        if (p != null && days > 0L && p.residentUntil >= 0L && p.residentUntil + days >= today(s)) {
            p.residentUntil += days;
            e.setDirty();
        }
    }

    private static void abandon(ServerPlayer pl, Eldaria.Person p, String why) {
        Eldaria.Job j = JOBS[p.shift];
        removeCarried(pl);
        clearLitter(pl);
        p.shift = -1;
        p.stage = 0;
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
            if (p.kind() == CityPlan.HOUSE && p.w0() > 0) {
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

        CityPlan.Parcel p = CityBuilder.PLAN.byId(code);
        if (p == null) {
            return "дом";
        }

        String title = CityPlan.title(p);
        String street = CityBuilder.PLAN.address(p);
        return title.equals(street) ? street : title + " (" + street + ")";
    }

    static double[] at(int code) {
        if (code < 0) {
            int k = -code - 1;
            return PLACE_AT[Math.max(0, Math.min(PLACE_AT.length - 1, k))];
        }

        CityPlan.Parcel p = CityBuilder.PLAN.byId(code);
        return p != null ? CityLife.door(p, false) : PLACE_AT[1];
    }

    static ItemStack carried(ServerPlayer pl, Item item, int job, int code) {
        String address = code == 0 ? "" : address(code);
        ItemStack st = new ItemStack(item);
        CompoundTag tag = new CompoundTag();
        tag.putString("eldOwner", pl.getUUID().toString());
        tag.putInt("eldJob", job);
        tag.putInt("eldCode", code);
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        String name = switch (job) {
            case POST -> "Письмо: " + address;
            case PORTER -> "Чемодан: " + address;
            case BAKERY -> "Корзина хлеба: " + address;
            case MASON -> "Кирпич для Штайнбау";
            default -> "Мешок мусора";
        };
        st.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GOLD)));
        st.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Работа в " + RailConfig.get().city("е")).withStyle(ChatFormatting.GRAY))));
        return st;
    }

    private static boolean ours(ItemStack st, ServerPlayer pl, int job) {
        if (st.isEmpty() || !st.has(DataComponents.CUSTOM_DATA)) {
            return false;
        }

        CompoundTag t = st.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return t.getIntOr("eldJob", -1) == job && (job == CLEANER || pl.getUUID().toString().equals(t.getStringOr("eldOwner", "")));
    }

    private static int code(ItemStack st) {
        return st.has(DataComponents.CUSTOM_DATA) ? st.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr("eldCode", 0) : 0;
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

    private static int takeCarried(ServerPlayer pl, int job, int max, int code) {
        int n = 0;
        Inventory inv = pl.getInventory();
        for (int i = 0; i < inv.getContainerSize() && n < max; i++) {
            ItemStack st = inv.getItem(i);
            if (ours(st, pl, job) && (code == 0 || code(st) == code)) {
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
            double a = Math.floor(me[0] + (rng.nextDouble() * 2.0 - 1.0) * 48.0) + 0.5;
            double w = Math.floor(me[1] + (rng.nextDouble() * 2.0 - 1.0) * 48.0) + 0.5;
            int ia = (int)Math.floor(a);
            int iw = (int)Math.floor(w);
            if (!CityBuilder.core(ia, iw) || CityBuilder.PLAN.at(ia, iw) != null || CityDecor.street(ia, iw) == 0 || iw < 40) {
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
        ItemStack st = carried(pl, rng.nextBoolean() ? Items.BROWN_DYE : Items.GRAY_DYE, CLEANER, 0);
        ItemEntity it = new ItemEntity(level, bp.getX() + 0.5, bp.getY() + 0.1, bp.getZ() + 0.5, st);
        it.setUnlimitedLifetime();
        it.setDeltaMovement(Vec3.ZERO);
        // мешок «адресный»: подобрать может только этот дворник, и уборка мусора мода (свежая стройка, дороги) его не тронет
        it.setTarget(pl.getUUID());
        level.addFreshEntity(it);
    }

    /** Ночью в освещённом городе монстры почти не появляются — у поста, к которому подходит сторож, ждёт «хулиган». */
    private static boolean prowler(ServerPlayer pl, CityLife.Frame f, double[] at, Random rng) {
        ServerLevel level = pl.level();
        for (int tries = 0; tries < 24; tries++) {
            double a = at[0] + (rng.nextDouble() * 2.0 - 1.0) * 7.0;
            double w = at[1] + (rng.nextDouble() * 2.0 - 1.0) * 7.0;
            if (CityBuilder.PLAN.at((int)Math.floor(a), (int)Math.floor(w)) != null) {
                continue;
            }

            BlockPos bp = ground(level, BlockPos.containing(f.world(a, w, 0.0)));
            if (bp == null || !level.getBlockState(bp.above()).getCollisionShape(level, bp.above()).isEmpty()) {
                continue;
            }

            net.minecraft.world.entity.monster.zombie.Zombie z = net.minecraft.world.entity.EntityType.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            if (z != null) {
                z.snapTo(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5, rng.nextFloat() * 360.0F, 0.0F);
                z.setCustomName(Component.literal("Хулиган"));
                z.addTag("domkredit_prowler");
                level.addFreshEntity(z);
                return true;
            }
        }

        return false;
    }

    private static List<ItemEntity> bags(ServerPlayer pl, double r) {
        return pl.level().getEntitiesOfClass(ItemEntity.class, pl.getBoundingBox().inflate(r, 12.0, r), it -> ours(it.getItem(), pl, CLEANER));
    }

    private static void clearLitter(ServerPlayer pl) {
        for (ItemEntity it : bags(pl, 96.0)) {
            it.discard();
        }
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

        if (!atTownHall(pl)) {
            return "Документы из ратуши не выносят: вернитесь к столу в канцелярию.";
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

            if (p.shift < 0) {
                if (s.getTickCount() % 200 == 103) {
                    // остатки снятой смены (город перестроили, игрок выходил)
                    removeCarried(pl);
                }
            } else if (p.stage == 0) {
                if (t > p.deadline) {
                    tell(pl, JOBS[p.shift].employer, "Вы не пришли — смену отдали другому. Замечания нет, приходите ещё.");
                    p.shift = -1;
                    changed = true;
                } else if (atOffice(pl, p.shift)) {
                    begin(pl, p);
                } else {
                    double[] me = local(pl);
                    if (me != null && CityLife.inCity(pl)) {
                        double[] at = office(p.shift);
                        CityPlan.Type ty = CityLife.office(p.shift);
                        guide(pl, me, at, ty == null ? null : CityBuilder.PLAN.byType(ty), "на смену: " + JOBS[p.shift].employer);
                    }
                }
            } else {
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
            tell(pl, who, "Гражданство одобрено! Придите в ратушу " + RailConfig.get().city("а") + " к господину Аммерману — присяга и паспорт гражданина.");
        }
    }

    private static void timeout(ServerPlayer pl, Eldaria.Person p) {
        Eldaria.Job j = JOBS[p.shift];
        int part = p.need <= 0 ? 0 : (int)Math.floor(wage(pl.level().getServer(), p.shift, p.shifts[p.shift]) * 0.5 * p.done / p.need);
        if (part > 0) {
            com.mavmavcat.domkredit.bank.Wallet.earnTaler(pl, part, "зарплата");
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
                        if (takeCarried(pl, p.shift, 1, code) > 0) {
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
                int got = takeCarried(pl, CLEANER, p.need - p.done, 0);
                if (got > 0) {
                    p.done += got;
                    pl.displayClientMessage(Component.literal("Мусор: " + p.done + " из " + p.need).withStyle(ChatFormatting.GOLD), true);
                    changed = true;
                } else if (now(pl.level().getServer()) % 200L < 10L && bags(pl, 64.0).isEmpty()) {
                    // все мешки поблизости собраны или пропали — появляются новые на ближайших улицах
                    CityLife.Frame f = CityLife.frame();
                    if (f != null) {
                        litter(pl, f, p.need - p.done, new Random(now(pl.level().getServer())));
                    }
                }
            }
            case FISHER -> {
                if (atOffice(pl, FISHER)) {
                    int got = takeItems(pl, Eldaria::rawFish, p.need - p.done);
                    if (got > 0) {
                        p.done += got;
                        tell(pl, JOBS[FISHER].employer, "Дядя Хеннинг принял рыбу: " + p.done + " из " + p.need + ".");
                        changed = true;
                    }
                }
            }
            case MASON -> {
                int load = countCarried(pl, MASON);
                if (atOffice(pl, MASON)) {
                    int got = takeCarried(pl, MASON, p.need - p.done, 0);
                    if (got < p.need - p.done) {
                        got += takeItems(pl, st -> st.is(Items.STONE_BRICKS), p.need - p.done - got);
                    }

                    if (got > 0) {
                        p.done += got;
                        tell(pl, JOBS[MASON].employer, "Прораб принял кирпич: " + p.done + " из " + p.need + "." + (p.done < p.need ? " Следующая партия — на Грузовом дворе." : ""));
                        changed = true;
                    }
                } else if (load == 0) {
                    CityPlan.Parcel yard = brickYard();
                    double[] at = yard == null ? PLACE_AT[0] : CityLife.door(yard, false);
                    if (Math.hypot(me[0] - at[0], me[1] - at[1]) <= 4.5) {
                        ItemStack st = carried(pl, Items.STONE_BRICKS, MASON, 0);
                        st.setCount(Math.min(16, p.need - p.done));
                        BankService.give(pl, st);
                        tell(pl, "Грузовой двор", "Партия кирпича ваша (" + st.getCount() + " шт.) — несите на стройку «Штайнбау».");
                        changed = true;
                    }
                }
            }
            case WATCH -> {
                for (int i = 0; i < p.targets.size(); i++) {
                    double[] at = at(p.targets.get(i));
                    double away = Math.hypot(me[0] - at[0], me[1] - at[1]);
                    CityLife.Frame f = CityLife.frame();
                    if (away <= 26.0 && f != null && p.spawned < 4 && (p.waiting & 1 << -p.targets.get(i)) == 0) {
                        p.waiting |= 1 << -p.targets.get(i);
                        p.spawned += prowler(pl, f, at, new Random(now(pl.level().getServer()))) ? 1 : 0;
                    }

                    if (away <= 5.0) {
                        String name = address(p.targets.get(i));
                        p.targets.remove(i);
                        p.done++;
                        tell(pl, JOBS[WATCH].employer, "Пост «" + name + "» обойдён (" + p.done + " из " + p.need + "), хулиганов прогнано " + p.kills + " из 4.");
                        changed = true;
                        break;
                    }
                }

                if (p.targets.isEmpty() && p.kills < 4 && now(pl.level().getServer()) % 200L < 10L) {
                    // посты обойдены, а хулиганов не хватило (разбежались, сгорели) — ещё один рядом
                    CityLife.Frame f = CityLife.frame();
                    if (f != null && pl.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, pl.getBoundingBox().inflate(24.0)).isEmpty()) {
                        prowler(pl, f, me, new Random(now(pl.level().getServer())));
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
     * Навигатор: что у вас в руке, туда и ведём. Письмо, чемодан или корзина — к дому с адреса, рыба — в артель,
     * кирпичи — на стройку; сторожа — к ближайшему посту, дворника — к ближайшему мешку.
     */
    private static void navigate(ServerPlayer pl, Eldaria.Person p, double[] me) {
        ItemStack hand = pl.getMainHandItem();
        switch (p.shift) {
            case POST, PORTER, BAKERY -> {
                int code = ours(hand, pl, p.shift) ? code(hand) : 0;
                if (code != 0 && p.targets.contains(code)) {
                    guide(pl, me, at(code), code > 0 ? CityBuilder.PLAN.byId(code) : null, address(code));
                } else if (!p.targets.isEmpty()) {
                    int next = p.targets.get(0);
                    guide(pl, me, at(next), next > 0 ? CityBuilder.PLAN.byId(next) : null, address(next));
                }
            }
            case CLEANER -> {
                ItemEntity best = null;
                for (ItemEntity it : bags(pl, 64.0)) {
                    if (best == null || it.distanceToSqr(pl) < best.distanceToSqr(pl)) {
                        best = it;
                    }
                }

                CityLife.Frame f = CityLife.frame();
                if (best != null && f != null) {
                    guide(pl, me, f.local(best.getX(), best.getZ()), null, "мешок мусора (" + p.done + " из " + p.need + ")");
                }
            }
            case FISHER -> {
                int fish = 0;
                Inventory inv = pl.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    fish += rawFish(inv.getItem(i)) ? inv.getItem(i).getCount() : 0;
                }

                if (rawFish(hand) || fish >= p.need - p.done) {
                    guide(pl, me, office(FISHER), CityBuilder.PLAN.byType(CityPlan.Type.ARTEL), "сдать рыбу дяде Хеннингу");
                } else if (Math.hypot(me[0] - PLACE_AT[4][0], me[1] - PLACE_AT[4][1]) > 12.0) {
                    guide(pl, me, PLACE_AT[4], null, "набережная — ловите рыбу (" + (p.done + fish) + " из " + p.need + ")");
                }
            }
            case MASON -> {
                if (countCarried(pl, MASON) > 0 || hand.is(Items.STONE_BRICKS)) {
                    guide(pl, me, office(MASON), CityBuilder.PLAN.byType(CityPlan.Type.BUILDERS), "стройка «Штайнбау»");
                } else {
                    CityPlan.Parcel yard = brickYard();
                    guide(pl, me, yard == null ? PLACE_AT[0] : CityLife.door(yard, false), yard, "Грузовой двор — за кирпичом");
                }
            }
            case WATCH -> {
                double best = Double.MAX_VALUE;
                int code = 0;
                for (int c : p.targets) {
                    double[] at = at(c);
                    double d = Math.hypot(me[0] - at[0], me[1] - at[1]);
                    if (d < best) {
                        best = d;
                        code = c;
                    }
                }

                if (code != 0) {
                    guide(pl, me, at(code), null, "пост «" + address(code) + "»");
                }
            }
            case CLERK -> {
                if (!atTownHall(pl)) {
                    guide(pl, me, office(CLERK), CityBuilder.PLAN.byType(CityPlan.Type.TOWNHALL), "канцелярия ратуши");
                }
            }
            default -> {
            }
        }
    }

    /** Грузовой двор с кирпичом — западный, у путей. */
    private static CityPlan.Parcel brickYard() {
        return CityBuilder.PLAN.byType(CityPlan.Type.GOODS);
    }

    /**
     * Ведёт по улицам, а не напрямик сквозь дома: над хотбаром — цель, сколько идти и куда повернуть,
     * впереди — дорожка из искр, у самой цели — столб света.
     */
    private static void guide(ServerPlayer pl, double[] me, double[] goal, CityPlan.Parcel p, String what) {
        CityLife.Frame f = CityLife.frame();
        if (f == null || goal == null) {
            return;
        }

        CityWays ways = CityWays.get();
        CityWays.Path path;
        if (Math.hypot(goal[0] - me[0], goal[1] - me[1]) < 14.0) {
            path = new CityWays.Path(List.of(me, goal));
        } else {
            CityPlan.Parcel here = CityBuilder.PLAN.at((int)Math.floor(me[0]), (int)Math.floor(me[1]));
            double[] front = p != null ? p.aw(p.width() / 2, -1) : goal;
            List<double[]> pts = new ArrayList<>();
            pts.add(me);
            double[] out = me;
            if (here != null && here != p) {
                out = here.aw(here.width() / 2, -1);
                pts.add(out);
            }

            CityWays.Path streets = ways.route(out, here != null ? ways.anchor(here) : ways.nearest(me[0], me[1]), front, p != null ? ways.anchor(p) : ways.nearest(goal[0], goal[1]));
            for (int i = 1; i < streets.a.length; i++) {
                pts.add(new double[]{streets.a[i], streets.w[i]});
            }

            pts.add(goal);
            path = new CityWays.Path(pts);
        }

        double dist = path.length();
        double[] ahead = path.at(Math.min(7.0, dist));
        Vec3 look = f.world(ahead[0], ahead[1], 0.0);
        double want = Math.toDegrees(Math.atan2(-(look.x - pl.getX()), look.z - pl.getZ()));
        double rel = net.minecraft.util.Mth.wrapDegrees(want - pl.getYRot());
        String[] arrows = new String[]{"⬆ прямо", "⬈ правее", "➡ направо", "⬊ назад и направо", "⬇ назад", "⬋ назад и налево", "⬅ налево", "⬉ левее"};
        String arrow = dist < 3.5 ? "✔ вы на месте" : arrows[Math.floorMod((int)Math.round(rel / 45.0), 8)];
        pl.displayClientMessage(Component.literal("➜ " + what + " · " + Math.round(dist) + " бл · " + arrow).withStyle(ChatFormatting.GOLD), true);
        ServerLevel level = pl.level();
        Vec3 target = f.world(goal[0], goal[1], 0.0);
        if (Math.hypot(target.x - pl.getX(), target.z - pl.getZ()) < 48.0) {
            for (int y = 0; y < 8; y++) {
                level.sendParticles(pl, net.minecraft.core.particles.ParticleTypes.END_ROD, true, false, target.x, target.y + 0.5 + y * 0.9, target.z, 1, 0.05, 0.1, 0.05, 0.0);
            }
        }

        for (double q = 2.0; q <= 18.0 && q < dist; q += 2.0) {
            double[] c = path.at(q);
            Vec3 v = f.world(c[0], c[1], 0.0);
            level.sendParticles(pl, net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, true, false, v.x, v.y + 0.35, v.z, 1, 0.05, 0.05, 0.05, 0.0);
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
            pl.displayClientMessage(Component.literal("Стража: хулиганов прогнано " + p.kills + " из 4").withStyle(ChatFormatting.GOLD), true);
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
        int war = (int)Math.round(base * (com.mavmavcat.domkredit.war.WarEconomy.wage(s, true) - 1.0));
        int gross = base + bonus + war - penalty;
        double rate = taxRate(pl);
        int tax = (int)Math.round(gross * rate);
        int net = gross - tax;
        removeCarried(pl);
        com.mavmavcat.domkredit.bank.Wallet.earnTaler(pl, net, "зарплата");
        p.shifts[job]++;
        p.total++;
        p.earned += net;
        p.taxes += tax;
        p.shift = -1;
        p.stage = 0;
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

        if (war > 0) {
            slip.append(", военная надбавка +").append(war);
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
        o.addProperty("passportLost", p.citizen && !hasCitizenPassport(pl));
        o.addProperty("passportFee", PASSPORT_FEE);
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
            jo.addProperty("place", officeName(i));
            jo.addProperty("fired", p.firedJob == i && p.firedUntil >= d ? p.firedUntil + 1L : -1L);
            jobs.add(jo);
        }

        o.add("jobs", jobs);
        if (p.shift >= 0) {
            JsonObject sh = new JsonObject();
            sh.addProperty("job", p.shift);
            sh.addProperty("stage", p.stage);
            sh.addProperty("place", officeName(p.shift));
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
        double[] at = CityLife.post(CityLife.CLERK_SLOT);
        return f == null || at == null ? null : f.world(at[0], at[1] - 4.0, 0.0);
    }

    /** Точка в двух шагах от начальника (туда приходит игрок). */
    public static Vec3 debugOffice(int job) {
        CityLife.Frame f = CityLife.frame();
        double[] at = office(job);
        return f == null || at == null ? null : f.world(at[0] + at[2] * 3.0, at[1] + at[3] * 3.0, 0.0);
    }

    public static Vec3 debugBrickYard() {
        CityLife.Frame f = CityLife.frame();
        CityPlan.Parcel y = brickYard();
        double[] at = y == null ? null : CityLife.door(y, false);
        return f == null || at == null ? null : f.world(at[0], at[1], 0.0);
    }

    public static String debugState(ServerPlayer pl) {
        Eldaria.Person p = get(pl.level().getServer()).of(pl.getUUID());
        return "работа " + p.job + ", смена " + p.shift + " этап " + p.stage + " (" + p.done + "/" + p.need + "), стаж " + p.total + ", сегодня " + p.today + ", замечаний " + p.strikes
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
            p.stage = c.getIntOr("stage", 1);
            p.spawned = c.getIntOr("spawned", 0);
            p.waiting = c.getIntOr("waiting", 0);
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
            c.putInt("stage", p.stage);
            c.putInt("spawned", p.spawned);
            c.putInt("waiting", p.waiting);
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
        /** 0 — идёт на место работы, 1 — смена началась. */
        public int stage;
        int spawned;
        int waiting;
        long nagged;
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

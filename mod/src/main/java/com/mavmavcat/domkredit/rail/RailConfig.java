package com.mavmavcat.domkredit.rail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mavmavcat.domkredit.DomKredit;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

public final class RailConfig {
    public static final int VERSION = 6;
    public int version = 6;
    public boolean enabled = true;
    public double angle = -1.0;
    public boolean fixedStart = false;
    public int startX = 0;
    public int startZ = 0;
    public String country = "Эльдария";
    public String countryAdj = "эльдарский";
    public String countryIn = "Эльдарию";
    public String homeStation = "Кредитоград-Пассажирский";
    public String foreignCity = "Штайнбург";
    public String foreignStation = "Штайнбург-Центральный";
    public String platform1 = "23 км";
    public String platform2 = "47 км";
    public String borderStation = "Пограничная";
    public String currency = "талер";
    public String currencyShort = "т";
    public String messenger = "Голубятня";
    public String[] messengerChannels = new String[]{"Вестник Кредитограда", "Шёпот перрона", "ВСЁ ПРОПАЛО", "Вести Эльдарии", "Граница онлайн", "КриптоКуб", "Политика без галстука", "Монитор неба"};
    public String[] messengerAbout = new String[]{
        "Официально: с задержкой, но правда",
        "Инсайды: раньше всех, но не всегда точно",
        "Громко, слухи и фейки",
        "Новости с той стороны",
        "Проверки, задержки и отмены электричек, правила таможни",
        "Новости монет биржи",
        "Кто с кем поссорился, кто кого простил",
        "Тревоги: что летит, куда и через сколько секунд"
    };
    public String countryOf = "Эльдарии";

    /** Город соседей в падеже: «а» — Штайнбурга, «у» — Штайнбургу, «ом» — Штайнбургом, «е» — в Штайнбурге. */
    public String city(String tail) {
        String n = this.foreignCity;
        return n.isEmpty() || "аеёиоуыэюяьй".indexOf(Character.toLowerCase(n.charAt(n.length() - 1))) >= 0 ? n : n + tail;
    }

    /** С кем: «с Эльдарией». */
    public String countryWith() {
        String n = this.country;
        return n.endsWith("я") ? n.substring(0, n.length() - 1) + "ей" : n.endsWith("а") ? n.substring(0, n.length() - 1) + "ой" : this.countryOf;
    }
    public int length = 6000;
    public int river = 700;
    public int riverWidth = 110;
    public int stop1 = 1500;
    public int forestFrom = 1650;
    public int forestTo = 2750;
    public int stop2 = 2500;
    public int border = 3500;
    public int gorge = 4600;
    public int gorgeWidth = 150;
    public int tunnelFrom = 5050;
    public int tunnelTo = 5650;
    public int corridor = 56;
    public int cars = 4;
    public double vmax = 31.0;
    public double vmaxForeign = 50.0;
    public double accel = 1.7;
    public double decel = 1.5;
    public double dwell = 15.0;
    public double terminalDwell = 40.0;
    public double borderMin = 30.0;
    public int intervalGameMinutes = 180;
    public double expressChance = 0.3;
    public double delayChance = 0.12;
    public int delayMin = 20;
    public int delayMax = 90;
    public double cancelChance = 0.03;
    public double rate = 3.0;
    public double exchangeSpread = 0.04;
    public double cardCommission = 0.05;
    public int ticketPlatform = 5;
    public int ticketInternational = 20;
    public double roundTripDiscount = 0.2;
    public int monthlyPass = 160;
    public int passDays = 30;
    public double inspectorChance = 0.35;
    /** Во сколько раз жизнь в Штайнбурге дешевле, чем дома: цены в кредо умножаются на это и делятся на курс. */
    public double foreignPrice = 0.85;
    /** Европейские цены на еду и мелочи в самом городе: во сколько раз больше базовой цены в талерах. */
    public double cityPrices = 2.0;
    public int fareFineGold = 2;
    public double vendorChance = 0.4;
    public int cityResidents = 36;
    public String[] cityNames = new String[]{
        "Грета Фельдгоф",
        "Маттиас Остерлинг",
        "Ильза Брункнер",
        "Корнелиус Вайсброд",
        "Аннелиза Тальгрен",
        "Бруно Кессельринг",
        "Хельга Зоммерфельд",
        "Оскар Линденау",
        "Марта Гроссвальд",
        "Леопольд Ахенбах",
        "Клара Штайнер",
        "Фридрих Мельцер",
        "Лотта Хайнберг",
        "Эмиль Фалькенрот",
        "Розалинда Кройц",
        "Вильгельм Тобер"
    };
    public String[] cityStaff = new String[]{
        "Ханна Вексель (обмен валют)",
        "Тилль Апфельбаум (овощи)",
        "Берта Брецель (пекарня)",
        "Отто Шинкель (мясо и рыба)",
        "Ида Хониг (мёд и сувениры)",
        "Господин Аммерман (ратуша)",
        "Ральф (такси)"
    };
    public double marketPriceFactor = 1.0;
    public int housePrice = 600;
    public int riverHousePrice = 1500;
    public int jobPay = 14;
    public int taxiFare = 6;
    public int passportFee = 40;
    public int passportHours = 4;
    public int passportDays = 120;
    public int passportRenewDays = 10;
    public int visaFreeDays = 10;
    public int visaFreeWindow = 20;
    public int touristVisaFee = 30;
    public int touristVisaDays = 20;
    public int workVisaFee = 90;
    public int workVisaDays = 40;
    public int visaHours = 3;
    public double touristVisaApproval = 0.9;
    public double workVisaApproval = 0.75;
    public int visaReapplyDays = 2;
    public int visaMinWealth = 100;
    public int warnDays = 2;
    public String[] vacancies = new String[]{
        "Почтальон — Почта Эльдарии", "Носильщик — вокзал Штайнбург-Центральный", "Развозчик хлеба — пекарня «Брецель»", "Дворник — Штадтверке Штайнбург", "Рыбак — артель «Набережная»"
    };
    public int inviteHours = 2;
    public double inviteChance = 0.8;
    public int inviteDays = 7;
    public int overstayFineGold = 2;
    public int overstayDeportDays = 3;
    public int deportBanDays = 7;
    public List<String> customsBanned = List.of(
        "minecraft:tnt", "minecraft:tnt_minecart", "minecraft:lava_bucket", "minecraft:fire_charge", "minecraft:end_crystal", "minecraft:wither_skeleton_skull"
    );
    public int customsFineGold = 3;
    public int customsDeportAfter = 3;
    public int limitOre = 192;
    public int limitGems = 32;
    public int limitCash = 300;
    public double dutyRate = 0.15;
    public double inspectChance = 0.4;
    public double illegalWorkCheck = 0.35;
    public int illegalWorkFineGold = 4;
    public int eventEveryDays = 3;
    public double officialDelayHours = 3.0;
    public double insiderAccuracy = 0.7;
    public double insiderFakeChance = 0.25;
    public double panicGuessChance = 0.2;
    public double talksSuccess = 0.6;
    public int regimeDelayDays = 2;
    public int leaveDays = 3;
    public List<String> sensitiveCoins = List.of("EMR", "VIL");
    public double sensitiveCoinFactor = 1.0;
    private static RailConfig instance;

    public static RailConfig get() {
        if (instance == null) {
            instance = load();
        }

        return instance;
    }

    public static void reload() {
        instance = load();
    }

    public long intervalTicks() {
        return Math.max(600L, this.intervalGameMinutes * 1000L / 60L);
    }

    private static RailConfig load() {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        Path file = FabricLoader.getInstance().getConfigDir().resolve("domkredit-rail.json");
        RailConfig c = null;

        try {
            if (Files.exists(file)) {
                c = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8), RailConfig.class);
            }
        } catch (IOException | RuntimeException e) {
            DomKredit.LOGGER.warn("Электричка: не удалось прочитать {}, беру значения по умолчанию", file, e);
        }

        if (c == null || c.version < 6) {
            c = new RailConfig();
        }

        // настройки сохранены до 1.27 — дописываем новые каналы
        RailConfig fresh = new RailConfig();
        if (c.messengerChannels.length < fresh.messengerChannels.length) {
            String[] names = fresh.messengerChannels.clone();
            System.arraycopy(c.messengerChannels, 0, names, 0, c.messengerChannels.length);
            c.messengerChannels = names;
        }

        if (c.messengerAbout.length < fresh.messengerAbout.length) {
            String[] about = fresh.messengerAbout.clone();
            System.arraycopy(c.messengerAbout, 0, about, 0, c.messengerAbout.length);
            c.messengerAbout = about;
        }

        try {
            Files.writeString(file, gson.toJson(c), StandardCharsets.UTF_8);
        } catch (IOException e) {
            DomKredit.LOGGER.warn("Электричка: не удалось записать {}", file, e);
        }

        return c;
    }
}

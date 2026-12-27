package com.mavmavcat.domkredit.market;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public enum Coin {
    BALM("BALM", "БанкоАЛМ", "Главная монета Изумрудного банка. Обеспечена алмазами в хранилище.", 192.0, 0.07, 0.7, 2.5, 0.0, -14235942),
    BLOCK("BLOCK", "БлокКоин", "Первая крипта мира кубов. Дорогая, за ней идёт весь рынок.", 900.0, 0.08, 1.0, 3.0, 0.0, -552166),
    DIA("DIAS", "ДиаСтейбл", "Стейблкоин: 1 DIAS ≈ 1 алмаз. Для тех, кто не любит риск.", 48.0, 0.004, 0.0, 1.05, 0.0, -11677471),
    EMR("EMR", "Изумрудка", "Монета торговцев-жителей. Растёт вместе с торговлей.", 24.0, 0.15, 0.9, 3.0, 0.0, -12345273),
    ENDER("ENDR", "ЭндерПерл", "Телепортирует ваш депозит. Иногда — вверх.", 120.0, 0.17, 1.0, 3.5, 0.0, -8497214),
    NETHER("NTHR", "НезерГолд", "Добыто в аду. Горячая и нервная.", 54.0, 0.18, 1.1, 3.5, 1.0E-4, -1754827),
    WITHER("WTHR", "ВизерТокен", "Высокий риск: три головы — три обвала.", 360.0, 0.22, 1.2, 4.0, 2.0E-4, -10395295),
    REDSTONE("RED", "Редстоун Сеть", "Смарт-контракты на поршнях и повторителях.", 15.0, 0.15, 1.0, 3.0, 0.0, -3790808),
    VILLAGER("VIL", "ВилладжерТокен", "Хм-м-м. Хм. Монета народа.", 7.2, 0.16, 0.9, 3.0, 0.0, -7508381),
    SLIME("SLM", "СлаймКоин", "Прыгает туда-сюда. Липнет к кошельку.", 3.0, 0.25, 1.3, 5.0, 3.0E-4, -8604862),
    AXOLOTL("AXL", "АксолотльКоин", "Милый мем-коин. Все его любят, никто не понимает.", 1.8, 0.28, 1.3, 5.0, 3.0E-4, -749647),
    CREEPER("CRPR", "КриперКоин", "Мем-коин. Может взлететь на луну или взорваться. Сссс…", 0.48, 0.35, 1.5, 6.0, 4.0E-4, -10044566),
    PIG("PIGGY", "ПиггиКоин", "Самый дешёвый мем. Хрю.", 0.03, 0.4, 1.6, 7.0, 5.0E-4, -1023342);

    public final String ticker;
    public final String title;
    public final String description;
    public final double basePrice;
    public final double hourVol;
    public final double beta;
    public final double range;
    public final double jumpChance;
    public final int color;
    public static final int ORES = 7;
    /** Кредо на биржевом счёте: пополняется с карты и выводится на карту. */
    public static final int KREDO = 6;
    public static final int NETHERITE = 5;
    public static final double[] ORE_VALUE = new double[]{5.0, 16.0, 48.0, 96.0, 1.0, 1440.0, 1.0};
    public static final String[] ORE_SHORT = new String[]{"железо", "золото", "алмазы", "изумр.", "медь", "незерит", "кредо"};
    public static final String[] ORE_NAMES = new String[]{"жел. слитков", "зол. слитков", "алмазов", "изумрудов", "мед. слитков", "незерит. слитков", "кредо"};
    public static final int[] ORE_ORDER = new int[]{6, 4, 0, 1, 2, 3, 5};
    static final double[] OLD_ORE_VALUE = new double[]{4.0, 10.0, 80.0, 100.0, 1.0};
    static final double[] V2_ORE_VALUE = new double[]{4.0, 12.0, 48.0, 24.0, 1.0, 960.0};

    Coin(String ticker, String title, String description, double basePrice, double hourVol, double beta, double range, double jumpChance, int color) {
        this.ticker = ticker;
        this.title = title;
        this.description = description;
        this.basePrice = basePrice;
        this.hourVol = hourVol;
        this.beta = beta;
        this.range = range;
        this.jumpChance = jumpChance;
        this.color = color;
    }

    public boolean stable() {
        return this == DIA;
    }

    public static Coin byIndex(int i) {
        Coin[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, i))];
    }

    public static Coin byTicker(String t) {
        for (Coin c : values()) {
            if (c.ticker.equals(t)) {
                return c;
            }
        }

        return null;
    }

    public static Item oreItem(int ore) {
        return switch (ore) {
            case 0 -> Items.IRON_INGOT;
            case 1 -> Items.GOLD_INGOT;
            case 2 -> Items.DIAMOND;
            case 3 -> Items.EMERALD;
            case 4 -> Items.COPPER_INGOT;
            case 6 -> com.mavmavcat.domkredit.ModItems.KREDO;
            default -> Items.NETHERITE_INGOT;
        };
    }
}

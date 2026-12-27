package com.mavmavcat.domkredit.house;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public enum HouseType {
    CABIN(
        "cabin", "Хижина охотника", HouseType.Tier.SIMPLE, 0, 32, "Уютная еловая хижина с крыльцом. Одна комната, камин не нужен — есть фонарь.", Houses::cabin
    ),
    VILLAGE(
        "village", "Деревенский дом", HouseType.Tier.SIMPLE, 1, 24, "Каменный цоколь, дубовые стены, ставни, палисадник с цветами и чердак.", Houses::village
    ),
    BRICK(
        "brick", "Кирпичный дом", HouseType.Tier.NORMAL, 2, 12, "Три комнаты: гостиная с камином, кухня и спальня. Крыша из сланцевой черепицы.", Houses::brick
    ),
    COTTAGE(
        "cottage",
        "Коттедж «Уют»",
        HouseType.Tier.NORMAL,
        2,
        20,
        "Два этажа, балкон над крыльцом, камин, детская и спальня под крышей. Сад с калиткой.",
        Houses::cottage
    ),
    MANSION(
        "mansion",
        "Особняк «Белый»",
        HouseType.Tier.LUXURY,
        3,
        90,
        "Портик с колоннами, парадная лестница, люстры, библиотека со столом зачарований, 8 комнат.",
        Houses::mansion
    ),
    VILLA(
        "villa",
        "Вилла «Изумруд»",
        HouseType.Tier.LUXURY,
        3,
        128,
        "Модерн: панорамные окна, бассейн с подсветкой, терраса, ванна у окна и солнечные панели.",
        Houses::villa
    ),
    JAPANESE(
        "japanese",
        "Японский дом «Сакура»",
        HouseType.Tier.NORMAL,
        2,
        18,
        "Приподнятый пол и веранда, стены-сёдзи, футоны, низкий столик. В саду — пруд с кувшинками и сакура.",
        MoreHouses::japanese
    ),
    CHALET(
        "chalet",
        "Шале «Альпы»",
        HouseType.Tier.LUXURY,
        3,
        60,
        "Каменный низ и еловый верх, стеклянный фронтон на всю высоту, камин, лофт-спальня, сауна и джакузи.",
        MoreHouses::chalet
    ),
    GAZEBO_FIRE(
        "gazebo_fire",
        "Навес у костра",
        HouseType.Tier.GAZEBO,
        0,
        16,
        "Открытый навес на четырёх столбах, лавки вокруг костра. Над огнём — отверстие в крыше для дыма.",
        Gazebos::firePit
    ),
    GAZEBO_GARDEN(
        "gazebo_garden",
        "Садовая беседка",
        HouseType.Tier.GAZEBO,
        1,
        10,
        "Беседка с перилами и шатровой крышей. Костровище в центре, дым уходит в окно на макушке.",
        Gazebos::garden
    ),
    GAZEBO_PAVILION(
        "gazebo_pavilion",
        "Павильон с камином",
        HouseType.Tier.GAZEBO,
        2,
        8,
        "Каменная стена с настоящим камином и трубой выше конька, диван, кресла, люстры.",
        Gazebos::pavilion
    ),
    GAZEBO_EDEN(
        "gazebo_eden",
        "Беседка «Эдем»",
        HouseType.Tier.GAZEBO,
        3,
        24,
        "Стеклянный павильон с дверями, камин с трубой, лаунж, обеденный стол, бар и цветущий сад.",
        Gazebos::eden
    );

    public static final String[] CURRENCY_NAMES = new String[]{"жел. слитков", "зол. слитков", "алмазов", "изумрудов", "мед. слитков", com.mavmavcat.domkredit.bank.Wallet.SIGN};
    public final String id;
    public final String title;
    public final HouseType.Tier tier;
    public final int currency;
    public final int basePrice;
    public final String description;
    private final Function<Boolean, Blueprint> factory;
    private final Map<Boolean, Blueprint> cache = new HashMap<>();

    HouseType(String id, String title, HouseType.Tier tier, int currency, int basePrice, String description, Function<Boolean, Blueprint> factory) {
        this.id = id;
        this.title = title;
        this.tier = tier;
        // цена задана в руде, а продаём за кредо
        this.currency = com.mavmavcat.domkredit.bank.Wallet.CUR;
        this.basePrice = basePrice * com.mavmavcat.domkredit.bank.BankService.COPPER_VALUE[currency];
        this.description = description;
        this.factory = factory;
    }

    public static Item currencyItem(int currency) {
        return switch (currency) {
            case 0 -> Items.IRON_INGOT;
            case 1 -> Items.GOLD_INGOT;
            case 2 -> Items.DIAMOND;
            default -> Items.EMERALD;
            case 4 -> Items.COPPER_INGOT;
            case 5 -> com.mavmavcat.domkredit.ModItems.KREDO;
        };
    }

    public Item currencyItem() {
        return currencyItem(this.currency);
    }

    public boolean isGazebo() {
        return this.tier == HouseType.Tier.GAZEBO;
    }

    public boolean hasFurnitureOption() {
        return !this.isGazebo();
    }

    public int price(boolean furnished) {
        return furnished && this.hasFurnitureOption() ? (int)Math.ceil(this.basePrice * 1.25) : this.basePrice;
    }

    public boolean effectiveFurnished(boolean furnished) {
        return furnished || this.isGazebo();
    }

    public synchronized Blueprint blueprint(boolean furnished) {
        boolean f = this.effectiveFurnished(furnished);
        Blueprint b = this.cache.get(f);
        if (b == null) {
            b = this.factory.apply(f);
            if (!this.isGazebo()) {
                HouseSockets.add(f ? b : this.blueprint(true), b);
            }

            this.cache.put(f, b);
        }

        return b;
    }

    public static HouseType byId(String id) {
        for (HouseType t : values()) {
            if (t.id.equals(id)) {
                return t;
            }
        }

        return CABIN;
    }

    public static HouseType byIndex(int i) {
        HouseType[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, i))];
    }

    public enum Tier {
        SIMPLE("Простые дома", -7617718),
        NORMAL("Обычные дома", -12409355),
        LUXURY("Особняки", -16121),
        GAZEBO("Беседки", -5552196);

        public final String title;
        public final int color;

        Tier(String title, int color) {
            this.title = title;
            this.color = color;
        }
    }
}

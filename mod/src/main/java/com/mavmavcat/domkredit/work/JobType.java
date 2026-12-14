package com.mavmavcat.domkredit.work;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public enum JobType {
    LUMBERJACK(
        "lumberjack",
        "Лесоруб",
        "Лесопилка «Дубок»",
        1,
        JobType.Kind.QUICK,
        "Нарубите брёвен любого дерева и сдайте через телефон.",
        "бревна",
        32,
        0,
        List.of(pay(Items.COAL, 12), pay(Items.COPPER_INGOT, 10), pay(Items.IRON_INGOT, 3)),
        List.of(),
        s -> s.is(ItemTags.LOGS),
        Items.OAK_LOG
    ),
    FISHER(
        "fisher",
        "Рыбак",
        "Рыбный рынок «Карась»",
        1,
        JobType.Kind.QUICK,
        "Наловите рыбы удочкой: треска, лосось, тропическая рыба или иглобрюх.",
        "рыбы",
        12,
        0,
        List.of(pay(Items.COPPER_INGOT, 16), pay(Items.IRON_INGOT, 3), pay(Items.GOLD_INGOT, 1)),
        List.of(),
        JobType::isFish,
        Items.COD
    ),
    MASON(
        "mason",
        "Каменщик",
        "Стройтрест «Кирпич»",
        2,
        JobType.Kind.QUICK,
        "Нужен камень для стройки: булыжник, камень, глубинный сланец или чернокамень.",
        "камни",
        64,
        0,
        List.of(pay(Items.COPPER_INGOT, 12), pay(Items.IRON_INGOT, 4), pay(Items.GOLD_INGOT, 1)),
        List.of(),
        JobType::isStone,
        Items.COBBLESTONE
    ),
    FARMER(
        "farmer",
        "Фермер",
        "Агрохолдинг «Колосок»",
        3,
        JobType.Kind.CONTRACT,
        "Контракт на 3 смены. За смену сдайте урожай: пшеницу, морковь, картофель, свёклу, тыквы, арбузы или тростник.",
        "урожай",
        64,
        3,
        List.of(pay(Items.COPPER_INGOT, 20), pay(Items.GOLD_INGOT, 6), pay(Items.DIAMOND, 1)),
        List.of(pay(Items.EMERALD, 1)),
        JobType::isCrop,
        Items.WHEAT
    ),
    GUARD(
        "guard",
        "Охранник посёлка",
        "ЧОП «Щит»",
        4,
        JobType.Kind.CONTRACT,
        "Контракт на 3 смены. За смену уничтожьте монстров: зомби, скелетов, пауков, криперов — любых враждебных.",
        "монстров",
        25,
        3,
        List.of(pay(Items.COPPER_INGOT, 24), pay(Items.GOLD_INGOT, 5), pay(Items.DIAMOND, 3)),
        List.of(pay(Items.EMERALD, 1)),
        s -> false,
        Items.IRON_SWORD
    ),
    COURIER(
        "courier",
        "Курьер дальних рейсов",
        "«Швидка Пошта»",
        5,
        JobType.Kind.COURIER,
        "Отвезите ценную посылку получателю за 1500–2500 блоков. Срок — 3 дня. Потеряете посылку — рейс сорван.",
        "посылка",
        1,
        0,
        List.of(pay(Items.COPPER_INGOT, 32), pay(Items.DIAMOND, 3), pay(Items.EMERALD, 2)),
        List.of(),
        s -> false,
        Items.CHEST
    ),
    NETHER(
        "nether",
        "Поставщик из Незера",
        "Алхимическая лавка «Зелье»",
        5,
        JobType.Kind.QUICK,
        "Опасный заказ: добудьте огненные стержни ифритов в адской крепости и привезите их.",
        "стержней",
        8,
        0,
        List.of(pay(Items.COPPER_INGOT, 24), pay(Items.GOLD_INGOT, 4), pay(Items.DIAMOND, 2), pay(Items.EMERALD, 1)),
        List.of(),
        s -> s.is(Items.BLAZE_ROD),
        Items.BLAZE_ROD
    );

    public final String id;
    public final String title;
    public final String employer;
    public final int stars;
    public final JobType.Kind kind;
    public final String description;
    public final String unit;
    public final int quota;
    public final int shifts;
    public final List<JobType.Pay> pay;
    public final List<JobType.Pay> bonus;
    public final Predicate<ItemStack> accepts;
    public final Item icon;

    private static JobType.Pay pay(Item item, int count) {
        return new JobType.Pay(item, count);
    }

    JobType(
        String id,
        String title,
        String employer,
        int stars,
        JobType.Kind kind,
        String description,
        String unit,
        int quota,
        int shifts,
        List<JobType.Pay> pay,
        List<JobType.Pay> bonus,
        Predicate<ItemStack> accepts,
        Item icon
    ) {
        this.id = id;
        this.title = title;
        this.employer = employer;
        this.stars = stars;
        this.kind = kind;
        this.description = description;
        this.unit = unit;
        this.quota = quota;
        this.shifts = shifts;
        this.pay = pay;
        this.bonus = bonus;
        this.accepts = accepts;
        this.icon = icon;
    }

    public boolean handIn() {
        return this.kind == JobType.Kind.QUICK || this == FARMER;
    }

    private static boolean isStone(ItemStack s) {
        return s.is(Items.COBBLESTONE)
            || s.is(Items.STONE)
            || s.is(Items.COBBLED_DEEPSLATE)
            || s.is(Items.DEEPSLATE)
            || s.is(Items.BLACKSTONE)
            || s.is(Items.MOSSY_COBBLESTONE);
    }

    private static boolean isFish(ItemStack s) {
        return s.is(Items.COD) || s.is(Items.SALMON) || s.is(Items.TROPICAL_FISH) || s.is(Items.PUFFERFISH);
    }

    private static boolean isCrop(ItemStack s) {
        return s.is(Items.WHEAT)
            || s.is(Items.CARROT)
            || s.is(Items.POTATO)
            || s.is(Items.BEETROOT)
            || s.is(Items.PUMPKIN)
            || s.is(Items.MELON)
            || s.is(Items.MELON_SLICE)
            || s.is(Items.SUGAR_CANE);
    }

    public static JobType byIndex(int i) {
        JobType[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, i))];
    }

    public static JobType byId(String id) {
        for (JobType t : values()) {
            if (t.id.equals(id)) {
                return t;
            }
        }

        return LUMBERJACK;
    }

    public enum Kind {
        QUICK,
        CONTRACT,
        COURIER;
    }

    public record Pay(Item item, int count) {
        public ItemStack stack() {
            return new ItemStack(this.item, this.count);
        }
    }
}

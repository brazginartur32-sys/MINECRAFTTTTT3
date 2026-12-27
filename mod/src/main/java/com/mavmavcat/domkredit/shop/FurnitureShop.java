package com.mavmavcat.domkredit.shop;

import com.mavmavcat.domkredit.bank.BankService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class FurnitureShop {
    public static final String MOD = "refurbished_furniture";
    public static final String[] CATEGORIES = new String[]{"Кухня", "Гостиная", "Спальня и кабинет", "Ванная", "Свет и техника", "Двор и сад", "Электроника"};
    public static final int ELECTRONICS = 6;
    public static final List<FurnitureShop.Product> PRODUCTS = List.of(
        p("Нож", "Режет продукты на разделочной доске.", 0, 4, 5, FurnitureShop.Variants.NONE, part("knife", 1)),
        p("Лопатка", "Переворачивает еду на сковороде и гриле.", 0, 4, 5, FurnitureShop.Variants.NONE, part("spatula", 1)),
        p("Разделочная доска", "Положите продукт на доску и режьте ножом.", 0, 4, 4, FurnitureShop.Variants.WOOD, part("{v}_cutting_board", 1)),
        p("Тарелка", "Для сервировки — еда на тарелке.", 0, 4, 2, FurnitureShop.Variants.NONE, part("plate", 1)),
        p(
            "Банка для продуктов",
            "Стеклянная банка на столешницу — в ней можно хранить продукты.",
            0,
            4,
            4,
            FurnitureShop.Variants.WOOD,
            part("{v}_storage_jar", 1)
        ),
        p("Сковорода", "Ставится на плиту — жарить еду.", 0, 0, 2, FurnitureShop.Variants.NONE, part("frying_pan", 1)),
        p("Тумба-столешница", "Нижняя кухонная тумба. Угловые соединяются сами.", 0, 0, 2, FurnitureShop.Variants.MATERIAL, part("{v}_kitchen_cabinetry", 1)),
        p("Тумба с ящиками", "Кухонная тумба с выдвижными ящиками.", 0, 0, 2, FurnitureShop.Variants.MATERIAL, part("{v}_kitchen_drawer", 1)),
        p("Навесной шкаф", "Вешается на стену над столешницей.", 0, 0, 2, FurnitureShop.Variants.MATERIAL, part("{v}_kitchen_storage_cabinet", 1)),
        p(
            "Кухонная мойка",
            "Встраивается в столешницу. Наполните водой — и мойте посуду.",
            0,
            1,
            1,
            FurnitureShop.Variants.MATERIAL,
            part("{v}_kitchen_sink", 1)
        ),
        p("Вытяжка", "Вешается над плитой, светит и гудит. Нужно электричество.", 0, 1, 1, FurnitureShop.Variants.METAL, part("{v}_range_hood", 1)),
        p("Тостер", "Хрустящие тосты к завтраку. Нужно электричество.", 0, 1, 1, FurnitureShop.Variants.METAL, part("{v}_toaster", 1)),
        p("Плита с духовкой", "Сковорода сверху, духовка внизу. Нужно электричество.", 0, 1, 2, FurnitureShop.Variants.METAL, part("{v}_stove", 1)),
        p("Микроволновка", "Быстро разогревает еду. Нужно электричество.", 0, 1, 2, FurnitureShop.Variants.METAL, part("{v}_microwave", 1)),
        p(
            "Мусорное ведро",
            "Перерабатывает ненужные вещи обратно в материалы. Нужно электричество.",
            0,
            1,
            2,
            FurnitureShop.Variants.NONE,
            part("recycle_bin", 1)
        ),
        p(
            "Холодильник",
            "Двухкамерный: внизу морозилка, сверху холодильник. Морозилке нужно электричество.",
            0,
            2,
            1,
            FurnitureShop.Variants.METAL,
            part("{v}_fridge", 1)
        ),
        p(
            "Набор посуды",
            "Сковорода, разделочная доска, 4 тарелки, нож и лопатка — дешевле, чем по отдельности.",
            0,
            0,
            5,
            FurnitureShop.Variants.WOOD,
            part("frying_pan", 1),
            part("{v}_cutting_board", 1),
            part("plate", 4),
            part("knife", 1),
            part("spatula", 1)
        ),
        p(
            "Банки для продуктов ×4",
            "Четыре банки одной отделки — дешевле, чем по отдельности.",
            0,
            4,
            12,
            FurnitureShop.Variants.WOOD,
            part("{v}_storage_jar", 4)
        ),
        p(
            "Кухонный гарнитур",
            "4 тумбы-столешницы, 2 тумбы с ящиками, мойка и 2 навесных шкафа одной отделки.",
            0,
            1,
            5,
            FurnitureShop.Variants.MATERIAL,
            part("{v}_kitchen_cabinetry", 4),
            part("{v}_kitchen_drawer", 2),
            part("{v}_kitchen_sink", 1),
            part("{v}_kitchen_storage_cabinet", 2)
        ),
        p(
            "Кухня под ключ",
            "Гарнитур из 9 предметов, светлые холодильник, плита, вытяжка, микроволновка и тостер, посуда, нож и лопатка.",
            0,
            3,
            2,
            FurnitureShop.Variants.MATERIAL,
            part("{v}_kitchen_cabinetry", 4),
            part("{v}_kitchen_drawer", 2),
            part("{v}_kitchen_sink", 1),
            part("{v}_kitchen_storage_cabinet", 2),
            part("light_fridge", 1),
            part("light_stove", 1),
            part("light_range_hood", 1),
            part("light_microwave", 1),
            part("light_toaster", 1),
            part("frying_pan", 1),
            part("oak_cutting_board", 1),
            part("plate", 4),
            part("knife", 1),
            part("spatula", 1)
        ),
        p("Ящик", "Деревянный ящик для хранения.", 1, 0, 2, FurnitureShop.Variants.WOOD, part("{v}_crate", 1)),
        p("Стол", "Секция стола: соседние секции соединяются в длинный стол.", 1, 0, 2, FurnitureShop.Variants.WOOD, part("{v}_table", 1)),
        p("Стул", "На стул можно сесть: ПКМ пустой рукой.", 1, 0, 2, FurnitureShop.Variants.WOOD, part("{v}_chair", 1)),
        p("Табурет", "Для кухонного острова и барной стойки.", 1, 0, 2, FurnitureShop.Variants.COLOR, part("{v}_stool", 1)),
        p("Шкаф", "Высокий шкаф с дверцей для вещей.", 1, 0, 4, FurnitureShop.Variants.WOOD, part("{v}_storage_cabinet", 1)),
        p("Кресло (секция дивана)", "Мягкое кресло; соседние секции сами соединяются в диван.", 1, 1, 1, FurnitureShop.Variants.COLOR, part("{v}_sofa", 1)),
        p("Торшер", "Светит, когда есть электричество.", 1, 1, 1, FurnitureShop.Variants.COLOR, part("{v}_lamp", 1)),
        p("Пульт от телевизора", "Переключает каналы телевизора.", 1, 0, 3, FurnitureShop.Variants.NONE, part("television_remote", 1)),
        p(
            "Телевизор",
            "Каналы переключаются пультом (он продаётся отдельно или в наборе). Нужно электричество.",
            1,
            2,
            2,
            FurnitureShop.Variants.NONE,
            part("television", 1)
        ),
        p(
            "Диван на троих",
            "3 секции сами соединяются в диван, можно собрать угловой. Дешевле, чем по отдельности.",
            1,
            0,
            8,
            FurnitureShop.Variants.COLOR,
            part("{v}_sofa", 3)
        ),
        p(
            "Обеденный стол и 4 стула",
            "Стол из двух секций и четыре стула одной отделки.",
            1,
            1,
            3,
            FurnitureShop.Variants.WOOD,
            part("{v}_table", 2),
            part("{v}_chair", 4)
        ),
        p(
            "Телевизор с пультом",
            "Телевизор и пульт — пульт в подарок.",
            1,
            2,
            2,
            FurnitureShop.Variants.NONE,
            part("television", 1),
            part("television_remote", 1)
        ),
        p(
            "Гостиная под ключ",
            "Диван на троих и кресло, телевизор с пультом, 2 торшера, 2 потолочных светильника, дубовый стол и 4 стула.",
            1,
            3,
            2,
            FurnitureShop.Variants.COLOR,
            part("{v}_sofa", 4),
            part("television", 1),
            part("television_remote", 1),
            part("{v}_lamp", 2),
            part("light_ceiling_light", 2),
            part("oak_table", 2),
            part("oak_chair", 4)
        ),
        p("Комод", "Ящики для вещей; у кровати — тумбочка. Сверху — лампа или телевизор.", 2, 0, 3, FurnitureShop.Variants.WOOD, part("{v}_drawer", 1)),
        p("Письменный стол", "Секция: соседние соединяются в длинный стол.", 2, 0, 2, FurnitureShop.Variants.WOOD, part("{v}_desk", 1)),
        p("Компьютер", "С играми и программами, управляет техникой в доме. Нужно электричество.", 2, 2, 3, FurnitureShop.Variants.NONE, part("computer", 1)),
        p(
            "Тумбочка с лампой",
            "Прикроватная тумба и белая лампа — дешевле, чем по отдельности.",
            2,
            0,
            5,
            FurnitureShop.Variants.WOOD,
            part("{v}_drawer", 1),
            part("white_lamp", 1)
        ),
        p("Раковина", "Наполните водой — умывайтесь.", 3, 1, 1, FurnitureShop.Variants.MATERIAL, part("{v}_basin", 1)),
        p("Унитаз", "Садиться — ПКМ пустой рукой.", 3, 1, 2, FurnitureShop.Variants.MATERIAL, part("{v}_toilet", 1)),
        p("Ванна", "Большая ванна на два блока, наполняется водой. Ctrl + ПКМ — залезть.", 3, 1, 4, FurnitureShop.Variants.MATERIAL, part("{v}_bath", 1)),
        p(
            "Ванная под ключ",
            "Ванна, унитаз, раковина и потолочный светильник одной отделки.",
            3,
            1,
            6,
            FurnitureShop.Variants.MATERIAL,
            part("{v}_bath", 1),
            part("{v}_toilet", 1),
            part("{v}_basin", 1),
            part("light_ceiling_light", 1)
        ),
        p("Угольный блок", "Топливо для генератора.", 4, 0, 1, FurnitureShop.Variants.NONE, part("minecraft:coal_block", 1)),
        p("Выключатель", "Включает и выключает подключённый к нему свет.", 4, 0, 2, FurnitureShop.Variants.METAL, part("{v}_lightswitch", 1)),
        p("Потолочный светильник", "Вешается на потолок. Нужно электричество.", 4, 0, 2, FurnitureShop.Variants.METAL, part("{v}_ceiling_light", 1)),
        p(
            "Гаечный ключ",
            "Тянет провода: ПКМ по генератору, потом по технике. С ключом в руке провода видно.",
            4,
            0,
            3,
            FurnitureShop.Variants.NONE,
            part("wrench", 1)
        ),
        p("Потолочный вентилятор", "Крутится и светит. Нужно электричество.", 4, 1, 3, FurnitureShop.Variants.WOOD, part("{v}_light_ceiling_fan", 1)),
        p("Верстак мебельщика", "Мастерите мебель сами из материалов. Нужно электричество.", 4, 1, 4, FurnitureShop.Variants.NONE, part("workbench", 1)),
        p(
            "Генератор",
            "Питает технику в радиусе. Топливо — угольные блоки, провода тянутся гаечным ключом.",
            4,
            2,
            2,
            FurnitureShop.Variants.METAL,
            part("{v}_electricity_generator", 1)
        ),
        p(
            "Генератор и уголь",
            "Генератор и 8 угольных блоков — уголь в подарок.",
            4,
            2,
            2,
            FurnitureShop.Variants.METAL,
            part("{v}_electricity_generator", 1),
            part("minecraft:coal_block", 8)
        ),
        p(
            "Умный дом",
            "Генератор, 16 угольных блоков, гаечный ключ, 4 потолочных светильника, 2 выключателя и компьютер.",
            4,
            3,
            3,
            FurnitureShop.Variants.METAL,
            part("{v}_electricity_generator", 1),
            part("minecraft:coal_block", 16),
            part("wrench", 1),
            part("{v}_ceiling_light", 4),
            part("{v}_lightswitch", 2),
            part("computer", 1)
        ),
        p("Садовый камень", "Плитка для дорожки по газону.", 5, 4, 1, FurnitureShop.Variants.STONE, part("{v}_stepping_stones", 1)),
        p("Куст живой изгороди", "Соседние кусты сами соединяются в изгородь.", 5, 4, 2, FurnitureShop.Variants.LEAF, part("{v}_hedge", 1)),
        p("Секция решётчатого забора", "Соседние секции соединяются в забор.", 5, 4, 2, FurnitureShop.Variants.WOOD, part("{v}_lattice_fence", 1)),
        p("Калитка", "Решётчатая калитка для забора.", 5, 4, 4, FurnitureShop.Variants.WOOD, part("{v}_lattice_fence_gate", 1)),
        p("Секция батута", "9 секций 3×3 — батут: прыгайте высоко.", 5, 0, 1, FurnitureShop.Variants.COLOR, part("{v}_trampoline", 1)),
        p("Коврик у двери", "Узор рисуется прямо на коврике.", 5, 0, 2, FurnitureShop.Variants.NONE, part("door_mat", 1)),
        p("Дверной звонок", "Вешается у двери — гости звонят.", 5, 0, 3, FurnitureShop.Variants.NONE, part("doorbell", 1)),
        p("Почтовый ящик", "Принимает посылки от других игроков. Назовите его после установки.", 5, 0, 4, FurnitureShop.Variants.WOOD, part("{v}_mail_box", 1)),
        p("Кулер", "Переносной холодильник для пикника.", 5, 1, 1, FurnitureShop.Variants.COLOR, part("{v}_cooler", 1)),
        p("Гриль", "Жарит еду на углях: положите уголь внутрь, еду — сверху.", 5, 1, 2, FurnitureShop.Variants.COLOR, part("{v}_grill", 1)),
        p("Почтовый терминал", "Отправляет посылки в почтовые ящики других игроков.", 5, 1, 2, FurnitureShop.Variants.NONE, part("post_box", 1)),
        p("Садовые камни ×8", "Восемь камней одного вида — дешевле, чем по отдельности.", 5, 4, 6, FurnitureShop.Variants.STONE, part("{v}_stepping_stones", 8)),
        p("Живая изгородь ×8", "Восемь кустов одной листвы.", 5, 4, 12, FurnitureShop.Variants.LEAF, part("{v}_hedge", 8)),
        p(
            "Решётчатый забор и калитка",
            "8 секций забора и калитка одного дерева.",
            5,
            0,
            3,
            FurnitureShop.Variants.WOOD,
            part("{v}_lattice_fence", 8),
            part("{v}_lattice_fence_gate", 1)
        ),
        p("Батут 3×3", "9 секций — соберите батут и прыгайте высоко.", 5, 0, 8, FurnitureShop.Variants.COLOR, part("{v}_trampoline", 9)),
        p(
            "Двор под ключ",
            "Гриль, кулер, 16 кустов изгороди, 8 садовых камней и коврик у двери.",
            5,
            1,
            5,
            FurnitureShop.Variants.COLOR,
            part("{v}_grill", 1),
            part("{v}_cooler", 1),
            part("oak_hedge", 16),
            part("stone_stepping_stones", 8),
            part("door_mat", 1)
        ),
        p(
            "Розетка",
            "Ставится на стену в доме (купленном или зарегистрированном в Дії). Ток есть, пока оплачена коммуналка и нет отключений ДТЕК.",
            6,
            4,
            12,
            FurnitureShop.Variants.NONE,
            part("domkredit:socket", 1)
        ),
        p(
            "Кабель для повербанка",
            "Подключает повербанк к телефону прямо в инвентаре: телефон заряжается, а вы им пользуетесь.",
            6,
            4,
            8,
            FurnitureShop.Variants.NONE,
            part("domkredit:cable", 1)
        ),
        p(
            "Зарядное устройство",
            "Вставьте в розетку (ПКМ зарядкой) и кладите на неё телефон или повербанк: телефон заряжается до 100% за полтора часа, повербанк — за 5 часов. Телефоном можно пользоваться прямо на зарядке.",
            6,
            4,
            15,
            FurnitureShop.Variants.NONE,
            part("domkredit:charger", 1)
        ),
        p(
            "Повербанк",
            "Две полные зарядки телефона. От розетки заряжается за 5 часов, телефон от него — за 3 часа (нужен кабель). Продаётся заряженным наполовину.",
            6,
            1,
            2,
            FurnitureShop.Variants.NONE,
            part("domkredit:powerbank", 1)
        ),
        p(
            "Wi-Fi роутер",
            "Быстрый домашний интернет примерно на 24 блока вокруг. Подключается к розетке кабелем от повербанка (до 4 блоков): без света и при неоплаченной коммуналке не работает. Интернет входит в коммуналку.",
            6,
            1,
            4,
            FurnitureShop.Variants.NONE,
            part("domkredit:router", 1)
        ),
        p(
            "Зарядка и розетка",
            "Розетка и зарядное устройство — всё, чтобы заряжать телефон дома.",
            6,
            4,
            22,
            FurnitureShop.Variants.NONE,
            part("domkredit:socket", 1),
            part("domkredit:charger", 1)
        ),
        p(
            "Повербанк с кабелем",
            "Повербанк и кабель — заряжайте телефон в дороге, не выпуская его из рук.",
            6,
            1,
            2,
            FurnitureShop.Variants.NONE,
            part("domkredit:powerbank", 1),
            part("domkredit:cable", 1)
        ),
        p(
            "Домашний интернет",
            "Wi-Fi роутер и розетка для него.",
            6,
            1,
            4,
            FurnitureShop.Variants.NONE,
            part("domkredit:router", 1),
            part("domkredit:socket", 1)
        ),
        p(
            "Всё для зарядки",
            "Розетка, зарядное устройство, повербанк и кабель.",
            6,
            1,
            3,
            FurnitureShop.Variants.NONE,
            part("domkredit:socket", 1),
            part("domkredit:charger", 1),
            part("domkredit:powerbank", 1),
            part("domkredit:cable", 1)
        )
    );

    private FurnitureShop() {
    }

    private static String[] concat(String[] a, String[] b) {
        String[] out = new String[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static Item item(String id) {
        Identifier key = id.contains(":") ? Identifier.parse(id) : Identifier.fromNamespaceAndPath("refurbished_furniture", id);
        return BuiltInRegistries.ITEM.containsKey(key) ? BuiltInRegistries.ITEM.getValue(key) : null;
    }

    private static FurnitureShop.Product p(String title, String desc, int cat, int currency, int price, FurnitureShop.Variants v, FurnitureShop.Part... parts) {
        return new FurnitureShop.Product(title, desc, cat, currency, price, v, List.of(parts));
    }

    private static FurnitureShop.Part part(String id, int n) {
        return new FurnitureShop.Part(id, n);
    }

    public static int copperValue(FurnitureShop.Product p) {
        return p.price();
    }

    public static boolean kit(FurnitureShop.Product p) {
        return p.parts().size() > 1 || p.parts().get(0).count() > 1;
    }

    public static int maxQty(FurnitureShop.Product p) {
        return kit(p) ? 4 : 64;
    }

    public static List<Integer> inCategory(int category) {
        List<Integer> out = new ArrayList<>();

        for (int i = 0; i < PRODUCTS.size(); i++) {
            if (PRODUCTS.get(i).category() == category) {
                out.add(i);
            }
        }

        out.sort(Comparator.<Integer>comparingInt(ix -> kit(PRODUCTS.get(ix)) ? 1 : 0).thenComparingInt(ix -> copperValue(PRODUCTS.get(ix))));
        return out;
    }

    public static FurnitureShop.Product product(int i) {
        return PRODUCTS.get(Math.max(0, Math.min(PRODUCTS.size() - 1, i)));
    }

    public record Part(String id, int count) {
    }

    public record Product(
        String title, String description, int category, int currency, int price, FurnitureShop.Variants variants, List<FurnitureShop.Part> parts
    ) {
        /** Цена в каталоге записана в руде, продаём за кредо. */
        public Product {
            price *= BankService.COPPER_VALUE[currency];
            currency = com.mavmavcat.domkredit.bank.Wallet.CUR;
        }

        public List<ItemStack> stacks(int variant) {
            List<ItemStack> out = new ArrayList<>();
            String v = this.variants.ids[Math.floorMod(variant, this.variants.ids.length)];

            for (FurnitureShop.Part p : this.parts) {
                Item item = FurnitureShop.item(p.id().replace("{v}", v));
                if (item != null) {
                    out.add(new ItemStack(item, p.count()));
                }
            }

            return out;
        }

        public Item icon(int variant) {
            List<ItemStack> s = this.stacks(variant);
            return s.isEmpty() ? null : s.get(0).getItem();
        }

        public String variantName(int variant) {
            return this.variants.names[Math.floorMod(variant, this.variants.names.length)];
        }

        public boolean own() {
            for (FurnitureShop.Part p : this.parts) {
                if (!p.id().startsWith("domkredit:")) {
                    return false;
                }
            }

            return true;
        }
    }

    public enum Variants {
        NONE(new String[]{""}, new String[]{""}),
        WOOD(
            new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "crimson", "warped"},
            new String[]{"Дуб", "Ель", "Берёза", "Тропическое", "Акация", "Тёмный дуб", "Мангровое", "Вишня", "Бледный дуб", "Багровое", "Искажённое"}
        ),
        COLOR(
            new String[]{
                "white",
                "light_gray",
                "gray",
                "black",
                "brown",
                "red",
                "orange",
                "yellow",
                "lime",
                "green",
                "cyan",
                "light_blue",
                "blue",
                "purple",
                "magenta",
                "pink"
            },
            new String[]{
                "Белый",
                "Светло-серый",
                "Серый",
                "Чёрный",
                "Коричневый",
                "Красный",
                "Оранжевый",
                "Жёлтый",
                "Лаймовый",
                "Зелёный",
                "Бирюзовый",
                "Голубой",
                "Синий",
                "Фиолетовый",
                "Пурпурный",
                "Розовый"
            }
        ),
        // Склейка — своим методом, а не FurnitureShop.concat: вызов внешнего класса отсюда запускал сборку
        // каталога, пока METAL/LEAF/STONE ещё не созданы, — у части товаров варианты были null, и «Мебель» вылетала.
        MATERIAL(join(WOOD.ids, COLOR.ids), join(WOOD.names, COLOR.names)),
        METAL(new String[]{"light", "dark"}, new String[]{"Светлый", "Тёмный"}),
        LEAF(
            new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "azalea"},
            new String[]{"Дуб", "Ель", "Берёза", "Тропическая", "Акация", "Тёмный дуб", "Мангровая", "Вишня", "Бледный дуб", "Азалия"}
        ),
        STONE(new String[]{"stone", "andesite", "diorite", "granite", "deepslate"}, new String[]{"Камень", "Андезит", "Диорит", "Гранит", "Глубинный сланец"});

        public final String[] ids;
        public final String[] names;

        Variants(String[] ids, String[] names) {
            this.ids = ids;
            this.names = names;
        }

        private static String[] join(String[] a, String[] b) {
            String[] out = new String[a.length + b.length];
            System.arraycopy(a, 0, out, 0, a.length);
            System.arraycopy(b, 0, out, a.length, b.length);
            return out;
        }
    }
}

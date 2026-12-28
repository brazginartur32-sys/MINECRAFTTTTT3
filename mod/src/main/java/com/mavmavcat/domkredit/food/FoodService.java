package com.mavmavcat.domkredit.food;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.entity.CourierEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public final class FoodService {
    public static final int CURRENCY = Wallet.CUR;
    public static final String[] CATEGORIES = new String[]{"Фастфуд", "Кулинария", "Для гриля", "Для микроволновки", "Продукты", "Сладкое"};
    public static final String[] CATEGORY_HINTS = new String[]{
        "Готово — ешь сразу: пицца, бутерброды, тосты.",
        "Готовые блюда: мясо, рыба, супы — разогревать не нужно.",
        "Сырое мясо и рыба — на гриль, мангал или костёр. Скоропортящееся: сразу в холодильник!",
        "Заготовки: картошку — в микроволновку, пиццу — в духовку плиты, ломтики хлеба — в тостер.",
        "Хлеб, молоко, яйца, сыр, мука, овощи, фрукты и ягоды.",
        "Торт, пироги, печенье, джемы и мёд."
    };
    private static List<FoodService.Dish> menu;
    private static final Map<UUID, FoodService.Order> ORDERS = new HashMap<>();
    private static int nextId = 1;

    private FoodService() {
    }

    public static List<FoodService.Dish> menu() {
        if (menu == null) {
            List<FoodService.Dish> m = new ArrayList<>();
            String fm = "refurbished_furniture:";
            add(m, 0, "Кусок мясной пиццы ×2", fm + "meatlovers_pizza_slice", 2, 3);
            add(m, 0, "Кусок овощной пиццы ×2", fm + "vegetable_pizza_slice", 2, 2);
            add(m, 0, "Мясная пицца целиком", fm + "cooked_meatlovers_pizza", 1, 6);
            add(m, 0, "Овощная пицца целиком", fm + "cooked_vegetable_pizza", 1, 5);
            add(m, 0, "Сэндвич с сыром ×2", fm + "cheese_sandwich", 2, 2);
            add(m, 0, "Горячий бутерброд с сыром ×2", fm + "cheese_toastie", 2, 3);
            add(m, 0, "Тост с ягодным джемом ×2", fm + "sweet_berry_jam_toast", 2, 2);
            add(m, 0, "Тост с джемом из светоягод ×2", fm + "glow_berry_jam_toast", 2, 3);
            add(m, 0, "Печёная картошка ×6", "baked_potato", 6, 2);
            add(m, 1, "Стейк ×4", "cooked_beef", 4, 4);
            add(m, 1, "Жареная курица ×4", "cooked_chicken", 4, 3);
            add(m, 1, "Жареная свинина ×4", "cooked_porkchop", 4, 4);
            add(m, 1, "Жареная баранина ×4", "cooked_mutton", 4, 3);
            add(m, 1, "Лосось на гриле ×4", "cooked_salmon", 4, 3);
            add(m, 1, "Жареная треска ×4", "cooked_cod", 4, 2);
            add(m, 1, "Грибной суп", "mushroom_stew", 1, 1);
            add(m, 1, "Кроличье рагу", "rabbit_stew", 1, 3);
            add(m, 1, "Борщ", "beetroot_soup", 1, 2);
            add(m, 2, "Говядина ×4", "beef", 4, 3);
            add(m, 2, "Свинина ×4", "porkchop", 4, 3);
            add(m, 2, "Курица ×4", "chicken", 4, 2);
            add(m, 2, "Баранина ×4", "mutton", 4, 2);
            add(m, 2, "Крольчатина ×2", "rabbit", 2, 2);
            add(m, 2, "Лосось ×3", "salmon", 3, 2);
            add(m, 2, "Треска ×3", "cod", 3, 2);
            add(m, 3, "Мясная пицца-заготовка", fm + "raw_meatlovers_pizza", 1, 4);
            add(m, 3, "Овощная пицца-заготовка", fm + "raw_vegetable_pizza", 1, 3);
            add(m, 3, "Картофель ×8", "potato", 8, 1);
            add(m, 3, "Ломтики хлеба для тостера ×6", fm + "bread_slice", 6, 1);
            add(m, 3, "Тесто ×2", fm + "dough", 2, 1);
            add(m, 4, "Свежий хлеб ×4", "bread", 4, 2);
            add(m, 4, "Молоко", "milk_bucket", 1, 2);
            add(m, 4, "Яйца ×6", "egg", 6, 1);
            add(m, 4, "Сыр ×2", fm + "cheese", 2, 2);
            add(m, 4, "Мука ×4", fm + "wheat_flour", 4, 1);
            add(m, 4, "Сахар ×8", "sugar", 8, 1);
            add(m, 4, "Морская соль ×4", fm + "sea_salt", 4, 1);
            add(m, 4, "Морковь ×8", "carrot", 8, 1);
            add(m, 4, "Свёкла ×8", "beetroot", 8, 1);
            add(m, 4, "Яблоки ×6", "apple", 6, 2);
            add(m, 4, "Арбуз, дольки ×8", "melon_slice", 8, 1);
            add(m, 4, "Сладкие ягоды ×8", "sweet_berries", 8, 1);
            add(m, 4, "Светящиеся ягоды ×8", "glow_berries", 8, 2);
            add(m, 4, "Грибы ×4", "brown_mushroom", 4, 1);
            add(m, 4, "Какао-бобы ×4", "cocoa_beans", 4, 1);
            add(m, 5, "Торт целиком", "cake", 1, 5);
            add(m, 5, "Тыквенный пирог ×2", "pumpkin_pie", 2, 3);
            add(m, 5, "Печенье ×8", "cookie", 8, 2);
            add(m, 5, "Ягодный джем ×2", fm + "sweet_berry_jam", 2, 2);
            add(m, 5, "Джем из светоягод ×2", fm + "glow_berry_jam", 2, 3);
            add(m, 5, "Мёд ×2", "honey_bottle", 2, 3);
            add(m, 5, "Золотая морковь ×3", "golden_carrot", 3, 8);
            menu = m;
        }

        return menu;
    }

    private static void add(List<FoodService.Dish> m, int category, String title, String id, int count, int price) {
        Identifier key = id.contains(":") ? Identifier.parse(id) : Identifier.withDefaultNamespace(id);
        if (BuiltInRegistries.ITEM.containsKey(key)) {
            // чуть дороже прежнего: готовая еда и сладкое — от трёх кредо, продукты и заготовки — от четырёх
            int raised = price + (price >= (category == 0 || category == 1 || category == 5 ? 3 : 4) ? 1 : 0);
            m.add(new FoodService.Dish(title, BuiltInRegistries.ITEM.getValue(key), count, raised, category));
        }
    }

    /** Цена блюда сегодня: дома — в кредо, в Штайнбурге — в талерах по городским ценам; в войну дороже (телефон считает так же). */
    public static int price(FoodService.Dish d, double k) {
        return Math.max(1, (int)Math.round(d.price() * k));
    }

    private static String sum(FoodService.Order o) {
        return o.total + " " + (o.taler ? Wallet.TSIGN : Wallet.SIGN);
    }

    /** Оплатить заказ; null — получилось. */
    private static String pay(ServerPlayer p, FoodService.Order o) {
        return o.taler ? Wallet.payTaler(p, o.total, "доставка еды") : Wallet.pay(p, o.total, "доставка еды");
    }

    private static void back(ServerPlayer p, FoodService.Order o) {
        if (o.taler) {
            Wallet.earnTaler(p, o.total, "возврат за доставку");
        } else {
            Wallet.earn(p, o.total, "возврат за доставку");
        }
    }

    /** Сколько просит курьер — теми деньгами, в которых оформлен заказ. */
    public static String owed(ServerPlayer p, FoodService.Order o) {
        return o.taler ? sum(o) : Wallet.text(p, o.total);
    }

    public static FoodService.Order order(UUID player) {
        return ORDERS.get(player);
    }

    public static void cancel(UUID player) {
        ORDERS.remove(player);
    }

    private static MutableComponent tag(String text) {
        return Component.literal("[Смачна доставка] ")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    public static String place(ServerPlayer p, String cart, boolean prepaid) {
        if (ORDERS.containsKey(p.getUUID())) {
            return "У вас уже есть активный заказ — дождитесь курьера.";
        }

        if (p.level().dimension() != Level.OVERWORLD) {
            return "Сюда доставка не ездит. Возвращайтесь в обычный мир!";
        }

        String shut = com.mavmavcat.domkredit.war.Hours.closed(p, com.mavmavcat.domkredit.war.Hours.Place.FOOD);
        if (shut != null && !com.mavmavcat.domkredit.rail.Country.away(p)) {
            return shut;
        }

        int[] qty = new int[menu().size()];
        String[] parts = cart.split(",");
        boolean away = com.mavmavcat.domkredit.rail.Country.away(p);
        double k = away ? com.mavmavcat.domkredit.war.WarEconomy.cityFactor(p.level().getServer()) : com.mavmavcat.domkredit.war.WarEconomy.prices(p.level().getServer(), false);
        int total = 0;
        int dishes = 0;

        for (int i = 0; i < qty.length && i < parts.length; i++) {
            try {
                qty[i] = Math.max(0, Math.min(9, Integer.parseInt(parts[i].trim())));
            } catch (NumberFormatException e) {
                qty[i] = 0;
            }

            total += qty[i] * price(menu().get(i), k);
            dishes += qty[i];
        }

        if (dishes == 0) {
            return "Корзина пуста.";
        }

        FoodService.Order o = new FoodService.Order();
        o.total = total;
        o.taler = away;
        if (prepaid) {
            String lack = pay(p, o);
            if (lack != null) {
                return lack;
            }
        }

        o.id = nextId++;
        o.qty = qty;
        o.prepaid = prepaid;
        o.eta = p.level().getGameTime() + 600L + p.getRandom().nextInt(600);
        o.courier = CourierEntity.NAMES[p.getRandom().nextInt(CourierEntity.NAMES.length)];
        ORDERS.put(p.getUUID(), o);
        ModChat.send(
            p,
            tag(
                "Заказ №"
                    + o.id
                    + " принят! Курьер "
                    + o.courier
                    + " будет у вас примерно через "
                    + (o.eta - p.level().getGameTime()) / 20L
                    + " сек."
                    + (prepaid ? " Оплачено на сайте." : " Оплата курьеру: " + sum(o) + ".")
            )
        );
        return "Заказ принят! Курьер " + o.courier + " уже в пути.";
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 0) {
            for (Entry<UUID, FoodService.Order> e : new ArrayList<>(ORDERS.entrySet())) {
                FoodService.Order o = e.getValue();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p != null && !o.courierSent && p.level().getGameTime() >= o.eta) {
                    if (p.level().dimension() != Level.OVERWORLD) {
                        o.eta = p.level().getGameTime() + 200L;
                    } else if (com.mavmavcat.domkredit.war.WarService.alert(p)) {
                        // под сиреной не возят: курьер пересидит в метро и приедет после отбоя
                        o.eta = p.level().getGameTime() + 160L;
                        if (!o.sheltered) {
                            o.sheltered = true;
                            ModChat.send(p, tag("Курьер " + o.courier + " пережидает тревогу в укрытии. Привезёт сразу после отбоя — ещё тёплым!"));
                        }
                    } else {
                        CourierEntity c = ModNpc.spawn(ModEntities.COURIER, p, BankService.entranceNear(p, 48));
                        if (c != null) {
                            c.setup(o.id, o.courier);
                            o.courierSent = true;
                            if (!o.announced) {
                                o.announced = true;
                                ModChat.send(p, tag("Курьер " + o.courier + " подъезжает к вам!"));
                                p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 1.5F);
                            }
                        }
                    }
                }
            }

            for (Entry<UUID, FoodService.Order> e : ORDERS.entrySet()) {
                FoodService.Order o = e.getValue();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p != null
                    && o.courierSent
                    && server.getTickCount() % 200 == 0
                    && p.level().getEntitiesOfClass(CourierEntity.class, p.getBoundingBox().inflate(128.0)).isEmpty()) {
                    o.courierSent = false;
                    o.eta = p.level().getGameTime() + 100L;
                }
            }
        }
    }

    public static void refundAll(MinecraftServer server) {
        for (Entry<UUID, FoodService.Order> e : ORDERS.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null && e.getValue().prepaid) {
                back(p, e.getValue());
                ModChat.send(p, tag("Заказ отменён — деньги возвращены: " + sum(e.getValue()) + "."));
            }
        }

        ORDERS.clear();
    }

    public static void onLeave(ServerPlayer p) {
        FoodService.Order o = ORDERS.remove(p.getUUID());
        if (o != null && o.prepaid) {
            back(p, o);
        }
    }

    /** Заказчика увезли в участок: везти некому. */
    public static void arrested(ServerPlayer p) {
        FoodService.Order o = ORDERS.remove(p.getUUID());
        if (o != null) {
            if (o.prepaid) {
                back(p, o);
            }

            ModChat.send(p, tag("Курьер " + o.courier + " приехал, а вас увезли. Заказ отменён" + (o.prepaid ? ", " + sum(o) + " вернули на карту." : ".")));
        }
    }

    public static void deliver(ServerPlayer p, FoodService.Order o) {
        for (int i = 0; i < o.qty.length; i++) {
            if (o.qty[i] > 0) {
                FoodService.Dish d = menu().get(i);
                int left = d.count() * o.qty[i];

                while (left > 0) {
                    ItemStack st = new ItemStack(d.item(), Math.min(left, d.item().getDefaultMaxStackSize()));
                    left -= st.getCount();
                    Spoilage.stamp(st, BankService.now(p.level().getServer()));
                    BankService.give(p, st);
                }
            }
        }

        ORDERS.remove(p.getUUID());
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    public static boolean payOnDelivery(ServerPlayer p, FoodService.Order o) {
        if (pay(p, o) != null) {
            return false;
        }

        o.prepaid = true;
        deliver(p, o);
        return true;
    }

    public static JsonObject json(ServerPlayer p) {
        JsonObject o = new JsonObject();
        FoodService.Order order = ORDERS.get(p.getUUID());
        if (order != null) {
            o.addProperty("id", order.id);
            o.addProperty("total", order.total);
            o.addProperty("text", owed(p, order));
            o.addProperty("prepaid", order.prepaid);
            o.addProperty("left", Math.max(0L, order.eta - p.level().getGameTime()));
            o.addProperty("courier", order.courier);
            o.addProperty("sent", order.courierSent);
            JsonArray items = new JsonArray();

            for (int i = 0; i < order.qty.length; i++) {
                if (order.qty[i] > 0) {
                    items.add(menu().get(i).title() + " × " + order.qty[i]);
                }
            }

            o.add("items", items);
        }

        return o;
    }

    public record Dish(String title, Item item, int count, int price, int category) {
    }

    public static final class Order {
        public int id;
        public int[] qty;
        public int total;
        /** Заказ оформлен в Штайнбурге: сумма в талерах. */
        public boolean taler;
        public boolean prepaid;
        public long eta;
        public boolean courierSent;
        public boolean announced;
        public boolean sheltered;
        public String courier;
    }
}

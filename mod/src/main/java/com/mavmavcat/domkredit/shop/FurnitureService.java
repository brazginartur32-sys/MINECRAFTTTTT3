package com.mavmavcat.domkredit.shop;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Seizure;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.MoverEntity;
import com.mavmavcat.domkredit.house.Furniture;
import com.mavmavcat.domkredit.house.HouseType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class FurnitureService {
    public static final int MAX_ORDERS = 6;
    public static final int MAX_CART = 24;
    private static final Map<UUID, List<FurnitureService.Order>> ORDERS = new HashMap<>();
    private static int nextId = 1;

    private FurnitureService() {
    }

    public static MutableComponent tag(String text) {
        return Component.literal("[Для дома] ")
            .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    public static List<FurnitureService.Order> orders(UUID player) {
        return ORDERS.getOrDefault(player, List.of());
    }

    public static String title(FurnitureShop.Product pr, int variant, int qty) {
        String v = pr.variants() == FurnitureShop.Variants.NONE ? "" : " (" + pr.variantName(variant).toLowerCase() + ")";
        return pr.title() + v + (qty > 1 ? " ×" + qty : "");
    }

    public static String buy(ServerPlayer p, int productIdx, int variant, int qty, int months, int periodDays) {
        if (productIdx >= 0 && productIdx < FurnitureShop.PRODUCTS.size()) {
            FurnitureShop.Product pr = FurnitureShop.PRODUCTS.get(productIdx);
            if (!Furniture.present() && !pr.own()) {
                return "Магазин закрыт: не установлен мод Refurbished Furniture.";
            }

            if (variant < 0 || variant >= pr.variants().ids.length) {
                return "Такой отделки нет.";
            }

            if (qty >= 1 && qty <= FurnitureShop.maxQty(pr)) {
                if (pr.stacks(variant).size() != pr.parts().size()) {
                    return "Этого товара сейчас нет на складе.";
                }

                List<FurnitureService.Order> list = ORDERS.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
                if (list.size() >= 6) {
                    return "Уже едет 6 заказов — дождитесь грузчиков.";
                }

                String title = title(pr, variant, qty);
                String refuse = BankService.charge(
                    p, "furniture", title, pr.currency(), pr.price() * qty, months, periodDays, Seizure.encode(pr.stacks(variant), qty)
                );
                if (refuse != null) {
                    return refuse;
                }

                MinecraftServer server = p.level().getServer();
                FurnitureService.Order o = new FurnitureService.Order();
                o.id = nextId++;
                o.product = productIdx;
                o.variant = variant;
                o.qty = qty;
                o.title = title;
                o.eta = now(server) + 400L + p.getRandom().nextInt(401);
                list.add(o);
                p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.2F);
                ModChat.send(
                    p,
                    tag(
                        "Заказ №"
                            + o.id
                            + " «"
                            + title
                            + "» принят"
                            + (months > 0 ? " в рассрочку" : "")
                            + ". Грузчики привезут его через "
                            + (o.eta - now(server)) / 20L
                            + " сек."
                    )
                );
                return "Заказ оформлен! Грузчики привезут его через " + (o.eta - now(server)) / 20L + " сек.";
            } else {
                return "Можно заказать от 1 до " + FurnitureShop.maxQty(pr) + " штук.";
            }
        } else {
            return "Товар не найден.";
        }
    }

    public static String checkout(ServerPlayer p, String spec, int months, int periodDays) {
        List<int[]> lines = new ArrayList<>();

        for (String part : spec.split(";")) {
            if (!part.isBlank()) {
                String[] f = part.split("\\.");
                if (f.length != 3) {
                    return "Корзина повреждена — соберите её заново.";
                }

                int[] l;
                try {
                    l = new int[]{Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2])};
                } catch (NumberFormatException e) {
                    return "Корзина повреждена — соберите её заново.";
                }

                if (l[0] < 0 || l[0] >= FurnitureShop.PRODUCTS.size()) {
                    return "Товар не найден.";
                }

                FurnitureShop.Product pr = FurnitureShop.PRODUCTS.get(l[0]);
                if (!Furniture.present() && !pr.own()) {
                    return "Магазин мебели закрыт: не установлен мод Refurbished Furniture.";
                }

                if (l[1] < 0 || l[1] >= pr.variants().ids.length || l[2] < 1 || l[2] > FurnitureShop.maxQty(pr)) {
                    return "В корзине неверная строка: «" + pr.title() + "».";
                }

                if (pr.stacks(l[1]).size() != pr.parts().size()) {
                    return "«" + pr.title() + "» сейчас нет на складе.";
                }

                lines.add(l);
            }
        }

        if (lines.isEmpty()) {
            return "Корзина пуста.";
        }

        if (lines.size() > 24) {
            return "В корзине больше 24 строк — оформите в два заказа.";
        }

        List<FurnitureService.Order> list = ORDERS.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        if (list.size() >= 6) {
            return "Уже едет 6 заказов — дождитесь грузчиков.";
        }

        TreeMap<Integer, Integer> total = new TreeMap<>();
        Map<Integer, StringBuilder> things = new HashMap<>();
        int count = 0;

        for (int[] l : lines) {
            FurnitureShop.Product pr = FurnitureShop.PRODUCTS.get(l[0]);
            total.merge(pr.currency(), pr.price() * l[2], Integer::sum);
            things.computeIfAbsent(pr.currency(), k -> new StringBuilder()).append(Seizure.encode(pr.stacks(l[1]), l[2]));
            count += l[2];
        }

        String title = lines.size() == 1
            ? title(FurnitureShop.PRODUCTS.get(lines.get(0)[0]), lines.get(0)[1], lines.get(0)[2])
            : "Корзина: " + count + " " + plural(count);
        if (months <= 0) {
            for (Entry<Integer, Integer> t : total.entrySet()) {
                String lack = com.mavmavcat.domkredit.bank.Wallet.lacks(p, t.getValue());
                if (lack != null) {
                    return lack;
                }
            }
        } else {
            String refuse = BankService.canTakeLoans(p, total.size());
            if (refuse != null) {
                return refuse;
            }
        }

        for (Entry<Integer, Integer> t : total.entrySet()) {
            String refuse = BankService.charge(
                p,
                "furniture",
                title + (total.size() > 1 ? " (" + HouseType.CURRENCY_NAMES[t.getKey()] + ")" : ""),
                t.getKey(),
                t.getValue(),
                months,
                periodDays,
                things.get(t.getKey()).toString()
            );
            if (refuse != null) {
                return refuse;
            }
        }

        MinecraftServer server = p.level().getServer();
        FurnitureService.Order o = new FurnitureService.Order();
        o.id = nextId++;
        o.product = lines.get(0)[0];
        o.variant = lines.get(0)[1];
        o.qty = lines.get(0)[2];
        o.lines = lines;
        o.title = title;
        o.eta = now(server) + 400L + p.getRandom().nextInt(401);
        list.add(o);
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.2F);
        ModChat.send(
            p,
            tag(
                "Заказ №"
                    + o.id
                    + " («"
                    + title
                    + "») принят"
                    + (months > 0 ? " в рассрочку" : "")
                    + ". Грузчики привезут его через "
                    + (o.eta - now(server)) / 20L
                    + " сек."
            )
        );
        return "Заказ оформлен! Грузчики привезут его через " + (o.eta - now(server)) / 20L + " сек.";
    }

    private static String plural(int n) {
        int m10 = n % 10;
        int m100 = n % 100;
        if (m10 == 1 && m100 != 11) {
            return "вещь";
        } else {
            return m10 < 2 || m10 > 4 || m100 >= 12 && m100 <= 14 ? "вещей" : "вещи";
        }
    }

    private static MoverEntity mover(ServerPlayer p) {
        for (MoverEntity m : p.level().getEntitiesOfClass(MoverEntity.class, p.getBoundingBox().inflate(128.0))) {
            if (p.getUUID().equals(m.target()) && m.isAlive()) {
                return m;
            }
        }

        return null;
    }

    public static void tick(MinecraftServer server) {
        if (!ORDERS.isEmpty() && server.getTickCount() % 20 == 0) {
            long now = now(server);

            for (Entry<UUID, List<FurnitureService.Order>> e : new ArrayList<>(ORDERS.entrySet())) {
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p != null && p.isAlive()) {
                    List<FurnitureService.Order> list = e.getValue();
                    List<FurnitureService.Order> due = new ArrayList<>();

                    for (FurnitureService.Order o : list) {
                        if (!o.sent && o.eta <= now) {
                            due.add(o);
                        }
                    }

                    // хозяина увезли в участок или в колонию: грузчики в камеру не ездят
                    if (!due.isEmpty() && com.mavmavcat.domkredit.law.LawService.jailed(p)) {
                        for (FurnitureService.Order o : due) {
                            o.eta = now + 200L;
                            if (!o.held) {
                                o.held = true;
                                ModChat.send(p, tag("Грузчики узнали, что вы под арестом. Заказ «" + titles(List.of(o)) + "» полежит на складе до вашего возвращения."));
                            }
                        }

                        continue;
                    }

                    // под сиреной и ночью на войне грузчики не ездят: заказ подождёт
                    if (!due.isEmpty() && p.level().dimension() == Level.OVERWORLD && !com.mavmavcat.domkredit.rail.Country.away(p)
                        && com.mavmavcat.domkredit.war.Hours.closed(p, com.mavmavcat.domkredit.war.Hours.Place.LOADERS) != null) {
                        String shut = com.mavmavcat.domkredit.war.Hours.closed(p, com.mavmavcat.domkredit.war.Hours.Place.LOADERS);
                        for (FurnitureService.Order o : due) {
                            o.eta = now + 200L;
                            if (!o.held) {
                                o.held = true;
                                ModChat.send(p, tag("Грузчики задерживаются. " + shut + " Заказ «" + titles(List.of(o)) + "» привезут сразу, как можно будет."));
                            }
                        }

                        continue;
                    }

                    MoverEntity current = mover(p);
                    if (!due.isEmpty() && p.level().dimension() != Level.OVERWORLD) {
                        List<String> titles = deliver(p, ids(due));
                        ModChat.send(
                            p, tag("Грузчики не ездят в другие миры — заказ передали службой доставки: " + String.join(", ", titles) + ". Всё в инвентаре.")
                        );
                    } else if (!due.isEmpty() && current == null) {
                        MoverEntity m = ModNpc.spawn(ModEntities.MOVER, p, BankService.entranceNear(p, 48));
                        if (m != null) {
                            m.setup(ids(due), MoverEntity.NAMES[p.getRandom().nextInt(MoverEntity.NAMES.length)]);

                            for (FurnitureService.Order o : due) {
                                o.sent = true;
                            }

                            ModChat.send(p, tag("Грузчики подъехали с заказом: " + titles(due) + "."));
                            p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 1.2F);
                        }
                    } else if (current == null && server.getTickCount() % 200 == 0) {
                        for (FurnitureService.Order o : list) {
                            if (o.sent) {
                                o.sent = false;
                                o.eta = now + 100L;
                            }
                        }
                    }
                }
            }

            ORDERS.values().removeIf(List::isEmpty);
        }
    }

    private static int[] ids(List<FurnitureService.Order> orders) {
        int[] out = new int[orders.size()];

        for (int i = 0; i < out.length; i++) {
            out[i] = orders.get(i).id;
        }

        return out;
    }

    private static String titles(List<FurnitureService.Order> orders) {
        List<String> t = new ArrayList<>();

        for (FurnitureService.Order o : orders) {
            t.add("«" + o.title + "»");
        }

        return String.join(", ", t);
    }

    public static boolean waiting(UUID player, int[] ids) {
        for (FurnitureService.Order o : orders(player)) {
            for (int id : ids) {
                if (o.id == id) {
                    return true;
                }
            }
        }

        return false;
    }

    public static List<String> deliver(ServerPlayer p, int[] ids) {
        List<String> titles = new ArrayList<>();
        List<FurnitureService.Order> list = ORDERS.get(p.getUUID());
        if (list == null) {
            return titles;
        }

        for (FurnitureService.Order o : new ArrayList<>(list)) {
            boolean match = false;

            for (int id : ids) {
                match |= o.id == id;
            }

            if (match) {
                list.remove(o);
                give(p, o);
                titles.add(o.title);
            }
        }

        if (list.isEmpty()) {
            ORDERS.remove(p.getUUID());
        }

        return titles;
    }

    private static void give(ServerPlayer p, FurnitureService.Order o) {
        for (int[] l : o.lines != null ? o.lines : List.of(new int[]{o.product, o.variant, o.qty})) {
            FurnitureShop.Product pr = FurnitureShop.product(l[0]);

            for (ItemStack s : pr.stacks(l[1])) {
                int total = s.getCount() * l[2];

                while (total > 0) {
                    int n = Math.min(total, s.getMaxStackSize());
                    BankService.give(p, s.copyWithCount(n));
                    total -= n;
                }
            }
        }
    }

    public static void onLeave(ServerPlayer p) {
        List<FurnitureService.Order> list = ORDERS.remove(p.getUUID());
        if (list != null) {
            for (FurnitureService.Order o : list) {
                give(p, o);
            }
        }
    }

    public static void deliverAll(MinecraftServer server) {
        for (Entry<UUID, List<FurnitureService.Order>> e : ORDERS.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) {
                for (FurnitureService.Order o : e.getValue()) {
                    give(p, o);
                }
            }
        }

        ORDERS.clear();
    }

    public static JsonObject json(ServerPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("mod", Furniture.present());
        JsonArray arr = new JsonArray();
        long now = now(p.level().getServer());

        for (FurnitureService.Order ord : orders(p.getUUID())) {
            JsonObject j = new JsonObject();
            j.addProperty("id", ord.id);
            j.addProperty("title", ord.title);
            j.addProperty("product", ord.product);
            j.addProperty("variant", ord.variant);
            j.addProperty("left", Math.max(0L, ord.eta - now));
            j.addProperty("sent", ord.sent);
            arr.add(j);
        }

        o.add("orders", arr);
        return o;
    }

    public static final class Order {
        public int id;
        public int product;
        public int variant;
        public int qty;
        public List<int[]> lines;
        public String title;
        public long eta;
        /** О задержке из-за тревоги уже предупредили. */
        public boolean held;
        public boolean sent;
    }
}

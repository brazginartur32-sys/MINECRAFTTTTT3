package com.mavmavcat.domkredit.food;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

public final class Spoilage {
    public static final long DAY = 24000L;
    private static final String KEY = "dk_fresh";
    private static Map<Item, Spoilage.Life> table;

    private Spoilage() {
    }

    private static void put(Map<Item, Spoilage.Life> m, String id, double out, double fridge, double freezer) {
        Identifier key = id.contains(":") ? Identifier.parse(id) : Identifier.withDefaultNamespace(id);
        if (BuiltInRegistries.ITEM.containsKey(key)) {
            m.put(BuiltInRegistries.ITEM.getValue(key), new Spoilage.Life(out, fridge, freezer));
        }
    }

    private static Map<Item, Spoilage.Life> table() {
        if (table == null) {
            Map<Item, Spoilage.Life> m = new HashMap<>();
            put(m, "domkredit:rail_chips", 30.0, 40.0, 90.0);
            put(m, "domkredit:rail_water", 60.0, 90.0, 180.0);

            for (String meat : new String[]{"beef", "porkchop", "mutton", "chicken", "rabbit"}) {
                put(m, meat, 1.0, 4.0, 60.0);
            }

            for (String fish : new String[]{"cod", "salmon", "tropical_fish"}) {
                put(m, fish, 1.0, 2.0, 60.0);
            }

            for (String cooked : new String[]{
                "cooked_beef", "cooked_porkchop", "cooked_mutton", "cooked_chicken", "cooked_rabbit", "cooked_cod", "cooked_salmon"
            }) {
                put(m, cooked, 2.0, 5.0, 60.0);
            }

            for (String soup : new String[]{"mushroom_stew", "rabbit_stew", "beetroot_soup", "suspicious_stew"}) {
                put(m, soup, 1.0, 4.0, 30.0);
            }

            put(m, "bread", 4.0, 7.0, 30.0);
            put(m, "baked_potato", 2.0, 5.0, 30.0);
            put(m, "cake", 3.0, 7.0, 30.0);
            put(m, "pumpkin_pie", 3.0, 7.0, 30.0);
            put(m, "cookie", 20.0, 30.0, 60.0);
            put(m, "milk_bucket", 1.0, 5.0, 5.0);
            put(m, "egg", 10.0, 30.0, 30.0);
            put(m, "potato", 20.0, 30.0, 60.0);
            put(m, "carrot", 14.0, 30.0, 60.0);
            put(m, "beetroot", 14.0, 30.0, 60.0);
            put(m, "apple", 14.0, 30.0, 60.0);
            put(m, "melon_slice", 2.0, 5.0, 30.0);
            put(m, "sweet_berries", 4.0, 10.0, 60.0);
            put(m, "glow_berries", 4.0, 10.0, 60.0);
            put(m, "brown_mushroom", 4.0, 10.0, 30.0);
            put(m, "red_mushroom", 4.0, 10.0, 30.0);
            put(m, "kelp", 3.0, 7.0, 30.0);
            String fm = "refurbished_furniture:";
            put(m, fm + "cooked_meatlovers_pizza", 2.0, 5.0, 30.0);
            put(m, fm + "cooked_vegetable_pizza", 2.0, 5.0, 30.0);
            put(m, fm + "meatlovers_pizza_slice", 1.0, 4.0, 30.0);
            put(m, fm + "vegetable_pizza_slice", 1.0, 4.0, 30.0);
            put(m, fm + "raw_meatlovers_pizza", 1.0, 3.0, 30.0);
            put(m, fm + "raw_vegetable_pizza", 1.0, 3.0, 30.0);
            put(m, fm + "cheese_sandwich", 1.0, 3.0, 10.0);
            put(m, fm + "cheese_toastie", 1.0, 3.0, 10.0);
            put(m, fm + "sweet_berry_jam_toast", 1.0, 3.0, 10.0);
            put(m, fm + "glow_berry_jam_toast", 1.0, 3.0, 10.0);
            put(m, fm + "toast", 3.0, 5.0, 30.0);
            put(m, fm + "bread_slice", 3.0, 6.0, 30.0);
            put(m, fm + "cheese", 7.0, 30.0, 90.0);
            put(m, fm + "dough", 1.0, 4.0, 30.0);
            put(m, fm + "sweet_berry_jam", 60.0, 180.0, 180.0);
            put(m, fm + "glow_berry_jam", 60.0, 180.0, 180.0);
            put(m, fm + "wheat_flour", 60.0, 90.0, 90.0);
            table = m;
        }

        return table;
    }

    public static Spoilage.Life life(Item item) {
        return table().get(item);
    }

    private static CompoundTag data(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd != null && !cd.isEmpty()) {
            CompoundTag t = cd.copyTag();
            return t.contains("dk_fresh") ? t.getCompoundOrEmpty("dk_fresh") : null;
        } else {
            return null;
        }
    }

    public static long expires(ItemStack stack) {
        CompoundTag t = data(stack);
        return t == null ? -1L : t.getLongOr("exp", -1L);
    }

    private static long total(ItemStack stack) {
        CompoundTag t = data(stack);
        return t == null ? 0L : t.getLongOr("life", 0L);
    }

    public static boolean stamp(ItemStack stack, long now) {
        if (stack.isEmpty()) {
            return false;
        } else {
            Spoilage.Life l = life(stack.getItem());
            if (l != null && data(stack) == null) {
                long life = Math.round(l.outside() * 24000.0);
                long exp = Math.round((now + life) / 1000.0) * 1000L;
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                    CompoundTag t = new CompoundTag();
                    t.putLong("exp", exp);
                    t.putLong("life", life);
                    tag.put("dk_fresh", t);
                });
                return true;
            } else {
                return false;
            }
        }
    }

    public static void extend(ItemStack stack, long dt, boolean freezer) {
        Spoilage.Life l = life(stack.getItem());
        CompoundTag t = data(stack);
        if (l != null && t != null && dt > 0L) {
            double slow = freezer ? l.freezerSlow() : l.fridgeSlow();
            long add = Math.round(dt * (1.0 - 1.0 / slow));
            if (add > 0L) {
                long exp = t.getLongOr("exp", 0L) + add;
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                    CompoundTag n = tag.getCompoundOrEmpty("dk_fresh");
                    n.putLong("exp", exp);
                    tag.put("dk_fresh", n);
                });
            }
        }
    }

    public static Spoilage.State state(ItemStack stack, long now) {
        long exp = expires(stack);
        if (exp < 0L) {
            return null;
        }

        long left = exp - now;
        if (left <= 0L) {
            return Spoilage.State.SPOILED;
        }

        long life = Math.max(1L, total(stack));
        return left * 4L >= life && left >= 12000L ? Spoilage.State.FRESH : Spoilage.State.SOON;
    }

    public static String date(long tick) {
        long day = Math.floorDiv(tick, 24000L) + 1L;
        long t = Math.floorMod(tick, 24000L);
        long h = (t / 1000L + 6L) % 24L;
        long m = t % 1000L * 60L / 1000L;
        return "день " + day + ", " + String.format("%02d:%02d", h, m);
    }

    public static String left(long ticks) {
        if (ticks <= 0L) {
            return "0 ч";
        }

        long d = ticks / 24000L;
        long h = ticks % 24000L / 1000L;
        return d > 0L ? d + " дн. " + h + " ч" : Math.max(1L, h) + " ч";
    }

    public static void tooltip(ItemStack stack, long now, List<Component> lines) {
        Spoilage.Life l = life(stack.getItem());
        if (l == null) {
            if (stack.is(Items.ROTTEN_FLESH) && data(stack) != null) {
                lines.add(Component.literal("Испорчено — лучше выбросить").withStyle(ChatFormatting.RED));
            }
        } else {
            long exp = expires(stack);
            if (exp < 0L) {
                lines.add(Component.literal("Срок: " + days(l.outside()) + ", в холодильнике " + days(l.fridge())).withStyle(ChatFormatting.GRAY));
            } else {
                Spoilage.State st = state(stack, now);
                lines.add(
                    Component.literal("Годен до: " + date(exp))
                        .withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(st == Spoilage.State.SPOILED ? "" : " (ещё " + left(exp - now) + ")").withStyle(ChatFormatting.DARK_GRAY))
                );
                lines.add(Component.literal(st.title).withStyle(st.color));
                if (l.needsFridge() && st != Spoilage.State.SPOILED) {
                    lines.add(Component.literal("❄ Хранить в холодильнике: там хранится " + days(l.fridge())).withStyle(ChatFormatting.AQUA));
                }
            }
        }
    }

    public static String days(double d) {
        if (d < 1.0) {
            return Math.round(d * 24.0) + " ч";
        }

        long n = Math.round(d);
        return n + (n % 10L == 1L && n % 100L != 11L ? " день" : (n % 10L < 2L || n % 10L > 4L || n % 100L >= 12L && n % 100L <= 14L ? " дней" : " дня"));
    }

    public static ItemStack rot(ItemStack stack) {
        if (stack.is(Items.MILK_BUCKET)) {
            return new ItemStack(Items.BUCKET, stack.getCount());
        }

        ItemStack out = new ItemStack(Items.ROTTEN_FLESH, stack.getCount());
        out.set(
            DataComponents.CUSTOM_NAME,
            Component.literal("Испорчено: " + stack.getHoverName().getString()).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY))
        );
        CustomData.update(DataComponents.CUSTOM_DATA, out, tag -> tag.put("dk_fresh", new CompoundTag()));
        return out;
    }

    public record Life(double outside, double fridge, double freezer) {
        double fridgeSlow() {
            return Math.max(1.0, this.fridge / this.outside);
        }

        double freezerSlow() {
            return Math.max(1.0, this.freezer / this.outside);
        }

        public boolean needsFridge() {
            return this.fridge >= this.outside * 2.0;
        }
    }

    public enum State {
        FRESH("Свежий", ChatFormatting.GREEN),
        SOON("Скоро испортится", ChatFormatting.GOLD),
        SPOILED("Испорчен", ChatFormatting.RED);

        public final String title;
        public final ChatFormatting color;

        State(String title, ChatFormatting color) {
            this.title = title;
            this.color = color;
        }
    }
}

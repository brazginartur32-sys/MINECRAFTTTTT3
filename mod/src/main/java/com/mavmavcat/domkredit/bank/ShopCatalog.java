package com.mavmavcat.domkredit.bank;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments.Mutable;

public final class ShopCatalog {
    public static final List<ShopCatalog.Good> GOODS = List.of(
        new ShopCatalog.Good(
            "Набор новичка",
            "Железные кирка, меч и топор, 32 факела и 16 хлеба — чтобы пережить первую ночь.",
            0,
            18,
            Items.IRON_PICKAXE,
            s -> of(Items.IRON_PICKAXE, 1, Items.IRON_SWORD, 1, Items.IRON_AXE, 1, Items.TORCH, 32, Items.BREAD, 16)
        ),
        new ShopCatalog.Good(
            "Железная броня",
            "Шлем, нагрудник, поножи и ботинки из железа.",
            0,
            24,
            Items.IRON_CHESTPLATE,
            s -> of(Items.IRON_HELMET, 1, Items.IRON_CHESTPLATE, 1, Items.IRON_LEGGINGS, 1, Items.IRON_BOOTS, 1)
        ),
        new ShopCatalog.Good(
            "Фермер",
            "Мотыга, семена, морковь, картофель, костная мука и два ведра воды.",
            0,
            10,
            Items.IRON_HOE,
            s -> of(
                Items.IRON_HOE, 1, Items.WHEAT_SEEDS, 32, Items.CARROT, 16, Items.POTATO, 16, Items.BONE_MEAL, 16, Items.WATER_BUCKET, 1, Items.WATER_BUCKET, 1
            )
        ),
        new ShopCatalog.Good(
            "Уют в доме",
            "Кровать, 4 сундука, верстак, печь, 16 фонарей и цветы в горшках.",
            1,
            6,
            Items.RED_BED,
            s -> of(Items.RED_BED, 1, Items.CHEST, 4, Items.CRAFTING_TABLE, 1, Items.FURNACE, 1, Items.LANTERN, 16, Items.FLOWER_POT, 4, Items.POPPY, 4)
        ),
        new ShopCatalog.Good(
            "Стройматериалы",
            "256 каменных кирпичей, 256 дубовых досок и 64 стекла.",
            1,
            8,
            Items.BRICKS,
            s -> of(
                Items.STONE_BRICKS,
                64,
                Items.STONE_BRICKS,
                64,
                Items.STONE_BRICKS,
                64,
                Items.STONE_BRICKS,
                64,
                Items.OAK_PLANKS,
                64,
                Items.OAK_PLANKS,
                64,
                Items.OAK_PLANKS,
                64,
                Items.OAK_PLANKS,
                64,
                Items.GLASS,
                64
            )
        ),
        new ShopCatalog.Good(
            "Путешественник",
            "Седло, поводок, компас, часы, карта и 64 факела.",
            1,
            6,
            Items.COMPASS,
            s -> of(Items.SADDLE, 1, Items.LEAD, 2, Items.COMPASS, 1, Items.CLOCK, 1, Items.MAP, 1, Items.TORCH, 64)
        ),
        new ShopCatalog.Good(
            "Шахтёр PRO",
            "Алмазная кирка, 64 факела, 16 стейков и ведро воды.",
            2,
            5,
            Items.DIAMOND_PICKAXE,
            s -> of(Items.DIAMOND_PICKAXE, 1, Items.TORCH, 64, Items.COOKED_BEEF, 16, Items.WATER_BUCKET, 1)
        ),
        new ShopCatalog.Good(
            "Алмазная броня",
            "Полный комплект алмазной брони.",
            2,
            24,
            Items.DIAMOND_CHESTPLATE,
            s -> of(Items.DIAMOND_HELMET, 1, Items.DIAMOND_CHESTPLATE, 1, Items.DIAMOND_LEGGINGS, 1, Items.DIAMOND_BOOTS, 1)
        ),
        new ShopCatalog.Good(
            "Книга «Починка»",
            "Зачарованная книга Починки — инструменты чинятся опытом.",
            3,
            12,
            Items.ENCHANTED_BOOK,
            s -> List.of(book(s, Enchantments.MENDING, 1))
        ),
        new ShopCatalog.Good(
            "Тотем бессмертия", "Спасает от смерти один раз. Банку выгодно, чтобы вы жили.", 3, 20, Items.TOTEM_OF_UNDYING, s -> of(Items.TOTEM_OF_UNDYING, 1)
        )
    );
    /** Кредит деньгами: сколько кредо банк переводит на карту. */
    public static final int[] CASH_AMOUNTS = new int[]{100, 300, 700, 1500, 3000};

    private ShopCatalog() {
    }

    private static List<ItemStack> of(Object... pairs) {
        List<ItemStack> out = new ArrayList<>();

        for (int i = 0; i < pairs.length; i += 2) {
            out.add(new ItemStack((Item)pairs[i], (Integer)pairs[i + 1]));
        }

        return out;
    }

    private static ItemStack book(MinecraftServer server, ResourceKey<Enchantment> key, int level) {
        Holder<Enchantment> h = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
        ItemStack stack = new ItemStack(Items.ENCHANTED_BOOK);
        Mutable m = new Mutable(ItemEnchantments.EMPTY);
        m.set(h, level);
        stack.set(DataComponents.STORED_ENCHANTMENTS, m.toImmutable());
        return stack;
    }

    public static ShopCatalog.Good good(int i) {
        return GOODS.get(Math.max(0, Math.min(GOODS.size() - 1, i)));
    }

    public record Good(String title, String description, int currency, int price, Item icon, Function<MinecraftServer, List<ItemStack>> items) {
        /** Цена в каталоге записана в руде, продаём за кредо. */
        public Good {
            price *= BankService.COPPER_VALUE[currency];
            currency = Wallet.CUR;
        }
    }
}

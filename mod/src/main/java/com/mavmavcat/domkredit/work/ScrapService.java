package com.mavmavcat.domkredit.work;

import com.google.gson.JsonArray;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.house.HouseType;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ScrapService {
    public static final List<ScrapService.Lot> LOTS = List.of(
        new ScrapService.Lot(Items.DIRT, "Земля", 64, 4, 1),
        new ScrapService.Lot(Items.GRAVEL, "Гравий", 32, 4, 1),
        new ScrapService.Lot(Items.NETHERRACK, "Незерак", 64, 4, 1),
        new ScrapService.Lot(Items.COBBLESTONE, "Булыжник", 64, 4, 2),
        new ScrapService.Lot(Items.COBBLED_DEEPSLATE, "Глубинный булыжник", 64, 4, 2),
        new ScrapService.Lot(Items.ANDESITE, "Андезит", 64, 4, 2),
        new ScrapService.Lot(Items.DIORITE, "Диорит", 64, 4, 2),
        new ScrapService.Lot(Items.GRANITE, "Гранит", 64, 4, 2),
        new ScrapService.Lot(Items.TUFF, "Туф", 64, 4, 2),
        new ScrapService.Lot(Items.ROTTEN_FLESH, "Гнилая плоть", 16, 4, 1),
        new ScrapService.Lot(Items.FLINT, "Кремень", 8, 4, 1),
        new ScrapService.Lot(Items.BONE, "Кости", 8, 4, 1),
        new ScrapService.Lot(Items.STRING, "Нитки", 8, 4, 1),
        new ScrapService.Lot(Items.SPIDER_EYE, "Паучьи глаза", 4, 4, 1),
        new ScrapService.Lot(Items.RAW_COPPER, "Сырая медь", 2, 4, 1),
        new ScrapService.Lot(Items.COAL, "Уголь", 16, 0, 1),
        new ScrapService.Lot(Items.GUNPOWDER, "Порох", 8, 0, 1),
        new ScrapService.Lot(Items.RAW_IRON, "Сырое железо", 3, 0, 1),
        new ScrapService.Lot(Items.REDSTONE, "Редстоун", 32, 1, 1),
        new ScrapService.Lot(Items.LAPIS_LAZULI, "Лазурит", 24, 1, 1),
        new ScrapService.Lot(Items.QUARTZ, "Кварц", 16, 1, 1),
        new ScrapService.Lot(Items.AMETHYST_SHARD, "Осколки аметиста", 12, 1, 1),
        new ScrapService.Lot(Items.RAW_GOLD, "Сырое золото", 3, 1, 1)
    );
    private static final int[] ORDER = new int[]{4, 0, 1};

    private ScrapService() {
    }

    public static String sell(ServerPlayer p, int index) {
        int[] earned = new int[5];
        int sold = 0;

        for (int i = 0; i < LOTS.size(); i++) {
            if (index < 0 || i == index) {
                ScrapService.Lot lot = LOTS.get(i);
                int batches = BankService.count(p, lot.item()) / lot.per();
                if (batches > 0) {
                    BankService.take(p, lot.item(), batches * lot.per());
                    earned[lot.currency()] += batches * lot.amount();
                    sold += batches * lot.per();
                }
            }
        }

        if (sold != 0) {
            StringBuilder sb = new StringBuilder();

            for (int c : ORDER) {
                if (earned[c] > 0) {
                    BankService.give(p, new ItemStack(HouseType.currencyItem(c), earned[c]));
                    if (!sb.isEmpty()) {
                        sb.append(" + ");
                    }

                    sb.append(earned[c]).append(c == 4 ? " меди" : (c == 0 ? " железа" : " золота"));
                }
            }

            p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.4F, 1.6F);
            p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.0F);
            ModChat.send(
                p,
                Component.literal("[Вторсырьё] ")
                    .withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD)
                    .append(
                        Component.literal("Принято " + sold + " шт. Выплачено: " + sb + ".").withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE))
                    )
            );
            return "Сдано " + sold + " шт. Получено: " + sb + ".";
        } else if (index >= 0) {
            ScrapService.Lot lot = LOTS.get(Math.min(index, LOTS.size() - 1));
            return "Принимаем партиями по " + lot.per() + " шт. — у вас " + BankService.count(p, lot.item()) + ".";
        } else {
            return "Нечего сдавать: хлам принимаем партиями (например, 64 булыжника).";
        }
    }

    public static JsonArray json(ServerPlayer p) {
        JsonArray a = new JsonArray();

        for (ScrapService.Lot lot : LOTS) {
            a.add(BankService.count(p, lot.item()));
        }

        return a;
    }

    public record Lot(Item item, String title, int per, int currency, int amount) {
    }
}

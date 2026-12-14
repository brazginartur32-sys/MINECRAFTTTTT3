package com.mavmavcat.domkredit.bank;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.house.HouseType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

public final class OreExchange {
    public static final int FEE_PCT = 3;

    private OreExchange() {
    }

    public static int quote(int from, int to, int amount) {
        if (valid(from) && valid(to) && from != to && amount > 0) {
            long copper = (long)amount * BankService.COPPER_VALUE[from];
            long after = copper * 97L / 100L;
            return (int)(after / BankService.COPPER_VALUE[to]);
        } else {
            return 0;
        }
    }

    public static int minimum(int from, int to) {
        for (int n = 1; n <= 4096; n++) {
            if (quote(from, to, n) >= 1) {
                return n;
            }
        }

        return Integer.MAX_VALUE;
    }

    private static boolean valid(int ore) {
        return ore >= 0 && ore < BankService.COPPER_VALUE.length;
    }

    public static String swap(ServerPlayer p, int from, int to, int amount) {
        if (!valid(from) || !valid(to) || from == to) {
            return "Выберите две разные руды.";
        }

        if (amount <= 0) {
            return "Сколько меняем?";
        }

        int have = BankService.count(p, HouseType.currencyItem(from));
        if (have < amount) {
            return "Не хватает: нужно " + BankService.money(amount, from) + ", у вас " + have + ".";
        }

        int got = quote(from, to, amount);
        if (got < 1) {
            return "Слишком мало для обмена: минимум " + BankService.money(minimum(from, to), from) + ".";
        }

        BankService.take(p, HouseType.currencyItem(from), amount);
        ItemStack out = new ItemStack(HouseType.currencyItem(to), got);

        while (!out.isEmpty()) {
            BankService.give(p, out.split(out.getMaxStackSize()));
        }

        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.3F);
        String msg = "Обмен: " + BankService.money(amount, from) + " → " + BankService.money(got, to) + " (комиссия 3%).";
        ModChat.send(p, BankService.bank(msg));
        return msg;
    }
}

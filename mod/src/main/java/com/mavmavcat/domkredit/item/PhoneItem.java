package com.mavmavcat.domkredit.item;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.power.Battery;
import com.mavmavcat.domkredit.power.PhonePower;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public class PhoneItem extends Item {
    public PhoneItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            if (PhonePower.deadInHand(sp, hand)) {
                sp.displayClientMessage(
                    Component.literal("Телефон разрядился. Зарядите его: зарядка в розетке дома или повербанк с кабелем.").withStyle(ChatFormatting.RED), true
                );
                return InteractionResult.SUCCESS;
            }

            level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6F, 1.6F);
            BankService.sync(sp, true, null);
        }

        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return Battery.get(stack) < 100000;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * Battery.fraction(stack));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return Mth.hsvToRgb(Math.max(0.0F, Battery.fraction(stack)) / 3.0F, 1.0F, 1.0F);
    }
}

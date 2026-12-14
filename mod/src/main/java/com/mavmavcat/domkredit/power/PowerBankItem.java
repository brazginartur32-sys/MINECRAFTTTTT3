package com.mavmavcat.domkredit.power;

import com.mavmavcat.domkredit.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public class PowerBankItem extends Item {
    public PowerBankItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack bank = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResult.SUCCESS;
        } else if (Battery.cable(bank)) {
            Battery.setCable(bank, false);
            ItemStack cable = new ItemStack(ModItems.CABLE);
            if (!sp.getInventory().add(cable)) {
                sp.drop(cable, false);
            }

            level.playSound(null, sp.blockPosition(), SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.PLAYERS, 0.7F, 1.3F);
            say(sp, "Кабель отключён от повербанка.", false);
            return InteractionResult.SUCCESS;
        } else {
            Inventory inv = sp.getInventory();
            int slot = -1;

            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (inv.getItem(i).is(ModItems.CABLE)) {
                    slot = i;
                    break;
                }
            }

            if (slot < 0) {
                say(sp, "Нужен кабель для повербанка — он продаётся в «Для дома» → «Электроника».", true);
                return InteractionResult.SUCCESS;
            } else {
                inv.getItem(slot).shrink(1);
                Battery.setCable(bank, true);
                level.playSound(null, sp.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.7F, 1.3F);
                say(sp, connectedText(sp, bank), false);
                return InteractionResult.SUCCESS;
            }
        }
    }

    private static String connectedText(ServerPlayer p, ItemStack bank) {
        if (Battery.get(bank) <= 0) {
            return "Кабель подключён, но повербанк разряжен — зарядите его в розетке.";
        } else {
            ItemStack phone = PhonePower.mainPhone(p);
            if (phone.isEmpty()) {
                return "Кабель подключён. Телефон в инвентаре будет заряжаться от повербанка.";
            } else {
                return Battery.get(phone) >= 100000
                    ? "Кабель подключён. Телефон уже заряжен на 100%."
                    : "Повербанк подключён к телефону: "
                        + Battery.percent(phone)
                        + "%, до полного ≈ "
                        + Battery.eta(Battery.ticksFromBank(phone, bank))
                        + ". Телефоном можно пользоваться.";
            }
        }
    }

    private static void say(ServerPlayer p, String text, boolean warn) {
        p.displayClientMessage(Component.literal(text).withStyle(warn ? ChatFormatting.RED : ChatFormatting.WHITE), true);
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack bank, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (!slot.allowModification(player)) {
            return false;
        } else if (other.is(ModItems.CABLE) && !Battery.cable(bank)) {
            other.shrink(1);
            Battery.setCable(bank, true);
            player.playSound(SoundEvents.BUNDLE_INSERT, 0.7F, 1.3F);
            return true;
        } else if (action == ClickAction.SECONDARY && other.isEmpty() && Battery.cable(bank)) {
            Battery.setCable(bank, false);
            access.set(new ItemStack(ModItems.CABLE));
            player.playSound(SoundEvents.BUNDLE_REMOVE_ONE, 0.7F, 1.3F);
            return true;
        } else {
            return false;
        }
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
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

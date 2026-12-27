package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.food.Spoilage;
import com.mavmavcat.domkredit.power.Battery;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public final class RailGoods {
    public static final int[] PRICE = new int[]{3, 2, 6, 4};
    public static final String[] NAMES = new String[]{"Чипсы «Хрустим»", "Вода «Родник»", "Батарейки", "«Чудо-клей»"};

    private RailGoods() {
    }

    public static Item item(int i) {
        return switch (i) {
            case 0 -> ModItems.RAIL_CHIPS;
            case 1 -> ModItems.RAIL_WATER;
            case 2 -> ModItems.RAIL_BATTERY;
            default -> ModItems.RAIL_GLUE;
        };
    }

    public static String buy(ServerPlayer p, int i) {
        if (i < 0 || i >= PRICE.length) {
            return "Нет такого товара.";
        }

        if (!RailNpcs.vendorNear(p)) {
            return "Продавца рядом нет.";
        }

        String why = RailTickets.pay(p, PRICE[i], "буфет в поезде");
        if (why != null) {
            return why;
        }

        ItemStack stack = new ItemStack(item(i));
        Spoilage.stamp(stack, com.mavmavcat.domkredit.bank.BankService.now(p.level().getServer()));
        BankService.give(p, stack);
        ModChat.send(
            p,
            Component.literal("[Продавец] ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal("Держите: " + NAMES[i] + ". Хорошей дороги!").withStyle(ChatFormatting.WHITE))
        );
        return null;
    }

    public static class BatteryItem extends Item {
        public BatteryItem(Properties props) {
            super(props);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer sp) {
                for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
                    ItemStack s = sp.getInventory().getItem(i);
                    if (Battery.isPhone(s)) {
                        int before = Battery.percent(s);
                        if (before >= 100) {
                            sp.displayClientMessage(Component.literal("Телефон и так заряжен."), true);
                            return InteractionResult.FAIL;
                        }

                        Battery.set(s, Battery.get(s) + 30000);
                        player.getItemInHand(hand).shrink(1);
                        level.playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6F, 1.4F);
                        sp.displayClientMessage(Component.literal("Батарейки вставлены: заряд " + before + "% → " + Battery.percent(s) + "%."), true);
                        return InteractionResult.CONSUME;
                    }
                }

                sp.displayClientMessage(Component.literal("Нет телефона, который можно подзарядить."), true);
                return InteractionResult.FAIL;
            } else {
                return InteractionResult.SUCCESS;
            }
        }
    }

    public static class GlueItem extends Item {
        public GlueItem(Properties props) {
            super(props);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer sp) {
                ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                if (!other.isEmpty() && other.isDamageableItem() && other.getDamageValue() != 0) {
                    other.setDamageValue(Math.max(0, other.getDamageValue() - other.getMaxDamage() / 4));
                    player.getItemInHand(hand).shrink(1);
                    level.playSound(null, player.blockPosition(), SoundEvents.SLIME_BLOCK_PLACE, SoundSource.PLAYERS, 0.7F, 1.2F);
                    sp.displayClientMessage(Component.literal("Склеено! Держится… пока."), true);
                    return InteractionResult.CONSUME;
                } else {
                    sp.displayClientMessage(Component.literal("Возьмите во вторую руку то, что нужно склеить (инструмент, броню)."), true);
                    return InteractionResult.FAIL;
                }
            } else {
                return InteractionResult.SUCCESS;
            }
        }
    }
}

package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.food.FoodService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public class CourierEntity extends ModNpc {
    public static final String[] NAMES = new String[]{"Василий", "Петро", "Оксана", "Дмитрий", "Ирина", "Назар", "Максим", "Соня"};
    private int orderId = -1;
    private boolean arrived;
    private int waitTicks;
    private int talkCooldown;

    public CourierEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BREAD));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    public void setup(int orderId, String name) {
        this.orderId = orderId;
        this.personName = name;
        this.setCustomName(Component.literal("Курьер " + name).withStyle(ChatFormatting.GOLD));
        this.setCustomNameVisible(true);
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal("Курьер " + this.personName).withStyle(ChatFormatting.GOLD);
    }

    @Override
    protected double walkSpeed() {
        return 1.25;
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
        FoodService.Order order = FoodService.order(p.getUUID());
        if (order == null || order.id != this.orderId) {
            this.leave(20);
        } else if (this.isNear(p) && !this.arrived) {
            this.arrived = true;
            if (order.prepaid) {
                FoodService.deliver(p, order);
                this.say(p, "Ваш заказ из «Смачної доставки»! Всё горячее. Приятного аппетита!");
                this.level().playSound(null, this.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.1F);
                this.leave(60);
            } else {
                this.say(p, "Доставка! С вас " + com.mavmavcat.domkredit.bank.Wallet.text(p, order.total) + ". Нажмите на меня, чтобы оплатить.");
                this.talkCooldown = 300;
            }
        } else {
            if (this.arrived && !order.prepaid) {
                this.waitTicks++;
                if (--this.talkCooldown <= 0) {
                    this.say(p, "Я всё ещё жду оплату: " + com.mavmavcat.domkredit.bank.Wallet.text(p, order.total) + ". Еда остывает!");
                    this.talkCooldown = 400;
                }

                if (this.waitTicks > 1800) {
                    this.say(p, "Ну как хотите. Заказ отменён, увожу обратно.");
                    FoodService.cancel(p.getUUID());
                    this.leave(30);
                }
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp && sp.getUUID().equals(this.target)) {
            FoodService.Order order = FoodService.order(sp.getUUID());
            if (order != null && order.id == this.orderId) {
                if (order.prepaid) {
                    FoodService.deliver(sp, order);
                    this.say(sp, "Держите, приятного аппетита!");
                    this.leave(40);
                } else if (FoodService.payOnDelivery(sp, order)) {
                    this.say(sp, "Спасибо! Оплата получена. Приятного аппетита!");
                    this.level().playSound(null, this.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.1F);
                    this.leave(40);
                } else {
                    this.say(sp, "Не хватает денег: нужно " + com.mavmavcat.domkredit.bank.Wallet.text(sp, order.total) + ". Подожду немного.");
                }

                return InteractionResult.SUCCESS;
            } else {
                return InteractionResult.SUCCESS;
            }
        } else {
            return super.mobInteract(player, hand);
        }
    }
}

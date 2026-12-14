package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.shop.FurnitureService;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public class MoverEntity extends ModNpc {
    public static final String[] NAMES = new String[]{"Богдан", "Тарас", "Степан", "Олег", "Роман", "Игорь", "Микола", "Артём"};
    private int[] orders = new int[0];
    private boolean arrived;

    public MoverEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        Identifier box = Identifier.fromNamespaceAndPath("refurbished_furniture", "package");
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.containsKey(box) ? BuiltInRegistries.ITEM.getValue(box) : Items.BARREL));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    public void setup(int[] orders, String name) {
        this.orders = (int[])orders.clone();
        this.personName = name;
        this.setCustomName(Component.literal("Грузчик " + name).withStyle(ChatFormatting.DARK_AQUA));
        this.setCustomNameVisible(true);
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal("Грузчик " + this.personName).withStyle(ChatFormatting.DARK_AQUA);
    }

    @Override
    protected double walkSpeed() {
        return 1.2;
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
        if (!this.arrived) {
            if (!FurnitureService.waiting(p.getUUID(), this.orders)) {
                this.leave(20);
            } else {
                if (this.isNear(p) && p.isAlive()) {
                    this.arrived = true;
                    List<String> titles = FurnitureService.deliver(p, this.orders);
                    this.say(p, "Доставка «Для дома»! Привезли: " + String.join(", ", titles) + ". Всё у вас в инвентаре — расставляйте на здоровье!");
                    this.level().playSound(null, this.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 0.9F);
                    this.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0F, 0.8F);
                    this.leave(60);
                }
            }
        }
    }
}

package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.law.LawService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public class GuardEntity extends ModNpc {
    public GuardEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        this.setInvulnerable(true);
    }

    public void setup(String name) {
        this.personName = name;
        this.setCustomName(Component.literal("Охранник " + name).withStyle(ChatFormatting.DARK_GRAY));
        this.setCustomNameVisible(true);
    }

    @Override
    protected boolean follows() {
        return false;
    }

    @Override
    protected void idleTick() {
        if (this.tickCount % 700 == 350) {
            LawService.guardTalk(this);
        }
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal("Охранник " + this.personName).withStyle(ChatFormatting.DARK_GRAY);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }
}

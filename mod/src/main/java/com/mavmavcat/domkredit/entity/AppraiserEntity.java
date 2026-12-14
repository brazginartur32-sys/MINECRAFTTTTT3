package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.work.SaleService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public class AppraiserEntity extends ModNpc {
    public static final String[] NAMES = new String[]{"Аркадий Борисович", "Инна Сергеевна", "Виктор Палыч", "Тамара Олеговна"};
    private static final String[] SMALL_TALK = new String[]{
        "Так, фундамент крепкий... Крыша без дыр. Уже неплохо.",
        "Район хороший, соседей-криперов не видно. Плюс к цене.",
        "Сколько тут комнат? Ага, записываю.",
        "Вид из окна — это отдельная строка в оценке, между прочим.",
        "Мебель остаётся? Покупатели такое любят.",
        "Щели в стенах есть? Сейчас посмотрим... Вроде нет.",
        "Не волнуйтесь, оценка честная. Почти как в банке."
    };
    private int houseId = -1;
    private boolean done;
    private int talkCooldown = 50;
    private int workTicks;

    public AppraiserEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WRITABLE_BOOK));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    public void setup(int houseId, String name) {
        this.houseId = houseId;
        this.personName = name;
        this.setCustomName(Component.literal("Оценщик " + name).withStyle(ChatFormatting.GOLD));
        this.setCustomNameVisible(true);
    }

    public int houseId() {
        return this.houseId;
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal("Оценщик " + this.personName).withStyle(ChatFormatting.GOLD);
    }

    @Override
    protected double stopDistance() {
        return 3.0;
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
        if (!this.done) {
            if (this.isNear(p) || this.workTicks > 0 && dist < 8.0) {
                this.workTicks++;
                if (this.workTicks == 1) {
                    this.say(p, "Добрый день! Агентство недвижимости «Ключ». Пришёл оценить ваш дом для продажи.");
                }

                if (--this.talkCooldown <= 0 && this.workTicks < 160) {
                    this.say(p, SMALL_TALK[this.random.nextInt(SMALL_TALK.length)]);
                    this.talkCooldown = 70;
                }

                if (this.workTicks >= 160) {
                    this.done = true;
                    this.say(p, SaleService.finishAppraisal(p, this.houseId));
                    this.leave(80);
                }
            }
        }
    }
}

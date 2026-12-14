package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.diia.DiiaService;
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

public class InspectorEntity extends ModNpc {
    public static final String[] NAMES = new String[]{"Микола Петрович", "Галина Іванівна", "Олег Степанович", "Людмила Василівна"};
    private static final String[] SMALL_TALK = new String[]{
        "Так-так... двері є, вікна є. Дах не тече?",
        "Покажіть, будь ласка, технічний паспорт. А, він в Дії. Зручно!",
        "Скільки квадратних блоків? Я все одно перевірю сам.",
        "А де протипожежний вогнегасник? Жартую, у вас костер у трубі — це правильно.",
        "Не хвилюйтеся, це стандартна процедура. Займе всього кілька хвилин.",
        "Печатка є, ручка є... Протокол — теж є."
    };
    private int recordId = -1;
    private boolean inspection = true;
    private boolean done;
    private int talkCooldown = 60;
    private int workTicks;

    public InspectorEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WRITABLE_BOOK));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    public void setup(int recordId, boolean inspection, String name) {
        this.recordId = recordId;
        this.inspection = inspection;
        this.personName = name;
        this.setCustomName(Component.literal("Інспектор " + name).withStyle(ChatFormatting.AQUA));
        this.setCustomNameVisible(true);
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal("Інспектор " + this.personName).withStyle(ChatFormatting.AQUA);
    }

    @Override
    protected double stopDistance() {
        return 3.0;
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
        if (!this.done) {
            if (this.isNear(p) || this.workTicks > 0 && dist < 6.0) {
                this.workTicks++;
                if (this.workTicks == 1) {
                    this.say(
                        p,
                        this.inspection
                            ? "Добрий день! Інспекція з питань реєстрації житла. Проводжу огляд вашого будинку."
                            : "Добрий день. Виявлено самовільне будівництво без реєстрації. Складаю протокол."
                    );
                }

                if (--this.talkCooldown <= 0 && this.workTicks < 200) {
                    this.say(p, SMALL_TALK[this.random.nextInt(SMALL_TALK.length)]);
                    this.talkCooldown = 120;
                }

                if (this.workTicks >= 200) {
                    this.done = true;
                    String verdict = this.inspection ? DiiaService.finishInspection(p, this.recordId) : DiiaService.finishProtocol(p, this.recordId);
                    this.say(p, verdict);
                    this.leave(80);
                }
            }
        }
    }
}

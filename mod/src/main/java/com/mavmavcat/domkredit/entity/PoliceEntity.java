package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.law.LawService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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

public class PoliceEntity extends ModNpc {
    public static final String[] NAMES = new String[]{"Петренко", "Коваль", "Сидоренко", "Мельник", "Бондар", "Кравчук"};
    private static final String[] SPOTTED = new String[]{"Полиция! Стоять на месте!", "Гражданин, остановитесь! Полиция.", "Вот вы где. Не двигайтесь!"};
    private static final String[] CHASE = new String[]{"Бежать бесполезно!", "Стоять, кому говорю!", "Далеко не уйдёте!", "Не усложняйте себе жизнь!"};
    private boolean spotted;
    private int talkCooldown;
    private int lastChase = -1;
    private double lastDist = Double.MAX_VALUE;
    private int noProgress;
    /** Бежит за нарушителем (а не просто подходит). */
    public boolean chasing;

    public PoliceEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    public void setup(String name) {
        this.personName = name;
        this.setCustomName(Component.literal("Участковый " + name).withStyle(ChatFormatting.BLUE));
        this.setCustomNameVisible(true);
    }

    /** Чей это наряд. */
    public void after(ServerPlayer p) {
        this.target = p.getUUID();
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal("Участковый " + this.personName).withStyle(ChatFormatting.BLUE);
    }

    @Override
    protected double walkSpeed() {
        return this.chasing ? 1.45 : 1.25;
    }

    @Override
    protected double stopDistance() {
        return this.chasing ? 1.0 : 2.5;
    }

    @Override
    protected boolean catchesUp() {
        return false;
    }

    private String pick(String[] lines) {
        return lines[this.getRandom().nextInt(lines.length)];
    }

    /** Крикнуть вслед; реже раза в 8 секунд. */
    public void shout(ServerPlayer p) {
        if (this.talkCooldown <= 0) {
            int i;
            do {
                i = this.getRandom().nextInt(CHASE.length);
            } while (i == this.lastChase);

            this.lastChase = i;
            this.say(p, CHASE[i]);
            this.talkCooldown = 160;
        }
    }

    public void order(ServerPlayer p) {
        this.spotted = true;
        this.talkCooldown = 100;
        this.say(p, this.pick(SPOTTED) + " Руки за голову!");
    }

    public void calmed(ServerPlayer p) {
        if (this.spotted) {
            this.say(p, "Вопрос закрыт. Всего доброго.");
        }
    }

    public void away() {
        this.vanish();
    }

    /** Погоней и задержанием управляет Patrol; здесь — только чтобы не застрял за забором. */
    @Override
    protected void serverTick(ServerPlayer p, double dist) {
        this.talkCooldown--;
        if (this.isPassenger() || this.tickCount % 20 != 0) {
            return;
        }

        boolean closer = dist < this.lastDist - 0.6;
        this.lastDist = dist;
        this.noProgress = closer || dist < 4.0 && this.hasLineOfSight(p) ? 0 : this.noProgress + 20;
        if (this.noProgress >= 100 && dist < 40.0) {
            this.noProgress = 0;
            BlockPos spot = sightSpot((ServerLevel)this.level(), p);
            this.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
            this.getNavigation().stop();
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (!this.isPuppet() && source.getEntity() instanceof ServerPlayer sp && sp.getUUID().equals(this.target)) {
            LawService.hitCop(sp, this);
        }

        return false;
    }
}

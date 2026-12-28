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
    /** Полиция Штайнбурга: своя форма и свои фамилии. */
    public static final String[] ABROAD = new String[]{"Клаус", "Шустер", "Келлер", "Бауэр", "Фогель", "Рихтер"};
    public static final String[] SQUAD = new String[]{"«Гроза»", "«Штиль»", "«Ветер»", "«Туман»", "«Гранит»"};
    /** Кто есть кто в PersonRenderer: наш участковый, группа захвата, полицейский Штайнбурга. */
    public static final int CITY = 0;
    public static final int RIOT = 25;
    public static final int POLIZEI = 26;
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> SKIN = net.minecraft.network.syncher.SynchedEntityData.defineId(PoliceEntity.class, net.minecraft.network.syncher.EntityDataSerializers.INT);
    private boolean spotted;
    private int talkCooldown;
    private double lastDist = Double.MAX_VALUE;
    private int noProgress;
    /** Бежит за нарушителем (а не просто подходит). */
    public boolean chasing;

    public PoliceEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SKIN, CITY);
    }

    public int skin() {
        return this.entityData.get(SKIN);
    }

    public void setup(String name) {
        this.setup("Участковый", name, CITY);
    }

    public void setup(String rank, String name, int skin) {
        this.personName = rank + " " + name;
        this.entityData.set(SKIN, skin);
        this.setCustomName(Component.literal(this.personName).withStyle(this.color()));
        this.setCustomNameVisible(true);
        if (skin == RIOT) {
            this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            this.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        }
    }

    private ChatFormatting color() {
        return this.skin() == RIOT ? ChatFormatting.DARK_AQUA : this.skin() == POLIZEI ? ChatFormatting.DARK_GREEN : ChatFormatting.BLUE;
    }

    /** Полицейский другой страны: к нашему участку отношения не имеет. */
    public boolean foreign() {
        return this.skin() == POLIZEI;
    }

    /** Чей это наряд. */
    public void after(ServerPlayer p) {
        this.target = p.getUUID();
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal(this.personName).withStyle(this.color());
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

    /** Пеший наряд ещё ни за кем не идёт: его ведёт Beat. */
    @Override
    protected boolean follows() {
        return this.target != null;
    }

    /** Больше ни за кем не идёт. */
    public void idle() {
        this.target = null;
        this.chasing = false;
        this.getNavigation().stop();
    }

    /** Крикнуть вслед; реже раза в 8 секунд. */
    public void shout(ServerPlayer p) {
        if (this.talkCooldown <= 0) {
            this.say(p, com.mavmavcat.domkredit.law.Lines.pick(p, this.foreign() ? "polizei.shout" : "cop.shout"));
            this.talkCooldown = 160;
        }
    }

    /** danger — Crime.danger: с мелочью разговаривают, тяжёлым командуют. */
    public void order(ServerPlayer p, int danger) {
        this.spotted = true;
        this.talkCooldown = 100;
        this.say(p, com.mavmavcat.domkredit.law.Lines.pick(p, this.foreign() ? "polizei.order" : danger <= 0 ? "cop.order.soft" : danger >= 3 ? "cop.order.hard" : LawService.runaway(p) ? "cop.order.run" : "cop.order"));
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
        if (!this.isPuppet() && source.getEntity() instanceof ServerPlayer sp) {
            LawService.hitCop(sp, this);
        }

        return false;
    }
}

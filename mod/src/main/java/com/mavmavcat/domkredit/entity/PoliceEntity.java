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
import net.minecraft.world.phys.Vec3;

public class PoliceEntity extends ModNpc {
    public static final String[] NAMES = new String[]{"Петренко", "Коваль", "Сидоренко", "Мельник", "Бондар", "Кравчук"};
    private static final String[] SPOTTED = new String[]{"Полиция! Стоять на месте!", "Гражданин, остановитесь! Полиция.", "Вот вы где. Не двигайтесь!"};
    private static final String[] CHASE = new String[]{"Бежать бесполезно!", "Стоять, кому говорю!", "Далеко не уйдёте!", "Не усложняйте себе жизнь!"};
    private static final String[] ARREST = new String[]{
        "Гражданин, вы задержаны. Пройдёмте.", "Всё, набегались. Вы задержаны.", "Руки за спину. Вы задержаны до выяснения."
    };
    private boolean done;
    private boolean spotted;
    private int talkCooldown;
    private int lastChase = -1;
    private Vec3 lastPlayerPos;
    private int fleeTicks;
    private double lastDist = Double.MAX_VALUE;
    private int noProgress;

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

    @Override
    protected MutableComponent speakerName() {
        return Component.literal("Участковый " + this.personName).withStyle(ChatFormatting.BLUE);
    }

    @Override
    protected double walkSpeed() {
        return 1.25;
    }

    @Override
    protected boolean catchesUp() {
        return false;
    }

    private String pick(String[] lines) {
        return lines[this.getRandom().nextInt(lines.length)];
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
        if (!this.done) {
            if (LawService.jailed(p) || !LawService.wanted(p)) {
                this.done = true;
                if (!LawService.jailed(p) && this.spotted) {
                    this.say(p, "Вопрос закрыт. Всего доброго.");
                }

                this.leave(20);
            } else if (this.isNear(p)) {
                this.done = true;
                this.say(p, this.pick(ARREST));
                LawService.arrest(p);
                this.leave(10);
            } else {
                if (this.tickCount % 20 == 0) {
                    Vec3 pos = p.position();
                    double moved = this.lastPlayerPos == null ? 0.0 : Math.hypot(pos.x - this.lastPlayerPos.x, pos.z - this.lastPlayerPos.z);
                    this.lastPlayerPos = pos;
                    this.fleeTicks = moved > 3.5 ? this.fleeTicks + 20 : Math.max(0, this.fleeTicks - 40);
                    boolean closer = dist < this.lastDist - 0.6;
                    this.lastDist = dist;
                    this.noProgress = closer ? 0 : this.noProgress + 20;
                    if (this.fleeTicks == 0 && this.noProgress >= 80) {
                        this.noProgress = 0;
                        BlockPos spot = sightSpot((ServerLevel)this.level(), p);
                        this.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
                        this.getNavigation().stop();
                        return;
                    }
                }

                if ((!(dist > 40.0) || this.hasLineOfSight(p)) && this.tickCount <= 2400) {
                    if (--this.talkCooldown <= 0 && !(dist > 24.0) && this.hasLineOfSight(p)) {
                        if (!this.spotted) {
                            this.spotted = true;
                            this.say(p, this.pick(SPOTTED));
                            this.talkCooldown = 300;
                        } else if (this.fleeTicks > 0) {
                            int i;
                            do {
                                i = this.getRandom().nextInt(CHASE.length);
                            } while (i == this.lastChase);

                            this.lastChase = i;
                            this.say(p, CHASE[i]);
                            this.talkCooldown = 300;
                        }
                    }
                } else {
                    this.done = true;
                    LawService.escaped(p);
                    this.vanish();
                }
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (!this.done && source.getEntity() instanceof ServerPlayer sp && sp.getUUID().equals(this.target) && LawService.resist(sp)) {
            this.say(sp, "Сопротивление полиции? Срок будет больше.");
        }

        return false;
    }
}

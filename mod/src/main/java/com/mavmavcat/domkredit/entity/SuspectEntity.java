package com.mavmavcat.domkredit.entity;

import com.mavmavcat.domkredit.law.PoliceHouse;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Подозреваемый: замечает дружинника и убегает, выдыхается, отбивается от захвата. Поймать — коснуться его три раза. */
public class SuspectEntity extends ModNpc {
    private static final String[] RUN = new String[]{"Ой, полиция!", "Не догоните!", "Это не я!", "Я просто гулял!", "Чёрт, спалили…"};
    private static final String[] BREATH = new String[]{"Фух… дайте отдышаться…", "Всё, бок колет…", "Ну зачем я курил…"};
    private static final String[] CAUGHT = new String[]{"Ладно, ладно, сдаюсь!", "Ваша взяла. Поехали.", "Эх, а такой план был…"};
    private int strength = 3;
    private int grabCooldown;
    private int runTicks;
    private int restTicks;
    private boolean spotted;
    private boolean done;

    public SuspectEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public void setup(ServerPlayer hunter, String name) {
        this.target = hunter.getUUID();
        this.personName = name;
        this.setCustomName(Component.literal(name).withStyle(ChatFormatting.RED));
        this.setCustomNameVisible(true);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new net.minecraft.world.entity.ai.goal.FloatGoal(this));
        this.goalSelector.addGoal(1, new net.minecraft.world.entity.ai.goal.OpenDoorGoal(this, true));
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
        if (this.done) {
            return;
        }

        this.grabCooldown = Math.max(0, this.grabCooldown - 1);
        if (!PoliceHouse.hunts(p)) {
            this.done = true;
            this.leave(1);
            return;
        }

        if (!this.spotted) {
            if (dist < 13.0 && this.hasLineOfSight(p) || dist < 6.0) {
                this.spotted = true;
                this.say(p, this.pick(RUN));
            } else if (this.tickCount % 80 == 0) {
                Vec3 v = DefaultRandomPos.getPos(this, 6, 3);
                if (v != null) {
                    this.getNavigation().moveTo(v.x, v.y, v.z, 0.7);
                }
            }

            return;
        }

        if (this.restTicks > 0) {
            this.restTicks--;
            this.getNavigation().stop();
            if (this.restTicks % 10 == 0) {
                ((ServerLevel)this.level()).sendParticles(ParticleTypes.SPLASH, this.getX(), this.getY() + 1.7, this.getZ(), 4, 0.2, 0.1, 0.2, 0.0);
            }

            return;
        }

        this.runTicks++;
        if (this.runTicks > 140 + this.strength * 40) {
            // бежал, бежал — и выдохся
            this.runTicks = 0;
            this.restTicks = 60;
            this.say(p, this.pick(BREATH));
            return;
        }

        if (this.runTicks % 8 == 1 || this.getNavigation().isDone()) {
            Vec3 v = DefaultRandomPos.getPosAway(this, 14, 6, p.position());
            if (v != null) {
                this.getNavigation().moveTo(v.x, v.y, v.z, dist < 6.0 ? 1.45 : 1.25);
            }
        }
    }

    private void grab(ServerPlayer p) {
        if (this.done || this.grabCooldown > 0 || !p.getUUID().equals(this.target)) {
            return;
        }

        this.spotted = true;
        this.grabCooldown = 12;
        this.strength--;
        this.level().playSound(null, this.blockPosition(), SoundEvents.ARMOR_EQUIP_CHAIN.value(), SoundSource.NEUTRAL, 1.0F, 0.9F);
        if (this.strength <= 0) {
            this.done = true;
            this.getNavigation().stop();
            this.say(p, this.pick(CAUGHT));
            PoliceHouse.caught(p, this.personName);
            this.leave(30);
        } else {
            this.restTicks = 0;
            this.runTicks = 60;
            p.displayClientMessage(Component.literal("Вырвался! Держите ещё " + (this.strength == 1 ? "раз" : this.strength + " раза") + ".").withStyle(ChatFormatting.GOLD), true);
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer sp) {
            this.grab(sp);
        }

        return hand == InteractionHand.MAIN_HAND ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof ServerPlayer sp) {
            this.grab(sp);
        }

        return false;
    }

    @Override
    protected MutableComponent speakerName() {
        return Component.literal(this.personName).withStyle(ChatFormatting.RED);
    }
}

package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/**
 * Кулачный бой: противник сходится, замахивается (видно и слышно) и бьёт. Присел вовремя — закрылся, отошёл — промах.
 * Удары игрока — обычные нажатия по противнику. До смерти не доходит: ниже двух сердец — нокаут.
 */
final class Fight {
    static final int GOING = 0;
    static final int WON = 1;
    static final int LOST = 2;
    static final int STOPPED = 3;

    static final class Foe {
        final OfficerEntity o;
        double hp;
        final double full;
        final float force;
        int wait = 24;
        int wind = -1;
        int stun;
        boolean out;
        int strafe;

        Foe(OfficerEntity o, double hp, float force) {
            this.o = o;
            this.hp = hp;
            this.full = hp;
            this.force = force;
        }
    }

    final Event e;
    final List<Foe> foes = new ArrayList<>();
    int age;
    int result = GOING;
    /** Сколько раз ударил игрок. */
    int hits;
    private int crouchAt = -100;
    private boolean crouched;
    /** Когда игрок бил в последний раз: частые удары закрывшийся держит. */
    private int hitAt = -100;

    Fight(Event e) {
        this.e = e;
    }

    Fight add(OfficerEntity o, double hp, float force) {
        if (o != null) {
            o.wild = true;
            o.act(Act.FIGHT);
            this.foes.add(new Foe(o, hp, force));
        }

        return this;
    }

    boolean has(OfficerEntity o) {
        for (Foe f : this.foes) {
            if (f.o == o) {
                return true;
            }
        }

        return false;
    }

    private void noise(net.minecraft.sounds.SoundEvent s, Vec3 at, float volume, float pitch) {
        this.e.level.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch);
    }

    /** true — бой закончен. */
    boolean tick() {
        this.age++;
        boolean c = this.e.p.isCrouching();
        if (c && !this.crouched) {
            this.crouchAt = this.age;
        }

        this.crouched = c;
        boolean any = false;
        for (Foe f : this.foes) {
            if (!f.out && f.o.isAlive()) {
                any = true;
                this.act(f);
                if (this.result != GOING) {
                    return true;
                }
            }
        }

        if (!any) {
            this.result = WON;
        }

        return this.result != GOING;
    }

    private void act(Foe f) {
        double d = f.o.distanceTo(this.e.p);
        f.o.getLookControl().setLookAt(this.e.p, 40.0F, 40.0F);
        if (f.stun > 0) {
            f.stun--;
            if (f.stun == 0) {
                f.o.act(Act.FIGHT);
            }

            return;
        }

        if (f.wind >= 0) {
            if (f.wind-- == 0) {
                this.swing(f, d);
                f.wait = 12 + f.o.getRandom().nextInt(20);
            }

            return;
        }

        if (d > 2.0) {
            if (this.age % 5 == 0) {
                f.o.getNavigation().moveTo(this.e.p, 1.25);
            }
        } else {
            f.o.getNavigation().stop();
            // кружит вокруг, а не стоит столбом
            if (this.age % 10 == 0) {
                Vec3 to = f.o.position().subtract(this.e.p.position()).normalize();
                f.strafe = f.o.getRandom().nextInt(3) - 1;
                f.o.setDeltaMovement(f.o.getDeltaMovement().add(-to.z * 0.12 * f.strafe, 0.0, to.x * 0.12 * f.strafe));
            }
        }

        if (--f.wait <= 0 && d < 2.6) {
            f.wind = 11;
            f.o.act(Act.SWING);
            this.e.level.sendParticles(ParticleTypes.ANGRY_VILLAGER, f.o.getX(), f.o.getY() + 2.1, f.o.getZ(), 1, 0.1, 0.0, 0.1, 0.0);
            this.noise(SoundEvents.PLAYER_ATTACK_NODAMAGE, f.o.position(), 0.8F, 0.6F);
            Colony.info(this.e.p, "Замахнулся! Приседайте или отходите", ChatFormatting.YELLOW);
        } else if (this.age % 90 == 40 && !f.o.speaking()) {
            this.e.mutter(f.o, "fight.taunt");
        }
    }

    private void swing(Foe f, double d) {
        f.o.act(Act.FIGHT);
        f.o.swing(InteractionHand.MAIN_HAND, true);
        if (d > 2.7) {
            this.noise(SoundEvents.PLAYER_ATTACK_SWEEP, f.o.position(), 0.7F, 1.3F);
            this.e.mutter(f.o, "fight.miss");
            return;
        }

        if (this.crouched && this.age - this.crouchAt > 46) {
            // сидеть в защите вечно не выйдет: пробивает ногой
            this.noise(SoundEvents.SHIELD_BREAK.value(), this.e.p.position(), 0.8F, 1.1F);
            this.noise(SoundEvents.PLAYER_ATTACK_KNOCKBACK, this.e.p.position(), 1.0F, 0.8F);
            hurt(this.e, f.force * 0.6F);
            this.e.p.knockback(0.6, f.o.getX() - this.e.p.getX(), f.o.getZ() - this.e.p.getZ());
            this.e.p.hurtMarked = true;
            this.crouchAt = this.age - 20;
            Colony.info(this.e.p, "Пробил защиту! Приседайте под замах, а не сидите", ChatFormatting.GOLD);
            if (this.e.p.getHealth() <= 4.0F) {
                this.result = LOST;
            }

            return;
        }

        if (this.crouched) {
            boolean just = this.age - this.crouchAt <= 11;
            this.noise(SoundEvents.SHIELD_BLOCK.value(), this.e.p.position(), 0.8F, just ? 1.4F : 0.9F);
            if (just) {
                f.stun = 32;
                f.o.act(Act.COWER);
                Colony.info(this.e.p, "Нырнули под удар! Он открыт — бейте", ChatFormatting.GREEN);
            } else {
                Colony.info(this.e.p, "Закрылись", ChatFormatting.GRAY);
            }

            return;
        }

        this.noise(SoundEvents.PLAYER_ATTACK_STRONG, this.e.p.position(), 1.0F, 0.9F);
        hurt(this.e, f.force);
        this.e.p.knockback(0.45, f.o.getX() - this.e.p.getX(), f.o.getZ() - this.e.p.getZ());
        this.e.p.hurtMarked = true;
        if (this.e.p.getHealth() <= 4.0F) {
            this.result = LOST;
        }
    }

    /** Больно, но не насмерть: полсердца всегда остаётся. */
    static void hurt(Event e, float force) {
        float f = Math.min(force, e.p.getHealth() - 1.0F);
        if (f > 0.0F) {
            e.p.hurtServer(e.level, e.level.damageSources().generic(), f);
        }
    }

    /** Удар игрока. */
    boolean hit(OfficerEntity o) {
        for (Foe f : this.foes) {
            if (f.o == o && !f.out) {
                double k = this.e.p.getAttackStrengthScale(0.5F);
                double power = k > 0.75 ? 1.0 : 0.35;
                if (f.stun > 0) {
                    power *= 1.7;
                } else if (this.crouched) {
                    // с корточек не ударишь
                    power *= 0.4;
                } else if (f.wind < 0 && this.age - this.hitAt < 14 && o.getRandom().nextInt(100) < 45) {
                    // молотит без остановки — тот просто закрылся
                    this.hitAt = this.age;
                    this.e.p.swing(InteractionHand.MAIN_HAND, true);
                    this.noise(SoundEvents.SHIELD_BLOCK.value(), o.position(), 0.7F, 1.2F);
                    Colony.info(this.e.p, "Закрылся. Дождитесь замаха — и под руку", ChatFormatting.GRAY);
                    f.wait = Math.min(f.wait, 8);
                    return true;
                }

                this.hitAt = this.age;
                this.hits++;
                f.hp -= power;
                this.e.p.swing(InteractionHand.MAIN_HAND, true);
                this.e.level.broadcastDamageEvent(o, this.e.level.damageSources().generic());
                this.noise(k > 0.75 ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK, o.position(), 1.0F, 1.0F);
                o.knockback(0.3 + 0.2 * k, this.e.p.getX() - o.getX(), this.e.p.getZ() - o.getZ());
                if (f.wind >= 0 && k > 0.75 && o.getRandom().nextInt(3) == 0) {
                    // сбили замах
                    f.wind = -1;
                    f.wait = 20;
                    o.act(Act.FIGHT);
                }

                if (f.hp <= 0.0) {
                    f.out = true;
                    o.getNavigation().stop();
                    o.puppet();
                    o.setPos(Scene.ground(this.e.level, o));
                    o.act(Act.OUT);
                    this.noise(SoundEvents.PLAYER_BIG_FALL, o.position(), 1.0F, 0.8F);
                    this.e.mutter(o, "fight.win");
                } else {
                    int left = (int)Math.ceil(f.hp / f.full * 10.0);
                    Colony.info(this.e.p, o.title() + "  " + "█".repeat(left) + "░".repeat(10 - left), ChatFormatting.RED);
                    if (o.getRandom().nextInt(3) == 0) {
                        this.e.mutter(o, "fight.hurt");
                    }
                }

                return true;
            }
        }

        return false;
    }

    /** Разняли: кто ещё стоит — замирает. */
    void stop() {
        for (Foe f : this.foes) {
            if (!f.out) {
                f.o.getNavigation().stop();
                f.o.act(Act.STAND);
            }
        }

        if (this.result == GOING) {
            this.result = STOPPED;
        }
    }
}

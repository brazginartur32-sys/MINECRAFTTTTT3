package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Скрутить: подошли, положили лицом вниз, колено на спину, руки назад, щёлк — наручники, обыскали, подняли под руки.
 * Одинаково для улицы, колонии и погони; второго драчуна крутят рядом тем же порядком.
 */
final class Grab {
    private Grab() {
    }

    static Vec3 forward(float yaw) {
        double a = Math.toRadians(yaw);
        return new Vec3(-Math.sin(a), 0.0, Math.cos(a));
    }

    /** Подойти шагом, стены — в обход; true — на месте. */
    static boolean near(ModNpc n, Vec3 to, double speed, Vec3 look) {
        if (n == null || !n.isAlive()) {
            return true;
        }

        if (!Walk.toward(n, to, speed)) {
            return false;
        }

        n.lookAt(look);
        return true;
    }

    private static void noise(ServerLevel level, Vec3 at, SoundEvent s, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch);
    }

    private static void dust(ServerLevel level, Vec3 at) {
        BlockState st = level.getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - 0.3, at.z));
        if (!st.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, st), at.x, at.y + 0.1, at.z, 14, 0.5, 0.05, 0.5, 0.05);
        }
    }

    /**
     * Положить и сковать игрока. Он уже «в руках» сцены (s.esc); a — кто крутит, b — кто страхует.
     * calmly — сдался сам: сначала на колени, потом лицом вниз; иначе — подсечка.
     */
    static void player(Scene s, Supplier<ModNpc> a, Supplier<ModNpc> b, boolean calmly, String lie, String frisk) {
        Vec3[] at = new Vec3[1];
        Vec3[] pin = new Vec3[1];
        Vec3[] legs = new Vec3[1];
        Vec3[] by = new Vec3[2];
        s.run(() -> {
            if (s.esc == null) {
                s.hold(Scene.ground(s.level, s.p), s.p.getYRot(), calmly ? EscortEntity.HANDS : EscortEntity.STAND);
            }

            s.esc.stop();
            at[0] = s.esc.position();
            // класть — так, чтобы голова и ноги не ушли в стену, а сами конвоиры — чтобы не стояли в кирпичах
            s.esc.face(Walk.roomy(s.level, at[0], s.esc.getYRot()));
            Vec3 f = forward(s.esc.getYRot());
            Vec3 left = new Vec3(f.z, 0.0, -f.x);
            pin[0] = Walk.beside(s.level, at[0], left.scale(0.5).add(f.scale(0.05)));
            legs[0] = Walk.beside(s.level, at[0], left.scale(-0.75).add(f.scale(-0.55)));
            by[0] = Walk.beside(s.level, at[0], f.scale(-0.85));
            by[1] = Walk.beside(s.level, at[0], f.scale(1.6));
            ModNpc n = b.get();
            if (n != null) {
                n.act(calmly ? Act.STAND : Act.SWING);
            }
        });
        s.then("подходят", 110, null, () -> near(a.get(), by[0], 0.2, at[0]) & near(b.get(), by[1], 0.2, at[0]));
        if (calmly) {
            s.run(() -> {
                act(a.get(), Act.FRISK);
                s.mode(EscortEntity.KNEEL);
                noise(s.level, at[0], SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.9F);
            }).pause(22);
        } else {
            s.run(() -> {
                ModNpc n = b.get();
                if (n != null) {
                    n.swing(InteractionHand.MAIN_HAND, true);
                }

                noise(s.level, at[0], SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.7F);
            }).pause(4);
        }

        s.run(() -> {
            s.mode(EscortEntity.PRONE);
            s.speak(a.get(), lie);
        }).pause(6);
        s.run(() -> {
            noise(s.level, at[0], SoundEvents.PLAYER_BIG_FALL, 0.9F, 0.9F);
            dust(s.level, at[0]);
            act(b.get(), Act.STAND);
        });
        s.then("колено на спину", 30, null, () -> near(a.get(), pin[0], 0.16, at[0]));
        s.run(() -> act(a.get(), Act.PIN)).pause(16);
        // руки назад, по одной
        s.run(() -> {
            s.mode(EscortEntity.DOWN);
            noise(s.level, at[0], SoundEvents.CHAIN_PLACE, 1.0F, 1.5F);
            Scene.title(s.p, Component.empty(), Component.literal("*щёлк*").withStyle(ChatFormatting.GRAY), 14);
        }).pause(13);
        s.run(() -> {
            noise(s.level, at[0], SoundEvents.CHAIN_PLACE, 1.0F, 1.9F);
            Scene.title(s.p, Component.empty(), Component.literal("*щёлк* — наручники на обеих руках").withStyle(ChatFormatting.GRAY), 26);
        }).pause(10);
        if (frisk != null) {
            s.then("обыск", 30, null, () -> near(b.get(), legs[0], 0.18, at[0]));
            s.run(() -> {
                act(b.get(), Act.FRISK);
                s.speak(b.get(), frisk);
            }).pause(34);
        }

        s.run(() -> {
            act(a.get(), Act.HOLD);
            act(b.get(), Act.HOLD_LEFT);
            s.mode(EscortEntity.CUFFED);
            s.tight = true;
            noise(s.level, at[0], SoundEvents.ARMOR_EQUIP_CHAIN.value(), 1.0F, 0.9F);
        }).pause(12);
    }

    static void act(ModNpc n, int a) {
        if (n != null) {
            n.act(a);
        }
    }

    /** Скрутить человека (второго в драке, беглеца). Идёт сам по тактам; вернёт true, когда тот уже на ногах и в наручниках. */
    static BooleanSupplier npc(ModNpc guard, ModNpc who, String shout, boolean raise) {
        int[] t = {0};
        // где он, откуда подсечка, где колено на спину
        Vec3[] at = new Vec3[3];
        return () -> {
            if (who == null || !who.isAlive() || guard == null || !guard.isAlive()) {
                return true;
            }

            ServerLevel level = (ServerLevel)who.level();
            if (t[0] == 0) {
                if (!who.isPuppet()) {
                    who.puppet();
                }

                if (!guard.isPuppet()) {
                    guard.puppet();
                }

                at[0] = Scene.ground(level, who);
                who.setPos(at[0]);
                float yaw = Walk.roomy(level, at[0], who.getYRot());
                Vec3 f = forward(yaw);
                who.look(yaw, 0.0F);
                at[1] = Walk.beside(level, at[0], f.scale(-0.9));
                at[2] = Walk.beside(level, at[0], new Vec3(f.z, 0.0, -f.x).scale(0.5).add(f.scale(0.05)));
                who.act(Act.HANDS);
                guard.bubble(shout);
                t[0] = 1;
                return false;
            }

            if (t[0] == 1) {
                guard.act(Act.SWING);
                if (near(guard, at[1], 0.24, at[0])) {
                    guard.swing(InteractionHand.MAIN_HAND, true);
                    noise(level, at[0], SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8F, 0.8F);
                    who.act(Act.PRONE);
                    t[0] = 2;
                }

                return false;
            }

            t[0]++;
            if (t[0] == 9) {
                noise(level, at[0], SoundEvents.PLAYER_BIG_FALL, 0.8F, 0.9F);
                dust(level, at[0]);
            } else if (t[0] > 9 && t[0] < 26) {
                near(guard, at[2], 0.12, at[0]);
                guard.act(Act.PIN);
            } else if (t[0] == 34) {
                who.act(Act.DOWN);
                noise(level, at[0], SoundEvents.CHAIN_PLACE, 1.0F, 1.6F);
            } else if (t[0] == 44) {
                noise(level, at[0], SoundEvents.CHAIN_PLACE, 1.0F, 2.0F);
            } else if (t[0] == 70 && !raise) {
                guard.act(Act.STAND);
                return true;
            } else if (t[0] >= 70 && raise) {
                who.act(Act.CUFFED);
                guard.act(Act.HOLD);
                return t[0] >= 80;
            }

            return false;
        };
    }

    /** Снять наручники: щёлк, руки свободны. */
    static void off(Scene s, Supplier<ModNpc> by, Vec3 at, float yaw) {
        s.run(() -> act(by.get(), Act.FRISK)).pause(16);
        s.run(() -> {
            noise(s.level, s.p.position(), SoundEvents.CHAIN_BREAK, 1.0F, 1.5F);
            act(by.get(), Act.STAND);
            s.loose(at == null ? Scene.ground(s.level, s.p) : at, yaw);
        });
    }

    static void note(Scene s, String text) {
        ModChat.send(s.p, LawService.police(text));
    }
}

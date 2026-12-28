package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import com.mavmavcat.domkredit.rail.Country;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

/** Короткие задержания без участка: ночной патруль в комендантский час и высылка из Штайнбурга. */
public final class Stops {
    private Stops() {
    }

    /** Двое полицейских, которым есть откуда подойти по прямой. false — вокруг тесно, обойдёмся сообщением. */
    private static boolean pair(Scene s, PoliceEntity[] c) {
        int k = s.p.getRandom().nextInt(PoliceEntity.NAMES.length);
        boolean foreign = Country.away(s.p);
        // пеший наряд уже здесь — подойдёт он, новых не зовут
        java.util.List<PoliceEntity> near = Beat.take(s.p, null, foreign, 14.0);
        for (int i = 0; i < 2; i++) {
            if (i < near.size()) {
                c[i] = near.get(i);
                continue;
            }

            PoliceEntity o = ModEntities.POLICE.create(s.level, EntitySpawnReason.EVENT);
            Vec3 at = o == null ? null : spot(s.level, s.p, o, i * 11);
            if (at == null) {
                near.forEach(Beat::release);
                return false;
            }

            Patrol.name(o, k + i, false, foreign);
            o.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
            c[i] = o;
        }

        for (int i = 0; i < 2; i++) {
            PoliceEntity o = c[i];
            if (i >= near.size()) {
                s.level.addFreshEntity(o);
            }

            o.act(Act.STAND);
            o.puppet();
            s.cast.add(o);
        }

        for (int i = 2; i < near.size(); i++) {
            Beat.release(near.get(i));
        }

        return true;
    }

    /** Место в 6–10 блоках, от которого до игрока можно дойти прямо, без ям и стен. */
    private static Vec3 spot(ServerLevel level, ServerPlayer p, PoliceEntity o, int turn) {
        for (int i = 0; i < 48; i++) {
            double a = Math.toRadians(p.getYRot() + 90.0 + turn + (i % 2 == 0 ? 1 : -1) * (30 + i / 2 * 13 % 150));
            double far = 10.0 - i / 12;
            Vec3 v = new Vec3(p.getX() + Math.cos(a) * far, p.getY(), p.getZ() + Math.sin(a) * far);
            boolean ok = true;
            for (double t = 0.0; t < far - 1.0 && ok; t += 0.7) {
                Vec3 q = v.add(p.position().subtract(v).scale(t / far));
                ok = level.noCollision(o, o.getType().getDimensions().makeBoundingBox(q.add(0.0, 0.05, 0.0)))
                    && !level.getBlockState(BlockPos.containing(q.x, q.y - 0.3, q.z)).getCollisionShape(level, BlockPos.containing(q.x, q.y - 0.3, q.z)).isEmpty();
            }

            if (ok) {
                return v;
            }
        }

        return null;
    }

    private static boolean may(ServerPlayer p) {
        return p.isAlive() && !p.isPassenger() && !p.isSleeping() && p.onGround() && !Custody.busy(p) && !LawService.jailed(p) && !Patrol.active(p.getUUID()) && !p.isSpectator();
    }

    /** Подошли с двух сторон: один спереди, другой сбоку-сзади. */
    private static void approach(Scene s, PoliceEntity[] c, Supplier<String> shout, String title) {
        s.run(() -> {
            s.hold(Scene.ground(s.level, s.p), s.p.getYRot(), EscortEntity.HANDS);
            s.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.2F, 1.9F);
            Scene.title(s.p, Component.literal(title).withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD), Component.literal("Стойте смирно").withStyle(ChatFormatting.YELLOW), 40);
            s.speak(c[0], shout.get());
        });
        s.then("подходят", 200, null, () -> {
            Vec3 f = Grab.forward(s.esc == null ? s.p.getYRot() : s.esc.getYRot());
            Vec3 at = s.esc == null ? s.p.position() : s.esc.position();
            boolean x = Grab.near(c[0], at.add(f.scale(1.5)), 0.17, at);
            boolean y = Grab.near(c[1], at.add(new Vec3(f.z, 0.0, -f.x).scale(0.9)).add(f.scale(-0.4)), 0.17, at);
            return x && y;
        });
        s.run(() -> {
            Grab.act(c[1], Act.FRISK);
            Grab.act(c[0], Act.WRITE);
            s.sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.8F, 1.0F);
        }).pause(26);
        s.run(() -> {
            Grab.act(c[1], Act.STAND);
            Grab.act(c[0], Act.STAND);
        });
    }

    /** Полицейские уходят, игрок уже свободен. */
    private static void leave(Scene s, PoliceEntity[] c) {
        s.run(() -> {
            if (s.esc != null) {
                s.loose(Scene.ground(s.level, s.esc), s.esc.getYRot());
            }
        });
        Vec3[] to = new Vec3[2];
        s.then("уходят", 60, () -> {
            for (int i = 0; i < 2; i++) {
                Vec3 v = spot(s.level, s.p, c[i], i * 11);
                to[i] = v == null ? c[i].position() : v;
            }
        }, () -> Grab.near(c[0], to[0], 0.17, s.p.position()) & Grab.near(c[1], to[1], 0.17, s.p.position()));
    }

    /**
     * Ночной патруль. times — который раз за войну: предупреждение, штраф, а с третьего — лицом вниз, наручники и домой на машине.
     * text — чем кончилось (в чат). false — сцену показать негде.
     */
    public static boolean curfew(ServerPlayer p, int times, String text) {
        if (!may(p)) {
            return false;
        }

        Scene s = new Scene(p, "ночной патруль");
        PoliceEntity[] c = new PoliceEntity[2];
        if (!pair(s, c)) {
            return false;
        }

        approach(s, c, () -> Lines.pick(p, "stop.curfew"), "ПАТРУЛЬ");
        BlockPos home = LawService.home(p);
        boolean ride = times >= 3 && !Country.away(p) && home != null && Math.sqrt(home.distSqr(p.blockPosition())) > 12.0;
        if (times < 3) {
            s.run(() -> s.speak(c[0], Lines.pick(p, times < 2 ? "stop.warn" : "stop.fine"))).pause(44);
            s.run(() -> ModChat.send(p, LawService.police(text)));
            leave(s, c);
        } else {
            s.run(() -> s.speak(c[0], Lines.pick(p, "stop.third"))).pause(30);
            Grab.player(s, () -> c[1], () -> c[0], true, Lines.pick(p, "stop.down"), Lines.pick(p, "stop.frisk"));
            s.run(() -> ModChat.send(p, LawService.police(text)));
            if (ride) {
                s.run(() -> s.fade("Патрульная машина. Наручники. Лекция о режиме…")).pause(50);
                s.run(() -> {
                    Vec3 v = Vec3.atBottomCenterOf(home);
                    s.level.getChunk(home);
                    s.hold(v, s.p.getYRot(), EscortEntity.CUFFED);
                    for (int i = 0; i < 2; i++) {
                        Vec3 q = Life.beside(s.level, s.p, c[i], 1.5);
                        c[i].stand(q, 0.0F);
                        c[i].lookAt(v);
                    }
                }).pause(10).run(s::show);
                s.run(() -> s.speak(c[0], Lines.pick(p, "stop.home"))).pause(36);
            }

            Grab.off(s, () -> c[1], null, p.getYRot());
            leave(s, c);
        }

        Custody.start(p, s);
        return true;
    }

    /** Подрался в Штайнбурге, но он там гражданин: скрутили, отчитали, выписали штраф и отпустили. */
    static void brawl(ServerPlayer p, int gold) {
        com.mavmavcat.domkredit.diia.Fines.give(p, gold * com.mavmavcat.domkredit.bank.Wallet.FINE, com.mavmavcat.domkredit.diia.Fines.BORDER, "Бійка у Штайнбурзі.");
        String text = Lines.pick(p, "abroad.brawl", "n", com.mavmavcat.domkredit.bank.Wallet.text(p, gold * com.mavmavcat.domkredit.bank.Wallet.FINE));
        Runnable told = () -> ModChat.send(p, Country.tag("Полиция Штайнбурга", text));
        Scene s = new Scene(p, "драка в Штайнбурге");
        PoliceEntity[] c = new PoliceEntity[2];
        if (!may(p) || !pair(s, c)) {
            told.run();
            return;
        }

        approach(s, c, () -> Lines.pick(p, "polizei.order"), "POLIZEI");
        Grab.player(s, () -> c[1], () -> c[0], new Grab.Manner(false, 1), Lines.pick(p, "polizei.lie"), Lines.pick(p, "polizei.frisk"));
        s.run(told).pause(50);
        Grab.off(s, () -> c[1], null, p.getYRot());
        leave(s, c);
        Custody.start(p, s);
    }

    /** Высылка: скрутили, наручники, электричка под присмотром, на своём вокзале отпустили. */
    public static boolean deport(ServerPlayer p, Vec3 to, Runnable after) {
        if (!may(p)) {
            return false;
        }

        Scene s = new Scene(p, "высылка");
        PoliceEntity[] c = new PoliceEntity[2];
        if (!pair(s, c)) {
            return false;
        }

        approach(s, c, () -> Lines.pick(p, "stop.border"), "ПОЛИЦИЯ");
        Grab.player(s, () -> c[1], () -> c[0], true, Lines.pick(p, "stop.down"), Lines.pick(p, "stop.frisk"));
        s.run(() -> s.speak(c[0], Lines.pick(p, "stop.train"))).pause(40);
        s.run(() -> s.fade(com.mavmavcat.domkredit.war.WarService.closed(s.server) ? "Автобус эвакуации. Наручники. Соседи по креслу отсели…" : "Электричка. Наручники. Вид на поля, которые вам больше не рады…")).pause(56);
        s.run(() -> {
            com.mavmavcat.domkredit.rail.RailService.debugBuildAround(s.server, (int)to.x, (int)to.z, 2);
            s.level.getChunk(BlockPos.containing(to));
            s.hold(to, 0.0F, EscortEntity.CUFFED);
            for (ModNpc o : c) {
                Vec3 q = Life.beside(s.level, s.p, o, 1.5);
                o.stand(q, 0.0F);
                o.lookAt(to);
            }
        }).pause(14).run(s::show).pause(16);
        Grab.off(s, () -> c[1], null, 0.0F);
        s.run(after);
        leave(s, c);
        Custody.start(p, s);
        return true;
    }
}

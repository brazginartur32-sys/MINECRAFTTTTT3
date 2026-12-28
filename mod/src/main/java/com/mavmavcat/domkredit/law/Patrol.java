package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.taxi.TaxiService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

/** Наряд: едет по дороге с мигалкой, двое выходят, приказывают поднять руки, а если побежишь — догоняют. */
final class Patrol {
    private static final Map<UUID, Patrol> ALL = new HashMap<>();
    /** Сколько надо простоять смирно, чтобы это сочли сдачей. */
    private static final int CALM = 34;
    private final ServerLevel level;
    private final UUID who;
    private PatrolCarEntity car;
    private final List<PoliceEntity> cops = new ArrayList<>();
    private boolean out;
    private int age;
    private int ordered = -1;
    private int calm;
    private int run;
    private boolean fled;
    private Vec3 last;
    /** Сирена: сколько тактов бегут к машине. */
    private int back;

    private Patrol(ServerPlayer p) {
        this.level = p.level();
        this.who = p.getUUID();
    }

    static void reset() {
        ALL.clear();
    }

    static boolean active(UUID who) {
        return ALL.containsKey(who);
    }

    static String debug(UUID who) {
        Patrol a = ALL.get(who);
        return a == null ? "нет" : (a.car == null ? "пешком" : a.out ? "вышли" : "едут, осталось " + Math.round(a.car.left())) + ", приказ " + a.ordered + ", смирно " + a.calm + ", бегство " + a.run;
    }

    static RoadNet.Node station(MinecraftServer server) {
        for (RoadNet.Node n : RoadNet.get(server).nodes) {
            if (n.type == RoadNet.POLICE) {
                return n;
            }
        }

        return null;
    }

    // ------------------------------------------------------------------ вызов

    static void send(ServerPlayer p, boolean again) {
        Patrol a = new Patrol(p);
        List<Vec3> way = a.road(p);
        if (way.size() < 2) {
            way = a.field(p);
        }

        int k = p.getRandom().nextInt(PoliceEntity.NAMES.length);
        if (way.size() >= 2) {
            a.car = ModEntities.PATROL_CAR.create(a.level, EntitySpawnReason.EVENT);
        }

        if (a.car != null) {
            a.car.drive(way, 0.75, true);
            a.car.siren(true);
            a.level.addFreshEntity(a.car);
            for (int i = 0; i < 2; i++) {
                PoliceEntity c = ModEntities.POLICE.create(a.level, EntitySpawnReason.EVENT);
                if (c != null) {
                    c.setup(PoliceEntity.NAMES[(k + i) % PoliceEntity.NAMES.length]);
                    c.after(p);
                    c.setPos(a.car.position());
                    a.level.addFreshEntity(c);
                    c.startRiding(a.car, true, true);
                    a.cops.add(c);
                }
            }

            ModChat.send(p, LawService.police(again ? "Патруль снова вышел на ваш след — слышите сирену?" : "К вам едет патруль. Слышите сирену? Можно дождаться — или уйти, пока не поздно."));
        } else {
            for (int i = 0; i < 2; i++) {
                PoliceEntity c = ModNpc.spawn(ModEntities.POLICE, p, LawService.streetDoor(p));
                if (c != null) {
                    c.setup(PoliceEntity.NAMES[(k + i) % PoliceEntity.NAMES.length]);
                    a.cops.add(c);
                }
            }

            a.out = true;
            ModChat.send(p, LawService.police(again ? "Патруль снова вышел на ваш след." : "Патруль прибыл на место. Сдайтесь — или попробуйте скрыться."));
            p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 0.5F);
        }

        if (!a.cops.isEmpty()) {
            ALL.put(p.getUUID(), a);
        } else if (a.car != null) {
            a.car.discard();
        }
    }

    /** По дороге от участка: последние ~85 блоков до ближайшего к игроку места. */
    private List<Vec3> road(ServerPlayer p) {
        RoadNet net = RoadNet.get(this.level.getServer());
        RoadNet.Node st = station(this.level.getServer());
        if (st == null) {
            return List.of();
        }

        List<Vec3> all = RoadRide.from(net, st, p.getX(), p.getZ());
        while (all.size() > 1 && all.get(all.size() - 1).distanceTo(p.position()) < 6.5) {
            all.remove(all.size() - 1);
        }

        if (all.size() < 2) {
            return List.of();
        }

        Vec3 end = all.get(all.size() - 1);
        if (Math.hypot(end.x - p.getX(), end.z - p.getZ()) > 34.0 || Math.abs(end.y - p.getY()) > 24.0) {
            return List.of();
        }

        List<Vec3> way = RoadRide.firmTail(this.level, all, 85.0);
        return RoadRide.length(way) < 14.0 ? List.of() : way;
    }

    /** Дороги рядом нет: по ровному месту, как такси. */
    private List<Vec3> field(ServerPlayer p) {
        int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
        for (int len : new int[]{26, 19, 13}) {
            int k0 = p.getRandom().nextInt(8);
            for (int k = 0; k < 8; k++) {
                int[] d = dirs[(k0 + k) % 8];
                BlockPos near = this.top(p.getBlockX() + d[0] * 6, p.getBlockZ() + d[1] * 6);
                if (Math.abs(near.getY() - p.getY()) <= 4.0 && TaxiService.clearRun(this.level, near, d[0], d[1], len)) {
                    List<Vec3> way = new ArrayList<>();
                    for (int i = len; i >= 0; i--) {
                        way.add(Vec3.atBottomCenterOf(this.top(near.getX() + d[0] * i, near.getZ() + d[1] * i)));
                    }

                    return way;
                }
            }
        }

        return List.of();
    }

    private BlockPos top(int x, int z) {
        return new BlockPos(x, this.level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    // ------------------------------------------------------------------ погоня

    static void tick(MinecraftServer server) {
        if (ALL.isEmpty()) {
            return;
        }

        for (Patrol a : new ArrayList<>(ALL.values())) {
            ServerPlayer p = server.getPlayerList().getPlayer(a.who);
            if (p == null || p.level() != a.level || !p.isAlive()) {
                a.leave(p, false);
                if (p != null && p.level() != a.level) {
                    LawService.escaped(p);
                }
            } else if (LawService.jailed(p) || !LawService.wanted(p)) {
                if (!a.cops.isEmpty()) {
                    a.cops.get(0).calmed(p);
                }

                a.leave(p, false);
            } else if (a.back > 0 || Shift.why(server) != Shift.ON) {
                a.retreat(p);
            } else {
                a.step(p);
            }
        }
    }

    private void leave(ServerPlayer p, boolean lost) {
        ALL.remove(this.who);
        for (PoliceEntity c : this.cops) {
            if (this.car != null && this.car.isAlive()) {
                // кто сел — уезжает вместе с машиной
                if (c.getVehicle() != this.car) {
                    c.discard();
                }
            } else {
                c.away();
            }
        }

        if (this.car != null && this.car.isAlive()) {
            this.car.siren(false);
            RoadNet.Node st = station(this.level.getServer());
            List<Vec3> way = st == null ? List.of() : RoadRide.firmHead(this.level, RoadRide.to(RoadNet.get(this.level.getServer()), this.car.getX(), this.car.getZ(), st), 70.0);
            if (way.size() > 4 && way.get(0).distanceTo(this.car.position()) < 12.0) {
                this.car.drive(way, 0.6, false);
                this.car.ttl = 110;
            } else {
                this.car.ttl = 60;
            }
        }

        if (lost && p != null) {
            LawService.escaped(p);
        }
    }

    /** Тревога: задержания не будет. Кто в пути — разворачивается, кто вышел — бегом к машине и в укрытие. */
    private void retreat(ServerPlayer p) {
        this.cops.removeIf(c -> !c.isAlive());
        boolean car = this.car != null && this.car.isAlive();
        if (this.back++ == 0) {
            if (!this.out || this.cops.isEmpty()) {
                ModChat.send(p, LawService.police(Lines.pick(p, "cop.alarm.car")));
                this.leave(p, false);
                return;
            }

            this.cops.get(0).sayTo(p, Lines.pick(p, "cop.alarm"));
            Scene.title(p, Component.literal("ТРЕВОГА").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Наряд бежит в укрытие. Вам бы тоже").withStyle(ChatFormatting.YELLOW), 60);
            for (PoliceEntity c : this.cops) {
                c.chasing = false;
                c.puppet();
            }
        }

        boolean all = car;
        for (int i = 0; i < this.cops.size(); i++) {
            PoliceEntity c = this.cops.get(i);
            if (!car) {
                Vec3 d = new Vec3(c.getX() - p.getX(), 0.0, c.getZ() - p.getZ());
                Vec3 to = c.position().add(d.lengthSqr() < 0.01 ? new Vec3(12.0, 0.0, 0.0) : d.normalize().scale(12.0));
                Walk.toward(c, Walk.floor(this.level, to), 0.3);
            } else if (c.getVehicle() != this.car) {
                Vec3 to = Walk.floor(this.level, this.car.beside(i == 0, i == 0 ? 0.0 : 0.2));
                if (c.position().distanceTo(to) < 0.8 || Walk.toward(c, to, 0.3)) {
                    c.startRiding(this.car, true, true);
                    this.level.playSound(null, this.car.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.NEUTRAL, 0.8F, 1.3F);
                } else {
                    all = false;
                }
            }
        }

        if (all || this.back > (car ? 160 : 60)) {
            this.leave(p, false);
        }
    }

    private void step(ServerPlayer p) {
        this.age++;
        this.cops.removeIf(c -> !c.isAlive());
        if (this.cops.isEmpty()) {
            this.leave(p, true);
            return;
        }

        Vec3 now = p.position();
        double moved = this.last == null ? 0.0 : Math.hypot(now.x - this.last.x, now.z - this.last.z);
        this.last = now;
        if (!this.out) {
            boolean here = this.car == null || !this.car.isAlive() || this.car.arrived() || this.car.distanceTo(p) < 7.5F;
            if (here || this.age > 700) {
                this.exit(p);
            }

            return;
        }

        PoliceEntity near = this.cops.get(0);
        for (PoliceEntity c : this.cops) {
            if (c.distanceTo(p) < near.distanceTo(p)) {
                near = c;
            }
        }

        double dist = near.distanceTo(p);
        boolean sees = near.hasLineOfSight(p);
        if (dist > 42.0 && !sees || dist > 90.0 || this.age > 3000) {
            this.leave(p, true);
            return;
        }

        if (this.ordered < 0) {
            if (dist < 8.5 && sees) {
                this.ordered = this.age;
                near.order(p);
                Scene.title(
                    p, Component.literal("РУКИ ЗА ГОЛОВУ!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Замрите или присядьте. Побежите — будет хуже.").withStyle(ChatFormatting.YELLOW), 60
                );
                p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 0.6F);
            }

            return;
        }

        int since = this.age - this.ordered;
        if (moved < 0.05) {
            this.calm += p.isCrouching() ? 3 : 1;
            this.run = Math.max(0, this.run - 2);
        } else {
            this.calm = Math.max(0, this.calm - 3);
            this.run += moved > 0.1 ? 1 : 0;
        }

        if (since > 25 && this.run > 26 && !this.fled) {
            this.fled = true;
            for (PoliceEntity c : this.cops) {
                c.chasing = true;
            }

            LawService.fled(p);
            p.displayClientMessage(Component.literal("Побег с места задержания — срок вырастет.").withStyle(ChatFormatting.RED), true);
        }

        if (this.fled && this.run > 0 && dist < 24.0) {
            near.shout(p);
        }

        if (this.calm >= CALM && dist < 9.0 && sees) {
            this.catchHim(p, !this.fled);
        } else if (this.fled && dist < 1.9 && sees) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0F, 0.7F);
            this.catchHim(p, false);
        }
    }

    private void exit(ServerPlayer p) {
        this.out = true;
        for (int i = 0; i < this.cops.size(); i++) {
            PoliceEntity c = this.cops.get(i);
            c.stopRiding();
            Vec3 at = Walk.floor(this.level, this.car == null ? p.position() : this.car.beside(i == 0, i == 0 ? 0.0 : 0.2));
            c.snapTo(at.x, at.y, at.z, this.car == null ? 0.0F : this.car.getYRot(), 0.0F);
        }

        if (this.car != null) {
            this.level.playSound(null, this.car.blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.NEUTRAL, 0.8F, 1.3F);
        }
    }

    /** Ударил сотрудника: электрошокер. */
    static void shock(ServerPlayer p) {
        Patrol a = ALL.get(p.getUUID());
        if (a != null && a.out) {
            a.fled = true;
            if (a.ordered < 0) {
                a.ordered = a.age;
            }

            for (PoliceEntity c : a.cops) {
                c.chasing = true;
            }
        }

        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 70, 3, false, false));
        p.level().playSound(null, p.blockPosition(), SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, 0.8F, 1.8F);
        p.displayClientMessage(Component.literal("⚡ Электрошокер! Ноги не слушаются.").withStyle(ChatFormatting.YELLOW), true);
    }

    private void catchHim(ServerPlayer p, boolean calmly) {
        ALL.remove(this.who);
        Custody.capture(p, this.car != null && this.car.isAlive() ? this.car : null, this.cops, calmly);
    }
}

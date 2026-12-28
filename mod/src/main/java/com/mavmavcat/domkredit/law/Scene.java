package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import com.mavmavcat.domkredit.entity.Track;
import com.mavmavcat.domkredit.net.FadePayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

/**
 * Сценка с игроком: шаги по очереди, у каждого — предельное время, поэтому застрять она не может.
 * Конвой, машина и люди живут только в сцене; если игрок вышел или что-то пошло не так, стадию дела подхватывает Custody.
 */
class Scene {
    private record Step(String name, int limit, Runnable start, BooleanSupplier done) {
    }

    final MinecraftServer server;
    final ServerLevel level;
    final UUID who;
    final String title;
    ServerPlayer p;
    EscortEntity esc;
    PatrolCarEntity car;
    final List<ModNpc> cast = new ArrayList<>();
    /** Конвоиры: первый идёт впереди, второй сзади. */
    ModNpc front;
    ModNpc rear;
    private final ArrayDeque<Step> steps = new ArrayDeque<>();
    private ArrayDeque<Step> pocket;
    boolean inline;
    private final Map<BlockPos, Integer> doors = new HashMap<>();
    private Step cur;
    int age;
    int total;
    private Track track;
    private double gone;
    private double pace;
    private boolean over;
    /** Каждый тик, пока сцена идёт (реплики в пути и т. п.). */
    Runnable every;
    /** Параллельные дела (второй конвоир крутит второго драчуна): каждый тик, пока не вернёт true. */
    private final List<BooleanSupplier> aside = new ArrayList<>();
    /** Ведут под руки: конвоиры по бокам, а не впереди и сзади. */
    boolean tight = true;
    /** В какой позе ведут: в наручниках, согнутым «ласточкой», волоком. */
    int led = EscortEntity.CUFFED;

    Scene(ServerPlayer p, String title) {
        this.p = p;
        this.who = p.getUUID();
        this.server = p.level().getServer();
        this.level = this.server.overworld();
        this.title = title;
    }

    // ------------------------------------------------------------------ шаги

    Scene then(String name, int limit, Runnable start, BooleanSupplier done) {
        (this.pocket == null ? this.steps : this.pocket).add(new Step(name, limit, start, done));
        return this;
    }

    /** Шаги, добавленные из шага, идут сразу за ним, а не в конец (для случаев с выбором). */
    void nest(Runnable what) {
        if (!this.inline) {
            what.run();
            return;
        }

        ArrayDeque<Step> was = this.pocket;
        ArrayDeque<Step> mine = new ArrayDeque<>();
        this.pocket = mine;
        try {
            what.run();
        } finally {
            this.pocket = was;
            while (!mine.isEmpty()) {
                this.steps.addFirst(mine.pollLast());
            }
        }
    }

    /** Шаг, который на месте решает, что будет дальше: его шаги встают сразу за ним и в обычной сцене. */
    Scene split(Runnable what) {
        return this.then("", 1, () -> {
            boolean was = this.inline;
            this.inline = true;
            try {
                this.nest(what);
            } finally {
                this.inline = was;
            }
        }, () -> true);
    }

    void also(BooleanSupplier what) {
        this.aside.add(what);
    }

    /** Подождать, пока закончатся параллельные дела. */
    Scene join(int limit) {
        return this.then("вместе", limit, null, this.aside::isEmpty);
    }

    Scene run(Runnable what) {
        return this.then("", 1, what, () -> true);
    }

    Scene pause(int ticks) {
        return this.then("пауза", ticks, null, () -> false);
    }

    Scene say(ModNpc npc, String line, int ticks) {
        return this.then("слова", ticks, () -> this.speak(npc, line), () -> false);
    }

    void speak(ModNpc npc, String line) {
        if (npc != null && npc.isAlive()) {
            npc.sayTo(this.p, line);
            npc.lookAt(this.p.position());
        }
    }

    /** Остальные шаги больше не нужны. */
    void skip() {
        this.steps.clear();
        if (this.pocket != null) {
            this.pocket.clear();
        }

        this.cur = null;
    }

    boolean idle() {
        return this.cur == null && this.steps.isEmpty();
    }

    String step() {
        return this.cur == null ? "—" : this.cur.name;
    }

    /** Сцену уже закрыли, даже если её последний шаг ещё выполняется. */
    boolean over() {
        return this.over;
    }

    /** true — сцена закончена. */
    boolean tick(ServerPlayer player) {
        this.p = player;
        this.total++;
        if (Watch.on && !this.over) {
            Watch.look(this);
        }

        if (this.over) {
            return true;
        }

        this.lead();
        this.shut(false);
        if (this.every != null) {
            this.every.run();
        }

        this.aside.removeIf(BooleanSupplier::getAsBoolean);

        for (int guard = 0; guard < 24; guard++) {
            if (this.over) {
                // случай закончили изнутри его же шага
                return true;
            }

            if (this.cur == null) {
                this.cur = this.steps.poll();
                this.age = 0;
                if (this.cur == null) {
                    return true;
                }

                Step mine = this.cur;
                if (mine.start != null) {
                    this.nest(mine.start);
                }

                if (this.cur != mine) {
                    // шаг сам перестроил сцену
                    continue;
                }
            }

            Step mine = this.cur;
            boolean late = ++this.age > mine.limit;
            boolean[] ok = new boolean[1];
            this.nest(() -> ok[0] = mine.done.getAsBoolean());
            boolean done = ok[0];
            if (this.cur != mine) {
                continue;
            }

            if (!done && !late) {
                return false;
            }

            if (late && !done && mine.limit > 200) {
                DomKredit.LOGGER.info("Полиция: сцена «{}», шаг «{}» закрыт по времени", this.title, mine.name);
                if (this.track != null && this.esc != null) {
                    this.esc.place(this.track.end(), this.esc.getYRot(), false);
                }

                this.track = null;
            }

            this.cur = null;
            if (this.age > 1) {
                return this.steps.isEmpty();
            }
        }

        return false;
    }

    /** Убрать всех участников. Игрок остаётся там, где стоит. */
    void end() {
        this.over = true;
        this.shut(true);
        if (this.p != null && (this.p.getVehicle() instanceof EscortEntity || this.p.getVehicle() instanceof PatrolCarEntity)) {
            this.p.stopRiding();
        }

        if (this.esc != null) {
            this.esc.discard();
            this.esc = null;
        }

        if (this.car != null) {
            this.car.ejectPassengers();
            this.car.discard();
            this.car = null;
        }

        for (ModNpc n : this.cast) {
            n.discard();
        }

        this.cast.clear();
    }

    // ------------------------------------------------------------------ люди

    OfficerEntity actor(int role, int skin, String name, Vec3 at, float yaw) {
        OfficerEntity o = ModEntities.OFFICER.create(this.level, EntitySpawnReason.EVENT);
        if (o == null) {
            return null;
        }

        o.setup(role, skin, name, BlockPos.containing(at), yaw);
        o.snapTo(at.x, at.y, at.z, yaw, 0.0F);
        o.puppet();
        this.level.addFreshEntity(o);
        this.cast.add(o);
        return o;
    }

    void dismiss(ModNpc npc) {
        if (npc != null) {
            npc.discard();
            this.cast.remove(npc);
        }
    }

    // ------------------------------------------------------------------ игрок

    /** Взять под конвой там, где стоит (или на заданном месте). */
    void hold(Vec3 at, float yaw, int mode) {
        if (this.p.isSleeping()) {
            this.p.stopSleepInBed(true, true);
        }

        if (this.p.isPassenger()) {
            this.p.stopRiding();
        }

        if (this.esc != null) {
            this.esc.discard();
        }

        this.p.closeContainer();
        if (this.p.position().distanceToSqr(at) > 4.0 || this.p.level() != this.level) {
            this.p.teleportTo(this.level, at.x, at.y, at.z, Set.of(), yaw, 0.0F, true);
        }

        EscortEntity e = ModEntities.ESCORT.create(this.level, EntitySpawnReason.EVENT);
        if (e != null) {
            e.snapTo(at.x, at.y, at.z, yaw, 0.0F);
            e.mode(mode);
            this.level.addFreshEntity(e);
            this.esc = e;
            this.p.startRiding(e, true, true);
        }
    }

    void mode(int m) {
        if (this.esc != null) {
            this.esc.mode(m);
        }
    }

    /** Отпустить: дальше ходит сам. */
    void loose(Vec3 at) {
        this.loose(at, this.p.getYRot());
    }

    void loose(Vec3 at, float yaw) {
        if (this.p.isPassenger()) {
            this.p.stopRiding();
        }

        if (this.esc != null) {
            this.esc.discard();
            this.esc = null;
        }

        this.p.teleportTo(this.level, at.x, at.y, at.z, Set.of(), yaw, 0.0F, true);
    }

    /** Поставить игрока в позу на месте. */
    void pose(Vec3 at, float yaw, int mode) {
        if (this.esc == null) {
            this.hold(at, yaw, mode);
        } else {
            this.esc.stop();
            this.esc.snapTo(at.x, at.y, at.z, yaw, 0.0F);
            this.esc.mode(mode);
        }
    }

    Scene seat(Vec3 at, float yaw) {
        return this.run(() -> {
            if (this.esc == null) {
                this.hold(at, yaw, EscortEntity.SIT);
            }

            this.esc.mode(EscortEntity.SIT);
            this.esc.stop();
            this.esc.snapTo(at.x, at.y, at.z, yaw, 0.0F);
        });
    }

    // ------------------------------------------------------------------ ходьба

    /** Повести по точкам: первый конвоир впереди, второй сзади. */
    Scene walk(java.util.function.Supplier<List<Vec3>> way, double speed) {
        return this.then("ведут", 1200, () -> {
            List<Vec3> l = new ArrayList<>(way.get());
            if (this.esc == null) {
                this.hold(this.p.position(), this.p.getYRot(), EscortEntity.CUFFED);
            }

            if (this.esc == null || l.isEmpty()) {
                return;
            }

            // точки проложены заранее, а стоять он может где угодно: стена на пути — обходим через дверь
            l = Walk.lay(this.level, this.esc.position(), l);
            if (Watch.on) {
                Watch.way(this, this.esc.position(), l);
            }

            l.add(0, this.esc.position());
            this.esc.mode(this.led);
            this.track = new Track(l);
            this.gone = 0.0;
            this.pace = speed;
        }, () -> this.track == null);
    }

    private void lead() {
        if (this.track == null || this.esc == null) {
            this.track = null;
            return;
        }

        this.gone += this.pace;
        double len = this.track.length();
        boolean end = this.gone >= len;
        double s = Math.min(len, this.gone);
        Vec3 at = this.track.at(s);
        this.esc.place(at, this.track.yaw(s), !end);
        this.open(at);
        // передний — справа от задержанного, задний — слева: так их и оставляет Grab
        boolean a = follow(this.front, this.track, this.tight ? s + 0.12 : s + 1.5, this.tight ? -0.72 : 0.0, s + 1.4);
        boolean b = follow(this.rear, this.track, this.tight ? s + 0.05 : s - 1.3, this.tight ? 0.72 : 0.9, s - 1.3);
        if (this.tight) {
            // держат под руку, пока идут рядом; дошли или вытянулись в дверях — опустили
            boolean bent = this.led == EscortEntity.BENT;
            boolean drag = this.led == EscortEntity.DRAG;
            Grab.act(this.front, !a || end && !bent ? Act.STAND : bent ? Act.LIFT_LEFT : drag ? Act.HAUL_LEFT : Act.HOLD_LEFT);
            Grab.act(this.rear, !b || end && !bent ? Act.STAND : bent ? Act.LIFT : drag ? Act.HAUL : Act.HOLD);
        }

        if (this.front != null) {
            this.open(this.front.position());
        }

        if (end) {
            this.track = null;
        }
    }

    /** Конвоир не прыгает на своё место в строю, а догоняет. true — идёт бок о бок. */
    static boolean follow(ModNpc npc, Track t, double s, double aside, double alone) {
        if (npc == null || !npc.isAlive()) {
            return false;
        }

        boolean side = false;
        Vec3 want = t.at(s);
        if (aside != 0.0) {
            // замыкающий идёт сбоку, если там свободно: иначе он закрывает задержанному весь вид
            double a = Math.toRadians(t.yaw(s));
            Vec3 by = want.add(Math.cos(a) * aside, 0.0, Math.sin(a) * aside);
            if (npc.level().noCollision(npc.getBoundingBox().move(by.subtract(npc.position())).inflate(-0.05, 0.0, -0.05).move(0.0, 0.1, 0.0))) {
                want = by;
                side = true;
            } else {
                // боком не пройти (дверь, лестница): один впереди, другой сзади
                want = t.at(alone);
            }
        }

        Vec3 d = want.subtract(npc.position());
        double l = d.length();
        if (l > 1.6 && l < 48.0) {
            // отстал: догоняет бегом и в обход стен
            Walk.toward(npc, want, 0.42);
            return false;
        }

        Vec3 next = l > 0.42 && l < 12.0 ? npc.position().add(d.scale(0.42 / l)) : want;
        double dx = next.x - npc.getX();
        double dz = next.z - npc.getZ();
        npc.stand(next, dx * dx + dz * dz > 1.0E-4 ? (float)Math.toDegrees(Math.atan2(-dx, dz)) : npc.getYRot());
        return side && l < 1.2;
    }

    /** Один участник идёт по точкам сам (судья, следователь). */
    Scene stroll(java.util.function.Supplier<ModNpc> who, List<Vec3> way, double speed) {
        Track[] t = new Track[1];
        double[] s = new double[1];
        return this.then("идёт", 400, () -> {
            ModNpc n = who.get();
            if (n != null) {
                List<Vec3> l = Walk.lay(this.level, n.position(), way);
                l.add(0, n.position());
                t[0] = new Track(l);
            }
        }, () -> {
            ModNpc n = who.get();
            if (n == null || t[0] == null) {
                return true;
            }

            s[0] += speed;
            double q = Math.min(t[0].length(), s[0]);
            n.stand(t[0].at(q), t[0].yaw(q));
            this.open(n.position());
            return s[0] >= t[0].length();
        });
    }

    // ------------------------------------------------------------------ двери

    void open(Vec3 at) {
        BlockPos c = BlockPos.containing(at.x, at.y + 0.2, at.z);
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-1, 0, -1), c.offset(1, 0, 1))) {
            BlockState st = this.level.getBlockState(q);
            if ((st.getBlock() instanceof DoorBlock || st.getBlock() instanceof FenceGateBlock) && Math.hypot(q.getX() + 0.5 - at.x, q.getZ() + 0.5 - at.z) < 1.35) {
                BlockPos key = q.immutable();
                if (!st.getValue(BlockStateProperties.OPEN)) {
                    Walk.swing(this.level, key, st, true);
                    this.doors.put(key, this.total + 26);
                } else if (this.doors.containsKey(key)) {
                    this.doors.put(key, this.total + 26);
                }
            }
        }
    }

    private void shut(boolean all) {
        this.doors.entrySet().removeIf(e -> {
            if (!all && this.total < e.getValue()) {
                return false;
            }

            BlockState st = this.level.getBlockState(e.getKey());
            if ((st.getBlock() instanceof DoorBlock || st.getBlock() instanceof FenceGateBlock) && st.getValue(BlockStateProperties.OPEN)) {
                Walk.swing(this.level, e.getKey(), st, false);
            }

            return true;
        });
    }

    // ------------------------------------------------------------------ экран и звук

    void fade(String text) {
        ServerPlayNetworking.send(this.p, new FadePayload(1, text));
    }

    void show() {
        ServerPlayNetworking.send(this.p, new FadePayload(2, ""));
    }

    /** Толчок: уложили, приложили о капот. */
    void jolt(double power) {
        ServerPlayNetworking.send(this.p, new FadePayload(FadePayload.SHAKE, String.valueOf(power)));
    }

    static void title(ServerPlayer p, Component big, Component small, int stay) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(4, stay, 10));
        p.connection.send(new ClientboundSetSubtitleTextPacket(small));
        p.connection.send(new ClientboundSetTitleTextPacket(big));
    }

    void sound(SoundEvent s, float volume, float pitch) {
        this.level.playSound(null, this.p.getX(), this.p.getY(), this.p.getZ(), s, SoundSource.PLAYERS, volume, pitch);
    }

    // ------------------------------------------------------------------ пол

    /** Твёрдый пол под ногами: чтобы не класть человека в воздухе. */
    static Vec3 ground(ServerLevel level, Entity e) {
        if (e.getVehicle() instanceof EscortEntity v) {
            // на коленях и лёжа ноги игрока ниже пола — смотрим по тому, кто его держит
            e = v;
        }

        BlockPos q = e.blockPosition();
        for (int i = 0; i < 24; i++) {
            BlockPos b = q.below(i);
            if (!level.getBlockState(b.below()).getCollisionShape(level, b.below()).isEmpty()) {
                return new Vec3(e.getX(), Math.min(e.getY(), WalkNodeEvaluator.getFloorLevel(level, b)), e.getZ());
            }
        }

        return e.position();
    }
}

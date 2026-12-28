package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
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

    // ------------------------------------------------------------------ приёмы

    /** На колени и лицом вниз; подсечка; залом руки; бросок через бедро; лицом на капот; к стене; группа захвата. */
    static final int KNEES = 0;
    static final int SWEEP = 1;
    static final int LOCK = 2;
    static final int THROW = 3;
    static final int HOOD = 4;
    static final int WALL = 5;
    static final int STORM = 6;
    /** Проверка: каким приёмом брать; −1 — как выйдет. */
    public static int forced = -1;
    /** Проверка: каким взяли в последний раз. */
    public static int last = -1;
    private static final java.util.Map<java.util.UUID, Integer> WAS = new java.util.HashMap<>();

    static void reset() {
        WAS.clear();
        forced = -1;
        last = -1;
    }

    /** Как берут: сдался ли сам, насколько опасен (Crime.danger), кто ещё рядом и у какой машины. */
    static final class Manner {
        final boolean calmly;
        final int danger;
        PatrolCarEntity car;
        /** Третий, четвёртый…: держат на прицеле и прикрывают. */
        java.util.List<? extends ModNpc> more = java.util.List.of();
        /** Дальше ведут согнутым, «ласточкой». */
        boolean bent;
        private int style;
        /** Успел упереться или, наоборот, обмяк. */
        private boolean brace;
        private boolean soft;
        /** Капот или стена: где встать и куда смотреть. */
        private Vec3 spot;
        private float yaw;

        Manner(boolean calmly, int danger) {
            this.calmly = calmly;
            this.danger = danger;
            this.bent = danger >= 3 || danger == 2 && !calmly;
        }
    }

    /** Кто где стоит вокруг лежащего. */
    private static final class Spots {
        Vec3 at;
        float yaw;
        Vec3 pin;
        Vec3 legs;
        Vec3 feet;
        Vec3 behind;
        Vec3 front;
        Vec3 left;
        Vec3 right;

        /** Класть — так, чтобы голова и ноги не ушли в стену, а сами конвоиры не стояли в кирпичах. */
        void around(Scene s) {
            s.esc.stop();
            this.at = s.esc.position();
            this.yaw = Walk.roomy(s.level, this.at, s.esc.getYRot());
            s.esc.face(this.yaw);
            Vec3 f = forward(this.yaw);
            Vec3 l = new Vec3(f.z, 0.0, -f.x);
            this.pin = Walk.beside(s.level, this.at, l.scale(0.5).add(f.scale(0.05)));
            this.legs = Walk.beside(s.level, this.at, l.scale(-0.75).add(f.scale(-0.55)));
            this.feet = Walk.beside(s.level, this.at, f.scale(-1.2));
            this.behind = Walk.beside(s.level, this.at, f.scale(-0.85));
            this.front = Walk.beside(s.level, this.at, f.scale(1.6));
            this.left = Walk.beside(s.level, this.at, l.scale(0.66));
            this.right = Walk.beside(s.level, this.at, l.scale(-0.66));
        }
    }

    /**
     * Положить и сковать игрока. a — кто крутит, b — кто страхует (может и не быть).
     * calmly — сдался сам: без рывков; иначе — подсечка, залом или бросок.
     */
    static void player(Scene s, Supplier<? extends ModNpc> a, Supplier<? extends ModNpc> b, boolean calmly, String lie, String frisk) {
        player(s, a, b, new Manner(calmly, calmly ? 0 : 1), lie, frisk);
    }

    static void player(Scene s, Supplier<? extends ModNpc> a, Supplier<? extends ModNpc> b, Manner how, String lie, String frisk) {
        s.split(() -> {
            down(s, a::get, how);
            if (!how.calmly && s.shy) {
                react(s, a::get, how);
            }

            // приём выбирают на месте: видно, есть ли рядом стена и далеко ли капот
            s.split(() -> {
                choose(s, how);
                build(s, a::get, b::get, how, lie, frisk);
            });
        });
    }

    /** Схватили за куртку: секунда, чтобы упереться (хуже для протокола, зато честная борьба) или обмякнуть (уложат бережно). */
    private static void react(Scene s, Supplier<ModNpc> a, Manner how) {
        boolean[] was = {true};
        Vec3[] back = new Vec3[1];
        s.run(() -> {
            if (s.esc == null) {
                s.hold(Scene.ground(s.level, s.p), s.p.getYRot(), EscortEntity.STAND);
            }

            s.esc.stop();
            back[0] = Walk.beside(s.level, s.esc.position(), forward(s.esc.getYRot()).scale(-0.75));
        });
        s.then("хватают", 50, null, () -> near(a.get(), back[0], 0.26, s.esc.position()));
        s.run(() -> {
            act(a.get(), Act.HOLD);
            s.jolt(0.7);
            noise(s.level, s.esc.position(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.8F);
            Scene.title(s.p, Component.literal("СХВАТИЛИ!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Прыжок — упереться · Присесть — обмякнуть").withStyle(ChatFormatting.YELLOW), 34);
        });
        s.then("реакция", 30, null, () -> {
            net.minecraft.world.entity.player.Input i = s.p.getLastClientInput();
            how.brace |= i.jump() && !was[0];
            how.soft |= i.shift();
            was[0] = i.jump();
            return how.brace || how.soft;
        });
        s.split(() -> {
            if (how.brace) {
                // упёрся: тянут туда-сюда, второй подхватывает
                for (int i = 0; i < 3; i++) {
                    int k = i;
                    s.run(() -> {
                        Vec3 at = s.esc.position();
                        Vec3 to = Walk.beside(s.level, at, forward(s.esc.getYRot()).scale(k % 2 == 0 ? 0.45 : -0.4));
                        s.esc.place(to, s.esc.getYRot(), true);
                        s.jolt(0.9);
                        noise(s.level, at, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.6F + k * 0.12F);
                    }).pause(7);
                }

                s.run(() -> {
                    s.esc.stop();
                    s.speak(a.get(), Lines.pick(s.p, "grab.brace"));
                    LawData.Record r = Custody.rec(s.p);
                    r.resisted++;
                    Custody.dirty(s.p);
                }).pause(8);
            } else if (how.soft) {
                s.run(() -> {
                    s.speak(a.get(), Lines.pick(s.p, "grab.soft"));
                    whisper(s, "grab.soft.feel");
                }).pause(12);
            }
        });
    }

    /** Забор, фонтан, дерево, крыша, вода: там не крутят — сперва стаскивают на ровное место. */
    private static void down(Scene s, Supplier<ModNpc> a, Manner how) {
        Vec3 from = s.esc == null ? Scene.ground(s.level, s.p) : s.esc.position();
        ModNpc cop = a.get();
        Vec3 to = Walk.yard(s.level, from, cop);
        if (to == null) {
            return;
        }

        boolean wet = !s.level.getFluidState(net.minecraft.core.BlockPos.containing(from.x, from.y + 0.1, from.z)).isEmpty();
        // с середины крыши до края доходят сами, стаскивают уже оттуда
        Vec3 edge = wet || from.y - to.y < 1.0 ? from : Walk.edge(s.level, from, to);
        Vec3 at = edge.distanceTo(from) > 0.8 ? edge : from;
        double high = at.y - to.y;
        Vec3 out = new Vec3(to.x - from.x, 0.0, to.z - from.z).normalize();
        float yaw = (float)Math.toDegrees(Math.atan2(-out.x, out.z));
        Vec3[] foot = new Vec3[1];
        s.run(() -> {
            if (s.esc == null) {
                s.hold(from, yaw, how.calmly ? EscortEntity.HANDS : EscortEntity.STAND);
            }

            s.esc.stop();
            s.esc.face(yaw);
            foot[0] = Walk.beside(s.level, to, out.scale(1.5));
            s.speak(a.get(), Lines.pick(s.p, wet ? "grab.wet" : high > 2.6 ? "grab.roof" : "grab.fence"));
        });
        int[] w = {0};
        s.then("снизу", 160, null, () -> {
            boolean there = at == from;
            if (!there) {
                Vec3 h = s.esc.position();
                double l = Math.hypot(at.x - h.x, at.z - h.z);
                there = l < 0.14 || ++w[0] > 140;
                if (there) {
                    s.esc.place(at, yaw, false);
                } else {
                    double k = Math.min(1.0, 0.13 / l);
                    Vec3 v = Walk.floor(s.level, new Vec3(h.x + (at.x - h.x) * k, h.y, h.z + (at.z - h.z) * k));
                    s.esc.place(Math.abs(v.y - h.y) < 1.1 ? v : new Vec3(v.x, h.y, v.z), yaw, true);
                }
            }

            return near(a.get(), foot[0], 0.24, s.esc.position()) & there;
        });
        s.run(() -> {
            act(a.get(), Act.HAUL);
            s.esc.place(at, yaw, false);
            s.mode(high > 0.4 ? EscortEntity.THROWN : EscortEntity.DRAG);
            noise(s.level, at, wet ? SoundEvents.PLAYER_SPLASH : SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.9F, 0.8F);
        });
        int[] t = {0};
        // из фонтана или ямы сперва поднимают через бортик
        double rim = Walk.lift(s.level, at, to);
        int time = (int)Math.max(9.0, Math.min(28.0, 7.0 + Math.hypot(to.x - at.x, to.z - at.z) * 1.4 + Math.max(0.0, high) + rim * 4.0));
        s.then("стаскивают", 40, null, () -> {
            double k = Math.min(1.0, ++t[0] / (double)time);
            double go = k;
            double y;
            if (rim > 0.0) {
                // вверх — через край — вниз
                go = Math.max(0.0, (k - 0.35) / 0.65);
                double fall = Math.max(0.0, (go - 0.6) / 0.4);
                y = k < 0.35 ? at.y + rim * k / 0.35 : at.y + rim + (to.y - at.y - rim) * fall * fall;
            } else {
                // в стороны ровно, вниз — как падают
                y = high > 0.0 ? at.y - high * k * k : at.y - high * k;
            }

            s.esc.place(new Vec3(at.x + (to.x - at.x) * go, y, at.z + (to.z - at.z) * go), yaw, false);
            return k >= 1.0;
        });
        s.run(() -> {
            s.esc.place(to, yaw, false);
            thud(s, to, high > 2.6 ? 3.0 : 1.4);
            act(a.get(), Act.STAND);
            whisper(s, "grab.landed");
        }).pause(6);
        s.run(() -> s.mode(how.calmly ? EscortEntity.HANDS : EscortEntity.COWER)).pause(8);
    }

    private static void choose(Scene s, Manner how) {
        Vec3 at = s.esc == null ? Scene.ground(s.level, s.p) : s.esc.position();
        Vec3[] spot = new Vec3[2];
        float[] yaw = new float[2];
        spot[0] = hood(s.level, at, how.car, yaw);
        spot[1] = wall(s.level, at, yaw);
        java.util.List<Integer> l = new java.util.ArrayList<>();
        if (how.danger >= 3 && !how.more.isEmpty()) {
            l.add(STORM);
        } else if (how.calmly || how.soft) {
            if (how.danger < 2 || how.soft) {
                l.add(KNEES);
            }

            if (how.danger > 0) {
                l.add(LOCK);
            }

            if (spot[0] != null) {
                l.add(HOOD);
            }

            if (spot[1] != null) {
                l.add(WALL);
            }
        } else {
            l.add(SWEEP);
            if (!how.brace) {
                l.add(LOCK);
            }

            l.add(THROW);
            if (spot[0] != null) {
                l.add(HOOD);
            }
        }

        Integer was = WAS.get(s.who);
        if (l.size() > 1) {
            l.remove(was);
        }

        how.style = l.get(s.p.getRandom().nextInt(l.size()));
        if (forced >= 0 && !(forced == HOOD && spot[0] == null) && !(forced == WALL && spot[1] == null)) {
            how.style = forced;
        }

        WAS.put(s.who, how.style);
        last = how.style;
        if (how.style == HOOD || how.style == WALL) {
            how.spot = spot[how.style == HOOD ? 0 : 1];
            how.yaw = yaw[how.style == HOOD ? 0 : 1];
        }
    }

    /** Место у капота, куда можно подвести напрямую; null — машины рядом нет. */
    private static Vec3 hood(ServerLevel level, Vec3 at, PatrolCarEntity car, float[] yaw) {
        if (car == null || !car.isAlive() || car.position().distanceTo(at) > 11.0) {
            return null;
        }

        Vec3 best = null;
        for (int k = 0; k < 3; k++) {
            Vec3 v = car.hood(k);
            Vec3 q = Walk.stand(level, at, v.subtract(at));
            if (q == null || Math.abs(q.y - car.getY()) > 0.3 || best != null && best.distanceTo(at) < q.distanceTo(at)) {
                continue;
            }

            boolean clear = true;
            for (int i = 0; i <= 10; i++) {
                Vec3 p = at.lerp(q, i / 10.0);
                clear &= !car.inside(p, 0.15);
            }

            if (clear) {
                best = q;
                yaw[0] = car.hoodYaw(k);
            }
        }

        return best;
    }

    /** Ближайшая глухая стена в два блока, к которой есть прямой путь. */
    private static Vec3 wall(ServerLevel level, Vec3 at, float[] yaw) {
        net.minecraft.core.BlockPos c = net.minecraft.core.BlockPos.containing(at.x, at.y + 0.2, at.z);
        Vec3 best = null;
        double bd = 5.2;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                Vec3 v = new Vec3(c.getX() + dx + 0.5, at.y, c.getZ() + dz + 0.5);
                double d = Math.hypot(v.x - at.x, v.z - at.z);
                if (d < 1.0 || d >= bd) {
                    continue;
                }

                for (net.minecraft.core.Direction q : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    net.minecraft.core.BlockPos w = c.offset(dx + q.getStepX(), 0, dz + q.getStepZ());
                    if (!solid(level, w, q) || !solid(level, w.above(), q)) {
                        continue;
                    }

                    Vec3 stand = Walk.stand(level, at, v.subtract(at));
                    if (stand != null && Math.abs(stand.y - at.y) < 0.3 && Walk.stand(level, stand, new Vec3(-q.getStepX(), 0.0, -q.getStepZ())) != null) {
                        best = stand;
                        bd = d;
                        yaw[1] = q.toYRot();
                    }

                    break;
                }
            }
        }

        return best;
    }

    private static boolean solid(ServerLevel level, net.minecraft.core.BlockPos w, net.minecraft.core.Direction to) {
        BlockState st = level.getBlockState(w);
        return st.isFaceSturdy(level, w, to.getOpposite()) && !(st.getBlock() instanceof net.minecraft.world.level.block.DoorBlock);
    }

    private static void build(Scene s, Supplier<ModNpc> a, Supplier<ModNpc> b, Manner how, String lie, String frisk) {
        Spots q = new Spots();
        s.run(() -> {
            if (s.esc == null) {
                s.hold(Scene.ground(s.level, s.p), s.p.getYRot(), how.calmly ? EscortEntity.HANDS : EscortEntity.STAND);
            }

            q.around(s);
        });
        String search = frisk;
        switch (how.style) {
            case KNEES -> knees(s, q, a, b);
            case LOCK -> lock(s, q, a, b, true);
            case THROW -> toss(s, q, a, b);
            case HOOD -> {
                hood(s, q, a, b, how, frisk);
                search = null;
            }
            case WALL -> {
                wall(s, q, a, b, how, frisk);
                search = null;
            }
            case STORM -> storm(s, q, a, b, how);
            default -> sweep(s, q, a, b, how);
        }

        lay(s, q, a, b, how, lie, search);
    }

    /** Сдался: на колени, руки за голову, потом лицом вниз. */
    private static void knees(Scene s, Spots q, Supplier<ModNpc> a, Supplier<ModNpc> b) {
        s.run(() -> act(b.get(), Act.STAND));
        s.then("подходят", 110, null, () -> near(a.get(), q.behind, 0.2, q.at) & near(b.get(), q.front, 0.2, q.at));
        s.run(() -> {
            act(a.get(), Act.FRISK);
            s.mode(EscortEntity.KNEEL);
            noise(s.level, q.at, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.9F);
        }).pause(22);
    }

    /** Подсечка: удар под ноги — и вы уже внизу. */
    private static void sweep(Scene s, Spots q, Supplier<ModNpc> a, Supplier<ModNpc> b, Manner how) {
        s.run(() -> act(b.get(), Act.SWING));
        s.then("подходят", 110, null, () -> near(a.get(), q.behind, 0.24, q.at) & near(b.get(), q.front, 0.24, q.at));
        s.run(() -> {
            ModNpc n = b.get() == null ? a.get() : b.get();
            if (n != null) {
                n.swing(InteractionHand.MAIN_HAND, true);
            }

            whisper(s, "grab.sweep");
            noise(s.level, q.at, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.7F);
        }).pause(4);
    }

    /** Залом: заходят сбоку, рука уходит за лопатку, дальше ноги сгибаются сами. */
    private static void lock(Scene s, Spots q, Supplier<ModNpc> a, Supplier<ModNpc> b, boolean word) {
        s.then("заходят сбоку", 110, null, () -> near(a.get(), q.left, 0.24, q.at) & near(b.get(), q.front, 0.2, q.at));
        s.run(() -> {
            turn(a.get(), q.yaw);
            act(a.get(), Act.LIFT);
            act(b.get(), Act.GUARD);
            s.mode(EscortEntity.LOCK);
            s.jolt(0.7);
            if (word) {
                whisper(s, "grab.lock");
            }

            noise(s.level, q.at, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.7F);
            noise(s.level, q.at, SoundEvents.PLAYER_HURT, 0.35F, 0.9F);
        }).pause(18);
    }

    /** Бросок через бедро: небо, земля, снова небо. */
    private static void toss(Scene s, Spots q, Supplier<ModNpc> a, Supplier<ModNpc> b) {
        Vec3[] close = new Vec3[1];
        s.run(() -> close[0] = Walk.beside(s.level, q.at, forward(q.yaw).scale(0.62)));
        s.then("вплотную", 110, null, () -> near(a.get(), close[0], 0.26, q.at) & near(b.get(), q.behind, 0.2, q.at));
        s.run(() -> {
            // разворачивается спиной и подсаживает на бедро
            turn(a.get(), q.yaw);
            act(a.get(), Act.CARRY);
            noise(s.level, q.at, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.8F);
        }).pause(5);
        s.run(() -> {
            act(a.get(), Act.LACE);
            s.mode(EscortEntity.THROWN);
            noise(s.level, q.at, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.6F);
        }).pause(8);
        s.run(() -> {
            thud(s, q.at, 2.6);
            act(a.get(), Act.GUARD);
            whisper(s, "grab.throw");
            s.level.sendParticles(ParticleTypes.CRIT, q.at.x, q.at.y + 0.5, q.at.z, 12, 0.4, 0.2, 0.4, 0.1);
        }).pause(16);
    }

    /** Лицом на капот: звонко, обыск тут же, потом всё равно на землю. */
    private static void hood(Scene s, Spots q, Supplier<ModNpc> a, Supplier<ModNpc> b, Manner how, String frisk) {
        lock(s, q, a, b, false);
        march(s, () -> java.util.List.of(how.spot), EscortEntity.LOCK, 0.17, a, b, true);
        s.run(() -> {
            s.esc.stop();
            s.esc.setPos(how.spot);
            s.esc.face(how.yaw);
            q.at = how.spot;
            Vec3 f = forward(how.yaw);
            Vec3 l = new Vec3(f.z, 0.0, -f.x);
            q.left = Walk.beside(s.level, how.spot, l.scale(0.66).add(f.scale(-0.05)));
            q.behind = Walk.beside(s.level, how.spot, f.scale(-0.8).add(l.scale(-0.2)));
        }).pause(3);
        s.run(() -> s.mode(EscortEntity.HOOD)).pause(4);
        s.run(() -> {
            noise(s.level, how.spot, SoundEvents.IRON_DOOR_CLOSE, 1.0F, 0.6F);
            noise(s.level, how.spot, SoundEvents.ANVIL_LAND, 0.22F, 1.5F);
            s.jolt(2.0);
            whisper(s, "grab.hood");
        });
        s.then("у капота", 40, null, () -> near(a.get(), q.left, 0.2, how.spot) & near(b.get(), q.behind, 0.2, how.spot));
        s.run(() -> {
            turn(a.get(), how.yaw);
            act(a.get(), Act.LIFT);
            ModNpc n = b.get();
            if (frisk != null && n != null) {
                act(n, Act.FRISK);
                s.speak(n, frisk);
            }
        }).pause(frisk == null ? 14 : 38);
        s.run(() -> s.speak(a.get(), Lines.pick(s.p, "grab.hood.down"))).pause(20);
        back(s, q, a, b, how, 1.25);
    }

    /** К стене: сам дошёл, ладони выше головы, ноги шире — обыск; потом на землю. */
    private static void wall(Scene s, Spots q, Supplier<ModNpc> a, Supplier<ModNpc> b, Manner how, String frisk) {
        s.run(() -> s.speak(a.get(), Lines.pick(s.p, "grab.wall.order"))).pause(16);
        march(s, () -> java.util.List.of(how.spot), EscortEntity.HANDS, 0.12, a, b, false);
        s.run(() -> {
            s.esc.stop();
            s.esc.setPos(how.spot);
            s.esc.face(how.yaw);
            q.at = how.spot;
            Vec3 f = forward(how.yaw);
            Vec3 l = new Vec3(f.z, 0.0, -f.x);
            q.left = Walk.beside(s.level, how.spot, l.scale(0.8).add(f.scale(-0.35)));
            q.behind = Walk.beside(s.level, how.spot, f.scale(-0.8).add(l.scale(-0.15)));
            s.mode(EscortEntity.WALL);
            noise(s.level, how.spot, SoundEvents.PLAYER_ATTACK_WEAK, 1.0F, 0.8F);
        });
        s.then("у стены", 60, null, () -> near(a.get(), q.left, 0.18, how.spot) & near(b.get(), q.behind, 0.18, how.spot));
        s.run(() -> {
            // носком ботинка — по щиколотке: шире!
            act(a.get(), Act.GUARD);
            whisper(s, "grab.wall");
            s.jolt(0.8);
            noise(s.level, how.spot, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.6F, 1.3F);
        }).pause(18);
        s.run(() -> {
            ModNpc n = b.get() == null ? a.get() : b.get();
            act(n, Act.FRISK);
            if (frisk != null) {
                s.speak(n, frisk);
            }
        }).pause(frisk == null ? 18 : 40);
        s.run(() -> {
            act(b.get(), Act.GUARD);
            s.speak(a.get(), Lines.pick(s.p, "grab.wall.down"));
        }).pause(16);
        s.run(() -> {
            turn(a.get(), how.yaw);
            act(a.get(), Act.LIFT);
            s.mode(EscortEntity.LOCK);
            noise(s.level, how.spot, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.8F);
        }).pause(8);
        back(s, q, a, b, how, 1.3);
    }

    /** Отвести от капота или стены спиной вперёд, чтобы было куда положить. */
    private static void back(Scene s, Spots q, Supplier<ModNpc> a, Supplier<ModNpc> b, Manner how, double far) {
        Vec3[] to = new Vec3[1];
        s.run(() -> {
            Vec3 v = Walk.stand(s.level, how.spot, forward(how.yaw).scale(-far));
            to[0] = v == null ? how.spot : v;
            s.mode(EscortEntity.LOCK);
            act(b.get(), Act.STAND);
        });
        s.then("назад", 30, null, () -> {
            Vec3 d = to[0].subtract(s.esc.position());
            double l = d.length();
            s.esc.place(l < 0.14 ? to[0] : s.esc.position().add(d.scale(0.13 / l)), how.yaw, l > 0.14);
            Vec3 f = forward(how.yaw);
            near(a.get(), Walk.beside(s.level, s.esc.position(), new Vec3(f.z, 0.0, -f.x).scale(0.66)), 0.2, s.esc.position().add(f.scale(3.0)));
            near(b.get(), Walk.beside(s.level, s.esc.position(), new Vec3(f.z, 0.0, -f.x).scale(-1.0).add(f.scale(-0.6))), 0.2, s.esc.position());
            return l < 0.14;
        });
        s.run(() -> q.around(s));
    }

    /** Группа захвата: вспышка, дым, щитом в спину — и пятеро на одного. */
    private static void storm(Scene s, Spots q, Supplier<ModNpc> a, Supplier<ModNpc> b, Manner how) {
        s.run(() -> {
            act(a.get(), Act.SHIELD);
            act(b.get(), Act.SHIELD);
            s.speak(a.get(), Lines.pick(s.p, "grab.storm"));
            Vec3 f = q.at.add(forward(q.yaw).scale(1.4));
            s.level.sendParticles(ParticleTypes.FIREWORK, f.x, f.y + 0.6, f.z, 60, 0.15, 0.2, 0.15, 0.28);
            s.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, f.x, f.y + 0.3, f.z, 26, 1.1, 0.3, 1.1, 0.012);
            s.level.sendParticles(ParticleTypes.LARGE_SMOKE, f.x, f.y + 0.3, f.z, 30, 1.2, 0.4, 1.2, 0.02);
            noise(s.level, q.at, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.6F, 0.6F);
            noise(s.level, q.at, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0F, 1.6F);
            s.jolt(3.0);
            Scene.title(s.p, Component.literal("РАБОТАЕТ СПЕЦНАЗ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Лежать! Лежать! Лежать!").withStyle(ChatFormatting.YELLOW), 34);
        }).pause(6);
        s.run(() -> s.mode(EscortEntity.COWER));
        s.then("штурм", 90, null, () -> {
            boolean ok = near(a.get(), q.behind, 0.42, q.at) & near(b.get(), q.feet, 0.42, q.at);
            for (int i = 0; i < how.more.size(); i++) {
                ModNpc n = how.more.get(i);
                near(n, around(s, q, i), 0.38, q.at);
                act(n, i % 2 == 0 ? Act.AIM : Act.SHIELD);
            }

            return ok;
        });
        s.run(() -> {
            ModNpc n = a.get();
            if (n != null) {
                n.swing(InteractionHand.MAIN_HAND, true);
            }

            noise(s.level, q.at, SoundEvents.SHIELD_BLOCK.value(), 1.2F, 0.7F);
        }).pause(2);
    }

    /** Кольцо вокруг лежащего: у головы, сбоку, с другого бока. */
    private static Vec3 around(Scene s, Spots q, int i) {
        double[] turn = {8.0, 100.0, -100.0, 45.0, -45.0};
        return Walk.beside(s.level, q.at, forward(q.yaw + (float)turn[i % turn.length]).scale(1.9));
    }

    /** Общий конец: лицом вниз, колено на спину, руки назад, щёлк, щёлк, обыск, подняли под руки. */
    private static void lay(Scene s, Spots q, Supplier<ModNpc> a, Supplier<ModNpc> b, Manner how, String lie, String frisk) {
        boolean hard = how.danger >= 2 || how.style == STORM;
        s.run(() -> {
            s.mode(EscortEntity.PRONE);
            if (how.style != STORM) {
                s.speak(a.get(), lie);
            }
        }).pause(6);
        s.run(() -> {
            thud(s, q.at, how.style == STORM ? 3.4 : how.style == KNEES ? 0.7 : how.style == THROW ? 0.9 : 2.0);
            act(b.get(), Act.STAND);
        });
        s.then("колено на спину", 34, null, () -> near(a.get(), q.pin, 0.18, q.at) & (!hard || near(b.get(), q.feet, 0.2, q.at)));
        s.run(() -> {
            act(a.get(), Act.PIN);
            if (hard) {
                // второй сидит на ногах
                act(b.get(), Act.LEGS);
            }

            s.jolt(0.8);
            noise(s.level, q.at, SoundEvents.PLAYER_ATTACK_WEAK, 0.7F, 0.7F);
        }).pause(how.style == STORM ? 8 : 16);
        // руки назад, по одной
        s.run(() -> {
            s.mode(EscortEntity.DOWN);
            noise(s.level, q.at, SoundEvents.CHAIN_PLACE, 1.0F, 1.5F);
            Scene.title(s.p, Component.empty(), Component.literal("*щёлк*").withStyle(ChatFormatting.GRAY), 14);
        }).pause(how.style == STORM ? 7 : 13);
        s.run(() -> {
            noise(s.level, q.at, SoundEvents.CHAIN_PLACE, 1.0F, 1.9F);
            Scene.title(s.p, Component.empty(), Component.literal("*щёлк* — наручники на обеих руках").withStyle(ChatFormatting.GRAY), 26);
        }).pause(10);
        if (how.style == STORM) {
            s.run(() -> s.speak(a.get(), Lines.pick(s.p, "grab.storm.done"))).pause(24);
        }

        if (frisk != null) {
            s.then("обыск", 30, null, () -> near(b.get(), q.legs, 0.18, q.at));
            s.run(() -> {
                act(b.get(), Act.FRISK);
                s.speak(b.get(), frisk);
            }).pause(34);
        }

        s.then("поднимают", 26, null, () -> near(a.get(), q.left, 0.2, q.at.add(forward(q.yaw))) & near(b.get(), q.right, 0.2, q.at.add(forward(q.yaw))));
        s.run(() -> {
            turn(a.get(), q.yaw);
            turn(b.get(), q.yaw);
            act(a.get(), how.bent ? Act.LIFT : Act.HOLD);
            act(b.get(), how.bent ? Act.LIFT_LEFT : Act.HOLD_LEFT);
            s.led = how.bent ? EscortEntity.BENT : EscortEntity.CUFFED;
            s.mode(s.led);
            s.tight = true;
            noise(s.level, q.at, SoundEvents.ARMOR_EQUIP_CHAIN.value(), 1.0F, 0.9F);
            if (how.bent) {
                s.speak(a.get(), Lines.pick(s.p, "grab.bent"));
            }

            for (ModNpc n : how.more) {
                act(n, Act.GUARD);
            }
        }).pause(how.bent ? 20 : 12);
    }

    /** Недалеко, до стены или до капота: held — держат за заломленную руку, иначе идут за спиной. */
    private static void march(Scene s, Supplier<java.util.List<Vec3>> way, int mode, double speed, Supplier<ModNpc> a, Supplier<ModNpc> b, boolean held) {
        com.mavmavcat.domkredit.entity.Track[] t = new com.mavmavcat.domkredit.entity.Track[1];
        double[] gone = {0.0};
        s.then("ведут рядом", 190, () -> {
            java.util.List<Vec3> l = new java.util.ArrayList<>(Walk.lay(s.level, s.esc.position(), way.get()));
            l.add(0, s.esc.position());
            t[0] = new com.mavmavcat.domkredit.entity.Track(l);
            s.mode(mode);
        }, () -> {
            double len = t[0].length();
            if (len < 0.05) {
                return true;
            }

            gone[0] += speed;
            double q = Math.min(len, gone[0]);
            boolean end = gone[0] >= len;
            s.esc.place(t[0].at(q), t[0].yaw(q), !end);
            boolean x = Scene.follow(a.get(), t[0], held ? q + 0.02 : q - 1.0, held ? 0.66 : 0.6, q - 1.2);
            Scene.follow(b.get(), t[0], q - 1.2, -0.6, q - 1.5);
            act(a.get(), held && x ? Act.LIFT : Act.GUARD);
            return end;
        });
    }

    private static void turn(ModNpc n, float yaw) {
        if (n != null) {
            n.look(yaw, 0.0F);
        }
    }

    private static void thud(Scene s, Vec3 at, double shake) {
        noise(s.level, at, SoundEvents.PLAYER_BIG_FALL, 0.9F, 0.9F);
        dust(s.level, at);
        s.jolt(shake);
    }

    /** Что чувствует задержанный: строка под прицелом, без чата. */
    private static void whisper(Scene s, String key) {
        Scene.title(s.p, Component.empty(), Component.literal(Lines.pick(s.p, key)).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 30);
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
                guard.bubble(shout);
                t[0] = 1;
                if (who.act() == Act.OUT || who.act() == Act.LIE) {
                    // уже лежит: только перевернуть
                    who.act(Act.PRONE);
                    t[0] = 3;
                } else {
                    who.act(Act.HANDS);
                }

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

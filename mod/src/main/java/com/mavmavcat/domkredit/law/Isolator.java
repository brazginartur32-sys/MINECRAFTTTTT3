package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.grid.Plot;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Под замком — в одиночке колонии и в изоляторе участка. Койка (днём — на свой страх и риск), перестук с соседом, «Выходи» по сроку.
 * И тревога: про запертого помнят, за ним прибегают двое, подхватывают под мышки — и бегом в подвал, а после отбоя ведут обратно.
 */
final class Isolator {
    /** Середина койки в одиночке; смотрит лежащий от изголовья к ногам. */
    private static final double[] BUNK = {95.0, 1.56, 35.5};
    private static final double[] STAND = {92.5, 1.0, 36.6};
    private static final double[] DOOR = {88.5, 1.0, 36.5};
    /** За кем в эту тревогу уже прибегали. */
    private static final Set<UUID> MET = new HashSet<>();

    private Isolator() {
    }

    static void reset() {
        MET.clear();
    }

    private static Vec3 at(Scene e, double[] q) {
        return Campus.at(e.server, q[0], q[1], q[2]);
    }

    /** Он в своей одиночке? */
    static boolean inside(ServerPlayer p) {
        double[] q = Colony.local(p);
        return Colony.box(q, 88, 34, 96, 38) && q[1] > -0.5 && q[1] < 5.0;
    }

    /** Кто сейчас на обходе; null — все заняты. */
    private static OfficerEntity inspector(Event e) {
        for (int i : new int[]{Life.KABAN, Life.BOYKO}) {
            if (Life.has(e.p, i)) {
                return e.lend(i);
            }
        }

        return null;
    }

    /** Шаги в коридоре: чем ближе, тем громче. */
    private static void steps(Event e, OfficerEntity o, Vec3 to) {
        double d = o == null ? 99.0 : o.position().distanceTo(to);
        if (d < 18.0 && e.age % 8 == 0) {
            e.level.playSound(null, BlockPos.containing(to), SoundEvents.STONE_STEP, net.minecraft.sounds.SoundSource.BLOCKS, (float)(1.5 - d / 16.0), 0.7F);
        }
    }

    /** Далёкий взрыв: пол дрогнул, с потолка сыплется. */
    static void rumble(Scene e, double power) {
        e.sound(SoundEvents.GENERIC_EXPLODE.value(), 0.9F, 0.5F);
        e.jolt(power);
        for (int i = 0; i < 7; i++) {
            double x = e.p.getX() + e.p.getRandom().nextDouble() * 5.0 - 2.5;
            double z = e.p.getZ() + e.p.getRandom().nextDouble() * 5.0 - 2.5;
            e.level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.STONE_BRICKS.defaultBlockState()), x, e.p.getY() + 2.3, z, 3, 0.3, 0.0, 0.3, 0.0);
        }
    }

    // ------------------------------------------------------------------ что можно потрогать

    static void tap(ServerPlayer p, BlockState st) {
        if (LifeWar.alarm()) {
            Colony.info(p, "Тревога! За вами уже бегут", ChatFormatting.RED);
        } else if (st.getBlock() instanceof BedBlock) {
            if (Colony.period(p.level().getServer()) == Colony.P_NIGHT) {
                Colony.sleep(p);
            } else {
                Life.start(p, nap(p));
            }
        } else if (st.getBlock() instanceof DoorBlock || st.is(Blocks.IRON_BARS)) {
            Life.start(p, LifeDay.sorry(p));
        } else if (st.is(Blocks.CAULDRON) || st.getBlock() instanceof LayeredCauldronBlock) {
            Colony.sound(p, SoundEvents.CHAIN_HIT, 0.8F, 0.7F);
            Colony.info(p, "Параша. Без подробностей.", ChatFormatting.GRAY);
        } else {
            Life.start(p, knock(p));
        }
    }

    /** Днём койка — нарушение: время на ней летит быстрее, но обход ходит как раз тогда, когда глаза закрылись. */
    private static Event nap(ServerPlayer p) {
        Event e = new Event(p, "койка");
        OfficerEntity[] g = new OfficerEntity[1];
        // сколько лежит; когда пойдёт обход; сколько он уже стоит у решётки
        int[] t = {0, 120 + p.getRandom().nextInt(240), 0};
        boolean[] up = {false};
        Vec3 window = Campus.at(e.server, 87.5, 1, 36.5);
        e.run(() -> {
            e.goal = "Лежите. Услышали шаги — прыжок, чтобы встать";
            e.pose(at(e, BUNK), 90.0F, EscortEntity.LIE);
            e.sound(SoundEvents.WOOL_PLACE, 1.0F, 0.7F);
            Colony.tell(p, e.line("bunk.day"));
        });
        e.then("лежит", 2400, null, () -> {
            if (LifeWar.alarm()) {
                // сирена: не до сна
                return true;
            }

            t[0]++;
            if (!up[0] && t[0] > 14 && e.jump()) {
                up[0] = true;
                e.loose(at(e, STAND), 90.0F);
                e.goal = null;
                if (g[0] == null) {
                    return true;
                }
            }

            if (!up[0] && t[0] % 50 == 0) {
                p.heal(1.0F);
                e.r.shizo = Math.max(1L, e.r.shizo - Crime.HOUR / 20L);
                Custody.dirty(p);
                Colony.info(p, "Лёжа время идёт быстрее: −3 минуты карцера", ChatFormatting.GRAY);
            }

            if (g[0] == null) {
                if (t[0] >= t[1]) {
                    g[0] = inspector(e);
                    t[1] = t[0] + 160;
                }

                return false;
            }

            steps(e, g[0], window);
            if (t[2] == 0) {
                if (!e.run(g[0], window, 0.7, 1.15)) {
                    return false;
                }

                g[0].stay();
                g[0].look(Direction.EAST.toYRot(), 0.0F);
                if (!up[0]) {
                    return true;
                }

                e.mutter(g[0], "bunk.ok");
            }

            return ++t[2] > 44;
        });
        e.run(() -> {
            if (up[0] || g[0] == null || LifeWar.alarm()) {
                if (!up[0]) {
                    e.loose(at(e, STAND), 90.0F);
                }

                e.goal = null;
                return;
            }

            boolean kind = p.getRandom().nextInt(100) < 18;
            e.run(() -> {
                g[0].swing(InteractionHand.MAIN_HAND, true);
                e.sound(SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.7F, 0.8F);
                e.jolt(1.4);
                e.speak(g[0], e.line(kind ? "bunk.mercy" : "bunk.caught"));
            }).pause(14);
            e.run(() -> {
                e.loose(at(e, STAND), 90.0F);
                e.goal = null;
                if (!kind) {
                    e.r.shizo += Crime.HOUR;
                    Custody.dirty(p);
                    Colony.tell(p, "Лежали днём: плюс час карцера.");
                }
            }).pause(30);
        });
        return e;
    }

    // ------------------------------------------------------------------ перестук

    /** Тюремная азбука: сосед отстучал — повторите. Три раза подряд верно — и он расскажет, что слышно на воле. */
    private static Event knock(ServerPlayer p) {
        Event e = new Event(p, "перестук");
        e.run(() -> {
            p.swing(InteractionHand.MAIN_HAND, true);
            for (int i = 0; i < 3; i++) {
                e.sound(SoundEvents.STONE_HIT, 1.0F, 0.8F + i * 0.1F);
            }
        }).pause(22);
        e.run(() -> {
            e.sound(SoundEvents.STONE_HIT, 0.8F, 0.6F);
            Colony.tell(p, e.line("knock.hello"));
        }).pause(34);
        round(e, 1, 2 + p.getRandom().nextInt(2));
        return e;
    }

    private static void round(Event e, int k, int n) {
        ServerPlayer p = e.p;
        Vec3 wall = Campus.at(e.server, 92.5, 2.2, 38.9);
        int half = 1 + p.getRandom().nextInt(n - 1);
        e.run(() -> e.goal = "Слушайте стену: сосед стучит");
        for (int i = 1; i <= n; i++) {
            e.run(() -> {
                e.level.playSound(null, BlockPos.containing(wall), SoundEvents.STONE_HIT, net.minecraft.sounds.SoundSource.BLOCKS, 1.6F, 0.55F);
                e.level.playSound(null, BlockPos.containing(wall), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), net.minecraft.sounds.SoundSource.BLOCKS, 0.7F, 0.7F);
                e.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE_BRICKS.defaultBlockState()), wall.x, wall.y, wall.z, 5, 0.2, 0.1, 0.05, 0.02);
            }).pause(i == half ? 18 : 11 - k * 2);
        }

        int[] c = new int[2];
        e.then("ответ", 260, () -> {
            e.goal = "Ваша очередь: стукните в стену столько же раз";
            e.onTap = q -> {
                c[0]++;
                c[1] = 0;
                p.swing(InteractionHand.MAIN_HAND, true);
                e.sound(SoundEvents.STONE_HIT, 1.0F, 0.95F);
                Colony.info(p, "Тук ×" + c[0], ChatFormatting.AQUA);
                return true;
            };
        }, () -> ++c[1] > (c[0] == 0 ? 150 : 32) || c[0] > n + 1);
        e.run(() -> {
            e.onTap = null;
            e.goal = null;
            if (c[0] != n) {
                Colony.tell(p, e.line(c[0] == 0 ? "knock.silent" : "knock.wrong", "n", n));
                return;
            }

            int less = new int[]{0, 10, 15, 25}[k];
            e.r.shizo = Math.max(1L, e.r.shizo - Crime.HOUR * less / 60L);
            Custody.dirty(p);
            e.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F, 0.9F + k * 0.15F);
            Colony.info(p, "Верно! −" + less + " минут карцера: за разговором время идёт", ChatFormatting.GREEN);
            if (k < 3) {
                Colony.tell(p, e.line("knock.ok"));
                e.pause(30);
                round(e, k + 1, n + 1 + p.getRandom().nextInt(2));
            } else {
                Life.rep(p, e.r, 2);
                Colony.tell(p, "Сосед: " + e.line("knock.secret"));
            }
        }).pause(12);
    }

    // ------------------------------------------------------------------ срок вышел

    /** «Выходи»: замок, дверь настежь — дальше своими ногами. */
    static Event free(ServerPlayer p) {
        Event e = new Event(p, "из ШИЗО");
        e.firm = true;
        OfficerEntity[] g = new OfficerEntity[1];
        Vec3 by = Campus.at(e.server, 86.5, 1, 35.7);
        e.run(() -> {
            g[0] = inspector(e);
            e.goal = "Срок в ШИЗО вышел: сейчас откроют";
        });
        e.then("идёт", 260, null, () -> {
            steps(e, g[0], by);
            return g[0] == null || e.run(g[0], by, 0.6, 1.4);
        });
        e.run(() -> {
            if (g[0] != null) {
                if (g[0].position().distanceTo(by) > 2.0) {
                    g[0].snapTo(by.x, by.y, by.z, 0.0F, 0.0F);
                }

                g[0].puppet();
                g[0].lookAt(p.position());
                e.speak(g[0], e.line("shizo.out"));
            }

            e.open(at(e, DOOR));
            e.sound(SoundEvents.IRON_DOOR_OPEN, 1.2F, 0.8F);
            Colony.tell(p, "Взыскания сняты, начните с чистого листа.");
            Habits.rumor(p, "back", null);
            e.goal = "Дверь открыта — выходите";
        });
        e.split(() -> {
            if (Colony.period(e.server) == Colony.P_NIGHT && g[0] != null && !LifeWar.alarm()) {
                Night.home(e, g[0]);
            } else {
                leave(e, g);
            }
        });
        return e;
    }

    /** Днём выходит сам. */
    private static void leave(Event e, OfficerEntity[] g) {
        ServerPlayer p = e.p;
        e.then("выходит", 560, null, () -> {
            if (e.age % 10 == 1) {
                // держит дверь, пока не выйдете
                e.open(at(e, DOOR));
            }

            if (e.age % 20 == 1) {
                Vec3 v = Campus.at(e.server, 82.0, 1, 39.5);
                Guide.point(p, v.x, v.y, v.z, "Выход из ШИЗО");
            }

            if (e.age == 240) {
                e.speak(g[0], e.line("shizo.stay"));
            }

            return Colony.local(p)[0] < 83.7 || LifeWar.alarm() && e.age > 160;
        });
        e.run(() -> {
            e.goal = null;
            if (Colony.local(p)[0] >= 83.7) {
                e.run(() -> e.fade("Вас вежливо выталкивают на свежий воздух")).pause(18);
                e.run(() -> e.loose(Campus.at(e.server, 82.0, 1, 39.5), 90.0F)).pause(4).run(e::show);
            }
        });
    }

    // ------------------------------------------------------------------ тревога в одиночке

    /** Раз в секунду, пока он в ШИЗО. */
    static void second(ServerPlayer p, LawData.Record r) {
        if (!LifeWar.alarm()) {
            MET.remove(p.getUUID());
            if (!inside(p) && !Life.controls(p) && !Life.firm(p) && !Custody.busy(p)) {
                // должен сидеть, а гуляет: вернули с этапа, зашёл в игру посреди двора
                fetch(p);
            }
        } else if (Life.convoy(p)) {
            // вели в карцер, а завыла сирена: разворот на месте; карцер подождёт
            if (Colony.local(p)[0] < 89.0 && MET.add(p.getUUID())) {
                Life.start(p, turned(p));
            }
        } else if (!Life.controls(p) && !Life.firm(p) && !Custody.busy(p) && MET.add(p.getUUID())) {
            if (inside(p)) {
                Life.start(p, alarm(p));
            } else {
                Life.start(p, LifeWar.siren(p, Colony.period(p.level().getServer())));
            }
        }
    }

    /** Сирена застала по дороге в карцер: под мышки, разворот — и бегом вниз. Досиживать поведут один раз, после отбоя. */
    static Event turned(ServerPlayer p) {
        Event e = new Event(p, "тревога по дороге в ШИЗО");
        e.firm = true;
        OfficerEntity[] g = new OfficerEntity[2];
        int part = Colony.period(e.server);
        double[] q = Colony.local(p);
        e.run(() -> {
            g[0] = e.lend(Life.KABAN);
            g[1] = e.lend(Life.BOYKO);
            WarService.hold(e.level, false, 1500L);
            LifeDay.title(p, "ВОЗДУШНАЯ ТРЕВОГА", ChatFormatting.RED, "Карцер отменяется… до отбоя");
            Life.closeUp(e, g);
            e.speak(g[0], e.line(LifeWar.under(q) ? "alarm.stay" : "alarm.turn"));
        }).pause(12);
        if (!LifeWar.under(q)) {
            seize(e, () -> g[0], () -> g[1]);
            e.run(() -> {
                e.led = EscortEntity.RUSH;
                e.mode(EscortEntity.RUSH);
                e.goal = "Бегом в подвал!";
            });
            if (q[0] > 83.0) {
                e.walk(() -> Life.way(e, new double[]{86.5, 37.4}, new double[]{84.5, 39.5}, new double[]{81.8, 39.5}, new double[]{81.0, 33.0}), 0.32);
            }

            boolean home = Colony.box(q, 43, 36, 61, 46);
            e.walk(() -> home ? Life.way(e, new double[]{57.0, 38.5}, new double[]{57.0, 44.6})
                : Life.way(e, new double[]{50.5, 32.6}, new double[]{50.5, 35.6}, new double[]{57.0, 38.5}, new double[]{57.0, 44.6}), 0.33);
            e.walk(() -> Life.way(e, new double[]{48.6, 44.6, CampusPlan.LOW}, new double[]{49.0, 42.0, CampusPlan.LOW}), 0.27);
        }

        e.run(() -> {
            e.letGo();
            e.speak(g[0], e.line("alarm.down"));
            e.giveBack(g[1]);
        }).pause(20);
        e.run(() -> LifeWar.below(e, part));
        return e;
    }

    private static Event alarm(ServerPlayer p) {
        Event e = new Event(p, "тревога в ШИЗО");
        e.firm = true;
        OfficerEntity[] g = new OfficerEntity[2];
        int part = Colony.period(e.server);
        e.run(() -> {
            g[0] = e.lend(Life.KABAN);
            g[1] = e.lend(Life.BOYKO);
            e.goal = "Тревога! Вы под замком — стучите в дверь";
            LifeDay.title(p, "ВОЗДУШНАЯ ТРЕВОГА", ChatFormatting.RED, "А вы под замком. Стучите в дверь!");
            // отбой не дадут, пока вы под открытым небом
            WarService.hold(e.level, false, 1700L);
        });
        locked(e, g, Campus.at(e.server, 87.4, 1, 36.5), Campus.at(e.server, 86.3, 1, 37.4), at(e, DOOR), true);
        seize(e, () -> g[0], () -> g[1]);
        e.walk(() -> Life.way(e, new double[]{88.5, 36.5}, new double[]{86.5, 37.4}, new double[]{84.5, 39.5}, new double[]{81.8, 39.5}), 0.2);
        e.run(() -> {
            e.led = EscortEntity.RUSH;
            e.mode(EscortEntity.RUSH);
            e.goal = "Бегом в подвал!";
            e.speak(g[1] == null ? g[0] : g[1], e.line("alarm.run"));
        }).pause(6);
        e.walk(() -> Life.way(e, new double[]{81.0, 33.0}, new double[]{66.0 + p.getRandom().nextInt(6), 32.4}), 0.33);
        duck(e, () -> g[0], () -> g[1]);
        e.walk(() -> Life.way(e, new double[]{50.5, 32.6}, new double[]{50.5, 35.6}, new double[]{57.0, 38.5}, new double[]{57.0, 44.6}), 0.33);
        e.walk(() -> Life.way(e, new double[]{48.6, 44.6, CampusPlan.LOW}, new double[]{49.0, 42.0, CampusPlan.LOW}), 0.27);
        e.run(() -> {
            e.letGo();
            e.speak(g[0], e.line("alarm.down"));
            e.giveBack(g[1]);
        }).pause(20);
        e.run(() -> LifeWar.below(e, part));
        return e;
    }

    /** Заперт, а сирена воет: можно колотить в дверь; слышно, как бегут; потом лязг — и свет из коридора. */
    private static void locked(Event e, OfficerEntity[] g, Vec3 first, Vec3 second, Vec3 door, boolean colony) {
        ServerPlayer p = e.p;
        int[] n = new int[1];
        e.run(() -> e.onTap = q -> {
            n[0]++;
            p.swing(InteractionHand.MAIN_HAND, true);
            e.sound(SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.6F, 0.9F + (n[0] % 3) * 0.05F);
            if (n[0] == 4) {
                Scene.title(p, Component.empty(), Component.literal("— Слышим! Не ломай дверь!").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 30);
            }

            return true;
        });
        e.then("бегут", 240, null, () -> {
            if (e.age == 60 || e.age % 90 == 80) {
                rumble(e, 1.2);
            }

            steps(e, g[0], first);
            // стучит — значит, живой: поднажали
            double fast = n[0] > 3 ? 1.75 : 1.55;
            boolean a = arrive(e, g[0], first, fast);
            boolean b = arrive(e, g[1], second, fast);
            return a && (b || e.age > 200) && e.age > 30;
        });
        e.run(() -> {
            e.onTap = null;
            Vec3[] to = {first, second};
            for (int i = 0; i < 2; i++) {
                if (g[i] != null) {
                    if (g[i].position().distanceTo(to[i]) > 4.0) {
                        g[i].snapTo(to[i].x, to[i].y, to[i].z, g[i].getYRot(), 0.0F);
                    }

                    g[i].puppet();
                }
            }

            e.open(door);
            e.sound(SoundEvents.IRON_DOOR_OPEN, 1.3F, 0.8F);
            e.speak(g[0], e.line(n[0] > 3 ? "alarm.knock" : colony ? "alarm.shizo" : "alarm.jail"));
        }).pause(8);
    }

    /** Добежал — стоит, а не топает обратно на пост. */
    private static boolean arrive(Event e, OfficerEntity o, Vec3 to, double speed) {
        if (o == null) {
            return true;
        }

        if (!e.run(o, to, 0.8, speed)) {
            return false;
        }

        o.stay();
        return true;
    }

    /** Вбежали, подхватили под мышки, ноги — как получится. */
    private static void seize(Event e, Supplier<OfficerEntity> a, Supplier<OfficerEntity> b) {
        Vec3[] at = new Vec3[3];
        e.run(() -> {
            if (e.esc == null) {
                e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.COWER);
            } else {
                e.mode(EscortEntity.COWER);
            }

            at[0] = e.esc == null ? e.p.position() : e.esc.position();
            Vec3 f = Grab.forward(e.p.getYRot());
            Vec3 l = new Vec3(f.z, 0.0, -f.x);
            at[1] = Walk.beside(e.level, at[0], l.scale(0.7));
            at[2] = Walk.beside(e.level, at[0], l.scale(-0.7));
        });
        e.then("вбегают", 70, null, () -> Grab.near(a.get(), at[1], 0.34, at[0]) & Grab.near(b.get(), at[2], 0.34, at[0]));
        e.run(() -> {
            e.front = b.get();
            e.rear = a.get();
            e.tight = true;
            e.led = EscortEntity.DRAG;
            e.mode(EscortEntity.DRAG);
            for (OfficerEntity o : new OfficerEntity[]{a.get(), b.get()}) {
                if (o != null) {
                    o.look(e.p.getYRot(), 0.0F);
                }
            }

            Grab.act(a.get(), Act.HAUL);
            Grab.act(b.get(), Act.HAUL_LEFT);
            e.goal = "Вас вытаскивают";
            e.jolt(1.8);
            e.sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.7F);
            Scene.title(e.p, Component.empty(), Component.literal(e.line("alarm.hands")).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 34);
        }).pause(12);
    }

    /** Свистит: все трое на землю, вспышка за стеной — живы, бегом дальше. */
    private static void duck(Event e, Supplier<OfficerEntity> a, Supplier<OfficerEntity> b) {
        e.run(() -> {
            e.sound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.6F, 0.5F);
            e.sound(SoundEvents.ELYTRA_FLYING, 0.5F, 1.7F);
            e.speak(a.get(), e.line("alarm.duck"));
        }).pause(9);
        e.run(() -> {
            e.mode(EscortEntity.PRONE);
            Grab.act(a.get(), Act.PRONE);
            Grab.act(b.get(), Act.PRONE);
            e.sound(SoundEvents.PLAYER_BIG_FALL, 0.8F, 0.9F);
        }).pause(20);
        e.run(() -> {
            // за стеной, в степи: видно зарево, на головы сыплется земля
            Vec3 v = Campus.at(e.server, 20.0 + e.p.getRandom().nextInt(60), 6.0, 84.0);
            e.level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, v.x, v.y, v.z, 2, 2.0, 1.0, 2.0, 0.0);
            e.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, v.x, v.y, v.z, 40, 3.0, 2.0, 3.0, 0.03);
            rumble(e, 3.6);
            e.sound(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.7F);
        }).pause(26);
        e.run(() -> {
            e.mode(EscortEntity.RUSH);
            Grab.act(a.get(), Act.HOLD);
            Grab.act(b.get(), Act.HOLD_LEFT);
            e.speak(b.get() == null ? a.get() : b.get(), e.line("alarm.alive"));
        }).pause(14);
    }

    // ------------------------------------------------------------------ обратно

    /** Отбой. Карцер никто не отменял — но можно поторговаться, а можно спрятаться за Лёху. */
    static void back(Event e) {
        ServerPlayer p = e.p;
        OfficerEntity[] g = new OfficerEntity[2];
        e.run(() -> {
            e.firm = true;
            e.convoy = true;
            g[0] = e.lend(Life.KABAN);
            g[1] = e.lend(Life.BOYKO);
            e.goal = "Тревога кончилась, а карцер — нет";
        });
        e.come(() -> g[0], 2.2, 1.3, 160);
        e.ask(() -> g[0], 200, 0, () -> List.of(e.line("shizo.back"), "Осталось " + Crime.left(e.r.shizo) + "."), () -> List.of(
            Event.opt("«Пошли»", "Досидеть и забыть.", () -> lead(e, g)),
            Event.opt("«Может, хватит с меня?»", "Внизу всё видно: кто копал, кто перевязывал, кто ныл.", () -> {
                boolean ok = p.getRandom().nextInt(100) < 26 + Math.max(0, e.r.rep) / 2 + e.r.goods * 6;
                e.say(() -> g[0], ok ? "shizo.plead.ok" : "shizo.plead.no", 46);
                e.run(() -> {
                    if (ok) {
                        done(e, "Остаток карцера списали.");
                    } else {
                        lead(e, g);
                    }
                });
            }), Event.opt("Спрятаться за Лёху", "Робы у всех одинаковые. Поймают — плюс час и лицом в пол.", () -> hide(e, g))
        ));
    }

    private static void done(Event e, String text) {
        e.r.shizo = 0L;
        e.r.bads = 0;
        e.goal = null;
        Custody.dirty(e.p);
        Colony.tell(e.p, text);
        e.letGo();
    }

    /** Без наручников, руки за спину: сам идёт. */
    private static void lead(Event e, OfficerEntity[] g) {
        e.run(() -> {
            e.goal = "Вас ведут досиживать";
            e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.LINE);
            e.led = EscortEntity.LINE;
            e.speak(g[0], e.line("shizo.lead"));
        }).pause(16);
        Life.walkCell(e, () -> g[0], () -> g[1], 0);
    }

    private static void hide(Event e, OfficerEntity[] g) {
        ServerPlayer p = e.p;
        OfficerEntity[] l = new OfficerEntity[1];
        boolean ok = p.getRandom().nextInt(100) < 38 + Math.max(0, e.r.rep) / 3;
        e.run(() -> {
            l[0] = e.lend(Life.LYOHA);
            e.goal = "Не дышите";
            e.hold(Scene.ground(e.level, p), p.getYRot(), EscortEntity.COWER);
        });
        e.come(() -> l[0], 1.3, 1.5, 90);
        e.run(() -> {
            Grab.act(l[0], Act.CROSSED);
            e.mutter(l[0], "shizo.hide.lyoha");
        }).pause(26);
        e.say(() -> g[0], "shizo.hide.look", 44);
        e.run(() -> {
            if (ok) {
                e.run(() -> e.speak(g[0], e.line("shizo.hide.ok"))).pause(40);
                e.run(() -> {
                    Grab.act(l[0], Act.STAND);
                    e.giveBack(g[0]);
                    Life.rep(p, e.r, 4);
                    done(e, "Не нашёл! Журнал размок, фамилия — тоже. Остаток карцера пропал сам собой.");
                });
                return;
            }

            e.run(() -> {
                Grab.act(l[0], Act.STAND);
                e.speak(g[0], e.line("shizo.hide.no"));
                e.r.shizo += Crime.HOUR;
                Custody.dirty(p);
            }).pause(20);
            e.run(() -> Life.closeUp(e, g));
            Grab.player(e, () -> g[0], () -> g[1], new Grab.Manner(false, 1), e.line("fight.baton"), null);
            Life.walkCell(e, () -> g[0], () -> g[1], 0);
        });
    }

    /** Должен сидеть, а он во дворе. */
    private static void fetch(ServerPlayer p) {
        Event e = new Event(p, "обратно в ШИЗО");
        e.firm = true;
        OfficerEntity[] g = new OfficerEntity[2];
        e.run(() -> {
            g[0] = e.lend(Life.KABAN);
            g[1] = e.lend(Life.BOYKO);
            e.goal = "Вам ещё сидеть в ШИЗО: за вами идут";
        });
        e.come(() -> g[0], 1.8, 1.4, 220);
        lead(e, g);
        if (Colony.person(Life.KABAN, p.level()) == null || !Life.start(p, e)) {
            Colony.toBed(p);
        }
    }

    // ------------------------------------------------------------------ изолятор участка

    /** Раз в секунду, пока он в камере участка. true — тревога, за ним уже идут. */
    static boolean station(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        if (!LifeWar.alarm()) {
            MET.remove(p.getUUID());
            return false;
        }

        if (!PoliceHouse.fit(server) || !MET.add(p.getUUID())) {
            return false;
        }

        Custody.start(p, shelter(p));
        return true;
    }

    private static final double[][][] OUT = {
        {{4.5, 1, 5.5}, {5.7, 1, 5.5}, {8.5, 1, 5.2}, {11.5, 1, 5.7}, {11.5, 1, 8.5}, {11.6, 1, 9.5}}, {{4.5, 1, 10.5}, {5.7, 1, 10.4}, {6.4, 1, 9.5}, {11.6, 1, 9.5}}
    };

    private static Event shelter(ServerPlayer p) {
        Event e = new Event(p, "тревога в изоляторе");
        e.firm = true;
        LawData.Record r = e.r;
        Plot h = Custody.station(e.server);
        int i = LawService.cellNumber(p);
        double t = i == 0 ? 5.5 : 10.5;
        boolean low = PoliceHouse.cellar(e.server);
        OfficerEntity[] g = new OfficerEntity[2];
        OfficerEntity[] desk = new OfficerEntity[1];
        e.run(() -> {
            Custody.bar(p, "Тревога · вы под замком", 1.0F, BossEvent.BossBarColor.RED);
            LifeDay.title(p, "ВОЗДУШНАЯ ТРЕВОГА", ChatFormatting.RED, "А вы в камере. Стучите в дверь!");
            WarService.hold(e.level, false, 1100L);
            desk[0] = PoliceHouse.duty(e.server);
            if (desk[0] != null) {
                desk[0].borrowed = true;
            }

            g[0] = desk[0] != null ? desk[0] : e.actor(OfficerEntity.CONVOY, 0, "Конвоир Бойко", Custody.pt(h, 11.5, 1, 9.5), 0.0F);
            g[1] = e.actor(OfficerEntity.CONVOY, 9, "Конвоир Лысенко", Custody.pt(h, 12.6, 6, 9.6), 0.0F);
        });
        locked(e, g, Custody.pt(h, 5.3, 1, t), Custody.pt(h, 6.3, 1, i == 0 ? 4.6 : 9.5), Custody.pt(h, 4.5, 1, t), false);
        seize(e, () -> g[0], () -> g[1]);
        e.walk(() -> Custody.pts(h, OUT[i]), 0.2);
        e.run(() -> {
            e.led = EscortEntity.RUSH;
            e.mode(EscortEntity.RUSH);
            Custody.bar(p, "Тревога · бегом в укрытие", 1.0F, BossEvent.BossBarColor.RED);
            e.speak(g[1], e.line("alarm.run"));
        }).pause(6);
        e.walk(() -> Custody.pts(h, low ? DOWN : CORNER), 0.27);
        int[] w = new int[4];
        e.run(() -> {
            // на лавку, спиной к стене; без подвала — на пол, за две стены от улицы
            e.pose(low ? Custody.pt(h, 2.62, -4, 9.5) : Custody.pt(h, 13.4, 1, 9.6), Custody.face(h, low ? Direction.EAST : Direction.WEST), low ? EscortEntity.REST : EscortEntity.COWER);
            place(g[0], low ? Custody.pt(h, 4.6, -4, 7.6) : Custody.pt(h, 12.4, 1, 9.5), Custody.face(h, Direction.WEST), low ? Act.CROSSED : Act.COWER);
            place(g[1], low ? Custody.pt(h, 8.2, -4, 10.6) : Custody.pt(h, 11.2, 1, 9.5), Custody.face(h, Direction.WEST), low ? Act.GUARD : Act.COWER);
            Custody.bar(p, low ? "Подвал участка · до отбоя тревоги" : "Коридор участка · до отбоя тревоги", 1.0F, BossEvent.BossBarColor.RED);
            WarService.hold(e.level, false, 260L + p.getRandom().nextInt(500));
            e.speak(g[0], e.line(low ? "alarm.jail.down" : "alarm.jail.walls"));
        }).pause(40);
        waiting(e, h, g, w);
        e.split(() -> after(e, r, h, g, desk[0], i, low));
        return e;
    }

    private static final double[][] DOWN = {{14.4, 1, 9.6}, {14.4, 1, 11.4}, {13.2, 1, 11.9}, {8.4, -4, 11.9}, {5.8, -4, 11.0}, {3.6, -4, 10.6}};
    private static final double[][] CORNER = {{13.2, 1, 9.6}};

    private static void place(OfficerEntity o, Vec3 at, float yaw, int act) {
        if (o != null) {
            o.puppet();
            o.stand(at, yaw);
            o.act(act);
        }
    }

    private static void waiting(Event e, Plot h, OfficerEntity[] g, int[] w) {
        ServerPlayer p = e.p;
        e.then("в укрытии", 20 * 60 * 40, null, () -> {
            w[0]++;
            if (w[0] % 290 == 110) {
                rumble(e, 1.8);
                if (g[1] != null) {
                    g[1].bubble(e.line("boom"));
                }
            } else if (w[0] % 170 == 60) {
                OfficerEntity o = g[p.getRandom().nextInt(2)];
                if (o != null && !o.speaking()) {
                    o.bubble(e.line("alarm.jail.wait"));
                }
            }

            if (w[1] == 0 && w[0] > 150 && g[0] != null) {
                w[1] = 1;
                tea(e, g);
                waiting(e, h, g, w);
                return true;
            }

            return !LifeWar.alarm() && w[0] > 60;
        });
    }

    /** В подвале все немножко люди: чай, карты или «расскажи, как было». */
    private static void tea(Event e, OfficerEntity[] g) {
        ServerPlayer p = e.p;
        LawData.Record r = e.r;
        boolean open = r.stage == LawData.Record.HELD && !r.heard && !r.confessed;
        e.ask(() -> g[0], 260, 2, () -> List.of(e.line("alarm.jail.tea")), () -> {
            List<Event.Option> l = new ArrayList<>();
            l.add(Event.opt("Чай", "Из одной кружки с законом.", () -> {
                e.sound(SoundEvents.GENERIC_DRINK.value(), 0.8F, 1.0F);
                p.heal(4.0F);
                p.getFoodData().eat(4, 0.5F);
                e.say(() -> g[0], "alarm.jail.cup", 50);
            }));
            if (open) {
                l.add(Event.opt("Рассказать, как было", "Признание запишут прямо тут: суд такое учитывает.", () -> {
                    r.confessed = true;
                    r.sorry = true;
                    Custody.dirty(p);
                    e.run(() -> Grab.act(g[0], Act.WRITE));
                    e.say(() -> g[0], "alarm.jail.confess", 60);
                    e.run(() -> Grab.act(g[0], Act.CROSSED));
                }));
            } else {
                l.add(Event.opt("Сыграть в «двадцать одно»", "Спичками. Выиграете — посидите поменьше.", () -> {
                    boolean won = p.getRandom().nextInt(100) < 48;
                    e.say(() -> g[0], won ? "alarm.jail.won" : "alarm.jail.lost", 54);
                    e.run(() -> {
                        if (won && r.stage == LawData.Record.JAIL) {
                            r.jailLeft = Math.max(5, r.jailLeft - 20);
                        } else if (won && r.termLeft > 0L) {
                            r.termLeft = Math.max(1L, r.termLeft - Crime.HOUR);
                        }

                        Custody.dirty(p);
                    });
                }));
            }

            l.add(Event.opt("(Молчать)", "Слушать, как гудит.", () -> {
            }));
            return l;
        });
    }

    /** Отбой: камера на месте — обратно; камеры нет — досиживать негде. */
    private static void after(Event e, LawData.Record r, Plot h, OfficerEntity[] g, OfficerEntity desk, int i, boolean low) {
        ServerPlayer p = e.p;
        e.run(() -> LifeDay.title(p, "ОТБОЙ ТРЕВОГИ", ChatFormatting.GREEN, PoliceHouse.broken(e.server) ? "Участок разбит" : "Участок цел"));
        if (PoliceHouse.broken(e.server)) {
            e.run(() -> e.speak(g[0], e.line("alarm.jail.ruins"))).pause(60);
            e.run(() -> e.fade("Вас выводят наверх через пролом…")).pause(26);
            e.run(() -> {
                Vec3 out = Custody.pt(h, 8.5, 1, -3.0);
                e.loose(Scene.ground(e.level, e.p).distanceTo(out) < 60.0 ? out : e.p.position(), Custody.face(h, Direction.NORTH));
                release(desk);
            }).pause(4).run(e::show);
            e.run(() -> {
                if (r.stage == LawData.Record.HELD) {
                    LawService.bail(p);
                } else if (r.stage == LawData.Record.JAIL) {
                    LawService.free(p, e.line("alarm.jail.free"), "камеру разбило прилётом, срок списан", null);
                } else if (r.moved) {
                    LifeWar.hurry(p);
                }
            });
            return;
        }

        e.run(() -> {
            e.speak(g[0], e.line("alarm.jail.back"));
            e.led = EscortEntity.LINE;
            e.front = g[1];
            e.rear = g[0];
            Custody.bar(p, "Отбой · обратно в камеру", 1.0F, BossEvent.BossBarColor.YELLOW);
        }).pause(34);
        e.walk(() -> {
            List<Vec3> l = new ArrayList<>();
            double[][] in = low ? DOWN : CORNER;
            for (int k = in.length - 1; k >= 0; k--) {
                l.add(Custody.pt(h, in[k][0], in[k][1], in[k][2]));
            }

            for (int k = OUT[i].length - 1; k >= 0; k--) {
                l.add(Custody.pt(h, OUT[i][k][0], OUT[i][k][1], OUT[i][k][2]));
            }

            l.add(Custody.pt(h, 3.4, 1, i == 0 ? 5.4 : 10.5));
            return l;
        }, 0.21);
        e.run(() -> {
            e.loose(Custody.pt(h, 2.9, 1, i == 0 ? 5.4 : 10.5), Custody.face(h, Direction.EAST));
            e.sound(SoundEvents.IRON_DOOR_CLOSE, 1.1F, 0.7F);
            release(desk);
        }).pause(6);
        // конвоир уходит своими ногами, а не растворяется у решётки
        e.stroll(() -> g[1], Custody.pts(h, new double[]{6.2, 1, 9.6}, new double[]{6.4, 1, 11.6}, new double[]{12.5, 6, 11.6}, new double[]{12.6, 6, 9.6}), 0.17);
    }

    private static void release(OfficerEntity desk) {
        if (desk != null && desk.borrowed) {
            desk.borrowed = false;
            desk.act(Act.STAND);
            desk.free();
        }
    }

    // ------------------------------------------------------------------ для проверки

    static void debugMet(UUID who) {
        MET.remove(who);
    }
}

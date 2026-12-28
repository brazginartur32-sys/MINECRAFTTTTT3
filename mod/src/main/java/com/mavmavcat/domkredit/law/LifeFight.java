package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Драки и всё, чем они кончаются: скрутили обоих, объяснительная, медчасть, карцер. Шмон, тёмная, бунт, выстрел с вышки. */
final class LifeFight {
    private LifeFight() {
    }

    /** Насколько крепок человек: удары и сила. */
    private static double[] body(int i) {
        return switch (i) {
            case Life.GREY -> new double[]{10.0, 3.5};
            case Life.LYOHA -> new double[]{8.0, 3.0};
            case Life.TOLIK -> new double[]{5.5, 2.0};
            case Life.PROF -> new double[]{4.0, 1.5};
            default -> new double[]{4.5, 1.5};
        };
    }

    // ------------------------------------------------------------------ с чего начинается

    static Event rob(ServerPlayer p) {
        Event e = new Event(p, "наезд");
        OfficerEntity g = e.lend(Life.GREY);
        e.come(() -> g, 2.3, 1.15, 260);
        e.ask(() -> g, 260, 0, () -> List.of(e.line("rob.ask")), () -> List.of(
            new Event.Option("Отдать 5 ₭", "Спокойствие на день. На счету " + e.r.account + " ₭.", e.r.account >= 5, () -> {
                e.r.account -= 5;
                Life.rep(p, e.r, -4);
                e.say(() -> g, "rob.give", 30);
            }), Event.opt(e.line("rob.joke"), "Отшутиться. Может и не оценить.", () -> {
                if (p.getRandom().nextInt(100) < 42 + e.r.rep / 4) {
                    Life.rep(p, e.r, 5);
                    e.say(() -> g, "rob.joke.ok", 34);
                } else {
                    e.say(() -> g, "rob.joke.no", 24);
                    start(e, Life.GREY);
                }
            }), Event.opt("«Иди лесом»", "Он пойдёт. Но сначала — на вас.", () -> {
                Life.rep(p, e.r, 4);
                e.say(() -> g, "rob.no", 24);
                start(e, Life.GREY);
            }), Event.opt("Позвать охрану", "Уважения это не прибавит.", () -> {
                Life.rep(p, e.r, -12);
                e.r.snitch++;
                e.say(() -> g, "rob.call", 26);
                OfficerEntity[] k = new OfficerEntity[1];
                e.run(() -> k[0] = e.lend(Life.KABAN));
                e.come(() -> k[0], 3.0, 1.5, 200);
                e.say(() -> k[0], "rob.guard", 10);
                e.run(() -> {
                    g.act(Act.HANDS);
                    k[0].act(Act.SWING);
                }).pause(40);
            })
        ));
        return e;
    }

    /** Игрок ударил кого-то из своих. */
    static Event punch(ServerPlayer p, int i) {
        Event e = new Event(p, "драка");
        OfficerEntity o = e.lend(i);
        if (i == Life.DED) {
            // за деда вступаются
            Life.rep(p, e.r, -15);
            e.mutter(o, "fight.hurt");
            OfficerEntity g = e.lend(Life.GREY);
            e.come(() -> g, 2.4, 1.4, 160);
            e.run(() -> e.speak(g, "Деда?! ДЕДА трогать?!")).pause(16);
            start(e, true, Life.GREY);
        } else {
            e.mutter(o, "fight.hurt");
            start(e, true, i);
        }

        return e;
    }

    /** Ударил охрану: разговор короткий. */
    static Event guardHit(ServerPlayer p, OfficerEntity o) {
        Event e = new Event(p, "нападение на охрану");
        Colony.tell(p, "Нападение на сотрудника! Срок вырос на два часа.");
        e.r.termLeft += 2L * Crime.HOUR;
        e.r.termAll += 2L * Crime.HOUR;
        Life.rep(p, e.r, 6);
        e.level.broadcastDamageEvent(o, e.level.damageSources().generic());
        e.mutter(o, "strike.cop");
        alarm(e);
        Life.toCell(e, 6, false, false);
        return e;
    }

    /**
     * Махнул кулаком посреди другого дела — в строю, на шмоне, в подвале под сиреной. По своему — один раз предупредят,
     * по охране — сразу. В тревогу в карцер не ведут: запишут, а отсидит после отбоя.
     */
    static void strike(ServerPlayer p, Event e, OfficerEntity o) {
        if (e.esc != null || e.waiting() || e.total < e.struck) {
            return;
        }

        e.struck = e.total + 16;
        boolean cop = o.slot < 200 + Life.DED;
        e.strikes++;
        e.level.broadcastDamageEvent(o, e.level.damageSources().generic());
        e.sound(SoundEvents.PLAYER_ATTACK_WEAK, 0.9F, 0.9F);
        e.mutter(o, cop ? "strike.cop" : "fight.hurt");
        OfficerEntity k = Eyes.guard(p);
        if (k == null) {
            k = Colony.person(Life.KABAN, p.level());
        }

        if (e.strikes == 1 && !cop) {
            e.speak(k, e.line("strike.warn"));
        } else if (LifeWar.alarm()) {
            if (e.strikes == 2 || cop && e.strikes == 1) {
                e.speak(k, e.line("strike.alarm"));
                Life.rep(p, e.r, -8);
                Colony.bad(p, e.r, cop ? "ударил охранника в укрытии" : "драка в укрытии");
            }
        } else {
            Life.start(p, cop ? guardHit(p, o) : Life.cell(p, 3, false));
        }
    }

    static Event shot(ServerPlayer p) {
        Event e = new Event(p, "запретка");
        e.run(() -> {
            e.sound(SoundEvents.FIREWORK_ROCKET_BLAST, 1.6F, 0.5F);
            Fight.hurt(e, 5.0F);
            e.hold(Scene.ground(e.level, p), p.getYRot(), EscortEntity.PRONE);
            Colony.tell(p, "Резиновая пуля. «" + e.line("wall.hit") + "»");
        }).pause(24);
        Life.toCell(e, 2, false, false);
        return e;
    }

    static void alarm(Event e) {
        for (int i = 0; i < 3; i++) {
            e.sound(SoundEvents.NOTE_BLOCK_BIT.value(), 1.2F, i % 2 == 0 ? 1.8F : 1.2F);
        }
    }

    // ------------------------------------------------------------------ бой

    /** Кто сегодня уже дрался: день, кого побил (биты), сколько раз. */
    private static final Map<UUID, long[]> TODAY = new HashMap<>();
    /** Чей фингал ещё не объяснили: драку не видели, а синяк — видно. */
    private static final Map<UUID, Integer> EYE = new HashMap<>();

    static void reset() {
        TODAY.clear();
        EYE.clear();
    }

    private static long[] today(ServerPlayer p) {
        long day = Custody.day(p.level().getServer());
        long[] t = TODAY.computeIfAbsent(p.getUUID(), k -> new long[]{day, 0L, 0L});
        if (t[0] != day) {
            t[0] = day;
            t[1] = 0L;
            t[2] = 0L;
        }

        return t;
    }

    /** Что вокруг драки: кто увидел, кто услышал, кто бежит разнимать. */
    private static final class Heat {
        final OfficerEntity[] g = new OfficerEntity[2];
        /** Начал сам игрок, а не полезли к нему. */
        final boolean mine;
        /** Видели своими глазами: про лестницу уже не расскажешь. */
        boolean eyes;
        int age;
        /** Когда свистнули; −1 — пока тихо. */
        int whistle = -1;
        /** Кто пошёл посмотреть, что за шум, и сколько уже идёт. */
        OfficerEntity nosy;
        int since;
        int seen;
        int told;
        /** Когда плановый обход всё равно выведет сюда охранника. */
        int round;
        boolean atas;
        /** Сколько подряд игрок сидит, руки вниз. */
        int down;
        boolean calm;
        boolean hush;
        OfficerEntity scout;

        Heat(boolean mine) {
            this.mine = mine;
        }
    }

    private static float facing(Vec3 from, Vec3 to) {
        return (float)Math.toDegrees(Math.atan2(from.x - to.x, to.z - from.z));
    }

    /** Круг зевак вокруг драки; последний стоит дальше всех и смотрит не на неё, а по сторонам. */
    static OfficerEntity crowd(Event e, Vec3 at, int... not) {
        int n = 0;
        OfficerEntity scout = null;
        List<OfficerEntity> l = new ArrayList<>();
        for (int i = Life.DED; i <= Life.ARKADY; i++) {
            OfficerEntity o = Colony.person(i, e.level);
            boolean out = o == null || Life.taken(o) || o.isSleeping() || o.position().distanceTo(at) > 38.0;
            for (int k : not) {
                out |= i == k;
            }

            if (!out) {
                l.add(e.lend(i));
            }
        }

        for (OfficerEntity o : l) {
            boolean last = l.size() > 1 && o == l.get(l.size() - 1);
            Vec3 v = null;
            for (int k = 0; k < 8 && v == null; k++) {
                double a = n * 1.25 + 0.6 + k * 0.7;
                double d = (last ? 7.5 : 4.3) - k % 3 * 0.7;
                v = Walk.stand(e.level, at, new Vec3(Math.cos(a) * d, 0.0, Math.sin(a) * d));
            }

            n++;
            if (v == null) {
                o.stay();
                o.lookAt(at);
            } else if (last) {
                scout = o;
                o.send(net.minecraft.core.BlockPos.containing(v), facing(at, v), 1.3, Act.LOOKOUT);
            } else {
                o.send(net.minecraft.core.BlockPos.containing(v), facing(v, at), 1.3, n % 3 == 0 ? Act.CROSSED : Act.CHEER);
            }
        }

        return scout;
    }

    /** Круг живой: от кулаков отскакивают, за ушедшей дракой идут следом. */
    private static void ring(Event e, Fight x, Heat w) {
        for (OfficerEntity o : e.lent) {
            if (o == w.scout || o == w.nosy || o == w.g[0] || o == w.g[1] || x.has(o)) {
                continue;
            }

            double d = o.distanceTo(e.p);
            if (d < 2.7 || d > 7.0 && d < 40.0) {
                Vec3 v = o.position().subtract(e.p.position());
                Vec3 to = Walk.stand(e.level, e.p.position(), new Vec3(v.x, 0.0, v.z).normalize().scale(4.4));
                if (to != null) {
                    o.send(net.minecraft.core.BlockPos.containing(to), facing(to, e.p.position()), d < 2.7 ? 1.55 : 1.25, o.slot % 3 == 0 ? Act.CROSSED : Act.CHEER);
                }
            }
        }
    }

    /** Драка, в которую игрока втянули. */
    static void start(Event e, int... who) {
        start(e, false, who);
    }

    static void start(Event e, boolean mine, int... who) {
        Fight[] f = new Fight[1];
        Heat w = new Heat(mine);
        e.run(() -> {
            e.firm = true;
            f[0] = new Fight(e);
            List<Integer> in = new ArrayList<>();
            for (int i : who) {
                in.add(i);
            }

            if (++today(e.p)[2] > 2L && mine && in.size() == 1) {
                // третья драка за день: к такому выходят вдвоём
                for (int i : new int[]{Life.LYOHA, Life.GREY}) {
                    if (in.size() == 1 && !in.contains(i) && Life.has(e.p, i) && Life.near(e.p, i, 40.0)) {
                        in.add(i);
                        e.mutter(e.lend(i), "fight.join");
                    }
                }
            }

            for (int i : in) {
                double[] b = body(i);
                f[0].add(e.lend(i), b[0], (float)b[1]);
            }

            e.r.fights++;
            e.goal = "Драка! Бить — нажатие, закрыться — присесть";
            e.onHit = f[0]::hit;
            Scene.title(e.p, Component.literal("ДРАКА").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Замах виден: приседайте или отходите").withStyle(ChatFormatting.YELLOW), 34);
            w.scout = crowd(e, e.p.position(), in.stream().mapToInt(Integer::intValue).toArray());
            w.round = 300 + e.p.getRandom().nextInt(160);
        });
        e.then("драка", 1700, null, () -> {
            Fight x = f[0];
            w.age++;
            if (w.age % 46 == 20) {
                List<OfficerEntity> l = new ArrayList<>(e.lent);
                l.removeIf(o -> x.has(o) || o == w.g[0] || o == w.g[1] || o == w.nosy || o.speaking() || o.distanceTo(e.p) > 12.0F);
                if (!l.isEmpty()) {
                    e.mutter(l.get(e.p.getRandom().nextInt(l.size())), "fight.crowd");
                }
            }

            if (w.age % 30 == 11) {
                ring(e, x, w);
            }

            heat(e, x, w);
            if (w.hush) {
                x.stop();
                return true;
            }

            if (w.whistle >= 0) {
                w.down = e.p.isCrouching() ? w.down + 1 : 0;
                if (w.down >= 8 && !w.calm) {
                    // сам понял
                    w.calm = true;
                    x.stop();
                    Colony.info(e.p, "Стойте смирно: ляжете сами", ChatFormatting.GREEN);
                }

                boolean here = false;
                for (OfficerEntity o : w.g) {
                    here |= o != null && e.chase(o, 3.0, 1.7);
                }

                if (here && w.age > w.whistle + 8 || w.age > w.whistle + 240) {
                    x.stop();
                    return true;
                }

                if (w.calm) {
                    return false;
                }
            }

            return x.tick();
        });
        e.run(() -> {
            e.onHit = null;
            Fight x = f[0];
            x.stop();
            e.r.wins += x.result == Fight.WON ? 1 : 0;
            if (w.whistle >= 0) {
                if (x.result == Fight.LOST) {
                    floored(e, x, w);
                } else {
                    both(e, x, w);
                }
            } else if (x.result == Fight.LOST) {
                lost(e, x);
            } else if (w.hush) {
                hush(e, x, w);
            } else if (x.result == Fight.WON && w.nosy != null) {
                found(e, x, w);
            } else if (x.result == Fight.WON) {
                quiet(e, x);
            } else {
                // выдохлись оба
                e.say(() -> x.foes.get(0).o, "fight.tired", 40);
            }
        });
    }

    /** Кто это видит и кто слышит: охрана вмешивается сразу, вольные зовут её, а на шум сперва приходят посмотреть. */
    private static void heat(Event e, Fight x, Heat w) {
        ServerPlayer p = e.p;
        if (w.whistle >= 0) {
            return;
        }

        if (w.age % 4 == 0) {
            OfficerEntity by = Eyes.guard(p);
            for (Fight.Foe q : x.foes) {
                by = by == null ? Eyes.guard(q.o) : by;
            }

            w.seen = by == null ? Math.max(0, w.seen - 2) : w.seen + 4;
            if (by != null && w.seen >= 8) {
                whistle(e, w, by, true);
                return;
            }

            OfficerEntity s = Eyes.staff(p);
            if (s != null) {
                w.told += 4;
                if (w.told == 4) {
                    s.lookAt(p.position());
                    e.mutter(s, "fight.staff.see");
                } else if (w.told >= 44) {
                    e.speak(s, e.line("fight.staff"));
                    whistle(e, w, s, false);
                    return;
                }
            }
        }

        if (w.nosy == null) {
            OfficerEntity o = w.age >= 60 && w.age % 20 == 0 ? Eyes.ear(p, 17.0) : null;
            if (o == null && w.age >= w.round) {
                o = Colony.person(p.getRandom().nextBoolean() ? Life.KABAN : Life.BOYKO, e.level);
            }

            if (o != null && (!Life.taken(o) || e.lent.contains(o))) {
                w.nosy = e.lend(o.slot - 200);
                w.nosy.stay();
                w.nosy.lookAt(p.position());
                e.mutter(w.nosy, "fight.hear");
            }

            return;
        }

        w.since++;
        double d = w.nosy.distanceTo(p);
        if (!w.atas && w.since > 6 && d < 34.0) {
            w.atas = true;
            if (w.scout != null) {
                w.scout.sayTo(p, e.line("fight.atas"));
                w.scout.act(Act.WAVE);
            }

            e.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.0F, 0.6F);
            e.goal = "Атас, охрана! Присядьте и замрите";
            Scene.title(p, Component.literal("АТАС!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("Идёт охрана. Присядьте — сделаем вид, что ничего не было").withStyle(ChatFormatting.YELLOW), 44);
        }

        if (w.atas) {
            w.down = p.isCrouching() ? w.down + 1 : 0;
            if (w.down >= 14) {
                w.hush = true;
                return;
            }
        }

        if (w.since > 34) {
            e.chase(w.nosy, 3.0, 0.95);
        }
    }

    /** Свисток. by — кто поднял шум, eyes — видел сам. */
    private static void whistle(Event e, Heat w, OfficerEntity by, boolean eyes) {
        ServerPlayer p = e.p;
        w.whistle = w.age;
        w.eyes = eyes;
        w.down = 0;
        w.g[0] = e.lend(Life.KABAN);
        w.g[1] = e.lend(Life.BOYKO);
        if (w.g[0] == null || w.g[1] != null && w.g[1].distanceTo(p) < w.g[0].distanceTo(p) - 1.0F) {
            // игрока крутит тот, кто ближе
            OfficerEntity o = w.g[0];
            w.g[0] = w.g[1];
            w.g[1] = o;
        }

        for (OfficerEntity o : w.g) {
            if (o != null) {
                o.hold(Items.STICK, null);
            }
        }

        if (Eyes.tower(by)) {
            by.quirk(Act.AIM, 100);
            by.watch(p, 100, true);
            by.sayTo(p, e.line("fight.tower"));
            e.level.playSound(null, by.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, net.minecraft.sounds.SoundSource.HOSTILE, 3.0F, 0.6F);
        } else if (eyes) {
            by.lookAt(p.position());
            by.sayTo(p, e.line(by.slot == 200 ? "fight.warden" : "fight.seen"));
        }

        e.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.6F, 1.9F);
        e.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.6F, 2.0F);
        e.goal = "Бежит охрана! Присядьте — ляжете сами";
        Scene.title(p, Component.literal(eyes ? "ВАС ВИДЯТ" : "СВИСТОК").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Присядьте — ляжете сами. Продолжите — помогут").withStyle(ChatFormatting.YELLOW), 40);
    }

    /** Победил, и охрана не видела. Но синяк останется. */
    private static void quiet(Event e, Fight f) {
        e.goal = null;
        OfficerEntity o = f.foes.get(0).o;
        long[] t = today(e.p);
        long bit = 1L << o.slot - 200;
        // второй раз за день того же самого — уже не подвиг
        Life.rep(e.p, e.r, (t[1] & bit) != 0L ? 3 : 14);
        t[1] |= bit;
        Habits.rumor(e.p, "win", o);
        if (e.p.getRandom().nextInt(100) < 70) {
            EYE.put(e.p.getUUID(), o.slot - 200);
            Habits.rumor(e.p, "bruise", o);
        }

        e.pause(50);
        e.run(() -> {
            o.act(Act.STAND);
            e.speak(o, e.line("fight.win"));
        }).pause(30);
    }

    /** Нокаут: темнота и медчасть. */
    private static void lost(Event e, Fight f) {
        Habits.rumor(e.p, "lost", f.foes.get(0).o);
        Life.rep(e.p, e.r, f.hits > 3 ? 3 : -5);
        e.run(() -> {
            OfficerEntity o = f.foes.get(0).o;
            e.goal = null;
            e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.LIE);
            e.sound(SoundEvents.PLAYER_BIG_FALL, 1.0F, 0.7F);
            e.speak(o, e.line("fight.lose"));
        }).pause(44);
        LifeDay.hospital(e, "Темнота. Где-то спорят, кто вас понесёт…");
    }

    /** Лежите, а рядом крутят того, кто вас уложил. */
    private static void floored(Event e, Fight f, Heat w) {
        OfficerEntity foe = f.foes.get(0).o;
        Habits.rumor(e.p, "lost", foe);
        Life.rep(e.p, e.r, f.hits > 3 ? 3 : -5);
        e.run(() -> {
            e.goal = null;
            e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.LIE);
            e.sound(SoundEvents.PLAYER_BIG_FALL, 1.0F, 0.7F);
            e.speak(foe, e.line("fight.lose"));
        }).pause(12);
        e.then("бегут", 160, null, () -> e.chase(w.g[0], 2.6, 1.7));
        e.run(() -> {
            hands(e, foe, w);
            e.speak(w.g[0], e.line("fight.guard"));
            e.also(second(e, w.g[1] == null ? w.g[0] : w.g[1], foe));
        }).pause(24);
        e.join(260);
        e.say(() -> w.g[0], "fight.floored", 44);
        e.run(() -> {
            if (w.g[1] != null) {
                e.also(Life.march(w.g[1], foe, Life.way(e, new double[]{86.0, 39.5}, new double[]{87.0, 42.0}), 0.25, null));
            }
        });
        LifeDay.hospital(e, "Кабан несёт, Зоя ругается, потолок плывёт…");
        if (w.eyes && w.mine) {
            e.run(() -> Colony.bad(e.p, e.r, "драка на глазах у охраны"));
        }
    }

    // ------------------------------------------------------------------ обошлось

    /** Охранник пришёл на шум, а тут все зевают и шнуруют ботинки. */
    private static void hush(Event e, Fight f, Heat w) {
        OfficerEntity foe = f.foes.get(0).o;
        OfficerEntity k = w.nosy;
        e.run(() -> {
            e.goal = "Делайте вид, что ничего не было";
            int[] idle = {Act.YAWN, Act.LACE, Act.CROSSED, Act.SQUAT, Act.BACK};
            int n = 0;
            for (OfficerEntity o : e.lent) {
                if (o != k) {
                    o.stay();
                    o.act(o == foe ? Act.CROSSED : idle[n++ % idle.length]);
                }
            }

            e.mutter(foe, "hush.foe");
        });
        e.come(() -> k, 2.6, 1.0, 280);
        e.run(() -> k.act(Act.CROSSED)).pause(12);
        noise(e, k, foe, 62 - Math.min(20, f.hits * 2) - (e.p.getHealth() < 12.0F ? 16 : 0));
    }

    /** «Что за шум?»: погода, зарядка или сдать. */
    private static void noise(Event e, OfficerEntity k, OfficerEntity foe, int chance) {
        e.ask(() -> k, 220, 0, () -> List.of(e.line("hush.ask")), () -> List.of(
            Event.opt("«Погоду обсуждаем»", e.p.getHealth() < 12.0F ? "Синяки мешают верить." : "Может и поверить.", () -> {
                if (e.p.getRandom().nextInt(100) < chance + e.r.rep / 5) {
                    e.say(() -> k, "hush.ok", 44);
                    e.run(() -> {
                        Life.rep(e.p, e.r, 5);
                        e.mutter(foe, "hush.thanks");
                    }).pause(26);
                } else {
                    e.say(() -> k, "hush.no", 44);
                    e.run(() -> Colony.bad(e.p, e.r, "шумел"));
                }
            }), Event.opt("«Зарядка у нас!»", "Поверит. Но проверит.", () -> pushups(e, k, foe)), Event.opt("«Он меня бил»", "Его уведут. Вас запомнят.", () -> {
                e.r.snitch++;
                e.run(() -> Life.rep(e.p, e.r, -14));
                e.say(() -> k, "rob.guard", 30);
                e.run(() -> e.also(second(e, k, foe)));
                e.join(200);
                e.run(() -> {
                    e.speak(foe, e.line("rob.call"));
                    e.also(Life.march(k, foe, Life.way(e, new double[]{86.0, 39.5}, new double[]{87.0, 42.0}), 0.25, null));
                }).pause(60);
            })
        ));
    }

    /** «Раз… два… два… два…»: сказали зарядка — будет зарядка. */
    private static void pushups(Event e, OfficerEntity k, OfficerEntity foe) {
        e.say(() -> k, "hush.drill", 46);
        e.run(() -> {
            e.goal = "Зарядка. Сами сказали";
            for (OfficerEntity o : e.lent) {
                if (o != k) {
                    o.stay();
                    o.act(Act.PUSHUP);
                }
            }

            e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.PUSHUP);
        }).pause(14);
        for (String s : new String[]{"Раз!", "Два!", "Два…", "Два, я сказал!", "Три!", "Серый, жопу ниже! Три!", "Четыре!", "Четыре с половиной!", "Пять! Встали. Дышим."}) {
            String text = foe.slot == 200 + Life.GREY ? s : s.replace("Серый", foe.title());
            e.run(() -> {
                k.bubble(text);
                e.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F, 1.0F);
            }).pause(17);
        }

        e.run(() -> {
            e.letGo();
            for (OfficerEntity o : e.lent) {
                o.act(Act.STAND);
            }

            Life.rep(e.p, e.r, 6);
            e.mutter(foe, "hush.thanks");
        }).pause(30);
    }

    /** Победил, а охранник уже идёт: лежачего можно успеть поднять. */
    private static void found(Event e, Fight f, Heat w) {
        OfficerEntity foe = f.foes.get(0).o;
        OfficerEntity k = w.nosy;
        boolean[] up = {false};
        Life.rep(e.p, e.r, 8);
        e.run(() -> {
            e.goal = "Идёт охрана! Поднимите его: нажмите на лежащего";
            e.onHit = o -> {
                if (o != foe || up[0]) {
                    return false;
                }

                up[0] = true;
                e.p.swing(InteractionHand.MAIN_HAND, true);
                e.sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.9F);
                foe.act(Act.CROSSED);
                e.mutter(foe, "found.up");
                Colony.info(e.p, "Стоит. Почти ровно", ChatFormatting.GREEN);
                e.goal = "Делайте вид, что ничего не было";
                return true;
            };
        });
        e.then("идёт", 300, null, () -> e.chase(k, 2.8, 0.95));
        e.run(() -> {
            e.onHit = null;
            Life.closeUp(e, k);
            k.free();
            k.stay();
            k.lookAt(e.p.position());
            if (up[0]) {
                noise(e, k, foe, 52);
                return;
            }

            e.ask(() -> k, 220, 2, () -> List.of(e.line("found.ask", "n", foe.title())), () -> List.of(
                Event.opt("«Спит. Режим у него»", "Очень смелая версия.", () -> {
                    if (e.p.getRandom().nextInt(100) < 34 + e.r.rep / 5) {
                        e.say(() -> k, "found.sleep", 46);
                        e.run(() -> foe.act(Act.STAND)).pause(20);
                    } else {
                        e.say(() -> k, "found.no", 34);
                        e.run(() -> both(e, f, w));
                    }
                }), Event.opt("«Солнечный удар»", "Его понесут к Зое, а вы — свидетель.", () -> {
                    if (e.p.getRandom().nextInt(100) < 55) {
                        e.say(() -> k, "found.sun", 40);
                        e.run(() -> {
                            foe.act(Act.STAND);
                            e.also(Life.march(k, foe, Life.way(e, new double[]{56.0, 24.5}, new double[]{56.0, 20.5}), 0.2, null));
                        }).pause(60);
                    } else {
                        e.say(() -> k, "found.no", 34);
                        e.run(() -> both(e, f, w));
                    }
                }), Event.opt("«Это я его»", "Карцер. Зато честно, и все это запомнят.", () -> {
                    e.run(() -> Life.rep(e.p, e.r, 12));
                    e.say(() -> k, "found.honest", 40);
                    Life.toCell(e, 3, true, false);
                })
            ));
        });
    }

    /** Кабан заметил синяк, которого вчера не было. */
    static boolean bruised(ServerPlayer p) {
        Integer i = EYE.get(p.getUUID());
        return i != null && Life.has(p, Life.KABAN, i) && Life.near(p, Life.KABAN, 50.0);
    }

    static Event eye(ServerPlayer p) {
        Event e = new Event(p, "фингал");
        OfficerEntity k = e.lend(Life.KABAN);
        Integer whose = EYE.remove(p.getUUID());
        OfficerEntity foe = Colony.person(whose == null ? Life.GREY : whose, p.level());
        if (k == null || foe == null) {
            return e;
        }

        e.come(() -> k, 2.4, 1.0, 280);
        e.ask(() -> k, 240, 2, () -> List.of(e.line("eye.ask", "n", foe.title())), () -> List.of(
            Event.opt("«Дверь. Тяжёлая»", "Дверь тут одна на всех виновата.", () -> {
                boolean ok = p.getRandom().nextInt(100) < 58 + e.r.rep / 5;
                e.say(() -> k, ok ? "eye.door" : "eye.no", 46);
                e.run(() -> {
                    if (ok) {
                        Life.rep(p, e.r, 4);
                    } else {
                        Colony.bad(p, e.r, "синяк на соседе");
                    }
                });
            }), Event.opt("«Ну, я»", "Взыскание, зато без вранья.", () -> {
                e.say(() -> k, "eye.honest", 46);
                e.run(() -> {
                    Life.rep(p, e.r, 9);
                    Colony.bad(p, e.r, "драка");
                });
            }), Event.opt("(Молчать)", "Спросит у него самого.", () -> {
                e.say(() -> k, "eye.silent", 40);
                e.run(() -> {
                    e.mutter(foe, "eye.foe");
                    Life.rep(p, e.r, 3);
                }).pause(30);
            })
        ));
        return e;
    }

    // ------------------------------------------------------------------ скрутили обоих

    /** Зеваки — по сторонам, руки за голову. */
    private static void hands(Event e, OfficerEntity foe, Heat w) {
        for (OfficerEntity o : e.lent) {
            if (o != foe && o != w.g[0] && o != w.g[1]) {
                o.stay();
                o.act(Act.HANDS);
            }
        }
    }

    /** Второй охранник — за вторым драчуном: добежал, уронил, застегнул. */
    private static BooleanSupplier second(Event e, OfficerEntity g, OfficerEntity foe) {
        BooleanSupplier take = Grab.npc(g, foe, e.line("fight.baton"), true);
        int[] t = {0};
        return () -> {
            if (t[0] >= 0) {
                if (++t[0] > 130 && g != null && g.distanceTo(foe) > 4.0F) {
                    g.setPos(Walk.beside(e.level, foe.position(), new Vec3(1.8, 0.0, 0.0)));
                }

                if (g == null || e.run(g, foe.position(), 2.4, 1.7) || t[0] > 130) {
                    t[0] = -1;
                }

                return false;
            }

            return take.getAsBoolean();
        };
    }

    /** Охрана разнимает: игрока и противника кладут рядом, обоим — наручники, обоих — к начальнику. */
    private static void both(Event e, Fight f, Heat w) {
        OfficerEntity foe = f.foes.get(0).o;
        OfficerEntity[] g = w.g;
        e.run(() -> {
            if (g[0] == null) {
                g[0] = w.nosy == null ? e.lend(Life.KABAN) : w.nosy;
                g[1] = e.lend(g[0] != null && g[0].slot == 200 + Life.BOYKO ? Life.KABAN : Life.BOYKO);
            }

            e.goal = "Охрана!";
            Scene.title(e.p, Component.literal("ВСЕМ НА ПОЛ!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal(w.calm ? "Вы ложитесь сами" : "Присядьте — ляжете сами").withStyle(ChatFormatting.YELLOW), 40);
            e.speak(g[0], e.line("fight.guard"));
            alarm(e);
            hands(e, foe, w);
        });
        e.then("на пол", w.calm ? 6 : 16, null, () -> {
            w.calm |= e.p.isCrouching();
            return w.calm;
        });
        e.run(() -> {
            Life.closeUp(e, g[0]);
            if (!w.calm) {
                Fight.hurt(e, 3.0F);
            }

            // противника крутит второй охранник — рядом и одновременно
            Vec3 at = Scene.ground(e.level, e.p);
            if (foe.position().distanceTo(at) < 1.9) {
                foe.setPos(Walk.beside(e.level, Scene.ground(e.level, foe), Grab.forward(e.p.getYRot() + 90.0F).scale(1.2)));
            }

            e.hold(at, e.p.getYRot(), w.calm ? EscortEntity.HANDS : EscortEntity.STAND);
            if (g[1] != null) {
                e.also(second(e, g[1], foe));
            } else {
                foe.stay();
                foe.act(Act.HANDS);
            }

            Grab.player(e, () -> g[0], () -> null, new Grab.Manner(w.calm, w.eyes && w.mine ? 2 : 1), e.line("fight.guard"), null);
        });
        e.say(() -> g[0], "fight.obey", 26);
        e.join(200);
        boolean office = !LifeWar.broken(e.server, LifeWar.OFFICE);
        e.run(() -> {
            e.goal = "К начальнику, на объяснение";
            e.front = null;
            e.rear = g[0];
            e.tight = true;
            for (OfficerEntity o : new ArrayList<>(e.lent)) {
                if (o != foe && o != g[0] && o != g[1]) {
                    e.giveBack(o);
                }
            }

            if (office && g[1] != null) {
                List<Vec3> way = Life.way(e, new double[]{48.5, 24.2}, new double[]{48.5, 21.6}, new double[]{46.7, 20.6});
                e.also(Life.march(g[1], foe, way, 0.25, Direction.NORTH));
            }
        }).pause(26);
        if (office) {
            e.walk(() -> Life.way(e, new double[]{48.5, 24.2}, new double[]{48.5, 21.6}, new double[]{49.4, 20.6}), 0.24);
            e.join(300);
        }

        note(e, foe, w, office);
    }

    private static void note(Event e, OfficerEntity foe, Heat w, boolean office) {
        OfficerEntity[] g = w.g;
        OfficerEntity[] boss = new OfficerEntity[1];
        e.run(() -> {
            boss[0] = office ? e.lend(Life.WARDEN) : null;
            if (boss[0] == null) {
                // штаб разбит: объясняются на месте
                boss[0] = g[0];
            } else {
                e.go(boss[0], 48, 17, Direction.SOUTH, 1.0, Act.WRITE);
                if (e.esc != null) {
                    e.esc.face(180.0F);
                }
            }

            e.mode(EscortEntity.CUFFED);
        });
        String who = "Напротив сопит " + foe.title() + ", тоже в наручниках.";
        if (!w.eyes) {
            e.ask(() -> boss[0], 400, 0, () -> List.of(e.line("note.ask"), who), () -> List.of(
                Event.opt("«Упал с лестницы»", "Никого не сдать. Взыскание — обоим.", () -> {
                    e.say(() -> boss[0], "note.fell", 50);
                    e.run(() -> {
                        e.speak(foe, e.line("note.after.fell"));
                        Life.rep(e.p, e.r, 10);
                    }).pause(26);
                    uncuff(e, foe, g, office);
                    e.run(() -> Colony.bad(e.p, e.r, "драка"));
                }), Event.opt("«Он первый начал»", "Правда или нет — а сидеть ему.", () -> blame(e, foe, w, office, boss, "note.truth", -14)),
                Event.opt("«Это я начал»", "Взять всё на себя: карцер, зато уважение.", () -> mine(e, foe, boss, "note.mine", 20, 4))
            ));
        } else if (w.mine) {
            e.ask(() -> boss[0], 400, 2, () -> List.of(e.line("note.seen"), who), () -> List.of(
                Event.opt("«Да, я. Было за что»", "Карцер, но без добавки за враньё.", () -> mine(e, foe, boss, "note.seen.yes", 10, 3)), Event.opt("«Он первый начал»", "При живом свидетеле…", () -> {
                    e.r.snitch++;
                    mine(e, foe, boss, "note.seen.lie", -8, 5);
                }), Event.opt("(Молчать)", "Ни слова. Карцер, зато отряд оценит.", () -> mine(e, foe, boss, "note.seen.silent", 14, 4))
            ));
        } else {
            e.ask(() -> boss[0], 400, 2, () -> List.of(e.line("note.saw"), who), () -> List.of(
                Event.opt("«Он полез, я отбивался»", "Охрана подтвердит. Его — в карцер, вас отпустят.", () -> blame(e, foe, w, office, boss, "note.saw.yes", -6)),
                Event.opt("«Сами разберёмся»", "Карцер на двоих и уважение на одного.", () -> mine(e, foe, boss, "note.saw.both", 16, 2)), Event.opt("«Упали с лестницы»", "На плацу. Оба. Одновременно.", () -> {
                    e.say(() -> boss[0], "note.saw.fell", 50);
                    e.run(() -> {
                        e.speak(foe, e.line("note.after.fell"));
                        Life.rep(e.p, e.r, 10);
                    }).pause(26);
                    uncuff(e, foe, g, office);
                    e.run(() -> Colony.bad(e.p, e.r, "враньё начальнику"));
                })
            ));
        }
    }

    /** Сидеть ему: уводят у вас на глазах. */
    private static void blame(Event e, OfficerEntity foe, Heat w, boolean office, OfficerEntity[] boss, String key, int rep) {
        e.r.snitch++;
        e.say(() -> boss[0], key, 50, "n", whom(foe));
        e.run(() -> {
            e.speak(foe, e.line("rob.call"));
            Life.rep(e.p, e.r, rep);
            if (w.g[1] != null) {
                e.also(Life.march(w.g[1], foe, Life.way(e, new double[]{48.5, 24.2}, new double[]{61.0, 24.2}), 0.25, null));
            }
        }).pause(20);
        e.join(260);
        uncuff(e, foe, w.g, office);
        e.run(() -> Colony.tell(e.p, "За спиной шёпот: «" + e.line("note.after.truth") + "»"));
    }

    /** Сидеть вам. */
    private static void mine(Event e, OfficerEntity foe, OfficerEntity[] boss, String key, int rep, int hours) {
        e.say(() -> boss[0], key, 50);
        e.run(() -> {
            if (rep > 0) {
                e.speak(foe, e.line("note.after.fell"));
            }

            Life.rep(e.p, e.r, rep);
            foe.act(Act.STAND);
            e.giveBack(foe);
        });
        Life.toCell(e, hours, true, true);
    }

    /** Кого: «Серого — в ШИЗО». */
    static String whom(OfficerEntity o) {
        return switch (o.slot - 200) {
            case Life.DED -> "Деда Михалыча";
            case Life.LYOHA -> "Лёху";
            case Life.PROF -> "Профессора";
            case Life.TOLIK -> "Толика";
            case Life.ARKADY -> "Аркадия";
            default -> "Серого";
        };
    }

    private static void uncuff(Event e, OfficerEntity foe, OfficerEntity[] g, boolean office) {
        Grab.off(e, () -> g[0], office ? Campus.at(e.server, 48.5, 1, 20.6) : null, 0.0F);
        e.run(() -> {
            e.goal = null;
            e.sound(SoundEvents.CHAIN_BREAK, 0.8F, 1.3F);
            foe.act(Act.STAND);
        });
    }

    // ------------------------------------------------------------------ чужая драка

    static Event brawl(ServerPlayer p) {
        Event e = new Event(p, "чужая драка");
        OfficerEntity a = e.lend(Life.TOLIK);
        OfficerEntity b = e.lend(Life.ARKADY);
        OfficerEntity ded = e.lend(Life.DED);
        int[] bet = {0};
        int[] end = {0};
        Vec3[] ring = new Vec3[1];
        e.run(() -> {
            ring[0] = b.position();
            a.wild = true;
        });
        e.then("сошлись", 240, null, () -> {
            return e.run(a, b.position(), 1.7, 1.25);
        });
        e.run(() -> {
            b.wild = true;
            a.act(Act.FIGHT);
            b.act(Act.FIGHT);
            e.speak(a, e.line("brawl.start"));
            e.goal = "Дерутся " + a.title() + " и " + b.title();
        });
        // бьются по очереди всё время, пока решаете
        boolean[] kicked = {false};
        int[] seen = {0};
        OfficerEntity[] cop = new OfficerEntity[2];
        e.every = () -> {
            if (a.act() != Act.FIGHT || b.act() != Act.FIGHT) {
                return;
            }

            if (cop[0] == null && e.total % 4 == 0) {
                OfficerEntity by = Eyes.guard(a);
                seen[0] = by == null ? Math.max(0, seen[0] - 2) : seen[0] + 4;
                if (seen[0] >= 24) {
                    // при охране долго не подерёшься
                    by.sayTo(p, e.line(Eyes.tower(by) ? "fight.tower" : "fight.seen"));
                    e.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.6F, 1.9F);
                    cop[0] = e.lend(Life.KABAN);
                    cop[1] = e.lend(Life.BOYKO);
                }
            }

            if (cop[0] != null) {
                if (e.run(cop[0], a.position(), 2.6, 1.6)) {
                    cop[0].stay();
                }

                if (cop[1] != null && e.run(cop[1], b.position(), 2.6, 1.6)) {
                    cop[1].stay();
                }
            }

            a.lookAt(b.position());
            b.lookAt(a.position());
            if (e.total % 17 == 0) {
                OfficerEntity x = e.total % 34 == 0 ? a : b;
                OfficerEntity y = x == a ? b : a;
                x.swing(InteractionHand.MAIN_HAND, true);
                e.level.broadcastDamageEvent(y, e.level.damageSources().generic());
                y.knockback(0.18, x.getX() - y.getX(), x.getZ() - y.getZ());
                if (e.p.getRandom().nextInt(4) == 0) {
                    e.mutter(y, "fight.hurt");
                }
            }
        };
        e.come(() -> ded, 2.4, 1.3, 130);
        e.ask(() -> ded, 220, 3, () -> List.of("Гляди-ка, сцепились! Ставка три кредо: кто кого?"), () -> List.of(
            new Event.Option("Ставлю на Толика", "Быстрый, но трусоватый. 3 ₭.", e.r.account >= 3, () -> bet[0] = 1), new Event.Option("Ставлю на Аркадия", "Бухгалтер бьёт точно по счетам. 3 ₭.", e.r.account >= 3, () -> bet[0] = 2),
            Event.opt("Разнять", "Нажмите на любого из них. Можете получить сами.", () -> bet[0] = 3), Event.opt("Не моё дело", "Каша интереснее.", () -> bet[0] = 0)
        ));
        e.run(() -> {
            e.goal = bet[0] == 3 ? "Разнимите: нажмите на дерущихся" : e.goal;
            e.onHit = o -> {
                if (o != a && o != b || end[0] != 0) {
                    return false;
                }

                if (e.p.getRandom().nextInt(100) < 35 && !kicked[0]) {
                    kicked[0] = true;
                    o.swing(InteractionHand.MAIN_HAND, true);
                    Fight.hurt(e, 2.0F);
                    e.mutter(o, "brawl.kick");
                    return true;
                }

                end[0] = 1;
                return true;
            };
        });
        e.then("дерутся", 260, null, () -> end[0] != 0 || cop[0] != null);
        e.run(() -> {
            e.onHit = null;
            if (end[0] == 1) {
                e.goal = null;
                a.act(Act.STAND);
                b.act(Act.STAND);
                Life.rep(p, e.r, 8);
                e.say(() -> b, "brawl.split", 40);
                return;
            }

            // никто не разнял — разнимает охрана, на глазах у всех
            OfficerEntity k = e.lend(Life.KABAN);
            OfficerEntity w = e.lend(Life.BOYKO);
            boolean first = e.p.getRandom().nextBoolean();
            e.run(() -> {
                if (cop[0] == null) {
                    e.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.6F, 1.9F);
                }

                cop[0] = k;
                e.goal = "Охрана! Держитесь в стороне";
                k.wild = true;
                w.wild = true;
            });
            e.then("бегут", 200, null, () -> {
                return e.run(k, a.position(), 2.6, 1.6) & e.run(w, b.position(), 2.6, 1.6);
            });
            e.run(() -> {
                if (k.distanceTo(a) > 6.0F) {
                    k.setPos(Walk.beside(e.level, a.position(), new Vec3(2.0, 0.0, 0.0)));
                }

                if (w.distanceTo(b) > 6.0F) {
                    w.setPos(Walk.beside(e.level, b.position(), new Vec3(-2.0, 0.0, 0.0)));
                }

                if (a.distanceTo(b) < 1.9F) {
                    Vec3 d = a.position().subtract(b.position());
                    a.setPos(Walk.beside(e.level, a.position(), new Vec3(d.x, 0.0, d.z).normalize().scale(0.9)));
                }

                e.speak(k, e.line("fight.guard"));
                e.also(Grab.npc(k, a, e.line("fight.baton"), true));
                e.also(Grab.npc(w, b, e.line("fight.obey"), true));
            });
            e.join(200);
            e.run(() -> {
                if (bet[0] == 1 || bet[0] == 2) {
                    boolean won = first == (bet[0] == 1);
                    e.r.account += won ? 3 : -3;
                    e.mutter(ded, won ? "brawl.bet.win" : "brawl.bet.lose");
                    Colony.info(p, won ? "+3 ₭: ваш стоял дольше" : "−3 ₭: ваш лёг первым", won ? ChatFormatting.GREEN : ChatFormatting.RED);
                }

                e.goal = "Обоих повели в ШИЗО";
                e.also(Life.march(k, a, Life.way(e, new double[]{86.0, 39.5}, new double[]{87.0, 42.0}), 0.25, null));
                e.also(Life.march(w, b, Life.way(e, new double[]{85.4, 39.5}, new double[]{86.4, 38.0}), 0.25, null));
            });
            e.join(420);
        });
        return e;
    }

    // ------------------------------------------------------------------ ночь

    /** Сидит, а карманы полные: на приёмке проглядели (или вещи появились уже тут). Ведут себя соответственно. */
    static Event late(ServerPlayer p) {
        Event e = new Event(p, "личный обыск");
        e.firm = true;
        OfficerEntity k = e.lend(Life.KABAN);
        OfficerEntity w = e.lend(Life.BOYKO);
        e.run(() -> {
            e.goal = "Личный обыск";
            e.sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 0.6F);
        });
        e.come(() -> k, 1.7, 1.7, 200);
        e.run(() -> {
            e.speak(k, e.line("search.late"));
            e.hold(Scene.ground(e.level, p), p.getYRot(), EscortEntity.HANDS);
        }).pause(30);
        e.come(() -> w, 2.2, 1.6, 120);
        e.run(() -> {
            Life.closeUp(e, k, w);
            e.speak(k, e.line("cop.frisk"));
        }).pause(20);
        Search.show(e, () -> k, false);
        e.run(() -> {
            if ((e.r.found & (Search.BLAST | Search.FIRE)) != 0) {
                e.say(() -> k, "search.late2", 40);
            }
        });
        e.run(() -> {
            e.letGo();
            e.goal = null;
            k.act(Act.STAND);
        });
        return e;
    }

    static Event search(ServerPlayer p) {
        Event e = new Event(p, "шмон");
        e.firm = true;
        OfficerEntity k = e.lend(Life.KABAN);
        OfficerEntity w = e.lend(Life.BOYKO);
        List<OfficerEntity> men = new ArrayList<>();
        boolean[] rude = {false};
        e.run(() -> {
            e.goal = "Шмон";
            alarm(e);
            e.go(k, 49, 36, Direction.WEST, 1.5, Act.BACK);
            e.go(w, 51, 36, Direction.EAST, 1.5, Act.GUARD);
            for (int i = Life.DED; i <= Life.ARKADY; i++) {
                OfficerEntity o = e.lend(i);
                if (o != null) {
                    men.add(o);
                    int n = i - Life.DED;
                    boolean west = n < 4;
                    int z = 36 + (west ? n + 1 : n - 4) * 2;
                    o.act(Act.STAND);
                    e.go(o, west ? 45 : 55, z, west ? Direction.WEST : Direction.EAST, 1.0, Act.SPREAD);
                }
            }
        });
        e.then("вошли", 150, null, () -> k.there() && w.there());
        e.ask(() -> k, 150, 0, () -> List.of(e.line("search.come")), () -> List.of(
            Event.opt("Встать к стене", "Руки в стороны, лицом к кирпичам.", () -> {
            }), Event.opt("«Дайте поспать, начальник»", "Кабан этого не любит.", () -> rude[0] = true)
        ));
        e.run(() -> {
            if (rude[0]) {
                Life.closeUp(e, k, w);
                e.hold(Scene.ground(e.level, p), p.getYRot(), EscortEntity.STAND);
                Life.rep(p, e.r, 5);
                Grab.player(e, () -> k, () -> w, false, e.line("fight.baton"), Lines.pick(p, "cop.frisk"));
            } else {
                e.pose(Campus.at(e.server, 45.5, 1, 36.5), 90.0F, EscortEntity.SPREAD);
            }

            e.run(() -> {
                k.puppet();
                w.puppet();
            });
            e.then("обходит", 90, null, () -> Grab.near(w, men.isEmpty() ? w.position() : men.get(men.size() - 1).position().add(-1.0, 0.0, 0.0), 0.14, p.position()));
            e.say(() -> w, "search.other", 40);
            if (!rude[0]) {
                e.then("к вам", 90, null, () -> Grab.near(k, Campus.at(e.server, 46.6, 1, 36.5), 0.16, Campus.at(e.server, 43, 1, 36.5)));
                e.run(() -> k.act(Act.FRISK));
                e.say(() -> k, "search.hands", 46);
            }

            Search.again(e, () -> k);
            e.run(() -> {
                if (e.r.doll) {
                    // вы у стенки, а на койке кто-то спит
                    Plan.undress(p, e.r);
                    Plan.sus(p, e.r, 15);
                    e.say(() -> k, "search.doll", 46);
                }
            });
            e.run(() -> {
                List<String> had = Life.contraband(e.r);
                // чем больше на вас думают, тем тщательнее ищут
                int chance = Math.max(6, Math.min(95, new int[]{74, 34, 20, 9}[Math.floorMod(e.r.stash, 4)] + e.r.sus / 3));
                if (had.isEmpty() || p.getRandom().nextInt(100) >= chance) {
                    e.say(() -> k, "search.clean", 34);
                    e.run(() -> {
                        if (!had.isEmpty()) {
                            Colony.info(p, "Тайник " + Life.STASH[Math.floorMod(e.r.stash, 4)] + " не нашли", ChatFormatting.GREEN);
                        }
                    });
                    free(e, rude[0], k);
                    return;
                }

                Plan.sus(p, e.r, 15);
                boolean grave = (e.r.bag & Life.UNIFORM) != 0 || e.r.rope > 0;
                e.say(() -> k, "search.found", 40, "n", String.join(", ", had));
                e.run(() -> {
                    e.r.spoon = false;
                    e.r.rope = 0;
                    e.r.bag &= Life.ROBE;
                    Custody.dirty(p);
                });
                if (grave) {
                    if (!rude[0]) {
                        Grab.player(e, () -> k, () -> w, true, e.line("fight.obey"), null);
                    }

                    Life.toCell(e, 4, true, true);
                } else {
                    free(e, rude[0], k);
                    e.run(() -> Colony.bad(p, e.r, "запрещённые предметы"));
                }
            });
        });
        return e;
    }

    private static void free(Event e, boolean cuffed, OfficerEntity k) {
        if (cuffed) {
            Grab.off(e, () -> k, null, 90.0F);
        }

        e.run(() -> {
            e.letGo();
            e.goal = null;
            k.act(Act.STAND);
        });
    }

    static Event dark(ServerPlayer p) {
        Event e = new Event(p, "тёмная");
        OfficerEntity g = e.lend(Life.GREY);
        OfficerEntity l = e.lend(Life.LYOHA);
        int[] way = {0};
        e.run(() -> {
            e.goal = "Кто-то идёт к вашей койке…";
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0, false, false));
            e.sound(SoundEvents.STONE_STEP, 1.0F, 0.6F);
        });
        e.come(() -> g, 2.0, 1.0, 160);
        e.come(() -> l, 2.2, 1.0, 60);
        e.ask(() -> g, 140, 0, () -> List.of(e.line("dark.come")), () -> List.of(
            Event.opt("Терпеть молча", "Закрыть голову. Больно, но честно.", () -> way[0] = 0), Event.opt("Драться", "Двое на одного, в темноте.", () -> way[0] = 1), Event.opt("Орать «Охрана!»", "Спасёт. Сегодня.", () -> way[0] = 2)
        ));
        e.run(() -> {
            if (way[0] == 1) {
                start(e, Life.GREY, Life.LYOHA);
                e.run(() -> e.r.snitch = Math.max(0, e.r.snitch - 1));
                return;
            }

            if (way[0] == 2) {
                OfficerEntity k = e.lend(Life.KABAN);
                e.run(() -> Life.rep(p, e.r, -12));
                e.come(() -> k, 3.0, 1.6, 160);
                e.run(() -> {
                    e.speak(k, e.line("rob.guard"));
                    e.also(Grab.npc(k, g, e.line("fight.baton"), true));
                });
                e.join(160);
                return;
            }

            e.run(() -> e.hold(Scene.ground(e.level, p), p.getYRot(), EscortEntity.COWER));
            for (int i = 0; i < 5; i++) {
                int n = i;
                e.run(() -> {
                    OfficerEntity o = n % 2 == 0 ? g : l;
                    o.swing(InteractionHand.MAIN_HAND, true);
                    e.sound(SoundEvents.PLAYER_ATTACK_STRONG, 0.9F, 0.7F + n * 0.05F);
                    Fight.hurt(e, 2.0F);
                }).pause(13);
            }

            e.run(() -> e.mode(EscortEntity.LIE));
            e.say(() -> g, "dark.after", 50);
            e.run(() -> {
                e.r.snitch = 0;
                Life.rep(p, e.r, 12);
                e.letGo();
                e.goal = null;
                Colony.tell(p, "Долг закрыт: доносы вам больше не вспоминают.");
            });
        });
        return e;
    }

    // ------------------------------------------------------------------ бунт

    static Event riot(ServerPlayer p) {
        Event e = new Event(p, "бунт");
        e.firm = true;
        e.r.past |= Life.RIOT;
        OfficerEntity g = e.lend(Life.GREY);
        OfficerEntity k = e.lend(Life.KABAN);
        List<OfficerEntity> men = new ArrayList<>();
        List<OfficerEntity> squad = new ArrayList<>();
        int[] way = {0};
        e.run(() -> {
            e.goal = "Бунт в столовой";
            int n = 0;
            for (int i = Life.DED; i <= Life.ARKADY; i++) {
                OfficerEntity o = e.lend(i);
                if (o != null) {
                    men.add(o);
                    e.go(o, 66 + n * 2 % 9, 30 - n / 5 * 2, Direction.NORTH, 1.3, Act.CHEER);
                    n++;
                }
            }

            e.speak(g, e.line("riot.start"));
            alarm(e);
        });
        e.every = () -> {
            if (e.total % 34 == 0 && way[0] < 5 && !men.isEmpty()) {
                OfficerEntity o = men.get(p.getRandom().nextInt(men.size()));
                if (o.act() == Act.CHEER && !o.speaking()) {
                    e.mutter(o, "riot.crowd");
                    e.level.playSound(null, o.blockPosition(), SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.HOSTILE, 1.0F, 0.7F);
                }
            }
        };
        e.pause(90);
        e.come(() -> g, 2.4, 1.3, 120);
        e.ask(() -> g, 240, 1, () -> List.of("Ну что, {к}? Ты с нами или с кашей?".replace("{к}", e.r.nick.isEmpty() ? p.getName().getString() : e.r.nick)), () -> List.of(
            Event.opt("Встать со всеми", "Уважение взлетит. Потом вас скрутят.", () -> way[0] = 1), Event.opt("Сесть на пол, руки за голову", "Переждать. Тихо и скучно.", () -> way[0] = 2),
            Event.opt("Выйти к охране и договориться", "Нужны уважение и поощрения.", () -> way[0] = 3)
        ));
        e.run(() -> {
            e.go(g, 70, 28, Direction.NORTH, 1.3, Act.CHEER);
            for (int i = 0; i < 4; i++) {
                OfficerEntity o = e.actor(OfficerEntity.WATCH, 25, "Спецназ", Campus.at(e.server, 66.0 + i, 1, 19.5), 0.0F);
                if (o != null) {
                    o.hold(Items.STICK, Items.SHIELD);
                    o.act(Act.SHIELD);
                    squad.add(o);
                }
            }

            e.go(k, 70, 23, Direction.SOUTH, 1.3, Act.RADIO);
            if (way[0] == 1) {
                e.mutter(g, "riot.join");
                Habits.rumor(p, "riot", null);
                Life.rep(p, e.r, 25);
                e.pose(Campus.at(e.server, 71.5, 1, 27.5), 180.0F, EscortEntity.STAND);
            } else if (way[0] == 2) {
                e.pose(Campus.at(e.server, 76.5, 1, 30.0), 180.0F, EscortEntity.COWER);
            } else {
                e.pose(Campus.at(e.server, 70.5, 1, 26.0), 180.0F, EscortEntity.STAND);
            }
        }).pause(20);
        e.say(() -> k, "riot.shield", 20);
        e.then("щиты", 160, null, () -> {
            boolean all = true;
            for (int i = 0; i < squad.size(); i++) {
                all &= Grab.near(squad.get(i), Campus.at(e.server, 66.5 + i * 2.6, 1, way[0] == 3 ? 23.5 : 26.0), 0.11, Campus.at(e.server, 66.5 + i * 2.6, 1, 32));
            }

            if (e.total % 12 == 0) {
                e.sound(SoundEvents.SHIELD_BLOCK.value(), 0.7F, 0.6F);
            }

            return all;
        });
        e.run(() -> {
            if (way[0] == 3 && p.getRandom().nextInt(100) < 40 + e.r.goods * 10 + e.r.rep / 3) {
                way[0] = 6;
                e.say(() -> k, "riot.talk", 60);
                e.run(() -> {
                    for (OfficerEntity o : men) {
                        o.act(Act.STAND);
                    }

                    Life.rep(p, e.r, 15);
                    Colony.good(p, e.r, "остановил бунт словами");
                    e.letGo();
                    e.goal = null;
                });
                return;
            }

            // всех на землю: щиты бьют, строй ложится, каждому — наручники
            e.run(() -> {
                int join = way[0];
                way[0] = join + 5;
                e.sound(SoundEvents.SHIELD_BREAK.value(), 1.4F, 0.7F);
                e.sound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.2F, 0.6F);
                e.level.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, p.getX(), p.getY() + 0.5, p.getZ(), 40, 4.0, 0.5, 3.0, 0.02);
                for (int i = 0; i < men.size(); i++) {
                    OfficerEntity o = men.get(i);
                    if (i < squad.size() && o != null) {
                        e.also(Grab.npc(squad.get(i), o, e.line("fight.baton"), false));
                    } else if (o != null) {
                        o.puppet();
                        o.act(Act.PRONE);
                    }
                }
            }).pause(16);
            if (way[0] == 2) {
                e.join(160);
                e.say(() -> k, "riot.end", 50);
                e.run(() -> {
                    e.letGo();
                    e.goal = null;
                    Colony.good(p, e.r, "не участвовал в беспорядках");
                    Life.rep(p, e.r, -10);
                });
            } else {
                e.run(() -> Life.closeUp(e, k));
                Grab.player(e, () -> k, () -> null, false, e.line("fight.baton"), null);
                e.join(160);
                e.say(() -> k, "riot.end", 40);
                Life.toCell(e, 5, true, true);
            }
        });
        return e;
    }

    /** Второй и третий конвоиры, когда своих не хватает. */
    static ModNpc extra(Event e, double u, double t) {
        return e.actor(OfficerEntity.CONVOY, 9, "Конвоир Лысенко", Campus.at(e.server, u, 1, t), 0.0F);
    }
}

package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import java.util.ArrayList;
import java.util.List;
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
            start(e, Life.GREY);
        } else {
            e.mutter(o, "fight.hurt");
            start(e, i);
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
        alarm(e);
        Life.toCell(e, 6, false, false);
        return e;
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

    /** Круг зевак вокруг драки. */
    static void crowd(Event e, Vec3 at, int... not) {
        int n = 0;
        for (int i = Life.DED; i <= Life.ARKADY; i++) {
            OfficerEntity o = Colony.person(i, e.level);
            boolean out = o == null || o.borrowed || o.isSleeping() || o.position().distanceTo(at) > 38.0;
            for (int k : not) {
                out |= i == k;
            }

            if (!out) {
                e.lend(i);
                double a = n++ * 1.25 + 0.6;
                Vec3 v = at.add(Math.cos(a) * 4.3, 0.0, Math.sin(a) * 4.3);
                float yaw = (float)Math.toDegrees(Math.atan2(v.x - at.x, at.z - v.z));
                o.send(net.minecraft.core.BlockPos.containing(v), yaw, 1.3, n % 3 == 0 ? Act.CROSSED : Act.CHEER);
            }
        }
    }

    static void start(Event e, int... who) {
        Fight[] f = new Fight[1];
        OfficerEntity[] g = new OfficerEntity[2];
        int[] come = {0};
        e.run(() -> {
            e.firm = true;
            f[0] = new Fight(e);
            for (int i : who) {
                double[] b = body(i);
                f[0].add(e.lend(i), b[0], (float)b[1]);
            }

            e.r.fights++;
            e.goal = "Драка! Бить — нажатие, закрыться — присесть";
            e.onHit = f[0]::hit;
            Scene.title(e.p, Component.literal("ДРАКА").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Замах виден: приседайте или отходите").withStyle(ChatFormatting.YELLOW), 34);
            crowd(e, e.p.position(), who);
            come[0] = 300 + e.p.getRandom().nextInt(160);
        });
        e.then("драка", 1400, null, () -> {
            Fight x = f[0];
            if (x.age % 46 == 20) {
                List<OfficerEntity> l = new ArrayList<>(e.lent);
                l.removeIf(o -> x.foes.stream().anyMatch(q -> q.o == o) || o == g[0] || o == g[1] || o.speaking() || o.distanceTo(e.p) > 12.0F);
                if (!l.isEmpty()) {
                    e.mutter(l.get(e.p.getRandom().nextInt(l.size())), "fight.crowd");
                }
            }

            if (x.age == come[0]) {
                // свисток: охрана бежит
                e.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.6F, 1.9F);
                g[0] = e.lend(Life.KABAN);
                g[1] = e.lend(Life.BOYKO);
                for (OfficerEntity o : g) {
                    if (o != null) {
                        o.hold(Items.STICK, null);
                    }
                }

                Colony.info(e.p, "Свисток! Бежит охрана", ChatFormatting.GOLD);
            }

            if (x.age > come[0]) {
                boolean here = e.chase(g[0], 3.4, 1.6) & e.chase(g[1], 3.6, 1.6);
                if (here || x.age > come[0] + 170) {
                    x.stop();
                    return true;
                }
            }

            return x.tick();
        });
        e.run(() -> {
            e.onHit = null;
            Fight x = f[0];
            e.r.wins += x.result == Fight.WON ? 1 : 0;
            if (x.result == Fight.LOST) {
                x.stop();
                lost(e, x);
            } else if (x.result == Fight.WON && x.age < come[0] && e.p.getRandom().nextInt(100) < 45) {
                quiet(e, x);
            } else {
                x.stop();
                both(e, x, g);
            }
        });
    }

    /** Победил, и охрана не видела. */
    private static void quiet(Event e, Fight f) {
        e.goal = null;
        Life.rep(e.p, e.r, 14);
        e.pause(50);
        e.run(() -> {
            OfficerEntity o = f.foes.get(0).o;
            o.act(Act.STAND);
            e.speak(o, e.line("fight.win"));
        }).pause(30);
    }

    /** Нокаут: темнота и медчасть. */
    private static void lost(Event e, Fight f) {
        Life.rep(e.p, e.r, f.hits > 3 ? 3 : -5);
        e.run(() -> {
            OfficerEntity o = f.foes.get(0).o;
            e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.LIE);
            e.sound(SoundEvents.PLAYER_BIG_FALL, 1.0F, 0.7F);
            e.speak(o, e.line("fight.lose"));
        }).pause(44);
        LifeDay.hospital(e, "Темнота. Где-то спорят, кто вас понесёт…");
    }

    // ------------------------------------------------------------------ скрутили обоих

    /** Охрана разнимает: игрока и противника кладут рядом, обоим — наручники, обоих — к начальнику. */
    private static void both(Event e, Fight f, OfficerEntity[] g) {
        OfficerEntity foe = f.foes.get(0).o;
        boolean[] calm = {false};
        int[] hits = {f.hits};
        e.run(() -> {
            e.goal = "Охрана! Присядьте, чтобы лечь самому";
            if (g[0] == null) {
                g[0] = e.lend(Life.KABAN);
                g[1] = e.lend(Life.BOYKO);
            }

            Scene.title(e.p, Component.literal("ВСЕМ НА ПОЛ!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Присядьте — ляжете сами. Дёрнетесь — помогут.").withStyle(ChatFormatting.YELLOW), 50);
            e.speak(g[0], e.line("fight.guard"));
            alarm(e);
            for (OfficerEntity o : e.lent) {
                // зеваки — в стороны и руки за голову
                if (o != foe && o != g[0] && o != g[1]) {
                    o.stay();
                    o.act(Act.HANDS);
                }
            }
        });
        e.then("на пол", 60, null, () -> {
            e.chase(g[0], 2.6, 1.6);
            e.chase(g[1], 2.8, 1.6);
            calm[0] |= e.p.isCrouching();
            return calm[0];
        });
        e.run(() -> {
            Life.closeUp(e, g);
            if (!calm[0]) {
                Fight.hurt(e, 3.0F);
            }

            // противника крутит второй охранник — рядом и одновременно
            Vec3 at = Scene.ground(e.level, e.p);
            if (foe.position().distanceTo(at) < 1.9) {
                foe.setPos(Walk.beside(e.level, Scene.ground(e.level, foe), Grab.forward(e.p.getYRot() + 90.0F).scale(1.2)));
            }

            e.hold(at, e.p.getYRot(), calm[0] ? EscortEntity.HANDS : EscortEntity.STAND);
            e.also(Grab.npc(g[1], foe, e.line("fight.baton"), true));
        });
        Grab.player(e, () -> g[0], () -> null, false, e.line("fight.guard"), null);
        e.say(() -> g[0], "fight.obey", 26);
        e.join(120);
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

            List<Vec3> way = Life.way(e, new double[]{48.5, 24.2}, new double[]{48.5, 21.6}, new double[]{46.7, 20.6});
            e.also(Life.march(g[1], foe, way, 0.25, Direction.NORTH));
        }).pause(26);
        e.walk(() -> Life.way(e, new double[]{48.5, 24.2}, new double[]{48.5, 21.6}, new double[]{49.4, 20.6}), 0.24);
        e.join(300);
        note(e, foe, g, hits);
    }

    private static void note(Event e, OfficerEntity foe, OfficerEntity[] g, int[] hits) {
        OfficerEntity[] boss = new OfficerEntity[1];
        e.run(() -> {
            boss[0] = e.lend(Life.WARDEN);
            if (boss[0] != null) {
                e.go(boss[0], 48, 17, Direction.SOUTH, 1.0, Act.WRITE);
            }

            e.mode(EscortEntity.CUFFED);
            if (e.esc != null) {
                e.esc.face(180.0F);
            }
        });
        e.ask(() -> boss[0] == null ? g[0] : boss[0], 400, 0, () -> List.of(e.line("note.ask"), "Напротив сопит " + foe.title() + ", тоже в наручниках."), () -> List.of(
            Event.opt("«Упал с лестницы»", "Никого не сдать. Взыскание — обоим.", () -> {
                e.say(() -> boss[0], "note.fell", 50);
                e.run(() -> {
                    e.speak(foe, e.line("note.after.fell"));
                    Life.rep(e.p, e.r, 10);
                }).pause(26);
                uncuff(e, foe, g);
                e.run(() -> Colony.bad(e.p, e.r, "драка"));
            }), Event.opt("«Он первый начал»", "Правда или нет — а сидеть ему.", () -> {
                e.r.snitch++;
                e.say(() -> boss[0], "note.truth", 50, "n", whom(foe));
                e.run(() -> {
                    e.speak(foe, e.line("rob.call"));
                    Life.rep(e.p, e.r, -14);
                    e.also(Life.march(g[1], foe, Life.way(e, new double[]{48.5, 24.2}, new double[]{61.0, 24.2}), 0.25, null));
                }).pause(20);
                e.join(260);
                uncuff(e, foe, g);
                e.run(() -> Colony.tell(e.p, "За спиной шёпот: «" + e.line("note.after.truth") + "»"));
            }), Event.opt("«Это я начал»", "Взять всё на себя: карцер, зато уважение.", () -> {
                e.say(() -> boss[0], "note.mine", 50);
                e.run(() -> {
                    e.speak(foe, e.line("note.after.fell"));
                    Life.rep(e.p, e.r, 20);
                    foe.act(Act.STAND);
                    e.giveBack(foe);
                });
                Life.toCell(e, 4, true, true);
            })
        ));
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

    private static void uncuff(Event e, OfficerEntity foe, OfficerEntity[] g) {
        Grab.off(e, () -> g[0], Campus.at(e.server, 48.5, 1, 20.6), 0.0F);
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
        e.every = () -> {
            if (a.act() != Act.FIGHT || b.act() != Act.FIGHT) {
                return;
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
        e.then("дерутся", 260, null, () -> end[0] != 0);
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
                e.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.6F, 1.9F);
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

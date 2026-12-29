package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Будни: проверка, знакомство, наряды, посылки, свидания, кино, футбол, байки, медчасть, жизнь в карцере. */
final class LifeDay {
    private LifeDay() {
    }

    private static OfficerEntity someone(Event e, int... not) {
        List<OfficerEntity> l = new ArrayList<>();
        for (int i = Life.DED; i <= Life.ARKADY; i++) {
            OfficerEntity o = Colony.person(i, e.level);
            boolean out = o == null || o.speaking() || o.distanceTo(e.p) > 18.0F;
            for (int k : not) {
                out |= i == k;
            }

            if (!out) {
                l.add(o);
            }
        }

        return l.isEmpty() ? null : l.get(e.p.getRandom().nextInt(l.size()));
    }

    private static void laugh(Event e, int n) {
        for (int i = 0; i < n; i++) {
            e.mutter(someone(e), "roll.laugh");
        }
    }

    // ------------------------------------------------------------------ проверка на плацу

    static Event roll(ServerPlayer p, int bit) {
        Event e = new Event(p, "проверка");
        OfficerEntity k = e.lend(Life.KABAN);
        if (k == null) {
            e.r.marks |= bit;
            Custody.dirty(p);
            return null;
        }

        e.run(() -> {
            e.goal = "Проверка: слушайте фамилию";
            e.go(k, 70, 23, Direction.SOUTH, 1.2, Act.WRITE);
            k.hold(Items.WRITABLE_BOOK, null);
        });
        Life.lineUp(e, Campus.at(e.server, 70.5, 1, 26.5), 180.0F);
        e.then("вышел", 80, null, k::there);
        e.say(() -> k, "roll.start", 40);
        for (int n = 0; n < 3; n++) {
            OfficerEntity[] who = new OfficerEntity[1];
            e.run(() -> {
                who[0] = someone(e);
                if (who[0] != null) {
                    k.bubble(who[0].title().replaceFirst("^.* ", "") + "!");
                }
            }).pause(15);
            e.run(() -> e.mutter(who[0], "yes")).pause(17);
        }

        e.ask(() -> k, 170, 0, () -> List.of(e.line("roll.you")), () -> {
            String joke = e.line("roll.joke");
            return List.of(Event.opt("«" + e.line("yes").replaceAll("[«»]", "") + "»", "Ответить как положено.", () -> {
                e.r.marks |= bit;
                Custody.dirty(p);
                e.say(() -> k, "roll.ok", 26);
                rollEnd(e, k);
            }), Event.opt(joke, "Отряд посмеётся. Кабан — как повезёт.", () -> {
                e.r.marks |= bit;
                Custody.dirty(p);
                e.run(() -> laugh(e, 3)).pause(22);
                if (p.getRandom().nextInt(100) < 55) {
                    Life.rep(p, e.r, 3);
                    e.say(() -> k, "roll.joke.ok", 34);
                } else {
                    Life.rep(p, e.r, 5);
                    e.say(() -> k, "roll.joke.bad", 24);
                    pushups(e, 8, () -> k);
                }

                rollEnd(e, k);
            }), Event.opt("(Промолчать)", "Это запишут.", () -> {
                e.r.marks |= bit;
                e.say(() -> k, "roll.silent", 34);
                rollEnd(e, k);
                e.run(() -> Colony.bad(p, e.r, "молчал на проверке"));
            }));
        });
        return e;
    }

    private static void rollEnd(Event e, OfficerEntity k) {
        e.say(() -> k, "roll.end", 24);
        e.run(() -> {
            e.letGo();
            e.goal = null;
            e.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.2F);
        });
    }

    // ------------------------------------------------------------------ отжимания, турник, скамейка

    /** Считает повторы: прыжок или присед — одно движение. */
    private static final class Reps {
        int done;
        int idle;
        boolean held;

        /** true — ещё один повтор. */
        boolean tick(Event e) {
            boolean now = e.jump() || e.crouch() || e.p.swinging && e.p.swingTime <= 1;
            boolean rep = now && !this.held;
            this.held = now;
            this.idle = rep ? 0 : this.idle + 1;
            if (rep) {
                this.done++;
            }

            return rep;
        }
    }

    static void pushups(Event e, int n, Supplier<OfficerEntity> by) {
        Reps r = new Reps();
        e.run(() -> {
            e.pose(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.PUSHUP);
            e.goal = "Отжимания: жмите прыжок · 0 из " + n;
            e.speak(by.get(), e.line("push.order", "n", n));
            r.held = true;
        }).pause(8);
        e.then("отжимания", n * 40 + 160, null, () -> {
            if (r.tick(e)) {
                e.goal = "Отжимания: " + r.done + " из " + n;
                e.sound(SoundEvents.PLAYER_BREATH, 0.5F, 1.1F);
                Colony.info(e.p, r.done + "!", ChatFormatting.AQUA);
                if (r.done % 3 == 0) {
                    e.mutter(by.get(), "push.count");
                }
            }

            return r.done >= n || r.idle > 130;
        });
        e.run(() -> {
            e.mode(EscortEntity.STAND);
            boolean ok = r.done >= n;
            e.speak(by.get(), e.line(ok ? "push.end" : "push.fail"));
            if (!ok) {
                e.run(() -> Colony.bad(e.p, e.r, "не выполнил приказ"));
            }
        }).pause(20);
    }

    static Event pullups(ServerPlayer p) {
        Event e = new Event(p, "турник");
        Reps r = new Reps();
        e.run(() -> {
            e.pose(Campus.at(e.server, 67.55, 1, 54.4), 0.0F, EscortEntity.PULLUP);
            e.goal = "Турник: прыжок — подтянуться, присесть — слезть";
            r.held = true;
        });
        e.then("турник", 1200, null, () -> {
            boolean quit = e.crouch() && e.total > 10;
            if (!quit && r.tick(e)) {
                Colony.info(p, r.done + (r.done == 10 ? " — зачёт!" : ""), ChatFormatting.AQUA);
                e.sound(SoundEvents.PLAYER_BREATH, 0.5F, 0.9F);
                if (r.done == 10) {
                    Life.rep(p, e.r, 2);
                    if ((e.r.marks & Colony.GYM) == 0) {
                        e.r.marks |= Colony.GYM;
                        Colony.less(p, e.r, 20);
                        Colony.tell(p, "Десять подтягиваний! Зарядка засчитана: срок −20 минут.");
                    }
                }
            }

            return quit || r.idle > 260;
        });
        e.run(() -> e.loose(Campus.at(e.server, 67.5, 1, 53.2)));
        return e;
    }

    /** Сесть на скамейку или стул; в столовой с едой в руках — поесть. */
    static Event sit(ServerPlayer p, int u, int y, int t, Direction back) {
        Event e = new Event(p, "сидит");
        Direction face = back.getOpposite();
        Vec3 at = Campus.at(e.server, u + 0.5 + face.getStepX() * 0.12, y, t + 0.5 + face.getStepZ() * 0.12);
        // спинка ступеньки — там, куда она «поднимается»; сидят лицом от неё
        float yaw = face.toYRot();
        int[] food = {-1};
        e.run(() -> {
            e.pose(at, yaw, EscortEntity.REST);
            e.goal = null;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(Items.MUSHROOM_STEW) || s.is(Items.BEETROOT_SOUP)) {
                    food[0] = i;
                }
            }

            if (food[0] >= 0) {
                e.mode(EscortEntity.EAT);
            }

            Colony.info(p, food[0] >= 0 ? "Приятного… ну, просто приятного" : "Присядьте, чтобы встать", ChatFormatting.GRAY);
        });
        e.then("сидит", 6000, null, () -> {
            if (food[0] >= 0 && e.total % 22 == 10) {
                e.sound(SoundEvents.GENERIC_EAT.value(), 0.6F, 1.0F);
            }

            if (food[0] >= 0 && e.total == 100) {
                ItemStack s = p.getInventory().getItem(food[0]);
                if (s.is(Items.MUSHROOM_STEW) || s.is(Items.BEETROOT_SOUP)) {
                    s.shrink(1);
                    p.getFoodData().eat(10, 0.8F);
                    p.heal(3.0F);
                    e.sound(SoundEvents.PLAYER_BURP, 0.6F, 1.0F);
                    e.mutter(someone(e), "eat.near");
                }

                food[0] = -1;
                e.mode(EscortEntity.REST);
                Colony.info(p, "Сыты. Присядьте, чтобы встать", ChatFormatting.GREEN);
            }

            return (e.crouch() || e.jump()) && e.total > 12;
        });
        e.run(() -> {
            // встать туда, где свободно: за скамью, сбоку или перед ней
            for (Direction d : new Direction[]{back, back.getClockWise(), back.getCounterClockWise(), face}) {
                BlockPos q = BlockPos.containing(Campus.at(e.server, u + 0.5, y + 0.1, t + 0.5)).relative(d);
                if (e.level.getBlockState(q).getCollisionShape(e.level, q).isEmpty() && e.level.getBlockState(q.above()).getCollisionShape(e.level, q.above()).isEmpty()) {
                    e.loose(Vec3.atBottomCenterOf(q), yaw);
                    return;
                }
            }

            e.letGo();
        });
        return e;
    }

    // ------------------------------------------------------------------ новенький

    static Event hello(ServerPlayer p) {
        Event e = new Event(p, "прописка");
        e.r.past |= Life.HELLO;
        OfficerEntity d = e.lend(Life.DED);
        OfficerEntity t = e.lend(Life.TOLIK);
        OfficerEntity g = e.lend(Life.GREY);
        e.run(() -> {
            e.goal = "Вас окружают соседи по бараку";
            t.wild = true;
            g.wild = true;
        });
        e.then("подходят", 260, null, () -> e.chase(d, 2.2, 1.15) & e.chase(t, 2.6, 1.15) & e.chase(g, 3.0, 1.1));
        e.come(() -> d, 2.4, 1.0, 20);
        e.ask(() -> d, 300, 0, () -> List.of(e.line("hello.ask")), () -> List.of(Event.opt("Сказать как есть: «" + e.r.charge + "»", "Дед врать не советует.", () -> {
            Life.rep(p, e.r, 8);
            e.say(() -> d, "hello.true", 44);
        }), Event.opt("«Ни за что. Подставили»", "Как и всех здесь.", () -> {
            Life.rep(p, e.r, -3);
            e.say(() -> d, "hello.lie", 44);
        }), Event.opt("«Не твоё дело, дед»", "Смело. Но не факт, что умно.", () -> {
            Life.rep(p, e.r, -6);
            e.say(() -> d, "hello.rude", 44);
        })));
        e.run(() -> {
            e.r.nick = nick(p, e.r);
            Habits.rumor(p, "new", null);
        });
        e.say(() -> t, "hello.nick", 44);
        e.run(() -> {
            laugh(e, 2);
            t.act(Act.CHEER);
            Colony.tell(p, "Ваша кличка — " + e.r.nick + ". Соседи следят за уважением: шутят, просят, наезжают. Сдавать своих — себе дороже.");
        }).pause(40);
        return e;
    }

    static String nick(ServerPlayer p, LawData.Record r) {
        String[] l = switch (r.charge) {
            case Crime.BANK -> new String[]{"Ипотека", "Банкир", "Кувалда", "Залог"};
            case Crime.BLAST -> new String[]{"Фейерверк", "Бабах", "Динамит", "Салют"};
            case Crime.ARSON -> new String[]{"Спичка", "Шашлык", "Уголёк"};
            case Crime.THEFT -> new String[]{"Сундук", "Липкий", "Карман"};
            case Crime.ASSAULT, Crime.COP -> new String[]{"Кулак", "Тайсон", "Горячий"};
            case Crime.ESCAPE -> new String[]{"Бумеранг", "Крот", "Заяц"};
            case Crime.MURDER -> new String[]{"Тихий", "Мрачный", "Туча"};
            case Crime.KIDNAP -> new String[]{"Лодочник", "Таксист", "Гондольер"};
            case Crime.LOOT -> new String[]{"Барахольщик", "Сирена", "Распродажа"};
            case Crime.WEAPON -> new String[]{"Мушкетёр", "Рыцарь", "Кинжал"};
            case Crime.PET -> new String[]{"Живодёр", "Мышь", "Собачник"};
            case Crime.LAVA -> new String[]{"Вулкан", "Сталевар", "Суп"};
            case Crime.STREET -> new String[]{"Салют", "Гром", "Эхо"};
            case Crime.TRESPASS, Crime.AGAIN -> new String[]{"Сквозняк", "Гость", "Тапок"};
            case Crime.UNPAID -> new String[]{"Квитанция", "Просрочка"};
            default -> new String[]{"Кирпич", "Блок", "Пиксель", "Кактус"};
        };
        return l[p.getRandom().nextInt(l.length)];
    }

    // ------------------------------------------------------------------ наряды и отказ

    static Event refuse(ServerPlayer p) {
        Event e = new Event(p, "отказ от работы");
        OfficerEntity k = e.lend(Life.KABAN);
        e.come(() -> k, 2.3, 1.45, 260);
        e.ask(() -> k, 240, 0, () -> List.of(e.line("refuse.come")), () -> List.of(
            Event.opt("«Уже иду»", "И правда пойти.", () -> e.say(() -> k, "refuse.go", 24)), Event.opt("«Голова болит»", "Может, и поверит.", () -> {
                e.say(() -> k, "refuse.sick", 34);
                if (p.getRandom().nextInt(100) < 45) {
                    e.r.marks |= Colony.EXCUSED;
                    e.run(() -> Colony.tell(p, "Повезло: сегодня в цех можно не ходить."));
                }
            }), Event.opt("«Не пойду»", "Взыскание. Третье — карцер.", () -> {
                e.r.marks |= Colony.EXCUSED;
                Life.rep(p, e.r, 5);
                e.say(() -> k, "refuse.no", 34);
                e.run(() -> Colony.bad(p, e.r, "отказ от работы"));
            }), Event.opt("«Сам шей!»", "Легенда на весь барак. И карцер.", () -> {
                e.r.marks |= Colony.EXCUSED;
                e.say(() -> k, "refuse.you", 34);
                e.run(() -> {
                    Life.rep(p, e.r, 14);
                    e.mutter(someone(e), "refuse.laugh");
                });
                Life.toCell(e, 3, false, false);
            })
        ));
        return e;
    }

    static Event broom(ServerPlayer p) {
        return broom(p, false);
    }

    /** Наряд вне очереди. off — сам попросил, чтобы сняли взыскание. */
    static Event broom(ServerPlayer p, boolean off) {
        Event e = new Event(p, "наряд");
        OfficerEntity k = e.lend(Life.KABAN);
        int[] left = {0};
        List<Vec3> spots = new ArrayList<>();
        e.come(() -> k, 2.4, 1.2, 240);
        e.ask(() -> k, 200, 0, () -> List.of(e.line(off ? "broom.off" : "broom.order")), () -> List.of(Event.opt("Взять метлу", off ? "Пять куч на плацу — и взыскание снимут." : "Пять куч на плацу. Срок −25 минут.", () -> {
            e.run(() -> {
                for (int i = 0; i < 5; i++) {
                    spots.add(Campus.at(e.server, 64.5 + p.getRandom().nextInt(13), 1, 22.5 + p.getRandom().nextInt(8)));
                }

                e.giveBack(k);
            });
            e.then("метёт", 1800, null, () -> {
                e.goal = "Подмести плац: осталось " + spots.size();
                if (e.total % 10 == 0) {
                    for (Vec3 v : spots) {
                        e.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, v.x, v.y + 0.1, v.z, 1, 0.2, 0.0, 0.2, 0.0);
                    }

                    if (!spots.isEmpty()) {
                        Guide.point(p, spots.get(0).x, spots.get(0).y, spots.get(0).z, "Мусор");
                    }
                }

                if (left[0] > 0) {
                    if (--left[0] % 8 == 0) {
                        e.sound(SoundEvents.BRUSH_GENERIC, 0.8F, 0.9F);
                    }

                    if (left[0] == 0) {
                        e.letGo();
                        spots.removeIf(v -> v.distanceTo(p.position()) < 2.2);
                    }
                } else {
                    for (Vec3 v : spots) {
                        if (v.distanceTo(p.position()) < 1.7) {
                            left[0] = 34;
                            e.pose(Scene.ground(e.level, p), p.getYRot(), EscortEntity.WORK);
                            break;
                        }
                    }
                }

                return spots.isEmpty();
            });
            e.run(() -> {
                e.letGo();
                e.goal = null;
                if (spots.isEmpty() && off) {
                    e.r.bads = Math.max(0, e.r.bads - 1);
                    Custody.dirty(p);
                    Colony.sound(p, SoundEvents.PLAYER_LEVELUP, 0.5F, 1.2F);
                    Colony.tell(p, "«" + e.line("broom.end") + "» Одно взыскание снято" + (e.r.bads > 0 ? ", осталось " + e.r.bads : "") + ".");
                } else if (spots.isEmpty()) {
                    Colony.less(p, e.r, 25);
                    Colony.tell(p, "«" + e.line("broom.end") + "» Срок −25 минут.");
                } else {
                    Colony.bad(p, e.r, "плац не подметён");
                }
            });
        }), Event.opt("«Я не дворник»", "Отжимания или взыскание.", () -> {
            Life.rep(p, e.r, 4);
            pushups(e, 10, () -> k);
            e.run(e::letGo);
        })));
        return e;
    }

    // ------------------------------------------------------------------ медчасть

    /** Темнота, койка в медчасти, фельдшер. Дальше — свободен. */
    static void hospital(Event e, String text) {
        OfficerEntity[] z = new OfficerEntity[1];
        e.run(() -> e.fade(text)).pause(40);
        e.run(() -> {
            z[0] = e.lend(Life.ZOYA);
            e.goal = "Медчасть";
            e.pose(Campus.at(e.server, 58.5, 1.56, 21.0), 180.0F, EscortEntity.LIE);
            e.p.removeAllEffects();
            if (z[0] != null) {
                Vec3 v = Campus.at(e.server, 57.2, 1, 20.8);
                z[0].snapTo(v.x, v.y, v.z, -90.0F, 0.0F);
                z[0].stay();
                z[0].act(Act.FRISK);
            }
        }).pause(8).run(e::show);
        e.pause(24);
        e.say(() -> z[0], "sick.zoya", 60);
        e.run(() -> {
            e.p.heal(e.p.getMaxHealth());
            e.sound(SoundEvents.BREWING_STAND_BREW, 0.8F, 1.2F);
        }).pause(30);
        e.run(() -> {
            Grab.act(z[0], Act.WRITE);
            e.loose(Campus.at(e.server, 56.5, 1, 20.5), 180.0F);
            e.goal = null;
            e.r.marks |= Colony.EXCUSED;
            Colony.tell(e.p, "Зоя выписала справку: сегодня в цех можно не ходить.");
        });
    }

    static Event sick(ServerPlayer p) {
        Event e = new Event(p, "живот");
        OfficerEntity z = e.lend(Life.ZOYA);
        e.run(() -> {
            p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 160, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 900, 0, false, false));
            Colony.tell(p, e.line("sick.start") + " Сходите в медчасть.");
            e.goal = "Вам плохо: дойдите до медчасти";
        });
        e.then("до медчасти", 1300, null, () -> {
            if (e.total % 20 == 0) {
                Colony.guide(p, 56.5, 20.5, "Медчасть");
            }

            return z.distanceTo(p) < 3.6F;
        });
        e.run(() -> {
            if (z.distanceTo(p) < 5.0F) {
                hospital(e, "Кушетка, зелёнка, потолок…");
            } else {
                e.goal = null;
                p.removeEffect(MobEffects.SLOWNESS);
                Colony.tell(p, "Отпустило само. Больше не ешьте то, что улыбается.");
            }
        });
        return e;
    }

    // ------------------------------------------------------------------ посылка, поручение, станок

    static Event parcel(ServerPlayer p) {
        Event e = new Event(p, "посылка");
        OfficerEntity k = e.lend(Life.KABAN);
        k.hold(Items.BARREL, null);
        k.act(Act.CARRY);
        e.come(() -> k, 2.3, 1.1, 320);
        e.ask(() -> k, 260, 1, () -> List.of(e.line("parcel.come")), () -> List.of(Event.opt("Угостить барак", "Своих кормят. И помнят.", () -> {
            e.run(() -> {
                e.giveBack(k);
                BankService.give(p, new ItemStack(Items.PUMPKIN_PIE));
                Life.rep(p, e.r, 12);
                for (int i = Life.DED; i <= Life.ARKADY; i++) {
                    OfficerEntity o = Colony.person(i, e.level);
                    if (o != null && !Life.taken(o) && o.distanceTo(p) < 40.0F && !o.isSleeping()) {
                        e.lend(i);
                        Vec3 v = p.position().add(Math.cos(i * 1.1) * 2.4, 0.0, Math.sin(i * 1.1) * 2.4);
                        o.hold(Items.PUMPKIN_PIE);
                        o.send(BlockPos.containing(v), 0.0F, 1.3, Act.CHEER);
                    }
                }
            }).pause(70);
            e.run(() -> e.mutter(someone(e), "parcel.share")).pause(60);
        }), Event.opt("Съесть самому", "Пирожки, печенье и косые взгляды.", () -> {
            BankService.give(p, new ItemStack(Items.PUMPKIN_PIE, 2));
            BankService.give(p, new ItemStack(Items.COOKIE, 6));
            Life.rep(p, e.r, -5);
            e.run(() -> {
                e.giveBack(k);
                e.mutter(someone(e), "parcel.keep");
            });
        }), Event.opt("Прощупать дно коробки", "Мама просто так картон двойным не делает.", () -> {
            BankService.give(p, new ItemStack(Items.COOKIE, 4));
            int x = p.getRandom().nextInt(100);
            if (x < 40) {
                e.r.bag |= Life.PHONE;
                Colony.tell(p, "Под картоном — телефон-малютка! Друг подберёт на машине, если окажетесь у дороги… Спрячьте до шмона.");
            } else if (x < 70) {
                e.r.bag |= Life.PEPPER;
                Colony.tell(p, "Пакет жгучего перца. Собаки его терпеть не могут.");
            } else {
                e.say(() -> k, "errand.caught", 40);
                e.run(() -> Colony.bad(p, e.r, "двойное дно в посылке"));
            }
        })));
        return e;
    }

    static Event errand(ServerPlayer p) {
        Event e = new Event(p, "поручение");
        int[] to = {Life.ARKADY};
        List<Integer> l = List.of(Life.ARKADY, Life.PROF, Life.DED);
        for (int i : l) {
            OfficerEntity o = Colony.person(i, p.level());
            OfficerEntity b = Colony.person(to[0], p.level());
            if (o != null && b != null && o.distanceTo(p) > b.distanceTo(p)) {
                to[0] = i;
            }
        }

        OfficerEntity t = e.lend(Life.TOLIK);
        OfficerEntity x = Colony.person(to[0], p.level());
        String name = x == null ? "Аркадий" : x.title();
        int[] state = {0};
        e.come(() -> t, 2.3, 1.15, 260);
        e.ask(() -> t, 240, 2, () -> List.of(e.line("errand.ask", "n", new String[]{"деду Михалычу", "Лёхе", "Профессору", "Толику", "Серому", "Аркадию"}[to[0] - Life.DED])), () -> List.of(Event.opt("Взять свёрток", "+6 ₭ и уважение. Кабану не попадаться.", () -> state[0] = 1), Event.opt("Взять и заглянуть внутрь", "Любопытство — тоже статья.", () -> {
            state[0] = 1;
            e.run(() -> Colony.tell(p, e.line("errand.look")));
        }), Event.opt("Отказаться", "Честный человек.", () -> {
            Life.rep(p, e.r, -2);
            e.say(() -> t, "errand.no", 26);
        })));
        e.run(() -> {
            if (state[0] == 0) {
                return;
            }

            e.say(() -> t, "errand.yes", 20);
            e.run(() -> {
                e.giveBack(t);
                e.goal = "Свёрток: " + name + ". Не попадитесь Кабану";
            });
            e.then("несёт", 1500, null, () -> {
                OfficerEntity k = Colony.person(Life.KABAN, e.level);
                if (e.total % 20 == 0 && x != null) {
                    Guide.point(p, x.getX(), x.getY(), x.getZ(), name);
                    if (k != null && !Life.taken(k) && k.distanceTo(p) < 6.0F && k.hasLineOfSight(p) && !p.isCrouching() && p.getRandom().nextInt(100) < 22) {
                        state[0] = 3;
                        e.lend(Life.KABAN);
                        return true;
                    }
                }

                if (x == null || !x.isAlive()) {
                    return true;
                }

                if (x.distanceTo(p) < 2.6F) {
                    state[0] = 2;
                    return true;
                }

                return false;
            });
            e.run(() -> {
                e.goal = null;
                if (state[0] == 2) {
                    e.lend(to[0]);
                    e.say(() -> x, "errand.done", 34);
                    e.run(() -> {
                        e.r.account += 6;
                        Life.rep(p, e.r, 8);
                        Colony.tell(p, "На счёт упало 6 ₭.");
                    });
                } else if (state[0] == 3) {
                    caught(e);
                } else {
                    Life.rep(p, e.r, -4);
                    Colony.tell(p, "Свёрток у вас забрали обратно: «Долго ходишь».");
                }
            });
        });
        return e;
    }

    private static void caught(Event e) {
        OfficerEntity k = Colony.person(Life.KABAN, e.level);
        e.come(() -> k, 2.2, 1.3, 100);
        e.ask(() -> k, 200, 0, () -> List.of(e.line("errand.caught")), () -> List.of(Event.opt("Отдать свёрток", "Взыскание. Кто передал — не спросит.", () -> e.run(() -> Colony.bad(e.p, e.r, "передача свёртков"))), Event.opt("«Это носки. Стираные»", "Проверит. Или побрезгует.", () -> {
            if (e.p.getRandom().nextInt(100) < 55) {
                Life.rep(e.p, e.r, 6);
                e.say(() -> k, "roll.joke.ok", 30);
            } else {
                e.say(() -> k, "search.hands", 30);
                e.run(() -> Colony.bad(e.p, e.r, "передача свёртков"));
            }
        }), Event.opt("«Толик велел!»", "Толик этого не забудет.", () -> {
            e.r.snitch++;
            Life.rep(e.p, e.r, -14);
            e.say(() -> k, "oper.yes", 30);
        })));
    }

    static Event machine(ServerPlayer p) {
        Event e = new Event(p, "станок");
        OfficerEntity m = e.lend(Life.PETROVICH);
        int[] n = {0};
        int u = 85 + p.getRandom().nextInt(5) * 2;
        boolean south = p.getRandom().nextBoolean();
        int t = south ? 28 : 20;
        BlockPos at = BlockPos.containing(Campus.at(e.server, u + 0.5, 1.2, t + 0.5));
        e.run(() -> {
            e.go(m, u, south ? 26 : 22, south ? Direction.SOUTH : Direction.NORTH, 1.2, Act.CROSSED);
            e.speak(m, new String[]{"Заела, проклятая! Пни её, у тебя рука свежая!", "Машинка дымит! Кто-нибудь, стукните её по-доброму!", "Опять нитку зажевала. Подсоби, а?"}[p.getRandom().nextInt(3)]);
            e.goal = "Почините машинку: нажмите на неё 6 раз";
            e.onTap = q -> {
                if (!q.equals(at)) {
                    return false;
                }

                n[0]++;
                p.swing(InteractionHand.MAIN_HAND, true);
                e.sound(SoundEvents.ANVIL_HIT, 0.4F, 1.4F + n[0] * 0.08F);
                e.level.sendParticles(ParticleTypes.CRIT, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5, 6, 0.3, 0.2, 0.3, 0.1);
                return true;
            };
        });
        e.then("чинит", 900, null, () -> {
            if (e.total % 6 == 0) {
                e.level.sendParticles(ParticleTypes.SMOKE, at.getX() + 0.5, at.getY() + 1.1, at.getZ() + 0.5, 3, 0.2, 0.1, 0.2, 0.01);
            }

            if (e.total % 20 == 0) {
                Guide.point(p, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, "Сломанная машинка");
            }

            return n[0] >= 6;
        });
        e.run(() -> {
            e.goal = null;
            if (n[0] >= 6) {
                Colony.less(p, e.r, 25);
                e.r.account += 3;
                e.speak(m, new String[]{"Застучала! Золотые руки. Минус двадцать пять минут и трёшка на счёт.", "Поёт, родная! Заслужил: −25 минут и 3 ₭.", "Ну ты мастер. Выйдешь — приходи в цех вольным."}[p.getRandom().nextInt(3)]);
            } else {
                e.speak(m, "Эх, сам справился. Почти. Пальцы целы — и ладно.");
            }
        }).pause(30);
        return e;
    }

    // ------------------------------------------------------------------ комната свиданий и опер

    /** Перейти в комнату свиданий и сесть за стол: с той стороны — кто-то. */
    private static void room(Event e, int skin, String name, OfficerEntity[] o) {
        e.run(() -> e.fade("Коридор, решётка, ещё решётка…")).pause(30);
        e.run(() -> {
            o[0] = e.actor(OfficerEntity.PUBLIC, skin, name, Campus.at(e.server, 87.38, 1.0, 15.5), 90.0F);
            Grab.act(o[0], Act.SIT);
            e.pose(Campus.at(e.server, 85.62, 1.0, 15.5), -90.0F, EscortEntity.REST);
        }).pause(10).run(e::show);
        e.pause(20);
    }

    private static void roomEnd(Event e, Vec3 back) {
        e.run(() -> e.fade("Обратно, через все решётки…")).pause(26);
        e.run(() -> {
            e.loose(back);
            e.goal = null;
        }).pause(8).run(e::show);
    }

    static Event visit(ServerPlayer p) {
        Event e = new Event(p, "свидание");
        e.firm = true;
        OfficerEntity b = e.lend(Life.BOYKO);
        OfficerEntity[] o = new OfficerEntity[1];
        Vec3 back = p.position();
        int who = p.getRandom().nextInt(3);
        String key = new String[]{"visit.mom", "visit.friend", "visit.lawyer"}[who];
        e.come(() -> b, 2.6, 1.3, 260);
        e.say(() -> b, "visit.come", 40);
        room(e, new int[]{15, 14, 6}[who], new String[]{"Мама", "Друг", "Адвокат"}[who], o);
        e.run(() -> e.goal = "Свидание: пять минут");
        e.say(() -> o[0], key, 76);
        e.say(() -> o[0], key, 76);
        e.ask(() -> o[0], 260, 0, () -> List.of(who == 2 ? "Чем помочь? Спрашивайте, время платное." : "Может, тебе чего передать?"), () -> List.of(Event.opt("«Всё хорошо, я держусь»", "Станет легче обоим.", () -> {
            Colony.less(p, e.r, 20);
            p.heal(p.getMaxHealth());
            e.run(() -> Colony.tell(p, "На душе полегчало. Срок −20 минут: контролёр прослезился и записал «примерное поведение»."));
        }), Event.opt(who == 2 ? "«Готовьте бумаги на УДО»" : "«Привези пирогов»", who == 2 ? "Поощрение в дело." : "И носки.", () -> {
            if (who == 2) {
                e.run(() -> Colony.good(p, e.r, "ходатайство адвоката"));
            } else {
                BankService.give(p, new ItemStack(Items.PUMPKIN_PIE, 3));
                e.run(() -> Colony.tell(p, "Пироги приняли, проверили вилкой. Три штуки ваши."));
            }
        }), Event.opt("Шёпотом: «Передай напильник»", "Бойко стоит в двух шагах…", () -> {
            if (p.getRandom().nextInt(100) < 55) {
                e.r.spoon = true;
                e.run(() -> Colony.tell(p, "В рукаве — заточенная ложка. Стена за вашей койкой старая… Копать — после отбоя."));
            } else {
                e.say(() -> b, "errand.caught", 40);
                e.run(() -> {
                    e.speak(o[0], "Это… для бутербродов!");
                    Colony.bad(p, e.r, "просил передать запрещённое");
                });
            }
        })));
        e.say(() -> b, "visit.end", 34);
        roomEnd(e, back);
        return e;
    }

    static Event oper(ServerPlayer p) {
        Event e = new Event(p, "опер");
        e.firm = true;
        e.r.past |= Life.OPER;
        OfficerEntity k = e.lend(Life.KABAN);
        OfficerEntity[] o = new OfficerEntity[1];
        Vec3 back = p.position();
        e.come(() -> k, 2.4, 1.2, 260);
        e.run(() -> e.speak(k, new String[]{"Пошли. К оперу. Тихо, чтоб свои не видели.", "На беседу. Лисицын ждёт. Причешись.", "Собирайся: оперчасть. И не спрашивай зачем."}[p.getRandom().nextInt(3)])).pause(40);
        room(e, 7, "Опер Лисицын", o);
        e.ask(() -> o[0], 340, 1, () -> List.of(e.line("oper.offer")), () -> List.of(Event.opt("Согласиться доносить", "−2 часа срока. Если узнают свои — ночью придут.", () -> {
            e.r.snitch++;
            Colony.less(p, e.r, 120);
            e.say(() -> o[0], "oper.yes", 50);
        }), Event.opt("«Своих не сдаю»", "Барак узнает и это.", () -> {
            e.say(() -> o[0], "oper.no", 50);
            e.run(() -> Life.rep(p, e.r, 10));
        }), Event.opt("«Дельфины роют ход под плацем»", "Оперативная информация высшей пробы.", () -> {
            e.say(() -> o[0], "oper.lie", 54);
            e.run(() -> {
                Life.rep(p, e.r, 14);
                if (p.getRandom().nextBoolean()) {
                    Colony.bad(p, e.r, "издевательство над оперчастью");
                }
            });
        })));
        roomEnd(e, back);
        return e;
    }

    static Event report(ServerPlayer p) {
        Event e = new Event(p, "донос");
        e.firm = true;
        OfficerEntity k = e.lend(Life.KABAN);
        OfficerEntity[] o = new OfficerEntity[1];
        Vec3 back = p.position();
        e.come(() -> k, 2.4, 1.2, 260);
        room(e, 7, "Опер Лисицын", o);
        e.ask(() -> o[0], 340, 2, () -> List.of(e.line("oper.report")), () -> List.of(Event.opt("«У Толика склад под матрасом»", "−1 час. Толик догадается.", () -> {
            Colony.less(p, e.r, 60);
            e.r.snitch++;
            Life.rep(p, e.r, -10);
            e.say(() -> o[0], "oper.yes", 44);
        }), Event.opt("«Дед Михалыч знает, где стена трухлявая»", "−2 часа. Ваш подкоп тоже замуруют.", () -> {
            Colony.less(p, e.r, 120);
            e.r.snitch += 2;
            e.r.dug = 0;
            e.r.spoon = false;
            Life.rep(p, e.r, -22);
            e.say(() -> o[0], "oper.yes", 44);
        }), Event.opt("«Всё тихо, все спят»", "Ничего не сказать.", () -> e.say(() -> o[0], "oper.no", 44)), Event.opt("«Больше не приду»", "Хватит. Свои оценят, опер — нет.", () -> {
            e.r.snitch = 0;
            Life.rep(p, e.r, 8);
            e.say(() -> o[0], "oper.no", 44);
            e.run(() -> Colony.bad(p, e.r, "отказ сотрудничать"));
        })));
        roomEnd(e, back);
        return e;
    }

    // ------------------------------------------------------------------ комиссия

    static Event boss(ServerPlayer p) {
        Event e = new Event(p, "комиссия");
        e.firm = true;
        e.r.past |= Life.BOSS;
        OfficerEntity w = e.lend(Life.WARDEN);
        OfficerEntity k = e.lend(Life.KABAN);
        OfficerEntity[] g = new OfficerEntity[1];
        e.run(() -> {
            e.speak(k, e.line("boss.before"));
            e.goal = "Комиссия! На плац, в строй";
            int[] xs = {64, 66, 72, 74, 76, 68};
            for (int i = Life.DED; i <= Life.ARKADY; i++) {
                OfficerEntity o = e.lend(i);
                if (o != null) {
                    e.go(o, xs[i - Life.DED], 26, Direction.NORTH, 1.3, Act.ATTENTION);
                }
            }

            e.go(k, 63, 25, Direction.EAST, 1.3, Act.SALUTE);
            e.go(w, 68, 22, Direction.SOUTH, 1.3, Act.SALUTE);
        });
        e.then("в строй", 700, null, () -> {
            if (e.total % 20 == 0) {
                Colony.guide(p, 70.5, 26.5, "Место в строю");
            }

            double[] q = Colony.local(p);
            return Math.hypot(q[0] - 70.5, q[2] - 26.5) < 2.6;
        });
        Life.lineUp(e, Campus.at(e.server, 70.5, 1, 26.5), 180.0F);
        e.run(() -> {
            g[0] = e.actor(OfficerEntity.PUBLIC, 24, "Генерал Громов", Campus.at(e.server, 67.5, 1, 20.0), 0.0F);
            OfficerEntity a = e.actor(OfficerEntity.PUBLIC, 8, "Адъютант", Campus.at(e.server, 66.5, 1, 19.6), 0.0F);
            Grab.act(a, Act.WRITE);
            e.also(() -> Grab.near(a, Campus.at(e.server, 69.2, 1, 23.2), 0.09, p.position()));
        });
        e.stroll(() -> g[0], List.of(Campus.at(e.server, 65.5, 1, 24.6), Campus.at(e.server, 70.5, 1, 24.4)), 0.1);
        e.run(() -> {
            g[0].look(0.0F, 0.0F);
            g[0].act(Act.BACK);
        });
        e.say(() -> g[0], "boss.come", 60);
        e.ask(() -> g[0], 320, 0, () -> List.of(e.line("boss.ask")), () -> List.of(Event.opt("«Всем доволен, спасибо!»", "Поощрение от начальника. Свои хмыкнут.", () -> {
            e.say(() -> g[0], "boss.praise", 56);
            e.run(() -> {
                Colony.good(p, e.r, "образцовый ответ комиссии");
                Life.rep(p, e.r, -5);
            });
        }), Event.opt("Рассказать про кашу и крышу", "Правда. Начальник запомнит, барак — тоже.", () -> {
            e.say(() -> g[0], "boss.truth", 60);
            e.run(() -> {
                Life.rep(p, e.r, 18);
                Colony.less(p, e.r, 60);
                laugh(e, 2);
                Colony.tell(p, "Масло в кашу вернули. Срок −1 час — «за гражданскую позицию».");
            });
        }), Event.opt("«Пять звёзд, только выйти нельзя»", "Генералы тоже люди. Некоторые.", () -> {
            if (p.getRandom().nextInt(100) < 65) {
                e.say(() -> g[0], "boss.joke", 56);
                e.run(() -> {
                    Life.rep(p, e.r, 10);
                    Colony.good(p, e.r, "поднял настроение министерству");
                });
            } else {
                rude(e, g, k);
            }
        }), Event.opt("«Погоны не жмут?»", "Вас слышал весь плац.", () -> {
            Life.rep(p, e.r, 20);
            rude(e, g, k);
        })));
        return e;
    }

    private static void rude(Event e, OfficerEntity[] g, OfficerEntity k) {
        e.say(() -> g[0], "boss.rude", 40);
        Life.toCell(e, 3, false, false);
    }

    // ------------------------------------------------------------------ досуг

    static Event ball(ServerPlayer p) {
        Event e = new Event(p, "пенальти");
        OfficerEntity k = e.lend(Life.LYOHA);
        int[] shot = {0};
        int[] goals = {0};
        Snowball[] ball = new Snowball[1];
        boolean[] was = {true};
        e.come(() -> k, 3.0, 1.2, 200);
        e.ask(() -> k, 200, 1, () -> List.of(e.line("ball.start")), () -> List.of(Event.opt("Сыграть", "Пять ударов. Три гола — победа: 5 ₭ и уважение.", () -> shot[0] = 1), Event.opt("В другой раз", "Колено.", () -> {
        })));
        e.run(() -> {
            if (shot[0] == 0) {
                return;
            }

            shot[0] = 0;
            e.go(k, 70, 59, Direction.NORTH, 1.4, Act.SQUAT);
            e.goal = "Пенальти: смотрите в угол ворот и бейте";
            e.then("ворота", 200, null, () -> k.there());
            e.run(() -> {
                k.puppet();
                e.loose(Campus.at(e.server, 70.5, 1, 55.3), 0.0F);
            });
            e.then("пенальти", 1600, null, () -> {
                Vec3 mid = Campus.at(e.server, 70.5, 1, 59.3);
                double t = e.total * (0.055 + goals[0] * 0.012);
                k.stand(mid.add(Math.sin(t) * 2.1, 0.0, 0.0), 180.0F);
                k.act(ball[0] != null ? Act.CHEER : Act.SQUAT);
                if (ball[0] != null) {
                    Snowball b = ball[0];
                    double z = b.getZ() - LawData.get(e.server).cz;
                    double x = b.getX() - LawData.get(e.server).cx;
                    double y = b.getY() - LawData.get(e.server).cy;
                    boolean met = Math.hypot(b.getX() - k.getX(), b.getZ() - k.getZ()) < 0.95 && y < 3.3;
                    if (met || z >= 59.9 || !b.isAlive() || b.tickCount > 40) {
                        boolean in = !met && z >= 59.0 && x > 67.6 && x < 73.4 && y < 3.6;
                        b.discard();
                        ball[0] = null;
                        shot[0]++;
                        goals[0] += in ? 1 : 0;
                        k.bubble(e.line(in ? "ball.goal" : "ball.save"));
                        e.sound(in ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_NO, 0.7F, in ? 1.5F : 1.0F);
                        e.goal = "Пенальти: удар " + Math.min(5, shot[0] + 1) + " из 5 · голов " + goals[0];
                    }

                    return false;
                }

                boolean hit = p.swinging && p.swingTime <= 1;
                if (hit && !was[0] && shot[0] < 5) {
                    Snowball b = new Snowball(e.level, p, new ItemStack(Items.SLIME_BALL));
                    b.setPos(p.getX(), p.getY() + 0.5, p.getZ());
                    b.shootFromRotation(p, p.getXRot(), p.getYRot(), 0.0F, 0.85F, 2.0F);
                    e.level.addFreshEntity(b);
                    ball[0] = b;
                    e.sound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.7F, 1.4F);
                }

                was[0] = hit;
                return shot[0] >= 5;
            });
            e.run(() -> {
                if (ball[0] != null) {
                    ball[0].discard();
                }

                e.goal = null;
                boolean win = goals[0] >= 3;
                k.free();
                k.act(Act.STAND);
                if (win) {
                    e.r.account += 5;
                    Life.rep(p, e.r, 7);
                }

                e.speak(k, e.line(win ? "ball.win" : "ball.lose"));
            }).pause(30);
        });
        return e;
    }

    static Event movie(ServerPlayer p) {
        Event e = new Event(p, "кино");
        String[] name = {""};
        int[] n = {0};
        e.run(() -> {
            name[0] = e.line("movie.title");
            Colony.tell(p, e.line("movie.start") + " Сегодня: " + name[0] + ". В столовой.");
            e.goal = "Кино в столовой (сядьте на скамью)";
            int[] seats = {64, 66, 68, 65, 67, 68};
            for (int i = Life.DED; i <= Life.ARKADY; i++) {
                OfficerEntity o = e.lend(i);
                if (o != null) {
                    int k = i - Life.DED;
                    int u = seats[k];
                    boolean north = k < 3;
                    o.settle(BlockPos.containing(Campus.at(e.server, u + 0.5, 1.1, north ? 36.5 : 40.5)), Campus.at(e.server, u + 0.5, 1.0, north ? 37.62 : 39.38), 90.0F, Act.SIT, 1.2);
                }
            }
        });
        e.then("собираются", 900, null, () -> {
            if (e.total % 20 == 0) {
                Colony.guide(p, 69.5, 40.5, "Кино");
            }

            return Colony.box(Colony.local(p), 62, 35, 74, 42);
        });
        e.run(() -> {
            if (!Colony.box(Colony.local(p), 60, 34, 78, 45)) {
                e.goal = null;
                Colony.tell(p, "Кино посмотрели без вас. Говорят, хорошее.");
                return;
            }

            e.goal = "Кино: " + name[0];
            e.onTap = q -> {
                // сесть на любую свободную скамью, не прерывая фильма
                LawData d = LawData.get(e.server);
                int t = q.getZ() - d.cz;
                if (e.level.getBlockState(q).getBlock() instanceof net.minecraft.world.level.block.StairBlock && e.esc == null) {
                    e.pose(Campus.at(e.server, q.getX() - d.cx + 0.5, 1.0, t + 0.5), 90.0F, EscortEntity.REST);
                    return true;
                }

                return false;
            };
            e.then("кино", 1100, null, () -> {
                Vec3 lens = Campus.at(e.server, 70.0, 3.2, 38.5);
                if (e.total % 3 == 0) {
                    // луч проектора и мерцание на стене
                    double k = p.getRandom().nextDouble();
                    Vec3 v = lens.add((63.2 - 70.0) * k, 0.0, (p.getRandom().nextDouble() - 0.5) * 3.0 * k);
                    e.level.sendParticles(ParticleTypes.END_ROD, v.x, v.y, v.z, 1, 0.0, 0.0, 0.0, 0.0);
                    Vec3 w = Campus.at(e.server, 63.15, 2.0 + p.getRandom().nextDouble() * 2.0, 37.0 + p.getRandom().nextDouble() * 3.0);
                    e.level.sendParticles(p.getRandom().nextBoolean() ? ParticleTypes.ENCHANTED_HIT : ParticleTypes.CRIT, w.x, w.y, w.z, 2, 0.1, 0.3, 0.3, 0.0);
                }

                if (e.total % 95 == 0) {
                    e.mutter(someone(e), "movie.crowd");
                    n[0]++;
                }

                if (e.total % 130 == 0) {
                    e.sound(new net.minecraft.sounds.SoundEvent[]{SoundEvents.HORSE_GALLOP, SoundEvents.FIREWORK_ROCKET_BLAST, SoundEvents.VILLAGER_CELEBRATE, SoundEvents.LIGHTNING_BOLT_THUNDER}[p.getRandom().nextInt(4)], 0.3F, 1.2F);
                }

                if (e.esc != null && e.crouch()) {
                    e.letGo();
                }

                return n[0] >= 9 || !Colony.box(Colony.local(p), 60, 34, 78, 45);
            });
            e.run(() -> {
                e.goal = null;
                e.letGo();
                if (n[0] >= 6) {
                    Colony.tell(p, e.line("movie.end") + " Срок −30 минут: время пролетело.");
                    Colony.less(p, e.r, 30);
                    Life.rep(p, e.r, 3);
                }
            });
        });
        return e;
    }

    static Event story(ServerPlayer p) {
        Event e = new Event(p, "байка");
        OfficerEntity d = e.lend(Life.DED);
        String[] parts = e.line("story").split("\\|");
        e.come(() -> d, 2.6, 1.0, 200);
        e.run(() -> {
            e.goal = "Дед Михалыч рассказывает";
            d.act(Act.TALK);
            int n = 0;
            for (int i = Life.LYOHA; i <= Life.ARKADY; i++) {
                OfficerEntity o = Colony.person(i, e.level);
                if (o != null && !Life.taken(o) && o.distanceTo(d) < 22.0F && !o.isSleeping() && n < 3) {
                    e.lend(i);
                    double a = 0.9 + n++ * 1.2;
                    o.send(BlockPos.containing(d.position().add(Math.cos(a) * 2.6, 0.0, Math.sin(a) * 2.6)), 0.0F, 1.1, Act.SQUAT);
                }
            }
        });
        for (String s : parts) {
            e.run(() -> e.speak(d, s.strip())).pause(46 + s.length());
        }

        e.run(() -> {
            laugh(e, 2);
            e.goal = null;
            if (d.distanceTo(p) < 7.0F) {
                Life.rep(p, e.r, 2);
                Colony.less(p, e.r, 10);
            }
        }).pause(30);
        return e;
    }

    static Event snore(ServerPlayer p) {
        Event e = new Event(p, "храп");
        OfficerEntity g = Colony.person(Life.GREY, p.level());
        OfficerEntity l = Colony.person(Life.LYOHA, p.level());
        OfficerEntity d = e.lend(Life.TOLIK);
        int[] way = {0};
        e.every = () -> {
            if (way[0] < 9 && e.total % 40 < 2) {
                l.bubble(e.total % 80 < 40 ? "Хррр-р-р…" : "…пфф-ф-ф", 34);
                e.level.playSound(null, l.blockPosition(), SoundEvents.PANDA_SNEEZE, net.minecraft.sounds.SoundSource.NEUTRAL, 0.5F, 0.4F);
            }
        };
        if (d == null) {
            return null;
        }

        e.come(() -> d, 2.3, 1.0, 120);
        e.ask(() -> d, 200, 2, () -> List.of("Лёха опять пилит. Стены трясутся. Делай что-нибудь, а?"), () -> List.of(Event.opt("Кинуть тапок", "Главное — попасть в того Лёху.", () -> {
            e.run(() -> {
                p.swing(InteractionHand.MAIN_HAND, true);
                e.sound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F, 1.4F);
            }).pause(16);
            if (p.getRandom().nextInt(100) < 60) {
                e.run(() -> {
                    way[0] = 9;
                    l.bubble("А?! Что?! Подъём?!");
                    laugh(e, 2);
                    Life.rep(p, e.r, 4);
                }).pause(40);
            } else {
                e.run(() -> {
                    way[0] = 9;
                    OfficerEntity x = e.lend(Life.GREY);
                    e.speak(x, "Это КТО кинул?!");
                }).pause(26);
                e.come(() -> g, 2.3, 1.3, 140);
                LifeFight.start(e, Life.GREY);
            }
        }), Event.opt("Посвистеть", "Старый проверенный способ.", () -> e.run(() -> {
            e.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 0.8F, 1.6F);
            way[0] = 9;
            l.bubble("Мм… ещё пять минут, мам…");
        }).pause(40)), Event.opt("Терпеть", "Затычки из каши.", () -> e.run(() -> way[0] = 9))));
        return e;
    }

    // ------------------------------------------------------------------ карцер

    /** Кормушка в двери: хлеб, шёпот и сделка с совестью. */
    static Event sorry(ServerPlayer p) {
        Event e = new Event(p, "кормушка");
        OfficerEntity k = e.lend(Life.KABAN);
        if (k == null) {
            return e;
        }

        e.run(() -> e.sound(SoundEvents.IRON_TRAPDOOR_OPEN, 0.8F, 1.0F));
        e.then("идёт", 220, () -> e.go(k, 87, 36, Direction.EAST, 1.4, Act.BACK), k::there);
        e.ask(() -> k, 240, 1, () -> List.of(e.line("shizo.guard")), () -> List.of(new Event.Option("Покаяться", e.r.goods > 0 ? "Отдать одно поощрение — и карцер вдвое короче." : "Нужно хотя бы одно поощрение.", e.r.goods > 0, () -> {
            e.r.goods--;
            e.r.shizo = Math.max(1L, e.r.shizo / 2L);
            Custody.dirty(p);
            e.say(() -> k, "push.end", 30);
        }), Event.opt("Отжаться на спор", "Двадцать раз — минус полчаса карцера.", () -> {
            pushups(e, 20, () -> k);
            e.run(() -> {
                e.r.shizo = Math.max(1L, e.r.shizo - Crime.HOUR / 2L);
                Custody.dirty(p);
                e.letGo();
            });
        }), Event.opt("«Хлеб свежий?»", "Нет.", () -> {
            BankService.give(p, new ItemStack(Items.BREAD));
            e.say(() -> k, "shizo.guard", 30);
        })));
        return e;
    }

    static void title(ServerPlayer p, String big, ChatFormatting c, String small) {
        Scene.title(p, Component.literal(big).withStyle(c, ChatFormatting.BOLD), Component.literal(small).withStyle(ChatFormatting.YELLOW), 50);
    }
}

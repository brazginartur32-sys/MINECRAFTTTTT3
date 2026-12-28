package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Мелочи, из которых и состоит задержание: разговор с нарядом, фото в дело, вода, звонок, запись на столе и вопрос на память. */
final class Booking {
    /** Вопрос на память: между вторым и третьим. */
    static final int CHECK = 9;
    private static final int WATER = 1;
    private static final int CALL = 2;
    private static final int TAPE = 4;
    private static final int DEAL = 8;
    private static final String[] COAT = {"синяя куртка", "красная шапка", "жёлтый шарф", "зелёный рюкзак"};

    private Booking() {
    }

    // ------------------------------------------------------------------ у машины

    /** Наручники уже на руках, а машина ещё не тронулась: самое время для разговоров. */
    static void chat(Event s, OfficerEntity[] o, PoliceEntity a, PoliceEntity b, int danger, boolean calmly) {
        if (a == b || !b.isAlive()) {
            return;
        }

        LawData.Record r = s.r;
        s.run(() -> o[0] = Abroad.twin(s, b)).pause(6);
        int price = 120 + danger * 90;
        s.ask(
            () -> o[0], 170, 3, () -> List.of(s.line("cop.last"), "Едем. Есть что сказать?"),
            () -> {
                List<Event.Option> l = new ArrayList<>();
                l.add(Event.opt("За что?!", "Узнать, что грозит", () -> {
                    s.run(() -> {
                        o[0].gesture(Act.READ, 60, Items.PAPER);
                        s.speak(o[0], Crime.article(r.charge) + ". " + Code.range(r.charge));
                    }).pause(56);
                }));
                l.add(Event.opt("Наручники жмут", "Вежливым ослабляют", () -> loose(s, o, calmly)));
                l.add(new Event.Option("Может, договоримся? " + Wallet.text(s.p, price), danger >= 3 ? "Такому наряду — плохая идея" : "Ст. 368: или отпустят, или впишут", Wallet.able(s.p) >= price, () -> bribe(s, o, danger, calmly, price)));
                l.add(Event.opt("Промолчать", "", () -> {
                }));
                return l;
            }
        );
    }

    private static void loose(Event s, OfficerEntity[] o, boolean calmly) {
        s.run(() -> {
            Grab.act(o[0], Act.FRISK);
            s.sound(SoundEvents.CHAIN_PLACE, 0.8F, 1.7F);
            s.speak(o[0], s.line(calmly ? "cop.loose" : "cop.loose.no"));
        }).pause(40);
        s.run(() -> Grab.act(o[0], Act.STAND));
    }

    private static void bribe(Event s, OfficerEntity[] o, int danger, boolean calmly, int price) {
        int odds = new int[]{60, 40, 12, 0}[Math.min(3, danger)] + (calmly ? 8 : -15) - s.r.convictions * 8;
        if (s.r.charge.equals(Crime.ESCAPE) || Wallet.pay(s.p, price, "потерянный кошелёк") != null || s.p.getRandom().nextInt(100) >= odds) {
            s.run(() -> {
                s.r.bribe = true;
                Custody.dirty(s.p);
                o[0].gesture(Act.WRITE, 70, Items.WRITABLE_BOOK);
                s.speak(o[0], s.line("cop.bribe.no"));
                Grab.note(s, "Попытка дать взятку, ст. 368 «Конверт не передавать». Деньги — вещдок, к приговору — прибавка");
            }).pause(60);
            return;
        }

        s.run(() -> s.speak(o[0], s.line("cop.bribe.yes"))).pause(46);
        s.split(() -> {
            s.skip();
            Grab.off(s, () -> s.rear == null ? o[0] : s.rear, null, s.p.getYRot());
            s.run(() -> {
                BlockPos at = s.p.blockPosition();
                com.mavmavcat.domkredit.entity.PatrolCarEntity car = s.car;
                s.car = null;
                if (car != null) {
                    car.ttl = 200;
                }

                s.end();
                LawService.free(s.p, "Вас отпустили: «обознались». Машина уехала, протокола нет.", "отпущен на месте: «обознались»", at);
            });
        });
    }

    // ------------------------------------------------------------------ фото

    /** Рост, анфас, профиль, пальчики. Какое лицо сделаешь, такое и останется в деле. */
    static void photo(Scene s, Supplier<com.mavmavcat.domkredit.entity.ModNpc> duty, float front) {
        if (!(s instanceof Event e)) {
            return;
        }

        LawData.Record r = e.r;
        s.split(() -> {
            if (!(duty.get() instanceof OfficerEntity d)) {
                return;
            }

            e.ask(
                () -> d, 160, 1, () -> List.of(e.line("photo.order"), "Замрите. Какое лицо делаем?"),
                () -> List.of(
                    Event.opt("Улыбнуться", "Мама бы оценила", () -> r.mug = 1), Event.opt("Серьёзное лицо", "Как на паспорт", () -> r.mug = 2),
                    Event.opt("Скорчить рожу", "Один раз живём", () -> r.mug = 3)
                )
            );
            e.run(() -> snap(e, d, "АНФАС", front)).pause(22);
            e.run(() -> snap(e, d, "ПРОФИЛЬ", front + 90.0F)).pause(22);
            e.run(() -> {
                e.esc.face(front);
                e.speak(d, e.line(r.mug == 1 ? "photo.smile" : r.mug == 3 ? "photo.face" : "photo.plain"));
            }).pause(38);
            e.run(() -> {
                Grab.act(d, Act.FRISK);
                e.sound(SoundEvents.INK_SAC_USE, 1.0F, 0.9F);
                e.speak(d, e.line("photo.ink"));
            }).pause(34);
            e.run(() -> {
                Grab.act(d, Act.STAND);
                Custody.dirty(e.p);
            });
        });
    }

    private static void snap(Event s, OfficerEntity d, String text, float yaw) {
        s.esc.face(yaw);
        d.gesture(Act.FILM, 18, com.mavmavcat.domkredit.ModItems.PHONE);
        Vec3 at = d.getEyePosition();
        s.level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 14, 0.15, 0.1, 0.15, 0.12);
        s.sound(SoundEvents.SPYGLASS_USE, 1.0F, 1.6F);
        s.sound(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 1.9F);
        Scene.title(s.p, Component.literal("📸 " + text).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD), Component.literal("Рост " + (r(s) ? "1,80" : "1,79 и подпрыгнул")).withStyle(ChatFormatting.GRAY), 16);
    }

    private static boolean r(Event s) {
        return s.r.mug != 3;
    }

    // ------------------------------------------------------------------ допрос

    /** Начало: лампу в лицо, папку на стол, фото из дела — если уже бывал. */
    static void enter(Scene s, Custody.Talk t) {
        LawData.Record r = Custody.rec(s.p);
        s.sound(SoundEvents.LEVER_CLICK, 0.8F, 1.4F);
        if (t.by != null) {
            t.by.gesture(Act.READ, 40, Items.PAPER);
        }

        String mug = r.mug == 1 ? "На фото вы улыбаетесь. Посмотрим, надолго ли." : r.mug == 3 ? "Фото с языком я повесил над чайником. Весь отдел смеётся." : "";
        if (!mug.isEmpty()) {
            s.speak(t.by, mug);
        } else if (r.convictions > 0) {
            s.speak(t.by, "О, знакомая фамилия. Приговоров уже: " + r.convictions + ". Чай без сахара, как в прошлый раз?");
        }
    }

    static void move(Custody.Talk t, int act, int ticks) {
        t.act = act;
        t.until = ticks;
    }

    /** Пока игрок думает, следователь не статуя: пишет, нависает над столом, бьёт по нему ладонью. */
    static void mind(Scene s, Custody.Talk t) {
        if (t.by == null || t.by.gesturing()) {
            return;
        }

        if (t.until > 0) {
            if (t.act >= 0) {
                t.by.act(t.act);
                if (t.act == Act.SLAM) {
                    s.sound(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.7F, 1.4F);
                    s.jolt(1.2);
                }

                t.act = -1;
            }

            if (--t.until == 0) {
                t.by.act(Act.STAND);
            }

            return;
        }

        if (s.total % 90 == 0) {
            int k = s.p.getRandom().nextInt(4);
            move(t, k == 0 ? Act.WRITE : k == 1 || t.mood < 35 ? Act.LEAN : k == 2 ? Act.CROSSED : Act.TALK, 50);
        }
    }

    static String detail(Custody.Talk t) {
        return "На камере: " + t.hour + " часа ночи, " + COAT[t.coat] + ". Запомнили? И я запомнил.";
    }

    static void check(Menu m, Custody.Talk t) {
        m.line("Повторим для протокола. Во сколько это было и в чём был человек на записи?");
        for (int i = 0; i < 3; i++) {
            int[] v = variant(t, i);
            m.item(1, i, "«В " + v[0] + " ночи, " + COAT[v[1]] + "»", i == 0 ? "Следователь сверится с записью." : "", true);
        }
    }

    /** Три ответа: верный — на месте, которое зависит от самих деталей. */
    private static int[] variant(Custody.Talk t, int i) {
        int right = (t.hour + t.coat) % 3;
        if (i == right) {
            return new int[]{t.hour, t.coat};
        }

        return i == (right + 1) % 3 ? new int[]{t.hour % 5 + 1, t.coat} : new int[]{t.hour, (t.coat + 1) % 4};
    }

    static String checked(LawData.Record r, Custody.Talk t, int b) {
        t.checked = true;
        if (b == (t.hour + t.coat) % 3) {
            t.mood += 15;
            if (r.confessed || r.evidence >= 2) {
                r.sorry = true;
                return "Сходится до минуты. Путаницы нет — так и напишу: помогает следствию.";
            }

            return "Хм. Помните точно. Свидетели обычно помнят хуже… Ладно.";
        }

        t.mood -= 15;
        r.lies++;
        move(t, Act.LEAN, 60);
        return "А вот и нет. Две минуты назад вы кивали на другое. Записал: «путается».";
    }

    /** Что можно попросить, кроме ответа. */
    static void asks(ServerPlayer p, Menu m, LawData.Record r, Custody.Talk t) {
        if (t.q > 1 && t.q != CHECK) {
            return;
        }

        if ((t.used & WATER) == 0) {
            m.item(3, WATER, "Можно воды?", "Разговор пойдёт спокойнее.", true);
        }

        if ((t.used & TAPE) == 0) {
            m.item(3, TAPE, "Покажите запись", "Вдруг на ней ничего не разобрать.", true);
        }

        if (!r.called) {
            String boss = Convict.praise(p);
            m.item(3, CALL, "Право на звонок", boss.isEmpty() ? "Один звонок. Домой." : "Один звонок. «" + boss + "» дадут характеристику.", true);
        }

        if (!r.deal && r.evidence >= 2 && !Crime.petty(r)) {
            m.item(3, DEAL, "Помогу следствию — назову других", "Срок меньше. Но в колонии таких не любят.", true);
        }
    }

    static String request(ServerPlayer p, LawData.Record r, Custody.Talk t, int b) {
        switch (b) {
            case WATER:
                if ((t.used & WATER) != 0) {
                    return null;
                }

                t.used |= WATER;
                t.mood += 15;
                t.by.gesture(Act.CARRY, 40, Items.POTION);
                p.getFoodData().eat(1, 0.3F);
                p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK.value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.0F);
                return Lines.pick(p, "ask.water");
            case TAPE:
                if ((t.used & TAPE) != 0) {
                    return null;
                }

                t.used |= TAPE;
                t.by.gesture(Act.FILM, 60, com.mavmavcat.domkredit.ModItems.PHONE);
                if (r.evidence == 1) {
                    r.evidence = 0;
                    t.mood -= 10;
                    return Lines.pick(p, "ask.tape.blur") + " (Улик стало меньше.)";
                }

                return Lines.pick(p, r.evidence <= 0 ? "ask.tape.none" : "ask.tape.clear");
            case CALL: {
                if (r.called) {
                    return null;
                }

                r.called = true;
                String boss = Convict.praise(p);
                p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), net.minecraft.sounds.SoundSource.PLAYERS, 0.7F, 1.5F);
                if (!boss.isEmpty()) {
                    r.sorry = true;
                    ModChat.send(p, Component.literal("«" + boss + "»: ").withStyle(ChatFormatting.AQUA).append(Component.literal(Lines.pick(p, "ask.call.boss")).withStyle(ChatFormatting.WHITE)));
                    return "Характеристику с работы подшил. Суд такое любит.";
                }

                ModChat.send(p, Component.literal("Трубка: ").withStyle(ChatFormatting.GRAY).append(Component.literal("«" + Lines.pick(p, "ask.call.home") + "»").withStyle(ChatFormatting.WHITE)));
                return "Поговорили? Продолжим.";
            }
            case DEAL:
                if (r.deal || r.evidence < 2) {
                    return null;
                }

                r.deal = true;
                r.snitch++;
                r.rep = Math.max(-100, r.rep - 25);
                t.mood += 30;
                t.by.gesture(Act.WRITE, 80, Items.WRITABLE_BOOK);
                return Lines.pick(p, "ask.deal");
            default:
                return null;
        }
    }
}

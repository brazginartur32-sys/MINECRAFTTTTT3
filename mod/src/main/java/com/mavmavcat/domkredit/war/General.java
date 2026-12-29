package com.mavmavcat.domkredit.war;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.rail.CityFront;
import com.mavmavcat.domkredit.rail.Country;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Генштаб и МИД для президента-игрока: всё, что он может приказать войне, — цели, пуски, ультиматумы, перемирия и мир. */
public final class General {
    /** Цель на чужой земле. group: 0 — энергетика, 1 — казармы, 2 — склады и цеха, 3 — дороги и площади, 4 — жилые дома, 5 — отметка президента. */
    public record Aim(String name, int group, int x, int y, int z) {
    }

    public static final String[] GROUPS = {"Энергетика", "Казармы и стража", "Склады и цеха", "Улицы и стоянки", "Жилые кварталы", "Мои отметки"};
    public static final String[] ARMS = {"Шахеды", "Реактивные дроны", "Крылатые ракеты", "Планирующие бомбы", "Баллистика", "Кассетная ракета"};
    /** Сколько уходит за один приказ. */
    public static final int[] SHOT = {3, 2, 2, 2, 1, 1};

    /** Приказ обычный; начал войну; сорвал перемирие; нарушил договорённость. */
    public static final int PLAIN = 0;
    public static final int STARTED = 1;
    public static final int BROKE = 2;
    public static final int CHEATED = 3;

    private General() {
    }

    // ------------------------------------------------------------------ что происходит

    public static int phase(MinecraftServer server) {
        return WarData.get(server).phase;
    }

    /** Ультиматум предъявили нам. */
    public static boolean pressed(MinecraftServer server) {
        WarData d = WarData.get(server);
        return d.phase == WarData.ULTIMATUM && d.aggressor == 1;
    }

    public static int mood(MinecraftServer server, int side) {
        return WarData.get(server).mood[side];
    }

    public static void mood(MinecraftServer server, int side, int by) {
        Politics.mood(WarData.get(server), side, by);
    }

    public static double strain(MinecraftServer server, int side) {
        return WarData.get(server).strain[side];
    }

    public static long meetAt(MinecraftServer server) {
        WarData d = WarData.get(server);
        return d.phase == WarData.WAR ? d.meetAt : 0L;
    }

    /** Как зовут президента Штайнбурга и женщина ли это. */
    public static String enemy(MinecraftServer server) {
        return Politics.president(WarData.get(server), 1);
    }

    public static boolean lady(MinecraftServer server) {
        return Politics.woman(WarData.get(server), 1);
    }

    /** Подставить имена и страны: {pK}, {Sу}, [pS:сказал/сказала], {c}. */
    public static String fill(MinecraftServer server, String text) {
        return Politics.fill(text, WarData.get(server), 0);
    }

    public static void post(MinecraftServer server, String text, boolean loud) {
        Politics.say(server, WarData.get(server), text, loud);
    }

    public static String status(MinecraftServer server) {
        WarData d = WarData.get(server);
        long now = BankService.now(server);
        return switch (d.phase) {
            case WarData.TENSION -> "Напряжение: " + Politics.CAUSES[Math.floorMod(d.cause, Politics.CAUSES.length)][1];
            case WarData.ULTIMATUM -> d.aggressor == 1 ? "Штайнбург предъявил нам ультиматум" : "Наш ультиматум Штайнбургу";
            case WarData.WAR -> "Война, день " + Math.max(1L, 1L + d.day - d.startedAt / 24000L) + ". Попаданий у нас: " + d.hits[0] + ", у них: " + d.hits[1]
                + (d.pauseUntil > now ? ". Сейчас день тишины" : d.meetAt > 0L ? ". Назначены переговоры" : "");
            case WarData.TRUCE -> "Перемирие, осталось " + Math.max(1L, (d.until - now) / 1000L) + " ч";
            default -> "Мир";
        };
    }

    // ------------------------------------------------------------------ цели и пуски

    /** Что видит разведка в Штайнбурге: по группам. */
    public static List<Aim> aims(MinecraftServer server, int group) {
        List<Aim> out = new ArrayList<>();
        for (CityFront.Mark m : CityFront.marks(server.overworld())) {
            if (m.group() == group) {
                out.add(new Aim(m.where(), group, m.x(), m.y(), m.z()));
            }
        }

        return out;
    }

    /** Почему война сейчас невозможна (ещё не построен город и дороги); null — возможна. */
    public static String missing(MinecraftServer server) {
        String no = WarService.missing(server);
        return no == null || !no.startsWith("дороги") ? no : "Генштаб просит подождать, страну ещё достраивают: " + no + ".";
    }

    /** Пуск по выбранной цели. Возвращает {ошибка или null, что этим нарушено}. */
    public static Object[] fire(MinecraftServer server, Aim a, int kind, int n) {
        String no = missing(server);
        if (no != null) {
            return new Object[]{no, PLAIN};
        }

        WarData d = WarData.get(server);
        long now = BankService.now(server);
        Random rng = new Random(server.overworld().getSeed() ^ server.getTickCount() * 7919L);
        int broke = PLAIN;
        if (d.phase == WarData.TRUCE) {
            broke = BROKE;
            Politics.mood(d, 1, -12);
            say(server, d, "💥 Перемирие сорвано. {pK} [pK:приказал/приказала] ударить первым. В {Sе} говорят: «Мы же только стол накрыли»");
            WarService.resume(server, d, "Перемирие сорвано: Кредитоград ударил первым.");
        } else if (d.phase != WarData.WAR) {
            broke = STARTED;
            WarService.begin(server, d, 0);
            WarService.pushWave(d, now + 5000L);
        } else if (d.pauseUntil > now || d.nightUntil > now && Math.floorMod(now, 24000L) > 12500L || d.energyUntil > now && a.group == 0 || d.cityUntil > now && a.group == 4) {
            broke = CHEATED;
            d.pauseUntil = Math.min(d.pauseUntil, now);
            d.nightUntil = Math.min(d.nightUntil, now);
            d.energyUntil = a.group == 0 ? Math.min(d.energyUntil, now) : d.energyUntil;
            d.cityUntil = a.group == 4 ? Math.min(d.cityUntil, now) : d.cityUntil;
            Politics.mood(d, 1, -8);
            say(server, d, "📜 Договорённость прожила недолго: {pK} [pK:отдал/отдала] приказ о пуске. Чернила, говорят, ещё не высохли");
        }

        WarService.order(server, d, new Targets.Target(Scar.CITY, a.x, a.y, a.z, true, a.name, a.group == 0), Kind.of(kind), n, rng);
        d.setDirty();
        return new Object[]{null, broke};
    }

    private static void say(MinecraftServer server, WarData d, String text) {
        Politics.say(server, d, text, true);
    }

    public static boolean alert(boolean foreign) {
        return WarService.alert(foreign);
    }

    // ------------------------------------------------------------------ решения

    /** Поссориться: войска к границе. */
    public static String quarrel(MinecraftServer server) {
        WarData d = WarData.get(server);
        String no = missing(server);
        if (no != null) {
            return no;
        } else if (d.phase != WarData.PEACE) {
            return "Отношения и так хуже некуда.";
        }

        long now = BankService.now(server);
        WarService.quarrel(server, d, 0, (int)Math.floorMod(now, Politics.CAUSES.length), now + 24000L);
        return null;
    }

    public static String ultimatum(MinecraftServer server) {
        WarData d = WarData.get(server);
        if (d.phase != WarData.TENSION) {
            return "Ультиматум выдвигают, когда уже поссорились.";
        }

        d.aggressor = 0;
        WarService.ultimatum(server, d, BankService.now(server) + 8000L);
        return null;
    }

    public static String war(MinecraftServer server) {
        WarData d = WarData.get(server);
        String no = missing(server);
        if (no != null) {
            return no;
        } else if (d.phase == WarData.WAR) {
            return "Война уже идёт.";
        }

        WarService.begin(server, d, 0);
        return null;
    }

    /** Кризис до войны улажен. */
    public static void settle(MinecraftServer server, String text, int relations) {
        WarService.calm(server, WarData.get(server), text, 6L, relations);
    }

    /** Перемирие. honest — соседи и правда хотят мира. */
    public static void truce(MinecraftServer server, int days, boolean honest) {
        WarData d = WarData.get(server);
        Politics.truce(server, d, BankService.now(server), days, new Random(server.getTickCount()));
        if (honest) {
            d.plan = Politics.PLAN_PEACE;
            d.until = BankService.now(server) + days * 24000L;
        }

        d.setDirty();
    }

    /** Мир, подписанный на встрече: 0 — поровну, 1 — уступили соседи, 2 — уступили мы. */
    public static void peace(MinecraftServer server, int how) {
        Politics.end(server, WarData.get(server), new Random(server.getTickCount()), Politics.HONEST, Politics.SIGNED[how == 1 ? 0 : how == 2 ? 1 : 2]);
    }

    /** Не бить по энергетике и домам. */
    public static void spare(MinecraftServer server, int days) {
        WarData d = WarData.get(server);
        long now = BankService.now(server);
        d.energyUntil = now + days * 24000L;
        d.cityUntil = now + days * 24000L;
        d.setDirty();
    }

    /** Сутки полной тишины. */
    public static void hush(MinecraftServer server) {
        WarData d = WarData.get(server);
        d.pauseUntil = BankService.now(server) + 24000L;
        d.setDirty();
        WarService.hush();
    }

    /** Встреча состоялась (или не состоялась) — политикам самим встречаться уже незачем. */
    public static void met(MinecraftServer server) {
        WarData d = WarData.get(server);
        d.meetAt = 0L;
        d.setDirty();
    }

    /** На встречу президент не приехал: договариваются послы, и как выйдет. */
    public static void envoys(MinecraftServer server) {
        WarData d = WarData.get(server);
        d.meetAt = 0L;
        if (d.phase == WarData.WAR) {
            Politics.meeting(server, d, BankService.now(server), new Random(server.getTickCount()));
        }
    }

    public static void hurry(MinecraftServer server, double k) {
        Scars.hurry(server, WarData.get(server), k);
    }

    /** Пост сдан: страной снова правит кто-то из обычных политиков. */
    public static String heir(MinecraftServer server) {
        WarData d = WarData.get(server);
        d.leader[0] = server.overworld().getRandom().nextInt(5);
        d.setDirty();
        return Politics.president(d, 0);
    }

    /** Большой договор: политикам нельзя ссориться столько дней. */
    public static void pact(MinecraftServer server, int days) {
        WarData d = WarData.get(server);
        d.quietUntil = Math.max(d.quietUntil, BankService.dayIndex(BankService.now(server)) + days);
        d.omenAt = 0L;
        d.setDirty();
    }

    /** Сколько ракет осталось у стороны, в процентах. */
    public static int power(MinecraftServer server, int side) {
        return (int)Math.round(WarData.get(server).power[side]);
    }

    public static void power(MinecraftServer server, int side, int by) {
        WarData d = WarData.get(server);
        d.power[side] = Math.max(0.0, Math.min(100.0, d.power[side] + by));
        d.setDirty();
    }

    /** Когда ждать следующего налёта (часы мира); 0 — не ждать. */
    public static long wave(MinecraftServer server) {
        WarData d = WarData.get(server);
        return d.phase == WarData.WAR ? d.nextWave : 0L;
    }

    public static void relations(MinecraftServer server, int by) {
        Country c = Country.get(server);
        c.relations = Math.max(0, Math.min(100, c.relations + by));
        c.setDirty();
    }

    public static boolean loaded(ServerLevel level, double x, double z) {
        return level.hasChunk((int)Math.floor(x) >> 4, (int)Math.floor(z) >> 4);
    }
}

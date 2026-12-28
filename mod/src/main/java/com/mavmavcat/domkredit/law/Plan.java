package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

/**
 * План побега. На своей койке — тайник и план: выбрал способ, и дальше видно, что уже есть, что делать сейчас, где и когда.
 * Стрелка ведёт к следующему шагу, когда распорядок ни к чему не обязывает. Подозрение охраны тоже видно, и оно работает:
 * чем выше, тем чаще шмон, тем вернее находят тайник и тем раньше хватятся.
 */
public final class Plan {
    static final int HOLE = 1;
    static final int ROPE = 2;
    static final int UNIFORM = 3;
    static final int VAN = 4;
    static final String[] NAMES = {"", "Лаз", "Верёвка", "Чужая форма", "Хлебный фургон"};
    private static final String[] ABOUT = {
        "", "Ложка, терпение и стена у вашей койки. Тихо и дёшево, но копать не одну минуту. Ночью.", "Четыре простыни и западная стена мимо прожектора. Ночью.",
        "Форма охраны и пароль дня — и через КПП пешком. Днём. По пути можно забрать свои вещи со склада.", "Под мешками в кузове, в 7 или в 12 часов. Быстро, но мешки тычут щупом."
    };
    private static final int NIGHT = 1 << Colony.P_NIGHT;
    private static final int DAY = 1 << Colony.P_FOOD1 | 1 << Colony.P_WORK1 | 1 << Colony.P_FOOD2 | 1 << Colony.P_WORK2 | 1 << Colony.P_FOOD3 | 1 << Colony.P_FREE;
    private static final Map<UUID, Integer> LAST = new HashMap<>();
    private static final Map<UUID, OfficerEntity> DOLLS = new HashMap<>();

    /** Шаг плана: что сделать, как, готово ли, в какие часы, где; extra — по желанию. */
    private record Step(String what, String how, boolean done, int parts, double[] at, boolean extra) {
    }

    private Plan() {
    }

    static void reset() {
        LAST.clear();
        DOLLS.clear();
    }

    // ------------------------------------------------------------------ шаги

    private static double[] who(ServerPlayer p, int i) {
        OfficerEntity o = Colony.person(i, p.level());
        return o == null ? null : Colony.local(p.level().getServer(), o.position());
    }

    private static double[] spot(int[] q) {
        return new double[]{q[0] + 0.5, 1, q[2] + 0.5};
    }

    private static Step doll(LawData.Record r) {
        return new Step("Кукла на койку", "Нужна лишняя простыня. Ночью инспектор считает койки: с куклой вы «спите», и хватятся намного позже.", r.doll, DAY | NIGHT, null, true);
    }

    private static List<Step> steps(ServerPlayer p, LawData.Record r) {
        List<Step> l = new ArrayList<>();
        int part = Colony.period(p.level().getServer());
        switch (r.plan) {
            case HOLE -> {
                l.add(new Step("Достать ложку", "У Деда Михалыча: за 15 ₭ со счёта или за поручение.", r.spoon || r.dug >= 100, DAY, who(p, Life.DED), false));
                l.add(new Step("Ковырять стену" + (r.dug > 0 && r.dug < 100 ? " · " + r.dug + " %" : ""), "После отбоя, у вашей койки: нажимайте на стену. Услышали шаги — отойдите, и рядом с вами ничего не было.", r.dug >= 100, NIGHT, new double[]{42.5, 1, 37.5}, false));
                l.add(doll(r));
                l.add(new Step("Уползти", "Нажмите на лаз. В тоннеле прыжок — быстрее, а если наверху шаги — замрите.", false, NIGHT, new double[]{42.5, 1, 37.5}, false));
            }
            case ROPE -> {
                boolean shelf = part != Colony.P_NIGHT;
                l.add(new Step("Простыни · " + Math.min(r.rope, Breakout.SHEETS) + " из " + Breakout.SHEETS, "С полки в прачечной или с чужих коек, пока охрана не смотрит.", r.rope >= Breakout.SHEETS, DAY, shelf ? spot(CampusPlan.SHELF) : null, false));
                l.add(doll(r));
                l.add(new Step("На западную стену", "За библиотекой. По двору ходят два луча и Кабан с фонарём: свет рядом — присядьте и замрите, ушло — к стене и нажмите на неё. Прыжок — лезть быстрее.", false, NIGHT, new double[]{40.0, 1, 52.5}, false));
            }
            case UNIFORM -> {
                boolean word = r.password == (int)Custody.day(p.level().getServer());
                l.add(new Step("Достать форму", "Сохнет в прачечной — если решитесь. Или у Толика за 45 ₭.", (r.bag & Life.UNIFORM) != 0, DAY, spot(CampusPlan.PEG), false));
                l.add(new Step(word ? "Пароль дня: «" + Life.password(p) + "»" : "Узнать пароль дня", "Постойте рядом с Бойко у КПП или с Кабаном: бормочут его сами. Утром пароль новый.", word, DAY, who(p, Life.BOYKO), false));
                l.add(new Step("Через КПП", "Нажмите на железную дверь с плаца. Внутри в бочке — ваши вещи со склада.", false, DAY, new double[]{67.5, 1, 19.6}, false));
            }
            case VAN -> {
                boolean here = Breakout.vanHere();
                l.add(new Step("Дождаться фургона", "В 7 и в 12 часов, двор у ворот. Стоит меньше минуты.", here, 1 << Colony.P_FOOD1 | 1 << Colony.P_FOOD2, new double[]{77.0, 1, 20.0}, false));
                l.add(new Step("В кузов", "Присядьте у самого фургона, пока Кабан далеко. Крикнут «Щуп!» — приседайте.", false, 1 << Colony.P_FOOD1 | 1 << Colony.P_FOOD2, new double[]{76.6, 1, 19.8}, false));
            }
            default -> {
            }
        }

        return l;
    }

    // ------------------------------------------------------------------ окно

    static void open(ServerPlayer p, String toast) {
        Menu.open(p, build(p), toast);
    }

    private static Menu build(ServerPlayer p) {
        LawData.Record r = Custody.rec(p);
        int part = Colony.period(p.level().getServer());
        List<String> have = Life.contraband(r);
        Menu m = new Menu("Ваша койка").leave("Закрыть");
        if (r.plan > 0) {
            m.line("План: " + NAMES[r.plan]);
            boolean first = true;
            for (Step s : steps(p, r)) {
                boolean now = !s.done && !s.extra && first;
                first &= s.done || s.extra;
                m.line((s.done ? "✔ " : now ? "➜ " : s.extra ? "＋ " : "○ ") + s.what + (now || s.extra && !s.done ? " — " + s.how : ""));
            }
        } else {
            m.line("Под матрасом: " + (have.isEmpty() ? "пусто" : String.join(", ", have).toLowerCase(java.util.Locale.ROOT)));
        }

        m.line("Подозрение: " + r.sus + " % — " + mood(r.sus) + ((r.bag & Life.PHONE) != 0 ? " Друг ждёт звонка." : ""));
        if (part == Colony.P_NIGHT) {
            m.item(5, 0, "Спать до утра", r.doll ? "Кукла подвинется." : "До подъёма в 6:00.", true);
        }

        if (r.plan > 0) {
            if (r.doll) {
                m.item(4, 0, "Разобрать куклу", "Простыня вернётся.", true);
            } else if (r.plan == HOLE || r.plan == ROPE) {
                int spare = r.plan == ROPE ? Breakout.SHEETS : 0;
                m.item(3, 0, "Сложить куклу", r.rope > spare ? "Из простыни, подушки и надежды." : "Нужна " + (spare > 0 ? "пятая " : "") + "простыня: прачечная или чужая койка.", r.rope > spare && (part == Colony.P_NIGHT || part == Colony.P_FREE));
            }

            m.item(2, 0, "Передумать", "Выбрать другой способ. Всё, что достали, останется.", true);
        } else {
            for (int k = 1; k < NAMES.length; k++) {
                m.item(1, k, "Побег: " + NAMES[k].toLowerCase(java.util.Locale.ROOT), ABOUT[k], true);
            }
        }

        return m;
    }

    static String mood(int sus) {
        return sus < 20 ? "вы для них мебель." : sus < 45 ? "Кабан запомнил фамилию." : sus < 70 ? "шмоны будут чаще." : "глаз не спускают.";
    }

    /** Кнопки окна. */
    public static void act(ServerPlayer p, int a, int b) {
        LawData.Record r = Custody.rec(p);
        if (r.stage != LawData.Record.COLONY || !r.jailed || Custody.busy(p) || r.shizo > 0L) {
            Menu.close(p);
            return;
        }

        String toast = null;
        switch (a) {
            case 1 -> {
                if (b > 0 && b < NAMES.length) {
                    r.plan = b;
                    LAST.remove(p.getUUID());
                    toast = "План есть. Дальше поведёт стрелка — когда не надо на работу и на проверку.";
                }
            }
            case 2 -> r.plan = 0;
            case 3 -> {
                if (!r.doll && r.rope > (r.plan == ROPE ? Breakout.SHEETS : 0)) {
                    r.rope--;
                    r.doll = true;
                    Colony.sound(p, SoundEvents.WOOL_PLACE, 1.0F, 0.8F);
                    toast = "Спит как живой. Даже храпит — а нет, это Лёха.";
                }
            }
            case 4 -> {
                if (r.doll) {
                    r.doll = false;
                    r.rope++;
                    toast = "Разобрали. Простыня снова просто простыня.";
                }
            }
            case 5 -> {
                Menu.close(p);
                Colony.sleep(p);
                return;
            }
            default -> {
                Menu.close(p);
                return;
            }
        }

        Custody.dirty(p);
        open(p, toast);
    }

    // ------------------------------------------------------------------ подсказки

    /** Всё для ночного шага уже есть: можно вести к нему и мимо общего отбоя. */
    static boolean tonight(ServerPlayer p, LawData.Record r) {
        return r.plan == HOLE && (r.spoon || r.dug >= 100) || r.plan == ROPE && r.rope >= Breakout.SHEETS;
    }

    /** Стрелка к следующему шагу: только когда распорядок никуда не зовёт. Раз в секунду. */
    static void guide(ServerPlayer p, LawData.Record r, int part) {
        if (r.plan <= 0 || Life.of(p.getUUID()) != null || Custody.busy(p)) {
            return;
        }

        List<Step> l = steps(p, r);
        int at = 0;
        while (at < l.size() - 1 && (l.get(at).done || l.get(at).extra)) {
            at++;
        }

        Step s = l.get(at);
        Integer was = LAST.put(p.getUUID(), at);
        if (was != null && at > was) {
            Scene.title(p, Component.literal("✔ " + l.get(was).what).withStyle(ChatFormatting.GREEN), Component.literal("Дальше: " + s.what.toLowerCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.WHITE), 60);
            Colony.sound(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7F, 1.6F);
        }

        double[] q = Colony.local(p);
        if ((s.parts & 1 << part) != 0 && s.at != null && q[1] < -0.5 && Colony.box(q, 43, 36, 61, 45)) {
            // из подвала сначала вверх по лестнице
            boolean on = Colony.box(q, 49, 44, 56, 45);
            Vec3 v = on ? Campus.at(p.level().getServer(), 57.0, 1, 44.6) : Campus.at(p.level().getServer(), 49.0, CampusPlan.LOW, 44.6);
            Guide.point(p, v.x, v.y, v.z, "Наверх: " + s.what.toLowerCase(java.util.Locale.ROOT));
        } else if ((s.parts & 1 << part) != 0 && s.at != null) {
            Vec3 v = Campus.at(p.level().getServer(), s.at[0], s.at[1], s.at[2]);
            if (v.distanceTo(p.position()) > 2.2) {
                Guide.point(p, v.x, v.y, v.z, s.what);
            } else if (p.level().getServer().getTickCount() / 20 % 6 == 0) {
                Colony.info(p, s.how, ChatFormatting.GOLD);
            }
        } else if (p.level().getServer().getTickCount() / 20 % 12 == 0) {
            Colony.info(p, "План «" + NAMES[r.plan] + "»: " + s.what.toLowerCase(java.util.Locale.ROOT) + ((s.parts & NIGHT) != 0 && part != Colony.P_NIGHT ? " — после отбоя" : ""), ChatFormatting.GRAY);
        }
    }

    // ------------------------------------------------------------------ подозрение и пароль

    static void sus(ServerPlayer p, LawData.Record r, int d) {
        int was = r.sus;
        r.sus = Math.max(0, Math.min(100, r.sus + d));
        Custody.dirty(p);
        if (r.sus / 10 != was / 10 && (r.sus > was || r.plan > 0)) {
            Colony.info(p, "Подозрение " + (r.sus > was ? "растёт" : "падает") + ": " + r.sus + " % — " + mood(r.sus), r.sus > was ? ChatFormatting.RED : ChatFormatting.GREEN);
        }
    }

    /** Охранник что-то сказал рядом: был ли там пароль. */
    static void hear(ServerPlayer p, String said) {
        LawData.Record r = Custody.rec(p);
        int day = (int)Custody.day(p.level().getServer());
        if (r.password != day && said.toLowerCase(java.util.Locale.ROOT).contains(Life.password(p).toLowerCase(java.util.Locale.ROOT))) {
            r.password = day;
            Custody.dirty(p);
            Colony.tell(p, "Пароль дня подслушан: «" + Life.password(p) + "». До утра годится.");
            Colony.sound(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7F, 1.8F);
        }
    }

    // ------------------------------------------------------------------ кукла

    /** Раз в секунду: кукла лежит на койке хозяина, пока её не нашли. */
    static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        LawData d = LawData.get(server);
        boolean night = Colony.period(server) == Colony.P_NIGHT || Colony.period(server) == Colony.P_FREE;
        for (ServerPlayer p : level.players()) {
            LawData.Record r = d.records.get(p.getUUID());
            OfficerEntity o = DOLLS.get(p.getUUID());
            if (r != null && r.doll && !night) {
                // утро: либо сам разобрал, либо нашли
                r.doll = false;
                if (r.jailed) {
                    r.rope++;
                }

                d.setDirty();
            }

            boolean want = r != null && r.doll && (r.jailed && r.stage == LawData.Record.COLONY || r.fugitive) && !p.isSleeping();
            if (!want) {
                if (o != null) {
                    o.discard();
                    DOLLS.remove(p.getUUID());
                }
            } else if (o == null || !o.isAlive()) {
                BlockPos bed = LifeWar.war(server) ? BlockPos.containing(Campus.at(server, CampusPlan.LOW_BED[0] + 0.5, CampusPlan.LOW + 0.1, CampusPlan.LOW_BED[2] - 0.5))
                    : BlockPos.containing(Campus.at(server, CampusPlan.BED[0] - 0.5, 1.1, CampusPlan.BED[2] + 0.5));
                if (!level.isLoaded(bed)) {
                    continue;
                }

                o = ModEntities.OFFICER.create(level, EntitySpawnReason.EVENT);
                if (o != null) {
                    o.setup(OfficerEntity.PUBLIC, 23, "Кукла", bed.south(), Direction.WEST.toYRot());
                    o.setCustomNameVisible(false);
                    level.addFreshEntity(o);
                    o.lie(bed);
                    DOLLS.put(p.getUUID(), o);
                }
            }
        }

        DOLLS.values().removeIf(o -> !o.isAlive());
    }

    static void undress(ServerPlayer p, LawData.Record r) {
        r.doll = false;
        OfficerEntity o = DOLLS.remove(p.getUUID());
        if (o != null) {
            o.discard();
        }
    }

    public static String debug(ServerPlayer p) {
        LawData.Record r = Custody.rec(p);
        StringBuilder b = new StringBuilder("план " + NAMES[r.plan] + ", подозрение " + r.sus + ", кукла " + r.doll + ", пароль " + r.password + ":");
        for (Step s : steps(p, r)) {
            b.append(" [").append(s.done ? "✔" : s.extra ? "+" : " ").append("] ").append(s.what);
        }

        return b.toString();
    }

    public static void debugPlan(ServerPlayer p, int plan) {
        Custody.rec(p).plan = plan;
    }
}

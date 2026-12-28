package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Исправительная колония № 7: распорядок по часам мира, проверки, столовая, швейный цех с заработком и сокращением срока, ларёк,
 * библиотека, спортгородок, звонок домой, взыскания и ШИЗО, УДО и апелляция — и подкоп ложкой для самых упрямых.
 */
public final class Colony {
    // отметки одного дня
    static final int ROLL1 = 1;
    static final int ROLL2 = 2;
    static final int MEAL1 = 4;
    static final int MEAL2 = 8;
    static final int MEAL3 = 16;
    static final int NORM = 32;
    private static final int READ = 64;
    static final int GYM = 128;
    private static final int CALL = 256;
    private static final int WARNED = 512;
    static final int DUTY = 1024;
    static final int HEAL = 2048;
    /** Сегодня в цех можно не ходить. */
    static final int EXCUSED = 4096;
    /** Под защитой Серого до утра. */
    static final int SAFE = 8192;
    /** Сегодня уже пробовал стащить форму из прачечной. */
    static final int PEGGED = 16384;
    /** Сегодня уже просил у медика справку. */
    static final int BEGGED = 32768;
    /** Сегодня отряд уже прикрыл прогул проверки. */
    static final int COVERED = 65536;
    /** Сегодня уже подпевал Лёхе и уже сделал зарядку: второй раз срок не скостят. */
    static final int SANG = 131072;
    static final int TRAINED = 262144;
    /** Сегодня уже отрабатывал взыскание метлой и уже угощал инспектора. */
    static final int WORKED = 524288;
    static final int TREATED = 1048576;
    /** Ночь: Лёха рассказал про сгущёнку; уже ловили после отбоя; с кладовой покончено; банку сегодня уже унесли. */
    static final int MILKTIP = 2097152;
    static final int WALKED = 4194304;
    static final int MILKED = 8388608;
    static final int MILKTAKEN = 16777216;
    /** Карцер назначен, но человек занят: сколько часов. */
    private static final Map<UUID, Integer> LATER = new HashMap<>();
    // части дня
    static final int P_ROLL1 = 0;
    static final int P_FOOD1 = 1;
    static final int P_WORK1 = 2;
    static final int P_FOOD2 = 3;
    static final int P_WORK2 = 4;
    static final int P_ROLL2 = 5;
    static final int P_FOOD3 = 6;
    static final int P_FREE = 7;
    static final int P_NIGHT = 8;
    static final long[] ENDS = {1000, 2000, 6000, 7000, 10000, 11000, 12000, 16000, 24000};
    static final String[] NAMES = {"подъём и проверка", "завтрак", "работа", "обед", "работа", "вечерняя проверка", "ужин", "личное время", "отбой"};
    static final int QUOTA = 4;
    private static final int MOST = 10;
    static final int PAY = 4;
    private static final int SPOON = 15;
    private static final Map<UUID, Long> CLOCK = new HashMap<>();
    private static final Map<UUID, Integer> PERIOD = new HashMap<>();
    /** Швейный цех: 0 — пусто, 1 — ткань, 2 — готово; сколько стежков и на какой машинке. */
    private static final Map<UUID, int[]> SEW = new HashMap<>();
    private static final Map<UUID, Integer> LATE = new HashMap<>();
    private static final Map<UUID, Long> TAP = new HashMap<>();
    private static final UUID[] STAFF = new UUID[15];
    private static int patrolStep;
    private static int patrolWait;
    private static int empty;

    private static final Object[][] PEOPLE = {
        {OfficerEntity.WARDEN, 9, "Подполковник Суров", 48, 1, 17, Direction.SOUTH},
        {OfficerEntity.MEDIC, 12, "Фельдшер Зоя", 56, 1, 17, Direction.SOUTH},
        {OfficerEntity.COOK, 11, "Повар Жора", 69, 1, 44, Direction.NORTH},
        {OfficerEntity.KEEPER, 8, "Тётя Люба", 77, 1, 44, Direction.NORTH},
        {OfficerEntity.MASTER, 3, "Мастер Петрович", 89, 1, 24, Direction.WEST},
        {OfficerEntity.WATCH, 16, "Контролёр Бойко", 67, 1, 17, Direction.SOUTH},
        {OfficerEntity.WATCH, 16, "Часовой", 40, 8, 14, Direction.SOUTH},
        {OfficerEntity.WATCH, 16, "Часовой", 95, 8, 60, Direction.NORTH},
        {OfficerEntity.WATCH, 16, "Инспектор Кабан", 61, 1, 30, Direction.SOUTH},
        {OfficerEntity.INMATE, 18, "Дед Михалыч", 53, 1, 38, Direction.WEST},
        {OfficerEntity.INMATE, 19, "Лёха Швырь", 66, 1, 52, Direction.SOUTH},
        {OfficerEntity.INMATE, 20, "Профессор", 49, 1, 54, Direction.EAST},
        {OfficerEntity.INMATE, 21, "Толик Кекс", 55, 1, 31, Direction.NORTH},
        {OfficerEntity.INMATE, 22, "Серый", 72, 1, 52, Direction.SOUTH},
        {OfficerEntity.INMATE, 23, "Бухгалтер Аркадий", 47, 1, 38, Direction.EAST}
    };
    private static final int[][] ROUND_DAY = {{61, 1, 30}, {61, 1, 47}, {80, 1, 47}, {80, 1, 33}};
    /** Ночью инспектор заходит в барак. */
    private static final int[][] ROUND_NIGHT = {{61, 1, 33}, {50, 1, 33}, {50, 1, 36}, {45, 1, 38}, {45, 1, 43}, {55, 1, 42}, {50, 1, 36}, {50, 1, 32}, {61, 1, 33}, {81, 1, 33}};

    private Colony() {
    }

    public static void reset() {
        CLOCK.clear();
        PERIOD.clear();
        LATER.clear();
        SEW.clear();
        LATE.clear();
        TAP.clear();
        java.util.Arrays.fill(STAFF, null);
        patrolStep = 0;
        patrolWait = 0;
        empty = 0;
    }

    static Vec3 at(MinecraftServer server, double u, double y, double t) {
        return Campus.at(server, u, y, t);
    }

    static BlockPos post(MinecraftServer server, int u, int y, int t) {
        return BlockPos.containing(at(server, u + 0.5, y, t + 0.5));
    }

    static long clock(MinecraftServer server) {
        return Math.floorMod(BankService.now(server), 24000L);
    }

    static int period(MinecraftServer server) {
        long t = clock(server);
        int i = 0;
        while (t >= ENDS[i]) {
            i++;
        }

        return i;
    }

    static String time(MinecraftServer server) {
        long t = (clock(server) + 6000L) % 24000L;
        return String.format(Locale.ROOT, "%02d:%02d", t / 1000L, t % 1000L * 60L / 1000L / 5L * 5L);
    }

    static double[] local(ServerPlayer p) {
        return local(p.level().getServer(), p.position());
    }

    static double[] local(MinecraftServer server, Vec3 v) {
        LawData d = LawData.get(server);
        return new double[]{v.x - d.cx, v.y - d.cy, v.z - d.cz};
    }

    static boolean box(double[] q, int x1, int z1, int x2, int z2) {
        return q[0] >= x1 && q[0] < x2 + 1 && q[2] >= z1 && q[2] < z2 + 1;
    }

    static boolean inBarrack(ServerPlayer p) {
        return box(local(p), 42, 35, 58, 45);
    }

    static void sound(ServerPlayer p, SoundEvent s, float volume, float pitch) {
        p.level().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, volume, pitch);
    }

    static void info(ServerPlayer p, String text, ChatFormatting color) {
        p.displayClientMessage(Component.literal(text).withStyle(color), true);
    }

    static void tell(ServerPlayer p, String text) {
        ModChat.send(p, Component.literal("[Колония № 7] ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
    }

    // ------------------------------------------------------------------ приём

    /** Продолжение сцены суда: довести до КПП, обыскать, выпустить на плац. */
    static void admit(Scene s, int hours) {
        LawData.Record r = Custody.rec(s.p);
        s.run(() -> s.fade("Исправительная колония № 7")).pause(24);
        s.run(() -> {
            r.stage = LawData.Record.COLONY;
            // недосиженное после побега прибавляется
            r.termLeft = hours * Crime.HOUR + (r.charge.equals(Crime.ESCAPE) ? Math.max(0L, r.termLeft) : 0L);
            r.termAll = r.termLeft;
            r.goods = 0;
            r.bads = 0;
            r.shizo = 0L;
            r.day = -1L;
            r.sewn = 0;
            r.marks = 0;
            r.spoon = false;
            r.dug = 0;
            r.appealed = false;
            r.fugitive = false;
            r.rope = 0;
            r.snitch = 0;
            r.heat = 0;
            r.moved = false;
            r.bag = 0;
            r.plan = 0;
            r.doll = false;
            r.password = -1;
            r.sus = r.charge.equals(Crime.ESCAPE) ? 40 : 0;
            if (r.charge.equals(Crime.ESCAPE)) {
                // своих помнят: кличка и уважение остались
                r.past &= Life.HELLO;
                r.rep = Math.min(100, r.rep + 10);
                Habits.rumor(s.p, "run", null);
            } else {
                r.past = 0;
                r.rep = 0;
                r.nick = "";
            }

            Life.dress(s.p, true);
            LawService.serve(s.p, r.charge);
            Custody.dirty(s.p);
            CLOCK.remove(s.who);
            PERIOD.remove(s.who);
            SEW.remove(s.who);
            s.hold(at(s.server, 62.5, 1, 10.5), Direction.EAST.toYRot(), EscortEntity.CUFFED);
            if (s.front != null) {
                s.front.setPos(at(s.server, 64.0, 1, 10.5));
            }

            if (s.rear != null) {
                s.rear.setPos(at(s.server, 61.0, 1, 10.5));
            }

            staff(s.level, s.server);
        }).pause(20).run(s::show);
        s.walk(() -> List.of(at(s.server, 67.5, 1, 10.5), at(s.server, 67.5, 1, 12.5), at(s.server, 67.5, 1, 14.2)), 0.18);
        s.run(() -> s.speak(s.front, "Принимайте. Вещи — на склад, шнурки — в коробку, гордость — туда же."));
        s.pause(34);
        Search.show(s, () -> s.rear, true);
        s.run(() -> s.sound(SoundEvents.CHAIN_BREAK, 1.0F, 1.5F));
        s.walk(() -> List.of(at(s.server, 67.5, 1, 16.0), at(s.server, 67.5, 1, 18.5), at(s.server, 67.5, 1, 21.0)), 0.18);
        s.run(() -> {
            s.loose(at(s.server, 67.5, 1, 21.0));
            Scene.title(s.p, Component.literal("КОЛОНИЯ № 7").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("Срок — " + Crime.hoursText(r.termAll / Crime.HOUR) + " игрового времени"), 70);
            tell(s.p, "Живём по распорядку: проверки в 6 и 16 на плацу, еда в 7, 12 и 17, работа в швейном цехе с 8. Ночью — в бараке: голубая койка у стены ваша. Нажмите на неё — там и сон, и тайник, и… планы.");
            tell(s.p, "Каждая сшитая пара рукавиц — " + PAY + " ₭ на счёт и минус 20 минут срока. С половины срока и с тремя поощрениями — УДО у начальника. Кредиты и коммуналка заморожены.");
        });
    }

    static void toBed(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        if (!Campus.ready(server)) {
            LawService.toCell(p);
            return;
        }

        if (p.isPassenger()) {
            p.stopRiding();
        }

        boolean cell = Custody.rec(p).shizo > 0L;
        Vec3 v = cell ? at(server, CampusPlan.SHIZO[0][0] + 0.5, 1, CampusPlan.SHIZO[0][2] + 0.5) : LifeWar.war(server) ? at(server, 45.5, CampusPlan.LOW, 39.5) : at(server, 45.5, 1, 37.5);
        p.teleportTo(server.overworld(), v.x, v.y, v.z, java.util.Set.of(), cell ? 90.0F : 0.0F, 0.0F, true);
    }

    // ------------------------------------------------------------------ каждая секунда

    static void second(ServerPlayer p, LawData.Record r) {
        MinecraftServer server = p.level().getServer();
        if (!Campus.ready(server)) {
            // колонии в этом мире нет: досиживает в участке
            LawService.jail(p, (int)Math.max(60L, Math.min(360L, r.termLeft / Crime.HOUR * 12L)), r.charge);
            return;
        }

        long now = BankService.now(server);
        Long before = CLOCK.put(p.getUUID(), now);
        long gone = before == null ? 0L : Math.max(0L, Math.min(24000L, now - before));
        if (gone > 0L) {
            r.termLeft -= gone;
            if (r.shizo > 0L && !r.moved && (Isolator.inside(p) || gone > 2000L)) {
                // в подвале и на этапе время карцера не идёт: это время карцера, а не подвала
                r.shizo -= gone;
                if (r.shizo <= 0L) {
                    // за ним придут и откроют; до того он ещё под замком
                    r.shizo = 0L;
                    r.bads = 0;
                    if (Life.firm(p) || !Isolator.inside(p) || !Life.start(p, Isolator.free(p))) {
                        tell(p, "«" + Lines.pick(p, "shizo.out") + "» Взыскания сняты, начните с чистого листа.");
                        if (!Life.controls(p) && Isolator.inside(p)) {
                            toBed(p);
                        }
                    }
                }
            }

            Custody.dirty(p);
        }

        if (LifeWar.away(p, r)) {
            // колонию чинят после прилёта: пока сидит в городе
            return;
        }

        staff(p.level(), server);
        boolean led = Life.controls(p);
        double[] q = local(p);
        if (!led && !Breakout.going(p) && (p.level() != server.overworld() || !box(q, 39, 13, 96, 61) || q[1] < (box(q, 42, 35, 62, 46) ? -7.0 : -2.0) || q[1] > 6.0)) {
            toBed(p);
            q = local(p);
        }

        if (!r.searched && !led && !Life.firm(p) && !Custody.busy(p) && !Breakout.going(p)) {
            // мир из прошлой версии: сидит со всем своим добром в карманах
            boolean near = r.shizo <= 0L && person(8, p.level()) != null && person(8, p.level()).distanceTo(p) < 60.0F && !LifeWar.alarm();
            if (!near || !Life.start(p, LifeFight.late(p))) {
                Search.quiet(p, false);
            }
        }

        if (r.termLeft <= 0L && Life.firm(p)) {
            r.termLeft = 1L;
        }

        if (r.termLeft <= 0L) {
            release(p, r, "Срок отбыт — вы свободны! Заработанное выдали, автобус довёз до города.", "вышел из колонии, срок отбыт");
            return;
        }

        int part = period(server);
        if (r.day != Custody.day(server)) {
            morning(p, r, Custody.day(server));
        }

        Integer was = PERIOD.put(p.getUUID(), part);
        if (was == null) {
            // пришёл посреди распорядка — за этот час не спрашивают
            r.marks |= part == P_ROLL1 ? ROLL1 : part == P_ROLL2 ? ROLL2 : 0;
        } else if (was != part) {
            turn(p, r, was, part);
        }

        String what;
        if (LATER.containsKey(p.getUUID()) && !led && !Life.firm(p) && !Custody.busy(p) && !LifeWar.alarm()) {
            shizo(p, r, LATER.remove(p.getUUID()));
        }

        if (r.shizo > 0L) {
            what = "ШИЗО ещё " + Crime.left(r.shizo);
            if (server.getTickCount() / 20 % 31 == 7 && Life.debugIdle(p) && !Custody.busy(p)) {
                sound(p, SoundEvents.STONE_HIT, 0.7F, 0.6F);
                tell(p, "За стеной: " + Lines.pick(p, "shizo.knock"));
            }

            Isolator.second(p, r);
        } else {
            what = NAMES[part];
            if (!led && !Life.firm(p) && !LifeWar.duty(p, r, part, q) && !duty(p, r, part, q)) {
                Plan.guide(p, r, part);
            }

            Night.feast(p, r, inBarrack(p));
            Life.second(p, r, part, q);
            Habits.second(p, r, part);
        }

        String goal = Life.goal(p);
        if (goal != null) {
            what = goal;
        }

        Custody.bar(
            p, time(server) + " · " + what + (goal != null ? " · ещё " : " · до свободы ") + Crime.left(r.termLeft), 1.0F - (float)Math.max(0L, r.termLeft) / Math.max(1L, r.termAll),
            r.shizo > 0L ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.GREEN
        );
    }

    /** Новый день: поощрение за вчерашнюю норму уже выдано, счётчики — с нуля. */
    private static void morning(ServerPlayer p, LawData.Record r, long day) {
        if (r.day >= 0L && (r.marks & NORM) == 0 && r.shizo <= 0L && r.sewn > 0) {
            tell(p, "Вчера норма не выполнена: сшито " + r.sewn + " из " + QUOTA + ".");
        }

        r.day = day;
        r.sewn = 0;
        r.marks = 0;
        // ночь прошла спокойно — охрана понемногу забывает
        r.sus = Math.max(0, r.sus - 8);
        Custody.dirty(p);
    }

    private static void turn(ServerPlayer p, LawData.Record r, int was, int part) {
        if (r.shizo > 0L) {
            return;
        }

        if (was == P_ROLL1 && part == P_FOOD1 && (r.marks & ROLL1) == 0 || was == P_ROLL2 && part == P_FOOD3 && (r.marks & ROLL2) == 0) {
            if (Life.firm(p) || Custody.busy(p)) {
                // вас в это время вели, обыскивали или чинили — не прогул
                r.marks |= was == P_ROLL1 ? ROLL1 : ROLL2;
            } else if (r.rep >= Life.HEARD && (r.marks & COVERED) == 0) {
                r.marks |= COVERED;
                tell(p, Lines.pick(p, "cover") + " Отряд прикрыл вас на проверке — раз в день так можно.");
            } else {
                bad(p, r, "не пришёл на проверку");
            }
        }

        boolean war = LifeWar.war(p.level().getServer());
        if (war && !LifeWar.alarm() && (part == P_ROLL1 || part == P_ROLL2)) {
            // не путать с сиреной: это просто проверка, только внизу
            LifeDay.title(p, part == P_ROLL1 ? "ПОДЪЁМ" : "ПРОВЕРКА", ChatFormatting.YELLOW, "Тревоги нет. На войне считают в подвале барака");
        }

        String key = (war ? "war.day." : "day.") + part;
        tell(p, time(p.level().getServer()) + " — " + Lines.pick(p, Lines.has(key) ? key : "day." + part, "n", QUOTA));
        sound(p, SoundEvents.BELL_BLOCK, 1.0F, part == P_NIGHT ? 0.7F : 1.2F);
    }

    static int meal(int part) {
        return part == P_FOOD1 ? MEAL1 : part == P_FOOD2 ? MEAL2 : part == P_FOOD3 ? MEAL3 : 0;
    }

    /** Куда сейчас надо и сделано ли; false — сейчас ничего не должен. */
    private static boolean duty(ServerPlayer p, LawData.Record r, int part, double[] q) {
        MinecraftServer server = p.level().getServer();
        if (part == P_ROLL1 || part == P_ROLL2) {
            int bit = part == P_ROLL1 ? ROLL1 : ROLL2;
            if ((r.marks & bit) == 0) {
                if (Math.hypot(q[0] - CampusPlan.LINE[0] - 0.5, q[2] - CampusPlan.LINE[2] - 0.5) < 3.0) {
                    Event e = LifeDay.roll(p, bit);
                    if (e != null) {
                        Life.start(p, e);
                    }
                } else {
                    guide(p, CampusPlan.LINE[0] + 0.5, CampusPlan.LINE[2] + 0.5, "Плац, проверка");
                }

                return true;
            }
        } else if (meal(part) != 0) {
            if ((r.marks & meal(part)) == 0) {
                guide(p, 69.5, 41.5, "Столовая");
                return true;
            }
        } else if (part == P_WORK1 || part == P_WORK2) {
            if (r.sewn < QUOTA && (r.marks & EXCUSED) == 0) {
                int[] w = SEW.getOrDefault(p.getUUID(), new int[3]);
                if (w[0] == 0) {
                    guide(p, 94.4, 21.5, "Взять ткань (" + r.sewn + "/" + QUOTA + ")");
                } else if (w[0] == 1) {
                    guide(p, 89.5, 21.6, "Прошить на машинке");
                } else {
                    guide(p, 94.4, 27.5, "Сдать рукавицы");
                }

                return true;
            }
        } else if (part == P_NIGHT) {
            boolean in = inBarrack(p);
            boolean errand = Night.guide(p, r, in);
            night(p, r, in, () -> {
                if (!errand) {
                    guide(p, 50.5, 36.5, "Барак, отбой");
                }
            });
            return errand || !in && !Breakout.allowed(p, q);
        }

        return false;
    }

    /** После отбоя надо быть на месте; кто-то идёт к стене с верёвкой — на его страх и риск. */
    static void night(ServerPlayer p, LawData.Record r, boolean in, Runnable show) {
        if (in || Breakout.allowed(p, local(p))) {
            LATE.remove(p.getUUID());
            return;
        }

        show.run();
        boolean war = LifeWar.war(p.level().getServer());
        int late = LATE.merge(p.getUUID(), 1, Integer::sum);
        if (late == 12) {
            tell(p, war ? "Отбой в подвале! Наверху ночевать нельзя: пересчитают — придут." : Lines.pick(p, "night.out"));
        } else if (late >= (war ? 60 : 170)) {
            // обычно пустую койку находит инспектор на обходе; если он занят или обход внизу — считает дежурный
            LATE.remove(p.getUUID());
            Night.raise(p, Night.EMPTY);
        }
    }

    static void guide(ServerPlayer p, double u, double t, String what) {
        Vec3 v = at(p.level().getServer(), u, 1, t);
        if (Math.hypot(v.x - p.getX(), v.z - p.getZ()) > 3.0) {
            Guide.point(p, v.x, v.y, v.z, what);
        }
    }

    static void bad(ServerPlayer p, LawData.Record r, String why) {
        r.bads++;
        Custody.dirty(p);
        tell(p, "Взыскание: " + why + " (" + r.bads + " из 3).");
        Plan.sus(p, r, 8);
        sound(p, SoundEvents.VILLAGER_NO, 1.0F, 0.7F);
        if (r.bads >= 3) {
            shizo(p, r, 2);
        }
    }

    /** Карцер: двое подходят, кладут, застёгивают и ведут. */
    static void shizo(ServerPlayer p, LawData.Record r, int hours) {
        SEW.remove(p.getUUID());
        if (LifeWar.alarm() && r.shizo <= 0L) {
            // под сиреной никого через плац не водят: отсидит, но после отбоя
            tell(p, "ШИЗО на " + Crime.hoursText(hours) + " — сразу после отбоя.");
            LATER.merge(p.getUUID(), hours, Math::max);
            return;
        }

        if (!Life.start(p, Life.cell(p, hours, false))) {
            // сейчас его куда-то ведут: в карцер — сразу, как освободится
            LATER.merge(p.getUUID(), hours, Math::max);
        }
    }

    static void good(ServerPlayer p, LawData.Record r, String why) {
        r.goods++;
        Custody.dirty(p);
        tell(p, "Поощрение: " + why + ". Всего поощрений: " + r.goods + ".");
        Plan.sus(p, r, -10);
        sound(p, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.4F);
    }

    static void less(ServerPlayer p, LawData.Record r, int minutes) {
        r.termLeft = Math.max(1L, r.termLeft - minutes * Crime.HOUR / 60L);
        Custody.dirty(p);
    }

    // ------------------------------------------------------------------ свобода

    static void release(ServerPlayer p, LawData.Record r, String text, String note) {
        Scene s = new Scene(p, "освобождение");
        r.termLeft = Math.max(1L, r.termLeft);
        s.run(() -> {
            Custody.bar(s.p, null, 0.0F, null);
            Scene.title(s.p, Component.literal("СВОБОДА").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), Component.literal("На свободу — с чистой совестью"), 50);
            s.sound(SoundEvents.IRON_DOOR_OPEN, 1.0F, 0.8F);
        }).pause(40);
        s.run(() -> s.fade("Автобус до города…")).pause(36);
        s.run(() -> {
            s.end();
            forget(s.who);
            Life.dress(s.p, false);
            r.bag = 0;
            r.rope = 0;
            r.heat = 0;
            int money = r.account;
            r.account = 0;
            r.termLeft = 0L;
            r.termAll = 0L;
            r.offenses = 0;
            if (money > 0) {
                Wallet.earn(s.p, money, "заработок в колонии");
            }

            LawService.free(s.p, text + (money > 0 ? " На счёт пришло " + Wallet.text(s.p, money) + "." : ""), note, null);
            s.show();
        });
        Custody.start(p, s);
    }

    static void forget(UUID who) {
        CLOCK.remove(who);
        PERIOD.remove(who);
        SEW.remove(who);
        LATE.remove(who);
    }

    // ------------------------------------------------------------------ предметы вокруг

    /** Нажатие на блок: обычные действия под стражей запрещены, у колонии — свои. */
    static InteractionResult use(ServerPlayer p, BlockPos pos, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || Custody.busy(p)) {
            return InteractionResult.FAIL;
        }

        LawData d = LawData.get(p.level().getServer());
        LawData.Record r = Custody.rec(p);
        int u = pos.getX() - d.cx;
        int y = pos.getY() - d.cy;
        int t = pos.getZ() - d.cz;
        BlockState st = p.level().getBlockState(pos);
        int part = period(p.level().getServer());
        long now = p.level().getGameTime();
        if (now - TAP.getOrDefault(p.getUUID(), 0L) < 6L) {
            return InteractionResult.FAIL;
        }

        TAP.put(p.getUUID(), now);
        if (Life.tap(p, r, pos, u, y, t, st) || r.shizo > 0L || Night.tap(p, r, u, y, t, st)) {
            return InteractionResult.FAIL;
        }

        if (st.getBlock() instanceof BedBlock) {
            if (y < 0 ? u == CampusPlan.LOW_BED[0] : t == CampusPlan.BED[2] && u <= CampusPlan.BED[0]) {
                Plan.open(p, null);
            } else {
                Breakout.sheet(p, r, part);
            }
        } else if (u == CampusPlan.DIG[0] && t == CampusPlan.DIG[2] && y <= 2) {
            dig(p, r, part);
        } else if (st.is(Blocks.WHITE_WOOL) && u == CampusPlan.CLOTH[0]) {
            cloth(p, r, part);
        } else if (st.getBlock() instanceof LoomBlock) {
            sew(p, r, u * 100 + t);
        } else if (u == CampusPlan.BOX[0] && t >= CampusPlan.BOX[2] && t <= CampusPlan.BOX[2] + 2) {
            hand(p, r);
        } else if (u == CampusPlan.PHONE[0] && t == CampusPlan.PHONE[2]) {
            call(p, r, part);
        } else if (u == CampusPlan.LAW[0] && t == CampusPlan.LAW[2] && y >= 1 && y <= 2) {
            law(p, r, pos);
        } else if (u >= 45 && u <= 57 && t >= 51 && t <= 59 && (st.is(Blocks.LECTERN) || st.is(Blocks.BOOKSHELF) || st.is(Blocks.CHISELED_BOOKSHELF))) {
            read(p, r, part);
        } else if (t >= 50 && t <= 60 && u >= 63 && u <= 79 && (st.is(Blocks.TARGET) || st.is(Blocks.ANVIL) || st.is(Blocks.IRON_BARS) || st.is(Blocks.OAK_FENCE))) {
            gym(p, r, part, st);
        }

        return InteractionResult.FAIL;
    }

    static void sleep(ServerPlayer p) {
        if (period(p.level().getServer()) != P_NIGHT) {
            info(p, "Днём лежать не положено: отбой в 22:00.", ChatFormatting.YELLOW);
        } else {
            MinecraftServer server = p.level().getServer();
            if (server.getPlayerList().getPlayerCount() > 1) {
                info(p, "Вы задремали. Соседи по серверу не спят, так что утро придёт само.", ChatFormatting.GRAY);
                return;
            }

            if (LifeWar.alarm()) {
                info(p, "Какой сон — тревога! Сначала дождитесь отбоя.", ChatFormatting.RED);
                return;
            }

            // на войне ночью может поднять сирена: тогда утро не наступит, пока не дадут отбой
            com.mavmavcat.domkredit.war.WarService.onSleep(p);
            Scene s = new Scene(p, "сон");
            // лечь на свою койку: одиночка, подвал или барак
            boolean cell = Custody.rec(p).shizo > 0L;
            boolean low = local(p)[1] < -0.6;
            Vec3 bed = cell ? at(server, 95.0, 1.56, 35.5) : low ? at(server, CampusPlan.LOW_BED[0] + 0.5, CampusPlan.LOW + 0.56, CampusPlan.LOW_BED[2]) : at(server, CampusPlan.BED[0], 1.56, CampusPlan.BED[2] + 0.5);
            Vec3 up = cell ? at(server, 92.5, 1, 36.6) : low ? at(server, 45.5, CampusPlan.LOW, 39.5) : at(server, 45.5, 1, 37.5);
            s.run(() -> {
                s.hold(bed, cell ? 90.0F : low ? 0.0F : -90.0F, EscortEntity.LIE);
                s.sound(SoundEvents.WOOL_PLACE, 1.0F, 0.8F);
            }).pause(30);
            s.run(() -> s.fade("Отбой. Снится дом без кредита…"));
            s.then("спит", 260, null, () -> s.age >= 50 && !com.mavmavcat.domkredit.war.WarService.awake(p) || LifeWar.alarm());
            s.run(() -> {
                s.loose(up, cell ? 90.0F : 0.0F);
                if (LifeWar.alarm()) {
                    tell(p, "Вас разбудила сирена. Это не сон и не проверка — настоящая тревога.");
                    return;
                }

                ServerLevel level = server.overworld();
                long day = level.getDayTime();
                level.setDayTime(day + 24000L - Math.floorMod(day, 24000L));
                s.p.heal(6.0F);
            }).pause(10).run(s::show);
            Custody.start(p, s);
        }
    }

    private static void cloth(ServerPlayer p, LawData.Record r, int part) {
        int[] w = SEW.computeIfAbsent(p.getUUID(), k -> new int[3]);
        if (part != P_WORK1 && part != P_WORK2) {
            info(p, "Цех работает с 8 до 12 и с 13 до 16.", ChatFormatting.YELLOW);
        } else if (r.sewn >= MOST) {
            info(p, "На сегодня хватит: ткань кончилась раньше, чем вы.", ChatFormatting.YELLOW);
        } else if (w[0] != 0) {
            info(p, w[0] == 1 ? "Ткань уже у вас. К машинке!" : "Сначала сдайте готовые.", ChatFormatting.YELLOW);
        } else {
            w[0] = 1;
            w[1] = 0;
            sound(p, SoundEvents.WOOL_BREAK, 1.0F, 1.1F);
            info(p, "Взяли отрез ткани. Теперь к швейной машинке.", ChatFormatting.GREEN);
        }
    }

    private static void sew(ServerPlayer p, LawData.Record r, int where) {
        int[] w = SEW.computeIfAbsent(p.getUUID(), k -> new int[3]);
        if (w[0] == 0) {
            info(p, "Шить нечего — возьмите ткань в углу цеха.", ChatFormatting.YELLOW);
        } else if (w[0] == 2) {
            info(p, "Пара готова — в бочку «Готовые рукавицы».", ChatFormatting.YELLOW);
        } else {
            if (w[2] != where) {
                w[1] = 0;
                w[2] = where;
            }

            w[1]++;
            sound(p, SoundEvents.UI_LOOM_TAKE_RESULT, 1.0F, 1.0F + w[1] * 0.12F);
            if (w[1] >= 4) {
                w[0] = 2;
                info(p, "Пара рукавиц готова! Сдайте её в бочку.", ChatFormatting.GREEN);
            } else {
                info(p, "Шов " + w[1] + " из 4 " + "▮".repeat(w[1]) + "▯".repeat(4 - w[1]), ChatFormatting.AQUA);
            }
        }
    }

    private static void hand(ServerPlayer p, LawData.Record r) {
        int[] w = SEW.computeIfAbsent(p.getUUID(), k -> new int[3]);
        if (w[0] != 2) {
            info(p, "Сдавать пока нечего.", ChatFormatting.YELLOW);
            return;
        }

        w[0] = 0;
        r.sewn++;
        r.account += PAY;
        less(p, r, 20);
        sound(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 1.0F);
        info(p, "+" + PAY + " ₭ на счёт, срок −20 минут. Сшито " + r.sewn + (r.sewn <= QUOTA ? " из " + QUOTA : " (норма перевыполнена)"), ChatFormatting.GREEN);
        if (r.sewn >= QUOTA && (r.marks & NORM) == 0) {
            r.marks |= NORM;
            Habits.rumor(p, "norm", null);
            good(p, r, "выполнена норма в цехе");
        }
    }

    private static void read(ServerPlayer p, LawData.Record r, int part) {
        if (part == P_WORK1 || part == P_WORK2) {
            info(p, "Библиотека — в личное время.", ChatFormatting.YELLOW);
        } else if ((r.marks & READ) != 0) {
            info(p, "Сегодня вы уже читали. Глаза берегите.", ChatFormatting.YELLOW);
        } else {
            r.marks |= READ;
            less(p, r, 40);
            tell(p, "Прочитано: " + Lines.pick(p, "book") + " Срок −40 минут.");
            sound(p, SoundEvents.BOOK_PAGE_TURN, 1.0F, 1.0F);
        }
    }

    /** Кодекс на пюпитре: читать можно всегда, а подкованного человека на апелляции слушают внимательнее. */
    private static void law(ServerPlayer p, LawData.Record r, BlockPos pos) {
        if (p.level().getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.LecternBlockEntity l && l.hasBook()) {
            p.openMenu(l);
        }

        sound(p, SoundEvents.BOOK_PAGE_TURN, 1.0F, 1.0F);
        if ((r.past & Life.LAWYER) == 0) {
            r.past |= Life.LAWYER;
            Custody.dirty(p);
            tell(p, "Вы прочитали свою статью. Дважды. Теперь на апелляции сошлётесь на пункт, а не на бабушку: шансов больше.");
        }
    }

    private static void gym(ServerPlayer p, LawData.Record r, int part, BlockState st) {
        if (part == P_WORK1 || part == P_WORK2 || part == P_NIGHT) {
            info(p, "Сейчас не время для спорта.", ChatFormatting.YELLOW);
            return;
        }

        p.swing(InteractionHand.MAIN_HAND, true);
        sound(p, st.is(Blocks.ANVIL) ? SoundEvents.ANVIL_LAND : SoundEvents.PLAYER_ATTACK_STRONG, 0.5F, 1.3F);
        if ((r.marks & GYM) == 0) {
            r.marks |= GYM;
            less(p, r, 20);
            tell(p, "Зарядка засчитана: срок −20 минут, бицепс +1 (в мечтах).");
        } else {
            info(p, new String[]{"Раз! Два!", "Ещё подход!", "Спина ровная!", "Лёха Швырь одобрительно кивает."}[p.getRandom().nextInt(4)], ChatFormatting.AQUA);
        }
    }

    private static void call(ServerPlayer p, LawData.Record r, int part) {
        if (part != P_FREE) {
            info(p, "Таксофон включают в личное время, с 18 до 22.", ChatFormatting.YELLOW);
        } else if ((r.marks & CALL) != 0) {
            info(p, "Один звонок в день. Гудки…", ChatFormatting.YELLOW);
        } else {
            r.marks |= CALL;
            Custody.dirty(p);
            sound(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.7F, 1.4F);
            int who = p.getRandom().nextInt(4);
            tell(p, Lines.pick(p, new String[]{"call.mom", "call.neighbor", "call.bank", "call.lawyer"}[who]));
            switch (who) {
                case 0 -> BankService.give(p, new ItemStack(Items.PUMPKIN_PIE, 2));
                case 1 -> BankService.give(p, new ItemStack(Items.COOKIE, 4));
                case 2 -> {
                    r.account += 6;
                    info(p, "На счёт упало 6 ₭. Ошиблись, наверное", ChatFormatting.GREEN);
                }
                default -> BankService.give(p, new ItemStack(Items.HONEY_BOTTLE));
            }
        }
    }

    // ------------------------------------------------------------------ подкоп

    static boolean guardInside(ServerLevel level) {
        OfficerEntity o = person(8, level);
        if (o == null) {
            return false;
        }

        // в подвале под бараком он не услышит: на войне он там и ночует
        double[] q = local(level.getServer(), o.position());
        return q[0] >= 41 && q[0] < 60 && q[2] >= 34 && q[2] < 47 && q[1] > -0.6;
    }

    private static void dig(ServerPlayer p, LawData.Record r, int part) {
        if (r.dug >= 100) {
            if (part != P_NIGHT) {
                info(p, "Днём в лаз не полезешь: увидят.", ChatFormatting.YELLOW);
            } else {
                Breakout.crawl(p, r);
            }
        } else if (!r.spoon) {
            info(p, "Кладка тут трухлявая… Поковырять бы чем-нибудь.", ChatFormatting.GRAY);
        } else if (part != P_NIGHT) {
            info(p, "Не сейчас. После отбоя.", ChatFormatting.YELLOW);
        } else if (guardInside(p.level())) {
            r.spoon = false;
            r.dug = Math.max(0, r.dug - 40);
            Plan.sus(p, r, 25);
            tell(p, "Инспектор Кабан: «А что это мы тут ковыряем?» Ложку отобрали, дыру замазали.");
            shizo(p, r, 4);
        } else {
            r.dug = Math.min(100, r.dug + 4);
            Custody.dirty(p);
            sound(p, SoundEvents.GRAVEL_HIT, 0.5F, 0.8F + p.getRandom().nextFloat() * 0.3F);
            info(p, r.dug >= 100 ? "Лаз готов! Можно уползать — или сперва кукла на койку" : "Подкоп: " + r.dug + " % · слушайте шаги за дверью", r.dug >= 100 ? ChatFormatting.GREEN : ChatFormatting.AQUA);
        }
    }

    // ------------------------------------------------------------------ люди

    static OfficerEntity person(int i, ServerLevel level) {
        return STAFF[i] != null && level.getEntity(STAFF[i]) instanceof OfficerEntity o && o.isAlive() ? o : null;
    }

    /**
     * Это он сейчас числится под своим номером? Когда часть колонии выходит из прогрузки, человека не найти, и на его место приходит
     * новый; старый, вернувшись с чанком, жил бы сам по себе — например, ел бы кашу в два часа ночи.
     */
    public static boolean onRoll(OfficerEntity o) {
        int i = o.slot - 200;
        return i < 0 || i >= STAFF.length || o.getUUID().equals(STAFF[i]);
    }

    static void staff(ServerLevel level, MinecraftServer server) {
        empty = 0;
        for (int i = 0; i < PEOPLE.length; i++) {
            if (person(i, level) != null) {
                continue;
            }

            Object[] w = PEOPLE[i];
            BlockPos at = post(server, (Integer)w[3], (Integer)w[4], (Integer)w[5]);
            if (!level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(at.getX() >> 4, at.getZ() >> 4))) {
                continue;
            }

            OfficerEntity o = ModEntities.OFFICER.create(level, EntitySpawnReason.EVENT);
            if (o != null) {
                o.slot = 200 + i;
                o.setup((Integer)w[0], (Integer)w[1], (String)w[2], at, ((Direction)w[6]).toYRot());
                STAFF[i] = o.getUUID();
                level.addFreshEntity(o);
                home(o);
            }
        }
    }

    /** Вернуть человека к своим делам: что держит, где стоит. */
    static void home(OfficerEntity o) {
        int i = o.slot - 200;
        if (i < 0 || i >= PEOPLE.length || !(o.level() instanceof ServerLevel level)) {
            return;
        }

        boolean watch = i >= 5 && i <= 7;
        o.hold(watch ? Items.CROSSBOW : i == 8 ? Items.STICK : null, null);
        if (i < 8) {
            Object[] w = PEOPLE[i];
            int act = watch ? Act.GUARD : i == 4 ? Act.CROSSED : i == 1 ? Act.WRITE : Act.STAND;
            if (o.isPuppet()) {
                o.free();
            }

            o.send(post(level.getServer(), (Integer)w[3], (Integer)w[4], (Integer)w[5]), ((Direction)w[6]).toYRot(), 1.0, act);
        }
    }

    /** Люди живут по тому же распорядку; когда в колонии никого из игроков нет — расходятся. */
    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 15 || !Campus.ready(server) || STAFF[0] == null && STAFF[8] == null) {
            return;
        }

        ServerLevel level = server.overworld();
        if (++empty > 30) {
            for (int i = 0; i < STAFF.length; i++) {
                OfficerEntity o = person(i, level);
                if (o != null) {
                    o.discard();
                }

                STAFF[i] = null;
            }

            empty = 0;
            return;
        }

        // случай закончился, а человека не отпустил — отпускаем сами
        for (int i = 0; i < STAFF.length; i++) {
            OfficerEntity o = person(i, level);
            if (o != null && Life.taken(o) && !Life.lent(o)) {
                Life.release(o);
            }
        }

        int part = period(server);
        for (int k = 0; k < 6; k++) {
            OfficerEntity o = person(9 + k, level);
            if (o != null && !o.borrowed && !LifeWar.inmate(server, o, k, part)) {
                inmate(server, o, k, part);
            }
        }

        OfficerEntity o = person(8, level);
        if (o != null && !o.borrowed && !LifeWar.patrol(server, o, part)) {
            patrol(server, level, o, part);
        }
    }

    private static final int[][] SWEEP = {{66, 29}, {75, 28}, {75, 23}, {66, 23}, {61, 27}, {61, 40}};

    private static void inmate(MinecraftServer server, OfficerEntity o, int k, int part) {
        if (part != P_NIGHT && o.isSleeping()) {
            o.stopSleeping();
        }

        // занятия сменяются каждые двадцать секунд, у каждого в своё время
        int beat = server.getTickCount() / 400 + k;
        if (part == P_ROLL1 || part == P_ROLL2) {
            int[] xs = {64, 66, 72, 74, 76, 68};
            o.hold(null);
            o.send(post(server, xs[k], 1, 26), Direction.NORTH.toYRot(), 1.0, Act.BACK);
        } else if (meal(part) != 0) {
            int u = k < 3 ? 64 + k * 2 : 73 + (k - 3) * 2;
            boolean north = k % 2 == 0;
            o.hold(Items.WOODEN_SHOVEL);
            o.settle(post(server, u, 1, north ? 36 : 40), at(server, u + 0.5, 1.0, north ? 37.62 : 39.38), north ? 0.0F : 180.0F, Act.EAT, 0.9);
        } else if (part == P_WORK1 || part == P_WORK2) {
            if (k == 0) {
                // Дед Михалыч метёт территорию, остальные шьют
                int[] w = SWEEP[Math.floorMod(beat, SWEEP.length)];
                o.hold(Items.BRUSH);
                o.send(post(server, w[0], 1, w[1]), beat % 2 * 90.0F, 0.75, Act.SWEEP);
            } else {
                o.hold(null);
                o.send(post(server, 85 + (k - 1) % 3 * 4, 1, k < 4 ? 21 : 27), k < 4 ? 180.0F : 0.0F, 0.9, Act.SEW);
            }
        } else if (part == P_NIGHT) {
            int z = 36 + (k < 4 ? k + 1 : k - 4) * 2;
            boolean west = k < 4;
            BlockPos bed = post(server, west ? 42 : 58, 1, z);
            o.hold(null);
            sleep(o, bed, post(server, west ? 44 : 56, 1, z), west ? 90.0F : -90.0F);
        } else {
            free(server, o, k, beat);
        }
    }

    /** Дойти до койки и лечь. */
    static void sleep(OfficerEntity o, BlockPos bed, BlockPos by, float yaw) {
        if (o.isSleeping()) {
            return;
        }

        o.send(by, yaw, 0.9);
        if (o.there()) {
            o.lie(bed);
        }
    }

    /** Личное время: у каждого своё. */
    private static void free(MinecraftServer server, OfficerEntity o, int k, int beat) {
        switch (k) {
            case 0 -> {
                o.hold(null);
                o.settle(post(server, 52, 1, 38), at(server, 52.5, 1.0, 39.62), 0.0F, Act.SIT, 0.8);
            }
            case 1 -> {
                o.hold(null);
                if (beat % 3 == 0) {
                    o.settle(post(server, 66, 1, 53), at(server, 66.45, 1.0, 54.4), 0.0F, Act.PULLUP, 1.0);
                } else {
                    o.send(post(server, 65, 1, 52), 0.0F, 1.0, beat % 3 == 1 ? Act.PUSHUP : Act.CROSSED);
                }
            }
            case 2 -> {
                o.hold(Items.BOOK);
                o.settle(post(server, 49, 1, 56), at(server, 48.5, 1.0, 56.38), 180.0F, Act.READ, 0.8);
            }
            case 3 -> {
                o.hold(null);
                o.send(post(server, beat % 4 < 2 ? 55 : 63, 1, beat % 4 < 2 ? 31 : 47), beat * 90.0F, 0.95, beat % 2 == 0 ? Act.SQUAT : Act.TALK);
            }
            case 4 -> {
                o.hold(null);
                o.send(post(server, 72, 1, 53), 0.0F, 1.0, beat % 3 == 2 ? Act.CROSSED : Act.BOX);
            }
            default -> {
                o.hold(null);
                o.settle(post(server, 48, 1, 42), at(server, 48.5, 1.0, 41.38), 180.0F, Act.SIT, 0.8);
            }
        }
    }

    private static void patrol(MinecraftServer server, ServerLevel level, OfficerEntity o, int part) {
        if (part == P_ROLL1 || part == P_ROLL2) {
            o.send(post(server, 70, 1, 22), Direction.SOUTH.toYRot(), 1.0, Act.BACK);
            patrolStep = 0;
            return;
        }

        boolean night = part == P_NIGHT;
        o.hold(night ? Items.LANTERN : Items.STICK);
        if (night && Night.lured(o)) {
            return;
        }

        int[][] round = night ? ROUND_NIGHT : ROUND_DAY;
        patrolStep %= round.length;
        int[] to = round[patrolStep];
        o.send(post(server, to[0], to[1], to[2]), 0.0F, 0.85, Act.BACK);
        if (o.there()) {
            // у дверей барака постоит подольше: есть время вернуться в койку
            if (night && patrolStep == 3 && patrolWait == 1) {
                Night.count(level);
            }

            int stay = night && patrolStep == 1 ? 5 : night && patrolStep == round.length - 1 ? 22 : 3;
            if (++patrolWait >= stay) {
                patrolWait = 0;
                patrolStep++;
            } else if (night && patrolStep == 1 && patrolWait == 1) {
                steps(level, "Шаги за дверью! Инспектор идёт…");
            }
        }
    }

    /** Предупредить того, кто ковыряет стену: охранник на подходе. */
    static void steps(ServerLevel level, String text) {
        for (ServerPlayer p : level.players()) {
            LawData.Record r = LawData.get(level.getServer()).records.get(p.getUUID());
            if (r != null && r.stage == LawData.Record.COLONY && r.spoon && r.shizo <= 0L) {
                info(p, text, ChatFormatting.RED);
                level.playSound(null, p.blockPosition(), SoundEvents.STONE_STEP, SoundSource.BLOCKS, 1.0F, 0.7F);
            }
        }
    }

    // ------------------------------------------------------------------ разговоры

    private static int index(OfficerEntity npc) {
        return npc.slot - 200;
    }

    /** В колонии гость: люди должны быть на местах, хотя сидеть некому. */
    static void guest(MinecraftServer server) {
        staff(server.overworld(), server);
    }

    public static Menu menu(ServerPlayer p, OfficerEntity npc) {
        LawData.Record r = Custody.rec(p);
        if (r.stage != LawData.Record.COLONY || Custody.busy(p)) {
            return null;
        }

        MinecraftServer server = p.level().getServer();
        int part = period(server);
        Menu m = new Menu(npc);
        switch (npc.role()) {
            case OfficerEntity.WARDEN -> {
                long done = r.termAll - r.termLeft;
                m.line("Осталось " + Crime.left(r.termLeft) + " из " + Crime.hoursText(r.termAll / Crime.HOUR) + ".");
                m.line("Поощрений " + r.goods + ", взысканий " + r.bads + ", на счету " + r.account + " ₭.");
                boolean half = done * 2L >= r.termAll;
                boolean ok = half && r.goods >= 3 && r.bads == 0;
                m.item(1, 0, "Попросить условно-досрочное", ok ? "Все условия выполнены." : !half ? "Нужна половина срока: ещё " + Crime.left(r.termAll / 2L - done) + "." : r.bads > 0 ? "Мешают взыскания." : "Нужно 3 поощрения, есть " + r.goods + ".", ok);
                m.item(1, 1, r.appealed ? "Апелляция уже рассмотрена" : "Подать апелляцию", "Один раз за срок. Могут скостить четверть; хуже не станет.", !r.appealed);
                m.item(1, 2, "Как тут жить?", "Коротко о правилах.", true);
            }
            case OfficerEntity.COOK -> {
                boolean food = meal(part) != 0;
                boolean got = food && (r.marks & meal(part)) != 0;
                m.line(food ? "Сегодня в меню каша. Вчера тоже была каша." : "Кухня закрыта: еда в 7, 12 и 17.");
                m.item(1, 0, "Получить порцию", got ? "Уже получили." : "Хлеб, суп и каша — бесплатно.", food && !got);
                m.item(1, 1, "Помочь на кухне", (r.marks & DUTY) != 0 ? "Сегодня уже помогали." : "Почистить картошку: срок −30 минут.", (r.marks & DUTY) == 0 && part != P_NIGHT);
            }
            case OfficerEntity.KEEPER -> {
                m.line("На лицевом счету " + r.account + " ₭.");
                m.item(1, 0, "Печенье ×3 — 3 ₭", "К чаю. Чая нет.", r.account >= 3);
                m.item(1, 1, "Яблоки ×2 — 4 ₭", "Почти не мятые.", r.account >= 4);
                m.item(1, 2, "Тыквенный пирог — 6 ₭", "Валюта местного рынка.", r.account >= 6);
                m.item(1, 3, "Мёд — 5 ₭", "Вместо чая.", r.account >= 5);
                m.item(2, 0, "Положить на счёт 16 ₭ с карты", "Спишем с вашей карты Кредобанка.", Wallet.able(p) >= 16);
            }
            case OfficerEntity.MEDIC -> {
                m.line("На что жалуетесь? На приговор не лечим.");
                m.item(1, 0, "Подлечиться", (r.marks & HEAL) != 0 ? "Сегодня уже лечились." : "Зелёнка от всего.", (r.marks & HEAL) == 0 && p.getHealth() < p.getMaxHealth());
                m.item(1, 1, "Попросить справку", "Освобождение от сегодняшней нормы и проверок.", (r.marks & (ROLL1 | ROLL2)) != (ROLL1 | ROLL2));
            }
            case OfficerEntity.MASTER -> m.line("Ткань — в углу, белые тюки. Четыре строчки на одной машинке, потом — в бочку.").line("Норма " + QUOTA + " пары, сегодня у вас " + r.sewn + ". Больше " + MOST + " не выдам.").leave("Понял");
            case OfficerEntity.INMATE -> talk(p, r, m, index(npc), part);
            case OfficerEntity.WATCH -> {
                if (index(npc) != Life.KABAN) {
                    m.line(new String[]{"Не положено.", "Проходим, не задерживаемся.", "На посту не разговаривают. Но погода хорошая."}[Math.floorMod(npc.slot + part, 3)]).leave("Ясно");
                    break;
                }

                boolean time = (part == P_FREE || part == P_WORK1 || part == P_WORK2) && Life.debugIdle(p);
                m.line(Lines.pick(p, r.sus >= 50 ? "kaban.sus" : "kaban"));
                m.item(1, 0, r.bads == 0 ? "Взысканий нет — отрабатывать нечего" : (r.marks & WORKED) != 0 ? "Сегодня уже отрабатывали" : "Отработать взыскание", "Метла, плац, пять куч: одно взыскание снимут. Раз в день.", time && r.bads > 0 && (r.marks & WORKED) == 0);
                boolean food = p.getInventory().hasAnyMatching(s -> s.is(Items.COOKIE) || s.is(Items.PUMPKIN_PIE));
                m.item(1, 1, "Угостить печеньем", (r.marks & TREATED) != 0 ? "Сегодня уже угощали. Дальше — это взятка." : food ? "Подобреет: подозрений станет меньше." : "Печенье продаёт Люба в ларьке.", food && (r.marks & TREATED) == 0);
            }
            default -> m.line("Не положено.").leave("Ясно");
        }

        return m;
    }

    private static void talk(ServerPlayer p, LawData.Record r, Menu m, int i, int part) {
        if (r.snitch > 1 && r.rep < 40) {
            m.line(Lines.pick(p, "talk.snitch")).leave("Отойти");
            return;
        }

        m.line(Lines.pick(p, i == 13 && r.rep >= 25 ? "talk.13.ok" : "talk." + i));
        boolean free = part == P_FREE && Life.debugIdle(p);
        switch (i) {
            case 9 -> {
                int spoon = Life.price(r, SPOON);
                m.item(1, 0, r.spoon ? "Ложка уже у вас" : "Купить ложку — " + spoon + " ₭", r.spoon ? "Стенка слева от вашей койки, после отбоя. Слушайте шаги." : "«Кашу есть», — подмигивает дед.", !r.spoon && r.account >= spoon);
                int next = r.stash + 1;
                int hole = r.stash >= 3 ? 0 : Life.price(r, STASH_PRICE[next]);
                m.item(1, 2, r.stash >= 3 ? "Тайник: лучше уже некуда" : "Тайник " + Life.STASH[next] + " — " + hole + " ₭", "Сейчас прячете " + Life.STASH[Math.floorMod(r.stash, 4)] + ". На шмоне находят всё реже.", r.stash < 3 && r.account >= hole);
                m.item(1, 3, "Сыграть в двадцать одно", "Ставка 2 ₭. Личное время. Охрана карты не любит.", free && r.account >= 4);
            }
            case 10 -> {
                m.item(1, 0, "Пробить пенальти", "Пять ударов. Личное время, спортгородок.", free);
                m.item(1, 1, "Побороться на руках", "Личное время, стол в столовой. Победа — 4 ₭.", free);
                m.item(1, 2, "«Спой что-нибудь»", (r.marks & SANG) != 0 ? "Сегодня уже пел, связки берегёт." : "Личное время, лавка у клумбы. Срок −25 минут, если подпеть.", free && (r.marks & SANG) == 0);
            }
            case 11 -> m.item(1, 0, "«Профессор, а как отсюда выходят?»", "Чисто теоретически.", true);
            case 12 -> {
                m.item(1, 1, "Сыграть в кости на 4 ₭", "Шанс — половина. Если Толик не мухлюет.", r.account >= 4 && part == P_FREE);
                m.item(1, 3, (r.bag & Life.CARDS) != 0 ? "Карты уже у вас" : "Колода карт — " + Life.price(r, 6) + " ₭", "С ней у вас играют другие: +2 ₭ каждый вечер.", (r.bag & Life.CARDS) == 0 && r.account >= Life.price(r, 6));
                m.item(1, 4, (r.bag & Life.PEPPER) != 0 ? "Перец уже у вас" : "Пакет перца — " + Life.price(r, 5) + " ₭", "«Собачки чихают», — шепчет Толик.", (r.bag & Life.PEPPER) == 0 && r.account >= Life.price(r, 5));
                m.item(1, 5, (r.bag & Life.UNIFORM) != 0 ? "Форма уже у вас" : "Форма охранника — " + Life.price(r, 45) + " ₭", "«Нашёл. В прачечной». К ней нужен пароль дня.", (r.bag & Life.UNIFORM) == 0 && r.account >= Life.price(r, 45));
            }
            case 13 -> {
                m.item(1, 0, "«Выйдем?»", "Драка. На глазах у вышки или инспектора скрутят сразу, в глухом углу — успеете.", Life.debugIdle(p) && part != P_ROLL1 && part != P_ROLL2);
                m.item(1, 1, "Взять под крыло — 10 ₭", "Сегодня никто не наедет.", r.account >= 10 && r.rep < 45);
            }
            default -> m.item(1, 0, "«Посчитай мой срок»", "Аркадий считает быстрее канцелярии.", true);
        }
    }

    private static final int[] STASH_PRICE = {0, 4, 7, 12};

    public static String act(ServerPlayer p, OfficerEntity npc, int a, int b) {
        LawData.Record r = Custody.rec(p);
        if (r.stage != LawData.Record.COLONY || Custody.busy(p)) {
            return null;
        }

        int part = period(p.level().getServer());
        String out = switch (npc.role()) {
            case OfficerEntity.WARDEN -> warden(p, r, b);
            case OfficerEntity.COOK -> cook(p, r, b, part);
            case OfficerEntity.KEEPER -> shop(p, r, a, b);
            case OfficerEntity.MEDIC -> medic(p, r, b);
            case OfficerEntity.INMATE -> inmate(p, r, index(npc), b, part);
            case OfficerEntity.WATCH -> index(npc) == Life.KABAN ? kaban(p, r, npc, b, part) : null;
            default -> null;
        };
        Custody.dirty(p);
        return out;
    }

    private static String warden(ServerPlayer p, LawData.Record r, int b) {
        if (b == 0) {
            if ((r.termAll - r.termLeft) * 2L < r.termAll || r.goods < 3 || r.bads > 0) {
                return "Рано. Условия на стенде.";
            }

            release(p, r, "Условно-досрочное: комиссия поверила в вас. Не подведите её, она впечатлительная.", "вышел из колонии по УДО");
            return "Комиссия — это я. Комиссия согласна.";
        } else if (b == 1) {
            if (r.appealed) {
                return "Уже рассмотрели.";
            }

            r.appealed = true;
            double chance = 0.25 + (r.lawyer > 0 ? 0.3 : 0.0) + ((r.past & Life.LAWYER) != 0 ? 0.12 : 0.0) + Math.min(0.3, r.goods * 0.1) - r.bads * 0.1;
            if (p.getRandom().nextDouble() < chance) {
                r.termLeft = Math.max(1L, r.termLeft * 3L / 4L);
                return "Апелляцию удовлетворили: срок сократили на четверть!";
            }

            return "Отказано. «Приговор законный, почерк неразборчивый».";
        }

        return "Проверки в 6 и 16, работа с 8, отбой в 22. Норма — " + QUOTA + " пары в день, за неё поощрение. Три взыскания — ШИЗО.";
    }

    private static String cook(ServerPlayer p, LawData.Record r, int b, int part) {
        if (b == 0) {
            int bit = meal(part);
            if (bit == 0 || (r.marks & bit) != 0) {
                return "Одна порция в одни руки!";
            }

            r.marks |= bit;
            BankService.give(p, new ItemStack(Items.BREAD, 2));
            BankService.give(p, new ItemStack(part == P_FOOD2 ? Items.BEETROOT_SOUP : Items.MUSHROOM_STEW));
            return "Держи. Добавки нет. Миску вернёшь.";
        }

        if ((r.marks & DUTY) != 0) {
            return "Картошка кончилась, иди отдыхай.";
        }

        if (part == P_NIGHT || !Life.start(p, LifeFun.potato(p))) {
            return "Сейчас не до картошки. Зайди попозже.";
        }

        r.marks |= DUTY;
        return "Вот мешок, вот нож. Нож верни. Мешок тоже.";
    }

    private static String shop(ServerPlayer p, LawData.Record r, int a, int b) {
        if (a == 2) {
            String lack = Wallet.pay(p, 16, "лицевой счёт в колонии");
            if (lack != null) {
                return lack;
            }

            r.account += 16;
            return "Зачислила. Тратьте с умом.";
        }

        int[] price = {3, 4, 6, 5};
        if (b < 0 || b >= price.length || r.account < price[b]) {
            return "На счету не хватает.";
        }

        r.account -= price[b];
        BankService.give(p, switch (b) {
            case 0 -> new ItemStack(Items.COOKIE, 3);
            case 1 -> new ItemStack(Items.APPLE, 2);
            case 2 -> new ItemStack(Items.PUMPKIN_PIE);
            default -> new ItemStack(Items.HONEY_BOTTLE);
        });
        return "Кушайте на здоровье. Чек не дам, касса сломана.";
    }

    private static String kaban(ServerPlayer p, LawData.Record r, OfficerEntity npc, int b, int part) {
        if (b == 0) {
            if (r.bads == 0 || (r.marks & WORKED) != 0 || part != P_FREE && part != P_WORK1 && part != P_WORK2 || !Life.debugIdle(p)) {
                return "Не сейчас.";
            }

            Menu.close(p);
            if (Life.start(p, LifeDay.broom(p, true))) {
                r.marks |= WORKED;
            }

            return null;
        }

        if ((r.marks & TREATED) != 0) {
            return "Хорош. Я на службе, а не на диете.";
        }

        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Items.COOKIE) || s.is(Items.PUMPKIN_PIE)) {
                int less = s.is(Items.PUMPKIN_PIE) ? 22 : 12;
                npc.hold(Items.STICK, s.getItem());
                s.shrink(1);
                r.marks |= TREATED;
                r.sus = Math.max(0, r.sus - less);
                npc.quirk(com.mavmavcat.domkredit.entity.Act.LOUD, 50);
                sound(p, SoundEvents.GENERIC_EAT.value(), 0.8F, 0.9F);
                return Lines.pick(p, "kaban.treat");
            }
        }

        return "Чем угощать-то собрался? Воздухом?";
    }

    private static String medic(ServerPlayer p, LawData.Record r, int b) {
        if (b == 0) {
            if ((r.marks & HEAL) != 0) {
                return "Зелёнка кончилась.";
            }

            r.marks |= HEAL;
            p.heal(p.getMaxHealth());
            return "До свадьбы заживёт. До УДО — точно.";
        }

        if ((r.marks & BEGGED) != 0) {
            return "Вы сегодня уже болели. Завтра приходите с новой болезнью.";
        }

        r.marks |= BEGGED;
        if (p.getHealth() < p.getMaxHealth() * 0.7F || p.getRandom().nextInt(4) == 0) {
            r.marks |= ROLL1 | ROLL2 | EXCUSED;
            Custody.dirty(p);
            return "Ладно, бледный вы какой-то. На проверки и в цех сегодня можно не ходить.";
        }

        return Lines.pick(p, "sick.fake");
    }

    /** Попросили сами: окно закрыть и начинать. */
    private static String play(ServerPlayer p, String what) {
        Menu.close(p);
        Life.debugStart(p, what);
        return null;
    }

    private static String inmate(ServerPlayer p, LawData.Record r, int i, int b, int part) {
        if (r.snitch > 1 && r.rep < 40) {
            return null;
        }

        switch (i) {
            case 9 -> {
                if (b == 0) {
                    int spoon = Life.price(r, SPOON);
                    if (r.spoon || r.account < spoon) {
                        return "Нет денег — нет ложки.";
                    }

                    r.account -= spoon;
                    r.spoon = true;
                    return "Держи. Стенка слева от твоей койки, ночью. Меня ты не знаешь.";
                }

                if (b == 3 && part == P_FREE && Life.debugIdle(p)) {
                    return play(p, "двадцать одно");
                }

                if (b == 2 && r.stash < 3 && r.account >= Life.price(r, STASH_PRICE[r.stash + 1])) {
                    r.stash++;
                    r.account -= Life.price(r, STASH_PRICE[r.stash]);
                    return "Готово. Теперь твоё добро " + Life.STASH[r.stash] + ". Я этого не говорил, ты не слышал.";
                }
            }
            case 10 -> {
                if (part == P_FREE && Life.debugIdle(p) && b >= 0 && b <= 2 && (b != 2 || (r.marks & SANG) == 0)) {
                    return play(p, b == 0 ? "пенальти" : b == 1 ? "армрестлинг" : "концерт");
                }

                return null;
            }
            case 11 -> {
                return new String[]{
                    "Способ первый: ложка, терпение и западная стена барака. После отбоя, под шаги инспектора.", "Способ второй: четыре простыни с чужих коек, хороший узел — и западная стена за библиотекой, пока луч в стороне.",
                    "Способ третий: хлебный фургон. По утрам. Мешки не проверяют — их тычут.", "Способ четвёртый: форма, пароль дня и наглость. Пароль охрана бормочет сама, прислушайтесь."
                }[Math.floorMod(p.getRandom().nextInt(4) + (int)Custody.day(p.level().getServer()), 4)] + " Чисто теоретически. А записывать план удобнее на своей койке: нажмите на неё.";
            }
            case 12 -> {
                if (b == 1 && r.account >= 4 && part == P_FREE) {
                    boolean win = p.getRandom().nextInt(100) < 48;
                    r.account += win ? 4 : -4;
                    sound(p, SoundEvents.UI_BUTTON_CLICK.value(), 0.6F, 1.6F);
                    return win ? "Шесть-пять! Твоя взяла. +4 ₭. Ещё?" : "Два-один. Бывает. Мои 4 ₭. Отыграешься?";
                }

                int[] price = {0, 0, 0, 6, 5, 45};
                int[] what = {0, 0, 0, Life.CARDS, Life.PEPPER, Life.UNIFORM};
                if (b >= 3 && b <= 5 && (r.bag & what[b]) == 0 && r.account >= Life.price(r, price[b])) {
                    r.account -= Life.price(r, price[b]);
                    r.bag |= what[b];
                    return b == 5 ? "Размер твой. Надевай у КПП, не раньше. Железная дверь на плацу — нажми на неё. Пароль слушай у охраны!" : b == 4 ? "Под нос собачке — и она забудет, куда бежала." : "Краплёная? Обижаешь. Чуть-чуть.";
                }
            }
            case 13 -> {
                if (b == 1 && r.account >= 10) {
                    r.account -= 10;
                    r.marks |= SAFE;
                    return "По рукам. Кто сунется — скажешь, что под Серым ходишь.";
                }

                if (b == 0 && Life.debugIdle(p)) {
                    Menu.close(p);
                    Life.start(p, LifeFight.punch(p, 13));
                    return null;
                }
            }
            default -> {
                long half = r.termAll / 2L - (r.termAll - r.termLeft);
                return "Осталось " + Crime.left(r.termLeft) + ". Пара рукавиц — минус 20 минут, книга — 40, кухня — 30, зарядка — 20. "
                    + (half > 0L ? "До права на УДО — " + Crime.left(half) + "." : r.goods < 3 ? "Половина прошла: не хватает поощрений, " + r.goods + " из 3." : r.bads > 0 ? "Мешают взыскания." : "Идите к Сурову: всё готово.");
            }
        }

        return null;
    }

    // ------------------------------------------------------------------ для проверки

    /** Проверка: сразу сидит в колонии. */
    public static void debugAdmit(ServerPlayer p, int hours) {
        LawData.Record r = Custody.rec(p);
        r.jailed = true;
        r.stage = LawData.Record.COLONY;
        r.charge = Crime.BREAKING;
        r.termLeft = r.termAll = hours * Crime.HOUR;
        r.day = -1L;
        r.fugitive = false;
        r.shizo = 0L;
        r.bads = 0;
        r.moved = false;
        Life.dress(p, true);
        CLOCK.remove(p.getUUID());
        PERIOD.remove(p.getUUID());
        toBed(p);
        staff(p.level(), p.level().getServer());
    }

    /** Проверка: двойники и те, кто ночью не на своей койке. Пусто — порядок. */
    /** Проверка: охранник сейчас в бараке, у стены ковырять нельзя. */
    public static boolean debugGuard(ServerPlayer p) {
        return guardInside(p.level());
    }

    /** Проверка: кто из заключённых и охраны ночует выше этой высоты, хотя должен быть в подвале. */
    public static String debugAbove(ServerPlayer p, double y) {
        StringBuilder b = new StringBuilder();
        for (OfficerEntity o : p.level().getEntitiesOfClass(OfficerEntity.class, p.getBoundingBox().inflate(140.0), o -> o.slot >= 209 && !o.borrowed && o.getY() > y)) {
            b.append(o.title()).append("; ");
        }

        return b.toString();
    }

    public static String debugNight(ServerPlayer p) {
        StringBuilder b = new StringBuilder();
        Map<Integer, Integer> n = new HashMap<>();
        for (OfficerEntity o : p.level().getEntitiesOfClass(OfficerEntity.class, p.getBoundingBox().inflate(140.0), o -> o.slot >= 200)) {
            n.merge(o.slot, 1, Integer::sum);
            double[] q = local(p.level().getServer(), o.position());
            String at = String.format(java.util.Locale.ROOT, " (%.1f, %.2f, %.1f)", q[0], q[1], q[2]);
            if (o.slot >= 209 && period(p.level().getServer()) == P_NIGHT && !o.borrowed) {
                BlockPos bed = o.getSleepingPos().orElse(null);
                if (bed == null) {
                    b.append(o.title()).append(" не спит, занят ").append(o.act()).append(at).append("; ");
                } else if (Math.hypot(o.getX() - bed.getX() - 0.5, o.getZ() - bed.getZ() - 0.5) > 0.1 || !(p.level().getBlockState(bed).getBlock() instanceof net.minecraft.world.level.block.BedBlock)) {
                    b.append(o.title()).append(" лежит мимо койки").append(at).append("; ");
                }
            }
        }

        n.forEach((k, v) -> {
            if (v > 1) {
                b.append("двойник № ").append(k - 200).append(" ×").append(v).append("; ");
            }
        });
        return b.toString();
    }

    public static String debug(ServerPlayer p) {
        LawData.Record r = Custody.rec(p);
        int n = 0;
        for (int i = 0; i < STAFF.length; i++) {
            n += person(i, p.level()) != null ? 1 : 0;
        }

        return time(p.level().getServer()) + " " + NAMES[period(p.level().getServer())] + ", осталось " + Crime.left(r.termLeft) + ", сшито " + r.sewn + ", счёт " + r.account + ", поощрений " + r.goods + ", взысканий " + r.bads
            + ", подкоп " + r.dug + ", отметки " + Integer.toBinaryString(r.marks) + ", людей " + n + "/" + STAFF.length;
    }
}

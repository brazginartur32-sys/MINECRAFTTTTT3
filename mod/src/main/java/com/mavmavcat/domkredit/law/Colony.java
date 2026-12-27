package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.UtilityService;
import com.mavmavcat.domkredit.bank.Wallet;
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
    private static final int ROLL1 = 1;
    private static final int ROLL2 = 2;
    private static final int MEAL1 = 4;
    private static final int MEAL2 = 8;
    private static final int MEAL3 = 16;
    private static final int NORM = 32;
    private static final int READ = 64;
    private static final int GYM = 128;
    private static final int CALL = 256;
    private static final int WARNED = 512;
    private static final int DUTY = 1024;
    private static final int HEAL = 2048;
    // части дня
    private static final int P_ROLL1 = 0;
    private static final int P_FOOD1 = 1;
    private static final int P_WORK1 = 2;
    private static final int P_FOOD2 = 3;
    private static final int P_WORK2 = 4;
    private static final int P_ROLL2 = 5;
    private static final int P_FOOD3 = 6;
    private static final int P_FREE = 7;
    private static final int P_NIGHT = 8;
    private static final long[] ENDS = {1000, 2000, 6000, 7000, 10000, 11000, 12000, 16000, 24000};
    private static final String[] NAMES = {"подъём и проверка", "завтрак", "работа", "обед", "работа", "вечерняя проверка", "ужин", "личное время", "отбой"};
    private static final int QUOTA = 4;
    private static final int MOST = 10;
    private static final int PAY = 4;
    private static final int SPOON = 15;
    private static final Map<UUID, Long> CLOCK = new HashMap<>();
    private static final Map<UUID, Integer> PERIOD = new HashMap<>();
    /** Швейный цех: 0 — пусто, 1 — ткань, 2 — готово; сколько стежков и на какой машинке. */
    private static final Map<UUID, int[]> SEW = new HashMap<>();
    private static final Map<UUID, Integer> LATE = new HashMap<>();
    private static final Map<UUID, Long> TAP = new HashMap<>();
    private static final Map<UUID, Integer> THUMB = new HashMap<>();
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
        {OfficerEntity.INMATE, 10, "Дед Михалыч", 53, 1, 38, Direction.WEST},
        {OfficerEntity.INMATE, 10, "Лёха Швырь", 66, 1, 52, Direction.SOUTH},
        {OfficerEntity.INMATE, 10, "Профессор", 49, 1, 54, Direction.EAST},
        {OfficerEntity.INMATE, 10, "Толик Кекс", 55, 1, 31, Direction.NORTH},
        {OfficerEntity.INMATE, 10, "Серый", 72, 1, 52, Direction.SOUTH},
        {OfficerEntity.INMATE, 10, "Бухгалтер Аркадий", 47, 1, 38, Direction.EAST}
    };
    private static final int[][] ROUND_DAY = {{61, 1, 30}, {61, 1, 47}, {80, 1, 47}, {80, 1, 33}};
    /** Ночью инспектор заходит в барак. */
    private static final int[][] ROUND_NIGHT = {{61, 1, 33}, {50, 1, 33}, {50, 1, 36}, {45, 1, 38}, {45, 1, 43}, {55, 1, 43}, {50, 1, 36}, {50, 1, 32}, {61, 1, 33}, {81, 1, 33}};

    private Colony() {
    }

    public static void reset() {
        CLOCK.clear();
        PERIOD.clear();
        SEW.clear();
        LATE.clear();
        TAP.clear();
        THUMB.clear();
        java.util.Arrays.fill(STAFF, null);
        patrolStep = 0;
        patrolWait = 0;
        empty = 0;
    }

    private static Vec3 at(MinecraftServer server, double u, double y, double t) {
        return Campus.at(server, u, y, t);
    }

    private static BlockPos post(MinecraftServer server, int u, int y, int t) {
        return BlockPos.containing(at(server, u + 0.5, y, t + 0.5));
    }

    private static long clock(MinecraftServer server) {
        return Math.floorMod(BankService.now(server), 24000L);
    }

    private static int period(MinecraftServer server) {
        long t = clock(server);
        int i = 0;
        while (t >= ENDS[i]) {
            i++;
        }

        return i;
    }

    private static String time(MinecraftServer server) {
        long t = (clock(server) + 6000L) % 24000L;
        return String.format(Locale.ROOT, "%02d:%02d", t / 1000L, t % 1000L * 60L / 1000L / 5L * 5L);
    }

    private static double[] local(ServerPlayer p) {
        LawData d = LawData.get(p.level().getServer());
        return new double[]{p.getX() - d.cx, p.getY() - d.cy, p.getZ() - d.cz};
    }

    private static boolean box(double[] q, int x1, int z1, int x2, int z2) {
        return q[0] >= x1 && q[0] < x2 + 1 && q[2] >= z1 && q[2] < z2 + 1;
    }

    private static boolean inBarrack(ServerPlayer p) {
        return box(local(p), 42, 35, 58, 45);
    }

    private static void sound(ServerPlayer p, SoundEvent s, float volume, float pitch) {
        p.level().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, volume, pitch);
    }

    private static void info(ServerPlayer p, String text, ChatFormatting color) {
        p.displayClientMessage(Component.literal(text).withStyle(color), true);
    }

    private static void tell(ServerPlayer p, String text) {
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
            LawService.serve(s.p, r.charge);
            LawService.takePhones(s.p);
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
        s.pause(50);
        s.run(() -> s.sound(SoundEvents.CHAIN_BREAK, 1.0F, 1.5F));
        s.walk(() -> List.of(at(s.server, 67.5, 1, 16.0), at(s.server, 67.5, 1, 18.5), at(s.server, 67.5, 1, 21.0)), 0.18);
        s.run(() -> {
            s.loose(at(s.server, 67.5, 1, 21.0));
            Scene.title(s.p, Component.literal("КОЛОНИЯ № 7").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("Срок — " + Crime.hoursText(r.termAll / Crime.HOUR) + " игрового времени"), 70);
            tell(s.p, "Живём по распорядку: проверки в 6 и 16 на плацу, еда в 7, 12 и 17, работа в швейном цехе с 8. Ночью — в бараке, можно лечь и проспать до утра.");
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
        Vec3 v = cell ? at(server, CampusPlan.SHIZO[0][0] + 0.5, 1, CampusPlan.SHIZO[0][2] + 0.5) : at(server, 45.5, 1, 37.5);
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
            freeze(server, p.getUUID(), gone);
            r.termLeft -= gone;
            if (r.shizo > 0L) {
                r.shizo -= gone;
                if (r.shizo <= 0L) {
                    r.shizo = 0L;
                    r.bads = 0;
                    toBed(p);
                    tell(p, "ШИЗО позади. Взыскания сняты, начните с чистого листа.");
                }
            }

            Custody.dirty(p);
        }

        staff(p.level(), server);
        double[] q = local(p);
        if (p.level() != server.overworld() || !box(q, 39, 13, 96, 61) || q[1] < -2.0 || q[1] > 6.0) {
            toBed(p);
        }

        if (r.termLeft <= 0L) {
            release(p, r, "Срок отбыт — вы свободны! Телефон и заработанное вернули, автобус довёз до города.", "вышел из колонии, срок отбыт");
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
        if (r.shizo > 0L) {
            if (!box(q, 89, 35, 95, 38)) {
                toBed(p);
            }

            what = "ШИЗО ещё " + Crime.left(r.shizo);
        } else {
            what = NAMES[part];
            duty(p, r, part, q);
        }

        Custody.bar(
            p, time(server) + " · " + what + " · до свободы " + Crime.left(r.termLeft), 1.0F - (float)Math.max(0L, r.termLeft) / Math.max(1L, r.termAll),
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
        Custody.dirty(p);
    }

    private static void turn(ServerPlayer p, LawData.Record r, int was, int part) {
        if (r.shizo > 0L) {
            return;
        }

        if (was == P_ROLL1 && part == P_FOOD1 && (r.marks & ROLL1) == 0 || was == P_ROLL2 && part == P_FOOD3 && (r.marks & ROLL2) == 0) {
            bad(p, r, "не пришёл на проверку");
        }

        String say = switch (part) {
            case P_ROLL1 -> "Подъём! Все на плац, на проверку.";
            case P_FOOD1 -> "Завтрак. Столовая открыта.";
            case P_WORK1 -> "Работа: швейный цех, норма — " + QUOTA + " пары рукавиц.";
            case P_FOOD2 -> "Обед.";
            case P_WORK2 -> "Работа продолжается.";
            case P_ROLL2 -> "Вечерняя проверка. На плац!";
            case P_FOOD3 -> "Ужин.";
            case P_FREE -> "Личное время: библиотека, спортгородок, ларёк, таксофон.";
            default -> "Отбой! Все в барак. На своей койке можно проспать до утра.";
        };
        tell(p, time(p.level().getServer()) + " — " + say);
        sound(p, SoundEvents.BELL_BLOCK, 1.0F, part == P_NIGHT ? 0.7F : 1.2F);
    }

    private static int meal(int part) {
        return part == P_FOOD1 ? MEAL1 : part == P_FOOD2 ? MEAL2 : part == P_FOOD3 ? MEAL3 : 0;
    }

    /** Куда сейчас надо и сделано ли. */
    private static void duty(ServerPlayer p, LawData.Record r, int part, double[] q) {
        MinecraftServer server = p.level().getServer();
        if (part == P_ROLL1 || part == P_ROLL2) {
            int bit = part == P_ROLL1 ? ROLL1 : ROLL2;
            if ((r.marks & bit) == 0) {
                if (Math.hypot(q[0] - CampusPlan.LINE[0] - 0.5, q[2] - CampusPlan.LINE[2] - 0.5) < 3.0) {
                    r.marks |= bit;
                    Custody.dirty(p);
                    OfficerEntity o = person(8, p.level());
                    if (o != null) {
                        o.sayTo(p, p.getName().getString() + "! — Здесь! Отметил.");
                    }

                    sound(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.2F);
                } else {
                    guide(p, CampusPlan.LINE[0] + 0.5, CampusPlan.LINE[2] + 0.5, "Плац, проверка");
                }
            }
        } else if (meal(part) != 0) {
            if ((r.marks & meal(part)) == 0) {
                guide(p, 69.5, 41.5, "Столовая");
            }
        } else if (part == P_WORK1 || part == P_WORK2) {
            if (r.sewn < QUOTA) {
                int[] w = SEW.getOrDefault(p.getUUID(), new int[3]);
                if (w[0] == 0) {
                    guide(p, 94.4, 21.5, "Взять ткань (" + r.sewn + "/" + QUOTA + ")");
                } else if (w[0] == 1) {
                    guide(p, 89.5, 21.6, "Прошить на машинке");
                } else {
                    guide(p, 94.4, 27.5, "Сдать рукавицы");
                }
            }
        } else if (part == P_NIGHT) {
            if (!inBarrack(p)) {
                guide(p, 50.5, 36.5, "Барак, отбой");
                int late = LATE.merge(p.getUUID(), 1, Integer::sum);
                if (late == 16) {
                    tell(p, "После отбоя по территории не гуляют. Живо в барак!");
                } else if (late >= 40) {
                    LATE.remove(p.getUUID());
                    toBed(p);
                    bad(p, r, "гулял после отбоя");
                }
            } else {
                LATE.remove(p.getUUID());
            }
        }
    }

    private static void guide(ServerPlayer p, double u, double t, String what) {
        Vec3 v = at(p.level().getServer(), u, 1, t);
        if (Math.hypot(v.x - p.getX(), v.z - p.getZ()) > 3.0) {
            Guide.point(p, v.x, v.y, v.z, what);
        }
    }

    /** Кредиты и коммуналка на время колонии стоят на месте. */
    private static void freeze(MinecraftServer server, UUID who, long gone) {
        BankData bank = BankData.get(server);
        for (BankData.Loan l : bank.loans) {
            if (who.equals(l.owner) && !l.closed) {
                l.nextDue += gone;
            }
        }

        UtilityService.postpone(server, who, gone);
        bank.setDirty();
    }

    private static void bad(ServerPlayer p, LawData.Record r, String why) {
        r.bads++;
        Custody.dirty(p);
        tell(p, "Взыскание: " + why + " (" + r.bads + " из 3).");
        sound(p, SoundEvents.VILLAGER_NO, 1.0F, 0.7F);
        if (r.bads >= 3) {
            shizo(p, r, 2);
        }
    }

    private static void shizo(ServerPlayer p, LawData.Record r, int hours) {
        r.shizo = hours * Crime.HOUR;
        SEW.remove(p.getUUID());
        Custody.dirty(p);
        toBed(p);
        Scene.title(p, Component.literal("ШИЗО").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal(Crime.hoursText(hours) + " в одиночке"), 50);
        tell(p, "Штрафной изолятор на " + Crime.hoursText(hours) + ". Подумайте о жизни.");
    }

    private static void good(ServerPlayer p, LawData.Record r, String why) {
        r.goods++;
        Custody.dirty(p);
        tell(p, "Поощрение: " + why + ". Всего поощрений: " + r.goods + ".");
        sound(p, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.4F);
    }

    private static void less(ServerPlayer p, LawData.Record r, int minutes) {
        r.termLeft = Math.max(1L, r.termLeft - minutes * Crime.HOUR / 60L);
        Custody.dirty(p);
    }

    // ------------------------------------------------------------------ свобода

    private static void release(ServerPlayer p, LawData.Record r, String text, String note) {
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

    private static void forget(UUID who) {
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
        if (r.shizo > 0L) {
            info(p, "В одиночке только стены и капающий кран.", ChatFormatting.GRAY);
        } else if (st.getBlock() instanceof BedBlock) {
            bed(p, r, part, t == CampusPlan.BED[2] && u <= CampusPlan.BED[0]);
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
        } else if (u >= 45 && u <= 57 && t >= 51 && t <= 59 && (st.is(Blocks.LECTERN) || st.is(Blocks.BOOKSHELF) || st.is(Blocks.CHISELED_BOOKSHELF))) {
            read(p, r, part);
        } else if (t >= 50 && t <= 60 && u >= 63 && u <= 79 && (st.is(Blocks.TARGET) || st.is(Blocks.ANVIL) || st.is(Blocks.IRON_BARS) || st.is(Blocks.OAK_FENCE))) {
            gym(p, r, part, st);
        }

        return InteractionResult.FAIL;
    }

    private static void bed(ServerPlayer p, LawData.Record r, int part, boolean own) {
        if (!own) {
            info(p, "Койка занята. Ваша — голубая, у входа слева.", ChatFormatting.YELLOW);
        } else if (part != P_NIGHT) {
            info(p, "Днём лежать не положено: отбой в 22:00.", ChatFormatting.YELLOW);
        } else {
            MinecraftServer server = p.level().getServer();
            if (server.getPlayerList().getPlayerCount() > 1) {
                info(p, "Вы задремали. Соседи по серверу не спят, так что утро придёт само.", ChatFormatting.GRAY);
                return;
            }

            Scene s = new Scene(p, "сон");
            s.run(() -> {
                s.fade("Отбой. Снится дом без кредита…");
                s.sound(SoundEvents.WOOL_PLACE, 1.0F, 0.8F);
            }).pause(50);
            s.run(() -> {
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
            String[] books = {
                "«Как взять кредит и не сесть» — глава вторая вырвана.", "«Преступление и рассрочка». Герой мучился 24 платежа.", "«Граф Монте-Кредо»: подкоп описан подозрительно подробно.",
                "«Уголовный кодекс для чайников» — вовремя, ничего не скажешь.", "«Война и мэр», том третий, без конца."
            };
            tell(p, "Прочитано: " + books[p.getRandom().nextInt(books.length)] + " Срок −40 минут.");
            sound(p, SoundEvents.BOOK_PAGE_TURN, 1.0F, 1.0F);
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
            switch (p.getRandom().nextInt(4)) {
                case 0 -> {
                    tell(p, "Мама: «Сынок, доченька, кто там — ты ел? Передала пирожки, половину съела проверка».");
                    BankService.give(p, new ItemStack(Items.PUMPKIN_PIE, 2));
                }
                case 1 -> {
                    tell(p, "Сосед: «Дом стоит, цветы полил. Кот теперь мой, он сам так решил». Прислал печенье.");
                    BankService.give(p, new ItemStack(Items.COOKIE, 4));
                }
                case 2 -> {
                    tell(p, "Банк: «Ваш кредит заморожен до освобождения. Мы очень скучаем. Очень». На счёт упало 6 ₭ — ошиблись, наверное.");
                    r.account += 6;
                }
                default -> {
                    tell(p, "Адвокат: «Работайте, не хамите — и просите УДО, как пройдёт половина». Передал чай.");
                    BankService.give(p, new ItemStack(Items.HONEY_BOTTLE));
                }
            }
        }
    }

    // ------------------------------------------------------------------ подкоп

    private static boolean guardInside(ServerLevel level) {
        OfficerEntity o = person(8, level);
        if (o == null) {
            return false;
        }

        LawData d = LawData.get(level.getServer());
        double u = o.getX() - d.cx;
        double t = o.getZ() - d.cz;
        return u >= 41 && u < 60 && t >= 34 && t < 47;
    }

    private static void dig(ServerPlayer p, LawData.Record r, int part) {
        if (r.dug >= 100) {
            if (part != P_NIGHT) {
                info(p, "Днём в лаз не полезешь: увидят.", ChatFormatting.YELLOW);
            } else {
                crawl(p, r);
            }
        } else if (!r.spoon) {
            info(p, "Кладка тут трухлявая… Поковырять бы чем-нибудь.", ChatFormatting.GRAY);
        } else if (part != P_NIGHT) {
            info(p, "Не сейчас. После отбоя.", ChatFormatting.YELLOW);
        } else if (guardInside(p.level())) {
            r.spoon = false;
            r.dug = Math.max(0, r.dug - 40);
            tell(p, "Инспектор Кабан: «А что это мы тут ковыряем?» Ложку отобрали, дыру замазали.");
            shizo(p, r, 4);
        } else {
            r.dug = Math.min(100, r.dug + 4);
            Custody.dirty(p);
            sound(p, SoundEvents.GRAVEL_HIT, 0.5F, 0.8F + p.getRandom().nextFloat() * 0.3F);
            info(p, r.dug >= 100 ? "Лаз готов. Ещё нажатие — и вы на воле…" : "Подкоп: " + r.dug + " % · слушайте шаги за дверью", r.dug >= 100 ? ChatFormatting.GREEN : ChatFormatting.AQUA);
        }
    }

    private static void crawl(ServerPlayer p, LawData.Record r) {
        MinecraftServer server = p.level().getServer();
        Scene s = new Scene(p, "побег");
        s.run(() -> {
            s.fade("Ползком, на ощупь, в темноте…");
            s.sound(SoundEvents.GRAVEL_STEP, 1.0F, 0.7F);
            Custody.bar(s.p, null, 0.0F, null);
        }).pause(60);
        s.run(() -> {
            s.end();
            forget(s.who);
            r.jailed = false;
            r.stage = LawData.Record.FREE;
            r.fugitive = true;
            r.dug = 0;
            r.spoon = false;
            r.account = 0;
            r.note(Custody.day(server), "побег из колонии");
            Vec3 v = at(server, 33.5, 1, 44.5);
            s.p.teleportTo(server.overworld(), v.x, v.y, v.z, java.util.Set.of(), 180.0F, 0.0F, true);
            LawService.hunted(s.p);
            Custody.dirty(s.p);
            s.show();
            Scene.title(s.p, Component.literal("ПОБЕГ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("Бегите к дороге и присядьте — поймаете попутку"), 80);
            for (int i = 0; i < 3; i++) {
                server.overworld().playSound(null, s.p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 3.0F, 0.6F + i * 0.3F);
            }
        });
        Custody.start(p, s);
    }

    /** Беглец у дороги голосует: присел на три секунды — попутка довезёт до города. */
    static void runaway(ServerPlayer p, LawData.Record r) {
        MinecraftServer server = p.level().getServer();
        if (!Campus.ready(server) || p.level() != server.overworld()) {
            return;
        }

        double[] q = local(p);
        if (q[0] < -250 || q[0] > 350 || q[2] < -250 || q[2] > 320) {
            return;
        }

        boolean road = box(q, 0, 0, CampusPlan.W, 11);
        if (!road) {
            guide(p, 34.5, 5.5, "Дорога: попутка до города");
            THUMB.remove(p.getUUID());
        } else if (!p.isCrouching()) {
            info(p, "Присядьте у дороги и подождите — кто-нибудь подберёт.", ChatFormatting.GOLD);
            THUMB.remove(p.getUUID());
        } else if (THUMB.merge(p.getUUID(), 1, Integer::sum) >= 4) {
            THUMB.remove(p.getUUID());
            Scene s = new Scene(p, "попутка");
            s.run(() -> s.fade("Попутный грузовик с картошкой…")).pause(46);
            s.run(() -> {
                s.end();
                BlockPos back = LawService.home(s.p);
                s.p.teleportTo(server.overworld(), back.getX() + 0.5, back.getY(), back.getZ() + 0.5, java.util.Set.of(), 0.0F, 0.0F, true);
                if (r.phones > 0) {
                    BankService.give(s.p, new ItemStack(ModItems.PHONE, r.phones));
                    r.phones = 0;
                }

                Custody.dirty(s.p);
                tell(s.p, "Водитель: «Я вас не видел. Телефон ваш, кстати, на складе прихватил, дружок просил». Вас всё ещё ищут!");
                s.show();
            });
            Custody.start(p, s);
        } else {
            info(p, "Голосуете… фары вдалеке.", ChatFormatting.GOLD);
        }
    }

    // ------------------------------------------------------------------ люди

    private static OfficerEntity person(int i, ServerLevel level) {
        return STAFF[i] != null && level.getEntity(STAFF[i]) instanceof OfficerEntity o && o.isAlive() ? o : null;
    }

    private static void staff(ServerLevel level, MinecraftServer server) {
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
                level.addFreshEntity(o);
                STAFF[i] = o.getUUID();
            }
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

        int part = period(server);
        for (int k = 0; k < 6; k++) {
            OfficerEntity o = person(9 + k, level);
            if (o != null) {
                inmate(server, o, k, part);
            }
        }

        patrol(server, level, part);
    }

    private static void inmate(MinecraftServer server, OfficerEntity o, int k, int part) {
        int[] to;
        Direction face;
        if (part == P_ROLL1 || part == P_ROLL2) {
            int[] xs = {65, 67, 72, 74, 76, 69};
            to = new int[]{xs[k], 1, 26};
            face = Direction.NORTH;
        } else if (meal(part) != 0) {
            to = k < 3 ? new int[]{64 + k * 2, 1, k % 2 == 0 ? 36 : 40} : new int[]{73 + (k - 3) * 2, 1, k % 2 == 0 ? 36 : 40};
            face = k % 2 == 0 ? Direction.SOUTH : Direction.NORTH;
        } else if (part == P_WORK1 || part == P_WORK2) {
            // Дед Михалыч метёт плац, остальные шьют
            to = k == 0 ? new int[]{66, 1, 29} : new int[]{85 + (k - 1) % 3 * 4, 1, k < 4 ? 21 : 27};
            face = k == 0 ? Direction.WEST : k < 4 ? Direction.NORTH : Direction.SOUTH;
        } else if (part == P_NIGHT) {
            int z = 36 + (k < 4 ? k + 1 : k - 4) * 2;
            boolean west = k < 4;
            to = new int[]{west ? 44 : 56, 1, z};
            face = west ? Direction.WEST : Direction.EAST;
            BlockPos bed = post(server, west ? 42 : 58, 1, z);
            if (o.there() && !o.isSleeping() && o.level().getBlockState(bed).getBlock() instanceof BedBlock) {
                o.startSleeping(bed);
            }
        } else {
            to = new int[]{(Integer)PEOPLE[9 + k][3], 1, (Integer)PEOPLE[9 + k][5]};
            face = (Direction)PEOPLE[9 + k][6];
        }

        if (part != P_NIGHT && o.isSleeping()) {
            o.stopSleeping();
        }

        if (!o.isSleeping()) {
            o.send(post(server, to[0], to[1], to[2]), face.toYRot(), 0.8);
        }
    }

    private static void patrol(MinecraftServer server, ServerLevel level, int part) {
        OfficerEntity o = person(8, level);
        if (o == null) {
            return;
        }

        if (part == P_ROLL1 || part == P_ROLL2) {
            o.send(post(server, 70, 1, 22), Direction.SOUTH.toYRot(), 1.0);
            patrolStep = 0;
            return;
        }

        boolean night = part == P_NIGHT;
        int[][] round = night ? ROUND_NIGHT : ROUND_DAY;
        patrolStep %= round.length;
        int[] to = round[patrolStep];
        o.send(post(server, to[0], to[1], to[2]), 0.0F, 0.85);
        if (o.there()) {
            // у дверей барака постоит подольше: есть время вернуться в койку
            int stay = night && patrolStep == 1 ? 5 : night && patrolStep == round.length - 1 ? 22 : 3;
            if (++patrolWait >= stay) {
                patrolWait = 0;
                patrolStep++;
            } else if (night && patrolStep == 1 && patrolWait == 1) {
                for (ServerPlayer p : level.players()) {
                    LawData.Record r = LawData.get(server).records.get(p.getUUID());
                    if (r != null && r.stage == LawData.Record.COLONY && r.spoon && r.shizo <= 0L) {
                        info(p, "Шаги за дверью! Инспектор идёт…", ChatFormatting.RED);
                        level.playSound(null, p.blockPosition(), SoundEvents.STONE_STEP, SoundSource.BLOCKS, 1.0F, 0.7F);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ разговоры

    private static int index(OfficerEntity npc) {
        return npc.slot - 200;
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
            default -> m.line(new String[]{"Не положено.", "Проходим, не задерживаемся.", "До проверки ещё есть время. Займитесь делом.", "На вышке не разговаривают. Но погода хорошая."}[Math.floorMod(npc.slot + part, 4)]).leave("Ясно");
        }

        return m;
    }

    private static void talk(ServerPlayer p, LawData.Record r, Menu m, int i, int part) {
        switch (i) {
            case 9 -> {
                m.line(r.spoon ? "Стенка за твоей койкой — моей ещё молодости. Копай ночью, слушай шаги." : "Я тут с тех пор, как кредит ещё был под три процента…");
                m.item(1, 0, r.spoon ? "Ложка уже у вас" : "Купить ложку — " + SPOON + " ₭", "«Кашу есть», — подмигивает дед.", !r.spoon && r.account >= SPOON);
            }
            case 12 -> {
                m.line("Кости, орёл-решка, спор — выбирай. Я честный. Сижу за мошенничество.");
                m.item(1, 1, "Сыграть в кости на 4 ₭", "Шанс — половина. Если Толик не мухлюет.", r.account >= 4 && part == P_FREE);
            }
            case 10 -> m.line("Сто отжиманий — и никакой тоски. Ну, почти.").leave("Уважаю");
            case 11 -> m.line("Молодой человек, прочтите «Графа Монте-Кредо». Там прекрасная глава о кладке. Западная стена барака, знаете ли, тоже старая.").leave("Интересно…");
            case 13 -> m.line("Чего смотришь? …Ладно, смотри. Скучно.").leave("Отойти");
            default -> m.line("Дебет с кредитом не сошёлся на одну тысячу кредо. Они почему-то нашлись у меня.").leave("Бывает");
        }
    }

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
            double chance = 0.25 + (r.lawyer > 0 ? 0.3 : 0.0) + Math.min(0.3, r.goods * 0.1) - r.bads * 0.1;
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

        r.marks |= DUTY;
        less(p, r, 30);
        BankService.give(p, new ItemStack(Items.BAKED_POTATO, 2));
        return "Молодец! Тридцать минут скостим, и картошки возьми.";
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

    private static String medic(ServerPlayer p, LawData.Record r, int b) {
        if (b == 0) {
            if ((r.marks & HEAL) != 0) {
                return "Зелёнка кончилась.";
            }

            r.marks |= HEAL;
            p.heal(p.getMaxHealth());
            return "До свадьбы заживёт. До УДО — точно.";
        }

        if (p.getHealth() < p.getMaxHealth() * 0.7F || p.getRandom().nextInt(4) == 0) {
            r.marks |= ROLL1 | ROLL2;
            return "Ладно, бледный вы какой-то. На проверки сегодня можно не ходить.";
        }

        return "Симулянт. Приседания три раза в день после еды.";
    }

    private static String inmate(ServerPlayer p, LawData.Record r, int i, int b, int part) {
        if (i == 9 && b == 0) {
            if (r.spoon || r.account < SPOON) {
                return "Нет денег — нет ложки.";
            }

            r.account -= SPOON;
            r.spoon = true;
            return "Держи. Стенка слева от твоей койки, ночью. Меня ты не знаешь.";
        } else if (i == 12 && b == 1 && r.account >= 4 && part == P_FREE) {
            boolean win = p.getRandom().nextInt(100) < 48;
            r.account += win ? 4 : -4;
            sound(p, SoundEvents.UI_BUTTON_CLICK.value(), 0.6F, 1.6F);
            return win ? "Шесть-пять! Твоя взяла. +4 ₭. Ещё?" : "Два-один. Бывает. Мои 4 ₭. Отыграешься?";
        }

        return null;
    }

    // ------------------------------------------------------------------ для проверки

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

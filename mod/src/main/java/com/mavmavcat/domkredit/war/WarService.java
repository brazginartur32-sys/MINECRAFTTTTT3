package com.mavmavcat.domkredit.war;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.road.RoadService;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.grid.GridService;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.net.SkyPayload;
import com.mavmavcat.domkredit.rail.CityFront;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mavmavcat.domkredit.rail.RailConfig;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailRoad;
import com.mavmavcat.domkredit.rail.RailService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Война Кредитограда и Штайнбурга: ссора → войска у границы → ультиматум → налёты волнами → перемирие. Сервер решает, что, куда и
 * когда полетит и собьют ли; само полотно неба (модели, звук, взрыв) рисует клиент по тем же формулам (Flight).
 */
public final class WarService {
    public static final String HOME = "Кредитоград";
    public static final int IGLA_PRICE = 120;
    private static final int REACH = 720;

    /** Что сейчас в воздухе. */
    private static final List<Flight> FLIGHTS = new ArrayList<>();
    private static final Map<Integer, Targets.Target> AIM = new HashMap<>();
    private static final Map<Integer, UUID> KILLER = new HashMap<>();
    private static final List<Launch> QUEUE = new ArrayList<>();
    /** Тревога по сторонам: 0 — Кредитоград, 1 — Штайнбург. */
    private static final long[] ALERT = new long[2];
    private static final boolean[] ON = new boolean[2];
    private static final String[] TEXT = new String[]{"", ""};
    private static final int[] WAVE_SHOT = new int[2];
    private static final int[] WAVE_HIT = new int[2];
    private static final Map<UUID, long[]> GUIDES = new HashMap<>();
    /** Тревога держится хотя бы до этого времени, даже если в небе пусто (взлёт ракетоносца). */
    private static final long[] HOLD = new long[2];
    /** Небо пока чистое, а отбоя нет: следующая волна ещё в пути. */
    private static final boolean[] PAUSE = new boolean[2];
    private static final List<Note> NOTES = new ArrayList<>();
    private static final List<Reply> REPLIES = new ArrayList<>();
    /** Бой в небе: когда начался (−1 — тихо), сколько ответных ударов в нём было и выдохлись ли обе стороны. */
    private static long battle = -1L;
    private static int volleys;
    private static boolean spent;
    /** Дольше этого обмен ударами не длится: пусковым нужна перезарядка. */
    static final long BATTLE = 4400L;
    /** О какой волне уже предупредили жёлтым уровнем. */
    private static long hinted;
    private static int nextId = 1;
    private static boolean dirty;
    /** Игровые часы секунду назад: прыгнули — значит, ночь проспали. */
    private static long clock = -1L;
    /** Автотест: наблюдатели считаются игроками, ПВО не вмешивается. */
    public static boolean testing;
    /** Проверка без игроков: война идёт и на пустом сервере. */
    public static boolean alone;
    public static boolean noDefence;

    /** over — дом, над которым пройдёт путь (или null). */
    private record Launch(long at, Kind kind, Targets.Target target, double angle, double[] over, float power) {
    }

    /** Сменить надпись тревоги и написать в канал, когда начнётся очередная волна. */
    private record Note(long at, int side, String head, String post) {
    }

    /** Ответный удар: когда, по кому и насколько сильно (0 — обычный налёт, 1 — поднять спящих). */
    private record Reply(long at, int side, int mode) {
    }

    /** Одна волна налёта: что летит и через сколько тактов после предыдущей. */
    private record Echelon(long pause, List<Kind> kinds) {
    }

    private WarService() {
    }

    public static void onStop() {
        FLIGHTS.clear();
        AIM.clear();
        KILLER.clear();
        QUEUE.clear();
        NOTES.clear();
        REPLIES.clear();
        GUIDES.clear();
        Reports.reset();
        Hours.reset();
        clock = -1L;
        for (int i = 0; i < 2; i++) {
            ALERT[i] = 0L;
            HOLD[i] = 0L;
            PAUSE[i] = false;
            ON[i] = false;
            TEXT[i] = "";
            WAVE_SHOT[i] = 0;
            WAVE_HIT[i] = 0;
        }

        nextId = 1;
        WarBorder.reset();
    }

    public static String foreign() {
        return RailConfig.get().foreignCity;
    }

    private static String side(int s) {
        return s == 0 ? HOME : foreign();
    }

    public static int phase(MinecraftServer server) {
        return WarData.get(server).phase;
    }

    /** Граница закрыта для туристов и поездов. */
    public static boolean closed(MinecraftServer server) {
        int p = phase(server);
        return p == WarData.WAR || p == WarData.ULTIMATUM;
    }

    /** Сейчас тревога там, где игрок. */
    public static boolean alert(ServerPlayer p) {
        return p.level() == p.level().getServer().overworld() && ON[Country.foreignAt(p.getX(), p.getZ()) ? 1 : 0];
    }

    public static boolean alert(boolean foreign) {
        return ON[foreign ? 1 : 0];
    }

    /** В Штайнбурге нет света: попали в Штадтверке. */
    public static boolean cityDark(MinecraftServer server) {
        return WarData.get(server).cityDark > BankService.now(server);
    }

    /** Тревогу держат, пока люди не дошли до укрытия: отбой не раньше чем через ticks. */
    public static void hold(ServerLevel level, boolean foreign, long ticks) {
        int s = foreign ? 1 : 0;
        if (ON[s]) {
            HOLD[s] = Math.max(HOLD[s], level.getGameTime() + ticks);
        }
    }

    /** Здание разбито по-настоящему: осколок в стене не в счёт. */
    public static boolean ruined(ServerLevel level, int x0, int z0, int x1, int z1) {
        for (Scar s : WarData.get(level.getServer()).scars) {
            if (s.r >= 2.0 && s.over(x0, z0, x1, z1)) {
                return true;
            }
        }

        return false;
    }

    /** Разрушения здесь ещё не заделаны. */
    public static boolean scarred(ServerLevel level, int x0, int z0, int x1, int z1) {
        if (level != level.getServer().overworld()) {
            return false;
        }

        WarData d = WarData.get(level.getServer());
        return !d.scars.isEmpty() && Scars.over(d, x0, z0, x1, z1);
    }

    public static boolean scarred(MinecraftServer server, BankData.OwnedHouse h) {
        if (!h.dimension.equals("minecraft:overworld") || WarData.get(server).scars.isEmpty()) {
            return false;
        }

        BoundingBox b = BuildManager.bounds(BuildManager.blueprintOf(server.overworld(), h), h.origin, h.rotation);
        return scarred(server.overworld(), b.minX(), b.minZ(), b.maxX(), b.maxZ());
    }

    /** Здесь начинается большая стройка: сперва вернуть всё, как было до обстрела. */
    public static void settle(ServerLevel level, int x0, int z0, int x1, int z1) {
        if (level == level.getServer().overworld()) {
            WarData d = WarData.get(level.getServer());
            if (!d.scars.isEmpty()) {
                Scars.settle(level, d, x0, z0, x1, z1);
            }
        }
    }

    /** Налёт на колонию: настоящая цель, и ПВО может её сбить. Через сколько тактов долетит. */
    public static int colony(ServerLevel level, int x, int y, int z, String where, boolean surely) {
        Kind[] with = {Kind.SHAHED, Kind.JET, Kind.JET, Kind.CRUISE, Kind.CRUISE};
        Kind k = with[level.getRandom().nextInt(with.length)];
        long now = level.getGameTime();
        boolean was = noDefence;
        noDefence |= surely;
        launch(level.getServer(), level, WarData.get(level.getServer()), new Launch(now, k, new Targets.Target(Scar.COLONY, x, y, z, false, where, false), (level.getRandom().nextDouble() - 0.5) * 0.9, null, 1.0F), now);
        noDefence = was;
        return (int)Flight.duration(k, distance(k)) + 10;
    }

    /** Поблизости разбомбили вышку, и её ещё чинят. */
    public static boolean towerDown(MinecraftServer server, double x, double z, double r) {
        for (Scar q : WarData.get(server).scars) {
            if (q.kind == Scar.TOWER && Math.hypot(q.x - x, q.z - z) < r) {
                return true;
            }
        }

        return false;
    }

    /** Рабочему с кирпичами в руке. null — обычный разговор. */
    public static String help(ServerPlayer p, OfficerEntity npc) {
        return Scars.help(p, npc);
    }

    /** Чего ещё не достроили: пока дороги, метро и электричка не готовы на сто процентов, войны не бывает. null — всё готово. */
    public static String missing(MinecraftServer server) {
        if (testing || alone) {
            return null;
        }

        int[] q = ready(server);
        if (q[0] < 100 || q[1] < 100 || q[2] < 100) {
            return "дороги " + q[0] + " %, метро " + q[1] + " %, электричка " + q[2] + " %";
        }

        return RailService.line() == null || CityFront.center() == null ? "Штайнбурга в этом мире нет — воевать не с кем" : null;
    }

    private static int[] ready(MinecraftServer server) {
        return new int[]{
            RoadService.progress(server), MetroService.finished(server) ? 100 : Math.min(99, MetroService.progress(server)), RailService.finished(server) ? 100 : Math.min(99, RailService.progress(server))
        };
    }

    // ------------------------------------------------------------------ такт

    public static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        WarData d = WarData.get(server);
        long now = level.getGameTime();
        if (server.getTickCount() % 20 == 3) {
            phases(server, level, d);
            guides(server);
        }

        launches(server, level, d, now);
        replies(server, d, now);
        flights(server, level, d, now);
        Reports.tick(server, now);
        alerts(server, d, now);
        Hours.tick(server);
        Scars.tick(server, level, d);
        WarBorder.tick(server, level, d);
        boolean live = !FLIGHTS.isEmpty() || ON[0] || ON[1];
        if (dirty || live && server.getTickCount() % 60 == 0) {
            dirty = false;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                send(p);
            }
        }
    }

    public static void join(ServerPlayer p) {
        if (!FLIGHTS.isEmpty() || ON[0] || ON[1]) {
            send(p);
        }
    }

    static void send(ServerPlayer p) {
        ServerLevel over = p.level().getServer().overworld();
        long now = over.getGameTime();
        if (p.level() != over) {
            ServerPlayNetworking.send(p, new SkyPayload(0, "", 0L, List.of()));
            return;
        }

        int s = Country.foreignAt(p.getX(), p.getZ()) ? 1 : 0;
        List<Flight> l = new ArrayList<>();
        long eta = 0L;
        for (Flight f : FLIGHTS) {
            if (Math.hypot(f.x1 - p.getX(), f.z1 - p.getZ()) < REACH && l.size() < 40) {
                l.add(f);
            }

            Targets.Target t = AIM.get(f.id);
            if (t != null && f.kind.raid() && t.foreign() == (s == 1) && f.down == 0L && f.t1 > now) {
                eta = eta == 0L ? f.t1 : Math.min(eta, f.t1);
            }
        }

        // ещё не взлетевшие тоже в счёт: иначе в начале тревоги отсчёта нет. Но следующую волну никто заранее не объявляет
        for (Launch q : QUEUE) {
            if (q.target.foreign() == (s == 1) && q.at - now < 170L) {
                long at = q.at + Flight.duration(q.kind, distance(q.kind));
                eta = eta == 0L ? at : Math.min(eta, at);
            }
        }

        ServerPlayNetworking.send(p, new SkyPayload(ON[s] ? 1 : 0, head(s), eta, l));
    }

    private static String head(int s) {
        return ON[s] && PAUSE[s] ? "Небо пока чистое · отбоя ещё не было" : TEXT[s];
    }

    // ------------------------------------------------------------------ сон

    /** Сирена: спящих поднимает с кровати. Лечь обратно можно, но утро наступит только после отбоя. */
    private static void wake(MinecraftServer server, int s) {
        for (ServerPlayer p : Targets.watchers(server, s == 1)) {
            if (p.isSleeping()) {
                p.stopSleepInBed(true, true);
                ModChat.send(p, Component.literal("🚨 Сирена! Вас подняло с кровати. Можно спуститься в укрытие, почитать «" + Messenger.channelName(Messenger.SKY) + "» или лечь обратно: утро придёт после отбоя.").withStyle(ChatFormatting.RED));
            }
        }
    }

    /** Взрыв рядом со спящим. */
    private static void toss(MinecraftServer server, int x, int z, double r) {
        for (ServerPlayer p : server.overworld().players()) {
            if (p.isSleeping() && Math.hypot(p.getX() - x, p.getZ() - z) < r) {
                p.stopSleepInBed(true, true);
                ModChat.send(p, Component.literal("💥 Взрыв совсем рядом — вас сбросило с кровати!").withStyle(ChatFormatting.RED));
            }
        }
    }

    /** Игрок лёг спать: ночью на войне сирена может поднять в любую минуту. */
    public static void onSleep(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        WarData d = WarData.get(server);
        long now = BankService.now(server);
        if (d.phase != WarData.WAR || d.ambush > 0L || p.level() != server.overworld()) {
            return;
        }

        int s = Country.foreignAt(p.getX(), p.getZ()) ? 1 : 0;
        if (ON[s]) {
            p.displayClientMessage(Component.literal("Тревога ещё идёт. Дремлите вполуха — утро наступит после отбоя."), true);
            return;
        }

        if (d.nightUntil > now || d.pauseUntil > now || testing) {
            return;
        }

        long night = (now - 12000L) / 24000L;
        if (d.wokeDay != night) {
            d.wokeDay = night;
            d.woke = 0;
        }

        // сон длится пять секунд: сирена должна успеть раньше
        if (p.getRandom().nextDouble() < Rhythm.wake(mode(server, d), d.woke)) {
            d.woke++;
            REPLIES.add(new Reply(server.overworld().getGameTime() + 25L + p.getRandom().nextInt(50), s, 1));
        }

        d.setDirty();
    }

    /** Пока тревога (или сирена вот-вот зазвучит), ночь не проматывается. */
    public static boolean awake(ServerPlayer p) {
        return alert(p) || !REPLIES.isEmpty() && REPLIES.stream().anyMatch(r -> r.mode == 1);
    }

    static int mode(MinecraftServer server, WarData d) {
        return Rhythm.of(server.overworld().getSeed(), BankService.dayIndex(BankService.now(server)), d.wars);
    }

    // ------------------------------------------------------------------ политика

    private static void say(MinecraftServer server, WarData d, String text, boolean loud) {
        Politics.say(server, d, text, loud);
    }

    /** Крупная новость: ещё и в чат. */
    private static void announce(MinecraftServer server, String text, ChatFormatting color) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ModChat.send(p, Component.literal("[Новости] ").withStyle(ChatFormatting.GOLD).append(Component.literal(text).withStyle(color)));
        }
    }

    private static void phases(MinecraftServer server, ServerLevel level, WarData d) {
        long now = BankService.now(server);
        long day = BankService.dayIndex(now);
        if (d.firstDay < 0L) {
            d.firstDay = day;
            d.quietUntil = Math.max(d.quietUntil, day + 3L);
            d.day = day;
            d.setDirty();
        }

        boolean fresh = day != d.day;
        if (fresh) {
            d.day = day;
            d.setDirty();
        }

        // часы мира перевели назад — не ждём вечно
        if (d.until > now + 24000L * 5L) {
            d.until = now + 24000L;
        }

        if (d.nextWave > now + 30000L) {
            d.nextWave = now + 4000L;
        }

        if (d.ambush > now + 30000L) {
            d.ambush = now + 4000L;
        }

        for (long at : new long[]{d.energyUntil, d.nightUntil, d.corridorUntil, d.cityUntil, d.pauseUntil, d.omenAt}) {
            if (at > now + 72000L) {
                d.energyUntil = Math.min(d.energyUntil, now);
                d.nightUntil = Math.min(d.nightUntil, now);
                d.corridorUntil = Math.min(d.corridorUntil, now);
                d.cityUntil = Math.min(d.cityUntil, now);
                d.pauseUntil = Math.min(d.pauseUntil, now);
                d.omenAt = Math.min(d.omenAt, now);
            }
        }

        // ночь проспали: часы прыгнули вперёд, и всё, что «должно было» случиться, не валится на голову разом
        boolean slept = clock >= 0L && now - clock > 600L;
        if (d.phase == WarData.WAR && clock >= 0L && now > clock) {
            // заводы работают и ночью
            double days = Math.min(24000L, now - clock) / 24000.0;
            d.power[0] = Math.min(100.0, d.power[0] + days * (34.0 + 9.0 * com.mavmavcat.domkredit.law.President.rockets() - d.strain[0] * 12.0));
            d.power[1] = Math.min(100.0, d.power[1] + days * (36.0 - d.strain[1] * 12.0));
        }

        clock = now;

        if (d.lastHome > now) {
            d.lastHome = now;
        }

        if (d.lastStation > now) {
            d.lastStation = now;
        }

        if (d.cityDark > now + 24000L) {
            d.cityDark = now;
        }

        for (Scar q : d.scars) {
            if (q.hitAt > now) {
                long back = q.hitAt - now;
                q.hitAt -= back;
                q.fixAt -= back;
                q.fixEnd -= back;
            }
        }

        Random rng = new Random(level.getSeed() ^ now * 6364136223846793005L + d.phase * 77L);
        Politics.tick(server, d, now, rng);
        if (fresh) {
            WarEconomy.day(server, d, rng);
        }

        switch (d.phase) {
            case WarData.PEACE:
                if (d.omenAt > 0L) {
                    // неспокойные новости уже идут — скоро и ссора
                    if (d.off) {
                        d.omenAt = 0L;
                    } else if (now >= d.omenAt) {
                        d.omenAt = 0L;
                        quarrel(server, d, d.aggressor, d.cause, now + 24000L + rng.nextInt(20000));
                    }
                } else if (fresh && !d.off && day >= d.quietUntil && missing(server) == null) {
                    int rel = Country.get(server).relations;
                    // первая ссора приходит скорее: иначе её можно ждать неделями
                    double chance = (d.wars == 0 ? 0.16 : 0.07) + Math.max(0, 55 - rel) * 0.009;
                    if (rng.nextDouble() < chance) {
                        d.aggressor = com.mavmavcat.domkredit.law.President.name() != null ? 1 : rng.nextInt(2);
                        d.cause = rng.nextInt(Politics.CAUSES.length);
                        d.omenAt = now + 14000L + rng.nextInt(16000);
                        d.step = 0;
                        d.tenseFrom = now;
                        d.setDirty();
                    }
                }

                break;
            case WarData.TENSION:
                if (d.off) {
                    calm(server, d, "Кризис улажен: стороны пожали руки", 6L, 45);
                } else if (now >= d.until) {
                    double peace = 0.12 + Country.get(server).relations * 0.004;
                    if (rng.nextDouble() < peace || d.aggressor == 0 && com.mavmavcat.domkredit.law.President.name() != null) {
                        calm(server, d, "Кризис улажен: послы встретились, поговорили и даже вместе пообедали. Войска отводят от границы", 5L, 45);
                    } else {
                        ultimatum(server, d, now + 8000L);
                    }
                }

                break;
            case WarData.ULTIMATUM:
                if (now >= d.until) {
                    if (d.off || rng.nextDouble() < 0.12) {
                        calm(server, d, "В последний час {B} принял условия. Ультиматум снят, войны не будет", 6L, 45);
                    } else {
                        begin(server, d, d.aggressor);
                    }
                }

                break;
            case WarData.WAR: {
                if (d.off) {
                    Politics.finish(server, d, rng, null);
                    break;
                }

                if (fresh) {
                    Country c = Country.get(server);
                    c.relations = Math.max(5, c.relations - 4);
                    c.setDirty();
                    Politics.day(server, d, now, rng);
                    if (d.phase != WarData.WAR) {
                        break;
                    }
                }

                if (fresh || slept) {
                    if (fresh) {
                        Reports.digest(server, d, Rhythm.of(level.getSeed(), day - 1L, d.wars));
                        Reports.later(
                            server, 500L, Messenger.SKY,
                            "📦 Оценка запасов: у Кредитограда осталось ~" + tens(d.power[0]) + " % ракет, у Штайнбурга ~" + tens(d.power[1]) + " %. "
                                + (Math.min(d.power[0], d.power[1]) < 30.0 ? "Кто-то уже считает поштучно — налёты станут короче." : "Стрелять ещё есть чем."), false
                        );
                    }

                    // новый день — новый характер: вчерашний долгий перерыв не тянется на сегодня
                    long next = now + Rhythm.gap(mode(server, d), now, rng);
                    d.nextWave = slept ? next : Math.min(Math.max(now, d.nextWave), next);
                }

                boolean idle = QUEUE.isEmpty() && REPLIES.isEmpty() && FLIGHTS.isEmpty() && !ON[0] && !ON[1] && (alone || !server.getPlayerList().getPlayers().isEmpty());
                if (d.ambush > 0L) {
                    // затишье: ждут, пока на улицах станет людно
                    int victim = 1 - Politics.attacker(d);
                    boolean crowd = crowded(server, level, victim, now);
                    if (idle && (crowd || now >= d.ambush)) {
                        d.nextWave = now + 7000L;
                        Politics.sprung(server, d, victim, rng, crowd);
                    }

                    break;
                }

                long ahead = d.nextWave - now;
                if (idle && ahead > 80L && ahead < 420L && hinted != d.nextWave && d.pauseUntil <= now) {
                    // жёлтый уровень: чаще всего не зря, но бывает, что и пронесёт
                    hinted = d.nextWave;
                    if (rng.nextInt(100) < 65) {
                        Messenger.post(server, Messenger.SKY, YELLOW[rng.nextInt(YELLOW.length)], false);
                    }

                    if (rng.nextInt(100) < 14) {
                        d.nextWave = now + Rhythm.gap(mode(server, d), now, rng) / 2L + 600L;
                    }
                }

                if (now >= d.nextWave && idle) {
                    long hour = Math.floorMod(now, 24000L);
                    if (d.pauseUntil > now) {
                        d.nextWave = d.pauseUntil + 400L + rng.nextInt(1500);
                        d.setDirty();
                        break;
                    }

                    if (hour > 12500L && d.nightUntil > now) {
                        // договорились ночью не стрелять
                        d.nextWave = now + 24000L - hour + 600L + rng.nextInt(1500);
                        d.setDirty();
                        break;
                    }

                    if (rng.nextInt(100) < 11) {
                        takeoff(server, d, rng);
                    } else {
                        wave(server, d, null, -1);
                    }

                    // чем меньше осталось ракет, тем дольше копят на следующий налёт
                    d.nextWave = now + length(level.getGameTime()) + (long)(Rhythm.gap(mode(server, d), now, rng) * (1.9 - (d.power[0] + d.power[1]) / 220.0));
                    d.setDirty();
                }

                break;
            }
            case WarData.TRUCE:
                if (now >= d.until || d.off) {
                    Politics.expired(server, d, now, rng);
                }
        }
    }

    /** Рядом с кем-то из игроков на этой стороне сейчас людно: белый день, вокруг не меньше пяти жителей. */
    private static boolean crowded(MinecraftServer server, ServerLevel level, int side, long now) {
        long hour = Math.floorMod(now, 24000L);
        if (hour < 1500L || hour > 11500L) {
            return false;
        }

        for (ServerPlayer p : Targets.watchers(server, side == 1)) {
            if (level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(48.0, 14.0, 48.0), e -> e instanceof ModNpc || e instanceof AbstractVillager).size() >= 5) {
                return true;
            }
        }

        return false;
    }

    static void quarrel(MinecraftServer server, WarData d, int aggressor, int cause, long until) {
        d.phase = WarData.TENSION;
        d.aggressor = aggressor;
        d.cause = cause;
        d.until = until;
        d.tenseFrom = BankService.now(server);
        d.step = 0;
        d.omenAt = 0L;
        d.setDirty();
        Country c = Country.get(server);
        c.relations = Math.max(8, c.relations - 18);
        c.setDirty();
        d.nextPost = BankService.now(server) + 1200L;
        say(server, d, "⚠ " + Politics.CAUSES[cause][0], true);
        announce(server, "Отношения с соседями накаляются: " + Politics.CAUSES[cause][1] + ". К границе стягивают войска.", ChatFormatting.YELLOW);
    }

    static void ultimatum(MinecraftServer server, WarData d, long until) {
        d.phase = WarData.ULTIMATUM;
        d.until = until;
        d.tenseFrom = BankService.now(server);
        d.step = 0;
        d.setDirty();
        say(server, d, "‼ {A} выдвинул ультиматум: «{c}» — или война. На ответ — несколько часов", true);
        announce(server, "Ультиматум! " + side(d.aggressor) + " даёт " + Politics.bent(1 - d.aggressor, "у") + " несколько часов. Поезда через границу отменены.", ChatFormatting.GOLD);
        RailService.wartime(true);
    }

    static void begin(MinecraftServer server, WarData d, int aggressor) {
        long now = BankService.now(server);
        d.phase = WarData.WAR;
        d.aggressor = aggressor;
        d.startedAt = now;
        d.power[0] = 100.0;
        d.power[1] = 100.0;
        d.waves = 0;
        d.defence = 0;
        d.wars++;
        d.longWar = new Random(now * 31L + d.wars).nextInt(8) == 0;
        d.lastStation = -100000L;
        d.nextWave = now + 1200L;
        d.nextPost = now + 2600L;
        d.day = BankService.dayIndex(now);
        Politics.began(d);
        for (int i = 0; i < 2; i++) {
            d.shot[i] = 0;
            d.hits[i] = 0;
        }

        d.fund = 0;
        d.woke = 0;
        java.util.Arrays.fill(d.today, 0);
        d.setDirty();
        Country c = Country.get(server);
        c.relations = 8;
        c.setDirty();
        say(server, d, "🔥 ВОЙНА. {A} начал боевые действия против {Bа}. Следите за каналом «" + Messenger.channelName(Messenger.SKY) + "»", true);
        Messenger.post(server, Messenger.SKY, "Канал работает круглосуточно: пишем, что летит, куда и когда. При тревоге — в метро или в подвал.", true);
        announce(server, side(aggressor) + " начал войну. При сирене прячьтесь: метро и подвалы — лучшее укрытие. Подробности — приложение «Тревога».", ChatFormatting.RED);
        RailService.wartime(true);
        WarEconomy.began(server, d);
        Hours.began(server);
    }

    /** Огонь прекращён (Politics уже решила, на сколько и чем это кончится). */
    static void ceasefire(MinecraftServer server, WarData d, String text, String days) {
        d.phase = WarData.TRUCE;
        d.passes.clear();
        d.meetAt = 0L;
        d.ambush = 0L;
        d.setDirty();
        hush();
        say(server, d, text, true);
        announce(server, "Перемирие на " + days + "! Поезда снова ходят, граница работает с обычной проверкой.", ChatFormatting.GREEN);
        trains(d, BankService.now(server));
        RailService.wartime(false);
    }

    /** Перемирие кончилось войной. Счёт дней продолжается. */
    static void resume(MinecraftServer server, WarData d, String text) {
        long now = BankService.now(server);
        d.phase = WarData.WAR;
        d.passes.clear();
        d.nextWave = now + 6000L;
        d.nextPost = now + 3000L;
        d.setDirty();
        Country c = Country.get(server);
        c.relations = Math.max(5, Math.min(c.relations, 20));
        c.setDirty();
        announce(server, text, ChatFormatting.RED);
        RailService.wartime(true);
    }

    /** Больше ничего не полетит; что в воздухе — долетит. */
    static void hush() {
        QUEUE.clear();
        NOTES.clear();
        REPLIES.clear();
        HOLD[0] = HOLD[1] = 0L;
    }

    /** Поезда пойдут прямо сейчас — пути чинят в первую очередь. */
    private static void trains(WarData d, long now) {
        for (Scar q : d.scars) {
            if (q.kind == Scar.RAIL) {
                q.fixAt = Math.min(q.fixAt, now);
                q.fixEnd = Math.min(q.fixEnd, now + 40L);
            }
        }
    }

    static void calm(MinecraftServer server, WarData d, String text, long quietDays, int relations) {
        long now = BankService.now(server);
        boolean closed = d.phase == WarData.ULTIMATUM || d.phase == WarData.WAR;
        d.phase = WarData.PEACE;
        d.quietUntil = BankService.dayIndex(now) + quietDays;
        d.passes.clear();
        d.refused.clear();
        d.meetAt = 0L;
        d.ambush = 0L;
        d.stock = 0;
        d.nextPost = now + 5000L;
        d.setDirty();
        hush();
        Country c = Country.get(server);
        c.relations = Math.max(c.relations, relations);
        c.setDirty();
        say(server, d, "🕊 " + text, true);
        announce(server, Politics.fill(text, d, 0) + ".", ChatFormatting.GREEN);
        trains(d, now);
        if (closed) {
            RailService.wartime(false);
        }
    }

    // ------------------------------------------------------------------ волна

    /** Налёт. only — только этот вид (команда), side — куда (−1 — решить самим). null — полетело. */
    static String wave(MinecraftServer server, WarData d, Kind only, int side) {
        Random rng = new Random(server.overworld().getSeed() + server.getTickCount() * 31L + d.waves * 1009L);
        int s = side;
        if (s < 0) {
            // чаще первыми под удар попадают там, где есть кому это увидеть; но вторым достаётся тоже
            boolean abroad = Targets.watchers(server, true).size() > Targets.watchers(server, false).size();
            s = rng.nextInt(100) < 62 ? (abroad ? 1 : 0) : (abroad ? 0 : 1);
            if (com.mavmavcat.domkredit.law.President.orders()) {
                // наши пусковые молчат, пока не прикажет президент
                s = 0;
            }

            if (d.power[1 - s] < 6.0 && d.power[s] >= 12.0 && !(s == 0 && com.mavmavcat.domkredit.law.President.orders())) {
                // этим стрелять уже нечем
                s = 1 - s;
            }
        }

        if (only != null) {
            List<Kind> l = new ArrayList<>();
            add(l, only, only == Kind.SHAHED ? 3 : 2);
            return raid(server, d, List.of(new Echelon(0L, l)), s, false, true, rng);
        }

        String why = raid(server, d, plan(server, d, rng, 1 - s), s, false, side >= 0, rng);
        if (why == null) {
            answer(server, d, 1 - s, rng);
        }

        return why;
    }

    /** Другая сторона в долгу не остаётся: бьёт одновременно или чуть позже. */
    private static void answer(MinecraftServer server, WarData d, int s, Random rng) {
        int r = rng.nextInt(100);
        if (testing || s == 1 && com.mavmavcat.domkredit.law.President.orders()) {
            return;
        }

        long now = server.overworld().getGameTime();
        // отвечают не вечно: два залпа за бой, и то если есть чем
        double have = d.power[1 - s];
        if (spent || volleys >= 2 || battle >= 0L && now - battle > BATTLE / 2L || r >= 20.0 + have * 0.6 - volleys * 25.0) {
            if (have < 25.0 && rng.nextInt(3) == 0) {
                Reports.later(server, 300L + rng.nextInt(300), Messenger.SKY, "🤐 " + side(1 - s) + " не отвечает: на складах почти пусто. Экономят на чёрный день, а он, кажется, сегодня.", false);
            }

            return;
        }

        volleys++;
        if (r < 32) {
            Messenger.post(server, Messenger.SKY, "⚠ Пуски с обеих сторон границы одновременно. Тревогу ждут и в " + Politics.bent(s, "е") + ".", false);
            REPLIES.add(new Reply(now + 80L + rng.nextInt(260), s, 0));
        } else {
            Reports.later(server, 160L + rng.nextInt(200), Messenger.POLITICS, Politics.answer(d, 1 - s, rng), false);
            REPLIES.add(new Reply(now + 700L + rng.nextInt(1500), s, 0));
        }
    }

    private static void replies(MinecraftServer server, WarData d, long now) {
        for (int i = 0; i < REPLIES.size(); i++) {
            Reply r = REPLIES.get(i);
            if (now < r.at) {
                continue;
            }

            REPLIES.remove(i--);
            if (d.phase != WarData.WAR || d.pauseUntil > BankService.now(server)) {
                continue;
            }

            Random rng = new Random(server.overworld().getSeed() + now * 43L);
            raid(server, d, plan(server, d, rng, 1 - r.side), r.side, false, r.mode == 1, rng);
            if (r.mode == 1) {
                answer(server, d, 1 - r.side, rng);
                d.nextWave = Math.max(d.nextWave, BankService.now(server) + length(now) + 1200L);
            }
        }
    }

    /** Сколько тактов ещё продлится то, что уже запланировано. */
    private static long length(long now) {
        long end = now;
        for (Launch q : QUEUE) {
            end = Math.max(end, q.at + Flight.duration(q.kind, distance(q.kind)));
        }

        for (Reply r : REPLIES) {
            end = Math.max(end, r.at + 2400L);
        }

        return Math.max(end, Math.max(HOLD[0], HOLD[1])) - now;
    }

    /** Замысел налёта: короткий наскок, две-три волны с передышками или большая комбинированная атака на полночи. */
    private static List<Echelon> plan(MinecraftServer server, WarData d, Random rng, int from) {
        long now = BankService.now(server);
        boolean night = Rhythm.part(now) == 3;
        int mode = mode(server, d);
        int more = (int)Math.min(3L, Math.max(0L, (now - d.startedAt) / 48000L));
        int r = rng.nextInt(100) - (mode == Rhythm.HELL ? 12 : mode == Rhythm.QUIET ? -25 : 0) - (night ? 8 : 0);
        int n = r < 12 && d.waves > 1 ? 4 + rng.nextInt(2) : r < 38 ? 3 : r < 72 ? 2 : 1;
        // склад не резиновый: на исходе запаса — короткий наскок
        double have = d.power[from];
        n = Math.min(n, have < 18.0 ? 1 : have < 45.0 ? 2 : battle >= 0L ? 3 : 5);
        List<Echelon> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            List<Kind> l = new ArrayList<>();
            int q = rng.nextInt(100);
            if (i == 0 && (night || n > 2) && q < 70 || q < 30) {
                // дроны идут первыми: отвлечь ПВО и вымотать нервы
                add(l, Kind.SHAHED, 4 + rng.nextInt(4) + more + (n > 3 ? 2 : 0));
                add(l, Kind.JET, rng.nextInt(2));
            } else if (q < 46) {
                add(l, Kind.JET, 3 + rng.nextInt(2) + more / 2);
            } else if (q < 66) {
                add(l, Kind.SHAHED, 1 + rng.nextInt(3));
                add(l, Kind.CRUISE, 2 + rng.nextInt(3) + more / 2);
            } else if (q < 82) {
                add(l, Kind.BALLISTIC, 2 + rng.nextInt(2) + more / 2);
            } else if (q < 90) {
                add(l, Kind.CLUSTER, 1 + rng.nextInt(2));
                add(l, Kind.JET, 1 + rng.nextInt(2));
            } else {
                add(l, Kind.GLIDE, 2 + rng.nextInt(3));
            }

            // передышка: бывает короткая, а бывает такая, что люди уже вылезают из подвала
            out.add(new Echelon(i == 0 ? 0L : 420L + rng.nextInt(rng.nextInt(3) == 0 ? 1500 : 700), l));
        }

        return out;
    }

    /** Массированный удар накопленным: n баллистических, а вперёд — дроны, чтобы ПВО было чем заняться. */
    static String salvo(MinecraftServer server, WarData d, int side, int n, boolean crowd) {
        Random rng = new Random(server.overworld().getSeed() + server.getTickCount() * 37L + d.waves * 2003L);
        List<Kind> first = new ArrayList<>();
        add(first, Kind.SHAHED, 4 + rng.nextInt(3));
        add(first, Kind.CRUISE, Math.min(5, 2 + n / 3));
        List<Kind> second = new ArrayList<>();
        add(second, Kind.BALLISTIC, Math.max(2, Math.min(7, n)));
        add(second, Kind.CLUSTER, rng.nextInt(2));
        List<Echelon> l = new ArrayList<>(List.of(new Echelon(0L, first), new Echelon(160L + rng.nextInt(300), second)));
        if (n > 4 && !testing) {
            List<Kind> third = new ArrayList<>();
            add(third, Kind.GLIDE, 2);
            add(third, Kind.JET, 2 + rng.nextInt(2));
            l.add(new Echelon(700L + rng.nextInt(900), third));
        }

        String why = raid(server, d, l, side, crowd, true, rng);
        if (why == null) {
            answer(server, d, 1 - side, rng);
        }

        return why;
    }

    /** Взлетел ракетоносец: тревога по всей стране, а пустит ли он ракету — не знает никто. */
    private static void takeoff(MinecraftServer server, WarData d, Random rng) {
        int s = com.mavmavcat.domkredit.law.President.orders() ? 0 : rng.nextInt(100) < 65 ? (Targets.watchers(server, true).size() > Targets.watchers(server, false).size() ? 1 : 0) : rng.nextInt(2);
        long now = server.overworld().getGameTime();
        long hold = 1100L + rng.nextInt(1700);
        boolean real = rng.nextInt(100) < 48;
        sound(server, d, s, now, "Взлёт ракетоносца · угроза по всей стране");
        HOLD[s] = now + hold;
        Messenger.post(
            server, Messenger.SKY, "🛫 " + side(s) + ": воздушная тревога! С чужого аэродрома поднялся ракетоносец. Ракета с него долетает за " + (Flight.duration(Kind.BALLISTIC, distance(Kind.BALLISTIC)) / 20L + 1L) + " секунд куда угодно. Ждём.",
            !Targets.watchers(server, s == 1).isEmpty()
        );
        if (real) {
            List<Kind> l = new ArrayList<>();
            add(l, rng.nextInt(4) == 0 ? Kind.CLUSTER : Kind.BALLISTIC, 1 + rng.nextInt(3));
            strike(server, d, List.of(new Echelon(200L + rng.nextInt((int)hold - 300), l)), s, false, now, rng);
            if (rng.nextInt(3) == 0) {
                answer(server, d, 1 - s, rng);
            }
        } else {
            NOTES.add(new Note(now + hold - 30L, s, "Ракетоносец сел · ждём отбоя", "🛬 " + side(s) + ": ракетоносец покружил и сел. Пусков не было. Кто вынул из розеток чайники — включайте."));
        }
    }

    /** Включить сирену на стороне s. */
    private static void sound(MinecraftServer server, WarData d, int s, long now, String text) {
        boolean first = !ON[s];
        ON[s] = true;
        ALERT[s] = now;
        TEXT[s] = text;
        PAUSE[s] = false;
        dirty = true;
        if (first) {
            WAVE_SHOT[s] = 0;
            WAVE_HIT[s] = 0;
            d.today[s]++;
            d.setDirty();
            wake(server, s);
        }
    }

    private static String raid(MinecraftServer server, WarData d, List<Echelon> plan, int s, boolean crowd, boolean soon, Random rng) {
        long now = server.overworld().getGameTime();
        Object[] got = strike(server, d, plan, s, crowd, now + (soon ? 60L : 160L), rng);
        if (got == null) {
            return "Целей не нашлось.";
        }

        String what = (String)got[0];
        String where = (String)got[1];
        sound(server, d, s, now, what + " · курс: " + where);
        long sec = Math.max(5L, ((Long)got[2] - now) / 20L);
        boolean seen = !Targets.watchers(server, s == 1).isEmpty();
        Messenger.post(server, Messenger.SKY, "🔴 " + side(s) + ": воздушная тревога! " + what + ". Направление — " + where + ", первые цели через ~" + sec + " с. В укрытие!", seen);
        return null;
    }

    /** Первая волна подождёт: президент сам начал, и отвечать соседям нужно время. */
    static void pushWave(WarData d, long at) {
        d.nextWave = Math.max(d.nextWave, at);
        d.setDirty();
    }

    /** Приказ президента: n ракет одного вида точно по выбранной цели. */
    static void order(MinecraftServer server, WarData d, Targets.Target t, Kind k, int n, Random rng) {
        long now = server.overworld().getGameTime();
        double angle = rng.nextDouble() - 0.5;
        long at = now + 40L;
        long first = 0L;
        for (int i = 0; i < n; i++) {
            Targets.Target q = i == 0 ? t : new Targets.Target(t.kind(), t.x() + rng.nextInt(9) - 4, t.y(), t.z() + rng.nextInt(9) - 4, t.foreign(), t.where(), t.works());
            QUEUE.add(new Launch(at, k, q, angle + (rng.nextDouble() - 0.5) * 0.4, null, (float)(0.85 + rng.nextDouble() * 0.35)));
            first = first == 0L ? at + Flight.duration(k, distance(k)) : first;
            at += k == Kind.SHAHED ? 40 + rng.nextInt(40) : 24 + rng.nextInt(30);
        }

        d.waves++;
        int s = t.foreign() ? 1 : 0;
        String what = n == 1 ? k.one() : k.many + " ×" + n;
        what = Character.toUpperCase(what.charAt(0)) + what.substring(1);
        sound(server, d, s, now, what + " · курс: " + t.where());
        Messenger.post(server, Messenger.SKY, "🔴 " + side(s) + ": воздушная тревога! " + what + ". Направление — " + t.where() + ", первые цели через ~" + Math.max(5L, (first - now) / 20L) + " с.", !Targets.watchers(server, s == 1).isEmpty());
        answer(server, d, 1 - s, rng);
    }

    private static final String[] AGAIN = {
        "Ещё не всё: {w}. Курс — {p}. Оставайтесь в укрытии!", "Повторная волна! {w}, направление — {p}.", "Кто вышел — зайдите обратно. {w} → {p}.", "Новые пуски: {w}. Цель — {p}.",
        "Передышка кончилась: {w}, курс — {p}."
    };

    /** Ставит волны в очередь. Возвращает {что в первой волне, куда, когда первое попадание} или null. */
    private static Object[] strike(MinecraftServer server, WarData d, List<Echelon> plan, int s, boolean crowd, long start, Random rng) {
        double angle = rng.nextDouble() * 1.0 - 0.5;
        long at = start;
        boolean stationUsed = false;
        boolean homeUsed = false;
        Object[] out = null;
        List<double[]> roofs = Targets.roofs(server, s == 1);
        for (Echelon e : plan) {
            at += e.pause;
            long from = at;
            long first = Long.MAX_VALUE;
            String where = "";
            Map<Kind, Integer> count = new java.util.EnumMap<>(Kind.class);
            // другая волна — другое направление
            double turn = angle + (e.pause > 0L ? (rng.nextDouble() - 0.5) * 1.2 : 0.0);
            for (Kind k : e.kinds) {
                Targets.Target t = null;
                for (int i = 0; i < 8; i++) {
                    t = Targets.pick(server, d, rng, s == 1, crowd);
                    if (t != null && !(t.kind() == Scar.STATION && (stationUsed || k == Kind.GLIDE) || t.kind() == Scar.HOME && homeUsed)) {
                        break;
                    }

                    t = null;
                }

                if (t == null) {
                    continue;
                }

                int who = 1 - s;
                if (!testing && !count.isEmpty() && d.power[who] < 2.5) {
                    // последняя уже улетела
                    break;
                }

                d.power[who] = Math.max(0.0, d.power[who] - cost(k));
                stationUsed |= t.kind() == Scar.STATION;
                homeUsed |= t.kind() == Scar.HOME;
                long when = at + (k.steep() ? 120L : k == Kind.CRUISE ? 60L : 0L);
                // часть путей проходит прямо над домом игрока
                double[] over = rng.nextInt(100) < 34 && !roofs.isEmpty() ? roofs.get(rng.nextInt(roofs.size())) : null;
                // заряд у каждой свой; изредка — муляж или не разорвалась
                float power = rng.nextInt(100) < (k == Kind.SHAHED ? 14 : 5) ? 0.3F : (float)(0.78 + rng.nextDouble() * 0.4);
                QUEUE.add(new Launch(when, k, t, turn + (rng.nextDouble() - 0.5) * 0.5, over, power));
                first = Math.min(first, when + Flight.duration(k, distance(k)));
                at += k == Kind.SHAHED ? 34 + rng.nextInt(52) : k.steep() ? 12 + rng.nextInt(34) : 26 + rng.nextInt(44);
                count.merge(k, 1, Integer::sum);
                if (where.isEmpty()) {
                    where = Targets.place(server, t.x(), t.z());
                }
            }

            if (count.isEmpty()) {
                continue;
            }

            d.waves++;
            StringBuilder what = new StringBuilder();
            count.forEach((k, n) -> what.append(what.length() == 0 ? "" : ", ").append(n == 1 ? k.one() : k.many + " ×" + n));
            what.setCharAt(0, Character.toUpperCase(what.charAt(0)));
            if (out == null) {
                out = new Object[]{what.toString(), where, first};
            } else {
                NOTES.add(new Note(from - 40L, s, what + " · курс: " + where, "🔴 " + side(s) + ". " + AGAIN[rng.nextInt(AGAIN.length)].replace("{w}", what).replace("{p}", where)));
            }

            // поднимаем дежурное звено
            if ((count.containsKey(Kind.SHAHED) || count.containsKey(Kind.CRUISE) || count.containsKey(Kind.JET)) && rng.nextInt(100) < 45) {
                NOTES.add(new Note(from + 120L + rng.nextInt(260), s, null, null));
            }
        }

        d.setDirty();
        return out;
    }

    /** Перехватчик проходит над целью: навстречу волне и дальше. */
    private static void fighter(ServerLevel level, int s, long now) {
        Targets.Target t = null;
        for (Flight f : FLIGHTS) {
            Targets.Target q = AIM.get(f.id);
            if (q != null && f.kind.raid() && q.foreign() == (s == 1)) {
                t = q;
            }
        }

        if (t == null) {
            return;
        }

        double[] from = enemy(t);
        double a = Math.atan2(from[1], from[0]) + (level.random.nextDouble() - 0.5) * 1.4;
        double ox = -Math.sin(a) * (level.random.nextDouble() - 0.5) * 120.0;
        double oz = Math.cos(a) * (level.random.nextDouble() - 0.5) * 120.0;
        Flight f = new Flight();
        f.id = nextId++;
        f.kind = Kind.FIGHTER;
        f.x0 = t.x() + ox - Math.cos(a) * 460.0;
        f.z0 = t.z() + oz - Math.sin(a) * 460.0;
        f.x1 = t.x() + ox + Math.cos(a) * 460.0;
        f.z1 = t.z() + oz + Math.sin(a) * 460.0;
        f.y0 = Math.max(t.y(), 66.0) + Kind.FIGHTER.height;
        f.y1 = f.y0 + 14.0;
        f.t0 = now;
        f.t1 = now + Flight.duration(Kind.FIGHTER, 920.0);
        FLIGHTS.add(f);
        dirty = true;
    }

    private static void notes(MinecraftServer server, ServerLevel level, long now) {
        for (int i = 0; i < NOTES.size(); i++) {
            Note n = NOTES.get(i);
            if (now < n.at) {
                continue;
            }

            NOTES.remove(i--);
            if (n.head == null) {
                fighter(level, n.side, now);
            } else if (ON[n.side]) {
                TEXT[n.side] = n.head;
                PAUSE[n.side] = false;
                dirty = true;
                Messenger.post(server, Messenger.SKY, n.post, !Targets.watchers(server, n.side == 1).isEmpty());
            }
        }
    }

    private static void add(List<Kind> l, Kind k, int n) {
        for (int i = 0; i < n; i++) {
            l.add(k);
        }
    }

    /** Откуда видно пуск, блоков от цели. */
    private static double distance(Kind k) {
        return switch (k) {
            case SHAHED -> 440.0;
            case JET -> 640.0;
            case CRUISE -> 820.0;
            case GLIDE -> 520.0;
            default -> 760.0;
        };
    }

    private static void launches(MinecraftServer server, ServerLevel level, WarData d, long now) {
        notes(server, level, now);
        Iterator<Launch> it = QUEUE.iterator();
        while (it.hasNext()) {
            Launch q = it.next();
            if (now >= q.at) {
                it.remove();
                launch(server, level, d, q, now);
            }
        }
    }

    private static void launch(MinecraftServer server, ServerLevel level, WarData d, Launch q, long now) {
        Targets.Target t = q.target;
        Kind k = q.kind;
        Flight f = new Flight();
        f.id = nextId++;
        f.kind = k;
        f.x1 = t.x() + 0.5;
        f.y1 = t.y() + 0.5;
        f.z1 = t.z() + 0.5;
        double[] from = enemy(t);
        double a = Math.atan2(from[1], from[0]) + q.angle;
        double dist = distance(k);
        if (q.over != null) {
            double ox = q.over[0] - f.x1;
            double oz = q.over[2] - f.z1;
            double len = Math.hypot(ox, oz);
            // дом по дороге (не за спиной) — проходим точно над крышей
            if (len > 45.0 && len < dist * 0.8 && (ox * from[0] + oz * from[1]) / len > 0.4) {
                a = Math.atan2(oz, ox);
            }
        }

        f.x0 = f.x1 + Math.cos(a) * dist;
        f.z0 = f.z1 + Math.sin(a) * dist;
        // над холмами вдоль пути (где чанки в памяти)
        double top = f.y1;
        for (int i = 1; i < 20; i++) {
            int x = (int)(f.x1 + Math.cos(a) * i * 16.0);
            int z = (int)(f.z1 + Math.sin(a) * i * 16.0);
            if (level.hasChunk(x >> 4, z >> 4)) {
                top = Math.max(top, level.getHeight(Types.MOTION_BLOCKING, x, z));
            }
        }

        f.y0 = Math.max(Math.max(f.y1, 66.0) + k.height, top + (k == Kind.CRUISE ? 14.0 : 22.0));
        f.t0 = now;
        f.t1 = now + Flight.duration(k, dist);
        f.power = q.power;
        int s = t.foreign() ? 1 : 0;
        // чем больше целей разом, тем труднее ПВО: на всех ракет не хватает
        int busy = 0;
        Flight jet = null;
        for (Flight o : FLIGHTS) {
            Targets.Target w = AIM.get(o.id);
            busy += w != null && o.kind.raid() && w.foreign() == t.foreign() ? 1 : 0;
            jet = o.kind == Kind.FIGHTER && Math.hypot((o.x0 + o.x1) / 2.0 - f.x1, (o.z0 + o.z1) / 2.0 - f.z1) < 400.0 ? o : jet;
        }

        net.minecraft.util.RandomSource r = level.getRandom();
        double chance = k.catchChance * (s == 0 ? 1.0 + Math.min(0.6, d.defence / 2500.0) + com.mavmavcat.domkredit.law.President.shield() : 1.1) * (1.0 - Math.min(0.32, Math.max(0, busy - 3) * 0.045));
        double u = k.steep() ? 0.62 + r.nextDouble() * 0.22 : 0.52 + r.nextDouble() * 0.34;
        long meet = f.t0 + Math.round((f.t1 - f.t0) * u);
        double bx = f.x1 - Math.cos(a) * 70.0;
        double bz = f.z1 - Math.sin(a) * 70.0;
        if (!noDefence && r.nextDouble() < Math.min(0.88, chance)) {
            f.down = meet;
            if (r.nextInt(100) < 38) {
                // первая ушла мимо, вторая достала
                miss(f, meet - 24L - r.nextInt(20), bx + (r.nextDouble() - 0.5) * 60.0, f.y1 + 1.0, bz + (r.nextDouble() - 0.5) * 60.0, r);
            }

            Vec3 from2 = jet != null && k.catchable && jet.flying(meet - 24L) ? jet.at(meet - 24L) : null;
            if (from2 != null && from2.distanceTo(f.at(meet)) < 420.0) {
                sam(f, from2.x, from2.y - 1.0, from2.z);
            } else {
                sam(f, bx + (r.nextDouble() - 0.5) * 90.0, f.y1 + 1.0, bz + (r.nextDouble() - 0.5) * 90.0);
            }
        } else if (!noDefence || testing && r.nextBoolean()) {
            // стреляли, но не попали
            for (int i = r.nextInt(100) < 72 ? 1 + r.nextInt(2) : 0; i > 0; i--) {
                miss(f, meet + i * 13L, bx + (r.nextDouble() - 0.5) * 80.0, f.y1 + 1.0, bz + (r.nextDouble() - 0.5) * 80.0, r);
            }
        }

        FLIGHTS.add(f);
        AIM.put(f.id, t);
        dirty = true;
        boolean seen = Targets.near(Targets.watchers(server, t.foreign()), t.x(), t.z()) < 260.0;
        Messenger.post(
            server, Messenger.SKY, (k.steep() ? "🚀 " : k == Kind.SHAHED ? "🛵 " : "🎯 ") + k.title + " → " + Targets.place(server, t.x(), t.z()) + ". Подлёт ≈ " + (f.t1 - now) / 20L + " с.",
            seen && k != Kind.SHAHED
        );
    }

    /** Откуда бьют: направление от цели к чужой стране. */
    private static double[] enemy(Targets.Target t) {
        RailLine l = RailService.line();
        if (l == null) {
            return new double[]{0.0, -1.0};
        }

        double[] b = RailRoad.point(l.route, RailRoad.barrierS(l.route), 0.0);
        double x;
        double z;
        if (t.foreign()) {
            double[] h = l.route.at(l.route.stops[0].s());
            x = h[0] - t.x();
            z = h[2] - t.z();
        } else {
            Vec3 c = CityFront.center();
            x = (c == null ? b[0] : c.x) - t.x();
            z = (c == null ? b[2] : c.z) - t.z();
        }

        double n = Math.max(1.0, Math.hypot(x, z));
        return new double[]{x / n, z / n};
    }

    /** Ракета ПВО навстречу цели: встретятся ровно в f.down. */
    private static Flight sam(Flight f, double x, double y, double z) {
        Vec3 m = f.at(f.down);
        Flight s = new Flight();
        s.id = nextId++;
        s.kind = Kind.SAM;
        s.x0 = x;
        s.y0 = y;
        s.z0 = z;
        s.x1 = m.x;
        s.y1 = m.y;
        s.z1 = m.z;
        s.t1 = f.down;
        s.t0 = Math.max(f.t0, f.down - Math.max(10L, Math.round(m.distanceTo(new Vec3(x, y, z)) / Kind.SAM.speed)));
        s.down = f.down;
        FLIGHTS.add(s);
        return s;
    }

    /** Ракета ПВО прошла мимо и подорвалась сама. */
    private static void miss(Flight f, long at, double x, double y, double z, net.minecraft.util.RandomSource r) {
        if (at <= f.t0 + 6L || at >= f.t1 - 4L) {
            return;
        }

        Vec3 m = f.at(at).add((r.nextDouble() - 0.5) * 26.0, 5.0 + r.nextDouble() * 9.0, (r.nextDouble() - 0.5) * 26.0);
        Flight s = new Flight();
        s.id = nextId++;
        s.kind = Kind.SAM;
        s.x0 = x;
        s.y0 = y;
        s.z0 = z;
        s.x1 = m.x;
        s.y1 = m.y;
        s.z1 = m.z;
        s.t1 = at;
        s.t0 = Math.max(f.t0, at - Math.max(10L, Math.round(m.distanceTo(new Vec3(x, y, z)) / Kind.SAM.speed)));
        FLIGHTS.add(s);
    }

    // ------------------------------------------------------------------ полёт

    private static void flights(MinecraftServer server, ServerLevel level, WarData d, long now) {
        for (int i = 0; i < FLIGHTS.size(); i++) {
            Flight f = FLIGHTS.get(i);
            if (f.kind.ours()) {
                if (now > f.t1) {
                    FLIGHTS.remove(i--);
                }

                continue;
            }

            if (f.kind.catchable && f.down == 0L && now > f.t0 && now < f.t1) {
                arrows(server, level, f, now);
            }

            Targets.Target t = AIM.get(f.id);
            if (f.down > 0L && now >= f.down && f.down < f.t1) {
                FLIGHTS.remove(i--);
                AIM.remove(f.id);
                shot(server, level, d, f, t);
            } else if (now >= f.t1 + 3L) {
                // часы клиента чуть отстают: воронка не должна появиться раньше ракеты
                FLIGHTS.remove(i--);
                AIM.remove(f.id);
                KILLER.remove(f.id);
                if (t != null) {
                    impact(server, level, d, f, t);
                }
            }
        }
    }

    /** Стрела, снежок, трезубец — что угодно, долетевшее до цели. */
    private static void arrows(MinecraftServer server, ServerLevel level, Flight f, long now) {
        Vec3 a = f.at(now - 1L);
        Vec3 b = f.at(now);
        if (!level.hasChunk((int)Math.floor(b.x) >> 4, (int)Math.floor(b.z) >> 4)) {
            return;
        }

        for (Projectile p : level.getEntitiesOfClass(Projectile.class, new AABB(a, b).inflate(2.4))) {
            if (p.getOwner() instanceof ServerPlayer sp && !p.onGround()) {
                p.discard();
                f.down = now + 1L;
                KILLER.put(f.id, sp.getUUID());
                dirty = true;
                return;
            }
        }
    }

    private static int reward(Kind k) {
        return switch (k) {
            case SHAHED -> 150;
            case JET -> 220;
            case CRUISE -> 300;
            default -> 0;
        };
    }

    /** Горящие обломки сбитого: падают там, где их застали. */
    private static void debris(MinecraftServer server, ServerLevel level, Flight f, boolean foreign, float power) {
        Vec3 m = f.at(f.down);
        Vec3 v = f.heading(f.down);
        double drift = Math.min(30.0, (m.y - f.y1) * 0.35) * (0.5 + level.random.nextDouble());
        int x = (int)Math.floor(m.x + v.x * drift + level.random.nextInt(23) - 11.0);
        int z = (int)Math.floor(m.z + v.z * drift + level.random.nextInt(23) - 11.0);
        if (!level.hasChunk(x >> 4, z >> 4) || Country.foreignAt(x, z) != foreign || !Targets.clear(RoadService.houseBoxes(server), x, z, 8) || RailService.near(x, z)) {
            return;
        }

        int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        if (m.y - y < 6.0 || !level.getFluidState(new BlockPos(x, y, z)).isEmpty() || !foreign && Targets.near(Targets.watchers(server, false), x, z) < 9.0) {
            return;
        }

        Flight q = new Flight();
        q.id = nextId++;
        q.kind = Kind.DEBRIS;
        q.x0 = m.x;
        q.y0 = m.y;
        q.z0 = m.z;
        q.x1 = x + 0.5;
        q.y1 = y + 0.5;
        q.z1 = z + 0.5;
        q.t0 = f.down;
        q.t1 = f.down + Math.max(14L, Math.round((m.y - y) / Kind.DEBRIS.speed)) + level.random.nextInt(14);
        q.power = power;
        FLIGHTS.add(q);
        AIM.put(q.id, new Targets.Target(Scar.DEBRIS, x, y, z, foreign, Targets.place(server, x, z), false));
        dirty = true;
    }

    /** Вторичная детонация рядом с местом попадания: газ, топливо, трансформаторы. */
    private static void burst(ServerLevel level, Flight f, Targets.Target t, long delay) {
        double a = level.random.nextDouble() * Math.PI * 2.0;
        double q = f.crater() * (0.6 + level.random.nextDouble() * 0.5);
        int x = (int)Math.floor(f.x1 + Math.cos(a) * q);
        int z = (int)Math.floor(f.z1 + Math.sin(a) * q);
        Flight b = new Flight();
        b.id = nextId++;
        b.kind = Kind.BURST;
        b.x0 = b.x1 = x + 0.5;
        b.y0 = b.y1 = f.y1;
        b.z0 = b.z1 = z + 0.5;
        b.t0 = level.getGameTime();
        b.t1 = b.t0 + delay;
        FLIGHTS.add(b);
        AIM.put(b.id, new Targets.Target(Scar.DEBRIS, x, t.y(), z, t.foreign(), t.where(), false));
        dirty = true;
    }

    private static void shot(MinecraftServer server, ServerLevel level, WarData d, Flight f, Targets.Target t) {
        int s = t != null && t.foreign() ? 1 : 0;
        if (testing) {
            debris(server, level, f, s == 1, 1.0F);
        } else if (!noDefence && level.random.nextInt(100) < 74) {
            // большое сбивается крупными кусками, и падают они в разные стороны
            int n = 1 + level.random.nextInt(f.kind == Kind.SHAHED || f.kind == Kind.JET ? 2 : 3);
            for (int i = 0; i < n; i++) {
                debris(server, level, f, s == 1, (float)(0.5 + level.random.nextDouble() * (f.kind.steep() ? 1.1 : 0.8)));
            }
        }

        d.shot[s]++;
        WAVE_SHOT[s]++;
        d.today[2 + s]++;
        d.setDirty();
        Reports.shot(server, d, f.kind, t);
        UUID who = KILLER.remove(f.id);
        ServerPlayer p = who == null ? null : server.getPlayerList().getPlayer(who);
        if (p != null) {
            int won = reward(f.kind);
            d.kills.merge(who, 1, Integer::sum);
            Wallet.earn(p, won, "сбитая цель");
            ModChat.send(p, Component.literal(f.kind.title + " сбит! Премия: " + Wallet.text(p, won) + ".").withStyle(ChatFormatting.GREEN));
            Messenger.post(server, Messenger.SKY, "👏 " + f.kind.title + " — сбит жителем! Имя уточняем, премия уже отправлена.", false);
        }
    }

    private static void impact(MinecraftServer server, ServerLevel level, WarData d, Flight f, Targets.Target t) {
        int s = t.foreign() ? 1 : 0;
        boolean here = level.hasChunk(t.x() >> 4, t.z() >> 4);
        // тяжёлое пробивает крышу и рвётся внутри
        int y = t.y();
        if (here && !f.dud() && f.kind.up < 0.5 && f.kind.raid()) {
            y -= rooms(level, t.x(), y, t.z(), f.kind == Kind.CRUISE ? 3 : 5);
        }

        if (here) {
            Vec3 at = new Vec3(t.x() + 0.5, t.y() + 1.0, t.z() + 0.5);
            blast(level, at, f.kind.force * f.power);
            if (!f.dud()) {
                splinters(level, at, f.kind, f.power);
                toss(server, t.x(), t.z(), 30.0 + f.crater() * 4.0);
            }
        }

        Scar scar = Scars.hit(level, d, t.kind(), t.x(), y, t.z(), f.crater(), t.foreign(), t.where(), f.kind);
        d.setDirty();
        if (!f.kind.raid()) {
            if (f.kind == Kind.DEBRIS) {
                Reports.fell(server, d, t);
            }

            return;
        }

        if (f.dud()) {
            d.shot[s]++;
            WAVE_SHOT[s]++;
            d.today[2 + s]++;
            Reports.dud(server, d, f.kind, t);
            return;
        }

        Reports.hit(server, d, f.kind, t, scar);
        WarEconomy.hit(d, s, t.kind(), f.power);
        d.today[4 + s]++;
        d.hits[s]++;
        WAVE_HIT[s]++;
        long now = BankService.now(server);
        int again = 0;
        if (t.kind() == Scar.STATION) {
            again = 2;
            d.lastStation = now;
            GridService.strike(server, scar.fixEnd);
            Messenger.post(server, Messenger.SKY, "⚡ Попадание по электростанции. В городе нет света. Энергетики обещают вернуть его через " + Math.max(1L, (scar.fixEnd - scar.hitAt) / 1200L) + " мин.", true);
        } else if (t.works()) {
            again = 1 + level.random.nextInt(2);
            d.cityDark = scar.fixEnd;
            Messenger.post(server, Messenger.SKY, "⚡ " + foreign() + ": попадание по Штадтверке, фонари погасли. Чинят.", s == 1);
        } else if (t.kind() == Scar.TOWER) {
            Messenger.post(server, Messenger.SKY, "📡 Прилёт по вышке: связь в округе просела, пока её не поднимут.", true);
        } else if (t.kind() == Scar.HOME || t.kind() == Scar.CITY && level.random.nextInt(3) == 0) {
            again = level.random.nextInt(2);
        }

        if (again == 0 && f.kind == Kind.SHAHED && level.random.nextInt(4) == 0) {
            again = 1;
        }

        for (int i = 0; i < again && !noDefence; i++) {
            burst(level, f, t, 26L + i * 34L + level.random.nextInt(24));
        }

        owners(server, d, t, now);
    }

    /** На сколько спуститься от крыши внутрь здания: пока под точкой удара есть комнаты. */
    private static int rooms(ServerLevel level, int x, int y, int z, int most) {
        int down = 0;
        for (int i = 1; i <= most + 3; i++) {
            if (level.getBlockState(new BlockPos(x, y - i, z)).isAir()) {
                down = Math.min(most, i);
            }
        }

        return down;
    }

    /** Осколки: стоящих на открытом месте может зацепить и далеко от взрыва. Насмерть не бьют — для этого есть сама волна. */
    private static void splinters(ServerLevel level, Vec3 c, Kind k, float power) {
        double reach = k.glass * 0.75 * power;
        for (ServerPlayer p : level.players()) {
            double q = p.position().distanceTo(c) / reach;
            if (q >= 1.0 || q < 0.2 || p.isSpectator() || p.isCreative() || level.random.nextDouble() > (1.0 - q) * 0.7 || ServerExplosion.getSeenPercent(c, p) < 0.5F) {
                continue;
            }

            float hurt = Math.min(p.getHealth() - 1.0F, 1.0F + level.random.nextFloat() * 4.0F);
            if (hurt > 0.0F) {
                p.hurtServer(level, level.damageSources().explosion(null, null), hurt);
                p.displayClientMessage(Component.literal("Зацепило осколком! В укрытии их бы не было."), true);
            }
        }
    }

    /** Хозяину дома — сразу и лично: что случилось и что делать. */
    private static void owners(MinecraftServer server, WarData d, Targets.Target t, long now) {
        if (t.kind() == Scar.HOME) {
            UUID who = Targets.owner(server, t.x(), t.z());
            if (who != null) {
                d.lastHome = now;
                Wallet.earn(server, who, 80, "компенсация за разрушения");
                tell(server, who, "⚠ Прилетело в ваш дом! Сундуки и вещи целы, бригада отстроит всё, как было, — платить не нужно. Компенсация 80 ₭ уже на карте. Принесите рабочим кирпич или доски, и пойдёт быстрее.");
            }
        } else if (t.kind() == Scar.CITY) {
            Integer id = CityFront.ownedAt(server, t.x(), t.z());
            UUID who = id == null ? null : Country.get(server).owners.get(id);
            if (who != null) {
                d.lastHome = now;
                tell(server, who, "⚠ Прилетело в ваш дом в " + Politics.bent(1, "е") + "! Вещи целы, городская бригада всё восстановит бесплатно.");
            }
        } else if (t.where().contains("у жилого дома") || t.where().contains("двор жилого дома")) {
            UUID who = Targets.neighbour(server, t.x(), t.z());
            if (who != null) {
                tell(server, who, t.kind() == Scar.LAKE ? "⚠ Упало в воду совсем рядом с вашим домом. Если выбило стёкла — вставят." : "⚠ Взрыв совсем рядом с вашим домом. Стёкла вставят, воронку засыплют.");
            }
        }
    }

    private static void tell(MinecraftServer server, UUID who, String text) {
        ServerPlayer p = server.getPlayerList().getPlayer(who);
        if (p != null) {
            ModChat.send(p, Component.literal(text).withStyle(ChatFormatting.RED));
        }
    }

    /** Ударная волна по живым: стены и расстояние спасают; свои NPC, жители и питомцы не страдают. */
    static void blast(ServerLevel level, Vec3 c, double r) {
        double reach = r * 2.4;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(c, reach * 2.0, reach * 2.0, reach * 2.0))) {
            if (e instanceof ModNpc || e instanceof AbstractVillager || e instanceof TamableAnimal a && a.isTame() || e.isSpectator()) {
                continue;
            }

            double q = Math.sqrt(e.distanceToSqr(c)) / reach;
            if (q >= 1.0) {
                continue;
            }

            double power = (1.0 - q) * ServerExplosion.getSeenPercent(c, e);
            if (power < 0.02) {
                continue;
            }

            float amount = (float)Math.min(26.0, (power * power + power) / 2.0 * 7.0 * r + 1.0);
            e.hurtServer(level, level.damageSources().explosion(null, null), amount);
            Vec3 push = e.position().add(0.0, e.getBbHeight() * 0.5, 0.0).subtract(c).normalize().scale(power * 1.6);
            e.push(push.x, push.y * 0.6 + power * 0.35, push.z);
            e.hurtMarked = true;
        }
    }

    // ------------------------------------------------------------------ тревога

    private static boolean soon(int s, long now) {
        for (Launch q : QUEUE) {
            if (q.target.foreign() == (s == 1) && q.at - now < 170L) {
                return true;
            }
        }

        return false;
    }

    private static final String[] YELLOW = {
        "🟡 Активность у границы: техника выезжает на позиции. Тревоги пока нет, но держитесь ближе к укрытию.",
        "🟡 Жёлтый уровень: радары видят разогрев двигателей. Может, учения. Может, и нет.",
        "🟡 Мониторинг: на той стороне подозрительно тихо. Чайник лучше снять с плиты.",
        "🟡 Внимание, повышенная готовность ПВО. Проверьте, где у вас подвал и где кот."
    };

    /** Во что обходится один пуск: сотая часть всего запаса — это дрон, ракета дороже. */
    private static double cost(Kind k) {
        return switch (k) {
            case SHAHED -> 0.8;
            case JET -> 1.1;
            case GLIDE -> 1.3;
            case CRUISE -> 1.8;
            default -> 2.4;
        };
    }

    private static int tens(double v) {
        return (int)Math.round(v / 10.0) * 10;
    }

    /** Бой в небе кончается сам: пусковые пустеют, расчёты меняются, и обе стороны берут паузу. */
    private static void battle(MinecraftServer server, WarData d, long now) {
        boolean any = ON[0] || ON[1] || !REPLIES.isEmpty() || !QUEUE.isEmpty();
        if (!any || battle > now) {
            battle = any ? now : -1L;
            volleys = 0;
            spent = false;
            return;
        }

        if (battle < 0L) {
            battle = now;
        }

        if (testing || spent || d.phase != WarData.WAR || now - battle < BATTLE) {
            return;
        }

        spent = true;
        boolean cut = QUEUE.removeIf(q -> q.at > now + 300L) | !REPLIES.isEmpty();
        REPLIES.clear();
        NOTES.removeIf(q -> q.at > now);
        long clear = BankService.now(server);
        long quiet = 5200L + server.overworld().getRandom().nextInt(5200);
        d.nextWave = Math.max(d.nextWave, clear + quiet);
        d.setDirty();
        if (cut) {
            Messenger.post(
                server, Messenger.SKY,
                "🌬 Обе стороны выдохлись: пусковые пустые, расчёты меняются. Ещё немного — и отбой, а потом тишина минут на " + Math.max(3L, quiet / 1200L) + ". Успейте поесть.", false
            );
        }
    }

    private static void alerts(MinecraftServer server, WarData d, long now) {
        battle(server, d, now);
        for (int s = 0; s < 2; s++) {
            if (!ON[s]) {
                continue;
            }

            boolean more = false;
            for (Launch q : QUEUE) {
                more |= q.target.foreign() == (s == 1);
            }

            boolean air = false;
            for (Targets.Target t : AIM.values()) {
                air |= t.foreign() == (s == 1);
            }

            // между волнами: небо чистое, а отбоя нет
            boolean pause = more && !air && !soon(s, now);
            if (pause != PAUSE[s]) {
                PAUSE[s] = pause;
                dirty = true;
            }

            more |= air || now < HOLD[s];

            if (more) {
                ALERT[s] = Math.max(ALERT[s], now);
            } else if (now - ALERT[s] > 200L) {
                ON[s] = false;
                TEXT[s] = "";
                PAUSE[s] = false;
                dirty = true;
                Reports.after(server, d, s, WAVE_HIT[s]);
                int n = WAVE_SHOT[s] + WAVE_HIT[s];
                Messenger.post(
                    server, Messenger.SKY,
                    "🟢 " + side(s) + ": отбой тревоги. " + (n == 0 ? "Цели ушли, попаданий нет." : WAVE_HIT[s] == 0 ? "Сбито всё: " + n + " из " + n + "." : "Сбито " + WAVE_SHOT[s] + " из " + n + ", попаданий: " + WAVE_HIT[s] + ". Где сейчас чинят — в приложении «Тревога»."),
                    !Targets.watchers(server, s == 1).isEmpty()
                );
            }
        }
    }

    // ------------------------------------------------------------------ ПЗРК

    /** Выстрел из «Иглы»: захватывает ближайшую к прицелу цель. null — пуск, иначе почему нет. */
    public static String igla(ServerPlayer p) {
        ServerLevel level = p.level();
        if (level != level.getServer().overworld()) {
            return "Здесь стрелять не по кому.";
        }

        long now = level.getGameTime();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getViewVector(1.0F);
        Flight best = null;
        double cos = Math.cos(Math.toRadians(16.0));
        for (Flight f : FLIGHTS) {
            if (f.kind.catchable && f.down == 0L && f.flying(now)) {
                Vec3 v = f.at(now).subtract(eye);
                double dot = v.normalize().dot(look);
                if (v.length() < 300.0 && dot > cos) {
                    cos = dot;
                    best = f;
                }
            }
        }

        if (best == null) {
            boolean any = FLIGHTS.stream().anyMatch(f -> f.kind.catchable);
            return any ? "Нет захвата: наведите прицел на цель." : "В небе нет целей для «Иглы» (баллистику и бомбы ей не достать).";
        }

        // точка встречи
        long meet = 0L;
        for (long t = now + 6L; t < best.t1 - 2L; t++) {
            if (best.at(t).distanceTo(eye) <= (t - now) * Kind.SAM.speed) {
                meet = t;
                break;
            }
        }

        if (meet == 0L) {
            return "Не догонит — цель слишком далеко.";
        }

        boolean hit = level.getRandom().nextInt(100) < 88;
        if (hit) {
            best.down = meet;
            KILLER.put(best.id, p.getUUID());
            Flight s = sam(best, eye.x + look.x, eye.y - 0.1 + look.y, eye.z + look.z);
            s.t0 = now;
        } else {
            Flight s = new Flight();
            s.id = nextId++;
            s.kind = Kind.SAM;
            s.x0 = eye.x + look.x;
            s.y0 = eye.y - 0.1 + look.y;
            s.z0 = eye.z + look.z;
            Vec3 m = best.at(meet).add(level.getRandom().nextDouble() * 12.0 - 6.0, 9.0, level.getRandom().nextDouble() * 12.0 - 6.0);
            s.x1 = m.x;
            s.y1 = m.y;
            s.z1 = m.z;
            s.t0 = now;
            s.t1 = meet;
            s.down = meet;
            FLIGHTS.add(s);
        }

        dirty = true;
        return null;
    }

    // ------------------------------------------------------------------ разговоры

    /** Что скажет житель о войне. null — обычный разговор. */
    public static String phrase(ServerPlayer p, int seed) {
        MinecraftServer server = p.level().getServer();
        return Voices.phrase(p, WarData.get(server), seed, Country.away(p));
    }

    // ------------------------------------------------------------------ телефон

    private static void guides(MinecraftServer server) {
        GUIDES.entrySet().removeIf(e -> {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            long[] g = e.getValue();
            if (p == null || p.level() != server.overworld() || server.overworld().getGameTime() > g[3] || Math.hypot(p.getX() - g[0], p.getZ() - g[2]) < 5.0) {
                return true;
            }

            Guide.point(p, g[0] + 0.5, g[1], g[2] + 0.5, "Укрытие");
            return false;
        });
    }

    /** Ближайшее укрытие: вход в метро или вокзальный подвал ратуши. */
    private static Object[] shelter(ServerPlayer p) {
        Object[] best = null;
        double bd = 900.0;
        MetroLine l = MetroService.line();
        if (l != null && !Country.away(p)) {
            for (MetroLine.Station s : l.stations) {
                int[] at = Targets.entrance(s);
                double q = Math.hypot(at[0] - p.getX(), at[2] - p.getZ());
                if (q < bd) {
                    bd = q;
                    best = new Object[]{"Метро «" + s.name + "»", at};
                }
            }
        }

        return best;
    }

    private static boolean sheltered(ServerPlayer p) {
        BlockPos b = p.blockPosition();
        return MetroService.inMetro(p) || !p.level().canSeeSky(b.above()) && b.getY() < p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, b.getX(), b.getZ()) - 5;
    }

    public static JsonObject json(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        WarData d = WarData.get(server);
        long bank = BankService.now(server);
        long now = server.overworld().getGameTime();
        JsonObject o = new JsonObject();
        o.addProperty("phase", d.phase);
        o.addProperty("aggr", side(d.aggressor));
        o.addProperty("cause", Politics.CAUSES[Math.floorMod(d.cause, Politics.CAUSES.length)][1]);
        o.addProperty("left", Math.max(0L, d.until - bank));
        o.addProperty("day", d.phase == WarData.WAR ? 1L + d.day - d.startedAt / 24000L : 0L);
        o.addProperty("rel", Country.get(server).relations);
        o.addProperty("off", d.off);
        int[] built = ready(server);
        JsonArray rd = new JsonArray();
        for (int v : built) {
            rd.add(v);
        }

        o.add("ready", rd);
        o.addProperty("wait", d.phase == WarData.PEACE ? java.util.Objects.requireNonNullElse(missing(server), "") : "");
        o.addProperty("moodK", d.mood[0]);
        o.addProperty("moodS", d.mood[1]);
        o.addProperty("presK", Politics.president(d, 0));
        o.addProperty("presS", Politics.president(d, 1));
        o.addProperty("wars", d.wars);
        JsonArray deals = new JsonArray();
        Politics.deals(d, bank).forEach(deals::add);
        o.add("deals", deals);
        JsonArray past = new JsonArray();
        for (int i = d.history.size() - 1; i >= 0 && past.size() < 5; i--) {
            past.add(d.history.get(i));
        }

        o.add("past", past);
        o.addProperty("shot", d.shot[0]);
        o.addProperty("hits", d.hits[0]);
        o.addProperty("shotF", d.shot[1]);
        o.addProperty("hitsF", d.hits[1]);
        o.addProperty("def", (int)Math.round(Math.min(60.0, d.defence / 2500.0 * 100.0)));
        o.addProperty("kills", d.kills.getOrDefault(p.getUUID(), 0));
        o.addProperty("igla", IGLA_PRICE);
        o.addProperty("vote", d.votes.getOrDefault(p.getUUID(), -9L) == d.day);
        boolean away = Country.away(p);
        int s = away ? 1 : 0;
        o.addProperty("alert", ON[s]);
        o.addProperty("text", head(s));
        o.addProperty("other", ON[1 - s] ? side(1 - s) + (ON[s] ? ": тоже тревога" : ": сейчас тревога") : "");
        WarEconomy.json(p, d, o, s == 1);
        o.addProperty("away", away);
        o.addProperty("safe", sheltered(p));
        Object[] sh = shelter(p);
        if (sh != null) {
            int[] at = (int[])sh[1];
            o.addProperty("shelter", (String)sh[0]);
            o.addProperty("shelterAt", Guide.where(p, at[0], at[2]));
        }

        JsonArray fly = new JsonArray();
        for (Flight f : FLIGHTS) {
            Targets.Target t = AIM.get(f.id);
            if (t != null && f.kind.raid() && t.foreign() == away && f.down == 0L && fly.size() < 8) {
                JsonObject j = new JsonObject();
                j.addProperty("what", f.kind.title);
                j.addProperty("where", Targets.place(server, t.x(), t.z()));
                j.addProperty("sec", Math.max(0L, (f.t1 - now) / 20L));
                fly.add(j);
            }
        }

        o.add("fly", fly);
        JsonArray fix = new JsonArray();
        for (int i = d.scars.size() - 1; i >= 0 && fix.size() < 12; i--) {
            Scar q = d.scars.get(i);
            if (q.kind != Scar.CAMP && q.foreign == away) {
                JsonObject j = new JsonObject();
                j.addProperty("where", q.where);
                j.addProperty("on", bank >= q.fixAt);
                j.addProperty("left", Math.max(0L, (bank >= q.fixAt ? q.fixEnd : q.fixAt) - bank));
                j.addProperty("at", Guide.where(p, q.x, q.z));
                fix.add(j);
            }
        }

        o.add("fix", fix);
        o.add("hours", Hours.json(p));
        o.addProperty("pass", d.passes.getOrDefault(p.getUUID(), 0L) > bank);
        String why = WarBorder.blocker(p);
        o.addProperty("travel", closed(server) ? (why == null ? "Вам можно ехать: на машине через КПП, с фильтрацией." : why) : "Граница открыта.");
        return o;
    }

    private static int away(ServerPlayer p) {
        return Country.away(p) ? 1 : 0;
    }

    public static String act(ServerPlayer p, int a, int b) {
        MinecraftServer server = p.level().getServer();
        WarData d = WarData.get(server);
        switch (a) {
            case 0: {
                if (d.phase != WarData.WAR && d.phase != WarData.ULTIMATUM) {
                    return "Сбор на ПВО открыт только во время войны.";
                } else if (d.defence >= 1500) {
                    return "Сбор закрыт: на этой войне ПВО усилено до предела. Спасибо!";
                }

                int sum = Math.max(10, Math.min(1000, b));
                String why = Wallet.pay(p, sum, "сбор на ПВО");
                if (why != null) {
                    return why;
                }

                d.defence += sum;
                d.setDirty();
                return "Спасибо! ПВО стало сильнее: +" + (int)Math.round(Math.min(60.0, d.defence / 2500.0 * 100.0)) + "% к перехватам.";
            }
            case 1:
                if (!server.isSingleplayerOwner(p.nameAndId()) && !p.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
                    return "Это решает хозяин мира.";
                }

                d.off = !d.off;
                d.setDirty();
                return d.off ? "Войны выключены: текущий конфликт быстро закончится миром." : "Войны включены.";
            case 2: {
                if (d.votes.getOrDefault(p.getUUID(), -9L) == d.day) {
                    return "Вы уже подписали петицию сегодня.";
                }

                Country c = Country.get(server);
                c.relations = Math.max(0, Math.min(100, c.relations + (b == 0 ? 5 : -7)));
                c.setDirty();
                d.votes.put(p.getUUID(), d.day);
                Politics.mood(d, away(p), b == 0 ? 3 : -4);
                return b == 0 ? "Петиция за мир подписана. Отношения чуть теплее." : "Петиция «Хватит терпеть!» подписана. Отношения стали хуже.";
            }
            case 3: {
                if (d.phase != WarData.WAR && d.phase != WarData.ULTIMATUM) {
                    return "«Иглу» выдают только во время войны.";
                }

                String why = Wallet.pay(p, IGLA_PRICE, "ПЗРК «Игла»");
                if (why != null) {
                    return why;
                }

                ItemStack it = new ItemStack(ModItems.IGLA);
                if (!p.getInventory().add(it)) {
                    p.drop(it, false);
                }

                return "«Игла» у вас. Наведите на шахед, дрон или крылатую ракету и нажмите «использовать».";
            }
            case 4:
                return WarBorder.evacuate(p);
            case 6:
                return WarEconomy.bond(p, d);
            case 7:
                return Politics.donate(p, d);
            case 5: {
                Object[] sh = shelter(p);
                if (sh == null) {
                    return "Метро рядом нет — спуститесь в подвал или встаньте за толстую стену подальше от окон.";
                }

                int[] at = (int[])sh[1];
                GUIDES.put(p.getUUID(), new long[]{at[0], at[1], at[2], server.overworld().getGameTime() + 2400L});
                return "Ведём к укрытию: " + sh[0] + ".";
            }
            default:
                return null;
        }
    }

    // ------------------------------------------------------------------ команды и тесты

    static String debug(MinecraftServer server, String op, int side, Kind kind) {
        WarData d = WarData.get(server);
        long now = BankService.now(server);
        Random rng = new Random(now * 31L + server.getTickCount());
        String wait = missing(server);
        boolean event = !op.equals("status") && !op.equals("stop");
        if (event && wait != null) {
            return "Рано: сначала должны достроиться все дороги, метро и электричка. Сейчас: " + wait + ". Стройка идёт сама — просто играйте.";
        }

        switch (op) {
            case "quarrel":
                if (d.phase != WarData.PEACE) {
                    return "Страны и так в ссоре. Как сейчас: " + status(server, d);
                }

                d.off = false;
                quarrel(server, d, side, rng.nextInt(Politics.CAUSES.length), now + 24000L);
                return "Ссора началась: к границе едут войска, примерно через сутки — ультиматум или мир.";
            case "ultimatum":
                if (d.phase >= WarData.ULTIMATUM) {
                    return "Поздно для ультиматума. Как сейчас: " + status(server, d);
                }

                d.off = false;
                d.aggressor = side;
                ultimatum(server, d, now + 8000L);
                return "Ультиматум выдвинут. Через несколько игровых часов — война (или чудо).";
            case "start":
                if (d.phase == WarData.WAR) {
                    return "Война уже идёт. Как сейчас: " + status(server, d);
                }

                d.off = false;
                if (d.phase == WarData.PEACE) {
                    d.cause = rng.nextInt(Politics.CAUSES.length);
                }

                begin(server, d, side);
                return "Война началась. Первый налёт — примерно через минуту. Закончить: /война мир.";
            case "truce":
                if (d.phase != WarData.WAR) {
                    return "Перемирие бывает только во время войны. Как сейчас: " + status(server, d);
                }

                Politics.truce(server, d, now, 2, rng);
                return "Перемирие на двое суток. Чем кончится — не знает никто.";
            case "meet":
                if (d.phase != WarData.WAR) {
                    return "Президентам пока не о чем спорить лично. Как сейчас: " + status(server, d);
                }

                Politics.meeting(server, d, now, rng);
                return "Президенты встретились — итог в канале «" + Messenger.channelName(Messenger.POLITICS) + "».";
            case "stop":
                if (d.phase == WarData.PEACE) {
                    return "И так мир.";
                } else if (d.phase == WarData.WAR || d.phase == WarData.TRUCE) {
                    Politics.finish(server, d, rng, null);
                } else {
                    calm(server, d, "Кризис улажен: стороны пожали руки", 5L, 45);
                }

                return "Мир. Разрушенное починят бригады.";
            case "wave":
            case "salvo": {
                if (d.phase != WarData.WAR && !testing) {
                    return "Налёты бывают только во время войны: /война начать.";
                }

                int s = side < 0 ? Targets.watchers(server, true).isEmpty() ? 0 : 1 : side;
                String why = op.equals("salvo") ? salvo(server, d, s, 5, false) : wave(server, d, kind, kind == null ? side : s);
                return why == null ? "Летят. Слушайте сирену." : why;
            }
            default:
                return status(server, d) + (wait == null ? "" : " Для войны ещё не готово: " + wait + ".");
        }
    }

    private static String status(MinecraftServer server, WarData d) {
        String[] names = {"мир", "напряжённость", "ультиматум", "война", "перемирие"};
        return names[Math.floorMod(d.phase, 5)] + (d.phase == WarData.WAR ? ", день " + (1L + d.day - d.startedAt / 24000L) + ", налётов " + d.waves : "") + ", разрушений чинят: " + d.scars.stream().filter(q -> q.kind != Scar.CAMP).count()
            + ", в небе: " + debugFlying() + ", отношения " + Country.get(server).relations + ".";
    }

    /** Автотест: удар в точку. */
    public static void debugStrike(ServerLevel level, Kind k, int scar, int x, int y, int z, String where) {
        Launch q = new Launch(level.getGameTime(), k, new Targets.Target(scar, x, y, z, Country.foreignAt(x, z), where, false), 0.0, null, 1.0F);
        ON[q.target.foreign() ? 1 : 0] = true;
        ALERT[q.target.foreign() ? 1 : 0] = level.getGameTime();
        TEXT[q.target.foreign() ? 1 : 0] = k.title + " · курс: " + where;
        launch(level.getServer(), level, WarData.get(level.getServer()), q, level.getGameTime());
    }

    /** Автотест: удар, путь которого проходит над точкой over. */
    public static void debugOver(ServerLevel level, Kind k, int x, int y, int z, double[] over) {
        Launch q = new Launch(level.getGameTime(), k, new Targets.Target(Scar.YARD, x, y, z, Country.foreignAt(x, z), "проверка", false), 0.0, over, 1.0F);
        launch(level.getServer(), level, WarData.get(level.getServer()), q, level.getGameTime());
    }

    /** Автотест: сбить первую цель через ticks. */
    public static void debugDown(ServerLevel level, long ticks) {
        FLIGHTS.stream().filter(f -> f.kind.raid()).findFirst().ifPresent(f -> f.down = level.getGameTime() + ticks);
        dirty = true;
    }

    /** Автотест: все фразы канала о политике. */
    public static List<String> debugPhrases(MinecraftServer server) {
        return Politics.debugAll(WarData.get(server));
    }

    /** Автотест: перемирие кончается прямо сейчас по такому плану. */
    public static void debugPlan(MinecraftServer server, int plan) {
        WarData d = WarData.get(server);
        d.phase = WarData.TRUCE;
        d.plan = plan;
        d.plotter = 1;
        d.stock = 4;
        d.off = false;
        d.ambush = 0L;
        Politics.expired(server, d, BankService.now(server), new Random(plan));
    }

    public static String debugEnd(MinecraftServer server, int id) {
        WarData d = WarData.get(server);
        d.phase = WarData.WAR;
        Politics.end(server, d, new Random(id * 31L), id);
        return Politics.OUTCOMES[id];
    }

    public static String debugMeeting(MinecraftServer server, long seed) {
        WarData d = WarData.get(server);
        d.phase = WarData.WAR;
        Politics.meeting(server, d, BankService.now(server), new Random(seed));
        return "фаза " + d.phase + ", летит волн " + d.waves + ", в очереди " + QUEUE.size();
    }

    /** Автотест: сразу разрушение, без полёта. */
    public static void debugScar(ServerLevel level, int kind, int x, int y, int z, String where) {
        Scars.hit(level, WarData.get(level.getServer()), kind, x, y, z, 5.0, false, where, Kind.BALLISTIC);
    }

    /** Автотест: очистить небо. */
    public static void debugSky() {
        FLIGHTS.clear();
        AIM.clear();
        hush();
        ON[0] = ON[1] = false;
        dirty = true;
    }

    /** Автотест: ближайшая к точке цель такого вида {x, y, z}. */
    public static int[] debugTarget(MinecraftServer server, int kind) {
        Random rng = new Random(5L);
        Targets.Target t = switch (kind) {
            case Scar.STATION -> Targets.station(server, rng);
            case Scar.ROAD -> Targets.road(server, rng, Targets.watchers(server, false));
            case Scar.METRO -> Targets.metro(rng, List.of());
            case Scar.HOME -> Targets.home(server, null, rng, Targets.watchers(server, false));
            case Scar.YARD -> Targets.beside(server, rng, Targets.watchers(server, false));
            case Scar.LAKE -> Targets.place(server, rng, Targets.watchers(server, false), com.mavmavcat.domkredit.road.RoadNet.LAKE);
            case Scar.TOWER -> Targets.place(server, rng, Targets.watchers(server, false), com.mavmavcat.domkredit.road.RoadNet.VIEW);
            case Scar.PLACE -> Targets.place(server, rng, Targets.watchers(server, false), com.mavmavcat.domkredit.road.RoadNet.CAMP);
            case Scar.RAIL -> Targets.rail(server, rng, Targets.watchers(server, false));
            default -> Targets.pick(server, WarData.get(server), rng, true, false);
        };
        return t == null ? null : new int[]{t.x(), t.y(), t.z()};
    }

    /** Ближайшая к точке летящая цель. */
    public static Vec3 debugNear(double x, double z, long now) {
        Vec3 best = null;
        double q = 1.0E9;
        for (Flight f : FLIGHTS) {
            if (f.kind.raid() && f.flying(now)) {
                Vec3 v = f.at(now);
                double d = Math.hypot(v.x - x, v.z - z);
                if (d < q) {
                    q = d;
                    best = v;
                }
            }
        }

        return best;
    }

    /** Проверка: война прямо сейчас, первая волна — через минуту. */
    public static String debugWar(MinecraftServer server) {
        WarData d = WarData.get(server);
        d.off = false;
        begin(server, d, 1);
        d.ambush = 0L;
        return status(server, d);
    }

    /** Проверка: запасы, бой и ближайшая волна. */
    public static String debugPower(MinecraftServer server) {
        WarData d = WarData.get(server);
        return String.format(java.util.Locale.ROOT, "запас %.0f / %.0f, волн %d, бой %s, ответов %d, до волны %d, фаза %d", d.power[0], d.power[1], d.waves, battle < 0L ? "нет" : spent ? "выдохся" : "идёт", volleys, d.nextWave - BankService.now(server), d.phase);
    }

    public static int debugFlying() {
        return (int)FLIGHTS.stream().filter(f -> !f.kind.ours()).count();
    }

    public static Vec3 debugWhere(long now) {
        return FLIGHTS.stream().filter(f -> !f.kind.ours()).findFirst().map(f -> f.at(now)).orElse(null);
    }

}

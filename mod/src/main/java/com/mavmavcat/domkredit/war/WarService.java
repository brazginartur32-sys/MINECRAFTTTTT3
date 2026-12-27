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
    private static int nextId = 1;
    private static boolean dirty;
    /** Автотест: наблюдатели считаются игроками, ПВО не вмешивается. */
    public static boolean testing;
    public static boolean noDefence;

    /** over — дом, над которым пройдёт путь (или null). */
    private record Launch(long at, Kind kind, Targets.Target target, double angle, double[] over) {
    }

    private WarService() {
    }

    public static void onStop() {
        FLIGHTS.clear();
        AIM.clear();
        KILLER.clear();
        QUEUE.clear();
        GUIDES.clear();
        for (int i = 0; i < 2; i++) {
            ALERT[i] = 0L;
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
        if (testing) {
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
        flights(server, level, d, now);
        alerts(server, d, now);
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

        // ещё не взлетевшие тоже в счёт: иначе в начале тревоги отсчёта нет
        for (Launch q : QUEUE) {
            if (q.target.foreign() == (s == 1)) {
                long at = q.at + Flight.duration(q.kind, distance(q.kind));
                eta = eta == 0L ? at : Math.min(eta, at);
            }
        }

        ServerPlayNetworking.send(p, new SkyPayload(ON[s] ? 1 : 0, TEXT[s], eta, l));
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

        for (long at : new long[]{d.energyUntil, d.nightUntil, d.corridorUntil}) {
            if (at > now + 72000L) {
                d.energyUntil = Math.min(d.energyUntil, now);
                d.nightUntil = Math.min(d.nightUntil, now);
                d.corridorUntil = Math.min(d.corridorUntil, now);
            }
        }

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
        switch (d.phase) {
            case WarData.PEACE:
                if (fresh && !d.off && day >= d.quietUntil && missing(server) == null) {
                    int rel = Country.get(server).relations;
                    // первая ссора приходит скорее: иначе её можно ждать неделями
                    double chance = (d.wars == 0 ? 0.16 : 0.07) + Math.max(0, 55 - rel) * 0.009;
                    if (rng.nextDouble() < chance) {
                        quarrel(server, d, rng.nextInt(100) < 50 ? 0 : 1, rng.nextInt(Politics.CAUSES.length), now + 24000L + rng.nextInt(20000));
                    }
                }

                break;
            case WarData.TENSION:
                if (d.off) {
                    calm(server, d, "Кризис улажен: стороны пожали руки", 6L, 45);
                } else if (now >= d.until) {
                    double peace = 0.12 + Country.get(server).relations * 0.004;
                    if (rng.nextDouble() < peace) {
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

                boolean idle = QUEUE.isEmpty() && FLIGHTS.isEmpty() && !ON[0] && !ON[1] && !server.getPlayerList().getPlayers().isEmpty();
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

                if (now >= d.nextWave && idle) {
                    long hour = Math.floorMod(now, 24000L);
                    boolean night = hour > 12500L;
                    if (night && d.nightUntil > now) {
                        // договорились ночью не стрелять
                        d.nextWave = now + 24000L - hour + 600L + rng.nextInt(1500);
                        d.setDirty();
                        break;
                    }

                    wave(server, d, null, -1);
                    d.nextWave = now + (night ? 4000L : 5600L) + rng.nextInt(3600);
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

        d.setDirty();
        Country c = Country.get(server);
        c.relations = 8;
        c.setDirty();
        say(server, d, "🔥 ВОЙНА. {A} начал боевые действия против {Bа}. Следите за каналом «" + Messenger.channelName(Messenger.SKY) + "»", true);
        Messenger.post(server, Messenger.SKY, "Канал работает круглосуточно: пишем, что летит, куда и когда. При тревоге — в метро или в подвал.", true);
        announce(server, side(aggressor) + " начал войну. При сирене прячьтесь: метро и подвалы — лучшее укрытие. Подробности — приложение «Тревога».", ChatFormatting.RED);
        RailService.wartime(true);
    }

    /** Огонь прекращён (Politics уже решила, на сколько и чем это кончится). */
    static void ceasefire(MinecraftServer server, WarData d, String text, String days) {
        d.phase = WarData.TRUCE;
        d.passes.clear();
        d.meetAt = 0L;
        d.ambush = 0L;
        d.setDirty();
        QUEUE.clear();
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
        QUEUE.clear();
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
            // чаще бьют туда, где есть кому это увидеть
            boolean abroad = Targets.watchers(server, true).size() > Targets.watchers(server, false).size();
            s = rng.nextInt(100) < 74 ? (abroad ? 1 : 0) : (abroad ? 0 : 1);
        }

        boolean night = Math.floorMod(BankService.now(server), 24000L) > 12500L;
        long days = Math.max(0L, (BankService.now(server) - d.startedAt) / 24000L);
        List<Kind> l = new ArrayList<>();
        if (only != null) {
            l.add(only);
        } else if (d.waves > 2 && rng.nextInt(100) < 17) {
            // массированный: дроны отвлекают ПВО, ракеты идут следом
            add(l, Kind.SHAHED, 4);
            add(l, Kind.CRUISE, 2);
            add(l, Kind.BALLISTIC, 1 + rng.nextInt(2));
        } else {
            int r = rng.nextInt(100);
            int more = (int)Math.min(2L, days / 2L);
            if (night ? r < 56 : r < 24) {
                add(l, Kind.SHAHED, 2 + rng.nextInt(3) + more);
            } else if (r < (night ? 70 : 42)) {
                add(l, Kind.JET, 1 + rng.nextInt(2) + more / 2);
            } else if (r < (night ? 86 : 68)) {
                add(l, Kind.CRUISE, 1 + rng.nextInt(2) + more / 2);
            } else if (r < (night ? 95 : 86)) {
                add(l, Kind.BALLISTIC, 1 + (rng.nextInt(3) == 0 ? 1 : 0));
            } else {
                add(l, Kind.GLIDE, 1 + rng.nextInt(2));
            }
        }

        return raid(server, d, l, s, false, only != null, rng);
    }

    /** Массированный удар накопленным: n баллистических, а вперёд — дроны, чтобы ПВО было чем заняться. */
    static String salvo(MinecraftServer server, WarData d, int side, int n, boolean crowd) {
        Random rng = new Random(server.overworld().getSeed() + server.getTickCount() * 37L + d.waves * 2003L);
        List<Kind> l = new ArrayList<>();
        add(l, Kind.SHAHED, 2 + rng.nextInt(2));
        add(l, Kind.CRUISE, Math.min(3, 1 + n / 3));
        add(l, Kind.BALLISTIC, Math.max(2, Math.min(7, n)));
        return raid(server, d, l, side, crowd, true, rng);
    }

    private static String raid(MinecraftServer server, WarData d, List<Kind> l, int s, boolean crowd, boolean soon, Random rng) {
        long now = server.overworld().getGameTime();
        double angle = rng.nextDouble() * 1.0 - 0.5;
        long at = now + (soon ? 60L : 160L);
        boolean stationUsed = false;
        boolean homeUsed = false;
        StringBuilder where = new StringBuilder();
        Map<Kind, Integer> count = new java.util.EnumMap<>(Kind.class);
        List<double[]> roofs = Targets.roofs(server, s == 1);
        long first = Long.MAX_VALUE;
        for (Kind k : l) {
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

            stationUsed |= t.kind() == Scar.STATION;
            homeUsed |= t.kind() == Scar.HOME;
            long when = at + (k == Kind.BALLISTIC ? 120L : k == Kind.CRUISE ? 60L : 0L);
            // часть путей проходит прямо над домом игрока
            double[] over = rng.nextInt(100) < 38 && !roofs.isEmpty() ? roofs.get(rng.nextInt(roofs.size())) : null;
            QUEUE.add(new Launch(when, k, t, angle + (rng.nextDouble() - 0.5) * 0.5, over));
            first = Math.min(first, when + Flight.duration(k, distance(k)));
            at += k == Kind.SHAHED ? 50 + rng.nextInt(60) : k == Kind.BALLISTIC ? 14 + rng.nextInt(36) : 30 + rng.nextInt(50);
            count.merge(k, 1, Integer::sum);
            if (where.length() == 0) {
                where.append(Targets.place(server, t.x(), t.z()));
            }
        }

        if (count.isEmpty()) {
            return "Целей не нашлось.";
        }

        d.waves++;
        d.setDirty();
        StringBuilder what = new StringBuilder();
        count.forEach((k, n) -> what.append(what.length() == 0 ? "" : ", ").append(k.many).append(" ×").append(n));
        what.setCharAt(0, Character.toUpperCase(what.charAt(0)));
        ON[s] = true;
        ALERT[s] = now;
        TEXT[s] = what + " · курс: " + where;
        WAVE_SHOT[s] = 0;
        WAVE_HIT[s] = 0;
        dirty = true;
        long sec = Math.max(5L, (first - now) / 20L);
        boolean seen = !Targets.watchers(server, s == 1).isEmpty();
        Messenger.post(server, Messenger.SKY, "🔴 " + side(s) + ": воздушная тревога! " + what + ". Направление — " + where + ", первые цели через ~" + sec + " с. В укрытие!", seen);
        return null;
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
        int s = t.foreign() ? 1 : 0;
        double chance = k.catchChance * (s == 0 ? 1.0 + Math.min(0.6, d.defence / 2500.0) : 1.1);
        if (!noDefence && level.getRandom().nextDouble() < Math.min(0.9, chance)) {
            double u = k == Kind.BALLISTIC ? 0.62 + level.getRandom().nextDouble() * 0.22 : 0.52 + level.getRandom().nextDouble() * 0.34;
            f.down = f.t0 + Math.round((f.t1 - f.t0) * u);
            sam(f, f.x1 - Math.cos(a) * 70.0 + (level.getRandom().nextDouble() - 0.5) * 90.0, f.y1 + 1.0, f.z1 - Math.sin(a) * 70.0 + (level.getRandom().nextDouble() - 0.5) * 90.0);
        }

        FLIGHTS.add(f);
        AIM.put(f.id, t);
        dirty = true;
        boolean seen = Targets.near(Targets.watchers(server, t.foreign()), t.x(), t.z()) < 260.0;
        Messenger.post(
            server, Messenger.SKY, (k == Kind.BALLISTIC ? "🚀 " : k == Kind.SHAHED ? "🛵 " : "🎯 ") + k.title + " → " + Targets.place(server, t.x(), t.z()) + ". Подлёт ≈ " + (f.t1 - now) / 20L + " с.",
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

    // ------------------------------------------------------------------ полёт

    private static void flights(MinecraftServer server, ServerLevel level, WarData d, long now) {
        for (int i = 0; i < FLIGHTS.size(); i++) {
            Flight f = FLIGHTS.get(i);
            if (f.kind == Kind.SAM) {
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
    private static void debris(MinecraftServer server, ServerLevel level, Flight f, boolean foreign) {
        Vec3 m = f.at(f.down);
        Vec3 v = f.heading(f.down);
        double drift = Math.min(26.0, (m.y - f.y1) * 0.35);
        int x = (int)Math.floor(m.x + v.x * drift + level.random.nextInt(9) - 4.0);
        int z = (int)Math.floor(m.z + v.z * drift + level.random.nextInt(9) - 4.0);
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
        q.t1 = f.down + Math.max(14L, Math.round((m.y - y) / Kind.DEBRIS.speed));
        FLIGHTS.add(q);
        AIM.put(q.id, new Targets.Target(Scar.DEBRIS, x, y, z, foreign, Targets.place(server, x, z), false));
        dirty = true;
    }

    /** Вторичная детонация рядом с местом попадания: газ, топливо, трансформаторы. */
    private static void burst(ServerLevel level, Flight f, Targets.Target t, long delay) {
        double a = level.random.nextDouble() * Math.PI * 2.0;
        double q = f.kind.crater * (0.6 + level.random.nextDouble() * 0.5);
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
        if (testing || !noDefence && level.random.nextInt(100) < 45) {
            debris(server, level, f, s == 1);
        }

        d.shot[s]++;
        WAVE_SHOT[s]++;
        d.setDirty();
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
        if (level.hasChunk(t.x() >> 4, t.z() >> 4)) {
            blast(level, new Vec3(t.x() + 0.5, t.y() + 1.0, t.z() + 0.5), f.kind.force);
        }

        Scar scar = Scars.hit(level, d, t.kind(), t.x(), t.y(), t.z(), f.kind.crater, t.foreign(), t.where());
        d.setDirty();
        if (!f.kind.raid()) {
            return;
        }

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

        for (int i = 0; i < again && !noDefence; i++) {
            burst(level, f, t, 26L + i * 34L + level.random.nextInt(24));
        }

        owners(server, d, t, now);
    }

    /** Хозяину дома — сразу и лично: что случилось и что делать. */
    private static void owners(MinecraftServer server, WarData d, Targets.Target t, long now) {
        if (t.kind() == Scar.HOME) {
            UUID who = Targets.owner(server, t.x(), t.z());
            if (who != null) {
                d.lastHome = now;
                tell(server, who, "⚠ Прилетело в ваш дом! Сундуки и вещи целы, бригада отстроит всё, как было, — платить не нужно. Принесите рабочим кирпич или доски, и пойдёт быстрее.");
            }
        } else if (t.kind() == Scar.CITY) {
            Integer id = CityFront.ownedAt(server, t.x(), t.z());
            UUID who = id == null ? null : Country.get(server).owners.get(id);
            if (who != null) {
                d.lastHome = now;
                tell(server, who, "⚠ Прилетело в ваш дом в " + Politics.bent(1, "е") + "! Вещи целы, городская бригада всё восстановит бесплатно.");
            }
        } else if (t.where().contains("у жилого дома")) {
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

    private static void alerts(MinecraftServer server, WarData d, long now) {
        for (int s = 0; s < 2; s++) {
            if (!ON[s]) {
                continue;
            }

            boolean more = false;
            for (Launch q : QUEUE) {
                more |= q.target.foreign() == (s == 1);
            }

            for (Targets.Target t : AIM.values()) {
                more |= t.foreign() == (s == 1);
            }

            if (more) {
                ALERT[s] = Math.max(ALERT[s], now);
            } else if (now - ALERT[s] > 200L) {
                ON[s] = false;
                TEXT[s] = "";
                dirty = true;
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
        o.addProperty("text", TEXT[s]);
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
        Launch q = new Launch(level.getGameTime(), k, new Targets.Target(scar, x, y, z, Country.foreignAt(x, z), where, false), 0.0, null);
        ON[q.target.foreign() ? 1 : 0] = true;
        ALERT[q.target.foreign() ? 1 : 0] = level.getGameTime();
        TEXT[q.target.foreign() ? 1 : 0] = k.title + " · курс: " + where;
        launch(level.getServer(), level, WarData.get(level.getServer()), q, level.getGameTime());
    }

    /** Автотест: удар, путь которого проходит над точкой over. */
    public static void debugOver(ServerLevel level, Kind k, int x, int y, int z, double[] over) {
        Launch q = new Launch(level.getGameTime(), k, new Targets.Target(Scar.YARD, x, y, z, Country.foreignAt(x, z), "проверка", false), 0.0, over);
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

    /** Автотест: очистить небо. */
    public static void debugSky() {
        FLIGHTS.clear();
        AIM.clear();
        QUEUE.clear();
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

    public static int debugFlying() {
        return (int)FLIGHTS.stream().filter(f -> f.kind != Kind.SAM).count();
    }

    public static Vec3 debugWhere(long now) {
        return FLIGHTS.stream().filter(f -> f.kind != Kind.SAM).findFirst().map(f -> f.at(now)).orElse(null);
    }

}

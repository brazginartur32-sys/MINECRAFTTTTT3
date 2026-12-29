package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.Safe;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Жизнь в колонии: кто, когда и с чем подойдёт. Один случай за раз на игрока, повторы — только когда перебраны остальные. */
public final class Life {
    /** Номер действия меню: ответ на вопрос случая. */
    public static final int CHOICE = 900;
    // запрещённое при себе (Record.bag)
    static final int PHONE = 1;
    static final int CARDS = 2;
    static final int UNIFORM = 4;
    static final int PEPPER = 8;
    /** На нём роба колонии (и после побега, пока не переоделся). */
    static final int ROBE = 16;
    // что уже было за срок (Record.past)
    static final int HELLO = 1;
    static final int BOSS = 2;
    static final int RIOT = 4;
    static final int OPER = 8;
    /** Прочитал кодекс в библиотеке. */
    static final int LAWYER = 16;
    static final int WAVED = 16;
    /** Банка сгущёнки из кладовой (Record.bag). */
    static final int MILK = 32;
    // люди: номера в Colony.PEOPLE
    static final int WARDEN = 0;
    static final int ZOYA = 1;
    static final int ZHORA = 2;
    static final int PETROVICH = 4;
    static final int BOYKO = 5;
    static final int KABAN = 8;
    static final int DED = 9;
    static final int LYOHA = 10;
    static final int PROF = 11;
    static final int TOLIK = 12;
    static final int GREY = 13;
    static final int ARKADY = 14;
    static final String[] PASSWORDS = {"Рассрочка", "Ипотека", "Каша", "Кактус", "Процент", "Рукавица", "Свёкла", "Поручитель", "Турник", "Компот"};
    static final String[] STASH = {"под матрасом", "за кирпичом", "в книге", "у Деда в метле"};

    private static final Map<UUID, Event> NOW = new HashMap<>();
    private static final Map<UUID, Integer> REST = new HashMap<>();
    private static final Map<UUID, Map<String, Integer>> SEEN = new HashMap<>();
    /** Счётчики секунд: у стены, без дела, прогул. */
    private static final Map<UUID, int[]> COUNT = new HashMap<>();
    private static final Map<UUID, Vec3> SPOT = new HashMap<>();
    static final int WALL = 0;
    static final int IDLE = 1;
    static final int SHIRK = 2;
    static final int CALM = 3;
    /** Чем занимаются в колонии: здания, у стен которых не ругаются. */
    private static final int[][] INDOORS = {{64, 12, 70, 18}, {45, 14, 59, 22}, {41, 34, 59, 46}, {62, 34, 79, 46}, {82, 18, 96, 30}, {84, 34, 96, 44}, {44, 50, 58, 60}, {80, 13, 92, 17}, {83, 49, 91, 57}};

    private record Kind(String id, int parts, double weight, Predicate<ServerPlayer> can, Function<ServerPlayer, Event> make) {
    }

    /** В бараке наверху: в подвале коек и проходов из этих случаев нет, а на войне наверху никто и не ночует. */
    private static boolean above(ServerPlayer p) {
        return Colony.inBarrack(p) && Colony.local(p)[1] > 0.0 && !LifeWar.war(p.level().getServer());
    }

    private static int bits(int... parts) {
        int m = 0;
        for (int p : parts) {
            m |= 1 << p;
        }

        return m;
    }

    private static final int FREE = bits(Colony.P_FREE);
    private static final int MEALS = bits(Colony.P_FOOD1, Colony.P_FOOD2, Colony.P_FOOD3);
    private static final int WORK = bits(Colony.P_WORK1, Colony.P_WORK2);
    private static final int NIGHT = bits(Colony.P_NIGHT);
    private static final int MORNING = bits(Colony.P_FOOD1);

    private static final List<Kind> KINDS = List.of(
        new Kind("наезд", FREE | MEALS, 3.0, p -> Custody.rec(p).rep < 45 && (Custody.rec(p).marks & Colony.SAFE) == 0 && has(p, GREY) && near(p, GREY, 45), LifeFight::rob),
        new Kind("чужая драка", FREE | MEALS | WORK, 2.0, p -> has(p, TOLIK, ARKADY, DED) && near(p, ARKADY, 34), LifeFight::brawl),
        new Kind("поручение", FREE | MEALS, 2.0, p -> has(p, TOLIK, ARKADY, PROF, DED), LifeDay::errand),
        new Kind("пенальти", FREE, 2.0, p -> has(p, LYOHA) && Colony.box(Colony.local(p), 60, 47, 82, 61), LifeDay::ball),
        new Kind("армрестлинг", FREE, 1.9, p -> has(p, LYOHA, GREY), LifeFun::arm),
        new Kind("двадцать одно", FREE, 1.8, p -> Custody.rec(p).account >= 4 && has(p, DED, ARKADY), LifeFun::cards),
        new Kind("зарядка", FREE | MORNING, 1.5, p -> has(p, BOYKO, LYOHA, TOLIK), LifeFun::drill),
        new Kind("концерт", FREE, 1.7, p -> has(p, LYOHA), LifeFun::song),
        new Kind("кино", FREE, 1.6, p -> has(p, DED, LYOHA, PROF, TOLIK, ARKADY), LifeDay::movie),
        new Kind("посылка", FREE | MEALS, 1.6, p -> has(p, KABAN), LifeDay::parcel),
        new Kind("свидание", FREE | WORK, 1.6, p -> has(p, BOYKO), LifeDay::visit),
        new Kind("живот", FREE | WORK, 1.0, p -> has(p, ZOYA), LifeDay::sick),
        new Kind("опер", FREE | WORK, 1.6, p -> (Custody.rec(p).past & OPER) == 0 && Custody.rec(p).snitch == 0 && has(p, KABAN), LifeDay::oper),
        new Kind("донос", FREE | WORK, 1.4, p -> Custody.rec(p).snitch > 0 && has(p, KABAN), LifeDay::report),
        new Kind("комиссия", FREE | WORK, 1.2, p -> (Custody.rec(p).past & BOSS) == 0 && has(p, WARDEN, KABAN, DED, LYOHA), LifeDay::boss),
        new Kind("бунт", MEALS, 0.9, p -> (Custody.rec(p).past & RIOT) == 0 && has(p, KABAN, GREY, TOLIK, LYOHA, ZHORA), LifeFight::riot),
        new Kind("наряд", FREE | MEALS, 1.2, p -> count(p)[IDLE] > 18 && has(p, KABAN) && near(p, KABAN, 40), LifeDay::broom),
        new Kind("сгущёнка", FREE, 1.7, p -> (Custody.rec(p).marks & (Colony.MILKTIP | Colony.MILKED)) == 0 && Custody.rec(p).rep > -20 && !LifeWar.war(p.level().getServer()) && has(p, LYOHA), Night::tip),
        new Kind("байка", FREE | NIGHT, 1.4, p -> has(p, DED) && Colony.inBarrack(p), LifeDay::story),
        new Kind("станок", WORK, 2.0, p -> has(p, PETROVICH) && Colony.box(Colony.local(p), 83, 19, 95, 29), LifeDay::machine),
        new Kind("храп", NIGHT, 1.2, p -> has(p, LYOHA, GREY) && above(p), LifeDay::snore),
        new Kind("шмон", NIGHT, 2.2, p -> has(p, KABAN, BOYKO, ARKADY, TOLIK, LYOHA) && above(p), LifeFight::search),
        new Kind("фингал", FREE | MEALS | WORK, 9.0, LifeFight::bruised, LifeFight::eye),
        new Kind("тёмная", NIGHT, 6.0, p -> Custody.rec(p).snitch > 1 && has(p, GREY, LYOHA) && above(p), LifeFight::dark)
    );

    private Life() {
    }

    public static void reset() {
        NOW.clear();
        REST.clear();
        SEEN.clear();
        COUNT.clear();
        SPOT.clear();
        Lines.reset();
        LifeFight.reset();
        LifeWar.reset();
        Isolator.reset();
        Breakout.reset();
        Plan.reset();
        Habits.reset();
        Night.reset();
    }

    // ------------------------------------------------------------------ что идёт сейчас

    static Event of(UUID who) {
        return NOW.get(who);
    }

    /** Игрока держат: ведут, положили, посадили — сам он не ходит. */
    static boolean controls(ServerPlayer p) {
        Event e = NOW.get(p.getUUID());
        return e != null && e.esc != null;
    }

    /** Его как раз ведут в карцер. */
    static boolean convoy(ServerPlayer p) {
        Event e = NOW.get(p.getUUID());
        return e != null && e.convoy;
    }

    static boolean firm(ServerPlayer p) {
        Event e = NOW.get(p.getUUID());
        return e != null && e.firm;
    }

    static boolean start(ServerPlayer p, Event e) {
        Event old = NOW.get(p.getUUID());
        if (Custody.scene(p) || old != null && old.firm && !e.firm) {
            e.end();
            return false;
        }

        NOW.put(p.getUUID(), e);
        if (old != null && old != e) {
            old.end();
            // люди, которых старый случай отпустил, могли понадобиться новому
            for (OfficerEntity o : e.lent) {
                o.borrowed = true;
            }
        }

        com.mavmavcat.domkredit.DomKredit.LOGGER.debug("Колония: случай «{}»", e.title);
        return true;
    }

    static void stop(UUID who) {
        Event e = NOW.remove(who);
        if (e != null) {
            e.end();
        }
    }

    /** Занят ли он в чьём-нибудь случае прямо сейчас. */
    static boolean lent(OfficerEntity o) {
        for (Event e : NOW.values()) {
            if (e.lent.contains(o)) {
                return true;
            }
        }

        return Custody.holds(o);
    }

    /** Занят всерьёз: случаем, а не болтовнёй с соседом — от той отвлечётся сразу. */
    public static boolean taken(OfficerEntity o) {
        return o.borrowed && !Habits.busy(o);
    }

    /** Игрок подошёл поговорить: сценка подождёт. */
    public static void talked(ServerPlayer p, OfficerEntity o) {
        if (o.slot >= 200) {
            Habits.talked(p, o);
        }
    }

    static void release(OfficerEntity o) {
        if (lent(o)) {
            return;
        }

        o.borrowed = false;
        o.wild = false;
        if (o.isPuppet()) {
            o.free();
        }

        if (LifeFun.guitar(o.getOffhandItem())) {
            o.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, net.minecraft.world.item.ItemStack.EMPTY);
        }

        o.act(Act.STAND);
        Colony.home(o);
    }

    static String goal(ServerPlayer p) {
        Event e = NOW.get(p.getUUID());
        return e == null ? null : e.goal;
    }

    /** Одеть в робу или вернуть одежду: видят все. */
    static void dress(ServerPlayer p, boolean on) {
        LawData.Record r = Custody.rec(p);
        r.bag = on ? r.bag | ROBE : r.bag & ~ROBE;
        Custody.dirty(p);
        for (ServerPlayer q : p.level().getServer().getPlayerList().getPlayers()) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(q, new com.mavmavcat.domkredit.net.FadePayload(on ? com.mavmavcat.domkredit.net.FadePayload.DRESS : com.mavmavcat.domkredit.net.FadePayload.UNDRESS, p.getUUID().toString()));
        }
    }

    /** Вошёл в игру: кто в робе — видно сразу. */
    public static void onJoin(ServerPlayer p) {
        LawData d = LawData.get(p.level().getServer());
        LawData.Record mine = d.records.get(p.getUUID());
        if (mine != null && (mine.stage == LawData.Record.COLONY && mine.jailed || (mine.bag & ROBE) != 0)) {
            dress(p, true);
        }

        for (ServerPlayer q : p.level().getServer().getPlayerList().getPlayers()) {
            LawData.Record r = d.records.get(q.getUUID());
            if (q != p && r != null && (r.bag & ROBE) != 0) {
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new com.mavmavcat.domkredit.net.FadePayload(com.mavmavcat.domkredit.net.FadePayload.DRESS, q.getUUID().toString()));
            }
        }
    }

    static void leave(ServerPlayer p) {
        Event e = NOW.remove(p.getUUID());
        if (e != null) {
            e.p = p;
            e.end();
        }
    }

    static void tick(MinecraftServer server) {
        for (UUID id : new ArrayList<>(NOW.keySet())) {
            Event e = NOW.get(id);
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive() || p.isRemoved() || p.level() != server.overworld()) {
                NOW.remove(id);
                e.end();
                continue;
            }

            boolean done;
            try {
                done = e.tick(p) || e.r.stage != LawData.Record.COLONY && !e.r.fugitive;
            } catch (RuntimeException x) {
                Safe.report("Колония:" + e.title + ":" + e.step(), x);
                e.show();
                done = true;
            }

            if (done && NOW.get(id) == e) {
                NOW.remove(id);
                Vec3 at = e.esc == null ? null : Scene.ground(e.level, e.esc);
                if (at != null) {
                    e.loose(at);
                }

                e.end();
                REST.put(id, 18 + p.getRandom().nextInt(26));
            }
        }

        LifeWar.tick(server);
        Breakout.tick(server);
        Habits.tick(server);
    }

    // ------------------------------------------------------------------ касания, удары, ответы

    /** Случай в колонии или сцена задержания, где задают вопросы. */
    private static Event now(ServerPlayer p) {
        Event e = NOW.get(p.getUUID());
        return e != null ? e : Custody.event(p);
    }

    public static Menu menu(ServerPlayer p, OfficerEntity npc) {
        Event e = now(p);
        return e == null ? null : e.menu(npc);
    }

    public static void answer(ServerPlayer p, OfficerEntity npc, int i) {
        Event e = now(p);
        if (e != null) {
            e.answer(npc, i);
        }
    }

    /** Нажали на человека рукой: в драке это удар, в случае — его дело. */
    public static boolean poke(ServerPlayer p, OfficerEntity npc) {
        Event e = NOW.get(p.getUUID());
        return e != null && !e.waiting() && e.onHit != null && e.onHit.test(npc);
    }

    /** Ударили кого-то в колонии. Настоящего урона нет: что было дальше, решает случай. */
    static void hit(ServerPlayer p, Entity target) {
        LawData.Record r = Custody.rec(p);
        if (r.stage != LawData.Record.COLONY || Custody.busy(p) || !(target instanceof OfficerEntity o) || r.shizo > 0L) {
            return;
        }

        Event e = NOW.get(p.getUUID());
        if (e != null && e.onHit != null) {
            e.onHit.test(o);
            return;
        }

        int i = o.slot - 200;
        if (i < 0 || i > ARKADY || e != null && e.esc != null) {
            return;
        }

        if (e != null && e.firm) {
            LifeFight.strike(p, e, o);
            return;
        }

        if (taken(o) && (e == null || !e.lent.contains(o))) {
            // занят чужим случаем
            return;
        }

        start(p, i >= DED ? LifeFight.punch(p, i) : LifeFight.guardHit(p, o));
    }

    /** Нажатие на блок: true — случай (или скамейка, турник) его съел. */
    static boolean tap(ServerPlayer p, LawData.Record r, BlockPos pos, int u, int y, int t, BlockState st) {
        Event e = NOW.get(p.getUUID());
        if (e != null) {
            return e.onTap != null && e.onTap.test(pos);
        }

        if (r.shizo > 0L) {
            Isolator.tap(p, st);
            return true;
        }

        if (st.getBlock() instanceof StairBlock && (y == 1 || y == CampusPlan.LOW)) {
            start(p, LifeDay.sit(p, u, y, t, st.getValue(StairBlock.FACING)));
            return true;
        }

        if (Breakout.tap(p, r, pos, u, y, t, st)) {
            return true;
        }

        if (st.is(net.minecraft.world.level.block.Blocks.IRON_BARS) && t == 54 && (u == 66 || u == 67)) {
            start(p, LifeDay.pullups(p));
            return true;
        }

        return false;
    }

    // ------------------------------------------------------------------ каждая секунда

    /** Кому: «Лёхе ногу придавило». */
    static String dative(OfficerEntity o) {
        return switch (o.slot - 200) {
            case DED -> "Деду";
            case LYOHA -> "Лёхе";
            case PROF -> "Профессору";
            case TOLIK -> "Толику";
            case GREY -> "Серому";
            default -> "Аркадию";
        };
    }

    static int[] count(ServerPlayer p) {
        return COUNT.computeIfAbsent(p.getUUID(), k -> new int[4]);
    }

    static boolean has(ServerPlayer p, int... who) {
        for (int i : who) {
            OfficerEntity o = Colony.person(i, p.level());
            if (o == null || taken(o)) {
                return false;
            }
        }

        return true;
    }

    static boolean near(ServerPlayer p, int i, double d) {
        OfficerEntity o = Colony.person(i, p.level());
        return o != null && o.distanceTo(p) < d;
    }

    /** Место рядом с игроком, где человек может стоять и видеть его. */
    static Vec3 beside(ServerLevel level, ServerPlayer p, ModNpc o, double far) {
        Vec3 at = p.getVehicle() instanceof EscortEntity v ? v.position() : p.position();
        for (int i = 0; i < 24; i++) {
            double a = Math.toRadians(p.getYRot() + 90.0 + i * 47.0);
            double d = Math.max(1.4, far - (i / 8) * 0.4);
            Vec3 v = Walk.stand(level, at, new Vec3(Math.cos(a) * d, 0.0, Math.sin(a) * d));
            if (v != null) {
                return v;
            }
        }

        return Walk.beside(level, at, new Vec3(1.0, 0.0, 0.0));
    }

    /** Секунда в колонии (не в карцере): кто что говорит, где игрок стоит и не пора ли чему-нибудь случиться. */
    static void second(ServerPlayer p, LawData.Record r, int part, double[] q) {
        chatter(p, part);
        int[] n = count(p);
        Vec3 was = SPOT.put(p.getUUID(), p.position());
        n[IDLE] = was != null && was.distanceToSqr(p.position()) < 0.3 ? n[IDLE] + 1 : 0;
        Event e = NOW.get(p.getUUID());
        if ((e == null || !e.firm) && !Custody.scene(p) && LifeWar.second(p, r, part, q)) {
            return;
        }

        if (e != null || Custody.busy(p)) {
            n[WALL] = 0;
            return;
        }

        if (wall(p, q, n) || shirk(p, r, part, q, n)) {
            return;
        }

        int rest = REST.merge(p.getUUID(), -1, Integer::sum);
        if ((r.past & HELLO) == 0 && rest < 0 && part != Colony.P_ROLL1 && part != Colony.P_ROLL2 && has(p, DED, TOLIK, GREY) && near(p, DED, 60)) {
            start(p, LifeDay.hello(p));
            return;
        }

        if (rest > 0 || part == Colony.P_ROLL1 || part == Colony.P_ROLL2) {
            return;
        }

        REST.put(p.getUUID(), 6);
        Map<String, Integer> seen = SEEN.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        List<Kind> can = new ArrayList<>();
        int least = Integer.MAX_VALUE;
        for (Kind k : KINDS) {
            if ((k.parts & 1 << part) != 0 && k.can.test(p)) {
                can.add(k);
                least = Math.min(least, seen.getOrDefault(k.id, 0));
            }
        }

        int floor = least;
        can.removeIf(k -> seen.getOrDefault(k.id, 0) > floor);
        // ночью — реже: люди всё-таки спят; и не каждую секунду, а с промежутками
        if (can.isEmpty() || p.getRandom().nextInt(100) >= (part == Colony.P_NIGHT ? 34 : 62)) {
            return;
        }

        double all = 0.0;
        for (Kind k : can) {
            all += weight(k, r);
        }

        double x = p.getRandom().nextDouble() * all;
        for (Kind k : can) {
            x -= weight(k, r);
            if (x <= 0.0) {
                seen.merge(k.id, 1, Integer::sum);
                Event made = k.make.apply(p);
                if (made != null) {
                    start(p, made);
                }

                return;
            }
        }
    }

    /** За кем присматривают, к тому и со шмоном ходят чаще. */
    private static double weight(Kind k, LawData.Record r) {
        return k.id.equals("шмон") ? k.weight * (0.6 + r.sus / 32.0) : k.weight;
    }

    /** Кто-нибудь рядом что-нибудь говорит: над головой, без чата. */
    private static void chatter(ServerPlayer p, int part) {
        if (p.level().getServer().getTickCount() / 20 % 7 != 0) {
            return;
        }

        List<Integer> l = new ArrayList<>();
        for (int i = 0; i <= ARKADY; i++) {
            OfficerEntity o = Colony.person(i, p.level());
            if (o != null && !o.borrowed && !o.isSleeping() && !o.speaking() && o.distanceTo(p) < 10.0F && (i >= DED || o.role() == OfficerEntity.WATCH)) {
                l.add(i);
            }
        }

        if (!l.isEmpty() && p.getRandom().nextInt(3) > 0) {
            int i = l.get(p.getRandom().nextInt(l.size()));
            OfficerEntity o = Colony.person(i, p.level());
            boolean meal = Colony.meal(part) != 0 && i >= DED;
            String s = Lines.pick(p, i < DED ? part == Colony.P_NIGHT ? "guard.night" : "guard.idle" : meal ? "eat.near" : "idle." + i, "n", password(p));
            o.bubble(s);
            if (i < DED) {
                Plan.hear(p, s);
            }
        }
    }

    static String password(ServerPlayer p) {
        return PASSWORDS[(int)Math.floorMod(Custody.day(p.level().getServer()) * 7L + 3L, (long)PASSWORDS.length)];
    }

    // ------------------------------------------------------------------ запретка и прогул

    static boolean indoors(double[] q) {
        for (int[] b : INDOORS) {
            if (Colony.box(q, b[0], b[1], b[2], b[3])) {
                return true;
            }
        }

        return q[1] < -0.6;
    }

    private static boolean wall(ServerPlayer p, double[] q, int[] n) {
        double d = Math.min(Math.min(q[0] - 39.0, 97.0 - q[0]), Math.min(q[2] - 13.0, 62.0 - q[2]));
        if (d > 1.7 || indoors(q) || Breakout.allowed(p, q)) {
            n[WALL] = Math.max(0, n[WALL] - 1);
            return false;
        }

        n[WALL]++;
        if (n[WALL] == 2 || n[WALL] == 5) {
            boolean shot = n[WALL] == 5;
            int i = q[0] < 67 ? 6 : 7;
            OfficerEntity o = Colony.person(i, p.level());
            String s = Lines.pick(p, shot ? "wall.shot" : "wall.warn");
            if (o != null) {
                o.quirk(Act.AIM, 90);
                o.watch(p, 90, true);
                o.sayTo(p, s);
            } else {
                Colony.tell(p, "С вышки: «" + s + "»");
            }

            Scene.title(p, Component.literal(shot ? "ВЫСТРЕЛ В ВОЗДУХ" : "СТОЙ!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Запретная зона. Отойдите от стены.").withStyle(ChatFormatting.YELLOW), 40);
            p.level().playSound(null, p.blockPosition(), shot ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.HOSTILE, 1.6F, shot ? 0.6F : 0.5F);
        } else if (n[WALL] >= 8) {
            n[WALL] = 0;
            start(p, LifeFight.shot(p));
            return true;
        }

        return false;
    }

    private static boolean shirk(ServerPlayer p, LawData.Record r, int part, double[] q, int[] n) {
        boolean work = part == Colony.P_WORK1 || part == Colony.P_WORK2;
        if (!work || r.sewn >= Colony.QUOTA || Colony.box(q, 80, 18, 96, 30) || (r.marks & Colony.EXCUSED) != 0) {
            n[SHIRK] = Math.max(0, n[SHIRK] - 2);
            return false;
        }

        if (++n[SHIRK] == 42 && has(p, KABAN)) {
            n[SHIRK] = -45;
            start(p, LifeDay.refuse(p));
            return true;
        }

        return false;
    }

    // ------------------------------------------------------------------ общее для случаев

    /** С какого уважения к вам прислушиваются и с какого — слушают. */
    static final int KNOWN = 25;
    static final int HEARD = 60;

    static void rep(ServerPlayer p, LawData.Record r, int d) {
        int was = r.rep;
        r.rep = Math.max(-100, Math.min(100, r.rep + d));
        Custody.dirty(p);
        if (d != 0 && was != r.rep) {
            Colony.info(p, (d > 0 ? "Уважение +" : "Уважение −") + Math.abs(d) + " · " + standing(r.rep), d > 0 ? ChatFormatting.GREEN : ChatFormatting.RED);
        }

        if (was < HEARD && r.rep >= HEARD) {
            Colony.tell(p, "Вас слушают! Отряд прикроет один прогул проверки в день, а Толик и Дед берут на четверть меньше.");
            Colony.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.5F, 1.2F);
        } else if (was < KNOWN && r.rep >= KNOWN) {
            Colony.tell(p, "Вас уважают! Толик и Дед берут на четверть меньше, Серый реже лезет.");
            Colony.sound(p, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.2F);
        } else if (was >= KNOWN && r.rep < KNOWN) {
            Colony.tell(p, "Уважения поубавилось: скидок больше нет.");
        }
    }

    /** Цена у своих: уважаемым — на четверть дешевле. */
    static int price(LawData.Record r, int full) {
        return r.rep >= KNOWN ? Math.max(1, full - (full + 3) / 4) : full;
    }

    static String standing(int rep) {
        return rep >= HEARD ? "вас слушают" : rep >= KNOWN ? "вас уважают" : rep > -10 ? "вы как все" : rep > -40 ? "на вас косятся" : "с вами не разговаривают";
    }

    /** Что запретного у игрока сейчас. */
    static List<String> contraband(LawData.Record r) {
        List<String> l = new ArrayList<>();
        if (r.spoon) {
            l.add("Ложка заточенная");
        }

        if (r.rope > 0) {
            l.add("Верёвка из простыней");
        }

        if ((r.bag & PHONE) != 0) {
            l.add("Телефон-малютка");
        }

        if ((r.bag & CARDS) != 0) {
            l.add("Колода карт");
        }

        if ((r.bag & UNIFORM) != 0) {
            l.add("Форма охранника");
        }

        if ((r.bag & PEPPER) != 0) {
            l.add("Пакет перца");
        }

        if ((r.bag & MILK) != 0) {
            l.add("Банка сгущёнки");
        }

        return l;
    }

    /** Повести человека с конвоиром рядом по дороге; параллельно с игроком. */
    static BooleanSupplier march(OfficerEntity guard, OfficerEntity who, List<Vec3> way, double speed, Direction look) {
        com.mavmavcat.domkredit.entity.Track[] t = new com.mavmavcat.domkredit.entity.Track[1];
        double[] s = {0.0};
        return () -> {
            if (who == null || !who.isAlive()) {
                return true;
            }

            ServerLevel level = (ServerLevel)who.level();
            if (t[0] == null) {
                List<Vec3> l = Walk.lay(level, who.position(), way);
                l.add(0, who.position());
                t[0] = new com.mavmavcat.domkredit.entity.Track(l);
                who.act(Act.CUFFED);
            }

            double len = t[0].length();
            s[0] = Math.min(len, s[0] + speed);
            who.stand(t[0].at(s[0]), t[0].yaw(s[0]));
            Walk.open(level, who.position());
            boolean by = Scene.follow(guard, t[0], s[0] + 0.05, 0.72, s[0] - 1.3);
            Grab.act(guard, by && s[0] < len ? Act.HOLD : Act.STAND);
            if (s[0] >= len) {
                if (look != null) {
                    who.look(look.toYRot(), 0.0F);
                }

                return true;
            }

            return false;
        };
    }

    /** Точки на территории: пол первого этажа, если высота не указана. Как между ними пройти, решает Walk. */
    static List<Vec3> way(Event e, double[]... points) {
        List<Vec3> l = new ArrayList<>();
        for (double[] q : points) {
            l.add(Campus.at(e.server, q[0], q.length > 2 ? q[2] : 1.0, q[1]));
        }

        return l;
    }

    /** Двое прибежали и крутят; потом под руки в карцер. Время в карцере пошло. */
    static Event cell(ServerPlayer p, int hours, boolean calmly) {
        Event e = new Event(p, "в ШИЗО");
        toCell(e, hours, calmly, false);
        return e;
    }

    /** Дальше по случаю — карцер. held — игрок уже скручен. */
    static void toCell(Event e, int hours, boolean calmly, boolean held) {
        e.firm = true;
        e.convoy = true;
        OfficerEntity[] g = new OfficerEntity[2];
        boolean[] calm = {calmly};
        int[] down = {0};
        e.run(() -> {
            e.goal = held || calmly ? "Вас ведут в ШИЗО" : "Бежит охрана! Присядьте — ляжете сами";
            g[0] = e.lend(KABAN);
            g[1] = e.lend(BOYKO);
            if (g[1] != null && (g[0] == null || g[1].distanceTo(e.p) < g[0].distanceTo(e.p) - 1.0F)) {
                // крутит тот, кто ближе
                OfficerEntity o = g[0];
                g[0] = g[1];
                g[1] = o;
            }

            e.r.shizo = Math.max(e.r.shizo, hours * Crime.HOUR);
            Habits.rumor(e.p, "taken", null);
            Custody.dirty(e.p);
            if (!held && calmly) {
                e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.HANDS);
            }
        });
        if (!held) {
            // пока не добежали, вы на своих ногах: можно лечь самому, а можно побегать по плацу
            e.then("бегут", 260, null, () -> {
                down[0] = e.crouch() ? down[0] + 1 : 0;
                if (down[0] >= 8 && !calm[0]) {
                    calm[0] = true;
                    if (e.esc == null) {
                        e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.HANDS);
                    }
                }

                boolean a = e.chase(g[0], 2.6, 1.7);
                boolean b = e.chase(g[1], 2.9, 1.7);
                boolean by = a && (b || g[1] == null || g[1].distanceTo(e.p) < 8.0F || e.age > 200);
                if (by && !calm[0] && e.crouch()) {
                    calm[0] = true;
                }

                // охрана могла стоять в двух шагах: крикнули «присядьте» — дайте присесть
                return by && (calm[0] || e.age > 34);
            });
            e.split(() -> {
                closeUp(e, g);
                e.goal = "Вас ведут в ШИЗО";
                if (e.esc == null) {
                    e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), calm[0] ? EscortEntity.HANDS : EscortEntity.STAND);
                } else {
                    e.mode(calm[0] ? EscortEntity.HANDS : EscortEntity.STAND);
                }

                Grab.player(e, () -> g[0], () -> g[1], new Grab.Manner(calm[0], hours >= 6 ? 2 : calm[0] ? 0 : 1), e.line(calm[0] ? "fight.obey" : "fight.baton"), Lines.pick(e.p, "cop.frisk"));
            });
        }

        walkCell(e, () -> g[0], () -> g[1], hours);
    }

    /** Кто не добежал — уже рядом: дальше их ведёт сцена. */
    static void closeUp(Event e, OfficerEntity... g) {
        for (OfficerEntity o : g) {
            if (o != null) {
                if (o.distanceTo(e.p) > 7.0F) {
                    Vec3 v = beside(e.level, e.p, o, 3.0);
                    o.snapTo(v.x, v.y, v.z, o.getYRot(), 0.0F);
                }

                o.wild = false;
                o.puppet();
            }
        }
    }

    /** Шаг в обход стен и сквозь двери — для тех, кто застрял по дороге на пост. true — дошёл. */
    public static boolean stride(com.mavmavcat.domkredit.entity.ModNpc n, Vec3 to, double speed) {
        return Walk.toward(n, to, speed);
    }

    /** Место в строю должно быть свободно: кто на нём застрял — делает шаг в сторону. aside — кого и куда отодвигаем. true — пусто. */
    private static boolean room(Event e, Vec3 spot, int waited, Map<OfficerEntity, Vec3> aside) {
        boolean free = true;
        for (OfficerEntity o : e.level.getEntitiesOfClass(OfficerEntity.class, new net.minecraft.world.phys.AABB(spot, spot).inflate(1.0, 1.5, 1.0), q -> q.isAlive() && !q.settled() && !q.isSleeping())) {
            double dx = o.getX() - spot.x;
            double dz = o.getZ() - spot.z;
            double l = Math.hypot(dx, dz);
            if (l > 0.82) {
                continue;
            }

            free = false;
            if (waited > 16 && !aside.containsKey(o)) {
                // сам не ушёл: вежливо отодвигается — в ту сторону, куда свободно
                if (l < 0.05) {
                    dx = 1.0;
                    dz = 0.0;
                    l = 1.0;
                }

                Vec3 to = Walk.beside(e.level, spot, new Vec3(dx / l * 1.3, 0.0, dz / l * 1.3));
                if (to.distanceTo(spot) < 0.9) {
                    to = Walk.beside(e.level, spot, new Vec3(-dz / l * 1.3, 0.0, dx / l * 1.3));
                }

                o.puppet();
                aside.put(o, to);
            }
        }

        aside.entrySet().removeIf(x -> {
            OfficerEntity o = x.getKey();
            if (!Grab.near(o, x.getValue(), 0.12, spot)) {
                return false;
            }

            back(o, spot);
            return true;
        });
        return free && aside.isEmpty();
    }

    private static void back(OfficerEntity o, Vec3 spot) {
        o.free();
        if (o.post() != null && Math.hypot(o.post().getX() + 0.5 - spot.x, o.post().getZ() + 0.5 - spot.z) < 0.82) {
            // его пост — это и есть ваше место: пусть стоит там, куда отошёл
            o.stay();
        }
    }

    /** Встать в строй своими ногами: сперва место освобождают, потом подходит он сам, руки за спину. */
    static void lineUp(Event e, Vec3 spot, float yaw) {
        e.run(() -> {
            if (e.esc == null) {
                e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.LINE);
            } else {
                e.mode(EscortEntity.LINE);
            }

            e.front = null;
            e.rear = null;
            e.led = EscortEntity.LINE;
        });
        Map<OfficerEntity, Vec3> aside = new HashMap<>();
        e.then("место", 110, null, () -> room(e, spot, e.age, aside));
        e.run(() -> {
            aside.keySet().forEach(o -> back(o, spot));
            aside.clear();
        });
        e.walk(() -> List.of(spot), 0.19);
        e.run(() -> {
            e.pose(spot, yaw, EscortEntity.LINE);
            e.led = EscortEntity.CUFFED;
        });
    }

    /** Под руки в одиночку. hours — на сколько; 0 — досиживать то, что осталось (руки за спину, без наручников). */
    static void walkCell(Event e, Supplier<OfficerEntity> a, Supplier<OfficerEntity> b, int hours) {
        e.run(() -> {
            closeUp(e, a.get(), b.get());
            e.front = b.get();
            e.rear = a.get();
            e.tight = true;
            Scene.title(e.p, Component.literal("ШИЗО").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal(hours > 0 ? Crime.hoursText(hours) + " в одиночке" : "Осталось " + Crime.left(e.r.shizo)), 50);
        });
        // из подвала — сперва наверх и во двор, а там уже прямо
        e.walk(() -> Colony.local(e.p)[1] < -0.6
            ? way(e, new double[]{57.0, 44.6}, new double[]{57.0, 38.5}, new double[]{50.5, 35.6}, new double[]{50.5, 32.6}, new double[]{81.0, 33.0}, new double[]{82.0, 39.5}, new double[]{86.0, 39.5}, new double[]{86.5, 37.0}, new double[]{88.5, 36.5}, new double[]{91.2, 36.5})
            : way(e, new double[]{86.0, 39.5}, new double[]{86.5, 37.0}, new double[]{88.5, 36.5}, new double[]{91.2, 36.5}), hours > 0 ? 0.24 : 0.28);
        e.split(() -> {
            if (!EscortEntity.cuffed(e.led)) {
                // вели без наручников — и снимать нечего
                e.run(() -> {
                    e.speak(a.get(), e.line("shizo.in"));
                    e.letGo();
                }).pause(14);
                return;
            }

            e.run(() -> {
                e.mode(EscortEntity.KNEEL);
                e.speak(a.get(), e.line("shizo.in"));
            }).pause(20);
            Grab.off(e, a::get, null, 90.0F);
        });
        e.stroll(b::get, List.of(Campus.at(e.server, 89.6, 1, 36.5), Campus.at(e.server, 88.5, 1, 36.5), Campus.at(e.server, 86.5, 1, 37.5)), 0.2);
        e.stroll(a::get, List.of(Campus.at(e.server, 89.6, 1, 36.5), Campus.at(e.server, 88.5, 1, 36.5), Campus.at(e.server, 86.5, 1, 38.5)), 0.2);
        e.run(() -> {
            if (hours > 0) {
                e.r.shizo = Math.max(e.r.shizo, hours * Crime.HOUR);
            }

            Custody.dirty(e.p);
            e.goal = null;
            e.sound(SoundEvents.IRON_DOOR_CLOSE, 1.2F, 0.6F);
            Colony.tell(e.p, hours > 0 ? "Штрафной изолятор на " + Crime.hoursText(hours) + ". Стена — перестук с соседом. Дверь — кормушка: покаяться или поспорить. Койка — днём нельзя, но…"
                : "Снова одиночка. Осталось " + Crime.left(e.r.shizo) + ".");
        }).pause(10);
    }

    // ------------------------------------------------------------------ для проверки

    /** Проверка: сценки между людьми — какие бывают, сыграть одну, что идёт сейчас и сколько уже было. */
    public static List<String> debugSkits() {
        return Habits.ids();
    }

    public static boolean debugSkit(ServerPlayer p, String id) {
        return Habits.force(p, id);
    }

    public static String debugPlaying() {
        return Habits.playing();
    }

    public static int debugPlayed() {
        return Habits.played;
    }

    public static String debug(ServerPlayer p) {
        Event e = NOW.get(p.getUUID());
        LawData.Record r = Custody.rec(p);
        return (e == null ? "—" : e.title + "/" + e.step() + (e.waiting() ? "?" : "") + (e.goal == null ? "" : " «" + e.goal + "»")) + " уважение " + r.rep + ", стук " + r.snitch + ", кличка " + r.nick + ", запретное " + contraband(r)
            + ", отдых " + REST.getOrDefault(p.getUUID(), 0);
    }

    public static boolean debugIdle(ServerPlayer p) {
        return !NOW.containsKey(p.getUUID());
    }

    public static boolean debugWaiting(ServerPlayer p) {
        Event e = NOW.get(p.getUUID());
        return e != null && e.waiting();
    }

    public static List<String> debugKinds() {
        List<String> l = new ArrayList<>();
        for (Kind k : KINDS) {
            l.add(k.id);
        }

        return l;
    }

    public static boolean debugStart(ServerPlayer p, String id) {
        for (Kind k : KINDS) {
            if (k.id.equals(id)) {
                Event e = k.make.apply(p);
                return e != null && start(p, e);
            }
        }

        Event e = switch (id) {
            case "привет" -> LifeDay.hello(p);
            case "прогул" -> LifeDay.refuse(p);
            case "запретка" -> LifeFight.shot(p);
            case "шизо" -> cell(p, 1, true);
            case "картошка" -> LifeFun.potato(p);
            default -> null;
        };
        return e != null && start(p, e);
    }

    public static void debugWar(boolean on, int where) {
        LifeWar.debugAlarm(on, where);
    }

    /** Проверка: войну объявили, но тревоги сейчас нет. */
    public static void debugWartime(boolean on) {
        LifeWar.wartime = on;
    }

    /** Проверка: колонию отстроили. */
    public static void debugHeal(ServerPlayer p) {
        LawData d = LawData.get(p.level().getServer());
        com.mavmavcat.domkredit.war.WarService.settle(p.level(), d.cx, d.cz, d.cx + CampusPlan.W, d.cz + CampusPlan.D);
    }

    /** Проверка: ударить или тронуть ближайшего. */
    public static void debugPunch(ServerPlayer p) {
        OfficerEntity best = null;
        for (OfficerEntity o : p.level().getEntitiesOfClass(OfficerEntity.class, p.getBoundingBox().inflate(3.4))) {
            if (best == null || o.distanceTo(p) < best.distanceTo(p)) {
                best = o;
            }
        }

        if (best != null) {
            Vec3 v = best.getEyePosition().subtract(p.getEyePosition());
            p.setYRot((float)Math.toDegrees(Math.atan2(-v.x, v.z)));
            Event e = NOW.get(p.getUUID());
            if (e != null && e.onHit != null) {
                e.onHit.test(best);
            }
        }
    }

    /** Проверка: дойти туда, куда показывает стрелка, и нажать на это место. */
    public static void debugFollow(ServerPlayer p) {
        Vec3 to = com.mavmavcat.domkredit.entity.Guide.last;
        com.mavmavcat.domkredit.entity.Guide.last = null;
        Event e = NOW.get(p.getUUID());
        if (to == null && e != null && !e.lent.isEmpty() && !p.isPassenger()) {
            // смотреть на тех, кто занят случаем
            Vec3 c = Vec3.ZERO;
            for (OfficerEntity o : e.lent) {
                c = c.add(o.position().scale(1.0 / e.lent.size()));
            }

            Vec3 d = c.subtract(p.position());
            p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), java.util.Set.of(), (float)Math.toDegrees(Math.atan2(-d.x, d.z)), 8.0F, true);
        }

        if (to == null || p.isPassenger() || Custody.busy(p)) {
            return;
        }

        if (to.distanceTo(p.position()) > 1.6) {
            for (int i = 0; i < 40; i++) {
                double a = i * 0.8;
                double d = 0.35 + i * 0.05;
                Vec3 v = new Vec3(to.x + Math.cos(a) * d, Math.floor(to.y + 0.01), to.z + Math.sin(a) * d);
                if (p.level().noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(v).deflate(0.02)) && !p.level().getBlockState(BlockPos.containing(v).below()).isAir()) {
                    p.teleportTo(p.level(), v.x, v.y, v.z, java.util.Set.of(), p.getYRot(), 0.0F, true);
                    break;
                }
            }
        }

        if (e != null && e.onTap != null) {
            e.onTap.test(BlockPos.containing(to));
        }
    }

    public static boolean debugHeld(ServerPlayer p) {
        return controls(p);
    }

    public static void debugRest(ServerPlayer p, int seconds) {
        REST.put(p.getUUID(), seconds);
    }
}

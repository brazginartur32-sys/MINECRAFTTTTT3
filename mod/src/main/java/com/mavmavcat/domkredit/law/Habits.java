package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.Safe;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.war.WarData;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Привычки: чем люди колонии заняты сами по себе и как замечают игрока. Сценка — короткая история без него: двое поболтали, поругались,
 * начальник прошёлся, повар позвал к столу. Случай (Event) может забрать участника сценки в ту же секунду.
 */
final class Habits {
    private record Step(int limit, Runnable start, BooleanSupplier done) {
    }

    /** Сценка, часы распорядка и сколько секунд отдыха до такой же. */
    private record Kind(String id, int parts, int gap, Function<ServerPlayer, Skit> make) {
    }

    private static final int FREE = 1 << Colony.P_FREE;
    private static final int MEALS = 1 << Colony.P_FOOD1 | 1 << Colony.P_FOOD2 | 1 << Colony.P_FOOD3;
    private static final int WORK = 1 << Colony.P_WORK1 | 1 << Colony.P_WORK2;
    private static final int ROLL = 1 << Colony.P_ROLL1 | 1 << Colony.P_ROLL2;
    private static final int NIGHT = 1 << Colony.P_NIGHT;

    private static final List<Kind> KINDS = List.of(
        new Kind("слух", FREE | MEALS | WORK, 25, Habits::rumors),
        new Kind("разговор", FREE | MEALS | WORK | ROLL, 12, Habits::talk),
        new Kind("рация", FREE | WORK | MEALS | NIGHT, 80, Habits::radio),
        new Kind("ссора", FREE | MEALS, 150, Habits::quarrel),
        new Kind("обход начальника", FREE | WORK, 170, Habits::warden),
        new Kind("обход врача", FREE | WORK, 160, Habits::doctor),
        new Kind("к столу", MEALS, 60, Habits::dinner),
        new Kind("бельё", WORK, 170, Habits::linen),
        new Kind("строчка", WORK, 55, Habits::master),
        new Kind("спорт", FREE, 110, Habits::sport),
        new Kind("на руках", FREE, 170, Habits::arm),
        new Kind("почта", FREE | MEALS, 190, Habits::mail),
        new Kind("обыск", FREE, 200, Habits::frisk),
        new Kind("вода", NIGHT, 75, Habits::water)
    );

    private static final List<Skit> NOW = new ArrayList<>();
    private static final Map<String, Integer> LAST = new HashMap<>();
    private static final Map<UUID, Eye> EYES = new HashMap<>();
    /** О чём эта пара недавно уже говорила: второй раз — о чём-нибудь другом. */
    private static final ArrayDeque<String> SPOKEN = new ArrayDeque<>();
    private static int next;
    /** Сколько сценок сыграно: для проверки. */
    static int played;

    private Habits() {
    }

    static void reset() {
        NOW.clear();
        LAST.clear();
        EYES.clear();
        SPOKEN.clear();
        next = 0;
    }

    // ------------------------------------------------------------------ сценка

    private static final class Skit {
        final String id;
        final ServerPlayer p;
        final LawData.Record r;
        final ServerLevel level;
        final MinecraftServer server;
        final int part;
        final RandomSource random;
        final List<OfficerEntity> cast = new ArrayList<>();
        private final ArrayDeque<Step> steps = new ArrayDeque<>();
        private Step now;
        private int age;
        private int total;
        /** Разговор не для чужих ушей: при стукаче замолкают. */
        boolean secret;
        /** Каждый такт, пока идёт шаг. */
        Runnable every;

        Skit(String id, ServerPlayer p, OfficerEntity... who) {
            this.id = id;
            this.p = p;
            this.r = Custody.rec(p);
            this.level = p.level();
            this.server = p.level().getServer();
            this.part = Colony.period(this.server);
            this.random = p.getRandom();
            for (OfficerEntity o : who) {
                this.take(o);
            }
        }

        void take(OfficerEntity o) {
            if (!this.cast.contains(o)) {
                this.cast.add(o);
                o.borrowed = true;
            }
        }

        Skit then(int limit, Runnable start, BooleanSupplier done) {
            this.steps.add(new Step(limit, start, done));
            return this;
        }

        Skit run(Runnable r) {
            return this.then(1, r, null);
        }

        Skit pause(int ticks) {
            return this.then(ticks, null, null);
        }

        /** Дойти до места и остаться там с делом act. */
        Skit go(OfficerEntity o, int u, int t, Direction face, double speed, int act) {
            return this.then(420, () -> o.send(Colony.post(this.server, u, 1, t), face.toYRot(), speed, act), o::there);
        }

        /** Подойти к другому на расстояние вытянутой руки и повернуться к нему. */
        Skit near(OfficerEntity o, OfficerEntity to, double far, double speed) {
            return this.then(300, () -> {
                if (o.distanceTo(to) < far + 0.9) {
                    o.stay();
                } else {
                    Vec3 d = o.position().subtract(to.position());
                    Vec3 off = new Vec3(d.x, 0.0, d.z).normalize().scale(far);
                    Vec3 v = Walk.beside(this.level, to.position(), off);
                    o.send(BlockPos.containing(v.x, v.y + 0.1, v.z), yaw(v, to.position()), speed, Act.STAND);
                }

                to.watch(o, 200, !still(to, this.part));
            }, () -> o.there() && o.getNavigation().isDone());
        }

        /** Разговор: реплики через «|», говорят по кругу. */
        Skit talk(String key, OfficerEntity... who) {
            String[] l = Lines.pick(this.p, key, "n", Life.password(this.p)).split("\\|");
            for (int i = 0; i < l.length; i++) {
                String t = l[i].strip();
                int k = i;
                this.then(26 + t.length() * 5 / 4, () -> this.say(who[k % who.length], t, who[(k + 1) % who.length]), null);
            }

            return this;
        }

        void say(OfficerEntity o, String text, OfficerEntity to) {
            int long_ = 40 + text.length() * 3 / 2;
            o.bubble(text, long_);
            if (to != null && to != o) {
                o.watch(to, long_ + 20, !still(o, this.part));
                to.watch(o, long_ + 20, !still(to, this.part));
            }

            if (o.act() == Act.STAND || o.act() == Act.TALK || o.act() == Act.CROSSED || o.act() == Act.BACK && this.part == Colony.P_FREE) {
                o.quirk(text.endsWith("!") && this.random.nextInt(3) > 0 ? this.random.nextBoolean() ? Act.POINT : Act.LOUD : Act.TALK, 18 + text.length());
            }
        }

        void sound(OfficerEntity o, SoundEvent s, float volume, float pitch) {
            this.level.playSound(null, o.getX(), o.getY() + 1.0, o.getZ(), s, SoundSource.NEUTRAL, volume, pitch);
        }

        /** true — кончилась. */
        boolean tick() {
            if (this.p.isRemoved() || !this.p.isAlive() || this.p.level() != this.level || this.r.stage != LawData.Record.COLONY || LifeWar.alarm() || ++this.total > 1700 || Colony.period(this.server) != this.part) {
                return true;
            }

            for (OfficerEntity o : this.cast) {
                if (!o.isAlive() || o.isRemoved()) {
                    return true;
                }
            }

            if (this.secret && this.total % 6 == 0 && this.ears()) {
                return false;
            }

            if (this.now == null) {
                if (this.steps.isEmpty()) {
                    return true;
                }

                this.now = this.steps.poll();
                this.age = 0;
                if (this.now.start != null) {
                    this.now.start.run();
                }
            }

            this.age++;
            if (this.every != null) {
                this.every.run();
            }

            if (this.now != null && (this.age >= this.now.limit || this.now.done != null && this.now.done.getAsBoolean())) {
                this.now = null;
            }

            return false;
        }

        /** Подошёл тот, при ком не разговаривают. */
        private boolean ears() {
            if (!(this.r.snitch > 1 && this.r.rep < 40 || this.r.rep <= -25)) {
                return false;
            }

            for (OfficerEntity o : this.cast) {
                if (o.distanceTo(this.p) < 4.5F && o.hasLineOfSight(this.p)) {
                    this.secret = false;
                    this.steps.clear();
                    this.now = null;
                    for (OfficerEntity k : this.cast) {
                        k.watch(this.p, 70, !still(k, this.part));
                        if (!still(k, this.part)) {
                            k.quirk(Act.CROSSED, 60);
                        }
                    }

                    o.bubble(Lines.pick(this.p, "duet.hush"));
                    this.pause(56);
                    return true;
                }
            }

            return false;
        }

        void end() {
            for (OfficerEntity o : this.cast) {
                let(o);
            }

            this.cast.clear();
        }
    }

    /** Отпустить: сидел — сидит дальше, ушёл с места — вернётся сам. */
    private static void let(OfficerEntity o) {
        if (Life.lent(o)) {
            return;
        }

        o.borrowed = false;
        o.calm();
        if (o.isPuppet()) {
            o.free();
        }

        if (o.slot < 209) {
            Colony.home(o);
        }
    }

    /** Занят делом, от которого не отрываются: сидит, шьёт, стоит в строю. Поворачивает только голову. */
    private static boolean still(OfficerEntity o, int part) {
        return o.settled() || (1 << part & (WORK | ROLL | MEALS)) != 0 && o.slot >= 209;
    }

    private static float yaw(Vec3 from, Vec3 to) {
        return (float)Math.toDegrees(Math.atan2(from.x - to.x, to.z - from.z));
    }

    static boolean busy(OfficerEntity o) {
        for (Skit s : NOW) {
            if (s.cast.contains(o)) {
                return true;
            }
        }

        return false;
    }

    /** Его забирает случай или зовёт игрок: сценка кончается, остальные — по своим делам. */
    static void drop(OfficerEntity o) {
        for (Skit s : new ArrayList<>(NOW)) {
            if (s.cast.remove(o)) {
                NOW.remove(s);
                s.end();
                o.borrowed = false;
                o.calm();
            }
        }
    }

    // ------------------------------------------------------------------ каждый такт и каждая секунда

    static void tick(MinecraftServer server) {
        for (Skit s : new ArrayList<>(NOW)) {
            if (!NOW.contains(s)) {
                continue;
            }

            boolean done;
            try {
                done = s.tick();
            } catch (RuntimeException x) {
                Safe.report("Колония: сценка " + s.id, x);
                done = true;
            }

            if (done && NOW.remove(s)) {
                s.end();
            }
        }

        for (Map.Entry<UUID, Eye> e : EYES.entrySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) {
                e.getValue().crouch(p);
            }
        }
    }

    /** Секунда рядом с игроком: кто его заметил и не пора ли кому-нибудь чем-нибудь заняться. */
    static void second(ServerPlayer p, LawData.Record r, int part) {
        Eye y = EYES.computeIfAbsent(p.getUUID(), k -> new Eye());
        if (LifeWar.alarm()) {
            return;
        }

        int now = p.level().getServer().getTickCount();
        if (r.snitch > y.snitch && y.snitch >= 0) {
            rumor(p, "snitch", null);
        }

        y.snitch = r.snitch;
        if (Life.controls(p) || Custody.scene(p)) {
            y.gape(p, r, part, now);
        } else if (Life.of(p.getUUID()) == null) {
            y.notice(p, r, part, now);
        }

        if (now >= next && NOW.size() < 2) {
            next = now + 60 + p.getRandom().nextInt(70);
            launch(p, part, now);
        }
    }

    private static void launch(ServerPlayer p, int part, int now) {
        List<Kind> l = new ArrayList<>();
        for (Kind k : KINDS) {
            if ((k.parts & 1 << part) != 0 && now - LAST.getOrDefault(k.id, -100000) >= k.gap * 20) {
                l.add(k);
            }
        }

        Collections.shuffle(l, new java.util.Random(p.getRandom().nextLong()));
        // о самом игроке говорят в первую очередь, а к столу зовут, пока каша горячая
        l.sort(java.util.Comparator.comparingInt(k -> k.id.equals("слух") || k.id.equals("к столу") ? 0 : 1));
        for (Kind k : l) {
            if (play(p, k)) {
                return;
            }
        }
    }

    private static boolean play(ServerPlayer p, Kind k) {
        Skit s = k.make.apply(p);
        if (s == null) {
            return false;
        }

        LAST.put(k.id, p.level().getServer().getTickCount());
        NOW.add(s);
        played++;
        return true;
    }

    /** Проверка: сыграть сценку сейчас. */
    static boolean force(ServerPlayer p, String id) {
        for (Kind k : KINDS) {
            if (k.id.equals(id)) {
                return play(p, k);
            }
        }

        return false;
    }

    static List<String> ids() {
        return KINDS.stream().map(Kind::id).toList();
    }

    static String playing() {
        StringBuilder b = new StringBuilder();
        for (Skit s : NOW) {
            b.append(b.isEmpty() ? "" : ", ").append(s.id);
        }

        return b.toString();
    }

    // ------------------------------------------------------------------ кто свободен

    private static OfficerEntity free(ServerPlayer p, int i, double far) {
        OfficerEntity o = Colony.person(i, p.level());
        return o == null || o.borrowed || o.wild || o.isPuppet() || o.isSleeping() || o.speaking() || o.distanceTo(p) > far ? null : o;
    }

    /** Два свободных зэка, поближе к игроку: первый — тот, кто подойдёт. */
    private static OfficerEntity[] pair(ServerPlayer p, int part, int[][] only) {
        List<OfficerEntity[]> l = new ArrayList<>();
        for (int a = Life.DED; a <= Life.ARKADY; a++) {
            for (int b = Life.DED; b <= Life.ARKADY; b++) {
                if (a == b || only != null && !listed(only, a, b)) {
                    continue;
                }

                OfficerEntity x = free(p, a, 34.0);
                OfficerEntity y = free(p, b, 34.0);
                if (x == null || y == null || Math.abs(x.getY() - y.getY()) > 2.0) {
                    continue;
                }

                // сидящий с места не встаёт: к нему подходят
                boolean fixed = still(x, part);
                if (x.distanceTo(y) > (fixed ? still(y, part) ? 5.2 : 3.0 : 26.0) || !fixed && (!x.there() || !y.there() && !y.settled())) {
                    continue;
                }

                l.add(new OfficerEntity[]{x, y});
            }
        }

        if (l.isEmpty()) {
            return null;
        }

        l.sort(java.util.Comparator.comparingDouble(q -> Math.min(q[0].distanceTo(p), q[1].distanceTo(p))));
        return l.get(p.getRandom().nextInt(Math.min(6, l.size())));
    }

    private static boolean listed(int[][] l, int a, int b) {
        for (int[] q : l) {
            if (q[0] == a && q[1] == b) {
                return true;
            }
        }

        return false;
    }

    // ------------------------------------------------------------------ разговоры

    private static Skit talk(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        int part = Colony.period(server);
        OfficerEntity[] w = pair(p, part, null);
        if (w == null) {
            return null;
        }

        int a = w[0].slot - 200;
        int b = w[1].slot - 200;
        int phase = WarService.phase(server);
        RandomSource random = p.getRandom();
        String own = "duet." + a + "." + b;
        String key;
        if ((1 << part & ROLL) != 0) {
            key = "duet.roll";
        } else if ((phase != WarData.PEACE || LifeWar.war(server)) && random.nextInt(100) < 34) {
            key = phase == WarData.TRUCE ? "duet.truce" : LifeWar.war(server) ? "duet.war" : "duet.fear";
        } else if ((1 << part & MEALS) != 0 && random.nextInt(100) < 62) {
            key = "duet.meal";
        } else if ((1 << part & WORK) != 0 && random.nextInt(100) < 62) {
            key = "duet.work";
        } else {
            key = Lines.has(own) && !SPOKEN.contains(own) ? own : "duet.any";
            if (key.equals(own)) {
                SPOKEN.addLast(own);
                if (SPOKEN.size() > 12) {
                    SPOKEN.pollFirst();
                }
            }
        }

        Skit s = new Skit("разговор", p, w);
        s.secret = true;
        if (!still(w[0], part)) {
            s.near(w[0], w[1], 1.7, 0.9);
        }

        s.talk(key, w);
        if ((1 << part & ROLL) != 0) {
            // в строю не болтают
            s.run(() -> {
                OfficerEntity k = free(p, Life.KABAN, 60.0);
                if (k != null && k.there()) {
                    s.take(k);
                    k.watch(w[0], 80, true);
                    k.quirk(Act.POINT, 50);
                    k.bubble(Lines.pick(p, "duet.roll.guard"));
                }
            }).pause(50);
            return s;
        }

        s.run(() -> {
            // свой человек рядом — втянут и его
            if (s.r.rep >= Life.KNOWN && w[1].distanceTo(p) < 5.5F && s.random.nextInt(3) > 0 && Life.of(p.getUUID()) == null) {
                w[1].watch(p, 90, !still(w[1], part));
                w[1].bubble(Lines.pick(p, "duet.you"));
                s.pause(50);
            }
        });
        return s;
    }

    /** О чём в отряде говорят: последнее, что натворил игрок. */
    private static Skit rumors(ServerPlayer p) {
        Eye y = EYES.get(p.getUUID());
        String[] q = y == null ? null : y.rumors.peek();
        if (q == null) {
            return null;
        }

        int part = Colony.period(p.level().getServer());
        OfficerEntity[] w = pair(p, part, null);
        if (w == null || Math.min(w[0].distanceTo(p), w[1].distanceTo(p)) > 16.0F || w[0].title().equals(q[1]) || w[1].title().equals(q[1])) {
            return null;
        }

        y.rumors.poll();
        Skit s = new Skit("слух", p, w);
        s.secret = true;
        if (!still(w[0], part)) {
            s.near(w[0], w[1], 1.7, 0.9);
        }

        String[] l = Lines.pick(p, "rumor." + q[0], "n", q[1], "кого", q[2]).split("\\|");
        for (int i = 0; i < l.length; i++) {
            String t = l[i].strip();
            int k = i;
            s.then(26 + t.length() * 5 / 4, () -> s.say(w[k % 2], t, w[(k + 1) % 2]), null);
        }

        s.run(() -> {
            for (OfficerEntity o : w) {
                o.watch(p, 60, !still(o, part));
            }
        }).pause(30);
        return s;
    }

    /** Новость об игроке: скоро её обсудят. who — о ком ещё речь. */
    static void rumor(ServerPlayer p, String key, OfficerEntity who) {
        ArrayDeque<String[]> l = EYES.computeIfAbsent(p.getUUID(), k -> new Eye()).rumors;
        // вернулся из ШИЗО — что туда забрали, уже не новость
        l.removeIf(q -> q[0].equals(key) || key.equals("back") && q[0].equals("taken"));
        l.addLast(new String[]{key, who == null ? "" : who.title(), who == null ? "" : LifeFight.whom(who)});
        while (l.size() > 3) {
            l.pollFirst();
        }
    }

    /** Инспектор говорит по рации. Кто стоит рядом — слышит, иногда и пароль. */
    private static Skit radio(ServerPlayer p) {
        OfficerEntity k = free(p, Life.KABAN, 30.0);
        if (k == null || k.settled()) {
            return null;
        }

        Skit s = new Skit("рация", p, k);
        s.run(k::stay);
        String[] l = Lines.pick(p, Colony.period(s.server) == Colony.P_NIGHT ? "radio.night" : "radio", "n", Life.password(p)).split("\\|");
        for (int i = 0; i < l.length; i++) {
            String t = l[i].strip();
            boolean mine = i % 2 == 0;
            s.then(30 + t.length() * 5 / 4, () -> {
                k.quirk(Act.RADIO, 40 + t.length() * 5 / 4);
                k.bubble(mine ? t : "Рация: «" + t + "»", 40 + t.length() * 3 / 2);
                s.sound(k, mine ? SoundEvents.NOTE_BLOCK_HAT.value() : SoundEvents.NOTE_BLOCK_SNARE.value(), 0.5F, mine ? 1.6F : 1.9F);
                if (k.distanceTo(p) < 9.0F) {
                    Plan.hear(p, t);
                }
            }, null);
        }

        return s;
    }

    // ------------------------------------------------------------------ ссора, обыск, письмо

    private static void up(OfficerEntity o) {
        if (o.settled()) {
            o.rise();
            o.stay();
        }
    }

    private static Skit quarrel(ServerPlayer p) {
        int part = Colony.period(p.level().getServer());
        OfficerEntity[] w = pair(p, part, new int[][]{{Life.GREY, Life.TOLIK}, {Life.GREY, Life.ARKADY}, {Life.LYOHA, Life.TOLIK}, {Life.ARKADY, Life.TOLIK}, {Life.GREY, Life.LYOHA}, {Life.DED, Life.TOLIK}});
        if (w == null) {
            return null;
        }

        OfficerEntity a = w[0];
        OfficerEntity b = w[1];
        Skit s = new Skit("ссора", p, a, b);
        s.run(() -> {
            up(a);
            up(b);
        }).pause(4);
        s.near(a, b, 1.4, 1.15);
        s.talk("quarrel", a, b);
        int[] n = {0};
        s.then(54, () -> {
            for (OfficerEntity o : w) {
                o.quirk(Act.FIGHT, 60);
            }

            a.watch(b, 260, true);
            b.watch(a, 260, true);
            s.every = () -> {
                n[0]++;
                if (n[0] == 12 || n[0] == 27 || n[0] == 42) {
                    OfficerEntity x = n[0] == 27 ? b : a;
                    OfficerEntity y = x == a ? b : a;
                    x.swing(InteractionHand.MAIN_HAND, true);
                    s.level.broadcastDamageEvent(y, s.level.damageSources().generic());
                }
            };
        }, null);
        s.run(() -> {
            s.every = null;
            OfficerEntity k = free(p, Life.KABAN, 60.0);
            if (k == null || k.distanceTo(a) > 42.0F) {
                // некому разнимать — разойдутся сами
                a.quirk(Act.CROSSED, 60);
                b.quirk(Act.CROSSED, 60);
                s.talk("quarrel.peace", b, a);
                return;
            }

            s.take(k);
            k.stay();
            k.watch(a, 300, true);
            k.quirk(Act.WHISTLE, 26);
            s.sound(k, SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.4F, 1.9F);
            s.pause(22);
            s.run(() -> {
                k.quirk(Act.POINT, 60);
                k.sayTo(p, Lines.pick(p, "quarrel.guard"));
                for (OfficerEntity o : w) {
                    o.watch(k, 40, true);
                    o.quirk(Act.HANDS, 34);
                }
            }).pause(30);
            s.near(k, a, 3.2, 1.2);
            s.run(() -> {
                s.say(k, Lines.pick(p, "quarrel.order"), a);
                a.watch(k, 160, true);
                b.watch(k, 160, true);
            }).pause(26);
            for (int i = 0; i < 6; i++) {
                int c = i;
                s.then(20, () -> {
                    int act = c % 2 == 0 ? Act.SQUAT : Act.STAND;
                    a.quirk(act, 22);
                    b.quirk(act, 22);
                    if (c % 2 == 0) {
                        a.bubble(new String[]{"Раз…", "Два…", "Двадцать!"}[c / 2], 26);
                    } else if (c == 5) {
                        k.bubble(Lines.pick(p, "quarrel.end"));
                    }
                }, null);
            }

            s.pause(30);
        });
        return s;
    }

    private static Skit frisk(ServerPlayer p) {
        OfficerEntity k = free(p, Life.KABAN, 40.0);
        OfficerEntity o = near(p, k, 26.0, true);
        if (k == null || o == null) {
            return null;
        }

        boolean found = p.getRandom().nextInt(3) == 0;
        Skit s = new Skit("обыск", p, k, o);
        s.near(k, o, 1.3, 1.0);
        String[] l = Lines.pick(p, found ? "frisk.found" : "frisk.clean").split("\\|");
        s.run(() -> {
            up(o);
            k.bubble(l[0].strip());
            k.watch(o, 220, true);
            o.watch(k, 30, true);
        }).pause(26);
        s.run(() -> {
            o.watch(null, 0, false);
            o.quirk(Act.SPREAD, 74);
            k.quirk(Act.FRISK, 66);
            s.sound(o, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.6F, 1.0F);
        }).pause(68);
        for (int i = 1; i < l.length; i++) {
            String t = l[i].strip();
            boolean guard = i % 2 == 0;
            int first = i;
            s.then(30 + t.length() * 5 / 4, () -> {
                if (first == 1 && found) {
                    k.hold(Items.STICK, Items.WOODEN_SHOVEL);
                    s.sound(k, SoundEvents.ITEM_PICKUP, 0.6F, 0.8F);
                }

                s.say(guard ? o : k, t, guard ? k : o);
            }, null);
        }

        return s;
    }

    /** Кто из свободных зэков ближе к этому человеку. stands — нужен тот, кто стоит на ногах. */
    private static OfficerEntity near(ServerPlayer p, OfficerEntity to, double far, boolean stands) {
        if (to == null) {
            return null;
        }

        List<OfficerEntity> l = new ArrayList<>();
        for (int i = Life.DED; i <= Life.ARKADY; i++) {
            OfficerEntity o = free(p, i, 40.0);
            if (o != null && o.distanceTo(to) < far && Math.abs(o.getY() - to.getY()) < 2.0 && (o.settled() ? !stands : o.there())) {
                l.add(o);
            }
        }

        return l.isEmpty() ? null : l.get(p.getRandom().nextInt(l.size()));
    }

    private static Skit mail(ServerPlayer p) {
        OfficerEntity k = free(p, Life.KABAN, 40.0);
        OfficerEntity o = near(p, k, 28.0, false);
        if (k == null || o == null) {
            return null;
        }

        int part = Colony.period(p.level().getServer());
        Skit s = new Skit("почта", p, k, o);
        s.run(() -> k.hold(Items.STICK, Items.PAPER));
        s.near(k, o, 1.4, 1.0);
        String[] l = Lines.pick(p, "mail").split("\\|");
        for (int i = 0; i < l.length; i++) {
            String t = l[i].strip();
            int c = i;
            s.then(28 + t.length() * 5 / 4, () -> {
                if (c == 1) {
                    k.hold(Items.STICK, null);
                    s.sound(o, SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.0F);
                    if (!still(o, part)) {
                        o.hold(Items.PAPER);
                        o.quirk(Act.WRITE, 120);
                    }
                }

                s.say(c % 2 == 0 ? k : o, t, c % 2 == 0 ? o : k);
            }, null);
        }

        return s;
    }

    // ------------------------------------------------------------------ вольные

    /** Подполковник вышел подышать. При нём стоят ровно — и вы постойте. */
    private static Skit warden(ServerPlayer p) {
        OfficerEntity w = free(p, Life.WARDEN, 80.0);
        if (w == null || !w.there()) {
            return null;
        }

        int part = Colony.period(p.level().getServer());
        boolean work = (1 << part & WORK) != 0;
        int[][] way = work ? new int[][]{{48, 24}, {61, 24}, {80, 24}, {85, 24}} : new int[][]{{48, 24}, {59, 25}, {64, 30}, {63, 49}};
        Skit s = new Skit("обход начальника", p, w);
        boolean[] said = {false};
        int[] stand = {0, 0};
        s.every = () -> {
            if (s.total % 10 != 0) {
                return;
            }

            for (int i = Life.BOYKO; i <= Life.ARKADY; i++) {
                OfficerEntity o = Colony.person(i, s.level);
                if (o == null || o == w || o.borrowed || !o.vacant() || o.distanceTo(w) > 6.5F || still(o, part)) {
                    continue;
                }

                o.watch(w, 60, true);
                o.quirk(i <= Life.KABAN ? Act.SALUTE : Act.ATTENTION, 60);
                if (!o.speaking() && s.random.nextInt(3) == 0) {
                    o.bubble(Lines.pick(p, i <= Life.KABAN ? "warden.salute" : "warden.hail"));
                }
            }

            // а игрок что?
            if (stand[1] == 0 && w.distanceTo(p) < 8.0F && w.hasLineOfSight(p) && Life.of(p.getUUID()) == null && !Custody.busy(p)) {
                if (!said[0]) {
                    said[0] = true;
                    Colony.info(p, "Начальник рядом: остановитесь и смотрите на него", ChatFormatting.YELLOW);
                }

                Vec3 to = w.getEyePosition().subtract(p.getEyePosition()).normalize();
                boolean still = p.getDeltaMovement().horizontalDistanceSqr() < 0.004 && p.onGround() && !p.isSprinting() && p.getLookAngle().dot(to) > 0.86;
                stand[0] = still ? stand[0] + 1 : 0;
                if (stand[0] >= 5) {
                    stand[1] = 1;
                    s.r.sus = Math.max(0, s.r.sus - 6);
                    Custody.dirty(p);
                    w.watch(p, 60, true);
                    w.sayTo(p, Lines.pick(p, "warden.stood"));
                    rumor(p, "warden", null);
                    Colony.info(p, "Выправка замечена: подозрений меньше", ChatFormatting.GREEN);
                } else if (p.isSprinting() && w.distanceTo(p) < 6.0F) {
                    stand[1] = 2;
                    w.watch(p, 60, true);
                    w.sayTo(p, Lines.pick(p, "warden.run"));
                }
            }
        };
        s.go(w, way[0][0], way[0][1], Direction.EAST, 0.85, Act.BACK);
        s.go(w, way[1][0], way[1][1], Direction.EAST, 0.85, Act.BACK).pause(30);
        s.go(w, way[2][0], way[2][1], Direction.EAST, 0.85, Act.BACK);
        s.run(() -> {
            w.quirk(Act.POINT, 60);
            w.bubble(Lines.pick(p, work ? "warden.work" : "warden.walk"));
        }).pause(70);
        s.go(w, way[3][0], way[3][1], Direction.EAST, 0.85, Act.BACK);
        s.run(() -> {
            if (w.distanceTo(p) < 9.0F && stand[1] == 0 && w.hasLineOfSight(p)) {
                w.watch(p, 70, true);
                w.sayTo(p, Lines.pick(p, s.r.bads > 0 ? "warden.you.bad" : s.r.goods >= 3 ? "warden.you.good" : "warden.you"));
            } else {
                w.bubble(Lines.pick(p, "warden.mumble"));
            }
        }).pause(80);
        return s;
    }

    private static Skit doctor(ServerPlayer p) {
        OfficerEntity z = free(p, Life.ZOYA, 60.0);
        OfficerEntity o = near(p, z, 44.0, false);
        if (z == null || o == null || !z.there()) {
            return null;
        }

        int part = Colony.period(p.level().getServer());
        Skit s = new Skit("обход врача", p, z, o);
        s.near(z, o, 1.3, 1.05);
        s.run(() -> z.quirk(Act.FRISK, 40)).pause(24);
        s.talk("doctor", z, o);
        s.run(() -> {
            z.hold(Items.BOOK);
            z.quirk(Act.WRITE, 60);
        }).pause(56);
        return s;
    }

    /** Повар выходит к дверям и зовёт, пока горячее. */
    private static Skit dinner(ServerPlayer p) {
        OfficerEntity z = free(p, Life.ZHORA, 70.0);
        MinecraftServer server = p.level().getServer();
        long t = Colony.clock(server);
        long since = t - switch (Colony.period(server)) {
            case Colony.P_FOOD1 -> 1000L;
            case Colony.P_FOOD2 -> 6000L;
            default -> 11000L;
        };
        if (z == null || since > 420L || !z.there()) {
            return null;
        }

        Skit s = new Skit("к столу", p, z);
        s.go(z, 70, 35, Direction.NORTH, 1.25, Act.LOUD);
        for (int i = 0; i < 2; i++) {
            s.run(() -> {
                z.sayTo(p, Lines.pick(p, "zhora.call"));
                s.sound(z, SoundEvents.NOTE_BLOCK_COW_BELL.value(), 1.6F, 0.8F);
            }).pause(9);
            s.run(() -> s.sound(z, SoundEvents.NOTE_BLOCK_COW_BELL.value(), 1.6F, 0.8F)).pause(9);
            s.run(() -> s.sound(z, SoundEvents.NOTE_BLOCK_COW_BELL.value(), 1.6F, 1.0F)).pause(50);
        }

        return s;
    }

    /** Люба несёт чистое из прачечной. */
    private static Skit linen(ServerPlayer p) {
        OfficerEntity o = free(p, 3, 80.0);
        if (o == null || !o.there()) {
            return null;
        }

        Skit s = new Skit("бельё", p, o);
        s.go(o, 87, 51, Direction.SOUTH, 1.0, Act.WRITE).pause(50);
        s.run(() -> {
            o.hold(Items.WHITE_WOOL);
            o.bubble(Lines.pick(p, "lyuba.carry"));
        });
        s.go(o, 77, 41, Direction.SOUTH, 0.9, Act.CARRY).pause(20);
        return s;
    }

    /** Мастер ходит за спинами и смотрит, у кого строчка кривая. */
    private static Skit master(ServerPlayer p) {
        OfficerEntity m = free(p, Life.PETROVICH, 60.0);
        if (m == null || LifeWar.broken(p.level().getServer(), LifeWar.FACTORY)) {
            return null;
        }

        List<int[]> l = new ArrayList<>();
        for (int k = 1; k < 6; k++) {
            OfficerEntity o = free(p, Life.DED + k, 60.0);
            if (o != null && o.there() && o.act() == Act.SEW) {
                l.add(new int[]{Life.DED + k, 85 + (k - 1) % 3 * 4, k < 4 ? 23 : 25});
            }
        }

        if (l.isEmpty()) {
            return null;
        }

        int[] q = l.get(p.getRandom().nextInt(l.size()));
        OfficerEntity o = Colony.person(q[0], p.level());
        Skit s = new Skit("строчка", p, m, o);
        s.go(m, q[1], q[2], q[2] == 23 ? Direction.NORTH : Direction.SOUTH, 0.9, Act.BACK).pause(20);
        s.run(() -> m.quirk(Act.POINT, 50));
        s.talk("master", m, o);
        return s;
    }

    // ------------------------------------------------------------------ развлечения

    private static Skit sport(ServerPlayer p) {
        OfficerEntity a = free(p, Life.LYOHA, 60.0);
        int[] who = {Life.TOLIK, Life.GREY, Life.ARKADY};
        OfficerEntity b = free(p, who[p.getRandom().nextInt(3)], 60.0);
        if (a == null || b == null || LifeWar.war(p.level().getServer())) {
            return null;
        }

        int act = p.getRandom().nextBoolean() ? Act.PUSHUP : Act.JACK;
        Skit s = new Skit("спорт", p, a, b);
        s.run(() -> {
            a.send(Colony.post(s.server, 70, 1, 52), 0.0F, 1.1, act);
            b.send(Colony.post(s.server, 74, 1, 52), 0.0F, 1.1, act);
        });
        s.then(500, null, () -> a.there() && b.there()).pause(30);
        String[] l = Lines.pick(p, "sport").split("\\|");
        for (int i = 0; i < l.length; i++) {
            String t = l[i].strip();
            OfficerEntity o = i % 2 == 0 ? a : b;
            s.then(34 + t.length() * 5 / 4, () -> o.bubble(t), null);
        }

        s.run(() -> {
            b.quirk(Act.OUT, 60);
            a.quirk(Act.CHEER, 50);
            a.watch(b, 60, true);
        }).pause(56);
        return s;
    }

    /** Лёха и Серый выясняют, у кого рука крепче, — за столом в столовой. */
    private static Skit arm(ServerPlayer p) {
        OfficerEntity a = free(p, Life.LYOHA, 60.0);
        OfficerEntity b = free(p, Life.GREY, 60.0);
        if (a == null || b == null || LifeWar.broken(p.level().getServer(), LifeWar.CANTEEN)) {
            return null;
        }

        Skit s = new Skit("на руках", p, a, b);
        int u = 76;
        boolean win = p.getRandom().nextBoolean();
        s.run(() -> {
            table(s, a, u, true, Act.SIT);
            table(s, b, u, false, Act.SIT);
        });
        s.then(600, null, () -> a.settled() && b.settled());
        s.run(() -> {
            table(s, a, u, true, Act.ARM);
            table(s, b, u, false, Act.ARM);
        });
        String[] l = Lines.pick(p, "arm.duo").split("\\|");
        for (int i = 0; i < l.length; i++) {
            String t = l[i].strip();
            OfficerEntity o = i % 2 == 0 ? a : b;
            boolean up = i % 2 == 0;
            s.then(34 + t.length() * 5 / 4, () -> {
                o.bubble(t);
                table(s, a, u, true, up ? Act.ARM_UP : Act.ARM_DOWN);
                table(s, b, u, false, up ? Act.ARM_DOWN : Act.ARM_UP);
                s.sound(a, SoundEvents.PLAYER_BREATH, 0.5F, 0.8F);
            }, null);
        }

        s.run(() -> {
            table(s, a, u, true, win ? Act.ARM_UP : Act.ARM_DOWN);
            table(s, b, u, false, win ? Act.ARM_DOWN : Act.ARM_UP);
            s.sound(a, SoundEvents.WOOD_HIT, 1.0F, 0.6F);
            (win ? a : b).bubble(Lines.pick(p, "arm.duo.win"));
        }).pause(60);
        return s;
    }

    private static void table(Skit s, OfficerEntity o, int u, boolean north, int act) {
        o.settle(Colony.post(s.server, u, 1, north ? 36 : 40), Colony.at(s.server, u + 0.5, 1.0, north ? 37.62 : 39.38), north ? 0.0F : 180.0F, act, 1.1);
    }

    // ------------------------------------------------------------------ ночь

    /** Кому-то захотелось пить. */
    private static Skit water(ServerPlayer p) {
        if (LifeWar.war(p.level().getServer()) || LifeWar.broken(p.level().getServer(), LifeWar.BARRACK)) {
            return null;
        }

        List<OfficerEntity> l = new ArrayList<>();
        for (int i = Life.DED; i <= Life.ARKADY; i++) {
            OfficerEntity o = Colony.person(i, p.level());
            if (o != null && !o.borrowed && o.isSleeping() && o.distanceTo(p) < 30.0F) {
                l.add(o);
            }
        }

        if (l.isEmpty()) {
            return null;
        }

        OfficerEntity o = l.get(p.getRandom().nextInt(l.size()));
        Skit s = new Skit("вода", p, o);
        s.run(o::stopSleeping);
        s.go(o, 44, 44, Direction.WEST, 0.75, Act.STAND);
        s.run(() -> o.quirk(Act.YAWN, 60)).pause(56);
        s.run(() -> {
            o.quirk(Act.LOUD, 34);
            s.sound(o, SoundEvents.GENERIC_DRINK.value(), 0.7F, 0.9F);
        }).pause(30);
        s.run(() -> {
            double[] q = Colony.local(p);
            boolean digs = s.r.spoon && Colony.box(q, 42, 36, 45, 38) && q[1] > 0.0;
            boolean guard = Colony.guardInside(s.level);
            if (o.distanceTo(p) < 12.0F) {
                o.watch(p, 60, true);
            }

            o.bubble(Lines.pick(p, digs ? "water.dig" : guard ? "water.guard" : "water"));
        }).pause(60);
        return s;
    }

    // ------------------------------------------------------------------ как замечают игрока

    /** Что отряд помнит об игроке и кто уже с ним поздоровался. */
    private static final class Eye {
        /** Кто здоровался — и в какой день. */
        final Map<Integer, Long> met = new HashMap<>();
        final ArrayDeque<String[]> rumors = new ArrayDeque<>();
        /** До какого такта никто больше не лезет с замечаниями. */
        private int quiet;
        private int stared = -1;
        private int stare;
        /** Кому и до какого такта взгляд уже высказан. */
        private final Map<Integer, Integer> told = new HashMap<>();
        private int running;
        private int runAt;
        private int hurtAt;
        private long healed = -1L;
        /** До какого такта Зоя идёт к раненому; когда попробует снова. */
        private int nursing;
        private int nursed;
        private int snoreAt;
        private boolean low;
        private int snitch = -1;
        private int flips;
        private int flipAt;
        int busyUntil;

        /** Идёт под конвоем, лежит лицом в пол: на такое смотрят все. */
        void gape(ServerPlayer p, LawData.Record r, int part, int now) {
            OfficerEntity best = null;
            for (int i = Life.DED; i <= Life.ARKADY; i++) {
                OfficerEntity o = Colony.person(i, p.level());
                if (o == null || Life.lent(o) || o.isSleeping() || o.wild || o.isPuppet() || o.distanceTo(p) > 13.0F || !o.hasLineOfSight(p)) {
                    continue;
                }

                o.watch(p, 40, !still(o, part));
                if (o.vacant() && !still(o, part) && p.getRandom().nextInt(5) == 0) {
                    o.quirk(p.getRandom().nextBoolean() ? Act.CROSSED : Act.LOOKOUT, 60);
                }

                if (!o.speaking() && (best == null || p.getRandom().nextBoolean())) {
                    best = o;
                }
            }

            if (best != null && now >= this.quiet && p.getRandom().nextInt(3) == 0) {
                this.quiet = now + 90;
                best.bubble(Lines.pick(p, r.rep >= Life.KNOWN ? "gape.friend" : r.snitch > 1 && r.rep < 40 ? "gape.snitch" : "gape"));
            }
        }

        void notice(ServerPlayer p, LawData.Record r, int part, int now) {
            if (p.isSpectator() || Custody.busy(p)) {
                return;
            }

            if (this.nurse(p, part, now) || this.runs(p, now) || this.stares(p, r, part, now) || now < this.quiet) {
                return;
            }

            if (part == Colony.P_NIGHT) {
                this.night(p, now);
                return;
            }

            if ((1 << part & ROLL) != 0 || this.hurt(p, now)) {
                return;
            }

            long day = Custody.day(p.level().getServer());
            for (int i = 0; i <= Life.ARKADY; i++) {
                OfficerEntity o = Colony.person(i, p.level());
                if (o == null || o.distanceTo(p) > 4.6F || o.borrowed || o.isSleeping() || o.speaking() || o.wild || o.isPuppet() || this.met.getOrDefault(i, -1L) == day || !Eyes.sees(o, p, 6.0)) {
                    continue;
                }

                this.met.put(i, day);
                this.greet(p, r, part, now, o, i);
                return;
            }
        }

        private void greet(ServerPlayer p, LawData.Record r, int part, int now, OfficerEntity o, int i) {
            boolean stands = !still(o, part);
            o.watch(p, 70, stands);
            this.quiet = now + 90 + p.getRandom().nextInt(60);
            String key;
            int act = Act.WAVE;
            if (i < Life.DED) {
                boolean watch = i >= Life.BOYKO;
                key = watch ? r.sus >= 50 ? "hi.guard.sus" : "hi.guard" : "hi." + i;
                act = watch ? r.sus >= 50 ? Act.POINT : Act.BACK : i == Life.ZHORA ? Act.WAVE : Act.STAND;
            } else if (r.snitch > 1 && r.rep < 40) {
                key = "hi.snitch";
                act = Act.CROSSED;
            } else if (r.rep >= Life.KNOWN) {
                key = "hi.known";
            } else if (r.rep <= -10) {
                key = "hi.cold";
                act = Act.CROSSED;
            } else {
                key = "hi.plain";
                act = p.getRandom().nextBoolean() ? Act.WAVE : Act.STAND;
            }

            o.bubble(Lines.pick(p, key));
            if (stands && act != Act.STAND && o.vacant()) {
                o.quirk(act, 44);
            }
        }

        /** Бегом по зоне при охране. Не наказывают, но кричат. */
        private boolean runs(ServerPlayer p, int now) {
            if (!p.isSprinting() || now < this.runAt) {
                this.running = 0;
                return false;
            }

            OfficerEntity by = null;
            for (int i : new int[]{Life.KABAN, Life.BOYKO, Life.WARDEN}) {
                OfficerEntity o = Colony.person(i, p.level());
                if (by == null && o != null && !Life.taken(o) && !o.speaking() && Eyes.sees(o, p, 15.0)) {
                    by = o;
                }
            }

            this.running = by == null ? 0 : this.running + 1;
            if (this.running < 2) {
                return false;
            }

            this.running = 0;
            this.runAt = now + 1100;
            this.quiet = now + 80;
            by.watch(p, 60, true);
            if (by.vacant()) {
                by.quirk(Act.POINT, 44);
            }

            by.sayTo(p, Lines.pick(p, "run.guard"));
            return true;
        }

        /** Уставился на человека: спросят, чего надо. Серый спросит дважды. */
        private boolean stares(ServerPlayer p, LawData.Record r, int part, int now) {
            if (now < this.busyUntil) {
                this.stare = 0;
                return false;
            }

            int at = -1;
            Vec3 look = p.getLookAngle();
            for (int i = 0; i <= Life.ARKADY && at < 0; i++) {
                OfficerEntity o = Colony.person(i, p.level());
                if (o != null && !o.isSleeping() && !Life.taken(o) && o.distanceTo(p) < 3.8F && look.dot(o.getEyePosition().subtract(p.getEyePosition()).normalize()) > 0.975 && o.hasLineOfSight(p)) {
                    at = i;
                }
            }

            this.stare = at >= 0 && at == this.stared ? this.stare + 1 : 0;
            this.stared = at;
            if (at < 0 || this.stare < 4) {
                return false;
            }

            OfficerEntity o = Colony.person(at, p.level());
            if (at == Life.GREY && this.stare == 9 && r.rep < 45 && (r.marks & Colony.SAFE) == 0 && (1 << part & (FREE | MEALS)) != 0 && Life.has(p, Life.GREY)) {
                // предупреждал же
                this.stare = -30;
                Life.start(p, LifeFight.rob(p));
                return true;
            }

            if (this.told.getOrDefault(at, 0) > now) {
                return false;
            }

            this.told.put(at, now + 900);
            this.quiet = now + 80;
            o.watch(p, 80, !still(o, part));
            if (o.vacant() && !still(o, part)) {
                o.quirk(at == Life.GREY ? Act.FIGHT : Act.CROSSED, 50);
            }

            o.bubble(Lines.pick(p, at == Life.GREY ? "stare.grey" : at >= Life.DED ? "stare" : at >= Life.BOYKO ? "stare.guard" : "stare.staff"));
            return true;
        }

        /**
         * Зоя видит раненого: бросает свои дела, подходит сама и перевязывает. Раз в день.
         * Смотрят на неё при этом или нет — без разницы: человеку больно.
         */
        private boolean nurse(ServerPlayer p, int part, int now) {
            OfficerEntity z = Colony.person(Life.ZOYA, p.level());
            long day = Custody.day(p.level().getServer());
            boolean done = this.healed == day;
            boolean hurt = p.getHealth() < p.getMaxHealth() - 3.0F;
            if (this.nursing > 0) {
                if (now >= this.nursing || z == null || Life.lent(z) || !done && (!hurt || LifeWar.alarm() || z.distanceTo(p) > 16.0F)) {
                    this.nursing = 0;
                    this.nursed = now + 500;
                    if (z != null && !Life.lent(z)) {
                        Colony.home(z);
                    }

                    return false;
                }

                if (done) {
                    return false;
                }

                if (z.distanceTo(p) > 2.7F) {
                    z.send(net.minecraft.core.BlockPos.containing(Life.beside(p.level(), p, z, 1.5)), z.getYRot(), 1.25);
                    z.watch(p, 40, true);
                    return true;
                }

                this.healed = day;
                this.nursing = now + 70;
                this.quiet = now + 120;
                z.getNavigation().stop();
                z.watch(p, 90, true);
                z.quirk(Act.FRISK, 46);
                z.sayTo(p, Lines.pick(p, "zoya.heal"));
                p.heal(9.0F);
                Colony.sound(p, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.7F, 1.4F);
                Colony.info(p, "Зоя перевязала. Раз в день — бесплатно", ChatFormatting.GREEN);
                return true;
            }

            if (done || !hurt || now < this.nursed || part == Colony.P_NIGHT || z == null || Life.lent(z) || LifeWar.alarm() || z.distanceTo(p) > 10.0F || !z.hasLineOfSight(p)) {
                return false;
            }

            drop(z);
            this.nursing = now + 260;
            z.watch(p, 60, true);
            if (z.distanceTo(p) > 2.7F) {
                z.bubble(Lines.pick(p, "zoya.see"));
            }

            return true;
        }

        private boolean hurt(ServerPlayer p, int now) {
            if (p.getHealth() > p.getMaxHealth() * 0.45F || now < this.hurtAt) {
                return false;
            }

            for (int i = Life.DED; i <= Life.ARKADY; i++) {
                OfficerEntity o = Colony.person(i, p.level());
                if (o != null && !o.borrowed && !o.isSleeping() && !o.speaking() && o.distanceTo(p) < 6.0F && o.hasLineOfSight(p)) {
                    this.hurtAt = now + 1500;
                    this.quiet = now + 80;
                    o.watch(p, 70, !o.settled());
                    o.bubble(Lines.pick(p, "hurt.see"));
                    return true;
                }
            }

            return false;
        }

        /** Ночь: храпят, ворочаются, шикают на того, кто топает. */
        private void night(ServerPlayer p, int now) {
            List<OfficerEntity> l = new ArrayList<>();
            for (int i = Life.DED; i <= Life.ARKADY; i++) {
                OfficerEntity o = Colony.person(i, p.level());
                if (o != null && o.isSleeping() && !o.speaking() && o.distanceTo(p) < 11.0F && Math.abs(o.getY() - p.getY()) < 3.0) {
                    l.add(o);
                }
            }

            if (l.isEmpty()) {
                return;
            }

            OfficerEntity o = l.get(p.getRandom().nextInt(l.size()));
            if (!p.isSleeping() && (p.isSprinting() || !p.onGround())) {
                this.quiet = now + 260;
                o.bubble(Lines.pick(p, "night.hush"));
            } else if (now >= this.snoreAt) {
                this.snoreAt = now + 130 + p.getRandom().nextInt(160);
                o.bubble(Lines.pick(p, "snore"));
                p.level().playSound(null, o.blockPosition(), SoundEvents.FOX_SNIFF, SoundSource.NEUTRAL, 0.35F, 0.5F);
            }
        }

        /** Присел несколько раз подряд — здешнее приветствие. Кто рядом, присядет в ответ. */
        void crouch(ServerPlayer p) {
            boolean now = p.isCrouching();
            if (now == this.low) {
                return;
            }

            this.low = now;
            int t = p.level().getServer().getTickCount();
            if (t - this.flipAt > 60) {
                this.flipAt = t;
                this.flips = 0;
            }

            if (++this.flips < 6 || LifeWar.alarm() || Life.of(p.getUUID()) != null || Custody.busy(p)) {
                return;
            }

            this.flips = 0;
            this.flipAt = t;
            for (int i = 0; i <= Life.ARKADY; i++) {
                OfficerEntity o = Colony.person(i, p.level());
                if (o != null && o.distanceTo(p) < 4.5F && !Life.taken(o) && o.vacant() && !o.speaking()) {
                    o.watch(p, 80, true);
                    o.quirk(Act.SQUAT, i >= Life.DED ? 40 : 1);
                    o.bubble(Lines.pick(p, i >= Life.DED ? "mimic" : "mimic.guard"));
                    this.quiet = t + 100;
                    return;
                }
            }
        }
    }

    /** Игрок заговорил с человеком сам: сценка подождёт, а взгляд — не наглость. */
    static void talked(ServerPlayer p, OfficerEntity o) {
        drop(o);
        o.watch(p, 120, !o.settled());
        Eye y = EYES.get(p.getUUID());
        if (y != null) {
            y.busyUntil = p.level().getServer().getTickCount() + 200;
            y.met.put(o.slot - 200, Custody.day(p.level().getServer()));
        }
    }
}

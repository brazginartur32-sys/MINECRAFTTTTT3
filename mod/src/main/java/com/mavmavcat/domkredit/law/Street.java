package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import com.mavmavcat.domkredit.entity.ResidentEntity;
import com.mavmavcat.domkredit.rail.CityNpcEntity;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

/**
 * Улица: соседи и жители Штайнбурга видят, что творится рядом. Останавливаются поглазеть, когда кого-то крутят,
 * снимают на телефон, шарахаются от драки, шепчутся про того, кто в розыске, здороваются и встречают после отсидки.
 * Между собой тоже болтают: о погоде, курсе и соседях.
 */
public final class Street {
    private static final double SEE = 15.0;
    /** Сцены, на которые оборачиваются. */
    private static final Set<String> SHOW = Set.of("задержание", "поймали", "ночной патруль", "драка в Штайнбурге", "высылка", "маски-шоу", "явка с повинной");
    /** До какого такта улица молчит: иначе все говорят разом. */
    private static final Map<UUID, Integer> QUIET = new HashMap<>();
    /** С кем сегодня уже поздоровались или пошептались: игрок → житель → день. */
    private static final Map<UUID, Map<UUID, Long>> MET = new HashMap<>();
    /** Сцена, на которую уже обернулись, и сказал ли полицейский «расходимся». */
    private static final Map<UUID, Scene> SEEN = new HashMap<>();
    private static final Map<UUID, Scene> SHOOED = new HashMap<>();
    private static final List<Chat> CHATS = new ArrayList<>();
    /** Для проверки: сколько раз улица что-то сказала. */
    static int said;

    private Street() {
    }

    static void reset() {
        QUIET.clear();
        MET.clear();
        SEEN.clear();
        SHOOED.clear();
        CHATS.clear();
        said = 0;
    }

    static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        for (Iterator<Chat> it = CHATS.iterator(); it.hasNext(); ) {
            if (it.next().over(now)) {
                it.remove();
            }
        }

        if (now % 10 != 7) {
            return;
        }

        SEEN.values().removeIf(Scene::over);
        SHOOED.values().removeIf(Scene::over);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isAlive() || p.isSpectator()) {
                continue;
            }

            Scene s = Custody.current(p);
            if (s != null) {
                if (SHOW.contains(s.title)) {
                    show(p, s, now);
                }
            } else if (Patrol.active(p.getUUID()) && p.isSprinting()) {
                chase(p, now);
            } else if (now % 20 == 7) {
                pass(p, now);
                if (now % 100 == 7) {
                    chat(p, now);
                }
            }
        }
    }

    /** Свободные прохожие вокруг: не в поезде, не в сцене. */
    static List<ModNpc> people(ServerPlayer p, double far) {
        return p.level().getEntitiesOfClass(
            ModNpc.class,
            p.getBoundingBox().inflate(far, 5.0, far),
            n -> (n instanceof CityNpcEntity || n instanceof ResidentEntity) && n.isAlive() && !n.isPuppet() && !n.isPassenger() && !n.isSleeping() && n.distanceTo(p) < far
        );
    }

    static boolean quiet(ServerPlayer p, int now) {
        return QUIET.getOrDefault(p.getUUID(), 0) > now;
    }

    static void say(ServerPlayer p, ModNpc who, String key, int now, int pause, Object... more) {
        String line = Lines.pick(p, key, more);
        who.bubble(line);
        QUIET.put(p.getUUID(), now + line.length() + pause);
        said++;
    }

    private static void film(ModNpc n, int ticks) {
        n.gesture(Act.FILM, ticks, ModItems.PHONE);
    }

    // ------------------------------------------------------------------ задержание

    private static void show(ServerPlayer p, Scene s, int now) {
        Entity at = s.esc != null && !s.esc.isRemoved() ? s.esc : p;
        boolean first = SEEN.put(p.getUUID(), s) != s;
        List<ModNpc> l = new ArrayList<>();
        for (ModNpc n : people(p, SEE)) {
            if (sees(n, at, s)) {
                l.add(n);
            }
        }

        if (l.isEmpty()) {
            return;
        }

        RandomSource r = p.getRandom();
        for (ModNpc n : l) {
            boolean fresh = !n.gaping();
            n.gape(at, 40);
            if (fresh || !n.gesturing() && r.nextInt(9) == 0) {
                react(n, r);
            }
        }

        if (first) {
            QUIET.put(p.getUUID(), now + 24);
        } else if (!quiet(p, now)) {
            Collections.shuffle(l);
            for (ModNpc n : l) {
                if (!n.speaking()) {
                    say(p, n, Country.away(p) ? "street.arrest.de" : "street.arrest", now, 34 + r.nextInt(50));
                    break;
                }
            }
        }

        if (l.size() > 1 && SHOOED.get(p.getUUID()) != s && s.age > 90 && r.nextInt(4) == 0) {
            for (ModNpc c : s.cast) {
                if (c instanceof PoliceEntity && c.isAlive() && !c.speaking()) {
                    SHOOED.put(p.getUUID(), s);
                    say(p, c, Country.away(p) ? "street.cop.de" : "street.cop", now, 30);
                    break;
                }
            }
        }
    }

    /** Лежащего за клумбой не видно — зато видно тех, кто над ним наклонился. */
    private static boolean sees(ModNpc n, Entity at, Scene s) {
        if (n.hasLineOfSight(at)) {
            return true;
        }

        for (ModNpc c : s.cast) {
            if (c.isAlive() && !c.isPassenger() && c.distanceTo(at) < 5.0F && n.hasLineOfSight(c)) {
                return true;
            }
        }

        return false;
    }

    private static void react(ModNpc n, RandomSource r) {
        int k = r.nextInt(100);
        if (k < 42) {
            film(n, 90 + r.nextInt(120));
        } else if (k < 62) {
            n.gesture(Act.CROSSED, 80 + r.nextInt(80), null);
        } else if (k < 80) {
            n.gesture(Act.POINT, 34, null);
        } else if (k < 88) {
            n.gesture(Act.BACK, 80, null);
        }
    }

    // ------------------------------------------------------------------ погоня

    private static void chase(ServerPlayer p, int now) {
        ModNpc loud = null;
        for (ModNpc n : people(p, 13.0)) {
            if (!n.hasLineOfSight(p)) {
                continue;
            }

            if (!n.gaping() && !n.gesturing() && p.getRandom().nextInt(3) == 0) {
                n.gesture(p.getRandom().nextBoolean() ? Act.POINT : Act.CHEER, 30, null);
            }

            n.gape(p, 26);
            if (!n.speaking() && (loud == null || n.distanceToSqr(p) < loud.distanceToSqr(p))) {
                loud = n;
            }
        }

        if (loud != null && !quiet(p, now)) {
            say(p, loud, "street.chase", now, 40);
        }
    }

    // ------------------------------------------------------------------ драка

    /** Игрок кого-то ударил: пострадавший закрывается, остальные кричат, снимают и зовут полицию. */
    static void fight(ServerPlayer p, Entity victim) {
        int now = p.level().getServer().getTickCount();
        if (victim instanceof ModNpc v && !v.isPuppet() && (v instanceof CityNpcEntity || v instanceof ResidentEntity)) {
            v.gape(p, 60);
            v.gesture(Act.COWER, 36, null);
        }

        crowd(p, victim, "street.fight", now);
    }

    /** Ломает чужое или городское среди бела дня: оборачиваются, снимают, стыдят и зовут полицию. */
    static void vandal(ServerPlayer p) {
        crowd(p, null, Country.away(p) ? "street.vandal.de" : "street.vandal", p.level().getServer().getTickCount());
    }

    private static void crowd(ServerPlayer p, Entity victim, String key, int now) {
        RandomSource r = p.getRandom();
        ModNpc loud = null;
        for (ModNpc n : people(p, 13.0)) {
            if (n == victim || !n.hasLineOfSight(p)) {
                continue;
            }

            n.gape(p, 70);
            int k = r.nextInt(100);
            if (k < 34) {
                film(n, 80);
            } else if (k < 60) {
                n.gesture(Act.POINT, 40, null);
            } else if (k < 78) {
                n.gesture(Act.PHONE, 80, ModItems.PHONE);
            } else {
                n.gesture(Act.HANDS, 40, null);
            }

            if (!n.speaking() && (loud == null || r.nextInt(3) == 0)) {
                loud = n;
            }
        }

        if (loud != null && !quiet(p, now)) {
            say(p, loud, key, now, 30);
        }
    }

    // ------------------------------------------------------------------ мимо

    private static String hello(ServerPlayer p) {
        long h = (p.level().getDayTime() / 1000L + 6L) % 24L;
        return h < 5L || h >= 22L ? "Доброй ночи" : h < 11L ? "Доброе утро" : h < 18L ? "Добрый день" : "Добрый вечер";
    }

    /** Игрок идёт мимо: здороваются, шепчутся, встречают. Каждый — раз в день. */
    private static void pass(ServerPlayer p, int now) {
        if (p.isPassenger() || p.isInvisible() || quiet(p, now) || LawService.jailed(p)) {
            return;
        }

        if (President.is(p)) {
            Fame.street(p, now);
            return;
        }

        MinecraftServer server = p.level().getServer();
        LawData.Record r = LawData.get(server).records.get(p.getUUID());
        boolean away = Country.away(p);
        boolean sought = r != null && (away ? Abroad.sought(p) : LawService.wanted(p));
        long since = r == null || r.back == 0L ? 99L : Custody.day(server) - r.back;
        long day = p.level().getDayTime() / 24000L;
        Map<UUID, Long> met = MET.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        for (ModNpc n : people(p, sought ? 8.0 : 5.5)) {
            // тот, с кем стоят лицом к лицу за прилавком, и так занят делом
            boolean clerk = n instanceof CityNpcEntity c && c.role() != CityNpcEntity.RESIDENT;
            if (clerk || n.speaking() || n.gaping() || met.getOrDefault(n.getUUID(), -1L) == day * 2L + (sought ? 1L : 0L) || !n.hasLineOfSight(p)) {
                continue;
            }

            met.put(n.getUUID(), day * 2L + (sought ? 1L : 0L));
            RandomSource random = p.getRandom();
            if (sought) {
                if (random.nextInt(100) < 55) {
                    n.gape(p, 60);
                    if (random.nextInt(3) == 0) {
                        n.gesture(Act.PHONE, 90, ModItems.PHONE);
                    }

                    say(p, n, "street.wanted", now, 110);
                    return;
                }
            } else if (!away && since <= 2L) {
                n.gape(p, 60);
                n.gesture(Act.WAVE, 34, null);
                say(p, n, "street.back", now, 60);
                return;
            } else if (n instanceof ResidentEntity || random.nextInt(100) < 24) {
                n.gape(p, 44);
                n.gesture(Act.WAVE, 34, null);
                say(p, n, away ? "street.hello.de" : "street.hello", now, 90, "привет", hello(p));
                return;
            }
        }
    }

    // ------------------------------------------------------------------ между собой

    /** Двое стоят рядом — почему бы не поговорить. Продавец с покупателем торгуются. */
    private static void chat(ServerPlayer p, int now) {
        if (CHATS.size() > 2 || WarService.alert(true) || p.getRandom().nextInt(100) < 35) {
            return;
        }

        List<CityNpcEntity> l = new ArrayList<>();
        for (ModNpc n : people(p, 24.0)) {
            // продавец стоит за прилавком, прохожий — хоть на ходу: знакомого увидел, остановился
            if (n instanceof CityNpcEntity c && (c.role() == CityNpcEntity.RESIDENT || c.role() == CityNpcEntity.MARKET) && !c.gaping() && !c.speaking() && busy(c) == null) {
                l.add(c);
            }
        }

        Collections.shuffle(l);
        for (CityNpcEntity a : l) {
            for (CityNpcEntity b : l) {
                boolean trade = a.role() == CityNpcEntity.MARKET;
                if (a == b || b.role() != CityNpcEntity.RESIDENT || a.distanceToSqr(b) > (trade ? 144.0 : 196.0) || Math.abs(a.getY() - b.getY()) > 1.2 || !a.hasLineOfSight(b)) {
                    continue;
                }

                String key = trade ? "city.trade" : WarService.phase(p.level().getServer()) != com.mavmavcat.domkredit.war.WarData.PEACE && p.getRandom().nextInt(100) < 45 ? "city.chat.war" : "city.chat";
                CHATS.add(new Chat(a, b, Lines.pick(p, key).split(" \\| "), now));
                return;
            }
        }
    }

    /** Разговор двоих: по реплике, лицом друг к другу. */
    private static final class Chat {
        private final CityNpcEntity a;
        private final CityNpcEntity b;
        private final String[] lines;
        private final int since;
        private int i;
        private int next;

        Chat(CityNpcEntity a, CityNpcEntity b, String[] lines, int now) {
            this.a = a;
            this.b = b;
            this.lines = lines;
            this.since = now;
            this.next = now + 12;
            // к прилавку подходит покупатель, к знакомому — тот, кто первый заметил
            boolean trade = a.role() == CityNpcEntity.MARKET;
            b.approach(a, trade ? 3.4 : 1.9, 260);
            if (trade || a.distanceTo(b) < 3.0F) {
                a.gape(b, 260);
            } else {
                a.approach(b, 1.9, 260);
            }
        }

        boolean over(int now) {
            if (!this.a.isAlive() || !this.b.isAlive() || this.a.isRemoved() || this.b.isRemoved() || this.a.distanceToSqr(this.b) > 256.0) {
                return true;
            }

            if (now < this.next) {
                return false;
            }

            if (this.i == 0 && this.a.distanceTo(this.b) > 4.2F) {
                // ещё идут навстречу; не дошли за двенадцать секунд — значит, не судьба
                this.next = now + 5;
                return now - this.since > 240;
            }

            if (this.i >= this.lines.length) {
                return true;
            }

            CityNpcEntity who = this.i % 2 == 0 ? this.a : this.b;
            CityNpcEntity other = who == this.a ? this.b : this.a;
            String line = this.lines[this.i++];
            int t = 30 + line.length() * 5 / 4;
            who.gape(other, t + 16);
            other.gape(who, t + 16);
            who.bubble(line, t + 6);
            who.gesture(Act.TALK, t, null);
            said++;
            this.next = now + t + 8;
            return false;
        }
    }

    /** Уже с кем-то разговаривает. */
    private static Chat busy(CityNpcEntity c) {
        for (Chat t : CHATS) {
            if (t.a == c || t.b == c) {
                return t;
            }
        }

        return null;
    }

    // ------------------------------------------------------------------ проверка

    public static int debugSaid() {
        return said;
    }

    public static int debugChats() {
        return CHATS.size();
    }

    /** Сколько прохожих сейчас смотрят на происходящее. */
    public static int debugGaping(ServerPlayer p) {
        int n = 0;
        for (ModNpc o : people(p, 20.0)) {
            n += o.gaping() ? 1 : 0;
        }

        return n;
    }
}

package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.ModEntities;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

/**
 * Жители Штайнбурга. У каждого свой дом, своё рабочее место и распорядок: утром — на работу, днём — обед,
 * потом снова работа, вечером — погулять, к ночи — домой. Где человек сейчас, считается по часам (маршрут по улицам
 * и время выхода известны заранее), поэтому город живёт одинаково, смотрят на него или нет, а сущности существуют
 * только рядом с игроками. Место у каждого своё — толпой никто не стоит.
 */
final class CityFolk {
    /** Блоков за тик: столько житель проходит со скоростью ходьбы 0,8. */
    private static final double SPEED = 0.115;
    private static final double SHOW = 52.0;
    private static final double HIDE = 72.0;
    private static final int NEAR_CAP = 40;

    /** Место, где можно стоять: точка, куда смотреть, вход с улицы (front — перед дверью или калиткой). */
    record Spot(double a, double w, double fa, double fw, double[] front, CityWays.Anchor in, boolean inside, boolean home, CityPlan.Type type, String what) {
    }

    /** Переход: из здания к двери, по улицам, от двери на место. */
    static final class Trip {
        Spot from;
        Spot to;
        CityWays.Path path;
        double in0;
        double in1;
        /** Откуда идёт последний отрезок: от входа, а если оба места в одном доме или парке — прямо от места к месту. */
        double[] last;
        long start;
        long end;

        double total() {
            return this.in0 + this.path.length() + this.in1;
        }
    }

    private static final class Town {
        final List<Spot> work = new ArrayList<>();
        final List<Spot> rest = new ArrayList<>();
        final List<Spot> home = new ArrayList<>();
    }

    private static final class Day {
        long day;
        int pop;
        int[][] rest;
        Trip[][] trips;
    }

    /** Как идёт конкретная сущность. */
    private static final class Walker {
        Trip trip;
        int stage;
        double prog;
        int since;
        Vec3 last = Vec3.ZERO;
        int still;
    }

    private static CompletableFuture<Town> loading;
    private static Town town;
    private static Day today;
    private static Day yesterday;
    private static final Map<Integer, UUID> NPCS = new HashMap<>();
    private static final Map<Integer, Walker> WALK = new HashMap<>();
    private static long lastDayTime = Long.MIN_VALUE;
    private static long frozenSince = -1L;

    private CityFolk() {
    }

    static void reset() {
        loading = null;
        town = null;
        today = null;
        yesterday = null;
        NPCS.clear();
        WALK.clear();
        lastDayTime = Long.MIN_VALUE;
        frozenSince = -1L;
    }

    static void replanned() {
        loading = null;
        town = null;
        today = null;
        yesterday = null;
    }

    // ===================== места =====================

    private static Town survey(CityPlan plan) {
        Town t = new Town();
        CityWays ways = CityWays.get();
        List<List<Spot>> staff = new ArrayList<>();
        for (CityPlan.Parcel p : plan.parcels) {
            CityArch.Built built = CityArch.of(plan, p);
            if (p.kind() == CityPlan.HOUSE) {
                int n = p.type() == CityPlan.Type.APARTMENTS ? 6 : 2;
                double c = p.width() / 2;
                int door = Math.max(1, CityArch.doorZ(built.b, p.width() / 2));
                for (int i = 0; i < n; i++) {
                    t.home.add(spot(ways, p, new double[]{c + (i % 2 == 0 ? 0.0 : -1.0), door + 2, 0}, true, true, "дома"));
                }

                continue;
            }

            if (p.kind() == CityPlan.SALE || p.kind() == CityPlan.RIVER_HOUSE) {
                continue;
            }

            boolean building = CityPlan.building(p);
            List<Spot> here = new ArrayList<>();
            for (int i = boss(p.type()); i < built.staff.size(); i++) {
                here.add(spot(ways, p, built.staff.get(i), building, false, title(p)));
            }

            staff.add(here);
            for (double[] g : built.guests) {
                t.rest.add(spot(ways, p, g, building, false, rest(p.type())));
            }
        }

        // сначала по одному работнику в каждое место, потом по второму и так далее
        for (int k = 0; k < 4; k++) {
            for (List<Spot> l : staff) {
                if (k < l.size()) {
                    t.work.add(l.get(k));
                }
            }

            if (k == 0) {
                String[] what = new String[]{"торгую цветами на рынке", "торгую посудой на рынке", "торгую тканями на рынке", "торгую книгами на рынке"};
                for (int i = 0; i < CityDecor.STANDS.length; i++) {
                    int[] s = CityDecor.STANDS[i];
                    t.work.add(open(ways, s[0] + 0.5, s[1] + 0.5, 0.0, -1.0, what[i]));
                }

                t.work.add(open(ways, -20.5, 11.5, 0.0, 1.0, "продаю билеты на вокзале"));
                t.work.add(open(ways, -13.5, 11.5, 0.0, 1.0, "работаю в справочной на вокзале"));
                for (int p : CityDecor.PIERS) {
                    t.work.add(open(ways, p + 0.5, 278.5, 0.0, 1.0, "рыбачу на причале"));
                }
            } else if (k == 1) {
                t.work.add(open(ways, 24.5, 20.5, 0.0, 1.0, "слежу за порядком на вокзале"));
                t.work.add(open(ways, 18.5, 47.0, 0.0, 1.0, "жду пассажиров у вокзала"));
                for (int p : CityDecor.PIERS) {
                    t.work.add(open(ways, p + 0.5, 273.5, 1.0, 0.0, "чиню сети на причале"));
                }

                t.work.add(open(ways, -112.0, 304.5, 0.0, -1.0, "ухаживаю за садом на том берегу"));
            }
        }

        // отдых на улице: покупатели у палаток, площадь, набережная, тот берег
        for (int[] s : new int[][]{{9, 161}, {-15, 161}, {17, 171}, {-15, 181}, {17, 161}, {-15, 171}, {9, 181}, {17, 181}}) {
            t.rest.add(open(ways, s[0] - 0.4, s[1] - 1.7, 0.0, 1.0, "выбираю, что купить на рынке"));
            t.rest.add(open(ways, s[0] + 1.6, s[1] - 1.7, 0.0, 1.0, "прицениваюсь на рынке"));
        }

        for (double[] s : new double[][]{{-3.5, 166.0, 1, 1}, {4.5, 166.0, -1, 1}, {-3.5, 174.5, 1, -1}, {3.5, 174.5, -1, -1}}) {
            t.rest.add(open(ways, s[0], s[1], s[2], s[3], "смотрю на памятник основателю"));
        }

        for (int i = 0; i < 8; i++) {
            double r = Math.PI * 2.0 * (i + 0.5) / 8.0;
            t.rest.add(open(ways, 0.5 + Math.cos(r) * 8.6, 60.5 + Math.sin(r) * 8.6, -Math.cos(r), -Math.sin(r), "отдыхаю у фонтана"));
        }

        for (int a = -118; a <= 118; a += 13) {
            if (Math.abs(a) > 8) {
                t.rest.add(open(ways, a + 0.5, 265.2, 0.0, 1.0, "гуляю по набережной"));
            }
        }

        for (double[] s : new double[][]{{-60, 306.2}, {-30, 304.0}, {30, 304.0}, {60, 306.2}, {90, 304.0}}) {
            t.rest.add(open(ways, s[0], s[1], 0.0, -1.0, "гуляю на том берегу"));
        }

        for (double[] s : new double[][]{{-8, 26}, {8, 26}, {-20, 32}, {20, 32}}) {
            t.rest.add(open(ways, s[0] + 0.5, s[1] + 0.5, 0.0, -1.0, "жду поезд"));
        }

        return t;
    }

    /** Место в участке: u, z и поворот — из чертежа. */
    private static Spot spot(CityWays ways, CityPlan.Parcel p, double[] s, boolean inside, boolean home, String what) {
        double[] at = p.aw(s[0], s[1]);
        int f = s.length > 2 ? (int)s[2] : 0;
        double[] to = p.aw(s[0] + (f == 2 ? -1 : (f == 3 ? 1 : 0)), s[1] + (f == 0 ? -1 : (f == 1 ? 1 : 0)));
        if (p.type() == CityPlan.Type.YARD) {
            double[] g = ways.yardGate(p);
            return new Spot(at[0], at[1], to[0] - at[0], to[1] - at[1], new double[]{g[0], g[1]}, new CityWays.Anchor((int)g[2], g[1], -1), inside, home, p.type(), what);
        }

        return new Spot(at[0], at[1], to[0] - at[0], to[1] - at[1], p.aw(p.width() / 2, -1), ways.anchor(p), inside, home, p.type(), what);
    }

    private static Spot open(CityWays ways, double a, double w, double fa, double fw, String what) {
        CityWays.Anchor in = CityBuilder.station((int)Math.floor(a), (int)Math.floor(w)) ? CityWays.node(18) : ways.nearest(a, w, CityFolk::clear);
        return new Spot(a, w, fa, fw, new double[]{a, w}, in, false, false, null, what);
    }

    /** Прямая не задевает ни домов, ни лавок, ни палаток (с запасом на ширину человека). */
    static boolean clear(double a0, double w0, double a1, double w1) {
        double l = Math.hypot(a1 - a0, w1 - w0);
        for (double s = 0.0; s < l; s += 0.3) {
            double a = a0 + (a1 - a0) * s / l;
            double w = w0 + (w1 - w0) * s / l;
            if (l - s > 0.6 && (solid(a - 0.3, w - 0.3) || solid(a + 0.3, w - 0.3) || solid(a - 0.3, w + 0.3) || solid(a + 0.3, w + 0.3))) {
                return false;
            }
        }

        return true;
    }

    /** Стена, лавка, столб — по чертежу (мир не нужен). */
    private static boolean solid(double a, double w) {
        int ia = (int)Math.floor(a);
        int iw = (int)Math.floor(w);
        if (CityBuilder.PLAN.at(ia, iw) != null) {
            return true;
        }

        if (CityBuilder.station(ia, iw) || Math.abs(ia) < CityDecor.BRIDGE_HALF && iw >= 266 && iw <= 302) {
            // по вокзалу и по горбатому мосту ходят
            return false;
        }

        CityDecor d = CityBuilder.decor();
        return d.has(ia, 1, iw) && !d.at(ia, 1, iw).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    /** Сколько первых рабочих мест занимают начальники (их ставит CityLife). */
    static int boss(CityPlan.Type type) {
        return switch (type) {
            case POST, DEPOT, BAKERY, ARTEL, BUILDERS, GUARD, LABOUR -> 1;
            case TOWNHALL -> 2;
            default -> CityService.has(type) ? 1 : 0;
        };
    }

    private static String title(CityPlan.Parcel p) {
        return switch (p.type()) {
            case POST -> "сортирую письма на почте";
            case LABOUR -> "работаю на Бирже труда";
            case GUARD -> "служу в городской страже";
            case HOTEL -> "служу в гостинице «Адлер»";
            case CAFE -> "ношу заказы: " + p.name();
            case RESTAURANT -> "официант в «Ратскеллере»";
            case CINEMA -> "работаю в кинотеатре «Люмьер»";
            case POOL -> "спасатель в Штадтбаде";
            case SCHOOL -> "учу детей в школе";
            case CLINIC -> "лечу людей в городской больнице";
            case MUSEUM -> "смотритель в музее";
            case DEPOT -> "работаю в Штадтверке — чиним и убираем город";
            case GOODS -> "работаю на складе";
            case BUILDERS -> "строю дома в «Штайнбау»";
            case ARTEL -> "разделываю рыбу в артели";
            case TOWNHALL -> "служу в ратуше";
            case CHURCH -> "служу при церкви Святого Мартина";
            case BAKERY -> "пеку хлеб в «Брецеле»";
            case FISH -> "стою за прилавком у Отто";
            case SHOP_BOOKS -> "держу книжную лавку";
            case SHOP_PHARMACY -> "работаю в аптеке";
            case SHOP_GROCERY -> "торгую в «Колоняле»";
            case SHOP_FLOWERS -> "составляю букеты во «Флоре»";
            case SHOP_TOOLS -> "продаю инструменты в «Молотке»";
            default -> "работаю в городе";
        };
    }

    private static String rest(CityPlan.Type type) {
        return switch (type) {
            case PARK, YARD -> "гуляю в парке";
            case ALLOTMENT -> "копаюсь в своём огороде";
            case CAFE -> "сижу в кафе";
            case RESTAURANT -> "ужинаю в «Ратскеллере»";
            case CINEMA -> "пришёл в кино";
            case POOL -> "загораю у бассейна";
            case MUSEUM -> "смотрю экспонаты в музее";
            case CHURCH -> "зашёл в церковь — тихо и спокойно";
            case HOTEL -> "жду знакомых в гостинице";
            case CLINIC -> "жду приёма у врача";
            case TOWNHALL, LABOUR, POST, GUARD -> "пришёл по делам, стою в очереди";
            case SCHOOL -> "пришёл за ребёнком в школу";
            case PARKING -> "ищу, где оставил машину";
            default -> "зашёл за покупками";
        };
    }

    // ===================== распорядок =====================

    static int population() {
        int n = RailConfig.get().cityResidents;
        return n == 36 ? 72 : Math.max(0, Math.min(200, n));
    }

    private static int stride(int n, int k) {
        int s = 7 + k * 6;
        while (gcd(s, n) != 1) {
            s++;
        }

        return s;
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }

    private static boolean night(int i) {
        return i % 18 == 7;
    }

    private static int hash(int i, int k) {
        return Mth.murmurHash3Mixer(i * 7919 + k * 104729) & 0x7FFFFFFF;
    }

    private static Day plan(long day, int pop) {
        Day d = new Day();
        d.day = day;
        d.pop = pop;
        d.trips = new Trip[pop][];
        int n = town.rest.size();
        d.rest = new int[3][pop];
        boolean[] fixed = new boolean[n];
        for (int i = town.work.size(); i < pop; i++) {
            fixed[Math.floorMod(i * stride(n, 3), n)] = true;
        }

        for (int k = 0; k < 3; k++) {
            boolean[] used = fixed.clone();
            if (k > 0 && pop * 2 < n) {
                // одни ещё не ушли с прошлого места, другие уже пришли — места не должны совпасть
                for (int idx : d.rest[k - 1]) {
                    used[idx] = true;
                }
            }

            int st = stride(n, k);
            for (int i = 0; i < pop; i++) {
                // из восьми мест, выпавших на сегодня, берём ближайшее свободное к прежнему
                Spot from = k == 0 ? work(i) : (k == 1 ? work(i) : town.rest.get(d.rest[1][i]));
                int best = -1;
                double bd = Double.MAX_VALUE;
                int tried = 0;
                for (int q = 0; q < n && tried < 8; q++) {
                    int idx = Math.floorMod((int)((long)(i * 8 + q) * st + day * 37 + k * 11), n);
                    if (used[idx]) {
                        continue;
                    }

                    tried++;
                    Spot s = town.rest.get(idx);
                    double dist = Math.abs(s.a - from.a) + Math.abs(s.w - from.w);
                    if (dist < bd && dist > 3.0) {
                        bd = dist;
                        best = idx;
                    }
                }

                best = Math.max(0, best);
                used[best] = true;
                d.rest[k][i] = best;
            }
        }

        return d;
    }

    static Spot home(int i) {
        int n = town.home.size();
        return town.home.get(Math.floorMod(i * stride(n, 2) + 5, n));
    }

    static Spot work(int i) {
        int n = town.work.size();
        if (i < n) {
            return town.work.get(i);
        }

        // остальные — пенсионеры и домохозяйки: днём они тоже где-то в городе
        return town.rest.get(Math.floorMod(i * stride(town.rest.size(), 3), town.rest.size()));
    }

    private static Trip[] trips(Day d, int i) {
        Trip[] out = d.trips[i];
        if (out == null) {
            Spot h = home(i);
            Spot w = work(i);
            Spot l = town.rest.get(d.rest[0][i]);
            Spot e1 = town.rest.get(d.rest[1][i]);
            Spot e2 = town.rest.get(d.rest[2][i]);
            Spot[] stops;
            long[] at;
            if (night(i)) {
                stops = new Spot[]{l, h, e1, e2, w, h};
                at = new long[]{3000 + hash(i, 1) % 1500, 6500 + hash(i, 2) % 1500, 11500, 14500, 17500, 21000};
            } else {
                stops = new Spot[]{w, l, w, e1, e2, h};
                at = new long[]{200 + hash(i, 1) % 1500, 5600 + hash(i, 2) % 900, 7500 + hash(i, 3) % 600, 10800 + hash(i, 4) % 900, 12700 + hash(i, 5) % 700, 14600 + hash(i, 6) % 1500};
            }

            out = new Trip[stops.length];
            Spot from = h;
            long free = 0L;
            for (int k = 0; k < stops.length; k++) {
                Trip t = new Trip();
                t.from = from;
                t.to = stops[k];
                t.path = CityWays.get().route(from.front, from.in, t.to.front, t.to.in);
                t.in0 = from.inside || from.type != null ? Math.hypot(from.a - from.front[0], from.w - from.front[1]) : 0.0;
                t.last = t.to.front;
                if (from.type != null && from.type == t.to.type && from.front[0] == t.to.front[0] && from.front[1] == t.to.front[1]) {
                    // пересесть на другую скамейку — не повод выходить за калитку
                    t.in0 = 0.0;
                    t.last = new double[]{from.a, from.w};
                }

                t.in1 = t.to.inside || t.to.type != null ? Math.hypot(t.to.a - t.last[0], t.to.w - t.last[1]) : 0.0;
                t.start = Math.max(free, at[k]);
                t.end = t.start + (long)(t.total() / SPEED);
                free = t.end;
                from = t.to;
                out[k] = t;
            }

            d.trips[i] = out;
        }

        return out;
    }

    /** Последний начатый переход жителя (он может быть уже закончен) — null, если он ещё дома с вечера. */
    private static Trip trip(int i, long clock) {
        int pop = population();
        long day = Math.floorDiv(clock, 24000L);
        long t = Math.floorMod(clock, 24000L);
        if (today == null || today.day != day || today.pop != pop) {
            yesterday = today != null && today.day == day - 1L && today.pop == pop ? today : plan(day - 1L, pop);
            today = plan(day, pop);
        }

        Trip last = null;
        for (Trip x : trips(today, i)) {
            if (x.start <= t) {
                last = x;
            }
        }

        if (last == null) {
            Trip[] y = trips(yesterday, i);
            last = y[y.length - 1];
        }

        return last;
    }

    private static double along(Trip x, long clock) {
        long t = Math.floorMod(clock, 24000L);
        // вечерний переход мог закончиться уже после полуночи
        if (t < x.start) {
            t += 24000L;
        }

        return Math.min(x.total(), (t - x.start) * SPEED);
    }

    /** Где житель должен быть сейчас: a, w. */
    private static double[] ideal(Trip x, double s) {
        double street = x.path.length();
        if (s <= x.in0) {
            double f = x.in0 < 0.01 ? 1.0 : s / x.in0;
            return new double[]{x.from.a + (x.from.front[0] - x.from.a) * f, x.from.w + (x.from.front[1] - x.from.w) * f};
        } else if (s < x.in0 + street) {
            return x.path.at(s - x.in0);
        } else {
            double f = x.in1 < 0.01 ? 1.0 : Math.min(1.0, (s - x.in0 - street) / x.in1);
            return new double[]{x.last[0] + (x.to.a - x.last[0]) * f, x.last[1] + (x.to.w - x.last[1]) * f};
        }
    }

    /** Часы города: время суток, а если его остановили командой — игровое время (жизнь не замирает). */
    private static long clock(ServerLevel level) {
        long d = level.getDayTime();
        long g = level.getGameTime();
        if (d != lastDayTime) {
            lastDayTime = d;
            frozenSince = g;
        }

        return g - frozenSince > 60L ? d + (g - frozenSince - 60L) : d;
    }

    // ===================== сущности =====================

    /** Раз в полсекунды: кому пора появиться рядом с игроками, кому — исчезнуть. */
    static void tick(ServerLevel level, CityLife.Frame f, List<ServerPlayer> near) {
        if (town == null) {
            if (loading == null) {
                CityPlan plan = CityBuilder.PLAN;
                loading = CompletableFuture.supplyAsync(() -> survey(plan));
            } else if (loading.isDone()) {
                try {
                    town = loading.join();
                    DomKredit.LOGGER.info("Штайнбург: жителей {}, рабочих мест {}, мест для отдыха {}, домов {}", population(), town.work.size(), town.rest.size(), town.home.size());
                } catch (RuntimeException e) {
                    DomKredit.LOGGER.error("Штайнбург: жители не расселились", e);
                    loading = null;
                    replanned();
                }
            }

            return;
        }

        long clock = clock(level);
        boolean raid = com.mavmavcat.domkredit.war.WarService.alert(true);
        int alive = 0;
        for (UUID id : NPCS.values()) {
            alive += level.getEntity(id) != null ? 1 : 0;
        }

        for (int i = 0; i < population(); i++) {
            Trip x = trip(i, clock);
            double s = along(x, clock);
            double[] q = ideal(x, s);
            Vec3 at = f.world(q[0], q[1], 0.0);
            boolean asleep = s >= x.total() - 0.01 && x.to.home;
            UUID id = NPCS.get(i);
            Entity e = id == null ? null : level.getEntity(id);
            if (e instanceof CityNpcEntity npc && npc.isAlive()) {
                double d = dist(near, npc.position());
                Walker k = WALK.get(i);
                boolean lost = npc.position().distanceTo(at) > 44.0 && dist(near, npc.position()) > 16.0 || npc.position().distanceTo(at) > 110.0;
                // край живых чанков: там никто не тикает, и житель застыл бы столбом
                boolean frozen = !level.isPositionEntityTicking(npc.blockPosition());
                // сирена: прохожие разбегаются по подвалам
                boolean hides = raid && k != null && k.stage < 2 && d > 9.0 && level.getRandom().nextInt(6) == 0;
                if (d > HIDE || lost || frozen || hides || asleep && k != null && k.stage == 3 && d > 9.0) {
                    npc.discard();
                    NPCS.remove(i);
                    WALK.remove(i);
                    alive--;
                }
            } else if (alive < NEAR_CAP && !asleep && !(raid && s < x.in0 + x.path.length()) && dist(near, at) < SHOW) {
                NPCS.remove(i);
                WALK.remove(i);
                BlockPos bp = BlockPos.containing(at);
                // где город ещё не достроен, там пока никто не живёт
                boolean built = RailNet.get(level.getServer()).done.contains(net.minecraft.world.level.ChunkPos.asLong(bp.getX() >> 4, bp.getZ() >> 4));
                if (built && level.isPositionEntityTicking(bp) && spawn(level, f, i, x, s, at)) {
                    alive++;
                }
            }
        }
    }

    private static double dist(List<ServerPlayer> near, Vec3 at) {
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : near) {
            best = Math.min(best, Math.hypot(p.getX() - at.x, p.getZ() - at.z));
        }

        return best;
    }

    private static boolean spawn(ServerLevel level, CityLife.Frame f, int i, Trip x, double s, Vec3 at) {
        double y = stand(level, at.x, at.y, at.z);
        if (Double.isNaN(y)) {
            return false;
        }

        CityNpcEntity npc = ModEntities.CITY_NPC.create(level, EntitySpawnReason.EVENT);
        if (npc == null) {
            return false;
        }

        npc.slot = i;
        npc.setup(CityNpcEntity.RESIDENT, i % 6, CityLife.name(i));
        npc.setPos(at.x, y, at.z);
        double[] to = ideal(x, s + 1.0);
        Vec3 ahead = f.world(to[0], to[1], 0.0);
        npc.setYRot((float)Math.toDegrees(Math.atan2(-(ahead.x - at.x), ahead.z - at.z)));
        if (!level.addFreshEntity(npc)) {
            return false;
        }

        NPCS.put(i, npc.getUUID());
        Walker k = new Walker();
        k.trip = x;
        k.prog = Math.max(0.0, Math.min(x.path.length(), s - x.in0));
        k.stage = s < x.in0 ? 0 : (s < x.in0 + x.path.length() ? 1 : 2);
        WALK.put(i, k);
        return true;
    }

    /** Высота ног в этой клетке (±2 блока), NaN — занято. */
    private static double stand(ServerLevel level, double x, double y, double z) {
        for (int dy : new int[]{0, 1, -1, 2, 3}) {
            BlockPos p = BlockPos.containing(x, y + dy, z);
            var below = level.getBlockState(p.below()).getCollisionShape(level, p.below());
            if (level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                && !below.isEmpty()) {
                return p.getY() - 1 + below.max(net.minecraft.core.Direction.Axis.Y);
            }
        }

        return Double.NaN;
    }

    static boolean known(CityNpcEntity npc) {
        return npc.getUUID().equals(NPCS.get(npc.slot));
    }

    /** Каждый тик у каждого появившегося жителя: идти по своему маршруту. */
    static void drive(CityNpcEntity npc, ServerLevel level, CityLife.Frame f) {
        if (town == null || !known(npc)) {
            npc.discard();
            return;
        }

        int i = npc.slot;
        Walker k = WALK.computeIfAbsent(i, q -> new Walker());
        long clock = clock(level);
        Trip x = trip(i, clock);
        if (k.trip != x && (k.trip == null || k.stage >= 3)) {
            k.trip = x;
            k.stage = 0;
            k.prog = 0.0;
            k.since = npc.tickCount;
        } else if (k.trip != x && npc.tickCount - k.since > 2400) {
            // сильно отстал — догонит уже с нового места
            npc.discard();
            return;
        }

        Trip t = k.trip;
        double[] me = f.local(npc.getX(), npc.getZ());
        if (!npc.gesturing()) {
            if (k.stage >= 3) {
                CityManners.stand(npc, t.to.what);
            } else if (npc.tickCount % 20 == 0) {
                CityManners.walk(npc, i);
            }
        }

        switch (k.stage) {
            case 0 -> {
                if (t.in0 < 0.01 || Math.hypot(me[0] - t.from.front[0], me[1] - t.from.front[1]) < 1.1) {
                    k.stage = 1;
                    k.prog = 0.0;
                    k.since = npc.tickCount;
                    npc.getNavigation().stop();
                } else {
                    walkTo(npc, level, f, k, t.from.front[0], t.from.front[1]);
                }
            }
            case 1 -> street(npc, level, f, k, t, me, clock);
            case 2 -> {
                if (Math.hypot(me[0] - t.to.a, me[1] - t.to.w) < 0.6) {
                    k.stage = 3;
                    npc.getNavigation().stop();
                } else {
                    walkTo(npc, level, f, k, t.to.a, t.to.w);
                }
            }
            default -> {
                double off = Math.hypot(me[0] - t.to.a, me[1] - t.to.w);
                if (off > 1.3) {
                    k.stage = 2;
                    k.since = npc.tickCount;
                } else if (npc.tickCount % 20 == 0 && level.getNearestPlayer(npc, 7.0) == null) {
                    Vec3 o = f.world(0.0, 0.0, 0.0);
                    Vec3 d = f.world(t.to.fa, t.to.fw, 0.0).subtract(o);
                    float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
                    npc.setYRot(yaw);
                    npc.setYBodyRot(yaw);
                    npc.setYHeadRot(yaw + (Mth.murmurHash3Mixer(i + npc.tickCount / 80) % 25));
                }
            }
        }
    }

    /** По улице: каждый тик — чуть дальше по своей полосе; отстал от часов — прибавляет шаг. */
    private static void street(CityNpcEntity npc, ServerLevel level, CityLife.Frame f, Walker k, Trip t, double[] me, long clock) {
        double len = t.path.length();
        k.prog = t.path.project(me[0], me[1], k.prog, Math.min(len, k.prog + 4.0));
        if (k.prog >= len - 0.5) {
            k.stage = t.in1 < 0.01 ? 3 : 2;
            k.since = npc.tickCount;
            npc.getMoveControl().setWantedPosition(npc.getX(), npc.getY(), npc.getZ(), 0.0);
            return;
        }

        if (npc.tickCount % 20 == 0) {
            k.still = npc.position().distanceTo(k.last) < 0.5 ? k.still + 1 : 0;
            k.last = npc.position();
            if (k.still >= 3) {
                // упёрся (игрок поставил блок, встретились двое): обойти, а не вышло — переставить чуть дальше
                double[] q = t.path.at(Math.min(len, k.prog + 5.0));
                Vec3 v = f.world(q[0], q[1], 0.0);
                if (k.still < 9) {
                    npc.getNavigation().moveTo(v.x, npc.getY(), v.z, 0.8);
                } else {
                    double y = stand(level, v.x, v.y, v.z);
                    if (!Double.isNaN(y)) {
                        npc.getNavigation().stop();
                        npc.teleportTo(v.x, y, v.z);
                    }

                    k.still = 0;
                }
            }
        }

        if (!npc.getNavigation().isDone()) {
            return;
        }

        double lag = along(t, clock) - t.in0 - k.prog;
        double speed = Mth.clamp(0.8 + lag * 0.02, 0.62, 1.05);
        double[] q = t.path.at(k.prog + 1.7);
        Vec3 v = f.world(q[0], q[1], 0.0);
        npc.getMoveControl().setWantedPosition(v.x, npc.getY(), v.z, speed);
    }

    /** Внутри зданий, дворов и парков — обычный поиск пути (с дверями). */
    private static void walkTo(CityNpcEntity npc, ServerLevel level, CityLife.Frame f, Walker k, double a, double w) {
        Vec3 v = f.world(a, w, 0.0);
        int age = npc.tickCount - k.since;
        if (age > 500 && level.getNearestPlayer(npc, 6.0) == null || age > 1200) {
            double y = stand(level, v.x, v.y, v.z);
            npc.getNavigation().stop();
            npc.teleportTo(v.x, Double.isNaN(y) ? v.y : y, v.z);
            k.since = npc.tickCount;
        } else if (npc.getNavigation().isDone()) {
            if (Math.hypot(npc.getX() - v.x, npc.getZ() - v.z) < 1.8) {
                npc.getMoveControl().setWantedPosition(v.x, npc.getY(), v.z, 0.7);
            } else if (age % 20 == 0 || age < 3) {
                // точность 0: обычный moveTo считает «пришёл» за блок до места, и все копились в шаге от калитки
                npc.getNavigation().moveTo(npc.getNavigation().createPath(v.x, v.y, v.z, 0), 0.8);
            }
        }
    }

    static void clear(ServerLevel level) {
        for (UUID id : NPCS.values()) {
            Entity e = level.getEntity(id);
            if (e != null) {
                e.discard();
            }
        }

        NPCS.clear();
        WALK.clear();
    }

    static int alive(ServerLevel level) {
        int n = 0;
        for (UUID id : NPCS.values()) {
            n += level.getEntity(id) != null ? 1 : 0;
        }

        return n;
    }

    static CityNpcEntity npc(ServerLevel level, int slot) {
        UUID id = NPCS.get(slot);
        return id != null && level.getEntity(id) instanceof CityNpcEntity n ? n : null;
    }

    /** Чем житель занят — для разговора. */
    static String busy(int i, ServerLevel level) {
        if (town == null) {
            return "Живу здесь.";
        }

        Trip t = trip(i, clock(level));
        boolean going = along(t, clock(level)) < t.total() - 1.0;
        Spot w = work(i);
        if (t.to.home) {
            return going ? "Домой иду, день был длинный." : "Я уже дома.";
        } else if (t.to == w) {
            return going ? "Иду на работу: я " + w.what + "." : "Я " + w.what + ", сейчас как раз смена.";
        } else {
            return going ? "Работу на сегодня отложил, иду прогуляться." : "Сейчас " + t.to.what + ".";
        }
    }

    // ===================== проверки =====================

    /** Для автотеста: по каждому появившемуся жителю {номер, a, w, этап, отставание от часов в блоках}. */
    static List<double[]> trace(ServerLevel level, CityLife.Frame f) {
        List<double[]> out = new ArrayList<>();
        for (Map.Entry<Integer, UUID> e : NPCS.entrySet()) {
            Walker k = WALK.get(e.getKey());
            if (level.getEntity(e.getValue()) instanceof CityNpcEntity n && k != null && k.trip != null) {
                double[] me = f.local(n.getX(), n.getZ());
                out.add(new double[]{e.getKey(), me[0], me[1], k.stage, k.stage == 1 ? along(k.trip, clock(level)) - k.trip.in0 - k.prog : 0.0, n.getY() - f.g()});
            }
        }

        return out;
    }

    /** Для аудита: всё ли в порядке с местами и маршрутами (время суток — любое, мир не нужен). */
    static List<String> report() {
        List<String> out = new ArrayList<>();
        if (town == null) {
            town = survey(CityBuilder.PLAN);
        }

        int pop = population();
        double longest = 0.0;
        double sum = 0.0;
        int n = 0;
        int clash = 0;
        int still = 0;
        int through = 0;
        java.util.TreeMap<String, Integer> where = new java.util.TreeMap<>();
        for (int i = 0; i < pop; i++) {
            for (long c : new long[]{24000L * 5 + 3000, 24000L * 5 + 7000, 24000L * 5 + 9500, 24000L * 5 + 12500, 24000L * 5 + 18000}) {
                Trip t = trip(i, c);
                longest = Math.max(longest, t.total());
                sum += t.total();
                n++;
                for (double s = 0.0; s < t.path.length(); s += 1.0) {
                    double[] q = t.path.at(s);
                    if (solid(q[0], q[1])) {
                        through++;
                        int ca = (int)Math.floor(q[0]);
                        int cw = (int)Math.floor(q[1]);
                        where.merge(ca + "," + cw + " " + (CityBuilder.PLAN.at(ca, cw) != null ? "дом" : CityBuilder.decor().at(ca, 1, cw).getBlock().toString()) + " житель " + i + " в " + c % 24000L, 1, Integer::sum);
                    }
                }
            }
        }

        for (long c = 24000L * 5 + 500; c < 24000L * 6; c += 1000L) {
            double[][] at = new double[pop][];
            boolean[] there = new boolean[pop];
            for (int i = 0; i < pop; i++) {
                Trip t = trip(i, c);
                double s = along(t, c);
                there[i] = s >= t.total() - 0.01;
                at[i] = there[i] && t.to.home ? null : ideal(t, s);
                for (int j = 0; j < i; j++) {
                    if (at[i] != null && at[j] != null && Math.hypot(at[i][0] - at[j][0], at[i][1] - at[j][1]) < 0.7) {
                        clash++;
                        still += there[i] && there[j] ? 1 : 0;
                    }
                }
            }
        }

        out.add(String.format("жителей %d, рабочих мест %d, отдыха %d, домов %d; путь в среднем %.0f, самый длинный %.0f блоков; разминулись вплотную (за сутки, 24 среза) %d пар, стоят в одной точке %d",
            pop, town.work.size(), town.rest.size(), town.home.size(), sum / Math.max(1, n), longest, clash, still));
        String w = where.toString();
        out.add("маршруты сквозь дома и столбы: " + through + " " + w.substring(0, Math.min(700, w.length())));
        return out;
    }

    /** Все места на земле ли и не в блоке ли (по построенному миру). */
    static List<String> spots(ServerLevel level, CityLife.Frame f) {
        List<String> out = new ArrayList<>();
        int bad = 0;
        int all = 0;
        for (List<Spot> l : Arrays.asList(town.work, town.rest, town.home)) {
            for (Spot s : l) {
                all++;
                Vec3 v = f.world(s.a, s.w, 0.0);
                if (!level.hasChunkAt(BlockPos.containing(v)) || !Double.isNaN(stand(level, v.x, v.y, v.z)) && Math.abs(stand(level, v.x, v.y, v.z) - v.y) < 0.6) {
                    continue;
                }

                bad++;
                if (out.size() < 25) {
                    BlockPos p = BlockPos.containing(v);
                    out.add(String.format("место занято: %.1f,%.1f %s «%s» %s/%s", s.a, s.w, s.type, s.what, level.getBlockState(p).getBlock().getName().getString(), level.getBlockState(p.above()).getBlock().getName().getString()));
                }
            }
        }

        out.add(0, "мест проверено " + all + ", занято блоками " + bad);
        return out;
    }
}

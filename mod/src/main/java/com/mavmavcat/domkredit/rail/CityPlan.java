package com.mavmavcat.domkredit.rail;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * План Штайнбурга. Координаты города: a — поперёк главной улицы (−128…128), w — от вокзала к реке (−104…320).
 * Улицы — прямоугольная сетка, между ними кварталы с разными зданиями: старый город у рынка, виллы, многоэтажки,
 * мастерские и склады, парк, школа, больница, набережная. У каждого здания есть улица и номер дома.
 */
public final class CityPlan {
    /** Виды участков: жилой дом, магазин, дом на продажу, дом у реки (продаётся), общественное здание, зелень. */
    public static final int HOUSE = 0;
    public static final int SHOP = 1;
    public static final int SALE = 2;
    public static final int RIVER_HOUSE = 3;
    public static final int CIVIC = 4;
    public static final int GREEN = 5;

    /** Что стоит на участке. */
    public enum Type {
        TOWNHOUSE, VILLA, MANSION, RIVER, APARTMENTS, WORKERS,
        SHOP_BOOKS, SHOP_PHARMACY, SHOP_GROCERY, SHOP_FLOWERS, SHOP_TOOLS, CAFE, BAKERY, FISH,
        LABOUR, POST, HOTEL, GUARD, DEPOT, GOODS, BUILDERS, SCHOOL, CLINIC, MUSEUM, ARTEL,
        RESTAURANT, CINEMA, POOL,
        TOWNHALL, CHURCH, PARK, YARD, ALLOTMENT, CEMETERY, PARKING
    }

    public static final int AVENUE_HALF = 7;
    public static final int MARKET_HALF = 24;
    public static final int MARKET_W0 = 150;
    public static final int MARKET_W1 = 190;
    public static final int RIVER_W0 = 268;
    public static final int RIVER_W1 = 300;
    public static final int MANSION_A = 9100;
    public static final int MANSION_B = 9101;
    public static final int RIVER_ID = 9000;
    public static final int TOWNHALL_ID = 9200;

    /**
     * Улица: ось вдоль a (across) или вдоль w; c — середина, half — половина ширины полотна, от from до to.
     */
    public record Street(String name, boolean across, int c, int half, int from, int to) {
        boolean covers(int a, int w) {
            int d = this.across ? w - this.c : a - this.c;
            int s = this.across ? a : w;
            return Math.abs(d) <= this.half && s >= this.from - this.half && s <= this.to + this.half;
        }
    }

    static final Street[] STREETS = new Street[]{
        new Street("Главная улица", false, 0, AVENUE_HALF, 78, 150),
        new Street("Речной спуск", false, 0, 5, 218, 263),
        new Street("Липовая улица", false, -46, 3, 46, 263),
        new Street("Каштановая улица", false, 46, 3, 17, 263),
        new Street("Ткацкая улица", false, -90, 3, 46, 263),
        new Street("Кузнечная улица", false, 90, 3, -48, 263),
        new Street("Западный вал", false, -125, 3, 46, 263),
        new Street("Восточный вал", false, 125, 3, -48, 263),
        new Street("Лесная улица", true, -48, 3, -125, 125),
        new Street("Путевая улица", true, -17, 3, -125, 125),
        new Street("Депо-штрассе", true, 43, 3, 46, 125),
        new Street("Вокзальная улица", true, 78, 3, -125, 125),
        new Street("Почтовая улица", true, 101, 3, -125, 125),
        new Street("Садовая улица", true, 129, 3, -125, 125),
        new Street("Рыночная улица", true, 153, 3, -125, 125),
        new Street("Ратушная улица", true, 188, 3, -125, 125),
        new Street("Речная улица", true, 236, 3, -125, 125),
        new Street("Набережная", true, 263, 4, -125, 125)
    };

    public final List<CityPlan.Parcel> parcels = new ArrayList<>();
    private final short[] grid = new short[(A1 - A0 + 1) * (W1 - W0 + 1)];
    private static final int A0 = -128;
    private static final int A1 = 128;
    private static final int W0 = -104;
    private static final int W1 = 320;
    private int next = 10000;

    public CityPlan() {
        this(Set.of());
    }

    public CityPlan(Set<Integer> owned) {
        // --- у вокзала: общественные здания и парк ---
        this.add(-42, 81, -24, 97, 2, CIVIC, Type.HOTEL, "Гостиница «Адлер»");
        this.add(-23, 81, -8, 97, 2, CIVIC, Type.CAFE, "Кафе «Штрудель»");
        this.add(8, 81, 25, 97, 2, CIVIC, Type.LABOUR, "Биржа труда");
        this.add(26, 81, 42, 97, 2, CIVIC, Type.POST, "Почта Эльдарии");
        this.row(-86, 81, -50, 97, 2, 1, Type.SHOP_TOOLS, "Лавка «Молоток»", 1, 9110);
        this.add(50, 81, 67, 97, 2, CIVIC, Type.GUARD, "Городская стража");
        this.add(68, 81, 77, 97, 2, SHOP, Type.SHOP_BOOKS, "Книжная лавка");
        this.add(78, 81, 86, 97, 2, HOUSE, Type.TOWNHOUSE, "");
        this.add(-121, 81, -94, 97, 2, HOUSE, Type.APARTMENTS, "");
        this.add(94, 81, 121, 97, 2, HOUSE, Type.APARTMENTS, "");
        this.add(50, 47, 86, 74, 2, GREEN, Type.PARK, "Привокзальный парк");
        this.row(94, 47, 121, 60, 2, -1, null, "", -1, 0);
        this.row(94, 61, 121, 74, 3, -1, null, "", -1, 0);
        this.add(50, 14, 86, 39, 3, CIVIC, Type.DEPOT, "Штадтверке Штайнбург");
        this.add(94, 14, 121, 39, 3, CIVIC, Type.GOODS, "Оптовый склад");
        this.add(-86, 47, -50, 74, 3, GREEN, Type.PARKING, "Автостоянка");
        this.row(-121, 47, -94, 60, 2, -1, null, "", -1, 0);
        this.row(-121, 61, -94, 74, 3, -1, null, "", -1, 0);
        this.add(-86, 14, -50, 29, 3, CIVIC, Type.GOODS, "Грузовой двор");
        this.add(-121, 14, -94, 29, 3, CIVIC, Type.GOODS, "Пакгауз №2");

        // --- виллы и особняки ---
        this.col(8, 105, 23, 125, 0, 0, Type.SHOP_FLOWERS, "Цветы «Флора»");
        this.row(24, 105, 42, 125, 2, -1, null, "", -1, 0);
        this.col(-23, 105, -8, 125, 1, 1, Type.SHOP_PHARMACY, "Аптека «Каланча»");
        this.row(-42, 105, -24, 125, 2, -1, null, "", -1, 0);
        this.add(new Parcel(-81, 105, -59, 125, 2, SALE, MANSION_A, Type.MANSION, ""));
        this.add(new Parcel(59, 105, 81, 125, 2, SALE, MANSION_B, Type.MANSION, ""));
        this.add(new Parcel(-121, 105, -108, 125, 2, SALE, 9120, Type.VILLA, "Вилла «Ткацкая»"));
        this.add(-107, 105, -94, 125, 2, HOUSE, Type.VILLA, "");
        this.add(94, 105, 107, 125, 2, HOUSE, Type.VILLA, "");
        this.add(new Parcel(108, 105, 121, 125, 2, SALE, 9121, Type.VILLA, "Вилла «Восточная»"));

        // --- старый город ---
        this.col(8, 133, 23, 149, 0, -1, null, "");
        this.row(24, 133, 42, 149, 3, 0, Type.SHOP_GROCERY, "Лавка «Колоняль»", -1, 0);
        this.col(-23, 133, -8, 149, 1, -1, null, "");
        this.row(-42, 133, -24, 149, 3, -1, null, "", -1, 0);
        this.row(-86, 133, -50, 149, 2, -1, null, "", -1, 0);
        this.row(50, 133, 86, 149, 2, -1, null, "", 2, 9111);
        this.add(-121, 133, -94, 149, 2, HOUSE, Type.APARTMENTS, "");
        this.add(94, 133, 121, 149, 2, CIVIC, Type.SCHOOL, "Школа №1");

        // --- вокруг рынка ---
        this.add(28, 157, 42, 166, 0, SHOP, Type.BAKERY, "Пекарня «Брецель»");
        this.add(28, 167, 42, 175, 0, CIVIC, Type.CAFE, "Айс-кафе «Пломбир»");
        this.add(28, 176, 42, 184, 0, HOUSE, Type.TOWNHOUSE, "");
        this.add(-42, 157, -28, 165, 1, CIVIC, Type.CAFE, "Кондитерская «Захер»");
        this.add(-42, 166, -28, 175, 1, SHOP, Type.FISH, "Мясо и рыба Отто");
        this.add(-42, 176, -28, 184, 1, HOUSE, Type.TOWNHOUSE, "");
        this.add(-86, 157, -50, 184, 2, GREEN, Type.PARK, "Городской парк");
        this.add(50, 157, 86, 184, 2, CIVIC, Type.POOL, "Штадтбад");
        this.add(-121, 157, -94, 184, 2, CIVIC, Type.BUILDERS, "Штайнбау");
        this.add(94, 157, 121, 170, 2, CIVIC, Type.CINEMA, "Кинотеатр «Люмьер»");
        this.row(94, 171, 121, 184, 3, -1, null, "", -1, 0);

        // --- ратуша, церковь, больница, музей ---
        this.add(new Parcel(-12, 191, 12, 212, 2, CIVIC, TOWNHALL_ID, Type.TOWNHALL, "Ратуша"));
        this.add(16, 192, 42, 206, 2, CIVIC, Type.MUSEUM, "Музей Штайнбурга");
        this.add(16, 207, 42, 215, 2, GREEN, Type.YARD, "");
        this.row(16, 216, 42, 232, 3, -1, null, "", -1, 0);
        this.add(-42, 192, -16, 206, 2, CIVIC, Type.RESTAURANT, "Ресторан «Ратскеллер»");
        this.add(-42, 207, -16, 215, 2, GREEN, Type.YARD, "");
        this.row(-42, 216, -16, 232, 3, -1, null, "", -1, 0);
        this.add(58, 192, 82, 218, 2, CIVIC, Type.CHURCH, "Церковь Святого Мартина");
        this.add(50, 219, 86, 232, 3, GREEN, Type.CEMETERY, "Старое кладбище");
        this.add(-86, 192, -50, 207, 2, CIVIC, Type.CLINIC, "Городская больница");
        this.add(-86, 208, -50, 215, 2, GREEN, Type.YARD, "");
        this.row(-86, 216, -50, 232, 3, -1, null, "", -1, 0);
        this.add(-121, 192, -94, 208, 2, HOUSE, Type.APARTMENTS, "");
        this.add(-121, 216, -94, 232, 3, HOUSE, Type.APARTMENTS, "");
        this.add(-121, 209, -94, 215, 2, GREEN, Type.YARD, "");
        this.row(94, 192, 121, 206, 2, -1, null, "", -1, 0);
        this.add(94, 207, 121, 215, 2, GREEN, Type.YARD, "");
        this.row(94, 216, 121, 232, 3, -1, null, "", -1, 0);

        // --- у реки ---
        this.add(-26, 240, -8, 258, 3, CIVIC, Type.ARTEL, "Артель «Набережная»");
        this.row(-42, 240, -27, 258, 3, -1, null, "", -1, 0);
        this.add(8, 243, 26, 258, 3, CIVIC, Type.CAFE, "Кафе «У реки»");
        this.add(new Parcel(28, 248, 42, 258, 3, RIVER_HOUSE, RIVER_ID, Type.RIVER, ""));
        this.row(50, 240, 86, 258, 3, -1, null, "", -1, 0);
        this.row(-86, 240, -50, 258, 3, -1, null, "", -1, 0);
        this.add(-121, 240, -94, 258, 3, CIVIC, Type.GOODS, "Речной порт");
        this.row(94, 240, 121, 258, 3, -1, null, "", -1, 0);

        // --- за путями: рабочая слободка и огороды ---
        for (int a : new int[]{-118, -105, -92, -79, -66, -53, -40, -27, -14, 5, 18, 31, 44, 57, 70, 96, 109}) {
            this.add(a, -44, a + 9, -21, 3, HOUSE, Type.WORKERS, "");
        }

        this.add(-86, -84, -8, -52, 3, GREEN, Type.ALLOTMENT, "Огороды");
        this.add(8, -84, 86, -52, 3, GREEN, Type.ALLOTMENT, "Огороды");
        this.legacy(owned);
        this.index();
        this.number();
    }

    private Parcel add(Parcel p) {
        this.parcels.add(p);
        return p;
    }

    private void add(int a0, int w0, int a1, int w1, int front, int kind, Type type, String name) {
        this.parcels.add(new Parcel(a0, w0, a1, w1, front, kind, this.next++, type, name));
    }

    /**
     * Ряд домов вдоль улицы (фасады к w0 при front 2, к w1 при front 3): ширина каждого — 8–11 блоков.
     * shop — какой по счёту дом занят магазином, sale/saleId — какой продаётся (−1 — никакой).
     */
    private void row(int a0, int w0, int a1, int w1, int front, int shop, Type shopType, String shopName, int sale, int saleId) {
        int[] cut = split(a0, a1);
        for (int i = 0; i + 1 < cut.length; i++) {
            this.lot(cut[i], w0, cut[i + 1] - 1, w1, front, i == shop, shopType, shopName, i == sale ? saleId : 0);
        }
    }

    /** То же вдоль w: фасады к a0 (front 0) или к a1 (front 1). */
    private void col(int a0, int w0, int a1, int w1, int front, int shop, Type shopType, String shopName) {
        int[] cut = split(w0, w1);
        for (int i = 0; i + 1 < cut.length; i++) {
            this.lot(a0, cut[i], a1, cut[i + 1] - 1, front, i == shop, shopType, shopName, 0);
        }
    }

    private void lot(int a0, int w0, int a1, int w1, int front, boolean shop, Type shopType, String shopName, int saleId) {
        if (saleId > 0) {
            this.add(new Parcel(a0, w0, a1, w1, front, SALE, saleId, Type.TOWNHOUSE, ""));
            this.next++;
        } else {
            this.add(a0, w0, a1, w1, front, shop ? SHOP : HOUSE, shop ? shopType : Type.TOWNHOUSE, shop ? shopName : "");
        }
    }

    /** Делит отрезок на дома по 8–11 блоков (границы, последняя — за краем). */
    private static int[] split(int s0, int s1) {
        int len = s1 - s0 + 1;
        int n = Math.max(1, Math.round(len / 9.3F));
        while (n > 1 && len / n < 8) {
            n--;
        }

        int[] out = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            out[i] = s0 + (int)((long)len * i / n);
        }

        return out;
    }

    /** Дома, купленные ещё в старом городе (другая планировка): остаются на своём месте, новое там не строится. */
    private void legacy(Set<Integer> owned) {
        for (int id : owned) {
            boolean known = false;
            for (Parcel p : this.parcels) {
                known |= p.id() == id;
            }

            Parcel old = known ? null : CityPlanOld.find(id);
            if (old != null) {
                this.parcels.removeIf(p -> !owned.contains(p.id())
                    && p.a1() >= old.a0() - 1 && p.a0() <= old.a1() + 1 && p.w1() >= old.w0() - 1 && p.w0() <= old.w1() + 1);
                this.parcels.add(old);
            }
        }
    }

    private void index() {
        java.util.Arrays.fill(this.grid, (short)-1);
        for (int i = 0; i < this.parcels.size(); i++) {
            Parcel p = this.parcels.get(i);
            for (int a = Math.max(A0, p.a0()); a <= Math.min(A1, p.a1()); a++) {
                for (int w = Math.max(W0, p.w0()); w <= Math.min(W1, p.w1()); w++) {
                    this.grid[(a - A0) * (W1 - W0 + 1) + w - W0] = (short)i;
                }
            }
        }
    }

    public CityPlan.Parcel at(int a, int w) {
        if (a < A0 || a > A1 || w < W0 || w > W1) {
            return null;
        }

        int i = this.grid[(a - A0) * (W1 - W0 + 1) + w - W0];
        return i < 0 ? null : this.parcels.get(i);
    }

    public CityPlan.Parcel byId(int id) {
        for (CityPlan.Parcel p : this.parcels) {
            if (p.id() == id) {
                return p;
            }
        }

        return null;
    }

    public CityPlan.Parcel byType(Type type) {
        for (CityPlan.Parcel p : this.parcels) {
            if (p.type() == type) {
                return p;
            }
        }

        return null;
    }

    public List<CityPlan.Parcel> forSale() {
        List<CityPlan.Parcel> out = new ArrayList<>();

        for (CityPlan.Parcel p : this.parcels) {
            if (p.kind() == SALE || p.kind() == RIVER_HOUSE) {
                out.add(p);
            }
        }

        return out;
    }

    public static boolean mansion(CityPlan.Parcel p) {
        return p.type() == Type.MANSION;
    }

    /** Здание с дверью (не парк и не двор). */
    static boolean building(CityPlan.Parcel p) {
        return p.kind() != GREEN;
    }

    // ===================== адреса =====================

    private final Map<Integer, String> address = new HashMap<>();
    private final Map<Integer, Integer> numbers = new HashMap<>();
    private final Map<Integer, Integer> streetOf = new HashMap<>();

    /** Улица, на которую смотрит дверь, и номер: чётные по одну сторону, нечётные по другую, растут от вокзала/от запада. */
    private void number() {
        Map<Integer, List<double[]>> sides = new HashMap<>();
        for (int i = 0; i < this.parcels.size(); i++) {
            Parcel p = this.parcels.get(i);
            if (!building(p)) {
                continue;
            }

            int s = street(p);
            if (s < 0) {
                continue;
            }

            double[] d = CityLife.door(p, false);
            boolean across = STREETS[s].across();
            int side = (across ? d[1] : d[0]) < STREETS[s].c() ? 0 : 1;
            this.streetOf.put(p.id(), s);
            sides.computeIfAbsent(s * 2 + side, k -> new ArrayList<>()).add(new double[]{across ? d[0] : d[1], p.id()});
        }

        for (Map.Entry<Integer, List<double[]>> e : sides.entrySet()) {
            e.getValue().sort((u, v) -> Double.compare(u[0], v[0]));
            int n = e.getKey() % 2 == 0 ? 2 : 1;
            for (double[] q : e.getValue()) {
                this.numbers.put((int)q[1], n);
                this.address.put((int)q[1], STREETS[e.getKey() / 2].name() + ", " + n);
                n += 2;
            }
        }

        // дом в глубине двора, дверь не на улицу: номер ближайшего соседа с буквой («Садовая улица, 7а»), чужие номера не сдвигаются
        Map<Integer, String> yards = new HashMap<>();
        Set<String> taken = new HashSet<>();
        for (Parcel p : this.parcels) {
            if (this.address.containsKey(p.id()) || this.address(p).startsWith("Рыночная") || p.type() == Type.PARK) {
                continue;
            }

            Parcel near = null;
            double bd = 1.0E9;
            for (Parcel q : this.parcels) {
                double d = Math.hypot((p.a0() + p.a1() - q.a0() - q.a1()) / 2.0, (p.w0() + p.w1() - q.w0() - q.w1()) / 2.0);
                if (d < bd && this.address.containsKey(q.id())) {
                    bd = d;
                    near = q;
                }
            }

            for (int k = 0; near != null && k < 8; k++) {
                String t = this.address.get(near.id()) + "абвгдежз".charAt(k);
                if (taken.add(t)) {
                    yards.put(p.id(), t);
                    break;
                }
            }
        }

        this.address.putAll(yards);
    }

    /** Индекс улицы у двери участка (−1 — площадь или старая планировка). */
    static int street(Parcel p) {
        double[] d = CityLife.door(p, false);
        int best = -1;
        double bd = 12.0;
        for (int i = 0; i < STREETS.length; i++) {
            Street s = STREETS[i];
            boolean across = p.front() >= 2;
            if (s.across() != across) {
                continue;
            }

            double along = across ? d[0] : d[1];
            if (along < s.from() - s.half() || along > s.to() + s.half()) {
                continue;
            }

            double off = s.c() - (across ? d[1] : d[0]);
            boolean ahead = p.front() == 0 || p.front() == 2 ? off < 0.0 : off > 0.0;
            if (ahead && Math.abs(off) < bd) {
                bd = Math.abs(off);
                best = i;
            }
        }

        return best;
    }

    /** «Почтовая улица, 7» (у рынка — «Рыночная площадь, …»). */
    public String address(CityPlan.Parcel p) {
        String s = this.address.get(p.id());
        if (s != null) {
            return s;
        }

        return Math.abs(p.a0()) <= 45 && p.w0() >= 150 && p.w1() <= 190 ? "Рыночная площадь, " + (p.a0() > 0 ? 1 : 2) + (p.w0() - 150) / 9 : "участок " + p.id();
    }

    /** Две строки для таблички у двери: улица и номер. */
    String[] plate(CityPlan.Parcel p) {
        String s = this.address(p);
        int k = s.lastIndexOf(", ");
        return k < 0 ? new String[]{s, ""} : new String[]{s.substring(0, k), s.substring(k + 2)};
    }

    public static String title(CityPlan.Parcel p) {
        if (p.type() == Type.RIVER) {
            return "Дом у реки";
        } else if (p.id() == MANSION_A) {
            return "Особняк «Липовый»";
        } else if (p.id() == MANSION_B) {
            return "Особняк «Каштановый»";
        } else if (!p.name().isEmpty()) {
            return p.name();
        } else {
            return (p.kind() == SALE ? "Таунхаус, " : "") + CityBuilder.PLAN.address(p);
        }
    }

    public record Parcel(int a0, int w0, int a1, int w1, int front, int kind, int id, Type type, String name) {
        public boolean contains(int a, int w) {
            return a >= this.a0 && a <= this.a1 && w >= this.w0 && w <= this.w1;
        }

        /** Ширина по фасаду. */
        int width() {
            return this.front >= 2 ? this.a1 - this.a0 + 1 : this.w1 - this.w0 + 1;
        }

        /** Глубина от фасада. */
        int depth() {
            return this.front >= 2 ? this.w1 - this.w0 + 1 : this.a1 - this.a0 + 1;
        }

        /** Клетка вдоль фасада. */
        int u(int a, int w) {
            return this.front >= 2 ? a - this.a0 : w - this.w0;
        }

        /** Клетка вглубь от фасада. */
        int t(int a, int w) {
            return switch (this.front) {
                case 0 -> a - this.a0;
                case 1 -> this.a1 - a;
                case 2 -> w - this.w0;
                default -> this.w1 - w;
            };
        }

        /** Обратно: клетка чертежа (u, t) → координаты города (центр клетки). */
        double[] aw(double u, double t) {
            return switch (this.front) {
                case 0 -> new double[]{this.a0 + t + 0.5, this.w0 + u + 0.5};
                case 1 -> new double[]{this.a1 - t + 0.5, this.w0 + u + 0.5};
                case 2 -> new double[]{this.a0 + u + 0.5, this.w0 + t + 0.5};
                default -> new double[]{this.a0 + u + 0.5, this.w1 - t + 0.5};
            };
        }
    }
}

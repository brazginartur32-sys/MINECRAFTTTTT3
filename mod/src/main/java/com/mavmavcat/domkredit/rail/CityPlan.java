package com.mavmavcat.domkredit.rail;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class CityPlan {
    public static final int HOUSE = 0;
    public static final int SHOP = 1;
    public static final int SALE = 2;
    public static final int RIVER_HOUSE = 3;
    public static final int STATION_HALF = 36;
    public static final int STATION_W0 = 10;
    public static final int STATION_W1 = 44;
    public static final int SQUARE_W1 = 74;
    public static final int SQUARE_HALF = 34;
    public static final int AVENUE_HALF = 4;
    public static final int MARKET_W0 = 150;
    public static final int MARKET_W1 = 190;
    public static final int MARKET_HALF = 24;
    public static final int HALL_W1 = 212;
    public static final int HALL_HALF = 12;
    public static final int CHURCH_A0 = 58;
    public static final int CHURCH_A1 = 82;
    public static final int CHURCH_W0 = 192;
    public static final int CHURCH_W1 = 218;
    public static final int TOWN_HALF = 112;
    public static final int TOWN_W1 = 258;
    public static final int QUAY_W0 = 259;
    public static final int RIVER_W0 = 268;
    public static final int RIVER_W1 = 300;
    public static final int LEFT_W0 = -96;
    public static final int LEFT_W1 = -14;
    public static final int STREET = 5;
    static final int[] CROSS_W = new int[]{102, 128, 236};
    static final int BLOCK_A = 28;
    public final List<CityPlan.Parcel> parcels = new ArrayList<>();
    public static final int MANSION_A = 9100;
    public static final int MANSION_B = 9101;

    public CityPlan() {
        this(Set.of());
    }

    public static String title(CityPlan.Parcel p) {
        if (p.kind() == 3) {
            return "Дом у реки";
        } else if (p.id() == 9100) {
            return "Особняк «Липовый»";
        } else {
            return p.id() == 9101 ? "Особняк «Каштановый»" : "Дом №" + p.id();
        }
    }

    public static boolean mansion(CityPlan.Parcel p) {
        return p.id() == 9100 || p.id() == 9101;
    }

    public CityPlan(Set<Integer> owned) {
        int id = 0;
        int[] wEdges = new int[]{75, CROSS_W[0], CROSS_W[1], 150, 190, CROSS_W[2], 259};

        for (int bi = 0; bi + 1 < wEdges.length; bi++) {
            int w0 = wEdges[bi] + (bi == 0 ? 0 : 3);
            int w1 = wEdges[bi + 1] - 2 - 1;
            if (w1 - w0 >= 8) {
                for (int a = -112; a < 112; a += 28) {
                    id = this.block(a + 2 + 1, w0, a + 28 - 2 - 1, w1, id);
                }
            }
        }

        this.parcels.removeIf(CityPlan::reserved);

        for (int a = -60; a + 10 <= 60; a += 12) {
            this.parcels.add(new CityPlan.Parcel(a, -46, a + 10, -22, 3, 0, id++));
        }

        this.markSale(owned);
    }

    private static boolean reserved(CityPlan.Parcel p) {
        return hits(p, -5, 74, 5, 259) || hits(p, -25, 149, 25, 191) || hits(p, -14, 190, 14, 214) || hits(p, 56, 190, 84, 220) || hits(p, 26, 246, 44, 259);
    }

    private static boolean hits(CityPlan.Parcel p, int a0, int w0, int a1, int w1) {
        return p.a1() >= a0 && p.a0() <= a1 && p.w1() >= w0 && p.w0() <= w1;
    }

    private int block(int a0, int w0, int a1, int w1, int id) {
        int mid = (w0 + w1) / 2;

        for (int row = 0; row < 2; row++) {
            int rw0 = row == 0 ? w0 : mid + 1;
            int rw1 = row == 0 ? mid : w1;
            if (rw1 - rw0 >= 6) {
                int a = a0;

                while (a1 - a >= 6) {
                    int width = 7 + Math.floorMod(id * 7 + a * 3, 5);
                    int end = Math.min(a1, a + width - 1);
                    if (a1 - end < 6) {
                        end = a1;
                    }

                    int kind = Math.floorMod(id * 13, 9) == 0 ? 1 : 0;
                    this.parcels.add(new CityPlan.Parcel(a, rw0, end, rw1, row == 0 ? 2 : 3, kind, id++));
                    a = end + 1;
                }
            }
        }

        return id;
    }

    private void markSale(Set<Integer> owned) {
        int sold = 0;

        for (int i = 0; i < this.parcels.size() && sold < 2; i++) {
            CityPlan.Parcel p = this.parcels.get(i);
            if (p.kind() == 0 && p.w0() > CROSS_W[0] && p.w1() < 150 && Math.abs(p.a0()) > 30) {
                if (owned.contains(p.id())) {
                    this.parcels.set(i, new CityPlan.Parcel(p.a0(), p.w0(), p.a1(), p.w1(), p.front(), 2, p.id()));
                }

                sold++;
            }
        }

        int w0 = CROSS_W[0] + 2 + 1;
        int w1 = CROSS_W[1] - 2 - 1;
        int[][] blocks = new int[][]{{-81, -59, 9100}, {59, 81, 9101}};

        for (int[] bl : blocks) {
            this.parcels.removeIf(px -> px.a1() >= bl[0] && px.a0() <= bl[1] && px.w1() >= w0 && px.w0() <= w1 && !owned.contains(px.id()));
            boolean free = true;

            for (CityPlan.Parcel p : this.parcels) {
                free &= p.a1() < bl[0] || p.a0() > bl[1] || p.w1() < w0 || p.w0() > w1;
            }

            if (free) {
                this.parcels.add(new CityPlan.Parcel(bl[0], w0, bl[1], w1, 2, 2, bl[2]));
            }
        }

        this.parcels.add(new CityPlan.Parcel(28, 248, 42, 258, 3, 3, 9000));
    }

    public CityPlan.Parcel at(int a, int w) {
        for (CityPlan.Parcel p : this.parcels) {
            if (p.contains(a, w)) {
                return p;
            }
        }

        return null;
    }

    public List<CityPlan.Parcel> forSale() {
        List<CityPlan.Parcel> out = new ArrayList<>();

        for (CityPlan.Parcel p : this.parcels) {
            if (p.kind() == 2 || p.kind() == 3) {
                out.add(p);
            }
        }

        return out;
    }

    public record Parcel(int a0, int w0, int a1, int w1, int front, int kind, int id) {
        public boolean contains(int a, int w) {
            return a >= this.a0 && a <= this.a1 && w >= this.w0 && w <= this.w1;
        }
    }
}

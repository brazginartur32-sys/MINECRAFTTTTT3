package com.mavmavcat.domkredit.rail;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Планировка города до 1.26 — только чтобы дома, купленные в старых мирах, остались на своём месте. */
final class CityPlanOld {
    private static final int HOUSE = 0;
    private static final int SHOP = 1;
    private static final int SALE = 2;
    private static final int RIVER_HOUSE = 3;
    private static final int STATION_HALF = 36;
    private static final int STATION_W0 = 10;
    private static final int STATION_W1 = 44;
    private static final int SQUARE_W1 = 74;
    private static final int SQUARE_HALF = 34;
    private static final int AVENUE_HALF = 4;
    private static final int MARKET_W0 = 150;
    private static final int MARKET_W1 = 190;
    private static final int MARKET_HALF = 24;
    private static final int HALL_W1 = 212;
    private static final int HALL_HALF = 12;
    private static final int CHURCH_A0 = 58;
    private static final int CHURCH_A1 = 82;
    private static final int CHURCH_W0 = 192;
    private static final int CHURCH_W1 = 218;
    private static final int TOWN_HALF = 112;
    private static final int TOWN_W1 = 258;
    private static final int QUAY_W0 = 259;
    private static final int RIVER_W0 = 268;
    private static final int RIVER_W1 = 300;
    private static final int LEFT_W0 = -96;
    private static final int LEFT_W1 = -14;
    private static final int STREET = 5;
    static final int[] CROSS_W = new int[]{102, 128, 236};
    static final int BLOCK_A = 28;
    private final List<Parcel> parcels = new ArrayList<>();
    private static final int MANSION_A = 9100;
    private static final int MANSION_B = 9101;

        private CityPlanOld(Set<Integer> owned) {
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

        this.parcels.removeIf(CityPlanOld::reserved);

        for (int a = -60; a + 10 <= 60; a += 12) {
            this.parcels.add(new Parcel(a, -46, a + 10, -22, 3, 0, id++));
        }

        this.markSale(owned);
    }

    private static boolean reserved(Parcel p) {
        return hits(p, -5, 74, 5, 259) || hits(p, -25, 149, 25, 191) || hits(p, -14, 190, 14, 214) || hits(p, 56, 190, 84, 220) || hits(p, 26, 246, 44, 259);
    }

    private static boolean hits(Parcel p, int a0, int w0, int a1, int w1) {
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
                    this.parcels.add(new Parcel(a, rw0, end, rw1, row == 0 ? 2 : 3, kind, id++));
                    a = end + 1;
                }
            }
        }

        return id;
    }

    private void markSale(Set<Integer> owned) {
        int sold = 0;

        for (int i = 0; i < this.parcels.size() && sold < 2; i++) {
            Parcel p = this.parcels.get(i);
            if (p.kind() == 0 && p.w0() > CROSS_W[0] && p.w1() < 150 && Math.abs(p.a0()) > 30) {
                if (owned.contains(p.id())) {
                    this.parcels.set(i, new Parcel(p.a0(), p.w0(), p.a1(), p.w1(), p.front(), 2, p.id()));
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

            for (Parcel p : this.parcels) {
                free &= p.a1() < bl[0] || p.a0() > bl[1] || p.w1() < w0 || p.w0() > w1;
            }

            if (free) {
                this.parcels.add(new Parcel(bl[0], w0, bl[1], w1, 2, 2, bl[2]));
            }
        }

        this.parcels.add(new Parcel(28, 248, 42, 258, 3, 3, 9000));
    }

    /** Участок старой планировки по номеру (уже как дом на продажу) или null. */
    static CityPlan.Parcel find(int id) {
        for (CityPlanOld.Parcel p : new CityPlanOld(Set.of(id)).parcels) {
            if (p.id() == id) {
                return new CityPlan.Parcel(p.a0(), p.w0(), p.a1(), p.w1(), p.front(), CityPlan.SALE, id, CityPlan.Type.TOWNHOUSE, "Дом №" + id);
            }
        }

        return null;
    }

    private record Parcel(int a0, int w0, int a1, int w1, int front, int kind, int id) {
    }
}

package com.mavmavcat.domkredit.metro;

import net.minecraft.util.Mth;

public final class CarLayout {
    static final double R = 0.3;
    public final double len;
    public final double width;
    public final double[][] seats;
    public final double seatLat;
    public final double seatY;
    public final double[] doors;
    public final double doorHalf;
    public final double wall;
    public final double bench;
    public final double[][] benches;
    public final double cab;
    public final double exit;
    public final double platformLat;
    public final double seatFront;
    public final double seatBack;
    public final double seatWall;
    public final double seatTop;
    public final double backTop;
    public final double floor;
    public static final CarLayout METRO = new CarLayout(
        12.0,
        2.8,
        new double[][]{
            {-1.395, 1.0}, {0.0, 1.0}, {1.395, 1.0}, {-1.395, -1.0}, {0.0, -1.0}, {1.395, -1.0}, {-4.45, 1.0}, {4.45, 1.0}, {-4.45, -1.0}, {4.45, -1.0}
        },
        0.92,
        1.47,
        new double[]{-3.0, 3.0},
        0.35000000000000003,
        1.02,
        0.6000000000000001,
        new double[][]{{0.0, 2.12}, {3.88, 4.97}},
        5.0,
        1.45,
        2.5999999999999996,
        0.9,
        1.2,
        1.3,
        1.5,
        2.1,
        1.0
    );

    public CarLayout(
        double len,
        double width,
        double[][] seats,
        double seatLat,
        double seatY,
        double[] doors,
        double doorHalf,
        double wall,
        double bench,
        double[][] benches,
        double cab,
        double exit,
        double platformLat,
        double seatFront,
        double seatBack,
        double seatWall,
        double seatTop,
        double backTop,
        double floor
    ) {
        this.len = len;
        this.width = width;
        this.seats = seats;
        this.seatLat = seatLat;
        this.seatY = seatY;
        this.doors = doors;
        this.doorHalf = doorHalf;
        this.wall = wall;
        this.bench = bench;
        this.benches = benches;
        this.cab = cab;
        this.exit = exit;
        this.platformLat = platformLat;
        this.seatFront = seatFront;
        this.seatBack = seatBack;
        this.seatWall = seatWall;
        this.seatTop = seatTop;
        this.backTop = backTop;
        this.floor = floor;
    }

    private boolean onBench(double a) {
        double x = Math.abs(a);

        for (double[] b : this.benches) {
            if (x >= b[0] && x <= b[1]) {
                return true;
            }
        }

        return false;
    }

    public double side(double a) {
        return !this.onBench(a - 0.3) && !this.onBench(a) && !this.onBench(a + 0.3) ? this.wall : this.bench;
    }

    public boolean inDoor(double a) {
        for (double d : this.doors) {
            if (Math.abs(a - d) <= this.doorHalf) {
                return true;
            }
        }

        return false;
    }

    public double nearestDoor(double a) {
        double best = this.doors[0];

        for (double d : this.doors) {
            if (Math.abs(a - d) < Math.abs(a - best)) {
                best = d;
            }
        }

        return best;
    }

    public double minA(int car, int cars) {
        return this.cab > 0.0 && car == cars - 1 ? -this.cab + 0.3 : -this.len / 2.0 + 0.05 + 0.3;
    }

    public double maxA(int car, int cars) {
        return this.cab > 0.0 && car == 0 ? this.cab - 0.3 : this.len / 2.0 - 0.05 - 0.3;
    }

    private double limit(double a, double l, boolean doorsOpen) {
        return l > 0.0 && doorsOpen && this.inDoor(a) ? this.exit + 0.4 : this.side(a);
    }

    public double[] step(double a, double l, double da, double dl, int car, int cars, boolean doorsOpen) {
        double na = Mth.clamp(a + da, this.minA(car, cars), this.maxA(car, cars));
        if (Math.abs(l) > this.limit(na, l, doorsOpen) + 1.0E-6) {
            na = a;
        }

        double nl = Mth.clamp(l + dl, -this.side(na), this.limit(na, 1.0, doorsOpen));
        return new double[]{na, nl};
    }

    public boolean outside(double a, double l, boolean doorsOpen) {
        return doorsOpen && this.inDoor(a) && l > this.exit;
    }

    public boolean seatAt(double a) {
        return this.onBench(a) && !this.inDoor(a);
    }
}

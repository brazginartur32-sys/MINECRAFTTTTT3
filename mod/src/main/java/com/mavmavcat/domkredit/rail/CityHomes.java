package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.HouseSockets;
import com.mavmavcat.domkredit.house.Interior;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Внутренность домов Штайнбурга: лестницы в два марша с площадкой (без дыр и обрывов на любом этаже),
 * комнаты с дверями, кухня, ванная, свет от выключателей и розетки — чтобы дом подключался к электричеству, как в Кредитограде.
 */
final class CityHomes {
    private static final Direction N = Direction.NORTH;
    private static final Direction S = Direction.SOUTH;
    private static final Direction E = Direction.EAST;
    private static final Direction W = Direction.WEST;

    private CityHomes() {
    }

    /**
     * Лестница в два марша на все этажи. Первый марш — в столбце xr, площадка, второй марш обратно — в столбце xl (рядом).
     * entry — ряд, с которого начинают подъём и куда выходят этажом выше; dz — куда идёт первый марш.
     * upper — чем отгорожен проём сбоку на верхних этажах (null — там уже стена).
     */
    static void flight(Blueprint b, Block step, Block panel, BlockState body, int xr, int xl, int entry, int dz, int floors, int fh, BlockState upper) {
        int n1 = (fh + 1) / 2;
        int n2 = fh - n1;
        Direction up = dz > 0 ? S : N;
        Direction side = xr > xl ? E : W;
        int land = entry + dz * (n1 + 1);
        for (int k = 0; k + 1 < floors; k++) {
            int y0 = k * fh;
            // проём в перекрытии: только там, где иначе ударишься головой
            for (int r = n1 > n2 ? 2 : 1; r <= n1 + 1; r++) {
                b.air(xr, y0 + fh, entry + dz * r);
            }

            for (int r = n1 - n2 + 2; r <= n1 + 1; r++) {
                b.air(xl, y0 + fh, entry + dz * r);
            }

            for (int i = 0; i < n1; i++) {
                int z = entry + dz * (1 + i);
                b.set(xr, y0 + 1 + i, z, Blueprint.stairs(step, up));
                if (k == 0 && i > 0) {
                    b.fill(xr, 1, z, xr, i, z, body);
                }
            }

            for (int x : new int[]{xr, xl}) {
                b.set(x, y0 + n1, land, body);
                if (k == 0 && n1 > 1) {
                    b.fill(x, 1, land, x, n1 - 1, land, body);
                }
            }

            for (int j = 0; j < n2; j++) {
                int z = entry + dz * (n1 - j);
                int y = y0 + n1 + 1 + j;
                b.set(xl, y, z, Blueprint.stairs(step, up.getOpposite()));
                if (k == 0) {
                    b.fill(xl, 1, z, xl, y - 1, z, body);
                }
            }
        }

        // перила: у перепада выше блока — откинутый люк, на последнем этаже — ограда перед проёмом
        int last = floors - 1;
        for (int k = 0; k + 1 < floors; k++) {
            int y0 = k * fh;
            for (int j = 0; j < n2; j++) {
                int r = n1 - j;
                int top = y0 + n1 + 2 + j;
                if (top - (y0 + 1 + r) > 1 && !b.has(xr, top, entry + dz * r)) {
                    b.set(xr, top, entry + dz * r, Blueprint.trapdoor(panel, side, false, true));
                }

                if (k == 0 && !b.has(xl, top, entry + dz * r)) {
                    b.set(xl, top, entry + dz * r, Blueprint.trapdoor(panel, side, false, true));
                }
            }

            if (k == 0) {
                b.set(xl, n1 + 1, land, Blueprint.trapdoor(panel, side, false, true));
            } else if (upper != null) {
                rail(b, xl, side, y0 + 1, entry, dz, n1, n2, upper);
            }
        }

        if (floors > 1) {
            int y = last * fh + 1;
            b.set(xr, y, entry + (n1 > n2 ? dz : 0), upper != null ? upper : fenceOf(step).defaultBlockState());
            if (upper != null) {
                rail(b, xl, side, y, entry, dz, n1, n2, upper);
                for (int x : new int[]{xr, xl}) {
                    if (!b.has(x, y, land + dz) && b.has(x, y - 1, land + dz)) {
                        b.set(x, y, land + dz, upper);
                    }
                }
            }
        }
    }

    private static void rail(Blueprint b, int xl, Direction side, int y, int entry, int dz, int n1, int n2, BlockState upper) {
        for (int r = n1 - n2 + 1; r <= n1 + 1; r++) {
            b.set(xl - side.getStepX(), y, entry + dz * r, upper);
        }
    }

    static Block fenceOf(Block step) {
        if (step == Blocks.DARK_OAK_STAIRS) {
            return Blocks.DARK_OAK_FENCE;
        } else if (step == Blocks.SPRUCE_STAIRS) {
            return Blocks.SPRUCE_FENCE;
        } else {
            return step == Blocks.BIRCH_STAIRS ? Blocks.BIRCH_FENCE : Blocks.OAK_FENCE;
        }
    }

    /** Свет: в домах на продажу — потолочные лампы от выключателей, у жителей — фонари (им генератор не заправляют). */
    private static void light(Blueprint b, Interior in, int x, int y, int z, boolean live) {
        if (b.has(x, y, z) || !b.has(x, y + 1, z)) {
            return;
        }

        if (live) {
            in.ceilingLight(x, y, z);
        } else {
            b.set(x, y, z, Blueprint.lantern(true));
        }
    }

    private static void socket(Blueprint b, int x, int y, int z, Direction facing) {
        Direction back = facing.getOpposite();
        BlockState wall = b.get(x + back.getStepX(), y, z + back.getStepZ());
        if (!b.has(x, y, z) && HouseSockets.wall(wall)) {
            b.set(x, y, z, HouseSockets.socket(facing));
        }
    }

    private static void rug(Blueprint b, int x0, int z0, int x1, int z1, Block rug) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (!b.has(x, 1, z) && b.has(x, 0, z)) {
                    b.set(x, 1, z, rug);
                }
            }
        }
    }

    private static void rug(Blueprint b, int x0, int y, int z0, int x1, int z1, Block rug) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (!b.has(x, y, z) && b.has(x, y - 1, z)) {
                    b.set(x, y, z, rug);
                }
            }
        }
    }

    private static final Block[] RUG = new Block[]{
        Blocks.RED_CARPET, Blocks.CYAN_CARPET, Blocks.LIGHT_GRAY_CARPET, Blocks.GREEN_CARPET, Blocks.BLUE_CARPET, Blocks.ORANGE_CARPET, Blocks.WHITE_CARPET
    };
    private static final Block[] BED = new Block[]{
        Blocks.RED_BED, Blocks.BLUE_BED, Blocks.GREEN_BED, Blocks.WHITE_BED, Blocks.LIGHT_BLUE_BED, Blocks.BROWN_BED, Blocks.YELLOW_BED, Blocks.CYAN_BED
    };
    private static final String[] COLOR = new String[]{"light_gray", "gray", "brown", "green", "blue", "red", "white", "black"};

    /**
     * Обстановка жилого дома: x0..x1, z0..z1 — пол внутри стен, c — столбец входной двери, live — дом на продажу (всё подключается).
     * ground — жить ли на первом этаже (в доме с магазином там торговый зал).
     */
    static void furnish(Blueprint b, Interior in, CityArch.Style s, int x0, int x1, int z0, int z1, int floors, int c, int seed, boolean live, boolean ground, boolean back) {
        int rows = z1 - z0 + 1;
        int cols = x1 - x0 + 1;
        Block step = CityArch.stairBlock(s.wood());
        boolean stairs = floors > 1 && rows >= 7;
        if (stairs) {
            flight(b, step, s.shutter(), s.floor().defaultBlockState(), x1, x1 - 1, z0 + 3, -1, floors, 4, null);
        }

        boolean wide = rows < 8 && cols >= 12;
        if (ground) {
            if (wide) {
                groundWide(b, in, s, x0, x1, z0, z1, c, seed, live);
            } else {
                ground(b, in, s, x0, x1, z0, z1, c, seed, live, back);
            }
        }

        for (int k = 1; k < floors; k++) {
            if (wide) {
                upperWide(b, in, s, x0, x1, z0, z1, k, seed, live);
            } else {
                upper(b, in, s, x0, x1, z0, z1, k, k == floors - 1, c, seed, live);
            }
        }
    }

    /** Кухня вдоль задней стены от xa до xb: холодильник, плита, мойка, столешница с техникой, полки. */
    private static void kitchen(Blueprint b, Interior in, CityArch.Style s, int xa, int xb, int z, int step, boolean live) {
        int n = Math.abs(xb - xa) + 1;
        // за кухней — глухая стена: на ней полки и розетка
        for (int i = 0; i < n; i++) {
            b.fill(xa + i * step, 2, z + 1, xa + i * step, 3, z + 1, s.wall());
        }

        in.fridge(xa, 1, z, S);
        if (n >= 4) {
            in.counter(xa + step, 1, z, S);
            in.stove(xa + 2 * step, 1, z, S);
            in.sink(xa + 3 * step, 1, z, S);
            for (int i = 4; i < n; i++) {
                in.counter(xa + i * step, 1, z, S);
            }

            in.onTop(xa + step, 2, z, "microwave", S);
            in.upper(xa + step, 3, z, S, false);
            in.upper(xa + 3 * step, 3, z, S, true);
            if (n >= 6) {
                socket(b, xa + 5 * step, 2, z, N);
                in.upper(xa + 4 * step, 3, z, S, true);
            }
        } else {
            if (n > 1) {
                in.stove(xa + step, 1, z, S);
            }

            if (n > 2) {
                in.sink(xa + 2 * step, 1, z, S);
                in.upper(xa + 2 * step, 3, z, S, true);
            }
        }
    }

    private static void ground(Blueprint b, Interior in, CityArch.Style s, int x0, int x1, int z0, int z1, int c, int seed, boolean live, boolean back) {
        String color = COLOR[Math.floorMod(seed >> 21, COLOR.length)];
        Block rug = RUG[Math.floorMod(seed >> 11, RUG.length)];
        int rows = z1 - z0 + 1;
        in.doorMat(c, 1, z0, N);
        kitchen(b, in, s, x0, back ? c - 1 : c + 1, z1, 1, live);
        // столовая у задней стены справа
        if (x1 - c >= 2) {
            in.table(x1 - 1, 1, z1 - 2);
            in.table(x1, 1, z1 - 2);
            in.chair(x1 - 1, 1, z1 - 3, N);
            in.chair(x1, 1, z1 - 3, N);
            in.chair(x1 - 1, 1, z1 - 1, S);
            in.chair(x1, 1, z1 - 1, S);
            b.set(x1, 2, z1 - 2, Blocks.POTTED_BLUE_ORCHID);
        }

        // гостиная слева от входа: диван у стены, журнальный столик, ковёр
        in.drawer(x0, 1, z0, W);
        in.lamp(x0, 2, z0, color.equals("black") ? "white" : color);
        int len = Math.min(3, rows - 5);
        in.sofa(x0, 1, z0 + 1, S, len, W, color);
        if (c - x0 >= 3) {
            in.table(x0 + 1, 1, z0 + 2);
        }

        rug(b, x0 + 1, z0 + 1, Math.min(x0 + 2, c - 1), z0 + len, rug);
        int tv = x1 - 2;
        if (tv > c) {
            in.drawer(tv, 1, z0 + 1, E);
            in.tv(tv, 2, z0 + 1, E);
            socket(b, tv, 1, z0, S);
        }

        if (rows >= 10) {
            b.fill(x0, 1, z0 + 5, x0, 2, z0 + 5, Blocks.BOOKSHELF);
            in.cabinet(x0, 1, z0 + 4, W, false);
            socket(b, x0, 1, z0 + 6, E);
        }

        light(b, in, c, 3, z0 + 1, live);
        light(b, in, x0 + 1, 3, z0 + 2, live);
        light(b, in, c, 3, z1 - 3, live);
        light(b, in, x1 - 1, 3, z1 - 2, live);
        if (live) {
            in.entranceSwitch(c, 1, z0 - 1, S);
            if (back) {
                in.roomSwitch(c, 1, z1 + 1, N);
            }
        }
    }

    private static void groundWide(Blueprint b, Interior in, CityArch.Style s, int x0, int x1, int z0, int z1, int c, int seed, boolean live) {
        String color = COLOR[Math.floorMod(seed >> 21, COLOR.length)];
        Block rug = RUG[Math.floorMod(seed >> 11, RUG.length)];
        in.doorMat(c, 1, z0, N);
        kitchen(b, in, s, x1, c + 1, z1, -1, live);
        in.table(c + 2, 1, z0 + 1);
        in.table(c + 3, 1, z0 + 1);
        in.chair(c + 2, 1, z0, N);
        in.chair(c + 3, 1, z0, N);
        in.chair(c + 2, 1, z0 + 2, S);
        in.chair(c + 3, 1, z0 + 2, S);
        b.set(c + 2, 2, z0 + 1, Blocks.POTTED_RED_TULIP);
        in.drawer(x0, 1, z0, W);
        in.lamp(x0, 2, z0, color.equals("black") ? "white" : color);
        in.sofa(x0, 1, z0 + 1, S, 4, W, color);
        in.table(x0 + 2, 1, z0 + 2);
        in.armchair(x0 + 2, 1, z0, N, color);
        rug(b, x0 + 1, z0 + 1, x0 + 4, z0 + 4, rug);
        b.fill(x0 + 1, 2, z1 + 1, x0 + 4, 3, z1 + 1, s.wall());
        in.drawer(x0 + 2, 1, z1, S);
        in.drawer(x0 + 3, 1, z1, S);
        in.tv(x0 + 2, 2, z1, S);
        b.fill(x0, 1, z1, x0, 2, z1, Blocks.BOOKSHELF);
        socket(b, x0 + 4, 1, z1, N);
        light(b, in, x0 + 2, 3, z0 + 3, live);
        light(b, in, c, 3, z0 + 2, live);
        light(b, in, c + 3, 3, z1 - 2, live);
        if (live) {
            in.entranceSwitch(c, 1, z0 - 1, S);
            in.switchAt(x1, 2, z1 - 2, W);
        }
    }

    private static void door(Blueprint b, CityArch.Style s, int x, int y, int z, Direction facing) {
        b.door(x, y, z, s.door(), facing, false);
    }

    private static void bath(Blueprint b, Interior in, int x0, int x1, int y, int z0, int z1, int doorX, boolean live) {
        b.fill(x0, y - 1, z0, x1, y - 1, z1, Blocks.SMOOTH_QUARTZ);
        in.bath(x0, y, z0, E);
        in.basin(x0, y, z0 + 1, W);
        in.toilet(x0, y, z0 + 2, W);
        if (x1 - x0 >= 3) {
            in.cabinet(x1, y, z0, N, false);
        }

        rug(b, x0 + 1, y, z0 + 1, x0 + 1, z0 + 1, Blocks.LIGHT_BLUE_CARPET);
        light(b, in, x0 + 1, y + 2, z0 + 1, live);
        if (live) {
            in.roomSwitch(doorX, y, z1 + 1, N);
        }
    }

    private static void study(Blueprint b, Interior in, int x0, int x1, int y, int z0, int z1, int doorX, String color, boolean live) {
        // за дверью на балкон стола быть не должно
        int at = b.get(x0, y, z0 - 1).getBlock() instanceof net.minecraft.world.level.block.DoorBlock ? x1 : x0;
        in.desk(at, y, z0, N);
        in.computer(at, y + 1, z0, N);
        in.chair(at, y, z0 + 1, S);
        if (x1 - x0 >= 2) {
            b.fill(x1, y, z0, x1, y + 1, z0, Blocks.BOOKSHELF);
            in.armchair(x0, y, z1, W, color);
        }

        socket(b, x0 + 1, y, z0, S);
        light(b, in, Math.min(x0 + 1, x1), y + 2, z0 + 1, live);
        if (live) {
            in.roomSwitch(doorX, y, z1 + 1, N);
        }
    }

    /** Верхний этаж: спереди — ванная (на втором) или кабинет, сзади — спальня; лестница справа, между ними коридор. */
    private static void upper(Blueprint b, Interior in, CityArch.Style s, int x0, int x1, int z0, int z1, int k, boolean top, int c, int seed, boolean live) {
        int y = k * 4 + 1;
        int rows = z1 - z0 + 1;
        int px = x1 - 2;
        int dx = px - 1;
        String color = COLOR[Math.floorMod(seed >> 21, COLOR.length)];
        BlockState wall = s.wall().defaultBlockState();
        // перегородка у лестницы и поперечная стена передней комнаты
        b.fill(px, y, z0, px, y + 2, z0 + 2, wall);
        b.fill(x0, y, z0 + 3, px, y + 2, z0 + 3, wall);
        door(b, s, dx, y, z0 + 3, S);
        int xw = dx - x0 + 1 >= 7 ? x0 + 4 : -1;
        if (xw > 0) {
            b.fill(xw, y, z0, xw, y + 2, z0 + 2, wall);
            door(b, s, xw - 1, y, z0 + 3, S);
            bath(b, in, x0, xw - 1, y, z0, z0 + 2, xw - 1, live);
            study(b, in, xw + 1, dx, y, z0, z0 + 2, dx, color, live);
        } else if (k == 1) {
            bath(b, in, x0, dx, y, z0, z0 + 2, dx, live);
        } else {
            study(b, in, x0, dx, y, z0, z0 + 2, dx, color, live);
        }

        // коридор
        int hall = z0 + 4;
        boolean split = rows >= 10;
        int zb = split ? z0 + 6 : hall;
        light(b, in, px, y + 2, hall, live);
        if (live && split) {
            in.switchAt(px, y + 1, hall, S);
        }

        int bx = x0 + 1;
        if (split) {
            b.fill(x0, y, z0 + 5, x1, y + 2, z0 + 5, wall);
            int door = Math.min(px, x0 + 4);
            door(b, s, door, y, z0 + 5, S);
            if (live) {
                in.roomSwitch(door, y, z0 + 5, S);
            }

            b.set(x1, y, hall, Blocks.POTTED_BAMBOO);
        } else if (live) {
            in.switchAt(px, y + 1, hall, S);
        }

        // спальня: на третьем этаже — детская с двумя кроватями
        Block bed = BED[Math.floorMod(seed + k * 5, BED.length)];
        Block rug = RUG[Math.floorMod((seed >> 11) + k, RUG.length)];
        in.drawer(x0, y, z1, S);
        in.lamp(x0, y + 1, z1, "white");
        b.bed(bx, y, z1 - 1, bed, S);
        if (k == 1) {
            b.bed(bx + 1, y, z1 - 1, bed, S);
            in.drawer(bx + 2, y, z1, S);
            socketAbove(b, bx + 2, y + 1, z1, s);
        } else {
            in.drawer(bx + 1, y, z1, S);
            b.bed(bx + 3, y, z1 - 1, BED[Math.floorMod(seed + k * 5 + 3, BED.length)], S);
            socketAbove(b, bx + 1, y + 1, z1, s);
        }

        rug(b, bx, y, Math.max(zb, z1 - 2), Math.min(bx + 2, x1 - 2), z1 - 2, rug);
        in.cabinet(x1, y, z1, E, false);
        in.cabinet(x1, y + 1, z1, E, false);
        in.cabinet(x1, y, z1 - 1, E, true);
        in.cabinet(x1, y + 1, z1 - 1, E, true);
        if (split) {
            in.desk(x1, y, zb, E);
            in.computer(x1, y + 1, zb, E);
            in.chair(x1 - 1, y, zb, W);
            socket(b, x1, y, zb + 1, W);
            b.set(x0, y, zb, Blocks.POTTED_FERN);
        }

        light(b, in, x0 + 2, y + 2, Math.max(zb, z1 - 2), live);
        light(b, in, x1 - 1, y + 2, Math.max(zb, z1 - 2), live);
    }

    /** Розетка над тумбочкой: окно за ней закладывается. */
    private static void socketAbove(Blueprint b, int x, int y, int z, CityArch.Style s) {
        b.set(x, y, z + 1, s.wall());
        socket(b, x, y, z, N);
    }

    /** Широкий, но неглубокий дом (у реки): слева спальня во всю глубину, посередине кабинет, сзади ванная. */
    private static void upperWide(Blueprint b, Interior in, CityArch.Style s, int x0, int x1, int z0, int z1, int k, int seed, boolean live) {
        int y = k * 4 + 1;
        int px = x1 - 2;
        int xm = x0 + 5;
        String color = COLOR[Math.floorMod(seed >> 21, COLOR.length)];
        BlockState wall = s.wall().defaultBlockState();
        b.fill(px, y, z0, px, y + 2, z0 + 2, wall);
        b.fill(xm, y, z0, xm, y + 2, z1, wall);
        door(b, s, xm, y, z0 + 3, E);
        b.fill(xm + 1, y, z0 + 4, x1, y + 2, z0 + 4, wall);
        // кабинет, открытый в коридор
        in.desk(xm + 1, y, z0, N);
        in.computer(xm + 1, y + 1, z0, N);
        in.chair(xm + 1, y, z0 + 1, S);
        b.fill(px - 1, y, z0, px - 1, y + 1, z0, Blocks.BOOKSHELF);
        in.armchair(px - 1, y, z0 + 1, E, color);
        socket(b, px - 1, y, z0 + 2, W);
        light(b, in, xm + 2, y + 2, z0 + 1, live);
        light(b, in, px, y + 2, z0 + 3, live);
        if (live) {
            in.switchAt(px, y + 1, z0 + 3, S);
        }

        // ванная сзади (на третьем — гардеробная)
        door(b, s, px, y, z0 + 4, S);
        int za = z0 + 5;
        if (k == 1) {
            b.fill(xm + 1, y - 1, za, x1, y - 1, z1, Blocks.SMOOTH_QUARTZ);
            in.bath(xm + 1, y, z1, E);
            in.basin(xm + 4, y, z1, S);
            in.toilet(x1, y, z1, S);
        } else {
            for (int x = xm + 1; x <= x1; x += 1) {
                in.cabinet(x, y, z1, S, (x & 1) == 0);
                in.cabinet(x, y + 1, z1, S, (x & 1) == 0);
            }
        }

        light(b, in, xm + 4, y + 2, za, live);
        if (live) {
            in.roomSwitch(px, y, z0 + 4, S);
            in.roomSwitch(xm, y, z0 + 3, W);
        }

        // спальня
        Block bed = BED[Math.floorMod(seed + k * 5, BED.length)];
        b.fill(x0, y + 1, z1 + 1, x0 + 3, y + 2, z1 + 1, wall);
        in.drawer(x0, y, z1, S);
        in.lamp(x0, y + 1, z1, "white");
        b.bed(x0 + 1, y, z1 - 1, bed, S);
        b.bed(x0 + 2, y, z1 - 1, bed, S);
        in.drawer(x0 + 3, y, z1, S);
        socket(b, x0 + 3, y + 1, z1, N);
        in.cabinet(x0, y, z0, N, false);
        in.cabinet(x0, y + 1, z0, N, false);
        in.sofa(x0, y, z0 + 2, S, 2, W, color);
        rug(b, x0 + 1, y, z0 + 2, x0 + 3, z1 - 2, RUG[Math.floorMod((seed >> 11) + k, RUG.length)]);
        light(b, in, x0 + 2, y + 2, z0 + 2, live);
    }

    // ===================== проверка =====================

    /**
     * Обходит здание ногами от двери: куда можно дойти, подняться, спуститься. Возвращает ошибки: этаж, куда не попасть,
     * и дыру — место, откуда шаг в сторону роняет больше чем на блок.
     */
    static java.util.List<String> walk(Blueprint b, int doorX, int doorZ, int floors, int fh) {
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Map<Long, Integer> seen = new java.util.HashMap<>();
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        int[] start = new int[]{doorX, 2, doorZ + 1};
        q.add(start);
        seen.put(BlockPos.asLong(start[0], start[1], start[2]), 0);
        int[] per = new int[floors + 1];
        while (!q.isEmpty()) {
            int[] p = q.poll();
            if (p[1] % 2 == 0 && (p[1] / 2 - 1) % fh == 0 && (p[1] / 2 - 1) / fh < floors) {
                per[(p[1] / 2 - 1) / fh]++;
            }

            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = p[0] + d.getStepX();
                int z = p[2] + d.getStepZ();
                if (x < 0 || z < doorZ || x >= b.width || z >= b.depth || panel(b, p[0], p[1] / 2, p[2], d) || panel(b, x, p[1] / 2, z, d.getOpposite())) {
                    continue;
                }

                // высота в половинках блока, куда ставится нога в соседней клетке
                int h = Integer.MIN_VALUE;
                for (int t = p[1] + 2; t >= 0; t--) {
                    if (top(b, x, t, z)) {
                        BlockState under = b.get(x, (t - 1) / 2, z);
                        boolean climb = t - p[1] <= 1
                            || t - p[1] == 2 && under.getBlock() instanceof StairBlock && under.getValue(StairBlock.FACING) == d;
                        if (climb) {
                            h = t;
                        }

                        break;
                    }
                }

                if (h == Integer.MIN_VALUE) {
                    continue;
                }

                int high = Math.max(h, p[1]);
                if (!clear(b, x, h, z, high) || !clear(b, p[0], p[1], p[2], high)) {
                    continue;
                }

                if (p[1] - h > 3 && z > doorZ) {
                    if (bad.size() < 6) {
                        bad.add("дыра: с " + p[0] + "," + p[1] / 2.0 + "," + p[2] + " падение в " + x + "," + h / 2.0 + "," + z);
                    }

                    continue;
                }

                if (seen.putIfAbsent(BlockPos.asLong(x, h, z), 0) == null) {
                    q.add(new int[]{x, h, z});
                }
            }
        }

        for (int k = 0; k < floors; k++) {
            if (per[k] < 8) {
                bad.add("этаж " + (k + 1) + ": доступно клеток " + per[k]);
            }
        }

        return bad;
    }

    static boolean panel(Blueprint b, int x, int y, int z, Direction d) {
        BlockState s = b.get(x, y, z);
        return s.getBlock() instanceof TrapDoorBlock && s.getValue(TrapDoorBlock.OPEN) && s.getValue(TrapDoorBlock.FACING) == d.getOpposite();
    }

    static boolean through(BlockState s) {
        return s.isAir() || s.is(com.mavmavcat.domkredit.ModBlocks.SOCKET) || com.mavmavcat.domkredit.house.Furniture.isSwitchBlock(s) || s.getBlock() instanceof DoorBlock || s.getBlock() instanceof CarpetBlock
            || s.getBlock() instanceof TrapDoorBlock && s.getValue(TrapDoorBlock.OPEN)
            || low(s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }

    private static boolean low(VoxelShape v) {
        return v.isEmpty() || v.max(Direction.Axis.Y) <= 0.13;
    }

    /** Есть ли опора на высоте t (в половинках блока). */
    static boolean top(Blueprint b, int x, int t, int z) {
        BlockState s = b.get(x, Math.floorDiv(t - 1, 2), z);
        if (through(s)) {
            return false;
        }

        VoxelShape v = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        double max = v.max(Direction.Axis.Y);
        return Math.floorDiv(t - 1, 2) * 2 + (int)Math.round(max * 2.0) == t && max <= 1.0;
    }

    /** Свободны ли 1,8 блока над ступнёй h (и над высотой high). */
    static boolean clear(Blueprint b, int x, int h, int z, int high) {
        for (int y = Math.floorDiv(h, 2) + (h % 2 == 0 ? 0 : 1); y * 2 < high + 3.6; y++) {
            BlockState s = b.get(x, y, z);
            if (!through(s)) {
                VoxelShape v = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                if (y + v.min(Direction.Axis.Y) < high / 2.0 + 1.8) {
                    return false;
                }
            }
        }

        return true;
    }
}

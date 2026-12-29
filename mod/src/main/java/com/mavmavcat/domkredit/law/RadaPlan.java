package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.rail.CityDraw;
import com.mavmavcat.domkredit.house.Blueprint;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Чертёж Верховной Рады: площадь с флагами, колоннада, вестибюль, зал под стеклянным куполом, столовая, архив, пресс-центр,
 * приёмная граждан, на втором этаже — кабинет президента с балконом, его комнаты и зал Совбеза, внизу — бункер.
 * u — вдоль фасада, t — вглубь (фасад на t=0), y=0 — пол первого этажа, y=7 — второго.
 */
final class RadaPlan {
    static final int W = 49;
    static final int D = 52;
    static final int H = 35;
    static final int SKIRT = 8;
    static final int LOW = -5;
    /** Пол, на котором стоят на втором этаже. */
    static final int UP = 8;
    // куда нажимать
    static final int[] TRIBUNE = {24, 1, 38};
    static final int[] CHAIR = {24, UP, 18};
    static final int[] BALCONY = {24, UP, 9};
    static final int[] PRESS = {8, 1, 42};
    static final int[] PEOPLE = {40, 1, 26};
    static final int[] PHONE = {26, UP + 1, 17};
    static final int[] SPEAKER = {24, 2, 43};
    /** Места депутатов: u, y (пол под креслом), t. */
    static final List<int[]> SEATS = new ArrayList<>();
    private static Blueprint drawing;

    private RadaPlan() {
    }

    static synchronized Blueprint get() {
        if (drawing == null) {
            SEATS.clear();
            drawing = draw();
            CityDraw.finish(drawing);
        }

        return drawing;
    }

    private static Blueprint draw() {
        Blueprint b = new Blueprint(W, H, D);
        b.fill(0, 0, 0, W - 1, 0, D - 1, Blocks.GRASS_BLOCK);
        shell(b);
        plaza(b);
        portico(b);
        lobby(b);
        hall(b);
        west(b);
        east(b);
        office(b);
        rest(b);
        council(b);
        dome(b);
        bunker(b);
        return b;
    }

    private static void gap(Blueprint b, int x1, int x2, int z1, int z2, int y, int h) {
        b.clear(x1, y, z1, x2, y + h - 1, z2);
    }

    private static BlockState table() {
        return Blueprint.slab(Blocks.DARK_OAK_SLAB, true);
    }

    private static BlockState chair(Direction back) {
        return Blueprint.stairs(Blocks.SPRUCE_STAIRS, back);
    }

    private static void lights(Blueprint b, int y, int[]... at) {
        for (int[] q : at) {
            b.set(q[0], y, q[1], Blueprint.lantern(true));
        }
    }

    private static void check(Blueprint b, int x1, int z1, int x2, int z2, int y, Block one, Block two) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                b.set(x, y, z, (x + z & 1) == 0 ? one : two);
            }
        }
    }

    /** Флаг на столбе: синее сверху, жёлтое снизу. */
    private static void flag(Blueprint b, int x, int y, int z, int h, int dir) {
        b.fill(x, y, z, x, y + h, z, Blocks.IRON_BARS);
        b.fill(Math.min(x + dir, x + dir * 3), y + h, z, Math.max(x + dir, x + dir * 3), y + h, z, Blocks.BLUE_WOOL);
        b.fill(Math.min(x + dir, x + dir * 3), y + h - 1, z, Math.max(x + dir, x + dir * 3), y + h - 1, z, Blocks.YELLOW_WOOL);
    }

    // ------------------------------------------------------------------ коробка

    private static void shell(Blueprint b) {
        b.fill(4, 0, 11, 44, 0, 49, Blocks.SMOOTH_STONE);
        b.walls(4, 1, 11, 44, 13, 49, Blocks.SMOOTH_SANDSTONE);
        b.walls(4, 1, 11, 44, 1, 49, Blocks.POLISHED_ANDESITE);
        b.walls(4, 7, 11, 44, 7, 49, Blocks.SMOOTH_QUARTZ);
        b.fill(5, 7, 12, 43, 7, 48, Blocks.DARK_OAK_PLANKS);
        b.fill(4, 14, 11, 44, 14, 49, Blocks.SMOOTH_QUARTZ);
        b.walls(4, 15, 11, 44, 15, 49, Blueprint.slab(Blocks.SMOOTH_QUARTZ_SLAB, false));
        for (int z : new int[]{11, 16, 21, 30, 39, 45, 49}) {
            b.fill(4, 1, z, 4, 13, z, Blocks.QUARTZ_PILLAR);
            b.fill(44, 1, z, 44, 13, z, Blocks.QUARTZ_PILLAR);
        }

        BlockState pane = Blocks.GLASS_PANE.defaultBlockState();
        for (int y : new int[]{2, 9}) {
            for (int z : new int[]{13, 18, 24, 27, 33, 36, 42, 47}) {
                b.fill(4, y, z, 4, y + 3, z + (z == 47 ? 0 : 1), pane);
                b.fill(44, y, z, 44, y + 3, z + (z == 47 ? 0 : 1), pane);
            }

            for (int x : new int[]{7, 15, 20, 28, 33, 40}) {
                b.fill(x, y, 11, x + 1, y + 3, 11, pane);
            }

            for (int x : new int[]{7, 14, 20, 27, 33, 40}) {
                b.fill(x, y, 49, x + 1, y + 3, 49, pane);
            }
        }

        // внутренние стены: вестибюль, зал, крылья, коридор за залом
        Block w = Blocks.SMOOTH_SANDSTONE;
        b.fill(5, 1, 21, 43, 6, 21, w);
        b.fill(5, 8, 21, 43, 13, 21, w);
        b.fill(12, 1, 21, 12, 13, 45, w);
        b.fill(36, 1, 21, 36, 13, 45, w);
        b.fill(12, 1, 45, 36, 13, 45, w);
    }

    private static void plaza(Blueprint b) {
        b.fill(3, 0, 0, 45, 0, 10, Blocks.POLISHED_ANDESITE);
        b.walls(3, 0, 0, 45, 0, 10, Blocks.STONE_BRICKS);
        b.fill(21, 0, 0, 27, 0, 10, Blocks.SMOOTH_STONE);
        for (int s = 0; s < 2; s++) {
            int x = s == 0 ? 8 : 32;
            b.walls(x, 0, 2, x + 8, 0, 5, Blocks.STONE_BRICKS);
            b.fill(x + 1, 0, 3, x + 7, 0, 4, Blocks.GRASS_BLOCK);
            for (int i = 1; i < 8; i++) {
                b.set(x + i, 1, 3, i % 2 == 0 ? Blocks.CORNFLOWER : Blocks.DANDELION);
                b.set(x + i, 1, 4, i % 2 == 0 ? Blocks.DANDELION : Blocks.CORNFLOWER);
            }

            b.fill(x + 1, 1, 6, x + 3, 1, 6, chair(Direction.NORTH));
            b.fill(x + 5, 1, 6, x + 7, 1, 6, chair(Direction.NORTH));
        }

        for (int x : new int[]{5, 19, 29, 43}) {
            b.fill(x, 1, 1, x, 3, 1, Blocks.STONE_BRICK_WALL);
            b.set(x, 4, 1, Blueprint.lantern(false));
        }

        flag(b, 6, 1, 9, 8, -1);
        flag(b, 42, 1, 9, 8, 1);
    }

    private static void portico(Blueprint b) {
        for (int x : new int[]{12, 16, 20, 28, 32, 36}) {
            b.fill(x, 1, 8, x, 6, 8, Blocks.QUARTZ_PILLAR);
            b.fill(x, 8, 8, x, 13, 8, Blocks.QUARTZ_PILLAR);
        }

        b.fill(11, 7, 8, 37, 7, 10, Blocks.SMOOTH_QUARTZ);
        for (int x = 11; x <= 37; x++) {
            if (!b.has(x, 8, 8)) {
                b.set(x, 8, 8, Blocks.GLASS_PANE);
            }
        }

        for (int z = 9; z <= 10; z++) {
            b.set(11, 8, z, Blocks.GLASS_PANE);
            b.set(37, 8, z, Blocks.GLASS_PANE);
        }

        b.fill(11, 14, 8, 37, 14, 10, Blocks.SMOOTH_QUARTZ);
        for (int k = 0; k < 5; k++) {
            b.fill(11 + k * 3, 15 + k, 8, 37 - k * 3, 15 + k, 9, k == 4 ? Blocks.SMOOTH_QUARTZ : Blocks.QUARTZ_BRICKS);
        }

        b.fill(23, 16, 8, 25, 17, 8, Blocks.BLUE_CONCRETE);
        b.fill(23, 15, 8, 25, 15, 8, Blocks.YELLOW_CONCRETE);
        b.set(24, 16, 8, Blocks.GOLD_BLOCK);
        // парадный вход и балконная дверь
        gap(b, 23, 25, 11, 11, 1, 4);
        b.fill(22, 1, 11, 22, 5, 11, Blocks.QUARTZ_PILLAR);
        b.fill(26, 1, 11, 26, 5, 11, Blocks.QUARTZ_PILLAR);
        b.fill(23, 9, 11, 25, 10, 11, Blocks.GLASS_PANE);
        b.air(24, 10, 11);
        b.set(24, 10, 11, Blocks.GLASS_PANE);
        b.door(24, UP, 11, Blocks.DARK_OAK_DOOR, Direction.NORTH, false);
        b.set(BALCONY[0], BALCONY[1], BALCONY[2], Blueprint.facing(Blocks.LECTERN, Direction.SOUTH));
        lights(b, 6, new int[]{14, 9}, new int[]{24, 9}, new int[]{34, 9});
        lights(b, 13, new int[]{18, 9}, new int[]{30, 9});
    }

    // ------------------------------------------------------------------ первый этаж

    private static void lobby(Blueprint b) {
        check(b, 5, 12, 43, 20, 0, Blocks.POLISHED_DIORITE, Blocks.POLISHED_DEEPSLATE);
        b.fill(23, 0, 11, 25, 0, 21, Blocks.RED_WOOL);
        // рамки на входе
        for (int x : new int[]{22, 26}) {
            b.fill(x, 1, 14, x, 3, 14, Blocks.IRON_BLOCK);
        }

        b.fill(22, 4, 14, 26, 4, 14, Blocks.IRON_BLOCK);
        // две парадные лестницы на второй этаж
        for (int s = 0; s < 2; s++) {
            Direction up = s == 0 ? Direction.WEST : Direction.EAST;
            for (int i = 0; i < 7; i++) {
                int x = s == 0 ? 12 - i : 36 + i;
                for (int z = 19; z <= 20; z++) {
                    if (i > 0) {
                        b.fill(x, 1, z, x, i, z, Blocks.SMOOTH_QUARTZ);
                    }

                    if (i < 6) {
                        b.air(x, 7, z);
                    }

                    b.set(x, 1 + i, z, Blueprint.stairs(Blocks.SMOOTH_QUARTZ_STAIRS, up));
                    if (i < 6) {
                        b.clear(x, 2 + i, z, x, Math.max(2 + i, 12), z);
                    }
                }

                if (i < 6) {
                    b.set(x, UP, 18, Blocks.DARK_OAK_FENCE);
                }
            }
        }

        // дежурный, гардероб, диваны, портреты
        b.fill(30, 1, 16, 33, 1, 16, table());
        b.set(30, 2, 16, Blueprint.lantern(false));
        b.fill(15, 1, 20, 20, 1, 20, chair(Direction.SOUTH));
        b.fill(28, 1, 20, 33, 1, 20, chair(Direction.SOUTH));
        for (int x : new int[]{14, 21, 27, 34}) {
            b.set(x, 1, 20, Blocks.POTTED_FERN);
        }

        for (int x : new int[]{16, 18, 30, 32}) {
            b.set(x, 3, 21, Blocks.CHISELED_BOOKSHELF);
            b.set(x, 4, 21, Blocks.GOLD_BLOCK);
        }

        gap(b, 23, 25, 21, 21, 1, 4);
        gap(b, 5, 5, 21, 21, 1, 2);
        gap(b, 43, 43, 21, 21, 1, 2);
        lights(b, 6, new int[]{9, 14}, new int[]{16, 16}, new int[]{24, 13}, new int[]{24, 18}, new int[]{32, 14}, new int[]{39, 14}, new int[]{5, 17}, new int[]{43, 17});
    }

    private static void hall(Blueprint b) {
        b.clear(13, 1, 22, 35, 14, 44);
        b.fill(13, 0, 22, 35, 0, 44, Blocks.DARK_OAK_PLANKS);
        b.fill(23, 0, 21, 25, 0, 39, Blocks.RED_WOOL);
        // дубовые панели
        for (int z = 22; z <= 44; z++) {
            b.fill(12, 1, z, 12, 3, z, Blocks.DARK_OAK_PLANKS);
            b.fill(36, 1, z, 36, 3, z, Blocks.DARK_OAK_PLANKS);
            if (z % 4 == 0) {
                b.set(12, 5, z, Blocks.SEA_LANTERN);
                b.set(36, 5, z, Blocks.SEA_LANTERN);
            } else if (z % 4 == 2) {
                b.fill(12, 4, z, 12, 13, z, Blocks.QUARTZ_PILLAR);
                b.fill(36, 4, z, 36, 13, z, Blocks.QUARTZ_PILLAR);
            }
        }

        for (int x = 15; x <= 33; x += 3) {
            b.set(x, 6, 21, Blocks.SEA_LANTERN);
            if (x < 20 || x > 28) {
                b.set(x, 5, 45, Blocks.SEA_LANTERN);
            }
        }

        // ряды кресел дугами вокруг трибуны, каждый второй — на ступень выше
        for (int x = 13; x <= 35; x++) {
            for (int z = 23; z <= 37; z++) {
                int dx = x - 24;
                int dz = 41 - z;
                double r = Math.hypot(dx, dz);
                if (Math.abs(dx) <= 1 || r < 6.5) {
                    continue;
                }

                int k = (int)((r - 6.5) / 2.0);
                int h = Math.min(3, k / 2);
                boolean desk = r - 6.5 - 2.0 * k < 1.0;
                if (h > 0) {
                    b.fill(x, 1, z, x, h, z, Blocks.DARK_OAK_PLANKS);
                }

                if (desk) {
                    b.set(x, h + 1, z, table());
                } else {
                    Direction back = Math.abs(dx) > dz * 1.2 ? dx < 0 ? Direction.WEST : Direction.EAST : Direction.NORTH;
                    b.set(x, h + 1, z, chair(back));
                    SEATS.add(new int[]{x, h + 1, z});
                }
            }
        }

        // президиум, трибуна, ложа правительства
        b.fill(18, 1, 41, 30, 1, 44, Blocks.DARK_OAK_PLANKS);
        b.fill(20, 2, 41, 28, 2, 41, table());
        b.set(21, 3, 41, Blueprint.candles(Blocks.CANDLE, 2));
        b.set(27, 3, 41, Blueprint.candles(Blocks.CANDLE, 2));
        b.set(24, 3, 41, Blocks.BELL.defaultBlockState());
        for (int x : new int[]{21, 24, 27}) {
            b.set(x, 2, 43, chair(Direction.SOUTH));
        }

        b.set(18, 1, 40, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
        b.set(30, 1, 40, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
        b.set(TRIBUNE[0], TRIBUNE[1], TRIBUNE[2], Blueprint.facing(Blocks.LECTERN, Direction.SOUTH));
        b.set(23, 1, 38, Blocks.POLISHED_DEEPSLATE);
        b.set(25, 1, 38, Blocks.POLISHED_DEEPSLATE);
        for (int z = 39; z <= 43; z++) {
            b.set(13, 1, z, chair(Direction.WEST));
            b.set(14, 1, z, table());
            b.set(35, 1, z, chair(Direction.EAST));
            b.set(34, 1, z, table());
        }

        // флаг и герб за президиумом
        b.fill(20, 7, 45, 28, 9, 45, Blocks.BLUE_CONCRETE);
        b.fill(20, 4, 45, 28, 6, 45, Blocks.YELLOW_CONCRETE);
        b.fill(24, 5, 45, 24, 8, 45, Blocks.GOLD_BLOCK);
        b.fill(22, 6, 45, 22, 8, 45, Blocks.GOLD_BLOCK);
        b.fill(26, 6, 45, 26, 8, 45, Blocks.GOLD_BLOCK);
        b.fill(23, 5, 45, 25, 5, 45, Blocks.GOLD_BLOCK);
        // чёрное табло слева и справа от герба
        b.fill(14, 8, 45, 18, 11, 45, Blocks.BLACK_CONCRETE);
        b.fill(30, 8, 45, 34, 11, 45, Blocks.BLACK_CONCRETE);
        // служебный выход за президиумом
        gap(b, 15, 15, 45, 45, 1, 2);
    }

    /** Западное крыло: столовая, архив, пресс-центр. */
    private static void west(Blueprint b) {
        Block w = Blocks.SMOOTH_SANDSTONE;
        for (int z : new int[]{30, 39, 45}) {
            b.fill(5, 1, z, 11, 6, z, w);
            gap(b, 5, 5, z, z, 1, 2);
        }

        check(b, 5, 22, 11, 29, 0, Blocks.WHITE_CONCRETE, Blocks.LIGHT_BLUE_TERRACOTTA);
        b.fill(11, 1, 23, 11, 1, 28, table());
        b.fill(11, 2, 23, 11, 2, 24, Blocks.POTTED_RED_TULIP);
        b.set(11, 2, 26, Blocks.CAKE);
        for (int z : new int[]{24, 27}) {
            b.set(8, 1, z, table());
            b.set(7, 1, z, chair(Direction.WEST));
            b.set(9, 1, z, chair(Direction.EAST));
        }

        // архив
        b.fill(5, 0, 31, 11, 0, 38, Blocks.SPRUCE_PLANKS);
        for (int z = 32; z <= 38; z += 2) {
            b.fill(8, 1, z, 11, 3, z, z % 4 == 0 ? Blocks.CHISELED_BOOKSHELF : Blocks.BOOKSHELF);
        }

        b.set(6, 1, 37, Blocks.CARTOGRAPHY_TABLE);
        // пресс-центр
        b.fill(5, 0, 40, 11, 0, 44, Blocks.LIGHT_GRAY_CONCRETE);
        b.fill(7, 0, 42, 9, 0, 43, Blocks.BLUE_WOOL);
        b.set(PRESS[0], PRESS[1], PRESS[2], Blueprint.facing(Blocks.LECTERN, Direction.SOUTH));
        b.fill(7, 1, 40, 11, 1, 40, chair(Direction.NORTH));
        b.fill(7, 2, 45, 8, 4, 45, Blocks.BLUE_CONCRETE);
        b.fill(9, 2, 45, 10, 4, 45, Blocks.YELLOW_CONCRETE);
        lights(b, 6, new int[]{8, 25}, new int[]{7, 34}, new int[]{18, 47}, new int[]{26, 46}, new int[]{40, 47});
    }

    /** Восточное крыло: приёмная граждан, комитеты, медпункт. */
    private static void east(Blueprint b) {
        Block w = Blocks.SMOOTH_SANDSTONE;
        for (int z : new int[]{30, 39, 45}) {
            b.fill(37, 1, z, 43, 6, z, w);
            gap(b, 43, 43, z, z, 1, 2);
        }

        b.fill(37, 0, 22, 43, 0, 29, Blocks.OAK_PLANKS);
        b.fill(38, 1, 26, 41, 1, 26, table());
        b.set(39, 2, 26, Blueprint.candles(Blocks.CANDLE, 1));
        b.set(40, 1, 27, chair(Direction.SOUTH));
        b.fill(38, 1, 23, 41, 1, 23, chair(Direction.NORTH));
        b.set(37, 1, 28, Blocks.POTTED_FERN);
        // комитеты: четыре стола
        b.fill(37, 0, 31, 43, 0, 38, Blocks.SPRUCE_PLANKS);
        for (int z : new int[]{32, 36}) {
            b.fill(38, 1, z, 40, 1, z, table());
            b.set(39, 1, z + 1, chair(Direction.SOUTH));
            b.set(38, 2, z, Blueprint.lantern(false));
        }

        b.fill(37, 1, 34, 37, 2, 34, Blocks.BOOKSHELF);
        // медпункт
        b.fill(37, 0, 40, 43, 0, 44, Blocks.WHITE_CONCRETE);
        b.bed(38, 1, 42, Blocks.WHITE_BED, Direction.NORTH);
        b.bed(40, 1, 42, Blocks.WHITE_BED, Direction.NORTH);
        b.set(37, 1, 44, Blueprint.waterCauldron());
        b.set(39, 1, 44, Blocks.BREWING_STAND);
        lights(b, 6, new int[]{40, 25}, new int[]{40, 34}, new int[]{40, 42});
    }

    // ------------------------------------------------------------------ второй этаж

    /** Кабинет президента: стол спиной к залу, лицом к балкону; слева приёмная, справа — зал подарков. */
    private static void office(Blueprint b) {
        check(b, 14, 12, 34, 20, 7, Blocks.STRIPPED_OAK_WOOD, Blocks.STRIPPED_SPRUCE_WOOD);
        for (int x : new int[]{13, 35}) {
            b.fill(x, UP, 12, x, 13, 20, Blocks.DARK_OAK_PLANKS);
        }

        b.door(13, UP, 15, Blocks.DARK_OAK_DOOR, Direction.EAST, false);
        b.door(35, UP, 15, Blocks.DARK_OAK_DOOR, Direction.WEST, false);
        b.fill(14, UP, 21, 34, 9, 21, Blocks.DARK_OAK_PLANKS);
        b.fill(21, 10, 21, 27, 12, 21, Blocks.GLASS);
        b.fill(18, UP, 14, 30, UP, 19, Blocks.BLUE_CARPET);
        b.walls(18, UP, 14, 30, UP, 19, Blocks.YELLOW_CARPET);
        // стол с тумбами, кресло, лампа, красный телефон, бумаги
        b.fill(21, UP, 17, 27, UP, 17, table());
        b.set(21, UP, 17, Blocks.DARK_OAK_PLANKS);
        b.set(27, UP, 17, Blocks.DARK_OAK_PLANKS);
        b.set(21, UP, 18, table());
        b.set(27, UP, 18, table());
        b.set(CHAIR[0], CHAIR[1], CHAIR[2], Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
        b.set(22, UP + 1, 17, Blueprint.lantern(false));
        b.set(PHONE[0], PHONE[1], PHONE[2], Blueprint.candles(Blocks.RED_CANDLE, 1));
        b.set(21, UP + 1, 18, Blocks.POTTED_CACTUS);
        // флаги за креслом
        for (int s = 0; s < 2; s++) {
            int x = s == 0 ? 19 : 29;
            b.set(x, UP, 20, Blocks.DARK_OAK_PLANKS);
            b.set(x, UP + 1, 20, s == 0 ? Blocks.YELLOW_WOOL : Blocks.YELLOW_WOOL);
            b.fill(x, UP + 2, 20, x, UP + 3, 20, Blocks.BLUE_WOOL);
        }

        // библиотека во всю стену и сейф за ней
        for (int x : new int[]{14, 15, 16, 32, 33, 34}) {
            b.fill(x, UP, 20, x, 11, 20, x % 3 == 0 ? Blocks.CHISELED_BOOKSHELF : Blocks.BOOKSHELF);
        }

        b.set(34, UP, 12, Blocks.ENDER_CHEST);
        b.set(34, UP + 1, 12, Blocks.POTTED_FERN);
        // диваны у низкого столика и стол для совещаний
        b.fill(15, UP, 13, 15, UP, 16, Blueprint.stairs(Blocks.CRIMSON_STAIRS, Direction.WEST));
        b.fill(16, UP, 14, 16, UP, 15, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
        b.fill(31, UP, 14, 31, UP, 17, table());
        for (int z = 14; z <= 17; z++) {
            b.set(32, UP, z, chair(Direction.EAST));
            if (z % 2 == 0) {
                b.set(30, UP, z, chair(Direction.WEST));
            }
        }

        b.set(31, UP + 1, 15, Blueprint.candles(Blocks.CANDLE, 3));
        lights(b, 13, new int[]{17, 15}, new int[]{24, 14}, new int[]{24, 18}, new int[]{31, 15});
        // приёмная: секретарь, ожидающие
        b.fill(9, UP, 13, 9, UP, 15, table());
        b.set(9, UP + 1, 13, Blueprint.lantern(false));
        b.set(10, UP, 14, chair(Direction.EAST));
        b.fill(6, UP, 12, 7, UP, 12, chair(Direction.NORTH));
        b.set(12, UP, 12, Blocks.POTTED_FERN);
        lights(b, 13, new int[]{8, 15}, new int[]{40, 15});
        // подарки от соседей
        for (int x = 38; x <= 42; x += 2) {
            b.set(x, UP, 12, Blocks.QUARTZ_PILLAR);
        }

        b.set(38, UP + 1, 12, Blocks.CAKE);
        b.set(40, UP + 1, 12, Blocks.DECORATED_POT);
        b.set(42, UP + 1, 12, Blocks.CARVED_PUMPKIN);
        gap(b, 5, 5, 21, 21, UP, 2);
        gap(b, 43, 43, 21, 21, UP, 2);
    }

    /** Комнаты президента: спальня, ванная, зимний сад. */
    private static void rest(Blueprint b) {
        Block w = Blocks.SMOOTH_SANDSTONE;
        for (int z : new int[]{31, 39}) {
            b.fill(5, UP, z, 11, 13, z, w);
            gap(b, 5, 5, z, z, UP, 2);
        }

        b.fill(6, UP, 23, 11, UP, 29, Blocks.LIGHT_BLUE_CARPET);
        b.bed(10, UP, 25, Blocks.BLUE_BED, Direction.EAST);
        b.bed(10, UP, 26, Blocks.BLUE_BED, Direction.EAST);
        b.set(11, UP, 24, Blocks.BOOKSHELF);
        b.set(11, UP + 1, 24, Blueprint.lantern(false));
        b.fill(9, UP, 30, 11, UP + 2, 30, Blocks.STRIPPED_DARK_OAK_WOOD);
        b.set(7, UP, 29, Blocks.JUKEBOX);
        b.fill(5, 7, 32, 11, 7, 38, Blocks.QUARTZ_BRICKS);
        b.fill(10, UP, 33, 11, UP, 33, Blueprint.waterCauldron());
        b.fill(9, UP, 37, 11, UP, 37, Blueprint.slab(Blocks.SMOOTH_QUARTZ_SLAB, true));
        b.set(10, UP + 1, 37, Blocks.POTTED_WHITE_TULIP);
        b.fill(6, 7, 41, 11, 7, 47, Blocks.GRASS_BLOCK);
        // земля зимнего сада не должна быть потолком пресс-центра
        b.fill(5, 6, 40, 11, 6, 44, Blocks.SMOOTH_QUARTZ);
        b.fill(5, 6, 46, 11, 6, 48, Blocks.SMOOTH_QUARTZ);
        lights(b, 5, new int[]{8, 41}, new int[]{8, 47});
        for (int[] q : new int[][]{{7, 42}, {10, 44}, {7, 47}}) {
            b.fill(q[0], UP, q[1], q[0], UP + 2, q[1], Blocks.OAK_LOG);
            b.crown(q[0], UP + 3, q[1], 1, Blocks.FLOWERING_AZALEA_LEAVES, false);
        }

        b.set(9, UP, 42, Blocks.AZALEA);
        b.set(8, UP, 45, Blocks.POPPY);
        b.set(11, UP, 47, Blocks.CORNFLOWER);
        lights(b, 13, new int[]{8, 26}, new int[]{8, 35}, new int[]{20, 47}, new int[]{30, 47});
    }

    /** Зал Совбеза с картой на стене и ложа прессы над залом. */
    private static void council(Blueprint b) {
        b.fill(37, UP, 37, 43, 13, 37, Blocks.DARK_OAK_PLANKS);
        gap(b, 43, 43, 37, 37, UP, 2);
        b.fill(39, UP, 24, 40, UP, 33, table());
        for (int z = 25; z <= 32; z += 2) {
            b.set(38, UP, z, chair(Direction.WEST));
            b.set(41, UP, z, chair(Direction.EAST));
        }

        b.set(39, UP + 1, 25, Blueprint.lantern(false));
        b.set(40, UP + 1, 31, Blueprint.lantern(false));
        // карта двух стран
        b.fill(37, UP + 1, 37, 39, UP + 4, 37, Blocks.LIME_TERRACOTTA);
        b.fill(40, UP + 1, 37, 41, UP + 4, 37, Blocks.LIGHT_BLUE_TERRACOTTA);
        b.set(38, UP + 2, 37, Blocks.GOLD_BLOCK);
        b.set(41, UP + 3, 37, Blocks.REDSTONE_BLOCK);
        b.fill(39, UP + 2, 37, 40, UP + 2, 37, Blocks.GRAY_CONCRETE);
        // ложа прессы: проём в зал, перила
        b.clear(36, UP + 1, 39, 36, UP + 3, 43);
        b.fill(38, UP, 39, 38, UP, 43, chair(Direction.EAST));
        lights(b, 13, new int[]{40, 27}, new int[]{40, 34}, new int[]{40, 42});
    }

    // ------------------------------------------------------------------ купол и бункер

    private static void dome(Blueprint b) {
        // круглый проём и барабан
        for (int x = 12; x <= 36; x++) {
            for (int z = 21; z <= 45; z++) {
                double r = Math.hypot(x - 24, z - 33);
                if (r <= 10.6) {
                    b.air(x, 14, z);
                } else if (r <= 11.8) {
                    b.fill(x, 14, z, x, 16, z, Blocks.SMOOTH_QUARTZ);
                    if ((x + z) % 4 == 0) {
                        b.set(x, 15, z, Blocks.SEA_LANTERN);
                    }
                } else {
                    // углы зала под крышей
                    b.set(x, 14, z, Blocks.SMOOTH_QUARTZ);
                }
            }
        }

        for (int x = 12; x <= 36; x++) {
            for (int z = 21; z <= 45; z++) {
                for (int y = 0; y <= 10; y++) {
                    if (in(x - 24, y, z - 33) && !(in(x - 23, y, z - 33) && in(x - 25, y, z - 33) && in(x - 24, y, z - 32) && in(x - 24, y, z - 34) && in(x - 24, y + 1, z - 33))) {
                        int dx = Math.abs(x - 24);
                        int dz = Math.abs(z - 33);
                        b.set(x, 17 + y, z, dx == 0 || dz == 0 || dx == dz ? Blocks.SMOOTH_QUARTZ : Blocks.LIGHT_BLUE_STAINED_GLASS);
                    }
                }
            }
        }

        // люстра
        b.fill(24, 20, 33, 24, 26, 33, Blocks.IRON_BARS);
        for (int[] q : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
            b.set(24 + q[0], 19, 33 + q[1], Math.abs(q[0]) + Math.abs(q[1]) == 1 ? Blocks.GOLD_BLOCK : Blocks.SEA_LANTERN);
        }

        // флаг страны над куполом
        b.fill(24, 27, 33, 24, 33, 33, Blocks.IRON_BARS);
        b.fill(25, 33, 33, 28, 33, 33, Blocks.BLUE_WOOL);
        b.fill(25, 32, 33, 28, 32, 33, Blocks.YELLOW_WOOL);
    }

    private static boolean in(int x, int y, int z) {
        return (x * x + z * z) / (11.6 * 11.6) + y * y / (9.7 * 9.7) <= 1.0;
    }

    /** Убежище под залом: спуск из коридора за президиумом. */
    private static void bunker(Blueprint b) {
        b.fill(12, -6, 35, 35, -1, 49, Blocks.STONE_BRICKS);
        b.fill(13, -6, 36, 34, -6, 48, Blocks.SMOOTH_STONE);
        b.hollow(13, LOW, 36, 34, -2, 48);
        for (int i = 0; i < 6; i++) {
            int x = 34 - i;
            for (int z = 47; z <= 48; z++) {
                b.fill(x, LOW, z, x, -i, z, Blocks.STONE_BRICKS);
                b.set(x, -i, z, Blueprint.stairs(Blocks.STONE_BRICK_STAIRS, Direction.EAST));
                b.hollow(x, 1 - i, z, x, i < 4 ? 0 : i == 4 ? -1 : -2, z);
            }
        }

        for (int z = 47; z <= 48; z++) {
            b.air(34, 1, z);
            b.set(30, 0, z, Blocks.SMOOTH_STONE);
            b.set(29, 0, z, Blocks.SMOOTH_STONE);
            b.set(29, -1, z, Blocks.STONE_BRICKS);
            b.set(30, 1, z, Blocks.DARK_OAK_FENCE);
        }

        // командный стол, карта, связь, койки, припасы
        b.fill(21, LOW, 40, 27, LOW, 42, table());
        for (int x = 21; x <= 27; x += 2) {
            b.set(x, LOW, 39, chair(Direction.NORTH));
            b.set(x, LOW, 43, chair(Direction.SOUTH));
        }

        b.set(24, LOW + 1, 41, Blueprint.lantern(false));
        b.fill(20, LOW + 1, 35, 23, LOW + 2, 35, Blocks.LIME_TERRACOTTA);
        b.fill(24, LOW + 1, 35, 27, LOW + 2, 35, Blocks.LIGHT_BLUE_TERRACOTTA);
        for (int z = 37; z <= 45; z += 2) {
            b.bed(14, LOW, z, Blocks.GRAY_BED, Direction.WEST);
        }

        b.fill(32, LOW, 36, 34, LOW + 1, 36, Blocks.BARREL);
        b.set(31, LOW, 36, Blueprint.waterCauldron());
        b.fill(34, LOW, 38, 34, LOW, 44, chair(Direction.EAST));
        for (int[] q : new int[][]{{17, 38}, {24, 38}, {31, 38}, {17, 45}, {24, 46}, {31, 44}}) {
            b.set(q[0], -2, q[1], Blueprint.lantern(true));
        }
    }
}

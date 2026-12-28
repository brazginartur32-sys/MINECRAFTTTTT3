package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.rail.CityDraw;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Суд и колония далеко за городом, на одной площадке. x — вдоль дороги (въезд с востока), z — вглубь.
 * Дорога z 2–8; суд x 5–29, z 12–41; колония за стеной x 38–97, z 12–62.
 */
public final class CampusPlan {
    public static final int W = 100;
    public static final int D = 66;
    public static final int H = 15;
    /** Номер чертежа: у колонии из прошлой версии он меньше, и её перестраивают на месте. */
    static final int LOOK = 3;
    static final int SKIRT = 10;
    // куда нажимать и где стоять (u, y, t)
    static final int[] BED = {43, 1, 36};
    static final int[] DIG = {41, 1, 37};
    static final int[] CLOTH = {95, 1, 21};
    static final int[] BOX = {95, 1, 26};
    static final int[] PHONE = {60, 1, 20};
    static final int[] BOOK = {51, 1, 55};
    /** Прачечная: полка с бельём и форма на верёвке. */
    static final int[] SHELF = {90, 1, 55};
    static final int[] PEG = {84, 1, 54};
    /** Второй пюпитр в библиотеке: кодекс. */
    static final int[] LAW = {53, 1, 55};
    static final int[] LINE = {70, 1, 26};
    static final int[][] SHIZO = {{91, 1, 36}, {91, 1, 42}};
    /** Подвал под бараком: на какой высоте стоят, черта, своя койка. */
    static final int LOW = -5;
    static final int LOW_LINE = 40;
    static final int[] LOW_BED = {44, LOW, 37};
    static final int[] LOW_STAIR = {55, 1, 44};
    private static Blueprint drawing;

    private CampusPlan() {
    }

    public static synchronized Blueprint get() {
        if (drawing == null) {
            drawing = draw();
            CityDraw.finish(drawing);
        }

        return drawing;
    }

    private static Blueprint draw() {
        Blueprint b = new Blueprint(W, H, D);
        b.fill(0, 0, 0, W - 1, 0, D - 1, Blocks.GRASS_BLOCK);
        road(b);
        court(b);
        colony(b);
        return b;
    }

    /** Проём в рост человека. */
    private static void gap(Blueprint b, int x1, int x2, int z, int y, int h) {
        for (int x = x1; x <= x2; x++) {
            for (int q = y; q < y + h; q++) {
                b.air(x, q, z);
            }
        }
    }

    private static void lamp(Blueprint b, int x, int z) {
        b.fill(x, 1, z, x, 3, z, Blocks.STONE_BRICK_WALL);
        b.set(x, 4, z, Blueprint.lantern(false));
    }

    private static void road(Blueprint b) {
        b.fill(0, 0, 2, W - 1, 0, 8, Blocks.GRAY_CONCRETE);
        b.fill(0, 0, 1, W - 1, 0, 1, Blocks.STONE_BRICKS);
        b.fill(0, 0, 9, W - 1, 0, 9, Blocks.STONE_BRICKS);
        for (int x = 2; x < W - 2; x++) {
            if (x % 6 < 3) {
                b.set(x, 0, 5, Blocks.WHITE_CONCRETE);
            }
        }

        b.fill(3, 0, 10, 97, 0, 11, Blocks.POLISHED_ANDESITE);
        // тупик: дальше дороги нет
        for (int z = 2; z <= 8; z++) {
            b.set(1, 1, z, z % 2 == 0 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
        }

        for (int x = 6; x < 98; x += 13) {
            lamp(b, x, 0);
        }
    }

    // ------------------------------------------------------------------ суд

    private static void court(Blueprint b) {
        b.fill(5, 0, 12, 29, 0, 41, Blocks.SMOOTH_STONE);
        b.walls(5, 1, 12, 29, 8, 41, Blocks.SMOOTH_SANDSTONE);
        b.walls(5, 1, 12, 29, 1, 41, Blocks.POLISHED_ANDESITE);
        b.walls(5, 8, 12, 29, 8, 41, Blocks.SMOOTH_QUARTZ);
        b.fill(5, 9, 12, 29, 9, 41, Blocks.SMOOTH_STONE);
        b.walls(5, 10, 12, 29, 10, 41, Blueprint.slab(Blocks.SMOOTH_QUARTZ_SLAB, false));
        // портик с колоннами и фронтоном
        for (int x : new int[]{8, 11, 14, 20, 23, 26}) {
            b.fill(x, 1, 10, x, 7, 10, Blocks.QUARTZ_PILLAR);
        }

        b.fill(7, 8, 10, 27, 8, 11, Blocks.SMOOTH_QUARTZ);
        for (int k = 0; k < 4; k++) {
            b.fill(8 + k * 3, 9 + k, 10, 26 - k * 3, 9 + k, 11, k == 3 ? Blocks.SMOOTH_QUARTZ : Blocks.QUARTZ_BRICKS);
        }

        gap(b, 16, 18, 12, 1, 3);
        BlockState pane = Blocks.GLASS_PANE.defaultBlockState();
        for (int x : new int[]{8, 12, 21, 25}) {
            b.fill(x, 3, 12, x + 1, 6, 12, pane);
        }

        for (int z : new int[]{15, 22, 26, 30, 34}) {
            b.fill(5, 3, z, 5, 6, z + 1, pane);
            b.fill(29, 3, z, 29, 6, z + 1, pane);
        }

        // вестибюль: шахматный пол, рамка металлоискателя, скамьи
        for (int x = 6; x <= 28; x++) {
            for (int z = 13; z <= 18; z++) {
                b.set(x, 0, z, (x + z & 1) == 0 ? Blocks.POLISHED_DIORITE : Blocks.POLISHED_DEEPSLATE);
            }
        }

        for (int x : new int[]{15, 19}) {
            b.fill(x, 1, 15, x, 3, 15, Blocks.IRON_BLOCK);
        }

        b.fill(15, 4, 15, 19, 4, 15, Blocks.IRON_BLOCK);
        for (int x = 7; x <= 12; x++) {
            b.set(x, 1, 18, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
            b.set(x + 15, 1, 18, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
        }

        b.set(6, 1, 13, Blocks.POTTED_FERN);
        b.set(28, 1, 13, Blocks.POTTED_FERN);
        b.fill(6, 1, 19, 28, 8, 19, Blocks.SMOOTH_SANDSTONE);
        gap(b, 16, 18, 19, 1, 3);
        // зал
        b.fill(6, 0, 20, 28, 0, 40, Blocks.DARK_OAK_PLANKS);
        b.fill(16, 0, 20, 18, 0, 32, Blocks.RED_WOOL);
        b.fill(6, 1, 20, 6, 2, 36, Blocks.DARK_OAK_PLANKS);
        b.fill(28, 1, 20, 28, 2, 36, Blocks.DARK_OAK_PLANKS);
        for (int z : new int[]{21, 23}) {
            for (int x = 7; x <= 14; x++) {
                b.set(x, 1, z, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
                b.set(x + 13, 1, z, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
            }
        }

        // помост судьи, стол, герб
        b.fill(12, 1, 33, 22, 1, 36, Blocks.DARK_OAK_PLANKS);
        b.fill(14, 2, 33, 20, 2, 33, Blocks.DARK_OAK_PLANKS);
        b.set(14, 2, 34, Blocks.DARK_OAK_PLANKS);
        b.set(20, 2, 34, Blocks.DARK_OAK_PLANKS);
        b.set(15, 3, 33, Blueprint.lantern(false));
        b.set(19, 3, 33, Blocks.POTTED_CACTUS);
        b.set(22, 1, 32, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
        b.fill(6, 1, 37, 28, 8, 37, Blocks.SMOOTH_SANDSTONE);
        b.fill(14, 5, 37, 20, 7, 37, Blocks.BLUE_CONCRETE);
        b.fill(16, 6, 37, 18, 6, 37, Blocks.YELLOW_CONCRETE);
        b.set(17, 7, 37, Blocks.GOLD_BLOCK);
        b.set(17, 6, 37, Blocks.GOLD_BLOCK);
        b.set(17, 5, 37, Blocks.YELLOW_CONCRETE);
        // стол секретаря, стол обвинения, стол защиты
        b.fill(11, 1, 30, 13, 1, 30, Blueprint.slab(Blocks.DARK_OAK_SLAB, true));
        b.set(11, 2, 30, Blueprint.candles(Blocks.CANDLE, 2));
        b.fill(10, 1, 26, 10, 1, 28, Blueprint.slab(Blocks.DARK_OAK_SLAB, true));
        b.fill(25, 1, 28, 25, 1, 30, Blueprint.slab(Blocks.DARK_OAK_SLAB, true));
        // скамья подсудимых за решёткой
        b.walls(19, 1, 27, 23, 3, 31, Blocks.IRON_BARS);
        gap(b, 20, 20, 27, 1, 3);
        b.set(21, 1, 29, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        b.set(22, 1, 29, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        // комнаты за залом: архив, судья, адвокаты
        b.fill(11, 1, 38, 11, 8, 40, Blocks.SMOOTH_SANDSTONE);
        b.fill(23, 1, 38, 23, 8, 40, Blocks.SMOOTH_SANDSTONE);
        b.fill(12, 1, 38, 22, 1, 40, Blocks.DARK_OAK_PLANKS);
        gap(b, 17, 17, 37, 2, 2);
        gap(b, 8, 8, 37, 1, 2);
        gap(b, 26, 26, 37, 1, 2);
        b.fill(12, 2, 40, 15, 4, 40, Blocks.BOOKSHELF);
        b.fill(19, 2, 40, 21, 2, 40, Blueprint.slab(Blocks.DARK_OAK_SLAB, true));
        b.set(20, 3, 40, Blueprint.lantern(false));
        b.fill(6, 1, 40, 10, 3, 40, Blocks.CHISELED_BOOKSHELF);
        b.set(6, 1, 38, Blocks.BARREL);
        b.set(24, 1, 40, Blocks.CARTOGRAPHY_TABLE);
        b.set(28, 1, 40, Blocks.BOOKSHELF);
        // свет в потолке
        for (int[] q : new int[][]{{9, 16}, {17, 16}, {25, 16}, {10, 23}, {17, 23}, {24, 23}, {10, 29}, {17, 29}, {24, 29}, {13, 35}, {21, 35}, {8, 39}, {17, 39}, {26, 39}}) {
            b.set(q[0], 9, q[1], Blocks.SEA_LANTERN);
        }

        for (int[] q : new int[][]{{7, 14}, {27, 14}, {15, 18}, {19, 18}, {7, 25}, {27, 25}, {7, 33}, {27, 33}, {8, 38}, {26, 38}}) {
            b.set(q[0], 8, q[1], Blueprint.lantern(true));
        }

        // флагшток
        b.fill(3, 1, 11, 3, 8, 11, Blocks.IRON_BARS);
        b.fill(2, 8, 11, 2, 8, 11, Blocks.BLUE_WOOL);
        b.fill(1, 8, 11, 1, 8, 11, Blocks.BLUE_WOOL);
        b.fill(1, 7, 11, 2, 7, 11, Blocks.YELLOW_WOOL);
    }

    // ------------------------------------------------------------------ колония

    /** Коробка: цоколь, стена, пояс под крышей, углы другим камнем; потолок на y=5. */
    private static void house(Blueprint b, int x1, int z1, int x2, int z2, Block base, Block wall, Block belt, Block corner, Block floor) {
        b.fill(x1, 0, z1, x2, 0, z2, floor);
        b.walls(x1, 1, z1, x2, 1, z2, base);
        b.walls(x1, 2, z1, x2, 3, z2, wall);
        b.walls(x1, 4, z1, x2, 4, z2, belt);
        for (int x : new int[]{x1, x2}) {
            for (int z : new int[]{z1, z2}) {
                b.fill(x, 1, z, x, 4, z, corner);
            }
        }

        b.fill(x1, 5, z1, x2, 5, z2, Blocks.SMOOTH_STONE);
    }

    /** Пологая двускатная крыша со свесом в блок над коробкой с потолком на y0: полблока вверх на каждый блок, конёк вдоль x. */
    private static void roof(Blueprint b, int x1, int z1, int x2, int z2, int y0, Block slab, Block full, Block gable) {
        int rows = z2 - z1 + 3;
        for (int k = 0; k < rows; k++) {
            int i = Math.min(k, rows - 1 - k);
            int z = z1 - 1 + k;
            int y = y0 + i / 2;
            for (int x = x1 - 1; x <= x2 + 1; x++) {
                if (i == 1 && x >= x1 && x <= x2) {
                    b.set(x, y, z, full);
                } else {
                    b.set(x, y, z, Blueprint.slab(slab, i % 2 == 1));
                }
            }

            if (i >= 2) {
                for (int y1 = y0 + 1; y1 < y; y1++) {
                    b.set(x1, y1, z, gable);
                    b.set(x2, y1, z, gable);
                }
            }
        }
    }

    /** Плоская крыша с бортиком. */
    private static void flat(Blueprint b, int x1, int z1, int x2, int z2, int y, Block rim) {
        b.walls(x1, y, z1, x2, y, z2, Blueprint.slab(rim, false));
    }

    private static void barsZ(Blueprint b, int z, int... xs) {
        for (int x : xs) {
            b.fill(x, 2, z, x + 1, 3, z, Blocks.IRON_BARS);
        }
    }

    private static void lights(Blueprint b, int[]... at) {
        for (int[] q : at) {
            b.set(q[0], 4, q[1], Blueprint.lantern(true));
        }
    }

    private static int noise(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return (h ^ h >>> 16) & 127;
    }

    private static void colony(Blueprint b) {
        // утоптанная земля, а вдоль стены — ровная контрольная полоса: видно, где уже нельзя
        for (int x = 38; x <= 97; x++) {
            for (int z = 12; z <= 62; z++) {
                int n = noise(x, z);
                boolean strip = x <= 40 || x >= 95 || z <= 14 || z >= 60;
                b.set(x, 0, z, strip ? Blocks.PACKED_MUD : n < 14 ? Blocks.GRAVEL : n < 24 ? Blocks.ROOTED_DIRT : Blocks.COARSE_DIRT);
            }
        }

        // дорожки
        b.fill(60, 0, 14, 61, 0, 61, Blocks.SMOOTH_STONE);
        b.fill(43, 0, 23, 61, 0, 24, Blocks.SMOOTH_STONE);
        b.fill(43, 0, 32, 95, 0, 33, Blocks.SMOOTH_STONE);
        b.fill(43, 0, 47, 91, 0, 48, Blocks.SMOOTH_STONE);
        b.fill(80, 0, 20, 81, 0, 48, Blocks.SMOOTH_STONE);
        b.fill(82, 0, 38, 83, 0, 40, Blocks.SMOOTH_STONE);
        // стена: цоколь, столбы, решётка и колючая проволока поверху
        b.walls(38, 1, 12, 97, 5, 62, Blocks.LIGHT_GRAY_CONCRETE);
        b.walls(38, 1, 12, 97, 1, 62, Blocks.STONE_BRICKS);
        b.walls(38, 5, 12, 97, 5, 62, Blocks.POLISHED_ANDESITE);
        for (int x = 38; x <= 97; x += 1) {
            for (int z : new int[]{12, 62}) {
                if ((x - 38) % 6 == 0 || x == 97) {
                    b.fill(x, 2, z, x, 4, z, Blocks.POLISHED_ANDESITE);
                }
            }
        }

        for (int z = 12; z <= 62; z += 5) {
            b.fill(38, 2, z, 38, 4, z, Blocks.POLISHED_ANDESITE);
            b.fill(97, 2, z, 97, 4, z, Blocks.POLISHED_ANDESITE);
        }

        b.walls(38, 6, 12, 97, 6, 62, Blocks.IRON_BARS);
        b.walls(38, 7, 12, 97, 7, 62, Blocks.COBWEB);
        // за библиотекой проволоку когда-то сорвали, да так и не натянули: тут и лезут
        for (int z = 47; z <= 57; z++) {
            b.air(38, 7, z);
        }

        for (int[] t : new int[][]{{39, 13}, {93, 13}, {39, 58}, {93, 58}}) {
            tower(b, t[0], t[1]);
        }

        gate(b);
        office(b);
        square(b);
        barrack(b);
        basement(b);
        canteen(b);
        factory(b);
        punishment(b);
        visits(b);
        sport(b);
        library(b);
        laundry(b);
        for (int[] q : new int[][]{{62, 33}, {79, 33}, {62, 19}, {59, 48}, {82, 46}, {44, 32}, {82, 32}, {43, 48}, {94, 47}, {82, 60}}) {
            lamp(b, q[0], q[1]);
        }

        // чахлая клумба — гордость седьмого отряда: бордюр, цветы, одно упрямое дерево и лавки
        b.fill(45, 0, 26, 57, 0, 29, Blocks.GRASS_BLOCK);
        for (int x = 46; x <= 56; x += 2) {
            b.set(x, 1, 27, x % 4 == 0 ? Blocks.OXEYE_DAISY : Blocks.RED_TULIP);
            b.set(x + (x < 56 ? 1 : 0), 1, 28, x % 4 == 0 ? Blocks.CORNFLOWER : Blocks.SHORT_GRASS);
        }

        b.set(45, 1, 29, Blocks.OAK_FENCE);
        b.set(57, 1, 29, Blocks.OAK_FENCE);
        b.crown(51, 5, 28, 2, Blocks.OAK_LEAVES, true);
        b.crown(51, 6, 28, 1, Blocks.OAK_LEAVES, false);
        b.fill(51, 1, 28, 51, 5, 28, Blocks.OAK_LOG);
        for (int x : new int[]{46, 47, 55, 56}) {
            b.set(x, 1, 25, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        }

        // доска почёта у плаца
        for (int z : new int[]{24, 28}) {
            b.fill(79, 1, z, 79, 3, z, Blocks.SPRUCE_FENCE);
        }

        b.fill(79, 2, 25, 79, 3, 27, Blocks.SPRUCE_PLANKS);
        b.fill(79, 4, 24, 79, 4, 28, Blueprint.slab(Blocks.SPRUCE_SLAB, false));
        // трава пробивается где может
        for (int x = 41; x <= 94; x++) {
            for (int z = 15; z <= 59; z++) {
                BlockState soil = b.get(x, 0, z);
                if ((soil.is(Blocks.COARSE_DIRT) || soil.is(Blocks.ROOTED_DIRT)) && !b.has(x, 1, z) && noise(z + 7, x) < 7) {
                    b.set(x, 1, z, noise(x, z + 31) < 20 ? Blocks.DEAD_BUSH : Blocks.SHORT_GRASS);
                }
            }
        }
    }

    private static void tower(Blueprint b, int x, int z) {
        for (int[] c : new int[][]{{x, z}, {x + 3, z}, {x, z + 3}, {x + 3, z + 3}}) {
            b.fill(c[0], 1, c[1], c[0], 10, c[1], Blocks.SPRUCE_LOG);
        }

        // раскосы и лестница, у которой не хватает нижних ступенек — чтобы не лазили кто попало
        for (int y : new int[]{4}) {
            b.fill(x + 1, y, z, x + 2, y, z, Blocks.SPRUCE_FENCE);
            b.fill(x + 1, y, z + 3, x + 2, y, z + 3, Blocks.SPRUCE_FENCE);
            b.fill(x, y, z + 1, x, y, z + 2, Blocks.SPRUCE_FENCE);
            b.fill(x + 3, y, z + 1, x + 3, y, z + 2, Blocks.SPRUCE_FENCE);
        }

        for (int y = 5; y <= 6; y++) {
            b.set(x + 1, y, z + 1, Blocks.AIR);
        }

        b.fill(x, 7, z, x + 3, 7, z + 3, Blocks.SPRUCE_PLANKS);
        for (int i = 1; i <= 2; i++) {
            for (int[] c : new int[][]{{x + i, z}, {x + i, z + 3}, {x, z + i}, {x + 3, z + i}}) {
                b.set(c[0], 8, c[1], Blocks.SPRUCE_FENCE);
            }
        }

        // прожектор смотрит внутрь
        int lx = x < 60 ? x + 3 : x;
        b.set(lx, 9, z + 1, Blocks.SEA_LANTERN);
        for (int cx = Math.max(38, x - 1); cx <= Math.min(97, x + 4); cx++) {
            for (int cz = Math.max(12, z - 1); cz <= Math.min(62, z + 4); cz++) {
                b.set(cx, 11, cz, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
            }
        }

        b.fill(x, 11, z, x + 3, 11, z + 3, Blueprint.slab(Blocks.DARK_OAK_SLAB, true));
        b.fill(x, 12, z, x + 3, 12, z + 3, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
        b.set(x + 1, 10, z + 1, Blueprint.lantern(true));
    }

    private static void gate(Blueprint b) {
        b.fill(64, 0, 12, 70, 0, 19, Blocks.SMOOTH_STONE);
        b.walls(64, 1, 12, 70, 4, 18, Blocks.STONE_BRICKS);
        b.fill(64, 5, 12, 70, 5, 18, Blocks.SMOOTH_STONE);
        b.door(67, 1, 12, Blocks.IRON_DOOR, Direction.SOUTH, false);
        b.door(67, 1, 18, Blocks.IRON_DOOR, Direction.SOUTH, false);
        b.fill(65, 1, 15, 65, 3, 15, Blocks.IRON_BARS);
        b.fill(66, 1, 15, 66, 3, 15, Blocks.IRON_BARS);
        b.fill(68, 1, 15, 68, 3, 15, Blocks.IRON_BARS);
        b.fill(69, 1, 15, 69, 3, 15, Blocks.IRON_BARS);
        b.set(69, 1, 17, Blocks.BARREL);
        b.set(65, 1, 17, Blocks.BARREL);
        lights(b, new int[]{67, 14}, new int[]{67, 16});
        // второй ярус: стеклянная будка дежурного по воротам
        flat(b, 64, 12, 70, 18, 6, Blocks.STONE_BRICK_SLAB);
        b.walls(65, 6, 13, 69, 8, 17, Blocks.GLASS_PANE);
        b.walls(65, 6, 13, 69, 6, 17, Blocks.STONE_BRICKS);
        for (int x : new int[]{65, 69}) {
            for (int z : new int[]{13, 17}) {
                b.fill(x, 6, z, x, 8, z, Blocks.STONE_BRICKS);
            }
        }

        b.set(67, 8, 15, Blocks.SEA_LANTERN);
        b.fill(64, 9, 12, 70, 9, 18, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, false));
        // дворовый прожектор: ночью ходит по плацу
        b.fill(66, 9, 18, 68, 9, 18, Blocks.DEEPSLATE_TILES);
        b.set(67, 10, 18, Blocks.SEA_LANTERN);
        b.set(66, 10, 18, Blocks.IRON_BARS);
        b.set(68, 10, 18, Blocks.IRON_BARS);
        b.set(67, 11, 18, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, false));
        // ворота для машин — на вид
        b.fill(73, 1, 12, 78, 4, 12, Blocks.IRON_BARS);
        for (int x : new int[]{72, 79}) {
            b.fill(x, 1, 12, x, 5, 12, Blocks.STONE_BRICKS);
            for (int y = 1; y <= 4; y++) {
                b.set(x, y, 13, y % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.RED_CONCRETE);
            }

            b.set(x, 5, 13, Blueprint.lantern(false));
        }

        b.fill(73, 0, 9, 78, 0, 19, Blocks.GRAY_CONCRETE);
        // ямы для колёс и жёлтая разметка
        for (int x = 73; x <= 78; x++) {
            b.set(x, 0, 14, x % 2 == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE);
        }
    }

    private static void office(Blueprint b) {
        house(b, 45, 14, 59, 22, Blocks.POLISHED_ANDESITE, Blocks.BRICKS, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.OAK_PLANKS);
        // второй этаж — бухгалтерия: свет горит, никто не выходит
        b.walls(45, 6, 14, 59, 9, 22, Blocks.BRICKS);
        b.walls(45, 5, 14, 59, 5, 22, Blocks.SMOOTH_SANDSTONE);
        for (int x : new int[]{45, 59}) {
            b.fill(x, 6, 14, x, 9, 14, Blocks.SMOOTH_SANDSTONE);
            b.fill(x, 6, 22, x, 9, 22, Blocks.SMOOTH_SANDSTONE);
        }

        for (int x : new int[]{47, 51, 55}) {
            b.fill(x, 7, 22, x + 1, 8, 22, Blocks.GLASS_PANE);
            b.fill(x, 7, 14, x + 1, 8, 14, Blocks.GLASS_PANE);
            b.set(x, 9, 18, Blocks.SEA_LANTERN);
            b.fill(x, 6, 18, x + 1, 7, 18, Blocks.BOOKSHELF);
        }

        roof(b, 45, 14, 59, 22, 10, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_PLANKS, Blocks.BRICKS);
        for (int x = 46; x <= 58; x++) {
            // перекрытие под крышей
            b.fill(x, 10, 16, x, 10, 20, Blocks.DARK_OAK_PLANKS);
        }

        // крыльцо
        for (int x : new int[]{48, 56}) {
            b.fill(x - 1, 4, 23, x + 1, 4, 23, Blueprint.slab(Blocks.SMOOTH_SANDSTONE_SLAB, false));
        }

        b.fill(52, 1, 15, 52, 4, 21, Blocks.WHITE_CONCRETE);
        gap(b, 48, 48, 22, 1, 2);
        gap(b, 56, 56, 22, 1, 2);
        barsZ(b, 22, 46, 50, 54);
        // начальник
        b.fill(47, 1, 18, 49, 1, 18, Blueprint.slab(Blocks.DARK_OAK_SLAB, true));
        b.set(47, 2, 18, Blueprint.lantern(false));
        b.set(49, 2, 18, Blocks.POTTED_FERN);
        b.fill(46, 1, 15, 51, 2, 15, Blocks.BOOKSHELF);
        b.fill(47, 0, 19, 49, 0, 21, Blocks.RED_WOOL);
        b.set(51, 1, 21, Blocks.BARREL);
        // медчасть
        b.fill(53, 0, 15, 58, 0, 21, Blocks.WHITE_CONCRETE);
        b.fill(55, 1, 18, 57, 1, 18, Blueprint.slab(Blocks.SMOOTH_QUARTZ_SLAB, true));
        b.set(55, 2, 18, Blocks.POTTED_OXEYE_DAISY);
        b.bed(58, 1, 20, Blocks.WHITE_BED, Direction.SOUTH);
        b.set(53, 1, 15, Blocks.BREWING_STAND);
        b.set(54, 1, 15, Blocks.BARREL);
        b.set(58, 1, 15, Blueprint.waterCauldron());
        lights(b, new int[]{48, 20}, new int[]{48, 16}, new int[]{56, 20}, new int[]{56, 16});
        // таксофон у стены штаба
        b.set(60, 1, 20, Blocks.POLISHED_BLACKSTONE);
        b.set(60, 2, 20, Blocks.JUKEBOX);
        b.set(60, 3, 20, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
    }

    private static void square(Blueprint b) {
        b.fill(63, 0, 20, 78, 0, 31, Blocks.STONE);
        for (int x = 64; x <= 77; x++) {
            b.set(x, 0, 26, Blocks.WHITE_CONCRETE);
        }

        b.set(LINE[0], 0, LINE[2], Blocks.YELLOW_CONCRETE);
        b.fill(74, 1, 21, 74, 8, 21, Blocks.IRON_BARS);
        b.fill(75, 8, 21, 76, 8, 21, Blocks.BLUE_WOOL);
        b.fill(75, 7, 21, 76, 7, 21, Blocks.YELLOW_WOOL);
    }

    private static void barrack(Blueprint b) {
        house(b, 41, 34, 59, 46, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.SPRUCE_PLANKS);
        b.fill(42, 5, 35, 58, 5, 45, Blocks.SPRUCE_PLANKS);
        roof(b, 41, 34, 59, 46, 5, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DEEPSLATE_TILES, Blocks.STONE_BRICKS);
        gap(b, 50, 50, 34, 1, 2);
        barsZ(b, 34, 44, 55);
        barsZ(b, 46, 44, 49, 55);
        for (int z = 36; z <= 44; z += 2) {
            b.bed(43, 1, z, z == BED[2] ? Blocks.LIGHT_BLUE_BED : Blocks.GRAY_BED, Direction.WEST);
            b.bed(57, 1, z, Blocks.GRAY_BED, Direction.EAST);
            if (z < 44) {
                if (z != 36) {
                    b.set(42, 1, z + 1, Blocks.BARREL);
                }

                b.set(58, 1, z + 1, Blocks.BARREL);
            }
        }

        // второй ярус: доски, матрас, подушка; стойки — на тумбочках
        for (int z = 36; z <= 44; z += 2) {
            for (int side = 0; side < 2; side++) {
                int head = side == 0 ? 42 : 58;
                int foot = side == 0 ? 43 : 57;
                b.set(head, 2, z, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
                b.set(foot, 2, z, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
                b.set(head, 3, z, Blocks.WHITE_CARPET);
                b.set(foot, 3, z, Blocks.GRAY_CARPET);
                if (z < 44 && b.get(head, 1, z + 1).is(Blocks.BARREL)) {
                    b.fill(head, 2, z + 1, head, 3, z + 1, Blocks.SPRUCE_FENCE);
                }
            }
        }

        b.fill(42, 1, 35, 42, 3, 35, Blocks.SPRUCE_FENCE);
        // дорожка по проходу
        b.fill(50, 0, 35, 50, 0, 38, Blocks.GRAY_WOOL);
        // за тумбочкой нет: тут стена тонкая
        b.set(41, 1, 37, Blocks.CRACKED_STONE_BRICKS);
        b.set(41, 2, 37, Blocks.CRACKED_STONE_BRICKS);
        for (int x = 48; x <= 52; x++) {
            b.set(x, 1, 40, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
            b.set(x, 1, 39, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
            b.set(x, 1, 41, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
        }

        b.set(50, 2, 40, Blueprint.lantern(false));
        b.set(42, 1, 45, Blueprint.waterCauldron());
        b.set(58, 1, 45, Blocks.FURNACE);
        lights(b, new int[]{46, 38}, new int[]{54, 38}, new int[]{46, 43}, new int[]{54, 43});
    }

    /** Укрытие: x 43–61, z 36–45, спуск у южной стены барака на запад. */
    private static void basement(Blueprint b) {
        b.fill(42, -6, 35, 62, -1, 46, Blocks.STONE_BRICKS);
        b.fill(43, -6, 36, 61, -6, 45, Blocks.SMOOTH_STONE);
        b.hollow(43, LOW, 36, 61, -2, 45);
        // спуск: шесть ступеней на запад
        for (int i = 0; i < 6; i++) {
            int x = 55 - i;
            for (int z = 44; z <= 45; z++) {
                b.fill(x, LOW, z, x, -i, z, Blocks.STONE_BRICKS);
                b.set(x, -i, z, Blueprint.stairs(Blocks.STONE_BRICK_STAIRS, Direction.EAST));
                b.hollow(x, 1 - i, z, x, i < 4 ? 0 : i == 4 ? -1 : -2, z);
            }
        }

        for (int z = 44; z <= 45; z++) {
            // ступень в пол барака и потолок над нижними
            b.air(55, 1, z);
            b.set(51, 0, z, Blocks.SPRUCE_PLANKS);
            b.set(50, 0, z, Blocks.SPRUCE_PLANKS);
            b.set(50, -1, z, Blocks.STONE_BRICKS);
            b.set(51, 1, z, Blocks.OAK_FENCE);
        }

        b.fill(51, 1, 43, 55, 1, 43, Blocks.OAK_FENCE);
        // черта для расчёта, койки, скамьи
        b.fill(45, -6, LOW_LINE, 59, -6, LOW_LINE, Blocks.YELLOW_CONCRETE);
        for (int x = 44; x <= 56; x += 2) {
            b.bed(x, LOW, 37, x == LOW_BED[0] ? Blocks.LIGHT_BLUE_BED : Blocks.GRAY_BED, Direction.NORTH);
        }

        b.fill(43, LOW, 39, 43, LOW, 43, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
        b.fill(61, LOW, 38, 61, LOW, 43, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
        // лопаты, вода, сухари
        b.fill(56, LOW, 45, 57, LOW, 45, Blocks.BARREL);
        b.set(58, LOW, 45, Blueprint.waterCauldron());
        b.fill(59, LOW, 45, 61, LOW + 1, 45, Blocks.BARREL);
        b.fill(58, LOW, 36, 61, LOW + 1, 36, Blocks.BOOKSHELF);
        b.set(43, LOW, 45, Blueprint.waterCauldron());
        b.fill(47, LOW, 45, 48, LOW, 45, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
        b.set(47, LOW + 1, 45, Blueprint.candles(Blocks.CANDLE, 3));
        for (int[] q : new int[][]{{46, 39}, {52, 39}, {58, 39}, {46, 43}, {58, 43}, {49, 42}, {55, 41}}) {
            b.set(q[0], -2, q[1], Blueprint.lantern(true));
        }
    }

    private static void canteen(Blueprint b) {
        house(b, 62, 34, 79, 46, Blocks.CYAN_TERRACOTTA, Blocks.WHITE_CONCRETE, Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_QUARTZ, Blocks.POLISHED_DIORITE);
        for (int x = 63; x <= 78; x++) {
            for (int z = 35; z <= 45; z++) {
                if ((x + z & 1) == 0) {
                    b.set(x, 0, z, Blocks.POLISHED_ANDESITE);
                }
            }
        }

        roof(b, 62, 34, 79, 46, 5, Blocks.BRICK_SLAB, Blocks.BRICKS, Blocks.WHITE_CONCRETE);
        // труба над плитой: по дыму видно, что каша будет
        b.fill(64, 6, 45, 64, 8, 45, Blocks.BRICKS);
        b.set(64, 8, 45, Blocks.HAY_BLOCK);
        b.set(64, 9, 45, Blocks.CAMPFIRE);
        gap(b, 70, 71, 34, 1, 2);
        barsZ(b, 34, 64, 67, 74, 77);
        barsZ(b, 46, 65, 71, 76);
        for (int[] r : new int[][]{{64, 68}, {73, 77}}) {
            for (int x = r[0]; x <= r[1]; x++) {
                b.set(x, 1, 38, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
                b.set(x, 1, 37, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
                b.set(x, 1, 39, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
            }
        }

        // раздача
        b.fill(63, 1, 43, 72, 1, 43, Blueprint.slab(Blocks.SMOOTH_STONE_SLAB, true));
        // откидная доска: через неё повар выходит в зал
        b.set(65, 2, 43, Blocks.CAKE);
        b.set(72, 2, 43, Blocks.POTTED_FERN);
        b.set(64, 2, 38, Blocks.POTTED_DANDELION);
        b.set(77, 2, 38, Blocks.POTTED_AZURE_BLUET);
        b.fill(74, 1, 43, 74, 4, 45, Blocks.WHITE_CONCRETE);
        b.set(64, 1, 45, Blocks.SMOKER);
        b.set(65, 1, 45, Blocks.SMOKER);
        b.set(66, 1, 45, Blueprint.waterCauldron());
        b.fill(71, 1, 45, 73, 1, 45, Blocks.BARREL);
        // ларёк
        b.fill(76, 1, 43, 78, 1, 43, Blueprint.slab(Blocks.DARK_OAK_SLAB, true));
        b.fill(75, 1, 45, 78, 2, 45, Blocks.BARREL);
        b.set(78, 2, 43, Blueprint.lantern(false));
        lights(b, new int[]{66, 36}, new int[]{75, 36}, new int[]{66, 41}, new int[]{75, 41}, new int[]{69, 44}, new int[]{77, 44});
    }

    private static void factory(Blueprint b) {
        house(b, 82, 18, 96, 30, Blocks.STONE_BRICKS, Blocks.BRICKS, Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE);
        // крыша «пилой»: стеклянный зуб, пологий скат, и так трижды
        for (int x0 = 82; x0 <= 92; x0 += 5) {
            for (int z = 18; z <= 30; z++) {
                boolean end = z == 18 || z == 30;
                b.set(x0, 6, z, end ? Blocks.BRICKS : Blocks.LIGHT_BLUE_STAINED_GLASS);
                b.set(x0, 7, z, end ? Blocks.BRICKS : Blocks.LIGHT_BLUE_STAINED_GLASS);
                b.set(x0, 8, z, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, false));
                b.set(x0 + 1, 7, z, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, true));
                b.set(x0 + 2, 7, z, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, false));
                b.set(x0 + 3, 6, z, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, true));
                b.set(x0 + 4, 6, z, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, false));
                if (end) {
                    b.set(x0 + 1, 6, z, Blocks.BRICKS);
                    b.set(x0 + 2, 6, z, Blocks.BRICKS);
                }
            }

            b.set(x0 + 1, 6, 21, Blocks.SEA_LANTERN);
            b.set(x0 + 1, 6, 27, Blocks.SEA_LANTERN);
        }

        b.fill(96, 6, 30, 96, 12, 30, Blocks.BRICKS);
        b.set(96, 13, 30, Blocks.BRICK_WALL);
        for (int z = 23; z <= 25; z++) {
            b.air(82, 1, z);
            b.air(82, 2, z);
        }

        barsZ(b, 30, 84, 88, 92);
        for (int x = 85; x <= 93; x += 2) {
            b.set(x, 1, 20, Blueprint.facing(Blocks.LOOM, Direction.SOUTH));
            b.set(x, 1, 28, Blueprint.facing(Blocks.LOOM, Direction.NORTH));
        }

        b.fill(95, 1, 20, 95, 2, 22, Blocks.WHITE_WOOL);
        b.fill(95, 1, 26, 95, 1, 28, Blocks.BARREL);
        b.set(95, 1, 24, Blocks.POTTED_CACTUS);
        // рулоны и ящики у северной стены
        b.fill(84, 1, 19, 84, 2, 19, Blocks.LIGHT_GRAY_WOOL);
        b.set(95, 1, 19, Blocks.CYAN_WOOL);
        b.set(83, 1, 29, Blocks.COMPOSTER);
        lights(b, new int[]{85, 22}, new int[]{90, 22}, new int[]{94, 24}, new int[]{85, 26}, new int[]{90, 26});
    }

    private static void punishment(Blueprint b) {
        house(b, 84, 34, 96, 44, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.POLISHED_DEEPSLATE, Blocks.STONE_BRICKS);
        flat(b, 84, 34, 96, 44, 6, Blocks.DEEPSLATE_BRICK_SLAB);
        b.fill(85, 6, 35, 95, 6, 43, Blueprint.slab(Blocks.SMOOTH_STONE_SLAB, false));
        // узкое окошко под потолком: неба — на одну ладонь
        b.set(96, 3, 37, Blocks.IRON_BARS);
        b.set(96, 3, 41, Blocks.IRON_BARS);
        for (int z = 38; z <= 40; z++) {
            b.air(84, 1, z);
            b.air(84, 2, z);
        }

        b.fill(88, 1, 35, 88, 4, 43, Blocks.IRON_BARS);
        b.fill(88, 1, 39, 95, 4, 39, Blocks.DEEPSLATE_BRICKS);
        b.door(88, 1, 36, Blocks.IRON_DOOR, Direction.EAST, false);
        b.door(88, 1, 42, Blocks.IRON_DOOR, Direction.EAST, false);
        for (int[] z : new int[][]{{35, 38}, {43, 40}}) {
            // койка: днём лежать не положено, но кто ж удержится
            b.bed(94, 1, z[0], Blocks.BROWN_BED, Direction.EAST);
            b.set(95, 1, z[1], Blocks.CAULDRON);
        }

        lights(b, new int[]{86, 39}, new int[]{92, 37}, new int[]{92, 41});
    }

    /** Комната свиданий и опера: стол через решётку, у ворот. */
    private static void visits(Blueprint b) {
        b.fill(80, 0, 13, 92, 0, 17, Blocks.OAK_PLANKS);
        b.fill(80, 1, 13, 80, 4, 17, Blocks.BRICKS);
        b.fill(92, 1, 13, 92, 4, 17, Blocks.BRICKS);
        b.fill(80, 5, 13, 92, 5, 17, Blocks.SMOOTH_STONE);
        flat(b, 80, 13, 92, 17, 6, Blocks.BRICK_SLAB);
        b.fill(81, 1, 18, 81, 4, 18, Blocks.BRICKS);
        b.set(80, 5, 18, Blocks.SMOOTH_STONE);
        b.fill(80, 1, 18, 80, 4, 18, Blocks.BRICKS);
        b.door(80, 1, 15, Blocks.IRON_DOOR, Direction.WEST, false);
        b.fill(86, 1, 13, 86, 1, 17, Blueprint.slab(Blocks.DARK_OAK_SLAB, true));
        for (int z : new int[]{13, 14, 16, 17}) {
            b.fill(86, 2, z, 86, 4, z, Blocks.IRON_BARS);
        }

        b.set(86, 4, 15, Blocks.IRON_BARS);
        b.set(85, 1, 15, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
        b.set(87, 1, 15, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
        b.set(91, 1, 13, Blocks.POTTED_FERN);
        b.set(91, 1, 17, Blocks.BARREL);
        b.set(82, 1, 17, Blocks.BARREL);
        b.set(82, 2, 17, Blocks.POTTED_CACTUS);
        lights(b, new int[]{83, 15}, new int[]{89, 15});
    }

    private static void sport(Blueprint b) {
        b.fill(63, 0, 50, 79, 0, 60, Blocks.SMOOTH_SANDSTONE);
        // турник
        b.fill(65, 1, 54, 65, 3, 54, Blocks.OAK_FENCE);
        b.fill(68, 1, 54, 68, 3, 54, Blocks.OAK_FENCE);
        b.fill(66, 3, 54, 67, 3, 54, Blocks.IRON_BARS);
        // груша
        b.set(72, 1, 54, Blocks.OAK_FENCE);
        b.set(72, 2, 54, Blocks.TARGET);
        // штанга
        b.set(76, 1, 54, Blocks.ANVIL);
        b.set(77, 1, 57, Blueprint.stairs(Blocks.OAK_STAIRS, Direction.SOUTH));
        b.set(78, 1, 57, Blueprint.stairs(Blocks.OAK_STAIRS, Direction.SOUTH));
        // футбольные ворота
        for (int x : new int[]{67, 73}) {
            b.fill(x, 1, 60, x, 2, 60, Blocks.WHITE_CONCRETE);
        }

        b.fill(67, 3, 60, 73, 3, 60, Blocks.WHITE_CONCRETE);
    }

    private static void library(Blueprint b) {
        house(b, 44, 50, 58, 60, Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS);
        roof(b, 44, 50, 58, 60, 5, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_PLANKS, Blocks.SPRUCE_PLANKS);
        gap(b, 51, 51, 50, 1, 2);
        barsZ(b, 50, 46, 54);
        b.fill(45, 1, 59, 57, 3, 59, Blocks.BOOKSHELF);
        b.fill(45, 1, 53, 45, 3, 58, Blocks.BOOKSHELF);
        b.fill(57, 1, 53, 57, 3, 58, Blocks.CHISELED_BOOKSHELF);
        b.fill(49, 0, 53, 53, 0, 57, Blocks.GREEN_WOOL);
        b.set(BOOK[0], 1, BOOK[2], Blueprint.facing(Blocks.LECTERN, Direction.NORTH));
        b.set(LAW[0], 1, LAW[2], Blueprint.facing(Blocks.LECTERN, Direction.NORTH));
        b.set(48, 1, 55, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
        b.set(48, 1, 56, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
        b.set(48, 2, 55, Blueprint.candles(Blocks.CANDLE, 3));
        lights(b, new int[]{47, 52}, new int[]{55, 52}, new int[]{47, 57}, new int[]{55, 57}, new int[]{51, 54});
    }

    /** Прачечная: машины, баки, полка с бельём, и форма охраны сушится на стене. */
    private static void laundry(Blueprint b) {
        house(b, 83, 49, 91, 57, Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.SMOOTH_STONE, Blocks.POLISHED_DIORITE);
        roof(b, 83, 49, 91, 57, 5, Blocks.BRICK_SLAB, Blocks.BRICKS, Blocks.WHITE_TERRACOTTA);
        gap(b, 87, 87, 49, 1, 2);
        barsZ(b, 49, 84, 89);
        for (int x = 85; x <= 87; x++) {
            b.set(x, 1, 56, Blueprint.facing(Blocks.BLAST_FURNACE, Direction.NORTH));
            b.set(x, 2, 56, Blueprint.slab(Blocks.SMOOTH_STONE_SLAB, false));
        }

        b.set(84, 1, 56, Blueprint.waterCauldron());
        b.set(88, 1, 56, Blueprint.waterCauldron());
        b.fill(SHELF[0], 1, SHELF[2] - 1, SHELF[0], 2, SHELF[2] + 1, Blocks.WHITE_WOOL);
        b.fill(SHELF[0], 3, SHELF[2] - 1, SHELF[0], 3, SHELF[2] + 1, Blueprint.slab(Blocks.SPRUCE_SLAB, false));
        b.set(84, 2, 51, Blueprint.facing(Blocks.WHITE_WALL_BANNER, Direction.EAST));
        b.set(84, 2, 52, Blueprint.facing(Blocks.WHITE_WALL_BANNER, Direction.EAST));
        b.set(PEG[0], 2, PEG[2], Blueprint.facing(Blocks.BLUE_WALL_BANNER, Direction.EAST));
        // гладильный стол и корзины
        b.fill(87, 1, 53, 88, 1, 53, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
        b.set(87, 2, 53, Blocks.WHITE_CARPET);
        b.set(90, 1, 50, Blocks.COMPOSTER);
        b.set(90, 1, 51, Blocks.COMPOSTER);
        // труба, пар
        b.fill(90, 6, 57, 90, 8, 57, Blocks.BRICKS);
        b.set(90, 9, 57, Blocks.CAMPFIRE);
        lights(b, new int[]{86, 51}, new int[]{86, 54}, new int[]{89, 53});
    }

    // ------------------------------------------------------------------ проверка чертежа

    private static boolean free(Blueprint b, int x, int y, int z) {
        BlockState s = b.get(x, y, z);
        return s.isAir() || s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || !s.blocksMotion();
    }

    private static boolean stand(Blueprint b, int x, int y, int z) {
        return x >= 0 && z >= 0 && x < W && z < D && free(b, x, y, z) && free(b, x, y + 1, z) && b.get(x, y - 1, z).blocksMotion();
    }

    /** Куда можно дойти ногами: до суда с улицы и до каждого места колонии с плаца; и что из колонии наружу пути нет. */
    public static List<String> check() {
        Blueprint b = get();
        List<String> bad = new ArrayList<>();
        boolean[] out = reach(b, 17, 9);
        int[][] court = {{17, 14}, {17, 25}, {20, 28}, {12, 31}, {8, 27}, {26, 29}, {8, 38}, {26, 38}};
        for (int[] q : court) {
            if (!out[q[1] * W + q[0]]) {
                bad.add("суд: не дойти до " + q[0] + "," + q[1]);
            }
        }

        boolean[] in = reach(b, 67, 21);
        int[][] yard = {
            {70, 26}, {44, 37}, {42, 37}, {48, 20}, {56, 20}, {61, 20}, {69, 41}, {76, 41}, {94, 21}, {94, 26}, {85, 21}, {93, 27}, {86, 38}, {66, 53}, {72, 53}, {76, 53}, {51, 53}, {46, 35},
            {53, 36}, {56, 45}, {56, 42}, {47, 44}, {65, 36}, {86, 24}, {87, 51}, {85, 54}, {89, 55}, {46, 24}, {53, 54}, {48, 52}, {78, 26}
        };
        for (int[] q : yard) {
            if (!in[q[1] * W + q[0]]) {
                bad.add("колония: не дойти до " + q[0] + "," + q[1]);
            }
        }

        java.util.Set<Long> low = down(b, 56, 1, 44);
        for (int[] q : new int[][]{{49, 44}, {44, 38}, {58, 40}, {46, 40}, {52, 42}, {58, 44}, {60, 41}, {54, 38}}) {
            if (!low.contains(net.minecraft.core.BlockPos.asLong(q[0], LOW, q[1]))) {
                bad.add("подвал: не дойти до " + q[0] + "," + q[1]);
            }
        }

        for (long q : low) {
            if (net.minecraft.core.BlockPos.getY(q) < LOW) {
                bad.add("подвал: провал в полу");
                break;
            }
        }

        for (int i = 0; i < W * D; i++) {
            if (in[i] && (i % W <= 38 || i % W >= 97 || i / W <= 12 || i / W >= 62)) {
                bad.add("колония: дыра в стене у " + i % W + "," + i / W);
                break;
            }
        }

        return bad;
    }

    /** Обход со ступенями: вверх и вниз на блок. */
    private static java.util.Set<Long> down(Blueprint b, int x, int y, int z) {
        java.util.Set<Long> seen = new java.util.HashSet<>();
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{x, y, z});
        while (!q.isEmpty()) {
            int[] c = q.poll();
            if (!seen.add(net.minecraft.core.BlockPos.asLong(c[0], c[1], c[2])) || c[1] > 1) {
                continue;
            }

            for (int[] d : new int[][]{{0, 1}, {1, 0}, {0, -1}, {-1, 0}}) {
                for (int dy = 1; dy >= -1; dy--) {
                    int[] n = {c[0] + d[0], c[1] + dy, c[2] + d[1]};
                    int[] over = dy > 0 ? new int[]{c[0], c[1] + 2, c[2]} : new int[]{n[0], c[1] + 1, n[2]};
                    if (n[0] > 40 && n[0] < 64 && n[2] > 33 && n[2] < 47 && stand(b, n[0], n[1], n[2]) && free(b, over[0], over[1], over[2])) {
                        q.add(n);
                    }
                }
            }
        }

        return seen;
    }

    private static boolean[] reach(Blueprint b, int x, int z) {
        boolean[] seen = new boolean[W * D];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        q.add(z * W + x);
        seen[z * W + x] = true;
        while (!q.isEmpty()) {
            int c = q.poll();
            for (int[] d : new int[][]{{0, 1}, {1, 0}, {0, -1}, {-1, 0}}) {
                int nx = c % W + d[0];
                int nz = c / W + d[1];
                if (stand(b, nx, 1, nz) && !seen[nz * W + nx] && !b.get(nx, 1, nz).is(Blocks.IRON_DOOR)) {
                    seen[nz * W + nx] = true;
                    q.add(nz * W + nx);
                }
            }
        }

        return seen;
    }
}

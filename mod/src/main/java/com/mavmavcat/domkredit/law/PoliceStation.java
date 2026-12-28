package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.rail.CityDraw;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Участок полиции Кредитограда: приёмная с дежурным, доска розыска, две камеры, бюро находок; наверху — кабинет начальника,
 * комната допросов и оружейная, на крыше — вертолётная площадка. Чертёж: x — вдоль фасада, z=0 — крыльцо.
 */
public final class PoliceStation {
    public static final int W = 17;
    public static final int D = 14;
    public static final int H = 18;
    static final int DOOR_U = 8;
    static final int DOOR_T = 2;
    /** Номер чертежа: у старых участков меняется только комната допросов. */
    static final int LOOK = 2;
    /** Где стоят люди: дежурный за стойкой, начальник, сотрудник бюро находок (u, y, t, куда смотрит). */
    static final int[] DUTY = {8, 1, 7};
    static final int[] CHIEF = {4, 6, 6};
    static final int[] CLERK = {13, 1, 6};
    /** Подвал: где стоят ноги и что занимает вместе со стенами и лестницей (u1, y1, t1, u2, y2, t2). */
    static final int LOW = -4;
    static final int[] CELLAR = {1, -5, 5, 14, 0, 13};
    /** Служебный коридор, из которого ведёт спуск. */
    static final int[] HALLWAY = {5, 1, 9, 14, 2, 12};
    /** Кто где пережидает тревогу внизу. */
    static final int[][] BELOW = {{4, LOW, 7}, {6, LOW, 9}, {7, LOW, 8}};
    /** Бочка бюро находок: сюда попадает то, что лежало в старом участке. */
    static final int[] LOST = {14, 1, 3};
    private static Blueprint drawing;

    private PoliceStation() {
    }

    public static synchronized Blueprint get() {
        if (drawing == null) {
            drawing = draw();
            CityDraw.finish(drawing);
        }

        return drawing;
    }

    /** Проверка чертежа: по обоим этажам можно пройти от крыльца, дыр в полу нет. */
    public static java.util.List<String> check() {
        return CityDraw.walk(get(), DOOR_U, DOOR_T - 2, 2, 5);
    }

    private static Blueprint draw() {
        Blueprint b = new Blueprint(W, H, D);
        b.fill(0, 0, 0, W - 1, 0, D - 1, Blocks.POLISHED_ANDESITE);
        shell(b);
        ground(b);
        cellar(b);
        upper(b);
        roof(b);
        yard(b);
        return b;
    }

    private static void shell(Blueprint b) {
        b.fill(2, 0, 3, 14, 0, 12, Blocks.SMOOTH_QUARTZ);
        b.walls(1, 1, 2, 15, 9, 13, Blocks.WHITE_CONCRETE);
        b.walls(1, 1, 2, 15, 1, 13, Blocks.POLISHED_BLACKSTONE_BRICKS);
        b.walls(1, 5, 2, 15, 5, 13, Blocks.BLUE_CONCRETE);
        b.walls(1, 10, 2, 15, 10, 13, Blocks.BLUE_CONCRETE);
        // пилястры
        for (int x : new int[]{1, 5, 11, 15}) {
            b.fill(x, 1, 2, x, 10, 2, Blocks.SMOOTH_QUARTZ);
            b.fill(x, 1, 13, x, 10, 13, Blocks.SMOOTH_QUARTZ);
        }

        BlockState pane = Blocks.LIGHT_BLUE_STAINED_GLASS_PANE.defaultBlockState();
        for (int fl = 0; fl < 2; fl++) {
            int y = 2 + fl * 5;
            b.fill(12, y, 2, 14, y + 1, 2, pane);
            b.fill(6, y, 2, 10, y + 1, 2, pane);
            b.fill(6, y, 13, 10, y + 1, 13, pane);
            b.fill(15, y, 4, 15, y + 1, 6, pane);
            b.fill(15, y, 9, 15, y + 1, 11, pane);
        }

        b.fill(2, 7, 2, 4, 8, 2, pane);
        b.fill(1, 7, 4, 1, 8, 6, pane);
        // окна камер — маленькие, под потолком и с решёткой
        b.set(1, 3, 4, Blocks.IRON_BARS);
        b.set(1, 3, 10, Blocks.IRON_BARS);
        b.fill(6, 2, 13, 11, 4, 13, Blocks.WHITE_CONCRETE);
        // вход
        b.fill(7, 1, 2, 9, 4, 2, Blocks.BLUE_CONCRETE);
        b.door(DOOR_U, 1, DOOR_T, Blocks.DARK_OAK_DOOR, Direction.SOUTH, false);
        b.set(7, 2, 2, pane);
        b.set(9, 2, 2, pane);
        // перекрытия
        b.fill(2, 5, 3, 14, 5, 12, Blocks.SMOOTH_STONE);
        b.fill(2, 10, 3, 14, 10, 12, Blocks.SMOOTH_STONE);
    }

    private static void ground(Blueprint b) {
        // камеры: слева, за решёткой
        b.fill(2, 0, 3, 4, 0, 12, Blocks.STONE_BRICKS);
        b.fill(2, 1, 7, 4, 4, 7, Blocks.STONE_BRICKS);
        b.fill(4, 1, 3, 4, 4, 6, Blocks.IRON_BARS);
        b.fill(4, 1, 8, 4, 4, 12, Blocks.IRON_BARS);
        b.door(4, 1, 5, Blocks.IRON_DOOR, Direction.EAST, false);
        b.door(4, 1, 10, Blocks.IRON_DOOR, Direction.EAST, false);
        // нары: на них можно проспать весь срок
        b.bed(2, 1, 3, Blocks.GRAY_BED, Direction.EAST);
        b.bed(2, 1, 12, Blocks.GRAY_BED, Direction.EAST);

        b.set(2, 1, 6, Blocks.CAULDRON);
        b.set(2, 1, 8, Blocks.CAULDRON);
        // приёмная: плитка, стойка дежурного, лавки, доска розыска
        for (int x = 5; x <= 11; x++) {
            for (int z = 3; z <= 7; z++) {
                b.set(x, 0, z, (x + z & 1) == 0 ? Blocks.POLISHED_DIORITE : Blocks.LIGHT_GRAY_CONCRETE);
            }
        }

        b.fill(5, 1, 8, 12, 4, 8, Blocks.WHITE_CONCRETE);
        b.fill(5, 4, 8, 12, 4, 8, Blocks.BLUE_CONCRETE);
        b.set(7, 3, 8, Blocks.YELLOW_CONCRETE);
        b.set(8, 3, 8, Blocks.GOLD_BLOCK);
        b.set(9, 3, 8, Blocks.YELLOW_CONCRETE);
        b.set(8, 2, 8, Blocks.BLUE_CONCRETE);
        b.door(11, 1, 8, Blocks.DARK_OAK_DOOR, Direction.SOUTH, false);
        for (int x = 5; x <= 10; x++) {
            b.set(x, 1, 6, x == 8 ? Blocks.POLISHED_BLACKSTONE : Blocks.DARK_OAK_PLANKS);
            if (x != 8) {
                b.set(x, 2, 6, Blocks.GLASS_PANE);
            }
        }

        b.set(5, 1, 3, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST));
        b.set(5, 1, 4, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST));
        b.set(11, 1, 3, Blocks.POTTED_FERN);
        b.set(6, 1, 7, Blocks.BARREL);
        b.set(6, 2, 7, Blocks.LANTERN);
        // бюро находок
        b.fill(12, 1, 3, 12, 4, 7, Blocks.WHITE_CONCRETE);
        b.fill(12, 2, 5, 12, 3, 6, Blocks.GLASS);
        b.door(12, 1, 4, Blocks.DARK_OAK_DOOR, Direction.EAST, false);
        b.fill(12, 1, 8, 14, 4, 8, Blocks.WHITE_CONCRETE);
        b.set(LOST[0], LOST[1], LOST[2], Blocks.BARREL);
        b.set(14, 2, 3, Blocks.BARREL);
        b.fill(14, 1, 7, 14, 3, 7, Blocks.BOOKSHELF);
        b.set(13, 1, 7, Blocks.CARTOGRAPHY_TABLE);
        b.set(14, 1, 5, Blocks.BARREL);
        // служебный коридор и лестница наверх
        b.fill(5, 0, 9, 14, 0, 12, Blocks.LIGHT_GRAY_CONCRETE);
        for (int k = 0; k < 5; k++) {
            for (int z = 11; z <= 12; z++) {
                b.set(7 + k, 1 + k, z, Blueprint.stairs(Blocks.STONE_BRICK_STAIRS, Direction.EAST));
                for (int y = 1; y < 1 + k; y++) {
                    b.set(7 + k, y, z, Blocks.STONE_BRICKS);
                }
            }
        }

        // перила сбоку: со ступенек не свалиться
        b.fill(8, 1, 10, 11, 4, 10, Blocks.IRON_BARS);
        for (int x = 8; x <= 10; x++) {
            b.air(x, 5, 11);
            b.air(x, 5, 12);
        }

        b.set(5, 1, 11, Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3));
        b.set(5, 1, 12, Blocks.POTTED_FERN);
        for (int[] q : new int[][]{{8, 4}, {3, 5}, {3, 10}, {13, 5}, {6, 10}, {12, 10}}) {
            b.set(q[0], 4, q[1], Blueprint.lantern(true));
        }
    }

    /** Укрытие: комната u 2–8, t 6–12 под камерами и приёмной, спуск — из служебного коридора на запад. */
    private static void cellar(Blueprint b) {
        b.fill(1, LOW - 1, 5, 9, -1, 13, Blocks.STONE_BRICKS);
        b.fill(9, LOW - 1, 10, 14, -1, 13, Blocks.STONE_BRICKS);
        b.fill(2, LOW - 1, 6, 8, LOW - 1, 12, Blocks.SMOOTH_STONE);
        b.hollow(2, LOW, 6, 8, -2, 12);
        // пять ступеней: над каждой — место, чтобы не стукнуться головой о верхнюю лестницу
        for (int i = 0; i < 5; i++) {
            int x = 13 - i;
            for (int z = 11; z <= 12; z++) {
                b.set(x, -i, z, Blueprint.stairs(Blocks.STONE_BRICK_STAIRS, Direction.EAST));
                if (i > 0) {
                    b.hollow(x, 1 - i, z, x, i < 4 ? 0 : -1, z);
                }
            }
        }

        b.air(11, 1, 11);
        b.air(11, 1, 12);
        b.fill(12, 1, 10, 13, 1, 10, Blocks.IRON_BARS);
        // лавки, стол, запасы
        b.fill(2, LOW, 7, 2, LOW, 11, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
        b.fill(3, LOW, 6, 5, LOW, 6, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        b.set(4, LOW, 9, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
        b.set(4, LOW + 1, 9, Blueprint.candles(Blocks.CANDLE, 3));
        b.fill(7, LOW, 6, 8, LOW + 1, 6, Blocks.BARREL);
        b.set(6, LOW, 6, Blueprint.waterCauldron());
        b.set(2, LOW, 12, Blocks.BOOKSHELF);
        b.set(2, LOW + 1, 12, Blocks.BOOKSHELF);
        b.set(2, LOW, 6, Blocks.JUKEBOX);
        for (int[] q : new int[][]{{3, 8}, {7, 8}, {5, 11}}) {
            b.set(q[0], -2, q[1], Blueprint.lantern(true));
        }
    }

    private static void upper(Blueprint b) {
        // стены верхних комнат
        b.fill(2, 6, 8, 14, 9, 8, Blocks.WHITE_CONCRETE);
        b.fill(8, 6, 3, 8, 9, 7, Blocks.WHITE_CONCRETE);
        b.fill(4, 6, 9, 4, 9, 12, Blocks.WHITE_CONCRETE);
        b.door(6, 6, 8, Blocks.DARK_OAK_DOOR, Direction.NORTH, false);
        b.door(11, 6, 8, Blocks.DARK_OAK_DOOR, Direction.NORTH, false);
        b.door(4, 6, 10, Blocks.IRON_DOOR, Direction.WEST, false);
        // кабинет начальника
        b.fill(2, 5, 3, 7, 5, 7, Blocks.DARK_OAK_PLANKS);
        for (int x = 3; x <= 5; x++) {
            for (int z = 4; z <= 6; z++) {
                b.set(x, 6, z, Blocks.BLUE_CARPET);
            }
        }

        b.fill(3, 6, 5, 5, 6, 5, Blueprint.slab(Blocks.DARK_OAK_SLAB, true));
        b.set(3, 7, 5, Blueprint.lantern(false));
        b.set(5, 7, 5, Blocks.POTTED_CACTUS);
        b.air(CHIEF[0], CHIEF[1], CHIEF[2]);
        b.set(4, 6, 4, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.NORTH));
        b.fill(2, 6, 7, 2, 8, 7, Blocks.BOOKSHELF);
        b.fill(3, 6, 7, 3, 7, 7, Blocks.CHISELED_BOOKSHELF);
        b.set(7, 6, 3, Blocks.POTTED_FERN);
        // комната допросов: стол, два стула, лампа и то самое тёмное стекло
        b.fill(9, 5, 3, 14, 5, 7, Blocks.GRAY_CONCRETE);
        b.fill(11, 6, 5, 13, 6, 5, Blueprint.slab(Blocks.SMOOTH_STONE_SLAB, true));
        b.set(11, 7, 5, Blueprint.lantern(false));
        b.set(13, 7, 5, Blocks.WHITE_CARPET);
        b.set(12, 6, 6, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
        for (int z = 4; z <= 6; z++) {
            b.fill(8, 7, z, 8, 8, z, Blocks.BLACK_STAINED_GLASS);
        }

        b.set(9, 6, 3, Blocks.BARREL);
        b.set(9, 7, 3, Blocks.POTTED_CACTUS);
        b.set(14, 6, 7, Blocks.CARTOGRAPHY_TABLE);
        // оружейная
        b.fill(2, 5, 9, 3, 5, 12, Blocks.POLISHED_ANDESITE);
        b.set(2, 6, 12, Blocks.GRINDSTONE);
        b.set(3, 6, 12, Blocks.SMITHING_TABLE);
        b.set(2, 6, 9, Blocks.BARREL);
        b.set(2, 7, 9, Blocks.BARREL);
        b.set(2, 6, 11, Blocks.BARREL);
        // ограждение лестницы
        for (int x = 8; x <= 10; x++) {
            b.set(x, 6, 10, Blocks.IRON_BARS);
        }

        b.set(7, 6, 11, Blocks.IRON_BARS);
        b.set(7, 6, 12, Blocks.IRON_BARS);
        b.set(7, 6, 10, Blocks.IRON_BARS);
        b.set(14, 6, 12, Blocks.POTTED_FERN);
        b.set(14, 6, 9, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST));
        for (int[] q : new int[][]{{4, 5}, {12, 4}, {12, 6}, {6, 11}, {12, 11}, {3, 10}}) {
            b.set(q[0], 9, q[1], Blueprint.lantern(true));
        }
    }

    private static void roof(Blueprint b) {
        b.fill(2, 11, 3, 14, 11, 12, Blocks.GRAY_CONCRETE);
        b.walls(1, 11, 2, 15, 11, 13, Blocks.SMOOTH_QUARTZ);
        b.walls(1, 12, 2, 15, 12, 13, Blueprint.slab(Blocks.SMOOTH_STONE_SLAB, false));
        // «H» — вертолётная площадка
        for (int z = 5; z <= 10; z++) {
            b.set(6, 11, z, Blocks.WHITE_CONCRETE);
            b.set(10, 11, z, Blocks.WHITE_CONCRETE);
        }

        b.fill(7, 11, 7, 9, 11, 8, Blocks.WHITE_CONCRETE);
        for (int[] q : new int[][]{{3, 4}, {13, 4}, {3, 11}, {13, 11}}) {
            b.set(q[0], 11, q[1], Blocks.SEA_LANTERN);
        }

        // мачта с маяками
        b.fill(14, 12, 12, 14, 16, 12, Blocks.IRON_BARS);
        b.set(14, 17, 12, Blocks.WAXED_LIGHTNING_ROD);
        b.set(5, 13, 2, Blocks.RED_STAINED_GLASS);
        b.set(5, 12, 2, Blocks.SEA_LANTERN);
        b.set(11, 13, 2, Blocks.BLUE_STAINED_GLASS);
        b.set(11, 12, 2, Blocks.SEA_LANTERN);
    }

    private static void yard(Blueprint b) {
        // козырёк на колоннах
        for (int x : new int[]{6, 10}) {
            b.fill(x, 1, 0, x, 4, 0, Blocks.QUARTZ_PILLAR);
        }

        b.fill(5, 5, 0, 11, 5, 1, Blocks.BLUE_CONCRETE);
        b.fill(5, 6, 0, 11, 6, 1, Blueprint.slab(Blocks.SMOOTH_STONE_SLAB, false));
        b.set(8, 4, 1, Blueprint.lantern(true));
        for (int[] q : new int[][]{{2, 1}, {3, 1}, {13, 1}, {14, 1}}) {
            b.set(q[0], 0, q[1], Blocks.GRASS_BLOCK);
            b.set(q[0], 1, q[1], (q[0] & 1) == 0 ? Blocks.CORNFLOWER : Blocks.OXEYE_DAISY);
        }

        for (int x : new int[]{4, 12}) {
            b.fill(x, 1, 0, x, 2, 0, Blocks.STONE_BRICK_WALL);
            b.set(x, 3, 0, ModBlocks.STREET_LAMP);
        }

        // флаг
        b.fill(0, 1, 0, 0, 8, 0, Blocks.IRON_BARS);
        for (int x = 1; x <= 3; x++) {
            Block top = Blocks.LIGHT_BLUE_WOOL;
            b.set(x, 8, 0, top);
            b.set(x, 7, 0, Blocks.YELLOW_WOOL);
        }
    }
}

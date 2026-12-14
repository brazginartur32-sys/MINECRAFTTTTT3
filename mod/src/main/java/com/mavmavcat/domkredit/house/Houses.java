package com.mavmavcat.domkredit.house;

import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class Houses {
    private static final BlockState PANE = Blocks.GLASS_PANE.defaultBlockState();

    private Houses() {
    }

    static void flue(Blueprint b, int x, int z, int y1, int y2, BlockState wall) {
        for (int y = y1; y <= y2; y++) {
            b.set(x - 1, y, z, wall);
            b.set(x + 1, y, z, wall);
            b.set(x, y, z - 1, wall);
            b.set(x, y, z + 1, wall);
            b.air(x, y, z);
        }
    }

    private static void flowers(Blueprint b, int x1, int x2, int y, int z, Block... kinds) {
        for (int x = x1; x <= x2; x++) {
            b.set(x, y, z, kinds[Math.floorMod(x * 7 + z * 3, kinds.length)]);
        }
    }

    public static Blueprint cabin(boolean furnished) {
        Blueprint b = new Blueprint(12, 9, 10);
        b.fill(1, 0, 0, 7, 0, 1, Blocks.SPRUCE_PLANKS);
        b.fill(1, 0, 2, 7, 0, 8, Blocks.COBBLESTONE);
        b.fill(2, 0, 3, 6, 0, 7, Blocks.SPRUCE_PLANKS);
        b.walls(1, 1, 2, 7, 3, 8, Blocks.SPRUCE_PLANKS);

        for (int x = 2; x <= 6; x++) {
            b.set(x, 1, 2, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.X));
            b.set(x, 1, 8, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.X));
        }

        for (int z = 3; z <= 7; z++) {
            b.set(1, 1, z, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.Z));
            b.set(7, 1, z, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.Z));
        }

        b.gableRoofZ(0, 8, 0, 9, 3, Blocks.SPRUCE_STAIRS, Blueprint.slab(Blocks.SPRUCE_SLAB, false), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2, 8, 1, 7);
        b.set(4, 5, 2, PANE);

        for (int[] c : new int[][]{{1, 2}, {7, 2}, {1, 8}, {7, 8}}) {
            b.fill(c[0], 1, c[1], c[0], 3, c[1], Blocks.SPRUCE_LOG);
        }

        b.door(4, 1, 2, Blocks.SPRUCE_DOOR, Direction.NORTH, false);
        b.set(2, 2, 2, PANE);
        b.set(6, 2, 2, PANE);
        b.set(1, 2, 5, PANE);
        b.set(7, 2, 5, PANE);
        b.set(3, 2, 8, PANE);
        b.set(5, 2, 8, PANE);
        b.fill(1, 1, 0, 1, 3, 0, Blocks.SPRUCE_FENCE);
        b.fill(7, 1, 0, 7, 3, 0, Blocks.SPRUCE_FENCE);
        b.set(2, 1, 0, Blocks.SPRUCE_FENCE);
        b.set(6, 1, 0, Blocks.SPRUCE_FENCE);

        for (int x = 2; x <= 6; x++) {
            b.set(x, 4, 4, Blueprint.log(Blocks.SPRUCE_LOG, Axis.X));
            b.set(x, 4, 6, Blueprint.log(Blocks.SPRUCE_LOG, Axis.X));
        }

        Bathroom.shell(
            b,
            Direction.EAST,
            7,
            2,
            3,
            0,
            2,
            Blocks.SPRUCE_PLANKS.defaultBlockState(),
            Blocks.POLISHED_DIORITE.defaultBlockState(),
            Blueprint.slab(Blocks.SPRUCE_SLAB, false),
            Blocks.SPRUCE_DOOR,
            false
        );
        if (furnished) {
            Interior f = new Interior(b, "spruce", "spruce", "dark");
            Bathroom.furnish(f, Direction.EAST, 7, 2, 3, 0, 2);
            b.bed(2, 1, 6, Blocks.RED_BED, Direction.SOUTH);
            f.drawer(3, 1, 7, Direction.SOUTH);
            b.set(3, 2, 7, Blueprint.candles(Blocks.CANDLE, 2));
            b.set(4, 1, 7, Blocks.CRAFTING_TABLE);
            b.set(5, 1, 7, Blueprint.facing(Blocks.FURNACE, Direction.NORTH));
            f.sink(6, 1, 7, Direction.SOUTH);
            f.counter(6, 1, 6, Direction.EAST);
            f.drawers(6, 1, 5, Direction.EAST);
            f.upper(6, 3, 6, Direction.EAST, false);
            f.upper(6, 3, 5, Direction.EAST, true);
            f.cabinet(6, 1, 4, Direction.EAST, false);
            f.table(2, 1, 4);
            f.chair(2, 1, 5, Direction.SOUTH);
            f.crate(2, 1, 3);
            b.set(2, 2, 3, Blocks.POTTED_FERN);
            b.fill(3, 1, 4, 4, 1, 5, Blocks.BROWN_CARPET);
            f.doorMat(4, 1, 1, Direction.NORTH);
            f.ceilingLight(4, 3, 6);
            f.entranceSwitch(4, 1, 2, Direction.SOUTH);
            b.fill(3, 0, 9, 5, 0, 9, Blocks.COBBLESTONE);
            f.generator(4, 1, 9, Direction.NORTH);
        }

        return b;
    }

    public static Blueprint village(boolean furnished) {
        Blueprint b = new Blueprint(14, 12, 12);
        b.fill(0, 0, 0, 10, 0, 2, Blocks.GRASS_BLOCK);
        b.fill(4, 0, 0, 6, 0, 2, Blocks.DIRT_PATH);
        Interior yard = new Interior(b, "oak", "oak", "light");

        for (int x = 0; x <= 10; x++) {
            if (x < 3 || x > 7) {
                yard.hedge(x, 1, 0, "oak");
            }
        }

        flowers(b, 1, 3, 1, 1, Blocks.POPPY, Blocks.DANDELION, Blocks.AZURE_BLUET);
        flowers(b, 7, 9, 1, 1, Blocks.DANDELION, Blocks.POPPY, Blocks.OXEYE_DAISY);
        b.fill(1, 0, 3, 9, 0, 10, Blocks.COBBLESTONE);
        b.fill(2, 0, 4, 8, 0, 9, Blocks.OAK_PLANKS);
        b.walls(1, 1, 3, 9, 1, 10, Blocks.COBBLESTONE);
        b.walls(1, 2, 3, 9, 3, 10, Blocks.OAK_PLANKS);

        for (int x = 2; x <= 8; x++) {
            b.set(x, 4, 3, Blueprint.log(Blocks.STRIPPED_OAK_LOG, Axis.X));
            b.set(x, 4, 10, Blueprint.log(Blocks.STRIPPED_OAK_LOG, Axis.X));
        }

        for (int z = 4; z <= 9; z++) {
            b.set(1, 4, z, Blueprint.log(Blocks.STRIPPED_OAK_LOG, Axis.Z));
            b.set(9, 4, z, Blueprint.log(Blocks.STRIPPED_OAK_LOG, Axis.Z));
        }

        b.gableRoofX(0, 10, 2, 11, 4, Blocks.DARK_OAK_STAIRS, Blueprint.slab(Blocks.DARK_OAK_SLAB, false), Blocks.OAK_PLANKS.defaultBlockState(), 1, 9, 3, 10);

        for (int[] c : new int[][]{{1, 3}, {9, 3}, {1, 10}, {9, 10}}) {
            b.fill(c[0], 1, c[1], c[0], 4, c[1], Blocks.OAK_LOG);
        }

        b.set(1, 6, 6, PANE);
        b.set(1, 6, 7, PANE);
        b.set(9, 6, 6, PANE);
        b.set(9, 6, 7, PANE);
        b.fill(2, 5, 4, 8, 5, 9, Blocks.OAK_PLANKS);
        b.fill(8, 5, 9, 8, 9, 9, Blocks.COBBLESTONE);
        b.set(8, 10, 9, Blueprint.lit(Blocks.CAMPFIRE));
        b.door(5, 1, 3, Blocks.OAK_DOOR, Direction.NORTH, false);
        b.windowZ(2, 3, 2, 3, 3, PANE);
        b.windowZ(7, 8, 2, 3, 3, PANE);

        for (int x : new int[]{1, 4, 6, 9}) {
            b.fill(x, 2, 2, x, 3, 2, Blueprint.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.NORTH, false, true));
        }

        flowers(b, 2, 3, 1, 2, Blocks.RED_TULIP, Blocks.CORNFLOWER);
        flowers(b, 7, 8, 1, 2, Blocks.ALLIUM, Blocks.OXEYE_DAISY);
        b.fill(2, 0, 2, 3, 0, 2, Blocks.GRASS_BLOCK);
        b.windowX(1, 2, 3, 8, 9, PANE);
        b.windowX(9, 2, 3, 6, 7, PANE);
        b.windowZ(4, 4, 2, 3, 10, PANE);
        b.windowZ(6, 6, 2, 3, 10, PANE);
        b.fill(2, 1, 6, 2, 5, 6, Blueprint.facing(Blocks.LADDER, Direction.EAST));
        Bathroom.shell(
            b,
            Direction.EAST,
            9,
            8,
            8,
            0,
            3,
            Blocks.OAK_PLANKS.defaultBlockState(),
            Blocks.POLISHED_DIORITE.defaultBlockState(),
            Blueprint.slab(Blocks.OAK_SLAB, false),
            Blocks.OAK_DOOR,
            false
        );
        if (furnished) {
            Interior f = new Interior(b, "oak", "oak", "light");
            Bathroom.furnish(f, Direction.EAST, 9, 8, 8, 0, 3);
            b.bed(2, 1, 8, Blocks.RED_BED, Direction.SOUTH);
            f.drawer(3, 1, 9, Direction.SOUTH);
            f.lamp(3, 2, 9, "white");
            f.drawers(4, 1, 9, Direction.SOUTH);
            f.stove(5, 1, 9, Direction.SOUTH);
            f.sink(6, 1, 9, Direction.SOUTH);
            f.counter(7, 1, 9, Direction.SOUTH);
            f.fridge(8, 1, 9, Direction.SOUTH);
            f.upper(7, 3, 9, Direction.SOUTH, false);
            f.upper(8, 3, 9, Direction.SOUTH, true);
            f.onTop(7, 2, 9, "microwave", Direction.SOUTH);
            f.onTop(4, 2, 9, "cutting_board", Direction.SOUTH);
            f.table(5, 1, 7);
            f.chair(4, 1, 7, Direction.WEST);
            f.chair(6, 1, 7, Direction.EAST);
            b.fill(4, 1, 6, 6, 1, 6, Blocks.RED_CARPET);
            b.fill(4, 1, 8, 6, 1, 8, Blocks.RED_CARPET);
            f.cabinet(8, 1, 5, Direction.EAST, false);
            f.drawer(8, 1, 6, Direction.EAST);
            b.set(8, 2, 6, Blocks.POTTED_RED_TULIP);
            b.set(8, 1, 4, Blocks.CRAFTING_TABLE);
            b.set(2, 1, 4, Blocks.POTTED_POPPY);
            f.generator(8, 6, 7, Direction.EAST);
            b.set(4, 6, 7, Blueprint.facing(Blocks.CHEST, Direction.SOUTH));
            b.set(5, 6, 7, Blueprint.facing(Blocks.CHEST, Direction.SOUTH));
            b.set(8, 6, 6, Blocks.HAY_BLOCK);
            f.ceilingLight(4, 4, 5);
            f.ceilingLight(6, 4, 8);
            f.entranceSwitch(5, 1, 3, Direction.SOUTH);
            f.wallLight(8, 7, 6, Direction.WEST);
            f.switchAt(2, 7, 7, Direction.EAST);
        }

        return b;
    }

    public static Blueprint brick(boolean furnished) {
        Blueprint b = new Blueprint(16, 12, 13);
        b.fill(0, 0, 0, 12, 0, 2, Blocks.GRASS_BLOCK);

        for (int x = 5; x <= 7; x++) {
            for (int z = 0; z <= 2; z++) {
                b.set(x, 0, z, (x + z) % 3 == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS);
            }
        }

        Interior yard = new Interior(b, "spruce", "spruce", "light");

        for (int x = 0; x <= 12; x++) {
            if (x < 4 || x > 8) {
                yard.hedge(x, 1, 0, "azalea");
            }
        }

        flowers(b, 1, 3, 1, 1, Blocks.RED_TULIP, Blocks.WHITE_TULIP, Blocks.PINK_TULIP);
        flowers(b, 9, 11, 1, 1, Blocks.PINK_TULIP, Blocks.RED_TULIP, Blocks.WHITE_TULIP);
        b.fill(1, 0, 3, 11, 0, 11, Blocks.STONE_BRICKS);
        b.fill(2, 0, 4, 10, 0, 10, Blocks.SPRUCE_PLANKS);
        b.walls(1, 1, 3, 11, 4, 11, Blocks.BRICKS);

        for (int[] c : new int[][]{{1, 3}, {11, 3}, {1, 11}, {11, 11}}) {
            b.fill(c[0], 1, c[1], c[0], 3, c[1], Blocks.STONE_BRICKS);
            b.set(c[0], 4, c[1], Blocks.CHISELED_STONE_BRICKS);
        }

        b.gableRoofX(
            0, 12, 2, 12, 4, Blocks.DEEPSLATE_TILE_STAIRS, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, false), Blocks.BRICKS.defaultBlockState(), 1, 11, 3, 11
        );
        b.fill(2, 5, 4, 10, 5, 10, Blocks.SPRUCE_PLANKS);
        b.set(1, 6, 7, PANE);
        b.set(11, 6, 7, PANE);
        b.door(6, 1, 3, Blocks.DARK_OAK_DOOR, Direction.NORTH, false);
        b.windowZ(2, 3, 2, 3, 3, PANE);
        b.windowZ(9, 10, 2, 3, 3, PANE);

        for (int x : new int[]{2, 3, 9, 10}) {
            b.set(x, 1, 2, Blueprint.stairsTop(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH));
        }

        b.windowX(1, 2, 3, 5, 5, PANE);
        b.windowX(1, 2, 3, 9, 9, PANE);
        b.windowX(11, 2, 3, 8, 9, PANE);
        b.windowZ(3, 4, 3, 3, 11, PANE);
        b.windowZ(8, 8, 2, 3, 11, PANE);
        BlockState inner = Blocks.BIRCH_PLANKS.defaultBlockState();
        b.fill(2, 1, 7, 10, 4, 7, inner);
        b.fill(6, 1, 8, 6, 4, 10, inner);
        b.door(5, 1, 7, Blocks.SPRUCE_DOOR, Direction.SOUTH, false);
        b.door(9, 1, 7, Blocks.SPRUCE_DOOR, Direction.SOUTH, true);
        b.set(10, 1, 4, Blocks.BRICKS);
        b.set(10, 1, 6, Blocks.BRICKS);
        b.set(10, 2, 4, Blueprint.stairsTop(Blocks.BRICK_STAIRS, Direction.EAST));
        b.set(10, 2, 6, Blueprint.stairsTop(Blocks.BRICK_STAIRS, Direction.EAST));
        b.set(12, 1, 5, Blocks.BRICKS);
        b.air(10, 1, 5);
        flue(b, 11, 5, 2, 10, Blocks.BRICKS.defaultBlockState());
        Bathroom.shell(
            b,
            Direction.EAST,
            11,
            8,
            9,
            0,
            3,
            Blocks.BRICKS.defaultBlockState(),
            Blocks.POLISHED_DIORITE.defaultBlockState(),
            Blueprint.slab(Blocks.BRICK_SLAB, false),
            Blocks.SPRUCE_DOOR,
            false
        );
        if (furnished) {
            Interior f = new Interior(b, "spruce", "spruce", "light");
            Bathroom.furnish(f, Direction.EAST, 11, 8, 9, 0, 3);
            b.set(11, 1, 5, Blueprint.lit(Blocks.CAMPFIRE));
            b.set(10, 3, 4, Blueprint.candles(Blocks.WHITE_CANDLE, 2));
            b.set(2, 1, 4, Blocks.BOOKSHELF);
            b.set(2, 2, 4, Blocks.BOOKSHELF);
            b.set(2, 1, 6, Blocks.BOOKSHELF);
            b.set(2, 2, 6, Blocks.BOOKSHELF);
            f.drawer(2, 1, 5, Direction.WEST);
            f.tv(2, 2, 5, Direction.WEST);
            b.set(3, 1, 5, Blueprint.slab(Blocks.SPRUCE_SLAB, false));
            b.set(3, 1, 4, Blocks.GRAY_CARPET);
            b.set(3, 1, 6, Blocks.GRAY_CARPET);
            f.sofa(4, 1, 4, Direction.SOUTH, 2, Direction.EAST, "gray");
            f.ceilingLight(4, 4, 5);
            f.ceilingLight(8, 4, 5);
            f.armchair(8, 1, 4, Direction.WEST, "red");
            f.armchair(8, 1, 6, Direction.WEST, "red");
            b.set(8, 1, 5, Blocks.RED_CARPET);
            b.fill(9, 1, 5, 9, 1, 6, Blocks.RED_CARPET);
            f.lamp(9, 1, 4, "yellow");
            f.counter(2, 1, 10, Direction.SOUTH);
            f.sink(3, 1, 10, Direction.SOUTH);
            f.counter(4, 1, 10, Direction.SOUTH);
            f.fridge(5, 1, 10, Direction.SOUTH);
            f.stove(2, 1, 9, Direction.WEST);
            f.drawers(2, 1, 8, Direction.WEST);
            f.upper(2, 3, 10, Direction.SOUTH, false);
            f.upper(2, 3, 8, Direction.WEST, true);
            f.upper(5, 3, 10, Direction.SOUTH, true);
            f.onTop(4, 2, 10, "microwave", Direction.SOUTH);
            f.onTop(2, 2, 10, "toaster", Direction.SOUTH);
            f.onTop(2, 2, 8, "cutting_board", Direction.WEST);
            f.ceilingLight(4, 4, 9);
            f.roomSwitch(5, 1, 7, Direction.SOUTH);
            b.bed(8, 1, 9, Blocks.BLUE_BED, Direction.WEST);
            b.bed(8, 1, 10, Blocks.BLUE_BED, Direction.WEST);
            f.drawer(7, 1, 8, Direction.WEST);
            f.lamp(7, 2, 8, "light_blue");
            f.cabinet(10, 1, 10, Direction.EAST, false);
            b.set(10, 1, 8, Blocks.CRAFTING_TABLE);
            b.fill(9, 1, 8, 9, 1, 10, Blocks.LIGHT_BLUE_CARPET);
            b.set(10, 1, 9, Blocks.LIGHT_BLUE_CARPET);
            f.ceilingLight(8, 4, 9);
            f.roomSwitch(9, 1, 7, Direction.SOUTH);
            b.fill(5, 0, 12, 7, 0, 12, Blocks.STONE_BRICKS);
            f.generator(6, 1, 12, Direction.NORTH);
            f.entranceSwitch(6, 1, 3, Direction.SOUTH);
        }

        return b;
    }

    public static Blueprint cottage(boolean furnished) {
        Blueprint b = new Blueprint(18, 17, 15);
        b.fill(0, 0, 0, 14, 0, 2, Blocks.GRASS_BLOCK);
        b.fill(6, 0, 0, 8, 0, 0, Blocks.DIRT_PATH);

        for (int x = 0; x <= 14; x++) {
            if (x < 6 || x > 8) {
                b.set(x, 1, 0, Blocks.SPRUCE_FENCE);
            }
        }

        b.tallPlant(1, 1, 1, Blocks.ROSE_BUSH);
        b.tallPlant(3, 1, 1, Blocks.PEONY);
        b.tallPlant(11, 1, 1, Blocks.LILAC);
        b.tallPlant(13, 1, 1, Blocks.ROSE_BUSH);
        b.set(2, 1, 1, Blocks.CORNFLOWER);
        b.set(4, 1, 1, Blocks.ALLIUM);
        b.set(10, 1, 1, Blocks.OXEYE_DAISY);
        b.set(12, 1, 1, Blocks.CORNFLOWER);
        b.fill(1, 1, 2, 4, 1, 2, Blueprint.leaves(Blocks.AZALEA_LEAVES));
        b.fill(10, 1, 2, 13, 1, 2, Blueprint.leaves(Blocks.FLOWERING_AZALEA_LEAVES));
        b.fill(1, 0, 3, 13, 0, 12, Blocks.STONE_BRICKS);
        b.fill(2, 0, 4, 12, 0, 11, Blocks.OAK_PLANKS);

        for (int x = 1; x <= 13; x++) {
            for (int z = 3; z <= 12; z++) {
                if (x == 1 || x == 13 || z == 3 || z == 12) {
                    for (int y = 1; y <= 4; y++) {
                        int h = Math.floorMod(x * 31 + y * 17 + z * 13, 7);
                        b.set(x, y, z, h == 0 ? Blocks.MOSSY_STONE_BRICKS : (h == 1 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS));
                    }
                }
            }
        }

        for (int x = 2; x <= 12; x++) {
            b.set(x, 5, 3, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.X));
            b.set(x, 5, 12, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.X));
            b.set(x, 9, 3, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.X));
            b.set(x, 9, 12, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.X));
        }

        for (int z = 4; z <= 11; z++) {
            b.set(1, 5, z, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.Z));
            b.set(13, 5, z, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.Z));
            b.set(1, 9, z, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.Z));
            b.set(13, 9, z, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.Z));
        }

        b.fill(2, 5, 4, 12, 5, 11, Blocks.SPRUCE_PLANKS);
        b.walls(1, 6, 3, 13, 8, 12, Blocks.WHITE_TERRACOTTA);

        for (int x : new int[]{4, 10}) {
            b.fill(x, 6, 3, x, 8, 3, Blocks.SPRUCE_LOG);
            b.fill(x, 6, 12, x, 8, 12, Blocks.SPRUCE_LOG);
        }

        for (int z : new int[]{7, 8}) {
            b.fill(1, 6, z, 1, 8, z, Blocks.SPRUCE_LOG);
            b.fill(13, 6, z, 13, 8, z, Blocks.SPRUCE_LOG);
        }

        b.gableRoofX(
            0, 14, 2, 13, 9, Blocks.SPRUCE_STAIRS, Blueprint.slab(Blocks.SPRUCE_SLAB, false), Blocks.WHITE_TERRACOTTA.defaultBlockState(), 1, 13, 3, 12
        );

        for (int[] c : new int[][]{{1, 3}, {13, 3}, {1, 12}, {13, 12}}) {
            b.fill(c[0], 1, c[1], c[0], 9, c[1], Blocks.SPRUCE_LOG);
        }

        b.windowX(1, 11, 11, 7, 8, PANE);
        b.windowX(13, 11, 11, 7, 8, PANE);
        b.fill(5, 0, 1, 9, 0, 2, Blocks.SPRUCE_PLANKS);
        b.fill(5, 1, 1, 5, 4, 1, Blocks.SPRUCE_LOG);
        b.fill(9, 1, 1, 9, 4, 1, Blocks.SPRUCE_LOG);
        b.fill(5, 5, 1, 9, 5, 2, Blocks.SPRUCE_PLANKS);

        for (int x = 5; x <= 9; x++) {
            b.set(x, 6, 1, Blocks.SPRUCE_FENCE);
        }

        b.set(5, 6, 2, Blocks.SPRUCE_FENCE);
        b.set(9, 6, 2, Blocks.SPRUCE_FENCE);
        b.door(7, 1, 3, Blocks.SPRUCE_DOOR, Direction.NORTH, false);
        b.door(7, 6, 3, Blocks.SPRUCE_DOOR, Direction.NORTH, false);
        b.windowZ(3, 4, 2, 3, 3, PANE);
        b.windowZ(10, 11, 2, 3, 3, PANE);
        b.windowZ(2, 3, 7, 8, 3, PANE);
        b.windowZ(11, 12, 7, 8, 3, PANE);
        b.set(6, 7, 3, PANE);
        b.set(8, 7, 3, PANE);

        for (int x : new int[]{1, 4, 10, 13}) {
            b.fill(x, 7, 2, x, 8, 2, Blueprint.trapdoor(Blocks.SPRUCE_TRAPDOOR, Direction.NORTH, false, true));
        }

        b.windowX(1, 2, 3, 5, 5, PANE);
        b.windowX(13, 2, 3, 9, 10, PANE);
        b.windowX(1, 7, 8, 5, 6, PANE);
        b.windowX(13, 7, 8, 5, 6, PANE);
        b.windowZ(5, 6, 2, 3, 12, PANE);
        b.windowZ(5, 6, 7, 8, 12, PANE);
        b.windowZ(11, 12, 7, 8, 12, PANE);
        int[][] steps = new int[][]{{10, 1}, {9, 2}, {8, 3}, {7, 4}};

        for (int[] s : steps) {
            int z = s[0];
            int y = s[1];
            b.fill(2, y, z, 3, y, z, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
            if (y > 1) {
                b.fill(2, 1, z, 3, y - 1, z, Blocks.SPRUCE_PLANKS);
            }
        }

        b.clear(2, 5, 7, 3, 5, 10);
        b.fill(2, 5, 6, 3, 5, 6, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        b.set(2, 6, 11, Blocks.SPRUCE_FENCE);
        b.set(3, 6, 11, Blocks.SPRUCE_FENCE);
        BlockState inner = Blocks.WHITE_TERRACOTTA.defaultBlockState();

        for (int x = 2; x <= 12; x++) {
            for (int z = 4; z <= 11; z++) {
                if (!b.has(x, 9, z)) {
                    b.set(x, 9, z, Blocks.SPRUCE_PLANKS);
                }
            }
        }

        b.fill(8, 6, 4, 8, 8, 11, inner);
        b.fill(4, 6, 7, 7, 8, 7, inner);
        b.fill(4, 6, 8, 4, 8, 11, inner);
        b.door(8, 6, 5, Blocks.SPRUCE_DOOR, Direction.EAST, false);
        b.door(6, 6, 7, Blocks.SPRUCE_DOOR, Direction.SOUTH, false);
        b.set(10, 1, 12, Blueprint.lit(Blocks.CAMPFIRE));
        b.set(10, 1, 13, Blocks.STONE_BRICKS);
        b.set(9, 1, 11, Blocks.STONE_BRICKS);
        b.set(11, 1, 11, Blocks.STONE_BRICKS);
        b.set(9, 2, 11, Blueprint.slab(Blocks.STONE_BRICK_SLAB, true));
        b.set(11, 2, 11, Blueprint.slab(Blocks.STONE_BRICK_SLAB, true));
        b.air(10, 1, 11);
        flue(b, 10, 12, 2, 14, Blocks.STONE_BRICKS.defaultBlockState());
        if (!furnished) {
            b.air(10, 1, 12);
        }

        Bathroom.shell(
            b,
            Direction.EAST,
            13,
            10,
            10,
            0,
            3,
            Blocks.STONE_BRICKS.defaultBlockState(),
            Blocks.POLISHED_DIORITE.defaultBlockState(),
            Blueprint.slab(Blocks.STONE_BRICK_SLAB, false),
            Blocks.SPRUCE_DOOR,
            false
        );
        if (furnished) {
            Interior f = new Interior(b, "spruce", "white", "light");
            Bathroom.furnish(f, Direction.EAST, 13, 10, 10, 0, 3);
            f.counter(2, 1, 4, Direction.WEST);
            f.sink(2, 1, 5, Direction.WEST);
            f.stove(2, 1, 6, Direction.WEST);
            f.counter(3, 1, 4, Direction.NORTH);
            f.drawers(4, 1, 4, Direction.NORTH);
            f.fridge(5, 1, 4, Direction.NORTH);
            f.upper(2, 3, 4, Direction.WEST, false);
            f.upper(5, 3, 4, Direction.NORTH, true);
            f.onTop(2, 2, 4, "microwave", Direction.WEST);
            f.onTop(4, 2, 4, "cutting_board", Direction.NORTH);
            f.ceilingLight(3, 4, 5);
            f.table(5, 1, 8);
            f.table(6, 1, 8);
            f.chair(5, 1, 7, Direction.NORTH);
            f.chair(6, 1, 7, Direction.NORTH);
            f.chair(5, 1, 9, Direction.SOUTH);
            f.chair(6, 1, 9, Direction.SOUTH);
            f.onTop(5, 2, 8, "plate", Direction.NORTH);
            f.onTop(6, 2, 8, "plate", Direction.NORTH);
            b.set(7, 1, 4, Blocks.BROWN_CARPET);
            f.ceilingLight(5, 4, 8);
            f.sofa(9, 1, 8, Direction.EAST, 3, Direction.NORTH, "brown");
            b.set(10, 1, 9, Blueprint.slab(Blocks.SPRUCE_SLAB, false));
            b.fill(9, 1, 10, 11, 1, 10, Blocks.WHITE_CARPET);
            b.set(9, 1, 9, Blocks.WHITE_CARPET);
            b.set(11, 1, 9, Blocks.WHITE_CARPET);
            b.set(9, 3, 11, Blueprint.candles(Blocks.CANDLE, 2));
            b.set(11, 3, 11, Blueprint.candles(Blocks.CANDLE, 2));
            b.fill(12, 1, 4, 12, 2, 6, Blocks.BOOKSHELF);
            b.set(11, 1, 6, Blocks.POTTED_FERN);
            f.lamp(8, 1, 8, "white");
            f.lamp(12, 1, 8, "white");
            f.ceilingLight(10, 4, 8);
            f.entranceSwitch(7, 1, 3, Direction.SOUTH);
            f.switchAt(8, 2, 4, Direction.SOUTH);
            b.bed(11, 6, 10, Blocks.WHITE_BED, Direction.SOUTH);
            b.bed(12, 6, 10, Blocks.WHITE_BED, Direction.SOUTH);
            f.drawer(10, 6, 10, Direction.SOUTH);
            f.lamp(10, 7, 10, "white");
            f.cabinet(12, 6, 6, Direction.EAST, false);
            f.cabinet(12, 6, 7, Direction.EAST, true);
            b.set(12, 6, 5, Blocks.BOOKSHELF);
            f.drawer(11, 6, 8, Direction.NORTH);
            f.tv(11, 7, 8, Direction.NORTH);
            b.set(12, 6, 8, Blocks.LIGHT_BLUE_CARPET);
            b.fill(11, 6, 9, 12, 6, 9, Blocks.LIGHT_BLUE_CARPET);
            b.set(9, 6, 4, Blocks.POTTED_FLOWERING_AZALEA);
            f.ceilingLight(10, 8, 7);
            f.roomSwitch(8, 6, 5, Direction.EAST);
            b.bed(5, 6, 10, Blocks.LIME_BED, Direction.SOUTH);
            b.bed(7, 6, 10, Blocks.YELLOW_BED, Direction.SOUTH);
            f.drawer(6, 6, 11, Direction.SOUTH);
            f.lamp(6, 7, 11, "lime");
            b.fill(5, 6, 8, 7, 6, 9, Blocks.LIME_CARPET);
            f.ceilingLight(6, 8, 9);
            f.roomSwitch(6, 6, 7, Direction.SOUTH);
            b.set(2, 6, 4, Blocks.POTTED_FLOWERING_AZALEA);
            f.drawer(6, 6, 4, Direction.NORTH);
            f.ceilingLight(5, 8, 5);
            f.switchAt(4, 7, 4, Direction.SOUTH);
            b.set(5, 1, 2, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
            b.set(9, 1, 2, Blocks.POTTED_RED_TULIP);
            b.fill(3, 0, 13, 5, 0, 13, Blocks.STONE_BRICKS);
            f.generator(4, 1, 13, Direction.NORTH);
        }

        return b;
    }

    public static Blueprint mansion(boolean furnished) {
        Blueprint b = new Blueprint(20, 20, 18);
        BlockState wall = Blocks.QUARTZ_BRICKS.defaultBlockState();
        BlockState trim = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState pillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        b.fill(0, 0, 0, 19, 0, 2, Blocks.GRASS_BLOCK);
        b.fill(0, 0, 15, 19, 0, 17, Blocks.GRASS_BLOCK);
        Interior yard = new Interior(b, "dark_oak", "white", "dark");

        for (int x = 0; x <= 19; x++) {
            yard.hedge(x, 1, 17, "oak");
            if (x < 6 || x > 13) {
                yard.hedge(x, 1, 0, "azalea");
            }
        }

        flowers(b, 1, 4, 1, 1, Blocks.POPPY, Blocks.WHITE_TULIP, Blocks.ALLIUM);
        flowers(b, 15, 18, 1, 1, Blocks.ALLIUM, Blocks.WHITE_TULIP, Blocks.POPPY);
        flowers(b, 2, 17, 1, 16, Blocks.LILY_OF_THE_VALLEY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.AZURE_BLUET);
        b.fill(1, 0, 3, 18, 0, 14, Blocks.STONE_BRICKS);
        b.fill(2, 0, 4, 17, 0, 13, Blocks.DARK_OAK_PLANKS);

        for (int x = 7; x <= 12; x++) {
            for (int z = 4; z <= 13; z++) {
                b.set(x, 0, z, (x + z) % 2 == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_BLACKSTONE);
            }
        }

        b.walls(1, 1, 3, 18, 5, 14, wall);
        b.walls(1, 6, 3, 18, 6, 14, trim);
        b.walls(1, 7, 3, 18, 10, 14, wall);

        for (int x : new int[]{1, 6, 13, 18}) {
            b.fill(x, 1, 3, x, 10, 3, pillar);
            b.fill(x, 1, 14, x, 10, 14, pillar);
        }

        for (int z : new int[]{9}) {
            b.fill(1, 1, z, 1, 10, z, pillar);
            b.fill(18, 1, z, 18, 10, z, pillar);
        }

        b.fill(2, 6, 4, 17, 6, 13, Blocks.DARK_OAK_PLANKS);
        b.fill(2, 11, 4, 17, 11, 13, Blocks.DARK_OAK_PLANKS);
        b.hipRoof(0, 19, 2, 15, 10, Blocks.DEEPSLATE_TILE_STAIRS, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, false), null);
        b.fill(6, 0, 0, 13, 0, 2, Blocks.SMOOTH_QUARTZ);

        for (int x : new int[]{6, 8, 11, 13}) {
            b.fill(x, 1, 0, x, 5, 0, pillar);
        }

        b.fill(6, 6, 0, 13, 6, 2, Blocks.SMOOTH_QUARTZ);

        for (int x = 6; x <= 13; x++) {
            b.set(x, 7, 0, Blocks.POLISHED_DEEPSLATE_WALL);
        }

        b.fill(6, 7, 1, 6, 7, 2, Blocks.POLISHED_DEEPSLATE_WALL);
        b.fill(13, 7, 1, 13, 7, 2, Blocks.POLISHED_DEEPSLATE_WALL);
        b.door(9, 1, 3, Blocks.DARK_OAK_DOOR, Direction.NORTH, false);
        b.door(10, 1, 3, Blocks.DARK_OAK_DOOR, Direction.NORTH, true);
        b.set(9, 3, 3, PANE);
        b.set(10, 3, 3, PANE);
        b.door(9, 7, 3, Blocks.DARK_OAK_DOOR, Direction.NORTH, false);
        b.door(10, 7, 3, Blocks.DARK_OAK_DOOR, Direction.NORTH, true);
        b.windowZ(3, 4, 2, 4, 3, PANE);
        b.windowZ(15, 16, 2, 4, 3, PANE);
        b.windowZ(7, 7, 2, 4, 3, PANE);
        b.windowZ(12, 12, 2, 4, 3, PANE);
        b.windowZ(3, 4, 8, 9, 3, PANE);
        b.windowZ(15, 16, 8, 9, 3, PANE);
        b.windowZ(7, 7, 8, 9, 3, PANE);
        b.windowZ(12, 12, 8, 9, 3, PANE);

        for (int x : new int[]{3, 4, 15, 16}) {
            b.set(x, 1, 2, Blueprint.stairsTop(Blocks.QUARTZ_STAIRS, Direction.SOUTH));
        }

        b.windowX(1, 2, 4, 5, 7, PANE);
        b.windowX(18, 2, 4, 5, 7, PANE);
        b.windowX(18, 3, 4, 11, 12, PANE);
        b.windowX(1, 8, 9, 5, 6, PANE);
        b.windowX(1, 8, 9, 11, 12, PANE);
        b.windowX(18, 8, 9, 5, 6, PANE);
        b.windowX(18, 8, 9, 11, 12, PANE);
        b.windowZ(3, 4, 2, 4, 14, PANE);
        b.windowZ(15, 16, 3, 4, 14, PANE);
        b.windowZ(9, 10, 7, 10, 14, PANE);

        for (int y : new int[]{1, 7}) {
            int top = y == 1 ? 5 : 10;
            b.fill(6, y, 4, 6, top, 13, wall);
            b.fill(13, y, 4, 13, top, 13, wall);
            b.fill(2, y, 9, 5, top, 9, wall);
            b.fill(14, y, 9, 17, top, 9, wall);
            b.fill(6, y, 4, 6, y, 13, Blocks.DARK_OAK_PLANKS);
            b.fill(13, y, 4, 13, y, 13, Blocks.DARK_OAK_PLANKS);
            b.fill(2, y, 9, 5, y, 9, Blocks.DARK_OAK_PLANKS);
            b.fill(14, y, 9, 17, y, 9, Blocks.DARK_OAK_PLANKS);
        }

        b.clear(6, 1, 10, 6, 5, 13);
        b.fill(7, 1, 10, 7, 5, 13, wall);
        b.fill(7, 1, 10, 7, 1, 13, Blocks.DARK_OAK_PLANKS);
        b.door(6, 1, 4, Blocks.DARK_OAK_DOOR, Direction.WEST, false);
        b.door(13, 1, 4, Blocks.DARK_OAK_DOOR, Direction.EAST, true);
        b.door(7, 1, 11, Blocks.DARK_OAK_DOOR, Direction.WEST, false);
        b.door(13, 1, 11, Blocks.DARK_OAK_DOOR, Direction.EAST, true);
        b.door(14, 1, 9, Blocks.DARK_OAK_DOOR, Direction.SOUTH, false);
        b.door(6, 7, 5, Blocks.DARK_OAK_DOOR, Direction.WEST, false);
        b.door(13, 7, 5, Blocks.DARK_OAK_DOOR, Direction.EAST, true);
        b.door(6, 7, 12, Blocks.DARK_OAK_DOOR, Direction.WEST, false);
        b.door(13, 7, 12, Blocks.DARK_OAK_DOOR, Direction.EAST, true);
        b.clear(9, 6, 9, 10, 6, 11);
        int[][] steps = new int[][]{{7, 1}, {8, 2}, {9, 3}, {10, 4}, {11, 5}, {12, 6}};

        for (int[] s : steps) {
            int z = s[0];
            int y = s[1];
            b.fill(9, y, z, 10, y, z, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
            if (y > 1) {
                b.fill(9, 1, z, 10, y - 1, z, Blocks.DARK_OAK_PLANKS);
            }
        }

        for (int z = 9; z <= 11; z++) {
            b.set(8, 7, z, Blocks.DARK_OAK_FENCE);
            b.set(11, 7, z, Blocks.DARK_OAK_FENCE);
        }

        b.set(9, 7, 8, Blocks.DARK_OAK_FENCE);
        b.set(10, 7, 8, Blocks.DARK_OAK_FENCE);
        b.fill(9, 1, 4, 10, 1, 6, Blocks.RED_CARPET);
        b.set(4, 1, 9, Blueprint.lit(Blocks.CAMPFIRE));
        b.set(4, 1, 10, trim);
        b.set(3, 1, 8, trim);
        b.set(5, 1, 8, trim);
        b.set(3, 2, 8, Blueprint.slab(Blocks.POLISHED_DEEPSLATE_SLAB, true));
        b.set(5, 2, 8, Blueprint.slab(Blocks.POLISHED_DEEPSLATE_SLAB, true));
        b.air(4, 1, 8);
        flue(b, 4, 9, 2, 17, trim);
        if (!furnished) {
            b.air(4, 1, 9);
        }

        b.fill(2, 6, 10, 5, 6, 13, Blocks.SMOOTH_QUARTZ);
        if (furnished) {
            Interior f = new Interior(b, "dark_oak", "white", "dark");
            b.set(7, 1, 7, Blocks.POTTED_FLOWERING_AZALEA);
            b.set(12, 1, 7, Blocks.POTTED_FLOWERING_AZALEA);
            f.cabinet(12, 1, 13, Direction.SOUTH, true);
            f.ceilingLight(8, 5, 6);
            f.ceilingLight(11, 5, 6);
            b.set(7, 7, 4, Blocks.POTTED_BAMBOO);
            b.set(12, 7, 4, Blocks.POTTED_BAMBOO);
            f.ceilingLight(8, 10, 7);
            f.ceilingLight(11, 10, 7);
            f.switchAt(8, 8, 13, Direction.NORTH);
            f.sofa(3, 1, 6, Direction.EAST, 2, Direction.NORTH, "white");
            b.set(4, 1, 7, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
            f.armchair(2, 1, 7, Direction.WEST, "white");
            f.lamp(2, 1, 6, "white");
            b.fill(2, 1, 4, 5, 1, 5, Blocks.RED_CARPET);
            b.set(3, 1, 7, Blocks.RED_CARPET);
            b.set(5, 1, 7, Blocks.RED_CARPET);
            b.set(2, 1, 8, Blocks.POTTED_FLOWERING_AZALEA);
            b.set(3, 3, 8, Blueprint.candles(Blocks.WHITE_CANDLE, 3));
            b.set(5, 3, 8, Blueprint.candles(Blocks.WHITE_CANDLE, 3));
            f.ceilingLight(4, 5, 6);
            f.roomSwitch(6, 1, 4, Direction.WEST);
            b.fill(2, 1, 10, 2, 3, 13, Blocks.BOOKSHELF);
            b.fill(3, 1, 13, 6, 3, 13, Blocks.BOOKSHELF);
            b.set(4, 1, 11, Blocks.ENCHANTING_TABLE);
            b.set(6, 1, 10, Blocks.CRAFTING_TABLE);
            f.lamp(3, 1, 10, "white");
            f.ceilingLight(5, 5, 12);
            f.roomSwitch(7, 1, 11, Direction.WEST);
            f.table(15, 1, 6);
            f.table(16, 1, 6);
            f.chair(15, 1, 5, Direction.NORTH);
            f.chair(16, 1, 5, Direction.NORTH);
            f.chair(15, 1, 7, Direction.SOUTH);
            f.chair(16, 1, 7, Direction.SOUTH);
            f.onTop(15, 2, 6, "plate", Direction.NORTH);
            f.onTop(16, 2, 6, "plate", Direction.NORTH);
            f.drawer(17, 1, 4, Direction.NORTH);
            f.lamp(17, 2, 4, "white");
            f.ceilingLight(15, 5, 6);
            f.roomSwitch(13, 1, 4, Direction.EAST);
            f.fridge(14, 1, 13, Direction.SOUTH);
            f.counter(15, 1, 13, Direction.SOUTH);
            f.sink(16, 1, 13, Direction.SOUTH);
            f.counter(17, 1, 13, Direction.SOUTH);
            f.drawers(17, 1, 12, Direction.EAST);
            f.counter(17, 1, 11, Direction.EAST);
            f.stove(17, 1, 10, Direction.EAST);
            f.upper(14, 3, 13, Direction.SOUTH, false);
            f.upper(17, 3, 13, Direction.SOUTH, true);
            f.onTop(15, 2, 13, "microwave", Direction.SOUTH);
            f.onTop(17, 2, 11, "toaster", Direction.EAST);
            f.onTop(17, 2, 13, "cutting_board", Direction.SOUTH);
            f.ceilingLight(15, 5, 12);
            f.roomSwitch(13, 1, 11, Direction.EAST);
            b.bed(3, 7, 5, Blocks.RED_BED, Direction.WEST);
            b.bed(3, 7, 6, Blocks.RED_BED, Direction.WEST);
            f.drawer(2, 7, 4, Direction.WEST);
            f.lamp(2, 8, 4, "red");
            f.drawer(2, 7, 7, Direction.WEST);
            f.lamp(2, 8, 7, "red");
            f.cabinet(2, 7, 8, Direction.SOUTH, false);
            f.cabinet(3, 7, 8, Direction.SOUTH, true);
            f.drawer(5, 7, 6, Direction.EAST);
            f.tv(5, 8, 6, Direction.EAST);
            b.fill(4, 7, 5, 4, 7, 7, Blocks.WHITE_CARPET);
            b.set(5, 7, 5, Blocks.WHITE_CARPET);
            b.set(5, 7, 7, Blocks.WHITE_CARPET);
            b.set(5, 7, 4, Blocks.POTTED_ORANGE_TULIP);
            f.fan(4, 10, 6);
            f.roomSwitch(6, 7, 5, Direction.WEST);
            f.bath(2, 7, 12, Direction.SOUTH);
            b.fill(3, 7, 12, 3, 7, 13, Blocks.LIGHT_BLUE_CARPET);
            f.basin(4, 7, 13, Direction.SOUTH);
            f.toilet(5, 7, 13, Direction.SOUTH);
            b.set(5, 7, 10, Blocks.POTTED_FERN);
            b.set(2, 7, 10, Blocks.POTTED_BLUE_ORCHID);
            f.ceilingLight(4, 10, 11);
            f.roomSwitch(6, 7, 12, Direction.WEST);
            b.bed(16, 7, 5, Blocks.BLUE_BED, Direction.EAST);
            b.bed(16, 7, 6, Blocks.BLUE_BED, Direction.EAST);
            f.drawer(17, 7, 4, Direction.EAST);
            f.lamp(17, 8, 4, "light_blue");
            f.drawer(17, 7, 7, Direction.EAST);
            f.lamp(17, 8, 7, "light_blue");
            f.cabinet(14, 7, 8, Direction.SOUTH, false);
            b.fill(14, 7, 6, 15, 7, 7, Blocks.LIGHT_BLUE_CARPET);
            f.fan(15, 10, 6);
            f.roomSwitch(13, 7, 5, Direction.EAST);
            b.fill(14, 7, 13, 17, 9, 13, Blocks.BOOKSHELF);
            f.desk(16, 7, 12, Direction.SOUTH);
            f.desk(17, 7, 12, Direction.SOUTH);
            f.computer(16, 8, 12, Direction.SOUTH);
            f.lamp(17, 8, 12, "black");
            f.chair(16, 7, 11, Direction.NORTH);
            f.cabinet(17, 7, 10, Direction.EAST, false);
            b.set(14, 7, 10, Blocks.CARTOGRAPHY_TABLE);
            b.set(17, 7, 11, Blocks.POTTED_CACTUS);
            f.ceilingLight(15, 10, 11);
            f.roomSwitch(13, 7, 12, Direction.EAST);
            f.generator(2, 1, 15, Direction.NORTH);
            f.entranceSwitch(9, 1, 3, Direction.SOUTH);
        }

        return b;
    }

    public static Blueprint villa(boolean furnished) {
        Blueprint b = new Blueprint(24, 12, 24);
        BlockState white = Blocks.WHITE_CONCRETE.defaultBlockState();
        BlockState glass = Blocks.GLASS.defaultBlockState();
        b.fill(0, 0, 0, 14, 0, 5, Blocks.GRASS_BLOCK);
        b.fill(6, 0, 0, 7, 0, 5, Blocks.POLISHED_ANDESITE);
        Interior yard = new Interior(b, "dark_oak", "white", "dark");

        for (int x = 0; x <= 14; x++) {
            if (x < 5 || x > 8) {
                yard.hedge(x, 1, 0, "azalea");
            }
        }

        for (int z : new int[]{1, 3, 5}) {
            b.set(4, 0, z, Blocks.SEA_LANTERN);
            b.set(9, 0, z, Blocks.SEA_LANTERN);
        }

        for (int[] t : new int[][]{{2, 3}, {12, 3}}) {
            b.fill(t[0], 1, t[1], t[0], 5, t[1], Blocks.BIRCH_LOG);
            b.crown(t[0], 3, t[1], 1, Blocks.BIRCH_LEAVES, true);
            b.crown(t[0], 4, t[1], 2, Blocks.BIRCH_LEAVES, true);
            b.crown(t[0], 5, t[1], 2, Blocks.BIRCH_LEAVES, true);
            b.crown(t[0], 6, t[1], 1, Blocks.BIRCH_LEAVES, false);
            b.crown(t[0], 7, t[1], 1, Blocks.BIRCH_LEAVES, true);
        }

        b.fill(15, 0, 0, 23, 0, 20, Blocks.SPRUCE_PLANKS);
        b.fill(15, -2, 1, 22, -1, 6, white);
        b.fill(16, -2, 2, 21, -2, 5, Blocks.LIGHT_BLUE_CONCRETE);
        b.fill(16, -1, 2, 21, 0, 5, Blocks.WATER);
        b.walls(15, 0, 1, 22, 0, 6, Blocks.SMOOTH_QUARTZ.defaultBlockState());

        for (int x : new int[]{17, 20}) {
            b.set(x, -1, 1, Blocks.SEA_LANTERN);
            b.set(x, -1, 6, Blocks.SEA_LANTERN);
        }

        b.set(15, -1, 3, Blocks.SEA_LANTERN);
        b.set(22, -1, 4, Blocks.SEA_LANTERN);
        b.fill(1, 0, 6, 14, 0, 19, Blocks.SMOOTH_QUARTZ);
        b.walls(1, 1, 6, 14, 4, 19, white);
        b.fill(1, 1, 7, 1, 4, 18, Blocks.SPRUCE_PLANKS);
        b.fill(2, 1, 6, 4, 4, 6, glass);
        b.fill(9, 1, 6, 13, 4, 6, glass);
        b.door(6, 1, 6, Blocks.DARK_OAK_DOOR, Direction.NORTH, false);
        b.door(7, 1, 6, Blocks.DARK_OAK_DOOR, Direction.NORTH, true);
        b.fill(6, 3, 6, 7, 4, 6, glass);
        b.fill(14, 1, 8, 14, 4, 12, glass);
        b.door(14, 1, 10, Blocks.DARK_OAK_DOOR, Direction.EAST, false);
        b.windowX(1, 2, 3, 11, 12, glass);
        b.windowX(1, 2, 3, 15, 16, glass);
        b.fill(1, 5, 6, 14, 5, 19, white);
        b.fill(15, 5, 8, 21, 5, 19, white);

        for (int x = 1; x <= 14; x++) {
            b.set(x, 6, 6, PANE);
        }

        for (int z = 7; z <= 19; z++) {
            b.set(1, 6, z, PANE);
        }

        for (int x = 2; x <= 5; x++) {
            b.set(x, 6, 19, PANE);
        }

        for (int x = 2; x <= 5; x++) {
            for (int z = 7; z <= 18; z++) {
                if ((x + z) % 4 == 0) {
                    b.set(x, 6, z, Blocks.POTTED_FERN);
                }
            }
        }

        for (int z : new int[]{13, 19}) {
            b.fill(21, 1, z, 21, 4, z, white);
        }

        b.fill(17, 1, 8, 17, 4, 8, white);
        b.walls(6, 6, 8, 21, 9, 19, white);
        b.fill(6, 10, 8, 21, 10, 19, white);
        b.fill(7, 7, 8, 13, 8, 8, glass);
        b.fill(15, 6, 8, 20, 9, 8, glass);
        b.fill(21, 6, 9, 21, 9, 13, glass);
        b.fill(21, 7, 14, 21, 8, 17, glass);
        b.fill(6, 7, 9, 6, 8, 13, glass);
        b.fill(10, 7, 19, 13, 8, 19, glass);
        b.fill(7, 7, 19, 8, 8, 19, glass);

        for (int x = 6; x <= 21; x++) {
            b.set(x, 10, 8, Blocks.POLISHED_DEEPSLATE);
            b.set(x, 10, 19, Blocks.POLISHED_DEEPSLATE);
        }

        for (int z = 8; z <= 19; z++) {
            b.set(6, 10, z, Blocks.POLISHED_DEEPSLATE);
            b.set(21, 10, z, Blocks.POLISHED_DEEPSLATE);
        }

        for (int x = 8; x <= 12; x++) {
            for (int z = 10; z <= 17; z += 2) {
                b.set(x, 11, z, Blocks.DAYLIGHT_DETECTOR);
            }
        }

        int[][] steps = new int[][]{{12, 1}, {11, 2}, {10, 3}, {9, 4}};

        for (int[] s : steps) {
            int x = s[0];
            int y = s[1];
            b.fill(x, y, 17, x, y, 18, Blueprint.stairs(Blocks.QUARTZ_STAIRS, Direction.WEST));
            if (y > 1) {
                b.fill(x, 1, 17, x, y - 1, 18, Blocks.SMOOTH_QUARTZ);
            }
        }

        b.clear(9, 5, 17, 12, 5, 18);
        b.fill(8, 5, 17, 8, 5, 18, Blueprint.stairs(Blocks.QUARTZ_STAIRS, Direction.WEST));

        for (int x = 9; x <= 12; x++) {
            b.set(x, 6, 16, PANE);
        }

        b.fill(14, 6, 9, 14, 9, 18, white);
        b.fill(7, 6, 14, 13, 9, 14, white);
        b.door(14, 6, 15, Blocks.BIRCH_DOOR, Direction.EAST, false);
        b.door(13, 6, 14, Blocks.BIRCH_DOOR, Direction.NORTH, false);
        b.fill(15, 0, 21, 23, 0, 23, Blocks.SPRUCE_PLANKS);
        Bathroom.shell(
            b,
            Direction.SOUTH,
            19,
            19,
            20,
            5,
            3,
            white,
            Blocks.POLISHED_DIORITE.defaultBlockState(),
            Blueprint.slab(Blocks.SMOOTH_QUARTZ_SLAB, false),
            Blocks.BIRCH_DOOR,
            true
        );
        if (furnished) {
            Interior f = new Interior(b, "dark_oak", "white", "dark");
            Bathroom.furnish(f, Direction.SOUTH, 19, 19, 20, 5, 3);
            f.drawer(2, 1, 8, Direction.WEST);
            f.drawer(2, 1, 9, Direction.WEST);
            f.drawer(2, 1, 10, Direction.WEST);
            f.tv(2, 2, 9, Direction.WEST);
            f.lamp(2, 2, 8, "black");
            f.lamp(2, 2, 10, "black");
            b.set(3, 1, 9, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
            b.set(3, 1, 8, Blocks.GRAY_CARPET);
            b.set(3, 1, 10, Blocks.GRAY_CARPET);
            f.sofa(4, 1, 8, Direction.SOUTH, 3, Direction.EAST, "gray");
            b.set(2, 1, 7, Blocks.POTTED_BAMBOO);
            b.set(2, 1, 11, Blocks.POTTED_FERN);
            f.fan(4, 4, 9);
            f.entranceSwitch(6, 1, 6, Direction.SOUTH);
            f.switchAt(8, 2, 7, Direction.SOUTH);

            for (int x = 10; x <= 11; x++) {
                for (int z = 12; z <= 13; z++) {
                    f.table(x, 1, z);
                }
            }

            f.chair(9, 1, 12, Direction.WEST);
            f.chair(9, 1, 13, Direction.WEST);
            f.chair(12, 1, 12, Direction.EAST);
            f.chair(12, 1, 13, Direction.EAST);
            f.onTop(10, 2, 12, "plate", Direction.NORTH);
            f.onTop(11, 2, 13, "plate", Direction.NORTH);
            f.ceilingLight(10, 4, 12);
            f.ceilingLight(11, 4, 9);
            b.set(13, 1, 7, Blocks.POTTED_FLOWERING_AZALEA);
            f.fridge(2, 1, 18, Direction.SOUTH);
            f.counter(3, 1, 18, Direction.SOUTH);
            f.sink(4, 1, 18, Direction.SOUTH);
            f.counter(5, 1, 18, Direction.SOUTH);
            f.stove(6, 1, 18, Direction.SOUTH);
            f.drawers(7, 1, 18, Direction.SOUTH);
            f.counter(8, 1, 18, Direction.SOUTH);
            f.upper(2, 3, 18, Direction.SOUTH, false);
            f.upper(3, 3, 18, Direction.SOUTH, false);
            f.upper(4, 3, 18, Direction.SOUTH, true);
            f.upper(5, 3, 18, Direction.SOUTH, true);
            f.upper(7, 3, 18, Direction.SOUTH, false);
            f.upper(8, 3, 18, Direction.SOUTH, true);
            f.onTop(3, 2, 18, "microwave", Direction.SOUTH);
            f.onTop(8, 2, 18, "toaster", Direction.SOUTH);
            f.onTop(5, 2, 18, "storage_jar", Direction.SOUTH);
            f.counter(4, 1, 15, Direction.NORTH);
            f.counter(5, 1, 15, Direction.NORTH);
            f.counter(6, 1, 15, Direction.NORTH);
            f.onTop(5, 2, 15, "cutting_board", Direction.NORTH);
            f.stool(4, 1, 14, "white");
            f.stool(6, 1, 14, "white");
            f.cabinet(2, 1, 16, Direction.WEST, false);
            f.ceilingLight(5, 4, 15);
            f.ceilingLight(4, 4, 17);
            f.switchAt(2, 2, 17, Direction.EAST);
            b.bed(8, 6, 11, Blocks.CYAN_BED, Direction.WEST);
            b.bed(8, 6, 12, Blocks.CYAN_BED, Direction.WEST);
            f.drawer(7, 6, 10, Direction.WEST);
            f.lamp(7, 7, 10, "cyan");
            f.drawer(7, 6, 13, Direction.WEST);
            f.lamp(7, 7, 13, "cyan");
            f.desk(13, 6, 9, Direction.EAST);
            f.computer(13, 7, 9, Direction.EAST);
            f.chair(12, 6, 9, Direction.WEST);
            f.cabinet(10, 6, 13, Direction.SOUTH, false);
            b.fill(9, 6, 11, 11, 6, 12, Blocks.LIGHT_GRAY_CARPET);
            f.ceilingLight(10, 9, 11);
            f.roomSwitch(13, 6, 14, Direction.NORTH);
            b.set(7, 6, 18, Blocks.POTTED_FLOWERING_AZALEA);
            b.set(7, 6, 15, Blocks.POTTED_BAMBOO);
            f.ceilingLight(10, 9, 15);
            f.switchAt(7, 7, 16, Direction.EAST);
            b.bed(17, 6, 17, Blocks.WHITE_BED, Direction.SOUTH);
            b.bed(18, 6, 17, Blocks.WHITE_BED, Direction.SOUTH);
            f.drawer(16, 6, 18, Direction.SOUTH);
            f.lamp(16, 7, 18, "white");
            f.drawer(19, 6, 18, Direction.SOUTH);
            f.lamp(19, 7, 18, "white");
            b.fill(16, 6, 15, 19, 6, 16, Blocks.WHITE_CARPET);
            f.drawer(17, 6, 14, Direction.NORTH);
            f.drawer(18, 6, 14, Direction.NORTH);
            f.tv(18, 7, 14, Direction.NORTH);
            f.cabinet(15, 6, 13, Direction.WEST, false);
            f.cabinet(15, 6, 14, Direction.WEST, true);
            f.sofa(15, 6, 10, Direction.SOUTH, 2, Direction.WEST, "white");
            b.set(17, 6, 9, Blocks.POTTED_BAMBOO);
            f.armchair(20, 6, 10, Direction.EAST, "white");
            f.armchair(20, 6, 11, Direction.EAST, "white");
            b.fill(19, 6, 10, 19, 6, 11, Blocks.WHITE_CARPET);
            b.set(20, 6, 12, Blocks.POTTED_BAMBOO);
            f.fan(18, 9, 16);
            f.ceilingLight(17, 9, 11);
            f.roomSwitch(14, 6, 15, Direction.EAST);

            for (int x : new int[]{20, 22}) {
                b.set(x, 1, 10, Blueprint.stairs(Blocks.QUARTZ_STAIRS, Direction.SOUTH));
                b.fill(x, 1, 8, x, 1, 9, Blueprint.slab(Blocks.SMOOTH_QUARTZ_SLAB, false));
            }

            Interior terrace = new Interior(b, "spruce", "white", "dark");

            for (int x = 17; x <= 18; x++) {
                for (int z = 14; z <= 15; z++) {
                    terrace.table(x, 1, z);
                }
            }

            terrace.chair(16, 1, 14, Direction.WEST);
            terrace.chair(16, 1, 15, Direction.WEST);
            terrace.chair(19, 1, 14, Direction.EAST);
            terrace.chair(19, 1, 15, Direction.EAST);
            f.grill(22, 1, 11, Direction.EAST, "black");
            f.cooler(22, 1, 12, Direction.EAST, "light_blue");
            b.set(22, 1, 13, Blueprint.facing(Blocks.BARREL, Direction.UP));
            b.set(23, 1, 0, Blocks.POTTED_BAMBOO);
            f.generator(23, 1, 19, Direction.EAST);
        }

        return b;
    }
}

package com.mavmavcat.domkredit.house;

import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class MoreHouses {
    private MoreHouses() {
    }

    public static Blueprint japanese(boolean furnished) {
        Blueprint b = new Blueprint(15, 12, 16);
        b.fill(0, 0, 0, 14, 0, 14, Blocks.MOSS_BLOCK);
        b.fill(6, 0, 0, 8, 0, 3, Blocks.GRAVEL);
        b.fill(0, 0, 0, 5, 0, 0, Blocks.MOSSY_COBBLESTONE);
        b.fill(1, 0, 1, 4, 0, 1, Blocks.WATER);
        b.set(2, 1, 1, Blocks.LILY_PAD);
        b.set(4, 1, 1, Blocks.LILY_PAD);

        for (int x = 0; x <= 5; x++) {
            b.set(x, 0, 2, Blocks.MOSSY_COBBLESTONE);
        }

        b.set(0, 0, 0, Blocks.MOSSY_COBBLESTONE);
        b.set(0, 0, 1, Blocks.MOSSY_COBBLESTONE);
        b.set(5, 0, 0, Blocks.MOSSY_COBBLESTONE);
        b.set(5, 0, 1, Blocks.MOSSY_COBBLESTONE);
        b.fill(12, 1, 1, 12, 4, 1, Blocks.CHERRY_LOG);
        b.crown(12, 3, 1, 1, Blocks.CHERRY_LEAVES, true);

        for (int x = 10; x <= 14; x++) {
            for (int z = 0; z <= 2; z++) {
                boolean farCorner = (x == 10 || x == 14) && z != 1;
                if (!farCorner && !b.has(x, 4, z)) {
                    b.set(x, 4, z, Blueprint.leaves(Blocks.CHERRY_LEAVES));
                }
            }
        }

        b.crown(12, 5, 1, 1, Blocks.CHERRY_LEAVES, false);
        b.set(11, 6, 1, Blueprint.leaves(Blocks.CHERRY_LEAVES));
        b.set(12, 6, 1, Blueprint.leaves(Blocks.CHERRY_LEAVES));
        b.set(13, 6, 1, Blueprint.leaves(Blocks.CHERRY_LEAVES));
        b.set(11, 1, 0, Blocks.PINK_PETALS);
        b.set(13, 1, 2, Blocks.PINK_PETALS);
        b.set(14, 1, 0, Blocks.PINK_PETALS);
        b.fill(2, 0, 4, 12, 0, 12, Blocks.POLISHED_ANDESITE);
        b.fill(2, 1, 4, 12, 1, 12, Blocks.CHERRY_PLANKS);
        b.fill(4, 1, 6, 10, 1, 10, Blocks.BAMBOO_MOSAIC);
        b.fill(6, 1, 3, 8, 1, 3, Blueprint.slab(Blocks.STONE_BRICK_SLAB, false));

        for (int z : new int[]{6, 10}) {
            b.set(1, 1, z, Blueprint.slab(Blocks.STONE_BRICK_SLAB, false));
            b.set(13, 1, z, Blueprint.slab(Blocks.STONE_BRICK_SLAB, false));
        }

        b.set(7, 1, 13, Blueprint.slab(Blocks.STONE_BRICK_SLAB, false));
        BlockState frame = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState shoji = Blocks.WHITE_STAINED_GLASS_PANE.defaultBlockState();

        for (int x = 3; x <= 11; x++) {
            for (int z = 5; z <= 11; z++) {
                boolean edgeX = x == 3 || x == 11;
                boolean edgeZ = z == 5 || z == 11;
                if (edgeX || edgeZ) {
                    boolean post = edgeX && z % 2 == 1 || edgeZ && x % 2 == 1;
                    if (post) {
                        b.fill(x, 2, z, x, 4, z, frame);
                    } else {
                        b.set(x, 2, z, Blueprint.log(Blocks.STRIPPED_BIRCH_LOG, edgeZ ? Axis.X : Axis.Z));
                        b.set(x, 3, z, shoji);
                        b.set(x, 4, z, shoji);
                    }

                    b.set(x, 5, z, Blocks.DARK_OAK_PLANKS);
                    b.set(x, 6, z, Blocks.DARK_OAK_PLANKS);
                }
            }
        }

        b.door(7, 2, 5, Blocks.CHERRY_DOOR, Direction.NORTH, false);
        b.hipRoof(1, 13, 3, 13, 5, Blocks.DEEPSLATE_TILE_STAIRS, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, false), null);

        for (int[] c : new int[][]{{2, 4}, {12, 4}, {2, 12}, {12, 12}}) {
            b.fill(c[0], 2, c[1], c[0], 5, c[1], Blocks.DARK_OAK_LOG);
        }

        b.set(2, 2, 7, Blocks.POTTED_BAMBOO);
        b.set(12, 2, 7, Blocks.POTTED_BAMBOO);

        for (int x = 3; x <= 11; x++) {
            for (int z = 5; z <= 11; z++) {
                if (!b.has(x, 7, z)) {
                    b.set(x, 7, z, Blocks.DARK_OAK_PLANKS);
                }
            }
        }

        Bathroom.shell(
            b,
            Direction.SOUTH,
            11,
            7,
            8,
            1,
            3,
            Blocks.BIRCH_PLANKS.defaultBlockState(),
            Blocks.POLISHED_DIORITE.defaultBlockState(),
            Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, false),
            Blocks.CHERRY_DOOR,
            false
        );
        b.set(4, 1, 13, Blueprint.slab(Blocks.STONE_BRICK_SLAB, false));
        b.set(11, 1, 13, Blueprint.slab(Blocks.STONE_BRICK_SLAB, false));
        if (furnished) {
            Interior f = new Interior(b, "cherry", "cherry", "light");
            Bathroom.furnish(f, Direction.SOUTH, 11, 7, 8, 1, 3);
            b.set(7, 2, 8, Blueprint.trapdoor(Blocks.DARK_OAK_TRAPDOOR, Direction.NORTH, false, false));
            b.set(6, 2, 8, Blocks.RED_CARPET);
            b.set(8, 2, 8, Blocks.RED_CARPET);
            b.set(7, 2, 7, Blocks.RED_CARPET);
            b.bed(4, 2, 9, Blocks.WHITE_BED, Direction.SOUTH);
            b.bed(5, 2, 9, Blocks.WHITE_BED, Direction.SOUTH);
            b.set(6, 2, 10, Blueprint.candles(Blocks.WHITE_CANDLE, 1));
            b.set(10, 2, 10, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
            b.set(9, 2, 10, Blocks.POTTED_CHERRY_SAPLING);
            f.counter(10, 2, 6, Direction.EAST);
            b.set(10, 2, 7, Blueprint.facing(Blocks.SMOKER, Direction.WEST));
            f.sink(10, 2, 8, Direction.EAST);
            f.fridge(10, 2, 9, Direction.EAST);
            f.onTop(10, 3, 6, "cutting_board", Direction.EAST);
            f.cabinet(4, 2, 6, Direction.WEST, false);
            b.set(4, 2, 7, Blocks.CRAFTING_TABLE);
            b.set(4, 3, 6, Blocks.POTTED_AZALEA);
            f.generator(13, 1, 13, Direction.SOUTH);
            f.ceilingLight(5, 6, 8);
            f.ceilingLight(9, 6, 8);
            f.entranceSwitch(7, 2, 5, Direction.SOUTH);
        }

        return b;
    }

    public static Blueprint chalet(boolean furnished) {
        Blueprint b = new Blueprint(19, 17, 17);
        BlockState spruce = Blocks.SPRUCE_PLANKS.defaultBlockState();
        b.fill(0, 0, 0, 16, 0, 3, Blocks.GRASS_BLOCK);
        b.fill(7, 0, 0, 9, 0, 3, Blocks.STONE_BRICKS);
        b.fill(11, 0, 0, 14, 0, 2, Blocks.SPRUCE_PLANKS);
        b.fill(12, 0, 1, 13, 0, 1, Blocks.WATER);

        for (int[] t : new int[][]{{1, 1}, {15, 1}}) {
            b.fill(t[0], 1, t[1], t[0], 5, t[1], Blocks.SPRUCE_LOG);
            b.crown(t[0], 2, t[1], 1, Blocks.SPRUCE_LEAVES, false);
            b.crown(t[0], 3, t[1], 1, Blocks.SPRUCE_LEAVES, true);
            b.crown(t[0], 4, t[1], 1, Blocks.SPRUCE_LEAVES, false);
            b.crown(t[0], 5, t[1], 1, Blocks.SPRUCE_LEAVES, true);
            b.set(t[0], 6, t[1], Blueprint.leaves(Blocks.SPRUCE_LEAVES));
            b.set(t[0], 7, t[1], Blueprint.leaves(Blocks.SPRUCE_LEAVES));
        }

        b.fill(2, 0, 4, 14, 0, 14, Blocks.STONE_BRICKS);
        b.fill(3, 0, 5, 13, 0, 13, Blocks.SPRUCE_PLANKS);
        b.walls(2, 1, 4, 14, 4, 14, Blocks.COBBLESTONE);

        for (int x = 2; x <= 14; x++) {
            for (int z = 4; z <= 14; z++) {
                if ((x == 2 || x == 14 || z == 4 || z == 14) && (x + z) % 4 == 0) {
                    b.set(x, 2, z, Blocks.MOSSY_COBBLESTONE);
                }
            }
        }

        b.walls(2, 5, 4, 14, 5, 14, Blocks.STRIPPED_SPRUCE_LOG);
        b.walls(2, 6, 4, 14, 8, 14, spruce);

        for (int[] c : new int[][]{{2, 4}, {14, 4}, {2, 14}, {14, 14}}) {
            b.fill(c[0], 1, c[1], c[0], 8, c[1], Blocks.SPRUCE_LOG);
        }

        b.gableRoofZ(1, 15, 2, 15, 8, Blocks.SPRUCE_STAIRS, Blueprint.slab(Blocks.SPRUCE_SLAB, false), spruce, 4, 14, 2, 14);

        for (int y = 6; y <= 13; y++) {
            for (int x = 3; x <= 13; x++) {
                int half = 14 - y;
                if (Math.abs(x - 8) <= half - 1 && y >= 6) {
                    b.set(x, y, 4, Blocks.GLASS);
                }
            }
        }

        for (int y = 6; y <= 14; y++) {
            b.set(8, y, 4, Blocks.SPRUCE_LOG);
        }

        b.fill(3, 5, 2, 13, 5, 3, Blueprint.slab(Blocks.SPRUCE_SLAB, false));

        for (int x : new int[]{3, 13}) {
            b.fill(x, 1, 2, x, 4, 2, Blocks.SPRUCE_LOG);
        }

        b.fill(3, 4, 2, 13, 4, 2, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.X));
        b.door(8, 1, 4, Blocks.SPRUCE_DOOR, Direction.NORTH, false);
        b.windowZ(4, 5, 2, 3, 4, Blocks.GLASS_PANE.defaultBlockState());
        b.windowZ(11, 12, 2, 3, 4, Blocks.GLASS_PANE.defaultBlockState());
        b.windowX(14, 2, 3, 6, 7, Blocks.GLASS_PANE.defaultBlockState());
        b.windowX(2, 2, 3, 11, 12, Blocks.GLASS_PANE.defaultBlockState());
        b.windowX(2, 6, 7, 11, 12, Blocks.GLASS_PANE.defaultBlockState());
        b.windowX(14, 6, 7, 11, 12, Blocks.GLASS_PANE.defaultBlockState());
        b.windowZ(6, 7, 2, 3, 14, Blocks.GLASS_PANE.defaultBlockState());
        b.windowZ(10, 11, 6, 7, 14, Blocks.GLASS_PANE.defaultBlockState());
        b.fill(3, 5, 10, 13, 5, 13, Blocks.SPRUCE_PLANKS);
        int[][] steps = new int[][]{{6, 1}, {7, 2}, {8, 3}, {9, 4}};

        for (int[] s : steps) {
            b.fill(12, s[1], s[0], 13, s[1], s[0], Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
            if (s[1] > 1) {
                b.fill(12, 1, s[0], 13, s[1] - 1, s[0], Blocks.SPRUCE_PLANKS);
            }
        }

        b.fill(12, 5, 10, 13, 5, 10, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));

        for (int x = 3; x <= 11; x++) {
            b.set(x, 6, 10, Blocks.SPRUCE_FENCE);
        }

        b.fill(6, 1, 11, 6, 4, 13, Blocks.STRIPPED_SPRUCE_LOG);
        b.door(6, 1, 12, Blocks.SPRUCE_DOOR, Direction.WEST, false);
        b.set(2, 1, 7, Blueprint.lit(Blocks.CAMPFIRE));
        b.set(1, 1, 7, Blocks.COBBLESTONE);
        b.set(3, 1, 6, Blocks.STONE_BRICKS);
        b.set(3, 1, 8, Blocks.STONE_BRICKS);
        b.set(3, 2, 6, Blueprint.stairsTop(Blocks.STONE_BRICK_STAIRS, Direction.WEST));
        b.set(3, 2, 8, Blueprint.stairsTop(Blocks.STONE_BRICK_STAIRS, Direction.WEST));
        Houses.flue(b, 2, 7, 2, 16, Blocks.STONE_BRICKS.defaultBlockState());
        if (!furnished) {
            b.air(2, 1, 7);
        }

        for (int x = 3; x <= 13; x++) {
            if (!b.has(x, 5, 6)) {
                b.set(x, 5, 6, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.X));
            }
        }

        Bathroom.shell(
            b,
            Direction.EAST,
            14,
            10,
            11,
            0,
            3,
            Blocks.COBBLESTONE.defaultBlockState(),
            Blocks.POLISHED_DIORITE.defaultBlockState(),
            Blueprint.slab(Blocks.COBBLESTONE_SLAB, false),
            Blocks.SPRUCE_DOOR,
            false
        );
        if (furnished) {
            Interior f = new Interior(b, "spruce", "spruce", "dark");
            Bathroom.furnish(f, Direction.EAST, 14, 10, 11, 0, 3);
            f.sofa(6, 1, 6, Direction.SOUTH, 3, Direction.EAST, "brown");
            b.set(5, 1, 7, Blueprint.slab(Blocks.SPRUCE_SLAB, false));
            b.fill(4, 1, 6, 4, 1, 8, Blocks.WHITE_CARPET);
            b.set(5, 1, 6, Blocks.WHITE_CARPET);
            b.set(5, 1, 8, Blocks.WHITE_CARPET);
            b.set(4, 1, 5, Blocks.POTTED_SPRUCE_SAPLING);
            f.lamp(6, 1, 5, "brown");
            f.ceilingLight(5, 4, 6);
            f.ceilingLight(9, 4, 6);
            b.set(3, 3, 6, Blueprint.candles(Blocks.CANDLE, 3));
            b.set(3, 3, 8, Blueprint.candles(Blocks.CANDLE, 3));
            f.sink(7, 1, 13, Direction.SOUTH);
            f.counter(8, 1, 13, Direction.SOUTH);
            f.stove(9, 1, 13, Direction.SOUTH);
            f.drawers(10, 1, 13, Direction.SOUTH);
            f.fridge(11, 1, 13, Direction.SOUTH);
            f.upper(8, 3, 13, Direction.SOUTH, false);
            f.upper(10, 3, 13, Direction.SOUTH, true);
            f.upper(11, 3, 13, Direction.SOUTH, true);
            f.onTop(8, 2, 13, "microwave", Direction.SOUTH);
            f.onTop(10, 2, 13, "cutting_board", Direction.SOUTH);
            b.set(13, 1, 13, Blocks.CRAFTING_TABLE);

            for (int x = 8; x <= 10; x++) {
                f.table(x, 1, 10);
                f.chair(x, 1, 9, Direction.NORTH);
                f.chair(x, 1, 11, Direction.SOUTH);
            }

            f.onTop(9, 2, 10, "plate", Direction.NORTH);
            f.ceilingLight(9, 4, 10);
            f.ceilingLight(9, 4, 12);
            f.switchAt(7, 2, 11, Direction.EAST);
            b.fill(3, 1, 11, 5, 1, 11, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
            b.set(4, 1, 13, Blueprint.waterCauldron());
            b.set(3, 1, 13, Blueprint.facing(Blocks.BARREL, Direction.UP));
            f.ceilingLight(4, 4, 12);
            f.roomSwitch(6, 1, 12, Direction.WEST);
            b.bed(5, 6, 12, Blocks.RED_BED, Direction.SOUTH);
            b.bed(6, 6, 12, Blocks.RED_BED, Direction.SOUTH);
            f.drawer(4, 6, 13, Direction.SOUTH);
            f.lamp(4, 7, 13, "red");
            f.cabinet(9, 6, 13, Direction.SOUTH, false);
            f.cabinet(10, 6, 13, Direction.SOUTH, true);
            b.set(11, 6, 13, Blocks.BOOKSHELF);
            b.fill(5, 6, 11, 8, 6, 11, Blocks.BROWN_CARPET);
            f.drawer(7, 6, 13, Direction.SOUTH);
            f.lamp(7, 7, 13, "red");
            f.switchAt(13, 7, 13, Direction.NORTH);
            f.generator(15, 1, 7, Direction.WEST);
            f.entranceSwitch(8, 1, 4, Direction.SOUTH);
        }

        return b;
    }
}

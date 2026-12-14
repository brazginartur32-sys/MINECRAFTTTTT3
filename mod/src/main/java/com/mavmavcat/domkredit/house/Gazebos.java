package com.mavmavcat.domkredit.house;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class Gazebos {
    private Gazebos() {
    }

    private static void flowerRing(Blueprint b, int x1, int z1, int x2, int z2, Block... kinds) {
        int i = 0;

        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                if ((x == x1 || x == x2 || z == z1 || z == z2) && !b.has(x, 1, z)) {
                    b.set(x, 1, z, kinds[i++ % kinds.length]);
                }
            }
        }
    }

    public static Blueprint firePit(boolean unused) {
        Blueprint b = new Blueprint(7, 6, 7);
        b.fill(0, 0, 0, 6, 0, 6, Blocks.GRASS_BLOCK);
        b.fill(1, 0, 1, 5, 0, 5, Blocks.COBBLESTONE);
        b.set(3, 0, 3, Blocks.MOSSY_COBBLESTONE);

        for (int[] p : new int[][]{{1, 1}, {5, 1}, {1, 5}, {5, 5}}) {
            b.fill(p[0], 1, p[1], p[0], 3, p[1], Blocks.OAK_LOG);
        }

        b.fill(0, 4, 0, 6, 4, 6, Blueprint.slab(Blocks.OAK_SLAB, false));
        b.fill(2, 4, 2, 4, 4, 4, Blueprint.slab(Blocks.OAK_SLAB, false));
        b.air(3, 4, 3);
        b.set(3, 1, 3, Blueprint.lit(Blocks.CAMPFIRE));
        b.set(2, 1, 1, Blueprint.stairs(Blocks.OAK_STAIRS, Direction.NORTH));
        b.set(4, 1, 1, Blueprint.stairs(Blocks.OAK_STAIRS, Direction.NORTH));
        b.fill(2, 1, 5, 4, 1, 5, Blueprint.stairs(Blocks.OAK_STAIRS, Direction.SOUTH));
        b.fill(1, 1, 2, 1, 1, 4, Blueprint.stairs(Blocks.OAK_STAIRS, Direction.WEST));
        b.fill(5, 1, 2, 5, 1, 4, Blueprint.stairs(Blocks.OAK_STAIRS, Direction.EAST));
        b.set(0, 1, 0, Blocks.POPPY);
        b.set(6, 1, 0, Blocks.DANDELION);
        b.set(0, 1, 6, Blocks.CORNFLOWER);
        b.set(6, 1, 6, Blocks.OXEYE_DAISY);
        return b;
    }

    public static Blueprint garden(boolean unused) {
        Blueprint b = new Blueprint(9, 10, 9);
        b.fill(0, 0, 0, 8, 0, 8, Blocks.GRASS_BLOCK);
        b.fill(1, 0, 1, 7, 0, 7, Blocks.SPRUCE_PLANKS);
        b.fill(3, 0, 3, 5, 0, 5, Blocks.STONE_BRICKS);
        b.fill(4, 0, 0, 4, 0, 0, Blocks.GRAVEL);

        for (int[] p : new int[][]{{1, 1}, {7, 1}, {1, 7}, {7, 7}}) {
            b.fill(p[0], 1, p[1], p[0], 5, p[1], Blocks.SPRUCE_LOG);
        }

        for (int i = 2; i <= 6; i++) {
            b.set(i, 1, 7, Blocks.SPRUCE_FENCE);
            b.set(1, 1, i, Blocks.SPRUCE_FENCE);
            b.set(7, 1, i, Blocks.SPRUCE_FENCE);
            if (i < 3 || i > 5) {
                b.set(i, 1, 1, Blocks.SPRUCE_FENCE);
            }
        }

        b.hipRoof(0, 8, 0, 8, 5, Blocks.SPRUCE_STAIRS, Blueprint.slab(Blocks.SPRUCE_SLAB, false), null);
        b.air(4, 9, 4);
        b.set(4, 1, 4, Blueprint.lit(Blocks.CAMPFIRE));
        b.fill(2, 1, 2, 2, 1, 6, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
        b.fill(6, 1, 2, 6, 1, 6, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
        b.fill(3, 1, 6, 5, 1, 6, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
        flowerRing(b, 0, 0, 8, 8, Blocks.POPPY, Blocks.AZURE_BLUET, Blocks.ALLIUM, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER);
        b.air(4, 1, 0);
        return b;
    }

    public static Blueprint pavilion(boolean unused) {
        Blueprint b = new Blueprint(11, 11, 9);
        b.fill(0, 0, 0, 10, 0, 8, Blocks.GRASS_BLOCK);
        b.fill(1, 0, 1, 9, 0, 7, Blocks.POLISHED_ANDESITE);
        b.fill(4, 0, 0, 6, 0, 0, Blocks.POLISHED_ANDESITE);
        b.fill(1, 1, 7, 9, 4, 7, Blocks.STONE_BRICKS);

        for (int[] p : new int[][]{{1, 1}, {9, 1}, {5, 1}}) {
            b.fill(p[0], 1, p[1], p[0], 4, p[1], Blocks.DARK_OAK_LOG);
        }

        b.fill(1, 1, 4, 1, 4, 4, Blocks.DARK_OAK_LOG);
        b.fill(9, 1, 4, 9, 4, 4, Blocks.DARK_OAK_LOG);

        for (int z = 2; z <= 6; z++) {
            if (z != 4) {
                b.set(1, 1, z, Blocks.STONE_BRICK_WALL);
                b.set(9, 1, z, Blocks.STONE_BRICK_WALL);
            }
        }

        b.set(2, 1, 1, Blocks.STONE_BRICK_WALL);
        b.set(3, 1, 1, Blocks.STONE_BRICK_WALL);
        b.set(7, 1, 1, Blocks.STONE_BRICK_WALL);
        b.set(8, 1, 1, Blocks.STONE_BRICK_WALL);
        b.air(5, 1, 1);
        b.air(5, 2, 1);
        b.air(5, 3, 1);
        b.set(5, 4, 1, Blocks.DARK_OAK_PLANKS);

        for (int x : new int[]{2, 3, 7, 8}) {
            b.set(x, 2, 1, Blocks.POTTED_RED_TULIP);
        }

        b.gableRoofX(
            0, 10, 0, 8, 4, Blocks.DARK_OAK_STAIRS, Blueprint.slab(Blocks.DARK_OAK_SLAB, false), Blocks.DARK_OAK_PLANKS.defaultBlockState(), 1, 9, 1, 7
        );
        b.fill(1, 4, 2, 1, 4, 6, Blocks.DARK_OAK_PLANKS);
        b.fill(9, 4, 2, 9, 4, 6, Blocks.DARK_OAK_PLANKS);
        b.set(5, 1, 7, Blueprint.lit(Blocks.CAMPFIRE));
        b.set(5, 1, 8, Blocks.STONE_BRICKS);
        b.set(4, 1, 6, Blocks.STONE_BRICKS);
        b.set(6, 1, 6, Blocks.STONE_BRICKS);
        b.set(4, 2, 6, Blueprint.stairsTop(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH));
        b.set(6, 2, 6, Blueprint.stairsTop(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH));
        b.set(4, 3, 6, Blueprint.candles(Blocks.CANDLE, 3));
        b.set(6, 3, 6, Blueprint.candles(Blocks.CANDLE, 3));
        Houses.flue(b, 5, 7, 2, 10, Blocks.BRICKS.defaultBlockState());
        Interior f = new Interior(b, "dark_oak", "dark_oak", "dark");
        f.sofa(2, 1, 2, Direction.EAST, 2, Direction.NORTH, "red");
        f.sofa(7, 1, 2, Direction.EAST, 2, Direction.NORTH, "red");
        f.armchair(2, 1, 5, Direction.WEST, "red");
        f.armchair(8, 1, 5, Direction.EAST, "red");
        b.set(5, 1, 4, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
        b.fill(4, 1, 5, 6, 1, 5, Blocks.RED_CARPET);
        b.set(4, 1, 4, Blocks.RED_CARPET);
        b.set(6, 1, 4, Blocks.RED_CARPET);
        b.set(2, 1, 6, Blueprint.facing(Blocks.BARREL, Direction.UP));
        b.set(8, 1, 6, Blocks.POTTED_FLOWERING_AZALEA);
        b.set(0, 1, 0, Blueprint.leaves(Blocks.AZALEA_LEAVES));
        b.set(10, 1, 0, Blueprint.leaves(Blocks.AZALEA_LEAVES));
        return b;
    }

    public static Blueprint eden(boolean unused) {
        Blueprint b = new Blueprint(14, 12, 12);
        BlockState pillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        b.fill(0, 0, 0, 13, 0, 11, Blocks.GRASS_BLOCK);
        b.fill(6, 0, 0, 7, 0, 1, Blocks.SMOOTH_STONE);

        for (int x = 0; x <= 13; x++) {
            if (x < 4 || x > 9) {
                b.set(x, 1, 0, Blueprint.leaves(Blocks.FLOWERING_AZALEA_LEAVES));
            }
        }

        b.tallPlant(0, 1, 5, Blocks.ROSE_BUSH);
        b.tallPlant(13, 1, 5, Blocks.PEONY);
        b.tallPlant(0, 1, 9, Blocks.LILAC);
        b.tallPlant(13, 1, 9, Blocks.ROSE_BUSH);
        b.fill(1, 0, 2, 12, 0, 9, Blocks.SMOOTH_STONE);
        b.fill(2, 0, 3, 11, 0, 8, Blocks.POLISHED_DIORITE);

        for (int x = 1; x <= 12; x++) {
            for (int z = 2; z <= 9; z++) {
                boolean edge = x == 1 || x == 12 || z == 2 || z == 9;
                if (edge) {
                    boolean col = (x == 1 || x == 12) && (z == 2 || z == 9 || z == 5 || z == 6)
                        || (z == 2 || z == 9) && (x == 1 || x == 4 || x == 9 || x == 12);

                    for (int y = 1; y <= 3; y++) {
                        b.set(x, y, z, col ? pillar : Blocks.GLASS.defaultBlockState());
                    }

                    b.set(x, 4, z, Blocks.SMOOTH_QUARTZ);
                }
            }
        }

        b.door(6, 1, 2, Blocks.BIRCH_DOOR, Direction.NORTH, false);
        b.door(7, 1, 2, Blocks.BIRCH_DOOR, Direction.NORTH, true);
        b.set(6, 3, 2, Blocks.GLASS);
        b.set(7, 3, 2, Blocks.GLASS);
        b.hipRoof(0, 13, 1, 10, 4, Blocks.DEEPSLATE_TILE_STAIRS, Blueprint.slab(Blocks.DEEPSLATE_TILE_SLAB, false), null);
        b.set(6, 1, 9, Blueprint.lit(Blocks.CAMPFIRE));
        b.set(6, 1, 10, Blocks.BRICKS);
        b.set(5, 1, 8, Blocks.BRICKS);
        b.set(7, 1, 8, Blocks.BRICKS);
        b.set(5, 2, 8, Blueprint.stairsTop(Blocks.BRICK_STAIRS, Direction.SOUTH));
        b.set(7, 2, 8, Blueprint.stairsTop(Blocks.BRICK_STAIRS, Direction.SOUTH));
        b.set(5, 3, 8, Blueprint.candles(Blocks.WHITE_CANDLE, 3));
        b.set(7, 3, 8, Blueprint.candles(Blocks.WHITE_CANDLE, 3));
        Houses.flue(b, 6, 9, 2, 11, Blocks.BRICKS.defaultBlockState());
        Interior f = new Interior(b, "dark_oak", "white", "light");
        f.sofa(4, 1, 6, Direction.EAST, 5, Direction.NORTH, "white");
        f.armchair(3, 1, 7, Direction.WEST, "white");
        f.armchair(9, 1, 7, Direction.EAST, "white");
        b.set(6, 1, 7, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
        b.set(5, 1, 7, Blocks.WHITE_CARPET);
        b.set(7, 1, 7, Blocks.WHITE_CARPET);
        f.table(9, 1, 3);
        f.table(10, 1, 3);
        f.chair(11, 1, 3, Direction.EAST);
        f.chair(9, 1, 4, Direction.SOUTH);
        f.chair(10, 1, 4, Direction.SOUTH);
        f.onTop(9, 2, 3, "plate", Direction.NORTH);
        f.onTop(10, 2, 3, "plate", Direction.NORTH);
        f.counter(2, 1, 3, Direction.NORTH);
        f.counter(3, 1, 3, Direction.NORTH);
        b.set(2, 2, 3, Blocks.BREWING_STAND);
        b.set(3, 2, 3, Blocks.POTTED_WHITE_TULIP);
        f.stool(2, 1, 4, "white");
        f.stool(3, 1, 4, "white");
        f.cooler(4, 1, 3, Direction.NORTH, "white");
        b.set(2, 1, 8, Blocks.POTTED_FLOWERING_AZALEA);
        b.set(11, 1, 8, Blocks.POTTED_BAMBOO);
        b.set(11, 1, 5, Blueprint.facing(Blocks.BARREL, Direction.UP));
        f.ceilingLight(4, 7, 5);
        f.ceilingLight(9, 7, 6);
        f.entranceSwitch(6, 1, 2, Direction.SOUTH);
        f.generator(9, 1, 10, Direction.NORTH);
        return b;
    }
}

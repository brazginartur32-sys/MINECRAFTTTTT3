package com.mavmavcat.domkredit.house;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class Bathroom {
    private Bathroom() {
    }

    private static BlockPos at(Direction out, int wall, int u, int v, int y) {
        return out == Direction.EAST ? new BlockPos(wall + 1 + v, y, u) : new BlockPos(u, y, wall + 1 + v);
    }

    private static boolean full(BlockState s) {
        return !s.isAir() && s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    public static void shell(
        Blueprint b,
        Direction out,
        int wall,
        int u0,
        int door,
        int floorY,
        int height,
        BlockState wallBlock,
        BlockState floor,
        BlockState roof,
        Block doorBlock,
        boolean pillars
    ) {
        for (int u = u0 - 1; u <= u0 + 3; u++) {
            for (int v = 0; v <= 3; v++) {
                BlockPos f = at(out, wall, u, v, floorY);
                b.set(f.getX(), f.getY(), f.getZ(), floor);
                BlockPos r = at(out, wall, u, v, floorY + height + 1);
                if (!b.has(r.getX(), r.getY(), r.getZ())) {
                    b.set(r.getX(), r.getY(), r.getZ(), roof);
                }
            }
        }

        for (int y = floorY + 1; y <= floorY + height; y++) {
            for (int u = u0 - 1; u <= u0 + 3; u++) {
                for (int v = 0; v <= 3; v++) {
                    BlockPos p = at(out, wall, u, v, y);
                    boolean edge = u == u0 - 1 || u == u0 + 3 || v == 3;
                    if (edge) {
                        if (!full(b.get(p.getX(), p.getY(), p.getZ()))) {
                            b.set(p.getX(), p.getY(), p.getZ(), wallBlock);
                        }
                    } else {
                        b.air(p.getX(), p.getY(), p.getZ());
                    }
                }
            }
        }

        BlockPos win = at(out, wall, u0 + 1, 3, floorY + Math.min(2, height));
        b.set(win.getX(), win.getY(), win.getZ(), Blocks.WHITE_STAINED_GLASS_PANE.defaultBlockState());

        for (int u = u0 - 1; u <= u0 + 3; u++) {
            for (int y = floorY + 1; y <= floorY + height + 1; y++) {
                BlockPos w = out == Direction.EAST ? new BlockPos(wall, y, u) : new BlockPos(u, y, wall);
                BlockState s = b.get(w.getX(), w.getY(), w.getZ());
                boolean pane = s.getBlock() instanceof IronBarsBlock || s.is(Blocks.GLASS);
                if (pane) {
                    boolean intoRoom = u >= u0 && u <= u0 + 2 && y <= floorY + height && y > floorY + 1;
                    b.set(w.getX(), w.getY(), w.getZ(), intoRoom ? Blocks.WHITE_STAINED_GLASS_PANE.defaultBlockState() : wallBlock);
                }
            }
        }

        BlockPos d = out == Direction.EAST ? new BlockPos(wall, floorY + 1, door) : new BlockPos(door, floorY + 1, wall);
        b.door(d.getX(), d.getY(), d.getZ(), doorBlock, out, false);
        if (pillars) {
            for (int u : new int[]{u0 - 1, u0 + 3}) {
                BlockPos top = at(out, wall, u, 3, floorY - 1);

                for (int y = 0; y <= top.getY(); y++) {
                    b.set(top.getX(), y, top.getZ(), wallBlock);
                }
            }
        }
    }

    public static void furnish(Interior f, Direction out, int wall, int u0, int door, int floorY, int height) {
        int du = door - u0;
        Direction along = out == Direction.EAST ? Direction.SOUTH : Direction.EAST;
        int toiletU = du == 0 ? 0 : 2;
        int bathU = toiletU == 0 ? 1 : 0;
        int basinU = du == 0 ? 2 : 0;
        int y = floorY + 1;
        BlockPos toilet = at(out, wall, u0 + toiletU, 2, y);
        f.toilet(toilet.getX(), y, toilet.getZ(), out);
        BlockPos bath = at(out, wall, u0 + bathU, 2, y);
        f.bath(bath.getX(), y, bath.getZ(), along);
        BlockPos basin = at(out, wall, u0 + basinU, 0, y);
        f.basin(basin.getX(), y, basin.getZ(), out.getOpposite());
        BlockPos light = height <= 2 ? at(out, wall, u0 + bathU, 2, floorY + height) : at(out, wall, u0 + 1, 1, floorY + height);
        f.ceilingLight(light.getX(), light.getY(), light.getZ());
        BlockPos door0 = out == Direction.EAST ? new BlockPos(wall, y, door) : new BlockPos(door, y, wall);
        f.roomSwitch(door0.getX(), y, door0.getZ(), out);
        BlockPos mat = at(out, wall, u0 + bathU + (bathU == 0 ? 0 : 1), 1, y);
        f.bathMat(mat.getX(), y, mat.getZ());
    }
}

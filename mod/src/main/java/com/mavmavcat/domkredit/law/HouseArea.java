package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

final class HouseArea {
    final Set<Long> inside = new HashSet<>();
    final Set<Long> doors = new HashSet<>();
    final Set<Long> blocks = new HashSet<>();
    BlockPos min = BlockPos.ZERO;
    BlockPos max = BlockPos.ZERO;
    BlockPos center = BlockPos.ZERO;
    BlockPos spawn;

    boolean contains(BlockPos p) {
        return this.inside.contains(p.asLong());
    }

    boolean structure(BlockPos p, BlockState state) {
        return !this.blocks.isEmpty() ? this.blocks.contains(p.asLong()) : this.inBox(p) && !state.canBeReplaced();
    }

    boolean inBox(BlockPos p) {
        return p.getX() >= this.min.getX()
            && p.getX() <= this.max.getX()
            && p.getY() >= this.min.getY()
            && p.getY() <= this.max.getY()
            && p.getZ() >= this.min.getZ()
            && p.getZ() <= this.max.getZ();
    }

    private static boolean passable(BlockState s) {
        return !(s.getBlock() instanceof DoorBlock) && s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    static HouseArea of(ServerLevel level, BankData.OwnedHouse h) {
        Blueprint b = BuildManager.blueprintOf(level, h);
        HouseArea a = new HouseArea();
        int w = b.width;
        int d = b.depth;
        int top = b.height + 1;
        int bottom = b.minY;
        ArrayDeque<int[]> q = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();

        for (int x = -1; x <= w; x++) {
            for (int y = bottom; y <= top; y++) {
                for (int z = -1; z <= d; z++) {
                    boolean edge = x == -1 || x == w || z == -1 || z == d || y == top;
                    if (edge && passable(b.get(x, y, z)) && seen.add(BlockPos.asLong(x, y, z))) {
                        q.add(new int[]{x, y, z});
                    }
                }
            }
        }

        int[][] dirs = new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

        while (!q.isEmpty()) {
            int[] c = q.poll();

            for (int[] dd : dirs) {
                int x = c[0] + dd[0];
                int y = c[1] + dd[1];
                int z = c[2] + dd[2];
                if (x >= -1 && x <= w && y >= bottom && y <= top && z >= -1 && z <= d && passable(b.get(x, y, z)) && seen.add(BlockPos.asLong(x, y, z))) {
                    q.add(new int[]{x, y, z});
                }
            }
        }

        BlockPos c0 = BuildManager.toWorld(h.origin, h.rotation, b, 0, bottom, 0);
        BlockPos c1 = BuildManager.toWorld(h.origin, h.rotation, b, w - 1, top, d - 1);
        a.min = new BlockPos(Math.min(c0.getX(), c1.getX()), Math.min(c0.getY(), c1.getY()), Math.min(c0.getZ(), c1.getZ()));
        a.max = new BlockPos(Math.max(c0.getX(), c1.getX()), Math.max(c0.getY(), c1.getY()), Math.max(c0.getZ(), c1.getZ()));
        a.center = BuildManager.toWorld(h.origin, h.rotation, b, w / 2, 1, d / 2);
        double best = Double.MAX_VALUE;
        b.forEach((xx, yx, zx, st) -> {
            boolean floorx = yx == 0 && passable(b.get(xx, 1, zx)) && !seen.contains(BlockPos.asLong(xx, 1, zx));
            if ((yx >= 1 || floorx) && !st.canBeReplaced()) {
                a.blocks.add(BuildManager.toWorld(h.origin, h.rotation, b, xx, yx, zx).asLong());
            }
        });

        for (int x = 0; x < w; x++) {
            for (int y = 1; y < top; y++) {
                for (int z = 0; z < d; z++) {
                    BlockState s = b.get(x, y, z);
                    if (s.getBlock() instanceof DoorBlock) {
                        a.doors.add(BuildManager.toWorld(h.origin, h.rotation, b, x, y, z).asLong());
                    } else if (passable(s) && !seen.contains(BlockPos.asLong(x, y, z))) {
                        BlockPos wp = BuildManager.toWorld(h.origin, h.rotation, b, x, y, z);
                        a.inside.add(wp.asLong());
                        boolean floor = !passable(b.get(x, y - 1, z)) && !(b.get(x, y - 1, z).getBlock() instanceof DoorBlock);
                        if (floor && passable(b.get(x, y + 1, z)) && !seen.contains(BlockPos.asLong(x, y + 1, z))) {
                            double dist = wp.distSqr(a.center);
                            if (dist < best) {
                                best = dist;
                                a.spawn = wp;
                            }
                        }
                    }
                }
            }
        }

        return a;
    }

    static HouseArea of(ServerLevel level, BankData.SelfBuilt s) {
        HouseArea a = new HouseArea();
        a.min = s.min.offset(-1, -1, -1);
        a.max = s.max.offset(1, 1, 1);
        a.center = s.inside;
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(s.inside);
        a.inside.add(s.inside.asLong());

        while (!q.isEmpty() && a.inside.size() < 20000) {
            BlockPos c = q.poll();

            for (Direction dir : Direction.values()) {
                BlockPos n = c.relative(dir);
                if (s.contains(n) && !a.inside.contains(n.asLong())) {
                    BlockState st = level.getBlockState(n);
                    if (st.getBlock() instanceof DoorBlock) {
                        a.doors.add(n.asLong());
                    } else if (passable(st)) {
                        a.inside.add(n.asLong());
                        q.add(n);
                    }
                }
            }
        }

        for (BlockPos p : BlockPos.betweenClosed(a.min, a.max)) {
            if (level.getBlockState(p).getBlock() instanceof DoorBlock) {
                a.doors.add(p.asLong());
            }
        }

        a.spawn = s.inside;
        return a;
    }
}

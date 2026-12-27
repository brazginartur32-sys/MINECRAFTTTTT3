package com.mavmavcat.domkredit;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class TreeTidy {
    private static final int REACH = 4;
    private static final int MAX_LOGS = 260;

    private TreeTidy() {
    }

    public static long key(int x, int z) {
        return (long)x << 32 | z & 4294967295L;
    }

    public static int fell(ServerLevel level, LongOpenHashSet cut, int x0, int z0, int x1, int z1, Predicate<BlockPos> keep) {
        if (cut.isEmpty()) {
            return 0;
        }

        int felled = 0;
        MutableBlockPos m = new MutableBlockPos();

        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (ChunkReady.has(level, x >> 4, z >> 4) && nearCut(cut, x, z)) {
                    int top = level.getHeight(Types.MOTION_BLOCKING, x, z);
                    int base = Integer.MIN_VALUE;

                    for (int y = top; y > top - 40 && y > level.getMinY(); y--) {
                        BlockState s = level.getBlockState(m.set(x, y, z));
                        if (s.is(BlockTags.LOGS)) {
                            base = y;
                        } else if (base != Integer.MIN_VALUE || !(s.getBlock() instanceof LeavesBlock) && !s.isAir() && !s.canBeReplaced()) {
                            break;
                        }
                    }

                    BlockState under = level.getBlockState(m.set(x, base - 1, z));
                    if (base != Integer.MIN_VALUE && (natural(under) || under.isAir())) {
                        felled += fellTree(level, new BlockPos(x, base, z), keep);
                    }
                }
            }
        }

        return felled;
    }

    private static boolean nearCut(LongOpenHashSet cut, int x, int z) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (dx * dx + dz * dz <= 16 && cut.contains(key(x + dx, z + dz))) {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT)
            || s.is(Blocks.GRASS_BLOCK)
            || s.is(Blocks.PODZOL)
            || s.is(Blocks.COARSE_DIRT)
            || s.is(Blocks.MYCELIUM)
            || s.is(Blocks.MOSS_BLOCK)
            || s.is(Blocks.SNOW_BLOCK)
            || s.is(Blocks.STONE)
            || s.is(Blocks.SAND)
            || s.is(Blocks.GRAVEL)
            || s.is(Blocks.MUD)
            || s.is(Blocks.ROOTED_DIRT)
            || s.is(BlockTags.LOGS);
    }

    /** Комель дерева, которому принадлежит бревно: у раскидистого дуба дорога задевает ветку, а ствол стоит в стороне. */
    private static BlockPos root(ServerLevel level, BlockPos start) {
        BlockPos root = start;
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(start);
        seen.add(start.asLong());

        while (!q.isEmpty() && seen.size() <= MAX_LOGS) {
            BlockPos p = q.poll();
            if (p.getY() < root.getY() && natural(level.getBlockState(p.below()))) {
                root = p;
            }

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 0; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos n = p.offset(dx, dy, dz);
                        if (ChunkReady.has(level, n.getX() >> 4, n.getZ() >> 4) && level.getBlockState(n).is(BlockTags.LOGS) && seen.add(n.asLong())) {
                            q.add(n);
                        }
                    }
                }
            }
        }

        return root;
    }

    private static int fellTree(ServerLevel level, BlockPos start, Predicate<BlockPos> keep) {
        List<BlockPos> logs = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(start);
        seen.add(start.asLong());
        // валим всё дерево, а не верхушку над задетой веткой: иначе рядом с дорогой оставался голый столб
        BlockPos root = root(level, start);
        if (seen.add(root.asLong())) {
            q.add(root);
        }

        while (!q.isEmpty()) {
            BlockPos p = q.poll();
            if (keep.test(p)) {
                return 0;
            }

            logs.add(p);
            if (logs.size() > MAX_LOGS) {
                return 0;
            }

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos n = p.offset(dx, dy, dz);
                        if (seen.add(n.asLong()) && ChunkReady.has(level, n.getX() >> 4, n.getZ() >> 4) && level.getBlockState(n).is(BlockTags.LOGS)) {
                            q.add(n);
                        }
                    }
                }
            }
        }

        boolean leaves = false;
        // ствол без листвы, который ни к чему не прислонён, — тоже обломок дерева, а не чья-то балка
        boolean alone = level.getBlockState(start.below()).isAir();

        for (BlockPos p : logs) {
            for (BlockPos n : new BlockPos[]{p.above(), p.below(), p.north(), p.south(), p.east(), p.west()}) {
                if (!ChunkReady.has(level, n.getX() >> 4, n.getZ() >> 4)) {
                    alone = false;
                    continue;
                }

                if (n.equals(root.below())) {
                    continue;
                }

                BlockState s = level.getBlockState(n);
                leaves |= s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT);
                alone &= !s.blocksMotion() || s.is(BlockTags.LOGS) || s.getBlock() instanceof LeavesBlock;
            }
        }

        if (!leaves && !alone) {
            return 0;
        }

        for (BlockPos p : logs) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        }

        return logs.size();
    }
}

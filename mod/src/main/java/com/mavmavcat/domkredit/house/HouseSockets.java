package com.mavmavcat.domkredit.house;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.power.SocketBlock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Plane;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class HouseSockets {
    private static final int MAX_KITCHEN = 2;
    private static final int MAX_BEDS = 3;
    private static final String[] OBJECTS = new String[]{
        "glass",
        "leaves",
        "door",
        "bookshelf",
        "lantern",
        "campfire",
        "crafting",
        "furnace",
        "smoker",
        "table",
        "jukebox",
        "note_block",
        "loom",
        "cartography",
        "fletching",
        "smithing",
        "barrel",
        "chest",
        "cauldron",
        "composter",
        "hay",
        "pumpkin",
        "melon",
        "bee",
        "shelf",
        "cabinet",
        "fridge",
        "stove",
        "oven",
        "sink",
        "toilet",
        "bath",
        "lamp",
        "glowstone",
        "target",
        "tnt",
        "sponge",
        "slime",
        "honey",
        "spawner",
        "dispenser",
        "dropper",
        "observer",
        "piston",
        "command",
        "beacon",
        "conduit",
        "frame",
        "sculk",
        "crafter",
        "vault",
        "trial",
        "shroom",
        "froglight",
        "sea_lantern",
        "ice"
    };

    private HouseSockets() {
    }

    private static String path(BlockState s) {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    private static boolean counter(BlockState s) {
        String p = path(s);
        return Furniture.isFurniture(s) && (p.endsWith("_kitchen_cabinetry") || p.endsWith("_kitchen_drawer"));
    }

    private static boolean kitchen(BlockState s) {
        String p = path(s);
        return Furniture.isFurniture(s)
            && (
                p.endsWith("_kitchen_cabinetry")
                    || p.endsWith("_kitchen_drawer")
                    || p.endsWith("_kitchen_sink")
                    || p.endsWith("_stove")
                    || p.endsWith("_fridge")
                    || p.endsWith("_freezer")
            );
    }

    private static boolean wetOrHot(BlockState s) {
        String p = path(s);
        return p.endsWith("_kitchen_sink") || p.endsWith("_stove");
    }

    static boolean surface(BlockState s) {
        if (s.isAir() || s.getBlock() instanceof BedBlock) {
            return false;
        } else if (Furniture.isFurniture(s)) {
            String p = path(s);
            return p.endsWith("_kitchen_cabinetry")
                || p.endsWith("_kitchen_drawer")
                || p.endsWith("_drawer")
                || p.endsWith("_desk")
                || p.endsWith("_table")
                || p.endsWith("_crate")
                || p.endsWith("_storage_cabinet");
        } else {
            return s.is(Blocks.BARREL) || s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        }
    }

    private static boolean nightstand(BlockState s) {
        return Furniture.isFurniture(s) && path(s).endsWith("_drawer") || s.is(Blocks.BARREL);
    }

    public static boolean wall(BlockState s) {
        if (!s.isAir()
            && s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
            && !Furniture.isFurniture(s)
            && !s.is(Blocks.BARREL)
            && !s.hasBlockEntity()) {
            String n = path(s);

            for (String bad : OBJECTS) {
                if (n.contains(bad)) {
                    return false;
                }
            }

            return true;
        } else {
            return false;
        }
    }

    static boolean wall(Blueprint b, int x, int y, int z) {
        return wall(b.get(x, y, z)) && (wall(b.get(x, y + 1, z)) || wall(b.get(x, y - 1, z)));
    }

    public static boolean wall(Level level, BlockPos p) {
        return wall(level.getBlockState(p)) && (wall(level.getBlockState(p.above())) || wall(level.getBlockState(p.below())));
    }

    static boolean nearWet(Blueprint b, int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (wetOrHot(b.get(x + dx, y + dy, z + dz))) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static Direction back(BlockState s) {
        return s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? s.getValue(BlockStateProperties.HORIZONTAL_FACING) : null;
    }

    public static List<HouseSockets.Spot> spots(Blueprint b) {
        List<HouseSockets.Spot> out = new ArrayList<>();
        kitchens(b, out);
        beds(b, out);
        if (out.isEmpty()) {
            fallback(b, out);
        }

        return out;
    }

    private static boolean inside(Blueprint b, int x, int y, int z) {
        for (int dy = 1; dy <= 8; dy++) {
            if (b.has(x, y + dy, z)) {
                return true;
            }
        }

        return false;
    }

    private static boolean nearDoor(Blueprint b, int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (path(b.get(x + dx, y, z + dz)).contains("door") || path(b.get(x + dx, y + 1, z + dz)).contains("door")) {
                    return true;
                }
            }
        }

        return false;
    }

    private static void fallback(Blueprint b, List<HouseSockets.Spot> out) {
        HouseSockets.Spot best = null;
        double bestScore = -1.0E9;

        for (int x = 1; x < b.width - 1; x++) {
            for (int z = 1; z < b.depth - 1; z++) {
                for (int y = Math.max(1, b.minY + 1); y < b.height; y++) {
                    if (!b.has(x, y, z)
                        && b.get(x, y - 1, z).isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                        && inside(b, x, y, z)
                        && !nearDoor(b, x, y, z)) {
                        for (Direction d : Plane.HORIZONTAL) {
                            if (wall(b, x + d.getStepX(), y, z + d.getStepZ()) && !b.has(x - d.getStepX(), y, z - d.getStepZ()) && !nearWet(b, x, y, z)) {
                                double score = 0.0;

                                for (int dx = -2; dx <= 2; dx++) {
                                    for (int dz = -2; dz <= 2; dz++) {
                                        for (int dy = -1; dy <= 1; dy++) {
                                            if (Furniture.isFurniture(b.get(x + dx, y + dy, z + dz))) {
                                                score++;
                                            }
                                        }
                                    }
                                }

                                score -= Math.hypot(x - b.width / 2.0, z - b.depth / 2.0) * 0.05 + y * 0.01;
                                if (score > bestScore) {
                                    bestScore = score;
                                    best = new HouseSockets.Spot(x, y, z, d.getOpposite(), "у пола в комнате");
                                }
                            }
                        }
                    }
                }
            }
        }

        if (best != null) {
            out.add(best);
        }
    }

    private static void kitchens(Blueprint b, List<HouseSockets.Spot> out) {
        List<long[]> cells = new ArrayList<>();
        b.forEach((x, y, z, stx) -> {
            if (kitchen(stx)) {
                cells.add(new long[]{BlockPos.asLong(x, y, z)});
            }
        });
        Set<Long> left = new HashSet<>();

        for (long[] c : cells) {
            left.add(c[0]);
        }

        int made = 0;

        for (long[] c : cells) {
            if (left.contains(c[0]) && made < 2) {
                List<BlockPos> run = new ArrayList<>();
                Deque<Long> q = new ArrayDeque<>();
                q.add(c[0]);
                left.remove(c[0]);

                while (!q.isEmpty()) {
                    BlockPos p = BlockPos.of(q.poll());
                    run.add(p);

                    for (Direction d : Plane.HORIZONTAL) {
                        long n = p.relative(d).asLong();
                        if (left.remove(n)) {
                            q.add(n);
                        }
                    }
                }

                double cx = 0.0;
                double cz = 0.0;

                for (BlockPos p : run) {
                    cx += p.getX();
                    cz += p.getZ();
                }

                cx /= run.size();
                cz /= run.size();
                HouseSockets.Spot best = null;
                double bestScore = -1.0E9;
                Direction runBack = null;

                for (BlockPos p : run) {
                    BlockState st = b.get(p.getX(), p.getY(), p.getZ());
                    Direction back = back(st);
                    if (back != null && runBack == null && counter(st)) {
                        runBack = back;
                    }

                    if (counter(st) && back != null) {
                        int sy = p.getY() + 1;
                        if (!b.has(p.getX(), sy, p.getZ())
                            && wall(b, p.getX() + back.getStepX(), sy, p.getZ() + back.getStepZ())
                            && !nearWet(b, p.getX(), p.getY(), p.getZ())) {
                            double score = -Math.hypot(p.getX() - cx, p.getZ() - cz) * 0.2;
                            if (score > bestScore) {
                                bestScore = score;
                                best = new HouseSockets.Spot(p.getX(), sy, p.getZ(), back.getOpposite(), "кухня");
                            }
                        }
                    }
                }

                if (best == null && runBack != null) {
                    best = beside(b, run, runBack, runBack.getClockWise());
                    if (best == null) {
                        best = beside(b, run, runBack, runBack.getCounterClockWise());
                    }
                }

                if (best != null && !taken(out, best)) {
                    out.add(best);
                    made++;
                }
            }
        }
    }

    private static HouseSockets.Spot beside(Blueprint b, List<BlockPos> run, Direction back, Direction side) {
        BlockPos end = null;

        for (BlockPos p : run) {
            if (end == null || p.getX() * side.getStepX() + p.getZ() * side.getStepZ() > end.getX() * side.getStepX() + end.getZ() * side.getStepZ()) {
                end = p;
            }
        }

        if (end == null) {
            return null;
        }

        for (int k = 1; k <= 2; k++) {
            int x = end.getX() + side.getStepX() * k;
            int z = end.getZ() + side.getStepZ() * k;
            int y = end.getY();
            if (!b.has(x, y, z)
                && surface(b.get(x, y - 1, z))
                && wall(b, x + back.getStepX(), y, z + back.getStepZ())
                && !nearWet(b, x, y, z)
                && !nearDoor(b, x, y, z)) {
                return new HouseSockets.Spot(x, y, z, back.getOpposite(), "кухня, у пола сбоку");
            }
        }

        return null;
    }

    private static void beds(Blueprint b, List<HouseSockets.Spot> out) {
        List<int[]> heads = new ArrayList<>();
        b.forEach((x, yx, z, stx) -> {
            if (stx.getBlock() instanceof BedBlock && stx.getValue(BedBlock.PART) == BedPart.HEAD) {
                heads.add(new int[]{x, yx, z});
            }
        });
        Set<Long> used = new HashSet<>();
        int made = 0;

        for (int[] h : heads) {
            if (made < 3 && !used.contains(BlockPos.asLong(h[0], h[1], h[2]))) {
                BlockState st = b.get(h[0], h[1], h[2]);
                Direction f = st.getValue(BedBlock.FACING);

                for (Direction side : new Direction[]{f.getClockWise(), f.getCounterClockWise()}) {
                    BlockState n = b.get(h[0] + side.getStepX(), h[1], h[2] + side.getStepZ());
                    if (n.getBlock() instanceof BedBlock && n.getValue(BedBlock.PART) == BedPart.HEAD && n.getValue(BedBlock.FACING) == f) {
                        used.add(BlockPos.asLong(h[0] + side.getStepX(), h[1], h[2] + side.getStepZ()));
                    }
                }

                used.add(BlockPos.asLong(h[0], h[1], h[2]));
                HouseSockets.Spot best = null;
                int bestScore = -1;

                for (Direction side : new Direction[]{f.getClockWise(), f.getCounterClockWise()}) {
                    int y = h[1];

                    for (int k = 1; k <= 2; k++) {
                        int sx = h[0] + side.getStepX() * k;
                        int sz = h[2] + side.getStepZ() * k;
                        BlockState beside = b.get(sx, y, sz);
                        if (k == 1 && nightstand(beside) && !b.has(sx, y + 1, sz) && wall(b, sx + f.getStepX(), y + 1, sz + f.getStepZ())) {
                            if (bestScore < 3) {
                                bestScore = 3;
                                best = new HouseSockets.Spot(sx, y + 1, sz, f.getOpposite(), "у кровати над тумбочкой");
                            }
                        } else if (!b.has(sx, y, sz) && surface(b.get(sx, y - 1, sz)) && wall(b, sx + f.getStepX(), y, sz + f.getStepZ()) && bestScore < 3 - k) {
                            bestScore = 3 - k;
                            best = new HouseSockets.Spot(sx, y, sz, f.getOpposite(), k == 1 ? "у кровати" : "у кровати, за тумбочкой");
                        }

                        if (b.has(sx, y, sz) && !nightstand(beside)) {
                            break;
                        }
                    }
                }

                if (best != null && !taken(out, best)) {
                    out.add(best);
                    made++;
                }
            }
        }
    }

    private static boolean taken(List<HouseSockets.Spot> out, HouseSockets.Spot s) {
        for (HouseSockets.Spot o : out) {
            if (Math.abs(o.x - s.x) + Math.abs(o.y - s.y) + Math.abs(o.z - s.z) <= 1) {
                return true;
            }
        }

        return false;
    }

    public static String debugReport(Blueprint b) {
        StringBuilder sb = new StringBuilder();
        int[] n = new int[]{0};
        b.forEach(
            (x, y, z, st) -> {
                if (st.is(ModBlocks.SOCKET)) {
                    Direction back = st.getValue(SocketBlock.FACING).getOpposite();
                    int wx = x + back.getStepX();
                    int wz = z + back.getStepZ();
                    sb.append(n[0]++ > 0 ? "; " : "")
                        .append(x)
                        .append(',')
                        .append(y)
                        .append(',')
                        .append(z)
                        .append(" на ")
                        .append(path(b.get(wx, y, wz)))
                        .append(wall(b, wx, y, wz) ? "" : " (НЕ СТЕНА)")
                        .append(nearWet(b, x, y, z) ? " (У МОЙКИ/ПЛИТЫ)" : "");
                }
            }
        );
        return n[0] + " шт: " + sb;
    }

    public static BlockState socket(Direction facing) {
        return ModBlocks.SOCKET.defaultBlockState().setValue(SocketBlock.FACING, facing);
    }

    public static int add(Blueprint layout, Blueprint target) {
        List<HouseSockets.Spot> list;
        if (layout == target) {
            list = spots(layout);
        } else {
            List<HouseSockets.Spot> placed = new ArrayList<>();
            layout.forEach((x, yx, z, st) -> {
                if (st.is(ModBlocks.SOCKET)) {
                    placed.add(new HouseSockets.Spot(x, yx, z, st.getValue(SocketBlock.FACING), "как в доме с мебелью"));
                }
            });
            list = placed;
        }

        int n = 0;

        for (HouseSockets.Spot s : list) {
            int y = s.y;

            while (y > target.minY + 1 && !target.has(s.x, y - 1, s.z)) {
                y--;
            }

            if (!target.has(s.x, y, s.z) && surface(target.get(s.x, y - 1, s.z))) {
                Direction back = s.facing.getOpposite();
                if (wall(target, s.x + back.getStepX(), y, s.z + back.getStepZ()) && !nearWet(target, s.x, y, s.z)) {
                    target.set(s.x, y, s.z, socket(s.facing));
                    n++;
                }
            }
        }

        if (n == 0 && layout != target) {
            for (HouseSockets.Spot s : spots(target)) {
                target.set(s.x, s.y, s.z, socket(s.facing));
                n++;
            }
        }

        return n;
    }

    public record Spot(int x, int y, int z, Direction facing, String why) {
    }
}

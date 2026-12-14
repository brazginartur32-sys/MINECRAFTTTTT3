package com.mavmavcat.domkredit.diia;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class DwellingScanner {
    public static final int MAX_CELLS = 5000;
    public static final int MAX_SPAN_XZ = 48;
    public static final int MAX_SPAN_Y = 24;

    private DwellingScanner() {
    }

    private static boolean passable(ServerLevel level, BlockPos pos, BlockState s) {
        if (!s.getFluidState().isEmpty()) {
            return false;
        }

        if (s.getBlock() instanceof DoorBlock) {
            return false;
        }

        VoxelShape shape = s.getCollisionShape(level, pos);
        return shape.isEmpty() || shape.max(Axis.Y) <= 0.1875;
    }

    private static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT)
            || s.is(BlockTags.BASE_STONE_OVERWORLD)
            || s.is(BlockTags.SAND)
            || s.is(BlockTags.BASE_STONE_NETHER)
            || s.is(BlockTags.LEAVES)
            || s.is(Blocks.GRAVEL)
            || s.is(Blocks.CLAY)
            || s.is(Blocks.BEDROCK);
    }

    public static DwellingScanner.Report scan(ServerLevel level, BlockPos start) {
        DwellingScanner.Report r = new DwellingScanner.Report();
        if (!passable(level, start, level.getBlockState(start))) {
            start = start.above();
        }

        if (!passable(level, start, level.getBlockState(start))) {
            r.problems.add("Точка огляду всередині стіни — станьте посеред кімнати.");
            return r;
        }

        Set<BlockPos> inside = new HashSet<>();
        Set<BlockPos> boundary = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        inside.add(start);
        int minX = start.getX();
        int maxX = minX;
        int minY = start.getY();
        int maxY = minY;
        int minZ = start.getZ();
        int maxZ = minZ;
        boolean leaked = false;

        label174:
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();

            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (!inside.contains(n) && !boundary.contains(n)) {
                    BlockState s = level.getBlockState(n);
                    if (passable(level, n, s)) {
                        inside.add(n);
                        queue.add(n);
                        minX = Math.min(minX, n.getX());
                        maxX = Math.max(maxX, n.getX());
                        minY = Math.min(minY, n.getY());
                        maxY = Math.max(maxY, n.getY());
                        minZ = Math.min(minZ, n.getZ());
                        maxZ = Math.max(maxZ, n.getZ());
                        if (inside.size() > 5000
                            || maxX - minX > 48
                            || maxZ - minZ > 48
                            || maxY - minY > 24
                            || level.getHeight(Types.MOTION_BLOCKING, n.getX(), n.getZ()) <= n.getY()) {
                            leaked = true;
                            if (leaked) {
                                break label174;
                            }
                            continue label174;
                        }
                    } else {
                        boundary.add(n);
                    }
                }
            }
            break;
        }

        if (leaked) {
            r.problems.add("Приміщення не замкнуте: немає даху або стін (є прохід назовні чи видно небо).");
            return r;
        }

        r.enclosed = true;
        r.volume = inside.size();
        r.height = maxY - minY + 1;
        r.min = new BlockPos(minX - 1, minY - 1, minZ - 1);
        r.max = new BlockPos(maxX + 1, maxY + 1, maxZ + 1);

        for (BlockPos p : inside) {
            if (boundary.contains(p.below())) {
                r.floorArea++;
            }

            if (level.getBlockState(p).getLightEmission() > 0) {
                r.lights++;
            }
        }

        Set<BlockPos> doorsSeen = new HashSet<>();

        for (BlockPos b : boundary) {
            BlockState s = level.getBlockState(b);
            r.walls++;
            if (natural(s)) {
                r.natural++;
            }

            if (s.getBlock() instanceof DoorBlock) {
                BlockPos lower = s.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? b.below() : b;
                if (doorsSeen.add(lower)) {
                    r.doors++;
                }
            }

            if (BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("glass")) {
                r.windows++;
            }

            if (s.getBlock() instanceof BedBlock) {
                r.beds++;
            }

            if (s.getLightEmission() > 0) {
                r.lights++;
            }

            if (s.getBlock() instanceof CampfireBlock || s.getBlock() instanceof AbstractFurnaceBlock) {
                r.heating++;
            }

            if (s.getBlock() instanceof ChestBlock || s.getBlock() instanceof BarrelBlock) {
                r.storage++;
            }

            if (s.getBlock() instanceof CraftingTableBlock) {
                r.crafting++;
            }
        }

        r.beds = (r.beds + 1) / 2;
        if (r.volume < 30) {
            r.problems.add("Замалий об'єм: " + r.volume + " бл. (потрібно від 30).");
        }

        if (r.floorArea < 12) {
            r.problems.add("Замала площа підлоги: " + r.floorArea + " (потрібно від 12).");
        }

        if (r.height < 2) {
            r.problems.add("Стеля занизька.");
        }

        if (r.walls < 60) {
            r.problems.add("Замало стін і даху: " + r.walls + " бл. (потрібно від 60).");
        }

        if (r.natural * 2 > r.walls) {
            r.problems.add("Більше половини стін — земля й камінь. Це печера чи землянка, а не будинок.");
        }

        if (r.doors < 1) {
            r.problems.add("Немає вхідних дверей.");
        }

        if (r.windows < 1) {
            r.problems.add("Немає жодного вікна (скло чи скляна панель).");
        }

        if (r.beds < 1) {
            r.problems.add("Немає ліжка — це не житло.");
        }

        if (r.lights < 1) {
            r.problems.add("Немає освітлення (факел, ліхтар тощо).");
        }

        if (r.heating < 1) {
            r.notes.add("Рекомендація: додайте опалення (піч або камін з трубою).");
        }

        if (r.storage < 1) {
            r.notes.add("Рекомендація: додайте скриню.");
        }

        return r;
    }

    public static final class Report {
        public boolean enclosed;
        public int volume;
        public int floorArea;
        public int height;
        public int walls;
        public int natural;
        public int doors;
        public int windows;
        public int beds;
        public int lights;
        public int heating;
        public int storage;
        public int crafting;
        public BlockPos min = BlockPos.ZERO;
        public BlockPos max = BlockPos.ZERO;
        public final List<String> problems = new ArrayList<>();
        public final List<String> notes = new ArrayList<>();

        public boolean valid() {
            return this.problems.isEmpty();
        }

        public String summary() {
            return "Об'єм "
                + this.volume
                + " бл., площа "
                + this.floorArea
                + ", висота "
                + this.height
                + ". Двері: "
                + this.doors
                + ", вікна: "
                + this.windows
                + ", ліжка: "
                + this.beds
                + ", світло: "
                + this.lights
                + ", опалення: "
                + this.heating
                + ".";
        }
    }
}

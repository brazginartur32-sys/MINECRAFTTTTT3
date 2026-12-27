package com.mavmavcat.domkredit.road;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;

public final class RoadPlaces {
    private static final Map<String, RoadPlaces.PathPlan> PLANS = new ConcurrentHashMap<>();

    private RoadPlaces() {
    }

    public static int[] bounds(RoadNet net, RoadNet.Node n) {
        if (n.type == 0) {
            return new int[]{n.x - 14, n.z - 14, n.x + 14, n.z + 14};
        }

        if (!hasParking(n.type)) {
            return null;
        }

        int minX = Math.min(n.x, n.fx) - 14;
        int minZ = Math.min(n.z, n.fz) - 14;
        int maxX = Math.max(n.x, n.fx) + 14;
        int maxZ = Math.max(n.z, n.fz) + 14;
        if (n.moved()) {
            minX = Math.min(minX, n.ofx - 14);
            minZ = Math.min(minZ, n.ofz - 14);
            maxX = Math.max(maxX, n.ofx + 14);
            maxZ = Math.max(maxZ, n.ofz + 14);
        }

        return new int[]{minX, minZ, maxX, maxZ};
    }

    static boolean hasParking(int type) {
        return type == 1 || type == 2 || type == 3 || type == 4 || type == 5 || type == 6;
    }

    static void reset() {
        PLANS.clear();
    }

    static void build(RoadBuilder.Painter p, RoadNet net, RoadNet.Node n) {
        if (n.type == 0) {
            town(p, n);
        } else if (hasParking(n.type)) {
            parking(p, n);
            if (n.type != 6) {
                path(p, n);
            }

            switch (n.type) {
                case 1:
                    villageGate(p, n);
                    break;
                case 2:
                    camp(p, n);
                    break;
                case 3:
                    lake(p, n);
                    break;
                case 4:
                    viewpoint(p, n);
                    break;
                case 5:
                    quarry(p, n);
                    break;
                case 6:
                    police(p, n);
            }
        }
    }

    private static void unset(RoadBuilder.Painter p, int x, int y, int z, Block old) {
        if (p.inside(x, z) && p.get(x, y, z).is(old)) {
            if (y >= p.level.getSeaLevel()
                || !p.get(x + 1, y, z).is(Blocks.WATER)
                    && !p.get(x - 1, y, z).is(Blocks.WATER)
                    && !p.get(x, y, z + 1).is(Blocks.WATER)
                    && !p.get(x, y, z - 1).is(Blocks.WATER)) {
                p.air(x, y, z);
            } else {
                p.set(x, y, z, Blocks.WATER.defaultBlockState());
            }
        }
    }

    static void clearOld(RoadBuilder.Painter p, RoadNet.Node n) {
        clearOld12(p, n);
        clearOld13(p, n);
    }

    private static int[] was(RoadNet.Node n) {
        return n.moved() ? new int[]{n.ofx, n.ofy, n.ofz} : new int[]{n.fx, n.fy, n.fz};
    }

    private static void clearOld12(RoadBuilder.Painter p, RoadNet.Node n) {
        int[] at = was(n);
        int fx = at[0];
        int y = at[1];
        int fz = at[2];
        switch (n.type) {
            case 2:
                for (int[] t : new int[][]{{fx - 3, fz - 3}, {fx + 3, fz - 3}}) {
                    for (int dz = 0; dz < 3; dz++) {
                        for (Block w : new Block[]{Blocks.ORANGE_WOOL, Blocks.GREEN_WOOL}) {
                            unset(p, t[0] - 1, y, t[1] + dz, w);
                            unset(p, t[0] + 1, y, t[1] + dz, w);
                            unset(p, t[0], y + 1, t[1] + dz, w);
                            unset(p, t[0], y, t[1], w);
                        }
                    }
                }

                unset(p, fx, y, fz + 1, Blocks.CAMPFIRE);
                unset(p, fx - 1, y, fz + 1, Blocks.STONE_BRICK_SLAB);
                unset(p, fx + 1, y, fz + 1, Blocks.STONE_BRICK_SLAB);

                for (int dx = -1; dx <= 1; dx++) {
                    unset(p, fx + dx, y, fz + 3, Blocks.STRIPPED_SPRUCE_LOG);
                    unset(p, fx + dx, y, fz - 1, Blocks.STRIPPED_SPRUCE_LOG);
                }
                break;
            case 3:
                double[] a = axes(n);
                double ax = fx - (n.x + a[0] * 11.0);
                double az = fz - (n.z + a[1] * 11.0);
                double l = Math.hypot(ax, az);
                if (l < 0.001) {
                    ax = a[0];
                    az = a[1];
                } else {
                    ax /= l;
                    az /= l;
                }

                for (int k = 0; k <= 10; k++) {
                    for (int side = 0; side <= 1; side++) {
                        double o = side == 0 ? -0.5 : 0.5;
                        int x = (int)Math.floor(fx + 0.5 + ax * k - az * o);
                        int z = (int)Math.floor(fz + 0.5 + az * k + ax * o);
                        unset(p, x, y, z, Blocks.SPRUCE_FENCE);

                        for (int yy = y - 2; yy > y - 16 && p.inside(x, z) && p.get(x, yy, z).is(Blocks.SPRUCE_LOG); yy--) {
                            unset(p, x, yy, z, Blocks.SPRUCE_LOG);
                        }

                        unset(p, x, y - 1, z, Blocks.SPRUCE_PLANKS);
                    }
                }

                unset(p, (int)Math.floor(fx + 0.5 + ax * 9.0 + az * 0.5), y, (int)Math.floor(fz + 0.5 + az * 9.0 - ax * 0.5), Blocks.SPRUCE_STAIRS);
                break;
            case 4:
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) == 3) {
                            unset(p, fx + dx, y, fz + dz, Blocks.SPRUCE_FENCE);
                        }
                    }
                }

                unset(p, fx - 1, y, fz, Blocks.SPRUCE_STAIRS);
                unset(p, fx + 1, y, fz, Blocks.SPRUCE_STAIRS);
                break;
            case 5:
                for (int dx = -6; dx <= 6; dx++) {
                    for (int dz = -6; dz <= 6; dz++) {
                        int ring = Math.max(Math.abs(dx), Math.abs(dz));
                        int depth = ring <= 2 ? 6 : (ring <= 4 ? 4 : 2);
                        unset(p, fx + dx, y - depth - 1, fz + dz, Blocks.COBBLESTONE);
                    }
                }
        }
    }

    private static void clearOld13(RoadBuilder.Painter p, RoadNet.Node n) {
        switch (n.type) {
            case 2: {
                RoadPlaces.Frame f = frame(p, n, n.fx, n.fy, n.fz);
                unTent(f, -5, 2, -1, 0, Blocks.ORANGE_WOOL, Blocks.ORANGE_BED);
                unTent(f, 5, 2, 1, 0, Blocks.GREEN_WOOL, Blocks.GREEN_BED);
                unTent(f, 0, 5, 0, 1, Blocks.BLUE_WOOL, Blocks.BLUE_BED);
            }
            case 3:
            case 5:
            default:
                break;
            case 4: {
                if (!n.moved()) {
                    return;
                }

                RoadPlaces.Frame f = frame(p, n, n.ofx, n.ofy, n.ofz);
                Block[] kinds = new Block[]{
                    Blocks.SPRUCE_FENCE,
                    Blocks.STONE_BRICKS,
                    Blocks.POTTED_RED_TULIP,
                    Blocks.POTTED_AZALEA,
                    Blocks.SPRUCE_SLAB,
                    Blocks.SPRUCE_STAIRS,
                    Blocks.STONE_BRICK_WALL,
                    Blocks.LIGHTNING_ROD
                };

                for (int a = -4; a <= 4; a++) {
                    for (int b = -4; b <= 4; b++) {
                        for (int h = 3; h >= 0; h--) {
                            for (Block k : kinds) {
                                unset(p, f.wx(a, b), f.y + h, f.wz(a, b), k);
                            }
                        }

                        regrass(p, f.wx(a, b), f.y - 1, f.wz(a, b), true);
                    }
                }
                break;
            }
            case 6: {
                if (!n.moved()) {
                    return;
                }

                RoadPlaces.Frame f = frame(p, n, n.ofx, n.ofy, n.ofz);
                Block[] kinds = new Block[]{
                    Blocks.WHITE_CONCRETE,
                    Blocks.BLUE_CONCRETE,
                    Blocks.GLASS_PANE,
                    Blocks.SMOOTH_STONE,
                    Blocks.OAK_DOOR,
                    Blocks.SPRUCE_SLAB,
                    Blocks.SPRUCE_STAIRS,
                    Blocks.BARREL,
                    Blocks.BOOKSHELF,
                    Blocks.SPRUCE_FENCE,
                    Blocks.BLUE_WOOL,
                    Blocks.WHITE_WOOL,
                    Blocks.RED_TULIP,
                    Blocks.OXEYE_DAISY,
                    Blocks.FLOWERING_AZALEA,
                    Blocks.SMOOTH_STONE_SLAB
                };

                for (int a = -6; a <= 6; a++) {
                    for (int b = -6; b <= 6; b++) {
                        for (int h = 5; h >= 0; h--) {
                            for (Block k : kinds) {
                                unset(p, f.wx(a, b), f.y + h, f.wz(a, b), k);
                            }
                        }

                        regrass(p, f.wx(a, b), f.y - 1, f.wz(a, b), a * a + b * b <= 30);
                    }
                }
            }
        }
    }

    private static void unTent(RoadPlaces.Frame f, int a0, int b0, int fa, int fb, Block wool, Block bed) {
        int ca = -fb;
        int cb = fa;

        for (int j = 0; j < 3; j++) {
            for (int i = -1; i <= 1; i++) {
                unset(f.p(), f.wx(a0 + ca * i + fa * j, b0 + cb * i + fb * j), f.y(), f.wz(a0 + ca * i + fa * j, b0 + cb * i + fb * j), wool);
                unset(f.p(), f.wx(a0 + ca * i + fa * j, b0 + cb * i + fb * j), f.y(), f.wz(a0 + ca * i + fa * j, b0 + cb * i + fb * j), bed);
            }

            unset(f.p(), f.wx(a0 + fa * j, b0 + fb * j), f.y() + 1, f.wz(a0 + fa * j, b0 + fb * j), wool);
        }
    }

    private static void regrass(RoadBuilder.Painter p, int x, int y, int z, boolean inside) {
        if (inside && p.inside(x, z)) {
            BlockState s = p.get(x, y, z);
            if ((s.is(Blocks.POLISHED_ANDESITE) || s.is(Blocks.STONE_BRICKS) || s.is(Blocks.SPRUCE_PLANKS)) && p.get(x, y + 1, z).isAir()) {
                p.set(x, y, z, Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }
    }

    private static Direction dir(int dx, int dz) {
        return dx > 0 ? Direction.EAST : (dx < 0 ? Direction.WEST : (dz > 0 ? Direction.SOUTH : Direction.NORTH));
    }

    private static RoadPlaces.Frame frame(RoadBuilder.Painter p, RoadNet.Node n, int y) {
        return frame(p, n, n.fx, y, n.fz);
    }

    private static RoadPlaces.Frame frame(RoadBuilder.Painter p, RoadNet.Node n, int fx, int y, int fz) {
        double dx = fx - n.x;
        double dz = fz - n.z;
        if (Math.hypot(dx, dz) < 1.0) {
            double[] a = axes(n);
            dx = a[0];
            dz = a[1];
        }

        int ux = 0;
        int uz = 0;
        if (Math.abs(dx) >= Math.abs(dz)) {
            ux = dx >= 0.0 ? 1 : -1;
        } else {
            uz = dz >= 0.0 ? 1 : -1;
        }

        return new RoadPlaces.Frame(p, fx, y, fz, ux, uz);
    }

    private static BlockState stairs(BlockState s, Direction sitterLooks) {
        return s.setValue(StairBlock.FACING, sitterLooks.getOpposite());
    }

    private static BlockState log(BlockState s, Axis axis) {
        return s.setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState topSlab(BlockState s) {
        return s.setValue(SlabBlock.TYPE, SlabType.TOP);
    }

    private static BlockState bottomSlab(BlockState s) {
        return s.setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    }

    private static void flatten(RoadBuilder.Painter p, int cx, int cz, int y, int r, boolean round, IntBinaryOperator pick, BlockState[] tops) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!round || dx * dx + dz * dz <= r * r + r) {
                    int x = cx + dx;
                    int z = cz + dz;
                    if (p.inside(x, z) && !p.forbidden(x, y, z) && !p.built(x, y - 1, y + 3, z)) {
                        p.clearAbove(x, y, z, 8, 14);
                        p.fillBelow(x, y - 2, z, 20);
                        p.set(x, y - 1, z, tops[pick.applyAsInt(dx, dz) % tops.length]);
                    }
                }
            }
        }
    }

    private static void clearTrees(RoadBuilder.Painter p, int cx, int cz, int y, int r, int h) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz <= r * r + r) {
                    int x = cx + dx;
                    int z = cz + dz;
                    if (p.inside(x, z) && !p.forbidden(x, y, z)) {
                        for (int yy = y + h; yy >= y; yy--) {
                            BlockState s = p.get(x, yy, z);
                            if (!s.isAir() && RoadBuilder.vegetation(s)) {
                                p.air(x, yy, z);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void town(RoadBuilder.Painter p, RoadNet.Node n) {
        int y = n.y;

        for (int dx = -13; dx <= 13; dx++) {
            for (int dz = -13; dz <= 13; dz++) {
                int x = n.x + dx;
                int z = n.z + dz;
                double r = Math.hypot(dx, dz);
                if (!(r > 12.5) && p.inside(x, z) && !p.forbidden(x, y, z) && !p.built(x, y - 1, y + 3, z)) {
                    p.clearAbove(x, y, z, 6, 12);
                    p.fillBelow(x, y - 2, z, 30);
                    if (r <= 4.3) {
                        p.set(x, y - 1, z, Blocks.DIRT.defaultBlockState());
                        p.set(x, y, z, r <= 1.5 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
                        if (!(r <= 1.5)) {
                            if (r >= 3.4 && Math.abs(dx) == Math.abs(dz)) {
                                p.set(x, y + 1, z, Blocks.FLOWERING_AZALEA.defaultBlockState());
                            } else if (r >= 3.0 && (dx + dz) % 2 == 0) {
                                p.set(
                                    x,
                                    y + 1,
                                    z,
                                    (dx * 7 + dz * 3) % 3 == 0
                                        ? Blocks.POPPY.defaultBlockState()
                                        : ((dx * 7 + dz * 3) % 3 == 1 ? Blocks.DANDELION.defaultBlockState() : Blocks.CORNFLOWER.defaultBlockState())
                                );
                            }
                        } else {
                            p.set(x, y + 1, z, dx == 0 && dz == 0 ? Blocks.WATER.defaultBlockState() : Blocks.STONE_BRICK_WALL.defaultBlockState());
                        }
                    } else if (r <= 10.5) {
                        double ang = Math.atan2(dz, dx);
                        boolean mark = r >= 7.1 && r <= 7.9 && (int)Math.floor((ang + Math.PI) / (Math.PI * 2) * 24.0) % 2 == 0;
                        p.set(x, y - 1, z, mark ? RoadBuilder.MARK : RoadBuilder.ASPHALT);
                    } else {
                        boolean road = false;

                        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                            BlockState nb = p.get(x + o[0], y - 1, z + o[1]);
                            if (Math.hypot(dx + o[0], dz + o[1]) > r && (nb.is(Blocks.POLISHED_DEEPSLATE) || nb.is(Blocks.SMOOTH_QUARTZ))) {
                                road = true;
                            }
                        }

                        BlockState here = p.get(x, y - 1, z);
                        if (!road && !here.is(Blocks.POLISHED_DEEPSLATE) && !here.is(Blocks.SMOOTH_QUARTZ)) {
                            p.set(x, y - 1, z, Blocks.POLISHED_ANDESITE.defaultBlockState());
                        } else {
                            p.set(x, y - 1, z, RoadBuilder.ASPHALT);
                        }
                    }
                }
            }
        }

        if (p.inside(n.x, n.z)) {
            p.set(n.x, y + 1, n.z, Blocks.WATER.defaultBlockState());
        }

        for (int k = 0; k < 8; k++) {
            double ang = (Math.PI / 8) + k * Math.PI / 4.0;
            int x = n.x + (int)Math.round(Math.cos(ang) * 11.6);
            int z = n.z + (int)Math.round(Math.sin(ang) * 11.6);
            if (p.inside(x, z) && p.get(x, y - 1, z).is(Blocks.POLISHED_ANDESITE) && !p.built(x, y, y + 3, z)) {
                if (k % 2 == 0) {
                    int ddx = n.x - x;
                    int ddz = n.z - z;
                    Direction look = Math.abs(ddx) >= Math.abs(ddz) ? dir(Integer.signum(ddx), 0) : dir(0, Integer.signum(ddz));
                    p.set(x, y, z, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), look));
                } else {
                    RoadBuilder.lamp(p, x, y, z, 2);
                }
            }
        }
    }

    static double[] axes(RoadNet.Node n) {
        double yaw = Math.toRadians(n.dir);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        return new double[]{fx, fz, -fz, fx};
    }

    private static void parking(RoadBuilder.Painter p, RoadNet.Node n) {
        double[] a = axes(n);
        int y = n.y;

        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                int x = n.x + dx;
                int z = n.z + dz;
                double cx = x + 0.5 - (n.x + 0.5);
                double cz = z + 0.5 - (n.z + 0.5);
                double u = cx * a[0] + cz * a[1];
                double v = cx * a[2] + cz * a[3];
                if (!(u < -0.5) && !(u > 11.0) && !(Math.abs(v) > 6.5) && p.inside(x, z) && !p.forbidden(x, y, z) && !p.built(x, y - 1, y + 3, z)) {
                    boolean curb = u > 10.0 || Math.abs(v) > 5.5;
                    p.clearAbove(x, y, z, 5, 10);
                    p.fillBelow(x, y - 2, z, 30);
                    if (curb) {
                        p.set(x, y - 1, z, Blocks.POLISHED_ANDESITE.defaultBlockState());
                    } else {
                        double m = u % 3.0;
                        boolean line = Math.abs(v) >= 1.5 && m >= 1.5 && m < 2.1 || Math.abs(v) >= 5.0 && Math.abs(v) <= 5.5;
                        p.set(x, y - 1, z, line ? RoadBuilder.MARK : RoadBuilder.ASPHALT);
                    }
                }
            }
        }
    }

    private static void path(RoadBuilder.Painter p, RoadNet.Node n) {
        RoadPlaces.PathPlan plan = PLANS.computeIfAbsent(n.id + ":" + n.x + "," + n.z + ">" + n.fx + "," + n.fz, kx -> plan(p.level, n));

        for (int k = 0; k < plan.xs().length; k++) {
            int x = plan.xs()[k];
            int z = plan.zs()[k];
            if (p.inside(x, z)) {
                int h2 = plan.h2()[k];
                int full = (h2 % 2 == 0 ? h2 / 2 : (h2 - 1) / 2) - 1;
                boolean half = h2 % 2 != 0;
                // через проезжую часть тропинка не кладётся: доски поперёк асфальта — ступенька для машины
                int road = RoadService.footprint(x, z);
                if (!(road >= 0 && (road & 3) == 0) && !p.forbidden(x, full, z) && !p.built(x, full, full + 3, z)) {
                    p.clearAbove(x, full + 1, z, 4, 8);
                    if (plan.water()[k]) {
                        p.set(x, full, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
                        if (half) {
                            p.set(x, full + 1, z, bottomSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));
                        }

                        if (Math.floorMod(x + z, 3) == 0) {
                            for (int y = full - 1; y > full - 20 && RoadBuilder.hollow(p.get(x, y, z)); y--) {
                                p.set(x, y, z, Blocks.SPRUCE_LOG.defaultBlockState());
                            }
                        }
                    } else {
                        p.fillBelow(x, full - 1, z, 12);
                        p.set(x, full, z, half ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.DIRT_PATH.defaultBlockState());
                        if (half) {
                            p.set(x, full + 1, z, bottomSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));
                        }
                    }
                }
            }
        }
    }

    private static int reach(int type) {
        return switch (type) {
            case 2 -> 7;
            case 3 -> 0;
            case 4 -> 4;
            case 5 -> 8;
            default -> 3;
        };
    }

    private static boolean dry(ServerLevel level, int x, int z) {
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        RandomState rs = level.getChunkSource().randomState();
        int s = gen.getBaseHeight(x, z, Types.WORLD_SURFACE_WG, level, rs);
        return s > level.getSeaLevel() || s - gen.getBaseHeight(x, z, Types.OCEAN_FLOOR_WG, level, rs) <= 0;
    }

    private static RoadPlaces.PathPlan plan(ServerLevel level, RoadNet.Node n) {
        double[] a = axes(n);
        double sx = n.x + 0.5 + a[0] * 11.0;
        double sz = n.z + 0.5 + a[1] * 11.0;
        double ex = n.fx + 0.5;
        double ez = n.fz + 0.5;
        double len = Math.hypot(ex - sx, ez - sz);
        if (len < 2.0) {
            return new RoadPlaces.PathPlan(new int[0], new int[0], new short[0], new boolean[0]);
        }

        double dx = (ex - sx) / len;
        double dz = (ez - sz) / len;
        double stop = Math.max(1.0, len - reach(n.type));
        int steps = (int)Math.ceil(stop);
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        RandomState rs = level.getChunkSource().randomState();
        int sea = level.getSeaLevel();
        double[] h = new double[steps + 1];
        boolean[] w = new boolean[steps + 1];

        for (int i = 0; i <= steps; i++) {
            double t = Math.min(i, stop);
            int x = (int)Math.floor(sx + dx * t);
            int z = (int)Math.floor(sz + dz * t);
            int s = gen.getBaseHeight(x, z, Types.WORLD_SURFACE_WG, level, rs);
            if (s <= sea) {
                int floor = gen.getBaseHeight(x, z, Types.OCEAN_FLOOR_WG, level, rs);
                w[i] = s - floor > 0;
            }

            h[i] = s;
        }

        h[0] = n.y;
        h[steps] = n.type == 3 ? Math.max(n.fy, sea) : n.fy;
        double[] sm = (double[])h.clone();

        for (int i = 1; i < steps; i++) {
            double s = 0.0;
            int c = 0;

            for (int j = Math.max(0, i - 2); j <= Math.min(steps, i + 2); j++) {
                s += h[j];
                c++;
            }

            sm[i] = w[i] ? h[i] : s / c;
        }

        for (int pass = 0; pass < 6; pass++) {
            for (int i = 1; i <= steps; i++) {
                sm[i] = Math.max(sm[i - 1] - 0.5, Math.min(sm[i - 1] + 0.5, sm[i]));
            }

            sm[0] = n.y;

            for (int i = steps - 1; i >= 0; i--) {
                sm[i] = Math.max(sm[i + 1] - 0.5, Math.min(sm[i + 1] + 0.5, sm[i]));
            }
        }

        LinkedHashMap<Long, Integer> cells = new LinkedHashMap<>();
        List<int[]> out = new ArrayList<>();

        for (double t = 0.0; t <= stop; t += 0.5) {
            int i = Math.min(steps, (int)Math.round(t));
            short h2 = (short)Math.round(sm[i] * 2.0);

            for (double o = -0.6; o <= 0.61; o += 0.6) {
                int x = (int)Math.floor(sx + dx * t - dz * o);
                int z = (int)Math.floor(sz + dz * t + dx * o);
                long key = BlockPos.asLong(x, 0, z);
                if (cells.putIfAbsent(key, out.size()) == null) {
                    out.add(new int[]{x, z, h2, w[i] ? 1 : 0});
                }
            }
        }

        int m = out.size();
        int[] xs = new int[m];
        int[] zs = new int[m];
        short[] hs = new short[m];
        boolean[] ws = new boolean[m];

        for (int k = 0; k < m; k++) {
            xs[k] = out.get(k)[0];
            zs[k] = out.get(k)[1];
            hs[k] = (short)out.get(k)[2];
            ws[k] = out.get(k)[3] == 1;
        }

        return new RoadPlaces.PathPlan(xs, zs, hs, ws);
    }

    private static void villageGate(RoadBuilder.Painter p, RoadNet.Node n) {
        double[] a = axes(n);
        int gx = (int)Math.floor(n.x + 0.5 + a[0] * 12.0);
        int gz = (int)Math.floor(n.z + 0.5 + a[1] * 12.0);
        int ux = Math.abs(a[0]) >= Math.abs(a[1]) ? (a[0] >= 0.0 ? 1 : -1) : 0;
        int uz = ux == 0 ? (a[1] >= 0.0 ? 1 : -1) : 0;
        RoadPlaces.Frame f = new RoadPlaces.Frame(p, gx, n.y, gz, ux, uz);
        if (f.free(0, 0)) {
            BlockState post = Blocks.SPRUCE_LOG.defaultBlockState();

            for (int s = -1; s <= 1; s += 2) {
                f.set(2 * s, -1, 0, Blocks.COBBLESTONE.defaultBlockState());

                for (int h = 0; h <= 3; h++) {
                    f.set(2 * s, h, 0, post);
                }
            }

            BlockState beam = log(Blocks.SPRUCE_LOG.defaultBlockState(), f.across());

            for (int k = -2; k <= 2; k++) {
                f.set(k, 4, 0, beam);
                f.set(k, 5, 0, bottomSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));
            }

            f.set(-3, 5, 0, bottomSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));
            f.set(3, 5, 0, bottomSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));

            for (int k = 3; k <= 5; k++) {
                f.set(k, 0, 2, Blocks.SPRUCE_FENCE.defaultBlockState());
            }

            f.set(4, 0, 3, Blocks.HAY_BLOCK.defaultBlockState());
            f.set(5, 0, 3, Blocks.HAY_BLOCK.defaultBlockState());
            f.set(-4, 0, 2, Blocks.BARREL.defaultBlockState());
            f.set(-4, 0, 3, Blocks.COMPOSTER.defaultBlockState());
        }
    }

    private static void camp(RoadBuilder.Painter p, RoadNet.Node n) {
        int y = n.fy;
        RoadPlaces.Frame f = frame(p, n, y);
        clearTrees(p, n.fx, n.fz, y, 9, 30);
        flatten(
            p,
            n.fx,
            n.fz,
            y,
            7,
            true,
            (dx, dz) -> dx * dx + dz * dz <= 10 ? 0 : (Math.floorMod(dx * 7 + dz * 13, 9) == 0 ? 2 : 1),
            new BlockState[]{Blocks.COARSE_DIRT.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.PODZOL.defaultBlockState()}
        );
        f.set(0, 0, 0, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));

        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            f.set(o[0], 0, o[1], bottomSlab(Blocks.MOSSY_COBBLESTONE_SLAB.defaultBlockState()));
        }

        BlockState bench = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();

        for (int k = -1; k <= 1; k++) {
            f.set(k, 0, 3, log(bench, f.across()));
            f.set(-3, 0, k, log(bench, f.along()));
            f.set(3, 0, k, log(bench, f.along()));
        }

        table(f, -6, 2, 0, 1);
        table(f, 6, 2, 0, 1);
        table(f, 0, 6, 1, 0);
        f.set(4, 0, -3, Blocks.SPRUCE_FENCE.defaultBlockState());
        f.set(4, 1, -3, Blocks.SPRUCE_PRESSURE_PLATE.defaultBlockState());
        f.set(5, 0, -3, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(-1, 0)));
        f.set(3, 0, -3, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(1, 0)));
        f.set(-4, 0, -3, Blocks.BARREL.defaultBlockState());
        f.set(-5, 0, -3, Blocks.CRAFTING_TABLE.defaultBlockState());
        f.set(-5, 0, -2, Blocks.BARREL.defaultBlockState());
        BlockState wood = log(Blocks.SPRUCE_LOG.defaultBlockState(), f.across());

        for (int k = 0; k < 3; k++) {
            f.set(3 + k, 0, 5, wood);
            if (k < 2) {
                f.set(3 + k, 1, 5, wood);
            }
        }

        int ta = 6;
        int tb = -5;

        for (int h = 0; h <= 1; h++) {
            f.set(ta + 1, h, tb, Blocks.SPRUCE_PLANKS.defaultBlockState());
            f.set(ta, h, tb - 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
            f.set(ta, h, tb + 1, Blocks.SPRUCE_PLANKS.defaultBlockState());
        }

        BlockState door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, f.dir(1, 0));
        f.set(ta - 1, 0, tb, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        f.set(ta - 1, 1, tb, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        f.set(ta, 0, tb, Blocks.COMPOSTER.defaultBlockState());

        for (int da = -1; da <= 1; da++) {
            for (int db = -1; db <= 1; db++) {
                f.set(ta + da, 2, tb + db, bottomSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));
            }
        }

        for (int s = -1; s <= 1; s += 2) {
            f.set(2 * s, 0, -6, Blocks.SPRUCE_FENCE.defaultBlockState());
            f.set(2 * s, 1, -6, Blocks.TORCH.defaultBlockState());
        }

        for (int k = 0; k < 10; k++) {
            double ang = k * Math.PI * 2.0 / 10.0 + 0.3;
            int a = (int)Math.round(Math.cos(ang) * 7.0);
            int b = (int)Math.round(Math.sin(ang) * 7.0);
            if ((b >= -4 || Math.abs(a) >= 3) && f.get(a, 0, b).isAir() && f.get(a, -1, b).is(Blocks.GRASS_BLOCK)) {
                f.set(
                    a,
                    0,
                    b,
                    k % 3 == 0
                        ? Blocks.SWEET_BERRY_BUSH.defaultBlockState()
                        : (k % 3 == 1 ? Blocks.POPPY.defaultBlockState() : Blocks.DANDELION.defaultBlockState())
                );
            }
        }
    }

    private static void table(RoadPlaces.Frame f, int a0, int b0, int da, int db) {
        int ca = -db;
        int cb = da;

        for (int k = 0; k <= 1; k++) {
            int a = a0 + da * k;
            int b = b0 + db * k;
            f.set(a, 0, b, Blocks.SPRUCE_FENCE.defaultBlockState());
            f.set(a, 1, b, Blocks.SPRUCE_PRESSURE_PLATE.defaultBlockState());
            f.set(a + ca, 0, b + cb, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(-ca, -cb)));
            f.set(a - ca, 0, b - cb, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(ca, cb)));
        }
    }

    private static void lake(RoadBuilder.Painter p, RoadNet.Node n) {
        int deck = n.fy;
        RoadPlaces.Frame f = frame(p, n, deck);
        BlockState planks = Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState fence = Blocks.SPRUCE_FENCE.defaultBlockState();

        for (int b = 0; b <= 13; b++) {
            int w = b >= 11 ? 3 : 2;

            for (int a = -w; a <= w; a++) {
                int x = f.wx(a, b);
                int z = f.wz(a, b);
                if (p.inside(x, z) && !p.forbidden(x, deck, z) && !p.built(x, deck, deck + 2, z)) {
                    p.clearAbove(x, deck, z, 4, 6);
                    f.set(a, -1, b, planks);
                    if (Math.abs(a) == w && b % 4 == 1 || b == 13 && Math.abs(a) == w) {
                        for (int yy = deck - 2; yy > deck - 20 && RoadBuilder.hollow(p.get(x, yy, z)); yy--) {
                            p.set(x, yy, z, Blocks.SPRUCE_LOG.defaultBlockState());
                        }
                    }

                    boolean edge = Math.abs(a) == w || b == 13;
                    if (edge && b >= 2) {
                        f.set(a, 0, b, fence);
                    }
                }
            }
        }

        Direction out = f.fwd();
        f.set(-1, 0, 12, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), out));
        f.set(1, 0, 12, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), out));
        int pa = 6;
        int pb = -4;
        if (dry(p.level, f.wx(pa, pb), f.wz(pa, pb)) && dry(p.level, f.wx(pa, pb + 1), f.wz(pa, pb + 1))) {
            flatten(
                p,
                f.wx(pa, pb),
                f.wz(pa, pb),
                deck,
                2,
                false,
                (dx, dz) -> Math.floorMod(dx + dz, 4) == 0 ? 1 : 0,
                new BlockState[]{Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState()}
            );

            for (int k = 0; k <= 1; k++) {
                f.set(pa, 0, pb + k, fence);
                f.set(pa, 1, pb + k, topSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));
                f.set(pa - 1, 0, pb + k, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(1, 0)));
                f.set(pa + 1, 0, pb + k, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(-1, 0)));
            }
        }

        if (dry(p.level, f.wx(-6, -4), f.wz(-6, -4))) {
            flatten(
                p,
                f.wx(-6, -4),
                f.wz(-6, -4),
                deck,
                2,
                false,
                (dx, dz) -> Math.abs(dx) + Math.abs(dz) <= 1 ? 1 : 0,
                new BlockState[]{Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState()}
            );
            f.set(-6, 0, -4, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));

            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                f.set(-6 + o[0], 0, -4 + o[1], bottomSlab(Blocks.MOSSY_COBBLESTONE_SLAB.defaultBlockState()));
            }
        }

        for (int s = -1; s <= 1; s += 2) {
            for (int k = 0; k < 3; k++) {
                int a = s * (4 + k);
                int b = k;
                BlockState below = f.get(a, -1, b);
                if (f.get(a, 0, b).isAir() && (below.is(Blocks.SAND) || below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.DIRT))) {
                    f.set(a, 0, b, Blocks.SUGAR_CANE.defaultBlockState());
                    f.set(a, 1, b, Blocks.SUGAR_CANE.defaultBlockState());
                }
            }
        }

        int[][] pads = new int[][]{{-5, 7}, {5, 9}, {-6, 11}, {4, 14}, {-3, 15}, {6, 5}};

        for (int[] q : pads) {
            int x = f.wx(q[0], q[1]);
            int z = f.wz(q[0], q[1]);
            if (p.inside(x, z)) {
                for (int yy = deck + 1; yy >= deck - 4; yy--) {
                    if (p.get(x, yy, z).is(Blocks.WATER)) {
                        if (p.get(x, yy + 1, z).isAir()) {
                            p.set(x, yy + 1, z, Blocks.LILY_PAD.defaultBlockState());
                        }
                        break;
                    }
                }
            }
        }

        int bx = f.wx(4, 8);
        int bz = f.wz(4, 8);
        if (p.inside(bx, bz)) {
            ServerLevel level = p.level;
            AABB near = new AABB(bx - 24, deck - 16, bz - 24, bx + 24, deck + 16, bz + 24);
            if (level.getEntities((Entity)null, near, e -> e.getTags().contains("domkredit_boat")).isEmpty()) {
                for (int yy = deck + 1; yy >= deck - 4; yy--) {
                    if (p.get(bx, yy, bz).is(Blocks.WATER) && p.get(bx, yy + 1, bz).isAir()) {
                        Boat boat = EntityType.SPRUCE_BOAT.create(level, EntitySpawnReason.COMMAND);
                        if (boat != null) {
                            boat.snapTo(bx + 0.5, yy + 0.9, bz + 0.5, f.fwd().toYRot(), 0.0F);
                            boat.addTag("domkredit_boat");
                            level.addFreshEntity(boat);
                        }
                        break;
                    }
                }
            }
        }
    }

    private static void viewpoint(RoadBuilder.Painter p, RoadNet.Node n) {
        int y = n.fy;
        RoadPlaces.Frame f = frame(p, n, y);
        flatten(
            p,
            n.fx,
            n.fz,
            y,
            4,
            false,
            (dx, dz) -> Math.floorMod(dx * 3 + dz, 4) == 0 ? 1 : 0,
            new BlockState[]{Blocks.COARSE_DIRT.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState()}
        );
        int deck = 6;
        BlockState post = Blocks.SPRUCE_LOG.defaultBlockState();

        for (int a = -3; a <= 3; a += 6) {
            for (int b = -3; b <= 3; b += 6) {
                f.set(a, -1, b, Blocks.COBBLESTONE.defaultBlockState());

                for (int h = 0; h <= 9; h++) {
                    f.set(a, h, b, post);
                }
            }
        }

        for (int a = -3; a <= 3; a++) {
            for (int b = -3; b <= 3; b++) {
                boolean corner = Math.abs(a) == 3 && Math.abs(b) == 3;
                if (!corner && (a != 0 || b != -2)) {
                    f.set(a, 6, b, Blocks.SPRUCE_PLANKS.defaultBlockState());
                }

                if (!corner && (Math.abs(a) == 3 || Math.abs(b) == 3)) {
                    f.set(a, 7, b, Blocks.SPRUCE_FENCE.defaultBlockState());
                }

                f.set(a, 10, b, bottomSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));
            }
        }

        for (int h = 0; h <= 6; h++) {
            f.set(0, h, -3, Blocks.SPRUCE_PLANKS.defaultBlockState());
            f.set(0, h, -2, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, f.dir(0, 1)));
        }

        Direction view = f.fwd();

        for (int a = -1; a <= 1; a++) {
            f.set(a, 7, 0, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), view));
        }

        f.set(0, 7, 2, Blocks.STONE_BRICK_WALL.defaultBlockState());
        f.set(0, 8, 2, Blocks.LIGHTNING_ROD.defaultBlockState().setValue(DirectionalBlock.FACING, view));
        f.set(-2, 7, 2, Blocks.POTTED_RED_TULIP.defaultBlockState());
        f.set(2, 7, 2, Blocks.POTTED_AZALEA.defaultBlockState());
        int tx = f.wx(2, -4);
        int tz = f.wz(2, -4);
        if (p.inside(tx, tz)) {
            int above = Math.max(0, y + 6 + 1 - p.level.getSeaLevel());
            RoadSigns.text(
                p.level, n.name + "\nвысота " + above + " м над морем", tx + 0.5, y + 1.6, tz + 0.5, view.getOpposite().toYRot(), -14787794, -1, 0.9F
            );
        }
    }

    private static void quarry(RoadBuilder.Painter p, RoadNet.Node n) {
        int y = n.fy;
        RoadPlaces.Frame f = frame(p, n, y);

        for (int a = -8; a <= 8; a++) {
            for (int b = -8; b <= 8; b++) {
                int x = f.wx(a, b);
                int z = f.wz(a, b);
                if (p.inside(x, z) && !p.forbidden(x, y, z) && !p.built(x, y - 9, y + 3, z)) {
                    int ring = Math.max(Math.abs(a), Math.abs(b));
                    if (ring == 8) {
                        p.clearAbove(x, y, z, 8, 12);
                        p.fillBelow(x, y - 2, z, 20);
                        p.set(x, y - 1, z, Blocks.COARSE_DIRT.defaultBlockState());
                        if (b != -8 || a != 0 && a != 1) {
                            p.set(x, y, z, Blocks.SPRUCE_FENCE.defaultBlockState());
                        }
                    } else {
                        int depth = ring >= 7 ? 2 : (ring >= 5 ? 4 : (ring >= 3 ? 6 : 8));
                        boolean stair = (a == 0 || a == 1) && b < 0 && b >= -7;
                        if (stair) {
                            depth = Math.min(depth, b + 8);
                        }

                        p.clearAbove(x, y - depth, z, depth + 8, 12);
                        int hash = Math.floorMod(a * 31 + b * 17, 23);
                        BlockState rock = hash == 0
                            ? Blocks.COAL_ORE.defaultBlockState()
                            : (
                                hash == 5
                                    ? Blocks.COPPER_ORE.defaultBlockState()
                                    : (
                                        hash % 5 == 1
                                            ? Blocks.ANDESITE.defaultBlockState()
                                            : (
                                                hash % 7 == 2
                                                    ? Blocks.GRANITE.defaultBlockState()
                                                    : (hash % 6 == 3 ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.STONE.defaultBlockState())
                                            )
                                    )
                            );
                        p.set(x, y - depth - 1, z, stair ? Blocks.STONE_BRICKS.defaultBlockState() : rock);

                        for (int yy = y - depth; yy < y; yy++) {
                            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                                int nx = x + o[0];
                                int nz = z + o[1];
                                if (p.inside(nx, nz) && RoadBuilder.terrain(p.get(nx, yy, nz)) && !p.get(nx, yy, nz).is(Blocks.STONE)) {
                                    p.set(nx, yy, nz, Blocks.STONE.defaultBlockState());
                                }
                            }
                        }

                        if (stair) {
                            p.set(x, y - depth, z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, f.dir(0, -1)));
                        }
                    }
                }
            }
        }

        BlockState rail = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, f.across() == Axis.X ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH);

        for (int a = -5; a <= 5; a++) {
            f.set(a, -2, 7, rail);
        }

        int ma = 10;
        flatten(p, f.wx(ma, 0), f.wz(ma, 0), y, 1, false, (dx, dz) -> 0, new BlockState[]{Blocks.COARSE_DIRT.defaultBlockState()});
        flatten(p, f.wx(7, -11), f.wz(7, -11), y, 1, false, (dx, dz) -> 0, new BlockState[]{Blocks.COARSE_DIRT.defaultBlockState()});
        flatten(p, f.wx(-7, 10), f.wz(-7, 10), y, 1, false, (dx, dz) -> 0, new BlockState[]{Blocks.COARSE_DIRT.defaultBlockState()});

        for (int h = 0; h <= 6; h++) {
            f.set(ma, h, 0, Blocks.SPRUCE_LOG.defaultBlockState());
        }

        f.set(ma, -1, 0, Blocks.COBBLESTONE.defaultBlockState());
        BlockState boom = log(Blocks.SPRUCE_LOG.defaultBlockState(), f.across());

        for (int a = 3; a <= 12; a++) {
            if (a != ma) {
                f.set(a, 7, 0, boom);
            }
        }

        f.set(12, 6, 0, Blocks.COBBLESTONE.defaultBlockState());
        f.set(11, 6, 0, Blocks.COBBLESTONE.defaultBlockState());

        for (int h = 6; h >= 2; h--) {
            f.set(3, h, 0, Blocks.IRON_CHAIN.defaultBlockState());
        }

        f.set(3, 1, 0, Blocks.BARREL.defaultBlockState());
        int sa = -11;
        int sb = -1;

        for (int da = 0; da <= 3; da++) {
            for (int db = 0; db <= 2; db++) {
                int a = sa + da;
                int b = sb + db;
                int x = f.wx(a, b);
                int z = f.wz(a, b);
                if (p.inside(x, z) && !p.forbidden(x, y, z) && !p.built(x, y - 1, y + 3, z)) {
                    p.clearAbove(x, y, z, 6, 12);
                    p.fillBelow(x, y - 2, z, 20);
                    f.set(a, -1, b, Blocks.SPRUCE_PLANKS.defaultBlockState());
                    boolean wall = da == 0 || da == 3 || db == 0 || db == 2;

                    for (int h = 0; h <= 2; h++) {
                        f.set(a, h, b, wall ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    }

                    f.set(a, 3, b, bottomSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));
                }
            }
        }

        BlockState door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, f.dir(1, 0));
        f.set(sa + 3, 0, sb + 1, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        f.set(sa + 3, 1, sb + 1, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        f.set(sa + 1, 1, sb, Blocks.GLASS_PANE.defaultBlockState());
        f.set(sa + 1, 0, sb + 1, Blocks.CRAFTING_TABLE.defaultBlockState());
        f.set(sa + 2, 0, sb + 1, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(-1, 0)));
        pile(f, 7, -11, Blocks.COBBLESTONE.defaultBlockState());
        pile(f, -7, 10, Blocks.GRAVEL.defaultBlockState());
    }

    public static void quarryStairs(RoadBuilder.Painter p, RoadNet.Node n) {
        int y = n.fy;
        RoadPlaces.Frame f = frame(p, n, y);

        for (int a = 0; a <= 1; a++) {
            if ((f.free(a, -8) || stairOk(f.get(a, 0, -8))) && stairOk(f.get(a, 0, -8))) {
                f.set(a, 0, -8, Blocks.AIR.defaultBlockState());
            }

            for (int b = -7; b <= -1; b++) {
                int depth = b + 8;
                int x = f.wx(a, b);
                int z = f.wz(a, b);
                if (p.inside(x, z) && !p.forbidden(x, y, z)) {
                    BlockState want = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, f.dir(0, -1));
                    if (!f.get(a, -depth, b).equals(want) && stairOk(f.get(a, -depth, b)) && stairOk(f.get(a, -depth - 1, b))) {
                        for (int h = -depth + 1; h <= 3; h++) {
                            if (stairOk(f.get(a, h, b))) {
                                f.set(a, h, b, Blocks.AIR.defaultBlockState());
                            }
                        }

                        f.set(a, -depth - 1, b, Blocks.STONE_BRICKS.defaultBlockState());
                        f.set(a, -depth, b, want);
                    }
                }
            }
        }
    }

    private static boolean stairOk(BlockState s) {
        return RoadBuilder.natural(s)
            || s.is(Blocks.SPRUCE_FENCE)
            || s.is(Blocks.SPRUCE_SLAB)
            || s.is(Blocks.SPRUCE_PLANKS)
            || s.is(Blocks.COARSE_DIRT)
            || s.is(Blocks.DIRT_PATH)
            || s.is(Blocks.STONE_BRICKS)
            || s.is(Blocks.STONE_BRICK_STAIRS)
            || s.is(Blocks.RAIL);
    }

    private static void pile(RoadPlaces.Frame f, int a0, int b0, BlockState s) {
        for (int da = -1; da <= 1; da++) {
            for (int db = -1; db <= 1; db++) {
                if (f.free(a0 + da, b0 + db) && f.get(a0 + da, 0, b0 + db).isAir()) {
                    f.set(a0 + da, 0, b0 + db, s);
                }
            }
        }

        f.set(a0, 1, b0, s);
    }

    private static void police(RoadBuilder.Painter p, RoadNet.Node n) {
        if (com.mavmavcat.domkredit.law.PoliceHouse.replaced(p.level.getServer())) {
            return;
        }

        int y = n.fy;
        RoadPlaces.Frame f = frame(p, n, y);
        flatten(p, n.fx, n.fz, y, 5, false, (dx, dz) -> 0, new BlockState[]{Blocks.POLISHED_ANDESITE.defaultBlockState()});

        for (int a = -3; a <= 3; a++) {
            for (int b = -3; b <= 3; b++) {
                boolean wall = Math.max(Math.abs(a), Math.abs(b)) == 3;
                f.set(a, 3, b, Blocks.SMOOTH_STONE.defaultBlockState());
                if (!wall) {
                    f.set(a, -1, b, Blocks.SPRUCE_PLANKS.defaultBlockState());
                } else {
                    boolean corner = Math.abs(a) == 3 && Math.abs(b) == 3;

                    for (int h = 0; h < 3; h++) {
                        BlockState st = h == 2
                            ? Blocks.BLUE_CONCRETE.defaultBlockState()
                            : (h == 1 && !corner && (a + b) % 2 != 0 ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.WHITE_CONCRETE.defaultBlockState());
                        f.set(a, h, b, st);
                    }
                }
            }
        }

        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, f.dir(0, -1));
        f.set(0, 0, -3, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        f.set(0, 1, -3, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        f.set(-1, 0, 1, topSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));
        f.set(0, 0, 1, topSlab(Blocks.SPRUCE_SLAB.defaultBlockState()));
        f.set(0, 0, 2, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(0, -1)));
        f.set(2, 0, 2, Blocks.BARREL.defaultBlockState());
        f.set(2, 1, 2, Blocks.BARREL.defaultBlockState());
        f.set(-2, 0, 2, Blocks.BOOKSHELF.defaultBlockState());
        f.set(2, 0, -1, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(-1, 0)));
        f.set(2, 0, 0, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(-1, 0)));

        for (int h = 0; h <= 5; h++) {
            f.set(-5, h, -4, Blocks.SPRUCE_FENCE.defaultBlockState());
        }

        f.set(-5, -1, -4, Blocks.STONE_BRICKS.defaultBlockState());
        f.set(-4, 5, -4, Blocks.BLUE_WOOL.defaultBlockState());
        f.set(-3, 5, -4, Blocks.BLUE_WOOL.defaultBlockState());
        f.set(-4, 4, -4, Blocks.WHITE_WOOL.defaultBlockState());
        f.set(-3, 4, -4, Blocks.WHITE_WOOL.defaultBlockState());

        for (int side = -1; side <= 1; side += 2) {
            for (int k = 2; k <= 3; k++) {
                f.set(side * k, -1, -4, Blocks.GRASS_BLOCK.defaultBlockState());
                f.set(side * k, 0, -4, k == 2 ? Blocks.RED_TULIP.defaultBlockState() : Blocks.OXEYE_DAISY.defaultBlockState());
            }

            f.set(side * 4, 0, 4, Blocks.FLOWERING_AZALEA.defaultBlockState());
        }

        f.set(4, 0, -5, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(0, 1)));
        f.set(5, 0, -5, stairs(Blocks.SPRUCE_STAIRS.defaultBlockState(), f.dir(0, 1)));

        for (int a = -1; a <= 1; a++) {
            f.set(a, 2, -4, topSlab(Blocks.SMOOTH_STONE_SLAB.defaultBlockState()));
        }
    }

    private record Frame(RoadBuilder.Painter p, int x, int y, int z, int ux, int uz) {
        int wx(int a, int b) {
            return this.x - this.uz * a + this.ux * b;
        }

        int wz(int a, int b) {
            return this.z + this.ux * a + this.uz * b;
        }

        void set(int a, int h, int b, BlockState s) {
            this.p.set(this.wx(a, b), this.y + h, this.wz(a, b), s);
        }

        BlockState get(int a, int h, int b) {
            return this.p.get(this.wx(a, b), this.y + h, this.wz(a, b));
        }

        boolean free(int a, int b) {
            int x0 = this.wx(a, b);
            int z0 = this.wz(a, b);
            return this.p.inside(x0, z0) && !this.p.forbidden(x0, this.y, z0) && !this.p.built(x0, this.y - 1, this.y + 3, z0);
        }

        Direction dir(int da, int db) {
            return RoadPlaces.dir(-this.uz * da + this.ux * db, this.ux * da + this.uz * db);
        }

        Direction fwd() {
            return this.dir(0, 1);
        }

        Axis across() {
            return this.uz != 0 ? Axis.X : Axis.Z;
        }

        Axis along() {
            return this.uz != 0 ? Axis.Z : Axis.X;
        }
    }

    private record PathPlan(int[] xs, int[] zs, short[] h2, boolean[] water) {
    }
}

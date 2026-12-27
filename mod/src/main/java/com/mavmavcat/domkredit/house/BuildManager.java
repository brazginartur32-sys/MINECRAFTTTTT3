package com.mavmavcat.domkredit.house;

import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.bank.BankData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public final class BuildManager {
    private static final int SET_FLAGS = 18;
    private static final int CLEAR_FLAGS = 50;
    private static final Map<UUID, BuildManager.Pending> PENDING = new HashMap<>();
    private static final List<BuildManager.Job> JOBS = new ArrayList<>();
    private static final Map<Integer, Blueprint> BUILT = new HashMap<>();

    private BuildManager() {
    }

    public static Rotation rotation(int rot) {
        return switch (rot & 3) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    public static int rotationFor(Direction playerFacing) {
        return switch (playerFacing) {
            case SOUTH -> 0;
            case WEST -> 1;
            case NORTH -> 2;
            case EAST -> 3;
            default -> 0;
        };
    }

    public static BlockPos toWorld(BlockPos origin, int rot, Blueprint b, int lx, int ly, int lz) {
        int x = lx - b.width / 2;
        int z = lz;
        int rx;
        int rz;
        switch (rot & 3) {
            case 1:
                rx = -z;
                rz = x;
                break;
            case 2:
                rx = -x;
                rz = -z;
                break;
            case 3:
                rx = z;
                rz = -x;
                break;
            default:
                rx = x;
                rz = z;
        }

        return origin.offset(rx, ly, rz);
    }

    public static ResourceKey<Level> dimensionKey(String id) {
        return ResourceKey.create(Registries.DIMENSION, Identifier.parse(id));
    }

    public static ServerLevel levelOf(MinecraftServer server, BankData.OwnedHouse h) {
        ServerLevel l = server.getLevel(dimensionKey(h.dimension));
        return l == null ? server.overworld() : l;
    }

    public static BoundingBox bounds(Blueprint b, BlockPos origin, int rot) {
        BlockPos a = toWorld(origin, rot, b, 0, b.minY, 0);
        BlockPos c = toWorld(origin, rot, b, b.width - 1, b.height, b.depth - 1);
        return BoundingBox.fromCorners(a, c);
    }

    public static String overlap(MinecraftServer server, String dim, Blueprint b, BlockPos origin, int rot, int selfId) {
        BoundingBox box = bounds(b, origin, rot);
        BankData data = BankData.get(server);

        for (BankData.OwnedHouse h : data.houses) {
            if (h.id != selfId
                && h.placed
                && h.dimension.equals(dim)
                && box.intersects(bounds(HouseType.byId(h.type).blueprint(h.furnished), h.origin, h.rotation))) {
                return HouseType.byId(h.type).title;
            }
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.state == 9 && s.dimension.equals(dim) && box.intersects(BoundingBox.fromCorners(s.min, s.max))) {
                return "зарегистрированный дом №" + s.number;
            }
        }

        return null;
    }

    /** Дороги, метро, железная дорога, места на карте и деревни: дом поверх них не ставится. null — место свободно. */
    public static String taken(ServerLevel level, Blueprint b, BlockPos origin, int rot) {
        if (level != level.getServer().overworld()) {
            return null;
        }

        BoundingBox box = bounds(b, origin, rot);
        com.mavmavcat.domkredit.road.RoadNet roads = com.mavmavcat.domkredit.road.RoadService.ready(level.getServer());
        if (roads != null) {
            for (com.mavmavcat.domkredit.road.RoadNet.Node n : roads.nodes) {
                int[] q = n.type == 7 ? null : com.mavmavcat.domkredit.road.RoadPlaces.bounds(roads, n);
                if (q != null && box.maxX() >= q[0] && box.minX() <= q[2] && box.maxZ() >= q[1] && box.minZ() <= q[3]) {
                    return "место «" + n.name + "»";
                }
            }
        }

        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                if (com.mavmavcat.domkredit.rail.RailService.reserved(x, box.minY(), z)) {
                    return "железная дорога и трасса до границы";
                }

                for (int y = box.minY(); y <= box.maxY(); y++) {
                    if (com.mavmavcat.domkredit.road.RoadService.protects(x, y, z)) {
                        return "дорога";
                    }

                    if (com.mavmavcat.domkredit.metro.MetroService.guarded(x, y, z)) {
                        return "метро";
                    }
                }
            }
        }

        for (int x = box.minX(); x <= box.maxX() + 3; x += 4) {
            for (int z = box.minZ(); z <= box.maxZ() + 3; z += 4) {
                BlockPos q = new BlockPos(Math.min(x, box.maxX()), origin.getY() + 1, Math.min(z, box.maxZ()));
                if (level.structureManager().getStructureWithPieceAt(q, net.minecraft.tags.StructureTags.VILLAGE).isValid()) {
                    return "деревня";
                }
            }
        }

        return null;
    }

    public static BuildManager.Pending pending(ServerPlayer p) {
        BuildManager.Pending pd = PENDING.get(p.getUUID());
        if (pd != null && pd.expires < p.level().getGameTime()) {
            PENDING.remove(p.getUUID());
            return null;
        } else {
            return pd;
        }
    }

    public static void setPending(ServerPlayer p, BuildManager.Pending pd) {
        PENDING.put(p.getUUID(), pd);
        showOutline(p, pd);
    }

    public static void clearPending(ServerPlayer p) {
        PENDING.remove(p.getUUID());
    }

    private static void showOutline(ServerPlayer p, BuildManager.Pending pd) {
        BankData.OwnedHouse h = BankData.get(p.level().getServer()).house(pd.houseId);
        if (h != null) {
            Blueprint b = HouseType.byId(h.type).blueprint(h.furnished);
            ServerLevel level = p.level();
            int[][] corners = new int[][]{{0, 0}, {b.width - 1, 0}, {b.width - 1, b.depth - 1}, {0, b.depth - 1}};

            for (int i = 0; i < 4; i++) {
                int[] a = corners[i];
                int[] c = corners[(i + 1) % 4];
                int steps = Math.max(Math.abs(c[0] - a[0]), Math.abs(c[1] - a[1]));

                for (int s = 0; s <= steps; s++) {
                    int lx = a[0] + Integer.signum(c[0] - a[0]) * s;
                    int lz = a[1] + Integer.signum(c[1] - a[1]) * s;
                    BlockPos w = toWorld(pd.pos, pd.rotation, b, lx, 1, lz);
                    level.sendParticles(p, ParticleTypes.HAPPY_VILLAGER, true, false, w.getX() + 0.5, w.getY() + 0.2, w.getZ() + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
                }

                for (int y = 1; y < b.height; y++) {
                    BlockPos w = toWorld(pd.pos, pd.rotation, b, a[0], y, a[1]);
                    level.sendParticles(p, ParticleTypes.END_ROD, true, false, w.getX() + 0.5, w.getY() + 0.5, w.getZ() + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
                }
            }

            BlockPos door = toWorld(pd.pos, pd.rotation, b, b.width / 2, 1, 0);
            level.sendParticles(p, ParticleTypes.HEART, true, false, door.getX() + 0.5, door.getY() + 0.5, door.getZ() + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    public static void reset() {
        JOBS.clear();
        PENDING.clear();
        BUILT.clear();
    }

    public static boolean isBuilding(int houseId) {
        for (BuildManager.Job j : JOBS) {
            if (j.houseId == houseId) {
                return true;
            }
        }

        return false;
    }

    public static void start(ServerLevel level, BankData.OwnedHouse h, boolean full, Consumer<Integer> onDone) {
        start(level, h.id, full ? HouseType.byId(h.type).blueprint(h.furnished) : blueprintOf(level, h), h.origin, h.rotation, full, onDone);
    }

    public static Blueprint blueprintOf(ServerLevel level, BankData.OwnedHouse h) {
        Blueprint design = HouseType.byId(h.type).blueprint(h.furnished);
        if (h.snapshot != null) {
            return BUILT.computeIfAbsent(h.id, k -> Blueprint.load(h.snapshot, level.registryAccess().lookupOrThrow(Registries.BLOCK)));
        }

        if (h.placed && !h.building && level.isLoaded(h.origin) && level.isLoaded(toWorld(h.origin, h.rotation, design, design.width - 1, 0, design.depth - 1))
            )
         {
            Blueprint snap = new Blueprint(design.width, design.height, design.depth);
            Rotation back = rotation(4 - (h.rotation & 3));

            for (int x = 0; x < design.width; x++) {
                for (int y = design.minY; y <= design.height; y++) {
                    for (int z = 0; z < design.depth; z++) {
                        BlockState s = level.getBlockState(toWorld(h.origin, h.rotation, design, x, y, z));
                        if (!s.isAir() && (design.has(x, y, z) || y >= 1)) {
                            snap.set(x, y, z, s.rotate(back));
                        }
                    }
                }
            }

            h.snapshot = snap.save();
            BankData.get(level.getServer()).setDirty();
            BUILT.put(h.id, snap);
            return snap;
        } else {
            return design;
        }
    }

    public static void updateSnapshot(BankData.OwnedHouse h, Blueprint snap) {
        h.snapshot = snap.save();
        BUILT.put(h.id, snap);
    }

    public static void remember(BankData.OwnedHouse h) {
        Blueprint design = HouseType.byId(h.type).blueprint(h.furnished);
        h.snapshot = design.save();
        BUILT.put(h.id, design);
    }

    public static void start(ServerLevel level, int id, Blueprint b, BlockPos origin, int rot, boolean full, Consumer<Integer> onDone) {
        Rotation rotation = rotation(rot);
        BoundingBox around = bounds(b, origin, rot);
        com.mavmavcat.domkredit.war.WarService.settle(level, around.minX() - 1, around.minZ() - 1, around.maxX() + 1, around.maxZ() + 1);
        BuildManager.Job job = new BuildManager.Job(level, id, j -> onDone.accept(j.place.size()));
        BankData.OwnedHouse h = new BankData.OwnedHouse();
        h.origin = origin;
        h.rotation = rot;
        if (full) {
            for (int ly = b.height; ly >= 1; ly--) {
                for (int lx = 0; lx < b.width; lx++) {
                    for (int lz = 0; lz < b.depth; lz++) {
                        if (!b.has(lx, ly, lz)) {
                            BlockPos w = toWorld(h.origin, h.rotation, b, lx, ly, lz);
                            if (!level.getBlockState(w).isAir()) {
                                job.clear.add(new BuildManager.Op(w, Blocks.AIR.defaultBlockState()));
                            }
                        }
                    }
                }
            }

            for (int lx = 0; lx < b.width; lx++) {
                for (int lz = 0; lz < b.depth; lz++) {
                    int lowest = Integer.MAX_VALUE;

                    for (int ly = b.minY; ly <= 0; ly++) {
                        if (b.has(lx, ly, lz)) {
                            lowest = ly;
                            break;
                        }
                    }

                    if (lowest != Integer.MAX_VALUE) {
                        for (int d = 1; d <= 8; d++) {
                            BlockPos w = toWorld(h.origin, h.rotation, b, lx, lowest - d, lz);
                            BlockState s = level.getBlockState(w);
                            if (!s.canBeReplaced()) {
                                break;
                            }

                            job.support.add(new BuildManager.Op(w, (d <= 2 ? Blocks.DIRT : Blocks.STONE).defaultBlockState()));
                        }
                    }
                }
            }
        }

        List<BuildManager.Op> ops = new ArrayList<>();
        b.forEach(
            (lx, ly, lzx, state) -> {
                BlockPos wx = toWorld(h.origin, h.rotation, b, lx, ly, lzx);
                BlockState target = state.rotate(rotation);
                ops.add(new BuildManager.Op(wx, target));
                Block block = target.getBlock();
                boolean furniture = Furniture.isFurniture(target);
                if (furniture) {
                    job.furniture.add(wx);
                }

                if (block instanceof StairBlock
                    || block instanceof CrossCollisionBlock
                    || block instanceof WallBlock
                    || block instanceof FenceGateBlock
                    || furniture) {
                    job.shapes.add(wx);
                }
            }
        );
        ops.sort(Comparator.<BuildManager.Op>comparingInt(ox -> phase(ox.state)).thenComparingInt(ox -> ox.pos.getY()));

        for (BuildManager.Op o : ops) {
            BlockState cur = level.getBlockState(o.pos);
            if ((full || !movable(o.state)) && (full ? !cur.equals(o.state) : !sameKind(cur, o.state))) {
                job.place.add(o);
            }
        }

        job.perTick = Math.max(10, job.place.size() / 180);
        JOBS.add(job);
    }

    private static int phase(BlockState s) {
        if (s.getBlock() instanceof LiquidBlock) {
            return 2;
        } else {
            return Furniture.isFurniture(s) ? 1 : 0;
        }
    }

    public static void tick(MinecraftServer server) {
        Iterator<BuildManager.Job> it = JOBS.iterator();

        while (it.hasNext()) {
            BuildManager.Job j = it.next();
            boolean[] done = new boolean[1];
            BuildCleanup.run(() -> done[0] = step(j));
            if (done[0]) {
                it.remove();
                j.onDone.accept(j);
            }
        }
    }

    private static boolean step(BuildManager.Job j) {
        ServerLevel level = j.level;
        switch (j.stage) {
            case 0:
                int n = 0;

                while (j.index < j.clear.size() && n++ < 400) {
                    BuildManager.Op o = j.clear.get(j.index++);
                    level.setBlock(o.pos, o.state, 50);
                }

                if (j.index >= j.clear.size()) {
                    j.stage = 1;
                    j.index = 0;
                }
                break;
            case 1:
                for (BuildManager.Op o : j.support) {
                    level.setBlock(o.pos, o.state, 18);
                }

                j.stage = 2;
                break;
            case 2:
                BuildManager.Op last = null;
                int placed = 0;

                while (j.index < j.place.size() && placed++ < j.perTick) {
                    last = j.place.get(j.index++);
                    level.setBlock(last.pos, last.state, 18);
                }

                if (last != null) {
                    level.sendParticles(ParticleTypes.CLOUD, last.pos.getX() + 0.5, last.pos.getY() + 0.5, last.pos.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0.01);
                    if (level.getGameTime() % 3L == 0L) {
                        level.playSound(null, last.pos, last.state.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.7F, 0.9F);
                    }
                }

                if (j.index >= j.place.size()) {
                    j.stage = 3;
                }
                break;
            default:
                for (int pass = 0; pass < 2; pass++) {
                    for (BlockPos p : j.shapes) {
                        BlockState s = level.getBlockState(p);
                        BlockState u = Block.updateFromNeighbourShapes(s, level, p);
                        if (!u.equals(s) && !u.isAir()) {
                            level.setBlock(p, u, 18);
                        }
                    }
                }

                if (!j.furniture.isEmpty()) {
                    Furniture.wire(level, j.furniture);
                }

                return true;
        }

        return false;
    }

    public static boolean movable(BlockState s) {
        return Furniture.isFurniture(s)
            || s.getBlock() instanceof BedBlock
            || s.getBlock() instanceof CarpetBlock
            || s.is(ModBlocks.SOCKET)
            || s.is(ModBlocks.ROUTER)
            || s.getBlock() instanceof FlowerPotBlock;
    }

    public static boolean sameKind(BlockState world, BlockState design) {
        if (world.is(design.getBlock())) {
            return true;
        } else {
            return design.is(Blocks.WATER) && world.is(Blocks.ICE) ? true : soil(world) && soil(design);
        }
    }

    private static boolean soil(BlockState s) {
        return s.is(Blocks.GRASS_BLOCK)
            || s.is(Blocks.DIRT)
            || s.is(Blocks.COARSE_DIRT)
            || s.is(Blocks.DIRT_PATH)
            || s.is(Blocks.PODZOL)
            || s.is(Blocks.MYCELIUM)
            || s.is(Blocks.FARMLAND)
            || s.is(Blocks.ROOTED_DIRT);
    }

    public static int damage(ServerLevel level, BankData.OwnedHouse h) {
        return !h.placed ? 0 : damage(level, blueprintOf(level, h), h.origin, h.rotation);
    }

    public static int damage(ServerLevel level, Blueprint b, BlockPos origin, int rot) {
        BankData.OwnedHouse h = new BankData.OwnedHouse();
        h.origin = origin;
        h.rotation = rot;
        BlockPos probe = toWorld(h.origin, h.rotation, b, b.width / 2, 0, b.depth / 2);
        if (level.isLoaded(probe) && level.isLoaded(h.origin)) {
            int[] missing = new int[]{0};
            b.forEach((lx, ly, lz, state) -> {
                if (!movable(state)) {
                    BlockPos w = toWorld(h.origin, h.rotation, b, lx, ly, lz);
                    if (!sameKind(level.getBlockState(w), state)) {
                        missing[0]++;
                    }
                }
            });
            return missing[0];
        } else {
            return -1;
        }
    }

    private static final class Job {
        final ServerLevel level;
        final int houseId;
        final List<BuildManager.Op> clear = new ArrayList<>();
        final List<BuildManager.Op> support = new ArrayList<>();
        final List<BuildManager.Op> place = new ArrayList<>();
        final List<BlockPos> shapes = new ArrayList<>();
        final List<BlockPos> furniture = new ArrayList<>();
        final Consumer<BuildManager.Job> onDone;
        int stage;
        int index;
        int perTick;

        Job(ServerLevel level, int houseId, Consumer<BuildManager.Job> onDone) {
            this.level = level;
            this.houseId = houseId;
            this.onDone = onDone;
        }
    }

    private record Op(BlockPos pos, BlockState state) {
    }

    public record Pending(int houseId, BlockPos pos, int rotation, long expires) {
    }
}

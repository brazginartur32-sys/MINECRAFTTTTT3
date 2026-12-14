package com.mavmavcat.domkredit.house;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.power.SocketBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class LanternCleanup {
    public static final int VERSION = 5;

    private LanternCleanup() {
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 7) {
            BankData data = BankData.get(server);

            for (BankData.OwnedHouse h : data.houses) {
                if (h.lanternVersion < 5 && h.placed && !h.building && !BuildManager.isBuilding(h.id)) {
                    ServerLevel level = BuildManager.levelOf(server, h);
                    if (level != null && loaded(level, h)) {
                        int n = h.lanternVersion < 2 ? clean(level, h) : 0;
                        if (h.lanternVersion < 3) {
                            n += villaBedroom(level, h);
                        }

                        if (h.lanternVersion < 4) {
                            n += rods(level, h);
                            n += sockets(level, h);
                        }

                        if (h.lanternVersion < 5) {
                            n += fixSockets(level, h);
                        }

                        h.lanternVersion = 5;
                        data.setDirty();
                        if (n > 0) {
                            LawService.forget(h.id);
                        }
                    }
                }
            }
        }
    }

    private static boolean loaded(ServerLevel level, BankData.OwnedHouse h) {
        Blueprint d = HouseType.byId(h.type).blueprint(h.furnished);

        for (int[] c : new int[][]{{0, 0}, {d.width - 1, 0}, {0, d.depth - 1}, {d.width - 1, d.depth - 1}}) {
            if (!level.isLoaded(BuildManager.toWorld(h.origin, h.rotation, d, c[0], 0, c[1]))) {
                return false;
            }
        }

        return true;
    }

    static boolean lantern(BlockState s) {
        return s.is(Blocks.LANTERN) || s.is(Blocks.SOUL_LANTERN);
    }

    static boolean chain(BlockState s) {
        return !s.isAir() && BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("chain");
    }

    static boolean post(BlockState s) {
        return s.is(BlockTags.FENCES) || s.is(BlockTags.WALLS);
    }

    public static int clean(ServerLevel level, BankData.OwnedHouse h) {
        Blueprint snap = BuildManager.blueprintOf(level, h);
        List<int[]> found = new ArrayList<>();
        snap.forEach((xx, yx, zx, st) -> {
            if (lantern(st)) {
                found.add(new int[]{xx, yx, zx, st.getValue(BlockStateProperties.HANGING) ? 1 : 0});
            }
        });
        if (found.isEmpty()) {
            return 0;
        }

        BlockState rod = ceilingLight();
        List<BlockPos> lit = new ArrayList<>();

        for (int[] f : found) {
            int x = f[0];
            int z = f[2];
            if (f[3] == 1) {
                int top = f[1];

                while (chain(snap.get(x, top + 1, z))) {
                    top++;
                }

                for (int y = f[1]; y <= top; y++) {
                    remove(level, h, snap, x, y, z);
                }

                BlockPos topW = BuildManager.toWorld(h.origin, h.rotation, snap, x, top, z);
                if (!level.getBlockState(topW.above()).isAir() && level.getBlockState(topW).isAir()) {
                    if (rod != null) {
                        level.setBlock(topW, rod.rotate(BuildManager.rotation(h.rotation & 3)), 3);
                        snap.set(x, top, z, rod);
                        lit.add(topW);
                    } else if (snap.has(x, top + 1, z) && level.getBlockState(topW.above()).getBlock() == snap.get(x, top + 1, z).getBlock()) {
                        level.setBlock(topW.above(), Blocks.SEA_LANTERN.defaultBlockState(), 3);
                        snap.set(x, top + 1, z, Blocks.SEA_LANTERN.defaultBlockState());
                    }
                }
            } else {
                remove(level, h, snap, x, f[1], z);
                int bottom = f[1];

                while (post(snap.get(x, bottom - 1, z))) {
                    bottom--;
                }

                int height = f[1] - bottom;
                if (height >= 2 && !joined(snap, x, bottom, z)) {
                    for (int y = bottom; y < f[1]; y++) {
                        remove(level, h, snap, x, y, z);
                    }
                }
            }
        }

        BuildManager.updateSnapshot(h, snap);
        if (!lit.isEmpty()) {
            wire(level, h, snap);
        }

        return found.size();
    }

    static int villaBedroom(ServerLevel level, BankData.OwnedHouse h) {
        if (HouseType.byId(h.type) == HouseType.VILLA && h.furnished) {
            Blueprint snap = BuildManager.blueprintOf(level, h);
            Blueprint design = HouseType.VILLA.blueprint(true);
            Rotation rot = BuildManager.rotation(h.rotation & 3);
            List<int[]> cells = new ArrayList<>();

            for (int x = 19; x <= 20; x++) {
                for (int z = 10; z <= 12; z++) {
                    cells.add(new int[]{x, 6, z});
                }
            }

            List<int[]> changed = new ArrayList<>();

            for (int[] c : cells) {
                BlockState old = snap.get(c[0], c[1], c[2]);
                BlockState now = design.get(c[0], c[1], c[2]);
                if (old != null && (now == null || old.getBlock() != now.getBlock())) {
                    BlockPos w = BuildManager.toWorld(h.origin, h.rotation, snap, c[0], c[1], c[2]);
                    BlockState cur = level.getBlockState(w);
                    if (cur.getBlock() == old.getBlock()) {
                        level.setBlock(w, Blocks.AIR.defaultBlockState(), 18);
                        changed.add(c);
                    }
                }
            }

            for (int[] c : changed) {
                BlockState now = design.get(c[0], c[1], c[2]);
                BlockPos w = BuildManager.toWorld(h.origin, h.rotation, snap, c[0], c[1], c[2]);
                if (now != null) {
                    level.setBlock(w, now.rotate(rot), 3);
                }

                snap.set(c[0], c[1], c[2], now);
            }

            if (!changed.isEmpty()) {
                BuildManager.updateSnapshot(h, snap);
            }

            return changed.size();
        } else {
            return 0;
        }
    }

    private static BlockState ceilingLight() {
        return Furniture.state("light_ceiling_light", "face=ceiling,facing=north");
    }

    static int rods(ServerLevel level, BankData.OwnedHouse h) {
        Blueprint snap = BuildManager.blueprintOf(level, h);
        List<int[]> found = new ArrayList<>();
        snap.forEach((xx, yx, zx, st) -> {
            if (st.is(Blocks.END_ROD)) {
                found.add(new int[]{xx, yx, zx, st.getValue(BlockStateProperties.FACING).ordinal()});
            }
        });
        if (found.isEmpty()) {
            return 0;
        }

        Rotation rot = BuildManager.rotation(h.rotation & 3);
        boolean lights = false;

        for (int[] f : found) {
            int x = f[0];
            int y = f[1];
            int z = f[2];
            Direction facing = Direction.values()[f[3]];
            BlockPos w = BuildManager.toWorld(h.origin, h.rotation, snap, x, y, z);
            boolean stillThere = level.getBlockState(w).is(Blocks.END_ROD);
            if (stillThere) {
                level.setBlock(w, Blocks.AIR.defaultBlockState(), 3);
            }

            snap.set(x, y, z, (BlockState)null);
            if (stillThere) {
                BlockState light = null;
                if (facing == Direction.DOWN) {
                    light = ceilingLight();
                    if (light == null) {
                        flush(level, h, snap, x, y + 1, z);
                    }
                } else if (facing.getAxis().isHorizontal()) {
                    light = Furniture.state("light_ceiling_light", "face=wall,facing=" + facing.getSerializedName());
                    if (light == null) {
                        flush(level, h, snap, x - facing.getStepX(), y, z - facing.getStepZ());
                    }
                } else {
                    flush(level, h, snap, x, y - 1, z);
                }

                if (light != null) {
                    level.setBlock(w, light.rotate(rot), 3);
                    snap.set(x, y, z, light);
                    lights = true;
                }
            }
        }

        BuildManager.updateSnapshot(h, snap);
        if (lights) {
            wire(level, h, snap);
        }

        return found.size();
    }

    private static void flush(ServerLevel level, BankData.OwnedHouse h, Blueprint snap, int x, int y, int z) {
        if (snap.has(x, y, z)) {
            BlockPos w = BuildManager.toWorld(h.origin, h.rotation, snap, x, y, z);
            if (level.getBlockState(w).getBlock() == snap.get(x, y, z).getBlock()) {
                level.setBlock(w, Blocks.SEA_LANTERN.defaultBlockState(), 3);
                snap.set(x, y, z, Blocks.SEA_LANTERN.defaultBlockState());
            }
        }
    }

    private static void wire(ServerLevel level, BankData.OwnedHouse h, Blueprint snap) {
        List<BlockPos> all = new ArrayList<>();
        snap.forEach((x, y, z, st) -> {
            if (Furniture.isFurniture(st)) {
                all.add(BuildManager.toWorld(h.origin, h.rotation, snap, x, y, z));
            }
        });
        Furniture.wire(level, all);
    }

    static int sockets(ServerLevel level, BankData.OwnedHouse h) {
        if (HouseType.byId(h.type).isGazebo()) {
            return 0;
        }

        Blueprint snap = BuildManager.blueprintOf(level, h);
        boolean[] has = new boolean[]{false};
        snap.forEach((x, y, z, st) -> has[0] |= st.is(ModBlocks.SOCKET));
        if (has[0]) {
            return 0;
        }

        Rotation rot = BuildManager.rotation(h.rotation & 3);
        int n = 0;

        for (HouseSockets.Spot s : HouseSockets.spots(snap)) {
            if (!snap.has(s.x(), s.y(), s.z())) {
                BlockPos w = BuildManager.toWorld(h.origin, h.rotation, snap, s.x(), s.y(), s.z());
                Direction back = s.facing().getOpposite();
                BlockPos wallW = BuildManager.toWorld(h.origin, h.rotation, snap, s.x() + back.getStepX(), s.y(), s.z() + back.getStepZ());
                if (level.getBlockState(w).isAir() && HouseSockets.wall(level, wallW)) {
                    BlockState socket = HouseSockets.socket(s.facing());
                    level.setBlock(w, socket.rotate(rot), 3);
                    snap.set(s.x(), s.y(), s.z(), socket);
                    n++;
                }
            }
        }

        if (n > 0) {
            BuildManager.updateSnapshot(h, snap);
        }

        return n;
    }

    static int fixSockets(ServerLevel level, BankData.OwnedHouse h) {
        if (HouseType.byId(h.type).isGazebo()) {
            return 0;
        }

        Blueprint snap = BuildManager.blueprintOf(level, h);
        Rotation rot = BuildManager.rotation(h.rotation & 3);
        List<int[]> cells = new ArrayList<>();
        snap.forEach((x, y, z, st) -> {
            if (st.is(ModBlocks.SOCKET)) {
                cells.add(new int[]{x, y, z});
            }
        });
        int n = 0;

        for (int[] c : cells) {
            BlockPos w = BuildManager.toWorld(h.origin, h.rotation, snap, c[0], c[1], c[2]);
            BlockState cur = level.getBlockState(w);
            if (cur.is(ModBlocks.SOCKET) && !cur.getValue(SocketBlock.CHARGER) && cur.getValue(SocketBlock.DEVICE) == SocketBlock.Device.NONE) {
                BlockPos wallW = w.relative(cur.getValue(SocketBlock.FACING).getOpposite());
                if (!HouseSockets.wall(level, wallW) || HouseSockets.nearWet(snap, c[0], c[1], c[2])) {
                    level.setBlock(w, Blocks.AIR.defaultBlockState(), 3);
                    snap.set(c[0], c[1], c[2], Blocks.AIR.defaultBlockState());
                    n++;
                }
            }
        }

        if (n == 0) {
            return 0;
        }

        for (HouseSockets.Spot s : HouseSockets.spots(snap)) {
            if (!snap.has(s.x(), s.y(), s.z()) && !socketNear(snap, s.x(), s.y(), s.z())) {
                BlockPos w = BuildManager.toWorld(h.origin, h.rotation, snap, s.x(), s.y(), s.z());
                Direction back = s.facing().getOpposite();
                BlockPos wallW = BuildManager.toWorld(h.origin, h.rotation, snap, s.x() + back.getStepX(), s.y(), s.z() + back.getStepZ());
                if (level.getBlockState(w).isAir() && HouseSockets.wall(level, wallW)) {
                    BlockState socket = HouseSockets.socket(s.facing());
                    level.setBlock(w, socket.rotate(rot), 3);
                    snap.set(s.x(), s.y(), s.z(), socket);
                }
            }
        }

        BuildManager.updateSnapshot(h, snap);
        return n;
    }

    private static boolean socketNear(Blueprint snap, int x, int y, int z) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    if (snap.get(x + dx, y + dy, z + dz).is(ModBlocks.SOCKET)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static boolean joined(Blueprint snap, int x, int y, int z) {
        return post(snap.get(x + 1, y, z)) || post(snap.get(x - 1, y, z)) || post(snap.get(x, y, z + 1)) || post(snap.get(x, y, z - 1));
    }

    private static void remove(ServerLevel level, BankData.OwnedHouse h, Blueprint snap, int x, int y, int z) {
        BlockState built = snap.get(x, y, z);
        BlockPos w = BuildManager.toWorld(h.origin, h.rotation, snap, x, y, z);
        BlockState cur = level.getBlockState(w);
        if (!built.isAir() && cur.getBlock() == built.getBlock()) {
            level.setBlock(w, Blocks.AIR.defaultBlockState(), 3);
        }

        snap.set(x, y, z, (BlockState)null);
    }
}

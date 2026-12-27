package com.mavmavcat.domkredit.house;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Direction.Axis;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

public final class Blueprint {
    public final int width;
    public final int height;
    public final int depth;
    public int minY = 0;
    private final Map<Long, BlockState> blocks = new LinkedHashMap<>();

    public Blueprint(int width, int height, int depth) {
        this.width = width;
        this.height = height;
        this.depth = depth;
    }

    private static long key(int x, int y, int z) {
        return BlockPos.asLong(x, y, z);
    }

    public void set(int x, int y, int z, BlockState state) {
        if (state != null && !state.isAir()) {
            this.blocks.put(key(x, y, z), state);
        } else {
            this.blocks.remove(key(x, y, z));
        }

        if (y < this.minY) {
            this.minY = y;
        }
    }

    /** Пустота под землёй: обычный воздух там при стройке заменяется грунтом. */
    public void hollow(int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    this.blocks.put(key(x, y, z), Blocks.CAVE_AIR.defaultBlockState());
                    this.minY = Math.min(this.minY, y);
                }
            }
        }
    }

    public void set(int x, int y, int z, Block block) {
        this.set(x, y, z, block.defaultBlockState());
    }

    public void air(int x, int y, int z) {
        this.blocks.remove(key(x, y, z));
    }

    public BlockState get(int x, int y, int z) {
        BlockState s = this.blocks.get(key(x, y, z));
        return s == null ? Blocks.AIR.defaultBlockState() : s;
    }

    public boolean has(int x, int y, int z) {
        return this.blocks.containsKey(key(x, y, z));
    }

    public int size() {
        return this.blocks.size();
    }

    public void forEach(Blueprint.Visitor v) {
        for (Entry<Long, BlockState> e : this.blocks.entrySet()) {
            long k = e.getKey();
            v.accept(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k), e.getValue());
        }
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    this.set(x, y, z, state);
                }
            }
        }
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        this.fill(x1, y1, z1, x2, y2, z2, block.defaultBlockState());
    }

    public void clear(int x1, int y1, int z1, int x2, int y2, int z2) {
        this.fill(x1, y1, z1, x2, y2, z2, (BlockState)null);
    }

    public void walls(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                this.set(x, y, z1, state);
                this.set(x, y, z2, state);
            }

            for (int z = z1; z <= z2; z++) {
                this.set(x1, y, z, state);
                this.set(x2, y, z, state);
            }
        }
    }

    public void walls(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        this.walls(x1, y1, z1, x2, y2, z2, block.defaultBlockState());
    }

    public static Blueprint snapshot(Level level, BlockPos min, BlockPos max) {
        Blueprint b = new Blueprint(max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1);

        for (int x = 0; x < b.width; x++) {
            for (int y = 0; y < b.height; y++) {
                for (int z = 0; z < b.depth; z++) {
                    BlockState s = level.getBlockState(min.offset(x, y, z));
                    if (!s.isAir()) {
                        b.set(x, y, z, s);
                    }
                }
            }
        }

        return b;
    }

    public BlockPos snapshotOrigin(BlockPos min) {
        return min.offset(this.width / 2, 0, 0);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("w", this.width);
        tag.putInt("h", this.height);
        tag.putInt("d", this.depth);
        tag.putInt("minY", this.minY);
        List<BlockState> palette = new ArrayList<>();
        Map<BlockState, Integer> index = new HashMap<>();
        int[] data = new int[this.blocks.size() * 2];
        int i = 0;

        for (Entry<Long, BlockState> e : this.blocks.entrySet()) {
            long k = e.getKey();
            int packed = BlockPos.getX(k) | BlockPos.getY(k) - this.minY << 10 | BlockPos.getZ(k) << 20;
            Integer id = index.get(e.getValue());
            if (id == null) {
                id = palette.size();
                palette.add(e.getValue());
                index.put(e.getValue(), id);
            }

            data[i++] = packed;
            data[i++] = id;
        }

        ListTag pal = new ListTag();

        for (BlockState s : palette) {
            pal.add(NbtUtils.writeBlockState(s));
        }

        tag.put("palette", pal);
        tag.putIntArray("data", data);
        return tag;
    }

    public static Blueprint load(CompoundTag tag, HolderGetter<Block> blocks) {
        Blueprint b = new Blueprint(tag.getIntOr("w", 1), tag.getIntOr("h", 1), tag.getIntOr("d", 1));
        int baseY = tag.getIntOr("minY", 0);
        List<BlockState> palette = new ArrayList<>();

        for (Tag t : tag.getListOrEmpty("palette")) {
            if (t instanceof CompoundTag c) {
                palette.add(NbtUtils.readBlockState(blocks, c));
            }
        }

        int[] data = tag.getIntArray("data").orElse(new int[0]);

        for (int i = 0; i + 1 < data.length; i += 2) {
            int p = data[i];
            int id = data[i + 1];
            if (id >= 0 && id < palette.size()) {
                b.set(p & 1023, (p >> 10 & 1023) + baseY, p >> 20 & 1023, palette.get(id));
            }
        }

        return b;
    }

    public static BlockState facing(Block block, Direction dir) {
        BlockState s = block.defaultBlockState();
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && dir.getAxis().isHorizontal()) {
            return s.setValue(BlockStateProperties.HORIZONTAL_FACING, dir);
        } else {
            return s.hasProperty(BlockStateProperties.FACING) ? s.setValue(BlockStateProperties.FACING, dir) : s;
        }
    }

    public static BlockState stairs(Block block, Direction dir) {
        return facing(block, dir);
    }

    public static BlockState stairsTop(Block block, Direction dir) {
        return facing(block, dir).setValue(BlockStateProperties.HALF, Half.TOP);
    }

    public static BlockState slab(Block block, boolean top) {
        return block.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }

    public static BlockState log(Block block, Axis axis) {
        return block.defaultBlockState().setValue(BlockStateProperties.AXIS, axis);
    }

    public static BlockState trapdoor(Block block, Direction dir, boolean top, boolean open) {
        return facing(block, dir).setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM).setValue(BlockStateProperties.OPEN, open);
    }

    public static BlockState lantern(boolean hanging) {
        return Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, hanging);
    }

    public static BlockState lit(Block block) {
        BlockState s = block.defaultBlockState();
        return s.hasProperty(BlockStateProperties.LIT) ? s.setValue(BlockStateProperties.LIT, true) : s;
    }

    public static BlockState candles(Block candle, int count) {
        return candle.defaultBlockState().setValue(BlockStateProperties.CANDLES, count).setValue(BlockStateProperties.LIT, true);
    }

    public static BlockState leaves(Block block) {
        return block.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true);
    }

    public static BlockState waterCauldron() {
        return Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3);
    }

    public void door(int x, int y, int z, Block door, Direction facing, boolean rightHinge) {
        BlockState lower = facing(door, facing)
            .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)
            .setValue(BlockStateProperties.DOOR_HINGE, rightHinge ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT);
        this.set(x, y, z, lower);
        this.set(x, y + 1, z, lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    public void bed(int x, int y, int z, Block bed, Direction facing) {
        BlockState foot = facing(bed, facing).setValue(BlockStateProperties.BED_PART, BedPart.FOOT);
        this.set(x, y, z, foot);
        this.set(x + facing.getStepX(), y, z + facing.getStepZ(), foot.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
    }

    public void crown(int x, int y, int z, int r, Block leaf, boolean cutCorners) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!cutCorners || r <= 0 || Math.abs(dx) != r || Math.abs(dz) != r) {
                    int xx = x + dx;
                    int zz = z + dz;
                    if (xx >= 0 && zz >= 0 && xx < this.width && zz < this.depth && !this.has(xx, y, zz)) {
                        this.set(xx, y, zz, leaves(leaf));
                    }
                }
            }
        }
    }

    public void tallPlant(int x, int y, int z, Block plant) {
        BlockState lower = plant.defaultBlockState();
        if (lower.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            this.set(x, y, z, lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
            this.set(x, y + 1, z, lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        } else {
            this.set(x, y, z, lower);
        }
    }

    public void postTable(int x, int y, int z, Block fence, Block plate) {
        this.set(x, y, z, fence);
        this.set(x, y + 1, z, plate);
    }

    public void gableRoofX(
        int x1, int x2, int zFront, int zBack, int y0, Block stairs, BlockState ridge, BlockState gable, int gableX1, int gableX2, int zWall1, int zWall2
    ) {
        int rows = zBack - zFront + 1;
        int levels = rows / 2;

        for (int i = 0; i < levels; i++) {
            int y = y0 + i;

            for (int x = x1; x <= x2; x++) {
                this.set(x, y, zFront + i, stairs(stairs, Direction.SOUTH));
                this.set(x, y, zBack - i, stairs(stairs, Direction.NORTH));
            }
        }

        if (rows % 2 == 1) {
            int zc = zFront + levels;

            for (int x = x1; x <= x2; x++) {
                this.set(x, y0 + levels, zc, ridge);
            }
        }

        if (gable != null) {
            int i = 0;

            while (true) {
                int za = zWall1 + i;
                int zb = zWall2 - i;
                if (za > zb) {
                    break;
                }

                for (int z = za; z <= zb; z++) {
                    this.set(gableX1, y0 + i, z, gable);
                    this.set(gableX2, y0 + i, z, gable);
                }

                i++;
            }
        }
    }

    public void gableRoofZ(
        int xLeft, int xRight, int z1, int z2, int y0, Block stairs, BlockState ridge, BlockState gable, int gableZ1, int gableZ2, int xWall1, int xWall2
    ) {
        int cols = xRight - xLeft + 1;
        int levels = cols / 2;

        for (int i = 0; i < levels; i++) {
            int y = y0 + i;

            for (int z = z1; z <= z2; z++) {
                this.set(xLeft + i, y, z, stairs(stairs, Direction.EAST));
                this.set(xRight - i, y, z, stairs(stairs, Direction.WEST));
            }
        }

        if (cols % 2 == 1) {
            int xc = xLeft + levels;

            for (int z = z1; z <= z2; z++) {
                this.set(xc, y0 + levels, z, ridge);
            }
        }

        if (gable != null) {
            int i = 0;

            while (true) {
                int xa = xWall1 + i;
                int xb = xWall2 - i;
                if (xa > xb) {
                    break;
                }

                for (int x = xa; x <= xb; x++) {
                    this.set(x, y0 + i, gableZ1, gable);
                    this.set(x, y0 + i, gableZ2, gable);
                }

                i++;
            }
        }
    }

    public void hipRoof(int x1, int x2, int z1, int z2, int y0, Block stairs, BlockState ridge, BlockState fill) {
        int i = 0;

        while (true) {
            int ax = x1 + i;
            int bx = x2 - i;
            int az = z1 + i;
            int bz = z2 - i;
            int y = y0 + i;
            if (ax > bx || az > bz) {
                break;
            }

            if (ax == bx || az == bz) {
                this.fill(ax, y, az, bx, y, bz, ridge);
                break;
            }

            for (int x = ax; x <= bx; x++) {
                this.set(x, y, az, stairs(stairs, Direction.SOUTH));
                this.set(x, y, bz, stairs(stairs, Direction.NORTH));
            }

            for (int z = az + 1; z < bz; z++) {
                this.set(ax, y, z, stairs(stairs, Direction.EAST));
                this.set(bx, y, z, stairs(stairs, Direction.WEST));
            }

            if (fill != null && i > 0) {
                this.fill(ax + 1, y - 1, az + 1, bx - 1, y - 1, bz - 1, fill);
            }

            i++;
        }
    }

    public void windowZ(int x1, int x2, int y1, int y2, int z, BlockState pane) {
        this.fill(x1, y1, z, x2, y2, z, pane);
    }

    public void windowX(int x, int y1, int y2, int z1, int z2, BlockState pane) {
        this.fill(x, y1, z1, x, y2, z2, pane);
    }

    public interface Visitor {
        void accept(int var1, int var2, int var3, BlockState var4);
    }
}

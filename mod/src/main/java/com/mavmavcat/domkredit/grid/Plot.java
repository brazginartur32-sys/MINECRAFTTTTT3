package com.mavmavcat.domkredit.grid;

import com.mavmavcat.domkredit.ChunkReady;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.road.RoadBuilder;
import com.mavmavcat.domkredit.road.RoadService;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;

/**
 * Участок с одной постройкой по чертежу: ставится столбцами, вокруг земля плавно сходится с рельефом.
 *
 * <p>Чертёж: u — вдоль фасада, t — вглубь (t=0 — фасад), y=0 — уровень земли. x, z — угол участка с наименьшими координатами,
 * turn: 0 — фасад на север, 1 — восток, 2 — юг, 3 — запад.
 */
public record Plot(Blueprint b, int w, int d, int h, int x, int y, int z, int turn, int skirt) {
    public static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    public int sizeX() {
        return this.turn % 2 == 0 ? this.w : this.d;
    }

    public int sizeZ() {
        return this.turn % 2 == 0 ? this.d : this.w;
    }

    public int wx(int u, int t) {
        return switch (this.turn) {
            case 0 -> this.x + u;
            case 1 -> this.x + this.d - 1 - t;
            case 2 -> this.x + this.w - 1 - u;
            default -> this.x + t;
        };
    }

    public int wz(int u, int t) {
        return switch (this.turn) {
            case 0 -> this.z + t;
            case 1 -> this.z + u;
            case 2 -> this.z + this.d - 1 - t;
            default -> this.z + this.w - 1 - u;
        };
    }

    public BlockPos at(int u, int y, int t) {
        return new BlockPos(this.wx(u, t), this.y + y, this.wz(u, t));
    }

    /** Направление в мире для направления чертежа. */
    public Direction dir(Direction local) {
        return this.rotation().rotate(local);
    }

    public Rotation rotation() {
        return switch (this.turn) {
            case 0 -> Rotation.NONE;
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            default -> Rotation.COUNTERCLOCKWISE_90;
        };
    }

    public int columns() {
        return (this.sizeX() + this.skirt * 2) * (this.sizeZ() + this.skirt * 2);
    }

    /** Все чанки участка (и соседние) в памяти; если нет — просит загрузить. */
    public boolean load(ServerLevel level, TicketType ticket) {
        boolean all = true;
        int now = level.getServer().getTickCount();
        for (int cx = this.x - this.skirt >> 4; cx <= this.x + this.sizeX() + this.skirt >> 4; cx++) {
            for (int cz = this.z - this.skirt >> 4; cz <= this.z + this.sizeZ() + this.skirt >> 4; cz++) {
                boolean ready = ChunkReady.ready(level, ChunkPos.asLong(cx, cz));
                all &= ready;
                if (ticket != null && now % (ready ? 40 : 20) == 3) {
                    level.getChunkSource().addTicketWithRadius(ticket, new ChunkPos(cx, cz), 2);
                }
            }
        }

        return all;
    }

    /** На площадке только природа (кроме клеток, которые разрешает own): ни построек, ни сундуков. */
    public boolean natural(ServerLevel level, int margin, BiPredicate<Integer, Integer> own) {
        int alien = 0;
        MutableBlockPos m = new MutableBlockPos();
        for (int qx = this.x - margin; qx < this.x + this.sizeX() + margin; qx++) {
            for (int qz = this.z - margin; qz < this.z + this.sizeZ() + margin; qz++) {
                if (own != null && own.test(qx, qz)) {
                    continue;
                }

                int top = level.getHeight(Types.WORLD_SURFACE, qx, qz);
                int ground = level.getHeight(Types.OCEAN_FLOOR, qx, qz);
                for (int q = Math.min(this.y, ground) - 3; q <= top; q++) {
                    BlockState s = level.getBlockState(m.set(qx, q, qz));
                    if (s.hasBlockEntity() && !s.is(Blocks.BEE_NEST)) {
                        return false;
                    }

                    if (!RoadBuilder.natural(s) && !s.is(Blocks.MOSS_BLOCK) && ++alien > 4) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    /** Столбец номер i (0…columns()-1). */
    public void column(ServerLevel level, int i) {
        int n = this.sizeX() + this.skirt * 2;
        this.column(level, this.x - this.skirt + i % n, this.z - this.skirt + i / n);
    }

    private int[] cell(int qx, int qz) {
        int i = qx - this.x;
        int j = qz - this.z;
        return switch (this.turn) {
            case 0 -> new int[]{i, j};
            case 1 -> new int[]{j, this.d - 1 - i};
            case 2 -> new int[]{this.w - 1 - i, this.d - 1 - j};
            default -> new int[]{this.w - 1 - j, i};
        };
    }

    private void column(ServerLevel level, int qx, int qz) {
        int out = Math.max(Math.max(this.x - qx, qx - (this.x + this.sizeX() - 1)), Math.max(this.z - qz, qz - (this.z + this.sizeZ() - 1)));
        MutableBlockPos m = new MutableBlockPos();
        int top = level.getHeight(Types.WORLD_SURFACE, qx, qz) + 1;
        if (out > 0) {
            this.slope(level, qx, qz, out, top, m);
            return;
        }

        int[] c = this.cell(qx, qz);
        Rotation r = this.rotation();
        for (int q = Math.max(top, this.y + this.h); q >= this.y + this.b.minY; q--) {
            BlockState want = this.b.get(c[0], q - this.y, c[1]);
            BlockState have = level.getBlockState(m.set(qx, q, qz));
            if (want.isAir() && q <= this.y && !want.is(Blocks.CAVE_AIR)) {
                want = have.isSolidRender() && RoadBuilder.natural(have) ? have : Blocks.DIRT.defaultBlockState();
            }

            want = want.rotate(r);
            if (want != have) {
                level.setBlock(m, want, FLAGS);
            }
        }

        // фундамент до твёрдой земли
        for (int q = this.y + this.b.minY - 1; q >= this.y - 24; q--) {
            BlockState have = level.getBlockState(m.set(qx, q, qz));
            if (have.isSolidRender()) {
                if (q < this.y - 3) {
                    break;
                }
            } else {
                level.setBlock(m, Blocks.STONE.defaultBlockState(), FLAGS);
            }
        }
    }

    /** Склон вокруг площадки: не круче блока на блок, с дёрном сверху. Дороги, площадки и чужие постройки не трогает. */
    private void slope(ServerLevel level, int qx, int qz, int out, int top, MutableBlockPos m) {
        if (RoadService.footprint(qx, qz) >= 0) {
            return;
        }

        int g = top;
        BlockState turf = null;
        while (g > this.y - 40) {
            BlockState s = level.getBlockState(m.set(qx, g, qz));
            if (!s.isAir() && !RoadBuilder.natural(s)) {
                return;
            }

            if (!RoadBuilder.vegetation(s) && !s.isAir() && s.getFluidState().isEmpty()) {
                turf = s;
                break;
            }

            g--;
        }

        if (turf == null) {
            return;
        }

        int hi = this.y + Math.max(0, out - 1);
        int lo = this.y - out + 1;
        if (g > hi) {
            for (int q = top; q > hi; q--) {
                if (!level.getBlockState(m.set(qx, q, qz)).isAir()) {
                    level.setBlock(m, Blocks.AIR.defaultBlockState(), FLAGS);
                }
            }

            BlockState s = level.getBlockState(m.set(qx, hi, qz));
            if (s.is(Blocks.DIRT) || s.isAir()) {
                level.setBlock(m, Blocks.GRASS_BLOCK.defaultBlockState(), FLAGS);
            } else if (turf.is(Blocks.GRASS_BLOCK) && !s.is(Blocks.GRASS_BLOCK)) {
                level.setBlock(m, turf, FLAGS);
            }
        } else if (g < lo) {
            for (int q = g; q < lo; q++) {
                level.setBlock(m.set(qx, q, qz), Blocks.DIRT.defaultBlockState(), FLAGS);
            }

            boolean sandy = turf.is(Blocks.SAND) || turf.is(Blocks.GRAVEL);
            level.setBlock(m.set(qx, lo, qz), sandy ? turf : Blocks.GRASS_BLOCK.defaultBlockState(), FLAGS);
        }

        // деревья у самой постройки убираем: ветки торчали бы внутрь
        if (out <= 3) {
            for (int q = top + 1; q > Math.max(lo, Math.min(g, hi)); q--) {
                BlockState s = level.getBlockState(m.set(qx, q, qz));
                if (!s.isAir() && RoadBuilder.vegetation(s)) {
                    level.setBlock(m, Blocks.AIR.defaultBlockState(), FLAGS);
                }
            }
        }
    }
}

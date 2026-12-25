package com.mavmavcat.domkredit.rail;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

public final class RailStations {
    public static final int HALF = 20;
    public static final int FRONT = 10;
    public static final int DEPTH = 12;
    public static final int WALL = 8;
    public static final int KASSA_A0 = -15;
    public static final int KASSA_A1 = -7;
    public static final int BOARD_HALF = 5;
    public static final int SQUARE = 11;

    private RailStations() {
    }

    static void home(ServerLevel level, int x, int z, int a, int w, int top, Direction along, Direction out, MutableBlockPos pos, List<Runnable> later) {
        for (int h = -1; h <= 18; h++) {
            BlockState st = homeBlock(a, w, h, along, out);
            if (st != null) {
                pos.set(x, top + h, z);
                RailBuilder.put(level, pos, st, 2);
            }
        }

        if (w >= -1 && w <= 13 && Math.abs(a) <= 20) {
            for (int y = top - 2; y > top - 14; y--) {
                pos.set(x, y, z);
                BlockState cur = level.getBlockState(pos);
                if (!cur.isAir() && !cur.canBeReplaced() && !cur.liquid()) {
                    break;
                }

                RailBuilder.put(level, pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
        }

        if (w == 13 && a == 0) {
            BlockPos sp = new BlockPos(x, top + 5, z);
            later.add(() -> sign(level, sp, out, "ВОКЗАЛ", "Кредитоград-", "Пассажирский"));
        }

        if (w == 8 && a == -11) {
            BlockPos sp = new BlockPos(x, top + 4, z);
            later.add(() -> sign(level, sp, out.getOpposite(), "", "КАССЫ", "билеты"));
        }
    }

    static void square(ServerLevel level, int x, int z, int a, int w, int top, Direction out, MutableBlockPos pos, List<Runnable> later) {
        int aa = Math.abs(a);
        int d = w - 12;
        boolean edge = aa == 23 || d == 11;

        for (int y = top - 1; y > top - 12; y--) {
            pos.set(x, y, z);
            BlockState cur = level.getBlockState(pos);
            if (!cur.isAir() && !cur.canBeReplaced() && !cur.liquid() && !(cur.getBlock() instanceof LeavesBlock)) {
                break;
            }

            RailBuilder.put(level, pos, y == top - 1 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.DIRT.defaultBlockState(), 2);
        }

        for (int h = 1; h <= 9; h++) {
            pos.set(x, top + h, z);
            if (!level.getBlockState(pos).isAir()) {
                RailBuilder.put(level, pos, Blocks.AIR.defaultBlockState(), 2);
            }
        }

        pos.set(x, top, z);
        boolean bed = d == 10 && aa >= 4 && aa <= 21;
        BlockState floor = edge
            ? Blocks.STONE_BRICKS.defaultBlockState()
            : (
                bed
                    ? Blocks.GRASS_BLOCK.defaultBlockState()
                    : (
                        aa <= 1
                            ? Blocks.POLISHED_DIORITE.defaultBlockState()
                            : ((a + w & 1) == 0 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState())
                    )
            );
        RailBuilder.put(level, pos, floor, 2);
        if (edge && (aa > 1 || d != 11)) {
            pos.set(x, top + 1, z);
            RailBuilder.put(level, pos, Blocks.STONE_BRICK_WALL.defaultBlockState(), 2);
        }

        if (bed) {
            BlockState[] flowers = new BlockState[]{
                Blocks.POPPY.defaultBlockState(),
                Blocks.CORNFLOWER.defaultBlockState(),
                Blocks.DANDELION.defaultBlockState(),
                Blocks.AZURE_BLUET.defaultBlockState(),
                Blocks.OXEYE_DAISY.defaultBlockState()
            };
            pos.set(x, top + 1, z);
            RailBuilder.put(level, pos, flowers[Math.floorMod(a, flowers.length)], 2);
        }

        if (d == 6 && (aa == 6 || aa == 14)) {
            for (int h = 1; h <= 3; h++) {
                pos.set(x, top + h, z);
                RailBuilder.put(level, pos, Blocks.DARK_OAK_FENCE.defaultBlockState(), 2);
            }

            pos.set(x, top + 4, z);
            RailBuilder.put(level, pos, Blocks.LANTERN.defaultBlockState(), 2);
        }

        if (d == 3 && aa >= 9 && aa <= 11) {
            pos.set(x, top + 1, z);
            RailBuilder.put(level, pos, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, out.getOpposite()), 2);
        }

        if (d == 8 && aa == 21) {
            BlockPos base = new BlockPos(x, top + 1, z);
            later.add(() -> tubTree(level, base));
        }
    }

    private static void tubTree(ServerLevel level, BlockPos base) {
        MutableBlockPos p = new MutableBlockPos();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    p.set(base.getX() + dx, base.getY(), base.getZ() + dz);
                    RailBuilder.put(level, p, Blocks.STONE_BRICK_WALL.defaultBlockState(), 2);
                }
            }
        }

        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

        for (int h = 0; h < 4; h++) {
            p.set(base.getX(), base.getY() + h, base.getZ());
            RailBuilder.put(level, p, log, 2);
        }

        for (int h = 2; h <= 5; h++) {
            int r = h <= 3 ? 2 : 1;

            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) <= r + 1 && (dx != 0 || dz != 0 || h >= 4)) {
                        p.set(base.getX() + dx, base.getY() + h, base.getZ() + dz);
                        if (level.getBlockState(p).isAir()) {
                            RailBuilder.put(level, p, leaf, 2);
                        }
                    }
                }
            }
        }
    }

    private static BlockState homeBlock(int a, int w, int h, Direction along, Direction out) {
        int aa = Math.abs(a);
        boolean inside = aa < 20 && w > 0 && w < 12;
        boolean perimeter = aa <= 20 && w >= 0 && w <= 12 && !inside;
        boolean tower = aa <= 3 && w >= 8 && w <= 12;
        if (aa > 21 || w < -1 || w > 13) {
            return null;
        }

        if (w != -1 && w != 13) {
            if (aa == 21) {
                return null;
            }

            if (h == -1) {
                return Blocks.STONE_BRICKS.defaultBlockState();
            }

            if (h == 0) {
                return (a + w & 1) == 0 ? Blocks.WHITE_CONCRETE.defaultBlockState() : Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
            }

            if (tower && h > 8) {
                return towerBlock(a, w, h);
            }

            if (h == 8) {
                return Blocks.SMOOTH_STONE.defaultBlockState();
            }

            if (h == 9) {
                return perimeter ? Blocks.STONE_BRICK_WALL.defaultBlockState() : null;
            }

            if (h > 9) {
                return null;
            }

            if (perimeter) {
                boolean door = aa <= 1 && (w == 0 || w == 12) && h <= 3;
                if (door) {
                    return Blocks.AIR.defaultBlockState();
                }

                boolean pilaster = aa % 5 == 0 || aa == 20 || w == 0 && aa == 2 || w == 12 && aa == 2;
                if (h == 1) {
                    return Blocks.STONE_BRICKS.defaultBlockState();
                }

                if (pilaster) {
                    return Blocks.POLISHED_ANDESITE.defaultBlockState();
                }

                if (h == 7) {
                    return Blocks.GRAY_CONCRETE.defaultBlockState();
                }

                if (w != 0 || aa > 5 || h != 4 && h != 5) {
                    if (aa < 20 && (w == 0 || w == 12) && h >= 2 && h <= 5) {
                        return Blocks.GLASS_PANE.defaultBlockState();
                    } else {
                        return aa == 20 && w > 0 && w < 12 && h >= 2 && h <= 5 && w % 3 != 0
                            ? Blocks.GLASS_PANE.defaultBlockState()
                            : Blocks.WHITE_TERRACOTTA.defaultBlockState();
                    }
                } else {
                    return Blocks.BLACK_CONCRETE.defaultBlockState();
                }
            } else {
                if (h == 7 && aa % 6 == 3 && w == 6) {
                    return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
                }

                if (a >= -15 && a <= -7) {
                    if (w == 9) {
                        if (h == 1) {
                            return Blocks.SMOOTH_QUARTZ.defaultBlockState();
                        }

                        if (h == 2) {
                            return Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
                        }

                        if (h == 3) {
                            return Blocks.GLASS_PANE.defaultBlockState();
                        }

                        if (h == 4) {
                            return Blocks.SPRUCE_PLANKS.defaultBlockState();
                        }
                    }

                    if (w > 9 && h == 1 && (a - -15) % 3 == 1) {
                        return Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, out);
                    }
                }

                return h == 1 && a >= 2 && a <= 17 && (w == 4 || w == 7) && a % 5 != 1
                    ? Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, out)
                    : Blocks.AIR.defaultBlockState();
            }
        } else if (h == 0 && aa <= 20) {
            return Blocks.POLISHED_ANDESITE.defaultBlockState();
        } else {
            return h > 0 && h < 6 ? Blocks.AIR.defaultBlockState() : null;
        }
    }

    private static BlockState towerBlock(int a, int w, int h) {
        int aa = Math.abs(a);
        int top = 15;
        boolean wall = aa == 3 || w == 8 || w == 12;
        if (h <= top) {
            if (!wall) {
                return h == top ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
            } else if (w == 12 && aa <= 1 && h >= 11 && h <= 13) {
                return Blocks.SMOOTH_QUARTZ.defaultBlockState();
            } else if (aa != 3 || w != 8 && w != 12) {
                return h == top ? Blocks.GRAY_CONCRETE.defaultBlockState() : Blocks.WHITE_TERRACOTTA.defaultBlockState();
            } else {
                return Blocks.POLISHED_ANDESITE.defaultBlockState();
            }
        } else {
            int r = 3 - (h - top - 1);
            if (r >= 0) {
                return aa <= r && Math.abs(w - 10) <= r ? Blocks.DARK_PRISMARINE.defaultBlockState() : null;
            } else {
                return h <= top + 6 && aa == 0 && w == 10 ? Blocks.LIGHTNING_ROD.defaultBlockState() : null;
            }
        }
    }

    private static void sign(ServerLevel level, BlockPos pos, Direction face, String l0, String l1, String l2) {
        RailBuilder.put(level, pos, Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, face), 3);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sb) {
            sb.setText(
                sb.getFrontText()
                    .setMessage(0, Component.literal(l0))
                    .setMessage(1, Component.literal(l1))
                    .setMessage(2, Component.literal(l2))
                    .setHasGlowingText(true),
                true
            );
            sb.setChanged();
        }
    }

    static void border(ServerLevel level, int x, int z, int a, int w, int top, Direction out, MutableBlockPos pos, List<Runnable> later) {
        for (int h = -1; h <= 16; h++) {
            BlockState st = borderBlock(a, w, h);
            if (st != null) {
                pos.set(x, top + h, z);
                RailBuilder.put(level, pos, st, 2);
            }
        }

        if (w >= 0 && w <= 9 && Math.abs(a) <= 16) {
            for (int y = top - 2; y > top - 14; y--) {
                pos.set(x, y, z);
                BlockState cur = level.getBlockState(pos);
                if (!cur.isAir() && !cur.canBeReplaced() && !cur.liquid()) {
                    break;
                }

                RailBuilder.put(level, pos, Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
        }

        if (w == -1 && a == 0) {
            BlockPos sp = new BlockPos(x, top + 4, z);
            later.add(() -> sign(level, sp, out.getOpposite(), "ПОГРАНИЧНЫЙ", "КОНТРОЛЬ", "Граница"));
        }
    }

    private static BlockState borderBlock(int a, int w, int h) {
        int aa = Math.abs(a);
        if (aa <= 9 && w >= 0 && w <= 7) {
            boolean wall = aa == 9 || w == 0 || w == 7;
            if (h == -1) {
                return Blocks.STONE_BRICKS.defaultBlockState();
            } else if (h == 0) {
                return Blocks.POLISHED_ANDESITE.defaultBlockState();
            } else if (h == 6) {
                return Blocks.SMOOTH_STONE.defaultBlockState();
            } else if (h == 7) {
                return wall ? Blocks.STONE_BRICK_WALL.defaultBlockState() : null;
            } else if (h > 7) {
                return null;
            } else if (!wall) {
                return Blocks.AIR.defaultBlockState();
            } else if (w == 0 && aa <= 1 && h <= 3) {
                return Blocks.AIR.defaultBlockState();
            } else if (h >= 2 && h <= 4 && aa % 3 == 1 && aa < 9) {
                return Blocks.GLASS_PANE.defaultBlockState();
            } else {
                return h == 5 ? Blocks.GREEN_CONCRETE.defaultBlockState() : Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
            }
        } else {
            if (w == -1 && aa <= 3 && h == 4) {
                return Blocks.SMOOTH_STONE_SLAB.defaultBlockState();
            }

            if (a >= 12 && a <= 14 && w >= 3 && w <= 5) {
                boolean post = (a == 12 || a == 14) && (w == 3 || w == 5);
                if (h >= -1 && h <= 12 && post) {
                    return Blocks.SPRUCE_LOG.defaultBlockState();
                }

                if (h == 12) {
                    return Blocks.SPRUCE_PLANKS.defaultBlockState();
                }

                if (h != 13 || a == 13 && w == 4) {
                    if (h == 15) {
                        return Blocks.SPRUCE_SLAB.defaultBlockState();
                    } else {
                        return h == 14 && post ? Blocks.SPRUCE_FENCE.defaultBlockState() : null;
                    }
                } else {
                    return Blocks.SPRUCE_FENCE.defaultBlockState();
                }
            } else {
                for (int side : new int[]{-1, 1}) {
                    int fa = side * 13;
                    if (a == fa && w == 1 && h >= -1 && h <= 11) {
                        return Blocks.IRON_BARS.defaultBlockState();
                    }

                    if (w == 1 && h >= 8 && h <= 11 && (side < 0 ? a > fa && a <= fa + 4 : a < fa && a >= fa - 4)) {
                        boolean upper = h >= 10;
                        if (side < 0) {
                            return upper ? Blocks.BLUE_WOOL.defaultBlockState() : Blocks.YELLOW_WOOL.defaultBlockState();
                        } else {
                            return upper ? Blocks.GREEN_WOOL.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState();
                        }
                    }
                }

                return null;
            }
        }
    }

    static Direction cardinal(double fx, double fz) {
        return Math.abs(fx) > Math.abs(fz) ? (fx > 0.0 ? Direction.EAST : Direction.WEST) : (fz > 0.0 ? Direction.SOUTH : Direction.NORTH);
    }

    public static boolean kassa(int a, int w, int h) {
        return a >= -15 && a <= -7 && w >= 8 && w <= 10 && h >= 1 && h <= 4;
    }

    private static BlockState stairs(Block b, Direction f, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, f).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }
}

package com.mavmavcat.domkredit.metro;

import com.mavmavcat.domkredit.road.RoadBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class MetroBuilder {
    private static final int G = 2;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Block[][] ACCENT = new Block[][]{
        {Blocks.RED_TERRACOTTA, Blocks.RED_GLAZED_TERRACOTTA},
        {Blocks.BLUE_TERRACOTTA, Blocks.BLUE_GLAZED_TERRACOTTA},
        {Blocks.GREEN_TERRACOTTA, Blocks.GREEN_GLAZED_TERRACOTTA},
        {Blocks.ORANGE_TERRACOTTA, Blocks.ORANGE_GLAZED_TERRACOTTA},
        {Blocks.CYAN_TERRACOTTA, Blocks.CYAN_GLAZED_TERRACOTTA},
        {Blocks.PURPLE_TERRACOTTA, Blocks.PURPLE_GLAZED_TERRACOTTA},
        {Blocks.YELLOW_TERRACOTTA, Blocks.YELLOW_GLAZED_TERRACOTTA},
        {Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.LIGHT_BLUE_GLAZED_TERRACOTTA},
        {Blocks.LIME_TERRACOTTA, Blocks.LIME_GLAZED_TERRACOTTA},
        {Blocks.MAGENTA_TERRACOTTA, Blocks.MAGENTA_GLAZED_TERRACOTTA},
        {Blocks.PINK_TERRACOTTA, Blocks.PINK_GLAZED_TERRACOTTA},
        {Blocks.BROWN_TERRACOTTA, Blocks.BROWN_GLAZED_TERRACOTTA}
    };
    static final int HALL = 33;
    public static final int STATION_VERSION = 2;
    static final int BOARD_J = 9;
    static final int GATE_IO = 11;

    private MetroBuilder() {
    }

    private static int top(MetroLine.Station st) {
        return 13 + st.rise;
    }

    private static boolean hallCtx(MetroBuilder.Col c) {
        return c.st != null && c.j >= -34 && c.j <= 33 && c.i >= -10 && c.i <= 9;
    }

    private static boolean hall(MetroBuilder.Col c) {
        return c.st != null && c.j >= -33 && c.j <= 32 && c.i >= -9 && c.i <= 8;
    }

    private static boolean corrCtx(MetroBuilder.Col c) {
        return c.st != null && c.io >= 9 && c.io <= 13 && c.j >= -2 && c.j <= 2;
    }

    private static boolean stairsCtx(MetroBuilder.Col c) {
        return c.st != null && c.io >= 14 && c.io <= top(c.st) && c.j >= -2 && c.j <= 2;
    }

    private static boolean pavCtx(MetroBuilder.Col c) {
        int t = c.st == null ? 0 : top(c.st);
        return c.st != null && c.io >= t - 4 && c.io <= t + 6 && c.j >= -3 && c.j <= 3;
    }

    private static boolean frontCtx(MetroBuilder.Col c) {
        int t = c.st == null ? 0 : top(c.st);
        return c.st != null && c.io >= t + 7 && c.io <= t + 10 && c.j >= -2 && c.j <= 2;
    }

    private static boolean sideCtx(MetroBuilder.Col c) {
        return corrCtx(c) || stairsCtx(c) || pavCtx(c) || frontCtx(c) || rampCtx(c);
    }

    /** Ступени от площадки у двери павильона вниз/вверх до настоящей земли. */
    static final int RAMP = 24;
    private static final Map<MetroLine.Station, int[][]> RAMPS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static boolean rampCtx(MetroBuilder.Col c) {
        int t = c.st == null ? 0 : top(c.st);
        return c.st != null && c.io >= t + 11 && c.io <= t + 10 + RAMP && c.j >= -1 && c.j <= 1;
    }

    /**
     * Настоящая земля в столбце: сверху вниз пропускаем растения, деревья и уже построенное метро
     * (после перезапуска сервера ступени могут быть частично готовы). Если чанк не загружен — по генератору.
     */
    private static int realGround(ServerLevel level, int x, int z, int fallback) {
        // Без принудительной загрузки: генерация чанка в игровом потоке — это заметная заминка.
        if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) {
            return fallback;
        }

        MutableBlockPos m = new MutableBlockPos();
        int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        for (int n = 0; n < 48 && y > level.getMinY(); n++, y--) {
            BlockState s = level.getBlockState(m.set(x, y, z));
            boolean ramp = s.is(Blocks.POLISHED_ANDESITE) || s.is(Blocks.POLISHED_ANDESITE_STAIRS) || s.is(Blocks.STONE_BRICKS) || s.is(Blocks.COBBLESTONE);
            if (!s.isAir() && !RoadBuilder.vegetation(s) && !ramp) {
                return y;
            }
        }

        return fallback;
    }

    /**
     * Профиль выхода из павильона: floor[k] — высота пола для io = t+7+k (первые 4 — площадка у двери),
     * дальше пол идёт к земле не круче 1 блока за шаг и обрывается, как только лёг на землю.
     * ground[k] — естественная земля под этим местом (по генератору мира).
     */
    private static int[][] ramp(ServerLevel level, MetroLine.Station st) {
        return RAMPS.computeIfAbsent(st, k -> {
            int t = top(st);
            int n = 4 + RAMP;
            int[] floor = new int[n];
            int[] ground = new int[n];
            net.minecraft.world.level.chunk.ChunkGenerator gen = level.getChunkSource().getGenerator();
            net.minecraft.world.level.levelgen.RandomState rs = level.getChunkSource().randomState();
            int f = st.ground() - 1;
            boolean done = false;

            for (int q = 0; q < n; q++) {
                int io = t + 7 + q;
                int i = st.mirror(io);
                ground[q] = realGround(level, st.bx(0, i), st.bz(0, i), gen.getBaseHeight(st.bx(0, i), st.bz(0, i), Types.WORLD_SURFACE_WG, level, rs) - 1);
                if (q < 4) {
                    floor[q] = f;
                } else if (done) {
                    floor[q] = Integer.MIN_VALUE;
                } else {
                    floor[q] = floor[q - 1] + Integer.signum(ground[q] - floor[q - 1]);
                    done = floor[q] == ground[q];
                }
            }

            return new int[][]{floor, ground};
        });
    }

    private static boolean platformStair(int i) {
        return i >= 6 && i <= 8 || i >= -9 && i <= -7;
    }

    private static boolean platform(int i) {
        return i >= 4 && i <= 8 || i >= -9 && i <= -5;
    }

    private static Direction dir(double x, double z) {
        if (Math.abs(x) >= Math.abs(z)) {
            return x >= 0.0 ? Direction.EAST : Direction.WEST;
        } else {
            return z >= 0.0 ? Direction.SOUTH : Direction.NORTH;
        }
    }

    private static Direction alongU(MetroLine.Station st) {
        return dir(st.dx, st.dz);
    }

    private static Direction alongV(MetroLine.Station st) {
        return dir(-st.dz, st.dx);
    }

    private static Direction outward(MetroLine.Station st) {
        Direction d = alongV(st);
        return st.side > 0 ? d : d.getOpposite();
    }

    private static MetroBuilder.Col column(MetroLine line, int x, int z, int[] samples, int[] stations) {
        MetroBuilder.Col c = new MetroBuilder.Col();
        double px = x + 0.5;
        double pz = z + 0.5;

        for (int si : stations) {
            MetroLine.Station st = line.stations[si];
            int j = (int)Math.floor(st.u(px, pz));
            int i = (int)Math.floor(st.v(px, pz));
            MetroBuilder.Col t = new MetroBuilder.Col();
            t.st = st;
            t.j = j;
            t.i = i;
            t.io = st.mirror(i);
            if (hallCtx(t) || sideCtx(t)) {
                c.st = st;
                c.sti = si;
                c.j = j;
                c.i = i;
                c.io = t.io;
                break;
            }
        }

        int best = -1;
        double bd = Double.MAX_VALUE;

        for (int k : samples) {
            double dx = line.cx[k] - px;
            double dz = line.cz[k] - pz;
            double d = dx * dx + dz * dz;
            if (d < bd) {
                bd = d;
                best = k;
            }
        }

        if (best >= 0 && !(bd > 144.0)) {
            int n = line.n;
            double bestD = Double.MAX_VALUE;

            for (int o = -1; o <= 0; o++) {
                int a = Math.floorMod(best + o, n);
                int b = (a + 1) % n;
                double ax = line.cx[a];
                double az = line.cz[a];
                double vx = line.cx[b] - ax;
                double vz = line.cz[b] - az;
                double l2 = vx * vx + vz * vz;
                double t = l2 < 1.0E-9 ? 0.0 : Math.max(0.0, Math.min(1.0, ((px - ax) * vx + (pz - az) * vz) / l2));
                double fx = ax + vx * t;
                double fz = az + vz * t;
                double d = Math.hypot(px - fx, pz - fz);
                if (d < bestD) {
                    bestD = d;
                    double l = Math.sqrt(Math.max(l2, 1.0E-9));
                    c.v = (-(px - fx) * vz + (pz - fz) * vx) / l;
                    double y = line.cy[a] + (line.cy[b] - line.cy[a]) * t;
                    c.base = (int)Math.floor(y - 0.3);
                    c.ring = a;
                }
            }

            c.a = Math.abs(c.v);
            c.tunnel = c.a <= 9.0;
            return c;
        } else {
            return c;
        }
    }

    private static BlockState interior(MetroBuilder.Col c, int y) {
        if (c.st != null) {
            BlockState s = stationInterior(c, y);
            if (s != null) {
                return s;
            }
        }

        return c.tunnel ? tunnelInterior(c, y) : null;
    }

    private static int tunnelTop(double a) {
        return a < 1.5 ? 6 : (a < 4.4 ? 5 : 4);
    }

    private static BlockState tunnelInterior(MetroBuilder.Col c, int y) {
        double a = c.a;
        if (a > 5.5) {
            return null;
        }

        int h = y - c.base;
        int top = tunnelTop(a);
        if (a >= 4.4) {
            if (h == 0) {
                return Blocks.POLISHED_ANDESITE.defaultBlockState();
            } else {
                return h > 0 && h <= top ? AIR : null;
            }
        } else {
            return h >= 0 && h <= top ? AIR : null;
        }
    }

    private static BlockState stationInterior(MetroBuilder.Col c, int y) {
        MetroLine.Station st = c.st;
        int h = y - st.y0;
        int j = c.j;
        int i = c.i;
        if (hall(c)) {
            if (h >= 0 && h <= 9) {
                boolean bridge = j >= -3 && j <= 3;
                if (bridge && h == 5) {
                    return Blocks.SMOOTH_QUARTZ.defaultBlockState();
                }

                if (!bridge || h != 6 || j != 3 && (j != -3 || platformStair(i))) {
                    if (i != -1 && i != 0) {
                        if (!platform(i)) {
                            return AIR;
                        }

                        if (platformStair(i) && j >= -8 && j <= -4) {
                            int hs = j + 9;
                            if (h == hs) {
                                return Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, alongU(st));
                            }

                            if (h < hs) {
                                return h == 0 ? platformFloor(i, j) : Blocks.POLISHED_ANDESITE.defaultBlockState();
                            }
                        }

                        if (h == 0) {
                            return platformFloor(i, j);
                        } else {
                            boolean wallSide = i == 8 || i == -9;
                            Direction toWall = i > 0 ? alongV(st) : alongV(st).getOpposite();
                            if (wallSide && h == 1 && bench(j)) {
                                return Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, toWall);
                            } else {
                                return !wallSide || h != 3 || !nameSign(j) && j != 9
                                    ? AIR
                                    : Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, toWall.getOpposite());
                            }
                        }
                    } else {
                        return Math.floorMod(j, 8) != 4 && (j != 0 || h > 4) ? AIR : Blocks.QUARTZ_PILLAR.defaultBlockState();
                    }
                } else {
                    return Blocks.GLASS_PANE.defaultBlockState();
                }
            } else {
                return null;
            }
        } else {
            int io = c.io;
            int t = top(st);
            if (corrCtx(c) && c.j >= -1 && c.j <= 1) {
                if (h == 5) {
                    return Blocks.POLISHED_ANDESITE.defaultBlockState();
                }

                if (h == 6 && io == 11) {
                    return Blocks.DARK_OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, outward(st));
                }

                if (h != 7 || io != 12 || j != 1 && j != -1) {
                    return h >= 6 && h <= 8 ? AIR : null;
                }

                Direction wall = j == 1 ? alongU(st) : alongU(st).getOpposite();
                return Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, wall.getOpposite());
            } else {
                boolean stairs = io >= 14 && io <= t && j >= -1 && j <= 1;
                boolean pav = io >= t - 3 && io <= t + 5 && j >= -2 && j <= 2;
                boolean door = io == t + 6 && j >= -1 && j <= 1;
                if (stairs) {
                    int k = io - 13;
                    if (h == 5 + k) {
                        BlockState step = j == 0 ? Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState() : Blocks.POLISHED_BLACKSTONE_STAIRS.defaultBlockState();
                        return step.setValue(StairBlock.FACING, outward(st));
                    } else {
                        return h <= 5 + k || h > 8 + k && (!pav || h > 9 + st.rise) ? null : AIR;
                    }
                } else {
                    if (pav || door) {
                        if (h == 5 + st.rise) {
                            return Blocks.POLISHED_ANDESITE.defaultBlockState();
                        }

                        if (h > 5 + st.rise && h <= (door ? 8 : 9) + st.rise) {
                            return AIR;
                        }
                    }

                    return null;
                }
            }
        }
    }

    private static boolean bench(int j) {
        int m = Math.floorMod(j + 33, 13);
        return (m == 2 || m == 3) && (j < -9 || j > 4);
    }

    private static boolean nameSign(int j) {
        return j == -27 || j == -20 || j == -13 || j == 15 || j == 22 || j == 29;
    }

    private static BlockState platformFloor(int i, int j) {
        int io = i >= 0 ? i : -1 - i;
        if (io == 4) {
            return Blocks.SMOOTH_STONE.defaultBlockState();
        } else if (io == 5) {
            return Blocks.YELLOW_CONCRETE.defaultBlockState();
        } else {
            return Math.floorMod(j, 4) == 0 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.POLISHED_DIORITE.defaultBlockState();
        }
    }

    private static BlockState solid(MetroBuilder.Col c, int y) {
        if (c.st == null) {
            return null;
        }

        MetroLine.Station st = c.st;
        int h = y - st.y0;
        int r = st.rise;
        int t = top(st);
        int io = c.io;
        int j = c.j;
        if (pavCtx(c)) {
            boolean edge = io == t - 4 || io == t + 6 || j == -3 || j == 3;
            if (h == 10 + r) {
                if ((io == t - 1 || io == t + 3) && j == 0) {
                    return Blocks.SEA_LANTERN.defaultBlockState();
                }

                return edge ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState();
            }

            boolean corner = (j == -3 || j == 3) && (io == t - 4 || io == t + 6 || io == t + 1);
            if (corner && h >= 5 + r && h <= 9 + r) {
                return Blocks.POLISHED_BLACKSTONE.defaultBlockState();
            }

            if (io == t + 6 && j >= -2 && j <= 2 && h >= 11 + r && h <= 15 + r) {
                return letterM(j, h - (11 + r)) ? Blocks.RED_CONCRETE.defaultBlockState() : Blocks.WHITE_CONCRETE.defaultBlockState();
            }
        }

        return frontCtx(c) && io == t + 7 && j == 0 && h == 9 + r
            ? Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, outward(st))
            : null;
    }

    private static boolean letterM(int j, int row) {
        int col = j + 2;
        int rr = 4 - row;
        return col != 0 && col != 4 ? rr == 1 && (col == 1 || col == 3) || rr == 2 && col == 2 : true;
    }

    private static BlockState fillWeak(MetroBuilder.Col c, int y) {
        if (c.st == null) {
            return null;
        } else {
            MetroLine.Station st = c.st;
            int h = y - st.y0;
            int r = st.rise;
            if (pavCtx(c) && h < 5 + r && h >= r - 2) {
                return Blocks.STONE_BRICKS.defaultBlockState();
            } else {
                if (c.ramp != null && (frontCtx(c) || rampCtx(c)) && c.j >= -1 && c.j <= 1) {
                    int q = c.io - (top(st) + 7);
                    int fl = c.ramp[0][q];
                    // Опора площадки и ступеней — до самой земли, а не столбик над обрывом.
                    // Только пустоты (fillWeak), поэтому запас вниз безопасен: если настоящий грунт ниже,
                    // чем по генератору (речка, выемка дороги), опора всё равно дойдёт до него.
                    if (fl != Integer.MIN_VALUE && y < fl && y > c.ramp[1][q] - 12) {
                        return frontCtx(c) ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
                    }

                    return null;
                }

                return frontCtx(c) && c.j >= -1 && c.j <= 1 && h < 5 + r && h >= r + 1 ? Blocks.COBBLESTONE.defaultBlockState() : null;
            }
        }
    }

    private static BlockState clear(MetroBuilder.Col c, int y) {
        if (c.st == null) {
            return null;
        } else {
            MetroLine.Station st = c.st;
            int h = y - st.y0;
            int r = st.rise;
            int t = top(st);
            if (c.ramp != null && rampCtx(c)) {
                int q = c.io - (t + 7);
                int fl = c.ramp[0][q];
                int prev = c.ramp[0][q - 1];
                if (fl == Integer.MIN_VALUE) {
                    return null;
                } else if (y == fl) {
                    return fl > prev
                        ? Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, outward(st))
                        : Blocks.POLISHED_ANDESITE.defaultBlockState();
                } else if (y == fl + 1 && fl < prev) {
                    return Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, outward(st).getOpposite());
                } else {
                    return y > fl && y <= fl + 4 ? AIR : null;
                }
            } else if (frontCtx(c) && c.j >= -1 && c.j <= 1 && h == 5 + r) {
                return Blocks.POLISHED_ANDESITE.defaultBlockState();
            } else if (frontCtx(c) && h > 5 + r && h <= 10 + r) {
                return AIR;
            } else {
                return c.io >= t - 5 && c.io <= t + 7 && c.j >= -4 && c.j <= 4 && h > 10 + r && h <= 22 + r ? AIR : null;
            }
        }
    }

    private static BlockState lining(MetroBuilder.Col c, int y) {
        if (c.st != null && frontCtx(c)) {
            return null;
        }

        if (c.st != null) {
            BlockState s = stationLining(c, y);
            if (s != null) {
                return s;
            }
        }

        return c.tunnel ? tunnelLining(c, y) : Blocks.POLISHED_TUFF.defaultBlockState();
    }

    private static BlockState stationLining(MetroBuilder.Col c, int y) {
        MetroLine.Station st = c.st;
        int h = y - st.y0;
        int j = c.j;
        int i = c.i;
        int r = st.rise;
        int t = top(st);
        if (hallCtx(c)) {
            if (h <= -1) {
                return platform(i) ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState();
            }

            if (h >= 10) {
                return (i != 6 && i != -7 || Math.floorMod(j, 3) != 0) && (i != 2 && i != -3 || Math.floorMod(j, 6) != 3)
                    ? Blocks.SMOOTH_QUARTZ.defaultBlockState()
                    : Blocks.SEA_LANTERN.defaultBlockState();
            }

            if (h <= 2) {
                return Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
            }

            Block[] accent = ACCENT[Math.floorMod(c.sti, ACCENT.length)];
            if (h == 3) {
                return accent[0].defaultBlockState();
            }

            boolean wall = i == 9 || i == -10;
            return wall && (h == 5 || h == 6) && Math.floorMod(j, 8) <= 1 && j > -33 && j < 32
                ? accent[1].defaultBlockState()
                : Blocks.SMOOTH_QUARTZ.defaultBlockState();
        } else if (pavCtx(c) && h >= 5 + r) {
            if (h != 5 + r && (h < 9 + r || c.io != t + 6)) {
                return h >= 10 + r ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.GLASS.defaultBlockState();
            } else {
                return Blocks.POLISHED_BLACKSTONE.defaultBlockState();
            }
        } else if (corrCtx(c)) {
            if (h <= 5) {
                return Blocks.SMOOTH_STONE.defaultBlockState();
            } else if (h < 9) {
                return h == 6 ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState();
            } else {
                return c.j == 0 && c.io % 2 == 0 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState();
            }
        } else if (!stairsCtx(c) && !pavCtx(c)) {
            return null;
        } else {
            int k = Math.min(c.io, t) - 13;
            int hk = h - (5 + k);
            if (hk <= 0) {
                return Blocks.SMOOTH_STONE.defaultBlockState();
            } else if (hk < 4) {
                return hk == 1 ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState();
            } else {
                return c.j == 0 && k % 3 == 0 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState();
            }
        }
    }

    private static BlockState tunnelLining(MetroBuilder.Col c, int y) {
        int h = y - c.base;
        double a = c.a;
        int top = tunnelTop(Math.min(a, 5.5));
        int ring = c.ring;
        if (h < 0) {
            return !(a < 1.0) && !(a >= 4.4) ? Blocks.POLISHED_DEEPSLATE.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState();
        }

        if (h > top || a < 4.0 && h >= 5) {
            if (a < 1.5 && Math.floorMod(ring, 18) == 9) {
                return Blocks.OCHRE_FROGLIGHT.defaultBlockState();
            } else {
                return Math.floorMod(ring, 6) == 0 ? Blocks.TUFF_BRICKS.defaultBlockState() : Blocks.POLISHED_TUFF.defaultBlockState();
            }
        } else if (h == 3 && Math.floorMod(ring, 18) == 0) {
            return Blocks.OCHRE_FROGLIGHT.defaultBlockState();
        } else if (h <= 1) {
            return Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        } else if (h == 2) {
            return Blocks.POLISHED_BLACKSTONE.defaultBlockState();
        } else {
            return Math.floorMod(ring, 6) == 0 ? Blocks.TUFF_BRICKS.defaultBlockState() : Blocks.POLISHED_TUFF.defaultBlockState();
        }
    }

    private static boolean weak(BlockState s) {
        return s.isAir() || !s.getFluidState().isEmpty() || s.getBlock() instanceof FallingBlock || RoadBuilder.vegetation(s) || s.canBeReplaced();
    }

    public static void build(ServerLevel level, MetroLine line, int cx, int cz, int[] samples, int[] stations, List<int[]> houses) {
        int x0 = cx << 4;
        int z0 = cz << 4;
        RoadBuilder.Painter p = new RoadBuilder.Painter(level, x0, z0, x0 + 15, z0 + 15, houses);
        p.metro = true;
        int ylo = Integer.MAX_VALUE;
        int yhi = Integer.MIN_VALUE;

        for (int k : samples) {
            int b = (int)Math.floor(line.cy[k]);
            ylo = Math.min(ylo, b - 5);
            yhi = Math.max(yhi, b + 10);
        }

        for (int si : stations) {
            MetroLine.Station st = line.stations[si];
            ylo = Math.min(ylo, st.y0 - 3);
            yhi = Math.max(yhi, st.ground() + Math.max(18, RAMP + 6));
        }

        if (ylo <= yhi) {
            ylo = Math.max(ylo, level.getMinY());
            yhi = Math.min(yhi, level.getMaxY() - 1);
            int w = 20;
            int hgt = yhi - ylo + 1;
            MetroBuilder.Col[] cols = new MetroBuilder.Col[w * w];

            for (int gx = 0; gx < w; gx++) {
                for (int gz = 0; gz < w; gz++) {
                    MetroBuilder.Col col = column(line, x0 - 2 + gx, z0 - 2 + gz, samples, stations);
                    if (col.st != null) {
                        col.ramp = ramp(level, col.st);
                    }

                    cols[gx * w + gz] = col;
                }
            }

            boolean[] in = new boolean[w * w * hgt];
            BlockState[] feat = new BlockState[256 * hgt];

            for (int gx = 0; gx < w; gx++) {
                for (int gz = 0; gz < w; gz++) {
                    MetroBuilder.Col c = cols[gx * w + gz];
                    if (c.tunnel || c.st != null) {
                        boolean own = gx >= 2 && gx < 18 && gz >= 2 && gz < 18;

                        for (int y = ylo; y <= yhi; y++) {
                            BlockState s = interior(c, y);
                            if (s != null) {
                                in[(gx * w + gz) * hgt + (y - ylo)] = true;
                                if (own) {
                                    feat[((gx - 2) * 16 + (gz - 2)) * hgt + (y - ylo)] = s;
                                }
                            }
                        }
                    }
                }
            }

            List<BlockPos> signs = new ArrayList<>();
            MutableBlockPos m = new MutableBlockPos();

            for (int gx = 2; gx < 18; gx++) {
                for (int gz = 2; gz < 18; gz++) {
                    MetroBuilder.Col c = cols[gx * w + gz];
                    if (c.tunnel || c.st != null) {
                        int x = x0 - 2 + gx;
                        int z = z0 - 2 + gz;
                        int surface = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);

                        for (int y = ylo; y <= yhi; y++) {
                            int idx = (gx * w + gz) * hgt + (y - ylo);
                            boolean onlyWeak = false;
                            boolean onlyNatural = false;
                            BlockState target;
                            if (in[idx]) {
                                target = feat[((gx - 2) * 16 + (gz - 2)) * hgt + (y - ylo)];
                            } else {
                                target = solid(c, y);
                                if (target == null && near(in, w, hgt, gx, gz, y - ylo, 1)) {
                                    target = lining(c, y);
                                }

                                if (target == null) {
                                    target = fillWeak(c, y);
                                    onlyWeak = target != null;
                                }

                                if (target == null) {
                                    target = clear(c, y);
                                    onlyNatural = target != null;
                                }

                                if (target == null && y < surface - 1 && near(in, w, hgt, gx, gz, y - ylo, 2)) {
                                    target = y < 0 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
                                    onlyWeak = true;
                                }
                            }

                            if (target != null) {
                                BlockState cur = level.getBlockState(m.set(x, y, z));
                                // Внутри тоннеля и зала должно быть пусто целиком: любой оставшийся блок
                                // (доски шахты, руда, булыжник…) поезд проезжает насквозь — у пассажира чёрная вспышка.
                                boolean clearInside = in[idx] && target.isAir();
                                if (!cur.equals(target)
                                    && (!onlyWeak || weak(cur))
                                    && (!onlyNatural || RoadBuilder.natural(cur))
                                    && (clearInside || p.replaceable(x, y, z, cur) || ours(cur))) {
                                    if (target.isAir()) {
                                        p.air(x, y, z);
                                    } else {
                                        p.set(x, y, z, target);
                                        if (target.getBlock() instanceof WallSignBlock) {
                                            signs.add(new BlockPos(x, y, z));
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            p.finish();

            for (BlockPos pos : signs) {
                writeSign(level, line, pos);
            }
        }
    }

    /**
     * Вода в готовом тоннеле: она затекала через открытый торец, пока соседний чанк ещё не был построен, а там, где
     * сходились два источника, оставалась насовсем. Чанки без воды отсеиваются по палитре секций, без обхода блоков.
     */
    public static void dry(ServerLevel level, MetroLine line, int cx, int cz, int[] samples, int[] stations) {
        int ylo = Integer.MAX_VALUE;
        int yhi = Integer.MIN_VALUE;
        for (int k : samples) {
            int b = (int)Math.floor(line.cy[k]);
            ylo = Math.min(ylo, b - 5);
            yhi = Math.max(yhi, b + 10);
        }

        for (int si : stations) {
            ylo = Math.min(ylo, line.stations[si].y0 - 3);
            yhi = Math.max(yhi, line.stations[si].ground());
        }

        net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunk(cx, cz);
        MetroBuilder.Col[] cols = new MetroBuilder.Col[256];
        MutableBlockPos m = new MutableBlockPos();
        for (int y = Math.max(ylo, level.getMinY()); y <= Math.min(yhi, level.getMaxY() - 1); y++) {
            net.minecraft.world.level.chunk.LevelChunkSection sec = chunk.getSection(chunk.getSectionIndex(y));
            if (sec.hasOnlyAir() || !sec.maybeHas(q -> q.is(Blocks.WATER) || q.is(Blocks.LAVA))) {
                y |= 15;
                continue;
            }

            for (int i = 0; i < 256; i++) {
                BlockState cur = sec.getBlockState(i >> 4, y & 15, i & 15);
                if (!cur.is(Blocks.WATER) && !cur.is(Blocks.LAVA)) {
                    continue;
                }

                int x = (cx << 4) + (i >> 4);
                int z = (cz << 4) + (i & 15);
                if (cols[i] == null) {
                    cols[i] = column(line, x, z, samples, stations);
                    if (cols[i].st != null) {
                        cols[i].ramp = ramp(level, cols[i].st);
                    }
                }

                BlockState want = cols[i].tunnel || cols[i].st != null ? interior(cols[i], y) : null;
                if (want != null) {
                    level.setBlock(m.set(x, y, z), want, 18);
                }
            }
        }
    }

    private static boolean near(boolean[] in, int w, int hgt, int gx, int gz, int yi, int r) {
        if (r == 1) {
            return at(in, w, hgt, gx + 1, gz, yi)
                || at(in, w, hgt, gx - 1, gz, yi)
                || at(in, w, hgt, gx, gz + 1, yi)
                || at(in, w, hgt, gx, gz - 1, yi)
                || at(in, w, hgt, gx, gz, yi + 1)
                || at(in, w, hgt, gx, gz, yi - 1);
        }

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -r; dy <= r; dy++) {
                    if (at(in, w, hgt, gx + dx, gz + dz, yi + dy)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static boolean at(boolean[] in, int w, int hgt, int gx, int gz, int yi) {
        return gx >= 0 && gx < w && gz >= 0 && gz < w && yi >= 0 && yi < hgt && in[(gx * w + gz) * hgt + yi];
    }

    private static boolean ours(BlockState s) {
        if (s.is(Blocks.POLISHED_TUFF)
            || s.is(Blocks.TUFF_BRICKS)
            || s.is(Blocks.POLISHED_DEEPSLATE)
            || s.is(Blocks.POLISHED_DEEPSLATE_SLAB)
            || s.is(Blocks.SMOOTH_STONE)
            || s.is(Blocks.SMOOTH_STONE_SLAB)
            || s.is(Blocks.POLISHED_BLACKSTONE)
            || s.is(Blocks.POLISHED_ANDESITE)
            || s.is(Blocks.SEA_LANTERN)
            || s.is(Blocks.OCHRE_FROGLIGHT)
            || s.is(Blocks.STONE_BRICKS)) {
            return true;
        } else {
            return !s.is(Blocks.SMOOTH_QUARTZ)
                    && !s.is(Blocks.QUARTZ_PILLAR)
                    && !s.is(Blocks.POLISHED_BLACKSTONE_BRICKS)
                    && !s.is(Blocks.POLISHED_DIORITE)
                    && !s.is(Blocks.YELLOW_CONCRETE)
                    && !s.is(Blocks.GLASS_PANE)
                    && !s.is(Blocks.GLASS)
                    && !s.is(Blocks.DARK_OAK_STAIRS)
                    && !s.is(Blocks.DARK_OAK_WALL_SIGN)
                    && !s.is(Blocks.POLISHED_ANDESITE_STAIRS)
                    && !s.is(Blocks.POLISHED_BLACKSTONE_STAIRS)
                    && !s.is(Blocks.DARK_OAK_FENCE_GATE)
                    && !s.is(Blocks.RED_CONCRETE)
                    && !s.is(Blocks.WHITE_CONCRETE)
                ? BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("terracotta")
                : true;
        }
    }

    static void writeSign(ServerLevel level, MetroLine line, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            Component[] text = signText(line, pos);
            if (text != null) {
                SignText st = new SignText().setColor(DyeColor.WHITE).setHasGlowingText(true);

                for (int i = 0; i < 4; i++) {
                    st = st.setMessage(i, text[i]);
                }

                sign.setText(st, true);
                sign.setWaxed(true);
                sign.setChanged();
                level.sendBlockUpdated(pos, sign.getBlockState(), sign.getBlockState(), 2);
            }
        }
    }

    static Component[] signText(MetroLine line, BlockPos pos) {
        for (int si = 0; si < line.stations.length; si++) {
            MetroLine.Station st = line.stations[si];
            int j = (int)Math.floor(st.u(pos.getX() + 0.5, pos.getZ() + 0.5));
            int i = (int)Math.floor(st.v(pos.getX() + 0.5, pos.getZ() + 0.5));
            int h = pos.getY() - st.y0;
            int io = st.mirror(i);
            int t = top(st);
            String name = "«" + st.name + "»";
            if ((i == 8 || i == -9) && h == 3 && j >= -33 && j <= 32) {
                int track = i > 0 ? 0 : 1;
                String next = line.stations[line.nextStation(track, si)].name;
                if (j == 9) {
                    return new Component[]{lit("Поезд → " + next), lit("скоро"), lit(""), lit("Метро")};
                }

                return new Component[]{lit("Станция"), lit(name), lit("→ " + next), lit("")};
            }

            if (io == 12 && h == 7 && j >= -1 && j <= 1) {
                return new Component[]{lit("Вход: " + MetroService.FARE + " ₭"), lit("с карты"), lit("ПКМ по турникету"), lit("Выход свободный")};
            }

            if (io == t + 7 && j == 0 && h == 9 + st.rise) {
                return new Component[]{lit("М  МЕТРО"), lit(name), lit("Проезд " + MetroService.FARE + " ₭"), lit("")};
            }
        }

        return null;
    }

    private static Component lit(String s) {
        return Component.literal(s);
    }

    public static BlockPos boardPos(MetroLine.Station st, int track) {
        int i = track == 0 ? 8 : -9;
        return new BlockPos(st.bx(9, i), st.y0 + 3, st.bz(9, i));
    }

    static BlockPos[] gates(MetroLine.Station st) {
        BlockPos[] out = new BlockPos[3];

        for (int j = -1; j <= 1; j++) {
            int i = st.side > 0 ? 11 : -12;
            out[j + 1] = new BlockPos(st.bx(j, i), st.y0 + 6, st.bz(j, i));
        }

        return out;
    }

    /** Выход из павильона: где пол дорожки/ступеней висит без опоры и на какой высоте он кончается относительно земли. */
    public static String exitReport(ServerLevel level, MetroLine.Station st) {
        int[][] r = ramp(level, st);
        int t = top(st);
        MutableBlockPos m = new MutableBlockPos();
        int floating = 0;
        int last = -1;
        for (int q = 0; q < r[0].length; q++) {
            int fl = r[0][q];
            if (fl == Integer.MIN_VALUE) {
                break;
            }

            last = q;
            int i = st.mirror(t + 7 + q);
            for (int j = -1; j <= 1; j++) {
                int x = st.bx(j, i);
                int z = st.bz(j, i);
                level.getChunk(x >> 4, z >> 4);
                BlockState floor = level.getBlockState(m.set(x, fl, z));
                BlockState under = level.getBlockState(m.set(x, fl - 1, z));
                if (floor.isAir() || under.isAir() || !under.getFluidState().isEmpty() && fl > r[1][q]) {
                    floating++;
                }
            }
        }

        int i = st.mirror(t + 7 + Math.max(0, last));
        int x = st.bx(0, i);
        int z = st.bz(0, i);
        int ground = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        StringBuilder prof = new StringBuilder();
        for (int q = 0; q <= Math.max(0, last); q++) {
            prof.append(r[0][q]).append('/').append(r[1][q]).append(' ');
        }

        return "ступеней " + Math.max(0, last - 3) + ", висит без опоры " + floating + ", конец пола " + r[0][Math.max(0, last)] + " / земля " + ground
            + " у " + x + "," + z + " [пол/грунт: " + prof.toString().trim() + "]";
    }

    /**
     * Проверка тоннеля: сколько блоков с коллизией осталось там, где поезд должен ехать
     * (внутри тоннеля и зала, где по плану воздух). Каждый такой блок — «чёрная вспышка» у пассажира.
     */
    public static int obstructions(ServerLevel level, MetroLine line, int cx, int cz, int[] samples, int[] stations, StringBuilder ex) {
        int n = 0;
        MutableBlockPos m = new MutableBlockPos();
        for (int x = cx << 4; x < (cx << 4) + 16; x++) {
            for (int z = cz << 4; z < (cz << 4) + 16; z++) {
                MetroBuilder.Col c = column(line, x, z, samples, stations);
                if (!c.tunnel || c.a > 4.0) {
                    continue;
                }

                for (int y = c.base + 1; y <= c.base + 4; y++) {
                    BlockState want = interior(c, y);
                    if (want != null && want.isAir()) {
                        BlockState cur = level.getBlockState(m.set(x, y, z));
                        if (!cur.isAir() && !cur.getCollisionShape(level, m).isEmpty()) {
                            n++;
                            if (ex != null && ex.length() < 600) {
                                ex.append(' ').append(x).append(',').append(y).append(',').append(z).append('=')
                                    .append(BuiltInRegistries.BLOCK.getKey(cur.getBlock()).getPath()).append(';');
                            }
                        }
                    }
                }
            }
        }

        return n;
    }

    public static String debugCell(ServerLevel level, MetroLine line, int x, int y, int z) {
        int[] all = new int[line.stations.length];
        int i = 0;

        while (i < all.length) {
            all[i] = i++;
        }

        List<Integer> near = new ArrayList<>();

        for (int k = 0; k < line.n; k++) {
            if (Math.abs(line.cx[k] - x) < 14.0 && Math.abs(line.cz[k] - z) < 14.0) {
                near.add(k);
            }
        }

        MetroBuilder.Col c = column(line, x, z, near.stream().mapToInt(Integer::intValue).toArray(), all);
        BlockState in = interior(c, y);
        return "st="
            + c.sti
            + " j="
            + c.j
            + " i="
            + c.i
            + " io="
            + c.io
            + " h="
            + (c.st == null ? 0 : y - c.st.y0)
            + " tunnel="
            + c.tunnel
            + String.format(Locale.ROOT, " a=%.1f", c.a)
            + " inside="
            + (in == null ? "-" : in.getBlock().getName().getString())
            + " solid="
            + (solid(c, y) == null ? "-" : solid(c, y).getBlock().getName().getString())
            + " мир="
            + level.getBlockState(new BlockPos(x, y, z)).getBlock().getName().getString();
    }

    static double platformV() {
        return 5.1;
    }

    private static final class Col {
        boolean tunnel;
        double v;
        double a;
        int base;
        int ring;
        MetroLine.Station st;
        int[][] ramp;
        int sti = -1;
        int j;
        int i;
        int io;
    }
}

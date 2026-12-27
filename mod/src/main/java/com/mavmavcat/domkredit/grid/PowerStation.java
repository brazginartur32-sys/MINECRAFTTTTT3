package com.mavmavcat.domkredit.grid;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.rail.CityDraw;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * ТЭС «Кредитоград»: машинный зал, две градирни, полосатые трубы, открытое распредустройство с трансформаторами и катушками.
 * Чертёж: x — вдоль фасада, z=0 — забор со стороны города, y=0 — земля.
 */
public final class PowerStation {
    public static final int W = 58;
    public static final int D = 46;
    public static final int H = 44;
    /** Портал, с которого уходит линия в город: изоляторы на балке. */
    static final int GATE_X = 15;
    static final int GATE_Y = 11;
    static final int GATE_Z = 5;
    private static Blueprint drawing;

    private PowerStation() {
    }

    public static synchronized Blueprint get() {
        if (drawing == null) {
            drawing = draw();
            CityDraw.finish(drawing);
        }

        return drawing;
    }

    /** Куда целятся ракеты: машинный зал, градирня, трансформаторы. */
    public static final int[][] TARGETS = new int[][]{{18, 8, 34}, {46, 10, 13}, {12, 3, 14}, {44, 4, 34}};

    private static Blueprint draw() {
        Blueprint b = new Blueprint(W, H, D);
        b.fill(0, 0, 0, W - 1, 0, D - 1, Blocks.GRAVEL);
        for (int x = 1; x < W - 1; x++) {
            for (int z = 1; z < D - 1; z++) {
                int k = Math.floorMod(x * 31 + z * 17 + x * z, 11);
                if (k < 3) {
                    b.set(x, 0, z, Blocks.ANDESITE);
                } else if (k == 3) {
                    b.set(x, 0, z, Blocks.COARSE_DIRT);
                }
            }
        }

        // дорожки внутри
        b.fill(33, 0, 0, 36, 0, D - 2, Blocks.SMOOTH_STONE);
        b.fill(2, 0, 21, 36, 0, 23, Blocks.SMOOTH_STONE);
        fence(b);
        hall(b);
        stack(b, 6, 42);
        stack(b, 14, 42);
        tower(b, 47, 13);
        tower(b, 47, 34);
        yard(b);
        office(b);
        for (int[] q : new int[][]{{2, 2}, {31, 2}, {38, 2}, {31, 20}, {2, 20}, {37, 23}, {55, 23}, {2, 44}, {30, 44}, {55, 2}, {55, 44}}) {
            b.fill(q[0], 1, q[1], q[0], 4, q[1], Blocks.STONE_BRICK_WALL);
            b.set(q[0], 5, q[1], ModBlocks.STREET_LAMP);
        }

        return b;
    }

    /** Бетонный забор с решёткой и воротами. */
    private static void fence(Blueprint b) {
        for (int x = 0; x < W; x++) {
            for (int z : new int[]{0, D - 1}) {
                boolean gate = z == 0 && x >= 33 && x <= 36;
                post(b, x, z, x % 5 == 0, gate);
            }
        }

        for (int z = 1; z < D - 1; z++) {
            for (int x : new int[]{0, W - 1}) {
                post(b, x, z, z % 5 == 0, false);
            }
        }

        for (int x : new int[]{32, 37}) {
            b.fill(x, 1, 0, x, 4, 0, Blocks.POLISHED_ANDESITE);
            b.set(x, 5, 0, Blocks.REDSTONE_BLOCK);
        }

        b.fill(33, 5, 0, 36, 5, 0, Blocks.BLACK_CONCRETE);
    }

    private static void post(Blueprint b, int x, int z, boolean pillar, boolean gate) {
        if (gate) {
            return;
        }

        if (pillar) {
            b.fill(x, 1, z, x, 3, z, Blocks.POLISHED_ANDESITE);
        } else {
            b.set(x, 1, z, Blocks.SMOOTH_STONE);
            b.set(x, 2, z, Blocks.IRON_BARS);
            b.set(x, 3, z, Blocks.IRON_BARS);
        }
    }

    /** Машинный зал: кирпич, огромные окна в переплёте, фонарь на крыше. */
    private static void hall(Blueprint b) {
        int x0 = 3;
        int x1 = 31;
        int z0 = 25;
        int z1 = 39;
        int h = 13;
        b.fill(x0, 0, z0, x1, 0, z1, Blocks.POLISHED_ANDESITE);
        b.walls(x0, 1, z0, x1, h, z1, Blocks.BRICKS);
        b.walls(x0, 1, z0, x1, 2, z1, Blocks.POLISHED_BLACKSTONE_BRICKS);
        b.walls(x0, h, z0, x1, h, z1, Blocks.SMOOTH_STONE);
        for (int x = x0; x <= x1; x++) {
            boolean pier = (x - x0) % 4 == 0;
            for (int z : new int[]{z0, z1}) {
                if (pier) {
                    b.fill(x, 1, z, x, h, z, Blocks.POLISHED_ANDESITE);
                } else {
                    b.fill(x, 4, z, x, h - 3, z, Blocks.GRAY_STAINED_GLASS_PANE);
                    b.set(x, 7, z, Blocks.IRON_BARS);
                }
            }
        }

        for (int z = z0; z <= z1; z++) {
            boolean pier = (z - z0) % 7 == 0;
            for (int x : new int[]{x0, x1}) {
                if (pier) {
                    b.fill(x, 1, z, x, h, z, Blocks.POLISHED_ANDESITE);
                } else {
                    b.fill(x, 4, z, x, h - 3, z, Blocks.GRAY_STAINED_GLASS_PANE);
                    b.set(x, 7, z, Blocks.IRON_BARS);
                }
            }
        }

        // ворота для турбин
        b.fill(15, 1, z0, 19, 5, z0, Blocks.IRON_BLOCK);
        for (int y = 1; y <= 5; y++) {
            b.set(17, y, z0, y % 2 == 0 ? Blocks.IRON_BLOCK : Blocks.LIGHT_GRAY_CONCRETE);
        }

        b.fill(14, 1, z0, 14, 6, z0, Blocks.YELLOW_CONCRETE);
        b.fill(20, 1, z0, 20, 6, z0, Blocks.YELLOW_CONCRETE);
        b.fill(14, 6, z0, 20, 6, z0, Blocks.YELLOW_CONCRETE);
        for (int x = 14; x <= 20; x += 2) {
            b.set(x, 6, z0, Blocks.BLACK_CONCRETE);
        }

        // крыша с прозрачным фонарём и вентиляторами
        b.fill(x0, h + 1, z0, x1, h + 1, z1, Blocks.SMOOTH_STONE);
        b.walls(x0, h + 2, z0, x1, h + 2, z1, Blueprint.slab(Blocks.SMOOTH_STONE_SLAB, false));
        b.fill(x0 + 3, h + 2, 30, x1 - 3, h + 3, 34, Blocks.POLISHED_ANDESITE);
        b.fill(x0 + 4, h + 2, 31, x1 - 4, h + 3, 33, (BlockState)null);
        b.fill(x0 + 3, h + 3, 30, x1 - 3, h + 3, 30, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.fill(x0 + 3, h + 3, 34, x1 - 3, h + 3, 34, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.fill(x0 + 3, h + 4, 30, x1 - 3, h + 4, 34, Blueprint.slab(Blocks.SMOOTH_STONE_SLAB, false));
        for (int x = x0 + 4; x <= x1 - 4; x += 5) {
            b.set(x, h + 2, 27, Blocks.WAXED_CHISELED_COPPER);
            b.set(x, h + 3, 27, Blueprint.trapdoor(Blocks.IRON_TRAPDOOR, Direction.NORTH, false, false));
        }

        // турбины внутри, чтобы в окнах было что видеть
        for (int x = 7; x <= 25; x += 9) {
            b.fill(x, 1, 30, x + 4, 2, 33, Blocks.GRAY_CONCRETE);
            b.fill(x, 3, 31, x + 4, 4, 32, Blocks.WAXED_CUT_COPPER);
            b.fill(x + 5, 1, 31, x + 5, 3, 32, Blocks.IRON_BLOCK);
            b.set(x + 2, 5, 31, Blocks.LANTERN);
        }

        for (int x = 7; x <= 27; x += 5) {
            b.set(x, h - 1, 32, Blocks.SEA_LANTERN);
        }
    }

    /** Полосатая труба с дымом. */
    private static void stack(Blueprint b, int cx, int cz) {
        for (int y = 1; y <= 36; y++) {
            Block s = y <= 3 ? Blocks.POLISHED_BLACKSTONE_BRICKS : (y / 4 % 2 == 0 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
            int r = y <= 3 ? 2 : 1;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) < 2 * r || r == 1) {
                        if (y <= 34 || dx != 0 || dz != 0) {
                            b.set(cx + dx, y, cz + dz, s);
                        }
                    }
                }
            }
        }

        b.set(cx, 34, cz, Blocks.HAY_BLOCK);
        b.set(cx, 35, cz, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, true).setValue(BlockStateProperties.SIGNAL_FIRE, true));
        b.set(cx - 1, 37, cz - 1, Blocks.REDSTONE_TORCH);
        // дымоход к залу
        b.fill(cx, 6, 40, cx, 7, 40, Blocks.LIGHT_GRAY_CONCRETE);
    }

    /** Градирня: гиперболоид из светлого бетона, внизу — колонны и вода, сверху пар. */
    private static void tower(Blueprint b, int cx, int cz) {
        int top = 28;
        for (int y = 1; y <= top; y++) {
            double t = (y - 20) / 20.0;
            double r = 5.6 + 4.2 * t * t * (y < 20 ? 1.0 : 1.4);
            int n = (int)Math.ceil(r) + 1;
            for (int dx = -n; dx <= n; dx++) {
                for (int dz = -n; dz <= n; dz++) {
                    double q = Math.hypot(dx, dz);
                    if (q <= r + 0.35 && q > r - 0.75) {
                        int x = cx + dx;
                        int z = cz + dz;
                        if (y <= 3) {
                            if ((dx * 3 + dz * 5 & 3) == 0) {
                                b.set(x, y, z, Blocks.QUARTZ_PILLAR);
                            }
                        } else {
                            b.set(x, y, z, y >= top - 1 ? Blocks.SMOOTH_STONE : (y % 7 == 0 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.WHITE_CONCRETE));
                        }
                    }
                }
            }
        }

        for (int dx = -9; dx <= 9; dx++) {
            for (int dz = -9; dz <= 9; dz++) {
                double q = Math.hypot(dx, dz);
                if (q <= 7.6) {
                    b.set(cx + dx, 0, cz + dz, Blocks.WATER);
                    b.set(cx + dx, -1, cz + dz, Blocks.PRISMARINE_BRICKS);
                } else if (q <= 9.4) {
                    b.set(cx + dx, 0, cz + dz, Blocks.POLISHED_ANDESITE);
                }
            }
        }

        // решётка с кострами под паром — пар видно издалека
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if ((dx + dz & 1) == 0) {
                    b.set(cx + dx, top - 3, cz + dz, Blocks.HAY_BLOCK);
                    b.set(cx + dx, top - 2, cz + dz, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, true).setValue(BlockStateProperties.SIGNAL_FIRE, true));
                } else {
                    b.set(cx + dx, top - 3, cz + dz, Blocks.IRON_BARS);
                }
            }
        }

        for (int d = 3; d <= 6; d++) {
            for (int[] q : new int[][]{{d, 0}, {-d, 0}, {0, d}, {0, -d}}) {
                if (!b.has(cx + q[0], top - 3, cz + q[1])) {
                    b.set(cx + q[0], top - 3, cz + q[1], Blocks.IRON_BARS);
                }
            }
        }
    }

    /** Открытое распредустройство: порталы, трансформаторы, катушки-спирали, шины. */
    private static void yard(Blueprint b) {
        for (int x = 5; x <= 25; x += 10) {
            transformer(b, x, 12);
        }

        // катушки-спирали между трансформаторами
        for (int x : new int[]{4, 10, 20, 26, 30}) {
            coil(b, x, 8, 9);
        }

        // задний портал: приём от машинного зала
        portal(b, 4, 28, 19, 9);
        for (int x = 7; x <= 27; x += 5) {
            b.set(x, 10, 19, Blocks.WAXED_LIGHTNING_ROD);
        }

        // передний портал: отсюда уходит линия в город
        portal(b, GATE_X - 6, GATE_X + 6, GATE_Z, GATE_Y - 1);
        for (int k : new int[]{-3, 0, 3}) {
            b.set(GATE_X + k, GATE_Y, GATE_Z, ModBlocks.PYLON.defaultBlockState().setValue(PylonBlock.AXIS, Axis.X).setValue(PylonBlock.MAIN, k == 0).setValue(PylonBlock.WIDE, true));
        }

        // шины: медные нити над трансформаторами
        for (int z = GATE_Z + 1; z <= 18; z++) {
            for (int k : new int[]{-3, 0, 3}) {
                b.set(GATE_X + k, 10, z, Blueprint.log(Blocks.IRON_CHAIN, Axis.Z));
            }
        }
    }

    private static void portal(Blueprint b, int x0, int x1, int z, int h) {
        for (int x : new int[]{x0, x1}) {
            b.fill(x, 1, z, x, h - 1, z, Blocks.POLISHED_ANDESITE);
            b.set(x, h, z, Blocks.IRON_BLOCK);
        }

        for (int x = x0 + 1; x < x1; x++) {
            b.set(x, h, z, Blocks.IRON_BARS);
        }
    }

    /** Трансформатор: бак с рёбрами охлаждения и три ввода-спирали сверху. */
    private static void transformer(Blueprint b, int x, int z) {
        b.fill(x - 2, 0, z - 2, x + 4, 0, z + 3, Blocks.POLISHED_ANDESITE);
        b.fill(x - 1, 1, z - 1, x + 3, 3, z + 2, Blocks.GRAY_CONCRETE);
        for (int k = x - 1; k <= x + 3; k++) {
            b.fill(k, 1, z - 2, k, 3, z - 2, Blocks.IRON_BARS);
            b.fill(k, 1, z + 3, k, 3, z + 3, Blocks.IRON_BARS);
        }

        b.fill(x - 1, 4, z - 1, x + 3, 4, z + 2, Blueprint.slab(Blocks.SMOOTH_STONE_SLAB, false));
        b.set(x + 4, 2, z, Blocks.YELLOW_CONCRETE);
        for (int k = x - 1; k <= x + 3; k += 2) {
            b.set(k, 4, z, Blocks.BROWN_CONCRETE);
            b.set(k, 5, z, Blocks.WAXED_COPPER_BLOCK);
            b.set(k, 6, z, Blocks.BROWN_CONCRETE);
            b.set(k, 7, z, Blocks.WAXED_COPPER_BLOCK);
            b.set(k, 8, z, Blocks.WAXED_LIGHTNING_ROD);
        }
    }

    /** Катушка: медная спираль вокруг сердечника, наверху — шар и разрядник. */
    private static void coil(Blueprint b, int cx, int cz, int h) {
        int[][] ring = new int[][]{{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
        b.fill(cx - 1, 0, cz - 1, cx + 1, 0, cz + 1, Blocks.POLISHED_BLACKSTONE);
        b.fill(cx, 1, cz, cx, h, cz, Blocks.BROWN_CONCRETE);
        // полступеньки на шаг: за круг спираль поднимается на 4 блока; вторая нить — напротив
        for (int k = 0; k < (h - 1) * 2; k++) {
            for (int s = 0; s < 2; s++) {
                int[] q = ring[(k + s * 4) % 8];
                b.set(cx + q[0], 1 + k / 2, cz + q[1], Blueprint.slab(Blocks.WAXED_CUT_COPPER_SLAB, k % 2 == 1));
            }
        }

        b.set(cx, h + 1, cz, Blocks.WAXED_COPPER_BLOCK);
        b.set(cx, h + 2, cz, Blocks.WAXED_LIGHTNING_ROD);
    }

    /** Диспетчерская: белый домик со стеклом, антенна и логотип. */
    private static void office(Blueprint b) {
        int x0 = 38;
        int x1 = 42;
        b.fill(36, 0, 24, 37, 0, 24, Blocks.SMOOTH_STONE);
        // между градирнями: пост охраны с окнами
        b.fill(x0, 0, 22, x1, 0, 25, Blocks.POLISHED_ANDESITE);
        b.walls(x0, 1, 22, x1, 3, 25, Blocks.WHITE_CONCRETE);
        b.fill(x0 + 1, 2, 22, x1 - 1, 2, 22, Blocks.GLASS_PANE);
        b.fill(x0 + 1, 2, 25, x1 - 1, 2, 25, Blocks.GLASS_PANE);
        b.fill(x0, 4, 22, x1, 4, 25, Blocks.BLUE_CONCRETE);
        b.fill(x0, 5, 22, x1, 5, 25, Blueprint.slab(Blocks.SMOOTH_STONE_SLAB, false));
        b.door(x0, 1, 23, Blocks.IRON_DOOR, Direction.WEST, false);
        b.fill(x1, 5, 25, x1, 9, 25, Blocks.IRON_BARS);
        b.set(x1, 10, 25, Blocks.REDSTONE_TORCH);
    }

    static List<int[]> campfires() {
        List<int[]> out = new ArrayList<>();
        get().forEach((x, y, z, s) -> {
            if (s.is(Blocks.CAMPFIRE)) {
                out.add(new int[]{x, y, z});
            }
        });
        return out;
    }
}

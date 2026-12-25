package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.Furniture;
import com.mavmavcat.domkredit.house.Houses;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

public final class CityBuilder {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    static CityPlan PLAN = new CityPlan();
    private static Set<Integer> plannedOwned;
    public static final int VERSION = 2;
    private static Blueprint mansionBp;
    public static final int EDGE = 24;
    private static final BlockState[] PLASTER = new BlockState[]{
        Blocks.WHITE_TERRACOTTA.defaultBlockState(),
        Blocks.CALCITE.defaultBlockState(),
        Blocks.YELLOW_TERRACOTTA.defaultBlockState(),
        Blocks.SMOOTH_SANDSTONE.defaultBlockState(),
        Blocks.PINK_TERRACOTTA.defaultBlockState(),
        Blocks.LIGHT_GRAY_TERRACOTTA.defaultBlockState(),
        Blocks.CYAN_TERRACOTTA.defaultBlockState(),
        Blocks.ORANGE_TERRACOTTA.defaultBlockState()
    };
    private static final Block[] ROOF = new Block[]{
        Blocks.BRICK_STAIRS, Blocks.MUD_BRICK_STAIRS, Blocks.RED_NETHER_BRICK_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.GRANITE_STAIRS
    };
    private static final Block[] ROOF_SLAB = new Block[]{
        Blocks.BRICK_SLAB, Blocks.MUD_BRICK_SLAB, Blocks.RED_NETHER_BRICK_SLAB, Blocks.DEEPSLATE_TILE_SLAB, Blocks.GRANITE_SLAB
    };

    private CityBuilder() {
    }

    static void replan(Set<Integer> owned) {
        if (!owned.equals(plannedOwned)) {
            plannedOwned = new HashSet<>(owned);
            PLAN = new CityPlan(plannedOwned);
            CityLife.replanned();
        }
    }

    public static boolean inCity(int a, int w) {
        return a >= -152 && a <= 152 && w >= -128 && w <= 344;
    }

    /** Проверка готового города (аудит). */
    public static List<String> audit(ServerLevel level) {
        return List.of(debugFurniture(level));
    }

    /** Прямоугольник города в мире: x0, z0, x1, z1. */
    public static int[] worldBox() {
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return null;
        }

        int[] out = new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int a : new int[]{-150, 150}) {
            for (int w : new int[]{-126, 342}) {
                Vec3 v = f.world(a, w, 0.0);
                out[0] = Math.min(out[0], (int)v.x);
                out[1] = Math.min(out[1], (int)v.z);
                out[2] = Math.max(out[2], (int)v.x);
                out[3] = Math.max(out[3], (int)v.z);
            }
        }

        return out;
    }

    public static String debugFurniture(ServerLevel level) {
        CityLife.Frame f = CityLife.frame();
        if (f == null) {
            return "города нет";
        }

        int houses = 0;
        int furnished = 0;
        int items = 0;
        int beds = 0;
        int ladders = 0;

        for (CityPlan.Parcel p : PLAN.parcels) {
            if ((p.kind() == 0 || p.kind() == 1) && houses < 24) {
                houses++;
                int here = 0;

                for (int a = p.a0(); a <= p.a1(); a++) {
                    for (int w = p.w0(); w <= p.w1(); w++) {
                        Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);

                        for (int dy = 1; dy <= 16; dy++) {
                            BlockState s = level.getBlockState(BlockPos.containing(v.x, f.g() + dy, v.z));
                            if (Furniture.isFurniture(s)) {
                                here++;
                            }

                            if (s.getBlock() instanceof BedBlock) {
                                beds++;
                            }

                            if (s.is(Blocks.LADDER)) {
                                ladders++;
                            }
                        }
                    }
                }

                items += here;
                furnished += here > 0 ? 1 : 0;
            }
        }

        return "домов "
            + houses
            + ", с мебелью "
            + furnished
            + ", предметов мебели "
            + items
            + ", кроватей (по половинкам) "
            + beds
            + ", ступеней лестниц "
            + ladders;
    }

    public static double[] debugHouseView() {
        for (CityPlan.Parcel p : PLAN.parcels) {
            if (p.kind() == 0 && p.w0() > 0) {
                double[] e = CityLife.cell(p, 2);
                boolean alongFront = p.front() >= 2;
                int depth = alongFront ? p.w1() - p.w0() + 1 : p.a1() - p.a0() + 1;
                double[] t = CityLife.cell(p, depth - 3);
                Vec3 a = CityLife.point(e[0], e[1], 2.6);
                Vec3 b = CityLife.point(t[0], t[1], 1.4);
                return new double[]{a.x, a.y, a.z, b.x, b.y, b.z};
            }
        }

        return null;
    }

    private static void mansion(
        ServerLevel level, int x, int z, int a, int w, int g, CityPlan.Parcel p, Direction along, Direction right, MutableBlockPos pos, List<Runnable> later
    ) {
        if (!Country.get(level.getServer()).owners.containsKey(p.id())) {
            if (mansionBp == null) {
                mansionBp = Houses.mansion(true);
            }

            Blueprint bp = mansionBp;
            int width = p.a1() - p.a0() + 1;
            int depth = p.w1() - p.w0() + 1;
            int u = a - p.a0();
            int t = w - p.w0();
            Direction out = right.getOpposite();
            Direction plusU = along;
            int bx = u - (width - bp.width) / 2;
            int bz = t - Math.max(1, (depth - bp.depth) / 2);

            Rotation rot = switch (out) {
                case EAST -> Rotation.CLOCKWISE_90;
                case SOUTH -> Rotation.CLOCKWISE_180;
                case WEST -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.NONE;
            };
            boolean mirror = rot.rotate(Direction.EAST) != plusU;
            boolean inside = bx >= 0 && bx < bp.width && bz >= 0 && bz < bp.depth;

            for (int y = Math.min(0, bp.minY); y <= 24; y++) {
                pos.set(x, g - 1 + y, z);
                BlockState st;
                if (inside && y < bp.height && bp.has(bx, y, bz)) {
                    st = bp.get(bx, y, bz);
                    if (mirror) {
                        st = st.mirror(Mirror.FRONT_BACK);
                    }

                    st = st.rotate(rot);
                } else {
                    if (y < 0) {
                        continue;
                    }

                    if (y == 0) {
                        st = t == 0
                            ? Blocks.SMOOTH_STONE.defaultBlockState()
                            : (Math.abs(u - width / 2) <= 1 && bz < 0 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
                    } else if (y != 1 || inside || t <= 0 || u != 0 && u != width - 1 && t != depth - 1) {
                        st = AIR;
                    } else {
                        st = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
                    }
                }

                if (level.getBlockState(pos) != st) {
                    RailBuilder.put(level, pos, st, 2);
                }
            }

            if (t == 0 && u == width / 2 + 3) {
                BlockPos sp = new BlockPos(x, g, z);
                later.add(() -> sign(level, sp, out, "ПРОДАЁТСЯ", CityPlan.title(p), "в ратуше"));
            }
        }
    }

    /**
     * Что стоит внутри обычного дома в клетке (a, w) на высоте dy над полом — так же, как ставит стройка
     * (для особняков — null: у них свой чертёж). Нужно, чтобы найти место генератора в уже построенном доме.
     */
    static BlockState interior(CityPlan.Parcel p, int a, int w, int dy, Direction along, Direction right) {
        if (CityPlan.mansion(p) || !p.contains(a, w)) {
            return null;
        }

        boolean alongFront = p.front() >= 2;
        int width = alongFront ? p.a1() - p.a0() + 1 : p.w1() - p.w0() + 1;
        int depth = alongFront ? p.w1() - p.w0() + 1 : p.a1() - p.a0() + 1;
        int u = alongFront ? a - p.a0() : w - p.w0();

        int t = switch (p.front()) {
            case 0 -> a - p.a0();
            case 1 -> p.a1() - a;
            case 2 -> w - p.w0();
            default -> p.w1() - w;
        };

        Direction out = switch (p.front()) {
            case 0 -> along.getOpposite();
            case 1 -> along;
            case 2 -> right.getOpposite();
            default -> right;
        };
        int seed = Mth.murmurHash3Mixer(p.id() * -1640531527);
        int floors = p.kind() == 3 ? 3 : 2 + Math.floorMod(seed, 3);
        boolean shop = p.kind() == 1;
        Direction plusU = alongFront ? along : right;
        boolean inside = u >= 1 && u <= width - 2 && t > 1 && t < depth - 2;
        return inside && dy >= 1 && dy < floors * 4 ? CityInterior.at(p, width, depth, floors, seed, shop, u, dy, t, out, plusU) : null;
    }

    public static int[] forSaleIds() {
        return PLAN.forSale().stream().mapToInt(CityPlan.Parcel::id).toArray();
    }

    static boolean core(int a, int w) {
        return a >= -128 && a <= 128 && w >= -104 && w <= 320;
    }

    static void column(
        ServerLevel level, int x, int z, int a, int w, int g, int nat, Direction along, Direction right, MutableBlockPos pos, List<Runnable> later
    ) {
        int ground = g - 1;
        if (!core(a, w)) {
            double da = Math.max(0, Math.max(-128 - a, a - 112 - 16));
            double dw = Math.max(0, Math.max(-104 - w, w - 300 - 20));
            double f = Mth.clamp(Math.max(da, dw) / 24.0, 0.0, 1.0);
            int t = (int)Math.round(ground + (nat - 1 - ground) * f);
            fill(level, x, z, t, nat, Blocks.GRASS_BLOCK.defaultBlockState(), pos);
        } else {
            boolean river = w >= 268 && w <= 300;
            int floor = river ? ground - 6 : ground;
            fill(level, x, z, floor, nat, surface(a, w, floor), pos);
            if (!river) {
                CityPlan.Parcel p = PLAN.at(a, w);
                if (p != null) {
                    if (CityPlan.mansion(p)) {
                        mansion(level, x, z, a, w, g, p, along, right, pos, later);
                    } else {
                        house(level, x, z, a, w, g, p, along, right, pos, later);
                    }
                } else if (station(a, w)) {
                    stationHall(level, x, z, a, w, g, along, right, pos);
                } else if (Math.abs(a) <= 12 && w > 190 && w <= 212) {
                    townHall(level, x, z, a, w, g, along, right, pos);
                } else if (a >= 58 && a <= 82 && w >= 192 && w <= 218) {
                    church(level, x, z, a, w, g, pos);
                } else {
                    decor(level, x, z, a, w, g, along, right, pos, later);
                }
            } else {
                for (int y = floor + 1; y <= ground - 2; y++) {
                    pos.set(x, y, z);
                    RailBuilder.put(level, pos, Blocks.WATER.defaultBlockState(), 2);
                }
            }
        }
    }

    private static void fill(ServerLevel level, int x, int z, int top, int nat, BlockState surface, MutableBlockPos pos) {
        int from = Math.min(top, nat) - 3;
        int to = Math.max(top, nat) + 30;

        for (int y = from; y <= to; y++) {
            pos.set(x, y, z);
            BlockState cur = level.getBlockState(pos);
            if (!cur.hasBlockEntity()) {
                BlockState want = y < top - 2 ? Blocks.STONE.defaultBlockState() : (y < top ? Blocks.DIRT.defaultBlockState() : (y == top ? surface : AIR));
                if (cur != want) {
                    RailBuilder.put(level, pos, want, 2);
                }
            }
        }
    }

    private static BlockState surface(int a, int w, int y) {
        int h = Mth.murmurHash3Mixer(a * 73856093 ^ w * 19349663);
        if (w >= 268) {
            return Blocks.SAND.defaultBlockState();
        } else if (w >= 259) {
            return (a & 1) == 0 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.POLISHED_ANDESITE.defaultBlockState();
        } else {
            boolean square = w <= 74 && Math.abs(a) <= 34 && w > 44 || w >= 150 && w <= 190 && Math.abs(a) <= 24;
            if (square) {
                int ring = (int)Math.round(Math.hypot(a, w - (w <= 74 ? 60 : 170)));
                return ring % 4 == 0
                    ? Blocks.POLISHED_ANDESITE.defaultBlockState()
                    : ((a + w & 1) == 0 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            } else if (Math.abs(a) <= 4 && w > 74) {
                return Math.abs(a) == 4 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
            } else if (w < 0) {
                return (h & 7) == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
            } else {
                return (h & 7) < 2
                    ? Blocks.MOSSY_COBBLESTONE.defaultBlockState()
                    : ((h & 7) < 3 ? Blocks.ANDESITE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState());
            }
        }
    }

    private static void house(
        ServerLevel level, int x, int z, int a, int w, int g, CityPlan.Parcel p, Direction along, Direction right, MutableBlockPos pos, List<Runnable> later
    ) {
        boolean alongFront = p.front() >= 2;
        int width = alongFront ? p.a1() - p.a0() + 1 : p.w1() - p.w0() + 1;
        int depth = alongFront ? p.w1() - p.w0() + 1 : p.a1() - p.a0() + 1;
        int u = alongFront ? a - p.a0() : w - p.w0();

        int t = switch (p.front()) {
            case 0 -> a - p.a0();
            case 1 -> p.a1() - a;
            case 2 -> w - p.w0();
            default -> p.w1() - w;
        };

        Direction out;
        Direction var51 = out = switch (p.front()) {
            case 0 -> along.getOpposite();
            case 1 -> along;
            case 2 -> right.getOpposite();
            default -> right;
        };
        int seed = Mth.murmurHash3Mixer(p.id() * -1640531527);
        int floors = p.kind() == 3 ? 3 : 2 + Math.floorMod(seed, 3);
        int h = floors * 4;
        BlockState wall = PLASTER[Math.floorMod(seed >> 4, PLASTER.length)];
        boolean timber = Math.floorMod(seed >> 8, 3) == 0;
        if (timber) {
            wall = Blocks.CALCITE.defaultBlockState();
        }

        int ri = Math.floorMod(seed >> 12, ROOF.length);
        boolean shop = p.kind() == 1;
        Direction plusU = alongFront ? along : right;
        boolean sideOpen = u == 0 && PLAN.at(alongFront ? p.a0() - 1 : a, alongFront ? w : p.w0() - 1) == null
            || u == width - 1 && PLAN.at(alongFront ? p.a1() + 1 : a, alongFront ? w : p.w1() + 1) == null;
        int body0i = 1;
        int body1i = depth - 2;
        boolean inside = u >= 1 && u <= width - 2 && t > body0i && t < body1i;
        if (Country.get(level.getServer()).owners.containsKey(p.id())) {
            if (inside) {
                for (int dy = 1; dy < h; dy++) {
                    BlockState f = CityInterior.at(p, width, depth, floors, seed, shop, u, dy, t, out, plusU);
                    pos.set(x, g + dy, z);
                    if (f != null && level.getBlockState(pos).isAir()) {
                        RailBuilder.put(level, pos, f, 2);
                    }
                }
            }
        } else {
            if (t == 0 || t == depth - 1) {
                pos.set(x, g - 1, z);
                RailBuilder.put(level, pos, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
            }

            int body0 = 1;
            int body1 = depth - 2;
            boolean bodyCol = t >= body0 && t <= body1;
            boolean edgeU = u == 0 || u == width - 1;
            boolean edgeT = t == body0 || t == body1;
            int half = (body1 - body0) / 2;
            int k = Math.min(t - body0, body1 - t);
            int roofY = g + h + Math.max(0, bodyCol ? k : -1);

            for (int y = g; y <= g + h + half + 3; y++) {
                pos.set(x, y, z);
                BlockState st = null;
                int dy = y - g;
                if (!bodyCol) {
                    if (dy != h - 1 + 1 || t != 0 && t != depth - 1) {
                        if (dy >= 0 && dy < h) {
                            st = shop && t == 0 && dy == 3 ? awning(seed) : AIR;
                            if (!shop || t != 0 || dy != 3) {
                                st = flowers(u, dy, width, t, seed)
                                    ? Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)
                                    : AIR;
                            }
                        } else {
                            st = AIR;
                        }
                    } else {
                        Direction in = t == 0 ? out.getOpposite() : out;
                        st = ROOF[ri].defaultBlockState().setValue(StairBlock.FACING, in);
                    }
                } else if (dy == 0) {
                    st = Blocks.SPRUCE_PLANKS.defaultBlockState();
                } else if (dy < h) {
                    if (!edgeU && !edgeT) {
                        BlockState f = CityInterior.at(p, width, depth, floors, seed, shop, u, dy, t, out, plusU);
                        st = f != null
                            ? f
                            : (dy % 4 == 0 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : (dy % 4 == 3 && u == width / 2 && t == body0 + half ? lamp() : AIR));
                    } else {
                        st = wallBlock(u, t, dy, width, body0, body1, wall, timber, shop, out, seed, sideOpen);
                    }
                } else {
                    int over = dy - h;
                    if (over < k) {
                        st = edgeU ? (sideOpen && over == 1 && t == body0 + half ? Blocks.GLASS_PANE.defaultBlockState() : wall) : AIR;
                    } else if (over != k) {
                        st = AIR;
                    } else {
                        boolean ridge = (body1 - body0) % 2 == 0 && k == half;
                        if (ridge) {
                            st = ROOF_SLAB[ri].defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
                        } else {
                            Direction in = t - body0 < body1 - t ? out.getOpposite() : out;
                            st = ROOF[ri].defaultBlockState().setValue(StairBlock.FACING, in);
                        }
                    }

                    if (u == width - 2 && t == body0 + Math.max(1, half - 1) && over >= k && over <= k + 2) {
                        st = Blocks.BRICKS.defaultBlockState();
                    }
                }

                if (st != null) {
                    RailBuilder.put(level, pos, st, 2);
                }
            }

            if (bodyCol && t == body0 && u == width / 2) {
                Direction face = out;
                pos.set(x, g + 1, z);
                RailBuilder.put(
                    level,
                    pos,
                    Blocks.SPRUCE_DOOR
                        .defaultBlockState()
                        .setValue(DoorBlock.FACING, face.getOpposite())
                        .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER)
                        .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT),
                    2
                );
                pos.set(x, g + 2, z);
                RailBuilder.put(
                    level,
                    pos,
                    Blocks.SPRUCE_DOOR
                        .defaultBlockState()
                        .setValue(DoorBlock.FACING, face.getOpposite())
                        .setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER)
                        .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT),
                    2
                );
            }

            if ((p.kind() == 2 || p.kind() == 3) && t == 0 && u == width / 2 + 2) {
                BlockPos sp = new BlockPos(x, g, z);
                String title = CityPlan.title(p);
                later.add(() -> sign(level, sp, out, "ПРОДАЁТСЯ", title, "нужна раб. виза"));
            }
        }
    }

    private static BlockState wallBlock(
        int u, int t, int dy, int width, int body0, int body1, BlockState wall, boolean timber, boolean shop, Direction out, int seed, boolean sideOpen
    ) {
        boolean front = t == body0;
        boolean back = t == body1;
        boolean corner = (u == 0 || u == width - 1) && (front || back);
        if (dy == 1 && !shop) {
            return Blocks.STONE_BRICKS.defaultBlockState();
        }

        if (!timber || !corner && dy % 4 != 0 && (!front && !back && !sideOpen || Math.floorMod(!front && !back ? t : u, 4) != 0)) {
            if (corner) {
                return wall;
            }

            if (sideOpen && !front && !back) {
                int fy = dy % 4;
                return (fy == 2 || fy == 3) && Math.floorMod(t - body0, 2) == 0 ? Blocks.GLASS_PANE.defaultBlockState() : wall;
            }

            if (front || back) {
                if (front && u == width / 2 && dy <= 2) {
                    return AIR;
                }

                if (shop && front && dy <= 3 && u > 0 && u < width - 1) {
                    return dy == 3 ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : Blocks.GLASS_PANE.defaultBlockState();
                }

                int fy = dy % 4;
                if ((fy == 2 || fy == 3) && u % 2 == 1 && u > 0 && u < width - 1) {
                    return Blocks.GLASS_PANE.defaultBlockState();
                }
            }

            return wall;
        } else {
            return Blocks.DARK_OAK_LOG.defaultBlockState();
        }
    }

    private static boolean flowers(int u, int dy, int width, int t, int seed) {
        return t == 0 && dy % 4 == 1 && dy >= 5 && u % 2 == 1 && u > 0 && u < width - 1 && Math.floorMod(seed >> 16, 2) == 0;
    }

    private static BlockState awning(int seed) {
        Block[] wool = new Block[]{Blocks.RED_WOOL, Blocks.GREEN_WOOL, Blocks.BLUE_WOOL, Blocks.YELLOW_WOOL};
        return wool[Math.floorMod(seed >> 20, wool.length)].defaultBlockState();
    }

    private static BlockState lamp() {
        return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
    }

    static boolean station(int a, int w) {
        return Math.abs(a) <= 36 && w >= 10 && w <= 44;
    }

    private static void stationHall(ServerLevel level, int x, int z, int a, int w, int g, Direction along, Direction right, MutableBlockPos pos) {
        int aa = Math.abs(a);
        int w0 = 10;
        int w1 = 44;
        int cornice = 16;
        double mid = (w0 + w1) / 2.0;
        double halfW = (w1 - w0) / 2.0;
        int vault = (int)Math.round(cornice + 7.0 * Math.sqrt(Math.max(0.0, 1.0 - Math.pow((w - mid) / halfW, 2.0))));
        boolean towerA = aa >= 30 && w >= w1 - 6;
        boolean perimeter = aa == 36 || w == w0 || w == w1;

        for (int dy = 0; dy <= 30; dy++) {
            pos.set(x, g + dy, z);
            BlockState st = AIR;
            if (dy == 0) {
                st = (a + w & 1) == 0 ? Blocks.POLISHED_DIORITE.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState();
                if (!perimeter && (aa % 9 == 4 && Math.abs(w - 27) % 10 == 3 || w == w0 + 4 && aa % 6 == 3)) {
                    st = Blocks.SEA_LANTERN.defaultBlockState();
                }
            } else if (towerA) {
                st = tower(aa, w, dy, w1);
            } else if (perimeter && dy <= cornice) {
                boolean portal = (w == w1 || w == w0) && aa <= 4 && dy <= 7 - Math.max(0, aa - 2);
                boolean pil = aa % 6 == 0 || aa == 36;
                if (portal) {
                    st = AIR;
                } else if (dy == 1 || dy == cornice || dy == cornice - 1) {
                    st = Blocks.CHISELED_SANDSTONE.defaultBlockState();
                } else if (pil) {
                    st = Blocks.QUARTZ_PILLAR.defaultBlockState();
                } else {
                    int ph = aa % 6;
                    int top = 12 + (ph == 3 ? 1 : 0);
                    st = dy >= 3 && dy <= top ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState();
                }

                if (w == w1 && aa <= 2 && dy >= 10 && dy <= 14) {
                    st = Blocks.SMOOTH_QUARTZ.defaultBlockState();
                }
            } else if (dy > cornice && dy <= vault + 1) {
                if (dy == vault || dy == vault + 1 && perimeter) {
                    st = aa % 6 == 0 ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.GLASS.defaultBlockState();
                } else if (perimeter && dy < vault) {
                    st = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
                }
            } else if (!perimeter && dy == 1) {
                if (w == w0 + 2 && a >= -24 && a <= -10) {
                    st = Blocks.SMOOTH_QUARTZ.defaultBlockState();
                } else if (w == w0 + 2 && a >= 10 && a <= 20) {
                    st = Blocks.DARK_OAK_PLANKS.defaultBlockState();
                } else if ((w == 24 || w == 30) && aa >= 4 && aa <= 26 && aa % 6 != 0) {
                    st = Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, right);
                }
            } else if (perimeter || dy != 2 || w != w0 + 2 || (a < -24 || a > -10) && (a < 10 || a > 20)) {
                if (!perimeter && dy == cornice - 2 && aa % 9 == 4 && Math.abs(w - 27) % 10 == 3) {
                    st = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
                } else if (!perimeter && dy == cornice - 1 && aa % 9 == 4 && Math.abs(w - 27) % 10 == 3) {
                    st = Blocks.IRON_CHAIN.defaultBlockState();
                }
            } else {
                st = Blocks.GLASS_PANE.defaultBlockState();
            }

            if (dy > vault + 1 && !towerA) {
                st = AIR;
            }

            RailBuilder.put(level, pos, st, 2);
        }
    }

    private static BlockState tower(int aa, int w, int dy, int w1) {
        int a0 = 30;
        int top = 26;
        boolean wall = aa == a0 || aa == 36 || w == w1 - 6 || w == w1;
        if (dy <= top) {
            if (!wall) {
                return dy != 16 && dy != top ? AIR : Blocks.SMOOTH_SANDSTONE.defaultBlockState();
            }

            if (w == w1 && aa >= a0 + 2 && aa <= a0 + 4 && dy >= 20 && dy <= 23) {
                return Blocks.SMOOTH_QUARTZ.defaultBlockState();
            }

            if (aa != a0 && aa != 36 || w != w1 - 6 && w != w1) {
                if (dy < 4 || dy > 14 || aa != a0 + 3 && w != w1 - 3) {
                    return dy == top ? Blocks.CHISELED_SANDSTONE.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState();
                } else {
                    return Blocks.GLASS_PANE.defaultBlockState();
                }
            } else {
                return Blocks.QUARTZ_PILLAR.defaultBlockState();
            }
        } else {
            int r = 3 - (dy - top - 1) / 2;
            int ca = a0 + 3;
            int cw = w1 - 3;
            if (r < 0) {
                return dy <= top + 10 && aa == ca && w == cw ? Blocks.LIGHTNING_ROD.defaultBlockState() : AIR;
            } else {
                return Math.abs(aa - ca) <= r && Math.abs(w - cw) <= r ? Blocks.DEEPSLATE_TILES.defaultBlockState() : AIR;
            }
        }
    }

    private static void townHall(ServerLevel level, int x, int z, int a, int w, int g, Direction along, Direction right, MutableBlockPos pos) {
        int aa = Math.abs(a);
        int w0 = 191;
        int w1 = 212;
        boolean perimeter = aa == 12 || w == w0 || w == w1;
        boolean tower = aa <= 3 && w >= w0 && w <= w0 + 6;
        int eaves = 13;

        for (int dy = 0; dy <= 34; dy++) {
            pos.set(x, g + dy, z);
            BlockState st = AIR;
            if (dy == 0) {
                st = Blocks.POLISHED_ANDESITE.defaultBlockState();
            } else if (tower && dy > eaves) {
                int top = 28;
                boolean tw = aa == 3 || w == w0 || w == w0 + 6;
                if (dy <= top) {
                    st = !tw
                        ? (dy == top ? Blocks.STONE_BRICKS.defaultBlockState() : AIR)
                        : (
                            w == w0 && aa <= 1 && dy >= 20 && dy <= 23
                                ? Blocks.SMOOTH_QUARTZ.defaultBlockState()
                                : (dy % 5 == 0 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState())
                        );
                } else {
                    int r = 3 - (dy - top - 1) / 2;
                    st = r >= 0 && aa <= r && Math.abs(w - (w0 + 3)) <= r ? Blocks.OXIDIZED_COPPER.defaultBlockState() : AIR;
                }
            } else if (perimeter && dy <= eaves) {
                boolean door = w == w0 && aa <= 1 && dy <= 4;
                if (door) {
                    st = AIR;
                } else if (dy != 1 && dy != eaves && dy % 5 != 0) {
                    if (aa % 3 != 1 || dy % 5 != 2 && dy % 5 != 3) {
                        st = Blocks.YELLOW_TERRACOTTA.defaultBlockState();
                    } else {
                        st = Blocks.GLASS_PANE.defaultBlockState();
                    }
                } else {
                    st = Blocks.STONE_BRICKS.defaultBlockState();
                }
            } else if (dy > eaves && !tower) {
                int k = Math.min(w - w0, w1 - w);
                int over = dy - eaves - 1;
                if (over < k && aa < 12) {
                    st = AIR;
                } else if (over == k) {
                    st = Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, w - w0 < w1 - w ? right : right.getOpposite());
                } else if (over < k && aa == 12) {
                    st = Blocks.YELLOW_TERRACOTTA.defaultBlockState();
                }
            } else if (dy % 5 == 0 && dy < eaves) {
                st = Blocks.SPRUCE_PLANKS.defaultBlockState();
            }

            RailBuilder.put(level, pos, st, 2);
        }
    }

    private static void church(ServerLevel level, int x, int z, int a, int w, int g, MutableBlockPos pos) {
        int la = a - 58;
        int lw = w - 192;
        int wa = 24;
        int ww = 26;
        boolean spire = la >= wa / 2 - 3 && la <= wa / 2 + 3 && lw <= 6;
        boolean perimeter = la == 0 || la == wa || lw == 0 || lw == ww;

        for (int dy = 0; dy <= 44; dy++) {
            pos.set(x, g + dy, z);
            BlockState st = AIR;
            if (dy == 0) {
                st = Blocks.STONE_BRICKS.defaultBlockState();
            } else if (spire) {
                int sa = Math.abs(la - wa / 2);
                int top = 24;
                if (dy <= top) {
                    boolean wall = sa == 3 || lw == 0 || lw == 6;
                    st = !wall
                        ? AIR
                        : (
                            lw == 0 && sa <= 1 && dy <= 5
                                ? AIR
                                : (dy >= 14 && dy <= 18 && sa <= 1 ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState())
                        );
                } else {
                    int r = 3 - (dy - top) / 4;
                    st = r >= 0 && sa <= r && Math.abs(lw - 3) <= r
                        ? Blocks.DEEPSLATE_TILES.defaultBlockState()
                        : (dy <= top + 18 && sa == 0 && lw == 3 ? Blocks.LIGHTNING_ROD.defaultBlockState() : AIR);
                }
            } else if (perimeter && dy <= 11) {
                st = (la % 4 == 2 || lw % 4 == 2) && dy >= 3 && dy <= 9
                    ? Blocks.GLASS_PANE.defaultBlockState()
                    : (dy == 11 ? Blocks.STONE_BRICK_SLAB.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
            } else if (dy > 11) {
                int k = Math.min(la, wa - la);
                int over = dy - 12;
                if (over == k) {
                    st = Blocks.DEEPSLATE_TILES.defaultBlockState();
                } else if (over < k && (lw == 0 || lw == ww)) {
                    st = Blocks.STONE_BRICKS.defaultBlockState();
                }
            } else if (dy == 1 && lw > 8 && lw < ww - 3 && la % 3 != 0 && la > 2 && la < wa - 2) {
                st = Blocks.SPRUCE_SLAB.defaultBlockState();
            }

            RailBuilder.put(level, pos, st, 2);
        }
    }

    private static void decor(ServerLevel level, int x, int z, int a, int w, int g, Direction along, Direction right, MutableBlockPos pos, List<Runnable> later) {
        double fd = Math.hypot(a, w - 60);
        if (fd <= 6.5) {
            pos.set(x, g, z);
            if (fd > 5.5) {
                RailBuilder.put(level, pos, Blocks.STONE_BRICK_WALL.defaultBlockState(), 2);
            } else if (fd <= 1.2) {
                for (int y = g; y <= g + 3; y++) {
                    pos.set(x, y, z);
                    RailBuilder.put(level, pos, y == g + 3 ? Blocks.WATER.defaultBlockState() : Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), 2);
                }
            } else {
                pos.set(x, g - 1, z);
                RailBuilder.put(level, pos, Blocks.WATER.defaultBlockState(), 2);
            }
        } else {
            boolean lampSpot = Math.abs(a) == 5 && w > 74 && Math.floorMod(w, 12) == 0
                || w == 74 && Math.floorMod(a, 10) == 5
                || w == 260 && Math.floorMod(a, 12) == 0;
            if (lampSpot) {
                for (int y = g; y <= g + 3; y++) {
                    pos.set(x, y, z);
                    RailBuilder.put(level, pos, y == g + 3 ? Blocks.LANTERN.defaultBlockState() : Blocks.DARK_OAK_FENCE.defaultBlockState(), 2);
                }
            } else if (w == 267) {
                pos.set(x, g, z);
                RailBuilder.put(level, pos, Blocks.STONE_BRICK_WALL.defaultBlockState(), 2);
            } else {
                if (Math.abs(a) == 7 && w > 76 && Math.floorMod(w, 12) == 6 && PLAN.at(a, w) == null) {
                    later.add(() -> tree(level, x, g, z));
                }

                if (w >= 156 && w <= 184 && Math.abs(a) >= 8 && Math.abs(a) <= 20 && Math.floorMod(a, 8) < 4 && Math.floorMod(w, 10) < 4) {
                    boolean post = Math.floorMod(a, 8) == 0 || Math.floorMod(a, 8) == 3;
                    boolean counter = Math.floorMod(w, 10) == 0;
                    if (post && (Math.floorMod(w, 10) == 0 || Math.floorMod(w, 10) == 3)) {
                        for (int y = g; y <= g + 2; y++) {
                            pos.set(x, y, z);
                            RailBuilder.put(level, pos, Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
                        }
                    } else if (counter) {
                        pos.set(x, g, z);
                        RailBuilder.put(level, pos, Blocks.BARREL.defaultBlockState(), 2);
                    }

                    pos.set(x, g + 3, z);
                    Block[] wool = new Block[]{Blocks.RED_WOOL, Blocks.WHITE_WOOL};
                    RailBuilder.put(level, pos, wool[Math.floorMod(a + w, 2)].defaultBlockState(), 2);
                }
            }
        }
    }

    private static void tree(ServerLevel level, int x, int g, int z) {
        MutableBlockPos p = new MutableBlockPos();

        for (int i = 0; i < 4; i++) {
            p.set(x, g + i, z);
            RailBuilder.put(level, p, Blocks.OAK_LOG.defaultBlockState(), 2);
        }

        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 3; dy <= 5; dy++) {
                    if (Math.abs(dx) + Math.abs(dz) + Math.max(0, dy - 4) * 2 <= 3) {
                        p.set(x + dx, g + dy, z + dz);
                        if (level.getBlockState(p).isAir()) {
                            RailBuilder.put(level, p, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2);
                        }
                    }
                }
            }
        }
    }

    private static void sign(ServerLevel level, BlockPos pos, Direction face, String l0, String l1, String l2) {
        int rot = switch (face) {
            case SOUTH -> 0;
            case WEST -> 4;
            case NORTH -> 8;
            default -> 12;
        };
        RailBuilder.put(level, pos, Blocks.DARK_OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rot), 3);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sb) {
            sb.setText(sb.getFrontText().setMessage(0, Component.literal(l0)).setMessage(1, Component.literal(l1)).setMessage(2, Component.literal(l2)), true);
            sb.setChanged();
        }
    }

    private static BlockState stairs(Block b, Direction f, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, f).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }
}

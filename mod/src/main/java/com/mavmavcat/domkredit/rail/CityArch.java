package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.Houses;
import com.mavmavcat.domkredit.house.Interior;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.block.state.properties.WallSide;

/**
 * Здания Штайнбурга. Чертёж: x — вдоль фасада, z — вглубь (z = 0 — у тротуара, фасад смотрит на север),
 * y = 0 — уровень мостовой, y = 1 — первый блок над ней. Дверь каждого здания — посередине фасада (x = ширина / 2).
 */
final class CityArch {
    /** Табличка: где висит и что написано. */
    record Plate(int x, int y, int z, Direction facing, String[] text) {
    }

    static final class Built {
        final Blueprint b;
        final List<Plate> plates = new ArrayList<>();
        /** Места за прилавком и у рабочего стола {x, z, поворот: 0 — лицом к двери, 1 — вглубь, 2 — влево, 3 — вправо}; первое — начальник. */
        final List<double[]> staff = new ArrayList<>();
        /** Места посетителей. */
        final List<double[]> guests = new ArrayList<>();
        /** Этажи с лестницей и высота этажа — для проверки, что на каждый можно подняться и ниоткуда не упасть (0 — не проверять). */
        int floors;
        int fh;

        Built(int w, int h, int d) {
            this.b = new Blueprint(w, h, d);
        }
    }

    private static final Direction N = Direction.NORTH;
    private static final Direction S = Direction.SOUTH;
    private static final Direction E = Direction.EAST;
    private static final Direction W = Direction.WEST;
    static final BlockState PANE = Blocks.GLASS_PANE.defaultBlockState();
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final String[] COLOR = new String[]{"light_gray", "gray", "brown", "green", "blue", "red", "white", "black"};
    private static final Block[] BED = new Block[]{
        Blocks.RED_BED, Blocks.BLUE_BED, Blocks.GREEN_BED, Blocks.YELLOW_BED, Blocks.WHITE_BED, Blocks.LIGHT_BLUE_BED
    };

    /** Отделка дома: стена, отделка (карнизы, наличники), цоколь, брус (фахверк) или null, крыша, дверь, ставни, пол. */
    record Style(Block wall, Block trim, Block trimStairs, Block trimSlab, Block base, Block post, Block roof, Block roofSlab, Block door, Block shutter,
        Block floor, String wood) {
    }

    static final Style[] TOWN = new Style[]{
        new Style(Blocks.WHITE_TERRACOTTA, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.STONE_BRICKS, Blocks.DARK_OAK_LOG,
            Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.DARK_OAK_DOOR, Blocks.SPRUCE_TRAPDOOR, Blocks.SPRUCE_PLANKS, "dark_oak"),
        new Style(Blocks.YELLOW_TERRACOTTA, Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.SMOOTH_QUARTZ_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.OAK_DOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.OAK_PLANKS, "oak"),
        new Style(Blocks.BRICKS, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DARK_OAK_DOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.SPRUCE_PLANKS, "spruce"),
        new Style(Blocks.CALCITE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.COBBLESTONE, Blocks.SPRUCE_LOG,
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.SPRUCE_PLANKS, "spruce"),
        new Style(Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.SMOOTH_QUARTZ_SLAB, Blocks.POLISHED_ANDESITE, null,
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.BIRCH_DOOR, Blocks.OAK_TRAPDOOR, Blocks.BIRCH_PLANKS, "birch"),
        new Style(Blocks.SMOOTH_SANDSTONE, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_SLAB, Blocks.SPRUCE_DOOR, Blocks.SPRUCE_TRAPDOOR, Blocks.OAK_PLANKS, "oak"),
        new Style(Blocks.PINK_TERRACOTTA, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.DARK_OAK_DOOR, Blocks.SPRUCE_TRAPDOOR, Blocks.SPRUCE_PLANKS, "dark_oak"),
        new Style(Blocks.WHITE_CONCRETE, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_ANDESITE_STAIRS, Blocks.POLISHED_ANDESITE_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DARK_OAK_DOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.BIRCH_PLANKS, "birch")
    };
    private static final Style CIVIC_SAND = TOWN[1];
    private static final Style CIVIC_BRICK = TOWN[2];
    private static final Style CIVIC_STONE = TOWN[5];
    private static final Style CIVIC_WHITE = TOWN[7];

    private static final Map<String, Built> CACHE = new LinkedHashMap<>(32, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Built> e) {
            return this.size() > 28;
        }
    };

    private CityArch() {
    }

    static void reset() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    static Built of(CityPlan plan, CityPlan.Parcel p) {
        String key = p.id() + "/" + p.a0() + "/" + p.w0();
        synchronized (CACHE) {
            Built x = CACHE.get(key);
            if (x == null) {
                x = make(plan, p);
                blind(x.b);
                finish(x.b);
                CACHE.put(key, x);
            }

            return x;
        }
    }

    private static Built make(CityPlan plan, CityPlan.Parcel p) {
        int w = p.width();
        int d = p.depth();
        int seed = Mth.murmurHash3Mixer(p.id() * -1640531527 ^ 0x5B17);
        // видна ли боковая стена: рядом нет соседнего дома
        double[] l = p.aw(-1, 5);
        double[] r = p.aw(w, 5);
        boolean openL = plan.at(Mth.floor(l[0]), Mth.floor(l[1])) == null;
        boolean openR = plan.at(Mth.floor(r[0]), Mth.floor(r[1])) == null;
        Built x = switch (p.type()) {
            case MANSION -> mansion(w, d);
            case VILLA -> villa(p, w, d, seed);
            case APARTMENTS -> apartments(w, d, seed);
            case WORKERS -> workers(w, d, seed);
            case HOTEL, LABOUR, POST, GUARD, SCHOOL, CLINIC, MUSEUM -> civic(p.type(), w, d);
            case CAFE, RESTAURANT -> CityPlaces.eatery(p, w, d, seed);
            case CINEMA -> CityPlaces.cinema(w, d);
            case POOL -> CityPlaces.pool(w, d);
            case DEPOT, GOODS -> hall(p.type(), w, d, seed);
            case BUILDERS -> builders(w, d);
            case ARTEL -> artel(w, d);
            case TOWNHALL -> townHall(w, d);
            case CHURCH -> church(w, d);
            case PARK -> park(w, d, seed);
            case YARD -> yard(w, d, seed);
            case ALLOTMENT -> allotment(w, d, seed);
            case CEMETERY -> cemetery(w, d, seed);
            case PARKING -> parking(w, d);
            default -> townhouse(p, w, d, seed, openL, openR);
        };

        if (CityPlan.building(p) && p.type() != CityPlan.Type.MANSION) {
            int c = w / 2;
            int z = x.b.width == w ? doorZ(x.b, c) : -1;
            if (z >= 1) {
                String[] a = plan.plate(p);
                String[] words = a[0].split(" ", 2);
                x.plates.add(new Plate(c + 1, 2, z - 1, N, new String[]{words[0], words.length > 1 ? words[1] : "", a[1].isEmpty() ? "" : "№ " + a[1], ""}));
                if (!p.name().isEmpty() && p.kind() != CityPlan.SALE) {
                    x.plates.add(new Plate(c, 3, z - 1, N, wrap(p.name())));
                }
            }
        }

        return x;
    }

    /** На какой глубине стоит входная дверь (−1 — двери нет). */
    static int doorZ(Blueprint b, int c) {
        for (int z = 0; z < b.depth; z++) {
            if (b.get(c, 1, z).getBlock() instanceof net.minecraft.world.level.block.DoorBlock) {
                return z;
            }
        }

        return -1;
    }

    /** Глухой ли блок целиком: за таким окно бессмысленно. */
    static boolean full(BlockState s) {
        return s.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
    }

    static boolean pane(BlockState s) {
        return s.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock && !s.is(Blocks.IRON_BARS);
    }

    /**
     * Окна, за которыми вплотную шкаф, полка или торец перегородки: сзади и сбоку окно закладывается стеной, на фасаде у шкафа
     * убирается верх (окно остаётся), а окно в торец перегородки закладывается.
     */
    private static void blind(Blueprint b) {
        List<int[]> panes = new ArrayList<>();
        b.forEach((x, y, z, s) -> {
            if (pane(s)) {
                panes.add(new int[]{x, y, z});
            }
        });
        panes.sort((p, q) -> p[1] - q[1]);
        int front = doorZ(b, b.width / 2);
        Map<int[], BlockState> put = new LinkedHashMap<>();
        for (int[] p : panes) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int dx = d.getStepX();
                int dz = d.getStepZ();
                BlockState in = b.get(p[0] + dx, p[1], p[2] + dz);
                if (!full(in) || !facesOut(b, p, d)) {
                    continue;
                }

                if (d == S && p[2] <= front && shelf(in) && shelf(b.get(p[0], p[1] - 1, p[2] + 1))) {
                    for (int y = p[1]; shelf(b.get(p[0], y, p[2] + 1)); y++) {
                        b.air(p[0], y, p[2] + 1);
                    }

                    continue;
                }

                for (int h = -1; h <= 1; h += 2) {
                    for (int y = p[1] + Math.min(h, 0); pane(b.get(p[0], y, p[2])); y += h) {
                        put.put(new int[]{p[0], y, p[2]}, course(b, p[0], y, p[2], d));
                    }
                }

                put.put(p, course(b, p[0], p[1], p[2], d));
            }
        }

        put.forEach((q, s) -> b.set(q[0], q[1], q[2], s));
    }

    private static boolean shelf(BlockState s) {
        String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return s.is(Blocks.BOOKSHELF) || s.is(Blocks.CHISELED_BOOKSHELF) || s.is(Blocks.BARREL) || n.contains("cabinet");
    }

    /** Наружное ли это окно, если внутрь — сторона d: снаружи до края участка нет стен, внутри стена напротив есть. */
    private static boolean facesOut(Blueprint b, int[] p, Direction d) {
        for (int i = 1; i < 40; i++) {
            int x = p[0] - d.getStepX() * i;
            int z = p[2] - d.getStepZ() * i;
            if (x < 0 || z < 0 || x >= b.width || z >= b.depth) {
                break;
            }

            BlockState s = b.get(x, p[1], z);
            if (pane(s) || full(s) && !(s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock)) {
                return false;
            }
        }

        for (int i = 2; i < 40; i++) {
            BlockState s = b.get(p[0] + d.getStepX() * i, p[1], p[2] + d.getStepZ() * i);
            if (pane(s) || full(s)) {
                return true;
            }
        }

        return false;
    }

    /** Чем сложен этот ряд стены: самый частый глухой блок. */
    private static BlockState course(Blueprint b, int x, int y, int z, Direction d) {
        Map<BlockState, Integer> n = new LinkedHashMap<>();
        for (int i = 0; i < (d.getAxis() == Axis.Z ? b.width : b.depth); i++) {
            BlockState s = d.getAxis() == Axis.Z ? b.get(i, y, z) : b.get(x, y, i);
            if (full(s) && !s.hasProperty(BlockStateProperties.AXIS)) {
                n.merge(s, 1, Integer::sum);
            }
        }

        return n.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(st(Blocks.BRICKS));
    }

    static String[] wrap(String s) {
        String[] out = new String[]{"", "", "", ""};
        int k = 0;
        for (String word : s.split(" ")) {
            if (!out[k].isEmpty() && out[k].length() + word.length() + 1 > 14 && k < 3) {
                k++;
            }

            out[k] = out[k].isEmpty() ? word : out[k] + " " + word;
        }

        return k < 2 ? new String[]{"", out[0], out[1], ""} : out;
    }

    // ===================== общие части =====================

    static BlockState st(Block b) {
        return b.defaultBlockState();
    }

    static BlockState lamp() {
        return Blueprint.lantern(true);
    }

    /** Колонны окон на фасаде от x0 до x1 включительно, симметрично. */
    static boolean window(int x, int x0, int x1) {
        int n = x1 - x0 + 1;
        int i = Math.min(x - x0, x1 - x);
        if (i < 1) {
            return false;
        }

        if (n % 3 == 0) {
            return i % 3 == 1;
        }

        int half = (n - 1) / 2;
        if (n % 2 == 1 && i == half) {
            return n % 4 != 1 || n == 13;
        }

        return i % 3 == 1 || i % 3 == 2;
    }

    /**
     * Коробка здания: цоколь, стены этажами по fh блоков, межэтажные пояса, окна, перекрытия, карниз.
     * Окна — на передней и задней стене всегда, на боковых — если они видны.
     */
    static void shell(Blueprint b, Style s, int x0, int x1, int z0, int z1, int floors, int fh, boolean left, boolean right) {
        int top = floors * fh;
        b.fill(x0, 0, z0, x1, 0, z1, s.floor());
        b.walls(x0, 1, z0, x1, top, z1, s.wall());
        b.walls(x0, 1, z0, x1, 1, z1, s.base());
        b.walls(x0, 0, z0, x1, 0, z1, s.base());
        for (int k = 1; k <= floors; k++) {
            b.fill(x0 + 1, k * fh, z0 + 1, x1 - 1, k * fh, z1 - 1, s.floor());
        }

        for (int k = 0; k < floors; k++) {
            int y0 = k * fh;
            for (int side = 0; side < 2; side++) {
                int z = side == 0 ? z0 : z1;
                for (int x = x0 + 1; x < x1; x++) {
                    if (window(x, x0, x1)) {
                        b.fill(x, y0 + 2, z, x, y0 + fh - 1, z, PANE);
                        if (s.post() == null) {
                            b.set(x, y0 + fh, z, s.trim());
                            if (y0 > 0 || side == 1) {
                                b.set(x, y0 + 1, z, s.trim());
                            }
                        }
                    }
                }

                // пояс между этажами
                for (int x = x0; x <= x1; x++) {
                    if (s.post() != null) {
                        b.set(x, y0 + fh, z, Blueprint.log(s.post(), Axis.X));
                    } else if (k == floors - 1) {
                        b.set(x, y0 + fh, z, s.trim());
                    }
                }
            }

            for (int side = 0; side < 2; side++) {
                int x = side == 0 ? x0 : x1;
                boolean open = side == 0 ? left : right;
                for (int z = z0 + 1; z < z1; z++) {
                    if (open && window(z, z0, z1) && (z - z0) % 3 != 0) {
                        b.fill(x, y0 + 2, z, x, y0 + fh - 1, z, PANE);
                    }

                    if (s.post() != null && open) {
                        b.set(x, y0 + fh, z, Blueprint.log(s.post(), Axis.Z));
                    }
                }
            }
        }

        // углы
        for (int[] q : new int[][]{{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
            b.fill(q[0], 1, q[1], q[0], top, q[1], s.post() != null ? s.post() : s.trim());
        }

        // брус между окнами (фахверк) — простенки в одну клетку
        if (s.post() != null) {
            for (int x = x0 + 1; x < x1; x++) {
                if (!window(x, x0, x1) && (window(x - 1, x0, x1) || window(x + 1, x0, x1))) {
                    for (int y = fh + 1; y < top; y++) {
                        if (y % fh != 0) {
                            b.set(x, y, z0, s.post());
                            b.set(x, y, z1, s.post());
                        }
                    }
                }
            }
        }
    }

    /** Ставни по бокам одиночных окон, на слое перед стеной. */
    private static void shutters(Blueprint b, Style s, int x0, int x1, int z, int from, int floors, int fh) {
        if ((x1 - x0 + 1) % 3 != 0) {
            return;
        }

        for (int k = from; k < floors; k++) {
            for (int x = x0 + 1; x < x1; x++) {
                if (window(x, x0, x1)) {
                    for (int y = k * fh + 2; y < (k + 1) * fh; y++) {
                        for (int dx : new int[]{-1, 1}) {
                            if (!b.has(x + dx, y, z)) {
                                b.set(x + dx, y, z, Blueprint.trapdoor(s.shutter(), N, false, true));
                            }
                        }
                    }
                }
            }
        }
    }

    static Block stairBlock(String wood) {
        return switch (wood) {
            case "dark_oak" -> Blocks.DARK_OAK_STAIRS;
            case "spruce" -> Blocks.SPRUCE_STAIRS;
            case "birch" -> Blocks.BIRCH_STAIRS;
            default -> Blocks.OAK_STAIRS;
        };
    }

    static Block fence(String wood) {
        return switch (wood) {
            case "dark_oak" -> Blocks.DARK_OAK_FENCE;
            case "spruce" -> Blocks.SPRUCE_FENCE;
            case "birch" -> Blocks.BIRCH_FENCE;
            default -> Blocks.OAK_FENCE;
        };
    }

    /** Дерево с круглой кроной. */
    static void tree(Blueprint b, int x, int z, int h, Block log, Block leaf) {
        b.fill(x, 1, z, x, h, z, log);
        b.crown(x, h - 1, z, 2, leaf, true);
        b.crown(x, h, z, 2, leaf, true);
        b.crown(x, h + 1, z, 1, leaf, false);
        b.crown(x, h + 2, z, 1, leaf, true);
        b.set(x, 0, z, Blocks.DIRT);
    }

    static void bench(Blueprint b, int x, int z, Direction back, int len) {
        Direction along = back.getAxis() == Axis.Z ? E : S;
        for (int i = 0; i < len; i++) {
            b.set(x + along.getStepX() * i, 1, z + along.getStepZ() * i, Blueprint.stairs(Blocks.SPRUCE_STAIRS, back));
        }
    }

    static void lampPost(Blueprint b, int x, int z) {
        b.fill(x, 1, z, x, 3, z, Blocks.DARK_OAK_FENCE);
        b.set(x, 4, z, Blueprint.lantern(false));
    }

    static Block flower(int h) {
        Block[] f = new Block[]{Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.PINK_TULIP, Blocks.DANDELION, Blocks.AZURE_BLUET};
        return f[Math.floorMod(h, f.length)];
    }

    // ===================== городской дом и магазин =====================

    private static Built townhouse(CityPlan.Parcel p, int w, int d, int seed, boolean left, boolean right) {
        CityPlan.Type type = p.type();
        boolean live = p.kind() == CityPlan.SALE || p.kind() == CityPlan.RIVER_HOUSE;
        boolean shop = type != CityPlan.Type.TOWNHOUSE && type != CityPlan.Type.RIVER;
        int depth = d >= 16 ? 12 : Math.min(10, d - 2);
        int z1 = 1;
        int z2 = depth;
        int floors = type == CityPlan.Type.RIVER || live ? 3 : 2 + Math.floorMod(seed >> 3, 2);
        Style s = TOWN[Math.floorMod(seed >> 6, TOWN.length)];
        Built out = new Built(w, floors * 4 + 14, d);
        Blueprint b = out.b;
        out.floors = floors;
        out.fh = 4;
        int c = w / 2;
        int top = floors * 4;
        b.fill(0, 0, 0, w - 1, 0, 0, Blocks.SMOOTH_STONE);
        shell(b, s, 0, w - 1, z1, z2, floors, 4, left, right);
        shutters(b, s, 0, w - 1, 0, shop ? 1 : 0, floors, 4);

        // --- вход ---
        b.fill(c - 1, 1, z1, c + 1, 3, z1, s.wall());
        b.fill(c - 1, 1, z1, c + 1, 1, z1, s.base());
        b.set(c, 3, z1, s.trim());
        b.fill(c - 1, 1, 0, c + 1, 3, 0, (BlockState)null);
        b.door(c, 1, z1, s.door(), N, false);
        if (shop) {
            for (int x = 1; x < w - 1; x++) {
                if (Math.abs(x - c) > 1) {
                    b.set(x, 1, z1, s.trim());
                    b.fill(x, 2, z1, x, 3, z1, PANE);
                }
            }

            Block[] stripe = switch (type) {
                case BAKERY -> new Block[]{Blocks.ORANGE_WOOL, Blocks.WHITE_WOOL};
                case FISH -> new Block[]{Blocks.BLUE_WOOL, Blocks.WHITE_WOOL};
                case SHOP_FLOWERS -> new Block[]{Blocks.PINK_WOOL, Blocks.WHITE_WOOL};
                case SHOP_PHARMACY -> new Block[]{Blocks.LIME_WOOL, Blocks.WHITE_WOOL};
                case SHOP_BOOKS -> new Block[]{Blocks.BROWN_WOOL, Blocks.LIGHT_GRAY_WOOL};
                default -> new Block[]{Blocks.RED_WOOL, Blocks.WHITE_WOOL};
            };
            for (int x = 0; x < w; x++) {
                b.set(x, 4, 0, stripe[x & 1]);
            }
        } else {
            // козырёк над дверью и цветы под окнами
            b.set(c, 4, 0, Blueprint.slab(s.trimSlab(), false));
            b.set(c - 1, 2, 0, Blueprint.facing(Blocks.WALL_TORCH, N));
            if (Math.floorMod(seed >> 9, 3) != 0) {
                for (int x = 1; x < w - 1; x++) {
                    if (window(x, 0, w - 1) && Math.abs(x - c) > 1 && !b.has(x, 1, 0)) {
                        b.set(x, 1, 0, Blueprint.leaves(Math.floorMod(seed >> 12, 2) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
                    }
                }
            }
        }

        // --- крыша ---
        int y0 = top + 1;
        BlockState ridge = Blueprint.slab(s.roofSlab(), false);
        boolean toStreet = w <= 11 && Math.floorMod(seed >> 15, 5) < 2;
        if (toStreet) {
            b.gableRoofZ(0, w - 1, z1, z2, y0, s.roof(), ridge, st(s.wall()), z1, z2, 0, w - 1);
            for (int i = 0; i < w / 2; i++) {
                b.set(i, y0 + i + 1, z1, Blueprint.slab(s.trimSlab(), false));
                b.set(w - 1 - i, y0 + i + 1, z1, Blueprint.slab(s.trimSlab(), false));
            }

            if (w % 2 == 1) {
                b.set(c, y0 + w / 2 + 1, z1, s.trim());
            }

            b.fill(w % 2 == 0 ? c - 1 : c, y0 + 1, z1, c, y0 + 2, z1, PANE);
            b.fill(w % 2 == 0 ? c - 1 : c, y0 + 1, z2, c, y0 + 1, z2, PANE);
        } else {
            b.gableRoofX(0, w - 1, 0, z2 + 1, y0, s.roof(), ridge, st(s.wall()), 0, w - 1, z1, z2);
            if (w >= 9) {
                // мансардное окно
                for (int x : w % 2 == 0 ? new int[]{c - 1, c} : new int[]{c}) {
                    b.set(x, y0 + 1, 1, PANE);
                    b.set(x, y0 + 2, 1, Blueprint.stairs(s.roof(), S));
                    b.set(x, y0 + 2, 2, st(s.wall()));
                    b.set(x, y0 + 1, 2, (BlockState)null);
                }

                for (int x : new int[]{w % 2 == 0 ? c - 2 : c - 1, c + 1}) {
                    b.set(x, y0 + 1, 1, s.trim());
                    b.set(x, y0 + 2, 1, Blueprint.slab(s.roofSlab(), false));
                }
            }

            // карниз под свесом крыши
            for (int x = 0; x < w; x++) {
                if (!b.has(x, top, 0)) {
                    b.set(x, top, 0, Blueprint.stairsTop(s.trimStairs(), S));
                }
            }
        }

        // труба
        int cz = z2 - 2;
        int ch = toStreet ? y0 + 4 : y0 + 5;
        b.fill(1, y0, cz, 1, ch, cz, Blocks.BRICKS);
        b.set(1, ch + 1, cz, Blocks.BRICK_WALL);

        // --- фасад: эркер, цветочные ящики под окнами ---
        boolean bay = !shop && w >= 9 && Math.floorMod(seed >> 17, 3) != 1;
        int ec = Math.max(2, (w - 4) / 2);
        if (bay) {
            erker(b, s, ec, floors, z1, toStreet);
        }

        if (Math.floorMod(seed >> 13, 3) != 0) {
            Block pot = POTS[Math.floorMod(seed >> 14, POTS.length)];
            for (int k = 1; k < floors; k++) {
                for (int x = 1; x < w - 1; x++) {
                    if (window(x, 0, w - 1) && !b.has(x, k * 4 + 1, 0) && !b.has(x, k * 4 + 2, 0)) {
                        b.set(x, k * 4 + 1, 0, Blueprint.trapdoor(s.shutter(), N, true, false));
                        b.set(x, k * 4 + 2, 0, pot);
                    }
                }
            }
        }

        // --- внутри ---
        Interior in = new Interior(b, s.wood(), Math.floorMod(seed >> 18, 2) == 0 ? "white" : s.wood(), Math.floorMod(seed >> 19, 2) == 0 ? "light" : "dark");
        boolean yard = z2 + 3 < d;
        if (shop) {
            shopFloor(out, in, type, w, z2 - 1, seed);
            b.set(c, 3, 4, lamp());
            b.set(c, 3, z2 - 2, lamp());
        }

        boolean rear = yard || !shop && z2 + 1 < d;
        if (yard) {
            garden(out, in, s, w, z2 + 1, d - 1, seed, shop);
        } else if (z2 + 1 < d) {
            b.fill(0, 0, z2 + 1, w - 1, 0, d - 1, Blocks.SMOOTH_STONE);
            if (rear) {
                backDoor(b, s, c, z2);
            }
        }

        CityHomes.furnish(b, in, s, 1, w - 2, z1 + 1, z2 - 1, floors, c, seed, live, !shop, rear);
        b.set(c, top + 1, z2 / 2 + 1, Blueprint.lantern(false));
        if (!shop) {
            in.generator(w - 2, 1, Math.min(d - 1, z2 + 1), N);
        }

        if (live) {
            sockets(b, z2);
        }

        return out;
    }

    /** Розетки, как в домах Кредитограда: на кухне и у кроватей; во дворе они ни к чему. */
    private static void sockets(Blueprint b, int z2) {
        com.mavmavcat.domkredit.house.HouseSockets.add(b, b);
        List<int[]> out = new ArrayList<>();
        b.forEach((x, y, z, s) -> {
            if (z > z2 && s.is(com.mavmavcat.domkredit.ModBlocks.SOCKET)) {
                out.add(new int[]{x, y, z});
            }
        });
        out.forEach(q -> b.air(q[0], q[1], q[2]));
    }

    private static final Block[] POTS = new Block[]{
        Blocks.POTTED_RED_TULIP, Blocks.POTTED_PINK_TULIP, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_POPPY, Blocks.POTTED_AZURE_BLUET, Blocks.POTTED_ALLIUM
    };

    /** Эркер: застеклённый выступ на верхних этажах; изнутри это светлая ниша (на втором, где ванная, стекло матовое). */
    private static void erker(Blueprint b, Style s, int ec, int floors, int z1, boolean toStreet) {
        int top = floors * 4;
        for (int y = 4; y <= top; y++) {
            for (int x = ec - 1; x <= ec + 1; x++) {
                b.set(x, y, 0, y % 4 >= 2 ? (y < 8 ? st(Blocks.WHITE_STAINED_GLASS_PANE) : PANE) : st(s.trim()));
            }

            for (int x : new int[]{ec - 2, ec + 2}) {
                if (y % 4 >= 2 && b.get(x, y, 0).getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock) {
                    b.air(x, y, 0);
                }
            }
        }

        for (int x = ec - 1; x <= ec + 1; x++) {
            b.set(x, 3, 0, b.has(x, 3, 0) ? b.get(x, 3, 0) : Blueprint.stairsTop(s.trimStairs(), S));
            if (toStreet) {
                b.set(x, top + 1, 0, Blueprint.slab(s.roofSlab(), false));
            }
        }

        for (int k = 1; k < floors; k++) {
            b.fill(ec - 1, k * 4 + 1, z1, ec + 1, k * 4 + 3, z1, (BlockState)null);
        }
    }

    private static void backDoor(Blueprint b, Style s, int x, int z) {
        b.fill(x, 1, z, x, 3, z, (BlockState)null);
        b.set(x, 3, z, s.trim());
        b.door(x, 1, z, s.door(), S, false);
    }

    private static void garden(Built out, Interior in, Style s, int w, int z0, int z1, int seed, boolean shop) {
        Blueprint b = out.b;
        int c = w / 2;
        b.fill(0, 0, z0, w - 1, 0, z1, GRASS);
        b.fill(0, 0, z0, w - 1, 0, z0, Blocks.SMOOTH_STONE);
        // задняя дверь
        backDoor(b, s, c, z0 - 1);
        b.fill(c, 0, z0, c, 0, z1, Blocks.POLISHED_ANDESITE);
        for (int z = z0; z <= z1; z++) {
            in.hedge(0, 1, z, "oak");
            in.hedge(w - 1, 1, z, "oak");
        }

        for (int x = 0; x < w; x++) {
            if (x != c) {
                in.hedge(x, 1, z1, "oak");
            }
        }

        if (z1 - z0 >= 4) {
            int kind = Math.floorMod(seed >> 24, 4);
            int tx = c <= 4 ? 2 : 3;
            if (kind == 0) {
                tree(b, tx, z0 + 3, 4, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
            } else if (kind == 1) {
                tree(b, tx, z0 + 3, 4, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
            } else if (kind == 2) {
                in.table(2, 1, z0 + 2);
                in.chair(1, 1, z0 + 2, W);
                in.chair(3, 1, z0 + 2, E);
            } else {
                b.set(2, 1, z0 + 2, Blueprint.waterCauldron());
                b.set(1, 1, z0 + 1, Blueprint.facing(Blocks.BARREL, Direction.UP));
            }

            for (int x = c + 1; x < w - 1; x++) {
                b.set(x, 1, z1 - 1, flower(seed + x));
            }
        } else {
            for (int x = 1; x < w - 1; x++) {
                if (x != c) {
                    b.set(x, 1, z1 - 1, flower(seed + x));
                }
            }
        }
    }

    /** Первый этаж магазина: прилавок поперёк, за ним продавец, товар по стенам. */
    private static void shopFloor(Built out, Interior in, CityPlan.Type type, int w, int zb, int seed) {
        Blueprint b = out.b;
        int c = w / 2;
        int cz = zb - 2;
        for (int x = 1; x < w - 3; x++) {
            b.set(x, 1, cz, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
        }

        b.set(1, 1, cz, Blocks.SPRUCE_PLANKS);
        b.set(w - 4, 1, cz, Blocks.SPRUCE_PLANKS);
        for (int x = 1; x < w - 2; x++) {
            boolean odd = (x & 1) == 1;
            for (int y = 1; y <= 3; y++) {
                if (x == c && y < 3) {
                    continue;
                }

                BlockState g = switch (type) {
                    case BAKERY -> y == 1 ? Blueprint.facing(odd ? Blocks.SMOKER : Blocks.FURNACE, N) : (y == 2 ? st(Blocks.BRICKS) : st(Blocks.HAY_BLOCK));
                    case FISH -> y == 3 ? null : (odd ? Blueprint.facing(Blocks.BARREL, Direction.UP) : st(Blocks.PACKED_ICE));
                    case SHOP_BOOKS -> st(Blocks.BOOKSHELF);
                    case SHOP_PHARMACY -> y == 1 ? (odd ? Blueprint.waterCauldron() : st(Blocks.SMOOTH_QUARTZ)) : (y == 2 && !odd ? st(Blocks.BREWING_STAND) : (y == 3 ? st(Blocks.CHISELED_BOOKSHELF) : null));
                    case SHOP_FLOWERS -> y == 1 ? st(Blocks.MOSS_BLOCK) : (y == 2 ? st(flower(seed + x)) : null);
                    case SHOP_TOOLS -> y == 1 ? (odd ? Blueprint.facing(Blocks.STONECUTTER, N) : st(Blocks.SMITHING_TABLE)) : (y == 2 ? Blueprint.facing(Blocks.BARREL, Direction.NORTH) : null);
                    default -> y == 3 ? null : (y == 1 ? Blueprint.facing(Blocks.BARREL, Direction.UP) : (odd ? st(Blocks.MELON) : st(Blocks.PUMPKIN)));
                };
                if (g != null) {
                    b.set(x, y, zb, g);
                }
            }
        }

        // витрина и товар в зале
        for (int z = 3; z < cz - 1; z += 2) {
            switch (type) {
                case BAKERY -> b.set(1, 1, z, Blueprint.slab(Blocks.OAK_SLAB, true));
                case FISH -> b.set(1, 1, z, Blocks.BLUE_ICE);
                case SHOP_BOOKS -> b.fill(1, 1, z, 1, 2, z, Blocks.BOOKSHELF);
                case SHOP_FLOWERS -> b.set(1, 1, z, Blocks.POTTED_FLOWERING_AZALEA);
                case SHOP_PHARMACY -> b.set(1, 1, z, Blocks.POTTED_FERN);
                default -> in.crate(1, 1, z);
            }
        }

        if (type == CityPlan.Type.BAKERY) {
            b.set(2, 2, cz, Blocks.CAKE);
            b.set(3, 2, cz, Blocks.CAKE);
        } else {
            in.onTop(2, 2, cz, "storage_jar", N);
        }

        out.staff.add(new double[]{Math.min(3, c - 1), zb - 1, 0});
        out.staff.add(new double[]{1, zb - 1, 0});
        out.guests.add(new double[]{Math.min(3, c - 1), cz - 1, 1});
        out.guests.add(new double[]{2, 3, 2});
    }

    // ===================== виллы, рабочие дома, многоэтажки =====================

    private static Built mansion(int w, int d) {
        Blueprint m = Houses.mansion(true);
        Built out = new Built(w, 30, d);
        Blueprint b = out.b;
        int dx = (w - m.width) / 2;
        int dz = Math.max(1, (d - m.depth) / 2);
        Interior in = new Interior(b, "dark_oak", "white", "dark");
        b.fill(0, 0, 0, w - 1, 0, d - 1, GRASS);
        b.fill(0, 0, 0, w - 1, 0, 0, Blocks.SMOOTH_STONE);
        for (int z = 0; z < dz; z++) {
            b.fill(w / 2 - 1, 0, z, w / 2 + 1, 0, z, Blocks.POLISHED_ANDESITE);
        }

        for (int z = 1; z < d; z++) {
            in.hedge(0, 1, z, "oak");
            in.hedge(w - 1, 1, z, "oak");
        }

        for (int x = 1; x < w - 1; x++) {
            in.hedge(x, 1, d - 1, "oak");
        }

        m.forEach((x, y, z, s) -> b.set(x + dx, y, z + dz, s));
        return out;
    }

    private static Built villa(CityPlan.Parcel p, int w, int d, int seed) {
        Built out = new Built(w, 24, d);
        Blueprint b = out.b;
        boolean live = p.kind() == CityPlan.SALE;
        Style s = Math.floorMod(seed, 2) == 0 ? TOWN[7] : TOWN[5];
        Interior in = new Interior(b, s.wood(), "white", "dark");
        int c = w / 2;
        b.fill(0, 0, 0, w - 1, 0, d - 1, GRASS);
        b.fill(0, 0, 0, w - 1, 0, 0, Blocks.SMOOTH_STONE);
        b.fill(c, 0, 0, c, 0, 5, Blocks.POLISHED_ANDESITE);
        b.fill(c - 1, 0, 3, c + 1, 0, 4, Blocks.POLISHED_ANDESITE);
        for (int x = 0; x < w; x++) {
            if (Math.abs(x - c) > 1) {
                b.set(x, 1, 0, Blocks.STONE_BRICK_WALL);
            }
        }

        for (int z = 1; z < d; z++) {
            in.hedge(0, 1, z, "oak");
            in.hedge(w - 1, 1, z, "oak");
        }

        for (int x = 1; x < w - 1; x++) {
            in.hedge(x, 1, d - 1, "oak");
        }

        int z1 = 5;
        int z2 = 16;
        int x1 = 1;
        int x2 = w - 2;
        shell(b, s, x1, x2, z1, z2, 2, 4, true, true);
        b.fill(c - 1, 1, z1, c + 1, 3, z1, s.wall());
        b.set(c, 3, z1, s.trim());
        b.door(c, 1, z1, s.door(), N, false);
        // крыльцо с колоннами и балкон
        b.fill(c - 2, 4, z1 - 2, c + 2, 4, z1 - 1, s.trim());
        for (int x : new int[]{c - 2, c + 2}) {
            b.fill(x, 1, z1 - 2, x, 3, z1 - 2, Blocks.QUARTZ_PILLAR);
        }

        for (int x = c - 2; x <= c + 2; x++) {
            b.set(x, 5, z1 - 2, fence(s.wood()));
        }

        b.set(c - 2, 5, z1 - 1, fence(s.wood()));
        b.set(c + 2, 5, z1 - 1, fence(s.wood()));
        b.fill(c, 5, z1, c, 7, z1, s.trim());
        b.door(c, 5, z1, s.door(), N, false);
        b.set(c, 3, z1 - 1, lamp());
        b.hipRoof(x1 - 1, x2 + 1, z1 - 1, z2 + 1, 9, s.roof(), Blueprint.slab(s.roofSlab(), false), null);
        b.fill(3, 9, z2 - 2, 3, 15, z2 - 2, Blocks.BRICKS);
        out.floors = 2;
        out.fh = 4;
        CityHomes.furnish(b, in, s, x1 + 1, x2 - 1, z1 + 1, z2 - 1, 2, c, seed, live, true, true);
        // задняя дверь на террасу
        b.fill(c, 1, z2, c, 3, z2, (BlockState)null);
        b.set(c, 3, z2, s.trim());
        b.door(c, 1, z2, s.door(), S, false);
        b.fill(c - 2, 0, z2 + 1, c + 2, 0, z2 + 1, Blocks.POLISHED_ANDESITE);
        in.table(c - 3, 1, z2 + 2);
        in.chair(c - 4, 1, z2 + 2, W);
        in.chair(c - 2, 1, z2 + 2, E);
        in.grill(c + 2, 1, z2 + 1, N, "red");
        if (live) {
            sockets(b, z2);
        }

        in.generator(x2, 1, z2 + 2, N);
        // сад
        tree(b, 3, d - 4, 5, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES);
        for (int x = 6; x < w - 2; x++) {
            b.set(x, 1, d - 2, flower(seed + x));
        }

        for (int x : new int[]{2, 3, 4, w - 5, w - 4, w - 3}) {
            b.set(x, 1, 2, flower(seed ^ x));
        }

        return out;
    }

    private static Built workers(int w, int d, int seed) {
        Built out = new Built(w, 16, d);
        Blueprint b = out.b;
        Style s = Math.floorMod(seed, 3) == 0 ? TOWN[3] : (Math.floorMod(seed, 3) == 1 ? TOWN[2] : TOWN[0]);
        Interior in = new Interior(b, s.wood(), "spruce", "dark");
        int c = w / 2;
        b.fill(0, 0, 0, w - 1, 0, d - 1, GRASS);
        b.fill(c, 0, 0, c, 0, d - 1, Blocks.GRAVEL.defaultBlockState().is(Blocks.GRAVEL) ? st(Blocks.COARSE_DIRT) : GRASS);
        for (int z = 0; z < d; z++) {
            b.set(0, 1, z, Blocks.SPRUCE_FENCE);
            b.set(w - 1, 1, z, Blocks.SPRUCE_FENCE);
        }

        for (int x = 1; x < w - 1; x++) {
            if (x != c) {
                b.set(x, 1, 0, Blocks.SPRUCE_FENCE);
            }

            b.set(x, 1, d - 1, Blocks.SPRUCE_FENCE);
        }

        shell(b, s, 1, w - 2, 3, 10, 1, 4, true, true);
        b.fill(c - 1, 1, 3, c + 1, 3, 3, s.wall());
        b.set(c, 3, 3, s.trim());
        b.door(c, 1, 3, s.door(), N, false);
        backDoor(b, s, c, 10);
        b.gableRoofX(0, w - 1, 2, 11, 5, s.roof(), Blueprint.slab(s.roofSlab(), false), st(s.wall()), 1, w - 2, 3, 10);
        b.fill(2, 5, 8, 2, 10, 8, Blocks.BRICKS);
        in.stove(2, 1, 9, S);
        in.sink(3, 1, 9, S);
        in.counter(4, 1, 9, S);
        in.table(2, 1, 6);
        in.chair(2, 1, 5, N);
        in.chair(3, 1, 6, E);
        b.bed(w - 3, 1, 5, BED[Math.floorMod(seed >> 4, BED.length)], N);
        in.cabinet(w - 3, 1, 9, S, false);
        in.drawer(w - 3, 1, 7, E);
        b.set(c, 3, 6, lamp());
        // грядки: борозда с водой посередине
        for (int z = 13; z <= d - 4; z++) {
            for (int x = 2; x <= w - 3; x++) {
                if (x == c) {
                    continue;
                }

                if (x == 2 && z == 15) {
                    b.set(x, 0, z, Blocks.WATER);
                } else if (x < c || seed % 2 == 0) {
                    b.set(x, 0, z, Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
                    BlockState crop = switch ((z + seed) & 3) {
                        case 0 -> Blocks.CARROTS.defaultBlockState().setValue(BlockStateProperties.AGE_7, 5);
                        case 1 -> Blocks.POTATOES.defaultBlockState().setValue(BlockStateProperties.AGE_7, 6);
                        default -> Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7);
                    };
                    b.set(x, 1, z, crop);
                }
            }
        }

        b.set(w - 3, 1, 12, Blueprint.facing(Blocks.BARREL, Direction.UP));
        b.set(1, 1, 12, Blocks.COMPOSTER);
        return out;
    }

    private static Built apartments(int w, int d, int seed) {
        int floors = 4;
        Built out = new Built(w, 24, d);
        Blueprint b = out.b;
        Style s = new Style[]{CIVIC_BRICK, CIVIC_WHITE, CIVIC_SAND, CIVIC_STONE}[Math.floorMod(seed >> 2, 4)];
        Interior in = new Interior(b, s.wood(), "white", "light");
        int c = w / 2;
        int z1 = 2;
        int z2 = 12;
        int top = floors * 4;
        b.fill(0, 0, 0, w - 1, 0, d - 1, GRASS);
        b.fill(0, 0, 0, w - 1, 0, 1, Blocks.SMOOTH_STONE);
        shell(b, s, 0, w - 1, z1, z2, floors, 4, true, true);
        b.fill(c - 1, 1, z1, c + 1, 3, z1, s.trim());
        b.door(c, 1, z1, Blocks.DARK_OAK_DOOR, N, false);
        b.fill(c - 2, 4, 1, c + 2, 4, 1, s.trim());
        // балконы
        for (int k = 1; k < floors; k++) {
            for (int x0 : new int[]{3, 9, w - 13, w - 7}) {
                if (Math.abs(x0 + 1 - c) < 3) {
                    continue;
                }

                b.fill(x0, k * 4, z1 - 1, x0 + 3, k * 4, z1 - 1, Blueprint.slab(s.trimSlab(), true));
                for (int x = x0; x <= x0 + 3; x++) {
                    b.set(x, k * 4 + 1, z1 - 1, Blocks.IRON_BARS);
                }
            }
        }

        // плоская крыша с парапетом
        b.fill(0, top, z1, w - 1, top, z2, Blocks.SMOOTH_STONE);
        b.walls(0, top + 1, z1, w - 1, top + 1, z2, s.trim());
        b.fill(c - 2, top + 1, 8, c + 2, top + 3, 10, s.wall());
        b.fill(4, top + 1, 6, 5, top + 2, 7, Blocks.IRON_BLOCK);
        // лестница: у задней стены в середине
        for (int k = 0; k < floors; k++) {
            int y0 = k * 4;
            // коридор: поперечная стена между квартирами и подъездом
            for (int x : new int[]{c - 3, c + 3}) {
                b.fill(x, y0 + 1, z1 + 1, x, y0 + 3, z2 - 1, s.wall());
                b.door(x, y0 + 1, z1 + 2, Blocks.OAK_DOOR, x < c ? W : E, false);
            }

            b.set(c, y0 + 3, z1 + 2, lamp());
            b.set(c, y0 + 3, z2 - 2, lamp());
            for (int side = 0; side < 2; side++) {
                int x0 = side == 0 ? 1 : w - 2;
                int dir = side == 0 ? 1 : -1;
                Direction wall = side == 0 ? W : E;
                b.bed(x0, y0 + 1, z1 + 2, BED[Math.floorMod(seed + k * 3 + side, BED.length)], N);
                in.drawer(x0 + dir, y0 + 1, z1 + 1, N);
                in.lamp(x0 + dir, y0 + 2, z1 + 1, "white");
                in.cabinet(x0, y0 + 1, z1 + 4, wall, false);
                in.sofa(x0, y0 + 1, z1 + 6, S, 2, wall, COLOR[Math.floorMod(seed + k + side, COLOR.length)]);
                in.fridge(x0, y0 + 1, z2 - 1, S);
                in.stove(x0 + dir, y0 + 1, z2 - 1, S);
                in.sink(x0 + 2 * dir, y0 + 1, z2 - 1, S);
                in.table(x0 + 4 * dir, y0 + 1, z2 - 4);
                in.chair(x0 + 4 * dir, y0 + 1, z2 - 5, N);
                in.chair(x0 + 4 * dir, y0 + 1, z2 - 3, S);
                b.fill(x0 + 7 * dir, y0 + 1, z2 - 3, x0 + 7 * dir, y0 + 3, z2 - 1, s.wall());
                b.fill(x0 + 7 * dir, y0 + 1, z2 - 4, x0 + 9 * dir, y0 + 3, z2 - 4, s.wall());
                b.door(x0 + 8 * dir, y0 + 1, z2 - 4, Blocks.OAK_DOOR, N, false);
                in.toilet(x0 + 8 * dir, y0 + 1, z2 - 1, S);
                in.basin(x0 + 9 * dir, y0 + 1, z2 - 1, S);
                b.set(x0 + 4 * dir, y0 + 3, z1 + 4, lamp());
                b.set(x0 + 8 * dir, y0 + 3, z2 - 2, lamp());
            }
        }

        CityHomes.flight(b, stairBlock(s.wood()), s.shutter(), st(s.floor()), c + 2, c + 1, z1 + 4, 1, floors, 4, st(fence(s.wood())));
        out.floors = floors;
        out.fh = 4;
        // двор
        for (int x = 2; x < w - 2; x += 6) {
            if (z2 + 3 < d) {
                tree(b, x, d - 2, 4, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
            }
        }

        return out;
    }

    // ===================== общественные здания =====================

    private static Built civic(CityPlan.Type type, int w, int d) {
        int floors = type == CityPlan.Type.HOTEL ? 4 : 2;
        int fh = type == CityPlan.Type.HOTEL ? 4 : 5;
        Style s = switch (type) {
            case POST -> CIVIC_SAND;
            case LABOUR -> CIVIC_WHITE;
            case GUARD, SCHOOL -> CIVIC_BRICK;
            case HOTEL -> TOWN[6];
            case CLINIC -> CIVIC_WHITE;
            default -> CIVIC_STONE;
        };
        Built out = new Built(w, floors * fh + 14, d);
        Blueprint b = out.b;
        Interior in = new Interior(b, s.wood(), "white", "dark");
        int c = w / 2;
        int z1 = 2;
        int z2 = Math.min(d - 3, 14);
        int top = floors * fh;
        b.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.POLISHED_ANDESITE);
        if (z2 + 1 <= d - 1) {
            b.fill(0, 0, z2 + 1, w - 1, 0, d - 1, GRASS);
        }

        shell(b, s, 0, w - 1, z1, z2, floors, fh, true, true);
        // портал: колонны, двойной вход, козырёк
        b.fill(c - 2, 1, z1, c + 2, 3, z1, s.trim());
        b.fill(c - 1, 1, z1, c - 1, 3, z1, PANE);
        b.door(c, 1, z1, Blocks.DARK_OAK_DOOR, N, false);
        b.set(c, 3, z1, s.trim());
        for (int x : new int[]{c - 3, c + 3}) {
            b.fill(x, 1, z1 - 1, x, 3, z1 - 1, Blocks.QUARTZ_PILLAR);
            b.fill(x, 2, z1, x, 3, z1, s.wall());
        }

        b.fill(c - 3, 4, 0, c + 3, 4, z1 - 1, Blueprint.slab(s.trimSlab(), false));
        for (int x : new int[]{1, w - 2}) {
            if (Math.abs(x - c) > 3) {
                b.set(x, 1, 0, Blueprint.leaves(Blocks.FLOWERING_AZALEA_LEAVES));
            }
        }

        // крыша
        b.hipRoof(0, w - 1, z1 - 1, z2 + 1, top + 1, s.roof(), Blueprint.slab(s.roofSlab(), false), null);

        for (int k = 0; k < floors; k++) {
            for (int x = 3; x < w - 2; x += 5) {
                b.set(x, k * fh + fh - 1, z1 + 3, lamp());
                b.set(x, k * fh + fh - 1, z2 - 3, lamp());
            }
        }

        if (floors > 1) {
            CityHomes.flight(b, stairBlock(s.wood()), s.shutter(), st(s.floor()), w - 2, w - 3, z1 + 2 + (fh + 1) / 2, -1, floors, fh, st(fence(s.wood())));
            out.floors = floors;
            out.fh = fh;
        }

        int zb = z2 - 1;
        int cz = zb - 3;
        switch (type) {
            case POST -> {
                counter(b, cz, 1, w - 5, Blocks.DARK_OAK_PLANKS);
                for (int x = 1; x <= w - 5; x++) {
                    b.fill(x, 1, zb, x, 3, zb, Blueprint.facing(Blocks.BARREL, N));
                }

                b.set(1, 1, z1 + 2, Blueprint.facing(Blocks.LECTERN, W));
                in.table(1, 1, z1 + 4);
                staff(out, new double[]{c, cz + 1, 0}, new double[]{3, cz + 1, 0}, new double[]{w - 6, cz + 1, 0});
                guests(out, new double[]{c, cz - 1, 1}, new double[]{3, cz - 1, 1}, new double[]{2, z1 + 3, 2});
                offices(b, in, w, z1, zb, fh, floors);
            }
            case LABOUR -> {
                for (int x = 2; x <= w - 6; x += 4) {
                    in.desk(x, 1, cz, N);
                    in.desk(x + 1, 1, cz, N);
                    in.computer(x, 2, cz, N);
                    in.chair(x, 1, cz + 1, S);
                    in.chair(x, 1, cz - 2, N);
                }

                for (int x = 1; x <= w - 5; x++) {
                    b.fill(x, 1, zb, x, 2, zb, Blocks.BOOKSHELF);
                }

                b.fill(1, 2, z1 + 2, 1, 3, z1 + 5, Blocks.CHISELED_BOOKSHELF);
                staff(out, new double[]{c, cz + 1, 0}, new double[]{4, cz + 1, 0});
                guests(out, new double[]{c, cz - 1, 1}, new double[]{4, cz - 1, 1}, new double[]{2, z1 + 3, 2});
                offices(b, in, w, z1, zb, fh, floors);
            }
            case GUARD -> {
                counter(b, cz, 1, c - 1, Blocks.POLISHED_ANDESITE);
                // камера: пустая, дверь нараспашку
                for (int x = c + 1; x <= w - 4; x++) {
                    b.fill(x, 1, zb - 2, x, 3, zb - 2, Blocks.IRON_BARS);
                }

                b.fill(c + 1, 1, zb - 1, c + 1, 3, zb, Blocks.IRON_BARS);
                b.fill(w - 4, 1, zb - 1, w - 4, 3, zb, Blocks.IRON_BARS);
                b.bed(c + 3, 1, zb, Blocks.GRAY_BED, W);
                b.set(c + 4, 1, zb, Blocks.HAY_BLOCK);
                b.door(c + 3, 1, zb - 2, Blocks.IRON_DOOR, N, false);
                for (int y = 1; y <= 2; y++) {
                    b.set(c + 3, y, zb - 2, b.get(c + 3, y, zb - 2).setValue(BlockStateProperties.OPEN, true));
                }

                b.set(c + 3, fh - 1, zb - 1, lamp());
                for (int x = 2; x < c; x++) {
                    in.cabinet(x, 1, zb, S, (x & 1) == 0);
                }

                staff(out, new double[]{3, cz + 1, 0}, new double[]{5, cz + 1, 0});
                guests(out, new double[]{3, cz - 1, 1}, new double[]{2, z1 + 2, 2});
                offices(b, in, w, z1, zb, fh, floors);
            }
            case HOTEL -> {
                counter(b, cz, 1, 7, Blocks.DARK_OAK_PLANKS);
                in.sofa(2, 1, z1 + 1, E, 3, N, "red");
                in.sofa(w - 7, 1, z1 + 1, E, 3, N, "red");
                b.fill(c - 1, 1, z1 + 1, c + 1, 1, cz - 1, Blocks.RED_CARPET);
                staff(out, new double[]{4, cz + 1, 0}, new double[]{6, cz + 1, 0});
                guests(out, new double[]{4, cz - 1, 1}, new double[]{9, z1 + 4, 0});
                for (int k = 1; k < floors; k++) {
                    int y = k * fh + 1;
                    for (int x = 1; x < w - 4; x += 5) {
                        if (x > 1) {
                            b.fill(x - 1, y, z1 + 1, x - 1, y + 2, z1 + 5, s.wall());
                        }

                        b.fill(x, y, z1 + 5, Math.min(w - 5, x + 3), y + 2, z1 + 5, s.wall());
                        b.door(x + 1, y, z1 + 5, Blocks.SPRUCE_DOOR, S, false);
                        b.bed(x, y, z1 + 2, BED[Math.floorMod(x + k, BED.length)], N);
                        in.drawer(x + 1, y, z1 + 1, N);
                        in.lamp(x + 1, y + 1, z1 + 1, "white");
                        in.cabinet(x + 3, y, z1 + 1, N, false);
                        b.set(x + 1, y + 2, z1 + 3, lamp());
                        out.plates.add(new Plate(x + 2, y + 1, z1 + 6, S, new String[]{"", "№ " + Hotel.number((k - 1) * Hotel.ROW + (x - 1) / 5), "", ""}));
                    }

                    // стена между последним номером и лестницей
                    b.fill(w - 4, y, z1 + 1, w - 4, y + 2, z1 + 5, s.wall());

                    b.fill(1, y, zb - 2, w - 4, y, zb - 2, Blocks.RED_CARPET);
                    b.set(1, y, zb, Blocks.POTTED_BAMBOO);
                }
            }
            case SCHOOL -> {
                for (int k = 0; k < floors; k++) {
                    int y = k * fh + 1;
                    b.fill(c - 3, y, z1 + 1, c - 3, y + fh - 2, zb, s.wall());
                    b.door(c - 3, y, z1 + 3, Blocks.OAK_DOOR, W, false);
                    b.fill(c + 3, y, z1 + 1, c + 3, y + fh - 2, zb, s.wall());
                    b.door(c + 3, y, z1 + 3, Blocks.OAK_DOOR, E, false);
                    for (int side = 0; side < 2; side++) {
                        int x0 = side == 0 ? 3 : c + 5;
                        b.fill(x0, y + 1, zb, x0 + 4, y + 2, zb, Blocks.GREEN_TERRACOTTA);
                        in.desk(x0 + 2, y, zb - 2, S);
                        for (int x = x0; x <= x0 + 4; x += 2) {
                            for (int z = z1 + 2; z <= zb - 5; z += 2) {
                                in.table(x, y, z + 1);
                                in.chair(x, y, z, N);
                            }
                        }
                    }
                }

                staff(out, new double[]{5, zb - 1, 0}, new double[]{c + 6, zb - 1, 0});
                guests(out, new double[]{4, z1 + 1, 1}, new double[]{c + 7, z1 + 1, 1}, new double[]{c, zb - 2, 0});
            }
            case CLINIC -> {
                counter(b, cz, c - 4, c + 3, Blocks.SMOOTH_QUARTZ);
                staff(out, new double[]{c, cz + 1, 0}, new double[]{4, zb - 4, 3}, new double[]{w - 9, zb - 4, 2});
                guests(out, new double[]{c, cz - 1, 1}, new double[]{c - 3, z1 + 2, 1}, new double[]{c + 3, z1 + 2, 1});
                for (int k = 0; k < floors; k++) {
                    int y = k * fh + 1;
                    for (int x = 2; x < w - 8; x += 3) {
                        if (k > 0 || Math.abs(x - c) > 6) {
                            b.bed(x, y, z1 + 2, Blocks.WHITE_BED, N);
                            in.drawer(x + 1, y, z1 + 1, N);
                            b.set(x, y, zb, Blueprint.waterCauldron());
                            in.cabinet(x + 1, y, zb, S, false);
                        }
                    }
                }
            }
            default -> {
                // музей: постаменты с экспонатами
                Block[] ex = new Block[]{Blocks.GOLD_BLOCK, Blocks.ANCIENT_DEBRIS, Blocks.AMETHYST_BLOCK, Blocks.CARVED_PUMPKIN, Blocks.LAPIS_BLOCK, Blocks.BONE_BLOCK,
                    Blocks.DECORATED_POT, Blocks.CHISELED_TUFF};
                for (int k = 0; k < floors; k++) {
                    int y = k * fh + 1;
                    int i = k * 3;
                    for (int x = 3; x <= w - 6; x += 4) {
                        for (int z = z1 + 3; z <= zb - 2; z += 4) {
                            if (Math.abs(x - c) > 1 || k > 0) {
                                b.set(x, y, z, Blocks.CHISELED_QUARTZ_BLOCK);
                                b.set(x, y + 1, z, ex[i++ % ex.length]);
                                b.set(x, y + 2, z, Blocks.GLASS);
                            }
                        }
                    }
                }

                staff(out, new double[]{c, z1 + 4, 0}, new double[]{w - 5, zb - 1, 2});
                guests(out, new double[]{5, z1 + 4, 1}, new double[]{5, zb - 1, 1}, new double[]{w - 8, z1 + 4, 1});
            }
        }

        if (z2 + 3 < d) {
            for (int x = 3; x < w - 2; x += 7) {
                tree(b, x, d - 2, 4, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
            }
        }

        return out;
    }

    /** Прилавок поперёк зала (проход — справа от него). */
    static void counter(Blueprint b, int z, int x0, int x1, Block block) {
        for (int x = x0; x <= x1; x++) {
            b.set(x, 1, z, block);
        }
    }

    static void staff(Built out, double[]... at) {
        out.staff.addAll(List.of(at));
    }

    static void guests(Built out, double[]... at) {
        out.guests.addAll(List.of(at));
    }

    /** Кабинеты на верхних этажах: столы, стулья, шкафы. */
    private static void offices(Blueprint b, Interior in, int w, int z1, int zb, int fh, int floors) {
        for (int k = 1; k < floors; k++) {
            int y = k * fh + 1;
            for (int x = 2; x <= w - 6; x += 4) {
                in.desk(x, y, z1 + 3, N);
                in.computer(x, y + 1, z1 + 3, N);
                in.chair(x, y, z1 + 4, S);
                in.desk(x, y, zb - 1, S);
                in.chair(x, y, zb - 2, N);
            }

            for (int x = 1; x <= w - 5; x += 2) {
                in.cabinet(x, y, zb, S, false);
            }
        }
    }

    // ===================== склады, мастерские, артель =====================

    private static Built hall(CityPlan.Type type, int w, int d, int seed) {
        Built out = new Built(w, 22, d);
        Blueprint b = out.b;
        Interior in = new Interior(b, "spruce", "spruce", "dark");
        boolean depot = type == CityPlan.Type.DEPOT;
        int c = w / 2;
        int z1 = 2;
        int z2 = Math.min(d - 2, 13);
        Block wall = depot ? Blocks.YELLOW_TERRACOTTA : Blocks.BRICKS;
        Block trim = depot ? Blocks.STONE_BRICKS : Blocks.SMOOTH_SANDSTONE;
        b.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.SMOOTH_STONE);
        b.fill(0, 0, z1, w - 1, 0, z2, Blocks.POLISHED_ANDESITE);
        b.walls(0, 1, z1, w - 1, 7, z2, wall);
        b.walls(0, 1, z1, w - 1, 1, z2, Blocks.STONE_BRICKS);
        b.walls(0, 7, z1, w - 1, 7, z2, trim);
        for (int x = 0; x < w; x += 6) {
            b.fill(x, 1, z1, x, 7, z1, trim);
            b.fill(x, 1, z2, x, 7, z2, trim);
        }

        for (int x = 1; x < w - 1; x++) {
            if (x % 6 >= 2 && x % 6 <= 4) {
                b.fill(x, 5, z1, x, 6, z1, PANE);
                b.fill(x, 4, z2, x, 6, z2, PANE);
            }
        }

        // ворота (открыты — видно, что внутри) и калитка посередине
        for (int x0 : new int[]{c - 9, c + 6}) {
            if (x0 > 0 && x0 + 3 < w - 1) {
                b.fill(x0, 1, z1, x0 + 3, 4, z1, (BlockState)null);
                b.fill(x0 - 1, 1, z1, x0 - 1, 5, z1, Blocks.DARK_OAK_LOG);
                b.fill(x0 + 4, 1, z1, x0 + 4, 5, z1, Blocks.DARK_OAK_LOG);
                b.fill(x0 - 1, 5, z1, x0 + 4, 5, z1, Blueprint.log(Blocks.DARK_OAK_LOG, Axis.X));
            }
        }

        b.fill(c - 1, 1, z1, c + 1, 3, z1, trim);
        b.door(c, 1, z1, Blocks.SPRUCE_DOOR, N, false);
        b.gableRoofX(0, w - 1, z1 - 1, z2 + 1, 8, depot ? Blocks.DEEPSLATE_TILE_STAIRS : Blocks.STONE_BRICK_STAIRS,
            Blueprint.slab(depot ? Blocks.DEEPSLATE_TILE_SLAB : Blocks.STONE_BRICK_SLAB, false), st(wall), 0, w - 1, z1, z2);
        for (int x = 4; x < w - 2; x += 6) {
            b.fill(x, 7, z1 + 1, x, 7, z2 - 1, Blueprint.log(Blocks.STRIPPED_SPRUCE_LOG, Axis.Z));
            b.set(x, 6, (z1 + z2) / 2, lamp());
        }

        if (depot) {
            in.workbench(c + 2, 1, z2 - 1, S);
            in.workbench(c + 3, 1, z2 - 1, S);
            for (int x = 2; x < c - 3; x += 3) {
                in.cabinet(x, 1, z2 - 1, S, false);
                b.set(x + 1, 1, z2 - 1, Blocks.CAULDRON);
            }

            // тележки дворников
            for (int x : new int[]{c - 8, c + 8}) {
                b.set(x, 1, z1 + 4, Blocks.COMPOSTER);
                b.set(x + 1, 1, z1 + 4, Blueprint.facing(Blocks.BARREL, Direction.UP));
            }
        } else {
            for (int x = 2; x < w - 2; x++) {
                if (Math.abs(x - c) > 1) {
                    int h = 1 + Math.floorMod(Mth.murmurHash3Mixer(seed + x * 31), 3);
                    for (int y = 1; y <= h; y++) {
                        BlockState g = switch (Math.floorMod(Mth.murmurHash3Mixer(seed + x * 7 + y), 4)) {
                            case 0 -> st(Blocks.HAY_BLOCK);
                            case 1 -> st(Blocks.OAK_PLANKS);
                            case 2 -> st(Blocks.STRIPPED_SPRUCE_WOOD);
                            default -> Blueprint.facing(Blocks.BARREL, Direction.UP);
                        };
                        b.set(x, y, z2 - 1, g);
                        if (y < h) {
                            b.set(x, y, z2 - 2, g);
                        }
                    }
                }
            }
        }

        in.desk(c + 2, 1, z1 + 2, N);
        in.lamp(c + 2, 2, z1 + 2, "white");
        staff(out, new double[]{c + 2, z1 + 3, 0}, new double[]{c - 3, z1 + 5, 0}, new double[]{c + 5, z2 - 4, 2});
        guests(out, new double[]{c, z1 + 2, 3});
        // двор за складом
        if (z2 + 2 < d) {
            b.fill(0, 0, z2 + 1, w - 1, 0, d - 1, Blocks.COBBLESTONE);
            for (int z = z2 + 1; z < d; z++) {
                b.fill(0, 1, z, 0, 2, z, Blocks.IRON_BARS);
                b.fill(w - 1, 1, z, w - 1, 2, z, Blocks.IRON_BARS);
            }

            b.fill(0, 1, d - 1, w - 1, 2, d - 1, Blocks.IRON_BARS);
            for (int x = 3; x < w - 4; x += 5) {
                b.fill(x, 1, d - 4, x + 1, 1, d - 3, depot ? Blocks.COARSE_DIRT : Blocks.OAK_PLANKS);
            }
        }

        return out;
    }

    /** «Штайнбау»: контора, поддоны с кирпичом, кран и недостроенный дом в лесах. */
    private static Built builders(int w, int d) {
        Built out = new Built(w, 26, d);
        Blueprint b = out.b;
        Interior in = new Interior(b, "spruce", "spruce", "dark");
        int c = w / 2;
        b.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.COARSE_DIRT);
        b.fill(c - 1, 0, 0, c + 1, 0, d - 4, Blocks.COBBLESTONE);
        for (int x = 0; x < w; x++) {
            if (Math.abs(x - c) > 2) {
                b.fill(x, 1, 0, x, 2, 0, Blocks.SPRUCE_PLANKS);
            }

            b.fill(x, 1, d - 1, x, 2, d - 1, Blocks.SPRUCE_PLANKS);
        }

        for (int z = 1; z < d - 1; z++) {
            b.fill(0, 1, z, 0, 2, z, Blocks.SPRUCE_PLANKS);
            b.fill(w - 1, 1, z, w - 1, 2, z, Blocks.SPRUCE_PLANKS);
        }

        // контора: дверь на дорожку посередине
        Style s = TOWN[3];
        int oz = 4;
        b.fill(c - 4, 0, oz, c + 4, 0, oz + 6, s.floor());
        shell(b, s, c - 4, c + 4, oz, oz + 6, 1, 4, true, true);
        b.fill(c - 1, 1, oz, c + 1, 3, oz, s.wall());
        b.door(c, 1, oz, s.door(), N, false);
        b.gableRoofX(c - 5, c + 5, oz - 1, oz + 7, 5, s.roof(), Blueprint.slab(s.roofSlab(), false), st(s.wall()), c - 4, c + 4, oz, oz + 6);
        in.desk(c - 2, 1, oz + 3, N);
        in.desk(c - 3, 1, oz + 3, N);
        in.lamp(c - 3, 2, oz + 3, "white");
        in.cabinet(c + 3, 1, oz + 5, S, false);
        in.cabinet(c + 2, 1, oz + 5, S, true);
        b.set(c, 3, oz + 3, lamp());
        // поддоны
        for (int i = 0; i < 4; i++) {
            b.fill(2, 1, 3 + i * 4, 4, 1 + i % 2, 4 + i * 4, Blocks.STONE_BRICKS);
        }

        // недостроенный дом
        int hz = 14;
        b.fill(3, 0, hz, 15, 0, d - 3, Blocks.STONE_BRICKS);
        b.walls(3, 1, hz, 15, 3, d - 3, Blocks.STONE_BRICKS);
        b.walls(3, 4, hz, 9, 5, d - 3, Blocks.STONE_BRICKS);
        b.fill(8, 1, hz, 10, 3, hz, (BlockState)null);
        for (int x = 2; x <= 16; x += 2) {
            b.fill(x, 1, hz - 1, x, 6, hz - 1, Blocks.SPRUCE_FENCE);
        }

        for (int x = 2; x <= 16; x++) {
            b.set(x, 4, hz - 1, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
        }

        // рабочий свет на стройке
        for (int z : new int[]{hz + 4, d - 6}) {
            b.fill(9, 1, z, 9, 2, z, Blocks.SPRUCE_FENCE);
            b.set(9, 3, z, Blueprint.lantern(false));
        }

        // кран
        int kx = w - 6;
        int kz = d - 8;
        b.fill(kx, 1, kz, kx, 18, kz, Blocks.YELLOW_CONCRETE);
        b.fill(kx - 1, 1, kz - 1, kx + 1, 1, kz + 1, Blocks.GRAY_CONCRETE);
        b.set(kx + 1, 2, kz + 1, Blueprint.lantern(false));
        b.fill(kx - 12, 18, kz, kx + 3, 18, kz, Blocks.YELLOW_CONCRETE);
        b.fill(kx + 2, 17, kz, kx + 3, 17, kz, Blocks.GRAY_CONCRETE);
        b.fill(kx - 10, 11, kz, kx - 10, 17, kz, Blocks.IRON_CHAIN);
        b.set(kx - 10, 10, kz, Blocks.STONE_BRICKS);
        staff(out, new double[]{c - 2, oz + 4, 0}, new double[]{6, hz - 3, 1}, new double[]{12, hz - 3, 1}, new double[]{w - 6, d - 11, 1});
        guests(out, new double[]{c - 1, oz + 2, 1});
        return out;
    }

    /** Рыбная артель: деревянный сарай, коптильня, бочки, сети. */
    private static Built artel(int w, int d) {
        Built out = new Built(w, 18, d);
        Blueprint b = out.b;
        Interior in = new Interior(b, "spruce", "spruce", "dark");
        int c = w / 2;
        int z1 = 3;
        int z2 = 12;
        b.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.SPRUCE_PLANKS);
        b.fill(0, 0, z2 + 1, w - 1, 0, d - 1, Blocks.COBBLESTONE);
        b.walls(0, 1, z1, w - 1, 4, z2, Blocks.SPRUCE_PLANKS);
        for (int x = 0; x < w; x += 3) {
            b.fill(x, 1, z1, x, 4, z1, Blocks.STRIPPED_SPRUCE_LOG);
            b.fill(x, 1, z2, x, 4, z2, Blocks.STRIPPED_SPRUCE_LOG);
        }

        for (int x = 1; x < w - 1; x++) {
            if (x % 3 == 1 && Math.abs(x - c) > 2) {
                b.fill(x, 2, z1, x + 1, 3, z1, PANE);
                b.fill(x, 2, z2, x + 1, 3, z2, PANE);
            }
        }

        b.fill(c - 1, 1, z1, c + 1, 3, z1, Blocks.SPRUCE_PLANKS);
        b.door(c, 1, z1, Blocks.SPRUCE_DOOR, N, false);
        b.gableRoofX(0, w - 1, z1 - 1, z2 + 1, 5, Blocks.DARK_OAK_STAIRS, Blueprint.slab(Blocks.DARK_OAK_SLAB, false), st(Blocks.SPRUCE_PLANKS), 0, w - 1, z1, z2);
        counter(b, z2 - 4, 1, c + 2, Blocks.STRIPPED_SPRUCE_LOG);
        for (int x = 1; x < w - 1; x++) {
            b.set(x, 1, z2 - 1, (x & 1) == 0 ? Blueprint.facing(Blocks.BARREL, Direction.UP) : st(Blocks.PACKED_ICE));
        }

        // балка от фронтона до фронтона: на ней держатся фонари
        b.fill(1, 5, 7, w - 2, 5, 7, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Axis.X));
        for (int x : new int[]{4, c, w - 5}) {
            b.set(x, 4, 7, lamp());
        }

        // сушилка сетей и бочки у входа
        for (int x : new int[]{1, w - 5}) {
            b.fill(x, 1, 0, x, 2, 0, Blocks.SPRUCE_FENCE);
            b.fill(x + 3, 1, 0, x + 3, 2, 0, Blocks.SPRUCE_FENCE);
            b.fill(x + 1, 2, 0, x + 2, 2, 0, Blocks.IRON_CHAIN.defaultBlockState().setValue(BlockStateProperties.AXIS, Axis.X));
        }

        b.set(0, 1, 2, Blueprint.facing(Blocks.BARREL, Direction.UP));
        b.set(w - 1, 1, 2, Blueprint.facing(Blocks.BARREL, Direction.UP));
        in.crate(w - 2, 1, z1 + 1);
        staff(out, new double[]{c, z2 - 3, 0}, new double[]{4, z2 - 3, 0}, new double[]{w - 3, z1 + 3, 2});
        guests(out, new double[]{c, z2 - 5, 1});
        return out;
    }

    // ===================== ратуша и церковь =====================

    private static Built townHall(int w, int d) {
        Built out = new Built(w, 44, d);
        Blueprint b = out.b;
        Interior in = new Interior(b, "dark_oak", "white", "dark");
        Style s = new Style(Blocks.YELLOW_TERRACOTTA, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DARK_OAK_DOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.DARK_OAK_PLANKS, "dark_oak");
        int c = w / 2;
        int z1 = 1;
        int z2 = d - 2;
        int fh = 6;
        b.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.POLISHED_ANDESITE);
        shell(b, s, 0, w - 1, z1, z2, 2, fh, true, true);
        for (int x = 1; x < w - 1; x++) {
            for (int z = z1 + 1; z < z2; z++) {
                b.set(x, 0, z, (x + z & 1) == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_BLACKSTONE);
            }
        }

        b.hipRoof(0, w - 1, z1 - 1, z2 + 1, 13, s.roof(), Blueprint.slab(s.roofSlab(), false), null);
        // вход
        b.fill(c - 3, 1, z1, c + 3, 4, z1, Blocks.STONE_BRICKS);
        b.fill(c - 2, 1, z1, c - 2, 3, z1, PANE);
        b.fill(c + 2, 1, z1, c + 2, 3, z1, PANE);
        b.door(c, 1, z1, Blocks.DARK_OAK_DOOR, N, false);
        // башня с часами
        for (int y = 5; y <= 28; y++) {
            boolean band = y % 6 == 0;
            b.walls(c - 3, y, z1, c + 3, y, z1 + 6, band ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS);
            if (y > 12) {
                b.fill(c - 2, y, z1 + 1, c + 2, y, z1 + 5, (BlockState)null);
            }
        }

        b.fill(c - 2, 6, z1 + 1, c + 2, 6, z1 + 5, Blocks.DARK_OAK_PLANKS);
        b.fill(c - 2, 12, z1 + 1, c + 2, 12, z1 + 5, Blocks.DARK_OAK_PLANKS);
        // башня не режет зал: на этажах внутренние стены башни убраны
        for (int y = 1; y <= 11; y++) {
            if (y != 6) {
                b.fill(c - 3, y, z1 + 1, c - 3, y, z1 + 6, (BlockState)null);
                b.fill(c + 3, y, z1 + 1, c + 3, y, z1 + 6, (BlockState)null);
                b.fill(c - 3, y, z1 + 6, c + 3, y, z1 + 6, (BlockState)null);
            } else {
                b.fill(c - 3, y, z1 + 1, c - 3, y, z1 + 6, Blocks.DARK_OAK_PLANKS);
                b.fill(c + 3, y, z1 + 1, c + 3, y, z1 + 6, Blocks.DARK_OAK_PLANKS);
                b.fill(c - 3, y, z1 + 6, c + 3, y, z1 + 6, Blocks.DARK_OAK_PLANKS);
            }
        }

        b.fill(c - 1, 8, z1, c + 1, 10, z1, PANE);
        for (int[] q : new int[][]{{0, z1}, {0, z1 + 6}}) {
            b.fill(c - 1, 21, q[1], c + 1, 23, q[1], Blocks.SMOOTH_QUARTZ);
            b.set(c, 22, q[1], Blocks.BLACK_CONCRETE);
            b.set(c, 23, q[1], Blocks.BLACK_CONCRETE);
            b.set(c + 1, 22, q[1], Blocks.BLACK_CONCRETE);
        }

        for (int x : new int[]{c - 3, c + 3}) {
            b.fill(x, 21, z1 + 2, x, 23, z1 + 4, Blocks.SMOOTH_QUARTZ);
            b.set(x, 22, z1 + 3, Blocks.BLACK_CONCRETE);
            b.fill(x, 15, z1 + 3, x, 17, z1 + 3, PANE);
        }

        b.fill(c - 2, 28, z1 + 1, c + 2, 28, z1 + 5, Blocks.STONE_BRICKS);
        b.set(c, 27, z1 + 3, Blocks.BELL.defaultBlockState().setValue(BlockStateProperties.BELL_ATTACHMENT, net.minecraft.world.level.block.state.properties.BellAttachType.CEILING));
        b.set(c, 25, z1 + 3, Blueprint.lantern(false));
        b.fill(c - 2, 24, z1 + 1, c + 2, 24, z1 + 5, Blocks.DARK_OAK_PLANKS);
        for (int i = 0; i < 4; i++) {
            b.fill(c - 3 + i, 29 + i * 2, z1 + i, c + 3 - i, 30 + i * 2, z1 + 6 - i, Blocks.OXIDIZED_COPPER);
        }

        b.fill(c, 37, z1 + 3, c, 39, z1 + 3, Blocks.LIGHTNING_ROD);
        // приёмная: стойка чиновника, очередь, скамьи, архив
        int cz = 11;
        for (int x = 4; x <= w - 6; x++) {
            b.set(x, 1, cz, Blocks.DARK_OAK_PLANKS);
        }

        for (int x = 2; x <= w - 5; x++) {
            b.fill(x, 1, z2 - 1, x, 3, z2 - 1, Blocks.BOOKSHELF);
        }

        in.computer(c - 2, 2, cz, N);
        in.lamp(c + 2, 2, cz, "red");
        b.fill(c - 1, 1, z1 + 1, c + 1, 1, cz - 1, Blocks.RED_CARPET);
        for (int x : new int[]{2, w - 7}) {
            in.sofa(x, 1, z1 + 1, E, 4, N, "red");
        }

        CityHomes.flight(b, stairBlock(s.wood()), s.shutter(), st(s.floor()), w - 2, w - 3, z1 + 5, -1, 2, fh, st(fence(s.wood())));
        out.floors = 2;
        out.fh = fh;
        // зал совета
        int y = fh + 1;
        for (int z = 9; z <= 14; z++) {
            in.table(c - 1, y, z);
            in.table(c, y, z);
            in.chair(c - 2, y, z, W);
            in.chair(c + 1, y, z, E);
        }

        for (int x = 2; x <= w - 5; x += 2) {
            b.fill(x, y, z2 - 1, x, y + 2, z2 - 1, Blocks.BOOKSHELF);
        }

        b.fill(c, y + 1, z2 - 1, c, y + 3, z2 - 1, Blocks.RED_WOOL);
        for (int x = 4; x < w - 3; x += 5) {
            for (int z = 5; z < z2 - 1; z += 5) {
                b.set(x, fh - 1, z, lamp());
                b.set(x, 2 * fh - 1, z, lamp());
            }
        }

        staff(out, new double[]{c, cz + 1, 0}, new double[]{c - 4, cz + 1, 0}, new double[]{c + 4, cz + 1, 0});
        guests(out, new double[]{c - 4, cz - 1, 1}, new double[]{c + 4, cz - 1, 1}, new double[]{4, z1 + 3, 1});
        return out;
    }

    private static Built church(int w, int d) {
        Built out = new Built(w, 50, d);
        Blueprint b = out.b;
        int c = w / 2;
        Block stone = Blocks.STONE_BRICKS;
        b.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.SMOOTH_STONE);
        // неф
        int z1 = 4;
        int z2 = d - 2;
        int x1 = 3;
        int x2 = w - 4;
        b.fill(x1, 0, z1, x2, 0, z2, Blocks.POLISHED_ANDESITE);
        b.walls(x1, 1, z1, x2, 11, z2, stone);
        for (int z = z1 + 2; z < z2 - 1; z += 4) {
            Block[] g = new Block[]{Blocks.RED_STAINED_GLASS_PANE, Blocks.BLUE_STAINED_GLASS_PANE, Blocks.YELLOW_STAINED_GLASS_PANE, Blocks.PURPLE_STAINED_GLASS_PANE};
            for (int y = 3; y <= 9; y++) {
                b.fill(x1, y, z, x1, y, z + 1, g[y % 4]);
                b.fill(x2, y, z, x2, y, z + 1, g[y % 4]);
            }

            // контрфорсы
            for (int[] q : new int[][]{{x1 - 1, 1}, {x2 + 1, -1}}) {
                b.fill(q[0], 1, z + 2, q[0], 8, z + 2, stone);
                b.set(q[0], 9, z + 2, Blueprint.stairs(Blocks.STONE_BRICK_STAIRS, q[1] > 0 ? E : W));
            }
        }

        b.gableRoofZ(x1 - 1, x2 + 1, z1, z2, 12, Blocks.DEEPSLATE_TILE_STAIRS, st(Blocks.DEEPSLATE_TILES), st(stone), z1, z2, x1, x2);
        // роза над алтарём
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx * dx + dy * dy <= 5) {
                    b.set(c + dx, 9 + dy, z2, (dx + dy & 1) == 0 ? Blocks.YELLOW_STAINED_GLASS : Blocks.RED_STAINED_GLASS);
                }
            }
        }

        // башня со шпилем
        b.fill(c - 3, 0, 1, c + 3, 0, 7, Blocks.POLISHED_ANDESITE);
        b.walls(c - 3, 1, 1, c + 3, 24, 7, stone);
        b.fill(c - 2, 1, 7, c + 2, 10, 7, (BlockState)null);
        b.fill(c - 2, 1, 4, c + 2, 11, 4, (BlockState)null);
        b.fill(c - 2, 11, 2, c + 2, 11, 6, Blocks.SPRUCE_PLANKS);
        b.fill(c - 2, 1, 2, c + 2, 10, 6, (BlockState)null);
        b.door(c, 1, 1, Blocks.DARK_OAK_DOOR, N, false);
        b.fill(c - 1, 3, 1, c + 1, 5, 1, Blocks.YELLOW_STAINED_GLASS_PANE);
        b.set(c, 3, 1, Blocks.CHISELED_STONE_BRICKS);
        for (int y = 15; y <= 19; y++) {
            b.set(c, y, 1, Blocks.IRON_BARS);
            b.set(c, y, 7, Blocks.IRON_BARS);
            b.set(c - 3, y, 4, Blocks.IRON_BARS);
            b.set(c + 3, y, 4, Blocks.IRON_BARS);
        }

        b.set(c, 20, 4, Blocks.STONE_BRICKS);
        b.set(c, 19, 4, Blocks.BELL.defaultBlockState().setValue(BlockStateProperties.BELL_ATTACHMENT, net.minecraft.world.level.block.state.properties.BellAttachType.CEILING));
        for (int i = 0; i < 16; i++) {
            int r = 3 - i / 4;
            b.fill(c - r, 25 + i, 4 - r, c + r, 25 + i, 4 + r, Blocks.DEEPSLATE_TILES);
        }

        b.fill(c, 41, 4, c, 44, 4, Blocks.GOLD_BLOCK);
        b.set(c - 1, 43, 4, Blocks.GOLD_BLOCK);
        b.set(c + 1, 43, 4, Blocks.GOLD_BLOCK);
        // скамьи и алтарь
        for (int z = 9; z < z2 - 6; z += 2) {
            for (int x = x1 + 2; x <= x2 - 2; x++) {
                if (Math.abs(x - c) > 1) {
                    b.set(x, 1, z, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, N));
                }
            }
        }

        b.fill(c - 1, 1, 2, c + 1, 1, z2 - 5, Blocks.RED_CARPET);
        b.fill(x1 + 1, 0, z2 - 4, x2 - 1, 0, z2 - 1, Blocks.SMOOTH_QUARTZ);
        b.fill(c - 1, 1, z2 - 2, c + 1, 1, z2 - 2, Blocks.CHISELED_QUARTZ_BLOCK);
        b.set(c - 1, 2, z2 - 2, Blueprint.candles(Blocks.WHITE_CANDLE, 3));
        b.set(c + 1, 2, z2 - 2, Blueprint.candles(Blocks.WHITE_CANDLE, 3));
        b.set(c + 3, 1, z2 - 4, Blueprint.facing(Blocks.LECTERN, N));
        for (int z = 6; z < z2; z += 5) {
            for (int x : new int[]{x1 + 3, x2 - 3}) {
                for (int y = 9; y < 40 && !b.has(x, y, z); y++) {
                    b.set(x, y, z, Blocks.IRON_CHAIN);
                }

                b.set(x, 8, z, lamp());
            }
        }

        b.fill(c, 7, 4, c, 10, 4, Blocks.IRON_CHAIN);
        b.set(c, 6, 4, lamp());
        out.staff.add(new double[]{c, z2 - 4, 0});
        guests(out, new double[]{c, 9, 1}, new double[]{c + 1, 13, 1}, new double[]{c - 1, 15, 1});
        // церковный двор
        for (int z = 1; z < d; z += 2) {
            b.set(0, 1, z, Blueprint.leaves(Blocks.SPRUCE_LEAVES));
            b.set(w - 1, 1, z, Blueprint.leaves(Blocks.SPRUCE_LEAVES));
        }

        return out;
    }

    // ===================== зелень =====================

    private static Built park(int w, int d, int seed) {
        Built out = new Built(w, 14, d);
        Blueprint b = out.b;
        int cx = w / 2;
        int cz = d / 2;
        b.fill(0, 0, 0, w - 1, 0, d - 1, GRASS);
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < d; z++) {
                double e = Math.hypot((x - cx) / 1.35, z - cz);
                if (e < 4.6) {
                    b.set(x, 0, z, Blocks.WATER);
                    b.set(x, -1, z, Blocks.WATER);
                    b.set(x, -2, z, Blocks.CLAY);
                    if (Math.floorMod(Mth.murmurHash3Mixer(x * 31 + z * 17 + seed), 9) == 0) {
                        b.set(x, 1, z, Blocks.LILY_PAD);
                    }
                } else if (e < 5.4) {
                    b.set(x, 0, z, Blocks.SMOOTH_STONE);
                } else if (e < 7.4 || Math.abs(x - cx) <= 1 && e >= 7.4 || Math.abs(z - cz) <= 1 && e >= 7.4) {
                    b.set(x, 0, z, Blocks.DIRT_PATH);
                }
            }
        }

        for (int x = 0; x < w; x++) {
            for (int z = 0; z < d; z++) {
                boolean edge = x == 0 || z == 0 || x == w - 1 || z == d - 1;
                if (edge && Math.abs(x - cx) > 1 && Math.abs(z - cz) > 1) {
                    b.set(x, 1, z, Blueprint.leaves(Blocks.AZALEA_LEAVES));
                }
            }
        }

        int k = 0;
        for (int x : new int[]{4, 10, w - 11, w - 5}) {
            for (int z : new int[]{4, d - 5}) {
                Block log = k % 3 == 0 ? Blocks.OAK_LOG : (k % 3 == 1 ? Blocks.BIRCH_LOG : Blocks.CHERRY_LOG);
                Block leaf = k % 3 == 0 ? Blocks.OAK_LEAVES : (k % 3 == 1 ? Blocks.BIRCH_LEAVES : Blocks.CHERRY_LEAVES);
                tree(b, x, z, 4 + k % 2, log, leaf);
                k++;
            }
        }

        for (int x : new int[]{cx - 3, cx + 2}) {
            for (int z : new int[]{2, d - 3}) {
                bench(b, x, z, x < cx ? W : E, 2);
                guests(out, new double[]{x < cx ? x + 1 : x - 1, z, x < cx ? 3 : 2});
            }
        }

        for (int[] q : new int[][]{{2, cz - 2}, {w - 3, cz + 2}, {cx - 2, 6}, {cx + 2, d - 7}}) {
            lampPost(b, q[0], q[1]);
        }

        for (int i = 0; i < 26; i++) {
            int h = Mth.murmurHash3Mixer(seed + i * 977);
            int x = 2 + Math.floorMod(h, w - 4);
            int z = 2 + Math.floorMod(h >> 8, d - 4);
            if (b.get(x, 0, z).is(Blocks.GRASS_BLOCK) && !b.has(x, 1, z)) {
                b.set(x, 1, z, flower(h >> 16));
            }
        }

        for (int i = 0; i < 6; i++) {
            double t = i * Math.PI / 3.0;
            guests(out, new double[]{cx + Math.cos(t) * 6.4 * 1.35, cz + Math.sin(t) * 6.4, i % 4});
        }

        return out;
    }

    private static Built yard(int w, int d, int seed) {
        Built out = new Built(w, 12, d);
        Blueprint b = out.b;
        int cz = d / 2;
        b.fill(0, 0, 0, w - 1, 0, d - 1, GRASS);
        b.fill(0, 0, cz, w - 1, 0, cz, Blocks.DIRT_PATH);
        for (int x = 3; x < w - 2; x += 8) {
            tree(b, x, cz - 2 < 1 ? 1 : cz - 2, 4, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
        }

        // детская площадка
        int px = w / 2;
        if (d >= 7) {
            b.fill(px - 2, 0, cz + 1, px + 2, 0, d - 2, Blocks.SAND);
            b.set(px - 2, 1, d - 2, Blocks.OAK_FENCE);
            b.set(px + 2, 1, d - 2, Blocks.OAK_FENCE);
            b.set(px, 1, d - 2, Blueprint.stairs(Blocks.OAK_STAIRS, S));
        }

        bench(b, 5, cz + 1, S, 2);
        bench(b, w - 7, cz + 1, S, 2);
        lampPost(b, 1, cz + 1);
        lampPost(b, w - 2, cz + 1);
        guests(out, new double[]{5, cz, 0}, new double[]{w - 7, cz, 0}, new double[]{px, cz, 1});
        return out;
    }

    private static Built allotment(int w, int d, int seed) {
        Built out = new Built(w, 10, d);
        Blueprint b = out.b;
        b.fill(0, 0, 0, w - 1, 0, d - 1, GRASS);
        int n = w / 13;
        for (int i = 0; i < n; i++) {
            int x0 = i * 13;
            for (int row = 0; row < 2; row++) {
                int z0 = 1 + row * 16;
                for (int x = x0; x <= x0 + 11; x++) {
                    b.set(x, 1, z0, Blocks.OAK_FENCE);
                    b.set(x, 1, z0 + 13, Blocks.OAK_FENCE);
                }

                for (int z = z0; z <= z0 + 13; z++) {
                    b.set(x0, 1, z, Blocks.OAK_FENCE);
                    b.set(x0 + 11, 1, z, Blocks.OAK_FENCE);
                }

                b.air(x0 + 5, 1, z0);
                b.air(x0 + 5, 1, z0 + 13);
                for (int x = x0 + 1; x <= x0 + 10; x++) {
                    for (int z = z0 + 6; z <= z0 + 12; z++) {
                        if (x == x0 + 5) {
                            b.set(x, 0, z, Blocks.DIRT_PATH);
                        } else if (z == z0 + 9) {
                            b.set(x, 0, z, Blocks.WATER);
                        } else {
                            b.set(x, 0, z, Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
                            b.set(x, 1, z, switch ((x / 3 + z + i) & 3) {
                                case 0 -> Blocks.CARROTS.defaultBlockState().setValue(BlockStateProperties.AGE_7, 6);
                                case 1 -> Blocks.POTATOES.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7);
                                case 2 -> Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7);
                                default -> Blocks.BEETROOTS.defaultBlockState().setValue(BlockStateProperties.AGE_3, 3);
                            });
                        }
                    }
                }

                // сарай
                b.walls(x0 + 7, 1, z0 + 1, x0 + 10, 2, z0 + 4, Blocks.SPRUCE_PLANKS);
                b.fill(x0 + 7, 3, z0 + 1, x0 + 10, 3, z0 + 4, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
                b.door(x0 + 7, 1, z0 + 2, Blocks.SPRUCE_DOOR, W, false);
                tree(b, x0 + 3, z0 + 3, 4, Blocks.OAK_LOG, (i + row) % 2 == 0 ? Blocks.OAK_LEAVES : Blocks.FLOWERING_AZALEA_LEAVES);
                guests(out, new double[]{x0 + 5, z0 + 7, 1});
            }
        }

        return out;
    }

    private static Built cemetery(int w, int d, int seed) {
        Built out = new Built(w, 12, d);
        Blueprint b = out.b;
        b.fill(0, 0, 0, w - 1, 0, d - 1, GRASS);
        b.fill(0, 0, d / 2, w - 1, 0, d / 2, Blocks.COBBLESTONE);
        b.fill(w / 2, 0, 0, w / 2, 0, d - 1, Blocks.COBBLESTONE);
        for (int x = 0; x < w; x++) {
            if (Math.abs(x - w / 2) > 1) {
                b.set(x, 1, 0, Blocks.IRON_BARS);
            }
        }

        for (int x = 3; x < w - 2; x += 4) {
            for (int z : new int[]{3, d - 4}) {
                if (Math.abs(x - w / 2) > 1) {
                    b.set(x, 1, z, (x & 4) == 0 ? Blocks.STONE_BRICK_WALL : Blocks.CHISELED_STONE_BRICKS);
                    b.set(x, 1, z + 1, flower(seed + x));
                }
            }
        }

        tree(b, 1, d - 2, 5, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES);
        tree(b, w - 2, d - 2, 5, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES);
        return out;
    }

    private static Built parking(int w, int d) {
        Built out = new Built(w, 8, d);
        Blueprint b = out.b;
        b.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.GRAY_CONCRETE);
        for (int x = 1; x < w; x += 5) {
            b.fill(x, 0, 1, x, 0, 7, Blocks.WHITE_CONCRETE);
            b.fill(x, 0, d - 8, x, 0, d - 2, Blocks.WHITE_CONCRETE);
        }

        for (int x : new int[]{1, w / 2, w - 2}) {
            lampPost(b, x, d / 2);
            b.set(x, 0, d / 2, Blocks.GRASS_BLOCK);
        }

        guests(out, new double[]{w / 2 - 3, d / 2, 0});
        return out;
    }

    // ===================== соединения стёкол, заборов, стен и углы ступеней =====================

    /** Стёкла, решётки, заборы и стенки сразу ставятся соединёнными, ступени крыш — с правильными углами. */
    static void finish(Blueprint b) {
        List<int[]> at = new ArrayList<>();
        List<int[]> covered = new ArrayList<>();
        b.forEach((x, y, z, s) -> {
            if ((s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND)) && b.has(x, y + 1, z) && b.get(x, y + 1, z).isSolid()) {
                covered.add(new int[]{x, y, z});
            }

            if (s.getBlock() instanceof CrossCollisionBlock || s.getBlock() instanceof WallBlock || s.getBlock() instanceof StairBlock) {
                at.add(new int[]{x, y, z});
            }
        });
        // тропинка и грядка под твёрдым блоком в игре превращаются в землю — ставим её сразу
        covered.forEach(q -> b.set(q[0], q[1], q[2], Blocks.DIRT.defaultBlockState()));
        Map<int[], BlockState> put = new LinkedHashMap<>();
        for (int[] q : at) {
            BlockState s = b.get(q[0], q[1], q[2]);
            if (s.getBlock() instanceof StairBlock) {
                put.put(q, s.setValue(BlockStateProperties.STAIRS_SHAPE, shape(b, q, s)));
                continue;
            }

            for (Direction dir : new Direction[]{N, E, S, W}) {
                boolean on = joins(s, b.get(q[0] + dir.getStepX(), q[1], q[2] + dir.getStepZ()), dir);
                if (s.getBlock() instanceof WallBlock) {
                    var prop = switch (dir) {
                        case NORTH -> BlockStateProperties.NORTH_WALL;
                        case EAST -> BlockStateProperties.EAST_WALL;
                        case SOUTH -> BlockStateProperties.SOUTH_WALL;
                        default -> BlockStateProperties.WEST_WALL;
                    };
                    s = s.setValue(prop, on ? WallSide.LOW : WallSide.NONE);
                } else {
                    var prop = switch (dir) {
                        case NORTH -> BlockStateProperties.NORTH;
                        case EAST -> BlockStateProperties.EAST;
                        case SOUTH -> BlockStateProperties.SOUTH;
                        default -> BlockStateProperties.WEST;
                    };
                    s = s.setValue(prop, on);
                }
            }

            put.put(q, s);
        }

        put.forEach((q, s) -> b.set(q[0], q[1], q[2], s));
    }

    static boolean joins(BlockState self, BlockState other, Direction dir) {
        if (other.isAir()) {
            return false;
        }

        boolean fence = self.is(net.minecraft.tags.BlockTags.FENCES);
        if (fence) {
            if (other.is(net.minecraft.tags.BlockTags.FENCES)) {
                return true;
            }
        } else if (self.getBlock() instanceof WallBlock) {
            if (other.getBlock() instanceof WallBlock || other.getBlock() instanceof IronBarsBlock) {
                return true;
            }
        } else if (other.getBlock() instanceof IronBarsBlock || other.getBlock() instanceof WallBlock) {
            return true;
        }

        return other.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !(other.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock);
    }

    private static StairsShape shape(Blueprint b, int[] q, BlockState s) {
        Direction f = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
        BlockState front = b.get(q[0] + f.getStepX(), q[1], q[2] + f.getStepZ());
        if (same(s, front)) {
            Direction d = front.getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (d.getAxis() != f.getAxis() && free(b, q, s, d.getOpposite())) {
                return d == f.getCounterClockWise() ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT;
            }
        }

        BlockState back = b.get(q[0] - f.getStepX(), q[1], q[2] - f.getStepZ());
        if (same(s, back)) {
            Direction d = back.getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (d.getAxis() != f.getAxis() && free(b, q, s, d)) {
                return d == f.getCounterClockWise() ? StairsShape.INNER_LEFT : StairsShape.INNER_RIGHT;
            }
        }

        return StairsShape.STRAIGHT;
    }

    private static boolean same(BlockState a, BlockState b) {
        return b.getBlock() instanceof StairBlock && a.getValue(BlockStateProperties.HALF) == b.getValue(BlockStateProperties.HALF);
    }

    private static boolean free(Blueprint b, int[] q, BlockState s, Direction dir) {
        BlockState o = b.get(q[0] + dir.getStepX(), q[1], q[2] + dir.getStepZ());
        return !same(s, o) || o.getValue(BlockStateProperties.HORIZONTAL_FACING) != s.getValue(BlockStateProperties.HORIZONTAL_FACING);
    }
}

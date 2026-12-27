package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.house.Blueprint;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Улицы и площади Штайнбурга: мостовая, тротуары, фонари, таблички с названиями улиц, бульвар, фонтан, рынок,
 * набережная с причалами, мост. Всё в координатах города: a — на «восток» (EAST), w — на «юг» (SOUTH);
 * y = 0 — уровень мостовой. Считается один раз на план, потом стройка берёт отсюда столбик за столбиком.
 */
final class CityDecor {
    /** Табличка: где, куда смотрит, на столбе или на стене, текст. */
    record Board(int a, int y, int w, Direction face, boolean standing, String[] text) {
    }

    static final int ROAD = 2;
    static final int WALK = 1;
    static final int BRIDGE_HALF = 4;
    static final int[] PIERS = new int[]{-94, -22, 58, 104};
    /** Палатки без торговца-игрока: за прилавком стоят жители. */
    static final int[][] STANDS = new int[][]{{17, 161}, {-15, 171}, {9, 181}, {17, 181}};
    private static final int A0 = -128;
    private static final int W0 = -104;
    private static final Direction N = Direction.NORTH;
    private static final Direction S = Direction.SOUTH;
    private static final Direction E = Direction.EAST;
    private static final Direction W = Direction.WEST;

    final Blueprint b = new Blueprint(257, 60, 425);
    private final Map<Integer, List<Board>> boards = new HashMap<>();
    private final CityPlan plan;
    private final Set<Integer> doors = new HashSet<>();

    CityDecor(CityPlan plan) {
        this.plan = plan;
        for (CityPlan.Parcel p : plan.parcels) {
            if (CityPlan.building(p)) {
                int c = p.width() / 2;
                for (int u = c - 2; u <= c + 2; u++) {
                    for (int t = -4; t < 0; t++) {
                        double[] q = p.aw(u, t);
                        this.doors.add(key(Mth.floor(q[0]), Mth.floor(q[1])));
                    }
                }
            }
        }

        this.names();
        this.avenue();
        this.stationSquare();
        this.market();
        this.river();
        this.lamps();
        this.railFence();
        this.wall();
        this.greenery();
        this.b.minY = -8;
        CityArch.finish(this.b);
    }

    private static int key(int a, int w) {
        return (a + 512) * 2048 + w + 512;
    }

    List<Board> boards(int a, int w) {
        return this.boards.getOrDefault(key(a, w), List.of());
    }

    BlockState at(int a, int y, int w) {
        return this.b.get(a - A0, y, w - W0);
    }

    boolean has(int a, int y, int w) {
        return this.b.has(a - A0, y, w - W0);
    }

    private void set(int a, int y, int w, BlockState s) {
        this.b.set(a - A0, y, w - W0, s);
    }

    private void set(int a, int y, int w, Block s) {
        this.set(a, y, w, s.defaultBlockState());
    }

    private void board(int a, int y, int w, Direction face, boolean standing, String... text) {
        this.boards.computeIfAbsent(key(a, w), k -> new ArrayList<>()).add(new Board(a, y, w, face, standing, text));
    }

    /** Место под фонарь/скамейку/дерево: не участок, не у двери, ничего не стоит, не река и не пути. */
    private boolean free(int a, int w) {
        return Math.abs(a) <= 128
            && w >= W0
            && w <= 320
            && !(w >= 267 && w <= 301)
            && !(Math.abs(w) <= 12 && a <= 50)
            && !CityBuilder.station(a, w)
            && !highway(a, w)
            && this.plan.at(a, w) == null
            && !this.doors.contains(key(a, w))
            && !this.has(a, 1, w);
    }

    static boolean highway(int a, int w) {
        return a <= -38 && w >= 32 && w <= 44;
    }

    /** 0 — не улица, 1 — тротуар, 2 — мостовая. */
    static int street(int a, int w) {
        int best = 0;
        for (CityPlan.Street s : CityPlan.STREETS) {
            int d = Math.abs(s.across() ? w - s.c() : a - s.c());
            int q = s.across() ? a : w;
            if (d <= s.half() && q >= s.from() - s.half() && q <= s.to() + s.half()) {
                best = Math.max(best, d < s.half() ? ROAD : WALK);
            }
        }

        return best;
    }

    private static boolean crossing(int a, int w) {
        int n = 0;
        for (CityPlan.Street s : CityPlan.STREETS) {
            int d = Math.abs(s.across() ? w - s.c() : a - s.c());
            int q = s.across() ? a : w;
            if (d <= s.half() + 1 && q >= s.from() - s.half() && q <= s.to() + s.half()) {
                n++;
            }
        }

        return n > 1;
    }

    static boolean square(int a, int w) {
        return w >= 45 && w <= 74 && Math.abs(a) <= 34 || w >= CityPlan.MARKET_W0 && w <= CityPlan.MARKET_W1 && Math.abs(a) <= 27;
    }

    static boolean paved(int a, int w) {
        return square(a, w)
            || Math.abs(a) <= 15 && w >= 191 && w <= 218
            || Math.abs(a) >= 35 && Math.abs(a) <= 49 && w >= 30 && w <= 78;
    }

    /** Чем вымощена клетка вне участков. */
    static BlockState surface(int a, int w) {
        int h = Mth.murmurHash3Mixer(a * 73856093 ^ w * 19349663) & 15;
        if (w >= CityPlan.RIVER_W0 && w <= CityPlan.RIVER_W1) {
            return (h < 5 ? Blocks.CLAY : Blocks.SAND).defaultBlockState();
        }

        if (w >= 301) {
            return (w >= 303 && w <= 305 ? Blocks.DIRT_PATH : Blocks.GRASS_BLOCK).defaultBlockState();
        }

        if (a >= 13 && a <= 19 && w >= 48 && w <= 57) {
            return (a == 13 || a == 19 || w == 48 || w == 57 ? Blocks.YELLOW_CONCRETE : Blocks.GRAY_CONCRETE).defaultBlockState();
        }

        int kind = street(a, w);
        if (Math.abs(a) <= 1 && w > 81 && w < 150 && !crossing(a, w)) {
            return Blocks.GRASS_BLOCK.defaultBlockState();
        }

        if (square(a, w) && kind != ROAD) {
            int cw = w <= 74 ? 60 : 170;
            int ring = (int)Math.round(Math.hypot(a, w - cw));
            if (ring % 6 == 0) {
                return Blocks.POLISHED_ANDESITE.defaultBlockState();
            }

            return (Math.floorMod(a, 4) == 0 && Math.floorMod(w, 4) == 0 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
        }

        if (kind == ROAD) {
            if (w < 0) {
                return (h < 3 ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD).defaultBlockState();
            }

            if (Math.abs(a) <= 6 && w > 74 && w < 150 || w >= 259) {
                return (Math.floorMod(a + w, 2) == 0 ? Blocks.STONE_BRICKS : Blocks.POLISHED_ANDESITE).defaultBlockState();
            }

            return (h < 2 ? Blocks.MOSSY_COBBLESTONE : (h < 5 ? Blocks.ANDESITE : Blocks.COBBLESTONE)).defaultBlockState();
        }

        if (kind == WALK) {
            return (w < 0 ? Blocks.COBBLESTONE : Blocks.SMOOTH_STONE).defaultBlockState();
        }

        return (paved(a, w) ? Blocks.STONE_BRICKS : Blocks.GRASS_BLOCK).defaultBlockState();
    }

    // ===================== предметы =====================

    private void lamp(int a, int w) {
        this.set(a, 1, w, Blocks.STONE_BRICK_WALL);
        this.set(a, 2, w, Blocks.DARK_OAK_FENCE);
        this.set(a, 3, w, Blocks.DARK_OAK_FENCE);
        this.set(a, 4, w, com.mavmavcat.domkredit.ModBlocks.STREET_LAMP);
    }

    /** Скамейка из len ступенек; back — где спинка. */
    private void bench(int a, int w, Direction back, int len) {
        for (int i = 0; i < len; i++) {
            int aa = a + (back.getAxis() == Direction.Axis.Z ? i : 0);
            int ww = w + (back.getAxis() == Direction.Axis.Z ? 0 : i);
            if (this.free(aa, ww)) {
                this.set(aa, 1, ww, Blueprint.stairs(Blocks.SPRUCE_STAIRS, back));
            }
        }
    }

    private void tree(int a, int w, int h, Block log, Block leaf) {
        CityArch.tree(this.b, a - A0, w - W0, h, log, leaf);
        this.set(a, 0, w, Blocks.ROOTED_DIRT);
    }

    private static Block flower(int h) {
        Block[] f = new Block[]{Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.PINK_TULIP, Blocks.DANDELION, Blocks.AZURE_BLUET, Blocks.RED_TULIP};
        return f[Math.floorMod(h, f.length)];
    }

    private static String shortName(String s) {
        return s.replace(" улица", " ул.");
    }

    /** На каждом перекрёстке — столбик с названиями обеих улиц. */
    private void names() {
        for (CityPlan.Street x : CityPlan.STREETS) {
            if (!x.across()) {
                continue;
            }

            for (CityPlan.Street y : CityPlan.STREETS) {
                if (y.across() || x.c() < y.from() - y.half() || x.c() > y.to() + y.half() || y.c() < x.from() - 1 || y.c() > x.to() + 1) {
                    continue;
                }

                for (int[] q : new int[][]{{1, -1}, {-1, 1}, {-1, -1}, {1, 1}}) {
                    int a = y.c() + q[0] * y.half();
                    int w = x.c() + q[1] * x.half();
                    if (this.free(a, w) && !(square(a, w) && w > 153 && w < 185)) {
                        this.set(a, 1, w, Blocks.DARK_OAK_FENCE);
                        this.set(a, 2, w, Blocks.DARK_OAK_FENCE);
                        this.board(a, 3, w, q[1] < 0 ? S : N, true, shortName(x.name()), "✦", shortName(y.name()), "");
                        break;
                    }
                }
            }
        }
    }

    private boolean doorRow(int w) {
        for (CityPlan.Parcel p : this.plan.parcels) {
            if (p.front() < 2 && CityPlan.building(p) && Math.abs(p.aw(p.width() / 2, -1)[0]) < 9.0 && Math.abs(Mth.floor(p.aw(p.width() / 2, -1)[1]) - w) <= 1) {
                return true;
            }
        }

        return false;
    }

    /** Главная улица — бульвар: деревья и фонари посередине, скамейки у домов. */
    private void avenue() {
        int k = 0;
        for (int w = 84; w <= 148; w++) {
            if (crossing(0, w) || crossing(0, w - 2) || crossing(0, w + 2)) {
                continue;
            }

            if (w % 6 == 0) {
                // напротив дверей бульвар не загораживаем: там переходят улицу
                int at = w;
                while (this.doorRow(at)) {
                    at++;
                }

                if (k++ % 2 == 0) {
                    this.tree(0, at, 5, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
                } else {
                    this.lamp(0, at);
                }
            }
        }

        for (int w = 82; w <= 149; w++) {
            for (int a = -1; a <= 1; a++) {
                if (!crossing(a, w) && !this.has(a, 1, w)) {
                    int h = Mth.murmurHash3Mixer(a * 31 + w * 977);
                    if ((h & 3) == 0) {
                        this.set(a, 1, w, flower(h >> 8));
                    } else if ((h & 3) == 1) {
                        this.set(a, 1, w, Blocks.SHORT_GRASS);
                    }
                }
            }
        }

        for (int w = 85; w <= 148; w += 9) {
            for (int a : new int[]{-7, 7}) {
                if (!crossing(a, w) && !crossing(a, w + 1) && this.free(a, w) && this.free(a, w + 1)) {
                    this.bench(a, w, a < 0 ? W : E, 2);
                }
            }
        }

        for (int w = 222; w <= 256; w += 11) {
            for (int a : new int[]{-5, 5}) {
                if (this.free(a, w) && !crossing(a, w)) {
                    this.tree(a, w, 4, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
                }
            }
        }
    }

    private void stationSquare() {
        for (int a = -7; a <= 7; a++) {
            for (int w = 53; w <= 67; w++) {
                double r = Math.hypot(a, w - 60);
                if (r <= 1.2) {
                    for (int y = 0; y <= 3; y++) {
                        this.set(a, y, w, Blocks.CHISELED_STONE_BRICKS);
                    }

                    this.set(a, 4, w, a == 0 && w == 60 ? Blocks.WATER : Blocks.AIR);
                } else if (r <= 5.5) {
                    this.set(a, 0, w, Blocks.WATER);
                    this.set(a, -1, w, Blocks.STONE_BRICKS);
                } else if (r <= 6.5) {
                    this.set(a, 1, w, Blocks.POLISHED_ANDESITE);
                }
            }
        }

        // клумбы по углам площади
        for (int[] q : new int[][]{{-27, 50}, {-27, 66}, {22, 66}, {-15, 69}}) {
            for (int da = 0; da < 6; da++) {
                for (int dw = 0; dw < 4; dw++) {
                    int a = q[0] + da;
                    int w = q[1] + dw;
                    this.set(a, 0, w, Blocks.GRASS_BLOCK);
                    boolean edge = da == 0 || da == 5 || dw == 0 || dw == 3;
                    this.set(a, 1, w, edge ? Blueprint.leaves(Blocks.AZALEA_LEAVES) : flower(a * 7 + w * 3).defaultBlockState());
                }
            }

            this.tree(q[0] + 2, q[1] + 1, 5, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES);
        }

        this.bench(-3, 51, N, 2);
        this.bench(2, 51, N, 2);
        this.bench(-3, 69, S, 2);
        this.bench(2, 69, S, 2);
        this.bench(-10, 58, W, 2);
        this.bench(-10, 61, W, 2);
        this.bench(10, 58, E, 2);
        this.bench(10, 61, E, 2);
        for (int a : new int[]{-32, -20, -8, 8, 20, 32}) {
            this.lamp(a, 73);
            if (Math.abs(a) > 8) {
                this.lamp(a, 47);
            }
        }

        this.set(20, 1, 52, Blocks.DARK_OAK_FENCE);
        this.board(20, 2, 52, W, true, "", "ТАКСИ", "Ральф", "");
        this.set(-7, 1, 48, Blocks.DARK_OAK_FENCE);
        this.board(-7, 2, 48, N, true, "Штайнбург", "↑ рынок, ратуша", "→ биржа труда", "← гостиница");
        this.set(7, 1, 76, Blocks.DARK_OAK_FENCE);
        this.board(7, 2, 76, N, true, "↑ Рынок 75 м", "↑ Ратуша 115 м", "↑ Река 185 м", "");
    }

    private void stall(int a, int w, Block c1, Block c2, Block... goods) {
        for (int da : new int[]{-2, 2}) {
            for (int dw : new int[]{-1, 2}) {
                for (int y = 1; y <= 3; y++) {
                    this.set(a + da, y, w + dw, Blocks.SPRUCE_FENCE);
                }
            }
        }

        for (int da = -2; da <= 2; da++) {
            for (int dw = -2; dw <= 2; dw++) {
                this.set(a + da, 4, w + dw, (da & 1) == 0 ? c1 : c2);
            }
        }

        for (int da = -1; da <= 1; da++) {
            this.set(a + da, 1, w - 1, Blueprint.facing(Blocks.BARREL, Direction.UP));
            this.set(a + da, 1, w + 2, goods[Math.floorMod(da, goods.length)]);
        }

        this.set(a - 1, 2, w - 1, goods[0]);
        this.set(a + 1, 2, w - 1, goods[goods.length > 1 ? 1 : 0]);
        this.set(a, 3, w + 1, Blueprint.lantern(true));
    }

    private void market() {
        this.stall(9, 161, Blocks.LIME_WOOL, Blocks.WHITE_WOOL, Blocks.MELON, Blocks.PUMPKIN);
        this.stall(-15, 161, Blocks.ORANGE_WOOL, Blocks.WHITE_WOOL, Blocks.CAKE, Blocks.HAY_BLOCK);
        this.stall(17, 171, Blocks.RED_WOOL, Blocks.WHITE_WOOL, Blocks.PACKED_ICE, Blocks.SMOKER);
        this.stall(-15, 181, Blocks.YELLOW_WOOL, Blocks.WHITE_WOOL, Blocks.HONEYCOMB_BLOCK, Blocks.FLOWER_POT);
        this.stall(17, 161, Blocks.PINK_WOOL, Blocks.WHITE_WOOL, Blocks.POTTED_FLOWERING_AZALEA, Blocks.MOSS_BLOCK);
        this.stall(-15, 171, Blocks.BLUE_WOOL, Blocks.WHITE_WOOL, Blocks.DECORATED_POT, Blocks.TERRACOTTA);
        this.stall(9, 181, Blocks.PURPLE_WOOL, Blocks.WHITE_WOOL, Blocks.PURPLE_WOOL, Blocks.CYAN_WOOL);
        this.stall(17, 181, Blocks.BROWN_WOOL, Blocks.WHITE_WOOL, Blocks.BOOKSHELF, Blocks.CHISELED_BOOKSHELF);
        // памятник основателю посередине
        for (int a = -2; a <= 2; a++) {
            for (int w = 168; w <= 172; w++) {
                int r = Math.max(Math.abs(a), Math.abs(w - 170));
                if (r == 2) {
                    boolean corner = Math.abs(a) == 2 && Math.abs(w - 170) == 2;
                    this.set(a, 1, w, corner ? Blocks.STONE_BRICKS.defaultBlockState()
                        : Blueprint.stairs(Blocks.STONE_BRICK_STAIRS, Math.abs(a) == 2 ? (a < 0 ? E : W) : (w < 170 ? S : N)));
                    if (corner) {
                        this.set(a, 2, w, Blueprint.lantern(false));
                    }
                } else {
                    this.set(a, 1, w, Blocks.STONE_BRICKS);
                    this.set(a, 2, w, r == 1 ? Blocks.STONE_BRICK_SLAB : Blocks.CHISELED_STONE_BRICKS);
                }
            }
        }

        this.set(0, 3, 170, Blocks.CHISELED_STONE_BRICKS);
        this.set(0, 4, 170, Blocks.OXIDIZED_COPPER);
        this.set(0, 5, 170, Blocks.OXIDIZED_CUT_COPPER);
        this.set(0, 6, 170, Blocks.CARVED_PUMPKIN);
        this.set(-1, 5, 170, Blocks.LIGHTNING_ROD.defaultBlockState());
        for (int a : new int[]{-23, 23}) {
            for (int w : new int[]{158, 170, 183}) {
                this.lamp(a, w);
            }

            this.bench(a, 163, a < 0 ? W : E, 2);
            this.bench(a, 176, a < 0 ? W : E, 2);
        }

        this.lamp(-5, 162);
        this.lamp(4, 176);
        this.set(3, 1, 157, Blocks.DARK_OAK_FENCE);
        this.board(3, 2, 157, N, true, "Рыночная", "площадь", "↑ ратуша", "");
    }

    /** Река: каменная набережная, причалы, мост на тот берег, глухие стенки по краям. */
    private void river() {
        for (int a = -128; a <= 128; a++) {
            boolean pier = false;
            for (int p : PIERS) {
                pier |= Math.abs(a - p) <= 1;
            }

            for (int w : new int[]{266, 267, 301, 302}) {
                for (int y = -7; y <= -1; y++) {
                    this.set(a, y, w, Blocks.STONE_BRICKS);
                }
            }

            this.set(a, 0, 267, Blocks.POLISHED_ANDESITE);
            this.set(a, 0, 301, Blocks.POLISHED_ANDESITE);
            if (Math.abs(a) > BRIDGE_HALF) {
                if (!pier) {
                    this.set(a, 1, 267, Blocks.STONE_BRICK_WALL);
                }

                this.set(a, 1, 301, Blocks.STONE_BRICK_WALL);
            }
        }

        for (int w = 268; w <= 300; w++) {
            for (int a : new int[]{-128, 128}) {
                boolean arch = Math.abs(w - 284) <= 5;
                for (int y = -6; y <= 1; y++) {
                    this.set(a, y, w, arch && y <= -1 ? Blocks.BLACK_CONCRETE : (y == 1 ? Blocks.STONE_BRICK_WALL : Blocks.STONE_BRICKS));
                }

                if (arch) {
                    for (int y = -5; y <= -1; y++) {
                        this.set(a < 0 ? a + 1 : a - 1, y, w, y <= -2 ? Blocks.IRON_BARS.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true) : Blocks.IRON_BARS.defaultBlockState());
                    }
                }
            }
        }

        for (int p : PIERS) {
            for (int w = 268; w <= 279; w++) {
                for (int a = p - 1; a <= p + 1; a++) {
                    this.set(a, 0, w, Blueprint.slab(Blocks.SPRUCE_SLAB, true));
                    if ((w - 268) % 4 == 3 && a != p) {
                        for (int y = -5; y <= -1; y++) {
                            this.set(a, y, w, Blocks.STRIPPED_SPRUCE_LOG);
                        }

                        this.set(a, 0, w, Blocks.STRIPPED_SPRUCE_LOG);
                        this.set(a, 1, w, Blocks.SPRUCE_FENCE);
                    }
                }
            }

            this.set(p + 1, 2, 279, Blueprint.lantern(false));
            this.set(p - 1, 1, 270, Blueprint.facing(Blocks.BARREL, Direction.UP));
        }

        // горбатый каменный мост
        for (int w = 267; w <= 301; w++) {
            int top2 = Math.max(0, Math.min(6, 18 - Math.abs(w - 284)));
            int full = top2 / 2;
            boolean half = top2 % 2 == 1;
            for (int a = -BRIDGE_HALF; a <= BRIDGE_HALF; a++) {
                boolean side = Math.abs(a) == BRIDGE_HALF;
                int d = Math.min(Math.abs(w - 278), Math.abs(w - 290));
                int under = w <= 270 || w >= 298 ? -7 : (d <= 1 ? -7 : Math.max(-3, full - 1 - Math.max(0, 4 - d)));
                for (int y = under; y <= full; y++) {
                    this.set(a, y, w, side || y < full ? Blocks.STONE_BRICKS : Blocks.POLISHED_ANDESITE);
                }

                if (side) {
                    this.set(a, full + 1, w, Blocks.STONE_BRICKS);
                    this.set(a, full + 2, w, (w - 268) % 8 == 0 ? Blueprint.lantern(false) : Blocks.STONE_BRICK_SLAB.defaultBlockState());
                } else if (half) {
                    this.set(a, full + 1, w, Blocks.POLISHED_ANDESITE_SLAB);
                }
            }
        }

        // набережная: фонари и скамейки у воды, вишни
        for (int a = -120; a <= 120; a += 12) {
            if (Math.abs(a) > 8 && this.free(a, 266)) {
                this.lamp(a, 266);
            }

            for (int q = 3; q <= 4; q++) {
                if (Math.abs(a + q) > 8 && this.free(a + q, 266)) {
                    boolean pier = false;
                    for (int p : PIERS) {
                        pier |= Math.abs(a + q - p) <= 2;
                    }

                    if (!pier) {
                        this.set(a + q, 1, 266, Blueprint.stairs(Blocks.SPRUCE_STAIRS, N));
                    }
                }
            }
        }

        for (int a = -116; a <= 116; a += 14) {
            this.tree(a, 311, 6, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
            this.tree(a + 7, 316, 5, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
            if (Math.floorMod(a, 28) == 24) {
                this.lamp(a + 5, 306);
                this.bench(a + 8, 306, S, 2);
            }
        }
    }

    private void lamps() {
        for (CityPlan.Street s : CityPlan.STREETS) {
            int side = -1;
            for (int q = s.from() + 6; q <= s.to(); q += 13) {
                side = -side;
                for (int shift : new int[]{0, 1, -1, 2, -2, 3, -3}) {
                    boolean done = false;
                    for (int sd : new int[]{side, -side}) {
                        int a = s.across() ? q + shift : s.c() + sd * s.half();
                        int w = s.across() ? s.c() + sd * s.half() : q + shift;
                        if (w < 267 && street(a, w) == WALK && !crossing(a, w) && this.free(a, w) && !(square(a, w) && w > 156 && w < 185)) {
                            this.lamp(a, w);
                            done = true;
                            break;
                        }
                    }

                    if (done) {
                        break;
                    }
                }
            }
        }
    }

    private void railFence() {
        for (int a = -127; a <= 50; a++) {
            this.set(a, 1, -12, Blocks.IRON_BARS);
            if (Math.abs(a) > 36) {
                this.set(a, 1, 12, Blocks.IRON_BARS);
            }
        }

        for (int w = -12; w <= 12; w++) {
            this.set(51, 1, w, Blocks.IRON_BARS);
        }
    }

    /** Невысокая стена по краю города, с проходами в конце улиц. */
    private void wall() {
        for (int w = W0; w <= 258; w++) {
            if (Math.abs(w) <= 13) {
                continue;
            }

            for (int a : new int[]{-128, 128}) {
                if (a < 0 && w >= 30 && w <= 46) {
                    continue;
                }

                boolean gate = false;
                for (CityPlan.Street s : CityPlan.STREETS) {
                    gate |= s.across() && Math.abs(w - s.c()) <= s.half() && Math.abs(a) - 6 <= Math.abs(a < 0 ? s.from() : s.to());
                }

                if (!gate) {
                    this.set(a, 1, w, Blocks.STONE_BRICK_WALL);
                }
            }
        }

        for (int a = -128; a <= 128; a++) {
            if (Math.abs(a) > 5) {
                this.set(a, 1, W0, Blocks.STONE_BRICK_WALL);
            }
        }
    }

    /** Свободные клетки: деревья на сетке, трава и цветы. */
    private void greenery() {
        for (int ga = -126; ga <= 126; ga += 7) {
            for (int gw = W0 + 3; gw <= 258; gw += 7) {
                int h = Mth.murmurHash3Mixer(ga * 7349 ^ gw * 9151);
                int a = ga + Math.floorMod(h, 4);
                int w = gw + Math.floorMod(h >> 4, 4);
                if (Math.floorMod(h >> 8, 10) < 6 && this.open(a, w, 3)) {
                    int kind = Math.floorMod(h >> 12, 4);
                    if (w < 0 && kind == 0) {
                        this.tree(a, w, 6, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES);
                    } else {
                        this.tree(a, w, 4 + Math.floorMod(h >> 16, 2), kind == 1 ? Blocks.BIRCH_LOG : Blocks.OAK_LOG, kind == 1 ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES);
                    }
                }
            }
        }

        for (int a = -127; a <= 127; a++) {
            for (int w = W0 + 1; w <= 319; w++) {
                if (w >= 259 && w <= 302 || this.has(a, 1, w) || this.has(a, 0, w) || !this.free(a, w) || !surface(a, w).is(Blocks.GRASS_BLOCK)) {
                    continue;
                }

                int h = Mth.murmurHash3Mixer(a * 48271 ^ w * 69621) & 63;
                if (h < 9) {
                    this.set(a, 1, w, Blocks.SHORT_GRASS);
                } else if (h < 12) {
                    this.set(a, 1, w, flower(h + a + w));
                } else if (h == 12 && (Math.abs(a) > 1 || w < 82 || w > 149)) {
                    // на бульваре кустов нет: через него переходят к дверям
                    this.set(a, 1, w, Blueprint.leaves(Blocks.AZALEA_LEAVES));
                }
            }
        }
    }

    /** Вокруг клетки в радиусе r — только трава без построек. */
    private boolean open(int a, int w, int r) {
        for (int da = -r; da <= r; da++) {
            for (int dw = -r; dw <= r; dw++) {
                if (!this.free(a + da, w + dw) || this.has(a + da, 4, w + dw) || Math.abs(da) <= 1 && Math.abs(dw) <= 1 && !surface(a + da, w + dw).is(Blocks.GRASS_BLOCK)) {
                    return false;
                }
            }
        }

        return true;
    }
}

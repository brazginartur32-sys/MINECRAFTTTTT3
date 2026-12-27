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
 * Дома Штайнбурга до 1.27 — ровно такими они стоят в старых мирах. Нужны только реновации: всё, что отличается от этого
 * чертежа, поставил сам хозяин, и это ему вернут.
 */
final class CityArchOld {
    private static final Direction N = Direction.NORTH;
    private static final Direction S = Direction.SOUTH;
    private static final Direction E = Direction.EAST;
    private static final Direction W = Direction.WEST;
    private static final BlockState PANE = Blocks.GLASS_PANE.defaultBlockState();
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final String[] COLOR = new String[]{"light_gray", "gray", "brown", "green", "blue", "red", "white", "black"};
    private static final Block[] BED = new Block[]{
        Blocks.RED_BED, Blocks.BLUE_BED, Blocks.GREEN_BED, Blocks.YELLOW_BED, Blocks.WHITE_BED, Blocks.LIGHT_BLUE_BED
    };

    /** Отделка дома: стена, отделка (карнизы, наличники), цоколь, брус (фахверк) или null, крыша, дверь, ставни, пол. */

    private static final CityArch.Style[] TOWN = new CityArch.Style[]{
        new CityArch.Style(Blocks.WHITE_TERRACOTTA, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB, Blocks.STONE_BRICKS, Blocks.DARK_OAK_LOG,
            Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.DARK_OAK_DOOR, Blocks.SPRUCE_TRAPDOOR, Blocks.SPRUCE_PLANKS, "dark_oak"),
        new CityArch.Style(Blocks.YELLOW_TERRACOTTA, Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.SMOOTH_QUARTZ_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.OAK_DOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.OAK_PLANKS, "oak"),
        new CityArch.Style(Blocks.BRICKS, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DARK_OAK_DOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.SPRUCE_PLANKS, "spruce"),
        new CityArch.Style(Blocks.CALCITE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.COBBLESTONE, Blocks.SPRUCE_LOG,
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.SPRUCE_DOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.SPRUCE_PLANKS, "spruce"),
        new CityArch.Style(Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_QUARTZ_STAIRS, Blocks.SMOOTH_QUARTZ_SLAB, Blocks.POLISHED_ANDESITE, null,
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.BIRCH_DOOR, Blocks.OAK_TRAPDOOR, Blocks.BIRCH_PLANKS, "birch"),
        new CityArch.Style(Blocks.SMOOTH_SANDSTONE, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_SLAB, Blocks.SPRUCE_DOOR, Blocks.SPRUCE_TRAPDOOR, Blocks.OAK_PLANKS, "oak"),
        new CityArch.Style(Blocks.PINK_TERRACOTTA, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE_STAIRS, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB, Blocks.DARK_OAK_DOOR, Blocks.SPRUCE_TRAPDOOR, Blocks.SPRUCE_PLANKS, "dark_oak"),
        new CityArch.Style(Blocks.WHITE_CONCRETE, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_ANDESITE_STAIRS, Blocks.POLISHED_ANDESITE_SLAB, Blocks.STONE_BRICKS, null,
            Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.DARK_OAK_DOOR, Blocks.DARK_OAK_TRAPDOOR, Blocks.BIRCH_PLANKS, "birch")
    };

    private CityArchOld() {
    }

    static Blueprint of(CityPlan plan, CityPlan.Parcel p) {
        int w = p.width();
        int d = p.depth();
        int seed = Mth.murmurHash3Mixer(p.id() * -1640531527 ^ 0x5B17);
        double[] l = p.aw(-1, 5);
        double[] r = p.aw(w, 5);
        boolean openL = plan.at(Mth.floor(l[0]), Mth.floor(l[1])) == null;
        boolean openR = plan.at(Mth.floor(r[0]), Mth.floor(r[1])) == null;
        CityArch.Built x = p.type() == CityPlan.Type.VILLA ? villa(w, d, seed) : townhouse(p.type(), w, d, seed, openL, openR);
        CityArch.finish(x.b);
        return x.b;
    }

    private static BlockState st(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState lamp() {
        return Blueprint.lantern(true);
    }

    /** Колонны окон на фасаде от x0 до x1 включительно, симметрично. */
    private static boolean window(int x, int x0, int x1) {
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
    private static void shell(Blueprint b, CityArch.Style s, int x0, int x1, int z0, int z1, int floors, int fh, boolean left, boolean right) {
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
    private static void shutters(Blueprint b, CityArch.Style s, int x0, int x1, int z, int from, int floors, int fh) {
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

    /** Маршевая лестница вдоль стены: этаж за этажом на одном месте; проём в перекрытии и перила на последнем этаже. */
    private static void stairs(Blueprint b, CityArch.Style s, int x, int zs, int floors, int fh, int railX) {
        Block step = stairBlock(s.wood());
        Block fence = fence(s.wood());
        for (int k = 0; k + 1 < floors; k++) {
            int y0 = k * fh;
            for (int i = 0; i < fh; i++) {
                b.set(x, y0 + 1 + i, zs + i, Blueprint.stairs(step, S));
                b.air(x, y0 + fh, zs + i);
                if (i > 0 && k == 0) {
                    b.fill(x, 1, zs + i, x, i, zs + i, s.floor());
                }
            }
        }

        if (floors > 1) {
            int y = (floors - 1) * fh + 1;
            for (int i = 0; i < fh - 1; i++) {
                b.set(railX, y, zs + i, fence);
            }

            b.set(x, y, zs - 1, fence);
        }
    }

    private static Block stairBlock(String wood) {
        return switch (wood) {
            case "dark_oak" -> Blocks.DARK_OAK_STAIRS;
            case "spruce" -> Blocks.SPRUCE_STAIRS;
            case "birch" -> Blocks.BIRCH_STAIRS;
            default -> Blocks.OAK_STAIRS;
        };
    }

    private static Block fence(String wood) {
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

    private static Block flower(int h) {
        Block[] f = new Block[]{Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.PINK_TULIP, Blocks.DANDELION, Blocks.AZURE_BLUET};
        return f[Math.floorMod(h, f.length)];
    }

    private static CityArch.Built townhouse(CityPlan.Type type, int w, int d, int seed, boolean left, boolean right) {
        boolean shop = type != CityPlan.Type.TOWNHOUSE && type != CityPlan.Type.RIVER;
        int depth = Math.min(10, d - 2);
        int z1 = 1;
        int z2 = depth;
        int floors = type == CityPlan.Type.RIVER ? 3 : 2 + Math.floorMod(seed >> 3, 2);
        CityArch.Style s = TOWN[Math.floorMod(seed >> 6, TOWN.length)];
        CityArch.Built out = new CityArch.Built(w, floors * 4 + 14, d);
        Blueprint b = out.b;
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
        }

        // труба
        int cz = z2 - 2;
        int ch = toStreet ? y0 + 4 : y0 + 5;
        b.fill(1, y0, cz, 1, ch, cz, Blocks.BRICKS);
        b.set(1, ch + 1, cz, Blocks.BRICK_WALL);

        // --- внутри ---
        Interior in = new Interior(b, s.wood(), Math.floorMod(seed >> 18, 2) == 0 ? "white" : s.wood(), Math.floorMod(seed >> 19, 2) == 0 ? "light" : "dark");
        int zs = depth >= 10 ? 4 : 3;
        if (depth >= 8) {
            stairs(b, s, w - 2, zs, floors, 4, w - 3);
        }

        if (shop) {
            return out;
        } else {
            living(b, in, w, z2 - 1, zs, seed);
        }

        for (int k = 1; k < floors; k++) {
            bedroom(b, in, s, w, z2 - 1, k, seed);
        }

        for (int k = 0; k <= floors; k++) {
            int ly = k == floors ? top + (toStreet ? w / 2 - 1 : (z2 + 2) / 2 - 1) : k * 4 + 3;
            if (k == floors) {
                b.set(c, top + 1, z2 / 2 + 1, Blueprint.lantern(false));
            } else {
                b.set(c, ly, 4, lamp());
                b.set(c, ly, z2 - 2, lamp());
            }
        }

        // --- двор за домом ---
        if (z2 + 3 < d) {
            garden(out, in, s, w, z2 + 1, d - 1, seed, shop);
        } else if (z2 + 1 < d) {
            b.fill(0, 0, z2 + 1, w - 1, 0, d - 1, Blocks.SMOOTH_STONE);
        }

        if (!shop) {
            in.generator(w - 2, 1, Math.min(d - 1, z2 + 1), N);
        }

        return out;
    }

    private static void living(Blueprint b, Interior in, int w, int zb, int zs, int seed) {
        int c = w / 2;
        String color = COLOR[Math.floorMod(seed >> 21, COLOR.length)];
        in.fridge(1, 1, zb, S);
        in.stove(2, 1, zb, S);
        in.sink(3, 1, zb, S);
        for (int x = 4; x < c; x++) {
            in.counter(x, 1, zb, S);
        }

        in.upper(1, 3, zb, S, false);
        in.upper(3, 3, zb, S, true);
        int tz = zb - 3;
        if (tz >= 5) {
            for (int x = 1; x <= 2; x++) {
                in.table(x, 1, tz);
                in.chair(x, 1, tz - 1, N);
                in.chair(x, 1, tz + 1, S);
            }
        }

        in.sofa(1, 1, 2, S, 2, W, color);
        if (zs > 3) {
            in.drawer(w - 2, 1, 2, E);
            in.tv(w - 2, 2, 2, E);
        }

        in.doorMat(c, 1, 2, N);
    }

    private static void bedroom(Blueprint b, Interior in, CityArch.Style s, int w, int zb, int k, int seed) {
        int y = k * 4 + 1;
        String color = COLOR[Math.floorMod(seed >> 21, COLOR.length)];
        Block bed = BED[Math.floorMod(seed + k * 5, BED.length)];
        b.bed(1, y, 3, bed, N);
        if (k == 1) {
            b.bed(2, y, 3, bed, N);
        }

        in.drawer(3, y, 2, N);
        in.lamp(3, y + 1, 2, color);
        in.cabinet(1, y, 5, W, false);
        in.cabinet(1, y + 1, 5, W, false);
        if (k == 1 && zb >= 8) {
            // ванная за перегородкой
            b.fill(1, y, zb - 2, 4, y + 2, zb - 2, s.wall());
            b.fill(4, y, zb - 1, 4, y + 2, zb, s.wall());
            b.door(4, y, zb - 1, s.door(), W, false);
            b.fill(1, y - 1, zb - 1, 3, y - 1, zb, Blocks.SMOOTH_QUARTZ);
            in.bath(1, y, zb, E);
            in.toilet(3, y, zb, S);
            in.basin(1, y, zb - 1, W);
            b.set(2, y + 2, zb - 1, lamp());
        } else {
            b.fill(1, y, zb, 1, y + 1, zb, Blocks.BOOKSHELF);
            in.desk(2, y, zb, S);
            in.computer(2, y + 1, zb, S);
            in.chair(2, y, zb - 1, N);
            in.armchair(1, y, zb - 2, W, color);
        }
    }

    private static void garden(CityArch.Built out, Interior in, CityArch.Style s, int w, int z0, int z1, int seed, boolean shop) {
        Blueprint b = out.b;
        int c = w / 2;
        b.fill(0, 0, z0, w - 1, 0, z1, GRASS);
        b.fill(0, 0, z0, w - 1, 0, z0, Blocks.SMOOTH_STONE);
        // задняя дверь
        b.set(c, 2, z0 - 1, (BlockState)null);
        b.set(c, 3, z0 - 1, s.trim());
        b.set(c, 1, z0 - 1, (BlockState)null);
        b.door(c, 1, z0 - 1, s.door(), S, false);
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

    private static CityArch.Built villa(int w, int d, int seed) {
        CityArch.Built out = new CityArch.Built(w, 24, d);
        Blueprint b = out.b;
        CityArch.Style s = Math.floorMod(seed, 2) == 0 ? TOWN[7] : TOWN[5];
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
        int z2 = 14;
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
        stairs(b, s, x2 - 1, z1 + 3, 2, 4, x2 - 2);

        // первый этаж: гостиная, кухня, столовая
        int zb = z2 - 1;
        in.fridge(2, 1, zb, S);
        in.stove(3, 1, zb, S);
        in.sink(4, 1, zb, S);
        in.counter(5, 1, zb, S);
        in.table(3, 1, zb - 3);
        in.table(4, 1, zb - 3);
        in.chair(3, 1, zb - 4, N);
        in.chair(4, 1, zb - 4, N);
        in.chair(3, 1, zb - 2, S);
        in.chair(4, 1, zb - 2, S);
        in.sofa(2, 1, z1 + 1, E, 3, N, "white");
        in.lamp(2, 1, z1 + 2, "white");
        in.drawer(x2 - 1, 1, z1 + 1, E);
        in.tv(x2 - 1, 2, z1 + 1, E);
        in.doorMat(c, 1, z1 + 1, N);
        // второй: спальня, ванная, кабинет
        b.bed(2, 5, z1 + 2, Blocks.WHITE_BED, N);
        b.bed(3, 5, z1 + 2, Blocks.WHITE_BED, N);
        in.drawer(4, 5, z1 + 1, N);
        in.lamp(4, 6, z1 + 1, "white");
        in.cabinet(2, 5, z1 + 4, W, false);
        in.cabinet(2, 6, z1 + 4, W, false);
        b.fill(2, 5, zb - 2, 5, 7, zb - 2, s.wall());
        b.fill(5, 5, zb - 1, 5, 7, zb, s.wall());
        b.door(5, 5, zb - 1, s.door(), W, false);
        b.fill(2, 4, zb - 1, 4, 4, zb, Blocks.SMOOTH_QUARTZ);
        in.bath(2, 5, zb, E);
        in.toilet(4, 5, zb, S);
        in.basin(2, 5, zb - 1, W);
        in.desk(c + 1, 5, zb, S);
        in.computer(c + 1, 6, zb, S);
        in.chair(c + 1, 5, zb - 1, N);
        for (int k = 0; k < 2; k++) {
            b.set(c, k * 4 + 3, z1 + 3, lamp());
            b.set(4, k * 4 + 3, z1 + 3, lamp());
            b.set(c, k * 4 + 3, zb - 1, lamp());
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
}

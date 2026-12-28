package com.mavmavcat.domkredit.road;

import com.mavmavcat.domkredit.ChunkReady;
import com.mavmavcat.domkredit.TreeTidy;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.RailService;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;

public final class RoadBuilder {
    /** На столько клеток вокруг чанка считаем полотно соседей: высоты на границе чанков должны выйти одинаковыми. */
    private static final int EDGE = 4;
    static final BlockState ASPHALT = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    static final BlockState ASPHALT_SLAB = slab(Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState());
    static final BlockState MARK = Blocks.SMOOTH_QUARTZ.defaultBlockState();
    static final BlockState MARK_SLAB = slab(Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState());
    static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();
    static final BlockState GRAVEL_SLAB = slab(Blocks.ANDESITE_SLAB.defaultBlockState());
    static final BlockState DECK = Blocks.STONE_BRICKS.defaultBlockState();
    static final BlockState RAIL_RIVER = Blocks.STONE_BRICK_WALL.defaultBlockState();
    static final BlockState SEA_BASE = Blocks.POLISHED_ANDESITE.defaultBlockState();
    static final BlockState GLASS_PANE = Blocks.GLASS_PANE.defaultBlockState();
    static final BlockState GLASS = Blocks.GLASS.defaultBlockState();
    static final int SURFACE = 0;
    static final int RAIL = 1;
    static final int SHOULDER = 2;
    static final int SLOPE = 3;
    static final double SLOPE_W = 7.0;
    static final int LAMP = 40;

    private RoadBuilder() {
    }

    private static BlockState slab(BlockState s) {
        return s.setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    }

    /** Держится только за соседа и сам по себе в воздухе не бывает. */
    private static boolean clings(BlockState s) {
        return s.is(Blocks.VINE) || s.is(Blocks.SNOW) || s.is(Blocks.COCOA) || s.is(Blocks.PALE_HANGING_MOSS);
    }

    public static boolean vegetation(BlockState s) {
        return s.is(BlockTags.LOGS)
            || s.is(BlockTags.LEAVES)
            || s.is(BlockTags.REPLACEABLE)
            || s.is(BlockTags.FLOWERS)
            || s.is(BlockTags.SAPLINGS)
            || s.is(BlockTags.CAVE_VINES)
            || s.is(Blocks.VINE)
            || s.is(Blocks.SNOW)
            || s.is(Blocks.BAMBOO)
            || s.is(Blocks.SUGAR_CANE)
            || s.is(Blocks.CACTUS)
            || s.is(Blocks.SWEET_BERRY_BUSH)
            || s.is(Blocks.COCOA)
            || s.is(Blocks.BEE_NEST)
            || s.is(Blocks.BROWN_MUSHROOM_BLOCK)
            || s.is(Blocks.RED_MUSHROOM_BLOCK)
            || s.is(Blocks.MUSHROOM_STEM)
            || s.is(Blocks.PUMPKIN)
            || s.is(Blocks.MELON)
            || s.is(Blocks.AZALEA)
            || s.is(Blocks.FLOWERING_AZALEA)
            || s.is(Blocks.GLOW_LICHEN)
            || s.is(Blocks.MOSS_CARPET)
            || s.is(Blocks.HANGING_ROOTS)
            || s.is(Blocks.BIG_DRIPLEAF)
            || s.is(Blocks.BIG_DRIPLEAF_STEM)
            || s.is(Blocks.SMALL_DRIPLEAF)
            || s.is(Blocks.MANGROVE_ROOTS)
            || s.is(Blocks.MANGROVE_PROPAGULE)
            || s.is(Blocks.PINK_PETALS)
            || s.is(Blocks.KELP)
            || s.is(Blocks.KELP_PLANT)
            || s.is(Blocks.SEAGRASS)
            || s.is(Blocks.TALL_SEAGRASS)
            || s.is(Blocks.LILY_PAD)
            || s.is(Blocks.BROWN_MUSHROOM)
            || s.is(Blocks.RED_MUSHROOM)
            || s.is(Blocks.DEAD_BUSH)
            || s.is(Blocks.PALE_MOSS_CARPET)
            || s.is(Blocks.PALE_HANGING_MOSS)
            || s.is(Blocks.CREAKING_HEART)
            || s.is(Blocks.FIREFLY_BUSH)
            || s.is(Blocks.LEAF_LITTER)
            || s.is(Blocks.BUSH)
            || s.is(Blocks.SHORT_DRY_GRASS)
            || s.is(Blocks.TALL_DRY_GRASS)
            || s.is(Blocks.WILDFLOWERS)
            || s.is(Blocks.SPORE_BLOSSOM)
            || s.is(Blocks.BAMBOO_SAPLING)
            || s.is(Blocks.CACTUS_FLOWER)
            || s.is(Blocks.RESIN_CLUMP)
            || s.is(Blocks.SEA_PICKLE);
    }

    static boolean terrain(BlockState s) {
        return s.is(BlockTags.DIRT)
            || s.is(Blocks.DIRT_PATH)
            || s.is(BlockTags.BASE_STONE_OVERWORLD)
            || s.is(BlockTags.SAND)
            || s.is(BlockTags.TERRACOTTA)
            || s.is(BlockTags.ICE)
            || s.is(BlockTags.COAL_ORES)
            || s.is(BlockTags.IRON_ORES)
            || s.is(BlockTags.COPPER_ORES)
            || s.is(BlockTags.GOLD_ORES)
            || s.is(BlockTags.REDSTONE_ORES)
            || s.is(BlockTags.LAPIS_ORES)
            || s.is(BlockTags.DIAMOND_ORES)
            || s.is(BlockTags.EMERALD_ORES)
            || s.is(Blocks.GRAVEL)
            || s.is(Blocks.CLAY)
            || s.is(Blocks.SNOW_BLOCK)
            || s.is(Blocks.POWDER_SNOW)
            || s.is(Blocks.SANDSTONE)
            || s.is(Blocks.RED_SANDSTONE)
            || s.is(Blocks.CALCITE)
            || s.is(Blocks.DRIPSTONE_BLOCK)
            || s.is(Blocks.POINTED_DRIPSTONE)
            || s.is(Blocks.SMOOTH_BASALT)
            || s.is(Blocks.OBSIDIAN)
            || s.is(Blocks.MAGMA_BLOCK)
            || s.is(Blocks.PACKED_MUD)
            || s.is(Blocks.SUSPICIOUS_GRAVEL)
            || s.is(Blocks.SUSPICIOUS_SAND)
            || s.is(Blocks.MOSSY_COBBLESTONE)
            || s.is(Blocks.MUD)
            || s.is(Blocks.MUDDY_MANGROVE_ROOTS)
            || s.is(Blocks.BONE_BLOCK)
            || s.is(Blocks.AMETHYST_BLOCK)
            || s.is(Blocks.BUDDING_AMETHYST)
            || s.is(Blocks.AMETHYST_CLUSTER)
            || s.is(Blocks.LARGE_AMETHYST_BUD)
            || s.is(Blocks.MEDIUM_AMETHYST_BUD)
            || s.is(Blocks.SMALL_AMETHYST_BUD)
            || s.is(Blocks.SCULK)
            || s.is(Blocks.SCULK_VEIN)
            || s.is(Blocks.COBWEB)
            || s.is(Blocks.INFESTED_STONE)
            || s.is(Blocks.INFESTED_DEEPSLATE)
            || s.is(Blocks.INFESTED_COBBLESTONE)
            || s.is(Blocks.INFESTED_MOSSY_STONE_BRICKS)
            || s.is(Blocks.SNOW)
            || s.is(Blocks.PACKED_ICE)
            || s.is(Blocks.BLUE_ICE);
    }

    static boolean fallen(ItemStack s) {
        return s.is(Items.GRAVEL) || s.is(Items.SAND) || s.is(Items.RED_SAND) || s.is(Items.FLINT) || s.is(Items.POINTED_DRIPSTONE) || s.is(Items.SNOWBALL);
    }

    static boolean litterItem(ItemStack s) {
        return s.is(ItemTags.SAPLINGS)
            || s.is(ItemTags.FLOWERS)
            || s.is(ItemTags.SMALL_FLOWERS)
            || s.is(Items.WHEAT_SEEDS)
            || s.is(Items.BEETROOT_SEEDS)
            || s.is(Items.MELON_SEEDS)
            || s.is(Items.PUMPKIN_SEEDS)
            || s.is(Items.STICK)
            || s.is(Items.APPLE)
            || s.is(Items.SWEET_BERRIES)
            || s.is(Items.GLOW_BERRIES)
            || s.is(Items.COCOA_BEANS)
            || s.is(Items.SUGAR_CANE)
            || s.is(Items.BAMBOO)
            || s.is(Items.KELP)
            || s.is(Items.VINE)
            || s.is(Items.LILY_PAD)
            || s.is(Items.BROWN_MUSHROOM)
            || s.is(Items.RED_MUSHROOM)
            || s.is(Items.SHORT_GRASS)
            || s.is(Items.FERN)
            || s.is(Items.TALL_GRASS)
            || s.is(Items.LARGE_FERN)
            || s.is(Items.DEAD_BUSH)
            || s.is(Items.PINK_PETALS)
            || s.is(Items.GLOW_LICHEN)
            || s.is(Items.HANGING_ROOTS)
            || s.is(Items.MOSS_CARPET)
            || s.is(Items.SPORE_BLOSSOM)
            || s.is(Items.BUSH)
            || s.is(Items.FIREFLY_BUSH)
            || s.is(Items.LEAF_LITTER)
            || s.is(Items.WILDFLOWERS)
            || s.is(Items.CACTUS)
            || s.is(Items.SEAGRASS);
    }

    /** Покрытие проезжей части (полный блок, плита, разметка, освещённый купол не считается). */
    public static boolean asphalt(BlockState s) {
        return s.is(Blocks.POLISHED_DEEPSLATE) || s.is(Blocks.POLISHED_DEEPSLATE_SLAB) || s.is(Blocks.SMOOTH_QUARTZ) || s.is(Blocks.SMOOTH_QUARTZ_SLAB)
            || s.is(Blocks.PACKED_MUD) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.GRAVEL) || s.is(Blocks.ANDESITE_SLAB);
    }

    static boolean ours(BlockState s) {
        return s.is(Blocks.POLISHED_DEEPSLATE)
            || s.is(Blocks.POLISHED_DEEPSLATE_SLAB)
            || s.is(Blocks.SMOOTH_QUARTZ)
            || s.is(Blocks.SMOOTH_QUARTZ_SLAB)
            || s.is(Blocks.ANDESITE_SLAB)
            || s.is(Blocks.STONE_BRICKS)
            || s.is(Blocks.STONE_BRICK_WALL)
            || s.is(Blocks.GLASS_PANE)
            || s.is(Blocks.GLASS)
            || s.is(Blocks.POLISHED_ANDESITE)
            || s.is(Blocks.POLISHED_ANDESITE_SLAB)
            || s.is(Blocks.IRON_BARS)
            || s.is(com.mavmavcat.domkredit.ModBlocks.STREET_LAMP)
            || s.is(Blocks.REDSTONE_LAMP)
            || s.is(Blocks.DAYLIGHT_DETECTOR);
    }

    public static boolean natural(BlockState s) {
        return s.isAir() || s.is(Blocks.WATER) || s.is(Blocks.LAVA) || vegetation(s) || terrain(s);
    }

    /** То, на чём нельзя стоять: пустота или рыхлый снег (в нём проваливаются). */
    static boolean loose(BlockState s) {
        return hollow(s) || s.is(Blocks.POWDER_SNOW);
    }

    /** Рыхлое и деревья: под насыпью у дороги ствол — не земля, иначе в обочине торчит бревно. */
    private static boolean soft(BlockState s) {
        return loose(s) || vegetation(s);
    }

    static boolean hollow(BlockState s) {
        return s.isAir() || s.is(Blocks.WATER) || s.is(Blocks.LAVA) || vegetation(s) && !s.is(BlockTags.LOGS);
    }

    static void cells(RoadNet.Edge e, int i0, int i1, RoadBuilder.Painter p, Map<Long, RoadBuilder.Cell> out, double skipR, int skipX, int skipZ) {
        cells(e, i0, i1, p, out, skipR, skipX, skipZ, 0, 0);
    }

    static void cells(
        RoadNet.Edge e, int i0, int i1, RoadBuilder.Painter p, Map<Long, RoadBuilder.Cell> out, double skipR, int skipX, int skipZ, int plainA, int plainB
    ) {
        double half = e.width() / 2.0;
        double reach = half + 2.5 + 7.0;
        int last = Math.min(e.n() - 1, i1);

        e.rays(i0, last, reach, (i, px, pz, nx, nz) -> {
            for (double o = -reach; o <= reach + 1.0E-6; o += 0.35) {
                int x = (int)Math.floor(px + nx * o);
                int z = (int)Math.floor(pz + nz * o);
                if (p.area(x, z) && (!(skipR > 0.0) || !(Math.hypot(x + 0.5 - skipX, z + 0.5 - skipZ) < skipR))) {
                    double a = Math.abs(o);
                    int role = a <= half ? 0 : (a <= half + 1.0 ? 1 : (a <= half + 2.5 ? 2 : 3));
                    long k = BlockPos.asLong(x, 0, z);
                    RoadBuilder.Cell c = out.get(k);
                    // высота — от ближайшей точки дороги: иначе на подъёме соседние клетки брали её через одну, и выходила ступень в блок
                    double near = Math.hypot(x + 0.5 - px, z + 0.5 - pz);
                    if (c == null || role < c.role || role == c.role && (near < c.near - 1.0E-6 || Math.abs(near - c.near) < 1.0E-6 && e.cls < c.cls)) {
                        if (c == null) {
                            c = new RoadBuilder.Cell();
                            out.put(k, c);
                        }

                        c.near = near;
                        c.off = a;
                        c.plain = i < plainA || i > e.n() - 1 - plainB;
                        c.dc = (x + 0.5 - px) * nx + (z + 0.5 - pz) * nz;
                        c.signed = o;
                        c.h2 = e.ys[i];
                        c.kind = e.kind[i];
                        c.cls = e.cls;
                        c.i = i;
                        c.role = role;
                    }
                }
            }
        });
    }

    /** Соседние клетки проезжей части отличаются не больше чем на полблока: там, где сходятся две дороги, ниже лежащая приподнимается. */
    private static void even(Map<Long, RoadBuilder.Cell> cells) {
        for (int pass = 0; pass < EDGE - 1 && evenOnce(cells); pass++) {
        }
    }

    private static boolean evenOnce(Map<Long, RoadBuilder.Cell> cells) {
        Map<RoadBuilder.Cell, Integer> up = new java.util.IdentityHashMap<>();

        for (Entry<Long, RoadBuilder.Cell> en : cells.entrySet()) {
            RoadBuilder.Cell c = en.getValue();
            if (c.role != 0 || c.kind == 3) {
                continue;
            }

            int high = c.h2;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                RoadBuilder.Cell n = cells.get(BlockPos.asLong(BlockPos.getX(en.getKey()) + d.getStepX(), 0, BlockPos.getZ(en.getKey()) + d.getStepZ()));
                // больше двух блоков — уже не стык, а мост над дорогой
                if (n != null && n.role == 0 && n.kind != 3 && n.h2 - c.h2 <= 4) {
                    high = Math.max(high, n.h2);
                }
            }

            if (high - c.h2 >= 2) {
                up.put(c, high - 1);
            }
        }

        up.forEach((c, h) -> c.h2 = h);
        return !up.isEmpty();
    }

    static void paint(RoadBuilder.Painter p, Map<Long, RoadBuilder.Cell> cells) {
        even(cells);
        for (Entry<Long, RoadBuilder.Cell> en : cells.entrySet()) {
            RoadBuilder.Cell c = en.getValue();
            int x = BlockPos.getX(en.getKey());
            int z = BlockPos.getZ(en.getKey());
            if (p.inside(x, z) && c.kind != 3) {
                int full = (c.h2 % 2 == 0 ? c.h2 / 2 : (c.h2 - 1) / 2) - 1;
                boolean half = c.h2 % 2 != 0;
                int clear = half ? full + 2 : full + 1;
                boolean bridge = c.kind != 0;
                if (c.role == 3) {
                    if (!bridge && !p.forbidden(x, full, z)) {
                        slope(p, x, z, c, full, half);
                    }
                } else {
                    int top = Math.max(clear + 3, Math.min(clear + 60, p.surfaceTop(x, z)));
                    if (!p.forbidden(x, full, z) && !p.built(x, full, top, z)) {
                        switch (c.role) {
                            case 0:
                                surface(p, x, z, c, full, half, clear, bridge);
                                break;
                            case 1:
                                if (bridge) {
                                    rail(p, x, z, c, full, half);
                                } else {
                                    shoulder(p, x, z, c, full, half, 0);
                                }
                                break;
                            default:
                                if (!bridge) {
                                    shoulder(p, x, z, c, full, half, 1);
                                }
                        }
                    }
                }
            }
        }
    }

    private static void surface(RoadBuilder.Painter p, int x, int z, RoadBuilder.Cell c, int full, boolean half, int clear, boolean bridge) {
        int h = Math.max(5, Math.min(60, p.surfaceTop(x, z) - clear + 1));
        p.clearAbove(x, clear, z, h, 22);
        boolean dirt = c.cls == 2;
        boolean mark = !dirt && isMark(c);
        BlockState block = dirt ? GRAVEL : (mark ? MARK : ASPHALT);
        BlockState slabState = dirt ? GRAVEL_SLAB : (mark ? MARK_SLAB : ASPHALT_SLAB);
        p.set(x, full, z, block);
        if (half) {
            p.set(x, full + 1, z, slabState);
        }

        if (bridge) {
            if (p.inside(x, z) && hollow(p.get(x, full - 1, z))) {
                p.set(x, full - 1, z, DECK);
            }

            double half2 = RoadNet.WIDTH[c.cls] / 2.0;
            if (c.i % 8 == 0 && c.off >= half2 - 1.6 && c.off <= half2 - 0.4) {
                for (int y = full - 2; y > full - 64; y--) {
                    BlockState s = p.get(x, y, z);
                    if (!hollow(s)) {
                        break;
                    }

                    p.set(x, y, z, DECK);
                }
            }
        } else {
            p.fillBelow(x, full - 1, z, 30);
        }
    }

    private static boolean isMark(RoadBuilder.Cell c) {
        double half = RoadNet.WIDTH[c.cls] / 2.0;
        double a = Math.abs(c.dc);
        if (c.plain) {
            return false;
        } else {
            return a < 0.5 && c.i / 3 % 2 == 0 ? true : c.cls == 0 && a >= half - 1.0 && a < half;
        }
    }

    private static void rail(RoadBuilder.Painter p, int x, int z, RoadBuilder.Cell c, int full, boolean half) {
        int base = half ? full + 1 : full;
        p.clearAbove(x, base + 1, z, Math.max(4, Math.min(60, p.surfaceTop(x, z) - base)), 8);
        p.set(x, base, z, c.kind == 2 ? SEA_BASE : DECK);
        if (hollow(p.get(x, base - 1, z))) {
            p.set(x, base - 1, z, DECK);
        }

        if (c.kind == 2) {
            BlockState r = c.i % 8 == 0 ? SEA_BASE : GLASS_PANE;
            p.set(x, base + 1, z, r);
            p.set(x, base + 2, z, c.i % 8 == 0 ? Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState() : GLASS_PANE);
        } else {
            p.set(x, base + 1, z, RAIL_RIVER);
        }
    }

    private static void shoulder(RoadBuilder.Painter p, int x, int z, RoadBuilder.Cell c, int full, boolean half, int tol) {
        int top = full + 1 + (half ? 1 : 0);
        int g = p.ground(x, z, Math.max(top + 8, Math.min(top + 60, p.surfaceTop(x, z))), top - 12);
        if (g > top + tol) {
            for (int y = g - 1; y >= top; y--) {
                BlockState s = p.get(x, y, z);
                if (p.replaceable(x, y, z, s)) {
                    p.air(x, y, z);
                }
            }

            BlockState under = p.get(x, top - 1, z);
            if (under.is(Blocks.DIRT)) {
                p.set(x, top - 1, z, Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }

        int s = p.soil(x, z, Math.min(g, top) - 1, top - 13);
        if (s < top - tol) {
            for (int y = s; y < top - 1; y++) {
                if (soft(p.get(x, y, z))) {
                    p.set(x, y, z, Blocks.DIRT.defaultBlockState());
                }
            }

            if (soft(p.get(x, top - 1, z))) {
                p.set(x, top - 1, z, Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }

        p.clearAbove(x, Math.max(top, g), z, 0, 22);
    }

    private static void slope(RoadBuilder.Painter p, int x, int z, RoadBuilder.Cell c, int full, boolean half) {
        int top = full + 1 + (half ? 1 : 0);
        double roadHalf = RoadNet.WIDTH[c.cls] / 2.0;
        int d = (int)Math.ceil(c.off - (roadHalf + 1.5));
        int above = top + d;
        int below = top - d - 1;
        int surf = Math.min(top + 60, p.surfaceTop(x, z));
        if (surf > above) {
            if (p.built(x, above, surf, z)) {
                return;
            }

            p.clearAbove(x, above, z, surf - above, 22);
            BlockState under = p.get(x, above - 1, z);
            if (under.is(Blocks.DIRT)) {
                p.set(x, above - 1, z, Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }

        // у самой дороги засыпаем и глубокий провал (расщелину, обрыв, устье пещеры): рядом с обочиной ямы быть не должно
        int deep = d <= 5 ? 40 : 12;
        int g = p.soil(x, z, Math.min(surf, above) - 1, below - deep - 1);
        if (d <= 5 && below - g > deep) {
            // дна нет и на сорок блоков вниз — провал закрывает каменная полка с дёрном
            if (!p.built(x, below - 6, below, z)) {
                for (int y = below - 6; y <= below; y++) {
                    if (soft(p.get(x, y, z))) {
                        p.set(x, y, z, (y == below ? Blocks.GRASS_BLOCK : y > below - 3 ? Blocks.DIRT : Blocks.STONE).defaultBlockState());
                    }
                }
            }

            return;
        }

        if (g < below && below - g <= deep) {
            for (int y = below; y >= g; y--) {
                if (p.get(x, y, z).is(Blocks.WATER)) {
                    // вода у самой дороги — берег, его не трогаем; а озерцо на дне глубокого провала засыпаем вместе с ним
                    if (below - y <= 4 || d > 5) {
                        return;
                    }

                    break;
                }
            }

            if (!p.built(x, g, below, z)) {
                for (int y = g; y < below; y++) {
                    if (soft(p.get(x, y, z))) {
                        p.set(x, y, z, below - y > 4 ? Blocks.STONE.defaultBlockState() : Blocks.DIRT.defaultBlockState());
                    }
                }

                if (soft(p.get(x, below, z))) {
                    p.set(x, below, z, Blocks.GRASS_BLOCK.defaultBlockState());
                }
            }
        }
    }

    static void railGaps(RoadNet.Edge e, int i0, int i1, RoadBuilder.Painter p, Map<Long, RoadBuilder.Cell> cells) {
        double half = e.width() / 2.0 + 0.75;

        for (int side = -1; side <= 1; side += 2) {
            int[] prev = null;

            for (int i = Math.max(0, i0); i <= Math.min(e.n() - 1, i1); i++) {
                if (e.kind[i] == 0) {
                    prev = null;
                } else {
                    float[] d = e.dir(i);
                    int x = (int)Math.floor(e.xs[i] - d[1] * half * side);
                    int z = (int)Math.floor(e.zs[i] + d[0] * half * side);
                    if (prev != null && Math.abs(prev[0] - x) == 1 && Math.abs(prev[1] - z) == 1) {
                        int[] a = new int[]{prev[0], z};
                        int[] b = new int[]{x, prev[1]};
                        double da = Math.abs((a[0] + 0.5 - e.xs[i]) * -d[1] + (a[1] + 0.5 - e.zs[i]) * d[0]);
                        double db = Math.abs((b[0] + 0.5 - e.xs[i]) * -d[1] + (b[1] + 0.5 - e.zs[i]) * d[0]);
                        int[] fill = da > db ? a : b;
                        long k = BlockPos.asLong(fill[0], 0, fill[1]);
                        RoadBuilder.Cell c = cells.get(k);
                        if (c == null || c.role != 0) {
                            RoadBuilder.Cell r = new RoadBuilder.Cell();
                            r.off = half;
                            r.h2 = e.ys[i];
                            r.kind = e.kind[i];
                            r.cls = e.cls;
                            r.i = i;
                            r.role = 1;
                            if (p.area(fill[0], fill[1])) {
                                cells.put(k, r);
                            }
                        }
                    }

                    prev = new int[]{x, z};
                }
            }
        }
    }

    static void railSeal(RoadBuilder.Painter p, Map<Long, RoadBuilder.Cell> cells) {
        Map<Long, RoadBuilder.Cell> add = new HashMap<>();

        for (Entry<Long, RoadBuilder.Cell> en : cells.entrySet()) {
            RoadBuilder.Cell c = en.getValue();
            if (c.role == 0 && c.kind != 0) {
                int x = BlockPos.getX(en.getKey());
                int z = BlockPos.getZ(en.getKey());

                for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    long k = BlockPos.asLong(x + o[0], 0, z + o[1]);
                    RoadBuilder.Cell nb = cells.get(k);
                    if ((nb == null || nb.role >= 2) && p.area(x + o[0], z + o[1]) && !add.containsKey(k)) {
                        RoadBuilder.Cell r = new RoadBuilder.Cell();
                        r.off = c.off + 1.0;
                        r.dc = c.dc;
                        r.h2 = c.h2;
                        r.kind = c.kind;
                        r.cls = c.cls;
                        r.i = c.i;
                        r.role = 1;
                        add.put(k, r);
                    }
                }
            }
        }

        cells.putAll(add);
    }

    static void dome(RoadNet.Edge e, int i0, int i1, RoadBuilder.Painter p, int minLength) {
        int n = e.n();
        boolean[] long_ = new boolean[n];
        int run = 0;

        for (int i = 0; i <= n; i++) {
            if (i < n && e.kind[i] == 2) {
                run++;
            } else {
                if (run >= minLength) {
                    for (int j = i - run; j < i; j++) {
                        long_[j] = true;
                    }
                }

                run = 0;
            }
        }

        double r = e.width() / 2.0 + 0.75;

        for (int i = Math.max(0, i0); i <= Math.min(n - 1, i1); i++) {
            if (long_[i]) {
                float[] d = e.dir(i);
                double top = e.top(i);

                for (double a = 0.0; a <= 3.1415936535897933; a += 0.09) {
                    double o = Math.cos(a) * r;
                    double h = Math.sin(a) * (r + 0.5) + 1.2;
                    int x = (int)Math.floor(e.xs[i] - d[1] * o);
                    int z = (int)Math.floor(e.zs[i] + d[0] * o);
                    int y = (int)Math.floor(top + h);
                    if (p.inside(x, z) && p.get(x, y, z).isAir()) {
                        p.set(x, y, z, GLASS);
                    }
                }
            }
        }
    }

    static int build(
        ServerLevel level,
        RoadNet net,
        RoadConfig cfg,
        int minX,
        int minZ,
        int maxX,
        int maxZ,
        List<int[]> houses,
        Map<Integer, int[]> ranges,
        List<RoadNet.Node> nodes,
        List<RoadNet.Sign> signs
    ) {
        RoadBuilder.Painter p = new RoadBuilder.Painter(level, minX, minZ, maxX, maxZ, houses);
        long key = ChunkPos.asLong(minX >> 4, minZ >> 4);
        p.rebuild = net.legacy.contains(key);
        if (p.rebuild) {
            clearOldSigns(level, minX, minZ, maxX, maxZ);
        }

        Map<Long, RoadBuilder.Cell> cells = new HashMap<>();

        for (Entry<Integer, int[]> r : ranges.entrySet()) {
            RoadNet.Edge e = net.edge(r.getKey());
            if (e != null) {
                cells(e, r.getValue()[0], r.getValue()[1], p, cells, 11.5, net.hubX, net.hubZ, plain(net, e.a), plain(net, e.b));
            }
        }

        for (Entry<Integer, int[]> r : ranges.entrySet()) {
            RoadNet.Edge e = net.edge(r.getKey());
            if (e != null) {
                railGaps(e, r.getValue()[0], r.getValue()[1], p, cells);
            }
        }

        railSeal(p, cells);
        if (p.rebuild && !net.old.isEmpty()) {
            eraseOld(p, net, cells);
        }

        if (p.rebuild) {
            for (RoadNet.Node n : nodes) {
                RoadPlaces.clearOld(p, n);
            }
        }

        paint(p, cells);
        hazards(p, cells);
        lamps(p, net, ranges, cells);
        if (cfg.dome()) {
            for (Entry<Integer, int[]> r : ranges.entrySet()) {
                RoadNet.Edge e = net.edge(r.getKey());
                if (e != null) {
                    dome(e, r.getValue()[0], r.getValue()[1], p, cfg.domeMinLength);
                }
            }
        }

        for (RoadNet.Node n : nodes) {
            RoadPlaces.build(p, net, n);
        }

        for (RoadNet.Sign s : signs) {
            RoadSigns.place(p, s);
        }

        p.finish();
        net.legacy.remove(key);
        fences(level, minX >> 4, minZ >> 4, false);
        return p.placed;
    }

    /**
     * Сразу за обочиной обрыв, а места под откос нет (дорога по краю выемки трассы, склон над рекой) — по краю обочины ставится
     * ограда (срезана вся обочина — по краю полотна). Смотрим и на соседние клетки вокруг чанка: сосед мог построиться раньше, чем здесь срезали или насыпали склон.
     */
    public static void fences(ServerLevel level, int cx, int cz, boolean rail) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = (cx << 4) - 5; x <= (cx << 4) + 20; x++) {
            for (int z = (cz << 4) - 5; z <= (cz << 4) + 20; z++) {
                int f = RoadService.footprint(x, z);
                if (f < 0 || (f & 3) > 1 || !settled(level, x, z, cx, cz, rail)) {
                    continue;
                }

                int top = Math.floorDiv((f >> 2) + 1, 2);
                if (com.mavmavcat.domkredit.metro.MetroService.guarded(x, top, z) || Zones.protectedAt(x, top, z)) {
                    continue;
                }

                BlockState at = level.getBlockState(pos.set(x, top, z));
                if (!at.isAir() && !at.canBeReplaced() && !vegetation(at) || !at.getFluidState().isEmpty() || !ground(level.getBlockState(pos.set(x, top - 1, z)))) {
                    continue;
                }

                for (Direction d : Direction.Plane.HORIZONTAL) {
                    if (cliff(level, x, z, top, d.getStepX(), d.getStepZ(), cx, cz, rail, (f & 3) == 0 ? 1 : 5, pos)) {
                        BlockPos q = new BlockPos(x, top, z);
                        level.setBlock(q, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(RAIL_RIVER, level, q), 3);
                        break;
                    }
                }
            }
        }
    }

    /**
     * Чанк загружен, и дорога в нём уже построена (или строится сейчас): до этого по земле судить рано. То же с путями и
     * трассой до границы: пока её полотна нет, съезд на неё выглядит обрывом, и ограда перегораживала его.
     */
    private static boolean settled(ServerLevel level, int x, int z, int cx, int cz, boolean rail) {
        int qx = x >> 4;
        int qz = z >> 4;
        boolean own = qx == cx && qz == cz;
        // свой чанк прощаем только тому, кто сейчас строит: путь мог опередить дорогу, а дорога — путь
        return (own && !rail || level.hasChunk(qx, qz) && !RoadService.waiting(level.getServer(), qx, qz))
            && (own && rail || !com.mavmavcat.domkredit.rail.RailService.waiting(level.getServer(), qx, qz));
    }

    private static boolean ground(BlockState s) {
        return s.blocksMotion() && !vegetation(s);
    }

    /** За обочиной в эту сторону — обрыв: на четыре блока и глубже вплотную или на семь чуть поодаль. */
    private static boolean cliff(ServerLevel level, int x, int z, int top, int dx, int dz, int cx, int cz, boolean rail, int reach, BlockPos.MutableBlockPos pos) {
        for (int k = 1; k <= reach; k++) {
            int nx = x + dx * k;
            int nz = z + dz * k;
            if (!settled(level, nx, nz, cx, cz, rail)) {
                return false;
            }

            boolean land = false;
            for (int y = top + 2; y >= top - (k <= 3 ? 4 : 7) && !land; y--) {
                BlockState s = level.getBlockState(pos.set(nx, y, nz));
                land = ground(s) || !s.getFluidState().isEmpty();
            }

            // по плану здесь ещё может быть обочина, но трасса её уже срезала — поэтому сначала смотрим на землю, а потом на план
            if (!land) {
                return true;
            }

            int f = RoadService.footprint(nx, nz);
            if (f >= 0 && (f & 3) <= 1) {
                return false;
            }
        }

        return false;
    }

    /** Чья это клетка: ближайшая точка каждой дороги рядом. */
    public static String debugCell(RoadNet net, int x, int z) {
        StringBuilder b = new StringBuilder(" [");
        for (int q = 0; q < net.edges.size(); q++) {
            RoadNet.Edge e = net.edges.get(q);
            double best = 14.0;
            int at = -1;
            for (int i = 0; i < e.n(); i++) {
                double d = Math.hypot(e.xs[i] - x - 0.5, e.zs[i] - z - 0.5);
                if (d < best) {
                    best = d;
                    at = i;
                }
            }

            if (at >= 0) {
                b.append(String.format(java.util.Locale.ROOT, " дорога %d точка %d вид %d до неё %.1f высота %.1f;", q, at, e.kind[at], best, e.top(at)));
            }
        }

        return b.append(']').toString();
    }

    /** Проверка мира: почему в этой клетке не легло полотно. */
    public static String debugWhy(ServerLevel level, List<int[]> houses, int x, int z, double top) {
        RoadBuilder.Painter p = new RoadBuilder.Painter(level, x >> 4 << 4, z >> 4 << 4, (x >> 4 << 4) + 15, (z >> 4 << 4) + 15, houses);
        int full = (int)Math.floor(top) - 1;
        int to = Math.max(full + 4, Math.min(full + 61, p.surfaceTop(x, z)));
        StringBuilder b = new StringBuilder(p.forbidden(x, full, z) ? " запретная зона" : "");
        if (p.guarded(x, full, z)) {
            b.append(" под охраной");
        }

        for (int y = full; y <= to; y++) {
            BlockState s = p.get(x, y, z);
            if (!p.replaceable(x, y, z, s)) {
                b.append(" не трогаем ").append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath()).append(" +").append(y - full);
                break;
            }
        }

        return b.toString();
    }

    /**
     * Трасса без сюрпризов: вода и лава выше полотна (родники в откосах, водоносные слои)
     * запечатываются камнем, на самом полотне убираются; висящий над пустотой гравий и песок
     * закрепляется, а уже упавший на асфальт — убирается.
     */
    static void hazards(RoadBuilder.Painter p, Map<Long, RoadBuilder.Cell> cells) {
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap level = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        level.defaultReturnValue(Integer.MAX_VALUE);
        // высота полотна именно в этой клетке: по соседям её брать нельзя — на подъёме гравийная тропа сама оказывалась «упавшим гравием»
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap deck = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        LongOpenHashSet bridge = new LongOpenHashSet();

        for (Entry<Long, RoadBuilder.Cell> en : cells.entrySet()) {
            RoadBuilder.Cell c = en.getValue();
            int x = BlockPos.getX(en.getKey());
            int z = BlockPos.getZ(en.getKey());
            if (c.kind != 0) {
                bridge.add(BlockPos.asLong(x, 0, z));
                continue;
            }

            int full = (c.h2 % 2 == 0 ? c.h2 / 2 : (c.h2 - 1) / 2) - 1;
            if (c.role <= 2) {
                deck.put(BlockPos.asLong(x, 0, z), c.h2 % 2 == 0 ? full : full + 1);
            }

            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    long k = BlockPos.asLong(x + dx, 0, z + dz);
                    if (full < level.get(k)) {
                        level.put(k, full);
                    }
                }
            }
        }

        level.long2IntEntrySet().fastForEach(en -> {
            long k = en.getLongKey();
            int x = BlockPos.getX(k);
            int z = BlockPos.getZ(k);
            if (!p.inside(x, z) || bridge.contains(k)) {
                return;
            }

            int full = en.getIntValue();
            boolean onDeck = deck.containsKey(k);
            int own = onDeck ? deck.get(k) : full;
            for (int y = full - 2; y <= full + 40; y++) {
                BlockState s = p.get(x, y, z);
                if (y > own && (s.is(Blocks.WATER) || s.is(Blocks.LAVA))) {
                    if (onDeck) {
                        p.air(x, y, z);
                    } else {
                        p.set(x, y, z, sealWith(p, x, y, z));
                    }
                } else if (s.getBlock() instanceof net.minecraft.world.level.block.FallingBlock && natural(s)) {
                    BlockState below = p.get(x, y - 1, z);
                    if (onDeck && y > own) {
                        p.air(x, y, z);
                    } else if (hollow(below)) {
                        p.set(x, y, z, stable(s));
                    }
                }
            }
        });
    }

    /**
     * Чем заделать воду на откосе, чтобы не было заплаток: тем же, из чего склон рядом
     * (трава сверху, земля/камень/песчаник по соседям), а не всегда землёй или камнем.
     */
    static BlockState sealWith(RoadBuilder.Painter p, int x, int y, int z) {
        BlockState best = null;
        int[][] around = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}, {1, -1, 0}, {-1, -1, 0}, {0, -1, 1}, {0, -1, -1}};
        for (int[] o : around) {
            BlockState n = p.get(x + o[0], y + o[1], z + o[2]);
            if (!n.isAir() && n.getFluidState().isEmpty() && terrain(n)) {
                best = n.getBlock() instanceof net.minecraft.world.level.block.FallingBlock ? stable(n) : n;
                break;
            }
        }

        if (best == null) {
            best = y > p.surfaceTop(x, z) - 3 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
        }

        boolean open = p.get(x, y + 1, z).isAir();
        if (open && (best.is(Blocks.DIRT) || best.is(Blocks.GRASS_BLOCK) || best.is(Blocks.COARSE_DIRT) || best.is(Blocks.DIRT_PATH))) {
            return Blocks.GRASS_BLOCK.defaultBlockState();
        }

        return !open && best.is(Blocks.GRASS_BLOCK) ? Blocks.DIRT.defaultBlockState() : best;
    }

    /** Чем заменить сыпучий блок, чтобы он не падал на дорогу. */
    public static BlockState stable(BlockState s) {
        if (s.is(Blocks.SAND) || s.is(Blocks.SUSPICIOUS_SAND)) {
            return Blocks.SANDSTONE.defaultBlockState();
        } else if (s.is(Blocks.RED_SAND)) {
            return Blocks.RED_SANDSTONE.defaultBlockState();
        } else {
            return s.is(Blocks.GRAVEL) || s.is(Blocks.SUSPICIOUS_GRAVEL) ? Blocks.ANDESITE.defaultBlockState() : Blocks.STONE.defaultBlockState();
        }
    }

    /** Добыча с животных и мобов (мясо, кожа, перья…): на асфальте это мусор. */
    static boolean mobDrop(ItemStack s) {
        return s.is(Items.BEEF) || s.is(Items.PORKCHOP) || s.is(Items.MUTTON) || s.is(Items.CHICKEN) || s.is(Items.RABBIT)
            || s.is(Items.COOKED_BEEF) || s.is(Items.COOKED_PORKCHOP) || s.is(Items.COOKED_MUTTON) || s.is(Items.COOKED_CHICKEN)
            || s.is(Items.COOKED_RABBIT) || s.is(Items.COD) || s.is(Items.SALMON) || s.is(Items.LEATHER) || s.is(Items.RABBIT_HIDE)
            || s.is(Items.RABBIT_FOOT) || s.is(Items.FEATHER) || s.is(ItemTags.WOOL) || s.is(Items.EGG) || s.is(Items.STRING)
            || s.is(Items.BONE) || s.is(Items.ROTTEN_FLESH) || s.is(Items.INK_SAC) || s.is(Items.GLOW_INK_SAC) || s.is(Items.SPIDER_EYE)
            || s.is(Items.GUNPOWDER) || s.is(Items.ARROW) || s.is(Items.SLIME_BALL);
    }

    private static void eraseOld(RoadBuilder.Painter p, RoadNet net, Map<Long, RoadBuilder.Cell> cells) {
        Set<Long> done = new HashSet<>();

        for (RoadNet.Edge e : net.old) {
            double half = e.width() / 2.0 + 1.0;

            for (int i = 0; i < e.n(); i++) {
                if (!(e.xs[i] < p.minX - half - 1.0)
                    && !(e.xs[i] > p.maxX + half + 1.0)
                    && !(e.zs[i] < p.minZ - half - 1.0)
                    && !(e.zs[i] > p.maxZ + half + 1.0)
                    && e.kind[i] == 0
                    && !(Math.hypot(e.xs[i] - net.hubX, e.zs[i] - net.hubZ) < 14.0)) {
                    float[] d = e.dir(i);
                    int h2 = e.ys[i];
                    int full = (h2 % 2 == 0 ? h2 / 2 : (h2 - 1) / 2) - 1;

                    for (double o = -half; o <= half + 1.0E-6; o += 0.35) {
                        int x = (int)Math.floor(e.xs[i] - d[1] * o);
                        int z = (int)Math.floor(e.zs[i] + d[0] * o);
                        if (p.inside(x, z) && done.add(BlockPos.asLong(x, 0, z))) {
                            RoadBuilder.Cell c = cells.get(BlockPos.asLong(x, 0, z));
                            if ((c == null || c.role != 0) && !p.forbidden(x, full, z)) {
                                for (int y = full + 4; y >= full + 1; y--) {
                                    if (ours(p.get(x, y, z))) {
                                        p.air(x, y, z);
                                    }
                                }

                                for (int y = full; y >= full - 1; y--) {
                                    if (ours(p.get(x, y, z))) {
                                        p.set(
                                            x,
                                            y,
                                            z,
                                            y == full && p.get(x, y + 1, z).isAir() ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState()
                                        );
                                    }
                                }
                            }
                        }
                    }

                    // столбики ограды и фонари стояли за обочиной; нужные новой дороге поставят заново
                    for (double o = -half - 2.0; o <= half + 2.0 + 1.0E-6; o += 0.5) {
                        int x = (int)Math.floor(e.xs[i] - d[1] * o);
                        int z = (int)Math.floor(e.zs[i] + d[0] * o);
                        RoadBuilder.Cell c = cells.get(BlockPos.asLong(x, 0, z));
                        if (p.inside(x, z) && (c == null || c.role > 1) && !p.forbidden(x, full, z)) {
                            // на крутом склоне соседняя клетка могла стоять на пару блоков выше или ниже
                            for (int y = full + 7; y >= full - 3; y--) {
                                BlockState b = p.get(x, y, z);
                                if (b.is(Blocks.STONE_BRICK_WALL) || b.is(com.mavmavcat.domkredit.ModBlocks.STREET_LAMP)) {
                                    p.air(x, y, z);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static void lamps(RoadBuilder.Painter p, RoadNet net, Map<Integer, int[]> ranges, Map<Long, RoadBuilder.Cell> cells) {
        for (Entry<Integer, int[]> r : ranges.entrySet()) {
            RoadNet.Edge e = net.edge(r.getKey());
            if (e != null) {
                int n = e.n();

                for (int i = Math.max(0, r.getValue()[0]); i <= Math.min(n - 1, r.getValue()[1]); i++) {
                    if (i % 40 == 20 && i >= 16 && i <= n - 17) {
                        boolean ground = true;

                        for (int k = Math.max(0, i - 6); k <= Math.min(n - 1, i + 6); k++) {
                            ground &= e.kind[k] == 0;
                        }

                        if (ground) {
                            float[] d = e.dir(i);
                            int side = i / 40 % 2 == 0 ? 1 : -1;
                            double off = (e.width() / 2.0 + 1.5) * side;
                            int x = (int)Math.floor(e.xs[i] - d[1] * off);
                            int z = (int)Math.floor(e.zs[i] + d[0] * off);
                            if (p.inside(x, z) && !(Math.hypot(x - net.hubX, z - net.hubZ) < 16.0)) {
                                RoadBuilder.Cell c = cells.get(BlockPos.asLong(x, 0, z));
                                if (c == null || c.role != 0) {
                                    boolean sign = false;

                                    for (RoadNet.Sign g : net.signs) {
                                        if (Math.abs(g.x - x) <= 3 && Math.abs(g.z - z) <= 3) {
                                            sign = true;
                                            break;
                                        }
                                    }

                                    int top = (int)Math.ceil(e.top(i) - 1.0E-6);
                                    if (!sign && !p.forbidden(x, top, z) && !p.built(x, top, top + 5, z)) {
                                        p.fillBelow(x, top - 1, z, 6);
                                        lamp(p, x, top, z, 3);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Фонарь: зажигает и гасит его GridService — по темноте и току в сети. */
    static void lamp(RoadBuilder.Painter p, int x, int y, int z, int pole) {
        p.clearAbove(x, y, z, pole + 2, 6);

        for (int h = 0; h < pole; h++) {
            p.set(x, y + h, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
        }

        p.set(x, y + pole, z, com.mavmavcat.domkredit.ModBlocks.STREET_LAMP.defaultBlockState());
    }

    private static void clearOldSigns(ServerLevel level, int minX, int minZ, int maxX, int maxZ) {
        AABB box = new AABB(minX, level.getMinY(), minZ, maxX + 1, level.getMaxY(), maxZ + 1);

        for (Display d : level.getEntitiesOfClass(Display.class, box, dx -> dx.getTags().contains("domkredit_sign"))) {
            BlockPos b = BlockPos.containing(d.getX(), d.getY(), d.getZ());

            for (int y = b.getY() + 1; y >= b.getY() - 6; y--) {
                BlockPos q = new BlockPos(b.getX(), y, b.getZ());
                if (level.getBlockState(q).is(Blocks.IRON_BARS)) {
                    level.setBlock(q, Blocks.AIR.defaultBlockState(), 18);
                }
            }

            d.discard();
        }
    }

    private static int plain(RoadNet net, int node) {
        RoadNet.Node n = net.node(node);
        if (n == null) {
            return 0;
        } else {
            return n.type != 8 && n.type != 0 && !RoadNet.parking(n.type) && n.type != 7 ? 0 : 9;
        }
    }

    static int buildRange(ServerLevel level, RoadNet net, RoadNet.Edge e, int i0, int i1, List<int[]> houses) {
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (int i = Math.max(0, i0); i <= Math.min(e.n() - 1, i1); i++) {
            minX = Math.min(minX, (int)e.xs[i] - 14);
            minZ = Math.min(minZ, (int)e.zs[i] - 14);
            maxX = Math.max(maxX, (int)e.xs[i] + 14);
            maxZ = Math.max(maxZ, (int)e.zs[i] + 14);
        }

        List<int[]> others = new ArrayList<>();

        for (int[] b : houses) {
            if (!(e.xs[0] >= b[0] - 12) || !(e.xs[0] <= b[2] + 12) || !(e.zs[0] >= b[1] - 12) || !(e.zs[0] <= b[3] + 12)) {
                others.add(b);
            }
        }

        RoadBuilder.Painter p = new RoadBuilder.Painter(level, minX, minZ, maxX, maxZ, others);
        Map<Long, RoadBuilder.Cell> cells = new HashMap<>();
        cells(e, i0, i1, p, cells, 0.0, 0, 0, 9, 9);
        railGaps(e, i0, i1, p, cells);
        railSeal(p, cells);
        blendJoin(p, e, cells);
        paint(p, cells);
        p.finish();
        return p.placed;
    }

    private static void blendJoin(RoadBuilder.Painter p, RoadNet.Edge e, Map<Long, RoadBuilder.Cell> cells) {
        int last = e.n() - 1;

        for (int pass = 0; pass < 3; pass++) {
            for (Entry<Long, RoadBuilder.Cell> en : cells.entrySet()) {
                RoadBuilder.Cell c = en.getValue();
                if (c.role == 0 && c.i >= last - 12) {
                    int x = BlockPos.getX(en.getKey());
                    int z = BlockPos.getZ(en.getKey());
                    if (p.inside(x, z)) {
                        double top = c.h2 / 2.0;

                        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                            int nx = x + o[0];
                            int nz = z + o[1];
                            if (p.inside(nx, nz)) {
                                double nt = roadTop(p, nx, nz, top);
                                if (!Double.isNaN(nt) && Math.abs(nt - top) > 0.51) {
                                    c.h2 += nt > top ? 1 : -1;
                                    top = c.h2 / 2.0;
                                }
                            }
                        }
                    }
                }
            }

            for (Entry<Long, RoadBuilder.Cell> en : cells.entrySet()) {
                RoadBuilder.Cell c = en.getValue();
                if (c.role == 0) {
                    int x = BlockPos.getX(en.getKey());
                    int z = BlockPos.getZ(en.getKey());

                    for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        RoadBuilder.Cell nb = cells.get(BlockPos.asLong(x + o[0], 0, z + o[1]));
                        if (nb != null && nb.role == 0 && Math.abs(nb.h2 - c.h2) > 1) {
                            nb.h2 = c.h2 + (nb.h2 > c.h2 ? 1 : -1);
                        }
                    }
                }
            }
        }
    }

    private static double roadTop(RoadBuilder.Painter p, int x, int z, double near) {
        for (int y = (int)Math.floor(near) + 2; y >= (int)Math.floor(near) - 3; y--) {
            BlockState s = p.get(x, y, z);
            if (!s.isAir()) {
                if (!s.is(Blocks.POLISHED_DEEPSLATE) && !s.is(Blocks.SMOOTH_QUARTZ)) {
                    if (!s.is(Blocks.POLISHED_DEEPSLATE_SLAB) && !s.is(Blocks.SMOOTH_QUARTZ_SLAB)) {
                        return Double.NaN;
                    }

                    return y + 0.5;
                }

                return y + 1;
            }
        }

        return Double.NaN;
    }

    static final class Cell {
        boolean plain;
        double off;
        double dc;
        double signed;
        int h2;
        byte kind;
        int cls;
        int i;
        int role;
        /** Сколько от середины клетки до ближайшей точки дороги. */
        double near;
    }

    public static final class Painter {
        final ServerLevel level;
        final int minX;
        final int minZ;
        final int maxX;
        final int maxZ;
        final List<int[]> houses;
        int placed;
        boolean rebuild;
        private List<BoundingBox> pieces;
        private List<BoundingBox> soft;
        static final int FLAGS = 18;
        private final List<BlockPos> shaped = new ArrayList<>();
        private boolean cutTrees;
        private final LongOpenHashSet cutCols = new LongOpenHashSet();
        private static final int ORPHAN = 10;
        public boolean metro;

        public Painter(ServerLevel level, int minX, int minZ, int maxX, int maxZ, List<int[]> houses) {
            this.level = level;
            this.minX = minX;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxZ = maxZ;
            this.houses = houses;
        }

        public boolean inside(int x, int z) {
            return x >= this.minX && x <= this.maxX && z >= this.minZ && z <= this.maxZ && this.level.isLoaded(new BlockPos(x, 0, z));
        }

        public void tidyTrees(LongOpenHashSet cut) {
            TreeTidy.fell(this.level, cut, this.minX - 4, this.minZ - 4, this.maxX + 4, this.maxZ + 4, q -> this.forbidden(q.getX(), q.getY(), q.getZ()));
            this.orphanLeaves();
        }

        public boolean guarded(int x, int y, int z) {
            // Метро идёт глубоко под землёй: там важны только сами дома (части построек), а не вся коробка деревни.
            return (this.metro ? this.pieceAt(x, y, z) : Zones.protectedAt(x, y, z))
                || RailService.railGuard(x, y, z)
                || !this.metro && MetroService.guarded(x, y, z)
                || this.metro && RoadService.protects(x, y, z);
        }

        boolean area(int x, int z) {
            return x >= this.minX - EDGE && x <= this.maxX + EDGE && z >= this.minZ - EDGE && z <= this.maxZ + EDGE;
        }

        public boolean forbidden(int x, int y, int z) {
            if (Zones.protectedAt(x, y, z)) {
                return true;
            }

            for (int[] b : this.houses) {
                if (x >= b[0] - 2 && x <= b[2] + 2 && z >= b[1] - 2 && z <= b[3] + 2) {
                    return true;
                }
            }

            return this.pieceAt(x, y, z);
        }

        /** Блок внутри части «твёрдой» постройки (дом деревни, храм, аванпост…). */
        boolean pieceAt(int x, int y, int z) {
            this.structures();

            for (BoundingBox b : this.pieces) {
                if (b.isInside(x, y, z)) {
                    return true;
                }
            }

            return false;
        }

        boolean softAt(int x, int y, int z) {
            this.structures();

            for (BoundingBox b : this.soft) {
                if (b.isInside(x, y, z)) {
                    return true;
                }
            }

            return false;
        }

        private void structures() {
            if (this.pieces == null) {
                this.pieces = new ArrayList<>();
                this.soft = new ArrayList<>();
                Registry<Structure> reg = this.level.registryAccess().lookupOrThrow(Registries.STRUCTURE);

                for (int cx = this.minX >> 4; cx <= this.maxX >> 4; cx++) {
                    for (int cz = this.minZ >> 4; cz <= this.maxZ >> 4; cz++) {
                        if (ChunkReady.has(this.level, cx, cz)) {
                            for (StructureStart st : this.level.structureManager().startsForStructure(new ChunkPos(cx, cz), s -> true)) {
                                Holder<Structure> h = reg.wrapAsHolder(st.getStructure());
                                boolean hard = h.is(StructureTags.VILLAGE)
                                    || h.is(BuiltinStructures.WOODLAND_MANSION)
                                    || h.is(BuiltinStructures.PILLAGER_OUTPOST)
                                    || h.is(BuiltinStructures.DESERT_PYRAMID)
                                    || h.is(BuiltinStructures.JUNGLE_TEMPLE)
                                    || h.is(BuiltinStructures.SWAMP_HUT);
                                List<BoundingBox> into = hard ? this.pieces : this.soft;

                                for (StructurePiece pc : st.getPieces()) {
                                    BoundingBox b = pc.getBoundingBox();
                                    if (b.maxX() >= this.minX && b.minX() <= this.maxX && b.maxZ() >= this.minZ && b.minZ() <= this.maxZ && !into.contains(b)) {
                                        into.add(b);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        boolean replaceable(BlockState s) {
            return RoadBuilder.natural(s) || this.rebuild && RoadBuilder.ours(s);
        }

        public boolean replaceable(int x, int y, int z, BlockState s) {
            return this.replaceable(s) || !s.isAir() && this.softAt(x, y, z);
        }

        boolean built(int x, int y0, int y1, int z) {
            for (int y = y0; y <= y1; y++) {
                if (!this.replaceable(x, y, z, this.level.getBlockState(new BlockPos(x, y, z)))) {
                    return true;
                }
            }

            return false;
        }

        int surfaceTop(int x, int z) {
            int top = this.level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            int deck = RailService.viaductAbove(x, z);
            if (top > deck) {
                // над дорогой уже стоит виадук электрички: земля — то, что под ним
                top = deck;
                while (top > this.level.getMinY() && top > deck - 120 && hollow(this.get(x, top - 1, z))) {
                    top--;
                }
            }

            return top;
        }

        public BlockState get(int x, int y, int z) {
            return this.level.getBlockState(new BlockPos(x, y, z));
        }

        public void set(int x, int y, int z, BlockState s) {
            if (this.inside(x, z) && !this.guarded(x, y, z)) {
                BlockPos pos = new BlockPos(x, y, z);
                BlockState old = this.level.getBlockState(pos);
                if (old.is(BlockTags.LOGS) || old.is(BlockTags.LEAVES)) {
                    this.cutTrees = true;
                    this.cutCols.add(TreeTidy.key(x, z));
                }

                this.level.setBlock(pos, s, 18);
                Block b = s.getBlock();
                if (b instanceof CrossCollisionBlock || b instanceof WallBlock || b instanceof StairBlock || b instanceof FenceGateBlock) {
                    this.shaped.add(pos);
                }

                this.placed++;
            }
        }

        public void air(int x, int y, int z) {
            if (this.inside(x, z) && !this.guarded(x, y, z)) {
                BlockPos pos = new BlockPos(x, y, z);
                BlockState old = this.level.getBlockState(pos);
                if (!old.isAir()) {
                    if (old.is(BlockTags.LOGS) || old.is(BlockTags.LEAVES)) {
                        this.cutTrees = true;
                        this.cutCols.add(TreeTidy.key(x, z));
                    }

                    this.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
                }
            }
        }

        public void finish() {
            for (int pass = 0; pass < 2; pass++) {
                for (BlockPos pos : this.shaped) {
                    BlockState s = this.level.getBlockState(pos);
                    BlockState u = Block.updateFromNeighbourShapes(s, this.level, pos);
                    if (!u.equals(s) && !u.isAir()) {
                        this.level.setBlock(pos, u, 18);
                    }
                }
            }

            if (this.cutTrees) {
                TreeTidy.fell(
                    this.level, this.cutCols, this.minX - 4, this.minZ - 4, this.maxX + 4, this.maxZ + 4, q -> this.forbidden(q.getX(), q.getY(), q.getZ())
                );
                this.orphanLeaves();
            }

            this.rescue();
            this.litter();
        }

        /** Животные, оказавшиеся внутри блоков стройки, поднимаются наверх (иначе задохнутся и уронят мясо на дорогу). */
        private void rescue() {
            AABB box = new AABB(this.minX, this.level.getMinY(), this.minZ, this.maxX + 1, this.level.getMaxY(), this.maxZ + 1);
            for (net.minecraft.world.entity.Mob m : this.level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, box, net.minecraft.world.entity.Entity::isInWall)) {
                int x = m.getBlockX();
                int z = m.getBlockZ();
                int top = this.level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                m.teleportTo(x + 0.5, top, z + 0.5);
            }
        }

        private static void relax(byte[] d, IntArrayFIFOQueue q, int j, int v) {
            if (d[j] > v + 1) {
                d[j] = (byte)(v + 1);
                q.enqueue(j);
            }
        }

        private void orphanLeaves() {
            this.barren();
            this.clinging();
        }

        /** Лианы, снег, какао и мох, у которых срубили дерево: иначе плети висели в воздухе над дорогой и городом. */
        private void clinging() {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int cx = this.minX - 10 >> 4; cx <= this.maxX + 10 >> 4; cx++) {
                for (int cz = this.minZ - 10 >> 4; cz <= this.maxZ + 10 >> 4; cz++) {
                    if (!ChunkReady.has(this.level, cx, cz)) {
                        continue;
                    }

                    // лиана на краю чанка держится и за соседний: пока его нет, судить не о чем
                    int fx = Math.max((cx << 4) + (ChunkReady.has(this.level, cx - 1, cz) ? 0 : 1), this.minX - 10);
                    int tx = Math.min((cx << 4) + (ChunkReady.has(this.level, cx + 1, cz) ? 15 : 14), this.maxX + 10);
                    int fz = Math.max((cz << 4) + (ChunkReady.has(this.level, cx, cz - 1) ? 0 : 1), this.minZ - 10);
                    int tz = Math.min((cz << 4) + (ChunkReady.has(this.level, cx, cz + 1) ? 15 : 14), this.maxZ + 10);

                    LevelChunk chunk = this.level.getChunk(cx, cz);
                    LevelChunkSection[] secs = chunk.getSections();
                    for (int i = secs.length - 1; i >= 0; i--) {
                        int y0 = chunk.getSectionYFromSectionIndex(i) << 4;
                        if (y0 < 48 || secs[i].hasOnlyAir() || !secs[i].maybeHas(RoadBuilder::clings)) {
                            continue;
                        }

                        for (int y = y0 + 15; y >= y0; y--) {
                            for (int x = fx; x <= tx; x++) {
                                for (int z = fz; z <= tz; z++) {
                                    BlockState s = secs[i].getBlockState(x & 15, y & 15, z & 15);
                                    if (!clings(s)) {
                                        continue;
                                    }

                                    BlockState u = Block.updateFromNeighbourShapes(s, this.level, m.set(x, y, z));
                                    if (u != s) {
                                        this.level.setBlock(m, u, 18);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        private void barren() {
            int x0 = this.minX - 10 - 7;
            int z0 = this.minZ - 10 - 7;
            int sx = this.maxX + 10 + 7 - x0 + 1;
            int sz = this.maxZ + 10 + 7 - z0 + 1;
            int lo = Integer.MAX_VALUE;
            int hi = Integer.MIN_VALUE;

            for (int x = this.minX - 10; x <= this.maxX + 10; x++) {
                for (int z = this.minZ - 10; z <= this.maxZ + 10; z++) {
                    if (ChunkReady.has(this.level, x >> 4, z >> 4)) {
                        lo = Math.min(lo, this.level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 12);
                        hi = Math.max(hi, this.level.getHeight(Types.MOTION_BLOCKING, x, z) + 1);
                    }
                }
            }

            lo = Math.max(lo, this.level.getMinY());
            hi = Math.min(Math.min(hi, lo + 110), this.level.getMaxY());
            int sy = hi - lo + 1;
            if (sy > 0) {
                byte[] d = new byte[sx * sy * sz];
                Arrays.fill(d, (byte)-1);
                IntArrayFIFOQueue q = new IntArrayFIFOQueue();

                // Тот же обход, но блоки читаются прямо из секций чанка (без поиска чанка на каждый блок),
                // а пустые секции воздуха пропускаются целиком: в них нет ни брёвен, ни листвы.
                for (int x = 0; x < sx; x++) {
                    for (int z = 0; z < sz; z++) {
                        int wx = x0 + x;
                        int wz = z0 + z;
                        int base = (x * sz + z) * sy;
                        if (!ChunkReady.has(this.level, wx >> 4, wz >> 4)) {
                            for (int y = 0; y < sy; y++) {
                                d[base + y] = 0;
                                q.enqueue(base + y);
                            }
                        } else {
                            LevelChunk chunk = this.level.getChunk(wx >> 4, wz >> 4);
                            int y = 0;

                            while (y < sy) {
                                int wy = lo + y;
                                LevelChunkSection sec = chunk.getSection(chunk.getSectionIndex(wy));
                                int sectionEnd = Math.min(sy, y + (16 - (wy & 15)));
                                if (sec.hasOnlyAir()) {
                                    y = sectionEnd;
                                } else {
                                    for (; y < sectionEnd; y++) {
                                        BlockState s = sec.getBlockState(wx & 15, lo + y & 15, wz & 15);
                                        if (s.is(BlockTags.LOGS)) {
                                            d[base + y] = 0;
                                            q.enqueue(base + y);
                                        } else if (s.getBlock() instanceof LeavesBlock) {
                                            d[base + y] = 7;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                int strideX = sz * sy;
                while (!q.isEmpty()) {
                    int i = q.dequeueInt();
                    int v = d[i];
                    if (v < 6) {
                        int y = i % sy;
                        int xz = i / sy;
                        int z = xz % sz;
                        int x = xz / sz;
                        // Соседи в том же порядке, что и раньше: +x, -x, +z, -z, +y, -y (без массивов на каждый шаг).
                        if (x + 1 < sx) relax(d, q, i + strideX, v);
                        if (x - 1 >= 0) relax(d, q, i - strideX, v);
                        if (z + 1 < sz) relax(d, q, i + sy, v);
                        if (z - 1 >= 0) relax(d, q, i - sy, v);
                        if (y + 1 < sy) relax(d, q, i + 1, v);
                        if (y - 1 >= 0) relax(d, q, i - 1, v);
                    }
                }

                for (int x = this.minX - 10 - x0; x <= this.maxX + 10 - x0; x++) {
                    for (int z = this.minZ - 10 - z0; z <= this.maxZ + 10 - z0; z++) {
                        if (ChunkReady.has(this.level, x0 + x >> 4, z0 + z >> 4)) {
                            for (int y = 0; y < sy; y++) {
                                if (d[(x * sz + z) * sy + y] == 7) {
                                    BlockPos pos = new BlockPos(x0 + x, lo + y, z0 + z);
                                    BlockState s = this.level.getBlockState(pos);
                                    if (s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT)) {
                                        this.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        private void litter() {
            AABB box = new AABB(this.minX, this.level.getMinY(), this.minZ, this.maxX + 1, this.level.getMaxY(), this.maxZ + 1);

            for (ItemEntity it : this.level
                .getEntitiesOfClass(
                    ItemEntity.class,
                    box,
                    e -> e.getOwner() == null
                        && (e.getAge() <= 2 || RoadBuilder.litterItem(e.getItem()) || RoadBuilder.fallen(e.getItem()) || RoadBuilder.mobDrop(e.getItem()))
                )) {
                it.discard();
            }

            for (net.minecraft.world.entity.item.FallingBlockEntity f : this.level.getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class, box)) {
                f.discard();
            }
        }

        void clearAbove(int x, int y, int z, int h, int trees) {
            for (int yy = y + h + trees - 1; yy >= y + h; yy--) {
                BlockState s = this.get(x, yy, z);
                if (!s.isAir() && RoadBuilder.vegetation(s)) {
                    this.air(x, yy, z);
                }
            }

            for (int yy = y + h - 1; yy >= y; yy--) {
                BlockState s = this.get(x, yy, z);
                if (!s.isAir() && this.replaceable(x, yy, z, s)) {
                    this.air(x, yy, z);
                }
            }
        }

        void fillBelow(int x, int y, int z, int maxDepth) {
            for (int d = 0; d < maxDepth; d++) {
                int yy = y - d;
                BlockState s = this.get(x, yy, z);
                if (!RoadBuilder.loose(s)) {
                    return;
                }

                this.set(x, yy, z, d < 3 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState());
            }
        }

        int ground(int x, int z, int from, int to) {
            for (int y = from; y >= to; y--) {
                BlockState s = this.get(x, y, z);
                if (!s.isAir() && !RoadBuilder.hollow(s)) {
                    return y + 1;
                }
            }

            return to;
        }

        int soil(int x, int z, int from, int to) {
            for (int y = from; y >= to; y--) {
                BlockState s = this.get(x, y, z);
                if (!s.isAir() && !RoadBuilder.loose(s) && !RoadBuilder.vegetation(s)) {
                    return y + 1;
                }
            }

            return to;
        }
    }
}

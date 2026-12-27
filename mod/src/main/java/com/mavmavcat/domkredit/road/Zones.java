package com.mavmavcat.domkredit.road;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureSet.StructureSelectionEntry;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * Охранные зоны: деревни и другие наземные постройки мира (храмы, аванпосты, хижины, иглу,
 * особняки, руины порталов). Дороги, площадки, метро и электричка их обходят, а стройка
 * никогда не меняет блоки внутри них.
 *
 * Зона — int[]{minX, minZ, maxX, maxZ, вид, minY, maxY}. Ищутся вне основного потока:
 * старт постройки считается тем же кодом, что и при генерации мира, без загрузки чанков.
 */
public final class Zones {
    public static final int VILLAGE = 0;
    public static final int STRUCTURE = 1;
    /** Руины порталов, затонувшие корабли и т.п.: их обходят при проекте, но стройка может их разобрать (как в оригинале). */
    public static final int SOFT = 2;
    /** Отступ дорог от деревни: полотно + обочина + откосы (13 блоков) + сглаживание пути. */
    public static final int ROAD_MARGIN = 16;
    /** Отступ при стройке: блоки в коробке постройки плюс этот запас не трогаются никогда. */
    public static final int BUILD_MARGIN = 2;

    private static volatile List<int[]> active = List.of();
    private static volatile Long2ObjectOpenHashMap<int[][]> byChunk = new Long2ObjectOpenHashMap<>();

    /** Для ревизии: искать без быстрой отсечки по биому. */
    public static volatile boolean exact;

    private Zones() {
    }

    /** Все наземные постройки в радиусе r от точки (x, z). Можно звать из любого потока. */
    public static List<int[]> find(ServerLevel level, int x, int z, int r) {
        return find(level, x, z, r, c -> true);
    }

    /** То же, но проверяются только чанки, которые пропускает фильтр (например, вдоль линии ЖД). */
    public static List<int[]> find(ServerLevel level, int x, int z, int r, Predicate<ChunkPos> want) {
        List<int[]> out = new ArrayList<>();
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        RandomState rs = level.getChunkSource().randomState();
        StructureTemplateManager templates = level.getStructureManager();
        Registry<Structure> reg = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        long seed = state.getLevelSeed();
        int sea = level.getSeaLevel();
        int hcx = x >> 4;
        int hcz = z >> 4;

        record Try(List<StructureSelectionEntry> entries, RandomSpreadStructurePlacement pl, ChunkPos c) {
        }

        List<Try> tries = new ArrayList<>();
        for (Holder<StructureSet> set : state.possibleStructureSets()) {
            if (!(set.value().placement() instanceof RandomSpreadStructurePlacement pl)) {
                continue;
            }

            List<StructureSelectionEntry> entries = set.value().structures();
            boolean surface = false;
            for (StructureSelectionEntry e : entries) {
                if (e.structure().value().step() == GenerationStep.Decoration.SURFACE_STRUCTURES) {
                    surface = true;
                }
            }

            if (!surface) {
                continue;
            }

            int spacing = pl.spacing();
            int rc = r / 16 / spacing + 2;

            for (int rx = -rc; rx <= rc; rx++) {
                for (int rz = -rc; rz <= rc; rz++) {
                    ChunkPos c = pl.getPotentialStructureChunk(seed, hcx + rx * spacing, hcz + rz * spacing);
                    if (!(Math.hypot(c.getMiddleBlockX() - x, c.getMiddleBlockZ() - z) > r + 160) && want.test(c)) {
                        tries.add(new Try(entries, pl, c));
                    }
                }
            }
        }

        // Сборка каждой деревни — самое долгое; игра сама делает это в нескольких потоках, делаем так же.
        int[][] found = new int[tries.size()][];
        RoadTerrain.parallel(tries.size(), i -> {
            Try q = tries.get(i);
            StructureStart st;
            try {
                if (!q.pl().isStructureChunk(state, q.c().x, q.c().z) || !exact && !biomeMayFit(level, gen, rs, q.entries(), q.c())) {
                    return;
                }

                st = start(level, gen, rs, templates, seed, q.entries(), q.c());
            } catch (RuntimeException e) {
                return;
            }

            if (st == null || !st.isValid() || st.getStructure().step() != GenerationStep.Decoration.SURFACE_STRUCTURES) {
                return;
            }

            BoundingBox b = st.getBoundingBox();
            if (b.maxY() < sea - 1) {
                return;
            }

            Holder<Structure> h = reg.wrapAsHolder(st.getStructure());
            int kind = h.is(StructureTags.VILLAGE) ? VILLAGE : (hard(h) ? STRUCTURE : SOFT);
            found[i] = new int[]{b.minX(), b.minZ(), b.maxX(), b.maxZ(), kind, b.minY(), b.maxY()};
        });

        for (int[] f : found) {
            if (f != null) {
                out.add(f);
            }
        }

        return out;
    }

    /**
     * Быстрая отсечка: подходит ли постройке набора биом хоть где-то вокруг чанка. Игра смотрит биом в середине первого
     * куска постройки, а он после поворота выходит за край чанка — поэтому берём с запасом: пропустить деревню нельзя,
     * дорога ляжет прямо сквозь неё. Точную проверку потом делает сама генерация старта.
     */
    private static boolean biomeMayFit(ServerLevel level, ChunkGenerator gen, RandomState rs, List<StructureSelectionEntry> entries, ChunkPos c) {
        int y = gen.getBaseHeight(c.getMinBlockX(), c.getMinBlockZ(), net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, rs);
        for (int up = 0; up <= 24; up += 24) {
            for (int dx = -24; dx <= 40; dx += 8) {
                for (int dz = -24; dz <= 40; dz += 8) {
                    Holder<Biome> b = gen.getBiomeSource().getNoiseBiome(c.getMinBlockX() + dx >> 2, y + up >> 2, c.getMinBlockZ() + dz >> 2, rs.sampler());
                    for (StructureSelectionEntry e : entries) {
                        if (e.structure().value().biomes().contains(b)) {
                            return true;
                        }
                    }
                }
            }
        }

        return false;
    }

    /** «Твёрдые» постройки — те же, что берегла стройка дорог в оригинале, плюс иглу. */
    static boolean hard(Holder<Structure> h) {
        return h.is(net.minecraft.world.level.levelgen.structure.BuiltinStructures.WOODLAND_MANSION)
            || h.is(net.minecraft.world.level.levelgen.structure.BuiltinStructures.PILLAGER_OUTPOST)
            || h.is(net.minecraft.world.level.levelgen.structure.BuiltinStructures.DESERT_PYRAMID)
            || h.is(net.minecraft.world.level.levelgen.structure.BuiltinStructures.JUNGLE_TEMPLE)
            || h.is(net.minecraft.world.level.levelgen.structure.BuiltinStructures.SWAMP_HUT)
            || h.is(net.minecraft.world.level.levelgen.structure.BuiltinStructures.IGLOO);
    }

    /** Повторяет выбор постройки в чанке так же, как генератор мира (ChunkGenerator.createStructures). */
    private static StructureStart start(
        ServerLevel level, ChunkGenerator gen, RandomState rs, StructureTemplateManager templates, long seed, List<StructureSelectionEntry> entries, ChunkPos c
    ) {
        if (entries.size() == 1) {
            return generate(level, gen, rs, templates, seed, entries.get(0), c);
        }

        List<StructureSelectionEntry> list = new ArrayList<>(entries);
        WorldgenRandom rnd = new WorldgenRandom(new LegacyRandomSource(0L));
        rnd.setLargeFeatureSeed(seed, c.x, c.z);
        int total = 0;
        for (StructureSelectionEntry e : list) {
            total += e.weight();
        }

        while (!list.isEmpty()) {
            int j = rnd.nextInt(total);
            int k = 0;
            for (StructureSelectionEntry e : list) {
                j -= e.weight();
                if (j < 0) {
                    break;
                }

                k++;
            }

            StructureSelectionEntry pick = list.get(k);
            StructureStart st = generate(level, gen, rs, templates, seed, pick, c);
            if (st.isValid()) {
                return st;
            }

            list.remove(k);
            total -= pick.weight();
        }

        return null;
    }

    private static StructureStart generate(
        ServerLevel level, ChunkGenerator gen, RandomState rs, StructureTemplateManager templates, long seed, StructureSelectionEntry e, ChunkPos c
    ) {
        Structure s = e.structure().value();
        HolderSet<Biome> biomes = s.biomes();
        Predicate<Holder<Biome>> ok = biomes::contains;
        return s.generate(e.structure(), level.dimension(), level.registryAccess(), gen, gen.getBiomeSource(), rs, templates, seed, c, 0, level, ok);
    }

    /** Ближайшая к точке зона (по краю коробки), если до неё не дальше margin. */
    public static int[] near(List<int[]> zones, int x, int z, int margin) {
        int[] best = null;
        double bd = Double.MAX_VALUE;
        for (int[] v : zones) {
            if (x >= v[0] - margin && x <= v[2] + margin && z >= v[1] - margin && z <= v[3] + margin) {
                double d = dist(v, x, z);
                if (d < bd) {
                    bd = d;
                    best = v;
                }
            }
        }

        return best;
    }

    /** Расстояние от точки до коробки зоны (0 — внутри). */
    public static double dist(int[] v, double x, double z) {
        double dx = Math.max(Math.max(v[0] - x, 0.0), x - v[2]);
        double dz = Math.max(Math.max(v[1] - z, 0.0), z - v[3]);
        return Math.hypot(dx, dz);
    }

    /** Зоны текущего мира для проверок при стройке (ставит RoadService). */
    public static void setActive(List<int[]> zones) {
        Long2ObjectOpenHashMap<List<int[]>> idx = new Long2ObjectOpenHashMap<>();
        for (int[] v : zones) {
            if (v[4] == SOFT) {
                continue;
            }

            for (int cx = (v[0] - BUILD_MARGIN) >> 4; cx <= (v[2] + BUILD_MARGIN) >> 4; cx++) {
                for (int cz = (v[1] - BUILD_MARGIN) >> 4; cz <= (v[3] + BUILD_MARGIN) >> 4; cz++) {
                    idx.computeIfAbsent(ChunkPos.asLong(cx, cz), k -> new ArrayList<>()).add(v);
                }
            }
        }

        Long2ObjectOpenHashMap<int[][]> out = new Long2ObjectOpenHashMap<>();
        idx.long2ObjectEntrySet().fastForEach(en -> out.put(en.getLongKey(), en.getValue().toArray(new int[0][])));
        active = List.copyOf(zones);
        byChunk = out;
    }

    public static List<int[]> active() {
        return active;
    }

    /**
     * Блок принадлежит постройке мира (деревне, храму…) с небольшим запасом: такие блоки
     * дороги, площадки, метро и электричка не трогают. Глубоко под землёй (тоннели) — можно.
     */
    public static boolean protectedAt(int x, int y, int z) {
        int[][] list = byChunk.get(ChunkPos.asLong(x >> 4, z >> 4));
        if (list == null) {
            return false;
        }

        for (int[] v : list) {
            if (x >= v[0] - BUILD_MARGIN && x <= v[2] + BUILD_MARGIN && z >= v[1] - BUILD_MARGIN && z <= v[3] + BUILD_MARGIN
                && y >= v[5] - 3 && y <= v[6] + 12) {
                return true;
            }
        }

        return false;
    }
}

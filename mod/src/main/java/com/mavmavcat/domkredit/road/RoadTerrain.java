package com.mavmavcat.domkredit.road;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.stream.IntStream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate.Sampler;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class RoadTerrain {
    private static final ForkJoinPool POOL = new ForkJoinPool(terrainThreads(), pool -> {
        ForkJoinWorkerThread th = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
        th.setDaemon(true);
        th.setPriority(1);
        th.setName("domkredit-terrain-" + th.getPoolIndex());
        return th;
    }, null, false);
    final ServerLevel level;

    /** Оригинал: min(6, ядра-2). На телефоне 6 потоков на 100 % отнимают ядра у рендера — см. MobileConfig. */
    private static int terrainThreads() {
        int original = Math.max(1, Math.min(6, Runtime.getRuntime().availableProcessors() - 2));
        com.mavmavcat.domkredit.mobile.MobileConfig c = com.mavmavcat.domkredit.mobile.MobileConfig.get();
        return c.perfActive() ? Math.min(original, c.terrainThreads) : original;
    }
    final ChunkGenerator gen;
    final RandomState rs;
    final BiomeSource biomes;
    final Sampler sampler;
    final int sea;
    private final ConcurrentHashMap<Long, int[]> cache = new ConcurrentHashMap<>();

    public RoadTerrain(ServerLevel level) {
        this.level = level;
        this.gen = level.getChunkSource().getGenerator();
        this.rs = level.getChunkSource().randomState();
        this.biomes = this.gen.getBiomeSource();
        this.sampler = this.rs.sampler();
        this.sea = level.getSeaLevel();
    }

    private static long key(int x, int z) {
        return (long)x << 32 | z & 4294967295L;
    }

    private int[] sample(int x, int z) {
        long k = key(x, z);
        int[] v = this.cache.get(k);
        if (v != null) {
            return v;
        }

        int s = this.gen.getBaseHeight(x, z, Types.WORLD_SURFACE_WG, this.level, this.rs);
        int d = 0;
        if (s <= this.sea) {
            int floor = this.gen.getBaseHeight(x, z, Types.OCEAN_FLOOR_WG, this.level, this.rs);
            d = Math.max(0, s - floor);
        }

        v = new int[]{s, d};
        int[] prev = this.cache.putIfAbsent(k, v);
        return prev != null ? prev : v;
    }

    public void prefetch(int[] xs, int[] zs, int n) {
        int[] qx = new int[n];
        int[] qz = new int[n];
        int m = 0;

        for (int i = 0; i < n; i++) {
            if (!this.cache.containsKey(key(xs[i], zs[i]))) {
                qx[m] = xs[i];
                qz[m] = zs[i];
                m++;
            }
        }

        if (m != 0) {
            if (m == 1) {
                this.sample(qx[0], qz[0]);
            } else {
                int mm = m;

                try {
                    POOL.submit(() -> IntStream.range(0, mm).parallel().forEach(i -> this.sample(qx[i], qz[i]))).get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException var10) {
                }
            }
        }
    }

    public int surface(int x, int z) {
        return this.sample(x, z)[0];
    }

    public int depth(int x, int z) {
        return this.sample(x, z)[1];
    }

    int roadHeight(int x, int z) {
        return this.depth(x, z) > 0 ? this.sea + 1 : this.surface(x, z);
    }

    Holder<Biome> biome(int x, int y, int z) {
        return this.biomes.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), this.sampler);
    }

    boolean ocean(int x, int z) {
        return this.biome(x, this.sea - 4, z).is(BiomeTags.IS_OCEAN);
    }

    boolean river(int x, int z) {
        return this.biome(x, this.sea - 2, z).is(BiomeTags.IS_RIVER);
    }

    int cached() {
        return this.cache.size();
    }
}

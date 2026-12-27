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
    private static final java.util.Map<RandomState, Boolean> FAST_OK = new java.util.WeakHashMap<>();
    private final boolean useFast;
    private final ThreadLocal<FastHeights> fast = ThreadLocal.withInitial(this::newFast);

    public RoadTerrain(ServerLevel level) {
        this.level = level;
        this.gen = level.getChunkSource().getGenerator();
        this.rs = level.getChunkSource().randomState();
        this.biomes = this.gen.getBiomeSource();
        this.sampler = this.rs.sampler();
        this.sea = level.getSeaLevel();
        synchronized (FAST_OK) {
            this.useFast = FAST_OK.computeIfAbsent(this.rs, k -> fastWorks(this));
        }
    }

    private FastHeights newFast() {
        return FastHeights.create(this.gen, this.rs, this.level);
    }

    /** Как считает сама игра (медленно): для необычных генераторов и для проверки быстрого способа. */
    int[] vanilla(int x, int z) {
        int s = this.gen.getBaseHeight(x, z, Types.WORLD_SURFACE_WG, this.level, this.rs);
        int d = 0;
        if (s <= this.sea) {
            int floor = this.gen.getBaseHeight(x, z, Types.OCEAN_FLOOR_WG, this.level, this.rs);
            d = Math.max(0, s - floor);
        }

        return new int[]{s, d};
    }

    /**
     * Быстрый способ включается, только если в этом мире он сходится с игрой: 24 точки вокруг начала координат.
     * (Другой мод мог подменить генератор — тогда считаем по-старому.)
     */
    private static boolean fastWorks(RoadTerrain t) {
        try {
            FastHeights f = FastHeights.create(t.gen, t.rs, t.level);
            if (f == null) {
                return false;
            }

            int bad = 0;
            for (int i = 0; i < 24; i++) {
                int x = (i * 7919 % 1600) - 800;
                int z = (i * 6271 % 1600) - 800;
                int top = f.solidTop(x, z);
                int[] v = t.vanilla(x, z);
                if (Math.abs(Math.max(top, t.sea) - v[0]) > 1) {
                    bad++;
                }
            }

            if (bad > 2) {
                com.mavmavcat.domkredit.DomKredit.LOGGER.warn("Рельеф: быстрый расчёт не сошёлся с генератором ({} из 24), считаю по-старому", bad);
            }

            return bad <= 2;
        } catch (RuntimeException | LinkageError e) {
            com.mavmavcat.domkredit.DomKredit.LOGGER.warn("Рельеф: быстрый расчёт недоступен, считаю по-старому", e);
            return false;
        }
    }

    /** Для аудита: сколько точек из n расходится с игрой и во сколько раз быстрее. */
    public String debugCompare(int n) {
        FastHeights f = FastHeights.create(this.gen, this.rs, this.level);
        if (f == null) {
            return "быстрый расчёт выключен (особый генератор)";
        }

        int off = 0;
        int worst = 0;
        long fast = 0L;
        long slow = 0L;
        java.util.Random r = new java.util.Random(5L);
        for (int i = 0; i < n / 20; i++) {
            int x = r.nextInt(6000) - 3000;
            int z = r.nextInt(6000) - 3000;
            for (int k = 0; k < 20; k++) {
                x += 3;
                long t0 = System.nanoTime();
                int top = f.solidTop(x, z);
                long t1 = System.nanoTime();
                int[] v = this.vanilla(x, z);
                long t2 = System.nanoTime();
                fast += t1 - t0;
                slow += t2 - t1;
                int d = Math.abs(Math.max(top, this.sea) - v[0]) + Math.abs(Math.max(0, this.sea - top) - v[1]);
                if (d > 0) {
                    if (off < 14) {
                        com.mavmavcat.domkredit.DomKredit.LOGGER.info("AUDIT   высота у {},{}: быстро {}, игра {} (глубина {}), без подсказки {}", x, z, top, v[0], v[1],
                            FastHeights.create(this.gen, this.rs, this.level).solidTop(x, z));
                    }

                    off++;
                    worst = Math.max(worst, d);
                }
            }
        }

        return String.format(java.util.Locale.ROOT, "точек %d, расхождений %d (худшее %d), быстро %.0f мкс, по-старому %.0f мкс на точку", n, off, worst, fast / 1000.0 / n, slow / 1000.0 / n);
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

        FastHeights f = this.useFast ? this.fast.get() : null;
        if (f != null) {
            int top = f.solidTop(x, z);
            v = top < this.sea ? new int[]{this.sea, this.sea - top} : new int[]{top, 0};
        } else {
            v = this.vanilla(x, z);
        }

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

    /** Независимые куски работы — в потоках рельефа (на телефоне их мало, чтобы не отнимать ядра у рендера). */
    public static void parallel(int n, java.util.function.IntConsumer work) {
        try {
            POOL.submit(() -> IntStream.range(0, n).parallel().forEach(work)).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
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

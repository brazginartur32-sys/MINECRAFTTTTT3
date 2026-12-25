package com.mavmavcat.domkredit.road;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * Высота земли по генератору мира — быстро.
 *
 * Обычный способ (getBaseHeight) на каждую точку заново собирает весь генератор чанка: плотность на все 384 блока
 * в четырёх углах ячейки, рудные жилы, водоносы. Проекту дорог, метро и электрички нужны сотни тысяч точек, и мир
 * минутами оставался без дорог. Здесь считается та же самая функция плотности, но только сверху вниз до земли,
 * углы ячеек 4×8×4 общие у соседних точек, а лишнего (руда, водоносы) нет. Ответ тот же — это проверяется при запуске.
 *
 * Объект не для нескольких потоков: у каждого потока свой.
 */
final class FastHeights {
    private static final int MAX_CORNERS = 6000;
    private final DensityFunction density;
    private final List<Interp> interps = new ArrayList<>();
    private final List<Flat> flats = new ArrayList<>();
    private final int cw;
    private final int ch;
    private final int cellMin;
    private final int cells;
    /** Самая верхняя ячейка с землёй в уже посчитанных столбцах — чтобы соседние не считать от неба. */
    private final Long2IntOpenHashMap tops = new Long2IntOpenHashMap();
    private final At at = new At();

    private FastHeights(DensityFunction f, NoiseSettings ns) {
        this.cw = ns.getCellWidth();
        this.ch = ns.getCellHeight();
        this.cellMin = Mth.floorDiv(ns.minY(), this.ch);
        this.cells = Mth.floorDiv(ns.height(), this.ch);
        this.tops.defaultReturnValue(Integer.MIN_VALUE);
        Map<DensityFunction, DensityFunction> seen = new HashMap<>();
        this.density = f.mapAll(d -> seen.computeIfAbsent(d, this::wrap));
    }

    /** null — генератор не обычный (плоский мир и т. п.), тогда высоту спрашивают у игры по-старому. */
    static FastHeights create(ChunkGenerator gen, RandomState rs, LevelHeightAccessor level) {
        if (gen instanceof NoiseBasedChunkGenerator n) {
            NoiseSettings ns = n.generatorSettings().value().noiseSettings().clampToHeightAccessor(level);
            if (ns.height() > 0) {
                return new FastHeights(rs.router().finalDensity(), ns);
            }
        }

        return null;
    }

    private DensityFunction wrap(DensityFunction d) {
        if (d instanceof DensityFunctions.MarkerOrMarked m) {
            Object type = m.type();
            String name = type instanceof StringRepresentable r ? r.getSerializedName() : "";
            switch (name) {
                case "interpolated": {
                    Interp i = new Interp(m.wrapped());
                    this.interps.add(i);
                    return i;
                }
                case "flat_cache": {
                    Flat f = new Flat(m.wrapped());
                    this.flats.add(f);
                    return f;
                }
                case "cache_2d":
                    return new Last(m.wrapped(), false);
                case "cache_once":
                    return new Last(m.wrapped(), true);
                default:
                    return m.wrapped();
            }
        }

        return d;
    }

    /** Высота первого воздуха над верхним твёрдым блоком (как getBaseHeight по дну), minY — если твёрдого нет. */
    int solidTop(int x, int z) {
        int cx = Math.floorDiv(x, this.cw);
        int cz = Math.floorDiv(z, this.cw);
        int from = this.cells - 1;
        int hint = Integer.MIN_VALUE;
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                hint = Math.max(hint, this.tops.get(key(cx + a, cz + b)));
            }
        }

        if (hint != Integer.MIN_VALUE) {
            from = Math.min(from, hint + 5);
        }

        int y = this.scan(x, z, from);
        if (hint != Integer.MIN_VALUE && y >= (this.cellMin + from) * this.ch) {
            // подсказка соседей оказалась низкой (обрыв) — честно от неба
            y = this.scan(x, z, this.cells - 1);
        }

        long k = key(cx, cz);
        this.tops.put(k, Math.max(this.tops.get(k), Math.floorDiv(y - 1, this.ch) - this.cellMin));
        if (this.tops.size() > MAX_CORNERS) {
            this.trim();
        }

        return y;
    }

    private void trim() {
        this.tops.clear();
        for (Interp i : this.interps) {
            i.corners.clear();
        }

        for (Flat f : this.flats) {
            f.values.clear();
        }
    }

    private int scan(int x, int z, int from) {
        for (int c = from; c >= 0; c--) {
            int base = (this.cellMin + c) * this.ch;
            for (int w = this.ch - 1; w >= 0; w--) {
                this.at.x = x;
                this.at.y = base + w;
                this.at.z = z;
                if (this.density.compute(this.at) > 0.0) {
                    return base + w + 1;
                }
            }
        }

        return this.cellMin * this.ch;
    }

    private static long key(int x, int z) {
        return (long)x << 32 | z & 4294967295L;
    }

    private static final class At implements DensityFunction.FunctionContext {
        int x;
        int y;
        int z;

        @Override
        public int blockX() {
            return this.x;
        }

        @Override
        public int blockY() {
            return this.y;
        }

        @Override
        public int blockZ() {
            return this.z;
        }
    }

    private abstract static class Wrapped implements DensityFunction {
        final DensityFunction in;

        Wrapped(DensityFunction in) {
            this.in = in;
        }

        @Override
        public void fillArray(double[] out, ContextProvider p) {
            p.fillAllDirectly(out, this);
        }

        @Override
        public DensityFunction mapAll(Visitor v) {
            return this;
        }

        @Override
        public double minValue() {
            return this.in.minValue();
        }

        @Override
        public double maxValue() {
            return this.in.maxValue();
        }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() {
            return this.in.codec();
        }
    }

    /** Значение считается в углах ячеек, внутри — трилинейно (ровно как у игры). */
    private final class Interp extends Wrapped {
        final Long2ObjectOpenHashMap<double[]> corners = new Long2ObjectOpenHashMap<>();
        private final At c = new At();
        private int lx = Integer.MIN_VALUE;
        private int lz;
        private double[] v00;
        private double[] v10;
        private double[] v01;
        private double[] v11;

        Interp(DensityFunction in) {
            super(in);
        }

        private double[] column(int cx, int cz) {
            long k = key(cx, cz);
            double[] v = this.corners.get(k);
            if (v == null) {
                v = new double[FastHeights.this.cells + 1];
                java.util.Arrays.fill(v, Double.NaN);
                this.corners.put(k, v);
            }

            return v;
        }

        private double corner(double[] v, int cx, int cy, int cz) {
            double d = v[cy];
            if (Double.isNaN(d)) {
                this.c.x = cx * FastHeights.this.cw;
                this.c.y = (cy + FastHeights.this.cellMin) * FastHeights.this.ch;
                this.c.z = cz * FastHeights.this.cw;
                d = this.in.compute(this.c);
                v[cy] = d;
            }

            return d;
        }

        @Override
        public double compute(FunctionContext f) {
            int cw = FastHeights.this.cw;
            int ch = FastHeights.this.ch;
            int cx = Math.floorDiv(f.blockX(), cw);
            int cz = Math.floorDiv(f.blockZ(), cw);
            int cy = Math.floorDiv(f.blockY(), ch) - FastHeights.this.cellMin;
            if (cy < 0 || cy >= FastHeights.this.cells) {
                return this.in.compute(f);
            }

            if (cx != this.lx || cz != this.lz || this.corners.isEmpty()) {
                this.lx = cx;
                this.lz = cz;
                this.v00 = this.column(cx, cz);
                this.v10 = this.column(cx + 1, cz);
                this.v01 = this.column(cx, cz + 1);
                this.v11 = this.column(cx + 1, cz + 1);
            }

            double fx = (double)Math.floorMod(f.blockX(), cw) / cw;
            double fy = (double)Math.floorMod(f.blockY(), ch) / ch;
            double fz = (double)Math.floorMod(f.blockZ(), cw) / cw;
            // в самом углу/на грани остальные углы не нужны — не считаем
            double a = this.edge(this.v00, cx, cy, cz, fy);
            double b = fx == 0.0 ? 0.0 : this.edge(this.v10, cx + 1, cy, cz, fy);
            double c = fz == 0.0 ? 0.0 : this.edge(this.v01, cx, cy, cz + 1, fy);
            double d = fx == 0.0 || fz == 0.0 ? 0.0 : this.edge(this.v11, cx + 1, cy, cz + 1, fy);
            double p = fx == 0.0 ? a : a + fx * (b - a);
            double q = fz == 0.0 ? 0.0 : (fx == 0.0 ? c : c + fx * (d - c));
            return fz == 0.0 ? p : p + fz * (q - p);
        }

        private double edge(double[] v, int cx, int cy, int cz, double fy) {
            double lo = this.corner(v, cx, cy, cz);
            return fy == 0.0 ? lo : lo + fy * (this.corner(v, cx, cy + 1, cz) - lo);
        }
    }

    /** Климат и прочее «плоское»: одно значение на 4×4. */
    private static final class Flat extends Wrapped {
        final Long2DoubleOpenHashMap values = new Long2DoubleOpenHashMap();
        private final At c = new At();

        Flat(DensityFunction in) {
            super(in);
            this.values.defaultReturnValue(Double.NaN);
        }

        @Override
        public double compute(FunctionContext f) {
            int qx = f.blockX() >> 2;
            int qz = f.blockZ() >> 2;
            long k = key(qx, qz);
            double d = this.values.get(k);
            if (Double.isNaN(d)) {
                this.c.x = qx << 2;
                this.c.y = 0;
                this.c.z = qz << 2;
                d = this.in.compute(this.c);
                this.values.put(k, d);
            }

            return d;
        }
    }

    /** Помнит последнее значение: в столбце (cache_2d) или в точке (cache_once). */
    private static final class Last extends Wrapped {
        private final boolean height;
        private boolean has;
        private int x;
        private int y;
        private int z;
        private double value;

        Last(DensityFunction in, boolean height) {
            super(in);
            this.height = height;
        }

        @Override
        public double compute(FunctionContext f) {
            int bx = f.blockX();
            int by = f.blockY();
            int bz = f.blockZ();
            if (!this.has || bx != this.x || bz != this.z || this.height && by != this.y) {
                double d = this.in.compute(f);
                this.x = bx;
                this.y = by;
                this.z = bz;
                this.value = d;
                this.has = true;
                return d;
            }

            return this.value;
        }
    }
}

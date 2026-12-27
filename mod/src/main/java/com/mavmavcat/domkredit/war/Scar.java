package com.mavmavcat.domkredit.war;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Временная правка мира: воронка или военный лагерь. Хранит, что стояло раньше и что поставлено, — поэтому всё возвращается на
 * место блок в блок, а то, что игрок успел здесь построить сам, не трогается.
 */
public final class Scar {
    public static final int ROAD = 0;
    public static final int CITY = 1;
    public static final int STATION = 2;
    public static final int YARD = 3;
    public static final int METRO = 4;
    public static final int POLICE = 5;
    public static final int BORDER = 6;
    /** Не воронка: мешки с песком, ежи и палатки у границы. */
    public static final int CAMP = 7;
    /** Дом в Кредитограде: игрока, соседа или деревенский. */
    public static final int HOME = 8;
    /** Кемпинг, карьер, природная зона, посёлок. */
    public static final int PLACE = 9;
    public static final int LAKE = 10;
    /** Смотровая вышка: на ней же антенны связи. */
    public static final int TOWER = 11;
    public static final int RAIL = 12;
    /** Упали обломки сбитой цели. */
    public static final int DEBRIS = 13;
    /** Колония № 7: барак, столовая, цех, стена, штаб, плац. */
    public static final int COLONY = 14;

    public int id;
    public int kind;
    public int x;
    public int y;
    public int z;
    public double r;
    public boolean foreign;
    public String where = "";
    /** Чем ударили (Kind); −1 — неизвестно (старые миры) или не удар. */
    public int weapon = -1;
    /** Как далеко от центра лежит самая дальняя тронутая клетка. */
    public int wide;
    /** Сколько окон выбило. */
    public int panes;
    /** Игровые часы (BankService.now): попадание, начало и конец ремонта. */
    public long hitAt;
    public long fixAt;
    public long fixEnd;
    /** Воронка уже вырыта (если там никого не было — выроется, когда чанк загрузится). */
    public boolean open;
    /** Сколько раз жители помогли бригаде материалами. */
    public int helped;
    /** Сколько клеток уже восстановлено (снизу вверх). */
    public int next;
    final LongArrayList cells = new LongArrayList();
    final IntArrayList was = new IntArrayList();
    final IntArrayList put = new IntArrayList();
    final List<BlockState> palette = new ArrayList<>();
    private final Map<BlockState, Integer> index = new HashMap<>();
    /** Бригада уже объявлена и стоит (не сохраняется). */
    transient int crew;
    transient int blocked;

    int state(BlockState s) {
        Integer i = this.index.get(s);
        if (i == null) {
            i = this.palette.size();
            this.palette.add(s);
            this.index.put(s, i);
        }

        return i;
    }

    Kind kindOf() {
        return this.weapon < 0 ? this.r > 9.0 ? Kind.BALLISTIC : this.r > 7.0 ? Kind.CRUISE : this.r > 3.0 ? Kind.SHAHED : Kind.DEBRIS : Kind.of(this.weapon);
    }

    void add(long cell, BlockState old, BlockState now) {
        this.wide = Math.max(this.wide, Math.max(Math.abs(BlockPos.getX(cell) - this.x), Math.abs(BlockPos.getZ(cell) - this.z)));
        this.cells.add(cell);
        this.was.add(this.state(old));
        this.put.add(this.state(now));
    }

    BlockState was(int i) {
        return this.palette.get(this.was.getInt(i));
    }

    BlockState put(int i) {
        return this.palette.get(this.put.getInt(i));
    }

    public int size() {
        return this.cells.size();
    }

    /** Насколько далеко от центра могли разлететься перемены. */
    double reach() {
        return this.kind == CAMP ? this.r : Math.max(this.wide, Math.min(24.0, this.r * 2.3)) + 1.0;
    }

    /** Есть ли здесь ещё не восстановленное внутри прямоугольника. */
    boolean over(int x0, int z0, int x1, int z1) {
        if (this.kind == CAMP || this.x + this.reach() < x0 || this.x - this.reach() > x1 || this.z + this.reach() < z0 || this.z - this.reach() > z1) {
            return false;
        }

        if (!this.open) {
            return this.x + this.r > x0 && this.x - this.r < x1 && this.z + this.r > z0 && this.z - this.r < z1;
        }

        for (int i = this.next; i < this.size(); i++) {
            int cx = BlockPos.getX(this.cells.getLong(i));
            int cz = BlockPos.getZ(this.cells.getLong(i));
            if (cx >= x0 && cx <= x1 && cz >= z0 && cz <= z1) {
                return true;
            }
        }

        return false;
    }

    /** Снизу вверх: опора раньше того, что на ней стоит. */
    void sort() {
        int n = this.size();
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
        }

        java.util.Arrays.sort(order, (a, b) -> {
            long p = this.cells.getLong(a);
            long q = this.cells.getLong(b);
            int c = Integer.compare(BlockPos.getY(p), BlockPos.getY(q));
            if (c == 0) {
                // в слое — от краёв к середине
                double da = Math.pow(BlockPos.getX(p) - this.x, 2) + Math.pow(BlockPos.getZ(p) - this.z, 2);
                double db = Math.pow(BlockPos.getX(q) - this.x, 2) + Math.pow(BlockPos.getZ(q) - this.z, 2);
                c = Double.compare(db, da);
            }

            return c;
        });
        LongArrayList c2 = new LongArrayList(n);
        IntArrayList w2 = new IntArrayList(n);
        IntArrayList p2 = new IntArrayList(n);
        for (Integer i : order) {
            c2.add(this.cells.getLong(i));
            w2.add(this.was.getInt(i));
            p2.add(this.put.getInt(i));
        }

        this.cells.clear();
        this.cells.addAll(c2);
        this.was.clear();
        this.was.addAll(w2);
        this.put.clear();
        this.put.addAll(p2);
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putIntArray("p", new int[]{this.id, this.kind, this.x, this.y, this.z, this.foreign ? 1 : 0, this.open ? 1 : 0, this.next, this.helped, this.weapon + 1, this.wide, this.panes});
        t.putDouble("r", this.r);
        t.putString("where", this.where);
        t.putLong("hit", this.hitAt);
        t.putLong("fix", this.fixAt);
        t.putLong("end", this.fixEnd);
        ListTag pal = new ListTag();
        for (BlockState s : this.palette) {
            pal.add(NbtUtils.writeBlockState(s));
        }

        t.put("pal", pal);
        t.putLongArray("cells", this.cells.toLongArray());
        t.putIntArray("was", this.was.toIntArray());
        t.putIntArray("put", this.put.toIntArray());
        return t;
    }

    static Scar load(CompoundTag t) {
        HolderGetter<Block> blocks = BuiltInRegistries.BLOCK;
        Scar s = new Scar();
        int[] p = t.getIntArray("p").orElse(new int[0]);
        if (p.length < 8) {
            return null;
        }

        s.id = p[0];
        s.kind = p[1];
        s.x = p[2];
        s.y = p[3];
        s.z = p[4];
        s.foreign = p[5] != 0;
        s.open = p[6] != 0;
        s.next = p[7];
        s.helped = p.length > 8 ? p[8] : 0;
        s.weapon = p.length > 9 ? p[9] - 1 : -1;
        s.wide = p.length > 10 ? p[10] : 0;
        s.panes = p.length > 11 ? p[11] : 0;
        s.r = t.getDoubleOr("r", 4.0);
        s.where = t.getStringOr("where", "");
        s.hitAt = t.getLongOr("hit", 0L);
        s.fixAt = t.getLongOr("fix", 0L);
        s.fixEnd = t.getLongOr("end", 0L);
        for (Tag q : t.getListOrEmpty("pal")) {
            if (q instanceof CompoundTag c) {
                BlockState b = NbtUtils.readBlockState(blocks, c);
                s.index.putIfAbsent(b, s.palette.size());
                s.palette.add(b);
            }
        }

        long[] cells = t.getLongArray("cells").orElse(new long[0]);
        int[] was = t.getIntArray("was").orElse(new int[0]);
        int[] put = t.getIntArray("put").orElse(new int[0]);
        for (int i = 0; i < cells.length && i < was.length && i < put.length; i++) {
            if (was[i] < s.palette.size() && put[i] < s.palette.size()) {
                s.cells.add(cells[i]);
                s.was.add(was[i]);
                s.put.add(put[i]);
            }
        }

        return s;
    }
}

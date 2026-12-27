package com.mavmavcat.domkredit.grid;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Электростанция и линии: где стоят, что уже построено, до какого времени станция в ремонте. */
public class GridData extends SavedData {
    public static final Codec<GridData> CODEC = CompoundTag.CODEC.xmap(GridData::fromTag, GridData::toTag);
    public static final SavedDataType<GridData> TYPE = new SavedDataType<>("domkredit_grid", GridData::new, CODEC, null);

    /** Опора: голова (средний изолятор) в x,y,z; parent — номер опоры, от которой приходит провод. */
    public static final class Pole {
        public int x;
        public int y;
        public int z;
        public boolean alongX;
        public boolean wide;
        public int parent = -1;
        public boolean built;
        /** Место оказалось занято — опоры нет, провод идёт мимо. */
        public boolean gone;
    }

    public boolean planned;
    public String failure = "";
    /** Угол площадки станции (наименьшие x, z), высота земли и поворот: 0 — фасад на север, 1 — восток, 2 — юг, 3 — запад. */
    public boolean station;
    public int x;
    public int y;
    public int z;
    public int turn;
    /** Сколько столбцов площадки уже построено. */
    public int cols;
    /** Чанки, где просека под проводами уже прорублена. */
    public final LongOpenHashSet cleared = new LongOpenHashSet();
    public final List<GridData.Pole> poles = new ArrayList<>();
    /** Станция разрушена: ток вернётся в это время (игровые часы), 0 — работает. */
    public long downUntil;

    public static GridData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    static GridData fromTag(CompoundTag tag) {
        GridData d = new GridData();
        d.planned = tag.getBooleanOr("planned", false);
        d.failure = tag.getStringOr("failure", "");
        d.station = tag.getBooleanOr("station", false);
        d.x = tag.getIntOr("x", 0);
        d.y = tag.getIntOr("y", 0);
        d.z = tag.getIntOr("z", 0);
        d.turn = tag.getIntOr("turn", 0);
        d.downUntil = tag.getLongOr("downUntil", 0L);
        d.cols = tag.getIntOr("cols", 0);
        for (long l : tag.getLongArray("cleared").orElse(new long[0])) {
            d.cleared.add(l);
        }


        for (Tag t : tag.getListOrEmpty("poles")) {
            if (t instanceof CompoundTag c) {
                int[] p = c.getIntArray("p").orElse(new int[0]);
                if (p.length >= 5) {
                    GridData.Pole q = new GridData.Pole();
                    q.x = p[0];
                    q.y = p[1];
                    q.z = p[2];
                    q.parent = p[3];
                    q.alongX = (p[4] & 1) != 0;
                    q.wide = (p[4] & 2) != 0;
                    q.built = (p[4] & 4) != 0;
                    q.gone = (p[4] & 8) != 0;
                    d.poles.add(q);
                }
            }
        }

        return d;
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("planned", this.planned);
        tag.putString("failure", this.failure);
        tag.putBoolean("station", this.station);
        tag.putInt("x", this.x);
        tag.putInt("y", this.y);
        tag.putInt("z", this.z);
        tag.putInt("turn", this.turn);
        tag.putLong("downUntil", this.downUntil);
        tag.putInt("cols", this.cols);
        tag.putLongArray("cleared", this.cleared.toLongArray());
        ListTag list = new ListTag();
        for (GridData.Pole q : this.poles) {
            CompoundTag c = new CompoundTag();
            c.putIntArray("p", new int[]{q.x, q.y, q.z, q.parent, (q.alongX ? 1 : 0) | (q.wide ? 2 : 0) | (q.built ? 4 : 0) | (q.gone ? 8 : 0)});
            list.add(c);
        }

        tag.put("poles", list);
        return tag;
    }

    /** Мировые координаты клетки чертежа станции (u — вдоль фасада, t — вглубь от ворот). */
    public int wx(int u, int t) {
        return switch (this.turn) {
            case 0 -> this.x + u;
            case 1 -> this.x + PowerStation.D - 1 - t;
            case 2 -> this.x + PowerStation.W - 1 - u;
            default -> this.x + t;
        };
    }

    public int wz(int u, int t) {
        return switch (this.turn) {
            case 0 -> this.z + t;
            case 1 -> this.z + u;
            case 2 -> this.z + PowerStation.D - 1 - t;
            default -> this.z + PowerStation.W - 1 - u;
        };
    }

    public int sizeX() {
        return this.turn % 2 == 0 ? PowerStation.W : PowerStation.D;
    }

    public int sizeZ() {
        return this.turn % 2 == 0 ? PowerStation.D : PowerStation.W;
    }
}

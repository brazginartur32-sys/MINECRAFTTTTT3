package com.mavmavcat.domkredit.road;

import com.mojang.serialization.Codec;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class RoadNet extends SavedData {
    public static final Codec<RoadNet> CODEC = CompoundTag.CODEC.xmap(RoadNet::fromTag, RoadNet::toTag);
    public static final SavedDataType<RoadNet> TYPE = new SavedDataType<>("domkredit_roads", RoadNet::new, CODEC, null);
    public static final int TOWN = 0;
    public static final int VILLAGE = 1;
    public static final int CAMP = 2;
    public static final int LAKE = 3;
    public static final int VIEW = 4;
    public static final int QUARRY = 5;
    public static final int POLICE = 6;
    public static final int HOME = 7;
    public static final int JUNCTION = 8;
    public static final int TRAILHEAD = 9;
    public static final int STATION = 10;
    public static final int BORDER = 11;
    public static final int FOREIGN = 12;
    public static final int HIGHWAY = 0;
    public static final int SECONDARY = 1;
    public static final int DIRT = 2;
    public static final int[] WIDTH = new int[]{7, 5, 3};
    public static final String[] CLASS_NAME = new String[]{"трасса", "второстепенная", "грунтовка"};
    public static final byte GROUND = 0;
    public static final byte RIVER = 1;
    public static final byte SEA = 2;
    public static final byte RAILSIDE = 3;
    public static final int S30 = 0;
    public static final int S50 = 1;
    public static final int END30 = 2;
    public static final int END50 = 3;
    public static final int STOP = 4;
    public static final int NATURE = 5;
    public static final int BOARD = 6;
    public static final int NAME = 7;
    public static final int FORMAT = 2;
    public int format = 2;
    public static final int DECOR = 2;
    public int decor = 2;
    public final LongOpenHashSet legacy = new LongOpenHashSet();
    public int version;
    public int rail;
    /** Версия проверки подъездов к домам: 1 — ни один не идёт через кемпинг, метро или чужой дом. */
    public int homeFix;
    public boolean ready;
    public long seed;
    public int hubX;
    public int hubY;
    public int hubZ;
    public final List<RoadNet.Node> nodes = new ArrayList<>();
    public final List<RoadNet.Edge> edges = new ArrayList<>();
    public final List<RoadNet.Sign> signs = new ArrayList<>();
    public final List<RoadNet.Access> access = new ArrayList<>();
    public final LongOpenHashSet built = new LongOpenHashSet();
    public final List<RoadNet.Edge> old = new ArrayList<>();
    /** Охранные зоны (деревни и постройки мира), см. {@link Zones}. */
    public final List<int[]> zones = new ArrayList<>();
    /** Зоны уже найдены (в старых сохранениях их нет — ищутся при загрузке). */
    public boolean zoned;
    public int nextNode = 1;
    public int nextEdge = 1;
    public int nextAccess = 1;

    public static boolean place(int type) {
        return type != 8 && type != 9;
    }

    public static boolean parking(int type) {
        return type == 1 || type == 2 || type == 3 || type == 4 || type == 5 || type == 6;
    }

    public static boolean nature(int type) {
        return type == 2 || type == 3 || type == 4 || type == 5;
    }

    public static String typeName(int type) {
        return switch (type) {
            case 0 -> "Город";
            case 1 -> "Деревня";
            case 2 -> "Кемпинг";
            case 3 -> "Озеро";
            case 4 -> "Смотровая";
            case 5 -> "Карьер";
            case 6 -> "Полиция";
            case 7 -> "Дом";
            default -> "Развилка";
            case 9 -> "Природная зона";
            case 10 -> "Вокзал электрички";
            case 11 -> "Граница · КПП";
            case 12 -> "Город за границей";
        };
    }

    public static RoadNet get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public RoadNet.Node node(int id) {
        for (RoadNet.Node n : this.nodes) {
            if (n.id == id) {
                return n;
            }
        }

        return null;
    }

    public RoadNet.Edge edge(int id) {
        for (RoadNet.Edge e : this.edges) {
            if (e.id == id) {
                return e;
            }
        }

        return null;
    }

    public List<RoadNet.Edge> edgesOf(int node) {
        List<RoadNet.Edge> out = new ArrayList<>();

        for (RoadNet.Edge e : this.edges) {
            if (e.a == node || e.b == node) {
                out.add(e);
            }
        }

        return out;
    }

    public RoadNet.Node addNode(int type, String name, int x, int y, int z) {
        RoadNet.Node n = new RoadNet.Node();
        n.id = this.nextNode++;
        n.type = type;
        n.name = name;
        n.x = x;
        n.y = y;
        n.z = z;
        n.fx = x;
        n.fy = y;
        n.fz = z;
        this.nodes.add(n);
        return n;
    }

    public RoadNet.Edge addEdge(RoadNet.Edge e, int a, int b) {
        e.id = this.nextEdge++;
        e.a = a;
        e.b = b;
        this.edges.add(e);
        return e;
    }

    public double[] nearest(double x, double z) {
        double best = Double.MAX_VALUE;
        int be = -1;
        int bi = -1;

        for (RoadNet.Edge e : this.edges) {
            for (int i = 0; i < e.n(); i++) {
                double dx = e.xs[i] - x;
                double dz = e.zs[i] - z;
                double d = dx * dx + dz * dz;
                if (d < best) {
                    best = d;
                    be = e.id;
                    bi = i;
                }
            }
        }

        return be < 0 ? null : new double[]{be, bi, best};
    }

    public RoadNet.Node split(RoadNet.Edge e, int at) {
        if (at <= 3) {
            return this.node(e.a);
        }

        if (at >= e.n() - 4) {
            return this.node(e.b);
        }

        RoadNet.Node j = this.addNode(8, "", Math.round(e.xs[at]), (int)Math.floor(e.top(at)), Math.round(e.zs[at]));
        RoadNet.Edge second = e.slice(at, e.n() - 1);
        RoadNet.Edge first = e.slice(0, at);
        int oldB = e.b;
        e.xs = first.xs;
        e.zs = first.zs;
        e.ys = first.ys;
        e.kind = first.kind;
        e.b = j.id;
        this.addEdge(second, j.id, oldB);
        return j;
    }

    static RoadNet fromTag(CompoundTag tag) {
        RoadNet d = new RoadNet();
        d.version = tag.getIntOr("version", 0);
        d.ready = tag.getBooleanOr("ready", false);
        d.format = tag.getIntOr("format", 1);
        d.decor = tag.getIntOr("decor", 1);
        d.rail = tag.getIntOr("rail", 0);
        d.homeFix = tag.getIntOr("homeFix", 0);

        for (long l : tag.getLongArray("legacy").orElse(new long[0])) {
            d.legacy.add(l);
        }

        d.seed = tag.getLongOr("seed", 0L);
        int[] hub = tag.getIntArray("hub").orElse(new int[3]);
        if (hub.length >= 3) {
            d.hubX = hub[0];
            d.hubY = hub[1];
            d.hubZ = hub[2];
        }

        int[] ids = tag.getIntArray("ids").orElse(new int[]{1, 1, 1});
        d.nextNode = ids.length > 0 ? ids[0] : 1;
        d.nextEdge = ids.length > 1 ? ids[1] : 1;
        d.nextAccess = ids.length > 2 ? ids[2] : 1;

        for (Tag t : tag.getListOrEmpty("nodes")) {
            if (t instanceof CompoundTag c) {
                d.nodes.add(RoadNet.Node.load(c));
            }
        }

        for (Tag t : tag.getListOrEmpty("edges")) {
            if (t instanceof CompoundTag c) {
                d.edges.add(RoadNet.Edge.load(c));
            }
        }

        for (Tag t : tag.getListOrEmpty("signs")) {
            if (t instanceof CompoundTag c) {
                d.signs.add(RoadNet.Sign.load(c));
            }
        }

        for (Tag t : tag.getListOrEmpty("access")) {
            if (t instanceof CompoundTag c) {
                d.access.add(RoadNet.Access.load(c));
            }
        }

        for (long l : tag.getLongArray("built").orElse(new long[0])) {
            d.built.add(l);
        }

        for (Tag t : tag.getListOrEmpty("old")) {
            if (t instanceof CompoundTag c) {
                d.old.add(RoadNet.Edge.load(c));
            }
        }

        d.zoned = tag.getBooleanOr("zoned", false);
        for (Tag t : tag.getListOrEmpty("zones")) {
            if (t instanceof IntArrayTag a && a.getAsIntArray().length >= 7) {
                d.zones.add(a.getAsIntArray());
            }
        }

        return d;
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", this.version);
        tag.putBoolean("ready", this.ready);
        tag.putInt("format", this.format);
        tag.putInt("decor", this.decor);
        tag.putInt("rail", this.rail);
        tag.putInt("homeFix", this.homeFix);
        tag.putLongArray("legacy", this.legacy.toLongArray());
        tag.putLong("seed", this.seed);
        tag.putIntArray("hub", new int[]{this.hubX, this.hubY, this.hubZ});
        tag.putIntArray("ids", new int[]{this.nextNode, this.nextEdge, this.nextAccess});
        ListTag ns = new ListTag();

        for (RoadNet.Node n : this.nodes) {
            ns.add(n.save());
        }

        tag.put("nodes", ns);
        ListTag es = new ListTag();

        for (RoadNet.Edge e : this.edges) {
            es.add(e.save());
        }

        tag.put("edges", es);
        ListTag ss = new ListTag();

        for (RoadNet.Sign s : this.signs) {
            ss.add(s.save());
        }

        tag.put("signs", ss);
        ListTag as = new ListTag();

        for (RoadNet.Access a : this.access) {
            as.add(a.save());
        }

        tag.put("access", as);
        tag.putLongArray("built", this.built.toLongArray());
        if (!this.old.isEmpty()) {
            ListTag os = new ListTag();

            for (RoadNet.Edge e : this.old) {
                os.add(e.save());
            }

            tag.put("old", os);
        }

        tag.putBoolean("zoned", this.zoned);
        ListTag zs = new ListTag();
        for (int[] z : this.zones) {
            zs.add(new IntArrayTag(z.clone()));
        }

        tag.put("zones", zs);
        return tag;
    }

    public byte[] encode() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(this.version);
        buf.writeBoolean(this.ready);
        buf.writeVarInt(this.nodes.size());

        for (RoadNet.Node n : this.nodes) {
            buf.writeVarInt(n.id);
            buf.writeByte(n.type);
            buf.writeUtf(n.name, 64);
            buf.writeInt(n.x);
            buf.writeInt(n.y);
            buf.writeInt(n.z);
            buf.writeBoolean(n.owner != null);
            if (n.owner != null) {
                buf.writeUUID(n.owner);
            }

            buf.writeInt(n.house);
            buf.writeInt(n.fx);
            buf.writeInt(n.fy);
            buf.writeInt(n.fz);
            buf.writeFloat(n.dir);
        }

        buf.writeVarInt(this.edges.size());

        for (RoadNet.Edge e : this.edges) {
            buf.writeVarInt(e.id);
            buf.writeVarInt(e.a);
            buf.writeVarInt(e.b);
            buf.writeByte(e.cls);
            int n = e.n();
            int m = n <= 2 ? n : (n - 1) / 2 + 1 + ((n - 1) % 2 == 0 ? 0 : 1);
            buf.writeVarInt(m);
            int written = 0;

            for (int i = 0; i < n; i += 2) {
                writePoint(buf, e, i);
                written++;
            }

            if ((n - 1) % 2 != 0) {
                writePoint(buf, e, n - 1);
                written++;
            }

            if (written != m) {
                throw new IllegalStateException("road encode");
            }
        }

        byte[] out = new byte[buf.readableBytes()];
        buf.readBytes(out);
        buf.release();
        return out;
    }

    private static void writePoint(FriendlyByteBuf buf, RoadNet.Edge e, int i) {
        buf.writeInt(Math.round(e.xs[i] * 4.0F));
        buf.writeInt(Math.round(e.zs[i] * 4.0F));
        buf.writeShort(e.ys[i]);
    }

    public static final class Access {
        public int id;
        public UUID owner;
        public int house;
        public String title = "";
        public RoadNet.Edge edge;
        public int joinEdge;
        public int joinAt;
        public long start;
        public long duration;
        public int built;
        public int price;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putIntArray("h", new int[]{this.id, this.house, this.joinEdge, this.joinAt, this.built, this.price});
            t.putString("owner", this.owner.toString());
            t.putString("title", this.title);
            t.putLong("start", this.start);
            t.putLong("dur", this.duration);
            // пока подъезд только проектируется, дороги ещё нет: раньше сохранение мира в этот миг падало
            if (this.edge != null) {
                t.put("edge", this.edge.save());
            }

            return t;
        }

        static RoadNet.Access load(CompoundTag t) {
            RoadNet.Access a = new RoadNet.Access();
            int[] h = t.getIntArray("h").orElse(new int[6]);
            a.id = h[0];
            a.house = h[1];
            a.joinEdge = h[2];
            a.joinAt = h[3];
            a.built = h[4];
            a.price = h[5];

            try {
                a.owner = UUID.fromString(t.getStringOr("owner", ""));
            } catch (IllegalArgumentException e) {
                a.owner = new UUID(0L, 0L);
            }

            a.title = t.getStringOr("title", "");
            a.start = t.getLongOr("start", 0L);
            a.duration = t.getLongOr("dur", 1L);
            a.edge = t.contains("edge") ? RoadNet.Edge.load(t.getCompoundOrEmpty("edge")) : null;
            return a;
        }
    }

    /** Поперечная линия: номер точки, где стоит, и куда смотрит вбок. */
    interface Ray {
        void at(int i, double x, double z, double nx, double nz);
    }

    public static final class Edge {
        public int id;
        public int a;
        public int b;
        public int cls;
        public float[] xs;
        public float[] zs;
        public short[] ys;
        public byte[] kind;

        public int n() {
            return this.xs.length;
        }

        public int width() {
            return RoadNet.WIDTH[this.cls];
        }

        public float length() {
            return Math.max(0, this.xs.length - 1);
        }

        public double top(int i) {
            return this.ys[Math.max(0, Math.min(this.ys.length - 1, i))] / 2.0;
        }

        public float[] dir(int i) {
            int a0 = Math.max(0, i - 2);
            int a1 = Math.min(this.xs.length - 1, i + 2);
            float dx = this.xs[a1] - this.xs[a0];
            float dz = this.zs[a1] - this.zs[a0];
            float l = (float)Math.sqrt(dx * dx + dz * dz);
            return l < 1.0E-4 ? new float[]{0.0F, 1.0F} : new float[]{dx / l, dz / l};
        }

        /**
         * Поперечные линии дороги через все её точки от i0 до last — на поворотах чаще, чтобы на внешней стороне между
         * ними не проскочила ни одна клетка (раньше там оставались дырки в асфальте и полосы нетронутого откоса).
         */
        void rays(int i0, int last, double reach, RoadNet.Ray ray) {
            for (int i = Math.max(0, i0); i <= last; i++) {
                float[] d = this.dir(i);
                ray.at(i, this.xs[i], this.zs[i], -d[1], d[0]);
                if (i + 1 > last) {
                    break;
                }

                float[] d2 = this.dir(i + 1);
                double turn = Math.acos(Math.max(-1.0, Math.min(1.0, d[0] * d2[0] + d[1] * d2[1])));
                double len = Math.hypot(this.xs[i + 1] - this.xs[i], this.zs[i + 1] - this.zs[i]);
                int parts = Math.max(2, Math.min(24, (int)Math.ceil((len + turn * reach) / 0.6)));
                for (int q = 1; q < parts; q++) {
                    double t = (double)q / parts;
                    double ax = d[0] + (d2[0] - d[0]) * t;
                    double az = d[1] + (d2[1] - d[1]) * t;
                    double l = Math.sqrt(ax * ax + az * az);
                    double px = this.xs[i] + (this.xs[i + 1] - this.xs[i]) * t;
                    double pz = this.zs[i] + (this.zs[i + 1] - this.zs[i]) * t;
                    if (l > 1.0E-3) {
                        ray.at(i, px, pz, -az / l, ax / l);
                    } else {
                        ray.at(i, px, pz, -d[1], d[0]);
                    }
                }
            }
        }

        RoadNet.Edge slice(int i0, int i1) {
            RoadNet.Edge e = new RoadNet.Edge();
            e.cls = this.cls;
            e.xs = Arrays.copyOfRange(this.xs, i0, i1 + 1);
            e.zs = Arrays.copyOfRange(this.zs, i0, i1 + 1);
            e.ys = Arrays.copyOfRange(this.ys, i0, i1 + 1);
            e.kind = Arrays.copyOfRange(this.kind, i0, i1 + 1);
            return e;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putIntArray("h", new int[]{this.id, this.a, this.b, this.cls});
            int n = this.xs.length;
            int[] px = new int[n];
            int[] pz = new int[n];
            int[] py = new int[n];

            for (int i = 0; i < n; i++) {
                px[i] = Math.round(this.xs[i] * 8.0F);
                pz[i] = Math.round(this.zs[i] * 8.0F);
                py[i] = this.ys[i];
            }

            t.putIntArray("x", px);
            t.putIntArray("z", pz);
            t.putIntArray("y", py);
            t.putByteArray("k", this.kind);
            return t;
        }

        static RoadNet.Edge load(CompoundTag t) {
            RoadNet.Edge e = new RoadNet.Edge();
            int[] h = t.getIntArray("h").orElse(new int[4]);
            e.id = h[0];
            e.a = h[1];
            e.b = h[2];
            e.cls = Math.max(0, Math.min(2, h[3]));
            int[] px = t.getIntArray("x").orElse(new int[0]);
            int[] pz = t.getIntArray("z").orElse(new int[0]);
            int[] py = t.getIntArray("y").orElse(new int[0]);
            int n = Math.min(px.length, Math.min(pz.length, py.length));
            e.xs = new float[n];
            e.zs = new float[n];
            e.ys = new short[n];

            for (int i = 0; i < n; i++) {
                e.xs[i] = px[i] / 8.0F;
                e.zs[i] = pz[i] / 8.0F;
                e.ys[i] = (short)py[i];
            }

            byte[] k = t.getByteArray("k").orElse(new byte[0]);
            e.kind = k.length == n ? k : new byte[n];
            return e;
        }
    }

    public static final class Node {
        public int id;
        public int type;
        public String name = "";
        public int x;
        public int y;
        public int z;
        public float dir;
        public int fx;
        public int fy;
        public int fz;
        public UUID owner;
        public int house;
        public int ofx = Integer.MIN_VALUE;
        public int ofy;
        public int ofz;

        public boolean moved() {
            return this.ofx != Integer.MIN_VALUE;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("id", this.id);
            t.putInt("type", this.type);
            t.putString("name", this.name);
            t.putIntArray("p", new int[]{this.x, this.y, this.z, this.fx, this.fy, this.fz, this.house});
            if (this.moved()) {
                t.putIntArray("o", new int[]{this.ofx, this.ofy, this.ofz});
            }

            t.putFloat("dir", this.dir);
            if (this.owner != null) {
                t.putString("owner", this.owner.toString());
            }

            return t;
        }

        static RoadNet.Node load(CompoundTag t) {
            RoadNet.Node n = new RoadNet.Node();
            n.id = t.getIntOr("id", 0);
            n.type = t.getIntOr("type", 8);
            // до 1.27 вокзал электричек назывался «Электростанция» — теперь в городе есть настоящая
            n.name = t.getStringOr("name", "").replace("Электростанция", "Вокзал электричек");
            int[] p = t.getIntArray("p").orElse(new int[7]);
            if (p.length >= 7) {
                n.x = p[0];
                n.y = p[1];
                n.z = p[2];
                n.fx = p[3];
                n.fy = p[4];
                n.fz = p[5];
                n.house = p[6];
            }

            n.dir = t.getFloatOr("dir", 0.0F);
            int[] was = t.getIntArray("o").orElse(new int[0]);
            if (was.length >= 3) {
                n.ofx = was[0];
                n.ofy = was[1];
                n.ofz = was[2];
            }

            String o = t.getStringOr("owner", "");

            try {
                n.owner = o.isEmpty() ? null : UUID.fromString(o);
            } catch (IllegalArgumentException e) {
                n.owner = null;
            }

            return n;
        }
    }

    public static final class Sign {
        public int kind;
        public int x;
        public int y;
        public int z;
        public float yaw;
        public String front = "";
        public String back = "";

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putIntArray("p", new int[]{this.kind, this.x, this.y, this.z});
            t.putFloat("yaw", this.yaw);
            t.putString("f", this.front);
            t.putString("b", this.back);
            return t;
        }

        static RoadNet.Sign load(CompoundTag t) {
            RoadNet.Sign s = new RoadNet.Sign();
            int[] p = t.getIntArray("p").orElse(new int[4]);
            s.kind = p[0];
            s.x = p[1];
            s.y = p[2];
            s.z = p[3];
            s.yaw = t.getFloatOr("yaw", 0.0F);
            s.front = t.getStringOr("f", "").replace("Электростанция", "Вокзал электричек");
            s.back = t.getStringOr("b", "").replace("Электростанция", "Вокзал электричек");
            return s;
        }
    }
}

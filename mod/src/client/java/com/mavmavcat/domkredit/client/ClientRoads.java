package com.mavmavcat.domkredit.client;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.FriendlyByteBuf;

@Environment(EnvType.CLIENT)
public final class ClientRoads {
    public static int version = -1;
    public static boolean ready;
    public static final List<ClientRoads.Node> NODES = new ArrayList<>();
    public static final List<ClientRoads.Edge> EDGES = new ArrayList<>();
    private static final Map<Integer, ClientRoads.Node> NODE_BY_ID = new HashMap<>();
    private static final Map<Integer, ClientRoads.Edge> EDGE_BY_ID = new HashMap<>();

    private ClientRoads() {
    }

    public static ClientRoads.Node node(int id) {
        return NODE_BY_ID.get(id);
    }

    public static ClientRoads.Edge edge(int id) {
        return EDGE_BY_ID.get(id);
    }

    public static List<ClientRoads.Edge> edgesOf(int node) {
        List<ClientRoads.Edge> out = new ArrayList<>();

        for (ClientRoads.Edge e : EDGES) {
            if (e.a == node || e.b == node) {
                out.add(e);
            }
        }

        return out;
    }

    public static void reset() {
        version = -1;
        ready = false;
        NODES.clear();
        EDGES.clear();
        NODE_BY_ID.clear();
        EDGE_BY_ID.clear();
    }

    public static void accept(byte[] data) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));

        try {
            List<ClientRoads.Node> nodes = new ArrayList<>();
            List<ClientRoads.Edge> edges = new ArrayList<>();
            int ver = buf.readVarInt();
            boolean rdy = buf.readBoolean();
            int nn = buf.readVarInt();

            for (int i = 0; i < nn; i++) {
                ClientRoads.Node n = new ClientRoads.Node();
                n.id = buf.readVarInt();
                n.type = buf.readByte();
                n.name = buf.readUtf(64);
                n.x = buf.readInt();
                n.y = buf.readInt();
                n.z = buf.readInt();
                if (buf.readBoolean()) {
                    n.owner = buf.readUUID();
                }

                n.house = buf.readInt();
                n.fx = buf.readInt();
                n.fy = buf.readInt();
                n.fz = buf.readInt();
                n.dir = buf.readFloat();
                nodes.add(n);
            }

            int ne = buf.readVarInt();

            for (int i = 0; i < ne; i++) {
                ClientRoads.Edge e = new ClientRoads.Edge();
                e.id = buf.readVarInt();
                e.a = buf.readVarInt();
                e.b = buf.readVarInt();
                e.cls = buf.readByte();
                int m = buf.readVarInt();
                e.x = new float[m];
                e.z = new float[m];
                e.y = new float[m];
                e.cum = new float[m];
                e.minX = Float.MAX_VALUE;
                e.minZ = Float.MAX_VALUE;
                e.maxX = -Float.MAX_VALUE;
                e.maxZ = -Float.MAX_VALUE;

                for (int k = 0; k < m; k++) {
                    e.x[k] = buf.readInt() / 4.0F;
                    e.z[k] = buf.readInt() / 4.0F;
                    e.y[k] = buf.readShort() / 2.0F;
                    if (k > 0) {
                        e.cum[k] = e.cum[k - 1] + (float)Math.hypot(e.x[k] - e.x[k - 1], e.z[k] - e.z[k - 1]);
                    }

                    e.minX = Math.min(e.minX, e.x[k]);
                    e.minZ = Math.min(e.minZ, e.z[k]);
                    e.maxX = Math.max(e.maxX, e.x[k]);
                    e.maxZ = Math.max(e.maxZ, e.z[k]);
                }

                edges.add(e);
            }

            NODES.clear();
            NODES.addAll(nodes);
            EDGES.clear();
            EDGES.addAll(edges);
            NODE_BY_ID.clear();

            for (ClientRoads.Node n : nodes) {
                NODE_BY_ID.put(n.id, n);
            }

            EDGE_BY_ID.clear();

            for (ClientRoads.Edge e : edges) {
                EDGE_BY_ID.put(e.id, e);
            }

            version = ver;
            ready = rdy;
        } catch (RuntimeException var15) {
        } finally {
            buf.release();
        }
    }

    @Environment(EnvType.CLIENT)
    public static final class Edge {
        public int id;
        public int a;
        public int b;
        public int cls;
        public float[] x;
        public float[] z;
        public float[] y;
        public float[] cum;
        public float minX;
        public float minZ;
        public float maxX;
        public float maxZ;

        public float length() {
            return this.cum[this.cum.length - 1];
        }

        public int n() {
            return this.x.length;
        }
    }

    @Environment(EnvType.CLIENT)
    public static final class Node {
        public int id;
        public int type;
        public String name;
        public int x;
        public int y;
        public int z;
        public UUID owner;
        public int house;
        public int fx;
        public int fy;
        public int fz;
        public float dir;
    }
}

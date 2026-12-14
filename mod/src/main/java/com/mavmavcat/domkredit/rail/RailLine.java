package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.metro.MetroLine;
import io.netty.buffer.Unpooled;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;

public final class RailLine {
    public static final double CAR_LEN = 16.0;
    public static final double CAR_GAP = 0.8;
    public static final double BOGIE = 5.6;
    public final RailRoute route;
    public final int cars;
    public final Map<Long, RailRun> runs = new HashMap<>();

    public RailLine(RailRoute route, int cars) {
        this.route = route;
        this.cars = Math.max(2, Math.min(8, cars));
    }

    public static long key(int dir, int id) {
        return (long)dir << 32 | id & 4294967295L;
    }

    public RailRun run(int dir, int id) {
        return this.runs.get(key(dir, id));
    }

    public double trainLen() {
        return this.cars * 16.0 + (this.cars - 1) * 0.8;
    }

    public double headD(int dir, int i) {
        RailRoute.Stop st = this.route.stops(dir)[i];
        return this.route.stopD(dir, st) + this.trainLen() / 2.0;
    }

    public double[] stopD(int dir) {
        double[] r = new double[this.route.stops.length];

        for (int i = 0; i < r.length; i++) {
            r[i] = this.headD(dir, i);
        }

        return r;
    }

    public double[] dwell(int dir, RailConfig c) {
        RailRoute.Stop[] st = this.route.stops(dir);
        double[] r = new double[st.length];

        for (int i = 0; i < st.length; i++) {
            if (i == st.length - 1) {
                r[i] = c.terminalDwell;
            } else if (st[i].kind() == 2) {
                r[i] = Double.MAX_VALUE;
            } else {
                r[i] = c.dwell;
            }
        }

        return r;
    }

    public double[] legVmax(int dir, RailConfig c) {
        RailRoute.Stop[] st = this.route.stops(dir);
        int border = -1;

        for (int i = 0; i < st.length; i++) {
            if (st[i].kind() == 2) {
                border = i;
            }
        }

        double[] v = new double[st.length];

        for (int i = 0; i < st.length; i++) {
            boolean foreign = border >= 0 && (dir == 0 ? i > border : i <= border);
            v[i] = foreign ? c.vmaxForeign : c.vmax;
        }

        return v;
    }

    public static double carCenter(double head, int car) {
        return head - 8.0 - car * 16.8;
    }

    public MetroLine.Pose pose(int dir, int id, int car, double t) {
        RailRun r = this.run(dir, id);
        double head = r == null ? this.trainLen() : r.d(t);
        return this.poseAt(dir, carCenter(head, car));
    }

    public MetroLine.Pose poseAt(int dir, double center) {
        double[] f = this.route.track(dir, center + 5.6);
        double[] b = this.route.track(dir, center - 5.6);
        double dx = f[0] - b[0];
        double dz = f[2] - b[2];
        double h = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float)(-Math.toDegrees(Math.atan2(f[1] - b[1], Math.max(1.0E-6, h))));
        return new MetroLine.Pose((f[0] + b[0]) / 2.0, (f[1] + b[1]) / 2.0, (f[2] + b[2]) / 2.0, yaw, pitch);
    }

    public int nextStop(RailRun r, double t) {
        double d = r.d(t);
        int at = r.stop(t);
        double[] sd = this.stopD(r.dir);

        for (int i = 0; i < sd.length; i++) {
            if ((!r.express || this.route.stops(r.dir)[i].kind() != 1) && sd[i] > d + 0.5 && i != at) {
                return i;
            }
        }

        return -1;
    }

    public static byte[] encodeRuns(Collection<RailRun> list) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(list.size());

        for (RailRun r : list) {
            r.write(buf);
        }

        byte[] out = new byte[buf.readableBytes()];
        buf.readBytes(out);
        return out;
    }

    public void decodeRuns(byte[] data) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        this.runs.clear();
        int n = buf.readVarInt();

        for (int i = 0; i < n; i++) {
            RailRun r = RailRun.read(buf);
            this.runs.put(key(r.dir, r.id), r);
        }
    }
}

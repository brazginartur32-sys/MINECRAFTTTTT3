package com.mavmavcat.domkredit.rail;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

public final class RailRoute {
    public static final double TRACK = 2.5;
    public static final int TERMINAL = 0;
    public static final int PLATFORM = 1;
    public static final int BORDER = 2;
    public final int n;
    public final double[] x;
    public final double[] z;
    public final double[] y;
    public final double length;
    public final RailRoute.Stop[] stops;
    public final int river;
    public final int riverWidth;
    public final int forestFrom;
    public final int forestTo;
    public final int gorge;
    public final int gorgeWidth;
    public final int tunnelFrom;
    public final int tunnelTo;
    public final int corridor;

    public RailRoute(
        double[] x,
        double[] z,
        double[] y,
        RailRoute.Stop[] stops,
        int river,
        int riverWidth,
        int forestFrom,
        int forestTo,
        int gorge,
        int gorgeWidth,
        int tunnelFrom,
        int tunnelTo,
        int corridor
    ) {
        this.n = x.length;
        this.x = x;
        this.z = z;
        this.y = y;
        this.length = this.n - 1;
        this.stops = stops;
        this.river = river;
        this.riverWidth = riverWidth;
        this.forestFrom = forestFrom;
        this.forestTo = forestTo;
        this.gorge = gorge;
        this.gorgeWidth = gorgeWidth;
        this.tunnelFrom = tunnelFrom;
        this.tunnelTo = tunnelTo;
        this.corridor = corridor;
    }

    public double[] at(double s) {
        s = Math.max(0.0, Math.min(this.length, s));
        int k = Math.min(this.n - 2, (int)Math.floor(s));
        double f = s - k;
        return new double[]{
            this.x[k] + (this.x[k + 1] - this.x[k]) * f, this.y[k] + (this.y[k + 1] - this.y[k]) * f, this.z[k] + (this.z[k + 1] - this.z[k]) * f
        };
    }

    public double[] dir(double s) {
        int k = Math.max(0, Math.min(this.n - 2, (int)Math.floor(s)));
        double dx = this.x[k + 1] - this.x[k];
        double dz = this.z[k + 1] - this.z[k];
        double l = Math.sqrt(dx * dx + dz * dz);
        return new double[]{dx / l, dz / l};
    }

    public double[] track(int dir, double d) {
        double s = dir == 0 ? d : this.length - d;
        double[] p = this.at(s);
        double[] f = this.dir(s);
        double off = dir == 0 ? 2.5 : -2.5;
        return new double[]{p[0] - f[1] * off, p[1], p[2] + f[0] * off};
    }

    public double stopD(int dir, RailRoute.Stop st) {
        return dir == 0 ? st.s() : this.length - st.s();
    }

    public RailRoute.Stop[] stops(int dir) {
        if (dir == 0) {
            return this.stops;
        }

        RailRoute.Stop[] r = new RailRoute.Stop[this.stops.length];

        for (int i = 0; i < this.stops.length; i++) {
            r[i] = this.stops[this.stops.length - 1 - i];
        }

        return r;
    }

    public int nearest(double px, double pz, int hint, int window) {
        int lo = hint < 0 ? 0 : Math.max(0, hint - window);
        int hi = hint < 0 ? this.n - 1 : Math.min(this.n - 1, hint + window);
        int step = hint < 0 ? 4 : 1;
        int best = lo;
        double bd = Double.MAX_VALUE;

        for (int k = lo; k <= hi; k += step) {
            double d = (this.x[k] - px) * (this.x[k] - px) + (this.z[k] - pz) * (this.z[k] - pz);
            if (d < bd) {
                bd = d;
                best = k;
            }
        }

        return step > 1 ? this.nearest(px, pz, best, step) : best;
    }

    public byte[] encode() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(this.n);
        buf.writeDouble(this.x[0]);
        buf.writeDouble(this.z[0]);
        buf.writeDouble(this.y[0]);

        for (int k = 1; k < this.n; k++) {
            buf.writeShort((int)Math.round((this.x[k] - this.x[k - 1]) * 1000.0));
            buf.writeShort((int)Math.round((this.z[k] - this.z[k - 1]) * 1000.0));
            buf.writeShort((int)Math.round((this.y[k] - this.y[k - 1]) * 1000.0));
        }

        buf.writeVarInt(this.stops.length);

        for (RailRoute.Stop st : this.stops) {
            buf.writeUtf(st.name());
            buf.writeDouble(st.s());
            buf.writeVarInt(st.kind());
        }

        for (int v : new int[]{
            this.river, this.riverWidth, this.forestFrom, this.forestTo, this.gorge, this.gorgeWidth, this.tunnelFrom, this.tunnelTo, this.corridor
        }) {
            buf.writeVarInt(v);
        }

        byte[] out = new byte[buf.readableBytes()];
        buf.readBytes(out);
        return out;
    }

    public static RailRoute decode(byte[] data) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        int n = buf.readVarInt();
        double[] x = new double[n];
        double[] z = new double[n];
        double[] y = new double[n];
        long ix = Math.round(buf.readDouble() * 1000.0);
        long iz = Math.round(buf.readDouble() * 1000.0);
        long iy = Math.round(buf.readDouble() * 1000.0);
        x[0] = ix / 1000.0;
        z[0] = iz / 1000.0;
        y[0] = iy / 1000.0;

        for (int k = 1; k < n; k++) {
            ix += buf.readShort();
            iz += buf.readShort();
            iy += buf.readShort();
            x[k] = ix / 1000.0;
            z[k] = iz / 1000.0;
            y[k] = iy / 1000.0;
        }

        RailRoute.Stop[] stops = new RailRoute.Stop[buf.readVarInt()];

        for (int i = 0; i < stops.length; i++) {
            stops[i] = new RailRoute.Stop(buf.readUtf(), buf.readDouble(), buf.readVarInt());
        }

        int[] v = new int[9];

        for (int i = 0; i < v.length; i++) {
            v[i] = buf.readVarInt();
        }

        return new RailRoute(x, z, y, stops, v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8]);
    }

    public RailRoute quantized() {
        return decode(this.encode());
    }

    public record Stop(String name, double s, int kind) {
    }
}

package com.mavmavcat.domkredit.war;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/**
 * Один полёт: откуда, куда, когда пуск и когда попадание. Положение считается по формуле от времени — поэтому сервер ничего не
 * «двигает», а у игрока ракета летит плавно, даже если сервер подтормаживает.
 */
public final class Flight {
    public int id;
    public Kind kind = Kind.SHAHED;
    public double x0;
    public double y0;
    public double z0;
    public double x1;
    public double y1;
    public double z1;
    /** Время мира (getGameTime): пуск и попадание. */
    public long t0;
    public long t1;
    /** Когда собьют (время мира); 0 — долетит. */
    public long down;
    /** Насколько силён заряд: 1 — обычный, меньше 0.4 — муляж или не разорвалось. */
    public float power = 1.0F;

    /** Радиус дыры с учётом заряда. */
    public double crater() {
        return this.kind.crater * this.power;
    }

    public boolean dud() {
        return this.power < 0.4F;
    }

    public double length() {
        return Math.hypot(this.x1 - this.x0, this.z1 - this.z0);
    }

    /** Сколько тактов летит от точки пуска. */
    public static long duration(Kind k, double length) {
        return Math.max(20L, Math.round(length / k.speed));
    }

    public boolean flying(double t) {
        return t >= this.t0 && t < (this.down > 0L ? Math.min(this.down, this.t1) : this.t1);
    }

    /** Где находится в момент t (в тактах, с долями). */
    public Vec3 at(double t) {
        double u = Math.max(0.0, Math.min(1.0, (t - this.t0) / Math.max(1.0, this.t1 - this.t0)));
        double len = Math.max(1.0, this.length());
        double dx = (this.x1 - this.x0) / len;
        double dz = (this.z1 - this.z0) / len;
        double s = u * len;
        double left = len - s;
        double y;
        double side = 0.0;
        switch (this.kind) {
            case SHAHED: {
                // высоко и ровно, у цели сваливается в пике
                double dive = Math.min(len * 0.45, 46.0);
                double h = this.y0 - this.y1;
                y = left > dive ? this.y0 + Math.sin(s * 0.045) * 0.9 : this.y1 + h * (1.0 - Math.pow(1.0 - left / dive, 1.6));
                side = Math.sin(s * 0.021 + this.id) * 1.6 * Math.min(1.0, left / 60.0);
                break;
            }
            case JET: {
                double dive = Math.min(len * 0.45, 70.0);
                double h = this.y0 - this.y1;
                y = left > dive ? this.y0 : this.y1 + h * (1.0 - Math.pow(1.0 - left / dive, 1.7));
                break;
            }
            case CRUISE: {
                // над самыми крышами, перед целью — горка и удар сверху
                double h = this.y0 - this.y1;
                double pop = Math.min(len * 0.4, 90.0);
                if (left > pop) {
                    y = this.y0 + Math.sin(s * 0.03) * 1.5;
                } else {
                    double q = 1.0 - left / pop;
                    y = q < 0.45 ? this.y0 + Math.sin(q / 0.45 * Math.PI / 2.0) * 16.0 : this.y1 + (h + 16.0) * (1.0 - Math.pow((q - 0.45) / 0.55, 1.5));
                }

                side = Math.sin(s * 0.012 + this.id * 2) * 7.0 * Math.min(1.0, left / 160.0);
                break;
            }
            case GLIDE: {
                double q = 1.0 - left / len;
                y = this.y0 + (this.y1 - this.y0) * (q * 0.72 + 0.28 * q * q * q);
                break;
            }
            case BALLISTIC:
            case CLUSTER: {
                // дуга из-за горизонта: чем ближе к цели, тем круче
                double q = left / len;
                y = this.y1 + (this.y0 - this.y1) * (1.0 - Math.pow(1.0 - Math.min(1.0, q * 1.35), 2.2)) ;
                break;
            }
            default:
                y = this.y0 + (this.y1 - this.y0) * u;
        }

        return new Vec3(this.x0 + dx * s - dz * side, y, this.z0 + dz * s + dx * side);
    }

    /** Куда смотрит нос. */
    public Vec3 heading(double t) {
        Vec3 d = this.at(Math.min(this.t1, t + 0.5)).subtract(this.at(Math.min(this.t1, t + 0.5) - 1.0));
        return d.lengthSqr() < 1.0E-6 ? new Vec3(0.0, -1.0, 0.0) : d.normalize();
    }

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.id);
        buf.writeByte(this.kind.ordinal());
        buf.writeFloat((float)this.x0);
        buf.writeFloat((float)this.y0);
        buf.writeFloat((float)this.z0);
        buf.writeFloat((float)this.x1);
        buf.writeFloat((float)this.y1);
        buf.writeFloat((float)this.z1);
        buf.writeLong(this.t0);
        buf.writeLong(this.t1);
        buf.writeLong(this.down);
        buf.writeFloat(this.power);
    }

    public static Flight read(RegistryFriendlyByteBuf buf) {
        Flight f = new Flight();
        f.id = buf.readVarInt();
        f.kind = Kind.of(buf.readByte());
        f.x0 = buf.readFloat();
        f.y0 = buf.readFloat();
        f.z0 = buf.readFloat();
        f.x1 = buf.readFloat();
        f.y1 = buf.readFloat();
        f.z1 = buf.readFloat();
        f.t0 = buf.readLong();
        f.t1 = buf.readLong();
        f.down = buf.readLong();
        f.power = buf.readFloat();
        return f;
    }
}

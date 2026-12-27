package com.mavmavcat.domkredit.grid;

import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadPlaces;
import com.mavmavcat.domkredit.road.RoadTerrain;
import com.mavmavcat.domkredit.road.Zones;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.ChunkPos;

/**
 * Где встанет электростанция и как пойдут линии. Считается в фоне по рельефу: дороги, метро, электричка, деревни и дома игрока
 * обходятся стороной. Линии идут вдоль дорог (в 11–17 блоках от оси) и все сходятся к станции.
 */
final class GridPlanner {
    /** Место под станцию: угол, высота, поворот, оценка. */
    record Site(int x, int y, int z, int turn, double cost) {
    }

    private final RoadNet net;
    private final RoadTerrain terrain;
    private final List<int[]> houses;
    private final MetroLine metro;
    private final int sea;
    private final Long2ObjectOpenHashMap<List<float[]>> roads = new Long2ObjectOpenHashMap<>();

    GridPlanner(RoadNet net, RoadTerrain terrain, List<int[]> houses, int sea) {
        this.net = net;
        this.terrain = terrain;
        this.houses = houses;
        this.metro = MetroService.line();
        this.sea = sea;
        for (RoadNet.Edge e : net.edges) {
            for (int i = 0; i < e.n(); i++) {
                this.roads.computeIfAbsent(ChunkPos.asLong((int)Math.floor(e.xs[i]) >> 4, (int)Math.floor(e.zs[i]) >> 4), k -> new ArrayList<>())
                    .add(new float[]{e.xs[i], e.zs[i], e.width() / 2.0F, e.ys[i] / 2.0F});
            }
        }
    }

    /** Расстояние до ближайшего полотна (до 32 блоков, дальше — 99). */
    private double road(double x, double z) {
        double best = 99.0;
        int cx = (int)Math.floor(x) >> 4;
        int cz = (int)Math.floor(z) >> 4;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                List<float[]> l = this.roads.get(ChunkPos.asLong(cx + dx, cz + dz));
                if (l != null) {
                    for (float[] q : l) {
                        best = Math.min(best, Math.hypot(q[0] - x, q[1] - z) - q[2]);
                    }
                }
            }
        }

        return best;
    }

    /** Коробка (с запасом) свободна от всего, что уже спроектировано или построено. */
    private boolean free(int x0, int z0, int x1, int z1, int road, int margin) {
        for (int x = x0; x <= x1 + 7; x += 8) {
            for (int z = z0; z <= z1 + 7; z += 8) {
                int qx = Math.min(x, x1);
                int qz = Math.min(z, z1);
                if (this.road(qx, qz) < road || RailService.near(qx, qz)) {
                    return false;
                }
            }
        }

        for (int[] v : Zones.active()) {
            if (x1 >= v[0] - margin && x0 <= v[2] + margin && z1 >= v[1] - margin && z0 <= v[3] + margin) {
                return false;
            }
        }

        for (int[] v : this.houses) {
            if (x1 >= v[0] - margin && x0 <= v[2] + margin && z1 >= v[1] - margin && z0 <= v[3] + margin) {
                return false;
            }
        }

        for (RoadNet.Node n : this.net.nodes) {
            int[] v = RoadPlaces.bounds(this.net, n);
            if (v != null && x1 >= v[0] - 2 && x0 <= v[2] + 2 && z1 >= v[1] - 2 && z0 <= v[3] + 2) {
                return false;
            }
        }

        if (this.metro != null) {
            for (MetroLine.Station s : this.metro.stations) {
                // вестибюль и лестница станции — в пределах 30 блоков от её середины
                if (x1 >= s.px - 26 && x0 <= s.px + 26 && z1 >= s.pz - 26 && z0 <= s.pz + 26) {
                    return false;
                }
            }
        }

        return true;
    }

    /** Площадки для станции от лучшей к худшей. */
    List<Site> sites() {
        List<int[]> tries = new ArrayList<>();
        for (int r = 110; r <= 420; r += 18) {
            int n = Math.max(16, (int)(r * Math.PI * 2.0 / 26.0));
            for (int k = 0; k < n; k++) {
                double a = Math.PI * 2.0 * k / n;
                int cx = this.net.hubX + (int)Math.round(Math.cos(a) * r);
                int cz = this.net.hubZ + (int)Math.round(Math.sin(a) * r);
                // фасад смотрит на город
                double dx = this.net.hubX - cx;
                double dz = this.net.hubZ - cz;
                int turn = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? 1 : 3) : (dz > 0 ? 2 : 0);
                tries.add(new int[]{cx, cz, turn, r});
            }
        }

        Site[] out = new Site[tries.size()];
        RoadTerrain.parallel(tries.size(), i -> {
            int[] q = tries.get(i);
            int w = q[2] % 2 == 0 ? PowerStation.W : PowerStation.D;
            int d = q[2] % 2 == 0 ? PowerStation.D : PowerStation.W;
            int x0 = q[0] - w / 2;
            int z0 = q[1] - d / 2;
            if (!this.free(x0 - 6, z0 - 6, x0 + w + 6, z0 + d + 6, 10, 10)) {
                return;
            }

            int[] h = new int[49];
            int wet = 0;
            for (int k = 0; k < 49; k++) {
                int x = x0 + (w - 1) * (k % 7) / 6;
                int z = z0 + (d - 1) * (k / 7) / 6;
                h[k] = this.terrain.surface(x, z);
                wet += this.terrain.depth(x, z) > 0 || h[k] < this.sea ? 1 : 0;
            }

            if (wet > 4) {
                return;
            }

            java.util.Arrays.sort(h);
            int y = Math.max(this.sea, h[24]);
            double rough = 0.0;
            for (int v : h) {
                rough += Math.abs(v - y);
            }

            rough /= 49.0;
            int span = h[46] - h[2];
            if (span > 26) {
                return;
            }

            out[i] = new Site(x0, y, z0, q[2], rough * 26.0 + span * 6.0 + Math.abs(q[3] - 170) * 0.55 + wet * 12.0);
        });
        List<Site> list = new ArrayList<>();
        for (Site s : out) {
            if (s != null) {
                list.add(s);
            }
        }

        list.sort(Comparator.comparingDouble(Site::cost));
        return list;
    }

    private GridData.Pole pole(int x, int z, int y, boolean alongX, boolean wide, int parent) {
        GridData.Pole p = new GridData.Pole();
        p.x = x;
        p.y = y;
        p.z = z;
        p.alongX = alongX;
        p.wide = wide;
        p.parent = parent;
        return p;
    }

    private boolean spot(int x, int z, GridData site) {
        if (site.station && x >= site.x - 4 && x <= site.x + site.sizeX() + 4 && z >= site.z - 4 && z <= site.z + site.sizeZ() + 4) {
            return false;
        }

        return this.road(x, z) >= 5.5 && this.terrain.depth(x, z) <= 0 && this.free(x - 2, z - 2, x + 2, z + 2, 5, 3);
    }

    /** Линии: магистраль от портала станции до ближайшей дороги, дальше — вдоль дорог во все стороны. */
    void lines(GridData d) {
        d.poles.clear();
        int gx = d.wx(PowerStation.GATE_X, PowerStation.GATE_Z);
        int gz = d.wz(PowerStation.GATE_X, PowerStation.GATE_Z);
        GridData.Pole gate = this.pole(gx, gz, d.y + PowerStation.GATE_Y, d.turn % 2 == 0, true, -1);
        gate.built = false;
        d.poles.add(gate);
        // ближайшая к станции точка дороги, у которой обе развилки не за морем
        RoadNet.Edge from = null;
        int at = 0;
        double best = Double.MAX_VALUE;
        for (RoadNet.Edge e : this.net.edges) {
            if (!this.town(e)) {
                continue;
            }

            for (int i = 0; i < e.n(); i += 6) {
                double q = Math.hypot(e.xs[i] - gx, e.zs[i] - gz) + (e.kind[i] == 0 ? 0.0 : 200.0) + Math.hypot(e.xs[i] - this.net.hubX, e.zs[i] - this.net.hubZ) * 0.25;
                if (q < best) {
                    best = q;
                    from = e;
                    at = i;
                }
            }
        }

        if (from == null) {
            return;
        }

        // магистраль: широкие опоры через 40–46 блоков по прямой
        double tx = from.xs[at];
        double tz = from.zs[at];
        double len = Math.hypot(tx - gx, tz - gz);
        int n = Math.max(1, (int)Math.round((len - 14.0) / 42.0));
        int last = 0;
        for (int k = 1; k <= n; k++) {
            double f = (len - 14.0) * k / n / len;
            for (int s : new int[]{0, 5, -5, 10, -10, 15, -15, 21, -21, 27, -27, 33, -33}) {
                double nx = -(tz - gz) / len;
                double nz = (tx - gx) / len;
                int x = (int)Math.floor(gx + (tx - gx) * f + nx * s);
                int z = (int)Math.floor(gz + (tz - gz) * f + nz * s);
                if (this.spot(x, z, d) && lone(d, x, z)) {
                    GridData.Pole p = this.pole(x, z, this.terrain.surface(x, z) + 16, Math.abs(tz - gz) > Math.abs(tx - gx), true, last);
                    d.poles.add(p);
                    last = d.poles.size() - 1;
                    break;
                }
            }
        }

        Set<Integer> seen = new HashSet<>();
        seen.add(from.id);
        List<int[]> open = new ArrayList<>();
        int a = this.along(d, from, at, -1, last);
        int b = this.along(d, from, at, 1, last);
        if (a >= 0) {
            open.add(new int[]{from.a, a});
        }

        if (b >= 0) {
            open.add(new int[]{from.b, b});
        }

        while (!open.isEmpty() && d.poles.size() < 260) {
            int[] q = open.remove(0);
            for (RoadNet.Edge e : this.net.edges) {
                if (seen.contains(e.id) || e.a != q[0] && e.b != q[0] || !this.town(e)) {
                    continue;
                }

                seen.add(e.id);
                boolean fwd = e.a == q[0];
                int end = this.along(d, e, fwd ? 0 : e.n() - 1, fwd ? 1 : -1, q[1]);
                if (end >= 0) {
                    open.add(new int[]{fwd ? e.b : e.a, end});
                }
            }
        }
    }

    /** Дорога в черте Кредитограда: рядом с посёлком, не трасса к границе. */
    private boolean town(RoadNet.Edge e) {
        if (e.cls > 1) {
            return false;
        }

        int far = 0;
        for (int i = 0; i < e.n(); i += 8) {
            far += Math.hypot(e.xs[i] - this.net.hubX, e.zs[i] - this.net.hubZ) > 1500.0 ? 1 : 0;
        }

        return far == 0;
    }

    /** Рядом нет другой опоры: у дорог, идущих бок о бок, траверсы не сцепляются. */
    private static boolean lone(GridData d, int x, int z) {
        for (GridData.Pole p : d.poles) {
            if (Math.hypot(p.x - x, p.z - z) < 12.0) {
                return false;
            }
        }

        return true;
    }

    /** Длиннее провод не тянут: GridService.wire дальше 150 блоков опоры не соединяет, а опора ещё может сдвинуться. */
    private static final double SPAN = 135.0;

    /** Опоры вдоль дороги от точки at в сторону step; возвращает последнюю опору, −1 — провод сюда не дотянуть. */
    private int along(GridData d, RoadNet.Edge e, int at, int step, int parent) {
        int last = parent;
        int side = 0;
        int i = at + step * 8;
        while (i >= 6 && i < e.n() - 6 && d.poles.size() < 260) {
            GridData.Pole prev = d.poles.get(last);
            boolean put = false;
            // мост, скалы или тоннель тянутся долго — ищем место шире, в том числе прямо на горе над тоннелем
            boolean wide = Math.hypot(prev.x - e.xs[i], prev.z - e.zs[i]) > 55.0;
            if (e.kind[i] != 2 || wide) {
                float[] dir = e.dir(i);
                for (int t = 0; t < (wide ? 28 : 8) && !put; t++) {
                    int sd = (t % 2 == 0 ? 1 : -1) * (side == 0 ? 1 : side);
                    double off = (e.width() / 2.0 + 8.0 + t / 2 * 2) * sd;
                    int x = (int)Math.floor(e.xs[i] - dir[1] * off);
                    int z = (int)Math.floor(e.zs[i] + dir[0] * off);
                    double gap = Math.hypot(prev.x - x, prev.z - z);
                    if (gap < 18.0 || gap > SPAN || !this.spot(x, z, d) || !lone(d, x, z)) {
                        continue;
                    }

                    int ground = this.terrain.surface(x, z);
                    int y = (e.kind[i] == 2 || t >= 8 ? ground : Math.max(ground, (int)Math.floor(e.top(i)))) + 9;
                    d.poles.add(this.pole(x, z, y, Math.abs(dir[1]) > Math.abs(dir[0]), false, last));
                    last = d.poles.size() - 1;
                    side = sd;
                    put = true;
                }
            }

            GridData.Pole q = d.poles.get(last);
            if (!put && Math.hypot(q.x - e.xs[i], q.z - e.zs[i]) > SPAN + 40.0) {
                // море или пропасть — линия кончается здесь
                return last == parent ? -1 : last;
            }

            i += step * (put ? 30 : 5);
        }

        // дорога кончилась раньше, чем до неё дотянулись: от её конца вести дальше нечего
        return last == parent && Math.hypot(d.poles.get(last).x - e.xs[step > 0 ? e.n() - 1 : 0], d.poles.get(last).z - e.zs[step > 0 ? e.n() - 1 : 0]) > SPAN ? -1 : last;
    }
}

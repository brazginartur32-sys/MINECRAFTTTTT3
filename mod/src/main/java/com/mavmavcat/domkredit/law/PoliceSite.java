package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.grid.GridData;
import com.mavmavcat.domkredit.grid.Plot;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadBuilder;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.Zones;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;

/**
 * Где встанет участок: округа площадки «Полиция» осматривается по настоящим блокам, поэтому в старом мире он не ляжет ни на дорогу,
 * ни на чужую постройку. Старую будку (если игрок её не перестроил) участок может занять.
 */
final class PoliceSite {
    static final int R = 36;
    private static final int SIDE = R * 2 + 1;
    private static final int SKIRT = 4;
    /** Из чего построена будка: чужой блок внутри неё — значит, игрок её обжил, и трогать нельзя. */
    private static final List<Block> HUT = List.of(
        Blocks.POLISHED_ANDESITE, Blocks.SMOOTH_STONE, Blocks.SPRUCE_PLANKS, Blocks.BLUE_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.GLASS_PANE, Blocks.OAK_DOOR,
        Blocks.SPRUCE_SLAB, Blocks.SPRUCE_STAIRS, Blocks.BARREL, Blocks.BOOKSHELF, Blocks.SPRUCE_FENCE, Blocks.STONE_BRICKS, Blocks.BLUE_WOOL, Blocks.WHITE_WOOL,
        Blocks.FLOWERING_AZALEA, Blocks.SMOOTH_STONE_SLAB, Blocks.OXEYE_DAISY, Blocks.RED_TULIP
    );
    final ServerLevel level;
    final RoadNet.Node n;
    final int x0;
    final int z0;
    final int[] ground = new int[SIDE * SIDE];
    /** 0 — природа, 1 — будка, 2 — занято, 3 — вода. */
    final byte[] kind = new byte[SIDE * SIDE];

    PoliceSite(ServerLevel level, RoadNet.Node n) {
        this.level = level;
        this.n = n;
        this.x0 = n.x - R;
        this.z0 = n.z - R;
    }

    private boolean hutBox(int x, int z) {
        return Math.abs(x - this.n.fx) <= 5 && Math.abs(z - this.n.fz) <= 5;
    }

    private void scan() {
        MutableBlockPos m = new MutableBlockPos();
        boolean lived = false;
        for (int i = 0; i < SIDE * SIDE; i++) {
            int x = this.x0 + i % SIDE;
            int z = this.z0 + i / SIDE;
            int top = this.level.getHeight(Types.WORLD_SURFACE, x, z);
            int g = this.level.getHeight(Types.OCEAN_FLOOR, x, z);
            boolean hut = this.hutBox(x, z);
            boolean wet = false;
            boolean alien = false;
            boolean mine = false;
            // вглубь — на весь подвал: под участком укрытие
            for (int q = Math.min(g, this.n.fy) + PoliceStation.LOW - 3; q <= top; q++) {
                BlockState s = this.level.getBlockState(m.set(x, q, z));
                if (RoadBuilder.natural(s) || s.is(Blocks.MOSS_BLOCK)) {
                    wet |= !s.getFluidState().isEmpty() && q >= g - 1;
                } else if (hut && HUT.contains(s.getBlock())) {
                    mine = true;
                } else {
                    alien = true;
                }
            }

            // до земли: крыша дерева — не земля
            int e = g;
            while (e > this.n.fy - 30 && (RoadBuilder.vegetation(this.level.getBlockState(m.set(x, e, z))) || this.level.getBlockState(m).isAir())) {
                e--;
            }

            this.ground[i] = mine ? this.n.fy - 1 : e;
            this.kind[i] = (byte)(alien ? 2 : mine ? 1 : wet ? 3 : 0);
            lived |= hut && alien;
            if (this.kind[i] != 2 && (RoadService.footprint(x, z) >= 0 || RailService.near(x, z))) {
                this.kind[i] = 2;
            }
        }

        if (lived) {
            for (int i = 0; i < SIDE * SIDE; i++) {
                if (this.kind[i] == 1) {
                    this.kind[i] = 2;
                }
            }
        }

        this.tunnels();
    }

    /** Где метро идёт неглубоко, подвал в него провалится: такие клетки заняты. */
    private void tunnels() {
        MetroLine metro = MetroService.line();
        if (metro == null) {
            return;
        }

        for (int k = 0; k < metro.n; k++) {
            int cx = (int)Math.floor(metro.cx[k]);
            int cz = (int)Math.floor(metro.cz[k]);
            for (int x = cx - 6; x <= cx + 6; x++) {
                for (int z = cz - 6; z <= cz + 6; z++) {
                    int i = this.at(x, z);
                    if (i >= 0 && metro.cy[k] + 8.0 > this.ground[i] + PoliceStation.LOW - 2) {
                        this.kind[i] = 2;
                    }
                }
            }
        }
    }

    private int at(int x, int z) {
        int i = x - this.x0;
        int j = z - this.z0;
        return i < 0 || j < 0 || i >= SIDE || j >= SIDE ? -1 : j * SIDE + i;
    }

    private static boolean hits(int[] v, int ax, int az, int bx, int bz, int margin) {
        return bx >= v[0] - margin && ax <= v[2] + margin && bz >= v[1] - margin && az <= v[3] + margin;
    }

    /** Лучшее место или null. */
    Plot find(List<int[]> houses) {
        this.scan();
        List<int[]> no = new ArrayList<>(Zones.active());
        no.addAll(houses);
        MetroLine metro = MetroService.line();
        if (metro != null) {
            for (MetroLine.Station s : metro.stations) {
                no.add(new int[]{s.px - 24, s.pz - 24, s.px + 24, s.pz + 24});
            }
        }

        GridData grid = GridData.get(this.level.getServer());
        for (GridData.Pole p : grid.poles) {
            if (!p.gone) {
                no.add(new int[]{p.x - 2, p.z - 2, p.x + 2, p.z + 2});
            }
        }

        Plot best = null;
        double bestCost = Double.MAX_VALUE;
        int half = R - SKIRT - 1;
        for (int turn = 0; turn < 4; turn++) {
            int sx = turn % 2 == 0 ? PoliceStation.W : PoliceStation.D;
            int sz = turn % 2 == 0 ? PoliceStation.D : PoliceStation.W;
            for (int x = this.n.x - half; x + sx <= this.n.x + half; x++) {
                for (int z = this.n.z - half; z + sz <= this.n.z + half; z++) {
                    Plot t = this.plot(x, 0, z, turn);
                    int dx = t.wx(PoliceStation.DOOR_U, -2);
                    int dz = t.wz(PoliceStation.DOOR_U, -2);
                    double far = Math.hypot(dx - this.n.x, dz - this.n.z);
                    // крыльцо смотрит на площадку
                    double bx = t.wx(PoliceStation.DOOR_U, 4) - this.n.x;
                    double bz = t.wz(PoliceStation.DOOR_U, 4) - this.n.z;
                    // лучше всего — вместо будки: на том же месте и без двух участков рядом
                    double cost = 30.0 + far * 1.2 + Math.max(0.0, far + 3.0 - Math.hypot(bx, bz)) * 3.0 - (this.overHut(t) ? 30.0 : 0.0);
                    if (cost >= bestCost) {
                        continue;
                    }

                    Plot q = this.check(t, sx, sz, no, cost, bestCost);
                    if (q != null) {
                        best = q;
                        bestCost = this.last;
                    }
                }
            }
        }

        return best;
    }

    private double last;

    Plot plot(int x, int y, int z, int turn) {
        return new Plot(PoliceStation.get(), PoliceStation.W, PoliceStation.D, PoliceStation.H, x, y, z, turn, SKIRT);
    }

    private Plot check(Plot t, int sx, int sz, List<int[]> no, double cost, double bestCost) {
        int[] h = new int[sx * sz];
        int k = 0;
        for (int x = t.x() - 1; x <= t.x() + sx; x++) {
            for (int z = t.z() - 1; z <= t.z() + sz; z++) {
                int i = this.at(x, z);
                if (i < 0 || this.kind[i] >= 2) {
                    return null;
                }

                if (x >= t.x() && z >= t.z() && x < t.x() + sx && z < t.z() + sz) {
                    h[k++] = this.ground[i];
                }
            }
        }

        for (int[] v : no) {
            if (hits(v, t.x() - 2, t.z() - 2, t.x() + sx + 1, t.z() + sz + 1, 0)) {
                return null;
            }
        }

        java.util.Arrays.sort(h);
        int y = h[h.length / 2];
        // не выше и не ниже площадки больше чем на пять блоков: дорожка не должна превращаться в лестницу
        y = Math.max(this.n.y - 6, Math.min(this.n.y + 4, y));
        double rough = 0.0;
        for (int v : h) {
            rough += Math.abs(v - y);
        }

        this.last = cost + rough / h.length * 7.0 + Math.abs(y + 1 - this.n.y) * 2.0;
        return this.last < bestCost ? this.plot(t.x(), y, t.z(), t.turn()) : null;
    }

    boolean overHut(Plot p) {
        return this.n.fx + 5 >= p.x() && this.n.fx - 5 < p.x() + p.sizeX() && this.n.fz + 5 >= p.z() && this.n.fz - 5 < p.z() + p.sizeZ();
    }

    /** Убирает старую будку: на её месте снова трава. */
    static void razeHut(ServerLevel level, RoadNet.Node n) {
        MutableBlockPos m = new MutableBlockPos();
        for (int x = n.fx - 5; x <= n.fx + 5; x++) {
            for (int z = n.fz - 5; z <= n.fz + 5; z++) {
                for (int q = n.fy + 6; q >= n.fy; q--) {
                    BlockState s = level.getBlockState(m.set(x, q, z));
                    if (HUT.contains(s.getBlock()) || !s.isAir() && RoadBuilder.vegetation(s) && Math.abs(x - n.fx) <= 4 && Math.abs(z - n.fz) <= 4) {
                        level.setBlock(m, Blocks.AIR.defaultBlockState(), Plot.FLAGS);
                    }
                }

                BlockState f = level.getBlockState(m.set(x, n.fy - 1, z));
                if (HUT.contains(f.getBlock())) {
                    level.setBlock(m, Blocks.GRASS_BLOCK.defaultBlockState(), Plot.FLAGS);
                }
            }
        }
    }

    private static int floor(ServerLevel level, int x, int z, int near) {
        MutableBlockPos m = new MutableBlockPos();
        for (int q = near + 5; q >= near - 6; q--) {
            BlockState s = level.getBlockState(m.set(x, q, z));
            if (!s.isAir() && !RoadBuilder.vegetation(s)) {
                return s.getCollisionShape(level, m).isEmpty() ? Integer.MIN_VALUE : q;
            }
        }

        return Integer.MIN_VALUE;
    }

    /** Мощёная дорожка от крыльца до площадки: по земле, в обход чужого, со ступенькой не выше блока. */
    static int pave(ServerLevel level, Plot p, RoadNet.Node n) {
        BlockPos from = p.at(PoliceStation.DOOR_U, 0, -1);
        int r = 44;
        int side = r * 2 + 1;
        int[] prev = new int[side * side];
        int[] high = new int[side * side];
        java.util.Arrays.fill(prev, -2);
        int start = r * side + r;
        prev[start] = -1;
        high[start] = floor(level, from.getX(), from.getZ(), p.y());
        if (high[start] == Integer.MIN_VALUE) {
            return 0;
        }

        ArrayDeque<Integer> q = new ArrayDeque<>();
        q.add(start);
        int goal = -1;
        MutableBlockPos m = new MutableBlockPos();
        while (!q.isEmpty() && goal < 0) {
            int c = q.poll();
            int cx = c % side;
            int cz = c / side;
            for (int[] d : new int[][]{{0, 1}, {1, 0}, {0, -1}, {-1, 0}}) {
                int nx = cx + d[0];
                int nz = cz + d[1];
                if (nx < 0 || nz < 0 || nx >= side || nz >= side || prev[nz * side + nx] != -2) {
                    continue;
                }

                int wx = from.getX() + nx - r;
                int wz = from.getZ() + nz - r;
                if (wx >= p.x() && wz >= p.z() && wx < p.x() + p.sizeX() && wz < p.z() + p.sizeZ()) {
                    continue;
                }

                int f = floor(level, wx, wz, high[c]);
                if (f == Integer.MIN_VALUE || Math.abs(f - high[c]) > 1) {
                    continue;
                }

                BlockState s = level.getBlockState(m.set(wx, f, wz));
                boolean ours = !RoadBuilder.natural(s);
                if (ours && Math.hypot(wx - n.x, wz - n.z) > 16.0) {
                    continue;
                }

                prev[nz * side + nx] = c;
                high[nz * side + nx] = f;
                if (ours) {
                    goal = nz * side + nx;
                    break;
                }

                q.add(nz * side + nx);
            }
        }

        if (goal < 0) {
            return 0;
        }

        List<int[]> way = new ArrayList<>();
        for (int c = prev[goal]; c >= 0; c = prev[c]) {
            way.add(new int[]{from.getX() + c % side - r, high[c], from.getZ() + c / side - r});
        }

        Collections.reverse(way);
        int done = 0;
        for (int i = 0; i < way.size(); i++) {
            int[] w = way.get(i);
            int[] o = way.get(Math.min(way.size() - 1, i + 1));
            int[] b = way.get(Math.max(0, i - 1));
            boolean alongX = Math.abs(o[0] - b[0]) >= Math.abs(o[2] - b[2]);
            for (int side1 = -1; side1 <= 1; side1++) {
                int wx = w[0] + (alongX ? 0 : side1);
                int wz = w[2] + (alongX ? side1 : 0);
                int f = side1 == 0 ? w[1] : floor(level, wx, wz, w[1]);
                if (f != w[1] && side1 != 0 || wx >= p.x() && wz >= p.z() && wx < p.x() + p.sizeX() && wz < p.z() + p.sizeZ()) {
                    continue;
                }

                BlockState s = level.getBlockState(m.set(wx, f, wz));
                if (RoadBuilder.natural(s)) {
                    level.setBlock(m, (side1 == 0 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS).defaultBlockState(), Plot.FLAGS);
                    done++;
                    for (int u = f + 3; u > f; u--) {
                        BlockState a = level.getBlockState(m.set(wx, u, wz));
                        if (!a.isAir() && RoadBuilder.vegetation(a)) {
                            level.setBlock(m, Blocks.AIR.defaultBlockState(), Plot.FLAGS);
                        }
                    }
                }
            }

            // фонарь на середине длинной дорожки
            if (i > 0 && i % 9 == 0) {
                int wx = w[0] + (alongX ? 0 : 2);
                int wz = w[2] + (alongX ? 2 : 0);
                int f = floor(level, wx, wz, w[1]);
                if (f == w[1] && RoadBuilder.natural(level.getBlockState(m.set(wx, f, wz))) && RoadService.footprint(wx, wz) < 0) {
                    level.setBlock(m.set(wx, f + 1, wz), Blocks.STONE_BRICK_WALL.defaultBlockState(), Plot.FLAGS);
                    level.setBlock(m.set(wx, f + 2, wz), Blocks.STONE_BRICK_WALL.defaultBlockState(), Plot.FLAGS);
                    level.setBlock(m.set(wx, f + 3, wz), ModBlocks.STREET_LAMP.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }

        return Math.max(done, 1);
    }
}

package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.Track;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Дорога пешком по настоящим блокам — для людей, которых ведёт сцена (сами они сквозь стены проходят как сквозь воздух).
 * Идут через двери (их открывают), по ступеням вверх и вниз, стены обходят. На крышу не залезают: сверху пола не ищут никогда.
 */
final class Walk {
    /** Сколько клеток осмотреть, прежде чем сдаться. */
    private static final int LIMIT = 16000;
    /** Выше этого не шагают, ниже этого не спрыгивают. */
    private static final double UP = 1.1;
    private static final double DOWN = 3.3;
    private static final double[] TURNS = {0.0, 180.0, 35.0, -35.0, 70.0, -70.0, 110.0, -110.0, 145.0, -145.0};
    /** Кто сейчас обходит стену и по какой дороге. */
    private static final Map<ModNpc, Trip> TRIPS = new WeakHashMap<>();
    private static final Map<BlockPos, Long> DOORS = new HashMap<>();
    /** Сколько раз дороги не нашлось: для проверки. */
    static int lost;

    private static final class Trip {
        final Vec3 to;
        final Track track;
        final long since;
        double gone;

        Trip(Vec3 to, Track track, long since) {
            this.to = to;
            this.track = track;
            this.since = since;
        }
    }

    record Route(List<Vec3> points, boolean full) {
    }

    private Walk() {
    }

    static void reset() {
        TRIPS.clear();
        DOORS.clear();
        lost = 0;
    }

    // ------------------------------------------------------------------ клетки

    /** Карта одной прогулки: пол каждой клетки смотрят один раз. */
    private static final class Ground {
        final ServerLevel level;
        final Long2DoubleOpenHashMap seen = new Long2DoubleOpenHashMap();
        final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

        Ground(ServerLevel level) {
            this.level = level;
            this.seen.defaultReturnValue(Double.POSITIVE_INFINITY);
        }

        /** Высота ног в клетке; NaN — стоять тут нельзя. */
        double floor(int x, int y, int z) {
            long key = BlockPos.asLong(x, y, z);
            double v = this.seen.get(key);
            if (v == Double.POSITIVE_INFINITY) {
                v = this.look(x, y, z);
                this.seen.put(key, v);
            }

            return v;
        }

        private double look(int x, int y, int z) {
            if (!this.level.hasChunk(x >> 4, z >> 4)) {
                return Double.NaN;
            }

            BlockState st = this.level.getBlockState(this.at.set(x, y, z));
            if (st.getBlock() instanceof BaseFireBlock || st.getBlock() instanceof CampfireBlock || st.getBlock() instanceof BedBlock || st.is(Blocks.SWEET_BERRY_BUSH) || st.is(Blocks.POWDER_SNOW) || st.getFluidState().is(FluidTags.LAVA)) {
                return Double.NaN;
            }

            double low = 0.0;
            if (!door(st)) {
                VoxelShape sh = st.getCollisionShape(this.level, this.at);
                low = sh.isEmpty() ? 0.0 : sh.max(Direction.Axis.Y);
                if (low > 0.6) {
                    return Double.NaN;
                }
            }

            double feet;
            if (low > 0.0) {
                feet = y + low;
            } else if (st.getFluidState().is(FluidTags.WATER)) {
                if (!this.level.getFluidState(this.at.set(x, y + 1, z)).isEmpty()) {
                    // по дну не ходят — только по поверхности
                    return Double.NaN;
                }

                feet = y + 0.4;
            } else {
                BlockState bs = this.level.getBlockState(this.at.set(x, y - 1, z));
                if (door(bs) || bs.getBlock() instanceof CrossCollisionBlock || bs.getBlock() instanceof WallBlock || bs.getBlock() instanceof LeavesBlock || bs.is(Blocks.MAGMA_BLOCK) || bs.is(Blocks.CACTUS)) {
                    return Double.NaN;
                }

                VoxelShape sh = bs.getCollisionShape(this.level, this.at);
                double top = sh.isEmpty() ? 0.0 : sh.max(Direction.Axis.Y);
                if (top <= 0.6 || top > 1.0) {
                    return Double.NaN;
                }

                feet = y - 1 + top;
            }

            return this.clear(x, z, y + 1, feet + 1.79) ? feet : Double.NaN;
        }

        /** Свободно ли место для тела от клетки from до высоты top. */
        boolean clear(int x, int z, int from, double top) {
            for (int y = from; y < top; y++) {
                BlockState st = this.level.getBlockState(this.at.set(x, y, z));
                if (st.isAir() || door(st)) {
                    continue;
                }

                VoxelShape sh = st.getCollisionShape(this.level, this.at);
                if (!sh.isEmpty() && y + sh.min(Direction.Axis.Y) < top - 0.02) {
                    return false;
                }
            }

            return true;
        }

        /** Пол рядом с этой высотой (не дальше шага вверх или вниз). */
        double near(double x, double y, double z) {
            int bx = (int)Math.floor(x);
            int bz = (int)Math.floor(z);
            int by = (int)Math.floor(y + 0.01);
            for (int d : new int[]{0, 1, -1}) {
                double f = this.floor(bx, by + d, bz);
                if (!Double.isNaN(f) && Math.abs(f - y) <= 1.05) {
                    return f;
                }
            }

            return Double.NaN;
        }

        /** Куда ступишь из клетки (x, y, z) с полом feet в соседний столбец: номер клетки по высоте или MIN_VALUE. */
        int step(int x, int y, int z, double feet, int nx, int nz) {
            for (int cy = y + 1; cy >= y - 3; cy--) {
                double f = this.floor(nx, cy, nz);
                if (!Double.isNaN(f)) {
                    if (f - feet > UP || feet - f > DOWN) {
                        return Integer.MIN_VALUE;
                    }

                    // вверх — нужен запас над головой здесь, вниз — над полом там
                    boolean ok = f > feet + 0.01 ? this.clear(x, z, y + 1, f + 1.79) : this.clear(nx, nz, cy + 1, feet + 1.79);
                    return ok ? cy : Integer.MIN_VALUE;
                }

                if (cy <= y && !this.open(nx, cy, nz)) {
                    return Integer.MIN_VALUE;
                }
            }

            return Integer.MIN_VALUE;
        }

        private boolean open(int x, int y, int z) {
            BlockState st = this.level.getBlockState(this.at.set(x, y, z));
            return st.isAir() || door(st) || st.getCollisionShape(this.level, this.at).isEmpty();
        }

        /** Прямой ход без стен и ям: от a к b. */
        boolean straight(Vec3 a, Vec3 b, double wide) {
            double flat = Math.hypot(b.x - a.x, b.z - a.z);
            if (flat < 0.05) {
                return Math.abs(b.y - a.y) < 1.2;
            }

            double sx = -(b.z - a.z) / flat * wide;
            double sz = (b.x - a.x) / flat * wide;
            int n = Math.max(1, (int)Math.ceil(flat / 0.2));
            for (int i = 0; i <= n; i++) {
                double k = (double)i / n;
                // у самых краёв бывает стул, борт машины или край лежака — это не стена
                if (k * flat < 0.35 || (1.0 - k) * flat < 0.35) {
                    continue;
                }

                double x = a.x + (b.x - a.x) * k;
                double y = a.y + (b.y - a.y) * k;
                double z = a.z + (b.z - a.z) * k;
                if (Double.isNaN(this.near(x, y, z)) || wide > 0.0 && (Double.isNaN(this.near(x + sx, y, z + sz)) || Double.isNaN(this.near(x - sx, y, z - sz)))) {
                    return false;
                }
            }

            return true;
        }

        /** Ближайшая клетка, где можно стоять. */
        long stand(Vec3 v) {
            int bx = (int)Math.floor(v.x);
            int by = (int)Math.floor(v.y + 0.3);
            int bz = (int)Math.floor(v.z);
            long best = Long.MIN_VALUE;
            double bd = Double.MAX_VALUE;
            for (int dy = -3; dy <= 1; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        double f = this.floor(bx + dx, by + dy, bz + dz);
                        if (Double.isNaN(f)) {
                            continue;
                        }

                        double d = Math.hypot(bx + dx + 0.5 - v.x, bz + dz + 0.5 - v.z) + Math.abs(f - v.y) * 1.5;
                        if (d < bd) {
                            bd = d;
                            best = BlockPos.asLong(bx + dx, by + dy, bz + dz);
                        }
                    }
                }
            }

            return best;
        }
    }

    private static boolean door(BlockState st) {
        return st.getBlock() instanceof DoorBlock || st.getBlock() instanceof FenceGateBlock;
    }

    // ------------------------------------------------------------------ поиск

    private static final class Node {
        final int x;
        final int y;
        final int z;
        final double feet;
        double g = Double.MAX_VALUE;
        double f;
        Node from;
        boolean done;

        Node(int x, int y, int z, double feet) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.feet = feet;
        }

        Vec3 at() {
            return new Vec3(this.x + 0.5, this.feet, this.z + 0.5);
        }
    }

    private record Open(Node node, double f) {
    }

    private static final int[][] SIDES = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {-1, -1}, {1, -1}};

    private static double guess(Node n, Vec3 to) {
        double dx = Math.abs(n.x + 0.5 - to.x);
        double dz = Math.abs(n.z + 0.5 - to.z);
        return (Math.max(dx, dz) + 0.414 * Math.min(dx, dz)) * 1.02 + Math.abs(n.feet - to.y) * 0.6;
    }

    static Route find(ServerLevel level, Vec3 from, Vec3 to) {
        return find(new Ground(level), from, to);
    }

    private static Route find(Ground g, Vec3 from, Vec3 to) {
        long s = g.stand(from);
        if (s == Long.MIN_VALUE) {
            return new Route(List.of(), false);
        }

        int minX = (int)Math.floor(Math.min(from.x, to.x)) - 44;
        int maxX = (int)Math.floor(Math.max(from.x, to.x)) + 44;
        int minZ = (int)Math.floor(Math.min(from.z, to.z)) - 44;
        int maxZ = (int)Math.floor(Math.max(from.z, to.z)) + 44;
        Long2ObjectOpenHashMap<Node> all = new Long2ObjectOpenHashMap<>();
        PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
        Node first = new Node(BlockPos.getX(s), BlockPos.getY(s), BlockPos.getZ(s), g.floor(BlockPos.getX(s), BlockPos.getY(s), BlockPos.getZ(s)));
        first.g = 0.0;
        all.put(s, first);
        open.add(new Open(first, guess(first, to)));
        Node best = first;
        double bh = guess(first, to);
        boolean full = false;
        int looked = 0;
        int[] cy = new int[8];
        while (!open.isEmpty() && looked < LIMIT) {
            Node n = open.poll().node;
            if (n.done) {
                continue;
            }

            n.done = true;
            looked++;
            double h = guess(n, to);
            if (h < bh) {
                bh = h;
                best = n;
            }

            if (Math.abs(n.x + 0.5 - to.x) <= 0.75 && Math.abs(n.z + 0.5 - to.z) <= 0.75 && Math.abs(n.feet - to.y) <= 1.3) {
                best = n;
                full = true;
                break;
            }

            for (int i = 0; i < 8; i++) {
                int nx = n.x + SIDES[i][0];
                int nz = n.z + SIDES[i][1];
                cy[i] = Integer.MIN_VALUE;
                if (nx < minX || nx > maxX || nz < minZ || nz > maxZ) {
                    continue;
                }

                if (i >= 4) {
                    // наискосок — только по ровному и не срезая угол стены
                    int a = i - 4;
                    int b = (i - 3) % 4;
                    if (cy[a] != n.y || cy[b] != n.y) {
                        continue;
                    }
                }

                int y = g.step(n.x, n.y, n.z, n.feet, nx, nz);
                if (y == Integer.MIN_VALUE || i >= 4 && y != n.y) {
                    continue;
                }

                cy[i] = y;
                double feet = g.floor(nx, y, nz);
                long key = BlockPos.asLong(nx, y, nz);
                Node m = all.get(key);
                if (m == null) {
                    m = new Node(nx, y, nz, feet);
                    all.put(key, m);
                }

                if (m.done) {
                    continue;
                }

                double rise = feet - n.feet;
                double cost = (i >= 4 ? 1.414 : 1.0) + (rise > 0.6 ? 1.2 : rise < -1.1 ? 3.0 - rise * 4.0 : rise < -0.6 ? 1.0 : 0.0) + tight(g, nx, y, nz);
                if (n.g + cost < m.g - 1.0E-6) {
                    m.g = n.g + cost;
                    m.from = n;
                    m.f = m.g + guess(m, to);
                    open.add(new Open(m, m.f));
                }
            }
        }

        List<Vec3> cells = new ArrayList<>();
        for (Node n = best; n != null; n = n.from) {
            cells.add(0, n.at());
            if (n.from != null && n.from.feet - n.feet > 1.1) {
                // с уступа спрыгивают: сперва шаг за край, потом вниз — а не съезжают по воздуху
                cells.add(0, new Vec3((n.x - n.from.x) * 0.85 + n.from.x + 0.5, n.from.feet, (n.z - n.from.z) * 0.85 + n.from.z + 0.5));
            }
        }

        return new Route(pull(g, from, cells, full ? to : null), full);
    }

    /** Возле стены и в воде — дороже: рядом с задержанным должен поместиться конвой. */
    private static double tight(Ground g, int x, int y, int z) {
        double c = g.level.getFluidState(g.at.set(x, y, z)).isEmpty() ? 0.0 : 5.0;
        for (int i = 0; i < 4; i++) {
            int nx = x + SIDES[i][0];
            int nz = z + SIDES[i][1];
            if (Double.isNaN(g.floor(nx, y, nz)) && Double.isNaN(g.floor(nx, y + 1, nz)) && Double.isNaN(g.floor(nx, y - 1, nz))) {
                c += 0.22;
            }
        }

        return c;
    }

    /** Клетки — в плавную дорогу: где можно пройти прямо, лишние повороты убраны. */
    private static List<Vec3> pull(Ground g, Vec3 from, List<Vec3> cells, Vec3 to) {
        List<Vec3> out = new ArrayList<>();
        if (to != null) {
            cells.add(to);
        }

        Vec3 was = from;
        int i = 0;
        while (i < cells.size()) {
            int best = i;
            for (int j = Math.min(cells.size() - 1, i + 22); j > i; j--) {
                if (level(was, cells, i, j) && g.straight(was, cells.get(j), 0.42)) {
                    best = j;
                    break;
                }
            }

            was = cells.get(best);
            out.add(was);
            i = best + 1;
        }

        return out;
    }

    private static boolean level(Vec3 was, List<Vec3> cells, int i, int j) {
        for (int k = i; k <= j; k++) {
            if (Math.abs(cells.get(k).y - was.y) > 0.1) {
                return false;
            }
        }

        return true;
    }

    // ------------------------------------------------------------------ для сцен

    /** Дорога от from до to. Прохода нет — доходят, докуда можно, а дальше по тому же полу. */
    static List<Vec3> path(ServerLevel level, Vec3 from, Vec3 to) {
        return path(new Ground(level), from, to);
    }

    private static List<Vec3> path(Ground g, Vec3 from, Vec3 to) {
        Route r = find(g, from, to);
        List<Vec3> out = new ArrayList<>(r.points);
        if (r.full) {
            return out;
        }

        Vec3 last = out.isEmpty() ? from : out.get(out.size() - 1);
        double gap = Math.hypot(to.x - last.x, to.z - last.z);
        lost++;
        DomKredit.LOGGER.info("Полиция: пешком от {} до {} прохода нет, последние {} бл. напрямик", BlockPos.containing(from).toShortString(), BlockPos.containing(to).toShortString(), Math.round(gap));
        int n = (int)Math.ceil(gap);
        double y = last.y;
        for (int i = 1; i < n; i++) {
            double k = (double)i / n;
            double x = last.x + (to.x - last.x) * k;
            double z = last.z + (to.z - last.z) * k;
            y = under(g, x, y, z);
            out.add(new Vec3(x, y, z));
        }

        out.add(to);
        return out;
    }

    /** Пол на этой высоте, а если его нет — ниже; вверх больше чем на шаг не поднимаемся. */
    private static double under(Ground g, double x, double y, double z) {
        int bx = (int)Math.floor(x);
        int bz = (int)Math.floor(z);
        int by = (int)Math.floor(y + 0.01);
        for (int cy = by + 1; cy >= by - 24; cy--) {
            double f = g.floor(bx, cy, bz);
            if (!Double.isNaN(f) && f - y <= UP) {
                return f;
            }
        }

        return y;
    }

    /** Проложенные вручную точки: где между ними стена, вставлен обход через дверь. */
    static List<Vec3> lay(ServerLevel level, Vec3 from, List<Vec3> points) {
        Ground g = new Ground(level);
        List<Vec3> out = new ArrayList<>();
        Vec3 was = from;
        for (Vec3 v : points) {
            if (g.straight(was, v, 0.0)) {
                out.add(v);
            } else {
                Route r = find(g, was, v);
                if (r.full) {
                    out.addAll(r.points);
                } else {
                    lost++;
                    DomKredit.LOGGER.info("Полиция: на пути {} → {} стена, обхода нет", BlockPos.containing(was).toShortString(), BlockPos.containing(v).toShortString());
                    out.add(v);
                }
            }

            was = v;
        }

        return out;
    }

    static boolean straight(ServerLevel level, Vec3 a, Vec3 b) {
        return new Ground(level).straight(a, b, 0.0);
    }

    /** Шаг к месту: прямо, а если на пути стена — в обход. true — пришёл. */
    static boolean toward(ModNpc n, Vec3 to, double speed) {
        Vec3 pos = n.position();
        if (!TRIPS.containsKey(n) && wrong((ServerLevel)n.level(), pos) != null) {
            // застали на прыжке или на полушаге — сперва на ноги
            Vec3 f = floor((ServerLevel)n.level(), pos);
            if (Math.abs(f.y - pos.y) < 1.7) {
                n.setPos(f);
                pos = f;
            }
        }

        Vec3 d = to.subtract(pos);
        double l = d.length();
        if (l <= speed) {
            n.setPos(to);
            TRIPS.remove(n);
            return true;
        }

        ServerLevel level = (ServerLevel)n.level();
        long now = level.getGameTime();
        Trip t = TRIPS.get(n);
        if (t != null && (now - t.since > 1200L || t.to.distanceToSqr(to) > 1.5 && now - t.since > 8L || t.gone >= t.track.length())) {
            t = null;
            TRIPS.remove(n);
        }

        if (t == null) {
            if (l < 1.0 || straight(level, pos, to)) {
                step(n, pos.add(d.scale(speed / l)));
                open(level, n.position());
                return false;
            }

            List<Vec3> way = path(level, pos, to);
            way.add(0, pos);
            t = new Trip(to, new Track(way), now);
            if (t.track.length() < 0.01) {
                n.setPos(to);
                return true;
            }

            TRIPS.put(n, t);
        }

        t.gone += speed;
        step(n, t.track.at(Math.min(t.gone, t.track.length())));
        open(level, n.position());
        return false;
    }

    private static void step(ModNpc n, Vec3 v) {
        double dx = v.x - n.getX();
        double dz = v.z - n.getZ();
        n.stand(v, dx * dx + dz * dz > 1.0E-4 ? (float)Math.toDegrees(Math.atan2(-dx, dz)) : n.getYRot());
    }

    // ------------------------------------------------------------------ где встать

    /** Место рядом с at со сдвигом off, где человек не окажется в стене: сперва как просили, потом ближе и с другой стороны. */
    static Vec3 beside(ServerLevel level, Vec3 at, Vec3 off) {
        Ground g = new Ground(level);
        for (double k : new double[]{1.0, 0.75, 0.5}) {
            for (double turn : TURNS) {
                double a = Math.toRadians(turn);
                Vec3 v = at.add((off.x * Math.cos(a) - off.z * Math.sin(a)) * k, off.y, (off.x * Math.sin(a) + off.z * Math.cos(a)) * k);
                double f = g.near(v.x, v.y, v.z);
                if (!Double.isNaN(f) && Math.abs(f - at.y) < 0.6 && g.straight(at, v, 0.0) && fits(g, v, 0.24)) {
                    return new Vec3(v.x, f, v.z);
                }
            }
        }

        return at.add(off.scale(0.35));
    }

    /** Ровно там, где просят, если до туда от at нет стены; иначе null. */
    static Vec3 stand(ServerLevel level, Vec3 at, Vec3 off) {
        Ground g = new Ground(level);
        Vec3 v = at.add(off);
        double f = g.near(v.x, v.y, v.z);
        return !Double.isNaN(f) && Math.abs(f - at.y) < 1.1 && g.straight(at, v, 0.0) && fits(g, v, 0.24) ? new Vec3(v.x, f, v.z) : null;
    }

    /**
     * Куда стащить того, кто забрался на забор, фонтан, дерево, крышу, стоит в воде или в яме: ближайшая сухая ровная земля,
     * до которой cop дойдёт ногами. null — он и так стоит там, где можно крутить (или стаскивать некуда).
     */
    static Vec3 yard(ServerLevel level, Vec3 at, ModNpc cop) {
        Ground g = new Ground(level);
        double here = g.near(at.x, at.y, at.z);
        boolean good = !Double.isNaN(here) && dry(level, at.x, here, at.z) && around(g, at.x, here, at.z) >= 2;
        if (good && (cop == null || cop.position().distanceTo(at) < 2.2 || find(g, cop.position(), at).full)) {
            return null;
        }

        // из воды тянут на берег, а он выше
        boolean wet = !dry(level, at.x, at.y, at.z);
        List<Vec3> can = new ArrayList<>();
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                double x = Math.floor(at.x) + dx + 0.5;
                double z = Math.floor(at.z) + dz + 0.5;
                if (dx == 0 && dz == 0 || Math.hypot(dx, dz) > 14.2) {
                    continue;
                }

                int by = (int)Math.floor(at.y + 0.01);
                for (int cy = by + (wet ? 3 : 1); cy >= by - 18; cy--) {
                    double f = g.floor((int)Math.floor(x), cy, (int)Math.floor(z));
                    if (!Double.isNaN(f)) {
                        if (dry(level, x, f, z) && around(g, x, f, z) >= 5 && hoist(g, at, new Vec3(x, f, z)) >= 0.0) {
                            can.add(new Vec3(x, f, z));
                        }

                        break;
                    }

                    if (!g.open((int)Math.floor(x), cy, (int)Math.floor(z))) {
                        break;
                    }
                }
            }
        }

        can.sort(java.util.Comparator.comparingDouble(v -> Math.hypot(v.x - at.x, v.z - at.z) + Math.abs(v.y - at.y) * 0.25));
        List<Vec3> no = new ArrayList<>();
        for (Vec3 v : can) {
            if (no.size() > 4) {
                break;
            }

            // та же крыша, куда уже искали дорогу и не нашли
            boolean same = false;
            for (Vec3 o : no) {
                same |= Math.abs(o.y - v.y) < 1.1 && g.straight(o, v, 0.0);
            }

            if (same) {
                continue;
            }

            if (cop == null || cop.position().distanceTo(v) < 1.5 || find(g, cop.position(), v).full) {
                return v;
            }

            no.add(v);
        }

        return can.isEmpty() || good ? null : can.get(0);
    }

    /** Край крыши на пути к этому месту: докуда ещё можно дойти самому. */
    static Vec3 edge(ServerLevel level, Vec3 at, Vec3 to) {
        Ground g = new Ground(level);
        double l = Math.hypot(to.x - at.x, to.z - at.z);
        Vec3 last = at;
        for (double d = 0.25; d < l; d += 0.25) {
            double x = at.x + (to.x - at.x) * d / l;
            double z = at.z + (to.z - at.z) * d / l;
            double f = g.near(x, last.y, z);
            if (Double.isNaN(f)) {
                break;
            }

            last = new Vec3(x, f, z);
        }

        return last;
    }

    private static boolean dry(ServerLevel level, double x, double y, double z) {
        return level.getFluidState(BlockPos.containing(x, y + 0.1, z)).isEmpty();
    }

    /** Сколько клеток из восьми вокруг — ровный пол. */
    private static int around(Ground g, double x, double y, double z) {
        int n = 0;
        for (int[] d : SIDES) {
            double f = g.near(x + d[0], y, z + d[1]);
            n += !Double.isNaN(f) && Math.abs(f - y) < 0.7 ? 1 : 0;
        }

        return n;
    }

    /** Через такой бортик — фонтана, ямы, колодца — ещё можно перетащить. */
    private static final double RIM = 1.1;

    /** На сколько приподнять, чтобы вытащить на берег или через бортик: 0 — путь и так свободен. */
    static double lift(ServerLevel level, Vec3 at, Vec3 to) {
        return Math.max(0.0, hoist(new Ground(level), at, to));
    }

    /** То же; −1 — не вытащить никак. */
    private static double hoist(Ground g, Vec3 at, Vec3 to) {
        double up = to.y - at.y;
        if (up > 0.5) {
            return free(g, at, to.x, to.z, up + 0.1) ? up + 0.1 : -1.0;
        }

        return free(g, at, to.x, to.z, 0.0) ? 0.0 : free(g, at, to.x, to.z, RIM) ? RIM : -1.0;
    }

    /** По воздуху до этого столбца на высоте того, кого стаскивают, стен нет. */
    private static boolean free(Ground g, Vec3 at, double x, double z, double up) {
        double l = Math.hypot(x - at.x, z - at.z);
        int n = (int)Math.ceil(l / 0.3);
        if (up > 0.0 && !g.clear((int)Math.floor(at.x), (int)Math.floor(at.z), (int)Math.floor(at.y + 1.0), at.y + 1.8 + up)) {
            return false;
        }

        for (int i = up > 0.0 ? 0 : 2; i <= n; i++) {
            double k = (double)i / n;
            if (!g.clear((int)Math.floor(at.x + (x - at.x) * k), (int)Math.floor(at.z + (z - at.z) * k), (int)Math.floor(at.y + (up > 0.0 ? up : 0.6)), at.y + 1.8 + up)) {
                return false;
            }
        }

        return true;
    }

    /** Поставить на пол у этой высоты: на козырёк или крышу над головой не закинет. */
    static Vec3 floor(ServerLevel level, Vec3 v) {
        return new Vec3(v.x, under(new Ground(level), v.x, v.y, v.z), v.z);
    }

    /** Плечи не в стене. */
    private static boolean fits(Ground g, Vec3 v, double r) {
        return !Double.isNaN(g.near(v.x + r, v.y, v.z)) && !Double.isNaN(g.near(v.x - r, v.y, v.z)) && !Double.isNaN(g.near(v.x, v.y, v.z + r)) && !Double.isNaN(g.near(v.x, v.y, v.z - r));
    }

    /** Как повернуть того, кого кладут на землю, чтобы ни голова, ни ноги не ушли в стену (тело — на 0,9 блока в обе стороны). */
    static float roomy(ServerLevel level, Vec3 at, float yaw) {
        Ground g = new Ground(level);
        for (float turn : new float[]{0.0F, 25.0F, -25.0F, 50.0F, -50.0F, 75.0F, -75.0F, 90.0F}) {
            Vec3 f = Grab.forward(yaw + turn);
            boolean ok = true;
            for (double k : new double[]{-0.95, -0.55, 0.55, 0.95}) {
                double y = g.near(at.x + f.x * k, at.y, at.z + f.z * k);
                ok &= !Double.isNaN(y) && Math.abs(y - at.y) < 0.35;
            }

            if (ok) {
                return yaw + turn;
            }
        }

        return yaw;
    }

    // ------------------------------------------------------------------ двери

    /** Открыть двери у этого места; закроются сами, когда пройдут. */
    static void open(ServerLevel level, Vec3 at) {
        BlockPos c = BlockPos.containing(at.x, at.y + 0.2, at.z);
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-1, 0, -1), c.offset(1, 0, 1))) {
            BlockState st = level.getBlockState(q);
            if (door(st) && Math.hypot(q.getX() + 0.5 - at.x, q.getZ() + 0.5 - at.z) < 1.35) {
                BlockPos key = q.immutable();
                if (!st.getValue(BlockStateProperties.OPEN)) {
                    swing(level, key, st, true);
                    DOORS.put(key, level.getGameTime() + 26L);
                } else if (DOORS.containsKey(key)) {
                    DOORS.put(key, level.getGameTime() + 26L);
                }
            }
        }
    }

    static void swing(ServerLevel level, BlockPos at, BlockState st, boolean open) {
        if (st.getBlock() instanceof DoorBlock door) {
            door.setOpen(null, level, st, at, open);
        } else {
            level.setBlock(at, st.setValue(BlockStateProperties.OPEN, open), 10);
        }
    }

    static void tick(MinecraftServer server) {
        if (DOORS.isEmpty()) {
            return;
        }

        ServerLevel level = server.overworld();
        long now = level.getGameTime();
        DOORS.entrySet().removeIf(e -> {
            // часы мира перевели — закрываем сразу
            if (now < e.getValue() && e.getValue() - now < 60L) {
                return false;
            }

            BlockState st = level.getBlockState(e.getKey());
            if (door(st) && st.getValue(BlockStateProperties.OPEN)) {
                swing(level, e.getKey(), st, false);
            }

            return true;
        });
    }

    // ------------------------------------------------------------------ для проверки

    /** Что не так с местом человека: над полом, на крыше, в стене; null — всё в порядке. */
    static String wrong(ServerLevel level, Vec3 v) {
        Ground g = new Ground(level);
        if (!Double.isNaN(g.near(v.x, v.y, v.z))) {
            return null;
        }

        for (double[] o : new double[][]{{0.3, 0.0}, {-0.3, 0.0}, {0.0, 0.3}, {0.0, -0.3}}) {
            if (!Double.isNaN(g.near(v.x + o[0], v.y, v.z + o[1]))) {
                return null;
            }
        }

        BlockPos q = BlockPos.containing(v.x, v.y + 0.1, v.z);
        BlockState st = level.getBlockState(q);
        if (st.getFluidState().is(FluidTags.WATER)) {
            // плывёт
            return null;
        }

        return st.getCollisionShape(level, q).isEmpty() && level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty() ? "в воздухе" : "в блоке " + st.getBlock().getName().getString() + "/" + level.getBlockState(q.above()).getBlock().getName().getString();
    }
}

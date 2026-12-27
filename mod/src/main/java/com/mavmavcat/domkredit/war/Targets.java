package com.mavmavcat.domkredit.war;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import com.mavmavcat.domkredit.rail.RailRoute;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.grid.GridService;
import com.mavmavcat.domkredit.grid.Plot;
import com.mavmavcat.domkredit.law.LawData;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.law.PoliceHouse;
import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.CityFront;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailRoad;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap.Types;

/** Куда целятся: станция, дороги, рельсы, вход в метро, участок, дома, вышка, озеро, кемпинги, а в Штайнбурге — дома, улицы, площадь и Штадтверке. */
final class Targets {
    record Target(int kind, int x, int y, int z, boolean foreign, String where, boolean works) {
    }

    private Targets() {
    }

    /** Игроки на этой стороне границы. */
    static List<ServerPlayer> watchers(MinecraftServer server, boolean foreign) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : server.overworld().players()) {
            if (!p.isSpectator() || WarService.testing) {
                if (Country.foreignAt(p.getX(), p.getZ()) == foreign) {
                    out.add(p);
                }
            }
        }

        return out;
    }

    static double near(List<ServerPlayer> l, double x, double z) {
        double d = Double.MAX_VALUE;
        for (ServerPlayer p : l) {
            d = Math.min(d, Math.hypot(p.getX() - x, p.getZ() - z));
        }

        return d;
    }

    /** Недавние места: чтобы за одну тревогу не летело восемь раз в одну и ту же природную зону. */
    private static final java.util.ArrayDeque<String> RECENT = new java.util.ArrayDeque<>();

    private static boolean stale(String where) {
        return RECENT.contains(where);
    }

    private static Target take(Target t) {
        if (t != null) {
            RECENT.add(t.where());
            while (RECENT.size() > 6) {
                RECENT.poll();
            }
        }

        return t;
    }

    /** crowd — бьют туда, где люди: ближе к игроку и по площади. */
    static Target pick(MinecraftServer server, WarData d, Random rng, boolean foreign, boolean crowd) {
        // не всё летит туда, где игрок: война идёт по всей стране, а он видит только свою часть
        List<ServerPlayer> all = watchers(server, foreign);
        List<ServerPlayer> w = crowd || rng.nextInt(100) < 58 ? all : List.of();
        long now = BankService.now(server);
        boolean energy = d.energyUntil <= now;
        boolean civil = d.cityUntil <= now;
        if (foreign) {
            Target best = null;
            double cost = Double.MAX_VALUE;
            boolean works = energy && d.cityDark < now && rng.nextInt(3) == 0;
            java.util.Set<Integer> homes = now - d.lastHome > HOME_REST ? CityFront.owned(server).keySet() : java.util.Set.of();
            double like = crowd ? 42.0 : 60.0;
            // из нескольких случайных берём ту, что ближе к игроку, — но не прямо в него
            for (int i = 0; i < (w.isEmpty() ? 1 : 6); i++) {
                CityFront.Spot s = crowd && i < 3 ? CityFront.crowd(server.overworld(), rng) : CityFront.pick(server.overworld(), rng, works, homes);
                if (s != null && (civil || s.kind() != 0) && near(all, s.x(), s.z()) > 14.0) {
                    double q = near(w, s.x(), s.z());
                    double c = w.isEmpty() ? 0.0 : Math.abs(q - like) + (q < 18.0 ? 500.0 : 0.0) - (s.kind() == 2 ? 60.0 : 0.0) + (stale(s.where()) ? 90.0 : 0.0);
                    if (c < cost) {
                        cost = c;
                        best = new Target(Scar.CITY, s.x(), s.y(), s.z(), true, s.where(), s.kind() == 2);
                    }
                }
            }

            return take(best);
        }

        for (int tries = 0; tries < 16; tries++) {
            int r = rng.nextInt(100);
            Target t;
            if (r < 13) {
                t = energy && GridService.on(server) && now - d.lastStation > 28000L ? station(server, rng) : null;
            } else if (r < 38) {
                t = road(server, rng, w);
            } else if (r < 46) {
                t = metro(rng, w);
            } else if (r < 50) {
                t = police(server, w);
            } else if (r < 55) {
                t = border(rng, w);
            } else if (r < 66) {
                t = civil ? home(server, d, rng, w) : null;
            } else if (r < 76) {
                t = civil ? beside(server, rng, w) : null;
            } else if (r < 86) {
                t = place(server, rng, w, RoadNet.CAMP, RoadNet.QUARRY, RoadNet.TRAILHEAD, RoadNet.VILLAGE);
            } else if (r < 90) {
                t = place(server, rng, w, RoadNet.LAKE);
            } else if (r < 94) {
                t = place(server, rng, w, RoadNet.VIEW);
            } else if (r < 97) {
                t = rail(server, rng, w);
            } else {
                t = yard(server, rng, w);
            }

            // ждали людей — значит, цель должна быть рядом с ними
            if (t != null && (t.kind() == Scar.HOME || near(all, t.x(), t.z()) > 14.0) && (!crowd || w.isEmpty() || tries > 10 || near(w, t.x(), t.z()) < 150.0) && (tries > 8 || !stale(t.where()))) {
                return take(t);
            }
        }

        return road(server, rng, List.of());
    }

    /** В дом игрока не прилетает чаще: иначе он будет только чинить крышу. */
    private static final long HOME_REST = 30000L;

    private record House(int[] box, int base, java.util.UUID owner) {
    }

    /** Дома, которые можно задеть: построенные, не в стройке и не на ремонте по заявлению. */
    private static List<House> houses(MinecraftServer server, boolean mine) {
        List<House> out = new ArrayList<>();
        BankData data = BankData.get(server);
        for (BankData.OwnedHouse h : data.houses) {
            boolean own = h.soldTo.isEmpty();
            if (h.placed && !h.building && h.repairState != 1 && (mine || !own) && h.dimension.equals("minecraft:overworld") && !BuildManager.isBuilding(h.id)) {
                BoundingBox b = BuildManager.bounds(BuildManager.blueprintOf(server.overworld(), h), h.origin, h.rotation);
                out.add(new House(new int[]{b.minX(), b.minZ(), b.maxX(), b.maxZ()}, h.origin.getY(), own ? h.owner : null));
            }
        }

        for (BankData.SelfBuilt h : data.selfBuilt) {
            boolean own = h.soldTo.isEmpty();
            if (h.min != null && h.max != null && h.repairState != 1 && (mine || !own) && h.dimension.equals("minecraft:overworld") && !BuildManager.isBuilding(h.id)) {
                out.add(new House(new int[]{h.min.getX(), h.min.getZ(), h.max.getX(), h.max.getZ()}, h.min.getY(), own ? h.owner : null));
            }
        }

        return out;
    }

    /** Чей это дом (или null), если точка в доме игрока. */
    static java.util.UUID owner(MinecraftServer server, int x, int z) {
        for (House h : houses(server, true)) {
            if (h.owner != null && x >= h.box[0] && x <= h.box[2] && z >= h.box[1] && z <= h.box[3]) {
                return h.owner;
            }
        }

        return null;
    }

    /** Хозяин ближайшего дома (не дальше полусотни блоков). */
    static java.util.UUID neighbour(MinecraftServer server, int x, int z) {
        java.util.UUID best = null;
        double bd = 50.0;
        for (House h : houses(server, true)) {
            double q = Math.hypot(Math.max(0, Math.max(h.box[0] - x, x - h.box[2])), Math.max(0, Math.max(h.box[1] - z, z - h.box[3])));
            if (h.owner != null && q < bd) {
                bd = q;
                best = h.owner;
            }
        }

        return best;
    }

    /** Середины домов игроков на этой стороне: над ними ракеты любят пролетать. */
    static List<double[]> roofs(MinecraftServer server, boolean foreign) {
        List<double[]> out = new ArrayList<>();
        if (foreign) {
            out.addAll(CityFront.owned(server).values());
        } else {
            for (House h : houses(server, true)) {
                if (h.owner != null) {
                    out.add(new double[]{(h.box[0] + h.box[2]) / 2.0, h.base, (h.box[1] + h.box[3]) / 2.0});
                }
            }
        }

        return out;
    }

    /** Прямо в дом: угол или крыша. */
    static Target home(MinecraftServer server, WarData d, Random rng, List<ServerPlayer> w) {
        long now = BankService.now(server);
        List<House> l = houses(server, d == null || now - d.lastHome > HOME_REST);
        House h = nearest(l, w, rng);
        if (h == null) {
            return null;
        }

        int[] b = h.box;
        int x = b[0] + (int)((b[2] - b[0]) * (rng.nextBoolean() ? 0.1 + rng.nextDouble() * 0.2 : 0.7 + rng.nextDouble() * 0.2));
        int z = b[1] + (int)((b[3] - b[1]) * (rng.nextBoolean() ? 0.1 + rng.nextDouble() * 0.2 : 0.7 + rng.nextDouble() * 0.2));
        ServerLevel level = server.overworld();
        int y = h.base + 4;
        if (level.hasChunk(x >> 4, z >> 4)) {
            y = Math.max(h.base + 1, Math.min(h.base + 30, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 2));
        }

        return new Target(Scar.HOME, x, y, z, false, "жилой дом" + at(place(server, x, z)), false);
    }

    private static House nearest(List<House> l, List<ServerPlayer> w, Random rng) {
        House best = null;
        double cost = w.isEmpty() ? Double.MAX_VALUE : 420.0;
        for (House h : l) {
            double q = near(w, (h.box[0] + h.box[2]) / 2.0, (h.box[1] + h.box[3]) / 2.0);
            double c = w.isEmpty() ? rng.nextDouble() : q * (0.5 + rng.nextDouble());
            if (c < cost) {
                cost = c;
                best = h;
            }
        }

        return best;
    }

    /** Рядом с домом: во двор, на огород, за забор. */
    static Target beside(MinecraftServer server, Random rng, List<ServerPlayer> w) {
        House h = nearest(houses(server, true), w, rng);
        ServerLevel level = server.overworld();
        List<int[]> homes = RoadService.houseBoxes(server);
        for (int i = 0; i < 30 && h != null; i++) {
            double a = rng.nextDouble() * Math.PI * 2.0;
            double q = Math.hypot(h.box[2] - h.box[0], h.box[3] - h.box[1]) / 2.0 + 13.0 + rng.nextDouble() * 18.0;
            int x = (int)((h.box[0] + h.box[2]) / 2.0 + Math.cos(a) * q);
            int z = (int)((h.box[1] + h.box[3]) / 2.0 + Math.sin(a) * q);
            if (level.hasChunk(x >> 4, z >> 4) && clear(homes, x, z, 9) && near(w, x, z) > 16.0 && !RailService.near(x, z)) {
                int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                if (level.getFluidState(new BlockPos(x, y, z)).isEmpty()) {
                    return new Target(Scar.YARD, x, y, z, false, "двор жилого дома" + at(place(server, x, z)), false);
                }

                // дом у воды: может упасть и в воду
                int top = level.getHeight(Types.WORLD_SURFACE, x, z) - 1;
                if (i > 14 && level.getFluidState(new BlockPos(x, top, z)).is(FluidTags.WATER)) {
                    return new Target(Scar.LAKE, x, top, z, false, "вода у жилого дома, " + Cases.low(place(server, x, z)), false);
                }
            }
        }

        return null;
    }

    /** « у Сосновки», « у кемпинга «Три берёзы»», а у района — через запятую. */
    private static String at(String place) {
        return place.startsWith("район ") ? ", " + place : " у " + Cases.of(Cases.low(place), 'р');
    }

    /** Места на карте: кемпинг, карьер, посёлок, озеро, смотровая вышка. */
    static Target place(MinecraftServer server, Random rng, List<ServerPlayer> w, int... types) {
        RoadNet net = RoadService.ready(server);
        if (net == null) {
            return null;
        }

        RoadNet.Node best = null;
        double cost = Double.MAX_VALUE;
        for (RoadNet.Node n : net.nodes) {
            boolean fit = false;
            for (int t : types) {
                fit |= n.type == t;
            }

            if (fit && !Country.foreignAt(n.fx, n.fz)) {
                double q = near(w, n.fx, n.fz);
                double c = (w.isEmpty() ? 0.0 : q < 16.0 ? 5000.0 : Math.abs(q - 80.0)) + rng.nextDouble() * 260.0;
                if (c < cost) {
                    cost = c;
                    best = n;
                }
            }
        }

        if (best == null) {
            return null;
        }

        String name = best.name == null || best.name.isBlank() ? "" : best.name;
        ServerLevel level = server.overworld();
        int x = best.fx;
        int z = best.fz;
        switch (best.type) {
            case RoadNet.VIEW:
                return new Target(Scar.TOWER, x, best.fy + 5, z, false, "вышка связи" + (name.isEmpty() ? "" : at(name)), false);
            case RoadNet.LAKE: {
                // у берега: там видно и столб воды, и выбитый берег
                Target shore = null;
                int worst = Integer.MAX_VALUE;
                for (int i = 0; i < 60; i++) {
                    int wx = x + rng.nextInt(33) - 16;
                    int wz = z + rng.nextInt(33) - 16;
                    if (level.hasChunk(wx >> 4, wz >> 4)) {
                        int wy = level.getHeight(Types.WORLD_SURFACE, wx, wz) - 1;
                        if (level.getFluidState(new BlockPos(wx, wy, wz)).is(FluidTags.WATER) && Math.abs(wy - best.fy) < 6) {
                            int off = Math.abs(wy + 1 - level.getHeight(Types.OCEAN_FLOOR, wx, wz) - 3);
                            if (off < worst) {
                                worst = off;
                                shore = new Target(Scar.LAKE, wx, wy, wz, false, name.isEmpty() ? "озеро" : name, false);
                            }
                        }
                    }
                }

                return shore != null ? shore : new Target(Scar.LAKE, x, best.fy - 1, z, false, name.isEmpty() ? "озеро" : name, false);
            }
            case RoadNet.VILLAGE: {
                x += rng.nextInt(61) - 30;
                z += rng.nextInt(61) - 30;
                if (!clear(RoadService.houseBoxes(server), x, z, 14)) {
                    return null;
                }

                int y = level.hasChunk(x >> 4, z >> 4) ? level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1 : best.fy;
                return new Target(Scar.PLACE, x, y, z, false, name.isEmpty() ? "посёлок" : name, false);
            }
            default:
                return new Target(Scar.PLACE, x, best.fy - 1, z, false, name.isEmpty() ? best.type == RoadNet.CAMP ? "кемпинг" : best.type == RoadNet.QUARRY ? "карьер" : "природная зона" : Cases.low(name), false);
        }
    }

    /** Пути электрички по нашу сторону границы: не мост, не тоннель и не вокзал. */
    static Target rail(MinecraftServer server, Random rng, List<ServerPlayer> w) {
        RailLine l = RailService.line();
        if (l == null) {
            return null;
        }

        RailRoute r = l.route;
        ServerLevel level = server.overworld();
        double from = r.stops[0].s() + 150.0;
        double to = RailRoad.barrierS(r) - 130.0;
        Target best = null;
        double cost = Double.MAX_VALUE;
        for (int i = 0; i < 60 && to > from; i++) {
            double s = from + rng.nextDouble() * (to - from);
            if (s > r.tunnelFrom - 24 && s < r.tunnelTo + 24 || Math.abs(s - r.river) < r.riverWidth + 24 || Math.abs(s - r.gorge) < r.gorgeWidth + 24) {
                continue;
            }

            double[] at = r.at(s);
            int x = (int)Math.floor(at[0]);
            int z = (int)Math.floor(at[2]);
            int y = (int)Math.floor(at[1]);
            // насыпь, а не эстакада: под рельсами земля
            if (!level.hasChunk(x >> 4, z >> 4) || Math.abs(level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - y) > 4 || !level.getBlockState(new BlockPos(x, y - 4, z)).isSolidRender()) {
                continue;
            }

            double q = near(w, at[0], at[2]);
            double c = q < 20.0 ? 5000.0 : Math.abs(q - 80.0);
            if (c < cost) {
                cost = c;
                best = new Target(Scar.RAIL, x, y, z, false, "пути электрички" + at(place(server, x, z)), false);
            }
        }

        return best;
    }

    static Target station(MinecraftServer server, Random rng) {
        List<int[]> l = GridService.targets(server);
        if (l.isEmpty()) {
            return null;
        }

        int[] q = l.get(rng.nextInt(l.size()));
        return new Target(Scar.STATION, q[0], q[1], q[2], false, "электростанция", true);
    }

    /** Свободно ли от домов игрока на m блоков вокруг. */
    static boolean clear(List<int[]> homes, int x, int z, int m) {
        for (int[] b : homes) {
            if (x >= b[0] - m && x <= b[2] + m && z >= b[1] - m && z <= b[3] + m) {
                return false;
            }
        }

        return true;
    }

    static Target road(MinecraftServer server, Random rng, List<ServerPlayer> w) {
        RoadNet net = RoadService.ready(server);
        if (net == null || net.edges.isEmpty()) {
            return null;
        }

        List<int[]> homes = RoadService.houseBoxes(server);
        Target best = null;
        double cost = Double.MAX_VALUE;
        for (int i = 0; i < 160; i++) {
            RoadNet.Edge e = net.edges.get(rng.nextInt(net.edges.size()));
            if (e.n() < 30) {
                continue;
            }

            int k = 12 + rng.nextInt(e.n() - 24);
            if (e.kind[k] != 0) {
                continue;
            }

            int x = Math.round(e.xs[k]);
            int z = Math.round(e.zs[k]);
            double q = near(w, x, z);
            double c = w.isEmpty() ? rng.nextDouble() : q < 26.0 ? 5000.0 : Math.abs(q - 80.0) + rng.nextDouble() * 40.0;
            if (c < cost && clear(homes, x, z, 14) && !Country.foreignAt(x, z)) {
                cost = c;
                best = new Target(Scar.ROAD, x, (int)Math.ceil(e.top(k)) - 1, z, false, "дорога" + at(place(server, x, z)), false);
            }
        }

        return best;
    }

    static Target metro(Random rng, List<ServerPlayer> w) {
        MetroLine l = MetroService.line();
        if (l == null || l.stations.length == 0) {
            return null;
        }

        MetroLine.Station s = l.stations[rng.nextInt(l.stations.length)];
        int[] at = entrance(s);
        // внутри метро — укрытие: люди у самого входа могли не успеть
        return near(w, at[0], at[2]) < 14.0 ? null : new Target(Scar.METRO, at[0], at[1] + 3, at[2], false, "вход в метро «" + s.name + "»", false);
    }

    /** Вход на станцию: x, y, z. */
    static int[] entrance(MetroLine.Station s) {
        int t = 13 + s.rise;
        int i = s.side > 0 ? t + 2 : -1 - (t + 2);
        return new int[]{s.bx(0, i), s.ground(), s.bz(0, i)};
    }

    private static Target police(MinecraftServer server, List<ServerPlayer> w) {
        int[] b = PoliceHouse.box(server);
        if (!PoliceHouse.ready(server) || b == null) {
            return null;
        }

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (LawService.jailed(p)) {
                return null;
            }
        }

        int x = (b[0] + b[2]) / 2;
        int z = (b[1] + b[3]) / 2;
        Plot p = PoliceHouse.plot(LawData.get(server));
        return near(w, x, z) < 22.0 ? null : new Target(Scar.POLICE, x, p.at(8, 9, 7).getY(), z, false, "участок полиции", false);
    }

    private static Target border(Random rng, List<ServerPlayer> w) {
        RailLine l = RailService.line();
        if (l == null) {
            return null;
        }

        double[] c = RailRoad.point(l.route, RailRoad.barrierS(l.route) - 34.0 - rng.nextInt(20), rng.nextBoolean() ? 0.0 : 11.0);
        return !w.isEmpty() && near(w, c[0], c[2]) > 420.0 ? null : new Target(Scar.BORDER, (int)c[0], (int)c[1] - 1, (int)c[2], false, "граница, КПП", false);
    }

    /** Пустырь недалеко от игрока: страшно, но цело. */
    private static Target yard(MinecraftServer server, Random rng, List<ServerPlayer> w) {
        if (w.isEmpty()) {
            return null;
        }

        ServerLevel level = server.overworld();
        List<int[]> homes = RoadService.houseBoxes(server);
        for (int i = 0; i < 30; i++) {
            ServerPlayer p = w.get(rng.nextInt(w.size()));
            double a = rng.nextDouble() * Math.PI * 2.0;
            double q = 34.0 + rng.nextDouble() * 70.0;
            int x = (int)(p.getX() + Math.cos(a) * q);
            int z = (int)(p.getZ() + Math.sin(a) * q);
            if (!level.hasChunk(x >> 4, z >> 4) || !clear(homes, x, z, 12) || RoadService.footprint(x, z) >= 0 || RailService.near(x, z) || Country.foreignAt(x, z) || near(w, x, z) < 28.0) {
                continue;
            }

            int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            if (level.getFluidState(new BlockPos(x, y, z)).isEmpty()) {
                return new Target(Scar.YARD, x, y, z, false, "пустырь" + at(place(server, x, z)), false);
            }
        }

        return null;
    }

    /** Название района: ближайшее место с именем. */
    static String place(MinecraftServer server, double x, double z) {
        if (Country.foreignAt(x, z)) {
            return CityFront.near(x, z);
        }

        String best = "";
        double bd = 320.0 * 320.0;
        MetroLine l = MetroService.line();
        if (l != null) {
            for (MetroLine.Station s : l.stations) {
                int[] at = entrance(s);
                double d = Math.pow(at[0] - x, 2) + Math.pow(at[2] - z, 2);
                if (d < bd) {
                    bd = d;
                    best = "район «" + s.name + "»";
                }
            }
        }

        RoadNet net = RoadService.ready(server);
        if (net != null) {
            for (RoadNet.Node n : net.nodes) {
                if (n.name != null && !n.name.isBlank() && n.type != 7 && n.type != 8) {
                    double d = Math.pow(n.x - x, 2) + Math.pow(n.z - z, 2);
                    if (d < bd) {
                        bd = d;
                        best = n.name;
                    }
                }
            }
        }

        return best.isEmpty() ? "окраина Кредитограда" : best;
    }
}

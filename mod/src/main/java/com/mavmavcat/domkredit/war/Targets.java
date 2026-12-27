package com.mavmavcat.domkredit.war;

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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap.Types;

/** Куда целятся: электростанция, дороги, вход в метро, участок, пустырь рядом, а в Штайнбурге — дома, улицы и Штадтверке. */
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

    static Target pick(MinecraftServer server, WarData d, Random rng, boolean foreign) {
        List<ServerPlayer> w = watchers(server, foreign);
        if (foreign) {
            Target best = null;
            double cost = Double.MAX_VALUE;
            boolean works = d.cityDark < BankService.now(server) && rng.nextInt(3) == 0;
            // из нескольких случайных берём ту, что ближе к игроку, — но не прямо в него
            for (int i = 0; i < (w.isEmpty() ? 1 : 5); i++) {
                CityFront.Spot s = CityFront.pick(server.overworld(), rng, works);
                if (s != null) {
                    double q = near(w, s.x(), s.z());
                    double c = w.isEmpty() ? 0.0 : Math.abs(q - 60.0) + (q < 16.0 ? 500.0 : 0.0) - (s.kind() == 2 ? 60.0 : 0.0);
                    if (c < cost) {
                        cost = c;
                        best = new Target(Scar.CITY, s.x(), s.y(), s.z(), true, s.where(), s.kind() == 2);
                    }
                }
            }

            return best;
        }

        long now = BankService.now(server);
        for (int tries = 0; tries < 12; tries++) {
            int r = rng.nextInt(100);
            Target t;
            if (r < 16) {
                t = GridService.on(server) && now - d.lastStation > 28000L ? station(server, rng) : null;
            } else if (r < 58) {
                t = road(server, rng, w);
            } else if (r < 68) {
                t = metro(rng, w);
            } else if (r < 73) {
                t = police(server, w);
            } else if (r < 79) {
                t = border(rng, w);
            } else {
                t = yard(server, rng, w);
            }

            if (t != null) {
                return t;
            }
        }

        return road(server, rng, List.of());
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
    private static boolean clear(List<int[]> homes, int x, int z, int m) {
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
            double c = w.isEmpty() ? rng.nextDouble() : q < 26.0 ? 5000.0 : Math.abs(q - 90.0) + rng.nextDouble() * 40.0;
            if (c < cost && clear(homes, x, z, 14) && !Country.foreignAt(x, z)) {
                cost = c;
                best = new Target(Scar.ROAD, x, (int)Math.ceil(e.top(k)) - 1, z, false, "дорога, " + place(server, x, z), false);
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
        return near(w, c[0], c[2]) > 420.0 ? null : new Target(Scar.BORDER, (int)c[0], (int)c[1] - 1, (int)c[2], false, "граница, КПП", false);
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
                return new Target(Scar.YARD, x, y, z, false, "пустырь, " + place(server, x, z), false);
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
                        best = "«" + n.name + "»";
                    }
                }
            }
        }

        return best.isEmpty() ? "окраина Кредитограда" : best;
    }

    static boolean anyHouse(MinecraftServer server) {
        return !BankData.get(server).houses.isEmpty();
    }
}

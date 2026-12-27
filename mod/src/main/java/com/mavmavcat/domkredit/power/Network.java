package com.mavmavcat.domkredit.power;

import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadNet;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class Network {
    public static final int WIFI_RANGE = 24;
    private static final int WIFI_DY = 12;
    private static final Map<String, Map<Long, Long>> ROUTERS = new HashMap<>();

    private Network() {
    }

    static void routerAlive(ServerLevel level, BlockPos pos) {
        ROUTERS.computeIfAbsent(level.dimension().identifier().toString(), k -> new HashMap<>()).put(pos.asLong(), level.getGameTime());
    }

    static void routerGone(ServerLevel level, BlockPos pos) {
        Map<Long, Long> m = ROUTERS.get(level.dimension().identifier().toString());
        if (m != null) {
            m.remove(pos.asLong());
        }
    }

    public static void reset() {
        ROUTERS.clear();
    }

    public static String wifiName(BlockPos pos) {
        int h = (int)(pos.asLong() * -7046029254386353131L >>> 40);
        return String.format("Дом-%04X", h & 65535);
    }

    static long[] router(ServerLevel level, BlockPos at) {
        Map<Long, Long> m = ROUTERS.get(level.dimension().identifier().toString());
        if (m != null && !m.isEmpty()) {
            long now = level.getGameTime();
            long[] best = null;
            double bd = Double.MAX_VALUE;

            for (Entry<Long, Long> e : m.entrySet()) {
                if (now - e.getValue() <= 45L) {
                    BlockPos r = BlockPos.of(e.getKey());
                    double d = Math.hypot(r.getX() - at.getX(), r.getZ() - at.getZ());
                    if (d <= 24.0 && Math.abs(r.getY() - at.getY()) <= 12 && d < bd) {
                        bd = d;
                        best = new long[]{r.getX(), r.getY(), r.getZ(), Math.round(d)};
                    }
                }
            }

            return best;
        } else {
            return null;
        }
    }

    private static int radius(int type) {
        return switch (type) {
            case 0 -> 70;
            case 1 -> 90;
            case 2, 3, 5 -> 45;
            case 4 -> 30;
            case 6 -> 40;
            default -> 0;
        };
    }

    /** Мобильная связь в точке. Если поблизости разбомбили вышку, вся округа ловит на деление хуже, пока её не поднимут. */
    public static Network.Place mobile(ServerLevel level, BlockPos pos) {
        Network.Place at = usual(level, pos);
        boolean hit = at.level() > 1 && level.dimension() == Level.OVERWORLD && !com.mavmavcat.domkredit.rail.Country.foreignAt(pos.getX(), pos.getZ())
            && com.mavmavcat.domkredit.war.WarService.towerDown(level.getServer(), pos.getX(), pos.getZ(), 220.0);
        return hit ? new Network.Place(at.level() - 1, "Вышка неподалёку разбита — связь хуже обычного") : at;
    }

    private static Network.Place usual(ServerLevel level, BlockPos pos) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        double view = Double.MAX_VALUE;
        double town = Double.MAX_VALUE;
        double village = Double.MAX_VALUE;
        double lake = Double.MAX_VALUE;
        double camp = Double.MAX_VALUE;
        double quarry = Double.MAX_VALUE;
        double police = Double.MAX_VALUE;
        if (level.dimension() == Level.OVERWORLD) {
            for (RoadNet.Node n : RoadNet.get(level.getServer()).nodes) {
                int r = radius(n.type);
                if (r > 0) {
                    double d = Math.hypot(n.fx - x, n.fz - z);
                    if (!(d > r)) {
                        switch (n.type) {
                            case 0:
                                town = Math.min(town, d);
                                break;
                            case 1:
                                village = Math.min(village, d);
                                break;
                            case 2:
                                camp = Math.min(camp, d);
                                break;
                            case 3:
                                lake = Math.min(lake, d);
                                break;
                            case 4:
                                view = Math.min(view, d);
                                break;
                            case 5:
                                quarry = Math.min(quarry, d);
                                break;
                            default:
                                police = Math.min(police, d);
                        }
                    }
                }
            }
        }

        if (view < Double.MAX_VALUE) {
            return com.mavmavcat.domkredit.war.WarService.towerDown(level.getServer(), x, z, 60.0)
                ? new Network.Place(1, "Вышка разбита — связь еле дышит")
                : new Network.Place(4, "Смотровая вышка — отличная связь");
        }

        if (com.mavmavcat.domkredit.rail.CityLife.inCity(level, pos)) {
            return PowerGrid.nearHouse(level, pos, 0)
                ? new Network.Place(4, "Ваш дом в Штайнбурге — 5G ловит и тут")
                : new Network.Place(4, "Штайнбург — 5G на каждом углу");
        }

        if (level.dimension() == Level.OVERWORLD && com.mavmavcat.domkredit.rail.Country.foreignAt(x, z)) {
            return new Network.Place(4, "Эльдария — 5G вышки по всему краю");
        }

        if (y >= 140) {
            return new Network.Place(4, "Высоко в горах — отличная связь");
        }

        if (PowerGrid.nearHouse(level, pos, 6)) {
            return new Network.Place(3, "Дом — хорошая связь");
        }

        if (town < Double.MAX_VALUE) {
            return new Network.Place(3, "Посёлок — хорошая связь");
        }

        if (village < Double.MAX_VALUE) {
            return new Network.Place(3, "Деревня — хорошая связь");
        }

        if (police < Double.MAX_VALUE) {
            return new Network.Place(3, "У полиции — хорошая связь");
        }

        if (lake < Double.MAX_VALUE) {
            return new Network.Place(3, "Озеро — хорошая связь");
        }

        if (camp < Double.MAX_VALUE) {
            return new Network.Place(2, "Кемпинг в лесу — связь подвисает");
        }

        if (quarry < Double.MAX_VALUE) {
            return new Network.Place(2, "Карьер — связь средняя");
        }

        BlockPos spawn = level.getRespawnData().pos();
        return biomePlace(level.getBiome(pos), y, Math.hypot(spawn.getX() - x, spawn.getZ() - z));
    }

    public static Network.Place biomePlace(Holder<Biome> b, int y, double fromSpawn) {
        if (!b.is(BiomeTags.IS_FOREST) && !b.is(BiomeTags.IS_TAIGA) && !b.is(BiomeTags.IS_JUNGLE)) {
            if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_DEEP_OCEAN)) {
                return new Network.Place(1, "Море — связь еле ловит");
            } else if (b.is(BiomeTags.IS_MOUNTAIN) || y >= 110) {
                return y >= 110 ? new Network.Place(4, "Горы — отличная связь") : new Network.Place(3, "Горы — хорошая связь");
            } else if (b.is(Biomes.SWAMP) || b.is(Biomes.MANGROVE_SWAMP)) {
                return new Network.Place(2, "Болото — связь средняя");
            } else if (b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_BEACH)) {
                return new Network.Place(3, "Берег — хорошая связь");
            } else {
                return fromSpawn <= 600.0
                    ? new Network.Place(3, "Открытая местность — хорошая связь")
                    : new Network.Place(2, "Далеко от вышек — связь средняя");
            }
        } else {
            return y >= 110 ? new Network.Place(2, "Лес на высоте — связь средняя") : new Network.Place(1, "Лес — плохая связь");
        }
    }

    public static Network.Place underground(Network.Place p, int depth, boolean sky) {
        if (sky) {
            return p;
        } else if (depth >= 20) {
            return new Network.Place(0, "Глубоко под землёй — нет сети");
        } else if (depth >= 6) {
            int lv = Math.max(0, p.level() - 2);
            return new Network.Place(lv, lv == 0 ? "В пещере — нет сети" : "В пещере — связь слабая");
        } else {
            return p;
        }
    }

    private static Network.Place weather(ServerLevel level, Network.Place p, BlockPos pos) {
        int lv = p.level();
        String where = p.where();
        if (lv > 1 && DtekService.outageNow(level.getServer()) && !com.mavmavcat.domkredit.rail.Country.foreignAt(pos.getX() + 0.5, pos.getZ() + 0.5)) {
            lv--;
            where = where + "; отключение света — вышки на резерве";
        }

        if (lv > 1 && level.dimension() == Level.OVERWORLD && com.mavmavcat.domkredit.war.WarService.towerDown(level.getServer(), pos.getX(), pos.getZ(), 450.0)) {
            lv--;
            where = where + "; ближнюю вышку разбомбили";
        }

        if (lv > 1 && level.isThundering()) {
            lv--;
            where = where + "; гроза";
        }

        return new Network.Place(lv, where);
    }

    private static String type(int level) {
        return switch (level) {
            case 1 -> "E";
            case 2 -> "3G";
            case 3 -> "4G";
            case 4 -> "5G";
            default -> "—";
        };
    }

    public static Network.Signal signal(ServerPlayer p, boolean airplane) {
        RandomSource r = p.getRandom();
        if (airplane) {
            return new Network.Signal(0, "✈", "Режим полёта — связь выключена", "", 0, 0, 0.0);
        }

        ServerLevel level = p.level();
        BlockPos pos = p.blockPosition();
        long[] router = router(level, pos);
        if (router != null) {
            int lv = router[3] <= 16L ? 4 : 3;
            String name = wifiName(new BlockPos((int)router[0], (int)router[1], (int)router[2]));
            double mbps = lv == 4 ? 70.0 + r.nextDouble() * 30.0 : 35.0 + r.nextDouble() * 25.0;
            return new Network.Signal(
                lv, "Wi-Fi", "Wi-Fi «" + name + "» — " + (lv == 4 ? "отличный сигнал" : "сигнал хороший"), name, (int)router[3], 5 + r.nextInt(8), mbps
            );
        }

        if (level.dimension() != Level.OVERWORLD) {
            return new Network.Signal(0, "—", "Вне зоны покрытия (другой мир)", "", 0, 0, 0.0);
        }

        Network.Place place = mobile(level, pos);
        if (!level.canSeeSky(pos.above())) {
            int natural = level.getChunkSource()
                .getGenerator()
                .getBaseHeight(pos.getX(), pos.getZ(), Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
            place = underground(place, natural - pos.getY(), false);
        }

        if (MetroService.inMetro(p)) {
            place = new Network.Place(3, "Метро — 4G на станциях и в тоннелях");
        }

        String dead = RailService.deadZone(pos);
        if (dead != null) {
            place = new Network.Place(0, dead);
        }

        place = weather(level, place, pos);
        int lv = place.level();

        double mbps = switch (lv) {
            case 1 -> 0.08 + r.nextDouble() * 0.17;
            case 2 -> 1.5 + r.nextDouble() * 3.5;
            case 3 -> 15.0 + r.nextDouble() * 30.0;
            case 4 -> 60.0 + r.nextDouble() * 90.0;
            default -> 0.0;
        };

        int ping = switch (lv) {
            case 1 -> 450 + r.nextInt(451);
            case 2 -> 90 + r.nextInt(91);
            case 3 -> 35 + r.nextInt(26);
            case 4 -> 15 + r.nextInt(16);
            default -> 0;
        };
        return new Network.Signal(lv, type(lv), place.where(), "", 0, ping, mbps);
    }

    public static int[] coverage(ServerPlayer p) {
        ServerLevel level = p.level();
        int[] out = new int[81];
        BlockPos c = p.blockPosition();

        for (int j = 0; j < 9; j++) {
            for (int i = 0; i < 9; i++) {
                int x = c.getX() + (i - 4) * 24;
                int z = c.getZ() + (j - 4) * 24;
                if (level.dimension() != Level.OVERWORLD) {
                    out[j * 9 + i] = 0;
                } else if (!level.hasChunk(x >> 4, z >> 4)) {
                    out[j * 9 + i] = -1;
                } else {
                    int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    BlockPos at = new BlockPos(x, y, z);
                    out[j * 9 + i] = router(level, at) != null ? 5 : weather(level, mobile(level, at), at).level();
                }
            }
        }

        return out;
    }

    public record Place(int level, String where) {
    }

    public record Signal(int level, String type, String where, String wifi, int wifiDist, int ping, double mbps) {
        public boolean isWifi() {
            return !this.wifi.isEmpty();
        }
    }
}

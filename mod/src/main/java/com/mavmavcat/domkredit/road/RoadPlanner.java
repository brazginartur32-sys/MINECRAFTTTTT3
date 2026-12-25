package com.mavmavcat.domkredit.road;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureSet.StructureSelectionEntry;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

final class RoadPlanner {
    static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread th = new Thread(r, "domkredit-roads");
        th.setDaemon(true);
        th.setPriority(1);
        return th;
    });
    private final RoadTerrain t;
    private final RoadConfig cfg;
    private final List<int[]> houses;
    private final BlockPos spawn;
    private final long seed;
    private final Random rnd;
    private final RoadNet net = new RoadNet();
    final StringBuilder log = new StringBuilder();
    /** Охранные зоны: все деревни и наземные постройки вокруг (см. Zones). */
    private List<int[]> zones = new ArrayList<>();
    /** Площадки мест (кемпинг, озеро, смотровая, карьер, полиция, въезд в деревню): чужие дороги их объезжают. */
    private final List<int[]> sites = new ArrayList<>();
    /** Место, к которому сейчас тянем дорогу: его площадка — не препятствие. */
    private int skipSite = -1;
    private static final String[] VILLAGE_NAMES = new String[]{
        "Берёзовка", "Сосновка", "Ольховка", "Рябиновка", "Липовка", "Калиновка", "Заречье", "Подгорное", "Солнечное", "Малиновка", "Ивановка", "Родники"
    };
    private static final List<ResourceKey<Biome>> FORESTS = List.of(
        Biomes.FOREST,
        Biomes.FLOWER_FOREST,
        Biomes.BIRCH_FOREST,
        Biomes.OLD_GROWTH_BIRCH_FOREST,
        Biomes.TAIGA,
        Biomes.CHERRY_GROVE,
        Biomes.DARK_FOREST,
        Biomes.OLD_GROWTH_PINE_TAIGA,
        Biomes.OLD_GROWTH_SPRUCE_TAIGA,
        Biomes.SNOWY_TAIGA,
        Biomes.WINDSWEPT_FOREST,
        Biomes.SPARSE_JUNGLE,
        Biomes.JUNGLE,
        Biomes.MEADOW
    );
    private static final List<ResourceKey<Biome>> STONY = List.of(
        Biomes.WINDSWEPT_HILLS,
        Biomes.WINDSWEPT_GRAVELLY_HILLS,
        Biomes.STONY_SHORE,
        Biomes.STONY_PEAKS,
        Biomes.BADLANDS,
        Biomes.WOODED_BADLANDS,
        Biomes.ERODED_BADLANDS
    );
    private static final String[] CAMP_NAMES = new String[]{"Кемпинг «Сосновый бор»", "Кемпинг «Лесная поляна»", "Кемпинг «Три берёзы»"};
    private static final String[] LAKE_NAMES = new String[]{"Озеро Светлое", "Озеро Тихое", "Озеро Зеркальное"};
    private static final String[] RIVER_NAMES = new String[]{"Река Быстрая", "Река Тихая", "Речка Ясная"};
    private static final String[] VIEW_NAMES = new String[]{"Смотровая «Орлиная»", "Смотровая «Высокая»", "Смотровая «Закат»"};
    private LongOpenHashSet roadGrid;
    private int roadGridAt = -1;

    private RoadPlanner(ServerLevel level, RoadConfig cfg, List<int[]> houses, BlockPos spawn) {
        this.t = new RoadTerrain(level);
        this.cfg = cfg;
        this.houses = houses;
        this.spawn = spawn;
        this.seed = level.getSeed();
        this.rnd = new Random(this.seed ^ 24301L);
    }

    static CompletableFuture<RoadPlanner> start(ServerLevel level, RoadConfig cfg, List<int[]> houses, BlockPos spawn) {
        RoadPlanner p = new RoadPlanner(level, cfg, houses, spawn);
        return CompletableFuture.supplyAsync(() -> {
            p.run();
            return p;
        }, EXEC);
    }

    RoadNet result() {
        return this.net;
    }

    private void run() {
        long t0 = System.currentTimeMillis();
        this.net.seed = this.seed;
        this.zones = Zones.find(this.t.level, this.spawn.getX(), this.spawn.getZ(), this.cfg.radius + 500);
        this.net.zones.clear();
        this.net.zones.addAll(this.zones);
        this.net.zoned = true;
        long tz = System.currentTimeMillis();
        this.log.append("охранных зон ").append(this.zones.size()).append(" за ").append(tz - t0).append(" мс; ");
        int[] hub = this.findHub();
        this.net.hubX = hub[0];
        this.net.hubY = hub[1];
        this.net.hubZ = hub[2];
        RoadNet.Node town = this.net.addNode(0, "Кредитоград", hub[0], hub[1], hub[2]);
        this.log.append("город ").append(hub[0]).append(',').append(hub[1]).append(',').append(hub[2]);
        List<RoadPlanner.Place> villages = this.findVillages();
        long t1 = System.currentTimeMillis();
        this.log.append("; деревень найдено ").append(villages.size()).append(" за ").append(t1 - t0).append(" мс");
        List<RoadPlanner.Place> places = new ArrayList<>(villages);
        places.addAll(this.findCustom(places));
        long t2 = System.currentTimeMillis();
        this.log.append("; мест ").append(places.size()).append(" за ").append(t2 - t1).append(" мс");
        this.connect(town, places);
        long t3 = System.currentTimeMillis();
        this.rings();
        this.classify(town);
        long t4 = System.currentTimeMillis();

        for (RoadNet.Node n : this.net.nodes) {
            this.orient(n);
        }

        for (RoadNet.Node n : this.net.nodes) {
            if (n.type == 6) {
                int[] side = RoadSpots.policeSide(this.t, n, this.net.edges);
                if (side != null) {
                    n.fx = side[0];
                    n.fy = side[1];
                    n.fz = side[2];
                }
            }
        }

        RoadSigns.compute(this.net, this.cfg);
        this.net.ready = true;
        this.net.version = 1;
        this.log
            .append("; дороги ")
            .append(t3 - t2)
            .append(" мс, кольца ")
            .append(t4 - t3)
            .append(" мс; узлов ")
            .append(this.net.nodes.size())
            .append(", дорог ")
            .append(this.net.edges.size())
            .append(", знаков ")
            .append(this.net.signs.size())
            .append(", проб рельефа ")
            .append(this.t.cached())
            .append(", всего ")
            .append(System.currentTimeMillis() - t0)
            .append(" мс");
    }

    private int[] findHub() {
        int[] best = this.findHub(0, 72);
        if (best == null) {
            // Точка появления в деревне или у постройки: город ставим дальше, но не на чужих домах.
            best = this.findHub(80, 240);
        }

        if (best == null) {
            best = new int[]{this.spawn.getX(), this.t.surface(this.spawn.getX(), this.spawn.getZ()), this.spawn.getZ()};
        }

        return best;
    }

    private int[] findHub(int from, int to) {
        int[] best = null;
        double bestScore = Double.MAX_VALUE;
        List<int[]> pts = new ArrayList<>();

        for (int r = from; r <= to; r += 8) {
            int steps = r == 0 ? 1 : Math.max(12, r / 6);

            for (int a = 0; a < steps; a++) {
                double ang = (Math.PI * 2) * a / steps;
                int x = this.spawn.getX() + (int)Math.round(Math.cos(ang) * r);
                int z = this.spawn.getZ() + (int)Math.round(Math.sin(ang) * r);
                if (this.nearZone(x, z, 30)) {
                    continue;
                }

                for (int dx = -12; dx <= 12; dx += 6) {
                    for (int dz = -12; dz <= 12; dz += 6) {
                        pts.add(new int[]{x + dx, z + dz});
                    }
                }
            }
        }

        this.prefetch(pts);

        for (int r = from; r <= to; r += 8) {
            int steps = r == 0 ? 1 : Math.max(12, r / 6);

            for (int a = 0; a < steps; a++) {
                double ang = (Math.PI * 2) * a / steps;
                int x = this.spawn.getX() + (int)Math.round(Math.cos(ang) * r);
                int z = this.spawn.getZ() + (int)Math.round(Math.sin(ang) * r);
                if (!this.nearHouse(x, z, 30) && !this.nearZone(x, z, 30)) {
                    int min = Integer.MAX_VALUE;
                    int max = Integer.MIN_VALUE;
                    boolean wet = false;
                    List<Integer> hs = new ArrayList<>();

                    for (int dx = -12; dx <= 12; dx += 6) {
                        for (int dz = -12; dz <= 12; dz += 6) {
                            if (this.t.depth(x + dx, z + dz) > 0) {
                                wet = true;
                            }

                            int h = this.t.surface(x + dx, z + dz);
                            hs.add(h);
                            min = Math.min(min, h);
                            max = Math.max(max, h);
                        }
                    }

                    if (!wet) {
                        double score = (max - min) * 2 + r / 16.0;
                        if (score < bestScore) {
                            bestScore = score;
                            hs.sort(null);
                            best = new int[]{x, hs.get(hs.size() / 2), z};
                        }
                    }
                }
            }
        }

        return best;
    }

    private List<RoadPlanner.Place> findVillages() {
        List<RoadPlanner.Place> out = new ArrayList<>();
        if (this.cfg.villages <= 0) {
            return out;
        }

        // Только настоящие деревни: коробка из старта постройки, посчитанного как при генерации мира.
        List<int[]> found = new ArrayList<>();

        for (int[] z : this.zones) {
            if (z[4] == Zones.VILLAGE) {
                int x = (z[0] + z[2]) / 2;
                int zz = (z[1] + z[3]) / 2;
                double d = Math.hypot(x - this.net.hubX, zz - this.net.hubZ);
                if (!(d > this.cfg.radius) && !(d < 200.0)) {
                    found.add(new int[]{x, zz, (int)d, z[0], z[1], z[2], z[3]});
                }
            }
        }

        found.sort(Comparator.comparingInt(a -> a[2]));
        List<String> names = new ArrayList<>(List.of(VILLAGE_NAMES));
        Collections.shuffle(names, this.rnd);
        int gap = Zones.ROAD_MARGIN + 6;

        for (int[] v : found) {
            if (out.size() >= this.cfg.villages) {
                break;
            }

            int[] vb = new int[]{v[3], v[4], v[5], v[6]};
            double ang = Math.atan2(this.net.hubZ - v[1], this.net.hubX - v[0]);
            int ex = v[0];
            int ez = v[1];
            int r = 0;

            while (r < 400) {
                ex = v[0] + (int)Math.round(Math.cos(ang) * r);
                ez = v[1] + (int)Math.round(Math.sin(ang) * r);
                if (!this.nearZone(ex, ez, gap)) {
                    break;
                }

                r += 2;
            }

            int[] e = this.approach(ex, ez, 0, 16);
            if (e != null) {
                out.add(new RoadPlanner.Place(1, names.get(out.size() % names.size()), e[0], e[1], v[0], v[1]));
            }
        }

        return out;
    }

    private List<RoadPlanner.Place> findCustom(List<RoadPlanner.Place> taken) {
        List<RoadPlanner.Sample> land = new ArrayList<>();
        List<RoadPlanner.Sample> water = new ArrayList<>();
        int step = 40;
        List<int[]> pts = new ArrayList<>();

        for (int x = this.net.hubX - this.cfg.radius; x <= this.net.hubX + this.cfg.radius; x += step) {
            for (int z = this.net.hubZ - this.cfg.radius; z <= this.net.hubZ + this.cfg.radius; z += step) {
                if (Math.hypot(x - this.net.hubX, z - this.net.hubZ) <= this.cfg.radius) {
                    pts.add(new int[]{x, z});
                }
            }
        }

        this.prefetch(pts);

        for (int x = this.net.hubX - this.cfg.radius; x <= this.net.hubX + this.cfg.radius; x += step) {
            for (int z = this.net.hubZ - this.cfg.radius; z <= this.net.hubZ + this.cfg.radius; z += step) {
                double d = Math.hypot(x - this.net.hubX, z - this.net.hubZ);
                if (!(d > this.cfg.radius) && !this.nearHouse(x, z, 40) && !this.nearVillage(x, z, 60)) {
                    int h = this.t.surface(x, z);
                    int dep = this.t.depth(x, z);
                    RoadPlanner.Sample s = new RoadPlanner.Sample(
                        x, z, h, dep, d, Math.atan2(z - this.net.hubZ, x - this.net.hubX), this.t.biome(x, Math.max(h, this.t.sea), z)
                    );
                    if (dep > 0) {
                        water.add(s);
                    } else {
                        land.add(s);
                    }
                }
            }
        }

        pts = new ArrayList<>();

        for (RoadPlanner.Sample s : land) {
            if (!(s.dist() < 90.0)) {
                if (FORESTS.stream().anyMatch(s.biome()::is) || s.dist() <= 190.0) {
                    for (int r : new int[]{10, 12}) {
                        pts.add(new int[]{s.x() + r, s.z()});
                        pts.add(new int[]{s.x() - r, s.z()});
                        pts.add(new int[]{s.x(), s.z() + r});
                        pts.add(new int[]{s.x(), s.z() - r});
                    }
                }

                if (s.h() >= this.t.sea + 24) {
                    for (int d = 0; d < 8; d++) {
                        double a = (Math.PI / 4) * d;
                        pts.add(new int[]{s.x() + (int)Math.round(Math.cos(a) * 40.0), s.z() + (int)Math.round(Math.sin(a) * 40.0)});
                    }
                }
            }
        }

        this.prefetch(pts);
        List<RoadPlanner.Place> chosen = new ArrayList<>();
        List<double[]> used = new ArrayList<>();

        for (RoadPlanner.Place p : taken) {
            used.add(new double[]{Math.atan2(p.fz() - this.net.hubZ, p.fx() - this.net.hubX), p.fx(), p.fz()});
        }

        int slots = this.cfg.maxPlaces - taken.size();
        int[] order = new int[]{6, 2, 3, 4, 5, 2, 3, 4, 2};
        Map<Integer, Integer> count = new HashMap<>();

        for (int type : order) {
            if (chosen.size() >= slots) {
                break;
            }

            RoadPlanner.Place p = this.pick(type, land, water, used, count.getOrDefault(type, 0));
            if (p != null) {
                chosen.add(p);
                count.merge(type, 1, Integer::sum);
                used.add(new double[]{Math.atan2(p.fz() - this.net.hubZ, p.fx() - this.net.hubX), p.fx(), p.fz()});
            }
        }

        return chosen;
    }

    private RoadPlanner.Place pick(int type, List<RoadPlanner.Sample> land, List<RoadPlanner.Sample> water, List<double[]> used, int nth) {
        RoadPlanner.Sample best = null;
        double bestScore = Double.MAX_VALUE;
        int[] shore = null;
        List<RoadPlanner.Sample> pool = type == 3 ? water : land;

        double ideal = switch (type) {
            case 2 -> 420.0;
            case 3 -> 380.0;
            case 4 -> 520.0;
            default -> 600.0;
            case 6 -> 130.0;
        };
        Iterator fx = pool.iterator();

        while (true) {
            RoadPlanner.Sample s;
            boolean var33;
            label127:
            while (true) {
                if (!fx.hasNext()) {
                    if (best == null) {
                        return null;
                    }

                    int fxx = best.x();
                    int fz = best.z();
                    if (type == 4) {
                        int[] top = RoadSpots.summit(this.t, fxx, fz, 20);
                        fxx = top[0];
                        fz = top[2];
                    }

                    boolean river = false;
                    if (type == 3 && shore != null) {
                        river = best.biome().is(BiomeTags.IS_RIVER);
                        fxx = shore[0];
                        fz = shore[1];
                    }

                    if (this.nearZone(fxx, fz, 40)) {
                        // Место сдвинулось к вершине/берегу и попало к деревне или постройке — не строим.
                        return null;
                    }

                    int[] e = this.approach(fxx, fz, type == 6 ? 20 : 24, 8);
                    if (e == null) {
                        return null;
                    }
                    String name = switch (type) {
                        case 2 -> CAMP_NAMES[nth % CAMP_NAMES.length];
                        case 3 -> (river ? RIVER_NAMES : LAKE_NAMES)[nth % 3];
                        case 4 -> VIEW_NAMES[nth % VIEW_NAMES.length];
                        default -> nth == 0 ? "Карьер «Каменный»" : "Карьер «Гранитный»";
                        case 6 -> "Полиция";
                    };
                    return new RoadPlanner.Place(type, name, e[0], e[1], fxx, fz);
                }

                s = (RoadPlanner.Sample)fx.next();
                if (type == 6 ? !(s.dist() < 90.0) && !(s.dist() > 190.0) : !(s.dist() < 220.0)) {
                    boolean far = true;

                    for (double[] u : used) {
                        if (Math.hypot(u[1] - s.x(), u[2] - s.z()) < 160.0) {
                            far = false;
                            break;
                        }
                    }

                    if (far) {
                        switch (type) {
                            case 2:
                                if (FORESTS.stream().anyMatch(s.biome()::is) && this.flat(s.x(), s.z(), 12, 3)) {
                                    var33 = true;
                                    break label127;
                                }

                                var33 = false;
                                break label127;
                            case 3:
                                if (s.depth() >= 2 && !s.biome().is(BiomeTags.IS_OCEAN)) {
                                    var33 = true;
                                    break label127;
                                }

                                var33 = false;
                                break label127;
                            case 4:
                                if (s.h() >= this.t.sea + 24 && this.prominent(s.x(), s.z(), s.h())) {
                                    var33 = true;
                                    break label127;
                                }

                                var33 = false;
                                break label127;
                            case 5:
                            default:
                                var33 = (STONY.stream().anyMatch(s.biome()::is) || s.h() >= this.t.sea + 10) && !FORESTS.stream().anyMatch(s.biome()::is);
                                break label127;
                            case 6:
                                var33 = this.flat(s.x(), s.z(), 10, 2);
                                break label127;
                        }
                    }
                }
            }

            boolean fits = var33;
            if (fits) {
                double crowd = 0.0;

                for (double[] u : used) {
                    double da = Math.abs(Math.atan2(Math.sin(s.angle() - u[0]), Math.cos(s.angle() - u[0])));
                    crowd += Math.max(0.0, (0.7 - da) / 0.7);
                }

                double score = Math.abs(s.dist() - ideal) / 300.0 + crowd * 0.6 + (type == 4 ? -(s.h() - this.t.sea) / 200.0 : 0.0);
                if (!(score >= bestScore)) {
                    if (type == 3) {
                        int[] sh = this.shore(s.x(), s.z());
                        if (sh == null) {
                            continue;
                        }

                        shore = sh;
                    }

                    best = s;
                    bestScore = score;
                }
            }
        }
    }

    private int[] shore(int x, int z) {
        double dx = this.net.hubX - x;
        double dz = this.net.hubZ - z;
        double l = Math.hypot(dx, dz);

        for (int i = 2; i <= 90; i += 2) {
            int px = x + (int)Math.round(dx / l * i);
            int pz = z + (int)Math.round(dz / l * i);
            if (this.t.depth(px, pz) == 0) {
                return new int[]{px, pz};
            }
        }

        return null;
    }

    private boolean flat(int x, int z, int r, int tol) {
        int h = this.t.surface(x, z);
        return Math.abs(this.t.surface(x + r, z) - h) <= tol
            && Math.abs(this.t.surface(x - r, z) - h) <= tol
            && Math.abs(this.t.surface(x, z + r) - h) <= tol
            && Math.abs(this.t.surface(x, z - r) - h) <= tol
            && this.t.depth(x + r, z) == 0
            && this.t.depth(x - r, z) == 0
            && this.t.depth(x, z + r) == 0
            && this.t.depth(x, z - r) == 0;
    }

    private boolean prominent(int x, int z, int h) {
        int sum = 0;

        for (int d = 0; d < 8; d++) {
            double a = (Math.PI / 4) * d;
            sum += this.t.surface(x + (int)Math.round(Math.cos(a) * 40.0), z + (int)Math.round(Math.sin(a) * 40.0));
        }

        return sum / 8 <= h - 10;
    }

    private int[] approach(int x, int z, int dist, int spread) {
        double base = Math.atan2(this.net.hubZ - z, this.net.hubX - x);
        List<int[]> pts = new ArrayList<>();

        for (int k = 0; k < 9; k++) {
            double a = base + (k == 0 ? 0.0 : (k + 1) / 2 * 0.35 * (k % 2 == 0 ? 1 : -1));

            for (int r = dist; r <= dist + spread; r += 4) {
                int px = x + (int)Math.round(Math.cos(a) * r);
                int pz = z + (int)Math.round(Math.sin(a) * r);
                pts.add(new int[]{px, pz});
                pts.add(new int[]{px + 5, pz});
                pts.add(new int[]{px - 5, pz});
                pts.add(new int[]{px, pz + 5});
                pts.add(new int[]{px, pz - 5});
            }
        }

        this.prefetch(pts);

        // Сначала ищем по-настоящему ровное место под всю площадку (парковка 12×13 блоков),
        // чтобы она не висела над обрывом на подпорной стенке; не нашлось — как раньше.
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 9; k++) {
                double a = base + (k == 0 ? 0.0 : (k + 1) / 2 * 0.35 * (k % 2 == 0 ? 1 : -1));

                for (int r = dist; r <= dist + spread; r += 4) {
                    int px = x + (int)Math.round(Math.cos(a) * r);
                    int pz = z + (int)Math.round(Math.sin(a) * r);
                    if (this.t.depth(px, pz) == 0
                        && this.flat(px, pz, 5, 2)
                        && (pass == 1 || this.flat(px, pz, 10, 3) && this.flat(px, pz, 14, 4))
                        && !this.nearHouse(px, pz, 12)
                        && !this.nearZone(px, pz, Zones.ROAD_MARGIN + 2)) {
                        return new int[]{px, pz};
                    }
                }
            }
        }

        return null;
    }

    private void prefetch(List<int[]> pts) {
        int[] xs = new int[pts.size()];
        int[] zs = new int[pts.size()];

        for (int i = 0; i < pts.size(); i++) {
            xs[i] = pts.get(i)[0];
            zs[i] = pts.get(i)[1];
        }

        this.t.prefetch(xs, zs, xs.length);
    }

    private boolean nearHouse(int x, int z, int margin) {
        for (int[] b : this.houses) {
            if (x >= b[0] - margin && x <= b[2] + margin && z >= b[1] - margin && z <= b[3] + margin) {
                return true;
            }
        }

        return false;
    }

    private boolean nearVillage(int x, int z, int r) {
        return this.nearZone(x, z, r);
    }

    /** Отступ чужих дорог от площадки места: полотно + откосы. */
    static final int SITE_MARGIN = 10;

    private boolean inSite(int x, int z, int r) {
        for (int i = 0; i < this.sites.size(); i++) {
            int[] b = this.sites.get(i);
            if (i != this.skipSite) {
                if (x >= b[0] - r && x <= b[2] + r && z >= b[1] - r && z <= b[3] + r) {
                    return true;
                }
            } else if (b.length >= 8 && x >= b[4] - 1 && x <= b[6] + 1 && z >= b[5] - 1 && z <= b[7] + 1) {
                // своя дорога подходит к парковке (она в 20+ блоках от центра), но не через само место:
                // костёр, столы, вышку, карьер — без большого отступа, иначе закроется и сама парковка
                return true;
            }
        }

        return false;
    }

    /** Рядом деревня или другая постройка мира (с отступом r от её коробки). */
    private boolean nearZone(int x, int z, int r) {
        return Zones.near(this.zones, x, z, r) != null;
    }

    private RoadPath.Params params() {
        RoadPath.Params p = new RoadPath.Params();
        p.seaMax = this.cfg.seaBridgeMax;
        p.cx = this.net.hubX;
        p.cz = this.net.hubZ;
        p.bound = this.cfg.radius + 300;
        return p;
    }

    private boolean blocked(int x, int z) {
        return this.nearHouse(x, z, 6) || this.nearZone(x, z, Zones.ROAD_MARGIN) || this.inSite(x, z, SITE_MARGIN);
    }

    private boolean nearRoad(int x, int z) {
        if (Math.hypot(x - this.net.hubX, z - this.net.hubZ) <= 20.0) {
            return false;
        }

        if (this.roadGrid == null || this.roadGridAt != this.net.nextEdge) {
            this.roadGrid = new LongOpenHashSet();

            for (RoadNet.Edge e : this.net.edges) {
                for (int i = 0; i < e.n(); i += 2) {
                    int cx = Math.floorDiv((int)Math.floor(e.xs[i]), 4);
                    int cz = Math.floorDiv((int)Math.floor(e.zs[i]), 4);

                    for (int dx = -2; dx <= 2; dx++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            this.roadGrid.add(ChunkPos.asLong(cx + dx, cz + dz));
                        }
                    }
                }
            }

            this.roadGridAt = this.net.nextEdge;
        }

        return this.roadGrid.contains(ChunkPos.asLong(Math.floorDiv(x, 4), Math.floorDiv(z, 4)));
    }

    private void connect(RoadNet.Node town, List<RoadPlanner.Place> places) {
        places.sort(Comparator.comparingDouble(px -> Math.hypot(px.ex() - this.net.hubX, px.ez() - this.net.hubZ)));
        // Площадки всех мест известны заранее: дорога к одному месту не пройдёт через кемпинг или карьер другого.
        this.sites.clear();
        for (RoadPlanner.Place p : places) {
            this.sites.add(new int[]{
                Math.min(p.ex(), p.fx()) - 14, Math.min(p.ez(), p.fz()) - 14, Math.max(p.ex(), p.fx()) + 14, Math.max(p.ez(), p.fz()) + 14,
                p.fx() - 11, p.fz() - 11, p.fx() + 11, p.fz() + 11
            });
        }

        int idx = -1;
        for (RoadPlanner.Place p : places) {
            idx++;
            this.skipSite = idx;
            int ey = this.t.surface(p.ex(), p.ez());
            RoadNet.Node end = this.net.addNode(p.type(), p.name(), p.ex(), ey, p.ez());
            end.fx = p.fx();
            end.fz = p.fz();
            end.fy = this.t.surface(p.fx(), p.fz());
            if (!this.attach(end)) {
                this.net.nodes.remove(end);
                this.log.append("; не проехать к «").append(p.name()).append('»');
                this.sites.set(idx, new int[]{0, 0, -1, -1, 0, 0, -1, -1});
            }
        }

        this.skipSite = -1;
    }

    private boolean attach(RoadNet.Node end) {
        List<RoadPlanner.Target> cands = new ArrayList<>();
        Map<Integer, Double> hubDist = this.distances(this.net.nodes.get(0).id);

        for (RoadNet.Node n : this.net.nodes) {
            if (n != end && (n.type == 0 || n.type == 8 || n.type == 6 || n.type == 1)) {
                double d = Math.hypot(n.x - end.x, n.z - end.z);
                cands.add(new RoadPlanner.Target(n.id, -1, -1, n.x, n.z, this.top(n), d + 0.1 * hubDist.getOrDefault(n.id, 0.0)));
            }
        }

        for (RoadNet.Edge e : this.net.edges) {
            if (e.cls != 2) {
                double base = Math.min(hubDist.getOrDefault(e.a, 0.0), hubDist.getOrDefault(e.b, 0.0));

                for (int i = 30; i < e.n() - 30; i += 24) {
                    if (e.kind[i] == 0 && !nearBridge(e, i, 10) && !this.nearZone(Math.round(e.xs[i]), Math.round(e.zs[i]), Zones.ROAD_MARGIN + 4)) {
                        double d = Math.hypot(e.xs[i] - end.x, e.zs[i] - end.z);
                        cands.add(new RoadPlanner.Target(-1, e.id, i, Math.round(e.xs[i]), Math.round(e.zs[i]), e.top(i), d + 0.1 * (base + i)));
                    }
                }
            }
        }

        cands.sort(Comparator.comparingDouble(RoadPlanner.Target::score));

        for (int k = 0; k < Math.min(3, cands.size()); k++) {
            RoadPlanner.Target c = cands.get(k);
            RoadPath.Params p = this.params();
            p.maxNodes = (int)Math.max(30000.0, Math.min(60000.0, Math.hypot(c.x() - end.x, c.z() - end.z) * 60.0));
            List<int[]> path = RoadPath.search(this.t, this::blocked, c.x(), c.z(), end.x, end.z, p);
            if (path == null && p.allowSea && !p.exhausted) {
                p.allowSea = false;
                path = RoadPath.search(this.t, this::blocked, c.x(), c.z(), end.x, end.z, p);
            }

            if (path != null) {
                path = RoadPath.straighten(this.t, this::blocked, this::nearRoad, path, p);
                if (RoadNet.parking(end.type)) {
                    path = this.straightIn(path, end);
                }

                float[][] line = RoadPath.smooth(path);
                int[] cut = this.lastContact(line, c.x(), c.z());
                double y0;
                RoadNet.Node from;
                if (cut != null) {
                    RoadNet.Edge ce = this.net.edge(cut[1]);
                    y0 = ce.top(cut[2]);
                    float ax = ce.xs[cut[2]];
                    float az = ce.zs[cut[2]];
                    from = this.net.split(ce, cut[2]);
                    line = tail(line, cut[0], ax, az, false);
                } else if (c.edge() >= 0) {
                    from = this.net.split(this.net.edge(c.edge()), c.at());
                    y0 = c.y();
                } else {
                    from = this.net.node(c.node());
                    y0 = c.y();
                }

                if (line[0].length >= 4) {
                    RoadNet.Edge edge = new RoadNet.Edge();
                    edge.cls = 1;
                    edge.xs = line[0];
                    edge.zs = line[1];
                    int pin0 = from.type == 0 ? 12 : 7;
                    RoadPath.profile(this.t, edge, y0, end.y, pin0, 3, this.seaDeck());
                    this.flatten(from, y0);
                    this.net.addEdge(edge, from.id, end.id);
                    if (RoadNet.nature(end.type)) {
                        this.trailhead(edge, end);
                    }

                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Последние 14 блоков дороги к парковке — прямо вдоль одной из сторон света. Сторону берём ту, с которой дорога и пришла,
     * а если к ней пришлось бы разворачиваться и ехать обратно вдоль самой себя — другую.
     */
    private List<int[]> straightIn(List<int[]> path, RoadNet.Node end) {
        int n = path.size();
        if (n < 3) {
            return path;
        }

        int[] e = path.get(n - 1);
        int[] back = path.get(Math.max(0, n - 4));
        double dx = e[0] - back[0];
        double dz = e[1] - back[1];
        int ux = 0;
        int uz = 0;
        if (Math.abs(dx) >= Math.abs(dz)) {
            ux = dx >= 0.0 ? 1 : -1;
        } else {
            uz = dz >= 0.0 ? 1 : -1;
        }

        List<int[]> out = new ArrayList<>();

        for (int i = 0; i < n - 1; i++) {
            int[] q = path.get(i);
            if (i <= 0 || !(Math.hypot(q[0] - e[0], q[1] - e[1]) < 16.0)) {
                out.add(q);
            }
        }

        int[] best = null;
        double least = Double.MAX_VALUE;
        for (int[] u : new int[][]{{ux, uz}, {uz, ux}, {-uz, -ux}, {-ux, -uz}}) {
            int[] p = new int[]{e[0] - u[0] * 14, e[1] - u[1] * 14};
            double w = awkward(out, p, e) + (this.blocked(p[0], p[1]) ? 400.0 : 0.0) + (this.t.depth(p[0], p[1]) > 0 ? 60.0 : 0.0);
            if (u[0] == ux && u[1] == uz) {
                w -= 25.0;
            }

            if (w < least) {
                least = w;
                best = p;
            }
        }

        out.add(best);
        out.add(e);
        return out;
    }

    /** Насколько неудобен подъезд: лишний путь, крутые повороты, полотно ложится на уже пройденную дорогу. */
    private static double awkward(List<int[]> done, int[] p, int[] e) {
        int[] a = done.get(done.size() - 1);
        double w = Math.hypot(p[0] - a[0], p[1] - a[1]) + 40.0 * turn(a, p, e);
        if (done.size() > 1) {
            w += 40.0 * turn(done.get(done.size() - 2), a, p);
        }

        double near = Double.MAX_VALUE;
        for (int i = 1; i < done.size(); i++) {
            int[] b = done.get(i - 1);
            int[] c = done.get(i);
            double len = Math.hypot(c[0] - b[0], c[1] - b[1]);
            for (double t = 0.0; t <= len; t += 2.0) {
                double x = b[0] + (c[0] - b[0]) * t / Math.max(1.0, len);
                double z = b[1] + (c[1] - b[1]) * t / Math.max(1.0, len);
                if (Math.hypot(x - a[0], z - a[1]) > 14.0) {
                    near = Math.min(near, Math.min(toLine(x, z, a, p), toLine(x, z, p, e)));
                }
            }
        }

        return near < 12.0 ? w + 100.0 + (12.0 - near) * 20.0 : w;
    }

    /** 0 — прямо, 1 — поперёк, 2 — разворот. */
    private static double turn(int[] a, int[] b, int[] c) {
        double x0 = b[0] - a[0];
        double z0 = b[1] - a[1];
        double x1 = c[0] - b[0];
        double z1 = c[1] - b[1];
        double l = Math.hypot(x0, z0) * Math.hypot(x1, z1);
        return l < 1.0E-6 ? 0.0 : 1.0 - (x0 * x1 + z0 * z1) / l;
    }

    private static double toLine(double x, double z, int[] a, int[] b) {
        double dx = b[0] - a[0];
        double dz = b[1] - a[1];
        double l = dx * dx + dz * dz;
        double t = l < 1.0E-6 ? 0.0 : Math.max(0.0, Math.min(1.0, ((x - a[0]) * dx + (z - a[1]) * dz) / l));
        return Math.hypot(x - a[0] - dx * t, z - a[1] - dz * t);
    }

    private static boolean nearBridge(RoadNet.Edge e, int i, int r) {
        for (int k = Math.max(0, i - r); k <= Math.min(e.n() - 1, i + r); k++) {
            if (e.kind[k] != 0) {
                return true;
            }
        }

        return false;
    }

    private double top(RoadNet.Node n) {
        Iterator var2 = this.net.edgesOf(n.id).iterator();
        if (var2.hasNext()) {
            RoadNet.Edge e = (RoadNet.Edge)var2.next();
            return e.a == n.id ? e.top(0) : e.top(e.n() - 1);
        } else {
            return n.y;
        }
    }

    private void flatten(RoadNet.Node j, double y) {
        if (j.type != 0) {
            for (RoadNet.Edge e : this.net.edgesOf(j.id)) {
                int n = e.n();
                if (e.a == j.id) {
                    RoadPath.repin(e, 0, Math.min(n - 1, 6), y);
                }

                if (e.b == j.id) {
                    RoadPath.repin(e, Math.max(0, n - 7), n - 1, y);
                }
            }
        }
    }

    private int[] onNet(double x, double z, double within) {
        double best = within * within;
        int be = -1;
        int bi = -1;

        for (RoadNet.Edge e : this.net.edges) {
            if (e.cls != 2) {
                for (int i = 0; i < e.n(); i++) {
                    double dx = e.xs[i] - x;
                    double dz = e.zs[i] - z;
                    double d = dx * dx + dz * dz;
                    if (d < best && e.kind[i] == 0 && !nearBridge(e, i, 10)) {
                        best = d;
                        be = e.id;
                        bi = i;
                    }
                }
            }
        }

        return be < 0 ? null : new int[]{be, bi};
    }

    private int[] lastContact(float[][] line, int sx, int sz) {
        int n = line[0].length;

        for (int q = n - 26; q >= 3; q--) {
            float x = line[0][q];
            float z = line[1][q];
            if (!(Math.hypot(x - this.net.hubX, z - this.net.hubZ) < 14.0)) {
                // 5 блоков, а не 2,5: новая дорога, идущая вплотную вдоль старой, тоже обрезается — иначе их
                // обочины и откосы наползают друг на друга ступенями (развилка «ёлочкой» на склоне).
                int[] on = this.onNet(x, z, 5.0);
                if (on != null) {
                    RoadNet.Edge e = this.net.edge(on[0]);
                    if (!(Math.hypot(e.xs[on[1]] - sx, e.zs[on[1]] - sz) < 10.0)) {
                        return new int[]{q, on[0], on[1]};
                    }
                }
            }
        }

        return null;
    }

    private static float[][] tail(float[][] line, int q, float ax, float az, boolean reverse) {
        List<double[]> pts = new ArrayList<>();
        int n = line[0].length;
        if (!reverse) {
            pts.add(new double[]{ax, az});

            for (int i = q + 1; i < n; i++) {
                pts.add(new double[]{line[0][i], line[1][i]});
            }
        } else {
            for (int i = 0; i < q; i++) {
                pts.add(new double[]{line[0][i], line[1][i]});
            }

            pts.add(new double[]{ax, az});
        }

        return pts.size() < 2 ? new float[][]{new float[0], new float[0]} : RoadPath.resample(pts, 1.0);
    }

    private int seaDeck() {
        return 7;
    }

    private void trailhead(RoadNet.Edge edge, RoadNet.Node end) {
        int n = edge.n();
        int dirt = (int)Math.max(40.0, Math.min(140.0, n * 0.45));
        int at = n - dirt;
        RoadNet.Node th = this.net.split(edge, Math.max(0, at));
        if (th.id == edge.a) {
            edge.cls = 2;
        } else {
            th.type = 9;
            th.name = "Природная зона";

            for (RoadNet.Edge e : this.net.edges) {
                if (e.a == th.id && e.b == end.id) {
                    e.cls = 2;
                }
            }
        }
    }

    private void rings() {
        List<RoadNet.Node> hubs = new ArrayList<>();

        for (RoadNet.Node n : this.net.nodes) {
            if (n.type == 0 || n.type == 8 || n.type == 6 || n.type == 1) {
                hubs.add(n);
            }
        }

        List<double[]> pairs = new ArrayList<>();

        for (int i = 0; i < hubs.size(); i++) {
            Map<Integer, Double> dist = this.distances(hubs.get(i).id);

            for (int j = i + 1; j < hubs.size(); j++) {
                RoadNet.Node a = hubs.get(i);
                RoadNet.Node b = hubs.get(j);
                double s = Math.hypot(a.x - b.x, a.z - b.z);
                double g = dist.getOrDefault(b.id, Double.MAX_VALUE);
                if (s >= 150.0 && s <= 800.0 && g / s > 1.4 && !this.overSea(a, b)) {
                    pairs.add(new double[]{g / s, a.id, b.id});
                }
            }
        }

        pairs.sort((px, q) -> Double.compare(q[0], px[0]));
        int added = 0;
        int tried = 0;

        for (double[] pr : pairs) {
            if (added >= 2 || tried >= 2) {
                break;
            }

            RoadNet.Node a = this.net.node((int)pr[1]);
            RoadNet.Node b = this.net.node((int)pr[2]);
            double g = this.distances(a.id).getOrDefault(b.id, Double.MAX_VALUE);
            if (!(g / Math.hypot(a.x - b.x, a.z - b.z) <= 1.4)) {
                tried++;
                RoadPath.Params p = this.params();
                p.allowSea = false;
                p.maxNodes = 15000;
                List<int[]> path = RoadPath.search(this.t, this::blocked, a.x, a.z, b.x, b.z, p);
                if (path != null) {
                    path = RoadPath.straighten(this.t, this::blocked, this::nearRoad, path, p);
                    float[][] line = RoadPath.smooth(path);
                    int n = line[0].length;
                    int[] s0 = this.overlapRun(line, false, a.x, a.z);
                    int[] s1 = this.overlapRun(line, true, b.x, b.z);
                    int k0 = s0 == null ? 0 : s0[0];
                    int k1 = s1 == null ? n - 1 : s1[0];
                    if (k1 - k0 >= 60) {
                        boolean crosses = false;

                        for (int q = k0 + 10; q <= k1 - 10 && !crosses; q++) {
                            if (Math.hypot(line[0][q] - this.net.hubX, line[1][q] - this.net.hubZ) >= 14.0 && this.onNet(line[0][q], line[1][q], 3.0) != null) {
                                crosses = true;
                            }
                        }

                        if (!crosses) {
                            RoadNet.Node from = a;
                            double y0 = this.top(a);
                            float ax = line[0][0];
                            float az = line[1][0];
                            if (s0 != null) {
                                RoadNet.Edge e = this.net.edge(s0[1]);
                                y0 = e.top(s0[2]);
                                ax = e.xs[s0[2]];
                                az = e.zs[s0[2]];
                                from = this.net.split(e, s0[2]);
                            }

                            RoadNet.Node to = b;
                            double y1 = this.top(b);
                            float bx = line[0][n - 1];
                            float bz = line[1][n - 1];
                            if (s1 != null) {
                                int[] on = this.onNet(line[0][k1], line[1][k1], 3.0);
                                if (on != null) {
                                    RoadNet.Edge e = this.net.edge(on[0]);
                                    y1 = e.top(on[1]);
                                    bx = e.xs[on[1]];
                                    bz = e.zs[on[1]];
                                    to = this.net.split(e, on[1]);
                                }
                            }

                            if (from.id != to.id) {
                                List<double[]> pts = new ArrayList<>();
                                pts.add(new double[]{ax, az});

                                for (int q = k0 + 1; q < k1; q++) {
                                    pts.add(new double[]{line[0][q], line[1][q]});
                                }

                                pts.add(new double[]{bx, bz});
                                float[][] ring = RoadPath.resample(pts, 1.0);
                                RoadNet.Edge edge = new RoadNet.Edge();
                                edge.cls = 1;
                                edge.xs = ring[0];
                                edge.zs = ring[1];
                                RoadPath.profile(this.t, edge, y0, y1, from.type == 0 ? 12 : 7, to.type == 0 ? 12 : 7, this.seaDeck());
                                this.flatten(from, y0);
                                this.flatten(to, y1);
                                this.net.addEdge(edge, from.id, to.id);
                                added++;
                            }
                        }
                    }
                }
            }
        }

        this.log.append("; колец ").append(added);
    }

    private boolean overSea(RoadNet.Node a, RoadNet.Node b) {
        double len = Math.hypot(a.x - b.x, a.z - b.z);
        int steps = Math.max(2, (int)(len / 16.0));
        int sea = 0;

        for (int k = 1; k < steps; k++) {
            int x = (int)Math.round(a.x + (double)((b.x - a.x) * k) / steps);
            int z = (int)Math.round(a.z + (double)((b.z - a.z) * k) / steps);
            if (this.t.depth(x, z) >= 5) {
                sea++;
            }
        }

        return sea * 4 > steps;
    }

    private int[] overlapRun(float[][] line, boolean fromEnd, int sx, int sz) {
        int n = line[0].length;
        int[] best = null;

        for (int k = 1; k < n / 2; k++) {
            int q = fromEnd ? n - 1 - k : k;
            float x = line[0][q];
            float z = line[1][q];
            if (!(Math.hypot(x - this.net.hubX, z - this.net.hubZ) < 14.0)) {
                int[] on = this.onNet(x, z, 2.5);
                if (on == null) {
                    if (!(Math.hypot(x - sx, z - sz) < 10.0)) {
                        break;
                    }
                } else {
                    RoadNet.Edge e = this.net.edge(on[0]);
                    if (Math.hypot(e.xs[on[1]] - sx, e.zs[on[1]] - sz) >= 10.0) {
                        best = new int[]{q, on[0], on[1]};
                    }
                }
            }
        }

        return best;
    }

    private void classify(RoadNet.Node town) {
        Map<Integer, Integer> via = new HashMap<>();
        this.distances(town.id, via);

        for (RoadNet.Node n : this.net.nodes) {
            if (n.type == 1) {
                int cur = n.id;
                int guard = 0;

                while (via.containsKey(cur) && guard++ < 200) {
                    RoadNet.Edge e = this.net.edge(via.get(cur));
                    if (e == null) {
                        break;
                    }

                    if (e.cls != 2) {
                        e.cls = 0;
                    }

                    cur = e.a == cur ? e.b : e.a;
                }
            }
        }
    }

    private void orient(RoadNet.Node n) {
        for (RoadNet.Edge e : this.net.edges) {
            if (e.b == n.id && e.n() > 3) {
                int k = e.n() - 1;
                n.dir = yaw(e.xs[k] - e.xs[k - 3], e.zs[k] - e.zs[k - 3]);
                break;
            }

            if (e.a == n.id && e.n() > 3) {
                n.dir = yaw(e.xs[0] - e.xs[3], e.zs[0] - e.zs[3]);
                break;
            }
        }

        if (RoadNet.parking(n.type)) {
            n.dir = Math.round(n.dir / 90.0F) * 90.0F;
        }
    }

    static float yaw(double dx, double dz) {
        return (float)Math.toDegrees(Math.atan2(-dx, dz));
    }

    Map<Integer, Double> distances(int from) {
        return this.distances(from, new HashMap<>());
    }

    Map<Integer, Double> distances(int from, Map<Integer, Integer> via) {
        Map<Integer, Double> dist = new HashMap<>();
        PriorityQueue<double[]> q = new PriorityQueue<>(Comparator.comparingDouble(a -> a[0]));
        dist.put(from, 0.0);
        q.add(new double[]{0.0, from});

        while (!q.isEmpty()) {
            double[] cur = q.poll();
            int u = (int)cur[1];
            if (!(cur[0] > dist.getOrDefault(u, Double.MAX_VALUE))) {
                for (RoadNet.Edge e : this.net.edges) {
                    if (e.a == u || e.b == u) {
                        int v = e.a == u ? e.b : e.a;
                        double nd = cur[0] + e.length();
                        if (nd < dist.getOrDefault(v, Double.MAX_VALUE)) {
                            dist.put(v, nd);
                            via.put(v, e.id);
                            q.add(new double[]{nd, v});
                        }
                    }
                }
            }
        }

        return dist;
    }

    private record Place(int type, String name, int ex, int ez, int fx, int fz) {
    }

    private record Sample(int x, int z, int h, int depth, double dist, double angle, Holder<Biome> biome) {
    }

    private record Target(int node, int edge, int at, int x, int z, double y, double score) {
    }
}

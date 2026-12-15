package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.metro.MetroLine;
import com.mavmavcat.domkredit.metro.MetroNet;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailNet;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.material.MapColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Проверка конфликтов построек мода с деревнями (включается -Ddkm.conflictTest).
 * Мир с сидом dkm.seed: точку появления переносим в ближайшую деревню, стираем данные мода,
 * открываем мир заново — дороги, метро и ЖД проектируются вокруг деревни. Затем считаем,
 * сколько блоков деревни изменилось, и рисуем карту сверху (screenshots/conflict_map_*.png).
 */
public class ConflictClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-CONFLICT");
    private static final Long2IntOpenHashMap SNAPSHOT = new Long2IntOpenHashMap();
    private static final List<BoundingBox> PIECES = new ArrayList<>();
    private static BoundingBox villageBox;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.conflictTest") == null) {
            return;
        }
        String seed = System.getProperty("dkm.seed", "12345");
        String tag = System.getProperty("dkm.tag", "run");
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(6);
            mc.options.simulationDistance().set(5);
        });
        writeRoadConfig(false);
        TestWorldSave save;
        int[] center;
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false)
                .adjustSettings(s -> s.setSeed(seed)).create()) {
            chunks(ctx, sp);
            center = sp.getServer().computeOnServer(ConflictClientGameTest::findVillage);
            if (center == null) {
                LOG.error("DKM-CONFLICT: деревня не найдена");
                return;
            }
            sp.getServer().runCommand("gamemode spectator @p");
            sp.getServer().runCommand("tp @p " + center[0] + " " + (center[1] + 30) + " " + center[2]);
            chunks(ctx, sp);
            ctx.waitTicks(40);
            int n = sp.getServer().computeOnServer(ConflictClientGameTest::snapshot);
            LOG.info("DKM-CONFLICT: снимок деревни {} блоков в {} частях, коробка {}", n, PIECES.size(), villageBox);
            sp.getServer().runCommand("setworldspawn " + center[0] + " " + center[1] + " " + center[2]);
            save = sp.getWorldSave();
        }
        wipeModData(save.getSaveDirectory());
        writeRoadConfig(true);
        try (TestSingleplayerContext sp = save.open()) {
            chunks(ctx, sp);
            sp.getServer().runCommand("gamemode spectator @p");
            sp.getServer().runCommand("tp @p " + center[0] + " " + (center[1] + 30) + " " + center[2]);
            long t0 = System.currentTimeMillis();
            boolean done = false;
            for (int i = 0; i < 25 * 60 / 5 && !done; i++) {
                ctx.waitTicks(100);
                done = sp.getServer().computeOnServer(ConflictClientGameTest::allPlanned);
                if (i % 12 == 0) {
                    LOG.info("DKM-CONFLICT: ждём проект {} с: {}", (System.currentTimeMillis() - t0) / 1000L,
                            sp.getServer().computeOnServer(s -> RoadService.debugInfo(s)));
                }
            }
            LOG.info("DKM-CONFLICT: проект готов={} за {} с", done, (System.currentTimeMillis() - t0) / 1000L);
            sp.getServer().runOnServer(s -> {
                RoadService.buildAround(s, center[0], center[2]);
                MetroService.debugBuildAround(s, center[0], center[2], 160);
                RailService.debugBuildAround(s, center[0], center[2], 160);
            });
            for (int i = 0; i < 6; i++) {
                ctx.waitTicks(100);
                sp.getServer().runOnServer(s -> RoadService.buildAround(s, center[0], center[2]));
            }
            String report = sp.getServer().computeOnServer(s -> analyze(s, tag));
            LOG.info("DKM-CONFLICT: {}", report);
            // Метро: перегоны и часы при «тормозящем» сервере (10 тиков/с вместо 20).
            sp.getServer().runOnServer(s -> {
                MetroLine ml = MetroService.line();
                LOG.info("DKM-METRO: перегоны, путь 0: {}", ml == null ? "-" : ml.legReport(0));
                LOG.info("DKM-METRO: перегоны, путь 1: {}", ml == null ? "-" : ml.legReport(1));
                RailLine rl = RailService.line();
                LOG.info("DKM-RAIL: {}", rl == null ? "-" : com.mavmavcat.domkredit.rail.RailNpcs.debugLegs(rl));
            });
            sp.getServer().runCommand("tick rate 10");
            ctx.waitTicks(20);
            double[] c0 = sp.getServer().computeOnServer(s -> new double[]{MetroService.clock(s.overworld().getGameTime()), s.overworld().getGameTime(), System.nanoTime()});
            ctx.waitTicks(100);
            double[] c1 = sp.getServer().computeOnServer(s -> new double[]{MetroService.clock(s.overworld().getGameTime()), s.overworld().getGameTime(), System.nanoTime()});
            sp.getServer().runCommand("tick rate 20");
            double real = (c1[2] - c0[2]) / 1e9;
            LOG.info("DKM-METRO: при 10 тиках/с за {} с реального времени: игровое время +{} тиков, часы метро +{} тиков (нужно ≈{})",
                    String.format("%.1f", real), (long) (c1[1] - c0[1]), String.format("%.0f", c1[0] - c0[0]), String.format("%.0f", real * 20));
            sp.getServer().runCommand("tp @p " + center[0] + " " + (villageBox.maxY() + 60) + " " + center[2] + " 0 90");
            chunks(ctx, sp);
            ctx.waitTicks(60);
            ctx.takeScreenshot("conflict_aerial_" + tag);
            sp.getServer().runCommand("tp @p " + (center[0] - 70) + " " + (villageBox.maxY() + 35) + " " + (center[2] - 70) + " -45 30");
            chunks(ctx, sp);
            ctx.waitTicks(60);
            ctx.takeScreenshot("conflict_side_" + tag);
        }
        LOG.info("DKM-CONFLICT: ГОТОВО");
    }

    /** Ждём загрузку чанков, но на медленной программной графике не падаем по таймауту. */
    private static void chunks(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        for (int i = 0; i < 6; i++) {
            try {
                sp.getClientWorld().waitForChunksDownload();
                return;
            } catch (AssertionError e) {
                LOG.info("DKM-CONFLICT: чанки ещё грузятся, ждём");
                ctx.waitTicks(100);
            }
        }
    }

    private static void writeRoadConfig(boolean enabled) {
        Path f = FabricLoader.getInstance().getConfigDir().resolve("domkredit-roads.json");
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(f, "{\"enabled\": " + enabled + "}");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static void wipeModData(Path dir) {
        try (Stream<Path> s = Files.list(dir.resolve("data"))) {
            for (Path p : s.toList()) {
                if (p.getFileName().toString().startsWith("domkredit_")) {
                    Files.delete(p);
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static boolean allPlanned(MinecraftServer s) {
        return RoadNet.get(s).ready && MetroNet.get(s).planned && RailNet.get(s).planned;
    }

    private static int[] findVillage(MinecraftServer s) {
        ServerLevel level = s.overworld();
        BlockPos spawn = level.getRespawnData().pos();
        BlockPos at = level.findNearestMapStructure(StructureTags.VILLAGE, spawn, 100, false);
        if (at == null) {
            return null;
        }
        Registry<Structure> reg = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        ChunkAccess ch = level.getChunk(at.getX() >> 4, at.getZ() >> 4);
        for (Map.Entry<Structure, StructureStart> en : ch.getAllStarts().entrySet()) {
            if (reg.wrapAsHolder(en.getKey()).is(StructureTags.VILLAGE) && en.getValue().isValid()) {
                villageBox = en.getValue().getBoundingBox();
                int cx = villageBox.getCenter().getX();
                int cz = villageBox.getCenter().getZ();
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
                LOG.info("DKM-CONFLICT: точка появления {}, деревня {} ({} блоков от неё), коробка {}",
                        spawn.toShortString(), reg.getKey(en.getKey()), (int) Math.sqrt(spawn.distSqr(new BlockPos(cx, spawn.getY(), cz))), villageBox);
                return new int[]{cx, y, cz};
            }
        }
        return null;
    }

    private static int snapshot(MinecraftServer s) {
        ServerLevel level = s.overworld();
        SNAPSHOT.clear();
        PIECES.clear();
        Registry<Structure> reg = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        for (int cx = villageBox.minX() >> 4; cx <= villageBox.maxX() >> 4; cx++) {
            for (int cz = villageBox.minZ() >> 4; cz <= villageBox.maxZ() >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
        ChunkAccess origin = level.getChunk(villageBox.getCenter().getX() >> 4, villageBox.getCenter().getZ() >> 4);
        for (int cx = villageBox.minX() >> 4; cx <= villageBox.maxX() >> 4; cx++) {
            for (int cz = villageBox.minZ() >> 4; cz <= villageBox.maxZ() >> 4; cz++) {
                for (StructureStart st : level.structureManager().startsForStructure(new ChunkPos(cx, cz), x -> reg.wrapAsHolder(x).is(StructureTags.VILLAGE))) {
                    for (StructurePiece pc : st.getPieces()) {
                        BoundingBox b = pc.getBoundingBox();
                        if (!PIECES.contains(b)) {
                            PIECES.add(b);
                        }
                    }
                }
            }
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (BoundingBox b : PIECES) {
            for (int x = b.minX(); x <= b.maxX(); x++) {
                for (int z = b.minZ(); z <= b.maxZ(); z++) {
                    for (int y = b.minY(); y <= b.maxY(); y++) {
                        pos.set(x, y, z);
                        SNAPSHOT.put(pos.asLong(), Block.getId(level.getBlockState(pos)));
                    }
                }
            }
        }
        return SNAPSHOT.size();
    }

    /** Изменения, которые делает сама природа/жители, а не стройка: рост растений, вспашка, двери. */
    private static boolean benign(BlockState a, BlockState b) {
        if (a.getBlock() == b.getBlock()) {
            return true;
        }
        return grows(a) && grows(b);
    }

    private static boolean grows(BlockState s) {
        return s.isAir() || s.is(BlockTags.CROPS) || s.is(Blocks.FARMLAND) || s.is(Blocks.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT_PATH)
                || s.is(BlockTags.REPLACEABLE) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS) || s.is(Blocks.WATER)
                || s.is(BlockTags.SNOW) || s.is(BlockTags.LEAVES);
    }

    private static boolean ours(BlockState s) {
        return s.is(Blocks.POLISHED_DEEPSLATE) || s.is(Blocks.POLISHED_DEEPSLATE_SLAB) || s.is(Blocks.SMOOTH_QUARTZ)
                || s.is(Blocks.SMOOTH_QUARTZ_SLAB) || s.is(Blocks.ANDESITE_SLAB) || s.is(Blocks.POLISHED_ANDESITE)
                || s.is(Blocks.RAIL) || s.is(Blocks.POWERED_RAIL);
    }

    private static String analyze(MinecraftServer s, String tag) {
        ServerLevel level = s.overworld();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int damaged = 0;
        int checked = 0;
        Long2IntOpenHashMap hit = new Long2IntOpenHashMap();
        StringBuilder ex = new StringBuilder();
        for (Long2IntOpenHashMap.Entry e : SNAPSHOT.long2IntEntrySet()) {
            pos.set(BlockPos.getX(e.getLongKey()), BlockPos.getY(e.getLongKey()), BlockPos.getZ(e.getLongKey()));
            if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
                continue;
            }
            checked++;
            BlockState was = Block.stateById(e.getIntValue());
            BlockState now = level.getBlockState(pos);
            if (!benign(was, now)) {
                damaged++;
                hit.put(BlockPos.asLong(pos.getX(), 0, pos.getZ()), 1);
                if (damaged <= 15) {
                    ex.append(' ').append(pos.toShortString()).append(' ').append(name(was)).append("→").append(name(now)).append(';');
                }
            }
        }
        int roadCols = 0;
        BoundingBox vb = villageBox;
        for (int x = vb.minX(); x <= vb.maxX(); x++) {
            for (int z = vb.minZ(); z <= vb.maxZ(); z++) {
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                pos.set(x, top, z);
                if (ours(level.getBlockState(pos))) {
                    roadCols++;
                }
            }
        }
        RoadNet net = RoadNet.get(s);
        StringBuilder nodes = new StringBuilder();
        for (RoadNet.Node n : net.nodes) {
            double d = dist(vb, n.fx, n.fz);
            if (d < 200) {
                nodes.append(' ').append(RoadNet.typeName(n.type)).append('@').append(n.fx).append(',').append(n.fz)
                        .append(d <= 0 ? "(ВНУТРИ)" : "(" + (int) d + " бл)").append(';');
            }
        }
        StringBuilder st = new StringBuilder();
        MetroLine ml = MetroService.line();
        if (ml != null) {
            for (MetroLine.Station m : ml.stations) {
                double d = dist(vb, m.px, m.pz);
                if (d < 300) {
                    st.append(" метро «").append(m.name).append("»@").append(m.px).append(',').append(m.pz)
                            .append(d <= 0 ? "(ВНУТРИ)" : "(" + (int) d + " бл)").append(';');
                }
            }
        }
        RailLine rl = RailService.line();
        if (rl != null) {
            double[] p = rl.route.at(rl.route.stops[0].s());
            double d = dist(vb, p[0], p[2]);
            st.append(" вокзал@").append((int) p[0]).append(',').append((int) p[2]).append(d <= 0 ? "(ВНУТРИ)" : "(" + (int) d + " бл)");
        }
        String exits = MetroService.debugExits(s);
        String metro = MetroService.debugObstructions(s);
        String road = roadHazards(s);
        String railHits = "";
        if (rl != null) {
            java.util.Set<int[]> zs = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (int k = 0; k < rl.route.n; k += 4) {
                int[] z = com.mavmavcat.domkredit.road.Zones.near(RoadNet.get(s).zones, (int) rl.route.x[k], (int) rl.route.z[k], 28);
                if (z != null) {
                    zs.add(z);
                }
            }
            int v = 0;
            StringBuilder what = new StringBuilder();
            for (int[] z : zs) {
                if (z[4] == 0) v++;
                // насколько близко ось путей подходит к коробке постройки
                double best = Double.MAX_VALUE;
                for (int k = 0; k < rl.route.n; k += 2) {
                    double dx = Math.max(0, Math.max(z[0] - rl.route.x[k], rl.route.x[k] - z[2]));
                    double dz = Math.max(0, Math.max(z[1] - rl.route.z[k], rl.route.z[k] - z[3]));
                    best = Math.min(best, Math.hypot(dx, dz));
                }
                what.append(' ').append(z[4] == 0 ? "деревня" : z[4] == 1 ? "постройка" : "руина/мягкая")
                        .append('@').append((z[0] + z[2]) / 2).append(',').append((z[1] + z[3]) / 2)
                        .append(" (ось в ").append((int) best).append(" бл);");
            }
            railHits = "ЖД задевает построек " + zs.size() + " (деревень " + v + ")" + what + " длина " + (int) rl.route.length;
        }
        String clashes = clashes(s);
        String file = map(level, tag, hit);
        return "сломано блоков деревни " + damaged + " из " + checked + ", столбцов с дорожным покрытием в коробке деревни "
                + roadCols + " | рядом:" + nodes + st + " | примеры:" + ex  + " | метро: " + metro + " | выходы метро:" + exits + " | трасса: " + road  + " | " + railHits + " | конфликты построек: " + clashes + " | зон " + RoadNet.get(s).zones.size() + " | карта " + file;
    }

    /** Конфликты построек мода между собой: дороги через чужие площадки, ЖД у метро и мест, дороги внахлёст. */
    private static String clashes(MinecraftServer s) {
        RoadNet net = RoadNet.get(s);
        int roadInSite = 0;
        StringBuilder ex = new StringBuilder();
        for (RoadNet.Node n : net.nodes) {
            if (n.type < 2 || n.type > 6) continue;
            int[] b = com.mavmavcat.domkredit.road.RoadPlaces.bounds(net, n);
            if (b == null) continue;
            for (RoadNet.Edge e : net.edges) {
                if (e.a == n.id || e.b == n.id) continue;
                RoadNet.Node na = net.node(e.a), nb = net.node(e.b);
                // дорожка от развилки «природная зона» к месту — своя
                boolean own = (na != null && na.type == 9 && near(na, n)) || (nb != null && nb.type == 9 && near(nb, n));
                if (own) continue;
                for (int i = 0; i < e.n(); i++) {
                    if (e.xs[i] >= b[0] && e.xs[i] <= b[2] && e.zs[i] >= b[1] && e.zs[i] <= b[3]) {
                        roadInSite++;
                        if (ex.length() < 160) ex.append(' ').append(RoadNet.typeName(n.type)).append('@').append((int) e.xs[i]).append(',').append((int) e.zs[i]).append(';');
                        break;
                    }
                }
            }
        }
        int railNear = 0;
        RailLine rl = RailService.line();
        if (rl != null) {
            java.util.List<int[]> boxes = new java.util.ArrayList<>();
            MetroLine ml = MetroService.line();
            if (ml != null) {
                for (MetroLine.Station st : ml.stations) {
                    int t = 13 + st.rise;
                    int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
                    for (int io : new int[]{14, t + 10}) {
                        for (int j : new int[]{-4, 4}) {
                            int x = st.bx(j, st.mirror(io)), z = st.bz(j, st.mirror(io));
                            x0 = Math.min(x0, x); z0 = Math.min(z0, z); x1 = Math.max(x1, x); z1 = Math.max(z1, z);
                        }
                    }
                    boxes.add(new int[]{x0, z0, x1, z1});
                }
            }
            for (RoadNet.Node n : net.nodes) {
                if (n.type >= 2 && n.type <= 6) {
                    int[] b = com.mavmavcat.domkredit.road.RoadPlaces.bounds(net, n);
                    if (b != null) boxes.add(b);
                }
            }
            java.util.Set<int[]> hitB = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (int k = 0; k < rl.route.n; k += 4) {
                for (int[] b : boxes) {
                    if (rl.route.x[k] >= b[0] - 30 && rl.route.x[k] <= b[2] + 30 && rl.route.z[k] >= b[1] - 30 && rl.route.z[k] <= b[3] + 30) {
                        hitB.add(b);
                    }
                }
            }
            railNear = hitB.size();
        }
        // дороги внахлёст: точки разных дорог ближе 5 блоков, вдали от узлов (на развилках так и задумано)
        int overlap = 0;
        java.util.Map<Long, java.util.List<int[]>> grid = new java.util.HashMap<>();
        for (RoadNet.Edge e : net.edges) {
            for (int i = 0; i < e.n(); i += 2) {
                long k = ChunkPos.asLong(Math.floorDiv((int) e.xs[i], 8), Math.floorDiv((int) e.zs[i], 8));
                grid.computeIfAbsent(k, q -> new java.util.ArrayList<>()).add(new int[]{e.id, i, (int) e.xs[i], (int) e.zs[i], e.a, e.b});
            }
        }
        for (RoadNet.Edge e : net.edges) {
            for (int i = 0; i < e.n(); i += 4) {
                int x = (int) e.xs[i], z = (int) e.zs[i];
                boolean nearNode = false;
                for (RoadNet.Node n : net.nodes) {
                    if (Math.abs(n.x - x) < 16 && Math.abs(n.z - z) < 16) { nearNode = true; break; }
                }
                if (nearNode) continue;
                boolean found = false;
                for (int dx = -1; dx <= 1 && !found; dx++) {
                    for (int dz = -1; dz <= 1 && !found; dz++) {
                        for (int[] q : grid.getOrDefault(ChunkPos.asLong(Math.floorDiv(x, 8) + dx, Math.floorDiv(z, 8) + dz), java.util.List.of())) {
                            if (q[0] != e.id && Math.abs(q[2] - x) <= 5 && Math.abs(q[3] - z) <= 5) { found = true; break; }
                        }
                    }
                }
                if (found) overlap++;
            }
        }
        return "дорог через чужие площадки " + roadInSite + ex + ", ЖД ближе 30 бл к метро/местам " + railNear + ", точек дорог внахлёст " + overlap;
    }

    private static boolean near(RoadNet.Node a, RoadNet.Node b) {
        return Math.hypot(a.x - b.fx, a.z - b.fz) < 400;
    }

    /** Что лежит/течёт на построенном полотне: вода, лава, сыпучие блоки, мусор-предметы. */
    private static String roadHazards(MinecraftServer s) {
        ServerLevel level = s.overworld();
        RoadNet net = RoadNet.get(s);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int cells = 0, fluid = 0, falling = 0;
        StringBuilder ex = new StringBuilder();
        for (RoadNet.Edge e : net.edges) {
            for (int i = 0; i < e.n(); i++) {
                if (e.kind[i] != 0) {
                    continue;
                }
                int x = (int) Math.floor(e.xs[i]);
                int z = (int) Math.floor(e.zs[i]);
                if (!level.hasChunk(x >> 4, z >> 4) || !net.built.contains(ChunkPos.asLong(x >> 4, z >> 4))) {
                    continue;
                }
                cells++;
                int top = (int) Math.floor(e.top(i));
                if (Math.hypot(x - net.hubX, z - net.hubZ) < 14 || !level.getBlockState(pos.set(x, top + 2, z)).isAir()) {
                    continue; // фонтан на площади Кредитограда; точка внутри насыпи/холма — не полотно
                }
                for (int y = top; y <= top + 3; y++) {
                    BlockState bs = level.getBlockState(pos.set(x, y, z));
                    if (!bs.getFluidState().isEmpty() && (bs.is(Blocks.WATER) || bs.is(Blocks.LAVA))) {
                        fluid++;
                        if (ex.length() < 300) ex.append(' ').append(pos.toShortString()).append('=').append(name(bs)).append(';');
                    } else if (bs.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) {
                        falling++;
                        if (ex.length() < 300) ex.append(' ').append(pos.toShortString()).append('=').append(name(bs)).append(';');
                    }
                }
            }
        }
        return "точек полотна " + cells + ", вода/лава на полотне " + fluid + ", сыпучие блоки " + falling + ex;
    }

    private static double dist(BoundingBox b, double x, double z) {
        double dx = Math.max(Math.max(b.minX() - x, 0), x - b.maxX());
        double dz = Math.max(Math.max(b.minZ() - z, 0), z - b.maxZ());
        return Math.hypot(dx, dz);
    }

    private static String name(BlockState s) {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    private static String map(ServerLevel level, String tag, Long2IntOpenHashMap hit) {
        BoundingBox vb = villageBox;
        int pad = 170;
        int x0 = vb.minX() - pad, z0 = vb.minZ() - pad, x1 = vb.maxX() + pad, z1 = vb.maxZ() + pad;
        int w = x1 - x0 + 1, h = z1 - z0 + 1, sc = 2;
        BufferedImage img = new BufferedImage(w * sc, h * sc, BufferedImage.TYPE_INT_RGB);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) {
            int prev = Integer.MIN_VALUE;
            for (int z = z0; z <= z1; z++) {
                int rgb = 0x101010;
                if (level.hasChunk(x >> 4, z >> 4)) {
                    int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                    pos.set(x, top, z);
                    BlockState bs = level.getBlockState(pos);
                    MapColor mc = bs.getMapColor(level, pos);
                    rgb = mc == null ? 0 : mc.col;
                    if (ours(bs)) {
                        rgb = bs.is(Blocks.SMOOTH_QUARTZ) || bs.is(Blocks.SMOOTH_QUARTZ_SLAB) ? 0xF0F0F0 : 0x303038;
                    }
                    if (prev != Integer.MIN_VALUE) {
                        rgb = shade(rgb, top > prev ? 1.12 : top < prev ? 0.85 : 1.0);
                    }
                    prev = top;
                }
                if (hit.containsKey(BlockPos.asLong(x, 0, z))) {
                    rgb = 0xFF00FF;
                }
                fill(img, (x - x0) * sc, (z - z0) * sc, sc, rgb);
            }
        }
        for (BoundingBox b : PIECES) {
            rect(img, (b.minX() - x0) * sc, (b.minZ() - z0) * sc, (b.maxX() - x0 + 1) * sc - 1, (b.maxZ() - z0 + 1) * sc - 1, 0xFFD000);
        }
        rect(img, (vb.minX() - x0) * sc, (vb.minZ() - z0) * sc, (vb.maxX() - x0 + 1) * sc - 1, (vb.maxZ() - z0 + 1) * sc - 1, 0xFF2020);
        RoadNet net = RoadNet.get(level.getServer());
        for (RoadNet.Node n : net.nodes) {
            dot(img, (n.fx - x0) * sc, (n.fz - z0) * sc, 5, n.type == 0 ? 0x2060FF : 0x00E0E0);
        }
        MetroLine ml = MetroService.line();
        if (ml != null) {
            for (MetroLine.Station m : ml.stations) {
                dot(img, (m.px - x0) * sc, (m.pz - z0) * sc, 6, 0xA020F0);
            }
        }
        RailLine rl = RailService.line();
        if (rl != null) {
            double[] p = rl.route.at(rl.route.stops[0].s());
            dot(img, ((int) p[0] - x0) * sc, ((int) p[2] - z0) * sc, 7, 0xFF8000);
        }
        Path out = FabricLoader.getInstance().getGameDir().resolve("screenshots").resolve("conflict_map_" + tag + ".png");
        try {
            Files.createDirectories(out.getParent());
            ImageIO.write(img, "png", out.toFile());
        } catch (IOException e) {
            return "ошибка " + e;
        }
        return out.toString();
    }

    private static int shade(int rgb, double k) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * k));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * k));
        int b = Math.min(255, (int) ((rgb & 255) * k));
        return r << 16 | g << 8 | b;
    }

    private static void fill(BufferedImage img, int x, int y, int s, int rgb) {
        for (int i = 0; i < s; i++) {
            for (int j = 0; j < s; j++) {
                if (x + i >= 0 && y + j >= 0 && x + i < img.getWidth() && y + j < img.getHeight()) {
                    img.setRGB(x + i, y + j, rgb);
                }
            }
        }
    }

    private static void rect(BufferedImage img, int xa, int ya, int xb, int yb, int rgb) {
        for (int x = xa; x <= xb; x++) {
            fill(img, x, ya, 1, rgb);
            fill(img, x, yb, 1, rgb);
        }
        for (int y = ya; y <= yb; y++) {
            fill(img, xa, y, 1, rgb);
            fill(img, xb, y, 1, rgb);
        }
    }

    private static void dot(BufferedImage img, int cx, int cy, int r, int rgb) {
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                if (x * x + y * y <= r * r) {
                    fill(img, cx + x, cy + y, 1, (x * x + y * y >= (r - 1) * (r - 1)) ? 0 : rgb);
                }
            }
        }
    }
}

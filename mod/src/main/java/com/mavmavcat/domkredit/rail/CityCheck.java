package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.house.Blueprint;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Придирчивый осмотр чертежей Штайнбурга (аудит): комнаты без входа, двери в стену, кровати и шкафы, к которым не подойти,
 * тёмные углы, заставленные окна и куски, висящие в воздухе.
 */
final class CityCheck {
    private CityCheck() {
    }

    static List<String> all() {
        List<String> out = new ArrayList<>();
        Map<String, Integer> total = new TreeMap<>();
        int clean = 0;
        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            if (!CityPlan.building(p)) {
                continue;
            }

            List<String> bad = one(CityArch.of(CityBuilder.PLAN, p), p);
            clean += bad.isEmpty() ? 1 : 0;
            for (String s : bad) {
                total.merge(s.substring(0, s.indexOf(':')), 1, Integer::sum);
                out.add("дом: " + p.type() + " " + p.id() + " " + p.width() + "×" + p.depth() + " " + CityPlan.title(p) + " — " + s);
            }
        }

        out.add("дома: без замечаний " + clean + ", замечания " + total);
        return out;
    }

    private static List<int[]> steps(Blueprint b, int[] p) {
        List<int[]> out = new ArrayList<>();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int x = p[0] + d.getStepX();
            int z = p[2] + d.getStepZ();
            if (x < 0 || z < 0 || x >= b.width || z >= b.depth || CityHomes.panel(b, p[0], p[1] / 2, p[2], d) || CityHomes.panel(b, x, p[1] / 2, z, d.getOpposite())) {
                continue;
            }

            for (int t = p[1] + 2; t >= 0; t--) {
                if (CityHomes.top(b, x, t, z)) {
                    BlockState under = b.get(x, (t - 1) / 2, z);
                    if (t - p[1] <= 1 || t - p[1] == 2 && under.getBlock() instanceof StairBlock && under.getValue(StairBlock.FACING) == d) {
                        int high = Math.max(t, p[1]);
                        if (CityHomes.clear(b, x, t, z, high) && CityHomes.clear(b, p[0], p[1], p[2], high)) {
                            out.add(new int[]{x, t, z});
                        }
                    }

                    break;
                }
            }
        }

        return out;
    }

    private static Set<Long> walk(Blueprint b, List<int[]> from) {
        Set<Long> seen = new HashSet<>();
        ArrayDeque<int[]> q = new ArrayDeque<>();
        for (int[] s : from) {
            if (seen.add(BlockPos.asLong(s[0], s[1], s[2]))) {
                q.add(s);
            }
        }

        while (!q.isEmpty()) {
            for (int[] n : steps(b, q.poll())) {
                if (seen.add(BlockPos.asLong(n[0], n[1], n[2]))) {
                    q.add(n);
                }
            }
        }

        return seen;
    }

    private static String at(int[] p) {
        return p[0] + "," + (p[1] % 2 == 0 ? "" + p[1] / 2 : p[1] / 2.0) + "," + p[2];
    }

    /** Стоит ли кто-то дошедший не дальше шага от клетки (x, y, z), на том же уровне. */
    private static boolean beside(Set<Long> seen, int x, int y, int z, int r) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int h = y * 2 - 3; h <= y * 2 + 2; h++) {
                    if (seen.contains(BlockPos.asLong(x + dx, h, z + dz))) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static List<String> one(CityArch.Built x, CityPlan.Parcel parcel) {
        Blueprint b = x.b;
        List<String> bad = new ArrayList<>();
        int high = 1;
        List<int[]> cells = new ArrayList<>();
        Map<Long, BlockState> all = new HashMap<>();
        b.forEach((px, py, pz, s) -> all.put(BlockPos.asLong(px, py, pz), s));
        for (long k : all.keySet()) {
            high = Math.max(high, BlockPos.getY(k) + 1);
        }

        for (int px = 0; px < b.width; px++) {
            for (int pz = 0; pz < b.depth; pz++) {
                for (int t = 1; t <= high * 2; t++) {
                    // на кронах и живых изгородях не стоят
                    if (CityHomes.top(b, px, t, pz) && CityHomes.clear(b, px, t, pz, t) && !(b.get(px, (t - 1) / 2, pz).getBlock() instanceof LeavesBlock)) {
                        cells.add(new int[]{px, t, pz});
                    }
                }
            }
        }

        // с улицы: весь передний край и двор
        List<int[]> start = new ArrayList<>();
        for (int[] c : cells) {
            if (c[2] == 0 && c[1] <= 3 && c[1] >= 1) {
                start.add(c);
            }
        }

        Set<Long> seen = walk(b, start);
        // комнаты без входа: под крышей, куда ногами не попасть
        Set<Long> done = new HashSet<>(seen);
        for (int[] c : cells) {
            if (done.contains(BlockPos.asLong(c[0], c[1], c[2]))) {
                continue;
            }

            Set<Long> room = walk(b, List.of(c));
            done.addAll(room);
            int in = 0;
            boolean out = false;
            for (long k : room) {
                // полоска за домом выходит на соседний участок или на набережную, козырьки над улицей — тоже не комнаты
                out |= seen.contains(k) || BlockPos.getY(k) <= 3 && (BlockPos.getX(k) == 0 || BlockPos.getX(k) == b.width - 1 || BlockPos.getZ(k) == b.depth - 1) || BlockPos.getZ(k) == 0;
                int up = 0;
                for (int y = BlockPos.getY(k) / 2 + 2; y <= high; y++) {
                    up += b.has(BlockPos.getX(k), y, BlockPos.getZ(k)) ? 1 : 0;
                }

                in += up > 0 ? 1 : 0;
            }

            // спрыгнуть можно, а зайти нельзя — тоже не комната
            // чердак под крышей не считаем: туда и не должны ходить
            if (!out && in >= 4 && in * 2 > room.size() && (x.floors == 0 ? c[1] < 9 : c[1] / 2 <= (x.floors - 1) * x.fh + 2)) {
                bad.add("нет входа: " + in + " клеток, например " + at(c));
            }
        }

        // свет: своя заливка от всего, что светит (люстры считаем включёнными)
        Map<Long, Integer> light = new HashMap<>();
        ArrayDeque<Long> q = new ArrayDeque<>();
        for (Map.Entry<Long, BlockState> e : all.entrySet()) {
            String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(e.getValue().getBlock()).getPath();
            int l = Math.max(e.getValue().getLightEmission(), n.contains("ceiling_light") || n.contains("lamp") || n.contains("ceiling_fan") ? 14 : 0);
            if (l > 0) {
                light.put(e.getKey(), l);
                q.add(e.getKey());
            }
        }

        while (!q.isEmpty()) {
            long k = q.poll();
            int l = light.get(k);
            for (Direction d : Direction.values()) {
                long n = BlockPos.offset(k, d);
                BlockState s = all.get(n);
                int px = BlockPos.getX(n);
                int py = BlockPos.getY(n);
                int pz = BlockPos.getZ(n);
                if (l > 1 && px >= 0 && pz >= 0 && py >= 0 && px < b.width && pz < b.depth && py <= high && (s == null || !s.isSolidRender()) && light.getOrDefault(n, 0) < l - 1) {
                    light.put(n, l - 1);
                    q.add(n);
                }
            }
        }

        int dark = 0;
        String darkAt = "";
        for (long k : seen) {
            int y = BlockPos.getY(k) / 2;
            boolean roof = false;
            for (int h = y + 2; h <= high; h++) {
                roof |= b.has(BlockPos.getX(k), h, BlockPos.getZ(k)) && b.get(BlockPos.getX(k), h, BlockPos.getZ(k)).isSolidRender();
            }

            if (roof && light.getOrDefault(BlockPos.asLong(BlockPos.getX(k), (BlockPos.getY(k) + 1) / 2, BlockPos.getZ(k)), 0) == 0 && BlockPos.getZ(k) > 1) {
                dark++;
                darkAt = at(new int[]{BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)});
            }
        }

        if (dark > 0) {
            bad.add("темно: " + dark + " клеток, например " + darkAt);
        }

        for (Map.Entry<Long, BlockState> e : all.entrySet()) {
            int px = BlockPos.getX(e.getKey());
            int py = BlockPos.getY(e.getKey());
            int pz = BlockPos.getZ(e.getKey());
            BlockState s = e.getValue();
            String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            if (s.getBlock() instanceof BedBlock) {
                Direction d = s.getValue(BedBlock.FACING);
                boolean head = s.getValue(BedBlock.PART) == BedPart.HEAD;
                BlockState o = b.get(px + (head ? -d.getStepX() : d.getStepX()), py, pz + (head ? -d.getStepZ() : d.getStepZ()));
                if (o.getBlock() != s.getBlock()) {
                    bad.add("половина кровати: " + px + "," + py + "," + pz);
                } else if (head && !beside(seen, px, py, pz, 1) && !beside(seen, px - d.getStepX(), py, pz - d.getStepZ(), 1)) {
                    bad.add("к кровати не подойти: " + px + "," + py + "," + pz);
                } else if (!CityHomes.through(b.get(px, py + 1, pz)) && !b.get(px, py + 1, pz).isAir()) {
                    bad.add("над кроватью блок: " + px + "," + py + "," + pz);
                }
            } else if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                Direction d = s.getValue(DoorBlock.FACING);
                if (!(b.get(px, py + 1, pz).getBlock() instanceof DoorBlock)) {
                    bad.add("половина двери: " + px + "," + py + "," + pz);
                }

                for (int i = -1; i <= 1; i += 2) {
                    int ax = px + d.getStepX() * i;
                    int az = pz + d.getStepZ() * i;
                    if (ax >= 0 && az >= 0 && ax < b.width && az < b.depth) {
                        boolean ok = false;
                        for (int h = py * 2 - 2; h <= py * 2 + 1; h++) {
                            ok |= seen.contains(BlockPos.asLong(ax, h, az));
                        }

                        if (!ok) {
                            bad.add("дверь упирается: " + px + "," + py + "," + pz + " в " + ax + "," + az + " (" + b.get(ax, py, az).getBlock().getName().getString() + ")");
                        }
                    }
                }
            } else if ((s.hasBlockEntity() || n.contains("crafting_table")) && !n.contains("sign") && !n.contains("light") && !n.contains("lamp") && !beside(seen, px, py, pz, 2) && !beside(seen, px, py - 1, pz, 2)) {
                bad.add("не достать: " + n + " " + px + "," + py + "," + pz);
            } else if (s.getBlock() instanceof IronBarsBlock && !n.contains("bars")) {
                // окно, за которым внутри глухой шкаф от пола до верха
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockState in = b.get(px + d.getStepX(), py, pz + d.getStepZ());
                    BlockState back = b.get(px - d.getStepX(), py, pz - d.getStepZ());
                    boolean inside = seen.contains(BlockPos.asLong(px + d.getStepX() * 2, (py - 1) * 2, pz + d.getStepZ() * 2)) || seen.contains(BlockPos.asLong(px + d.getStepX() * 2, py * 2, pz + d.getStepZ() * 2));
                    if (inside && back.isAir() && in.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
                        bad.add((d == Direction.SOUTH && pz <= CityArch.doorZ(b, b.width / 2) ? "ФАСАД " : "") + "окно заставлено: " + px + "," + py + "," + pz + " (" + in.getBlock().getName().getString() + ")");
                    }
                }
            }
        }

        // куски в воздухе: ни через один блок не связаны с землёй
        Set<Long> held = new HashSet<>();
        for (long k : all.keySet()) {
            if (BlockPos.getY(k) <= 0 && held.add(k)) {
                q.add(k);
            }
        }

        while (!q.isEmpty()) {
            long k = q.poll();
            for (int i = 0; i < 27; i++) {
                int dx = i % 3 - 1;
                int dy = i / 3 % 3 - 1;
                int dz = i / 9 - 1;
                long n = BlockPos.offset(k, dx, dy, dz);
                if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) <= 2 && all.containsKey(n) && held.add(n)) {
                    q.add(n);
                }
            }
        }

        int air = 0;
        String airAt = "";
        for (Map.Entry<Long, BlockState> e : all.entrySet()) {
            if (!held.contains(e.getKey())) {
                air++;
                airAt = e.getValue().getBlock().getName().getString() + " " + BlockPos.getX(e.getKey()) + "," + BlockPos.getY(e.getKey()) + "," + BlockPos.getZ(e.getKey());
            }
        }

        if (air > 0) {
            bad.add("висит в воздухе: " + air + " блоков, например " + airAt);
        }

        return bad;
    }
}

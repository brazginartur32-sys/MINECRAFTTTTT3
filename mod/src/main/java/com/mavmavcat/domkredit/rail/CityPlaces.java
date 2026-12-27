package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.Interior;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Места, где можно посидеть: кафе с террасами, ресторан, кинотеатр и городской бассейн. */
final class CityPlaces {
    private static final Direction N = Direction.NORTH;
    private static final Direction S = Direction.SOUTH;
    private static final Direction E = Direction.EAST;
    private static final Direction W = Direction.WEST;
    private static final BlockState PANE = CityArch.PANE;

    private CityPlaces() {
    }

    private static BlockState chain(Axis axis) {
        return Blocks.IRON_CHAIN.defaultBlockState().setValue(BlockStateProperties.AXIS, axis);
    }

    /** Лампа на цепи: y — потолок над ней. */
    private static void pendant(Blueprint b, int x, int ceiling, int z, int drop) {
        for (int i = 1; i < drop; i++) {
            b.set(x, ceiling - i, z, chain(Axis.Y));
        }

        b.set(x, ceiling - drop, z, Blueprint.lantern(true));
    }

    /** Столик под зонтом на террасе: стулья слева и справа. */
    private static void parasol(Blueprint b, Interior in, int x, int z, Block wool) {
        in.table(x, 1, z);
        in.chair(x - 1, 1, z, W);
        in.chair(x + 1, 1, z, E);
        b.fill(x, 2, z, x, 3, z, Blocks.OAK_FENCE);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!b.has(x + dx, 4, z + dz)) {
                    b.set(x + dx, 4, z + dz, (dx + dz & 1) == 0 ? wool : Blocks.WHITE_WOOL);
                }
            }
        }
    }

    /**
     * Кафе и ресторан: спереди терраса (у реки — широкая), зал с большими окнами, стойка с кухней сзади,
     * столики со стульями и диванчики вдоль стены, за домом — летний садик.
     */
    static CityArch.Built eatery(CityPlan.Parcel p, int w, int d, int seed) {
        CityArch.Built out = new CityArch.Built(w, 22, d);
        Blueprint b = out.b;
        boolean big = p.type() == CityPlan.Type.RESTAURANT;
        boolean ice = p.name().contains("Айс");
        boolean sweet = p.name().contains("Захер");
        boolean river = p.name().contains("реки");
        CityArch.Style s = CityArch.TOWN[big ? 2 : (ice ? 4 : (sweet ? 6 : (river ? 7 : 0)))];
        Block wool = big ? Blocks.RED_WOOL : (ice ? Blocks.LIGHT_BLUE_WOOL : (sweet ? Blocks.PINK_WOOL : (river ? Blocks.CYAN_WOOL : Blocks.ORANGE_WOOL)));
        String color = big ? "red" : (ice ? "light_blue" : (sweet ? "pink" : (river ? "cyan" : "orange")));
        Interior in = new Interior(b, s.wood(), "white", "dark");
        int c = w / 2;
        int z1 = river ? 5 : 2;
        int z2 = Math.min(d - 2, z1 + (w < 11 ? 11 : 10));
        int h = big ? 5 : 4;
        b.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.POLISHED_ANDESITE);
        CityArch.shell(b, s, 0, w - 1, z1, z2, 1, h, true, true);
        // пол шахматкой
        for (int x = 1; x < w - 1; x++) {
            for (int z = z1 + 1; z < z2; z++) {
                b.set(x, 0, z, (x + z & 1) == 0 ? Blocks.SMOOTH_QUARTZ : (big ? Blocks.POLISHED_BLACKSTONE : Blocks.TERRACOTTA));
            }
        }

        // витрина во весь фасад и дверь
        for (int x = 1; x < w - 1; x++) {
            boolean post = x % 4 == 0 && Math.abs(x - c) > 1;
            b.fill(x, 1, z1, x, 1, z1, s.base());
            b.fill(x, 2, z1, x, h - 1, z1, post ? s.trim().defaultBlockState() : PANE);
        }

        b.fill(c - 1, 1, z1, c + 1, 3, z1, s.trim());
        b.door(c, 1, z1, s.door(), N, false);
        // навес полосатый
        for (int x = 0; x < w; x++) {
            b.set(x, h, z1 - 1, (x & 1) == 0 ? wool : Blocks.WHITE_WOOL);
        }

        b.gableRoofX(0, w - 1, z1 - 1, z2 + 1, h + 1, s.roof(), Blueprint.slab(s.roofSlab(), false), s.wall().defaultBlockState(), 0, w - 1, z1, z2);
        // терраса перед входом
        if (river) {
            b.fill(0, 0, 0, w - 1, 0, z1 - 1, Blocks.SPRUCE_PLANKS);
            for (int x = 2; x < w - 1; x += 4) {
                if (Math.abs(x - c) > 2) {
                    parasol(b, in, x, 2, wool);
                }
            }

            for (int x = 0; x < w; x++) {
                if (Math.abs(x - c) > 1 && x % 2 == 0) {
                    b.set(x, 1, 0, Blocks.POTTED_FLOWERING_AZALEA);
                }
            }
        } else {
            for (int x : new int[]{1, w - 2}) {
                if (Math.abs(x - c) > 2) {
                    in.table(x, 1, 0);
                    in.chair(x + (x < c ? 1 : -1), 1, 0, x < c ? E : W);
                }
            }
        }

        // стойка и кухня за ней
        int zb = z2 - 1;
        int cz = zb - 2;
        int c1 = big ? c : Math.max(3, c - 1);
        for (int x = 1; x <= c1; x++) {
            in.counter(x, 1, cz, N);
        }

        for (int x = 1; x < w - 1; x++) {
            b.fill(x, 2, z2, x, 3, z2, s.wall());
        }

        in.fridge(1, 1, zb, S);
        in.counter(2, 1, zb, S);
        in.stove(3, 1, zb, S);
        in.sink(4, 1, zb, S);
        for (int x = 5; x <= c1; x++) {
            in.counter(x, 1, zb, S);
        }

        in.onTop(2, 2, zb, "microwave", S);
        b.set(2, 2, cz, Blocks.CAKE);
        if (sweet) {
            b.set(1, 2, cz, Blocks.CAKE);
        } else {
            in.onTop(1, 2, cz, "storage_jar", N);
        }

        CityArch.staff(out, new double[]{Math.min(3, c1), cz + 1, 0}, new double[]{1, cz + 1, 0});
        CityArch.guests(out, new double[]{Math.min(3, c1), cz - 1, 1});
        String[] menu = big ? new String[]{"МЕНЮ", "Шницель 5", "Гуляш 4", "Штрудель 3"}
            : (ice ? new String[]{"МЕНЮ", "Пломбир 2", "Сорбет 2", "Кофе 2"} : new String[]{"МЕНЮ", "Кофе 2", "Торт 3", "Суп 3"});
        out.plates.add(new CityArch.Plate(5, 3, zb, N, menu));

        // зал: диванчики вдоль левой стены, столики справа
        int zs = z1 + 1;
        for (int z = zs; z + 2 <= cz - 2; z += 4) {
            in.sofa(1, 1, z, S, 3, W, color);
            in.table(2, 1, z + 1);
            CityArch.guests(out, new double[]{3, z + 1, 2});
        }

        for (int x = c + 2; x <= w - 2; x += 3) {
            for (int z = zs + 1; z + 1 <= zb; z += 4) {
                in.table(x, 1, z);
                in.chair(x, 1, z - 1, N);
                in.chair(x, 1, z + 1, S);
                if (x + 1 < w - 1) {
                    CityArch.guests(out, new double[]{x + 1, z, 2});
                }
            }
        }

        if (big) {
            // середина зала — длинный общий стол и камин
            for (int x = 6; x <= c - 2; x += 1) {
                in.table(x, 1, zs + 2);
                in.chair(x, 1, zs + 1, N);
                in.chair(x, 1, zs + 3, S);
            }

            b.fill(w - 2, 1, zb, w - 2, 1, zb, Blocks.CAMPFIRE);
        }

        for (int x = 2; x < w - 1; x += 4) {
            pendant(b, x, h, z1 + 3, 1);
            pendant(b, x, h, zb - 1, 1);
        }

        for (int x = 3; x < w - 3; x += 6) {
            b.set(x, 1, z1 - 1, Math.abs(x - c) > 1 ? Blocks.POTTED_FERN.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }

        // летний садик сзади
        if (z2 + 3 <= d - 1) {
            b.fill(0, 0, z2 + 1, w - 1, 0, d - 1, Blocks.GRASS_BLOCK);
            b.fill(1, 0, z2 + 1, w - 2, 0, d - 2, Blocks.SPRUCE_PLANKS);
            b.set(w - 2, 1, z2, (BlockState)null);
            b.set(w - 2, 2, z2, (BlockState)null);
            b.door(w - 2, 1, z2, s.door(), S, false);
            for (int x = 0; x < w; x++) {
                b.set(x, 1, d - 1, Blueprint.leaves(Blocks.FLOWERING_AZALEA_LEAVES));
            }

            for (int z = z2 + 1; z < d - 1; z++) {
                b.set(0, 1, z, Blueprint.leaves(Blocks.AZALEA_LEAVES));
                b.set(w - 1, 1, z, Blueprint.leaves(Blocks.AZALEA_LEAVES));
            }

            for (int x = 3; x < w - 3; x += 4) {
                parasol(b, in, x, Math.min(d - 3, z2 + 3), wool);
            }

            for (int x : new int[]{1, w - 2}) {
                b.set(x, 1, d - 2, Blueprint.lantern(false));
            }
        }

        return out;
    }

    /** Кинотеатр: фойе с кассой и попкорном, зал с экраном во всю стену и рядами красных диванов. */
    static CityArch.Built cinema(int w, int d) {
        CityArch.Built out = new CityArch.Built(w, 16, d);
        Blueprint b = out.b;
        Interior in = new Interior(b, "dark_oak", "white", "dark");
        int c = w / 2;
        int z1 = 1;
        int z2 = d - 2;
        int h = 8;
        b.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.SMOOTH_STONE);
        b.fill(0, 0, z1, w - 1, 0, z2, Blocks.POLISHED_BLACKSTONE);
        b.walls(0, 1, z1, w - 1, h, z2, Blocks.RED_TERRACOTTA);
        b.walls(0, 1, z1, w - 1, 1, z2, Blocks.POLISHED_BLACKSTONE_BRICKS);
        b.walls(0, h, z1, w - 1, h, z2, Blocks.SMOOTH_QUARTZ);
        b.fill(1, h, z1 + 1, w - 2, h, z2 - 1, Blocks.POLISHED_BLACKSTONE);
        b.fill(0, h + 1, z1, w - 1, h + 1, z2, Blueprint.slab(Blocks.SMOOTH_QUARTZ_SLAB, false));
        // фасад: пилястры, вывеска с лампами, афиши
        for (int x = 0; x < w; x += 4) {
            b.fill(x, 1, z1, x, h, z1, Blocks.QUARTZ_PILLAR);
        }

        b.fill(c - 3, 5, 0, c + 3, 5, 0, Blocks.BLACK_CONCRETE);
        b.fill(c - 3, 4, 0, c + 3, 4, 0, Blueprint.slab(Blocks.SMOOTH_QUARTZ_SLAB, true));
        b.fill(c - 3, 6, 0, c + 3, 6, 0, Blocks.SHROOMLIGHT);
        for (int x : new int[]{c - 7, c - 6, c + 6, c + 7}) {
            b.fill(x, 2, z1, x, 3, z1, (x & 1) == 0 ? Blocks.BLUE_GLAZED_TERRACOTTA : Blocks.MAGENTA_GLAZED_TERRACOTTA);
        }

        b.fill(c - 2, 1, z1, c + 2, 3, z1, PANE);
        b.fill(c - 1, 1, z1, c + 1, 3, z1, Blocks.SMOOTH_QUARTZ);
        b.door(c, 1, z1, Blocks.DARK_OAK_DOOR, N, false);
        b.door(c - 1, 1, z1, Blocks.DARK_OAK_DOOR, N, true);
        // фойе
        int zw = 5;
        b.fill(1, 1, zw, w - 2, h - 1, zw, Blocks.RED_TERRACOTTA);
        b.fill(1, 0, z1 + 1, w - 2, 0, zw - 1, Blocks.SMOOTH_QUARTZ);
        for (int x = c + 4; x <= c + 8; x++) {
            in.counter(x, 1, zw - 2, N);
        }

        b.set(c + 5, 2, zw - 2, Blocks.CAKE);
        CityArch.staff(out, new double[]{c + 6, zw - 1, 0});
        CityArch.guests(out, new double[]{c + 6, zw - 3, 1}, new double[]{c + 2, zw - 2, 3}, new double[]{c - 4, zw - 2, 2});
        in.sofa(2, 1, z1 + 1, E, 3, N, "red");
        in.sofa(6, 1, z1 + 1, E, 2, N, "red");
        out.plates.add(new CityArch.Plate(c + 6, 3, zw - 1, N, new String[]{"КАССА", "Билет — 3 ₮", "Попкорн — 1 ₮", ""}));
        for (int x : new int[]{4, c, w - 5}) {
            pendant(b, x, h, z1 + 2, 3);
        }

        // зал: два входа, экран слева, ряды лицом к нему
        for (int x : new int[]{c - 3, w - 5}) {
            b.fill(x, 1, zw, x, 2, zw, (BlockState)null);
            b.door(x, 1, zw, Blocks.DARK_OAK_DOOR, N, false);
        }

        int za = zw + 1;
        int zb = z2 - 1;
        b.fill(1, 0, za, w - 2, 0, zb, Blocks.RED_WOOL);
        b.fill(1, 2, za, 1, h - 2, zb, Blocks.WHITE_CONCRETE);
        b.fill(1, 1, za, 1, 1, zb, Blocks.BLACK_CONCRETE);
        b.fill(1, h - 1, za, 1, h - 1, zb, Blocks.BLACK_CONCRETE);
        for (int x = 6; x <= w - 3; x += 2) {
            in.sofa(x, 1, za + 1, S, Math.max(2, zb - za - 1), E, "red");
        }

        for (int x : new int[]{5, c, w - 6}) {
            b.set(x, 3, z2 - 1, Blueprint.facing(Blocks.WALL_TORCH, N));
        }

        return out;
    }

    /** Штадтбад: павильон с кассой и душевыми, за ним открытый бассейн с дорожками, шезлонги, зонты и сауна. */
    static CityArch.Built pool(int w, int d) {
        CityArch.Built out = new CityArch.Built(w, 16, d);
        Blueprint b = out.b;
        Interior in = new Interior(b, "birch", "white", "light");
        CityArch.Style s = CityArch.TOWN[7];
        int c = w / 2;
        b.fill(0, 0, 0, w - 1, 0, d - 1, Blocks.SMOOTH_STONE);
        int z1 = 1;
        int z2 = 8;
        CityArch.shell(b, s, 4, w - 5, z1, z2, 1, 4, true, true);
        for (int x = 5; x < w - 5; x++) {
            for (int z = z1 + 1; z < z2; z++) {
                b.set(x, 0, z, (x + z & 1) == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.LIGHT_BLUE_TERRACOTTA);
            }

            if (x % 4 != 0) {
                b.fill(x, 2, z1, x, 3, z1, PANE);
                b.fill(x, 2, z2, x, 3, z2, PANE);
            }
        }

        b.hipRoof(4, w - 5, z1 - 1, z2 + 1, 5, s.roof(), Blueprint.slab(s.roofSlab(), false), null);
        b.fill(c - 1, 1, z1, c + 1, 3, z1, s.trim());
        b.door(c, 1, z1, s.door(), N, false);
        b.fill(c - 1, 1, z2, c + 1, 3, z2, s.trim());
        b.door(c, 1, z2, s.door(), S, false);
        for (int x = c + 3; x <= c + 7; x++) {
            in.counter(x, 1, 4, N);
        }

        CityArch.staff(out, new double[]{c + 5, 5, 0}, new double[]{4, d - 6, 1});
        CityArch.guests(out, new double[]{c + 5, 3, 1}, new double[]{11, d - 4, 0}, new double[]{w - 12, d - 4, 0}, new double[]{4, 12, 3});
        out.plates.add(new CityArch.Plate(c + 5, 3, 7, N, new String[]{"ШТАДТБАД", "Плавание 2 ₮", "Сауна 3 ₮", ""}));
        // раздевалки: кабинки с занавеской-люком и шкафчики
        for (int x = 6; x <= c - 5; x += 3) {
            b.fill(x, 1, z2 - 3, x, 3, z2 - 1, s.trim());
            in.cabinet(x + 1, 1, z2 - 1, S, false);
        }

        in.sofa(6, 1, z1 + 1, E, 4, N, "light_blue");
        for (int x : new int[]{8, c, w - 9}) {
            b.set(x, 3, 4, CityArch.lamp());
        }

        // бассейн: чаша 2–3 блока, дорожки, лесенки
        int x0 = 6;
        int x1 = w - 7;
        int p0 = 12;
        int p1 = d - 6;
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            for (int z = p0 - 1; z <= p1 + 1; z++) {
                boolean rim = x < x0 || x > x1 || z < p0 || z > p1;
                int deep = x < c ? 2 : 3;
                for (int y = -deep; y <= 0; y++) {
                    b.set(x, y, z, rim ? Blocks.SMOOTH_QUARTZ : (y == -deep ? Blocks.LIGHT_BLUE_CONCRETE : Blocks.WATER));
                }

                if (!rim && (z - p0) % 3 == 2) {
                    b.set(x, -deep, z, Blocks.BLUE_CONCRETE);
                }

                if (!rim && (z - p0) % 3 == 2 && x % 6 == 0) {
                    b.set(x, -deep, z, Blocks.SEA_LANTERN);
                }
            }
        }

        for (int z = p0; z <= p1; z += Math.max(1, p1 - p0)) {
            b.set(x0, 0, z, Blueprint.stairs(Blocks.QUARTZ_STAIRS, W).setValue(BlockStateProperties.WATERLOGGED, true));
            b.set(x1, 0, z, Blueprint.stairs(Blocks.QUARTZ_STAIRS, E).setValue(BlockStateProperties.WATERLOGGED, true));
        }

        // шезлонги и зонты
        for (int x = 7; x < w - 7; x += 6) {
            b.set(x, 1, d - 3, Blueprint.stairs(Blocks.QUARTZ_STAIRS, S));
            b.set(x, 1, d - 4, Blueprint.slab(Blocks.QUARTZ_SLAB, false));
            b.set(x + 2, 1, d - 3, Blueprint.stairs(Blocks.QUARTZ_STAIRS, S));
            b.set(x + 2, 1, d - 4, Blueprint.slab(Blocks.QUARTZ_SLAB, false));
            b.fill(x + 1, 1, d - 3, x + 1, 3, d - 3, Blocks.OAK_FENCE);
            b.set(x + 1, 1, d - 4, Blueprint.lantern(false));
            for (int dx = 0; dx <= 2; dx++) {
                b.set(x + dx, 4, d - 3, dx == 1 ? Blocks.WHITE_WOOL : Blocks.YELLOW_WOOL);
                b.set(x + dx, 4, d - 4, dx == 1 ? Blocks.YELLOW_WOOL : Blocks.WHITE_WOOL);
            }
        }

        // сауна в углу
        b.fill(w - 5, 1, 10, w - 1, 3, 15, Blocks.SPRUCE_PLANKS);
        b.fill(w - 4, 1, 11, w - 2, 3, 14, (BlockState)null);
        b.fill(w - 5, 4, 10, w - 1, 4, 15, Blueprint.slab(Blocks.DARK_OAK_SLAB, false));
        b.fill(w - 2, 1, 12, w - 2, 1, 14, Blueprint.stairs(Blocks.SPRUCE_STAIRS, E));
        b.set(w - 3, 1, 11, Blocks.MAGMA_BLOCK);
        b.set(w - 2, 1, 11, Blocks.CAULDRON);
        b.set(w - 3, 3, 13, CityArch.lamp());
        b.door(w - 5, 1, 13, Blocks.SPRUCE_DOOR, W, false);
        // ограда и зелень
        for (int z = 0; z < d; z++) {
            for (int x : new int[]{0, w - 1}) {
                if (!b.has(x, 1, z)) {
                    b.set(x, 1, z, Blueprint.leaves(Blocks.AZALEA_LEAVES));
                }
            }
        }

        for (int x = 1; x < w - 1; x++) {
            b.set(x, 1, d - 1, Blueprint.leaves((x & 3) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
        }

        for (int x : new int[]{1, 2, 3, w - 4, w - 3, w - 2}) {
            b.set(x, 1, 0, Blueprint.leaves(Blocks.AZALEA_LEAVES));
        }

        CityArch.lampPost(b, 3, 18);
        CityArch.lampPost(b, w - 4, 18);
        CityArch.lampPost(b, 3, d - 3);
        CityArch.lampPost(b, w - 4, d - 3);
        return out;
    }
}

package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.Interior;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

final class CityInterior {
    private static final Map<Integer, Blueprint> CACHE = new ConcurrentHashMap<>();
    private static final String[] WOOD = new String[]{"oak", "spruce", "birch", "dark_oak", "cherry"};
    private static final String[] KITCHEN = new String[]{"white", "oak", "spruce", "white", "dark_oak"};
    private static final String[] METAL = new String[]{"light", "dark"};
    private static final String[] COLOR = new String[]{"light_gray", "gray", "brown", "green", "blue", "red", "white", "black"};
    private static final Block[] BED = new Block[]{
        Blocks.RED_BED, Blocks.BLUE_BED, Blocks.GREEN_BED, Blocks.YELLOW_BED, Blocks.WHITE_BED, Blocks.LIGHT_BLUE_BED
    };

    private CityInterior() {
    }

    static BlockState at(CityPlan.Parcel p, int width, int depth, int floors, int seed, boolean shop, int u, int dy, int t, Direction out, Direction plusU) {
        Blueprint b = CACHE.computeIfAbsent(p.id(), k -> layout(width, depth, floors, seed, shop));
        if (!b.has(u, dy, t)) {
            return null;
        }

        BlockState s = b.get(u, dy, t);

        Rotation rot = switch (out) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
        boolean mirror = rot.rotate(Direction.EAST) != plusU;
        if (mirror) {
            s = s.mirror(Mirror.FRONT_BACK);
        }

        return s.rotate(rot);
    }

    static Blueprint layout(int w, int d, int floors, int seed, boolean shop) {
        int h = floors * 4;
        Blueprint b = new Blueprint(w, h + 1, d);
        Interior in = new Interior(
            b, WOOD[Math.floorMod(seed >> 3, WOOD.length)], KITCHEN[Math.floorMod(seed >> 6, KITCHEN.length)], METAL[Math.floorMod(seed >> 9, METAL.length)]
        );
        String color = COLOR[Math.floorMod(seed >> 11, COLOR.length)];
        int x0 = 1;
        int x1 = w - 2;
        int z0 = 2;
        int z1 = d - 3;
        if (x1 - x0 >= 3 && z1 - z0 >= 3) {
            int cx = w / 2;
            Direction N = Direction.NORTH;
            Direction S = Direction.SOUTH;
            Direction E = Direction.EAST;
            Direction W = Direction.WEST;
            int lx = x1;
            int lz = z1;

            for (int y = 1; y < h; y++) {
                b.set(lx, y, lz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, N));
            }

            int y = 1;
            if (shop) {
                for (int x = x0; x < lx; x++) {
                    if ((x & 1) == 0) {
                        in.cabinet(x, y, z1, S, false);
                    } else {
                        in.drawer(x, y, z1, S);
                        in.crate(x, y + 1, z1);
                    }
                }

                int cz = Math.max(z0 + 2, z1 - 2);

                for (int x = x0; x <= x1 - 1; x++) {
                    if (x != cx) {
                        in.counter(x, y, cz, N);
                        if (x % 2 == 1) {
                            in.onTop(x, y + 1, cz, "storage_jar", N);
                        }
                    }
                }

                in.lamp(x0, y, z0, color);
            } else {
                in.fridge(x0, y, z1, S);
                if (x0 + 1 < lx) {
                    in.stove(x0 + 1, y, z1, S);
                }

                if (x0 + 2 < lx) {
                    in.sink(x0 + 2, y, z1, S);
                }

                for (int x = x0 + 3; x < lx; x++) {
                    in.counter(x, y, z1, S);
                    in.upper(x, y + 2, z1, S, (x & 1) == 0);
                }

                if (x0 + 3 < lx) {
                    in.onTop(x0 + 3, y + 1, z1, "microwave", S);
                }

                if (x0 + 2 < lx) {
                    in.upper(x0 + 2, y + 2, z1, S, false);
                }

                int tz = z1 - 2;
                if (tz - 1 > z0 + 2) {
                    for (int x = x0 + 1; x <= Math.min(x0 + 2, lx - 2); x++) {
                        if (x != cx || tz - 1 > z0 + 2) {
                            in.table(x, y, tz);
                            in.chair(x, y, tz - 1, N);
                            in.chair(x, y, tz + 1, S);
                        }
                    }
                }

                in.sofa(x0, y, z0, S, 2, W, color);
                in.lamp(x0, y, z0 + 2, color);
                in.drawer(x1, y, z0 + 1, E);
                in.tv(x1, y + 1, z0 + 1, E);
                // Генератор, как в домах Кредитограда: при покупке он заправлен и к нему протянуты провода
                // (свет, холодильник, плита, телевизор, компьютер) — см. CityLife.power.
                if (x1 != cx) {
                    in.generator(x1, y, z0, E);
                }
            }

            for (int k = 1; k < floors; k++) {
                y = k * 4 + 1;
                int room = (k + Math.floorMod(seed >> 14, 3)) % 3;
                if (room == 0 || k == 1) {
                    Block bed = BED[Math.floorMod(seed + k * 7, BED.length)];
                    b.set(x0, y, z0, bed.defaultBlockState().setValue(BedBlock.FACING, N).setValue(BedBlock.PART, BedPart.HEAD));
                    b.set(x0, y, z0 + 1, bed.defaultBlockState().setValue(BedBlock.FACING, N).setValue(BedBlock.PART, BedPart.FOOT));
                    in.drawer(x0, y, z0 + 2, W);
                    in.lamp(x0, y + 1, z0 + 2, color);
                    in.cabinet(x1, y, z0, E, false);
                    in.cabinet(x1, y + 1, z0, E, false);
                    if (lx - 1 > x0) {
                        in.desk(x0, y, z1, S);
                        in.computer(x0, y + 1, z1, S);
                        in.chair(x0, y, z1 - 1, N);
                    }
                } else if (room == 1) {
                    in.bath(x0, y, z0, E);
                    in.toilet(x0, y, z1, S);
                    if (x0 + 1 < lx) {
                        in.basin(x0 + 1, y, z1, S);
                    }

                    in.bathMat(x0 + 1, y, z0 + 1);
                    Block bed = BED[Math.floorMod(seed + k * 3, BED.length)];
                    if (x1 - 1 > cx) {
                        b.set(x1, y, z0, bed.defaultBlockState().setValue(BedBlock.FACING, N).setValue(BedBlock.PART, BedPart.HEAD));
                        b.set(x1, y, z0 + 1, bed.defaultBlockState().setValue(BedBlock.FACING, N).setValue(BedBlock.PART, BedPart.FOOT));
                        in.drawer(x1, y, z0 + 2, E);
                    }
                } else {
                    for (int z = z0; z < z1; z++) {
                        b.set(x0, y, z, Blocks.BOOKSHELF.defaultBlockState());
                        b.set(x0, y + 1, z, Blocks.BOOKSHELF.defaultBlockState());
                    }

                    in.armchair(x1, y, z0, E, color);
                    in.lamp(x1, y, z0 + 1, color);
                    in.desk(cx, y, z1, S);
                    in.chair(cx, y, z1 - 1, N);
                }
            }

            for (int z = z0; z <= z0 + 2; z++) {
                b.air(cx, 1, z);
                b.air(cx, 2, z);
            }

            if (!shop) {
                in.doorMat(cx, 1, z0, N);
            }

            for (int k = 0; k < floors; k++) {
                b.air(lx, k * 4 + 1, lz - 1);
                b.air(lx, k * 4 + 2, lz - 1);
            }

            return b;
        } else {
            return b;
        }
    }

    static void reset() {
        CACHE.clear();
    }
}

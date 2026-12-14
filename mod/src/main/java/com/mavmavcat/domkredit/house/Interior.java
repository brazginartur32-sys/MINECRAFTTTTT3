package com.mavmavcat.domkredit.house;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class Interior {
    private final Blueprint b;
    private final String wood;
    private final String kitchen;
    private final String metal;
    private final boolean mod;

    public Interior(Blueprint b, String wood, String kitchen, String metal) {
        this.b = b;
        this.wood = wood;
        this.kitchen = kitchen;
        this.metal = metal;
        this.mod = Furniture.present();
    }

    private static String dir(Direction d) {
        return d.getSerializedName();
    }

    private BlockState fm(String name, String props) {
        return this.mod ? Furniture.state(name, props) : null;
    }

    private void put(int x, int y, int z, BlockState modState, BlockState fallback) {
        BlockState s = modState != null ? modState : fallback;
        if (s != null && !s.isAir()) {
            this.b.set(x, y, z, s);
        }
    }

    private static Block vanilla(String id) {
        Identifier key = Identifier.withDefaultNamespace(id);
        return BuiltInRegistries.BLOCK.containsKey(key) ? BuiltInRegistries.BLOCK.getValue(key) : Blocks.OAK_PLANKS;
    }

    private Block woodStairs() {
        return vanilla(this.wood + "_stairs");
    }

    private Block woodSlab() {
        return vanilla(this.wood + "_slab");
    }

    public Interior counter(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm(this.kitchen + "_kitchen_cabinetry", "facing=" + dir(back)), Blocks.POLISHED_ANDESITE.defaultBlockState());
        return this;
    }

    public Interior drawers(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm(this.kitchen + "_kitchen_drawer", "facing=" + dir(back)), Blueprint.facing(Blocks.BARREL, Direction.UP));
        return this;
    }

    public Interior sink(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm(this.kitchen + "_kitchen_sink", "facing=" + dir(back)), Blueprint.waterCauldron());
        return this;
    }

    public Interior stove(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm(this.metal + "_stove", "facing=" + dir(back)), Blueprint.facing(Blocks.SMOKER, back.getOpposite()));
        if (this.mod) {
            this.put(x, y + 2, z, this.fm(this.metal + "_range_hood", "facing=" + dir(back)), null);
        }

        return this;
    }

    public Interior fridge(int x, int y, int z, Direction back) {
        if (this.mod) {
            this.put(x, y, z, this.fm(this.metal + "_freezer", "facing=" + dir(back)), null);
            this.put(x, y + 1, z, this.fm(this.metal + "_fridge", "facing=" + dir(back)), null);
        } else {
            this.b.set(x, y, z, Blueprint.facing(Blocks.BARREL, Direction.UP));
        }

        return this;
    }

    public Interior upper(int x, int y, int z, Direction back, boolean rightHinge) {
        if (this.mod) {
            this.put(x, y, z, this.fm(this.kitchen + "_kitchen_storage_cabinet", "facing=" + dir(back) + ",hinge=" + (rightHinge ? "right" : "left")), null);
        }

        return this;
    }

    public Interior onTop(int x, int y, int z, String what, Direction back) {
        if (!this.mod) {
            return this;
        }

        String name = switch (what) {
            case "microwave" -> this.metal + "_microwave";
            case "toaster" -> this.metal + "_toaster";
            case "cutting_board" -> this.wood + "_cutting_board";
            case "storage_jar" -> this.wood + "_storage_jar";
            default -> what;
        };
        String props = what.equals("plate") ? "" : "facing=" + dir(back);
        this.put(x, y, z, this.fm(name, props), null);
        return this;
    }

    public Interior bin(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm("recycle_bin", "facing=" + dir(back)), null);
        return this;
    }

    public Interior sofa(int x, int y, int z, Direction along, int len, Direction back, String color) {
        for (int i = 0; i < len; i++) {
            int xx = x + along.getStepX() * i;
            int zz = z + along.getStepZ() * i;
            this.put(xx, y, zz, this.fm(color + "_sofa", "facing=" + dir(back)), Blueprint.stairs(this.woodStairs(), back));
        }

        return this;
    }

    public Interior armchair(int x, int y, int z, Direction back, String color) {
        return this.sofa(x, y, z, Direction.EAST, 1, back, color);
    }

    public Interior table(int x, int y, int z) {
        this.put(x, y, z, this.fm(this.wood + "_table", ""), Blueprint.slab(this.woodSlab(), true));
        return this;
    }

    public Interior chair(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm(this.wood + "_chair", "facing=" + dir(back) + ",tucked=false"), Blueprint.stairs(this.woodStairs(), back));
        return this;
    }

    public Interior stool(int x, int y, int z, String color) {
        this.put(x, y, z, this.fm(color + "_stool", ""), Blocks.OAK_FENCE.defaultBlockState());
        return this;
    }

    public Interior drawer(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm(this.wood + "_drawer", "facing=" + dir(back)), Blueprint.facing(Blocks.BARREL, Direction.UP));
        return this;
    }

    public Interior cabinet(int x, int y, int z, Direction back, boolean rightHinge) {
        this.put(
            x,
            y,
            z,
            this.fm(this.wood + "_storage_cabinet", "facing=" + dir(back) + ",hinge=" + (rightHinge ? "right" : "left")),
            Blueprint.facing(Blocks.CHEST, back.getOpposite())
        );
        return this;
    }

    public Interior crate(int x, int y, int z) {
        this.put(x, y, z, this.fm(this.wood + "_crate", ""), Blueprint.facing(Blocks.BARREL, Direction.UP));
        return this;
    }

    public Interior desk(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm(this.wood + "_desk", "facing=" + dir(back)), Blueprint.slab(this.woodSlab(), true));
        return this;
    }

    public Interior tv(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm("television", "facing=" + dir(back)), null);
        return this;
    }

    public Interior computer(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm("computer", "facing=" + dir(back)), null);
        return this;
    }

    public Interior lamp(int x, int y, int z, String color) {
        this.put(
            x, y, z, this.fm(color + "_lamp", ""), Blocks.WHITE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true)
        );
        return this;
    }

    public Interior ceilingLight(int x, int y, int z) {
        if (this.mod) {
            this.put(x, y, z, this.fm(this.metal + "_ceiling_light", "face=ceiling,facing=north"), null);
        } else {
            this.flushLight(x, y + 1, z);
        }

        return this;
    }

    public Interior fan(int x, int y, int z) {
        if (this.mod) {
            this.put(x, y, z, this.fm(this.wood + "_" + this.metal + "_ceiling_fan", "facing=down"), null);
        } else {
            this.flushLight(x, y + 1, z);
        }

        return this;
    }

    private void flushLight(int x, int y, int z) {
        if (this.b.has(x, y, z)) {
            this.b.set(x, y, z, Blocks.SEA_LANTERN.defaultBlockState());
        }
    }

    public Interior entranceSwitch(int doorX, int doorY, int doorZ, Direction inward) {
        return this.roomSwitch(doorX, doorY, doorZ, inward);
    }

    public Interior roomSwitch(int doorX, int doorY, int doorZ, Direction inward) {
        if (!this.mod) {
            return this;
        }

        Direction right = inward.getClockWise();

        for (int k = 1; k <= 3; k++) {
            for (Direction side : new Direction[]{right, right.getOpposite()}) {
                for (boolean needFloor : new boolean[]{true, false}) {
                    int wx = doorX + side.getStepX() * k;
                    int wz = doorZ + side.getStepZ() * k;
                    int y = doorY + 1;
                    int sx = wx + inward.getStepX();
                    int sz = wz + inward.getStepZ();
                    if (solidWall(this.b.get(wx, y, wz)) && !this.b.has(sx, y, sz) && (!needFloor || !this.b.has(sx, doorY, sz))) {
                        boolean same = true;

                        for (int j = 1; j <= k; j++) {
                            int px = doorX + inward.getStepX() + side.getStepX() * j;
                            int pz = doorZ + inward.getStepZ() + side.getStepZ() * j;
                            if (solidWall(this.b.get(px, doorY, pz)) || solidWall(this.b.get(px, y, pz))) {
                                same = false;
                                break;
                            }
                        }

                        if (same) {
                            this.put(sx, y, sz, this.fm(this.metal + "_lightswitch", "face=wall,facing=" + dir(inward) + ",enabled=true"), null);
                            return this;
                        }
                    }
                }
            }
        }

        return this;
    }

    public Interior switchAt(int x, int y, int z, Direction facing) {
        this.put(x, y, z, this.fm(this.metal + "_lightswitch", "face=wall,facing=" + dir(facing) + ",enabled=true"), null);
        return this;
    }

    public Interior bathMat(int x, int y, int z) {
        if (!this.b.has(x, y, z)) {
            this.b.set(x, y, z, Blocks.LIGHT_BLUE_CARPET.defaultBlockState());
        }

        return this;
    }

    public Interior wallLight(int x, int y, int z, Direction facing) {
        if (this.mod) {
            this.put(x, y, z, this.fm(this.metal + "_ceiling_light", "face=wall,facing=" + dir(facing)), null);
        } else {
            this.flushLight(x - facing.getStepX(), y, z - facing.getStepZ());
        }

        return this;
    }

    private static boolean solidWall(BlockState s) {
        if (!s.isAir() && s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
            String n = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            return !n.contains("glass") && !n.contains("leaves") && !n.contains("door") && !n.contains("bookshelf");
        } else {
            return false;
        }
    }

    public Interior workbench(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm("workbench", "facing=" + dir(back)), Blocks.CRAFTING_TABLE.defaultBlockState());
        return this;
    }

    public Interior toilet(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm(this.kitchen + "_toilet", "facing=" + dir(back)), Blueprint.stairs(Blocks.QUARTZ_STAIRS, back));
        return this;
    }

    public Interior basin(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm(this.kitchen + "_basin", "facing=" + dir(back)), Blueprint.waterCauldron());
        return this;
    }

    public Interior bath(int x, int y, int z, Direction dir) {
        if (this.mod) {
            this.put(x, y, z, this.fm(this.kitchen + "_bath", "facing=" + dir(dir) + ",type=bottom"), null);
            this.put(x + dir.getStepX(), y, z + dir.getStepZ(), this.fm(this.kitchen + "_bath", "facing=" + dir(dir) + ",type=head"), null);
        } else {
            this.b.set(x, y, z, Blueprint.waterCauldron());
            this.b.set(x + dir.getStepX(), y, z + dir.getStepZ(), Blueprint.waterCauldron());
        }

        return this;
    }

    public Interior grill(int x, int y, int z, Direction back, String color) {
        this.put(x, y, z, this.fm(color + "_grill", "facing=" + dir(back)), Blueprint.facing(Blocks.SMOKER, back.getOpposite()));
        return this;
    }

    public Interior cooler(int x, int y, int z, Direction back, String color) {
        this.put(x, y, z, this.fm(color + "_cooler", "facing=" + dir(back)), Blueprint.facing(Blocks.BARREL, Direction.UP));
        return this;
    }

    public Interior hedge(int x, int y, int z, String leaf) {
        Block fallback = vanilla(leaf.equals("azalea") ? "azalea_leaves" : leaf + "_leaves");
        this.put(x, y, z, this.fm(leaf + "_hedge", ""), Blueprint.leaves(fallback));
        return this;
    }

    public Interior doorMat(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm("door_mat", "facing=" + dir(back)), vanilla("brown_carpet").defaultBlockState());
        return this;
    }

    public Interior generator(int x, int y, int z, Direction back) {
        this.put(x, y, z, this.fm(this.metal + "_electricity_generator", "facing=" + dir(back)), null);
        return this;
    }
}

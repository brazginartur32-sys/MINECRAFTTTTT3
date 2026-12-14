package com.mavmavcat.domkredit.taxi;

import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap.Types;

final class TaxiPlaces {
    static final int MOUNTAIN = 0;
    static final int NATURE = 1;
    static final int HOME = 2;
    static final int VILLAGE = 3;
    static final String[] PLACE = new String[]{"горы", "природа", "дом", "деревня"};
    private static final Set<ResourceKey<Biome>> FORESTS = Set.of(
        Biomes.FOREST,
        Biomes.FLOWER_FOREST,
        Biomes.BIRCH_FOREST,
        Biomes.OLD_GROWTH_BIRCH_FOREST,
        Biomes.CHERRY_GROVE,
        Biomes.TAIGA,
        Biomes.WINDSWEPT_FOREST,
        Biomes.SPARSE_JUNGLE
    );

    private TaxiPlaces() {
    }

    static TaxiPlaces.Search node(ServerLevel level, BlockPos from, RoadNet.Node n) {
        return new TaxiPlaces.NodeSearch(level, from, n);
    }

    static TaxiPlaces.Search create(ServerLevel level, int dest, BlockPos from, UUID owner) {
        return switch (dest) {
            case 0 -> new TaxiPlaces.Mountain(level, from);
            case 1 -> new TaxiPlaces.Nature(level, from);
            case 2 -> new TaxiPlaces.Home(level, from, owner);
            default -> new TaxiPlaces.Village(level, from);
        };
    }

    static boolean wet(ServerLevel level, int x, int y, int z) {
        Holder<Biome> b = level.getBiome(new BlockPos(x, y, z));
        return b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_BEACH);
    }

    static boolean standable(ServerLevel level, BlockPos feet) {
        BlockState below = level.getBlockState(feet.below());
        BlockState at = level.getBlockState(feet);
        BlockState head = level.getBlockState(feet.above());
        return below.isFaceSturdy(level, feet.below(), Direction.UP)
            && below.getFluidState().isEmpty()
            && !below.is(Blocks.MAGMA_BLOCK)
            && !below.is(BlockTags.CAMPFIRES)
            && !below.is(BlockTags.LEAVES)
            && at.getCollisionShape(level, feet).isEmpty()
            && at.getFluidState().isEmpty()
            && !at.is(Blocks.POWDER_SNOW)
            && !at.is(Blocks.SWEET_BERRY_BUSH)
            && !at.is(Blocks.CACTUS)
            && !at.is(Blocks.FIRE)
            && head.getCollisionShape(level, feet.above()).isEmpty()
            && head.getFluidState().isEmpty();
    }

    static BlockPos top(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return new BlockPos(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    static boolean ground(BlockState g) {
        return g.is(BlockTags.DIRT)
            || g.is(BlockTags.BASE_STONE_OVERWORLD)
            || g.is(BlockTags.SAND)
            || g.is(BlockTags.TERRACOTTA)
            || g.is(Blocks.GRAVEL)
            || g.is(Blocks.SNOW_BLOCK)
            || g.is(Blocks.CALCITE)
            || g.is(Blocks.DIRT_PATH)
            || g.is(Blocks.SANDSTONE)
            || g.is(Blocks.PACKED_ICE);
    }

    static BlockPos highest(ServerLevel level, int x, int z, int r) {
        BlockPos best = null;
        BlockPos bestSky = null;

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                BlockPos p = top(level, x + dx, z + dz);
                if (standable(level, p) && ground(level.getBlockState(p.below()))) {
                    if (best == null || p.getY() > best.getY()) {
                        best = p;
                    }

                    if (level.canSeeSky(p) && (bestSky == null || p.getY() > bestSky.getY())) {
                        bestSky = p;
                    }
                }
            }
        }

        return bestSky != null && best.getY() - bestSky.getY() <= 3 ? bestSky : best;
    }

    static float viewYaw(ServerLevel level, BlockPos top) {
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        RandomState rs = level.getChunkSource().randomState();
        float best = 0.0F;
        int low = Integer.MAX_VALUE;

        for (int d = 0; d < 16; d++) {
            double a = (Math.PI * 2) * d / 16.0;
            int h = gen.getBaseHeight(
                top.getX() + (int)Math.round(-Math.sin(a) * 40.0), top.getZ() + (int)Math.round(Math.cos(a) * 40.0), Types.WORLD_SURFACE_WG, level, rs
            );
            if (h < low) {
                low = h;
                best = (float)Math.toDegrees(a);
            }
        }

        return best;
    }

    static BlockPos nearest(ServerLevel level, BlockPos c, int r) {
        return nearest(level, c, r, true);
    }

    static BlockPos nearest(ServerLevel level, BlockPos c, int r, boolean sky) {
        for (int d = 0; d <= r; d++) {
            for (int dx = -d; dx <= d; dx++) {
                for (int dz = -d; dz <= d; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == d) {
                        BlockPos p = top(level, c.getX() + dx, c.getZ() + dz);
                        if (standable(level, p) && ground(level.getBlockState(p.below())) && (!sky || level.canSeeSky(p))) {
                            return p;
                        }
                    }
                }
            }
        }

        return null;
    }

    static BlockPos clearing(ServerLevel level, int x, int z, int r) {
        for (int d = 0; d <= r; d++) {
            for (int dx = -d; dx <= d; dx++) {
                for (int dz = -d; dz <= d; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == d) {
                        BlockPos p = top(level, x + dx, z + dz);
                        BlockState g = level.getBlockState(p.below());
                        if (standable(level, p)
                            && (g.is(BlockTags.DIRT) || g.is(Blocks.SNOW_BLOCK))
                            && level.getHeight(Types.MOTION_BLOCKING, p.getX(), p.getZ()) == p.getY()) {
                            return p;
                        }
                    }
                }
            }
        }

        return null;
    }

    static BlockPos onGround(ServerLevel level, int x, int z, int r, boolean paths) {
        for (int d = 0; d <= r; d++) {
            for (int dx = -d; dx <= d; dx++) {
                for (int dz = -d; dz <= d; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == d) {
                        BlockPos p = top(level, x + dx, z + dz);
                        BlockState g = level.getBlockState(p.below());
                        if ((!paths || g.is(Blocks.DIRT_PATH)) && standable(level, p) && level.canSeeSky(p)) {
                            return p;
                        }
                    }
                }
            }
        }

        return null;
    }

    static final class Home extends TaxiPlaces.Search {
        private final UUID owner;

        Home(ServerLevel level, BlockPos from, UUID owner) {
            super(level, from);
            this.owner = owner;
        }

        @Override
        void step() {
            BankData data = BankData.get(this.level.getServer());
            String dim = this.level.dimension().identifier().toString();
            BlockPos best = null;
            double bd = Double.MAX_VALUE;

            for (BankData.OwnedHouse h : data.housesOf(this.owner)) {
                if (h.placed && h.dimension.equals(dim)) {
                    Blueprint b = HouseType.byId(h.type).blueprint(h.furnished);
                    BlockPos door = BuildManager.toWorld(h.origin, h.rotation, b, b.width / 2, 1, -1);
                    double d = door.distSqr(this.from);
                    if (d < bd) {
                        bd = d;
                        best = door;
                    }
                }
            }

            for (BankData.SelfBuilt s : data.selfBuilt) {
                if (s.owner.equals(this.owner) && s.soldTo.isEmpty() && s.dimension.equals(dim) && s.min != null) {
                    BlockPos c = new BlockPos((s.min.getX() + s.max.getX()) / 2, s.min.getY(), s.max.getZ() + 2);
                    double d = c.distSqr(this.from);
                    if (d < bd) {
                        bd = d;
                        best = c;
                    }
                }
            }

            if (best == null) {
                this.failed("У вас пока нет своего дома — выберите другое место.");
            } else if (bd < 400.0) {
                this.failed("Так вы уже дома!");
            } else {
                BlockPos spot = TaxiPlaces.nearest(this.level, best, 6);
                if (spot == null) {
                    this.failed("К дому не подъехать — вокруг всё заставлено.");
                } else {
                    this.found(spot, "дом");
                }
            }
        }
    }

    static final class Mountain extends TaxiPlaces.Search {
        private final ChunkGenerator gen;
        private final RandomState rs;
        private final int sea;
        private int r = 96;
        private int i;
        private int n;

        Mountain(ServerLevel level, BlockPos from) {
            super(level, from);
            this.gen = level.getChunkSource().getGenerator();
            this.rs = level.getChunkSource().randomState();
            this.sea = level.getSeaLevel();
            this.ring();
        }

        private void ring() {
            this.n = Math.max(12, (int)Math.round((Math.PI * 2) * this.r / 40.0));
            this.i = 0;
        }

        private int h(int x, int z) {
            return this.gen.getBaseHeight(x, z, Types.WORLD_SURFACE_WG, this.level, this.rs);
        }

        @Override
        void step() {
            int budget = 48;

            while (budget > 0 && !this.done) {
                if (this.r > 1600) {
                    this.failed("Гор поблизости нет — только равнины да холмики.");
                    return;
                }

                double a = (Math.PI * 2) * this.i / this.n + this.r * 0.37;
                int x = this.from.getX() + (int)Math.round(Math.cos(a) * this.r);
                int z = this.from.getZ() + (int)Math.round(Math.sin(a) * this.r);
                budget--;
                int hh = this.h(x, z);
                if (hh >= this.sea + 20 && hh <= this.sea + 55 && !TaxiPlaces.wet(this.level, x, hh, z)) {
                    budget -= 24;
                    int[] top = this.climb(x, z, hh);
                    if (top != null) {
                        BlockPos spot = TaxiPlaces.highest(this.level, top[0], top[1], 6);
                        if (spot != null) {
                            this.found(spot, "небольшая гора");
                            return;
                        }
                    }
                }

                if (++this.i >= this.n) {
                    this.r += 32;
                    this.ring();
                }
            }
        }

        private int[] climb(int x, int z, int hh) {
            for (int k = 0; k < 10; k++) {
                int bx = x;
                int bz = z;
                int bh = hh;

                for (int d = 0; d < 8; d++) {
                    double a = (Math.PI / 4) * d;
                    int nx = x + (int)Math.round(Math.cos(a) * 8.0);
                    int nz = z + (int)Math.round(Math.sin(a) * 8.0);
                    int nh = this.h(nx, nz);
                    if (nh > bh) {
                        bx = nx;
                        bz = nz;
                        bh = nh;
                    }
                }

                if (bh == hh) {
                    break;
                }

                x = bx;
                z = bz;
                hh = bh;
            }

            if (hh >= this.sea + 22 && hh <= this.sea + 60) {
                int sum = 0;

                for (int d = 0; d < 8; d++) {
                    double a = (Math.PI / 4) * d;
                    sum += this.h(x + (int)Math.round(Math.cos(a) * 40.0), z + (int)Math.round(Math.sin(a) * 40.0));
                }

                return sum / 8 <= hh - 12 ? new int[]{x, z} : null;
            } else {
                return null;
            }
        }
    }

    static final class Nature extends TaxiPlaces.Search {
        private int r = 80;
        private int i;
        private int n;
        private int checked;
        private BlockPos best;
        private double bestScore = Double.MAX_VALUE;

        Nature(ServerLevel level, BlockPos from) {
            super(level, from);
            this.ring();
        }

        private void ring() {
            this.n = Math.max(10, (int)Math.round((Math.PI * 2) * this.r / 48.0));
            this.i = 0;
        }

        @Override
        void step() {
            int budget = 60;

            while (budget > 0 && !this.done) {
                if (this.r > 1300) {
                    if (this.best != null) {
                        this.found(this.best, "лес");
                    } else {
                        this.failed("Леса поблизости нет.");
                    }

                    return;
                }

                double a = (Math.PI * 2) * this.i / this.n + this.r * 0.61;
                int x = this.from.getX() + (int)Math.round(Math.cos(a) * this.r);
                int z = this.from.getZ() + (int)Math.round(Math.sin(a) * this.r);
                budget--;
                if (++this.i >= this.n) {
                    this.r += 48;
                    this.ring();
                }

                Holder<Biome> b = this.level.getBiome(new BlockPos(x, this.level.getSeaLevel() + 4, z));
                if (!TaxiPlaces.FORESTS.stream().noneMatch(b::is)) {
                    this.checked++;
                    double cover = this.canopy(x, z);
                    BlockPos spot = TaxiPlaces.clearing(this.level, x, z, 10);
                    if (spot != null) {
                        double score = Math.abs(cover - 0.3);
                        if (cover >= 0.12 && cover <= 0.55) {
                            this.found(spot, "лес");
                            return;
                        }

                        if (score < this.bestScore) {
                            this.bestScore = score;
                            this.best = spot;
                        }
                    }

                    if (this.checked >= 6 && this.best != null) {
                        this.found(this.best, "лес");
                    }

                    return;
                }
            }
        }

        private double canopy(int x, int z) {
            this.level.getChunk(x >> 4, z >> 4);
            int bx = x & -16;
            int bz = z & -16;
            int leaves = 0;

            for (int dx = 0; dx < 16; dx++) {
                for (int dz = 0; dz < 16; dz++) {
                    if (this.level.getHeight(Types.MOTION_BLOCKING, bx + dx, bz + dz) > this.level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, bx + dx, bz + dz)
                        )
                     {
                        leaves++;
                    }
                }
            }

            return leaves / 256.0;
        }
    }

    static final class NodeSearch extends TaxiPlaces.Search {
        private final RoadNet.Node n;

        NodeSearch(ServerLevel level, BlockPos from, RoadNet.Node n) {
            super(level, from);
            this.n = n;
        }

        @Override
        void step() {
            int px = this.n.x;
            int pz = this.n.z;
            if (RoadNet.parking(this.n.type)) {
                double yaw = Math.toRadians(this.n.dir);
                px = this.n.x + (int)Math.round(-Math.sin(yaw) * 5.0);
                pz = this.n.z + (int)Math.round(Math.cos(yaw) * 5.0);
            } else if (this.n.type == 0) {
                double a = Math.atan2(this.from.getZ() - this.n.z, this.from.getX() - this.n.x);
                px = this.n.x + (int)Math.round(Math.cos(a) * 11.5);
                pz = this.n.z + (int)Math.round(Math.sin(a) * 11.5);
            }

            RoadService.buildAround(this.level.getServer(), px, pz);
            BlockPos spot = new BlockPos(px, this.n.y, pz);
            if (!TaxiPlaces.standable(this.level, spot)) {
                spot = null;

                for (int d = 0; d <= 8 && spot == null; d++) {
                    for (int dx = -d; dx <= d && spot == null; dx++) {
                        for (int dz = -d; dz <= d && spot == null; dz++) {
                            if (Math.max(Math.abs(dx), Math.abs(dz)) == d) {
                                BlockPos p = TaxiPlaces.top(this.level, px + dx, pz + dz);
                                if (TaxiPlaces.standable(this.level, p)) {
                                    spot = p;
                                }
                            }
                        }
                    }
                }
            }

            if (spot == null) {
                this.failed("К этому месту сейчас не подъехать.");
            } else {
                this.found(spot, this.n.name);
            }
        }
    }

    abstract static class Search {
        final ServerLevel level;
        final BlockPos from;
        BlockPos result;
        String fail;
        String name = "";
        boolean done;

        Search(ServerLevel level, BlockPos from) {
            this.level = level;
            this.from = from;
        }

        abstract void step();

        void found(BlockPos spot, String what) {
            this.result = spot;
            this.name = what;
            this.done = true;
        }

        void failed(String why) {
            this.fail = why;
            this.done = true;
        }
    }

    static final class Village extends TaxiPlaces.Search {
        Village(ServerLevel level, BlockPos from) {
            super(level, from);
        }

        @Override
        void step() {
            BlockPos v = this.level.findNearestMapStructure(StructureTags.VILLAGE, this.from, 80, false);
            if (v == null) {
                this.failed("Деревень поблизости нет.");
            } else if (Math.abs(v.getX() - this.from.getX()) < 48 && Math.abs(v.getZ() - this.from.getZ()) < 48) {
                this.failed("Так мы уже в деревне!");
            } else {
                this.level.getChunk(v.getX() >> 4, v.getZ() >> 4);
                BlockPos spot = TaxiPlaces.onGround(this.level, v.getX(), v.getZ(), 24, true);
                if (spot == null) {
                    spot = TaxiPlaces.nearest(this.level, new BlockPos(v.getX(), 0, v.getZ()), 24);
                }

                if (spot == null) {
                    this.failed("До деревни не доехать.");
                } else {
                    this.found(spot, "деревня");
                }
            }
        }
    }
}

package com.mavmavcat.domkredit;

import com.mavmavcat.domkredit.metro.MetroNet;
import com.mavmavcat.domkredit.mixin.ItemEntityAccessor;
import com.mavmavcat.domkredit.rail.RailNet;
import com.mavmavcat.domkredit.road.RoadNet;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

public final class BuildCleanup {
    private static final long WINDOW = 3600L;
    private static int building;
    private static int breaking;
    private static final Long2LongOpenHashMap RECENT = new Long2LongOpenHashMap();
    private static final List<ItemEntity> DOOMED = new ArrayList<>();
    private static Set<Item> natural;

    private BuildCleanup() {
    }

    public static void run(ServerLevel level, int cx, int cz, Runnable build) {
        building++;

        try {
            build.run();
        } finally {
            building = Math.max(0, building - 1);
            mark(level, cx, cz);
            rescue(level, cx, cz);
        }
    }

    private static void rescue(ServerLevel level, int cx, int cz) {
        AABB box = new AABB(cx * 16 - 1, level.getMinY(), cz * 16 - 1, cx * 16 + 17, level.getMaxY(), cz * 16 + 17);

        for (Mob m : level.getEntitiesOfClass(Mob.class, box)) {
            if (m.isInWall()) {
                BlockPos p = m.blockPosition();

                for (int dy = 1; dy < 48; dy++) {
                    BlockPos q = p.above(dy);
                    if (level.getBlockState(q).getCollisionShape(level, q).isEmpty()
                        && level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty()) {
                        m.teleportTo(m.getX(), q.getY(), m.getZ());
                        break;
                    }
                }
            }
        }
    }

    public static void run(Runnable build) {
        building++;

        try {
            build.run();
        } finally {
            building = Math.max(0, building - 1);
        }
    }

    public static void mark(ServerLevel level, int cx, int cz) {
        long until = level.getGameTime() + 3600L;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                RECENT.put(ChunkPos.asLong(cx + dx, cz + dz), until);
            }
        }
    }

    public static void breakStart() {
        breaking++;
    }

    public static void breakEnd() {
        breaking = Math.max(0, breaking - 1);
    }

    public static boolean reject(ServerLevel level, ItemEntity item) {
        if (!ownerless(item)) {
            return false;
        } else if (building > 0) {
            return true;
        } else if (breaking <= 0 && !RECENT.isEmpty()) {
            long until = RECENT.get(ChunkPos.asLong(item.getBlockX() >> 4, item.getBlockZ() >> 4));
            return until > level.getGameTime() && !nearDeath(level, item)
                ? natural(item.getItem()) || level.getNearestPlayer(item.getX(), item.getY(), item.getZ(), 8.0, false) == null
                : false;
        } else {
            return false;
        }
    }

    public static boolean quietDecay(ServerLevel level, BlockPos pos) {
        return zone(level.getServer(), pos.getX() >> 4, pos.getZ() >> 4);
    }

    public static void onLoad(Entity e, ServerLevel level) {
        if (e instanceof ItemEntity item
            && item.getAge() > 0
            && level == level.getServer().overworld()
            && ownerless(item)
            && natural(item.getItem())
            && zone(level.getServer(), item.getBlockX() >> 4, item.getBlockZ() >> 4)) {
            item.setNeverPickUp();
            DOOMED.add(item);
        }
    }

    public static void tick(MinecraftServer server) {
        if (!DOOMED.isEmpty()) {
            for (ItemEntity item : DOOMED) {
                item.discard();
            }

            DOOMED.clear();
        }

        if (server.getTickCount() % 200 == 0 && !RECENT.isEmpty()) {
            long now = server.overworld().getGameTime();
            RECENT.long2LongEntrySet().removeIf(en -> en.getLongValue() <= now);
        }
    }

    public static void reset() {
        building = 0;
        breaking = 0;
        RECENT.clear();
        DOOMED.clear();
    }

    public static int recent() {
        return RECENT.size();
    }

    private static boolean ownerless(ItemEntity item) {
        ItemEntityAccessor a = (ItemEntityAccessor)item;
        return a.domkredit$getThrower() == null && a.domkredit$getTarget() == null;
    }

    private static boolean nearDeath(ServerLevel level, ItemEntity item) {
        for (Player p : level.players()) {
            if (p.isDeadOrDying() && p.distanceToSqr(item) < 16.0) {
                return true;
            }
        }

        return false;
    }

    private static boolean zone(MinecraftServer server, int cx, int cz) {
        LongOpenHashSet road = RoadNet.get(server).built;
        LongOpenHashSet metro = MetroNet.get(server).built;
        LongOpenHashSet rail = RailNet.get(server).done;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                long k = ChunkPos.asLong(cx + dx, cz + dz);
                if (road.contains(k) || metro.contains(k) || rail.contains(k)) {
                    return true;
                }
            }
        }

        return false;
    }

    public static boolean natural(ItemStack s) {
        if (!s.is(ItemTags.SAPLINGS)
            && !s.is(ItemTags.LEAVES)
            && !s.is(ItemTags.FLOWERS)
            && !s.is(ItemTags.SMALL_FLOWERS)
            && !s.is(ItemTags.LOGS)
            && !s.is(ItemTags.DIRT)
            && !s.is(ItemTags.SAND)
            && !s.is(ItemTags.FISHES)) {
            if (natural == null) {
                natural = Set.of(
                    Items.STICK,
                    Items.APPLE,
                    Items.WHEAT_SEEDS,
                    Items.BEETROOT_SEEDS,
                    Items.MELON_SEEDS,
                    Items.PUMPKIN_SEEDS,
                    Items.TORCHFLOWER_SEEDS,
                    Items.PITCHER_POD,
                    Items.COBBLESTONE,
                    Items.COBBLED_DEEPSLATE,
                    Items.GRAVEL,
                    Items.FLINT,
                    Items.CLAY_BALL,
                    Items.SANDSTONE,
                    Items.KELP,
                    Items.SEAGRASS,
                    Items.SEA_PICKLE,
                    Items.INK_SAC,
                    Items.GLOW_INK_SAC,
                    Items.COCOA_BEANS,
                    Items.SWEET_BERRIES,
                    Items.GLOW_BERRIES,
                    Items.VINE,
                    Items.LILY_PAD,
                    Items.MOSS_CARPET,
                    Items.MOSS_BLOCK,
                    Items.SUGAR_CANE,
                    Items.BAMBOO,
                    Items.CACTUS,
                    Items.DEAD_BUSH,
                    Items.SNOWBALL,
                    Items.BROWN_MUSHROOM,
                    Items.RED_MUSHROOM,
                    Items.STRING,
                    Items.FERN,
                    Items.SHORT_GRASS,
                    Items.TALL_GRASS,
                    Items.LARGE_FERN,
                    Items.HANGING_ROOTS,
                    Items.GLOW_LICHEN,
                    Items.POINTED_DRIPSTONE,
                    Items.TORCH,
                    Items.CLAY,
                    Items.MUD,
                    Items.ICE,
                    Items.SNOW,
                    Items.SNOW_BLOCK,
                    Items.STONE,
                    Items.ANDESITE,
                    Items.DIORITE,
                    Items.GRANITE,
                    Items.TUFF,
                    Items.CALCITE
                );
            }

            return natural.contains(s.getItem());
        } else {
            return true;
        }
    }
}

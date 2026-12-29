package com.mavmavcat.domkredit;

import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadNet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class MobFence {
    private static final int ROAD_MARGIN = 4;

    private MobFence() {
    }

    static boolean fenced(Entity e) {
        if (!(e instanceof Mob m && !(e instanceof ModNpc) && !(e instanceof Player))) {
            return false;
        } else if (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("domkredit")) {
            return false;
        } else {
            return !m.hasCustomName() && !m.isLeashed() && !(e instanceof OwnableEntity o && o.getOwnerReference() != null)
                ? !(m.getFirstPassenger() instanceof Player) && !(m.getVehicle() instanceof Player)
                : false;
        }
    }

    public static boolean inZone(ServerLevel level, double x, double y, double z) {
        return level != level.getServer().overworld()
            ? false
            : com.mavmavcat.domkredit.law.Campus.inside(level.getServer(), x, z) || com.mavmavcat.domkredit.law.Rada.inside(level.getServer(), x, z) || RailService.mobZone(x, y, z) || MetroService.inMetroAt(x, y, z, 2.0) || road(level, BlockPos.containing(x, y, z));
    }

    private static boolean road(ServerLevel level, BlockPos feet) {
        LongOpenHashSet built = RoadNet.get(level.getServer()).built;
        int cx = feet.getX() >> 4;
        int cz = feet.getZ() >> 4;
        boolean near = false;

        for (int dx = -1; dx <= 1 && !near; dx++) {
            for (int dz = -1; dz <= 1 && !near; dz++) {
                near = built.contains(ChunkPos.asLong(cx + dx, cz + dz));
            }
        }

        if (!near) {
            return false;
        }

        MutableBlockPos m = new MutableBlockPos();

        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (dx * dx + dz * dz <= 18) {
                    for (int dy = -3; dy <= 0; dy++) {
                        m.set(feet.getX() + dx, feet.getY() + dy, feet.getZ() + dz);
                        if (level.isLoaded(m)) {
                            BlockState st = level.getBlockState(m);
                            if (st.is(Blocks.POLISHED_DEEPSLATE) || st.is(Blocks.POLISHED_DEEPSLATE_SLAB)) {
                                return true;
                            }
                        }
                    }
                }
            }
        }

        return false;
    }

    public static boolean reject(ServerLevel level, Entity e) {
        return fenced(e) && inZone(level, e.getX(), e.getY(), e.getZ());
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 40 == 11) {
            ServerLevel level = server.overworld();
            Set<Mob> seen = new HashSet<>();

            for (ServerPlayer p : level.players()) {
                seen.addAll(level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(96.0, 48.0, 96.0), MobFence::fenced));
            }

            for (Mob m : seen) {
                if (!m.isRemoved() && inZone(level, m.getX(), m.getY(), m.getZ()) && (m instanceof Enemy || !outside(level, m))) {
                    m.discard();
                }
            }
        }
    }

    private static boolean outside(ServerLevel level, Mob m) {
        BlockPos base = m.blockPosition();
        MutableBlockPos q = new MutableBlockPos();

        for (int r = 3; r <= 14; r++) {
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8.0 + r;
                int x = base.getX() + (int)Math.round(Math.cos(a) * r);
                int z = base.getZ() + (int)Math.round(Math.sin(a) * r);

                for (int dy = 3; dy >= -4; dy--) {
                    q.set(x, base.getY() + dy, z);
                    if (level.isLoaded(q) && standable(level, q)) {
                        if (!inZone(level, x + 0.5, q.getY(), z + 0.5)) {
                            m.getNavigation().stop();
                            m.teleportTo(x + 0.5, q.getY(), z + 0.5);
                            return true;
                        }
                        break;
                    }
                }
            }
        }

        return false;
    }

    private static boolean standable(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty()
            && level.getFluidState(p).isEmpty()
            && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
            && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP);
    }
}

package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.metro.MetroStandEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class RoadBorder {
    private static final Map<UUID, long[]> STATE = new HashMap<>();
    private static long openUntil;
    private static boolean opened;
    private static UUID guard;
    private static List<BlockPos> cells;
    private static RailRoute cellsFor;
    private static final Map<UUID, double[]> LAST = new HashMap<>();
    private static final Map<UUID, Long> WARNED = new HashMap<>();

    private RoadBorder() {
    }

    static void reset() {
        LAST.clear();
        WARNED.clear();
        STATE.clear();
        openUntil = 0L;
        opened = false;
        guard = null;
        cells = null;
        cellsFor = null;
    }

    private static List<BlockPos> cells(RailRoute r) {
        if (cellsFor != r) {
            double b = RailRoad.barrierS(r);
            int rt = RailRoad.top(r, b);
            double[] c = RailRoads(r, b, 38.0);
            List<BlockPos> out = new ArrayList<>();
            int k0 = (int)Math.round(b);

            for (int x = (int)Math.floor(c[0]) - 7; x <= (int)Math.floor(c[0]) + 7; x++) {
                for (int z = (int)Math.floor(c[2]) - 7; z <= (int)Math.floor(c[2]) + 7; z++) {
                    RailBuilder.Place pl = RailBuilder.place(r, x + 0.5, z + 0.5, Math.max(0, k0 - 30), Math.min(r.n - 1, k0 + 30));
                    if (RailRoad.barrierCell(r, pl)) {
                        out.add(new BlockPos(x, rt, z));
                    }
                }
            }

            cells = out;
            cellsFor = r;
        }

        return cells;
    }

    /** Пропуск получен: шлагбаум проверит заново. */
    public static void forget(UUID id) {
        STATE.remove(id);
    }

    private static double[] RailRoads(RailRoute r, double s, double v) {
        double[] c = r.at(s);
        double[] f = r.dir(s);
        return new double[]{c[0] - f[1] * v, c[1], c[2] + f[0] * v};
    }

    static void tick(MinecraftServer server, RailLine line, long now) {
        if (now % 5L == 2L) {
            RailRoute r = line.route;
            ServerLevel level = server.overworld();
            double b = RailRoad.barrierS(r);
            int rt = RailRoad.top(r, b);
            double[] c = RailRoads(r, b, 38.0);
            guardLine(server, level, r, b, now);
            STATE.keySet().removeIf(id -> {
                ServerPlayer px = server.getPlayerList().getPlayer(id);
                return px == null || px.level() != level || px.distanceToSqr(c[0], rt, c[2]) > 4096.0;
            });
            if (level.hasChunk((int)Math.floor(c[0]) >> 4, (int)Math.floor(c[2]) >> 4)) {
                boolean near = false;
                int k0 = (int)Math.round(b);

                for (ServerPlayer p : level.players()) {
                    if (p.distanceToSqr(c[0], rt, c[2]) > 4096.0) {
                        STATE.remove(p.getUUID());
                    } else {
                        near = true;
                        RailBuilder.Place pl = RailBuilder.place(r, p.getX(), p.getZ(), Math.max(0, k0 - 80), Math.min(r.n - 1, k0 + 80));
                        double ds = pl.s() - b;
                        double dv = pl.v() - 38.0;
                        long[] st = STATE.get(p.getUUID());
                        if (st != null && st[1] == 1L && now - st[3] < 1200L && Math.abs(ds) < 16.0 && Math.abs(dv) < 7.5) {
                            openUntil = Math.max(openUntil, now + 30L);
                        }

                        if (!(Math.abs(dv) > 5.0) && !(Math.abs(ds) > 9.0) && !(Math.abs(ds) < 1.2)) {
                            boolean entering = ds < 0.0;
                            boolean fresh = st == null
                                || st[2] != (entering ? 1 : 0)
                                || st[1] == 2L && now - st[3] > 600L
                                || st[1] == 1L && now - st[3] > 1200L;
                            if (fresh) {
                                STATE.put(p.getUUID(), new long[]{now, 0L, entering ? 1L : 0L, 0L});
                                ModChat.send(
                                    p,
                                    RailNpcs.tag(
                                        "Пограничник",
                                        entering
                                            ? "Здравствуйте! Пограничный контроль " + RailConfig.get().countryOf + ". Документы, пожалуйста."
                                            : "Здравствуйте! Пограничный контроль на выезд. Документы, пожалуйста."
                                    )
                                );
                            } else if (st[1] == 0L && now - st[0] >= 40L) {
                                String law = com.mavmavcat.domkredit.law.Abroad.check(p, entering);
                                String war = law != null ? law : com.mavmavcat.domkredit.war.WarBorder.refuse(p, entering);
                                if (war != null) {
                                    ModChat.send(p, RailNpcs.tag("Пограничник", war));
                                }

                                boolean ok = war == null && RailBorder.roadCheck(p, entering);
                                st[1] = ok ? 1L : 2L;
                                st[3] = now;
                                if (ok) {
                                    openUntil = now + 300L;
                                    ModChat.send(p, RailNpcs.tag("Пограничник", entering ? "Проезжайте. Счастливого пути!" : "Проезжайте. С возвращением!"));
                                }
                            }
                        }
                    }
                }

                barrier(level, r, now < openUntil);
                if (near && now % 100L == 7L) {
                    guard(level, r, b, rt);
                }
            }
        }
    }

    private static void guardLine(MinecraftServer server, ServerLevel level, RailRoute r, double b, long now) {
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && !p.isCreative()) {
                int k = r.nearest(p.getX(), p.getZ(), -1, 0);
                double[] c = r.at(k);
                double[] f = r.dir(k);
                double dx = p.getX() - c[0];
                double dz = p.getZ() - c[2];
                double s = k + dx * f[0] + dz * f[1];
                double v = dx * -f[1] + dz * f[0];
                UUID id = p.getUUID();
                if (!(Math.abs(v) > 400.0) && !(Math.abs(s - b) > 80.0)) {
                    Entity veh = p.getRootVehicle();
                    boolean train = veh instanceof RailCarEntity || veh instanceof MetroStandEntity;
                    int side = s < b ? -1 : 1;
                    Travel.Person tp = Travel.get(server).of(id);
                    int legal = tp.abroad ? 1 : -1;
                    long[] st = STATE.get(id);
                    boolean passing = st != null && st[1] == 1L && now - st[3] < 1200L;
                    if (!train && !passing && side != legal) {
                        double[] last = LAST.get(id);
                        double tx;
                        double ty;
                        double tz;
                        if (last != null && (int)last[3] == legal && Math.hypot(last[0] - veh.getX(), last[2] - veh.getZ()) < 24.0) {
                            tx = last[0];
                            ty = last[1];
                            tz = last[2];
                        } else {
                            double back = b + legal * 4;
                            double[] cb = r.at(back);
                            double[] fb = r.dir(back);
                            tx = cb[0] - fb[1] * v;
                            tz = cb[2] + fb[0] * v;
                            ty = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(tx), (int)Math.floor(tz));
                        }

                        veh.teleportTo(tx, ty, tz);
                        veh.setDeltaMovement(Vec3.ZERO);
                        if (now - WARNED.getOrDefault(id, -1000L) > 60L) {
                            WARNED.put(id, now);
                            ModChat.send(
                                p,
                                RailNpcs.tag(
                                    "Пограничник",
                                    legal < 0
                                        ? "Стой! Въезд в " + RailConfig.get().countryIn + " — только через КПП, с проверкой документов."
                                        : "Стой! Выезд — только через КПП: сначала штамп о выезде."
                                )
                            );
                        }
                    } else {
                        LAST.put(id, new double[]{veh.getX(), veh.getY(), veh.getZ(), side});
                    }
                } else {
                    LAST.remove(id);
                }
            }
        }
    }

    private static void barrier(ServerLevel level, RailRoute r, boolean open) {
        if (open != opened || level.getGameTime() % 100L == 0L) {
            boolean all = true;

            for (BlockPos p : cells(r)) {
                if (!level.isLoaded(p)) {
                    all = false;
                } else if (open) {
                    if (!level.getBlockState(p).isAir()) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    }
                } else if (!level.getEntities(
                        (Entity)null, new AABB(p).inflate(0.2, 1.0, 0.2), e -> e instanceof ServerPlayer || e.isVehicle() || e instanceof CarEntity
                    )
                    .isEmpty()) {
                    all = false;
                } else {
                    RailRoute rr = r;
                    int k0 = (int)Math.round(RailRoad.barrierS(rr));
                    RailBuilder.Place pl = RailBuilder.place(rr, p.getX() + 0.5, p.getZ() + 0.5, Math.max(0, k0 - 30), Math.min(rr.n - 1, k0 + 30));
                    BlockState want = RailRoad.barrier(pl.v());
                    if (level.getBlockState(p) != want) {
                        level.setBlock(p, want, 3);
                    }
                }
            }

            if (all) {
                opened = open;
            }
        }
    }

    private static void guard(ServerLevel level, RailRoute r, double b, int rt) {
        Entity g = guard == null ? null : level.getEntity(guard);
        if (g == null || !g.isAlive()) {
            double[] at = RailRoads(r, b, 45.5);
            if (level.hasChunk((int)Math.floor(at[0]) >> 4, (int)Math.floor(at[2]) >> 4)) {
                RailNpcEntity npc = ModEntities.RAIL_BORDER.create(level, EntitySpawnReason.TRIGGERED);
                if (npc != null) {
                    double[] f = r.dir(b);
                    float yaw = (float)Math.toDegrees(Math.atan2(-f[1], -f[0]));
                    npc.snapTo(Math.floor(at[0]) + 0.5, rt, Math.floor(at[2]) + 0.5, yaw, 0.0F);
                    npc.setYHeadRot(yaw);
                    npc.setYBodyRot(yaw);
                    level.addFreshEntity(npc);
                    guard = npc.getUUID();
                }
            }
        }
    }

    public static String debugState(ServerPlayer p) {
        long[] st = STATE.get(p.getUUID());
        ServerLevel level = p.level().getServer().overworld();
        Entity g = guard == null ? null : level.getEntity(guard);
        return "шлагбаум "
            + (opened ? "поднят" : "опущен")
            + ", решение "
            + (st == null ? -1L : st[1])
            + ", пограничник "
            + (g != null && g.isAlive() ? "в будке" : "нет");
    }
}

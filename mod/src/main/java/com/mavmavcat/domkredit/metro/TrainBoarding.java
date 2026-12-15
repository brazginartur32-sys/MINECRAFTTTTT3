package com.mavmavcat.domkredit.metro;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.net.MetroWalkPayload;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class TrainBoarding {
    private static final Map<UUID, Long> LAST_RIDE = new HashMap<>();
    private static final Set<UUID> STAND_REQUESTS = new HashSet<>();

    private TrainBoarding() {
    }

    public static void reset() {
        LAST_RIDE.clear();
        STAND_REQUESTS.clear();
    }

    public static void board(ServerPlayer p, MetroCarEntity car, double along, double lat) {
        CarLayout lay = car.layout();
        boolean seatTarget = !Double.isNaN(along) && Math.abs(lat) >= 0.55 && lay.seatAt(along);
        Entity v = p.getVehicle();
        boolean standingHere = v instanceof MetroStandEntity st
            && st.getType() == car.standType()
            && st.track() == car.track()
            && st.train() == car.train()
            && st.car() == car.car();
        if (v != car && !standingHere) {
            if (!p.isPassenger()) {
                if (com.mavmavcat.domkredit.rail.RailNpcs.barred(p, car)) {
                    p.displayClientMessage(Component.literal("Контролёр уже высадил вас из этого поезда — садитесь в следующий.").withStyle(ChatFormatting.RED), true);
                } else if (!car.doorsOpen()) {
                    p.displayClientMessage(Component.literal("Двери закрыты — дождитесь остановки поезда на станции.").withStyle(ChatFormatting.YELLOW), true);
                } else {
                    double a = Double.isNaN(along) ? lay.doors[0] : (lay.inDoor(along) ? along : lay.nearestDoor(along));
                    walk(p, car, a, lay.wall - 0.1, true);
                }
            }
        } else {
            boolean own = v == car && seatTarget && Math.abs(car.seatOf(p)[0] - along) < 0.7 && Math.signum(lat) == car.seatOf(p)[1];
            if (seatTarget && !own) {
                int seat = car.seatNear(along, lat);
                if (seat < 0) {
                    p.displayClientMessage(Component.literal("Свободных мест нет — можно ехать стоя.").withStyle(ChatFormatting.YELLOW), true);
                    return;
                }

                if (v == car) {
                    p.removeVehicle();
                }

                car.preferSeat = seat;
                sit(p, car);
                car.preferSeat = -1;
            } else if (v == car) {
                standUp(p, car);
            }
        }
    }

    public static void sit(ServerPlayer p, MetroCarEntity car) {
        if (car.freeSeats() <= 0) {
            p.displayClientMessage(Component.literal("Свободных мест нет — можно ехать стоя.").withStyle(ChatFormatting.YELLOW), true);
        } else {
            if (p.isPassenger()) {
                p.removeVehicle();
            }

            if (p.startRiding(car, true, true)) {
                float yaw = car.seatYaw(p);
                p.setYRot(yaw);
                p.setYHeadRot(yaw);
                car.positionRider(p);
                look(p, yaw, -0.15);
                String next = car.nextStop();
                p.displayClientMessage(
                    Component.literal(
                        "Вы сели"
                            + (next.isEmpty() ? "" : " · следующая остановка «" + next + "»")
                            + ". Shift — встать; выйти — Shift на станции, когда откроются двери."
                    ),
                    true
                );
            }
        }
    }

    public static void walk(ServerPlayer p, MetroCarEntity car, double along, double lat, boolean face) {
        ServerLevel level = p.level();
        MetroStandEntity stand = car.newStand(level);
        if (stand != null) {
            stand.setup(car.track(), car.train(), car.car());
            stand.place(along, lat);
            Vec3 at = stand.floorAt(stand.along(), stand.lat(), stand.time());
            stand.snapTo(at.x, at.y, at.z, car.getYRot(), 0.0F);
            level.addFreshEntity(stand);
            stand.register();
            if (p.isPassenger()) {
                p.removeVehicle();
            }

            if (p.startRiding(stand, true, true)) {
                stand.positionRider(p);
                if (face) {
                    float yaw = stand.faceYaw() + 180.0F;
                    p.setYRot(yaw);
                    p.setYHeadRot(yaw);
                    look(p, yaw, 0.0);
                }

                p.displayClientMessage(
                    Component.literal("Вы в вагоне: ходите как обычно, сесть — ПКМ по сиденью. Выйти — в открытую дверь или Shift на станции."), true
                );
            } else {
                stand.discard();
            }
        }
    }

    public static void standUp(ServerPlayer p, MetroCarEntity car) {
        double[] seat = car.seatOf(p);
        walk(p, car, seat[0], seat[1] * 0.5, false);
    }

    public static void walkIn(MinecraftServer server, ServerLevel level, long time, Iterable<? extends MetroCarEntity> cars) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() == level && !p.isSpectator()) {
                if (!(p.getVehicle() instanceof MetroCarEntity) && !(p.getVehicle() instanceof MetroStandEntity)) {
                    Long last = LAST_RIDE.get(p.getUUID());
                    if (!p.isPassenger() && !p.isShiftKeyDown() && (last == null || time - last >= 40L)) {
                        for (MetroCarEntity car : cars) {
                            if (!car.isRemoved() && !(p.distanceToSqr(car) > 196.0) && car.doorsOpen() && !com.mavmavcat.domkredit.rail.RailNpcs.barred(p, car)) {
                                double[] l = local(car, p.position());
                                double dy = p.getY() - car.getY();
                                CarLayout lay = car.layout();
                                boolean door = lay.inDoor(l[0]) && l[1] > 0.0 && l[1] < lay.width / 2.0;
                                if ((door || Math.abs(l[1]) < lay.wall) && Math.abs(l[0]) < lay.len / 2.0 - 0.6 && dy > -1.2 && dy < 2.2) {
                                    walk(p, car, l[0], l[1], false);
                                    break;
                                }
                            }
                        }
                    }
                } else {
                    LAST_RIDE.put(p.getUUID(), time);
                }
            }
        }
    }

    public static double[] local(MetroCarEntity car, Vec3 pos) {
        double[] a = car.axes();
        double dx = pos.x - car.getX();
        double dz = pos.z - car.getZ();
        return new double[]{dx * a[0] + dz * a[1], dx * a[2] + dz * a[3]};
    }

    public static String debugWalkIn(ServerPlayer p, Iterable<? extends MetroCarEntity> cars) {
        MetroCarEntity best = null;

        for (MetroCarEntity car : cars) {
            if (!car.isRemoved() && (best == null || p.distanceToSqr(car) < p.distanceToSqr(best))) {
                best = car;
            }
        }

        if (best == null) {
            return "вагонов нет";
        }

        double[] l = local(best, p.position());
        Long last = LAST_RIDE.get(p.getUUID());
        return String.format(
            Locale.ROOT,
            "вагон %d/%d: вдоль %.2f вбок %.2f выше %.2f, двери %s, после поездки %s тактов, едет %s, shift %s",
            best.train(),
            best.car(),
            l[0],
            l[1],
            p.getY() - best.getY(),
            best.doorsOpen(),
            last == null ? "—" : String.valueOf(p.level().getGameTime() - last),
            p.isPassenger(),
            p.isShiftKeyDown()
        );
    }

    public static void walkTo(ServerPlayer p, MetroWalkPayload w) {
        if (p.getVehicle() instanceof MetroStandEntity st && st.getId() == w.stand()) {
            st.walkTo(w.along(), w.lat());
        }
    }

    public static void look(ServerPlayer p, float yaw, double dy) {
        double r = Math.toRadians(yaw);
        p.lookAt(Anchor.EYES, p.getEyePosition().add(-Math.sin(r) * 3.0, dy, Math.cos(r) * 3.0));
    }

    public static void requestStand(ServerPlayer p) {
        STAND_REQUESTS.add(p.getUUID());
    }

    public static void processStandRequests(MinecraftServer server) {
        if (!STAND_REQUESTS.isEmpty()) {
            for (UUID id : STAND_REQUESTS) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null && p.getVehicle() instanceof MetroCarEntity car) {
                    standUp(p, car);
                }
            }

            STAND_REQUESTS.clear();
        }
    }

    public static void exitBlocked(ServerPlayer p) {
        ModChat.send(
            p,
            Component.literal("[Поезд] ")
                .withStyle(ChatFormatting.RED)
                .append(Component.literal("Двери закрыты. Выйти можно на станции, когда откроются двери (Shift).").withStyle(ChatFormatting.WHITE))
        );
    }
}

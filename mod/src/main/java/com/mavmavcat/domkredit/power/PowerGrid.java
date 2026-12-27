package com.mavmavcat.domkredit.power;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.HouseType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public final class PowerGrid {
    private static List<PowerGrid.Area> areas = new ArrayList<>();
    private static int builtTick = Integer.MIN_VALUE;
    private static MinecraftServer builtFor;

    private PowerGrid() {
    }

    private static List<PowerGrid.Area> areas(MinecraftServer server) {
        int t = server.getTickCount();
        if (builtFor == server && t - builtTick < 20 && t >= builtTick) {
            return areas;
        }

        List<PowerGrid.Area> out = new ArrayList<>();
        BankData data = BankData.get(server);

        for (BankData.OwnedHouse h : data.houses) {
            if (h.placed && h.origin != null) {
                ServerLevel level = BuildManager.levelOf(server, h);
                if (level != null) {
                    out.add(
                        new PowerGrid.Area(h.dimension, BuildManager.bounds(BuildManager.blueprintOf(level, h), h.origin, h.rotation).inflatedBy(1), h, null, null)
                    );
                }
            }
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.state == 9 && s.min != null && s.max != null) {
                out.add(new PowerGrid.Area(s.dimension, BoundingBox.fromCorners(s.min, s.max).inflatedBy(1), null, s, null));
            }
        }

        for (com.mavmavcat.domkredit.rail.CityLife.CityHome b : com.mavmavcat.domkredit.rail.CityLife.cityHomes(server)) {
            out.add(new PowerGrid.Area(Level.OVERWORLD.identifier().toString(), b.box().inflatedBy(1), null, null, b.util()));
        }

        areas = out;
        builtTick = t;
        builtFor = server;
        return out;
    }

    public static void reset() {
        areas = new ArrayList<>();
        builtTick = Integer.MIN_VALUE;
        builtFor = null;
    }

    private static PowerGrid.Area areaAt(ServerLevel level, BlockPos pos) {
        String dim = level.dimension().identifier().toString();

        for (PowerGrid.Area a : areas(level.getServer())) {
            if (a.dim.equals(dim) && a.box.isInside(pos)) {
                return a;
            }
        }

        return null;
    }

    public static PowerGrid.State at(ServerLevel level, BlockPos pos) {
        PowerGrid.Area a = areaAt(level, pos);
        if (a == null) {
            return PowerGrid.State.NO_HOUSE;
        } else if (a.gazebo()) {
            return PowerGrid.State.GAZEBO;
        } else if (a.paused()) {
            return PowerGrid.State.PAUSED;
        } else if (a.unpaid()) {
            return PowerGrid.State.UNPAID;
        } else if (a.abroad()) {
            return com.mavmavcat.domkredit.war.WarService.cityDark(level.getServer()) ? PowerGrid.State.BLACKOUT : PowerGrid.State.ON;
        } else {
            return DtekService.outageNow(level.getServer()) ? PowerGrid.State.OUTAGE : PowerGrid.State.ON;
        }
    }

    public static boolean nearHouse(ServerLevel level, BlockPos pos, int inflate) {
        String dim = level.dimension().identifier().toString();

        for (PowerGrid.Area a : areas(level.getServer())) {
            if (a.dim.equals(dim) && a.box.inflatedBy(inflate).isInside(pos)) {
                return true;
            }
        }

        return false;
    }

    public static String why(PowerGrid.State s, MinecraftServer server) {
        return switch (s) {
            case ON -> "Ток есть.";
            case NO_HOUSE -> "Розетка не подключена к электросети: она работает только в доме — купленном в банке или своём, зарегистрированном в Дії.";
            case GAZEBO -> "Беседка не подключена к электросети.";
            case UNPAID -> "Свет отключили за неуплату коммуналки — оплатите в приложении «ЖКХ».";
            case BLACKOUT -> "Штадтверке повреждено обстрелом: света в городе нет, пока его не починят.";
            case PAUSED -> "Коммуналка этого дома приостановлена — возобновите её в приложении «ЖКХ».";
            case OUTAGE -> {
                long until = DtekService.outageUntil(server);
                yield "Отключение света по графику ДТЕК" + (until >= 0L ? " до " + DtekService.clock(until) : "") + ".";
            }
        };
    }

    public static BlockPos socketNear(Level level, BlockPos pos, int r, int dy) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;

        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-r, -dy, -r), pos.offset(r, dy, r))) {
            if (level.getBlockState(p).is(ModBlocks.SOCKET)) {
                double d = p.distSqr(pos);
                if (d < bd) {
                    bd = d;
                    best = p.immutable();
                }
            }
        }

        return best;
    }

    private record Area(String dim, BoundingBox box, BankData.OwnedHouse house, BankData.SelfBuilt self, com.mavmavcat.domkredit.rail.Country.Util city) {
        /** Дом в Штайнбурге: своя энергосеть. */
        boolean abroad() {
            return this.house == null && this.self == null;
        }

        boolean unpaid() {
            if (this.abroad()) {
                return this.city != null && this.city.off;
            }

            return this.house != null ? this.house.utilOff && this.house.soldTo.isEmpty() : this.self.utilOff && this.self.soldTo.isEmpty();
        }

        boolean paused() {
            if (this.abroad()) {
                return this.city != null && this.city.paused;
            }

            return this.house != null ? this.house.utilPaused && this.house.soldTo.isEmpty() : this.self.utilPaused && this.self.soldTo.isEmpty();
        }

        boolean gazebo() {
            return this.house != null && HouseType.byId(this.house.type).isGazebo();
        }
    }

    public enum State {
        ON,
        NO_HOUSE,
        GAZEBO,
        UNPAID,
        PAUSED,
        /** Штайнбург без света: попали в Штадтверке. */
        BLACKOUT,
        OUTAGE;
    }
}

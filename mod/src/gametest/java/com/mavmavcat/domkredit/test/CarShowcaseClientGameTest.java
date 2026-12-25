package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.car.CarType;
import com.mavmavcat.domkredit.taxi.TaxiEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Витрина машин (включается -Ddkm.carTest): все модели в ряд, снимки снаружи и из-за руля
 * (видно ли дорогу через лобовое, стоит ли телефон в держателе). Снимки — в screenshots/car_*.png.
 */
public class CarShowcaseClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-CARS");

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.carTest") == null) {
            return;
        }
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(6);
            mc.options.hideGui = false;
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(200); // пока сервер занят планом мира, штатное ожидание чанков не дожидается
            int[] base = sp.getServer().computeOnServer(s -> {
                ServerLevel level = s.overworld();
                ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                int x = p.getBlockX();
                int z = p.getBlockZ();
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                return new int[]{x, y, z};
            });
            int x0 = base[0], y0 = base[1] + 6, z0 = base[2];
            // ровная площадка-асфальт, чтобы снимки были сравнимы
            sp.getServer().runCommand("fill " + (x0 - 8) + " " + (y0 - 1) + " " + (z0 - 14) + " " + (x0 + 40) + " " + (y0 - 1) + " " + (z0 + 30) + " minecraft:polished_deepslate");
            sp.getServer().runCommand("fill " + (x0 - 8) + " " + y0 + " " + (z0 - 14) + " " + (x0 + 40) + " " + (y0 + 8) + " " + (z0 + 30) + " minecraft:air");
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("gamerule doDaylightCycle false");
            sp.getServer().runOnServer(s -> {
                ServerLevel level = s.overworld();
                int i = 0;
                for (CarType t : CarType.values()) {
                    CarEntity car = ModEntities.car(t).create(level, EntitySpawnReason.TRIGGERED);
                    car.snapTo(x0 + 4 + i * 7 + 0.5, y0, z0 + 0.5, 180.0F, 0.0F);
                    level.addFreshEntity(car);
                    i++;
                }
                TaxiEntity taxi = ModEntities.TAXI.create(level, EntitySpawnReason.TRIGGERED);
                taxi.snapTo(x0 + 4 + i * 7 + 0.5, y0, z0 + 0.5, 180.0F, 0.0F);
                level.addFreshEntity(taxi);
            });
            ctx.waitTicks(40);
            // снаружи: каждая машина крупно спереди-сбоку и сзади-сбоку (без интерфейса и чата)
            sp.getServer().runCommand("gamemode spectator @p");
            ctx.runOnClient(mc -> {
                mc.options.hideGui = true;
                mc.gui.getChat().clearMessages(false);
            });
            for (int k = 0; k <= CarType.values().length; k++) {
                double cx = x0 + 4 + k * 7 + 0.5;
                String id = k < CarType.values().length ? CarType.values()[k].id : "taxi";
                sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @p %.1f %.1f %.1f -39 18", cx - 4.0, y0 + 2.6, z0 + 0.5 - 5.0));
                ctx.waitTicks(100);
                ctx.waitTicks(15);
                ctx.takeScreenshot("car_front_" + id);
                sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @p %.1f %.1f %.1f 141 18", cx + 4.0, y0 + 2.6, z0 + 0.5 + 5.0));
                ctx.waitTicks(8);
                ctx.takeScreenshot("car_back_" + id);
            }
            ctx.runOnClient(mc -> mc.options.hideGui = false);
            // из-за руля: каждая машина, с телефоном (должен встать в держатель и заряжаться)
            sp.getServer().runCommand("gamemode creative @p");
            int i = 0;
            for (CarType t : CarType.values()) {
                final int k = i;
                sp.getServer().runOnServer(s -> {
                    ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                    if (p.getInventory().countItem(ModItems.PHONE) == 0) {
                        p.getInventory().add(new ItemStack(ModItems.PHONE));
                    }
                    p.stopRiding();
                    p.teleportTo(x0 + 4 + k * 7 + 0.5, y0 + 1, z0 + 2.5);
                    for (CarEntity c : s.overworld().getEntitiesOfClass(CarEntity.class, p.getBoundingBox().inflate(4))) {
                        if (c.type == t) {
                            p.startRiding(c, true, true);
                            p.setYRot(180.0F);
                            p.setXRot(8.0F);
                        }
                    }
                });
                ctx.runOnClient(mc -> {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    mc.gui.getChat().clearMessages(false);
                });
                ctx.waitTicks(30);
                ctx.runOnClient(mc -> {
                    if (mc.player != null) {
                        mc.player.setYRot(180.0F);
                        mc.player.setXRot(8.0F);
                    }
                });
                ctx.waitTicks(5);
                ctx.takeScreenshot("car_inside_" + t.id);
                ctx.runOnClient(mc -> {
                    if (mc.player != null) {
                        mc.player.setXRot(45.0F);
                    }
                });
                ctx.waitTicks(3);
                ctx.takeScreenshot("car_dash_" + t.id);
                boolean charging = sp.getServer().computeOnServer(s -> {
                    ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                    return p.getVehicle() instanceof CarEntity c && c.charging();
                });
                LOG.info("DKM-CARS: {} — сижу={}, телефон в держателе={}", t.id,
                        sp.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().get(0).isPassenger()), charging);
                i++;
            }
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ctx.waitTicks(10);
            ctx.takeScreenshot("car_third_person");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        }
        LOG.info("DKM-CARS: ГОТОВО");
    }
}

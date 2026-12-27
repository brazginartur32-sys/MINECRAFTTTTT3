package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.net.FadePayload;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Витрина: все позы людей и игрока (включается -Ddkm.personTest). */
public class PersonClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.personTest") == null) {
            return;
        }

        ctx.runOnClient(mc -> mc.options.renderDistance().set(4));
        ctx.getInput().resizeWindow(256, 144);
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("777")).create()) {
            ctx.waitTicks(60);
            sp.getServer().runCommand("gamemode creative @p");
            sp.getServer().runCommand("gamerule advance_time false");
            sp.getServer().runCommand("gamerule spawn_mobs false");
            sp.getServer().runCommand("time set 5000");
            sp.getServer().runCommand("fill 0 199 0 40 199 24 minecraft:smooth_stone");
            sp.getServer().runCommand("fill 0 200 11 40 205 11 minecraft:light_gray_concrete");
            sp.getServer().runCommand("fill 0 200 24 40 205 24 minecraft:light_gray_concrete");
            sp.getServer().runCommand("tp @p 20 201 5");
            int[] skins = {18, 19, 20, 21, 22, 23, 24, 25, 0, 9, 16, 4, 7, 11, 12, 3};
            Item[] held = new Item[40];
            held[Act.SWEEP] = Items.BRUSH;
            held[Act.EAT] = Items.WOODEN_SHOVEL;
            held[Act.READ] = Items.BOOK;
            held[Act.WRITE] = Items.FEATHER;
            held[Act.AIM] = Items.CROSSBOW;
            held[Act.GUARD] = Items.CROSSBOW;
            held[Act.SHIELD] = Items.STICK;
            held[Act.CARRY] = Items.BARREL;
            held[Act.DIG] = Items.IRON_SHOVEL;
            sp.getServer().runOnServer(s -> {
                ServerLevel l = s.overworld();
                for (int a = 0; a <= Act.SPREAD; a++) {
                    OfficerEntity o = ModEntities.OFFICER.create(l, EntitySpawnReason.EVENT);
                    int row = a / 16;
                    o.setup(OfficerEntity.PUBLIC, skins[a % 16], "№ " + a, new BlockPos(3 + a % 16 * 2, 200, row == 0 ? 9 : 21), 180.0F);
                    o.puppet();
                    o.act(a);
                    o.hold(held[a], a == Act.SHIELD ? Items.SHIELD : null);
                    if (a % 5 == 0) {
                        o.bubble("Стоять! Руки за голову, лицом к стене, и чтобы ни звука!", 4000);
                    }

                    l.addFreshEntity(o);
                }
            });
            for (int row = 0; row < 2; row++) {
                for (int k = 0; k < 4; k++) {
                    sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.1f 200 %.1f 0 8", 6.0 + k * 8, row == 0 ? 4.4 : 16.4));
                    ctx.waitTicks(14);
                    ctx.takeScreenshot(TestScreenshotOptions.of("person_" + row + "_" + k).withSize(854, 480));
                }
            }

            sp.getServer().runCommand("gamemode survival @p");
            sp.getServer().runCommand("fill 0 200 9 40 205 9 minecraft:air");
            sp.getServer().runOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                ServerPlayNetworking.send(p, new FadePayload(FadePayload.DRESS, p.getUUID().toString()));
                s.overworld().getEntitiesOfClass(OfficerEntity.class, p.getBoundingBox().inflate(60.0)).forEach(e -> e.discard());
            });
            for (int m = 0; m <= EscortEntity.WORK; m++) {
                int mode = m;
                sp.getServer().runOnServer(s -> {
                    ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                    p.stopRiding();
                    p.teleportTo(s.overworld(), 20.0, 200.0, 6.0, java.util.Set.of(), 0.0F, 0.0F, true);
                    EscortEntity e = ModEntities.ESCORT.create(s.overworld(), EntitySpawnReason.EVENT);
                    e.snapTo(20.0, 200.0, 6.0, 0.0F, 0.0F);
                    e.mode(mode);
                    s.overworld().addFreshEntity(e);
                    p.startRiding(e, true, true);
                });
                ctx.waitTicks(12);
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
                ctx.waitTicks(4);
                ctx.takeScreenshot(TestScreenshotOptions.of(String.format(Locale.ROOT, "player_%02d", m)).withSize(480, 320));
            }
        }
    }
}

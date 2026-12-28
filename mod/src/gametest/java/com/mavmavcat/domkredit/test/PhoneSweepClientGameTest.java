package com.mavmavcat.domkredit.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Обход телефона (включается -Ddkm.sweepTest): каждая страница открывается, листается и «протыкивается»
 * пальцем по сетке точек — как неаккуратный игрок. Любое исключение в отрисовке или в обработке нажатия
 * роняет игру или пишется в лог — так находятся ошибки, до которых обычная игра доходит редко.
 */
public class PhoneSweepClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-SWEEP");
    private static final String PHONE = "com.mavmavcat.domkredit.client.PhoneScreen";
    private static final String[] PAGES = {
        "HOME", "CATALOG", "DETAIL", "CARS", "CAR_DETAIL", "BANK", "CASH", "SHOP", "GOOD_DETAIL", "PROPERTY", "FOOD", "DIIA", "JOBS",
        "SCRAP", "SALE", "MARKET", "COIN", "CWALLET", "NEWS", "FURN", "FURN_CAT", "FURN_ITEM", "UTIL", "POLICE", "FOOD_CAT", "HELP",
        "TAXI", "DTEK", "NAV", "FURN_CART", "NET", "METRO", "RAIL", "MSG", "BORDER", "ELDARIA"
    };

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.sweepTest") == null) {
            return;
        }
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(200); // пока сервер занят планом мира, штатное ожидание чанков не дожидается
            sp.getServer().runOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().get(0);
                for (net.minecraft.world.item.Item it : new net.minecraft.world.item.Item[]{
                    Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.EMERALD, Items.COPPER_INGOT, Items.PAPER}) {
                    p.getInventory().add(new ItemStack(it, 64));
                }
            });
            int taps = 0;
            this.code(ctx, sp);
            for (String page : System.getProperty("dkm.sweepTest").equals("police") ? new String[0] : PAGES) {
                open(ctx, sp, page);
                ctx.waitTicks(4);
                // листаем вниз и обратно
                for (int k = 0; k < 6; k++) {
                    ctx.getInput().scroll(-3);
                    ctx.waitTick();
                }
                for (int k = 0; k < 6; k++) {
                    ctx.getInput().scroll(3);
                    ctx.waitTick();
                }
                int[] size = ctx.computeOnClient(mc -> new int[]{mc.getWindow().getWidth(), mc.getWindow().getHeight()});
                for (int gy = 0; gy < 9; gy++) {
                    for (int gx = 0; gx < 4; gx++) {
                        boolean onPhone = ctx.computeOnClient(mc -> mc.screen != null && mc.screen.getClass().getName().equals(PHONE));
                        if (!onPhone) {
                            open(ctx, sp, page);
                            ctx.waitTicks(2);
                        }
                        double x = size[0] * (0.40 + 0.065 * gx);
                        double y = size[1] * (0.12 + 0.095 * gy);
                        ctx.getInput().setCursorPos(x, y);
                        ctx.waitTick();
                        ctx.getInput().pressMouse(0);
                        ctx.waitTicks(2);
                        taps++;
                    }
                }
                LOG.info("DKM-SWEEP: {} — ок", page);
            }
            ctx.getInput().pressKey(256);
            ctx.waitTicks(5);
            LOG.info("DKM-SWEEP: ГОТОВО, нажатий {}", taps);
        }
    }

    /** Кодекс и права в «Полиции»: снимки развёрнутых списков. */
    private void code(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        for (int what = 0; what <= 2; what++) {
            int k = what;
            open(ctx, sp, "POLICE");
            ctx.waitTicks(4);
            ctx.runOnClient(mc -> {
                try {
                    var f = mc.screen.getClass().getDeclaredField("code");
                    f.setAccessible(true);
                    f.setInt(mc.screen, k);
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException(e);
                }
            });
            for (int i = 0; i < (k == 0 ? 2 : 6); i++) {
                ctx.waitTicks(4);
                ctx.takeScreenshot("police_" + k + "_" + i);
                int[] size = ctx.computeOnClient(mc -> new int[]{mc.getWindow().getWidth(), mc.getWindow().getHeight()});
                ctx.getInput().setCursorPos(size[0] * 0.5, size[1] * 0.5);
                ctx.waitTick();
                for (int q = 0; q < 8; q++) {
                    ctx.getInput().scroll(-1);
                    ctx.waitTick();
                }
            }
        }

        LOG.info("DKM-SWEEP: кодекс снят");
    }

    private static void open(ClientGameTestContext ctx, TestSingleplayerContext sp, String page) {
        ctx.runOnClient(mc -> {
            if (mc.screen != null && !mc.screen.getClass().getName().equals(PHONE)) {
                mc.setScreen(null);
            }
        });
        sp.getServer().runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().get(0);
            try {
                Class.forName("com.mavmavcat.domkredit.bank.BankService").getMethod("sync", ServerPlayer.class, boolean.class, String.class)
                        .invoke(null, p, true, null);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        });
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            Screen screen = mc.screen;
            if (screen != null && screen.getClass().getName().equals(PHONE)) {
                try {
                    screen.getClass().getMethod("openPage", String.class).invoke(screen, page);
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException(e);
                }
            }
        });
    }
}

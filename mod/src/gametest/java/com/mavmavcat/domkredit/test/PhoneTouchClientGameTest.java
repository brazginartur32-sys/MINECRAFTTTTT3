package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.mobile.MobileConfig;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Автотест сенсорного управления смартфоном мода в настоящем клиенте Minecraft.
 * Все действия идут через обычный ввод мыши (так же Battly передаёт касания пальцем).
 */
public class PhoneTouchClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-TEST");
    private static final String PHONE = "com.mavmavcat.domkredit.client.PhoneScreen";
    private final List<String> failures = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.gridTest") != null || System.getProperty("dkm.policeTest") != null || System.getProperty("dkm.warTest") != null || System.getProperty("dkm.kredoTest") != null || System.getProperty("dkm.viaTest") != null || System.getProperty("dkm.mechTest") != null || System.getProperty("dkm.townTest") != null || System.getProperty("dkm.conflictTest") != null || System.getProperty("dkm.carTest") != null || System.getProperty("dkm.sweepTest") != null || System.getProperty("dkm.rideTest") != null || System.getProperty("dkm.eldTest") != null) {
            return;
        }
        MobileConfig cfg = MobileConfig.get();
        cfg.mode = "on";
        cfg.backNavigates = "on";

        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(200); // пока сервер занят планом мира, штатное ожидание чанков не дожидается
            ctx.waitTicks(20);

            // 1. Телефон открывает сервер мода — как при использовании предмета «телефон».
            sp.getServer().runOnServer(server -> {
                ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                try {
                    Class<?> bank = Class.forName("com.mavmavcat.domkredit.bank.BankService");
                    bank.getMethod("sync", ServerPlayer.class, boolean.class, String.class).invoke(null, p, true, null);
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException(e);
                }
            });
            try {
                ctx.waitFor(mc -> isPhone(mc.screen), 100);
            } catch (Throwable t) {
                LOG.warn("Сервер не открыл телефон сам, открываю напрямую: {}", t.toString());
                ctx.setScreen(() -> newPhone());
            }
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> isPhone(mc.screen)), "телефон открыт");
            check("HOME".equals(page(ctx)), "стартовая страница HOME, а не " + page(ctx));
            ctx.takeScreenshot("dkm_01_home");

            // 2. Тап по первой кнопке главного экрана -> открывается приложение.
            float[] target = firstHitCenter(ctx, true);
            check(target != null, "на главном экране есть кнопки");
            if (target != null) {
                tap(ctx, target[0], target[1]);
                waitLoaded(ctx);
                String after = page(ctx);
                check(!"HOME".equals(after), "тап открыл приложение (страница " + after + ")");
                LOG.info("Тап по кнопке -> страница {}", after);
                ctx.takeScreenshot("dkm_02_after_tap");

                // 3. «Назад» (ESC = системная кнопка Android) -> снова HOME, телефон не закрылся.
                ctx.getInput().pressKey(256);
                ctx.waitTicks(3);
                check(ctx.computeOnClient(mc -> isPhone(mc.screen)), "ESC на внутренней странице не закрыл телефон");
                check("HOME".equals(page(ctx)), "ESC вернул на HOME (сейчас " + page(ctx) + ")");
            }

            // 4. Промах на несколько пикселей мимо кнопки всё равно засчитывается.
            float[] near = nearMissPoint(ctx);
            if (near != null) {
                tap(ctx, near[0], near[1]);
                waitLoaded(ctx);
                check(!"HOME".equals(page(ctx)), "промах на 3px засчитан ближайшей кнопке (страница " + page(ctx) + ")");
                ctx.getInput().pressKey(256);
                ctx.waitTicks(3);
            } else {
                LOG.warn("Не нашла свободного места рядом с кнопкой для проверки промаха");
            }

            // 5. Длинная страница: каталог домов. Свайп пальцем вверх прокручивает и НИЧЕГО не нажимает.
            ctx.runOnClient(mc -> call(mc.screen, "openPage", new Class<?>[]{String.class}, "CATALOG"));
            waitLoaded(ctx);
            ctx.waitTicks(3);
            ctx.takeScreenshot("dkm_03_catalog_top");
            int content = intField(ctx, "contentHeight");
            LOG.info("Каталог: высота содержимого для прокрутки = {}", content);
            check(content > 0, "каталог длиннее экрана телефона");
            float before = floatField(ctx, "scroll");
            swipe(ctx, 0.5f, 0.75f, 0.5f, 0.35f, 10, 1);
            ctx.waitTicks(2);
            float afterDrag = floatField(ctx, "scroll");
            LOG.info("Свайп: scroll {} -> {}", before, afterDrag);
            check(afterDrag > before + 20, "свайп одним пальцем прокрутил каталог (" + before + " -> " + afterDrag + ")");
            check("CATALOG".equals(page(ctx)), "во время свайпа не нажалась ни одна кнопка (страница " + page(ctx) + ")");
            ctx.takeScreenshot("dkm_04_catalog_scrolled");

            // 6. Быстрый свайп с отпусканием -> инерция докручивает дальше.
            float s0 = floatField(ctx, "scroll");
            swipe(ctx, 0.5f, 0.7f, 0.5f, 0.45f, 4, 1);
            float sRelease = floatField(ctx, "scroll");
            ctx.waitTicks(10);
            float sFling = floatField(ctx, "scroll");
            LOG.info("Инерция: {} -> {} (отпустила) -> {} (через 10 тиков)", s0, sRelease, sFling);
            check(sFling > sRelease || sRelease >= content, "после быстрого свайпа список докрутился по инерции");

            // 7. Свайп вниз возвращает к началу (прокрутка ограничена нулём).
            swipe(ctx, 0.5f, 0.2f, 0.5f, 0.95f, 12, 1);
            swipe(ctx, 0.5f, 0.2f, 0.5f, 0.95f, 12, 1);
            ctx.waitTicks(15);
            float top = floatField(ctx, "scroll");
            check(top == 0.0f, "свайп вниз вернул каталог к началу (scroll=" + top + ")");

            // 7b. Свайп вправо по телефону = «Назад», как жест Android.
            cfg.sideButtons = "on";
            swipe(ctx, 0.42f, 0.5f, 0.62f, 0.5f, 6, 1);
            ctx.waitTicks(3);
            check("HOME".equals(page(ctx)), "свайп вправо по телефону вернул на главный экран (" + page(ctx) + ")");

            // 7c. Большие боковые кнопки: ▼ листает, «Назад» возвращает.
            ctx.runOnClient(mc -> call(mc.screen, "openPage", new Class<?>[]{String.class}, "CATALOG"));
            waitLoaded(ctx);
            ctx.waitTicks(3);
            float[] down = sideButton(ctx, 3);
            check(down != null, "боковые кнопки нарисованы");
            if (down != null) {
                float b0 = floatField(ctx, "scroll");
                tap(ctx, down[0], down[1]);
                ctx.waitTicks(20);
                float b1 = floatField(ctx, "scroll");
                check(b1 > b0 + 30, "кнопка ▼ сбоку прокрутила каталог (" + b0 + " -> " + b1 + ")");
                ctx.takeScreenshot("dkm_04b_side_buttons");
                float[] back = sideButton(ctx, 0);
                tap(ctx, back[0], back[1]);
                ctx.waitTicks(3);
                check("HOME".equals(page(ctx)), "кнопка «Назад» сбоку вернула на главный экран (" + page(ctx) + ")");
            }
            ctx.runOnClient(mc -> call(mc.screen, "openPage", new Class<?>[]{String.class}, "CATALOG"));
            waitLoaded(ctx);
            ctx.waitTicks(3);

            // 8. Визуальная идентичность быстрой отрисовки: фото домов текстурой vs оригинал.
            ctx.takeScreenshot("dkm_05_catalog_fast");
            cfg.photoTextures = false;
            cfg.fastIcons = false;
            ctx.waitTicks(2);
            ctx.takeScreenshot("dkm_06_catalog_original");
            cfg.photoTextures = true;
            cfg.fastIcons = true;
            ctx.getInput().pressKey(256);
            ctx.waitTicks(3);
            ctx.takeScreenshot("dkm_07_home_fast");
            cfg.fastIcons = false;
            ctx.waitTicks(2);
            ctx.takeScreenshot("dkm_08_home_original");
            cfg.fastIcons = true;

            // 9. ESC на HOME закрывает телефон, как раньше.
            ctx.getInput().pressKey(256);
            ctx.waitTicks(3);
            check(!ctx.computeOnClient(mc -> isPhone(mc.screen)), "ESC на главном экране закрыл телефон");
        }

        if (failures.isEmpty()) {
            LOG.info("DKM-TEST: ВСЕ ПРОВЕРКИ ПРОЙДЕНЫ");
        } else {
            for (String f : failures) {
                LOG.error("DKM-TEST FAIL: {}", f);
            }
            throw new AssertionError("Провалено проверок: " + failures.size() + " -> " + failures);
        }
    }

    // ------------------------------------------------------------------ helpers

    private void check(boolean ok, String what) {
        if (ok) {
            LOG.info("DKM-TEST OK: {}", what);
        } else {
            LOG.error("DKM-TEST НЕ ВЫПОЛНЕНО: {}", what);
            failures.add(what);
        }
    }

    private static boolean isPhone(Screen s) {
        return s != null && s.getClass().getName().equals(PHONE);
    }

    private static Screen newPhone() {
        try {
            return (Screen) Class.forName(PHONE).getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static Object get(Object o, String name) {
        try {
            Field f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static Object call(Object o, String name, Class<?>[] types, Object... args) {
        try {
            Method m = o.getClass().getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(o, args);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static int recInt(Object rec, String name) {
        try {
            Method m = rec.getClass().getDeclaredMethod(name);
            m.setAccessible(true);
            return (Integer) m.invoke(rec);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static String page(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> isPhone(mc.screen) ? ((Enum<?>) get(mc.screen, "page")).name() : "<закрыт>");
    }

    private static int intField(ClientGameTestContext ctx, String name) {
        return ctx.computeOnClient(mc -> (Integer) get(mc.screen, name));
    }

    private static float floatField(ClientGameTestContext ctx, String name) {
        return ctx.computeOnClient(mc -> (Float) get(mc.screen, name));
    }

    private static void waitLoaded(ClientGameTestContext ctx) {
        ctx.waitTicks(2);
        for (int i = 0; i < 200; i++) {
            boolean loading = ctx.computeOnClient(mc -> isPhone(mc.screen)
                    && (Boolean) call(mc.screen, "debugLoading", new Class<?>[0]));
            if (!loading) {
                break;
            }
            ctx.waitTick();
        }
        ctx.waitTicks(2);
    }

    /** Перевод локальных координат телефона в пиксели окна. */
    private static float[] toWindow(Minecraft mc, double lx, double ly) {
        Screen s = mc.screen;
        float scale = (Float) get(s, "scale");
        int ox = (Integer) get(s, "ox");
        int oy = (Integer) get(s, "oy");
        double gx = ox + lx * scale;
        double gy = oy + ly * scale;
        double k = (double) mc.getWindow().getWidth() / mc.getWindow().getGuiScaledWidth();
        return new float[]{(float) (gx * k), (float) (gy * k)};
    }

    private static float[] firstHitCenter(ClientGameTestContext ctx, boolean skipSmall) {
        return ctx.computeOnClient(mc -> {
            @SuppressWarnings("unchecked")
            List<Object> hits = (List<Object>) get(mc.screen, "hits");
            for (Object h : hits) {
                int x = recInt(h, "x"), y = recInt(h, "y"), w = recInt(h, "w"), hh = recInt(h, "h");
                int ct = recInt(h, "clipTop"), cb = recInt(h, "clipBottom");
                double cy = y + hh / 2.0;
                if (skipSmall && (w < 20 || hh < 20)) continue;
                if (cy < ct || cy >= cb || y < 30) continue; // пропускаем статус-бар
                return toWindow(mc, x + w / 2.0, cy);
            }
            return null;
        });
    }

    /** Центр боковой кнопки №idx (0 Назад, 1 Домой, 2 ▲, 3 ▼, 4 Закрыть) в пикселях окна. */
    private static float[] sideButton(ClientGameTestContext ctx, int idx) {
        return ctx.computeOnClient(mc -> {
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) get(mc.screen, "sideButtons");
            if (list == null || list.size() <= idx) return null;
            Object b = list.get(idx);
            int x = recInt(b, "x"), y = recInt(b, "y"), w = recInt(b, "w"), h = recInt(b, "h");
            double k = (double) mc.getWindow().getWidth() / mc.getWindow().getGuiScaledWidth();
            return new float[]{(float) ((x + w / 2.0) * k), (float) ((y + h / 2.0) * k)};
        });
    }

    /** Точка в 3 пикселях под кнопкой, где нет другой кнопки. */
    private static float[] nearMissPoint(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            @SuppressWarnings("unchecked")
            List<Object> hits = (List<Object>) get(mc.screen, "hits");
            for (Object h : hits) {
                int x = recInt(h, "x"), y = recInt(h, "y"), w = recInt(h, "w"), hh = recInt(h, "h");
                if (w < 20 || hh < 20 || y < 30) continue;
                double px = x + w / 2.0, py = y + hh + 2.5;
                boolean free = true;
                for (Object o : hits) {
                    int ox = recInt(o, "x"), oy = recInt(o, "y"), ow = recInt(o, "w"), oh = recInt(o, "h");
                    if (px >= ox && px < ox + ow && py >= oy && py < oy + oh) {
                        free = false;
                        break;
                    }
                }
                if (free && py < recInt(h, "clipBottom")) {
                    return toWindow(mc, px, py);
                }
            }
            return null;
        });
    }

    private static void tap(ClientGameTestContext ctx, float wx, float wy) {
        ctx.getInput().setCursorPos(wx, wy);
        ctx.waitTick();
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(2);
    }

    /** Свайп в долях окна; ticksPerStep=0 — очень быстрый (для инерции). */
    private static void swipe(ClientGameTestContext ctx, float fx0, float fy0, float fx1, float fy1, int steps, int ticksPerStep) {
        int[] size = ctx.computeOnClient(mc -> new int[]{mc.getWindow().getWidth(), mc.getWindow().getHeight()});
        double x0 = size[0] * fx0, y0 = size[1] * fy0, x1 = size[0] * fx1, y1 = size[1] * fy1;
        ctx.getInput().setCursorPos(x0, y0);
        ctx.waitTick();
        ctx.getInput().holdMouse(0);
        ctx.waitTick();
        for (int i = 0; i < steps; i++) {
            ctx.getInput().moveCursor((x1 - x0) / steps, (y1 - y0) / steps);
            if (ticksPerStep > 0) {
                ctx.waitTicks(ticksPerStep);
            }
        }
        if (ticksPerStep == 0) {
            ctx.waitTick();
        }
        ctx.getInput().releaseMouse(0);
        ctx.waitTick();
    }
}

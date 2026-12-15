package com.mavmavcat.domkredit.mobile;

import java.io.File;
import java.util.Locale;

/**
 * Определяет, запущена ли игра на Android через Java-лаунчер
 * (Battly Mobile, PojavLauncher, Amethyst, FCL, Zalith и т.п.).
 */
public final class Platform {
    private static Boolean android;

    private Platform() {
    }

    public static boolean isAndroid() {
        if (android == null) {
            android = detect();
        }
        return android;
    }

    private static boolean detect() {
        // Battly Mobile / PojavLauncher передают эти свойства и переменные окружения в JVM игры.
        if (System.getProperty("pojav.path.minecraft") != null) {
            return true;
        }
        String[] envs = {"BATTLY_RENDERER", "POJAV_RENDERER", "POJAV_NATIVEDIR", "MOD_ANDROID_RUNTIME",
                "ANDROID_ROOT", "ANDROID_DATA", "FCL_NATIVEDIR"};
        for (String env : envs) {
            String v = System.getenv(env);
            if (v != null && !v.isEmpty()) {
                return true;
            }
        }
        String vendor = (System.getProperty("java.vendor", "") + " " + System.getProperty("java.vm.vendor", ""))
                .toLowerCase(Locale.ROOT);
        if (vendor.contains("android")) {
            return true;
        }
        return new File("/system/build.prop").isFile() && new File("/system/bin/app_process").exists();
    }
}

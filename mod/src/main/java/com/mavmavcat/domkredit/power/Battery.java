package com.mavmavcat.domkredit.power;

import com.mavmavcat.domkredit.ModComponents;
import com.mavmavcat.domkredit.ModItems;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

public final class Battery {
    public static final int PHONE_CAP = 100000;
    public static final int BANK_CAP = 200000;
    public static final int DRAIN_STANDBY = 21;
    public static final int DRAIN_SCREEN = 60;
    public static final int DRAIN_GPS = 30;
    public static final int DRAIN_WEAK = 8;
    public static final int DRAIN_NO_NET = 14;
    public static final int CHARGE_FAST = 1600;
    public static final int CHARGE_SLOW = 800;
    public static final int BANK_TO_PHONE = 667;
    public static final int BANK_FROM_WALL = 800;
    public static final int AIRPLANE = 1;
    public static final int ECO = 2;
    public static final int WARN20 = 4;
    public static final int WARN10 = 8;
    public static final int WARN5 = 16;
    public static int speed = 1;

    private Battery() {
    }

    public static boolean isPhone(ItemStack s) {
        return !s.isEmpty() && s.is(ModItems.PHONE);
    }

    public static boolean isBank(ItemStack s) {
        return !s.isEmpty() && s.is(ModItems.POWERBANK);
    }

    public static int cap(ItemStack s) {
        return isPhone(s) ? 100000 : (isBank(s) ? 200000 : 0);
    }

    public static int get(ItemStack s) {
        int cap = cap(s);
        Integer c = s.get(ModComponents.CHARGE);
        return c == null ? (isBank(s) ? cap / 2 : cap) : Math.max(0, Math.min(cap, c));
    }

    public static void set(ItemStack s, int charge) {
        int cap = cap(s);
        if (cap != 0) {
            charge = Math.max(0, Math.min(cap, charge));
            if (get(s) != charge || !s.has(ModComponents.CHARGE)) {
                s.set(ModComponents.CHARGE, charge);
            }

            look(s);
        }
    }

    public static int percent(ItemStack s) {
        int cap = cap(s);
        int c = get(s);
        return cap == 0 ? 0 : (c <= 0 ? 0 : Math.max(1, (int)(c * 100L / cap)));
    }

    public static float fraction(ItemStack s) {
        int cap = cap(s);
        return cap == 0 ? 0.0F : (float)get(s) / cap;
    }

    public static boolean cable(ItemStack s) {
        return Boolean.TRUE.equals(s.get(ModComponents.CABLE));
    }

    public static void setCable(ItemStack s, boolean on) {
        s.set(ModComponents.CABLE, on);
        look(s);
    }

    public static int flags(ItemStack s) {
        Integer f = s.get(ModComponents.PHONE_FLAGS);
        return f == null ? 0 : f;
    }

    public static void setFlags(ItemStack s, int flags) {
        if (flags(s) != flags) {
            s.set(ModComponents.PHONE_FLAGS, flags);
        }
    }

    public static boolean flag(ItemStack s, int bit) {
        return (flags(s) & bit) != 0;
    }

    public static int leds(ItemStack s) {
        int c = get(s);
        return c <= 0 ? 0 : Math.max(1, Math.min(4, (int)Math.ceil(c * 4.0 / 200000.0)));
    }

    private static void look(ItemStack s) {
        CustomModelData want;
        if (isPhone(s)) {
            want = get(s) <= 0 ? new CustomModelData(List.of(), List.of(true), List.of(), List.of()) : null;
        } else {
            if (!isBank(s)) {
                return;
            }

            want = new CustomModelData(List.of((float)leds(s)), List.of(cable(s)), List.of(), List.of());
        }

        CustomModelData have = s.get(DataComponents.CUSTOM_MODEL_DATA);
        if (want == null) {
            if (have != null) {
                s.remove(DataComponents.CUSTOM_MODEL_DATA);
            }
        } else if (!want.equals(have)) {
            s.set(DataComponents.CUSTOM_MODEL_DATA, want);
        }
    }

    public static CustomModelData bankLook() {
        return new CustomModelData(List.of(2.0F), List.of(false), List.of(), List.of());
    }

    public static int wallRate(ItemStack s, int charge) {
        if (isBank(s)) {
            return 800;
        } else {
            return charge < 80000 ? 1600 : 800;
        }
    }

    public static long ticksToFull(ItemStack s) {
        int c = get(s);
        int cap = cap(s);
        if (isBank(s)) {
            return (long)Math.ceil((cap - c) / 800.0) * 20L;
        }

        int knee = 80000;
        double sec = c < knee ? (knee - c) / 1600.0 + (cap - knee) / 800.0 : (cap - c) / 800.0;
        return (long)Math.ceil(sec) * 20L;
    }

    public static long ticksFromBank(ItemStack phone, ItemStack bank) {
        int need = Math.min(100000 - get(phone), get(bank));
        return (long)Math.ceil(need / 667.0) * 20L;
    }

    public static String eta(long ticks) {
        long totalMin = Math.max(0L, ticks) * 60L / 1000L;
        long d = totalMin / 1440L;
        long h = totalMin / 60L % 24L;
        long m = totalMin % 60L;
        if (d > 0L) {
            return d + " дн " + h + " ч";
        } else {
            return h > 0L ? h + " ч" + (m > 0L ? " " + m + " мин" : "") : Math.max(1L, m) + " мин";
        }
    }

    public static long ticksLeft(ItemStack phone, int drainPerSecond) {
        return drainPerSecond <= 0 ? Long.MAX_VALUE : get(phone) * 20L / drainPerSecond;
    }
}

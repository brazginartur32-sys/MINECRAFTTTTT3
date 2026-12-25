package com.mavmavcat.domkredit.power;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.net.StatusPayload;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class PhonePower {
    private static final Set<UUID> SCREEN = new HashSet<>();
    private static final Set<UUID> GPS = new HashSet<>();
    private static final Map<UUID, BlockPos> DOCK = new HashMap<>();
    private static final Set<UUID> WANT_MAP = new HashSet<>();
    private static final Map<UUID, Network.Signal> SIGNAL = new HashMap<>();

    private PhonePower() {
    }

    public static MutableComponent tag(String text) {
        return Component.literal("[Телефон] ")
            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    public static void setScreen(ServerPlayer p, boolean on) {
        if (on) {
            SCREEN.add(p.getUUID());
        } else {
            SCREEN.remove(p.getUUID());
            DOCK.remove(p.getUUID());
        }
    }

    public static void setGps(ServerPlayer p, boolean on) {
        if (on) {
            GPS.add(p.getUUID());
        } else {
            GPS.remove(p.getUUID());
        }
    }

    public static void wantMap(ServerPlayer p) {
        WANT_MAP.add(p.getUUID());
    }

    public static void onLeave(ServerPlayer p) {
        UUID id = p.getUUID();
        SCREEN.remove(id);
        GPS.remove(id);
        DOCK.remove(id);
        WANT_MAP.remove(id);
        SIGNAL.remove(id);
    }

    public static void reset() {
        SCREEN.clear();
        GPS.clear();
        DOCK.clear();
        WANT_MAP.clear();
        SIGNAL.clear();
    }

    public static ItemStack mainPhone(ServerPlayer p) {
        if (Battery.isPhone(p.getMainHandItem())) {
            return p.getMainHandItem();
        }

        if (Battery.isPhone(p.getOffhandItem())) {
            return p.getOffhandItem();
        }

        Inventory inv = p.getInventory();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (Battery.isPhone(inv.getItem(i))) {
                return inv.getItem(i);
            }
        }

        return ItemStack.EMPTY;
    }

    private static SocketBlockEntity dock(ServerPlayer p) {
        BlockPos pos = DOCK.get(p.getUUID());
        if (pos == null) {
            return null;
        } else {
            return p.level().getBlockEntity(pos) instanceof SocketBlockEntity be && Battery.isPhone(be.device()) && p.blockPosition().distSqr(pos) <= 36.0
                ? be
                : null;
        }
    }

    public static ItemStack activePhone(ServerPlayer p) {
        SocketBlockEntity be = dock(p);
        return be != null ? be.device() : mainPhone(p);
    }

    public static boolean dead(ServerPlayer p) {
        SocketBlockEntity docked = dock(p);
        if (docked != null) {
            return Battery.get(docked.device()) <= 0;
        }

        boolean any = false;
        Inventory inv = p.getInventory();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (Battery.isPhone(s)) {
                any = true;
                if (Battery.get(s) > 0) {
                    return false;
                }
            }
        }

        return any;
    }

    public static int signalLevel(ServerPlayer p) {
        Network.Signal s = SIGNAL.get(p.getUUID());
        return s == null ? 3 : s.level();
    }

    public static Network.Signal signal(ServerPlayer p) {
        return SIGNAL.get(p.getUUID());
    }

    public static boolean eco(ServerPlayer p) {
        ItemStack phone = activePhone(p);
        return !phone.isEmpty() && Battery.flag(phone, 2);
    }

    public static void openDocked(ServerPlayer p, BlockPos pos) {
        DOCK.put(p.getUUID(), pos.immutable());
        SCREEN.add(p.getUUID());
        BankService.sync(p, true, null);
        send(p, false);
    }

    public static String takeDocked(ServerPlayer p) {
        SocketBlockEntity be = dock(p);
        if (be == null) {
            return "Телефон не на зарядке.";
        }

        DOCK.remove(p.getUUID());
        SocketBlock.take(p, be);
        return "Телефон снят с зарядки: " + Battery.percent(mainPhone(p)) + "%.";
    }

    public static String toggle(ServerPlayer p, int bit) {
        ItemStack phone = activePhone(p);
        if (phone.isEmpty()) {
            return null;
        }

        int f = Battery.flags(phone) ^ bit;
        Battery.setFlags(phone, f);
        SocketBlockEntity be = dock(p);
        if (be != null) {
            be.deviceChanged();
        }

        send(p, false);
        boolean on = (f & bit) != 0;
        return bit == 1
            ? (on ? "Режим полёта включён: связи нет, батарея держит вдвое дольше." : "Режим полёта выключен.")
            : (on ? "Энергосбережение включено: батарея держит дольше, биржа обновляется реже." : "Энергосбережение выключено.");
    }

    /** Зарядка от провода в машине, единиц в секунду (розетка — 1600/800, повербанк — 667). */
    public static final int CAR_RATE = 1000;

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 17) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                tickPlayer(p);
            }
        }
    }

    static int drain(ItemStack phone, boolean inUse, boolean screen, boolean gps, int signal) {
        boolean airplane = Battery.flag(phone, 1);
        int d = airplane ? 10 : 21;
        if (inUse) {
            if (screen) {
                d += 60;
            }

            if (gps) {
                d += 30;
            }

            if (!airplane) {
                d += signal <= 0 ? 14 : (signal == 1 ? 8 : 0);
            }
        }

        if (Battery.flag(phone, 2)) {
            d = d * 7 / 10;
        }

        return d;
    }

    private static void tickPlayer(ServerPlayer p) {
        UUID id = p.getUUID();
        boolean closePhone = false;
        SocketBlockEntity dockBe = dock(p);
        if (DOCK.containsKey(id) && dockBe == null) {
            DOCK.remove(id);
            if (SCREEN.contains(id)) {
                closePhone = true;
                p.displayClientMessage(Component.literal("Телефон остался на зарядке."), true);
            }
        }

        ItemStack main = mainPhone(p);
        ItemStack active = dockBe != null ? dockBe.device() : main;
        boolean airplane = !active.isEmpty() && Battery.flag(active, 1);
        Network.Signal sig = Network.signal(p, airplane);
        SIGNAL.put(id, sig);
        boolean screen = SCREEN.contains(id);
        boolean gps = GPS.contains(id);
        int k = Math.max(1, Battery.speed);
        int mainBefore = main.isEmpty() ? 0 : Battery.get(main);
        Inventory inv = p.getInventory();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (Battery.isPhone(s) && Battery.get(s) > 0) {
                boolean inUse = s == main && dockBe == null;
                Battery.set(s, Battery.get(s) - drain(s, inUse, screen, gps, sig.level()) * k);
            }
        }

        if (dockBe != null && screen) {
            ItemStack d = dockBe.device();
            int extra = drain(d, true, true, gps, sig.level()) - drain(d, false, false, false, sig.level());
            Battery.set(d, Battery.get(d) - extra * k);
            dockBe.deviceChanged();
            if (Battery.get(d) <= 0) {
                closePhone = true;
                p.displayClientMessage(Component.literal("Телефон разрядился: в розетке нет тока."), true);
            }
        }

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack bank = inv.getItem(i);
            if (Battery.isBank(bank) && Battery.cable(bank) && Battery.get(bank) > 0) {
                ItemStack target = Battery.isPhone(main) && Battery.get(main) < 100000 ? main : ItemStack.EMPTY;
                if (target.isEmpty()) {
                    for (int j = 0; j < inv.getContainerSize(); j++) {
                        ItemStack s = inv.getItem(j);
                        if (Battery.isPhone(s) && Battery.get(s) < 100000) {
                            target = s;
                            break;
                        }
                    }
                }

                if (!target.isEmpty()) {
                    int give = Math.min(Math.min(667 * k, Battery.get(bank)), 100000 - Battery.get(target));
                    Battery.set(bank, Battery.get(bank) - give);
                    Battery.set(target, Battery.get(target) + give);
                    if (Battery.get(bank) <= 0) {
                        ModChat.send(p, tag("Повербанк разрядился — поставьте его на зарядку в розетку."));
                    } else if (Battery.get(target) >= 100000 && target == main) {
                        p.displayClientMessage(Component.literal("Телефон заряжен на 100% от повербанка."), true);
                    }
                    break;
                }
            }
        }

        // В любой машине есть провод: телефон водителя заряжается в держателе на панели (как от слабой зарядки).
        if (p.getVehicle() instanceof com.mavmavcat.domkredit.car.CarEntity) {
            ItemStack phone = com.mavmavcat.domkredit.car.CarEntity.phoneOf(p);
            if (!phone.isEmpty() && Battery.get(phone) < 100000) {
                boolean was = Battery.get(phone) <= 0;
                Battery.set(phone, Battery.get(phone) + Math.min(CAR_RATE * k, 100000 - Battery.get(phone)));
                if (was) {
                    p.displayClientMessage(Component.literal("Телефон ожил на зарядке в машине."), true);
                }
            }
        }

        if (!main.isEmpty() && dockBe == null) {
            warn(p, main, mainBefore);
            if (mainBefore > 0 && Battery.get(main) <= 0) {
                ModChat.send(p, tag("Телефон разрядился. Зарядите его: зарядка в розетке дома или повербанк с кабелем.").withStyle(ChatFormatting.RED));
                p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.5F, 1.8F);
                closePhone |= screen;
                GPS.remove(id);
            }
        }

        send(p, closePhone);
        if (closePhone) {
            SCREEN.remove(id);
        }
    }

    private static void warn(ServerPlayer p, ItemStack phone, int before) {
        int pct = Battery.percent(phone);
        int f = Battery.flags(phone);
        if (pct > 25) {
            if ((f & 28) != 0) {
                Battery.setFlags(phone, f & -29);
            }
        } else if (Battery.get(phone) < before) {
            int bit = pct <= 5 ? 16 : (pct <= 10 ? 8 : (pct <= 20 ? 4 : 0));
            if (bit != 0 && (f & bit) == 0 && pct > 0) {
                Battery.setFlags(phone, f | bit | (bit == 16 ? 12 : (bit == 8 ? 4 : 0)));
                ModChat.send(
                    p,
                    tag(
                            "Заряд "
                                + pct
                                + "% — "
                                + (pct <= 5 ? "телефон вот-вот выключится!" : "пора на зарядку.")
                                + " Зарядка в розетке заряжает за полтора часа, повербанк — за три."
                        )
                        .withStyle(pct <= 10 ? ChatFormatting.GOLD : ChatFormatting.YELLOW)
                );
                p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.6F, 0.7F);
            }
        }
    }

    public static void send(ServerPlayer p, boolean close) {
        UUID id = p.getUUID();
        SocketBlockEntity dockBe = dock(p);
        ItemStack phone = dockBe != null ? dockBe.device() : mainPhone(p);
        Network.Signal sig = SIGNAL.get(id);
        if (sig == null) {
            boolean airplane = !phone.isEmpty() && Battery.flag(phone, 1);
            sig = Network.signal(p, airplane);
            SIGNAL.put(id, sig);
        }

        JsonObject o = new JsonObject();
        if (phone.isEmpty()) {
            o.addProperty("b", -1);
        } else {
            o.addProperty("b", (int)((Battery.get(phone) * 1000L + 100000L - 1L) / 100000L));
            boolean onDock = dockBe != null && dockBe.getBlockState().getValue(SocketBlock.LED) == SocketBlock.Led.CHARGING;
            boolean fromBank = dockBe == null && bankFeeding(p, phone);
            o.addProperty("c", onDock || fromBank);
            o.addProperty("src", onDock ? "dock" : (fromBank ? "bank" : ""));
            if (onDock) {
                o.addProperty("full", Battery.ticksToFull(phone));
            } else if (fromBank) {
                o.addProperty("full", Battery.ticksFromBank(phone, bankOf(p)));
            }

            int k = Math.max(1, Battery.speed);
            o.addProperty("idle", Battery.ticksLeft(phone, drain(phone, true, false, false, sig.level()) * k));
            o.addProperty("use", Battery.ticksLeft(phone, drain(phone, true, true, false, sig.level()) * k));
            o.addProperty("air", Battery.flag(phone, 1));
            o.addProperty("eco", Battery.flag(phone, 2));
            o.addProperty("dock", dockBe != null);
        }

        o.addProperty("s", sig.level());
        o.addProperty("t", sig.type());
        o.addProperty("w", sig.where());
        o.addProperty("wifi", sig.wifi());
        o.addProperty("wd", sig.wifiDist());
        o.addProperty("ping", sig.ping());
        o.addProperty("mb", Math.round(sig.mbps() * 100.0) / 100.0);
        if (close) {
            o.addProperty("close", true);
        }

        if (WANT_MAP.remove(id)) {
            JsonArray m = new JsonArray();

            for (int v : Network.coverage(p)) {
                m.add(v);
            }

            o.add("map", m);
        }

        ServerPlayNetworking.send(p, new StatusPayload(o.toString()));
    }

    private static boolean bankFeeding(ServerPlayer p, ItemStack phone) {
        return Battery.get(phone) < 100000 && !bankOf(p).isEmpty();
    }

    private static ItemStack bankOf(ServerPlayer p) {
        Inventory inv = p.getInventory();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (Battery.isBank(s) && Battery.cable(s) && Battery.get(s) > 0) {
                return s;
            }
        }

        return ItemStack.EMPTY;
    }

    public static boolean deadInHand(ServerPlayer p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        return Battery.isPhone(s) && Battery.get(s) <= 0;
    }
}

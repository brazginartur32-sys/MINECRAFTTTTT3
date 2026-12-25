package com.mavmavcat.domkredit.bank;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.Furniture;
import com.mavmavcat.domkredit.house.HouseType;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;

public final class UtilityService {
    private static final long DAY = 24000L;
    private static final int CURRENCY = 4;
    private static final Item COPPER = HouseType.currencyItem(4);

    private UtilityService() {
    }

    public static MutableComponent tag(String text) {
        return Component.literal("[ЖКХ] ")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    private static List<UtilityService.Home> homes(BankData data, UUID owner) {
        List<UtilityService.Home> out = new ArrayList<>();

        for (BankData.OwnedHouse h : data.houses) {
            if (h.owner.equals(owner) && h.placed && h.soldTo.isEmpty() && !HouseType.byId(h.type).isGazebo()) {
                out.add(new UtilityService.Home(h.id, HouseType.byId(h.type).title, h, null));
            }
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.owner.equals(owner) && s.state == 9 && s.soldTo.isEmpty()) {
                out.add(new UtilityService.Home(s.id, "Дом №" + s.number, null, s));
            }
        }

        return out;
    }

    public static int tariff(UtilityService.Home h) {
        int area;
        if (h.house != null) {
            Blueprint b = HouseType.byId(h.house.type).blueprint(h.house.furnished);
            area = b.width * b.depth;
        } else {
            area = Math.max(h.self.area, 1) * 2;
        }

        return Math.max(6, Math.min(25, 5 + area / 30));
    }

    private static long period(ServerPlayer p) {
        return (8 + p.getRandom().nextInt(3)) * 24000L;
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 11) {
            BankData data = BankData.get(server);
            long now = BankService.now(server);
            boolean changed = false;

            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                for (UtilityService.Home h : homes(data, p.getUUID())) {
                    if (h.next() == 0L) {
                        h.set(now + period(p), h.owed(), h.billedAt(), h.off());
                        changed = true;
                    } else if (now >= h.next()) {
                        int bill = tariff(h);
                        h.set(now + period(p), h.owed() + bill, h.owed() > 0 ? h.billedAt() : now, h.off());
                        changed = true;
                        ModChat.send(
                            p,
                            tag(
                                "«"
                                    + h.title
                                    + "»: счёт за свет, воду, газ и интернет — "
                                    + BankService.money(bill, 4)
                                    + (h.owed() > bill ? " (всего долг " + BankService.money(h.owed(), 4) + ")" : "")
                                    + ". Оплатите в течение суток в приложении «ЖКХ», иначе отключат."
                            )
                        );
                        p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.0F, 1.2F);
                    } else if (h.owed() > 0 && !h.off() && now >= h.billedAt() + 24000L) {
                        h.set(h.next(), h.owed(), h.billedAt(), true);
                        changed = true;
                        ModChat.send(
                            p,
                            tag(
                                "«"
                                    + h.title
                                    + "»: за неуплату отключили свет, воду, газ, розетки и домашний Wi-Fi. Долг "
                                    + BankService.money(h.owed(), 4)
                                    + " — оплатите в «ЖКХ», и всё включат. Мобильная связь работает."
                            )
                        );
                        p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0F, 1.0F);
                    } else if (h.owed() > 0 && !h.off() && now >= h.billedAt() + 12000L && now < h.billedAt() + 12000L + 20L) {
                        ModChat.send(
                            p,
                            tag(
                                "Напоминание: не оплачена коммуналка за «"
                                    + h.title
                                    + "» — "
                                    + BankService.money(h.owed(), 4)
                                    + ". Осталось полдня до отключения."
                            )
                        );
                    }
                }
            }

            if (server.getTickCount() % 100 == 11) {
                for (BankData.OwnedHouse h : data.houses) {
                    if (h.utilOff && h.soldTo.isEmpty()) {
                        ServerLevel level = BuildManager.levelOf(server, h);
                        if (level != null) {
                            Blueprint b = BuildManager.blueprintOf(level, h);
                            BoundingBox box = BuildManager.bounds(b, h.origin, h.rotation);
                            generators(level, new BlockPos(box.minX(), box.minY(), box.minZ()), new BlockPos(box.maxX(), box.maxY(), box.maxZ()), false);
                        }
                    }
                }

                for (BankData.SelfBuilt s : data.selfBuilt) {
                    if (s.utilOff && s.soldTo.isEmpty()) {
                        ServerLevel level = server.getLevel(BuildManager.dimensionKey(s.dimension));
                        if (level != null) {
                            generators(level, s.min, s.max, false);
                        }
                    }
                }
            }

            if (changed) {
                data.setDirty();
            }
        }
    }

    public static int power(ServerLevel level, BlockPos min, BlockPos max, boolean on) {
        return generators(level, min, max, on);
    }

    private static int generators(ServerLevel level, BlockPos min, BlockPos max, boolean on) {
        if (Furniture.present() && level.isLoaded(min) && level.isLoaded(max)) {
            int n = 0;

            for (BlockPos p : BlockPos.betweenClosed(min.offset(-1, -1, -1), max.offset(1, 1, 1))) {
                BlockEntity be = level.getBlockEntity(p);
                if (Furniture.isGenerator(be) && Furniture.generatorEnabled(be) != on) {
                    Furniture.setGeneratorEnabled(be, on);
                    n++;
                }
            }

            return n;
        } else {
            return 0;
        }
    }

    public static String pay(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        List<UtilityService.Home> due = new ArrayList<>();
        int total = 0;

        for (UtilityService.Home h : homes(data, p.getUUID())) {
            if (h.owed() > 0 && (id < 0 || h.id == id)) {
                due.add(h);
                total += h.owed();
            }
        }

        if (due.isEmpty()) {
            return "Долгов по коммуналке нет.";
        }

        if (BankService.count(p, COPPER) < total) {
            return "Недостаточно средств: нужно " + BankService.money(total, 4) + ".";
        }

        BankService.take(p, COPPER, total);
        boolean restored = false;

        for (UtilityService.Home h : due) {
            if (h.off()) {
                restored = true;
                reconnect(server, h);
                // платят и с телефона, когда дом далеко и не загружен: свет дадут, как только он окажется рядом
                com.mavmavcat.domkredit.power.DtekService.reconnectLater(server, (h.house != null ? "h" : "s") + h.id);
            }

            h.set(h.next(), 0, 0L, false);
        }

        data.setDirty();
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.2F);
        String msg = "Коммуналка оплачена: " + BankService.money(total, 4) + "." + (restored ? " Свет, вода, газ, розетки и Wi-Fi снова подключены." : "");
        ModChat.send(p, tag(msg));
        return msg;
    }

    private static void reconnect(MinecraftServer server, UtilityService.Home h) {
        if (h.house != null) {
            ServerLevel level = BuildManager.levelOf(server, h.house);
            if (level != null) {
                Blueprint b = BuildManager.blueprintOf(level, h.house);
                BoundingBox box = BuildManager.bounds(b, h.house.origin, h.house.rotation);
                generators(level, new BlockPos(box.minX(), box.minY(), box.minZ()), new BlockPos(box.maxX(), box.maxY(), box.maxZ()), true);
            }
        } else {
            ServerLevel level = server.getLevel(BuildManager.dimensionKey(h.self.dimension));
            if (level != null) {
                generators(level, h.self.min, h.self.max, true);
            }
        }
    }

    private static String cutOff(String path) {
        if (path.endsWith("electricity_generator")) {
            return "Генератор опломбирован за неуплату коммуналки.";
        } else if (path.endsWith("_kitchen_sink") || path.endsWith("_bath") || path.endsWith("_basin") || path.endsWith("_toilet")) {
            return "Воду отключили за неуплату коммуналки.";
        } else {
            return !path.endsWith("_stove") && !path.endsWith("_range_hood") ? null : "Газ отключили за неуплату коммуналки.";
        }
    }

    private static boolean disconnectedAt(MinecraftServer server, Level level, BlockPos pos) {
        BankData data = BankData.get(server);
        String dim = level.dimension().identifier().toString();

        for (BankData.OwnedHouse h : data.houses) {
            if (h.utilOff && h.soldTo.isEmpty() && h.dimension.equals(dim)) {
                ServerLevel sl = (ServerLevel)level;
                BoundingBox box = BuildManager.bounds(BuildManager.blueprintOf(sl, h), h.origin, h.rotation);
                if (box.inflatedBy(1).isInside(pos)) {
                    return true;
                }
            }
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.utilOff && s.soldTo.isEmpty() && s.dimension.equals(dim) && s.contains(pos)) {
                return true;
            }
        }

        return false;
    }

    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && !level.isClientSide()) {
            BlockPos pos = hit.getBlockPos();
            String path = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
            String why = cutOff(path);
            if (why != null && disconnectedAt(sp.level().getServer(), level, pos)) {
                sp.displayClientMessage(Component.literal(why + " Оплатите в «ЖКХ».").withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            } else {
                return InteractionResult.PASS;
            }
        } else {
            return InteractionResult.PASS;
        }
    }

    public static JsonObject json(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        long now = BankService.now(server);
        JsonObject o = new JsonObject();
        JsonArray arr = new JsonArray();
        int total = 0;

        for (UtilityService.Home h : homes(data, p.getUUID())) {
            JsonObject j = new JsonObject();
            j.addProperty("id", h.id);
            j.addProperty("title", h.title);
            j.addProperty("tariff", tariff(h));
            j.addProperty("owed", h.owed());
            j.addProperty("off", h.off());
            j.addProperty("next", h.next() > 0L ? Math.max(0L, h.next() - now) : -1L);
            j.addProperty("cutIn", h.owed() > 0 && !h.off() ? Math.max(0L, h.billedAt() + 24000L - now) : -1L);
            total += h.owed();
            arr.add(j);
        }

        o.add("homes", arr);
        o.addProperty("total", total);
        return o;
    }

    private record Home(int id, String title, BankData.OwnedHouse house, BankData.SelfBuilt self) {
        long next() {
            return this.house != null ? this.house.utilNext : this.self.utilNext;
        }

        int owed() {
            return this.house != null ? this.house.utilOwed : this.self.utilOwed;
        }

        long billedAt() {
            return this.house != null ? this.house.utilBilledAt : this.self.utilBilledAt;
        }

        boolean off() {
            return this.house != null ? this.house.utilOff : this.self.utilOff;
        }

        void set(long next, int owed, long billedAt, boolean off) {
            if (this.house != null) {
                this.house.utilNext = next;
                this.house.utilOwed = owed;
                this.house.utilBilledAt = billedAt;
                this.house.utilOff = off;
            } else {
                this.self.utilNext = next;
                this.self.utilOwed = owed;
                this.self.utilBilledAt = billedAt;
                this.self.utilOff = off;
            }
        }
    }
}

package com.mavmavcat.domkredit.bank;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.Furniture;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.Country;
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

    private UtilityService() {
    }

    public static MutableComponent tag(String text) {
        return Component.literal("[ЖКХ] ")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    /** Дом в Штайнбурге: номер в списках — после всех банковских. */
    private static final int CITY = 1000000;

    /** Хозяин в колонии: срок платежей по всем его домам отодвигается на столько же. */
    public static void postpone(MinecraftServer server, UUID owner, long ticks) {
        for (UtilityService.Home h : homes(server, BankData.get(server), owner)) {
            if (h.next() > 0L) {
                h.set(h.next() + ticks, h.owed(), h.billedAt() > 0L ? h.billedAt() + ticks : h.billedAt(), h.off());
            }
        }
    }

    private static List<UtilityService.Home> homes(MinecraftServer server, BankData data, UUID owner) {
        List<UtilityService.Home> out = new ArrayList<>();

        for (BankData.OwnedHouse h : data.houses) {
            if (h.owner.equals(owner) && h.placed && h.soldTo.isEmpty() && !HouseType.byId(h.type).isGazebo()) {
                out.add(new UtilityService.Home(h.id, HouseType.byId(h.type).title, h, null, null));
            }
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.owner.equals(owner) && s.state == 9 && s.soldTo.isEmpty()) {
                out.add(new UtilityService.Home(s.id, "Дом №" + s.number, null, s, null));
            }
        }

        for (CityLife.CityHome c : CityLife.cityHomes(server)) {
            if (c.owner().equals(owner)) {
                out.add(new UtilityService.Home(CITY + c.id(), c.title(), null, null, c));
            }
        }

        return out;
    }

    /** Тариф: в кредо, а в Штайнбурге — в талерах (жить там дешевле). */
    public static int tariff(UtilityService.Home h) {
        if (h.city != null) {
            return Math.max(3, Math.min(9, 2 + h.city.area() / 70));
        }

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
                for (UtilityService.Home h : homes(server, data, p.getUUID())) {
                    if (h.paused()) {
                        continue;
                    }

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
                                    + h.money(p, bill)
                                    + (h.owed() > bill ? " (всего долг " + h.money(p, h.owed()) + ")" : "")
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
                                    + h.money(p, h.owed())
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
                                    + h.money(p, h.owed())
                                    + ". Осталось полдня до отключения."
                            )
                        );
                    }
                }
            }

            if (server.getTickCount() % 100 == 11) {
                for (BankData.OwnedHouse h : data.houses) {
                    if (h.cut() && h.soldTo.isEmpty()) {
                        ServerLevel level = BuildManager.levelOf(server, h);
                        if (level != null) {
                            Blueprint b = BuildManager.blueprintOf(level, h);
                            BoundingBox box = BuildManager.bounds(b, h.origin, h.rotation);
                            generators(level, new BlockPos(box.minX(), box.minY(), box.minZ()), new BlockPos(box.maxX(), box.maxY(), box.maxZ()), false);
                        }
                    }
                }

                for (BankData.SelfBuilt s : data.selfBuilt) {
                    if (s.cut() && s.soldTo.isEmpty()) {
                        ServerLevel level = server.getLevel(BuildManager.dimensionKey(s.dimension));
                        if (level != null) {
                            generators(level, s.min, s.max, false);
                        }
                    }
                }

                ServerLevel over = server.overworld();
                // Штадтверке разбито — темно во всём городе, и в квартирах тоже
                boolean blackout = com.mavmavcat.domkredit.war.WarService.cityDark(server);
                for (CityLife.CityHome c : CityLife.cityHomes(server)) {
                    boolean cut = c.util().off || c.util().paused || blackout;
                    if (cut || c.util().dark) {
                        BlockPos min = new BlockPos(c.box().minX(), c.box().minY(), c.box().minZ());
                        BlockPos max = new BlockPos(c.box().maxX(), c.box().maxY(), c.box().maxZ());
                        if (over.isLoaded(min) && over.isLoaded(max)) {
                            generators(over, min, max, !cut);
                            c.util().dark = cut;
                            Country.get(server).setDirty();
                        }
                    }
                }
            }

            if (changed) {
                data.setDirty();
                Country.get(server).setDirty();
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
        int talers = 0;

        for (UtilityService.Home h : homes(server, data, p.getUUID())) {
            // «оплатить всё» не трогает дома на паузе: их долг ждёт возвращения (и в итог на экране не входит)
            if (h.owed() > 0 && (id < 0 ? !h.paused() : h.id == id)) {
                due.add(h);
                total += h.city == null ? h.owed() : 0;
                talers += h.city != null ? h.owed() : 0;
            }
        }

        if (due.isEmpty()) {
            return "Долгов по коммуналке нет.";
        }

        String lack = total > 0 ? Wallet.pay(p, total, "коммуналка") : null;
        if (lack != null) {
            return lack;
        }

        String lackT = talers > 0 ? Country.pay(p, talers, "коммуналка в Штайнбурге") : null;
        if (lackT != null && total == 0) {
            return lackT;
        }

        boolean restored = false;

        for (UtilityService.Home h : due) {
            if (h.city != null && lackT != null) {
                continue;
            }

            if (h.off() && !h.paused()) {
                restored = true;
                reconnect(server, h);
            }

            h.set(h.next(), 0, 0L, false);
        }

        data.setDirty();
        Country.get(server).setDirty();
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.2F);
        String msg = "Коммуналка оплачена: "
            + (total > 0 ? Wallet.text(p, total) : "")
            + (talers > 0 && lackT == null ? (total > 0 ? " и " : "") + talers + " ₮" : "")
            + "."
            + (restored ? " Свет, вода, газ, розетки и Wi-Fi снова подключены." : "")
            + (lackT != null ? " За дом в Штайнбурге не хватило талеров: " + lackT : "");
        ModChat.send(p, tag(msg));
        return msg;
    }

    /**
     * Уехал надолго — коммуналку дома можно приостановить: счета не идут, но и дом стоит без света, воды и газа.
     * Возобновить — сначала закрыть всё, что накопилось (включая часть периода до паузы), и счёт пойдёт заново.
     */
    public static String pause(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        for (UtilityService.Home h : homes(server, data, p.getUUID())) {
            if (h.id != id) {
                continue;
            }

            long now = BankService.now(server);
            String msg;
            if (!h.paused()) {
                // за прожитую часть периода набежало — это и есть долг, который ждёт возвращения
                double left = h.next() <= 0L ? 1.0 : Math.max(0.0, Math.min(1.0, (h.next() - now) / (9.0 * 24000.0)));
                int part = (int)Math.floor(tariff(h) * (1.0 - left) + 0.25);
                h.set(h.next(), h.owed() + part, h.owed() > 0 ? h.billedAt() : now, h.off());
                h.pause(true);
                dark(server, h);
                msg = "«" + h.title + "»: коммуналка приостановлена. Свет, вода, газ, розетки и Wi-Fi выключены, новых счетов не будет."
                    + (h.owed() > 0 ? " Накопилось " + h.money(p, h.owed()) + " — спишем, когда возобновите." : "");
                p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8F, 1.0F);
            } else {
                int owed = h.owed();
                String lack = owed <= 0 ? null : (h.city != null ? Country.pay(p, owed, "коммуналка в Штайнбурге") : Wallet.pay(p, owed, "коммуналка"));
                if (lack != null) {
                    return "Сначала долг " + h.money(p, owed) + ": " + lack;
                }

                h.set(now + period(p), 0, 0L, false);
                h.pause(false);
                reconnect(server, h);
                msg = "«" + h.title + "»: с возвращением! " + (owed > 0 ? "Долг " + h.money(p, owed) + " оплачен, с" : "С") + "вет, вода, газ и Wi-Fi снова есть, счёт пошёл заново.";
                p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8F, 1.2F);
            }

            data.setDirty();
            Country.get(server).setDirty();
            com.mavmavcat.domkredit.power.PowerGrid.reset();
            ModChat.send(p, tag(msg));
            return msg;
        }

        return "Такого дома у вас нет.";
    }

    private static void dark(MinecraftServer server, UtilityService.Home h) {
        if (h.city != null) {
            h.city.util().dark = true;
            generators(server.overworld(), corner(h.city.box(), false), corner(h.city.box(), true), false);
        } else if (h.house != null) {
            ServerLevel level = BuildManager.levelOf(server, h.house);
            if (level != null) {
                BoundingBox box = BuildManager.bounds(BuildManager.blueprintOf(level, h.house), h.house.origin, h.house.rotation);
                generators(level, corner(box, false), corner(box, true), false);
            }
        } else {
            ServerLevel level = server.getLevel(BuildManager.dimensionKey(h.self.dimension));
            if (level != null) {
                generators(level, h.self.min, h.self.max, false);
            }
        }
    }

    private static BlockPos corner(BoundingBox b, boolean max) {
        return max ? new BlockPos(b.maxX(), b.maxY(), b.maxZ()) : new BlockPos(b.minX(), b.minY(), b.minZ());
    }

    /** Свет снова есть. Дом далеко или отключение по графику — включат, как только будет можно. */
    private static void reconnect(MinecraftServer server, UtilityService.Home h) {
        if (h.city != null) {
            h.city.util().dark = true;
            return;
        }

        com.mavmavcat.domkredit.power.DtekService.reconnectLater(server, (h.house != null ? "h" : "s") + h.id);
        if (com.mavmavcat.domkredit.power.DtekService.outageNow(server)) {
            return;
        }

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

    /** Прямоугольник на карте: задевает ли его ремонт. */
    public interface Area {
        boolean over(int x0, int z0, int x1, int z1);
    }

    /**
     * Дом отстроили после прилёта. Генератор вернулся таким, каким был в миг удара, — а если тогда не было света, то выключенным.
     * Подключаем заново по общим правилам: за паузу, долг и отключение по графику это не действует.
     */
    public static void repaired(MinecraftServer server, UtilityService.Area scar) {
        for (BankData.OwnedHouse h : BankData.get(server).houses) {
            ServerLevel level = h.placed && !h.building ? BuildManager.levelOf(server, h) : null;
            if (level == server.overworld()) {
                BoundingBox b = BuildManager.bounds(BuildManager.blueprintOf(level, h), h.origin, h.rotation);
                if (scar.over(b.minX(), b.minZ(), b.maxX(), b.maxZ())) {
                    com.mavmavcat.domkredit.power.DtekService.reconnectLater(server, "h" + h.id);
                }
            }
        }

        for (BankData.SelfBuilt s : BankData.get(server).selfBuilt) {
            if (s.min != null && server.getLevel(BuildManager.dimensionKey(s.dimension)) == server.overworld() && scar.over(s.min.getX(), s.min.getZ(), s.max.getX(), s.max.getZ())) {
                com.mavmavcat.domkredit.power.DtekService.reconnectLater(server, "s" + s.id);
            }
        }

        for (CityLife.CityHome c : CityLife.cityHomes(server)) {
            if (scar.over(c.box().minX(), c.box().minZ(), c.box().maxX(), c.box().maxZ())) {
                c.util().dark = true;
                Country.get(server).setDirty();
            }
        }
    }

    private static String cutOff(String path) {
        if (path.endsWith("electricity_generator")) {
            return "Генератор опломбирован";
        } else if (path.endsWith("_kitchen_sink") || path.endsWith("_bath") || path.endsWith("_basin") || path.endsWith("_toilet")) {
            return "Вода отключена";
        } else {
            return !path.endsWith("_stove") && !path.endsWith("_range_hood") ? null : "Газ отключён";
        }
    }

    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && level instanceof ServerLevel sl) {
            BlockPos pos = hit.getBlockPos();
            String path = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
            String why = cutOff(path);
            if (why != null) {
                com.mavmavcat.domkredit.power.PowerGrid.State st = com.mavmavcat.domkredit.power.PowerGrid.at(sl, pos);
                boolean paused = st == com.mavmavcat.domkredit.power.PowerGrid.State.PAUSED;
                if (paused || st == com.mavmavcat.domkredit.power.PowerGrid.State.UNPAID) {
                    sp.displayClientMessage(
                        Component.literal(why + (paused ? ": коммуналка приостановлена. Возобновите её в «ЖКХ»." : " за неуплату коммуналки. Оплатите в «ЖКХ»."))
                            .withStyle(ChatFormatting.RED),
                        true
                    );
                    return InteractionResult.FAIL;
                }
            }
        }

        return InteractionResult.PASS;
    }

    public static JsonObject json(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        long now = BankService.now(server);
        JsonObject o = new JsonObject();
        JsonArray arr = new JsonArray();
        int total = 0;
        int talers = 0;

        for (UtilityService.Home h : homes(server, data, p.getUUID())) {
            JsonObject j = new JsonObject();
            j.addProperty("id", h.id);
            j.addProperty("title", h.title);
            j.addProperty("tariff", tariff(h));
            j.addProperty("city", h.city != null);
            j.addProperty("paused", h.paused());
            j.addProperty("owed", h.owed());
            j.addProperty("off", h.off());
            j.addProperty("next", h.next() > 0L ? Math.max(0L, h.next() - now) : -1L);
            j.addProperty("cutIn", h.owed() > 0 && !h.off() && !h.paused() ? Math.max(0L, h.billedAt() + 24000L - now) : -1L);
            total += h.city == null && !h.paused() ? h.owed() : 0;
            talers += h.city != null && !h.paused() ? h.owed() : 0;
            arr.add(j);
        }

        o.add("homes", arr);
        o.addProperty("total", total);
        o.addProperty("talers", talers);
        return o;
    }

    private record Home(int id, String title, BankData.OwnedHouse house, BankData.SelfBuilt self, CityLife.CityHome city) {
        String money(ServerPlayer p, int n) {
            return this.city != null ? n + " ₮" : Wallet.text(p, n);
        }

        long next() {
            return this.city != null ? this.city.util().next : (this.house != null ? this.house.utilNext : this.self.utilNext);
        }

        int owed() {
            return this.city != null ? this.city.util().owed : (this.house != null ? this.house.utilOwed : this.self.utilOwed);
        }

        long billedAt() {
            return this.city != null ? this.city.util().billedAt : (this.house != null ? this.house.utilBilledAt : this.self.utilBilledAt);
        }

        boolean off() {
            return this.city != null ? this.city.util().off : (this.house != null ? this.house.utilOff : this.self.utilOff);
        }

        boolean paused() {
            return this.city != null ? this.city.util().paused : (this.house != null ? this.house.utilPaused : this.self.utilPaused);
        }

        void pause(boolean on) {
            if (this.city != null) {
                this.city.util().paused = on;
            } else if (this.house != null) {
                this.house.utilPaused = on;
            } else {
                this.self.utilPaused = on;
            }
        }

        void set(long next, int owed, long billedAt, boolean off) {
            if (this.city != null) {
                Country.Util u = this.city.util();
                u.next = next;
                u.owed = owed;
                u.billedAt = billedAt;
                u.off = off;
            } else if (this.house != null) {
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

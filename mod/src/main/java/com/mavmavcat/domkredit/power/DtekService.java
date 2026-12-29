package com.mavmavcat.domkredit.power;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.UtilityService;
import com.mavmavcat.domkredit.grid.GridService;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.market.MarketService;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class DtekService {
    private static final long DAY = 24000L;

    private DtekService() {
    }

    public static DtekService.Data data(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(DtekService.Data.TYPE);
    }

    public static MutableComponent tag(String text) {
        return Component.literal("[ДТЕК] ")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    private static void broadcast(MinecraftServer server, String text) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ModChat.send(p, tag(text));
        }
    }

    public static String clock(long tick) {
        long t = Math.floorMod(tick, 24000L);
        long h = (t / 1000L + 6L) % 24L;
        long m = t % 1000L * 60L / 1000L;
        return String.format("%02d:%02d", h, m);
    }

    public static boolean outageNow(MinecraftServer server) {
        long now = BankService.now(server);

        for (DtekService.Window w : data(server).windows) {
            if (now >= w.start && now < w.end) {
                return true;
            }
        }

        return GridService.broken(server);
    }

    /** Свет в каждый дом: до этого времени отключений нет, даже если их уже объявили. */
    public static void spare(MinecraftServer server, long until) {
        DtekService.Data d = data(server);
        long now = BankService.now(server);
        d.windows.removeIf(w -> w.end > now && w.start < until);
        d.setDirty();
    }

    public static long outageUntil(MinecraftServer server) {
        DtekService.Window w = current(data(server), BankService.now(server));
        long end = w == null ? -1L : w.end;
        return GridService.broken(server) ? Math.max(end, GridService.brokenUntil(server)) : end;
    }

    private static DtekService.Window current(DtekService.Data d, long now) {
        for (DtekService.Window w : d.windows) {
            if (now >= w.start && now < w.end) {
                return w;
            }
        }

        return null;
    }

    private static DtekService.Window next(DtekService.Data d, long now) {
        DtekService.Window best = null;

        for (DtekService.Window w : d.windows) {
            if (w.start > now && (best == null || w.start < best.start)) {
                best = w;
            }
        }

        return best;
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 13) {
            DtekService.Data d = data(server);
            long now = BankService.now(server);
            long today = Math.floorDiv(now, 24000L);
            if (d.lastRollDay != today && Math.floorMod(now, 24000L) >= 6000L) {
                d.lastRollDay = today;
                d.setDirty();
                if (d.windows.isEmpty() && today >= d.nextCheckDay && server.overworld().getRandom().nextFloat() < 0.3F) {
                    announce(server, d, now, -1);
                }
            }

            if (d.windows.isEmpty()) {
                if (!GridService.broken(server)) {
                    restore(server, d);
                } else if (server.getTickCount() % 100 == 13) {
                    power(server, d, false);
                }
            } else {
                boolean changed = false;

                for (DtekService.Window w : d.windows) {
                    if ((w.flags & 1) == 0 && now >= w.start - 1000L && now < w.start) {
                        w.flags |= 1;
                        changed = true;
                        broadcast(server, "Через годину — відключення світла: " + clock(w.start) + "–" + clock(w.end) + ". Зарядіть телефон!");
                    }

                    if ((w.flags & 2) == 0 && now >= w.start && now < w.end) {
                        w.flags |= 3;
                        changed = true;
                        broadcast(
                            server,
                            "Світло вимкнено до "
                                + clock(w.end)
                                + ". Розетки й Wi-Fi роутери не працюють, мобільні вишки — на резерві: зв'язок гірший. Повербанк у пригоді!"
                        );

                        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                            p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8F, 0.8F);
                        }

                        power(server, d, false);
                    }

                    if ((w.flags & 4) == 0 && now >= w.end) {
                        // отключение, которое проспали целиком, никто не видел: «свет вернулся» тут ни к чему
                        boolean seen = (w.flags & 2) != 0;
                        w.flags |= 7;
                        changed = true;
                        DtekService.Window n = next(d, now);
                        if (!seen && n != null) {
                            continue;
                        }

                        broadcast(
                            server,
                            (seen ? "Світло повернулося. " : "")
                                + (
                                    n == null
                                        ? "Графіки відключень завершено — енергосистема стабілізувалася."
                                        : "Наступне відключення: "
                                            + (Math.floorDiv(n.start, 24000L) == today ? "сьогодні" : "завтра")
                                            + " о "
                                            + clock(n.start)
                                            + "."
                                )
                        );
                    }
                }

                boolean out = outageNow(server);
                if (out && server.getTickCount() % 100 == 13) {
                    power(server, d, false);
                }

                if (!out) {
                    restore(server, d);
                }

                if (d.windows.stream().allMatch(wx -> now >= wx.end)) {
                    d.windows.clear();
                    d.nextCheckDay = today + 18L + server.overworld().getRandom().nextInt(13);
                    changed = true;
                }

                if (changed) {
                    d.setDirty();
                }
            }
        }
    }

    private static void announce(MinecraftServer server, DtekService.Data d, long now, int outcome) {
        RandomSource r = server.overworld().getRandom();
        long today = Math.floorDiv(now, 24000L);
        d.windows.clear();
        int[][][] templates = new int[][][]{
            {{7, 11}, {15, 19}, {23, 27}}, {{9, 13}, {19, 23}}, {{6, 9}, {13, 17}, {21, 24}}, {{10, 14}, {18, 22}, {26, 29}}, {{8, 12}, {17, 20}}
        };

        for (int day = 1; day <= 2; day++) {
            long dayStart = (today + day) * 24000L;
            int shift = r.nextInt(3) - 1;

            for (int[] win : templates[r.nextInt(templates.length)]) {
                if (r.nextInt(100) < com.mavmavcat.domkredit.law.President.light()) {
                    // новые линии: это окно отключения больше не нужно
                    continue;
                }

                int from = Math.max(6, Math.min(28, win[0] + shift));
                int to = Math.max(from + 2, Math.min(30, win[1] + shift));
                DtekService.Window w = new DtekService.Window();
                w.start = dayStart + (from - 6) * 1000L;
                w.end = dayStart + (to - 6) * 1000L;
                d.windows.add(w);
            }
        }

        d.announcedAt = now;
        d.queue = 1 + r.nextInt(6) + "." + (1 + r.nextInt(2));
        d.crises++;
        d.setDirty();
        broadcast(
            server,
            "Через дефіцит потужності в енергосистемі завтра й післязавтра діятимуть графіки відключень світла. Ваша черга — "
                + d.queue
                + ". Графік — у застосунку «ДТЕК»."
        );
        Messenger.post(server, 0, "ДТЕК: завтра и послезавтра — графики отключений света (очередь " + d.queue + "). Электрички на время отключений встанут.");

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 0.7F);
        }

        double u = outcome == 0 ? 0.1 : (outcome == 1 ? 0.7 : (outcome == 2 ? 0.9 : r.nextDouble()));
        double log;
        String text;
        if (u < 0.55) {
            log = -(0.08 + r.nextDouble() * 0.08);
            text = "ДТЕК вводит графики отключений света: инвесторы в панике, рынок обваливается";
        } else if (u < 0.8) {
            log = -(0.01 + r.nextDouble() * 0.025);
            text = "Графики отключений света: рынок отреагировал сдержанно";
        } else {
            log = 0.05 + r.nextDouble() * 0.06;
            text = "Перед отключениями света все закупаются: спрос на крипту резко вырос";
        }

        MarketService.energyNews(server, log, text);
    }

    private static void power(MinecraftServer server, DtekService.Data d, boolean on) {
        BankData data = BankData.get(server);

        for (BankData.OwnedHouse h : data.houses) {
            if (h.placed && !h.building) {
                ServerLevel level = BuildManager.levelOf(server, h);
                if (level != null) {
                    BoundingBox box = BuildManager.bounds(BuildManager.blueprintOf(level, h), h.origin, h.rotation);
                    if (UtilityService.power(level, new BlockPos(box.minX(), box.minY(), box.minZ()), new BlockPos(box.maxX(), box.maxY(), box.maxZ()), on) > 0
                        )
                     {
                        d.cut.add("h" + h.id);
                        d.setDirty();
                    }
                }
            }
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            ServerLevel level = server.getLevel(BuildManager.dimensionKey(s.dimension));
            if (level != null && s.min != null && UtilityService.power(level, s.min, s.max, on) > 0) {
                d.cut.add("s" + s.id);
                d.setDirty();
            }
        }
    }

    /** Свет моргнул по всему городу (попадание по станции). */
    public static void flick(MinecraftServer server, boolean on) {
        DtekService.Data d = data(server);
        if (on) {
            restore(server, d);
        } else {
            power(server, d, false);
        }
    }

    /** Дом надо снова подключить, как только он загрузится и по графику будет свет. */
    public static void reconnectLater(MinecraftServer server, String key) {
        DtekService.Data d = data(server);
        d.cut.add(key);
        d.setDirty();
    }

    private static void restore(MinecraftServer server, DtekService.Data d) {
        if (!d.cut.isEmpty()) {
            BankData data = BankData.get(server);

            for (String k : new ArrayList<>(d.cut)) {
                boolean done = true;
                if (k.startsWith("h")) {
                    BankData.OwnedHouse h = data.house(Integer.parseInt(k.substring(1)));
                    ServerLevel level = h == null ? null : BuildManager.levelOf(server, h);
                    if (h != null && level != null && !h.cut()) {
                        BoundingBox box = BuildManager.bounds(BuildManager.blueprintOf(level, h), h.origin, h.rotation);
                        BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
                        BlockPos max = new BlockPos(box.maxX(), box.maxY(), box.maxZ());
                        done = level.isLoaded(min) && level.isLoaded(max);
                        UtilityService.power(level, min, max, true);
                    }
                } else {
                    BankData.SelfBuilt s = data.selfBuilt(Integer.parseInt(k.substring(1)));
                    ServerLevel level = s == null ? null : server.getLevel(BuildManager.dimensionKey(s.dimension));
                    if (s != null && level != null && !s.cut() && s.min != null) {
                        done = level.isLoaded(s.min) && level.isLoaded(s.max);
                        UtilityService.power(level, s.min, s.max, true);
                    }
                }

                if (done) {
                    d.cut.remove(k);
                    d.setDirty();
                }
            }
        }
    }

    public static JsonObject json(MinecraftServer server) {
        DtekService.Data d = data(server);
        long now = BankService.now(server);
        JsonObject o = new JsonObject();
        DtekService.Window cur = current(d, now);
        boolean broken = GridService.broken(server);
        o.addProperty("out", cur != null || broken);
        o.addProperty("broken", broken);
        o.addProperty("until", cur == null && !broken ? -1L : outageUntil(server) - now);
        DtekService.Window n = next(d, now);
        o.addProperty("next", n == null ? -1L : n.start - now);
        o.addProperty("queue", d.queue);
        JsonArray days = new JsonArray();
        if (!d.windows.isEmpty()) {
            long first = Math.floorDiv(d.windows.get(0).start, 24000L);
            long last = Math.floorDiv(d.windows.get(d.windows.size() - 1).start, 24000L);

            for (long day = first; day <= last; day++) {
                JsonObject j = new JsonObject();
                j.addProperty("day", day + 1L);
                j.addProperty("today", day == Math.floorDiv(now, 24000L));
                JsonArray ws = new JsonArray();

                for (DtekService.Window w : d.windows) {
                    if (Math.floorDiv(w.start, 24000L) == day) {
                        JsonArray a = new JsonArray();
                        a.add((w.start - day * 24000L) / 1000.0);
                        a.add((w.end - day * 24000L) / 1000.0);
                        a.add(clock(w.start) + "–" + clock(w.end));
                        ws.add(a);
                    }
                }

                j.add("w", ws);
                days.add(j);
            }
        }

        o.add("days", days);
        o.addProperty("now", Math.floorMod(now, 24000L) / 1000.0);
        o.addProperty("today", Math.floorDiv(now, 24000L) + 1L);
        return o;
    }

    public static void debugAnnounce(MinecraftServer server, int outcome) {
        DtekService.Data d = data(server);
        announce(server, d, BankService.now(server), outcome);
    }

    public static void debugShift(MinecraftServer server, long ticks) {
        DtekService.Data d = data(server);
        if (!d.windows.isEmpty()) {
            long shift = BankService.now(server) + ticks - d.windows.get(0).start;

            for (DtekService.Window w : d.windows) {
                w.start += shift;
                w.end += shift;
                w.flags = 0;
            }

            d.setDirty();
        }
    }

    public static void debugClear(MinecraftServer server) {
        DtekService.Data d = data(server);

        for (DtekService.Window w : d.windows) {
            w.end = Math.min(w.end, BankService.now(server) - 1L);
            w.start = Math.min(w.start, w.end - 1L);
        }

        d.setDirty();
    }

    public static class Data extends SavedData {
        public static final Codec<DtekService.Data> CODEC = CompoundTag.CODEC.xmap(DtekService.Data::fromTag, DtekService.Data::toTag);
        public static final SavedDataType<DtekService.Data> TYPE = new SavedDataType<>("domkredit_dtek", DtekService.Data::new, CODEC, null);
        public long nextCheckDay = 8L;
        public long lastRollDay = -1L;
        public final List<DtekService.Window> windows = new ArrayList<>();
        public long announcedAt = -1L;
        public String queue = "";
        public int crises;
        public final Set<String> cut = new HashSet<>();

        static DtekService.Data fromTag(CompoundTag tag) {
            DtekService.Data d = new DtekService.Data();
            d.nextCheckDay = tag.getLongOr("nextCheck", 8L);
            d.lastRollDay = tag.getLongOr("lastRoll", -1L);
            d.announcedAt = tag.getLongOr("announced", -1L);
            d.queue = tag.getStringOr("queue", "");
            d.crises = tag.getIntOr("crises", 0);

            for (Tag t : tag.getListOrEmpty("windows")) {
                if (t instanceof CompoundTag c) {
                    d.windows.add(DtekService.Window.load(c));
                }
            }

            for (Tag t : tag.getListOrEmpty("cut")) {
                t.asString().ifPresent(d.cut::add);
            }

            return d;
        }

        CompoundTag toTag() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("nextCheck", this.nextCheckDay);
            tag.putLong("lastRoll", this.lastRollDay);
            tag.putLong("announced", this.announcedAt);
            tag.putString("queue", this.queue);
            tag.putInt("crises", this.crises);
            ListTag ws = new ListTag();

            for (DtekService.Window w : this.windows) {
                ws.add(w.save());
            }

            tag.put("windows", ws);
            ListTag cs = new ListTag();

            for (String k : this.cut) {
                cs.add(StringTag.valueOf(k));
            }

            tag.put("cut", cs);
            return tag;
        }
    }

    public static final class Window {
        public long start;
        public long end;
        public int flags;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putLong("s", this.start);
            t.putLong("e", this.end);
            t.putInt("f", this.flags);
            return t;
        }

        static DtekService.Window load(CompoundTag t) {
            DtekService.Window w = new DtekService.Window();
            w.start = t.getLongOr("s", 0L);
            w.end = t.getLongOr("e", 0L);
            w.flags = t.getIntOr("f", 0);
            return w;
        }
    }
}

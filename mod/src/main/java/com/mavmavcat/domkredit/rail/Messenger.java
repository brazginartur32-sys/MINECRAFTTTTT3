package com.mavmavcat.domkredit.rail;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.net.PushPayload;
import com.mavmavcat.domkredit.power.PhonePower;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class Messenger extends SavedData {
    public static final Codec<Messenger> CODEC = CompoundTag.CODEC.xmap(Messenger::fromTag, Messenger::toTag);
    public static final SavedDataType<Messenger> TYPE = new SavedDataType<>("domkredit_messenger", Messenger::new, CODEC, null);
    public static final int OFFICIAL = 0;
    public static final int INSIDER = 1;
    public static final int PANIC = 2;
    public static final int NEIGHBOR = 3;
    public static final int BORDER = 4;
    public static final int CRYPTO = 5;
    public static final int POLITICS = 6;
    public static final int SKY = 7;
    public static final int REACTIONS = 3;
    public final List<Messenger.Post> posts = new ArrayList<>();
    public final Map<Integer, Long> pinned = new HashMap<>();
    public final Map<UUID, Messenger.Prefs> prefs = new HashMap<>();
    public long next = 1L;

    public static Messenger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    Messenger.Prefs prefs(UUID id) {
        return this.prefs.computeIfAbsent(id, k -> new Messenger.Prefs());
    }

    boolean notifies(Messenger.Prefs p, int c) {
        return p.notify == null ? c == 0 || c == 4 || c == 6 : p.notify.contains(c);
    }

    /** Под стражей телефон изъят: каналы дойдут, когда вернут. */
    static boolean online(ServerPlayer p) {
        return !com.mavmavcat.domkredit.law.LawService.jailed(p) && (PhonePower.signalLevel(p) > 0);
    }

    public static Messenger.Post post(MinecraftServer server, int channel, String text) {
        return post(server, channel, text, false);
    }

    /** Без уведомления: прочитает тот, кто откроет канал. */
    public static void quiet(MinecraftServer server, int channel, String text) {
        silent = true;
        try {
            post(server, channel, text, false);
        } finally {
            silent = false;
        }
    }

    private static boolean silent;

    public static Messenger.Post post(MinecraftServer server, int channel, String text, boolean important) {
        Messenger m = get(server);
        Messenger.Post q = new Messenger.Post();
        q.id = m.next++;
        q.channel = channel;
        q.time = server.overworld().getDayTime();
        q.text = text;
        int[] audience = new int[]{900, 600, 1500, 400, 700, 1100, 1300, 2600};
        int a = channel >= 0 && channel < audience.length ? audience[channel] : 300;
        q.base = a / 2 + Math.floorMod((int)(q.id * 2654435761L), a);
        int seed = (int)(q.id * 40503L);

        for (int i = 0; i < 3; i++) {
            q.reacts[i] = Math.floorMod(seed >> i * 5, channel == 2 ? 60 : 25);
        }

        m.posts.add(q);

        while (m.posts.size() > 420) {
            m.posts.remove(0);
        }

        m.setDirty();
        String name = channelName(channel);

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Messenger.Prefs pr = m.prefs(p.getUUID());
            if (online(p)) {
                pr.loaded = q.id;
                if (!silent && !pr.unsub.contains(channel) && (important || m.notifies(pr, channel))) {
                    ServerPlayNetworking.send(
                        p, new PushPayload(RailConfig.get().messenger + " · " + name, text.length() > 90 ? text.substring(0, 88) + "…" : text)
                    );
                }
            }
        }

        return q;
    }

    public static void pin(MinecraftServer server, int channel, String text) {
        Messenger.Post q = post(server, channel, "\ud83d\udccc " + text);
        Messenger m = get(server);
        m.pinned.put(channel, q.id);
        m.setDirty();
    }

    public static int debugChannel(Messenger.Post q) {
        return q.channel;
    }

    public static String debugText(Messenger.Post q) {
        return q.text;
    }

    public static long debugId(Messenger.Post q) {
        return q.id;
    }

    public static String channelName(int c) {
        String[] names = RailConfig.get().messengerChannels;
        return c >= 0 && c < names.length ? names[c] : "Канал";
    }

    public static String act(ServerPlayer p, int op, int a, int b) {
        Messenger m = get(p.level().getServer());
        Messenger.Prefs pr = m.prefs(p.getUUID());
        switch (op) {
            case 0:
                if (!pr.unsub.remove(a)) {
                    pr.unsub.add(a);
                }
                break;
            case 1:
                if (pr.notify == null) {
                    pr.notify = new HashSet<>();

                    for (int c = 0; c < RailConfig.get().messengerChannels.length; c++) {
                        if (m.notifies(new Messenger.Prefs(), c)) {
                            pr.notify.add(c);
                        }
                    }
                }

                if (!pr.notify.remove(a)) {
                    pr.notify.add(a);
                }
                break;
            case 2:
                for (Messenger.Post q : m.posts) {
                    if (q.id == a && b >= 0 && b < 3) {
                        Integer was = q.mine.remove(p.getUUID());
                        if (was != null) {
                            q.reacts[was]--;
                        }

                        if (was == null || was != b) {
                            q.mine.put(p.getUUID(), b);
                            q.reacts[b]++;
                        }
                    }
                }
                break;
            case 3:
                for (Messenger.Post q : m.posts) {
                    if (q.channel == a && q.id <= pr.loaded) {
                        q.viewers.add(p.getUUID());
                    }
                }
                break;
            default:
                return "Нет такого действия.";
        }

        m.setDirty();
        return null;
    }

    public static JsonObject json(ServerPlayer p) {
        MinecraftServer s = p.level().getServer();
        Messenger m = get(s);
        RailConfig c = RailConfig.get();
        Messenger.Prefs pr = m.prefs(p.getUUID());
        boolean online = online(p);
        if (online) {
            pr.loaded = m.next - 1L;
        }

        JsonObject o = new JsonObject();
        o.addProperty("name", c.messenger);
        o.addProperty("online", online);
        JsonArray ch = new JsonArray();

        for (int i = 0; i < c.messengerChannels.length; i++) {
            JsonObject j = new JsonObject();
            j.addProperty("name", c.messengerChannels[i]);
            j.addProperty("about", i < c.messengerAbout.length ? c.messengerAbout[i] : "");
            j.addProperty("sub", !pr.unsub.contains(i));
            j.addProperty("notify", m.notifies(pr, i));
            Long pin = m.pinned.get(i);
            String pinText = "";

            for (Messenger.Post q : m.posts) {
                if (pin != null && q.id == pin && q.id <= pr.loaded) {
                    pinText = q.text;
                }
            }

            j.addProperty("pinned", pinText);
            ch.add(j);
        }

        o.add("channels", ch);
        long now = s.overworld().getDayTime();
        JsonArray posts = new JsonArray();

        for (int i = m.posts.size() - 1; i >= 0 && posts.size() < 120; i--) {
            Messenger.Post q = m.posts.get(i);
            if (q.id <= pr.loaded && !pr.unsub.contains(q.channel)) {
                JsonObject j = new JsonObject();
                j.addProperty("id", q.id);
                j.addProperty("c", q.channel);
                j.addProperty("t", q.time);
                j.addProperty("text", q.text);
                double age = Math.max(0.0, Math.min(1.0, (now - q.time) / 12000.0));
                j.addProperty("views", (int)(q.base * (0.15 + 0.85 * Math.sqrt(age))) + q.viewers.size());
                JsonArray r = new JsonArray();

                for (int k = 0; k < 3; k++) {
                    r.add(q.reacts[k]);
                }

                j.add("r", r);
                j.addProperty("my", q.mine.getOrDefault(p.getUUID(), -1));
                posts.add(j);
            }
        }

        o.add("posts", posts);
        return o;
    }

    static Messenger fromTag(CompoundTag tag) {
        Messenger m = new Messenger();
        m.next = tag.getLongOr("next", 1L);

        for (Tag t : tag.getListOrEmpty("posts")) {
            if (t instanceof CompoundTag c) {
                Messenger.Post q = new Messenger.Post();
                q.id = c.getLongOr("id", 0L);
                q.channel = c.getIntOr("c", 0);
                q.time = c.getLongOr("t", 0L);
                q.text = c.getStringOr("text", "");
                q.base = c.getIntOr("base", 100);
                int[] r = c.getIntArray("r").orElse(new int[3]);
                System.arraycopy(r, 0, q.reacts, 0, Math.min(3, r.length));
                CompoundTag mine = c.getCompoundOrEmpty("mine");

                for (String k : mine.keySet()) {
                    try {
                        q.mine.put(UUID.fromString(k), mine.getIntOr(k, 0));
                    } catch (IllegalArgumentException var14) {
                    }
                }

                for (Tag v : c.getListOrEmpty("viewers")) {
                    try {
                        q.viewers.add(UUID.fromString(v.asString().orElse("")));
                    } catch (IllegalArgumentException var13) {
                    }
                }

                m.posts.add(q);
            }
        }

        CompoundTag pins = tag.getCompoundOrEmpty("pinned");

        for (String k : pins.keySet()) {
            m.pinned.put(Integer.parseInt(k), pins.getLongOr(k, 0L));
        }

        CompoundTag pp = tag.getCompoundOrEmpty("prefs");

        for (String k : pp.keySet()) {
            CompoundTag c = pp.getCompoundOrEmpty(k);
            Messenger.Prefs p = new Messenger.Prefs();

            for (int u : c.getIntArray("unsub").orElse(new int[0])) {
                p.unsub.add(u);
            }

            if (c.getBooleanOr("custom", false)) {
                p.notify = new HashSet<>();

                for (int u : c.getIntArray("notify").orElse(new int[0])) {
                    p.notify.add(u);
                }
            }

            p.loaded = c.getLongOr("loaded", 0L);

            try {
                m.prefs.put(UUID.fromString(k), p);
            } catch (IllegalArgumentException var12) {
            }
        }

        return m;
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("next", this.next);
        ListTag list = new ListTag();

        for (Messenger.Post q : this.posts) {
            CompoundTag c = new CompoundTag();
            c.putLong("id", q.id);
            c.putInt("c", q.channel);
            c.putLong("t", q.time);
            c.putString("text", q.text);
            c.putInt("base", q.base);
            c.putIntArray("r", (int[])q.reacts.clone());
            CompoundTag mine = new CompoundTag();

            for (Entry<UUID, Integer> e : q.mine.entrySet()) {
                mine.putInt(e.getKey().toString(), e.getValue());
            }

            c.put("mine", mine);
            ListTag v = new ListTag();

            for (UUID u : q.viewers) {
                v.add(StringTag.valueOf(u.toString()));
            }

            c.put("viewers", v);
            list.add(c);
        }

        tag.put("posts", list);
        CompoundTag pins = new CompoundTag();

        for (Entry<Integer, Long> e : this.pinned.entrySet()) {
            pins.putLong(String.valueOf(e.getKey()), e.getValue());
        }

        tag.put("pinned", pins);
        CompoundTag pp = new CompoundTag();

        for (Entry<UUID, Messenger.Prefs> e : this.prefs.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putIntArray("unsub", e.getValue().unsub.stream().mapToInt(Integer::intValue).toArray());
            c.putBoolean("custom", e.getValue().notify != null);
            if (e.getValue().notify != null) {
                c.putIntArray("notify", e.getValue().notify.stream().mapToInt(Integer::intValue).toArray());
            }

            c.putLong("loaded", e.getValue().loaded);
            pp.put(e.getKey().toString(), c);
        }

        tag.put("prefs", pp);
        return tag;
    }

    public static final class Post {
        long id;
        int channel;
        long time;
        String text = "";
        int base;
        final int[] reacts = new int[3];
        final Map<UUID, Integer> mine = new HashMap<>();
        final Set<UUID> viewers = new HashSet<>();
    }

    public static final class Prefs {
        final Set<Integer> unsub = new HashSet<>();
        Set<Integer> notify;
        long loaded;
    }
}

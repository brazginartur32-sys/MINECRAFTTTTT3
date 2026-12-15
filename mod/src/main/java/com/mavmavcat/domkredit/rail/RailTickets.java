package com.mavmavcat.domkredit.rail;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class RailTickets extends SavedData {
    public static final Codec<RailTickets> CODEC = CompoundTag.CODEC.xmap(RailTickets::fromTag, RailTickets::toTag);
    public static final SavedDataType<RailTickets> TYPE = new SavedDataType<>("domkredit_rail_tickets", RailTickets::new, CODEC, null);
    public static final int PLATFORM = 0;
    public static final int INTERNATIONAL = 1;
    public static final int ROUND = 2;
    public static final int MONTHLY = 3;
    public static final String[] TITLES = new String[]{"Разовый до платформы", "Международный", "Туда-обратно", "Месячный проездной"};
    public final Map<UUID, List<RailTickets.Ticket>> tickets = new HashMap<>();
    private static final Item[] ORES = new Item[]{Items.COPPER_INGOT, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.EMERALD};
    private static final int[] VALUE = new int[]{1, 5, 16, 48, 96};

    public static RailTickets get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public static int price(int type, RailConfig c) {
        return switch (type) {
            case 0 -> c.ticketPlatform;
            case 1 -> c.ticketInternational;
            case 2 -> (int)Math.round(2 * c.ticketInternational * (1.0 - c.roundTripDiscount));
            default -> c.monthlyPass;
        };
    }

    public static String buy(ServerPlayer p, int type) {
        RailConfig c = RailConfig.get();
        if (type >= 0 && type <= 3) {
            int price = price(type, c);
            String why = pay(p, price);
            if (why != null) {
                return why;
            }

            long now = p.level().getGameTime();
            RailTickets.Ticket t = new RailTickets.Ticket();
            t.type = type;
            t.bought = now;

            t.until = now + switch (type) {
                case 0, 1 -> 24000L;
                case 2 -> 168000L;
                default -> 24000L * c.passDays;
            };

            t.trips = switch (type) {
                case 0, 1 -> 1;
                case 2 -> 2;
                default -> -1;
            };
            RailTickets d = get(p.level().getServer());
            d.tickets.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).add(t);
            d.setDirty();
            ModChat.send(
                p,
                RailService.tag(
                    "Билет «"
                        + TITLES[type]
                        + "» куплен за "
                        + price
                        + " меди. Действует "
                        + (type == 3 ? c.passDays + " игровых дней" : (type == 2 ? "7 игровых дней" : "до конца игровых суток"))
                        + "."
                )
            );
            return null;
        } else {
            return "Нет такого билета.";
        }
    }

    public static boolean check(ServerPlayer p, long run, boolean international) {
        RailTickets d = get(p.level().getServer());
        List<RailTickets.Ticket> list = d.tickets.get(p.getUUID());
        if (list == null) {
            return false;
        }

        long now = p.level().getGameTime();
        list.removeIf(tx -> tx.until < now || tx.trips == 0 && tx.punched != run);

        for (RailTickets.Ticket t : list) {
            if (t.punched == run && (!international || t.type != 0)) {
                return true;
            }
        }

        RailTickets.Ticket best = null;

        for (RailTickets.Ticket t : list) {
            if (!international || t.type != 0) {
                if (t.type == 3) {
                    best = t;
                    break;
                }

                if (best == null || t.type < best.type) {
                    best = t;
                }
            }
        }

        if (best == null) {
            return false;
        }

        best.punched = run;
        if (best.trips > 0) {
            best.trips--;
        }

        d.setDirty();
        return true;
    }

    /** Есть ли международный билет на этот рейс (без компостирования — только посмотреть). */
    public static boolean hasInternational(ServerPlayer p, long run) {
        List<RailTickets.Ticket> list = get(p.level().getServer()).tickets.get(p.getUUID());
        if (list == null) {
            return false;
        }

        long now = p.level().getGameTime();
        for (RailTickets.Ticket t : list) {
            if (t.type != 0 && t.until >= now && (t.trips != 0 || t.punched == run)) {
                return true;
            }
        }

        return false;
    }

    public static String pay(ServerPlayer p, int copper) {
        int have = 0;

        for (int i = 0; i < ORES.length; i++) {
            have += BankService.count(p, ORES[i]) * VALUE[i];
        }

        if (have < copper) {
            return "Не хватает: нужно " + copper + " меди (в пересчёте), у вас " + have + ".";
        }

        int rest = copper;

        for (int i = 0; i < ORES.length && rest > 0; i++) {
            int n = BankService.count(p, ORES[i]);
            int need = (rest + VALUE[i] - 1) / VALUE[i];
            int take = Math.min(n, need);
            if (take > 0) {
                BankService.take(p, ORES[i], take);
                rest -= take * VALUE[i];
            }
        }

        if (rest < 0) {
            BankService.give(p, new ItemStack(Items.COPPER_INGOT, -rest));
        }

        return null;
    }

    public static JsonObject json(ServerPlayer p) {
        RailConfig c = RailConfig.get();
        JsonObject o = new JsonObject();
        JsonArray prices = new JsonArray();

        for (int t = 0; t <= 3; t++) {
            prices.add(price(t, c));
        }

        o.add("prices", prices);
        o.addProperty("passDays", c.passDays);
        o.addProperty("country", c.country);
        o.addProperty("city", c.foreignCity);
        o.addProperty("progress", RailService.progress(p.level().getServer()));
        o.addProperty("ready", RailService.line() != null);
        JsonArray mine = new JsonArray();
        long now = p.level().getGameTime();
        List<RailTickets.Ticket> list = get(p.level().getServer()).tickets.get(p.getUUID());
        if (list != null) {
            for (RailTickets.Ticket t : list) {
                if (t.until >= now && t.trips != 0) {
                    JsonObject j = new JsonObject();
                    j.addProperty("type", t.type);
                    j.addProperty("left", (t.until - now) / 20L);
                    j.addProperty("trips", t.trips);
                    mine.add(j);
                }
            }
        }

        o.add("tickets", mine);
        return o;
    }

    static RailTickets fromTag(CompoundTag tag) {
        RailTickets d = new RailTickets();
        CompoundTag all = tag.getCompoundOrEmpty("players");

        for (String key : all.keySet()) {
            List<RailTickets.Ticket> list = new ArrayList<>();

            for (Tag e : all.getListOrEmpty(key)) {
                if (e instanceof CompoundTag ct) {
                    RailTickets.Ticket t = new RailTickets.Ticket();
                    t.type = ct.getIntOr("type", 0);
                    t.until = ct.getLongOr("until", 0L);
                    t.trips = ct.getIntOr("trips", 0);
                    t.punched = ct.getLongOr("punched", Long.MIN_VALUE);
                    t.bought = ct.getLongOr("bought", 0L);
                    list.add(t);
                }
            }

            try {
                d.tickets.put(UUID.fromString(key), list);
            } catch (IllegalArgumentException var10) {
            }
        }

        return d;
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        CompoundTag all = new CompoundTag();

        for (Entry<UUID, List<RailTickets.Ticket>> e : this.tickets.entrySet()) {
            ListTag list = new ListTag();

            for (RailTickets.Ticket t : e.getValue()) {
                CompoundTag ct = new CompoundTag();
                ct.putInt("type", t.type);
                ct.putLong("until", t.until);
                ct.putInt("trips", t.trips);
                ct.putLong("punched", t.punched);
                ct.putLong("bought", t.bought);
                list.add(ct);
            }

            all.put(e.getKey().toString(), list);
        }

        tag.put("players", all);
        return tag;
    }

    public static final class Ticket {
        public int type;
        public long until;
        public int trips;
        public long punched = Long.MIN_VALUE;
        public long bought;
    }
}

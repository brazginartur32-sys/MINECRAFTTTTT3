package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankService;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class Country extends SavedData {
    public static final Codec<Country> CODEC = CompoundTag.CODEC.xmap(Country::fromTag, Country::toTag);
    public static final SavedDataType<Country> TYPE = new SavedDataType<>("domkredit_country", Country::new, CODEC, null);
    public double rate = Double.NaN;
    public double yesterday = Double.NaN;
    public long day = -1L;
    public int relations = 60;
    public boolean visaFree = true;
    public double customsFactor = 1.0;
    public double marketFactor = 1.0;
    public long graceUntil = -1L;
    final List<Relations.Pending> pending = new ArrayList<>();
    public final Map<Integer, UUID> owners = new HashMap<>();
    public final Map<Integer, String> ownerNames = new HashMap<>();
    /** Купленные дома, где генератор уже заправлен и подключён к свету и технике. */
    public final java.util.Set<Integer> powered = new java.util.HashSet<>();
    /** Индекс зарплат Эльдарии: растёт почти каждый день (экономика сильнее, чем дома), им умножаются ставки работы. */
    public double wageIndex = 1.0;

    public static Country get(MinecraftServer server) {
        Country c = server.overworld().getDataStorage().computeIfAbsent(TYPE);
        if (Double.isNaN(c.rate)) {
            c.rate = RailConfig.get().rate;
            c.yesterday = c.rate;
            c.setDirty();
        }

        return c;
    }

    /** Игрок сейчас за границей: наши коллекторы, участковый и инспекторы туда не ездят — ждут дома. */
    public static boolean away(net.minecraft.server.level.ServerPlayer p) {
        return p.level() == p.level().getServer().overworld() && foreignAt(p.getX(), p.getZ());
    }

    /**
     * Территория Эльдарии: всё, что за линией границы, — ближайшая точка пути электрички лежит за КПП
     * (до 2500 блоков в сторону от пути). Здесь свой дом поставить нельзя — только купить в ратуше.
     */
    public static boolean foreignAt(double x, double z) {
        RailLine l = RailService.line();
        if (l == null) {
            return false;
        }

        RailRoute r = l.route;
        double border = RailRoad.barrierS(r);
        double best = Double.MAX_VALUE;
        int bestK = 0;
        for (int k = 0; k < r.n; k += 8) {
            double dx = r.x[k] - x;
            double dz = r.z[k] - z;
            double d = dx * dx + dz * dz;
            if (d < best) {
                best = d;
                bestK = k;
            }
        }

        return best < 2500.0 * 2500.0 && bestK > border;
    }

    public static MutableComponent tag(String who, String text) {
        return Component.literal("[" + who + "] ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(text).withStyle(ChatFormatting.WHITE));
    }

    public static void tick(MinecraftServer server) {
        Relations.tick(server);
        if (server.getTickCount() % 100 == 0) {
            Country c = get(server);
            long d = BankService.dayIndex(BankService.now(server));
            if (d != c.day) {
                boolean first = c.day < 0L;
                RailConfig cfg = RailConfig.get();
                Random rng = new Random(server.overworld().getSeed() ^ d * 25214903917L);
                c.yesterday = c.rate;
                double pull = (cfg.rate - c.rate) * 0.08;
                c.rate = Math.max(cfg.rate * 0.4, Math.min(cfg.rate * 2.5, c.rate + pull + c.rate * (rng.nextDouble() - 0.5) * 0.04));
                c.relations = c.relations + Integer.signum(60 - c.relations);
                c.day = d;
                c.setDirty();
                if (first) {
                    Messenger.pin(
                        server,
                        0,
                        c.visaFree ? "Режим: безвиз (" + cfg.visaFreeDays + " из " + cfg.visaFreeWindow + " дней)." : "Режим: нужна виза (Дія → Подорожі)."
                    );
                    Messenger.pin(server, 4, "Лимиты таможни: " + RailBorder.limitsText(server) + ". Сверх — декларация и пошлина.");
                } else {
                    double pct = (c.rate / c.yesterday - 1.0) * 100.0;
                    Messenger.post(
                        server,
                        0,
                        String.format(
                            Locale.ROOT, "Нацбанк: курс %s на день %d — %.2f меди (%s%.1f%%).", cfg.currency + "а", d + 1L, c.rate, pct >= 0.0 ? "+" : "", pct
                        )
                    );
                    Relations.daily(server, rng);
                    Travel.daily(server);
                    double was = c.wageIndex;
                    c.wageIndex = Math.min(1.6, c.wageIndex * (1.0 + 0.001 + rng.nextDouble() * 0.005));
                    if (d % 3L == 0L) {
                        Messenger.post(
                            server,
                            3,
                            String.format(
                                Locale.ROOT,
                                "Статистика %s: индекс зарплат %.3f (%+.1f%% за день). Безработица низкая, работодатели %s ищут людей — Биржа труда в ратуше.",
                                cfg.countryOf, c.wageIndex, (c.wageIndex / was - 1.0) * 100.0, cfg.foreignCity
                            )
                        );
                    }
                }
            }
        }
    }

    public static String buyTalers(ServerPlayer p, int talers) {
        if (talers > 0 && talers <= 640) {
            Country c = get(p.level().getServer());
            RailConfig cfg = RailConfig.get();
            int copper = (int)Math.ceil(talers * c.rate * (1.0 + cfg.exchangeSpread));
            String why = RailTickets.pay(p, copper);
            if (why != null) {
                return why;
            }

            BankService.give(p, new ItemStack(ModItems.TALER, talers));
            ModChat.send(p, tag("Обменник", "Выдано " + talers + " " + cfg.currency + " за " + copper + " меди (курс " + fmt(c.rate) + ")."));
            return null;
        } else {
            return "Сумма — от 1 до 640 талеров.";
        }
    }

    /** Касса домашнего вокзала тоже меняет талеры на медь (по курсу Нацбанка, как обменник в Штайнбурге). */
    public static String sellAtStation(ServerPlayer p) {
        RailLine line = RailService.line();
        if (line == null) {
            return "Электричка ещё не построена.";
        }

        double[] at = line.route.at(line.route.stops[0].s());
        if (p.distanceToSqr(at[0], at[1], at[2]) > 60.0 * 60.0) {
            return "Касса — на вокзале «" + line.route.stops[0].name() + "» (или обменник в Штайнбурге). Подойдите ближе.";
        }

        int have = BankService.count(p, ModItems.TALER);
        return have <= 0 ? "Талеров нет." : sellTalers(p, have);
    }

    public static String sellTalers(ServerPlayer p, int talers) {
        int have = BankService.count(p, ModItems.TALER);
        if (talers > 0 && have >= talers) {
            Country c = get(p.level().getServer());
            RailConfig cfg = RailConfig.get();
            int copper = (int)Math.floor(talers * c.rate * (1.0 - cfg.exchangeSpread));
            BankService.take(p, ModItems.TALER, talers);
            BankService.give(p, new ItemStack(Items.COPPER_INGOT, copper));
            ModChat.send(p, tag("Обменник", "Принято " + talers + " " + cfg.currency + ", выдано " + copper + " меди."));
            return null;
        } else {
            return "У вас " + have + " талеров.";
        }
    }

    public static String pay(ServerPlayer p, int talers) {
        int have = BankService.count(p, ModItems.TALER);
        if (have >= talers) {
            BankService.take(p, ModItems.TALER, talers);
            return null;
        }

        Country c = get(p.level().getServer());
        RailConfig cfg = RailConfig.get();
        int rest = talers - have;
        int copper = (int)Math.ceil(rest * c.rate * (1.0 + cfg.cardCommission));
        String why = RailTickets.pay(p, copper);
        if (why != null) {
            return "Не хватает талеров, а картой: " + why;
        }

        if (have > 0) {
            BankService.take(p, ModItems.TALER, have);
        }

        ModChat.send(
            p,
            tag("Банк", "Оплата картой: " + rest + " " + cfg.currency + " → " + copper + " меди (комиссия " + Math.round(cfg.cardCommission * 100.0) + "%).")
        );
        return null;
    }

    public static String fmt(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    static Country fromTag(CompoundTag tag) {
        Country c = new Country();
        c.rate = tag.getDoubleOr("rate", Double.NaN);
        c.yesterday = tag.getDoubleOr("yesterday", Double.NaN);
        c.day = tag.getLongOr("day", -1L);
        c.relations = tag.getIntOr("relations", 60);
        c.visaFree = tag.getBooleanOr("visaFree", true);
        c.customsFactor = tag.getDoubleOr("customs", 1.0);
        c.marketFactor = tag.getDoubleOr("market", 1.0);
        c.graceUntil = tag.getLongOr("grace", -1L);

        for (Tag t : tag.getListOrEmpty("pending")) {
            if (t instanceof CompoundTag p) {
                c.pending.add(Relations.Pending.load(p));
            }
        }

        CompoundTag houses = tag.getCompoundOrEmpty("houses");

        for (String k : houses.keySet()) {
            CompoundTag h = houses.getCompoundOrEmpty(k);

            try {
                int id = Integer.parseInt(k);
                c.owners.put(id, UUID.fromString(h.getStringOr("owner", "")));
                c.ownerNames.put(id, h.getStringOr("name", ""));
            } catch (IllegalArgumentException var7) {
            }
        }

        c.wageIndex = tag.getDoubleOr("wageIndex", 1.0);
        for (int id : tag.getIntArray("powered").orElse(new int[0])) {
            c.powered.add(id);
        }

        return c;
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        if (!Double.isNaN(this.rate)) {
            tag.putDouble("rate", this.rate);
            tag.putDouble("yesterday", this.yesterday);
        }

        tag.putLong("day", this.day);
        tag.putInt("relations", this.relations);
        tag.putBoolean("visaFree", this.visaFree);
        tag.putDouble("customs", this.customsFactor);
        tag.putDouble("market", this.marketFactor);
        tag.putLong("grace", this.graceUntil);
        ListTag pl = new ListTag();

        for (Relations.Pending p : this.pending) {
            pl.add(p.save());
        }

        tag.put("pending", pl);
        CompoundTag houses = new CompoundTag();

        for (Entry<Integer, UUID> e : this.owners.entrySet()) {
            CompoundTag h = new CompoundTag();
            h.putString("owner", e.getValue().toString());
            h.putString("name", this.ownerNames.getOrDefault(e.getKey(), ""));
            houses.put(String.valueOf(e.getKey()), h);
        }

        tag.put("houses", houses);
        tag.putIntArray("powered", this.powered.stream().mapToInt(Integer::intValue).toArray());
        tag.putDouble("wageIndex", this.wageIndex);
        return tag;
    }
}

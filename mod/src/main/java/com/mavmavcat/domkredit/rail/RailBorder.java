package com.mavmavcat.domkredit.rail;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.metro.TrainBoarding;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class RailBorder {
    private static final Map<UUID, RailBorder.Check> CHECKS = new HashMap<>();
    private static final Map<UUID, Long> WAITING = new HashMap<>();
    private static final Map<UUID, Long> ESCORTED = new HashMap<>();
    private static final Set<Long> GUARDS = new HashSet<>();
    static final String[] CATEGORY = new String[]{"Руда и слитки", "Алмазы и изумруды", "Наличные"};

    private RailBorder() {
    }

    public static void reset() {
        CHECKS.clear();
        GUARDS.clear();
        WAITING.clear();
        ESCORTED.clear();
    }

    public static boolean escorted(ServerPlayer p, long run) {
        Long k = ESCORTED.get(p.getUUID());
        return k != null && k == run;
    }

    private static void escort(MinecraftServer server, RailLine line, RailRun r, long now) {
        if (!WAITING.isEmpty()) {
            long key = RailLine.key(r.dir, r.id);
            Iterator<Entry<UUID, Long>> it = WAITING.entrySet().iterator();

            while (it.hasNext()) {
                Entry<UUID, Long> e = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p != null && now - e.getValue() <= 24000L) {
                    if (!p.isPassenger() && p.level() == server.overworld()) {
                        RailCarEntity best = null;
                        double bd = 2304.0;

                        for (RailCarEntity car : RailService.debugCars().values()) {
                            if (car.track() == r.dir && car.train() == r.id && !car.isRemoved() && car.freeSeats() > 0) {
                                double d = car.distanceToSqr(p);
                                if (d < bd) {
                                    bd = d;
                                    best = car;
                                }
                            }
                        }

                        if (best != null) {
                            TrainBoarding.sit(p, best);
                            if (p.getVehicle() == best) {
                                RailBorder.Check c = check(p, r);
                                c.stage = 4;
                                c.result = "Вас проводили в обратный поезд.";
                                ESCORTED.put(p.getUUID(), key);
                                ModChat.send(
                                    p,
                                    RailNpcs.tag(
                                        "Пограничник",
                                        "Проходите, садитесь — поезд идёт обратно, в "
                                            + line.route.stops(r.dir)[line.route.stops.length - 1].name()
                                            + ". Проезд бесплатный."
                                    )
                                );
                                it.remove();
                            }
                        }
                    }
                } else if (p != null || now - e.getValue() > 24000L) {
                    it.remove();
                }
            }
        }
    }

    public static String canWork(ServerPlayer p) {
        return Travel.canWork(p);
    }

    private static RailBorder.Check check(ServerPlayer p, RailRun run) {
        long key = RailLine.key(run.dir, run.id);
        RailBorder.Check c = CHECKS.get(p.getUUID());
        if (c == null || c.run != key) {
            c = new RailBorder.Check();
            c.run = key;
            c.dir = run.dir;
            CHECKS.put(p.getUUID(), c);
        }

        return c;
    }

    public static boolean cleared(RailRun run, long now) {
        MinecraftServer server = RailService.server();
        if (server == null) {
            return true;
        }

        long key = RailLine.key(run.dir, run.id);

        for (ServerPlayer p : aboard(server, key)) {
            RailBorder.Check c = CHECKS.get(p.getUUID());
            if (c == null || c.run != key || c.stage < 4) {
                return false;
            }
        }

        return true;
    }

    private static List<ServerPlayer> aboard(MinecraftServer server, long key) {
        List<ServerPlayer> out = new ArrayList<>();

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            double[] r = RailNpcs.riding(p);
            if (r != null && RailLine.key((int)r[0], (int)r[1]) == key) {
                out.add(p);
            }
        }

        return out;
    }

    static void tick(MinecraftServer server, RailLine line, long now) {
        Set<Long> atBorder = new HashSet<>();
        RailConfig cfg = RailConfig.get();

        for (RailRun r : line.runs.values()) {
            if (!r.cancelled && RailService.atControl(r, now)) {
                long key = RailLine.key(r.dir, r.id);
                atBorder.add(key);
                double since = (now - r.seg(now).t0()) / 20.0;
                if (r.dir == 1 && since >= 2.0) {
                    escort(server, line, r, now);
                }

                List<ServerPlayer> riders = aboard(server, key);
                riders.removeIf(px -> escorted(px, key));
                if (!riders.isEmpty()) {
                    if (since >= 3.0 && GUARDS.add(key * 2L)) {
                        for (ServerPlayer p : riders) {
                            ModChat.send(
                                p,
                                RailNpcs.tag(
                                    "Пограничник",
                                    r.dir == 0
                                        ? "Пограничный контроль " + cfg.countryOf + ". Приготовьте паспорта."
                                        : "Пограничный контроль. Приготовьте паспорта для выезда."
                                )
                            );
                        }

                        Messenger.post(
                            server,
                            4,
                            "«"
                                + cfg.borderStation
                                + "»: "
                                + (r.express ? "экспресс" : "поезд")
                                + " №"
                                + r.id
                                + " ("
                                + (r.dir == 0 ? "туда" : "обратно")
                                + ") на проверке, пассажиров "
                                + riders.size()
                                + ". Стоянка — не меньше "
                                + Math.round(cfg.borderMin)
                                + " с."
                        );
                        RailNpcs.guard(server.overworld(), line, r, riders, 2);
                    }

                    if (since >= 9.0 && GUARDS.add(key * 2L + 1L)) {
                        RailNpcs.guard(server.overworld(), line, r, riders, 3);
                    }

                    for (ServerPlayer p : riders) {
                        RailBorder.Check c = check(p, r);
                        if (since >= cfg.borderMin - 8.0 && c.stage < 2) {
                            docs(p, r, c);
                        }

                        if (since >= cfg.borderMin - 4.0 && c.stage >= 2 && c.stage < 4) {
                            customs(p, r, c, false, false);
                        }
                    }
                }
            }
        }

        GUARDS.removeIf(k -> !atBorder.contains(k / 2L));
        CHECKS.values().removeIf(cx -> !atBorder.contains(cx.run) && cx.stage >= 4);
    }

    static void walkerCheck(ServerPlayer p, RailRun run, int kind) {
        RailBorder.Check c = check(p, run);
        if (kind == 2 && c.stage == 0) {
            c.stage = 1;
            ModChat.send(p, RailNpcs.tag("Пограничник", "Ваши документы, пожалуйста."));
            BankService.sync(p, true, null, "BORDER");
        } else if (kind == 3 && c.stage == 2) {
            c.stage = 3;
            ModChat.send(p, RailNpcs.tag("Таможенник", "Таможенный контроль. Есть что задекларировать?"));
            BankService.sync(p, true, null, "BORDER");
        }
    }

    private static RailRun runOf(RailBorder.Check c) {
        RailLine l = RailService.line();
        return l == null ? null : l.runs.get(c.run);
    }

    public static String show(ServerPlayer p) {
        RailBorder.Check c = CHECKS.get(p.getUUID());
        RailRun run = c == null ? null : runOf(c);
        if (c != null && run != null && c.stage == 1) {
            docs(p, run, c);
            return null;
        } else {
            return "Сейчас документы не спрашивают.";
        }
    }

    public static String declare(ServerPlayer p, boolean declare) {
        RailBorder.Check c = CHECKS.get(p.getUUID());
        RailRun run = c == null ? null : runOf(c);
        return c != null && run != null && c.stage == 3 ? customs(p, run, c, declare, false) : "Таможенник к вам ещё не подошёл.";
    }

    private static void docs(ServerPlayer p, RailRun run, RailBorder.Check c) {
        RailConfig cfg = RailConfig.get();
        MinecraftServer s = p.level().getServer();
        Travel.Person tp = Travel.get(s).of(p.getUUID());
        c.stage = 2;
        // на шлагбауме список уже проверили
        if (com.mavmavcat.domkredit.law.President.is(p)) {
            Travel.stamp(p, run.dir == 0 ? 1 : 0);
            c.result = "Дипломатический паспорт. Проверка окончена, счастливого пути!";
            ModChat.send(p, RailNpcs.tag("Пограничник", com.mavmavcat.domkredit.law.Lines.pick(p, "pres.border")));
            return;
        }

        String law = c.road ? null : com.mavmavcat.domkredit.law.Abroad.check(p, run.dir == 0);
        if (law != null) {
            refuse(p, run, c, law);
            return;
        }

        if (run.dir == 0) {
            String why = Travel.canEnter(p);
            if (why != null) {
                refuse(p, run, c, why);
                return;
            }

            Travel.stamp(p, 1);
            boolean citizen = Eldaria.hasCitizenPassport(p);
            String basis = citizen
                ? "по паспорту гражданина"
                : Eldaria.resident(s, p.getUUID())
                ? "по виду на жительство"
                : Travel.visa(s, tp, 0) != null
                ? "по визе"
                : "по безвизу, осталось " + Math.max(0, cfg.visaFreeDays - Travel.daysAbroad(s, tp)) + " из " + cfg.visaFreeDays + " дней";
            c.result = "Въезд разрешён (" + basis + "). Штамп о въезде — в Дії.";
            ModChat.send(p, RailNpcs.tag("Пограничник", (citizen ? "Паспорт Эльдарии" : "Паспорт " + tp.passport) + ": въезд " + basis + ". Добро пожаловать в " + cfg.countryIn + "!"));
        } else if (!tp.abroad && !Eldaria.hasCitizenPassport(p)) {
            // уезжает, а въезда не было: перелетел, переплыл или проскочил
            c.result = Travel.sneaked(p);
            ModChat.send(p, RailNpcs.tag("Пограничник", c.result));
        } else {
            int over = Travel.overstay(p);
            if (over > cfg.overstayDeportDays) {
                Travel.deport(p);
                Travel.fine(p, cfg.overstayFineGold * over, "Прострочено перебування за кордоном на " + over + " дн.");
                c.result = "Нарушение срока пребывания на " + over + " дн.: депортация, запрет въезда на " + cfg.deportBanDays + " дней.";
            } else {
                Travel.stamp(p, 0);
                if (over > 0) {
                    Travel.fine(p, cfg.overstayFineGold * over, "Прострочено перебування за кордоном на " + over + " дн.");
                    Travel.record(p, "просрочка пребывания " + over + " дн. — штраф " + com.mavmavcat.domkredit.bank.Wallet.text(cfg.overstayFineGold * over * com.mavmavcat.domkredit.bank.Wallet.FINE) + "");
                    c.result = "Просрочка " + over + " дн.: штраф " + com.mavmavcat.domkredit.bank.Wallet.text(cfg.overstayFineGold * over * com.mavmavcat.domkredit.bank.Wallet.FINE) + " (в Дії). Штамп о выезде поставлен.";
                } else {
                    boolean paper = Eldaria.hasCitizenPassport(p) || Travel.passportOk(s, tp) && Travel.hasPassportItem(p, tp.passport);
                    c.result = paper ? "Штамп о выезде поставлен. Счастливого пути!" : "Паспорта при вас нет — личность сверил по Дії, выезд отметил в базе. Новый паспорт оформите в «Подорожах».";
                }
            }

            ModChat.send(p, RailNpcs.tag("Пограничник", c.result));
        }

        BankService.sync(p, false, null);
    }

    static int[] category(ItemStack st) {
        Item i = st.getItem();
        if (i == Items.RAW_IRON || i == Items.RAW_GOLD || i == Items.RAW_COPPER || i == Items.IRON_INGOT || i == Items.GOLD_INGOT || i == Items.COPPER_INGOT) {
            return new int[]{0, 1};
        } else if (i == Items.IRON_BLOCK
            || i == Items.GOLD_BLOCK
            || i == Items.COPPER_BLOCK
            || i == Items.RAW_IRON_BLOCK
            || i == Items.RAW_GOLD_BLOCK
            || i == Items.RAW_COPPER_BLOCK) {
            return new int[]{0, 9};
        } else if (i == Items.DIAMOND || i == Items.EMERALD) {
            return new int[]{1, 1};
        } else if (i == Items.DIAMOND_BLOCK || i == Items.EMERALD_BLOCK) {
            return new int[]{1, 9};
        } else {
            int note = com.mavmavcat.domkredit.bank.Wallet.noteValue(i);
            return i == ModItems.TALER ? new int[]{2, 1} : note > 0 ? new int[]{2, note} : new int[]{-1, 0};
        }
    }

    static double value(ItemStack st, double rate) {
        Item i = st.getItem();
        double v = i == Items.COPPER_INGOT || i == Items.RAW_COPPER
            ? 1.0
            : (
                i != Items.IRON_INGOT && i != Items.RAW_IRON
                    ? (
                        i != Items.GOLD_INGOT && i != Items.RAW_GOLD
                            ? (i == Items.DIAMOND ? 48.0 : (i == Items.EMERALD ? 96.0 : (i == ModItems.TALER ? rate : com.mavmavcat.domkredit.bank.Wallet.noteValue(i))))
                            : 16.0
                    )
                    : 5.0
            );
        if (v == 0.0) {
            Item base = i == Items.COPPER_BLOCK || i == Items.RAW_COPPER_BLOCK
                ? Items.COPPER_INGOT
                : (
                    i == Items.IRON_BLOCK || i == Items.RAW_IRON_BLOCK
                        ? Items.IRON_INGOT
                        : (
                            i != Items.GOLD_BLOCK && i != Items.RAW_GOLD_BLOCK
                                ? (i == Items.DIAMOND_BLOCK ? Items.DIAMOND : (i == Items.EMERALD_BLOCK ? Items.EMERALD : null))
                                : Items.GOLD_INGOT
                        )
                );
            v = base == null ? 0.0 : value(new ItemStack(base), rate) * 9.0;
        }

        return v;
    }

    static int[] limits(MinecraftServer s) {
        RailConfig c = RailConfig.get();
        double f = Country.get(s).customsFactor;
        return new int[]{(int)Math.round(c.limitOre * f), (int)Math.round(c.limitGems * f), (int)Math.round(c.limitCash * f)};
    }

    public static String limitsText(MinecraftServer s) {
        int[] l = limits(s);
        return "руда и слитки — " + l[0] + ", алмазы и изумруды — " + l[1] + ", наличные — " + l[2];
    }

    private static double[] inventory(ServerPlayer p, int[] lim, int[] have) {
        double rate = Country.get(p.level().getServer()).rate;
        double[] unitValue = new double[3];
        int banned = 0;
        Inventory inv = p.getInventory();
        RailConfig cfg = RailConfig.get();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty()) {
                if (cfg.customsBanned.contains(BuiltInRegistries.ITEM.getKey(st.getItem()).toString())) {
                    banned += st.getCount();
                } else {
                    int[] cat = category(st);
                    if (cat[0] >= 0) {
                        have[cat[0]] = have[cat[0]] + cat[1] * st.getCount();
                        unitValue[cat[0]] = Math.max(unitValue[cat[0]], value(st, rate) / cat[1]);
                    }
                }
            }
        }

        double excessValue = 0.0;

        for (int k = 0; k < 3; k++) {
            excessValue += Math.max(0, have[k] - lim[k]) * unitValue[k];
        }

        return new double[]{excessValue, banned};
    }

    private static int confiscate(ServerPlayer p, int[] lim) {
        int[] have = new int[3];
        Inventory inv = p.getInventory();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            int[] cat = category(inv.getItem(i));
            if (cat[0] >= 0) {
                have[cat[0]] = have[cat[0]] + cat[1] * inv.getItem(i).getCount();
            }
        }

        int taken = 0;

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            int[] cat = category(st);
            if (cat[0] >= 0) {
                while (!st.isEmpty() && have[cat[0]] > lim[cat[0]]) {
                    st.shrink(1);
                    have[cat[0]] = have[cat[0]] - cat[1];
                    taken += cat[1];
                }
            }
        }

        return taken;
    }

    private static String customs(ServerPlayer p, RailRun run, RailBorder.Check c, boolean declare, boolean forceSearch) {
        RailConfig cfg = RailConfig.get();
        MinecraftServer s = p.level().getServer();
        if (com.mavmavcat.domkredit.law.President.is(p)) {
            c.stage = 4;
            return "Дипломатический багаж досмотру не подлежит. Счастливого пути!";
        }

        int[] lim = limits(s);
        int[] have = new int[3];
        double[] inv = inventory(p, lim, have);
        double excess = inv[0];
        int banned = (int)inv[1];
        StringBuilder sb = new StringBuilder();
        if (banned > 0) {
            Inventory items = p.getInventory();

            for (int i = 0; i < items.getContainerSize(); i++) {
                if (cfg.customsBanned.contains(BuiltInRegistries.ITEM.getKey(items.getItem(i).getItem()).toString())) {
                    items.setItem(i, ItemStack.EMPTY);
                }
            }

            Travel.fine(p, cfg.customsFineGold, "Митниця вилучила заборонені речі.");
            Travel.Person tp = Travel.get(s).of(p.getUUID());
            tp.violations++;
            Travel.record(p, "изъято запрещённое (" + banned + " шт.), штраф " + com.mavmavcat.domkredit.bank.Wallet.text(cfg.customsFineGold * com.mavmavcat.domkredit.bank.Wallet.FINE) + "");
            sb.append("Изъято запрещённое (").append(banned).append(" шт.), штраф ").append(com.mavmavcat.domkredit.bank.Wallet.text(cfg.customsFineGold * com.mavmavcat.domkredit.bank.Wallet.FINE)).append(". ");
            if (tp.violations >= cfg.customsDeportAfter && run.dir == 0) {
                Travel.deport(p);
                c.customs = sb.toString();
                refuse(p, run, c, sb + "Повторные нарушения — депортация.");
                c.stage = 4;
                return null;
            }
        }

        if (excess > 0.0) {
            if (declare) {
                int duty = (int)Math.ceil(excess * cfg.dutyRate);
                String why = RailTickets.pay(p, duty, "таможенная пошлина");
                if (why != null) {
                    return "Пошлина " + com.mavmavcat.domkredit.bank.Wallet.text(p, duty) + ". " + why;
                }

                sb.append("Задекларировано сверх лимита, пошлина ").append(com.mavmavcat.domkredit.bank.Wallet.text(p, duty)).append(" уплачена. ");
            } else if (!forceSearch && !(p.getRandom().nextDouble() < cfg.inspectChance)) {
                sb.append("Досмотра не было. ");
            } else {
                int taken = confiscate(p, lim);
                Travel.fine(p, cfg.customsFineGold, "Митниця: незадеклароване понад ліміт.");
                Travel.Person tp = Travel.get(s).of(p.getUUID());
                tp.violations++;
                Travel.get(s).setDirty();
                Travel.record(p, "незадекларировано сверх лимита: конфисковано " + taken + ", штраф " + com.mavmavcat.domkredit.bank.Wallet.text(cfg.customsFineGold * com.mavmavcat.domkredit.bank.Wallet.FINE) + "");
                sb.append("Досмотр: незадекларированное сверх лимита — конфисковано ")
                    .append(taken)
                    .append(" ед., штраф ")
                    .append(com.mavmavcat.domkredit.bank.Wallet.text(cfg.customsFineGold * com.mavmavcat.domkredit.bank.Wallet.FINE))
                    .append(". ");
            }
        } else if (sb.isEmpty()) {
            sb.append("В пределах лимитов, проходите. ");
        }

        c.customs = sb.toString().trim();
        c.stage = 4;
        ModChat.send(p, RailNpcs.tag("Таможенник", c.customs));
        BankService.sync(p, false, null);
        return null;
    }

    private static void refuse(ServerPlayer p, RailRun run, RailBorder.Check c, String why) {
        Travel.stamp(p, 2);
        c.stage = 4;
        c.result = "Во въезде отказано. " + why;
        if (c.road) {
            ModChat.send(p, RailNpcs.tag("Пограничник", c.result + " Шлагбаум не открою — разворачивайтесь."));
            BankService.sync(p, false, null);
        } else {
            WAITING.put(p.getUUID(), p.level().getGameTime());
            Entity v = p.getVehicle();
            p.stopRiding();
            if (v instanceof RailStandEntity) {
                v.discard();
            }

            ModChat.send(p, RailNpcs.tag("Пограничник", c.result + " Ждите обратный поезд здесь, на платформе: когда он придёт, я провожу вас в вагон."));
            BankService.sync(p, false, null);
        }
    }

    public static boolean roadCheck(ServerPlayer p, boolean entering) {
        RailRun fake = new RailRun(970000 + Math.floorMod(p.getUUID().hashCode(), 9999), entering ? 0 : 1, 0L);
        RailBorder.Check c = new RailBorder.Check();
        c.run = RailLine.key(fake.dir, fake.id);
        c.dir = fake.dir;
        c.road = true;
        CHECKS.put(p.getUUID(), c);

        try {
            if (entering) {
                String why = Travel.canEnter(p);
                if (why != null) {
                    refuse(p, fake, c, why);
                    return false;
                }

                docs(p, fake, c);
            } else {
                docs(p, fake, c);
                if (c.result.startsWith("Нарушение срока")) {
                    return false;
                }
            }

            c.stage = 3;
            customs(p, fake, c, false, false);
            return !c.result.startsWith("Во въезде отказано");
        } finally {
            CHECKS.remove(p.getUUID());
        }
    }

    public static JsonObject json(ServerPlayer p) {
        MinecraftServer s = p.level().getServer();
        RailConfig cfg = RailConfig.get();
        JsonObject o = new JsonObject();
        RailBorder.Check c = CHECKS.get(p.getUUID());
        o.addProperty("stage", c == null ? 0 : c.stage);
        if (c == null) {
            return o;
        }

        Travel.Person tp = Travel.get(s).of(p.getUUID());
        o.addProperty("dir", c.dir);
        o.addProperty("country", cfg.country);
        o.addProperty("passport", tp.passport.isEmpty() ? "нет" : tp.passport + (Travel.hasPassportItem(p, tp.passport) ? "" : " (нет при себе!)"));
        long[] v = Travel.visa(s, tp, 0);
        Country co = Country.get(s);
        o.addProperty(
            "visa",
            v != null
                ? (v[0] == 1L ? "рабочая" : "туристическая") + " до дня " + (v[2] + 1L)
                : (co.visaFree ? "безвиз: использовано " + Travel.daysAbroad(s, tp) + " из " + cfg.visaFreeDays + " дн." : "нет (безвиз не действует)")
        );
        o.addProperty("ban", tp.banUntil >= Travel.today(s) ? "до дня " + (tp.banUntil + 1L) : "нет");
        o.addProperty("result", c.result);
        o.addProperty("customs", c.customs);
        int[] lim = limits(s);
        int[] have = new int[3];
        double[] inv = inventory(p, lim, have);
        JsonArray rows = new JsonArray();

        for (int k = 0; k < 3; k++) {
            JsonObject r = new JsonObject();
            r.addProperty("name", CATEGORY[k]);
            r.addProperty("have", have[k]);
            r.addProperty("limit", lim[k]);
            rows.add(r);
        }

        o.add("rows", rows);
        o.addProperty("duty", (int)Math.ceil(inv[0] * cfg.dutyRate));
        o.addProperty("banned", (int)inv[1]);
        return o;
    }

    public static void debugCheck(ServerPlayer p, RailRun run, boolean declare, boolean search) {
        RailBorder.Check c = check(p, run);
        if (c.stage < 2) {
            docs(p, run, c);
        }

        if (c.stage >= 2 && c.stage < 4) {
            customs(p, run, c, declare, search);
        }
    }

    public static String debugSearch(ServerPlayer p) {
        RailRun fake = new RailRun(990000 + Math.floorMod(p.getUUID().hashCode(), 9999), 0, 0L);
        RailBorder.Check c = check(p, fake);
        c.stage = 3;
        customs(p, fake, c, false, true);
        String res = c.customs;
        CHECKS.remove(p.getUUID());
        return res;
    }

    /** Снять с поезда на границе и отправить обратным поездом (как при отказе во въезде). */
    public static void turnBack(ServerPlayer p, String why) {
        WAITING.put(p.getUUID(), p.level().getGameTime());
        Entity v = p.getVehicle();
        p.stopRiding();
        if (v instanceof RailStandEntity) {
            v.discard();
        }

        ModChat.send(p, RailNpcs.tag("Пограничник", why));
    }

    public static boolean debugWaiting(ServerPlayer p) {
        return WAITING.containsKey(p.getUUID());
    }

    public static int stage(ServerPlayer p) {
        RailBorder.Check c = CHECKS.get(p.getUUID());
        return c == null ? 0 : c.stage;
    }

    public static String debugState(ServerPlayer p) {
        RailBorder.Check c = CHECKS.get(p.getUUID());
        return c == null ? "нет проверки" : "этап " + c.stage + ": " + c.result + " " + c.customs;
    }

    private static final class Check {
        long run;
        int dir;
        int stage;
        String result = "";
        String customs = "";
        boolean road;
    }
}

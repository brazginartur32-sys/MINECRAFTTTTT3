package com.mavmavcat.domkredit.rail;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Seizure;
import com.mavmavcat.domkredit.law.LawData;
import com.mavmavcat.domkredit.law.LawService;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class Travel extends SavedData {
    public static final Codec<Travel> CODEC = CompoundTag.CODEC.xmap(Travel::fromTag, Travel::toTag);
    public static final SavedDataType<Travel> TYPE = new SavedDataType<>("domkredit_travel", Travel::new, CODEC, null);
    public static final int TOURIST = 0;
    public static final int WORK = 1;
    public static final String[] VISA_NAME = new String[]{"туристична", "робоча"};
    public final Map<UUID, Travel.Person> people = new HashMap<>();

    public static Travel get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public Travel.Person of(UUID id) {
        return this.people.computeIfAbsent(id, k -> new Travel.Person());
    }

    static long now(MinecraftServer s) {
        return BankService.now(s);
    }

    static long today(MinecraftServer s) {
        return BankService.dayIndex(now(s));
    }

    private static void tell(ServerPlayer p, String text) {
        ModChat.send(p, Country.tag("Дія", text));
    }

    static ItemStack passportItem(ServerPlayer p, Travel.Person tp) {
        ItemStack st = new ItemStack(ModItems.PASSPORT);
        CompoundTag tag = new CompoundTag();
        tag.putString("passport", tp.passport);
        tag.putString("owner", p.getUUID().toString());
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        st.set(
            DataComponents.LORE,
            new ItemLore(
                List.of(
                    Component.literal("№ " + tp.passport),
                    Component.literal("Владелец: " + p.getGameProfile().name()),
                    Component.literal("Действителен до дня " + (tp.passportUntil + 1L))
                )
            )
        );
        return st;
    }

    public static boolean hasPassportItem(ServerPlayer p, String number) {
        Inventory inv = p.getInventory();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(ModItems.PASSPORT) && number.equals(st.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getStringOr("passport", ""))) {
                return true;
            }
        }

        return false;
    }

    public static boolean passportOk(MinecraftServer s, Travel.Person p) {
        return !p.passport.isEmpty() && now(s) >= p.passportReady && today(s) <= p.passportUntil;
    }

    public static long[] visa(MinecraftServer s, Travel.Person p, int type) {
        long d = today(s);

        for (long[] v : p.visas) {
            if (d >= v[1] && d <= v[2] && (v[0] == type || type == 0 && v[0] == 1L)) {
                return v;
            }
        }

        return null;
    }

    public static int daysAbroad(MinecraftServer s, Travel.Person p) {
        RailConfig c = RailConfig.get();
        long d = today(s);
        long from = d - c.visaFreeWindow + 1L;
        Set<Long> days = new HashSet<>();
        Long in = null;

        for (long[] st : p.stamps) {
            if (st[1] == 1L) {
                in = st[0];
            } else if ((st[1] == 0L || st[1] == 3L) && in != null) {
                for (long k = in; k <= st[0]; k++) {
                    days.add(k);
                }

                in = null;
            }
        }

        if (in != null && p.abroad) {
            for (long k = in; k <= d; k++) {
                days.add(k);
            }
        }

        days.removeIf(kx -> kx < from);
        return days.size();
    }

    public static long allowedUntil(MinecraftServer s, Travel.Person p) {
        RailConfig c = RailConfig.get();
        long d = today(s);
        long visaEnd = Long.MIN_VALUE;

        for (long[] v : p.visas) {
            if (v[1] <= d) {
                visaEnd = Math.max(visaEnd, v[2]);
            }
        }

        if (visaEnd >= d) {
            return visaEnd;
        }

        Country co = Country.get(s);
        long normal = co.visaFree ? Math.max(visaEnd, d + (c.visaFreeDays - daysAbroad(s, p))) : Math.max(visaEnd, co.graceUntil >= 0L ? co.graceUntil : d);
        return Math.max(normal, residentUntil(s, p));
    }

    /** ВНЖ и гражданство Эльдарии: до какого дня можно находиться там без визы (граждане — бессрочно). */
    private static long residentUntil(MinecraftServer s, Travel.Person tp) {
        for (Entry<UUID, Travel.Person> e : get(s).people.entrySet()) {
            if (e.getValue() == tp) {
                Eldaria.Person ep = Eldaria.get(s).people.get(e.getKey());
                if (ep == null) {
                    return Long.MIN_VALUE;
                }

                return ep.citizen ? Long.MAX_VALUE / 4L : ep.residentUntil;
            }
        }

        return Long.MIN_VALUE;
    }

    public static String canEnter(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Travel.Person p = get(s).of(pl.getUUID());
        RailConfig c = RailConfig.get();
        if (com.mavmavcat.domkredit.law.President.is(pl) || Eldaria.hasCitizenPassport(pl)) {
            // президента пускают и без бумаг; гражданин Эльдарии въезжает по своему паспорту — без визы и без срока
            return null;
        } else if (p.banUntil >= today(s)) {
            return "Вам запрещён въезд до дня " + (p.banUntil + 1L) + " (депортация).";
        } else if (!passportOk(s, p)) {
            return p.passport.isEmpty()
                ? "Нет загранпаспорта (оформляется в Дії → Подорожі)."
                : (now(s) < p.passportReady ? "Загранпаспорт ещё не готов." : "Загранпаспорт просрочен.");
        } else if (!hasPassportItem(pl, p.passport)) {
            return "Загранпаспорта нет при себе (его нужно иметь в инвентаре; потеряли — переоформите в Дії).";
        } else if (visa(s, p, 0) != null || Eldaria.resident(s, pl.getUUID())) {
            return null;
        } else {
            Country co = Country.get(s);
            if (!co.visaFree) {
                return "Для въезда нужна виза: безвизовый режим не действует.";
            } else {
                return daysAbroad(s, p) >= c.visaFreeDays
                    ? "Безвиз исчерпан: вы уже были там " + c.visaFreeDays + " дней из " + c.visaFreeWindow + ". Нужна виза."
                    : null;
            }
        }
    }

    /** Дипломатический статус: ни запрета, ни «лишних» дней, ни штрафов с границы за него не бывает. */
    public static void clean(MinecraftServer s, UUID who) {
        Travel t = get(s);
        Travel.Person p = t.of(who);
        boolean ban = p.banUntil >= today(s);
        p.banUntil = -1L;
        p.sneak = 0;
        p.illegalWork = 0;
        if (p.abroad) {
            // дни, прожитые там по должности, в счёт безвиза не идут
            p.stamps.clear();
            p.stamps.add(new long[]{today(s), 1});
        } else if (ban) {
            p.stamps.clear();
        }

        com.mavmavcat.domkredit.bank.BankData.get(s).clearFines(who, com.mavmavcat.domkredit.diia.Fines.BORDER, com.mavmavcat.domkredit.bank.BankData.Fine.CANCELLED);
        t.setDirty();
    }

    public static int overstay(ServerPlayer pl) {
        if (com.mavmavcat.domkredit.law.President.is(pl)) {
            return 0;
        }

        MinecraftServer s = pl.level().getServer();
        Travel.Person p = get(s).of(pl.getUUID());
        return (int)Math.max(0L, today(s) - allowedUntil(s, p));
    }

    public static String canWork(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Travel.Person p = get(s).of(pl.getUUID());
        return com.mavmavcat.domkredit.law.President.is(pl) || visa(s, p, 1) != null || Eldaria.resident(s, pl.getUUID()) ? null : "Нужна рабочая виза, ВНЖ или гражданство (Дія → Подорожі, «Эльдария» в телефоне).";
    }

    public static void stamp(ServerPlayer pl, int kind) {
        MinecraftServer s = pl.level().getServer();
        Travel t = get(s);
        Travel.Person p = t.of(pl.getUUID());
        p.stamps.add(new long[]{today(s), kind});

        while (p.stamps.size() > 40) {
            p.stamps.remove(0);
        }

        p.abroad = kind == 1;
        p.sneak = 0;
        t.setDirty();
    }

    /** Выезжает, а штампа о въезде нет: что скажет пограничник и чем это кончится. */
    static String sneaked(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Travel.Person p = get(s).of(pl.getUUID());
        RailConfig c = RailConfig.get();
        boolean war = (p.sneak & 2) != 0;
        boolean paper = passportOk(s, p) && hasPassportItem(pl, p.passport);
        String head = (paper ? "Листаю паспорт " + p.passport + "… Штампа о въезде нет. " : "Загранпаспорта при вас нет, штампа о въезде — тоже. ")
            + (war ? "А граница в те дни была закрыта. Перелетели, что ли? " : "Как вы сюда попали — по воздуху? ");
        if (pl.isCreative()) {
            stamp(pl, 0);
            return head + "Ладно, летающих я ещё не оформлял. На первый раз — предупреждение, штамп о выезде поставлен.";
        }

        int gold = c.overstayFineGold * (war ? 5 : 3);
        boolean own = Eldaria.resident(s, pl.getUUID());
        int ban = own ? 0 : war ? c.deportBanDays : Math.max(1, c.deportBanDays / 2);
        fine(pl, gold, "Незаконний перетин кордону" + (war ? " під час війни" : "") + " (ст. 332).");
        p.violations++;
        if (ban > 0) {
            p.banUntil = Math.max(p.banUntil, today(s) + ban);
        }

        record(pl, "незаконный въезд" + (war ? " во время войны" : "") + ", штраф" + (ban > 0 ? ", запрет въезда на " + ban + " дн." : ""));
        stamp(pl, 0);
        return head + "Протокол по ст. 332: штраф " + com.mavmavcat.domkredit.bank.Wallet.text(pl, gold * com.mavmavcat.domkredit.bank.Wallet.FINE) + " (в Дії)" + (ban > 0 ? ", въезд закрыт на " + ban + " дн." : ".") + " Домой пропускаю.";
    }

    public static void record(ServerPlayer pl, String what) {
        MinecraftServer s = pl.level().getServer();
        Travel t = get(s);
        Travel.Person p = t.of(pl.getUUID());
        p.records.add("День " + (today(s) + 1L) + ": " + what);

        while (p.records.size() > 20) {
            p.records.remove(0);
        }

        t.setDirty();
    }

    public static void deport(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Travel t = get(s);
        Travel.Person p = t.of(pl.getUUID());
        p.violations++;
        p.banUntil = today(s) + RailConfig.get().deportBanDays;
        record(pl, "депортация, запрет въезда до дня " + (p.banUntil + 1L));
        stamp(pl, 3);
    }

    static void fine(ServerPlayer p, int gold, String why) {
        if (gold > 0) {
            com.mavmavcat.domkredit.diia.Fines.give(p, gold * com.mavmavcat.domkredit.bank.Wallet.FINE, com.mavmavcat.domkredit.diia.Fines.BORDER, why);
        }
    }

    /** Эвакуация: домой, к вокзалу, с обычным штампом о выезде. */
    public static void home(ServerPlayer pl) {
        stamp(pl, 0);
        Vec3 to = homeStop();
        if (to != null) {
            com.mavmavcat.domkredit.law.Abroad.met(pl);
            pl.teleportTo(to.x, to.y, to.z);
        }
    }

    public static void detain(ServerPlayer pl, String why, int fineGold) {
        if (com.mavmavcat.domkredit.law.President.is(pl)) {
            // задержать президента соседней страны не решится ни один вахмистр
            clean(pl.level().getServer(), pl.getUUID());
            return;
        }

        RailConfig c = RailConfig.get();
        fine(pl, fineGold, "Затримання за кордоном: " + why + ".");
        deport(pl);
        RailLine l = RailService.line();
        Runnable told = () -> ModChat.send(
            pl,
            Country.tag(
                "Полиция " + c.countryOf,
                "Вы задержаны: "
                    + why
                    + ". Депортация: вас доставили электричкой на «"
                    + (l == null ? "наш вокзал" : l.route.stops[0].name())
                    + "». Штраф "
                    + com.mavmavcat.domkredit.bank.Wallet.text(fineGold * com.mavmavcat.domkredit.bank.Wallet.FINE)
                    + " — в Дії, въезд запрещён на "
                    + c.deportBanDays
                    + " дн."
            )
        );
        expel(pl, told);
    }

    /** Платформа своего вокзала: сюда привозят высланных и выданных. null — железной дороги нет. */
    public static Vec3 homeStop() {
        RailLine l = RailService.line();
        if (l == null) {
            return null;
        }

        RailRoute.Stop home = l.route.stops[0];
        double[] a = l.route.at(home.s());
        double[] f = l.route.dir(home.s());
        return new Vec3(a[0] - f[1] * 7.0, RailBuilder.platSurface(a[1]) + 0.05, a[2] + f[0] * 7.0);
    }

    /** Отвезти на свой вокзал: под конвоем и в наручниках, а если сцену показать негде — сразу. */
    private static void expel(ServerPlayer pl, Runnable told) {
        Vec3 to = homeStop();
        if (to == null) {
            told.run();
            return;
        }

        if (com.mavmavcat.domkredit.law.Stops.deport(pl, to, told)) {
            return;
        }

        if (pl.isPassenger()) {
            pl.stopRiding();
        }

        pl.teleportTo(to.x, to.y, to.z);
        told.run();
    }

    public static void illegalWork(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        RailConfig c = RailConfig.get();
        if (canWork(pl) != null && !(pl.getRandom().nextDouble() >= c.illegalWorkCheck)) {
            Travel t = get(s);
            Travel.Person p = t.of(pl.getUUID());
            p.illegalWork++;
            t.setDirty();
            if (p.illegalWork >= 2) {
                detain(pl, "повторная работа без рабочей визы", c.illegalWorkFineGold * 2);
            } else {
                p.violations++;
                fine(pl, c.illegalWorkFineGold, "Робота в Штайнбурзі без робочої візи.");
                record(pl, "работа без рабочей визы — штраф " + com.mavmavcat.domkredit.bank.Wallet.text(c.illegalWorkFineGold * com.mavmavcat.domkredit.bank.Wallet.FINE) + "");
                ModChat.send(
                    pl,
                    Country.tag(
                        "Инспекция труда " + c.countryOf,
                        "Проверка: вы работаете без рабочей визы. Штраф " + com.mavmavcat.domkredit.bank.Wallet.text(c.illegalWorkFineGold * com.mavmavcat.domkredit.bank.Wallet.FINE) + " (в Дії). Повторно — депортация."
                    )
                );
            }
        }
    }

    public static String applyPassport(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Travel t = get(s);
        Travel.Person p = t.of(pl.getUUID());
        RailConfig c = RailConfig.get();
        int fines = BankData.get(s).fines(pl.getUUID());
        if (fines > 0) {
            return "Спершу сплатіть штрафи (" + com.mavmavcat.domkredit.bank.Wallet.text(pl, fines) + ").";
        }

        if (LawService.wanted(pl)) {
            return "Ви в розшуку — паспорт не видадуть.";
        }

        boolean lost = passportOk(s, p) && !hasPassportItem(pl, p.passport);
        if (passportOk(s, p) && !lost && p.passportUntil - today(s) > c.passportRenewDays) {
            return "Паспорт уже є і ще дійсний.";
        }

        if (!p.passport.isEmpty() && now(s) < p.passportReady) {
            return "Паспорт уже готується.";
        }

        String why = RailTickets.pay(pl, c.passportFee, "паспорт");
        if (why != null) {
            return why;
        }

        p.passport = String.format("FX %06d", Math.floorMod(pl.getUUID().hashCode() * 31 + (int)now(s), 1000000));
        p.passportReady = now(s) + c.passportHours * 1000L;
        p.passportUntil = today(s) + c.passportDays;
        p.issued = false;
        t.setDirty();
        tell(pl, (lost ? "Старий паспорт анульовано. " : "") + "Заяву на закордонний паспорт прийнято. Буде готовий через " + c.passportHours + " год.");
        return "Паспорт готується: " + c.passportHours + " год.";
    }

    public static String applyJob(ServerPlayer pl, int job) {
        MinecraftServer s = pl.level().getServer();
        Travel t = get(s);
        Travel.Person p = t.of(pl.getUUID());
        RailConfig c = RailConfig.get();
        if (job < 0 || job >= c.vacancies.length) {
            return "Немає такої вакансії.";
        }

        if (p.jobApplied >= 0) {
            return "Ви вже відгукнулися — чекайте відповіді.";
        }

        if (p.inviteUntil >= today(s)) {
            return "Запрошення вже є.";
        }

        p.jobApplied = job;
        p.jobDecide = now(s) + c.inviteHours * 1000L;
        t.setDirty();
        tell(pl, "Відгук на вакансію «" + c.vacancies[job] + "» надіслано. Роботодавець відповість за " + c.inviteHours + " год.");
        return "Відгук надіслано.";
    }

    public static String applyVisa(ServerPlayer pl, int type) {
        MinecraftServer s = pl.level().getServer();
        Travel t = get(s);
        Travel.Person p = t.of(pl.getUUID());
        RailConfig c = RailConfig.get();
        if (type != 0 && type != 1) {
            return "Немає такої візи.";
        }

        if (!passportOk(s, p)) {
            return "Спершу потрібен закордонний паспорт.";
        }

        if (p.applyType >= 0) {
            return "Заява на візу вже на розгляді.";
        }

        if (p.banUntil >= today(s)) {
            return "Заборона в'їзду до дня " + (p.banUntil + 1L) + " — подати не можна.";
        }

        if (p.reapplyDay > today(s)) {
            return "Після відмови подати знову можна з дня " + (p.reapplyDay + 1L) + ".";
        }

        if (type == 1 && p.inviteUntil < today(s)) {
            return "Для робочої візи потрібне запрошення роботодавця: відгукніться на вакансію.";
        }

        String why = RailTickets.pay(pl, type == 1 ? c.workVisaFee : c.touristVisaFee, "виза");
        if (why != null) {
            return why;
        }

        p.applyType = type;
        p.applyDecide = now(s) + c.visaHours * 1000L;
        t.setDirty();
        tell(pl, "Заяву на " + VISA_NAME[type] + " візу подано. Рішення консульства — через " + c.visaHours + " год.");
        return "Заяву подано.";
    }

    static int wealth(ServerPlayer pl) {
        Country co = Country.get(pl.level().getServer());
        // деньги на карте и в талерах — тоже средства
        com.mavmavcat.domkredit.bank.Wallet.Account acc = com.mavmavcat.domkredit.bank.Wallet.of(pl);
        int sum = acc.kredo + (int)(acc.taler * co.rate);
        Inventory inv = pl.getInventory();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            sum = (int)(sum + RailBorder.value(st, co.rate) * st.getCount());
        }

        return sum;
    }

    static double approval(ServerPlayer pl, Travel.Person p, int type, String[] worst) {
        MinecraftServer s = pl.level().getServer();
        RailConfig c = RailConfig.get();
        BankData bank = BankData.get(s);
        Country co = Country.get(s);
        double chance = type == 1 ? c.workVisaApproval : c.touristVisaApproval;
        double low = 0.0;
        String why = "";
        int credit = Seizure.score(bank, pl.getUUID());
        double k = credit < 60 ? -(60 - credit) / 100.0 * 0.6 : 0.03;
        chance += k;
        if (k < low) {
            low = k;
            why = "плохая кредитная история (" + credit + "/100)";
        }

        boolean job = p.inviteUntil >= today(s);

        for (BankData.Work w : bank.work) {
            job |= w.owner.equals(pl.getUUID()) && w.active;
        }

        k = job ? 0.08 : -0.05;
        chance += k;
        if (k < low) {
            low = k;
            why = "нет работы";
        }

        boolean house = !bank.housesOf(pl.getUUID()).isEmpty() || co.owners.containsValue(pl.getUUID());
        k = house ? 0.07 : -0.03;
        chance += k;
        if (k < low) {
            low = k;
            why = "нет своего жилья";
        }

        int money = wealth(pl);
        k = money < c.visaMinWealth ? -0.15 : (money >= c.visaMinWealth * 3 ? 0.05 : 0.0);
        chance += k;
        if (k < low) {
            low = k;
            why = "мало средств (" + com.mavmavcat.domkredit.bank.Wallet.text(pl, money) + " при нужных " + com.mavmavcat.domkredit.bank.Wallet.text(pl, c.visaMinWealth) + ")";
        }

        if (com.mavmavcat.domkredit.law.Convict.active(pl)) {
            chance -= 0.3;
            if (-0.3 < low) {
                low = -0.3;
                why = "судимость не погашена";
            }
        }

        if (bank.fines(pl.getUUID()) > 0) {
            chance -= 0.25;
            if (-0.25 < low) {
                low = -0.25;
                why = "неоплаченные штрафы";
            }
        }

        LawData.Record rec = LawData.get(s).records.get(pl.getUUID());
        if (rec != null && rec.arrests > 0) {
            k = -0.1 * Math.min(2, rec.arrests);
            chance += k;
            if (k < low) {
                low = k;
                why = "судимость";
            }
        }

        if (p.violations > 0) {
            k = -0.2 * p.violations;
            chance += k;
            if (k < low) {
                low = k;
                why = "нарушения визового режима";
            }
        }

        boolean deported = p.stamps.stream().anyMatch(st -> st[1] == 3L);
        if (deported) {
            chance -= 0.35;
            if (-0.35 < low) {
                low = -0.35;
                why = "депортация в прошлом";
            }
        }

        k = (co.relations - 50) / 200.0;
        chance += k;
        if (k < low) {
            why = "плохие отношения между странами";
        }

        worst[0] = why.isEmpty() ? "решение консульства" : why;
        return Math.max(0.03, Math.min(0.98, chance));
    }

    public static void tick(MinecraftServer s) {
        if (s.getTickCount() % 40 == 0) {
            Travel t = get(s);
            long now = now(s);
            RailConfig c = RailConfig.get();

            for (Entry<UUID, Travel.Person> e : t.people.entrySet()) {
                Travel.Person p = e.getValue();
                ServerPlayer pl = s.getPlayerList().getPlayer(e.getKey());
                if (pl != null) {
                    if (!p.passport.isEmpty() && !p.issued && now >= p.passportReady) {
                        p.issued = true;
                        BankService.give(pl, passportItem(pl, p));
                        tell(pl, "Закордонний паспорт " + p.passport + " готовий і виданий вам — тримайте його при собі на кордоні.");
                        t.setDirty();
                    }

                    if (p.jobApplied >= 0 && now >= p.jobDecide) {
                        Random rng = new Random(e.getKey().getMostSignificantBits() ^ p.jobDecide);
                        if (rng.nextDouble() < c.inviteChance) {
                            p.inviteUntil = today(s) + c.inviteDays;
                            p.inviteJob = p.jobApplied;
                            tell(
                                pl,
                                "Роботодавець запрошує вас: «"
                                    + c.vacancies[p.jobApplied]
                                    + "». Запрошення дійсне "
                                    + c.inviteDays
                                    + " дн. — подайте на робочу візу."
                            );
                        } else {
                            tell(pl, "Роботодавець відмовив за вакансією «" + c.vacancies[p.jobApplied] + "». Спробуйте іншу.");
                        }

                        p.jobApplied = -1;
                        t.setDirty();
                    }

                    if (p.applyType >= 0 && now >= p.applyDecide) {
                        String[] worst = new String[1];
                        double chance = approval(pl, p, p.applyType, worst);
                        Random rng = new Random(e.getKey().getLeastSignificantBits() ^ p.applyDecide);
                        int type = p.applyType;
                        p.applyType = -1;
                        if (rng.nextDouble() < chance) {
                            long d = today(s);
                            long days = type == 1 ? c.workVisaDays : c.touristVisaDays;
                            p.visas.add(new long[]{type, d, d + days - 1L, 100000 + Math.floorMod(rng.nextInt(), 900000)});
                            p.refusal = "";
                            tell(pl, "Візу видано: " + VISA_NAME[type] + ", на " + days + " днів.");
                        } else {
                            p.refusal = worst[0];
                            p.reapplyDay = today(s) + c.visaReapplyDays;
                            tell(pl, "Консульство відмовило у візі. Причина: " + worst[0] + ". Подати знову можна з дня " + (p.reapplyDay + 1L) + ".");
                        }

                        t.setDirty();
                    }

                    if (!police(pl)) {
                        whereabouts(pl, p);
                    }
                }
            }
        }
    }

    /** Сколько проверок подряд штамп не сходится с тем, где человек на самом деле. */
    private static final java.util.Map<UUID, Integer> ASTRAY = new java.util.HashMap<>();

    /**
     * Штампы и настоящее место должны сходиться. Погиб в Штайнбурге и очнулся дома — выезд отмечается сам, а то через
     * положенный срок прямо дома арестовали бы «за просрочку», а у границы утащили на чужую сторону. Очнулся в своём доме в
     * Штайнбурге (или обошёл КПП лесом) — въезд отмечается, если на него есть право, иначе везут домой.
     */
    private static void whereabouts(ServerPlayer pl, Travel.Person p) {
        if (com.mavmavcat.domkredit.law.President.is(pl)) {
            // дипломатический паспорт: штампы ставит протокол, а не пограничник
            boolean there = pl.level() == pl.level().getServer().overworld() && Country.foreignAt(pl.getX(), pl.getZ());
            ASTRAY.remove(pl.getUUID());
            if (p.abroad != there && !pl.isPassenger() && (there ? CityLife.inCity(pl) : true)) {
                p.sneak = 0;
                stamp(pl, there ? 1 : 0);
            }

            return;
        }

        UUID id = pl.getUUID();
        RailLine l = RailService.line();
        boolean shut = com.mavmavcat.domkredit.war.WarService.closed(pl.level().getServer());
        if (l != null && !p.abroad && !pl.isSpectator() && pl.isAlive() && !pl.isPassenger() && !LawService.jailed(pl) && CityLife.inCity(pl)) {
            // оказался в чужой стране без штампа: на выезде это увидят
            int bits = shut ? 3 : 1;
            if ((p.sneak & bits) != bits) {
                p.sneak |= bits;
                get(pl.level().getServer()).setDirty();
                tell(pl, "Штампа про в'їзд до " + RailConfig.get().city("а") + " немає" + (shut ? ", а кордон закрито" : "") + ". На виїзді прикордонники про це спитають.");
            }
        }

        if (l == null || pl.isSpectator() || pl.isCreative() || !pl.isAlive() || pl.isPassenger() || LawService.jailed(pl)) {
            ASTRAY.remove(id);
            return;
        }

        boolean foreign = pl.level() == pl.level().getServer().overworld() && Country.foreignAt(pl.getX(), pl.getZ());
        boolean astray = p.abroad ? !foreign : CityLife.inCity(pl);
        if (astray && p.abroad && pl.level() == pl.level().getServer().overworld()) {
            // у самой границы за этим следит погранзастава
            double b = RailRoad.barrierS(l.route);
            double[] c = l.route.at(b);
            astray = Math.hypot(c[0] - pl.getX(), c[2] - pl.getZ()) > 200.0;
        }

        if (!astray) {
            ASTRAY.remove(id);
        } else if (ASTRAY.merge(id, 1, Integer::sum) >= 4) {
            ASTRAY.remove(id);
            if (p.abroad) {
                stamp(pl, 0);
                tell(pl, "Ви вже вдома — штамп про виїзд поставлено автоматично.");
            } else if (shut || canEnter(pl) == null && !Eldaria.resident(pl.level().getServer(), id) && Eldaria.houseOf(pl) == null) {
                // дома здесь нет, а штамп задним числом не ставят: разберутся на границе
                ASTRAY.remove(id);
            } else if (canEnter(pl) == null) {
                stamp(pl, 1);
                tell(pl, "Ви в " + RailConfig.get().city("у") + " — штамп про в'їзд поставлено автоматично.");
            } else {
                String why = canEnter(pl);
                expel(pl, () -> ModChat.send(
                    pl,
                    Country.tag("Полиция " + RailConfig.get().countryOf, "У вас нет штампа о въезде: " + why + " Вас отвезли на вокзал «" + l.route.stops[0].name() + "».")
                ));
            }
        }
    }

    public static boolean police(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Travel.Person p = get(s).of(pl.getUUID());
        RailConfig c = RailConfig.get();
        if (com.mavmavcat.domkredit.law.President.is(pl)) {
            if (p.banUntil >= today(s) || p.sneak != 0) {
                clean(s, pl.getUUID());
            }

            return false;
        }

        if (p.abroad && LawService.jailed(pl)) {
            // под стражей он уже на своей земле: штамп о выезде ставят сами, за «просрочку» из камеры не вывозят
            if (!Country.away(pl)) {
                stamp(pl, 0);
            }

            return false;
        }

        if (com.mavmavcat.domkredit.law.Custody.busy(pl)) {
            // его уже кто-то держит: одно задержание за раз
            return false;
        }

        int over = overstay(pl);
        if (p.abroad && over > c.overstayDeportDays) {
            detain(pl, "нарушение срока пребывания на " + over + " дн.", c.overstayFineGold * over);
            return true;
        } else {
            return false;
        }
    }

    /** Проверка: приехал столько дней назад. */
    public static void debugOver(ServerPlayer pl, int days) {
        MinecraftServer s = pl.level().getServer();
        Travel.Person p = get(s).of(pl.getUUID());
        p.stamps.clear();
        p.stamps.add(new long[]{today(s) - days, 1});
        p.abroad = true;
        get(s).setDirty();
    }

    public static String debugStay(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Travel.Person p = get(s).of(pl.getUUID());
        return "там "
            + p.abroad
            + ", дней "
            + daysAbroad(s, p)
            + ", сегодня "
            + today(s)
            + ", можно до "
            + allowedUntil(s, p)
            + ", просрочка "
            + overstay(pl)
            + ", безвиз "
            + Country.get(s).visaFree
            + ", штампов "
            + p.stamps.size();
    }

    static void daily(MinecraftServer s) {
        Travel t = get(s);
        RailConfig c = RailConfig.get();
        long d = today(s);

        for (Entry<UUID, Travel.Person> e : t.people.entrySet()) {
            Travel.Person p = e.getValue();
            ServerPlayer pl = s.getPlayerList().getPlayer(e.getKey());
            if (pl != null && p.abroad && p.warned != d) {
                long left = allowedUntil(s, p) - d;
                if (left >= 0L && left <= c.warnDays) {
                    p.warned = d;
                    tell(
                        pl,
                        left == 0L
                            ? "Сьогодні останній дозволений день перебування — виїжджайте, інакше штраф."
                            : "До кінця дозволеного перебування: " + left + " дн. Плануйте виїзд."
                    );
                    t.setDirty();
                }
            }
        }
    }

    public static JsonObject json(ServerPlayer pl) {
        MinecraftServer s = pl.level().getServer();
        Travel.Person p = get(s).of(pl.getUUID());
        RailConfig c = RailConfig.get();
        Country co = Country.get(s);
        long now = now(s);
        long d = today(s);
        JsonObject o = new JsonObject();
        o.addProperty("country", c.country);
        o.addProperty("passport", p.passport);
        o.addProperty("passportLeft", Math.max(0L, p.passportReady - now));
        o.addProperty("passportUntil", p.passportUntil + 1L);
        o.addProperty("passportOk", passportOk(s, p));
        o.addProperty("passportLost", passportOk(s, p) && p.issued && !hasPassportItem(pl, p.passport));
        o.addProperty("passportFee", c.passportFee);
        o.addProperty("passportHours", c.passportHours);
        o.addProperty("visaFree", co.visaFree);
        o.addProperty("freeDays", c.visaFreeDays);
        o.addProperty("window", c.visaFreeWindow);
        o.addProperty("used", daysAbroad(s, p));
        o.addProperty("abroad", p.abroad);
        o.addProperty("left", p.abroad ? allowedUntil(s, p) - d : -1L);
        o.addProperty("grace", co.visaFree ? -1L : co.graceUntil + 1L);
        o.addProperty("relations", co.relations);
        o.addProperty("touristFee", c.touristVisaFee);
        o.addProperty("workFee", c.workVisaFee);
        o.addProperty("touristDays", c.touristVisaDays);
        o.addProperty("workDays", c.workVisaDays);
        o.addProperty("applyType", p.applyType);
        o.addProperty("applyLeft", Math.max(0L, p.applyDecide - now));
        o.addProperty("refusal", p.refusal);
        o.addProperty("reapply", p.reapplyDay > d ? p.reapplyDay + 1L : -1L);
        o.addProperty("banUntil", p.banUntil >= d ? p.banUntil + 1L : -1L);
        o.addProperty(
            "invite", p.inviteUntil >= d ? c.vacancies[Math.floorMod(p.inviteJob, c.vacancies.length)] + " (до дня " + (p.inviteUntil + 1L) + ")" : ""
        );
        o.addProperty("jobApplied", p.jobApplied);
        o.addProperty("jobLeft", Math.max(0L, p.jobDecide - now));
        JsonArray vac = new JsonArray();

        for (String v : c.vacancies) {
            vac.add(v);
        }

        o.add("vacancies", vac);
        o.addProperty("today", d + 1L);
        JsonArray visas = new JsonArray();

        for (long[] v : p.visas) {
            if (v[2] >= d - 10L) {
                JsonObject j = new JsonObject();
                j.addProperty("type", v[0]);
                j.addProperty("from", v[1] + 1L);
                j.addProperty("to", v[2] + 1L);
                j.addProperty("number", v[3]);
                j.addProperty("active", d >= v[1] && d <= v[2]);
                visas.add(j);
            }
        }

        o.add("visas", visas);
        JsonArray stamps = new JsonArray();

        for (int i = p.stamps.size() - 1; i >= 0 && stamps.size() < 8; i--) {
            JsonObject j = new JsonObject();
            j.addProperty("day", p.stamps.get(i)[0] + 1L);
            j.addProperty("kind", p.stamps.get(i)[1]);
            stamps.add(j);
        }

        o.add("stamps", stamps);
        JsonArray rec = new JsonArray();

        for (int i = p.records.size() - 1; i >= 0 && rec.size() < 6; i--) {
            rec.add(p.records.get(i));
        }

        o.add("records", rec);
        return o;
    }

    static Travel fromTag(CompoundTag tag) {
        Travel t = new Travel();
        CompoundTag ppl = tag.getCompoundOrEmpty("people");

        for (String k : ppl.keySet()) {
            CompoundTag c = ppl.getCompoundOrEmpty(k);
            Travel.Person p = new Travel.Person();
            p.passport = c.getStringOr("passport", "");
            p.passportReady = c.getLongOr("ready", 0L);
            p.passportUntil = c.getLongOr("until", 0L);
            p.issued = c.getBooleanOr("issued", true);
            p.applyType = c.getIntOr("applyType", -1);
            p.applyDecide = c.getLongOr("applyDecide", 0L);
            p.refusal = c.getStringOr("refusal", "");
            p.reapplyDay = c.getLongOr("reapply", -1L);
            p.jobApplied = c.getIntOr("jobApplied", -1);
            p.jobDecide = c.getLongOr("jobDecide", 0L);
            p.inviteUntil = c.getLongOr("invite", -1L);
            p.inviteJob = c.getIntOr("inviteJob", -1);
            p.banUntil = c.getLongOr("ban", -1L);
            p.violations = c.getIntOr("violations", 0);
            p.illegalWork = c.getIntOr("illegalWork", 0);
            p.abroad = c.getBooleanOr("abroad", false);
            p.warned = c.getLongOr("warned", -1L);
            p.sneak = c.getIntOr("sneak", 0);

            for (Tag e : c.getListOrEmpty("visas")) {
                if (e instanceof CompoundTag v) {
                    p.visas.add(new long[]{v.getLongOr("t", 0L), v.getLongOr("f", 0L), v.getLongOr("u", 0L), v.getLongOr("n", 0L)});
                }
            }

            for (Tag e : c.getListOrEmpty("stamps")) {
                if (e instanceof CompoundTag v) {
                    p.stamps.add(new long[]{v.getLongOr("d", 0L), v.getLongOr("k", 0L)});
                }
            }

            for (Tag e : c.getListOrEmpty("records")) {
                e.asString().ifPresent(p.records::add);
            }

            try {
                t.people.put(UUID.fromString(k), p);
            } catch (IllegalArgumentException var10) {
            }
        }

        return t;
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        CompoundTag ppl = new CompoundTag();

        for (Entry<UUID, Travel.Person> e : this.people.entrySet()) {
            Travel.Person p = e.getValue();
            CompoundTag c = new CompoundTag();
            c.putString("passport", p.passport);
            c.putLong("ready", p.passportReady);
            c.putLong("until", p.passportUntil);
            c.putBoolean("issued", p.issued);
            c.putInt("applyType", p.applyType);
            c.putLong("applyDecide", p.applyDecide);
            c.putString("refusal", p.refusal);
            c.putLong("reapply", p.reapplyDay);
            c.putInt("jobApplied", p.jobApplied);
            c.putLong("jobDecide", p.jobDecide);
            c.putLong("invite", p.inviteUntil);
            c.putInt("inviteJob", p.inviteJob);
            c.putLong("ban", p.banUntil);
            c.putInt("violations", p.violations);
            c.putInt("illegalWork", p.illegalWork);
            c.putBoolean("abroad", p.abroad);
            c.putLong("warned", p.warned);
            c.putInt("sneak", p.sneak);
            ListTag visas = new ListTag();

            for (long[] v : p.visas) {
                CompoundTag j = new CompoundTag();
                j.putLong("t", v[0]);
                j.putLong("f", v[1]);
                j.putLong("u", v[2]);
                j.putLong("n", v[3]);
                visas.add(j);
            }

            c.put("visas", visas);
            ListTag stamps = new ListTag();

            for (long[] st : p.stamps) {
                CompoundTag j = new CompoundTag();
                j.putLong("d", st[0]);
                j.putLong("k", st[1]);
                stamps.add(j);
            }

            c.put("stamps", stamps);
            ListTag rec = new ListTag();

            for (String r : p.records) {
                rec.add(StringTag.valueOf(r));
            }

            c.put("records", rec);
            ppl.put(e.getKey().toString(), c);
        }

        tag.put("people", ppl);
        return tag;
    }

    public static void debugGrant(ServerPlayer pl, int type) {
        MinecraftServer s = pl.level().getServer();
        Travel t = get(s);
        Travel.Person p = t.of(pl.getUUID());
        if (!passportOk(s, p) || !hasPassportItem(pl, p.passport)) {
            p.passport = String.format("FX %06d", Math.floorMod(pl.getUUID().hashCode(), 1000000));
            p.passportReady = now(s);
            p.passportUntil = today(s) + RailConfig.get().passportDays;
            p.issued = true;
            BankService.give(pl, passportItem(pl, p));
        }

        if (type >= 0) {
            RailConfig c = RailConfig.get();
            p.visas.add(new long[]{type, today(s), today(s) + (type == 1 ? c.workVisaDays : c.touristVisaDays) - 1L, 123456L});
        }

        t.setDirty();
    }

    public static void debugReset(ServerPlayer pl) {
        Travel t = get(pl.level().getServer());
        t.people.remove(pl.getUUID());
        t.setDirty();
        Inventory inv = pl.getInventory();

        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(ModItems.PASSPORT)) {
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
    }

    public static void skipDays(MinecraftServer s, int days) {
        for (ServerLevel lvl : s.getAllLevels()) {
            lvl.setDayTime(lvl.getDayTime() + days * 24000L);
        }
    }

    public static class Person {
        public String passport = "";
        public long passportReady;
        public long passportUntil;
        public boolean issued;
        public final List<long[]> visas = new ArrayList<>();
        public int applyType = -1;
        public long applyDecide;
        public String refusal = "";
        public long reapplyDay = -1L;
        public int jobApplied = -1;
        public long jobDecide;
        public long inviteUntil = -1L;
        public int inviteJob = -1;
        public final List<long[]> stamps = new ArrayList<>();
        public final List<String> records = new ArrayList<>();
        public long banUntil = -1L;
        public int violations;
        public int illegalWork;
        public boolean abroad;
        public long warned = -1L;
        /** Оказался за границей без штампа: 1 — было, 2 — ещё и при закрытой границе. */
        public int sneak;
    }
}

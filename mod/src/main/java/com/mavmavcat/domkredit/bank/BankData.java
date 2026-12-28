package com.mavmavcat.domkredit.bank;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class BankData extends SavedData {
    public static final Codec<BankData> CODEC = CompoundTag.CODEC.xmap(BankData::fromTag, BankData::toTag);
    public static final SavedDataType<BankData> TYPE = new SavedDataType<>("domkredit_bank", BankData::new, CODEC, null);
    public int nextId = 1;
    public final List<BankData.Loan> loans = new ArrayList<>();
    public final List<BankData.OwnedHouse> houses = new ArrayList<>();
    public final List<BankData.OwnedCar> cars = new ArrayList<>();
    public final List<BankData.SelfBuilt> selfBuilt = new ArrayList<>();
    public final Map<UUID, Integer> fines = new HashMap<>();
    /** Книга штрафов: за что, где, когда. Сумма долга — в fines. */
    public final List<BankData.Fine> book = new ArrayList<>();
    public final Map<UUID, Integer> credit = new HashMap<>();
    public long creditDay = -1L;
    public final Set<String> gifted = new HashSet<>();
    public final List<BankData.Work> work = new ArrayList<>();
    public final List<BankData.Sale> sales = new ArrayList<>();

    public static BankData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public int newId() {
        this.setDirty();
        return this.nextId++;
    }

    public BankData.Loan loan(int id) {
        for (BankData.Loan l : this.loans) {
            if (l.id == id) {
                return l;
            }
        }

        return null;
    }

    public BankData.OwnedHouse house(int id) {
        for (BankData.OwnedHouse h : this.houses) {
            if (h.id == id) {
                return h;
            }
        }

        return null;
    }

    public BankData.OwnedCar car(int id) {
        for (BankData.OwnedCar c : this.cars) {
            if (c.id == id) {
                return c;
            }
        }

        return null;
    }

    public BankData.SelfBuilt selfBuilt(int id) {
        for (BankData.SelfBuilt s : this.selfBuilt) {
            if (s.id == id) {
                return s;
            }
        }

        return null;
    }

    public BankData.Work work(UUID owner, String job) {
        for (BankData.Work w : this.work) {
            if (w.owner.equals(owner) && w.job.equals(job)) {
                return w;
            }
        }

        BankData.Work w = new BankData.Work();
        w.owner = owner;
        w.job = job;
        this.work.add(w);
        this.setDirty();
        return w;
    }

    public BankData.Sale sale(int houseId) {
        for (BankData.Sale s : this.sales) {
            if (s.houseId == houseId) {
                return s;
            }
        }

        return null;
    }

    public int fines(UUID owner) {
        return this.fines.getOrDefault(owner, 0);
    }

    /** Выписать штраф. reason — за что, понятно человеку; pos — где (null — без адреса); ref — номер записи о самострое или -1. */
    public BankData.Fine addFine(UUID owner, int amount, String kind, String reason, BlockPos pos, int ref, long day) {
        this.fines.merge(owner, amount, Integer::sum);
        BankData.Fine f = new BankData.Fine();
        f.id = this.newId();
        f.owner = owner;
        f.amount = amount;
        f.kind = kind;
        f.reason = reason;
        f.pos = pos == null ? null : pos.immutable();
        f.ref = ref;
        f.day = day;
        this.book.add(f);
        this.trimBook(owner);
        this.setDirty();
        return f;
    }

    public BankData.Fine fine(int id) {
        for (BankData.Fine f : this.book) {
            if (f.id == id) {
                return f;
            }
        }

        return null;
    }

    /** Штрафы игрока, новые сверху. */
    public List<BankData.Fine> finesOf(UUID owner) {
        List<BankData.Fine> out = new ArrayList<>();
        for (int i = this.book.size() - 1; i >= 0; i--) {
            if (this.book.get(i).owner.equals(owner)) {
                out.add(this.book.get(i));
            }
        }

        return out;
    }

    /** Все штрафы игрока погашены: оплачены, отсижены или списаны. */
    public void clearFines(UUID owner, int state) {
        this.fines.remove(owner);
        for (BankData.Fine f : this.book) {
            if (f.owner.equals(owner) && f.state == Fine.OWED) {
                f.state = state;
                f.appeal = 0L;
            }
        }

        this.setDirty();
    }

    /** Погасить только штрафы одного вида (например, заменённые сроком). */
    public void clearFines(UUID owner, String kind, int state) {
        for (BankData.Fine f : this.book) {
            if (f.owner.equals(owner) && f.state == Fine.OWED && f.kind.equals(kind)) {
                this.close(f, state);
            }
        }
    }

    /** Закрыть один штраф и убрать его из долга. */
    public void close(BankData.Fine f, int state) {
        if (f.state == Fine.OWED) {
            int left = this.fines(f.owner) - f.amount;
            if (left > 0) {
                this.fines.put(f.owner, left);
            } else {
                this.fines.remove(f.owner);
            }
        }

        f.state = state;
        f.appeal = 0L;
        this.setDirty();
    }

    /** Сколько в долге такого, о чём в книге нет ни строчки (миры до 1.29). */
    public int unexplained(UUID owner) {
        int sum = this.fines(owner);
        for (BankData.Fine f : this.book) {
            if (f.owner.equals(owner) && f.state == Fine.OWED) {
                sum -= f.amount;
            }
        }

        return Math.max(0, sum);
    }

    private void trimBook(UUID owner) {
        int closed = 0;
        for (int i = this.book.size() - 1; i >= 0; i--) {
            BankData.Fine f = this.book.get(i);
            if (f.owner.equals(owner) && f.state != Fine.OWED && ++closed > 8) {
                this.book.remove(i);
            }
        }
    }

    public List<BankData.Loan> loansOf(UUID owner) {
        List<BankData.Loan> out = new ArrayList<>();

        for (BankData.Loan l : this.loans) {
            if (l.owner.equals(owner)) {
                out.add(l);
            }
        }

        return out;
    }

    public List<BankData.OwnedHouse> housesOf(UUID owner) {
        List<BankData.OwnedHouse> out = new ArrayList<>();

        for (BankData.OwnedHouse h : this.houses) {
            if (h.owner.equals(owner)) {
                out.add(h);
            }
        }

        return out;
    }

    private static BankData fromTag(CompoundTag tag) {
        BankData d = new BankData();
        d.nextId = tag.getIntOr("nextId", 1);

        for (Tag t : tag.getListOrEmpty("loans")) {
            if (t instanceof CompoundTag c) {
                d.loans.add(BankData.Loan.load(c));
            }
        }

        for (Tag t : tag.getListOrEmpty("houses")) {
            if (t instanceof CompoundTag c) {
                d.houses.add(BankData.OwnedHouse.load(c));
            }
        }

        for (Tag t : tag.getListOrEmpty("cars")) {
            if (t instanceof CompoundTag c) {
                d.cars.add(BankData.OwnedCar.load(c));
            }
        }

        for (Tag t : tag.getListOrEmpty("selfBuilt")) {
            if (t instanceof CompoundTag c) {
                d.selfBuilt.add(BankData.SelfBuilt.load(c));
            }
        }

        CompoundTag cr = tag.getCompoundOrEmpty("credit");

        for (String k : cr.keySet()) {
            try {
                d.credit.put(UUID.fromString(k), cr.getIntOr(k, 100));
            } catch (IllegalArgumentException var10) {
            }
        }

        d.creditDay = tag.getLongOr("creditDay", -1L);
        CompoundTag f = tag.getCompoundOrEmpty("fines");

        for (String k : f.keySet()) {
            try {
                d.fines.put(UUID.fromString(k), f.getIntOr(k, 0));
            } catch (IllegalArgumentException var9) {
            }
        }

        for (Tag t : tag.getListOrEmpty("fineBook")) {
            if (t instanceof CompoundTag c) {
                d.book.add(BankData.Fine.load(c));
            }
        }

        for (Tag t : tag.getListOrEmpty("sales")) {
            if (t instanceof CompoundTag c) {
                d.sales.add(BankData.Sale.load(c));
            }
        }

        for (Tag t : tag.getListOrEmpty("work")) {
            if (t instanceof CompoundTag c) {
                d.work.add(BankData.Work.load(c));
            }
        }

        for (Tag t : tag.getListOrEmpty("gifted")) {
            t.asString().ifPresent(d.gifted::add);
        }

        if (tag.getIntOr("money", 0) < 1) {
            d.toKredo();
        }

        return d;
    }

    /** Мир из версии до кредо: долги, оценки и штрафы в руде пересчитываем в кредо один к одному по цене слитка. */
    private void toKredo() {
        for (BankData.Loan l : this.loans) {
            int v = BankService.COPPER_VALUE[Math.max(0, Math.min(Wallet.CUR, l.currency))];
            l.perPayment *= v;
            l.totalDue *= v;
            l.penalty *= v;
            l.partialPaid *= v;
            l.currency = Wallet.CUR;
        }

        for (BankData.Sale s : this.sales) {
            int v = BankService.COPPER_VALUE[Math.max(0, Math.min(Wallet.CUR, s.currency))];
            s.value *= v;
            s.offer *= v;
            s.currency = Wallet.CUR;
        }

        this.fines.replaceAll((k, v) -> v * Wallet.FINE);
        this.setDirty();
    }

    private CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("money", 1);
        tag.putInt("nextId", this.nextId);
        ListTag l = new ListTag();

        for (BankData.Loan loan : this.loans) {
            l.add(loan.save());
        }

        tag.put("loans", l);
        ListTag h = new ListTag();

        for (BankData.OwnedHouse house : this.houses) {
            h.add(house.save());
        }

        tag.put("houses", h);
        ListTag cl = new ListTag();

        for (BankData.OwnedCar c : this.cars) {
            cl.add(c.save());
        }

        tag.put("cars", cl);
        ListTag sl = new ListTag();

        for (BankData.SelfBuilt sb : this.selfBuilt) {
            sl.add(sb.save());
        }

        tag.put("selfBuilt", sl);
        CompoundTag f = new CompoundTag();
        this.fines.forEach((k, v) -> f.putInt(k.toString(), v));
        tag.put("fines", f);
        ListTag fb = new ListTag();
        for (BankData.Fine fine : this.book) {
            fb.add(fine.save());
        }

        tag.put("fineBook", fb);
        CompoundTag cr = new CompoundTag();
        this.credit.forEach((k, v) -> cr.putInt(k.toString(), v));
        tag.put("credit", cr);
        tag.putLong("creditDay", this.creditDay);
        ListTag g = new ListTag();

        for (String id : this.gifted) {
            g.add(StringTag.valueOf(id));
        }

        tag.put("gifted", g);
        ListTag wl = new ListTag();

        for (BankData.Work w : this.work) {
            wl.add(w.save());
        }

        tag.put("work", wl);
        ListTag sl2 = new ListTag();

        for (BankData.Sale sale : this.sales) {
            sl2.add(sale.save());
        }

        tag.put("sales", sl2);
        return tag;
    }

    static UUID uuid(CompoundTag c, String key) {
        try {
            return UUID.fromString(c.getStringOr(key, ""));
        } catch (IllegalArgumentException e) {
            return new UUID(0L, 0L);
        }
    }

    /** Один штраф с объяснением. */
    public static class Fine {
        public static final int OWED = 0;
        public static final int PAID = 1;
        /** Отменён после жалобы или ошибки. */
        public static final int CANCELLED = 2;
        /** Заменён сроком или приговором. */
        public static final int SERVED = 3;
        public int id;
        public UUID owner;
        public int amount;
        public String kind = "";
        public String reason = "";
        public BlockPos pos;
        public int ref = -1;
        public long day;
        public int state;
        /** Когда рассмотрят жалобу; 0 — жалобы нет. */
        public long appeal;
        /** Чем кончилась жалоба. */
        public String note = "";

        CompoundTag save() {
            CompoundTag c = new CompoundTag();
            c.putInt("id", this.id);
            c.putString("owner", this.owner.toString());
            c.putInt("amount", this.amount);
            c.putString("kind", this.kind);
            c.putString("reason", this.reason);
            if (this.pos != null) {
                c.putLong("pos", this.pos.asLong());
            }

            c.putInt("ref", this.ref);
            c.putLong("day", this.day);
            c.putInt("state", this.state);
            c.putLong("appeal", this.appeal);
            c.putString("note", this.note);
            return c;
        }

        static BankData.Fine load(CompoundTag c) {
            BankData.Fine f = new BankData.Fine();
            f.id = c.getIntOr("id", 0);
            f.owner = BankData.uuid(c, "owner");
            f.amount = c.getIntOr("amount", 0);
            f.kind = c.getStringOr("kind", "");
            f.reason = c.getStringOr("reason", "");
            f.pos = c.contains("pos") ? BlockPos.of(c.getLongOr("pos", 0L)) : null;
            f.ref = c.getIntOr("ref", -1);
            f.day = c.getLongOr("day", 0L);
            f.state = c.getIntOr("state", 0);
            f.appeal = c.getLongOr("appeal", 0L);
            f.note = c.getStringOr("note", "");
            return f;
        }
    }

    public static class Loan {
        public String kind = "house";
        public String title = "";
        public int carId = -1;
        public int id;
        public UUID owner;
        public String ownerName = "";
        public int houseId;
        public int currency;
        public int perPayment;
        public int totalDue;
        public int paymentsTotal;
        public int paymentsMade;
        public int periodDays;
        public long nextDue;
        public int penalty;
        public int penaltyDays;
        public int partialPaid;
        public long lastCollectorDay = -1L;
        public boolean reminded;
        public boolean closed;
        public String things = "";
        public boolean seized;
        public long warnedAt = Long.MIN_VALUE;
        public static final long NOT_WARNED = Long.MIN_VALUE;

        public int remainingPayments() {
            return this.paymentsTotal - this.paymentsMade;
        }

        public int paymentAt(int k) {
            return this.totalDue > 0 && this.paymentsTotal > 0
                ? this.totalDue / this.paymentsTotal + (k < this.totalDue % this.paymentsTotal ? 1 : 0)
                : this.perPayment;
        }

        public int amountDueNow() {
            return Math.max(0, this.paymentAt(this.paymentsMade) + this.penalty - this.partialPaid);
        }

        public int payoffAmount() {
            int sum = 0;

            for (int k = this.paymentsMade; k < this.paymentsTotal; k++) {
                sum += this.paymentAt(k);
            }

            return Math.max(0, sum + this.penalty - this.partialPaid);
        }

        CompoundTag save() {
            CompoundTag c = new CompoundTag();
            c.putInt("id", this.id);
            c.putString("kind", this.kind);
            c.putString("title", this.title);
            c.putInt("car", this.carId);
            c.putString("owner", this.owner.toString());
            c.putString("ownerName", this.ownerName);
            c.putInt("house", this.houseId);
            c.putInt("currency", this.currency);
            c.putInt("per", this.perPayment);
            c.putInt("dueTotal", this.totalDue);
            c.putInt("total", this.paymentsTotal);
            c.putInt("made", this.paymentsMade);
            c.putInt("period", this.periodDays);
            c.putLong("due", this.nextDue);
            c.putInt("penalty", this.penalty);
            c.putInt("penaltyDays", this.penaltyDays);
            c.putInt("partial", this.partialPaid);
            c.putLong("lastCollector", this.lastCollectorDay);
            c.putBoolean("reminded", this.reminded);
            c.putBoolean("closed", this.closed);
            c.putString("things", this.things);
            c.putBoolean("seized", this.seized);
            c.putLong("warnedAt", this.warnedAt);
            return c;
        }

        static BankData.Loan load(CompoundTag c) {
            BankData.Loan l = new BankData.Loan();
            l.id = c.getIntOr("id", 0);
            l.kind = c.getStringOr("kind", "house");
            l.title = c.getStringOr("title", "");
            l.carId = c.getIntOr("car", -1);
            l.owner = BankData.uuid(c, "owner");
            l.ownerName = c.getStringOr("ownerName", "");
            l.houseId = c.getIntOr("house", 0);
            l.currency = c.getIntOr("currency", 0);
            l.perPayment = c.getIntOr("per", 1);
            l.totalDue = c.getIntOr("dueTotal", 0);
            l.paymentsTotal = c.getIntOr("total", 1);
            l.paymentsMade = c.getIntOr("made", 0);
            l.periodDays = c.getIntOr("period", 5);
            l.nextDue = c.getLongOr("due", 0L);
            l.penalty = c.getIntOr("penalty", 0);
            l.penaltyDays = c.getIntOr("penaltyDays", 0);
            l.partialPaid = c.getIntOr("partial", 0);
            l.lastCollectorDay = c.getLongOr("lastCollector", -1L);
            l.reminded = c.getBooleanOr("reminded", false);
            l.closed = c.getBooleanOr("closed", false);
            l.things = c.getStringOr("things", "");
            l.seized = c.getBooleanOr("seized", false);
            l.warnedAt = c.getLongOr("warnedAt", Long.MIN_VALUE);
            return l;
        }
    }

    public static class OwnedCar {
        public int id;
        public UUID owner;
        public String type;
        public int loanId = -1;
        public boolean parked;
        public BlockPos lastPos = BlockPos.ZERO;
        public int token;

        CompoundTag save() {
            CompoundTag c = new CompoundTag();
            c.putInt("id", this.id);
            c.putInt("token", this.token);
            c.putString("owner", this.owner.toString());
            c.putString("type", this.type);
            c.putInt("loan", this.loanId);
            c.putBoolean("parked", this.parked);
            c.putLong("pos", this.lastPos.asLong());
            return c;
        }

        static BankData.OwnedCar load(CompoundTag c) {
            BankData.OwnedCar o = new BankData.OwnedCar();
            o.id = c.getIntOr("id", 0);
            o.token = c.getIntOr("token", 0);
            o.owner = BankData.uuid(c, "owner");
            o.type = c.getStringOr("type", "mini");
            o.loanId = c.getIntOr("loan", -1);
            o.parked = c.getBooleanOr("parked", false);
            o.lastPos = BlockPos.of(c.getLongOr("pos", 0L));
            return o;
        }
    }

    public static class OwnedHouse {
        public int id;
        public UUID owner;
        public String type;
        public boolean furnished;
        public int loanId = -1;
        public boolean placed;
        public String dimension = "minecraft:overworld";
        public BlockPos origin = BlockPos.ZERO;
        public int rotation;
        public boolean building;
        public int repairState;
        public long repairDue;
        public int repairNumber;
        public int lastDamage;
        public CompoundTag snapshot;
        public String soldTo = "";
        public long utilNext;
        public int utilOwed;
        public long utilBilledAt;
        public boolean utilOff;
        /** Хозяин сам приостановил коммуналку: счета не идут, дом обесточен. */
        public boolean utilPaused;

        /** В доме нет света, воды и газа — за неуплату или по просьбе хозяина. */
        public boolean cut() {
            return this.utilOff || this.utilPaused;
        }

        public int lanternVersion;

        CompoundTag save() {
            CompoundTag c = new CompoundTag();
            c.putInt("id", this.id);
            if (this.snapshot != null) {
                c.put("snapshot", this.snapshot);
            }

            c.putString("owner", this.owner.toString());
            c.putString("type", this.type);
            c.putBoolean("furnished", this.furnished);
            c.putInt("loan", this.loanId);
            c.putBoolean("placed", this.placed);
            c.putString("dim", this.dimension);
            c.putLong("origin", this.origin.asLong());
            c.putInt("rot", this.rotation);
            c.putBoolean("building", this.building);
            c.putInt("repair", this.repairState);
            c.putLong("repairDue", this.repairDue);
            c.putInt("repairNo", this.repairNumber);
            c.putInt("damage", this.lastDamage);
            c.putString("soldTo", this.soldTo);
            c.putLong("utilNext", this.utilNext);
            c.putInt("utilOwed", this.utilOwed);
            c.putLong("utilBilled", this.utilBilledAt);
            c.putBoolean("utilOff", this.utilOff);
            c.putBoolean("utilPaused", this.utilPaused);
            c.putInt("lanternVer", this.lanternVersion);
            return c;
        }

        static BankData.OwnedHouse load(CompoundTag c) {
            BankData.OwnedHouse h = new BankData.OwnedHouse();
            h.lanternVersion = c.getIntOr("lanternVer", c.getBooleanOr("lanternsCleared", false) ? 1 : 0);
            h.id = c.getIntOr("id", 0);
            h.owner = BankData.uuid(c, "owner");
            h.type = c.getStringOr("type", "cabin");
            h.furnished = c.getBooleanOr("furnished", false);
            h.loanId = c.getIntOr("loan", -1);
            h.placed = c.getBooleanOr("placed", false);
            h.dimension = c.getStringOr("dim", "minecraft:overworld");
            h.origin = BlockPos.of(c.getLongOr("origin", 0L));
            h.rotation = c.getIntOr("rot", 0);
            h.building = c.getBooleanOr("building", false);
            h.repairState = c.getIntOr("repair", 0);
            h.repairDue = c.getLongOr("repairDue", 0L);
            h.repairNumber = c.getIntOr("repairNo", 0);
            h.lastDamage = c.getIntOr("damage", 0);
            h.snapshot = c.getCompound("snapshot").orElse(null);
            h.soldTo = c.getStringOr("soldTo", "");
            h.utilNext = c.getLongOr("utilNext", 0L);
            h.utilOwed = c.getIntOr("utilOwed", 0);
            h.utilBilledAt = c.getLongOr("utilBilled", 0L);
            h.utilOff = c.getBooleanOr("utilOff", false);
            h.utilPaused = c.getBooleanOr("utilPaused", false);
            return h;
        }
    }

    public static class Sale {
        public static final int APPRAISER = 1;
        public static final int APPRAISED = 2;
        public static final int LISTED = 3;
        public static final int OFFER = 4;
        public UUID owner;
        public int houseId;
        public boolean self;
        public int state;
        public int value;
        public int currency;
        public int damage;
        public long until;
        public long due;
        public int offer;
        public String buyer = "";

        CompoundTag save() {
            CompoundTag c = new CompoundTag();
            c.putString("owner", this.owner.toString());
            c.putInt("house", this.houseId);
            c.putBoolean("self", this.self);
            c.putInt("state", this.state);
            c.putInt("value", this.value);
            c.putInt("currency", this.currency);
            c.putInt("damage", this.damage);
            c.putLong("until", this.until);
            c.putLong("due", this.due);
            c.putInt("offer", this.offer);
            c.putString("buyer", this.buyer);
            return c;
        }

        static BankData.Sale load(CompoundTag c) {
            BankData.Sale s = new BankData.Sale();
            s.owner = BankData.uuid(c, "owner");
            s.houseId = c.getIntOr("house", 0);
            s.self = c.getBooleanOr("self", false);
            s.state = c.getIntOr("state", 0);
            s.value = c.getIntOr("value", 0);
            s.currency = c.getIntOr("currency", 1);
            s.damage = c.getIntOr("damage", 0);
            s.until = c.getLongOr("until", 0L);
            s.due = c.getLongOr("due", 0L);
            s.offer = c.getIntOr("offer", 0);
            s.buyer = c.getStringOr("buyer", "");
            return s;
        }
    }

    public static class SelfBuilt {
        public static final int DETECTED = 0;
        public static final int DRAFT = 1;
        public static final int FEE_PAID = 2;
        public static final int REVIEW = 3;
        public static final int EXTRA_CERT = 4;
        public static final int INSPECTION = 5;
        public static final int INSPECTOR_SENT = 6;
        public static final int FAILED = 7;
        public static final int APPROVED = 8;
        public static final int REGISTERED = 9;
        public int id;
        public UUID owner;
        public String dimension = "minecraft:overworld";
        public BlockPos inside = BlockPos.ZERO;
        public BlockPos min = BlockPos.ZERO;
        public BlockPos max = BlockPos.ZERO;
        public int state;
        public long due;
        public int number;
        public int volume;
        public int area;
        public int finesIssued;
        /** Сколько ночей хозяин здесь провёл и когда в последний раз. */
        public int nights;
        public long lastNight;
        public boolean reminded;
        public boolean extraCertDone;
        public String report = "";
        public CompoundTag snapshot;
        public int repairState;
        public long repairDue;
        public int repairNumber;
        public String soldTo = "";
        public long utilNext;
        public int utilOwed;
        public long utilBilledAt;
        public boolean utilOff;
        /** Хозяин сам приостановил коммуналку: счета не идут, дом обесточен. */
        public boolean utilPaused;

        /** В доме нет света, воды и газа — за неуплату или по просьбе хозяина. */
        public boolean cut() {
            return this.utilOff || this.utilPaused;
        }


        public boolean contains(BlockPos p) {
            return p.getX() >= this.min.getX()
                && p.getX() <= this.max.getX()
                && p.getY() >= this.min.getY()
                && p.getY() <= this.max.getY()
                && p.getZ() >= this.min.getZ()
                && p.getZ() <= this.max.getZ();
        }

        CompoundTag save() {
            CompoundTag c = new CompoundTag();
            c.putInt("id", this.id);
            c.putString("owner", this.owner.toString());
            c.putString("dim", this.dimension);
            c.putLong("inside", this.inside.asLong());
            c.putLong("min", this.min.asLong());
            c.putLong("max", this.max.asLong());
            c.putInt("state", this.state);
            c.putLong("due", this.due);
            c.putInt("number", this.number);
            c.putInt("volume", this.volume);
            c.putInt("area", this.area);
            c.putInt("fines", this.finesIssued);
            c.putInt("nights", this.nights);
            c.putLong("lastNight", this.lastNight);
            c.putBoolean("reminded", this.reminded);
            c.putBoolean("extra", this.extraCertDone);
            c.putString("report", this.report);
            if (this.snapshot != null) {
                c.put("snapshot", this.snapshot);
            }

            c.putInt("repair", this.repairState);
            c.putLong("repairDue", this.repairDue);
            c.putInt("repairNo", this.repairNumber);
            c.putString("soldTo", this.soldTo);
            c.putLong("utilNext", this.utilNext);
            c.putInt("utilOwed", this.utilOwed);
            c.putLong("utilBilled", this.utilBilledAt);
            c.putBoolean("utilOff", this.utilOff);
            c.putBoolean("utilPaused", this.utilPaused);
            return c;
        }

        static BankData.SelfBuilt load(CompoundTag c) {
            BankData.SelfBuilt s = new BankData.SelfBuilt();
            s.id = c.getIntOr("id", 0);
            s.owner = BankData.uuid(c, "owner");
            s.dimension = c.getStringOr("dim", "minecraft:overworld");
            s.inside = BlockPos.of(c.getLongOr("inside", 0L));
            s.min = BlockPos.of(c.getLongOr("min", 0L));
            s.max = BlockPos.of(c.getLongOr("max", 0L));
            s.state = c.getIntOr("state", 0);
            s.due = c.getLongOr("due", 0L);
            s.number = c.getIntOr("number", 0);
            s.volume = c.getIntOr("volume", 0);
            s.area = c.getIntOr("area", 0);
            s.finesIssued = c.getIntOr("fines", 0);
            s.nights = c.getIntOr("nights", 1);
            s.lastNight = c.getLongOr("lastNight", 0L);
            s.reminded = c.getBooleanOr("reminded", false);
            s.extraCertDone = c.getBooleanOr("extra", false);
            s.report = c.getStringOr("report", "");
            s.snapshot = c.getCompound("snapshot").orElse(null);
            s.repairState = c.getIntOr("repair", 0);
            s.repairDue = c.getLongOr("repairDue", 0L);
            s.repairNumber = c.getIntOr("repairNo", 0);
            s.soldTo = c.getStringOr("soldTo", "");
            s.utilNext = c.getLongOr("utilNext", 0L);
            s.utilOwed = c.getIntOr("utilOwed", 0);
            s.utilBilledAt = c.getLongOr("utilBilled", 0L);
            s.utilOff = c.getBooleanOr("utilOff", false);
            s.utilPaused = c.getBooleanOr("utilPaused", false);
            return s;
        }
    }

    public static class Work {
        public UUID owner;
        public String job = "";
        public boolean active;
        public int progress;
        public int shiftsDone;
        public int strikes;
        public int periodDays = 5;
        public long due;
        public long cooldownUntil;
        public BlockPos target = BlockPos.ZERO;
        public int parcel;
        public int completed;
        /** Репутация у этого работодателя: 0…100. */
        public int rep = 50;

        CompoundTag save() {
            CompoundTag c = new CompoundTag();
            c.putInt("rep", this.rep);
            c.putString("owner", this.owner.toString());
            c.putString("job", this.job);
            c.putBoolean("active", this.active);
            c.putInt("progress", this.progress);
            c.putInt("shifts", this.shiftsDone);
            c.putInt("strikes", this.strikes);
            c.putInt("period", this.periodDays);
            c.putLong("due", this.due);
            c.putLong("cooldown", this.cooldownUntil);
            c.putLong("target", this.target.asLong());
            c.putInt("parcel", this.parcel);
            c.putInt("completed", this.completed);
            return c;
        }

        static BankData.Work load(CompoundTag c) {
            BankData.Work w = new BankData.Work();
            w.owner = BankData.uuid(c, "owner");
            w.job = c.getStringOr("job", "");
            w.active = c.getBooleanOr("active", false);
            w.progress = c.getIntOr("progress", 0);
            w.shiftsDone = c.getIntOr("shifts", 0);
            w.strikes = c.getIntOr("strikes", 0);
            w.periodDays = c.getIntOr("period", 5);
            w.due = c.getLongOr("due", 0L);
            w.cooldownUntil = c.getLongOr("cooldown", 0L);
            w.target = BlockPos.of(c.getLongOr("target", 0L));
            w.parcel = c.getIntOr("parcel", 0);
            w.completed = c.getIntOr("completed", 0);
            w.rep = c.getIntOr("rep", 50 + Math.min(20, w.completed * 4));
            return w;
        }
    }
}

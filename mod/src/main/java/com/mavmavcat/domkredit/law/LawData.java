package com.mavmavcat.domkredit.law;

import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class LawData extends SavedData {
    public static final Codec<LawData> CODEC = CompoundTag.CODEC.xmap(LawData::fromTag, LawData::toTag);
    public static final SavedDataType<LawData> TYPE = new SavedDataType<>("domkredit_law", LawData::new, CODEC, null);
    public final Map<UUID, LawData.Record> records = new HashMap<>();
    public boolean jailBuilt;
    /** Новый участок: 0 — место не выбрано, 1 — выбрано (строится или стоит), 2 — негде, остаётся старая будка. */
    public int house;
    public int hx;
    public int hy;
    public int hz;
    public int hturn;
    /** Сколько столбцов площадки построено; -1 — построено всё вместе с дорожкой. */
    public int hcols;
    /** Старая будка снесена: дорожники её больше не ставят. */
    public boolean hutGone;
    /** Кого сейчас ищут: номер растёт с каждым пойманным. */
    public int most;
    private static final int VERSION = 2;

    public static LawData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public LawData.Record record(UUID player) {
        LawData.Record r = this.records.get(player);
        if (r == null) {
            r = new LawData.Record();
            this.records.put(player, r);
            this.setDirty();
        }

        return r;
    }

    private static LawData fromTag(CompoundTag tag) {
        LawData d = new LawData();
        d.jailBuilt = tag.getBooleanOr("jailBuilt", false);
        int[] h = tag.getIntArray("house").orElse(new int[0]);
        if (h.length >= 8) {
            d.house = h[0];
            d.hx = h[1];
            d.hy = h[2];
            d.hz = h[3];
            d.hturn = h[4];
            d.hcols = h[5];
            d.hutGone = h[6] != 0;
            d.most = h[7];
        }

        CompoundTag rs = tag.getCompoundOrEmpty("records");

        for (String k : rs.keySet()) {
            try {
                d.records.put(UUID.fromString(k), LawData.Record.load(rs.getCompoundOrEmpty(k)));
            } catch (IllegalArgumentException var6) {
            }
        }

        if (tag.getIntOr("version", 1) < 2) {
            for (LawData.Record r : d.records.values()) {
                r.escapes = 0;
                r.offenses = 0;
                r.nextPatrol = 0L;
                if (!r.jailed) {
                    r.wanted = "";
                    r.sentence = 0;
                } else {
                    r.sentence = Math.max(r.sentence, r.jailLeft);
                }
            }

            d.setDirty();
        }

        if (tag.getIntOr("money", 0) < 1) {
            // раньше штраф считали в золоте, теперь — в кредо
            d.records.values().forEach(r -> r.fineAmount *= com.mavmavcat.domkredit.bank.Wallet.FINE);
        }

        return d;
    }

    private CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("jailBuilt", this.jailBuilt);
        tag.putInt("version", 2);
        tag.putInt("money", 1);
        tag.putIntArray("house", new int[]{this.house, this.hx, this.hy, this.hz, this.hturn, this.hcols, this.hutGone ? 1 : 0, this.most});
        CompoundTag rs = new CompoundTag();
        this.records.forEach((k, v) -> rs.put(k.toString(), v.save()));
        tag.put("records", rs);
        return tag;
    }

    public static class Record {
        public int offenses;
        public int arrests;
        public long fineDue;
        public String wanted = "";
        public int sentence;
        public long nextPatrol;
        public boolean jailed;
        public int jailLeft;
        public long returnPos;
        public int phones;
        public int escapes;
        public int fineAmount;
        /** Дружина: вступил ли, сколько обходов и задержаний, выданное снаряжение, до какого времени отдых. */
        public boolean volunteer;
        public int patrols;
        public int catches;
        public int gear;
        public long restUntil;
        /** Задание: 0 — нет, 1 — обход точек, 2 — розыск. Точки, номер текущей, срок. */
        public int task;
        public long[] points = new long[0];
        public int step;
        public long taskUntil;
        /** Справка о несудимости действует до этого времени. */
        public long certUntil;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("offenses", this.offenses);
            t.putInt("arrests", this.arrests);
            t.putLong("fineDue", this.fineDue);
            t.putString("wanted", this.wanted);
            t.putInt("sentence", this.sentence);
            t.putBoolean("jailed", this.jailed);
            t.putInt("jailLeft", this.jailLeft);
            t.putLong("returnPos", this.returnPos);
            t.putInt("phones", this.phones);
            t.putInt("escapes", this.escapes);
            t.putInt("fineAmount", this.fineAmount);
            t.putLong("nextPatrol", this.nextPatrol);
            t.putBoolean("volunteer", this.volunteer);
            t.putInt("patrols", this.patrols);
            t.putInt("catches", this.catches);
            t.putInt("gear", this.gear);
            t.putLong("restUntil", this.restUntil);
            t.putInt("task", this.task);
            t.putLongArray("points", this.points);
            t.putInt("step", this.step);
            t.putLong("taskUntil", this.taskUntil);
            t.putLong("certUntil", this.certUntil);
            return t;
        }

        static LawData.Record load(CompoundTag t) {
            LawData.Record r = new LawData.Record();
            r.offenses = t.getIntOr("offenses", 0);
            r.arrests = t.getIntOr("arrests", 0);
            r.fineDue = t.getLongOr("fineDue", 0L);
            r.wanted = t.getStringOr("wanted", "");
            r.sentence = t.getIntOr("sentence", 0);
            r.jailed = t.getBooleanOr("jailed", false);
            r.jailLeft = t.getIntOr("jailLeft", 0);
            r.returnPos = t.getLongOr("returnPos", 0L);
            r.phones = t.getIntOr("phones", 0);
            r.escapes = t.getIntOr("escapes", 0);
            r.fineAmount = t.getIntOr("fineAmount", 0);
            r.nextPatrol = t.getLongOr("nextPatrol", 0L);
            r.volunteer = t.getBooleanOr("volunteer", false);
            r.patrols = t.getIntOr("patrols", 0);
            r.catches = t.getIntOr("catches", 0);
            r.gear = t.getIntOr("gear", 0);
            r.restUntil = t.getLongOr("restUntil", 0L);
            r.task = t.getIntOr("task", 0);
            r.points = t.getLongArray("points").orElse(new long[0]);
            r.step = t.getIntOr("step", 0);
            r.taskUntil = t.getLongOr("taskUntil", 0L);
            r.certUntil = t.getLongOr("certUntil", 0L);
            if (r.step >= r.points.length) {
                r.task = 0;
            }

            return r;
        }
    }
}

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
            return r;
        }
    }
}

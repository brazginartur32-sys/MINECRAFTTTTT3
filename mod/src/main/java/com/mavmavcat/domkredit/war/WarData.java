package com.mavmavcat.domkredit.war;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Отношения Кредитограда и Штайнбурга до самой войны: фаза, таймеры, воронки, пропуска. */
public class WarData extends SavedData {
    public static final Codec<WarData> CODEC = CompoundTag.CODEC.xmap(WarData::fromTag, WarData::toTag);
    public static final SavedDataType<WarData> TYPE = new SavedDataType<>("domkredit_war", WarData::new, CODEC, null);

    public static final int PEACE = 0;
    /** Войска стягивают к границе, политики ругаются. */
    public static final int TENSION = 1;
    /** Ультиматум: счёт на минуты. */
    public static final int ULTIMATUM = 2;
    public static final int WAR = 3;
    /** Перемирие: день тишины, может сорваться. */
    public static final int TRUCE = 4;

    public int phase;
    /** Кто начал: 0 — Кредитоград, 1 — Штайнбург. */
    public int aggressor;
    /** Из-за чего поссорились (номер повода). */
    public int cause;
    /** Игровые часы: когда закончится текущая фаза (для войны — не используется). */
    public long until;
    public long startedAt;
    /** Последний обработанный день. */
    public long day = -1L;
    public long firstDay = -1L;
    /** До этого дня новых конфликтов не будет. */
    public long quietUntil;
    /** Затяжная война: перемирие вдвое реже. */
    public boolean longWar;
    /** Игровые часы следующей волны. */
    public long nextWave;
    public int waves;
    public long lastStation = -1L;
    /** Пожертвовано на ПВО (кредо) за эту войну. */
    public int defence;
    /** Сбито и попало за войну: у нас, у них. */
    public final int[] shot = new int[2];
    public final int[] hits = new int[2];
    public int wars;
    /** Штайнбург без света (попали в Штадтверке) до этого времени. */
    public long cityDark;
    /** Хозяин мира выключил войны в приложении «Тревога». */
    public boolean off;
    public int nextScar = 1;
    public final List<Scar> scars = new ArrayList<>();
    /** Пропуск после фильтрации: игрок → до какого времени (игровые часы). */
    public final Map<UUID, Long> passes = new HashMap<>();
    /** Отказ в фильтрации: раньше этого времени снова не проверяют. */
    public final Map<UUID, Long> refused = new HashMap<>();
    /** День, когда игрок последний раз голосовал (петиция). */
    public final Map<UUID, Long> votes = new HashMap<>();
    public final Map<UUID, Integer> kills = new HashMap<>();

    public static WarData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    private static void times(CompoundTag tag, String key, Map<UUID, Long> m) {
        CompoundTag c = tag.getCompoundOrEmpty(key);
        for (String k : c.keySet()) {
            try {
                m.put(UUID.fromString(k), c.getLongOr(k, 0L));
            } catch (IllegalArgumentException e) {
                // чужая запись — пропускаем
            }
        }
    }

    private static CompoundTag times(Map<UUID, Long> m) {
        CompoundTag c = new CompoundTag();
        m.forEach((k, v) -> c.putLong(k.toString(), v));
        return c;
    }

    static WarData fromTag(CompoundTag tag) {
        WarData d = new WarData();
        d.phase = tag.getIntOr("phase", 0);
        d.aggressor = tag.getIntOr("aggressor", 0);
        d.cause = tag.getIntOr("cause", 0);
        d.until = tag.getLongOr("until", 0L);
        d.startedAt = tag.getLongOr("started", 0L);
        d.day = tag.getLongOr("day", -1L);
        d.firstDay = tag.getLongOr("firstDay", -1L);
        d.quietUntil = tag.getLongOr("quiet", 0L);
        d.longWar = tag.getBooleanOr("long", false);
        d.nextWave = tag.getLongOr("nextWave", 0L);
        d.waves = tag.getIntOr("waves", 0);
        d.lastStation = tag.getLongOr("lastStation", -1L);
        d.defence = tag.getIntOr("defence", 0);
        int[] st = tag.getIntArray("stats").orElse(new int[0]);
        if (st.length >= 5) {
            d.shot[0] = st[0];
            d.shot[1] = st[1];
            d.hits[0] = st[2];
            d.hits[1] = st[3];
            d.wars = st[4];
        }

        d.cityDark = tag.getLongOr("cityDark", 0L);
        d.off = tag.getBooleanOr("off", false);
        d.nextScar = tag.getIntOr("nextScar", 1);
        for (Tag t : tag.getListOrEmpty("scars")) {
            Scar s = t instanceof CompoundTag c ? Scar.load(c) : null;
            if (s != null) {
                d.scars.add(s);
            }
        }

        times(tag, "passes", d.passes);
        times(tag, "refused", d.refused);
        times(tag, "votes", d.votes);
        Map<UUID, Long> k = new HashMap<>();
        times(tag, "kills", k);
        k.forEach((id, v) -> d.kills.put(id, v.intValue()));
        return d;
    }

    CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("phase", this.phase);
        tag.putInt("aggressor", this.aggressor);
        tag.putInt("cause", this.cause);
        tag.putLong("until", this.until);
        tag.putLong("started", this.startedAt);
        tag.putLong("day", this.day);
        tag.putLong("firstDay", this.firstDay);
        tag.putLong("quiet", this.quietUntil);
        tag.putBoolean("long", this.longWar);
        tag.putLong("nextWave", this.nextWave);
        tag.putInt("waves", this.waves);
        tag.putLong("lastStation", this.lastStation);
        tag.putInt("defence", this.defence);
        tag.putIntArray("stats", new int[]{this.shot[0], this.shot[1], this.hits[0], this.hits[1], this.wars});
        tag.putLong("cityDark", this.cityDark);
        tag.putBoolean("off", this.off);
        tag.putInt("nextScar", this.nextScar);
        ListTag l = new ListTag();
        this.scars.forEach(s -> l.add(s.save()));
        tag.put("scars", l);
        tag.put("passes", times(this.passes));
        tag.put("refused", times(this.refused));
        tag.put("votes", times(this.votes));
        Map<UUID, Long> k = new HashMap<>();
        this.kills.forEach((id, v) -> k.put(id, (long)v));
        tag.put("kills", times(k));
        return tag;
    }
}

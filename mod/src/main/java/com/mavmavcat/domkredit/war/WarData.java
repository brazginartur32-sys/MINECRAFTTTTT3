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
    public long lastStation = -100000L;
    /** Пожертвовано на ПВО (кредо) за эту войну. */
    public int defence;
    /** Сбито и попало за войну: у нас, у них. */
    public final int[] shot = new int[2];
    public final int[] hits = new int[2];
    public int wars;
    /** Штайнбург без света (попали в Штадтверке) до этого времени. */
    public long cityDark;
    /** Когда в последний раз прилетало прямо в дом игрока. */
    public long lastHome = -100000L;

    // дипломатия (Politics)
    /** Кто сейчас президент: у нас, у них (номер в списке). */
    public final int[] leader = new int[2];
    /** Сколько процентов жителей за мир: у нас, у них. */
    public final int[] mood = new int[]{58, 60};
    /** Встреча президентов назначена на это время; 0 — не назначена. */
    public long meetAt;
    /** Чем стороны на самом деле закончат перемирие (Politics.PLAN_…). */
    public int plan;
    public long truceFrom;
    /** Кто копит ракеты и ударит первым: 0 — Кредитоград, 1 — Штайнбург. */
    public int plotter;
    /** Накоплено ракет за перемирие. */
    public int stock;
    /** Ждут, пока соберётся побольше людей: не позже этого времени; 0 — не ждут. */
    public long ambush;
    /** До этого времени не бьют по энергетике. */
    public long energyUntil;
    /** До этого времени ночью тихо. */
    public long nightUntil;
    /** До этого времени открыт гуманитарный коридор: своим — без вопросов. */
    public long corridorUntil;
    /** Холодный мир: войска стоят у границы до этого дня. */
    public long coldUntil;
    public long nextPost;
    /** Чем кончилась последняя война (Politics.OUTCOMES), −1 — войн не было. */
    public int outcome = -1;
    public final List<String> history = new ArrayList<>();
    /** Какие фразы недавно звучали — чтобы не повторяться. */
    public final List<Integer> said = new ArrayList<>();
    /** До этого времени не бьют по жилым кварталам. */
    public long cityUntil;
    /** До этого времени — полная тишина («день тишины»). */
    public long pauseUntil;
    /** Скоро ссора: первые тревожные новости уже идут (время ссоры); 0 — нет. */
    public long omenAt;
    /** Когда началась ссора и на какой ступеньке новости перед войной. */
    public long tenseFrom;
    public int step;
    /** Собрано на переговоры (кредо): посредники приедут скорее. */
    public int fund;
    /** Сколько раз за эту ночь (номер дня) сирена уже поднимала спящих. */
    public long wokeDay = -1L;
    public int woke;
    /** За сутки: тревоги, сбито и попало у нас и у них — для утренней сводки. */
    public final int[] today = new int[6];
    /** Насколько война ударила по хозяйству: у нас, у них (0–1). */
    public final double[] strain = new double[2];
    /** Запас ракет и дронов у стороны, 0…100: пуски его тратят, заводы понемногу восполняют. */
    public final double[] power = {100.0, 100.0};
    /** Военные облигации: игрок → сколько штук. */
    public final Map<UUID, Integer> bonds = new HashMap<>();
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
    /** До какого времени действует пропуск на комендантский час и сколько раз игрока ловил патруль. */
    public final Map<UUID, Long> nightPass = new HashMap<>();
    public final Map<UUID, Integer> curfew = new HashMap<>();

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
        d.lastStation = tag.getLongOr("lastStation", -100000L);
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
        d.lastHome = tag.getLongOr("lastHome", -100000L);
        int[] pol = tag.getIntArray("politics").orElse(new int[0]);
        if (pol.length >= 7) {
            d.leader[0] = pol[0];
            d.leader[1] = pol[1];
            d.mood[0] = pol[2];
            d.mood[1] = pol[3];
            d.plan = pol[4];
            d.stock = pol[5];
            d.outcome = pol[6];
            d.plotter = pol.length > 7 ? pol[7] : 0;
        }

        long[] at = tag.getLongArray("politicsAt").orElse(new long[0]);
        if (at.length >= 8) {
            d.meetAt = at[0];
            d.truceFrom = at[1];
            d.ambush = at[2];
            d.energyUntil = at[3];
            d.nightUntil = at[4];
            d.corridorUntil = at[5];
            d.coldUntil = at[6];
            d.nextPost = at[7];
        }

        long[] more = tag.getLongArray("deals").orElse(new long[0]);
        if (more.length >= 6) {
            d.cityUntil = more[0];
            d.pauseUntil = more[1];
            d.omenAt = more[2];
            d.tenseFrom = more[3];
            d.wokeDay = more[4];
            d.step = (int)more[5];
        }

        int[] sum = tag.getIntArray("today").orElse(new int[0]);
        if (sum.length >= 8) {
            System.arraycopy(sum, 0, d.today, 0, 6);
            d.woke = sum[6];
            d.fund = sum[7];
        }

        d.strain[0] = tag.getDoubleOr("strainK", 0.0);
        d.strain[1] = tag.getDoubleOr("strainS", 0.0);
        d.power[0] = tag.getDoubleOr("powerK", 100.0);
        d.power[1] = tag.getDoubleOr("powerS", 100.0);
        for (Tag t : tag.getListOrEmpty("history")) {
            t.asString().ifPresent(d.history::add);
        }

        for (int v : tag.getIntArray("said").orElse(new int[0])) {
            d.said.add(v);
        }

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
        k.clear();
        times(tag, "bonds", k);
        k.forEach((id, v) -> d.bonds.put(id, v.intValue()));
        k.clear();
        times(tag, "curfew", k);
        k.forEach((id, v) -> d.curfew.put(id, v.intValue()));
        times(tag, "nightPass", d.nightPass);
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
        tag.putLong("lastHome", this.lastHome);
        tag.putIntArray("politics", new int[]{this.leader[0], this.leader[1], this.mood[0], this.mood[1], this.plan, this.stock, this.outcome, this.plotter});
        tag.putLongArray("politicsAt", new long[]{this.meetAt, this.truceFrom, this.ambush, this.energyUntil, this.nightUntil, this.corridorUntil, this.coldUntil, this.nextPost});
        tag.putLongArray("deals", new long[]{this.cityUntil, this.pauseUntil, this.omenAt, this.tenseFrom, this.wokeDay, this.step});
        int[] sum = java.util.Arrays.copyOf(this.today, 8);
        sum[6] = this.woke;
        sum[7] = this.fund;
        tag.putIntArray("today", sum);
        tag.putDouble("strainK", this.strain[0]);
        tag.putDouble("strainS", this.strain[1]);
        tag.putDouble("powerK", this.power[0]);
        tag.putDouble("powerS", this.power[1]);
        ListTag past = new ListTag();
        this.history.forEach(q -> past.add(net.minecraft.nbt.StringTag.valueOf(q)));
        tag.put("history", past);
        tag.putIntArray("said", this.said.stream().mapToInt(Integer::intValue).toArray());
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
        k.clear();
        this.bonds.forEach((id, v) -> k.put(id, (long)v));
        tag.put("bonds", times(k));
        k.clear();
        this.curfew.forEach((id, v) -> k.put(id, (long)v));
        tag.put("curfew", times(k));
        tag.put("nightPass", times(this.nightPass));
        return tag;
    }
}

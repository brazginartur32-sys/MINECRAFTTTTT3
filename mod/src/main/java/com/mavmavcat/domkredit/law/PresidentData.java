package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.war.General;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Кто сейчас президент Кредитограда, что у него в казне, на складах и в планах — и как идут выборы. */
public class PresidentData extends SavedData {
    public static final Codec<PresidentData> CODEC = CompoundTag.CODEC.xmap(PresidentData::fromTag, PresidentData::toTag);
    public static final SavedDataType<PresidentData> TYPE = new SavedDataType<>("domkredit_president", PresidentData::new, CODEC, null);

    // что делают раз в день
    static final int TALK = 0;
    static final int FISH = 1;
    static final int VISIT = 2;
    static final int SPEECH = 3;
    static final int CAKE = 4;
    static final int AMNESTY = 5;
    static final int CAFE = 6;
    static final int POSTER = 7;
    static final int RALLY = 8;
    static final int DEBATE = 9;
    static final int THREAT = 10;
    static final int GIFT = 11;
    static final int PHONE = 12;
    static final int NEWS = 13;
    static final int PURSE = 14;
    static final int HELPERS = 15;
    static final int VOTE = 16;
    static final int SPY = 17;
    static final int PARADE = 18;
    static final int SALUTE = 19;
    static final int FEST = 20;
    static final int MEDAL = 21;
    static final int PARDON = 22;
    static final int SKYWARD = 23;
    static final int FAIR = 24;
    static final int PRESENT = 25;
    static final int SHOW = 26;
    static final int GUESTS = 27;
    static final int ENVOY = 28;

    // стройки
    static final int ROADS = 0;
    static final int POWER = 1;
    static final int SKY = 2;
    static final int SOCIAL = 3;
    static final int WORKS = 4;
    static final int ROCKETS = 5;

    /** Президент-игрок; null — страной правит кто-то из обычных политиков. */
    UUID who;
    String name = "";
    boolean lady;
    long since;
    long until;
    int rating = 55;
    int terms;
    int treasury = 1500;
    /** Налоги: 0 — низкие, 1 — обычные, 2 — высокие. */
    int tax = 1;
    /** Сколько взял из казны себе. */
    int stolen;
    long day = -1L;
    final int[] level = new int[6];
    final long[] ready = new long[6];
    final int[] ammo = new int[]{9, 4, 4, 2, 2, 0};
    /** Ракеты — только по личному приказу, генштаб сам не отвечает. */
    boolean orders;
    /** Доверие президента Штайнбурга, 0–100. */
    int trust = 45;
    final long[] did = new long[32];
    long meetAt;
    /** 0 — переговоры, 1 — рыбалка. */
    int meetKind;
    /** Встречу назначили политики по ходу войны, а не вы сами. */
    boolean auto;
    int mx;
    int my;
    int mz;
    String mname = "";
    /** Что уже исправили в колонии: биты по заключённым. */
    int care;
    /** Начальник колонии знает, что вы приедете. */
    boolean warned;
    /** Комендантский час отменён указом. */
    boolean free;
    final List<General.Aim> marks = new ArrayList<>();
    int phase;
    /** Законы парламента (биты State), министры по постам (−1 — обычный чиновник), папки на столе. */
    int acts;
    final int[] team = {-1, -1, -1, -1, -1};
    int folders = 3;
    int solved;
    /** Сколько кексов съел парламент перед голосованием. */
    int lobby;
    /** Референдум: номер вопроса с единицы (0 — нет) и когда считать. */
    int poll;
    long pollAt;
    long shieldUntil;
    long lightUntil;
    long festUntil;
    boolean statue;
    /** Интервью: сколько вопросов уже было и как приняли ответы. */
    int asked;
    int buzz;
    /** Нарушения закона на посту: пока неприкосновенность, дело лежит. */
    int sins;
    String sin = "";
    int low;

    // выборы
    UUID runner;
    String runName = "";
    /** 0 — ничего, 1 — собирает подписи, 2 — кампания, 3 — второй тур. */
    int stage;
    int signs;
    int support;
    int program = -1;
    long voteAt;
    long banUntil;
    final Set<UUID> signed = new HashSet<>();

    PresidentData() {
        Arrays.fill(this.did, -1L);
    }

    public static PresidentData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** Сегодня этого ещё не делали. */
    boolean fresh(int what, long today) {
        return this.did[what] != today;
    }

    void done(int what, long today) {
        this.did[what] = today;
        this.setDirty();
    }

    void rate(int by) {
        this.rating = Math.max(0, Math.min(100, this.rating + by));
        this.setDirty();
    }

    void trust(int by) {
        this.trust = Math.max(0, Math.min(100, this.trust + by));
        this.setDirty();
    }

    void money(int by) {
        this.treasury = Math.max(0, this.treasury + by);
        this.setDirty();
    }

    private static UUID id(String s) {
        try {
            return s.isEmpty() ? null : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static PresidentData fromTag(CompoundTag t) {
        PresidentData d = new PresidentData();
        d.who = id(t.getStringOr("who", ""));
        d.name = t.getStringOr("name", "");
        d.lady = t.getBooleanOr("lady", false);
        d.since = t.getLongOr("since", 0L);
        d.until = t.getLongOr("until", 0L);
        d.mname = t.getStringOr("mname", "");
        d.sin = t.getStringOr("sin", "");
        d.runner = id(t.getStringOr("runner", ""));
        d.runName = t.getStringOr("runName", "");
        d.day = t.getLongOr("day", -1L);
        d.meetAt = t.getLongOr("meetAt", 0L);
        d.voteAt = t.getLongOr("voteAt", 0L);
        d.banUntil = t.getLongOr("ban", 0L);
        int[] n = t.getIntArray("n").orElse(new int[0]);
        if (n.length >= 18) {
            d.rating = n[0];
            d.terms = n[1];
            d.treasury = n[2];
            d.tax = Math.floorMod(n[3], 3);
            d.stolen = n[4];
            d.trust = n[5];
            d.meetKind = n[6];
            d.mx = n[7];
            d.my = n[8];
            d.mz = n[9];
            d.care = n[10];
            d.phase = n[11];
            d.sins = n[12];
            d.low = n[13];
            d.stage = n[14];
            d.signs = n[15];
            d.support = n[16];
            d.program = n[17];
        }

        int[] st = t.getIntArray("state").orElse(new int[0]);
        if (st.length >= 13) {
            d.acts = st[0];
            System.arraycopy(st, 1, d.team, 0, 5);
            d.folders = st[6];
            d.solved = st[7];
            d.lobby = st[8];
            d.poll = st[9];
            d.statue = st[10] != 0;
            d.asked = st[11];
            d.buzz = st[12];
        }

        long[] when = t.getLongArray("stateAt").orElse(new long[0]);
        if (when.length >= 4) {
            d.pollAt = when[0];
            d.shieldUntil = when[1];
            d.lightUntil = when[2];
            d.festUntil = when[3];
        }

        int f = t.getIntOr("flags", 0);
        d.orders = (f & 1) != 0;
        d.auto = (f & 2) != 0;
        d.warned = (f & 4) != 0;
        d.free = (f & 8) != 0;
        copy(t.getIntArray("level").orElse(new int[0]), d.level);
        copy(t.getIntArray("ammo").orElse(new int[0]), d.ammo);
        copy(t.getLongArray("ready").orElse(new long[0]), d.ready);
        copy(t.getLongArray("did").orElse(new long[0]), d.did);
        for (Tag q : t.getListOrEmpty("marks")) {
            if (q instanceof CompoundTag c) {
                d.marks.add(new General.Aim(c.getStringOr("n", ""), c.getIntOr("g", 0), c.getIntOr("x", 0), c.getIntOr("y", 0), c.getIntOr("z", 0)));
            }
        }

        for (String s : t.getStringOr("signed", "").split(",")) {
            UUID u = id(s);
            if (u != null) {
                d.signed.add(u);
            }
        }

        return d;
    }

    private static void copy(int[] from, int[] to) {
        System.arraycopy(from, 0, to, 0, Math.min(from.length, to.length));
    }

    private static void copy(long[] from, long[] to) {
        System.arraycopy(from, 0, to, 0, Math.min(from.length, to.length));
    }

    CompoundTag toTag() {
        CompoundTag t = new CompoundTag();
        t.putString("who", this.who == null ? "" : this.who.toString());
        t.putString("name", this.name);
        t.putBoolean("lady", this.lady);
        t.putLong("since", this.since);
        t.putLong("until", this.until);
        t.putString("mname", this.mname);
        t.putString("sin", this.sin);
        t.putString("runner", this.runner == null ? "" : this.runner.toString());
        t.putString("runName", this.runName);
        t.putLong("day", this.day);
        t.putLong("meetAt", this.meetAt);
        t.putLong("voteAt", this.voteAt);
        t.putLong("ban", this.banUntil);
        t.putIntArray("n", new int[]{
            this.rating, this.terms, this.treasury, this.tax, this.stolen, this.trust, this.meetKind, this.mx, this.my, this.mz, this.care, this.phase, this.sins, this.low, this.stage, this.signs, this.support,
            this.program
        });
        t.putInt("flags", (this.orders ? 1 : 0) | (this.auto ? 2 : 0) | (this.warned ? 4 : 0) | (this.free ? 8 : 0));
        t.putIntArray("state", new int[]{
            this.acts, this.team[0], this.team[1], this.team[2], this.team[3], this.team[4], this.folders, this.solved, this.lobby, this.poll, this.statue ? 1 : 0, this.asked, this.buzz
        });
        t.putLongArray("stateAt", new long[]{this.pollAt, this.shieldUntil, this.lightUntil, this.festUntil});
        t.putIntArray("level", this.level);
        t.putIntArray("ammo", this.ammo);
        t.putLongArray("ready", this.ready);
        t.putLongArray("did", this.did);
        ListTag l = new ListTag();
        for (General.Aim a : this.marks) {
            CompoundTag c = new CompoundTag();
            c.putString("n", a.name());
            c.putInt("g", a.group());
            c.putInt("x", a.x());
            c.putInt("y", a.y());
            c.putInt("z", a.z());
            l.add(c);
        }

        t.put("marks", l);
        t.putString("signed", String.join(",", this.signed.stream().map(UUID::toString).toList()));
        return t;
    }
}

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
    /** Какой чертёж участка уже построен (растёт — здание перестраивается по месту). */
    public int look;
    /** Суд и колония: 0 — место не выбрано, 1 — выбрано, 2 — негде; угол, высота, готовые столбцы (−1 — построено), чертёж. */
    public int camp;
    public int cx;
    public int cy;
    public int cz;
    public int ccols;
    public int clook;
    /** Верховная Рада: состояние, угол x y z, поворот, сколько столбцов стоит (−1 — всё), запас. */
    public int[] rada = new int[7];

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

        d.look = tag.getIntOr("look", 0);
        int[] ra = tag.getIntArray("rada").orElse(new int[0]);
        if (ra.length >= 7) {
            d.rada = ra.clone();
        }

        int[] c = tag.getIntArray("camp").orElse(new int[0]);
        if (c.length >= 6) {
            d.camp = c[0];
            d.cx = c[1];
            d.cy = c[2];
            d.cz = c[3];
            d.ccols = c[4];
            d.clook = c[5];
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
        tag.putInt("look", this.look);
        tag.putIntArray("rada", this.rada.clone());
        tag.putIntArray("camp", new int[]{this.camp, this.cx, this.cy, this.cz, this.ccols, this.clook});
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
        /** Где сейчас задержанный: одна из стадий ниже. */
        public int stage;
        /** Статья, по которой задержан, и сила доказательств: 0 — нет, 3 — поймали с поличным. */
        public String charge = "";
        public int evidence;
        /** Что было на задержании и допросе: сопротивление, ложь следователю, признание, раскаяние, адвокат (1 — свой). */
        public int resisted;
        public int lies;
        public boolean confessed;
        public boolean sorry;
        /** Просил в суде на коленях: 2 — растрогал, 1 — услышали, 0 — не просил или без толку, −1 — разозлил. Живёт до приговора. */
        public int mercy;
        public int lawyer;
        /** Все статьи дела (биты Crime.ALL): и в розыске, и под стражей. */
        public int deeds;
        /** За границей: этап розыска, сколько секунд он длится, сколько секунд дело заморожено войной (см. Abroad). */
        public int hide;
        public int hideFor;
        public int frozen;
        /** При каком hide отправили нынешний запрос о выдаче. */
        public int asked;
        /** Ущерб хозяину и возмещён ли он. */
        public int damage;
        public boolean paid;
        /** Обыскан ли после задержания и что запрещённое нашли (биты Search). */
        public boolean searched;
        public int found;
        /** План побега (Plan), подозрение охраны 0…100, кукла на койке, в какой день подслушал пароль. */
        public int plan;
        public int sus;
        public boolean doll;
        public int password = -1;
        /** Допрос пройден — ждёт суда. */
        public boolean heard;
        /** Условный срок действует до этого времени; число приговоров. */
        public long probation;
        public int convictions;
        /** Судимость (см. Convict): сколько ей осталось, когда погаснет (0 — отсчёт стоит), сколько было всего и за что. */
        public long cleanFor;
        public long cleanAt;
        public long cleanAll;
        public String crime = "";
        /** Фото в деле (1 — улыбка, 2 — серьёзное, 3 — рожа), предлагал ли взятку, сдал ли других, потрачен ли звонок. */
        public int mug;
        public boolean bribe;
        public boolean deal;
        public boolean called;
        /** Колония: сколько игровых тиков осталось и сколько было назначено. */
        public long termLeft;
        public long termAll;
        /** Поощрения, взыскания, карцер (игровых тиков), лицевой счёт. */
        public int goods;
        public int bads;
        public long shizo;
        public int account;
        /** В какой день вернулся с отсидки (0 — не сидел): соседи встречают. */
        public long back;
        /** Распорядок одного дня: номер дня, сшито рукавиц, что уже отмечено (биты Colony). */
        public long day = -1L;
        public int sewn;
        public int marks;
        /** Подкоп: есть ли ложка, готовность 0…100. */
        public boolean spoon;
        public int dug;
        public boolean appealed;
        /** Сбежал из колонии: срок ждёт. */
        public boolean fugitive;
        /** Жизнь в колонии: кличка, уважение своих (−100…100), сколько раз стучал. */
        public String nick = "";
        public int rep;
        public int snitch;
        /** Запрещённое (биты Life), связанные простыни, где спрятано (0 — при себе). */
        public int bag;
        public int rope;
        public int stash;
        /** Беглец: насколько его узнают (0…100), сколько раз бегал. */
        public int heat;
        public int runs;
        /** Колония разбита: временно сидит в участке. */
        public boolean moved;
        public int fights;
        public int wins;
        /** Что уже было за этот срок (биты Life). */
        public int past;
        /** Что было раньше: строки для телефона, новые в начале. */
        public final java.util.List<String> history = new java.util.ArrayList<>();
        public static final int FREE = 0;
        /** Задержан, едет в участок. */
        public static final int TAKEN = 1;
        /** Изолятор: ждёт следователя или суда. */
        public static final int HELD = 2;
        /** На допросе. */
        public static final int ASKED = 3;
        /** Везут в суд или идёт заседание. */
        public static final int TRIAL = 4;
        /** Камера участка — срок в секундах. */
        public static final int JAIL = 5;
        /** Колония — срок в игровых часах. */
        public static final int COLONY = 6;

        /** Статьи нынешнего дела; дела нет — пусто. */
        int deeds() {
            String c = Crime.main(this);
            return c.isEmpty() ? 0 : this.deeds | Crime.bit(c);
        }

        public void note(long day, String text) {
            this.history.add(0, "День " + (day + 1L) + ": " + text);
            while (this.history.size() > 12) {
                this.history.remove(this.history.size() - 1);
            }
        }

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
            t.putString("charge", this.charge);
            t.putIntArray(
                "case",
                new int[]{
                    this.stage, this.evidence, this.resisted, this.lies, this.confessed ? 1 : 0, this.sorry ? 1 : 0, this.lawyer, this.damage, this.paid ? 1 : 0, this.heard ? 1 : 0,
                    this.convictions, this.goods, this.bads, this.account, this.sewn, this.marks, this.spoon ? 1 : 0, this.dug, this.appealed ? 1 : 0, this.fugitive ? 1 : 0
                }
            );
            t.putIntArray("plan", new int[]{this.plan, this.sus, this.doll ? 1 : 0, this.password});
            t.putIntArray("search", new int[]{this.searched ? 1 : 0, this.found});
            t.putInt("deeds", this.deeds);
            t.putLongArray("clean", new long[]{this.cleanFor, this.cleanAt, this.cleanAll});
            t.putString("crime", this.crime);
            t.putIntArray("mug", new int[]{this.mug, this.bribe ? 1 : 0, this.deal ? 1 : 0, this.called ? 1 : 0});
            t.putIntArray("hide", new int[]{this.hide, this.hideFor, this.frozen, this.asked});
            t.putString("nick", this.nick);
            t.putIntArray(
                "life", new int[]{this.rep, this.snitch, this.bag, this.rope, this.stash, this.heat, this.runs, this.moved ? 1 : 0, this.fights, this.wins, this.past}
            );
            t.putLongArray("terms", new long[]{this.probation, this.termLeft, this.termAll, this.shizo, this.day, this.back});
            t.putString("history", String.join("\n", this.history));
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

            r.charge = t.getStringOr("charge", "");
            int[] c = t.getIntArray("case").orElse(new int[0]);
            if (c.length >= 20) {
                r.stage = c[0];
                r.evidence = c[1];
                r.resisted = c[2];
                r.lies = c[3];
                r.confessed = c[4] != 0;
                r.sorry = c[5] != 0;
                r.lawyer = c[6];
                r.damage = c[7];
                r.paid = c[8] != 0;
                r.heard = c[9] != 0;
                r.convictions = c[10];
                r.goods = c[11];
                r.bads = c[12];
                r.account = c[13];
                r.sewn = c[14];
                r.marks = c[15];
                r.spoon = c[16] != 0;
                r.dug = c[17];
                r.appealed = c[18] != 0;
                r.fugitive = c[19] != 0;
            } else if (r.jailed) {
                // миры до 1.29: сидел в камере — досиживает там же
                r.stage = JAIL;
            }

            r.deeds = t.getIntOr("deeds", 0);
            long[] cl = t.getLongArray("clean").orElse(new long[0]);
            if (cl.length >= 3) {
                r.cleanFor = cl[0];
                r.cleanAt = cl[1];
                r.cleanAll = cl[2];
            }

            r.crime = t.getStringOr("crime", "");
            int[] mg = t.getIntArray("mug").orElse(new int[0]);
            if (mg.length >= 4) {
                r.mug = mg[0];
                r.bribe = mg[1] != 0;
                r.deal = mg[2] != 0;
                r.called = mg[3] != 0;
            }

            int[] a = t.getIntArray("hide").orElse(new int[0]);
            if (a.length >= 3) {
                r.hide = a[0];
                r.hideFor = a[1];
                r.frozen = a[2];
                r.asked = a.length > 3 ? a[3] : 0;
            }

            int[] w = t.getIntArray("search").orElse(new int[0]);
            if (w.length >= 2) {
                r.searched = w[0] != 0;
                r.found = w[1];
            }

            int[] z = t.getIntArray("plan").orElse(new int[0]);
            if (z.length >= 4) {
                r.plan = z[0];
                r.sus = z[1];
                r.doll = z[2] != 0;
                r.password = z[3];
            }

            r.nick = t.getStringOr("nick", "");
            int[] f = t.getIntArray("life").orElse(new int[0]);
            if (f.length >= 11) {
                r.rep = f[0];
                r.snitch = f[1];
                r.bag = f[2];
                r.rope = f[3];
                r.stash = f[4];
                r.heat = f[5];
                r.runs = f[6];
                r.moved = f[7] != 0;
                r.fights = f[8];
                r.wins = f[9];
                r.past = f[10];
            }

            long[] q = t.getLongArray("terms").orElse(new long[0]);
            if (q.length >= 5) {
                r.probation = q[0];
                r.termLeft = q[1];
                r.termAll = q[2];
                r.shizo = q[3];
                r.day = q[4];
                r.back = q.length > 5 ? q[5] : 0L;
            }

            for (String h : t.getStringOr("history", "").split("\n")) {
                if (!h.isEmpty()) {
                    r.history.add(h);
                }
            }

            return r;
        }
    }
}

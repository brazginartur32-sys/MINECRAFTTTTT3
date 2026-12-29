package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.Eldaria;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.rail.Travel;
import com.mavmavcat.domkredit.war.WarData;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Разыскиваемый уехал в Штайнбург. Наш наряд туда не ездит, поэтому дальше дело движется бумагами.
 * Мир: ориентировка, запрос о выдаче, а если его приняли — местная полиция сама ищет, вяжет и везёт к своим.
 * Война: запросы заморожены, архив участка может сгореть вместе с делом, а мирный договор приносит амнистию.
 * И всё это время идёт срок давности: отсиделся — дело списали.
 */
public final class Abroad {
    /** Этапы (Record.hideFor): ещё не запрашивали, запрос отправлен, запрос принят — ищут, отказано. */
    static final int NONE = 0;
    static final int SENT = 1;
    static final int SOUGHT = 2;
    static final int REFUSED = 3;
    /** Record.frozen: сказали о заморозке; был в розыске во время войны; архив уже сгорел в этот прилёт. */
    private static final int TOLD = 1;
    private static final int WARTIME = 2;
    private static final int BURNED = 4;
    private static final int DAY = 24000;
    private static final Map<UUID, Long> CLOCK = new HashMap<>();
    private static final Map<UUID, Boolean> SIDE = new HashMap<>();
    private static final Map<UUID, Hunt> HUNT = new HashMap<>();
    /** На границе узнали: дома уже ждут. */
    private static final Set<UUID> KNOWN = new HashSet<>();
    /** Пограничник узнал на выезде: через секунду подойдёт наряд. */
    private static final Map<UUID, Long> POST = new HashMap<>();
    /** Ударил жителя Штайнбурга: сколько раз и когда. */
    private static final Map<UUID, long[]> HIT = new HashMap<>();

    /** Как его ищут в Штайнбурге. */
    private static final class Hunt {
        /** Когда придут в следующий раз (часы полиции). */
        long next;
        int knocks;
        int lost;
        int sms;
        /** Договорённость со следователем: до какого значения hide она действует. */
        int deal;
    }

    private Abroad() {
    }

    static void reset() {
        CLOCK.clear();
        SIDE.clear();
        HUNT.clear();
        KNOWN.clear();
        POST.clear();
        HIT.clear();
    }

    static void clear(LawData.Record r) {
        r.hide = 0;
        r.hideFor = NONE;
        r.asked = 0;
        // разбитый участок сгорает один раз, какое бы дело в нём ни лежало
        r.frozen &= BURNED;
    }

    private static void tell(ServerPlayer p, String key, Object... more) {
        ModChat.send(p, LawService.police(Lines.pick(p, key, more)));
    }

    private static void local(ServerPlayer p, String key, Object... more) {
        ModChat.send(p, Country.tag("Полиция Штайнбурга", Lines.pick(p, key, more)));
    }

    private static Hunt hunt(ServerPlayer p) {
        return HUNT.computeIfAbsent(p.getUUID(), k -> new Hunt());
    }

    // ------------------------------------------------------------------ раз в секунду

    /** Для каждого, кого ищут. true — он за границей (или дело только что закрыли): наш наряд не едет. */
    static boolean second(ServerPlayer p, LawData.Record r, long now) {
        MinecraftServer server = p.level().getServer();
        UUID id = p.getUUID();
        boolean away = Country.away(p);
        long cal = BankService.now(server);
        Long last = CLOCK.put(id, cal);
        int step = last == null ? 0 : (int)Math.max(0L, Math.min(DAY, cal - last));
        Boolean was = SIDE.put(id, away);
        war(p, r, server);
        if (r.wanted.isEmpty()) {
            return true;
        }

        Long post = POST.get(id);
        if (post != null && now >= post) {
            POST.remove(id);
            if (!Shift.alarm() && !Patrol.active(id) && !Custody.busy(p)) {
                Patrol.post(p);
            }
        }

        if (!away) {
            if (Boolean.TRUE.equals(was)) {
                home(p, r, now);
            }

            return false;
        }

        if (was == null ? r.hide == 0 : !was) {
            hunt(p).next = 0L;
            tell(p, WarService.phase(server) == WarData.WAR ? "abroad.arrive.war" : "abroad.arrive");
            Custody.dirty(p);
        }

        if (was == null && r.hide > 0) {
            // только зашёл в мир: наряд не стоит на пороге с первой секунды
            Hunt h = hunt(p);
            h.next = Math.max(h.next, now + (50 + p.getRandom().nextInt(40)) * 20L);
        }

        r.hide += step;
        if (r.hide >= limit(server, r)) {
            LawService.drop(p, r, Lines.pick(p, "abroad.old", "статья", r.wanted), "дело списано за давностью — пересидел в Штайнбурге");
            Scene.title(p, Component.literal("ДЕЛО СПИСАНО").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), Component.literal("Срок давности вышел. Можно домой").withStyle(ChatFormatting.YELLOW), 70);
            Custody.dirty(p);
            return true;
        }

        paper(p, r, server, now);
        return true;
    }

    /** Сколько надо отсидеться, чтобы дело списали; на войне следователей мало — срок идёт вдвое быстрее. */
    static int limit(MinecraftServer server, LawData.Record r) {
        int t = switch (Crime.danger(r)) {
            case 0 -> 2 * DAY;
            case 1 -> 4 * DAY;
            case 2 -> 6 * DAY;
            default -> 9 * DAY;
        };
        t += Crime.main(r).equals(Crime.ESCAPE) ? 3 * DAY : 0;
        return WarService.phase(server) == WarData.WAR ? t / 2 : t;
    }

    /** Война в делах тех, кого ищут, — где бы они ни были: архив горит, мир амнистирует. */
    private static void war(ServerPlayer p, LawData.Record r, MinecraftServer server) {
        int phase = WarService.phase(server);
        if (!PoliceHouse.broken(server)) {
            r.frozen &= ~BURNED;
        } else if ((r.frozen & BURNED) == 0) {
            r.frozen |= BURNED;
            String c = Crime.main(r);
            if (r.evidence > 0 && !c.equals(Crime.ESCAPE) && !c.equals(Crime.UNPAID)) {
                r.evidence--;
                if (r.evidence == 0 && Crime.danger(r) <= 1) {
                    LawService.drop(p, r, Lines.pick(p, "abroad.burned.all"), "дело сгорело вместе с архивом участка");
                    Custody.dirty(p);
                    return;
                }

                tell(p, "abroad.burned");
                Custody.dirty(p);
            }
        }

        if (phase == WarData.WAR) {
            r.frozen |= WARTIME;
        } else if (phase == WarData.PEACE && (r.frozen & WARTIME) != 0) {
            r.frozen &= ~WARTIME;
            int d = Crime.danger(r);
            if (d <= 1) {
                LawService.drop(p, r, Lines.pick(p, "abroad.amnesty", "статья", r.wanted), "амнистия по случаю мира");
                Scene.title(p, Component.literal("АМНИСТИЯ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), Component.literal("Мир подписан, дело закрыто").withStyle(ChatFormatting.YELLOW), 70);
            } else if (d == 2) {
                r.evidence = Math.max(0, r.evidence - 1);
                r.hide += DAY;
                tell(p, "abroad.amnesty.half");
            } else {
                tell(p, "abroad.amnesty.no");
            }

            Custody.dirty(p);
        }
    }

    // ------------------------------------------------------------------ бумаги

    private static void paper(ServerPlayer p, LawData.Record r, MinecraftServer server, long now) {
        Hunt h = hunt(p);
        letters(p, r, h, server, now);
        int phase = WarService.phase(server);
        if (phase == WarData.WAR || phase == WarData.ULTIMATUM || phase == WarData.TRUCE) {
            // посольство закрыто: искать по чужой бумаге местные не станут
            if ((r.frozen & TOLD) == 0) {
                r.frozen |= TOLD;
                tell(p, "abroad.frozen");
                Custody.dirty(p);
            }

            return;
        }

        if ((r.frozen & TOLD) != 0) {
            r.frozen &= ~TOLD;
            r.hideFor = NONE;
            tell(p, "abroad.thaw");
        }

        if (r.hideFor != REFUSED && Eldaria.hasCitizenPassport(p)) {
            r.hideFor = REFUSED;
            tell(p, "abroad.citizen");
            Custody.dirty(p);
            return;
        }

        switch (r.hideFor) {
            case NONE -> {
                if (Crime.danger(r) == 0) {
                    r.hideFor = REFUSED;
                    tell(p, "abroad.petty");
                } else {
                    r.hideFor = SENT;
                    r.asked = r.hide;
                    tell(p, "abroad.sent", "статья", r.wanted);
                }

                Custody.dirty(p);
            }
            case SENT -> {
                int rel = Country.get(server).relations;
                int wait = rel >= 70 ? 5000 : rel >= 40 ? 9000 : 18000;
                // за тяжёлое торопят
                if (rel >= 20 && r.hide - r.asked >= (Crime.danger(r) >= 3 ? wait * 2 / 3 : wait)) {
                    r.hideFor = SOUGHT;
                    h.next = now + (45 + p.getRandom().nextInt(40)) * 20L;
                    local(p, "abroad.sought");
                    Messenger.post(server, Messenger.BORDER, "📋 " + Lines.pick(p, "abroad.news"));
                    Custody.dirty(p);
                }
            }
            case SOUGHT -> visit(p, r, h, now);
            default -> {
            }
        }
    }

    /** Следователь пишет: сперва предлагает договориться, потом просто скучает. */
    private static void letters(ServerPlayer p, LawData.Record r, Hunt h, MinecraftServer server, long now) {
        h.sms++;
        if (h.sms == 150 && Crime.danger(r) > 0) {
            h.deal = r.hide + DAY;
            tell(p, "abroad.deal");
        } else if (h.sms > 150 && (h.sms - 150) % 420 == 0) {
            tell(p, "abroad.sms");
        }
    }

    /** Договорились: вернулся сам в срок — оформят явку с повинной. Срабатывает один раз. */
    static boolean deal(ServerPlayer p) {
        Hunt h = HUNT.get(p.getUUID());
        if (h == null || h.deal <= 0) {
            return false;
        }

        boolean ok = Custody.rec(p).hide < h.deal;
        h.deal = 0;
        return ok;
    }

    // ------------------------------------------------------------------ местная полиция

    private static void visit(ServerPlayer p, LawData.Record r, Hunt h, long now) {
        if (now < h.next || Patrol.active(p.getUUID()) || Custody.busy(p) || WarService.alert(true) || !p.isAlive() || p.isSleeping() || p.isSpectator()) {
            return;
        }

        if (Platform.aboard(p)) {
            // за поездом не бегают
            h.next = now + 200L;
            return;
        }

        boolean roof = !p.level().canSeeSky(p.blockPosition().above());
        if (!CityLife.inCity(p) && p.getRandom().nextInt(100) < 60) {
            // в лесу и в поездах ищут без азарта
            h.next = now + 900L;
            return;
        }

        if (roof && CityLife.atHome(p, 0) && ++h.knocks < 3) {
            h.next = now + (70 + p.getRandom().nextInt(50)) * 20L;
            for (int i = 0; i < 3; i++) {
                p.level().playSound(null, p.blockPosition(), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 0.45F, 0.8F + i * 0.1F);
            }

            ModChat.send(p, Component.literal("Из-за двери: ").withStyle(ChatFormatting.DARK_GREEN).append(Component.literal("«" + Lines.pick(p, h.knocks == 1 ? "abroad.knock" : "abroad.knock.last") + "»").withStyle(ChatFormatting.WHITE)));
            return;
        }

        if (h.knocks >= 3) {
            h.knocks = 0;
            local(p, "abroad.warrant");
        }

        h.next = now + (Patrol.abroad(p) ? 110 + p.getRandom().nextInt(80) : 20) * 20L;
    }

    /** Ушёл от местных: трижды — и бумагу вернут «за ненахождением», а новую ждать заново. */
    static void lost(ServerPlayer p) {
        LawData.Record r = Custody.rec(p);
        Hunt h = hunt(p);
        h.next = LawService.now(p.level().getServer()) + (100 + p.getRandom().nextInt(70)) * 20L;
        if (++h.lost >= 3) {
            h.lost = 0;
            r.hideFor = SENT;
            r.asked = r.hide;
            tell(p, "abroad.gone");
            Custody.dirty(p);
        } else {
            local(p, "abroad.lost");
        }
    }

    /** Ищет ли его местная полиция прямо сейчас. */
    public static boolean sought(ServerPlayer p) {
        LawData.Record r = LawData.get(p.level().getServer()).records.get(p.getUUID());
        return r != null && !r.wanted.isEmpty() && r.hideFor == SOUGHT && !WarService.closed(p.level().getServer());
    }

    /**
     * Показал паспорт за стойкой (гостиница, контракт, ратуша, обменник), а листовка висит у них же под стеклом.
     * Служащий улыбается и тянется к телефону: у того, кто это заметил, есть полминуты.
     */
    public static void desk(ServerPlayer p, int chance) {
        LawData.Record r = LawData.get(p.level().getServer()).records.get(p.getUUID());
        if (r == null || r.wanted.isEmpty() || p.isCreative() || WarService.alert(true) || Custody.busy(p)) {
            return;
        }

        com.mavmavcat.domkredit.rail.CityNpcEntity n = null;
        for (com.mavmavcat.domkredit.rail.CityNpcEntity c : p.level().getEntitiesOfClass(com.mavmavcat.domkredit.rail.CityNpcEntity.class, p.getBoundingBox().inflate(6.0))) {
            if (c.role() != com.mavmavcat.domkredit.rail.CityNpcEntity.RESIDENT && (n == null || c.distanceToSqr(p) < n.distanceToSqr(p))) {
                n = c;
            }
        }

        if (n == null || !sought(p) || p.getRandom().nextInt(100) >= chance) {
            return;
        }

        Hunt h = hunt(p);
        long at = LawService.now(p.level().getServer()) + (26 + p.getRandom().nextInt(12)) * 20L;
        if (h.next <= at || Patrol.active(p.getUUID())) {
            // и так уже едут
            return;
        }

        h.next = at;
        n.sayTo(p, Lines.pick(p, "abroad.desk"));
        n.gesture(com.mavmavcat.domkredit.entity.Act.PHONE, 110, com.mavmavcat.domkredit.ModItems.PHONE);
    }

    /** Прохожий узнал по листовке. */
    public static String folk(ServerPlayer p) {
        return sought(p) && p.getRandom().nextInt(100) < 45 ? Lines.pick(p, "abroad.folk") : null;
    }

    // ------------------------------------------------------------------ граница

    /** Вернулся: наши узнают об этом сразу (если его видел пограничник) или от соседей. */
    private static void home(ServerPlayer p, LawData.Record r, long now) {
        boolean known = KNOWN.remove(p.getUUID());
        r.hideFor = NONE;
        r.frozen &= ~TOLD;
        r.nextPatrol = now + (known ? 7 + p.getRandom().nextInt(9) : 55 + p.getRandom().nextInt(60)) * 20L;
        Hunt h = HUNT.get(p.getUUID());
        tell(p, h != null && h.deal > r.hide ? "abroad.home.deal" : known ? "abroad.home.known" : "abroad.home");
        Custody.dirty(p);
    }

    /** Автобус эвакуации или высылка: у дверей уже стоят со списком. */
    public static void met(ServerPlayer p) {
        if (LawService.wanted(p)) {
            KNOWN.add(p.getUUID());
        }
    }

    /**
     * Паспортный контроль смотрит в список. null — пропустили; текст — нет, и наряд уже идёт.
     * На выезде узнают не всегда: мелочь — никогда, тяжёлое дело — почти наверняка. На въезде домой узнают всегда, но виду не подадут.
     */
    public static String check(ServerPlayer p, boolean leaving) {
        if (President.is(p)) {
            return null;
        }

        MinecraftServer server = p.level().getServer();
        LawData.Record r = LawData.get(server).record(p.getUUID());
        if (r.wanted.isEmpty() || r.jailed) {
            return null;
        }

        if (!leaving) {
            KNOWN.add(p.getUUID());
            ModChat.send(p, Country.tag("Пограничник", Lines.pick(p, "abroad.border.back")));
            return null;
        }

        int d = Crime.danger(r);
        int chance = d > 0 && WarService.closed(server) ? 100 : new int[]{0, 35, 60, 85}[d];
        if (p.getRandom().nextInt(100) >= chance) {
            if (d > 0) {
                ModChat.send(p, Country.tag("Пограничник", Lines.pick(p, "abroad.border.luck")));
            }

            return null;
        }

        if (Shift.alarm()) {
            return Lines.pick(p, "abroad.border.alarm");
        }

        POST.put(p.getUUID(), LawService.now(server) + 25L);
        return Lines.pick(p, "abroad.border.caught");
    }

    // ------------------------------------------------------------------ поймали

    /** Взяли местные: можно попросить убежища или предложить денег; иначе — электричка и передача нашим из рук в руки. */
    static void caught(ServerPlayer p, List<PoliceEntity> cops, boolean calmly) {
        LawData.Record r = Custody.rec(p);
        Event s = new Event(p, "выдача");
        for (PoliceEntity c : cops) {
            c.puppet();
            s.cast.add(c);
        }

        PoliceEntity a = cops.get(0);
        PoliceEntity b = cops.size() > 1 ? cops.get(1) : a;
        Vec3 at = Scene.ground(p.level(), p);
        float yaw = p.getYRot();
        s.run(() -> {
            s.hold(at, yaw, calmly ? EscortEntity.HANDS : EscortEntity.STAND);
            Scene.title(p, Component.literal("ПОЛИЦИЯ ШТАЙНБУРГА").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD), Component.literal(calmly ? "Руки видят. Стойте смирно" : "Догнали. И даже не запыхались").withStyle(ChatFormatting.YELLOW), 40);
        });
        Grab.Manner how = new Grab.Manner(calmly, Math.min(2, Crime.danger(r)));
        how.bent = false;
        Grab.player(s, () -> a, () -> b == a ? null : b, how, Lines.pick(p, "polizei.lie"), Lines.pick(p, "polizei.frisk"));
        OfficerEntity[] o = new OfficerEntity[1];
        s.run(() -> {
            o[0] = twin(s, b);
            s.front = b == a ? null : o[0];
            s.rear = a;
        }).pause(6);
        s.say(() -> o[0], "polizei.papers", 46, "статья", r.wanted);
        String job = Eldaria.jobOf(p);
        String house = Eldaria.houseOf(p);
        int rel = Country.get(s.server).relations;
        int odds = (rel < 40 ? 45 : 15) + (job != null ? 20 : 0) + (house != null ? 25 : 0) + (Eldaria.resident(s.server, p.getUUID()) ? 15 : 0) - 20 * Math.max(0, Crime.danger(r) - 1);
        s.ask(
            () -> o[0], 300, 2, () -> List.of(s.line("polizei.last"), "Дальше — электричка и передача вашей полиции."),
            () -> List.of(
                Event.opt("Прошу убежища", odds >= 50 ? "У вас здесь жизнь: могут и поверить" : odds >= 25 ? "Шансы есть, небольшие" : "Без дома и работы здесь — почти без шансов", () -> asylum(s, o, odds)),
                Event.opt("Может, договоримся? (40 ₮)", "Вахмистры честные. Обычно", () -> bribe(s, o)),
                Event.opt("Молчать", "", () -> extradite(s, o, false))
            )
        );
        Custody.start(p, s);
    }

    /** Тот же человек, но с ним можно говорить (окно выбора умеет только OfficerEntity). */
    static OfficerEntity twin(Scene s, ModNpc old) {
        String name = old.getCustomName() == null ? "Полицейский" : old.getCustomName().getString();
        int skin = old instanceof PoliceEntity q ? q.skin() : old instanceof OfficerEntity f ? f.skin() : 0;
        OfficerEntity n = s.actor(OfficerEntity.CONVOY, skin, name, old.position(), old.getYRot());
        if (n != null) {
            n.act(old.act());
            s.dismiss(old);
        }

        return n;
    }

    private static void asylum(Event s, OfficerEntity[] o, int odds) {
        s.say(() -> o[0], "polizei.asylum", 60);
        if (s.p.getRandom().nextInt(100) < odds) {
            s.say(() -> o[0], "polizei.asylum.yes", 60);
            s.run(() -> {
                s.r.hideFor = REFUSED;
                Travel.record(s.p, "предоставлено временное убежище");
                Custody.dirty(s.p);
            });
            let(s, o);
        } else {
            s.say(() -> o[0], "polizei.asylum.no", 50);
            extradite(s, o, false);
        }
    }

    private static void bribe(Event s, OfficerEntity[] o) {
        String why = Country.pay(s.p, 40, "потерянный кошелёк");
        if (why != null) {
            s.say(() -> o[0], "polizei.bribe.poor", 46);
            extradite(s, o, true);
        } else if (s.p.getRandom().nextInt(100) < 35) {
            s.say(() -> o[0], "polizei.bribe.yes", 50);
            s.run(() -> hunt(s.p).next = LawService.now(s.server) + 4800L);
            let(s, o);
        } else {
            s.say(() -> o[0], "polizei.bribe.no", 50);
            extradite(s, o, true);
        }
    }

    /** Наручники сняли, вахмистры уходят. */
    private static void let(Event s, OfficerEntity[] o) {
        Grab.off(s, () -> s.rear == null ? o[0] : s.rear, null, s.p.getYRot());
        s.run(() -> s.also(Custody.withdraw(s, List.copyOf(s.cast), null))).join(280);
    }

    /** bribe — предлагал деньги: это впишут в сопроводительную. */
    private static void extradite(Event s, OfficerEntity[] o, boolean bribe) {
        ServerPlayer p = s.p;
        Vec3 to = Travel.homeStop();
        s.say(() -> o[0], "polizei.train", 44);
        s.run(() -> s.fade((WarService.closed(s.server) ? "Автобус через закрытую границу." : "Электричка.") + " Два вахмистра, один термос и вы посередине…")).pause(60);
        OfficerEntity[] mine = new OfficerEntity[2];
        s.run(() -> {
            BlockPos home = LawService.home(p);
            boolean deal = deal(p);
            LawService.detain(p);
            // искать пришлось за границей — это отягчает; предлагал деньги — тоже
            s.r.resisted = 1;
            s.r.confessed = false;
            if (deal) {
                // договаривались, что приедет сам
                ModChat.send(p, LawService.police("Следователь Ковальчук передаёт: «Мы же договаривались — сами. А вас привезли». Явки с повинной не будет."));
            }

            s.r.lies += bribe ? 1 : 0;
            s.r.returnPos = home.asLong();
            Travel.deport(p);
            HUNT.remove(p.getUUID());
            SIDE.put(p.getUUID(), false);
            Vec3 at = to == null ? Vec3.atBottomCenterOf(home) : to;
            if (to != null) {
                RailService.debugBuildAround(s.server, (int)to.x, (int)to.z, 2);
            }

            s.level.getChunk(BlockPos.containing(at));
            float yaw = Walk.roomy(s.level, at, 0.0F);
            s.hold(at, yaw, EscortEntity.CUFFED);
            Vec3 f = Grab.forward(yaw);
            Vec3 l = new Vec3(f.z, 0.0, -f.x);
            for (ModNpc n : new ModNpc[]{s.front, s.rear}) {
                if (n != null) {
                    n.stand(Walk.beside(s.level, at, l.scale(n == s.rear ? 0.8 : -0.8)), yaw);
                    n.act(n == s.rear ? Act.HOLD : Act.HOLD_LEFT);
                }
            }

            int k = p.getRandom().nextInt(PoliceEntity.NAMES.length);
            for (int i = 0; i < 2; i++) {
                Vec3 q = Walk.beside(s.level, at, f.scale(5.0).add(l.scale(i == 0 ? 0.7 : -0.7)));
                mine[i] = s.actor(OfficerEntity.CONVOY, 0, "Участковый " + PoliceEntity.NAMES[(k + i) % PoliceEntity.NAMES.length], q, yaw + 180.0F);
            }
        }).pause(12).run(s::show).pause(16);
        s.then("подходят", 120, null, () -> {
            Vec3 at = s.esc.position();
            Vec3 f = Grab.forward(s.esc.getYRot());
            Vec3 l = new Vec3(f.z, 0.0, -f.x);
            boolean x = Grab.near(mine[0], Walk.beside(s.level, at, f.scale(1.9).add(l.scale(0.6))), 0.16, at);
            boolean y = Grab.near(mine[1], Walk.beside(s.level, at, f.scale(1.9).add(l.scale(-0.6))), 0.16, at);
            return x && y;
        });
        s.say(() -> o[0], "polizei.hand", 46);
        s.run(() -> {
            Grab.act(mine[0], Act.WRITE);
            Grab.act(o[0], Act.SALUTE);
        });
        s.say(() -> mine[0], "polizei.taken", 46);
        s.run(() -> {
            // прежние отступили, свои взяли под руки
            List<ModNpc> away = new ArrayList<>();
            for (ModNpc n : new ModNpc[]{s.front, s.rear, o[0]}) {
                if (n != null && !away.contains(n)) {
                    away.add(n);
                }
            }

            s.front = null;
            s.rear = null;
            s.also(Custody.withdraw(s, away, null));
        }).pause(14);
        s.then("берут под руки", 60, () -> {
            Grab.act(mine[0], Act.STAND);
            Grab.act(mine[1], Act.STAND);
        }, () -> {
            Vec3 at = s.esc.position();
            Vec3 f = Grab.forward(s.esc.getYRot());
            Vec3 l = new Vec3(f.z, 0.0, -f.x);
            boolean x = Grab.near(mine[0], Walk.beside(s.level, at, l.scale(0.72)), 0.16, at.add(f));
            boolean y = Grab.near(mine[1], Walk.beside(s.level, at, l.scale(-0.72)), 0.16, at.add(f));
            return x && y;
        });
        s.run(() -> {
            s.rear = mine[0];
            s.front = mine[1];
        });
        s.say(() -> mine[1], bribe ? "polizei.bribe.note" : "polizei.home", 44);
        s.run(() -> Custody.ride(s, s.r));
    }

    // ------------------------------------------------------------------ драка с местными

    /** Ударил жителя Штайнбурга. Первый раз — крик и предупреждение, второй — полиция, штраф и высылка. */
    public static void hit(ServerPlayer p, ModNpc who) {
        if (p.isCreative() || p.isSpectator() || Custody.busy(p) || LawService.jailed(p)) {
            return;
        }

        long now = LawService.now(p.level().getServer());
        long[] h = HIT.computeIfAbsent(p.getUUID(), k -> new long[]{0L, -99999L, 0L});
        if (now - h[2] < 12L) {
            return;
        }

        h[2] = now;
        if (now - h[1] > 2400L) {
            h[0] = 0L;
        }

        h[1] = now;
        who.level().playSound(null, who.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 1.0F, 1.0F);
        Street.fight(p, who);
        if (++h[0] == 1L) {
            who.sayTo(p, Lines.pick(p, "abroad.hit"));
            return;
        }

        if (WarService.alert(true) || Patrol.active(p.getUUID())) {
            who.bubble(Lines.pick(p, "abroad.hit"));
            return;
        }

        if (!p.onGround() || p.isPassenger()) {
            return;
        }

        h[0] = 0L;
        if (President.is(p)) {
            // главу соседей не высылают: об этом пишут в газетах
            President.scandal(p, who);
            return;
        }

        who.sayTo(p, Lines.pick(p, "abroad.hit.call"));
        LawData.Record r = Custody.rec(p);
        if (!r.wanted.isEmpty() && r.hideFor == REFUSED && !Eldaria.hasCitizenPassport(p)) {
            // убежище — для тихих
            r.hideFor = SOUGHT;
        }

        if (Eldaria.hasCitizenPassport(p)) {
            Stops.brawl(p, 3);
        } else {
            met(p);
            Travel.detain(p, "нападение на жителя", 3);
        }
    }

    // ------------------------------------------------------------------ телефон

    /** Строка в карточке розыска. */
    static String status(ServerPlayer p, LawData.Record r) {
        MinecraftServer server = p.level().getServer();
        boolean away = Country.away(p);
        if (!away) {
            return r.hide > 0 ? "За границей отсидели " + days(r.hide) + " из " + days(limit(server, r)) + "." : "";
        }

        int phase = WarService.phase(server);
        String s = phase == WarData.WAR || phase == WarData.ULTIMATUM ? "Война: запрос о выдаче заморожен, никто вас тут не ищет."
            : phase == WarData.TRUCE ? "Перемирие: посольство ещё закрыто, запрос лежит."
            : switch (r.hideFor) {
                case SENT -> "Запрос о выдаче отправлен, Штайнбург думает.";
                case SOUGHT -> "Запрос принят: вас ищет полиция Штайнбурга.";
                case REFUSED -> Eldaria.hasCitizenPassport(p) ? "Своих граждан Штайнбург не выдаёт." : Crime.danger(r) == 0 ? "Из-за мелочи за границей не ищут." : "В выдаче отказано: вы под защитой, пока ведёте себя тихо.";
                default -> "Ориентировка отправлена.";
            };
        return s + " Дело спишут через " + days(limit(server, r) - r.hide) + ".";
    }

    private static String days(int ticks) {
        int h = Math.max(1, ticks / 1000);
        return h >= 24 ? h / 24 + " дн." + (h % 24 == 0 ? "" : " " + h % 24 + " ч") : h + " ч";
    }

    // ------------------------------------------------------------------ проверки

    public static int debugStage(ServerPlayer p) {
        return Custody.rec(p).hideFor;
    }

    public static void debugStage(ServerPlayer p, int stage) {
        Custody.rec(p).hideFor = stage;
        hunt(p).next = 0L;
        hunt(p).knocks = 3;
    }

    static void debugSought(ServerPlayer p, int knocks) {
        Custody.rec(p).hideFor = SOUGHT;
        hunt(p).next = knocks < 0 ? LawService.now(p.level().getServer()) + 99999L : 0L;
        hunt(p).knocks = Math.max(0, knocks);
    }

    /** Сколько ещё ждать, пока дело спишут. */
    public static int debugLeft(ServerPlayer p) {
        LawData.Record r = Custody.rec(p);
        return limit(p.level().getServer(), r) - r.hide;
    }

    public static void debugHide(ServerPlayer p, int ticks) {
        Custody.rec(p).hide += ticks;
    }

    public static String debugStatus(ServerPlayer p) {
        return status(p, Custody.rec(p)) + " · " + Patrol.debug(p.getUUID());
    }
}

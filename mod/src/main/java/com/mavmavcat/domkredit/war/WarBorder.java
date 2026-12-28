package com.mavmavcat.domkredit.war;

import com.mavmavcat.domkredit.BuildCleanup;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.entity.Menu;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.law.PoliceHouse;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.Eldaria;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailRoad;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.rail.RoadBorder;
import com.mavmavcat.domkredit.rail.Travel;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Граница во время войны: войска и укрепления по обе стороны, фильтрация, проезд только на машине и только своим. */
public final class WarBorder {
    private static final int QUESTIONS = 3;
    private static final long PASS = 24000L;
    /** Солдаты: вдоль дороги от шлагбаума (со знаком стороны), поперёк от оси дороги. */
    private static final double[][] POSTS = new double[][]{{7.0, -5.5}, {13.0, 5.6}, {20.0, -6.0}, {24.0, 9.0}, {29.0, 5.6}};
    private static final String[][] NAMES = new String[][]{
        {"Лейтенант Зорян", "Рядовой Микола", "Сержант Дарина", "Рядовой Тимур", "Ефрейтор Захар"},
        {"Лейтенант Крюгер", "Рядовой Йонас", "Сержант Хельга", "Рядовой Пауль", "Капрал Вальтер"}
    };
    private static final UUID[][] MEN = new UUID[2][5];
    private static final Map<UUID, Quiz> QUIZ = new HashMap<>();

    private record Question(String text, List<String> answers, int right) {
    }

    private static final class Quiz {
        final List<Question> list = new ArrayList<>();
        int at;
        int wrong;
    }

    private WarBorder() {
    }

    static void reset() {
        QUIZ.clear();
        for (UUID[] m : MEN) {
            java.util.Arrays.fill(m, null);
        }
    }

    // ------------------------------------------------------------------ правила

    /** Что мешает въехать в Штайнбург во время войны (кроме машины и фильтрации). */
    static String blocker(ServerPlayer p) {
        if (com.mavmavcat.domkredit.law.President.is(p)) {
            return null;
        } else if (!Eldaria.tied(p)) {
            return "Туризм закрыт: пропускают только тех, у кого в Штайнбурге дом, работа, ВНЖ или гражданство.";
        } else if (LawService.wanted(p)) {
            return "Вы в розыске — на границе вас просто задержат.";
        } else {
            return BankData.get(p.level().getServer()).fines(p.getUUID()) > 0 ? "Сначала оплатите штрафы (Дія или участок)." : null;
        }
    }

    /** Шлагбаум спрашивает: пускать ли. null — обычная проверка документов. */
    public static String refuse(ServerPlayer p, boolean entering) {
        MinecraftServer server = p.level().getServer();
        if (!WarService.closed(server) || !entering || com.mavmavcat.domkredit.law.President.is(p)) {
            // у президента дипломатический паспорт: ни фильтрации, ни вопросов о соседях
            return null;
        }

        String why = blocker(p);
        if (why != null) {
            return why;
        } else if (!(p.getVehicle() instanceof CarEntity)) {
            return "Военное положение: пешком нельзя, только на машине.";
        } else {
            return corridor(server) || WarData.get(server).passes.getOrDefault(p.getUUID(), 0L) > BankService.now(server)
                ? null
                : "Сначала фильтрация: поговорите с офицером у обочины (" + NAMES[0][0] + ").";
        }
    }

    /** Президенты договорились: сутки своих пропускают без вопросов. */
    private static boolean corridor(MinecraftServer server) {
        return WarData.get(server).corridorUntil > BankService.now(server);
    }

    static String evacuate(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        if (!Country.away(p)) {
            return "Вы уже дома.";
        } else if (!WarService.closed(server)) {
            return "Эвакуация не нужна: граница открыта, поезда ходят.";
        } else if (WarService.alert(p)) {
            return "Автобусы ждут отбоя тревоги. Сначала — в укрытие!";
        } else if (LawService.jailed(p)) {
            return "Сначала выйдите из-под ареста.";
        }

        RailLine l = RailService.line();
        if (l == null) {
            return "Маршрута нет.";
        }

        if (p.isPassenger()) {
            p.stopRiding();
        }

        Travel.home(p);
        ModChat.send(p, Country.tag("Эвакуация", "Вы дома: автобус довёз вас до вокзала «" + l.route.stops[0].name() + "». Машина и вещи в доме ждут вас там."));
        return "Эвакуационный автобус доставил вас домой.";
    }

    // ------------------------------------------------------------------ фильтрация

    public static Menu menu(ServerPlayer p, OfficerEntity npc) {
        MinecraftServer server = p.level().getServer();
        WarData d = WarData.get(server);
        long now = BankService.now(server);
        Menu m = new Menu(npc);
        if (npc.role() == OfficerEntity.SOLDIER) {
            return null;
        }

        boolean home = npc.skin() == 1;
        if (!WarService.closed(server)) {
            m.line("Пока тихо. Проезжайте, документы — на шлагбауме.");
            return m;
        }

        if (!home || Country.away(p)) {
            m.line("Возвращаетесь домой? Правильно.").line("Своих выпускаем без вопросов: к шлагбауму, штамп — и вперёд.");
            return m;
        }

        if (com.mavmavcat.domkredit.law.President.is(p)) {
            m.line("Ой. Это же вы.").line("Вопросов нет. То есть есть, но я их себе оставлю. Проезжайте!");
            return m;
        }

        String why = blocker(p);
        Quiz q = QUIZ.get(p.getUUID());
        long wait = d.refused.getOrDefault(p.getUUID(), 0L) - now;
        if (d.passes.getOrDefault(p.getUUID(), 0L) > now) {
            m.line("Фильтрация пройдена.").line("Пропуск действует ещё " + Math.max(1L, (d.passes.get(p.getUUID()) - now) / 1000L) + " ч. Подъезжайте к шлагбауму на машине.");
        } else if (LawService.wanted(p)) {
            // не «задержат когда-нибудь», а вот прямо сейчас
            if (LawService.spotted(p, NAMES[0][0])) {
                npc.bubble("Пост — дежурному! Ваш, по ориентировке. Стоит и моргает.");
            }

            m.line("Документы… Так. Лицо знакомое. Очень знакомое.").line("Стойте, где стоите. Да-да, вы. Машину глушим, руки на виду — за вами уже едут.");
        } else if (why != null) {
            m.line("Не положено.").line(why);
        } else if (corridor(server)) {
            m.line("Сегодня открыт гуманитарный коридор.").line("Вопросов не задаём. Подъезжайте к шлагбауму на машине.");
        } else if (wait > 0L) {
            m.line("Ваши ответы проверяют.").line("Подойдите через " + Math.max(1L, wait / 1200L) + " мин.");
        } else if (q == null) {
            m.line("Военное положение. Фильтрация обязательна.");
            m.line(PoliceHouse.certified(p) ? "Справка о несудимости есть — задам всего один вопрос." : "Три вопроса. Отвечайте честно: всё проверим.");
            m.item(1, 0, "Начать", "Две ошибки — отказ и повторная проверка через две минуты.", true);
        } else {
            Question x = q.list.get(q.at);
            m.line("Вопрос " + (q.at + 1) + " из " + q.list.size() + (q.wrong > 0 ? " (ошибок: " + q.wrong + ")" : "")).line(x.text);
            for (int i = 0; i < x.answers.size(); i++) {
                m.item(2, i, x.answers.get(i), "", true);
            }
        }

        return m;
    }

    public static String act(ServerPlayer p, OfficerEntity npc, int a, int b) {
        MinecraftServer server = p.level().getServer();
        WarData d = WarData.get(server);
        long now = BankService.now(server);
        if (!WarService.closed(server) || npc.skin() != 1 || npc.role() != OfficerEntity.FILTER || blocker(p) != null || d.refused.getOrDefault(p.getUUID(), 0L) > now) {
            QUIZ.remove(p.getUUID());
            return null;
        }

        Quiz q = QUIZ.get(p.getUUID());
        if (a == 1 && q == null && d.passes.getOrDefault(p.getUUID(), 0L) <= now) {
            if (p.getInventory().countItem(ModItems.IGLA) > 0) {
                return "ПЗРК через границу? Оставьте «Иглу» дома и приходите снова.";
            }

            QUIZ.put(p.getUUID(), ask(p, PoliceHouse.certified(p) ? 1 : QUESTIONS));
            return null;
        } else if (a == 2 && q != null) {
            Question x = q.list.get(q.at);
            boolean ok = b == x.right;
            q.wrong += ok ? 0 : 1;
            q.at++;
            boolean one = q.list.size() == 1;
            if (q.wrong >= 2 || one && q.wrong > 0) {
                QUIZ.remove(p.getUUID());
                d.refused.put(p.getUUID(), now + 2400L);
                d.setDirty();
                return "Не сходится. Отказано, повторная проверка через две минуты.";
            } else if (q.at >= q.list.size()) {
                QUIZ.remove(p.getUUID());
                d.passes.put(p.getUUID(), now + PASS);
                d.setDirty();
                RoadBorder.forget(p.getUUID());
                return "Всё сходится. Пропуск на сутки — удачи и берегите себя.";
            }

            return ok ? "Записал." : "Хм… Странно. Пометил.";
        }

        return null;
    }

    private static Question question(Random rng, String text, String right, String... wrong) {
        List<String> l = new ArrayList<>(List.of(wrong));
        l.add(right);
        Collections.shuffle(l, rng);
        return new Question(text, l, l.indexOf(right));
    }

    private static Quiz ask(ServerPlayer p, int n) {
        MinecraftServer server = p.level().getServer();
        Random rng = new Random(p.level().getGameTime() * 31L + p.getUUID().hashCode());
        List<Question> all = new ArrayList<>();
        String house = Eldaria.houseOf(p);
        String job = Eldaria.jobOf(p);
        if (house != null) {
            all.add(question(rng, "Где у вас жильё в Штайнбурге?", house, "Гостиница «Адлер»", "Ратушная площадь, 1"));
            all.add(question(rng, "Цель поездки?", "Еду к себе домой", "Посмотреть на войну", "Просто покататься"));
        }

        if (job != null) {
            all.add(question(rng, "Кем вы работаете в Штайнбурге?", job, "Трубочист", "Бургомистр"));
        } else if (house != null) {
            all.add(question(rng, "Работаете в Штайнбурге?", "Нет, контракта нет", "Да, бургомистром", "Да, но это тайна"));
        }

        long day = BankService.dayIndex(BankService.now(server)) + 1L;
        all.add(question(rng, "Какой сегодня день по календарю телефона?", "День " + day, "День " + (day + 3L), day > 2L ? "День " + (day - 2L) : "День " + (day + 7L)));
        boolean armed = false;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            armed |= s.is(ItemTags.SWORDS) || s.is(ItemTags.AXES) || s.is(Items.BOW) || s.is(Items.CROSSBOW) || s.is(Items.TRIDENT) || s.is(Items.MACE);
        }

        all.add(question(rng, "Оружие при себе есть? Топоры тоже считаются.", armed ? "Да, есть" : "Нет, ничего", armed ? "Нет, ничего" : "Да, есть"));
        boolean car = p.getVehicle() instanceof CarEntity || !p.level().getEntitiesOfClass(CarEntity.class, p.getBoundingBox().inflate(40.0)).isEmpty();
        all.add(question(rng, "На чём приехали?", car ? "На машине" : "Пешком", car ? "Пешком" : "На машине", "На электричке"));
        Collections.shuffle(all, rng);
        Quiz q = new Quiz();
        for (int i = 0; i < Math.min(n, all.size()); i++) {
            q.list.add(all.get(i));
        }

        return q;
    }

    // ------------------------------------------------------------------ войска

    private static final String[][] TALK = new String[][]{
        {"Стой, кто… а, свой. Проходи.", "Чаю бы. И тишины.", "Не снимай на телефон, а?", "Мы тут просто стоим. Так и передай.", "Если свистит — падай и не геройствуй."},
        {"Halt! Schönen Tag.", "Мы не хотели. Но приказ.", "Осторожно: край насыпи крутой.", "Мой дом в двух кварталах отсюда.", "Тише едешь — целее машина."}
    };

    public static void talk(ServerPlayer p, OfficerEntity npc) {
        String[] l = TALK[npc.skin() == 2 ? 1 : 0];
        npc.sayTo(p, l[p.getRandom().nextInt(l.length)]);
    }

    /** Автотест: верный ответ на текущий вопрос. */
    public static String debugAnswer(ServerPlayer p) {
        Quiz q = QUIZ.get(p.getUUID());
        return q == null || q.at >= q.list.size() ? null : q.list.get(q.at).answers.get(q.list.get(q.at).right);
    }

    static void tick(MinecraftServer server, ServerLevel level, WarData d) {
        if (server.getTickCount() % 50 != 11) {
            return;
        }

        QUIZ.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        RailLine l = RailService.line();
        if (l == null) {
            return;
        }

        double b = RailRoad.barrierS(l.route);
        double[] c = RailRoad.point(l.route, b, 0.0);
        int x = (int)Math.floor(c[0]);
        int z = (int)Math.floor(c[2]);
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return;
        }

        // «заморозка»: мир подписан не до конца, войска стоят
        boolean troops = d.phase != WarData.PEACE || d.coldUntil > d.day;
        Scar camp = null;
        for (Scar s : d.scars) {
            camp = s.kind == Scar.CAMP ? s : camp;
        }

        if (troops && camp == null && RailService.debugBuilt(server, x >> 4, z >> 4) && Scars.loaded(level, x, z, 38.0)) {
            build(level, d, l, b, x, (int)c[1], z);
        } else if (!troops && camp != null && Scars.loaded(level, x, z, 38.0)) {
            clear(level, d, camp);
        }

        soldiers(level, l, b, troops && camp != null);
    }

    private static void soldiers(ServerLevel level, RailLine l, double b, boolean on) {
        for (int s = 0; s < 2; s++) {
            int sgn = s == 0 ? -1 : 1;
            for (int i = 0; i < POSTS.length; i++) {
                Entity e = MEN[s][i] == null ? null : level.getEntity(MEN[s][i]);
                if (!on) {
                    if (e != null) {
                        e.discard();
                    }

                    MEN[s][i] = null;
                } else if (e == null || !e.isAlive()) {
                    double[] at = RailRoad.point(l.route, b + sgn * POSTS[i][0], POSTS[i][1]);
                    BlockPos p = floor(level, at);
                    if (p == null || !level.areEntitiesLoaded(ChunkPos.asLong(p)) || level.getNearestPlayer(at[0], at[1], at[2], 90.0, false) == null) {
                        continue;
                    }

                    OfficerEntity m = ModEntities.OFFICER.create(level, EntitySpawnReason.TRIGGERED);
                    if (m != null) {
                        double[] look = RailRoad.point(l.route, b + sgn * POSTS[i][0], 0.0);
                        float yaw = (float)Math.toDegrees(Math.atan2(at[0] - look[0], look[2] - at[2]));
                        m.setup(i == 0 ? OfficerEntity.FILTER : OfficerEntity.SOLDIER, s + 1, NAMES[s][i], p, yaw);
                        level.addFreshEntity(m);
                        MEN[s][i] = m.getUUID();
                    }
                }
            }
        }
    }

    /** Земля под точкой (в пределах насыпи). */
    private static BlockPos floor(ServerLevel level, double[] at) {
        int x = (int)Math.floor(at[0]);
        int z = (int)Math.floor(at[2]);
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return null;
        }

        int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return Math.abs(y - at[1]) > 7.0 ? null : new BlockPos(x, y, z);
    }

    /** Блоки лагеря кладём в системе дороги: along — от шлагбаума, across — поперёк, up — над землёй. */
    private static final class Pen {
        ServerLevel level;
        RailLine line;
        Scar scar;
        double b;
        int sgn;
        Direction out;
        Direction right;

        BlockPos at(double along, double across) {
            return floor(this.level, RailRoad.point(this.line.route, this.b + this.sgn * along, across));
        }

        void set(BlockPos p, BlockState s) {
            if (p != null) {
                Scars.place(this.level, this.scar, p, s);
            }
        }

        void set(BlockPos p, Block s) {
            this.set(p, s.defaultBlockState());
        }
    }

    private static void build(ServerLevel level, WarData d, RailLine l, double b, int x, int y, int z) {
        Scar s = new Scar();
        s.id = d.nextScar++;
        s.kind = Scar.CAMP;
        s.x = x;
        s.y = y;
        s.z = z;
        s.r = 38.0;
        s.open = true;
        s.where = "граница";
        double[] f = l.route.dir(b);
        BuildCleanup.run(() -> {
            for (int side = 0; side < 2; side++) {
                Pen p = new Pen();
                p.level = level;
                p.line = l;
                p.scar = s;
                p.b = b;
                p.sgn = side == 0 ? -1 : 1;
                p.out = Direction.getApproximateNearest(f[0] * p.sgn, 0.0, f[1] * p.sgn);
                p.right = Direction.getApproximateNearest(-f[1], 0.0, f[0]);
                camp(p, side == 0);
            }
        });
        d.scars.add(s);
        d.setDirty();
    }

    private static void camp(Pen p, boolean home) {
        BlockState bag = Blocks.PACKED_MUD.defaultBlockState();
        BlockState half = Blocks.MUD_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        // мешки с песком по обе стороны дороги
        for (int w = -1; w <= 1; w += 2) {
            for (int i = 0; i < 6; i++) {
                double across = w * (6.4 + (i == 0 || i == 5 ? 1.0 : 0.0));
                BlockPos q = p.at(16.0 + i, across);
                p.set(q, bag);
                if (q != null && i % 2 == 0) {
                    p.set(q.above(), half);
                }
            }
        }

        // противотанковые ежи
        for (int i = 0; i < 4; i++) {
            BlockPos q = p.at(9.0 + i * 1.8, -7.6 - i % 2 * 1.5);
            if (q != null) {
                hedgehog(p.level, q, i);
            }
        }

        BlockState cloth = (home ? Blocks.GREEN_WOOL : Blocks.GRAY_WOOL).defaultBlockState();
        tent(p, 24.0, 13.0, cloth);
        tent(p, 31.0, 13.0, cloth);
        BlockPos fire = p.at(26.0, 9.5);
        if (fire != null && p.level.getBlockState(fire.below()).isFaceSturdy(p.level, fire.below(), Direction.UP)) {
            p.set(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, false));
        }

        carrier(p, 25.0, -9.5, home);
    }

    private static void tent(Pen p, double along, double across, BlockState cloth) {
        BlockPos q = p.at(along, across);
        if (q == null) {
            return;
        }

        Direction a = p.out;
        Direction r = a.getClockWise();
        for (int i = 0; i < 5; i++) {
            BlockPos m = q.relative(a, i);
            for (int k = -2; k <= 2; k++) {
                BlockPos c = m.relative(r, k);
                for (int h = -2; h < 0; h++) {
                    if (p.level.getBlockState(c.above(h)).isAir()) {
                        p.set(c.above(h), Blocks.DIRT);
                    }
                }

                int top = 2 - Math.abs(k);
                p.set(c.above(top), cloth);
                if (i == 4) {
                    for (int h = 0; h < top; h++) {
                        p.set(c.above(h), cloth);
                    }
                } else {
                    for (int h = 0; h < top; h++) {
                        if (!p.level.getBlockState(c.above(h)).isAir()) {
                            p.set(c.above(h), Blocks.AIR);
                        }
                    }
                }
            }
        }

        p.set(q.relative(a, 3), Blocks.HAY_BLOCK);
    }

    /** Бронемашина из блоков: колёса, корпус, башня со стволом. */
    private static void carrier(Pen p, double along, double across, boolean home) {
        BlockPos q = p.at(along, across);
        if (q == null) {
            return;
        }

        Direction a = p.out;
        Direction r = a.getClockWise();
        BlockState body = (home ? Blocks.GREEN_TERRACOTTA : Blocks.GRAY_CONCRETE).defaultBlockState();
        BlockState deck = (home ? Blocks.GREEN_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState();
        for (int i = 0; i < 7; i++) {
            for (int k = -1; k <= 1; k++) {
                BlockPos c = q.relative(a, i).relative(r, k);
                for (int h = -3; h < 0; h++) {
                    if (p.level.getBlockState(c.above(h)).isAir()) {
                        p.set(c.above(h), Blocks.DIRT);
                    }
                }

                p.set(c, k == 0 ? body : i % 2 == 1 ? Blocks.BLACK_CONCRETE.defaultBlockState() : body);
                if (i == 0 || i == 6) {
                    BlockState nose = (home ? Blocks.MOSSY_COBBLESTONE_STAIRS : Blocks.ANDESITE_STAIRS).defaultBlockState();
                    p.set(c.above(), nose.setValue(StairBlock.FACING, i == 0 ? a : a.getOpposite()));
                } else {
                    p.set(c.above(), deck);
                }
            }
        }

        // башня смотрит на границу
        BlockPos t = q.relative(a, 3).above(2);
        p.set(t, body);
        p.set(t.relative(a), body);
        for (int i = 1; i <= 2; i++) {
            p.set(t.relative(a.getOpposite(), i), Blocks.LIGHTNING_ROD.defaultBlockState().setValue(LightningRodBlock.FACING, a.getOpposite()));
        }
    }

    /** Ёж из трёх балок (витрины блоков — не мешают ходить и ездить). */
    private static void hedgehog(ServerLevel level, BlockPos q, int seed) {
        Quaternionf[] turns = new Quaternionf[]{
            new Quaternionf().rotationXYZ(0.95F, 0.0F, 0.78F), new Quaternionf().rotationXYZ(-0.95F, 0.0F, 0.78F), new Quaternionf().rotationXYZ(0.0F, 0.78F, 1.57F).rotateX(0.95F)
        };
        for (Quaternionf t : turns) {
            Display.BlockDisplay e = EntityType.BLOCK_DISPLAY.create(level, EntitySpawnReason.TRIGGERED);
            if (e != null) {
                float w = 0.2F;
                float len = 2.1F;
                t.rotateLocalY(seed * 0.7F);
                Vector3f shift = new Vector3f(-w / 2.0F, -len / 2.0F, -w / 2.0F).rotate(t);
                e.setBlockState(Blocks.DEEPSLATE_TILES.defaultBlockState());
                e.setTransformation(new Transformation(shift, t, new Vector3f(w, len, w), new Quaternionf()));
                e.snapTo(q.getX() + 0.5, q.getY() + 0.62, q.getZ() + 0.5, 0.0F, 0.0F);
                e.addTag("dkm_camp");
                level.addFreshEntity(e);
            }
        }
    }

    private static void clear(ServerLevel level, WarData d, Scar s) {
        // сверху вниз — чтобы ничего не повисло
        for (int i = s.size() - 1; i >= 0; i--) {
            BlockPos p = BlockPos.of(s.cells.getLong(i));
            if (level.getBlockState(p).is(s.put(i).getBlock())) {
                level.setBlock(p, s.was(i), Scars.FLAGS);
            }
        }

        level.getEntitiesOfClass(Display.class, new AABB(new BlockPos(s.x, s.y, s.z)).inflate(60.0), e -> e.getTags().contains("dkm_camp")).forEach(Entity::discard);
        d.scars.remove(s);
        d.setDirty();
    }

}

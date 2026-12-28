package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.net.FadePayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Ночь в колонии. Два прожектора: один ходит вдоль западной стены, второй — с крыши КПП по двору; инспектор обходит территорию с фонарём и
 * пересчитывает койки. Кого высветили, увидели или недосчитались — за тем выбегают и ведут на место своими ногами, а не «раз — и на койке».
 * Присел и замер — луч проходит мимо. И ради чего вообще выходить: сгущёнка в кладовой у Жоры.
 */
final class Night {
    // почему подняли
    static final int LIGHT = 0;
    static final int EYE = 1;
    static final int EMPTY = 2;
    /** Лампа на крыше КПП и на юго-западной вышке (u, y, t): луч начинается перед стеклом. */
    private static final double[] YARD_LAMP = {67.5, 10.5, 19.4};
    private static final double[] WALL_LAMP = {42.5, 9.5, 58.6};
    /** Где ходит пятно по двору. */
    private static final double[][] WAY = {{55.5, 31.5}, {61.0, 32.0}, {68.0, 32.5}, {77.0, 32.5}, {80.0, 28.0}, {76.0, 23.5}, {70.0, 27.0}, {63.0, 23.5}, {58.0, 28.0}};
    static final double SPOT = 2.4;
    private static final int TAPS = 4;

    private static int step;
    private static double u = WAY[0][0];
    private static double t = WAY[0][1];
    /** За кем сейчас ведут луч и до какого такта после потери просто ходят по кругу. */
    private static UUID on;
    private static int free;
    private static final Map<UUID, Seen> SEEN = new HashMap<>();
    /** Кого после отбоя отпустили во двор сами (карцер, медчасть, подвал): до какого такта не ловят и сказали ли ему об этом. */
    private static final Map<UUID, int[]> PASS = new HashMap<>();
    private static final int PASS_FOR = 1000;
    /** Куда инспектор пошёл на шум: место во дворе и до какого такта ищет. */
    private static double[] noise;
    private static int noiseTill;

    private static final class Seen {
        int lit;
        int eye;
        int still;
        int told;
        int milk;
        int milkAt;
        Vec3 last;
    }

    private Night() {
    }

    static void reset() {
        SEEN.clear();
        PASS.clear();
        on = null;
        noise = null;
        free = 0;
        step = 0;
    }

    /** Гуляет ночью вне барака (или вне подвала, если война) — и это не часть случая. */
    private static boolean out(ServerPlayer p, LawData.Record r) {
        if (r == null || !r.jailed || r.stage != LawData.Record.COLONY || r.shizo > 0L || r.moved || p.isSpectator() || !p.isAlive() || Breakout.going(p) || Custody.busy(p) || Life.of(p.getUUID()) != null) {
            return false;
        }

        if (PASS.containsKey(p.getUUID())) {
            return false;
        }

        return yard(p);
    }

    private static boolean yard(ServerPlayer p) {
        double[] q = Colony.local(p);
        return q[1] > -0.5 && !Colony.inBarrack(p) && Colony.box(q, 38, 12, 97, 62);
    }

    /** Ночью во двор его выпустила сама колония — дайте человеку дойти до барака. */
    private static void pass(ServerPlayer p, LawData.Record r, int now) {
        UUID id = p.getUUID();
        if (r != null && r.stage == LawData.Record.COLONY && (r.shizo > 0L || Life.of(id) != null || LifeWar.alarm())) {
            PASS.put(id, new int[]{now + PASS_FOR, 0});
            return;
        }

        int[] m = PASS.get(id);
        if (m == null) {
            return;
        }

        if (now > m[0] || m[0] - now > PASS_FOR || Colony.inBarrack(p)) {
            PASS.remove(id);
        } else if (m[1] == 0 && yard(p) && !Custody.busy(p)) {
            m[1] = 1;
            Vec3 v = Campus.at(p.level().getServer(), 50.5, 1, 33.0);
            Guide.point(p, v.x, v.y, v.z, "Барак");
            Colony.tell(p, "Отбой уже был. Идите в барак, пока вас не хватились.");
        }
    }

    // ------------------------------------------------------------------ каждые два такта

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 2 == 0 && Colony.period(server) == Colony.P_NIGHT) {
            for (ServerPlayer p : server.overworld().players()) {
                pass(p, LawData.get(server).records.get(p.getUUID()), server.getTickCount());
            }
        }

        if (server.getTickCount() % 2 != 0 || Colony.period(server) != Colony.P_NIGHT || LifeWar.alarm()) {
            if (!SEEN.isEmpty() && Colony.period(server) != Colony.P_NIGHT) {
                reset();
            }

            return;
        }

        ServerLevel level = server.overworld();
        Vec3 mid = Campus.at(server, 68.0, 1.0, 36.0);
        List<ServerPlayer> near = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (Math.hypot(p.getX() - mid.x, p.getZ() - mid.z) < 118.0) {
                near.add(p);
            }
        }

        if (near.isEmpty()) {
            return;
        }

        int now = server.getTickCount();
        Vec3 lamp = Campus.at(server, YARD_LAMP[0], YARD_LAMP[1], YARD_LAMP[2]);
        ServerPlayer led = on == null ? null : server.getPlayerList().getPlayer(on);
        if (led != null && (!out(led, LawData.get(server).records.get(on)) || now < free || !clear(level, lamp, led))) {
            led = null;
            on = null;
        }

        double[] to = led == null ? WAY[step] : Colony.local(led);
        double tu = to[0];
        double tt = led == null ? to[1] : to[2];
        double d = Math.hypot(tu - u, tt - t);
        // ведёт за человеком быстрее, чем шарит: шагом не уйти, а бегом — ещё как
        double pace = led == null ? 0.34 : 0.48;
        if (d < pace) {
            u = tu;
            t = tt;
            if (led == null) {
                step = (step + 1) % WAY.length;
            }
        } else {
            u += (tu - u) / d * pace;
            t += (tt - t) / d * pace;
        }

        BlockHitResult yard = ray(level, lamp, Campus.at(server, u, 0.98, t), near.get(0));
        Vec3 other = Campus.at(server, WALL_LAMP[0], WALL_LAMP[1], WALL_LAMP[2]);
        BlockHitResult wall = ray(level, other, Campus.at(server, 41.0, 0.98, Breakout.spot(server)), near.get(0));
        FadePayload beam = new FadePayload(FadePayload.BEAM, text(lamp, yard, led != null) + "|" + text(other, wall, false));
        for (ServerPlayer p : near) {
            ServerPlayNetworking.send(p, beam);
        }

        for (ServerPlayer p : near) {
            LawData.Record r = LawData.get(server).records.get(p.getUUID());
            if (!out(p, r)) {
                Seen s = SEEN.get(p.getUUID());
                if (s != null && PASS.containsKey(p.getUUID())) {
                    // пока его не ловят, забыть надо только слежку, а не то, сколько бочек он уже открыл
                    s.lit = 0;
                    s.eye = 0;
                } else {
                    SEEN.remove(p.getUUID());
                }

                continue;
            }

            // первые полминуты после отбоя люди ещё идут с площадки: их не трогают
            if (!early(server)) {
                watch(p, r, level, lamp, yard.getLocation(), now);
            }
        }
    }

    private static boolean early(MinecraftServer server) {
        return Math.floorMod(server.overworld().getDayTime(), 24000L) < Colony.ENDS[Colony.P_NIGHT - 1] + 600L;
    }

    private static BlockHitResult ray(ServerLevel level, Vec3 from, Vec3 to, ServerPlayer p) {
        Vec3 far = from.add(to.subtract(from).scale(1.12));
        return level.clip(new ClipContext(from, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
    }

    private static String text(Vec3 a, BlockHitResult hit, boolean hot) {
        Vec3 b = hit.getLocation();
        int side = hit.getType() == HitResult.Type.MISS ? 6 : hit.getDirection().get3DDataValue();
        return String.format(Locale.ROOT, "%.1f,%.1f,%.1f,%.2f,%.2f,%.2f,%d,%d", a.x, a.y, a.z, b.x, b.y, b.z, side, hot ? 1 : 0);
    }

    private static boolean clear(ServerLevel level, Vec3 lamp, ServerPlayer p) {
        return level.clip(new ClipContext(lamp, p.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    private static void watch(ServerPlayer p, LawData.Record r, ServerLevel level, Vec3 lamp, Vec3 spot, int now) {
        Seen s = SEEN.computeIfAbsent(p.getUUID(), k -> new Seen());
        Vec3 at = p.position();
        boolean still = p.isCrouching() && s.last != null && Math.hypot(at.x - s.last.x, at.z - s.last.z) < 0.02;
        s.last = at;
        s.still = still ? s.still + 1 : 0;
        boolean in = Math.hypot(at.x - spot.x, at.z - spot.z) < SPOT && Math.abs(at.y - spot.y) < 2.6 && clear(level, lamp, p);
        if (in && s.still < 3) {
            s.lit++;
            if (now >= free) {
                on = p.getUUID();
            }

            if (s.lit == 1 || s.lit == 5 && now > s.told) {
                s.told = now + 200;
                Colony.sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 1.0F, 1.7F);
                Colony.info(p, Lines.pick(p, "night.light") + " (присядьте и замрите)", ChatFormatting.YELLOW);
            }
        } else {
            s.lit = Math.max(0, s.lit - (in ? 1 : 2));
            if (in && s.still == 22 && p.getUUID().equals(on)) {
                // мешок какой-то, а не человек: пошли дальше
                on = null;
                free = now + 110;
                Colony.info(p, "Луч пошёл дальше. Можно дышать", ChatFormatting.GREEN);
            }
        }

        if (s.lit >= 11) {
            raise(p, LIGHT);
            return;
        }

        OfficerEntity k = Colony.person(Life.KABAN, level);
        boolean seen = k != null && !Life.taken(k) && Eyes.sees(k, p, p.isCrouching() ? s.still > 2 ? 3.5 : 5.5 : 12.0);
        s.eye = seen ? s.eye + 1 : Math.max(0, s.eye - 1);
        if (s.eye == 3) {
            k.watch(p, 40, true);
        } else if (s.eye >= 7) {
            raise(p, EYE);
        }
    }

    // ------------------------------------------------------------------ инспектор

    /** Инспектор в бараке пересчитал койки: чья пустая — за тем пойдут. */
    static void count(ServerLevel level) {
        if (early(level.getServer())) {
            return;
        }

        for (ServerPlayer p : level.players()) {
            LawData.Record r = LawData.get(level.getServer()).records.get(p.getUUID());
            if (!out(p, r)) {
                continue;
            }

            if (r.doll) {
                Colony.info(p, "В бараке посветили на вашу койку. «Спит». Кукла, вы — лучшая", ChatFormatting.GREEN);
            } else {
                raise(p, EMPTY);
            }
        }
    }

    /** Идёт на шум: true — обход подождёт. */
    static boolean lured(OfficerEntity k) {
        MinecraftServer server = k.level().getServer();
        if (noise == null || server.getTickCount() > noiseTill) {
            noise = null;
            return false;
        }

        k.send(Colony.post(server, (int)noise[0], 1, (int)noise[1]), 0.0F, 1.1, Act.LOOKOUT);
        return true;
    }

    // ------------------------------------------------------------------ попался

    static void raise(ServerPlayer p, int why) {
        SEEN.remove(p.getUUID());
        if (!Life.firm(p) && !Custody.busy(p) && !LifeWar.alarm()) {
            Life.start(p, caught(p, why));
        }
    }

    static void debugPass(ServerPlayer p) {
        PASS.put(p.getUUID(), new int[]{p.level().getServer().getTickCount() + PASS_FOR, 0});
    }

    static Event caught(ServerPlayer p, int why) {
        Event e = new Event(p, "ночная прогулка");
        e.firm = true;
        LawData.Record r = e.r;
        boolean war = LifeWar.war(e.server);
        boolean again = (r.marks & Colony.WALKED) != 0;
        OfficerEntity[] g = new OfficerEntity[2];
        boolean[] calm = {false};
        boolean[] home = {false};
        int[] down = {0};
        e.run(() -> {
            g[0] = e.lend(Life.KABAN);
            g[1] = e.lend(Life.BOYKO);
            e.goal = "Бежит охрана! Присядьте — дойдёте сами";
            Scene.title(p, Component.literal("СТОЯТЬ!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal(why == EMPTY ? "Недосчитались одной койки" : why == EYE ? "Инспектор вас увидел" : "Вас держит прожектор").withStyle(ChatFormatting.YELLOW), 40);
            for (int i = 0; i < 3; i++) {
                e.sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.3F, 1.7F + i * 0.1F);
            }

            if (g[0] != null) {
                g[0].quirk(Act.WHISTLE, 24);
                e.speak(g[0], e.line(why == EMPTY ? "night.empty" : why == EYE ? "night.eye" : "night.found"));
            }
        });
        e.then("бегут", 340, null, () -> {
            down[0] = e.crouch() ? down[0] + 1 : 0;
            if (down[0] >= 12 && !calm[0]) {
                calm[0] = true;
                if (e.esc == null) {
                    e.hold(Scene.ground(e.level, p), p.getYRot(), EscortEntity.HANDS);
                }
            }

            boolean x = e.chase(g[0], 1.9, 1.6);
            boolean y = e.chase(g[1], 2.7, 1.6);
            boolean in = war ? Colony.local(p)[1] < -0.6 : Colony.inBarrack(p);
            if (!calm[0] && in && !x && !y) {
                home[0] = true;
                return true;
            }

            boolean by = x || y && e.age > 60;
            if (by && !calm[0] && e.crouch()) {
                // добежали раньше, чем он успел замереть, но сел сам — значит сам
                calm[0] = true;
            }

            // «присядьте» крикнули только что: две секунды на это есть, даже если охрана стояла за углом
            return by && (calm[0] || e.age > 44);
        });
        e.split(() -> {
            if (home[0]) {
                slipped(e, g);
            } else {
                taken(e, g, calm[0], again, war);
            }
        });
        return e;
    }

    /** Успел нырнуть в барак раньше, чем добежали: ничего не докажут, но запомнят. */
    private static void slipped(Event e, OfficerEntity[] g) {
        e.run(() -> {
            e.goal = null;
            e.giveBack(g[1]);
            Colony.info(e.p, "Успели! Дышите ровно, вы спите", ChatFormatting.GREEN);
        }).pause(30);
        e.run(() -> {
            if (g[0] != null) {
                e.speak(g[0], e.line("night.slipped"));
            }

            Plan.sus(e.p, e.r, 7);
        }).pause(40);
    }

    private static void taken(Event e, OfficerEntity[] g, boolean calm, boolean again, boolean war) {
        ServerPlayer p = e.p;
        LawData.Record r = e.r;
        Life.closeUp(e, g);
        e.goal = "Вас ведут на место";
        boolean milk = (r.bag & Life.MILK) != 0;
        boolean rope = r.rope >= Breakout.SHEETS;
        int hours = rope ? 5 : again ? milk ? 4 : 2 : 0;
        if (calm) {
            e.run(() -> {
                if (e.esc == null) {
                    e.hold(Scene.ground(e.level, p), p.getYRot(), EscortEntity.HANDS);
                }
            });
            e.then("подходят", 60, null, () -> {
                Vec3 at = e.esc.position();
                Vec3 f = Grab.forward(e.esc.getYRot());
                return Grab.near(g[0], Walk.beside(e.level, at, f.scale(1.4)), 0.17, at) & Grab.near(g[1], Walk.beside(e.level, at, f.scale(-1.2)), 0.17, at);
            });
            e.run(() -> Grab.act(g[1], Act.FRISK));
            e.say(() -> g[0], "night.calm", 46);
            e.run(() -> {
                e.mode(EscortEntity.LINE);
                e.led = EscortEntity.LINE;
                e.front = g[1];
                e.rear = g[0];
            });
        } else {
            e.run(() -> e.hold(Scene.ground(e.level, p), p.getYRot(), EscortEntity.STAND));
            Grab.player(e, () -> g[0], () -> g[1], new Grab.Manner(false, again || rope ? 2 : 1), e.line("night.grab"), Lines.pick(p, "cop.frisk"));
        }

        if (milk || rope) {
            e.say(() -> g[0], rope ? "night.rope" : "night.milk", 46);
            e.run(() -> {
                r.bag &= ~Life.MILK;
                if (rope) {
                    r.rope = 0;
                    Plan.sus(p, r, 20);
                }

                Custody.dirty(p);
            });
        }

        e.run(() -> {
            r.marks |= Colony.WALKED;
            Custody.dirty(p);
        });
        if (hours > 0) {
            e.say(() -> g[0], "night.again", 40);
            e.run(() -> {
                r.shizo = Math.max(r.shizo, hours * Crime.HOUR);
                Habits.rumor(p, "night", null);
            });
            Life.walkCell(e, () -> g[0], () -> g[1], hours);
            return;
        }

        bed(e, g, war);
        e.run(() -> {
            e.goal = null;
            if (calm && !milk && r.sus < 40) {
                Plan.sus(p, r, 6);
                Colony.tell(p, "«" + e.line("night.warned") + "» На первый раз — без взыскания.");
            } else {
                Colony.bad(p, r, milk ? "ночной поход на кухню" : "гулял после отбоя");
            }
        });
    }

    /** Срок в карцере вышел после отбоя: одному по двору нельзя, доведут до койки. */
    static void home(Event e, OfficerEntity k) {
        boolean war = LifeWar.war(e.server);
        e.run(() -> {
            e.goal = "Отбой: вас ведут до койки";
            e.hold(Scene.ground(e.level, e.p), 90.0F, EscortEntity.LINE);
            e.led = EscortEntity.LINE;
        });
        e.say(() -> k, "night.freed", 46);
        e.run(() -> e.front = k);
        e.walk(() -> Life.way(e, new double[]{88.5, 36.5}, new double[]{86.5, 37.4}, new double[]{84.5, 39.5}, new double[]{81.8, 39.5}, new double[]{81.0, 33.0}), 0.2);
        bed(e, new OfficerEntity[]{k}, war);
        e.run(() -> e.goal = null);
    }

    /** До койки — ногами, через двери; уложили, постояли над душой и ушли. */
    private static void bed(Event e, OfficerEntity[] g, boolean war) {
        e.walk(() -> war ? Life.way(e, new double[]{50.5, 32.6}, new double[]{50.5, 35.6}, new double[]{57.0, 38.5}, new double[]{57.0, 44.6}, new double[]{48.6, 44.6, CampusPlan.LOW}, new double[]{45.5, 39.5, CampusPlan.LOW})
            : Life.way(e, new double[]{50.5, 32.6}, new double[]{50.5, 35.6}, new double[]{46.4, 37.5}, new double[]{45.5, 37.5}), 0.23);
        e.split(() -> {
            if (EscortEntity.cuffed(e.led)) {
                Grab.off(e, () -> g[0], null, war ? 180.0F : 90.0F);
            }
        });
        e.split(() -> {
            if (e.r.doll) {
                // привели укладывать, а на койке уже кто-то «спит»
                Plan.undress(e.p, e.r);
                Plan.sus(e.p, e.r, 8);
                e.say(() -> g[0], "night.doll", 56);
            }
        });
        e.run(() -> {
            Vec3 on = war ? Campus.at(e.server, CampusPlan.LOW_BED[0] + 0.5, CampusPlan.LOW + 0.56, CampusPlan.LOW_BED[2]) : Campus.at(e.server, CampusPlan.BED[0], 1.56, CampusPlan.BED[2] + 0.5);
            e.front = null;
            e.rear = null;
            e.hold(on, war ? 0.0F : -90.0F, EscortEntity.LIE);
            e.sound(SoundEvents.WOOL_PLACE, 1.0F, 0.8F);
        }).pause(8);
        e.say(() -> g[0], "night.bed", 56);
        e.run(() -> {
            for (OfficerEntity o : g) {
                e.giveBack(o);
            }

            e.loose(war ? Campus.at(e.server, 45.5, CampusPlan.LOW, 39.5) : Campus.at(e.server, 45.5, 1, 37.5), war ? 0.0F : 90.0F);
        }).pause(10);
    }

    // ------------------------------------------------------------------ сгущёнка

    /** Лёха знает, где лежит счастье. */
    static Event tip(ServerPlayer p) {
        Event e = new Event(p, "сгущёнка");
        OfficerEntity l = e.lend(Life.LYOHA);
        boolean[] yes = {false};
        e.come(() -> l, 2.0, 1.1, 160);
        e.run(() -> l.act(Act.LOOKOUT));
        e.ask(() -> l, 220, 1, () -> List.of(e.line("milk.tip"), "После отбоя барак не заперт. По двору ходит луч, у Кабана — фонарь."), () -> List.of(
            Event.opt("Договорились", "Ночью: столовая, бочки в кладовой за раздачей.", () -> yes[0] = true),
            Event.opt("Сам лезь", "Он уже лазил. Его и запомнили.", () -> yes[0] = false)
        ));
        e.run(() -> {
            e.r.marks |= Colony.MILKTIP;
            if (!yes[0]) {
                e.r.marks |= Colony.MILKED;
                e.speak(l, e.line("milk.no"));
                Custody.dirty(p);
                return;
            }

            e.speak(l, e.line("milk.yes"));
            Custody.dirty(p);
            Colony.tell(p, "Ночное дело: после отбоя — столовая, бочки за раздачей. Луч поймал — присядьте и замрите. Кабан раз в минуту считает койки: выходите сразу после него (или оставьте куклу).");
        }).pause(40);
        return e;
    }

    /** Кто ночью выходит за сгущёнкой: стрелка туда, а с банкой — обратно. */
    static boolean guide(ServerPlayer p, LawData.Record r, boolean in) {
        boolean milk = (r.bag & Life.MILK) != 0;
        if (milk && !in) {
            Colony.guide(p, 50.5, 36.5, "С банкой — в барак");
            return true;
        }

        if (!milk && (r.marks & Colony.MILKTIP) != 0 && (r.marks & Colony.MILKED) == 0 && !LifeWar.war(p.level().getServer())) {
            double[] q = Colony.local(p);
            if (in) {
                Colony.guide(p, 50.5, 33.0, "Сгущёнка ждёт: столовая");
            } else if (q[2] < 34.6) {
                Colony.guide(p, 70.9, 35.4, "Столовая");
            } else {
                Colony.guide(p, 72.5, 44.4, "Кладовая: бочки");
            }

            return true;
        }

        return false;
    }

    /** С банкой в бараке: делить, продавать или под одеяло. */
    static boolean feast(ServerPlayer p, LawData.Record r, boolean in) {
        if (!in || (r.bag & Life.MILK) == 0 || Life.of(p.getUUID()) != null || Custody.busy(p) || LifeWar.alarm() || !Life.has(p, Life.LYOHA, Life.DED, Life.TOLIK)) {
            return false;
        }

        return Life.start(p, share(p));
    }

    private static Event share(ServerPlayer p) {
        Event e = new Event(p, "банка сгущёнки");
        LawData.Record r = e.r;
        List<OfficerEntity> men = new ArrayList<>();
        OfficerEntity l = e.lend(Life.LYOHA);
        for (int i : new int[]{Life.DED, Life.TOLIK}) {
            men.add(e.lend(i));
        }

        int[] way = {0};
        e.run(() -> {
            e.goal = "Сгущёнка! Весь барак проснулся на запах";
            e.mutter(l, "milk.smell");
        });
        e.then("подходят", 200, null, () -> {
            boolean a = e.chase(l, 1.9, 1.0);
            boolean b = e.chase(men.get(0), 2.4, 0.9);
            boolean c = e.chase(men.get(1), 2.4, 1.0);
            return a && (b && c || e.age > 120);
        });
        e.ask(() -> l, 240, 0, () -> List.of(e.line("milk.ask")), () -> List.of(
            Event.opt("Угостить всех", "Ложка по кругу. Такое помнят.", () -> way[0] = 0),
            Event.opt("Продать Аркадию (14 ₭)", "Бухгалтер берёт с наценкой. Остальные запомнят и это.", () -> way[0] = 1),
            Event.opt("Съесть самому", "Под одеялом. Громко.", () -> way[0] = 2)
        ));
        e.run(() -> {
            r.bag &= ~Life.MILK;
            Custody.dirty(p);
            e.goal = null;
            if (way[0] == 0) {
                List<OfficerEntity> all = new ArrayList<>(men);
                all.add(0, l);
                for (OfficerEntity o : all) {
                    o.hold(net.minecraft.world.item.Items.WOODEN_SHOVEL);
                    o.act(Act.EAT);
                }

                e.speak(l, e.line("milk.share"));
                for (int i = 0; i < 4; i++) {
                    e.sound(SoundEvents.HONEY_DRINK.value(), 0.9F, 0.9F + i * 0.1F);
                }

                p.heal(8.0F);
                p.getFoodData().eat(6, 0.8F);
                Life.rep(p, r, 14);
                Habits.rumor(p, "milk", null);
            } else if (way[0] == 1) {
                r.account += 14;
                Life.rep(p, r, -5);
                e.speak(l, e.line("milk.sell"));
                Colony.info(p, "На счёт: +14 ₭", ChatFormatting.GREEN);
            } else {
                p.heal(12.0F);
                p.getFoodData().eat(10, 1.0F);
                e.sound(SoundEvents.HONEY_DRINK.value(), 1.0F, 0.8F);
                Life.rep(p, r, -9);
                e.speak(l, e.line("milk.greedy"));
            }
        }).pause(70);
        e.run(() -> e.lent.forEach(o -> o.hold(null)));
        return e;
    }

    /** Бочки в кладовой столовой. */
    static boolean tap(ServerPlayer p, LawData.Record r, int bu, int by, int bt, BlockState st) {
        if (!st.is(Blocks.BARREL) || by != 1 || bt != 45 || bu < 71 || bu > 73) {
            return false;
        }

        MinecraftServer server = p.level().getServer();
        if (Colony.period(server) != Colony.P_NIGHT) {
            OfficerEntity z = Colony.person(Life.ZHORA, p.level());
            if (z != null && Eyes.sees(z, p, 14.0)) {
                z.watch(p, 60, true);
                z.sayTo(p, Lines.pick(p, "milk.day"));
            } else {
                Colony.info(p, "Бочка заперта на честное слово. Днём здесь слишком людно", ChatFormatting.GRAY);
            }

            return true;
        }

        if ((r.bag & Life.MILK) != 0) {
            Colony.info(p, "Больше тут ничего нет. Только крупа и совесть", ChatFormatting.GRAY);
            return true;
        }

        if ((r.marks & Colony.MILKTAKEN) != 0) {
            Colony.info(p, "Сгущёнка сегодня кончилась. Завтра подвезут", ChatFormatting.GRAY);
            return true;
        }

        Seen s = SEEN.computeIfAbsent(p.getUUID(), k -> new Seen());
        int now = server.getTickCount();
        if (now < s.milkAt) {
            return true;
        }

        s.milkAt = now + 16;
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        Colony.sound(p, s.milk % 2 == 0 ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE, 0.5F, 1.3F);
        if (++s.milk < TAPS) {
            Colony.info(p, "Крупа… крупа… ещё крупа (" + s.milk + "/" + TAPS + ")", ChatFormatting.GRAY);
            if (s.milk == 2 && p.getRandom().nextInt(100) < 45) {
                noise = new double[]{70.0, 36.0};
                noiseTill = now + 240;
                Colony.sound(p, SoundEvents.GLASS_BREAK, 0.7F, 1.4F);
                Colony.info(p, Lines.pick(p, "milk.noise") + " За раздачу и присядьте!", ChatFormatting.RED);
            }

            return true;
        }

        s.milk = 0;
        r.bag |= Life.MILK;
        r.marks |= Colony.MILKED | Colony.MILKTAKEN;
        Custody.dirty(p);
        Colony.sound(p, SoundEvents.UI_TOAST_IN, 0.8F, 1.2F);
        Scene.title(p, Component.literal("СГУЩЁНКА").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), Component.literal("Одна банка. Целая. Теперь — тихо в барак"), 50);
        return true;
    }

    // ------------------------------------------------------------------ для проверки

    static double[] debugSpot() {
        return new double[]{u, t};
    }

    static boolean debugOn() {
        return on != null;
    }
}

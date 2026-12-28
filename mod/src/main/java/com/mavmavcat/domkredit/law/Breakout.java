package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import com.mavmavcat.domkredit.entity.PoliceEntity;
import com.mavmavcat.domkredit.rail.Messenger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** Побег: лаз, хлебный фургон, верёвка, чужая форма, пролом. За стеной — погоня с собакой, потом жизнь в розыске без срока давности. */
public final class Breakout {
    static final int SHEETS = 4;
    /** Погоня: сколько тактов тихо, если ушёл незаметно. */
    private static final int QUIET = 620;
    private static final Map<UUID, Hunt> HUNTS = new HashMap<>();
    private static final Set<UUID> OPEN = new HashSet<>();
    private static final Map<UUID, Integer> THUMB = new HashMap<>();
    /** Счётчики розыска: дома, прохожие, день последней ориентировки. */
    private static final Map<UUID, int[]> COUNT = new HashMap<>();
    private static final Map<UUID, Integer> SEEN = new HashMap<>();
    private static final Map<UUID, Long> SHEET = new HashMap<>();
    private static final int HOME = 0;
    private static final int PASS = 1;
    private static final int NEWS = 2;
    private static final int FRIEND = 3;
    private static final int TOLD = 4;
    // хлебный фургон
    private static PatrolCarEntity van;
    private static int vanAt;
    private static long vanDay = -1L;
    private static boolean vanBusy;
    private static boolean gateOpen;

    /** Погоня за одним беглецом. */
    private static final class Hunt {
        final UUID who;
        final List<OfficerEntity> men = new ArrayList<>();
        Wolf dog;
        int age;
        /** Когда хватились. */
        int alarm;
        int lost;
        int calm;
        int bite;
        boolean peppered;
        Vec3 last;
        /** Сирена: сколько тактов погоня бежит обратно в укрытие; сказали ли об этом. */
        int home;
        boolean told;

        Hunt(UUID who, int alarm) {
            this.who = who;
            this.alarm = alarm;
        }

        void end() {
            for (OfficerEntity o : this.men) {
                o.discard();
            }

            this.men.clear();
            if (this.dog != null) {
                this.dog.discard();
                this.dog = null;
            }
        }
    }

    private Breakout() {
    }

    static void reset() {
        for (Hunt h : HUNTS.values()) {
            h.end();
        }

        HUNTS.clear();
        OPEN.clear();
        THUMB.clear();
        COUNT.clear();
        SEEN.clear();
        SHEET.clear();
        van = null;
        vanAt = 0;
        vanDay = -1L;
        vanBusy = false;
        gateOpen = false;
    }

    private static int[] count(ServerPlayer p) {
        return COUNT.computeIfAbsent(p.getUUID(), k -> new int[]{0, 0, -1, 0, 0});
    }

    static boolean chased(ServerPlayer p) {
        return HUNTS.containsKey(p.getUUID());
    }

    // ------------------------------------------------------------------ что можно

    static void open(ServerPlayer p) {
        OPEN.add(p.getUUID());
    }

    static void close(ServerPlayer p) {
        OPEN.remove(p.getUUID());
    }

    /** Уже лезет наружу: у стены его не возвращают на койку. */
    static boolean going(ServerPlayer p) {
        Event e = Life.of(p.getUUID());
        return OPEN.contains(p.getUUID()) || e != null && e.title.startsWith("побег");
    }

    /** Ночью вне барака, потому что занят побегом: у лаза или с верёвкой. */
    static boolean allowed(ServerPlayer p, double[] q) {
        if (going(p)) {
            return true;
        }

        LawData.Record r = Custody.rec(p);
        if (Colony.period(p.level().getServer()) != Colony.P_NIGHT) {
            return r.rope >= SHEETS && q[0] < 44.0 && q[2] > 46.0;
        }

        // на войне спят в подвале, а стена с лазом — наверху, в бараке: по нему и можно красться
        return r.rope >= SHEETS || (r.spoon || r.dug >= 100) && q[1] > 0.0 && (Math.hypot(q[0] - CampusPlan.DIG[0], q[2] - CampusPlan.DIG[2]) < 5.0 || LifeWar.war(p.level().getServer()) && Colony.inBarrack(p));
    }

    // ------------------------------------------------------------------ каждый тик

    static void tick(MinecraftServer server) {
        for (UUID id : new ArrayList<>(HUNTS.keySet())) {
            Hunt h = HUNTS.get(id);
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            LawData.Record r = LawData.get(server).records.get(id);
            if (p == null || !p.isAlive() || p.level() != server.overworld() || r == null || !r.fugitive || r.jailed) {
                HUNTS.remove(id);
                h.end();
            } else if (!Custody.scene(p)) {
                step(p, r, h);
            }
        }

        if (Campus.ready(server)) {
            bread(server);
            if (server.getTickCount() % 4 == 0) {
                light(server);
            }

            Night.tick(server);
        }
    }

    // ------------------------------------------------------------------ подкоп

    /** Ход под стеной: дыра в кладке, вниз, под запретной полосой и стеной, вверх в кусты. Чертёжные u, y; t всегда 37. */
    private static final int[][] TUNNEL = {{41, 1}, {41, 0}, {41, -1}, {40, -1}, {39, -1}, {38, -1}, {37, -1}, {36, -1}, {35, -1}, {34, -1}, {34, 0}};
    private static final double[][] CRAWL = {{42.5, 1.0}, {41.5, 1.0}, {41.5, -1.0}, {34.5, -1.0}, {34.5, 1.0}, {33.4, 1.0}};

    static void crawl(ServerPlayer p, LawData.Record r) {
        MinecraftServer server = p.level().getServer();
        Map<BlockPos, BlockState> was = new java.util.LinkedHashMap<>();
        Event e = new Event(p, "побег: лаз") {
            @Override
            void end() {
                boolean under = this.esc != null && Colony.local(this.server, this.esc.position())[1] < 0.9;
                super.end();
                fill(this.level, was);
                if (under && this.p != null) {
                    // вышел из игры на полпути: земля сомкнулась, а он — у своей койки
                    Colony.toBed(this.p);
                }
            }
        };
        e.firm = true;
        List<Vec3> l = new ArrayList<>();
        for (double[] q : CRAWL) {
            l.add(Campus.at(server, q[0], q[1], CampusPlan.DIG[2] + 0.5));
        }

        com.mavmavcat.domkredit.entity.Track way = new com.mavmavcat.domkredit.entity.Track(l);
        double[] go = {0.0};
        // над головой ходят: тем чаще, чем больше на вас думают
        double[] steps = r.sus >= 60 ? new double[]{4.2, 6.6, 9.2} : new double[]{4.8, 8.4};
        int[] n = {0, 0, 0};
        e.run(() -> {
            e.goal = "Ползите под стену";
            e.pose(l.get(0), 90.0F, EscortEntity.PRONE);
            for (int[] q : TUNNEL) {
                BlockPos at = BlockPos.containing(Campus.at(server, q[0] + 0.5, q[1] + 0.1, CampusPlan.DIG[2] + 0.5));
                was.put(at, e.level.getBlockState(at));
                e.level.setBlock(at, q[1] == -1 && q[0] % 3 == 1 ? Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL, 5) : Blocks.CAVE_AIR.defaultBlockState(), com.mavmavcat.domkredit.grid.Plot.FLAGS);
            }

            e.sound(SoundEvents.GRAVEL_BREAK, 1.0F, 0.7F);
            Scene.title(p, Component.literal("ЛАЗ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("Прыжок — грести быстрее. Шаги наверху — замрите"), 60);
        }).pause(16);
        e.then("ползёт", 1100, null, () -> {
            boolean jump = e.jump();
            if (n[1] > 0) {
                n[1]--;
                if (jump && n[1] < 34 && n[1] % 12 == 0) {
                    n[2]++;
                    e.sound(SoundEvents.GRAVEL_FALL, 1.0F, 0.6F);
                    Colony.info(p, "Земля посыпалась! Не шевелитесь…", ChatFormatting.RED);
                } else if (n[1] == 0) {
                    Colony.info(p, "Прошли мимо. Дальше!", ChatFormatting.GREEN);
                } else if (n[1] % 12 == 6) {
                    e.sound(SoundEvents.STONE_STEP, 0.9F, 0.6F);
                }

                e.esc.place(way.at(go[0]), 90.0F, false);
                return false;
            }

            go[0] += jump ? 0.085 : 0.045;
            if (n[0] < steps.length && go[0] >= steps[n[0]]) {
                n[0]++;
                n[1] = 50;
                LifeDay.title(p, "ШАГИ НАВЕРХУ", ChatFormatting.RED, "Замрите: не прыгайте");
            } else if (e.age % (jump ? 9 : 15) == 0) {
                e.sound(SoundEvents.GRAVEL_HIT, 0.6F, 0.7F + p.getRandom().nextFloat() * 0.2F);
            }

            e.esc.place(way.at(go[0]), 90.0F, true);
            return go[0] >= way.length();
        });
        e.run(() -> {
            fill(e.level, was);
            e.loose(Campus.at(server, 33.4, 1, CampusPlan.DIG[2] + 0.5), 90.0F);
            e.sound(SoundEvents.GRASS_BREAK, 1.0F, 0.8F);
            out(p, "побег из колонии через лаз", n[2] >= 2);
        });
        Life.start(p, e);
    }

    /** Земля смыкается: всё как было. */
    private static void fill(ServerLevel level, Map<BlockPos, BlockState> was) {
        was.forEach((k, v) -> level.setBlock(k, v, com.mavmavcat.domkredit.grid.Plot.FLAGS));
        was.clear();
    }

    // ------------------------------------------------------------------ верёвка

    /** Чужая койка: простыня. */
    static void sheet(ServerPlayer p, LawData.Record r, int part) {
        if (part == Colony.P_NIGHT) {
            Colony.info(p, "Тут спят. Из-под спящего простыню не вытянуть.", ChatFormatting.GRAY);
        } else {
            linen(p, r, 120L, "снимал простыни с чужих коек");
        }
    }

    /** Полка с чистым бельём в прачечной. */
    static void shelf(ServerPlayer p, LawData.Record r) {
        linen(p, r, 60L, "таскал бельё из прачечной");
    }

    /** На верёвку нужно четыре, пятая — на куклу. */
    private static void linen(ServerPlayer p, LawData.Record r, long wait, String why) {
        long now = p.level().getGameTime();
        if (r.rope > SHEETS || r.rope == SHEETS && r.doll) {
            Colony.info(p, "Хватит: под робой уже хрустит. Верёвка готова — ночью к западной стене.", ChatFormatting.GREEN);
        } else if (now - SHEET.getOrDefault(p.getUUID(), 0L) < wait) {
            Colony.info(p, "Не всё сразу: заметят. Подождите немного.", ChatFormatting.GRAY);
        } else {
            SHEET.put(p.getUUID(), now);
            OfficerEntity k = Eyes.guard(p);
            if (k != null && k.distanceTo(p) < 14.0F) {
                k.sayTo(p, Lines.pick(p, "search.found", "n", "Простыня"));
                r.rope = 0;
                Plan.sus(p, r, 15);
                Colony.bad(p, r, why);
                return;
            }

            r.rope++;
            Custody.dirty(p);
            p.swing(InteractionHand.MAIN_HAND, true);
            Colony.sound(p, SoundEvents.WOOL_BREAK, 1.0F, 0.8F);
            Colony.info(p, r.rope > SHEETS ? "Лишняя простыня: сгодится на куклу." : r.rope == SHEETS ? "Верёвка готова! Ночью — к западной стене, за библиотеку." : "Простыня под робой: " + r.rope + " из " + SHEETS, ChatFormatting.AQUA);
            Colony.tell(p, "(" + Lines.pick(p, "rope.make") + ")");
        }
    }

    // ------------------------------------------------------------------ форма на верёвке

    /** Форма сохнет в прачечной. Три прищепки — и каждый раз кто-нибудь проходит мимо двери. */
    static Event steal(ServerPlayer p, LawData.Record r, BlockPos peg) {
        Event e = new Event(p, "форма на верёвке");
        OfficerEntity k = e.lend(Life.KABAN);
        boolean[] tap = {false};
        // прищепок снято, шаги идут ещё, стоял в полный рост, чем кончилось: 1 — снял, 2 — попался, 3 — ушёл
        int[] n = {0, 0, 0, 0};
        r.marks |= Colony.PEGGED;
        e.run(() -> {
            e.goal = "Снять форму тихо";
            e.onTap = q -> tap[0] = q.equals(peg) || q.equals(peg.above());
            LifeDay.title(p, "ФОРМА", ChatFormatting.GOLD, "Три прищепки. Услышали шаги — присядьте");
            e.go(k, 86.5, 48.5, Direction.EAST, 1.0, Act.BACK);
        });
        e.then("снимает", 1200, null, () -> {
            if (p.position().distanceTo(Vec3.atCenterOf(peg)) > 5.0) {
                n[3] = 3;
                return true;
            }

            if (n[1] > 0) {
                n[1]--;
                if (n[1] < 44 && !e.crouch()) {
                    n[2]++;
                }

                if (n[1] % 11 == 5) {
                    e.sound(SoundEvents.STONE_STEP, 1.0F, 0.6F);
                }

                if (n[2] > 7) {
                    n[3] = 2;
                    return true;
                }

                if (n[1] == 0) {
                    n[2] = 0;
                    Colony.info(p, "Ушёл. Следующая прищепка!", ChatFormatting.GREEN);
                }

                tap[0] = false;
                return false;
            }

            if (e.age % 50 == 2) {
                Colony.info(p, "Нажмите на форму: прищепка " + (n[0] + 1) + " из 3", ChatFormatting.AQUA);
            }

            if (!tap[0]) {
                return false;
            }

            tap[0] = false;
            n[0]++;
            p.swing(InteractionHand.MAIN_HAND, true);
            e.sound(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.8F, 1.7F);
            if (n[0] >= 3) {
                n[3] = 1;
                return true;
            }

            n[1] = 64;
            LifeDay.title(p, "ШАГИ!", ChatFormatting.RED, "Присядьте и сидите тихо");
            e.go(k, n[0] == 1 ? 90.5 : 84.5, 48.5, Direction.EAST, 0.9, Act.BACK);
            return false;
        });
        e.run(() -> {
            e.onTap = null;
            e.goal = null;
            if (n[3] == 1) {
                r.bag |= Life.UNIFORM;
                Custody.dirty(p);
                e.sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.9F);
                Colony.tell(p, "Форма под робой. Пахнет порошком и властью. Осталось узнать пароль дня.");
            } else if (n[3] == 3) {
                Colony.info(p, "Передумали. Сегодня второй раз не подобраться.", ChatFormatting.GRAY);
            } else {
                e.goal = "Попались";
                e.come(() -> k, 2.0, 1.6, 140);
                e.say(() -> k, "peg.caught", 44);
                e.run(() -> {
                    Plan.sus(p, r, 20);
                    Colony.bad(p, r, "трогал форму в прачечной");
                });
            }
        });
        return e;
    }

    /** Прожектор западной стены: где пятно сейчас (t вдоль стены). */
    static double spot(MinecraftServer server) {
        return 47.0 + 11.0 * Math.sin(server.getTickCount() * 0.018);
    }

    private static void light(MinecraftServer server) {
        if (Colony.period(server) != Colony.P_NIGHT) {
            return;
        }

        ServerLevel level = server.overworld();
        double t = spot(server);
        for (ServerPlayer p : level.players()) {
            LawData.Record r = LawData.get(server).records.get(p.getUUID());
            if (r == null || !r.jailed || r.stage != LawData.Record.COLONY || r.shizo > 0L) {
                continue;
            }

            double[] q = Colony.local(p);
            if (q[0] > 60.0) {
                continue;
            }

            boolean in = q[1] > 0.5 && Math.abs(q[2] - t) < 2.4 && q[0] < 43.5 && q[0] > 38.0;
            boolean still = p.isCrouching() && p.getDeltaMovement().horizontalDistanceSqr() < 0.001;
            Event e = Life.of(p.getUUID());
            boolean climbing = e != null && e.title.equals("побег: верёвка");
            if (!in || still || Custody.scene(p) || e != null && !climbing) {
                SEEN.computeIfPresent(p.getUUID(), (k, n) -> n > 1 ? n - 1 : null);
                continue;
            }

            int n = SEEN.merge(p.getUUID(), 3, Integer::sum);
            if (n == 3) {
                Colony.info(p, Lines.pick(p, "light") + " (присядьте и не двигайтесь)", ChatFormatting.YELLOW);
            }

            if (n >= 24 && !climbing) {
                SEEN.remove(p.getUUID());
                r.rope = 0;
                Plan.sus(p, r, 25);
                OfficerEntity w = Colony.person(6, level);
                if (w != null) {
                    w.quirk(Act.AIM, 120);
                    w.sayTo(p, Lines.pick(p, "seen"));
                }

                Life.start(p, Life.cell(p, 5, false));
            } else if (climbing) {
                SEEN.put(p.getUUID(), 100);
            }
        }
    }

    /** Хлебный фургон стоит во дворе и ещё не уезжает. */
    static boolean vanHere() {
        return van != null && van.isAlive() && van.arrived() && vanAt < 1000 && !vanBusy;
    }

    /** Нажатия, из которых складывается побег. */
    static boolean tap(ServerPlayer p, LawData.Record r, BlockPos pos, int u, int y, int t, BlockState st) {
        if (u == 38 && y >= 1 && y <= 4 && t >= 47 && t <= 57) {
            if (r.rope >= SHEETS) {
                if (Colony.period(p.level().getServer()) != Colony.P_NIGHT) {
                    Colony.info(p, "Днём на стену не лезут: видно с двух вышек. После отбоя.", ChatFormatting.YELLOW);
                } else {
                    Life.start(p, rope(p, r, t));
                }

                return true;
            }

            Colony.info(p, "Высоко. Тут бы верёвку…", ChatFormatting.GRAY);
            return true;
        }

        if (u == CampusPlan.SHELF[0] && Math.abs(t - CampusPlan.SHELF[2]) <= 1 && y >= 1 && st.is(Blocks.WHITE_WOOL)) {
            shelf(p, r);
            return true;
        }

        if (u == CampusPlan.PEG[0] && t == CampusPlan.PEG[2] && y >= 1) {
            if ((r.bag & Life.UNIFORM) != 0) {
                Colony.info(p, "Форма уже у вас. Вторая — это перебор.", ChatFormatting.GRAY);
            } else if ((r.marks & Colony.PEGGED) != 0) {
                Colony.info(p, "Сегодня тут уже крутились. Завтра.", ChatFormatting.GRAY);
            } else if (Colony.period(p.level().getServer()) == Colony.P_NIGHT || LifeWar.alarm()) {
                Colony.info(p, "Не сейчас.", ChatFormatting.GRAY);
            } else {
                Life.start(p, steal(p, r, pos.below(y - 1)));
            }

            return true;
        }

        if (u == 67 && t == 18 && st.getBlock() instanceof DoorBlock) {
            if ((r.bag & Life.UNIFORM) != 0) {
                Life.start(p, uniform(p, r));
            } else {
                Colony.info(p, "Железная дверь. Открывают только своим.", ChatFormatting.GRAY);
            }

            return true;
        }

        return false;
    }

    private static Event rope(ServerPlayer p, LawData.Record r, int t) {
        Event e = new Event(p, "побег: верёвка");
        e.firm = true;
        double z = Math.max(47.5, Math.min(57.5, t + 0.5));
        SEEN.remove(p.getUUID());
        e.run(() -> {
            e.goal = "На стену!";
            e.pose(Campus.at(e.server, 39.5, 1, z), 90.0F, EscortEntity.WORK);
            Colony.tell(p, "(" + e.line("rope.throw") + ")");
            e.sound(SoundEvents.LEAD_TIED, 1.0F, 0.8F);
        }).pause(26);
        double[] y = {1.0};
        e.then("лезет", 240, () -> e.mode(EscortEntity.PULLUP), () -> {
            y[0] += e.jump() ? 0.075 : 0.045;
            if (e.total % 9 == 0) {
                e.sound(SoundEvents.WOOL_HIT, 0.6F, 1.0F);
                Vec3 v = Campus.at(e.server, 39.1, y[0] + 1.0, z);
                e.level.sendParticles(ParticleTypes.WHITE_ASH, v.x, v.y, v.z, 6, 0.1, 0.4, 0.1, 0.0);
            }

            Vec3 v = Campus.at(e.server, 39.5, Math.min(6.4, y[0]), z);
            e.esc.snapTo(v.x, v.y, v.z, 90.0F, 0.0F);
            if (y[0] > 2.0 && y[0] < 2.06) {
                Colony.info(p, "Прыжок — подтягиваться быстрее", ChatFormatting.AQUA);
            }

            return y[0] >= 6.4;
        });
        e.run(() -> {
            e.mode(EscortEntity.COWER);
            Vec3 v = Campus.at(e.server, 38.5, 7.0, z);
            e.esc.snapTo(v.x, v.y, v.z, 90.0F, 0.0F);
        }).pause(12);
        double[] down = {7.0};
        e.then("вниз", 80, null, () -> {
            down[0] -= 0.34;
            Vec3 v = Campus.at(e.server, 36.4, Math.max(1.0, down[0]), z);
            e.esc.snapTo(v.x, v.y, v.z, 90.0F, 0.0F);
            return down[0] <= 1.0;
        });
        e.run(() -> {
            e.sound(SoundEvents.PLAYER_SMALL_FALL, 1.0F, 0.8F);
            boolean seen = SEEN.getOrDefault(p.getUUID(), 0) >= 100;
            SEEN.remove(p.getUUID());
            if (seen) {
                OfficerEntity w = Colony.person(6, e.level);
                if (w != null) {
                    w.sayTo(p, e.line("seen"));
                }
            }

            e.loose(Campus.at(e.server, 35.5, 1, z), 90.0F);
            out(p, "побег по верёвке через стену", seen);
        });
        return e;
    }

    // ------------------------------------------------------------------ чужая форма

    private static Event uniform(ServerPlayer p, LawData.Record r) {
        Event e = new Event(p, "побег: форма");
        e.firm = true;
        OfficerEntity g = e.lend(Life.BOYKO);
        boolean[] ok = {true};
        e.run(() -> {
            e.goal = "Держитесь уверенно";
            wear(p, 2);
            e.sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.9F);
            Colony.tell(p, "Форма жмёт в плечах, фуражка — на уши. Сойдёт.");
            if (g != null) {
                Vec3 v = Campus.at(e.server, 67.5, 1, 17.0);
                g.snapTo(v.x, v.y, v.z, 0.0F, 0.0F);
                g.stay();
            }

            e.open(Campus.at(e.server, 67.5, 1, 18.5));
        }).pause(20);
        e.say(() -> g, "gate.stop", 20);
        List<String> l = new ArrayList<>();
        String right = Life.password(p);
        for (String s : Life.PASSWORDS) {
            if (!s.equals(right)) {
                l.add(s);
            }
        }

        Collections.shuffle(l, new java.util.Random(p.getRandom().nextLong()));
        l = new ArrayList<>(l.subList(0, 3));
        l.add(p.getRandom().nextInt(4), right);
        List<String> words = l;
        e.ask(() -> g, 200, 0, () -> List.of("Пароль?"), () -> {
            List<Event.Option> o = new ArrayList<>();
            for (String s : words) {
                boolean heard = r.password == (int)Custody.day(p.level().getServer()) && s.equals(right);
                o.add(Event.opt("«" + s + "»" + (heard ? " ✔" : ""), heard ? "Это слово охрана бормотала сегодня." : "", () -> ok[0] = s.equals(right)));
            }

            return o;
        });
        e.run(() -> {
            if (!ok[0]) {
                fail(e, g);
                return;
            }

            String[][] q = {{"А как начальника зовут, коллега?", "Суров", "Петрович", "Праведная"}, {"А кто сегодня по кухне?", "Жора", "Люба", "Кабан"}, {"А какой у нас отряд, напомни?", "Седьмой", "Третий", "Первый запасной"}};
            String[] a = q[p.getRandom().nextInt(q.length)];
            List<String> say = new ArrayList<>(List.of(a[1], a[2], a[3]));
            Collections.shuffle(say, new java.util.Random(p.getRandom().nextLong()));
            e.ask(() -> g, 160, 0, () -> List.of(a[0]), () -> {
                List<Event.Option> o = new ArrayList<>();
                for (String s : say) {
                    o.add(Event.opt("«" + s + "»", "", () -> ok[0] = s.equals(a[1])));
                }

                return o;
            });
            e.run(() -> {
                if (!ok[0]) {
                    fail(e, g);
                    return;
                }

                e.say(() -> g, "gate.ok", 24);
                e.run(() -> {
                    if (g != null) {
                        g.act(Act.SALUTE);
                        Vec3 v = Campus.at(e.server, 66.0, 1, 16.6);
                        g.puppet();
                        g.stand(v, -90.0F);
                    }

                    e.goal = "Через КПП — и к дороге. Не бежать!";
                    int kept = Search.count(p);
                    if (kept > 0) {
                        Colony.tell(p, "Склад тут же, в бочках у прохода. Ваш мешок с биркой виден. Нажмите на бочку — и заберёте своё.");
                        e.onTap = at -> {
                            if (e.level.getBlockState(at).is(Blocks.BARREL) && Search.count(p) > 0) {
                                Search.giveBack(p);
                                e.sound(SoundEvents.BARREL_OPEN, 1.0F, 1.0F);
                                Scene.title(p, Component.literal("СВОИ ВЕЩИ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), Component.literal("Всё на месте. Почти всё законное"), 50);
                            }

                            return true;
                        };
                    }
                });
                e.then("через КПП", 500, null, () -> {
                    double[] c = Colony.local(p);
                    if (e.total % 5 == 0) {
                        e.open(p.position());
                    }

                    if (e.total % 20 == 0) {
                        Vec3 v = Campus.at(e.server, 67.5, 1, c[2] > 15.5 ? 14.0 : 10.0);
                        Guide.point(p, v.x, v.y, v.z, "Выход");
                    }

                    return c[2] < 11.6;
                });
                e.run(() -> {
                    e.onTap = null;
                    r.bag &= ~Life.UNIFORM;
                    if (Colony.local(p)[2] < 12.5) {
                        out(p, "вышел через КПП в форме охранника", false);
                    } else {
                        wear(p, 1);
                        fail(e, g);
                    }
                });
            });
        });
        return e;
    }

    private static void fail(Event e, OfficerEntity g) {
        e.say(() -> g, "gate.bad", 16);
        e.run(() -> {
            e.r.bag &= ~Life.UNIFORM;
            e.r.searched = true;
            Search.quiet(e.p, false);
            Plan.sus(e.p, e.r, 25);
            wear(e.p, 1);
            LifeFight.alarm(e);
            e.hold(Scene.ground(e.level, e.p), e.p.getYRot(), EscortEntity.HANDS);
            Life.toCell(e, 6, false, false);
        });
    }

    /** Что надето: 0 — своё, 1 — роба, 2 — форма охранника. */
    static void wear(ServerPlayer p, int what) {
        Life.dress(p, what == 1);
        if (what == 2) {
            for (ServerPlayer q : p.level().getServer().getPlayerList().getPlayers()) {
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(q, new com.mavmavcat.domkredit.net.FadePayload(com.mavmavcat.domkredit.net.FadePayload.UNIFORM, p.getUUID().toString()));
            }
        }
    }

    // ------------------------------------------------------------------ хлебный фургон

    private static final double[][] VAN_IN = {{97, 6.2}, {78, 6.2}, {75.4, 7.6}, {74.6, 10}, {74.6, 14.6}, {75.2, 17.0}, {76.6, 17.9}};
    private static final double[][] VAN_GATE = {{76.6, 17.9}, {77.5, 17.0}, {77.5, 15.4}};
    private static final double[][] VAN_OUT = {{77.5, 15.4}, {77.5, 10}, {78.6, 7.2}, {82, 6.2}, {97, 6.2}};

    private static List<Vec3> line(MinecraftServer server, double[][] q) {
        List<Vec3> l = new ArrayList<>();
        for (double[] v : q) {
            l.add(Campus.at(server, v[0], 1, v[1]));
        }

        return l;
    }

    private static void gate(ServerLevel level, boolean open) {
        gateOpen = open;
        for (int x = 73; x <= 78; x++) {
            for (int y = 1; y <= 4; y++) {
                BlockPos q = BlockPos.containing(Campus.at(level.getServer(), x + 0.5, y + 0.1, 12.5));
                BlockState st = level.getBlockState(q);
                if (open && st.is(Blocks.IRON_BARS)) {
                    level.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
                } else if (!open && st.isAir()) {
                    level.setBlock(q, Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true), 2);
                }
            }
        }

        Vec3 v = Campus.at(level.getServer(), 75.5, 1, 12.5);
        level.playSound(null, v.x, v.y, v.z, open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.4F, 0.6F);
    }

    /** Утром и в обед привозят хлеб: заезжает, стоит, уезжает. */
    private static void bread(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (van == null || !van.isAlive()) {
            if (gateOpen) {
                gate(level, false);
            }

            van = null;
            vanBusy = false;
            if (server.getTickCount() % 20 != 3) {
                return;
            }

            int part = Colony.period(server);
            long day = Custody.day(server) * 2L + (part == Colony.P_FOOD2 ? 1 : 0);
            if (part != Colony.P_FOOD1 && part != Colony.P_FOOD2 || day == vanDay || LifeWar.alarm() || Colony.person(Life.ZHORA, level) == null || !someone(server)) {
                return;
            }

            // у стены выбоины от прилёта — фургон сегодня не приедет
            vanDay = day;
            if (WarRepair.near(server)) {
                return;
            }

            van = ModEntities.PATROL_CAR.create(level, EntitySpawnReason.EVENT);
            if (van != null) {
                van.look(1);
                van.ttl = 4000;
                van.drive(line(server, VAN_IN), 0.42, true);
                level.addFreshEntity(van);
                vanAt = 0;
                gate(level, true);
                OfficerEntity z = Colony.person(Life.ZHORA, level);
                if (z != null && !Life.taken(z)) {
                    z.bubble(any(server, "truck.come"));
                }
            }

            return;
        }

        if (vanBusy) {
            return;
        }

        vanAt++;
        if (van.arrived() && gateOpen && vanAt < 900) {
            gate(level, false);
        }

        if (van.arrived() && vanAt > 40 && vanAt < 1000) {
            for (ServerPlayer p : level.players()) {
                if (!LawService.jailed(p) || p.distanceTo(van) > 3.4F || Life.of(p.getUUID()) != null || Custody.busy(p)) {
                    continue;
                }

                LawData.Record r = Custody.rec(p);
                if (r.stage != LawData.Record.COLONY || r.shizo > 0L) {
                    continue;
                }

                if (!p.isCrouching()) {
                    if (vanAt % 40 == 0) {
                        Colony.info(p, "Хлебный фургон. Присядьте — и в кузов, под мешки…", ChatFormatting.GRAY);
                    }
                } else if (watched(p)) {
                    if (vanAt % 30 == 0) {
                        Colony.info(p, "Не сейчас: охрана смотрит.", ChatFormatting.YELLOW);
                    }
                } else if (Life.start(p, truck(p, r))) {
                    vanBusy = true;
                    return;
                }
            }
        }

        if (vanAt == 1000) {
            gate(level, true);
            List<Vec3> l = line(server, VAN_GATE);
            l.addAll(line(server, VAN_OUT));
            van.drive(l, 0.4, false);
            van.ttl = 200;
        }
    }

    /** Фургон не заедет, если ворота или двор разбиты. */
    private static final class WarRepair {
        static boolean near(MinecraftServer server) {
            LawData d = LawData.get(server);
            return com.mavmavcat.domkredit.war.WarService.scarred(server.overworld(), d.cx + 62, d.cz + 2, d.cx + 90, d.cz + 24);
        }
    }

    private static boolean someone(MinecraftServer server) {
        for (ServerPlayer p : server.overworld().players()) {
            LawData.Record r = LawData.get(server).records.get(p.getUUID());
            if (r != null && r.jailed && r.stage == LawData.Record.COLONY) {
                return true;
            }
        }

        return false;
    }

    private static String any(MinecraftServer server, String key) {
        List<ServerPlayer> l = server.overworld().players();
        return l.isEmpty() ? "…" : Lines.pick(l.get(0), key);
    }

    private static boolean watched(ServerPlayer p) {
        for (int i : new int[]{Life.KABAN, Life.WARDEN}) {
            OfficerEntity o = Colony.person(i, p.level());
            if (o != null && !o.isSleeping() && o.distanceTo(p) < 11.0F && o.hasLineOfSight(p)) {
                return true;
            }
        }

        return false;
    }

    private static Event truck(ServerPlayer p, LawData.Record r) {
        Event e = new Event(p, "побег: фургон") {
            @Override
            void end() {
                vanBusy = false;
                if (van != null) {
                    van.ttl = Math.min(van.ttl, 160);
                }

                super.end();
            }
        };
        e.firm = true;
        int[] miss = {0};
        int pokes = 3 + Math.min(2, r.runs);
        OfficerEntity[] g = new OfficerEntity[1];
        e.run(() -> {
            e.goal = "Лежите тихо под мешками";
            e.pose(bag(), van.getYRot(), EscortEntity.LIE);
            e.sound(SoundEvents.WOOL_PLACE, 1.0F, 0.6F);
            Colony.tell(p, e.line("truck.hide"));
            e.every = () -> {
                if (van != null && e.esc != null && van.isAlive()) {
                    Vec3 v = bag();
                    e.esc.place(v, van.getYRot(), false);
                }
            };
        }).pause(60);
        e.run(() -> {
            g[0] = e.lend(Life.BOYKO);
            gate(e.level, true);
            van.drive(line(e.server, VAN_GATE), 0.3, true);
            if (g[0] != null) {
                Vec3 v = Campus.at(e.server, 79.4, 1, 15.0);
                g[0].snapTo(v.x, v.y, v.z, 90.0F, 0.0F);
                g[0].puppet();
                g[0].hold(Items.TRIDENT);
            }
        });
        e.then("к воротам", 120, null, () -> van == null || van.arrived());
        e.say(() -> g[0], "truck.check", 50);
        for (int i = 0; i < pokes; i++) {
            int[] at = {0, 0};
            boolean[] was = {false};
            e.then("щуп ждёт", 90, () -> at[0] = 26 + p.getRandom().nextInt(40), () -> ++at[1] >= at[0]);
            e.then("щуп", 40, () -> {
                was[0] = e.crouch();
                at[1] = 0;
                LifeDay.title(p, "ЩУП!", ChatFormatting.RED, "Приседайте!");
                e.sound(SoundEvents.TRIDENT_THROW.value(), 1.0F, 1.2F);
                if (g[0] != null) {
                    g[0].act(Act.FRISK);
                    g[0].swing(InteractionHand.MAIN_HAND, true);
                }
            }, () -> {
                boolean c = e.crouch();
                if (c && !was[0]) {
                    at[1] = -1;
                    return true;
                }

                was[0] = c;
                return e.age > 26;
            });
            e.run(() -> {
                Grab.act(g[0], Act.STAND);
                if (at[1] == -1) {
                    Colony.info(p, e.line("truck.poke"), ChatFormatting.GREEN);
                    e.sound(SoundEvents.WOOL_HIT, 1.0F, 0.7F);
                } else {
                    miss[0]++;
                    Colony.info(p, "Ткнули прямо в бок! Молчите…", ChatFormatting.RED);
                    e.sound(SoundEvents.PLAYER_HURT, 0.5F, 1.2F);
                }
            });
        }

        e.run(() -> {
            e.every = null;
            if (miss[0] >= 2) {
                e.say(() -> g[0], "truck.found", 30);
                e.run(() -> {
                    LifeFight.alarm(e);
                    e.pose(Campus.at(e.server, 79.6, 1, 17.4), 90.0F, EscortEntity.HANDS);
                    if (van != null) {
                        van.ttl = 160;
                    }

                    Life.toCell(e, 5, false, false);
                });
                return;
            }

            e.every = () -> {
                if (van != null && e.esc != null && van.isAlive()) {
                    e.esc.place(bag(), van.getYRot(), false);
                }
            };
            e.say(() -> g[0], "truck.ok", 26);
            e.run(() -> {
                van.drive(line(e.server, VAN_OUT), 0.55, false);
                van.ttl = 400;
            });
            e.then("уезжают", 160, null, () -> van == null || van.left() < 6.0);
            e.run(() -> e.fade("Фургон трясёт. Пахнет ванилью и свободой…")).pause(50);
            e.run(() -> {
                e.every = null;
                if (van != null) {
                    van.discard();
                }

                out(p, "побег в хлебном фургоне", false);
                HUNTS.remove(p.getUUID());
                town(p, r, 46);
                e.show();
                tell(p, "Водитель вышел покурить. Вы — тоже. До дома рукой подать, но пересчёт в колонии уже начался.");
            });
        });
        return e;
    }

    private static Vec3 bag() {
        if (van == null) {
            return Vec3.ZERO;
        }

        double a = Math.toRadians(van.getYRot());
        // в багажнике: на полметра над дном и позади сидений
        return van.position().add(Math.sin(a) * 1.1, 0.62, -Math.cos(a) * 1.1);
    }

    // ------------------------------------------------------------------ на воле

    /** Уже за стеной: дело, розыск, погоня. loud — заметили сразу. */
    static void out(ServerPlayer p, String how, boolean loud) {
        MinecraftServer server = p.level().getServer();
        LawData.Record r = Custody.rec(p);
        Colony.forget(p.getUUID());
        r.jailed = false;
        r.stage = LawData.Record.FREE;
        r.fugitive = true;
        r.dug = 0;
        r.rope = 0;
        r.spoon = false;
        r.account = 0;
        r.shizo = 0L;
        r.moved = false;
        r.runs++;
        r.note(Custody.day(server), how);
        LawService.hunted(p);
        r.nextPatrol = LawService.now(server) + 6000L;
        Custody.dirty(p);
        Custody.bar(p, null, 0.0F, null);
        COUNT.remove(p.getUUID());
        THUMB.remove(p.getUUID());
        close(p);
        r.plan = 0;
        // кукла на койке выигрывает время, подозрение — отнимает
        int quiet = Math.max(240, Math.min(1500, QUIET + (r.doll ? 700 : 0) - r.sus * 4));
        Hunt old = HUNTS.put(p.getUUID(), new Hunt(p.getUUID(), loud ? 50 : quiet));
        if (old != null) {
            old.end();
        }

        Scene.title(p, Component.literal("ПОБЕГ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal(loud ? "Вас заметили! К дороге, живо!" : "Пока тихо. Бегите к дороге и присядьте — подберут"), 80);
        if ((r.bag & Life.PHONE) != 0) {
            count(p)[FRIEND] = 1;
            tell(p, "Телефон-малютка: «Стою у дороги, фары выключил. Бегом!»");
        }
    }

    static void tell(ServerPlayer p, String text) {
        ModChat.send(p, Component.literal("[Бега] ").withStyle(ChatFormatting.DARK_RED).append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
    }

    private static void step(ServerPlayer p, LawData.Record r, Hunt h) {
        MinecraftServer server = p.level().getServer();
        ServerLevel level = p.level();
        h.age++;
        double[] q = Colony.local(p);
        double away = Math.hypot(Math.max(0.0, Math.max(38.0 - q[0], q[0] - 97.0)), Math.max(0.0, Math.max(12.0 - q[2], q[2] - 62.0)));
        if (h.home > 0 || Shift.alarm()) {
            h.age--;
            shelter(p, r, h, away);
            return;
        }

        if (h.age < h.alarm) {
            if (away > 150.0) {
                lost(p, r, h, false);
            }

            return;
        }

        if (h.age == h.alarm) {
            if (away > 150.0) {
                lost(p, r, h, false);
                return;
            }

            Scene.title(p, Component.literal("ТРЕВОГА!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Вас хватились. За вами вышли с собакой").withStyle(ChatFormatting.YELLOW), 60);
            if (r.doll) {
                tell(p, Lines.pick(p, "doll.found"));
                Plan.undress(p, r);
            }
        }

        if (h.age < h.alarm + 220 && h.age % 11 == 0) {
            Vec3 v = Campus.at(server, 60.0, 8, 30.0);
            level.playSound(null, v.x, v.y, v.z, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.HOSTILE, 8.0F, h.age / 11 % 2 == 0 ? 0.7F : 1.1F);
        }

        if (h.age == h.alarm + 30) {
            pack(p, h, away);
        }

        if (h.men.isEmpty()) {
            return;
        }

        OfficerEntity near = h.men.get(0);
        for (OfficerEntity o : h.men) {
            near = o.distanceTo(p) < near.distanceTo(p) ? o : near;
        }

        double dist = near.distanceTo(p);
        boolean sees = near.hasLineOfSight(p);
        Vec3 now = p.position();
        double moved = h.last == null ? 1.0 : Math.hypot(now.x - h.last.x, now.z - h.last.z);
        h.last = now;
        for (int i = 0; i < h.men.size(); i++) {
            OfficerEntity o = h.men.get(i);
            if (h.age % 8 == i * 4) {
                o.wild = true;
                o.getNavigation().moveTo(p, i == 0 ? 1.13 : 1.09);
            }
        }

        if (h.dog != null && h.dog.isAlive()) {
            double d = h.dog.distanceTo(p);
            if (h.peppered) {
                if (h.age % 26 == 0) {
                    level.sendParticles(ParticleTypes.SNEEZE, h.dog.getX(), h.dog.getY() + 0.7, h.dog.getZ(), 6, 0.2, 0.1, 0.2, 0.02);
                    level.playSound(null, h.dog.blockPosition(), SoundEvents.PANDA_SNEEZE, SoundSource.NEUTRAL, 1.0F, 1.2F);
                }
            } else {
                if (h.age % 6 == 0) {
                    h.dog.getNavigation().moveTo(p, 1.28);
                }

                if (h.age % 46 == 0) {
                    h.dog.playAmbientSound();
                }

                if (d < 3.2 && (r.bag & Life.PEPPER) != 0) {
                    r.bag &= ~Life.PEPPER;
                    h.peppered = true;
                    h.dog.getNavigation().stop();
                    h.dog.setInSittingPose(true);
                    p.swing(InteractionHand.MAIN_HAND, true);
                    LifeDay.title(p, "ПЕРЕЦ!", ChatFormatting.GREEN, "Собака чихает и забыла, куда бежала");
                } else if (d < 1.9 && h.age > h.bite) {
                    h.bite = h.age + 130;
                    h.dog.swing(InteractionHand.MAIN_HAND, true);
                    level.playSound(null, p.blockPosition(), SoundEvents.FOX_BITE, SoundSource.HOSTILE, 1.0F, 0.7F);
                    if (p.getHealth() > 3.0F) {
                        p.hurtServer(level, level.damageSources().mobAttack(h.dog), 1.0F);
                    }

                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 44, 2, false, false));
                    Colony.info(p, "Собака вцепилась в штанину!", ChatFormatting.RED);
                }
            }
        }

        if (h.age % 150 == 60 && dist < 40.0) {
            near.sayTo(p, Lines.pick(p, h.dog != null && !h.peppered && p.getRandom().nextInt(4) == 0 ? "chase.dog" : "chase.guard"));
        }

        if (h.age % 170 == 100 && dist > 9.0 && dist < 34.0 && sees) {
            near.act(Act.AIM);
            near.swing(InteractionHand.MAIN_HAND, true);
            level.playSound(null, near.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.HOSTILE, 1.8F, 0.6F);
            Colony.info(p, "Выстрел в воздух!", ChatFormatting.YELLOW);
        } else if (h.age % 170 == 120) {
            near.act(Act.STAND);
        }

        h.calm = moved < 0.05 && dist < 10.0 ? h.calm + (p.isCrouching() ? 2 : 1) : Math.max(0, h.calm - 3);
        Custody.bar(p, "Погоня · " + (dist < 6.0 ? "дышат в затылок" : dist < 14.0 ? "близко" : dist < 26.0 ? "позади" : "отстают") + (h.calm > 6 ? " · стоите: сдаётесь?" : ""), (float)Math.max(0.05, Math.min(1.0, 1.0 - dist / 40.0)), BossEvent.BossBarColor.RED);
        if (dist < 1.7 && Math.abs(near.getY() - p.getY()) < 1.6 || h.calm > 46) {
            caught(p, r, h, near, h.calm > 46);
            return;
        }

        // оторвался — далеко или спрятался
        boolean hid = p.isCrouching() && !sees && dist > 12.0 && moved < 0.05 && (h.peppered || h.dog == null || h.dog.distanceTo(p) > 14.0F);
        h.lost = dist > 34.0 && !sees || dist > 52.0 || hid ? h.lost + 1 : Math.max(0, h.lost - 1);
        if (h.lost > 110 || h.age > h.alarm + 1500) {
            lost(p, r, h, true);
        }
    }

    /** Воздушная тревога: никого не ловят. Кто бежал следом — бегом в подвал; хватятся заново после отбоя. */
    private static void shelter(ServerPlayer p, LawData.Record r, Hunt h, double away) {
        if (h.home == 0 && !h.men.isEmpty()) {
            h.home = 1;
            h.men.get(0).sayTo(p, Lines.pick(p, "chase.alarm"));
            Custody.bar(p, null, 0.0F, null);
            Scene.title(p, Component.literal("СИРЕНА").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Погоня повернула в укрытие. До отбоя вас не тронут").withStyle(ChatFormatting.YELLOW), 70);
            if (h.dog != null) {
                h.dog.setInSittingPose(false);
            }
        } else if (h.home == 0 && !h.told) {
            tell(p, Lines.pick(p, "alarm.quiet"));
        }

        h.told = true;
        if (h.home > 0) {
            h.home++;
            Vec3 v = Campus.at(p.level().getServer(), 67.5, 1, 9.5);
            for (int i = 0; i < h.men.size(); i++) {
                if (h.home % 8 == i * 4) {
                    h.men.get(i).wild = true;
                    h.men.get(i).act(Act.STAND);
                    h.men.get(i).getNavigation().moveTo(v.x, v.y, v.z, 1.3);
                }
            }

            if (h.dog != null && h.home % 6 == 0) {
                h.dog.getNavigation().moveTo(v.x, v.y, v.z, 1.4);
            }

            if (h.home > 140) {
                h.end();
                h.home = 0;
                h.age = 0;
                h.alarm = 280;
                h.lost = 0;
                h.calm = 0;
                h.peppered = false;
            }
        }

        if (away > 150.0) {
            lost(p, r, h, false);
        }
    }

    /** Двое и собака: из ворот, а если беглец уже далеко — вдогонку по следу. */
    private static void pack(ServerPlayer p, Hunt h, double away) {
        ServerLevel level = p.level();
        Vec3 from = Campus.at(level.getServer(), 67.5, 1, 9.5);
        if (from.distanceTo(p.position()) > 34.0) {
            Vec3 d = from.subtract(p.position());
            Vec3 dir = new Vec3(d.x, 0.0, d.z).normalize();
            from = p.position().add(dir.scale(26.0));
            double[] q = {from.x - LawData.get(level.getServer()).cx, 0.0, from.z - LawData.get(level.getServer()).cz};
            if (Colony.box(q, 37, 11, 98, 63)) {
                // не из-за стены: сбоку вдоль неё
                from = p.position().add(new Vec3(-dir.z, 0.0, dir.x).scale(24.0));
            }
        }

        String[] names = {"Караульный Щур", "Караульный Дуб"};
        for (int i = 0; i < 2; i++) {
            OfficerEntity o = ModEntities.OFFICER.create(level, EntitySpawnReason.EVENT);
            if (o != null) {
                o.setup(OfficerEntity.WATCH, 16, names[i], ground(p, from.add(i * 1.4, 0.0, 0.0)), 0.0F);
                o.hold(i == 0 ? Items.STICK : Items.CROSSBOW);
                o.wild = true;
                level.addFreshEntity(o);
                h.men.add(o);
            }
        }

        Wolf w = EntityType.WOLF.create(level, EntitySpawnReason.EVENT);
        if (w != null) {
            BlockPos at = ground(p, from.add(-1.5, 0.0, 0.0));
            w.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
            w.setTame(true, false);
            w.setInvulnerable(true);
            w.removeAllGoals(g -> true);
            w.addTag(DOG);
            w.setCustomName(Component.literal("Рекс"));
            level.addFreshEntity(w);
            h.dog = w;
        }

        if (!h.men.isEmpty()) {
            h.men.get(0).sayTo(p, Lines.pick(p, "chase.guard"));
        }
    }

    /** Земля рядом с этим местом: не крыша, не дерево и не пруд — откуда в самом деле можно прибежать. */
    private static BlockPos ground(ServerPlayer p, Vec3 from) {
        ServerLevel level = p.level();
        LawData d = LawData.get(level.getServer());
        BlockPos best = BlockPos.containing(from);
        double cost = 1.0E9;
        for (int i = 0; i < 25; i++) {
            double far = i == 0 ? 0.0 : i < 9 ? 2.5 : i < 17 ? 6.0 : 11.0;
            int x = (int)Math.floor(from.x + Math.cos(i * 0.785) * far);
            int z = (int)Math.floor(from.z + Math.sin(i * 0.785) * far);
            int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos q = new BlockPos(x, y, z);
            boolean yard = x >= d.cx && x < d.cx + CampusPlan.W && z >= d.cz && z < d.cz + CampusPlan.D;
            double c = far * 0.5 + 3.0 * Math.abs(y - (yard ? d.cy + 1 : p.getY())) + (level.getFluidState(q.below()).isEmpty() ? 0.0 : 60.0);
            if (c < cost) {
                cost = c;
                best = q;
            }
        }

        return best;
    }

    static final String DOG = "domkredit_dog";

    /** Собака погони, пережившая перезапуск мира, — лишняя. */
    public static void onLoad(net.minecraft.world.entity.Entity e, ServerLevel level) {
        if (e instanceof Wolf w && w.getTags().contains(DOG)) {
            for (Hunt h : HUNTS.values()) {
                if (h.dog == w) {
                    return;
                }
            }

            level.getServer().execute(() -> {
                for (Hunt h : HUNTS.values()) {
                    if (h.dog == w) {
                        return;
                    }
                }

                w.discard();
            });
        }
    }

    private static void lost(ServerPlayer p, LawData.Record r, Hunt h, boolean seen) {
        HUNTS.remove(p.getUUID());
        Custody.bar(p, null, 0.0F, null);
        if (seen) {
            tell(p, "«" + Lines.pick(p, "chase.lost") + "»");
            Colony.sound(p, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.2F);
            Scene.title(p, Component.literal("ОТОРВАЛИСЬ").withStyle(ChatFormatting.GREEN), Component.literal("Дальше — к дороге и домой. Розыск не кончится сам"), 60);
        }

        for (OfficerEntity o : h.men) {
            o.wild = false;
            o.stay();
        }

        h.end();
        news(p, "news");
        r.nextPatrol = LawService.now(p.level().getServer()) + 3600L;
        Custody.dirty(p);
    }

    /** Догнали: подсечка, наручники — и обратно, в одиночку, с прибавкой. Суда нет: взяли с поличным. */
    private static void caught(ServerPlayer p, LawData.Record r, Hunt h, OfficerEntity near, boolean calmly) {
        HUNTS.remove(p.getUUID());
        Custody.bar(p, null, 0.0F, null);
        Scene s = new Scene(p, "поймали");
        OfficerEntity a = near;
        OfficerEntity b = h.men.size() > 1 ? h.men.get(h.men.get(0) == near ? 1 : 0) : null;
        for (OfficerEntity o : h.men) {
            o.wild = false;
            o.puppet();
            s.cast.add(o);
        }

        Wolf dog = h.dog;
        h.men.clear();
        s.run(() -> {
            s.hold(Scene.ground(s.level, p), p.getYRot(), calmly ? EscortEntity.HANDS : EscortEntity.STAND);
            if (b != null && b.distanceTo(p) > 7.0F) {
                Vec3 v = Life.beside(s.level, p, b, 3.6);
                b.setPos(v);
            }

            if (dog != null) {
                dog.getNavigation().stop();
                dog.setInSittingPose(true);
            }
        });
        Grab.Manner how = new Grab.Manner(calmly, calmly ? 1 : 2 + Math.min(1, r.runs / 2));
        List<OfficerEntity> rest = new ArrayList<>();
        for (ModNpc o : s.cast) {
            if (o instanceof OfficerEntity f && f != a && f != b) {
                rest.add(f);
            }
        }

        how.more = rest;
        Grab.player(s, () -> a, () -> b, how, Lines.pick(p, "chase.caught"), Lines.pick(p, "cop.frisk"));
        s.run(() -> {
            s.front = b;
            s.rear = a;
            s.tight = true;
        });
        s.walk(() -> {
            Vec3 to = Campus.at(s.server, 67.5, 1, 9.5);
            List<Vec3> l = Walk.path(s.level, s.esc.position(), to);
            // показываем начало пути, остальное — в темноте
            List<Vec3> out = new ArrayList<>();
            double len = 0.0;
            Vec3 was = s.esc.position();
            for (Vec3 v : l) {
                len += v.distanceTo(was);
                was = v;
                if (len > 9.0) {
                    break;
                }

                out.add(v);
            }

            return out;
        }, 0.19);
        s.run(() -> s.fade("Обратно, под руки, под лай…")).pause(40);
        s.run(() -> {
            if (dog != null) {
                dog.discard();
            }

            s.end();
            back(p, r, 6);
        });
        Custody.start(p, s);
    }

    /** Снова в колонии: добавка к сроку и одиночка. */
    private static void back(ServerPlayer p, LawData.Record r, int more) {
        MinecraftServer server = p.level().getServer();
        r.jailed = true;
        r.stage = LawData.Record.COLONY;
        r.fugitive = false;
        r.wanted = "";
        r.sentence = 0;
        r.evidence = 0;
        r.damage = 0;
        r.escapes = 0;
        r.nextPatrol = 0L;
        r.heat++;
        r.termLeft = Math.max(1L, r.termLeft) + more * Crime.HOUR;
        r.termAll = Math.max(r.termAll + more * Crime.HOUR, r.termLeft);
        r.bag &= ~(Life.PHONE | Life.UNIFORM | Life.PEPPER | Life.CARDS);
        r.note(Custody.day(server), "пойман у стен колонии, +" + more + " ч");
        Search.quiet(p, true);
        wear(p, 1);
        Life.rep(p, r, 8);
        Colony.staff(p.level(), server);
        Vec3 v = Campus.at(server, 84.5, 1, 39.5);
        p.teleportTo(server.overworld(), v.x, v.y, v.z, Set.of(), 90.0F, 0.0F, true);
        Custody.dirty(p);
        Colony.tell(p, "За побег: срок +" + more + " ч, все поощрения сгорели.");
        r.goods = 0;
        r.plan = 0;
        r.sus = Math.max(r.sus, 55);
        Plan.undress(p, r);
        Event e = new Event(p, "в ШИЗО");
        e.firm = true;
        e.run(() -> {
            e.pose(Campus.at(server, 84.5, 1, 39.5), -90.0F, EscortEntity.CUFFED);
            OfficerEntity k = e.lend(Life.KABAN);
            if (k != null) {
                Vec3 q = Campus.at(server, 85.5, 1, 40.8);
                k.snapTo(q.x, q.y, q.z, 180.0F, 0.0F);
            }
        }).pause(6).run(e::show);
        e.run(() -> e.speak(Colony.person(Life.KABAN, e.level), e.line("back"))).pause(40);
        Life.toCell(e, 6, true, true);
        Life.start(p, e);
    }

    // ------------------------------------------------------------------ жизнь в розыске

    /** Каждую секунду: дорога у колонии, попутка, переодеться, прохожие, новости. */
    static void runaway(ServerPlayer p, LawData.Record r) {
        MinecraftServer server = p.level().getServer();
        if (p.level() != server.overworld()) {
            return;
        }

        int[] n = count(p);
        double[] q = Colony.local(p);
        if (Campus.ready(server) && q[0] > -250 && q[0] < 350 && q[2] > -250 && q[2] < 320) {
            byRoad(p, r, q, n);
            return;
        }

        long day = Custody.day(server);
        if (n[NEWS] < 0) {
            n[NEWS] = (int)day;
        } else if (n[NEWS] < day) {
            n[NEWS] = (int)day;
            news(p, "news.more");
        }

        changeClothes(p, r, n);
        if (com.mavmavcat.domkredit.rail.Country.away(p) || ++n[PASS] < 14) {
            return;
        }

        boolean robe = (r.bag & Life.ROBE) != 0;
        LivingEntity best = null;
        double bd = robe ? 10.0 : 6.0;
        for (LivingEntity o : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(bd, 3.0, bd), o -> o instanceof AbstractVillager || o instanceof ModNpc && !(o instanceof PoliceEntity) && !(o instanceof OfficerEntity f && f.slot >= 200))) {
            if (o.isAlive() && !o.isSleeping() && o.distanceTo(p) < bd && o.hasLineOfSight(p)) {
                best = o;
                bd = o.distanceTo(p);
            }
        }

        if (best == null || p.getRandom().nextInt(100) >= (robe ? 70 : 24)) {
            return;
        }

        n[PASS] = 0;
        boolean help = p.getRandom().nextInt(100) < 18;
        String s = Lines.pick(p, help ? "pass.help" : "pass");
        if (best instanceof ModNpc o) {
            o.bubble(s);
        }

        ModChat.send(p, Component.literal("Прохожий: ").withStyle(ChatFormatting.GRAY).append(Component.literal("«" + s + "»").withStyle(ChatFormatting.WHITE)));
        long now = LawService.now(server);
        if (help) {
            BankService.give(p, new ItemStack(Items.APPLE));
            r.nextPatrol = Math.max(r.nextPatrol, now + 1800L);
        } else if (Shift.why(server) != Shift.ON) {
            // 102 не отвечает: все в укрытии или участка нет
            Colony.info(p, Lines.pick(p, Shift.alarm() ? "pass.alarm" : "pass.ruins"), ChatFormatting.GOLD);
        } else if (Platform.aboard(p)) {
            // в вагоне наряду взяться неоткуда: встретят на станции
            Platform.call(p);
            p.level().playSound(null, best.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 0.5F, 1.6F);
            Colony.info(p, (robe ? "Вас узнали по робе." : "Вас узнали.") + " Звонят 102 — встречать будут на станции", ChatFormatting.RED);
        } else {
            r.nextPatrol = Math.min(r.nextPatrol, now + (10 + p.getRandom().nextInt(10)) * 20L);
            p.level().playSound(null, best.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 0.5F, 1.6F);
            Colony.info(p, robe ? "Вас узнали по робе. Звонят 102 — уходите!" : "Вас узнали. Звонят 102 — уходите!", ChatFormatting.RED);
        }

        Custody.dirty(p);
    }

    private static void changeClothes(ServerPlayer p, LawData.Record r, int[] n) {
        if ((r.bag & Life.ROBE) == 0 && n[HOME] >= 0) {
            return;
        }

        boolean home = BankService.insideOwnHouse(p) || Math.sqrt(LawService.home(p).distSqr(p.blockPosition())) < 13.0;
        if (home) {
            if (++n[HOME] >= 3) {
                n[HOME] = 0;
                wear(p, 0);
                p.level().playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                tell(p, "Переоделись в своё. Роба — в печку. Узнавать будут реже, но искать не перестанут.");
            }
        } else if (Math.floorMod(n[TOLD]++, 90) == 4) {
            tell(p, "Роба вас выдаёт: прохожие звонят 102. Доберитесь до дома — переоденетесь.");
        }
    }

    private static void byRoad(ServerPlayer p, LawData.Record r, double[] q, int[] n) {
        MinecraftServer server = p.level().getServer();
        Hunt h = HUNTS.get(p.getUUID());
        boolean close = false;
        if (h != null) {
            for (OfficerEntity o : h.men) {
                close |= o.distanceTo(p) < 20.0F;
            }
        }

        if (n[FRIEND] > 0) {
            Vec3 at = Campus.at(server, 26.0, 1, 5.5);
            if (n[FRIEND] == 1) {
                n[FRIEND] = 2;
                PatrolCarEntity c = ModEntities.PATROL_CAR.create(server.overworld(), EntitySpawnReason.EVENT);
                if (c != null) {
                    c.look(1);
                    c.ttl = 2400;
                    c.park(at, -90.0F);
                    server.overworld().addFreshEntity(c);
                }
            }

            Guide.point(p, at.x, at.y, at.z, "Машина друга");
            if (at.distanceTo(p.position()) < 3.6) {
                n[FRIEND] = 0;
                friend(p, r);
            }

            return;
        }

        boolean road = Colony.box(q, 0, 0, CampusPlan.W, 11);
        if (!road) {
            if (h == null || p.tickCount / 20 % 3 != 0) {
                Colony.guide(p, 34.5, 5.5, "Дорога: попутка до города");
            }

            THUMB.remove(p.getUUID());
        } else if (close) {
            Colony.info(p, "Погоня рядом — никто не остановится. Оторвитесь!", ChatFormatting.RED);
            THUMB.remove(p.getUUID());
        } else if (!p.isCrouching()) {
            Colony.info(p, "Присядьте у дороги и подождите — кто-нибудь подберёт.", ChatFormatting.GOLD);
            THUMB.remove(p.getUUID());
        } else if (THUMB.merge(p.getUUID(), 1, Integer::sum) >= 4) {
            THUMB.remove(p.getUUID());
            hitch(p, r);
        } else {
            Colony.info(p, "Голосуете… фары вдалеке.", ChatFormatting.GOLD);
        }
    }

    /** Останавливается попутка: сел сзади, поехали. */
    private static void hitch(ServerPlayer p, LawData.Record r) {
        Scene s = new Scene(p, "попутка");
        s.run(() -> {
            s.car = ModEntities.PATROL_CAR.create(s.level, EntitySpawnReason.EVENT);
            if (s.car != null) {
                double u = Math.max(8.0, Math.min(80.0, Colony.local(p)[0]));
                s.car.look(1);
                s.car.ttl = 900;
                s.car.drive(List.of(Campus.at(s.server, Math.max(3.0, u - 26.0), 1, 5.0), Campus.at(s.server, u - 1.0, 1, 5.0)), 0.6, true);
                s.level.addFreshEntity(s.car);
            }
        });
        s.then("подъезжает", 140, null, () -> s.car == null || s.car.arrived());
        ride(s, r, "Попутный фургон с картошкой…", "Водитель: «Я вас не видел. Телефон ваш, кстати, на складе прихватил, дружок просил». Вас всё ещё ищут!");
        Custody.start(p, s);
    }

    private static void friend(ServerPlayer p, LawData.Record r) {
        Scene s = new Scene(p, "друг");
        s.run(() -> {
            r.bag &= ~Life.PHONE;
            for (PatrolCarEntity c : s.level.getEntitiesOfClass(PatrolCarEntity.class, p.getBoundingBox().inflate(8.0), c -> c.look() == 1)) {
                s.car = c;
            }

            if (s.car != null) {
                s.car.ttl = 900;
            }
        });
        ride(s, r, "Без фар, просёлком…", "Друг: «Телефон держи, я со склада выкупил. Пироги с тебя. И не вздумай звонить мне из участка!»");
        Custody.start(p, s);
    }

    private static void ride(Scene s, LawData.Record r, String fade, String text) {
        s.run(() -> {
            if (s.car != null) {
                s.sound(SoundEvents.IRON_DOOR_OPEN, 0.7F, 1.4F);
                s.p.startRiding(s.car, true, true);
                Vec3 at = s.car.position();
                s.car.drive(List.of(at, at.add(60.0, 0.0, 0.0)), 0.8, false);
            }
        }).pause(56);
        s.run(() -> s.fade(fade)).pause(46);
        s.run(() -> {
            s.end();
            Hunt h = HUNTS.remove(s.who);
            if (h != null) {
                h.end();
            }

            Custody.bar(s.p, null, 0.0F, null);
            town(s.p, r, 0);
            Search.phone(s.p);
            Custody.dirty(s.p);
            tell(s.p, text);
            s.show();
        });
    }

    /** К дому (или неподалёку); ориентировка в городе уже есть. */
    private static void town(ServerPlayer p, LawData.Record r, int off) {
        ServerLevel level = p.level().getServer().overworld();
        BlockPos back = LawService.home(p);
        if (off > 0) {
            double a = p.getRandom().nextDouble() * Math.PI * 2.0;
            BlockPos home = back;
            int least = 9;
            for (int i = 0; i < 16 && least > 1; i++) {
                int x = home.getX() + (int)(Math.cos(a + i * 0.4) * off);
                int z = home.getZ() + (int)(Math.sin(a + i * 0.4) * off);
                level.getChunk(x >> 4, z >> 4);
                BlockPos q = new BlockPos(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                int up = Math.abs(q.getY() - home.getY());
                // вровень с домом: на чужую крышу фургон никого не высадит
                if (up < least && level.getFluidState(q.below()).isEmpty() && level.getBlockState(q.below()).isFaceSturdy(level, q.below(), Direction.UP)) {
                    least = up;
                    back = q;
                }
            }
        }

        p.teleportTo(level, back.getX() + 0.5, back.getY(), back.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
        r.nextPatrol = LawService.now(p.level().getServer()) + 2400L;
        count(p)[NEWS] = (int)Custody.day(p.level().getServer());
        news(p, "news");
    }

    private static void news(ServerPlayer p, String key) {
        int[] n = count(p);
        if (key.equals("news") && n[TOLD] < 0) {
            return;
        }

        if (key.equals("news")) {
            n[TOLD] = -1000;
        }

        Messenger.post(p.level().getServer(), Messenger.OFFICIAL, "🚨 " + Lines.pick(p, key), true);
    }

    // ------------------------------------------------------------------ маски-шоу

    /** Вместо обычного наряда: беглец дома, под крышей. true — приехали. */
    static boolean raid(ServerPlayer p, LawData.Record r) {
        ServerLevel level = p.level();
        BlockPos at = p.blockPosition();
        if (!r.fugitive && Crime.danger(r) < 3 || level.canSeeSky(at.above()) || !BankService.insideOwnHouse(p) && Math.sqrt(LawService.home(p).distSqr(at)) > 26.0 || p.getRandom().nextInt(100) >= 65 || Custody.scene(p)) {
            return false;
        }

        OfficerEntity probe = ModEntities.OFFICER.create(level, EntitySpawnReason.EVENT);
        if (probe == null) {
            return false;
        }

        BlockPos door = null;
        Vec3 out = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos q : BlockPos.betweenClosed(at.offset(-13, -5, -13), at.offset(13, 3, 13))) {
            BlockState st = level.getBlockState(q);
            if (!(st.getBlock() instanceof DoorBlock) || st.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) {
                continue;
            }

            for (Direction d : new Direction[]{st.getValue(DoorBlock.FACING), st.getValue(DoorBlock.FACING).getOpposite()}) {
                BlockPos o = q.relative(d);
                if (!level.getBlockState(o).getCollisionShape(level, o).isEmpty() || !level.canSeeSky(o.above()) && !level.canSeeSky(o.relative(d).above())) {
                    continue;
                }

                probe.setPos(Vec3.atBottomCenterOf(o));
                probe.setOnGround(true);
                Path path = probe.getNavigation().createPath(at, 1);
                if (path != null && path.canReach() && path.getNodeCount() < bd) {
                    bd = path.getNodeCount();
                    door = q.immutable();
                    out = Vec3.atBottomCenterOf(o);
                }
            }
        }

        probe.discard();
        if (door == null) {
            return false;
        }

        Custody.start(p, storm(p, r, door, out));
        return true;
    }

    private static Scene storm(ServerPlayer p, LawData.Record r, BlockPos door, Vec3 out) {
        Scene s = new Scene(p, "маски-шоу");
        Grab.Manner how = new Grab.Manner(false, 3);
        OfficerEntity[] m = new OfficerEntity[3];
        Vec3 mid = Vec3.atBottomCenterOf(door);
        s.then("стучат", 76, () -> tell(p, "Шаги на крыльце. Много шагов…"), () -> {
            if (s.age % 22 == 8) {
                s.level.playSound(null, door, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 1.0F, 0.7F);
            }

            if (s.age == 30) {
                ModChat.send(p, Component.literal("Из-за двери: ").withStyle(ChatFormatting.BLUE).append(Component.literal("«Полиция! Откройте! Считаю до трёх. Два!»").withStyle(ChatFormatting.WHITE)));
            }

            return Shift.alarm() || p.position().distanceTo(mid) > 20.0;
        });
        s.run(() -> {
            if (Shift.alarm()) {
                // сирена застала их на крыльце
                s.skip();
                tell(p, Lines.pick(p, "storm.alarm"));
                s.run(s::end);
                return;
            }

            if (p.position().distanceTo(mid) > 20.0) {
                // ушёл через окно
                s.skip();
                tell(p, "Дверь вынесли без вас. Но вас видели — наряд уже рядом.");
                s.run(() -> {
                    s.end();
                    Patrol.send(p, true);
                });
                return;
            }

            String[] names = {"Спецназ «Гроза»", "Спецназ «Штиль»", "Спецназ «Ветер»"};
            for (int i = 0; i < 3; i++) {
                m[i] = s.actor(OfficerEntity.CONVOY, 25, names[i], out.add((i - 1) * 0.3, 0.0, (i - 1) * 0.3), 0.0F);
                if (m[i] != null) {
                    m[i].hold(Items.CROSSBOW, Items.SHIELD);
                }
            }

            LawService.detain(p);
            s.open(mid);
            s.level.playSound(null, door, SoundEvents.WOOD_BREAK, SoundSource.HOSTILE, 1.4F, 0.5F);
            s.level.playSound(null, p.blockPosition(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.HOSTILE, 1.0F, 1.6F);
            s.level.sendParticles(ParticleTypes.LARGE_SMOKE, mid.x, mid.y + 1.0, mid.z, 30, 0.5, 0.8, 0.5, 0.02);
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 34, 0, false, false));
            Scene.title(p, Component.literal("ВСЕМ ЛЕЖАТЬ!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.literal("Работает спецназ").withStyle(ChatFormatting.YELLOW), 46);
            s.hold(Scene.ground(s.level, p), p.getYRot(), EscortEntity.HANDS);
        });
        com.mavmavcat.domkredit.entity.Track[] t = new com.mavmavcat.domkredit.entity.Track[3];
        double[] go = {0.0};
        s.then("врываются", 160, () -> {
            for (int i = 0; i < 3; i++) {
                if (m[i] != null) {
                    List<Vec3> l = new ArrayList<>();
                    l.add(m[i].position());
                    l.addAll(Walk.path(s.level, m[i].position(), s.esc.position()));
                    t[i] = new com.mavmavcat.domkredit.entity.Track(l);
                    m[i].act(Act.SHIELD);
                }
            }
        }, () -> {
            go[0] += 0.29;
            boolean all = true;
            for (int i = 0; i < 3; i++) {
                if (m[i] == null || t[i] == null) {
                    continue;
                }

                double end = Math.max(0.0, t[i].length() - 1.2 - i * 0.9);
                double q = Math.max(0.0, Math.min(end, go[0] - i * 1.5));
                m[i].stand(t[i].at(q), t[i].yaw(q));
                s.open(m[i].position());
                all &= q >= end;
            }

            return all;
        });
        s.split(() -> {
            how.more = m[2] == null ? List.of() : List.of(m[2]);
            Grab.player(s, () -> m[0], () -> m[1], how, "Лежать! Лицом вниз! Руки, руки, руки!", "Чисто. Под диваном — тоже чисто, только носок.");
        });
        s.run(() -> s.speak(m[2], new String[]{"Соседи, расходимся. Кино кончилось.", "Дверь запишите на его счёт. Ладно, на наш.", "Гроза — базе: батон у нас. Повторяю, батон у нас."}[p.getRandom().nextInt(3)])).pause(34);
        s.run(() -> {
            s.front = m[1];
            s.rear = m[0];
        });
        s.walk(() -> {
            List<Vec3> l = Walk.path(s.level, s.esc.position(), out);
            return l.size() > 14 ? l.subList(0, 14) : l;
        }, 0.2);
        s.run(() -> tell(p, Lines.pick(p, "home")));
        s.run(() -> s.dismiss(m[2]));
        Custody.ride(s, r);
        return s;
    }

    // ------------------------------------------------------------------ услуги и явка

    /** Беглого не обслуживают: что сказать вместо услуги; null — можно. */
    public static String refuse(ServerPlayer p) {
        LawData.Record r = LawData.get(p.level().getServer()).records.get(p.getUUID());
        return r == null || !r.fugitive ? null : Lines.pick(p, "seller");
    }

    /** Таксист узнал пассажира: довезёт, но позвонит. */
    public static void taxi(ServerPlayer p) {
        LawData.Record r = LawData.get(p.level().getServer()).records.get(p.getUUID());
        if (r != null && r.fugitive && p.getRandom().nextInt(100) < 45) {
            r.nextPatrol = Math.min(r.nextPatrol, LawService.now(p.level().getServer()) + 700L);
            Custody.dirty(p);
        }
    }

    /** Беглый сам пришёл в участок: досиживать обратно, без прибавки и без суда. */
    static void surrender(ServerPlayer p, ModNpc duty) {
        LawData.Record r = Custody.rec(p);
        Scene s = new Scene(p, "явка с повинной");
        s.run(() -> {
            LawService.detain(p);
            r.charge = Crime.ESCAPE;
            r.stage = LawData.Record.TAKEN;
            Custody.dirty(p);
            s.speak(duty, Lines.pick(p, "surrender"));
            Vec3 at = Scene.ground(s.level, p);
            s.hold(at, p.getYRot(), EscortEntity.HANDS);
            s.front = s.actor(OfficerEntity.CONVOY, 0, "Конвоир Бойко", Life.beside(s.level, p, duty, 2.6), 0.0F);
            s.rear = s.actor(OfficerEntity.CONVOY, 9, "Конвоир Лысенко", Life.beside(s.level, p, duty, 1.8), 0.0F);
        }).pause(44);
        Grab.player(s, () -> s.rear, () -> s.front, true, "Сам пришёл — сам и ложись. Аккуратно, пол мыли.", null);
        Colony.admit(s, 0);
        Custody.start(p, s);
    }

    // ------------------------------------------------------------------ для проверки

    public static String debug(ServerPlayer p) {
        Hunt h = HUNTS.get(p.getUUID());
        return h == null ? "погони нет" : "погоня " + h.age + "/" + h.alarm + ", людей " + h.men.size() + ", собака " + (h.dog != null) + ", потеряли " + h.lost + ", смирно " + h.calm;
    }

    public static void debugOut(ServerPlayer p, boolean loud) {
        Vec3 v = Campus.at(p.level().getServer(), 33.5, 1, 44.5);
        p.teleportTo(p.level(), v.x, v.y, v.z, Set.of(), 90.0F, 0.0F, true);
        out(p, "проверка побега", loud);
    }

    public static boolean debugRaid(ServerPlayer p) {
        for (int i = 0; i < 40; i++) {
            if (raid(p, Custody.rec(p))) {
                return true;
            }
        }

        return false;
    }

    public static BlockPos debugHome(ServerPlayer p) {
        return LawService.home(p);
    }

    /** Явка с повинной к любому дежурному рядом. */
    public static void debugSurrender(ServerPlayer p) {
        com.mavmavcat.domkredit.entity.PoliceEntity c = ModEntities.POLICE.create(p.level(), EntitySpawnReason.EVENT);
        c.setup("Дежурный");
        c.snapTo(p.getX(), p.getY(), p.getZ() + 2.0, 180.0F, 0.0F);
        p.level().addFreshEntity(c);
        surrender(p, c);
    }

    public static PatrolCarEntity debugVan() {
        return van;
    }

    public static boolean debugTry(ServerPlayer p, String how) {
        LawData.Record r = Custody.rec(p);
        return switch (how) {
            case "верёвка" -> Life.start(p, rope(p, r, 52));
            case "форма" -> {
                r.bag |= Life.UNIFORM;
                yield Life.start(p, uniform(p, r));
            }
            case "лаз" -> {
                crawl(p, r);
                yield true;
            }
            case "фургон" -> van != null && Life.start(p, truck(p, r));
            default -> false;
        };
    }
}
